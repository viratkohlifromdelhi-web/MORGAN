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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.VaultRecordingItem
import com.example.audio.VaultRecordingPlayer
import com.example.data.FeedbackManager
import com.example.data.FirebaseProvider
import com.example.ui.components.NothingMatrixLoader
import com.example.ui.theme.MorganEditorial
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.nothingTokensFor
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HISTORY_DATE_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d • HH:mm", Locale.US)

private enum class HistoryPlayerScope { ALL, MINE, SELECTED }

/**
 * Public Match History Hub allowing any player to browse their own OR any other player's
 * match history, filter by game/mode, view dynamic aggregate stats, and launch detailed analysis.
 */
@Composable
fun GameHistoryScreen(
    onBack: () -> Unit,
    initialFocusPlayerUid: String? = null,
    initialFocusPlayerName: String? = null,
    onShareMatchSummary: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)
    val myUid = remember { FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid.orEmpty() }

    val historyFlow = remember { MatchHistoryRepository.observeRecentMatches(limit = 100L) }
    val allMatches by historyFlow.collectAsStateWithLifecycle(
        initialValue = MatchHistoryRepository.getCachedRecent()
    )

    var selectedScope by remember(initialFocusPlayerUid) {
        mutableStateOf(
            when {
                !initialFocusPlayerUid.isNullOrBlank() && initialFocusPlayerUid != myUid -> HistoryPlayerScope.SELECTED
                !initialFocusPlayerUid.isNullOrBlank() -> HistoryPlayerScope.MINE
                else -> HistoryPlayerScope.ALL
            }
        )
    }
    var pickedPlayerUid by remember(initialFocusPlayerUid) { mutableStateOf(initialFocusPlayerUid.orEmpty()) }
    var pickedPlayerName by remember(initialFocusPlayerName) { mutableStateOf(initialFocusPlayerName.orEmpty()) }
    var selectedGame by remember { mutableStateOf<MatchGameType?>(null) }
    var selectedMode by remember { mutableStateOf<MatchMode?>(null) }
    var activeMatchDetail by remember { mutableStateOf<MatchHistoryRecord?>(null) }
    var showPlayerPicker by remember { mutableStateOf(false) }
    var isBackfilling by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        isBackfilling = true
        MatchHistoryRepository.backfillLegacyMatches(context)
        isBackfilling = false
    }

    if (activeMatchDetail != null) {
        MatchDetailAnalysisScreen(
            match = activeMatchDetail!!,
            onBack = { activeMatchDetail = null },
            onShareSummary = onShareMatchSummary,
            onPlayLinkedRecording = { rec: VaultRecordingItem ->
                VaultRecordingPlayer.togglePlay(context, rec)
            },
            modifier = modifier
        )
        return
    }

    BackHandler(onBack = onBack)

    val focusUid = when (selectedScope) {
        HistoryPlayerScope.ALL -> null
        HistoryPlayerScope.MINE -> myUid.takeIf { it.isNotBlank() }
        HistoryPlayerScope.SELECTED -> pickedPlayerUid.takeIf { it.isNotBlank() }
    }

    val filteredMatches = remember(allMatches, focusUid, selectedGame, selectedMode) {
        allMatches.filter { m ->
            (focusUid == null || focusUid in m.participantUids) &&
                (selectedGame == null || m.gameEnum == selectedGame) &&
                (selectedMode == null || m.modeEnum == selectedMode)
        }
    }

    val aggregates = remember(filteredMatches, focusUid) {
        MatchAnalyzer.computeAggregateStats(filteredMatches, focusUid)
    }

    val knownPlayers = remember(allMatches) {
        allMatches.flatMap { it.players }
            .filter { it.uid.isNotBlank() && !it.isBot }
            .distinctBy { it.uid }
            .sortedBy { it.labelName.lowercase() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("game_history_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.textPrimary
                )
            }
            Text(
                text = "Match History",
                fontFamily = MorganEditorial,
                fontSize = 24.sp,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(
                onClick = {
                    FeedbackManager.playUiTap()
                    scope.launch {
                        isBackfilling = true
                        MatchHistoryRepository.backfillLegacyMatches(context, force = true)
                        isBackfilling = false
                    }
                },
                modifier = Modifier.testTag("game_history_refresh_button")
            ) {
                if (isBackfilling) {
                    NothingMatrixLoader(
                        sizeDp = 20.dp,
                        tokens = tokens.copy(
                            nothingRed = colors.primary,
                            dotMatrixActive = colors.primary
                        )
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Sync past matches",
                        tint = colors.textPrimary
                    )
                }
            }
        }

        // Player Scope Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HistoryPillChip(
                label = "All Matches",
                selected = selectedScope == HistoryPlayerScope.ALL,
                onClick = { selectedScope = HistoryPlayerScope.ALL },
                modifier = Modifier.testTag("history_scope_all")
            )
            HistoryPillChip(
                label = "My Matches",
                selected = selectedScope == HistoryPlayerScope.MINE,
                onClick = { selectedScope = HistoryPlayerScope.MINE },
                modifier = Modifier.testTag("history_scope_mine")
            )
            HistoryPillChip(
                label = if (selectedScope == HistoryPlayerScope.SELECTED && pickedPlayerName.isNotBlank()) {
                    pickedPlayerName
                } else {
                    "Pick Player"
                },
                selected = selectedScope == HistoryPlayerScope.SELECTED,
                leadingIcon = Icons.Rounded.PersonSearch,
                onClick = { showPlayerPicker = true },
                modifier = Modifier.testTag("history_scope_player")
            )
        }

        // Game & Mode Filters
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HistoryPillChip(
                label = "All Games",
                selected = selectedGame == null,
                onClick = { selectedGame = null }
            )
            MatchGameType.entries.forEach { game ->
                HistoryPillChip(
                    label = game.shortLabel,
                    selected = selectedGame == game,
                    onClick = { selectedGame = if (selectedGame == game) null else game }
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            MatchMode.entries.forEach { mode ->
                HistoryPillChip(
                    label = mode.label,
                    selected = selectedMode == mode,
                    onClick = { selectedMode = if (selectedMode == mode) null else mode }
                )
            }
        }

        // Dynamic Aggregate Strip
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.65f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                AggregateStatCell("Matches", "${aggregates.totalMatches}", colors.textPrimary)
                if (focusUid != null) {
                    AggregateStatCell("Wins", "${aggregates.wins}", tokens.sageGreenTint)
                    AggregateStatCell("Win %", "${aggregates.winRatePct}%", colors.accentGold)
                } else {
                    AggregateStatCell("Top Game", aggregates.favoriteGame?.shortLabel ?: "—", colors.primary)
                    AggregateStatCell("Draws", "${aggregates.draws}", colors.accentGold)
                }
                val totalMin = (aggregates.totalDurationMs / 60_000L).coerceAtLeast(0L)
                AggregateStatCell("Playtime", "${totalMin}m", colors.textSecondary)
            }
        }

        if (filteredMatches.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No matches found for this filter yet.\nFinish a game to capture live analytics & replays!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(
                    key = "weekly_activity_dot_plot",
                    contentType = "weekly_activity_chart"
                ) {
                    WeeklyActivityDotPlot(matches = filteredMatches)
                }
                items(
                    items = filteredMatches,
                    key = { it.matchId },
                    contentType = { "match_history_card" }
                ) { match ->
                    MatchHistoryCard(
                        match = match,
                        onClick = {
                            FeedbackManager.playUiTap()
                            activeMatchDetail = match
                        }
                    )
                }
            }
        }
    }

    if (showPlayerPicker) {
        var query by remember { mutableStateOf("") }
        val candidates = remember(knownPlayers, query) {
            val q = query.trim().lowercase()
            if (q.isBlank()) knownPlayers else knownPlayers.filter {
                it.labelName.lowercase().contains(q) || it.username.lowercase().contains(q)
            }
        }
        AlertDialog(
            onDismissRequest = { showPlayerPicker = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = colors.surface,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = {
                Text(
                    "Inspect Player History",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search player...") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primary,
                            unfocusedBorderColor = colors.hairline,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(
                            items = candidates,
                            key = { it.uid },
                            contentType = { "player_picker_row" }
                        ) { p ->
                            Surface(
                                onClick = {
                                    pickedPlayerUid = p.uid
                                    pickedPlayerName = p.labelName
                                    selectedScope = HistoryPlayerScope.SELECTED
                                    showPlayerPicker = false
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = colors.surfaceElevated,
                                border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = p.labelName,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (p.username.isNotBlank()) {
                                        Text(
                                            text = "@${p.username}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPlayerPicker = false }) {
                    Text("Close", color = colors.primary, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun HistoryPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    val colors = MorganTheme.colors
    Surface(
        onClick = {
            FeedbackManager.playUiTap()
            onClick()
        },
        shape = CircleShape,
        color = if (selected) colors.primary.copy(alpha = if (colors.isDark) 0.18f else 0.12f) else colors.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) colors.primary else colors.hairline.copy(alpha = 0.72f)
        ),
        modifier = modifier.heightIn(min = 40.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (selected) colors.primary else colors.textSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontFeatureSettings = "tnum"
                ),
                color = if (selected) colors.primary else colors.textPrimary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun AggregateStatCell(label: String, value: String, valueColor: Color) {
    val colors = MorganTheme.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                fontFeatureSettings = "tnum"
            ),
            color = valueColor,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun MatchHistoryCard(
    match: MatchHistoryRecord,
    onClick: () -> Unit
) {
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)
    val recTint = tokens.sageGreenTint
    val dateLabel = remember(match.endedAtMs) {
        if (match.endedAtMs > 0L) {
            Instant.ofEpochMilli(match.endedAtMs)
                .atZone(ZoneId.systemDefault())
                .format(HISTORY_DATE_FORMATTER)
        } else ""
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("match_history_card_${match.matchId}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colors.primary.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = match.gameEnum.shortLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = colors.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colors.hairline.copy(alpha = 0.35f)
                ) {
                    Text(
                        text = match.modeEnum.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                if (match.hasRecording) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = recTint.copy(alpha = 0.15f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = "Has game recording",
                                tint = recTint,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "REC",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                                color = recTint
                            )
                        }
                    }
                }
                if (match.isLegacyRecord) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = colors.accentGold.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "Legacy",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = colors.accentGold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = colors.textSecondary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!match.isDraw) {
                    Icon(
                        imageVector = Icons.Rounded.EmojiEvents,
                        contentDescription = null,
                        tint = colors.accentGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = if (match.isDraw) "Draw • ${match.players.joinToString(" vs ") { it.labelName }}"
                    else "${match.winnerName.ifBlank { "Winner" }} won",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Analyze",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.primary
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = "Open match analysis",
                    tint = colors.primary,
                    modifier = Modifier.size(16.dp)
                )
            }

            // Mini player chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                match.players.take(4).forEach { p ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .background(colors.primary.copy(alpha = 0.2f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = p.labelName.take(1).uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = colors.textPrimary
                            )
                        }
                        Text(
                            text = p.labelName.substringBefore(' '),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            maxLines = 1
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = match.formattedDuration,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.textSecondary
                )
            }
        }
    }
}
