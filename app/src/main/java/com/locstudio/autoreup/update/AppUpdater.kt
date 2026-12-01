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
import java.util.concurrent.TimeUnit

class AppUpdater(private val context: Context) {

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

            val json = client.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    throw IllegalStateException("Chưa có phiên bản phát hành mới nào")
                }
                if (!response.isSuccessful) {
                    throw IllegalStateException("Không kiểm tra được bản mới (HTTP ${response.code})")
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) throw IllegalStateException("Máy chủ không trả về dữ liệu")
                JSONObject(body)
            }

            val tagName = json.optCleanString("tag_name")
            if (tagName.isBlank()) {
                throw IllegalStateException("Không đọc được mã phiên bản mới")
            }

            if (!VersionComparator.isNewerVersion(tagName, currentVersionName)) {
                return@runCatching CheckOutcome.UpToDate(tagName)
            }

            val assets = json.optJSONArray("assets")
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
                    releaseNotes = json.optCleanString("body"),
                    apkDownloadUrl = downloadUrl,
                    apkFileName = apkAsset.optCleanString("name").ifBlank { "AutoReup-update.apk" },
                    apkSizeBytes = apkAsset.optLong("size", 0L)
                )
            )
        }.onFailure { if (it is CancellationException) throw it }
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
