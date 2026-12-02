package com.locstudio.autoreup.ui.screens

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.locstudio.autoreup.AutoReupApp
import com.locstudio.autoreup.BuildConfig
import com.locstudio.autoreup.data.model.AntiDupConfig
import com.locstudio.autoreup.data.model.AppReleaseInfo
import com.locstudio.autoreup.data.model.BrandConfig
import com.locstudio.autoreup.data.model.CaptionConfig
import com.locstudio.autoreup.data.model.DownloadedVideo
import com.locstudio.autoreup.data.model.PipelineStage
import com.locstudio.autoreup.data.model.ProcessedHistoryItem
import com.locstudio.autoreup.data.model.ProcessedVideo
import com.locstudio.autoreup.data.model.PublishTarget
import com.locstudio.autoreup.data.model.ReupSettings
import com.locstudio.autoreup.data.model.VideoFramingMode
import com.locstudio.autoreup.data.network.TikTokUrlParser
import com.locstudio.autoreup.media.MediaStorageHelper
import com.locstudio.autoreup.publish.CaptionProcessor
import com.locstudio.autoreup.update.AppUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID

sealed interface InstallAction {
    data object RequestPermission : InstallAction
    data class InstallApk(val apkPath: String) : InstallAction
}

data class ActionFeedback(
    val id: Long,
    val message: String,
    val isError: Boolean = false
)

data class UpdateUiState(
    val checking: Boolean = false,
    val downloading: Boolean = false,
    val downloadProgress: Int = 0,
    val availableRelease: AppReleaseInfo? = null,
    val statusText: String? = null,
    val pendingPermissionApkPath: String? = null,
    val pendingInstallAction: InstallAction? = null
)

data class MainUiState(
    val urlInput: String = "",
    val stage: PipelineStage = PipelineStage.IDLE,
    val progressPercent: Int = 0,
    val statusMessage: String = "Dán link TikTok hoặc bấm Share từ TikTok sang",
    val errorMessage: String? = null,
    val lastWasDownloadOnly: Boolean = false,
    val downloadedVideo: DownloadedVideo? = null,
    val processedVideo: ProcessedVideo? = null,
    val editableCaption: String = "",
    val settings: ReupSettings = ReupSettings(),
    val history: List<ProcessedHistoryItem> = emptyList(),
    val updateState: UpdateUiState = UpdateUiState(),
    val toastMessage: String? = null,
    val actionBanner: ActionFeedback? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as AutoReupApp
    private val settingsRepo = app.settingsRepository
    private val downloader = app.downloader
    private val processor = app.videoProcessor
    private val publisher = app.sharePublisher
    private val updater = app.appUpdater

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var pipelineJob: Job? = null
    private var feedbackSeq: Long = 0L

    init {
        viewModelScope.launch {
            settingsRepo.settingsFlow.collect { latest ->
                _uiState.update { it.copy(settings = latest) }
            }
        }
        viewModelScope.launch {
            settingsRepo.historyFlow.collect { items ->
                _uiState.update { it.copy(history = items) }
            }
        }
        viewModelScope.launch {
            val initial = settingsRepo.settingsFlow.first()
            val repo = effectiveUpdateRepo(initial)
            if (repo.isNotBlank()) {
                checkForUpdates(manual = false, overrideRepo = repo)
            }
        }
    }

    fun effectiveUpdateRepo(settings: ReupSettings = _uiState.value.settings): String {
        return settings.updateRepoSlug.ifBlank { BuildConfig.DEFAULT_UPDATE_REPO }.trim()
    }

    fun onUrlChanged(newValue: String) {
        _uiState.update { it.copy(urlInput = newValue, errorMessage = null) }
    }

    fun onCaptionChanged(newCaption: String) {
        _uiState.update { it.copy(editableCaption = newCaption) }
    }

    fun onPasteText(clipboardText: String?) {
        if (clipboardText.isNullOrBlank()) {
            reportAction("Clipboard đang trống, chưa có link để dán", isError = true)
            return
        }
        val parsed = TikTokUrlParser.extractTikTokUrl(clipboardText)
        val finalUrl = parsed ?: clipboardText.trim()
        _uiState.update { it.copy(urlInput = finalUrl, errorMessage = null) }
        if (parsed != null) {
            reportAction("✓ Đã dán link TikTok sẵn sàng xử lý")
        } else {
            reportAction("Đã dán nội dung vào ô link — kiểm tra lại nếu chưa đúng link TikTok")
        }
    }

    fun onIncomingShareText(sharedText: String) {
        val extracted = TikTokUrlParser.extractTikTokUrl(sharedText) ?: return
        _uiState.update {
            it.copy(
                urlInput = extracted,
                errorMessage = null
            )
        }
        viewModelScope.launch {
            val currentSettings = settingsRepo.settingsFlow.first()
            if (currentSettings.autoRunOnShare &&
                _uiState.value.stage != PipelineStage.DOWNLOADING &&
                _uiState.value.stage != PipelineStage.PROCESSING
            ) {
                runFullPipeline()
            } else {
                showToast("Đã nhận link TikTok từ Share!")
            }
        }
    }

    fun clearInput(announce: Boolean = true) {
        pipelineJob?.cancel()
        _uiState.update {
            it.copy(
                urlInput = "",
                stage = PipelineStage.IDLE,
                progressPercent = 0,
                statusMessage = "Dán link TikTok hoặc bấm Share từ TikTok sang",
                errorMessage = null,
                downloadedVideo = null,
                processedVideo = null,
                editableCaption = ""
            )
        }
        if (announce) {
            reportAction("✓ Đã làm mới, sẵn sàng cho video tiếp theo")
        }
    }

    fun reportMissingLink() {
        reportAction("Hãy dán link TikTok trước khi thực hiện", isError = true)
    }

    fun notifyDownloadCancelled() {
        reportAction("Đã hủy tải — không lưu file nào về máy")
    }

    fun downloadOnly() = startPipeline(downloadOnly = true)

    fun downloadFromUrl(rawUrl: String) {
        _uiState.update { it.copy(urlInput = rawUrl.trim(), errorMessage = null) }
        startPipeline(downloadOnly = true)
    }

    fun runFullPipeline() = startPipeline(downloadOnly = false)

    fun retryLastAction() = startPipeline(downloadOnly = _uiState.value.lastWasDownloadOnly)

    private fun startPipeline(downloadOnly: Boolean) {
        val rawUrl = _uiState.value.urlInput.trim()
        if (rawUrl.isBlank()) {
            reportMissingLink()
            return
        }

        pipelineJob?.cancel()
        pipelineJob = viewModelScope.launch {
            val currentSettings = settingsRepo.settingsFlow.first()
            val stepLabel = if (downloadOnly) "Tải sạch" else "Bước 1/4"
            _uiState.update {
                it.copy(
                    stage = PipelineStage.DOWNLOADING,
                    progressPercent = 0,
                    lastWasDownloadOnly = downloadOnly,
                    statusMessage = "$stepLabel: Đang lấy video sạch không logo...",
                    errorMessage = null,
                    processedVideo = null
                )
            }

            val downloadResult = downloader.downloadCleanVideo(
                rawInput = rawUrl,
                onStatus = { msg ->
                    _uiState.update { it.copy(statusMessage = "$stepLabel: $msg") }
                },
                onProgress = { pct ->
                    _uiState.update { it.copy(progressPercent = pct) }
                }
            )

            val downloaded = downloadResult.getOrElse { error ->
                _uiState.update {
                    it.copy(
                        stage = PipelineStage.ERROR,
                        errorMessage = error.message ?: "Tải video thất bại",
                        statusMessage = "Không tải được video gốc"
                    )
                }
                return@launch
            }

            val finalCaption = CaptionProcessor.buildFinalCaption(
                rawTitle = downloaded.originalTitle,
                config = currentSettings.caption
            )

            if (downloadOnly) {
                val (preservedSource, cleanExport, savedPublic) = withContext(Dispatchers.IO) {
                    val rawFile = File(downloaded.localFilePath)
                    val preserved = MediaStorageHelper.preserveCleanSource(app, rawFile)
                    val copied = MediaStorageHelper.copyToExportFile(app, preserved, "clean")
                    val saved = MediaStorageHelper.saveCopyToPublicDownloads(
                        context = app,
                        sourceFile = copied,
                        alsoSaveGallery = true
                    )
                    Triple(preserved, copied, saved)
                }
                val (width, height) = withContext(Dispatchers.IO) {
                    MediaStorageHelper.readEffectiveDimensions(cleanExport)
                }
                val shareUri = MediaStorageHelper.getShareUri(app, cleanExport)
                val cleanOutput = ProcessedVideo(
                    localFilePath = cleanExport.absolutePath,
                    shareUriString = shareUri.toString(),
                    width = width,
                    height = height,
                    fileSizeBytes = cleanExport.length(),
                    finalCaption = finalCaption,
                    isProcessed = false,
                    sourceFilePath = preservedSource.absolutePath
                )

                publisher.copyCaptionToClipboard(finalCaption)
                settingsRepo.addHistoryItem(
                    ProcessedHistoryItem(
                        id = UUID.randomUUID().toString(),
                        createdAtMillis = System.currentTimeMillis(),
                        sourceUrl = downloaded.sourceUrl,
                        authorHandle = downloaded.authorHandle,
                        finalCaption = finalCaption,
                        outputFilePath = cleanOutput.localFilePath,
                        shareUriString = cleanOutput.shareUriString,
                        sourceFilePath = preservedSource.absolutePath
                    )
                )

                val savedMsg = if (savedPublic) {
                    "Đã tải sạch & lưu vào Download/AutoReup (${cleanExport.name})!"
                } else {
                    "Đã tải xong video trong app — nhưng không lưu được vào Download/AutoReup!"
                }
                _uiState.update {
                    it.copy(
                        downloadedVideo = downloaded.copy(localFilePath = preservedSource.absolutePath),
                        processedVideo = cleanOutput.copy(savedToDevice = savedPublic),
                        editableCaption = finalCaption,
                        stage = PipelineStage.DOWNLOADED,
                        progressPercent = 100,
                        statusMessage = savedMsg
                    )
                }
                reportAction(
                    message = if (savedPublic) {
                        "✓ Đã tải xuống & lưu vào Download/AutoReup/${cleanExport.name}"
                    } else {
                        "✕ Tải xong bản tạm trong app nhưng lưu vào Download thất bại"
                    },
                    isError = !savedPublic
                )
                return@launch
            }

            _uiState.update {
                it.copy(
                    downloadedVideo = downloaded,
                    editableCaption = finalCaption,
                    stage = PipelineStage.PROCESSING,
                    progressPercent = 0,
                    statusMessage = "Bước 2–3/4: Đang lách thuật toán & chèn thương hiệu..."
                )
            }

            executeProcessing(downloaded, finalCaption, currentSettings)
        }
    }

    fun reprocessCurrentVideo() {
        val currentState = _uiState.value
        val existingSourcePath = listOfNotNull(
            currentState.processedVideo?.sourceFilePath?.takeIf { it.isNotBlank() && File(it).exists() },
            currentState.downloadedVideo?.localFilePath?.takeIf { it.isNotBlank() && File(it).exists() },
            currentState.processedVideo?.takeIf { !it.isProcessed && File(it.localFilePath).exists() }?.localFilePath
        ).firstOrNull()

        if (existingSourcePath == null) {
            runFullPipeline()
            return
        }

        val downloaded = currentState.downloadedVideo ?: DownloadedVideo(
            sourceUrl = currentState.urlInput,
            resolvedUrl = currentState.urlInput,
            localFilePath = existingSourcePath,
            originalTitle = currentState.editableCaption,
            authorHandle = "",
            durationSec = 0,
            providerName = "Cache",
            isHd = true
        )

        pipelineJob?.cancel()
        pipelineJob = viewModelScope.launch {
            val currentSettings = settingsRepo.settingsFlow.first()
            val rebuiltCaption = when {
                currentState.editableCaption.isNotBlank() && downloaded.providerName == "Cache" ->
                    currentState.editableCaption
                currentState.downloadedVideo != null -> CaptionProcessor.buildFinalCaption(
                    rawTitle = downloaded.originalTitle,
                    config = currentSettings.caption
                )
                else -> currentState.editableCaption
            }
            _uiState.update {
                it.copy(
                    stage = PipelineStage.PROCESSING,
                    progressPercent = 0,
                    editableCaption = rebuiltCaption,
                    errorMessage = null,
                    statusMessage = "Đang xuất lại video với cấu hình mới..."
                )
            }
            val sourceMeta = downloaded.copy(localFilePath = existingSourcePath)
            executeProcessing(sourceMeta, rebuiltCaption, currentSettings)
        }
    }

    fun applyBrandPositionAndReprocess(
        updatedBrand: BrandConfig,
        updatedFramingMode: VideoFramingMode? = null,
        triggerReprocess: Boolean
    ) {
        viewModelScope.launch {
            runCatching {
                settingsRepo.updateBrand(updatedBrand)
                if (updatedFramingMode != null) {
                    settingsRepo.setFramingMode(updatedFramingMode)
                }
            }
                .onSuccess {
                    if (triggerReprocess) {
                        reprocessCurrentVideo()
                    } else {
                        reportAction("✓ Đã lưu vị trí nhãn & khung hình!")
                    }
                }
                .onFailure { err ->
                    reportAction("✕ Lưu vị trí nhãn thất bại: ${err.message}", isError = true)
                }
        }
    }

    private suspend fun executeProcessing(
        downloaded: DownloadedVideo,
        finalCaption: String,
        settings: ReupSettings
    ) {
        val preservedSource = withContext(Dispatchers.IO) {
            MediaStorageHelper.preserveCleanSource(app, File(downloaded.localFilePath))
        }
        val activeDownloaded = downloaded.copy(localFilePath = preservedSource.absolutePath)
        _uiState.update { it.copy(downloadedVideo = activeDownloaded) }

        val processResult = processor.processVideo(
            inputFilePath = preservedSource.absolutePath,
            antiDup = settings.antiDup,
            brand = settings.brand,
            framingMode = settings.framingMode,
            onProgress = { pct ->
                _uiState.update { it.copy(progressPercent = pct) }
            }
        )

        val output = processResult.getOrElse { error ->
            _uiState.update {
                it.copy(
                    stage = PipelineStage.ERROR,
                    errorMessage = error.message ?: "Render video thất bại",
                    statusMessage = "Lỗi khi xử lý video"
                )
            }
            return
        }

        val processed = ProcessedVideo(
            localFilePath = output.outputFile.absolutePath,
            shareUriString = output.shareUri.toString(),
            width = output.width,
            height = output.height,
            fileSizeBytes = output.outputFile.length(),
            finalCaption = finalCaption,
            sourceFilePath = preservedSource.absolutePath
        )

        publisher.copyCaptionToClipboard(finalCaption)

        settingsRepo.addHistoryItem(
            ProcessedHistoryItem(
                id = UUID.randomUUID().toString(),
                createdAtMillis = System.currentTimeMillis(),
                sourceUrl = activeDownloaded.sourceUrl,
                authorHandle = activeDownloaded.authorHandle,
                finalCaption = finalCaption,
                outputFilePath = processed.localFilePath,
                shareUriString = processed.shareUriString,
                sourceFilePath = preservedSource.absolutePath
            )
        )

        _uiState.update {
            it.copy(
                stage = PipelineStage.READY,
                progressPercent = 100,
                processedVideo = processed,
                statusMessage = "Bước 4/4: Xử lý xong (chưa lưu ra máy — chỉ để đăng)!"
            )
        }
        reportAction("✓ Đã xử lý xong & copy tiêu đề! Chưa lưu ra máy — chọn nền tảng để đăng.")
    }

    fun publishTo(target: PublishTarget) {
        val current = _uiState.value.processedVideo ?: return
        val uri = Uri.parse(current.shareUriString)
        val caption = _uiState.value.editableCaption
        val outcome = publisher.publishVideo(
            videoUri = uri,
            caption = caption,
            target = target
        )
        val isError = outcome.message.contains("Không mở được", ignoreCase = true)
        reportAction(outcome.message, isError = isError)
    }

    fun copyCaptionNow() {
        val caption = _uiState.value.editableCaption
        if (caption.isBlank()) {
            reportAction("Tiêu đề đang trống, chưa có nội dung để copy", isError = true)
            return
        }
        publisher.copyCaptionToClipboard(caption)
        reportAction("✓ Đã copy tiêu đề + hashtag vào Clipboard!")
    }

    fun downloadCurrentVideoToDevice() {
        val path = _uiState.value.processedVideo?.localFilePath ?: return
        saveVideoPathToDeviceDownloads(path)
    }

    fun downloadHistoryItemToDevice(item: ProcessedHistoryItem) {
        saveVideoPathToDeviceDownloads(item.outputFilePath)
    }

    private fun saveVideoPathToDeviceDownloads(filePath: String) {
        val sourceFile = File(filePath)
        if (!sourceFile.exists()) {
            reportAction("File video không còn tồn tại trong bộ nhớ đệm", isError = true)
            return
        }
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                MediaStorageHelper.saveCopyToPublicDownloads(
                    context = app,
                    sourceFile = sourceFile,
                    alsoSaveGallery = true
                )
            }
            if (saved) {
                _uiState.update { state ->
                    val current = state.processedVideo
                    if (current != null && current.localFilePath == filePath) {
                        state.copy(processedVideo = current.copy(savedToDevice = true))
                    } else {
                        state
                    }
                }
                reportAction("✓ Đã tải xuống & lưu về máy: Download/AutoReup/${sourceFile.name}")
            } else {
                reportAction("✕ Lưu về máy thất bại — kiểm tra quyền bộ nhớ hoặc thử Share khác", isError = true)
            }
        }
    }

    fun loadFromHistory(item: ProcessedHistoryItem) {
        val file = File(item.outputFilePath)
        if (!file.exists()) {
            reportAction("File video không còn tồn tại trong bộ nhớ đệm", isError = true)
            return
        }
        viewModelScope.launch {
            val (width, height) = withContext(Dispatchers.IO) {
                MediaStorageHelper.readEffectiveDimensions(file)
            }
            val shareUri = item.shareUriString.ifBlank {
                MediaStorageHelper.getShareUri(app, file).toString()
            }
            val isProcessed = !file.name.startsWith("clean_")
            val validSourcePath = item.sourceFilePath.takeIf { it.isNotBlank() && File(it).exists() }.orEmpty()
            val processed = ProcessedVideo(
                localFilePath = item.outputFilePath,
                shareUriString = shareUri,
                width = width,
                height = height,
                fileSizeBytes = file.length(),
                finalCaption = item.finalCaption,
                isProcessed = isProcessed,
                savedToDevice = false,
                sourceFilePath = validSourcePath
            )
            val restoredDownload = if (validSourcePath.isNotBlank()) {
                DownloadedVideo(
                    sourceUrl = item.sourceUrl,
                    resolvedUrl = item.sourceUrl,
                    localFilePath = validSourcePath,
                    originalTitle = item.finalCaption,
                    authorHandle = item.authorHandle,
                    durationSec = 0,
                    providerName = "Cache",
                    isHd = true
                )
            } else {
                null
            }
            publisher.copyCaptionToClipboard(item.finalCaption)
            _uiState.update {
                it.copy(
                    urlInput = item.sourceUrl,
                    downloadedVideo = restoredDownload,
                    stage = if (isProcessed) PipelineStage.READY else PipelineStage.DOWNLOADED,
                    progressPercent = 100,
                    processedVideo = processed,
                    editableCaption = item.finalCaption,
                    errorMessage = null,
                    statusMessage = "Đã mở lại video từ lịch sử & copy caption!"
                )
            }
            reportAction("✓ Đã mở lại video từ lịch sử & copy caption!")
        }
    }

    fun deleteHistoryItem(id: String) {
        viewModelScope.launch {
            runCatching { settingsRepo.removeHistoryItem(id) }
                .onSuccess { reportAction("✓ Đã xóa video khỏi lịch sử") }
                .onFailure { reportAction("✕ Xóa video khỏi lịch sử thất bại", isError = true) }
        }
    }

    fun updateAntiDup(config: AntiDupConfig, framingMode: VideoFramingMode) {
        viewModelScope.launch {
            runCatching {
                settingsRepo.updateAntiDup(config)
                settingsRepo.setFramingMode(framingMode)
            }
                .onSuccess {
                    val detail = if (config.enabled) {
                        String.format(Locale.US, "%.2fx • Zoom %d%%", config.speedMultiplier, config.zoomPercent.toInt())
                    } else {
                        "Đang tắt lách"
                    }
                    reportAction("✓ Đã lưu Lách ($detail) • ${framingMode.label}")
                }
                .onFailure { err ->
                    reportAction("✕ Lưu Lách thuật toán thất bại: ${err.message}", isError = true)
                }
        }
    }

    fun updateBrand(config: BrandConfig) {
        viewModelScope.launch {
            runCatching { settingsRepo.updateBrand(config) }
                .onSuccess {
                    val styleDesc = if (config.subText.isNotBlank()) {
                        "${config.style.label} + ${config.subStyle.label}"
                    } else {
                        "${config.style.label} (1 dòng)"
                    }
                    val summary = when (config.mode) {
                        com.locstudio.autoreup.data.model.WatermarkMode.OFF -> "Đang tắt đóng nhãn"
                        com.locstudio.autoreup.data.model.WatermarkMode.TEXT ->
                            "$styleDesc (${config.channelName.ifBlank { "Chưa nhập chữ" }})"
                        com.locstudio.autoreup.data.model.WatermarkMode.LOGO -> "Logo PNG"
                        com.locstudio.autoreup.data.model.WatermarkMode.BOTH ->
                            "Logo + $styleDesc"
                    }
                    reportAction("✓ Đã lưu Thương hiệu: $summary")
                }
                .onFailure { err ->
                    reportAction("✕ Lưu Thương hiệu thất bại: ${err.message}", isError = true)
                }
        }
    }

    fun importBrandLogo(uri: Uri) {
        viewModelScope.launch {
            settingsRepo.importLogoFromUri(uri).onSuccess { path ->
                val currentBrand = _uiState.value.settings.brand
                runCatching {
                    settingsRepo.updateBrand(
                        currentBrand.copy(
                            logoPath = path,
                            mode = if (currentBrand.mode == com.locstudio.autoreup.data.model.WatermarkMode.OFF) {
                                com.locstudio.autoreup.data.model.WatermarkMode.LOGO
                            } else {
                                currentBrand.mode
                            }
                        )
                    )
                }.onSuccess {
                    reportAction("✓ Đã lưu logo PNG của kênh!")
                }.onFailure { err ->
                    reportAction("✕ Lưu logo PNG thất bại: ${err.message}", isError = true)
                }
            }.onFailure { err ->
                reportAction("✕ ${err.message ?: "Không tải được ảnh PNG"}", isError = true)
            }
        }
    }

    fun updateCaptionConfig(config: CaptionConfig) {
        viewModelScope.launch {
            runCatching { settingsRepo.updateCaption(config) }
                .onSuccess {
                    val downloaded = _uiState.value.downloadedVideo
                    if (downloaded != null) {
                        val updatedCaption = CaptionProcessor.buildFinalCaption(downloaded.originalTitle, config)
                        _uiState.update { it.copy(editableCaption = updatedCaption) }
                    }
                    reportAction("✓ Đã lưu cấu hình Tiêu đề & Hashtag!")
                }
                .onFailure { err ->
                    reportAction("✕ Lưu Tiêu đề & Hashtag thất bại: ${err.message}", isError = true)
                }
        }
    }

    fun setAutoRunOnShare(enabled: Boolean) {
        viewModelScope.launch {
            runCatching { settingsRepo.setAutoRunOnShare(enabled) }
                .onSuccess {
                    reportAction("✓ Đã ${if (enabled) "bật" else "tắt"} tự chạy khi Share từ TikTok")
                }
                .onFailure { err ->
                    reportAction("✕ Lưu cài đặt Share thất bại: ${err.message}", isError = true)
                }
        }
    }

    fun saveAndCheckUpdateRepo(repoSlug: String) {
        viewModelScope.launch {
            val cleaned = repoSlug.trim()
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .trim('/')
            settingsRepo.setUpdateRepoSlug(cleaned)
            checkForUpdates(manual = true, overrideRepo = cleaned)
        }
    }

    fun checkForUpdates(manual: Boolean = true, overrideRepo: String? = null) {
        val repo = (overrideRepo ?: effectiveUpdateRepo()).trim()
        if (repo.isBlank()) {
            if (manual) {
                _uiState.update {
                    it.copy(
                        updateState = it.updateState.copy(
                            statusText = "Chưa cấu hình nguồn cập nhật trong phần Cài đặt nâng cao"
                        )
                    )
                }
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    updateState = it.updateState.copy(
                        checking = true,
                        statusText = "Đang kiểm tra bản mới..."
                    )
                )
            }
            val result = updater.checkForUpdate(repo, BuildConfig.VERSION_NAME)
            result.onSuccess { outcome ->
                when (outcome) {
                    is AppUpdater.CheckOutcome.UpdateAvailable -> {
                        _uiState.update {
                            it.copy(
                                updateState = it.updateState.copy(
                                    checking = false,
                                    availableRelease = outcome.release,
                                    statusText = "Đã có phiên bản mới ${outcome.release.tagName}!"
                                )
                            )
                        }
                        if (!manual) {
                            showToast("Có phiên bản mới ${outcome.release.tagName} trong Cài đặt!")
                        }
                    }
                    is AppUpdater.CheckOutcome.UpToDate -> {
                        _uiState.update {
                            it.copy(
                                updateState = it.updateState.copy(
                                    checking = false,
                                    availableRelease = null,
                                    statusText = "Bạn đang dùng bản mới nhất (${outcome.latestTag})"
                                )
                            )
                        }
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        updateState = it.updateState.copy(
                            checking = false,
                            statusText = if (manual) (err.message ?: "Kiểm tra cập nhật thất bại") else null
                        )
                    )
                }
            }
        }
    }

    fun downloadAndInstallUpdate() {
        val release = _uiState.value.updateState.availableRelease ?: return
        if (_uiState.value.updateState.downloading) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    updateState = it.updateState.copy(
                        downloading = true,
                        downloadProgress = 0,
                        statusText = "Đang tải ${release.apkFileName}..."
                    )
                )
            }

            updater.downloadApk(release.apkDownloadUrl) { pct ->
                _uiState.update {
                    it.copy(updateState = it.updateState.copy(downloadProgress = pct))
                }
            }.onSuccess { apkFile ->
                val needsPerm = updater.needsInstallPermission()
                _uiState.update {
                    it.copy(
                        updateState = it.updateState.copy(
                            downloading = false,
                            downloadProgress = 100,
                            statusText = if (needsPerm) {
                                "Cấp quyền Cài ứng dụng không xác định để tiếp tục"
                            } else {
                                "Đã tải xong! Đang mở trình cài đặt..."
                            },
                            pendingPermissionApkPath = if (needsPerm) apkFile.absolutePath else null,
                            pendingInstallAction = if (needsPerm) {
                                InstallAction.RequestPermission
                            } else {
                                InstallAction.InstallApk(apkFile.absolutePath)
                            }
                        )
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        updateState = it.updateState.copy(
                            downloading = false,
                            statusText = err.message ?: "Tải APK thất bại"
                        )
                    )
                }
            }
        }
    }

    fun onReturnedFromInstallPermission() {
        val apkPath = _uiState.value.updateState.pendingPermissionApkPath ?: return
        if (!updater.needsInstallPermission()) {
            _uiState.update {
                it.copy(
                    updateState = it.updateState.copy(
                        pendingPermissionApkPath = null,
                        pendingInstallAction = InstallAction.InstallApk(apkPath),
                        statusText = "Đang mở trình cài đặt cập nhật..."
                    )
                )
            }
        } else {
            showToast("Chưa bật quyền cài đặt ứng dụng")
        }
    }

    fun consumeInstallAction() {
        _uiState.update {
            it.copy(updateState = it.updateState.copy(pendingInstallAction = null))
        }
    }

    fun consumeToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun dismissActionBanner() {
        _uiState.update { it.copy(actionBanner = null) }
    }

    private fun showToast(msg: String) {
        _uiState.update { it.copy(toastMessage = msg) }
    }

    private fun reportAction(message: String, isError: Boolean = false) {
        val nextId = ++feedbackSeq
        _uiState.update {
            it.copy(
                toastMessage = message,
                actionBanner = ActionFeedback(
                    id = nextId,
                    message = message,
                    isError = isError
                )
            )
        }
    }
}
