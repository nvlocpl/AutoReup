package com.locstudio.autoreup.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object NeoPalette {
    val CreamBg = Color(0xFFFFFDF7)
    val White = Color(0xFFFFFFFF)
    val Ink = Color(0xFF111827)
    val MutedInk = Color(0xFF374151)
    val SoftGray = Color(0xFFF3F4F6)

    // Matching the reference Neo-Brutalism cards
    val MintBg = Color(0xFF86F4B3)
    val MintAccent = Color(0xFF00A86B)

    val YellowBg = Color(0xFFFFE259)
    val YellowAccent = Color(0xFFE08B00)

    val SkyBg = Color(0xFF83D8FF)
    val SkyAccent = Color(0xFF0284C7)

    val LavenderBg = Color(0xFFCBB6FF)
    val LavenderAccent = Color(0xFF6D28D9)

    val PeachBg = Color(0xFFFFBA7A)
    val PeachAccent = Color(0xFFEA580C)

    val PinkBg = Color(0xFFFF9ECE)
    val PinkAccent = Color(0xFFDB2777)

    val SuccessGreen = Color(0xFF22C55E)
    val DangerRed = Color(0xFFEF4444)
    val DangerBg = Color(0xFFFEE2E2)
}

private val LightColors = lightColorScheme(
    primary = NeoPalette.MintAccent,
    onPrimary = Color.White,
    secondary = NeoPalette.YellowBg,
    onSecondary = NeoPalette.Ink,
    background = NeoPalette.CreamBg,
    onBackground = NeoPalette.Ink,
    surface = NeoPalette.White,
    onSurface = NeoPalette.Ink,
    error = NeoPalette.DangerRed,
    onError = Color.White
)

private val AutoReupTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        color = NeoPalette.Ink
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        color = NeoPalette.Ink
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        color = NeoPalette.Ink
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = NeoPalette.Ink
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = NeoPalette.MutedInk
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        color = NeoPalette.Ink
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        color = NeoPalette.Ink
    )
)

@Composable
fun AutoReupTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = AutoReupTypography,
        content = content
    )
}
