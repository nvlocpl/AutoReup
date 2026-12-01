package com.locstudio.autoreup.media

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Contrast
import androidx.media3.effect.Crop
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.locstudio.autoreup.data.model.AntiDupConfig
import com.locstudio.autoreup.data.model.BrandConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.abs

class VideoProcessor(private val context: Context) {

    data class ProcessOutput(
        val outputFile: File,
        val shareUri: Uri,
        val width: Int,
        val height: Int
    )

    @OptIn(UnstableApi::class)
    suspend fun processVideo(
        inputFilePath: String,
        antiDup: AntiDupConfig,
        brand: BrandConfig,
        onProgress: (Int) -> Unit
    ): Result<ProcessOutput> = runCatching {
        val inputFile = File(inputFilePath)
        require(inputFile.exists()) { "Không tìm thấy video gốc để xử lý" }

        val (targetWidth, targetHeight) = MediaStorageHelper.readEffectiveDimensions(inputFile)
        val exportDir = MediaStorageHelper.getExportDir(context)
        val outputFile = File(exportDir, "reup_${System.currentTimeMillis()}.mp4")
        if (outputFile.exists()) outputFile.delete()

        val videoEffects = buildList<Effect> {
            if (antiDup.enabled) {
                if (antiDup.zoomPercent > 100.1f) {
                    val half = VideoMath.computeZoomHalfExtent(antiDup.zoomPercent)
                    add(Crop(-half, half, -half, half))
                    add(
                        Presentation.createForWidthAndHeight(
                            targetWidth,
                            targetHeight,
                            Presentation.LAYOUT_SCALE_TO_FIT
                        )
                    )
                }

                if (abs(antiDup.brightnessBoost) > 0.2f || abs(antiDup.saturationBoost) > 0.2f) {
                    add(
                        HslAdjustment.Builder()
                            .adjustLightness(antiDup.brightnessBoost.coerceIn(-40f, 40f))
                            .adjustSaturation(antiDup.saturationBoost.coerceIn(-40f, 40f))
                            .build()
                    )
                }

                if (abs(antiDup.contrastBoost) > 0.005f) {
                    add(Contrast(antiDup.contrastBoost.coerceIn(-0.8f, 0.8f)))
                }
            }

            val watermarkBitmap = WatermarkBitmapFactory.createWatermarkBitmap(brand, targetWidth, context)
            if (watermarkBitmap != null) {
                val alpha = (brand.opacityPercent.coerceIn(10, 100) / 100f)
                val overlaySettings = StaticOverlaySettings.Builder()
                    .setAlphaScale(alpha)
                    .setOverlayFrameAnchor(brand.position.overlayAnchorX, brand.position.overlayAnchorY)
                    .setBackgroundFrameAnchor(brand.position.bgAnchorX, brand.position.bgAnchorY)
                    .build()
                val overlay = BitmapOverlay.createStaticBitmapOverlay(watermarkBitmap, overlaySettings)
                add(OverlayEffect(listOf<TextureOverlay>(overlay)))
            }
        }

        val mediaItem = MediaItem.fromUri(Uri.fromFile(inputFile))
        val editedBuilder = EditedMediaItem.Builder(mediaItem)
            .setEffects(Effects(emptyList(), videoEffects))

        if (antiDup.enabled && abs(antiDup.speedMultiplier - 1.0f) > 0.002f) {
            val targetSpeed = antiDup.speedMultiplier.coerceIn(0.8f, 1.5f)
            editedBuilder.setSpeed(object : SpeedProvider {
                override fun getSpeed(presentationTimeUs: Long): Float = targetSpeed
                override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
            })
        }

        val editedMediaItem = editedBuilder.build()

        // Media3 Transformer must run on Main Looper
        withContext(Dispatchers.Main) {
            runTransformerOnMain(editedMediaItem, outputFile, onProgress)
        }

        withContext(Dispatchers.IO) {
            MediaStorageHelper.saveCopyToPublicGallery(context, outputFile)
        }

        val shareUri = MediaStorageHelper.getShareUri(context, outputFile)

        ProcessOutput(
            outputFile = outputFile,
            shareUri = shareUri,
            width = targetWidth,
            height = targetHeight
        )
    }.onFailure { if (it is CancellationException) throw it }

    @OptIn(UnstableApi::class)
    private suspend fun runTransformerOnMain(
        editedMediaItem: EditedMediaItem,
        outputFile: File,
        onProgress: (Int) -> Unit
    ) = suspendCancellableCoroutine<Unit> { continuation ->
        val progressScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    progressScope.cancel()
                    onProgress(100)
                    if (continuation.isActive) {
                        continuation.resume(Unit)
                    }
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    progressScope.cancel()
                    if (continuation.isActive) {
                        continuation.resumeWith(
                            Result.failure(
                                IllegalStateException(
                                    "Lỗi render video: ${exportException.localizedMessage ?: exportException.errorCodeName}",
                                    exportException
                                )
                            )
                        )
                    }
                }
            })
            .build()

        transformer.start(editedMediaItem, outputFile.absolutePath)

        val holder = ProgressHolder()
        progressScope.launch {
            while (isActive && continuation.isActive) {
                val state = transformer.getProgress(holder)
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    onProgress(holder.progress.coerceIn(0, 99))
                }
                delay(250)
            }
        }

        continuation.invokeOnCancellation {
            progressScope.cancel()
            transformer.cancel()
        }
    }
}
