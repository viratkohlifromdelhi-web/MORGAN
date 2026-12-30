package com.example.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import com.example.ui.theme.LocalReducedMotion
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Color palette presets tuned to each game's board mood and match outcome.
 */
enum class ConfettiStyle(val palette: List<Color>) {
    GRAND_VICTORY(
        listOf(
            Color(0xFFFFD166), // Gold
            Color(0xFFFF6B6B), // Coral
            Color(0xFF06D6A0), // Emerald
            Color(0xFF4EA8DE), // Sapphire
            Color(0xFFFF9F1C), // Amber
            Color(0xFFF72585), // Magenta
            Color(0xFFFFF8E8)  // Ivory
        )
    ),
    LUDO(
        listOf(
            Color(0xFFFF595E), // Ludo Red
            Color(0xFFFFCA3A), // Ludo Gold
            Color(0xFF3CD98D), // Ludo Green
            Color(0xFF4EA8DE), // Ludo Blue
            Color(0xFFFFF1C1), // Champagne
            Color(0xFFFF9F1C)  // Warm Amber
        )
    ),
    CHESS(
        listOf(
            Color(0xFFFFD166), // Crown Gold
            Color(0xFFFFF3C4), // Champagne
            Color(0xFF7EB4FF), // Royal Blue
            Color(0xFFC6B8FF), // Soft Violet
            Color(0xFF4BE396), // Mint Spark
            Color(0xFFFFF8E8)  // Ivory
        )
    ),
    SNAKES(
        listOf(
            Color(0xFFFFC847), // Marigold
            Color(0xFF3CD98D), // Jungle Mint
            Color(0xFFFF7A59), // Coral
            Color(0xFF56CFE1), // Sky Cyan
            Color(0xFFFF9F1C), // Ladder Amber
            Color(0xFFFFF8E8)  // Ivory
        )
    ),
    DOTS(
        listOf(
            Color(0xFFFF7A59), // Coral
            Color(0xFF4BE396), // Mint
            Color(0xFFFFD166), // Gold
            Color(0xFF7EB4FF), // Cobalt
            Color(0xFFFFE1A8), // Cream
            Color(0xFFF472B6)  // Rose
        )
    ),
    COMPLETION(
        listOf(
            Color(0xFFFFD166), // Champagne Gold
            Color(0xFFFFF4D6), // Warm Ivory
            Color(0xFF93C5FD), // Soft Blue
            Color(0xFF6EE7B7), // Soft Mint
            Color(0xFFFDA4AF)  // Soft Blush
        )
    )
}

private enum class ConfettiShape {
    RIBBON,
    RECTANGLE,
    CIRCLE,
    DIAMOND,
    STAR
}

private class LiveConfettiParticle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val sizePx: Float,
    val aspect: Float,
    var angleDeg: Float,
    val spinDegPerSec: Float,
    var tiltRad: Float,
    val tiltSpeedRadPerSec: Float,
    val swayPhase: Float,
    val swayAmp: Float,
    val swayFreq: Float,
    val color: Color,
    val shape: ConfettiShape,
    var lifeSec: Float,
    val maxLifeSec: Float,
    val drag: Float,
    val gravityScale: Float
)

/**
 * Shared, non-blocking, physics-based 3-wave particle confetti cannon for match victories
 * and game completions. Consumes zero touch events so result buttons stay immediately tappable,
 * and gracefully skips rendering when the user has enabled reduced motion.
 */
@Composable
fun VictoryConfettiCannon(
    triggerKey: Any,
    style: ConfettiStyle = ConfettiStyle.GRAND_VICTORY,
    isBigWin: Boolean = true,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    if (reducedMotion) return

    val density = LocalDensity.current
    val particles = remember(triggerKey) { mutableListOf<LiveConfettiParticle>() }
    var frameTick by remember(triggerKey) { mutableLongStateOf(0L) }

    BoxWithConstraints(modifier = modifier) {
        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        LaunchedEffect(triggerKey, widthPx, heightPx) {
            if (widthPx <= 20f || heightPx <= 20f) return@LaunchedEffect
            particles.clear()
            val rng = Random(triggerKey.hashCode().toLong() xor System.nanoTime())
            val palette = style.palette

            fun randomShape(big: Boolean): ConfettiShape {
                val roll = rng.nextFloat()
                return when {
                    roll < 0.34f -> ConfettiShape.RIBBON
                    roll < 0.58f -> ConfettiShape.RECTANGLE
                    roll < 0.74f -> ConfettiShape.CIRCLE
                    roll < 0.88f -> ConfettiShape.DIAMOND
                    big -> ConfettiShape.STAR
                    else -> ConfettiShape.CIRCLE
                }
            }

            fun spawnCornerBurst(fromLeft: Boolean, count: Int, originYFraction: Float) {
                val ox = if (fromLeft) -8f else widthPx + 8f
                val oy = heightPx * originYFraction
                repeat(count) {
                    val baseDeg = if (fromLeft) -66f + rng.nextFloat() * 44f else -114f - rng.nextFloat() * 44f
                    val rad = baseDeg * (PI / 180.0)
                    val speed = widthPx * (0.68f + rng.nextFloat() * 0.92f)
                    val shape = randomShape(isBigWin)
                    val baseSize = (5.5f + rng.nextFloat() * 7.5f) * density.density
                    particles.add(
                        LiveConfettiParticle(
                            x = ox + (rng.nextFloat() - 0.5f) * 18f,
                            y = oy + (rng.nextFloat() - 0.5f) * 28f,
                            vx = (cos(rad) * speed).toFloat(),
                            vy = (sin(rad) * speed * 1.18f).toFloat() - heightPx * 0.24f,
                            sizePx = baseSize,
                            aspect = if (shape == ConfettiShape.RIBBON) 2.5f + rng.nextFloat() * 1.1f else 1.15f + rng.nextFloat() * 0.55f,
                            angleDeg = rng.nextFloat() * 360f,
                            spinDegPerSec = (rng.nextFloat() - 0.5f) * 520f,
                            tiltRad = rng.nextFloat() * (2f * PI.toFloat()),
                            tiltSpeedRadPerSec = 4.5f + rng.nextFloat() * 8f,
                            swayPhase = rng.nextFloat() * (2f * PI.toFloat()),
                            swayAmp = (18f + rng.nextFloat() * 42f) * density.density,
                            swayFreq = 2.0f + rng.nextFloat() * 3.0f,
                            color = palette[rng.nextInt(palette.size)],
                            shape = shape,
                            lifeSec = 0f,
                            maxLifeSec = 2.8f + rng.nextFloat() * 1.4f,
                            drag = 0.978f - rng.nextFloat() * 0.012f,
                            gravityScale = 0.85f + rng.nextFloat() * 0.35f
                        )
                    )
                }
            }

            fun spawnTopBurst(count: Int) {
                val cx = widthPx * 0.5f
                val cy = heightPx * 0.16f
                repeat(count) {
                    val deg = rng.nextFloat() * 360f
                    val rad = deg * (PI / 180.0)
                    val speed = widthPx * (0.28f + rng.nextFloat() * 0.62f)
                    val shape = randomShape(isBigWin)
                    val baseSize = (5f + rng.nextFloat() * 6.5f) * density.density
                    particles.add(
                        LiveConfettiParticle(
                            x = cx + (rng.nextFloat() - 0.5f) * widthPx * 0.25f,
                            y = cy + (rng.nextFloat() - 0.5f) * 24f,
                            vx = (cos(rad) * speed).toFloat(),
                            vy = (sin(rad) * speed * 0.65f).toFloat() - heightPx * 0.18f,
                            sizePx = baseSize,
                            aspect = if (shape == ConfettiShape.RIBBON) 2.4f else 1.25f,
                            angleDeg = rng.nextFloat() * 360f,
                            spinDegPerSec = (rng.nextFloat() - 0.5f) * 460f,
                            tiltRad = rng.nextFloat() * (2f * PI.toFloat()),
                            tiltSpeedRadPerSec = 5f + rng.nextFloat() * 7f,
                            swayPhase = rng.nextFloat() * (2f * PI.toFloat()),
                            swayAmp = (16f + rng.nextFloat() * 34f) * density.density,
                            swayFreq = 2.2f + rng.nextFloat() * 2.5f,
                            color = palette[rng.nextInt(palette.size)],
                            shape = shape,
                            lifeSec = 0f,
                            maxLifeSec = 2.7f + rng.nextFloat() * 1.4f,
                            drag = 0.968f - rng.nextFloat() * 0.01f,
                            gravityScale = 0.72f + rng.nextFloat() * 0.35f
                        )
                    )
                }
            }

            fun spawnShower(count: Int) {
                repeat(count) {
                    val shape = randomShape(isBigWin)
                    val baseSize = (4.8f + rng.nextFloat() * 6.2f) * density.density
                    particles.add(
                        LiveConfettiParticle(
                            x = rng.nextFloat() * widthPx,
                            y = -18f - rng.nextFloat() * heightPx * 0.22f,
                            vx = (rng.nextFloat() - 0.5f) * widthPx * 0.12f,
                            vy = heightPx * (0.14f + rng.nextFloat() * 0.20f),
                            sizePx = baseSize,
                            aspect = if (shape == ConfettiShape.RIBBON) 2.6f else 1.3f,
                            angleDeg = rng.nextFloat() * 360f,
                            spinDegPerSec = (rng.nextFloat() - 0.5f) * 320f,
                            tiltRad = rng.nextFloat() * (2f * PI.toFloat()),
                            tiltSpeedRadPerSec = 3.5f + rng.nextFloat() * 5.5f,
                            swayPhase = rng.nextFloat() * (2f * PI.toFloat()),
                            swayAmp = (22f + rng.nextFloat() * 44f) * density.density,
                            swayFreq = 1.6f + rng.nextFloat() * 2.4f,
                            color = palette[rng.nextInt(palette.size)],
                            shape = shape,
                            lifeSec = 0f,
                            maxLifeSec = 3.0f + rng.nextFloat() * 1.3f,
                            drag = 0.992f,
                            gravityScale = 0.42f + rng.nextFloat() * 0.22f
                        )
                    )
                }
            }

            // Wave 1: twin corner cannons + overhead pop immediately
            val wave1Side = if (isBigWin) 42 else 26
            spawnCornerBurst(fromLeft = true, count = wave1Side, originYFraction = 0.68f)
            spawnCornerBurst(fromLeft = false, count = wave1Side, originYFraction = 0.68f)
            spawnTopBurst(count = if (isBigWin) 30 else 18)

            var wave2Fired = false
            var wave3Fired = false
            var elapsed = 0f
            var lastNanos = 0L
            val gravity = heightPx * 0.92f
            val totalMaxSec = 5.4f

            while (elapsed < totalMaxSec && (particles.isNotEmpty() || !wave3Fired)) {
                val nowNanos = withFrameNanos { it }
                if (lastNanos == 0L) {
                    lastNanos = nowNanos
                    continue
                }
                val dt = ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.045f)
                lastNanos = nowNanos
                elapsed += dt

                // Wave 2: follow-up lower-side cannons for celebratory punch
                if (!wave2Fired && elapsed >= 0.42f) {
                    wave2Fired = true
                    val wave2Side = if (isBigWin) 26 else 14
                    spawnCornerBurst(fromLeft = true, count = wave2Side, originYFraction = 0.44f)
                    spawnCornerBurst(fromLeft = false, count = wave2Side, originYFraction = 0.44f)
                }

                // Wave 3: gentle sparkling shower from the top edge
                if (!wave3Fired && elapsed >= 0.92f) {
                    wave3Fired = true
                    spawnShower(count = if (isBigWin) 46 else 28)
                }

                val dragFactor = dt * 60f
                val iter = particles.iterator()
                while (iter.hasNext()) {
                    val p = iter.next()
                    p.lifeSec += dt
                    if (p.lifeSec >= p.maxLifeSec || p.y > heightPx + 90f) {
                        iter.remove()
                        continue
                    }
                    val frameDrag = Math.pow(p.drag.toDouble(), dragFactor.toDouble()).toFloat()
                    p.vx *= frameDrag
                    p.vy = (p.vy * frameDrag) + (gravity * p.gravityScale * dt)
                    val flutterVx = sin(p.lifeSec * p.swayFreq + p.swayPhase) * p.swayAmp
                    p.x += (p.vx + flutterVx) * dt
                    p.y += p.vy * dt
                    p.angleDeg += p.spinDegPerSec * dt
                    p.tiltRad += p.tiltSpeedRadPerSec * dt
                }
                frameTick++
            }
            particles.clear()
            frameTick++
            delay(1L)
        }

        val diamondPath = remember { Path() }
        val starPath = remember { Path() }
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Read state tick to invalidate smoothly each frame
            if (frameTick < 0L) return@Canvas
            diamondPath.reset()
            starPath.reset()

            for (i in particles.indices) {
                val p = particles[i]
                val lifeFrac = (p.lifeSec / p.maxLifeSec).coerceIn(0f, 1f)
                val alpha = when {
                    lifeFrac < 0.08f -> (lifeFrac / 0.08f)
                    lifeFrac > 0.72f -> ((1f - lifeFrac) / 0.28f)
                    else -> 1f
                }.coerceIn(0f, 1f)
                if (alpha <= 0.02f) continue

                val shimmerScaleY = (0.28f + 0.72f * kotlin.math.abs(cos(p.tiltRad))).coerceIn(0.24f, 1f)
                val drawColor = p.color.copy(alpha = alpha)

                rotate(degrees = p.angleDeg, pivot = Offset(p.x, p.y)) {
                    when (p.shape) {
                        ConfettiShape.RIBBON -> {
                            val rw = p.sizePx * p.aspect
                            val rh = p.sizePx * 0.42f * shimmerScaleY
                            drawRoundRect(
                                color = drawColor,
                                topLeft = Offset(p.x - rw / 2f, p.y - rh / 2f),
                                size = Size(rw, rh),
                                cornerRadius = CornerRadius(rh * 0.4f, rh * 0.4f)
                            )
                        }
                        ConfettiShape.RECTANGLE -> {
                            val rw = p.sizePx * p.aspect * 0.85f
                            val rh = p.sizePx * 0.78f * shimmerScaleY
                            drawRoundRect(
                                color = drawColor,
                                topLeft = Offset(p.x - rw / 2f, p.y - rh / 2f),
                                size = Size(rw, rh),
                                cornerRadius = CornerRadius(1.5f, 1.5f)
                            )
                        }
                        ConfettiShape.CIRCLE -> {
                            drawCircle(
                                color = drawColor,
                                radius = p.sizePx * 0.46f,
                                center = Offset(p.x, p.y)
                            )
                        }
                        ConfettiShape.DIAMOND -> {
                            val rx = p.sizePx * 0.65f
                            val ry = p.sizePx * 0.85f * shimmerScaleY
                            diamondPath.reset()
                            diamondPath.moveTo(p.x, p.y - ry)
                            diamondPath.lineTo(p.x + rx, p.y)
                            diamondPath.lineTo(p.x, p.y + ry)
                            diamondPath.lineTo(p.x - rx, p.y)
                            diamondPath.close()
                            drawPath(diamondPath, drawColor)
                        }
                        ConfettiShape.STAR -> {
                            val outer = p.sizePx * 0.82f
                            val inner = outer * 0.34f
                            starPath.reset()
                            for (k in 0 until 8) {
                                val r = if (k % 2 == 0) outer else inner
                                val a = (-90.0 + k * 45.0) * (PI / 180.0)
                                val sx = p.x + (cos(a) * r).toFloat()
                                val sy = p.y + (sin(a) * r).toFloat()
                                if (k == 0) starPath.moveTo(sx, sy) else starPath.lineTo(sx, sy)
                            }
                            starPath.close()
                            drawPath(starPath, drawColor)
                        }
                    }
                }
            }
        }
    }
}
