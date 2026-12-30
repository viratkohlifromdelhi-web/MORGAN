package com.example.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Resolves the active display font family: dot-matrix [DotGothicFontFamily] under Nothing OS,
 * or editorial [DisplayFontFamily] on all other themes.
 */
@Composable
fun morganDisplayFont(): FontFamily {
    val preset = LocalAppearanceStudioPrefs.current.displayFontPreset
    return if (MorganTheme.colors.isNothing) {
        displayFontFamilyFor(preset)
    } else if (preset != com.example.data.DisplayFontPreset.DOT_MATRIX) {
        displayFontFamilyFor(preset)
    } else {
        DisplayFontFamily
    }
}

/**
 * Resolves the active card corner radius (sharper industrial box geometry in Nothing OS).
 */
@Composable
fun morganCardCornerRadius(): Dp =
    if (MorganTheme.colors.isNothing) 14.dp else MorganRadii.card

/**
 * Resolves the active card shape across screens so Nothing OS uses sharp wireframe boxes.
 */
@Composable
fun morganCardShape(): Shape =
    RoundedCornerShape(morganCardCornerRadius())

/**
 * Subtle cached micro dot-matrix background modifier (zero allocations on scroll/redraw).
 * Delegates dot-grid drawing to the shared [drawDotGridPattern] helper in `NothingPrimitives.kt`.
 */
fun Modifier.nothingDotGridBackground(
    enabled: Boolean,
    dotColor: Color = Color.Unspecified,
    spacing: Dp = 18.dp,
    dotRadius: Dp = 1.1.dp,
    isDark: Boolean = false
): Modifier = if (!enabled) this else this.drawWithCache {
    val resolvedDot = if (dotColor != Color.Unspecified) dotColor else nothingTokensFor(isDark).dotGridColor
    val step = spacing.toPx().coerceAtLeast(8f)
    val radius = dotRadius.toPx().coerceAtLeast(0.8f)
    onDrawBehind {
        drawDotGridPattern(stepPx = step, radiusPx = radius, color = resolvedDot)
    }
}

/**
 * Subtle corner blueprint registration ticks drawn via `drawWithCache` (zero per-frame allocations).
 */
fun Modifier.nothingRegistrationTicks(
    enabled: Boolean,
    isDark: Boolean = false,
    cornerInset: Dp = 7.dp,
    tickLength: Dp = 6.dp,
    color: Color = Color.Unspecified
): Modifier = if (!enabled) this else this.drawWithCache {
    val resolved = if (color != Color.Unspecified) color else nothingTokensFor(isDark).inkTertiary.copy(alpha = 0.28f)
    val inset = cornerInset.toPx()
    val len = tickLength.toPx()
    val stroke = 1.dp.toPx()
    onDrawWithContent {
        drawContent()
        val r = size.width - inset
        val b = size.height - inset
        // Top-left
        drawLine(resolved, Offset(inset, inset), Offset(inset + len, inset), stroke)
        drawLine(resolved, Offset(inset, inset), Offset(inset, inset + len), stroke)
        // Top-right
        drawLine(resolved, Offset(r - len, inset), Offset(r, inset), stroke)
        drawLine(resolved, Offset(r, inset), Offset(r, inset + len), stroke)
        // Bottom-left
        drawLine(resolved, Offset(inset, b), Offset(inset + len, b), stroke)
        drawLine(resolved, Offset(inset, b - len), Offset(inset, b), stroke)
        // Bottom-right
        drawLine(resolved, Offset(r - len, b), Offset(r, b), stroke)
        drawLine(resolved, Offset(r, b - len), Offset(r, b), stroke)
    }
}

/**
 * Exposed 1.dp wireframe box modifier for Nothing OS cards, panels, and inputs.
 */
fun Modifier.nothingWireframeBox(
    enabled: Boolean,
    cornerRadius: Dp = 14.dp,
    borderColor: Color = Color.Unspecified,
    fillColor: Color = Color.Unspecified,
    isDark: Boolean = false
): Modifier {
    if (!enabled) return this
    val tokens = nothingTokensFor(isDark)
    val resolvedBorder = if (borderColor != Color.Unspecified) borderColor else tokens.hairline
    val resolvedFill = if (fillColor != Color.Unspecified) fillColor else tokens.surfaceCard
    val shape = RoundedCornerShape(cornerRadius)
    return this
        .clip(shape)
        .background(resolvedFill, shape)
        .border(1.dp, resolvedBorder, shape)
}

/**
 * Signature horizontal dotted divider with optional leading Signal Red registration dot.
 */
@Composable
fun NothingDotDivider(
    modifier: Modifier = Modifier,
    dotColor: Color = nothingTokensFor(MorganTheme.colors.isDark).hairline,
    leadingRedDot: Boolean = false
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
    ) {
        val cy = size.height / 2f
        val step = 7.dp.toPx()
        val r = 1.15.dp.toPx()
        var x = r + 1f
        var index = 0
        while (x < size.width - r) {
            val isRed = leadingRedDot && index == 0
            drawCircle(
                color = if (isRed) NothingSignalRed else dotColor,
                radius = if (isRed) r * 1.45f else r,
                center = Offset(x, cy)
            )
            x += step
            index++
        }
    }
}

/**
 * Compact dot-matrix status indicator (e.g., 3x3 black/white/red hardware matrix badge).
 */
@Composable
fun NothingDotMatrixBadge(
    rows: Int = 3,
    cols: Int = 3,
    activeIndices: Set<Int> = setOf(0, 2, 4, 6, 8),
    activeColor: Color = NothingSignalRed,
    inactiveColor: Color = nothingTokensFor(MorganTheme.colors.isDark).dotMatrixInactive,
    dotSize: Dp = 3.dp,
    gap: Dp = 2.dp,
    modifier: Modifier = Modifier
) {
    val width = dotSize * cols + gap * (cols - 1)
    val height = dotSize * rows + gap * (rows - 1)
    Canvas(modifier = modifier.size(width = width, height = height)) {
        val dPx = dotSize.toPx()
        val rPx = dPx / 2f
        val gPx = gap.toPx()
        var idx = 0
        for (r in 0 until rows) {
            val cy = r * (dPx + gPx) + rPx
            for (c in 0 until cols) {
                val cx = c * (dPx + gPx) + rPx
                drawCircle(
                    color = if (idx in activeIndices) activeColor else inactiveColor,
                    radius = rPx,
                    center = Offset(cx, cy)
                )
                idx++
            }
        }
    }
}

/**
 * Signature Nothing OS Signal Red live indicator dot with optional calm pulse.
 */
@Composable
fun NothingTelemetryDot(
    color: Color = NothingSignalRed,
    size: Dp = 6.dp,
    pulsing: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (!pulsing) {
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(color)
        )
        return
    }
    val transition = rememberInfiniteTransition(label = "nothing_telemetry_dot")
    val alpha by transition.animateFloat(
        initialValue = 0.42f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "nothing_dot_alpha"
    )
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(color.copy(alpha = alpha))
    )
}
