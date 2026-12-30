package com.example.history

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.VaultRecordingItem
import com.example.audio.VaultRecordingRepository
import com.example.chess.ChessAi
import com.example.chess.ChessAiDifficulty
import com.example.chess.ChessAiResult
import com.example.data.FeedbackManager
import com.example.ui.components.HardwareProgressBar
import com.example.ui.components.NothingMatrixLoader
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.nothingTokensFor
import com.example.ui.theme.withTabularDigits
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full-screen Match Detail Analysis view with Key Analysis charts, player comparisons,
 * optional linked Game Recording playback, and interactive Replay / Event Timeline.
 */
@Composable
fun MatchDetailAnalysisScreen(
    match: MatchHistoryRecord,
    onBack: () -> Unit,
    onShareSummary: ((String) -> Unit)? = null,
    onPlayLinkedRecording: ((VaultRecordingItem) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val colors = MorganTheme.colors

    var activeTab by remember { mutableIntStateOf(0) } // 0 = Analysis, 1 = Replay
    var events by remember(match.matchId) { mutableStateOf<List<MatchReplayEvent>>(emptyList()) }
    var isLoadingEvents by remember(match.matchId) { mutableStateOf(match.hasDetailedReplay) }
    var linkedRecordings by remember(match.matchId, match.recordingIds) {
        mutableStateOf<List<VaultRecordingItem>>(emptyList())
    }

    LaunchedEffect(match.matchId, match.replayChunkCount) {
        if (match.hasDetailedReplay && match.replayChunkCount > 0) {
            isLoadingEvents = true
            events = MatchHistoryRepository.loadReplayEvents(match.matchId, match.replayChunkCount)
                .getOrDefault(emptyList())
            isLoadingEvents = false
        } else {
            isLoadingEvents = false
        }
    }

    LaunchedEffect(match.matchId, match.recordingIds) {
        if (match.recordingIds.isNotEmpty()) {
            linkedRecordings = VaultRecordingRepository.fetchRecordingsByIds(match.recordingIds)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("match_detail_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to match history",
                    tint = colors.textPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${match.gameEnum.label} Analysis",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${match.modeEnum.label} • ${match.formattedDuration} • ${match.resultReason.ifBlank { "Finished" }}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onShareSummary != null) {
                IconButton(
                    onClick = {
                        FeedbackManager.playUiTap()
                        val winner = if (match.isDraw) "Draw" else "${match.winnerName} won"
                        onShareSummary("🏆 ${match.gameEnum.label} (${match.modeEnum.label}) — $winner • ${match.formattedDuration}")
                    },
                    modifier = Modifier.testTag("match_detail_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share match summary",
                        tint = colors.primary
                    )
                }
            }
        }

        // Segmented Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DetailSegmentChip(
                label = "Key Analysis",
                icon = Icons.Rounded.AutoGraph,
                selected = activeTab == 0,
                onClick = { activeTab = 0 },
                modifier = Modifier
                    .weight(1f)
                    .testTag("match_detail_tab_analysis")
            )
            DetailSegmentChip(
                label = "Replay & Timeline",
                icon = Icons.Rounded.History,
                selected = activeTab == 1,
                onClick = { activeTab = 1 },
                modifier = Modifier
                    .weight(1f)
                    .testTag("match_detail_tab_replay")
            )
        }

        if (activeTab == 0) {
            KeyAnalysisTabContent(
                match = match,
                linkedRecordings = linkedRecordings,
                onPlayLinkedRecording = onPlayLinkedRecording,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        } else {
            ReplayTimelineTabContent(
                match = match,
                events = events,
                isLoading = isLoadingEvents,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }
    }
}

@Composable
private fun KeyAnalysisTabContent(
    match: MatchHistoryRecord,
    linkedRecordings: List<VaultRecordingItem>,
    onPlayLinkedRecording: ((VaultRecordingItem) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (match.isLegacyRecord) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.accentGold.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, colors.accentGold.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = colors.accentGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Legacy match summary — detailed move-by-move telemetry was not saved when this match was played.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }

        // Podium / Players Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (match.isDraw) "Match Result • Draw" else "Standings & Comparison",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    val maxScore = match.players.maxOfOrNull { it.score }?.coerceAtLeast(1) ?: 1
                    match.players.sortedBy { it.rank }.forEach { player ->
                        val ratio = (player.score.toFloat() / maxScore.toFloat()).coerceIn(0.08f, 1f)
                        val rankTint = when {
                            player.isWinner -> colors.accentGold
                            player.rank == 2 -> colors.textPrimary
                            else -> colors.textSecondary
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (player.isWinner) colors.accentGold.copy(alpha = 0.08f) else colors.surfaceElevated.copy(alpha = 0.55f),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (player.isWinner) colors.accentGold.copy(alpha = 0.38f) else colors.hairline.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "#${player.rank}",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = rankTint,
                                        modifier = Modifier.width(28.dp)
                                    )
                                    Text(
                                        text = player.labelName,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textPrimary,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (player.isWinner) {
                                        Icon(
                                            imageVector = Icons.Rounded.EmojiEvents,
                                            contentDescription = "Winner",
                                            tint = colors.accentGold,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    Text(
                                        text = when (match.gameEnum) {
                                            MatchGameType.CHESS -> if (player.isWinner) "Winner" else if (match.isDraw) "Draw" else "—"
                                            MatchGameType.TICTACTOE -> "${player.score} win${if (player.score == 1) "" else "s"}"
                                            else -> "${player.score} pts"
                                        },
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = if (player.isWinner) colors.accentGold else colors.textSecondary
                                    )
                                }
                                if (match.gameEnum != MatchGameType.CHESS) {
                                    HardwareProgressBar(
                                        progress = ratio,
                                        fillColor = if (player.isWinner) colors.accentGold else colors.primary,
                                        trackColor = colors.hairline.copy(alpha = 0.45f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Linked Game Recordings bar
        if (linkedRecordings.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.primary.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Linked Game Recording${if (linkedRecordings.size > 1) "s" else ""}",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary
                            )
                        }
                        linkedRecordings.forEach { rec ->
                            Surface(
                                onClick = { onPlayLinkedRecording?.invoke(rec) },
                                shape = RoundedCornerShape(12.dp),
                                color = colors.surface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Play recording",
                                        tint = colors.primary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = rec.title,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "by @${rec.recordedByUsername} • ${rec.formattedDuration} • ${rec.qualityBadge}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Highlights grid
        if (match.highlights.isNotEmpty()) {
            item {
                val tokens = nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    match.highlights.forEach { h ->
                        val tint = when (h.tone) {
                            "gold" -> colors.accentGold
                            "emerald" -> tokens.sageGreenTint
                            "crimson" -> colors.danger
                            else -> colors.primary
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colors.surface,
                            border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
                            modifier = Modifier.width(122.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = h.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                    maxLines = 1
                                )
                                Text(
                                    text = h.value,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = tint,
                                    maxLines = 1
                                )
                                Text(
                                    text = h.summary,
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
                }
            }
        }

        // Native Compose Canvas Charts + v2.38 Dynamic Arena Metrics
        if (!match.isLegacyRecord) {
            if (match.gameEnum == MatchGameType.LUDO || match.gameEnum == MatchGameType.SNAKES) {
                val isSnakes = match.gameEnum == MatchGameType.SNAKES
                val totalCuts = match.cutsMade.values.sum()
                val totalBounties = match.bountyCuts.values.sum()
                val totalPowers = match.powersUsed.values.sum()
                val totalBlocked = match.snakesBlocked.values.sum()
                val maxComeback = match.biggestComebackTiles.values.maxOrNull() ?: 0
                val rulesetLabel = match.ruleset.takeIf { it.isNotBlank() }?.let {
                    com.example.ludo.ArenaRuleset.fromWire(it).shortLabel
                }
                if (rulesetLabel != null || totalCuts > 0 || totalBounties > 0 || totalPowers > 0 || totalBlocked > 0 || maxComeback > 0) {
                    item {
                        val tokens = nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (rulesetLabel != null) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (rulesetLabel.contains("Arena", ignoreCase = true)) tokens.nothingRed else tokens.surfaceCard,
                                    border = BorderStroke(1.dp, if (rulesetLabel.contains("Arena", ignoreCase = true)) tokens.nothingRed else tokens.hairline)
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                        Text(
                                            text = "RULESET",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = GeistMonoFontFamily,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = if (rulesetLabel.contains("Arena", ignoreCase = true)) Color.White.copy(alpha = 0.85f) else tokens.inkSecondary
                                        )
                                        Text(
                                            text = rulesetLabel.uppercase(),
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontFamily = GeistMonoFontFamily,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = if (rulesetLabel.contains("Arena", ignoreCase = true)) Color.White else tokens.inkPrimary
                                        )
                                    }
                                }
                            }
                            val kpis = if (isSnakes) {
                                listOf(
                                    "SNAKES BLOCKED" to totalBlocked.toString(),
                                    "BUMPS" to totalCuts.toString(),
                                    "POWERS USED" to totalPowers.toString(),
                                    "BIGGEST COMEBACK" to if (maxComeback > 0) "+$maxComeback" else "—"
                                )
                            } else {
                                listOf(
                                    "CUTS" to totalCuts.toString(),
                                    "BOUNTY CUTS" to totalBounties.toString(),
                                    "POWERS USED" to totalPowers.toString(),
                                    "BIGGEST COMEBACK" to if (maxComeback > 0) "+$maxComeback" else "—"
                                )
                            }
                            kpis.forEach { (kLabel, kVal) ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = tokens.surfaceCard,
                                    border = BorderStroke(1.dp, tokens.hairline)
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                        Text(
                                            text = kLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = GeistMonoFontFamily,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = tokens.inkSecondary,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = kVal,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = GeistMonoFontFamily,
                                                fontWeight = FontWeight.Black,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = if (kLabel.contains("BOUNTY") || kLabel.contains("BLOCKED")) tokens.nothingRedText else tokens.inkPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if ((match.gameEnum == MatchGameType.LUDO || match.gameEnum == MatchGameType.SNAKES) &&
                match.diceHistogram.totalRolls > 0
            ) {
                item {
                    var selectedHistUid by remember(match.matchId) { mutableStateOf<String?>(null) }
                    val activeHist = selectedHistUid?.let { match.playerDiceHistograms[it] } ?: match.diceHistogram
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (match.playerDiceHistograms.isNotEmpty()) {
                            val tokens = nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    onClick = { selectedHistUid = null },
                                    shape = CircleShape,
                                    color = if (selectedHistUid == null) tokens.inkPrimary else tokens.surfaceElevated,
                                    border = BorderStroke(1.dp, if (selectedHistUid == null) tokens.inkPrimary else tokens.hairline)
                                ) {
                                    Text(
                                        text = "ALL (${match.diceHistogram.totalRolls})",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = GeistMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = if (selectedHistUid == null) tokens.surfaceCard else tokens.inkPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                                match.players.forEach { p ->
                                    val pHist = match.playerDiceHistograms[p.uid] ?: return@forEach
                                    val sel = selectedHistUid == p.uid
                                    Surface(
                                        onClick = { selectedHistUid = p.uid },
                                        shape = CircleShape,
                                        color = if (sel) tokens.inkPrimary else tokens.surfaceElevated,
                                        border = BorderStroke(1.dp, if (sel) tokens.inkPrimary else tokens.hairline)
                                    ) {
                                        Text(
                                            text = "${p.labelName.take(10).uppercase()} (${pHist.totalRolls})",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = GeistMonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = if (sel) tokens.surfaceCard else tokens.inkPrimary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                        DiceHistogramChart(stats = activeHist)
                    }
                }
            }
            if (match.gameEnum == MatchGameType.CHESS && match.materialCurve.size >= 2) {
                item {
                    SignedAdvantageCurveChart(
                        curve = match.materialCurve,
                        title = "Material Balance Curve",
                        positiveLabel = "White ahead",
                        negativeLabel = "Black ahead"
                    )
                }
            }
            if ((match.gameEnum == MatchGameType.DOTS || match.gameEnum == MatchGameType.STRIKE || match.gameEnum == MatchGameType.TICTACTOE) &&
                match.scoreDiffCurve.size >= 2
            ) {
                item {
                    SignedAdvantageCurveChart(
                        curve = match.scoreDiffCurve,
                        title = if (match.gameEnum == MatchGameType.TICTACTOE) "Series Lead Curve (X − O)" else "Score Differential",
                        positiveLabel = if (match.gameEnum == MatchGameType.TICTACTOE) "X ahead" else match.players.firstOrNull()?.labelName ?: "Player 1",
                        negativeLabel = if (match.gameEnum == MatchGameType.TICTACTOE) "O ahead" else match.players.getOrNull(1)?.labelName ?: "Opponent"
                    )
                }
            }
        }

        // Factual Key Insights bullets
        if (match.keyInsights.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Key Match Insights",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                        match.keyInsights.forEach { bullet ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 6.dp)
                                        .size(6.dp)
                                        .background(colors.primary, CircleShape)
                                )
                                Text(
                                    text = bullet,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReplayTimelineTabContent(
    match: MatchHistoryRecord,
    events: List<MatchReplayEvent>,
    isLoading: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    if (isLoading) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            NothingMatrixLoader(
                sizeDp = 30.dp,
                tokens = nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode).copy(
                    nothingRed = colors.primary,
                    dotMatrixActive = colors.primary
                )
            )
        }
        return
    }
    if (events.isEmpty()) {
        Box(
            modifier = modifier.padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (match.isLegacyRecord) {
                    "No move-by-move replay stored for this legacy match."
                } else {
                    "No timeline events were captured for this match."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        }
        return
    }

    val isChessWithFen = match.gameEnum == MatchGameType.CHESS && events.any { it.fenAfter.isNotBlank() }
    val scope = rememberCoroutineScope()
    var chessStepIndex by remember(match.matchId) { mutableIntStateOf(0) }
    var isPlaying by remember(match.matchId) { mutableStateOf(false) }
    var boardFlipped by remember(match.matchId) { mutableStateOf(false) }
    var keyMomentsOnly by remember { mutableStateOf(false) }
    var hintResult by remember(match.matchId, chessStepIndex) { mutableStateOf<ChessAiResult?>(null) }
    var isComputingHint by remember(match.matchId, chessStepIndex) { mutableStateOf(false) }
    var hintUnavailable by remember(match.matchId, chessStepIndex) { mutableStateOf(false) }

    LaunchedEffect(isPlaying, chessStepIndex, events.size) {
        if (isPlaying && isChessWithFen) {
            delay(950L)
            if (chessStepIndex < events.lastIndex) {
                chessStepIndex++
            } else {
                isPlaying = false
            }
        }
    }

    val filteredEvents = remember(events, keyMomentsOnly) {
        if (keyMomentsOnly) events.filter { it.isKeyMoment } else events
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (isChessWithFen) {
            item(key = "chess_replay_board", contentType = "chess_replay_board") {
                val activeFen = events.getOrNull(chessStepIndex)?.fenAfter.orEmpty()
                    .ifBlank { "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1" }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FenReplayChessboard(
                        fen = activeFen,
                        flipped = boardFlipped
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { isPlaying = false; chessStepIndex = 0 }) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Start", tint = colors.textPrimary)
                            }
                            IconButton(onClick = { isPlaying = false; chessStepIndex = (chessStepIndex - 1).coerceAtLeast(0) }) {
                                Icon(Icons.Rounded.FastRewind, contentDescription = "Previous move", tint = colors.textPrimary)
                            }
                            IconButton(onClick = { isPlaying = !isPlaying }) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause replay" else "Play replay",
                                    tint = colors.primary
                                )
                            }
                            IconButton(onClick = { isPlaying = false; chessStepIndex = (chessStepIndex + 1).coerceAtMost(events.lastIndex) }) {
                                Icon(Icons.Rounded.FastForward, contentDescription = "Next move", tint = colors.textPrimary)
                            }
                            IconButton(onClick = { isPlaying = false; chessStepIndex = events.lastIndex }) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "End", tint = colors.textPrimary)
                            }
                            IconButton(onClick = { boardFlipped = !boardFlipped }) {
                                Icon(Icons.Rounded.FlipCameraAndroid, contentDescription = "Flip board", tint = colors.textSecondary)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Move ${chessStepIndex + 1}/${events.size}: ${events.getOrNull(chessStepIndex)?.summary.orEmpty()}",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            onClick = {
                                if (isComputingHint) return@Surface
                                isPlaying = false
                                hintUnavailable = false
                                isComputingHint = true
                                FeedbackManager.playUiTap()
                                val targetFen = activeFen
                                val stepSnapshot = chessStepIndex
                                scope.launch {
                                    // Completed/history replay only — strictly never called during live online PvP.
                                    val result = ChessAi.findBestMove(
                                        fen = targetFen,
                                        difficulty = ChessAiDifficulty.TACTICAL,
                                        isOnlinePvp = false
                                    )
                                    if (chessStepIndex == stepSnapshot) {
                                        hintResult = result
                                        hintUnavailable = result == null
                                        isComputingHint = false
                                    }
                                }
                            },
                            enabled = !isComputingHint,
                            shape = CircleShape,
                            color = if (hintResult != null) colors.primary.copy(alpha = 0.16f) else colors.surfaceElevated,
                            border = BorderStroke(
                                1.dp,
                                if (hintResult != null) colors.primary else colors.hairline.copy(alpha = 0.75f)
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("match_detail_best_move_hint_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (isComputingHint) {
                                    NothingMatrixLoader(
                                        sizeDp = 16.dp,
                                        tokens = nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode).copy(
                                            dotMatrixActive = colors.primary,
                                            dotMatrixInactive = colors.primary.copy(alpha = 0.25f)
                                        )
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Lightbulb,
                                        contentDescription = "Best Move Hint",
                                        tint = if (hintResult != null) colors.primary else colors.accentGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = if (isComputingHint) "Analyzing…" else "Best Move Hint",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (hintResult != null) colors.primary else colors.textPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    val activeHint = hintResult
                    if (activeHint != null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.primary.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("match_detail_best_move_hint_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Best: ${activeHint.san} (${activeHint.fromSquare}→${activeHint.toSquare})",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = GeistMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold
                                        ).withTabularDigits(),
                                        color = colors.primary
                                    )
                                    Text(
                                        text = activeHint.formatEval(),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = GeistMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ).withTabularDigits(),
                                        color = colors.accentGold
                                    )
                                }
                                val pvPreview = activeHint.pvSan.take(4).joinToString(" ")
                                val metaLine = buildString {
                                    if (activeHint.fromOpeningBook) append("Book")
                                    else append("Depth ${activeHint.depth}")
                                    if (pvPreview.isNotBlank()) append(" • Line: $pvPreview")
                                }
                                Text(
                                    text = metaLine,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = GeistMonoFontFamily,
                                        fontSize = 10.5.sp
                                    ).withTabularDigits(),
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else if (hintUnavailable) {
                        Text(
                            text = "No legal moves available from this final position.",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        } else {
            item(key = "event_filter_strip", contentType = "event_filter_strip") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = { keyMomentsOnly = false },
                        shape = CircleShape,
                        color = if (!keyMomentsOnly) colors.primary.copy(alpha = 0.16f) else colors.surface,
                        border = BorderStroke(1.dp, if (!keyMomentsOnly) colors.primary else colors.hairline.copy(alpha = 0.65f)),
                        modifier = Modifier.heightIn(min = 40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                            Text(
                                text = "All Events (${events.size})",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (!keyMomentsOnly) FontWeight.Bold else FontWeight.Medium,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = if (!keyMomentsOnly) colors.primary else colors.textPrimary
                            )
                        }
                    }
                    Surface(
                        onClick = { keyMomentsOnly = true },
                        shape = CircleShape,
                        color = if (keyMomentsOnly) colors.primary.copy(alpha = 0.16f) else colors.surface,
                        border = BorderStroke(1.dp, if (keyMomentsOnly) colors.primary else colors.hairline.copy(alpha = 0.65f)),
                        modifier = Modifier.heightIn(min = 40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                            Text(
                                text = "Key Moments (${events.count { it.isKeyMoment }})",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (keyMomentsOnly) FontWeight.Bold else FontWeight.Medium,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = if (keyMomentsOnly) colors.primary else colors.textPrimary
                            )
                        }
                    }
                }
            }
        }

        items(
            items = filteredEvents,
            key = { it.seq },
            contentType = { "replay_event_row" }
        ) { ev ->
            val isActiveStep = isChessWithFen && events.getOrNull(chessStepIndex)?.seq == ev.seq
            Surface(
                onClick = {
                    if (isChessWithFen) {
                        isPlaying = false
                        val idx = events.indexOfFirst { it.seq == ev.seq }
                        if (idx >= 0) chessStepIndex = idx
                    }
                },
                shape = RoundedCornerShape(12.dp),
                color = if (isActiveStep) colors.primary.copy(alpha = 0.16f) else colors.surface,
                border = BorderStroke(
                    width = if (isActiveStep) 1.2.dp else 0.7.dp,
                    color = when {
                        isActiveStep -> colors.primary
                        ev.isKeyMoment -> colors.accentGold.copy(alpha = 0.45f)
                        else -> colors.hairline.copy(alpha = 0.55f)
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "#${ev.seq}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = if (ev.isKeyMoment) colors.accentGold else colors.textSecondary,
                        modifier = Modifier.width(34.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = ev.summary.ifBlank { ev.type },
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = if (ev.isKeyMoment) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = colors.textPrimary
                        )
                        if (ev.actorName.isNotBlank()) {
                            Text(
                                text = "${ev.actorName} • ${ev.type}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailSegmentChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    Surface(
        onClick = {
            FeedbackManager.playUiTap()
            onClick()
        },
        shape = RoundedCornerShape(14.dp),
        color = if (selected) colors.primary.copy(alpha = 0.16f) else colors.surface,
        border = BorderStroke(1.dp, if (selected) colors.primary else colors.hairline.copy(alpha = 0.65f)),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) colors.primary else colors.textSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
                ),
                color = if (selected) colors.primary else colors.textSecondary,
                maxLines = 1
            )
        }
    }
}
