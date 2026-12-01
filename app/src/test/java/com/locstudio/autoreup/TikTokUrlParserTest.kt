package com.locstudio.autoreup

import com.locstudio.autoreup.data.network.TikTokUrlParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TikTokUrlParserTest {

    @Test
    fun `extracts short link from full tiktok share text`() {
        val shareText = "Check out this funny clip! https://vt.tiktok.com/ZSY123abc/ @creator"
        val extracted = TikTokUrlParser.extractTikTokUrl(shareText)
        assertEquals("https://vt.tiktok.com/ZSY123abc/", extracted)
        assertTrue(TikTokUrlParser.isShortLink(extracted!!))
    }

    @Test
    fun `extracts standard desktop tiktok link and strips trailing punctuation`() {
        val input = "Xem ngay (https://www.tiktok.com/@loc/video/7142393816136437018?is_from_webapp=1)."
        val extracted = TikTokUrlParser.extractTikTokUrl(input)
        assertEquals(
            "https://www.tiktok.com/@loc/video/7142393816136437018?is_from_webapp=1",
            extracted
        )
        assertFalse(TikTokUrlParser.isShortLink(extracted!!))
    }

    @Test
    fun `returns null for unrelated url`() {
        assertNull(TikTokUrlParser.extractTikTokUrl("https://youtube.com/shorts/abc"))
    }
}
