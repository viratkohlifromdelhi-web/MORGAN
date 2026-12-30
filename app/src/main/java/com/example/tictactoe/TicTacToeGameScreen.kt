package com.example.tictactoe

import android.content.Context
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.chess.ChessClockEngine
import com.example.data.ChatRoom
import com.example.data.FeedbackManager
import com.example.data.UserProfile
import com.example.data.VoiceCallManager
import com.example.dots.DotsRepository
import com.example.games.ColorSwatchOption
import com.example.games.ConfettiStyle
import com.example.games.FirstTurnMode
import com.example.games.GameChatPresenceManager
import com.example.games.GameChatPresenceSnapshot
import com.example.games.GameHaptics
import com.example.games.GameSoundEngine
import com.example.games.GameWaitingRoomView
import com.example.games.ModernRoomChatMessage
import com.example.games.ModernRoomChatSheet
import com.example.games.PlayerColorSeatSheet
import com.example.games.VictoryConfettiCannon
import com.example.games.WaitingRoomChatMessage
import com.example.games.WaitingRoomSeat
import com.example.ui.components.GamePlayerActionSheet
import com.example.ui.components.GameTopBar
import com.example.ui.components.GameVoiceControlSheet
import com.example.ui.components.GameVoicePlayer
import com.example.ui.components.MorganPillButton
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.components.RoomDjPalette
import com.example.ui.components.RoomDjSheet
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.DotoDisplayFontFamily
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.nothingTokensFor
import com.example.ui.theme.safeCutoutTopPadding
import com.example.video.GameVideoBubblesOverlay
import com.example.video.GameVideoParticipantMeta
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf

private val TTT_QUICK_BANTER = listOf(
    "Nice move!",
    "Watch that line!",
    "Close round!",
    "Rematch?",
    "GG!"
)

private val TTT_REACTION_EMOJIS = listOf("👏", "🔥", "😮", "😂", "🤝", "❌")

@Composable
fun TicTacToeGameScreen(
    uiState: TicTacToeUiState,
    currentUserId: String,
    currentUserName: String,
    availableChats: List<ChatRoom>,
    directoryUsers: List<UserProfile>,
    onCellTap: (Int) -> Unit,
    onAdvanceRound: () -> Unit,
    onRematchSeries: (TicTacToeSeriesLength?, TicTacToeBoardSize?, Int?) -> Unit,
    onUpdateHostConfig: (TicTacToeBoardSize, Int, TicTacToeSeriesLength, TicTacToeFirstTurnMode) -> Unit,
    onSwapSides: () -> Unit,
    onUpdatePlayerColor: (targetUid: String, colorHex: String) -> Unit,
    onStartMatch: () -> Unit,
    onOfferDraw: () -> Unit,
    onOfferResign: () -> Unit,
    onCancelOffer: () -> Unit,
    onRespondOffer: (accept: Boolean) -> Unit,
    onSendChatMessage: (text: String, stickerId: String) -> Unit,
    onSendReaction: (emoji: String) -> Unit,
    onSendDirectInvite: (targetUid: String) -> Unit,
    onSendInviteToChat: (chatId: String, roomCode: String, metaLabel: String) -> Unit,
    onOpenAnalysis: (matchId: String) -> Unit = {},
    onLeaveRoom: () -> Unit,
    onMinimizeToChat: () -> Unit = onLeaveRoom,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(colors.isDark)
    val context = LocalContext.current
    val view = LocalView.current
    val room = uiState.room
    val isSolo = uiState.isSoloMode && !uiState.isOnlinePvp

    val soundEnabled by FeedbackManager.soundEnabled.collectAsStateWithLifecycle()
    val hapticsEnabled by FeedbackManager.hapticsEnabled.collectAsStateWithLifecycle()
    val voiceState by VoiceCallManager.state.collectAsStateWithLifecycle()
    val localDjState by VoiceCallManager.djState.collectAsStateWithLifecycle()

    var showLeaveDialog by remember { mutableStateOf(false) }
    var showInviteSheet by remember { mutableStateOf(false) }
    var showChatDrawer by remember { mutableStateOf(false) }
    var showRoomDjSheet by remember(room?.meta?.roomCode) { mutableStateOf(false) }
    var showVoiceControlSheet by remember(room?.meta?.roomCode) { mutableStateOf(false) }
    var selectedPlayerForAction by remember(room?.meta?.roomCode) { mutableStateOf<GameVoicePlayer?>(null) }
    var colorEditTarget by remember(room?.meta?.roomCode) { mutableStateOf<TicTacToePlayer?>(null) }
    var showEmojiTray by remember { mutableStateOf(false) }
    var showSetLengthDialog by remember { mutableStateOf(false) }
    var unreadChatCount by remember(room?.meta?.roomCode) { mutableIntStateOf(0) }
    var lastSeenChatCount by remember(room?.meta?.roomCode) { mutableIntStateOf(0) }
    var activeReactionBubble by remember(room?.meta?.roomCode) { mutableStateOf<Pair<String, String>?>(null) }

    val hostKeyboardController = LocalSoftwareKeyboardController.current
    val hostFocusManager = LocalFocusManager.current

    fun dismissHostKeyboardNow() {
        hostFocusManager.clearFocus(force = true)
        hostKeyboardController?.hide()
        val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
    }

    // Loading / missing room states
    if (room == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(tokens.bgBase)
                .safeCutoutTopPadding(extraTop = 10.dp)
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            if (uiState.roomMissingConfirmed) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Text(
                        text = "Tic Tac Toe room not found or closed.",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.inkPrimary,
                        textAlign = TextAlign.Center
                    )
                    MorganPillButton(text = "Back to Games", onClick = onLeaveRoom)
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = tokens.nothingRed)
                    Text(
                        text = "Syncing Tic Tac Toe series…",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = GeistMonoFontFamily),
                        color = tokens.inkSecondary
                    )
                }
            }
        }
        return
    }

    val roomCode = room.meta.roomCode
    val game = room.game
    val phase = game.phaseEnum
    val isRoomHost = currentUserId == room.meta.hostUid
    val xPlayer = room.playerForSymbol(TicTacToeSymbol.X)
    val oPlayer = room.playerForSymbol(TicTacToeSymbol.O)
    val xColor = remember(game.xColorHex, colors.isDark) {
        val raw = parseTicTacToeColor(game.xColorHex, Color(0xFFD71921))
        if (colors.isDark && game.xColorHex.equals("#141416", ignoreCase = true)) Color.White else raw
    }
    val oColor = remember(game.oColorHex, colors.isDark) {
        val raw = parseTicTacToeColor(game.oColorHex, Color(0xFF141416))
        if (colors.isDark && game.oColorHex.equals("#141416", ignoreCase = true)) Color.White
        else if (!colors.isDark && game.oColorHex.equals("#FFFFFF", ignoreCase = true)) Color(0xFF141416)
        else raw
    }
    val activeAccent = if (game.turnEnum == TicTacToeSymbol.X) xColor else oColor
    val isMyTurn = when {
        isSolo -> game.turnEnum == TicTacToeSymbol.X && phase == TicTacToePhase.PLAYING && !uiState.isAiThinking
        else -> room.currentTurnUid() == currentUserId && phase == TicTacToePhase.PLAYING
    }

    val voiceChannelId = remember(roomCode) {
        VoiceCallManager.sanitizeChannelId("ttt_${roomCode.uppercase()}")
    }
    val isInVoice = !isSolo && voiceState.isInChannel(voiceChannelId)
    val roomDjFlow = remember(voiceChannelId, roomCode, isSolo) {
        if (!isSolo && roomCode.isNotBlank()) VoiceCallManager.observeChannelDjState(voiceChannelId)
        else flowOf(null)
    }
    val roomDjState by roomDjFlow.collectAsStateWithLifecycle(initialValue = null)
    val djPalette = RoomDjPalette.forCurrentTheme(isChatMidnight = false)

    val presenceScope = rememberCoroutineScope()
    val myColorHexForPresence = room.players[currentUserId]?.colorHex.orEmpty()
    val chatPresenceManager = remember(roomCode, currentUserId, isSolo) {
        if (roomCode.isNotBlank() && currentUserId.isNotBlank() && !isSolo) {
            GameChatPresenceManager(
                roomRoot = DotsRepository.ROOT_ROOMS,
                roomKey = TicTacToeRepository.roomKey(roomCode),
                selfUid = currentUserId,
                selfDisplayName = currentUserName.ifBlank { "Player" },
                selfColorHex = myColorHexForPresence,
                scope = presenceScope
            )
        } else {
            null
        }
    }
    LaunchedEffect(chatPresenceManager, currentUserName, myColorHexForPresence) {
        chatPresenceManager?.updateSelfProfile(
            displayName = currentUserName.ifBlank { "Player" },
            colorHex = myColorHexForPresence
        )
    }
    DisposableEffect(chatPresenceManager) {
        chatPresenceManager?.start()
        onDispose { chatPresenceManager?.leave() }
    }
    val chatPresenceFlow = remember(chatPresenceManager) {
        chatPresenceManager?.snapshot ?: flowOf(GameChatPresenceSnapshot())
    }
    val chatPresence by chatPresenceFlow.collectAsStateWithLifecycle(initialValue = GameChatPresenceSnapshot())

    // Unread room chat tracking
    LaunchedEffect(room.chat.size, showChatDrawer) {
        if (showChatDrawer) {
            unreadChatCount = 0
            lastSeenChatCount = room.chat.size
        } else if (room.chat.size > lastSeenChatCount) {
            val fresh = room.chat.drop(lastSeenChatCount).count { !it.isSystem && it.senderUid != currentUserId }
            unreadChatCount += fresh
            lastSeenChatCount = room.chat.size
        }
    }

    // Reaction bubble toast
    var lastReactionTs by remember(roomCode) { mutableLongStateOf(game.lastReactionTs) }
    LaunchedEffect(game.lastReactionTs, game.lastReactionEmoji, game.lastReactionUid) {
        if (game.lastReactionTs > lastReactionTs && game.lastReactionEmoji.isNotBlank()) {
            lastReactionTs = game.lastReactionTs
            val sender = room.players[game.lastReactionUid]?.bestName ?: "Opponent"
            activeReactionBubble = sender to game.lastReactionEmoji
            FeedbackManager.playEmojiPop()
            delay(2_400L)
            activeReactionBubble = null
        }
    }

    // DJ toast when sheet closed
    LaunchedEffect(localDjState.toastMessage, showRoomDjSheet) {
        if (!showRoomDjSheet) {
            val msg = localDjState.toastMessage ?: return@LaunchedEffect
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            VoiceCallManager.clearDjToast()
        }
    }

    // Closed room screen
    if (room.meta.isClosed) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(tokens.bgBase)
                .safeCutoutTopPadding(extraTop = 10.dp)
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(24.dp)
            ) {
                Text(
                    text = room.meta.closedReason.ifBlank { "Tic Tac Toe room is closed." },
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.inkPrimary,
                    textAlign = TextAlign.Center
                )
                MorganPillButton(text = "Back to Games", onClick = onLeaveRoom)
            }
        }
        return
    }

    // SoundPool warmup + server clock sync
    LaunchedEffect(roomCode, context) {
        GameSoundEngine.warmUp(context)
        GameHaptics.warmUp(context)
        if (!isSolo) ChessClockEngine.ensureSyncStarted()
    }

    // SFX & haptics on move / round win / series finish
    var lastSfxKey by remember(roomCode) { mutableStateOf("") }
    LaunchedEffect(game.rematchNonce, game.currentRound, game.moveSeq, game.phase) {
        val key = "${game.rematchNonce}_${game.currentRound}_${game.moveSeq}_${game.phase}"
        if (lastSfxKey.isBlank()) {
            lastSfxKey = key
            return@LaunchedEffect
        }
        if (key == lastSfxKey) return@LaunchedEffect
        lastSfxKey = key
        when (phase) {
            TicTacToePhase.PLAYING -> {
                if (game.lastMoveIndex >= 0) {
                    GameSoundEngine.play(GameSoundEngine.GameSfxCue.LINE_DRAW, isRemote = false)
                    GameHaptics.onLineOrMove(view)
                } else {
                    GameSoundEngine.play(GameSoundEngine.GameSfxCue.TURN_CHIME)
                }
            }
            TicTacToePhase.ROUND_OVER -> {
                GameSoundEngine.play(GameSoundEngine.GameSfxCue.BOX_CLAIM)
                GameHaptics.onMajorEvent(view)
            }
            TicTacToePhase.FINISHED, TicTacToePhase.DRAW, TicTacToePhase.RESIGNED -> {
                GameSoundEngine.play(GameSoundEngine.GameSfxCue.TOKEN_HOME)
                GameHaptics.onMajorEvent(view)
                val summary = TicTacToeEngine.computeSeriesSummary(room.toSeriesState())
                val isLocalWin = !summary.isTied && summary.winnerUid == currentUserId
                FeedbackManager.playVictoryFanfare(
                    matchResultId = "ttt_${roomCode}_${game.rematchNonce}",
                    isLocalWin = isLocalWin
                )
            }
            else -> Unit
        }
    }

    // Waiting Room — reuses GameWaitingRoomView with X↔O side swap + color customization
    if (phase == TicTacToePhase.WAITING) {
        val hostPlayer = room.players[room.meta.hostUid] ?: room.orderedPlayers.firstOrNull()
        val seats = remember(room.players, room.meta.hostUid, game.xUid, game.oUid, game.xColorHex, game.oColorHex, colors.isDark) {
            room.orderedPlayers.map { p ->
                val isX = p.uid == game.xUid || (game.xUid.isBlank() && p.symbolEnum == TicTacToeSymbol.X)
                val symLabel = if (isX) "X" else "O"
                val pColor = if (isX) xColor else oColor
                WaitingRoomSeat(
                    uid = p.uid,
                    displayName = p.bestName,
                    avatarUrl = p.avatarUrl,
                    teamColor = pColor,
                    isHost = p.uid == room.meta.hostUid,
                    badgeText = symLabel,
                    seatPositionLabel = if (isX) "Side X" else "Side O",
                    colorLabel = TTT_COLOR_SWATCHES.firstOrNull { it.second.equals(p.colorHex, ignoreCase = true) }?.first ?: symLabel,
                    seatIndex = if (isX) 0 else 1
                )
            }
        }
        val waitingMessages = remember(room.chat) {
            room.chat.map {
                WaitingRoomChatMessage(
                    id = it.id,
                    senderUid = it.senderUid,
                    senderName = it.senderName,
                    text = it.text,
                    stickerId = it.stickerId,
                    isSystem = it.isSystem,
                    timestamp = it.timestamp
                )
            }
        }
        val mappedFirstTurn = if (room.meta.firstTurnModeEnum == TicTacToeFirstTurnMode.X_FIRST) {
            FirstTurnMode.SEAT_ORDER
        } else {
            FirstTurnMode.RANDOM
        }

        GameWaitingRoomView(
            gameTitle = "Tic Tac Toe",
            configPill = "${game.boardSize}×${game.boardSize} · ${game.winLength}-IN-ROW · ${game.totalRounds} RD",
            roomCode = roomCode,
            voiceChannelId = voiceChannelId,
            currentUserId = currentUserId,
            currentUserName = currentUserName,
            hostUid = room.meta.hostUid,
            hostName = hostPlayer?.bestName ?: "Host",
            maxPlayers = 2,
            seats = seats,
            messages = waitingMessages,
            autoStartsOnFull = false,
            enableInteractiveRoster = true,
            isSideBySideChessMode = true,
            onSwapChessSides = if (isRoomHost) onSwapSides else null,
            firstTurnMode = mappedFirstTurn,
            onToggleFirstTurnMode = if (isRoomHost) {
                {
                    onUpdateHostConfig(
                        game.boardSizeEnum,
                        game.winLength,
                        TicTacToeSeriesLength.fromInt(game.totalRounds),
                        room.meta.firstTurnModeEnum.toggled()
                    )
                }
            } else null,
            lastSeatChange = room.meta.lastSeatChange,
            onTapPlayerSeat = if (isRoomHost) { seat ->
                room.players[seat.uid]?.let { colorEditTarget = it }
            } else null,
            swapHintHost = "Tap a player to pick X/O color, or tap ⇄ to swap sides",
            swapHintGuest = "Host assigns X/O sides, colors, grid & set length",
            extraHeaderContent = {
                WaitingRoomRulesHeader(
                    boardSize = game.boardSizeEnum,
                    winLength = game.winLength,
                    totalRounds = TicTacToeSeriesLength.fromInt(game.totalRounds),
                    isHost = isRoomHost,
                    onSelectBoardSize = { nextSize ->
                        onUpdateHostConfig(nextSize, nextSize.defaultWinLength, TicTacToeSeriesLength.fromInt(game.totalRounds), room.meta.firstTurnModeEnum)
                    },
                    onSelectWinLength = { nextWin ->
                        onUpdateHostConfig(game.boardSizeEnum, nextWin, TicTacToeSeriesLength.fromInt(game.totalRounds), room.meta.firstTurnModeEnum)
                    },
                    onSelectRounds = { nextLen ->
                        onUpdateHostConfig(game.boardSizeEnum, game.winLength, nextLen, room.meta.firstTurnModeEnum)
                    }
                )
            },
            onBack = onMinimizeToChat,
            onInviteFriends = { showInviteSheet = true },
            onSendMessage = onSendChatMessage,
            onStartMatch = onStartMatch,
            onLeaveRoom = onLeaveRoom,
            modifier = modifier
        )

        if (showInviteSheet) {
            TicTacToeInviteFriendSheet(
                roomCode = roomCode,
                metaLabel = "${game.boardSize}×${game.boardSize} · ${game.totalRounds} Rd",
                currentUserId = currentUserId,
                availableChats = availableChats,
                directoryUsers = directoryUsers,
                onInviteUser = { uid ->
                    onSendDirectInvite(uid)
                    Toast.makeText(context, "Tic Tac Toe invite sent!", Toast.LENGTH_SHORT).show()
                },
                onInviteChat = { chatId ->
                    onSendInviteToChat(chatId, roomCode, "${game.boardSize}×${game.boardSize} · ${game.totalRounds} Rd")
                    Toast.makeText(context, "Invite sent to chat!", Toast.LENGTH_SHORT).show()
                },
                onDismiss = { showInviteSheet = false }
            )
        }

        colorEditTarget?.let { target ->
            val currentColorObj = parseTicTacToeColor(target.colorHex, if (target.symbolEnum == TicTacToeSymbol.X) xColor else oColor)
            val currentIdx = TTT_COLOR_SWATCHES.indexOfFirst { it.second.equals(target.colorHex, ignoreCase = true) }.coerceAtLeast(0)
            PlayerColorSeatSheet(
                targetUid = target.uid,
                targetName = target.bestName,
                targetAvatarUrl = target.avatarUrl,
                currentColorLabel = TTT_COLOR_SWATCHES[currentIdx].first,
                currentColor = currentColorObj,
                currentSeatLabel = "Side ${target.symbolEnum.label}",
                colorOptions = TTT_COLOR_SWATCHES.mapIndexed { idx, (label, hex) ->
                    ColorSwatchOption(
                        colorIndex = idx,
                        label = label,
                        color = parseTicTacToeColor(hex),
                        isCurrent = idx == currentIdx
                    )
                },
                helperNote = "Customize ${target.symbolEnum.label} stroke color before starting",
                onSelectColor = { idx ->
                    val chosenHex = TTT_COLOR_SWATCHES.getOrNull(idx)?.second ?: return@PlayerColorSeatSheet
                    onUpdatePlayerColor(target.uid, chosenHex)
                    colorEditTarget = null
                },
                onDismiss = { colorEditTarget = null }
            )
        }
        return
    }

    // Server-synced turn timer ring (`ChessClockEngine.nowServerMs()` for online PvP; local clock for offline Solo)
    var nowClockMs by remember { mutableLongStateOf(if (isSolo) System.currentTimeMillis() else ChessClockEngine.nowServerMs()) }
    LaunchedEffect(phase, game.turnStartedAtMs, game.moveSeq, isSolo) {
        if (phase == TicTacToePhase.PLAYING) {
            while (true) {
                nowClockMs = if (isSolo) System.currentTimeMillis() else ChessClockEngine.nowServerMs()
                delay(150L)
            }
        }
    }
    val turnProgress = remember(game.turnStartedAtMs, nowClockMs, phase) {
        if (phase != TicTacToePhase.PLAYING || game.turnStartedAtMs <= 0L) 1f
        else {
            val elapsed = (nowClockMs - game.turnStartedAtMs).coerceAtLeast(0L)
            (1f - elapsed.toFloat() / TicTacToeRepository.TURN_DURATION_MS.toFloat()).coerceIn(0f, 1f)
        }
    }

    val voicePlayers = remember(room.players, room.meta.hostUid, currentUserId, xColor, oColor, game.xUid) {
        room.orderedPlayers.map { p ->
            val pColor = if (p.uid == game.xUid) xColor else oColor
            GameVoicePlayer(
                uid = p.uid,
                name = p.bestName,
                handle = p.username.ifBlank { p.bestName },
                photoUrl = p.avatarUrl,
                accentColor = pColor,
                isSelf = p.uid == currentUserId,
                isHost = p.uid == room.meta.hostUid,
                isBot = p.uid.startsWith("bot_"),
                isOfflineAi = isSolo && p.uid.startsWith("bot_")
            )
        }
    }
    LaunchedEffect(voicePlayers, isSolo) {
        if (!isSolo) VoiceCallManager.registerRoomParticipantUids(voicePlayers.map { it.uid })
    }

    val activeBg = tokens.bgBase
    val cardBg = tokens.surfaceCard
    val cardBorder = if (colors.isDark) tokens.hairline else Color(0xFFD4D4CC)
    val inactiveTray = if (colors.isDark) Color(0xFF1A1A1E) else Color(0xFFEAEAE3)
    val isSeriesOver = phase.isSeriesOver
    val seriesSummary = remember(game.roundHistory, game.xWins, game.oWins, game.draws, game.totalRounds, game.xUid, game.oUid, phase, game.seriesWinnerUid) {
        TicTacToeEngine.computeSeriesSummary(room.toSeriesState())
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(activeBg)
            .safeCutoutTopPadding(extraTop = 6.dp)
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Unified Game Top Bar (Voice + DJ + SFX + Haptics + Chat + Overflow)
            GameTopBar(
                titleLabel = if (isSolo) "TTT • SOLO ${game.boardSize}×${game.boardSize}" else "TTT • ${game.boardSize}×${game.boardSize}",
                voiceChannelId = if (isSolo) null else voiceChannelId,
                voicePlayers = voicePlayers,
                isSoloMode = isSolo,
                roomDjState = roomDjState,
                djPalette = djPalette,
                soundEnabled = soundEnabled,
                hapticsEnabled = hapticsEnabled,
                unreadChatCount = unreadChatCount,
                isAnyoneTypingInChat = chatPresence.isAnyoneTyping,
                inChatCount = chatPresence.inChatCount,
                onBack = {
                    if (!isSeriesOver) showLeaveDialog = true else onLeaveRoom()
                },
                onJoinVoice = {
                    if (!isSolo) {
                        VoiceCallManager.joinChannel(
                            channelId = voiceChannelId,
                            contextLabel = "Tic Tac Toe #$roomCode",
                            firebaseUid = currentUserId,
                            displayName = currentUserName.ifBlank { "Player" }
                        )
                    }
                },
                onOpenVoiceSheet = {
                    dismissHostKeyboardNow()
                    showRoomDjSheet = false
                    showChatDrawer = false
                    showVoiceControlSheet = true
                },
                onOpenRoomDj = {
                    dismissHostKeyboardNow()
                    showVoiceControlSheet = false
                    showChatDrawer = false
                    showRoomDjSheet = true
                },
                onOpenChat = if (isSolo) null else {
                    {
                        showVoiceControlSheet = false
                        showRoomDjSheet = false
                        showChatDrawer = true
                    }
                },
                onToggleSound = { FeedbackManager.setSoundEnabled(!soundEnabled) },
                onToggleHaptics = { FeedbackManager.setHapticsEnabled(!hapticsEnabled) },
                onLeaveMatch = {
                    if (!isSeriesOver) showLeaveDialog = true else onLeaveRoom()
                },
                applyCutoutPadding = false
            )

            // 2. Series Scoreboard Header Card
            SeriesScoreboardCard(
                room = room,
                xPlayer = xPlayer,
                oPlayer = oPlayer,
                xColor = xColor,
                oColor = oColor,
                turnProgress = turnProgress,
                isAiThinking = uiState.isAiThinking,
                cardBg = cardBg,
                cardBorder = cardBorder,
                inactiveTray = inactiveTray
            )

            // Error notice strip if transaction rejected
            uiState.errorMessage?.let { err ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.nothingRedDim,
                    border = BorderStroke(1.dp, tokens.nothingRed.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.nothingRed,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Mutual Draw / Resign Offer Banner (Online PvP only)
            val pendingOffer = game.pendingOffer
            if (!isSolo && pendingOffer != null && !isSeriesOver) {
                val isMine = pendingOffer.offeredByUid == currentUserId
                val offerTitle = if (pendingOffer.isResign) "Resign Series Request" else "Draw Series Offer"
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, tokens.nothingRed.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = offerTitle,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = tokens.inkPrimary
                            )
                            Text(
                                text = if (isMine) "Waiting for opponent response…" else "${pendingOffer.offeredByName} sent a request",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.inkSecondary
                            )
                        }
                        if (isMine) {
                            TextButton(onClick = onCancelOffer) {
                                Text("Cancel", color = tokens.nothingRed, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Surface(
                                onClick = { onRespondOffer(false) },
                                shape = RoundedCornerShape(10.dp),
                                color = inactiveTray,
                                modifier = Modifier.heightIn(min = 38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                    Text("Decline", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = tokens.inkPrimary)
                                }
                            }
                            Surface(
                                onClick = { onRespondOffer(true) },
                                shape = RoundedCornerShape(10.dp),
                                color = tokens.nothingRed,
                                modifier = Modifier.heightIn(min = 38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                    Text("Accept", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                                }
                            }
                        }
                    }
                }
            }

            // 3. Center Tactile Board Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                TicTacToeBoardCanvas(
                    board = game.board,
                    boardSize = game.boardSize,
                    xColor = xColor,
                    oColor = oColor,
                    winningLine = game.winningLine,
                    lastMoveIndex = game.lastMoveIndex,
                    isInteractive = isMyTurn && !uiState.isSubmittingMove,
                    roundKey = "${game.rematchNonce}_${game.currentRound}",
                    onCellTap = { idx ->
                        GameHaptics.onLineOrMove(view)
                        onCellTap(idx)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (game.boardSize == 5) 2.dp else 10.dp)
                )

                // Reaction bubble overlay
                activeReactionBubble?.let { (sender, emoji) ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (colors.isDark) Color(0xE618181B) else Color(0xF5FFFFFF),
                        border = BorderStroke(1.dp, cardBorder),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(text = emoji, fontSize = 18.sp)
                            Text(
                                text = sender,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = tokens.inkPrimary
                            )
                        }
                    }
                }

                // ROUND_OVER crisp floating pill (auto-advances after 1.8s or tap Next Round)
                if (phase == TicTacToePhase.ROUND_OVER) {
                    val lastRound = game.roundHistory.lastOrNull { it.round == game.currentRound }
                    val roundText = when (lastRound?.winner?.uppercase()) {
                        "X" -> "+1 X"
                        "O" -> "+1 O"
                        else -> "ROUND DRAW"
                    }
                    val pillAccent = when (lastRound?.winner?.uppercase()) {
                        "X" -> xColor
                        "O" -> oColor
                        else -> tokens.inkSecondary
                    }
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = if (colors.isDark) Color(0xF2141416) else Color(0xFAFFFFFF),
                        border = BorderStroke(1.5.dp, pillAccent.copy(alpha = 0.7f)),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp)
                            .testTag("ttt_round_over_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .background(pillAccent, CircleShape)
                            )
                            Column {
                                Text(
                                    text = "$roundText  •  RD ${game.currentRound}/${game.totalRounds}",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = DotoDisplayFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = tokens.inkPrimary
                                )
                                Text(
                                    text = "Score X ${game.xWins} – ${game.oWins} O (${game.draws} D)",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = GeistMonoFontFamily,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = tokens.inkSecondary
                                )
                            }
                            Surface(
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    onAdvanceRound()
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (colors.isDark) Color.White else Color(0xFF141416),
                                modifier = Modifier.heightIn(min = 40.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                ) {
                                    Text(
                                        text = "Next Round",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (colors.isDark) Color(0xFF0B0B0D) else Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Slim Bottom Action Dock (Offer Draw / Resign / Quick Emoji Tray)
            Column(modifier = Modifier.fillMaxWidth()) {
                AnimatedVisibility(
                    visible = showEmojiTray && !isSolo,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(inactiveTray)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        TTT_REACTION_EMOJIS.forEach { emoji ->
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        FeedbackManager.playEmojiPop()
                                        onSendReaction(emoji)
                                        showEmojiTray = false
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = emoji, fontSize = 20.sp)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!isSolo) {
                            Surface(
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    onOfferDraw()
                                },
                                enabled = pendingOffer == null && !isSeriesOver,
                                shape = RoundedCornerShape(12.dp),
                                color = inactiveTray,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 42.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                ) {
                                    Icon(Icons.Rounded.Handshake, null, tint = tokens.inkPrimary, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Offer Draw",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = tokens.inkPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                        } else {
                            // Turn indicator pill in Solo
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = inactiveTray,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 42.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(activeAccent, CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (uiState.isAiThinking) "Bot thinking…" else "Your turn (X)",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = GeistMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = tokens.inkPrimary
                                    )
                                }
                            }
                        }

                        Surface(
                            onClick = {
                                FeedbackManager.playUiTap()
                                onOfferResign()
                            },
                            enabled = (isSolo || pendingOffer == null) && !isSeriesOver,
                            shape = RoundedCornerShape(12.dp),
                            color = tokens.nothingRedDim,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 42.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            ) {
                                Icon(Icons.Rounded.Flag, null, tint = tokens.nothingRed, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isSolo) "End Series" else "Resign Series",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = tokens.nothingRed,
                                    maxLines = 1
                                )
                            }
                        }

                        if (!isSolo) {
                            Surface(
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    showEmojiTray = !showEmojiTray
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = inactiveTray,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.EmojiEmotions, null, tint = tokens.inkPrimary, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Video bubbles overlay (Agora coexistence)
        if (!isSolo) {
            GameVideoBubblesOverlay(
                gameKey = "tictactoe",
                participants = remember(voicePlayers) {
                    voicePlayers.map { vp ->
                        GameVideoParticipantMeta(
                            uid = vp.uid,
                            displayName = vp.name,
                            ringColor = vp.accentColor
                        )
                    }
                },
                onToggleRemoteMute = { targetUid -> VoiceCallManager.toggleLocalMute(targetUid) }
            )
        }

        // Final Series Result Overlay (After Round N of N / Draw / Resign)
        if (isSeriesOver) {
            SeriesResultOverlay(
                room = room,
                summary = seriesSummary,
                xPlayer = xPlayer,
                oPlayer = oPlayer,
                xColor = xColor,
                oColor = oColor,
                savedMatchId = uiState.lastSavedMatchId,
                onRematch = { onRematchSeries(null, null, null) },
                onOpenChangeSetLength = { showSetLengthDialog = true },
                onOpenAnalysis = { matchId -> onOpenAnalysis(matchId) },
                onLeave = onLeaveRoom
            )

            VictoryConfettiCannon(
                triggerKey = "ttt_${roomCode}_${game.rematchNonce}_${seriesSummary.winnerSymbol}",
                style = ConfettiStyle.GRAND_VICTORY,
                isBigWin = !seriesSummary.isTied,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Room DJ / Voice / Player Action Sheets
        if (showRoomDjSheet) {
            RoomDjSheet(
                djUsername = currentUserName.ifBlank { "Player" },
                roomDjState = if (isInVoice) roomDjState else null,
                palette = djPalette,
                onDismiss = { showRoomDjSheet = false }
            )
        }

        if (showVoiceControlSheet) {
            GameVoiceControlSheet(
                channelId = voiceChannelId,
                players = voicePlayers,
                isRoomHost = isRoomHost,
                onDismiss = { showVoiceControlSheet = false }
            )
        }

        selectedPlayerForAction?.let { target ->
            GamePlayerActionSheet(
                player = target,
                channelId = if (isSolo) null else voiceChannelId,
                isInVoice = isInVoice,
                isRoomHost = isRoomHost,
                onDismiss = { selectedPlayerForAction = null }
            )
        }

        // Modern Floating Room Chat Sheet with live Typing & In Chat presence
        if (showChatDrawer && !isSolo) {
            val modernMessages = remember(room.chat, room.players) {
                room.chat.map { m ->
                    val sender = room.players[m.senderUid]
                    val isRemoteMedia = m.stickerId.startsWith("http://") || m.stickerId.startsWith("https://")
                    ModernRoomChatMessage(
                        id = m.id,
                        senderUid = m.senderUid,
                        senderName = m.senderName.ifBlank { sender?.bestName ?: "Player" },
                        text = m.text,
                        stickerId = if (isRemoteMedia) "" else m.stickerId,
                        mediaUrl = if (isRemoteMedia) m.stickerId else "",
                        timestampMs = m.timestamp,
                        isSystem = m.isSystem,
                        accentColorHex = sender?.colorHex.orEmpty(),
                        photoUrl = sender?.avatarUrl.orEmpty()
                    )
                }
            }
            ModernRoomChatSheet(
                messages = modernMessages,
                currentUserId = currentUserId,
                quickTaunts = TTT_QUICK_BANTER,
                presenceSnapshot = chatPresence,
                playerCount = room.players.size,
                onDraftChanged = { chatPresenceManager?.onDraftChanged(it) },
                onClearTyping = { chatPresenceManager?.clearTyping() },
                onSetInChat = { chatPresenceManager?.setInChat(it) },
                onSendMessage = { text -> onSendChatMessage(text, "") },
                onSendGif = { media -> onSendChatMessage("", media.removePrefix("sticker://")) },
                gifUploadChatId = "ttt_chat",
                onDismiss = { showChatDrawer = false },
                sheetTestTag = "ttt_chat_overlay"
            )
        }
    }

    if (showSetLengthDialog) {
        var pickedLen by remember { mutableStateOf(TicTacToeSeriesLength.fromInt(game.totalRounds)) }
        var pickedSize by remember { mutableStateOf(game.boardSizeEnum) }
        var pickedWin by remember { mutableIntStateOf(game.winLength) }
        AlertDialog(
            onDismissRequest = { showSetLengthDialog = false },
            containerColor = tokens.surfaceCard,
            title = {
                Text(
                    "Change Series Format",
                    fontFamily = DotoDisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = tokens.inkPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("BOARD SIZE", fontFamily = GeistMonoFontFamily, style = MaterialTheme.typography.labelSmall, color = tokens.inkSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TicTacToeBoardSize.entries.forEach { sz ->
                            val sel = pickedSize == sz
                            Surface(
                                onClick = {
                                    pickedSize = sz
                                    pickedWin = sz.defaultWinLength
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (sel) (if (colors.isDark) Color.White else Color(0xFF141416)) else inactiveTray,
                                modifier = Modifier.weight(1f).heightIn(min = 42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        sz.shortBadge,
                                        color = if (sel) (if (colors.isDark) Color.Black else Color.White) else tokens.inkPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                    if (pickedSize == TicTacToeBoardSize.FIVE) {
                        Text("WIN LENGTH", fontFamily = GeistMonoFontFamily, style = MaterialTheme.typography.labelSmall, color = tokens.inkSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(4, 5, 3).forEach { wLen ->
                                val sel = pickedWin == wLen
                                Surface(
                                    onClick = { pickedWin = wLen },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (sel) (if (colors.isDark) Color.White else Color(0xFF141416)) else inactiveTray,
                                    modifier = Modifier.weight(1f).heightIn(min = 40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            "$wLen row",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (sel) (if (colors.isDark) Color.Black else Color.White) else tokens.inkPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Text("SET LENGTH", fontFamily = GeistMonoFontFamily, style = MaterialTheme.typography.labelSmall, color = tokens.inkSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TicTacToeSeriesLength.entries.forEach { lenOpt ->
                            val sel = pickedLen == lenOpt
                            Surface(
                                onClick = { pickedLen = lenOpt },
                                shape = RoundedCornerShape(10.dp),
                                color = if (sel) (if (colors.isDark) Color.White else Color(0xFF141416)) else inactiveTray,
                                modifier = Modifier.weight(1f).heightIn(min = 40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        lenOpt.label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = GeistMonoFontFamily, fontWeight = FontWeight.Bold),
                                        color = if (sel) (if (colors.isDark) Color.Black else Color.White) else tokens.inkPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSetLengthDialog = false
                        onRematchSeries(pickedLen, pickedSize, pickedWin)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.nothingRed)
                ) {
                    Text("Start New Series", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSetLengthDialog = false }) {
                    Text("Cancel", color = tokens.inkSecondary)
                }
            }
        )
    }

    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            containerColor = tokens.surfaceCard,
            title = { Text("Leave Tic Tac Toe?", color = tokens.inkPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (isSolo) "Your current Solo series progress will be closed."
                    else "You can rejoin this room while it remains active.",
                    color = tokens.inkSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaveDialog = false
                        onLeaveRoom()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.nothingRed)
                ) { Text("Leave", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }) { Text("Stay", color = tokens.inkSecondary) }
            }
        )
    }
}

@Composable
private fun SeriesScoreboardCard(
    room: TicTacToeRoom,
    xPlayer: TicTacToePlayer?,
    oPlayer: TicTacToePlayer?,
    xColor: Color,
    oColor: Color,
    turnProgress: Float,
    isAiThinking: Boolean,
    cardBg: Color,
    cardBorder: Color,
    inactiveTray: Color
) {
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(colors.isDark)
    val game = room.game
    val isXTurn = game.turnEnum == TicTacToeSymbol.X && game.phaseEnum == TicTacToePhase.PLAYING
    val isOTurn = game.turnEnum == TicTacToeSymbol.O && game.phaseEnum == TicTacToePhase.PLAYING
    val historyByRound = remember(game.roundHistory) { game.roundHistory.associateBy { it.round } }
    val stripState = rememberLazyListState()

    LaunchedEffect(game.currentRound) {
        val target = (game.currentRound - 2).coerceAtLeast(0)
        runCatching { stripState.animateScrollToItem(target) }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cardBg,
        border = BorderStroke(1.dp, cardBorder),
        shadowElevation = if (colors.isDark) 0.dp else 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Row: ROUND X / N + rule badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ROUND ${game.currentRound.coerceAtMost(game.totalRounds)} / ${game.totalRounds}",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = DotoDisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = tokens.inkPrimary
                )
                Spacer(modifier = Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tokens.nothingRedDim
                ) {
                    Text(
                        text = "${game.boardSize}×${game.boardSize} • ${game.winLength}-IN-ROW",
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

            // Segmented Round Progress Strip (scrolls cleanly for 20-25 rounds!)
            LazyRow(
                state = stripState,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items((1..game.totalRounds).toList(), key = { it }) { rNum ->
                    val rec = historyByRound[rNum]
                    val isCurrent = rNum == game.currentRound && !game.phaseEnum.isSeriesOver
                    val pipColor = when (rec?.winner?.uppercase()) {
                        "X" -> xColor
                        "O" -> oColor
                        "DRAW" -> tokens.inkTertiary
                        else -> if (isCurrent) tokens.nothingRed else Color.Transparent
                    }
                    val borderCol = when {
                        rec != null -> pipColor
                        isCurrent -> tokens.nothingRed
                        else -> cardBorder
                    }
                    Box(
                        modifier = Modifier
                            .width(if (game.totalRounds <= 10) 24.dp else 18.dp)
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (rec != null) pipColor else if (isCurrent) pipColor.copy(alpha = 0.28f) else Color.Transparent)
                            .border(1.dp, borderCol, RoundedCornerShape(4.dp))
                    )
                }
            }

            // Side-by-side X Wins | Draws | O Wins with synced timer ring on active turn
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlayerScoreTile(
                    symbol = "X",
                    name = xPlayer?.bestName ?: "Player X",
                    wins = game.xWins,
                    accent = xColor,
                    isActive = isXTurn,
                    timerProgress = if (isXTurn) turnProgress else 1f,
                    bg = inactiveTray,
                    borderDefault = cardBorder,
                    modifier = Modifier.weight(1f)
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(inactiveTray)
                        .padding(vertical = 8.dp)
                ) {
                    Text(
                        text = "${game.draws}",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = tokens.inkPrimary
                    )
                    Text(
                        text = "DRAW",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontSize = 9.sp
                        ),
                        color = tokens.inkSecondary
                    )
                }
                PlayerScoreTile(
                    symbol = "O",
                    name = if (isAiThinking) "Thinking…" else (oPlayer?.bestName ?: "Player O"),
                    wins = game.oWins,
                    accent = oColor,
                    isActive = isOTurn,
                    timerProgress = if (isOTurn) turnProgress else 1f,
                    bg = inactiveTray,
                    borderDefault = cardBorder,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PlayerScoreTile(
    symbol: String,
    name: String,
    wins: Int,
    accent: Color,
    isActive: Boolean,
    timerProgress: Float,
    bg: Color,
    borderDefault: Color,
    modifier: Modifier = Modifier
) {
    val tokens = nothingTokensFor(MorganTheme.colors.isDark)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(if (isActive) 1.5.dp else 1.dp, if (isActive) accent else borderDefault),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 2.5.dp.toPx()
                    drawCircle(
                        color = borderDefault.copy(alpha = 0.55f),
                        style = Stroke(width = stroke)
                    )
                    if (isActive) {
                        drawArc(
                            color = accent,
                            startAngle = -90f,
                            sweepAngle = 360f * timerProgress.coerceIn(0f, 1f),
                            useCenter = false,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                }
                Text(
                    text = symbol,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = DotoDisplayFontFamily,
                        fontWeight = FontWeight.Black
                    ),
                    color = accent
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$wins",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = GeistMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = tokens.inkPrimary
                )
            }
        }
    }
}

@Composable
private fun WaitingRoomRulesHeader(
    boardSize: TicTacToeBoardSize,
    winLength: Int,
    totalRounds: TicTacToeSeriesLength,
    isHost: Boolean,
    onSelectBoardSize: (TicTacToeBoardSize) -> Unit,
    onSelectWinLength: (Int) -> Unit,
    onSelectRounds: (TicTacToeSeriesLength) -> Unit
) {
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(colors.isDark)
    val activeBg = if (colors.isDark) Color.White else Color(0xFF141416)
    val activeFg = if (colors.isDark) Color.Black else Color.White
    val idleBg = if (colors.isDark) Color(0xFF1A1A1E) else Color(0xFFEAEAE3)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TicTacToeBoardSize.entries.forEach { sz ->
                val sel = boardSize == sz
                Surface(
                    onClick = { if (isHost) onSelectBoardSize(sz) },
                    enabled = isHost,
                    shape = RoundedCornerShape(10.dp),
                    color = if (sel) activeBg else idleBg,
                    modifier = Modifier.weight(1f).heightIn(min = 38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            sz.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (sel) activeFg else tokens.inkSecondary
                        )
                    }
                }
            }
        }
        if (boardSize == TicTacToeBoardSize.FIVE) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(4, 5, 3).forEach { wLen ->
                    val sel = winLength == wLen
                    Surface(
                        onClick = { if (isHost) onSelectWinLength(wLen) },
                        enabled = isHost,
                        shape = RoundedCornerShape(10.dp),
                        color = if (sel) activeBg else idleBg,
                        modifier = Modifier.weight(1f).heightIn(min = 36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                "$wLen-in-row",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (sel) activeFg else tokens.inkSecondary
                            )
                        }
                    }
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            TicTacToeSeriesLength.entries.forEach { lenOpt ->
                val sel = totalRounds == lenOpt
                Surface(
                    onClick = { if (isHost) onSelectRounds(lenOpt) },
                    enabled = isHost,
                    shape = RoundedCornerShape(10.dp),
                    color = if (sel) activeBg else idleBg,
                    modifier = Modifier.weight(1f).heightIn(min = 36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            "${lenOpt.rounds} Rd",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (sel) activeFg else tokens.inkSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SeriesResultOverlay(
    room: TicTacToeRoom,
    summary: TicTacToeSeriesSummary,
    xPlayer: TicTacToePlayer?,
    oPlayer: TicTacToePlayer?,
    xColor: Color,
    oColor: Color,
    savedMatchId: String?,
    onRematch: () -> Unit,
    onOpenChangeSetLength: () -> Unit,
    onOpenAnalysis: (String) -> Unit,
    onLeave: () -> Unit
) {
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(colors.isDark)
    val game = room.game
    val championName = when {
        summary.isTied -> "Exact Tie"
        summary.winnerSymbol == "X" -> xPlayer?.bestName ?: "Player X"
        else -> oPlayer?.bestName ?: "Player O"
    }
    val winnerAccent = when {
        summary.isTied -> tokens.inkSecondary
        summary.winnerSymbol == "X" -> xColor
        else -> oColor
    }
    var inspectedRound by remember(game.rematchNonce) { mutableStateOf<TicTacToeRoundRecord?>(null) }
    val inactiveTray = if (colors.isDark) Color(0xFF1A1A1E) else Color(0xFFEAEAE3)
    val cardBorder = if (colors.isDark) tokens.hairline else Color(0xFFD4D4CC)
    val activeBg = if (colors.isDark) Color.White else Color(0xFF141416)
    val activeFg = if (colors.isDark) Color(0xFF0B0B0D) else Color.White

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (colors.isDark) 0.72f else 0.34f))
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = tokens.surfaceCard,
            border = BorderStroke(1.5.dp, winnerAccent.copy(alpha = 0.6f)),
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ttt_series_result_card")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = winnerAccent.copy(alpha = 0.14f),
                    modifier = Modifier.size(62.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = winnerAccent,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (summary.isTied) "TIED SERIES" else "SERIES CHAMPION",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = DotoDisplayFontFamily,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.6.sp
                        ),
                        color = tokens.inkPrimary
                    )
                    Text(
                        text = championName,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = winnerAccent
                    )
                    Text(
                        text = "${game.boardSize}×${game.boardSize} • ${game.winLength}-IN-ROW • ${game.totalRounds} MATCHES",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = GeistMonoFontFamily),
                        color = tokens.inkSecondary
                    )
                }

                // Final score banner
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = inactiveTray,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp, horizontal = 12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("X", fontFamily = DotoDisplayFontFamily, color = xColor, fontWeight = FontWeight.Bold)
                            Text(
                                "${summary.xWins}",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = GeistMonoFontFamily,
                                    fontWeight = FontWeight.Black,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = tokens.inkPrimary
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("DRAWS", fontFamily = GeistMonoFontFamily, style = MaterialTheme.typography.labelSmall, color = tokens.inkSecondary)
                            Text(
                                "${summary.draws}",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = GeistMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = tokens.inkSecondary
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("O", fontFamily = DotoDisplayFontFamily, color = oColor, fontWeight = FontWeight.Bold)
                            Text(
                                "${summary.oWins}",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = GeistMonoFontFamily,
                                    fontWeight = FontWeight.Black,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = tokens.inkPrimary
                            )
                        }
                    }
                }

                // Compact metrics strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ResultStatPill("STREAK", "${summary.longestStreakOverall}", "Best run", inactiveTray, cardBorder)
                    ResultStatPill(
                        "QUICKEST",
                        if (summary.quickestWinMoves > 0) "${summary.quickestWinMoves} mv" else "—",
                        summary.quickestWinSymbol.ifBlank { "None" },
                        inactiveTray,
                        cardBorder
                    )
                    ResultStatPill("X 1ST WIN", "${summary.xOpenerWinRatePct}%", "${summary.xOpenerWins}/${summary.xOpenerGames}", inactiveTray, cardBorder)
                    ResultStatPill("O 1ST WIN", "${summary.oOpenerWinRatePct}%", "${summary.oOpenerWins}/${summary.oOpenerGames}", inactiveTray, cardBorder)
                }

                // Interactive R1..RN mini-strip
                if (game.roundHistory.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "ROUND-BY-ROUND (TAP TO INSPECT)",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = GeistMonoFontFamily),
                            color = tokens.inkSecondary
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(game.roundHistory.sortedBy { it.round }, key = { it.round }) { rec ->
                                val badgeColor = when (rec.winner.uppercase()) {
                                    "X" -> xColor
                                    "O" -> oColor
                                    else -> tokens.inkTertiary
                                }
                                val isSelected = inspectedRound?.round == rec.round
                                Surface(
                                    onClick = { inspectedRound = if (isSelected) null else rec },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) badgeColor else inactiveTray,
                                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.7f)),
                                    modifier = Modifier.heightIn(min = 38.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 10.dp)
                                    ) {
                                        val isLightBadge = (0.299f * badgeColor.red + 0.587f * badgeColor.green + 0.114f * badgeColor.blue) > 0.6f
                                        Text(
                                            text = "R${rec.round}:${if (rec.winner == "DRAW") "D" else rec.winner}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = GeistMonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = if (isSelected) (if (isLightBadge) Color(0xFF0B0B0D) else Color.White) else tokens.inkPrimary
                                        )
                                    }
                                }
                            }
                        }
                        inspectedRound?.let { rec ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = inactiveTray,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Round ${rec.round} • ${if (rec.winner == "DRAW") "Draw" else "${rec.winner} won"} in ${rec.moves} moves • Opener: ${rec.starter}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = GeistMonoFontFamily),
                                    color = tokens.inkPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }

                // Actions: Rematch, Change Set Length, View Analysis, Back to Lobby
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            onRematch()
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = activeBg,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Replay, null, tint = activeFg, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Rematch Series", fontWeight = FontWeight.Bold, color = activeFg)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            onClick = {
                                FeedbackManager.playUiTap()
                                onOpenChangeSetLength()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = inactiveTray,
                            border = BorderStroke(1.dp, cardBorder),
                            modifier = Modifier.weight(1f).heightIn(min = 46.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
                                Icon(Icons.Rounded.Tune, null, tint = tokens.inkPrimary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Set Length", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = tokens.inkPrimary, maxLines = 1)
                            }
                        }
                        if (!savedMatchId.isNullOrBlank()) {
                            Surface(
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    onOpenAnalysis(savedMatchId)
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = tokens.nothingRedDim,
                                border = BorderStroke(1.dp, tokens.nothingRed.copy(alpha = 0.45f)),
                                modifier = Modifier.weight(1f).heightIn(min = 46.dp)
                            ) {
                                Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
                                    Icon(Icons.Rounded.Assessment, null, tint = tokens.nothingRed, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("View Analysis", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = tokens.nothingRed, maxLines = 1)
                                }
                            }
                        }
                    }
                    TextButton(
                        onClick = onLeave,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Icon(Icons.Rounded.Close, null, tint = tokens.inkSecondary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Back to Games Hub", color = tokens.inkSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultStatPill(
    label: String,
    value: String,
    sub: String,
    bg: Color,
    border: Color
) {
    val tokens = nothingTokensFor(MorganTheme.colors.isDark)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontFamily = GeistMonoFontFamily, fontSize = 9.sp), color = tokens.inkSecondary)
            Text(value, style = MaterialTheme.typography.titleSmall.copy(fontFamily = GeistMonoFontFamily, fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum"), color = tokens.inkPrimary)
            Text(sub, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = tokens.inkTertiary)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TicTacToeInviteFriendSheet(
    roomCode: String,
    metaLabel: String,
    currentUserId: String,
    availableChats: List<ChatRoom>,
    directoryUsers: List<UserProfile>,
    onInviteUser: (targetUid: String) -> Unit,
    onInviteChat: (chatId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(colors.isDark)
    val friends = remember(directoryUsers, currentUserId) {
        directoryUsers.filter { (it.uid.ifBlank { it.id }) != currentUserId && !it.hiddenFromWorld }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tokens.surfaceCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Invite Friends · TTT #$roomCode",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = DotoDisplayFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = tokens.inkPrimary
            )
            Text(
                text = metaLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = GeistMonoFontFamily),
                color = tokens.inkSecondary
            )
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
            ) {
                items(friends.take(25), key = { it.uid.ifBlank { it.id } }) { user ->
                    val targetUid = user.uid.ifBlank { user.id }
                    val matchingDm = availableChats.firstOrNull { !it.isGroup && targetUid in it.participantIds }
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            onInviteUser(targetUid)
                            if (matchingDm != null) {
                                onInviteChat(matchingDm.id)
                            }
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (colors.isDark) Color(0xFF1A1A1E) else Color(0xFFEAEAE3),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MorganSquircleAvatar(
                                name = user.displayName.ifBlank { user.username },
                                photoUrl = user.photoURL,
                                size = 36.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = user.displayName.ifBlank { user.username },
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = tokens.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (user.username.isNotBlank()) {
                                    Text(
                                        text = "@${user.username}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.inkSecondary
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send invite",
                                tint = tokens.nothingRed,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
