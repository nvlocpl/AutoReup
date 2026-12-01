package com.locstudio.autoreup.data.network

object TikTokUrlParser {
    private val urlRegex = Regex(
        """https?://(?:(?:www|m|vt|vm|t)\.)?tiktok\.com/[^\s"'<>]+""",
        RegexOption.IGNORE_CASE
    )

    fun extractTikTokUrl(rawInput: String?): String? {
        if (rawInput.isNullOrBlank()) return null
        val match = urlRegex.find(rawInput.trim()) ?: return null
        return match.value.trimEnd('.', ',', ';', ')', ']', '!')
    }

    fun isShortLink(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("vt.tiktok.com") ||
            lower.contains("vm.tiktok.com") ||
            lower.contains("tiktok.com/t/")
    }
}
