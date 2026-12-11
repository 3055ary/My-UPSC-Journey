package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class DarkThemeStyle {
    INDIGO_NIGHT,
    OBSIDIAN_AMOLED
}

@Immutable
data class UpscExtendedColors(
    val cardSurface: Color,
    val cardElevated: Color,
    val cardBorder: Color,
    val gold: Color,
    val emerald: Color,
    val coral: Color,
    val cyan: Color,
    val pink: Color,
    val textMuted: Color
)

val LocalUpscColors = staticCompositionLocalOf {
    UpscExtendedColors(
        cardSurface = CardDarkViolet,
        cardElevated = CardDarkVioletElevated,
        cardBorder = BorderViolet,
        gold = AccentGold,
        emerald = AccentEmerald,
        coral = AccentCoral,
        cyan = AccentCyan,
        pink = AccentPink,
        textMuted = TextMuted
    )
}

private val IndigoNightColorScheme = darkColorScheme(
    primary = AccentViolet,
    onPrimary = TextPrimary,
    primaryContainer = CardDarkVioletElevated,
    onPrimaryContainer = AccentLavender,
    secondary = AccentGold,
    onSecondary = BgDeepNight,
    secondaryContainer = TileAmberDark,
    onSecondaryContainer = AccentAmber,
    tertiary = AccentEmerald,
    onTertiary = BgDeepNight,
    tertiaryContainer = TileGreenDark,
    onTertiaryContainer = AccentEmerald,
    background = BgDeepNight,
    onBackground = TextPrimary,
    surface = BgIndigoSurface,
    onSurface = TextPrimary,
    surfaceVariant = CardDarkViolet,
    onSurfaceVariant = TextSecondary,
    outline = BorderViolet,
    outlineVariant = BorderSubtle,
    error = AccentCoral,
    onError = TextPrimary,
    errorContainer = Color(0xFF3E1824),
    onErrorContainer = Color(0xFFFFB4AB)
)

private val ObsidianColorScheme = darkColorScheme(
    primary = AccentViolet,
    onPrimary = TextPrimary,
    primaryContainer = CardObsidianElevated,
    onPrimaryContainer = AccentLavender,
    secondary = AccentGold,
    onSecondary = BgObsidian,
    secondaryContainer = TileAmberDark,
    onSecondaryContainer = AccentAmber,
    tertiary = AccentEmerald,
    onTertiary = BgObsidian,
    tertiaryContainer = TileGreenDark,
    onTertiaryContainer = AccentEmerald,
    background = BgObsidian,
    onBackground = TextPrimary,
    surface = BgObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = CardObsidian,
    onSurfaceVariant = TextSecondary,
    outline = BorderSubtle,
    outlineVariant = Color(0xFF282040),
    error = AccentCoral,
    onError = TextPrimary,
    errorContainer = Color(0xFF3A1520),
    onErrorContainer = Color(0xFFFFB4AB)
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MyUpscJourneyTheme(
    themeStyle: DarkThemeStyle = DarkThemeStyle.INDIGO_NIGHT,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeStyle) {
        DarkThemeStyle.INDIGO_NIGHT -> IndigoNightColorScheme
        DarkThemeStyle.OBSIDIAN_AMOLED -> ObsidianColorScheme
    }
    val extended = when (themeStyle) {
        DarkThemeStyle.INDIGO_NIGHT -> UpscExtendedColors(
            cardSurface = CardDarkViolet,
            cardElevated = CardDarkVioletElevated,
            cardBorder = BorderViolet,
            gold = AccentGold,
            emerald = AccentEmerald,
            coral = AccentCoral,
            cyan = AccentCyan,
            pink = AccentPink,
            textMuted = TextMuted
        )
        DarkThemeStyle.OBSIDIAN_AMOLED -> UpscExtendedColors(
            cardSurface = CardObsidian,
            cardElevated = CardObsidianElevated,
            cardBorder = BorderSubtle,
            gold = AccentGold,
            emerald = AccentEmerald,
            coral = AccentCoral,
            cyan = AccentCyan,
            pink = AccentPink,
            textMuted = TextMuted
        )
    }

    CompositionLocalProvider(LocalUpscColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
