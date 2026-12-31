package com.example.ludo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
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
import androidx.compose.ui.unit.sp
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
    val tokens = com.example.ui.theme.nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)
    val normRules = remember(rules, maxPlayers) { rules.normalized(maxPlayers) }
    var expanded by remember { mutableStateOf(false) }
    var showModeRulesSheet by remember { mutableStateOf(false) }
    val isAlpha = normRules.mode == LudoMode.ALPHA
    val activeSubtype = normRules.alphaSubtype ?: LudoAlphaSubtype.DYNAMIC_ARENA

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "LUDO MODE",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = com.example.ui.theme.GeistMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textSecondary,
                    maxLines = 1
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isAlpha) tokens.nothingRed else tokens.surfaceElevated,
                    border = BorderStroke(
                        1.dp,
                        if (isAlpha) tokens.nothingRed else tokens.hairlineStrong.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.testTag("ludo_active_ruleset_badge")
                ) {
                    Text(
                        text = normRules.modeBadgeText.uppercase(),
                        style = androidx.compose.ui.text.TextStyle(
                            fontFamily = com.example.ui.theme.GeistMonoFontFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.5.sp,
                            color = if (isAlpha) androidx.compose.ui.graphics.Color.White else tokens.inkPrimary,
                            fontFeatureSettings = "tnum"
                        ),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    onClick = {
                        FeedbackManager.playUiTap()
                        showModeRulesSheet = true
                    },
                    shape = RoundedCornerShape(50),
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.dp, tokens.hairline),
                    modifier = Modifier
                        .heightIn(min = 32.dp)
                        .testTag("ludo_mode_rules_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "Mode rules and descriptions",
                            tint = tokens.inkPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "RULES",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = com.example.ui.theme.GeistMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            ),
                            color = tokens.inkPrimary,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    onClick = {
                        FeedbackManager.playUiTap()
                        expanded = !expanded
                    },
                    shape = RoundedCornerShape(50),
                    color = colors.surfaceElevated,
                    modifier = Modifier
                        .heightIn(min = 32.dp)
                        .testTag("ludo_house_rules_expand")
                ) {
                    Text(
                        text = if (expanded) "HIDE ▲" else "TUNE ▼",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = com.example.ui.theme.GeistMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        ),
                        color = colors.primary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Primary 2-Path Mode Selector: CLASSICAL LUDO (default) | ALPHA LUDO
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LudoMode.entries.forEach { mode ->
                val selected = normRules.mode == mode
                val isModeAlpha = mode == LudoMode.ALPHA
                Surface(
                    onClick = {
                        FeedbackManager.playUiTap()
                        val updated = if (isModeAlpha) {
                            LudoRulesConfig.alphaWithSubtype(activeSubtype, maxPlayers)
                                .copy(colorblindShapes = normRules.colorblindShapes)
                        } else {
                            normRules.pureClassic().normalized(maxPlayers)
                        }
                        onRulesChanged(updated)
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = when {
                        selected && isModeAlpha -> tokens.nothingRed
                        selected -> tokens.inkPrimary
                        else -> tokens.surfaceCard
                    },
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = when {
                            selected && isModeAlpha -> tokens.nothingRed
                            selected -> tokens.inkPrimary
                            else -> tokens.hairline
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("ludo_mode_path_${mode.wire.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = mode.label.uppercase(),
                            style = androidx.compose.ui.text.TextStyle(
                                fontFamily = com.example.ui.theme.GeistMonoFontFamily,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.5.sp,
                                color = if (selected) {
                                    if (isModeAlpha) androidx.compose.ui.graphics.Color.White else tokens.surfaceCard
                                } else tokens.inkPrimary,
                                fontFeatureSettings = "tnum"
                            ),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Text(
                            text = mode.tagline,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) {
                                (if (isModeAlpha) androidx.compose.ui.graphics.Color.White else tokens.surfaceCard).copy(alpha = 0.85f)
                            } else tokens.inkSecondary,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Alpha Ludo Subtypes (shown cleanly ONLY when Alpha Ludo is selected)
        if (isAlpha) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("ludo_alpha_subtypes_row"),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LudoAlphaSubtype.entries.forEach { subtype ->
                    val isSelected = activeSubtype == subtype
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            val nextMax = if (subtype == LudoAlphaSubtype.TEAM_2V2) 4 else maxPlayers
                            val updated = LudoRulesConfig.alphaWithSubtype(subtype, nextMax)
                                .copy(colorblindShapes = normRules.colorblindShapes)
                            onRulesChanged(updated)
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) tokens.nothingRed.copy(alpha = 0.14f) else colors.surfaceElevated,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) tokens.nothingRed else tokens.hairline
                        ),
                        modifier = Modifier
                            .widthIn(min = 84.dp)
                            .heightIn(min = 48.dp)
                            .testTag("ludo_alpha_subtype_${subtype.wire.lowercase()}")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = subtype.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = com.example.ui.theme.GeistMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (isSelected) tokens.nothingRed else colors.textPrimary,
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                            Text(
                                text = subtype.shortBadge,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = com.example.ui.theme.GeistMonoFontFamily,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = if (isSelected) tokens.nothingRed.copy(alpha = 0.85f) else colors.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Inline Gameplay Description Card for the currently selected Mode / Alpha Subtype
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.surfaceElevated,
            border = BorderStroke(1.dp, if (isAlpha) tokens.nothingRed.copy(alpha = 0.30f) else tokens.hairline),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ludo_mode_description_card")
        ) {
            Text(
                text = if (isAlpha) activeSubtype.description else LudoMode.CLASSICAL.description,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 16.sp),
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
            )
        }

        // Summary chips row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            normRules.summaryBadges().forEach { badge ->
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

        if (showModeRulesSheet) {
            LudoModeRulesSheet(
                activeRules = normRules,
                onDismiss = { showModeRulesSheet = false }
            )
        }

        val isDynamic = isAlpha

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
                            selected = normRules.diceMode == dMode,
                            onClick = { onRulesChanged(normRules.copy(diceMode = dMode)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (isDynamic) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        RuleTogglePill(
                            label = if (normRules.bountyCutEnabled) "Bounty Cuts ON" else "Bounty Cuts OFF",
                            selected = normRules.bountyCutEnabled,
                            onClick = { onRulesChanged(normRules.copy(bountyCutEnabled = !normRules.bountyCutEnabled)) },
                            modifier = Modifier.weight(1f)
                        )
                        RuleTogglePill(
                            label = if (normRules.momentumCardsEnabled) "Momentum Cards ON" else "Cards OFF",
                            selected = normRules.momentumCardsEnabled,
                            onClick = { onRulesChanged(normRules.copy(momentumCardsEnabled = !normRules.momentumCardsEnabled)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RuleTogglePill(
                        label = if (normRules.tokensPerPlayer <= 2) "2 Tokens" else "4 Tokens",
                        selected = normRules.tokensPerPlayer <= 2,
                        onClick = {
                            onRulesChanged(normRules.copy(tokensPerPlayer = if (normRules.tokensPerPlayer <= 2) 4 else 2))
                        },
                        modifier = Modifier.weight(1f)
                    )
                    RuleTogglePill(
                        label = if (normRules.exitOnOneOrSix) "1 or 6 Exit" else "6 Only Exit",
                        selected = normRules.exitOnOneOrSix,
                        onClick = { onRulesChanged(normRules.copy(exitOnOneOrSix = !normRules.exitOnOneOrSix)) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RuleTogglePill(
                        label = if (normRules.safeBlocks == SafeBlockMode.BLOCKADE) "Blockades ON" else "Passable Stack",
                        selected = normRules.safeBlocks == SafeBlockMode.BLOCKADE,
                        onClick = {
                            val next = if (normRules.safeBlocks == SafeBlockMode.BLOCKADE) SafeBlockMode.PASSABLE else SafeBlockMode.BLOCKADE
                            onRulesChanged(normRules.copy(safeBlocks = next))
                        },
                        modifier = Modifier.weight(1f)
                    )
                    RuleTogglePill(
                        label = if (normRules.tripleSixRule == TripleSixRule.FORFEIT_TURN) "3×6 Skip" else "6→6→1–5",
                        selected = normRules.tripleSixRule == TripleSixRule.FORFEIT_TURN,
                        onClick = {
                            val next = if (normRules.tripleSixRule == TripleSixRule.FORFEIT_TURN) TripleSixRule.BANNED else TripleSixRule.FORFEIT_TURN
                            onRulesChanged(normRules.copy(tripleSixRule = next))
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RuleTogglePill(
                        label = if (normRules.bonusOnCapture) "Cut Bonus ON" else "No Cut Bonus",
                        selected = normRules.bonusOnCapture,
                        onClick = { onRulesChanged(normRules.copy(bonusOnCapture = !normRules.bonusOnCapture)) },
                        modifier = Modifier.weight(1f)
                    )
                    RuleTogglePill(
                        label = if (normRules.bonusOnHome) "Home Bonus ON" else "No Home Bonus",
                        selected = normRules.bonusOnHome,
                        onClick = { onRulesChanged(normRules.copy(bonusOnHome = !normRules.bonusOnHome)) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RuleTogglePill(
                        label = if (normRules.finishMode == FinishMode.FIRST_ONLY) "1st Wins" else "All Ranks",
                        selected = normRules.finishMode == FinishMode.FIRST_ONLY,
                        onClick = {
                            val next = if (normRules.finishMode == FinishMode.FIRST_ONLY) FinishMode.ALL_RANKS else FinishMode.FIRST_ONLY
                            onRulesChanged(normRules.copy(finishMode = next))
                        },
                        modifier = Modifier.weight(1f)
                    )
                    RuleTogglePill(
                        label = "Shapes (CB)",
                        selected = normRules.colorblindShapes,
                        onClick = { onRulesChanged(normRules.copy(colorblindShapes = !normRules.colorblindShapes)) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (maxPlayers == 4) {
                    RuleTogglePill(
                        label = if (normRules.teamMode2v2) "Team 2v2 ON (Opposite Seats)" else "Enable Team 2v2",
                        selected = normRules.teamMode2v2,
                        onClick = { onRulesChanged(normRules.copy(teamMode2v2 = !normRules.teamMode2v2)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun RuleCompactChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val tokens = com.example.ui.theme.nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)
    val active = selected && enabled
    Surface(
        onClick = {
            if (enabled) {
                FeedbackManager.playUiTap()
                onClick()
            }
        },
        enabled = enabled,
        shape = RoundedCornerShape(999.dp),
        color = if (active) tokens.nothingRedDim else tokens.surfaceElevated.copy(alpha = if (enabled) 0.72f else 0.35f),
        border = BorderStroke(
            width = 1.dp,
            color = if (active) tokens.nothingRed else tokens.hairline.copy(alpha = if (enabled) 0.85f else 0.45f)
        ),
        modifier = modifier.height(36.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
            Text(
                text = label,
                style = androidx.compose.ui.text.TextStyle(
                    fontFamily = com.example.ui.theme.GeistMonoFontFamily,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        active -> tokens.nothingRedText
                        enabled -> tokens.inkSecondary
                        else -> tokens.inkTertiary
                    },
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1
            )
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
