package com.locstudio.autoreup.media

import com.locstudio.autoreup.data.model.BrandConfig
import com.locstudio.autoreup.data.model.VideoFramingMode
import com.locstudio.autoreup.data.model.WatermarkPosition
import kotlin.math.roundToInt

object VideoMath {

    const val SHORTS_OUTPUT_WIDTH = 1080
    const val SHORTS_OUTPUT_HEIGHT = 1920
    const val SHORTS_SAFE_MAX_CONTENT_WIDTH = 900
    const val SHORTS_SAFE_MAX_CONTENT_HEIGHT = 1920

    data class ShortsSafeZoneLayout(
        val outputWidth: Int = SHORTS_OUTPUT_WIDTH,
        val outputHeight: Int = SHORTS_OUTPUT_HEIGHT,
        val innerWidthPx: Int,
        val innerHeightPx: Int,
        val innerWidthFraction: Float,
        val innerHeightFraction: Float,
        val useBlurBackground: Boolean = false,
        val isFullBleed: Boolean = false
    )

    /**
     * Computes distortion-free inner video framing inside a fixed 1080x1920 (9:16) container
     * tailored to prevent YouTube Shorts auto-zoom/cropping while staying clean on TikTok.
     */
    fun computeShortsFramingLayout(
        sourceWidth: Int,
        sourceHeight: Int,
        mode: VideoFramingMode
    ): ShortsSafeZoneLayout {
        val srcW = sourceWidth.coerceAtLeast(2).toFloat()
        val srcH = sourceHeight.coerceAtLeast(2).toFloat()
        val aspect = srcW / srcH
        val isNearVertical916 = aspect in 0.52f..0.61f

        val (maxInnerW, maxInnerH, useBlur) = when (mode) {
            VideoFramingMode.SMART_BLUR_DUAL -> {
                if (isNearVertical916) {
                    // Gently pull 9:16 inward (~90% -> 972x1728) over ambient blurred video edges so
                    // 20:9 YouTube Shorts zoom only crops blurred edges while looking full on TikTok.
                    Triple(972f, 1728f, true)
                } else {
                    // Non-9:16 sources (3:4, 4:5, 1:1, 16:9, 1080x1528) keep full width/height inside
                    // safe margins over ambient blur instead of harsh black borders or Shorts zoom crop.
                    Triple(950f, 1728f, true)
                }
            }
            VideoFramingMode.FULL_9_16_BLUR_OTHERS -> {
                if (isNearVertical916) {
                    Triple(SHORTS_OUTPUT_WIDTH.toFloat(), SHORTS_OUTPUT_HEIGHT.toFloat(), false)
                } else {
                    Triple(980f, 1800f, true)
                }
            }
            VideoFramingMode.SAFE_BLACK_BOX -> {
                Triple(SHORTS_SAFE_MAX_CONTENT_WIDTH.toFloat(), SHORTS_SAFE_MAX_CONTENT_HEIGHT.toFloat(), false)
            }
        }

        val scale = minOf(maxInnerW / srcW, maxInnerH / srcH)
        val exactInnerW = srcW * scale
        val exactInnerH = srcH * scale
        val widthFraction = (exactInnerW / SHORTS_OUTPUT_WIDTH.toFloat()).coerceIn(0.05f, 1f)
        val heightFraction = (exactInnerH / SHORTS_OUTPUT_HEIGHT.toFloat()).coerceIn(0.05f, 1f)
        val innerW = exactInnerW.roundToInt().coerceIn(2, SHORTS_OUTPUT_WIDTH)
        val innerH = exactInnerH.roundToInt().coerceIn(2, SHORTS_OUTPUT_HEIGHT)
        val fullBleed = !useBlur && innerW >= SHORTS_OUTPUT_WIDTH - 4 && innerH >= SHORTS_OUTPUT_HEIGHT - 8

        return ShortsSafeZoneLayout(
            outputWidth = SHORTS_OUTPUT_WIDTH,
            outputHeight = SHORTS_OUTPUT_HEIGHT,
            innerWidthPx = if (fullBleed) SHORTS_OUTPUT_WIDTH else innerW,
            innerHeightPx = if (fullBleed) SHORTS_OUTPUT_HEIGHT else innerH,
            innerWidthFraction = if (fullBleed) 1f else widthFraction,
            innerHeightFraction = if (fullBleed) 1f else heightFraction,
            useBlurBackground = useBlur && !fullBleed,
            isFullBleed = fullBleed
        )
    }

    fun computeShortsSafeZoneLayout(sourceWidth: Int, sourceHeight: Int): ShortsSafeZoneLayout {
        return computeShortsFramingLayout(sourceWidth, sourceHeight, VideoFramingMode.SAFE_BLACK_BOX)
    }

    /**
     * Resolves display dimensions after applying rotation metadata, capped at 1080p on the long edge
     * and rounded to even integers so hardware H.264 encoders accept the output dimensions.
     */
    fun computeEffectiveDisplaySize(
        rawWidth: Int,
        rawHeight: Int,
        rotationDegrees: Int,
        maxLongEdge: Int = 1920
    ): Pair<Int, Int> {
        val safeW = if (rawWidth > 0) rawWidth else 1080
        val safeH = if (rawHeight > 0) rawHeight else 1920

        val (rotatedW, rotatedH) = if (rotationDegrees == 90 || rotationDegrees == 270) {
            safeH to safeW
        } else {
            safeW to safeH
        }

        val longEdge = maxOf(rotatedW, rotatedH)
        val scale = if (longEdge > maxLongEdge) maxLongEdge.toFloat() / longEdge.toFloat() else 1f

        val scaledW = makeEven((rotatedW * scale).roundToInt())
        val scaledH = makeEven((rotatedH * scale).roundToInt())
        return scaledW to scaledH
    }

    /**
     * Converts a zoom percentage (e.g., 102f for 102%) into the normalized half-extent in [-1, 1]
     * for Media3 Crop(-half, half, -half, half).
     */
    fun computeZoomHalfExtent(zoomPercent: Float): Float {
        val factor = (zoomPercent.coerceIn(100f, 130f)) / 100f
        return (1f / factor).coerceIn(0.5f, 1f)
    }

    /**
     * Clamps normalized watermark center coordinates in [0..1] top-down screen space so the
     * full overlay bitmap remains strictly inside the video frame without clipped edges.
     */
    fun clampWatermarkCenter(
        rawX: Float,
        rawY: Float,
        overlayWidthFraction: Float,
        overlayHeightFraction: Float
    ): Pair<Float, Float> {
        val halfW = (overlayWidthFraction / 2f).coerceIn(0.02f, 0.48f)
        val halfH = (overlayHeightFraction / 2f).coerceIn(0.02f, 0.48f)
        return rawX.coerceIn(halfW, 1f - halfW) to rawY.coerceIn(halfH, 1f - halfH)
    }

    /**
     * Resolves the normalized overlay center fraction [0..1] matching either a preset anchor
     * or the user's custom dragged coordinates so Preview UI and Media3 export align 1:1.
     */
    fun resolveWatermarkCenterFraction(
        brand: BrandConfig,
        overlayWidthFraction: Float,
        overlayHeightFraction: Float
    ): Pair<Float, Float> {
        val (rawX, rawY) = if (brand.position == WatermarkPosition.CUSTOM) {
            brand.customCenterX to brand.customCenterY
        } else {
            val anchorNormX = (brand.position.bgAnchorX + 1f) / 2f
            val anchorNormY = (1f - brand.position.bgAnchorY) / 2f
            val centerX = anchorNormX - (brand.position.overlayAnchorX * (overlayWidthFraction / 2f))
            val centerY = anchorNormY + (brand.position.overlayAnchorY * (overlayHeightFraction / 2f))
            centerX to centerY
        }
        return clampWatermarkCenter(rawX, rawY, overlayWidthFraction, overlayHeightFraction)
    }

    /**
     * Converts normalized [0..1] top-down video center into Media3 OpenGL NDC [-1..1]
     * where +Y points upward, paired with overlayFrameAnchor(0f, 0f).
     */
    fun centerFractionToNdc(centerX: Float, centerY: Float): Pair<Float, Float> {
        val ndcX = (centerX.coerceIn(0f, 1f) * 2f) - 1f
        val ndcY = 1f - (centerY.coerceIn(0f, 1f) * 2f)
        return ndcX to ndcY
    }

    fun makeEven(value: Int): Int {
        val clamped = value.coerceAtLeast(2)
        return if (clamped % 2 == 0) clamped else clamped - 1
    }

    /**
     * Computes a generous hardware H.264 VBR target bitrate (`24..38 Mbps` for `1080x1920`) so
     * re-encoded frames preserve fine facial, hair, and text details without compression blur.
     */
    fun computeHighQualityTargetBitrate(
        sourceBitrateBps: Int,
        outputWidth: Int = SHORTS_OUTPUT_WIDTH,
        outputHeight: Int = SHORTS_OUTPUT_HEIGHT,
        frameRate: Float = 30f
    ): Int {
        val areaScale = ((outputWidth.toLong() * outputHeight.toLong()).toFloat() /
            (SHORTS_OUTPUT_WIDTH * SHORTS_OUTPUT_HEIGHT).toFloat()).coerceIn(0.6f, 1.5f)
        val fpsScale = (frameRate.takeIf { it > 0f } ?: 30f).div(30f).coerceIn(1.0f, 1.6f)
        val baseTarget = (24_000_000f * areaScale * fpsScale).roundToInt()
        val boostedSource = if (sourceBitrateBps > 0) {
            (sourceBitrateBps.toLong() * 3L).coerceAtMost(38_000_000L).toInt()
        } else {
            0
        }
        return maxOf(baseTarget, boostedSource).coerceIn(18_000_000, 38_000_000)
    }
}
