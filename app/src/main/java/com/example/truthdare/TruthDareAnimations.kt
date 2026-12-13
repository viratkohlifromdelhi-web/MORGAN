package com.example.truthdare

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FeedbackManager
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

private val WheelPalette = listOf(
    Color(0xFFE05D38), // Warm Terracotta
    Color(0xFF1F7A6E), // Deep Jade
    Color(0xFFD99326), // Spiced Amber
    Color(0xFF6B5CE7), // Velvet Indigo
    Color(0xFFC84664), // Crimson Rose
    Color(0xFF2B79C2), // Cobalt
    Color(0xFF8C5A3C), // Espresso Roast
    Color(0xFF2E8B57)  // Emerald
)

/**
 * Crisp custom Canvas header emblem combining a split Truth/Dare flame & spinning wheel ring.
 * Shown ONLY in Group Chats (`chat.isGroup == true`).
 */
@Composable
fun TruthDareHeaderEmblem(
    isActive: Boolean,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val infinite = rememberInfiniteTransition(label = "td_emblem_pulse")
    val pulse by infinite.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "td_emblem_pulse_val"
    )
    val emberColor = Color(0xFFFF6A3D)
    val goldColor = Color(0xFFFFC145)
    val tealColor = Color(0xFF2CC5B4)
    val mutedStroke = colors.textSecondary

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f
            val r = minOf(w, h) * 0.44f

            if (isActive) {
                drawCircle(
                    color = emberColor.copy(alpha = 0.24f),
                    radius = r * 1.22f * pulse,
                    center = Offset(cx, cy)
                )
            }

            val strokeW = (w * 0.11f).coerceAtLeast(1.8f)
            val arcTopLeft = Offset(cx - r, cy - r)
            val arcSize = Size(r * 2f, r * 2f)

            drawArc(
                color = if (isActive) tealColor else mutedStroke.copy(alpha = 0.85f),
                startAngle = 98f,
                sweepAngle = 164f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
            drawArc(
                color = if (isActive) emberColor else emberColor.copy(alpha = 0.92f),
                startAngle = -82f,
                sweepAngle = 164f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )

            val flamePath = Path().apply {
                moveTo(cx, cy - r * 0.56f)
                cubicTo(
                    cx + r * 0.42f, cy - r * 0.12f,
                    cx + r * 0.44f, cy + r * 0.46f,
                    cx, cy + r * 0.56f
                )
                cubicTo(
                    cx - r * 0.44f, cy + r * 0.46f,
                    cx - r * 0.42f, cy - r * 0.12f,
                    cx, cy - r * 0.56f
                )
                close()
            }
            drawPath(
                path = flamePath,
                brush = Brush.verticalGradient(
                    colors = if (isActive) listOf(goldColor, emberColor) else listOf(emberColor, Color(0xFFD94A2A))
                )
            )

            drawCircle(
                color = if (isActive) Color(0xFFFFF5D6) else Color(0xFFFFE5B8),
                radius = r * 0.15f,
                center = Offset(cx, cy + r * 0.16f)
            )
        }
    }
}

/**
 * Subtle animated atmospheric radial wash overlaid over the GC feed while Truth & Dare Mode is live.
 */
@Composable
fun TruthDareBackgroundAura(
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "td_bg_aura")
    val shift by infinite.animateFloat(
        initialValue = 0.82f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "td_bg_shift"
    )
    Canvas(modifier = modifier.fillMaxSize()) {
        val topEmber = if (isDark) Color(0xFFFF5A2E).copy(alpha = 0.13f * shift) else Color(0xFFE05D38).copy(alpha = 0.10f * shift)
        val bottomTeal = if (isDark) Color(0xFF1CC5B2).copy(alpha = 0.10f * shift) else Color(0xFF1F7A6E).copy(alpha = 0.08f * shift)

        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(topEmber, Color.Transparent),
                center = Offset(size.width * 0.5f, size.height * 0.08f),
                radius = size.width * 0.95f
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(bottomTeal, Color.Transparent),
                center = Offset(size.width * 0.82f, size.height * 0.92f),
                radius = size.width * 0.85f
            )
        )
    }
}

/**
 * Real 5.2s–6.0s angular-friction physics Spin Wheel driven frame-by-frame via `withFrameNanos`:
 * - Exact synchronized target angle from RTDB so all GC phones land on the exact same performer
 * - Smooth rotational friction deceleration + realistic physical peg-bounce settle at the end
 * - Animated 12-o'clock brass/amber pointer flapper deflects as each rim peg strikes it
 * - Synchronized wooden/plastic peg-tick SoundPool SFX + subtle haptic tick on every slice crossing
 * - Dimmed/desaturated slices with a crisp strikethrough line + ✓ for every completed performer
 */
@Composable
fun TruthDarePhysicsWheel(
    participants: List<TruthDarePlayer>,
    completedPerformers: Set<String>,
    winnerPlayer: TruthDarePlayer?,
    spinStartAtMs: Long,
    spinDurationMs: Long,
    spinStartAngle: Float,
    spinTargetAngle: Float,
    onSpinSettled: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val safePlayers = participants.ifEmpty { listOf(TruthDarePlayer(uid = "p", displayName = "Player")) }
    val sliceAngle = 360f / safePlayers.size.coerceAtLeast(1)
    val clampedDurationMs = spinDurationMs.coerceIn(5_200L, 6_000L)

    var wheelAngle by remember(spinStartAtMs, spinTargetAngle) { mutableFloatStateOf(spinStartAngle) }
    var flapperTiltDeg by remember(spinStartAtMs, spinTargetAngle) { mutableFloatStateOf(0f) }
    var isSettled by remember(spinStartAtMs, spinTargetAngle) { mutableStateOf(false) }

    // Frame-by-frame rotational friction + physical peg-bounce settle engine
    LaunchedEffect(spinStartAtMs, spinTargetAngle, clampedDurationMs, safePlayers.size) {
        isSettled = false
        wheelAngle = spinStartAngle
        flapperTiltDeg = 0f

        val totalDelta = (spinTargetAngle - spinStartAngle).let { delta ->
            if (delta > 360f) delta else 2880f + delta
        }
        val durationSec = clampedDurationMs / 1000.0
        val mainPhaseFrac = 0.935 // 93.5% friction deceleration, 6.5% physical peg-bounce settle
        val bounceOvershootDeg = (sliceAngle * 0.085f).coerceIn(2.6f, 5.4f)

        var startNanos = -1L
        var lastNanos = -1L
        var lastPegIndex = floor(((spinStartAngle + 90f) % 360f + 360f) % 360f / sliceAngle).toInt()
        var lastMonotonicPeg = floor((spinStartAngle + 90f) / sliceAngle).toInt()
        var currentFlapper = 0f

        while (true) {
            val done = withFrameNanos { frameNanos ->
                if (startNanos < 0L) {
                    startNanos = frameNanos - (System.currentTimeMillis() - spinStartAtMs).coerceIn(0L, clampedDurationMs) * 1_000_000L
                    lastNanos = frameNanos
                }
                val elapsedSec = (frameNanos - startNanos) / 1_000_000_000.0
                val dtSec = ((frameNanos - lastNanos) / 1_000_000_000.0).coerceIn(0.0, 0.05)
                lastNanos = frameNanos

                val u = (elapsedSec / durationSec).coerceIn(0.0, 1.0)
                val nextAngle: Float
                val speedFraction: Float

                if (u <= mainPhaseFrac) {
                    val t = u / mainPhaseFrac
                    // Rotational friction curve: strong launch velocity, gradual natural deceleration
                    val eased = 1.0 - (1.0 - t).pow(3.65)
                    val angularVelNormalized = (1.0 - t).pow(2.65)
                    nextAngle = spinStartAngle + (totalDelta + bounceOvershootDeg) * eased.toFloat()
                    speedFraction = angularVelNormalized.toFloat().coerceIn(0f, 1f)
                } else {
                    // Physical peg-bounce settle: rocks gently back into the winning pocket
                    val s = (u - mainPhaseFrac) / (1.0 - mainPhaseFrac)
                    val dampedRock = exp(-4.8 * s) * cos(PI * 1.5 * s)
                    nextAngle = spinTargetAngle + (bounceOvershootDeg * dampedRock).toFloat()
                    speedFraction = 0.05f
                }

                wheelAngle = nextAngle

                // Detect every peg crossing past the 12-o'clock pointer
                val monotonicPeg = floor((nextAngle + 90f) / sliceAngle).toInt()
                val normalizedSlice = floor((((nextAngle + 90f) % 360f) + 360f) % 360f / sliceAngle).toInt()
                if (monotonicPeg != lastMonotonicPeg || normalizedSlice != lastPegIndex) {
                    lastMonotonicPeg = monotonicPeg
                    lastPegIndex = normalizedSlice
                    if (u < 0.96) {
                        FeedbackManager.playWheelPegTick(speedFraction)
                        currentFlapper = -16f - 10f * speedFraction
                    }
                }

                // Spring return for the 12-o'clock flapper pointer
                currentFlapper *= exp(-18.0 * dtSec).toFloat()
                if (kotlin.math.abs(currentFlapper) < 0.2f) currentFlapper = 0f
                flapperTiltDeg = currentFlapper

                u >= 1.0
            }
            if (done) break
        }

        wheelAngle = spinTargetAngle
        flapperTiltDeg = 0f
        isSettled = true
        FeedbackManager.playWheelLandChime()
        delay(900L)
        onSpinSettled()
    }

    val activeTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setShadowLayer(3f, 0f, 1f, android.graphics.Color.argb(140, 0, 0, 0))
        }
    }
    val crossedTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(165, 226, 218, 210)
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
    }
    val strikeLinePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(225, 255, 232, 214)
            strokeCap = Paint.Cap.ROUND
        }
    }

    val remainingCount = safePlayers.count { it.uid !in completedPerformers }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFFFFC145).copy(alpha = 0.16f)
            ) {
                Text(
                    text = if (isSettled) "SELECTED!" else "SPINNING WHEEL",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.8.sp,
                        fontSize = 10.5.sp
                    ),
                    color = Color(0xFFFFC145),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
            Text(
                text = "$remainingCount of ${safePlayers.size} remaining",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp
                ),
                color = colors.textSecondary
            )
        }

        Box(
            modifier = Modifier.size(214.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val diameter = minOf(size.width, size.height) - 22.dp.toPx()
                val radius = diameter / 2f
                val cx = size.width / 2f
                val cy = size.height / 2f + 5.dp.toPx()
                val topLeft = Offset(cx - radius, cy - radius)

                // Outer espresso metallic rim + warm gold trim
                drawCircle(
                    color = Color(0xFF141110),
                    radius = radius + 7.dp.toPx(),
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = Color(0xFFFFC145).copy(alpha = 0.90f),
                    radius = radius + 5.5.dp.toPx(),
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.6.dp.toPx())
                )

                // Rotating wheel body
                rotate(degrees = wheelAngle, pivot = Offset(cx, cy)) {
                    safePlayers.forEachIndexed { idx, player ->
                        val startDeg = idx * sliceAngle
                        val isCrossedOut = player.uid in completedPerformers
                        val isWinnerHighlight = isSettled && winnerPlayer?.uid == player.uid
                        val baseColor = WheelPalette[idx % WheelPalette.size]
                        val wedgeColor = when {
                            isCrossedOut -> Color(0xFF3A3431)
                            isWinnerHighlight -> baseColor
                            else -> baseColor
                        }

                        drawArc(
                            color = wedgeColor,
                            startAngle = startDeg,
                            sweepAngle = sliceAngle,
                            useCenter = true,
                            topLeft = topLeft,
                            size = Size(diameter, diameter)
                        )

                        if (isCrossedOut) {
                            // Subtle dark wash over completed player's slice
                            drawArc(
                                color = Color.Black.copy(alpha = 0.32f),
                                startAngle = startDeg,
                                sweepAngle = sliceAngle,
                                useCenter = true,
                                topLeft = topLeft,
                                size = Size(diameter, diameter)
                            )
                        } else if (isWinnerHighlight) {
                            // Celebratory gold shimmer overlay on the landed winner slice
                            drawArc(
                                color = Color(0xFFFFF3C4).copy(alpha = 0.24f),
                                startAngle = startDeg,
                                sweepAngle = sliceAngle,
                                useCenter = true,
                                topLeft = topLeft,
                                size = Size(diameter, diameter)
                            )
                        }

                        // Crisp radial spoke
                        val rad = startDeg * PI / 180.0
                        drawLine(
                            color = if (isCrossedOut) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.40f),
                            start = Offset(cx, cy),
                            end = Offset(
                                cx + (radius * cos(rad)).toFloat(),
                                cy + (radius * sin(rad)).toFloat()
                            ),
                            strokeWidth = 1.5.dp.toPx()
                        )

                        // Player label along segment bisector
                        val midDeg = startDeg + sliceAngle / 2f
                        val midRad = midDeg * PI / 180.0
                        val labelRadius = radius * 0.62f
                        val lx = cx + (labelRadius * cos(midRad)).toFloat()
                        val ly = cy + (labelRadius * sin(midRad)).toFloat()
                        val labelSizePx = (if (safePlayers.size <= 5) 12.sp else if (safePlayers.size <= 8) 10.sp else 8.8.sp).toPx()
                        val paint = if (isCrossedOut) crossedTextPaint else activeTextPaint
                        paint.textSize = labelSizePx
                        val label = if (isCrossedOut) {
                            "${player.shortFirstName.take(7)} ✓"
                        } else {
                            player.shortFirstName.take(9)
                        }
                        val measuredW = paint.measureText(label)

                        drawContext.canvas.nativeCanvas.save()
                        drawContext.canvas.nativeCanvas.rotate(midDeg + 90f, lx, ly)
                        val baselineY = ly + labelSizePx * 0.35f
                        drawContext.canvas.nativeCanvas.drawText(label, lx, baselineY, paint)
                        if (isCrossedOut) {
                            // Crisp explicit strikethrough line across completed player's name
                            strikeLinePaint.strokeWidth = 1.6.dp.toPx()
                            drawContext.canvas.nativeCanvas.drawLine(
                                lx - measuredW * 0.54f,
                                ly,
                                lx + measuredW * 0.54f,
                                ly,
                                strikeLinePaint
                            )
                        }
                        drawContext.canvas.nativeCanvas.restore()

                        // Brass peg on rim boundary
                        drawCircle(
                            color = Color(0xFFFFF3C4),
                            radius = 2.8.dp.toPx(),
                            center = Offset(
                                cx + ((radius - 3.dp.toPx()) * cos(rad)).toFloat(),
                                cy + ((radius - 3.dp.toPx()) * sin(rad)).toFloat()
                            )
                        )
                    }
                }

                // Center hub medallion
                drawCircle(
                    color = Color(0xFF1B1715),
                    radius = 20.dp.toPx(),
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = Color(0xFFFFC145),
                    radius = 20.dp.toPx(),
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.2.dp.toPx())
                )
                drawCircle(
                    color = Color(0xFFFF6A3D),
                    radius = 8.dp.toPx(),
                    center = Offset(cx, cy)
                )

                // Top 12-o'clock physical peg flapper pointer (deflects dynamically on each peg hit)
                val pointerPivot = Offset(cx, cy - radius - 9.dp.toPx())
                rotate(degrees = flapperTiltDeg, pivot = pointerPivot) {
                    val pointerPath = Path().apply {
                        moveTo(cx, cy - radius + 11.dp.toPx())
                        lineTo(cx - 10.5.dp.toPx(), cy - radius - 10.dp.toPx())
                        lineTo(cx + 10.5.dp.toPx(), cy - radius - 10.dp.toPx())
                        close()
                    }
                    drawPath(path = pointerPath, color = Color(0xFFFFC145))
                    drawPath(
                        path = pointerPath,
                        color = Color(0xFF141110),
                        style = Stroke(width = 1.8.dp.toPx())
                    )
                    drawCircle(
                        color = Color(0xFFE05D38),
                        radius = 3.2.dp.toPx(),
                        center = Offset(cx, cy - radius - 5.dp.toPx())
                    )
                }
            }
        }

        Text(
            text = if (isSettled && winnerPlayer != null) {
                "Landed on ${winnerPlayer.mentionHandle}!"
            } else {
                "Ticking through the group…"
            },
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            ),
            color = if (isSettled) Color(0xFFFFC145) else colors.textSecondary,
            textAlign = TextAlign.Center
        )
    }
}
