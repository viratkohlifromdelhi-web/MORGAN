package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.R
import com.example.data.AccentMode
import com.example.data.AccentPalette
import com.example.data.AppearanceStudioPrefs
import com.example.data.HeaderArtworkModes
import com.example.data.MorganChatTheme
import com.example.data.SurfaceStyle
import com.example.data.ThemeMode
import com.example.data.ThemeSettings

val MorganShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

/**
 * Sharper industrial wireframe shapes used across Morgan when Nothing OS theme is active.
 */
val NothingShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

val NothingSignalRed = Color(0xFFD71921)

/**
 * Curated semantic design tokens for Morgan's palettes:
 * - Global App Themes: White Nothing OS (`NOTHING_LIGHT`, Default), Nothing OS Dark, Ran, Oat Paper & Cinematic themes
 * - Chat-Window-Only Theme: defaults to White Nothing OS (`NOTHING_LIGHT`) synced with global theme
 */
@Immutable
data class MorganColors(
    val isDark: Boolean,
    val isMidnightCarnival: Boolean = false,
    val canvas: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceSubtle: Color,
    val primary: Color,
    val primaryContainer: Color,
    val onPrimary: Color,
    val secondary: Color,
    val secondaryContainer: Color,
    val accentGold: Color,
    val danger: Color,
    val dangerContainer: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val hairline: Color,
    val success: Color = secondary,
    val isDoomsday: Boolean = false,
    val isNothing: Boolean = false,
    val focus: Color = accentGold,
    val themeMode: ThemeMode = ThemeMode.NOTHING_LIGHT
) {
    val gold: Color get() = accentGold
    val isCinematicTheme: Boolean get() = isDoomsday || themeMode.isCinematic
}

val EspressoDarkMorganColors = MorganColors(
    isDark = true,
    isMidnightCarnival = false,
    canvas = EspressoCanvas,
    surface = EspressoSurface,
    surfaceElevated = EspressoSurfaceElevated,
    surfaceSubtle = EspressoSurfaceSubtle,
    primary = EspressoPrimary,
    primaryContainer = EspressoPrimaryContainer,
    onPrimary = EspressoOnPrimary,
    secondary = EspressoSecondary,
    secondaryContainer = EspressoSecondaryContainer,
    accentGold = EspressoAccentGold,
    danger = EspressoDanger,
    dangerContainer = EspressoDangerContainer,
    textPrimary = EspressoTextPrimary,
    textSecondary = EspressoTextSecondary,
    hairline = EspressoHairline,
    success = Color(0xFF98D7B2),
    focus = EspressoFocus
)

val DoomsdayColors = EspressoDarkMorganColors.copy(
    isDoomsday = true,
    themeMode = ThemeMode.DOOMSDAY,
    canvas = Color(0xFF060B09),          // Latverian Slate bg
    surface = Color(0xFF12201B),         // Latverian Slate card
    surfaceElevated = Color(0xFF1B2E27), // Latverian Slate elev
    surfaceSubtle = Color(0xFF0C1512),   // Latverian Slate low
    primary = Color(0xFF47D18C),
    primaryContainer = Color(0xFF0F3826),
    onPrimary = Color(0xFF022013),
    secondary = Color(0xFF7EC7AE),
    secondaryContainer = Color(0xFF1B3A31),
    accentGold = Color(0xFFC2D0CB),
    danger = Color(0xFFFF7A85),
    dangerContainer = Color(0xFF42171D),
    textPrimary = Color(0xFFECF4F1),
    textSecondary = Color(0xFF9FB5AD),
    hairline = Color(0xFF284239),        // Latverian Slate crisp hairline
    success = Color(0xFF6EF0AE),
    focus = Color(0xFF7EC7AE)
)

// Konoha Dusk 7-token surface ladder harmonized with morgan_naruto.jpg
val NarutoColors = EspressoDarkMorganColors.copy(
    themeMode = ThemeMode.NARUTO,
    canvas = Color(0xFF0A0D14),          // Konoha Dusk bg
    surface = Color(0xFF172031),         // Konoha Dusk card
    surfaceElevated = Color(0xFF222F47), // Konoha Dusk elev
    surfaceSubtle = Color(0xFF101622),   // Konoha Dusk low
    primary = Color(0xFFF0823E),         // Balanced Kurama flame orange
    primaryContainer = Color(0xFF401C09),// Warm ember container
    onPrimary = Color(0xFF1F0900),
    secondary = Color(0xFF66A9E0),       // Harmonized Rasengan slate-blue
    secondaryContainer = Color(0xFF102D47),
    accentGold = Color(0xFFFFC15E),      // Village lantern gold
    danger = Color(0xFFFF6B73),
    dangerContainer = Color(0xFF42161E),
    textPrimary = Color(0xFFF7F2EA),     // Soft rice-white
    textSecondary = Color(0xFF9FB0C8),   // Cool mountain mist
    hairline = Color(0xFF34445E),        // Konoha Dusk crisp hairline
    success = Color(0xFF5EEAD4),
    focus = Color(0xFF66A9E0)
)

val DuneColors = EspressoDarkMorganColors.copy(
    themeMode = ThemeMode.DUNE,
    canvas = Color(0xFF0E0A06),
    surface = Color(0xFF1D150D),
    surfaceElevated = Color(0xFF2C2014),
    surfaceSubtle = Color(0xFF140F0A),
    primary = Color(0xFFE69838),
    primaryContainer = Color(0xFF4A2C0A),
    onPrimary = Color(0xFF211202),
    secondary = Color(0xFF5E8FA8),       // Desert-slate Fremen blue
    secondaryContainer = Color(0xFF142A36),
    accentGold = Color(0xFFF3C87B),
    danger = Color(0xFFFF8370),
    dangerContainer = Color(0xFF461B15),
    textPrimary = Color(0xFFF9F0E2),
    textSecondary = Color(0xFFC4B096),
    hairline = Color(0xFF3E2F1E),
    success = Color(0xFF78C99B),
    focus = Color(0xFF5E8FA8)
)

val LotrColors = EspressoDarkMorganColors.copy(
    themeMode = ThemeMode.LOTR,
    canvas = Color(0xFF070E0A),
    surface = Color(0xFF132019),
    surfaceElevated = Color(0xFF1E3127),
    surfaceSubtle = Color(0xFF0C1611),
    primary = Color(0xFFE9BE52),
    primaryContainer = Color(0xFF43330A),
    onPrimary = Color(0xFF211702),
    secondary = Color(0xFF74CF99),
    secondaryContainer = Color(0xFF143624),
    accentGold = Color(0xFFCAD7E6),
    danger = Color(0xFFFF7A6B),
    dangerContainer = Color(0xFF461915),
    textPrimary = Color(0xFFF5F2E6),
    textSecondary = Color(0xFFAEC0B4),
    hairline = Color(0xFF2E4638),
    success = Color(0xFF7FD9A2),
    focus = Color(0xFFF6D778)
)

val InceptionColors = EspressoDarkMorganColors.copy(
    themeMode = ThemeMode.INCEPTION,
    canvas = Color(0xFF070D14),
    surface = Color(0xFF132030),
    surfaceElevated = Color(0xFF1D2F45),
    surfaceSubtle = Color(0xFF0C1520),
    primary = Color(0xFF6CAEF5),
    primaryContainer = Color(0xFF133152),
    onPrimary = Color(0xFF051629),
    secondary = Color(0xFFDDB45A),
    secondaryContainer = Color(0xFF3A2D10),
    accentGold = Color(0xFFDDB45A),
    danger = Color(0xFFFF7D88),
    dangerContainer = Color(0xFF471822),
    textPrimary = Color(0xFFEEF4FC),
    textSecondary = Color(0xFF9CB2CA),
    hairline = Color(0xFF2D4561),
    success = Color(0xFF6CD9B4),
    focus = Color(0xFF9FCCFF)
)

val NothingColors = MorganColors(
    isDark = true,
    isMidnightCarnival = false,
    isNothing = true,
    canvas = NothingDarkTokens.bgBase,
    surface = NothingDarkTokens.surfaceCard,
    surfaceElevated = NothingDarkTokens.surfaceElevated,
    surfaceSubtle = NothingDarkTokens.surfaceLow,
    primary = NothingDarkTokens.inkPrimary,
    primaryContainer = NothingDarkTokens.surfaceElevated,
    onPrimary = NothingDarkTokens.bgBase,
    secondary = NothingDarkTokens.nothingRed,
    secondaryContainer = NothingDarkTokens.nothingRedDim,
    accentGold = NothingDarkTokens.nothingRedText,
    danger = NothingDarkTokens.nothingRed,
    dangerContainer = Color(0xFF330A08),
    textPrimary = NothingDarkTokens.inkPrimary,
    textSecondary = NothingDarkTokens.inkSecondary,
    hairline = NothingDarkTokens.hairline,
    success = NothingDarkTokens.monoSuccess,
    focus = NothingDarkTokens.nothingRedText,
    themeMode = ThemeMode.NOTHING
)

val NothingLightColors = MorganColors(
    isDark = false,
    isMidnightCarnival = false,
    isNothing = true,
    canvas = NothingLightTokens.bgBase,
    surface = NothingLightTokens.surfaceCard,
    // Keep borderless tonal pills/chips/cards visibly distinct against #FFFFFF surface cards.
    surfaceElevated = NothingLightTokens.surfaceLow,
    surfaceSubtle = NothingLightTokens.surfaceLow,
    primary = NothingLightTokens.inkPrimary,
    primaryContainer = NothingLightTokens.surfaceLow,
    onPrimary = NothingLightTokens.surfaceCard,
    secondary = NothingLightTokens.nothingRed,
    secondaryContainer = NothingLightTokens.nothingRedDim,
    accentGold = NothingLightTokens.nothingRedText,
    danger = NothingLightTokens.nothingRed,
    dangerContainer = Color(0xFFFCE4E5),
    textPrimary = NothingLightTokens.inkPrimary,
    textSecondary = NothingLightTokens.inkSecondary,
    hairline = NothingLightTokens.hairline,
    success = NothingLightTokens.monoSuccess,
    focus = NothingLightTokens.nothingRedText,
    themeMode = ThemeMode.NOTHING_LIGHT
)

fun morganColorsForMode(mode: ThemeMode): MorganColors = when (mode) {
    ThemeMode.ESPRESSO_DARK -> EspressoDarkMorganColors
    ThemeMode.DOOMSDAY -> DoomsdayColors
    ThemeMode.NARUTO -> NarutoColors
    ThemeMode.DUNE -> DuneColors
    ThemeMode.LOTR -> LotrColors
    ThemeMode.INCEPTION -> InceptionColors
    ThemeMode.NOTHING -> NothingColors
    ThemeMode.NOTHING_LIGHT -> NothingLightColors
    ThemeMode.OAT_LIGHT -> OatLightMorganColors
}

@Immutable
data class ProfileThemeSignature(
    val mode: ThemeMode,
    val label: String,
    val accentColor: Color,
    val secondaryColor: Color,
    val headerDrawableRes: Int?
)

/**
 * Subtle, non-overriding App Theme signature shown on a user's profile hero for other viewers.
 * Uses existing header art only — no new drawable assets.
 */
fun profileAccentForTheme(mode: ThemeMode): ProfileThemeSignature = when (mode) {
    ThemeMode.ESPRESSO_DARK -> ProfileThemeSignature(
        mode = mode,
        label = "Ran",
        accentColor = Color(0xFFF2734E),
        secondaryColor = Color(0xFFEBC16E),
        headerDrawableRes = null
    )
    ThemeMode.DOOMSDAY -> ProfileThemeSignature(
        mode = mode,
        label = "Doomsday",
        accentColor = Color(0xFF47D18C),
        secondaryColor = Color(0xFF7EC7AE),
        headerDrawableRes = R.drawable.morgan_doomsday
    )
    ThemeMode.NARUTO -> ProfileThemeSignature(
        mode = mode,
        label = "Naruto",
        accentColor = Color(0xFFF0823E),
        secondaryColor = Color(0xFF66A9E0),
        headerDrawableRes = R.drawable.morgan_naruto
    )
    ThemeMode.DUNE -> ProfileThemeSignature(
        mode = mode,
        label = "Dune",
        accentColor = Color(0xFFE69838),
        secondaryColor = Color(0xFF5E8FA8),
        headerDrawableRes = R.drawable.morgan_dune
    )
    ThemeMode.LOTR -> ProfileThemeSignature(
        mode = mode,
        label = "LOTR",
        accentColor = Color(0xFFE9BE52),
        secondaryColor = Color(0xFF74CF99),
        headerDrawableRes = R.drawable.morgan_lotr
    )
    ThemeMode.INCEPTION -> ProfileThemeSignature(
        mode = mode,
        label = "Inception",
        accentColor = Color(0xFF6CAEF5),
        secondaryColor = Color(0xFFDDB45A),
        headerDrawableRes = R.drawable.morgan_inception
    )
    ThemeMode.NOTHING -> ProfileThemeSignature(
        mode = mode,
        label = "Nothing Dark",
        accentColor = NothingDarkTokens.nothingRed,
        secondaryColor = NothingDarkTokens.inkPrimary,
        headerDrawableRes = null
    )
    ThemeMode.NOTHING_LIGHT -> ProfileThemeSignature(
        mode = mode,
        label = "Nothing Light",
        accentColor = NothingLightTokens.nothingRed,
        secondaryColor = NothingLightTokens.inkPrimary,
        headerDrawableRes = null
    )
    ThemeMode.OAT_LIGHT -> ProfileThemeSignature(
        mode = mode,
        label = "Rice Paper",
        accentColor = Color(0xFF9E2A22),
        secondaryColor = Color(0xFF244B7A),
        headerDrawableRes = null
    )
}

private fun cinematicColorScheme(c: MorganColors): ColorScheme = with(c) {
    buildEspressoDarkColorScheme().copy(
        background = canvas, surface = surface, surfaceVariant = surfaceSubtle,
        primary = primary, onPrimary = onPrimary, primaryContainer = primaryContainer,
        onPrimaryContainer = textPrimary,
        secondary = secondary, onSecondary = onPrimary, secondaryContainer = secondaryContainer,
        onSecondaryContainer = textPrimary,
        surfaceContainer = surface, surfaceContainerLow = surfaceSubtle,
        surfaceContainerHigh = surfaceElevated, surfaceContainerHighest = secondaryContainer,
        surfaceContainerLowest = canvas, onSurface = textPrimary, onSurfaceVariant = textSecondary,
        tertiary = accentGold, outline = textSecondary.copy(alpha = 0.55f), outlineVariant = hairline,
        error = danger, errorContainer = dangerContainer
    )
}

private fun buildCinematicChatColors(
    base: MorganChatColors,
    palette: MorganColors
): MorganChatColors = with(palette) {
    // Give Naruto & Inception rich jewel-toned outgoing bubbles with crisp white ink & vivid sky-blue ticks
    val outgoingStops = when (themeMode) {
        ThemeMode.NARUTO -> listOf(Color(0xFFD95614), Color(0xFFB53D0A), Color(0xFF872B08))
        ThemeMode.INCEPTION -> listOf(Color(0xFF254B7A), Color(0xFF1A385C), Color(0xFF122844))
        ThemeMode.DOOMSDAY -> listOf(Color(0xFF166945), Color(0xFF104F34), Color(0xFF0B3A26))
        ThemeMode.DUNE -> listOf(Color(0xFFC2741F), Color(0xFF9C5914), Color(0xFF733F0D))
        ThemeMode.LOTR -> listOf(Color(0xFF9C761B), Color(0xFF7A5B12), Color(0xFF5A420C))
        else -> listOf(
            primary,
            Color(
                red = (primary.red * 0.78f + secondary.red * 0.22f).coerceIn(0f, 1f),
                green = (primary.green * 0.78f + secondary.green * 0.22f).coerceIn(0f, 1f),
                blue = (primary.blue * 0.78f + secondary.blue * 0.22f).coerceIn(0f, 1f),
                alpha = 1f
            )
        )
    }
    val bubblePrimary = outgoingStops.first()
    val useLightInk = when (themeMode) {
        ThemeMode.NARUTO, ThemeMode.INCEPTION, ThemeMode.DOOMSDAY, ThemeMode.DUNE, ThemeMode.LOTR -> true
        else -> false
    }
    val bubbleInk = if (useLightInk) Color(0xFFFBF7F2) else onPrimary
    val bubbleReadTick = if (useLightInk) Color(0xFF6CE5FF) else Color(0xFF0047B3)
    val barTop = Color(
        red = (surface.red * 0.80f + surfaceElevated.red * 0.20f).coerceIn(0f, 1f),
        green = (surface.green * 0.80f + surfaceElevated.green * 0.20f).coerceIn(0f, 1f),
        blue = (surface.blue * 0.80f + surfaceElevated.blue * 0.20f).coerceIn(0f, 1f),
        alpha = 1f
    )
    base.copy(
        outgoingBubble = bubblePrimary,
        outgoingBubbleGradient = outgoingStops,
        onOutgoingBubble = bubbleInk,
        outgoingTimestamp = bubbleInk.copy(alpha = 0.76f),
        outgoingReadTick = bubbleReadTick,
        outgoingReplyBg = Color.Black.copy(alpha = 0.24f),
        outgoingReplyBar = if (themeMode == ThemeMode.NARUTO) secondary else primary,
        incomingBubble = surfaceElevated,
        onIncomingBubble = textPrimary,
        incomingTimestamp = textSecondary,
        incomingReplyBg = surface.copy(alpha = 0.78f),
        incomingReplyBar = primary,
        quotedBubbleBg = surface,
        quotedAccentBar = primary,
        composerBarBg = surface,
        composerPillBg = surfaceSubtle,
        selectedChatRow = primaryContainer,
        chatFeedCanvas = canvas,
        datePillBg = surfaceElevated.copy(alpha = 0.90f),
        datePillText = textPrimary,
        opaqueBarBg = surface,
        translucentBarBg = barTop,
        headerGradientStart = barTop,
        headerGradientEnd = surfaceSubtle,
        headerAccent = primary,
        displayAccent = primary,
        ctaGradientColors = listOf(primary, secondary),
        barHairline = hairline,
        hairlineBorder = hairline,
        dockBackground = surface,
        dockActivePill = primaryContainer,
        dockActiveContent = primary,
        dockContent = textSecondary,
        scallopedBadgeBg = primaryContainer,
        scallopedBadgeText = primary
    )
}

val OatLightMorganColors = MorganColors(
    isDark = false,
    isMidnightCarnival = false,
    canvas = OatCanvas,
    surface = OatSurface,
    surfaceElevated = OatSurfaceElevated,
    surfaceSubtle = OatSurfaceSubtle,
    primary = OatPrimary,
    primaryContainer = OatPrimaryContainer,
    onPrimary = OatOnPrimary,
    secondary = OatSecondary,
    secondaryContainer = OatSecondaryContainer,
    accentGold = OatAccentGold,
    danger = OatDanger,
    dangerContainer = OatDangerContainer,
    textPrimary = OatTextPrimary,
    textSecondary = OatTextSecondary,
    hairline = OatHairline,
    success = Color(0xFF206449),
    focus = OatFocus,
    themeMode = ThemeMode.OAT_LIGHT
)

val MidnightCarnivalMorganColors = MorganColors(
    isDark = true,
    isMidnightCarnival = true,
    canvas = CarnivalCanvas,
    surface = CarnivalSurface,
    surfaceElevated = CarnivalSurfaceElevated,
    surfaceSubtle = CarnivalSurfaceSubtle,
    primary = CarnivalPrimary,
    primaryContainer = CarnivalPrimaryContainer,
    onPrimary = CarnivalOnPrimary,
    secondary = CarnivalSecondary,
    secondaryContainer = CarnivalSecondaryContainer,
    accentGold = CarnivalAccentGold,
    danger = CarnivalDanger,
    dangerContainer = CarnivalDangerContainer,
    textPrimary = CarnivalTextPrimary,
    textSecondary = CarnivalTextSecondary,
    hairline = CarnivalHairline,
    success = Color(0xFF98D7B2),
    focus = CarnivalFocus
)

val SakuraDuskMorganColors = MorganColors(
    isDark = true,
    isMidnightCarnival = false,
    canvas = Color(0xFF120D16),
    surface = Color(0xFF211829),
    surfaceElevated = Color(0xFF2F223A),
    surfaceSubtle = Color(0xFF18121D),
    primary = Color(0xFFE889AA),
    primaryContainer = Color(0xFF5A243C),
    onPrimary = Color(0xFF2B101C),
    secondary = Color(0xFFB598E6),       // Soft twilight lavender secondary
    secondaryContainer = Color(0xFF32244A),
    accentGold = Color(0xFFF1C6D3),
    danger = Color(0xFFFF8E9E),
    dangerContainer = Color(0xFF4A1A28),
    textPrimary = Color(0xFFF3EBF7),
    textSecondary = Color(0xFFC9B7D4),
    hairline = Color(0xFF463254),
    success = Color(0xFF86D8AD),
    focus = Color(0xFFB598E6)
)

val MatchaPaperMorganColors = MorganColors(
    isDark = false,
    isMidnightCarnival = false,
    canvas = Color(0xFFF1F3EC),
    surface = Color(0xFFFAFBF7),
    surfaceElevated = Color(0xFFE2E9DC),
    surfaceSubtle = Color(0xFFE6ECE0),
    primary = Color(0xFF2B5A42),
    primaryContainer = Color(0xFFDCEBE1),
    onPrimary = Color(0xFFFAFBF8),
    secondary = Color(0xFF8C5A3C),
    secondaryContainer = Color(0xFFF0E0D2),
    accentGold = Color(0xFF8A6320),
    danger = Color(0xFFB3261E),
    dangerContainer = Color(0xFFF9DEDC),
    textPrimary = Color(0xFF1B261E),
    textSecondary = Color(0xFF4B5C53),
    hairline = Color(0xFFC2CEB8),
    success = Color(0xFF2B5A42),
    focus = Color(0xFF2B5A42)
)

val OceanAbyssMorganColors = MorganColors(
    isDark = true,
    isMidnightCarnival = false,
    canvas = Color(0xFF071118),
    surface = Color(0xFF112531),
    surfaceElevated = Color(0xFF193546),
    surfaceSubtle = Color(0xFF0B1A23),
    primary = Color(0xFF45B6D6),         // Balanced deep-sea cyan
    primaryContainer = Color(0xFF123F52),
    onPrimary = Color(0xFF041820),
    secondary = Color(0xFF8CCFE3),
    secondaryContainer = Color(0xFF183C4B),
    accentGold = Color(0xFF8FE3F5),
    danger = Color(0xFFFF7B86),
    dangerContainer = Color(0xFF4A1A22),
    textPrimary = Color(0xFFE2F1F8),
    textSecondary = Color(0xFF9CBBC8),
    hairline = Color(0xFF254A60),
    success = Color(0xFF6EE7D0),
    focus = Color(0xFF45B6D6)
)

val AmberVinylMorganColors = MorganColors(
    isDark = true,
    isMidnightCarnival = false,
    canvas = Color(0xFF140F0B),
    surface = Color(0xFF231B13),
    surfaceElevated = Color(0xFF30241A),
    surfaceSubtle = Color(0xFF1B140F),
    primary = Color(0xFFE3A857),
    primaryContainer = Color(0xFF593818),
    onPrimary = Color(0xFF211305),
    secondary = Color(0xFFD58A4A),
    secondaryContainer = Color(0xFF3E2A16),
    accentGold = Color(0xFFF0C173),
    danger = Color(0xFFFF8A75),
    dangerContainer = Color(0xFF4A1E16),
    textPrimary = Color(0xFFF5ECE0),
    textSecondary = Color(0xFFC7B39C),
    hairline = Color(0xFF463526),
    success = Color(0xFF9BC48A),
    focus = Color(0xFFE3A857)
)

@Immutable
data class MorganChatColors(
    val isNoirDark: Boolean,
    val isMidnightCarnival: Boolean = false,
    val isNothing: Boolean = false,
    val bubbleFontFamily: FontFamily = BodyFontFamily,
    val hairlineBorder: Color,
    val outgoingBubble: Color,
    val outgoingBubbleGradient: List<Color>,
    val onOutgoingBubble: Color,
    val outgoingTimestamp: Color,
    val outgoingReadTick: Color,
    val outgoingReplyBg: Color,
    val outgoingReplyBar: Color,
    val incomingBubble: Color,
    val onIncomingBubble: Color,
    val incomingTimestamp: Color,
    val incomingReplyBg: Color,
    val incomingReplyBar: Color,
    val quotedBubbleBg: Color,
    val quotedAccentBar: Color,
    val composerBarBg: Color,
    val composerPillBg: Color,
    val selectedChatRow: Color,
    val chatFeedCanvas: Color,
    val datePillBg: Color,
    val datePillText: Color,
    val translucentBarBg: Color,
    val opaqueBarBg: Color,
    val barHairline: Color,
    val shimmerBase: Color,
    val shimmerHighlight: Color,
    val scallopedBadgeBg: Color,
    val scallopedBadgeText: Color,
    val displayAccent: Color,
    val ctaGradientColors: List<Color>,
    val pastelFolders: List<Color>,
    val dockBackground: Color,
    val dockBorder: Color,
    val dockContent: Color,
    val dockActivePill: Color,
    val dockActiveContent: Color,
    val headerGradientStart: Color = opaqueBarBg,
    val headerGradientEnd: Color = opaqueBarBg,
    val headerAccent: Color = displayAccent
) {
    val ctaGradientBrush: Brush
        get() = Brush.linearGradient(ctaGradientColors)

    val outgoingBubbleBrush: Brush = Brush.linearGradient(outgoingBubbleGradient)
}

/**
 * High-contrast frosted obsidian-slate / warm-parchment overlay tokens dedicated to
 * Spotlight Message Context Menus and Message Info Bottom Sheets so overlays always
 * float crisply above the chat wallpaper instead of blending into mid-teal chrome.
 */
@Immutable
data class MorganOverlayColors(
    val scrim: Color,
    val base: Color,
    val sheetBase: Color,
    val elevated: Color,
    val stageRecessed: Color,
    val hairline: Color,
    val insetDivider: Color,
    val pillSurface: Color,
    val accent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val railPending: Color,
    val destructive: Color
)

val MidnightCarnivalOverlayColors = MorganOverlayColors(
    scrim = Color(0xB8060E14),
    base = Color(0xF5111A24),
    sheetBase = Color(0xFF111A24),
    elevated = Color(0xFF182533),
    stageRecessed = Color(0xFF0B131C),
    hairline = Color(0x1CFFFFFF),
    insetDivider = Color(0x12FFFFFF),
    pillSurface = Color(0x14FFFFFF),
    accent = CarnivalPrimary,
    textPrimary = Color(0xFFF4F8FB),
    textSecondary = Color(0xFF8CA4B8),
    railPending = Color(0xFF28384A),
    destructive = Color(0xFFFF646E)
)

val EspressoDarkOverlayColors = MorganOverlayColors(
    scrim = Color(0xB80B0908),
    base = Color(0xF51C1917),
    sheetBase = Color(0xFF1C1917),
    elevated = Color(0xFF26221F),
    stageRecessed = Color(0xFF13110F),
    hairline = Color(0x1AFFFFFF),
    insetDivider = Color(0x12FFFFFF),
    pillSurface = Color(0x14FFFFFF),
    accent = Color(0xFFE06D44),
    textPrimary = Color(0xFFF5F0E6),
    textSecondary = Color(0xFFA89F95),
    railPending = Color(0xFF3A342E),
    destructive = Color(0xFFFF646E)
)

val OatLightOverlayColors = MorganOverlayColors(
    scrim = Color(0x701A1612),
    base = Color(0xFAFCF9F4),
    sheetBase = Color(0xFFFCF9F4),
    elevated = Color(0xFFF2ECE2),
    stageRecessed = Color(0xFFEBE4D8),
    hairline = Color(0x14000000),
    insetDivider = Color(0x10000000),
    pillSurface = Color(0x0E000000),
    accent = Color(0xFFD65A31),
    textPrimary = Color(0xFF191C1A),
    textSecondary = Color(0xFF6B665E),
    railPending = Color(0xFFD4CCC0),
    destructive = Color(0xFFD93848)
)

val NothingOverlayColors = MorganOverlayColors(
    scrim = Color(0x6B000000),
    base = Color(0xFA050505),
    sheetBase = Color(0xFF0A0A0A),
    elevated = Color(0xFF141414),
    stageRecessed = Color(0xFF000000),
    hairline = Color(0xFF2A2A2E),
    insetDivider = Color(0xFF1E1E22),
    pillSurface = Color(0xFF161618),
    accent = NothingSignalRed,
    textPrimary = Color(0xFFF5F5F5),
    textSecondary = Color(0xFF9A9A9E),
    railPending = Color(0xFF2A2A2E),
    destructive = Color(0xFFFF3B30)
)

val NothingLightOverlayColors = MorganOverlayColors(
    scrim = Color(0x24000000), // whisper-light 14% scrim for White Nothing OS
    base = Color(0xF5F9F9F6),
    sheetBase = NothingLightTokens.surfaceCard,
    elevated = NothingLightTokens.bgBase,
    stageRecessed = NothingLightTokens.surfaceLow,
    hairline = NothingLightTokens.hairline,
    insetDivider = Color(0xFFE0E0D8),
    pillSurface = NothingLightTokens.surfaceLow,
    accent = NothingSignalRed,
    textPrimary = NothingLightTokens.inkPrimary,
    textSecondary = NothingLightTokens.inkSecondary,
    railPending = NothingLightTokens.hairline,
    destructive = Color(0xFFC91820)
)

private fun buildEspressoDarkColorScheme(): ColorScheme = darkColorScheme(
    primary = EspressoPrimary,
    onPrimary = EspressoOnPrimary,
    primaryContainer = EspressoPrimaryContainer,
    onPrimaryContainer = EspressoTextPrimary,
    secondary = EspressoSecondary,
    onSecondary = Color(0xFF102216),
    secondaryContainer = EspressoSecondaryContainer,
    onSecondaryContainer = EspressoTextPrimary,
    tertiary = EspressoAccentGold,
    onTertiary = EspressoCanvas,
    tertiaryContainer = Color(0xFF332919),
    onTertiaryContainer = EspressoTextPrimary,
    background = EspressoCanvas,
    onBackground = EspressoTextPrimary,
    surface = EspressoSurface,
    onSurface = EspressoTextPrimary,
    surfaceVariant = EspressoSurfaceSubtle,
    onSurfaceVariant = EspressoTextSecondary,
    surfaceContainerLowest = EspressoCanvas,
    surfaceContainerLow = EspressoSurfaceSubtle,
    surfaceContainer = EspressoSurface,
    surfaceContainerHigh = EspressoSurfaceElevated,
    surfaceContainerHighest = EspressoSurfaceHighest,
    outline = NoirOutline,
    outlineVariant = EspressoHairline,
    error = EspressoDanger,
    onError = EspressoOnPrimary,
    errorContainer = EspressoDangerContainer,
    onErrorContainer = OnErrorContainerDark
)

private fun buildOatLightColorScheme(): ColorScheme = lightColorScheme(
    primary = OatPrimary,
    onPrimary = OatOnPrimary,
    primaryContainer = OatPrimaryContainer,
    onPrimaryContainer = Color(0xFF0E2B20),
    secondary = OatSecondary,
    onSecondary = OatOnPrimary,
    secondaryContainer = OatSecondaryContainer,
    onSecondaryContainer = Color(0xFF3E2908),
    tertiary = OatAccentGold,
    onTertiary = OatOnPrimary,
    tertiaryContainer = OatSecondaryContainer,
    onTertiaryContainer = Color(0xFF3A2506),
    background = OatCanvas,
    onBackground = OatTextPrimary,
    surface = OatSurface,
    onSurface = OatTextPrimary,
    surfaceVariant = OatSurfaceSubtle,
    onSurfaceVariant = OatTextSecondary,
    surfaceContainerLowest = OatSurface,
    surfaceContainerLow = OatSurfaceSubtle,
    surfaceContainer = OatCanvas,
    surfaceContainerHigh = OatSurfaceElevated,
    surfaceContainerHighest = OatSurfaceHighest,
    outline = CandyOutline,
    outlineVariant = OatHairline,
    error = OatDanger,
    onError = OatOnPrimary,
    errorContainer = OatDangerContainer,
    onErrorContainer = OnErrorContainerLight
)

private fun buildMidnightCarnivalColorScheme(): ColorScheme = darkColorScheme(
    primary = CarnivalPrimary,
    onPrimary = CarnivalOnPrimary,
    primaryContainer = CarnivalPrimaryContainer,
    onPrimaryContainer = CarnivalTextPrimary,
    secondary = CarnivalSecondary,
    onSecondary = CarnivalOnPrimary,
    secondaryContainer = CarnivalSecondaryContainer,
    onSecondaryContainer = CarnivalTextPrimary,
    tertiary = CarnivalAccentGold,
    onTertiary = CarnivalCanvas,
    tertiaryContainer = Color(0xFF283A44),
    onTertiaryContainer = CarnivalTextPrimary,
    background = CarnivalCanvas,
    onBackground = CarnivalTextPrimary,
    surface = CarnivalSurface,
    onSurface = CarnivalTextPrimary,
    surfaceVariant = CarnivalSurfaceSubtle,
    onSurfaceVariant = CarnivalTextSecondary,
    surfaceContainerLowest = CarnivalCanvas,
    surfaceContainerLow = CarnivalSurfaceSubtle,
    surfaceContainer = CarnivalSurface,
    surfaceContainerHigh = CarnivalSurfaceElevated,
    surfaceContainerHighest = CarnivalSurfaceHighest,
    outline = Color(0xFF2F5B74),
    outlineVariant = CarnivalHairline,
    error = CarnivalDanger,
    onError = CarnivalOnPrimary,
    errorContainer = CarnivalDangerContainer,
    onErrorContainer = Color(0xFFFFD8DD)
)

fun buildChatColors(chatTheme: MorganChatTheme): MorganChatColors = when (chatTheme) {
    MorganChatTheme.MIDNIGHT_CARNIVAL -> MorganChatColors(
        isNoirDark = true,
        isMidnightCarnival = true,
        bubbleFontFamily = BubbleSerifFontFamily,
        hairlineBorder = CarnivalHairline,
        outgoingBubble = CarnivalOutgoingBubble,
        outgoingBubbleGradient = listOf(Color(0xFFFFE29A), CarnivalOutgoingBubble, Color(0xFFEBAE4E)),
        onOutgoingBubble = CarnivalOnOutgoingBubble,
        outgoingTimestamp = CarnivalOutgoingTimestamp,
        outgoingReadTick = Color(0xFF0047B3),
        outgoingReplyBg = Color(0x28081426),
        outgoingReplyBar = Color(0xFF0047B3),
        incomingBubble = CarnivalIncomingBubble,
        onIncomingBubble = CarnivalOnIncomingBubble,
        incomingTimestamp = CarnivalIncomingTimestamp,
        incomingReplyBg = CarnivalQuotedBubbleBg,
        incomingReplyBar = CarnivalPrimary,
        quotedBubbleBg = CarnivalQuotedBubbleBg,
        quotedAccentBar = CarnivalPrimary,
        composerBarBg = Color(0xFF0D1727),
        composerPillBg = CarnivalComposerFill,
        selectedChatRow = CarnivalSurfaceElevated,
        chatFeedCanvas = CarnivalFeedBackdrop,
        datePillBg = CarnivalSurface.copy(alpha = 0.92f),
        datePillText = CarnivalTextPrimary,
        translucentBarBg = Color(0xFF132238),
        opaqueBarBg = Color(0xFF0E1A2C),
        barHairline = Color(0x387CB8FF),
        shimmerBase = CarnivalSurface,
        shimmerHighlight = CarnivalSurfaceElevated,
        scallopedBadgeBg = CarnivalPrimaryContainer,
        scallopedBadgeText = CarnivalPrimary,
        displayAccent = CarnivalPrimary,
        ctaGradientColors = listOf(CarnivalPrimary, CarnivalSecondary),
        pastelFolders = CandyPastelFolders,
        dockBackground = CarnivalSurface,
        dockBorder = CarnivalHairline,
        dockContent = CarnivalTextSecondary,
        dockActivePill = CarnivalPrimaryContainer,
        dockActiveContent = CarnivalPrimary,
        headerGradientStart = Color(0xFF162842),
        headerGradientEnd = Color(0xFF0B1526),
        headerAccent = CarnivalPrimary
    )

    MorganChatTheme.ESPRESSO_DARK -> MorganChatColors(
        isNoirDark = true,
        isMidnightCarnival = false,
        bubbleFontFamily = BodyFontFamily,
        hairlineBorder = EspressoHairline,
        outgoingBubble = Color(0xFFC4492B),
        outgoingBubbleGradient = listOf(Color(0xFFDF5C3B), Color(0xFFBF4426), Color(0xFF96321A)),
        onOutgoingBubble = Color(0xFFFFF8F3),
        outgoingTimestamp = Color(0xFFFFF8F3).copy(alpha = 0.78f),
        outgoingReadTick = Color(0xFF7CE7FF),
        outgoingReplyBg = Color.Black.copy(alpha = 0.24f),
        outgoingReplyBar = EspressoAccentGold,
        incomingBubble = Color(0xFF271F1C),
        onIncomingBubble = EspressoTextPrimary,
        incomingTimestamp = EspressoTextSecondary,
        incomingReplyBg = EspressoTextPrimary.copy(alpha = 0.06f),
        incomingReplyBar = EspressoPrimary,
        quotedBubbleBg = Color(0xCC241C19),
        quotedAccentBar = EspressoPrimary,
        composerBarBg = Color(0xFF130F0D),
        composerPillBg = Color(0xFF211B18),
        selectedChatRow = EspressoSurfaceElevated,
        chatFeedCanvas = Color(0xFF110E0D),
        datePillBg = EspressoSurfaceElevated,
        datePillText = EspressoTextSecondary,
        translucentBarBg = Color(0xFF241B17),
        opaqueBarBg = Color(0xFF1A1412),
        barHairline = Color(0x36F2734E),
        shimmerBase = EspressoSurface,
        shimmerHighlight = EspressoSurfaceElevated,
        scallopedBadgeBg = EspressoPrimaryContainer,
        scallopedBadgeText = EspressoPrimary,
        displayAccent = EspressoPrimary,
        ctaGradientColors = listOf(EspressoPrimary, Color(0xFFC85432)),
        pastelFolders = CandyPastelFolders,
        dockBackground = EspressoSurface,
        dockBorder = Color.Transparent,
        dockContent = EspressoTextSecondary,
        dockActivePill = EspressoPrimaryContainer,
        dockActiveContent = EspressoPrimary,
        headerGradientStart = Color(0xFF2C1D18),
        headerGradientEnd = Color(0xFF140F0E),
        headerAccent = EspressoPrimary
    )

    MorganChatTheme.OAT_LIGHT -> MorganChatColors(
        isNoirDark = false,
        isMidnightCarnival = false,
        bubbleFontFamily = BodyFontFamily,
        hairlineBorder = Color(0x281E1B18),
        outgoingBubble = OatPrimary,
        outgoingBubbleGradient = listOf(Color(0xFFBC3C31), OatPrimary, Color(0xFF7D1F18)),
        onOutgoingBubble = OatOnPrimary,
        outgoingTimestamp = OatOnPrimary.copy(alpha = 0.80f),
        outgoingReadTick = Color(0xFF7CE7FF),
        outgoingReplyBg = Color.Black.copy(alpha = 0.16f),
        outgoingReplyBar = Color(0xFFF6D39A),
        incomingBubble = Color(0xFFFFFDFA),
        onIncomingBubble = OatTextPrimary,
        incomingTimestamp = OatTextSecondary,
        incomingReplyBg = OatSurfaceSubtle,
        incomingReplyBar = OatPrimary,
        quotedBubbleBg = OatSurfaceElevated,
        quotedAccentBar = OatPrimary,
        composerBarBg = Color(0xFFF0E6D5),
        composerPillBg = Color(0xFFFFFDFA),
        selectedChatRow = OatSurfaceElevated,
        chatFeedCanvas = Color(0xFFF3EADD),
        datePillBg = Color(0xEBFFFDFA),
        datePillText = OatTextSecondary,
        translucentBarBg = Color(0xFFFAF4EA),
        opaqueBarBg = Color(0xFFF5EDE0),
        barHairline = Color(0x229E2A22),
        shimmerBase = OatSurfaceSubtle,
        shimmerHighlight = OatSurface,
        scallopedBadgeBg = OatPrimaryContainer,
        scallopedBadgeText = OatPrimary,
        displayAccent = OatPrimary,
        ctaGradientColors = listOf(OatPrimary, Color(0xFF244B7A)),
        pastelFolders = CandyPastelFolders,
        dockBackground = OatSurface,
        dockBorder = OatHairline,
        dockContent = OatTextSecondary,
        dockActivePill = OatPrimaryContainer,
        dockActiveContent = OatPrimary,
        headerGradientStart = Color(0xFFFBF5EC),
        headerGradientEnd = Color(0xFFEEE3D1),
        headerAccent = OatPrimary
    )

    MorganChatTheme.SAKURA_DUSK -> MorganChatColors(
        isNoirDark = true,
        isMidnightCarnival = false,
        bubbleFontFamily = BodyFontFamily,
        hairlineBorder = Color(0xFF463254),
        outgoingBubble = Color(0xFF9C3665),
        outgoingBubbleGradient = listOf(Color(0xFFBA487B), Color(0xFF8B2F5A), Color(0xFF5E2040)),
        onOutgoingBubble = Color(0xFFFFF5F9),
        outgoingTimestamp = Color(0xFFFFF5F9).copy(alpha = 0.80f),
        outgoingReadTick = Color(0xFFD8F3FF),
        outgoingReplyBg = Color.Black.copy(alpha = 0.24f),
        outgoingReplyBar = Color(0xFFB598E6),
        incomingBubble = Color(0xFF211829),
        onIncomingBubble = Color(0xFFF3EBF7),
        incomingTimestamp = Color(0xFFC9B7D4),
        incomingReplyBg = Color(0xFFB598E6).copy(alpha = 0.12f),
        incomingReplyBar = Color(0xFFB598E6),
        quotedBubbleBg = Color(0xFF2F223A),
        quotedAccentBar = Color(0xFFB598E6),
        composerBarBg = Color(0xFF18121D),
        composerPillBg = Color(0xFF211829),
        selectedChatRow = Color(0xFF2F223A),
        chatFeedCanvas = Color(0xFF120D16),
        datePillBg = Color(0xD8211829),
        datePillText = Color(0xFFDFCBE8),
        translucentBarBg = Color(0xFF211829),
        opaqueBarBg = Color(0xFF18121D),
        barHairline = Color(0xFF463254),
        shimmerBase = Color(0xFF18121D),
        shimmerHighlight = Color(0xFF2F223A),
        scallopedBadgeBg = Color(0xFF5A243C),
        scallopedBadgeText = Color(0xFFFFF0F6),
        displayAccent = Color(0xFFE889AA),
        ctaGradientColors = listOf(Color(0xFFE889AA), Color(0xFFB598E6)),
        pastelFolders = CandyPastelFolders,
        dockBackground = Color(0xFF18121D),
        dockBorder = Color(0xFF463254),
        dockContent = Color(0xFFC9B7D4),
        dockActivePill = Color(0xFF32244A),
        dockActiveContent = Color(0xFFE889AA),
        headerGradientStart = Color(0xFF2B1832),
        headerGradientEnd = Color(0xFF120D16),
        headerAccent = Color(0xFFB598E6)
    )

    MorganChatTheme.MATCHA_PAPER -> MorganChatColors(
        isNoirDark = false,
        isMidnightCarnival = false,
        bubbleFontFamily = BodyFontFamily,
        hairlineBorder = Color(0xFFC2CEB8),
        outgoingBubble = Color(0xFF2B5A42),
        outgoingBubbleGradient = listOf(Color(0xFF3B7658), Color(0xFF2B5A42), Color(0xFF1D4030)),
        onOutgoingBubble = Color(0xFFFAFBF7),
        outgoingTimestamp = Color(0xFFFAFBF7).copy(alpha = 0.80f),
        outgoingReadTick = Color(0xFFD8F3FF),
        outgoingReplyBg = Color.Black.copy(alpha = 0.16f),
        outgoingReplyBar = Color(0xFFD0EDD9),
        incomingBubble = Color(0xFFFAFBF7),
        onIncomingBubble = Color(0xFF1B261E),
        incomingTimestamp = Color(0xFF4B5C53),
        incomingReplyBg = Color(0xFFE2E9DC),
        incomingReplyBar = Color(0xFF2B5A42),
        quotedBubbleBg = Color(0xFFE6ECE0),
        quotedAccentBar = Color(0xFF2B5A42),
        composerBarBg = Color(0xFFE6ECE0),
        composerPillBg = Color(0xFFFAFBF7),
        selectedChatRow = Color(0xFFE2E9DC),
        chatFeedCanvas = Color(0xFFF1F3EC),
        datePillBg = Color(0xECFAFBF7),
        datePillText = Color(0xFF40564A),
        translucentBarBg = Color(0xFFF6F9F2),
        opaqueBarBg = Color(0xFFE6ECE0),
        barHairline = Color(0xFFC2CEB8),
        shimmerBase = Color(0xFFE2E9DC),
        shimmerHighlight = Color(0xFFFAFBF7),
        scallopedBadgeBg = Color(0xFFDCEBE1),
        scallopedBadgeText = Color(0xFF224F39),
        displayAccent = Color(0xFF2B5A42),
        ctaGradientColors = listOf(Color(0xFF2B5A42), Color(0xFF8C5A3C)),
        pastelFolders = CandyPastelFolders,
        dockBackground = Color(0xFFFAFBF7),
        dockBorder = Color(0xFFC2CEB8),
        dockContent = Color(0xFF4B5C53),
        dockActivePill = Color(0xFFDCEBE1),
        dockActiveContent = Color(0xFF224F39),
        headerGradientStart = Color(0xFFF6F9F1),
        headerGradientEnd = Color(0xFFE2E9DC),
        headerAccent = Color(0xFF2B5A42)
    )

    MorganChatTheme.OCEAN_ABYSS -> MorganChatColors(
        isNoirDark = true,
        isMidnightCarnival = false,
        bubbleFontFamily = BodyFontFamily,
        hairlineBorder = Color(0xFF254A60),
        outgoingBubble = Color(0xFF106082),
        outgoingBubbleGradient = listOf(Color(0xFF1D7FA3), Color(0xFF0F5B7D), Color(0xFF0A3754)),
        onOutgoingBubble = Color(0xFFF0FAFF),
        outgoingTimestamp = Color(0xFFF0FAFF).copy(alpha = 0.80f),
        outgoingReadTick = Color(0xFFD8F3FF),
        outgoingReplyBg = Color.Black.copy(alpha = 0.22f),
        outgoingReplyBar = Color(0xFF45B6D6),
        incomingBubble = Color(0xFF112531),
        onIncomingBubble = Color(0xFFE2F1F8),
        incomingTimestamp = Color(0xFF9CBBC8),
        incomingReplyBg = Color(0xFF45B6D6).copy(alpha = 0.12f),
        incomingReplyBar = Color(0xFF45B6D6),
        quotedBubbleBg = Color(0xFF193546),
        quotedAccentBar = Color(0xFF45B6D6),
        composerBarBg = Color(0xFF0B1A23),
        composerPillBg = Color(0xFF112531),
        selectedChatRow = Color(0xFF193546),
        chatFeedCanvas = Color(0xFF071118),
        datePillBg = Color(0xD8112531),
        datePillText = Color(0xFFAFD0DF),
        translucentBarBg = Color(0xFF0F2634),
        opaqueBarBg = Color(0xFF0B1A23),
        barHairline = Color(0xFF254A60),
        shimmerBase = Color(0xFF0B1A23),
        shimmerHighlight = Color(0xFF193546),
        scallopedBadgeBg = Color(0xFF123F52),
        scallopedBadgeText = Color(0xFF8FE3F5),
        displayAccent = Color(0xFF45B6D6),
        ctaGradientColors = listOf(Color(0xFF45B6D6), Color(0xFF19779E)),
        pastelFolders = CandyPastelFolders,
        dockBackground = Color(0xFF0B1A23),
        dockBorder = Color(0xFF254A60),
        dockContent = Color(0xFF9CBBC8),
        dockActivePill = Color(0xFF123F52),
        dockActiveContent = Color(0xFF45B6D6),
        headerGradientStart = Color(0xFF112531),
        headerGradientEnd = Color(0xFF071118),
        headerAccent = Color(0xFF45B6D6)
    )

    MorganChatTheme.AMBER_VINYL -> MorganChatColors(
        isNoirDark = true,
        isMidnightCarnival = false,
        bubbleFontFamily = BodyFontFamily,
        hairlineBorder = Color(0xFF463526),
        outgoingBubble = Color(0xFF96511D),
        outgoingBubbleGradient = listOf(Color(0xFFBC6E28), Color(0xFF8B4A1B), Color(0xFF5E3012)),
        onOutgoingBubble = Color(0xFFFFF8EE),
        outgoingTimestamp = Color(0xFFFFF8EE).copy(alpha = 0.80f),
        outgoingReadTick = Color(0xFFD8F3FF), // WCAG >6.5:1 on bottom stop #5E3012 (9.53:1)
        outgoingReplyBg = Color.Black.copy(alpha = 0.22f),
        outgoingReplyBar = Color(0xFFF0C173),
        incomingBubble = Color(0xFF231B13),
        onIncomingBubble = Color(0xFFF5ECE0),
        incomingTimestamp = Color(0xFFC7B39C),
        incomingReplyBg = Color(0xFFE3A857).copy(alpha = 0.12f),
        incomingReplyBar = Color(0xFFE3A857),
        quotedBubbleBg = Color(0xFF30241A),
        quotedAccentBar = Color(0xFFE3A857),
        composerBarBg = Color(0xFF1B140F),
        composerPillBg = Color(0xFF231B13),
        selectedChatRow = Color(0xFF30241A),
        chatFeedCanvas = Color(0xFF140F0B),
        datePillBg = Color(0xD8231B13),
        datePillText = Color(0xFFDBC5AC),
        translucentBarBg = Color(0xFF231B13),
        opaqueBarBg = Color(0xFF1B140F),
        barHairline = Color(0xFF463526),
        shimmerBase = Color(0xFF1B140F),
        shimmerHighlight = Color(0xFF30241A),
        scallopedBadgeBg = Color(0xFF593818),
        scallopedBadgeText = Color(0xFFF0C173),
        displayAccent = Color(0xFFE3A857),
        ctaGradientColors = listOf(Color(0xFFE3A857), Color(0xFFD58A4A)),
        pastelFolders = CandyPastelFolders,
        dockBackground = Color(0xFF1B140F),
        dockBorder = Color(0xFF463526),
        dockContent = Color(0xFFC7B39C),
        dockActivePill = Color(0xFF593818),
        dockActiveContent = Color(0xFFE3A857),
        headerGradientStart = Color(0xFF2C1D13),
        headerGradientEnd = Color(0xFF140F0B),
        headerAccent = Color(0xFFE3A857)
    )

    MorganChatTheme.NOTHING -> MorganChatColors(
        isNoirDark = true,
        isMidnightCarnival = false,
        isNothing = true,
        bubbleFontFamily = GeistSansFontFamily,
        hairlineBorder = Color(0xFF3A3A44),
        outgoingBubble = Color(0xFF2B2B34),
        outgoingBubbleGradient = listOf(Color(0xFF32323C), Color(0xFF26262E)),
        onOutgoingBubble = NothingDarkTokens.inkPrimary,
        outgoingTimestamp = NothingDarkTokens.inkSecondary,
        outgoingReadTick = NothingDarkTokens.nothingRedText,
        outgoingReplyBg = Color(0xFF1D1D24),
        outgoingReplyBar = NothingDarkTokens.nothingRed,
        incomingBubble = Color(0xFF1C1C22),
        onIncomingBubble = NothingDarkTokens.inkPrimary,
        incomingTimestamp = NothingDarkTokens.inkTertiary,
        incomingReplyBg = Color(0xFF24242C),
        incomingReplyBar = NothingDarkTokens.nothingRed,
        quotedBubbleBg = Color(0xFF22222A),
        quotedAccentBar = NothingDarkTokens.nothingRed,
        composerBarBg = Color(0xFF121216),
        composerPillBg = Color(0xFF1E1E25),
        selectedChatRow = NothingDarkTokens.surfaceElevated,
        chatFeedCanvas = Color(0xFF0E0E11),
        datePillBg = Color(0xFF202027),
        datePillText = Color(0xFFC8C8D2),
        translucentBarBg = NothingDarkTokens.surfaceGlass,
        opaqueBarBg = Color(0xFF121216),
        barHairline = Color(0xFF34343E),
        shimmerBase = Color(0xFF16161C),
        shimmerHighlight = Color(0xFF26262E),
        scallopedBadgeBg = NothingDarkTokens.nothingRed,
        scallopedBadgeText = Color(0xFFFFFFFF),
        displayAccent = NothingDarkTokens.nothingRed,
        ctaGradientColors = listOf(Color(0xFFFFFFFF), Color(0xFFD8D8DC)),
        pastelFolders = CandyPastelFolders,
        dockBackground = NothingDarkTokens.surfaceGlass,
        dockBorder = Color(0xFF34343E),
        dockContent = NothingDarkTokens.inkSecondary,
        dockActivePill = Color.Transparent,
        dockActiveContent = NothingDarkTokens.inkPrimary,
        headerGradientStart = Color(0xFF191920),
        headerGradientEnd = Color(0xFF121216),
        headerAccent = NothingDarkTokens.nothingRed
    )

    MorganChatTheme.NOTHING_LIGHT -> MorganChatColors(
        isNoirDark = false,
        isMidnightCarnival = false,
        isNothing = true,
        bubbleFontFamily = GeistSansFontFamily,
        hairlineBorder = NothingLightTokens.hairline,
        outgoingBubble = Color(0xFF141416),
        outgoingBubbleGradient = listOf(Color(0xFF1D1D20), Color(0xFF111113)),
        onOutgoingBubble = Color(0xFFFFFFFF),
        outgoingTimestamp = Color(0xFFC2C2C7),
        outgoingReadTick = NothingDarkTokens.nothingRedText,
        outgoingReplyBg = Color(0x20FFFFFF),
        outgoingReplyBar = NothingLightTokens.nothingRed,
        incomingBubble = NothingLightTokens.surfaceCard,
        onIncomingBubble = NothingLightTokens.inkPrimary,
        incomingTimestamp = NothingLightTokens.inkTertiary,
        incomingReplyBg = NothingLightTokens.surfaceLow,
        incomingReplyBar = NothingLightTokens.nothingRed,
        quotedBubbleBg = NothingLightTokens.surfaceLow,
        quotedAccentBar = NothingLightTokens.nothingRed,
        composerBarBg = NothingLightTokens.bgBase,
        composerPillBg = NothingLightTokens.surfaceGlass,
        selectedChatRow = NothingLightTokens.surfaceLow,
        chatFeedCanvas = NothingLightTokens.bgBase,
        datePillBg = NothingLightTokens.surfaceCard,
        datePillText = NothingLightTokens.inkSecondary,
        translucentBarBg = NothingLightTokens.surfaceGlass,
        opaqueBarBg = NothingLightTokens.bgBase,
        barHairline = NothingLightTokens.hairline,
        shimmerBase = Color(0xFFE6E6DE),
        shimmerHighlight = Color(0xFFFFFFFF),
        scallopedBadgeBg = NothingLightTokens.nothingRed,
        scallopedBadgeText = Color(0xFFFFFFFF),
        displayAccent = NothingLightTokens.nothingRed,
        ctaGradientColors = listOf(Color(0xFF17171A), Color(0xFF111113)),
        pastelFolders = CandyPastelFolders,
        dockBackground = NothingLightTokens.surfaceGlass,
        dockBorder = NothingLightTokens.hairline,
        dockContent = NothingLightTokens.inkSecondary,
        dockActivePill = Color.Transparent,
        dockActiveContent = NothingLightTokens.inkPrimary,
        headerGradientStart = Color(0xFFFFFFFF),
        headerGradientEnd = NothingLightTokens.bgBase,
        headerAccent = NothingLightTokens.nothingRed
    )
}

/**
 * Dual-tone preview pair `(canvas, outgoing bubble)` shared by every chat-theme picker.
 */
fun chatThemePreviewColors(chatTheme: MorganChatTheme): Pair<Color, Color> {
    val colors = buildChatColors(chatTheme)
    return colors.chatFeedCanvas to colors.outgoingBubble
}

private fun buildChatColorScheme(c: MorganColors): ColorScheme {
    val base = if (c.isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = c.primary,
        onPrimary = c.onPrimary,
        primaryContainer = c.primaryContainer,
        onPrimaryContainer = c.textPrimary,
        secondary = c.secondary,
        onSecondary = c.onPrimary,
        secondaryContainer = c.secondaryContainer,
        onSecondaryContainer = c.textPrimary,
        tertiary = c.accentGold,
        onTertiary = c.onPrimary,
        tertiaryContainer = c.secondaryContainer,
        onTertiaryContainer = c.textPrimary,
        background = c.canvas,
        onBackground = c.textPrimary,
        surface = c.surface,
        onSurface = c.textPrimary,
        surfaceVariant = c.surfaceSubtle,
        onSurfaceVariant = c.textSecondary,
        surfaceContainerLowest = c.canvas,
        surfaceContainerLow = c.surfaceSubtle,
        surfaceContainer = c.surface,
        surfaceContainerHigh = c.surfaceElevated,
        surfaceContainerHighest = c.surfaceElevated,
        outline = c.textSecondary.copy(alpha = 0.55f),
        outlineVariant = c.hairline,
        error = c.danger,
        onError = c.onPrimary,
        errorContainer = c.dangerContainer,
        onErrorContainer = c.textPrimary
    )
}

fun accentSwatchColor(accent: AccentPalette, isDark: Boolean): Color = when (accent) {
    AccentPalette.NOIR_GRADIENT -> if (isDark) EspressoPrimary else OatPrimary
    AccentPalette.EMERALD -> if (isDark) Color(0xFF91D2B2) else Color(0xFF145549)
    AccentPalette.OCEAN -> if (isDark) OceanPrimaryDark else OceanPrimaryLight
    AccentPalette.ROSE -> if (isDark) RosePrimaryDark else RosePrimaryLight
    AccentPalette.VIOLET -> if (isDark) VioletPrimaryDark else VioletPrimaryLight
    AccentPalette.DYNAMIC -> if (isDark) EspressoAccentGold else OatSecondary
}

private val FallbackNothingChatColors = buildChatColors(MorganChatTheme.NOTHING_LIGHT)

val LocalMorganColors = staticCompositionLocalOf { NothingLightColors }
val LocalMorganChatColors = staticCompositionLocalOf { FallbackNothingChatColors }
val LocalMorganHeaderArtworkMode = staticCompositionLocalOf { HeaderArtworkModes.AUTO }
val LocalAppearanceStudioPrefs = staticCompositionLocalOf { AppearanceStudioPrefs() }

object MorganThemeDefaults {
    val colors: MorganColors
        @Composable get() = LocalMorganColors.current

    val chatColors: MorganChatColors
        @Composable get() = LocalMorganChatColors.current

    val overlayColors: MorganOverlayColors
        @Composable get() {
            val chat = LocalMorganChatColors.current
            return when {
                chat.isNothing && chat.isNoirDark -> NothingOverlayColors
                chat.isNothing -> NothingLightOverlayColors
                chat.isMidnightCarnival -> MidnightCarnivalOverlayColors
                chat.isNoirDark -> EspressoDarkOverlayColors
                else -> OatLightOverlayColors
            }
        }
}

/**
 * Convenience accessor matching `MorganTheme.colors`.
 */
object MorganTheme {
    val colors: MorganColors
        @Composable get() = LocalMorganColors.current

    val appearanceStudio: AppearanceStudioPrefs
        @Composable get() = LocalAppearanceStudioPrefs.current
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun applyStudioToChatColors(
    base: MorganChatColors,
    studio: AppearanceStudioPrefs,
    isDark: Boolean,
    wallpaperSeedColor: Color?
): MorganChatColors {
    val hasAccentOverride = studio.accentMode != AccentMode.NOTHING_RED
    if (!hasAccentOverride && studio.surfaceStyle == SurfaceStyle.OLED_MATTE) {
        return base
    }
    val tokens = nothingTokensFor(isDark, studio.accentMode, wallpaperSeedColor)
    val accentFill = if (hasAccentOverride) accentOverrideFor(studio.accentMode, isDark, wallpaperSeedColor) else base.displayAccent
    val isBubbleDark = relativeLuminance(base.outgoingBubble) < 0.35
    val tickColor = if (hasAccentOverride) accentTextOverrideFor(studio.accentMode, isBubbleDark, wallpaperSeedColor) else base.outgoingReadTick
    val lucentActive = studio.surfaceStyle == SurfaceStyle.LUCENT_FROSTED
    val surfaceBar = if (lucentActive && base.isNothing) tokens.surfaceLucent else base.translucentBarBg
    val onBadge = resolveContrastForeground(accentFill)
    return base.copy(
        outgoingReadTick = if (hasAccentOverride) tickColor else base.outgoingReadTick,
        outgoingReplyBar = if (hasAccentOverride) accentFill else base.outgoingReplyBar,
        incomingReplyBar = if (hasAccentOverride) accentFill else base.incomingReplyBar,
        quotedAccentBar = if (hasAccentOverride) accentFill else base.quotedAccentBar,
        displayAccent = if (hasAccentOverride) accentFill else base.displayAccent,
        headerAccent = if (hasAccentOverride) accentFill else base.headerAccent,
        scallopedBadgeBg = if (hasAccentOverride) accentFill else base.scallopedBadgeBg,
        scallopedBadgeText = if (hasAccentOverride) onBadge else base.scallopedBadgeText,
        translucentBarBg = surfaceBar,
        dockBackground = if (lucentActive && base.isNothing) tokens.surfaceLucent else base.dockBackground,
        barHairline = if (studio.surfaceStyle == SurfaceStyle.HARDWARE_GRID && base.isNothing) tokens.hairlineStrong else base.barHairline,
        hairlineBorder = if (studio.surfaceStyle == SurfaceStyle.HARDWARE_GRID && base.isNothing) tokens.hairlineStrong else base.hairlineBorder
    )
}

/**
 * Global root App Theme — defaults to White Nothing OS (`NOTHING_LIGHT`) and reacts live to
 * [ThemeSettings.appearanceStudio] via [LocalAppearanceStudioPrefs] without requiring an app restart.
 */
@Composable
fun MorganTheme(
    themeSettings: ThemeSettings = ThemeSettings(),
    wallpaperSeedColor: Color? = null,
    content: @Composable () -> Unit
) {
    val studio = themeSettings.appearanceStudio
    val isLightMode = themeSettings.themeMode == ThemeMode.OAT_LIGHT || themeSettings.themeMode == ThemeMode.NOTHING_LIGHT
    val isDark = !isLightMode
    val isNothing = themeSettings.themeMode.isNothingFamily
    val nothingTokens = nothingTokensFor(isDark, studio.accentMode, wallpaperSeedColor)
    val baseMorganColors = morganColorsForMode(themeSettings.themeMode)
    val isCinematic = baseMorganColors.isCinematicTheme
    val hasStudioAccentOverride = studio.accentMode != AccentMode.NOTHING_RED
    val baseColorScheme = when {
        themeSettings.themeMode == ThemeMode.NOTHING -> buildChatColorScheme(NothingColors)
        themeSettings.themeMode == ThemeMode.NOTHING_LIGHT -> buildChatColorScheme(NothingLightColors)
        isCinematic -> cinematicColorScheme(baseMorganColors)
        isLightMode -> buildOatLightColorScheme()
        else -> buildEspressoDarkColorScheme()
    }
    val accent = when {
        hasStudioAccentOverride && !isNothing -> accentOverrideFor(studio.accentMode, isDark, wallpaperSeedColor)
        isNothing -> baseMorganColors.primary
        isCinematic -> baseMorganColors.primary
        else -> accentSwatchColor(themeSettings.accentPalette, isDark)
    }
    val signalAccent = if (isNothing || hasStudioAccentOverride) {
        accentOverrideFor(studio.accentMode, isDark, wallpaperSeedColor)
    } else {
        baseMorganColors.secondary
    }
    val signalAccentText = if (isNothing || hasStudioAccentOverride) {
        accentTextOverrideFor(studio.accentMode, isDark, wallpaperSeedColor)
    } else {
        baseMorganColors.accentGold
    }
    val onAccent = when {
        isNothing -> baseMorganColors.onPrimary
        else -> resolveContrastForeground(
            background = accent,
            darkInk = if (isCinematic) baseMorganColors.onPrimary else Color(0xFF141210),
            lightCream = Color(0xFFFAF8F4)
        )
    }
    val oledActive = !isNothing && themeSettings.oledPureBlack && isDark
    val lucentActive = studio.surfaceStyle == SurfaceStyle.LUCENT_FROSTED
    val gridActive = studio.surfaceStyle == SurfaceStyle.HARDWARE_GRID
    val resolvedSurface = when {
        lucentActive && isNothing -> nothingTokens.surfaceLucent
        oledActive -> Color.Black
        else -> baseMorganColors.surface
    }
    val resolvedHairline = when {
        gridActive && isNothing -> nothingTokens.hairlineStrong
        oledActive -> EspressoTextPrimary.copy(alpha = 0.16f)
        else -> baseMorganColors.hairline
    }
    val morganColors = baseMorganColors.copy(
        canvas = if (oledActive) Color.Black else baseMorganColors.canvas,
        surface = resolvedSurface,
        surfaceElevated = if (oledActive) Color(0xFF0A0A0C) else baseMorganColors.surfaceElevated,
        hairline = resolvedHairline,
        primary = accent,
        onPrimary = onAccent,
        secondary = signalAccent,
        secondaryContainer = if (isNothing) nothingTokens.nothingRedDim else baseMorganColors.secondaryContainer,
        accentGold = signalAccentText,
        focus = signalAccentText
    )
    val colorScheme = baseColorScheme.copy(
        primary = accent,
        onPrimary = onAccent,
        secondary = morganColors.secondary,
        secondaryContainer = morganColors.secondaryContainer,
        background = morganColors.canvas,
        surface = morganColors.surface,
        surfaceContainer = morganColors.surface,
        surfaceContainerHigh = morganColors.surfaceElevated,
        outlineVariant = morganColors.hairline
    )
    // Outer app chat-color tokens strictly match the global App Theme + live Appearance Studio overrides.
    val baseOuterChatColors = when {
        themeSettings.themeMode == ThemeMode.NOTHING -> buildChatColors(MorganChatTheme.NOTHING)
        themeSettings.themeMode == ThemeMode.NOTHING_LIGHT -> buildChatColors(MorganChatTheme.NOTHING_LIGHT)
        isCinematic -> buildCinematicChatColors(buildChatColors(MorganChatTheme.ESPRESSO_DARK), morganColors)
        else -> buildChatColors(if (isLightMode) MorganChatTheme.OAT_LIGHT else MorganChatTheme.ESPRESSO_DARK)
    }
    val outerChatColors = applyStudioToChatColors(baseOuterChatColors, studio, isDark, wallpaperSeedColor)
    val baseTypography = if (isNothing) NothingFlagshipTypography else MorganTypography
    val effectiveTypography = typographyFor(baseTypography, studio.displayFontPreset)

    val view = LocalView.current
    // Avoid layering the system click over Morgan's own contact sound.
    androidx.compose.runtime.DisposableEffect(view) {
        val original = view.isSoundEffectsEnabled
        view.isSoundEffectsEnabled = false
        onDispose { view.isSoundEffectsEnabled = original }
    }
    if (!view.isInEditMode) {
        LaunchedEffect(isLightMode, view) {
            val window = view.context.findActivity()?.window ?: return@LaunchedEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = isLightMode
            insetsController.isAppearanceLightNavigationBars = isLightMode
        }
    }

    CompositionLocalProvider(
        LocalMorganColors provides morganColors,
        LocalMorganChatColors provides outerChatColors,
        LocalMorganHeaderArtworkMode provides themeSettings.headerArtworkMode,
        LocalAppearanceStudioPrefs provides studio
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = effectiveTypography,
            shapes = if (isNothing && studio.bubbleStyle != com.example.data.BubbleStyle.ROUNDED_PILL) {
                NothingShapes
            } else {
                MorganShapes
            },
            content = content
        )
    }
}

/**
 * Scoped Chat Conversation Window Theme wrapper.
 * Overrides ONLY LocalMorganColors, LocalMorganChatColors, and MaterialTheme.colorScheme inside
 * the active chat window subtree without leaking into the rest of the app.
 *
 * When [updateSystemBars] is true (full-screen phone chat), updates system bar icon contrast
 * while open and cleanly restores the outer app theme's system bar contrast on dispose.
 */
@Composable
fun MorganChatWindowTheme(
    chatTheme: MorganChatTheme = MorganChatTheme.NOTHING_LIGHT,
    updateSystemBars: Boolean = false,
    content: @Composable () -> Unit
) {
    val activeOuter = LocalMorganColors.current
    val studio = LocalAppearanceStudioPrefs.current
    val outerIsDark = activeOuter.isDark
    val useCinematic = activeOuter.isCinematicTheme && chatTheme == MorganChatTheme.MIDNIGHT_CARNIVAL
    val useNothingTypography = activeOuter.isNothing || chatTheme == MorganChatTheme.NOTHING || chatTheme == MorganChatTheme.NOTHING_LIGHT
    val scopedColors = if (useCinematic) activeOuter.copy(isMidnightCarnival = true) else when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> MidnightCarnivalMorganColors
        MorganChatTheme.ESPRESSO_DARK -> EspressoDarkMorganColors
        MorganChatTheme.OAT_LIGHT -> OatLightMorganColors
        MorganChatTheme.SAKURA_DUSK -> SakuraDuskMorganColors
        MorganChatTheme.MATCHA_PAPER -> MatchaPaperMorganColors
        MorganChatTheme.OCEAN_ABYSS -> OceanAbyssMorganColors
        MorganChatTheme.AMBER_VINYL -> AmberVinylMorganColors
        MorganChatTheme.NOTHING -> NothingColors
        MorganChatTheme.NOTHING_LIGHT -> NothingLightColors
    }
    val scopedColorScheme = if (useCinematic) cinematicColorScheme(activeOuter) else when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> buildMidnightCarnivalColorScheme()
        MorganChatTheme.ESPRESSO_DARK -> buildEspressoDarkColorScheme()
        MorganChatTheme.OAT_LIGHT -> buildOatLightColorScheme()
        MorganChatTheme.SAKURA_DUSK -> buildChatColorScheme(SakuraDuskMorganColors)
        MorganChatTheme.MATCHA_PAPER -> buildChatColorScheme(MatchaPaperMorganColors)
        MorganChatTheme.OCEAN_ABYSS -> buildChatColorScheme(OceanAbyssMorganColors)
        MorganChatTheme.AMBER_VINYL -> buildChatColorScheme(AmberVinylMorganColors)
        MorganChatTheme.NOTHING -> buildChatColorScheme(NothingColors)
        MorganChatTheme.NOTHING_LIGHT -> buildChatColorScheme(NothingLightColors)
    }
    val scopedChatColors = androidx.compose.runtime.remember(
        chatTheme,
        useCinematic,
        activeOuter.themeMode,
        studio.accentMode,
        studio.surfaceStyle
    ) {
        val base = buildChatColors(chatTheme)
        val themed = if (!useCinematic) base else buildCinematicChatColors(base, activeOuter)
        applyStudioToChatColors(
            base = themed,
            studio = studio,
            isDark = !chatTheme.isLight,
            wallpaperSeedColor = null
        )
    }
    val scopedTypography = typographyFor(
        base = if (useNothingTypography) NothingFlagshipTypography else MorganTypography,
        preset = studio.displayFontPreset
    )

    val view = LocalView.current
    if (updateSystemBars && !view.isInEditMode) {
        val chatUsesLightBars = chatTheme.isLight
        DisposableEffect(chatUsesLightBars, outerIsDark, view) {
            val window = view.context.findActivity()?.window
            val controller = window?.let { WindowCompat.getInsetsController(it, view) }
            controller?.isAppearanceLightStatusBars = chatUsesLightBars
            controller?.isAppearanceLightNavigationBars = chatUsesLightBars
            onDispose {
                val outerUsesLightBars = !outerIsDark
                controller?.isAppearanceLightStatusBars = outerUsesLightBars
                controller?.isAppearanceLightNavigationBars = outerUsesLightBars
            }
        }
    }

    CompositionLocalProvider(
        LocalMorganColors provides scopedColors,
        LocalMorganChatColors provides scopedChatColors
    ) {
        MaterialTheme(
            colorScheme = scopedColorScheme,
            typography = scopedTypography,
            shapes = if (useNothingTypography) NothingShapes else MorganShapes,
            content = content
        )
    }
}
