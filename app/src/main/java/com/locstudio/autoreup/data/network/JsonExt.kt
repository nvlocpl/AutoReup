package com.locstudio.autoreup.data.network

import org.json.JSONObject

/**
 * Safely reads a JSON string property, returning empty string when the key is missing or explicit JSON null.
 * Avoids Android org.json's behavior where optString returns the literal "null" for JSON null values.
 */
fun JSONObject.optCleanString(key: String): String {
    if (isNull(key)) return ""
    val value = optString(key, "").trim()
    return if (value.equals("null", ignoreCase = true)) "" else value
}
