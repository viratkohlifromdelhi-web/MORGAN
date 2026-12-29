package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.data.GlyphPatternPreset
import com.example.ui.theme.GeistSansFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.NothingPaletteTokens
import com.example.ui.theme.NothingTextStyles
import com.example.ui.theme.nothingTokensFor
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

/**
 * Pure draw-phase 7×7 LED Dot-Matrix icon housed inside a matte recessed hardware bezel.
 * Zero blur loops, zero parent recomposition — 60fps strictly inside `Canvas`.
 */
@Composable
fun GlyphMatrixIcon(
    pattern: GlyphPattern,
    modifier: Modifier = Modifier,
    gameKind: GlyphGameKind? = null,
    isLiveRed: Boolean = false,
    sizeDp: Dp = 36.dp,
    cornerRadius: Dp = 10.dp,
    tokens: NothingPaletteTokens = nothingTokensFor(MorganTheme.colors.isDark),
    glyphPatternPreset: GlyphPatternPreset = MorganTheme.appearanceStudio.glyphPattern,
    glyphIntensity: Float = MorganTheme.appearanceStudio.glyphIntensity
) {
    val clampedIntensity = glyphIntensity.coerceIn(0.2f, 1f)
    val shouldAnimate = glyphPatternPreset != GlyphPatternPreset.OFF && (
        isLiveRed ||
            pattern == GlyphPattern.TYPING ||
            pattern == GlyphPattern.AUDIO_PLAYING ||
            pattern == GlyphPattern.CALL_EVENT ||
            pattern == GlyphPattern.APP_UPDATE ||
            (glyphPatternPreset == GlyphPatternPreset.MATRIX_WAVE && pattern != GlyphPattern.IDLE)
        )
    val phase: Float
    val pulse: Float
    if (shouldAnimate) {
        val transition = rememberInfiniteTransition(label = "glyph_matrix_icon")
        val animatedPhase by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "glyph_phase"
        )
        val animatedPulse by transition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "glyph_pulse"
        )
        phase = animatedPhase
        pulse = animatedPulse
    } else {
        phase = 0f
        pulse = 0.72f
    }

    val housingShape = RoundedCornerShape(cornerRadius)
    val housingBg = if (tokens.isDark) Color(0xFF060607) else Color(0xFFE7E7E1)
    val rimColor = if (isLiveRed && glyphPatternPreset != GlyphPatternPreset.OFF) {
        tokens.nothingRed.copy(alpha = 0.36f * clampedIntensity)
    } else {
        tokens.hairline
    }
    val frame = remember(pattern, gameKind) { glyphBitmaskFor(pattern, gameKind) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(sizeDp)
            .clip(housingShape)
            .background(housingBg)
            .border(BorderStroke(1.dp, rimColor), housingShape)
            .padding(4.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val grid = 7
            val cellW = size.width / grid
            val cellH = size.height / grid
            val baseR = (minOf(cellW, cellH) * 0.34f).coerceAtLeast(1.1.dp.toPx())

            for (r in 0 until grid) {
                for (c in 0 until grid) {
                    val cx = cellW * c + cellW / 2f
                    val cy = cellH * r + cellH / 2f
                    val code = frame[r][c]
                    // Always draw subtle unlit recessed LED pocket
                    drawCircle(
                        color = tokens.dotMatrixInactive.copy(alpha = if (tokens.isDark) 0.55f else 0.72f),
                        radius = baseR * 0.88f,
                        center = Offset(cx, cy)
                    )

                    val (rawAlpha, litColor, radiusScale) = when (glyphPatternPreset) {
                        GlyphPatternPreset.OFF -> {
                            if (r == 3 && c == 3) {
                                Triple(0.22f, tokens.dotMatrixInactive, 0.9f)
                            } else {
                                Triple(0f, Color.Transparent, 1f)
                            }
                        }
                        GlyphPatternPreset.MINIMAL_DOT -> {
                            val isCenter = r == 3 && c == 3
                            val isHalo = (r == 3 && (c == 2 || c == 4)) || (c == 3 && (r == 2 || r == 4))
                            when {
                                isCenter && isLiveRed -> Triple(pulse.coerceAtLeast(0.7f), tokens.nothingRed, 1.32f)
                                isCenter -> Triple(0.85f, tokens.dotMatrixActive, 1.2f)
                                isHalo && isLiveRed -> Triple(0.28f * pulse, tokens.nothingRed, 0.95f)
                                else -> Triple(0f, Color.Transparent, 1f)
                            }
                        }
                        GlyphPatternPreset.MATRIX_WAVE -> {
                            val waveCenter = 3f + sin((phase * 2f * Math.PI + c * 0.9).toDouble()).toFloat() * 1.45f
                            val dist = abs(r - waveCenter)
                            when {
                                dist < 0.75f -> Triple(
                                    0.95f,
                                    if (isLiveRed && c == 3) tokens.nothingRed else tokens.dotMatrixActive,
                                    1.08f
                                )
                                dist < 1.35f -> Triple(
                                    0.38f,
                                    if (isLiveRed) tokens.nothingRed else tokens.dotMatrixActive,
                                    0.9f
                                )
                                else -> Triple(0f, Color.Transparent, 1f)
                            }
                        }
                        GlyphPatternPreset.AUTO -> when (pattern) {
                            GlyphPattern.TYPING -> {
                                if (r == 3 && c in 1..5) {
                                    val wave = ((phase * 6f) - (c - 1)).let { d ->
                                        val wrapped = ((d % 6f) + 6f) % 6f
                                        (1f - abs(wrapped - 1f)).coerceIn(0f, 1f)
                                    }
                                    val isLead = wave > 0.65f
                                    Triple(
                                        0.25f + wave * 0.75f,
                                        if (isLead) tokens.nothingRed else tokens.dotMatrixActive,
                                        0.95f + wave * 0.25f
                                    )
                                } else Triple(0f, Color.Transparent, 1f)
                            }
                            GlyphPattern.AUDIO_PLAYING -> {
                                val colAmp = (0.35f + 0.65f * ((sin((phase * 2f * Math.PI + c * 0.95).toDouble()).toFloat()) * 0.5f + 0.5f))
                                val litRows = (colAmp * 6f).toInt().coerceIn(1, 6)
                                val rowFromBottom = (grid - 1) - r
                                when {
                                    rowFromBottom < litRows -> {
                                        val isPeak = rowFromBottom == litRows - 1 && litRows >= 5
                                        Triple(
                                            1f,
                                            if (isPeak) tokens.nothingRed else tokens.dotMatrixActive,
                                            1.05f
                                        )
                                    }
                                    else -> Triple(0f, Color.Transparent, 1f)
                                }
                            }
                            GlyphPattern.IDLE -> {
                                val isCenterDot = r == 3 && c == 3
                                val isCrossNeighbor = (r == 3 && (c == 2 || c == 4)) || (c == 3 && (r == 2 || r == 4))
                                when {
                                    isCenterDot -> Triple(0.35f + 0.45f * pulse, tokens.dotMatrixActive, 1.05f)
                                    isCrossNeighbor -> Triple(0.18f + 0.18f * pulse, tokens.dotMatrixActive, 0.9f)
                                    else -> Triple(0f, Color.Transparent, 1f)
                                }
                            }
                            GlyphPattern.CALL_EVENT -> {
                                val ringSweep = (r == 0 || r == 6 || c == 0 || c == 6)
                                when {
                                    code == 2 -> Triple(pulse, tokens.nothingRed, 1.12f)
                                    code == 1 -> Triple(0.95f, tokens.dotMatrixActive, 1.04f)
                                    ringSweep && (c + r) % 2 == 0 -> Triple(0.25f * pulse, tokens.nothingRed, 0.85f)
                                    else -> Triple(0f, Color.Transparent, 1f)
                                }
                            }
                            GlyphPattern.APP_UPDATE -> {
                                val arrowShift = ((phase * 3f).toInt()) % 3
                                val isMovingTip = r == (4 - arrowShift).coerceIn(1, 4) && c == 3
                                when {
                                    code == 2 || isMovingTip -> Triple(pulse.coerceAtLeast(0.75f), tokens.nothingRed, 1.12f)
                                    code == 1 -> Triple(0.92f, tokens.dotMatrixActive, 1.04f)
                                    else -> Triple(0f, Color.Transparent, 1f)
                                }
                            }
                            else -> {
                                when (code) {
                                    2 -> Triple(if (isLiveRed) pulse.coerceAtLeast(0.7f) else 0.95f, tokens.nothingRed, 1.14f)
                                    1 -> Triple(0.96f, tokens.dotMatrixActive, 1.04f)
                                    else -> Triple(0f, Color.Transparent, 1f)
                                }
                            }
                        }
                    }

                    val litAlpha = (rawAlpha * clampedIntensity).coerceIn(0f, 1f)
                    if (litAlpha > 0f) {
                        drawCircle(
                            color = litColor.copy(alpha = litAlpha),
                            radius = baseR * radiusScale,
                            center = Offset(cx, cy)
                        )
                    }
                }
            }
        }
    }
}

private val BITMASK_MESSAGE: Array<IntArray> = arrayOf(
    intArrayOf(0, 1, 1, 1, 1, 2, 0),
    intArrayOf(1, 0, 0, 0, 0, 2, 1),
    intArrayOf(1, 0, 1, 1, 1, 0, 1),
    intArrayOf(1, 0, 1, 1, 0, 0, 1),
    intArrayOf(1, 1, 0, 1, 1, 1, 0),
    intArrayOf(0, 1, 1, 0, 0, 0, 0),
    intArrayOf(0, 1, 0, 0, 0, 0, 0)
)

private val BITMASK_LOCKED_MESSAGE: Array<IntArray> = arrayOf(
    intArrayOf(0, 0, 1, 1, 1, 0, 0),
    intArrayOf(0, 1, 0, 0, 0, 1, 0),
    intArrayOf(0, 1, 0, 0, 0, 1, 0),
    intArrayOf(1, 1, 1, 1, 1, 1, 1),
    intArrayOf(1, 1, 1, 2, 1, 1, 1),
    intArrayOf(1, 1, 1, 2, 1, 1, 1),
    intArrayOf(0, 1, 1, 1, 1, 1, 0)
)

private val BITMASK_LOCKED_CALL: Array<IntArray> = arrayOf(
    intArrayOf(0, 0, 2, 2, 2, 0, 0),
    intArrayOf(0, 2, 0, 0, 0, 2, 0),
    intArrayOf(0, 1, 0, 0, 0, 1, 0),
    intArrayOf(1, 1, 1, 1, 1, 1, 1),
    intArrayOf(1, 1, 1, 2, 1, 1, 1),
    intArrayOf(1, 1, 0, 2, 0, 1, 1),
    intArrayOf(0, 1, 1, 1, 1, 1, 0)
)

private val BITMASK_CALL_EVENT: Array<IntArray> = arrayOf(
    intArrayOf(0, 2, 2, 0, 0, 0, 0),
    intArrayOf(0, 1, 1, 0, 0, 0, 0),
    intArrayOf(0, 1, 0, 0, 0, 0, 0),
    intArrayOf(0, 1, 1, 0, 0, 0, 0),
    intArrayOf(0, 0, 1, 1, 0, 0, 0),
    intArrayOf(0, 0, 0, 1, 1, 1, 2),
    intArrayOf(0, 0, 0, 0, 1, 2, 2)
)

private val BITMASK_APP_UPDATE: Array<IntArray> = arrayOf(
    intArrayOf(0, 0, 0, 2, 0, 0, 0),
    intArrayOf(0, 0, 1, 2, 1, 0, 0),
    intArrayOf(0, 1, 0, 1, 0, 1, 0),
    intArrayOf(0, 0, 0, 1, 0, 0, 0),
    intArrayOf(0, 0, 0, 1, 0, 0, 0),
    intArrayOf(0, 1, 1, 1, 1, 1, 0),
    intArrayOf(1, 1, 1, 2, 1, 1, 1)
)

private val BITMASK_GAME_CHESS: Array<IntArray> = arrayOf(
    intArrayOf(0, 0, 1, 2, 1, 0, 0),
    intArrayOf(0, 0, 1, 1, 1, 0, 0),
    intArrayOf(0, 0, 0, 1, 0, 0, 0),
    intArrayOf(0, 0, 1, 1, 1, 0, 0),
    intArrayOf(0, 0, 1, 1, 1, 0, 0),
    intArrayOf(0, 1, 1, 1, 1, 1, 0),
    intArrayOf(1, 1, 1, 2, 1, 1, 1)
)

private val BITMASK_GAME_DOTS: Array<IntArray> = arrayOf(
    intArrayOf(1, 0, 1, 0, 1, 0, 1),
    intArrayOf(0, 0, 0, 0, 0, 0, 0),
    intArrayOf(1, 0, 2, 2, 2, 0, 1),
    intArrayOf(0, 0, 2, 0, 2, 0, 0),
    intArrayOf(1, 0, 2, 2, 2, 0, 1),
    intArrayOf(0, 0, 0, 0, 0, 0, 0),
    intArrayOf(1, 0, 1, 0, 1, 0, 1)
)

private val BITMASK_GAME_SNAKES: Array<IntArray> = arrayOf(
    intArrayOf(0, 1, 1, 1, 1, 2, 0),
    intArrayOf(0, 0, 0, 0, 0, 1, 0),
    intArrayOf(0, 1, 1, 1, 1, 1, 0),
    intArrayOf(0, 1, 0, 0, 0, 0, 0),
    intArrayOf(0, 1, 1, 1, 1, 1, 0),
    intArrayOf(0, 0, 0, 0, 0, 1, 0),
    intArrayOf(0, 2, 1, 1, 1, 1, 0)
)

private val BITMASK_GAME_STRIKE: Array<IntArray> = arrayOf(
    intArrayOf(0, 0, 0, 1, 0, 0, 0),
    intArrayOf(0, 0, 1, 1, 1, 0, 0),
    intArrayOf(0, 1, 0, 2, 0, 1, 0),
    intArrayOf(1, 1, 2, 2, 2, 1, 1),
    intArrayOf(0, 1, 0, 2, 0, 1, 0),
    intArrayOf(0, 0, 1, 1, 1, 0, 0),
    intArrayOf(0, 0, 0, 1, 0, 0, 0)
)

private val BITMASK_GAME_LUDO: Array<IntArray> = arrayOf(
    intArrayOf(0, 1, 1, 1, 1, 1, 0),
    intArrayOf(1, 0, 0, 0, 0, 0, 1),
    intArrayOf(1, 0, 1, 0, 1, 0, 1),
    intArrayOf(1, 0, 0, 2, 0, 0, 1),
    intArrayOf(1, 0, 1, 0, 1, 0, 1),
    intArrayOf(1, 0, 0, 0, 0, 0, 1),
    intArrayOf(0, 1, 1, 1, 1, 1, 0)
)

private val BITMASK_EMPTY: Array<IntArray> = Array(7) { IntArray(7) }

/**
 * 7×7 bitmasks: `0` = unlit pocket, `1` = ink LED, `2` = `#D71921` Nothing Red accent LED.
 */
private fun glyphBitmaskFor(pattern: GlyphPattern, gameKind: GlyphGameKind?): Array<IntArray> =
    when (pattern) {
        GlyphPattern.MESSAGE -> BITMASK_MESSAGE
        GlyphPattern.LOCKED_MESSAGE -> BITMASK_LOCKED_MESSAGE
        GlyphPattern.LOCKED_CALL -> BITMASK_LOCKED_CALL
        GlyphPattern.CALL_EVENT -> BITMASK_CALL_EVENT
        GlyphPattern.APP_UPDATE -> BITMASK_APP_UPDATE
        GlyphPattern.GAME_INVITE -> when (gameKind) {
            GlyphGameKind.CHESS -> BITMASK_GAME_CHESS
            GlyphGameKind.DOTS -> BITMASK_GAME_DOTS
            GlyphGameKind.SNAKES -> BITMASK_GAME_SNAKES
            GlyphGameKind.STRIKE -> BITMASK_GAME_STRIKE
            else -> BITMASK_GAME_LUDO
        }
        else -> BITMASK_EMPTY
    }

/**
 * Interactive fixed-`52.dp` height Nothing OS Glyph Matrix Notification Preview strip.
 *
 * Strictly NO clock widget, NO time readout, and NO date widget anywhere in this component.
 * Placed directly between the `MORGAN.` masthead and the `ALL / UNREAD / VOICE LIVE / LOCKED`
 * filter bar so incoming notifications never push filter pills or chat rows up/down.
 */
@Composable
fun GlyphMatrixPreviewStrip(
    items: List<GlyphNotificationItem>,
    autoCycleEnabled: Boolean,
    isInteractionEnabled: Boolean,
    onTapItem: (GlyphNotificationItem) -> Unit,
    onLongPressItem: (GlyphNotificationItem) -> Unit,
    onDismissItem: (GlyphNotificationItem) -> Unit,
    modifier: Modifier = Modifier,
    tokens: NothingPaletteTokens = nothingTokensFor(MorganTheme.colors.isDark)
) {
    val safeItems = if (items.isEmpty()) listOf(idleGlyphItem()) else items
    var currentIndex by remember { mutableIntStateOf(0) }
    var lastUserSwipeMs by remember { mutableLongStateOf(0L) }
    var isDragging by remember { mutableIntStateOf(0) }
    var slideDirection by remember { mutableIntStateOf(1) }
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Keep index clamped safely when items change
    val boundedIndex = currentIndex.coerceIn(0, (safeItems.size - 1).coerceAtLeast(0))
    LaunchedEffect(safeItems.size) {
        if (currentIndex >= safeItems.size) {
            currentIndex = 0
        }
    }

    // Auto-cycle every 4.5s when >1 alert, paused when dragging, overlay active, or app paused
    LaunchedEffect(autoCycleEnabled, safeItems.size, isInteractionEnabled, isDragging, lastUserSwipeMs) {
        if (!autoCycleEnabled || safeItems.size <= 1 || !isInteractionEnabled || isDragging > 0) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val elapsedSinceSwipe = System.currentTimeMillis() - lastUserSwipeMs
            if (lastUserSwipeMs > 0L && elapsedSinceSwipe < 8_000L) {
                delay(8_000L - elapsedSinceSwipe)
            }
            while (true) {
                delay(4_500L)
                slideDirection = 1
                currentIndex = nextGlyphIndex(currentIndex, safeItems.size)
            }
        }
    }

    val activeItem = safeItems[boundedIndex]
    val counterAlpha = if (safeItems.size > 1) 1f else 0f
    val stripShape = RoundedCornerShape(18.dp)
    val isLiveAlert = activeItem.isLiveRed && activeItem.pattern != GlyphPattern.IDLE
    val borderColor = if (isLiveAlert) {
        tokens.nothingRed.copy(alpha = 0.28f)
    } else {
        tokens.hairline
    }

    val liveDotAlpha = if (isLiveAlert) {
        val liveDotTransition = rememberInfiniteTransition(label = "glyph_strip_dot")
        val animatedAlpha by liveDotTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "glyph_strip_dot_alpha"
        )
        animatedAlpha
    } else {
        1f
    }

    var accumDragX by remember { mutableFloatStateOf(0f) }
    var accumDragY by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(52.dp) // Strictly locked fixed height — zero layout jitter
            .clip(stripShape)
            .background(tokens.surfaceCard)
            .border(BorderStroke(1.dp, borderColor), stripShape)
            .semantics {
                contentDescription = "${activeItem.eyebrow}: ${activeItem.headline}"
            }
            .pointerInput(isInteractionEnabled, safeItems.size, activeItem.key) {
                if (!isInteractionEnabled) return@pointerInput
                detectTapGestures(
                    onTap = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTapItem(activeItem)
                    },
                    onLongPress = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPressItem(activeItem)
                    }
                )
            }
            .pointerInput(isInteractionEnabled, safeItems.size, activeItem.key) {
                if (!isInteractionEnabled) return@pointerInput
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    accumDragX = 0f
                    accumDragY = 0f
                    var engagedMode = 0 // 0 = undecided, 1 = horizontal, 2 = upward dismiss
                    isDragging = 0
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!change.pressed) break
                            val dx = change.position.x - change.previousPosition.x
                            val dy = change.position.y - change.previousPosition.y
                            accumDragX += dx
                            accumDragY += dy
                            val absX = abs(accumDragX)
                            val absY = abs(accumDragY)

                            if (engagedMode == 0) {
                                // Yield immediately on downward vertical drags so gentle feed scrolls never stall
                                if (accumDragY > touchSlop && absY >= absX * 0.85f) {
                                    break
                                }
                                if (absX > absY * 1.2f && absX > touchSlop) {
                                    engagedMode = 1
                                    isDragging = 1
                                    change.consume()
                                } else if (accumDragY < -touchSlop && absY > absX * 1.2f) {
                                    engagedMode = 2
                                    isDragging = 1
                                    change.consume()
                                }
                            } else {
                                change.consume()
                            }
                        }
                    } finally {
                        val absX = abs(accumDragX)
                        val absY = abs(accumDragY)
                        isDragging = 0
                        if (engagedMode == 2 && accumDragY < -44f && absY > absX) {
                            if (activeItem.pattern != GlyphPattern.IDLE) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDismissItem(activeItem)
                                lastUserSwipeMs = System.currentTimeMillis()
                            }
                        } else if (engagedMode == 1 && safeItems.size > 1 && absX > 36f) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (accumDragX < 0f) {
                                slideDirection = 1
                                currentIndex = nextGlyphIndex(boundedIndex, safeItems.size)
                            } else {
                                slideDirection = -1
                                currentIndex = prevGlyphIndex(boundedIndex, safeItems.size)
                            }
                            lastUserSwipeMs = System.currentTimeMillis()
                        }
                    }
                }
            }
            .testTag("glyph_matrix_preview_strip")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 8.dp, end = 6.dp)
        ) {
            AnimatedContent(
                targetState = activeItem,
                transitionSpec = {
                    val dir = if (slideDirection >= 0) 1 else -1
                    ContentTransform(
                        targetContentEnter = slideInHorizontally(tween(180)) { w -> (w / 5) * dir } + fadeIn(tween(180)),
                        initialContentExit = slideOutHorizontally(tween(180)) { w -> -(w / 5) * dir } + fadeOut(tween(140))
                    )
                },
                label = "glyph_strip_content",
                modifier = Modifier.weight(1f)
            ) { item ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxSize()
                ) {
                    GlyphMatrixIcon(
                        pattern = item.pattern,
                        gameKind = item.gameKind,
                        isLiveRed = item.isLiveRed,
                        sizeDp = 36.dp,
                        cornerRadius = 10.dp,
                        tokens = tokens
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (item.isLiveRed) {
                                Canvas(modifier = Modifier.size(5.dp)) {
                                    drawCircle(
                                        color = tokens.nothingRed.copy(alpha = liveDotAlpha),
                                        radius = size.minDimension / 2f
                                    )
                                }
                            }
                            Text(
                                text = item.eyebrow.uppercase(),
                                style = NothingTextStyles.MonoMeta.copy(
                                    fontSize = 9.5.sp,
                                    lineHeight = 11.sp,
                                    letterSpacing = 0.9.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = if (item.isLiveRed) tokens.inkSecondary else tokens.inkTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = item.headline,
                            style = NothingTextStyles.SansBody.copy(
                                fontFamily = GeistSansFontFamily,
                                fontSize = 13.sp,
                                lineHeight = 16.sp,
                                fontWeight = if (item.pattern == GlyphPattern.IDLE) FontWeight.Normal else FontWeight.Medium
                            ),
                            color = if (item.pattern == GlyphPattern.IDLE) tokens.inkTertiary else tokens.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Fixed-width 48.dp right counter slot (draw-phase alpha prevents horizontal reflow)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .width(48.dp)
                    .height(36.dp)
                    .graphicsLayer { alpha = counterAlpha }
            ) {
                Text(
                    text = "${boundedIndex + 1}/${safeItems.size}",
                    style = NothingTextStyles.MonoMeta.copy(
                        fontSize = 10.sp,
                        letterSpacing = 0.4.sp
                    ),
                    color = tokens.inkTertiary,
                    maxLines = 1
                )
            }
        }
    }
}
