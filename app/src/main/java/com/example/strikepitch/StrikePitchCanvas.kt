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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DisplayFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Hardware-accelerated 60fps Jetpack Compose Canvas for **Strike Pitch** with low-latency
 * pointer tracking, stadium-specific arena geometry, spin ball ribbon, and Guest perspective
 * mirroring (so both Host and Guest always defend bottom and attack upward).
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
    val latestPointerUpdate by rememberUpdatedState(onPointerUpdate)
    val latestDash by rememberUpdatedState(onDoubleTapDash)
    val latestTopPointerUpdate by rememberUpdatedState(onTopPointerUpdate)
    val latestTopDash by rememberUpdatedState(onTopDoubleTapDash)
    val latestGuest by rememberUpdatedState(isGuestPerspective)
    val latestPaused by rememberUpdatedState(isPaused)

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

        Box(
            modifier = fitModifier
                .clip(RoundedCornerShape(22.dp))
                .border(2.dp, Color(stadium.accentHex).copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                .background(Color(stadium.turfHex))
                .testTag("strike_pitch_canvas")
        ) {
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
                            // True simultaneous multi-touch split-screen: top half -> P2, bottom half -> P1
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

                fun mapX(cx: Float): Float =
                    (if (isGuestPerspective) StrikePitchPhysicsConstants.PITCH_W - cx else cx) * scaleX

                fun mapY(cy: Float): Float =
                    (if (isGuestPerspective) StrikePitchPhysicsConstants.PITCH_H - cy else cy) * scaleY

                val accent = Color(stadium.accentHex)
                val turf = Color(stadium.turfHex)
                val turfAlt = Color(stadium.turfAltHex)

                // 1. Alternating horizontal pitch mowing bands
                val stripeCount = 10
                val stripeH = size.height / stripeCount
                for (i in 0 until stripeCount) {
                    drawRect(
                        color = if (i % 2 == 0) turf else turfAlt,
                        topLeft = Offset(0f, i * stripeH),
                        size = Size(size.width, stripeH + 1f)
                    )
                }

                // 2. Floodlight vignette
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.08f), Color.Transparent, Color.Black.copy(alpha = 0.28f)),
                        center = Offset(size.width / 2f, size.height / 2f),
                        radius = size.maxDimension * 0.72f
                    )
                )

                // 3. Field lines (border, halfway line, center circle, penalty boxes)
                val lineColor = when (stadium) {
                    StrikePitchStadium.NEON -> accent.copy(alpha = 0.62f)
                    StrikePitchStadium.STREET -> Color(0xFFFFEDD5).copy(alpha = 0.48f)
                    StrikePitchStadium.CHAMPIONS -> Color.White.copy(alpha = 0.55f)
                }
                val lineStroke = Stroke(width = 2.2.dp.toPx())
                val pad = 4f * scaleX
                drawRoundRect(
                    color = lineColor,
                    topLeft = Offset(pad, pad),
                    size = Size(size.width - pad * 2f, size.height - pad * 2f),
                    cornerRadius = CornerRadius(
                        StrikePitchPhysicsConstants.CORNER_RADIUS * scaleX,
                        StrikePitchPhysicsConstants.CORNER_RADIUS * scaleY
                    ),
                    style = lineStroke
                )
                // Halfway line & center circle
                drawLine(
                    color = lineColor,
                    start = Offset(pad, size.height / 2f),
                    end = Offset(size.width - pad, size.height / 2f),
                    strokeWidth = 2.2.dp.toPx()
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

                // Penalty & 6-yard goal boxes (top & bottom)
                val boxW = 198f * scaleX
                val boxH = 74f * scaleY
                val smallBoxW = 126f * scaleX
                val smallBoxH = 30f * scaleY
                drawRect(
                    color = lineColor.copy(alpha = 0.75f),
                    topLeft = Offset((size.width - boxW) / 2f, pad),
                    size = Size(boxW, boxH),
                    style = lineStroke
                )
                drawRect(
                    color = lineColor.copy(alpha = 0.55f),
                    topLeft = Offset((size.width - smallBoxW) / 2f, pad),
                    size = Size(smallBoxW, smallBoxH),
                    style = lineStroke
                )
                drawRect(
                    color = lineColor.copy(alpha = 0.75f),
                    topLeft = Offset((size.width - boxW) / 2f, size.height - pad - boxH),
                    size = Size(boxW, boxH),
                    style = lineStroke
                )
                drawRect(
                    color = lineColor.copy(alpha = 0.55f),
                    topLeft = Offset((size.width - smallBoxW) / 2f, size.height - pad - smallBoxH),
                    size = Size(smallBoxW, smallBoxH),
                    style = lineStroke
                )

                // 4. Goal Mouths, Net Hatching & Posts
                val goalL = StrikePitchPhysicsConstants.GOAL_LEFT * scaleX
                val goalR = StrikePitchPhysicsConstants.GOAL_RIGHT * scaleX
                val goalW = goalR - goalL
                val topColor = Color(topKit.primaryHex)
                val botColor = Color(bottomKit.primaryHex)

                drawRect(
                    brush = Brush.verticalGradient(listOf(topColor.copy(alpha = 0.42f), Color.Transparent)),
                    topLeft = Offset(goalL, 0f),
                    size = Size(goalW, 18.dp.toPx())
                )
                drawRect(
                    brush = Brush.verticalGradient(listOf(Color.Transparent, botColor.copy(alpha = 0.42f))),
                    topLeft = Offset(goalL, size.height - 18.dp.toPx()),
                    size = Size(goalW, 18.dp.toPx())
                )
                val netDepth = 11.dp.toPx()
                val netStep = goalW / 8f
                for (k in 1..7) {
                    val nx = goalL + k * netStep
                    drawLine(Color.White.copy(alpha = 0.22f), Offset(nx, 0f), Offset(nx, netDepth), strokeWidth = 1.dp.toPx())
                    drawLine(Color.White.copy(alpha = 0.22f), Offset(nx, size.height - netDepth), Offset(nx, size.height), strokeWidth = 1.dp.toPx())
                }
                drawLine(topColor, Offset(goalL, 3.dp.toPx()), Offset(goalR, 3.dp.toPx()), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
                drawLine(botColor, Offset(goalL, size.height - 3.dp.toPx()), Offset(goalR, size.height - 3.dp.toPx()), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)

                // Goal Posts
                listOf(
                    Offset(goalL, 4f * scaleY),
                    Offset(goalR, 4f * scaleY),
                    Offset(goalL, size.height - 4f * scaleY),
                    Offset(goalR, size.height - 4f * scaleY)
                ).forEach { post ->
                    drawCircle(Color.White, radius = 6.5f * scaleX, center = post)
                    drawCircle(accent, radius = 3.5f * scaleX, center = post)
                }

                // 5. Stadium Deflectors (Neon corner bumpers / Street midfield posts)
                if (stadium == StrikePitchStadium.STREET) {
                    listOf(
                        Offset(16f * scaleX, size.height / 2f),
                        Offset(size.width - 16f * scaleX, size.height / 2f)
                    ).forEach { post ->
                        drawCircle(Color(0xFFFB923C).copy(alpha = 0.3f), radius = 15f * scaleX, center = post)
                        drawCircle(Color(0xFFFDBA74), radius = 11f * scaleX, center = post)
                        drawCircle(Color(0xFF431407), radius = 5f * scaleX, center = post)
                    }
                } else if (stadium == StrikePitchStadium.NEON) {
                    val offX = 28f * scaleX
                    val offY = 28f * scaleY
                    listOf(
                        Offset(offX, offY),
                        Offset(size.width - offX, offY),
                        Offset(offX, size.height - offY),
                        Offset(size.width - offX, size.height - offY)
                    ).forEach { post ->
                        drawCircle(Color(0xFF38BDF8).copy(alpha = 0.25f), radius = 17f * scaleX, center = post)
                        drawCircle(Color(0xFF38BDF8), radius = 12f * scaleX, center = post, style = Stroke(width = 2.5.dp.toPx()))
                        drawCircle(Color(0xFFE0F2FE), radius = 5f * scaleX, center = post)
                    }
                }

                // 6. Active Goal Barriers (Arcade Power-Up)
                val myBarrier = if (isGuestPerspective) snapshot.p2BarrierTimer else snapshot.p1BarrierTimer
                val oppBarrier = if (isGuestPerspective) snapshot.p1BarrierTimer else snapshot.p2BarrierTimer
                if (myBarrier > 0f) {
                    drawLine(
                        color = Color(0xFF4ADE80),
                        start = Offset(goalL - 6f * scaleX, size.height - 20f * scaleY),
                        end = Offset(goalR + 6f * scaleX, size.height - 20f * scaleY),
                        strokeWidth = 6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
                if (oppBarrier > 0f) {
                    drawLine(
                        color = Color(0xFF4ADE80),
                        start = Offset(goalL - 6f * scaleX, 20f * scaleY),
                        end = Offset(goalR + 6f * scaleX, 20f * scaleY),
                        strokeWidth = 6.dp.toPx(),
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
                    drawCircle(orbColor, radius = 14f * scaleX, center = Offset(ox, oy), style = Stroke(width = 2.5.dp.toPx()))
                    drawCircle(orbColor, radius = 5.5f * scaleX, center = Offset(ox, oy))
                }

                // 8. Ball Motion / Goal Replay Trail
                val trail = snapshot.replayTrail
                if (trail.size >= 2) {
                    val isReplay = snapshot.goalCelebrationTimer > 0f
                    val trailColor = if (isReplay) Color(0xFFFBBF24) else accent
                    for (i in 1 until trail.size) {
                        val frac = i.toFloat() / trail.size.toFloat()
                        val a = Offset(mapX(trail[i - 1].x), mapY(trail[i - 1].y))
                        val b = Offset(mapX(trail[i].x), mapY(trail[i].y))
                        drawLine(
                            color = trailColor.copy(alpha = frac * (if (isReplay) 0.85f else 0.38f)),
                            start = a,
                            end = b,
                            strokeWidth = (StrikePitchPhysicsConstants.BALL_RADIUS * 1.4f * frac * scaleX).coerceAtLeast(2f),
                            cap = StrokeCap.Round
                        )
                    }
                }

                // 9. Strikers (Bottom = Local player, Top = Opponent / AI)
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
                    kit = topKit,
                    isBig = topBig,
                    isFrozen = topFrozen,
                    isDashing = topDash,
                    isTurbo = topTurbo,
                    dashReady = false
                )
                drawStriker(
                    center = Offset(botX, botY),
                    baseRadius = StrikePitchPhysicsConstants.BASE_STRIKER_RADIUS * scaleX,
                    kit = bottomKit,
                    isBig = botBig,
                    isFrozen = botFrozen,
                    isDashing = botDash,
                    isTurbo = botTurbo,
                    dashReady = botDashReady
                )

                // 10. Classic Pentagon Football Puck with Power & Spin Aura
                val bx = mapX(snapshot.ballX)
                val by = mapY(snapshot.ballY)
                val br = StrikePitchPhysicsConstants.BALL_RADIUS * scaleX
                val ballSpeed = hypot(snapshot.ballVx, snapshot.ballVy)
                if (ballSpeed > 500f) {
                    val pulse = 1.48f + 0.14f * sin(snapshot.seq * 0.45f)
                    drawCircle(
                        color = accent.copy(alpha = 0.28f),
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
                        style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
                    )
                }
                // Ball drop shadow & white sphere
                drawCircle(Color.Black.copy(alpha = 0.35f), radius = br, center = Offset(bx + 2f, by + 3f))
                drawCircle(Color(0xFFF8FAFC), radius = br, center = Offset(bx, by))
                drawCircle(Color(0xFF0F172A), radius = br, center = Offset(bx, by), style = Stroke(width = 1.6.dp.toPx()))
                // Rotating pentagon core
                val angle = (snapshot.seq * 0.08f) + snapshot.ballSpin
                val pentPath = Path().apply {
                    for (k in 0 until 5) {
                        val a = angle + (k * 2f * PI.toFloat() / 5f)
                        val px = bx + cos(a) * (br * 0.45f)
                        val py = by + sin(a) * (br * 0.45f)
                        if (k == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }
                drawPath(pentPath, color = Color(0xFF1E293B))
            }

            // Goal Slow-Mo Celebration Overlay Banner
            val celebrating = snapshot.goalCelebrationTimer > 0f && snapshot.lastGoalByP1 != null
            val scoredByBottom = if (isGuestPerspective) snapshot.lastGoalByP1 == false else snapshot.lastGoalByP1 == true
            AnimatedVisibility(
                visible = celebrating,
                enter = fadeIn() + scaleIn(initialScale = 0.78f),
                exit = fadeOut() + scaleOut(targetScale = 0.9f),
                modifier = Modifier.align(Alignment.Center)
            ) {
                val scorerKit = if (scoredByBottom) bottomKit else topKit
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xEB0B1310),
                    border = androidx.compose.foundation.BorderStroke(2.dp, Color(scorerKit.primaryHex)),
                    shadowElevation = 16.dp
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "⚽ GOAL!",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.sp
                            ),
                            color = Color(scorerKit.primaryHex)
                        )
                        Text(
                            text = "${scorerKit.displayName} · Slow-Mo Replay",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                }
            }

            // Golden Goal Overtime Badge
            if (snapshot.isGoldenGoal && !snapshot.finished && snapshot.goalCelebrationTimer <= 0f) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xCCF59E0B),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 10.dp)
                ) {
                    Text(
                        text = "⚡ GOLDEN GOAL",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.7.sp
                        ),
                        color = Color(0xFF1A1002),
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
    kit: StrikePitchKitStyle,
    isBig: Boolean,
    isFrozen: Boolean,
    isDashing: Boolean,
    isTurbo: Boolean,
    dashReady: Boolean
) {
    val r = baseRadius * if (isBig) 1.42f else 1f
    val primary = Color(kit.primaryHex)
    val secondary = Color(kit.secondaryHex)

    if (isDashing || isTurbo) {
        drawCircle(
            color = Color(0xFFF43F5E).copy(alpha = 0.35f),
            radius = r * 1.42f,
            center = center
        )
    } else if (dashReady) {
        drawCircle(
            color = primary.copy(alpha = 0.28f),
            radius = r * 1.24f,
            center = center,
            style = Stroke(width = 2.dp.toPx())
        )
    }
    if (isFrozen) {
        drawCircle(
            color = Color(0xFF38BDF8).copy(alpha = 0.38f),
            radius = r * 1.28f,
            center = center
        )
    }

    // Shadow
    drawCircle(Color.Black.copy(alpha = 0.36f), radius = r, center = Offset(center.x, center.y + 3f))
    // Outer club ring
    drawCircle(primary, radius = r, center = center)
    // Secondary inner collar
    drawCircle(secondary, radius = r * 0.68f, center = center)
    // Tactile grip core
    drawCircle(Color(0xFF0F172A).copy(alpha = 0.85f), radius = r * 0.36f, center = center)
    drawCircle(Color.White.copy(alpha = 0.55f), radius = r * 0.14f, center = Offset(center.x - r * 0.12f, center.y - r * 0.12f))
}
