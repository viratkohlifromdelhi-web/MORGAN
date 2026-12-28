package com.example.ui.components

import android.content.Context
import android.graphics.BitmapFactory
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.example.R
import com.example.data.MorganChatTheme
import com.example.ui.theme.CarnivalFeedBackdrop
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

private val COLOR_GOLDEN_HALO = Color(0xFFF6C66A)
private val COLOR_GOLDEN_FIREFLY_GLOW = Color(0xFFFFE199)
private val COLOR_GOLDEN_FIREFLY_CORE = Color(0xFFFFF4CC)
private val COLOR_GOLDEN_ORB = Color(0xFFFFEAC0)
private val COLOR_GOLDEN_STAR = Color(0xFFFFF2D1)
private val COLOR_GOLDEN_MOTE = Color(0xFFFFDC8C)
private val COLOR_SAKURA_MOON = Color(0xFFFDE6F0)
private val COLOR_SAKURA_BRANCH = Color(0xFF47284E)
private val COLOR_SAKURA_BLOSSOM = Color(0xFFF9BCD6)
private val COLOR_SAKURA_BLOSSOM_CORE = Color(0xFFFFEEF5)
private val COLOR_SAKURA_PETAL = Color(0xFFF6A8C9)
private val COLOR_SAKURA_STAR = Color(0xFFFFEDF4)
private val COLOR_SAKURA_LAVENDER = Color(0xFF8E4D8C)
private val COLOR_MATCHA_SUN = Color(0xFFE4E8CF)
private val COLOR_MATCHA_LEAF = Color(0xFF4A785B)
private val COLOR_MATCHA_CONTOUR = Color(0xFF2E5A44)
private val COLOR_MATCHA_POLLEN = Color(0xFF4A6B4D)
private val COLOR_OCEAN_RAY = Color(0xFF7BE7FF)
private val COLOR_OCEAN_WAVE = Color(0xFF56D4F5)
private val COLOR_OCEAN_BUBBLE = Color(0xFF8BE8FF)
private val COLOR_AMBER_LAMP = Color(0xFFFFDE9E)
private val COLOR_AMBER_GROOVE = Color(0xFFE8AE5C)
private val COLOR_AMBER_SHEEN = Color(0xFFFFD891)
private val COLOR_AMBER_MOTE = Color(0xFFF6D28B)
private val COLOR_STORM_ECLIPSE = Color(0xFFE85D2A)
private val COLOR_STORM_CORONA = Color(0xFFFF8F61)
private val COLOR_STORM_RAIN = Color(0xFFEDE8DF)
private val COLOR_STORM_WASH = Color(0xFF282224)
private val COLOR_RICE_SEAL = Color(0xFFD14B32)
private val COLOR_RICE_ARC = Color(0xFF8C7A66)
private val COLOR_RICE_SPECK = Color(0xFF7D6C58)
private val COLOR_NOTHING_RED = Color(0xFFD71921)
private val COLOR_NOTHING_DOT = Color(0xFF232327)
private val COLOR_NOTHING_DOT_LIT = Color(0xFF5A5A60)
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
 * Renders continuously animated, bespoke procedural atmospheric artwork for every [MorganChatTheme].
 *
 * Performance design:
 * - Static gradients, non-moving vinyl grooves, and ridge paths are cached once per `(chatTheme, size)`
 *   inside `drawWithCache` instead of being rebuilt every frame.
 * - Moving particles reuse pre-allocated [Path] objects and immutable float tables (zero GC churn).
 * - Ambient frames are paced at ~20 fps in full chat (~30 fps in picker previews) and cleanly hold
 *   when [isPaused] returns `true` (e.g., during active `LazyColumn` scrolling) so scrolling receives
 *   100% of the CPU/GPU frame budget with zero visual flicker.
 */
@Composable
fun ChatThemeWallpaper(
    chatTheme: MorganChatTheme,
    modifier: Modifier = Modifier,
    compactPreview: Boolean = false,
    isPaused: () -> Boolean = { false }
) {
    val cycleState = remember(chatTheme) { mutableFloatStateOf(0f) }
    val frameIntervalNs = if (compactPreview) PREVIEW_FRAME_INTERVAL_NS else FULL_CHAT_FRAME_INTERVAL_NS

    LaunchedEffect(chatTheme, compactPreview) {
        androidx.compose.runtime.snapshotFlow { isPaused() }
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

    val scratchPath = remember { Path() }
    val scratchPath2 = remember { Path() }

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
                            colors = listOf(COLOR_GOLDEN_HALO.copy(alpha = 0.14f), Color.Transparent),
                            center = haloCenterBase,
                            radius = haloR
                        )
                        onDrawBehind {
                            drawGoldenValleyOverlay(
                                cycle = cycleState.floatValue,
                                haloBrush = haloBrush,
                                haloCenter = haloCenterBase,
                                haloRadius = haloR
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
                    MorganChatTheme.MIDNIGHT_CARNIVAL -> Brush.verticalGradient(
                        colors = listOf(Color(0xFF0A1B29), Color(0xFF133345), Color(0xFF2B3A42))
                    )
                    MorganChatTheme.SAKURA_DUSK -> Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF171022),
                            Color(0xFF23152C),
                            Color(0xFF2E1931),
                            Color(0xFF181020)
                        )
                    )
                    MorganChatTheme.MATCHA_PAPER -> Brush.verticalGradient(
                        colors = listOf(Color(0xFFF6F8F0), Color(0xFFEBEFE2), Color(0xFFE2E9D7))
                    )
                    MorganChatTheme.OCEAN_ABYSS -> Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0A283C),
                            Color(0xFF081C2A),
                            Color(0xFF06131D),
                            Color(0xFF0B2634)
                        )
                    )
                    MorganChatTheme.AMBER_VINYL -> Brush.verticalGradient(
                        colors = listOf(Color(0xFF1F160F), Color(0xFF18110C), Color(0xFF25190F))
                    )
                    MorganChatTheme.ESPRESSO_DARK -> Brush.verticalGradient(
                        colors = listOf(Color(0xFF141316), Color(0xFF1B1718), Color(0xFF111013))
                    )
                    MorganChatTheme.OAT_LIGHT -> Brush.verticalGradient(
                        colors = listOf(Color(0xFFFAF5EC), Color(0xFFF3ECE0), Color(0xFFECE3D3))
                    )
                    MorganChatTheme.NOTHING -> Brush.verticalGradient(
                        colors = listOf(Color(0xFF000000), Color(0xFF020203), Color(0xFF000000))
                    )
                    MorganChatTheme.NOTHING_LIGHT -> Brush.verticalGradient(
                        colors = listOf(Color(0xFFF2F2EE), Color(0xFFECECE7), Color(0xFFF2F2EE))
                    )
                }

                // Cached static radial glow & geometry per theme/size.
                val w = size.width
                val h = size.height
                val minDim = size.minDimension

                val orbCenter = Offset(w * 0.58f, h * 0.29f)
                val goldenPreviewHalo = Brush.radialGradient(
                    colors = listOf(Color(0xFFF9CF7A).copy(alpha = 0.58f), Color.Transparent),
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
                        COLOR_SAKURA_PETAL.copy(alpha = if (compactPreview) 0.40f else 0.26f),
                        Color(0xFFB55D9E).copy(alpha = 0.09f),
                        Color.Transparent
                    ),
                    center = sakuraMoonCenter,
                    radius = sakuraMoonHaloR
                )
                val sakuraHorizonCenter = Offset(w * 0.14f, h * 0.88f)
                val sakuraHorizonBrush = Brush.radialGradient(
                    colors = listOf(COLOR_SAKURA_LAVENDER.copy(alpha = 0.17f), Color.Transparent),
                    center = sakuraHorizonCenter,
                    radius = minDim * 0.9f
                )

                val matchaSunCenter = Offset(w * 0.24f, h * 0.22f)
                val matchaSunR = minDim * 0.90f
                val matchaSunBrush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFFBEA).copy(alpha = 0.82f), Color.Transparent),
                    center = matchaSunCenter,
                    radius = matchaSunR
                )

                val oceanBloomCenter = Offset(w * 0.48f, h * (if (compactPreview) 0.16f else 0.10f))
                val oceanBloomR = minDim * 1.12f
                val oceanBloomBrush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF3BD8F8).copy(alpha = if (compactPreview) 0.38f else 0.25f),
                        Color(0xFF0EA5C6).copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = oceanBloomCenter,
                    radius = oceanBloomR
                )
                val oceanRayBrush = Brush.verticalGradient(
                    colors = listOf(
                        COLOR_OCEAN_RAY.copy(alpha = if (compactPreview) 0.12f else 0.06f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = h * 0.55f
                )

                val amberLampCenter = Offset(w * 0.24f, h * (if (compactPreview) 0.24f else 0.19f))
                val amberLampR = minDim * 0.94f
                val amberLampBrush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFF3BA62).copy(alpha = if (compactPreview) 0.36f else 0.22f),
                        Color(0xFFC26D2D).copy(alpha = 0.06f),
                        Color.Transparent
                    ),
                    center = amberLampCenter,
                    radius = amberLampR
                )
                val amberDiscCenter = Offset(w * 0.94f, h * 0.84f)
                val amberMaxR = minDim * (if (compactPreview) 0.90f else 0.72f)
                val amberLabelBrush = Brush.radialGradient(
                    colors = listOf(
                        COLOR_AMBER_GROOVE.copy(alpha = if (compactPreview) 0.40f else 0.23f),
                        Color(0xFF8C4A1C).copy(alpha = if (compactPreview) 0.22f else 0.11f),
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
                        COLOR_STORM_ECLIPSE.copy(alpha = if (compactPreview) 0.34f else 0.19f),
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
                            ridge2 = ridge2
                        )
                        MorganChatTheme.SAKURA_DUSK -> drawSakuraDuskArtwork(
                            compact = compactPreview,
                            cycle = cycle,
                            moonCenter = sakuraMoonCenter,
                            moonBrush = sakuraMoonBrush,
                            moonHaloR = sakuraMoonHaloR,
                            horizonCenter = sakuraHorizonCenter,
                            horizonBrush = sakuraHorizonBrush,
                            path = scratchPath
                        )
                        MorganChatTheme.MATCHA_PAPER -> drawMatchaStudioArtwork(
                            compact = compactPreview,
                            cycle = cycle,
                            sunCenter = matchaSunCenter,
                            sunBrush = matchaSunBrush,
                            sunR = matchaSunR,
                            path = scratchPath
                        )
                        MorganChatTheme.OCEAN_ABYSS -> drawOceanAbyssArtwork(
                            compact = compactPreview,
                            cycle = cycle,
                            bloomCenter = oceanBloomCenter,
                            bloomBrush = oceanBloomBrush,
                            bloomR = oceanBloomR,
                            rayBrush = oceanRayBrush,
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
                            labelBrush = amberLabelBrush
                        )
                        MorganChatTheme.ESPRESSO_DARK -> drawStormInkArtwork(
                            compact = compactPreview,
                            cycle = cycle,
                            sunCenter = stormSunCenter,
                            glowBrush = stormGlowBrush,
                            glowR = stormGlowR,
                            path = scratchPath2
                        )
                        MorganChatTheme.OAT_LIGHT -> drawRicePaperArtwork(
                            compact = compactPreview,
                            cycle = cycle,
                            path = scratchPath
                        )
                        MorganChatTheme.NOTHING,
                        MorganChatTheme.NOTHING_LIGHT -> drawNothingOsArtwork(
                            compact = compactPreview,
                            cycle = cycle,
                            isLight = chatTheme == MorganChatTheme.NOTHING_LIGHT
                        )
                    }
                }
            }
    )
}

private fun DrawScope.drawGoldenValleyOverlay(
    cycle: Float,
    haloBrush: Brush,
    haloCenter: Offset,
    haloRadius: Float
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
            color = COLOR_GOLDEN_FIREFLY_GLOW.copy(alpha = 0.14f * twinkle),
            radius = coreR * 3.8f,
            center = Offset(x, y)
        )
        drawCircle(
            color = COLOR_GOLDEN_FIREFLY_CORE.copy(alpha = 0.30f + 0.45f * twinkle),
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
    ridge2: Path
) {
    val breath = 0.5f + 0.5f * sin(cycle * TWO_PI * 2f)
    drawCircle(
        brush = haloBrush,
        alpha = 0.78f + 0.22f * breath,
        center = orbCenter,
        radius = size.minDimension * 0.68f
    )
    drawCircle(
        color = COLOR_GOLDEN_ORB.copy(alpha = 0.52f + 0.18f * breath),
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
            color = COLOR_GOLDEN_STAR.copy(alpha = 0.25f + 0.5f * twinkle),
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
            color = COLOR_GOLDEN_MOTE.copy(alpha = 0.55f * alpha),
            radius = 2.2f,
            center = Offset(x, y)
        )
    }
    drawPath(ridge1, Color(0xFF0C2230).copy(alpha = 0.76f))
    drawPath(ridge2, Color(0xFF071520).copy(alpha = 0.90f))
}

private fun DrawScope.drawSakuraDuskArtwork(
    compact: Boolean,
    cycle: Float,
    moonCenter: Offset,
    moonBrush: Brush,
    moonHaloR: Float,
    horizonCenter: Offset,
    horizonBrush: Brush,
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
        color = COLOR_SAKURA_MOON.copy(alpha = (if (compact) 0.34f else 0.14f) + 0.05f * breath),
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
        color = COLOR_SAKURA_BRANCH.copy(alpha = if (compact) 0.80f else 0.46f),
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
            color = COLOR_SAKURA_BLOSSOM.copy(alpha = if (compact) 0.44f else 0.24f),
            radius = clusterR,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = COLOR_SAKURA_BLOSSOM_CORE.copy(alpha = if (compact) 0.50f else 0.28f),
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
            drawPath(path, COLOR_SAKURA_PETAL.copy(alpha = a))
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
            color = COLOR_SAKURA_STAR.copy(alpha = (if (compact) 0.45f else 0.30f) * twinkle),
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
        color = COLOR_MATCHA_SUN.copy(alpha = (if (compact) 0.42f else 0.24f) + 0.08f * breath),
        radius = size.minDimension * (if (compact) 0.12f else 0.095f),
        center = sunCenter
    )
    drawCircle(
        color = COLOR_MATCHA_LEAF.copy(alpha = if (compact) 0.18f else 0.09f),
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
    drawPath(path, COLOR_MATCHA_LEAF.copy(alpha = if (compact) 0.18f else 0.09f))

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
    drawPath(path, COLOR_MATCHA_LEAF.copy(alpha = if (compact) 0.14f else 0.075f))

    path.reset()
    path.moveTo(0f, size.height * (0.38f + 0.014f * sway))
    path.cubicTo(
        size.width * 0.32f, size.height * (0.30f - 0.018f * sway),
        size.width * 0.64f, size.height * (0.46f + 0.018f * sway),
        size.width, size.height * (0.40f - 0.012f * sway)
    )
    drawPath(
        path,
        color = COLOR_MATCHA_CONTOUR.copy(alpha = if (compact) 0.18f else 0.085f),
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
            color = COLOR_MATCHA_POLLEN.copy(alpha = 0.22f * env),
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
            color = COLOR_OCEAN_WAVE.copy(alpha = (if (compact) 0.22f else 0.105f) - waveIdx * 0.015f),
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
            color = COLOR_OCEAN_BUBBLE.copy(alpha = (if (compact) 0.30f else 0.18f) * fade),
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
    labelBrush: Brush
) {
    val breath = 0.5f + 0.5f * sin(cycle * TWO_PI * 2f)
    drawCircle(
        brush = lampBrush,
        alpha = 0.78f + 0.22f * breath,
        center = lampCenter,
        radius = lampR
    )
    drawCircle(
        color = COLOR_AMBER_LAMP.copy(alpha = (if (compact) 0.30f else 0.15f) + 0.06f * breath),
        radius = size.minDimension * (if (compact) 0.08f else 0.065f),
        center = lampCenter
    )
    val grooveCount = if (compact) 8 else 14
    for (i in 1..grooveCount) {
        val ratio = i.toFloat() / grooveCount
        val r = maxR * (0.28f + 0.72f * ratio)
        drawCircle(
            color = COLOR_AMBER_GROOVE.copy(alpha = (if (compact) 0.16f else 0.08f) * (1f - ratio * 0.42f)),
            radius = r,
            center = discCenter,
            style = STROKE_GROOVE
        )
    }
    rotate(degrees = cycle * 360f * 2f, pivot = discCenter) {
        val topLeft = Offset(discCenter.x - maxR, discCenter.y - maxR)
        val arcSize = Size(maxR * 2f, maxR * 2f)
        drawArc(
            color = COLOR_AMBER_SHEEN.copy(alpha = if (compact) 0.22f else 0.12f),
            startAngle = -26f,
            sweepAngle = 52f,
            useCenter = true,
            topLeft = topLeft,
            size = arcSize
        )
        drawArc(
            color = COLOR_AMBER_SHEEN.copy(alpha = if (compact) 0.16f else 0.09f),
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
            color = COLOR_AMBER_MOTE.copy(alpha = a),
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
        color = COLOR_STORM_ECLIPSE.copy(alpha = if (compact) 0.38f else 0.18f),
        radius = eclipseR,
        center = sunCenter,
        style = if (compact) STROKE_ECLIPSE_COMPACT else STROKE_ECLIPSE_FULL
    )
    drawArc(
        color = COLOR_STORM_CORONA.copy(alpha = if (compact) 0.58f else 0.32f),
        startAngle = cycle * 360f * 2f,
        sweepAngle = 78f,
        useCenter = false,
        topLeft = Offset(sunCenter.x - eclipseR, sunCenter.y - eclipseR),
        size = Size(eclipseR * 2f, eclipseR * 2f),
        style = if (compact) STROKE_CORONA_COMPACT else STROKE_CORONA_FULL
    )
    val streakColor = COLOR_STORM_RAIN.copy(alpha = if (compact) 0.12f else 0.06f)
    val count = if (compact) 8 else 16
    val len = size.height * 0.11f
    for (i in 0 until count) {
        val seed = (i * 0.37f) % 1f
        val progress = (seed + cycle * 6f) % 1f
        val y = -len + progress * (size.height + len * 2f)
        val x = size.width * ((i + 0.4f) / count) - progress * size.width * 0.05f
        drawLine(
            color = streakColor,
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
    drawPath(path, COLOR_STORM_WASH.copy(alpha = 0.58f))
}

private fun DrawScope.drawRicePaperArtwork(
    compact: Boolean,
    cycle: Float,
    path: Path
) {
    val breath = 0.5f + 0.5f * sin(cycle * TWO_PI * 2f)
    val sway = sin(cycle * TWO_PI * 2f)
    val sealCenter = Offset(
        size.width * (if (compact) 0.66f else 0.72f),
        size.height * (if (compact) 0.29f else 0.24f)
    )
    drawCircle(
        color = COLOR_RICE_SEAL.copy(alpha = (if (compact) 0.22f else 0.11f) + 0.05f * breath),
        radius = size.minDimension * (if (compact) 0.135f else 0.125f),
        center = sealCenter
    )
    drawCircle(
        color = COLOR_RICE_SEAL.copy(alpha = (if (compact) 0.28f else 0.14f) * (0.65f + 0.35f * breath)),
        radius = size.minDimension * ((if (compact) 0.195f else 0.18f) + 0.020f * breath),
        center = sealCenter,
        style = STROKE_THIN
    )
    val arcColor = COLOR_RICE_ARC.copy(alpha = if (compact) 0.18f else 0.085f)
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
        drawPath(path, color = arcColor, style = STROKE_TOPO)
    }
    val speck = COLOR_RICE_SPECK.copy(alpha = 0.095f)
    for (i in 0 until 12) {
        val angle = i * 2.3f
        val fx = (0.5f + 0.42f * cos(angle) + 0.015f * sin(cycle * TWO_PI + i)).coerceIn(0.05f, 0.95f)
        val fy = (0.5f + 0.42f * sin(angle * 1.4f) + 0.018f * sway * (if (i % 2 == 0) 1f else -1f)).coerceIn(0.05f, 0.95f)
        drawCircle(speck, radius = 1.7f, center = Offset(size.width * fx, size.height * fy))
    }
}

private fun DrawScope.drawNothingOsArtwork(
    compact: Boolean,
    cycle: Float,
    isLight: Boolean = false
) {
    val w = size.width
    val h = size.height
    val breath = 0.5f + 0.5f * sin(cycle * TWO_PI * 2f)
    val step = if (compact) 22f else 42f
    val dotR = if (compact) 1.35f else 1.75f
    val dotBase = if (isLight) Color(0xFFCFCFC7) else COLOR_NOTHING_DOT
    val dotLit = if (isLight) Color(0xFF8E8E86) else COLOR_NOTHING_DOT_LIT
    val arcInk = if (isLight) Color(0xFF0B0B0D) else Color.White
    val glyphCenter = Offset(
        w * (if (compact) 0.68f else 0.72f),
        h * (if (compact) 0.30f else 0.24f)
    )
    val ringR = size.minDimension * (if (compact) 0.20f else 0.16f)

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
                dotLit.copy(alpha = (if (isLight) 0.36f else 0.42f) * wave)
            } else {
                dotBase.copy(alpha = if ((row + col) % 7 == 0) 0.90f else 0.55f)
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
        color = arcInk.copy(alpha = if (compact) 0.22f else if (isLight) 0.14f else 0.13f),
        startAngle = -75f,
        sweepAngle = 120f,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = STROKE_NOTHING_RING
    )
    drawArc(
        color = arcInk.copy(alpha = if (compact) 0.16f else if (isLight) 0.10f else 0.09f),
        startAngle = 80f,
        sweepAngle = 155f,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = STROKE_NOTHING_RING
    )
    drawArc(
        color = arcInk.copy(alpha = (if (compact) 0.68f else 0.42f) * (0.65f + 0.35f * breath)),
        startAngle = cycle * 360f * 2f,
        sweepAngle = 52f,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = STROKE_NOTHING_ARC
    )

    // Signature pulsing Signal Red dot core
    drawCircle(
        color = COLOR_NOTHING_RED.copy(alpha = (if (compact) 0.30f else 0.20f) + 0.16f * breath),
        radius = ringR * (0.34f + 0.08f * breath),
        center = glyphCenter
    )
    drawCircle(
        color = COLOR_NOTHING_RED,
        radius = if (compact) 5.5f else 7.5f,
        center = glyphCenter
    )

    // Subtle secondary binary red pips drifting vertically along opposite column
    val pipX = w * 0.14f
    for (i in 0..2) {
        val t = (cycle * 2f + i * 0.33f) % 1f
        val py = h * (0.18f + t * 0.66f)
        val env = sin(t * PI_F).coerceIn(0f, 1f)
        drawCircle(
            color = if (i == 0) COLOR_NOTHING_RED.copy(alpha = 0.62f * env) else arcInk.copy(alpha = 0.28f * env),
            radius = if (compact) 2.2f else 2.8f,
            center = Offset(pipX, py)
        )
    }
}
