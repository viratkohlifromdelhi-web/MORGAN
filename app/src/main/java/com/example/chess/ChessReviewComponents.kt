package com.example.chess

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.NothingMatrixLoader
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.GeistSansFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.withTabularDigits

/**
 * Interactive Lichess-style advantage graph (`0..100` White win% across plies).
 * Supports tapping any horizontal position to inspect that ply's move & win probability.
 */
@Composable
fun ChessAdvantageChart(
    evalCurveWhiteWinPct: List<Int>,
    selectedPly: Int? = null,
    onSelectPly: ((Int) -> Unit)? = null,
    movesSan: List<String> = emptyList(),
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    if (evalCurveWhiteWinPct.size < 2) return

    val activePly = selectedPly?.coerceIn(0, evalCurveWhiteWinPct.lastIndex)
    val activeWinPct = activePly?.let { evalCurveWhiteWinPct[it] } ?: evalCurveWhiteWinPct.last()
    val activeMoveLabel = if (activePly != null && activePly > 0) {
        val san = movesSan.getOrNull(activePly - 1).orEmpty()
        val moveNum = (activePly + 1) / 2
        val sideDot = if (activePly % 2 == 1) "." else "..."
        if (san.isNotBlank()) "$moveNum$sideDot $san" else "Ply $activePly"
    } else {
        "Start"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Advantage Curve (White)",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textSecondary
            )
            Text(
                text = "$activeMoveLabel · W ${activeWinPct}%",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFamily = GeistMonoFontFamily
                ).withTabularDigits(),
                color = colors.textPrimary
            )
        }

        val whiteFill = Color(0xFFF3F0E6)
        val blackBg = Color(0xFF20242A)
        val accentLine = colors.accentGold

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(blackBg)
                .pointerInput(evalCurveWhiteWinPct.size, onSelectPly) {
                    if (onSelectPly == null) return@pointerInput
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val idx = (frac * evalCurveWhiteWinPct.lastIndex).toInt()
                        onSelectPly(idx)
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val lastIdx = evalCurveWhiteWinPct.lastIndex.coerceAtLeast(1)

                val areaPath = Path().apply {
                    moveTo(0f, h)
                    evalCurveWhiteWinPct.forEachIndexed { i, pct ->
                        val x = (i.toFloat() / lastIdx.toFloat()) * w
                        val y = h - ((pct.coerceIn(0, 100) / 100f) * h)
                        lineTo(x, y)
                    }
                    lineTo(w, h)
                    close()
                }
                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(whiteFill.copy(alpha = 0.92f), whiteFill.copy(alpha = 0.65f))
                    )
                )

                // Equal-position centerline (50% win probability)
                drawLine(
                    color = colors.hairline.copy(alpha = 0.7f),
                    start = Offset(0f, h * 0.5f),
                    end = Offset(w, h * 0.5f),
                    strokeWidth = 1.2f
                )

                val linePath = Path().apply {
                    evalCurveWhiteWinPct.forEachIndexed { i, pct ->
                        val x = (i.toFloat() / lastIdx.toFloat()) * w
                        val y = h - ((pct.coerceIn(0, 100) / 100f) * h)
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                }
                drawPath(
                    path = linePath,
                    color = accentLine,
                    style = Stroke(width = 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                if (activePly != null) {
                    val x = (activePly.toFloat() / lastIdx.toFloat()) * w
                    val y = h - ((evalCurveWhiteWinPct[activePly].coerceIn(0, 100) / 100f) * h)
                    drawLine(
                        color = accentLine.copy(alpha = 0.75f),
                        start = Offset(x, 0f),
                        end = Offset(x, h),
                        strokeWidth = 2f
                    )
                    drawCircle(color = accentLine, radius = 6f, center = Offset(x, y))
                    drawCircle(color = blackBg, radius = 2.5f, center = Offset(x, y))
                }
            }
        }
    }
}

/**
 * Slim toggleable Live Eval Bar for offline Solo/Bot/Local analysis ONLY.
 * Never rendered during live online PvP matches (`isOnlinePvp == true`).
 */
@Composable
fun ChessLiveEvalBar(
    eval: PositionEval?,
    isEvaluating: Boolean,
    isAiThinking: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val targetWhiteFrac = when {
        eval == null -> 0.5f
        else -> (ChessGameAnalyzer.winPercentFromEval(eval).toFloat() / 100f).coerceIn(0.04f, 0.96f)
    }
    val whiteFrac by animateFloatAsState(
        targetValue = targetWhiteFrac,
        animationSpec = tween(durationMillis = 260),
        label = "chess_live_eval_fraction"
    )
    val whiteAdvantage = (eval?.cpWhite ?: 0) >= 0

    Surface(
        color = colors.surface.copy(alpha = 0.94f),
        border = BorderStroke(0.6.dp, colors.hairline.copy(alpha = 0.72f)),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (whiteAdvantage) Color(0xFFF3F0E6) else Color(0xFF20242A),
                border = BorderStroke(0.5.dp, colors.hairline)
            ) {
                Text(
                    text = when {
                        eval != null -> eval.formatEval()
                        isEvaluating || isAiThinking -> "…"
                        else -> "0.00"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = GeistMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 10.5.sp
                    ).withTabularDigits(),
                    color = if (whiteAdvantage) Color(0xFF1A1C20) else Color(0xFFF3F0E6),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF20242A))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(whiteFrac)
                        .background(Color(0xFFF3F0E6))
                )
            }

            if (isAiThinking || isEvaluating) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    NothingMatrixLoader(sizeDp = 14.dp)
                    Text(
                        text = if (isAiThinking) "Thinking..." else "Eval...",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ).withTabularDigits(),
                        color = colors.textSecondary
                    )
                }
            } else {
                Text(
                    text = eval?.let { "d${it.depth}" } ?: "Local",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = GeistMonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ).withTabularDigits(),
                    color = colors.accentGold
                )
            }
        }
    }
}

/**
 * Compact horizontal engine review bar shown strictly in finished-game analysis / move review.
 * Never rendered during an ongoing active online PvP match (fair-play guarantee).
 */
@Composable
fun ChessPostGameReviewStrip(
    eval: PositionEval?,
    isEvaluating: Boolean,
    opening: ChessOpeningBook.OpeningMatch?,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val targetWhiteFrac = when {
        eval == null -> 0.5f
        else -> (ChessGameAnalyzer.winPercentFromEval(eval).toFloat() / 100f).coerceIn(0.03f, 0.97f)
    }
    val whiteFrac by animateFloatAsState(
        targetValue = targetWhiteFrac,
        animationSpec = tween(durationMillis = 280),
        label = "chess_eval_bar_fraction"
    )

    Surface(
        color = colors.surface.copy(alpha = 0.95f),
        border = BorderStroke(0.6.dp, colors.hairline.copy(alpha = 0.75f)),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if ((eval?.cpWhite ?: 0) >= 0) Color(0xFFF3F0E6) else Color(0xFF20242A),
                        border = BorderStroke(0.5.dp, colors.hairline)
                    ) {
                        Text(
                            text = when {
                                eval != null -> eval.formatEval()
                                isEvaluating -> "…"
                                else -> "0.00"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.sp
                            ).withTabularDigits(),
                            color = if ((eval?.cpWhite ?: 0) >= 0) Color(0xFF1A1C20) else Color(0xFFF3F0E6),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    val infoText = when {
                        isEvaluating && eval == null -> "Engine analyzing…"
                        eval != null && eval.bestMoveSan.isNotBlank() -> {
                            val pv = eval.pvSan.take(4).joinToString(" ")
                            "Best: ${pv.ifBlank { eval.bestMoveSan }}"
                        }
                        opening != null -> "${opening.eco} · ${opening.name}"
                        else -> "Position review"
                    }
                    Text(
                        text = infoText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontFamily = if (eval?.bestMoveSan?.isNotBlank() == true) {
                                GeistMonoFontFamily
                            } else {
                                GeistSansFontFamily
                            }
                        ).withTabularDigits(),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val sourceTag = eval?.let {
                    when {
                        it.source.contains("Lichess", ignoreCase = true) -> "SF d${it.depth}"
                        it.source.contains("Stockfish", ignoreCase = true) -> "SF d${it.depth}"
                        else -> "PeSTO d${it.depth}"
                    }
                } ?: opening?.eco.orEmpty()
                if (sourceTag.isNotBlank()) {
                    Text(
                        text = sourceTag,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold
                        ).withTabularDigits(),
                        color = colors.accentGold
                    )
                }
            }

            // Smooth White/Black horizontal eval bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF20242A))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(whiteFrac)
                        .background(Color(0xFFF3F0E6))
                )
            }
        }
    }
}
