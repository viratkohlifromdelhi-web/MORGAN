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
    val focus: Color = accentGold
) {
    val gold: Color get() = accentGold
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
    success = EspressoSecondary,
    focus = EspressoFocus
)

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
    success = OatSecondary,
    focus = OatFocus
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
    success = CarnivalSecondary,
    focus = CarnivalFocus
)

@Immutable
data class MorganChatColors(
    val isNoirDark: Boolean,
    val isMidnightCarnival: Boolean = false,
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
    onSecondary = Color(0xFF2B1B05),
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

private fun buildChatColors(chatTheme: MorganChatTheme): MorganChatColors = when (chatTheme) {
    MorganChatTheme.MIDNIGHT_CARNIVAL -> MorganChatColors(
        isNoirDark = true,
        isMidnightCarnival = true,
        bubbleFontFamily = BubbleSerifFontFamily,
        hairlineBorder = CarnivalHairline,
        outgoingBubble = CarnivalOutgoingBubble,
        outgoingBubbleGradient = listOf(Color(0xFFACF2DB), CarnivalOutgoingBubble, Color(0xFF79DACC)),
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
        outgoingBubbleGradient = listOf(Color(0xFFFFCC9E), EspressoPrimary, Color(0xFFF59778)),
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
        outgoingBubbleGradient = listOf(Color(0xFF226759), OatPrimary, Color(0xFF11473E)),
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
}

fun accentSwatchColor(accent: AccentPalette, isDark: Boolean): Color = when (accent) {
    AccentPalette.NOIR_GRADIENT -> if (isDark) EspressoPrimary else OatPrimary
    AccentPalette.EMERALD -> if (isDark) EspressoSecondary else OatPrimary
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

    val baseMorganColors = if (isOatLight) {
        OatLightMorganColors
    } else {
        EspressoDarkMorganColors
    }
    val baseColorScheme = if (isOatLight) {
        buildOatLightColorScheme()
    } else {
        buildEspressoDarkColorScheme()
    }
    val accent = accentSwatchColor(themeSettings.accentPalette, !isOatLight)
    val onAccent = resolveContrastForeground(
        background = accent,
        darkInk = Color(0xFF141210),
        lightCream = Color(0xFFFAF8F4)
    )
    val oledActive = themeSettings.oledPureBlack && !isOatLight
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
    val outerChatColors = buildChatColors(
        if (isOatLight) MorganChatTheme.OAT_LIGHT else MorganChatTheme.ESPRESSO_DARK
    )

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
            typography = MorganTypography,
            shapes = MorganShapes,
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
    val outerIsDark = LocalMorganColors.current.isDark
    val scopedColors = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> MidnightCarnivalMorganColors
        MorganChatTheme.ESPRESSO_DARK -> EspressoDarkMorganColors
        MorganChatTheme.OAT_LIGHT -> OatLightMorganColors
    }
    val scopedColorScheme = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> buildMidnightCarnivalColorScheme()
        MorganChatTheme.ESPRESSO_DARK -> buildEspressoDarkColorScheme()
        MorganChatTheme.OAT_LIGHT -> buildOatLightColorScheme()
    }
    val scopedChatColors = buildChatColors(chatTheme)

    val view = LocalView.current
    if (updateSystemBars && !view.isInEditMode) {
        val chatUsesLightBars = chatTheme == MorganChatTheme.OAT_LIGHT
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
            typography = MorganTypography,
            shapes = MorganShapes,
            content = content
        )
    }
}
