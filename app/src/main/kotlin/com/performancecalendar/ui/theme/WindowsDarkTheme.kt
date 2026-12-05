package com.performancecalendar.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Windows 11 Fluent Dark-inspired palette designed for high-contrast calendar legibility
 * and crisp semantic red-orange-yellow-green rating colors.
 */
object WinDarkTokens {
    val CanvasBg = Color(0xFF191919)
    val Surface = Color(0xFF232323)
    val SurfaceElevated = Color(0xFF2C2C2C)
    val SurfaceHover = Color(0xFF343434)
    val SurfaceMuted = Color(0xFF1E1E1E)
    val Border = Color(0xFF383838)
    val BorderStrong = Color(0xFF525252)

    val Accent = Color(0xFF60CDFF)
    val AccentContainer = Color(0xFF1F3B4D)
    val OnAccent = Color(0xFF001E2C)

    val TextPrimary = Color(0xFFF3F3F3)
    val TextSecondary = Color(0xFFA6A6A6)
    val TextMuted = Color(0xFF737373)

    val Danger = Color(0xFFE55353)
    val Success = Color(0xFF6CCB5F)
}

private val WindowsDarkColorScheme = darkColorScheme(
    primary = WinDarkTokens.Accent,
    onPrimary = WinDarkTokens.OnAccent,
    primaryContainer = WinDarkTokens.AccentContainer,
    onPrimaryContainer = WinDarkTokens.Accent,
    secondary = Color(0xFF4CC2FF),
    onSecondary = Color(0xFF001E2C),
    secondaryContainer = Color(0xFF2A323B),
    onSecondaryContainer = WinDarkTokens.TextPrimary,
    background = WinDarkTokens.CanvasBg,
    onBackground = WinDarkTokens.TextPrimary,
    surface = WinDarkTokens.Surface,
    onSurface = WinDarkTokens.TextPrimary,
    surfaceVariant = WinDarkTokens.SurfaceElevated,
    onSurfaceVariant = WinDarkTokens.TextSecondary,
    outline = WinDarkTokens.Border,
    outlineVariant = WinDarkTokens.BorderStrong,
    error = WinDarkTokens.Danger,
    onError = Color.White
)

private val WindowsTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 28.sp,
        color = WinDarkTokens.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        color = WinDarkTokens.TextPrimary
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = WinDarkTokens.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = WinDarkTokens.TextPrimary
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = WinDarkTokens.TextSecondary
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = WinDarkTokens.TextSecondary
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        color = WinDarkTokens.TextSecondary
    )
)

@Composable
fun PerformanceCalendarTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = WindowsDarkColorScheme,
        typography = WindowsTypography,
        content = content
    )
}
