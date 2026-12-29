package com.example.ludo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.FeedbackManager
import com.example.ui.components.GradientActionButton
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganRadii
import com.example.ui.theme.MorganSpacing
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.withTabularDigits

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoloLudoSetupSheet(
    initialConfig: LocalLudoConfig = LocalLudoConfig(),
    onLaunch: (LocalLudoConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = MorganTheme.colors

    var maxPlayers by remember { mutableIntStateOf(initialConfig.maxPlayers.coerceIn(2, 6)) }
    var selectedSeat by remember { mutableIntStateOf(initialConfig.humanSeat) }
    var selectedMode by remember { mutableStateOf(initialConfig.mode) }
    var selectedRules by remember { mutableStateOf(initialConfig.rules.normalized(initialConfig.maxPlayers)) }

    val availableSeats = remember(maxPlayers) { LudoEngine.seatOrderForMaxPlayers(maxPlayers) }
    val effectiveSeat = if (selectedSeat in availableSeats) selectedSeat else availableSeats.last()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        shape = RoundedCornerShape(topStart = MorganRadii.sheet, topEnd = MorganRadii.sheet)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = MorganSpacing.lg)
                .padding(bottom = MorganSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.accentGold.copy(alpha = 0.18f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Casino,
                            contentDescription = null,
                            tint = colors.accentGold,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = "Solo / Sandbox Ludo",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Instant offline arena — no room code & zero database writes",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }

            // 1. Player Count
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "PLAYERS",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(2, 3, 4, 5, 6).forEach { count ->
                        val selected = maxPlayers == count
                        val seats = LudoEngine.seatOrderForMaxPlayers(count)
                        Surface(
                            onClick = {
                                FeedbackManager.playUiTap()
                                maxPlayers = count
                                if (selectedSeat !in seats) selectedSeat = seats.last()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) colors.primaryContainer else colors.surfaceElevated,
                            border = if (selected) BorderStroke(1.5.dp, colors.primary) else null,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("solo_ludo_players_${count}p")
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "${count}P",
                                    style = MaterialTheme.typography.titleSmall.withTabularDigits().copy(
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = if (selected) colors.primary else colors.textPrimary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    seats.forEach { s ->
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(LudoSeat.fromIndex(s).color)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Your Seat Color
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "YOUR SEAT COLOR",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableSeats.forEach { seatIdx ->
                        val seatEnum = LudoSeat.fromIndex(seatIdx)
                        val selected = effectiveSeat == seatIdx
                        Surface(
                            onClick = {
                                FeedbackManager.playUiTap()
                                selectedSeat = seatIdx
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) seatEnum.color.copy(alpha = 0.22f) else colors.surfaceElevated,
                            border = if (selected) BorderStroke(2.dp, seatEnum.color) else null,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("solo_ludo_seat_${seatEnum.label.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(seatEnum.color)
                                )
                                Text(
                                    text = seatEnum.label.take(if (availableSeats.size >= 5) 3 else 6),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // 3. Local Mode
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "LOCAL MODE",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ModeChoiceCard(
                        icon = Icons.Rounded.SmartToy,
                        title = "vs Bots",
                        subtitle = "Solo vs AI",
                        selected = selectedMode == LocalLudoMode.SOLO_VS_BOTS,
                        onClick = { selectedMode = LocalLudoMode.SOLO_VS_BOTS },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("solo_ludo_mode_bots")
                    )
                    ModeChoiceCard(
                        icon = Icons.Rounded.Groups,
                        title = "Pass & Play",
                        subtitle = "2–6 friends",
                        selected = selectedMode == LocalLudoMode.PASS_AND_PLAY,
                        onClick = { selectedMode = LocalLudoMode.PASS_AND_PLAY },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("solo_ludo_mode_pass_and_play")
                    )
                    ModeChoiceCard(
                        icon = Icons.Rounded.Tune,
                        title = "Sandbox",
                        subtitle = "Pick 1–6 dice",
                        selected = selectedMode == LocalLudoMode.FULL_SANDBOX,
                        onClick = { selectedMode = LocalLudoMode.FULL_SANDBOX },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("solo_ludo_mode_sandbox")
                    )
                }
            }

            // 4. House Rules Presets & Pill Toggles
            LudoHouseRulesPanel(
                rules = selectedRules,
                maxPlayers = maxPlayers,
                onRulesChanged = { next -> selectedRules = next.normalized(maxPlayers) },
                onPresetSelected = { preset ->
                    if (preset == LudoRulesPreset.TEAM_2V2) {
                        maxPlayers = 4
                    }
                    selectedRules = preset.toConfig(if (preset == LudoRulesPreset.TEAM_2V2) 4 else maxPlayers)
                }
            )

            Spacer(modifier = Modifier.height(2.dp))

            GradientActionButton(
                text = when (selectedMode) {
                    LocalLudoMode.FULL_SANDBOX -> "Launch Full Sandbox"
                    LocalLudoMode.PASS_AND_PLAY -> "Start Pass & Play ($maxPlayers Players)"
                    LocalLudoMode.SOLO_VS_BOTS -> "Play Solo vs Smart Bots"
                },
                icon = Icons.Rounded.PlayArrow,
                onClick = {
                    val finalRules = selectedRules.normalized(maxPlayers)
                    onLaunch(
                        LocalLudoConfig(
                            maxPlayers = maxPlayers,
                            humanSeat = effectiveSeat,
                            mode = selectedMode,
                            gameMode = finalRules.legacyGameMode,
                            rules = finalRules
                        )
                    )
                },
                modifier = Modifier.testTag("solo_ludo_launch_button")
            )
        }
    }
}

/**
 * Shared compact House Rules preset strip + pill toggles used by both [SoloLudoSetupSheet]
 * and [LudoLobbyScreen]. Keeps >= 48.dp touch targets and Geist Mono micro-typography.
 */
@Composable
fun LudoHouseRulesPanel(
    rules: LudoRulesConfig,
    maxPlayers: Int,
    onRulesChanged: (LudoRulesConfig) -> Unit,
    onPresetSelected: (LudoRulesPreset) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    var expanded by remember { mutableStateOf(false) }
    val activePreset = remember(rules, maxPlayers) { rules.normalized(maxPlayers).matchingPreset() }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "HOUSE RULES",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = com.example.ui.theme.GeistMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = colors.textSecondary
            )
            Surface(
                onClick = {
                    FeedbackManager.playUiTap()
                    expanded = !expanded
                },
                shape = RoundedCornerShape(50),
                color = colors.surfaceElevated,
                modifier = Modifier
                    .height(34.dp)
                    .testTag("ludo_house_rules_expand")
            ) {
                Text(
                    text = if (expanded) "HIDE ▲" else "CUSTOMIZE ▼",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = com.example.ui.theme.GeistMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }

        // 1-Tap Presets: Classic | Fast Blitz | Chaos Party | Team 2v2
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LudoRulesPreset.entries.forEach { preset ->
                val isSelected = activePreset == preset
                Surface(
                    onClick = {
                        FeedbackManager.playUiTap()
                        onPresetSelected(preset)
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) colors.primaryContainer else colors.surfaceElevated,
                    border = if (isSelected) BorderStroke(1.5.dp, colors.primary) else null,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("ludo_preset_${preset.wire}")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = com.example.ui.theme.GeistMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (isSelected) colors.primary else colors.textPrimary,
                            textAlign = TextAlign.Center,
                            maxLines = 2
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            rules.normalized(maxPlayers).summaryBadges().take(4).forEach { badge ->
                Surface(
                    shape = RoundedCornerShape(50),
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.dp, colors.hairline)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.withTabularDigits().copy(
                            fontFamily = com.example.ui.theme.GeistMonoFontFamily,
                            fontWeight = FontWeight.Medium
                        ),
                        color = colors.textSecondary,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        if (expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "DICE RNG",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = com.example.ui.theme.GeistMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DiceMode.entries.forEach { dMode ->
                        RuleTogglePill(
                            label = dMode.shortLabel,
                            selected = rules.diceMode == dMode,
                            onClick = { onRulesChanged(rules.copy(diceMode = dMode)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RuleTogglePill(
                        label = if (rules.tokensPerPlayer <= 2) "2 Tokens" else "4 Tokens",
                        selected = rules.tokensPerPlayer <= 2,
                        onClick = {
                            onRulesChanged(rules.copy(tokensPerPlayer = if (rules.tokensPerPlayer <= 2) 4 else 2))
                        },
                        modifier = Modifier.weight(1f)
                    )
                    RuleTogglePill(
                        label = if (rules.exitOnOneOrSix) "1 or 6 Exit" else "6 Only Exit",
                        selected = rules.exitOnOneOrSix,
                        onClick = { onRulesChanged(rules.copy(exitOnOneOrSix = !rules.exitOnOneOrSix)) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RuleTogglePill(
                        label = if (rules.safeBlocks == SafeBlockMode.BLOCKADE) "Blockades ON" else "Passable Stack",
                        selected = rules.safeBlocks == SafeBlockMode.BLOCKADE,
                        onClick = {
                            val next = if (rules.safeBlocks == SafeBlockMode.BLOCKADE) SafeBlockMode.PASSABLE else SafeBlockMode.BLOCKADE
                            onRulesChanged(rules.copy(safeBlocks = next))
                        },
                        modifier = Modifier.weight(1f)
                    )
                    RuleTogglePill(
                        label = if (rules.tripleSixRule == TripleSixRule.FORFEIT_TURN) "3×6 Skip" else "6→6→1–5",
                        selected = rules.tripleSixRule == TripleSixRule.FORFEIT_TURN,
                        onClick = {
                            val next = if (rules.tripleSixRule == TripleSixRule.FORFEIT_TURN) TripleSixRule.BANNED else TripleSixRule.FORFEIT_TURN
                            onRulesChanged(rules.copy(tripleSixRule = next))
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RuleTogglePill(
                        label = if (rules.bonusOnCapture) "Cut Bonus ON" else "No Cut Bonus",
                        selected = rules.bonusOnCapture,
                        onClick = { onRulesChanged(rules.copy(bonusOnCapture = !rules.bonusOnCapture)) },
                        modifier = Modifier.weight(1f)
                    )
                    RuleTogglePill(
                        label = if (rules.bonusOnHome) "Home Bonus ON" else "No Home Bonus",
                        selected = rules.bonusOnHome,
                        onClick = { onRulesChanged(rules.copy(bonusOnHome = !rules.bonusOnHome)) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RuleTogglePill(
                        label = if (rules.finishMode == FinishMode.FIRST_ONLY) "1st Wins" else "All Ranks",
                        selected = rules.finishMode == FinishMode.FIRST_ONLY,
                        onClick = {
                            val next = if (rules.finishMode == FinishMode.FIRST_ONLY) FinishMode.ALL_RANKS else FinishMode.FIRST_ONLY
                            onRulesChanged(rules.copy(finishMode = next))
                        },
                        modifier = Modifier.weight(1f)
                    )
                    RuleTogglePill(
                        label = "Shapes (CB)",
                        selected = rules.colorblindShapes,
                        onClick = { onRulesChanged(rules.copy(colorblindShapes = !rules.colorblindShapes)) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (maxPlayers == 4) {
                    RuleTogglePill(
                        label = if (rules.teamMode2v2) "Team 2v2 ON (Opposite Seats)" else "Enable Team 2v2",
                        selected = rules.teamMode2v2,
                        onClick = { onRulesChanged(rules.copy(teamMode2v2 = !rules.teamMode2v2)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun RuleTogglePill(
    label: String,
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
        shape = RoundedCornerShape(12.dp),
        color = if (selected) colors.primaryContainer else colors.surfaceElevated,
        border = BorderStroke(1.dp, if (selected) colors.primary else colors.hairline),
        modifier = modifier.height(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.withTabularDigits().copy(
                    fontFamily = com.example.ui.theme.GeistMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = if (selected) colors.primary else colors.textSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ModeChoiceCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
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
        shape = RoundedCornerShape(16.dp),
        color = if (selected) colors.primaryContainer else colors.surfaceElevated,
        border = if (selected) BorderStroke(1.5.dp, colors.primary) else null,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) colors.primary else colors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = if (selected) colors.primary else colors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }
    }
}
