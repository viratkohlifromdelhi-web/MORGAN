package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.HeaderArtworkModes
import com.example.ui.components.BuiltInHeaderTheme
import com.example.ui.components.TabHeaderArtwork as UnifiedTabHeaderArtwork

/**
 * Resolves a stored header mode string (or per-launch rotation index) onto the
 * 7 built-in header themes (Crescent Sky, Doomsday, Naruto, Dune, LOTR, Inception, Nothing OS)
 * with zero `.jpeg` `assets/headers/` folder loading.
 */
fun resolveBuiltInHeaderTheme(
    selectionMode: String,
    sessionLaunchIndex: Int = 0
): BuiltInHeaderTheme {
    val entries = BuiltInHeaderTheme.entries
    return when {
        selectionMode == HeaderArtworkModes.DEFAULT_ANIMATED -> BuiltInHeaderTheme.CRESCENT_SKY
        selectionMode.equals(HeaderArtworkModes.AUTO, ignoreCase = true) -> {
            val idx = ((sessionLaunchIndex % entries.size) + entries.size) % entries.size
            entries[idx]
        }
        else -> entries.firstOrNull { it.name.equals(selectionMode, ignoreCase = true) }
            ?: BuiltInHeaderTheme.CRESCENT_SKY
    }
}

/**
 * Shared edge-to-edge Tab Header Artwork delegating to [com.example.ui.components.TabHeaderArtwork].
 */
@Deprecated(
    message = "Use com.example.ui.components.TabHeaderArtwork directly.",
    replaceWith = ReplaceWith(
        "TabHeaderArtwork(tabOffset = tabOffset, bottomFadeColor = colors.canvas, selectedTabIndex = selectedTabIndex, height = height, extraFadeTail = extraFadeTail, isDarkSurface = colors.isDark, enableGyroParallax = false, alignDoomExtremeRight = alignDoomExtremeRight, modifier = modifier)",
        "com.example.ui.components.TabHeaderArtwork"
    )
)
@Composable
fun TabHeaderArtwork(
    colors: MorganColors = MorganTheme.colors,
    height: Dp = 215.dp,
    extraFadeTail: Dp = 0.dp,
    @Suppress("UNUSED_PARAMETER") replayKey: Int = 0,
    @Suppress("UNUSED_PARAMETER") pagerProgress: () -> Float = { 0f },
    @Suppress("UNUSED_PARAMETER") moonCenterXFraction: Float = 0.50f,
    @Suppress("UNUSED_PARAMETER") selectionMode: String = LocalMorganHeaderArtworkMode.current,
    tabOffset: Int = 0,
    selectedTabIndex: Int = tabOffset,
    alignDoomExtremeRight: Boolean = false,
    modifier: Modifier = Modifier
) {
    UnifiedTabHeaderArtwork(
        tabOffset = tabOffset,
        bottomFadeColor = colors.canvas,
        selectedTabIndex = selectedTabIndex,
        height = height,
        extraFadeTail = extraFadeTail,
        isDarkSurface = colors.isDark,
        enableGyroParallax = false,
        alignDoomExtremeRight = alignDoomExtremeRight,
        modifier = modifier
    )
}
