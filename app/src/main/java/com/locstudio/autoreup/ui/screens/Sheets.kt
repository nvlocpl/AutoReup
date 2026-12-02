package com.locstudio.autoreup.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Share
import androidx.compose.ui.BiasAlignment
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.locstudio.autoreup.data.model.AntiDupConfig
import com.locstudio.autoreup.data.model.BrandConfig
import com.locstudio.autoreup.data.model.CaptionConfig
import com.locstudio.autoreup.data.model.ProcessedHistoryItem
import com.locstudio.autoreup.data.model.ProcessedVideo
import com.locstudio.autoreup.data.model.VideoFramingMode
import com.locstudio.autoreup.data.model.WatermarkMode
import com.locstudio.autoreup.data.model.WatermarkPosition
import com.locstudio.autoreup.data.model.WatermarkStyle
import com.locstudio.autoreup.data.model.WatermarkSubStyle
import com.locstudio.autoreup.media.WatermarkBitmapFactory
import com.locstudio.autoreup.publish.CaptionProcessor
import com.locstudio.autoreup.ui.theme.NeoBrutalButton
import com.locstudio.autoreup.ui.theme.NeoBrutalCard
import com.locstudio.autoreup.ui.theme.NeoIconBadge
import com.locstudio.autoreup.ui.theme.NeoPalette
import com.locstudio.autoreup.ui.theme.NeoTagChip
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AntiDupSettingsSheet(
    config: AntiDupConfig,
    framingMode: VideoFramingMode,
    onSave: (AntiDupConfig, VideoFramingMode) -> Unit,
    onDismiss: () -> Unit
) {
    var local by remember(config) { mutableStateOf(config) }
    var localFraming by remember(framingMode) { mutableStateOf(framingMode) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NeoPalette.CreamBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp)
        ) {
            Text(
                text = "Bước 2 • Lách thuật toán",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(10.dp))

            NeoBrutalCard(containerColor = NeoPalette.LavenderBg) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Bật xử lý tránh trùng lặp", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Đổi tốc độ, zoom khung, chỉnh màu & xóa metadata",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = local.enabled,
                        onCheckedChange = { local = local.copy(enabled = it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = NeoPalette.White,
                            checkedTrackColor = NeoPalette.LavenderAccent
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeoBrutalButton(
                    text = "Chuẩn 1.03x",
                    containerColor = NeoPalette.MintBg,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        local = AntiDupConfig(
                            enabled = true,
                            speedMultiplier = 1.03f,
                            zoomPercent = 102f,
                            brightnessBoost = 3f,
                            contrastBoost = 0.05f,
                            saturationBoost = 2f
                        )
                    }
                )
                NeoBrutalButton(
                    text = "Mạnh 1.06x",
                    containerColor = NeoPalette.YellowBg,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        local = AntiDupConfig(
                            enabled = true,
                            speedMultiplier = 1.06f,
                            zoomPercent = 105f,
                            brightnessBoost = 5f,
                            contrastBoost = 0.08f,
                            saturationBoost = 4f
                        )
                    }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            SliderControl(
                label = "Tốc độ video + âm thanh",
                valueText = String.format(Locale.US, "%.2fx", local.speedMultiplier),
                value = local.speedMultiplier,
                valueRange = 1.00f..1.15f,
                accentColor = NeoPalette.LavenderAccent,
                onValueChange = { local = local.copy(speedMultiplier = (it * 100f).roundToInt() / 100f) }
            )
            SliderControl(
                label = "Zoom cắt viền trung tâm",
                valueText = "${local.zoomPercent.roundToInt()}%",
                value = local.zoomPercent,
                valueRange = 100f..115f,
                accentColor = NeoPalette.LavenderAccent,
                onValueChange = { local = local.copy(zoomPercent = it.roundToInt().toFloat()) }
            )
            SliderControl(
                label = "Chỉnh nhẹ ánh sáng",
                valueText = "${if (local.brightnessBoost >= 0) "+" else ""}${local.brightnessBoost.roundToInt()}",
                value = local.brightnessBoost,
                valueRange = -15f..15f,
                accentColor = NeoPalette.LavenderAccent,
                onValueChange = { local = local.copy(brightnessBoost = it.roundToInt().toFloat()) }
            )
            SliderControl(
                label = "Chỉnh nhẹ tương phản",
                valueText = String.format(Locale.US, "%+.2f", local.contrastBoost),
                value = local.contrastBoost,
                valueRange = -0.20f..0.20f,
                accentColor = NeoPalette.LavenderAccent,
                onValueChange = { local = local.copy(contrastBoost = (it * 100f).roundToInt() / 100f) }
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text("Chuẩn khung hình 1080x1920 (YouTube & TikTok)", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VideoFramingMode.entries.forEach { modeOption ->
                    NeoSelectableChip(
                        text = modeOption.label,
                        selected = localFraming == modeOption,
                        selectedColor = NeoPalette.SkyBg,
                        onClick = { localFraming = modeOption }
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = localFraming.description,
                style = MaterialTheme.typography.bodySmall
            )

            Spacer(modifier = Modifier.height(12.dp))
            NeoBrutalButton(
                text = "Lưu cấu hình lách thuật toán",
                containerColor = NeoPalette.MintBg,
                onClick = {
                    onSave(local, localFraming)
                    onDismiss()
                }
            )
            Spacer(modifier = Modifier.height(22.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BrandSettingsSheet(
    config: BrandConfig,
    framingMode: VideoFramingMode = VideoFramingMode.SMART_BLUR_DUAL,
    activeVideoSourcePath: String? = null,
    onSelectFramingMode: (VideoFramingMode) -> Unit = {},
    onPickLogoPng: () -> Unit,
    onSave: (BrandConfig) -> Unit,
    onDismiss: () -> Unit
) {
    // Key on Unit so picking a PNG logo does not wipe unsaved edits in the open sheet.
    var local by remember { mutableStateOf(config) }
    var showPositionDragDialog by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current

    val logoBitmap: Bitmap? = remember(config.logoPath) {
        WatermarkBitmapFactory.decodeSampledBitmap(config.logoPath, maxEdgePx = 256)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NeoPalette.CreamBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp)
        ) {
            Text(
                text = "Bước 3 • Đóng nhãn thương hiệu",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(10.dp))

            Text("Chế độ hiển thị", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WatermarkMode.entries.forEach { mode ->
                    val selected = local.mode == mode
                    NeoSelectableChip(
                        text = mode.label,
                        selected = selected,
                        selectedColor = NeoPalette.PeachBg,
                        onClick = { local = local.copy(mode = mode) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = local.channelName,
                onValueChange = { local = local.copy(channelName = it) },
                label = { Text("Dòng chữ chính (Tên kênh / 1 dòng)") },
                placeholder = {
                    Text(
                        "vd: @TenKenh hoặc chữ muốn gắn",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                trailingIcon = {
                    if (local.channelName.isNotEmpty()) {
                        IconButton(onClick = { local = local.copy(channelName = "") }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Xóa chữ chính", tint = NeoPalette.Ink)
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeoPalette.Ink,
                    unfocusedBorderColor = NeoPalette.Ink,
                    focusedContainerColor = NeoPalette.White,
                    unfocusedContainerColor = NeoPalette.White
                )
            )

            Spacer(modifier = Modifier.height(10.dp))
            val hasSubLine = local.subText.isNotBlank()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Chế độ chữ:",
                    style = MaterialTheme.typography.titleMedium
                )
                NeoTagChip(
                    text = if (hasSubLine) "2 dòng • Trên + Dưới" else "1 dòng • ${WatermarkStyle.entries.size} kiểu",
                    backgroundColor = if (hasSubLine) NeoPalette.MintBg else NeoPalette.SkyBg
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = local.subText,
                onValueChange = { local = local.copy(subText = it) },
                label = { Text("Dòng chữ phụ bên dưới (bỏ trống = 1 dòng)") },
                placeholder = {
                    Text(
                        "vd: mỗi ngày (để trống để dùng tem 1 dòng)",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                trailingIcon = {
                    if (hasSubLine) {
                        IconButton(onClick = { local = local.copy(subText = "") }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Xóa dòng phụ dùng 1 dòng", tint = NeoPalette.Ink)
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeoPalette.Ink,
                    unfocusedBorderColor = NeoPalette.Ink,
                    focusedContainerColor = NeoPalette.White,
                    unfocusedContainerColor = NeoPalette.White
                )
            )

            if (local.mode != WatermarkMode.OFF) {
                Spacer(modifier = Modifier.height(12.dp))
                val activePreviewTag = if (hasSubLine) {
                    "${local.style.label} + ${local.subStyle.label}"
                } else {
                    local.style.label
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Xem trước thực tế",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Box(modifier = Modifier.widthIn(max = 200.dp)) {
                        NeoTagChip(
                            text = activePreviewTag,
                            backgroundColor = NeoPalette.PeachBg
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))

                // Large real-time preview combining current line(s), style, sub-style, and opacity
                val heroPreviewBitmap = remember(local.channelName, local.subText, local.style, local.subStyle) {
                    WatermarkBitmapFactory.createStylePreviewBitmap(
                        mainText = local.channelName,
                        subText = local.subText,
                        style = local.style,
                        subStyle = local.subStyle,
                        targetWidth = 420,
                        context = context
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(94.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Color(0xFF0F172A),
                                    Color(0xFF1E1B4B),
                                    Color(0xFF134E4A)
                                )
                            )
                        )
                        .border(2.dp, NeoPalette.Ink, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = heroPreviewBitmap.asImageBitmap(),
                        contentDescription = activePreviewTag,
                        contentScale = ContentScale.Fit,
                        alpha = (local.opacityPercent.coerceIn(15, 100) / 100f),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Kiểu chữ dòng trên / 1 dòng (${WatermarkStyle.entries.size})",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    NeoTagChip(
                        text = local.style.label,
                        backgroundColor = NeoPalette.PeachBg
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))

                val topPreviewText = local.channelName.ifBlank { "Tên Kênh" }
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(WatermarkStyle.entries, key = { it.name }) { styleOption ->
                        val isSelected = local.style == styleOption
                        val thumbBitmap = remember(topPreviewText, styleOption) {
                            WatermarkBitmapFactory.createStylePreviewBitmap(
                                mainText = topPreviewText,
                                subText = "",
                                style = styleOption,
                                subStyle = local.subStyle,
                                targetWidth = 240,
                                context = context
                            )
                        }
                        StylePreviewOptionCard(
                            thumbBitmap = thumbBitmap,
                            title = styleOption.label,
                            badgeText = if (isSelected) "✓ Đang chọn" else styleOption.badgeTag,
                            isSelected = isSelected,
                            selectedCardColor = NeoPalette.PeachBg,
                            onClick = { local = local.copy(style = styleOption) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Kiểu chữ dòng dưới (${WatermarkSubStyle.entries.size})",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    NeoTagChip(
                        text = if (hasSubLine) local.subStyle.label else "Nhập dòng phụ để dùng",
                        backgroundColor = if (hasSubLine) NeoPalette.MintBg else NeoPalette.SoftGray
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))

                val bottomPreviewText = local.subText.ifBlank { "mỗi ngày" }
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (hasSubLine) 1f else 0.78f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(WatermarkSubStyle.entries, key = { it.name }) { subOption ->
                        val isSelected = local.subStyle == subOption
                        val thumbBitmap = remember(bottomPreviewText, subOption) {
                            WatermarkBitmapFactory.createSubStylePreviewBitmap(
                                subText = bottomPreviewText,
                                subStyle = subOption,
                                targetWidth = 220,
                                context = context
                            )
                        }
                        StylePreviewOptionCard(
                            thumbBitmap = thumbBitmap,
                            title = subOption.label,
                            badgeText = if (isSelected) "✓ Đang chọn" else subOption.badgeTag,
                            isSelected = isSelected,
                            selectedCardColor = NeoPalette.MintBg,
                            onClick = { local = local.copy(subStyle = subOption) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            NeoBrutalCard(containerColor = NeoPalette.White, contentPadding = PaddingValues(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (logoBitmap != null) {
                            Image(
                                bitmap = logoBitmap.asImageBitmap(),
                                contentDescription = "Logo PNG",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(NeoPalette.SoftGray)
                                    .border(1.5.dp, NeoPalette.Ink, RoundedCornerShape(8.dp))
                                    .padding(4.dp)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(NeoPalette.SoftGray)
                                    .border(1.5.dp, NeoPalette.Ink, RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Image, contentDescription = null, tint = NeoPalette.Ink)
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Logo PNG của kênh",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (logoBitmap != null) "Đã lưu PNG trên máy" else "Chưa chọn ảnh PNG",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    NeoBrutalButton(
                        text = "Chọn PNG",
                        containerColor = NeoPalette.YellowBg,
                        modifier = Modifier.widthIn(min = 104.dp),
                        onClick = onPickLogoPng
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text("Vị trí (Tối ưu Safe Zone TikTok/Shorts)", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SafeZonePreviewBox(
                    selectedPosition = local.position,
                    customCenterX = local.customCenterX,
                    customCenterY = local.customCenterY,
                    label = local.channelName.ifBlank { "LOGO" },
                    opacityPercent = local.opacityPercent
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WatermarkPosition.entries.forEach { pos ->
                        val chipText = if (pos == WatermarkPosition.CUSTOM && local.position == WatermarkPosition.CUSTOM) {
                            "${pos.label} (${(local.customCenterX * 100).roundToInt()}%, ${(local.customCenterY * 100).roundToInt()}%)"
                        } else {
                            pos.label
                        }
                        NeoSelectableChip(
                            text = chipText,
                            selected = local.position == pos,
                            selectedColor = NeoPalette.MintBg,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                if (pos == WatermarkPosition.CUSTOM) {
                                    showPositionDragDialog = true
                                } else {
                                    local = local.copy(position = pos)
                                }
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            NeoBrutalButton(
                text = "Kéo tự do vị trí trên khung video",
                icon = Icons.Rounded.OpenWith,
                containerColor = NeoPalette.SkyBg,
                onClick = { showPositionDragDialog = true }
            )

            Spacer(modifier = Modifier.height(12.dp))
            SliderControl(
                label = "Độ mờ (Opacity)",
                valueText = "${local.opacityPercent}%",
                value = local.opacityPercent.toFloat(),
                valueRange = 15f..100f,
                accentColor = NeoPalette.PeachAccent,
                onValueChange = { local = local.copy(opacityPercent = it.roundToInt()) }
            )
            SliderControl(
                label = "Kích thước nhãn (% chiều rộng)",
                valueText = "${local.scalePercent}%",
                value = local.scalePercent.toFloat(),
                valueRange = 12f..50f,
                accentColor = NeoPalette.PeachAccent,
                onValueChange = { local = local.copy(scalePercent = it.roundToInt()) }
            )

            Spacer(modifier = Modifier.height(8.dp))
            NeoBrutalButton(
                text = "Lưu cấu hình thương hiệu",
                containerColor = NeoPalette.PeachBg,
                onClick = {
                    onSave(local.copy(logoPath = config.logoPath))
                    onDismiss()
                }
            )
            Spacer(modifier = Modifier.height(22.dp))
        }
    }

    if (showPositionDragDialog) {
        WatermarkPositionEditorDialog(
            brand = local.copy(logoPath = config.logoPath),
            framingMode = framingMode,
            sourceVideoPath = activeVideoSourcePath,
            hasLoadedVideo = false,
            onConfirm = { edited, newFraming ->
                local = edited
                if (newFraming != framingMode) {
                    onSelectFramingMode(newFraming)
                }
                showPositionDragDialog = false
            },
            onDismiss = { showPositionDragDialog = false }
        )
    }
}

@Composable
private fun SafeZonePreviewBox(
    selectedPosition: WatermarkPosition,
    customCenterX: Float,
    customCenterY: Float,
    label: String,
    opacityPercent: Int
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .width(96.dp)
            .aspectRatio(9f / 16f)
            .clip(shape)
            .background(Color.Black)
            .border(2.5.dp, NeoPalette.Ink, shape)
            .padding(6.dp)
    ) {
        // Simulated 83.3% (900px / 1080px) centered content safe zone over #000000 padding
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.833f)
                .fillMaxHeight(0.833f)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFF1F2937))
                .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(4.dp))
        )
        // Simulated right-side TikTok/Shorts interaction bar
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(top = 34.dp)
                .width(12.dp)
                .height(64.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.White.copy(alpha = 0.16f))
        )
        // Simulated bottom caption safe zone
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.75f)
                .height(28.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.White.copy(alpha = 0.16f))
        )

        val previewAlign = when (selectedPosition) {
            WatermarkPosition.TOP_LEFT -> Alignment.TopStart
            WatermarkPosition.TOP_RIGHT -> Alignment.TopEnd
            WatermarkPosition.TOP_CENTER -> Alignment.TopCenter
            WatermarkPosition.BOTTOM_LEFT_SAFE -> Alignment.BottomStart
            WatermarkPosition.CENTER_SUBTLE -> Alignment.Center
            WatermarkPosition.CUSTOM -> BiasAlignment(
                horizontalBias = (customCenterX * 2f - 1f).coerceIn(-0.92f, 0.92f),
                verticalBias = (customCenterY * 2f - 1f).coerceIn(-0.92f, 0.92f)
            )
        }
        val bottomPad = if (selectedPosition == WatermarkPosition.BOTTOM_LEFT_SAFE) 36.dp else 6.dp

        Box(
            modifier = Modifier
                .align(previewAlign)
                .padding(top = if (selectedPosition == WatermarkPosition.CUSTOM) 0.dp else 8.dp, bottom = if (selectedPosition == WatermarkPosition.CUSTOM) 0.dp else bottomPad)
                .clip(RoundedCornerShape(6.dp))
                .background(NeoPalette.YellowBg.copy(alpha = (opacityPercent / 100f).coerceIn(0.2f, 1f)))
                .border(1.dp, NeoPalette.Ink, RoundedCornerShape(6.dp))
                .padding(horizontal = 5.dp, vertical = 2.dp)
        ) {
            Text(
                text = label.take(8),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaptionSettingsSheet(
    config: CaptionConfig,
    onSave: (CaptionConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var local by remember(config) { mutableStateOf(config) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val previewText = remember(local) {
        CaptionProcessor.buildFinalCaption(
            rawTitle = "Bí kíp edit video siêu nhanh @tacgia_cu #fyp #tiktok #xuhuong",
            config = local
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NeoPalette.CreamBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp)
        ) {
            Text(
                text = "Bước 4 • Lọc tiêu đề & Hashtag",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(10.dp))

            NeoBrutalCard(containerColor = NeoPalette.SkyBg, contentPadding = PaddingValues(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Xóa hết #hashtag cũ của video gốc",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = local.stripOldHashtags,
                            onCheckedChange = { local = local.copy(stripOldHashtags = it) },
                            colors = SwitchDefaults.colors(checkedTrackColor = NeoPalette.SkyAccent)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Xóa luôn @tên_kênh cũ trong tiêu đề",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = local.stripMentions,
                            onCheckedChange = { local = local.copy(stripMentions = it) },
                            colors = SwitchDefaults.colors(checkedTrackColor = NeoPalette.SkyAccent)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = local.defaultHashtags,
                onValueChange = { local = local.copy(defaultHashtags = it) },
                label = { Text("Bộ hashtag mặc định của Lộc") },
                placeholder = { Text("#shorts #tiktok #xuhuong #viral") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeoPalette.Ink,
                    unfocusedBorderColor = NeoPalette.Ink,
                    focusedContainerColor = NeoPalette.White,
                    unfocusedContainerColor = NeoPalette.White
                )
            )

            Spacer(modifier = Modifier.height(12.dp))
            Text("Xem trước kết quả sau khi lọc:", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            NeoBrutalCard(containerColor = NeoPalette.White, contentPadding = PaddingValues(12.dp)) {
                Text(text = previewText, style = MaterialTheme.typography.bodyMedium)
            }

            Spacer(modifier = Modifier.height(14.dp))
            NeoBrutalButton(
                text = "Lưu bộ hashtag mặc định",
                containerColor = NeoPalette.SkyBg,
                onClick = {
                    onSave(local.copy(defaultHashtags = CaptionProcessor.normalizeHashtags(local.defaultHashtags)))
                    onDismiss()
                }
            )
            Spacer(modifier = Modifier.height(22.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DownloadSheet(
    initialUrl: String,
    currentProcessed: ProcessedVideo?,
    historyItems: List<ProcessedHistoryItem>,
    isBusy: Boolean,
    onDownloadFromUrl: (String) -> Unit,
    onDownloadCurrent: () -> Unit,
    onDownloadHistoryItem: (ProcessedHistoryItem) -> Unit,
    onOpenHistoryItem: (ProcessedHistoryItem) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var linkInput by remember(initialUrl) { mutableStateOf(initialUrl) }
    val formatter = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
    val localItems = remember(historyItems) {
        historyItems.filter { File(it.outputFilePath).exists() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NeoPalette.CreamBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Tải xuống video về máy",
                style = MaterialTheme.typography.titleLarge
            )

            if (currentProcessed != null) {
                val sizeMb = String.format(Locale.US, "%.1f MB", currentProcessed.fileSizeBytes / (1024f * 1024f))
                NeoBrutalCard(containerColor = NeoPalette.MintBg, contentPadding = PaddingValues(13.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NeoIconBadge(
                                icon = Icons.Rounded.Download,
                                badgeColor = NeoPalette.MintAccent,
                                size = 36.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (currentProcessed.isProcessed) "Video đã xử lý đang mở" else "Video sạch đang mở",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${currentProcessed.width}x${currentProcessed.height} • $sizeMb",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        NeoBrutalButton(
                            text = "Lưu vào thư mục Download/AutoReup",
                            icon = Icons.Rounded.Download,
                            containerColor = NeoPalette.YellowBg,
                            onClick = onDownloadCurrent
                        )
                    }
                }
            }

            NeoBrutalCard(containerColor = NeoPalette.SkyBg, contentPadding = PaddingValues(13.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Tải nhanh video TikTok không logo",
                        style = MaterialTheme.typography.titleMedium
                    )
                    OutlinedTextField(
                        value = linkInput,
                        onValueChange = { linkInput = it },
                        placeholder = {
                            Text(
                                "https://vt.tiktok.com/... hoặc dán đoạn Share",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NeoPalette.Ink,
                            unfocusedBorderColor = NeoPalette.Ink,
                            focusedContainerColor = NeoPalette.White,
                            unfocusedContainerColor = NeoPalette.White
                        )
                    )
                    NeoBrutalButton(
                        text = if (isBusy) "Đang tải video..." else "Tải xuống về máy ngay",
                        icon = Icons.Rounded.Download,
                        containerColor = NeoPalette.YellowBg,
                        enabled = !isBusy,
                        onClick = {
                            onDismiss()
                            onDownloadFromUrl(linkInput)
                        }
                    )
                }
            }

            Text(
                text = "Video đã lưu trên máy (${localItems.size})",
                style = MaterialTheme.typography.titleMedium
            )

            if (localItems.isEmpty()) {
                NeoBrutalCard(containerColor = NeoPalette.White, contentPadding = PaddingValues(12.dp)) {
                    Text(
                        text = "Chưa có video nào được lưu. Dán link ở trên rồi bấm Tải xuống để lưu thẳng vào Download/AutoReup!",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    localItems.forEach { item ->
                        HistoryVideoRowCard(
                            item = item,
                            dateLabel = formatter.format(Date(item.createdAtMillis)),
                            onOpen = {
                                onOpenHistoryItem(item)
                                onDismiss()
                            },
                            onDownload = { onDownloadHistoryItem(item) },
                            onDelete = null
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HistorySheet(
    items: List<ProcessedHistoryItem>,
    onSelect: (ProcessedHistoryItem) -> Unit,
    onDownload: (ProcessedHistoryItem) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val formatter = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NeoPalette.CreamBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp)
        ) {
            Text(
                text = "Video đã xử lý gần đây (${items.size})",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(10.dp))

            if (items.isEmpty()) {
                NeoBrutalCard(containerColor = NeoPalette.PinkBg) {
                    Text(
                        text = "Chưa có video nào được render. Dán link TikTok ở màn hình chính để chạy ngay!",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items.forEach { item ->
                        HistoryVideoRowCard(
                            item = item,
                            dateLabel = formatter.format(Date(item.createdAtMillis)),
                            onOpen = {
                                onSelect(item)
                                onDismiss()
                            },
                            onDownload = { onDownload(item) },
                            onDelete = { onDelete(item.id) }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(22.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryVideoRowCard(
    item: ProcessedHistoryItem,
    dateLabel: String,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
    onDelete: (() -> Unit)?
) {
    NeoBrutalCard(
        containerColor = NeoPalette.White,
        contentPadding = PaddingValues(12.dp),
        onClick = onOpen
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    NeoTagChip(
                        text = dateLabel,
                        backgroundColor = NeoPalette.PinkBg
                    )
                    if (item.authorHandle.isNotBlank()) {
                        NeoTagChip(
                            text = "@${item.authorHandle}",
                            backgroundColor = NeoPalette.YellowBg
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = item.finalCaption.ifBlank { "(Không có tiêu đề)" },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onDownload,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    Icons.Rounded.Download,
                    contentDescription = "Tải xuống",
                    tint = NeoPalette.SkyAccent
                )
            }
            IconButton(
                onClick = onOpen,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    Icons.Rounded.Share,
                    contentDescription = "Mở lại",
                    tint = NeoPalette.Ink
                )
            }
            if (onDelete != null) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = "Xóa",
                        tint = NeoPalette.DangerRed
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSettingsSheet(
    currentVersion: String,
    autoRunOnShare: Boolean,
    configuredRepo: String,
    updateState: UpdateUiState,
    onToggleAutoRunOnShare: (Boolean) -> Unit,
    onCheckUpdate: (String) -> Unit,
    onDownloadAndInstall: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var repoInput by remember { mutableStateOf(configuredRepo) }
    var showAdvanced by remember { mutableStateOf(configuredRepo.isBlank()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NeoPalette.CreamBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Cài đặt ứng dụng",
                    style = MaterialTheme.typography.titleLarge
                )
                NeoTagChip(text = "v$currentVersion", backgroundColor = NeoPalette.MintBg)
            }

            NeoBrutalCard(containerColor = NeoPalette.MintBg, contentPadding = PaddingValues(13.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Tự chạy khi nhận Share từ TikTok",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Share link từ TikTok sang sẽ tự chạy luôn 4 bước, khỏi dán tay",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = autoRunOnShare,
                        onCheckedChange = onToggleAutoRunOnShare,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = NeoPalette.White,
                            checkedTrackColor = NeoPalette.MintAccent
                        )
                    )
                }
            }

            NeoBrutalCard(containerColor = NeoPalette.White, contentPadding = PaddingValues(13.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Phiên bản & Cập nhật",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Phiên bản hiện tại: v$currentVersion",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    NeoBrutalButton(
                        text = if (updateState.checking) "Đang kiểm tra..." else "Kiểm tra bản mới",
                        containerColor = NeoPalette.YellowBg,
                        enabled = !updateState.checking && !updateState.downloading,
                        onClick = { onCheckUpdate(repoInput) }
                    )

                    if (!updateState.statusText.isNullOrBlank()) {
                        Text(
                            text = updateState.statusText,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            val release = updateState.availableRelease
            if (release != null) {
                val sizeMb = String.format(Locale.US, "%.1f MB", release.apkSizeBytes / (1024f * 1024f))
                NeoBrutalCard(containerColor = NeoPalette.PinkBg, contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Phiên bản mới ${release.tagName}",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f)
                            )
                            if (release.apkSizeBytes > 0) {
                                NeoTagChip(text = sizeMb, backgroundColor = NeoPalette.White)
                            }
                        }
                        if (release.releaseNotes.isNotBlank()) {
                            Text(
                                text = release.releaseNotes,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (updateState.downloading) {
                            LinearProgressIndicator(
                                progress = { updateState.downloadProgress.coerceIn(0, 100) / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .border(1.5.dp, NeoPalette.Ink, RoundedCornerShape(6.dp)),
                                color = NeoPalette.MintAccent,
                                trackColor = NeoPalette.White
                            )
                            Text(
                                text = "Đang tải bản cập nhật: ${updateState.downloadProgress}%",
                                style = MaterialTheme.typography.labelSmall
                            )
                        } else {
                            NeoBrutalButton(
                                text = "Tải & Cài đặt ngay",
                                containerColor = NeoPalette.MintBg,
                                onClick = onDownloadAndInstall
                            )
                        }
                    }
                }
            }

            Text(
                text = if (showAdvanced) "Ẩn cấu hình nâng cao ▲" else "Cấu hình nâng cao ▼",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier
                    .clickable { showAdvanced = !showAdvanced }
                    .padding(vertical = 4.dp)
            )

            if (showAdvanced) {
                OutlinedTextField(
                    value = repoInput,
                    onValueChange = { repoInput = it },
                    label = { Text("Nguồn cập nhật (owner/repo)") },
                    placeholder = { Text("vd: thaibinh/auto-upload") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeoPalette.Ink,
                        unfocusedBorderColor = NeoPalette.Ink,
                        focusedContainerColor = NeoPalette.White,
                        unfocusedContainerColor = NeoPalette.White
                    )
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SliderControl(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            NeoTagChip(text = valueText, backgroundColor = NeoPalette.White)
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor
            )
        )
    }
}

@Composable
private fun NeoSelectableChip(
    text: String,
    selected: Boolean,
    selectedColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) selectedColor else NeoPalette.White, shape)
            .border(2.dp, NeoPalette.Ink, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.sp,
                lineHeight = 17.sp,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StylePreviewOptionCard(
    thumbBitmap: Bitmap,
    title: String,
    badgeText: String,
    isSelected: Boolean,
    selectedCardColor: Color,
    onClick: () -> Unit
) {
    NeoBrutalCard(
        containerColor = if (isSelected) selectedCardColor else NeoPalette.White,
        borderColor = NeoPalette.Ink,
        borderWidth = if (isSelected) 3.dp else 2.dp,
        shadowOffset = if (isSelected) 4.dp else 2.dp,
        cornerRadius = 12.dp,
        contentPadding = PaddingValues(8.dp),
        modifier = Modifier.width(142.dp),
        onClick = onClick
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF111827))
                    .padding(4.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = thumbBitmap.asImageBitmap(),
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            NeoTagChip(
                text = badgeText,
                backgroundColor = if (isSelected) NeoPalette.MintBg else NeoPalette.SoftGray
            )
        }
    }
}
