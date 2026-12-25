package org.cashero.ai.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class CasheroExtraColors(
    val bg: Color,
    val card: Color,
    val cardAlt: Color,
    val cardHigh: Color,
    val border: Color,
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentSoft: Color,
    val green: Color,
    val red: Color,
    val yellow: Color,
    val teal: Color,
    val orange: Color,
    val pink: Color,
    val isHighContrast: Boolean,
    val isDark: Boolean,
)

private val LightExtra = CasheroExtraColors(
    bg = LightBg,
    card = LightSurface,
    cardAlt = LightSurfaceVariant,
    cardHigh = LightSurfaceHigh,
    border = LightBorder,
    borderStrong = LightBorderStrong,
    textPrimary = LightText,
    textSecondary = LightTextSecondary,
    textMuted = LightTextMuted,
    accent = LightAccent,
    accentSoft = LightAccentDeep,
    green = LightGreen,
    red = LightRed,
    yellow = LightYellow,
    teal = LightTeal,
    orange = LightOrange,
    pink = LightPink,
    isHighContrast = false,
    isDark = false,
)

private val DarkExtra = CasheroExtraColors(
    bg = DarkBg,
    card = DarkSurface,
    cardAlt = DarkSurfaceVariant,
    cardHigh = DarkSurfaceHigh,
    border = DarkBorder,
    borderStrong = DarkBorderStrong,
    textPrimary = DarkText,
    textSecondary = DarkTextSecondary,
    textMuted = DarkTextMuted,
    accent = DarkAccent,
    accentSoft = DarkAccentSoft,
    green = DarkGreen,
    red = DarkRed,
    yellow = DarkYellow,
    teal = DarkTeal,
    orange = DarkOrange,
    pink = DarkPink,
    isHighContrast = false,
    isDark = true,
)

private val HighContrastExtra = CasheroExtraColors(
    bg = HighContrastBg,
    card = HighContrastCard,
    cardAlt = HighContrastSurfaceVariant,
    cardHigh = HighContrastSurfaceHigh,
    border = HighContrastBorder,
    borderStrong = HighContrastText,
    textPrimary = HighContrastText,
    textSecondary = HighContrastText,
    textMuted = HighContrastText,
    accent = HighContrastAccent,
    accentSoft = HighContrastSurfaceHigh,
    green = HighContrastGreen,
    red = HighContrastRed,
    yellow = HighContrastAccent,
    teal = HighContrastGreen,
    orange = HighContrastOrange,
    pink = HighContrastPink,
    isHighContrast = true,
    isDark = true,
)

val LocalCasheroColors = staticCompositionLocalOf { LightExtra }

private val LightScheme = lightColorScheme(
    primary = LightAccent,
    onPrimary = Color.White,
    primaryContainer = LightSurfaceHigh,
    onPrimaryContainer = LightAccentDeep,
    secondary = LightTeal,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCEEEB),
    onSecondaryContainer = LightText,
    tertiary = LightOrange,
    onTertiary = Color.White,
    background = LightBg,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurfaceVariant,
    surfaceContainer = LightSurfaceVariant,
    surfaceContainerHigh = LightSurfaceHigh,
    surfaceContainerHighest = LightBorder,
    outline = LightBorderStrong,
    outlineVariant = LightBorder,
    error = LightRed,
    onError = Color.White,
)

private val DarkScheme = darkColorScheme(
    primary = DarkAccent,
    onPrimary = Color(0xFF0B2214),
    primaryContainer = DarkSurfaceHigh,
    onPrimaryContainer = DarkAccent,
    secondary = DarkTeal,
    onSecondary = Color(0xFF07231E),
    secondaryContainer = Color(0xFF1A332E),
    onSecondaryContainer = DarkText,
    tertiary = DarkOrange,
    onTertiary = Color(0xFF281308),
    background = DarkBg,
    onBackground = DarkText,
    surface = DarkSurface,
    onSurface = DarkText,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = DarkBg,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceVariant,
    surfaceContainerHigh = DarkSurfaceHigh,
    surfaceContainerHighest = DarkBorderStrong,
    outline = DarkBorderStrong,
    outlineVariant = DarkBorder,
    error = DarkRed,
    onError = Color(0xFF2B0D0B),
)

private val HighContrastScheme = darkColorScheme(
    primary = HighContrastAccent,
    onPrimary = Color.Black,
    primaryContainer = HighContrastSurfaceHigh,
    onPrimaryContainer = HighContrastAccent,
    secondary = HighContrastGreen,
    onSecondary = Color.Black,
    background = HighContrastBg,
    onBackground = HighContrastText,
    surface = HighContrastCard,
    onSurface = HighContrastText,
    surfaceVariant = HighContrastSurfaceVariant,
    onSurfaceVariant = HighContrastText,
    surfaceContainerLowest = HighContrastCard,
    surfaceContainerLow = HighContrastCard,
    surfaceContainer = HighContrastSurfaceVariant,
    surfaceContainerHigh = HighContrastSurfaceHigh,
    surfaceContainerHighest = HighContrastSurfaceHigh,
    outline = HighContrastBorder,
    outlineVariant = HighContrastBorder,
    error = HighContrastRed,
    onError = Color.Black,
)

val CasheroShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun CasheroTheme(
    darkTheme: Boolean,
    highContrast: Boolean = false,
    textScale: Float = 1f,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        highContrast -> HighContrastScheme
        darkTheme -> DarkScheme
        else -> LightScheme
    }
    val extraColors = when {
        highContrast -> HighContrastExtra
        darkTheme -> DarkExtra
        else -> LightExtra
    }
    val typography = casheroTypography(textScale.coerceIn(0.80f, 1.50f))

    CompositionLocalProvider(LocalCasheroColors provides extraColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = CasheroShapes,
            content = content,
        )
    }
}

object CasheroTheme {
    val colors: CasheroExtraColors
        @Composable get() = LocalCasheroColors.current
}
