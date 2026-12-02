package com.locstudio.autoreup

import com.locstudio.autoreup.data.model.BrandConfig
import com.locstudio.autoreup.data.model.WatermarkPosition
import com.locstudio.autoreup.media.VideoMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoMathTest {

    @Test
    fun `swaps dimensions when rotation is 90 degrees and keeps even numbers`() {
        val (w, h) = VideoMath.computeEffectiveDisplaySize(1920, 1080, 90)
        assertEquals(1080, w)
        assertEquals(1920, h)
    }

    @Test
    fun `zoom 102 computes centered normalized crop extent`() {
        val half = VideoMath.computeZoomHalfExtent(102f)
        assertEquals(1f / 1.02f, half, 0.0001f)
    }

    @Test
    fun `resolves and clamps custom dragged watermark coordinates with NDC round-trip`() {
        val brand = BrandConfig(
            position = WatermarkPosition.CUSTOM,
            customCenterX = 0.99f,
            customCenterY = 0.01f
        )
        val (cx, cy) = VideoMath.resolveWatermarkCenterFraction(
            brand = brand,
            overlayWidthFraction = 0.30f,
            overlayHeightFraction = 0.08f
        )
        assertEquals(0.85f, cx, 0.0001f)
        assertEquals(0.04f, cy, 0.0001f)

        val (ndcX, ndcY) = VideoMath.centerFractionToNdc(0.5f, 0.5f)
        assertEquals(0f, ndcX, 0.0001f)
        assertEquals(0f, ndcY, 0.0001f)

        val (topLeftPresetX, topLeftPresetY) = VideoMath.resolveWatermarkCenterFraction(
            brand = BrandConfig(position = WatermarkPosition.TOP_LEFT),
            overlayWidthFraction = 0.30f,
            overlayHeightFraction = 0.08f
        )
        assertTrue(topLeftPresetX in 0.15f..0.25f)
        assertTrue(topLeftPresetY in 0.10f..0.18f)
    }
}
