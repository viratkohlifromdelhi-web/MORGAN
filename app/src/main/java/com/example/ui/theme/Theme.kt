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
import com.example.data.AccentPalette
import com.example.data.HeaderArtworkModes
import com.example.data.MorganChatTheme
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
 * - Global App Themes: Espresso Dark (Default) & Oat Paper Light
 * - Chat-Window-Only Theme: Midnight Carnival (Default inside active chat windows)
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
    val themeMode: ThemeMode = ThemeMode.ESPRESSO_DARK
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
    isDoomsday = true, themeMode = ThemeMode.DOOMSDAY, canvas = Color(0xFF070B0A),
    surface = Color(0xFF101715), surfaceElevated = Color(0xFF1C2824),
    surfaceSubtle = Color(0xFF0C1210), primary = Color(0xFF57ED9E),
    primaryContainer = Color(0xFF113F2C), onPrimary = Color(0xFF032215),
    secondary = Color(0xFF9CEBC6), secondaryContainer = Color(0xFF263D35),
    accentGold = Color(0xFFBACCC6), textPrimary = Color(0xFFEAF1EF),
    textSecondary = Color(0xFFA6B8B1), hairline = Color(0x2488DBB1),
    focus = Color(0xFF83FFBA)
)

val NarutoColors = EspressoDarkMorganColors.copy(
    themeMode = ThemeMode.NARUTO, canvas = Color(0xFF0D0B14),
    surface = Color(0xFF171323), surfaceElevated = Color(0xFF241E36),
    surfaceSubtle = Color(0xFF120F1C), primary = Color(0xFFFF7A18),
    primaryContainer = Color(0xFF4E2307), onPrimary = Color(0xFF1F0B00),
    secondary = Color(0xFF4CC9F0), secondaryContainer = Color(0xFF0F3448),
    accentGold = Color(0xFFFFD166), danger = Color(0xFFFF6B7A),
    dangerContainer = Color(0xFF4A1520), textPrimary = Color(0xFFFFF6EC),
    textSecondary = Color(0xFFC5B9CE), hairline = Color(0x24FF9E44),
    success = Color(0xFF6EE7B7), focus = Color(0xFFFFD166)
)

val DuneColors = EspressoDarkMorganColors.copy(
    themeMode = ThemeMode.DUNE, canvas = Color(0xFF110D08),
    surface = Color(0xFF1C150E), surfaceElevated = Color(0xFF2B2116),
    surfaceSubtle = Color(0xFF16110B), primary = Color(0xFFEAA044),
    primaryContainer = Color(0xFF4D2E0A), onPrimary = Color(0xFF231302),
    secondary = Color(0xFF5BA8FF), secondaryContainer = Color(0xFF102C4D),
    accentGold = Color(0xFFF5C77E), danger = Color(0xFFFF8674),
    dangerContainer = Color(0xFF481B16), textPrimary = Color(0xFFF9EFE1),
    textSecondary = Color(0xFFC3B097), hairline = Color(0x24EAA044),
    success = Color(0xFF7CC49B), focus = Color(0xFF5BA8FF)
)

val LotrColors = EspressoDarkMorganColors.copy(
    themeMode = ThemeMode.LOTR, canvas = Color(0xFF0B110D),
    surface = Color(0xFF131D17), surfaceElevated = Color(0xFF1E2D24),
    surfaceSubtle = Color(0xFF0F1712), primary = Color(0xFFF0C14B),
    primaryContainer = Color(0xFF47360B), onPrimary = Color(0xFF221802),
    secondary = Color(0xFF86D9A5), secondaryContainer = Color(0xFF163B27),
    accentGold = Color(0xFFD4DFEA), danger = Color(0xFFFF7B6B),
    dangerContainer = Color(0xFF4A1A15), textPrimary = Color(0xFFF5F2E6),
    textSecondary = Color(0xFFB4C0B6), hairline = Color(0x24F0C14B),
    success = Color(0xFF86D9A5), focus = Color(0xFFFFE082)
)

val InceptionColors = EspressoDarkMorganColors.copy(
    themeMode = ThemeMode.INCEPTION, canvas = Color(0xFF0A0F17),
    surface = Color(0xFF131B27), surfaceElevated = Color(0xFF1E2A3C),
    surfaceSubtle = Color(0xFF0E1520), primary = Color(0xFF7AB8FF),
    primaryContainer = Color(0xFF143459), onPrimary = Color(0xFF06182C),
    secondary = Color(0xFFE0B85C), secondaryContainer = Color(0xFF3F3010),
    accentGold = Color(0xFFE0B85C), danger = Color(0xFFFF7F8A),
    dangerContainer = Color(0xFF4A1822), textPrimary = Color(0xFFEEF4FC),
    textSecondary = Color(0xFF9EB2C9), hairline = Color(0x247AB8FF),
    success = Color(0xFF6CD9B4), focus = Color(0xFFA8D1FF)
)

val NothingColors = MorganColors(
    isDark = true,
    isMidnightCarnival = false,
    isNothing = true,
    canvas = Color(0xFF000000),
    surface = Color(0xFF0C0C0C),
    surfaceElevated = Color(0xFF141414),
    surfaceSubtle = Color(0xFF060606),
    primary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF1E1E20),
    onPrimary = Color(0xFF000000),
    secondary = NothingSignalRed,
    secondaryContainer = Color(0xFF2B080A),
    accentGold = NothingSignalRed,
    danger = Color(0xFFFF3B30),
    dangerContainer = Color(0xFF330A08),
    textPrimary = Color(0xFFF5F5F5),
    textSecondary = Color(0xFF9A9A9E),
    hairline = Color(0xFF2A2A2E),
    success = Color(0xFFE5E5EA),
    focus = NothingSignalRed,
    themeMode = ThemeMode.NOTHING
)

fun morganColorsForMode(mode: ThemeMode): MorganColors = when (mode) {
    ThemeMode.ESPRESSO_DARK -> EspressoDarkMorganColors
    ThemeMode.DOOMSDAY -> DoomsdayColors
    ThemeMode.NARUTO -> NarutoColors
    ThemeMode.DUNE -> DuneColors
    ThemeMode.LOTR -> LotrColors
    ThemeMode.INCEPTION -> InceptionColors
    ThemeMode.NOTHING -> NothingColors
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
        accentColor = Color(0xFFE06D44),
        secondaryColor = Color(0xFFE2B866),
        headerDrawableRes = null
    )
    ThemeMode.DOOMSDAY -> ProfileThemeSignature(
        mode = mode,
        label = "Doomsday",
        accentColor = Color(0xFF2ECC71),
        secondaryColor = Color(0xFFA9B8C2),
        headerDrawableRes = R.drawable.morgan_doomsday
    )
    ThemeMode.NARUTO -> ProfileThemeSignature(
        mode = mode,
        label = "Naruto",
        accentColor = Color(0xFFFF7A21),
        secondaryColor = Color(0xFF38BDF8),
        headerDrawableRes = R.drawable.morgan_naruto
    )
    ThemeMode.DUNE -> ProfileThemeSignature(
        mode = mode,
        label = "Dune",
        accentColor = Color(0xFFE59A45),
        secondaryColor = Color(0xFF38BDF8),
        headerDrawableRes = R.drawable.morgan_dune
    )
    ThemeMode.LOTR -> ProfileThemeSignature(
        mode = mode,
        label = "LOTR",
        accentColor = Color(0xFFE6B84C),
        secondaryColor = Color(0xFF4B7A58),
        headerDrawableRes = R.drawable.morgan_lotr
    )
    ThemeMode.INCEPTION -> ProfileThemeSignature(
        mode = mode,
        label = "Inception",
        accentColor = Color(0xFF5B9BD5),
        secondaryColor = Color(0xFFD4AF6A),
        headerDrawableRes = R.drawable.morgan_inception
    )
    ThemeMode.NOTHING -> ProfileThemeSignature(
        mode = mode,
        label = "Nothing OS",
        accentColor = NothingSignalRed,
        secondaryColor = Color(0xFFFFFFFF),
        headerDrawableRes = null
    )
    ThemeMode.OAT_LIGHT -> ProfileThemeSignature(
        mode = mode,
        label = "Rice Paper",
        accentColor = Color(0xFF1D4D3B),
        secondaryColor = Color(0xFFC85A3A),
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
    val accentTail = Color(
        red = (primary.red * 0.78f + secondary.red * 0.22f).coerceIn(0f, 1f),
        green = (primary.green * 0.78f + secondary.green * 0.22f).coerceIn(0f, 1f),
        blue = (primary.blue * 0.78f + secondary.blue * 0.22f).coerceIn(0f, 1f),
        alpha = 1f
    )
    base.copy(
        outgoingBubble = primary,
        outgoingBubbleGradient = listOf(primary, accentTail),
        onOutgoingBubble = onPrimary,
        outgoingTimestamp = onPrimary.copy(alpha = 0.80f),
        outgoingReadTick = onPrimary,
        outgoingReplyBg = canvas.copy(alpha = 0.26f),
        outgoingReplyBar = onPrimary.copy(alpha = 0.78f),
        incomingBubble = surfaceElevated,
        onIncomingBubble = textPrimary,
        incomingTimestamp = textSecondary,
        incomingReplyBg = surface,
        incomingReplyBar = primary,
        quotedBubbleBg = surface,
        quotedAccentBar = primary,
        composerBarBg = surface,
        composerPillBg = canvas,
        selectedChatRow = primaryContainer,
        chatFeedCanvas = canvas,
        datePillBg = surface,
        datePillText = textPrimary,
        opaqueBarBg = surface,
        translucentBarBg = surface,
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
    canvas = Color(0xFF140F17),
    surface = Color(0xFF1D1522),
    surfaceElevated = Color(0xFF2B2033),
    surfaceSubtle = Color(0xFF19121F),
    primary = Color(0xFFE889AA),
    primaryContainer = Color(0xFF5A243C),
    onPrimary = Color(0xFF2B101C),
    secondary = Color(0xFFE384A4),
    secondaryContainer = Color(0xFF402538),
    accentGold = Color(0xFFF1C6D3),
    danger = Color(0xFFFF8E9E),
    dangerContainer = Color(0xFF4A1A28),
    textPrimary = Color(0xFFF3EBF7),
    textSecondary = Color(0xFFC9B7D4),
    hairline = Color(0x59E384A4),
    success = Color(0xFF86D8AD),
    focus = Color(0xFFE889AA)
)

val MatchaPaperMorganColors = MorganColors(
    isDark = false,
    isMidnightCarnival = false,
    canvas = Color(0xFFF2F4EE),
    surface = Color(0xFFFAFBF8),
    surfaceElevated = Color(0xFFEEF2E8),
    surfaceSubtle = Color(0xFFE8EDE2),
    primary = Color(0xFF2E5A44),
    primaryContainer = Color(0xFFDCEBE1),
    onPrimary = Color(0xFFFAFBF8),
    secondary = Color(0xFF8C5A3C),
    secondaryContainer = Color(0xFFF0E0D2),
    accentGold = Color(0xFF8A6320),
    danger = Color(0xFFB3261E),
    dangerContainer = Color(0xFFF9DEDC),
    textPrimary = Color(0xFF1B261E),
    textSecondary = Color(0xFF52635A),
    hairline = Color(0xFFD6DFCE),
    success = Color(0xFF2E5A44),
    focus = Color(0xFF2E5A44)
)

val OceanAbyssMorganColors = MorganColors(
    isDark = true,
    isMidnightCarnival = false,
    canvas = Color(0xFF09151C),
    surface = Color(0xFF10212B),
    surfaceElevated = Color(0xFF17303F),
    surfaceSubtle = Color(0xFF0C1B24),
    primary = Color(0xFF4CC9F0),
    primaryContainer = Color(0xFF144257),
    onPrimary = Color(0xFF041820),
    secondary = Color(0xFF8CCFE3),
    secondaryContainer = Color(0xFF183C4B),
    accentGold = Color(0xFF8FE3F5),
    danger = Color(0xFFFF7B86),
    dangerContainer = Color(0xFF4A1A22),
    textPrimary = Color(0xFFE2F1F8),
    textSecondary = Color(0xFF9CBBC8),
    hairline = Color(0x524CC9F0),
    success = Color(0xFF6EE7D0),
    focus = Color(0xFF4CC9F0)
)

val AmberVinylMorganColors = MorganColors(
    isDark = true,
    isMidnightCarnival = false,
    canvas = Color(0xFF16120E),
    surface = Color(0xFF201912),
    surfaceElevated = Color(0xFF2C2218),
    surfaceSubtle = Color(0xFF1A140F),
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
    hairline = Color(0x61E3A857),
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
    val dockActiveContent: Color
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
    scrim = Color(0xCC000000),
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
        outgoingBubbleGradient = listOf(Color(0xFFFFE3A2), CarnivalOutgoingBubble, Color(0xFFF3B85A)),
        onOutgoingBubble = CarnivalOnOutgoingBubble,
        outgoingTimestamp = CarnivalOutgoingTimestamp,
        outgoingReadTick = CarnivalOutgoingReadTick,
        outgoingReplyBg = CarnivalQuotedBubbleBg,
        outgoingReplyBar = Color.White,
        incomingBubble = CarnivalIncomingBubble,
        onIncomingBubble = CarnivalOnIncomingBubble,
        incomingTimestamp = CarnivalIncomingTimestamp,
        incomingReplyBg = CarnivalQuotedBubbleBg,
        incomingReplyBar = Color.White,
        quotedBubbleBg = CarnivalQuotedBubbleBg,
        quotedAccentBar = Color.White,
        composerBarBg = CarnivalSurface,
        composerPillBg = CarnivalComposerFill,
        selectedChatRow = CarnivalSurfaceElevated,
        chatFeedCanvas = CarnivalFeedBackdrop,
        datePillBg = CarnivalSurface.copy(alpha = .93f),
        datePillText = CarnivalTextPrimary,
        translucentBarBg = CarnivalSurface,
        opaqueBarBg = CarnivalSurface,
        barHairline = Color(0x33000000),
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
        dockActiveContent = CarnivalPrimary
    )

    MorganChatTheme.ESPRESSO_DARK -> MorganChatColors(
        isNoirDark = true,
        isMidnightCarnival = false,
        bubbleFontFamily = BodyFontFamily,
        hairlineBorder = EspressoHairline,
        outgoingBubble = EspressoPrimary,
        outgoingBubbleGradient = listOf(Color(0xFFFFBA94), EspressoPrimary, Color(0xFFFA8164)),
        onOutgoingBubble = EspressoOnPrimary,
        outgoingTimestamp = EspressoOnPrimary.copy(alpha = 0.80f),
        outgoingReadTick = EspressoOnPrimary,
        outgoingReplyBg = Color.Black.copy(alpha = 0.20f),
        outgoingReplyBar = EspressoAccentGold,
        incomingBubble = EspressoSurfaceElevated,
        onIncomingBubble = EspressoTextPrimary,
        incomingTimestamp = EspressoTextSecondary,
        incomingReplyBg = EspressoTextPrimary.copy(alpha = 0.06f),
        incomingReplyBar = EspressoPrimary,
        quotedBubbleBg = Color(0xCC26211D),
        quotedAccentBar = EspressoPrimary,
        composerBarBg = EspressoCanvas,
        composerPillBg = EspressoSurfaceElevated,
        selectedChatRow = EspressoSurfaceElevated,
        chatFeedCanvas = EspressoCanvas,
        datePillBg = EspressoSurfaceElevated,
        datePillText = EspressoTextSecondary,
        translucentBarBg = EspressoSurface,
        opaqueBarBg = EspressoCanvas,
        barHairline = EspressoHairline,
        shimmerBase = EspressoSurface,
        shimmerHighlight = EspressoSurfaceElevated,
        scallopedBadgeBg = EspressoPrimaryContainer,
        scallopedBadgeText = EspressoPrimary,
        displayAccent = EspressoPrimary,
        ctaGradientColors = listOf(EspressoPrimary, Color(0xFFCE5B34)),
        pastelFolders = CandyPastelFolders,
        dockBackground = EspressoSurface,
        dockBorder = Color.Transparent,
        dockContent = EspressoTextSecondary,
        dockActivePill = EspressoPrimaryContainer,
        dockActiveContent = EspressoPrimary
    )

    MorganChatTheme.OAT_LIGHT -> MorganChatColors(
        isNoirDark = false,
        isMidnightCarnival = false,
        bubbleFontFamily = BodyFontFamily,
        hairlineBorder = OatHairline,
        outgoingBubble = OatPrimary,
        outgoingBubbleGradient = listOf(Color(0xFFA43526), OatPrimary, Color(0xFF782015)),
        onOutgoingBubble = OatOnPrimary,
        outgoingTimestamp = OatOnPrimary.copy(alpha = 0.78f),
        outgoingReadTick = Color(0xFFDCEBE3),
        outgoingReplyBg = Color.Black.copy(alpha = 0.14f),
        outgoingReplyBar = OatSecondary,
        incomingBubble = OatSurface,
        onIncomingBubble = OatTextPrimary,
        incomingTimestamp = OatTextSecondary,
        incomingReplyBg = OatSurfaceSubtle,
        incomingReplyBar = OatPrimary,
        quotedBubbleBg = OatSurfaceElevated,
        quotedAccentBar = OatPrimary,
        composerBarBg = OatCanvas,
        composerPillBg = OatSurface,
        selectedChatRow = OatSurfaceElevated,
        chatFeedCanvas = OatCanvas,
        datePillBg = OatSurfaceElevated,
        datePillText = OatTextSecondary,
        translucentBarBg = OatSurface,
        opaqueBarBg = OatCanvas,
        barHairline = OatHairline,
        shimmerBase = OatSurfaceSubtle,
        shimmerHighlight = OatSurface,
        scallopedBadgeBg = OatPrimaryContainer,
        scallopedBadgeText = OatPrimary,
        displayAccent = OatPrimary,
        ctaGradientColors = listOf(OatPrimary, Color(0xFF2A6850)),
        pastelFolders = CandyPastelFolders,
        dockBackground = OatSurface,
        dockBorder = OatHairline,
        dockContent = OatTextSecondary,
        dockActivePill = OatPrimaryContainer,
        dockActiveContent = OatPrimary
    )

    MorganChatTheme.SAKURA_DUSK -> MorganChatColors(
        isNoirDark = true,
        isMidnightCarnival = false,
        bubbleFontFamily = BodyFontFamily,
        hairlineBorder = Color(0x28F29BC0),
        outgoingBubble = Color(0xFF7A2E52),
        outgoingBubbleGradient = listOf(Color(0xFF8C365E), Color(0xFF632346), Color(0xFF471B39)),
        onOutgoingBubble = Color(0xFFFFF5F8),
        outgoingTimestamp = Color(0xFFFFF5F8).copy(alpha = 0.80f),
        outgoingReadTick = Color(0xFFF7A9C8),
        outgoingReplyBg = Color.Black.copy(alpha = 0.24f),
        outgoingReplyBar = Color(0xFFF29BC0),
        incomingBubble = Color(0xFF23192A),
        onIncomingBubble = Color(0xFFF4ECF8),
        incomingTimestamp = Color(0xFFCBB8D6),
        incomingReplyBg = Color(0xFFF29BC0).copy(alpha = 0.10f),
        incomingReplyBar = Color(0xFFF29BC0),
        quotedBubbleBg = Color(0xFF2D2036),
        quotedAccentBar = Color(0xFFF29BC0),
        composerBarBg = Color(0xFF1A1220),
        composerPillBg = Color(0xFF251A2D),
        selectedChatRow = Color(0xFF291D32),
        chatFeedCanvas = Color(0xFF130D18),
        datePillBg = Color(0xCC261B2E),
        datePillText = Color(0xFFD5C3DE),
        translucentBarBg = Color(0xFF1A1220),
        opaqueBarBg = Color(0xFF1A1220),
        barHairline = Color.White.copy(alpha = 0.08f),
        shimmerBase = Color(0xFF1A1220),
        shimmerHighlight = Color(0xFF291D32),
        scallopedBadgeBg = Color(0xFF632346),
        scallopedBadgeText = Color(0xFFFFF0F6),
        displayAccent = Color(0xFFF29BC0),
        ctaGradientColors = listOf(Color(0xFFF29BC0), Color(0xFFD16996)),
        pastelFolders = CandyPastelFolders,
        dockBackground = Color(0xFF1A1220),
        dockBorder = Color(0x24F29BC0),
        dockContent = Color(0xFFCBB8D6),
        dockActivePill = Color(0xFF632346),
        dockActiveContent = Color(0xFFF29BC0)
    )

    MorganChatTheme.MATCHA_PAPER -> MorganChatColors(
        isNoirDark = false,
        isMidnightCarnival = false,
        bubbleFontFamily = BodyFontFamily,
        hairlineBorder = Color(0xFFCDD8C4),
        outgoingBubble = Color(0xFF2D6046),
        outgoingBubbleGradient = listOf(Color(0xFF3E7858), Color(0xFF2A5B43), Color(0xFF1E4232)),
        onOutgoingBubble = Color(0xFFFAFBF8),
        outgoingTimestamp = Color(0xFFFAFBF8).copy(alpha = 0.82f),
        outgoingReadTick = Color(0xFFCDE9D6),
        outgoingReplyBg = Color.Black.copy(alpha = 0.16f),
        outgoingReplyBar = Color(0xFFCDE9D6),
        incomingBubble = Color(0xFFFCFDF9),
        onIncomingBubble = Color(0xFF18241C),
        incomingTimestamp = Color(0xFF516359),
        incomingReplyBg = Color(0xFFE6ECE0),
        incomingReplyBar = Color(0xFF2D6046),
        quotedBubbleBg = Color(0xFFEDF1E7),
        quotedAccentBar = Color(0xFF2D6046),
        composerBarBg = Color(0xFFEDF1E7),
        composerPillBg = Color(0xFFFCFDF9),
        selectedChatRow = Color(0xFFE3EADD),
        chatFeedCanvas = Color(0xFFEDF1E7),
        datePillBg = Color(0xE6FCFDF9),
        datePillText = Color(0xFF475A50),
        translucentBarBg = Color(0xFFFAFBF8),
        opaqueBarBg = Color(0xFFFAFBF8),
        barHairline = Color(0xFFD5DFCC),
        shimmerBase = Color(0xFFE3EADD),
        shimmerHighlight = Color(0xFFFCFDF9),
        scallopedBadgeBg = Color(0xFFD6E8DC),
        scallopedBadgeText = Color(0xFF26533D),
        displayAccent = Color(0xFF2D6046),
        ctaGradientColors = listOf(Color(0xFF3E7858), Color(0xFF8C5A3C)),
        pastelFolders = CandyPastelFolders,
        dockBackground = Color(0xFFFAFBF8),
        dockBorder = Color(0xFFD5DFCC),
        dockContent = Color(0xFF516359),
        dockActivePill = Color(0xFFD6E8DC),
        dockActiveContent = Color(0xFF26533D)
    )

    MorganChatTheme.OCEAN_ABYSS -> MorganChatColors(
        isNoirDark = true,
        isMidnightCarnival = false,
        bubbleFontFamily = BodyFontFamily,
        hairlineBorder = Color(0x2460D4F7),
        outgoingBubble = Color(0xFF0F5B78),
        outgoingBubbleGradient = listOf(Color(0xFF147290), Color(0xFF0E4F6E), Color(0xFF102E4A)),
        onOutgoingBubble = Color(0xFFF0FAFF),
        outgoingTimestamp = Color(0xFFF0FAFF).copy(alpha = 0.80f),
        outgoingReadTick = Color(0xFF7CE3FF),
        outgoingReplyBg = Color.Black.copy(alpha = 0.22f),
        outgoingReplyBar = Color(0xFF60D4F7),
        incomingBubble = Color(0xFF122634),
        onIncomingBubble = Color(0xFFE3F2FA),
        incomingTimestamp = Color(0xFF9BBAC8),
        incomingReplyBg = Color(0xFF60D4F7).copy(alpha = 0.10f),
        incomingReplyBar = Color(0xFF60D4F7),
        quotedBubbleBg = Color(0xFF183040),
        quotedAccentBar = Color(0xFF60D4F7),
        composerBarBg = Color(0xFF0D1C26),
        composerPillBg = Color(0xFF142A39),
        selectedChatRow = Color(0xFF142A39),
        chatFeedCanvas = Color(0xFF07131B),
        datePillBg = Color(0xCC132B3B),
        datePillText = Color(0xFFA8C7D6),
        translucentBarBg = Color(0xFF0D1C26),
        opaqueBarBg = Color(0xFF0D1C26),
        barHairline = Color.White.copy(alpha = 0.08f),
        shimmerBase = Color(0xFF0D1C26),
        shimmerHighlight = Color(0xFF142A39),
        scallopedBadgeBg = Color(0xFF124A64),
        scallopedBadgeText = Color(0xFF7CE3FF),
        displayAccent = Color(0xFF60D4F7),
        ctaGradientColors = listOf(Color(0xFF56D4F5), Color(0xFF1B7BA2)),
        pastelFolders = CandyPastelFolders,
        dockBackground = Color(0xFF0D1C26),
        dockBorder = Color(0x2260D4F7),
        dockContent = Color(0xFF9BBAC8),
        dockActivePill = Color(0xFF124A64),
        dockActiveContent = Color(0xFF60D4F7)
    )

    MorganChatTheme.AMBER_VINYL -> MorganChatColors(
        isNoirDark = true,
        isMidnightCarnival = false,
        bubbleFontFamily = BodyFontFamily,
        hairlineBorder = Color(0x26E9B263),
        outgoingBubble = Color(0xFF7A441A),
        outgoingBubbleGradient = listOf(Color(0xFF965621), Color(0xFF6B3A15), Color(0xFF472710)),
        onOutgoingBubble = Color(0xFFFFF8EE),
        outgoingTimestamp = Color(0xFFFFF8EE).copy(alpha = 0.80f),
        outgoingReadTick = Color(0xFFF5C573),
        outgoingReplyBg = Color.Black.copy(alpha = 0.22f),
        outgoingReplyBar = Color(0xFFF0B866),
        incomingBubble = Color(0xFF241B14),
        onIncomingBubble = Color(0xFFF6EDE1),
        incomingTimestamp = Color(0xFFCBB59D),
        incomingReplyBg = Color(0xFFF0B866).copy(alpha = 0.10f),
        incomingReplyBar = Color(0xFFF0B866),
        quotedBubbleBg = Color(0xFF2E2218),
        quotedAccentBar = Color(0xFFF0B866),
        composerBarBg = Color(0xFF1C1510),
        composerPillBg = Color(0xFF261D15),
        selectedChatRow = Color(0xFF2A2017),
        chatFeedCanvas = Color(0xFF140F0B),
        datePillBg = Color(0xCC291F16),
        datePillText = Color(0xFFD4BEA5),
        translucentBarBg = Color(0xFF1C1510),
        opaqueBarBg = Color(0xFF1C1510),
        barHairline = Color.White.copy(alpha = 0.08f),
        shimmerBase = Color(0xFF1C1510),
        shimmerHighlight = Color(0xFF2A2017),
        scallopedBadgeBg = Color(0xFF643613),
        scallopedBadgeText = Color(0xFFF5C573),
        displayAccent = Color(0xFFF0B866),
        ctaGradientColors = listOf(Color(0xFFF0B866), Color(0xFFC97834)),
        pastelFolders = CandyPastelFolders,
        dockBackground = Color(0xFF1C1510),
        dockBorder = Color(0x24E9B263),
        dockContent = Color(0xFFCBB59D),
        dockActivePill = Color(0xFF643613),
        dockActiveContent = Color(0xFFF0B866)
    )

    MorganChatTheme.NOTHING -> MorganChatColors(
        isNoirDark = true,
        isMidnightCarnival = false,
        isNothing = true,
        bubbleFontFamily = BodyFontFamily,
        hairlineBorder = Color(0xFF2C2C30),
        outgoingBubble = Color(0xFFF2F2F2),
        outgoingBubbleGradient = listOf(Color(0xFFFFFFFF), Color(0xFFE8E8EA)),
        onOutgoingBubble = Color(0xFF000000),
        outgoingTimestamp = Color(0xFF4A4A4E),
        outgoingReadTick = NothingSignalRed,
        outgoingReplyBg = Color(0x14000000),
        outgoingReplyBar = NothingSignalRed,
        incomingBubble = Color(0xFF0C0C0E),
        onIncomingBubble = Color(0xFFF5F5F5),
        incomingTimestamp = Color(0xFF9A9A9E),
        incomingReplyBg = Color(0xFF161618),
        incomingReplyBar = NothingSignalRed,
        quotedBubbleBg = Color(0xFF141416),
        quotedAccentBar = NothingSignalRed,
        composerBarBg = Color(0xFF000000),
        composerPillBg = Color(0xFF101012),
        selectedChatRow = Color(0xFF161618),
        chatFeedCanvas = Color(0xFF000000),
        datePillBg = Color(0xE60C0C0E),
        datePillText = Color(0xFFD4D4D8),
        translucentBarBg = Color(0xFF050505),
        opaqueBarBg = Color(0xFF000000),
        barHairline = Color(0xFF26262A),
        shimmerBase = Color(0xFF0A0A0C),
        shimmerHighlight = Color(0xFF1A1A1E),
        scallopedBadgeBg = NothingSignalRed,
        scallopedBadgeText = Color(0xFFFFFFFF),
        displayAccent = NothingSignalRed,
        ctaGradientColors = listOf(Color(0xFFFFFFFF), Color(0xFFD8D8DC)),
        pastelFolders = CandyPastelFolders,
        dockBackground = Color(0xFF0A0A0C),
        dockBorder = Color(0xFF2C2C30),
        dockContent = Color(0xFF9A9A9E),
        dockActivePill = Color(0xFF1A1A1E),
        dockActiveContent = Color(0xFFFFFFFF)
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

private val FallbackEspressoChatColors = buildChatColors(MorganChatTheme.ESPRESSO_DARK)

val LocalMorganColors = staticCompositionLocalOf { EspressoDarkMorganColors }
val LocalMorganChatColors = staticCompositionLocalOf { FallbackEspressoChatColors }
val LocalMorganHeaderArtworkMode = staticCompositionLocalOf { HeaderArtworkModes.AUTO }

object MorganThemeDefaults {
    val colors: MorganColors
        @Composable get() = LocalMorganColors.current

    val chatColors: MorganChatColors
        @Composable get() = LocalMorganChatColors.current

    val overlayColors: MorganOverlayColors
        @Composable get() {
            val chat = LocalMorganChatColors.current
            return when {
                chat.isNothing -> NothingOverlayColors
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
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Global root App Theme — strictly Espresso Dark (default) or Oat Paper Light.
 * Never applies Midnight Carnival globally.
 */
@Composable
fun MorganTheme(
    themeSettings: ThemeSettings = ThemeSettings(),
    content: @Composable () -> Unit
) {
    val isOatLight = themeSettings.themeMode == ThemeMode.OAT_LIGHT
    val isNothing = themeSettings.themeMode == ThemeMode.NOTHING
    val baseMorganColors = morganColorsForMode(themeSettings.themeMode)
    val isCinematic = baseMorganColors.isCinematicTheme
    val baseColorScheme = when {
        isNothing -> buildChatColorScheme(NothingColors)
        isCinematic -> cinematicColorScheme(baseMorganColors)
        isOatLight -> buildOatLightColorScheme()
        else -> buildEspressoDarkColorScheme()
    }
    val accent = when {
        isNothing -> NothingColors.primary
        isCinematic -> baseMorganColors.primary
        else -> accentSwatchColor(themeSettings.accentPalette, !isOatLight)
    }
    val onAccent = when {
        isNothing -> NothingColors.onPrimary
        else -> resolveContrastForeground(
            background = accent,
            darkInk = if (isCinematic) baseMorganColors.onPrimary else Color(0xFF141210),
            lightCream = Color(0xFFFAF8F4)
        )
    }
    val oledActive = !isNothing && themeSettings.oledPureBlack && !isOatLight
    val morganColors = baseMorganColors.copy(
        canvas = if (oledActive) Color.Black else baseMorganColors.canvas,
        surface = if (oledActive) Color.Black else baseMorganColors.surface,
        surfaceElevated = if (oledActive) Color(0xFF080808) else baseMorganColors.surfaceElevated,
        hairline = if (oledActive) EspressoTextPrimary.copy(alpha = 0.16f) else baseMorganColors.hairline,
        primary = accent,
        onPrimary = onAccent
    )
    val colorScheme = baseColorScheme.copy(
        primary = accent,
        onPrimary = onAccent,
        background = morganColors.canvas,
        surface = morganColors.surface,
        surfaceContainer = morganColors.surface,
        surfaceContainerHigh = morganColors.surfaceElevated
    )
    // Outer app chat-color tokens strictly match the global App Theme (never Midnight Carnival)
    val outerChatColors = when {
        isNothing -> buildChatColors(MorganChatTheme.NOTHING)
        isCinematic -> buildCinematicChatColors(buildChatColors(MorganChatTheme.ESPRESSO_DARK), morganColors)
        else -> buildChatColors(if (isOatLight) MorganChatTheme.OAT_LIGHT else MorganChatTheme.ESPRESSO_DARK)
    }

    val view = LocalView.current
    // Avoid layering the system click over Morgan's own contact sound.
    androidx.compose.runtime.DisposableEffect(view) {
        val original = view.isSoundEffectsEnabled
        view.isSoundEffectsEnabled = false
        onDispose { view.isSoundEffectsEnabled = original }
    }
    if (!view.isInEditMode) {
        LaunchedEffect(isOatLight, view) {
            val window = view.context.findActivity()?.window ?: return@LaunchedEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = isOatLight
            insetsController.isAppearanceLightNavigationBars = isOatLight
        }
    }

    CompositionLocalProvider(
        LocalMorganColors provides morganColors,
        LocalMorganChatColors provides outerChatColors,
        LocalMorganHeaderArtworkMode provides themeSettings.headerArtworkMode
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = if (isNothing) NothingTypography else MorganTypography,
            shapes = if (isNothing) NothingShapes else MorganShapes,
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
    chatTheme: MorganChatTheme = MorganChatTheme.MIDNIGHT_CARNIVAL,
    updateSystemBars: Boolean = false,
    content: @Composable () -> Unit
) {
    val activeOuter = LocalMorganColors.current
    val outerIsDark = activeOuter.isDark
    val useCinematic = activeOuter.isCinematicTheme && chatTheme == MorganChatTheme.MIDNIGHT_CARNIVAL
    val useNothingTypography = activeOuter.isNothing || chatTheme == MorganChatTheme.NOTHING
    val scopedColors = if (useCinematic) activeOuter.copy(isMidnightCarnival = true) else when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> MidnightCarnivalMorganColors
        MorganChatTheme.ESPRESSO_DARK -> EspressoDarkMorganColors
        MorganChatTheme.OAT_LIGHT -> OatLightMorganColors
        MorganChatTheme.SAKURA_DUSK -> SakuraDuskMorganColors
        MorganChatTheme.MATCHA_PAPER -> MatchaPaperMorganColors
        MorganChatTheme.OCEAN_ABYSS -> OceanAbyssMorganColors
        MorganChatTheme.AMBER_VINYL -> AmberVinylMorganColors
        MorganChatTheme.NOTHING -> NothingColors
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
    }
    val scopedChatColors = androidx.compose.runtime.remember(chatTheme, useCinematic, activeOuter.themeMode) {
        val base = buildChatColors(chatTheme)
        if (!useCinematic) base else buildCinematicChatColors(base, activeOuter)
    }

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
            typography = if (useNothingTypography) NothingTypography else MorganTypography,
            shapes = if (useNothingTypography) NothingShapes else MorganShapes,
            content = content
        )
    }
}
