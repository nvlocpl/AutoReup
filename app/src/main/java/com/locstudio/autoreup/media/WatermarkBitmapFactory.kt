package com.locstudio.autoreup.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.locstudio.autoreup.data.model.BrandConfig
import com.locstudio.autoreup.data.model.WatermarkMode
import java.io.File
import kotlin.math.ceil
import kotlin.math.roundToInt

object WatermarkBitmapFactory {

    /**
     * Renders the brand watermark into a crisp ARGB_8888 Bitmap scaled to match the target
     * width percentage of the output video, so Media3 can place it 1:1 without stretching.
     */
    fun createWatermarkBitmap(
        brand: BrandConfig,
        videoWidth: Int
    ): Bitmap? {
        if (brand.mode == WatermarkMode.OFF) return null

        val targetWidthPx = (videoWidth * (brand.scalePercent.coerceIn(10, 60) / 100f))
            .roundToInt()
            .coerceAtLeast(120)

        val logoBitmap = loadScaledLogo(brand.logoPath)
        val cleanText = brand.channelName.trim()

        return when (brand.mode) {
            WatermarkMode.OFF -> null
            WatermarkMode.LOGO -> {
                if (logoBitmap != null) {
                    scaleBitmapToWidth(logoBitmap, targetWidthPx)
                } else if (cleanText.isNotEmpty()) {
                    renderTextBadgeBitmap(cleanText, targetWidthPx)
                } else {
                    null
                }
            }
            WatermarkMode.TEXT -> {
                if (cleanText.isNotEmpty()) {
                    renderTextBadgeBitmap(cleanText, targetWidthPx)
                } else {
                    null
                }
            }
            WatermarkMode.BOTH -> {
                when {
                    logoBitmap != null && cleanText.isNotEmpty() -> {
                        renderLogoWithTextBitmap(logoBitmap, cleanText, targetWidthPx)
                    }
                    logoBitmap != null -> scaleBitmapToWidth(logoBitmap, targetWidthPx)
                    cleanText.isNotEmpty() -> renderTextBadgeBitmap(cleanText, targetWidthPx)
                    else -> null
                }
            }
        }
    }

    fun decodeSampledBitmap(logoPath: String?, maxEdgePx: Int = 768): Bitmap? {
        if (logoPath.isNullOrBlank()) return null
        val file = File(logoPath)
        if (!file.exists()) return null

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val rawMax = maxOf(bounds.outWidth, bounds.outHeight)
        if (rawMax <= 0) return null

        var sampleSize = 1
        while (rawMax / sampleSize > maxEdgePx) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
    }

    private fun loadScaledLogo(logoPath: String?): Bitmap? {
        return decodeSampledBitmap(logoPath, maxEdgePx = 768)
    }

    private fun scaleBitmapToWidth(source: Bitmap, targetWidth: Int): Bitmap {
        val ratio = targetWidth.toFloat() / source.width.coerceAtLeast(1).toFloat()
        val targetHeight = (source.height * ratio).roundToInt().coerceAtLeast(16)
        if (source.width == targetWidth && source.height == targetHeight) {
            return source
        }
        return Bitmap.createScaledBitmap(source, targetWidth, targetHeight, true)
    }

    private fun renderTextBadgeBitmap(text: String, targetWidth: Int): Bitmap {
        val textSizePx = (targetWidth * 0.20f).coerceIn(22f, 72f)
        val textPaint = createTextPaint(textSizePx)
        val strokePaint = createStrokePaint(textSizePx)

        val textWidth = textPaint.measureText(text)
        val fontMetrics = textPaint.fontMetrics
        val textHeight = fontMetrics.descent - fontMetrics.ascent

        val padH = textSizePx * 0.55f
        val padV = textSizePx * 0.30f

        val bitmapWidth = ceil(textWidth + padH * 2f).toInt().coerceAtLeast(64)
        val bitmapHeight = ceil(textHeight + padV * 2f).toInt().coerceAtLeast(36)

        val output = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, 17, 24, 39)
            style = Paint.Style.FILL
        }
        val pillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = (textSizePx * 0.08f).coerceAtLeast(2f)
        }
        val rect = RectF(2f, 2f, bitmapWidth - 2f, bitmapHeight - 2f)
        val radius = bitmapHeight * 0.35f
        canvas.drawRoundRect(rect, radius, radius, pillPaint)
        canvas.drawRoundRect(rect, radius, radius, pillBorderPaint)

        val baselineY = padV - fontMetrics.ascent
        canvas.drawText(text, padH, baselineY, strokePaint)
        canvas.drawText(text, padH, baselineY, textPaint)
        return output
    }

    private fun renderLogoWithTextBitmap(
        logo: Bitmap,
        text: String,
        targetWidth: Int
    ): Bitmap {
        val logoHeightPx = (targetWidth * 0.24f).roundToInt().coerceIn(36, 120)
        val logoRatio = logoHeightPx.toFloat() / logo.height.coerceAtLeast(1).toFloat()
        val logoWidthPx = (logo.width * logoRatio).roundToInt().coerceAtLeast(24)
        val scaledLogo = Bitmap.createScaledBitmap(logo, logoWidthPx, logoHeightPx, true)

        val textSizePx = logoHeightPx * 0.52f
        val textPaint = createTextPaint(textSizePx)
        val strokePaint = createStrokePaint(textSizePx)
        val textWidth = textPaint.measureText(text)
        val fontMetrics = textPaint.fontMetrics

        val spacing = textSizePx * 0.35f
        val padH = textSizePx * 0.45f
        val padV = textSizePx * 0.25f

        val bitmapWidth = ceil(padH * 2f + logoWidthPx + spacing + textWidth).toInt().coerceAtLeast(80)
        val contentHeight = maxOf(logoHeightPx.toFloat(), fontMetrics.descent - fontMetrics.ascent)
        val bitmapHeight = ceil(contentHeight + padV * 2f).toInt().coerceAtLeast(40)

        val output = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(115, 17, 24, 39)
            style = Paint.Style.FILL
        }
        val rect = RectF(0f, 0f, bitmapWidth.toFloat(), bitmapHeight.toFloat())
        canvas.drawRoundRect(rect, bitmapHeight * 0.35f, bitmapHeight * 0.35f, pillPaint)

        val logoTop = (bitmapHeight - logoHeightPx) / 2f
        canvas.drawBitmap(scaledLogo, padH, logoTop, null)

        val textX = padH + logoWidthPx + spacing
        val baselineY = (bitmapHeight - (fontMetrics.ascent + fontMetrics.descent)) / 2f
        canvas.drawText(text, textX, baselineY, strokePaint)
        canvas.drawText(text, textX, baselineY, textPaint)
        return output
    }

    private fun createTextPaint(textSizePx: Float): Paint {
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = textSizePx
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(4f, 1.5f, 2f, Color.argb(170, 0, 0, 0))
        }
    }

    private fun createStrokePaint(textSizePx: Float): Paint {
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 17, 24, 39)
            textSize = textSizePx
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            style = Paint.Style.STROKE
            strokeWidth = (textSizePx * 0.14f).coerceAtLeast(2.5f)
            strokeJoin = Paint.Join.ROUND
        }
    }
}
