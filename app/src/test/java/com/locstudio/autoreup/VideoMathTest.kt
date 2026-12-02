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

    @Test
    fun `computes 1080x1920 Shorts safe zone with max 900px width and zero aspect distortion`() {
        // 1080x1528 -> scaled proportionally to 900x1273 inside 1080x1920 (90px left/right margins)
        val medium = VideoMath.computeShortsSafeZoneLayout(1080, 1528)
        assertEquals(1080, medium.outputWidth)
        assertEquals(1920, medium.outputHeight)
        assertEquals(900, medium.innerWidthPx)
        assertEquals(1273, medium.innerHeightPx)
        assertEquals(900f / 1080f, medium.innerWidthFraction, 0.0001f)
        val renderedAspect = (medium.innerWidthFraction * 1080f) / (medium.innerHeightFraction * 1920f)
        assertEquals(1080f / 1528f, renderedAspect, 0.0001f)

        // 720x1280 (standard 9:16) -> 900x1600 inside 1080x1920
        val hd916 = VideoMath.computeShortsSafeZoneLayout(720, 1280)
        assertEquals(900, hd916.innerWidthPx)
        assertEquals(1600, hd916.innerHeightPx)

        // 1920x1080 (landscape 16:9) -> 900x506 centered inside 1080x1920
        val landscape = VideoMath.computeShortsSafeZoneLayout(1920, 1080)
        assertEquals(900, landscape.innerWidthPx)
        assertEquals(506, landscape.innerHeightPx)

        // Ultra-tall 540x1440 -> height capped cleanly at 1920, width stays <= 900
        val ultraTall = VideoMath.computeShortsSafeZoneLayout(540, 1440)
        assertEquals(1920, ultraTall.innerHeightPx)
        assertEquals(720, ultraTall.innerWidthPx)
        assertTrue(ultraTall.innerWidthPx <= 900)
    }
}
