package com.example.ludo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.ChatRoom
import com.example.data.FeedbackManager
import com.example.data.FirebaseProvider
import com.example.data.UserProfile
import com.example.ui.components.CopyableErrorBanner
import com.example.ui.components.GradientActionButton
import com.example.ui.components.ScallopedStickerBadge
import com.example.ui.components.UserAvatar
import com.example.ui.theme.CandyOrange
import com.example.ui.theme.MorganThemeDefaults

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LudoLobbyScreen(
    currentUser: UserProfile?,
    currentUserId: String,
    lobbyState: LudoLobbyUiState,
    boardState: LudoBoardUiState,
    availableChats: List<ChatRoom>,
    onBack: () -> Unit,
    onSelectMaxPlayers: (Int) -> Unit,
    onSelectGameMode: (LudoGameMode) -> Unit = {},
    onToggleCustomDiceForAll: (Boolean) -> Unit,
    onJoinCodeChanged: (String) -> Unit,
    onCreateRoom: () -> Unit,
    onJoinRoom: () -> Unit,
    onStartMatch: () -> Unit,
    onLeaveRoom: () -> Unit,
    onSendInviteToChat: (chatId: String, roomCode: String) -> Unit,
    onCopyCodeFeedback: () -> Unit,
    onOpenSoloTestSetup: () -> Unit = {},
    onRetryRoom: () -> Unit = {},
    onBackToLobby: () -> Unit = onLeaveRoom,
    onDismissDebugBanner: () -> Unit = {},
    topChampions: List<LudoChampionEntry> = emptyList(),
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val selectedBoardTheme by LudoBoardThemePrefs.selectedTheme.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    var showInviteSheet by remember { mutableStateOf(false) }

    val authUid = FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid?.takeIf { it.isNotBlank() }
    val effectiveUid = authUid ?: currentUserId
    val activeMeta = boardState.meta
    val hasRoomError = boardState.activeRoomCode != null && boardState.roomMissingConfirmed
    val isLoadingActiveRoom = boardState.activeRoomCode != null && boardState.isLoadingRoom && activeMeta == null && !hasRoomError
    val isInWaitingRoom = boardState.activeRoomCode != null && activeMeta != null && !hasRoomError

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("ludo_lobby_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.chats_back_desc),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            LudoTopBarEmblem(hasActiveRoom = isInWaitingRoom, size = 24.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.ludo_lobby_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.ludo_lobby_subtitle),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter
        ) {
            val isWideLobby = maxWidth >= 720.dp && !isInWaitingRoom && !hasRoomError && !isLoadingActiveRoom
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = if (isWideLobby) 920.dp else 560.dp)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (boardState.debugBanner != null) {
                    CopyableErrorBanner(
                        message = boardState.debugBanner,
                        title = "Ludo RTDB Sync Warning",
                        onDismiss = onDismissDebugBanner,
                        modifier = Modifier.testTag("ludo_lobby_debug_banner")
                    )
                }

                if (hasRoomError) {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(38.dp)
                            )
                            Text(
                                text = boardState.roomError.orEmpty(),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.testTag("ludo_lobby_room_error_text")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onBackToLobby,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("ludo_lobby_error_back_button")
                                ) {
                                    Text("Back to Lobby")
                                }
                                Button(
                                    onClick = onRetryRoom,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("ludo_lobby_error_retry_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry")
                                }
                            }
                        }
                    }
                } else if (isLoadingActiveRoom) {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .size(38.dp)
                                    .testTag("ludo_lobby_loading_spinner")
                            )
                            Text(
                                text = "Connecting to room ${boardState.activeRoomCode.orEmpty()}…",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else if (!isInWaitingRoom) {
                    // --- LOBBY ENTRY: CREATE ROOM OR JOIN ROOM ---
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        ScallopedStickerBadge(
                            label = stringResource(R.string.ludo_live_badge),
                            compact = false,
                            tiltDegrees = -2f
                        )
                    }

                    if (lobbyState.errorMessage != null) {
                        CopyableErrorBanner(
                            message = lobbyState.errorMessage,
                            title = "Ludo Connection Error"
                        )
                    }

                    // Top Ludo Champions Leaderboard Strip
                    LudoTopChampionsStrip(
                        champions = topChampions,
                        accentColor = selectedBoardTheme.accentGold
                    )

                    // Selectable 3-Board Theme Mini-Preview Strip (Royal Classic, Obsidian Neon, Emerald Parlor)
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Palette,
                                    contentDescription = null,
                                    tint = selectedBoardTheme.accentGold,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Board Style",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Switch anytime mid-match from the top bar",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            LudoBoardThemeSelectorRow(
                                selectedTheme = selectedBoardTheme,
                                onSelectTheme = { picked ->
                                    FeedbackManager.playUiTap()
                                    LudoBoardThemePrefs.setTheme(picked)
                                }
                            )
                        }
                    }

                    // Instant Solo / Sandbox Ludo Card (Zero Network / No Friends Needed)
                    Surface(
                        onClick = onOpenSoloTestSetup,
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.2.dp, chatColors.displayAccent.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ludo_solo_test_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = chatColors.displayAccent.copy(alpha = 0.16f),
                                modifier = Modifier.size(46.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.SmartToy,
                                        contentDescription = null,
                                        tint = chatColors.displayAccent,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.ludo_solo_card_title),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.ludo_solo_card_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = chatColors.displayAccent
                            ) {
                                Text(
                                    text = "PLAY",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = if (chatColors.isNoirDark) Color(0xFF0B0B0E) else Color.White,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    val createRoomCard: @Composable (Modifier) -> Unit = { cardMod ->
                        // Create Room Card
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = cardMod
                        ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SportsEsports,
                                contentDescription = null,
                                tint = chatColors.displayAccent
                            )
                            Text(
                                text = stringResource(R.string.ludo_create_room_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Text(
                            text = stringResource(R.string.ludo_select_players_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            listOf(2, 3, 4).forEach { count ->
                                val selected = lobbyState.selectedMaxPlayers == count
                                val seatDots = LudoEngine.seatOrderForMaxPlayers(count)
                                Surface(
                                    onClick = { onSelectMaxPlayers(count) },
                                    shape = RoundedCornerShape(18.dp),
                                    color = when {
                                        selected && chatColors.isNoirDark -> Color.White
                                        selected && !chatColors.isNoirDark -> CandyOrange
                                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ludo_max_players_${count}p")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "${count}P",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                            color = when {
                                                selected && chatColors.isNoirDark -> Color(0xFF0B0B0E)
                                                selected && !chatColors.isNoirDark -> Color.White
                                                else -> MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            seatDots.forEach { seatIdx ->
                                                Box(
                                                    modifier = Modifier
                                                        .size(9.dp)
                                                        .clip(CircleShape)
                                                        .background(LudoSeat.fromIndex(seatIdx).color)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 2-Pill Game Mode Selector: Classic (Smart Dice) vs Quick Ludo (1 token out, 2 to win)
                        Text(
                            text = stringResource(R.string.ludo_select_mode_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            listOf(
                                Triple(
                                    LudoGameMode.CLASSIC,
                                    stringResource(R.string.ludo_mode_classic_title),
                                    stringResource(R.string.ludo_mode_classic_sub)
                                ),
                                Triple(
                                    LudoGameMode.QUICK,
                                    stringResource(R.string.ludo_mode_quick_title),
                                    stringResource(R.string.ludo_mode_quick_sub)
                                )
                            ).forEach { (mode, title, subtitle) ->
                                val selected = lobbyState.selectedMode == mode
                                Surface(
                                    onClick = { onSelectGameMode(mode) },
                                    shape = RoundedCornerShape(18.dp),
                                    color = when {
                                        selected && chatColors.isNoirDark -> Color.White
                                        selected && !chatColors.isNoirDark -> CandyOrange
                                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ludo_mode_${mode.wire}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 11.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                            color = when {
                                                selected && chatColors.isNoirDark -> Color(0xFF0B0B0E)
                                                selected && !chatColors.isNoirDark -> Color.White
                                                else -> MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = when {
                                                selected && chatColors.isNoirDark -> Color(0xFF2A2A34)
                                                selected && !chatColors.isNoirDark -> Color.White.copy(alpha = 0.9f)
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        // Optional Party Mode: Custom Dice Mode for Everyone (OFF by default)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleCustomDiceForAll(!lobbyState.allowCustomDiceForAll) }
                                .testTag("ludo_party_custom_dice_row")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.ludo_party_custom_dice_title),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.ludo_party_custom_dice_sub),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = lobbyState.allowCustomDiceForAll,
                                    onCheckedChange = onToggleCustomDiceForAll,
                                    modifier = Modifier.testTag("ludo_party_custom_dice_switch")
                                )
                            }
                        }

                        GradientActionButton(
                            text = stringResource(R.string.ludo_create_room_cta),
                            icon = Icons.Rounded.PlayArrow,
                            isLoading = lobbyState.isBusy,
                            enabled = !lobbyState.isBusy,
                            onClick = onCreateRoom,
                            modifier = Modifier.testTag("ludo_create_room_button")
                        )
                    }
                        }
                    }

                    val joinRoomCard: @Composable (Modifier) -> Unit = { cardMod ->
                        // Join Room Card
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = cardMod
                        ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Groups,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = stringResource(R.string.ludo_join_room_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        OutlinedTextField(
                            value = lobbyState.joinCodeInput,
                            onValueChange = onJoinCodeChanged,
                            label = { Text(stringResource(R.string.ludo_room_code_label)) },
                            placeholder = { Text("e.g. K7M9QP") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 4.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                                imeAction = ImeAction.Go
                            ),
                            keyboardActions = KeyboardActions(onGo = { onJoinRoom() }),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ludo_join_code_input")
                        )

                        OutlinedButton(
                            onClick = onJoinRoom,
                            enabled = !lobbyState.isBusy && LudoEngine.isValidRoomCode(lobbyState.joinCodeInput),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("ludo_join_room_button")
                        ) {
                            Text(
                                text = stringResource(R.string.ludo_join_room_cta),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                        }
                    }

                    if (isWideLobby) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            createRoomCard(Modifier.weight(1.1f))
                            joinRoomCard(Modifier.weight(0.9f))
                        }
                    } else {
                        createRoomCard(Modifier.fillMaxWidth())
                        joinRoomCard(Modifier.fillMaxWidth())
                    }
                } else {
                // --- LIVE WAITING ROOM ---
                val roomCode = activeMeta.roomCode
                val isHost = activeMeta.hostUid == effectiveUid || activeMeta.hostUid == currentUserId
                val onlineCount = boardState.players.values.count { it.online }
                val seatSlots = LudoEngine.seatOrderForMaxPlayers(activeMeta.maxPlayers)

                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.ludo_waiting_room_code_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, chatColors.displayAccent.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = roomCode,
                                style = MaterialTheme.typography.headlineLarge.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 6.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp)
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val isQuick = activeMeta.mode == LudoGameMode.QUICK
                            Surface(
                                shape = CircleShape,
                                color = if (isQuick) CandyOrange.copy(alpha = 0.18f) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                border = BorderStroke(
                                    1.dp,
                                    if (isQuick) CandyOrange.copy(alpha = 0.75f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                )
                            ) {
                                Text(
                                    text = if (isQuick) {
                                        stringResource(R.string.ludo_mode_quick_badge)
                                    } else {
                                        stringResource(R.string.ludo_mode_classic_badge)
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = if (isQuick) CandyOrange else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }

                            if (activeMeta.allowCustomDiceForAll) {
                                Surface(
                                    shape = CircleShape,
                                    color = chatColors.displayAccent.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, chatColors.displayAccent.copy(alpha = 0.55f))
                                ) {
                                    Text(
                                        text = stringResource(R.string.ludo_party_custom_dice_badge),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                        color = chatColors.displayAccent,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(roomCode))
                                    onCopyCodeFeedback()
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("ludo_copy_code_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.ludo_copy_code))
                            }

                            OutlinedButton(
                                onClick = { showInviteSheet = true },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1.35f)
                                    .height(48.dp)
                                    .testTag("ludo_share_chat_invite_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.ludo_send_invite_chat),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Live Player Seats Card
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.ludo_players_heading),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${boardState.players.size}/${activeMeta.maxPlayers}",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = chatColors.displayAccent
                            )
                        }

                        seatSlots.forEach { seatIdx ->
                            val seat = LudoSeat.fromIndex(seatIdx)
                            val occupant = boardState.playerBySeat(seatIdx)
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (occupant != null) seat.color.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(seat.color)
                                    )
                                    if (occupant != null) {
                                        UserAvatar(
                                            name = occupant.displayName.ifBlank { occupant.username },
                                            photoUrl = occupant.photoUrl,
                                            size = 36.dp
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = occupant.displayName.ifBlank { occupant.handle },
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (occupant.uid == activeMeta.hostUid) {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = seat.color.copy(alpha = 0.2f)
                                                    ) {
                                                        Text(
                                                            text = "HOST",
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                                            color = seat.color,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = "${seat.label} • ${occupant.handle}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        // Live green online dot
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(if (occupant.online) LudoSeat.GREEN.color else Color.Gray)
                                        )
                                    } else {
                                        Text(
                                            text = "${seat.label} — Waiting for player…",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (isHost) {
                    GradientActionButton(
                        text = if (onlineCount >= 2) {
                            stringResource(R.string.ludo_start_match_cta)
                        } else {
                            stringResource(R.string.ludo_waiting_for_players_cta)
                        },
                        icon = Icons.Rounded.PlayArrow,
                        enabled = onlineCount >= 2,
                        onClick = onStartMatch,
                        modifier = Modifier.testTag("ludo_start_match_button")
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.ludo_waiting_host_start),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                OutlinedButton(
                    onClick = onLeaveRoom,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("ludo_leave_waiting_room_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.ludo_leave_room))
                }
            }
            }
        }
    }

    // Bottom sheet picker to post "🎲 Join my Ludo Room: [CODE]" to any existing DM or Group chat
    if (showInviteSheet && activeMeta != null) {
        ModalBottomSheet(
            onDismissRequest = { showInviteSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.ludo_pick_chat_invite_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = LudoInviteCodec.formatInviteMessage(activeMeta.roomCode),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                if (availableChats.isEmpty()) {
                    Text(
                        text = stringResource(R.string.ludo_no_chats_to_invite),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(280.dp)
                    ) {
                        items(availableChats, key = { it.id }) { room ->
                            val title = room.displayTitle(currentUserId)
                            val avatar = room.displayPhotoUrl(currentUserId)
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showInviteSheet = false
                                        onSendInviteToChat(room.id, activeMeta.roomCode)
                                    }
                                    .testTag("ludo_invite_chat_row_${room.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    UserAvatar(
                                        name = title,
                                        photoUrl = avatar,
                                        size = 40.dp,
                                        isGroup = room.isGroup
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (room.isGroup) "Group chat" else "Direct message",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "Send invite",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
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
private fun LudoTopChampionsStrip(
    champions: List<LudoChampionEntry>,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ludo_top_champions_strip")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.EmojiEvents,
                    contentDescription = null,
                    tint = Color(0xFFFFD54F),
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Top Champions",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "ALL-TIME WINS",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    ),
                    color = accentColor
                )
            }

            if (champions.isEmpty()) {
                Text(
                    text = "Win a live Ludo match to claim the #1 Champion crown!",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    champions.take(3).forEachIndexed { idx, entry ->
                        val medalBadge = when (idx) {
                            0 -> "👑 #1"
                            1 -> "🥈 #2"
                            else -> "🥉 #3"
                        }
                        val rankAccent = when (idx) {
                            0 -> Color(0xFFFFD54F)
                            1 -> Color(0xFFCBD5E1)
                            else -> Color(0xFFFDBA74)
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (idx == 0) {
                                Color(0xFFFFD54F).copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            border = BorderStroke(
                                width = if (idx == 0) 1.4.dp else 1.dp,
                                color = rankAccent.copy(alpha = if (idx == 0) 0.85f else 0.45f)
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = medalBadge,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black),
                                    color = rankAccent
                                )
                                UserAvatar(
                                    name = entry.label,
                                    photoUrl = entry.photoUrl,
                                    size = if (idx == 0) 36.dp else 30.dp
                                )
                                Text(
                                    text = entry.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "${entry.ludoWins} ${if (entry.ludoWins == 1) "win" else "wins"}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = rankAccent
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

