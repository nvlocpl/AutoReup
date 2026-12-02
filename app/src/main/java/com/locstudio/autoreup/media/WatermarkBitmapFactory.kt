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
import com.locstudio.autoreup.data.model.WatermarkSubStyle
import java.io.File
import kotlin.math.ceil
import kotlin.math.roundToInt

object WatermarkBitmapFactory {

    private enum class FontKey(val assetPath: String, val isSerif: Boolean = false, val isItalic: Boolean = false) {
        ANTON("fonts/display_heavy.ttf"),
        BUNGEE("fonts/bungee_block.ttf"),
        CHAKRA("fonts/chakra_cyber.ttf"),
        YESEVA("fonts/yeseva_luxury.ttf", isSerif = true),
        SEDGWICK("fonts/sedgwick_street.ttf", isItalic = true),
        ROWDIES("fonts/rowdies_bubble.ttf"),
        PACIFICO("fonts/script_brush.ttf", isItalic = true),
        PATTAYA("fonts/pattaya_brush.ttf", isItalic = true),
        CHARM("fonts/charm_script.ttf", isSerif = true, isItalic = true),
        MALI("fonts/mali_cute.ttf"),
        BARLOW_ITALIC("fonts/barlow_sport.ttf", isItalic = true),
        MODERN_BOLD("fonts/modern_bold.ttf"),
        PLEX_MONO("fonts/plex_mono.ttf"),
        ALFA_SLAB("fonts/alfa_slab.ttf", isSerif = true),
        SRIRACHA("fonts/sriracha_marker.ttf", isItalic = true)
    }

    private data class TextSpec(
        val fontKey: FontKey,
        val opticalScale: Float = 1f,
        val letterSpacing: Float = 0f,
        val padHFactor: Float = 0.38f,
        val hasBackdropCard: Boolean = false
    )

    @Volatile
    private var cachedFontMap: Map<FontKey, Typeface>? = null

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

    private fun resolveFontMap(context: Context?): Map<FontKey, Typeface> {
        cachedFontMap?.let { return it }
        synchronized(this) {
            cachedFontMap?.let { return it }
            val loaded = FontKey.entries.associateWith { key ->
                val fallback = when {
                    key.isSerif && key.isItalic -> Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
                    key.isSerif -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
                    key.isItalic -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC)
                    else -> Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                loadAssetFont(context, key.assetPath, fallback)
            }
            if (context != null) {
                cachedFontMap = loaded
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

    private fun specForMainStyle(style: WatermarkStyle): TextSpec = when (style) {
        WatermarkStyle.NEON_3D_PURPLE -> TextSpec(FontKey.ANTON, opticalScale = 1.04f, letterSpacing = 0.03f, padHFactor = 0.42f)
        WatermarkStyle.FIRE_3D_BLOCK -> TextSpec(FontKey.BUNGEE, opticalScale = 0.86f, letterSpacing = 0.02f, padHFactor = 0.42f)
        WatermarkStyle.NEON_CYAN_PINK -> TextSpec(FontKey.CHAKRA, opticalScale = 0.98f, letterSpacing = 0.02f, padHFactor = 0.44f)
        WatermarkStyle.GOLD_METALLIC_3D -> TextSpec(FontKey.YESEVA, opticalScale = 0.98f, letterSpacing = 0.01f, padHFactor = 0.42f)
        WatermarkStyle.STREET_GRAFFITI -> TextSpec(FontKey.SEDGWICK, opticalScale = 1.12f, letterSpacing = 0f, padHFactor = 0.50f)
        WatermarkStyle.BUBBLE_POP -> TextSpec(FontKey.ROWDIES, opticalScale = 0.94f, letterSpacing = 0.01f, padHFactor = 0.40f)
        WatermarkStyle.SCRIPT_NEON -> TextSpec(FontKey.PACIFICO, opticalScale = 1.06f, letterSpacing = 0f, padHFactor = 0.50f)
        WatermarkStyle.PATTAYA_GLOW -> TextSpec(FontKey.PATTAYA, opticalScale = 1.06f, letterSpacing = 0f, padHFactor = 0.48f)
        WatermarkStyle.ELEGANT_SIGNATURE -> TextSpec(FontKey.CHARM, opticalScale = 1.14f, letterSpacing = 0f, padHFactor = 0.50f)
        WatermarkStyle.CUTE_MALI -> TextSpec(FontKey.MALI, opticalScale = 1.02f, letterSpacing = 0f, padHFactor = 0.42f)
        WatermarkStyle.SPORT_ITALIC -> TextSpec(FontKey.BARLOW_ITALIC, opticalScale = 1.10f, letterSpacing = 0.02f, padHFactor = 0.52f)
        WatermarkStyle.CLEAN_MINIMAL -> TextSpec(FontKey.MODERN_BOLD, opticalScale = 0.96f, letterSpacing = 0.01f, padHFactor = 0.38f)
        WatermarkStyle.NEO_PILL -> TextSpec(FontKey.PLEX_MONO, opticalScale = 0.90f, letterSpacing = 0.04f, padHFactor = 0.54f, hasBackdropCard = true)
        WatermarkStyle.RETRO_SLAB_STAMP -> TextSpec(FontKey.ALFA_SLAB, opticalScale = 0.86f, letterSpacing = 0.02f, padHFactor = 0.56f, hasBackdropCard = true)
    }

    private fun specForSubStyle(subStyle: WatermarkSubStyle): TextSpec = when (subStyle) {
        WatermarkSubStyle.NEON_BRUSH_GREEN -> TextSpec(FontKey.PACIFICO, opticalScale = 1.04f, letterSpacing = 0f)
        WatermarkSubStyle.PATTAYA_CYAN -> TextSpec(FontKey.PATTAYA, opticalScale = 1.04f, letterSpacing = 0f)
        WatermarkSubStyle.MARKER_SUNSET -> TextSpec(FontKey.SRIRACHA, opticalScale = 1.06f, letterSpacing = 0f)
        WatermarkSubStyle.CUTE_HANDWRITTEN -> TextSpec(FontKey.MALI, opticalScale = 1.00f, letterSpacing = 0f)
        WatermarkSubStyle.ELEGANT_CURSIVE -> TextSpec(FontKey.CHARM, opticalScale = 1.10f, letterSpacing = 0f)
        WatermarkSubStyle.GRAFFITI_TAG -> TextSpec(FontKey.SEDGWICK, opticalScale = 1.10f, letterSpacing = 0f)
        WatermarkSubStyle.TECH_MONO_TAG -> TextSpec(FontKey.PLEX_MONO, opticalScale = 0.86f, letterSpacing = 0.04f, hasBackdropCard = true)
        WatermarkSubStyle.SUBTITLE_BADGE -> TextSpec(FontKey.MODERN_BOLD, opticalScale = 0.90f, letterSpacing = 0.02f, hasBackdropCard = true)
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
                        subStyle = brand.subStyle,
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
                        subStyle = brand.subStyle,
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
                        subStyle = brand.subStyle,
                        targetWidth = targetWidthPx,
                        maxAllowedWidth = maxAllowedWidth,
                        context = context
                    )
                    logoBitmap != null -> scaleBitmapToWidth(logoBitmap, targetWidthPx)
                    mainText.isNotEmpty() -> renderStyledTextBitmap(
                        mainText = mainText,
                        subText = subText,
                        style = brand.style,
                        subStyle = brand.subStyle,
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
     * Renders a crisp combined (1-line or 2-line) style preview bitmap using the user's text.
     */
    fun createStylePreviewBitmap(
        mainText: String,
        subText: String,
        style: WatermarkStyle,
        subStyle: WatermarkSubStyle = WatermarkSubStyle.NEON_BRUSH_GREEN,
        targetWidth: Int = 300,
        context: Context? = null
    ): Bitmap {
        val (normalizedMain, normalizedSub) = normalizeWatermarkLines(mainText, subText)
        val effectiveMain = normalizedMain.ifBlank { "Tên Kênh" }
        return renderStyledTextBitmap(
            mainText = effectiveMain,
            subText = normalizedSub,
            style = style,
            subStyle = subStyle,
            targetWidth = targetWidth,
            maxAllowedWidth = (targetWidth * 1.45f).roundToInt(),
            context = context
        )
    }

    /**
     * Renders a standalone preview bitmap showcasing a bottom sub-line typography style.
     */
    fun createSubStylePreviewBitmap(
        subText: String,
        subStyle: WatermarkSubStyle,
        targetWidth: Int = 240,
        context: Context? = null
    ): Bitmap {
        val effectiveSub = subText.trim().lineSequence().firstOrNull().orEmpty().trim().ifBlank { "mỗi ngày" }
        val fonts = resolveFontMap(context)
        val spec = specForSubStyle(subStyle)
        val typeface = fonts[spec.fontKey] ?: Typeface.DEFAULT_BOLD

        var sizePx = (targetWidth * 0.22f * spec.opticalScale).coerceIn(22f, 64f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = sizePx
            letterSpacing = spec.letterSpacing
        }
        val maxW = targetWidth * 1.15f
        val rawW = paint.measureText(effectiveSub)
        if (rawW > maxW && rawW > 1f) {
            sizePx = (sizePx * (maxW / rawW).coerceIn(0.45f, 1f)).coerceAtLeast(16f)
            paint.textSize = sizePx
        }
        val textW = paint.measureText(effectiveSub)
        val fm = paint.fontMetrics
        val textH = fm.descent - fm.ascent

        val pillExtraH = if (spec.hasBackdropCard) sizePx * 0.65f else sizePx * 0.42f
        val pillExtraV = if (spec.hasBackdropCard) sizePx * 0.34f else sizePx * 0.30f

        val rawWInt = ceil(textW + pillExtraH * 2f).toInt().coerceAtLeast(72)
        val rawHInt = ceil(textH + pillExtraV * 2f).toInt().coerceAtLeast(40)
        val bitmapW = if (rawWInt % 2 == 0) rawWInt else rawWInt + 1
        val bitmapH = if (rawHInt % 2 == 0) rawHInt else rawHInt + 1

        val output = Bitmap.createBitmap(bitmapW, bitmapH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val cx = bitmapW / 2f
        val baselineY = pillExtraV - fm.ascent

        drawSubTextWithStyle(
            canvas = canvas,
            text = effectiveSub,
            centerX = cx,
            baselineY = baselineY,
            topY = pillExtraV,
            bottomY = pillExtraV + textH,
            measuredWidth = textW,
            textSizePx = sizePx,
            spec = spec,
            typeface = typeface,
            subStyle = subStyle
        )
        return output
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
        subStyle: WatermarkSubStyle,
        targetWidth: Int,
        maxAllowedWidth: Int,
        context: Context?
    ): Bitmap {
        val fonts = resolveFontMap(context)
        val mainSpec = specForMainStyle(style)
        val subSpec = specForSubStyle(subStyle)
        val mainTypeface = fonts[mainSpec.fontKey] ?: Typeface.DEFAULT_BOLD
        val subTypeface = fonts[subSpec.fontKey] ?: Typeface.SERIF

        var mainSizePx = (targetWidth * 0.25f * mainSpec.opticalScale).coerceIn(24f, 94f)
        var subSizePx = (targetWidth * 0.14f * subSpec.opticalScale).coerceIn(17f, 54f)

        val measureMain = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = mainTypeface
            textSize = mainSizePx
            letterSpacing = mainSpec.letterSpacing
        }
        val measureSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = subTypeface
            textSize = subSizePx
            letterSpacing = subSpec.letterSpacing
        }

        val rawMainWidth = measureMain.measureText(mainText)
        val rawSubWidth = if (subText.isNotEmpty()) {
            measureSub.measureText(subText) + if (subSpec.hasBackdropCard) subSizePx * 0.9f else 0f
        } else {
            0f
        }
        val widestRaw = maxOf(rawMainWidth, rawSubWidth)
        val usableLimit = maxAllowedWidth * 0.86f
        if (widestRaw > usableLimit && widestRaw > 1f) {
            val scaleDown = (usableLimit / widestRaw).coerceIn(0.42f, 1f)
            mainSizePx = (mainSizePx * scaleDown).coerceAtLeast(19f)
            subSizePx = (subSizePx * scaleDown).coerceAtLeast(14f)
            measureMain.textSize = mainSizePx
            measureSub.textSize = subSizePx
        }

        val mainWidth = measureMain.measureText(mainText)
        val rawSubMeasuredW = if (subText.isNotEmpty()) measureSub.measureText(subText) else 0f
        val subBoxWidth = rawSubMeasuredW + if (subText.isNotEmpty() && subSpec.hasBackdropCard) subSizePx * 0.9f else 0f
        val mainFm = measureMain.fontMetrics
        val subFm = measureSub.fontMetrics

        val mainTextHeight = mainFm.descent - mainFm.ascent
        val subTextHeight = if (subText.isNotEmpty()) subFm.descent - subFm.ascent else 0f
        val lineGap = if (subText.isNotEmpty()) {
            val baseGap = mainSizePx * 0.10f
            if (subSpec.hasBackdropCard) baseGap + subSizePx * 0.16f else baseGap
        } else {
            0f
        }

        val padH = mainSizePx * mainSpec.padHFactor
        val padTop = if (mainSpec.hasBackdropCard) mainSizePx * 0.30f else mainSizePx * 0.26f
        val padBottom = when {
            mainSpec.hasBackdropCard -> mainSizePx * 0.32f
            subText.isNotEmpty() && subSpec.hasBackdropCard -> mainSizePx * 0.42f
            else -> mainSizePx * 0.36f
        }

        val contentWidth = maxOf(mainWidth, subBoxWidth)
        val rawBitmapW = ceil(contentWidth + padH * 2f).toInt().coerceAtLeast(76)
        val rawBitmapH = ceil(padTop + mainTextHeight + lineGap + subTextHeight + padBottom)
            .toInt()
            .coerceAtLeast(46)
        val bitmapWidth = if (rawBitmapW % 2 == 0) rawBitmapW else rawBitmapW + 1
        val bitmapHeight = if (rawBitmapH % 2 == 0) rawBitmapH else rawBitmapH + 1

        val output = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        if (mainSpec.hasBackdropCard) {
            drawMainBackdropCard(canvas, bitmapWidth, bitmapHeight, mainSizePx, style)
        }

        val centerX = bitmapWidth / 2f
        val mainBaselineY = padTop - mainFm.ascent
        val mainTopY = padTop

        drawMainTextWithStyle(
            canvas = canvas,
            text = mainText,
            centerX = centerX,
            baselineY = mainBaselineY,
            topY = mainTopY,
            textSizePx = mainSizePx,
            spec = mainSpec,
            typeface = mainTypeface,
            style = style
        )

        if (subText.isNotEmpty()) {
            val subTopY = padTop + mainTextHeight + lineGap
            val subBaselineY = subTopY - subFm.ascent
            drawSubTextWithStyle(
                canvas = canvas,
                text = subText,
                centerX = centerX,
                baselineY = subBaselineY,
                topY = subTopY,
                bottomY = subTopY + subTextHeight,
                measuredWidth = rawSubMeasuredW,
                textSizePx = subSizePx,
                spec = subSpec,
                typeface = subTypeface,
                subStyle = subStyle
            )
        }

        return output
    }

    private fun drawMainBackdropCard(
        canvas: Canvas,
        width: Int,
        height: Int,
        mainSizePx: Float,
        style: WatermarkStyle
    ) {
        val rect = RectF(2f, 2f, width - 2f, height - 2f)
        val isRedStamp = style == WatermarkStyle.RETRO_SLAB_STAMP
        val radius = if (isRedStamp) (height * 0.22f).coerceAtMost(24f) else (height * 0.34f).coerceAtMost(38f)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isRedStamp) Color.argb(215, 153, 27, 27) else Color.argb(175, 15, 23, 42)
            this.style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isRedStamp) Color.rgb(253, 224, 71) else Color.argb(220, 56, 189, 248)
            this.style = Paint.Style.STROKE
            strokeWidth = (mainSizePx * 0.08f).coerceAtLeast(2.2f)
        }
        canvas.drawRoundRect(rect, radius, radius, bgPaint)
        canvas.drawRoundRect(rect, radius, radius, borderPaint)
    }

    private fun drawMainTextWithStyle(
        canvas: Canvas,
        text: String,
        centerX: Float,
        baselineY: Float,
        topY: Float,
        textSizePx: Float,
        spec: TextSpec,
        typeface: Typeface,
        style: WatermarkStyle
    ) {
        val strokeW = (textSizePx * 0.085f).coerceAtLeast(2f)
        val space = spec.letterSpacing

        when (style) {
            WatermarkStyle.NEON_3D_PURPLE -> drawExtruded3DText(
                canvas = canvas,
                text = text,
                cx = centerX,
                baselineY = baselineY,
                topY = topY,
                textSizePx = textSizePx,
                typeface = typeface,
                letterSpacing = space,
                depthColors = intArrayOf(
                    Color.rgb(6, 78, 59),
                    Color.rgb(6, 78, 59),
                    Color.rgb(16, 185, 129),
                    Color.rgb(16, 185, 129),
                    Color.rgb(76, 29, 149),
                    Color.rgb(76, 29, 149)
                ),
                depthDx = -textSizePx * 0.012f,
                depthDy = textSizePx * 0.016f,
                outlineColor = Color.rgb(15, 23, 42),
                fillColors = intArrayOf(Color.rgb(91, 33, 182), Color.rgb(168, 85, 247), Color.rgb(52, 211, 153)),
                fillStops = floatArrayOf(0f, 0.70f, 1f)
            )

            WatermarkStyle.FIRE_3D_BLOCK -> drawExtruded3DText(
                canvas = canvas,
                text = text,
                cx = centerX,
                baselineY = baselineY,
                topY = topY,
                textSizePx = textSizePx,
                typeface = typeface,
                letterSpacing = space,
                depthColors = intArrayOf(
                    Color.rgb(69, 10, 10),
                    Color.rgb(127, 29, 29),
                    Color.rgb(185, 28, 28),
                    Color.rgb(220, 38, 38),
                    Color.rgb(234, 88, 12)
                ),
                depthDx = textSizePx * 0.014f,
                depthDy = textSizePx * 0.016f,
                outlineColor = Color.rgb(24, 24, 27),
                fillColors = intArrayOf(Color.rgb(254, 240, 138), Color.rgb(249, 115, 22), Color.rgb(220, 38, 38)),
                fillStops = floatArrayOf(0f, 0.55f, 1f)
            )

            WatermarkStyle.NEON_CYAN_PINK -> drawGlowOutlineText(
                canvas = canvas,
                text = text,
                cx = centerX,
                baselineY = baselineY,
                topY = topY,
                textSizePx = textSizePx,
                typeface = typeface,
                letterSpacing = space,
                glowColor = Color.rgb(236, 72, 153),
                outlineColor = Color.rgb(34, 211, 238),
                fillColors = intArrayOf(Color.WHITE, Color.rgb(224, 242, 254)),
                shiftOutline = true
            )

            WatermarkStyle.GOLD_METALLIC_3D -> drawExtruded3DText(
                canvas = canvas,
                text = text,
                cx = centerX,
                baselineY = baselineY,
                topY = topY,
                textSizePx = textSizePx,
                typeface = typeface,
                letterSpacing = space,
                depthColors = intArrayOf(
                    Color.rgb(69, 26, 3),
                    Color.rgb(69, 26, 3),
                    Color.rgb(146, 64, 14),
                    Color.rgb(146, 64, 14),
                    Color.rgb(180, 83, 9)
                ),
                depthDx = textSizePx * 0.010f,
                depthDy = textSizePx * 0.016f,
                outlineColor = Color.rgb(17, 24, 39),
                fillColors = intArrayOf(
                    Color.rgb(254, 240, 138),
                    Color.rgb(245, 158, 11),
                    Color.rgb(255, 251, 235),
                    Color.rgb(180, 83, 9)
                ),
                fillStops = floatArrayOf(0f, 0.42f, 0.58f, 1f)
            )

            WatermarkStyle.STREET_GRAFFITI -> drawOutlinedGradientText(
                canvas = canvas,
                text = text,
                cx = centerX,
                baselineY = baselineY,
                topY = topY,
                textSizePx = textSizePx,
                typeface = typeface,
                letterSpacing = space,
                outlineColor = Color.rgb(15, 23, 42),
                outlineWidth = strokeW * 1.35f,
                fillColors = intArrayOf(Color.rgb(254, 240, 138), Color.rgb(163, 230, 53), Color.rgb(34, 211, 238)),
                fillStops = floatArrayOf(0f, 0.5f, 1f),
                shadowOffset = textSizePx * 0.055f,
                shadowColor = Color.rgb(15, 23, 42)
            )

            WatermarkStyle.BUBBLE_POP -> drawOutlinedGradientText(
                canvas = canvas,
                text = text,
                cx = centerX,
                baselineY = baselineY,
                topY = topY,
                textSizePx = textSizePx,
                typeface = typeface,
                letterSpacing = space,
                outlineColor = Color.rgb(17, 24, 39),
                outlineWidth = strokeW * 1.45f,
                fillColors = intArrayOf(Color.rgb(249, 168, 212), Color.WHITE, Color.rgb(103, 232, 249)),
                fillStops = floatArrayOf(0f, 0.5f, 1f),
                shadowOffset = textSizePx * 0.045f,
                shadowColor = Color.rgb(219, 39, 119)
            )

            WatermarkStyle.SCRIPT_NEON -> drawGlowOutlineText(
                canvas = canvas,
                text = text,
                cx = centerX,
                baselineY = baselineY,
                topY = topY,
                textSizePx = textSizePx,
                typeface = typeface,
                letterSpacing = space,
                glowColor = Color.rgb(52, 211, 153),
                outlineColor = Color.rgb(6, 78, 59),
                fillColors = intArrayOf(Color.WHITE, Color.rgb(167, 243, 208)),
                shiftOutline = false
            )

            WatermarkStyle.PATTAYA_GLOW -> drawGlowOutlineText(
                canvas = canvas,
                text = text,
                cx = centerX,
                baselineY = baselineY,
                topY = topY,
                textSizePx = textSizePx,
                typeface = typeface,
                letterSpacing = space,
                glowColor = Color.rgb(56, 189, 248),
                outlineColor = Color.rgb(12, 74, 110),
                fillColors = intArrayOf(Color.WHITE, Color.rgb(186, 230, 253)),
                shiftOutline = false
            )

            WatermarkStyle.ELEGANT_SIGNATURE -> drawOutlinedGradientText(
                canvas = canvas,
                text = text,
                cx = centerX,
                baselineY = baselineY,
                topY = topY,
                textSizePx = textSizePx,
                typeface = typeface,
                letterSpacing = space,
                outlineColor = Color.rgb(28, 25, 23),
                outlineWidth = strokeW * 0.9f,
                fillColors = intArrayOf(Color.rgb(255, 251, 235), Color.rgb(253, 224, 71), Color.rgb(254, 243, 199)),
                fillStops = floatArrayOf(0f, 0.55f, 1f),
                shadowOffset = textSizePx * 0.03f,
                shadowColor = Color.argb(190, 0, 0, 0)
            )

            WatermarkStyle.CUTE_MALI -> drawOutlinedGradientText(
                canvas = canvas,
                text = text,
                cx = centerX,
                baselineY = baselineY,
                topY = topY,
                textSizePx = textSizePx,
                typeface = typeface,
                letterSpacing = space,
                outlineColor = Color.rgb(80, 7, 36),
                outlineWidth = strokeW * 1.15f,
                fillColors = intArrayOf(Color.rgb(255, 241, 242), Color.rgb(253, 164, 175)),
                fillStops = floatArrayOf(0f, 1f),
                shadowOffset = textSizePx * 0.035f,
                shadowColor = Color.argb(180, 0, 0, 0)
            )

            WatermarkStyle.SPORT_ITALIC -> drawExtruded3DText(
                canvas = canvas,
                text = text,
                cx = centerX,
                baselineY = baselineY,
                topY = topY,
                textSizePx = textSizePx,
                typeface = typeface,
                letterSpacing = space,
                depthColors = intArrayOf(
                    Color.rgb(3, 105, 161),
                    Color.rgb(14, 165, 233),
                    Color.rgb(15, 23, 42)
                ),
                depthDx = -textSizePx * 0.018f,
                depthDy = textSizePx * 0.016f,
                outlineColor = Color.rgb(15, 23, 42),
                fillColors = intArrayOf(Color.WHITE, Color.rgb(125, 211, 252), Color.rgb(56, 189, 248)),
                fillStops = floatArrayOf(0f, 0.65f, 1f)
            )

            WatermarkStyle.CLEAN_MINIMAL -> drawOutlinedGradientText(
                canvas = canvas,
                text = text,
                cx = centerX,
                baselineY = baselineY,
                topY = topY,
                textSizePx = textSizePx,
                typeface = typeface,
                letterSpacing = space,
                outlineColor = Color.argb(215, 15, 23, 42),
                outlineWidth = strokeW * 0.9f,
                fillColors = intArrayOf(Color.WHITE, Color.rgb(241, 245, 249)),
                fillStops = floatArrayOf(0f, 1f),
                shadowOffset = textSizePx * 0.03f,
                shadowColor = Color.argb(180, 0, 0, 0)
            )

            WatermarkStyle.NEO_PILL -> drawOutlinedGradientText(
                canvas = canvas,
                text = text,
                cx = centerX,
                baselineY = baselineY,
                topY = topY,
                textSizePx = textSizePx,
                typeface = typeface,
                letterSpacing = space,
                outlineColor = Color.rgb(15, 23, 42),
                outlineWidth = strokeW * 0.75f,
                fillColors = intArrayOf(Color.WHITE, Color.rgb(186, 230, 253)),
                fillStops = floatArrayOf(0f, 1f),
                shadowOffset = 0f,
                shadowColor = Color.TRANSPARENT
            )

            WatermarkStyle.RETRO_SLAB_STAMP -> drawOutlinedGradientText(
                canvas = canvas,
                text = text,
                cx = centerX,
                baselineY = baselineY,
                topY = topY,
                textSizePx = textSizePx,
                typeface = typeface,
                letterSpacing = space,
                outlineColor = Color.rgb(69, 10, 10),
                outlineWidth = strokeW * 0.95f,
                fillColors = intArrayOf(Color.rgb(254, 240, 138), Color.WHITE),
                fillStops = floatArrayOf(0f, 1f),
                shadowOffset = textSizePx * 0.03f,
                shadowColor = Color.argb(170, 0, 0, 0)
            )
        }
    }

    private fun drawSubTextWithStyle(
        canvas: Canvas,
        text: String,
        centerX: Float,
        baselineY: Float,
        topY: Float,
        bottomY: Float,
        measuredWidth: Float,
        textSizePx: Float,
        spec: TextSpec,
        typeface: Typeface,
        subStyle: WatermarkSubStyle
    ) {
        val strokeW = (textSizePx * 0.11f).coerceAtLeast(1.8f)
        val space = spec.letterSpacing

        if (spec.hasBackdropCard) {
            val isTech = subStyle == WatermarkSubStyle.TECH_MONO_TAG
            val padH = textSizePx * 0.48f
            val padV = textSizePx * 0.14f
            val pillRect = RectF(
                centerX - measuredWidth / 2f - padH,
                topY - padV,
                centerX + measuredWidth / 2f + padH,
                bottomY + padV
            )
            val radius = pillRect.height() * 0.42f
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isTech) Color.argb(185, 8, 47, 73) else Color.argb(200, 17, 24, 39)
                style = Paint.Style.FILL
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isTech) Color.rgb(34, 211, 238) else Color.rgb(250, 204, 21)
                style = Paint.Style.STROKE
                strokeWidth = (textSizePx * 0.08f).coerceAtLeast(1.8f)
            }
            canvas.drawRoundRect(pillRect, radius, radius, bgPaint)
            canvas.drawRoundRect(pillRect, radius, radius, borderPaint)
        }

        when (subStyle) {
            WatermarkSubStyle.NEON_BRUSH_GREEN -> drawGlowOutlineText(
                canvas = canvas,
                text = text,
                cx = centerX,
                baselineY = baselineY,
                topY = topY,
                textSizePx = textSizePx,
                typeface = typeface,
                letterSpacing = space,
                glowColor = Color.rgb(52, 211, 153),
                outlineColor = Color.rgb(6, 78, 59),
                fillColors = intArrayOf(Color.rgb(236, 253, 245), Color.rgb(167, 243, 208)),
                shiftOutline = false
            )

            WatermarkSubStyle.PATTAYA_CYAN -> drawGlowOutlineText(
                canvas = canvas,
                text = text,
                cx = centerX,
                baselineY = baselineY,
                topY = topY,
                textSizePx = textSizePx,
                typeface = typeface,
                letterSpacing = space,
                glowColor = Color.rgb(34, 211, 238),
                outlineColor = Color.rgb(12, 74, 110),
                fillColors = intArrayOf(Color.WHITE, Color.rgb(186, 230, 253)),
                shiftOutline = false
            )

            WatermarkSubStyle.MARKER_SUNSET -> drawOutlinedGradientText(
                canvas = canvas,
                text = text,
                cx = centerX,
                baselineY = baselineY,
                topY = topY,
                textSizePx = textSizePx,
                typeface = typeface,
                letterSpacing = space,
                outlineColor = Color.rgb(67, 20, 7),
                outlineWidth = strokeW * 1.25f,
                fillColors = intArrayOf(Color.rgb(254, 240, 138), Color.rgb(251, 146, 60)),
                fillStops = floatArrayOf(0f, 1f),
                shadowOffset = textSizePx * 0.04f,
                shadowColor = Color.argb(180, 0, 0, 0)
            )

            WatermarkSubStyle.CUTE_HANDWRITTEN -> drawOutlinedGradientText(
                canvas = canvas,
                text = text,
                cx = centerX,
                baselineY = baselineY,
                topY = topY,
                textSizePx = textSizePx,
                typeface = typeface,
                letterSpacing = space,
                outlineColor = Color.rgb(80, 7, 36),
                outlineWidth = strokeW * 1.2f,
                fillColors = intArrayOf(Color.WHITE, Color.rgb(249, 168, 212)),
                fillStops = floatArrayOf(0f, 1f),
                shadowOffset = textSizePx * 0.03f,
                shadowColor = Color.argb(170, 0, 0, 0)
            )

            WatermarkSubStyle.ELEGANT_CURSIVE -> drawOutlinedGradientText(
                canvas = canvas,
                text = text,
                cx = centerX,
                baselineY = baselineY,
                topY = topY,
                textSizePx = textSizePx,
                typeface = typeface,
                letterSpacing = space,
                outlineColor = Color.rgb(28, 25, 23),
                outlineWidth = strokeW * 0.95f,
                fillColors = intArrayOf(Color.rgb(255, 251, 235), Color.rgb(253, 224, 71)),
                fillStops = floatArrayOf(0f, 1f),
                shadowOffset = textSizePx * 0.03f,
                shadowColor = Color.argb(180, 0, 0, 0)
            )

            WatermarkSubStyle.GRAFFITI_TAG -> drawOutlinedGradientText(
                canvas = canvas,
                text = text,
                cx = centerX,
                baselineY = baselineY,
                topY = topY,
                textSizePx = textSizePx,
                typeface = typeface,
                letterSpacing = space,
                outlineColor = Color.rgb(15, 23, 42),
                outlineWidth = strokeW * 1.35f,
                fillColors = intArrayOf(Color.rgb(250, 204, 21), Color.rgb(249, 115, 22)),
                fillStops = floatArrayOf(0f, 1f),
                shadowOffset = textSizePx * 0.05f,
                shadowColor = Color.rgb(15, 23, 42)
            )

            WatermarkSubStyle.TECH_MONO_TAG -> {
                val fillPaint = buildTextPaint(typeface, textSizePx, space, Paint.Style.FILL, Color.rgb(224, 242, 254))
                canvas.drawText(text, centerX, baselineY, fillPaint)
            }

            WatermarkSubStyle.SUBTITLE_BADGE -> {
                val fillPaint = buildTextPaint(typeface, textSizePx, space, Paint.Style.FILL, Color.rgb(254, 240, 138))
                canvas.drawText(text, centerX, baselineY, fillPaint)
            }
        }
    }

    private fun buildTextPaint(
        typeface: Typeface,
        textSizePx: Float,
        letterSpacing: Float,
        style: Paint.Style,
        color: Int,
        strokeWidth: Float = 0f
    ): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = typeface
        this.textSize = textSizePx
        this.textAlign = Paint.Align.CENTER
        this.letterSpacing = letterSpacing
        this.style = style
        this.color = color
        if (strokeWidth > 0f) {
            this.strokeWidth = strokeWidth
            this.strokeJoin = Paint.Join.ROUND
            this.strokeCap = Paint.Cap.ROUND
        }
    }

    private fun drawExtruded3DText(
        canvas: Canvas,
        text: String,
        cx: Float,
        baselineY: Float,
        topY: Float,
        textSizePx: Float,
        typeface: Typeface,
        letterSpacing: Float,
        depthColors: IntArray,
        depthDx: Float,
        depthDy: Float,
        outlineColor: Int,
        fillColors: IntArray,
        fillStops: FloatArray
    ) {
        val strokeW = (textSizePx * 0.085f).coerceAtLeast(2f)
        val depthPaint = buildTextPaint(
            typeface = typeface,
            textSizePx = textSizePx,
            letterSpacing = letterSpacing,
            style = Paint.Style.FILL_AND_STROKE,
            color = depthColors.first(),
            strokeWidth = strokeW * 0.9f
        )
        for (idx in depthColors.indices) {
            val step = depthColors.size - idx
            depthPaint.color = depthColors[idx]
            canvas.drawText(text, cx + depthDx * step, baselineY + depthDy * step, depthPaint)
        }

        val outlinePaint = buildTextPaint(
            typeface = typeface,
            textSizePx = textSizePx,
            letterSpacing = letterSpacing,
            style = Paint.Style.STROKE,
            color = outlineColor,
            strokeWidth = strokeW
        )
        canvas.drawText(text, cx, baselineY, outlinePaint)

        val fillPaint = buildTextPaint(
            typeface = typeface,
            textSizePx = textSizePx,
            letterSpacing = letterSpacing,
            style = Paint.Style.FILL,
            color = fillColors.first()
        ).apply {
            shader = LinearGradient(0f, topY, 0f, baselineY, fillColors, fillStops, Shader.TileMode.CLAMP)
        }
        canvas.drawText(text, cx, baselineY, fillPaint)
    }

    private fun drawGlowOutlineText(
        canvas: Canvas,
        text: String,
        cx: Float,
        baselineY: Float,
        topY: Float,
        textSizePx: Float,
        typeface: Typeface,
        letterSpacing: Float,
        glowColor: Int,
        outlineColor: Int,
        fillColors: IntArray,
        shiftOutline: Boolean
    ) {
        val strokeW = (textSizePx * 0.09f).coerceAtLeast(1.8f)
        val glowRadius = (textSizePx * 0.18f).coerceIn(3f, 14f)

        val glowPaint = buildTextPaint(
            typeface = typeface,
            textSizePx = textSizePx,
            letterSpacing = letterSpacing,
            style = Paint.Style.STROKE,
            color = glowColor,
            strokeWidth = strokeW * 1.4f
        ).apply {
            maskFilter = BlurMaskFilter(glowRadius, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawText(text, if (shiftOutline) cx - 1.5f else cx, if (shiftOutline) baselineY - 1f else baselineY, glowPaint)

        val outlinePaint = buildTextPaint(
            typeface = typeface,
            textSizePx = textSizePx,
            letterSpacing = letterSpacing,
            style = Paint.Style.STROKE,
            color = outlineColor,
            strokeWidth = strokeW * 1.05f
        )
        canvas.drawText(text, if (shiftOutline) cx + 1.5f else cx, if (shiftOutline) baselineY + 1.5f else baselineY, outlinePaint)

        val fillPaint = buildTextPaint(
            typeface = typeface,
            textSizePx = textSizePx,
            letterSpacing = letterSpacing,
            style = Paint.Style.FILL,
            color = fillColors.first()
        ).apply {
            shader = LinearGradient(0f, topY, 0f, baselineY, fillColors, null, Shader.TileMode.CLAMP)
        }
        canvas.drawText(text, cx, baselineY, fillPaint)
    }

    private fun drawOutlinedGradientText(
        canvas: Canvas,
        text: String,
        cx: Float,
        baselineY: Float,
        topY: Float,
        textSizePx: Float,
        typeface: Typeface,
        letterSpacing: Float,
        outlineColor: Int,
        outlineWidth: Float,
        fillColors: IntArray,
        fillStops: FloatArray,
        shadowOffset: Float,
        shadowColor: Int
    ) {
        if (shadowOffset > 0f && shadowColor != Color.TRANSPARENT) {
            val shadowPaint = buildTextPaint(
                typeface = typeface,
                textSizePx = textSizePx,
                letterSpacing = letterSpacing,
                style = Paint.Style.FILL_AND_STROKE,
                color = shadowColor,
                strokeWidth = outlineWidth * 0.9f
            )
            canvas.drawText(text, cx + shadowOffset, baselineY + shadowOffset, shadowPaint)
        }

        val strokePaint = buildTextPaint(
            typeface = typeface,
            textSizePx = textSizePx,
            letterSpacing = letterSpacing,
            style = Paint.Style.STROKE,
            color = outlineColor,
            strokeWidth = outlineWidth
        )
        canvas.drawText(text, cx, baselineY, strokePaint)

        val fillPaint = buildTextPaint(
            typeface = typeface,
            textSizePx = textSizePx,
            letterSpacing = letterSpacing,
            style = Paint.Style.FILL,
            color = fillColors.first()
        ).apply {
            shader = LinearGradient(0f, topY, 0f, baselineY, fillColors, fillStops, Shader.TileMode.CLAMP)
        }
        canvas.drawText(text, cx, baselineY, fillPaint)
    }

    private fun renderLogoWithTextBitmap(
        logo: Bitmap,
        mainText: String,
        subText: String,
        style: WatermarkStyle,
        subStyle: WatermarkSubStyle,
        targetWidth: Int,
        maxAllowedWidth: Int,
        context: Context?
    ): Bitmap {
        val textBadge = renderStyledTextBitmap(
            mainText = mainText,
            subText = subText,
            style = style,
            subStyle = subStyle,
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
