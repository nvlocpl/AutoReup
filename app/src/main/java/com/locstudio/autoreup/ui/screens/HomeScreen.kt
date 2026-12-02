package com.locstudio.autoreup.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BrandingWatermark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.locstudio.autoreup.AutoReupApp
import com.locstudio.autoreup.BuildConfig
import com.locstudio.autoreup.data.model.PipelineStage
import com.locstudio.autoreup.data.model.ProcessedHistoryItem
import com.locstudio.autoreup.data.model.PublishTarget
import com.locstudio.autoreup.data.model.WatermarkMode
import com.locstudio.autoreup.ui.components.VideoPreviewPlayer
import com.locstudio.autoreup.ui.theme.NeoBrutalButton
import com.locstudio.autoreup.ui.theme.NeoBrutalCard
import com.locstudio.autoreup.ui.theme.NeoFeatureTile
import com.locstudio.autoreup.ui.theme.NeoIconBadge
import com.locstudio.autoreup.ui.theme.NeoPalette
import com.locstudio.autoreup.ui.theme.NeoSectionHeader
import com.locstudio.autoreup.ui.theme.NeoTagChip
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

private enum class ActiveSheet {
    NONE, DOWNLOAD, ANTIDUP, BRAND, CAPTION, HISTORY, SETTINGS
}

private sealed interface PendingDownloadConfirm {
    data class FromUrl(val url: String) : PendingDownloadConfirm
    data object CurrentVideo : PendingDownloadConfirm
    data class HistoryItem(val item: ProcessedHistoryItem) : PendingDownloadConfirm
}

@Composable
fun HomeScreen(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val appUpdater = (context.applicationContext as AutoReupApp).appUpdater
    val clipboard = LocalClipboardManager.current
    var activeSheet by remember { mutableStateOf(ActiveSheet.NONE) }
    var pendingDownloadConfirm by remember { mutableStateOf<PendingDownloadConfirm?>(null) }
    var showPositionEditor by remember { mutableStateOf(false) }

    val logoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importBrandLogo(uri)
        }
    }

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.onReturnedFromInstallPermission()
    }

    LaunchedEffect(state.updateState.pendingInstallAction) {
        val action = state.updateState.pendingInstallAction ?: return@LaunchedEffect
        viewModel.consumeInstallAction()
        when (action) {
            InstallAction.RequestPermission -> {
                unknownSourcesLauncher.launch(appUpdater.createUnknownSourcesSettingsIntent())
            }
            is InstallAction.InstallApk -> {
                runCatching {
                    context.startActivity(appUpdater.createInstallApkIntent(File(action.apkPath)))
                }.onFailure {
                    Toast.makeText(context, "Không mở được trình cài đặt APK", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage ?: return@LaunchedEffect
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        viewModel.consumeToast()
    }

    LaunchedEffect(state.actionBanner?.id) {
        if (state.actionBanner != null) {
            delay(4800L)
            viewModel.dismissActionBanner()
        }
    }

    val isBusy = state.stage == PipelineStage.DOWNLOADING || state.stage == PipelineStage.PROCESSING

    Scaffold(
        containerColor = NeoPalette.CreamBg
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Brand Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AutoReup 95%",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "Tải xuống • Lách • Thương hiệu • Share",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val hasUpdate = state.updateState.availableRelease != null
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(11.dp))
                        .background(
                            if (hasUpdate) NeoPalette.PinkBg else NeoPalette.White,
                            RoundedCornerShape(11.dp)
                        )
                        .border(2.dp, NeoPalette.Ink, RoundedCornerShape(11.dp))
                        .clickable { activeSheet = ActiveSheet.SETTINGS }
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Cài đặt",
                            tint = NeoPalette.Ink,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (hasUpdate) "Cài đặt • Mới" else "Cài đặt",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                }
            }

            // Explicit Action Feedback Banner so every save, copy, delete, or error confirms clearly
            val banner = state.actionBanner
            AnimatedVisibility(visible = banner != null) {
                if (banner != null) {
                    NeoBrutalCard(
                        containerColor = if (banner.isError) NeoPalette.DangerBg else NeoPalette.MintBg,
                        cornerRadius = 12.dp,
                        shadowOffset = 3.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (banner.isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = if (banner.isError) NeoPalette.DangerRed else NeoPalette.MintAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = banner.message,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = if (banner.isError) NeoPalette.DangerRed else NeoPalette.Ink
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = viewModel::dismissActionBanner,
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Đóng thông báo",
                                    tint = NeoPalette.Ink,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Step 1 Hero Card: Paste Link & One-Tap Run
            NeoBrutalCard(
                containerColor = NeoPalette.YellowBg,
                cornerRadius = 18.dp,
                contentPadding = PaddingValues(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        NeoIconBadge(
                            icon = Icons.Rounded.Link,
                            badgeColor = NeoPalette.YellowAccent,
                            size = 38.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Bước 1 • Dán link TikTok",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Tự lấy bản gốc không logo hoặc Share thẳng từ TikTok",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(NeoPalette.White, RoundedCornerShape(8.dp))
                                .border(2.dp, NeoPalette.Ink, RoundedCornerShape(8.dp))
                                .clickable(enabled = !isBusy) {
                                    val clipText = clipboard.getText()?.text
                                    viewModel.onPasteText(clipText)
                                }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentPaste,
                                    contentDescription = "Dán link",
                                    tint = NeoPalette.Ink,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text("Dán", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = state.urlInput,
                        onValueChange = viewModel::onUrlChanged,
                        placeholder = {
                            Text(
                                "https://vt.tiktok.com/... hoặc dán nguyên đoạn Share",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        enabled = !isBusy,
                        trailingIcon = {
                            if (state.urlInput.isNotBlank() && !isBusy) {
                                IconButton(onClick = { viewModel.clearInput() }) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "Xóa", tint = NeoPalette.Ink)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NeoPalette.Ink,
                            unfocusedBorderColor = NeoPalette.Ink,
                            focusedContainerColor = NeoPalette.White,
                            unfocusedContainerColor = NeoPalette.White,
                            disabledContainerColor = NeoPalette.SoftGray,
                            disabledBorderColor = NeoPalette.Ink
                        )
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        NeoBrutalButton(
                            text = "Tải xuống",
                            icon = Icons.Rounded.Download,
                            containerColor = NeoPalette.SkyBg,
                            enabled = !isBusy,
                            fillHeight = true,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            onClick = {
                                if (state.urlInput.isBlank()) {
                                    viewModel.reportMissingLink()
                                } else {
                                    pendingDownloadConfirm = PendingDownloadConfirm.FromUrl(state.urlInput)
                                }
                            }
                        )
                        NeoBrutalButton(
                            text = if (isBusy) "Đang chạy..." else "Chạy 4 bước",
                            icon = Icons.Rounded.Bolt,
                            containerColor = NeoPalette.MintBg,
                            enabled = !isBusy,
                            fillHeight = true,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            onClick = viewModel::runFullPipeline
                        )
                    }
                }
            }

            // Live Progress / Error Banner
            AnimatedVisibility(
                visible = state.stage == PipelineStage.DOWNLOADING ||
                    state.stage == PipelineStage.PROCESSING ||
                    state.stage == PipelineStage.ERROR
            ) {
                val bannerColor = when (state.stage) {
                    PipelineStage.ERROR -> NeoPalette.DangerBg
                    else -> NeoPalette.White
                }
                NeoBrutalCard(containerColor = bannerColor) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = state.statusMessage,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f)
                            )
                            if (isBusy) {
                                NeoTagChip(
                                    text = "${state.progressPercent}%",
                                    backgroundColor = NeoPalette.YellowBg
                                )
                            }
                        }
                        if (isBusy) {
                            LinearProgressIndicator(
                                progress = { state.progressPercent.coerceIn(0, 100) / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .border(1.5.dp, NeoPalette.Ink, RoundedCornerShape(6.dp)),
                                color = NeoPalette.MintAccent,
                                trackColor = NeoPalette.SoftGray
                            )
                        }
                        if (state.stage == PipelineStage.ERROR && !state.errorMessage.isNullOrBlank()) {
                            SelectionContainer {
                                Text(
                                    text = state.errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall.copy(color = NeoPalette.DangerRed)
                                )
                            }
                            NeoBrutalButton(
                                text = "Thử chạy lại",
                                icon = Icons.Rounded.Refresh,
                                containerColor = NeoPalette.YellowBg,
                                onClick = viewModel::retryLastAction
                            )
                        }
                    }
                }
            }

            // Step 4 Ready / Downloaded Card: Video Preview + Caption + Share or Continue Processing
            val processed = state.processedVideo
            AnimatedVisibility(
                visible = (state.stage == PipelineStage.READY || state.stage == PipelineStage.DOWNLOADED) &&
                    processed != null
            ) {
                if (processed != null) {
                    ReadyPublishCard(
                        processed = processed,
                        authorHandle = state.downloadedVideo?.authorHandle.orEmpty(),
                        editableCaption = state.editableCaption,
                        canReprocess = state.downloadedVideo != null || processed.sourceFilePath.isNotBlank() || state.urlInput.isNotBlank(),
                        isVideoPaused = showPositionEditor || activeSheet != ActiveSheet.NONE,
                        onCaptionChange = viewModel::onCaptionChanged,
                        onCopyCaption = viewModel::copyCaptionNow,
                        onAdjustPosition = { showPositionEditor = true },
                        onDownloadToDevice = { pendingDownloadConfirm = PendingDownloadConfirm.CurrentVideo },
                        onPublish = viewModel::publishTo,
                        onReprocess = viewModel::reprocessCurrentVideo,
                        onReset = { viewModel.clearInput() }
                    )
                }
            }

            // Neo-Brutalism 2x2 Feature Configuration Grid (matching the uploaded reference image)
            NeoSectionHeader(
                title = "Cấu hình quy trình khép kín",
                accentColor = NeoPalette.MintAccent,
                trailing = "4 bước"
            )

            val antiDup = state.settings.antiDup
            val framingShort = when (state.settings.framingMode) {
                com.locstudio.autoreup.data.model.VideoFramingMode.SMART_BLUR_DUAL -> "Nền mờ YT+TT"
                com.locstudio.autoreup.data.model.VideoFramingMode.FULL_9_16_BLUR_OTHERS -> "Tràn viền 9:16"
                com.locstudio.autoreup.data.model.VideoFramingMode.SAFE_BLACK_BOX -> "Khung đen 900px"
            }
            val antiDupSummary = if (antiDup.enabled) {
                String.format(
                    Locale.US,
                    "%.2fx • Zoom %d%% • %s",
                    antiDup.speedMultiplier,
                    antiDup.zoomPercent.toInt(),
                    framingShort
                )
            } else {
                "Tắt lách • $framingShort"
            }

            val brand = state.settings.brand
            val brandStyleTag = if (brand.subText.isNotBlank()) {
                "${brand.style.label} + ${brand.subStyle.label}"
            } else {
                brand.style.label
            }
            val brandSummary = when (brand.mode) {
                WatermarkMode.OFF -> "Đang tắt nhãn"
                WatermarkMode.TEXT -> "$brandStyleTag • ${brand.channelName} • Mờ ${brand.opacityPercent}%"
                WatermarkMode.LOGO -> "Logo PNG • ${brand.position.shortLabel}"
                WatermarkMode.BOTH -> "Logo + $brandStyleTag • ${brand.channelName}"
            }

            val caption = state.settings.caption
            val captionSummary = buildString {
                append(if (caption.stripOldHashtags) "Lọc tag cũ" else "Giữ tag cũ")
                append(" • ")
                append(caption.defaultHashtags.ifBlank { "Chưa có hashtag" })
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeoFeatureTile(
                    title = "Lách thuật toán",
                    subtitle = antiDupSummary,
                    icon = Icons.Rounded.Speed,
                    cardColor = NeoPalette.LavenderBg,
                    badgeColor = NeoPalette.LavenderAccent,
                    active = antiDup.enabled,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    onClick = { activeSheet = ActiveSheet.ANTIDUP }
                )
                NeoFeatureTile(
                    title = "Thương hiệu",
                    subtitle = brandSummary,
                    icon = Icons.Rounded.BrandingWatermark,
                    cardColor = NeoPalette.PeachBg,
                    badgeColor = NeoPalette.PeachAccent,
                    active = brand.mode != WatermarkMode.OFF,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    onClick = { activeSheet = ActiveSheet.BRAND }
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeoFeatureTile(
                    title = "Hashtag & Tiêu đề",
                    subtitle = captionSummary,
                    icon = Icons.Rounded.Tag,
                    cardColor = NeoPalette.SkyBg,
                    badgeColor = NeoPalette.SkyAccent,
                    active = caption.stripOldHashtags,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    onClick = { activeSheet = ActiveSheet.CAPTION }
                )
                NeoFeatureTile(
                    title = "Lịch sử xuất",
                    subtitle = if (state.history.isEmpty()) "Chưa có video" else "${state.history.size} video đã xử lý",
                    icon = Icons.Rounded.History,
                    cardColor = NeoPalette.PinkBg,
                    badgeColor = NeoPalette.PinkAccent,
                    active = state.history.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    onClick = { activeSheet = ActiveSheet.HISTORY }
                )
            }

            // Dedicated Download entry card so users always find "Tải xuống" easily
            val downloadableCount = remember(state.history) {
                state.history.count { File(it.outputFilePath).exists() }
            }
            NeoBrutalCard(
                containerColor = NeoPalette.SkyBg,
                cornerRadius = 16.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 13.dp),
                onClick = { activeSheet = ActiveSheet.DOWNLOAD }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NeoIconBadge(
                        icon = Icons.Rounded.Download,
                        badgeColor = NeoPalette.SkyAccent,
                        size = 40.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Tải xuống",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (state.processedVideo != null) {
                                "Lưu video hiện tại vào Download/AutoReup hoặc tải link mới"
                            } else {
                                "Tải video không logo vào thư mục Download trên máy"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    NeoTagChip(
                        text = if (downloadableCount > 0) "$downloadableCount video" else "Mở tải xuống",
                        backgroundColor = NeoPalette.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }

    when (activeSheet) {
        ActiveSheet.NONE -> Unit
        ActiveSheet.DOWNLOAD -> DownloadSheet(
            initialUrl = state.urlInput,
            currentProcessed = state.processedVideo,
            historyItems = state.history,
            isBusy = isBusy,
            onDownloadFromUrl = { enteredUrl ->
                if (enteredUrl.isBlank()) {
                    viewModel.reportMissingLink()
                } else {
                    activeSheet = ActiveSheet.NONE
                    pendingDownloadConfirm = PendingDownloadConfirm.FromUrl(enteredUrl)
                }
            },
            onDownloadCurrent = {
                activeSheet = ActiveSheet.NONE
                pendingDownloadConfirm = PendingDownloadConfirm.CurrentVideo
            },
            onDownloadHistoryItem = { item ->
                activeSheet = ActiveSheet.NONE
                pendingDownloadConfirm = PendingDownloadConfirm.HistoryItem(item)
            },
            onOpenHistoryItem = viewModel::loadFromHistory,
            onDismiss = { activeSheet = ActiveSheet.NONE }
        )
        ActiveSheet.ANTIDUP -> AntiDupSettingsSheet(
            config = state.settings.antiDup,
            framingMode = state.settings.framingMode,
            onSave = viewModel::updateAntiDup,
            onDismiss = { activeSheet = ActiveSheet.NONE }
        )
        ActiveSheet.BRAND -> {
            val activeCleanSource = state.processedVideo?.sourceFilePath?.takeIf { it.isNotBlank() && File(it).exists() }
                ?: state.downloadedVideo?.localFilePath?.takeIf { it.isNotBlank() && File(it).exists() }
            BrandSettingsSheet(
                config = state.settings.brand,
                framingMode = state.settings.framingMode,
                activeVideoSourcePath = activeCleanSource,
                onSelectFramingMode = { mode ->
                    viewModel.updateAntiDup(state.settings.antiDup, mode)
                },
                onPickLogoPng = { logoPickerLauncher.launch(arrayOf("image/png", "image/*")) },
                onSave = viewModel::updateBrand,
                onDismiss = { activeSheet = ActiveSheet.NONE }
            )
        }
        ActiveSheet.CAPTION -> CaptionSettingsSheet(
            config = state.settings.caption,
            onSave = viewModel::updateCaptionConfig,
            onDismiss = { activeSheet = ActiveSheet.NONE }
        )
        ActiveSheet.HISTORY -> HistorySheet(
            items = state.history,
            onSelect = viewModel::loadFromHistory,
            onDownload = { item ->
                activeSheet = ActiveSheet.NONE
                pendingDownloadConfirm = PendingDownloadConfirm.HistoryItem(item)
            },
            onDelete = viewModel::deleteHistoryItem,
            onDismiss = { activeSheet = ActiveSheet.NONE }
        )
        ActiveSheet.SETTINGS -> AppSettingsSheet(
            currentVersion = BuildConfig.VERSION_NAME,
            autoRunOnShare = state.settings.autoRunOnShare,
            configuredRepo = viewModel.effectiveUpdateRepo(),
            updateState = state.updateState,
            onToggleAutoRunOnShare = viewModel::setAutoRunOnShare,
            onCheckUpdate = viewModel::saveAndCheckUpdateRepo,
            onDownloadAndInstall = viewModel::downloadAndInstallUpdate,
            onDismiss = { activeSheet = ActiveSheet.NONE }
        )
    }

    val confirmTarget = pendingDownloadConfirm
    if (confirmTarget != null) {
        val confirmBody = when (confirmTarget) {
            is PendingDownloadConfirm.FromUrl ->
                "Bạn có đồng ý tải video gốc không logo từ link TikTok này và lưu về thư mục Download/AutoReup & Movies/AutoReup trên máy không?"
            is PendingDownloadConfirm.CurrentVideo,
            is PendingDownloadConfirm.HistoryItem ->
                "Bạn có đồng ý lưu video này về thư mục Download/AutoReup & Movies/AutoReup trên điện thoại không?"
        }
        AlertDialog(
            onDismissRequest = {
                pendingDownloadConfirm = null
                viewModel.notifyDownloadCancelled()
            },
            containerColor = NeoPalette.CreamBg,
            title = {
                Text(
                    text = "Xác nhận tải video xuống máy?",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = confirmBody,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingDownloadConfirm = null
                        viewModel.notifyDownloadCancelled()
                    }
                ) {
                    Text(
                        text = "Hủy",
                        style = MaterialTheme.typography.labelLarge.copy(color = NeoPalette.MutedInk)
                    )
                }
            },
            confirmButton = {
                NeoBrutalButton(
                    text = "Đồng ý, Tải về",
                    icon = Icons.Rounded.Download,
                    containerColor = NeoPalette.SkyBg,
                    modifier = Modifier.widthIn(min = 148.dp),
                    onClick = {
                        val action = confirmTarget
                        pendingDownloadConfirm = null
                        when (action) {
                            is PendingDownloadConfirm.FromUrl -> viewModel.downloadFromUrl(action.url)
                            is PendingDownloadConfirm.CurrentVideo -> viewModel.downloadCurrentVideoToDevice()
                            is PendingDownloadConfirm.HistoryItem -> viewModel.downloadHistoryItemToDevice(action.item)
                        }
                    }
                )
            }
        )
    }

    val editingProcessed = state.processedVideo
    if (showPositionEditor && editingProcessed != null) {
        val cleanSourceForEditor = editingProcessed.sourceFilePath
            .takeIf { it.isNotBlank() && File(it).exists() }
            ?: state.downloadedVideo?.localFilePath?.takeIf { it.isNotBlank() && File(it).exists() }
        WatermarkPositionEditorDialog(
            brand = state.settings.brand,
            framingMode = state.settings.framingMode,
            sourceVideoPath = cleanSourceForEditor,
            hasLoadedVideo = true,
            onConfirm = { updatedBrand, updatedFraming ->
                showPositionEditor = false
                viewModel.applyBrandPositionAndReprocess(
                    updatedBrand = updatedBrand,
                    updatedFramingMode = updatedFraming,
                    triggerReprocess = true
                )
            },
            onDismiss = { showPositionEditor = false }
        )
    }
}

@Composable
private fun ReadyPublishCard(
    processed: com.locstudio.autoreup.data.model.ProcessedVideo,
    authorHandle: String,
    editableCaption: String,
    canReprocess: Boolean,
    isVideoPaused: Boolean,
    onCaptionChange: (String) -> Unit,
    onCopyCaption: () -> Unit,
    onAdjustPosition: () -> Unit,
    onDownloadToDevice: () -> Unit,
    onPublish: (PublishTarget) -> Unit,
    onReprocess: () -> Unit,
    onReset: () -> Unit
) {
    val sizeMb = String.format(Locale.US, "%.1f MB", processed.fileSizeBytes / (1024f * 1024f))
    val isDownloadOnly = !processed.isProcessed

    NeoBrutalCard(
        containerColor = if (isDownloadOnly) NeoPalette.SkyBg else NeoPalette.MintBg,
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    NeoIconBadge(
                        icon = if (isDownloadOnly) Icons.Rounded.Download else Icons.Rounded.AutoFixHigh,
                        badgeColor = if (isDownloadOnly) NeoPalette.SkyAccent else NeoPalette.MintAccent,
                        size = 36.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isDownloadOnly) "Đã tải sạch • Bản gốc" else "Bước 4 • Sẵn sàng đăng",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${processed.width}x${processed.height} • $sizeMb • " +
                                if (processed.savedToDevice) "Đã lưu Download/AutoReup" else "Chưa lưu ra máy (chỉ để đăng)",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (authorHandle.isNotBlank()) {
                    NeoTagChip(
                        text = "@$authorHandle",
                        backgroundColor = NeoPalette.White,
                        modifier = Modifier.widthIn(max = 128.dp)
                    )
                }
            }

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                VideoPreviewPlayer(
                    filePath = processed.localFilePath,
                    isPaused = isVideoPaused
                )
            }

            if (!isDownloadOnly && canReprocess) {
                NeoBrutalButton(
                    text = "Kéo chỉnh vị trí nhãn",
                    icon = Icons.Rounded.OpenWith,
                    containerColor = NeoPalette.PeachBg,
                    onClick = onAdjustPosition
                )
            }

            if (isDownloadOnly && canReprocess) {
                NeoBrutalButton(
                    text = "Lách & Đóng nhãn tiếp (Bước 2–4)",
                    icon = Icons.Rounded.Bolt,
                    containerColor = NeoPalette.MintBg,
                    onClick = onReprocess
                )
            }

            OutlinedTextField(
                value = editableCaption,
                onValueChange = onCaptionChange,
                label = { Text("Tiêu đề + Hashtag (đã copy vào Clipboard)") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeoPalette.Ink,
                    unfocusedBorderColor = NeoPalette.Ink,
                    focusedContainerColor = NeoPalette.White,
                    unfocusedContainerColor = NeoPalette.White
                ),
                trailingIcon = {
                    IconButton(onClick = onCopyCaption) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = NeoPalette.Ink)
                    }
                }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeoBrutalButton(
                    text = "Tải xuống",
                    icon = Icons.Rounded.Download,
                    containerColor = NeoPalette.SkyBg,
                    fillHeight = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    onClick = onDownloadToDevice
                )
                NeoBrutalButton(
                    text = "Share khác",
                    icon = Icons.Rounded.Share,
                    containerColor = NeoPalette.White,
                    fillHeight = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    onClick = { onPublish(PublishTarget.SYSTEM_SHARE) }
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeoBrutalButton(
                    text = "Đăng TikTok",
                    icon = Icons.Rounded.PlayCircle,
                    containerColor = NeoPalette.PinkBg,
                    fillHeight = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    onClick = { onPublish(PublishTarget.TIKTOK) }
                )
                NeoBrutalButton(
                    text = "Đăng Shorts",
                    icon = Icons.Rounded.VideoLibrary,
                    containerColor = NeoPalette.YellowBg,
                    fillHeight = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    onClick = { onPublish(PublishTarget.YOUTUBE_SHORTS) }
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!isDownloadOnly && canReprocess) {
                    NeoBrutalButton(
                        text = "Render lại",
                        icon = Icons.Rounded.Refresh,
                        containerColor = NeoPalette.LavenderBg,
                        fillHeight = true,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onClick = onReprocess
                    )
                }
                NeoBrutalButton(
                    text = "Video mới",
                    icon = Icons.Rounded.Clear,
                    containerColor = NeoPalette.White,
                    fillHeight = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    onClick = onReset
                )
            }
        }
    }
}
