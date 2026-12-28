package com.example.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.nothingTokensFor
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Away Time-inspired weekly activity dot-matrix scatter plot showing matches played across
 * the last 7 days with crisp dot-matrix stacks and tabular numerals.
 */
@Composable
fun WeeklyActivityDotPlot(
    matches: List<MatchHistoryRecord>,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zone) }
    val dayBuckets = remember(matches, today) {
        val days = (6L downTo 0L).map { today.minusDays(it) }
        val countsByDay = matches
            .filter { it.endedAtMs > 0L }
            .groupingBy { Instant.ofEpochMilli(it.endedAtMs).atZone(zone).toLocalDate() }
            .eachCount()
        days.map { day ->
            val label = day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.US)
            Triple(label, countsByDay[day] ?: 0, day == today)
        }
    }
    val maxCount = remember(dayBuckets) { max(1, dayBuckets.maxOfOrNull { it.second } ?: 1) }
    val maxRows = 6
    val totalWeek = remember(dayBuckets) { dayBuckets.sumOf { it.second } }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.72f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "7-Day Match Rhythm",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                Text(
                    text = "$totalWeek this week",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = if (totalWeek > 0) colors.primary else colors.textSecondary
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                val cols = dayBuckets.size
                val colW = size.width / cols
                val rowH = size.height / maxRows
                val dotR = (minOf(colW * 0.14f, rowH * 0.34f)).coerceAtLeast(2.2.dp.toPx())
                val activeColor = colors.primary
                val todayPeak = if (colors.isNothing) tokens.nothingRed else colors.accentGold
                val idleDot = colors.hairline.copy(alpha = if (colors.isDark) 0.45f else 0.55f)

                dayBuckets.forEachIndexed { c, (_, count, isToday) ->
                    val litRows = if (count <= 0) 0 else ((count.toFloat() / maxCount) * maxRows).roundToInt().coerceIn(1, maxRows)
                    val cx = colW * c + colW / 2f
                    for (r in 0 until maxRows) {
                        val cy = size.height - (rowH * r + rowH / 2f)
                        val isLit = r < litRows
                        val isPeak = isToday && isLit && r == litRows - 1
                        drawCircle(
                            color = when {
                                isPeak -> todayPeak
                                isLit -> activeColor
                                else -> idleDot
                            },
                            radius = if (isPeak) dotR * 1.15f else dotR,
                            center = Offset(cx, cy)
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                dayBuckets.forEach { (label, count, isToday) ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isToday) FontWeight.ExtraBold else FontWeight.Medium,
                                fontSize = 10.sp
                            ),
                            color = if (isToday) colors.primary else colors.textSecondary
                        )
                        Text(
                            text = "$count",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = if (count > 0) colors.textPrimary else colors.textSecondary.copy(alpha = 0.6f)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Native Jetpack Compose Canvas 6-face dice distribution chart with dashed 16.67% baseline.
 */
@Composable
fun DiceHistogramChart(
    stats: DiceHistogramStats,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)
    val maxPct = remember(stats) {
        max(30.0, (stats.percentages.maxOrNull() ?: 0.0) * 1.18)
    }
    val expectedRatio = (MatchAnalyzer.expectedDiePercent() / maxPct).toFloat().coerceIn(0f, 1f)
    val accent = colors.primary
    val gold = colors.accentGold
    val deltaTint = if (stats.luckDeltaPct >= 0) tokens.sageGreenTint else colors.danger
    val baselineColor = colors.textSecondary.copy(alpha = 0.55f)
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.65f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Dice Distribution (1–6)",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = colors.textPrimary
                )
                val deltaText = "${"%+.1f".format(stats.luckDeltaPct)}% luck"
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = deltaTint.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = deltaText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = deltaTint,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
            ) {
                val barCount = 6
                val slotWidth = size.width / barCount
                val barWidth = slotWidth * 0.56f
                val baselineY = size.height * (1f - expectedRatio)

                // Dashed 16.67% expected line
                drawLine(
                    color = baselineColor,
                    start = Offset(0f, baselineY),
                    end = Offset(size.width, baselineY),
                    strokeWidth = 2f,
                    pathEffect = dashEffect
                )

                for (i in 0 until barCount) {
                    val pct = stats.percentages.getOrElse(i) { 0.0 }
                    val ratio = (pct / maxPct).toFloat().coerceIn(0f, 1f)
                    val barHeight = (size.height * ratio).coerceAtLeast(if (stats.counts.getOrElse(i) { 0 } > 0) 6f else 0f)
                    val left = i * slotWidth + (slotWidth - barWidth) / 2f
                    val top = size.height - barHeight
                    val fillColor = if (i == 5) gold else accent
                    drawRoundRect(
                        color = fillColor.copy(alpha = 0.14f),
                        topLeft = Offset(left, 0f),
                        size = Size(barWidth, size.height),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                    if (barHeight > 0f) {
                        drawRoundRect(
                            color = fillColor,
                            topLeft = Offset(left, top),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(12f, 12f)
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                for (i in 0 until 6) {
                    val count = stats.counts.getOrElse(i) { 0 }
                    val pct = stats.percentages.getOrElse(i) { 0.0 }.roundToInt()
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "${i + 1}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = if (i == 5) gold else colors.textPrimary
                        )
                        Text(
                            text = "$count ($pct%)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = colors.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }

            Text(
                text = "Dashed line marks fair 16.67% average • ${stats.totalRolls} total rolls",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = colors.textSecondary
            )
        }
    }
}

/**
 * Native Compose Canvas signed area/line chart with turning-point diamond pins for
 * Chess material balance or Dots & Boxes / Strike Pitch score differential.
 */
@Composable
fun SignedAdvantageCurveChart(
    curve: List<Int>,
    title: String,
    positiveLabel: String,
    negativeLabel: String,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)
    val maxAbs = remember(curve) { max(3, curve.maxOfOrNull { abs(it) } ?: 3) }
    val posColor = tokens.sageGreenTint
    val negColor = colors.danger
    val lineColor = colors.primary
    val pinGold = if (colors.isNothing) tokens.nothingRed else colors.accentGold
    val zeroLineColor = colors.textSecondary.copy(alpha = 0.45f)
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f) }

    val turningIndices = remember(curve) {
        if (curve.size < 3) return@remember emptySet<Int>()
        val pins = mutableSetOf<Int>()
        var peakPosIdx = -1
        var peakPosVal = 0
        var peakNegIdx = -1
        var peakNegVal = 0
        for (i in curve.indices) {
            val v = curve[i]
            if (v > peakPosVal) {
                peakPosVal = v
                peakPosIdx = i
            }
            if (v < peakNegVal) {
                peakNegVal = v
                peakNegIdx = i
            }
            if (i > 0 && ((curve[i - 1] < 0 && v > 0) || (curve[i - 1] > 0 && v < 0))) {
                pins.add(i)
            }
        }
        if (peakPosIdx > 0) pins.add(peakPosIdx)
        if (peakNegIdx > 0) pins.add(peakNegIdx)
        pins.take(6).toSet()
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.65f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                Text(
                    text = "${curve.size} pts",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.textSecondary
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
            ) {
                val midY = size.height / 2f
                drawLine(
                    color = zeroLineColor,
                    start = Offset(0f, midY),
                    end = Offset(size.width, midY),
                    strokeWidth = 2f,
                    pathEffect = dashEffect
                )
                if (curve.isEmpty()) return@Canvas
                val stepX = if (curve.size <= 1) size.width else size.width / (curve.size - 1).toFloat()
                val linePath = Path()
                val areaPath = Path()
                val diamondPath = Path()
                curve.forEachIndexed { idx, value ->
                    val x = idx * stepX
                    val norm = (value.toFloat() / maxAbs.toFloat()).coerceIn(-1f, 1f)
                    val y = midY - (norm * (size.height * 0.44f))
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        areaPath.moveTo(x, midY)
                        areaPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        areaPath.lineTo(x, y)
                    }
                    if (idx == curve.lastIndex) {
                        areaPath.lineTo(x, midY)
                        areaPath.close()
                    }
                }
                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            posColor.copy(alpha = 0.24f),
                            lineColor.copy(alpha = 0.05f),
                            negColor.copy(alpha = 0.22f)
                        )
                    )
                )
                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(width = 4.5f, cap = StrokeCap.Round)
                )
                // Turning-point diamond pins (peaks & lead flips)
                val r = 5.5.dp.toPx()
                turningIndices.forEach { idx ->
                    val value = curve[idx]
                    val x = idx * stepX
                    val norm = (value.toFloat() / maxAbs.toFloat()).coerceIn(-1f, 1f)
                    val y = midY - (norm * (size.height * 0.44f))
                    diamondPath.reset()
                    diamondPath.moveTo(x, y - r)
                    diamondPath.lineTo(x + r, y)
                    diamondPath.lineTo(x, y + r)
                    diamondPath.lineTo(x - r, y)
                    diamondPath.close()
                    drawPath(path = diamondPath, color = pinGold)
                    drawPath(
                        path = diamondPath,
                        color = colors.surface,
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "▲ $positiveLabel",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = posColor
                )
                Text(
                    text = "◆ Turning pts",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    color = pinGold
                )
                Text(
                    text = "▼ $negativeLabel",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = negColor
                )
            }
        }
    }
}

/**
 * Interactive read-only 8x8 chessboard rendered from a FEN string for Chess match replay scrubbing.
 */
@Composable
fun FenReplayChessboard(
    fen: String,
    flipped: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val board = remember(fen) { parseFenBoard(fen) }
    val lightSq = if (colors.isDark) Color(0xFFEEEED2).copy(alpha = 0.88f) else Color(0xFFEEEED2)
    val darkSq = if (colors.isDark) Color(0xFF4F7A46) else Color(0xFF769656)

    Surface(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.5.dp, colors.hairline),
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            for (visualRow in 0 until 8) {
                val boardRow = if (flipped) 7 - visualRow else visualRow
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    for (visualCol in 0 until 8) {
                        val boardCol = if (flipped) 7 - visualCol else visualCol
                        val isLight = (boardRow + boardCol) % 2 == 0
                        val piece = board[boardRow][boardCol]
                        val glyph = chessPieceGlyph(piece)
                        val isWhitePiece = piece.isUpperCase()
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(if (isLight) lightSq else darkSq),
                            contentAlignment = Alignment.Center
                        ) {
                            if (glyph.isNotEmpty()) {
                                Text(
                                    text = glyph,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = if (isWhitePiece) Color(0xFFFFFFFF) else Color(0xFF171717),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun parseFenBoard(fen: String): Array<CharArray> {
    val grid = Array(8) { CharArray(8) { ' ' } }
    val rows = fen.trim().substringBefore(' ').split('/')
    for (r in 0 until minOf(8, rows.size)) {
        var c = 0
        for (ch in rows[r]) {
            if (ch.isDigit()) {
                c += ch - '0'
            } else if (c < 8) {
                grid[r][c] = ch
                c++
            }
        }
    }
    return grid
}

private fun chessPieceGlyph(ch: Char): String = when (ch) {
    'K' -> "♔"
    'Q' -> "♕"
    'R' -> "♖"
    'B' -> "♗"
    'N' -> "♘"
    'P' -> "♙"
    'k' -> "♚"
    'q' -> "♛"
    'r' -> "♜"
    'b' -> "♝"
    'n' -> "♞"
    'p' -> "♟"
    else -> ""
}
