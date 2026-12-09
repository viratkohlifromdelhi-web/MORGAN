package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.AccentPalette
import com.example.data.ThemeMode
import com.example.data.ThemeSettings

val MorganShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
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

private fun buildCandyLightColorScheme(accent: AccentPalette): ColorScheme {
    val (primary, container, onContainer) = when (accent) {
        AccentPalette.EMERALD -> Triple(EmeraldPrimaryLight, EmeraldContainerLight, EmeraldOnContainerLight)
        AccentPalette.OCEAN -> Triple(OceanPrimaryLight, OceanContainerLight, OceanOnContainerLight)
        AccentPalette.ROSE -> Triple(RosePrimaryLight, RoseContainerLight, RoseOnContainerLight)
        AccentPalette.VIOLET -> Triple(VioletPrimaryLight, VioletContainerLight, VioletOnContainerLight)
        AccentPalette.NOIR_GRADIENT, AccentPalette.DYNAMIC -> Triple(
            CandyOrange,
            CandyOrangeContainer,
            CandyOnOrangeContainer
        )
    }
    return lightColorScheme(
        primary = primary,
        onPrimary = Color.White,
        primaryContainer = container,
        onPrimaryContainer = onContainer,
        secondary = NoirGradientPurple,
        onSecondary = Color.White,
        secondaryContainer = PastelLavender,
        onSecondaryContainer = CandyInk,
        tertiary = CandyAcidLime,
        onTertiary = CandyAcidLimeInk,
        tertiaryContainer = PastelMint,
        onTertiaryContainer = CandyInk,
        background = CandyCanvas,
        onBackground = CandyInk,
        surface = CandySurface,
        onSurface = CandyInk,
        surfaceVariant = CandySurfaceLow,
        onSurfaceVariant = CandyMutedInk,
        surfaceContainerLowest = CandySurface,
        surfaceContainerLow = CandySurface,
        surfaceContainer = CandySurface,
        surfaceContainerHigh = CandySurfaceLow,
        surfaceContainerHighest = CandySurfaceHigh,
        outline = CandyOutline,
        outlineVariant = CandyOutlineVariant,
        error = ErrorLight,
        onError = OnErrorLight,
        errorContainer = ErrorContainerLight,
        onErrorContainer = OnErrorContainerLight
    )
}

private fun buildNoirDarkColorScheme(accent: AccentPalette, oledPureBlack: Boolean): ColorScheme {
    val (primary, onPrimary, container, onContainer) = when (accent) {
        AccentPalette.EMERALD -> listOf(EmeraldPrimaryDark, EmeraldOnPrimaryDark, EmeraldContainerDark, EmeraldOnContainerDark)
        AccentPalette.OCEAN -> listOf(OceanPrimaryDark, OceanOnPrimaryDark, OceanContainerDark, OceanOnContainerDark)
        AccentPalette.ROSE -> listOf(RosePrimaryDark, RoseOnPrimaryDark, RoseContainerDark, RoseOnContainerDark)
        AccentPalette.VIOLET -> listOf(VioletPrimaryDark, VioletOnPrimaryDark, VioletContainerDark, VioletOnContainerDark)
        AccentPalette.NOIR_GRADIENT, AccentPalette.DYNAMIC -> listOf(
            NoirGradientPurple,
            Color.White,
            Color(0xFF251E38),
            Color(0xFFF3ECFF)
        )
    }

    val bg = if (oledPureBlack) OledPureBlackBackground else NoirCanvas
    val surface = if (oledPureBlack) OledSurface else NoirSurface
    val card = if (oledPureBlack) OledSurfaceContainer else NoirCard
    val elevated = if (oledPureBlack) OledSurfaceHigh else NoirCardElevated

    return darkColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = container,
        onPrimaryContainer = onContainer,
        secondary = NoirGradientMagenta,
        onSecondary = Color.White,
        secondaryContainer = Color(0xFF2A1B2E),
        onSecondaryContainer = Color(0xFFFFE5F3),
        tertiary = NoirGradientAmber,
        onTertiary = NoirSentInk,
        tertiaryContainer = Color(0xFF2A2210),
        onTertiaryContainer = Color(0xFFFFF0C8),
        background = bg,
        onBackground = NoirOffWhiteText,
        surface = surface,
        onSurface = NoirOffWhiteText,
        surfaceVariant = card,
        onSurfaceVariant = NoirMutedText,
        surfaceContainerLowest = bg,
        surfaceContainerLow = surface,
        surfaceContainer = card,
        surfaceContainerHigh = elevated,
        surfaceContainerHighest = NoirCardHighest,
        outline = NoirOutline,
        outlineVariant = NoirOutlineVariant,
        error = ErrorDark,
        onError = OnErrorDark,
        errorContainer = ErrorContainerDark,
        onErrorContainer = OnErrorContainerDark
    )
}

private fun buildChatColors(
    useDark: Boolean,
    accent: AccentPalette,
    oledPureBlack: Boolean,
    scheme: ColorScheme
): MorganChatColors {
    val gradientCta = listOf(NoirGradientPurple, NoirGradientMagenta, NoirGradientAmber)

    if (!useDark) {
        val outgoingGradient = when (accent) {
            AccentPalette.EMERALD -> listOf(EmeraldPrimaryLight, Color(0xFF176B53))
            AccentPalette.OCEAN -> listOf(OceanPrimaryLight, Color(0xFF1F74C6))
            AccentPalette.ROSE -> listOf(RosePrimaryLight, Color(0xFFC13D6B))
            AccentPalette.VIOLET -> listOf(VioletPrimaryLight, Color(0xFF7258C9))
            AccentPalette.NOIR_GRADIENT, AccentPalette.DYNAMIC -> listOf(ObsidianIndigoStart, ObsidianIndigoEnd)
        }
        val outgoing = outgoingGradient.first()
        return MorganChatColors(
            isNoirDark = false,
            hairlineBorder = CandyHairline,
            outgoingBubble = outgoing,
            outgoingBubbleGradient = outgoingGradient,
            onOutgoingBubble = Color.White,
            outgoingTimestamp = Color.White.copy(alpha = 0.76f),
            outgoingReplyBg = Color.Black.copy(alpha = 0.14f),
            outgoingReplyBar = Color.White.copy(alpha = 0.85f),
            incomingBubble = CandySurface,
            onIncomingBubble = CandyInk,
            incomingTimestamp = CandyMutedInk,
            incomingReplyBg = CandySurfaceLow,
            incomingReplyBar = outgoing,
            selectedChatRow = CandySurfaceLow,
            chatFeedCanvas = CandyCanvas,
            datePillBg = Color(0xFFE9E7E0),
            datePillText = CandyMutedInk,
            translucentBarBg = CandyCanvas,
            opaqueBarBg = CandyCanvas,
            barHairline = Color.Black.copy(alpha = 0.08f),
            shimmerBase = Color(0xFFEAE7DF),
            shimmerHighlight = Color(0xFFF7F6F2),
            scallopedBadgeBg = CandyAcidLime,
            scallopedBadgeText = CandyAcidLimeInk,
            displayAccent = ObsidianIndigoStart,
            ctaGradientColors = gradientCta,
            pastelFolders = CandyPastelFolders,
            dockBackground = Color(0xFFFFFFFF),
            dockBorder = Color.Black.copy(alpha = 0.08f),
            dockContent = Color(0xFF7B7E8C),
            dockActivePill = ObsidianIndigoEnd.copy(alpha = 0.12f),
            dockActiveContent = ObsidianIndigoStart
        )
    } else {
        val canvas = if (oledPureBlack) OledPureBlackBackground else NoirCanvas
        val barSurface = if (oledPureBlack) OledSurface else ObsidianBarBg
        val outgoingGradient = when (accent) {
            AccentPalette.EMERALD -> listOf(Color(0xFF126E55), Color(0xFF1A8A6C))
            AccentPalette.OCEAN -> listOf(Color(0xFF1D5FA8), Color(0xFF2876CC))
            AccentPalette.ROSE -> listOf(Color(0xFFB52B5D), Color(0xFFD23A72))
            AccentPalette.VIOLET, AccentPalette.NOIR_GRADIENT, AccentPalette.DYNAMIC ->
                listOf(ObsidianIndigoStart, ObsidianIndigoEnd)
        }
        val outgoing = outgoingGradient.first()
        return MorganChatColors(
            isNoirDark = true,
            hairlineBorder = NoirHairline,
            outgoingBubble = outgoing,
            outgoingBubbleGradient = outgoingGradient,
            onOutgoingBubble = Color.White,
            outgoingTimestamp = Color.White.copy(alpha = 0.72f),
            outgoingReplyBg = Color.Black.copy(alpha = 0.22f),
            outgoingReplyBar = Color.White.copy(alpha = 0.82f),
            incomingBubble = NoirReceivedBubble,
            onIncomingBubble = NoirOffWhiteText,
            incomingTimestamp = NoirMutedText,
            incomingReplyBg = Color.White.copy(alpha = 0.06f),
            incomingReplyBar = ObsidianIndigoEnd,
            selectedChatRow = NoirCardElevated,
            chatFeedCanvas = canvas,
            datePillBg = ObsidianDatePillBg,
            datePillText = ObsidianDatePillText,
            translucentBarBg = barSurface,
            opaqueBarBg = barSurface,
            barHairline = Color.White.copy(alpha = 0.07f),
            shimmerBase = Color(0xFF15161E),
            shimmerHighlight = Color(0xFF21222E),
            scallopedBadgeBg = CandyAcidLime,
            scallopedBadgeText = CandyAcidLimeInk,
            displayAccent = ObsidianIndigoEnd,
            ctaGradientColors = gradientCta,
            pastelFolders = CandyPastelFolders,
            dockBackground = ObsidianDockBg,
            dockBorder = Color.White.copy(alpha = 0.10f),
            dockContent = ObsidianDockInactiveText,
            dockActivePill = ObsidianIndigoEnd.copy(alpha = 0.18f),
            dockActiveContent = ObsidianDockActiveText
        )
    }
}

fun accentSwatchColor(accent: AccentPalette, isDark: Boolean): Color = when (accent) {
    AccentPalette.NOIR_GRADIENT -> if (isDark) NoirGradientPurple else CandyOrange
    AccentPalette.EMERALD -> if (isDark) EmeraldPrimaryDark else EmeraldPrimaryLight
    AccentPalette.OCEAN -> if (isDark) OceanPrimaryDark else OceanPrimaryLight
    AccentPalette.ROSE -> if (isDark) RosePrimaryDark else RosePrimaryLight
    AccentPalette.VIOLET -> if (isDark) VioletPrimaryDark else VioletPrimaryLight
    AccentPalette.DYNAMIC -> if (isDark) Color(0xFF8AB4F8) else Color(0xFF3F6AA6)
}

private val FallbackDarkChatColors = buildChatColors(
    useDark = true,
    accent = AccentPalette.NOIR_GRADIENT,
    oledPureBlack = false,
    scheme = buildNoirDarkColorScheme(AccentPalette.NOIR_GRADIENT, oledPureBlack = false)
)

val LocalMorganChatColors = staticCompositionLocalOf { FallbackDarkChatColors }

object MorganThemeDefaults {
    val chatColors: MorganChatColors
        @Composable get() = LocalMorganChatColors.current
}

@Composable
fun MorganTheme(
    themeSettings: ThemeSettings = ThemeSettings(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeSettings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (
        themeSettings.accentPalette == AccentPalette.DYNAMIC &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    ) {
        val dynamic = runCatching {
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }.getOrNull()
        if (dynamic == null) {
            if (useDark) buildNoirDarkColorScheme(AccentPalette.NOIR_GRADIENT, themeSettings.oledPureBlack)
            else buildCandyLightColorScheme(AccentPalette.NOIR_GRADIENT)
        } else if (useDark && themeSettings.oledPureBlack) {
            dynamic.copy(
                background = OledPureBlackBackground,
                surface = OledSurface,
                surfaceContainerLowest = OledPureBlackBackground,
                surfaceContainerLow = OledSurface,
                surfaceContainer = OledSurfaceContainer,
                surfaceContainerHigh = OledSurfaceHigh,
                outlineVariant = NoirOutlineVariant
            )
        } else if (useDark) {
            dynamic.copy(
                background = NoirCanvas,
                surface = NoirSurface,
                surfaceContainer = NoirCard,
                surfaceContainerHigh = NoirCardElevated,
                onBackground = NoirOffWhiteText,
                onSurface = NoirOffWhiteText,
                onSurfaceVariant = NoirMutedText,
                outlineVariant = NoirOutlineVariant
            )
        } else {
            dynamic.copy(
                background = CandyCanvas,
                surface = CandySurface,
                surfaceContainer = CandySurface,
                outlineVariant = CandyOutlineVariant
            )
        }
    } else if (useDark) {
        buildNoirDarkColorScheme(themeSettings.accentPalette, themeSettings.oledPureBlack)
    } else {
        buildCandyLightColorScheme(themeSettings.accentPalette)
    }

    val chatColors = buildChatColors(
        useDark = useDark,
        accent = themeSettings.accentPalette,
        oledPureBlack = themeSettings.oledPureBlack,
        scheme = colorScheme
    )

    CompositionLocalProvider(LocalMorganChatColors provides chatColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MorganTypography,
            shapes = MorganShapes,
            content = content
        )
    }
}
