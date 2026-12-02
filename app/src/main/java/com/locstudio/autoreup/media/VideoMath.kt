package com.locstudio.autoreup.media

import com.locstudio.autoreup.data.model.BrandConfig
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
        val innerHeightFraction: Float
    )

    /**
     * Computes a distortion-free content box centered inside a fixed 1080x1920 (9:16) canvas.
     * Content width never exceeds 900px (>= 90px left/right margins) and height never exceeds
     * 1920px; any remaining canvas space is rendered as pure black (#000000).
     */
    fun computeShortsSafeZoneLayout(sourceWidth: Int, sourceHeight: Int): ShortsSafeZoneLayout {
        val srcW = sourceWidth.coerceAtLeast(2).toFloat()
        val srcH = sourceHeight.coerceAtLeast(2).toFloat()
        val scale = minOf(
            SHORTS_SAFE_MAX_CONTENT_WIDTH.toFloat() / srcW,
            SHORTS_SAFE_MAX_CONTENT_HEIGHT.toFloat() / srcH
        )
        val exactInnerW = srcW * scale
        val exactInnerH = srcH * scale
        val widthFraction = (exactInnerW / SHORTS_OUTPUT_WIDTH.toFloat()).coerceIn(0.05f, 1f)
        val heightFraction = (exactInnerH / SHORTS_OUTPUT_HEIGHT.toFloat()).coerceIn(0.05f, 1f)
        return ShortsSafeZoneLayout(
            outputWidth = SHORTS_OUTPUT_WIDTH,
            outputHeight = SHORTS_OUTPUT_HEIGHT,
            innerWidthPx = exactInnerW.roundToInt().coerceIn(2, SHORTS_SAFE_MAX_CONTENT_WIDTH),
            innerHeightPx = exactInnerH.roundToInt().coerceIn(2, SHORTS_SAFE_MAX_CONTENT_HEIGHT),
            innerWidthFraction = widthFraction,
            innerHeightFraction = heightFraction
        )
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

    private fun makeEven(value: Int): Int {
        val clamped = value.coerceAtLeast(2)
        return if (clamped % 2 == 0) clamped else clamped - 1
    }
}
