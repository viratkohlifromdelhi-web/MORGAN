package com.example.ludo.desktop.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ludo.LudoSeat

/**
 * White Nothing OS (Ceramic Matte + Lucent Glass) default theme & Dark OLED toggle
 * matching Morgan Android's `NothingDesignTokens.kt` hex-for-hex.
 */
@Immutable
data class NothingDesktopPalette(
    val isDark: Boolean,
    val bgBase: Color,
    val surfaceLow: Color,
    val surfaceCard: Color,
    val surfaceGlass: Color,
    val surfaceLucent: Color,
    val hairline: Color,
    val hairlineStrong: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkTertiary: Color,
    val nothingRed: Color,
    val nothingRedText: Color,
    val nothingRedDim: Color,
    val dotGridColor: Color
)

val NothingDesktopLight = NothingDesktopPalette(
    isDark = false,
    bgBase = Color(0xFFF3F3EE),
    surfaceLow = Color(0xFFEAEAE3),
    surfaceCard = Color(0xFFFFFFFF),
    surfaceGlass = Color(0xDBF9F9F6),
    surfaceLucent = Color(0xB8FFFFFF),
    hairline = Color(0xFFD4D4CC),
    hairlineStrong = Color(0xFF17171A),
    inkPrimary = Color(0xFF111113),
    inkSecondary = Color(0xFF4C4C52),
    inkTertiary = Color(0xFF717178),
    nothingRed = Color(0xFFD71921),
    nothingRedText = Color(0xFFB91C1C),
    nothingRedDim = Color(0x1AD71921),
    dotGridColor = Color(0x16111113)
)

val NothingDesktopDark = NothingDesktopPalette(
    isDark = true,
    bgBase = Color(0xFF000000),
    surfaceLow = Color(0xFF111115),
    surfaceCard = Color(0xFF16161B),
    surfaceGlass = Color(0xE018181E),
    surfaceLucent = Color(0xB81E1E26),
    hairline = Color(0xFF34343C),
    hairlineStrong = Color(0xFF52525E),
    inkPrimary = Color(0xFFFFFFFF),
    inkSecondary = Color(0xFFB8B8C2),
    inkTertiary = Color(0xFF94949F),
    nothingRed = Color(0xFFD71921),
    nothingRedText = Color(0xFFFF3B30),
    nothingRedDim = Color(0x29D71921),
    dotGridColor = Color(0x14FFFFFF)
)

val LocalNothingPalette = staticCompositionLocalOf { NothingDesktopLight }

object NothingFonts {
    val Geist: FontFamily by lazy {
        runCatching { FontFamily(Font("fonts/geist.ttf", FontWeight.Normal)) }.getOrDefault(FontFamily.SansSerif)
    }
    val GeistMono: FontFamily by lazy {
        runCatching { FontFamily(Font("fonts/geist_mono.ttf", FontWeight.Normal)) }.getOrDefault(FontFamily.Monospace)
    }
    val Doto: FontFamily by lazy {
        runCatching { FontFamily(Font("fonts/doto.ttf", FontWeight.Bold)) }.getOrDefault(FontFamily.Monospace)
    }
}

fun LudoSeat.composeColor(): Color = Color(colorArgb)
fun LudoSeat.composeDarkColor(): Color = Color(darkColorArgb)
fun LudoSeat.composeSoftTint(): Color = Color(softTintArgb)

@Composable
fun MorganLudoDesktopTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) NothingDesktopDark else NothingDesktopLight
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.nothingRed,
            onPrimary = Color.White,
            secondary = palette.inkPrimary,
            background = palette.bgBase,
            surface = palette.surfaceCard,
            surfaceVariant = palette.surfaceLow,
            onBackground = palette.inkPrimary,
            onSurface = palette.inkPrimary,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.hairline
        )
    } else {
        lightColorScheme(
            primary = palette.nothingRed,
            onPrimary = Color.White,
            secondary = palette.inkPrimary,
            background = palette.bgBase,
            surface = palette.surfaceCard,
            surfaceVariant = palette.surfaceLow,
            onBackground = palette.inkPrimary,
            onSurface = palette.inkPrimary,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.hairline
        )
    }

    val typography = Typography(
        displaySmall = TextStyle(
            fontFamily = NothingFonts.Doto,
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
            letterSpacing = 1.4.sp
        ),
        headlineSmall = TextStyle(
            fontFamily = NothingFonts.Doto,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            letterSpacing = 1.0.sp
        ),
        titleMedium = TextStyle(
            fontFamily = NothingFonts.Geist,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = NothingFonts.Geist,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp
        ),
        bodySmall = TextStyle(
            fontFamily = NothingFonts.Geist,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp
        ),
        labelMedium = TextStyle(
            fontFamily = NothingFonts.GeistMono,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            letterSpacing = 0.5.sp,
            fontFeatureSettings = "tnum"
        ),
        labelSmall = TextStyle(
            fontFamily = NothingFonts.GeistMono,
            fontWeight = FontWeight.Medium,
            fontSize = 10.sp,
            letterSpacing = 0.8.sp,
            fontFeatureSettings = "tnum"
        )
    )

    val shapes = Shapes(
        small = RoundedCornerShape(10.dp),
        medium = RoundedCornerShape(14.dp),
        large = RoundedCornerShape(18.dp)
    )

    CompositionLocalProvider(LocalNothingPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = shapes,
            content = content
        )
    }
}
