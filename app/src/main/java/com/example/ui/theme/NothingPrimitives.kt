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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.SurfaceStyle
import com.example.data.TextureIntensity

/**
 * Shared single-source dot-grid drawing loop used by both `NothingPrimitives` and
 * `NothingDecorations` so dot-matrix rendering logic lives in exactly one place.
 */
internal fun DrawScope.drawDotGridPattern(
    stepPx: Float,
    radiusPx: Float,
    color: Color,
    crosshairEvery: Int = 0,
    crosshairColor: Color = Color.Transparent
) {
    val safeStep = stepPx.coerceAtLeast(6f)
    val safeRadius = radiusPx.coerceAtLeast(0.5f)
    var row = 0
    var y = safeStep * 0.5f
    while (y < size.height) {
        var col = 0
        var x = safeStep * 0.5f
        while (x < size.width) {
            if (crosshairEvery > 0 && row % crosshairEvery == 0 && col % crosshairEvery == 0) {
                val arm = safeRadius * 3.2f
                drawLine(
                    color = crosshairColor,
                    start = Offset(x - arm, y),
                    end = Offset(x + arm, y),
                    strokeWidth = 0.75f
                )
                drawLine(
                    color = crosshairColor,
                    start = Offset(x, y - arm),
                    end = Offset(x, y + arm),
                    strokeWidth = 0.75f
                )
            } else {
                drawCircle(
                    color = color,
                    radius = safeRadius,
                    center = Offset(x, y)
                )
            }
            x += safeStep
            col++
        }
        y += safeStep
        row++
    }
}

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
        accentRim -> tokens.signalAccent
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
        base.drawWithCache {
            val inset = 9.dp.toPx()
            val tickRadius = 1.6.dp.toPx()
            val tickColor = if (accentRim) tokens.signalAccent else tokens.hairlineStrong
            onDrawWithContent {
                drawContent()
                drawCircle(
                    color = tickColor,
                    radius = tickRadius,
                    center = Offset(size.width - inset, inset)
                )
            }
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
        .drawWithCache {
            val inset = 12.dp.toPx()
            val stroke = 1.dp.toPx()
            onDrawWithContent {
                drawContent()
                drawLine(
                    color = tokens.glassHighlight,
                    start = Offset(inset, 1f),
                    end = Offset((size.width - inset).coerceAtLeast(inset), 1f),
                    strokeWidth = stroke
                )
            }
        }
}

/**
 * Whisper-subtle tactile Canvas dot-grid backdrop drawn behind hero headers, Home header,
 * Games Hub, and PIN Lock Vault using [drawWithCache] for zero allocations per frame.
 */
fun Modifier.nothingHardwareDotGrid(
    dotSpacing: Dp = 18.dp,
    dotRadius: Dp = 0.8.dp,
    color: Color = Color(0x0FFFFFFF)
): Modifier = this.drawWithCache {
    val step = dotSpacing.toPx().coerceAtLeast(6f)
    val radius = dotRadius.toPx().coerceAtLeast(0.5f)
    onDrawBehind {
        drawDotGridPattern(stepPx = step, radiusPx = radius, color = color)
    }
}

/**
 * GPU-cheap procedural surface texture driven by Appearance Studio [TextureIntensity] and
 * [SurfaceStyle] (zero `Modifier.blur()`, Redmi 10 friendly via [drawWithCache]).
 */
fun Modifier.morganSurfaceTexture(
    textureIntensity: TextureIntensity,
    surfaceStyle: SurfaceStyle,
    isDark: Boolean,
    accentColor: Color = Color.Unspecified
): Modifier {
    if (textureIntensity == TextureIntensity.OFF && surfaceStyle == SurfaceStyle.OLED_MATTE) {
        return this
    }
    return this.drawWithCache {
        val tokens = nothingTokensFor(isDark)
        val dotAlpha = when (textureIntensity) {
            TextureIntensity.OFF -> 0f
            TextureIntensity.SUBTLE -> if (isDark) 0.055f else 0.065f
            TextureIntensity.TACTILE -> if (isDark) 0.11f else 0.12f
        }
        val gridBoost = if (surfaceStyle == SurfaceStyle.HARDWARE_GRID) 1.45f else 1f
        val effectiveDotAlpha = (dotAlpha * gridBoost).coerceIn(0f, 0.22f)
        val dotColor = (if (isDark) Color.White else tokens.inkPrimary).copy(alpha = effectiveDotAlpha)
        val stepPx = when (surfaceStyle) {
            SurfaceStyle.HARDWARE_GRID -> 16.dp.toPx()
            else -> 20.dp.toPx()
        }
        val radiusPx = if (textureIntensity == TextureIntensity.TACTILE) 0.95.dp.toPx() else 0.75.dp.toPx()
        val showCrosshairs = surfaceStyle == SurfaceStyle.HARDWARE_GRID && textureIntensity != TextureIntensity.OFF
        val crosshairColor = (if (accentColor != Color.Unspecified) accentColor else dotColor)
            .copy(alpha = (effectiveDotAlpha * 0.85f).coerceIn(0f, 0.18f))

        val lucentTint = if (surfaceStyle == SurfaceStyle.LUCENT_FROSTED) {
            val tint = if (accentColor != Color.Unspecified) accentColor else tokens.frostedBlueTint
            Brush.radialGradient(
                colors = listOf(
                    tint.copy(alpha = if (isDark) 0.10f else 0.08f),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.86f, size.height * 0.08f),
                radius = maxOf(1f, size.width * 0.75f)
            )
        } else {
            null
        }

        val scanLineColor = if (textureIntensity == TextureIntensity.TACTILE) {
            (if (isDark) Color.White else Color.Black).copy(alpha = if (isDark) 0.022f else 0.018f)
        } else {
            Color.Transparent
        }
        val scanStep = 4.dp.toPx().coerceAtLeast(3f)

        onDrawBehind {
            if (lucentTint != null) {
                drawRect(lucentTint)
            }
            if (scanLineColor.alpha > 0f && surfaceStyle != SurfaceStyle.LUCENT_FROSTED) {
                var sy = scanStep
                while (sy < size.height) {
                    drawLine(
                        color = scanLineColor,
                        start = Offset(0f, sy),
                        end = Offset(size.width, sy),
                        strokeWidth = 0.6f
                    )
                    sy += scanStep
                }
            }
            if (effectiveDotAlpha > 0f) {
                drawDotGridPattern(
                    stepPx = stepPx,
                    radiusPx = radiusPx,
                    color = dotColor,
                    crosshairEvery = if (showCrosshairs) 4 else 0,
                    crosshairColor = crosshairColor
                )
            }
        }
    }
}

/**
 * Machined top-lit chamfer bevel around hardware cards & keycaps using cached strokes.
 */
fun Modifier.morganMachinedBevel(
    cornerRadius: Dp = NothingMotion.CardCorner,
    isDark: Boolean = true,
    rimColor: Color = Color.Unspecified
): Modifier = this.drawWithCache {
    val radiusPx = cornerRadius.toPx().coerceAtMost(size.minDimension / 2f)
    val strokePx = 1.dp.toPx()
    val halfStroke = strokePx * 0.5f
    val topLight = if (rimColor != Color.Unspecified) {
        rimColor
    } else if (isDark) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color.White.copy(alpha = 0.85f)
    }
    val bottomShade = if (isDark) Color.Black.copy(alpha = 0.42f) else Color(0xFF0B0B0D).copy(alpha = 0.14f)
    val bevelBrush = Brush.verticalGradient(colors = listOf(topLight, Color.Transparent, bottomShade))
    val bevelStroke = Stroke(width = strokePx)
    onDrawWithContent {
        drawContent()
        drawRoundRect(
            brush = bevelBrush,
            topLeft = Offset(halfStroke, halfStroke),
            size = Size((size.width - strokePx).coerceAtLeast(0f), (size.height - strokePx).coerceAtLeast(0f)),
            cornerRadius = CornerRadius(radiusPx, radiusPx),
            style = bevelStroke
        )
    }
}

/**
 * Fine inner top specular rim giving translucent/matte hardware tiles depth without blur passes.
 */
fun Modifier.morganSpecularRim(
    cornerRadius: Dp = NothingMotion.CardCorner,
    isDark: Boolean = true,
    alphaScale: Float = 1f
): Modifier = this.drawWithCache {
    val inset = cornerRadius.toPx().coerceIn(8.dp.toPx(), (size.width * 0.35f).coerceAtLeast(8.dp.toPx()))
    val strokePx = 1.dp.toPx()
    val edgeAlpha = ((if (isDark) 0.18f else 0.78f) * alphaScale).coerceIn(0f, 1f)
    val rimBrush = Brush.horizontalGradient(
        colors = listOf(
            Color.Transparent,
            Color.White.copy(alpha = edgeAlpha),
            Color.Transparent
        ),
        startX = inset * 0.5f,
        endX = (size.width - inset * 0.5f).coerceAtLeast(inset)
    )
    onDrawWithContent {
        drawContent()
        drawLine(
            brush = rimBrush,
            start = Offset(inset * 0.65f, strokePx),
            end = Offset((size.width - inset * 0.65f).coerceAtLeast(inset), strokePx),
            strokeWidth = strokePx
        )
    }
}

/**
 * Nothing OS 5.0 technical blueprint / graph-paper grid backdrop with optional registration
 * crosshairs, cached via [drawWithCache] for zero allocations on scroll.
 */
fun Modifier.morganBlueprintGrid(
    isDark: Boolean = true,
    spacing: Dp = 20.dp,
    lineColor: Color = Color.Unspecified,
    showCrosshairs: Boolean = true
): Modifier = this.drawWithCache {
    val step = spacing.toPx().coerceAtLeast(10f)
    val resolvedLine = if (lineColor != Color.Unspecified) {
        lineColor
    } else if (isDark) {
        Color.White.copy(alpha = 0.045f)
    } else {
        Color(0xFF0B0B0D).copy(alpha = 0.06f)
    }
    val crossColor = resolvedLine.copy(alpha = (resolvedLine.alpha * 2.2f).coerceAtMost(0.24f))
    val strokePx = 0.75f
    val arm = 3.dp.toPx()
    onDrawBehind {
        var x = 0f
        while (x <= size.width) {
            drawLine(resolvedLine, Offset(x, 0f), Offset(x, size.height), strokeWidth = strokePx)
            x += step
        }
        var y = 0f
        while (y <= size.height) {
            drawLine(resolvedLine, Offset(0f, y), Offset(size.width, y), strokeWidth = strokePx)
            y += step
        }
        if (showCrosshairs) {
            val major = step * 4f
            var my = major
            while (my < size.height) {
                var mx = major
                while (mx < size.width) {
                    drawLine(crossColor, Offset(mx - arm, my), Offset(mx + arm, my), strokeWidth = 1f)
                    drawLine(crossColor, Offset(mx, my - arm), Offset(mx, my + arm), strokeWidth = 1f)
                    mx += major
                }
                my += major
            }
        }
    }
}

/**
 * Subtle radial corner vignette framing hero cards, wallpapers, and vault panels.
 */
fun Modifier.morganCornerVignette(
    isDark: Boolean = true,
    strength: Float = 0.28f
): Modifier = this.drawWithCache {
    val safeStrength = strength.coerceIn(0f, 0.8f)
    val edgeColor = if (isDark) {
        Color.Black.copy(alpha = safeStrength)
    } else {
        Color(0xFF1A1A1C).copy(alpha = safeStrength * 0.24f)
    }
    val brush = Brush.radialGradient(
        colors = listOf(Color.Transparent, Color.Transparent, edgeColor),
        center = Offset(size.width * 0.5f, size.height * 0.45f),
        radius = maxOf(1f, maxOf(size.width, size.height) * 0.78f)
    )
    onDrawWithContent {
        drawContent()
        drawRect(brush)
    }
}

/**
 * Zero-blur Nothing OS 5.0 "Lucent" translucent frosted panel with optional accent tint wash
 * and crisp inner top specular edge. Safe for 60fps scrolling on budget GPUs (Redmi 10).
 */
fun Modifier.morganLucentPanel(
    shape: Shape = RoundedCornerShape(NothingMotion.CardCorner),
    isDark: Boolean = true,
    borderColor: Color? = null,
    accentTint: Color = Color.Unspecified
): Modifier {
    val tokens = nothingTokensFor(isDark)
    val tint = if (accentTint != Color.Unspecified) accentTint else tokens.inkPrimary
    val rim = borderColor ?: (if (isDark) Color.White.copy(alpha = 0.14f) else Color(0xFF0B0B0D).copy(alpha = 0.10f))
    val topFill = if (isDark) Color(0xB818181C) else Color(0xCCFFFFFF)
    val bottomFill = if (isDark) Color(0x8F0F0F12) else Color(0xA6F2F2EE)
    return this
        .clip(shape)
        .background(
            brush = Brush.verticalGradient(colors = listOf(topFill, bottomFill)),
            shape = shape
        )
        .background(
            brush = Brush.linearGradient(
                colors = listOf(
                    tint.copy(alpha = if (isDark) 0.09f else 0.06f),
                    Color.Transparent
                )
            ),
            shape = shape
        )
        .border(BorderStroke(NothingMotion.HairlineWidth, rim), shape)
        .drawWithCache {
            val inset = 12.dp.toPx()
            val strokePx = 1.dp.toPx()
            onDrawWithContent {
                drawContent()
                drawLine(
                    color = tokens.glassHighlight,
                    start = Offset(inset, strokePx),
                    end = Offset((size.width - inset).coerceAtLeast(inset), strokePx),
                    strokeWidth = strokePx
                )
            }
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
