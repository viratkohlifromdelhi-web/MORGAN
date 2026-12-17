package com.example.ui.components

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.safeCutoutTopPadding
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

val HeaderBackdropDark = Color(0xFF0E0D0D)
val HeaderGlassSurfaceColor = Color(0xFF0E0D0D).copy(alpha = 0.72f)
val HeaderGlassBorderColor = Color.White.copy(alpha = 0.12f)
val HeaderTitleInk = Color(0xFFF5F0E6)
val HeaderSubtitleInk = Color(0xFFD6CEC2)

/**
 * Built-in procedural animated Compose Canvas header themes (zero static photo assets).
 */
enum class AnimatedHeaderTheme(
    val displayName: String,
    val subtitle: String,
    val accentColor: Color,
    val skyTop: Color,
    val skyMid: Color,
    val skyHorizon: Color
) {
    CRESCENT_NIGHT(
        displayName = "Crescent Peaks",
        subtitle = "Moonlit ridge & twinkling constellations",
        accentColor = Color(0xFFF3D18E),
        skyTop = Color(0xFF090B14),
        skyMid = Color(0xFF13192B),
        skyHorizon = Color(0xFF211B24)
    ),
    CRIMSON_ECLIPSE(
        displayName = "Crimson Eclipse",
        subtitle = "Solar corona & rising volcanic embers",
        accentColor = Color(0xFFE06D44),
        skyTop = Color(0xFF10080A),
        skyMid = Color(0xFF231013),
        skyHorizon = Color(0xFF331610)
    ),
    NORTHERN_AURORA(
        displayName = "Northern Aurora",
        subtitle = "Flowing polar ribbons & alpine mist",
        accentColor = Color(0xFF64E3A1),
        skyTop = Color(0xFF070D11),
        skyMid = Color(0xFF0D1B22),
        skyHorizon = Color(0xFF122320)
    ),
    TERRACOTTA_DUSK(
        displayName = "Terracotta Dusk",
        subtitle = "Champagne twilight & orbital horizon",
        accentColor = Color(0xFFE8A45C),
        skyTop = Color(0xFF120C0A),
        skyMid = Color(0xFF241611),
        skyHorizon = Color(0xFF361E14)
    )
}

/**
 * Unified header theme pool combining procedural animated Canvas themes and any custom photo
 * headers placed under `app/src/main/assets/headers/`.
 */
@Immutable
sealed interface HeaderEntry {
    val id: String
    val displayName: String
    val subtitle: String
    val accentColor: Color
    val particleTint: Color

    @Immutable
    data class CanvasTheme(
        val theme: AnimatedHeaderTheme
    ) : HeaderEntry {
        override val id: String get() = theme.name
        override val displayName: String get() = theme.displayName
        override val subtitle: String get() = theme.subtitle
        override val accentColor: Color get() = theme.accentColor
        override val particleTint: Color
            get() = when (theme) {
                AnimatedHeaderTheme.CRIMSON_ECLIPSE -> Color(0xFFFFA05C)
                AnimatedHeaderTheme.NORTHERN_AURORA -> Color(0xFF7AF2B8)
                AnimatedHeaderTheme.TERRACOTTA_DUSK -> Color(0xFFF3D18E)
                AnimatedHeaderTheme.CRESCENT_NIGHT -> Color(0xFFF5E6C8)
            }
    }

    @Immutable
    data class PhotoAsset(
        val fileName: String,
        val assetPath: String,
        val displayIndex: Int
    ) : HeaderEntry {
        override val id: String get() = "ASSET:$fileName"
        override val displayName: String
            get() = fileName.substringBeforeLast('.')
                .replace('_', ' ')
                .replace('-', ' ')
                .trim()
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
                .ifBlank { "Edition $displayIndex" }
        override val subtitle: String get() = "Living gallery · Ambient motion & particles"
        override val accentColor: Color get() = Color(0xFFF3D18E)
        override val particleTint: Color get() = Color(0xFFF6E7C8)
    }
}

private val HEADER_IMAGE_EXTENSIONS = setOf("jpeg", "jpg", "png", "webp")

fun computeNextLaunchHeaderIndex(lastIndex: Int, totalCount: Int): Int {
    if (totalCount <= 0) return 0
    return ((lastIndex + 1).mod(totalCount) + totalCount) % totalCount
}

/**
 * Process-scoped header theme coordinator backed by `morgan_header_prefs`.
 * Rotates automatically once per cold app start (`last_launch_animated_theme_index`) across
 * all procedural Canvas scenes and `assets/headers/` images with zero background timers, and syncs
 * live overrides across Home, World, Groups, and Profile.
 */
object SessionHeaderManager {
    private const val PREFS_NAME = "morgan_header_prefs"
    private const val KEY_LAST_LAUNCH_INDEX = "last_launch_animated_theme_index"
    private const val KEY_OVERRIDE = "header_theme_override"
    private const val VALUE_AUTO = "AUTO"

    @Volatile
    private var initialized = false
    private val initLock = Any()

    private val defaultEntries: List<HeaderEntry> =
        AnimatedHeaderTheme.entries.map { HeaderEntry.CanvasTheme(it) }

    private var sessionAutoEntry: HeaderEntry = defaultEntries.first()

    private val _availableEntries = MutableStateFlow<List<HeaderEntry>>(defaultEntries)
    val availableEntries: StateFlow<List<HeaderEntry>> = _availableEntries.asStateFlow()

    private val _selectedOverrideEntry = MutableStateFlow<HeaderEntry?>(null)
    val selectedOverrideEntry: StateFlow<HeaderEntry?> = _selectedOverrideEntry.asStateFlow()

    private val _activeEntry = MutableStateFlow<HeaderEntry>(defaultEntries.first())
    val activeEntry: StateFlow<HeaderEntry> = _activeEntry.asStateFlow()

    // Compatibility accessors kept for existing callers/helpers
    private val _selectedOverride = MutableStateFlow<AnimatedHeaderTheme?>(null)
    val selectedOverride: StateFlow<AnimatedHeaderTheme?> = _selectedOverride.asStateFlow()

    private val _activeTheme = MutableStateFlow(AnimatedHeaderTheme.CRESCENT_NIGHT)
    val activeTheme: StateFlow<AnimatedHeaderTheme> = _activeTheme.asStateFlow()

    private fun discoverUnifiedEntries(context: Context): List<HeaderEntry> {
        val assetFiles = runCatching {
            context.applicationContext.assets.list("headers")
                ?.asSequence()
                ?.filter { name ->
                    name.substringAfterLast('.', "").lowercase() in HEADER_IMAGE_EXTENSIONS
                }
                ?.sorted()
                ?.toList()
                .orEmpty()
        }.getOrDefault(emptyList())

        return buildList(defaultEntries.size + assetFiles.size) {
            addAll(defaultEntries)
            assetFiles.forEachIndexed { idx, fileName ->
                add(
                    HeaderEntry.PhotoAsset(
                        fileName = fileName,
                        assetPath = "file:///android_asset/headers/$fileName",
                        displayIndex = idx + 1
                    )
                )
            }
        }
    }

    private fun publishSelection(overrideEntry: HeaderEntry?) {
        val current = overrideEntry ?: sessionAutoEntry
        _selectedOverrideEntry.value = overrideEntry
        _activeEntry.value = current
        _selectedOverride.value = (overrideEntry as? HeaderEntry.CanvasTheme)?.theme
        _activeTheme.value = (current as? HeaderEntry.CanvasTheme)?.theme ?: AnimatedHeaderTheme.CRESCENT_NIGHT
    }

    fun ensureSessionInitialized(context: Context) {
        if (initialized) return
        synchronized(initLock) {
            if (initialized) return
            val entries = discoverUnifiedEntries(context)
            _availableEntries.value = entries

            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val lastIndex = sp.getInt(KEY_LAST_LAUNCH_INDEX, -1)
            val nextIndex = computeNextLaunchHeaderIndex(lastIndex, entries.size)
            sp.edit().putInt(KEY_LAST_LAUNCH_INDEX, nextIndex).apply()

            sessionAutoEntry = entries.getOrElse(nextIndex) { entries.first() }
            val rawOverride = sp.getString(KEY_OVERRIDE, VALUE_AUTO)
            val parsedOverride = rawOverride
                ?.takeIf { !it.equals(VALUE_AUTO, ignoreCase = true) }
                ?.let { savedId -> entries.firstOrNull { it.id == savedId } }

            publishSelection(parsedOverride)
            initialized = true
        }
    }

    fun setOverride(context: Context, entry: HeaderEntry?) {
        ensureSessionInitialized(context)
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        sp.edit().putString(KEY_OVERRIDE, entry?.id ?: VALUE_AUTO).apply()
        publishSelection(entry)
    }

    fun setThemeOverride(context: Context, overrideTheme: AnimatedHeaderTheme?) {
        setOverride(context, overrideTheme?.let { HeaderEntry.CanvasTheme(it) })
    }

    fun cycleThemeInteractive(context: Context): HeaderEntry {
        ensureSessionInitialized(context)
        val entries = _availableEntries.value.ifEmpty { defaultEntries }
        val currentIdx = entries.indexOfFirst { it.id == _activeEntry.value.id }.coerceAtLeast(0)
        val next = entries[(currentIdx + 1) % entries.size]
        if (_selectedOverrideEntry.value != null) {
            setOverride(context, next)
        } else {
            sessionAutoEntry = next
            publishSelection(null)
        }
        return next
    }
}

private data class StarSpec(
    val xFrac: Float,
    val yFrac: Float,
    val radiusDp: Float,
    val phaseOffset: Float
)

private data class ParticleSpec(
    val xFrac: Float,
    val yOffset: Float,
    val speed: Float,
    val radiusDp: Float,
    val swayAmpDp: Float,
    val phase: Float
)

private class HeaderTapBurst(
    val id: Long,
    val origin: Offset,
    val createdAtNanos: Long,
    val color: Color,
    val angles: FloatArray,
    val speeds: FloatArray,
    val radii: FloatArray
)

private val HEADER_STARS = listOf(
    StarSpec(0.08f, 0.24f, 1.3f, 0.2f),
    StarSpec(0.15f, 0.42f, 1.0f, 1.4f),
    StarSpec(0.22f, 0.19f, 1.6f, 2.1f),
    StarSpec(0.31f, 0.34f, 1.1f, 3.3f),
    StarSpec(0.39f, 0.18f, 1.4f, 4.2f),
    StarSpec(0.46f, 0.38f, 1.0f, 5.0f),
    StarSpec(0.52f, 0.22f, 1.5f, 0.8f),
    StarSpec(0.58f, 0.44f, 1.1f, 2.7f),
    StarSpec(0.71f, 0.16f, 1.4f, 3.9f),
    StarSpec(0.79f, 0.28f, 1.2f, 1.9f),
    StarSpec(0.86f, 0.20f, 1.7f, 4.7f),
    StarSpec(0.92f, 0.38f, 1.1f, 0.5f),
    StarSpec(0.27f, 0.52f, 0.9f, 2.4f),
    StarSpec(0.49f, 0.55f, 1.0f, 3.1f),
    StarSpec(0.83f, 0.51f, 1.2f, 5.4f),
    StarSpec(0.12f, 0.62f, 0.9f, 1.1f),
    StarSpec(0.67f, 0.48f, 1.0f, 4.5f),
    StarSpec(0.95f, 0.24f, 1.3f, 2.9f)
)

private val CONSTELLATION_EDGES = listOf(
    0 to 2,
    2 to 3,
    3 to 4,
    4 to 6,
    8 to 10,
    10 to 11
)

private val AMBIENT_PARTICLES = List(20) { idx ->
    ParticleSpec(
        xFrac = ((idx * 37 + 13) % 97) / 100f + 0.015f,
        yOffset = ((idx * 29 + 7) % 100) / 100f,
        speed = 0.7f + (idx % 5) * 0.22f,
        radiusDp = 1.1f + (idx % 3) * 0.55f,
        swayAmpDp = 4f + (idx % 4) * 2.5f,
        phase = idx * 0.78f
    )
}

private const val TAP_BURST_DURATION_NS = 450_000_000L

/**
 * Shared living header backdrop across Home, World, Groups, and Profile:
 * - Rotates once per cold app open via [SessionHeaderManager] across all procedural Canvas themes
 *   and custom `assets/headers/` images (zero 3-hour timers)
 * - Continuous ambient animation across BOTH Canvas scenes (stars, aurora, corona, particles)
 *   and custom header images (14s Ken Burns scale 1.02x..1.08x + ±8dp drift + 20 floating particles)
 * - 2.5D tab-switch parallax (0.6x backdrop vs 1.2x particles), 450ms shimmer sweep, and gentle
 *   tab-switch particle burst
 * - Touch-interactive: drag parallax with spring-back, 450ms tap ripple + haptic burst, and
 *   600ms double-tap Crossfade theme cycling
 */
@Composable
fun TabHeaderArtwork(
    tabOffset: Int,
    bottomFadeColor: Color,
    selectedTabIndex: Int = tabOffset,
    height: Dp = 215.dp,
    extraFadeTail: Dp = 0.dp,
    isDarkSurface: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    remember(context) {
        SessionHeaderManager.ensureSessionInitialized(context)
        true
    }
    val activeEntry by SessionHeaderManager.activeEntry.collectAsStateWithLifecycle()

    // Continuous ambient animation drivers
    val infiniteTransition = rememberInfiniteTransition(label = "header_ambient_motion")
    val twinklePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5_200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "header_twinkle_phase"
    )
    val driftPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "header_drift_phase"
    )
    val coronaPulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3_400, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "header_corona_pulse"
    )
    // Slow Ken Burns breathing & horizontal/vertical drift (14s cycle) for living header photos
    val kenBurnsScale by infiniteTransition.animateFloat(
        initialValue = 1.02f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14_000, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "header_ken_burns_scale"
    )
    val kenBurnsDrift by infiniteTransition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14_000, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "header_ken_burns_drift"
    )

    // 2.5D Tab-switch parallax & 450ms diagonal shimmer sweep
    val animatedTabIndex by animateFloatAsState(
        targetValue = selectedTabIndex.toFloat(),
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 220f),
        label = "header_tab_parallax"
    )
    val shimmerSweep = remember { Animatable(1.5f) }
    var lastObservedTab by remember { mutableIntStateOf(selectedTabIndex) }

    // Touch drag parallax offset (rubber-banded and sprung back to rest on release)
    val dragX = remember { Animatable(0f) }
    val dragY = remember { Animatable(0f) }
    val maxDragXPx = with(density) { 28.dp.toPx() }
    val maxDragYPx = with(density) { 12.dp.toPx() }

    // Interactive tap & tab-switch ripple/burst particles + transient double-tap pill
    val activeBursts = remember { mutableStateListOf<HeaderTapBurst>() }
    var burstClockNanos by remember { mutableLongStateOf(0L) }
    var burstSeq by remember { mutableLongStateOf(0L) }
    var headerPixelSize by remember { mutableStateOf(IntSize.Zero) }
    var transientPillEntry by remember { mutableStateOf<HeaderEntry?>(null) }
    var transientPillTrigger by remember { mutableLongStateOf(0L) }

    LaunchedEffect(selectedTabIndex) {
        if (selectedTabIndex != lastObservedTab) {
            val movingForward = selectedTabIndex > lastObservedTab
            lastObservedTab = selectedTabIndex
            if (headerPixelSize.width > 0 && headerPixelSize.height > 0) {
                val id = ++burstSeq
                val count = 7
                val origin = Offset(
                    x = headerPixelSize.width * if (movingForward) 0.72f else 0.28f,
                    y = headerPixelSize.height * 0.42f
                )
                activeBursts.add(
                    HeaderTapBurst(
                        id = id,
                        origin = origin,
                        createdAtNanos = System.nanoTime(),
                        color = activeEntry.accentColor,
                        angles = FloatArray(count) { idx ->
                            ((idx.toFloat() / count) * 2f * PI.toFloat()) + 0.3f
                        },
                        speeds = FloatArray(count) { idx -> 24f + (idx * 7f) },
                        radii = FloatArray(count) { idx -> 1.2f + (idx % 2) * 0.5f }
                    )
                )
            }
            shimmerSweep.snapTo(-0.35f)
            shimmerSweep.animateTo(
                targetValue = 1.45f,
                animationSpec = tween(durationMillis = 450, easing = EaseInOutSine)
            )
        }
    }

    LaunchedEffect(activeBursts.size) {
        if (activeBursts.isEmpty()) return@LaunchedEffect
        while (activeBursts.isNotEmpty()) {
            val now = withFrameNanos { it }
            burstClockNanos = now
            activeBursts.removeAll { now - it.createdAtNanos > TAP_BURST_DURATION_NS }
        }
    }

    LaunchedEffect(transientPillTrigger) {
        if (transientPillTrigger == 0L) return@LaunchedEffect
        delay(1_600L)
        transientPillEntry = null
    }

    val rawSafeTop = safeCutoutTopPadding(extraTop = 0.dp)
    val safeTopPx = with(density) { rawSafeTop.toPx() }
    val totalHeight = rawSafeTop + height + extraFadeTail
    val doubleTapDistPx = with(density) { 44.dp.toPx() }

    var lastTapMs by remember { mutableLongStateOf(0L) }
    var lastTapPos by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight)
            .clipToBounds()
            .onSizeChanged { headerPixelSize = it }
            .background(if (isDarkSurface) HeaderBackdropDark else bottomFadeColor)
            .pointerInput(maxDragXPx, maxDragYPx) {
                detectDragGestures(
                    onDragStart = { },
                    onDragEnd = {
                        scope.launch {
                            dragX.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 240f))
                        }
                        scope.launch {
                            dragY.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 240f))
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            dragX.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 240f))
                        }
                        scope.launch {
                            dragY.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 240f))
                        }
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val targetX = (dragX.value + dragAmount.x * 0.52f).coerceIn(-maxDragXPx, maxDragXPx)
                        val targetY = (dragY.value + dragAmount.y * 0.45f).coerceIn(-maxDragYPx, maxDragYPx)
                        scope.launch { dragX.snapTo(targetX) }
                        scope.launch { dragY.snapTo(targetY) }
                    }
                )
            }
            .pointerInput(doubleTapDistPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val up = waitForUpOrCancellation()
                    if (up != null && !up.isConsumed) {
                        val moveDist = (up.position - down.position).getDistance()
                        if (moveDist <= viewConfiguration.touchSlop * 1.6f) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val origin = up.position
                            val id = ++burstSeq
                            val count = 9
                            val angles = FloatArray(count) { idx ->
                                ((idx.toFloat() / count) * 2f * PI.toFloat()) + ((id % 7) * 0.14f)
                            }
                            val speeds = FloatArray(count) { idx ->
                                36f + ((idx * 19 + id.toInt()) % 28)
                            }
                            val radii = FloatArray(count) { idx ->
                                1.6f + (idx % 3) * 0.7f
                            }
                            activeBursts.add(
                                HeaderTapBurst(
                                    id = id,
                                    origin = origin,
                                    createdAtNanos = System.nanoTime(),
                                    color = activeEntry.accentColor,
                                    angles = angles,
                                    speeds = speeds,
                                    radii = radii
                                )
                            )

                            val nowMs = System.currentTimeMillis()
                            val isDoubleTap = nowMs - lastTapMs <= 340L &&
                                (origin - lastTapPos).getDistance() <= doubleTapDistPx
                            if (isDoubleTap) {
                                lastTapMs = 0L
                                val next = SessionHeaderManager.cycleThemeInteractive(context)
                                transientPillEntry = next
                                transientPillTrigger++
                            } else {
                                lastTapMs = nowMs
                                lastTapPos = origin
                            }
                        }
                    }
                }
            }
    ) {
        Crossfade(
            targetState = activeEntry,
            animationSpec = tween(durationMillis = 600, easing = EaseInOutSine),
            label = "header_theme_crossfade",
            modifier = Modifier.fillMaxSize()
        ) { entry ->
            Box(modifier = Modifier.fillMaxSize()) {
                when (entry) {
                    is HeaderEntry.PhotoAsset -> {
                        val photoRequest = remember(entry.assetPath) {
                            ImageRequest.Builder(context)
                                .data(entry.assetPath)
                                .crossfade(false)
                                .build()
                        }
                        val tabParallaxXPx = with(density) {
                            (animatedTabIndex - 1.5f) * (-16.dp.toPx()) * 0.6f
                        }
                        val maxDriftXPx = with(density) { 8.dp.toPx() }
                        val maxDriftYPx = with(density) { 5.dp.toPx() }
                        AsyncImage(
                            model = photoRequest,
                            contentDescription = "Header backdrop: ${entry.displayName}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = kenBurnsScale
                                    scaleY = kenBurnsScale
                                    translationX = tabParallaxXPx + (dragX.value * 0.6f) + (kenBurnsDrift * maxDriftXPx)
                                    translationY = (dragY.value * 0.45f) + (kenBurnsDrift * maxDriftYPx * 0.5f)
                                }
                        )
                        // Living overlay Canvas for photo slots: 20 particles (1.2x parallax), shimmer & tap bursts
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val tabParallaxPx = (animatedTabIndex - 1.5f) * (-16.dp.toPx())
                            val particleParallaxX = tabParallaxPx * 1.2f + dragX.value * 1.15f
                            val particleParallaxY = dragY.value * 0.85f

                            val sweep = shimmerSweep.value
                            if (sweep in -0.4f..1.4f) {
                                val beamX = size.width * sweep
                                drawRect(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            entry.accentColor.copy(alpha = 0.16f),
                                            Color.White.copy(alpha = 0.10f),
                                            Color.Transparent
                                        ),
                                        start = Offset(beamX - size.width * 0.25f, 0f),
                                        end = Offset(beamX + size.width * 0.25f, size.height)
                                    )
                                )
                            }

                            drawFloatingParticles(
                                tint = entry.particleTint,
                                driftPhase = driftPhase,
                                parallaxX = particleParallaxX,
                                parallaxY = particleParallaxY
                            )

                            if (activeBursts.isNotEmpty() && burstClockNanos > 0L) {
                                drawTapBursts(
                                    bursts = activeBursts,
                                    nowNanos = burstClockNanos
                                )
                            }
                        }
                    }

                    is HeaderEntry.CanvasTheme -> {
                        val theme = entry.theme
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val tabParallaxPx = (animatedTabIndex - 1.5f) * (-16.dp.toPx())
                            val bgParallaxX = tabParallaxPx * 0.6f + dragX.value * 0.72f
                            val bgParallaxY = dragY.value * 0.72f
                            val particleParallaxX = tabParallaxPx * 1.2f + dragX.value * 1.15f
                            val particleParallaxY = dragY.value * 0.90f
                            val usableH = (size.height - safeTopPx).coerceAtLeast(120.dp.toPx())
                            val focalY = (safeTopPx + usableH * 0.42f).coerceIn(
                                minimumValue = safeTopPx + 36.dp.toPx(),
                                maximumValue = (size.height - 44.dp.toPx()).coerceAtLeast(safeTopPx + 38.dp.toPx())
                            )

                            // Layer 0: Atmospheric Sky Gradient
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0.0f to theme.skyTop,
                                    0.52f to theme.skyMid,
                                    1.0f to theme.skyHorizon
                                )
                            )

                            // Tab-switch 450ms diagonal light sweep
                            val sweep = shimmerSweep.value
                            if (sweep in -0.4f..1.4f) {
                                val beamX = size.width * sweep
                                drawRect(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            theme.accentColor.copy(alpha = 0.14f),
                                            Color.White.copy(alpha = 0.08f),
                                            Color.Transparent
                                        ),
                                        start = Offset(beamX - size.width * 0.25f, 0f),
                                        end = Offset(beamX + size.width * 0.25f, size.height)
                                    )
                                )
                            }

                            // Layer 1: Stars & Subtle Constellations (0.35x relative background parallax)
                            drawStarfieldLayer(
                                theme = theme,
                                twinklePhase = twinklePhase,
                                offsetX = bgParallaxX * 0.55f,
                                offsetY = bgParallaxY * 0.40f,
                                safeTopPx = safeTopPx
                            )

                            // Layer 2: Curated Theme Celestial / Atmospheric Art (0.6x background parallax)
                            val focalCenter = Offset(
                                x = size.width * 0.56f + bgParallaxX,
                                y = focalY + bgParallaxY * 0.65f
                            )
                            when (theme) {
                                AnimatedHeaderTheme.CRESCENT_NIGHT -> drawCrescentNightLayer(
                                    center = focalCenter,
                                    coronaPulse = coronaPulse,
                                    driftPhase = driftPhase
                                )
                                AnimatedHeaderTheme.CRIMSON_ECLIPSE -> drawCrimsonEclipseLayer(
                                    center = focalCenter,
                                    coronaPulse = coronaPulse,
                                    driftPhase = driftPhase
                                )
                                AnimatedHeaderTheme.NORTHERN_AURORA -> drawNorthernAuroraLayer(
                                    focalCenter = focalCenter,
                                    driftPhase = driftPhase,
                                    coronaPulse = coronaPulse,
                                    safeTopPx = safeTopPx
                                )
                                AnimatedHeaderTheme.TERRACOTTA_DUSK -> drawTerracottaDuskLayer(
                                    center = focalCenter,
                                    coronaPulse = coronaPulse,
                                    driftPhase = driftPhase
                                )
                            }

                            // Layer 3: Multi-Layer Mountain Ridges & Drifting Mist
                            drawMountainLayers(
                                theme = theme,
                                parallaxX = tabParallaxPx * 0.85f + dragX.value,
                                parallaxY = dragY.value,
                                driftPhase = driftPhase
                            )

                            // Layer 4: 20 Drifting Stardust / Embers (1.2x tab-switch parallax depth)
                            drawFloatingParticles(
                                tint = entry.particleTint,
                                driftPhase = driftPhase,
                                parallaxX = particleParallaxX,
                                parallaxY = particleParallaxY
                            )

                            // Layer 4b: Interactive Tap Ripples & Tab-Switch Particle Bursts
                            if (activeBursts.isNotEmpty() && burstClockNanos > 0L) {
                                drawTapBursts(
                                    bursts = activeBursts,
                                    nowNanos = burstClockNanos
                                )
                            }
                        }
                    }
                }
            }
        }

        // Layer 5: Scrims & Borderless Multi-Stop Feather into Canvas
        val scrimBase = if (isDarkSurface) HeaderBackdropDark else bottomFadeColor
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to scrimBase.copy(alpha = if (isDarkSurface) 0.68f else 0.72f),
                        0.32f to scrimBase.copy(alpha = if (isDarkSurface) 0.22f else 0.34f),
                        0.62f to Color.Transparent
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to scrimBase.copy(alpha = if (isDarkSurface) 0.64f else 0.80f),
                        0.42f to scrimBase.copy(alpha = if (isDarkSurface) 0.24f else 0.38f),
                        0.80f to Color.Transparent
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.55f to Color.Transparent,
                        0.78f to bottomFadeColor.copy(alpha = 0.65f),
                        1.0f to bottomFadeColor
                    )
                )
        )

        // Brief transient theme badge on double-tap cycle (non-blocking)
        AnimatedVisibility(
            visible = transientPillEntry != null,
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.92f),
            exit = fadeOut(tween(240)) + scaleOut(targetScale = 0.94f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .safeCutoutTopPadding(extraTop = 6.dp)
        ) {
            val shown = transientPillEntry ?: activeEntry
            Surface(
                shape = CircleShape,
                color = Color(0xFF0E0D0D).copy(alpha = 0.84f),
                border = BorderStroke(1.dp, shown.accentColor.copy(alpha = 0.48f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(shown.accentColor)
                    )
                    Text(
                        text = "Theme switched · ${shown.displayName}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp
                        ),
                        color = HeaderTitleInk,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawStarfieldLayer(
    theme: AnimatedHeaderTheme,
    twinklePhase: Float,
    offsetX: Float,
    offsetY: Float,
    safeTopPx: Float
) {
    val usableTop = safeTopPx * 0.35f
    val usableHeight = (size.height * 0.72f - usableTop).coerceAtLeast(36f)
    val starTint = when (theme) {
        AnimatedHeaderTheme.CRIMSON_ECLIPSE -> Color(0xFFFFD8C2)
        AnimatedHeaderTheme.NORTHERN_AURORA -> Color(0xFFD8FFF0)
        AnimatedHeaderTheme.TERRACOTTA_DUSK -> Color(0xFFFFE5C4)
        AnimatedHeaderTheme.CRESCENT_NIGHT -> Color(0xFFF6EFE0)
    }

    if (theme == AnimatedHeaderTheme.CRESCENT_NIGHT || theme == AnimatedHeaderTheme.NORTHERN_AURORA) {
        val lineAlpha = if (theme == AnimatedHeaderTheme.CRESCENT_NIGHT) 0.13f else 0.09f
        CONSTELLATION_EDGES.forEach { (a, b) ->
            val sa = HEADER_STARS[a]
            val sb = HEADER_STARS[b]
            drawLine(
                color = starTint.copy(alpha = lineAlpha),
                start = Offset(sa.xFrac * size.width + offsetX, usableTop + sa.yFrac * usableHeight + offsetY),
                end = Offset(sb.xFrac * size.width + offsetX, usableTop + sb.yFrac * usableHeight + offsetY),
                strokeWidth = 0.8.dp.toPx()
            )
        }
    }

    HEADER_STARS.forEach { star ->
        val wave = 0.5f + 0.5f * sin(twinklePhase + star.phaseOffset)
        val alpha = 0.22f + 0.68f * wave
        val radius = star.radiusDp.dp.toPx() * (0.82f + 0.34f * wave)
        val cx = star.xFrac * size.width + offsetX
        val cy = usableTop + star.yFrac * usableHeight + offsetY
        drawCircle(
            color = starTint.copy(alpha = alpha),
            radius = radius,
            center = Offset(cx, cy)
        )
    }
}

private fun DrawScope.drawCrescentNightLayer(
    center: Offset,
    coronaPulse: Float,
    driftPhase: Float
) {
    val moonRadius = 17.5.dp.toPx()
    val haloRadius = moonRadius * (2.6f + 0.32f * coronaPulse)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFF3D18E).copy(alpha = 0.24f + 0.08f * coronaPulse),
                Color(0xFF7B8EC8).copy(alpha = 0.10f),
                Color.Transparent
            ),
            center = center,
            radius = haloRadius
        ),
        radius = haloRadius,
        center = center
    )

    val outerPath = Path().apply {
        addOval(
            androidx.compose.ui.geometry.Rect(
                left = center.x - moonRadius,
                top = center.y - moonRadius,
                right = center.x + moonRadius,
                bottom = center.y + moonRadius
            )
        )
    }
    val cutoutCenter = Offset(
        x = center.x + moonRadius * 0.44f,
        y = center.y - moonRadius * 0.24f
    )
    val cutoutRadius = moonRadius * 0.88f
    val cutoutPath = Path().apply {
        addOval(
            androidx.compose.ui.geometry.Rect(
                left = cutoutCenter.x - cutoutRadius,
                top = cutoutCenter.y - cutoutRadius,
                right = cutoutCenter.x + cutoutRadius,
                bottom = cutoutCenter.y + cutoutRadius
            )
        )
    }
    val crescentPath = Path().apply {
        op(outerPath, cutoutPath, PathOperation.Difference)
    }
    drawPath(
        path = crescentPath,
        brush = Brush.linearGradient(
            colors = listOf(
                Color(0xFFFFF8E6),
                Color(0xFFF3D18E)
            ),
            start = Offset(center.x - moonRadius, center.y - moonRadius),
            end = Offset(center.x + moonRadius, center.y + moonRadius)
        )
    )

    // Subtle drifting mist ring near horizon
    val mistShift = sin(driftPhase * 2f * PI.toFloat()) * 16.dp.toPx()
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFF9FB4E8).copy(alpha = 0.10f),
                Color.Transparent
            ),
            center = Offset(center.x + mistShift, center.y + 38.dp.toPx()),
            radius = 90.dp.toPx()
        ),
        topLeft = Offset(center.x - 90.dp.toPx() + mistShift, center.y + 18.dp.toPx()),
        size = Size(180.dp.toPx(), 42.dp.toPx())
    )
}

private fun DrawScope.drawCrimsonEclipseLayer(
    center: Offset,
    coronaPulse: Float,
    driftPhase: Float
) {
    val discRadius = 16.dp.toPx()
    val coronaRadius = discRadius * (3.1f + 0.45f * coronaPulse)

    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFFFB26B).copy(alpha = 0.42f + 0.12f * coronaPulse),
                Color(0xFFE05232).copy(alpha = 0.24f),
                Color(0xFF6E1818).copy(alpha = 0.10f),
                Color.Transparent
            ),
            center = center,
            radius = coronaRadius
        ),
        radius = coronaRadius,
        center = center
    )

    // Rotating subtle solar flare rays
    val baseAngle = driftPhase * 2f * PI.toFloat()
    for (i in 0 until 8) {
        val angle = baseAngle + (i * PI.toFloat() / 4f)
        val start = Offset(
            center.x + cos(angle) * (discRadius * 1.05f),
            center.y + sin(angle) * (discRadius * 1.05f)
        )
        val end = Offset(
            center.x + cos(angle) * (discRadius * (1.75f + 0.25f * coronaPulse)),
            center.y + sin(angle) * (discRadius * (1.75f + 0.25f * coronaPulse))
        )
        drawLine(
            color = Color(0xFFFFC580).copy(alpha = 0.28f),
            start = start,
            end = end,
            strokeWidth = 1.4.dp.toPx(),
            cap = StrokeCap.Round
        )
    }

    // Fiery rim ring
    drawCircle(
        color = Color(0xFFFFD8A8).copy(alpha = 0.88f),
        radius = discRadius + 1.8.dp.toPx(),
        center = center,
        style = Stroke(width = 2.6.dp.toPx())
    )

    // Dark obsidian eclipse disc
    drawCircle(
        color = Color(0xFF10080A),
        radius = discRadius,
        center = center
    )
}

private fun DrawScope.drawNorthernAuroraLayer(
    focalCenter: Offset,
    driftPhase: Float,
    coronaPulse: Float,
    safeTopPx: Float
) {
    val angleShift = driftPhase * 2f * PI.toFloat()
    val bandConfigs = listOf(
        Triple(0.24f, Color(0xFF5CE6A0), 0.28f + 0.08f * coronaPulse),
        Triple(0.36f, Color(0xFF2EB8AC), 0.22f + 0.07f * coronaPulse),
        Triple(0.47f, Color(0xFFE8C476), 0.14f + 0.05f * coronaPulse)
    )

    val margin = 40.dp.toPx()
    bandConfigs.forEachIndexed { idx, (yFrac, tint, alpha) ->
        val baseY = safeTopPx * 0.4f + size.height * yFrac
        val amplitude = (10f + idx * 4f).dp.toPx()
        val heightBand = (32f + idx * 6f).dp.toPx()
        val path = Path()
        val steps = 16
        for (s in 0..steps) {
            val t = s.toFloat() / steps
            val x = -margin + (size.width + margin * 2f) * t
            val y = baseY + sin(t * 2.2f * PI.toFloat() + angleShift + idx * 1.1f) * amplitude
            if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        for (s in steps downTo 0) {
            val t = s.toFloat() / steps
            val x = -margin + (size.width + margin * 2f) * t
            val y = baseY + heightBand + sin(t * 2.0f * PI.toFloat() + angleShift + idx * 1.5f) * (amplitude * 0.6f)
            path.lineTo(x, y)
        }
        path.close()

        drawPath(
            path = path,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    tint.copy(alpha = alpha),
                    tint.copy(alpha = alpha * 0.45f),
                    Color.Transparent
                ),
                startY = baseY - amplitude,
                endY = baseY + heightBand + amplitude
            )
        )
    }

    // Subtle polar moon shimmer behind the aurora curtain
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFB8FFE0).copy(alpha = 0.20f + 0.06f * coronaPulse),
                Color.Transparent
            ),
            center = focalCenter,
            radius = 38.dp.toPx()
        ),
        radius = 38.dp.toPx(),
        center = focalCenter
    )
}

private fun DrawScope.drawTerracottaDuskLayer(
    center: Offset,
    coronaPulse: Float,
    driftPhase: Float
) {
    val sunRadius = 17.dp.toPx()
    val haloRadius = sunRadius * (3.0f + 0.36f * coronaPulse)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFFFD8A3).copy(alpha = 0.34f + 0.10f * coronaPulse),
                Color(0xFFE06D44).copy(alpha = 0.22f),
                Color.Transparent
            ),
            center = center,
            radius = haloRadius
        ),
        radius = haloRadius,
        center = center
    )

    // Delicate orbital ring arc around the dusk sun
    val ringR = sunRadius * 1.65f
    val arcStart = driftPhase * 360f
    drawArc(
        color = Color(0xFFF3D18E).copy(alpha = 0.32f),
        startAngle = arcStart,
        sweepAngle = 210f,
        useCenter = false,
        topLeft = Offset(center.x - ringR, center.y - ringR * 0.56f),
        size = Size(ringR * 2f, ringR * 1.12f),
        style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
    )

    drawCircle(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFFFFE6BE),
                Color(0xFFE06D44)
            ),
            startY = center.y - sunRadius,
            endY = center.y + sunRadius
        ),
        radius = sunRadius,
        center = center
    )
}

private fun DrawScope.drawMountainLayers(
    theme: AnimatedHeaderTheme,
    parallaxX: Float,
    parallaxY: Float,
    driftPhase: Float
) {
    val w = size.width
    val h = size.height
    val overscan = 44.dp.toPx()

    val farColor = when (theme) {
        AnimatedHeaderTheme.CRESCENT_NIGHT -> Color(0xFF151929)
        AnimatedHeaderTheme.CRIMSON_ECLIPSE -> Color(0xFF281214)
        AnimatedHeaderTheme.NORTHERN_AURORA -> Color(0xFF102124)
        AnimatedHeaderTheme.TERRACOTTA_DUSK -> Color(0xFF2B1812)
    }
    val nearColor = Color(0xFF0C0B0B)

    // Far ridge (0.70x parallax)
    val farShiftX = parallaxX * 0.70f
    val farShiftY = parallaxY * 0.35f
    val farPath = Path().apply {
        moveTo(-overscan + farShiftX, h + 6f)
        lineTo(-overscan + farShiftX, h * 0.78f + farShiftY)
        lineTo(w * 0.14f + farShiftX, h * 0.64f + farShiftY)
        lineTo(w * 0.32f + farShiftX, h * 0.74f + farShiftY)
        lineTo(w * 0.52f + farShiftX, h * 0.58f + farShiftY)
        lineTo(w * 0.72f + farShiftX, h * 0.71f + farShiftY)
        lineTo(w * 0.89f + farShiftX, h * 0.60f + farShiftY)
        lineTo(w + overscan + farShiftX, h * 0.73f + farShiftY)
        lineTo(w + overscan + farShiftX, h + 6f)
        close()
    }
    drawPath(path = farPath, color = farColor.copy(alpha = 0.88f))

    // Drifting mist ribbon nestled between ridges
    val mistShift = sin(driftPhase * 2f * PI.toFloat()) * 18.dp.toPx()
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                theme.accentColor.copy(alpha = 0.08f),
                Color.Transparent
            ),
            startY = h * 0.62f,
            endY = h * 0.90f
        ),
        topLeft = Offset(-overscan + mistShift, h * 0.62f),
        size = Size(w + overscan * 2f, h * 0.28f)
    )

    // Foreground ridge (0.98x parallax)
    val nearShiftX = parallaxX * 0.98f
    val nearShiftY = parallaxY * 0.55f
    val nearPath = Path().apply {
        moveTo(-overscan + nearShiftX, h + 6f)
        lineTo(-overscan + nearShiftX, h * 0.86f + nearShiftY)
        lineTo(w * 0.18f + nearShiftX, h * 0.75f + nearShiftY)
        lineTo(w * 0.39f + nearShiftX, h * 0.83f + nearShiftY)
        lineTo(w * 0.62f + nearShiftX, h * 0.72f + nearShiftY)
        lineTo(w * 0.84f + nearShiftX, h * 0.81f + nearShiftY)
        lineTo(w + overscan + nearShiftX, h * 0.74f + nearShiftY)
        lineTo(w + overscan + nearShiftX, h + 6f)
        close()
    }
    drawPath(path = nearPath, color = nearColor.copy(alpha = 0.92f))
}

private fun DrawScope.drawFloatingParticles(
    tint: Color,
    driftPhase: Float,
    parallaxX: Float,
    parallaxY: Float
) {
    AMBIENT_PARTICLES.forEach { p ->
        val progress = (p.yOffset + driftPhase * p.speed) % 1f
        val y = size.height * (1f - progress) + parallaxY
        val sway = sin((driftPhase * 2f * PI.toFloat()) + p.phase) * p.swayAmpDp.dp.toPx()
        val x = p.xFrac * size.width + sway + parallaxX
        val edgeFade = sin(progress * PI.toFloat()).coerceIn(0f, 1f)
        drawCircle(
            color = tint.copy(alpha = 0.45f * edgeFade),
            radius = p.radiusDp.dp.toPx(),
            center = Offset(x, y)
        )
    }
}

private fun DrawScope.drawTapBursts(
    bursts: List<HeaderTapBurst>,
    nowNanos: Long
) {
    bursts.forEach { burst ->
        val elapsed = (nowNanos - burst.createdAtNanos).coerceAtLeast(0L)
        val t = (elapsed.toFloat() / TAP_BURST_DURATION_NS.toFloat()).coerceIn(0f, 1f)
        val eased = 1f - (1f - t) * (1f - t)
        val fade = (1f - t).coerceIn(0f, 1f)

        // Expanding luminous ripple ring
        val ringRadius = (10f + 50f * eased).dp.toPx()
        drawCircle(
            color = burst.color.copy(alpha = 0.65f * fade),
            radius = ringRadius,
            center = burst.origin,
            style = Stroke(width = (2.0f * fade + 0.5f).dp.toPx())
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.35f * fade),
            radius = ringRadius * 0.65f,
            center = burst.origin,
            style = Stroke(width = 1.dp.toPx())
        )

        // Radiating sparkling starlight / ember particles
        for (i in burst.angles.indices) {
            val dist = burst.speeds[i].dp.toPx() * eased
            val px = burst.origin.x + cos(burst.angles[i]) * dist
            val py = burst.origin.y + sin(burst.angles[i]) * dist
            drawCircle(
                color = if (i % 2 == 0) burst.color.copy(alpha = 0.90f * fade) else Color.White.copy(alpha = 0.80f * fade),
                radius = (burst.radii[i] * (0.45f + 0.65f * fade)).dp.toPx(),
                center = Offset(px, py)
            )
        }
    }
}

/**
 * Translucent dark glass circular header button (`#0E0D0D @ 72%`, `1.dp` `White @ 12%` border)
 * with preserved 48.dp minimum accessibility hit area.
 */
@Composable
fun TabHeaderGlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    accentFill: Color? = null,
    content: @Composable () -> Unit
) {
    val bg = accentFill ?: HeaderGlassSurfaceColor
    val border = if (highlighted) {
        Color.White.copy(alpha = 0.28f)
    } else {
        HeaderGlassBorderColor
    }
    Surface(
        shape = CircleShape,
        color = bg,
        border = BorderStroke(1.dp, border),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(38.dp)
            .clip(CircleShape)
            .morganBounceClick(
                pressedScale = 0.90f,
                playSound = true,
                onClick = onClick
            )
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}
