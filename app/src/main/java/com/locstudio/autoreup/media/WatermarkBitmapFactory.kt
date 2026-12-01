package com.locstudio.autoreup.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.locstudio.autoreup.data.model.BrandConfig
import com.locstudio.autoreup.data.model.WatermarkMode
import com.locstudio.autoreup.data.model.WatermarkStyle
import java.io.File
import kotlin.math.ceil
import kotlin.math.roundToInt

object WatermarkBitmapFactory {

    private data class BundledFonts(
        val displayHeavy: Typeface,
        val scriptBrush: Typeface,
        val modernBold: Typeface
    )

    @Volatile
    private var cachedFonts: BundledFonts? = null

    /**
     * Normalizes optional two-line watermark input entered by the user.
     * Supports explicit subText or accidental newline inside mainText without changing casing.
     */
    internal fun normalizeWatermarkLines(mainText: String, subText: String): Pair<String, String> {
        val rawMain = mainText.trim()
        val rawSub = subText.trim()
        if (rawSub.isNotEmpty()) {
            return rawMain.lineSequence().firstOrNull().orEmpty().trim() to rawSub
        }
        val lines = rawMain.lines().map { it.trim() }.filter { it.isNotEmpty() }
        return when {
            lines.isEmpty() -> "" to ""
            lines.size == 1 -> lines[0] to ""
            else -> lines[0] to lines[1]
        }
    }

    private fun resolveFonts(context: Context?): BundledFonts {
        cachedFonts?.let { return it }
        synchronized(this) {
            cachedFonts?.let { return it }
            val fallbackBold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            val fallbackScript = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
            val loaded = BundledFonts(
                displayHeavy = loadAssetFont(context, "fonts/display_heavy.ttf", fallbackBold),
                scriptBrush = loadAssetFont(context, "fonts/script_brush.ttf", fallbackScript),
                modernBold = loadAssetFont(context, "fonts/modern_bold.ttf", fallbackBold)
            )
            if (context != null) {
                cachedFonts = loaded
            }
            return loaded
        }
    }

    private fun loadAssetFont(context: Context?, assetPath: String, fallback: Typeface): Typeface {
        if (context == null) return fallback
        return runCatching {
            Typeface.createFromAsset(context.assets, assetPath)
        }.getOrDefault(fallback)
    }

    /**
     * Renders the brand watermark into a crisp ARGB_8888 Bitmap scaled to match the target
     * width percentage of the output video, so Media3 can place it 1:1 without stretching.
     */
    fun createWatermarkBitmap(
        brand: BrandConfig,
        videoWidth: Int,
        context: Context? = null
    ): Bitmap? {
        if (brand.mode == WatermarkMode.OFF) return null

        val targetWidthPx = (videoWidth * (brand.scalePercent.coerceIn(10, 60) / 100f))
            .roundToInt()
            .coerceAtLeast(140)
        val maxAllowedWidth = (videoWidth * 0.88f).roundToInt().coerceAtLeast(targetWidthPx)

        val logoBitmap = loadScaledLogo(brand.logoPath)
        val (mainText, subText) = normalizeWatermarkLines(brand.channelName, brand.subText)

        return when (brand.mode) {
            WatermarkMode.OFF -> null
            WatermarkMode.LOGO -> {
                when {
                    logoBitmap != null -> scaleBitmapToWidth(logoBitmap, targetWidthPx)
                    mainText.isNotEmpty() -> renderStyledTextBitmap(
                        mainText = mainText,
                        subText = subText,
                        style = brand.style,
                        targetWidth = targetWidthPx,
                        maxAllowedWidth = maxAllowedWidth,
                        context = context
                    )
                    else -> null
                }
            }
            WatermarkMode.TEXT -> {
                if (mainText.isNotEmpty()) {
                    renderStyledTextBitmap(
                        mainText = mainText,
                        subText = subText,
                        style = brand.style,
                        targetWidth = targetWidthPx,
                        maxAllowedWidth = maxAllowedWidth,
                        context = context
                    )
                } else {
                    null
                }
            }
            WatermarkMode.BOTH -> {
                when {
                    logoBitmap != null && mainText.isNotEmpty() -> renderLogoWithTextBitmap(
                        logo = logoBitmap,
                        mainText = mainText,
                        subText = subText,
                        style = brand.style,
                        targetWidth = targetWidthPx,
                        maxAllowedWidth = maxAllowedWidth,
                        context = context
                    )
                    logoBitmap != null -> scaleBitmapToWidth(logoBitmap, targetWidthPx)
                    mainText.isNotEmpty() -> renderStyledTextBitmap(
                        mainText = mainText,
                        subText = subText,
                        style = brand.style,
                        targetWidth = targetWidthPx,
                        maxAllowedWidth = maxAllowedWidth,
                        context = context
                    )
                    else -> null
                }
            }
        }
    }

    /**
     * Renders a crisp style preview bitmap using the user's live entered text for the Style Picker UI.
     */
    fun createStylePreviewBitmap(
        mainText: String,
        subText: String,
        style: WatermarkStyle,
        targetWidth: Int = 300,
        context: Context? = null
    ): Bitmap {
        val (normalizedMain, normalizedSub) = normalizeWatermarkLines(mainText, subText)
        val effectiveMain = normalizedMain.ifBlank { "Tên Kênh" }
        return renderStyledTextBitmap(
            mainText = effectiveMain,
            subText = normalizedSub,
            style = style,
            targetWidth = targetWidth,
            maxAllowedWidth = (targetWidth * 1.45f).roundToInt(),
            context = context
        )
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

    private fun renderStyledTextBitmap(
        mainText: String,
        subText: String,
        style: WatermarkStyle,
        targetWidth: Int,
        maxAllowedWidth: Int,
        context: Context?
    ): Bitmap {
        val fonts = resolveFonts(context)
        val mainTypeface = when (style) {
            WatermarkStyle.NEON_3D_PURPLE, WatermarkStyle.GOLD_METALLIC_3D -> fonts.displayHeavy
            WatermarkStyle.NEON_CYAN_PINK, WatermarkStyle.CLEAN_MINIMAL, WatermarkStyle.NEO_PILL -> fonts.modernBold
        }
        val subTypeface = fonts.scriptBrush

        var mainSizePx = (targetWidth * 0.25f).coerceIn(26f, 92f)
        var subSizePx = (mainSizePx * 0.56f).coerceIn(18f, 52f)

        val measureMain = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = mainTypeface
            textSize = mainSizePx
            letterSpacing = if (mainTypeface == fonts.displayHeavy) 0.03f else 0.01f
        }
        val measureSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = subTypeface
            textSize = subSizePx
        }

        val rawMainWidth = measureMain.measureText(mainText)
        val rawSubWidth = if (subText.isNotEmpty()) measureSub.measureText(subText) else 0f
        val widestRaw = maxOf(rawMainWidth, rawSubWidth)
        val usableLimit = maxAllowedWidth * 0.86f
        if (widestRaw > usableLimit && widestRaw > 1f) {
            val scaleDown = (usableLimit / widestRaw).coerceIn(0.45f, 1f)
            mainSizePx = (mainSizePx * scaleDown).coerceAtLeast(20f)
            subSizePx = (subSizePx * scaleDown).coerceAtLeast(15f)
            measureMain.textSize = mainSizePx
            measureSub.textSize = subSizePx
        }

        val mainWidth = measureMain.measureText(mainText)
        val subWidth = if (subText.isNotEmpty()) measureSub.measureText(subText) else 0f
        val mainFm = measureMain.fontMetrics
        val subFm = measureSub.fontMetrics

        val mainTextHeight = mainFm.descent - mainFm.ascent
        val subTextHeight = if (subText.isNotEmpty()) subFm.descent - subFm.ascent else 0f
        val lineGap = if (subText.isNotEmpty()) mainSizePx * 0.06f else 0f

        val padH = if (style == WatermarkStyle.NEO_PILL) mainSizePx * 0.52f else mainSizePx * 0.34f
        val padTop = if (style == WatermarkStyle.NEO_PILL) mainSizePx * 0.28f else mainSizePx * 0.24f
        val padBottom = if (style == WatermarkStyle.NEO_PILL) mainSizePx * 0.30f else mainSizePx * 0.32f

        val contentWidth = maxOf(mainWidth, subWidth)
        val rawBitmapW = ceil(contentWidth + padH * 2f).toInt().coerceAtLeast(72)
        val rawBitmapH = ceil(padTop + mainTextHeight + lineGap + subTextHeight + padBottom)
            .toInt()
            .coerceAtLeast(44)
        val bitmapWidth = if (rawBitmapW % 2 == 0) rawBitmapW else rawBitmapW + 1
        val bitmapHeight = if (rawBitmapH % 2 == 0) rawBitmapH else rawBitmapH + 1

        val output = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        if (style == WatermarkStyle.NEO_PILL) {
            val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(135, 17, 24, 39)
                this.style = Paint.Style.FILL
            }
            val pillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(205, 255, 255, 255)
                this.style = Paint.Style.STROKE
                strokeWidth = (mainSizePx * 0.075f).coerceAtLeast(2f)
            }
            val rect = RectF(2f, 2f, bitmapWidth - 2f, bitmapHeight - 2f)
            val radius = (bitmapHeight * 0.32f).coerceAtMost(36f)
            canvas.drawRoundRect(rect, radius, radius, pillPaint)
            canvas.drawRoundRect(rect, radius, radius, pillBorderPaint)
        }

        val centerX = bitmapWidth / 2f
        val mainBaselineY = padTop - mainFm.ascent
        val mainTopY = padTop
        val subBaselineY = padTop + mainTextHeight + lineGap - subFm.ascent

        drawMainTextWithStyle(
            canvas = canvas,
            text = mainText,
            centerX = centerX,
            baselineY = mainBaselineY,
            topY = mainTopY,
            textSizePx = mainSizePx,
            typeface = mainTypeface,
            style = style
        )

        if (subText.isNotEmpty()) {
            drawSubTextWithStyle(
                canvas = canvas,
                text = subText,
                centerX = centerX,
                baselineY = subBaselineY,
                textSizePx = subSizePx,
                typeface = subTypeface,
                style = style
            )
        }

        return output
    }

    private fun drawMainTextWithStyle(
        canvas: Canvas,
        text: String,
        centerX: Float,
        baselineY: Float,
        topY: Float,
        textSizePx: Float,
        typeface: Typeface,
        style: WatermarkStyle
    ) {
        val letterSpace = if (style == WatermarkStyle.NEON_3D_PURPLE || style == WatermarkStyle.GOLD_METALLIC_3D) 0.03f else 0.01f
        val strokeW = (textSizePx * 0.085f).coerceAtLeast(2f)

        when (style) {
            WatermarkStyle.NEON_3D_PURPLE -> {
                // Multi-layer 3D extrusion mimicking metallic purple + emerald depth block lettering
                val steps = 6
                val stepShiftX = -(textSizePx * 0.012f)
                val stepShiftY = textSizePx * 0.016f
                val depthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = textSizePx
                    textAlign = Paint.Align.CENTER
                    letterSpacing = letterSpace
                    this.style = Paint.Style.FILL_AND_STROKE
                    strokeWidth = strokeW * 0.9f
                    strokeJoin = Paint.Join.ROUND
                }
                for (i in steps downTo 1) {
                    depthPaint.color = when {
                        i >= 5 -> Color.rgb(6, 78, 59)       // deep forest teal base
                        i >= 3 -> Color.rgb(16, 185, 129)    // emerald bevel
                        else -> Color.rgb(76, 29, 149)       // deep royal purple
                    }
                    canvas.drawText(
                        text,
                        centerX + stepShiftX * i,
                        baselineY + stepShiftY * i,
                        depthPaint
                    )
                }

                val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = textSizePx
                    textAlign = Paint.Align.CENTER
                    letterSpacing = letterSpace
                    color = Color.rgb(15, 23, 42)
                    this.style = Paint.Style.STROKE
                    strokeWidth = strokeW
                    strokeJoin = Paint.Join.ROUND
                }
                canvas.drawText(text, centerX, baselineY, outlinePaint)

                val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = textSizePx
                    textAlign = Paint.Align.CENTER
                    letterSpacing = letterSpace
                    shader = LinearGradient(
                        0f,
                        topY,
                        0f,
                        baselineY,
                        intArrayOf(
                            Color.rgb(91, 33, 182),
                            Color.rgb(168, 85, 247),
                            Color.rgb(52, 211, 153)
                        ),
                        floatArrayOf(0f, 0.72f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawText(text, centerX, baselineY, fillPaint)
            }

            WatermarkStyle.NEON_CYAN_PINK -> {
                val glowRadius = (textSizePx * 0.16f).coerceIn(4f, 16f)
                val pinkGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = textSizePx
                    textAlign = Paint.Align.CENTER
                    letterSpacing = letterSpace
                    color = Color.rgb(236, 72, 153)
                    this.style = Paint.Style.STROKE
                    strokeWidth = strokeW * 1.4f
                    strokeJoin = Paint.Join.ROUND
                    maskFilter = BlurMaskFilter(glowRadius, BlurMaskFilter.Blur.NORMAL)
                }
                canvas.drawText(text, centerX - 1.5f, baselineY - 1f, pinkGlow)

                val cyanOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = textSizePx
                    textAlign = Paint.Align.CENTER
                    letterSpacing = letterSpace
                    color = Color.rgb(34, 211, 238)
                    this.style = Paint.Style.STROKE
                    strokeWidth = strokeW * 1.05f
                    strokeJoin = Paint.Join.ROUND
                }
                canvas.drawText(text, centerX + 1.5f, baselineY + 1.5f, cyanOutline)

                val coreFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = textSizePx
                    textAlign = Paint.Align.CENTER
                    letterSpacing = letterSpace
                    color = Color.WHITE
                }
                canvas.drawText(text, centerX, baselineY, coreFill)
            }

            WatermarkStyle.GOLD_METALLIC_3D -> {
                val steps = 5
                val depthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = textSizePx
                    textAlign = Paint.Align.CENTER
                    letterSpacing = letterSpace
                    this.style = Paint.Style.FILL_AND_STROKE
                    strokeWidth = strokeW * 0.85f
                    strokeJoin = Paint.Join.ROUND
                }
                for (i in steps downTo 1) {
                    depthPaint.color = if (i >= 4) Color.rgb(69, 26, 3) else Color.rgb(146, 64, 14)
                    canvas.drawText(
                        text,
                        centerX + (textSizePx * 0.01f) * i,
                        baselineY + (textSizePx * 0.016f) * i,
                        depthPaint
                    )
                }

                val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = textSizePx
                    textAlign = Paint.Align.CENTER
                    letterSpacing = letterSpace
                    color = Color.rgb(17, 24, 39)
                    this.style = Paint.Style.STROKE
                    strokeWidth = strokeW
                    strokeJoin = Paint.Join.ROUND
                }
                canvas.drawText(text, centerX, baselineY, outline)

                val goldFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = textSizePx
                    textAlign = Paint.Align.CENTER
                    letterSpacing = letterSpace
                    shader = LinearGradient(
                        0f,
                        topY,
                        0f,
                        baselineY,
                        intArrayOf(
                            Color.rgb(254, 240, 138),
                            Color.rgb(245, 158, 11),
                            Color.rgb(255, 251, 235),
                            Color.rgb(180, 83, 9)
                        ),
                        floatArrayOf(0f, 0.42f, 0.58f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawText(text, centerX, baselineY, goldFill)
            }

            WatermarkStyle.CLEAN_MINIMAL, WatermarkStyle.NEO_PILL -> {
                val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = textSizePx
                    textAlign = Paint.Align.CENTER
                    letterSpacing = letterSpace
                    color = Color.argb(200, 15, 23, 42)
                    this.style = Paint.Style.STROKE
                    strokeWidth = strokeW * 0.9f
                    strokeJoin = Paint.Join.ROUND
                }
                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = textSizePx
                    textAlign = Paint.Align.CENTER
                    letterSpacing = letterSpace
                    color = Color.WHITE
                    if (style == WatermarkStyle.CLEAN_MINIMAL) {
                        setShadowLayer(6f, 1.5f, 2.5f, Color.argb(180, 0, 0, 0))
                    }
                }
                canvas.drawText(text, centerX, baselineY, stroke)
                canvas.drawText(text, centerX, baselineY, fill)
            }
        }
    }

    private fun drawSubTextWithStyle(
        canvas: Canvas,
        text: String,
        centerX: Float,
        baselineY: Float,
        textSizePx: Float,
        typeface: Typeface,
        style: WatermarkStyle
    ) {
        val strokeW = (textSizePx * 0.11f).coerceAtLeast(1.8f)
        val glowRadius = (textSizePx * 0.22f).coerceIn(3f, 12f)

        when (style) {
            WatermarkStyle.NEON_3D_PURPLE -> {
                val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = textSizePx
                    textAlign = Paint.Align.CENTER
                    color = Color.rgb(52, 211, 153)
                    this.style = Paint.Style.STROKE
                    strokeWidth = strokeW * 1.4f
                    strokeJoin = Paint.Join.ROUND
                    maskFilter = BlurMaskFilter(glowRadius, BlurMaskFilter.Blur.NORMAL)
                }
                val darkBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = textSizePx
                    textAlign = Paint.Align.CENTER
                    color = Color.rgb(6, 78, 59)
                    this.style = Paint.Style.STROKE
                    strokeWidth = strokeW * 1.35f
                    strokeJoin = Paint.Join.ROUND
                }
                val neonStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = textSizePx
                    textAlign = Paint.Align.CENTER
                    color = Color.rgb(110, 231, 183)
                    this.style = Paint.Style.STROKE
                    strokeWidth = strokeW * 0.8f
                    strokeJoin = Paint.Join.ROUND
                }
                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = textSizePx
                    textAlign = Paint.Align.CENTER
                    color = Color.rgb(236, 253, 245)
                }
                canvas.drawText(text, centerX, baselineY, glow)
                canvas.drawText(text, centerX, baselineY, darkBorder)
                canvas.drawText(text, centerX, baselineY, neonStroke)
                canvas.drawText(text, centerX, baselineY, fill)
            }

            WatermarkStyle.NEON_CYAN_PINK -> {
                val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = textSizePx
                    textAlign = Paint.Align.CENTER
                    color = Color.rgb(34, 211, 238)
                    this.style = Paint.Style.STROKE
                    strokeWidth = strokeW * 1.35f
                    strokeJoin = Paint.Join.ROUND
                    maskFilter = BlurMaskFilter(glowRadius, BlurMaskFilter.Blur.NORMAL)
                }
                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = textSizePx
                    textAlign = Paint.Align.CENTER
                    color = Color.WHITE
                }
                canvas.drawText(text, centerX, baselineY, glow)
                canvas.drawText(text, centerX, baselineY, fill)
            }

            WatermarkStyle.GOLD_METALLIC_3D -> {
                val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = textSizePx
                    textAlign = Paint.Align.CENTER
                    color = Color.rgb(15, 23, 42)
                    this.style = Paint.Style.STROKE
                    strokeWidth = strokeW
                    strokeJoin = Paint.Join.ROUND
                }
                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = textSizePx
                    textAlign = Paint.Align.CENTER
                    color = Color.rgb(254, 243, 199)
                }
                canvas.drawText(text, centerX, baselineY, stroke)
                canvas.drawText(text, centerX, baselineY, fill)
            }

            WatermarkStyle.CLEAN_MINIMAL, WatermarkStyle.NEO_PILL -> {
                val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = textSizePx
                    textAlign = Paint.Align.CENTER
                    color = Color.argb(180, 15, 23, 42)
                    this.style = Paint.Style.STROKE
                    strokeWidth = strokeW * 0.85f
                    strokeJoin = Paint.Join.ROUND
                }
                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = textSizePx
                    textAlign = Paint.Align.CENTER
                    color = Color.rgb(241, 245, 249)
                }
                canvas.drawText(text, centerX, baselineY, stroke)
                canvas.drawText(text, centerX, baselineY, fill)
            }
        }
    }

    private fun renderLogoWithTextBitmap(
        logo: Bitmap,
        mainText: String,
        subText: String,
        style: WatermarkStyle,
        targetWidth: Int,
        maxAllowedWidth: Int,
        context: Context?
    ): Bitmap {
        val textBadge = renderStyledTextBitmap(
            mainText = mainText,
            subText = subText,
            style = style,
            targetWidth = targetWidth,
            maxAllowedWidth = maxAllowedWidth,
            context = context
        )

        val logoHeightPx = (textBadge.height * 0.82f).roundToInt().coerceIn(36, 132)
        val logoRatio = logoHeightPx.toFloat() / logo.height.coerceAtLeast(1).toFloat()
        val logoWidthPx = (logo.width * logoRatio).roundToInt().coerceAtLeast(24)
        val scaledLogo = Bitmap.createScaledBitmap(logo, logoWidthPx, logoHeightPx, true)

        val gap = (logoHeightPx * 0.22f).roundToInt().coerceAtLeast(8)
        val bitmapWidth = (logoWidthPx + gap + textBadge.width).coerceAtLeast(96)
        val bitmapHeight = maxOf(logoHeightPx, textBadge.height).coerceAtLeast(44)

        val output = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawBitmap(scaledLogo, 0f, (bitmapHeight - logoHeightPx) / 2f, null)
        canvas.drawBitmap(textBadge, (logoWidthPx + gap).toFloat(), (bitmapHeight - textBadge.height) / 2f, null)
        return if (output.width > maxAllowedWidth && maxAllowedWidth > 80) {
            scaleBitmapToWidth(output, maxAllowedWidth)
        } else {
            output
        }
    }
}
