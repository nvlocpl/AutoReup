package com.locstudio.autoreup.media

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object MediaStorageHelper {

    fun getExportDir(context: Context): File {
        return File(context.filesDir, "exports").apply {
            mkdirs()
            cleanupOldFiles(this, keepCount = 15)
        }
    }

    /**
     * Copies the raw clean downloaded video into app-private persistent sources/ storage so users
     * can re-drag watermark positions multiple times without re-downloading from TikTok.
     */
    fun preserveCleanSource(context: Context, rawFile: File): File {
        val sourcesDir = File(context.filesDir, "sources").apply {
            mkdirs()
        }
        if (rawFile.parentFile?.absolutePath == sourcesDir.absolutePath && rawFile.exists()) {
            return rawFile
        }
        val preserved = File(sourcesDir, "src_${System.currentTimeMillis()}.mp4")
        FileInputStream(rawFile).use { input ->
            FileOutputStream(preserved).use { output ->
                input.copyTo(output)
            }
        }
        cleanupOldFiles(sourcesDir, keepCount = 8)
        return preserved
    }

    fun copyToExportFile(context: Context, sourceFile: File, prefix: String): File {
        val exportDir = getExportDir(context)
        val destFile = File(exportDir, "${prefix}_${System.currentTimeMillis()}.mp4")
        FileInputStream(sourceFile).use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
            }
        }
        return destFile
    }

    fun readEffectiveDimensions(file: File): Pair<Int, Int> {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1080
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1920
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            VideoMath.computeEffectiveDisplaySize(width, height, rotation)
        } catch (_: Exception) {
            1080 to 1920
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun saveCopyToPublicGallery(context: Context, sourceFile: File): Boolean {
        return insertVideoToMediaStore(
            context = context,
            sourceFile = sourceFile,
            relativeDir = "${Environment.DIRECTORY_MOVIES}/AutoReup",
            useDownloadsCollection = false
        )
    }

    /**
     * Saves a copy of [sourceFile] into the public Download/AutoReup directory so users can see it
     * immediately inside Android's Files / Downloads app (and optionally Movies/AutoReup).
     */
    fun saveCopyToPublicDownloads(
        context: Context,
        sourceFile: File,
        alsoSaveGallery: Boolean = false
    ): Boolean {
        if (!sourceFile.exists()) return false
        val savedToDownloads = insertVideoToMediaStore(
            context = context,
            sourceFile = sourceFile,
            relativeDir = "${Environment.DIRECTORY_DOWNLOADS}/AutoReup",
            useDownloadsCollection = true
        )
        if (alsoSaveGallery) {
            saveCopyToPublicGallery(context, sourceFile)
        }
        return savedToDownloads
    }

    private fun insertVideoToMediaStore(
        context: Context,
        sourceFile: File,
        relativeDir: String,
        useDownloadsCollection: Boolean
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return runCatching {
                @Suppress("DEPRECATION")
                val baseDir = Environment.getExternalStoragePublicDirectory(
                    if (useDownloadsCollection) Environment.DIRECTORY_DOWNLOADS else Environment.DIRECTORY_MOVIES
                )
                val targetDir = File(baseDir, "AutoReup").apply { mkdirs() }
                val destFile = File(targetDir, sourceFile.name)
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                }
                true
            }.getOrDefault(false)
        }

        return runCatching {
            val resolver = context.contentResolver
            val collectionUri = if (useDownloadsCollection) {
                MediaStore.Downloads.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, sourceFile.name)
                put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativeDir)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val itemUri = resolver.insert(collectionUri, values) ?: return false
            val stream = resolver.openOutputStream(itemUri) ?: run {
                resolver.delete(itemUri, null, null)
                return false
            }
            stream.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(itemUri, values, null, null)
            true
        }.getOrDefault(false)
    }

    fun getShareUri(context: Context, file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    private fun cleanupOldFiles(dir: File, keepCount: Int) {
        val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        files.drop(keepCount).forEach { it.delete() }
    }
}
