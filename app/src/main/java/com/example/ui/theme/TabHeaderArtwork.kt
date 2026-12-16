package com.example.ui.theme

import android.content.Context
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.HeaderArtworkModes
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

internal const val HEADER_ARTWORK_ROTATION_MS: Long = 3L * 60L * 60L * 1000L // 3 hours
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
 * Deterministic 3-hour slot index calculation shared by all 4 tabs (Home, World, Groups, Profile).
 */
fun computeAutoHeaderSlotIndex(
    nowMs: Long,
    totalSlots: Int,
    slotDurationMs: Long = HEADER_ARTWORK_ROTATION_MS
): Int {
    if (totalSlots <= 1 || slotDurationMs <= 0L) return 0
    val safeNow = nowMs.coerceAtLeast(0L)
    return ((safeNow / slotDurationMs) % totalSlots).toInt()
}

fun resolveActiveHeaderSlot(
    slots: List<HeaderThemeSlot>,
    selectionMode: String,
    nowMs: Long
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
            val idx = computeAutoHeaderSlotIndex(nowMs = nowMs, totalSlots = slots.size)
            slots.getOrElse(idx) { slots.first() }
        }
    }
}

/**
 * Shared edge-to-edge Tab Header Artwork used across Home, World, Groups, and Profile:
 * - Index `0`: Existing animated Sun/Moon [homeSky] Canvas.
 * - Indices `1..N`: Relocated `.jpeg` / `.jpg` / `.png` / `.webp` photos in `assets/headers/`.
 * - Rotates deterministically every 3 hours (checked every 60s and on resume) with smooth `800ms`
 *   [Crossfade], multi-stop borderless fading into [colors.canvas], soft top status-bar scrim,
 *   left-side serif title vignette, and zero hard edges or dividers.
 */
@Composable
fun TabHeaderArtwork(
    colors: MorganColors = MorganTheme.colors,
    height: Dp = 160.dp,
    extraFadeTail: Dp = 24.dp,
    replayKey: Int = 0,
    pagerProgress: () -> Float = { 0f },
    moonCenterXFraction: Float = 0.50f,
    selectionMode: String = LocalMorganHeaderArtworkMode.current,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val reducedMotion = LocalReducedMotion.current
    val rawSafeTop = safeCutoutTopPadding(extraTop = 0.dp)
    val topInsetPx = with(LocalDensity.current) { rawSafeTop.toPx() }

    val slots = remember(context) { discoverHeaderThemeSlots(context) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(selectionMode, slots.size) {
        nowMs = System.currentTimeMillis()
        if (selectionMode == HeaderArtworkModes.AUTO && slots.size > 1) {
            while (isActive) {
                delay(60_000L)
                nowMs = System.currentTimeMillis()
            }
        }
    }

    DisposableEffect(lifecycleOwner, selectionMode, slots.size) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                nowMs = System.currentTimeMillis()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val activeSlot = remember(slots, selectionMode, nowMs) {
        resolveActiveHeaderSlot(
            slots = slots,
            selectionMode = selectionMode,
            nowMs = nowMs
        )
    }

    val totalHeight = rawSafeTop + height + extraFadeTail
    val fadeBase = colors.canvas

    Crossfade(
        targetState = activeSlot,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 800),
        label = "tab_header_artwork_crossfade",
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight)
    ) { slot ->
        when (slot) {
                HeaderThemeSlot.DefaultAnimatedSky -> {
                if (colors.isCinematicTheme) {
                    CinematicTabHeaderBackdrop(
                        colors = colors,
                        replayKey = replayKey,
                        pagerProgress = pagerProgress,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { clip = true }
                            .homeSky(
                                c = colors,
                                replay = replayKey,
                                page = pagerProgress,
                                topInsetPx = topInsetPx,
                                moonCenterXFraction = moonCenterXFraction
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to Color.Transparent,
                                        0.55f to fadeBase.copy(alpha = 0.72f),
                                        1.0f to fadeBase
                                    )
                                )
                        )
                    }
                }
            }

            is HeaderThemeSlot.PhotoAsset -> {
                val imageRequest = remember(slot.assetPath, context) {
                    ImageRequest.Builder(context)
                        .data(slot.assetPath)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.DISABLED)
                        .crossfade(false)
                        .build()
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Left-side title vignette across the left ~55% so white/dark serif headings stay crisp
                    val vignetteAlphaHigh = if (colors.isDark) 0.72f else 0.84f
                    val vignetteAlphaMid = if (colors.isDark) 0.25f else 0.40f
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    0.0f to fadeBase.copy(alpha = vignetteAlphaHigh),
                                    0.28f to fadeBase.copy(alpha = vignetteAlphaMid),
                                    0.56f to Color.Transparent,
                                    1.0f to Color.Transparent
                                )
                            )
                    )

                    // Soft top status-bar & cutout scrim
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rawSafeTop + 46.dp)
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    0.0f to (if (colors.isDark) Color.Black else fadeBase).copy(alpha = 0.42f),
                                    1.0f to Color.Transparent
                                )
                            )
                    )

                    // Smooth multi-stop bottom fade melting seamlessly into colors.canvas with zero hard edge
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Transparent,
                                    0.42f to fadeBase.copy(alpha = 0.22f),
                                    0.72f to fadeBase.copy(alpha = 0.78f),
                                    0.92f to fadeBase,
                                    1.0f to fadeBase
                                )
                            )
                    )
                }
            }
        }
    }
}
