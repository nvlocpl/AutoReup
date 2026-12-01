package com.locstudio.autoreup.publish

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.locstudio.autoreup.data.model.PublishTarget

class SharePublisher(private val context: Context) {

    data class ShareOutcome(
        val launchedDirectly: Boolean,
        val message: String
    )

    fun copyCaptionToClipboard(caption: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("AutoReup Caption", caption))
    }

    fun publishVideo(
        videoUri: Uri,
        caption: String,
        target: PublishTarget
    ): ShareOutcome {
        copyCaptionToClipboard(caption)

        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, videoUri)
            putExtra(Intent.EXTRA_TEXT, caption)
            clipData = ClipData.newRawUri("AutoReup Video", videoUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val targetPackage = when (target) {
            PublishTarget.TIKTOK -> findInstalledPackage(TIKTOK_PACKAGES)
            PublishTarget.YOUTUBE_SHORTS -> findInstalledPackage(YOUTUBE_PACKAGES)
            PublishTarget.SYSTEM_SHARE -> null
        }

        return if (targetPackage != null) {
            baseIntent.setPackage(targetPackage)
            runCatching {
                context.startActivity(baseIntent)
                ShareOutcome(
                    launchedDirectly = true,
                    message = "Đã copy tiêu đề + hashtag. Hãy bấm Dán (Paste) ở màn hình đăng!"
                )
            }.getOrElse {
                openChooserFallback(baseIntent, target)
            }
        } else {
            openChooserFallback(baseIntent, target)
        }
    }

    private fun openChooserFallback(baseIntent: Intent, target: PublishTarget): ShareOutcome {
        baseIntent.setPackage(null)
        val chooser = Intent.createChooser(baseIntent, "Chia sẻ video AutoReup").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chooser)
            val fallbackHint = if (target != PublishTarget.SYSTEM_SHARE) {
                "Không tìm thấy app đích, đã mở menu Chia sẻ & copy sẵn caption!"
            } else {
                "Đã copy tiêu đề + hashtag vào Clipboard!"
            }
            ShareOutcome(launchedDirectly = false, message = fallbackHint)
        }.getOrElse {
            ShareOutcome(launchedDirectly = false, message = "Không mở được trình chia sẻ trên máy này")
        }
    }

    private fun findInstalledPackage(candidates: List<String>): String? {
        val pm = context.packageManager
        for (pkg in candidates) {
            val probe = Intent(Intent.ACTION_SEND).apply {
                type = "video/mp4"
                setPackage(pkg)
            }
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(probe, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY)
            }
            if (resolved != null) return pkg
        }
        return null
    }

    private companion object {
        val TIKTOK_PACKAGES = listOf(
            "com.ss.android.ugc.trill",     // TikTok Asia / Vietnam
            "com.zhiliaoapp.musically"     // TikTok Global
        )
        val YOUTUBE_PACKAGES = listOf(
            "com.google.android.youtube"
        )
    }
}
