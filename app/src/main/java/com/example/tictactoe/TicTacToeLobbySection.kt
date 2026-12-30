package com.example.tictactoe

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FeedbackManager
import com.example.ui.components.CopyableErrorBanner
import com.example.ui.components.MorganTonalCard
import com.example.ui.theme.DotoDisplayFontFamily
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.nothingTokensFor

/**
 * Tic Tac Toe Lobby section rendered inside Morgan's unified Games Hub (`LudoLobbyScreen`, hub `5`).
 * Built with White Nothing OS high-contrast obsidian active pills (`#141416` / `#FFFFFF` ink)
 * and ceramic inactive trays (`#EAEAE3` / `#3E3E44` ink), enforcing `>= 48.dp` min tap targets.
 */
@Composable
fun TicTacToeLobbySection(
    lobbyState: TicTacToeLobbyUiState,
    onSelectBoardSize: (TicTacToeBoardSize) -> Unit,
    onSelectWinLength: (Int) -> Unit,
    onSelectSeriesLength: (TicTacToeSeriesLength) -> Unit,
    onSelectFirstTurnMode: (TicTacToeFirstTurnMode) -> Unit,
    onSelectDifficulty: (TicTacToeDifficulty) -> Unit,
    onJoinCodeChanged: (String) -> Unit,
    onCreateRoom: () -> Unit,
    onStartSolo: (TicTacToeDifficulty) -> Unit,
    onJoinRoom: (String) -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(colors.isDark)
    val inactiveTray = if (colors.isDark) Color(0xFF1A1A1E) else Color(0xFFEAEAE3)
    val activePillBg = if (colors.isDark) Color(0xFFFFFFFF) else Color(0xFF141416)
    val activePillFg = if (colors.isDark) Color(0xFF0B0B0D) else Color(0xFFFFFFFF)
    val inactivePillFg = if (colors.isDark) Color(0xFFC8C8CE) else Color(0xFF3E3E44)
    val cardBorder = if (colors.isDark) tokens.hairline else Color(0xFFD4D4CC)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (lobbyState.errorMessage != null) {
            CopyableErrorBanner(
                message = lobbyState.errorMessage,
                title = "Tic Tac Toe Notice",
                onDismiss = onDismissError
            )
        }

        // 1. Rules Configuration Card (3×3 | 5×5, Win Length, Series 5/10/15/20/25, First Turn)
        MorganTonalCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GridOn,
                        contentDescription = null,
                        tint = tokens.nothingRed,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "SERIES RULES",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = DotoDisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        ),
                        color = tokens.inkPrimary
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = tokens.nothingRedDim
                    ) {
                        Text(
                            text = "${lobbyState.selectedBoardSize.shortBadge} • ${lobbyState.selectedWinLength}-ROW • ${lobbyState.selectedSeriesLength.rounds} RD",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = tokens.nothingRed,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                // Board Grid Size: 3×3 | 5×5
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "BOARD GRID",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp
                        ),
                        color = tokens.inkSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TicTacToeBoardSize.entries.forEach { sizeOption ->
                            val selected = lobbyState.selectedBoardSize == sizeOption
                            TttSegmentPill(
                                label = sizeOption.label,
                                selected = selected,
                                activeBg = activePillBg,
                                activeFg = activePillFg,
                                inactiveBg = inactiveTray,
                                inactiveFg = inactivePillFg,
                                borderColor = cardBorder,
                                signalDot = selected,
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    onSelectBoardSize(sizeOption)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ttt_board_${sizeOption.size}")
                            )
                        }
                    }
                }

                // Win Condition (interactive for 5×5; clear read-only badge for 3×3)
                if (lobbyState.selectedBoardSize == TicTacToeBoardSize.FIVE) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "5×5 WIN CONDITION",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.8.sp
                            ),
                            color = tokens.inkSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                4 to "4 in row ★",
                                5 to "5 in row",
                                3 to "3 in row"
                            ).forEach { (len, label) ->
                                val selected = lobbyState.selectedWinLength == len
                                TttSegmentPill(
                                    label = label,
                                    selected = selected,
                                    activeBg = activePillBg,
                                    activeFg = activePillFg,
                                    inactiveBg = inactiveTray,
                                    inactiveFg = inactivePillFg,
                                    borderColor = cardBorder,
                                    onClick = {
                                        FeedbackManager.playUiTap()
                                        onSelectWinLength(len)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ttt_winlen_$len")
                                )
                            }
                        }
                    }
                }

                // Series Length: 5 | 10 | 15 | 20 | 25
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "SET LENGTH (ALL ROUNDS PLAYED)",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp
                        ),
                        color = tokens.inkSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TicTacToeSeriesLength.entries.forEach { lenOpt ->
                            val selected = lobbyState.selectedSeriesLength == lenOpt
                            TttSegmentPill(
                                label = lenOpt.label,
                                selected = selected,
                                activeBg = activePillBg,
                                activeFg = activePillFg,
                                inactiveBg = inactiveTray,
                                inactiveFg = inactivePillFg,
                                borderColor = cardBorder,
                                isMono = true,
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    onSelectSeriesLength(lenOpt)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ttt_rounds_${lenOpt.rounds}")
                            )
                        }
                    }
                }

                // First Turn Mode: Random | X First
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = null,
                            tint = tokens.inkSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "ROUND 1 OPENER (ALTERNATES EVERY ROUND)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.6.sp
                            ),
                            color = tokens.inkSecondary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TicTacToeFirstTurnMode.entries.forEach { modeOpt ->
                            val selected = lobbyState.selectedFirstTurnMode == modeOpt
                            TttSegmentPill(
                                label = modeOpt.label,
                                selected = selected,
                                activeBg = activePillBg,
                                activeFg = activePillFg,
                                inactiveBg = inactiveTray,
                                inactiveFg = inactivePillFg,
                                borderColor = cardBorder,
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    onSelectFirstTurnMode(modeOpt)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Primary Create Online Room CTA (Obsidian hardware button on White!)
                Surface(
                    onClick = {
                        FeedbackManager.playUiTap()
                        onCreateRoom()
                    },
                    enabled = !lobbyState.isBusy,
                    shape = RoundedCornerShape(16.dp),
                    color = activePillBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("ttt_create_room_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = activePillFg,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (lobbyState.isBusy) "Creating Room…" else "Create Online Series Room",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = activePillFg
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(tokens.nothingRed, CircleShape)
                        )
                    }
                }
            }
        }

        // 2. Solo vs Bot Card (Smart AI — strictly disabled in Online PvP)
        MorganTonalCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SmartToy,
                        contentDescription = null,
                        tint = tokens.inkPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "SOLO VS BOT",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = DotoDisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        ),
                        color = tokens.inkPrimary
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = if (lobbyState.selectedBoardSize == TicTacToeBoardSize.THREE) "Minimax" else "Negamax",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = GeistMonoFontFamily),
                        color = tokens.inkSecondary
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TicTacToeDifficulty.entries.forEach { diff ->
                        val selected = lobbyState.selectedDifficulty == diff
                        TttSegmentPill(
                            label = diff.label,
                            selected = selected,
                            activeBg = activePillBg,
                            activeFg = activePillFg,
                            inactiveBg = inactiveTray,
                            inactiveFg = inactivePillFg,
                            borderColor = cardBorder,
                            onClick = {
                                FeedbackManager.playUiTap()
                                onSelectDifficulty(diff)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ttt_diff_${diff.wire}")
                        )
                    }
                }

                Surface(
                    onClick = {
                        FeedbackManager.playUiTap()
                        onStartSolo(lobbyState.selectedDifficulty)
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = inactiveTray,
                    border = BorderStroke(1.dp, cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("ttt_start_solo_btn")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 12.dp)) {
                        Text(
                            text = "Play Solo (${lobbyState.selectedDifficulty.label}) • ${lobbyState.selectedSeriesLength.rounds} Rd",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = tokens.inkPrimary
                        )
                    }
                }
            }
        }

        // 3. Join by 4-digit Room Code
        MorganTonalCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Login,
                        contentDescription = null,
                        tint = tokens.inkPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "JOIN ROOM CODE",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = DotoDisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        ),
                        color = tokens.inkPrimary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = lobbyState.joinCodeInput,
                        onValueChange = onJoinCodeChanged,
                        placeholder = {
                            Text(
                                "4-digit code",
                                fontFamily = GeistMonoFontFamily,
                                color = tokens.inkTertiary
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Go
                        ),
                        keyboardActions = KeyboardActions(
                            onGo = {
                                if (lobbyState.joinCodeInput.length == 4) {
                                    onJoinRoom(lobbyState.joinCodeInput)
                                }
                            }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = tokens.hairlineStrong,
                            unfocusedBorderColor = cardBorder,
                            focusedTextColor = tokens.inkPrimary,
                            unfocusedTextColor = tokens.inkPrimary,
                            focusedContainerColor = inactiveTray,
                            unfocusedContainerColor = inactiveTray
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            onJoinRoom(lobbyState.joinCodeInput)
                        },
                        enabled = !lobbyState.isBusy && lobbyState.joinCodeInput.length == 4,
                        shape = RoundedCornerShape(14.dp),
                        color = if (lobbyState.joinCodeInput.length == 4) activePillBg else inactiveTray,
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .testTag("ttt_join_code_btn")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        ) {
                            Text(
                                text = "Join",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (lobbyState.joinCodeInput.length == 4) activePillFg else tokens.inkTertiary
                            )
                        }
                    }
                }
            }
        }

        // 4. Open Rooms List
        if (lobbyState.openRooms.isNotEmpty()) {
            MorganTonalCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = null,
                            tint = tokens.nothingRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "OPEN SERIES ROOMS",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = DotoDisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp
                            ),
                            color = tokens.inkPrimary
                        )
                    }
                    lobbyState.openRooms.forEach { summary ->
                        Surface(
                            onClick = {
                                FeedbackManager.playUiTap()
                                onJoinRoom(summary.roomCode)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = inactiveTray,
                            border = BorderStroke(1.dp, cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = summary.hostName,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                        color = tokens.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${summary.boardSize}×${summary.boardSize} • ${summary.winLength}-in-row • ${summary.totalRounds} Rd • #${summary.roomCode}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = GeistMonoFontFamily,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = tokens.inkSecondary
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = activePillBg
                                ) {
                                    Text(
                                        text = "JOIN",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = GeistMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = activePillFg,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TttSegmentPill(
    label: String,
    selected: Boolean,
    activeBg: Color,
    activeFg: Color,
    inactiveBg: Color,
    inactiveFg: Color,
    borderColor: Color,
    isMono: Boolean = false,
    signalDot: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = nothingTokensFor(MorganTheme.colors.isDark)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) activeBg else inactiveBg,
        border = BorderStroke(1.dp, if (selected) activeBg else borderColor),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (signalDot) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(tokens.nothingRed, CircleShape)
                )
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = if (isMono) GeistMonoFontFamily else MaterialTheme.typography.labelMedium.fontFamily,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    fontFeatureSettings = if (isMono) "tnum" else null
                ),
                color = if (selected) activeFg else inactiveFg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
