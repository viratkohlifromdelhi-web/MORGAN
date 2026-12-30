package com.example.snakes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SmartToy
import com.example.ui.components.NothingMatrixLoader
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ChatRoom
import com.example.data.FeedbackManager
import com.example.ui.components.GradientActionButton
import com.example.ui.components.MorganPillButton
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.components.MorganTonalCard
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.MorganRadii
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.morganDisplayFont
import com.example.ui.theme.withTabularDigits

/**
 * Modular Snakes & Ladders Lobby & Waiting Room view embedded inside the unified Games Hub.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SnakesLobbySection(
    currentUserId: String,
    lobbyState: SnakesLobbyUiState,
    uiState: SnakesUiState,
    availableChats: List<ChatRoom>,
    onSelectMaxPlayers: (Int) -> Unit,
    onSelectMode: (SnakesMode) -> Unit,
    onSelectGameMode: (com.example.ludo.SnakesGameMode) -> Unit = {},
    onSelectRuleset: (com.example.ludo.ArenaRuleset) -> Unit = {},
    onSelectTheme: (SnakesBoardTheme) -> Unit,
    onJoinCodeChanged: (String) -> Unit,
    onCreateRoom: () -> Unit,
    onJoinRoom: () -> Unit,
    onStartSoloVsBot: () -> Unit,
    onStartLocalPassAndPlay: () -> Unit = {},
    onStartMatch: () -> Unit,
    onLeaveRoom: () -> Unit,
    onSendInviteToChat: (chatId: String, roomCode: String) -> Unit,
    onCopyCodeFeedback: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val context = LocalContext.current
    // B-19 deferred: LocalClipboard requires Compose UI 1.8+ (current composeBom = 2024.09.00 is 1.7.x).
    val clipboard = LocalClipboardManager.current
    var showInviteSheet by remember { mutableStateOf(false) }

    val activeRoom = uiState.room
    val isInWaitingRoom = uiState.activeRoomCode != null &&
        activeRoom != null &&
        activeRoom.meta.status == SnakesRoomStatus.WAITING

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Error banner if any
        val errorMsg = lobbyState.errorMessage ?: uiState.roomError
        if (!errorMsg.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.danger.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = colors.danger,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = errorMsg,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (uiState.isLoadingRoom && activeRoom == null) {
            MorganTonalCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    NothingMatrixLoader(sizeDp = 22.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Connecting to Snakes room #${uiState.activeRoomCode.orEmpty()}…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary
                    )
                }
            }
        } else if (isInWaitingRoom && activeRoom != null) {
            // Waiting Room View
            val meta = activeRoom.meta
            val ordered = activeRoom.orderedPlayers
            val isHost = meta.hostUid == currentUserId

            MorganTonalCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "WAITING ROOM",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.sp
                                ),
                                color = colors.secondary
                            )
                            Text(
                                text = "${meta.mode.label} • ${meta.boardTheme.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        Surface(
                            onClick = {
                                FeedbackManager.playUiTap()
                                clipboard.setText(AnnotatedString(meta.roomCode))
                                onCopyCodeFeedback()
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = colors.surfaceElevated,
                            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f)),
                            modifier = Modifier.testTag("snakes_copy_code_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "#${meta.roomCode}",
                                    style = MaterialTheme.typography.titleSmall.withTabularDigits().copy(
                                        fontFamily = GeistMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = colors.primary
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy room code",
                                    tint = colors.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }

                    // Seated Players List
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Players (${ordered.size}/${meta.maxPlayers})",
                            style = MaterialTheme.typography.labelLarge.withTabularDigits().copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                        ordered.forEach { p ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = colors.surfaceElevated,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(p.seatEnum.accentColor)
                                    )
                                    MorganSquircleAvatar(
                                        name = p.bestName,
                                        photoUrl = p.photoUrl,
                                        size = 32.dp
                                    )
                                    Text(
                                        text = p.bestName,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                        color = colors.textPrimary,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (p.uid == meta.hostUid) {
                                        Surface(
                                            shape = CircleShape,
                                            color = colors.accentGold.copy(alpha = 0.18f)
                                        ) {
                                            Text(
                                                text = "HOST",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                                color = colors.accentGold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Invite Friend CTA
                    MorganPillButton(
                        text = "Invite Friends",
                        secondary = true,
                        onClick = { showInviteSheet = true },
                        height = 46.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("snakes_invite_friends_button")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MorganPillButton(
                            text = "Leave",
                            secondary = true,
                            onClick = onLeaveRoom,
                            height = 48.dp,
                            modifier = Modifier.weight(1f)
                        )
                        if (isHost) {
                            GradientActionButton(
                                text = if (ordered.size >= 2) "Start Match" else "Need 2+ Players",
                                enabled = ordered.size >= 2,
                                onClick = onStartMatch,
                                modifier = Modifier
                                    .weight(1.4f)
                                    .height(48.dp)
                                    .testTag("snakes_start_match_button")
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = colors.surfaceElevated,
                                modifier = Modifier
                                    .weight(1.4f)
                                    .height(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "Waiting for host…",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Main Snakes & Ladders Setup & Entry Cards
            // 1. Mode Selector (Classic vs Rival Chaos)
            MorganTonalCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val tokens = com.example.ui.theme.nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)
                    val isDynamic = lobbyState.ruleset == com.example.ludo.ArenaRuleset.DYNAMIC_ARENA
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Ruleset & Mode",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = morganDisplayFont(),
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.textPrimary
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isDynamic) tokens.nothingRed else tokens.surfaceElevated,
                            border = BorderStroke(
                                1.dp,
                                if (isDynamic) tokens.nothingRed else tokens.hairlineStrong.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.testTag("snakes_active_ruleset_badge")
                        ) {
                            Text(
                                text = lobbyState.ruleset.shortLabel.uppercase(),
                                style = androidx.compose.ui.text.TextStyle(
                                    fontFamily = GeistMonoFontFamily,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.5.sp,
                                    color = if (isDynamic) Color.White else tokens.inkPrimary,
                                    fontFeatureSettings = "tnum"
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        com.example.ludo.ArenaRuleset.entries.forEach { rMode ->
                            val selected = lobbyState.ruleset == rMode
                            val modeIsDynamic = rMode == com.example.ludo.ArenaRuleset.DYNAMIC_ARENA
                            Surface(
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    onSelectRuleset(rMode)
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = when {
                                    selected && modeIsDynamic -> tokens.nothingRed
                                    selected -> tokens.inkPrimary
                                    else -> tokens.surfaceCard
                                },
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = when {
                                        selected && modeIsDynamic -> tokens.nothingRed
                                        selected -> tokens.inkPrimary
                                        else -> tokens.hairline
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("snakes_ruleset_${rMode.wire.lowercase()}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = rMode.label.uppercase(),
                                        style = androidx.compose.ui.text.TextStyle(
                                            fontFamily = GeistMonoFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 0.5.sp,
                                            color = if (selected) {
                                                if (modeIsDynamic) Color.White else tokens.surfaceCard
                                            } else tokens.inkPrimary,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        maxLines = 1
                                    )
                                    Text(
                                        text = if (modeIsDynamic) "Start R1 • Cards • Bump" else "Need 1 • Pure 18-die",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) {
                                            (if (modeIsDynamic) Color.White else tokens.surfaceCard).copy(alpha = 0.85f)
                                        } else tokens.inkSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SnakesMode.entries.forEach { mode ->
                            val selected = lobbyState.selectedMode == mode
                            Surface(
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    onSelectMode(mode)
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) colors.primary.copy(alpha = 0.16f) else colors.surfaceElevated,
                                border = BorderStroke(
                                    width = if (selected) 1.6.dp else 1.dp,
                                    color = if (selected) colors.primary else colors.hairline.copy(alpha = 0.7f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("snakes_mode_${mode.wire.lowercase()}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = if (mode == SnakesMode.CLASSIC) "🏛️ Classic" else "⚡ Rival Chaos",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                                        color = if (selected) colors.primary else colors.textPrimary
                                    )
                                    Text(
                                        text = mode.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Board Variant Selector: Classic 100 | Fast 64 | Shields & Boosts
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "BOARD VARIANT",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.textSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            com.example.ludo.SnakesGameMode.entries.forEach { gMode ->
                                val selected = lobbyState.selectedGameMode == gMode
                                Surface(
                                    onClick = {
                                        FeedbackManager.playUiTap()
                                        onSelectGameMode(gMode)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) colors.primaryContainer else colors.surfaceElevated,
                                    border = BorderStroke(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) colors.primary else colors.hairline.copy(alpha = 0.7f)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("snakes_gamemode_${gMode.wire.lowercase()}")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    ) {
                                        Text(
                                            text = gMode.shortLabel,
                                            style = MaterialTheme.typography.labelSmall.withTabularDigits().copy(
                                                fontFamily = GeistMonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = if (selected) colors.primary else colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            text = lobbyState.selectedGameMode.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }

                    // Player Count Row (2–6 Players)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Groups,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Players (Up to 6P)",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(2, 3, 4, 5, 6).forEach { count ->
                                val selected = lobbyState.selectedMaxPlayers == count
                                Surface(
                                    onClick = {
                                        FeedbackManager.playUiTap()
                                        onSelectMaxPlayers(count)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) colors.primary else colors.surfaceElevated,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("snakes_players_$count")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "${count}P",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                                            color = if (selected) colors.onPrimary else colors.textPrimary,
                                            maxLines = 1
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(if (count >= 5) 2.dp else 3.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            repeat(count) { idx ->
                                                Box(
                                                    modifier = Modifier
                                                        .size(if (count >= 5) 5.5.dp else 6.5.dp)
                                                        .clip(CircleShape)
                                                        .background(SnakesSeat.fromIndex(idx).accentColor)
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

            // 2. Three Curated Board Themes
            MorganTonalCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Board Theme & Layout",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = morganDisplayFont(),
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.textPrimary
                    )
                    SnakesBoardTheme.entries.forEach { theme ->
                        val selected = lobbyState.selectedTheme == theme
                        Surface(
                            onClick = {
                                FeedbackManager.playUiTap()
                                SnakesBoardThemePrefs.selectTheme(context, theme)
                                onSelectTheme(theme)
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) colors.surfaceElevated else colors.surface,
                            border = BorderStroke(
                                width = if (selected) 1.6.dp else 1.dp,
                                color = if (selected) theme.swatchAccent else colors.hairline.copy(alpha = 0.65f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("snakes_theme_${theme.wire.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Mini 2x2 checkerboard preview swatch
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(theme.swatchPrimary)
                                        .border(
                                            width = 1.6.dp,
                                            color = if (theme == SnakesBoardTheme.CLASSIC_MINT) {
                                                Color(0xFF1A2126)
                                            } else {
                                                theme.swatchAccent
                                            },
                                            shape = RoundedCornerShape(10.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                            Box(modifier = Modifier.weight(1f).fillMaxHeight().background(theme.swatchSecondary))
                                            Box(modifier = Modifier.weight(1f).fillMaxHeight().background(theme.swatchPrimary))
                                        }
                                        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                            Box(modifier = Modifier.weight(1f).fillMaxHeight().background(theme.swatchPrimary))
                                            Box(modifier = Modifier.weight(1f).fillMaxHeight().background(theme.swatchSecondary))
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(theme.swatchAccent)
                                            .border(1.dp, Color(0x991A2126), CircleShape)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = theme.label,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = theme.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                }
                                if (selected) {
                                    Surface(
                                        shape = CircleShape,
                                        color = theme.swatchAccent.copy(alpha = 0.2f)
                                    ) {
                                        Text(
                                            text = "ACTIVE",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 10.sp
                                            ),
                                            color = theme.swatchAccent,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Action Buttons: Create Online Room + Instant 1-Tap Solo vs Bot
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GradientActionButton(
                    text = if (lobbyState.isBusy) "Creating…" else "Create Room",
                    enabled = !lobbyState.isBusy,
                    onClick = onCreateRoom,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("snakes_create_room_button")
                )
                Surface(
                    onClick = {
                        FeedbackManager.playUiTap()
                        onStartSoloVsBot()
                    },
                    shape = RoundedCornerShape(26.dp),
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.3.dp, colors.secondary.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("snakes_solo_bot_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SmartToy,
                            contentDescription = null,
                            tint = colors.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Solo vs Bot",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.textPrimary
                        )
                    }
                }
            }

            // 3b. Offline Local Pass & Play (2–6 friends on one phone)
            Surface(
                onClick = {
                    FeedbackManager.playUiTap()
                    onStartLocalPassAndPlay()
                },
                shape = RoundedCornerShape(26.dp),
                color = colors.primaryContainer.copy(alpha = 0.65f),
                border = BorderStroke(1.2.dp, colors.primary.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("snakes_local_pass_play_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Pass & Play Offline (${lobbyState.selectedMaxPlayers}P · Same Phone)",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = colors.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 4. Join by Code Card
            MorganTonalCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Join Friend's Room",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = morganDisplayFont(),
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.textPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = lobbyState.joinCodeInput,
                            onValueChange = onJoinCodeChanged,
                            placeholder = { Text("4-digit code (e.g. 4829)") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            textStyle = MaterialTheme.typography.titleMedium.withTabularDigits().copy(
                                fontFamily = GeistMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 6.sp
                            ),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Go
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = { if (lobbyState.joinCodeInput.length == 4) onJoinRoom() }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.primary,
                                unfocusedBorderColor = colors.hairline.copy(alpha = 0.75f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("snakes_join_code_input")
                        )
                        MorganPillButton(
                            text = "Join",
                            enabled = !lobbyState.isBusy && lobbyState.joinCodeInput.length == 4,
                            onClick = onJoinRoom,
                            height = 52.dp,
                            modifier = Modifier.testTag("snakes_join_room_button")
                        )
                    }
                }
            }
        }
    }

    // Invite Friend Modal Sheet
    if (showInviteSheet && activeRoom != null) {
        ModalBottomSheet(
            onDismissRequest = { showInviteSheet = false },
            containerColor = colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Invite to Snakes #${activeRoom.meta.roomCode}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = morganDisplayFont(),
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary
                )
                if (availableChats.isEmpty()) {
                    Text(
                        text = "Start a chat with a friend first, or share room code #${activeRoom.meta.roomCode}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(
                            items = availableChats.take(20),
                            key = { it.id },
                            contentType = { "snakes_invite_chat" }
                        ) { chat ->
                            val title = chat.displayTitle(currentUserId)
                            Surface(
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    onSendInviteToChat(chat.id, activeRoom.meta.roomCode)
                                    showInviteSheet = false
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = colors.surfaceElevated,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    MorganSquircleAvatar(
                                        name = title,
                                        photoUrl = chat.displayPhotoUrl(currentUserId),
                                        size = 36.dp
                                    )
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textPrimary,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "Send invite",
                                        tint = colors.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
