package com.locstudio.autoreup

import com.locstudio.autoreup.data.model.WatermarkStyle
import com.locstudio.autoreup.data.model.WatermarkSubStyle
import com.locstudio.autoreup.media.WatermarkBitmapFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WatermarkBitmapFactoryTest {

    @Test
    fun `normalizes explicit two-line watermark text while keeping user casing`() {
        val (main, sub) = WatermarkBitmapFactory.normalizeWatermarkLines(
            mainText = "  Kênh Giải Trí  ",
            subText = "  mỗi ngày  "
        )
        assertEquals("Kênh Giải Trí", main)
        assertEquals("mỗi ngày", sub)
    }

    @Test
    fun `splits multiline main text cleanly when subText is blank`() {
        val (main, sub) = WatermarkBitmapFactory.normalizeWatermarkLines(
            mainText = "Audio Mix\nphiên bản mới",
            subText = ""
        )
        assertEquals("Audio Mix", main)
        assertEquals("phiên bản mới", sub)

        val (singleMain, singleSub) = WatermarkBitmapFactory.normalizeWatermarkLines(
            mainText = "@LocShorts",
            subText = "   "
        )
        assertEquals("@LocShorts", singleMain)
        assertEquals("", singleSub)
    }

    @Test
    fun `exposes diverse main and sub watermark styles for live preview selection`() {
        assertTrue(WatermarkStyle.entries.size >= 12)
        assertTrue(WatermarkSubStyle.entries.size >= 7)
        assertTrue(WatermarkStyle.entries.any { it == WatermarkStyle.NEON_3D_PURPLE })
        assertTrue(WatermarkStyle.entries.any { it == WatermarkStyle.GOLD_METALLIC_3D })
        assertTrue(WatermarkStyle.entries.any { it == WatermarkStyle.STREET_GRAFFITI })
        assertTrue(WatermarkSubStyle.entries.any { it == WatermarkSubStyle.NEON_BRUSH_GREEN })
        assertTrue(WatermarkSubStyle.entries.any { it == WatermarkSubStyle.SUBTITLE_BADGE })
    }
}
