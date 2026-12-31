package com.example.ludo.desktop.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ludo.LudoBoardGeometry
import com.example.ludo.LudoEngine
import com.example.ludo.LudoGamePhase
import com.example.ludo.LudoGameState
import com.example.ludo.LudoRoomSnapshot
import com.example.ludo.LudoSeat
import com.example.ludo.LudoTapCandidate
import com.example.ludo.LudoTapResolution
import kotlinx.coroutines.launch
import java.awt.Cursor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * Interactive Skia Ludo Board supporting 2–4P (exact 15×15 shortened-yard geometry)
 * and 5–6P (radial hexagonal board), with mouse hover highlights and 1-click moves.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun LudoDesktopBoardCanvas(
    snapshot: LudoRoomSnapshot,
    localSeat: Int,
    validTokenIndices: Set<Int>,
    isMyTurnToMove: Boolean,
    onTokenClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalNothingPalette.current
    val isSixPlayer = snapshot.isSixPlayerBoard
    val game = snapshot.game
    val rules = snapshot.meta.effectiveRules
    val controlSeat = LudoEngine.effectiveControllableSeat(
        game.tokens, localSeat, game.finishOrder, rules, isSixPlayer
    )

    val pulseTransition = rememberInfiniteTransition(label = "legal_pulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_val"
    )

    var hoveredTokenKey by remember { mutableStateOf<String?>(null) }
    var boardSizePx by remember { mutableStateOf(0f) }

    val rotationSteps = if (isSixPlayer) 0 else (-LudoEngine.seatToCanonicalCorner(localSeat)).mod(4)

    fun computeTokenPositions(sizePx: Float): List<RenderedToken> {
        if (sizePx <= 0f) return emptyList()
        val result = mutableListOf<RenderedToken>()
        val cellPx = if (isSixPlayer) sizePx / 17f else LudoBoardGeometry.trackCellMinSizePx(sizePx)

        if (!isSixPlayer) {
            // Group tokens sharing the same canonical tile so stacked tokens fan out cleanly
            val tileGroups = LinkedHashMap<String, MutableList<Pair<Int, Int>>>()
            snapshot.activeSeats.forEach { seat ->
                val list = game.tokensForSeat(seat)
                list.forEachIndexed { idx, step ->
                    val key = if (step == LudoEngine.BASE_STEP) {
                        "base_${seat}_$idx"
                    } else {
                        val c = LudoEngine.stepToGridCoord(seat, step)
                        if (c != null) "tile_${c.row}_${c.col}" else "base_${seat}_$idx"
                    }
                    tileGroups.getOrPut(key) { mutableListOf() }.add(seat to idx)
                }
            }
            for ((_, group) in tileGroups) {
                group.forEachIndexed { gIdx, (seat, tokenIdx) ->
                    val step = game.tokensForSeat(seat).getOrElse(tokenIdx) { LudoEngine.BASE_STEP }
                    val center = LudoEngine.tokenBoardCenter(seat, tokenIdx, step)
                    val (ox, oy) = LudoEngine.tokenStackOffset(gIdx, group.size, cellPx)
                    val (sx, sy) = LudoBoardGeometry.logicalPointToScreen(
                        u = center.colF,
                        v = center.rowF,
                        boardSizePx = sizePx,
                        rotationSteps = rotationSteps,
                        stackOffsetX = ox,
                        stackOffsetY = oy
                    )
                    val movable = isMyTurnToMove && seat == controlSeat && tokenIdx in validTokenIndices
                    result.add(
                        RenderedToken(
                            seat = seat,
                            tokenIdx = tokenIdx,
                            step = step,
                            screenX = sx,
                            screenY = sy,
                            radius = cellPx * 0.42f,
                            isMovable = movable,
                            destinationPos = if (step == LudoEngine.BASE_STEP) LudoEngine.START_STEP else step + game.diceValue
                        )
                    )
                }
            }
        } else {
            // 5P/6P radial hex layout positions
            val cx = sizePx / 2f
            val cy = sizePx / 2f
            val outerR = sizePx * 0.43f
            val innerR = sizePx * 0.14f
            val groups = LinkedHashMap<String, MutableList<Pair<Int, Int>>>()
            snapshot.activeSeats.forEach { seat ->
                game.tokensForSeat(seat).forEachIndexed { idx, step ->
                    val key = if (step == LudoEngine.BASE_STEP) "hb_${seat}_$idx"
                    else if (step == LudoEngine.SIX_HOME_STEP) "hh_$seat"
                    else if (step >= LudoEngine.SIX_HOME_LANE_START_STEP) "hl_${seat}_$step"
                    else "hg_${LudoEngine.toGlobalOuterIndex(seat, step, true)}"
                    groups.getOrPut(key) { mutableListOf() }.add(seat to idx)
                }
            }
            for ((_, group) in groups) {
                group.forEachIndexed { gIdx, (seat, tokenIdx) ->
                    val step = game.tokensForSeat(seat).getOrElse(tokenIdx) { LudoEngine.BASE_STEP }
                    val (bx, by) = hexTokenPoint(seat, tokenIdx, step, localSeat, cx, cy, outerR, innerR)
                    val (ox, oy) = LudoEngine.tokenStackOffset(gIdx, group.size, cellPx)
                    val movable = isMyTurnToMove && seat == controlSeat && tokenIdx in validTokenIndices
                    result.add(
                        RenderedToken(
                            seat = seat,
                            tokenIdx = tokenIdx,
                            step = step,
                            screenX = bx + ox,
                            screenY = by + oy,
                            radius = sizePx * 0.024f,
                            isMovable = movable,
                            destinationPos = if (step == LudoEngine.BASE_STEP) LudoEngine.START_STEP else step + game.diceValue
                        )
                    )
                }
            }
        }
        return result
    }

    // Smoothly animate token positions on move without fighting resize snaps
    val animatedTokenPositions = remember { mutableMapOf<String, Animatable<Offset, AnimationVector2D>>() }
    val lastBoardSizeRef = remember { mutableStateOf(0f) }
    val lastRotationRef = remember { mutableStateOf(rotationSteps) }
    LaunchedEffect(game.tokens, boardSizePx, rotationSteps, isSixPlayer) {
        if (boardSizePx <= 0f) return@LaunchedEffect
        val instantSnap = kotlin.math.abs(boardSizePx - lastBoardSizeRef.value) > 1f ||
            rotationSteps != lastRotationRef.value
        lastBoardSizeRef.value = boardSizePx
        lastRotationRef.value = rotationSteps
        val targets = computeTokenPositions(boardSizePx)
        targets.forEach { t ->
            val key = "${t.seat}_${t.tokenIdx}"
            val targetOffset = Offset(t.screenX, t.screenY)
            val anim = animatedTokenPositions.getOrPut(key) {
                Animatable(targetOffset, Offset.VectorConverter)
            }
            if (instantSnap) {
                anim.snapTo(targetOffset)
            } else if ((anim.targetValue - targetOffset).getDistance() > 1f) {
                launch {
                    anim.animateTo(
                        targetValue = targetOffset,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                }
            }
        }
    }

    val isHoveringMovable = hoveredTokenKey != null

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(18.dp))
            .background(palette.surfaceCard)
            .border(1.5.dp, palette.hairlineStrong, RoundedCornerShape(18.dp))
            .onSizeChanged { boardSizePx = min(it.width, it.height).toFloat() }
            .pointerHoverIcon(
                if (isHoveringMovable) PointerIcon(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR))
                else PointerIcon.Default
            )
            .onPointerEvent(PointerEventType.Move) { ev ->
                val pos = ev.changes.firstOrNull()?.position ?: return@onPointerEvent
                val tokens = computeTokenPositions(boardSizePx)
                val hit = tokens
                    .filter { it.isMovable }
                    .map { it to hypot(pos.x - it.screenX, pos.y - it.screenY) }
                    .filter { (t, d) -> d <= maxOf(t.radius * 1.45f, 22f) }
                    .minByOrNull { it.second }
                    ?.first
                hoveredTokenKey = hit?.let { "${it.seat}_${it.tokenIdx}" }
            }
            .onPointerEvent(PointerEventType.Exit) {
                hoveredTokenKey = null
            }
            .onPointerEvent(PointerEventType.Press) { ev ->
                if (!isMyTurnToMove || game.phase != LudoGamePhase.MOVE) return@onPointerEvent
                val pos = ev.changes.firstOrNull()?.position ?: return@onPointerEvent
                val tokens = computeTokenPositions(boardSizePx)
                val candidates = tokens
                    .filter { it.seat == controlSeat }
                    .map {
                        LudoTapCandidate(
                            tokenId = it.tokenIdx,
                            screenX = it.screenX,
                            screenY = it.screenY,
                            pos = it.step,
                            isMovable = it.isMovable,
                            destinationPos = it.destinationPos
                        )
                    }
                val cellPx = if (isSixPlayer) boardSizePx / 17f else LudoBoardGeometry.trackCellMinSizePx(boardSizePx)
                when (val res = LudoEngine.resolveLudoTokenTap(pos.x, pos.y, candidates, cellPx, 24f)) {
                    is LudoTapResolution.Move -> onTokenClick(res.tokenId)
                    is LudoTapResolution.Ambiguous -> res.matchingTokens.firstOrNull()?.let { onTokenClick(it.tokenId) }
                    is LudoTapResolution.Ignored -> Unit
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sizePx = min(size.width, size.height)
            val boardLine = if (palette.isDark) Color(0xFF3E3E48) else Color(0xFF232326)
            val trackBg = if (palette.isDark) Color(0xFF1D1D24) else Color(0xFFFAF9F5)

            if (!isSixPlayer) {
                drawSquare4PBoard(
                    sizePx = sizePx,
                    rotationSteps = rotationSteps,
                    trackBg = trackBg,
                    boardLine = boardLine
                )
            } else {
                drawHex6PBoard(
                    sizePx = sizePx,
                    localSeat = localSeat,
                    activeSeats = snapshot.activeSeats.toSet(),
                    trackBg = trackBg,
                    boardLine = boardLine
                )
            }

            val tokens = computeTokenPositions(sizePx)
            // Draw stationary tokens first, movable tokens on top for clear visibility
            tokens.sortedBy { if (it.isMovable) 1 else 0 }.forEach { t ->
                val key = "${t.seat}_${t.tokenIdx}"
                val isHovered = hoveredTokenKey == key
                val animPos = animatedTokenPositions[key]?.value
                val drawToken = if (animPos != null && kotlin.math.abs(boardSizePx - sizePx) <= 1f) {
                    t.copy(screenX = animPos.x, screenY = animPos.y)
                } else t
                drawTokenPawn(drawToken, pulse, isHovered, rules.colorblindShapes, boardLine)
            }
        }
    }
}

private data class RenderedToken(
    val seat: Int,
    val tokenIdx: Int,
    val step: Int,
    val screenX: Float,
    val screenY: Float,
    val radius: Float,
    val isMovable: Boolean,
    val destinationPos: Int
)

private fun DrawScope.drawSquare4PBoard(
    sizePx: Float,
    rotationSteps: Int,
    trackBg: Color,
    boardLine: Color
) {
    drawRect(color = trackBg, size = Size(sizePx, sizePx))

    // 1. Draw the 4 shortened corner yards (5.70 / 15 = 38%)
    val yardRects = listOf(
        Triple(0, Pair(0f, 0f), Pair(6f, 6f)),
        Triple(1, Pair(9f, 0f), Pair(15f, 6f)),
        Triple(2, Pair(9f, 9f), Pair(15f, 15f)),
        Triple(3, Pair(0f, 9f), Pair(6f, 15f))
    )
    yardRects.forEach { (seat, p0, p1) ->
        val sColor = LudoSeat.fromIndex(seat).composeColor()
        val sSoft = LudoSeat.fromIndex(seat).composeSoftTint()
        val bounds = LudoBoardGeometry.logicalRectToScreenBounds(p0.first, p0.second, p1.first, p1.second, sizePx, rotationSteps)
        drawRect(
            color = sColor,
            topLeft = Offset(bounds.left, bounds.top),
            size = Size(bounds.width, bounds.height)
        )
        drawRect(
            color = boardLine,
            topLeft = Offset(bounds.left, bounds.top),
            size = Size(bounds.width, bounds.height),
            style = Stroke(width = 2f)
        )
        // Inner ceramic white nest tray
        val pad = bounds.width * 0.14f
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(bounds.left + pad, bounds.top + pad),
            size = Size(bounds.width - pad * 2f, bounds.height - pad * 2f),
            cornerRadius = CornerRadius(pad * 0.6f, pad * 0.6f)
        )
        drawRoundRect(
            color = boardLine.copy(alpha = 0.25f),
            topLeft = Offset(bounds.left + pad, bounds.top + pad),
            size = Size(bounds.width - pad * 2f, bounds.height - pad * 2f),
            cornerRadius = CornerRadius(pad * 0.6f, pad * 0.6f),
            style = Stroke(width = 1.5f)
        )
        // Base slot rings
        val slotCenters = LudoBoardGeometry.baseSlotCentersPx(seat, sizePx, rotationSteps)
        val slotR = bounds.width * 0.095f
        slotCenters.forEach { (sx, sy) ->
            drawCircle(color = sSoft, radius = slotR, center = Offset(sx, sy))
            drawCircle(color = sColor, radius = slotR, center = Offset(sx, sy), style = Stroke(width = 2.2f))
        }
    }

    // 2. Draw 52 outer track tiles
    LudoEngine.OUTER_LOOP.forEachIndexed { globalIdx, coord ->
        val bounds = LudoBoardGeometry.logicalRectToScreenBounds(
            coord.col.toFloat(), coord.row.toFloat(),
            coord.col + 1f, coord.row + 1f,
            sizePx, rotationSteps
        )
        val fillColor = when (globalIdx) {
            0 -> LudoSeat.RED.composeColor()
            13 -> LudoSeat.GREEN.composeColor()
            26 -> LudoSeat.YELLOW.composeColor()
            39 -> LudoSeat.BLUE.composeColor()
            else -> trackBg
        }
        drawRect(
            color = fillColor,
            topLeft = Offset(bounds.left, bounds.top),
            size = Size(bounds.width, bounds.height)
        )
        drawRect(
            color = boardLine.copy(alpha = 0.45f),
            topLeft = Offset(bounds.left, bounds.top),
            size = Size(bounds.width, bounds.height),
            style = Stroke(width = 1.2f)
        )
        if (globalIdx in LudoEngine.STAR_GLOBAL_INDICES) {
            drawStar(
                center = Offset(bounds.centerX, bounds.centerY),
                outerRadius = min(bounds.width, bounds.height) * 0.34f,
                color = boardLine.copy(alpha = 0.65f)
            )
        }
    }

    // 3. Draw colored home lanes (5 tiles each)
    LudoEngine.HOME_LANES.forEach { (seat, coords) ->
        val seatColor = LudoSeat.fromIndex(seat).composeColor()
        coords.forEach { coord ->
            val bounds = LudoBoardGeometry.logicalRectToScreenBounds(
                coord.col.toFloat(), coord.row.toFloat(),
                coord.col + 1f, coord.row + 1f,
                sizePx, rotationSteps
            )
            drawRect(
                color = seatColor,
                topLeft = Offset(bounds.left, bounds.top),
                size = Size(bounds.width, bounds.height)
            )
            drawRect(
                color = boardLine.copy(alpha = 0.4f),
                topLeft = Offset(bounds.left, bounds.top),
                size = Size(bounds.width, bounds.height),
                style = Stroke(width = 1.2f)
            )
        }
    }

    // 4. Draw central Home Sanctuary triangles
    val homeBounds = LudoBoardGeometry.logicalRectToScreenBounds(6f, 6f, 9f, 9f, sizePx, rotationSteps)
    val center = Offset(homeBounds.centerX, homeBounds.centerY)
    val tl = LudoBoardGeometry.logicalPointToScreen(6f, 6f, sizePx, rotationSteps)
    val tr = LudoBoardGeometry.logicalPointToScreen(9f, 6f, sizePx, rotationSteps)
    val br = LudoBoardGeometry.logicalPointToScreen(9f, 9f, sizePx, rotationSteps)
    val bl = LudoBoardGeometry.logicalPointToScreen(6f, 9f, sizePx, rotationSteps)

    val triangles = listOf(
        Triple(LudoSeat.RED.composeColor(), bl, tl),
        Triple(LudoSeat.GREEN.composeColor(), tl, tr),
        Triple(LudoSeat.YELLOW.composeColor(), tr, br),
        Triple(LudoSeat.BLUE.composeColor(), br, bl)
    )
    triangles.forEach { (color, a, b) ->
        val path = Path().apply {
            moveTo(center.x, center.y)
            lineTo(a.first, a.second)
            lineTo(b.first, b.second)
            close()
        }
        drawPath(path, color = color)
        drawPath(path, color = boardLine, style = Stroke(width = 1.6f))
    }
    drawCircle(color = Color.White, radius = homeBounds.width * 0.14f, center = center)
    drawCircle(color = boardLine, radius = homeBounds.width * 0.14f, center = center, style = Stroke(width = 2f))
}

private fun DrawScope.drawHex6PBoard(
    sizePx: Float,
    localSeat: Int,
    activeSeats: Set<Int>,
    trackBg: Color,
    boardLine: Color
) {
    val cx = sizePx / 2f
    val cy = sizePx / 2f
    val outerR = sizePx * 0.43f
    val innerR = sizePx * 0.14f
    val tileR = sizePx * 0.025f

    drawRect(color = trackBg, size = Size(sizePx, sizePx))

    // Draw radial rings and seat base pods for 6 arms
    for (arm in 0..5) {
        val seat = LudoSeat.fromIndex(arm)
        val isActive = arm in activeSeats
        val angleRad = Math.toRadians(LudoEngine.hexArmAngleDeg(arm, localSeat))
        val ux = cos(angleRad).toFloat()
        val uy = sin(angleRad).toFloat()

        // Home lane (5 steps)
        for (i in 1..5) {
            val frac = i / 6f
            val r = outerR - frac * (outerR - innerR)
            val px = cx + ux * r
            val py = cy + uy * r
            drawCircle(
                color = seat.composeColor().copy(alpha = if (isActive) 0.9f else 0.25f),
                radius = tileR,
                center = Offset(px, py)
            )
            drawCircle(color = boardLine.copy(alpha = 0.45f), radius = tileR, center = Offset(px, py), style = Stroke(1.2f))
        }

        // Base yard cluster on outer side
        val baseCenterR = outerR * 1.01f
        val baseOffsetAngle = Math.toRadians(LudoEngine.hexArmAngleDeg(arm, localSeat) + 27.0)
        val bx = cx + cos(baseOffsetAngle).toFloat() * baseCenterR * 0.86f
        val by = cy + sin(baseOffsetAngle).toFloat() * baseCenterR * 0.86f
        drawCircle(
            color = seat.composeColor().copy(alpha = if (isActive) 0.22f else 0.08f),
            radius = sizePx * 0.078f,
            center = Offset(bx, by)
        )
        drawCircle(
            color = seat.composeColor().copy(alpha = if (isActive) 0.85f else 0.3f),
            radius = sizePx * 0.078f,
            center = Offset(bx, by),
            style = Stroke(2f)
        )
    }

    // 78-node outer circular loop
    for (gIdx in 0 until LudoEngine.SIX_OUTER_LOOP_SIZE) {
        val (px, py) = hexGlobalOuterPoint(gIdx, localSeat, cx, cy, outerR)
        val startSeat = LudoEngine.SIX_SEAT_START_OFFSETS.indexOf(gIdx)
        val fill = if (startSeat >= 0) LudoSeat.fromIndex(startSeat).composeColor() else trackBg
        drawCircle(color = fill, radius = tileR * 0.74f, center = Offset(px, py))
        drawCircle(color = boardLine.copy(alpha = 0.45f), radius = tileR * 0.74f, center = Offset(px, py), style = Stroke(1.1f))
        if (gIdx in LudoEngine.SIX_STAR_GLOBAL_INDICES) {
            drawStar(Offset(px, py), tileR * 0.42f, boardLine.copy(alpha = 0.7f))
        }
    }

    // Central Home hexagon
    val hexPath = Path().apply {
        for (i in 0..5) {
            val ang = Math.toRadians(60.0 * i)
            val hx = cx + cos(ang).toFloat() * innerR
            val hy = cy + sin(ang).toFloat() * innerR
            if (i == 0) moveTo(hx, hy) else lineTo(hx, hy)
        }
        close()
    }
    drawPath(hexPath, color = Color.White)
    drawPath(hexPath, color = boardLine, style = Stroke(2.2f))
}

private fun hexGlobalOuterPoint(
    globalIdx: Int,
    localSeat: Int,
    cx: Float,
    cy: Float,
    outerR: Float
): Pair<Float, Float> {
    val baseAngle = LudoEngine.hexArmAngleDeg(0, localSeat)
    val deg = baseAngle + (globalIdx.toDouble() / LudoEngine.SIX_OUTER_LOOP_SIZE) * 360.0
    val rad = Math.toRadians(deg)
    return (cx + cos(rad).toFloat() * outerR) to (cy + sin(rad).toFloat() * outerR)
}

private fun hexTokenPoint(
    seat: Int,
    tokenIdx: Int,
    step: Int,
    localSeat: Int,
    cx: Float,
    cy: Float,
    outerR: Float,
    innerR: Float
): Pair<Float, Float> {
    if (step == LudoEngine.BASE_STEP) {
        val baseOffsetAngle = Math.toRadians(LudoEngine.hexArmAngleDeg(seat, localSeat) + 27.0)
        val bx = cx + cos(baseOffsetAngle).toFloat() * outerR * 0.87f
        val by = cy + sin(baseOffsetAngle).toFloat() * outerR * 0.87f
        val spread = outerR * 0.065f
        val dx = if (tokenIdx % 2 == 0) -spread else spread
        val dy = if (tokenIdx < 2) -spread else spread
        return (bx + dx) to (by + dy)
    }
    if (step == LudoEngine.SIX_HOME_STEP) {
        val ang = Math.toRadians(LudoEngine.hexArmAngleDeg(seat, localSeat))
        return (cx + cos(ang).toFloat() * innerR * 0.45f) to (cy + sin(ang).toFloat() * innerR * 0.45f)
    }
    if (step >= LudoEngine.SIX_HOME_LANE_START_STEP) {
        val laneIdx = (step - LudoEngine.SIX_HOME_LANE_START_STEP + 1).coerceIn(1, 5)
        val r = outerR - (laneIdx / 6f) * (outerR - innerR)
        val ang = Math.toRadians(LudoEngine.hexArmAngleDeg(seat, localSeat))
        return (cx + cos(ang).toFloat() * r) to (cy + sin(ang).toFloat() * r)
    }
    val gIdx = LudoEngine.toGlobalOuterIndex(seat, step, true) ?: 0
    return hexGlobalOuterPoint(gIdx, localSeat, cx, cy, outerR)
}

private fun DrawScope.drawTokenPawn(
    t: RenderedToken,
    pulse: Float,
    isHovered: Boolean,
    colorblindShapes: Boolean,
    outlineColor: Color
) {
    val seat = LudoSeat.fromIndex(t.seat)
    val c = Offset(t.screenX, t.screenY)
    val drawR = if (isHovered) t.radius * 1.16f else t.radius

    if (t.isMovable) {
        val ringR = drawR * (1.28f + 0.34f * pulse)
        drawCircle(
            color = Color(0xFFD71921).copy(alpha = 0.55f - 0.32f * pulse),
            radius = ringR,
            center = c,
            style = Stroke(width = if (isHovered) 3.8f else 2.8f)
        )
    }

    // Subtle ground drop shadow
    drawCircle(
        color = Color.Black.copy(alpha = 0.22f),
        radius = drawR,
        center = Offset(c.x, c.y + drawR * 0.16f)
    )
    // Outer white collar
    drawCircle(color = Color.White, radius = drawR, center = c)
    // Core seat color disk
    drawCircle(color = seat.composeColor(), radius = drawR * 0.80f, center = c)
    // Specular highlight dot
    drawCircle(
        color = Color.White.copy(alpha = 0.45f),
        radius = drawR * 0.26f,
        center = Offset(c.x - drawR * 0.25f, c.y - drawR * 0.25f)
    )
    drawCircle(
        color = outlineColor,
        radius = drawR,
        center = c,
        style = Stroke(width = if (isHovered) 2.5f else 1.7f)
    )

    if (colorblindShapes) {
        val markR = drawR * 0.36f
        when (t.seat.mod(6)) {
            0 -> drawCircle(Color.White, markR * 0.7f, c)
            1 -> drawRect(Color.White, Offset(c.x - markR * 0.6f, c.y - markR * 0.6f), Size(markR * 1.2f, markR * 1.2f))
            2 -> drawStar(c, markR, Color.White)
            else -> drawCircle(Color.White, markR * 0.7f, c, style = Stroke(2f))
        }
    }
}

private fun DrawScope.drawStar(center: Offset, outerRadius: Float, color: Color) {
    val path = Path()
    val innerRadius = outerRadius * 0.44f
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) outerRadius else innerRadius
        val angle = -PI / 2.0 + i * PI / 5.0
        val x = center.x + (cos(angle) * r).toFloat()
        val y = center.y + (sin(angle) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color = color)
}

/**
 * Crisp tactile die widget using Nothing OS styling with disciplined Red pips on 6.
 */
@Composable
fun LudoDiceWidget(
    value: Int,
    canRoll: Boolean,
    isRolling: Boolean,
    size: Dp = 76.dp,
    onClick: () -> Unit
) {
    val palette = LocalNothingPalette.current
    val pipColor = if (value == 6) palette.nothingRed else palette.inkPrimary
    val borderColor = if (canRoll) palette.nothingRed else palette.hairlineStrong
    val bgColor = if (canRoll) palette.surfaceCard else palette.surfaceLow

    val spinTransition = rememberInfiniteTransition(label = "dice_spin")
    val rollingAngle by spinTransition.animateFloat(
        initialValue = -14f,
        targetValue = 14f,
        animationSpec = infiniteRepeatable(
            animation = tween(95, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dice_angle"
    )
    val scaleAnim by animateFloatAsState(
        targetValue = if (isRolling) 0.92f else if (canRoll) 1.02f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 420f),
        label = "dice_scale"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                rotationZ = if (isRolling) rollingAngle else 0f
                scaleX = scaleAnim
                scaleY = scaleAnim
            }
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
            .border(if (canRoll) 2.dp else 1.2.dp, borderColor, RoundedCornerShape(16.dp))
            .clickable(enabled = canRoll && !isRolling, onClick = onClick)
    ) {
        if (value !in 1..6) {
            Text(
                text = if (isRolling) "···" else "ROLL",
                style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                color = if (canRoll) palette.nothingRedText else palette.inkTertiary
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = this.size.width
                val h = this.size.height
                val r = w * 0.088f
                val lx = w * 0.27f
                val cx = w * 0.50f
                val rx = w * 0.73f
                val ty = h * 0.27f
                val cy = h * 0.50f
                val by = h * 0.73f
                val pts = when (value) {
                    1 -> listOf(cx to cy)
                    2 -> listOf(lx to ty, rx to by)
                    3 -> listOf(lx to ty, cx to cy, rx to by)
                    4 -> listOf(lx to ty, rx to ty, lx to by, rx to by)
                    5 -> listOf(lx to ty, rx to ty, cx to cy, lx to by, rx to by)
                    else -> listOf(lx to ty, rx to ty, lx to cy, rx to cy, lx to by, rx to by)
                }
                pts.forEach { (px, py) ->
                    drawCircle(color = pipColor, radius = r, center = Offset(px, py))
                }
            }
        }
    }
}
