package com.example.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Matte Nothing OS hardware tile with crisp `1.dp` hairline border (no muddy drop shadows)
 * and optional subtle corner registration dot for industrial character.
 */
@Composable
fun Modifier.nothingCard(
    shape: Shape = RoundedCornerShape(NothingMotion.CardCorner),
    selected: Boolean = false,
    accentRim: Boolean = false,
    showCornerTick: Boolean = false,
    tokens: NothingPaletteTokens = nothingTokensFor(MorganTheme.colors.isDark)
): Modifier {
    val rimColor = when {
        accentRim -> tokens.nothingRed
        selected -> tokens.hairlineStrong
        else -> tokens.hairline
    }
    val base = this
        .clip(shape)
        .background(tokens.surfaceCard)
        .border(BorderStroke(NothingMotion.HairlineWidth, rimColor), shape)
    return if (!showCornerTick) {
        base
    } else {
        base.drawWithContent {
            drawContent()
            val inset = 9.dp.toPx()
            val tickColor = if (accentRim) tokens.nothingRed else tokens.hairlineStrong
            drawCircle(
                color = tickColor,
                radius = 1.6.dp.toPx(),
                center = Offset(size.width - inset, inset)
            )
        }
    }
}

/**
 * Lightweight translucent frosted hardware panel (`surfaceGlass` @ 82% alpha + inner top specular
 * highlight line + crisp hairline edge). Avoids expensive full-screen `Modifier.blur()` loops on
 * budget GPUs while looking layered and tactile on OLED.
 */
@Composable
fun Modifier.nothingGlassPanel(
    shape: Shape = RoundedCornerShape(NothingMotion.CardCorner),
    borderColor: Color? = null,
    tokens: NothingPaletteTokens = nothingTokensFor(MorganTheme.colors.isDark)
): Modifier {
    val rim = borderColor ?: tokens.hairline
    return this
        .clip(shape)
        .background(
            brush = Brush.verticalGradient(
                colors = listOf(
                    tokens.surfaceGlass.copy(alpha = 0.88f),
                    tokens.surfaceGlass.copy(alpha = 0.78f)
                )
            )
        )
        .border(BorderStroke(NothingMotion.HairlineWidth, rim), shape)
        .drawWithContent {
            drawContent()
            // Subtle inner top specular reflection edge
            drawLine(
                color = tokens.glassHighlight,
                start = Offset(12.dp.toPx(), 1f),
                end = Offset((size.width - 12.dp.toPx()).coerceAtLeast(12.dp.toPx()), 1f),
                strokeWidth = 1.dp.toPx()
            )
        }
}

/**
 * Whisper-subtle tactile Canvas dot-grid backdrop drawn behind hero headers, Home header,
 * Games Hub, and PIN Lock Vault without adding recomposition overhead.
 */
fun Modifier.nothingHardwareDotGrid(
    dotSpacing: Dp = 18.dp,
    dotRadius: Dp = 0.8.dp,
    color: Color = Color(0x0FFFFFFF)
): Modifier = this.drawBehind {
    val step = dotSpacing.toPx().coerceAtLeast(6f)
    val radius = dotRadius.toPx().coerceAtLeast(0.5f)
    var y = step / 2f
    while (y < size.height) {
        var x = step / 2f
        while (x < size.width) {
            drawCircle(
                color = color,
                radius = radius,
                center = Offset(x, y)
            )
            x += step
        }
        y += step
    }
}

/**
 * Uppercase tracked `MonoMeta` capsule badge with optional animated pulsing live dot.
 */
@Composable
fun NothingPillBadge(
    text: String,
    modifier: Modifier = Modifier,
    isLive: Boolean = false,
    isRed: Boolean = false,
    tokens: NothingPaletteTokens = nothingTokensFor(MorganTheme.colors.isDark)
) {
    val bgColor = if (isRed) tokens.nothingRedDim else tokens.surfaceCard
    val rimColor = if (isRed) tokens.nothingRed.copy(alpha = 0.45f) else tokens.hairline
    val dotColor = if (isRed || isLive) tokens.nothingRed else tokens.inkSecondary
    val inkColor = if (isRed) tokens.inkPrimary else tokens.inkSecondary

    val pulseAlpha = if (isLive) {
        val transition = rememberInfiniteTransition(label = "nothing_pill_pulse")
        val a by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 820, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pill_dot_alpha"
        )
        a
    } else {
        1f
    }

    Surface(
        shape = RoundedCornerShape(NothingMotion.PillCorner),
        color = bgColor,
        border = BorderStroke(NothingMotion.HairlineWidth, rimColor),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
            if (isLive || isRed) {
                Canvas(modifier = Modifier.size(5.dp)) {
                    drawCircle(
                        color = dotColor.copy(alpha = pulseAlpha),
                        radius = size.minDimension / 2f
                    )
                }
            }
            Text(
                text = text.uppercase(),
                style = NothingTextStyles.MonoPill,
                color = inkColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Tiny standalone dot-matrix live period for the `MORGAN.` wordmark.
 */
@Composable
fun NothingWordmarkDot(
    isActive: Boolean = true,
    sizeDp: Dp = 6.dp,
    tokens: NothingPaletteTokens = nothingTokensFor(MorganTheme.colors.isDark),
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "wordmark_dot")
    val alpha by transition.animateFloat(
        initialValue = if (isActive) 0.45f else 0.7f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wordmark_dot_alpha"
    )
    Box(
        modifier = modifier
            .size(sizeDp)
            .clip(CircleShape)
            .background(tokens.nothingRed.copy(alpha = alpha))
    )
}
