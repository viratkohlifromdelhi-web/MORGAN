package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.NothingMotion
import com.example.ui.theme.NothingPaletteTokens
import com.example.ui.theme.NothingTextStyles
import com.example.ui.theme.nothingTokensFor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Animated circular 12-dot Glyph ring loader chasing smoothly in crisp white/ink
 * with a single `#D71921` Nothing Red tracer dot. Zero parent recomposition.
 */
@Composable
fun NothingMatrixLoader(
    modifier: Modifier = Modifier,
    sizeDp: Dp = 28.dp,
    tokens: NothingPaletteTokens = nothingTokensFor(MorganTheme.colors.isDark)
) {
    val transition = rememberInfiniteTransition(label = "nothing_matrix_loader")
    val head by transition.animateFloat(
        initialValue = 0f,
        targetValue = 12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "loader_head"
    )
    Canvas(modifier = modifier.size(sizeDp)) {
        val dots = 12
        val ringRadius = (size.minDimension / 2f) - 2.4.dp.toPx()
        val cx = size.width / 2f
        val cy = size.height / 2f
        val dotR = (size.minDimension * 0.08f).coerceAtLeast(1.3.dp.toPx())
        for (i in 0 until dots) {
            val angle = (i.toFloat() / dots) * 2f * PI.toFloat() - (PI.toFloat() / 2f)
            val dx = cx + cos(angle) * ringRadius
            val dy = cy + sin(angle) * ringRadius
            val rawDist = ((head - i.toFloat()) % dots + dots) % dots
            val isLead = rawDist < 0.9f
            val trailAlpha = when {
                isLead -> 1f
                rawDist < 3.5f -> (1f - (rawDist / 3.5f)) * 0.85f
                else -> 0f
            }
            drawCircle(
                color = tokens.dotMatrixInactive,
                radius = dotR,
                center = Offset(dx, dy)
            )
            if (trailAlpha > 0f) {
                drawCircle(
                    color = if (isLead) tokens.nothingRed else tokens.dotMatrixActive.copy(alpha = trailAlpha),
                    radius = if (isLead) dotR * 1.25f else dotR,
                    center = Offset(dx, dy)
                )
            }
        }
    }
}

/**
 * 7-column stacked LED dot-matrix VU meter equalizer. Peak row lights `#D71921` Nothing Red.
 */
@Composable
fun NothingEqualizerBars(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    columns: Int = 7,
    rows: Int = 5,
    tokens: NothingPaletteTokens = nothingTokensFor(MorganTheme.colors.isDark)
) {
    val phase = if (isPlaying) {
        val transition = rememberInfiniteTransition(label = "nothing_eq_bars")
        val animatedPhase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "eq_phase"
        )
        animatedPhase
    } else {
        0f
    }
    Canvas(modifier = modifier.height(28.dp).fillMaxWidth()) {
        val stepX = size.width / columns
        val stepY = size.height / rows
        val r = (minOf(stepX, stepY) * 0.30f).coerceAtLeast(1.4.dp.toPx())
        for (c in 0 until columns) {
            val wave = if (isPlaying) {
                ((sin(phase + c * 1.15f) * 0.5f + 0.5f) * 0.65f +
                    (sin(phase * 1.7f - c * 0.7f) * 0.5f + 0.5f) * 0.35f)
            } else {
                0.18f
            }
            val litCount = (wave * rows).toInt().coerceIn(if (isPlaying) 1 else 0, rows)
            for (rowFromBottom in 0 until rows) {
                val yIdx = rows - 1 - rowFromBottom
                val cx = stepX * c + stepX / 2f
                val cy = stepY * yIdx + stepY / 2f
                val isLit = rowFromBottom < litCount
                val isPeak = rowFromBottom == rows - 1 && isLit
                drawCircle(
                    color = when {
                        isPeak -> tokens.nothingRed
                        isLit -> tokens.dotMatrixActive
                        else -> tokens.dotMatrixInactive
                    },
                    radius = r,
                    center = Offset(cx, cy)
                )
            }
        }
    }
}

/**
 * Segmented dotted timeline seek slider with white played segment, `#D71921` Nothing Red
 * circular thumb, and optional tabular `MonoMeta` `01:24 / 03:34` labels.
 */
@Composable
fun NothingSeekSlider(
    progress: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    currentLabel: String? = null,
    totalLabel: String? = null,
    enabled: Boolean = true,
    tokens: NothingPaletteTokens = nothingTokensFor(MorganTheme.colors.isDark)
) {
    val clamped = progress.coerceIn(0f, 1f)
    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val touchSlop = maxOf(viewConfiguration.touchSlop, 8.dp.toPx())
                        var draggingHorizontal = false
                        var released = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                released = true
                                val moveDist = (change.position - down.position).getDistance()
                                if (!draggingHorizontal && !change.isConsumed && moveDist <= touchSlop * 1.25f) {
                                    onSeek((change.position.x / trackWidthPx).coerceIn(0f, 1f))
                                }
                                break
                            }
                            if (!draggingHorizontal && change.isConsumed) return@awaitEachGesture
                            val dx = change.position.x - down.position.x
                            val dy = change.position.y - down.position.y
                            if (!draggingHorizontal) {
                                val absDx = abs(dx)
                                val absDy = abs(dy)
                                if (absDy >= touchSlop * 0.4f && absDy >= absDx * 0.65f) {
                                    // Yield immediately to parent vertical scroll with zero consume.
                                    return@awaitEachGesture
                                }
                                if (absDx > touchSlop * 1.5f && absDy < touchSlop * 0.65f && absDx > absDy * 2.4f) {
                                    draggingHorizontal = true
                                }
                            }
                            if (draggingHorizontal) {
                                change.consume()
                                onSeek((change.position.x / trackWidthPx).coerceIn(0f, 1f))
                            }
                        }
                        if (!released) return@awaitEachGesture
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(16.dp)) {
                val cy = size.height / 2f
                val thumbX = size.width * clamped
                val dotGap = 6.dp.toPx()
                var x = dotGap / 2f
                while (x < size.width) {
                    val isPlayed = x <= thumbX
                    drawCircle(
                        color = if (isPlayed) tokens.dotMatrixActive else tokens.hairlineStrong,
                        radius = if (isPlayed) 1.8.dp.toPx() else 1.25.dp.toPx(),
                        center = Offset(x, cy)
                    )
                    x += dotGap
                }
                // High-signal Nothing Red draggable thumb
                drawCircle(
                    color = tokens.nothingRed,
                    radius = 6.dp.toPx(),
                    center = Offset(thumbX.coerceIn(6.dp.toPx(), (size.width - 6.dp.toPx()).coerceAtLeast(6.dp.toPx())), cy)
                )
            }
        }
        if (currentLabel != null || totalLabel != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = currentLabel.orEmpty(),
                    style = NothingTextStyles.MonoTimestamp,
                    color = tokens.inkSecondary
                )
                Text(
                    text = totalLabel.orEmpty(),
                    style = NothingTextStyles.MonoTimestamp,
                    color = tokens.inkTertiary
                )
            }
        }
    }
}

/**
 * Industrial Nothing OS pill toggle switch (`48.dp × 26.dp`, `1.dp` hairline border).
 * OFF = hollow grey dot left; ON = solid `#D71921` Nothing Red dot right with haptic tick.
 */
@Composable
fun NothingToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    useRedAccent: Boolean = true,
    tokens: NothingPaletteTokens = nothingTokensFor(MorganTheme.colors.isDark)
) {
    val haptic = LocalHapticFeedback.current
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 26.dp else 4.dp,
        animationSpec = NothingMotion.mechanicalSpring(),
        label = "nothing_switch_offset"
    )
    val rimColor by animateColorAsState(
        targetValue = when {
            checked && useRedAccent -> tokens.nothingRed
            checked && !tokens.isDark -> Color(0xFF141416)
            checked -> tokens.inkPrimary
            !tokens.isDark -> Color(0xFF9A9A92)
            else -> tokens.hairlineStrong
        },
        label = "nothing_switch_rim"
    )
    val trackColor by animateColorAsState(
        targetValue = when {
            checked && useRedAccent -> tokens.nothingRed
            checked && !tokens.isDark -> Color(0xFF141416)
            checked -> tokens.inkPrimary
            !tokens.isDark -> Color(0xFFDCDCD4)
            else -> tokens.surfaceLow
        },
        label = "nothing_switch_track"
    )
    val thumbFill = when {
        checked && !useRedAccent && tokens.isDark -> tokens.bgBase
        checked -> Color.White
        !tokens.isDark -> Color.White
        else -> Color.Transparent
    }
    val thumbBorderColor = when {
        checked -> Color.Transparent
        !tokens.isDark -> Color(0xFF767670)
        else -> tokens.inkTertiary
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(
                enabled = enabled,
                role = Role.Switch
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            }
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .size(width = 48.dp, height = 26.dp)
                .clip(CircleShape)
                .background(trackColor)
                .border(1.dp, rimColor, CircleShape)
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(thumbFill)
                    .border(
                        width = if (checked) 0.dp else 1.5.dp,
                        color = thumbBorderColor,
                        shape = CircleShape
                    )
            )
        }
    }
}

/**
 * High-contrast minimalist receipt ticks matching Nothing OS rhythm:
 * `SENT` = single dim check, `DELIVERED` = crisp double ink check, `SEEN` = `#D71921` double check.
 */
@Composable
fun NothingReceiptTicks(
    status: String,
    modifier: Modifier = Modifier,
    sizeDp: Dp = 14.dp,
    tokens: NothingPaletteTokens = nothingTokensFor(MorganTheme.colors.isDark)
) {
    val norm = status.trim().lowercase()
    val isRead = norm == "read" || norm == "seen"
    val isDelivered = norm == "delivered" || isRead
    val tint = when {
        isRead -> tokens.nothingRed
        isDelivered -> tokens.inkPrimary
        else -> tokens.inkTertiary
    }
    Icon(
        imageVector = if (isDelivered) Icons.Rounded.DoneAll else Icons.Rounded.Check,
        contentDescription = norm.ifBlank { "sent" },
        tint = tint,
        modifier = modifier.size(sizeDp)
    )
}

enum class NothingPresenceKind { ONLINE, IN_VOICE, RECORDING }

/**
 * Live presence dot ring:
 * - `ONLINE`: crisp solid ink dot with breathing halo
 * - `IN_VOICE`: 3 miniature vertical animated LED bars
 * - `RECORDING`: pulsing `#D71921` ring dot
 */
@Composable
fun NothingPresenceDot(
    kind: NothingPresenceKind = NothingPresenceKind.ONLINE,
    modifier: Modifier = Modifier,
    sizeDp: Dp = 10.dp,
    tokens: NothingPaletteTokens = nothingTokensFor(MorganTheme.colors.isDark)
) {
    val transition = rememberInfiniteTransition(label = "nothing_presence")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "presence_pulse"
    )
    Canvas(modifier = modifier.size(sizeDp)) {
        when (kind) {
            NothingPresenceKind.ONLINE -> {
                drawCircle(
                    color = tokens.inkPrimary.copy(alpha = 0.22f * pulse),
                    radius = size.minDimension / 2f
                )
                drawCircle(
                    color = tokens.inkPrimary,
                    radius = size.minDimension * 0.32f
                )
            }
            NothingPresenceKind.RECORDING -> {
                drawCircle(
                    color = tokens.nothingRed.copy(alpha = 0.32f * pulse),
                    radius = size.minDimension / 2f
                )
                drawCircle(
                    color = tokens.nothingRed,
                    radius = size.minDimension * 0.32f
                )
            }
            NothingPresenceKind.IN_VOICE -> {
                val step = size.width / 3f
                val cy = size.height / 2f
                for (i in 0 until 3) {
                    val hFrac = if (i == 1) 0.45f + 0.5f * pulse else 0.35f + 0.35f * (1f - pulse)
                    val barH = size.height * hFrac
                    drawLine(
                        color = tokens.nothingRed,
                        start = Offset(step * i + step / 2f, cy - barH / 2f),
                        end = Offset(step * i + step / 2f, cy + barH / 2f),
                        strokeWidth = 1.7.dp.toPx()
                    )
                }
            }
        }
    }
}
