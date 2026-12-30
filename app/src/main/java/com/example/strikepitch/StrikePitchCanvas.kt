package com.example.strikepitch

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.runtime.IntState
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.nothingTokensFor
import com.example.ui.theme.withTabularDigits
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private const val TWO_PI_FIFTH = (2.0 * PI / 5.0).toFloat()
private val POWERUP_COLORS = StrikePitchPowerUpType.entries.map { Color(it.accentHex) }

/**
 * Low-latency, 60fps Jetpack Compose Canvas for **Strike Pitch**.
 *
 * Performance architecture for mid-range ARM devices (e.g., Redmi 10):
 * - Static turf, lines, nets, and bumpers are cached once per resize via [drawWithCache].
 * - Moving ball/striker/orb/trail/spark coordinates live in [renderState] and are invalidated
 *   solely inside the draw phase via [frameVersion] — zero screen recomposition per frame.
 * - All [Path], [Stroke], [PathEffect], and [Brush] objects are pre-allocated outside draw lambdas.
 * - No real-time blur/shadow filters on moving entities.
 */
@Composable
fun StrikePitchBoardCanvas(
    renderState: StrikePitchRenderState,
    frameVersion: IntState,
    stadium: StrikePitchStadium,
    bottomKit: StrikePitchKitStyle,
    topKit: StrikePitchKitStyle,
    isGuestPerspective: Boolean,
    isPaused: Boolean,
    isCelebrating: Boolean,
    scoredByBottom: Boolean,
    isGoldenGoalOvertime: Boolean,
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

    // Pre-allocated reusable drawing primitives (zero GC allocations during 60fps play).
    val pentPath = remember { Path() }
    val spinDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f) }
    val density = LocalDensity.current
    val ballRimStroke = remember(density) { with(density) { Stroke(width = 1.6.dp.toPx()) } }
    val orbRingStroke = remember(density) { with(density) { Stroke(width = 2.4.dp.toPx()) } }
    val dashReadyStroke = remember(density) { with(density) { Stroke(width = 2.dp.toPx()) } }
    val spinRingStroke = remember(density, spinDashEffect) {
        with(density) { Stroke(width = 1.8.dp.toPx(), pathEffect = spinDashEffect) }
    }
    val ballSphereBrush = remember {
        Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to Color(0xFFFFFFFF),
                0.6f to Color(0xFFE5EAF0),
                1.0f to Color(0xFF94A3B8)
            ),
            center = Offset(-0.25f, -0.25f),
            radius = 1.2f
        )
    }

    val topPrimary = remember(topKit.primaryHex) { Color(topKit.primaryHex) }
    val topSecondary = remember(topKit.secondaryHex) { Color(topKit.secondaryHex) }
    val botPrimary = remember(bottomKit.primaryHex) { Color(bottomKit.primaryHex) }
    val botSecondary = remember(bottomKit.secondaryHex) { Color(bottomKit.secondaryHex) }
    val accentColor = remember(stadium.accentHex) { Color(stadium.accentHex) }
    val hitSparkColor = remember(isNothing, accentColor, nothingTokens.inkPrimary) {
        if (isNothing) nothingTokens.inkPrimary else accentColor
    }
    val missSparkColor = remember(isNothing, nothingTokens.nothingRed) {
        if (isNothing) nothingTokens.nothingRed else Color(0xFFF59E0B)
    }
    val barrierColor = remember { Color(0xFF4ADE80) }
    val replayTrailColor = remember { Color(0xFFFBBF24) }
    val dashGlowColor = remember { Color(0xFFF43F5E).copy(alpha = 0.30f) }
    val freezeGlowColor = remember { Color(0xFF38BDF8).copy(alpha = 0.32f) }
    val orbCoreBg = remember { Color(0xFF0F172A) }
    val shadowDark = remember { Color.Black.copy(alpha = 0.34f) }
    val glintColor = remember { Color.White.copy(alpha = 0.72f) }
    val pentColor = remember { Color(0xFF1E293B) }

    val frameBorderColor = if (isNothing) nothingTokens.hairlineStrong else accentColor.copy(alpha = 0.55f)
    val arenaShape = remember { RoundedCornerShape(22.dp) }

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
                .clip(arenaShape)
                .border(2.dp, frameBorderColor, arenaShape)
                .background(Color(stadium.turfHex))
                .drawWithCache {
                    // Static stadium layer cached once per `(size, stadium, topKit, bottomKit)`.
                    val scaleX = size.width / StrikePitchPhysicsConstants.PITCH_W
                    val scaleY = size.height / StrikePitchPhysicsConstants.PITCH_H
                    val turf = Color(stadium.turfHex)
                    val turfAlt = Color(stadium.turfAltHex)
                    val lineColor = when (stadium) {
                        StrikePitchStadium.NEON -> accentColor.copy(alpha = 0.58f)
                        StrikePitchStadium.STREET -> Color(0xFFFFEDD5).copy(alpha = 0.45f)
                        StrikePitchStadium.CHAMPIONS -> Color.White.copy(alpha = 0.54f)
                    }
                    val pad = 4f * scaleX
                    val lineW = 2.dp.toPx()
                    val lineStroke = Stroke(width = lineW)
                    val fineStroke = Stroke(width = 1.dp.toPx())
                    val goalL = StrikePitchPhysicsConstants.GOAL_LEFT * scaleX
                    val goalR = StrikePitchPhysicsConstants.GOAL_RIGHT * scaleX
                    val goalW = goalR - goalL
                    val netDepth = 12.dp.toPx()

                    val netPath = Path().apply {
                        val step = (goalW / 10f).coerceAtLeast(10f)
                        var x = goalL - netDepth
                        while (x <= goalR + netDepth) {
                            val x1a = x.coerceIn(goalL, goalR)
                            val y1a = (x1a - x).coerceIn(0f, netDepth)
                            val x1b = (x + netDepth).coerceIn(goalL, goalR)
                            val y1b = (x1b - x).coerceIn(0f, netDepth)
                            if (x1b > x1a) {
                                moveTo(x1a, y1a)
                                lineTo(x1b, y1b)
                                moveTo(x1a, size.height - y1a)
                                lineTo(x1b, size.height - y1b)
                            }
                            val x2a = x.coerceIn(goalL, goalR)
                            val y2a = (x + netDepth - x2a).coerceIn(0f, netDepth)
                            val x2b = (x + netDepth).coerceIn(goalL, goalR)
                            val y2b = (x + netDepth - x2b).coerceIn(0f, netDepth)
                            if (x2b > x2a) {
                                moveTo(x2a, y2a)
                                lineTo(x2b, y2b)
                                moveTo(x2a, size.height - y2a)
                                lineTo(x2b, size.height - y2b)
                            }
                            x += step
                        }
                        val midY = netDepth * 0.5f
                        moveTo(goalL, midY)
                        lineTo(goalR, midY)
                        moveTo(goalL, size.height - midY)
                        lineTo(goalR, size.height - midY)
                    }

                    val goalPosts = arrayOf(
                        Offset(goalL, 4f * scaleY),
                        Offset(goalR, 4f * scaleY),
                        Offset(goalL, size.height - 4f * scaleY),
                        Offset(goalR, size.height - 4f * scaleY)
                    )
                    val streetBumpers = if (stadium == StrikePitchStadium.STREET) {
                        arrayOf(
                            Offset(16f * scaleX, size.height / 2f),
                            Offset(size.width - 16f * scaleX, size.height / 2f)
                        )
                    } else emptyArray()
                    val neonBumpers = if (stadium == StrikePitchStadium.NEON) {
                        val offX = 28f * scaleX
                        val offY = 28f * scaleY
                        arrayOf(
                            Offset(offX, offY),
                            Offset(size.width - offX, offY),
                            Offset(offX, size.height - offY),
                            Offset(size.width - offX, size.height - offY)
                        )
                    } else emptyArray()

                    val boxW = 198f * scaleX
                    val boxH = 74f * scaleY
                    val cornerRadiusPx = StrikePitchPhysicsConstants.CORNER_RADIUS * scaleX
                    val cornerRadiusPy = StrikePitchPhysicsConstants.CORNER_RADIUS * scaleY
                    val bumperStroke = Stroke(width = 2.5.dp.toPx())
                    val postR = 6.5f * scaleX
                    val postInnerR = 3.2f * scaleX
                    val penTopRect = Rect(
                        size.width / 2f - 32f * scaleX,
                        pad + 22f * scaleY,
                        size.width / 2f + 32f * scaleX,
                        pad + 86f * scaleY
                    )
                    val penBotRect = Rect(
                        size.width / 2f - 32f * scaleX,
                        size.height - pad - 86f * scaleY,
                        size.width / 2f + 32f * scaleX,
                        size.height - pad - 22f * scaleY
                    )
                    val penArcSize = Size(64f * scaleX, 64f * scaleY)

                    onDrawBehind {
                        // 1. Alternating mowing bands (no expensive full-screen radial/grain loops)
                        val stripeCount = 8
                        val stripeH = size.height / stripeCount
                        for (i in 0 until stripeCount) {
                            drawRect(
                                color = if (i % 2 == 0) turf else turfAlt,
                                topLeft = Offset(0f, i * stripeH),
                                size = Size(size.width, stripeH + 1f)
                            )
                        }

                        // 2. Crisp pitch boundary, halfway line, center circle & penalty boxes
                        drawRoundRect(
                            color = lineColor,
                            topLeft = Offset(pad, pad),
                            size = Size(size.width - pad * 2f, size.height - pad * 2f),
                            cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPy),
                            style = lineStroke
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
                        drawRect(
                            color = lineColor.copy(alpha = 0.72f),
                            topLeft = Offset((size.width - boxW) / 2f, pad),
                            size = Size(boxW, boxH),
                            style = lineStroke
                        )
                        drawRect(
                            color = lineColor.copy(alpha = 0.72f),
                            topLeft = Offset((size.width - boxW) / 2f, size.height - pad - boxH),
                            size = Size(boxW, boxH),
                            style = lineStroke
                        )
                        drawArc(lineColor.copy(alpha = 0.6f), 35f, 110f, false, penTopRect.topLeft, penArcSize, style = lineStroke)
                        drawArc(lineColor.copy(alpha = 0.6f), 215f, 110f, false, penBotRect.topLeft, penArcSize, style = lineStroke)

                        // 3. Goal mouths, diamond netting & crossbars
                        drawRect(Color.Black.copy(alpha = 0.28f), Offset(goalL, 0f), Size(goalW, netDepth))
                        drawRect(Color.Black.copy(alpha = 0.28f), Offset(goalL, size.height - netDepth), Size(goalW, netDepth))
                        drawPath(path = netPath, color = Color.White.copy(alpha = 0.28f), style = fineStroke)
                        drawLine(topPrimary, Offset(goalL, 3.dp.toPx()), Offset(goalR, 3.dp.toPx()), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
                        drawLine(botPrimary, Offset(goalL, size.height - 3.dp.toPx()), Offset(goalR, size.height - 3.dp.toPx()), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)

                        // Crisp goal posts
                        for (post in goalPosts) {
                            drawCircle(Color.White, radius = postR, center = post)
                            drawCircle(accentColor, radius = postInnerR, center = post)
                        }

                        // Stadium deflectors
                        for (post in streetBumpers) {
                            drawCircle(Color(0xFFFDBA74), radius = 11f * scaleX, center = post)
                            drawCircle(Color(0xFF431407), radius = 5f * scaleX, center = post)
                        }
                        for (post in neonBumpers) {
                            drawCircle(Color(0xFF38BDF8), radius = 12f * scaleX, center = post, style = bumperStroke)
                            drawCircle(Color(0xFFE0F2FE), radius = 5f * scaleX, center = post)
                        }
                    }
                }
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
                // Read frameVersion ONLY inside the draw lambda so 60fps frames skip recomposition.
                val _tick = frameVersion.intValue
                val s = renderState

                val scaleX = size.width / StrikePitchPhysicsConstants.PITCH_W
                val scaleY = size.height / StrikePitchPhysicsConstants.PITCH_H
                val densityPx = this.density

                fun mapX(cx: Float): Float =
                    (if (isGuestPerspective) StrikePitchPhysicsConstants.PITCH_W - cx else cx) * scaleX

                fun mapY(cy: Float): Float =
                    (if (isGuestPerspective) StrikePitchPhysicsConstants.PITCH_H - cy else cy) * scaleY

                val goalL = StrikePitchPhysicsConstants.GOAL_LEFT * scaleX
                val goalR = StrikePitchPhysicsConstants.GOAL_RIGHT * scaleX

                // Active Goal Barriers
                val myBarrier = if (isGuestPerspective) s.p2BarrierTimer else s.p1BarrierTimer
                val oppBarrier = if (isGuestPerspective) s.p1BarrierTimer else s.p2BarrierTimer
                if (myBarrier > 0f) {
                    drawLine(
                        color = barrierColor,
                        start = Offset(goalL - 6f * scaleX, size.height - 20f * scaleY),
                        end = Offset(goalR + 6f * scaleX, size.height - 20f * scaleY),
                        strokeWidth = 5f * densityPx,
                        cap = StrokeCap.Round
                    )
                }
                if (oppBarrier > 0f) {
                    drawLine(
                        color = barrierColor,
                        start = Offset(goalL - 6f * scaleX, 20f * scaleY),
                        end = Offset(goalR + 6f * scaleX, 20f * scaleY),
                        strokeWidth = 5f * densityPx,
                        cap = StrokeCap.Round
                    )
                }

                // Active Power-Up Orb (crisp vector shape, no blur)
                val orbOrd = s.orbTypeOrdinal
                if (orbOrd in POWERUP_COLORS.indices) {
                    val ox = mapX(s.orbX)
                    val oy = mapY(s.orbY)
                    val orbColor = POWERUP_COLORS[orbOrd]
                    val pulse = 1f + 0.14f * sin(s.orbPulsePhase)
                    drawCircle(orbColor.copy(alpha = 0.22f), radius = 20f * scaleX * pulse, center = Offset(ox, oy))
                    drawCircle(orbCoreBg, radius = 13f * scaleX, center = Offset(ox, oy))
                    drawCircle(orbColor, radius = 13f * scaleX, center = Offset(ox, oy), style = orbRingStroke)
                    drawCircle(orbColor, radius = 5f * scaleX, center = Offset(ox, oy))
                }

                // Ball trail from pre-allocated ring buffer
                val tCount = s.trailCount
                if (tCount >= 2) {
                    val isReplay = s.goalCelebrationTimer > 0f
                    val baseCol = if (isReplay) replayTrailColor else accentColor
                    val invCount = 1f / tCount.toFloat()
                    for (i in 1 until tCount) {
                        val frac = i * invCount
                        drawLine(
                            color = baseCol.copy(alpha = frac * (if (isReplay) 0.78f else 0.34f)),
                            start = Offset(mapX(s.trailX[i - 1]), mapY(s.trailY[i - 1])),
                            end = Offset(mapX(s.trailX[i]), mapY(s.trailY[i])),
                            strokeWidth = (StrikePitchPhysicsConstants.BALL_RADIUS * 1.2f * frac * scaleX).coerceAtLeast(2f),
                            cap = StrokeCap.Round
                        )
                    }
                }

                // Crisp vector strikers (zero heavy blur/shadow filters)
                val botCanonicalIsP1 = !isGuestPerspective
                val baseStrikerR = StrikePitchPhysicsConstants.BASE_STRIKER_RADIUS * scaleX

                drawCrispStriker(
                    center = Offset(
                        mapX(if (botCanonicalIsP1) s.p2X else s.p1X),
                        mapY(if (botCanonicalIsP1) s.p2Y else s.p1Y)
                    ),
                    baseRadius = baseStrikerR,
                    primary = topPrimary,
                    secondary = topSecondary,
                    isBig = (if (botCanonicalIsP1) s.p2BigTimer else s.p1BigTimer) > 0f,
                    isFrozen = (if (botCanonicalIsP1) s.p2FreezeTimer else s.p1FreezeTimer) > 0f,
                    isDashing = (if (botCanonicalIsP1) s.p2DashTimer else s.p1DashTimer) > 0f ||
                        (if (botCanonicalIsP1) s.p2TurboTimer else s.p1TurboTimer) > 0f,
                    dashReady = false,
                    dashReadyStroke = dashReadyStroke,
                    dashGlowColor = dashGlowColor,
                    freezeGlowColor = freezeGlowColor,
                    shadowDark = shadowDark,
                    coreBg = orbCoreBg
                )

                drawCrispStriker(
                    center = Offset(
                        mapX(if (botCanonicalIsP1) s.p1X else s.p2X),
                        mapY(if (botCanonicalIsP1) s.p1Y else s.p2Y)
                    ),
                    baseRadius = baseStrikerR,
                    primary = botPrimary,
                    secondary = botSecondary,
                    isBig = (if (botCanonicalIsP1) s.p1BigTimer else s.p2BigTimer) > 0f,
                    isFrozen = (if (botCanonicalIsP1) s.p1FreezeTimer else s.p2FreezeTimer) > 0f,
                    isDashing = (if (botCanonicalIsP1) s.p1DashTimer else s.p2DashTimer) > 0f ||
                        (if (botCanonicalIsP1) s.p1TurboTimer else s.p2TurboTimer) > 0f,
                    dashReady = (if (botCanonicalIsP1) s.p1DashCharge else s.p2DashCharge) >= 1f,
                    dashReadyStroke = dashReadyStroke,
                    dashGlowColor = dashGlowColor,
                    freezeGlowColor = freezeGlowColor,
                    shadowDark = shadowDark,
                    coreBg = orbCoreBg
                )

                // Shaded Football Puck
                val bx = mapX(s.ballX)
                val by = mapY(s.ballY)
                val br = StrikePitchPhysicsConstants.BALL_RADIUS * scaleX
                val ballSpeed = hypot(s.ballVx, s.ballVy)
                if (ballSpeed > 520f) {
                    drawCircle(
                        color = accentColor.copy(alpha = 0.24f),
                        radius = br * 1.48f,
                        center = Offset(bx, by)
                    )
                }
                val spinAbs = abs(s.ballSpin)
                if (spinAbs > 0.35f) {
                    drawCircle(
                        color = replayTrailColor.copy(alpha = (spinAbs / 2.4f).coerceAtMost(0.55f)),
                        radius = br * 1.42f,
                        center = Offset(bx, by),
                        style = spinRingStroke
                    )
                }
                drawCircle(shadowDark, radius = br * 0.96f, center = Offset(bx + 1.5f, by + 2.5f))
                withTransform({
                    translate(bx, by)
                    scale(br, br, pivot = Offset.Zero)
                }) {
                    drawCircle(brush = ballSphereBrush, radius = 1f, center = Offset.Zero)
                }
                drawCircle(orbCoreBg, radius = br, center = Offset(bx, by), style = ballRimStroke)

                val angle = (s.seq * 0.08f) + s.ballSpin
                val pentR = br * 0.44f
                pentPath.reset()
                for (k in 0 until 5) {
                    val a = angle + k * TWO_PI_FIFTH
                    val px = bx + cos(a) * pentR
                    val py = by + sin(a) * pentR
                    if (k == 0) pentPath.moveTo(px, py) else pentPath.lineTo(px, py)
                }
                pentPath.close()
                drawPath(pentPath, color = pentColor)
                drawCircle(glintColor, radius = br * 0.18f, center = Offset(bx - br * 0.3f, by - br * 0.32f))

                // Impact Sparks (pre-allocated arrays, zero allocs)
                val sparkScale = scaleX.coerceAtLeast(0.75f)
                for (i in 0 until s.sparkCap) {
                    val life = s.sparkLife[i]
                    if (life <= 0f) continue
                    val col = if (s.sparkKind[i] == 1) missSparkColor else hitSparkColor
                    drawCircle(
                        color = col.copy(alpha = (life * 0.9f).coerceIn(0f, 1f)),
                        radius = ((if (s.sparkKind[i] == 1) 4f else 3f) * life * sparkScale).coerceAtLeast(1.2f),
                        center = Offset(mapX(s.sparkX[i]), mapY(s.sparkY[i]))
                    )
                }
            }

            // Goal Celebration Banner (crisp flat border, zero heavy shadowElevation blur)
            val bannerBg = if (isNothing) nothingTokens.surfaceGlass else colors.surface.copy(alpha = 0.95f)
            val bannerFg = if (isNothing) nothingTokens.inkPrimary else colors.textPrimary
            AnimatedVisibility(
                visible = isCelebrating,
                enter = fadeIn() + scaleIn(initialScale = 0.8f),
                exit = fadeOut() + scaleOut(targetScale = 0.92f),
                modifier = Modifier.align(Alignment.Center)
            ) {
                val scorerKit = if (scoredByBottom) bottomKit else topKit
                val scorerColor = Color(scorerKit.primaryHex)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = bannerBg,
                    border = BorderStroke(2.dp, if (isNothing) nothingTokens.nothingRed else scorerColor)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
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
                            text = scorerKit.displayName,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold).withTabularDigits(),
                            color = bannerFg.copy(alpha = 0.9f)
                        )
                    }
                }
            }

            // Golden Goal Overtime Badge
            if (isGoldenGoalOvertime && !isCelebrating) {
                val ggBg = if (isNothing) nothingTokens.nothingRed else colors.accentGold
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

private fun DrawScope.drawCrispStriker(
    center: Offset,
    baseRadius: Float,
    primary: Color,
    secondary: Color,
    isBig: Boolean,
    isFrozen: Boolean,
    isDashing: Boolean,
    dashReady: Boolean,
    dashReadyStroke: Stroke,
    dashGlowColor: Color,
    freezeGlowColor: Color,
    shadowDark: Color,
    coreBg: Color
) {
    val r = baseRadius * if (isBig) 1.42f else 1f
    if (isDashing) {
        drawCircle(color = dashGlowColor, radius = r * 1.38f, center = center)
    } else if (dashReady) {
        drawCircle(color = primary.copy(alpha = 0.36f), radius = r * 1.24f, center = center, style = dashReadyStroke)
    }
    if (isFrozen) {
        drawCircle(color = freezeGlowColor, radius = r * 1.26f, center = center)
    }

    drawCircle(shadowDark, radius = r, center = Offset(center.x, center.y + 2.5f))
    drawCircle(primary, radius = r, center = center)
    drawCircle(secondary, radius = r * 0.68f, center = center)
    drawCircle(coreBg, radius = r * 0.34f, center = center)
}
