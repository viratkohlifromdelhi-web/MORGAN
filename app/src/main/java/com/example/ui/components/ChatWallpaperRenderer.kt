package com.example.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.ChatBackdropIds
import com.example.data.MorganChatTheme
import com.example.ui.theme.CarnivalFeedBackdrop
import com.example.ui.theme.MorganChatColors
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.NothingPaletteTokens
import com.example.ui.theme.buildChatColors
import com.example.ui.theme.nothingTokensFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val TWO_PI = (2.0 * PI).toFloat()
private const val PI_F = PI.toFloat()
private const val CYCLE_DURATION_NS = 24_000_000_000L
private const val FULL_CHAT_FRAME_INTERVAL_NS = 50_000_000L // ~20 fps ambient (plenty for 24s drift)
private const val PREVIEW_FRAME_INTERVAL_NS = 33_333_333L   // ~30 fps in picker preview

// Pre-allocated immutable particle tables so draw frames perform zero heap allocations.
private val GOLDEN_FIREFLIES = floatArrayOf(
    0.16f, 0.24f, 0.0f,
    0.38f, 0.16f, 1.1f,
    0.68f, 0.28f, 2.3f,
    0.84f, 0.18f, 3.4f,
    0.24f, 0.52f, 4.2f,
    0.76f, 0.48f, 5.1f,
    0.50f, 0.68f, 1.9f,
    0.12f, 0.78f, 2.8f,
    0.88f, 0.74f, 4.7f
)

private val GOLDEN_PREVIEW_STARS = floatArrayOf(
    0.18f, 0.20f,
    0.36f, 0.14f,
    0.78f, 0.18f,
    0.26f, 0.36f
)

private val SAKURA_BRANCH_CLUSTERS = floatArrayOf(
    0.14f, 0.015f,
    0.29f, -0.008f,
    0.44f, 0.025f
)

private val SAKURA_PETALS = floatArrayOf(
    0.16f, 0.08f, 2f,
    0.38f, 0.22f, 1f,
    0.68f, 0.36f, 2f,
    0.10f, 0.46f, 1f,
    0.84f, 0.54f, 2f,
    0.30f, 0.64f, 1f,
    0.60f, 0.72f, 2f,
    0.22f, 0.86f, 1f,
    0.76f, 0.90f, 2f,
    0.48f, 0.44f, 1f,
    0.56f, 0.16f, 2f
)

private val SAKURA_STARS = floatArrayOf(
    0.14f, 0.14f,
    0.50f, 0.16f,
    0.86f, 0.38f,
    0.28f, 0.46f,
    0.72f, 0.62f
)

private val MATCHA_POLLEN = floatArrayOf(
    0.16f, 0.26f,
    0.46f, 0.18f,
    0.72f, 0.24f,
    0.28f, 0.48f,
    0.58f, 0.56f,
    0.84f, 0.68f,
    0.14f, 0.74f,
    0.44f, 0.82f
)

private val OCEAN_BUBBLES = floatArrayOf(
    0.18f, 0.12f, 0.022f,
    0.28f, 0.54f, 0.013f,
    0.72f, 0.32f, 0.018f,
    0.84f, 0.66f, 0.024f,
    0.60f, 0.80f, 0.014f,
    0.42f, 0.26f, 0.012f,
    0.50f, 0.62f, 0.016f
)

private val AMBER_MOTES = floatArrayOf(
    0.28f, 0.38f,
    0.62f, 0.24f,
    0.42f, 0.62f,
    0.18f, 0.72f,
    0.72f, 0.50f,
    0.50f, 0.32f
)

private val STROKE_THIN = Stroke(width = 1.4f)
private val STROKE_HAIRLINE = Stroke(width = 1.0f)
private val STROKE_GROOVE = Stroke(width = 1.2f)
private val STROKE_CONTOUR = Stroke(width = 2.2f)
private val STROKE_WAVE_COMPACT = Stroke(width = 2.2f, cap = StrokeCap.Round)
private val STROKE_WAVE_FULL = Stroke(width = 2.6f, cap = StrokeCap.Round)
private val STROKE_BRANCH_COMPACT = Stroke(width = 3.8f, cap = StrokeCap.Round)
private val STROKE_BRANCH_FULL = Stroke(width = 5.2f, cap = StrokeCap.Round)
private val STROKE_ECLIPSE_COMPACT = Stroke(width = 2.0f)
private val STROKE_ECLIPSE_FULL = Stroke(width = 2.5f)
private val STROKE_CORONA_COMPACT = Stroke(width = 2.4f, cap = StrokeCap.Round)
private val STROKE_CORONA_FULL = Stroke(width = 3.0f, cap = StrokeCap.Round)
private val STROKE_TOPO = Stroke(width = 1.5f)
private val STROKE_NOTHING_RING = Stroke(width = 2.0f, cap = StrokeCap.Round)
private val STROKE_NOTHING_ARC = Stroke(width = 3.2f, cap = StrokeCap.Round)

/**
 * Off-main-thread cached decoder for the Midnight Carnival chat wallpaper.
 */
object ChatWallpaperCache {
    @Volatile
    private var cachedBitmap: ImageBitmap? = null

    fun peek(): ImageBitmap? = cachedBitmap

    fun warmUp(context: Context): ImageBitmap? {
        cachedBitmap?.let { return it }
        return synchronized(this) {
            cachedBitmap?.let { return@synchronized it }
            runCatching {
                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
                }
                BitmapFactory.decodeResource(
                    context.applicationContext.resources,
                    R.drawable.morgan_valley,
                    opts
                )?.asImageBitmap()
            }.getOrNull().also { bmp ->
                if (bmp != null) cachedBitmap = bmp
            }
        }
    }
}

/**
 * Full-bleed Midnight Carnival chat wallpaper backed by `morgan_valley.png`.
 */
@Composable
fun MidnightCarnivalWallpaper(
    modifier: Modifier = Modifier,
    shade: Float = .46f
) {
    val context = LocalContext.current
    var bitmap by remember { mutableStateOf(ChatWallpaperCache.peek()) }

    LaunchedEffect(Unit) {
        if (bitmap == null) {
            bitmap = withContext(Dispatchers.Default) {
                ChatWallpaperCache.warmUp(context)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CarnivalFeedBackdrop)
    ) {
        val resolved = bitmap
        if (resolved != null) {
            Image(
                bitmap = resolved,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(Modifier.matchParentSize().background(CarnivalFeedBackdrop.copy(alpha = shade)))
        }
    }
}

/**
 * Renders continuously animated, bespoke procedural atmospheric artwork for every [MorganChatTheme],
 * plus curated static/ambient Appearance Studio backdrops (`blueprint`, `linen`, `topo`,
 * `arcade_grid`, `aurora`, `custom_photo`).
 *
 * Performance design:
 * - Static gradients, non-moving vinyl grooves, contour paths, and grid geometries are cached once
 *   per `(chatTheme, backdropId, size)` inside `drawWithCache`.
 * - Moving particles reuse pre-allocated [Path] objects and immutable float tables (zero GC churn).
 * - Static procedural backdrops (`blueprint`, `linen`, `topo`, `arcade_grid`) run zero frame loops.
 * - Ambient frames are paced at ~20 fps in full chat (~30 fps in picker previews) and cleanly hold
 *   when [isPaused] returns `true` (e.g., during active `LazyColumn` scrolling).
 */
@Composable
fun ChatThemeWallpaper(
    chatTheme: MorganChatTheme,
    modifier: Modifier = Modifier,
    compactPreview: Boolean = false,
    backdropId: String = ChatBackdropIds.THEME_DEFAULT,
    customPhotoUri: String = "",
    customPhotoDim: Float = 0.55f,
    scrollOffsetProvider: () -> Float = { 0f },
    isPaused: () -> Boolean = { false }
) {
    val palette = remember(chatTheme) { buildChatColors(chatTheme) }
    val isDark = !chatTheme.isLight
    val studioPrefs = MorganTheme.appearanceStudio
    val nothingTokens = remember(isDark, studioPrefs.accentMode) {
        nothingTokensFor(isDark = isDark, accentMode = studioPrefs.accentMode)
    }

    // Custom gallery photo backdrop rendered via Coil with dim/tint scrim overlay.
    if (backdropId == ChatBackdropIds.CUSTOM_PHOTO && customPhotoUri.isNotBlank()) {
        val context = LocalContext.current
        val clampedDim = customPhotoDim.coerceIn(0f, 0.90f)
        val scrimColor = remember(palette.chatFeedCanvas, isDark) {
            if (isDark) Color.Black else palette.chatFeedCanvas
        }
        val tintColor = remember(palette.displayAccent, isDark) {
            palette.displayAccent.copy(alpha = if (isDark) 0.10f else 0.06f)
        }
        val imageRequest = remember(context, customPhotoUri) {
            ImageRequest.Builder(context)
                .data(Uri.parse(customPhotoUri))
                .crossfade(true)
                .build()
        }
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(palette.chatFeedCanvas)
        ) {
            AsyncImage(
                model = imageRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scrimColor.copy(alpha = clampedDim))
                    .background(tintColor)
            )
        }
        return
    }

    // Curated static procedural backdrops (zero frame loops — optimal on Redmi 10 GPU).
    when (backdropId) {
        ChatBackdropIds.BLUEPRINT -> {
            BlueprintBackdrop(
                palette = palette,
                nothingTokens = nothingTokens,
                isDark = isDark,
                compact = compactPreview,
                scrollOffsetProvider = scrollOffsetProvider,
                modifier = modifier
            )
            return
        }
        ChatBackdropIds.LINEN -> {
            LinenPaperBackdrop(
                palette = palette,
                nothingTokens = nothingTokens,
                isDark = isDark,
                compact = compactPreview,
                modifier = modifier
            )
            return
        }
        ChatBackdropIds.TOPO -> {
            TopographicBackdrop(
                palette = palette,
                nothingTokens = nothingTokens,
                isDark = isDark,
                compact = compactPreview,
                modifier = modifier
            )
            return
        }
        ChatBackdropIds.ARCADE_GRID -> {
            ArcadeGridBackdrop(
                palette = palette,
                nothingTokens = nothingTokens,
                isDark = isDark,
                compact = compactPreview,
                modifier = modifier
            )
            return
        }
    }

    val cycleState = remember(chatTheme, backdropId) { mutableFloatStateOf(0f) }
    val frameIntervalNs = if (compactPreview) PREVIEW_FRAME_INTERVAL_NS else FULL_CHAT_FRAME_INTERVAL_NS

    LaunchedEffect(chatTheme, backdropId, compactPreview) {
        snapshotFlow { isPaused() }
            .distinctUntilChanged()
            .collectLatest { paused ->
                if (paused) return@collectLatest
                var lastFrameNs = 0L
                var lastUpdateNs = 0L
                var phase = cycleState.floatValue
                while (true) {
                    withFrameNanos { nowNs ->
                        if (lastFrameNs == 0L) {
                            lastFrameNs = nowNs
                            lastUpdateNs = nowNs
                            return@withFrameNanos
                        }
                        val dtNs = (nowNs - lastFrameNs).coerceIn(0L, 100_000_000L)
                        lastFrameNs = nowNs
                        phase = (phase + dtNs.toFloat() / CYCLE_DURATION_NS.toFloat()) % 1f
                        if (nowNs - lastUpdateNs >= frameIntervalNs) {
                            lastUpdateNs = nowNs
                            cycleState.floatValue = phase
                        }
                    }
                }
            }
    }

    if (backdropId == ChatBackdropIds.AURORA) {
        AuroraMeshBackdrop(
            palette = palette,
            nothingTokens = nothingTokens,
            isDark = isDark,
            compact = compactPreview,
            cycleState = { cycleState.floatValue },
            modifier = modifier
        )
        return
    }

    val scratchPath = remember { Path() }
    val scratchPath2 = remember { Path() }

    // Theme-derived atmospheric color stops (zero hardcoded hex literals outside ui/theme/).
    val goldenHalo = remember(palette) { palette.outgoingBubble }
    val goldenGlow = remember(palette) { lerp(palette.outgoingBubble, Color.White, 0.25f) }
    val goldenCore = remember(palette) { lerp(palette.outgoingBubble, Color.White, 0.55f) }
    val sakuraBloom = remember(palette) { lerp(palette.displayAccent, Color.White, 0.48f) }
    val sakuraBranch = remember(palette) { lerp(palette.chatFeedCanvas, palette.displayAccent, 0.36f) }
    val matchaLeaf = remember(palette) { lerp(palette.displayAccent, palette.quotedAccentBar, 0.40f) }
    val oceanGlow = remember(palette) { lerp(palette.displayAccent, Color.White, 0.32f) }
    val amberGlow = remember(palette) { lerp(palette.outgoingBubble, Color.White, 0.22f) }
    val stormAccent = remember(palette) { palette.displayAccent }

    if (chatTheme == MorganChatTheme.MIDNIGHT_CARNIVAL && !compactPreview) {
        Box(modifier = modifier.fillMaxSize()) {
            MidnightCarnivalWallpaper(modifier = Modifier.fillMaxSize())
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val haloCenterBase = Offset(size.width * 0.62f, size.height * 0.20f)
                        val haloR = size.minDimension * 0.60f
                        val haloBrush = Brush.radialGradient(
                            colors = listOf(goldenHalo.copy(alpha = 0.14f), Color.Transparent),
                            center = haloCenterBase,
                            radius = haloR
                        )
                        onDrawBehind {
                            drawGoldenValleyOverlay(
                                cycle = cycleState.floatValue,
                                haloBrush = haloBrush,
                                haloCenter = haloCenterBase,
                                haloRadius = haloR,
                                glowColor = goldenGlow,
                                coreColor = goldenCore
                            )
                        }
                    }
            )
        }
        return
    }

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val backdropBrush = when (chatTheme) {
                    MorganChatTheme.NOTHING -> Brush.verticalGradient(
                        colors = listOf(nothingTokens.bgBase, nothingTokens.surfaceLow, nothingTokens.bgBase)
                    )
                    MorganChatTheme.NOTHING_LIGHT -> Brush.verticalGradient(
                        colors = listOf(nothingTokens.bgBase, nothingTokens.surfaceElevated, nothingTokens.bgBase)
                    )
                    MorganChatTheme.MIDNIGHT_CARNIVAL -> Brush.verticalGradient(
                        colors = listOf(
                            lerp(palette.chatFeedCanvas, Color.Black, 0.25f),
                            palette.headerGradientStart,
                            palette.opaqueBarBg
                        )
                    )
                    else -> Brush.verticalGradient(
                        colors = listOf(
                            palette.headerGradientStart,
                            palette.chatFeedCanvas,
                            lerp(palette.chatFeedCanvas, palette.opaqueBarBg, 0.55f),
                            palette.headerGradientEnd
                        )
                    )
                }

                val w = size.width
                val h = size.height
                val minDim = size.minDimension

                val orbCenter = Offset(w * 0.58f, h * 0.29f)
                val goldenPreviewHalo = Brush.radialGradient(
                    colors = listOf(goldenHalo.copy(alpha = 0.58f), Color.Transparent),
                    center = orbCenter,
                    radius = minDim * 0.68f
                )
                val ridge1 = Path().apply {
                    moveTo(0f, h * 0.78f)
                    cubicTo(w * 0.28f, h * 0.58f, w * 0.58f, h * 0.86f, w, h * 0.64f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                val ridge2 = Path().apply {
                    moveTo(0f, h * 0.88f)
                    cubicTo(w * 0.35f, h * 0.74f, w * 0.72f, h * 0.94f, w, h * 0.78f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }

                val sakuraMoonCenter = Offset(
                    w * (if (compactPreview) 0.66f else 0.74f),
                    h * (if (compactPreview) 0.29f else 0.22f)
                )
                val sakuraMoonHaloR = minDim * 0.82f
                val sakuraMoonBrush = Brush.radialGradient(
                    colors = listOf(
                        sakuraBloom.copy(alpha = if (compactPreview) 0.40f else 0.26f),
                        palette.displayAccent.copy(alpha = 0.09f),
                        Color.Transparent
                    ),
                    center = sakuraMoonCenter,
                    radius = sakuraMoonHaloR
                )
                val sakuraHorizonCenter = Offset(w * 0.14f, h * 0.88f)
                val sakuraHorizonBrush = Brush.radialGradient(
                    colors = listOf(palette.quotedAccentBar.copy(alpha = 0.17f), Color.Transparent),
                    center = sakuraHorizonCenter,
                    radius = minDim * 0.9f
                )

                val matchaSunCenter = Offset(w * 0.24f, h * 0.22f)
                val matchaSunR = minDim * 0.90f
                val matchaSunBrush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.62f), Color.Transparent),
                    center = matchaSunCenter,
                    radius = matchaSunR
                )

                val oceanBloomCenter = Offset(w * 0.48f, h * (if (compactPreview) 0.16f else 0.10f))
                val oceanBloomR = minDim * 1.12f
                val oceanBloomBrush = Brush.radialGradient(
                    colors = listOf(
                        oceanGlow.copy(alpha = if (compactPreview) 0.36f else 0.23f),
                        palette.displayAccent.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = oceanBloomCenter,
                    radius = oceanBloomR
                )
                val oceanRayBrush = Brush.verticalGradient(
                    colors = listOf(
                        oceanGlow.copy(alpha = if (compactPreview) 0.12f else 0.06f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = h * 0.55f
                )

                val amberLampCenter = Offset(w * 0.24f, h * (if (compactPreview) 0.24f else 0.19f))
                val amberLampR = minDim * 0.94f
                val amberLampBrush = Brush.radialGradient(
                    colors = listOf(
                        amberGlow.copy(alpha = if (compactPreview) 0.34f else 0.20f),
                        palette.displayAccent.copy(alpha = 0.06f),
                        Color.Transparent
                    ),
                    center = amberLampCenter,
                    radius = amberLampR
                )
                val amberDiscCenter = Offset(w * 0.94f, h * 0.84f)
                val amberMaxR = minDim * (if (compactPreview) 0.90f else 0.72f)
                val amberLabelBrush = Brush.radialGradient(
                    colors = listOf(
                        palette.displayAccent.copy(alpha = if (compactPreview) 0.38f else 0.22f),
                        palette.quotedAccentBar.copy(alpha = if (compactPreview) 0.20f else 0.10f),
                        Color.Transparent
                    ),
                    center = amberDiscCenter,
                    radius = amberMaxR * 0.28f
                )

                val stormSunCenter = Offset(
                    w * (if (compactPreview) 0.66f else 0.72f),
                    h * (if (compactPreview) 0.29f else 0.24f)
                )
                val stormGlowR = minDim * 0.66f
                val stormGlowBrush = Brush.radialGradient(
                    colors = listOf(
                        stormAccent.copy(alpha = if (compactPreview) 0.32f else 0.18f),
                        Color.Transparent
                    ),
                    center = stormSunCenter,
                    radius = stormGlowR
                )

                onDrawBehind {
                    val cycle = cycleState.floatValue
                    drawRect(brush = backdropBrush)
                    when (chatTheme) {
                        MorganChatTheme.MIDNIGHT_CARNIVAL -> drawGoldenValleyPreview(
                            cycle = cycle,
                            orbCenter = orbCenter,
                            haloBrush = goldenPreviewHalo,
                            ridge1 = ridge1,
                            ridge2 = ridge2,
                            coreColor = goldenCore,
                            ridgeColor1 = palette.opaqueBarBg.copy(alpha = 0.78f),
                            ridgeColor2 = lerp(palette.chatFeedCanvas, Color.Black, 0.35f).copy(alpha = 0.92f)
                        )
                        MorganChatTheme.SAKURA_DUSK -> drawSakuraDuskArtwork(
                            compact = compactPreview,
                            cycle = cycle,
                            moonCenter = sakuraMoonCenter,
                            moonBrush = sakuraMoonBrush,
                            moonHaloR = sakuraMoonHaloR,
                            horizonCenter = sakuraHorizonCenter,
                            horizonBrush = sakuraHorizonBrush,
                            bloomColor = sakuraBloom,
                            branchColor = sakuraBranch,
                            petalColor = palette.displayAccent,
                            path = scratchPath
                        )
                        MorganChatTheme.MATCHA_PAPER -> drawMatchaStudioArtwork(
                            compact = compactPreview,
                            cycle = cycle,
                            sunCenter = matchaSunCenter,
                            sunBrush = matchaSunBrush,
                            sunR = matchaSunR,
                            leafColor = matchaLeaf,
                            contourColor = palette.quotedAccentBar,
                            path = scratchPath
                        )
                        MorganChatTheme.OCEAN_ABYSS -> drawOceanAbyssArtwork(
                            compact = compactPreview,
                            cycle = cycle,
                            bloomCenter = oceanBloomCenter,
                            bloomBrush = oceanBloomBrush,
                            bloomR = oceanBloomR,
                            rayBrush = oceanRayBrush,
                            waveColor = oceanGlow,
                            path = scratchPath
                        )
                        MorganChatTheme.AMBER_VINYL -> drawAmberVinylArtwork(
                            compact = compactPreview,
                            cycle = cycle,
                            lampCenter = amberLampCenter,
                            lampBrush = amberLampBrush,
                            lampR = amberLampR,
                            discCenter = amberDiscCenter,
                            maxR = amberMaxR,
                            labelBrush = amberLabelBrush,
                            lampColor = amberGlow,
                            grooveColor = palette.displayAccent
                        )
                        MorganChatTheme.ESPRESSO_DARK -> drawStormInkArtwork(
                            compact = compactPreview,
                            cycle = cycle,
                            sunCenter = stormSunCenter,
                            glowBrush = stormGlowBrush,
                            glowR = stormGlowR,
                            eclipseColor = stormAccent,
                            coronaColor = lerp(stormAccent, Color.White, 0.25f),
                            streakColor = palette.datePillText,
                            washColor = lerp(palette.chatFeedCanvas, palette.opaqueBarBg, 0.45f),
                            path = scratchPath2
                        )
                        MorganChatTheme.OAT_LIGHT -> drawRicePaperArtwork(
                            compact = compactPreview,
                            cycle = cycle,
                            sealColor = palette.displayAccent,
                            arcColor = palette.quotedAccentBar,
                            speckColor = palette.datePillText,
                            path = scratchPath
                        )
                        MorganChatTheme.NOTHING -> drawNothingOsArtwork(
                            compact = compactPreview,
                            cycle = cycle,
                            isDark = true,
                            tokens = nothingTokens
                        )
                        MorganChatTheme.NOTHING_LIGHT -> drawNothingOsArtwork(
                            compact = compactPreview,
                            cycle = cycle,
                            isDark = false,
                            tokens = nothingTokens
                        )
                    }
                }
            }
    )
}

@Composable
private fun BlueprintBackdrop(
    palette: MorganChatColors,
    nothingTokens: NothingPaletteTokens,
    isDark: Boolean,
    compact: Boolean,
    scrollOffsetProvider: () -> Float,
    modifier: Modifier = Modifier
) {
    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val baseColor = if (palette.isNothing) nothingTokens.bgBase else palette.chatFeedCanvas
                val lineColor = (if (palette.isNothing) nothingTokens.inkPrimary else palette.displayAccent)
                    .copy(alpha = if (isDark) 0.08f else 0.10f)
                val dotColor = (if (palette.isNothing) nothingTokens.inkPrimary else palette.datePillText)
                    .copy(alpha = if (isDark) 0.14f else 0.16f)
                val accentColor = (if (palette.isNothing) nothingTokens.signalAccent else palette.displayAccent)
                    .copy(alpha = if (isDark) 0.26f else 0.22f)
                val minorStep = if (compact) 14.dp.toPx() else 20.dp.toPx()
                val majorEvery = 4
                val majorStep = minorStep * majorEvery
                val vignetteBrush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = if (isDark) 0.34f else 0.09f)),
                    center = Offset(size.width * 0.5f, size.height * 0.45f),
                    radius = size.maxDimension * 0.72f
                )
                val crossArm = if (compact) 3.dp.toPx() else 4.5.dp.toPx()
                val dotR = if (compact) 0.85.dp.toPx() else 1.1.dp.toPx()

                onDrawBehind {
                    drawRect(color = baseColor)
                    val parallaxY = if (compact) 0f else (scrollOffsetProvider() * 0.14f) % majorStep
                    // Micro-dot intersections + major architectural grid hairlines with scroll parallax
                    var y = -majorStep + parallaxY
                    var row = 0
                    while (y < size.height + majorStep) {
                        val isMajorRow = row % majorEvery == 0
                        if (isMajorRow) {
                            drawLine(
                                color = lineColor,
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = STROKE_HAIRLINE.width
                            )
                        }
                        var x = 0f
                        var col = 0
                        while (x < size.width + minorStep) {
                            val isMajorCol = col % majorEvery == 0
                            if (isMajorRow && isMajorCol) {
                                // Architectural crosshair marker
                                drawLine(
                                    color = accentColor,
                                    start = Offset(x - crossArm, y),
                                    end = Offset(x + crossArm, y),
                                    strokeWidth = 1.dp.toPx()
                                )
                                drawLine(
                                    color = accentColor,
                                    start = Offset(x, y - crossArm),
                                    end = Offset(x, y + crossArm),
                                    strokeWidth = 1.dp.toPx()
                                )
                            } else if (!compact || (row + col) % 2 == 0) {
                                drawCircle(color = dotColor, radius = dotR, center = Offset(x, y))
                            }
                            x += minorStep
                            col++
                        }
                        y += minorStep
                        row++
                    }
                    // Subtle vertical major grid lines
                    var vx = 0f
                    while (vx < size.width + majorStep) {
                        drawLine(
                            color = lineColor,
                            start = Offset(vx, 0f),
                            end = Offset(vx, size.height),
                            strokeWidth = STROKE_HAIRLINE.width
                        )
                        vx += majorStep
                    }
                    drawRect(brush = vignetteBrush)
                }
            }
    )
}

@Composable
private fun LinenPaperBackdrop(
    palette: MorganChatColors,
    nothingTokens: NothingPaletteTokens,
    isDark: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val baseTop = if (isDark) nothingTokens.surfaceLow else lerp(nothingTokens.bgBase, Color.White, 0.25f)
                val baseBot = if (isDark) nothingTokens.bgBase else lerp(nothingTokens.bgBase, palette.opaqueBarBg, 0.35f)
                val bgBrush = Brush.verticalGradient(listOf(baseTop, baseBot))
                val fiberColorA = (if (isDark) Color.White else nothingTokens.inkPrimary)
                    .copy(alpha = if (isDark) 0.032f else 0.035f)
                val fiberColorB = palette.displayAccent.copy(alpha = if (isDark) 0.025f else 0.028f)
                val step = if (compact) 4.dp.toPx() else 6.dp.toPx()
                val fleckCount = if (compact) 18 else 48
                val flecks = FloatArray(fleckCount * 2) { i ->
                    val seed = ((i + 1) * 0.6180339f * 13.7f) % 1f
                    seed
                }
                val vignetteBrush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = if (isDark) 0.26f else 0.06f)),
                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                    radius = size.maxDimension * 0.78f
                )

                onDrawBehind {
                    drawRect(brush = bgBrush)
                    var y = 0f
                    var row = 0
                    while (y < size.height) {
                        drawLine(
                            color = if (row % 3 == 0) fiberColorB else fiberColorA,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 0.8f
                        )
                        y += step
                        row++
                    }
                    var x = 0f
                    var col = 0
                    while (x < size.width) {
                        drawLine(
                            color = fiberColorA,
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = if (col % 4 == 0) 0.9f else 0.6f
                        )
                        x += step * 1.4f
                        col++
                    }
                    var i = 0
                    while (i < flecks.size) {
                        val fx = flecks[i] * size.width
                        val fy = flecks[i + 1] * size.height
                        drawCircle(color = fiberColorA.copy(alpha = fiberColorA.alpha * 1.8f), radius = 1.2f, center = Offset(fx, fy))
                        i += 2
                    }
                    drawRect(brush = vignetteBrush)
                }
            }
    )
}

@Composable
private fun TopographicBackdrop(
    palette: MorganChatColors,
    nothingTokens: NothingPaletteTokens,
    isDark: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val baseColor = if (palette.isNothing) nothingTokens.bgBase else palette.chatFeedCanvas
                val lineColor = (if (palette.isNothing) nothingTokens.inkPrimary else palette.displayAccent)
                    .copy(alpha = if (isDark) 0.11f else 0.12f)
                val accentLineColor = (if (palette.isNothing) nothingTokens.signalAccent else palette.displayAccent)
                    .copy(alpha = if (isDark) 0.22f else 0.20f)
                val w = size.width
                val h = size.height
                val contourCount = if (compact) 7 else 14
                val contourPaths = List(contourCount) { idx ->
                    val frac = idx.toFloat() / contourCount.coerceAtLeast(1)
                    val baseY = h * (0.04f + frac * 0.94f)
                    val amp1 = h * (0.025f + (idx % 3) * 0.014f)
                    val amp2 = h * (0.018f + ((idx + 1) % 3) * 0.010f)
                    val phase = idx * 0.85f
                    Path().apply {
                        val steps = 20
                        moveTo(0f, baseY + sin(phase) * amp1)
                        for (s in 1..steps) {
                            val t = s.toFloat() / steps
                            val x = w * t
                            val y = baseY +
                                sin(t * TWO_PI * 1.15f + phase) * amp1 +
                                cos(t * TWO_PI * 2.1f - phase * 0.7f) * amp2
                            lineTo(x, y)
                        }
                    }
                }
                val glowCenter = Offset(w * 0.72f, h * 0.26f)
                val glowBrush = Brush.radialGradient(
                    colors = listOf(accentLineColor.copy(alpha = if (isDark) 0.12f else 0.08f), Color.Transparent),
                    center = glowCenter,
                    radius = size.minDimension * 0.65f
                )

                onDrawBehind {
                    drawRect(color = baseColor)
                    drawCircle(brush = glowBrush, center = glowCenter, radius = size.minDimension * 0.65f)
                    contourPaths.forEachIndexed { idx, p ->
                        val isIndexContour = idx % 4 == 2
                        drawPath(
                            path = p,
                            color = if (isIndexContour) accentLineColor else lineColor,
                            style = if (isIndexContour) STROKE_CONTOUR else STROKE_HAIRLINE
                        )
                    }
                }
            }
    )
}

@Composable
private fun ArcadeGridBackdrop(
    palette: MorganChatColors,
    nothingTokens: NothingPaletteTokens,
    isDark: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val skyTop = if (palette.isNothing) nothingTokens.bgBase else lerp(palette.chatFeedCanvas, Color.Black, if (isDark) 0.25f else 0f)
                val skyBot = if (palette.isNothing) nothingTokens.surfaceLow else palette.headerGradientEnd
                val bgBrush = Brush.verticalGradient(listOf(skyTop, skyBot))
                val gridColor = (if (palette.isNothing) nothingTokens.inkPrimary else palette.displayAccent)
                    .copy(alpha = if (isDark) 0.14f else 0.14f)
                val accentColor = (if (palette.isNothing) nothingTokens.signalAccent else palette.displayAccent)
                    .copy(alpha = if (isDark) 0.30f else 0.24f)
                val w = size.width
                val h = size.height
                val horizonY = h * 0.42f
                val horizonGlow = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, accentColor.copy(alpha = 0.20f), Color.Transparent),
                    startY = horizonY - h * 0.14f,
                    endY = horizonY + h * 0.14f
                )
                val vanishX = w * 0.5f
                val rayCount = if (compact) 7 else 11
                val horizCount = if (compact) 6 else 10

                onDrawBehind {
                    drawRect(brush = bgBrush)
                    drawRect(brush = horizonGlow)
                    // Horizon line
                    drawLine(
                        color = accentColor,
                        start = Offset(0f, horizonY),
                        end = Offset(w, horizonY),
                        strokeWidth = 1.4.dp.toPx()
                    )
                    // Perspective receding vertical lines
                    for (i in -rayCount..rayCount) {
                        val bottomX = vanishX + i * (w / rayCount) * 1.45f
                        drawLine(
                            color = gridColor,
                            start = Offset(vanishX + i * (w * 0.03f), horizonY),
                            end = Offset(bottomX, h),
                            strokeWidth = 1.0f
                        )
                    }
                    // Perspective receding horizontal lines (quadratic spacing)
                    for (j in 1..horizCount) {
                        val t = j.toFloat() / horizCount
                        val y = horizonY + (h - horizonY) * (t * t)
                        drawLine(
                            color = gridColor.copy(alpha = gridColor.alpha * (0.4f + 0.6f * t)),
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.0f
                        )
                    }
                }
            }
    )
}

@Composable
private fun AuroraMeshBackdrop(
    palette: MorganChatColors,
    nothingTokens: NothingPaletteTokens,
    isDark: Boolean,
    compact: Boolean,
    cycleState: () -> Float,
    modifier: Modifier = Modifier
) {
    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val baseColor = if (palette.isNothing) nothingTokens.bgBase else palette.chatFeedCanvas
                val primaryGlow = if (palette.isNothing) nothingTokens.signalAccent else palette.displayAccent
                val secondaryGlow = if (palette.isNothing) nothingTokens.frostedBlueTint else palette.outgoingBubble
                val tertiaryGlow = if (palette.isNothing) nothingTokens.sageGreenTint else palette.quotedAccentBar
                val radiusPrimary = size.minDimension * (if (compact) 0.85f else 0.92f)
                val radiusSecondary = size.minDimension * (if (compact) 0.78f else 0.84f)
                val radiusTertiary = size.minDimension * (if (compact) 0.72f else 0.78f)
                val alphaScale = if (isDark) 0.24f else 0.18f

                onDrawBehind {
                    val cycle = cycleState()
                    val swayX = sin(cycle * TWO_PI) * size.width * 0.08f
                    val swayY = cos(cycle * TWO_PI) * size.height * 0.06f
                    drawRect(color = baseColor)

                    val c1 = Offset(size.width * 0.22f + swayX, size.height * 0.22f + swayY)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(primaryGlow.copy(alpha = alphaScale), Color.Transparent),
                            center = c1,
                            radius = radiusPrimary
                        ),
                        center = c1,
                        radius = radiusPrimary
                    )
                    val c2 = Offset(size.width * 0.82f - swayX, size.height * 0.36f - swayY)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(secondaryGlow.copy(alpha = alphaScale * 0.85f), Color.Transparent),
                            center = c2,
                            radius = radiusSecondary
                        ),
                        center = c2,
                        radius = radiusSecondary
                    )
                    val c3 = Offset(size.width * 0.45f + swayY * 0.6f, size.height * 0.82f - swayX * 0.4f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(tertiaryGlow.copy(alpha = alphaScale * 0.75f), Color.Transparent),
                            center = c3,
                            radius = radiusTertiary
                        ),
                        center = c3,
                        radius = radiusTertiary
                    )
                }
            }
    )
}

private fun DrawScope.drawGoldenValleyOverlay(
    cycle: Float,
    haloBrush: Brush,
    haloCenter: Offset,
    haloRadius: Float,
    glowColor: Color,
    coreColor: Color
) {
    val breath = 0.5f + 0.5f * sin(cycle * TWO_PI * 2f)
    drawCircle(
        brush = haloBrush,
        alpha = 0.65f + 0.35f * breath,
        center = haloCenter,
        radius = haloRadius
    )
    var i = 0
    var idx = 0
    while (i < GOLDEN_FIREFLIES.size) {
        val bx = GOLDEN_FIREFLIES[i]
        val by = GOLDEN_FIREFLIES[i + 1]
        val offset = GOLDEN_FIREFLIES[i + 2]
        val twinkle = 0.5f + 0.5f * sin(cycle * TWO_PI * (2 + idx % 2) + offset)
        val x = size.width * (bx + 0.025f * sin(cycle * TWO_PI + offset))
        val y = size.height * (by + 0.020f * cos(cycle * TWO_PI * 2f + offset))
        val coreR = 2.0f + (idx % 3) * 0.8f
        drawCircle(
            color = glowColor.copy(alpha = 0.14f * twinkle),
            radius = coreR * 3.8f,
            center = Offset(x, y)
        )
        drawCircle(
            color = coreColor.copy(alpha = 0.30f + 0.45f * twinkle),
            radius = coreR,
            center = Offset(x, y)
        )
        i += 3
        idx++
    }
}

private fun DrawScope.drawGoldenValleyPreview(
    cycle: Float,
    orbCenter: Offset,
    haloBrush: Brush,
    ridge1: Path,
    ridge2: Path,
    coreColor: Color,
    ridgeColor1: Color,
    ridgeColor2: Color
) {
    val breath = 0.5f + 0.5f * sin(cycle * TWO_PI * 2f)
    drawCircle(
        brush = haloBrush,
        alpha = 0.78f + 0.22f * breath,
        center = orbCenter,
        radius = size.minDimension * 0.68f
    )
    drawCircle(
        color = coreColor.copy(alpha = 0.52f + 0.18f * breath),
        radius = size.minDimension * 0.105f,
        center = orbCenter
    )
    var i = 0
    var idx = 0
    while (i < GOLDEN_PREVIEW_STARS.size) {
        val fx = GOLDEN_PREVIEW_STARS[i]
        val fy = GOLDEN_PREVIEW_STARS[i + 1]
        val twinkle = 0.45f + 0.55f * sin(cycle * TWO_PI * 3f + idx * 1.7f)
        drawCircle(
            color = coreColor.copy(alpha = 0.25f + 0.5f * twinkle),
            radius = 1.9f,
            center = Offset(size.width * fx, size.height * fy)
        )
        i += 2
        idx++
    }
    for (k in 0..2) {
        val t = (cycle * 2f + k * 0.33f) % 1f
        val x = size.width * (0.20f + k * 0.28f + 0.04f * sin(cycle * TWO_PI * 2f + k))
        val y = size.height * (0.48f - 0.18f * t)
        val alpha = sin(t * PI_F).coerceIn(0f, 1f)
        drawCircle(
            color = coreColor.copy(alpha = 0.55f * alpha),
            radius = 2.2f,
            center = Offset(x, y)
        )
    }
    drawPath(ridge1, ridgeColor1)
    drawPath(ridge2, ridgeColor2)
}

private fun DrawScope.drawSakuraDuskArtwork(
    compact: Boolean,
    cycle: Float,
    moonCenter: Offset,
    moonBrush: Brush,
    moonHaloR: Float,
    horizonCenter: Offset,
    horizonBrush: Brush,
    bloomColor: Color,
    branchColor: Color,
    petalColor: Color,
    path: Path
) {
    val breath = 0.5f + 0.5f * sin(cycle * TWO_PI * 2f)
    val sway = sin(cycle * TWO_PI * 2f)
    drawCircle(
        brush = moonBrush,
        alpha = 0.78f + 0.22f * breath,
        center = moonCenter,
        radius = moonHaloR
    )
    drawCircle(
        color = bloomColor.copy(alpha = (if (compact) 0.34f else 0.14f) + 0.05f * breath),
        radius = size.minDimension * (if (compact) 0.115f else 0.105f),
        center = moonCenter
    )
    drawCircle(
        brush = horizonBrush,
        alpha = 0.78f + 0.22f * breath,
        center = horizonCenter,
        radius = size.minDimension * 0.9f
    )
    val branchBaseY = size.height * (if (compact) 0.24f else 0.17f)
    val branchTipOffset = size.height * 0.015f * sway
    path.reset()
    path.moveTo(-size.width * 0.04f, branchBaseY)
    path.cubicTo(
        size.width * 0.18f, branchBaseY + size.height * 0.04f + branchTipOffset * 0.35f,
        size.width * 0.34f, branchBaseY - size.height * 0.04f + branchTipOffset * 0.7f,
        size.width * 0.50f, branchBaseY + size.height * 0.05f + branchTipOffset
    )
    drawPath(
        path = path,
        color = branchColor.copy(alpha = if (compact) 0.80f else 0.46f),
        style = if (compact) STROKE_BRANCH_COMPACT else STROKE_BRANCH_FULL
    )
    val clusterR = size.minDimension * (if (compact) 0.036f else 0.018f)
    var cIdx = 0
    var c = 0
    while (c < SAKURA_BRANCH_CLUSTERS.size) {
        val bx = SAKURA_BRANCH_CLUSTERS[c]
        val dy = SAKURA_BRANCH_CLUSTERS[c + 1]
        val cx = size.width * bx
        val cy = branchBaseY + size.height * dy + branchTipOffset * (cIdx + 1) * 0.3f
        drawCircle(
            color = bloomColor.copy(alpha = if (compact) 0.44f else 0.24f),
            radius = clusterR,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = Color.White.copy(alpha = if (compact) 0.46f else 0.26f),
            radius = clusterR * 0.45f,
            center = Offset(cx + clusterR * 0.25f, cy - clusterR * 0.15f)
        )
        c += 2
        cIdx++
    }
    val petalBase = size.minDimension * (if (compact) 0.044f else 0.023f)
    var p = 0
    var idx = 0
    while (p < SAKURA_PETALS.size) {
        val fx = SAKURA_PETALS[p]
        val startY = SAKURA_PETALS[p + 1]
        val speed = SAKURA_PETALS[p + 2]
        val progress = (startY + cycle * speed) % 1f
        val x = size.width * (fx + 0.055f * sin(progress * TWO_PI + idx * 0.9f))
        val y = size.height * (-0.06f + progress * 1.12f)
        val angle = (cycle * 360f * speed * (if (idx % 2 == 0) 1f else -1f)) + idx * 33f
        val r = petalBase * (0.78f + (idx % 3) * 0.24f)
        val edgeFade = sin(progress * PI_F).coerceIn(0f, 1f)
        rotate(degrees = angle, pivot = Offset(x, y)) {
            path.reset()
            path.moveTo(x, y - r)
            path.cubicTo(x + r * 0.85f, y - r * 0.35f, x + r * 0.65f, y + r * 0.85f, x, y + r)
            path.cubicTo(x - r * 0.65f, y + r * 0.85f, x - r * 0.85f, y - r * 0.35f, x, y - r)
            path.close()
            val a = ((if (compact) 0.32f else 0.17f) + (idx % 3) * 0.04f) * (0.35f + 0.65f * edgeFade)
            drawPath(path, petalColor.copy(alpha = a))
        }
        p += 3
        idx++
    }
    var s = 0
    var sIdx = 0
    while (s < SAKURA_STARS.size) {
        val fx = SAKURA_STARS[s]
        val fy = SAKURA_STARS[s + 1]
        val twinkle = 0.35f + 0.65f * (0.5f + 0.5f * sin(cycle * TWO_PI * (3 + sIdx % 2) + sIdx * 1.4f))
        drawCircle(
            color = Color.White.copy(alpha = (if (compact) 0.45f else 0.30f) * twinkle),
            radius = if (compact) 2.2f else 2.4f,
            center = Offset(size.width * fx, size.height * fy)
        )
        s += 2
        sIdx++
    }
}

private fun DrawScope.drawMatchaStudioArtwork(
    compact: Boolean,
    cycle: Float,
    sunCenter: Offset,
    sunBrush: Brush,
    sunR: Float,
    leafColor: Color,
    contourColor: Color,
    path: Path
) {
    val breath = 0.5f + 0.5f * sin(cycle * TWO_PI * 2f)
    val sway = sin(cycle * TWO_PI * 2f)
    drawCircle(
        brush = sunBrush,
        alpha = 0.84f + 0.16f * breath,
        center = sunCenter,
        radius = sunR
    )
    drawCircle(
        color = lerp(leafColor, Color.White, 0.72f).copy(alpha = (if (compact) 0.42f else 0.24f) + 0.08f * breath),
        radius = size.minDimension * (if (compact) 0.12f else 0.095f),
        center = sunCenter
    )
    drawCircle(
        color = leafColor.copy(alpha = if (compact) 0.18f else 0.09f),
        radius = size.minDimension * (if (compact) 0.17f else 0.135f + 0.008f * breath),
        center = sunCenter,
        style = STROKE_THIN
    )

    val tip1Y = size.height * (0.48f + 0.022f * sway)
    path.reset()
    path.moveTo(size.width * 1.04f, size.height * 0.22f)
    path.quadraticTo(size.width * 0.64f, size.height * 0.28f, size.width * 0.72f, tip1Y)
    path.quadraticTo(size.width * 0.92f, size.height * 0.40f, size.width * 1.04f, size.height * 0.22f)
    path.close()
    drawPath(path, leafColor.copy(alpha = if (compact) 0.18f else 0.09f))

    path.reset()
    path.moveTo(-size.width * 0.05f, size.height * 0.88f)
    path.quadraticTo(
        size.width * 0.28f,
        size.height * (0.68f - 0.018f * sway),
        size.width * 0.40f,
        size.height * 0.92f
    )
    path.quadraticTo(size.width * 0.18f, size.height * 1.02f, -size.width * 0.05f, size.height * 0.88f)
    path.close()
    drawPath(path, leafColor.copy(alpha = if (compact) 0.14f else 0.075f))

    path.reset()
    path.moveTo(0f, size.height * (0.38f + 0.014f * sway))
    path.cubicTo(
        size.width * 0.32f, size.height * (0.30f - 0.018f * sway),
        size.width * 0.64f, size.height * (0.46f + 0.018f * sway),
        size.width, size.height * (0.40f - 0.012f * sway)
    )
    drawPath(
        path,
        color = contourColor.copy(alpha = if (compact) 0.18f else 0.085f),
        style = STROKE_CONTOUR
    )

    var p = 0
    var idx = 0
    while (p < MATCHA_POLLEN.size) {
        val fx = MATCHA_POLLEN[p]
        val fy = MATCHA_POLLEN[p + 1]
        val t = (cycle * 2f + idx * 0.17f) % 1f
        val driftX = 0.025f * sin(cycle * TWO_PI + idx * 1.1f)
        val driftY = -0.035f * t
        val env = sin(t * PI_F).coerceIn(0f, 1f)
        drawCircle(
            color = leafColor.copy(alpha = 0.22f * env),
            radius = if (compact) 1.8f else 2.2f,
            center = Offset(size.width * (fx + driftX), size.height * (fy + driftY))
        )
        p += 2
        idx++
    }
}

private fun DrawScope.drawOceanAbyssArtwork(
    compact: Boolean,
    cycle: Float,
    bloomCenter: Offset,
    bloomBrush: Brush,
    bloomR: Float,
    rayBrush: Brush,
    waveColor: Color,
    path: Path
) {
    val breath = 0.5f + 0.5f * sin(cycle * TWO_PI * 2f)
    drawCircle(
        brush = bloomBrush,
        alpha = 0.78f + 0.22f * breath,
        center = bloomCenter,
        radius = bloomR
    )
    val rayAlpha = 0.65f + 0.35f * breath
    for (rIdx in 0..2) {
        val baseX = size.width * (0.28f + rIdx * 0.22f + 0.03f * sin(cycle * TWO_PI * 2f + rIdx * 1.4f))
        val rayWidth = size.width * 0.08f
        path.reset()
        path.moveTo(baseX - rayWidth * 0.4f, 0f)
        path.lineTo(baseX + rayWidth * 0.4f, 0f)
        path.lineTo(baseX + rayWidth * 1.5f, size.height * 0.55f)
        path.lineTo(baseX - rayWidth * 0.8f, size.height * 0.55f)
        path.close()
        drawPath(path, brush = rayBrush, alpha = rayAlpha)
    }
    val waveStroke = if (compact) STROKE_WAVE_COMPACT else STROKE_WAVE_FULL
    val steps = 20
    for (waveIdx in 0..3) {
        val yBase = size.height * (if (compact) (0.24f + waveIdx * 0.18f) else (0.19f + waveIdx * 0.20f))
        val amp = size.height * (if (compact) 0.045f else 0.030f)
        val phase = waveIdx * 1.35f + cycle * TWO_PI * (if (waveIdx % 2 == 0) 3f else -2f)
        path.reset()
        path.moveTo(0f, yBase + sin(phase) * amp)
        for (s in 1..steps) {
            val t = s.toFloat() / steps
            path.lineTo(size.width * t, yBase + sin(t * TWO_PI + phase) * amp)
        }
        drawPath(
            path = path,
            color = waveColor.copy(alpha = (if (compact) 0.22f else 0.105f) - waveIdx * 0.015f),
            style = waveStroke
        )
    }
    var b = 0
    var idx = 0
    while (b < OCEAN_BUBBLES.size) {
        val fx = OCEAN_BUBBLES[b]
        val startY = OCEAN_BUBBLES[b + 1]
        val fr = OCEAN_BUBBLES[b + 2]
        val speed = if (idx % 2 == 0) 2 else 3
        val progress = (startY + cycle * speed) % 1f
        val y = size.height * (1.06f - progress * 1.12f)
        val x = size.width * (fx + 0.024f * sin(progress * TWO_PI * 2f + idx))
        val r = size.minDimension * fr * (if (compact) 1.45f else 1f)
        val fade = sin(progress * PI_F).coerceIn(0f, 1f)
        drawCircle(
            color = waveColor.copy(alpha = (if (compact) 0.30f else 0.18f) * fade),
            radius = r,
            center = Offset(x, y),
            style = STROKE_THIN
        )
        drawCircle(
            color = Color.White.copy(alpha = (if (compact) 0.36f else 0.22f) * fade),
            radius = r * 0.24f,
            center = Offset(x - r * 0.32f, y - r * 0.32f)
        )
        b += 3
        idx++
    }
}

private fun DrawScope.drawAmberVinylArtwork(
    compact: Boolean,
    cycle: Float,
    lampCenter: Offset,
    lampBrush: Brush,
    lampR: Float,
    discCenter: Offset,
    maxR: Float,
    labelBrush: Brush,
    lampColor: Color,
    grooveColor: Color
) {
    val breath = 0.5f + 0.5f * sin(cycle * TWO_PI * 2f)
    drawCircle(
        brush = lampBrush,
        alpha = 0.78f + 0.22f * breath,
        center = lampCenter,
        radius = lampR
    )
    drawCircle(
        color = lampColor.copy(alpha = (if (compact) 0.30f else 0.15f) + 0.06f * breath),
        radius = size.minDimension * (if (compact) 0.08f else 0.065f),
        center = lampCenter
    )
    val grooveCount = if (compact) 8 else 14
    for (i in 1..grooveCount) {
        val ratio = i.toFloat() / grooveCount
        val r = maxR * (0.28f + 0.72f * ratio)
        drawCircle(
            color = grooveColor.copy(alpha = (if (compact) 0.16f else 0.08f) * (1f - ratio * 0.42f)),
            radius = r,
            center = discCenter,
            style = STROKE_GROOVE
        )
    }
    rotate(degrees = cycle * 360f * 2f, pivot = discCenter) {
        val topLeft = Offset(discCenter.x - maxR, discCenter.y - maxR)
        val arcSize = Size(maxR * 2f, maxR * 2f)
        drawArc(
            color = lampColor.copy(alpha = if (compact) 0.22f else 0.12f),
            startAngle = -26f,
            sweepAngle = 52f,
            useCenter = true,
            topLeft = topLeft,
            size = arcSize
        )
        drawArc(
            color = lampColor.copy(alpha = if (compact) 0.16f else 0.09f),
            startAngle = 154f,
            sweepAngle = 48f,
            useCenter = true,
            topLeft = topLeft,
            size = arcSize
        )
    }
    drawCircle(
        brush = labelBrush,
        alpha = 0.78f + 0.22f * breath,
        center = discCenter,
        radius = maxR * 0.28f
    )
    var m = 0
    var idx = 0
    while (m < AMBER_MOTES.size) {
        val fx = AMBER_MOTES[m]
        val fy = AMBER_MOTES[m + 1]
        val t = (cycle * 2f + idx * 0.19f) % 1f
        val x = size.width * (fx + 0.025f * sin(cycle * TWO_PI + idx * 1.3f))
        val y = size.height * (fy - 0.045f * t)
        val a = 0.12f + 0.22f * sin(t * PI_F).coerceIn(0f, 1f)
        drawCircle(
            color = lampColor.copy(alpha = a),
            radius = if (compact) 2.0f else 2.3f,
            center = Offset(x, y)
        )
        m += 2
        idx++
    }
}

private fun DrawScope.drawStormInkArtwork(
    compact: Boolean,
    cycle: Float,
    sunCenter: Offset,
    glowBrush: Brush,
    glowR: Float,
    eclipseColor: Color,
    coronaColor: Color,
    streakColor: Color,
    washColor: Color,
    path: Path
) {
    val breath = 0.5f + 0.5f * sin(cycle * TWO_PI * 2f)
    drawCircle(
        brush = glowBrush,
        alpha = 0.76f + 0.24f * breath,
        center = sunCenter,
        radius = glowR
    )
    val eclipseR = size.minDimension * (if (compact) 0.125f else 0.115f)
    drawCircle(
        color = eclipseColor.copy(alpha = if (compact) 0.38f else 0.18f),
        radius = eclipseR,
        center = sunCenter,
        style = if (compact) STROKE_ECLIPSE_COMPACT else STROKE_ECLIPSE_FULL
    )
    drawArc(
        color = coronaColor.copy(alpha = if (compact) 0.58f else 0.32f),
        startAngle = cycle * 360f * 2f,
        sweepAngle = 78f,
        useCenter = false,
        topLeft = Offset(sunCenter.x - eclipseR, sunCenter.y - eclipseR),
        size = Size(eclipseR * 2f, eclipseR * 2f),
        style = if (compact) STROKE_CORONA_COMPACT else STROKE_CORONA_FULL
    )
    val rainColor = streakColor.copy(alpha = if (compact) 0.12f else 0.06f)
    val count = if (compact) 8 else 16
    val len = size.height * 0.11f
    for (i in 0 until count) {
        val seed = (i * 0.37f) % 1f
        val progress = (seed + cycle * 6f) % 1f
        val y = -len + progress * (size.height + len * 2f)
        val x = size.width * ((i + 0.4f) / count) - progress * size.width * 0.05f
        drawLine(
            color = rainColor,
            start = Offset(x, y),
            end = Offset(x - len * 0.22f, y + len),
            strokeWidth = 1.25f,
            cap = StrokeCap.Round
        )
    }
    val mistShift = size.height * 0.015f * sin(cycle * TWO_PI)
    path.reset()
    path.moveTo(0f, size.height * 0.80f + mistShift)
    path.cubicTo(
        size.width * 0.32f, size.height * 0.66f - mistShift * 0.5f,
        size.width * 0.66f, size.height * 0.88f + mistShift * 0.5f,
        size.width, size.height * 0.72f - mistShift
    )
    path.lineTo(size.width, size.height)
    path.lineTo(0f, size.height)
    path.close()
    drawPath(path, washColor.copy(alpha = 0.58f))
}

private fun DrawScope.drawRicePaperArtwork(
    compact: Boolean,
    cycle: Float,
    sealColor: Color,
    arcColor: Color,
    speckColor: Color,
    path: Path
) {
    val breath = 0.5f + 0.5f * sin(cycle * TWO_PI * 2f)
    val sway = sin(cycle * TWO_PI * 2f)
    val sealCenter = Offset(
        size.width * (if (compact) 0.66f else 0.72f),
        size.height * (if (compact) 0.29f else 0.24f)
    )
    drawCircle(
        color = sealColor.copy(alpha = (if (compact) 0.22f else 0.11f) + 0.05f * breath),
        radius = size.minDimension * (if (compact) 0.135f else 0.125f),
        center = sealCenter
    )
    drawCircle(
        color = sealColor.copy(alpha = (if (compact) 0.28f else 0.14f) * (0.65f + 0.35f * breath)),
        radius = size.minDimension * ((if (compact) 0.195f else 0.18f) + 0.020f * breath),
        center = sealCenter,
        style = STROKE_THIN
    )
    val resolvedArc = arcColor.copy(alpha = if (compact) 0.18f else 0.085f)
    for (i in 0..2) {
        val y = size.height * (0.50f + i * 0.15f)
        val wave = size.height * 0.016f * sin(cycle * TWO_PI * 2f + i * 1.1f)
        path.reset()
        path.moveTo(0f, y + wave)
        path.cubicTo(
            size.width * 0.35f, y - size.height * 0.08f - wave,
            size.width * 0.70f, y + size.height * 0.07f + wave,
            size.width, y - size.height * 0.03f - wave * 0.5f
        )
        drawPath(path, color = resolvedArc, style = STROKE_TOPO)
    }
    val speck = speckColor.copy(alpha = 0.095f)
    for (i in 0 until 12) {
        val angle = i * 2.3f
        val fx = (0.5f + 0.42f * cos(angle) + 0.015f * sin(cycle * TWO_PI + i)).coerceIn(0.05f, 0.95f)
        val fy = (0.5f + 0.42f * sin(angle * 1.4f) + 0.018f * sway * (if (i % 2 == 0) 1f else -1f)).coerceIn(0.05f, 0.95f)
        drawCircle(speck, radius = 1.7f, center = Offset(size.width * fx, size.height * fy))
    }
}

/**
 * Polarity-aware Nothing OS 4.0 / 5.0 hardware artwork (fixes B-03):
 * - Dark mode (`isDark = true`): white ink dot-matrix & Glyph arcs on `#000000` OLED.
 * - Light mode (`isDark = false`): `#0B0B0D` ink dot-matrix & Glyph arcs on `#F2F2EE` ceramic.
 */
private fun DrawScope.drawNothingOsArtwork(
    compact: Boolean,
    cycle: Float,
    isDark: Boolean,
    tokens: NothingPaletteTokens
) {
    val w = size.width
    val h = size.height
    val breath = 0.5f + 0.5f * sin(cycle * TWO_PI * 2f)
    val step = if (compact) 22f else 42f
    val dotR = if (compact) 1.35f else 1.75f
    val glyphCenter = Offset(
        w * (if (compact) 0.68f else 0.72f),
        h * (if (compact) 0.30f else 0.24f)
    )
    val ringR = size.minDimension * (if (compact) 0.20f else 0.16f)
    val inkColor = tokens.inkPrimary
    val dotIdleColor = tokens.dotMatrixInactive
    val dotLitColor = if (isDark) tokens.hairlineStrong else tokens.inkSecondary
    val signalColor = tokens.signalAccent

    // Exposed monochrome dot-matrix grid
    var y = step * 0.6f
    var row = 0
    while (y < h) {
        var x = step * 0.6f
        var col = 0
        while (x < w) {
            val dx = x - glyphCenter.x
            val dy = y - glyphCenter.y
            val distSq = dx * dx + dy * dy
            val nearGlyph = distSq < (ringR * 1.9f) * (ringR * 1.9f)
            val wave = if (nearGlyph) (0.35f + 0.65f * breath) else 1f
            val dotColor = if (nearGlyph) {
                dotLitColor.copy(alpha = (if (isDark) 0.56f else 0.36f) * wave)
            } else {
                dotIdleColor.copy(alpha = if ((row + col) % 7 == 0) {
                    if (isDark) 0.95f else 0.90f
                } else {
                    if (isDark) 0.72f else 0.55f
                })
            }
            drawCircle(color = dotColor, radius = dotR, center = Offset(x, y))
            x += step
            col++
        }
        y += step
        row++
    }

    // Concentric segmented Glyph ring
    val arcSize = Size(ringR * 2f, ringR * 2f)
    val topLeft = Offset(glyphCenter.x - ringR, glyphCenter.y - ringR)
    drawArc(
        color = inkColor.copy(alpha = if (compact) 0.26f else if (!isDark) 0.14f else 0.22f),
        startAngle = -75f,
        sweepAngle = 120f,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = STROKE_NOTHING_RING
    )
    drawArc(
        color = inkColor.copy(alpha = if (compact) 0.20f else if (!isDark) 0.10f else 0.16f),
        startAngle = 80f,
        sweepAngle = 155f,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = STROKE_NOTHING_RING
    )
    drawArc(
        color = inkColor.copy(alpha = (if (compact) 0.72f else 0.42f) * (0.65f + 0.35f * breath)),
        startAngle = cycle * 360f * 2f,
        sweepAngle = 52f,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = STROKE_NOTHING_ARC
    )

    // Signature pulsing signal dot core
    drawCircle(
        color = signalColor.copy(alpha = (if (compact) 0.30f else 0.20f) + 0.16f * breath),
        radius = ringR * (0.34f + 0.08f * breath),
        center = glyphCenter
    )
    drawCircle(
        color = signalColor,
        radius = if (compact) 5.5f else 7.5f,
        center = glyphCenter
    )

    // Subtle secondary binary pips drifting vertically along opposite column
    val pipX = w * 0.14f
    for (i in 0..2) {
        val t = (cycle * 2f + i * 0.33f) % 1f
        val py = h * (0.18f + t * 0.66f)
        val env = sin(t * PI_F).coerceIn(0f, 1f)
        drawCircle(
            color = if (i == 0) signalColor.copy(alpha = 0.62f * env) else inkColor.copy(alpha = 0.28f * env),
            radius = if (compact) 2.2f else 2.8f,
            center = Offset(pipX, py)
        )
    }
}
