package com.locstudio.autoreup.media

import kotlin.math.roundToInt

object VideoMath {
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

    private fun makeEven(value: Int): Int {
        val clamped = value.coerceAtLeast(2)
        return if (clamped % 2 == 0) clamped else clamped - 1
    }
}
