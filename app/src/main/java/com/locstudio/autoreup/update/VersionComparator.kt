package com.locstudio.autoreup.update

object VersionComparator {

    /**
     * Returns true if [remoteTag] represents a strictly newer version than [currentVersion].
     * Handles prefixes like "v1.0.12" and suffixes like "-beta".
     */
    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val remoteParts = parseParts(remoteTag)
        val currentParts = parseParts(currentVersion)
        if (remoteParts.isEmpty()) return false

        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    fun normalizeTag(raw: String): String {
        return raw.trim().removePrefix("v").removePrefix("V")
    }

    private fun parseParts(raw: String): List<Int> {
        val core = normalizeTag(raw).substringBefore('-')
        return core.split('.')
            .mapNotNull { segment ->
                segment.takeWhile { it.isDigit() }.toIntOrNull()
            }
    }
}
