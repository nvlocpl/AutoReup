package com.locstudio.autoreup.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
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
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.locstudio.autoreup.data.model.AntiDupConfig
import com.locstudio.autoreup.data.model.BrandConfig
import com.locstudio.autoreup.data.model.WatermarkPosition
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

        val (targetWidth, targetHeight) = withContext(Dispatchers.IO) {
            MediaStorageHelper.readEffectiveDimensions(inputFile)
        }
        val hasAudio = withContext(Dispatchers.IO) {
            hasAudioTrack(inputFile)
        }
        val exportDir = withContext(Dispatchers.IO) {
            MediaStorageHelper.getExportDir(context)
        }
        val outputFile = File(exportDir, "reup_${System.currentTimeMillis()}.mp4")
        if (outputFile.exists()) outputFile.delete()

        val safeWatermark = withContext(Dispatchers.Default) {
            val rawWatermark = WatermarkBitmapFactory.createWatermarkBitmap(brand, targetWidth, context)
            rawWatermark?.let { bmp ->
                if (bmp.config != Bitmap.Config.ARGB_8888 || bmp.isMutable) {
                    bmp.copy(Bitmap.Config.ARGB_8888, false)
                } else {
                    bmp
                }
            }
        }

        val preferredHdrMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL
        } else {
            Composition.HDR_MODE_EXPERIMENTAL_FORCE_INTERPRET_HDR_AS_SDR
        }

        val primaryComposition = buildComposition(
            inputFile = inputFile,
            targetWidth = targetWidth,
            targetHeight = targetHeight,
            hasAudio = hasAudio,
            antiDup = antiDup,
            brand = brand,
            watermarkBitmap = safeWatermark,
            includeAntiDupShaders = true,
            hdrMode = preferredHdrMode
        )

        val primaryResult = runCatching {
            withContext(Dispatchers.Main) {
                runTransformerOnMain(primaryComposition, outputFile, onProgress)
            }
        }

        if (primaryResult.isFailure) {
            val primaryError = primaryResult.exceptionOrNull()
            if (primaryError is CancellationException) throw primaryError

            // Fallback pass: force SDR interpretation & simplify multi-shader chain while preserving
            // the brand watermark overlay so devices with strict GL drivers or HDR videos succeed.
            if (outputFile.exists()) outputFile.delete()
            onProgress(5)

            val compatComposition = buildComposition(
                inputFile = inputFile,
                targetWidth = targetWidth,
                targetHeight = targetHeight,
                hasAudio = hasAudio,
                antiDup = antiDup,
                brand = brand,
                watermarkBitmap = safeWatermark,
                includeAntiDupShaders = false,
                hdrMode = Composition.HDR_MODE_EXPERIMENTAL_FORCE_INTERPRET_HDR_AS_SDR
            )
            withContext(Dispatchers.Main) {
                runTransformerOnMain(compatComposition, outputFile, onProgress)
            }
        }

        // Video stays strictly in app-private cache until the user explicitly confirms Download.
        val shareUri = MediaStorageHelper.getShareUri(context, outputFile)

        ProcessOutput(
            outputFile = outputFile,
            shareUri = shareUri,
            width = targetWidth,
            height = targetHeight
        )
    }.onFailure { if (it is CancellationException) throw it }

    @OptIn(UnstableApi::class)
    private fun buildComposition(
        inputFile: File,
        targetWidth: Int,
        targetHeight: Int,
        hasAudio: Boolean,
        antiDup: AntiDupConfig,
        brand: BrandConfig,
        watermarkBitmap: Bitmap?,
        includeAntiDupShaders: Boolean,
        hdrMode: Int
    ): Composition {
        val videoEffects = buildList<Effect> {
            var hasPresentation = false
            if (includeAntiDupShaders && antiDup.enabled) {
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
                    hasPresentation = true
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

            if (watermarkBitmap != null) {
                if (!hasPresentation) {
                    add(
                        Presentation.createForWidthAndHeight(
                            targetWidth,
                            targetHeight,
                            Presentation.LAYOUT_SCALE_TO_FIT
                        )
                    )
                }
                val alpha = (brand.opacityPercent.coerceIn(10, 100) / 100f)
                val settingsBuilder = StaticOverlaySettings.Builder()
                    .setAlphaScale(alpha)
                if (brand.position == WatermarkPosition.CUSTOM) {
                    val fracW = watermarkBitmap.width.toFloat() / targetWidth.coerceAtLeast(1).toFloat()
                    val fracH = watermarkBitmap.height.toFloat() / targetHeight.coerceAtLeast(1).toFloat()
                    val (centerX, centerY) = VideoMath.clampWatermarkCenter(
                        rawX = brand.customCenterX,
                        rawY = brand.customCenterY,
                        overlayWidthFraction = fracW,
                        overlayHeightFraction = fracH
                    )
                    val (ndcX, ndcY) = VideoMath.centerFractionToNdc(centerX, centerY)
                    settingsBuilder
                        .setOverlayFrameAnchor(0f, 0f)
                        .setBackgroundFrameAnchor(ndcX, ndcY)
                } else {
                    settingsBuilder
                        .setOverlayFrameAnchor(brand.position.overlayAnchorX, brand.position.overlayAnchorY)
                        .setBackgroundFrameAnchor(brand.position.bgAnchorX, brand.position.bgAnchorY)
                }
                val overlay = BitmapOverlay.createStaticBitmapOverlay(watermarkBitmap, settingsBuilder.build())
                add(OverlayEffect(listOf<TextureOverlay>(overlay)))
            }
        }

        val mediaItem = MediaItem.fromUri(Uri.fromFile(inputFile))
        val editedBuilder = EditedMediaItem.Builder(mediaItem)
            .setEffects(Effects(emptyList(), videoEffects))

        if (includeAntiDupShaders && hasAudio && antiDup.enabled && abs(antiDup.speedMultiplier - 1.0f) > 0.002f) {
            val targetSpeed = antiDup.speedMultiplier.coerceIn(0.8f, 1.5f)
            editedBuilder.setSpeed(object : SpeedProvider {
                override fun getSpeed(presentationTimeUs: Long): Float = targetSpeed
                override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
            })
        }

        val trackTypes = if (hasAudio) {
            setOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO)
        } else {
            setOf(C.TRACK_TYPE_VIDEO)
        }

        val sequence = EditedMediaItemSequence.Builder(trackTypes)
            .addItem(editedBuilder.build())
            .build()

        return Composition.Builder(sequence)
            .setHdrMode(hdrMode)
            .build()
    }

    private fun hasAudioTrack(file: File): Boolean {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            (0 until extractor.trackCount).any { i ->
                extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            }
        } catch (_: Exception) {
            true
        } finally {
            runCatching { extractor.release() }
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun runTransformerOnMain(
        composition: Composition,
        outputFile: File,
        onProgress: (Int) -> Unit
    ) = suspendCancellableCoroutine<Unit> { continuation ->
        val progressScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setEnableFallback(true)
            .build()

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setEncoderFactory(encoderFactory)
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
                        val rootMsg = generateSequence<Throwable>(exportException) { it.cause }
                            .mapNotNull { it.message?.takeIf(String::isNotBlank) }
                            .lastOrNull()
                        val detail = listOfNotNull(exportException.errorCodeName, rootMsg)
                            .distinct()
                            .joinToString(" • ")
                        continuation.resumeWith(
                            Result.failure(
                                IllegalStateException(
                                    "Lỗi render video ($detail)",
                                    exportException
                                )
                            )
                        )
                    }
                }
            })
            .build()

        transformer.start(composition, outputFile.absolutePath)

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
