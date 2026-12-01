package com.locstudio.autoreup.publish

import com.locstudio.autoreup.data.model.CaptionConfig

object CaptionProcessor {
    private val hashtagRegex = Regex("""#[\p{L}\p{N}_]+""")
    private val mentionRegex = Regex("""@[\p{L}\p{N}._]+""")
    private val multiSpaceRegex = Regex("""[ \t]{2,}""")
    private val multiNewlineRegex = Regex("""\n{3,}""")

    fun buildFinalCaption(rawTitle: String, config: CaptionConfig): String {
        var cleaned = rawTitle.trim()

        if (config.stripOldHashtags) {
            cleaned = hashtagRegex.replace(cleaned, "")
        }
        if (config.stripMentions) {
            cleaned = mentionRegex.replace(cleaned, "")
        }

        cleaned = cleaned
            .lines()
            .map { line -> multiSpaceRegex.replace(line, " ").trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")

        cleaned = multiNewlineRegex.replace(cleaned, "\n\n").trim()

        val normalizedTags = normalizeHashtags(config.defaultHashtags)
        return when {
            cleaned.isBlank() && normalizedTags.isBlank() -> ""
            cleaned.isBlank() -> normalizedTags
            normalizedTags.isBlank() -> cleaned
            else -> "$cleaned\n\n$normalizedTags"
        }
    }

    fun normalizeHashtags(rawTags: String): String {
        return rawTags
            .trim()
            .split(Regex("""\s+"""))
            .filter { it.isNotBlank() }
            .map { token -> if (token.startsWith("#")) token else "#$token" }
            .distinctBy { it.lowercase() }
            .joinToString(" ")
    }
}
