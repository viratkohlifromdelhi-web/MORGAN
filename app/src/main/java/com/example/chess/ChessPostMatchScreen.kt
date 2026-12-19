package com.example.chess

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ChessMatchSummary
import com.example.data.FeedbackManager
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.withTabularDigits
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val MATCH_DATE_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.getDefault())

/**
 * Editorial Post-Match Chess Review modal powered by real PeSTO alpha-beta evaluation,
 * Lichess open-source Win%/Accuracy% math, ECO opening classification, Glicko-2 confidence
 * intervals, interactive advantage curve, and on-demand Stockfish Cloud deep review.
 */
@Composable
fun ChessPostMatchScreen(
    match: ChessMatchSummary,
    onDismiss: () -> Unit,
    onPlayChess: () -> Unit
) {
    val colors = MorganTheme.colors
    val scope = rememberCoroutineScope()
    var deepReport by remember(match.matchId) { mutableStateOf<GameAnalysisReport?>(null) }
    var isRunningDeepReview by remember(match.matchId) { mutableStateOf(false) }
    var selectedCurvePly by remember(match.matchId) { mutableStateOf<Int?>(null) }

    val mySide = ChessSide.fromWire(match.mySide)
    val myDeepStats = deepReport?.statsForSide(mySide)
    val oppDeepStats = deepReport?.statsForSide(mySide.opposite)

    val displayAccuracy = myDeepStats?.accuracyPercent ?: match.accuracyPercent
    val displayOppAccuracy = oppDeepStats?.accuracyPercent ?: match.opponentAccuracyPercent
    val displayAcpl = myDeepStats?.avgCentipawnLoss ?: match.avgCentipawnLoss
    val displayBrilliant = myDeepStats?.brilliantMoves ?: match.brilliantMoves
    val displayGreat = myDeepStats?.greatMoves ?: match.greatMoves
    val displayBest = myDeepStats?.bestMoves ?: match.bestMoves
    val displayGood = myDeepStats?.let { it.goodMoves + it.excellentMoves } ?: match.goodMoves
    val displayInacc = myDeepStats?.inaccuracies ?: match.inaccuracies
    val displayMistakes = myDeepStats?.mistakes ?: match.mistakes
    val displayMisses = myDeepStats?.misses ?: match.misses
    val displayBlunders = myDeepStats?.blunders ?: match.blunders
    val displayCurve = deepReport?.evalCurveWhiteWinPct?.takeIf { it.size >= 2 }
        ?: match.evalCurveWhiteWinPct
    val displayOpeningEco = deepReport?.opening?.eco?.ifBlank { match.openingEco } ?: match.openingEco
    val displayOpeningName = deepReport?.opening?.name?.ifBlank { match.openingName } ?: match.openingName
    val displaySource = deepReport?.analysisSource?.ifBlank { match.analysisSource } ?: match.analysisSource

    val outcomeUpper = match.result.uppercase()
    val outcomeColor = when (outcomeUpper) {
        "WIN" -> Color(0xFF4ADE80)
        "DRAW" -> colors.accentGold
        else -> Color(0xFFFF6B6B)
    }
    val outcomeTitle = when (outcomeUpper) {
        "WIN" -> "Victory"
        "DRAW" -> "Draw"
        else -> "Defeat"
    }
    val ratingDeltaLabel = when {
        match.eloDelta > 0 -> "+${match.eloDelta}"
        match.eloDelta < 0 -> "${match.eloDelta}"
        else -> "0"
    }
    val rdMargin = match.ratingDeviationAfter.roundToInt().coerceIn(30, 350)
    val dateLabel = remember(match.playedAtMs) {
        if (match.playedAtMs > 0L) {
            Instant.ofEpochMilli(match.playedAtMs)
                .atZone(ZoneId.systemDefault())
                .format(MATCH_DATE_FORMATTER)
        } else {
            ""
        }
    }

    val keyTurningPoints = remember(deepReport) {
        deepReport?.moves
            ?.filter {
                it.classification == MoveClassification.BLUNDER ||
                    it.classification == MoveClassification.MISS ||
                    it.classification == MoveClassification.MISTAKE ||
                    it.classification == MoveClassification.BRILLIANT
            }
            ?.sortedByDescending { it.winPctLoss }
            ?.take(5)
            .orEmpty()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.hairline),
            shadowElevation = 20.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 480.dp)
                .heightIn(max = 720.dp)
                .testTag("chess_post_match_review_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(outcomeColor.copy(alpha = 0.16f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEvents,
                                contentDescription = null,
                                tint = outcomeColor,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Chess Game Review",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.textPrimary
                            )
                            Text(
                                text = buildString {
                                    append("vs ${match.opponentName.ifBlank { "Opponent" }}")
                                    if (dateLabel.isNotBlank()) append(" · $dateLabel")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            FeedbackManager.playUiTap()
                            onDismiss()
                        },
                        modifier = Modifier.testTag("chess_post_match_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close review",
                            tint = colors.textSecondary
                        )
                    }
                }

                // Opening + Engine Badge Row
                if (displayOpeningName.isNotBlank() || displaySource.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (displayOpeningName.isNotBlank()) {
                            Surface(
                                shape = CircleShape,
                                color = colors.surfaceElevated,
                                border = BorderStroke(0.6.dp, colors.hairline),
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Text(
                                    text = if (displayOpeningEco.isNotBlank()) {
                                        "$displayOpeningEco · $displayOpeningName"
                                    } else displayOpeningName,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (displaySource.isNotBlank()) {
                            Surface(
                                shape = CircleShape,
                                color = colors.accentGold.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = displaySource,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    ),
                                    color = colors.accentGold,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Outcome & Glicko-2 Rating Delta Banner
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.dp, outcomeColor.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                            Text(
                                text = outcomeTitle,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = outcomeColor
                            )
                            Text(
                                text = listOfNotNull(
                                    match.reason.takeIf { it.isNotBlank() },
                                    match.timeControl.takeIf { it.isNotBlank() },
                                    "${match.moveCount} plies"
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Surface(
                                shape = CircleShape,
                                color = outcomeColor.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "$ratingDeltaLabel Glicko-2",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.ExtraBold
                                    ).withTabularDigits(),
                                    color = outcomeColor,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${match.eloAfter} ± $rdMargin",
                                style = MaterialTheme.typography.labelSmall.withTabularDigits(),
                                color = colors.textSecondary
                            )
                        }
                    }
                }

                // Accuracy + Opponent Accuracy + ACPL Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReviewStatBox(
                        label = "Your Accuracy",
                        value = "$displayAccuracy%",
                        accent = colors.primary,
                        modifier = Modifier.weight(1.1f)
                    )
                    if (displayOppAccuracy > 0) {
                        ReviewStatBox(
                            label = "Opponent",
                            value = "$displayOppAccuracy%",
                            accent = colors.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    ReviewStatBox(
                        label = "Avg CP Loss",
                        value = displayAcpl.toString(),
                        accent = when {
                            displayAcpl <= 25 -> Color(0xFF4ADE80)
                            displayAcpl <= 60 -> colors.accentGold
                            else -> Color(0xFFFB923C)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Interactive Advantage Curve
                if (displayCurve.size >= 2) {
                    ChessAdvantageChart(
                        evalCurveWhiteWinPct = displayCurve,
                        selectedPly = selectedCurvePly,
                        onSelectPly = { selectedCurvePly = it },
                        movesSan = match.movesSan
                    )
                }

                // Positive Move Quality Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReviewStatBox(
                        label = "Brilliant",
                        value = displayBrilliant.toString(),
                        accent = Color(0xFF22D3EE),
                        icon = Icons.Rounded.AutoAwesome,
                        modifier = Modifier.weight(1f)
                    )
                    ReviewStatBox(
                        label = "Great",
                        value = displayGreat.toString(),
                        accent = Color(0xFF60A5FA),
                        icon = Icons.Rounded.Star,
                        modifier = Modifier.weight(1f)
                    )
                    ReviewStatBox(
                        label = "Best",
                        value = displayBest.toString(),
                        accent = Color(0xFF4ADE80),
                        icon = Icons.Rounded.CheckCircle,
                        modifier = Modifier.weight(1f)
                    )
                    ReviewStatBox(
                        label = "Good",
                        value = displayGood.toString(),
                        accent = Color(0xFF94A3B8),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Error Classification Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReviewStatBox(
                        label = "Inacc. ?!",
                        value = displayInacc.toString(),
                        accent = Color(0xFFFACC15),
                        modifier = Modifier.weight(1f)
                    )
                    ReviewStatBox(
                        label = "Mistake ?",
                        value = displayMistakes.toString(),
                        accent = Color(0xFFFB923C),
                        modifier = Modifier.weight(1f)
                    )
                    ReviewStatBox(
                        label = "Miss ×",
                        value = displayMisses.toString(),
                        accent = Color(0xFFF87171),
                        modifier = Modifier.weight(1f)
                    )
                    ReviewStatBox(
                        label = "Blunder ??",
                        value = displayBlunders.toString(),
                        accent = Color(0xFFEF4444),
                        modifier = Modifier.weight(1f)
                    )
                }

                // On-Demand Stockfish Cloud Deep Analysis Trigger
                if (match.movesSan.isNotEmpty() && deepReport == null) {
                    Surface(
                        onClick = {
                            if (isRunningDeepReview) return@Surface
                            FeedbackManager.playUiTap()
                            isRunningDeepReview = true
                            scope.launch {
                                val report = runCatching {
                                    ChessGameAnalyzer.analyzeGame(
                                        moveHistorySan = match.movesSan,
                                        useCloud = true,
                                        localDepth = 3,
                                        localTimeMs = 140L
                                    )
                                }.getOrNull()
                                deepReport = report
                                isRunningDeepReview = false
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = colors.accentGold.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, colors.accentGold.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("chess_deep_review_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isRunningDeepReview) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.accentGold
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(
                                    text = "Running Stockfish Cloud + PeSTO…",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = colors.accentGold
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Psychology,
                                    contentDescription = null,
                                    tint = colors.accentGold,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(
                                    text = "Deep Review with Stockfish Cloud",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = colors.accentGold
                                )
                            }
                        }
                    }
                }

                // Key Turning Points (after deep review completes)
                if (keyTurningPoints.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Key Moments",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.textSecondary
                        )
                        keyTurningPoints.forEach { move ->
                            val moveNum = (move.ply + 1) / 2
                            val dot = if (move.side == ChessSide.WHITE) "." else "..."
                            val badgeColor = Color(move.classification.colorHex)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.surfaceElevated,
                                border = BorderStroke(0.6.dp, badgeColor.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = move.classification.symbol,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                            color = badgeColor
                                        )
                                        Column {
                                            Text(
                                                text = "$moveNum$dot ${move.san}  (${move.classification.label})",
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (move.bestMoveSan.isNotBlank() && move.classification != MoveClassification.BRILLIANT) {
                                                Text(
                                                    text = "Best: ${move.pvSan.take(3).joinToString(" ").ifBlank { move.bestMoveSan }}",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontFamily = FontFamily.Monospace,
                                                        fontSize = 10.5.sp
                                                    ),
                                                    color = colors.textSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = move.evalLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold
                                        ).withTabularDigits(),
                                        color = badgeColor
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = colors.hairline, thickness = 0.6.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceElevated,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Close",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary
                            )
                        }
                    }
                    Button(
                        onClick = {
                            FeedbackManager.playUiTap()
                            onDismiss()
                            onPlayChess()
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp)
                            .testTag("chess_post_match_play_again_button")
                    ) {
                        Text(
                            text = "Play Chess",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewStatBox(
    label: String,
    value: String,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceElevated)
            .padding(vertical = 9.dp, horizontal = 6.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(14.dp)
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.5.sp
            ).withTabularDigits(),
            color = accent,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
