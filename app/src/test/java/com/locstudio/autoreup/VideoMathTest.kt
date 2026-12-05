package com.locstudio.autoreup

import com.locstudio.autoreup.data.model.BrandConfig
import com.locstudio.autoreup.data.model.VideoFramingMode
import com.locstudio.autoreup.data.model.WatermarkPosition
import com.locstudio.autoreup.media.FastAmbientBlurEffect
import com.locstudio.autoreup.media.VideoMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        assertFalse(ultraTall.useBlurBackground)
    }

    @Test
    fun `smart dual framing applies blur cushion for 9_16 and aspect-locked blur for other ratios`() {
        val vertical = VideoMath.computeShortsFramingLayout(1080, 1920, VideoFramingMode.SMART_BLUR_DUAL)
        assertEquals(1080, vertical.outputWidth)
        assertEquals(1920, vertical.outputHeight)
        assertEquals(972, vertical.innerWidthPx)
        assertEquals(1728, vertical.innerHeightPx)
        assertTrue(vertical.useBlurBackground)
        assertFalse(vertical.isFullBleed)

        val portrait34 = VideoMath.computeShortsFramingLayout(1080, 1528, VideoFramingMode.SMART_BLUR_DUAL)
        assertEquals(950, portrait34.innerWidthPx)
        assertEquals(1344, portrait34.innerHeightPx)
        assertTrue(portrait34.useBlurBackground)

        val square = VideoMath.computeShortsFramingLayout(1080, 1080, VideoFramingMode.SMART_BLUR_DUAL)
        assertEquals(950, square.innerWidthPx)
        assertEquals(950, square.innerHeightPx)
        assertTrue(square.useBlurBackground)

        val full916 = VideoMath.computeShortsFramingLayout(720, 1280, VideoFramingMode.FULL_9_16_BLUR_OTHERS)
        assertTrue(full916.isFullBleed)
        assertFalse(full916.useBlurBackground)
        assertEquals(1080, full916.innerWidthPx)
        assertEquals(1920, full916.innerHeightPx)

        val fullLandscape = VideoMath.computeShortsFramingLayout(1920, 1080, VideoFramingMode.FULL_9_16_BLUR_OTHERS)
        assertFalse(fullLandscape.isFullBleed)
        assertTrue(fullLandscape.useBlurBackground)
        assertEquals(980, fullLandscape.innerWidthPx)
        assertEquals(551, fullLandscape.innerHeightPx)
    }

    @Test
    fun `fast ambient blur computes aspect-locked sharp scales and cover background crops`() {
        // 9:16 source -> full cover crop (1f, 1f) and exact 90% sharp box (972x1728 / 1080x1920)
        val (cropX916, cropY916) = FastAmbientBlurEffect.computeCoverCropFactors(1080, 1920, 1080, 1920)
        assertEquals(1f, cropX916, 0.0001f)
        assertEquals(1f, cropY916, 0.0001f)
        val (sharpX916, sharpY916) = FastAmbientBlurEffect.computeSharpScaleFactors(1080, 1920, 972, 1728, 1080, 1920)
        assertEquals(0.90f, sharpX916, 0.0001f)
        assertEquals(0.90f, sharpY916, 0.0001f)

        // 16:9 landscape -> horizontal cover crop (< 1f) so blur fills 9:16 without stretch
        val (cropXWide, cropYWide) = FastAmbientBlurEffect.computeCoverCropFactors(1920, 1080, 1080, 1920)
        assertEquals((1080f / 1920f) / (1920f / 1080f), cropXWide, 0.0001f)
        assertEquals(1f, cropYWide, 0.0001f)
        val (sharpXWide, sharpYWide) = FastAmbientBlurEffect.computeSharpScaleFactors(1920, 1080, 950, 534, 1080, 1920)
        assertEquals(950f / 1080f, sharpXWide, 0.001f)
        assertEquals(534f / 1920f, sharpYWide, 0.001f)
    }

    @Test
    fun `high quality target bitrate scales up safely for 30fps, 60fps, and high-bitrate sources`() {
        val standard30 = VideoMath.computeHighQualityTargetBitrate(3_000_000, 1080, 1920, 30f)
        assertEquals(24_000_000, standard30)

        val smooth60 = VideoMath.computeHighQualityTargetBitrate(6_000_000, 1080, 1920, 60f)
        assertTrue(smooth60 in 36_000_000..38_000_000)

        val highSource = VideoMath.computeHighQualityTargetBitrate(15_000_000, 1080, 1920, 30f)
        assertEquals(38_000_000, highSource)
    }
}
