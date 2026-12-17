package com.example.ui.theme

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.HeaderArtworkModes
import com.example.ui.components.SessionHeaderManager
import com.example.ui.components.TabHeaderArtwork as UnifiedTabHeaderArtwork

private val HEADER_SUPPORTED_EXTENSIONS = setOf("jpeg", "jpg", "png", "webp")

@Immutable
sealed interface HeaderThemeSlot {
    val slotIndex: Int
    val displayLabel: String

    @Immutable
    data object DefaultAnimatedSky : HeaderThemeSlot {
        override val slotIndex: Int = 0
        override val displayLabel: String = "Animated Default"
    }

    @Immutable
    data class PhotoAsset(
        override val slotIndex: Int,
        val fileName: String,
        val assetPath: String
    ) : HeaderThemeSlot {
        override val displayLabel: String = "Photo $slotIndex"
    }
}

/**
 * Dynamically scans `assets/headers/` for `.jpeg`, `.jpg`, `.png`, `.webp` files (sorted
 * alphabetically), returning Index `0` = [HeaderThemeSlot.DefaultAnimatedSky] followed by
 * Indices `1..N` = [HeaderThemeSlot.PhotoAsset]. Safely returns `[DefaultAnimatedSky]` if empty.
 */
fun discoverHeaderThemeSlots(context: Context): List<HeaderThemeSlot> {
    val fileNames = runCatching {
        context.assets.list("headers")
            ?.asSequence()
            ?.filter { name ->
                val ext = name.substringAfterLast('.', "").lowercase()
                ext in HEADER_SUPPORTED_EXTENSIONS
            }
            ?.sorted()
            ?.toList()
            .orEmpty()
    }.getOrDefault(emptyList())

    return buildList(1 + fileNames.size) {
        add(HeaderThemeSlot.DefaultAnimatedSky)
        fileNames.forEachIndexed { idx, fileName ->
            add(
                HeaderThemeSlot.PhotoAsset(
                    slotIndex = idx + 1,
                    fileName = fileName,
                    assetPath = "file:///android_asset/headers/$fileName"
                )
            )
        }
    }
}

/**
 * Session-scoped app-open header slot resolution (zero 3-hour timers).
 */
fun resolveActiveHeaderSlot(
    slots: List<HeaderThemeSlot>,
    selectionMode: String,
    sessionLaunchIndex: Int = 0
): HeaderThemeSlot {
    if (slots.isEmpty()) return HeaderThemeSlot.DefaultAnimatedSky
    return when {
        selectionMode == HeaderArtworkModes.DEFAULT_ANIMATED -> slots.first()
        selectionMode.startsWith(HeaderArtworkModes.ASSET_PREFIX) -> {
            val targetName = selectionMode.removePrefix(HeaderArtworkModes.ASSET_PREFIX)
            slots.firstOrNull {
                it is HeaderThemeSlot.PhotoAsset && it.fileName == targetName
            } ?: slots.first()
        }
        selectionMode.startsWith(HeaderArtworkModes.PHOTO_PREFIX) -> {
            val targetIndex = selectionMode.removePrefix(HeaderArtworkModes.PHOTO_PREFIX).toIntOrNull()
            slots.firstOrNull { it.slotIndex == targetIndex } ?: slots.first()
        }
        else -> {
            val idx = ((sessionLaunchIndex % slots.size) + slots.size) % slots.size
            slots.getOrElse(idx) { slots.first() }
        }
    }
}

/**
 * Shared edge-to-edge Tab Header Artwork delegating to the unified session-rotated animated Canvas
 * and living-photo header renderer in [com.example.ui.components.TabHeaderArtwork].
 */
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
    modifier: Modifier = Modifier
) {
    UnifiedTabHeaderArtwork(
        tabOffset = tabOffset,
        bottomFadeColor = colors.canvas,
        selectedTabIndex = selectedTabIndex,
        height = height,
        extraFadeTail = extraFadeTail,
        isDarkSurface = colors.isDark,
        modifier = modifier
    )
}
