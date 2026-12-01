package com.locstudio.autoreup.data.network

import android.content.Context
import com.locstudio.autoreup.data.model.DownloadedVideo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class TikTokDownloader(
    private val context: Context
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private data class ResolvedMedia(
        val downloadUrl: String,
        val title: String,
        val authorHandle: String,
        val durationSec: Int,
        val providerName: String,
        val isHd: Boolean
    )

    suspend fun downloadCleanVideo(
        rawInput: String,
        onStatus: (String) -> Unit,
        onProgress: (Int) -> Unit
    ): Result<DownloadedVideo> = withContext(Dispatchers.IO) {
        runCatching {
            val extractedUrl = TikTokUrlParser.extractTikTokUrl(rawInput)
                ?: throw IllegalArgumentException("Link không hợp lệ. Hãy dán link video TikTok.")

            onStatus("Đang giải mã link TikTok...")
            val resolvedUrl = resolveRedirectIfNeeded(extractedUrl)

            onStatus("Đang gọi API lấy bản gốc không logo...")
            val media = fetchFromProviders(resolvedUrl)

            onStatus("Đang tải video sạch (${media.providerName})...")
            val outputFile = downloadFileWithProgress(media.downloadUrl, onProgress)

            DownloadedVideo(
                sourceUrl = extractedUrl,
                resolvedUrl = resolvedUrl,
                localFilePath = outputFile.absolutePath,
                originalTitle = media.title,
                authorHandle = media.authorHandle,
                durationSec = media.durationSec,
                providerName = media.providerName,
                isHd = media.isHd
            )
        }.onFailure { if (it is CancellationException) throw it }
    }

    private fun resolveRedirectIfNeeded(url: String): String {
        if (!TikTokUrlParser.isShortLink(url)) return url
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                val finalUrl = response.request.url.toString()
                if (finalUrl.contains("tiktok.com")) finalUrl else url
            }
        } catch (_: Exception) {
            url
        }
    }

    private fun fetchFromProviders(targetUrl: String): ResolvedMedia {
        val errors = mutableListOf<String>()

        try {
            return queryTikWm(targetUrl)
        } catch (e: Exception) {
            errors += "TikWM: ${e.message}"
        }

        try {
            return queryTiklyDown(targetUrl)
        } catch (e: Exception) {
            errors += "TiklyDown: ${e.message}"
        }

        throw IllegalStateException(
            "Không tải được video từ các API miễn phí (${errors.joinToString(" | ")})"
        )
    }

    private fun queryTikWm(targetUrl: String): ResolvedMedia {
        val encoded = URLEncoder.encode(targetUrl, "UTF-8")
        val apiUrl = "https://www.tikwm.com/api/?url=$encoded&hd=1"
        val json = executeJsonGet(apiUrl)
        if (json.optInt("code", -1) != 0) {
            throw IllegalStateException(
                json.optCleanString("msg").ifBlank { "Lỗi phản hồi từ TikWM" }
            )
        }

        val data = json.optJSONObject("data")
            ?: throw IllegalStateException("TikWM không trả về dữ liệu video")

        val hdPlay = normalizeTikWmMediaUrl(data.optCleanString("hdplay"))
        val sdPlay = normalizeTikWmMediaUrl(data.optCleanString("play"))
        val chosenUrl = hdPlay.ifBlank { sdPlay }
        if (chosenUrl.isBlank()) {
            throw IllegalStateException("Video này có thể là ảnh trượt hoặc riêng tư")
        }

        val authorObj = data.optJSONObject("author")
        val author = authorObj?.optCleanString("unique_id").orEmpty().ifBlank {
            authorObj?.optCleanString("nickname").orEmpty()
        }

        return ResolvedMedia(
            downloadUrl = chosenUrl,
            title = data.optCleanString("title"),
            authorHandle = author,
            durationSec = data.optInt("duration", 0),
            providerName = "TikWM",
            isHd = hdPlay.isNotBlank()
        )
    }

    private fun normalizeTikWmMediaUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        return when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") -> "https://www.tikwm.com$trimmed"
            else -> trimmed
        }
    }

    private fun queryTiklyDown(targetUrl: String): ResolvedMedia {
        val encoded = URLEncoder.encode(targetUrl, "UTF-8")
        val apiUrl = "https://api.tiklydown.eu.org/api/download?url=$encoded"
        val json = executeJsonGet(apiUrl)

        val videoObj = json.optJSONObject("video")
        val chosenUrl = videoObj?.optCleanString("noWatermark")?.takeIf { it.isNotBlank() }
            ?: videoObj?.optCleanString("no_watermark")?.takeIf { it.isNotBlank() }
            ?: videoObj?.optCleanString("playAddr")?.takeIf { it.isNotBlank() }
            ?: json.optCleanString("play").takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("TiklyDown không có link không logo")

        val authorObj = json.optJSONObject("author")
        val author = authorObj?.optCleanString("unique_id").orEmpty().ifBlank {
            authorObj?.optCleanString("name").orEmpty()
        }

        return ResolvedMedia(
            downloadUrl = chosenUrl,
            title = json.optCleanString("title"),
            authorHandle = author,
            durationSec = videoObj?.optInt("duration", 0) ?: 0,
            providerName = "TiklyDown",
            isHd = true
        )
    }

    private fun executeJsonGet(url: String): JSONObject {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code}")
            }
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) {
                throw IllegalStateException("Phản hồi rỗng")
            }
            return JSONObject(body)
        }
    }

    private fun downloadFileWithProgress(
        mediaUrl: String,
        onProgress: (Int) -> Unit
    ): File {
        val downloadDir = File(context.cacheDir, "downloads").apply {
            mkdirs()
            cleanupOldCacheFiles(this)
        }
        val targetFile = File(downloadDir, "raw_${System.currentTimeMillis()}.mp4")

        val request = Request.Builder()
            .url(mediaUrl)
            .header("User-Agent", USER_AGENT)
            .header("Referer", "https://www.tiktok.com/")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Tải MP4 thất bại (HTTP ${response.code})")
            }
            val body = response.body ?: throw IllegalStateException("Không có dữ liệu video")
            val contentType = response.header("Content-Type").orEmpty().lowercase()
            if (contentType.contains("text/html")) {
                throw IllegalStateException("Link trả về trang HTML thay vì file MP4")
            }

            val totalBytes = body.contentLength()
            var downloadedBytes = 0L
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)

            body.byteStream().use { input ->
                FileOutputStream(targetFile).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        if (totalBytes > 0) {
                            val pct = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            onProgress(pct)
                        }
                    }
                    output.flush()
                }
            }
        }

        if (!targetFile.exists() || targetFile.length() < MIN_VALID_VIDEO_BYTES) {
            targetFile.delete()
            throw IllegalStateException("File tải về bị lỗi hoặc quá nhỏ")
        }
        onProgress(100)
        return targetFile
    }

    private fun cleanupOldCacheFiles(dir: File) {
        val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        files.drop(4).forEach { it.delete() }
    }

    private companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
        const val MIN_VALID_VIDEO_BYTES = 20_000L
    }
}
