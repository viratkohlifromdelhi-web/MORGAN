package com.example.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Nothing OS 4.0 / 5.0 Hardware Design Tokens.
 *
 * - Extra Dark OLED ([NothingDarkTokens]): true `#000000` AMOLED base, matte `#0D0D0F` tiles,
 *   translucent frosted `#141416` @ 82% glass layers, crisp `1.dp` `#262629` hairline rims, and
 *   disciplined `#D71921` Nothing Red reserved strictly for high-signal live moments.
 * - Matte Ceramic Light ([NothingLightTokens]): 7-layer Ceramic & Lucent Glass ladder — warm
 *   tactile `#F3F3EE` canvas, recessed `#EAEAE3` trays (`surfaceLow`), crisp `#FFFFFF` lifted
 *   cards (`surfaceCard`/`surfaceElevated`), frosted `#F9F9F6` @ 86% glass, `#D4D4CC`/`#17171A`
 *   hairlines, `#111113`/`#4C4C52`/`#717178` inks, and disciplined `#D71921` Nothing Red.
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
    val dotGridColor: Color
)

val NothingDarkTokens = NothingPaletteTokens(
    isDark = true,
    bgBase = Color(0xFF000000),
    surfaceLow = Color(0xFF111113),
    surfaceCard = Color(0xFF0D0D0F),
    surfaceGlass = Color(0xD1141416), // 82% alpha translucent hardware glass
    surfaceElevated = Color(0xFF18181B),
    glassHighlight = Color(0x1FFFFFFF), // subtle inner top specular edge
    hairline = Color(0xFF262629),
    hairlineStrong = Color(0xFF3D3D42),
    inkPrimary = Color(0xFFFFFFFF),
    inkSecondary = Color(0xFFA1A1A6),
    inkTertiary = Color(0xFF7D7D84),
    dotMatrixInactive = Color(0xFF2A2A2E),
    dotMatrixActive = Color(0xFFFFFFFF),
    nothingRed = Color(0xFFD71921),
    nothingRedDim = Color(0x29D71921), // 16% alpha live pill backing
    monoSuccess = Color(0xFFE5E5E7),
    dotGridColor = Color(0x0FFFFFFF) // 6% alpha whisper dot grid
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
    dotGridColor = Color(0x16111113) // ~8.6% alpha blueprint micro-dot texture
)

/**
 * Resolves the active [NothingPaletteTokens] matching the current polarity.
 */
fun nothingTokensFor(isDark: Boolean): NothingPaletteTokens =
    if (isDark) NothingDarkTokens else NothingLightTokens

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
