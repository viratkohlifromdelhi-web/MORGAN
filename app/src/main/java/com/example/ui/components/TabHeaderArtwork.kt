package com.example.ui.components

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.theme.CinematicTabHeaderBackdrop
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.NothingLightTokens
import com.example.ui.theme.homeSky
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.morganDisplayFont
import com.example.ui.theme.nothingTokensFor
import com.example.ui.theme.safeCutoutTopPadding
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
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
 * Exact 6 original built-in header themes restored from the ARCANE-2.O and infine branches:
 * - [CRESCENT_SKY]: Original animated Moonlit/Sunlit Ridge Canvas (`homeSky` from ARCANE-2.O)
 * - [DOOMSDAY], [NARUTO], [DUNE], [LOTR], [INCEPTION]: Original 5 cinematic themes + wind motes (`infine`)
 */
enum class BuiltInHeaderTheme(
    val displayName: String,
    val subtitle: String,
    val accentColor: Color,
    val drawableRes: Int?,
    val quote: String,
    val quoteTag: String
) {
    CRESCENT_SKY(
        displayName = "Crescent Sky",
        subtitle = "Moonlit ridge & twilight horizon",
        accentColor = Color(0xFFFFDE9F),
        drawableRes = null,
        quote = "Even the quietest night turns gently toward the light of dawn.",
        quoteTag = "CRESCENT SKY"
    ),
    DOOMSDAY(
        displayName = "Doomsday",
        subtitle = "Latverian emerald & graphite",
        accentColor = Color(0xFF57ED9E),
        drawableRes = R.drawable.morgan_doomsday,
        quote = "All reality yields to a single unwavering will forged in emerald and iron.",
        quoteTag = "LATVERIA · DOOMSDAY"
    ),
    NARUTO(
        displayName = "Naruto",
        subtitle = "Konoha midnight & Rasengan sky",
        accentColor = Color(0xFFFF7222),
        drawableRes = R.drawable.morgan_naruto,
        quote = "Where leaves dance in the fire, a bond never fades—believe it and press forward.",
        quoteTag = "KONOHA · WILL OF FIRE"
    ),
    DUNE(
        displayName = "Dune",
        subtitle = "Arrakis dunes & amber sun",
        accentColor = Color(0xFFEAA044),
        drawableRes = R.drawable.morgan_dune,
        quote = "Fear is the mind-killer; walk the open sands and face what waits beyond.",
        quoteTag = "ARRAKIS · DUNE"
    ),
    LOTR(
        displayName = "LOTR",
        subtitle = "One Ring gold & Rivendell pine",
        accentColor = Color(0xFFF0C14B),
        drawableRes = R.drawable.morgan_lotr,
        quote = "Even the smallest spark can change the course of the deepest shadow.",
        quoteTag = "MIDDLE-EARTH · LOTR"
    ),
    INCEPTION(
        displayName = "Inception",
        subtitle = "Limbo slate & totem brass",
        accentColor = Color(0xFF7AB8FF),
        drawableRes = R.drawable.morgan_inception,
        quote = "Dreams feel real while we are in them—only an idea outlasts waking.",
        quoteTag = "LIMBO · INCEPTION"
    ),
    NOTHING(
        displayName = "Nothing OS",
        subtitle = "Pure OLED dot-matrix & red glyph",
        accentColor = Color(0xFFD71921),
        drawableRes = null,
        quote = "Remove the noise until only light, grid, and signal remain.",
        quoteTag = "GLYPH · MATRIX 01"
    )
}

@Immutable
data class HeaderEntry(
    val theme: BuiltInHeaderTheme
) {
    val id: String get() = theme.name
    val displayName: String get() = theme.displayName
    val subtitle: String get() = theme.subtitle
    val accentColor: Color get() = theme.accentColor
    val quote: String get() = theme.quote
    val quoteTag: String get() = theme.quoteTag
}

fun computeNextLaunchHeaderIndex(lastIndex: Int, totalCount: Int): Int {
    if (totalCount <= 0) return 0
    return ((lastIndex + 1).mod(totalCount) + totalCount) % totalCount
}

/**
 * Process-scoped header coordinator backed by `morgan_header_prefs` (`lastLaunchThemeIndex`).
 * Rotates once per cold app open across ONLY the 6 original built-in themes (zero 3-hour timer
 * and zero `.jpeg` `assets/headers/` folder loading).
 */
object SessionHeaderManager {
    private const val PREFS_NAME = "morgan_header_prefs"
    private const val KEY_LAST_LAUNCH_INDEX = "lastLaunchThemeIndex"
    private const val LEGACY_KEY_LAST_LAUNCH_INDEX = "last_launch_animated_theme_index"
    private const val KEY_OVERRIDE = "header_theme_override"
    private const val VALUE_AUTO = "AUTO"

    @Volatile
    private var initialized = false
    private val initLock = Any()

    private val builtInEntries: List<HeaderEntry> =
        BuiltInHeaderTheme.entries.map { HeaderEntry(it) }

    private val nothingHeaderEntry: HeaderEntry =
        builtInEntries.first { it.theme == BuiltInHeaderTheme.NOTHING }

    private val autoRotationEntries: List<HeaderEntry> =
        builtInEntries.filter { it.theme != BuiltInHeaderTheme.NOTHING }

    private var sessionAutoEntry: HeaderEntry = nothingHeaderEntry

    private val _availableEntries = MutableStateFlow(builtInEntries)
    val availableEntries: StateFlow<List<HeaderEntry>> = _availableEntries.asStateFlow()

    private val _selectedOverrideEntry = MutableStateFlow<HeaderEntry?>(null)
    val selectedOverrideEntry: StateFlow<HeaderEntry?> = _selectedOverrideEntry.asStateFlow()

    private val _activeEntry = MutableStateFlow(nothingHeaderEntry)
    val activeEntry: StateFlow<HeaderEntry> = _activeEntry.asStateFlow()

    private fun publishSelection(overrideEntry: HeaderEntry?) {
        val current = overrideEntry ?: sessionAutoEntry
        _selectedOverrideEntry.value = overrideEntry
        _activeEntry.value = current
    }

    fun ensureSessionInitialized(context: Context) {
        if (initialized) return
        synchronized(initLock) {
            if (initialized) return
            _availableEntries.value = builtInEntries

            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val rawOverride = sp.getString(KEY_OVERRIDE, VALUE_AUTO)
            val parsedOverride = rawOverride
                ?.takeIf { !it.equals(VALUE_AUTO, ignoreCase = true) }
                ?.let { savedId -> builtInEntries.firstOrNull { it.id == savedId } }

            // Default strictly to the Nothing OS Glyph Matrix header unless the user locked another theme.
            sessionAutoEntry = nothingHeaderEntry
            publishSelection(parsedOverride ?: nothingHeaderEntry)
            initialized = true
        }
    }

    fun setOverride(context: Context, entry: HeaderEntry?) {
        ensureSessionInitialized(context)
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        sp.edit().putString(KEY_OVERRIDE, entry?.id ?: VALUE_AUTO).apply()
        publishSelection(entry)
    }

    fun cycleThemeInteractive(context: Context): HeaderEntry {
        ensureSessionInitialized(context)
        val currentIdx = builtInEntries.indexOfFirst { it.id == _activeEntry.value.id }.coerceAtLeast(0)
        val next = builtInEntries[(currentIdx + 1) % builtInEntries.size]
        if (_selectedOverrideEntry.value != null) {
            setOverride(context, next)
        } else {
            sessionAutoEntry = next
            publishSelection(null)
        }
        return next
    }

    fun headerEntryForThemeMode(mode: com.example.data.ThemeMode): HeaderEntry? {
        val target = when (mode) {
            com.example.data.ThemeMode.DOOMSDAY -> BuiltInHeaderTheme.DOOMSDAY
            com.example.data.ThemeMode.NARUTO -> BuiltInHeaderTheme.NARUTO
            com.example.data.ThemeMode.DUNE -> BuiltInHeaderTheme.DUNE
            com.example.data.ThemeMode.LOTR -> BuiltInHeaderTheme.LOTR
            com.example.data.ThemeMode.INCEPTION -> BuiltInHeaderTheme.INCEPTION
            com.example.data.ThemeMode.NOTHING,
            com.example.data.ThemeMode.NOTHING_LIGHT -> BuiltInHeaderTheme.NOTHING
            com.example.data.ThemeMode.ESPRESSO_DARK,
            com.example.data.ThemeMode.OAT_LIGHT -> BuiltInHeaderTheme.CRESCENT_SKY
        }
        return builtInEntries.firstOrNull { it.theme == target }
    }

    fun syncWithThemeMode(context: Context, mode: com.example.data.ThemeMode) {
        headerEntryForThemeMode(mode)?.let { setOverride(context, it) }
    }
}

private class HeaderTapRipple(
    val origin: Offset,
    val createdAtNanos: Long,
    val color: Color
)

private const val TAP_RIPPLE_DURATION_NS = 460_000_000L

/**
 * Shared Tab Header Artwork wired to the 6 original pre-existing themes from ARCANE-2.O and infine:
 * - Auto-rotates once per cold app open via [SessionHeaderManager] (zero 3-hour timers)
 * - Smooth tab-switch `graphicsLayer` horizontal parallax + brightness/shimmer pulse (`spring(0.82f, 220f)`)
 * - Touch-reactive via `pointerInput`: drag parallax (`±10.dp` spring back), tap ripple/glow pulse
 *   + haptic tick, and double-tap `Crossfade(tween(500))` to cycle themes
 */
@Composable
fun TabHeaderArtwork(
    tabOffset: Int,
    bottomFadeColor: Color,
    selectedTabIndex: Int = tabOffset,
    height: Dp = 158.dp,
    extraFadeTail: Dp = 0.dp,
    isDarkSurface: Boolean = true,
    fadeStartFraction: Float = 0.50f,
    fadeMidFraction: Float = 0.72f,
    topScrimScale: Float = 1f,
    horizontalScrimScale: Float = 1f,
    enableGyroParallax: Boolean = true,
    isProfileHeader: Boolean = false,
    alignDoomExtremeRight: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val colors = MorganTheme.colors

    remember(context) {
        SessionHeaderManager.ensureSessionInitialized(context)
        true
    }
    val activeEntry by SessionHeaderManager.activeEntry.collectAsStateWithLifecycle()

    val isTabVisible = enableGyroParallax && LocalGyroTabHostActive.current && (tabOffset == selectedTabIndex)
    val gyroTiltState = rememberGyroParallaxTiltState(isActive = isTabVisible)

    // Smooth tab-switch horizontal parallax & brightness/shimmer pulse (State read only in graphicsLayer/draw)
    val animatedTabIndexState = animateFloatAsState(
        targetValue = selectedTabIndex.toFloat(),
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 220f),
        label = "header_tab_parallax"
    )
    val shimmerSweep = remember { Animatable(1.5f) }
    val pulseGlow = remember { Animatable(0f) }
    var lastObservedTab by remember { mutableIntStateOf(selectedTabIndex) }
    var replayTrigger by remember { mutableIntStateOf(0) }

    // Touch drag parallax (±10.dp clamped, spring back on release/cancel)
    val dragX = remember { Animatable(0f) }
    val dragY = remember { Animatable(0f) }
    val maxDragPx = with(density) { 10.dp.toPx() }

    // Interactive tap ripple/glow pulse & transient double-tap pill
    val activeRipples = remember { mutableStateListOf<HeaderTapRipple>() }
    var rippleClockNanos by remember { mutableLongStateOf(0L) }
    var transientPillEntry by remember { mutableStateOf<HeaderEntry?>(null) }
    var transientPillTrigger by remember { mutableLongStateOf(0L) }

    LaunchedEffect(selectedTabIndex) {
        if (selectedTabIndex != lastObservedTab) {
            lastObservedTab = selectedTabIndex
            replayTrigger++
            launch {
                pulseGlow.snapTo(0.18f)
                pulseGlow.animateTo(0f, tween(durationMillis = 420, easing = EaseInOutSine))
            }
            shimmerSweep.snapTo(-0.35f)
            shimmerSweep.animateTo(
                targetValue = 1.45f,
                animationSpec = tween(durationMillis = 450, easing = EaseInOutSine)
            )
        }
    }

    LaunchedEffect(activeRipples.size) {
        if (activeRipples.isEmpty()) return@LaunchedEffect
        while (activeRipples.isNotEmpty()) {
            val now = withFrameNanos { it }
            rippleClockNanos = now
            activeRipples.removeAll { now - it.createdAtNanos > TAP_RIPPLE_DURATION_NS }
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
            .background(if (isDarkSurface) HeaderBackdropDark else bottomFadeColor)
            .pointerInput(maxDragPx, doubleTapDistPx, activeEntry.accentColor) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val touchSlop = maxOf(viewConfiguration.touchSlop, 8.dp.toPx())
                    var gestureMode = 0 // 0 = undecided, 1 = horizontal parallax drag, 2 = yielded to vertical scroll
                    var lastUpPos: Offset? = null
                    var lastUpConsumed = false
                    var lastPos = down.position

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            lastUpPos = change.position
                            lastUpConsumed = change.isConsumed
                            break
                        }
                        if (gestureMode == 0 && change.isConsumed) return@awaitEachGesture
                        val delta = change.position - lastPos
                        lastPos = change.position

                        if (gestureMode == 0) {
                            val totalDx = change.position.x - down.position.x
                            val totalDy = change.position.y - down.position.y
                            val absDx = abs(totalDx)
                            val absDy = abs(totalDy)
                            if (absDy >= touchSlop * 0.4f && absDy >= absDx * 0.65f) {
                                // Yield immediately to parent vertical scroll (never consume!).
                                gestureMode = 2
                                return@awaitEachGesture
                            }
                            if (absDx > touchSlop * 1.5f && absDy < touchSlop * 0.65f && absDx > absDy * 2.4f) {
                                gestureMode = 1
                            }
                        }
                        if (gestureMode == 1) {
                            change.consume()
                            val targetX = (dragX.value + delta.x * 0.45f).coerceIn(-maxDragPx, maxDragPx)
                            scope.launch { dragX.snapTo(targetX) }
                        }
                    }

                    if (gestureMode == 1) {
                        scope.launch {
                            dragX.animateTo(0f, spring(dampingRatio = 0.68f, stiffness = 240f))
                        }
                        scope.launch {
                            dragY.animateTo(0f, spring(dampingRatio = 0.68f, stiffness = 240f))
                        }
                    } else if (gestureMode == 0 && lastUpPos != null && !lastUpConsumed) {
                        val moveDist = (lastUpPos - down.position).getDistance()
                        if (moveDist <= touchSlop * 1.6f) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            activeRipples.add(
                                HeaderTapRipple(
                                    origin = lastUpPos,
                                    createdAtNanos = System.nanoTime(),
                                    color = activeEntry.accentColor
                                )
                            )
                            scope.launch {
                                pulseGlow.snapTo(0.20f)
                                pulseGlow.animateTo(0f, tween(durationMillis = 360, easing = EaseInOutSine))
                            }

                            val nowMs = System.currentTimeMillis()
                            val isDoubleTap = nowMs - lastTapMs <= 340L &&
                                (lastUpPos - lastTapPos).getDistance() <= doubleTapDistPx
                            if (isDoubleTap) {
                                lastTapMs = 0L
                                val next = SessionHeaderManager.cycleThemeInteractive(context)
                                transientPillEntry = next
                                transientPillTrigger++
                            } else {
                                lastTapMs = nowMs
                                lastTapPos = lastUpPos
                            }
                        }
                    }
                }
            }
    ) {
        Crossfade(
            targetState = activeEntry,
            animationSpec = tween(durationMillis = 500, easing = EaseInOutSine),
            label = "header_theme_crossfade",
            modifier = Modifier.fillMaxSize()
        ) { entry ->
            val theme = entry.theme
            val backdropModifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (alignDoomExtremeRight) {
                        scaleX = 1f
                        scaleY = 1f
                        translationX = 0f
                        translationY = 0f
                    } else {
                        val gyro = if (enableGyroParallax) gyroTiltState.value else Offset.Zero
                        val tiltX = gyro.x.coerceIn(-1f, 1f)
                        val tiltY = gyro.y.coerceIn(-1f, 1f)
                        val tabParallaxPx = (animatedTabIndexState.value - 1.5f) * (-4.5.dp.toPx())
                        val maxShiftY = 4.dp.toPx()
                        val rawTransX = tabParallaxPx + dragX.value + tiltX * 9.dp.toPx()
                        val rawTransY = (dragY.value + tiltY * maxShiftY).coerceIn(-maxShiftY, maxShiftY)
                        val safeMaxX = (size.width * 0.044f - 1.dp.toPx()).coerceAtLeast(0f)
                        val safeMaxY = minOf(maxShiftY, (size.height * 0.044f - 1.dp.toPx()).coerceAtLeast(0f))

                        scaleX = 1.09f
                        scaleY = 1.09f
                        translationX = rawTransX.coerceIn(-safeMaxX, safeMaxX)
                        translationY = rawTransY.coerceIn(-safeMaxY, safeMaxY)
                        rotationY = tiltX * 2.2f
                        rotationX = -tiltY * 1.8f
                        cameraDistance = 14f * density.density
                    }
                }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
            ) {
                when (theme) {
                    BuiltInHeaderTheme.CRESCENT_SKY -> {
                        Box(
                            modifier = backdropModifier.homeSky(
                                c = colors,
                                replay = replayTrigger,
                                page = { animatedTabIndexState.value.coerceIn(0f, 3f) * 0.45f },
                                topInsetPx = safeTopPx,
                                moonCenterXFraction = 0.46f
                            )
                        )
                    }
                    BuiltInHeaderTheme.NOTHING -> {
                        NothingGlyphHeaderBackdrop(
                            isDark = isDarkSurface,
                            modifier = backdropModifier
                        )
                    }
                    else -> {
                        CinematicTabHeaderBackdrop(
                            colors = colors,
                            replayKey = replayTrigger,
                            pagerProgress = { animatedTabIndexState.value.coerceIn(0f, 3f) * 0.45f },
                            artworkResOverride = theme.drawableRes,
                            moteColorOverride = theme.accentColor,
                            applyInternalScrims = false,
                            isDoomsday = theme == BuiltInHeaderTheme.DOOMSDAY,
                            isProfileHeader = isProfileHeader,
                            alignDoomExtremeRight = alignDoomExtremeRight,
                            topInsetDp = rawSafeTop,
                            modifier = backdropModifier
                        )
                    }
                }

                // Foreground 2.5D glow & ambient particle layer shifting faster than backdrop
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val gyro = if (enableGyroParallax) gyroTiltState.value else Offset.Zero
                            val tiltX = gyro.x.coerceIn(-1f, 1f)
                            val tiltY = gyro.y.coerceIn(-1f, 1f)
                            val maxShiftY = 4.dp.toPx()
                            scaleX = 1.09f
                            scaleY = 1.09f
                            translationX = tiltX * 16.dp.toPx() + dragX.value * 1.25f
                            translationY = (tiltY * maxShiftY + dragY.value * 0.5f).coerceIn(-maxShiftY, maxShiftY)
                        }
                        .drawWithCache {
                            val w = size.width
                            val h = size.height
                            val glowCenter = Offset(w * 0.70f, h * 0.28f)
                            val glowRadius = maxOf(1f, w * 0.42f)
                            val glowBrush = Brush.radialGradient(
                                colors = listOf(
                                    theme.accentColor.copy(alpha = if (isDarkSurface) 0.14f else 0.10f),
                                    Color.Transparent
                                ),
                                center = glowCenter,
                                radius = glowRadius
                            )
                            val smallDot = 1.15.dp.toPx()
                            val largeDot = 1.85.dp.toPx()
                            val dotStrong = theme.accentColor.copy(alpha = 0.24f)
                            val dotSoft = theme.accentColor.copy(alpha = 0.14f)
                            val dots = List(9) { i ->
                                val fx = ((i * 0.193f + 0.11f) % 0.84f) + 0.08f
                                val fy = ((i * 0.271f + 0.14f) % 0.54f) + 0.12f
                                Offset(w * fx, h * fy)
                            }
                            onDrawBehind {
                                drawCircle(brush = glowBrush, radius = glowRadius, center = glowCenter)
                                dots.forEachIndexed { i, pt ->
                                    drawCircle(
                                        color = if (i % 3 == 0) dotStrong else dotSoft,
                                        radius = if (i % 3 == 0) largeDot else smallDot,
                                        center = pt
                                    )
                                }
                            }
                        }
                )

                // Subtle tab-switch shimmer sweep & tap glow/ripple overlay (stays aligned with finger)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val halfBeam = size.width * 0.25f
                            val shimmerBrush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    theme.accentColor.copy(alpha = 0.16f),
                                    Color.White.copy(alpha = 0.10f),
                                    Color.Transparent
                                ),
                                start = Offset(-halfBeam, 0f),
                                end = Offset(halfBeam, size.height)
                            )
                            val rippleRingStroke = Stroke(width = 2.dp.toPx())
                            onDrawBehind {
                                val glowAlpha = pulseGlow.value
                                if (glowAlpha > 0.005f) {
                                    drawRect(
                                        color = theme.accentColor.copy(alpha = glowAlpha * 0.35f)
                                    )
                                }
                                val sweep = shimmerSweep.value
                                if (sweep in -0.4f..1.4f) {
                                    val beamX = size.width * sweep
                                    translate(left = beamX) {
                                        drawRect(
                                            brush = shimmerBrush,
                                            topLeft = Offset(-halfBeam, 0f),
                                            size = androidx.compose.ui.geometry.Size(halfBeam * 2f, size.height)
                                        )
                                    }
                                }
                                if (activeRipples.isNotEmpty() && rippleClockNanos > 0L) {
                                    drawTapRipples(activeRipples, rippleClockNanos, rippleRingStroke)
                                }
                            }
                        }
                )
            }
        }

        // Stationary scrims & mode-aware multi-stop bottom feather pinned OVER the tilted layer
        val isMountainTheme = activeEntry.theme == BuiltInHeaderTheme.CRESCENT_SKY
        val topScale = topScrimScale.coerceIn(0f, 1.5f)
        val horizScale = horizontalScrimScale.coerceIn(0f, 1.5f)
        val bgFade = bottomFadeColor
        val topScrimBase = if (isMountainTheme) bgFade else if (isDarkSurface) HeaderBackdropDark else bgFade
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to topScrimBase.copy(alpha = ((if (isDarkSurface) 0.54f else 0.50f) * topScale).coerceIn(0f, 1f)),
                        0.28f to topScrimBase.copy(alpha = ((if (isDarkSurface) 0.16f else 0.18f) * topScale).coerceIn(0f, 1f)),
                        0.55f to Color.Transparent
                    )
                )
        )
        // Smooth horizontal left vignette keeping titles, MORGAN badge, and quote razor-sharp
        val leftAlpha = if (isMountainTheme && !isDarkSurface) {
            (0.60f * horizScale).coerceIn(0f, 1f)
        } else {
            (0.92f * horizScale.coerceAtLeast(1f)).coerceIn(0f, 0.94f)
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.00f to bgFade.copy(alpha = leftAlpha),
                        0.34f to bgFade.copy(alpha = leftAlpha * 0.88f),
                        0.58f to Color.Transparent
                    )
                )
        )
        if (isMountainTheme) {
            // Strict safeTop-anchored fade for Light & Dark Mountain theme:
            // Begins at safeTop + 88.dp and reaches 100% solid bgColor at safeTop + 132.dp.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val fadeStartY = (safeTopPx + 88.dp.toPx()).coerceAtMost(size.height)
                        val fadeEndY = (safeTopPx + 132.dp.toPx()).coerceAtMost(size.height)
                        val fadeBrush = if (fadeEndY > fadeStartY) {
                            Brush.verticalGradient(
                                0.00f to Color.Transparent,
                                0.42f to bgFade.copy(alpha = 0.52f),
                                0.78f to bgFade.copy(alpha = 0.92f),
                                1.00f to bgFade,
                                startY = fadeStartY,
                                endY = fadeEndY
                            )
                        } else null
                        onDrawBehind {
                            if (fadeBrush != null) {
                                drawRect(
                                    brush = fadeBrush,
                                    topLeft = Offset(0f, fadeStartY),
                                    size = androidx.compose.ui.geometry.Size(size.width, fadeEndY - fadeStartY)
                                )
                            }
                            if (size.height > fadeEndY) {
                                drawRect(
                                    color = bgFade,
                                    topLeft = Offset(0f, fadeEndY),
                                    size = androidx.compose.ui.geometry.Size(size.width, size.height - fadeEndY)
                                )
                            }
                        }
                    }
            )
        } else {
            // Seamless 5-stop bottom fade into 100% solid background for Doom & cinematic artwork
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.00f to Color.Transparent,
                            0.50f to bgFade.copy(alpha = 0.12f),
                            0.72f to bgFade.copy(alpha = 0.68f),
                            0.90f to bgFade.copy(alpha = 0.96f),
                            1.00f to bgFade
                        )
                    )
            )
        }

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
                color = if (isDarkSurface) Color(0xFF0E0D0D).copy(alpha = 0.88f) else colors.surface.copy(alpha = 0.94f),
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
                            fontFamily = morganDisplayFont(),
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp
                        ),
                        color = if (isDarkSurface) HeaderTitleInk else colors.textPrimary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawTapRipples(
    ripples: List<HeaderTapRipple>,
    nowNanos: Long,
    ringStroke: Stroke
) {
    ripples.forEach { ripple ->
        val elapsed = (nowNanos - ripple.createdAtNanos).coerceAtLeast(0L)
        val t = (elapsed.toFloat() / TAP_RIPPLE_DURATION_NS.toFloat()).coerceIn(0f, 1f)
        val eased = 1f - (1f - t) * (1f - t)
        val fade = (1f - t).coerceIn(0f, 1f)
        val ringRadius = (10f + 52f * eased).dp.toPx()

        drawCircle(
            color = ripple.color.copy(alpha = 0.14f * fade),
            radius = ringRadius,
            center = ripple.origin
        )
        drawCircle(
            color = ripple.color.copy(alpha = 0.08f * fade),
            radius = ringRadius * 0.62f,
            center = ripple.origin
        )
        drawCircle(
            color = ripple.color.copy(alpha = 0.65f * fade),
            radius = ringRadius,
            center = ripple.origin,
            style = ringStroke
        )
    }
}

/**
 * Translucent glass circular header button that adapts cleanly to light and dark surfaces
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
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(colors.isDark)
    val bg = accentFill ?: if (colors.isDark) HeaderGlassSurfaceColor else tokens.surfaceGlass
    val border = when {
        highlighted && colors.isDark -> Color.White.copy(alpha = 0.28f)
        highlighted -> tokens.hairlineStrong
        colors.isDark -> HeaderGlassBorderColor
        else -> tokens.hairline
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

/**
 * Nothing OS Glyph Matrix animated header artwork featuring a monochrome micro dot grid,
 * concentric segmented Glyph LED arcs, a calm sweeping arc segment, and a breathing signal-red
 * telemetry dot. Adapts cleanly between OLED dark and Ceramic White Nothing OS (`bgBase`).
 */
@Composable
private fun NothingGlyphHeaderBackdrop(
    isDark: Boolean = true,
    modifier: Modifier = Modifier
) {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "nothing_glyph_header")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart
        ),
        label = "nothing_glyph_phase"
    )
    val baseBg = if (isDark) Color(0xFF000000) else NothingLightTokens.bgBase
    val dotColor = if (isDark) Color(0xFF26262A) else Color(0xFFD2D2CA)
    val dotActive = if (isDark) Color(0xFF5C5C62) else Color(0xFF8C8C84)
    val arcInk = if (isDark) Color.White else NothingLightTokens.inkPrimary
    val redDot = if (isDark) Color(0xFFD71921) else NothingLightTokens.nothingRed
    Box(
        modifier = modifier
            .background(baseBg)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val step = 18.dp.toPx()
                val dotR = 1.25.dp.toPx()
                val center = Offset(w * 0.78f, h * 0.44f)
                val maxR = minOf(w, h) * 0.44f
                val ringRect = androidx.compose.ui.geometry.Size(maxR * 2f, maxR * 2f)
                val ringTopLeft = Offset(center.x - maxR, center.y - maxR)
                val whiteStroke = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                val dimStroke = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round)
                val innerStroke = Stroke(width = 1.dp.toPx())
                val innerR = maxR * 0.46f
                val barStartX = 18.dp.toPx()
                val barY = h * 0.78f
                val barEndX = w * 0.36f
                val barStroke = 1.dp.toPx()
                val staticDots = mutableListOf<Offset>()
                val ringDots = mutableListOf<Offset>()
                var y = step * 0.6f
                while (y < h) {
                    var x = step * 0.6f
                    while (x < w) {
                        val dx = x - center.x
                        val dy = y - center.y
                        val dist = sqrt(dx * dx + dy * dy)
                        if (abs(dist - maxR) < step * 0.85f) {
                            ringDots.add(Offset(x, y))
                        } else {
                            staticDots.add(Offset(x, y))
                        }
                        x += step
                    }
                    y += step
                }
                val dimArc20 = arcInk.copy(alpha = 0.20f)
                val dimArc14 = arcInk.copy(alpha = 0.14f)
                val innerRingColor = arcInk.copy(alpha = 0.16f)
                val redCoreRadius = 4.5.dp.toPx()
                val redHaloBase = 12.dp.toPx()
                val redHaloAmp = 4.dp.toPx()
                val barPipRadius = 2.6.dp.toPx()
                onDrawBehind {
                    val sweep = pulse * (2f * PI.toFloat())
                    val breath = 0.5f + 0.5f * sin(sweep * 2f)
                    val activeRingDotColor = dotActive.copy(alpha = 0.42f + 0.28f * breath)

                    for (i in staticDots.indices) {
                        drawCircle(color = dotColor, radius = dotR, center = staticDots[i])
                    }
                    for (i in ringDots.indices) {
                        drawCircle(color = activeRingDotColor, radius = dotR, center = ringDots[i])
                    }

                    // Outer segmented Glyph ring arcs
                    drawArc(
                        color = dimArc20,
                        startAngle = -70f,
                        sweepAngle = 110f,
                        useCenter = false,
                        topLeft = ringTopLeft,
                        size = ringRect,
                        style = dimStroke
                    )
                    drawArc(
                        color = dimArc14,
                        startAngle = 80f,
                        sweepAngle = 160f,
                        useCenter = false,
                        topLeft = ringTopLeft,
                        size = ringRect,
                        style = dimStroke
                    )
                    drawArc(
                        color = arcInk.copy(alpha = if (isDark) 0.58f + 0.26f * breath else 0.42f + 0.24f * breath),
                        startAngle = pulse * 360f,
                        sweepAngle = 46f,
                        useCenter = false,
                        topLeft = ringTopLeft,
                        size = ringRect,
                        style = whiteStroke
                    )

                    // Inner micro matrix ring & signature red telemetry dot
                    drawCircle(
                        color = innerRingColor,
                        radius = innerR,
                        center = center,
                        style = innerStroke
                    )
                    drawCircle(
                        color = redDot.copy(alpha = 0.28f + 0.20f * breath),
                        radius = redHaloBase + redHaloAmp * breath,
                        center = center
                    )
                    drawCircle(
                        color = redDot,
                        radius = redCoreRadius,
                        center = center
                    )

                    // Lower-left hairline registration bar & red accent pip
                    drawLine(
                        color = dimArc14,
                        start = Offset(barStartX, barY),
                        end = Offset(barEndX, barY),
                        strokeWidth = barStroke
                    )
                    drawCircle(
                        color = redDot.copy(alpha = 0.65f + 0.35f * breath),
                        radius = barPipRadius,
                        center = Offset(barStartX, barY)
                    )
                }
            }
    )
}
