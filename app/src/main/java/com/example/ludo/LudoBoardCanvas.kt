package com.example.ludo

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.ui.theme.MorganThemeDefaults
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private data class ActiveTokenAnim(
    val seat: Int,
    val tokenIdx: Int,
    val path: List<Int>
)

/**
 * High-performance single-Canvas 15x15 Ludo board:
 * - Static board geometry is cached on GPU via Modifier.drawWithCache.
 * - All 16 tokens animate smoothly at 60/120fps in a single overlay Canvas with tile-by-tile
 *   hop arcs, capture reverse-return trails, pulsing movable rings, and automatic stack offsets.
 */
@Composable
fun LudoBoardCanvas(
    game: LudoGameState,
    activeSeats: List<Int>,
    mySeat: Int?,
    isMyMovePhase: Boolean,
    validTokenIndices: List<Int>,
    onTokenTapped: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val isDark = chatColors.isNoirDark
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    // Pulse animation for movable token rings
    val pulseTransition = rememberInfiniteTransition(label = "ludo_token_pulse")
    val pulseProgress by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "movable_pulse"
    )

    // Local hop animation state driven purely by game.lastAction.seq
    var lastAnimatedSeq by remember { mutableLongStateOf(game.lastAction.seq) }
    var movingAnim by remember { mutableStateOf<ActiveTokenAnim?>(null) }
    var captureAnim by remember { mutableStateOf<ActiveTokenAnim?>(null) }
    val moveProgress = remember { Animatable(1f) }
    val captureProgress = remember { Animatable(1f) }

    LaunchedEffect(game.lastAction.seq) {
        val action = game.lastAction
        if (action.seq <= lastAnimatedSeq) return@LaunchedEffect
        lastAnimatedSeq = action.seq

        if ((action.type == LudoActionType.MOVE || action.type == LudoActionType.CAPTURE) &&
            action.tokenIdx in 0..3 &&
            action.fromStep != action.toStep
        ) {
            val path = LudoEngine.computeStepPath(action.fromStep, action.toStep)
            movingAnim = ActiveTokenAnim(action.seat, action.tokenIdx, path)
            moveProgress.snapTo(0f)

            val hops = (path.size - 1).coerceAtLeast(1)
            val totalMs = (hops * 90).coerceIn(130, 620)
            moveProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = totalMs, easing = LinearEasing)
            )
            movingAnim = null

            if (action.type == LudoActionType.CAPTURE &&
                action.capturedSeat in 0..3 &&
                action.capturedTokenIdx in 0..3
            ) {
                val captureGlobal = LudoEngine.toGlobalOuterIndex(action.seat, action.toStep)
                val capturedFromStep = if (captureGlobal != null) {
                    val oppOffset = LudoEngine.SEAT_START_OFFSETS[action.capturedSeat]
                    (captureGlobal - oppOffset + LudoEngine.OUTER_LOOP.size) % LudoEngine.OUTER_LOOP.size
                } else {
                    LudoEngine.START_STEP
                }
                val capPath = LudoEngine.computeStepPath(capturedFromStep, LudoEngine.BASE_STEP)
                captureAnim = ActiveTokenAnim(action.capturedSeat, action.capturedTokenIdx, capPath)
                captureProgress.snapTo(0f)
                captureProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
                )
                captureAnim = null
            }
        }
    }

    val boardShape = RoundedCornerShape(18.dp)
    val seatsToRender = remember(activeSeats) {
        if (activeSeats.isEmpty()) listOf(0, 1, 2, 3) else activeSeats.sorted()
    }
    val validSet = remember(validTokenIndices) { validTokenIndices.toSet() }
    val minTouchRadiusPx = with(density) { 26.dp.toPx() } // 52dp diameter >= 44dp touch target

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(boardShape)
            .testTag("ludo_board_canvas")
            .semantics { contentDescription = "Ludo 15 by 15 game board" }
            // 1. GPU-cached static 15x15 board geometry
            .drawWithCache {
                val cell = size.width / 15f
                val tileFill = if (isDark) Color(0xFF15161F) else Color(0xFFFFFFFF)
                val gridLine = if (isDark) Color(0xFF2B2D3E) else Color(0xFFDAD4C8)
                val yardInnerBg = if (isDark) Color(0xFF1B1D28) else Color(0xFFFFFFFF)
                val starColor = if (isDark) Color(0xFFE2E4F0) else Color(0xFF525260)

                // Pre-build center home triangles
                val cx = 7.5f * cell
                val cy = 7.5f * cell
                val leftX = 6f * cell
                val rightX = 9f * cell
                val topY = 6f * cell
                val bottomY = 9f * cell

                val redTri = Path().apply {
                    moveTo(leftX, topY); lineTo(cx, cy); lineTo(leftX, bottomY); close()
                }
                val greenTri = Path().apply {
                    moveTo(leftX, topY); lineTo(rightX, topY); lineTo(cx, cy); close()
                }
                val yellowTri = Path().apply {
                    moveTo(rightX, topY); lineTo(rightX, bottomY); lineTo(cx, cy); close()
                }
                val blueTri = Path().apply {
                    moveTo(leftX, bottomY); lineTo(cx, cy); lineTo(rightX, bottomY); close()
                }

                // Pre-build 4 five-point star paths for safe squares {8, 21, 34, 47}
                val starPaths = LudoEngine.STAR_GLOBAL_INDICES.map { globalIdx ->
                    val coord = LudoEngine.OUTER_LOOP[globalIdx]
                    buildStarPath(
                        centerX = (coord.col + 0.5f) * cell,
                        centerY = (coord.row + 0.5f) * cell,
                        outerR = cell * 0.34f,
                        innerR = cell * 0.15f
                    )
                }

                // Pre-build 4 start directional arrow paths for {0, 13, 26, 39}
                val startArrows = listOf(
                    0 to 0f,     // Red: pointing right
                    13 to 90f,   // Green: pointing down
                    26 to 180f,  // Yellow: pointing left
                    39 to 270f   // Blue: pointing up
                ).map { (globalIdx, deg) ->
                    val coord = LudoEngine.OUTER_LOOP[globalIdx]
                    buildArrowPath(
                        centerX = (coord.col + 0.5f) * cell,
                        centerY = (coord.row + 0.5f) * cell,
                        radius = cell * 0.27f,
                        angleDeg = deg
                    )
                }

                onDrawBehind {
                    // Board base fill
                    drawRect(color = tileFill)

                    // Outer track cells (52 tiles)
                    LudoEngine.OUTER_LOOP.forEachIndexed { globalIdx, coord ->
                        val topLeft = Offset(coord.col * cell, coord.row * cell)
                        val startSeatIdx = LudoEngine.SEAT_START_OFFSETS.indexOf(globalIdx)
                        val cellBg = when {
                            startSeatIdx >= 0 -> LudoSeat.fromIndex(startSeatIdx).color
                            globalIdx in LudoEngine.STAR_GLOBAL_INDICES ->
                                if (isDark) Color(0xFF222436) else Color(0xFFF3EFE6)
                            else -> tileFill
                        }
                        drawRect(color = cellBg, topLeft = topLeft, size = Size(cell, cell))
                        drawRect(
                            color = gridLine,
                            topLeft = topLeft,
                            size = Size(cell, cell),
                            style = Stroke(width = 1.1f)
                        )
                    }

                    // 4 Colored Home Lanes (5 tiles each)
                    LudoEngine.HOME_LANES.forEach { (seatIdx, coords) ->
                        val seat = LudoSeat.fromIndex(seatIdx)
                        val laneColor = seat.color.copy(alpha = if (isDark) 0.85f else 0.90f)
                        coords.forEach { coord ->
                            val topLeft = Offset(coord.col * cell, coord.row * cell)
                            drawRect(color = laneColor, topLeft = topLeft, size = Size(cell, cell))
                            drawRect(
                                color = gridLine,
                                topLeft = topLeft,
                                size = Size(cell, cell),
                                style = Stroke(width = 1.1f)
                            )
                        }
                    }

                    // 4 Corner Yards (6x6 each)
                    val yardOrigins = listOf(
                        0 to Offset(0f, 0f),
                        1 to Offset(9f * cell, 0f),
                        2 to Offset(9f * cell, 9f * cell),
                        3 to Offset(0f, 9f * cell)
                    )
                    yardOrigins.forEach { (seatIdx, origin) ->
                        val seat = LudoSeat.fromIndex(seatIdx)
                        val yardSize = 6f * cell
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(seat.color, seat.darkColor),
                                start = origin,
                                end = Offset(origin.x + yardSize, origin.y + yardSize)
                            ),
                            topLeft = origin,
                            size = Size(yardSize, yardSize)
                        )
                        // Inner rounded yard panel
                        val inset = cell * 0.72f
                        drawRoundRect(
                            color = yardInnerBg,
                            topLeft = Offset(origin.x + inset, origin.y + inset),
                            size = Size(yardSize - inset * 2f, yardSize - inset * 2f),
                            cornerRadius = CornerRadius(cell * 0.55f, cell * 0.55f)
                        )
                        // 4 circular base slots
                        LudoEngine.BASE_SLOT_CENTERS[seatIdx]?.forEach { pt ->
                            val slotCenter = Offset(pt.colF * cell, pt.rowF * cell)
                            drawCircle(
                                color = seat.color.copy(alpha = if (isDark) 0.22f else 0.16f),
                                radius = cell * 0.52f,
                                center = slotCenter
                            )
                            drawCircle(
                                color = seat.color.copy(alpha = 0.85f),
                                radius = cell * 0.52f,
                                center = slotCenter,
                                style = Stroke(width = cell * 0.09f)
                            )
                        }
                    }

                    // Safe Stars on {8, 21, 34, 47}
                    starPaths.forEach { path ->
                        drawPath(path = path, color = starColor.copy(alpha = 0.85f))
                    }

                    // Colored Start Directional Arrows on {0, 13, 26, 39}
                    startArrows.forEach { path ->
                        drawPath(
                            path = path,
                            color = Color.White,
                            style = Stroke(
                                width = cell * 0.11f,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }

                    // Center 3x3 Home Triangles
                    drawPath(redTri, color = LudoSeat.RED.color)
                    drawPath(greenTri, color = LudoSeat.GREEN.color)
                    drawPath(yellowTri, color = LudoSeat.YELLOW.color)
                    drawPath(blueTri, color = LudoSeat.BLUE.color)

                    // Crisp dividers around center home
                    val dividerColor = if (isDark) Color(0xFF0E0E14) else Color.White
                    drawLine(dividerColor, Offset(leftX, topY), Offset(rightX, bottomY), strokeWidth = 2.2f)
                    drawLine(dividerColor, Offset(rightX, topY), Offset(leftX, bottomY), strokeWidth = 2.2f)
                    drawRect(
                        color = dividerColor,
                        topLeft = Offset(leftX, topY),
                        size = Size(3f * cell, 3f * cell),
                        style = Stroke(width = 2.4f)
                    )
                    // Center medallion
                    drawCircle(color = dividerColor, radius = cell * 0.34f, center = Offset(cx, cy))
                    drawCircle(
                        color = Color(0xFFFACC15),
                        radius = cell * 0.22f,
                        center = Offset(cx, cy)
                    )

                    // Outer board border
                    drawRoundRect(
                        color = gridLine,
                        size = size,
                        cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }
    ) {
        // 2. Lightweight Dynamic Token Overlay Canvas + Touch Hit-Testing
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(game.seq, mySeat, isMyMovePhase, validSet, seatsToRender) {
                    detectTapGestures { tapOffset ->
                        if (!isMyMovePhase || mySeat == null || validSet.isEmpty()) return@detectTapGestures
                        val cell = size.width / 15f
                        val placements = computeTokenVisualPlacements(
                            game = game,
                            seatsToRender = seatsToRender,
                            movingAnim = null,
                            moveProgress = 1f,
                            captureAnim = null,
                            captureProgress = 1f,
                            cellPx = cell
                        )
                        val bestHit = placements
                            .filter { it.seat == mySeat && it.tokenIdx in validSet }
                            .map { it to hypot(tapOffset.x - it.center.x, tapOffset.y - it.center.y) }
                            .filter { (_, dist) -> dist <= maxOf(minTouchRadiusPx, cell * 0.95f) }
                            .minByOrNull { (_, dist) -> dist }
                            ?.first

                        if (bestHit != null) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTokenTapped(bestHit.tokenIdx)
                        }
                    }
                }
        ) {
            val cell = size.width / 15f
            val placements = computeTokenVisualPlacements(
                game = game,
                seatsToRender = seatsToRender,
                movingAnim = movingAnim,
                moveProgress = moveProgress.value,
                captureAnim = captureAnim,
                captureProgress = captureProgress.value,
                cellPx = cell
            )

            // Draw non-movable tokens first, then movable tokens & animating tokens on top
            val sortedPlacements = placements.sortedBy { p ->
                val isMovable = isMyMovePhase && p.seat == mySeat && p.tokenIdx in validSet
                when {
                    p.isAnimating -> 2
                    isMovable -> 1
                    else -> 0
                }
            }

            sortedPlacements.forEach { placement ->
                val seat = LudoSeat.fromIndex(placement.seat)
                val isMovable = isMyMovePhase && placement.seat == mySeat && placement.tokenIdx in validSet
                val radius = cell * 0.36f * placement.scale

                // Pulsing golden/white halo for tappable movable tokens
                if (isMovable) {
                    val haloRadius = radius * (1.35f + 0.35f * pulseProgress)
                    drawCircle(
                        color = Color.White.copy(alpha = 0.72f - 0.42f * pulseProgress),
                        radius = haloRadius,
                        center = placement.center,
                        style = Stroke(width = cell * 0.11f)
                    )
                    drawCircle(
                        color = seat.color.copy(alpha = 0.30f),
                        radius = haloRadius * 0.92f,
                        center = placement.center
                    )
                }

                // Soft elevation drop shadow (shrinks slightly when bouncing higher)
                val shadowScale = (1f - placement.liftFraction * 0.25f).coerceIn(0.65f, 1f)
                drawCircle(
                    color = Color.Black.copy(alpha = 0.35f),
                    radius = radius * 1.02f * shadowScale,
                    center = Offset(
                        placement.center.x,
                        placement.center.y + cell * 0.10f + placement.liftPx * 0.3f
                    )
                )

                val liftedCenter = Offset(
                    x = placement.center.x,
                    y = placement.center.y - placement.liftPx
                )

                // Outer crisp ring
                drawCircle(
                    color = Color.White,
                    radius = radius,
                    center = liftedCenter
                )
                // Glossy seat color pawn body
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            seat.color.copy(alpha = 1f),
                            seat.darkColor
                        ),
                        center = Offset(liftedCenter.x - radius * 0.28f, liftedCenter.y - radius * 0.28f),
                        radius = radius * 1.15f
                    ),
                    radius = radius * 0.80f,
                    center = liftedCenter
                )
                // Inner specular highlight dot
                drawCircle(
                    color = Color.White.copy(alpha = 0.65f),
                    radius = radius * 0.24f,
                    center = Offset(liftedCenter.x - radius * 0.24f, liftedCenter.y - radius * 0.24f)
                )
            }
        }
    }
}

private data class TokenVisualPlacement(
    val seat: Int,
    val tokenIdx: Int,
    val center: Offset,
    val scale: Float,
    val liftPx: Float,
    val liftFraction: Float,
    val isAnimating: Boolean
)

private fun computeTokenVisualPlacements(
    game: LudoGameState,
    seatsToRender: List<Int>,
    movingAnim: ActiveTokenAnim?,
    moveProgress: Float,
    captureAnim: ActiveTokenAnim?,
    captureProgress: Float,
    cellPx: Float
): List<TokenVisualPlacement> {
    val result = ArrayList<TokenVisualPlacement>(16)

    // Group stationary tokens by board key so co-located tokens micro-cluster neatly
    data class StationaryRef(val seat: Int, val tokenIdx: Int, val step: Int, val basePoint: BoardPoint)
    val groups = LinkedHashMap<String, MutableList<StationaryRef>>()

    for (seat in seatsToRender) {
        val steps = game.tokensForSeat(seat)
        for (tokenIdx in 0 until LudoEngine.TOKENS_PER_SEAT) {
            val isMoving = movingAnim?.seat == seat && movingAnim.tokenIdx == tokenIdx
            val isCaptured = captureAnim?.seat == seat && captureAnim.tokenIdx == tokenIdx
            if (isMoving || isCaptured) continue

            val step = steps.getOrElse(tokenIdx) { LudoEngine.BASE_STEP }
            val point = LudoEngine.tokenBoardCenter(seat, tokenIdx, step)
            val key = if (step == LudoEngine.BASE_STEP) {
                "base_${seat}_$tokenIdx"
            } else {
                val coord = LudoEngine.stepToGridCoord(seat, step)
                if (coord != null) "cell_${coord.row}_${coord.col}" else "pt_${point.rowF}_${point.colF}"
            }
            groups.getOrPut(key) { mutableListOf() }
                .add(StationaryRef(seat, tokenIdx, step, point))
        }
    }

    groups.values.forEach { bucket ->
        val count = bucket.size
        val scale = when {
            count <= 1 -> 1.0f
            count == 2 -> 0.78f
            count <= 4 -> 0.70f
            else -> 0.60f
        }
        val clusterRadius = when {
            count <= 1 -> 0f
            count == 2 -> cellPx * 0.21f
            else -> cellPx * 0.24f
        }
        bucket.forEachIndexed { idx, ref ->
            val cx = ref.basePoint.colF * cellPx
            val cy = ref.basePoint.rowF * cellPx
            val offset = if (count <= 1) {
                Offset.Zero
            } else {
                val angle = (2.0 * PI * idx / count) - PI / 4.0
                Offset(
                    x = (cos(angle) * clusterRadius).toFloat(),
                    y = (sin(angle) * clusterRadius).toFloat()
                )
            }
            result.add(
                TokenVisualPlacement(
                    seat = ref.seat,
                    tokenIdx = ref.tokenIdx,
                    center = Offset(cx + offset.x, cy + offset.y),
                    scale = scale,
                    liftPx = 0f,
                    liftFraction = 0f,
                    isAnimating = false
                )
            )
        }
    }

    // Add actively hopping token with smooth per-tile sinusoidal bounce arc
    movingAnim?.let { anim ->
        val sample = interpolateAnimPath(anim, moveProgress, cellPx, bounceHeight = cellPx * 0.42f)
        result.add(sample)
    }

    // Add actively returning captured token
    captureAnim?.let { anim ->
        val sample = interpolateAnimPath(anim, captureProgress, cellPx, bounceHeight = cellPx * 0.30f)
        result.add(sample)
    }

    return result
}

private fun interpolateAnimPath(
    anim: ActiveTokenAnim,
    progress: Float,
    cellPx: Float,
    bounceHeight: Float
): TokenVisualPlacement {
    val path = anim.path
    if (path.size <= 1) {
        val pt = LudoEngine.tokenBoardCenter(anim.seat, anim.tokenIdx, path.firstOrNull() ?: LudoEngine.BASE_STEP)
        return TokenVisualPlacement(
            seat = anim.seat,
            tokenIdx = anim.tokenIdx,
            center = Offset(pt.colF * cellPx, pt.rowF * cellPx),
            scale = 1.05f,
            liftPx = 0f,
            liftFraction = 0f,
            isAnimating = true
        )
    }
    val segments = path.size - 1
    val scaled = (progress.coerceIn(0f, 1f)) * segments
    val segIndex = scaled.toInt().coerceIn(0, segments - 1)
    val localT = (scaled - segIndex).coerceIn(0f, 1f)

    val fromPt = LudoEngine.tokenBoardCenter(anim.seat, anim.tokenIdx, path[segIndex])
    val toPt = LudoEngine.tokenBoardCenter(anim.seat, anim.tokenIdx, path[segIndex + 1])

    val col = fromPt.colF + (toPt.colF - fromPt.colF) * localT
    val row = fromPt.rowF + (toPt.rowF - fromPt.rowF) * localT
    val bounce = sin(localT * PI).toFloat()

    return TokenVisualPlacement(
        seat = anim.seat,
        tokenIdx = anim.tokenIdx,
        center = Offset(col * cellPx, row * cellPx),
        scale = 1.08f + 0.08f * bounce,
        liftPx = bounce * bounceHeight,
        liftFraction = bounce,
        isAnimating = true
    )
}

private fun buildStarPath(centerX: Float, centerY: Float, outerR: Float, innerR: Float): Path {
    val path = Path()
    val points = 5
    for (i in 0 until points * 2) {
        val r = if (i % 2 == 0) outerR else innerR
        val angle = (i * PI / points) - PI / 2.0
        val x = centerX + (r * cos(angle)).toFloat()
        val y = centerY + (r * sin(angle)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

private fun buildArrowPath(centerX: Float, centerY: Float, radius: Float, angleDeg: Float): Path {
    val rad = angleDeg * (PI / 180.0)
    fun rot(dx: Float, dy: Float): Offset {
        val rx = (dx * cos(rad) - dy * sin(rad)).toFloat()
        val ry = (dx * sin(rad) + dy * cos(rad)).toFloat()
        return Offset(centerX + rx, centerY + ry)
    }
    val tail = rot(-radius * 0.75f, 0f)
    val tip = rot(radius * 0.82f, 0f)
    val wing1 = rot(radius * 0.15f, -radius * 0.58f)
    val wing2 = rot(radius * 0.15f, radius * 0.58f)
    return Path().apply {
        moveTo(tail.x, tail.y)
        lineTo(tip.x, tip.y)
        moveTo(wing1.x, wing1.y)
        lineTo(tip.x, tip.y)
        lineTo(wing2.x, wing2.y)
    }
}

/**
 * Crisp custom-drawn mini 4-color Ludo board/dice emblem for the Chats Hub Top App Bar.
 */
@Composable
fun LudoTopBarEmblem(
    hasActiveRoom: Boolean,
    size: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "ludo_emblem_glow")
    val glowAlpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_alpha"
    )

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val gap = w * 0.08f
        val quad = (w - gap * 3f) / 2f
        val corner = CornerRadius(w * 0.14f, w * 0.14f)

        if (hasActiveRoom) {
            drawCircle(
                color = LudoSeat.GREEN.color.copy(alpha = glowAlpha * 0.42f),
                radius = w * 0.64f,
                center = Offset(w / 2f, h / 2f)
            )
        }

        // 4 quadrant board squares (Red, Green, Blue, Yellow)
        drawRoundRect(
            color = LudoSeat.RED.color,
            topLeft = Offset(gap, gap),
            size = Size(quad, quad),
            cornerRadius = corner
        )
        drawRoundRect(
            color = LudoSeat.GREEN.color,
            topLeft = Offset(gap * 2f + quad, gap),
            size = Size(quad, quad),
            cornerRadius = corner
        )
        drawRoundRect(
            color = LudoSeat.BLUE.color,
            topLeft = Offset(gap, gap * 2f + quad),
            size = Size(quad, quad),
            cornerRadius = corner
        )
        drawRoundRect(
            color = LudoSeat.YELLOW.color,
            topLeft = Offset(gap * 2f + quad, gap * 2f + quad),
            size = Size(quad, quad),
            cornerRadius = corner
        )

        // Crisp center dice diamond
        val cx = w / 2f
        val cy = h / 2f
        val dr = w * 0.18f
        val diamond = Path().apply {
            moveTo(cx, cy - dr)
            lineTo(cx + dr, cy)
            lineTo(cx, cy + dr)
            lineTo(cx - dr, cy)
            close()
        }
        drawPath(diamond, color = Color.White)
        drawCircle(color = Color(0xFF121218), radius = w * 0.055f, center = Offset(cx, cy))

        // Live active room indicator dot
        if (hasActiveRoom) {
            drawCircle(
                color = Color(0xFF0B0B0E),
                radius = w * 0.17f,
                center = Offset(w * 0.88f, h * 0.14f)
            )
            drawCircle(
                color = LudoSeat.GREEN.color,
                radius = w * 0.12f,
                center = Offset(w * 0.88f, h * 0.14f)
            )
        }
    }
}
