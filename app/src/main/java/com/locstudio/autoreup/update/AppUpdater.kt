package com.locstudio.autoreup.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.locstudio.autoreup.data.model.AppReleaseInfo
import com.locstudio.autoreup.data.network.optCleanString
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

class AppUpdater(private val context: Context) {

    internal data class ParsedWebApkAsset(
        val downloadUrl: String,
        val fileName: String
    )

    companion object {
        private val APK_ASSET_HREF_REGEX = Regex(
            pattern = "href\\s*=\\s*[\"']([^\"']*?/releases/download/[^\"']+?\\.apk)[\"']",
            options = setOf(RegexOption.IGNORE_CASE)
        )
        private val MARKDOWN_LINK_REGEX = Regex("\\[([^\\]]+)]\\([^)]+\\)")
        private val COMMIT_HASH_REGEX = Regex("\\b[0-9a-f]{7,40}\\b", RegexOption.IGNORE_CASE)
        private val NOISE_LINE_PREFIXES = listOf(
            "bản build tự động",
            "mở app autoreup",
            "full changelog",
            "what's changed",
            "new contributors"
        )

        internal fun sanitizeReleaseNotes(rawBody: String, tagName: String): String {
            val cleanedLines = rawBody
                .replace("\r\n", "\n")
                .lineSequence()
                .map { rawLine ->
                    var line = rawLine.trim()
                    line = MARKDOWN_LINK_REGEX.replace(line, "$1")
                    line = line
                        .replace("`", "")
                        .replace("**", "")
                        .replace("__", "")
                        .trimStart('#', '*', '-', '•', ' ')
                        .trim()
                    if (line.startsWith("'") && line.endsWith("'") && line.length >= 2) {
                        line = line.substring(1, line.length - 1).trim()
                    }
                    line
                }
                .filter { line ->
                    if (line.isBlank()) return@filter false
                    val lower = line.lowercase()
                    if (NOISE_LINE_PREFIXES.any { lower.startsWith(it) }) return@filter false
                    if (lower.startsWith("http://") || lower.startsWith("https://")) return@filter false
                    if (COMMIT_HASH_REGEX.containsMatchIn(line) && lower.contains("commit")) return@filter false
                    true
                }
                .distinct()
                .take(3)
                .toList()

            if (cleanedLines.isEmpty()) {
                val safeTag = tagName.ifBlank { "mới" }
                return "Bản cập nhật $safeTag đã sẵn sàng. Bấm nút bên dưới để tải & cài đặt."
            }
            return cleanedLines.joinToString("\n").take(180).trim()
        }

        internal fun parseWebLatestTag(responseBody: String, finalUrl: String): String {
            if (responseBody.isNotBlank()) {
                val jsonTag = runCatching {
                    JSONObject(responseBody).optCleanString("tag_name")
                }.getOrDefault("")
                if (jsonTag.isNotBlank()) return jsonTag
            }
            val marker = "/releases/tag/"
            val idx = finalUrl.indexOf(marker)
            if (idx >= 0) {
                return finalUrl.substring(idx + marker.length)
                    .substringBefore('?')
                    .substringBefore('#')
                    .substringBefore('/')
                    .trim()
            }
            return ""
        }

        internal fun parseApkAssetFromExpandedAssets(html: String): ParsedWebApkAsset? {
            val match = APK_ASSET_HREF_REGEX.find(html) ?: return null
            val rawHref = match.groupValues[1].replace("&amp;", "&").trim()
            if (rawHref.isBlank()) return null

            val absoluteUrl = when {
                rawHref.startsWith("https://", ignoreCase = true) ||
                    rawHref.startsWith("http://", ignoreCase = true) -> rawHref
                rawHref.startsWith("/") -> "https://github.com$rawHref"
                else -> "https://github.com/$rawHref"
            }
            val fileName = rawHref.substringAfterLast('/')
                .substringBefore('?')
                .ifBlank { "AutoReup-update.apk" }
            return ParsedWebApkAsset(downloadUrl = absoluteUrl, fileName = fileName)
        }
    }

    sealed interface CheckOutcome {
        data class UpdateAvailable(val release: AppReleaseInfo) : CheckOutcome
        data class UpToDate(val latestTag: String) : CheckOutcome
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun checkForUpdate(
        repoSlug: String,
        currentVersionName: String
    ): Result<CheckOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanRepo = repoSlug.trim()
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .trim('/')
            require(cleanRepo.contains("/") && cleanRepo.split("/").size == 2) {
                "Nguồn cập nhật chưa hợp lệ (định dạng: ten/ung-dung)"
            }

            val apiUrl = "https://api.github.com/repos/$cleanRepo/releases/latest"
            val request = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "AutoReup-Android-Updater")
                .get()
                .build()

            val apiJson = client.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    throw IllegalStateException("Chưa có phiên bản phát hành mới nào")
                }
                // GitHub REST API enforces a strict 60 req/hr unauthenticated limit per IP (HTTP 403/429).
                // Fall back to github.com web release endpoints seamlessly when rate-limited or degraded.
                if (response.code == 403 || response.code == 429 || response.code >= 500) {
                    null
                } else {
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Không kiểm tra được bản mới (HTTP ${response.code})")
                    }
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) throw IllegalStateException("Máy chủ không trả về dữ liệu")
                    JSONObject(body)
                }
            }

            if (apiJson == null) {
                return@runCatching checkForUpdateViaWebFallback(cleanRepo, currentVersionName)
            }

            val tagName = apiJson.optCleanString("tag_name")
            if (tagName.isBlank()) {
                throw IllegalStateException("Không đọc được mã phiên bản mới")
            }

            if (!VersionComparator.isNewerVersion(tagName, currentVersionName)) {
                return@runCatching CheckOutcome.UpToDate(tagName)
            }

            val assets = apiJson.optJSONArray("assets")
            var apkAsset: JSONObject? = null
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val item = assets.optJSONObject(i) ?: continue
                    if (item.optCleanString("name").endsWith(".apk", ignoreCase = true)) {
                        apkAsset = item
                        break
                    }
                }
            }

            if (apkAsset == null) {
                throw IllegalStateException("Bản $tagName chưa có file cài đặt .apk")
            }

            val downloadUrl = apkAsset.optCleanString("browser_download_url")
            if (downloadUrl.isBlank()) {
                throw IllegalStateException("Bản $tagName thiếu link tải .apk")
            }

            CheckOutcome.UpdateAvailable(
                AppReleaseInfo(
                    tagName = tagName,
                    releaseNotes = sanitizeReleaseNotes(apiJson.optCleanString("body"), tagName),
                    apkDownloadUrl = downloadUrl,
                    apkFileName = apkAsset.optCleanString("name").ifBlank { "AutoReup-update.apk" },
                    apkSizeBytes = apkAsset.optLong("size", 0L)
                )
            )
        }.onFailure { if (it is CancellationException) throw it }
    }

    private fun checkForUpdateViaWebFallback(
        cleanRepo: String,
        currentVersionName: String
    ): CheckOutcome {
        val latestWebReq = Request.Builder()
            .url("https://github.com/$cleanRepo/releases/latest")
            .header("Accept", "application/json")
            .header("User-Agent", "AutoReup-Android-Updater")
            .get()
            .build()

        val tagName = client.newCall(latestWebReq).execute().use { response ->
            if (response.code == 404) {
                throw IllegalStateException("Chưa có phiên bản phát hành mới nào")
            }
            if (!response.isSuccessful) {
                throw IllegalStateException("Không kiểm tra được bản mới (HTTP ${response.code})")
            }
            val body = response.body?.string().orEmpty()
            val finalUrl = response.request.url.toString()
            parseWebLatestTag(body, finalUrl)
        }

        if (tagName.isBlank()) {
            throw IllegalStateException("Chưa có phiên bản phát hành mới nào")
        }

        if (!VersionComparator.isNewerVersion(tagName, currentVersionName)) {
            return CheckOutcome.UpToDate(tagName)
        }

        val encodedTag = URLEncoder.encode(tagName, "UTF-8").replace("+", "%20")
        val assetsReq = Request.Builder()
            .url("https://github.com/$cleanRepo/releases/expanded_assets/$encodedTag")
            .header("User-Agent", "AutoReup-Android-Updater")
            .get()
            .build()

        val parsedAsset = client.newCall(assetsReq).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Không đọc được danh sách file của bản $tagName (HTTP ${response.code})")
            }
            val html = response.body?.string().orEmpty()
            parseApkAssetFromExpandedAssets(html)
        } ?: throw IllegalStateException("Bản $tagName chưa có file cài đặt .apk")

        val sizeBytes = runCatching {
            val headReq = Request.Builder()
                .url(parsedAsset.downloadUrl)
                .header("User-Agent", "AutoReup-Android-Updater")
                .head()
                .build()
            client.newCall(headReq).execute().use { headRes ->
                if (headRes.isSuccessful) {
                    headRes.header("Content-Length")?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                } else {
                    0L
                }
            }
        }.getOrDefault(0L)

        return CheckOutcome.UpdateAvailable(
            AppReleaseInfo(
                tagName = tagName,
                releaseNotes = sanitizeReleaseNotes("", tagName),
                apkDownloadUrl = parsedAsset.downloadUrl,
                apkFileName = parsedAsset.fileName,
                apkSizeBytes = sizeBytes
            )
        )
    }

    suspend fun downloadApk(
        downloadUrl: String,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updateDir = File(context.cacheDir, "updates").apply {
                mkdirs()
                listFiles()?.forEach { it.delete() }
            }
            val apkFile = File(updateDir, "AutoReup-update.apk")

            val request = Request.Builder()
                .url(downloadUrl)
                .header("User-Agent", "AutoReup-Android-Updater")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Tải APK lỗi HTTP ${response.code}")
                }
                val body = response.body ?: throw IllegalStateException("Không có dữ liệu APK")
                val totalBytes = body.contentLength()
                var downloaded = 0L
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)

                body.byteStream().use { input ->
                    FileOutputStream(apkFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0) {
                                val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                onProgress(pct)
                            }
                        }
                        output.flush()
                    }
                }
            }

            if (!apkFile.exists() || apkFile.length() < 100_000L) {
                apkFile.delete()
                throw IllegalStateException("File APK tải về không hợp lệ")
            }
            onProgress(100)
            apkFile
        }.onFailure { if (it is CancellationException) throw it }
    }

    fun needsInstallPermission(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
    }

    fun createUnknownSourcesSettingsIntent(): Intent {
        return Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }

    fun createInstallApkIntent(apkFile: File): Intent {
        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
