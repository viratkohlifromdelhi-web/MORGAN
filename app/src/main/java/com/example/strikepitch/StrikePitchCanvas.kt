package com.example.strikepitch

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.nothingTokensFor
import com.example.ui.theme.withTabularDigits
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private const val TWO_PI_FIFTH = (2.0 * PI / 5.0).toFloat()

/**
 * Hardware-accelerated 60fps Jetpack Compose Canvas for **Strike Pitch** with low-latency
 * pointer tracking, cached procedural stadium turf, diamond-mesh goals, beveled arcade strikers,
 * and Guest perspective mirroring (so both Host and Guest always defend bottom and attack upward).
 */
@Composable
fun StrikePitchBoardCanvas(
    snapshot: StrikePitchSnapshot,
    stadium: StrikePitchStadium,
    bottomKit: StrikePitchKitStyle,
    topKit: StrikePitchKitStyle,
    isGuestPerspective: Boolean,
    isPaused: Boolean,
    onPointerUpdate: (canonicalX: Float, canonicalY: Float, active: Boolean) -> Unit,
    onDoubleTapDash: () -> Unit,
    onTopPointerUpdate: ((canonicalX: Float, canonicalY: Float, active: Boolean) -> Unit)? = null,
    onTopDoubleTapDash: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val isNothing = colors.isNothing
    val nothingTokens = nothingTokensFor(colors.isDark)

    val latestPointerUpdate by rememberUpdatedState(onPointerUpdate)
    val latestDash by rememberUpdatedState(onDoubleTapDash)
    val latestTopPointerUpdate by rememberUpdatedState(onTopPointerUpdate)
    val latestTopDash by rememberUpdatedState(onTopDoubleTapDash)
    val latestGuest by rememberUpdatedState(isGuestPerspective)
    val latestPaused by rememberUpdatedState(isPaused)

    // Hoisted reusable scratch objects & strokes for zero per-frame allocations at 60fps.
    val pentPath = remember { Path() }
    val spinDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f) }

    // Preallocated ring buffer for hit/miss impact sparks (zero GC allocs during 60fps play).
    val sparkCap = 18
    val sparkX = remember { FloatArray(sparkCap) }
    val sparkY = remember { FloatArray(sparkCap) }
    val sparkVx = remember { FloatArray(sparkCap) }
    val sparkVy = remember { FloatArray(sparkCap) }
    val sparkLife = remember { FloatArray(sparkCap) } // 1f -> 0f
    val sparkKind = remember { IntArray(sparkCap) } // 0 = hit accent, 1 = miss amber/red
    val sparkCursor = remember { intArrayOf(0) }
    val prevBallVel = remember { floatArrayOf(0f, 0f, 0f) } // vx, vy, initialized(0/1)

    androidx.compose.runtime.LaunchedEffect(snapshot.seq) {
        val vx = snapshot.ballVx
        val vy = snapshot.ballVy
        if (prevBallVel[2] == 0f) {
            prevBallVel[0] = vx
            prevBallVel[1] = vy
            prevBallVel[2] = 1f
            return@LaunchedEffect
        }
        val dvx = vx - prevBallVel[0]
        val dvy = vy - prevBallVel[1]
        val deltaSq = dvx * dvx + dvy * dvy
        prevBallVel[0] = vx
        prevBallVel[1] = vy

        // Decay existing sparks smoothly per physics snapshot tick.
        for (i in 0 until sparkCap) {
            if (sparkLife[i] > 0f) {
                sparkX[i] += sparkVx[i]
                sparkY[i] += sparkVy[i]
                sparkVx[i] *= 0.88f
                sparkVy[i] *= 0.88f
                sparkLife[i] = (sparkLife[i] - 0.14f).coerceAtLeast(0f)
            }
        }

        // Spawn crisp radial sparks on strong impacts (striker hit, wall bank, or near-goal miss).
        if (deltaSq > 160_000f && snapshot.goalCelebrationTimer <= 0f) {
            val nearGoalLine = snapshot.ballY <= 48f || snapshot.ballY >= StrikePitchPhysicsConstants.PITCH_H - 48f
            val outsideMouth = snapshot.ballX < StrikePitchPhysicsConstants.GOAL_LEFT || snapshot.ballX > StrikePitchPhysicsConstants.GOAL_RIGHT
            val isMiss = nearGoalLine && outsideMouth
            val burstCount = if (isMiss) 8 else 6
            val baseAngle = kotlin.math.atan2(dvy, dvx)
            for (k in 0 until burstCount) {
                val idx = sparkCursor[0] % sparkCap
                sparkCursor[0]++
                val spread = (k - burstCount / 2f) * 0.48f + ((snapshot.seq + k) % 3) * 0.12f
                val angle = baseAngle + spread
                val spd = if (isMiss) (4.5f + (k % 3) * 1.6f) else (3.6f + (k % 3) * 1.4f)
                sparkX[idx] = snapshot.ballX
                sparkY[idx] = snapshot.ballY
                sparkVx[idx] = cos(angle) * spd
                sparkVy[idx] = sin(angle) * spd
                sparkLife[idx] = 1f
                sparkKind[idx] = if (isMiss) 1 else 0
            }
        }
    }

    // Precomputed local-origin radial gradients applied via DrawScope.withTransform { translate(...) }.
    val ballSphereBrush = remember {
        Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to Color(0xFFFFFFFF),
                0.55f to Color(0xFFE5EAF0),
                0.86f to Color(0xFFB5C0CE),
                1.0f to Color(0xFF8391A4)
            ),
            center = Offset(-0.28f, -0.28f),
            radius = 1.25f
        )
    }

    val topPrimary = remember(topKit.primaryHex) { Color(topKit.primaryHex) }
    val topSecondary = remember(topKit.secondaryHex) { Color(topKit.secondaryHex) }
    val botPrimary = remember(bottomKit.primaryHex) { Color(bottomKit.primaryHex) }
    val botSecondary = remember(bottomKit.secondaryHex) { Color(bottomKit.secondaryHex) }
    val accentColor = remember(stadium.accentHex) { Color(stadium.accentHex) }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val ratio = StrikePitchPhysicsConstants.PITCH_W / StrikePitchPhysicsConstants.PITCH_H
        val fitModifier = if (maxWidth / maxHeight < ratio) {
            Modifier
                .fillMaxSize()
                .aspectRatio(ratio, matchHeightConstraintsFirst = false)
        } else {
            Modifier
                .fillMaxHeight()
                .aspectRatio(ratio, matchHeightConstraintsFirst = true)
        }

        val frameBorderColor = if (isNothing) nothingTokens.hairlineStrong else accentColor.copy(alpha = 0.55f)
        val arenaShape = RoundedCornerShape(22.dp)

        Box(
            modifier = fitModifier
                .clip(arenaShape)
                .border(2.dp, frameBorderColor, arenaShape)
                .background(Color(stadium.turfHex))
                .drawWithCache {
                    // Static stadium layer baked once per `(size, stadium, topKit, bottomKit)` resize.
                    val scaleX = size.width / StrikePitchPhysicsConstants.PITCH_W
                    val scaleY = size.height / StrikePitchPhysicsConstants.PITCH_H
                    val turf = Color(stadium.turfHex)
                    val turfAlt = Color(stadium.turfAltHex)
                    val lineColor = when (stadium) {
                        StrikePitchStadium.NEON -> accentColor.copy(alpha = 0.62f)
                        StrikePitchStadium.STREET -> Color(0xFFFFEDD5).copy(alpha = 0.48f)
                        StrikePitchStadium.CHAMPIONS -> Color.White.copy(alpha = 0.56f)
                    }
                    val pad = 4f * scaleX
                    val lineW = 2.2.dp.toPx()
                    val lineStroke = Stroke(width = lineW)
                    val fineStroke = Stroke(width = 1.dp.toPx())
                    val rimStroke = Stroke(width = 5.dp.toPx())

                    val floodlightBrush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.11f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.34f)
                        ),
                        center = Offset(size.width / 2f, size.height / 2f),
                        radius = size.maxDimension * 0.72f
                    )
                    val stadiumRimBrush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.32f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.32f)
                        )
                    )

                    val goalL = StrikePitchPhysicsConstants.GOAL_LEFT * scaleX
                    val goalR = StrikePitchPhysicsConstants.GOAL_RIGHT * scaleX
                    val goalW = goalR - goalL
                    val goalGlowH = 20.dp.toPx()
                    val netDepth = 13.dp.toPx()

                    val topGoalGlow = Brush.verticalGradient(
                        colors = listOf(topPrimary.copy(alpha = 0.46f), Color.Black.copy(alpha = 0.18f), Color.Transparent),
                        startY = 0f,
                        endY = goalGlowH
                    )
                    val botGoalGlow = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.18f), botPrimary.copy(alpha = 0.46f)),
                        startY = size.height - goalGlowH,
                        endY = size.height
                    )

                    // Precompute diamond cross-hatch goal net paths once.
                    val netPath = Path().apply {
                        val step = (goalW / 12f).coerceAtLeast(8f)
                        var x = goalL - netDepth
                        while (x <= goalR + netDepth) {
                            // Top net diagonals clipped to goal mouth
                            val x1a = x.coerceIn(goalL, goalR)
                            val y1a = (x1a - x).coerceIn(0f, netDepth)
                            val x1b = (x + netDepth).coerceIn(goalL, goalR)
                            val y1b = (x1b - x).coerceIn(0f, netDepth)
                            if (x1b > x1a) {
                                moveTo(x1a, y1a)
                                lineTo(x1b, y1b)
                            }
                            val x2a = x.coerceIn(goalL, goalR)
                            val y2a = (x + netDepth - x2a).coerceIn(0f, netDepth)
                            val x2b = (x + netDepth).coerceIn(goalL, goalR)
                            val y2b = (x + netDepth - x2b).coerceIn(0f, netDepth)
                            if (x2b > x2a) {
                                moveTo(x2a, y2a)
                                lineTo(x2b, y2b)
                            }
                            // Bottom net diagonals
                            if (x1b > x1a) {
                                moveTo(x1a, size.height - y1a)
                                lineTo(x1b, size.height - y1b)
                            }
                            if (x2b > x2a) {
                                moveTo(x2a, size.height - y2a)
                                lineTo(x2b, size.height - y2b)
                            }
                            x += step
                        }
                        // Horizontal backing cords
                        for (row in 1..2) {
                            val dy = netDepth * (row / 3f)
                            moveTo(goalL, dy)
                            lineTo(goalR, dy)
                            moveTo(goalL, size.height - dy)
                            lineTo(goalR, size.height - dy)
                        }
                    }

                    // Cached directional turf mowing grain & fine grass noise lines.
                    val grainPath = Path().apply {
                        val grainStep = 16.dp.toPx().coerceAtLeast(10f)
                        var gx = 0f
                        while (gx < size.width) {
                            moveTo(gx, 0f)
                            lineTo(gx, size.height)
                            gx += grainStep
                        }
                    }

                    val goalPosts = listOf(
                        Offset(goalL, 4f * scaleY),
                        Offset(goalR, 4f * scaleY),
                        Offset(goalL, size.height - 4f * scaleY),
                        Offset(goalR, size.height - 4f * scaleY)
                    )
                    val streetBumpers = if (stadium == StrikePitchStadium.STREET) {
                        listOf(
                            Offset(16f * scaleX, size.height / 2f),
                            Offset(size.width - 16f * scaleX, size.height / 2f)
                        )
                    } else emptyList()
                    val neonBumpers = if (stadium == StrikePitchStadium.NEON) {
                        val offX = 28f * scaleX
                        val offY = 28f * scaleY
                        listOf(
                            Offset(offX, offY),
                            Offset(size.width - offX, offY),
                            Offset(offX, size.height - offY),
                            Offset(size.width - offX, size.height - offY)
                        )
                    } else emptyList()

                    val boxW = 198f * scaleX
                    val boxH = 74f * scaleY
                    val smallBoxW = 126f * scaleX
                    val smallBoxH = 30f * scaleY
                    val cornerArcR = 24f * scaleX
                    val cornerArcSize = Size(cornerArcR * 2f, cornerArcR * 2f)
                    val penaltyArcR = 32f * scaleX
                    val penaltyArcSize = Size(penaltyArcR * 2f, penaltyArcR * 2f)
                    val penSpotOffsetY = 54f * scaleY
                    val penTopRect = Rect(
                        left = size.width / 2f - penaltyArcR,
                        top = pad + penSpotOffsetY - penaltyArcR,
                        right = size.width / 2f + penaltyArcR,
                        bottom = pad + penSpotOffsetY + penaltyArcR
                    )
                    val penBotRect = Rect(
                        left = size.width / 2f - penaltyArcR,
                        top = size.height - pad - penSpotOffsetY - penaltyArcR,
                        right = size.width / 2f + penaltyArcR,
                        bottom = size.height - pad - penSpotOffsetY + penaltyArcR
                    )
                    val bumperStroke = Stroke(width = 2.5.dp.toPx())
                    val postR = 6.8f * scaleX
                    val postInnerR = 3.6f * scaleX
                    val cornerRadiusPx = StrikePitchPhysicsConstants.CORNER_RADIUS * scaleX

                    onDrawBehind {
                        // 1. Alternating horizontal pitch mowing bands + subtle directional grass grain
                        val stripeCount = 10
                        val stripeH = size.height / stripeCount
                        for (i in 0 until stripeCount) {
                            drawRect(
                                color = if (i % 2 == 0) turf else turfAlt,
                                topLeft = Offset(0f, i * stripeH),
                                size = Size(size.width, stripeH + 1f)
                            )
                        }
                        // Crisp blade grain overlay (barely-there tactile sheen)
                        drawPath(
                            path = grainPath,
                            color = Color.White.copy(alpha = if (stadium == StrikePitchStadium.NEON) 0.025f else 0.03f),
                            style = fineStroke
                        )

                        // 2. Floodlight vignette & recessed stadium wall rim
                        drawRect(brush = floodlightBrush)
                        drawRect(brush = stadiumRimBrush)

                        // 3. Field lines (border, halfway, center circle, penalty boxes, D-arcs, corner arcs)
                        drawRoundRect(
                            color = lineColor,
                            topLeft = Offset(pad, pad),
                            size = Size(size.width - pad * 2f, size.height - pad * 2f),
                            cornerRadius = CornerRadius(cornerRadiusPx, StrikePitchPhysicsConstants.CORNER_RADIUS * scaleY),
                            style = lineStroke
                        )
                        // Recessed bevel rim just inside touchlines
                        drawRoundRect(
                            color = Color.Black.copy(alpha = 0.24f),
                            topLeft = Offset(0f, 0f),
                            size = size,
                            cornerRadius = CornerRadius(22.dp.toPx(), 22.dp.toPx()),
                            style = rimStroke
                        )
                        drawLine(
                            color = lineColor,
                            start = Offset(pad, size.height / 2f),
                            end = Offset(size.width - pad, size.height / 2f),
                            strokeWidth = lineW
                        )
                        drawCircle(
                            color = lineColor,
                            radius = 52f * scaleX,
                            center = Offset(size.width / 2f, size.height / 2f),
                            style = lineStroke
                        )
                        drawCircle(
                            color = lineColor,
                            radius = 4.dp.toPx(),
                            center = Offset(size.width / 2f, size.height / 2f)
                        )

                        // Penalty & 6-yard boxes
                        drawRect(
                            color = lineColor.copy(alpha = 0.78f),
                            topLeft = Offset((size.width - boxW) / 2f, pad),
                            size = Size(boxW, boxH),
                            style = lineStroke
                        )
                        drawRect(
                            color = lineColor.copy(alpha = 0.56f),
                            topLeft = Offset((size.width - smallBoxW) / 2f, pad),
                            size = Size(smallBoxW, smallBoxH),
                            style = lineStroke
                        )
                        drawRect(
                            color = lineColor.copy(alpha = 0.78f),
                            topLeft = Offset((size.width - boxW) / 2f, size.height - pad - boxH),
                            size = Size(boxW, boxH),
                            style = lineStroke
                        )
                        drawRect(
                            color = lineColor.copy(alpha = 0.56f),
                            topLeft = Offset((size.width - smallBoxW) / 2f, size.height - pad - smallBoxH),
                            size = Size(smallBoxW, smallBoxH),
                            style = lineStroke
                        )
                        // Penalty spots & D-arcs
                        drawCircle(lineColor.copy(alpha = 0.85f), radius = 3.dp.toPx(), center = Offset(size.width / 2f, pad + penSpotOffsetY))
                        drawCircle(lineColor.copy(alpha = 0.85f), radius = 3.dp.toPx(), center = Offset(size.width / 2f, size.height - pad - penSpotOffsetY))
                        drawArc(
                            color = lineColor.copy(alpha = 0.65f),
                            startAngle = 35f,
                            sweepAngle = 110f,
                            useCenter = false,
                            topLeft = penTopRect.topLeft,
                            size = penaltyArcSize,
                            style = lineStroke
                        )
                        drawArc(
                            color = lineColor.copy(alpha = 0.65f),
                            startAngle = 215f,
                            sweepAngle = 110f,
                            useCenter = false,
                            topLeft = penBotRect.topLeft,
                            size = penaltyArcSize,
                            style = lineStroke
                        )
                        // Corner arcs
                        drawArc(lineColor.copy(alpha = 0.55f), 0f, 90f, false, Offset(pad - cornerArcR, pad - cornerArcR), cornerArcSize, style = lineStroke)
                        drawArc(lineColor.copy(alpha = 0.55f), 90f, 90f, false, Offset(size.width - pad - cornerArcR, pad - cornerArcR), cornerArcSize, style = lineStroke)
                        drawArc(lineColor.copy(alpha = 0.55f), 270f, 90f, false, Offset(pad - cornerArcR, size.height - pad - cornerArcR), cornerArcSize, style = lineStroke)
                        drawArc(lineColor.copy(alpha = 0.55f), 180f, 90f, false, Offset(size.width - pad - cornerArcR, size.height - pad - cornerArcR), cornerArcSize, style = lineStroke)

                        // 4. Goal Mouth Shadow, Diamond Cross-Hatch Netting & Crossbar
                        drawRect(brush = topGoalGlow, topLeft = Offset(goalL, 0f), size = Size(goalW, goalGlowH))
                        drawRect(brush = botGoalGlow, topLeft = Offset(goalL, size.height - goalGlowH), size = Size(goalW, goalGlowH))
                        drawRect(Color.Black.copy(alpha = 0.30f), topLeft = Offset(goalL, 0f), size = Size(goalW, netDepth * 0.45f))
                        drawRect(Color.Black.copy(alpha = 0.30f), topLeft = Offset(goalL, size.height - netDepth * 0.45f), size = Size(goalW, netDepth * 0.45f))
                        drawPath(path = netPath, color = Color.White.copy(alpha = 0.28f), style = fineStroke)

                        drawLine(topPrimary, Offset(goalL, 3.dp.toPx()), Offset(goalR, 3.dp.toPx()), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
                        drawLine(Color.White.copy(alpha = 0.35f), Offset(goalL, 2.dp.toPx()), Offset(goalR, 2.dp.toPx()), strokeWidth = 1.2.dp.toPx(), cap = StrokeCap.Round)
                        drawLine(botPrimary, Offset(goalL, size.height - 3.dp.toPx()), Offset(goalR, size.height - 3.dp.toPx()), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
                        drawLine(Color.White.copy(alpha = 0.35f), Offset(goalL, size.height - 4.dp.toPx()), Offset(goalR, size.height - 4.dp.toPx()), strokeWidth = 1.2.dp.toPx(), cap = StrokeCap.Round)

                        // Beveled metallic goal posts with contact shadow & specular glint
                        for (i in goalPosts.indices) {
                            val post = goalPosts[i]
                            drawCircle(Color.Black.copy(alpha = 0.42f), radius = postR + 1f, center = Offset(post.x + 1.5f, post.y + 2f))
                            drawCircle(Color(0xFFD8DEE8), radius = postR, center = post)
                            drawCircle(Color.White, radius = postR * 0.85f, center = Offset(post.x - postR * 0.12f, post.y - postR * 0.12f))
                            drawCircle(accentColor, radius = postInnerR, center = post)
                            drawCircle(Color.White.copy(alpha = 0.72f), radius = postInnerR * 0.38f, center = Offset(post.x - postInnerR * 0.35f, post.y - postInnerR * 0.35f))
                        }

                        // 5. Stadium Deflectors
                        for (i in streetBumpers.indices) {
                            val post = streetBumpers[i]
                            drawCircle(Color.Black.copy(alpha = 0.35f), radius = 12f * scaleX, center = Offset(post.x + 1.5f, post.y + 2.5f))
                            drawCircle(Color(0xFFFB923C).copy(alpha = 0.3f), radius = 15f * scaleX, center = post)
                            drawCircle(Color(0xFFFDBA74), radius = 11f * scaleX, center = post)
                            drawCircle(Color(0xFF431407), radius = 5f * scaleX, center = post)
                            drawCircle(Color.White.copy(alpha = 0.5f), radius = 2.2f * scaleX, center = Offset(post.x - 3f * scaleX, post.y - 3f * scaleX))
                        }
                        for (i in neonBumpers.indices) {
                            val post = neonBumpers[i]
                            drawCircle(Color.Black.copy(alpha = 0.35f), radius = 13f * scaleX, center = Offset(post.x + 1f, post.y + 2f))
                            drawCircle(Color(0xFF38BDF8).copy(alpha = 0.25f), radius = 17f * scaleX, center = post)
                            drawCircle(Color(0xFF38BDF8), radius = 12f * scaleX, center = post, style = bumperStroke)
                            drawCircle(Color(0xFFE0F2FE), radius = 5f * scaleX, center = post)
                        }
                    }
                }
                .testTag("strike_pitch_canvas")
        ) {
            val localDensity = androidx.compose.ui.platform.LocalDensity.current
            val ballRimStroke = remember(localDensity) { with(localDensity) { Stroke(width = 1.6.dp.toPx()) } }
            val orbRingStroke = remember(localDensity) { with(localDensity) { Stroke(width = 2.5.dp.toPx()) } }
            val dashReadyStroke = remember(localDensity) { with(localDensity) { Stroke(width = 2.dp.toPx()) } }
            val spinRingStroke = remember(localDensity, spinDashEffect) {
                with(localDensity) { Stroke(width = 2.dp.toPx(), pathEffect = spinDashEffect) }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(onTopPointerUpdate != null) {
                        val isSplitLocal = latestTopPointerUpdate != null
                        if (!isSplitLocal) {
                            var lastTapMs = 0L
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (latestPaused) return@awaitEachGesture
                                val now = System.currentTimeMillis()
                                if (now - lastTapMs <= 260L) {
                                    latestDash()
                                    lastTapMs = 0L
                                } else {
                                    lastTapMs = now
                                }

                                fun dispatchTouch(pos: Offset, active: Boolean) {
                                    val sx = (pos.x / size.width.coerceAtLeast(1)) * StrikePitchPhysicsConstants.PITCH_W
                                    val sy = (pos.y / size.height.coerceAtLeast(1)) * StrikePitchPhysicsConstants.PITCH_H
                                    val (cx, cy) = StrikePitchEngine.toHostCoords(sx, sy, latestGuest)
                                    latestPointerUpdate(cx, cy, active)
                                }

                                dispatchTouch(down.position, true)
                                down.consume()

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                                    if (change == null || !change.pressed) {
                                        if (change != null) dispatchTouch(change.position, false)
                                        break
                                    }
                                    dispatchTouch(change.position, true)
                                    change.consume()
                                }
                            }
                        } else {
                            var lastBottomTapMs = 0L
                            var lastTopTapMs = 0L
                            val pointerIsTop = mutableMapOf<Long, Boolean>()
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (latestPaused) continue
                                    val halfY = size.height / 2f
                                    val w = size.width.coerceAtLeast(1).toFloat()
                                    val h = size.height.coerceAtLeast(1).toFloat()
                                    val now = System.currentTimeMillis()

                                    for (change in event.changes) {
                                        val pid = change.id.value
                                        val isNewDown = !pointerIsTop.containsKey(pid) && change.pressed
                                        if (isNewDown) {
                                            val isTop = change.position.y < halfY
                                            pointerIsTop[pid] = isTop
                                            if (isTop) {
                                                if (now - lastTopTapMs <= 260L) {
                                                    latestTopDash?.invoke()
                                                    lastTopTapMs = 0L
                                                } else {
                                                    lastTopTapMs = now
                                                }
                                            } else {
                                                if (now - lastBottomTapMs <= 260L) {
                                                    latestDash()
                                                    lastBottomTapMs = 0L
                                                } else {
                                                    lastBottomTapMs = now
                                                }
                                            }
                                        }
                                        val isTop = pointerIsTop[pid] ?: (change.position.y < halfY)
                                        val cx = (change.position.x / w) * StrikePitchPhysicsConstants.PITCH_W
                                        val cy = (change.position.y / h) * StrikePitchPhysicsConstants.PITCH_H
                                        if (change.pressed) {
                                            if (isTop) latestTopPointerUpdate?.invoke(cx, cy, true)
                                            else latestPointerUpdate(cx, cy, true)
                                        } else {
                                            if (isTop) latestTopPointerUpdate?.invoke(cx, cy, false)
                                            else latestPointerUpdate(cx, cy, false)
                                            pointerIsTop.remove(pid)
                                        }
                                        change.consume()
                                    }
                                }
                            }
                        }
                    }
            ) {
                val scaleX = size.width / StrikePitchPhysicsConstants.PITCH_W
                val scaleY = size.height / StrikePitchPhysicsConstants.PITCH_H
                val densityPx = density

                fun mapX(cx: Float): Float =
                    (if (isGuestPerspective) StrikePitchPhysicsConstants.PITCH_W - cx else cx) * scaleX

                fun mapY(cy: Float): Float =
                    (if (isGuestPerspective) StrikePitchPhysicsConstants.PITCH_H - cy else cy) * scaleY

                val goalL = StrikePitchPhysicsConstants.GOAL_LEFT * scaleX
                val goalR = StrikePitchPhysicsConstants.GOAL_RIGHT * scaleX

                // 6. Active Goal Barriers (Arcade Power-Up)
                val myBarrier = if (isGuestPerspective) snapshot.p2BarrierTimer else snapshot.p1BarrierTimer
                val oppBarrier = if (isGuestPerspective) snapshot.p1BarrierTimer else snapshot.p2BarrierTimer
                if (myBarrier > 0f) {
                    drawLine(
                        color = Color(0xFF4ADE80),
                        start = Offset(goalL - 6f * scaleX, size.height - 20f * scaleY),
                        end = Offset(goalR + 6f * scaleX, size.height - 20f * scaleY),
                        strokeWidth = 6f * densityPx,
                        cap = StrokeCap.Round
                    )
                }
                if (oppBarrier > 0f) {
                    drawLine(
                        color = Color(0xFF4ADE80),
                        start = Offset(goalL - 6f * scaleX, 20f * scaleY),
                        end = Offset(goalR + 6f * scaleX, 20f * scaleY),
                        strokeWidth = 6f * densityPx,
                        cap = StrokeCap.Round
                    )
                }

                // 7. Arcade Power-Up Orb
                snapshot.orb?.let { orb ->
                    val ox = mapX(orb.x)
                    val oy = mapY(orb.y)
                    val orbColor = Color(orb.type.accentHex)
                    val pulse = 1f + 0.16f * sin(orb.pulsePhase)
                    drawCircle(orbColor.copy(alpha = 0.24f), radius = 22f * scaleX * pulse, center = Offset(ox, oy))
                    drawCircle(Color(0xFF0F172A), radius = 14f * scaleX, center = Offset(ox, oy))
                    drawCircle(orbColor, radius = 14f * scaleX, center = Offset(ox, oy), style = orbRingStroke)
                    drawCircle(orbColor, radius = 5.5f * scaleX, center = Offset(ox, oy))
                }

                // 8. Ball Motion / Goal Replay Trail
                val trail = snapshot.replayTrail
                if (trail.size >= 2) {
                    val isReplay = snapshot.goalCelebrationTimer > 0f
                    val trailColor = if (isReplay) Color(0xFFFBBF24) else accentColor
                    for (i in 1 until trail.size) {
                        val frac = i.toFloat() / trail.size.toFloat()
                        val a = Offset(mapX(trail[i - 1].x), mapY(trail[i - 1].y))
                        val b = Offset(mapX(trail[i].x), mapY(trail[i].y))
                        drawLine(
                            color = trailColor.copy(alpha = frac * (if (isReplay) 0.85f else 0.40f)),
                            start = a,
                            end = b,
                            strokeWidth = (StrikePitchPhysicsConstants.BALL_RADIUS * 1.4f * frac * scaleX).coerceAtLeast(2f),
                            cap = StrokeCap.Round
                        )
                    }
                }

                // 9. Beveled Arcade/Carrom Disc Strikers
                val botCanonicalIsP1 = !isGuestPerspective
                val botX = mapX(if (botCanonicalIsP1) snapshot.p1X else snapshot.p2X)
                val botY = mapY(if (botCanonicalIsP1) snapshot.p1Y else snapshot.p2Y)
                val botBig = (if (botCanonicalIsP1) snapshot.p1BigTimer else snapshot.p2BigTimer) > 0f
                val botFrozen = (if (botCanonicalIsP1) snapshot.p1FreezeTimer else snapshot.p2FreezeTimer) > 0f
                val botDash = (if (botCanonicalIsP1) snapshot.p1DashTimer else snapshot.p2DashTimer) > 0f
                val botTurbo = (if (botCanonicalIsP1) snapshot.p1TurboTimer else snapshot.p2TurboTimer) > 0f
                val botDashReady = (if (botCanonicalIsP1) snapshot.p1DashCharge else snapshot.p2DashCharge) >= 1f

                val topX = mapX(if (botCanonicalIsP1) snapshot.p2X else snapshot.p1X)
                val topY = mapY(if (botCanonicalIsP1) snapshot.p2Y else snapshot.p1Y)
                val topBig = (if (botCanonicalIsP1) snapshot.p2BigTimer else snapshot.p1BigTimer) > 0f
                val topFrozen = (if (botCanonicalIsP1) snapshot.p2FreezeTimer else snapshot.p1FreezeTimer) > 0f
                val topDash = (if (botCanonicalIsP1) snapshot.p2DashTimer else snapshot.p1DashTimer) > 0f
                val topTurbo = (if (botCanonicalIsP1) snapshot.p2TurboTimer else snapshot.p1TurboTimer) > 0f

                drawStriker(
                    center = Offset(topX, topY),
                    baseRadius = StrikePitchPhysicsConstants.BASE_STRIKER_RADIUS * scaleX,
                    primary = topPrimary,
                    secondary = topSecondary,
                    isBig = topBig,
                    isFrozen = topFrozen,
                    isDashing = topDash,
                    isTurbo = topTurbo,
                    dashReady = false,
                    dashReadyStroke = dashReadyStroke
                )
                drawStriker(
                    center = Offset(botX, botY),
                    baseRadius = StrikePitchPhysicsConstants.BASE_STRIKER_RADIUS * scaleX,
                    primary = botPrimary,
                    secondary = botSecondary,
                    isBig = botBig,
                    isFrozen = botFrozen,
                    isDashing = botDash,
                    isTurbo = botTurbo,
                    dashReady = botDashReady,
                    dashReadyStroke = dashReadyStroke
                )

                // 10. Shaded Pentagon Football Puck with Power & Spin Aura
                val bx = mapX(snapshot.ballX)
                val by = mapY(snapshot.ballY)
                val br = StrikePitchPhysicsConstants.BALL_RADIUS * scaleX
                val ballSpeed = hypot(snapshot.ballVx, snapshot.ballVy)
                if (ballSpeed > 500f) {
                    val pulse = 1.48f + 0.14f * sin(snapshot.seq * 0.45f)
                    drawCircle(
                        color = accentColor.copy(alpha = 0.28f),
                        radius = br * pulse,
                        center = Offset(bx, by)
                    )
                }
                val spinAbs = kotlin.math.abs(snapshot.ballSpin)
                if (spinAbs > 0.35f) {
                    drawCircle(
                        color = Color(0xFFFBBF24).copy(alpha = (spinAbs / 2.4f).coerceAtMost(0.55f)),
                        radius = br * 1.45f,
                        center = Offset(bx, by),
                        style = spinRingStroke
                    )
                }
                // Grounded contact shadow
                drawCircle(Color.Black.copy(alpha = 0.38f), radius = br * 0.98f, center = Offset(bx + 2.2f, by + 3.4f))
                // Radial sphere shading drawn in normalized local space (zero Brush alloc per frame)
                withTransform({
                    translate(bx, by)
                    scale(br, br, pivot = Offset.Zero)
                }) {
                    drawCircle(brush = ballSphereBrush, radius = 1f, center = Offset.Zero)
                }
                drawCircle(Color(0xFF0F172A), radius = br, center = Offset(bx, by), style = ballRimStroke)
                // Rotating pentagon core (reusing hoisted Path)
                val angle = (snapshot.seq * 0.08f) + snapshot.ballSpin
                val pentR = br * 0.45f
                pentPath.reset()
                for (k in 0 until 5) {
                    val a = angle + k * TWO_PI_FIFTH
                    val px = bx + cos(a) * pentR
                    val py = by + sin(a) * pentR
                    if (k == 0) pentPath.moveTo(px, py) else pentPath.lineTo(px, py)
                }
                pentPath.close()
                drawPath(pentPath, color = Color(0xFF1E293B))
                // Specular highlight glint
                drawCircle(
                    color = Color.White.copy(alpha = 0.78f),
                    radius = br * 0.2f,
                    center = Offset(bx - br * 0.32f, by - br * 0.34f)
                )

                // 11. Impact & Post-Miss Feedback Sparks (zero per-frame allocations)
                val hitSparkColor = if (isNothing) nothingTokens.inkPrimary else accentColor
                val missSparkColor = if (isNothing) nothingTokens.nothingRed else Color(0xFFF59E0B)
                for (i in 0 until sparkCap) {
                    val life = sparkLife[i]
                    if (life <= 0f) continue
                    val sx = mapX(sparkX[i])
                    val sy = mapY(sparkY[i])
                    val sparkCol = if (sparkKind[i] == 1) missSparkColor else hitSparkColor
                    val radius = (if (sparkKind[i] == 1) 4.2f else 3.2f) * life * scaleX.coerceAtLeast(0.75f)
                    drawCircle(
                        color = sparkCol.copy(alpha = (life * 0.92f).coerceIn(0f, 1f)),
                        radius = radius.coerceAtLeast(1.2f),
                        center = Offset(sx, sy)
                    )
                }
            }

            // Goal Slow-Mo Celebration Overlay Banner (theme-adapted surface)
            val celebrating = snapshot.goalCelebrationTimer > 0f && snapshot.lastGoalByP1 != null
            val scoredByBottom = if (isGuestPerspective) snapshot.lastGoalByP1 == false else snapshot.lastGoalByP1 == true
            val bannerBg = if (isNothing) nothingTokens.surfaceGlass else colors.surface.copy(alpha = 0.94f)
            val bannerFg = if (isNothing) nothingTokens.inkPrimary else colors.textPrimary
            AnimatedVisibility(
                visible = celebrating,
                enter = fadeIn() + scaleIn(initialScale = 0.78f),
                exit = fadeOut() + scaleOut(targetScale = 0.9f),
                modifier = Modifier.align(Alignment.Center)
            ) {
                val scorerKit = if (scoredByBottom) bottomKit else topKit
                val scorerColor = Color(scorerKit.primaryHex)
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = bannerBg,
                    border = androidx.compose.foundation.BorderStroke(2.dp, if (isNothing) nothingTokens.nothingRed else scorerColor),
                    shadowElevation = 16.dp
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "GOAL!",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.sp
                            ),
                            color = if (isNothing) nothingTokens.nothingRed else scorerColor
                        )
                        Text(
                            text = "${scorerKit.displayName} · Slow-Mo Replay",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold).withTabularDigits(),
                            color = bannerFg.copy(alpha = 0.92f)
                        )
                    }
                }
            }

            // Golden Goal Overtime Badge (theme-adapted)
            if (snapshot.isGoldenGoal && !snapshot.finished && snapshot.goalCelebrationTimer <= 0f) {
                val ggBg = if (isNothing) nothingTokens.nothingRed else colors.accentGold.copy(alpha = 0.92f)
                val ggFg = if (isNothing) Color.White else colors.canvas
                Surface(
                    shape = CircleShape,
                    color = ggBg,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 10.dp)
                ) {
                    Text(
                        text = "GOLDEN GOAL",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.7.sp
                        ).withTabularDigits(),
                        color = ggFg,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawStriker(
    center: Offset,
    baseRadius: Float,
    primary: Color,
    secondary: Color,
    isBig: Boolean,
    isFrozen: Boolean,
    isDashing: Boolean,
    isTurbo: Boolean,
    dashReady: Boolean,
    dashReadyStroke: Stroke
) {
    val r = baseRadius * if (isBig) 1.42f else 1f

    if (isDashing || isTurbo) {
        drawCircle(
            color = Color(0xFFF43F5E).copy(alpha = 0.35f),
            radius = r * 1.42f,
            center = center
        )
    } else if (dashReady) {
        drawCircle(
            color = primary.copy(alpha = 0.34f),
            radius = r * 1.24f,
            center = center,
            style = dashReadyStroke
        )
    }
    if (isFrozen) {
        drawCircle(
            color = Color(0xFF38BDF8).copy(alpha = 0.38f),
            radius = r * 1.28f,
            center = center
        )
    }

    // Contact shadow + lower chamfered disc skirt
    drawCircle(Color.Black.copy(alpha = 0.40f), radius = r * 1.01f, center = Offset(center.x + 1.2f, center.y + 3.8f))
    drawCircle(Color.Black.copy(alpha = 0.38f), radius = r, center = Offset(center.x, center.y + 2f))
    // Outer brushed club rim + subtle top-left metallic highlight arc
    drawCircle(primary, radius = r, center = center)
    drawCircle(
        color = Color.White.copy(alpha = 0.28f),
        radius = r * 0.92f,
        center = Offset(center.x - r * 0.04f, center.y - r * 0.06f),
        style = dashReadyStroke
    )
    // Recessed brushed collar groove + secondary beveled ring
    drawCircle(Color.Black.copy(alpha = 0.26f), radius = r * 0.74f, center = center)
    drawCircle(secondary, radius = r * 0.68f, center = center)
    // Inner carrom dome groove + tactile grip core
    drawCircle(Color.White.copy(alpha = 0.22f), radius = r * 0.60f, center = Offset(center.x - r * 0.04f, center.y - r * 0.05f), style = dashReadyStroke)
    drawCircle(Color(0xFF0F172A).copy(alpha = 0.88f), radius = r * 0.36f, center = center)
    drawCircle(Color.White.copy(alpha = 0.62f), radius = r * 0.14f, center = Offset(center.x - r * 0.13f, center.y - r * 0.13f))
}
