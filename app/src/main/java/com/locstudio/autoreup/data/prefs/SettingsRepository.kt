package com.locstudio.autoreup.data.prefs

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.locstudio.autoreup.data.model.AntiDupConfig
import com.locstudio.autoreup.data.model.BrandConfig
import com.locstudio.autoreup.data.model.CaptionConfig
import com.locstudio.autoreup.data.model.ProcessedHistoryItem
import com.locstudio.autoreup.data.model.ReupSettings
import com.locstudio.autoreup.data.model.VideoFramingMode
import com.locstudio.autoreup.data.model.WatermarkMode
import com.locstudio.autoreup.data.model.WatermarkPosition
import com.locstudio.autoreup.data.model.WatermarkStyle
import com.locstudio.autoreup.data.model.WatermarkSubStyle
import com.locstudio.autoreup.data.network.optCleanString
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

private val Context.dataStore by preferencesDataStore(name = "autoreup_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val ANTIDUP_ENABLED = booleanPreferencesKey("antidup_enabled")
        val SPEED = floatPreferencesKey("antidup_speed")
        val ZOOM = floatPreferencesKey("antidup_zoom")
        val BRIGHTNESS = floatPreferencesKey("antidup_brightness")
        val CONTRAST = floatPreferencesKey("antidup_contrast")
        val SATURATION = floatPreferencesKey("antidup_saturation")

        val BRAND_MODE = stringPreferencesKey("brand_mode")
        val CHANNEL_NAME = stringPreferencesKey("brand_channel_name")
        val BRAND_SUBTEXT = stringPreferencesKey("brand_subtext")
        val BRAND_STYLE = stringPreferencesKey("brand_style")
        val BRAND_SUB_STYLE = stringPreferencesKey("brand_sub_style")
        val LOGO_PATH = stringPreferencesKey("brand_logo_path")
        val BRAND_POSITION = stringPreferencesKey("brand_position")
        val BRAND_CUSTOM_X = floatPreferencesKey("brand_custom_x")
        val BRAND_CUSTOM_Y = floatPreferencesKey("brand_custom_y")
        val BRAND_OPACITY = intPreferencesKey("brand_opacity")
        val BRAND_SCALE = intPreferencesKey("brand_scale")

        val STRIP_HASHTAGS = booleanPreferencesKey("caption_strip_hashtags")
        val STRIP_MENTIONS = booleanPreferencesKey("caption_strip_mentions")
        val DEFAULT_HASHTAGS = stringPreferencesKey("caption_default_hashtags")

        val AUTO_RUN_ON_SHARE = booleanPreferencesKey("auto_run_on_share")
        val UPDATE_REPO_SLUG = stringPreferencesKey("update_repo_slug")
        val FRAMING_MODE = stringPreferencesKey("video_framing_mode")
    }

    private val historyFile = File(context.filesDir, "history.json")
    private val _historyFlow = MutableStateFlow(loadHistoryFromDisk())
    val historyFlow: Flow<List<ProcessedHistoryItem>> = _historyFlow.asStateFlow()

    val settingsFlow: Flow<ReupSettings> = context.dataStore.data.map { prefs ->
        val mode = prefs[Keys.BRAND_MODE]?.let { raw ->
            WatermarkMode.entries.firstOrNull { it.name == raw }
        } ?: WatermarkMode.TEXT

        val position = prefs[Keys.BRAND_POSITION]?.let { raw ->
            WatermarkPosition.entries.firstOrNull { it.name == raw }
        } ?: WatermarkPosition.TOP_LEFT

        val style = prefs[Keys.BRAND_STYLE]?.let { raw ->
            WatermarkStyle.entries.firstOrNull { it.name == raw }
        } ?: WatermarkStyle.NEON_3D_PURPLE

        val subStyle = prefs[Keys.BRAND_SUB_STYLE]?.let { raw ->
            WatermarkSubStyle.entries.firstOrNull { it.name == raw }
        } ?: WatermarkSubStyle.NEON_BRUSH_GREEN

        val framingMode = prefs[Keys.FRAMING_MODE]?.let { raw ->
            VideoFramingMode.entries.firstOrNull { it.name == raw }
        } ?: VideoFramingMode.SMART_BLUR_DUAL

        ReupSettings(
            antiDup = AntiDupConfig(
                enabled = prefs[Keys.ANTIDUP_ENABLED] ?: true,
                speedMultiplier = prefs[Keys.SPEED] ?: 1.03f,
                zoomPercent = prefs[Keys.ZOOM] ?: 102f,
                brightnessBoost = prefs[Keys.BRIGHTNESS] ?: 3f,
                contrastBoost = prefs[Keys.CONTRAST] ?: 0.05f,
                saturationBoost = prefs[Keys.SATURATION] ?: 2f
            ),
            brand = BrandConfig(
                mode = mode,
                channelName = prefs[Keys.CHANNEL_NAME] ?: "@LocShorts",
                subText = prefs[Keys.BRAND_SUBTEXT] ?: "",
                style = style,
                subStyle = subStyle,
                logoPath = prefs[Keys.LOGO_PATH]?.takeIf { File(it).exists() },
                position = position,
                customCenterX = prefs[Keys.BRAND_CUSTOM_X] ?: 0.5f,
                customCenterY = prefs[Keys.BRAND_CUSTOM_Y] ?: 0.16f,
                opacityPercent = prefs[Keys.BRAND_OPACITY] ?: 85,
                scalePercent = prefs[Keys.BRAND_SCALE] ?: 30
            ),
            caption = CaptionConfig(
                stripOldHashtags = prefs[Keys.STRIP_HASHTAGS] ?: true,
                stripMentions = prefs[Keys.STRIP_MENTIONS] ?: false,
                defaultHashtags = prefs[Keys.DEFAULT_HASHTAGS] ?: "#shorts #tiktok #xuhuong #viral"
            ),
            framingMode = framingMode,
            autoRunOnShare = prefs[Keys.AUTO_RUN_ON_SHARE] ?: true,
            updateRepoSlug = prefs[Keys.UPDATE_REPO_SLUG] ?: ""
        )
    }

    suspend fun updateAntiDup(config: AntiDupConfig) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ANTIDUP_ENABLED] = config.enabled
            prefs[Keys.SPEED] = config.speedMultiplier
            prefs[Keys.ZOOM] = config.zoomPercent
            prefs[Keys.BRIGHTNESS] = config.brightnessBoost
            prefs[Keys.CONTRAST] = config.contrastBoost
            prefs[Keys.SATURATION] = config.saturationBoost
        }
    }

    suspend fun updateBrand(config: BrandConfig) {
        context.dataStore.edit { prefs ->
            prefs[Keys.BRAND_MODE] = config.mode.name
            prefs[Keys.CHANNEL_NAME] = config.channelName
            prefs[Keys.BRAND_SUBTEXT] = config.subText
            prefs[Keys.BRAND_STYLE] = config.style.name
            prefs[Keys.BRAND_SUB_STYLE] = config.subStyle.name
            if (config.logoPath != null) {
                prefs[Keys.LOGO_PATH] = config.logoPath
            } else {
                prefs.remove(Keys.LOGO_PATH)
            }
            prefs[Keys.BRAND_POSITION] = config.position.name
            prefs[Keys.BRAND_CUSTOM_X] = config.customCenterX
            prefs[Keys.BRAND_CUSTOM_Y] = config.customCenterY
            prefs[Keys.BRAND_OPACITY] = config.opacityPercent
            prefs[Keys.BRAND_SCALE] = config.scalePercent
        }
    }

    suspend fun updateCaption(config: CaptionConfig) {
        context.dataStore.edit { prefs ->
            prefs[Keys.STRIP_HASHTAGS] = config.stripOldHashtags
            prefs[Keys.STRIP_MENTIONS] = config.stripMentions
            prefs[Keys.DEFAULT_HASHTAGS] = config.defaultHashtags
        }
    }

    suspend fun setAutoRunOnShare(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTO_RUN_ON_SHARE] = enabled
        }
    }

    suspend fun setUpdateRepoSlug(repoSlug: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.UPDATE_REPO_SLUG] = repoSlug.trim()
        }
    }

    suspend fun setFramingMode(mode: VideoFramingMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.FRAMING_MODE] = mode.name
        }
    }

    suspend fun importLogoFromUri(sourceUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val brandDir = File(context.filesDir, "brand").apply { mkdirs() }
            val destFile = File(brandDir, "channel_logo.png")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("Không đọc được file ảnh PNG đã chọn")
            destFile.absolutePath
        }.onFailure { if (it is CancellationException) throw it }
    }

    suspend fun addHistoryItem(item: ProcessedHistoryItem) = withContext(Dispatchers.IO) {
        val updated = (listOf(item) + _historyFlow.value)
            .distinctBy { it.id }
            .take(MAX_HISTORY_ITEMS)
        saveHistoryToDisk(updated)
        _historyFlow.value = updated
    }

    suspend fun removeHistoryItem(id: String) = withContext(Dispatchers.IO) {
        val removed = _historyFlow.value.firstOrNull { it.id == id }
        val updated = _historyFlow.value.filterNot { it.id == id }
        removed?.outputFilePath?.let { path ->
            runCatching { File(path).takeIf { it.exists() }?.delete() }
        }
        removed?.sourceFilePath?.takeIf { it.isNotBlank() }?.let { srcPath ->
            val stillReferenced = updated.any { it.sourceFilePath == srcPath }
            if (!stillReferenced) {
                runCatching { File(srcPath).takeIf { it.exists() }?.delete() }
            }
        }
        saveHistoryToDisk(updated)
        _historyFlow.value = updated
    }

    private fun loadHistoryFromDisk(): List<ProcessedHistoryItem> {
        if (!historyFile.exists()) return emptyList()
        return try {
            val array = JSONArray(historyFile.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val path = obj.optCleanString("outputFilePath")
                    val id = obj.optCleanString("id")
                    if (id.isNotBlank() && path.isNotBlank() && File(path).exists()) {
                        add(
                            ProcessedHistoryItem(
                                id = id,
                                createdAtMillis = obj.optLong("createdAtMillis", 0L),
                                sourceUrl = obj.optCleanString("sourceUrl"),
                                authorHandle = obj.optCleanString("authorHandle"),
                                finalCaption = obj.optCleanString("finalCaption"),
                                outputFilePath = path,
                                shareUriString = obj.optCleanString("shareUriString"),
                                sourceFilePath = obj.optCleanString("sourceFilePath")
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveHistoryToDisk(items: List<ProcessedHistoryItem>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("createdAtMillis", item.createdAtMillis)
                    put("sourceUrl", item.sourceUrl)
                    put("authorHandle", item.authorHandle)
                    put("finalCaption", item.finalCaption)
                    put("outputFilePath", item.outputFilePath)
                    put("shareUriString", item.shareUriString)
                    put("sourceFilePath", item.sourceFilePath)
                }
            )
        }
        historyFile.writeText(array.toString())
    }

    private companion object {
        const val MAX_HISTORY_ITEMS = 20
    }
}
