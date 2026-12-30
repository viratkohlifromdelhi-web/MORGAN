package com.example.ludo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import com.example.ui.theme.morganHorizon
import com.example.ui.theme.morganArrival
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
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.SportsEsports
import com.example.ui.components.NothingMatrixLoader
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.rounded.LibraryMusic
import com.example.R
import com.example.data.ChatRoom
import com.example.data.DjSourceType
import com.example.data.FeedbackManager
import com.example.data.FirebaseProvider
import com.example.data.UserProfile
import com.example.ui.components.CopyableErrorBanner
import com.example.ui.components.GradientActionButton
import com.example.ui.components.MorganPillButton
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.components.MorganTonalCard
import com.example.ui.components.RoomDjPalette
import com.example.ui.components.RoomDjSheet
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.MorganHeaderIconButton
import com.example.ui.theme.MorganRadii
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.safeCutoutTopPadding
import com.example.ui.theme.withTabularDigits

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
    onSelectRules: (LudoRulesConfig) -> Unit = {},
    onApplyRulesPreset: (LudoRulesPreset) -> Unit = {},
    onUpdateWaitingRoomRules: (LudoRulesConfig) -> Unit = {},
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
    selectedGameHub: Int = 0,
    onSelectGameHub: (Int) -> Unit = {},
    snakesLobbyState: com.example.snakes.SnakesLobbyUiState = com.example.snakes.SnakesLobbyUiState(),
    snakesUiState: com.example.snakes.SnakesUiState = com.example.snakes.SnakesUiState(),
    onSnakesSelectMaxPlayers: (Int) -> Unit = {},
    onSnakesSelectMode: (com.example.snakes.SnakesMode) -> Unit = {},
    onSnakesSelectGameMode: (SnakesGameMode) -> Unit = {},
    onSnakesSelectRuleset: (com.example.ludo.ArenaRuleset) -> Unit = {},
    onSnakesSelectTheme: (com.example.snakes.SnakesBoardTheme) -> Unit = {},
    onSnakesJoinCodeChanged: (String) -> Unit = {},
    onSnakesCreateRoom: () -> Unit = {},
    onSnakesJoinRoom: () -> Unit = {},
    onSnakesStartSoloVsBot: () -> Unit = {},
    onSnakesStartLocalPassAndPlay: () -> Unit = {},
    onSnakesStartMatch: () -> Unit = {},
    onSnakesLeaveRoom: () -> Unit = {},
    onSnakesSendInviteToChat: (chatId: String, roomCode: String) -> Unit = { _, _ -> },
    onSnakesSendChatMessage: (text: String, isSticker: Boolean) -> Unit = { _, _ -> },
    ludoWaitingChatMessages: List<LudoChatMessage> = emptyList(),
    onLudoSendWaitingChat: (text: String, stickerId: String) -> Unit = { _, _ -> },
    chessLobbyState: com.example.chess.ChessLobbyUiState = com.example.chess.ChessLobbyUiState(),
    onChessSelectTimeControl: (com.example.chess.ChessTimeControl) -> Unit = {},
    onChessSelectTheme: (com.example.chess.ChessBoardTheme) -> Unit = {},
    onChessSelectPreferredSide: (com.example.chess.ChessPreferredSide) -> Unit = {},
    onChessJoinCodeChanged: (String) -> Unit = {},
    onChessCreateRoom: () -> Unit = {},
    onChessStartLocalPassAndPlay: () -> Unit = {},
    onChessJoinRoom: (String) -> Unit = {},
    onChessDismissError: () -> Unit = {},
    dotsLobbyState: com.example.dots.DotsLobbyUiState = com.example.dots.DotsLobbyUiState(),
    onDotsSelectGridSize: (com.example.dots.DotsGridSize) -> Unit = {},
    onDotsSelectMaxPlayers: (Int) -> Unit = {},
    onDotsSelectTheme: (com.example.dots.DotsBoardTheme) -> Unit = {},
    onDotsJoinCodeChanged: (String) -> Unit = {},
    onDotsCreateRoom: () -> Unit = {},
    onDotsStartLocalPassAndPlay: () -> Unit = {},
    onDotsJoinRoom: (String) -> Unit = {},
    onDotsDismissError: () -> Unit = {},
    strikePitchLobbyState: com.example.strikepitch.StrikePitchLobbyUiState = com.example.strikepitch.StrikePitchLobbyUiState(),
    onStrikePitchJoinCodeChanged: (String) -> Unit = {},
    onStrikePitchCreateRoom: (
        stadium: com.example.strikepitch.StrikePitchStadium,
        matchFormat: com.example.strikepitch.StrikePitchMatchFormat,
        p1Club: com.example.strikepitch.StrikePitchClub,
        p2Club: com.example.strikepitch.StrikePitchClub,
        p1Kit: com.example.strikepitch.StrikePitchKitStyle,
        p2Kit: com.example.strikepitch.StrikePitchKitStyle,
        powerUps: Boolean
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onStrikePitchJoinRoom: (
        String,
        com.example.strikepitch.StrikePitchClub,
        com.example.strikepitch.StrikePitchKitStyle
    ) -> Unit = { _, _, _ -> },
    onStrikePitchDismissError: () -> Unit = {},
    onLaunchStrikePitch: (com.example.strikepitch.StrikePitchLaunchConfig) -> Unit = {},
    tttLobbyState: com.example.tictactoe.TicTacToeLobbyUiState = com.example.tictactoe.TicTacToeLobbyUiState(),
    onTttSelectBoardSize: (com.example.tictactoe.TicTacToeBoardSize) -> Unit = {},
    onTttSelectWinLength: (Int) -> Unit = {},
    onTttSelectSeriesLength: (com.example.tictactoe.TicTacToeSeriesLength) -> Unit = {},
    onTttSelectFirstTurnMode: (com.example.tictactoe.TicTacToeFirstTurnMode) -> Unit = {},
    onTttSelectDifficulty: (com.example.tictactoe.TicTacToeDifficulty) -> Unit = {},
    onTttJoinCodeChanged: (String) -> Unit = {},
    onTttCreateRoom: () -> Unit = {},
    onTttStartSolo: (com.example.tictactoe.TicTacToeDifficulty) -> Unit = {},
    onTttJoinRoom: (String) -> Unit = {},
    onTttDismissError: () -> Unit = {},
    rivalryBadgeText: String? = null,
    onLudoAssignColor: (targetUid: String, targetSeat: Int) -> Unit = { _, _ -> },
    onLudoSwapPlayers: (uidA: String, uidB: String) -> Unit = { _, _ -> },
    onLudoToggleFirstTurnMode: () -> Unit = {},
    onLudoRemovePlayer: (targetUid: String) -> Unit = {},
    onSnakesAssignColor: (targetUid: String, targetColorIndex: Int) -> Unit = { _, _ -> },
    onSnakesMoveSeat: (targetUid: String, targetSeatIndex: Int) -> Unit = { _, _ -> },
    onSnakesSwapPlayers: (uidA: String, uidB: String) -> Unit = { _, _ -> },
    onSnakesToggleFirstTurnMode: () -> Unit = {},
    onSnakesRemovePlayer: (targetUid: String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val selectedBoardTheme by LudoBoardThemePrefs.selectedTheme.collectAsStateWithLifecycle()
    // B-19 deferred: LocalClipboard requires Compose UI 1.8+ (current composeBom = 2024.09.00 is 1.7.x).
    val clipboard = LocalClipboardManager.current
    var showInviteSheet by remember { mutableStateOf(false) }
    var showSnakesInviteSheet by remember { mutableStateOf(false) }
    var editingLudoPlayerUid by remember { mutableStateOf<String?>(null) }
    var editingSnakesPlayerUid by remember { mutableStateOf<String?>(null) }

    val authUid = FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid?.takeIf { it.isNotBlank() }
    val effectiveUid = authUid ?: currentUserId
    val myDisplayName = currentUser?.displayName?.ifBlank { currentUser.username }?.ifBlank { "Player" } ?: "Player"
    val activeMeta = boardState.meta
    val hasRoomError = boardState.activeRoomCode != null && boardState.roomMissingConfirmed
    val isLoadingActiveRoom = boardState.activeRoomCode != null && boardState.isLoadingRoom && activeMeta == null && !hasRoomError
    val isInWaitingRoom = boardState.activeRoomCode != null && activeMeta != null && !hasRoomError
    val activeSnakesRoom = snakesUiState.room
    val isInSnakesWaitingRoom = snakesUiState.activeRoomCode != null &&
        activeSnakesRoom != null &&
        activeSnakesRoom.meta.status == com.example.snakes.SnakesRoomStatus.WAITING

    if (isInWaitingRoom && activeMeta != null) {
        val roomCode = activeMeta.roomCode
        val seatSlots = LudoEngine.seatOrderForMaxPlayers(activeMeta.maxPlayers)
        val activeOrderedLudo = boardState.players.values.filter { !it.isLeft }.sortedBy { it.seat }
        val ludoSeats = activeOrderedLudo.mapIndexed { idx, occ ->
            val seat = LudoSeat.fromIndex(occ.seat)
            com.example.games.WaitingRoomSeat(
                uid = occ.uid,
                displayName = occ.displayName.ifBlank { occ.handle },
                avatarUrl = occ.photoUrl,
                teamColor = seat.color,
                isHost = occ.uid == activeMeta.hostUid,
                badgeText = seat.label,
                seatPositionLabel = "#${idx + 1}",
                colorLabel = seat.label,
                seatIndex = occ.seat
            )
        }
        val seatInitialsMap = remember(activeOrderedLudo) {
            activeOrderedLudo.associate { p ->
                val initial = p.displayName.ifBlank { p.username }
                    .trim().removePrefix("@").firstOrNull()?.uppercaseChar()?.toString() ?: "P"
                p.seat to initial
            }
        }
        val hostPlayer = boardState.players[activeMeta.hostUid]
        val modeLabel = if (activeMeta.mode == LudoGameMode.QUICK) "Quick" else "Classic"
        val waitingMessages = remember(ludoWaitingChatMessages) {
            ludoWaitingChatMessages.map { msg ->
                val resolvedSticker = when {
                    msg.stickerUrl.isNotBlank() -> msg.stickerUrl
                    msg.text.startsWith(com.example.ui.components.KineticStickerPack.STICKER_SCHEME) -> msg.text
                    msg.text.startsWith("http://") || msg.text.startsWith("https://") -> msg.text
                    else -> ""
                }
                com.example.games.WaitingRoomChatMessage(
                    id = msg.id,
                    senderUid = msg.senderUid,
                    senderName = msg.senderName,
                    text = if (resolvedSticker.isNotBlank()) "" else msg.text,
                    stickerId = resolvedSticker,
                    isSystem = msg.senderUid == "system" || msg.type == "system",
                    timestamp = msg.ts
                )
            }
        }
        com.example.games.GameWaitingRoomView(
            gameTitle = "🎲 Ludo Waiting Room",
            configPill = "$modeLabel • ${activeMeta.maxPlayers}P",
            houseRuleBadges = activeMeta.effectiveRules.summaryBadges(),
            roomCode = roomCode,
            voiceChannelId = com.example.data.VoiceCallManager.ludoChannelId(roomCode),
            currentUserId = effectiveUid,
            currentUserName = myDisplayName,
            hostUid = activeMeta.hostUid,
            hostName = hostPlayer?.displayName?.ifBlank { hostPlayer.handle } ?: "Host",
            maxPlayers = activeMeta.maxPlayers,
            seats = ludoSeats,
            messages = waitingMessages,
            autoStartsOnFull = false,
            onBack = onBack,
            onInviteFriends = { showInviteSheet = true },
            onSendMessage = onLudoSendWaitingChat,
            onStartMatch = onStartMatch,
            onLeaveRoom = onLeaveRoom,
            onCopyCodeFeedback = onCopyCodeFeedback,
            rivalryBadgeText = rivalryBadgeText,
            enableInteractiveRoster = true,
            swapHintHost = "Tap player to assign color · ⇄ swaps",
            swapHintGuest = "Host assigns colors & corners",
            lastSeatChange = activeMeta.lastSeatChange,
            firstTurnMode = activeMeta.firstTurnModeEnum,
            onToggleFirstTurnMode = onLudoToggleFirstTurnMode,
            onTapPlayerSeat = { editingLudoPlayerUid = it.uid },
            onSwapPlayers = onLudoSwapPlayers,
            onRemovePlayer = onLudoRemovePlayer,
            rosterPreviewContent = {
                com.example.games.LudoMiniCornerPreview(
                    maxPlayers = activeMeta.maxPlayers,
                    seatInitials = seatInitialsMap,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            modifier = modifier
        )

        val ludoEditingTarget = editingLudoPlayerUid?.let { uid ->
            boardState.players[uid]?.takeIf { !it.isLeft }
        }
        if (ludoEditingTarget != null && effectiveUid == activeMeta.hostUid && activeMeta.status == LudoRoomStatus.WAITING) {
            val currentSeatEnum = LudoSeat.fromIndex(ludoEditingTarget.seat)
            val colorOptions = seatSlots.map { slotIdx ->
                val seatEnum = LudoSeat.fromIndex(slotIdx)
                val occupant = activeOrderedLudo.firstOrNull { it.seat == slotIdx }
                com.example.games.ColorSwatchOption(
                    colorIndex = slotIdx,
                    label = seatEnum.label,
                    color = seatEnum.color,
                    occupantUid = occupant?.uid,
                    occupantName = occupant?.displayName?.ifBlank { occupant.handle },
                    isCurrent = ludoEditingTarget.seat == slotIdx
                )
            }
            com.example.games.PlayerColorSeatSheet(
                targetUid = ludoEditingTarget.uid,
                targetName = ludoEditingTarget.displayName.ifBlank { ludoEditingTarget.handle },
                targetAvatarUrl = ludoEditingTarget.photoUrl,
                currentColorLabel = currentSeatEnum.label,
                currentColor = currentSeatEnum.color,
                currentSeatLabel = "Corner #${seatSlots.indexOf(ludoEditingTarget.seat).coerceAtLeast(0) + 1}",
                colorOptions = colorOptions,
                showSeparateSeatRow = false,
                helperNote = "In Ludo, each color is paired with its board corner & home lane.",
                onSelectColor = { newSeat -> onLudoAssignColor(ludoEditingTarget.uid, newSeat) },
                onDismiss = { editingLudoPlayerUid = null }
            )
        }
        LaunchedEffect(ludoEditingTarget?.uid, effectiveUid, activeMeta.hostUid, activeMeta.status) {
            if (editingLudoPlayerUid != null &&
                (ludoEditingTarget == null || effectiveUid != activeMeta.hostUid || activeMeta.status != LudoRoomStatus.WAITING)
            ) {
                editingLudoPlayerUid = null
            }
        }
    } else if (isInSnakesWaitingRoom && activeSnakesRoom != null) {
        val meta = activeSnakesRoom.meta
        val activeOrderedSnakes = activeSnakesRoom.activePlayers
        val snakesSeats = activeOrderedSnakes.mapIndexed { idx, p ->
            com.example.games.WaitingRoomSeat(
                uid = p.uid,
                displayName = p.bestName,
                avatarUrl = p.photoUrl,
                teamColor = p.colorEnum.accentColor,
                isHost = p.uid == meta.hostUid,
                badgeText = p.colorEnum.label,
                seatPositionLabel = "#${p.seat + 1}",
                colorLabel = p.colorEnum.label,
                seatIndex = p.seat
            )
        }
        val hostPlayer = activeSnakesRoom.players[meta.hostUid]
        val waitingMessages = remember(activeSnakesRoom.chatMessages) {
            activeSnakesRoom.chatMessages.map { msg ->
                com.example.games.WaitingRoomChatMessage(
                    id = msg.id,
                    senderUid = msg.senderUid,
                    senderName = msg.senderName,
                    text = if (msg.isSticker) "" else msg.text,
                    stickerId = if (msg.isSticker) msg.text else "",
                    isSystem = msg.senderUid == "system",
                    timestamp = msg.timestamp
                )
            }
        }
        com.example.games.GameWaitingRoomView(
            gameTitle = "🐍 Snakes & Ladders",
            configPill = "${meta.ruleset.shortLabel} • ${meta.mode.label} • ${meta.boardTheme.label}",
            houseRuleBadges = meta.gameMode.summaryBadges(),
            roomCode = meta.roomCode,
            voiceChannelId = com.example.data.VoiceCallManager.sanitizeChannelId("snakes_${meta.roomCode}"),
            currentUserId = effectiveUid,
            currentUserName = myDisplayName,
            hostUid = meta.hostUid,
            hostName = hostPlayer?.bestName ?: "Host",
            maxPlayers = meta.maxPlayers,
            seats = snakesSeats,
            messages = waitingMessages,
            autoStartsOnFull = false,
            onBack = onBack,
            onInviteFriends = { showSnakesInviteSheet = true },
            onSendMessage = { text, stickerId ->
                if (stickerId.isNotBlank()) {
                    onSnakesSendChatMessage(stickerId, true)
                } else if (text.isNotBlank()) {
                    onSnakesSendChatMessage(text, false)
                }
            },
            onStartMatch = onSnakesStartMatch,
            onLeaveRoom = onSnakesLeaveRoom,
            onCopyCodeFeedback = onCopyCodeFeedback,
            enableInteractiveRoster = true,
            swapHintHost = "Tap player for color/turn · ⇄ swaps",
            swapHintGuest = "Host assigns colors & turn order",
            lastSeatChange = meta.lastSeatChange,
            firstTurnMode = meta.firstTurnModeEnum,
            onToggleFirstTurnMode = onSnakesToggleFirstTurnMode,
            onTapPlayerSeat = { editingSnakesPlayerUid = it.uid },
            onSwapPlayers = onSnakesSwapPlayers,
            onRemovePlayer = onSnakesRemovePlayer,
            modifier = modifier
        )

        val snakesEditingTarget = editingSnakesPlayerUid?.let { uid ->
            activeSnakesRoom.players[uid]?.takeIf { !it.isLeft }
        }
        if (snakesEditingTarget != null && effectiveUid == meta.hostUid && meta.status == com.example.snakes.SnakesRoomStatus.WAITING) {
            val colorOptions = com.example.snakes.SnakesSeat.entries.map { sColor ->
                val occupant = activeOrderedSnakes.firstOrNull { it.colorIndex == sColor.index }
                com.example.games.ColorSwatchOption(
                    colorIndex = sColor.index,
                    label = sColor.label,
                    color = sColor.accentColor,
                    occupantUid = occupant?.uid,
                    occupantName = occupant?.bestName,
                    isCurrent = snakesEditingTarget.colorIndex == sColor.index
                )
            }
            val seatOptions = (0 until meta.maxPlayers.coerceIn(2, 6)).map { sIdx ->
                val occupant = activeOrderedSnakes.firstOrNull { it.seat == sIdx }
                com.example.games.SeatPositionOption(
                    seatIndex = sIdx,
                    label = "#${sIdx + 1}",
                    occupantUid = occupant?.uid,
                    occupantName = occupant?.bestName,
                    isCurrent = snakesEditingTarget.seat == sIdx
                )
            }
            com.example.games.PlayerColorSeatSheet(
                targetUid = snakesEditingTarget.uid,
                targetName = snakesEditingTarget.bestName,
                targetAvatarUrl = snakesEditingTarget.photoUrl,
                currentColorLabel = snakesEditingTarget.colorEnum.label,
                currentColor = snakesEditingTarget.colorEnum.accentColor,
                currentSeatLabel = "Turn #${snakesEditingTarget.seat + 1}",
                colorOptions = colorOptions,
                seatOptions = seatOptions,
                showSeparateSeatRow = true,
                helperNote = "Pawn color and turn order position can be adjusted independently.",
                onSelectColor = { newColorIdx -> onSnakesAssignColor(snakesEditingTarget.uid, newColorIdx) },
                onSelectSeat = { newSeatIdx -> onSnakesMoveSeat(snakesEditingTarget.uid, newSeatIdx) },
                onDismiss = { editingSnakesPlayerUid = null }
            )
        }
        LaunchedEffect(snakesEditingTarget?.uid, effectiveUid, meta.hostUid, meta.status) {
            if (editingSnakesPlayerUid != null &&
                (snakesEditingTarget == null || effectiveUid != meta.hostUid || meta.status != com.example.snakes.SnakesRoomStatus.WAITING)
            ) {
                editingSnakesPlayerUid = null
            }
        }
    } else {

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas).morganHorizon(colors)
            .safeCutoutTopPadding(extraTop = 10.dp)
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Editorial Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MorganHeaderIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.chats_back_desc),
                onClick = onBack,
                modifier = Modifier.testTag("ludo_lobby_back_button")
            )
            Text(
                text = if (isInWaitingRoom || hasRoomError || isLoadingActiveRoom) "Ludo" else "Games",
                modifier = Modifier.weight(1f).morganArrival(),
                fontFamily = com.example.ui.theme.MorganEditorial,
                fontSize = 27.sp, color = colors.textPrimary,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            // Quick-access Public Match History chip
            var showGameHistory by remember { mutableStateOf(false) }
            Surface(
                onClick = {
                    FeedbackManager.playUiTap()
                    showGameHistory = true
                },
                shape = CircleShape,
                color = colors.surface,
                border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.7f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(40.dp)
                    .testTag("games_hub_history_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = "Open Match History",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "History",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 11.5.sp
                        ),
                        color = colors.textPrimary,
                        maxLines = 1
                    )
                }
            }
            // Quick-access Community Music Vault chip (browse & upload MP3s before joining a match)
            var showGamesHubVaultSheet by remember { mutableStateOf(false) }
            val hubDjPalette = RoomDjPalette.forCurrentTheme(isChatMidnight = false)
            Surface(
                onClick = {
                    FeedbackManager.playUiTap()
                    showGamesHubVaultSheet = true
                },
                shape = CircleShape,
                color = colors.primary.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(40.dp)
                    .testTag("games_hub_music_vault_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LibraryMusic,
                        contentDescription = "Open Community Music Vault",
                        tint = colors.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Vault",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 11.5.sp
                        ),
                        color = colors.primary,
                        maxLines = 1
                    )
                }
            }

            if (showGameHistory) {
                androidx.compose.ui.window.Dialog(
                    onDismissRequest = { showGameHistory = false },
                    properties = androidx.compose.ui.window.DialogProperties(
                        usePlatformDefaultWidth = false,
                        decorFitsSystemWindows = false
                    )
                ) {
                    com.example.history.GameHistoryScreen(
                        onBack = { showGameHistory = false },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            if (showGamesHubVaultSheet) {
                val uploaderHandle = remember(currentUser, myDisplayName) {
                    currentUser?.username?.trim()?.ifBlank { myDisplayName } ?: myDisplayName.ifBlank { "member" }
                }
                RoomDjSheet(
                    djUsername = uploaderHandle,
                    roomDjState = null,
                    palette = hubDjPalette,
                    initialSource = DjSourceType.VAULT,
                    onDismiss = { showGamesHubVaultSheet = false }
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
            val effectiveHub = if (isInWaitingRoom || hasRoomError || isLoadingActiveRoom) 0 else selectedGameHub
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = if (isWideLobby) 920.dp else 560.dp)
                    .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (!isInWaitingRoom && !hasRoomError && !isLoadingActiveRoom) {
                    com.example.ui.theme.GameBanners(effectiveHub) { index ->
                        FeedbackManager.playUiTap()
                        onSelectGameHub(index)
                    }
                }

                if (effectiveHub == 1) {
                    com.example.snakes.SnakesLobbySection(
                        currentUserId = effectiveUid,
                        lobbyState = snakesLobbyState,
                        uiState = snakesUiState,
                        availableChats = availableChats,
                        onSelectMaxPlayers = onSnakesSelectMaxPlayers,
                        onSelectMode = onSnakesSelectMode,
                        onSelectGameMode = onSnakesSelectGameMode,
                        onSelectRuleset = onSnakesSelectRuleset,
                        onSelectTheme = onSnakesSelectTheme,
                        onJoinCodeChanged = onSnakesJoinCodeChanged,
                        onCreateRoom = onSnakesCreateRoom,
                        onJoinRoom = onSnakesJoinRoom,
                        onStartSoloVsBot = onSnakesStartSoloVsBot,
                        onStartLocalPassAndPlay = onSnakesStartLocalPassAndPlay,
                        onStartMatch = onSnakesStartMatch,
                        onLeaveRoom = onSnakesLeaveRoom,
                        onSendInviteToChat = onSnakesSendInviteToChat,
                        onCopyCodeFeedback = onCopyCodeFeedback
                    )
                } else if (effectiveHub == 2) {
                    com.example.chess.ChessLobbySection(
                        lobbyState = chessLobbyState,
                        onSelectTimeControl = onChessSelectTimeControl,
                        onSelectTheme = onChessSelectTheme,
                        onSelectPreferredSide = onChessSelectPreferredSide,
                        onJoinCodeChanged = onChessJoinCodeChanged,
                        onCreateRoom = onChessCreateRoom,
                        onStartLocalPassAndPlay = onChessStartLocalPassAndPlay,
                        onJoinRoom = onChessJoinRoom,
                        onDismissError = onChessDismissError
                    )
                } else if (effectiveHub == 3) {
                    com.example.dots.DotsLobbySection(
                        lobbyState = dotsLobbyState,
                        onSelectGridSize = onDotsSelectGridSize,
                        onSelectMaxPlayers = onDotsSelectMaxPlayers,
                        onSelectTheme = onDotsSelectTheme,
                        onJoinCodeChanged = onDotsJoinCodeChanged,
                        onCreateRoom = onDotsCreateRoom,
                        onStartLocalPassAndPlay = onDotsStartLocalPassAndPlay,
                        onJoinRoom = onDotsJoinRoom,
                        onDismissError = onDotsDismissError
                    )
                } else if (effectiveHub == 4) {
                    com.example.strikepitch.StrikePitchLobbySection(
                        onLaunch = onLaunchStrikePitch,
                        lobbyState = strikePitchLobbyState,
                        onJoinCodeChanged = onStrikePitchJoinCodeChanged,
                        onCreateOnlineRoom = onStrikePitchCreateRoom,
                        onJoinOnlineRoom = onStrikePitchJoinRoom,
                        onDismissOnlineError = onStrikePitchDismissError
                    )
                } else if (effectiveHub == 5) {
                    com.example.tictactoe.TicTacToeLobbySection(
                        lobbyState = tttLobbyState,
                        onSelectBoardSize = onTttSelectBoardSize,
                        onSelectWinLength = onTttSelectWinLength,
                        onSelectSeriesLength = onTttSelectSeriesLength,
                        onSelectFirstTurnMode = onTttSelectFirstTurnMode,
                        onSelectDifficulty = onTttSelectDifficulty,
                        onJoinCodeChanged = onTttJoinCodeChanged,
                        onCreateRoom = onTttCreateRoom,
                        onStartSolo = onTttStartSolo,
                        onJoinRoom = onTttJoinRoom,
                        onDismissError = onTttDismissError
                    )
                } else {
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
                        shape = RoundedCornerShape(MorganRadii.card),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.45f)),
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
                                tint = colors.danger,
                                modifier = Modifier.size(38.dp)
                            )
                            Text(
                                text = boardState.roomError.orEmpty(),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.testTag("ludo_lobby_room_error_text")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                MorganPillButton(
                                    text = "Back to Lobby",
                                    secondary = true,
                                    onClick = onBackToLobby,
                                    height = 48.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ludo_lobby_error_back_button")
                                )
                                MorganPillButton(
                                    text = "Retry",
                                    icon = Icons.Rounded.Refresh,
                                    onClick = onRetryRoom,
                                    height = 48.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ludo_lobby_error_retry_button")
                                )
                            }
                        }
                    }
                } else if (isLoadingActiveRoom) {
                    MorganTonalCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            NothingMatrixLoader(
                                sizeDp = 38.dp,
                                modifier = Modifier.testTag("ludo_lobby_loading_spinner")
                            )
                            Text(
                                text = "Connecting to room ${boardState.activeRoomCode.orEmpty()}…",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else if (!isInWaitingRoom) {
                    // --- LOBBY ENTRY: CREATE ROOM OR JOIN ROOM ---
                    if (lobbyState.errorMessage != null) {
                        CopyableErrorBanner(
                            message = lobbyState.errorMessage,
                            title = "Ludo Connection Error"
                        )
                    }

                    // Top Ludo Champions Leaderboard Strip
                    LudoTopChampionsStrip(
                        champions = topChampions,
                        accentColor = colors.accentGold
                    )

                    // Instant Solo / Sandbox Ludo Card (Zero Network / No Friends Needed)
                    MorganTonalCard(
                        onClick = onOpenSoloTestSetup,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ludo_solo_test_card")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            colors.primary.copy(alpha = 0.14f),
                                            colors.accentGold.copy(alpha = 0.06f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = colors.primary.copy(alpha = 0.2f),
                                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.42f)),
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.SmartToy,
                                            contentDescription = null,
                                            tint = colors.primary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "OFFLINE & AI",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = 1.sp
                                            ),
                                            color = colors.primary
                                        )
                                    }
                                    Text(
                                        text = stringResource(R.string.ludo_solo_card_title),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = stringResource(R.string.ludo_solo_card_sub),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = colors.primary
                                ) {
                                    Text(
                                        text = "PLAY",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 0.8.sp
                                        ),
                                        color = colors.onPrimary,
                                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Selectable 4-Board Theme Mini-Preview Strip
                    MorganTonalCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = colors.accentGold.copy(alpha = 0.16f),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Palette,
                                            contentDescription = null,
                                            tint = colors.accentGold,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Board Style",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "Switch anytime mid-match from the top bar",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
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

                    val createRoomCard: @Composable (Modifier) -> Unit = { cardMod ->
                        MorganTonalCard(modifier = cardMod) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.primaryContainer,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.SportsEsports,
                                                contentDescription = null,
                                                tint = colors.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = stringResource(R.string.ludo_create_room_title),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = colors.textPrimary
                                    )
                                }

                                Text(
                                    text = stringResource(R.string.ludo_select_players_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textSecondary
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(2, 3, 4, 5, 6).forEach { count ->
                                        val selected = lobbyState.selectedMaxPlayers == count
                                        val seatDots = LudoEngine.seatOrderForMaxPlayers(count)
                                        Surface(
                                            onClick = {
                                                FeedbackManager.playUiTap()
                                                onSelectMaxPlayers(count)
                                            },
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (selected) colors.primary else colors.surfaceElevated,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("ludo_max_players_${count}p")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 2.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Text(
                                                    text = "${count}P",
                                                    style = MaterialTheme.typography.titleSmall.withTabularDigits().copy(
                                                        fontWeight = FontWeight.ExtraBold
                                                    ),
                                                    color = if (selected) colors.onPrimary else colors.textPrimary,
                                                    maxLines = 1
                                                )
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(if (count >= 5) 2.5.dp else 3.5.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    seatDots.forEach { seatIdx ->
                                                        Box(
                                                            modifier = Modifier
                                                                .size(if (count >= 5) 6.dp else 7.5.dp)
                                                                .clip(CircleShape)
                                                                .background(LudoSeat.fromIndex(seatIdx).color)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                if (lobbyState.selectedMaxPlayers >= 5) {
                                    Text(
                                        text = "6-Arm Hex Board · 72-tile track · Per-device seat rotation",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.primary
                                    )
                                }

                                Text(
                                    text = stringResource(R.string.ludo_select_mode_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textSecondary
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
                                            onClick = {
                                                FeedbackManager.playUiTap()
                                                onSelectGameMode(mode)
                                            },
                                            shape = RoundedCornerShape(16.dp),
                                            color = if (selected) colors.primary else colors.surfaceElevated,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("ludo_mode_${mode.wire}")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = title,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = if (selected) colors.onPrimary else colors.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = subtitle,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (selected) colors.onPrimary.copy(alpha = 0.85f) else colors.textSecondary,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }

                                // House Rules Presets & Pill Toggles (Classic / Fast Blitz / Chaos Party / Team 2v2)
                                LudoHouseRulesPanel(
                                    rules = lobbyState.selectedRules.normalized(lobbyState.selectedMaxPlayers),
                                    maxPlayers = lobbyState.selectedMaxPlayers,
                                    onRulesChanged = { next ->
                                        onSelectRules(next)
                                        onSelectGameMode(next.legacyGameMode)
                                    },
                                    onPresetSelected = { preset ->
                                        onApplyRulesPreset(preset)
                                        onSelectRules(preset.toConfig(if (preset == LudoRulesPreset.TEAM_2V2) 4 else lobbyState.selectedMaxPlayers))
                                        onSelectGameMode(preset.toConfig().legacyGameMode)
                                    }
                                )

                                // Optional Party Mode: Custom Dice Mode for Everyone
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = colors.surfaceElevated,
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
                                                color = colors.textPrimary
                                            )
                                            Text(
                                                text = stringResource(R.string.ludo_party_custom_dice_sub),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textSecondary
                                            )
                                        }
                                        com.example.ui.components.NothingToggleSwitch(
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
                        MorganTonalCard(modifier = cardMod) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.secondaryContainer,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Groups,
                                                contentDescription = null,
                                                tint = colors.secondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = stringResource(R.string.ludo_join_room_title),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = colors.textPrimary
                                    )
                                }

                                OutlinedTextField(
                                    value = lobbyState.joinCodeInput,
                                    onValueChange = onJoinCodeChanged,
                                    label = { Text(stringResource(R.string.ludo_room_code_label)) },
                                    placeholder = { Text("e.g. 4829") },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.headlineSmall.withTabularDigits().copy(
                                        fontFamily = GeistMonoFontFamily,
                                        letterSpacing = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        textAlign = TextAlign.Center,
                                        color = colors.textPrimary
                                    ),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                        imeAction = ImeAction.Go
                                    ),
                                    keyboardActions = KeyboardActions(onGo = { onJoinRoom() }),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = colors.surfaceElevated,
                                        unfocusedContainerColor = colors.surfaceElevated,
                                        focusedBorderColor = colors.primary,
                                        unfocusedBorderColor = colors.hairline.copy(alpha = 0.55f),
                                        focusedLabelColor = colors.primary,
                                        unfocusedLabelColor = colors.textSecondary,
                                        cursorColor = colors.primary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ludo_join_code_input")
                                )

                                MorganPillButton(
                                    text = stringResource(R.string.ludo_join_room_cta),
                                    secondary = true,
                                    enabled = !lobbyState.isBusy && LudoEngine.isValidRoomCode(lobbyState.joinCodeInput),
                                    onClick = onJoinRoom,
                                    height = 50.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ludo_join_room_button")
                                )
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

                    MorganTonalCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.ludo_waiting_room_code_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textSecondary
                            )
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = colors.surfaceElevated
                            ) {
                                Text(
                                    text = roomCode,
                                    style = MaterialTheme.typography.headlineLarge.withTabularDigits().copy(
                                        fontFamily = GeistMonoFontFamily,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 6.sp
                                    ),
                                    color = colors.primary,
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
                                    color = if (isQuick) colors.accentGold.copy(alpha = 0.16f) else colors.primaryContainer
                                ) {
                                    Text(
                                        text = if (isQuick) {
                                            stringResource(R.string.ludo_mode_quick_badge)
                                        } else {
                                            stringResource(R.string.ludo_mode_classic_badge)
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (isQuick) colors.accentGold else colors.primary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }

                                if (activeMeta.allowCustomDiceForAll) {
                                    Surface(
                                        shape = CircleShape,
                                        color = colors.secondaryContainer
                                    ) {
                                        Text(
                                            text = stringResource(R.string.ludo_party_custom_dice_badge),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = colors.secondary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                MorganPillButton(
                                    text = stringResource(R.string.ludo_copy_code),
                                    icon = Icons.Rounded.ContentCopy,
                                    secondary = true,
                                    onClick = {
                                        clipboard.setText(AnnotatedString(roomCode))
                                        onCopyCodeFeedback()
                                    },
                                    height = 48.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ludo_copy_code_button")
                                )

                                MorganPillButton(
                                    text = stringResource(R.string.ludo_send_invite_chat),
                                    icon = Icons.AutoMirrored.Rounded.Send,
                                    secondary = true,
                                    onClick = { showInviteSheet = true },
                                    height = 48.dp,
                                    modifier = Modifier
                                        .weight(1.3f)
                                        .testTag("ludo_share_chat_invite_button")
                                )
                            }
                        }
                    }

                    // Live Player Seats Card
                    MorganTonalCard(modifier = Modifier.fillMaxWidth()) {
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
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "${boardState.players.size}/${activeMeta.maxPlayers}",
                                    style = MaterialTheme.typography.labelLarge.withTabularDigits().copy(fontWeight = FontWeight.Bold),
                                    color = colors.primary
                                )
                            }

                            seatSlots.forEach { seatIdx ->
                                val seat = LudoSeat.fromIndex(seatIdx)
                                val occupant = boardState.playerBySeat(seatIdx)
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = colors.surfaceElevated,
                                    border = if (occupant != null) {
                                        BorderStroke(1.2.dp, seat.color.copy(alpha = 0.55f))
                                    } else {
                                        null
                                    },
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
                                            MorganSquircleAvatar(
                                                name = occupant.displayName.ifBlank { occupant.username },
                                                photoUrl = occupant.photoUrl,
                                                size = 38.dp,
                                                isOnline = occupant.online
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = occupant.displayName.ifBlank { occupant.handle },
                                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                        color = colors.textPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    if (occupant.uid == activeMeta.hostUid) {
                                                        Surface(
                                                            shape = CircleShape,
                                                            color = seat.color.copy(alpha = 0.18f)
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
                                                    color = colors.textSecondary
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(9.dp)
                                                    .clip(CircleShape)
                                                    .background(if (occupant.online) colors.secondary else colors.textSecondary.copy(alpha = 0.4f))
                                            )
                                        } else {
                                            Text(
                                                text = "${seat.label} — Waiting for player…",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.textSecondary,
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
                            color = colors.surfaceElevated,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.ludo_waiting_host_start),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }

                    MorganPillButton(
                        text = stringResource(R.string.ludo_leave_room),
                        icon = Icons.AutoMirrored.Rounded.ExitToApp,
                        secondary = true,
                        onClick = onLeaveRoom,
                        height = 48.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ludo_leave_waiting_room_button")
                    )
                }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
    }

    // Bottom sheet picker to post "🐍 Join my Snakes & Ladders room: #[CODE]" from the shared waiting room
    if (showSnakesInviteSheet && activeSnakesRoom != null) {
        ModalBottomSheet(
            onDismissRequest = { showSnakesInviteSheet = false },
            containerColor = colors.surface,
            shape = RoundedCornerShape(topStart = MorganRadii.sheet, topEnd = MorganRadii.sheet)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Invite to Snakes #${activeSnakesRoom.meta.roomCode}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary
                )
                if (availableChats.isEmpty()) {
                    Text(
                        text = "Start a chat with a friend first, or share room code #${activeSnakesRoom.meta.roomCode}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(280.dp)
                    ) {
                        items(availableChats, key = { it.id }, contentType = { "snakes_invite_chat" }) { room ->
                            val title = room.displayTitle(currentUserId)
                            val avatar = room.displayPhotoUrl(currentUserId)
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = colors.surfaceElevated,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        FeedbackManager.playUiTap()
                                        showSnakesInviteSheet = false
                                        onSnakesSendInviteToChat(room.id, activeSnakesRoom.meta.roomCode)
                                    }
                                    .testTag("snakes_invite_chat_row_${room.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    MorganSquircleAvatar(
                                        name = title,
                                        photoUrl = avatar,
                                        size = 42.dp,
                                        isGroup = room.isGroup
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (room.isGroup) "Group chat" else "Direct message",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "Send invite",
                                        tint = colors.primary,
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

    // Bottom sheet picker to post "🎲 Join my Ludo Room: [CODE]" to any existing DM or Group chat
    if (showInviteSheet && activeMeta != null) {
        ModalBottomSheet(
            onDismissRequest = { showInviteSheet = false },
            containerColor = colors.surface,
            shape = RoundedCornerShape(topStart = MorganRadii.sheet, topEnd = MorganRadii.sheet)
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
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary
                )
                Text(
                    text = "1-Tap Join Card · Room ${activeMeta.roomCode} (${activeMeta.maxPlayers}P)",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.primary
                )
                if (availableChats.isEmpty()) {
                    Text(
                        text = stringResource(R.string.ludo_no_chats_to_invite),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(280.dp)
                    ) {
                        items(availableChats, key = { it.id }, contentType = { "ludo_invite_chat" }) { room ->
                            val title = room.displayTitle(currentUserId)
                            val avatar = room.displayPhotoUrl(currentUserId)
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = colors.surfaceElevated,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        FeedbackManager.playUiTap()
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
                                    MorganSquircleAvatar(
                                        name = title,
                                        photoUrl = avatar,
                                        size = 42.dp,
                                        isGroup = room.isGroup
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (room.isGroup) "Group chat" else "Direct message",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "Send invite",
                                        tint = colors.primary,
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
    val colors = MorganTheme.colors
    MorganTonalCard(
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
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Top Champions",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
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
                    color = colors.textSecondary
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
                            0 -> colors.accentGold
                            1 -> colors.textSecondary
                            else -> colors.primary
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (idx == 0) {
                                colors.accentGold.copy(alpha = 0.14f)
                            } else {
                                colors.surfaceElevated
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = medalBadge,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = rankAccent
                                )
                                MorganSquircleAvatar(
                                    name = entry.label,
                                    photoUrl = entry.photoUrl,
                                    size = if (idx == 0) 38.dp else 32.dp
                                )
                                Text(
                                    text = entry.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "${entry.ludoWins} ${if (entry.ludoWins == 1) "win" else "wins"}",
                                    style = MaterialTheme.typography.labelSmall.withTabularDigits().copy(
                                        fontWeight = FontWeight.ExtraBold
                                    ),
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
