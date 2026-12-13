package com.example.ui.theme

import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.*
import com.example.R

val MorganEditorial = FontFamily(Font(R.font.fraunces))

/** Fine engraved waves on a pool of reflected accent light. All paths are cached per size. */
fun Modifier.morganEngraving(colors: MorganColors, compact: Boolean = false): Modifier =
    drawWithCache {
        val w = size.width
        val h = minOf(size.height, (if (compact) 145.dp else 310.dp).toPx())
        val glow = Brush.radialGradient(
            listOf(colors.primary.copy(alpha = if (colors.isDark) .19f else .11f),
                colors.primary.copy(alpha = 0f)), Offset(w * .91f, 0f), maxOf(w * .72f, 1f))
        val ink = Brush.horizontalGradient(listOf(Color.Transparent, colors.primary.copy(.04f),
            colors.accentGold.copy(.23f), colors.primary.copy(.09f)))
        val lines = List(19) { index ->
            val t = index / 18f
            Path().apply {
                moveTo(0f, h * (.23f + t * .47f))
                cubicTo(w * .46f, h * (.92f - t * .69f), w * .65f, h * (-.31f + .35f * t),
                    w, h * (.17f + t * .45f))
            }
        }
        val stroke = Stroke(.6.dp.toPx())
        onDrawBehind {
            drawRect(glow, size = androidx.compose.ui.geometry.Size(w, minOf(size.height, w * .72f)))
            lines.forEach { drawPath(it, ink, style = stroke) }
        }
    }

@Composable
fun MorganSeal(side: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(side).background(
        Brush.linearGradient(listOf(Color(0xFF493026), Color(0xFF1C1513), Color(0xFF120F0D))),
        RoundedCornerShape(32)), contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.ic_morgan_fg), null,
            Modifier.fillMaxSize().graphicsLayer { scaleX = 1.43f; scaleY = 1.43f })
    }
}

@Composable
fun MorganLaunchSignature() {
    val c = MorganTheme.colors
    val reduced = LocalReducedMotion.current
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(reduced) {
        if (reduced) reveal.snapTo(1f)
        else reveal.animateTo(1f, tween(420, easing = LinearOutSlowInEasing))
    }
    Box(Modifier.fillMaxSize().background(c.canvas).morganEngraving(c),
        contentAlignment = Alignment.Center) {
        MorganSeal(88.dp)
        Text("Morgan", color = c.textPrimary, fontFamily = MorganEditorial,
            fontSize = 34.sp, letterSpacing = (-1).sp,
            modifier = Modifier.offset(y = 81.dp).graphicsLayer {
                alpha = reveal.value
                translationY = (1f - reveal.value) * 9.dp.toPx()
            })
        if (!reduced) {
            val transition = rememberInfiniteTransition(label = "profile check")
            val phase = transition.animateFloat(0f, 1f,
                infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "light")
            androidx.compose.foundation.Canvas(Modifier.offset(y = 127.dp).size(64.dp, 3.dp)) {
                drawLine(c.hairline, Offset.Zero, Offset(size.width, 0f), size.height, StrokeCap.Round)
                val x = phase.value * size.width
                drawLine(c.primary, Offset((x - size.width * .24f).coerceAtLeast(0f), 0f),
                    Offset(x, 0f), size.height, StrokeCap.Round,
                    alpha = 1f - phase.value * phase.value)
            }
        }
    }
}

/** A single directional wash on first entry. Never hides content or intercepts taps. */
@Composable
fun Modifier.morganArrival(): Modifier {
    if (LocalReducedMotion.current) return this
    val entry = remember { Animatable(0f) }
    LaunchedEffect(Unit) { entry.animateTo(1f, tween(350, easing = LinearOutSlowInEasing)) }
    return graphicsLayer {
        val rest = 1f - entry.value
        translationY = 9.dp.toPx() * rest
        alpha = 1f - .24f * rest
    }
}

/** A layered horizon. The left side stays clear for large headings. */
fun Modifier.morganHorizon(c: MorganColors): Modifier = drawWithCache {
    val w = size.width
    val h = minOf(size.height, 166.dp.toPx())
    val sun = Offset(w * .72f, h * .47f)
    val radius = h * .245f
    val light = Brush.radialGradient(listOf(c.accentGold.copy(.35f), c.primary.copy(.15f),
        c.primary.copy(0f)), sun, maxOf(1f, h * 1.45f))
    val disk = Brush.verticalGradient(listOf(c.accentGold.copy(.86f), c.primary.copy(.26f)),
        sun.y - radius, sun.y + radius)
    val hills = List(4) { i ->
        val dy = i * .087f
        Path().apply {
            moveTo(0f,h)
            cubicTo(.32f*w,h*(.4f+dy),.45f*w,h*(.98f-dy),.67f*w,h*(.55f+dy))
            cubicTo(.81f*w,h*(.24f+dy),.89f*w,h*(.73f+dy),w,h*(.29f+dy))
            lineTo(w,h)
            close()
        }
    }
    val fills = List(4) { i ->
        Brush.horizontalGradient(listOf(Color.Transparent, c.canvas.copy(.92f),
            lerp(c.canvas,c.primary,.32f-i*.082f),lerp(c.canvas,c.accentGold,.19f-i*.055f)))
    }
    val fade = Brush.verticalGradient(listOf(c.canvas.copy(0f),c.canvas),h*.63f,h)
    val edge = Stroke(.7.dp.toPx())
    onDrawBehind {
        val bounds = androidx.compose.ui.geometry.Size(w,h)
        drawRect(light,size=bounds)
        drawCircle(disk,radius,sun)
        drawCircle(c.accentGold.copy(.29f),radius*1.19f,sun,style=edge)
        hills.forEachIndexed { index, path ->
            drawPath(path,fills[index])
            drawPath(path,c.accentGold.copy(.13f),style=edge)
        }
        drawRect(fade,size=bounds)
    }
}
