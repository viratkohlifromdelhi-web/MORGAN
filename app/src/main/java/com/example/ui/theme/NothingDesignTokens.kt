package com.example.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.AccentMode

/**
 * Nothing OS 4.0 / 5.0 Hardware Design Tokens.
 *
 * - Extra Dark OLED ([NothingDarkTokens]): true `#000000` AMOLED base, `#111115` low tray,
 *   matte `#16161B` tiles, translucent frosted `#18181E` @ 88% glass layers, lucent `#1E1E26` @ 72%
 *   widgets, crisp `1.dp` `#34343C` hairline rims, and disciplined `#D71921` Nothing Red reserved
 *   for live badge fills with `#FF3B30` (`nothingRedText`, >5.4:1) for dark text/icons.
 * - Matte Ceramic Light ([NothingLightTokens]): 7-layer Ceramic & Lucent Glass ladder — warm
 *   tactile `#F3F3EE` canvas, recessed `#EAEAE3` trays (`surfaceLow`), crisp `#FFFFFF` lifted
 *   cards (`surfaceCard`/`surfaceElevated`), frosted `#F9F9F6` @ 86% glass, `#D4D4CC`/`#17171A`
 *   hairlines, `#111113`/`#4C4C52`/`#717178` inks, and `#D71921` Nothing Red (`#B91C1C` text ink).
 */
@Immutable
data class NothingPaletteTokens(
    val isDark: Boolean,
    val bgBase: Color,
    val surfaceLow: Color,
    val surfaceCard: Color,
    val surfaceGlass: Color,
    val surfaceElevated: Color,
    val glassHighlight: Color,
    val hairline: Color,
    val hairlineStrong: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkTertiary: Color,
    val dotMatrixInactive: Color,
    val dotMatrixActive: Color,
    val nothingRed: Color,
    val nothingRedDim: Color,
    val monoSuccess: Color,
    val dotGridColor: Color,
    val surfaceLucent: Color = surfaceGlass,
    val nothingRedText: Color = nothingRed,
    val signalAccent: Color = nothingRed,
    val nothingYellow: Color = Color(0xFFF5C400),
    val frostedBlueTint: Color = Color(0xFF8AB4F8),
    val sageGreenTint: Color = Color(0xFF7FA88B)
)

val NothingDarkTokens = NothingPaletteTokens(
    isDark = true,
    bgBase = Color(0xFF000000),
    surfaceLow = Color(0xFF111115),
    surfaceCard = Color(0xFF16161B),
    surfaceGlass = Color(0xE018181E), // translucent matte graphite glass
    surfaceElevated = Color(0xFF23232A),
    glassHighlight = Color(0x24FFFFFF), // crisp inner top specular edge
    hairline = Color(0xFF34343C),
    hairlineStrong = Color(0xFF52525E),
    inkPrimary = Color(0xFFFFFFFF),
    inkSecondary = Color(0xFFB8B8C2),
    inkTertiary = Color(0xFF94949F), // >5.8:1 on #16161B, >6.9:1 on #000000
    dotMatrixInactive = Color(0xFF3A3A44),
    dotMatrixActive = Color(0xFFFFFFFF),
    nothingRed = Color(0xFFD71921), // solid live badge fills
    nothingRedDim = Color(0x29D71921), // 16% alpha live pill backing
    monoSuccess = Color(0xFFE5E5E7),
    dotGridColor = Color(0x14FFFFFF), // 8% alpha tactile dot grid
    surfaceLucent = Color(0xB81E1E26), // 72% alpha Lucent frosted panel (zero blur)
    nothingRedText = Color(0xFFFF3B30), // 5.47:1 on #16161B for dark-mode text/icons
    signalAccent = Color(0xFFD71921),
    nothingYellow = Color(0xFFF5C400),
    frostedBlueTint = Color(0xFF8AB4F8),
    sageGreenTint = Color(0xFF7FA88B)
)

val NothingLightTokens = NothingPaletteTokens(
    isDark = false,
    bgBase = Color(0xFFF3F3EE),
    surfaceLow = Color(0xFFEAEAE3),
    surfaceCard = Color(0xFFFFFFFF),
    surfaceGlass = Color(0xDBF9F9F6), // 86% alpha frosted ceramic glass
    surfaceElevated = Color(0xFFFFFFFF),
    glassHighlight = Color(0xCCFFFFFF), // soft top-edge ceramic highlight
    hairline = Color(0xFFD4D4CC),
    hairlineStrong = Color(0xFF17171A),
    inkPrimary = Color(0xFF111113),
    inkSecondary = Color(0xFF4C4C52),
    inkTertiary = Color(0xFF717178),
    dotMatrixInactive = Color(0xFFDADAD2),
    dotMatrixActive = Color(0xFF141416),
    nothingRed = Color(0xFFD71921),
    nothingRedDim = Color(0x1AD71921), // 10% alpha live signal wash
    monoSuccess = Color(0xFF17171A),
    dotGridColor = Color(0x16111113), // ~8.6% alpha blueprint micro-dot texture
    surfaceLucent = Color(0xB8FFFFFF), // 72% alpha Lucent frosted ceramic panel
    nothingRedText = Color(0xFFB91C1C), // 6.47:1 on #FFFFFF, 5.76:1 on #F3F3EE
    signalAccent = Color(0xFFD71921),
    nothingYellow = Color(0xFFB48600),
    frostedBlueTint = Color(0xFF2E5B9A),
    sageGreenTint = Color(0xFF3E6B59)
)

/**
 * Resolves the solid fill accent color for an [AccentMode].
 */
fun accentOverrideFor(
    mode: AccentMode,
    isDark: Boolean,
    wallpaperSeed: Color? = null
): Color = when (mode) {
    AccentMode.NOTHING_RED -> Color(0xFFD71921)
    AccentMode.MONO_PURE -> if (isDark) NothingDarkTokens.inkPrimary else NothingLightTokens.inkPrimary
    AccentMode.WALLPAPER_ADAPTIVE -> wallpaperSeed
        ?: if (isDark) Color(0xFFA6C8FF) else Color(0xFF2E5B9A)
    AccentMode.SIGNAL_AMBER -> Color(0xFFF59E0B)
    AccentMode.CYBER_MINT -> Color(0xFF2DD4BF)
    AccentMode.INDUSTRIAL_BLUE -> Color(0xFF3B82F6)
}

/**
 * Resolves a WCAG-legible text/icon accent color for an [AccentMode] against the active polarity.
 */
fun accentTextOverrideFor(
    mode: AccentMode,
    isDark: Boolean,
    wallpaperSeed: Color? = null
): Color = when (mode) {
    AccentMode.NOTHING_RED -> if (isDark) NothingDarkTokens.nothingRedText else NothingLightTokens.nothingRedText
    AccentMode.MONO_PURE -> if (isDark) NothingDarkTokens.inkPrimary else NothingLightTokens.inkPrimary
    AccentMode.WALLPAPER_ADAPTIVE -> {
        val base = wallpaperSeed ?: if (isDark) Color(0xFFA6C8FF) else Color(0xFF2E5B9A)
        val lum = relativeLuminance(base)
        when {
            isDark && lum < 0.25 -> Color(
                red = (base.red * 0.5f + 0.5f).coerceIn(0f, 1f),
                green = (base.green * 0.5f + 0.5f).coerceIn(0f, 1f),
                blue = (base.blue * 0.5f + 0.5f).coerceIn(0f, 1f),
                alpha = 1f
            )
            !isDark && lum > 0.35 -> Color(
                red = (base.red * 0.55f).coerceIn(0f, 1f),
                green = (base.green * 0.55f).coerceIn(0f, 1f),
                blue = (base.blue * 0.55f).coerceIn(0f, 1f),
                alpha = 1f
            )
            else -> base
        }
    }
    AccentMode.SIGNAL_AMBER -> if (isDark) Color(0xFFFBBF24) else Color(0xFF92400E)
    AccentMode.CYBER_MINT -> if (isDark) Color(0xFF5EEAD4) else Color(0xFF0F766E)
    AccentMode.INDUSTRIAL_BLUE -> if (isDark) Color(0xFF60A5FA) else Color(0xFF1D4ED8)
}

/**
 * Resolves the active [NothingPaletteTokens] matching the current polarity.
 */
fun nothingTokensFor(isDark: Boolean): NothingPaletteTokens =
    if (isDark) NothingDarkTokens else NothingLightTokens

/**
 * Resolves [NothingPaletteTokens] with an [AccentMode] override applied to signal accents.
 */
fun nothingTokensFor(
    isDark: Boolean,
    accentMode: AccentMode,
    wallpaperSeed: Color? = null
): NothingPaletteTokens {
    val base = nothingTokensFor(isDark)
    if (accentMode == AccentMode.NOTHING_RED) return base
    val fill = accentOverrideFor(accentMode, isDark, wallpaperSeed)
    val text = accentTextOverrideFor(accentMode, isDark, wallpaperSeed)
    return base.copy(
        nothingRed = fill,
        nothingRedDim = fill.copy(alpha = if (isDark) 0.16f else 0.12f),
        nothingRedText = text,
        signalAccent = fill
    )
}

/**
 * Purposeful industrial spring physics — snappy, tactile, zero floatiness.
 */
object NothingMotion {
    val MechanicalStiffness = 580f
    val MechanicalDamping = 0.82f

    fun <T> mechanicalSpring() = spring<T>(
        stiffness = MechanicalStiffness,
        dampingRatio = MechanicalDamping
    )

    fun <T> microSpring() = spring<T>(
        stiffness = Spring.StiffnessMediumLow * 2.2f,
        dampingRatio = 0.85f
    )

    val CardCorner = 20.dp
    val SheetCorner = 24.dp
    val PillCorner = 999.dp
    val HairlineWidth = 1.dp
}
