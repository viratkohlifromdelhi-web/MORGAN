package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.AccentPalette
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
 * Curated semantic design tokens for Morgan's editorial palettes:
 * - Espresso & Terracotta (Warm Dark Default)
 * - Oat Paper & Matcha (Editorial Light)
 */
@Immutable
data class MorganColors(
    val isDark: Boolean,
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
    val hairline: Color
)

val EspressoDarkMorganColors = MorganColors(
    isDark = true,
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
    hairline = EspressoHairline
)

val OatLightMorganColors = MorganColors(
    isDark = false,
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
    hairline = OatHairline
)

@Immutable
data class MorganChatColors(
    val isNoirDark: Boolean,
    val hairlineBorder: Color,
    val outgoingBubble: Color,
    val outgoingBubbleGradient: List<Color>,
    val onOutgoingBubble: Color,
    val outgoingTimestamp: Color,
    val outgoingReplyBg: Color,
    val outgoingReplyBar: Color,
    val incomingBubble: Color,
    val onIncomingBubble: Color,
    val incomingTimestamp: Color,
    val incomingReplyBg: Color,
    val incomingReplyBar: Color,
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

    val outgoingBubbleBrush: Brush
        get() = Brush.linearGradient(outgoingBubbleGradient)
}

private fun buildOatLightColorScheme(): ColorScheme = lightColorScheme(
    primary = OatPrimary,
    onPrimary = OatOnPrimary,
    primaryContainer = OatPrimaryContainer,
    onPrimaryContainer = Color(0xFF0E2B20),
    secondary = OatSecondary,
    onSecondary = OatOnPrimary,
    secondaryContainer = OatSecondaryContainer,
    onSecondaryContainer = OatTextPrimary,
    tertiary = OatAccentGold,
    onTertiary = OatOnPrimary,
    tertiaryContainer = PastelYellow,
    onTertiaryContainer = OatTextPrimary,
    background = OatCanvas,
    onBackground = OatTextPrimary,
    surface = OatSurface,
    onSurface = OatTextPrimary,
    surfaceVariant = OatSurfaceSubtle,
    onSurfaceVariant = OatTextSecondary,
    surfaceContainerLowest = OatSurface,
    surfaceContainerLow = OatSurfaceSubtle,
    surfaceContainer = OatSurface,
    surfaceContainerHigh = OatSurfaceElevated,
    surfaceContainerHighest = OatSurfaceHighest,
    outline = CandyOutline,
    outlineVariant = OatHairline,
    error = OatDanger,
    onError = OatOnPrimary,
    errorContainer = OatDangerContainer,
    onErrorContainer = OnErrorContainerLight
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

private fun buildChatColors(useDark: Boolean): MorganChatColors {
    if (!useDark) {
        return MorganChatColors(
            isNoirDark = false,
            hairlineBorder = OatHairline,
            outgoingBubble = OatPrimary,
            outgoingBubbleGradient = listOf(OatPrimary, OatPrimary),
            onOutgoingBubble = OatOnPrimary,
            outgoingTimestamp = OatOnPrimary.copy(alpha = 0.78f),
            outgoingReplyBg = Color.Black.copy(alpha = 0.14f),
            outgoingReplyBar = OatAccentGold,
            incomingBubble = OatSurface,
            onIncomingBubble = OatTextPrimary,
            incomingTimestamp = OatTextSecondary,
            incomingReplyBg = OatSurfaceSubtle,
            incomingReplyBar = OatPrimary,
            selectedChatRow = OatSurfaceElevated,
            chatFeedCanvas = OatCanvas,
            datePillBg = OatSurfaceElevated,
            datePillText = OatTextSecondary,
            translucentBarBg = OatSurface,
            opaqueBarBg = OatCanvas,
            barHairline = OatHairline,
            shimmerBase = OatSurfaceElevated,
            shimmerHighlight = OatCanvas,
            scallopedBadgeBg = OatPrimaryContainer,
            scallopedBadgeText = OatPrimary,
            displayAccent = OatPrimary,
            ctaGradientColors = listOf(OatPrimary, Color(0xFF26624B)),
            pastelFolders = CandyPastelFolders,
            dockBackground = OatSurface,
            dockBorder = Color.Transparent,
            dockContent = OatTextSecondary,
            dockActivePill = OatPrimaryContainer,
            dockActiveContent = OatPrimary
        )
    } else {
        return MorganChatColors(
            isNoirDark = true,
            hairlineBorder = EspressoHairline,
            outgoingBubble = EspressoPrimary,
            outgoingBubbleGradient = listOf(EspressoPrimary, EspressoPrimary),
            onOutgoingBubble = EspressoOnPrimary,
            outgoingTimestamp = EspressoOnPrimary.copy(alpha = 0.80f),
            outgoingReplyBg = Color.Black.copy(alpha = 0.20f),
            outgoingReplyBar = EspressoAccentGold,
            incomingBubble = Color(0xFF24201C),
            onIncomingBubble = EspressoTextPrimary,
            incomingTimestamp = EspressoTextSecondary,
            incomingReplyBg = EspressoTextPrimary.copy(alpha = 0.06f),
            incomingReplyBar = EspressoPrimary,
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
    }
}

fun accentSwatchColor(accent: AccentPalette, isDark: Boolean): Color = when (accent) {
    AccentPalette.NOIR_GRADIENT -> if (isDark) EspressoPrimary else OatPrimary
    AccentPalette.EMERALD -> if (isDark) EspressoSecondary else OatPrimary
    AccentPalette.OCEAN -> if (isDark) OceanPrimaryDark else OceanPrimaryLight
    AccentPalette.ROSE -> if (isDark) RosePrimaryDark else RosePrimaryLight
    AccentPalette.VIOLET -> if (isDark) VioletPrimaryDark else VioletPrimaryLight
    AccentPalette.DYNAMIC -> if (isDark) EspressoAccentGold else OatSecondary
}

private val FallbackDarkChatColors = buildChatColors(useDark = true)

val LocalMorganColors = staticCompositionLocalOf { EspressoDarkMorganColors }
val LocalMorganChatColors = staticCompositionLocalOf { FallbackDarkChatColors }

object MorganThemeDefaults {
    val colors: MorganColors
        @Composable get() = LocalMorganColors.current

    val chatColors: MorganChatColors
        @Composable get() = LocalMorganChatColors.current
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

@Composable
fun MorganTheme(
    themeSettings: ThemeSettings = ThemeSettings(),
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeSettings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val morganColors = if (useDark) EspressoDarkMorganColors else OatLightMorganColors
    val colorScheme = if (useDark) buildEspressoDarkColorScheme() else buildOatLightColorScheme()
    val chatColors = buildChatColors(useDark = useDark)

    // Keep system status bar and navigation bar icon luminance cleanly synchronized with Espresso Dark / Oat Light
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !useDark
            insetsController.isAppearanceLightNavigationBars = !useDark
        }
    }

    CompositionLocalProvider(
        LocalMorganColors provides morganColors,
        LocalMorganChatColors provides chatColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MorganTypography,
            shapes = MorganShapes,
            content = content
        )
    }
}
