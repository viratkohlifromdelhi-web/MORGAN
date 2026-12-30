package com.example.tictactoe

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.nothingTokensFor
import kotlin.math.floor
import kotlinx.coroutines.launch

private val StrokeEaseOutCubic = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)

/**
 * Tactile ceramic matte (White Nothing OS) / OLED well (Dark) Tic Tac Toe canvas
 * supporting both `3×3` and `5×5` grids with:
 * - Animated `X` two-stroke draw (`180ms`, `EaseOutCubic`)
 * - Animated `O` circular sweep `0° → 360°` (`200ms`, `EaseOutCubic`)
 * - Animated glowing winning-line strike across exact winning `3`, `4`, or `5` cells
 * - Subtle last-move corner dot marker & tap press feedback
 * - Zero allocations inside `onDraw`; pure draw-phase animation reads for Redmi 10 smoothness.
 */
@Composable
fun TicTacToeBoardCanvas(
    board: String,
    boardSize: Int,
    xColor: Color,
    oColor: Color,
    winningLine: List<Int>,
    lastMoveIndex: Int,
    isInteractive: Boolean,
    roundKey: Any,
    onCellTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(colors.isDark)
    val reducedMotion = LocalReducedMotion.current
    val safeSize = if (boardSize == 5) 5 else 3
    val normalizedBoard = remember(board, safeSize) {
        TicTacToeEngine.normalizeBoard(board, safeSize)
    }

    val wellColor = if (colors.isDark) Color(0xFF111113) else Color(0xFFEAEAE3)
    val cellTileColor = if (colors.isDark) Color(0xFF17171A) else Color(0xFFFBFBF8)
    val dividerColor = if (colors.isDark) Color(0xFF2C2C31) else Color(0xFFD0D0C7)
    val rimColor = if (colors.isDark) tokens.hairline else Color(0xFFD4D4CC)
    val winSet = remember(winningLine) { winningLine.toSet() }

    // Per-cell stroke progress Animatables keyed by round so new rounds start clean
    val cellAnims = remember(roundKey, safeSize) {
        Array(safeSize * safeSize) { Animatable(1f) }
    }
    val prevSnapshot = remember(roundKey, safeSize) {
        mutableStateMapOf<Int, Char>()
    }
    val winLineProgress = remember(roundKey) { Animatable(0f) }
    var pressedCell by remember(roundKey, safeSize) { mutableIntStateOf(-1) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val latestInteractive by rememberUpdatedState(isInteractive)
    val latestBoard by rememberUpdatedState(normalizedBoard)
    val latestOnCellTap by rememberUpdatedState(onCellTap)

    // Initialize existing marks immediately on mount/round switch; animate only newly placed marks
    LaunchedEffect(normalizedBoard, roundKey, reducedMotion) {
        for (i in normalizedBoard.indices) {
            val ch = normalizedBoard[i]
            val prev = prevSnapshot[i]
            if (prev == null) {
                // First observation for this round: snap marks present before mount unless it's the active last move
                if (ch == 'X' || ch == 'O') {
                    if (i == lastMoveIndex && !reducedMotion && prevSnapshot.isNotEmpty()) {
                        cellAnims[i].snapTo(0f)
                        launch {
                            cellAnims[i].animateTo(
                                targetValue = 1f,
                                animationSpec = tween(
                                    durationMillis = if (ch == 'X') 180 else 200,
                                    easing = StrokeEaseOutCubic
                                )
                            )
                        }
                    } else {
                        cellAnims[i].snapTo(1f)
                    }
                } else {
                    cellAnims[i].snapTo(0f)
                }
                prevSnapshot[i] = ch
            } else if (prev != ch) {
                prevSnapshot[i] = ch
                if (ch == 'X' || ch == 'O') {
                    if (reducedMotion) {
                        cellAnims[i].snapTo(1f)
                    } else {
                        cellAnims[i].snapTo(0f)
                        val dur = if (ch == 'X') 180 else 200
                        launch {
                            cellAnims[i].animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = dur, easing = StrokeEaseOutCubic)
                            )
                        }
                    }
                } else {
                    cellAnims[i].snapTo(0f)
                }
            }
        }
    }

    LaunchedEffect(winningLine, roundKey, reducedMotion) {
        if (winningLine.size >= 2) {
            if (reducedMotion) {
                winLineProgress.snapTo(1f)
            } else {
                winLineProgress.snapTo(0f)
                winLineProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 320, delayMillis = 80, easing = StrokeEaseOutCubic)
                )
            }
        } else {
            winLineProgress.snapTo(0f)
        }
    }

    val winColor = remember(winningLine, normalizedBoard, xColor, oColor, tokens.nothingRed) {
        val firstIdx = winningLine.firstOrNull()
        val mark = firstIdx?.let { normalizedBoard.getOrNull(it) }
        when (mark) {
            'X' -> xColor
            'O' -> oColor
            else -> tokens.nothingRed
        }
    }

    val cornerShape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(cornerShape)
            .background(wellColor)
            .border(1.dp, rimColor, cornerShape)
            .drawWithCache {
                // Subtle corner registration ticks for industrial Nothing hardware feel
                val tickLen = 7.dp.toPx()
                val tickInset = 9.dp.toPx()
                val tickColor = dividerColor.copy(alpha = if (colors.isDark) 0.55f else 0.72f)
                val tickStroke = 1.dp.toPx()
                onDrawBehind {
                    val w = size.width
                    val h = size.height
                    // TL
                    drawLine(tickColor, Offset(tickInset, tickInset), Offset(tickInset + tickLen, tickInset), tickStroke)
                    drawLine(tickColor, Offset(tickInset, tickInset), Offset(tickInset, tickInset + tickLen), tickStroke)
                    // TR
                    drawLine(tickColor, Offset(w - tickInset, tickInset), Offset(w - tickInset - tickLen, tickInset), tickStroke)
                    drawLine(tickColor, Offset(w - tickInset, tickInset), Offset(w - tickInset, tickInset + tickLen), tickStroke)
                    // BL
                    drawLine(tickColor, Offset(tickInset, h - tickInset), Offset(tickInset + tickLen, h - tickInset), tickStroke)
                    drawLine(tickColor, Offset(tickInset, h - tickInset), Offset(tickInset, h - tickInset - tickLen), tickStroke)
                    // BR
                    drawLine(tickColor, Offset(w - tickInset, h - tickInset), Offset(w - tickInset - tickLen, h - tickInset), tickStroke)
                    drawLine(tickColor, Offset(w - tickInset, h - tickInset), Offset(w - tickInset, h - tickInset - tickLen), tickStroke)
                }
            }
            .padding(if (safeSize == 5) 12.dp else 16.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { canvasSize = it }
                .semantics {
                    contentDescription = "Tic Tac Toe ${safeSize} by $safeSize board"
                }
                .pointerInput(safeSize) {
                    detectTapGestures(
                        onPress = { offset ->
                            val idx = hitTestCell(offset, canvasSize, safeSize)
                            if (idx >= 0 && latestInteractive && latestBoard.getOrNull(idx) == TTT_EMPTY_CHAR) {
                                pressedCell = idx
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    if (pressedCell == idx) pressedCell = -1
                                }
                            }
                        },
                        onTap = { offset ->
                            if (!latestInteractive) return@detectTapGestures
                            val idx = hitTestCell(offset, canvasSize, safeSize)
                            if (idx in latestBoard.indices && latestBoard[idx] == TTT_EMPTY_CHAR) {
                                latestOnCellTap(idx)
                            }
                        }
                    )
                }
        ) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val gap = if (safeSize == 5) 5.dp.toPx() else 8.dp.toPx()
            val cellW = (w - gap * (safeSize - 1)) / safeSize.toFloat()
            val cellH = (h - gap * (safeSize - 1)) / safeSize.toFloat()
            val cellCorner = CornerRadius(if (safeSize == 5) 8.dp.toPx() else 12.dp.toPx())
            val strokePx = if (safeSize == 5) (cellW * 0.125f).coerceIn(4.dp.toPx(), 7.dp.toPx())
            else (cellW * 0.115f).coerceIn(7.dp.toPx(), 11.dp.toPx())
            val markInset = cellW * (if (safeSize == 5) 0.25f else 0.24f)
            val rimStroke = 1.dp.toPx()

            for (r in 0 until safeSize) {
                for (c in 0 until safeSize) {
                    val idx = r * safeSize + c
                    val left = c * (cellW + gap)
                    val top = r * (cellH + gap)
                    val isWinCell = idx in winSet
                    val isPressed = idx == pressedCell
                    val isLast = idx == lastMoveIndex && (normalizedBoard[idx] == 'X' || normalizedBoard[idx] == 'O')

                    val fillColor = when {
                        isWinCell -> winColor.copy(alpha = if (colors.isDark) 0.20f else 0.12f)
                        isPressed -> tokens.inkPrimary.copy(alpha = if (colors.isDark) 0.10f else 0.06f)
                        else -> cellTileColor
                    }
                    drawRoundRect(
                        color = fillColor,
                        topLeft = Offset(left, top),
                        size = Size(cellW, cellH),
                        cornerRadius = cellCorner
                    )
                    drawRoundRect(
                        color = if (isWinCell) winColor.copy(alpha = 0.65f) else dividerColor.copy(alpha = if (colors.isDark) 0.65f else 0.55f),
                        topLeft = Offset(left, top),
                        size = Size(cellW, cellH),
                        cornerRadius = cellCorner,
                        style = Stroke(width = if (isWinCell) 1.5.dp.toPx() else rimStroke)
                    )

                    // Last-move corner dot marker
                    if (isLast) {
                        val dotRadius = if (safeSize == 5) 2.5.dp.toPx() else 3.5.dp.toPx()
                        val dotColor = if (normalizedBoard[idx] == 'X') xColor else oColor
                        drawCircle(
                            color = dotColor.copy(alpha = 0.90f),
                            radius = dotRadius,
                            center = Offset(left + cellW - dotRadius - 5.dp.toPx(), top + dotRadius + 5.dp.toPx())
                        )
                    }

                    val ch = normalizedBoard[idx]
                    if (ch == 'X' || ch == 'O') {
                        val progress = cellAnims[idx].value.coerceIn(0f, 1f)
                        if (ch == 'X') {
                            drawAnimatedX(
                                left = left + markInset,
                                top = top + markInset,
                                span = minOf(cellW, cellH) - markInset * 2f,
                                color = xColor,
                                strokeWidth = strokePx,
                                progress = progress
                            )
                        } else {
                            drawAnimatedO(
                                left = left + markInset,
                                top = top + markInset,
                                span = minOf(cellW, cellH) - markInset * 2f,
                                color = oColor,
                                strokeWidth = strokePx,
                                progress = progress
                            )
                        }
                    }
                }
            }

            // Animated winning-line strike across exact winning 3, 4, or 5 cells
            val strikeProgress = winLineProgress.value.coerceIn(0f, 1f)
            if (winningLine.size >= 2 && strikeProgress > 0.001f) {
                val startIdx = winningLine.first()
                val endIdx = winningLine.last()
                val sr = startIdx / safeSize
                val sc = startIdx % safeSize
                val er = endIdx / safeSize
                val ec = endIdx % safeSize

                val startCenter = Offset(
                    sc * (cellW + gap) + cellW * 0.5f,
                    sr * (cellH + gap) + cellH * 0.5f
                )
                val endCenter = Offset(
                    ec * (cellW + gap) + cellW * 0.5f,
                    er * (cellH + gap) + cellH * 0.5f
                )
                val currentEnd = Offset(
                    startCenter.x + (endCenter.x - startCenter.x) * strikeProgress,
                    startCenter.y + (endCenter.y - startCenter.y) * strikeProgress
                )
                val haloWidth = if (safeSize == 5) 11.dp.toPx() else 14.dp.toPx()
                val coreWidth = if (safeSize == 5) 4.5.dp.toPx() else 6.dp.toPx()

                // Soft signal glow halo
                drawLine(
                    color = winColor.copy(alpha = 0.28f),
                    start = startCenter,
                    end = currentEnd,
                    strokeWidth = haloWidth,
                    cap = StrokeCap.Round
                )
                // Crisp industrial strike bar
                drawLine(
                    color = winColor,
                    start = startCenter,
                    end = currentEnd,
                    strokeWidth = coreWidth,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

private fun hitTestCell(offset: Offset, canvasSize: IntSize, boardSize: Int): Int {
    if (canvasSize.width <= 0 || canvasSize.height <= 0) return -1
    val col = floor((offset.x / canvasSize.width.toFloat()) * boardSize).toInt()
    val row = floor((offset.y / canvasSize.height.toFloat()) * boardSize).toInt()
    if (row !in 0 until boardSize || col !in 0 until boardSize) return -1
    return row * boardSize + col
}

private fun DrawScope.drawAnimatedX(
    left: Float,
    top: Float,
    span: Float,
    color: Color,
    strokeWidth: Float,
    progress: Float
) {
    val firstStroke = (progress * 2f).coerceIn(0f, 1f)
    val secondStroke = ((progress - 0.5f) * 2f).coerceIn(0f, 1f)

    if (firstStroke > 0.001f) {
        drawLine(
            color = color,
            start = Offset(left, top),
            end = Offset(left + span * firstStroke, top + span * firstStroke),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )
    }
    if (secondStroke > 0.001f) {
        drawLine(
            color = color,
            start = Offset(left + span, top),
            end = Offset(left + span * (1f - secondStroke), top + span * secondStroke),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawAnimatedO(
    left: Float,
    top: Float,
    span: Float,
    color: Color,
    strokeWidth: Float,
    progress: Float
) {
    if (progress <= 0.001f) return
    drawArc(
        color = color,
        startAngle = -90f,
        sweepAngle = 360f * progress,
        useCenter = false,
        topLeft = Offset(left, top),
        size = Size(span, span),
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
    )
}
