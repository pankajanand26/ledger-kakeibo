package com.ledger.kakeibo.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ledger.kakeibo.model.Pillar
import com.ledger.kakeibo.model.ThemeMode

@Immutable
data class LedgerPalette(
    val bg: Color,
    val surface: Color,
    val surfaceSubtle: Color,
    val border: Color,
    val ink: Color,
    val muted: Color,
    val placeholder: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val need: Color,
    val want: Color,
    val culture: Color,
    val unexpected: Color
) {
    fun pillarColor(pillar: Pillar?): Color = when (pillar) {
        Pillar.NEED -> need
        Pillar.WANT -> want
        Pillar.CULTURE -> culture
        Pillar.UNEXPECTED -> unexpected
        null -> success
    }
}

private val PaperPalette = LedgerPalette(
    bg = Color(0xFFFAF8F4),
    surface = Color(0xFFFFFFFF),
    surfaceSubtle = Color(0xFFF2EFE8),
    border = Color(0xFFE4DFD4),
    ink = Color(0xFF1C1B19),
    muted = Color(0xFF6B675F),
    placeholder = Color(0xFF9C968B),
    success = Color(0xFF2D6A4F),
    warning = Color(0xFFB4690E),
    error = Color(0xFFB83227),
    need = Color(0xFF3E5C76),
    want = Color(0xFFC27A3E),
    culture = Color(0xFF3F7056),
    unexpected = Color(0xFF9B4F62)
)

private val InkPalette = LedgerPalette(
    bg = Color(0xFF111214),
    surface = Color(0xFF181A1E),
    surfaceSubtle = Color(0xFF22252B),
    border = Color(0xFF2C3038),
    ink = Color(0xFFECEAE4),
    muted = Color(0xFF9B9A94),
    placeholder = Color(0xFF6E6D68),
    success = Color(0xFF52B788),
    warning = Color(0xFFE3A148),
    error = Color(0xFFE57368),
    need = Color(0xFF74A0C7),
    want = Color(0xFFDD9A62),
    culture = Color(0xFF6CB58E),
    unexpected = Color(0xFFD68499)
)

val LocalLedgerPalette = staticCompositionLocalOf { PaperPalette }

val EditorialFamily = FontFamily.Serif
val NumFamily = FontFamily.Monospace

private val LedgerTypography = Typography(
    displaySmall = TextStyle(fontFamily = EditorialFamily, fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Normal),
    headlineSmall = TextStyle(fontFamily = EditorialFamily, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Normal),
    titleMedium = TextStyle(fontFamily = EditorialFamily, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 12.sp, lineHeight = 16.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun LedgerTheme(themeMode: ThemeMode, content: @Composable () -> Unit) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val palette = if (isDark) InkPalette else PaperPalette
    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = palette.ink,
            onPrimary = palette.bg,
            background = palette.bg,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.surfaceSubtle,
            onSurfaceVariant = palette.muted,
            outline = palette.border,
            error = palette.error
        )
    } else {
        lightColorScheme(
            primary = palette.ink,
            onPrimary = palette.surface,
            background = palette.bg,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.surfaceSubtle,
            onSurfaceVariant = palette.muted,
            outline = palette.border,
            error = palette.error
        )
    }
    CompositionLocalProvider(LocalLedgerPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LedgerTypography,
            content = content
        )
    }
}
