package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.NothingPaletteTokens
import com.example.ui.theme.NothingTextStyles
import com.example.ui.theme.nothingTokensFor
import kotlin.math.abs
import kotlin.math.sin

/**
 * Variant A — `DOT_MATRIX_WAVE` (Inline Chat Bubble inside `ConversationPane` & `RoomChatSheet`).
 *
 * Renders a crisp `5 × 3` LED Dot-Matrix Capsule (`46.dp × 24.dp`, leaf `Canvas`, zero parent
 * recomposition). A smooth 60/120fps Glyph waveform ripples left-to-right across the 5 columns;
 * the leading peak dot briefly flares Nothing Red (`#D71921`) while trailing dots taper smoothly
 * from `100% -> 45% -> 15%`.
 */
@Composable
fun NothingTypingWaveBubble(
    modifier: Modifier = Modifier,
    tokens: NothingPaletteTokens = nothingTokensFor(MorganTheme.colors.isDark),
    compact: Boolean = false
) {
    val transition = rememberInfiniteTransition(label = "nothing_led_matrix_wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "led_wave_phase"
    )
    val w = if (compact) 34.dp else 46.dp
    val h = if (compact) 18.dp else 24.dp

    Canvas(
        modifier = modifier
            .size(width = w, height = h)
            .testTag("nothing_typing_wave_canvas")
    ) {
        val cols = 5
        val rows = 3
        val stepX = size.width / cols
        val stepY = size.height / rows
        val radius = (minOf(stepX, stepY) * 0.28f).coerceAtLeast(1.4.dp.toPx())

        for (c in 0 until cols) {
            // Circular distance from active wave head
            val rawDist = ((phase - c.toFloat()) % cols + cols) % cols
            val trailAlpha = when {
                rawDist < 0.7f -> 1f
                rawDist < 1.6f -> 0.55f
                rawDist < 2.6f -> 0.24f
                else -> 0f
            }
            val waveHeight = ((sin((phase - c * 0.85f) * 1.25f) + 1f) * 0.5f)
            val peakRow = when {
                waveHeight > 0.68f -> 0
                waveHeight > 0.34f -> 1
                else -> 2
            }
            val isLeadRed = rawDist < 0.65f

            for (r in 0 until rows) {
                val cx = stepX * c + stepX / 2f
                val cy = stepY * r + stepY / 2f
                // Base recessed LED slot
                drawCircle(
                    color = tokens.dotMatrixInactive,
                    radius = radius,
                    center = Offset(cx, cy)
                )
                if (trailAlpha > 0f && (r == peakRow || (r == 1 && rawDist < 1.1f))) {
                    val litColor = if (isLeadRed && r == peakRow) {
                        tokens.nothingRed
                    } else {
                        tokens.dotMatrixActive.copy(
                            alpha = if (r == peakRow) trailAlpha else trailAlpha * 0.42f
                        )
                    }
                    drawCircle(
                        color = litColor,
                        radius = radius * (if (isLeadRed && r == peakRow) 1.12f else 1f),
                        center = Offset(cx, cy)
                    )
                }
            }
        }
    }
}

/**
 * Variant B — `COMPACT_ROW` (`HomeScreen` / `GroupsScreen` fixed-height `72.dp` rows).
 *
 * Strictly fixed `28.dp × 14.dp` leaf `Canvas` with 5 micro LED dots in a horizontal matrix line,
 * subtle `±2.dp` sine hop, and a traveling `#D71921` Nothing Red lead dot. Zero row height jitter!
 */
@Composable
fun NothingCompactTypingDots(
    modifier: Modifier = Modifier,
    tokens: NothingPaletteTokens = nothingTokensFor(MorganTheme.colors.isDark),
    inactiveColor: Color = tokens.dotMatrixInactive,
    activeColor: Color = tokens.dotMatrixActive,
    leadColor: Color = tokens.nothingRed
) {
    val transition = rememberInfiniteTransition(label = "nothing_compact_typing")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "compact_typing_phase"
    )
    Canvas(modifier = modifier.size(width = 28.dp, height = 14.dp)) {
        val count = 5
        val step = size.width / count
        val cy = size.height / 2f
        val baseRadius = 1.65.dp.toPx()
        val maxHop = 2.0.dp.toPx()
        for (i in 0 until count) {
            val rawDist = ((phase - i.toFloat()) % count + count) % count
            val dist = minOf(rawDist, count - rawDist)
            val wave = (1f - (dist / 1.4f)).coerceIn(0f, 1f)
            val isLead = rawDist < 0.72f
            val dotColor = when {
                isLead -> leadColor
                wave > 0.08f -> activeColor.copy(alpha = 0.25f + 0.75f * wave)
                else -> inactiveColor
            }
            drawCircle(
                color = dotColor,
                radius = baseRadius * (0.9f + 0.22f * wave),
                center = Offset(
                    x = step * i + step / 2f,
                    y = cy - (maxHop * wave)
                )
            )
        }
    }
}

/**
 * Variant C — `GLYPH_FLOATING_PILL` (Minimal bare typing indicator floating transparently inside
 * chat feeds with zero card, zero slab, zero border, and zero layout jump).
 */
@Composable
fun NothingGlyphTypingPill(
    visible: Boolean,
    members: List<DockedTypingMember>,
    labelOverride: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "docked_typing_indicator_pill"
) {
    val tokens = nothingTokensFor(MorganTheme.colors.isDark)
    val rawLabel = remember(members, labelOverride) {
        formatNothingTypingLabel(members, labelOverride)
    }
    val retainedLabel = remember { androidx.compose.runtime.mutableStateOf(rawLabel) }
    if (rawLabel.isNotBlank()) {
        retainedLabel.value = rawLabel
    }
    val displayLabel = if (rawLabel.isNotBlank()) rawLabel else retainedLabel.value
    val isShown = visible && displayLabel.isNotBlank()
    val alphaAnim by animateFloatAsState(
        targetValue = if (isShown) 1f else 0f,
        animationSpec = tween(durationMillis = if (isShown) 140 else 110),
        label = "nothing_typing_alpha"
    )
    if (!isShown && alphaAnim <= 0.01f) return

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .graphicsLayer {
                alpha = alphaAnim
                translationY = (1f - alphaAnim) * 4.dp.toPx()
            }
            .clip(CircleShape)
            .then(if (isShown) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag(testTag)
    ) {
        NothingCompactTypingDots(tokens = tokens)
        Text(
            text = displayLabel.uppercase(),
            style = NothingTextStyles.MonoPill.copy(
                fontSize = 9.5.sp,
                lineHeight = 12.sp,
                letterSpacing = 0.6.sp
            ),
            color = tokens.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 175.dp)
        )
    }
}

private fun formatNothingTypingLabel(
    members: List<DockedTypingMember>,
    override: String?
): String {
    if (!override.isNullOrBlank()) return override
    if (members.isEmpty()) return ""
    val first = members.first().name.trim().ifBlank { "Someone" }.substringBefore(" ").removePrefix("@").take(12)
    return when (members.size) {
        1 -> "@$first • TYPING"
        else -> "${members.size} TYPING"
    }
}

/**
 * Variant D — Tiny pulsing `#D71921` 3-dot matrix pip overlaid on top-bar `💬` Room Chat button
 * whenever any peer is actively typing while the chat sheet is closed.
 */
@Composable
fun NothingMiniTypingPip(
    modifier: Modifier = Modifier,
    color: Color = Color(0xFFD71921),
    tokens: NothingPaletteTokens = nothingTokensFor(MorganTheme.colors.isDark)
) {
    val transition = rememberInfiniteTransition(label = "nothing_mini_typing_pip")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 780, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pip_phase"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.padding(horizontal = 2.dp, vertical = 2.dp)
    ) {
        Canvas(modifier = Modifier.size(width = 12.dp, height = 4.dp)) {
            val step = size.width / 3f
            val cy = size.height / 2f
            val r = 1.25.dp.toPx()
            for (i in 0 until 3) {
                val dist = abs(((phase - i) % 3f + 3f) % 3f)
                val lit = (1f - minOf(dist, 3f - dist)).coerceIn(0f, 1f)
                drawCircle(
                    color = color.copy(alpha = 0.3f + 0.7f * lit),
                    radius = r,
                    center = Offset(step * i + step / 2f, cy)
                )
            }
        }
    }
}
