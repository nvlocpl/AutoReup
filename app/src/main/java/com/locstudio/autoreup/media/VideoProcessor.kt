package com.locstudio.autoreup.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaCodecInfo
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
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Contrast
import androidx.media3.effect.Crop
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.AudioEncoderSettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.locstudio.autoreup.data.model.AntiDupConfig
import com.locstudio.autoreup.data.model.BrandConfig
import com.locstudio.autoreup.data.model.VideoFramingMode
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
        framingMode: VideoFramingMode = VideoFramingMode.SMART_BLUR_DUAL,
        onProgress: (Int) -> Unit
    ): Result<ProcessOutput> = runCatching {
        val inputFile = File(inputFilePath)
        require(inputFile.exists()) { "Không tìm thấy video gốc để xử lý" }

        val (sourceWidth, sourceHeight) = withContext(Dispatchers.IO) {
            MediaStorageHelper.readEffectiveDimensions(inputFile)
        }
        val framingLayout = VideoMath.computeShortsFramingLayout(
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
            mode = framingMode
        )
        val outputWidth = framingLayout.outputWidth
        val outputHeight = framingLayout.outputHeight

        val sourceInfo = withContext(Dispatchers.IO) {
            inspectSourceMediaInfo(inputFile)
        }
        val targetBitrateBps = VideoMath.computeHighQualityTargetBitrate(
            sourceBitrateBps = sourceInfo.videoBitrateBps,
            outputWidth = outputWidth,
            outputHeight = outputHeight,
            frameRate = sourceInfo.frameRate
        )
        val hasAudio = sourceInfo.hasAudio
        val exportDir = withContext(Dispatchers.IO) {
            MediaStorageHelper.getExportDir(context)
        }
        val outputFile = File(exportDir, "reup_${System.currentTimeMillis()}.mp4")
        if (outputFile.exists()) outputFile.delete()

        val safeWatermark = withContext(Dispatchers.Default) {
            val rawWatermark = WatermarkBitmapFactory.createWatermarkBitmap(brand, outputWidth, context)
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
            outputWidth = outputWidth,
            outputHeight = outputHeight,
            hasAudio = hasAudio,
            antiDup = antiDup,
            brand = brand,
            framingMode = framingMode,
            framingLayout = framingLayout,
            watermarkBitmap = safeWatermark,
            includeAntiDupShaders = true,
            hdrMode = preferredHdrMode
        )

        val primaryResult = runCatching {
            withContext(Dispatchers.Main) {
                runTransformerOnMain(
                    composition = primaryComposition,
                    outputFile = outputFile,
                    targetBitrateBps = targetBitrateBps,
                    enableHighQualityEncoder = true,
                    onProgress = onProgress
                )
            }
        }

        if (primaryResult.isFailure) {
            val primaryError = primaryResult.exceptionOrNull()
            if (primaryError is CancellationException) throw primaryError

            // Fallback pass: force SDR interpretation & fall back to lightweight Matrix framing
            // while keeping the exact 1080x1920 Safe Zone framing and brand watermark.
            if (outputFile.exists()) outputFile.delete()
            onProgress(5)

            val compatComposition = buildComposition(
                inputFile = inputFile,
                outputWidth = outputWidth,
                outputHeight = outputHeight,
                hasAudio = hasAudio,
                antiDup = antiDup,
                brand = brand,
                framingMode = framingMode,
                framingLayout = framingLayout,
                watermarkBitmap = safeWatermark,
                includeAntiDupShaders = false,
                hdrMode = Composition.HDR_MODE_EXPERIMENTAL_FORCE_INTERPRET_HDR_AS_SDR
            )
            withContext(Dispatchers.Main) {
                runTransformerOnMain(
                    composition = compatComposition,
                    outputFile = outputFile,
                    targetBitrateBps = targetBitrateBps,
                    enableHighQualityEncoder = false,
                    onProgress = onProgress
                )
            }
        }

        // Video stays strictly in app-private cache until the user explicitly confirms Download.
        val shareUri = MediaStorageHelper.getShareUri(context, outputFile)

        ProcessOutput(
            outputFile = outputFile,
            shareUri = shareUri,
            width = outputWidth,
            height = outputHeight
        )
    }.onFailure { if (it is CancellationException) throw it }

    /**
     * Fallback/black-bar safe framing MatrixTransformation centering source content inside 1080x1920.
     */
    @OptIn(UnstableApi::class)
    private class ShortsSafeZoneEffect(
        private val framingMode: VideoFramingMode
    ) : MatrixTransformation {
        private val matrix = Matrix()

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            val layout = VideoMath.computeShortsFramingLayout(inputWidth, inputHeight, framingMode)
            matrix.reset()
            matrix.setScale(layout.innerWidthFraction, layout.innerHeightFraction)
            return Size(layout.outputWidth, layout.outputHeight)
        }

        override fun getGlTextureMinFilter(): Int = C.TEXTURE_MIN_FILTER_LINEAR

        override fun getMatrix(presentationTimeUs: Long): Matrix = matrix

        override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean = false
    }

    @OptIn(UnstableApi::class)
    private fun buildComposition(
        inputFile: File,
        outputWidth: Int,
        outputHeight: Int,
        hasAudio: Boolean,
        antiDup: AntiDupConfig,
        brand: BrandConfig,
        framingMode: VideoFramingMode,
        framingLayout: VideoMath.ShortsSafeZoneLayout,
        watermarkBitmap: Bitmap?,
        includeAntiDupShaders: Boolean,
        hdrMode: Int
    ): Composition {
        val videoEffects = buildList<Effect> {
            if (includeAntiDupShaders && antiDup.enabled) {
                if (antiDup.zoomPercent > 100.1f) {
                    val half = VideoMath.computeZoomHalfExtent(antiDup.zoomPercent)
                    add(Crop(-half, half, -half, half))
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

            when {
                includeAntiDupShaders -> {
                    val preW = if (framingLayout.isFullBleed) outputWidth else VideoMath.makeEven(framingLayout.innerWidthPx)
                    val preH = if (framingLayout.isFullBleed) outputHeight else VideoMath.makeEven(framingLayout.innerHeightPx)
                    add(
                        FastAmbientBlurEffect(
                            outputWidth = outputWidth,
                            outputHeight = outputHeight,
                            innerBoxWidth = preW,
                            innerBoxHeight = preH,
                            useBlurBackground = framingLayout.useBlurBackground
                        )
                    )
                }
                framingLayout.isFullBleed -> {
                    add(
                        Presentation.createForWidthAndHeight(
                            outputWidth,
                            outputHeight,
                            Presentation.LAYOUT_SCALE_TO_FIT
                        )
                    )
                }
                else -> {
                    add(ShortsSafeZoneEffect(framingMode))
                }
            }

            if (watermarkBitmap != null) {
                val alpha = (brand.opacityPercent.coerceIn(10, 100) / 100f)
                val settingsBuilder = StaticOverlaySettings.Builder()
                    .setAlphaScale(alpha)
                if (brand.position == WatermarkPosition.CUSTOM) {
                    val fracW = watermarkBitmap.width.toFloat() / outputWidth.coerceAtLeast(1).toFloat()
                    val fracH = watermarkBitmap.height.toFloat() / outputHeight.coerceAtLeast(1).toFloat()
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

    private data class SourceMediaInfo(
        val hasAudio: Boolean,
        val videoBitrateBps: Int,
        val frameRate: Float
    )

    private fun inspectSourceMediaInfo(file: File): SourceMediaInfo {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            var hasAudio = false
            var videoBitrate = 0
            var frameRate = 30f
            var durationUs = 0L

            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    hasAudio = true
                } else if (mime.startsWith("video/") && videoBitrate == 0) {
                    if (fmt.containsKey(MediaFormat.KEY_BIT_RATE)) {
                        videoBitrate = runCatching { fmt.getInteger(MediaFormat.KEY_BIT_RATE) }.getOrDefault(0)
                    }
                    if (fmt.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        frameRate = runCatching { fmt.getFloat(MediaFormat.KEY_FRAME_RATE) }.getOrNull()
                            ?: runCatching { fmt.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }.getOrNull()
                            ?: 30f
                    }
                    if (fmt.containsKey(MediaFormat.KEY_DURATION)) {
                        durationUs = runCatching { fmt.getLong(MediaFormat.KEY_DURATION) }.getOrDefault(0L)
                    }
                }
            }

            if (videoBitrate <= 0 && durationUs > 0L && file.length() > 0L) {
                val estBps = (file.length() * 8_000_000L / durationUs).coerceIn(0L, 40_000_000L).toInt()
                videoBitrate = estBps
            }

            SourceMediaInfo(
                hasAudio = hasAudio,
                videoBitrateBps = videoBitrate,
                frameRate = frameRate.coerceIn(15f, 120f)
            )
        } catch (_: Exception) {
            SourceMediaInfo(hasAudio = true, videoBitrateBps = 0, frameRate = 30f)
        } finally {
            runCatching { extractor.release() }
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun runTransformerOnMain(
        composition: Composition,
        outputFile: File,
        targetBitrateBps: Int,
        enableHighQualityEncoder: Boolean,
        onProgress: (Int) -> Unit
    ) = suspendCancellableCoroutine<Unit> { continuation ->
        val progressScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

        val encoderFactory = if (enableHighQualityEncoder) {
            val videoSettings = VideoEncoderSettings.Builder()
                .setBitrate(targetBitrateBps)
                .setBitrateMode(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
                .setiFrameIntervalSeconds(1.0f)
                .build()
            val audioSettings = AudioEncoderSettings.Builder()
                .setBitrate(192_000)
                .build()
            DefaultEncoderFactory.Builder(context)
                .setRequestedVideoEncoderSettings(videoSettings)
                .setRequestedAudioEncoderSettings(audioSettings)
                .setEnableFallback(true)
                .build()
        } else {
            DefaultEncoderFactory.Builder(context)
                .setEnableFallback(true)
                .build()
        }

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
            var lastReportedPct = -1
            while (isActive && continuation.isActive) {
                val state = transformer.getProgress(holder)
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    val pct = holder.progress.coerceIn(0, 99)
                    if (pct != lastReportedPct) {
                        lastReportedPct = pct
                        onProgress(pct)
                    }
                }
                delay(300)
            }
        }

        continuation.invokeOnCancellation {
            progressScope.cancel()
            transformer.cancel()
        }
    }
}
