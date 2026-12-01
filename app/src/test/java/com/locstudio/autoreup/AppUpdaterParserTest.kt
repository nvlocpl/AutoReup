package com.locstudio.autoreup

import com.locstudio.autoreup.update.AppUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppUpdaterParserTest {

    @Test
    fun `extracts release tag from web JSON response or redirected URL`() {
        val jsonTag = AppUpdater.parseWebLatestTag(
            responseBody = """{"id":464556541,"tag_name":"v1.0.4"}""",
            finalUrl = "https://github.com/nvlocpl/AutoReup/releases/tag/v1.0.4"
        )
        assertEquals("v1.0.4", jsonTag)

        val urlOnlyTag = AppUpdater.parseWebLatestTag(
            responseBody = "<html>redirected</html>",
            finalUrl = "https://github.com/nvlocpl/AutoReup/releases/tag/v1.0.5?foo=bar"
        )
        assertEquals("v1.0.5", urlOnlyTag)

        val noReleaseTag = AppUpdater.parseWebLatestTag(
            responseBody = "",
            finalUrl = "https://github.com/nvlocpl/AutoReup/releases"
        )
        assertEquals("", noReleaseTag)
    }

    @Test
    fun `extracts apk download URL from expanded_assets HTML while ignoring source archives`() {
        val html = """
            <ul>
              <li><a href="/nvlocpl/AutoReup/archive/refs/tags/v1.0.4.zip">Source</a></li>
              <li>
                <a href="/nvlocpl/AutoReup/releases/download/v1.0.4/AutoReup-v1.0.4.apk" rel="nofollow">
                  <span class="text-bold">AutoReup-v1.0.4.apk</span>
                </a>
              </li>
            </ul>
        """.trimIndent()

        val parsed = AppUpdater.parseApkAssetFromExpandedAssets(html)
        assertEquals(
            "https://github.com/nvlocpl/AutoReup/releases/download/v1.0.4/AutoReup-v1.0.4.apk",
            parsed?.downloadUrl
        )
        assertEquals("AutoReup-v1.0.4.apk", parsed?.fileName)

        assertNull(
            AppUpdater.parseApkAssetFromExpandedAssets(
                """<a href="/nvlocpl/AutoReup/archive/refs/tags/v1.0.4.zip">Source</a>"""
            )
        )
    }
}
