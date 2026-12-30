package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.DisplayFontPreset

/**
 * Authentic Three-Tier Nothing OS Typography using locally bundled Google Fonts (`res/font/`):
 *
 * 1. [DotoDisplayFontFamily] (`Doto`): strictly for wordmarks (`MORGAN`), section headers
 *    (`GAMES`, `VAULT`, `HISTORY`), oversized clocks/timers, scores, and PIN Vault headlines.
 * 2. [GeistSansFontFamily] (`Geist`): crisp, effortless readability for chat messages, peer names,
 *    settings labels, and body copy.
 * 3. [GeistMonoFontFamily] (`Geist Mono` with `tnum` tabular numerals): timestamps, unread badges,
 *    durations (`01:24 / 03:34`), version tags, file sizes, and uppercase micro-status pills.
 */
val DotoDisplayFontFamily: FontFamily = FontFamily(
    Font(R.font.doto, FontWeight.Normal),
    Font(R.font.doto, FontWeight.Medium),
    Font(R.font.doto, FontWeight.SemiBold),
    Font(R.font.doto, FontWeight.Bold),
    Font(R.font.doto, FontWeight.ExtraBold)
)

val GeistSansFontFamily: FontFamily = FontFamily(
    Font(R.font.geist, FontWeight.Normal),
    Font(R.font.geist, FontWeight.Medium),
    Font(R.font.geist, FontWeight.SemiBold),
    Font(R.font.geist, FontWeight.Bold)
)

val GeistMonoFontFamily: FontFamily = FontFamily(
    Font(R.font.geist_mono, FontWeight.Normal),
    Font(R.font.geist_mono, FontWeight.Medium),
    Font(R.font.geist_mono, FontWeight.SemiBold),
    Font(R.font.geist_mono, FontWeight.Bold)
)

val FrauncesDisplayFontFamily: FontFamily = FontFamily(
    Font(R.font.fraunces, FontWeight.Normal),
    Font(R.font.fraunces, FontWeight.Medium),
    Font(R.font.fraunces, FontWeight.SemiBold),
    Font(R.font.fraunces, FontWeight.Bold)
)

/**
 * Resolves the bundled local display [FontFamily] for an Appearance Studio [DisplayFontPreset].
 * Strictly uses offline `res/font/` families — zero remote font fetches.
 */
fun displayFontFamilyFor(preset: DisplayFontPreset): FontFamily = when (preset) {
    DisplayFontPreset.DOT_MATRIX -> DotoDisplayFontFamily
    DisplayFontPreset.MICROGRAPHICS -> GeistMonoFontFamily
    DisplayFontPreset.CLEAN_GEIST -> GeistSansFontFamily
    DisplayFontPreset.GOOEY_PLAYFUL -> DisplayFontFamily // bundled plus_jakarta_sans bold rounded display
}

/**
 * Applies an Appearance Studio [DisplayFontPreset] across display, headline, and large title roles
 * while preserving tabular numerals (`tnum`) on numeric/mono/label styles.
 */
fun typographyFor(base: Typography, preset: DisplayFontPreset): Typography {
    val displayFamily = displayFontFamilyFor(preset)
    val tightTracking = preset != DisplayFontPreset.DOT_MATRIX && preset != DisplayFontPreset.MICROGRAPHICS
    fun TextStyle.applyDisplay(tnum: Boolean = false): TextStyle = copy(
        fontFamily = displayFamily,
        fontWeight = if (preset == DisplayFontPreset.GOOEY_PLAYFUL) FontWeight.ExtraBold else fontWeight,
        letterSpacing = if (tightTracking) (-0.3).sp else letterSpacing,
        fontFeatureSettings = if (tnum) "tnum" else fontFeatureSettings
    )
    return base.copy(
        displayLarge = base.displayLarge.applyDisplay(tnum = true),
        displayMedium = base.displayMedium.applyDisplay(tnum = true),
        displaySmall = base.displaySmall.applyDisplay(tnum = true),
        headlineLarge = base.headlineLarge.applyDisplay(),
        headlineMedium = base.headlineMedium.applyDisplay(),
        headlineSmall = base.headlineSmall.applyDisplay(),
        titleLarge = base.titleLarge.applyDisplay(),
        labelLarge = base.labelLarge.withTabularDigits(),
        labelMedium = base.labelMedium.withTabularDigits(),
        labelSmall = base.labelSmall.withTabularDigits()
    )
}

object NothingTextStyles {
    val Wordmark = TextStyle(
        fontFamily = DotoDisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 28.sp,
        letterSpacing = 1.6.sp,
        fontFeatureSettings = "tnum"
    )

    val SectionHeader = TextStyle(
        fontFamily = DotoDisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 26.sp,
        letterSpacing = 1.4.sp,
        fontFeatureSettings = "tnum"
    )

    val ScoreDigit = TextStyle(
        fontFamily = DotoDisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 36.sp,
        letterSpacing = 0.8.sp,
        fontFeatureSettings = "tnum"
    )

    val MonoMeta = TextStyle(
        fontFamily = GeistMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.6.sp,
        fontFeatureSettings = "tnum"
    )

    val MonoPill = TextStyle(
        fontFamily = GeistMonoFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        letterSpacing = 1.0.sp,
        fontFeatureSettings = "tnum"
    )

    val MonoTimestamp = TextStyle(
        fontFamily = GeistMonoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 10.5.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.2.sp,
        fontFeatureSettings = "tnum"
    )

    val SansBody = TextStyle(
        fontFamily = GeistSansFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.1).sp
    )

    val SansPeerName = TextStyle(
        fontFamily = GeistSansFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.2).sp
    )
}

/**
 * Complete Material 3 Typography scale tuned for Nothing OS 4.0 / 5.0:
 * Doto for display headers, Geist for crisp body copy, Geist Mono (`tnum`) for metadata labels.
 */
val NothingFlagshipTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = DotoDisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 40.sp,
        lineHeight = 44.sp,
        letterSpacing = 1.4.sp
    ),
    displayMedium = TextStyle(
        fontFamily = DotoDisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 34.sp,
        letterSpacing = 1.2.sp
    ),
    displaySmall = TextStyle(
        fontFamily = DotoDisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 28.sp,
        letterSpacing = 1.0.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = DotoDisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 30.sp,
        letterSpacing = 1.2.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = DotoDisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 26.sp,
        letterSpacing = 1.0.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = DotoDisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.8.sp
    ),
    titleLarge = TextStyle(
        fontFamily = DotoDisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.9.sp
    ),
    titleMedium = TextStyle(
        fontFamily = GeistSansFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.15).sp
    ),
    titleSmall = TextStyle(
        fontFamily = GeistSansFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = GeistSansFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.5.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.1).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = GeistSansFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    ),
    bodySmall = TextStyle(
        fontFamily = GeistSansFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.1.sp
    ),
    labelLarge = TextStyle(
        fontFamily = GeistMonoFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.6.sp,
        fontFeatureSettings = "tnum"
    ),
    labelMedium = TextStyle(
        fontFamily = GeistMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.5.sp,
        fontFeatureSettings = "tnum"
    ),
    labelSmall = TextStyle(
        fontFamily = GeistMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.6.sp,
        fontFeatureSettings = "tnum"
    )
)
