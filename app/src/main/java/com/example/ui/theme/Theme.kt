package com.example.ui.theme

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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

enum class AppThemeMode {
    LIGHT,
    DARK,
    SYSTEM,
    SEPIA
}

enum class DarkThemeStyle {
    UPSC_HERITAGE,
    CIVIL_NIGHT,
    MODERN_GRADIENT,
    GREEN_MINT,
    OFFWHITE_LAVENDER,
    INDIGO_NIGHT,
    OBSIDIAN_AMOLED,
    SEPIA_READING,
    FUTURISTIC, // Holographic 3D Neon — 3D task-board driven look
    SCI_FI // Sci-fi HUD — black void, plasma teal, amber warnings, angled panels
}

/** Active dark style — lets shared components (cards, 3D screens) adapt their look. */
val LocalDarkThemeStyle = staticCompositionLocalOf { DarkThemeStyle.UPSC_HERITAGE }

fun DarkThemeStyle.isDarkTheme(): Boolean = when (this) {
    DarkThemeStyle.CIVIL_NIGHT,
    DarkThemeStyle.INDIGO_NIGHT,
    DarkThemeStyle.OBSIDIAN_AMOLED,
    DarkThemeStyle.FUTURISTIC,
    DarkThemeStyle.SCI_FI -> true
    else -> false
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
    val textMuted: Color,
    val heroGradientStart: Color,
    val heroGradientEnd: Color
)

val LocalUpscColors = staticCompositionLocalOf {
    UpscExtendedColors(
        cardSurface = LightCard,
        cardElevated = LightCardTint,
        cardBorder = LightBorder,
        primaryPurple = PrimaryBlue,
        brightViolet = PrimaryBlue,
        lavenderAccent = PrimaryBlue,
        lavenderCardBg = LightCardTint,
        lavenderCardHeading = PrimaryBlue,
        lavenderCardSubtitle = LightTextSecondary,
        gold = StreakAmber,
        emerald = SuccessCyan,
        coral = ErrorRed,
        cyan = PrimaryBlue,
        pink = IconPink,
        textMuted = LightTextSecondary,
        heroGradientStart = Color(0xFF122E70),
        heroGradientEnd = Color(0xFF0A45C9)
    )
}

// 0A. UPSC Heritage (LBSNAA Ivory Paper + Ashoka Navy + Antique Brass Gold)
private val UpscHeritageColorScheme = lightColorScheme(
    primary = UpscAshokaNavy,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE7ECF4),
    onPrimaryContainer = UpscAshokaNavy,
    secondary = UpscLbsnaaTeal,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3F2EF),
    onSecondaryContainer = Color(0xFF0A4B45),
    tertiary = UpscAntiqueGold,
    onTertiary = Color.White,
    background = UpscIvoryBg,
    onBackground = UpscWarmInk,
    surface = UpscPaperCard,
    onSurface = UpscWarmInk,
    surfaceVariant = UpscParchmentElevated,
    onSurfaceVariant = UpscMutedInk,
    outline = UpscParchmentBorder,
    outlineVariant = Color(0xFFECE4D2),
    error = UpscMaroonAlert,
    onError = Color.White
)

// 0B. Civil Services Night (Deep Midnight Navy + Brass Gold + Teal)
private val CivilNightColorScheme = darkColorScheme(
    primary = CivilNightGold,
    onPrimary = Color(0xFF0E1726),
    primaryContainer = Color(0xFF283A5A),
    onPrimaryContainer = CivilNightIvory,
    secondary = CivilNightTeal,
    onSecondary = Color(0xFF06231F),
    secondaryContainer = Color(0xFF173A3C),
    onSecondaryContainer = Color(0xFFCCF2EC),
    tertiary = Color(0xFFE2B857),
    onTertiary = Color(0xFF101827),
    background = CivilNightBg,
    onBackground = CivilNightIvory,
    surface = CivilNightCard,
    onSurface = CivilNightIvory,
    surfaceVariant = CivilNightElevated,
    onSurfaceVariant = CivilNightMuted,
    outline = CivilNightBorder,
    outlineVariant = Color(0xFF213250),
    error = Color(0xFFEF6C60),
    onError = Color(0xFF1A0806)
)

// 1. Modern Gradient Light (Reference Screenshot Style)
private val ModernGradientColorScheme = lightColorScheme(
    primary = PrimaryBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC7F1FF),
    onPrimaryContainer = PrimaryBlue,
    secondary = SuccessCyan,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEBF8FF),
    onSecondaryContainer = Color(0xFF0369A1),
    background = Color(0xFFF1F6FD),
    onBackground = LightTextPrimary,
    surface = LightCard,
    onSurface = LightTextPrimary,
    surfaceVariant = LightCardTint,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    outlineVariant = Color(0xFFE2EBF5),
    error = ErrorRed,
    onError = Color.White
)

// 2. Green & Mint (Fresh Academic Light)
private val GreenMintColorScheme = lightColorScheme(
    primary = Color(0xFF078A5B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD8F3E5),
    onPrimaryContainer = Color(0xFF0D2E21),
    secondary = Color(0xFFD8F3E5),
    onSecondary = Color(0xFF0D2E21),
    secondaryContainer = Color(0xFFE8F8F0),
    onSecondaryContainer = Color(0xFF0D2E21),
    background = Color(0xFFEDF7F2),
    onBackground = Color(0xFF0D2E21),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0D2E21),
    surfaceVariant = Color(0xFFF5FBF7),
    onSurfaceVariant = Color(0xFF4A6B5D),
    outline = Color(0xFFC5DFD0),
    outlineVariant = Color(0xFFD8E9DF),
    error = Color(0xFFEF4444),
    onError = Color.White
)

// 3. Off-White Lavender (Pastel Minimal Light)
private val OffWhiteLavenderColorScheme = lightColorScheme(
    primary = Color(0xFF7438D1),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE8FA),
    onPrimaryContainer = Color(0xFF1F1A3A),
    secondary = Color(0xFF8B5CF6),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF4EFFC),
    onSecondaryContainer = Color(0xFF1F1A3A),
    background = Color(0xFFF5F6FA),
    onBackground = Color(0xFF1F1A3A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1F1A3A),
    surfaceVariant = Color(0xFFFAFAFD),
    onSurfaceVariant = Color(0xFF6B638A),
    outline = Color(0xFFE2DCF2),
    outlineVariant = Color(0xFFEBE6F7),
    error = Color(0xFFEF4444),
    onError = Color.White
)

// 4. Indigo Night (Royal Deep Purple Dark)
private val IndigoNightColorScheme = darkColorScheme(
    primary = Color(0xFF9255F5),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF7438D1),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFFB58AFF),
    onSecondary = Color(0xFF271746),
    secondaryContainer = Color(0xFF43266F),
    onSecondaryContainer = Color(0xFFD5C6EE),
    background = Color(0xFF271746),
    onBackground = Color.White,
    surface = Color(0xFF38245F),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF43266F),
    onSurfaceVariant = Color(0xFFD5C6EE),
    outline = Color(0xFF7043A5),
    outlineVariant = Color(0xFF563284),
    error = Color(0xFFEF4444),
    onError = Color.White
)

// 5. Obsidian AMOLED (Deep True Black Dark)
private val ObsidianColorScheme = darkColorScheme(
    primary = Color(0xFF9255F5),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF7438D1),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFFB58AFF),
    onSecondary = Color(0xFF140B26),
    secondaryContainer = Color(0xFF33205C),
    onSecondaryContainer = Color(0xFFD5C6EE),
    background = Color(0xFF140B26),
    onBackground = Color.White,
    surface = Color(0xFF271847),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF33205C),
    onSurfaceVariant = Color(0xFFD5C6EE),
    outline = Color(0xFF7043A5),
    outlineVariant = Color(0xFF563284),
    error = Color(0xFFEF4444),
    onError = Color.White
)

// 6. Sepia Reading (Comfortable Warm Paper)
private val SepiaColorScheme = lightColorScheme(
    primary = Color(0xFF9C4221),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF6E0B5),
    onPrimaryContainer = Color(0xFF5C4033),
    secondary = Color(0xFF7A5C4A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEAD8B1),
    onSecondaryContainer = Color(0xFF422F24),
    background = SepiaBg,
    onBackground = SepiaTextPrimary,
    surface = SepiaCard,
    onSurface = SepiaTextPrimary,
    surfaceVariant = SepiaCardElevated,
    onSurfaceVariant = SepiaTextSecondary,
    outline = SepiaBorder,
    outlineVariant = Color(0xFFDDD0B5),
    error = Color(0xFFB91C1C),
    onError = Color.White
)

// 8. SCI-FI HUD (black void, plasma teal primary, amber warning accents, scan-line cyan)
private val SciFiColorScheme = darkColorScheme(
    primary = Color(0xFF00F5C4),
    onPrimary = Color(0xFF00120D),
    primaryContainer = Color(0xFF0A2B2A),
    onPrimaryContainer = Color(0xFFB8FFF0),
    secondary = Color(0xFFFFB020),
    onSecondary = Color(0xFF1A1000),
    secondaryContainer = Color(0xFF2A1D05),
    onSecondaryContainer = Color(0xFFFFE3A3),
    tertiary = Color(0xFFB388FF),
    onTertiary = Color(0xFF12002B),
    // Translucent so the SciFiAppBackground grid and glows show through every screen.
    background = Color(0xD203070E),
    onBackground = Color(0xFFD8FFF4),
    surface = Color(0xFF08111F),
    onSurface = Color(0xFFE3FFF7),
    surfaceVariant = Color(0xFF0C1A2E),
    onSurfaceVariant = Color(0xFF7FB8C9),
    outline = Color(0xFF1F5C5A),
    outlineVariant = Color(0xFF123636),
    error = Color(0xFFFF4D6D),
    onError = Color(0xFF1A0008)
)

// 7. FUTURISTIC (Holographic 3D Neon — deep space + cyan/violet glow)
private val FuturisticColorScheme = darkColorScheme(
    primary = Color(0xFF22D3EE),
    onPrimary = Color(0xFF00131A),
    primaryContainer = Color(0xFF0E2A38),
    onPrimaryContainer = Color(0xFFBFF3FF),
    secondary = Color(0xFF818CF8),
    onSecondary = Color(0xFF0B0E24),
    secondaryContainer = Color(0xFF1A1F45),
    onSecondaryContainer = Color(0xFFD6DBFF),
    background = Color(0xFF05070F),
    onBackground = Color(0xFFE8F2FF),
    surface = Color(0xFF0B1020),
    onSurface = Color(0xFFEAF4FF),
    surfaceVariant = Color(0xFF111A31),
    onSurfaceVariant = Color(0xFF9FB6DA),
    outline = Color(0xFF2C4A7A),
    outlineVariant = Color(0xFF1B2C4D),
    error = Color(0xFFFF5C7A),
    onError = Color(0xFF1A0008)
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MyUpscJourneyTheme(
    themeStyle: DarkThemeStyle = DarkThemeStyle.UPSC_HERITAGE,
    fontScale: Float = 1.0f,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeStyle) {
        DarkThemeStyle.UPSC_HERITAGE -> UpscHeritageColorScheme
        DarkThemeStyle.CIVIL_NIGHT -> CivilNightColorScheme
        DarkThemeStyle.MODERN_GRADIENT -> ModernGradientColorScheme
        DarkThemeStyle.GREEN_MINT -> GreenMintColorScheme
        DarkThemeStyle.OFFWHITE_LAVENDER -> OffWhiteLavenderColorScheme
        DarkThemeStyle.INDIGO_NIGHT -> IndigoNightColorScheme
        DarkThemeStyle.OBSIDIAN_AMOLED -> ObsidianColorScheme
        DarkThemeStyle.SEPIA_READING -> SepiaColorScheme
        DarkThemeStyle.FUTURISTIC -> FuturisticColorScheme
        DarkThemeStyle.SCI_FI -> SciFiColorScheme
    }

    val extended = when (themeStyle) {
        DarkThemeStyle.UPSC_HERITAGE -> UpscExtendedColors(
            cardSurface = UpscPaperCard,
            cardElevated = UpscParchmentElevated,
            cardBorder = UpscParchmentBorder,
            primaryPurple = UpscAshokaNavy,
            brightViolet = UpscRoyalNavy,
            lavenderAccent = UpscAntiqueGold,
            lavenderCardBg = Color(0xFFF3EEE0),
            lavenderCardHeading = UpscAshokaNavy,
            lavenderCardSubtitle = UpscMutedInk,
            gold = UpscAntiqueGold,
            emerald = UpscLbsnaaTeal,
            coral = UpscMaroonAlert,
            cyan = UpscLbsnaaTeal,
            pink = Color(0xFF9E425D),
            textMuted = UpscMutedInk,
            heroGradientStart = Color(0xFF0E1F38),
            heroGradientEnd = Color(0xFF1F3B63)
        )
        DarkThemeStyle.CIVIL_NIGHT -> UpscExtendedColors(
            cardSurface = CivilNightCard,
            cardElevated = CivilNightElevated,
            cardBorder = CivilNightBorder,
            primaryPurple = CivilNightGold,
            brightViolet = Color(0xFFE5BA56),
            lavenderAccent = CivilNightTeal,
            lavenderCardBg = Color(0xFF172742),
            lavenderCardHeading = CivilNightIvory,
            lavenderCardSubtitle = CivilNightMuted,
            gold = CivilNightGold,
            emerald = CivilNightTeal,
            coral = Color(0xFFEF6C60),
            cyan = CivilNightTeal,
            pink = Color(0xFFE2859B),
            textMuted = CivilNightMuted,
            heroGradientStart = Color(0xFF172B4D),
            heroGradientEnd = Color(0xFF0F3D3E)
        )
        DarkThemeStyle.MODERN_GRADIENT -> UpscExtendedColors(
            cardSurface = LightCard,
            cardElevated = LightCardTint,
            cardBorder = LightBorder,
            primaryPurple = PrimaryBlue,
            brightViolet = PrimaryBlue,
            lavenderAccent = PrimaryBlue,
            lavenderCardBg = LightCardTint,
            lavenderCardHeading = PrimaryBlue,
            lavenderCardSubtitle = LightTextSecondary,
            gold = StreakAmber,
            emerald = SuccessCyan,
            coral = ErrorRed,
            cyan = PrimaryBlue,
            pink = IconPink,
            textMuted = LightTextSecondary,
            heroGradientStart = Color(0xFF122E70),
            heroGradientEnd = Color(0xFF0A45C9)
        )
        DarkThemeStyle.GREEN_MINT -> UpscExtendedColors(
            cardSurface = Color(0xFFFFFFFF),
            cardElevated = Color(0xFFF5FBF7),
            cardBorder = Color(0xFFC5DFD0),
            primaryPurple = Color(0xFF078A5B),
            brightViolet = Color(0xFF078A5B),
            lavenderAccent = Color(0xFF078A5B),
            lavenderCardBg = Color(0xFFD8F3E5),
            lavenderCardHeading = Color(0xFF0D2E21),
            lavenderCardSubtitle = Color(0xFF4A6B5D),
            gold = Color(0xFFF5D85B),
            emerald = Color(0xFF078A5B),
            coral = Color(0xFFEF4444),
            cyan = Color(0xFF078A5B),
            pink = Color(0xFF078A5B),
            textMuted = Color(0xFF4A6B5D),
            heroGradientStart = Color(0xFF0B4633),
            heroGradientEnd = Color(0xFF078A5B)
        )
        DarkThemeStyle.OFFWHITE_LAVENDER -> UpscExtendedColors(
            cardSurface = Color(0xFFFFFFFF),
            cardElevated = Color(0xFFFAFAFD),
            cardBorder = Color(0xFFE2DCF2),
            primaryPurple = Color(0xFF7438D1),
            brightViolet = Color(0xFF8B5CF6),
            lavenderAccent = Color(0xFF7438D1),
            lavenderCardBg = Color(0xFFF4EFFC),
            lavenderCardHeading = Color(0xFF1F1A3A),
            lavenderCardSubtitle = Color(0xFF6B638A),
            gold = Color(0xFFD97706),
            emerald = Color(0xFF10B981),
            coral = Color(0xFFEF4444),
            cyan = Color(0xFF0284C7),
            pink = Color(0xFFE11D48),
            textMuted = Color(0xFF9A91BA),
            heroGradientStart = Color(0xFF5B3BA1),
            heroGradientEnd = Color(0xFF381F6D)
        )
        DarkThemeStyle.INDIGO_NIGHT -> UpscExtendedColors(
            cardSurface = Color(0xFF38245F),
            cardElevated = Color(0xFF43266F),
            cardBorder = Color(0xFF7043A5),
            primaryPurple = Color(0xFF7438D1),
            brightViolet = Color(0xFF9255F5),
            lavenderAccent = Color(0xFFB58AFF),
            lavenderCardBg = Color(0xFF3D256B),
            lavenderCardHeading = Color.White,
            lavenderCardSubtitle = Color(0xFFD5C6EE),
            gold = Color(0xFFF5A623),
            emerald = Color(0xFF10B981),
            coral = Color(0xFFEF4444),
            cyan = Color(0xFF38BDF8),
            pink = Color(0xFFE84B70),
            textMuted = Color(0xFFA994C8),
            heroGradientStart = Color(0xFF4F2B8C),
            heroGradientEnd = Color(0xFF301B57)
        )
        DarkThemeStyle.OBSIDIAN_AMOLED -> UpscExtendedColors(
            cardSurface = Color(0xFF271847),
            cardElevated = Color(0xFF33205C),
            cardBorder = Color(0xFF7043A5),
            primaryPurple = Color(0xFF7438D1),
            brightViolet = Color(0xFF9255F5),
            lavenderAccent = Color(0xFFB58AFF),
            lavenderCardBg = Color(0xFF33205C),
            lavenderCardHeading = Color.White,
            lavenderCardSubtitle = Color(0xFFD5C6EE),
            gold = Color(0xFFF5A623),
            emerald = Color(0xFF10B981),
            coral = Color(0xFFEF4444),
            cyan = Color(0xFF38BDF8),
            pink = Color(0xFFE84B70),
            textMuted = Color(0xFFA994C8),
            heroGradientStart = Color(0xFF3D1F6E),
            heroGradientEnd = Color(0xFF1B0E33)
        )
        DarkThemeStyle.SEPIA_READING -> UpscExtendedColors(
            cardSurface = SepiaCard,
            cardElevated = SepiaCardElevated,
            cardBorder = SepiaBorder,
            primaryPurple = Color(0xFF9C4221),
            brightViolet = Color(0xFF9C4221),
            lavenderAccent = Color(0xFF9C4221),
            lavenderCardBg = Color(0xFFEAD8B1),
            lavenderCardHeading = SepiaTextPrimary,
            lavenderCardSubtitle = SepiaTextSecondary,
            gold = Color(0xFFB45309),
            emerald = Color(0xFF2B7A4B),
            coral = Color(0xFFB91C1C),
            cyan = Color(0xFF0E7490),
            pink = Color(0xFFBE185D),
            textMuted = SepiaTextSecondary,
            heroGradientStart = Color(0xFF5C2D12),
            heroGradientEnd = Color(0xFF8B4513)
        )
        DarkThemeStyle.SCI_FI -> UpscExtendedColors(
            cardSurface = Color(0xFF0A1626),
            cardElevated = Color(0xFF0E1E33),
            cardBorder = Color(0xFF164E4A),
            primaryPurple = Color(0xFF00B3A4),
            brightViolet = Color(0xFFB388FF),
            lavenderAccent = Color(0xFF00F5C4),
            lavenderCardBg = Color(0xFF0B1C2E),
            lavenderCardHeading = Color(0xFFE3FFF7),
            lavenderCardSubtitle = Color(0xFF7FB8C9),
            gold = Color(0xFFFFB020),
            emerald = Color(0xFF39FF88),
            coral = Color(0xFFFF4D6D),
            cyan = Color(0xFF00E5FF),
            pink = Color(0xFFFF5FD2),
            textMuted = Color(0xFF7FA5B5),
            heroGradientStart = Color(0xFF021A1A),
            heroGradientEnd = Color(0xFF06203A)
        )
        DarkThemeStyle.FUTURISTIC -> UpscExtendedColors(
            cardSurface = Color(0xFF0B1226),
            cardElevated = Color(0xFF101A34),
            cardBorder = Color(0xFF1E3A66),
            primaryPurple = Color(0xFF7C6CFF),
            brightViolet = Color(0xFFB58AFF),
            lavenderAccent = Color(0xFF22D3EE),
            lavenderCardBg = Color(0xFF0E1730),
            lavenderCardHeading = Color(0xFFEAF4FF),
            lavenderCardSubtitle = Color(0xFF93A9D6),
            gold = Color(0xFFFFD166),
            emerald = Color(0xFF2DD4A7),
            coral = Color(0xFFFF6B8A),
            cyan = Color(0xFF38E1FF),
            pink = Color(0xFFFF7AE0),
            textMuted = Color(0xFF8FA3C8),
            heroGradientStart = Color(0xFF0A1030),
            heroGradientEnd = Color(0xFF001A2E)
        )
    }

    val currentDensity = LocalDensity.current
    val scaledDensity = Density(
        density = currentDensity.density,
        fontScale = (currentDensity.fontScale * fontScale.coerceIn(0.85f, 1.4f))
    )

    CompositionLocalProvider(
        LocalUpscColors provides extended,
        LocalDarkThemeStyle provides themeStyle,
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
