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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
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
    val primaryPurple: Color,
    val brightViolet: Color,
    val lavenderAccent: Color,
    val lavenderCardBg: Color,
    val lavenderCardHeading: Color,
    val lavenderCardSubtitle: Color,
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
        primaryPurple = PrimaryPurple,
        brightViolet = AccentViolet,
        lavenderAccent = AccentLavender,
        lavenderCardBg = LavenderCardBg,
        lavenderCardHeading = LavenderCardHeading,
        lavenderCardSubtitle = LavenderCardSubtitle,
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
    primaryContainer = PrimaryPurple,
    onPrimaryContainer = TextPrimary,
    secondary = AccentLavender,
    onSecondary = BgDeepNight,
    secondaryContainer = CardDarkVioletElevated,
    onSecondaryContainer = TextSecondary,
    tertiary = AccentEmerald,
    onTertiary = BgDeepNight,
    tertiaryContainer = TileGreenDark,
    onTertiaryContainer = AccentEmerald,
    background = BgDeepNight,
    onBackground = TextPrimary,
    surface = CardDarkViolet,
    onSurface = TextPrimary,
    surfaceVariant = CardDarkVioletElevated,
    onSurfaceVariant = TextSecondary,
    outline = BorderViolet,
    outlineVariant = BorderSubtle,
    error = AccentCoral,
    onError = TextPrimary,
    errorContainer = Color(0xFF4A192C),
    onErrorContainer = Color(0xFFFFB4AB)
)

private val ObsidianColorScheme = darkColorScheme(
    primary = AccentViolet,
    onPrimary = TextPrimary,
    primaryContainer = PrimaryPurple,
    onPrimaryContainer = TextPrimary,
    secondary = AccentLavender,
    onSecondary = BgObsidian,
    secondaryContainer = CardObsidianElevated,
    onSecondaryContainer = TextSecondary,
    tertiary = AccentEmerald,
    onTertiary = BgObsidian,
    tertiaryContainer = TileGreenDark,
    onTertiaryContainer = AccentEmerald,
    background = BgObsidian,
    onBackground = TextPrimary,
    surface = CardObsidian,
    onSurface = TextPrimary,
    surfaceVariant = CardObsidianElevated,
    onSurfaceVariant = TextSecondary,
    outline = BorderViolet,
    outlineVariant = BorderSubtle,
    error = AccentCoral,
    onError = TextPrimary,
    errorContainer = Color(0xFF431727),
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
    fontScale: Float = 1.0f,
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
            primaryPurple = PrimaryPurple,
            brightViolet = AccentViolet,
            lavenderAccent = AccentLavender,
            lavenderCardBg = LavenderCardBg,
            lavenderCardHeading = LavenderCardHeading,
            lavenderCardSubtitle = LavenderCardSubtitle,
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
            cardBorder = BorderViolet,
            primaryPurple = PrimaryPurple,
            brightViolet = AccentViolet,
            lavenderAccent = AccentLavender,
            lavenderCardBg = LavenderCardBg,
            lavenderCardHeading = LavenderCardHeading,
            lavenderCardSubtitle = LavenderCardSubtitle,
            gold = AccentGold,
            emerald = AccentEmerald,
            coral = AccentCoral,
            cyan = AccentCyan,
            pink = AccentPink,
            textMuted = TextMuted
        )
    }

    val currentDensity = LocalDensity.current
    val scaledDensity = Density(
        density = currentDensity.density,
        fontScale = (currentDensity.fontScale * fontScale.coerceIn(0.85f, 1.3f))
    )

    CompositionLocalProvider(
        LocalUpscColors provides extended,
        LocalDensity provides scaledDensity
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
