package com.locstudio.autoreup.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.locstudio.autoreup.data.model.BrandConfig
import com.locstudio.autoreup.data.model.WatermarkMode
import com.locstudio.autoreup.data.model.WatermarkPosition
import com.locstudio.autoreup.media.MediaStorageHelper
import com.locstudio.autoreup.media.VideoMath
import com.locstudio.autoreup.media.WatermarkBitmapFactory
import com.locstudio.autoreup.ui.components.TextureVideoStage
import com.locstudio.autoreup.ui.theme.NeoBrutalButton
import com.locstudio.autoreup.ui.theme.NeoBrutalCard
import com.locstudio.autoreup.ui.theme.NeoPalette
import com.locstudio.autoreup.ui.theme.NeoTagChip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun WatermarkPositionEditorDialog(
    brand: BrandConfig,
    sourceVideoPath: String?,
    hasLoadedVideo: Boolean,
    onConfirm: (BrandConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val safeVideoW = VideoMath.SHORTS_OUTPUT_WIDTH
    val safeVideoH = VideoMath.SHORTS_OUTPUT_HEIGHT

    val validSourceFile = remember(sourceVideoPath) {
        sourceVideoPath?.takeIf { it.isNotBlank() && File(it).exists() }
    }

    val sourceDimensions by produceState(
        initialValue = 900 to 1600,
        key1 = validSourceFile
    ) {
        val path = validSourceFile
        if (path != null) {
            value = withContext(Dispatchers.IO) {
                MediaStorageHelper.readEffectiveDimensions(File(path))
            }
        }
    }

    val safeLayout = remember(sourceDimensions) {
        VideoMath.computeShortsSafeZoneLayout(
            sourceWidth = sourceDimensions.first,
            sourceHeight = sourceDimensions.second
        )
    }

    val effectiveMode = if (brand.mode == WatermarkMode.OFF) {
        if (!brand.logoPath.isNullOrBlank()) WatermarkMode.LOGO else WatermarkMode.TEXT
    } else {
        brand.mode
    }

    var selectedPosition by remember { mutableStateOf(brand.position) }
    var scalePercent by remember { mutableStateOf(brand.scalePercent) }
    var opacityPercent by remember { mutableStateOf(brand.opacityPercent) }
    var showSafeZoneGuides by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(true) }
    var isDragging by remember { mutableStateOf(false) }

    val previewBrand = remember(brand, effectiveMode, scalePercent, opacityPercent) {
        brand.copy(
            mode = effectiveMode,
            scalePercent = scalePercent,
            opacityPercent = opacityPercent
        )
    }

    val watermarkBitmap: Bitmap? = remember(previewBrand, safeVideoW) {
        WatermarkBitmapFactory.createWatermarkBitmap(previewBrand, safeVideoW, context)
    }

    val watermarkFracW = remember(watermarkBitmap, safeVideoW) {
        ((watermarkBitmap?.width?.toFloat() ?: (safeVideoW * 0.30f)) / safeVideoW.toFloat())
            .coerceIn(0.06f, 0.90f)
    }
    val watermarkFracH = remember(watermarkBitmap, safeVideoH) {
        ((watermarkBitmap?.height?.toFloat() ?: (safeVideoH * 0.07f)) / safeVideoH.toFloat())
            .coerceIn(0.03f, 0.50f)
    }

    val initialCenter = remember {
        VideoMath.resolveWatermarkCenterFraction(
            brand = brand,
            overlayWidthFraction = watermarkFracW,
            overlayHeightFraction = watermarkFracH
        )
    }

    var normCenterX by remember { mutableFloatStateOf(initialCenter.first) }
    var normCenterY by remember { mutableFloatStateOf(initialCenter.second) }

    // Keep watermark strictly inside video bounds if the user increases size near an edge.
    LaunchedEffect(watermarkFracW, watermarkFracH) {
        val (clampedX, clampedY) = VideoMath.clampWatermarkCenter(
            rawX = normCenterX,
            rawY = normCenterY,
            overlayWidthFraction = watermarkFracW,
            overlayHeightFraction = watermarkFracH
        )
        normCenterX = clampedX
        normCenterY = clampedY
    }

    val latestFracW by rememberUpdatedState(watermarkFracW)
    val latestFracH by rememberUpdatedState(watermarkFracH)

    val presetPositions = remember {
        listOf(
            WatermarkPosition.TOP_LEFT,
            WatermarkPosition.TOP_RIGHT,
            WatermarkPosition.TOP_CENTER,
            WatermarkPosition.BOTTOM_LEFT_SAFE,
            WatermarkPosition.CENTER_SUBTLE
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        NeoBrutalCard(
            containerColor = NeoPalette.CreamBg,
            cornerRadius = 18.dp,
            contentPadding = PaddingValues(12.dp),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.93f)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Kéo chỉnh vị trí nhãn",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = if (validSourceFile != null) {
                                "Shorts 1080x1920 • Vùng video ${safeLayout.innerWidthPx}x${safeLayout.innerHeightPx} (nền #000000)"
                            } else {
                                "Khung chuẩn Shorts 1080x1920 • Đệm #000000 hai bên 90px"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { showSafeZoneGuides = !showSafeZoneGuides },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GridOn,
                                contentDescription = "Khung an toàn",
                                tint = if (showSafeZoneGuides) NeoPalette.SkyAccent else NeoPalette.MutedInk
                            )
                        }
                        if (validSourceFile != null) {
                            IconButton(
                                onClick = { isMuted = !isMuted },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                    contentDescription = "Âm thanh",
                                    tint = NeoPalette.Ink
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Đóng",
                                tint = NeoPalette.Ink
                            )
                        }
                    }
                }

                // Interactive Video / Stage Frame sized strictly to video aspect ratio
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    val maxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                    val maxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                    val videoAspect = safeVideoW.toFloat() / safeVideoH.toFloat()

                    val (boxWPx, boxHPx) = if (maxW / maxH > videoAspect) {
                        (maxH * videoAspect) to maxH
                    } else {
                        maxW to (maxW / videoAspect)
                    }
                    val boxWidthDp = with(density) { boxWPx.toDp() }
                    val boxHeightDp = with(density) { boxHPx.toDp() }

                    val shape = RoundedCornerShape(14.dp)
                    Box(
                        modifier = Modifier
                            .size(width = boxWidthDp, height = boxHeightDp)
                            .clip(shape)
                            .background(Color.Black)
                            .border(2.5.dp, NeoPalette.Ink, shape)
                            .pointerInput(boxWPx, boxHPx) {
                                detectTapGestures { tapOffset ->
                                    val (clampedX, clampedY) = VideoMath.clampWatermarkCenter(
                                        rawX = tapOffset.x / boxWPx,
                                        rawY = tapOffset.y / boxHPx,
                                        overlayWidthFraction = latestFracW,
                                        overlayHeightFraction = latestFracH
                                    )
                                    normCenterX = clampedX
                                    normCenterY = clampedY
                                    selectedPosition = WatermarkPosition.CUSTOM
                                }
                            }
                            .pointerInput(boxWPx, boxHPx) {
                                detectDragGestures(
                                    onDragStart = { isDragging = true },
                                    onDragEnd = { isDragging = false },
                                    onDragCancel = { isDragging = false }
                                ) { change, dragAmount ->
                                    change.consume()
                                    val (clampedX, clampedY) = VideoMath.clampWatermarkCenter(
                                        rawX = normCenterX + (dragAmount.x / boxWPx),
                                        rawY = normCenterY + (dragAmount.y / boxHPx),
                                        overlayWidthFraction = latestFracW,
                                        overlayHeightFraction = latestFracH
                                    )
                                    normCenterX = clampedX
                                    normCenterY = clampedY
                                    selectedPosition = WatermarkPosition.CUSTOM
                                }
                            }
                    ) {
                        // Centered inner source video scaled cleanly inside <= 900x1920 over pure #000000 background
                        val innerVideoW = boxWidthDp * safeLayout.innerWidthFraction
                        val innerVideoH = boxHeightDp * safeLayout.innerHeightFraction
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(width = innerVideoW, height = innerVideoH)
                                .background(if (validSourceFile != null) Color.Black else Color(0xFF111827)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (validSourceFile != null) {
                                TextureVideoStage(
                                    filePath = validSourceFile,
                                    isMuted = isMuted,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = "Khung nội dung ≤ 900px\n(Đệm đen #000000 90px/bên)",
                                    color = Color.White.copy(alpha = 0.6f),
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.Center
                                )
                            }
                            if (showSafeZoneGuides) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.45f))
                                )
                            }
                        }

                        if (showSafeZoneGuides) {
                            // Subtle TikTok/Shorts safe-zone guides (bottom caption & right icon bar)
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(top = 48.dp, end = 6.dp)
                                    .width((boxWidthDp * 0.13f).coerceAtLeast(18.dp))
                                    .height((boxHeightDp * 0.34f).coerceAtLeast(60.dp))
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(start = 6.dp, bottom = 6.dp)
                                    .width(boxWidthDp * 0.76f)
                                    .height((boxHeightDp * 0.17f).coerceAtLeast(36.dp))
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                            )
                        }

                        if (isDragging) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                                if (abs(normCenterX - 0.5f) < 0.025f) {
                                    drawLine(
                                        color = Color(0xFF38BDF8),
                                        start = Offset(size.width / 2f, 0f),
                                        end = Offset(size.width / 2f, size.height),
                                        strokeWidth = 3f,
                                        pathEffect = dash
                                    )
                                }
                                if (abs(normCenterY - 0.5f) < 0.025f) {
                                    drawLine(
                                        color = Color(0xFF38BDF8),
                                        start = Offset(0f, size.height / 2f),
                                        end = Offset(size.width, size.height / 2f),
                                        strokeWidth = 3f,
                                        pathEffect = dash
                                    )
                                }
                            }
                        }

                        // Draggable Watermark Sticker (sized proportionally 1:1 with video resolution)
                        val stickerWidthDp = boxWidthDp * watermarkFracW
                        val stickerHeightDp = boxHeightDp * watermarkFracH
                        val leftPx = ((normCenterX - watermarkFracW / 2f) * boxWPx).roundToInt()
                        val topPx = ((normCenterY - watermarkFracH / 2f) * boxHPx).roundToInt()

                        Box(
                            modifier = Modifier
                                .offset { IntOffset(leftPx, topPx) }
                                .size(width = stickerWidthDp, height = stickerHeightDp)
                                .border(
                                    width = if (isDragging) 2.dp else 1.dp,
                                    color = if (isDragging) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(6.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (watermarkBitmap != null) {
                                Image(
                                    bitmap = watermarkBitmap.asImageBitmap(),
                                    contentDescription = "Nhãn thương hiệu",
                                    contentScale = ContentScale.FillBounds,
                                    alpha = opacityPercent.coerceIn(10, 100) / 100f,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = brand.channelName.ifBlank { "@TenKenh" },
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(2.dp)
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(NeoPalette.YellowBg)
                                    .border(1.dp, NeoPalette.Ink, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OpenWith,
                                    contentDescription = null,
                                    tint = NeoPalette.Ink,
                                    modifier = Modifier.size(10.dp)
                                )
                            }
                        }
                    }
                }

                // Quick Position Presets + Custom Tag
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NeoTagChip(
                        text = if (selectedPosition == WatermarkPosition.CUSTOM) {
                            "✓ Tự kéo (${(normCenterX * 100).roundToInt()}%, ${(normCenterY * 100).roundToInt()}%)"
                        } else {
                            "Đặt nhanh:"
                        },
                        backgroundColor = if (selectedPosition == WatermarkPosition.CUSTOM) NeoPalette.PeachBg else NeoPalette.SoftGray
                    )
                    presetPositions.forEach { preset ->
                        val isPresetSelected = selectedPosition == preset
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isPresetSelected) NeoPalette.MintBg else NeoPalette.White)
                                .border(1.5.dp, NeoPalette.Ink, RoundedCornerShape(8.dp))
                                .clickable {
                                    selectedPosition = preset
                                    val (nx, ny) = VideoMath.resolveWatermarkCenterFraction(
                                        brand = brand.copy(position = preset),
                                        overlayWidthFraction = watermarkFracW,
                                        overlayHeightFraction = watermarkFracH
                                    )
                                    normCenterX = nx
                                    normCenterY = ny
                                }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = preset.shortLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isPresetSelected) FontWeight.ExtraBold else FontWeight.SemiBold
                                )
                            )
                        }
                    }
                }

                // Compact live size & opacity controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Cỡ nhãn: $scalePercent%",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Slider(
                            value = scalePercent.toFloat(),
                            onValueChange = { scalePercent = it.roundToInt() },
                            valueRange = 12f..50f,
                            modifier = Modifier.height(36.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = NeoPalette.PeachAccent,
                                activeTrackColor = NeoPalette.PeachAccent
                            )
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Độ mờ: $opacityPercent%",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Slider(
                            value = opacityPercent.toFloat(),
                            onValueChange = { opacityPercent = it.roundToInt() },
                            valueRange = 15f..100f,
                            modifier = Modifier.height(36.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = NeoPalette.SkyAccent,
                                activeTrackColor = NeoPalette.SkyAccent
                            )
                        )
                    }
                }

                // Bottom Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NeoBrutalButton(
                        text = "Hủy",
                        containerColor = NeoPalette.White,
                        modifier = Modifier.weight(0.75f),
                        onClick = onDismiss
                    )
                    NeoBrutalButton(
                        text = if (hasLoadedVideo) "Áp dụng & Xuất lại" else "Lưu vị trí",
                        icon = Icons.Rounded.Check,
                        containerColor = NeoPalette.MintBg,
                        modifier = Modifier.weight(1.25f),
                        onClick = {
                            val finalBrand = brand.copy(
                                mode = effectiveMode,
                                position = selectedPosition,
                                customCenterX = normCenterX,
                                customCenterY = normCenterY,
                                scalePercent = scalePercent,
                                opacityPercent = opacityPercent
                            )
                            onConfirm(finalBrand)
                        }
                    )
                }
            }
        }
    }
}
