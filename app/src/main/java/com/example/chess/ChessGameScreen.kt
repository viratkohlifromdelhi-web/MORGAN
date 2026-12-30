package com.example.chess

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ChatRoom
import com.example.data.FeedbackManager
import com.example.data.UserProfile
import com.example.data.VoiceCallManager
import com.example.data.feedback.FeedbackEvent
import com.example.data.feedback.FeedbackEventKind
import com.example.data.feedback.FeedbackOrigin
import com.example.games.GameHaptics
import com.example.games.GameChatPresenceManager
import com.example.games.GameChatPresenceSnapshot
import com.example.games.GameSoundEngine
import com.example.games.GameWaitingRoomView
import com.example.games.ModernRoomChatMessage
import com.example.games.ModernRoomChatSheet
import com.example.games.WaitingRoomChatMessage
import com.example.games.WaitingRoomSeat
import com.example.games.resolveGameContactPrecedence
import com.example.games.tokenFResultReveal
import com.example.ui.components.GameOverflowAction
import com.example.ui.components.GamePlayerActionSheet
import com.example.ui.components.GameTopBar
import com.example.ui.components.GameVoiceControlSheet
import com.example.ui.components.GameVoicePlayer
import com.example.ui.components.MorganPillButton
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.components.MorganTonalCard
import com.example.ui.components.NothingMatrixLoader
import com.example.ui.components.RoomDjPalette
import com.example.ui.components.RoomDjSheet
import com.example.ui.components.VoiceAvatarMuteBadge
import com.example.ui.components.rememberIsPlayerSpeaking
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorganMotion
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.nothingTokensFor
import com.example.ui.theme.safeCutoutTopPadding
import com.example.ui.theme.withTabularDigits
import kotlinx.coroutines.flow.flowOf
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class PendingPromotion(
    val fromSquare: String,
    val toSquare: String
)

internal data class ChessEmojiCategory(
    val icon: String,
    val label: String,
    val emojis: List<String>
)

internal val CHESS_EMOJI_CATEGORIES: List<ChessEmojiCategory> = listOf(
    ChessEmojiCategory(
        icon = "♟️",
        label = "Chess",
        emojis = listOf(
            "♟️", "♞", "♝", "♜", "♛", "♚", "⚔️",
            "🏆", "👑", "🔥", "⚡", "💥", "🎯", "🧠",
            "💀", "⏱️", "⏳", "🤝", "🏳️", "🎉", "🛡️"
        )
    ),
    ChessEmojiCategory(
        icon = "😄",
        label = "Faces",
        emojis = listOf(
            "😀", "😄", "😁", "😂", "🤣", "😅", "😉",
            "😎", "😏", "😮", "😲", "😳", "🤯", "😱",
            "🤔", "🤨", "😤", "😢", "😭", "🫠", "😬",
            "😇", "🥳", "😴", "🤡", "🥶", "🥵", "🫡"
        )
    ),
    ChessEmojiCategory(
        icon = "👏",
        label = "Hands",
        emojis = listOf(
            "👏", "👍", "👎", "👌", "✌️", "🤞", "🫡",
            "🙌", "🙏", "💪", "👊", "🤜", "🤛", "🤝",
            "🫶", "👀", "☝️", "🤌", "🫰", "👋", "💯"
        )
    ),
    ChessEmojiCategory(
        icon = "❤️",
        label = "Vibes",
        emojis = listOf(
            "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤",
            "🤍", "💔", "✨", "🌟", "💫", "🚀", "🐐",
            "💎", "🍀", "🎲", "☕", "🍿", "🚨", "❗"
        )
    )
)

private data class ChessConfettiParticle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var rotation: Float,
    var vRot: Float,
    val width: Float,
    val height: Float,
    val color: Color
)

/**
 * Chess.com-inspired Friends-Only Chess Match & Waiting Room screen.
 *
 * - Full-width edge-to-edge `1:1` Tournament Green board (`0.dp` horizontal padding)
 * - Authoritative Firebase server-offset dual-clock engine (`ChessClockEngine`) ticking both sides in sync
 * - Supports `Unlimited`, `3+0`, `5+0`, `10+0`, `10+5`, and `20+5` with atomic Fischer increments
 * - Non-blocking half-height `ChessInGameChatSheet` with swipe/tap Quote-Reply & 4s incoming preview pill
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChessGameScreen(
    uiState: ChessUiState,
    currentUserId: String,
    currentUserName: String,
    availableChats: List<ChatRoom>,
    directoryUsers: List<UserProfile>,
    onMakeMove: (fromSquare: String, toSquare: String, promotionPiece: String?) -> Unit,
    onClaimTimeout: (ChessSide) -> Unit,
    onOfferDraw: () -> Unit,
    onRespondToDraw: (Boolean) -> Unit,
    onCancelPendingOffer: () -> Unit = {},
    onRespondToOffer: (Boolean) -> Unit = onRespondToDraw,
    onResign: () -> Unit,
    onClearError: () -> Unit = {},
    onRequestRematch: () -> Unit,
    onSendReaction: (String) -> Unit,
    onUpdateWaitingTimeControl: (ChessTimeControl) -> Unit = {},
    onSwapWaitingSides: () -> Unit = {},
    onStartWaitingMatch: () -> Unit = {},
    onSendChatMessage: (text: String, stickerId: String, replyTo: ChessChatMessage?) -> Unit,
    onSendDirectInvite: (targetUid: String) -> Unit,
    onSendInviteToChat: (chatId: String, roomCode: String) -> Unit,
    onLeaveRoom: () -> Unit,
    onMinimizeToChat: () -> Unit = onLeaveRoom,
    onPrepFinished: () -> Unit = {},
    modifier: Modifier = Modifier,
    onToggleLocalEvalBar: (Boolean) -> Unit = {},
    onToggleLocalAutoFlip: () -> Unit = {}
) {
    val colors = MorganTheme.colors
    val context = LocalContext.current
    val room = uiState.room
    val selectedTheme by ChessBoardThemePrefs.selectedTheme.collectAsStateWithLifecycle()
    val selectedTexture by ChessBoardThemePrefs.selectedTexture.collectAsStateWithLifecycle()
    val showLocalEvalBar by ChessAiPrefs.showLocalEvalBar.collectAsStateWithLifecycle()
    val soundEnabled by FeedbackManager.soundEnabled.collectAsStateWithLifecycle()
    val hapticsEnabled by FeedbackManager.hapticsEnabled.collectAsStateWithLifecycle()
    val voiceState by VoiceCallManager.state.collectAsStateWithLifecycle()
    val localDjState by VoiceCallManager.djState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        ChessClockEngine.ensureSyncStarted()
    }

    DisposableEffect(Unit) {
        onDispose {
            com.example.games.ScopedGameAssetLoader.release(com.example.games.MorganGameKind.CHESS)
        }
    }

    var showLeaveDialog by remember { mutableStateOf(false) }
    var showResignDialog by remember { mutableStateOf(false) }
    var showInviteSheet by remember { mutableStateOf(false) }
    var showChatSheet by remember { mutableStateOf(false) }
    var showRoomDjSheet by remember(room?.meta?.roomCode) { mutableStateOf(false) }
    var showVoiceControlSheet by remember(room?.meta?.roomCode) { mutableStateOf(false) }
    var selectedPlayerForAction by remember(room?.meta?.roomCode) { mutableStateOf<GameVoicePlayer?>(null) }
    var showEmojiTray by remember(room?.meta?.roomCode) { mutableStateOf(false) }
    var showFullEmojiPicker by remember(room?.meta?.roomCode) { mutableStateOf(false) }
    var selectedEmojiCategory by remember(room?.meta?.roomCode) { mutableIntStateOf(0) }
    var pendingReplyTarget by remember(room?.meta?.roomCode) { mutableStateOf<ChessChatMessage?>(null) }
    var manualFlipBoard by remember(room?.meta?.roomCode) { mutableStateOf(false) }
    var autoRotateLocal by remember(room?.meta?.roomCode) {
        mutableStateOf(room?.meta?.autoFlipLocal ?: true)
    }
    LaunchedEffect(room?.meta?.autoFlipLocal) {
        room?.meta?.autoFlipLocal?.let { autoRotateLocal = it }
    }
    var unreadChatCount by remember(room?.meta?.roomCode) { mutableIntStateOf(0) }
    var seenChatIds by remember(room?.meta?.roomCode) { mutableStateOf<Set<String>?>(null) }
    var activeSpeechPill by remember(room?.meta?.roomCode) { mutableStateOf<ChessChatMessage?>(null) }
    var activeReactionBubble by remember(room?.meta?.roomCode) { mutableStateOf<Pair<String, String>?>(null) }

    val hostKeyboardController = LocalSoftwareKeyboardController.current
    val hostFocusManager = LocalFocusManager.current
    val hostView = LocalView.current

    fun dismissHostKeyboardNow() {
        hostFocusManager.clearFocus(force = true)
        hostKeyboardController?.hide()
        val imm = hostView.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(hostView.windowToken, 0)
    }

    // Single active modal sheet hygiene
    fun openVoiceSheet() {
        dismissHostKeyboardNow()
        showRoomDjSheet = false
        showChatSheet = false
        selectedPlayerForAction = null
        showVoiceControlSheet = true
    }

    fun openDjSheet() {
        dismissHostKeyboardNow()
        showVoiceControlSheet = false
        showChatSheet = false
        selectedPlayerForAction = null
        showRoomDjSheet = true
    }

    fun openChatSheet(replyTarget: ChessChatMessage? = null) {
        showVoiceControlSheet = false
        showRoomDjSheet = false
        selectedPlayerForAction = null
        pendingReplyTarget = replyTarget
        showChatSheet = true
    }

    fun openPlayerAction(target: GameVoicePlayer) {
        dismissHostKeyboardNow()
        showVoiceControlSheet = false
        showRoomDjSheet = false
        showChatSheet = false
        selectedPlayerForAction = target
    }

    val roomCode = room?.meta?.roomCode.orEmpty()
    val voiceChannelId = remember(roomCode) {
        VoiceCallManager.sanitizeChannelId("chess_${roomCode.uppercase()}")
    }
    val isInVoice = voiceState.isInChannel(voiceChannelId)
    val roomDjFlow = remember(voiceChannelId, roomCode) {
        if (roomCode.isNotBlank()) VoiceCallManager.observeChannelDjState(voiceChannelId)
        else flowOf(null)
    }
    val roomDjState by roomDjFlow.collectAsStateWithLifecycle(initialValue = null)
    val djPalette = RoomDjPalette.forCurrentTheme(isChatMidnight = false)

    LaunchedEffect(localDjState.toastMessage, showRoomDjSheet) {
        if (!showRoomDjSheet) {
            val msg = localDjState.toastMessage ?: return@LaunchedEffect
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            VoiceCallManager.clearDjToast()
        }
    }

    val presenceScope = rememberCoroutineScope()
    val isLocalPassAndPlayForPresence = room?.meta?.isLocalPassAndPlay == true
    val chatPresenceManager = remember(roomCode, currentUserId, isLocalPassAndPlayForPresence) {
        if (!isLocalPassAndPlayForPresence && roomCode.isNotBlank() && currentUserId.isNotBlank()) {
            GameChatPresenceManager(
                roomRoot = ChessRepository.ROOT_ROOMS,
                roomKey = roomCode.trim().uppercase(),
                selfUid = currentUserId,
                selfDisplayName = currentUserName.ifBlank { "Player" },
                selfColorHex = "",
                scope = presenceScope
            )
        } else {
            null
        }
    }
    LaunchedEffect(chatPresenceManager, currentUserName) {
        chatPresenceManager?.updateSelfProfile(
            displayName = currentUserName.ifBlank { "Player" },
            colorHex = ""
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

    LaunchedEffect(isInVoice) {
        FeedbackManager.setVoiceDucking(isInVoice)
    }
    DisposableEffect(voiceChannelId) {
        onDispose {
            if (VoiceCallManager.state.value.isInChannel(voiceChannelId)) {
                VoiceCallManager.leaveChannel()
                FeedbackManager.setVoiceDucking(false)
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            VoiceCallManager.joinChannel(
                channelId = voiceChannelId,
                contextLabel = "Chess #$roomCode",
                firebaseUid = currentUserId,
                displayName = currentUserName.ifBlank { "Player" },
                defaultSpeaker = true
            )
        } else {
            Toast.makeText(context, "Microphone permission is required for live voice.", Toast.LENGTH_SHORT).show()
        }
    }

    fun joinVoice() {
        FeedbackManager.playUiTap()
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            VoiceCallManager.joinChannel(
                channelId = voiceChannelId,
                contextLabel = "Chess #$roomCode",
                firebaseUid = currentUserId,
                displayName = currentUserName.ifBlank { "Player" },
                defaultSpeaker = true
            )
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    BackHandler {
        when {
            selectedPlayerForAction != null -> selectedPlayerForAction = null
            showVoiceControlSheet -> showVoiceControlSheet = false
            showRoomDjSheet -> showRoomDjSheet = false
            showEmojiTray -> {
                showFullEmojiPicker = false
                showEmojiTray = false
            }
            showChatSheet -> {
                dismissHostKeyboardNow()
                showChatSheet = false
                pendingReplyTarget = null
            }
            room != null && room.game.phaseEnum == ChessRoomStatus.PLAYING -> showLeaveDialog = true
            else -> onLeaveRoom()
        }
    }

    if (room == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(colors.canvas)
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
                    text = if (uiState.roomMissingConfirmed) "Chess room closed or unavailable." else "Loading Chess table…",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                MorganPillButton(text = "Back to Games", onClick = onLeaveRoom)
            }
        }
        return
    }

    if (room.game.phaseEnum == ChessRoomStatus.CLOSED) {
        Box(
            modifier = modifier.fillMaxSize().background(colors.canvas).safeCutoutTopPadding(extraTop = 10.dp).navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    room.meta.closedReason.ifBlank { "Chess room is closed." },
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                MorganPillButton(text = "Back to Games", onClick = onLeaveRoom)
            }
        }
        return
    }

    // Waiting Room — shared GameWaitingRoomView + live Host Time Control chips
    if (room.game.phaseEnum == ChessRoomStatus.WAITING) {
        val hostPlayer = room.players[room.meta.hostUid] ?: room.players.values.firstOrNull()
        val isHost = currentUserId == room.meta.hostUid
        val seats = remember(room.players, room.meta.hostUid) {
            room.players.values.sortedBy { it.joinedAt }.map { p ->
                WaitingRoomSeat(
                    uid = p.uid,
                    displayName = p.bestName,
                    avatarUrl = p.avatarUrl,
                    teamColor = if (p.sideEnum == ChessSide.WHITE) Color(0xFFE8D8C3) else Color(0xFF4AA97C),
                    isHost = p.uid == room.meta.hostUid,
                    badgeText = if (p.sideEnum == ChessSide.WHITE) "W" else "B"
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
        GameWaitingRoomView(
            gameTitle = "Chess Table",
            configPill = "Chess · ${room.meta.timeControlEnum.pillLabel} · ${selectedTheme.label}",
            roomCode = room.meta.roomCode,
            voiceChannelId = voiceChannelId,
            currentUserId = currentUserId,
            currentUserName = currentUserName,
            hostUid = room.meta.hostUid,
            hostName = hostPlayer?.bestName ?: "Host",
            maxPlayers = 2,
            seats = seats,
            messages = waitingMessages,
            autoStartsOnFull = false,
            isSideBySideChessMode = true,
            lastSeatChange = room.meta.lastSeatChange,
            onSwapChessSides = onSwapWaitingSides,
            onBack = onMinimizeToChat,
            onInviteFriends = { showInviteSheet = true },
            onSendMessage = { text, stickerId -> onSendChatMessage(text, stickerId, null) },
            onStartMatch = onStartWaitingMatch,
            onLeaveRoom = onLeaveRoom,
            extraHeaderContent = if (isHost) {
                {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(ChessTimeControl.entries, key = { it.wire }, contentType = { "time_control" }) { tc ->
                            val active = room.meta.timeControlEnum == tc
                            Surface(
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    onUpdateWaitingTimeControl(tc)
                                },
                                shape = CircleShape,
                                color = if (active) colors.primary.copy(alpha = 0.2f) else colors.surfaceElevated,
                                border = BorderStroke(
                                    width = if (active) 1.3.dp else 0.9.dp,
                                    color = if (active) colors.primary else colors.hairline.copy(alpha = 0.65f)
                                ),
                                modifier = Modifier.testTag("waiting_chess_tc_${tc.wire.lowercase()}")
                            ) {
                                Text(
                                    text = tc.pillLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    ),
                                    color = if (active) colors.primary else colors.textPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            } else null,
            modifier = modifier
        )

        if (showInviteSheet) {
            ChessInviteFriendSheet(
                roomCode = room.meta.roomCode,
                timeControlLabel = room.meta.timeControlEnum.pillLabel,
                currentUserId = currentUserId,
                availableChats = availableChats,
                directoryUsers = directoryUsers,
                onInviteUser = { targetUid ->
                    onSendDirectInvite(targetUid)
                    Toast.makeText(context, "Chess invite sent!", Toast.LENGTH_SHORT).show()
                },
                onInviteChat = { chatId ->
                    onSendInviteToChat(chatId, room.meta.roomCode)
                    Toast.makeText(context, "Invite sent to chat!", Toast.LENGTH_SHORT).show()
                },
                onDismiss = { showInviteSheet = false }
            )
        }
        return
    }

    // Active / Finished Match State
    val game = room.game
    val isLocalPassAndPlay = room.meta.isLocalPassAndPlay
    val isAiMatch = isLocalPassAndPlay && room.meta.isAiMatch
    val aiSideEnum = room.meta.aiSideEnum
    val isOnlinePvp = !isLocalPassAndPlay && roomCode.isNotBlank()
    val mySideOrNull = when {
        isAiMatch && aiSideEnum != null -> aiSideEnum.opposite
        isLocalPassAndPlay -> game.turnSideEnum
        else -> room.mySideOrNull(currentUserId)
    }
    val mySide = mySideOrNull ?: ChessSide.WHITE
    val activeSide = if (isLocalPassAndPlay && !isAiMatch) game.turnSideEnum else mySide
    val oppSide = activeSide.opposite
    val isPassAndPlay = isLocalPassAndPlay && !isAiMatch
    val isFlipped = when {
        isPassAndPlay -> manualFlipBoard
        isOnlinePvp -> (mySideOrNull == ChessSide.BLACK) xor manualFlipBoard
        else -> (mySide == ChessSide.BLACK) xor manualFlipBoard
    }
    val boardHitTestRotationDeg = if (isPassAndPlay && autoRotateLocal && game.turnSideEnum == ChessSide.BLACK) 180 else 0
    val animatedBoardRotationDeg by animateFloatAsState(
        targetValue = boardHitTestRotationDeg.toFloat(),
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "chess_board_auto_rotate"
    )
    val effectiveVisualFlipped = if (boardHitTestRotationDeg == 180) !isFlipped else isFlipped
    val topSide = if (effectiveVisualFlipped) ChessSide.WHITE else ChessSide.BLACK
    val bottomSide = topSide.opposite
    val topPlayer = room.playerForSide(topSide)
    val bottomPlayer = room.playerForSide(bottomSide)
    val oppPlayer = room.playerForSide(oppSide)
    val isMyTurn = game.phaseEnum == ChessRoomStatus.PLAYING && (
        when {
            isAiMatch && aiSideEnum != null -> game.turnSideEnum != aiSideEnum
            isLocalPassAndPlay -> true
            else -> mySideOrNull != null && game.turnSideEnum == mySideOrNull
        }
    )
    val canLocalPlayerMove = isMyTurn && !uiState.isMoveCommitInFlight && !(isAiMatch && uiState.isAiThinking)
    val isFinished = game.phaseEnum == ChessRoomStatus.FINISHED

    LaunchedEffect(uiState.errorMessage) {
        val msg = uiState.errorMessage?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        onClearError()
    }

    // Optional Move History Review Step-Back (null = Live position)
    var reviewPlyIndex by remember(roomCode, game.moveSeq) { mutableStateOf<Int?>(null) }
    val isReviewingHistory = reviewPlyIndex != null && reviewPlyIndex!! < game.fenHistory.lastIndex
    val displayedFen = remember(game.fen, game.fenHistory, reviewPlyIndex) {
        val idx = reviewPlyIndex
        if (idx != null && idx in game.fenHistory.indices && idx < game.fenHistory.lastIndex) {
            game.fenHistory[idx]
        } else {
            game.fen
        }
    }

    val boardPieces = remember(displayedFen) { ChessEngineHelper.getBoardPieces(displayedFen) }
    val materialSummary = remember(displayedFen) { ChessEngineHelper.computeCapturedAndMaterial(displayedFen) }
    val detectedOpening = remember(game.moveHistorySan) { ChessOpeningBook.identify(game.moveHistorySan) }

    // Fair-play guarantee: post-game engine evaluation runs ONLY after the match is finished!
    var reviewPositionEval by remember(roomCode, displayedFen, isFinished) { mutableStateOf<PositionEval?>(null) }
    var isReviewEvaluating by remember(roomCode, displayedFen, isFinished) { mutableStateOf(false) }
    LaunchedEffect(displayedFen, isFinished) {
        if (!isFinished) {
            reviewPositionEval = null
            isReviewEvaluating = false
            return@LaunchedEffect
        }
        isReviewEvaluating = true
        reviewPositionEval = ChessCloudAnalyzer.evaluateWithCloudFallback(
            fen = displayedFen,
            allowChessApi = true,
            localDepth = 3,
            localTimeMs = 150L
        )
        isReviewEvaluating = false
    }

    // Toggleable live Eval Bar strictly for offline Solo/Local matches (100% disabled in online PvP!)
    var localFallbackEval by remember(roomCode, displayedFen, isOnlinePvp, showLocalEvalBar) { mutableStateOf<PositionEval?>(null) }
    var isFallbackEvalRunning by remember(roomCode, displayedFen, isOnlinePvp, showLocalEvalBar) { mutableStateOf(false) }
    val effectiveLiveEval = if (isOnlinePvp) null else (uiState.liveLocalEval ?: localFallbackEval)
    LaunchedEffect(displayedFen, showLocalEvalBar, isOnlinePvp, isFinished, uiState.isAiThinking, uiState.liveLocalEval, uiState.isLiveEvalRunning) {
        if (isOnlinePvp || !showLocalEvalBar || isFinished || uiState.isAiThinking || uiState.isLiveEvalRunning) {
            isFallbackEvalRunning = false
            return@LaunchedEffect
        }
        if (uiState.liveLocalEval != null) {
            isFallbackEvalRunning = false
            return@LaunchedEffect
        }
        isFallbackEvalRunning = true
        val res = ChessAi.findBestMove(
            fen = displayedFen,
            difficulty = ChessAiDifficulty.CLUB,
            isOnlinePvp = false
        )
        localFallbackEval = res?.toPositionEval()
        isFallbackEvalRunning = false
    }

    // Track incoming chat messages for 4s floating preview pill & crisp unread count badge
    LaunchedEffect(room.chat) {
        val currentIds = room.chat.map { it.id }.toSet()
        val prevIds = seenChatIds
        seenChatIds = currentIds
        if (prevIds == null) return@LaunchedEffect
        val incoming = room.chat.filter {
            it.id !in prevIds && !it.isSystem && it.senderUid != currentUserId
        }
        if (incoming.isNotEmpty() && !showChatSheet) {
            unreadChatCount += incoming.size
            activeSpeechPill = incoming.last()
        }
    }
    LaunchedEffect(activeSpeechPill?.id) {
        if (activeSpeechPill != null) {
            delay(4_000L)
            activeSpeechPill = null
        }
    }
    LaunchedEffect(showChatSheet) {
        if (showChatSheet) {
            unreadChatCount = 0
            activeSpeechPill = null
        } else {
            dismissHostKeyboardNow()
        }
    }

    // Floating reaction toast
    val latestReaction = remember(room.reactions) {
        room.reactions.values.maxByOrNull { it.timestamp }
    }
    var lastReactionTs by remember(roomCode) { mutableLongStateOf(0L) }
    LaunchedEffect(latestReaction?.timestamp) {
        val r = latestReaction ?: return@LaunchedEffect
        if (r.timestamp > lastReactionTs && System.currentTimeMillis() - r.timestamp < 8_000L) {
            lastReactionTs = r.timestamp
            val senderName = room.players[r.uid]?.bestName ?: "Friend"
            activeReactionBubble = senderName to r.emoji
            FeedbackManager.playEmojiPop()
            delay(2_600L)
            activeReactionBubble = null
        }
    }

    // Smart 10s Pre-Game Prep Gate: protects Chess clocks until assets & both players are ready!
    var prepCompletedForMatch by remember(roomCode, room.meta.createdAt, game.moveSeq == 0) {
        mutableStateOf(game.moveSeq > 0)
    }
    val isPrepActive = game.phaseEnum == ChessRoomStatus.PLAYING && game.moveSeq == 0 && !prepCompletedForMatch

    // Authoritative Server-Offset Dual-Clock 100ms Ticker (paused cleanly while Smart Prep is active!)
    val serverOffsetMs by ChessClockEngine.serverTimeOffsetMs.collectAsStateWithLifecycle()
    var nowServerMs by remember { mutableLongStateOf(ChessClockEngine.nowServerMs()) }
    var timeoutClaimedForSeq by remember(roomCode) { mutableIntStateOf(-1) }
    val tc = room.meta.timeControlEnum

    LaunchedEffect(game.phase, game.moveSeq, game.effectiveTurnStartedAt, game.turnSide, room.meta.timeControl, serverOffsetMs, isPrepActive) {
        nowServerMs = ChessClockEngine.nowServerMs()
        if (!isPrepActive && game.phaseEnum == ChessRoomStatus.PLAYING && !(game.isUnlimited || tc.isUnlimited)) {
            while (true) {
                val currentServer = ChessClockEngine.nowServerMs()
                nowServerMs = currentServer
                val snap = ChessClockEngine.computeLiveClocks(game, tc, currentServer)
                val timedOut = snap.timedOutSide
                if (timedOut != null && timeoutClaimedForSeq != game.moveSeq) {
                    timeoutClaimedForSeq = game.moveSeq
                    onClaimTimeout(timedOut)
                }
                val activeMs = if (snap.activeTurn == ChessSide.WHITE) snap.whiteMs else snap.blackMs
                delay(if (activeMs in 1L..20_000L) 100L else 500L)
            }
        }
    }

    val clockSnapshot = remember(
        game.whiteTimeMs,
        game.blackTimeMs,
        game.turnSide,
        game.effectiveTurnStartedAt,
        game.phase,
        game.isUnlimited,
        tc,
        nowServerMs,
        isPrepActive
    ) {
        if (isPrepActive) {
            ChessClockSnapshot(
                whiteMs = game.whiteTimeMs.coerceAtLeast(0L),
                blackMs = game.blackTimeMs.coerceAtLeast(0L),
                isUnlimited = game.isUnlimited || tc.isUnlimited,
                activeTurn = game.turnSideEnum,
                isRunning = false,
                timedOutSide = null
            )
        } else {
            ChessClockEngine.computeLiveClocks(game, tc, nowServerMs)
        }
    }

    // Smooth 200ms glide animation + capture fade + Token G squash settle
    val reducedMotion = LocalReducedMotion.current
    val glideProgress = remember { Animatable(1f) }
    val settleScaleX = remember { Animatable(1f) }
    val settleScaleY = remember { Animatable(1f) }
    val captureOutAnim = remember { Animatable(0f) }
    val legalDotsPop = remember { Animatable(1f) }
    val selectedLiftAnim = remember { Animatable(0f) }

    var glideFromSq by remember(roomCode) { mutableStateOf<String?>(null) }
    var glideToSq by remember(roomCode) { mutableStateOf<String?>(null) }
    var glidePiece by remember(roomCode) { mutableStateOf<ChessPieceInfo?>(null) }
    var settleSq by remember(roomCode) { mutableStateOf<String?>(null) }
    var capturedGhostSq by remember(roomCode) { mutableStateOf<String?>(null) }
    var capturedGhostPiece by remember(roomCode) { mutableStateOf<ChessPieceInfo?>(null) }
    var previousBoardPieces by remember(roomCode) { mutableStateOf(boardPieces) }
    var glideRookFromSq by remember(roomCode) { mutableStateOf<String?>(null) }
    var glideRookToSq by remember(roomCode) { mutableStateOf<String?>(null) }
    var glideRookSide by remember(roomCode) { mutableStateOf<ChessSide?>(null) }
    val view = LocalView.current
    var lastAnimatedSeq by remember(roomCode) { mutableIntStateOf(game.moveSeq) }
    var lastLocalSfxMoveSeq by remember(roomCode) { mutableIntStateOf(-1) }

    LaunchedEffect(roomCode, context) {
        GameSoundEngine.warmUp(context)
        GameHaptics.warmUp(context)
        FeedbackManager.warmUpAudioMixer()
        FeedbackManager.initializeRoomRevision(roomCode, game.moveSeq.toLong())
    }

    LaunchedEffect(game.moveSeq) {
        val livePieces = ChessEngineHelper.getBoardPieces(game.fen)
        val prevSnapshot = previousBoardPieces
        previousBoardPieces = livePieces
        if (game.moveSeq < lastAnimatedSeq) {
            lastAnimatedSeq = game.moveSeq
            lastLocalSfxMoveSeq = -1
            FeedbackManager.resetRoomRevision(roomCode)
            return@LaunchedEffect
        }
        if (game.moveSeq > lastAnimatedSeq && game.lastMoveUci.length >= 4) {
            lastAnimatedSeq = game.moveSeq
            val from = game.lastMoveUci.substring(0, 2)
            val to = game.lastMoveUci.substring(2, 4)
            val moveEvent = game.lastMoveEvent
            val movedPiece = livePieces[to]
            val isLocalMove = if (game.lastMove?.byUid?.isNotBlank() == true) {
                game.lastMove.byUid == currentUserId
            } else {
                mySideOrNull != null && movedPiece?.side == mySideOrNull
            }
            val moveOrigin = if (isLocalMove) FeedbackOrigin.LOCAL else FeedbackOrigin.REMOTE
            val victimSquare = if (movedPiece?.type == ChessPieceType.PAWN && from[0] != to[0] &&
                prevSnapshot[to] == null) "${to[0]}${from[1]}" else to
            val victimPiece = prevSnapshot[victimSquare]?.takeIf { it.side != movedPiece?.side }

            fun dispatchMoveArrivalCue() {
                val alreadyPlayedLocally = game.moveSeq == lastLocalSfxMoveSeq
                if (!alreadyPlayedLocally) {
                    val isCap = moveEvent == "CAPTURE"
                    GameSoundEngine.play(
                        if (isCap) GameSoundEngine.GameSfxCue.TOKEN_CAPTURE else GameSoundEngine.GameSfxCue.CHESS_MOVE,
                        isRemote = !isLocalMove
                    )
                    if (isLocalMove) {
                        if (isCap) GameHaptics.onMajorEvent(view) else GameHaptics.onLineOrMove(view)
                    }
                } else {
                    lastLocalSfxMoveSeq = -1
                }
                if (moveEvent == "CHECK" && game.turnSideEnum == mySide) {
                    GameSoundEngine.play(GameSoundEngine.GameSfxCue.TURN_CHIME)
                    GameHaptics.onMajorEvent(view)
                }
                val resolved = resolveGameContactPrecedence(
                    isTerminalWin = moveEvent == "CHECKMATE" && game.winnerUid == currentUserId,
                    isTerminalDrawOrLoss = moveEvent == "CHECKMATE" && game.winnerUid != currentUserId,
                    isLocalCheck = (moveEvent == "CHECK" && game.turnSideEnum == mySide),
                    isCapture = moveEvent == "CAPTURE",
                    isSpecialLanding = moveEvent == "PROMOTION",
                    isRoutineLanding = true,
                    origin = moveOrigin
                )
                if (resolved != null) {
                    FeedbackManager.dispatch(
                        FeedbackEvent(
                            id = "chess_move_${roomCode}_${game.moveSeq}",
                            kind = resolved.eventKind,
                            origin = resolved.origin,
                            roomId = roomCode,
                            revision = game.moveSeq.toLong()
                        )
                    )
                }
            }

            if (reducedMotion) {
                glideFromSq = null
                glideToSq = null
                glidePiece = null
                glideRookFromSq = null
                glideRookToSq = null
                glideRookSide = null
                capturedGhostSq = null
                capturedGhostPiece = null
                settleSq = null
                dispatchMoveArrivalCue()
                return@LaunchedEffect
            }

            glideFromSq = from
            glideToSq = to
            glidePiece = movedPiece
            settleSq = null

            if (victimPiece != null) {
                capturedGhostSq = victimSquare
                capturedGhostPiece = victimPiece
            } else {
                capturedGhostSq = null
                capturedGhostPiece = null
            }

            if (moveEvent == "CASTLE" && movedPiece?.type == ChessPieceType.KING) {
                val (rFrom, rTo) = when (to) {
                    "g1" -> "h1" to "f1"
                    "c1" -> "a1" to "d1"
                    "g8" -> "h8" to "f8"
                    "c8" -> "a8" to "d8"
                    else -> null to null
                }
                glideRookFromSq = rFrom
                glideRookToSq = rTo
                glideRookSide = movedPiece.side
            } else {
                glideRookFromSq = null
                glideRookToSq = null
                glideRookSide = null
            }

            var soundFired = false
            try {
                glideProgress.snapTo(0f)
                kotlinx.coroutines.coroutineScope {
                    if (victimPiece != null) {
                        launch {
                            captureOutAnim.snapTo(1f)
                            delay(60L)
                            captureOutAnim.animateTo(0f, tween(110, easing = FastOutSlowInEasing))
                            capturedGhostSq = null
                            capturedGhostPiece = null
                        }
                    }
                    val glideDurationMs = if (movedPiece?.type == ChessPieceType.KNIGHT) 160 else 130
                    glideProgress.animateTo(1f, tween(glideDurationMs, easing = FastOutSlowInEasing)) {
                        if (!soundFired && value >= 0.85f) {
                            soundFired = true
                            dispatchMoveArrivalCue()
                        }
                    }
                }
            } finally {
                glideFromSq = null
                glideToSq = null
                glidePiece = null
                glideRookFromSq = null
                glideRookToSq = null
                glideRookSide = null
                capturedGhostSq = null
                capturedGhostPiece = null
            }

            if (!soundFired) dispatchMoveArrivalCue()

            // Token G crisp contact squash at landing (scaleX 1.035f, scaleY 0.965f at 28ms -> 1f at 80ms)
            settleSq = to
            kotlinx.coroutines.coroutineScope {
                launch {
                    settleScaleX.animateTo(1.035f, tween(28, easing = MorganMotion.ArriveEasing))
                    settleScaleX.animateTo(1f, tween(52, easing = MorganMotion.ArriveEasing))
                }
                launch {
                    settleScaleY.animateTo(0.965f, tween(28, easing = MorganMotion.ArriveEasing))
                    settleScaleY.animateTo(1f, tween(52, easing = MorganMotion.ArriveEasing))
                }
            }
            settleSq = null
        }
    }

    var lastCelebratedResult by remember(roomCode) { mutableStateOf("") }
    LaunchedEffect(game.phase, game.winnerUid, game.resultReason) {
        if (game.phaseEnum != ChessRoomStatus.FINISHED) lastCelebratedResult = ""
        val sig = "${game.phase}:${game.winnerUid}:${game.resultReason}"
        if (game.phaseEnum == ChessRoomStatus.FINISHED && sig != lastCelebratedResult) {
            lastCelebratedResult = sig
            if (game.lastMoveEvent != "CHECKMATE") {
                FeedbackManager.playVictoryFanfare(
                    matchResultId = "chess_res_${roomCode}_${game.moveSeq}",
                    isLocalWin = game.winnerUid == currentUserId
                )
            }
            com.example.history.MatchHistoryRecorder.saveChessFinish(
                room = room,
                savedByUid = currentUserId
            )
        }
    }

    var selectedSquare by remember(game.fen) { mutableStateOf<String?>(null) }
    var legalTargets by remember(game.fen) { mutableStateOf<List<LegalTarget>>(emptyList()) }
    var draggingSquare by remember(game.fen) { mutableStateOf<String?>(null) }
    var dragPointerOffset by remember(game.fen) { mutableStateOf(Offset.Zero) }
    var pendingPromotion by remember(game.fen) { mutableStateOf<PendingPromotion?>(null) }
    var boardSizePx by remember { mutableIntStateOf(0) }

    LaunchedEffect(selectedSquare, reducedMotion) {
        if (selectedSquare != null) {
            if (reducedMotion) {
                legalDotsPop.snapTo(1f)
                selectedLiftAnim.snapTo(1f)
            } else {
                kotlinx.coroutines.coroutineScope {
                    launch {
                        legalDotsPop.snapTo(0.25f)
                        legalDotsPop.animateTo(1f, tween(durationMillis = 85, easing = MorganMotion.ArriveEasing))
                    }
                    launch {
                        selectedLiftAnim.snapTo(0f)
                        selectedLiftAnim.animateTo(1f, tween(durationMillis = 85, easing = MorganMotion.ArriveEasing))
                    }
                }
            }
        } else {
            selectedLiftAnim.snapTo(0f)
        }
    }

    fun attemptMove(from: String, toRaw: String) {
        if (!canLocalPlayerMove) return
        val to = ChessEngineHelper.normalizeCastleDestination(game.fen, from, toRaw)
        val targets = if (from == selectedSquare && legalTargets.isNotEmpty()) {
            legalTargets
        } else {
            ChessEngineHelper.getLegalTargetsFrom(game.fen, from)
        }
        val matched = targets.firstOrNull { it.toSquare == to }
        if (matched == null) {
            FeedbackManager.playInvalidAction()
            return
        }
        selectedSquare = null
        legalTargets = emptyList()
        if (matched.isPromotion || ChessEngineHelper.isPawnPromotionMove(game.fen, from, to)) {
            GameHaptics.onTileHop(view)
            pendingPromotion = PendingPromotion(fromSquare = from, toSquare = to)
        } else {
            lastLocalSfxMoveSeq = game.moveSeq + 1
            // Submit move immediately before audio/haptic calls so input never waits on mixer/vibrator
            onMakeMove(from, to, null)
            val isCap = matched.isCapture
            presenceScope.launch {
                GameSoundEngine.play(
                    if (isCap) GameSoundEngine.GameSfxCue.TOKEN_CAPTURE
                    else GameSoundEngine.GameSfxCue.CHESS_MOVE
                )
            }
            if (isCap) GameHaptics.onMajorEvent(view) else GameHaptics.onLineOrMove(view)
        }
    }

    val checkPulseTransition = rememberInfiniteTransition(label = "chess_check_pulse")
    val checkPulseState = checkPulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(680, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "chess_check_alpha"
    )

    val moveListState = rememberLazyListState()
    LaunchedEffect(game.moveHistorySan.size) {
        if (game.moveHistorySan.isNotEmpty()) {
            val pairCount = (game.moveHistorySan.size + 1) / 2
            runCatching { moveListState.animateScrollToItem((pairCount - 1).coerceAtLeast(0)) }
        }
    }

    val pendingOffer = game.pendingOffer?.takeIf {
        it.isValid && game.phaseEnum == ChessRoomStatus.PLAYING
    }
    val localActorUidForOffers = if (isLocalPassAndPlay) {
        room.playerForSide(activeSide)?.uid ?: currentUserId
    } else {
        currentUserId
    }
    val myPendingOffer = pendingOffer?.takeIf { it.offeredByUid == localActorUidForOffers }
    val incomingOffer = pendingOffer?.takeIf { it.offeredByUid != localActorUidForOffers }

    // Toast notification when an offer is declined (seeded on initial room entry so old history never replays)
    var lastSeenOfferRespSeq by remember(roomCode) { mutableStateOf<String?>(null) }
    LaunchedEffect(roomCode, game.lastOfferResponse?.seq, game.lastOfferResponse?.status) {
        val resp = game.lastOfferResponse
        if (lastSeenOfferRespSeq == null) {
            lastSeenOfferRespSeq = resp?.seq.orEmpty()
            return@LaunchedEffect
        }
        if (resp != null && resp.seq.isNotBlank() && resp.seq != lastSeenOfferRespSeq) {
            lastSeenOfferRespSeq = resp.seq
            if (resp.status.equals("DECLINED", ignoreCase = true)) {
                val label = if (resp.type.equals("RESIGN", ignoreCase = true)) "resign" else "draw"
                val byName = resp.byName.ifBlank { oppPlayer?.bestName ?: "Opponent" }
                Toast.makeText(context, "$byName declined the $label offer", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val isRoomHost = currentUserId == room.meta.hostUid
    val voicePlayers = remember(room.players, room.meta.hostUid, currentUserId) {
        room.players.values.sortedBy { it.joinedAt }.map { p ->
            GameVoicePlayer(
                uid = p.uid,
                name = p.bestName,
                handle = p.username.ifBlank { p.bestName },
                photoUrl = p.avatarUrl,
                accentColor = if (p.sideEnum == ChessSide.WHITE) Color(0xFFE8D8C3) else Color(0xFF4AA97C),
                isSelf = p.uid == currentUserId,
                isHost = p.uid == room.meta.hostUid
            )
        }
    }
    LaunchedEffect(voicePlayers) {
        VoiceCallManager.registerRoomParticipantUids(voicePlayers.map { it.uid })
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .safeCutoutTopPadding(extraTop = 8.dp)
            .navigationBarsPadding()
    ) {
        // Zero outer horizontal padding so the 1:1 Chessboard spans 100% edge-to-edge!
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Unified 48.dp Zero-Clutter Top Utility Bar
            val chessTitleLabel = when {
                isAiMatch && clockSnapshot.isUnlimited -> "CHESS · AI ${room.meta.aiDifficultyEnum.label.uppercase()}"
                isAiMatch -> "CHESS · AI ${tc.label}"
                isLocalPassAndPlay && clockSnapshot.isUnlimited -> "CHESS · LOCAL ∞"
                isLocalPassAndPlay -> "CHESS · LOCAL ${tc.label}"
                clockSnapshot.isUnlimited -> "CHESS · ∞"
                else -> "CHESS · ${tc.label}"
            }
            val chessOverflowActions = remember(manualFlipBoard, autoRotateLocal, isPassAndPlay, selectedTheme, selectedTexture, showLocalEvalBar, isOnlinePvp) {
                buildList {
                    if (isPassAndPlay) {
                        add(
                            GameOverflowAction(
                                id = "chess_toggle_auto_rotate",
                                label = if (autoRotateLocal) "Rotation: Auto (Per Turn)" else "Rotation: Locked",
                                icon = if (autoRotateLocal) Icons.Rounded.ScreenRotation else Icons.Rounded.Lock,
                                onClick = {
                                    autoRotateLocal = !autoRotateLocal
                                    onToggleLocalAutoFlip()
                                }
                            )
                        )
                    }
                    add(
                        GameOverflowAction(
                            id = "chess_flip_board",
                            label = "Flip Board",
                            icon = Icons.Rounded.SwapVert,
                            onClick = { manualFlipBoard = !manualFlipBoard }
                        )
                    )
                    add(
                        GameOverflowAction(
                            id = "chess_cycle_texture",
                            label = "Surface: ${selectedTexture.label}",
                            icon = Icons.Rounded.Layers,
                            onClick = {
                                val textures = ChessBoardTexture.entries
                                val next = textures[(textures.indexOf(selectedTexture) + 1) % textures.size]
                                ChessBoardThemePrefs.selectTexture(context, next)
                                Toast.makeText(context, "Surface: ${next.label}", Toast.LENGTH_SHORT).show()
                            }
                        )
                    )
                    // Strict fair-play invariant: Eval Bar toggle only appears in offline Solo/Local matches.
                    if (!isOnlinePvp) {
                        add(
                            GameOverflowAction(
                                id = "chess_toggle_eval_bar",
                                label = if (showLocalEvalBar) "Eval Bar: On" else "Eval Bar: Off",
                                icon = Icons.Rounded.Analytics,
                                onClick = {
                                    val next = !showLocalEvalBar
                                    ChessAiPrefs.setShowLocalEvalBar(context, next)
                                    onToggleLocalEvalBar(next)
                                }
                            )
                        )
                    }
                }
            }
            GameTopBar(
                titleLabel = chessTitleLabel,
                voiceChannelId = if (isLocalPassAndPlay) null else voiceChannelId,
                voicePlayers = voicePlayers,
                isSoloMode = isLocalPassAndPlay,
                roomDjState = roomDjState,
                djPalette = djPalette,
                soundEnabled = soundEnabled,
                hapticsEnabled = hapticsEnabled,
                unreadChatCount = unreadChatCount,
                isAnyoneTypingInChat = chatPresence.isAnyoneTyping,
                inChatCount = chatPresence.inChatCount,
                onBack = {
                    if (game.phaseEnum == ChessRoomStatus.PLAYING) showLeaveDialog = true
                    else onLeaveRoom()
                },
                onJoinVoice = { joinVoice() },
                onOpenVoiceSheet = { openVoiceSheet() },
                onOpenRoomDj = { openDjSheet() },
                onOpenChat = { openChatSheet() },
                onOpenTheme = {
                    val themes = ChessBoardTheme.entries
                    val next = themes[(themes.indexOf(selectedTheme) + 1) % themes.size]
                    ChessBoardThemePrefs.selectTheme(context, next)
                    Toast.makeText(context, "Board: ${next.label}", Toast.LENGTH_SHORT).show()
                },
                onToggleSound = { FeedbackManager.setSoundEnabled(!soundEnabled) },
                onToggleHaptics = { FeedbackManager.setHapticsEnabled(!hapticsEnabled) },
                extraOverflowActions = chessOverflowActions,
                onLeaveMatch = {
                    if (game.phaseEnum == ChessRoomStatus.PLAYING) showLeaveDialog = true
                    else onLeaveRoom()
                },
                applyCutoutPadding = false,
                modifier = Modifier.padding(bottom = 4.dp)
            )

            // 2. Chess.com-Style Horizontal Move History Strip (34dp) with Step-Back / Live Jump
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .background(colors.surface.copy(alpha = 0.92f))
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (game.moveHistorySan.isEmpty()) {
                    Text(
                        text = when {
                            isAiMatch && uiState.isAiThinking -> "Morgan AI thinking…"
                            isAiMatch -> "Solo vs Morgan AI (${room.meta.aiDifficultyEnum.label}) · ${if (isMyTurn) "Your move" else "AI turn"}"
                            isLocalPassAndPlay -> "Local Pass & Play · ${activeSide.label} to move"
                            uiState.isMoveCommitInFlight -> "Syncing move… · #$roomCode"
                            isOnlinePvp && mySideOrNull == null -> "Loading your seat… · #$roomCode"
                            isMyTurn -> "Your move (${mySide.label}) · Room #$roomCode"
                            else -> "Waiting for ${oppPlayer?.bestName ?: oppSide.label} · #$roomCode"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontSize = 11.sp
                        ).withTabularDigits(),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp)
                    )
                } else {
                    val pairs = remember(game.moveHistorySan) { game.moveHistorySan.chunked(2) }
                    LazyRow(
                        state = moveListState,
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        itemsIndexed(
                            items = pairs,
                            key = { index, pair -> "${index}_${pair.firstOrNull().orEmpty()}_${pair.getOrNull(1).orEmpty()}" },
                            contentType = { _, _ -> "move_pair" }
                        ) { index, pair ->
                            val whiteMove = pair.getOrNull(0).orEmpty()
                            val blackMove = pair.getOrNull(1).orEmpty()
                            val isLatest = index == pairs.lastIndex && !isReviewingHistory
                            Text(
                                text = "${index + 1}. $whiteMove${if (blackMove.isNotBlank()) " $blackMove" else ""}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = GeistMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = if (isLatest) FontWeight.ExtraBold else FontWeight.Medium
                                ).withTabularDigits(),
                                color = if (isLatest) colors.accentGold else colors.textPrimary
                            )
                        }
                    }

                    // Quick step-back / forward / Live controls
                    if (game.fenHistory.size > 1) {
                        val currentIdx = reviewPlyIndex ?: game.fenHistory.lastIndex
                        IconButton(
                            onClick = {
                                if (currentIdx > 0) reviewPlyIndex = currentIdx - 1
                            },
                            enabled = currentIdx > 0,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "Previous move",
                                tint = if (currentIdx > 0) colors.textPrimary else colors.textSecondary.copy(alpha = 0.35f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                val next = currentIdx + 1
                                reviewPlyIndex = if (next >= game.fenHistory.lastIndex) null else next
                            },
                            enabled = isReviewingHistory,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Next move",
                                tint = if (isReviewingHistory) colors.textPrimary else colors.textSecondary.copy(alpha = 0.35f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (isReviewingHistory) {
                            Surface(
                                onClick = { reviewPlyIndex = null },
                                shape = CircleShape,
                                color = colors.primary
                            ) {
                                Text(
                                    text = "Live",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 10.sp
                                    ),
                                    color = colors.onPrimary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                if (isPassAndPlay) {
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            autoRotateLocal = !autoRotateLocal
                            onToggleLocalAutoFlip()
                        },
                        shape = CircleShape,
                        color = if (autoRotateLocal) colors.primary.copy(alpha = 0.16f) else colors.surfaceElevated,
                        border = BorderStroke(
                            width = 0.9.dp,
                            color = if (autoRotateLocal) colors.primary.copy(alpha = 0.55f) else colors.hairline.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier
                            .height(24.dp)
                            .testTag("chess_rotation_mode_toggle")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(horizontal = 7.dp)
                        ) {
                            Icon(
                                imageVector = if (autoRotateLocal) Icons.Rounded.ScreenRotation else Icons.Rounded.Lock,
                                contentDescription = if (autoRotateLocal) "Auto-rotate board per turn" else "Board rotation locked",
                                tint = if (autoRotateLocal) colors.primary else colors.textSecondary,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = if (autoRotateLocal) "Auto" else "Lock",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = GeistMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.5.sp
                                ),
                                color = if (autoRotateLocal) colors.primary else colors.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Toggleable Live Eval Bar strictly for offline Solo/Local matches (never shown on online PvP)
            AnimatedVisibility(
                visible = !isOnlinePvp && !isFinished && showLocalEvalBar,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                ChessLiveEvalBar(
                    eval = effectiveLiveEval,
                    isEvaluating = uiState.isLiveEvalRunning || isFallbackEvalRunning,
                    isAiThinking = uiState.isAiThinking
                )
            }

            // Fair-play post-game evaluation bar & best-move continuation (hidden during live online matches)
            AnimatedVisibility(
                visible = isFinished,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                ChessPostGameReviewStrip(
                    eval = reviewPositionEval,
                    isEvaluating = isReviewEvaluating,
                    opening = detectedOpening
                )
            }

            // Conditional Mutual Offer Handshake Card (waiting sender with Cancel, or incoming Accept / Decline)
            AnimatedVisibility(
                visible = myPendingOffer != null,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                myPendingOffer?.let { sent ->
                    val oppLabel = oppPlayer?.bestName ?: oppSide.label
                    val waitingText = if (sent.isResign) {
                        "Resign offer sent • Waiting for $oppLabel…"
                    } else {
                        "Draw offer sent • Waiting for $oppLabel…"
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.primaryContainer.copy(alpha = 0.58f),
                        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.42f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (sent.isResign) Icons.Rounded.Flag else Icons.Rounded.Handshake,
                                contentDescription = null,
                                tint = if (sent.isResign) colors.danger else colors.primary,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = waitingText,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    onCancelPendingOffer()
                                },
                                enabled = !uiState.isOfferActionInFlight,
                                shape = CircleShape,
                                color = colors.surfaceElevated,
                                border = BorderStroke(1.dp, colors.hairline),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("chess_cancel_offer_button")
                            ) {
                                Text(
                                    text = "Cancel",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = colors.textPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = incomingOffer != null,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                incomingOffer?.let { offer ->
                    val senderName = offer.offeredByName.ifBlank { oppPlayer?.bestName ?: "Opponent" }
                    val isResignOffer = offer.isResign
                    val accent = if (isResignOffer) colors.danger else colors.accentGold
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isResignOffer) colors.dangerContainer.copy(alpha = 0.50f) else colors.accentGold.copy(alpha = 0.14f),
                        border = BorderStroke(1.1.dp, accent.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isResignOffer) Icons.Rounded.Flag else Icons.Rounded.Handshake,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isResignOffer) "@$senderName offered to Resign" else "@$senderName offered a Draw",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isResignOffer) "Accepting ends the match as your win" else "Mutual handshake ends the game as a draw",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    onClick = {
                                        FeedbackManager.playUiTap()
                                        onRespondToOffer(false)
                                    },
                                    enabled = !uiState.isOfferActionInFlight,
                                    shape = CircleShape,
                                    color = colors.surfaceElevated,
                                    border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("chess_decline_offer_button")
                                ) {
                                    Text(
                                        text = "Decline",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = colors.danger,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    onClick = {
                                        FeedbackManager.playUiTap()
                                        onRespondToOffer(true)
                                    },
                                    enabled = !uiState.isOfferActionInFlight,
                                    shape = CircleShape,
                                    color = if (isResignOffer) colors.primary else colors.secondary,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("chess_accept_offer_button")
                                ) {
                                    Text(
                                        text = if (isResignOffer) "Accept Resign" else "Accept Draw",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                        color = if (isResignOffer) {
                                            colors.onPrimary
                                        } else {
                                            val sec = colors.secondary
                                            val luma = 0.299f * sec.red + 0.587f * sec.green + 0.114f * sec.blue
                                            if (luma > 0.55f) Color(0xFF0B0B0D) else Color.White
                                        },
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Center Arena: Opponent Strip -> Edge-to-Edge 1:1 Board -> Your Strip
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                // 3. Top Player Strip (52dp, 12dp horizontal padding)
                ChessCompactPlayerStrip(
                    player = topPlayer,
                    side = topSide,
                    isTurn = game.phaseEnum == ChessRoomStatus.PLAYING && game.turnSideEnum == topSide,
                    isOnline = topPlayer != null && (topPlayer.uid == currentUserId || room.connected[topPlayer.uid] == true),
                    isInVoice = isInVoice,
                    isAiThinking = isAiMatch && uiState.isAiThinking && topSide == aiSideEnum,
                    capturedPieces = if (topSide == ChessSide.WHITE) materialSummary.capturedByWhite else materialSummary.capturedByBlack,
                    capturedPieceSide = topSide.opposite,
                    materialAdvantage = if (topSide == ChessSide.WHITE) materialSummary.whiteAdvantage else materialSummary.blackAdvantage,
                    timeRemainingMs = if (topSide == ChessSide.WHITE) clockSnapshot.whiteMs else clockSnapshot.blackMs,
                    isUnlimited = clockSnapshot.isUnlimited,
                    clockTestTag = "chess_top_clock",
                    isTypingInChat = chatPresence.isMemberTyping(topPlayer?.uid.orEmpty()),
                    isInChat = chatPresence.isMemberInChat(topPlayer?.uid.orEmpty()),
                    onPlayerClick = topPlayer?.takeIf { it.uid != currentUserId && it.uid != "local_ai" }?.let { p ->
                        {
                            voicePlayers.firstOrNull { it.uid == p.uid }?.let { openPlayerAction(it) }
                        }
                    }
                )

                // 4. Full-Width Edge-to-Edge 1:1 Chessboard (0.dp horizontal padding — Chess.com Proportions!)
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    contentAlignment = Alignment.Center
                ) {
                    val boardModifier = if (maxHeight >= maxWidth) {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                    } else {
                        Modifier.size(minOf(maxWidth, maxHeight))
                    }

                    Box(
                        modifier = boardModifier
                            .onSizeChanged { boardSizePx = it.width }
                            .pointerInput(game.fen, canLocalPlayerMove, isFlipped, boardHitTestRotationDeg, pendingPromotion, boardSizePx, isReviewingHistory) {
                                detectTapGestures { offset ->
                                    if (isReviewingHistory) {
                                        reviewPlyIndex = null
                                        return@detectTapGestures
                                    }
                                    if (!canLocalPlayerMove || pendingPromotion != null || boardSizePx <= 0) return@detectTapGestures
                                    val tappedSq = ChessBoardGeometry.mapTapToSquare(
                                        tapX = offset.x,
                                        tapY = offset.y,
                                        boardSizePx = boardSizePx.toFloat(),
                                        isFlipped = isFlipped,
                                        rotationDegrees = boardHitTestRotationDeg
                                    ) ?: return@detectTapGestures
                                    val tappedPiece = boardPieces[tappedSq]

                                    val currentSel = selectedSquare
                                    if (currentSel != null) {
                                        if (currentSel == tappedSq) {
                                            selectedSquare = null
                                            legalTargets = emptyList()
                                            return@detectTapGestures
                                        }
                                        val normalizedDest = ChessEngineHelper.normalizeCastleDestination(game.fen, currentSel, tappedSq)
                                        if (legalTargets.any { it.toSquare == normalizedDest }) {
                                            attemptMove(currentSel, tappedSq)
                                            return@detectTapGestures
                                        }
                                    }

                                    if (tappedPiece != null && tappedPiece.side == activeSide) {
                                        GameHaptics.onTileHop(view)
                                        FeedbackManager.dispatchUi(FeedbackEventKind.GAME_PIECE_PICKUP)
                                        selectedSquare = tappedSq
                                        legalTargets = ChessEngineHelper.getLegalTargetsFrom(game.fen, tappedSq)
                                    } else {
                                        selectedSquare = null
                                        legalTargets = emptyList()
                                    }
                                }
                            }
                            .pointerInput(game.fen, canLocalPlayerMove, isFlipped, boardHitTestRotationDeg, pendingPromotion, boardSizePx, isReviewingHistory) {
                                detectDragGestures(
                                    onDragStart = { startOffset ->
                                        if (isReviewingHistory || !canLocalPlayerMove || pendingPromotion != null || boardSizePx <= 0) {
                                            return@detectDragGestures
                                        }
                                        val sq = ChessBoardGeometry.mapTapToSquare(
                                            tapX = startOffset.x,
                                            tapY = startOffset.y,
                                            boardSizePx = boardSizePx.toFloat(),
                                            isFlipped = isFlipped,
                                            rotationDegrees = boardHitTestRotationDeg
                                        ) ?: return@detectDragGestures
                                        val piece = boardPieces[sq]
                                        if (piece != null && piece.side == activeSide) {
                                            GameHaptics.onTileHop(view)
                                            FeedbackManager.dispatchUi(FeedbackEventKind.GAME_PIECE_PICKUP)
                                            draggingSquare = sq
                                            selectedSquare = sq
                                            legalTargets = ChessEngineHelper.getLegalTargetsFrom(game.fen, sq)
                                            dragPointerOffset = startOffset
                                        }
                                    },
                                    onDrag = { change, _ ->
                                        if (draggingSquare != null) {
                                            change.consume()
                                            dragPointerOffset = change.position
                                        }
                                    },
                                    onDragEnd = {
                                        val from = draggingSquare
                                        draggingSquare = null
                                        if (from != null && boardSizePx > 0) {
                                            val destSq = ChessBoardGeometry.mapTapToSquare(
                                                tapX = dragPointerOffset.x,
                                                tapY = dragPointerOffset.y,
                                                boardSizePx = boardSizePx.toFloat(),
                                                isFlipped = isFlipped,
                                                rotationDegrees = boardHitTestRotationDeg
                                            )
                                            if (destSq != null && destSq != from) {
                                                val normalized = ChessEngineHelper.normalizeCastleDestination(game.fen, from, destSq)
                                                if (legalTargets.any { it.toSquare == normalized }) {
                                                    attemptMove(from, destSq)
                                                }
                                            }
                                        }
                                    },
                                    onDragCancel = { draggingSquare = null }
                                )
                            }
                            .testTag("chess_board_canvas")
                    ) {
                        val isNothingBoard = colors.isNothing
                        val nothingTokensBoard = nothingTokensFor(colors.isDark)
                        val cachedBoard = remember(boardSizePx, selectedTheme, isFlipped, isNothingBoard, selectedTexture) {
                            if (boardSizePx > 0) {
                                ChessBoardCache.getOrCreate(
                                    sizePx = boardSizePx,
                                    theme = selectedTheme,
                                    isFlipped = isFlipped,
                                    isNothingMode = isNothingBoard,
                                    texture = selectedTexture
                                )
                            } else null
                        }
                        val checkHighlightColor = if (isNothingBoard) nothingTokensBoard.nothingRed else Color(0xFFE83838)
                        val cachedCheckGlow = remember(boardSizePx, game.checkedKingSquare, isFlipped, checkHighlightColor) {
                            if (boardSizePx <= 0 || game.checkedKingSquare.isBlank()) {
                                null
                            } else {
                                val cellPx = boardSizePx / 8f
                                val rc = ChessBoardGeometry.squareToVisualCell(game.checkedKingSquare, isFlipped)
                                rc?.let { (r, c) ->
                                    val center = Offset((c + 0.5f) * cellPx, (r + 0.5f) * cellPx)
                                    val radius = cellPx * 0.72f
                                    Triple(
                                        center,
                                        radius,
                                        Brush.radialGradient(
                                            colors = listOf(
                                                checkHighlightColor.copy(alpha = 0.90f),
                                                checkHighlightColor.copy(alpha = 0.45f),
                                                Color.Transparent
                                            ),
                                            center = center,
                                            radius = radius
                                        )
                                    )
                                }
                            }
                        }
                        val lastMoveFill = if (isNothingBoard) nothingTokensBoard.nothingRed.copy(alpha = 0.22f) else selectedTheme.frameHairline.copy(alpha = 0.34f)
                        val lastMoveRim = if (isNothingBoard) nothingTokensBoard.nothingRed.copy(alpha = 0.72f) else colors.accentGold.copy(alpha = 0.75f)
                        val selectedFill = if (isNothingBoard) nothingTokensBoard.inkPrimary.copy(alpha = 0.20f) else colors.accentGold.copy(alpha = 0.44f)
                        val selectedRim = if (isNothingBoard) nothingTokensBoard.inkPrimary else colors.accentGold
                        val cueOuterColor = if (isNothingBoard) nothingTokensBoard.bgBase.copy(alpha = 0.82f) else colors.textPrimary.copy(alpha = 0.72f)
                        val cueInnerColor = if (isNothingBoard) nothingTokensBoard.inkPrimary else selectedTheme.lightSquare
                        val captureRingOuter = if (isNothingBoard) nothingTokensBoard.nothingRed else colors.accentGold.copy(alpha = 0.90f)

                        // Rotating visual board surface (GPU-only graphicsLayer, zero layout jump)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    rotationZ = animatedBoardRotationDeg
                                }
                        ) {
                        // Layer 1: Static 8x8 Edge-to-Edge Board Bitmap (with baked textures & tucked coordinates)
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {}
                        ) {
                            if (cachedBoard != null) {
                                drawImage(
                                    image = cachedBoard,
                                    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                                    filterQuality = FilterQuality.High
                                )
                            }
                        }

                        // Layer 2–8: Highlights, Check Glow, Legal Dots, Pieces, Glide & Drag Overlay
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cell = size.width / 8f

                            if (!isReviewingHistory) {
                                // Theme-adapted last-move wash
                                listOfNotNull(game.lastMoveFrom, game.lastMoveTo).forEach { sq ->
                                    if (sq == selectedSquare) return@forEach
                                    val (r, c) = ChessBoardGeometry.squareToVisualCell(sq, isFlipped) ?: return@forEach
                                    drawRect(
                                        color = lastMoveFill,
                                        topLeft = Offset(c * cell, r * cell),
                                        size = Size(cell, cell)
                                    )
                                    drawRect(
                                        color = lastMoveRim,
                                        topLeft = Offset(c * cell + cell * 0.035f, r * cell + cell * 0.035f),
                                        size = Size(cell * 0.93f, cell * 0.93f),
                                        style = Stroke(width = cell * 0.025f)
                                    )
                                }

                                // Selected Square Highlight
                                selectedSquare?.let { sq ->
                                    val (r, c) = ChessBoardGeometry.squareToVisualCell(sq, isFlipped) ?: return@let
                                    drawRect(
                                        color = selectedFill,
                                        topLeft = Offset(c * cell, r * cell),
                                        size = Size(cell, cell)
                                    )
                                    drawRect(
                                        color = selectedRim,
                                        topLeft = Offset(c * cell + cell * 0.045f, r * cell + cell * 0.045f),
                                        size = Size(cell * 0.91f, cell * 0.91f),
                                        style = Stroke(width = cell * 0.045f)
                                    )
                                }

                                // Cached Radial Check Glow + pulsing rim ring (zero alloc per frame)
                                cachedCheckGlow?.let { (center, radius, brush) ->
                                    val pulse = checkPulseState.value.coerceIn(0f, 1f)
                                    drawCircle(
                                        brush = brush,
                                        radius = radius,
                                        center = center,
                                        alpha = pulse
                                    )
                                    drawCircle(
                                        color = checkHighlightColor.copy(alpha = 0.65f * pulse),
                                        radius = cell * 0.44f + (1f - pulse) * cell * 0.05f,
                                        center = center,
                                        style = Stroke(width = cell * 0.045f)
                                    )
                                }

                                // Theme-adapted Legal Move Dots & Capture Rings
                                val dotPop = legalDotsPop.value.coerceAtLeast(0.05f)
                                legalTargets.forEachIndexed { idx, target ->
                                    val (r, c) = ChessBoardGeometry.squareToVisualCell(target.toSquare, isFlipped) ?: return@forEachIndexed
                                    val center = Offset((c + 0.5f) * cell, (r + 0.5f) * cell)
                                    val stagger = (dotPop - idx * 0.03f).coerceIn(0f, 1.2f)
                                    if (target.isCapture) {
                                        drawCircle(
                                            color = captureRingOuter,
                                            radius = cell * 0.43f * stagger.coerceAtMost(1.08f),
                                            center = center,
                                            style = Stroke(width = cell * 0.105f)
                                        )
                                        drawCircle(
                                            color = cueOuterColor,
                                            radius = cell * 0.43f * stagger.coerceAtMost(1.08f),
                                            center = center,
                                            style = Stroke(width = cell * 0.035f)
                                        )
                                    } else {
                                        drawCircle(
                                            color = cueOuterColor,
                                            radius = cell * 0.17f * stagger,
                                            center = center
                                        )
                                        drawCircle(
                                            color = cueInnerColor,
                                            radius = cell * 0.095f * stagger,
                                            center = center
                                        )
                                    }
                                }
                            }

                            val basePiecePx = cell.coerceAtLeast(1f)
                            val pieceDrawSize = basePiecePx.roundToInt().coerceAtLeast(1)
                            val liftFrac = selectedLiftAnim.value.coerceIn(0f, 1.2f)

                            // Static Neo Vector Pieces
                            for ((sq, piece) in boardPieces) {
                                if (!isReviewingHistory) {
                                    if (sq == draggingSquare) continue
                                    if (sq == glideToSq && glideFromSq != null) continue
                                    if (sq == glideRookToSq && glideRookFromSq != null) continue
                                }
                                val (r, c) = ChessBoardGeometry.squareToVisualCell(sq, isFlipped) ?: continue
                                val sprite = ChessPieceSpriteCache.getSprite(piece, pieceDrawSize)

                                val isMagneticSelected = !isReviewingHistory && sq == selectedSquare && draggingSquare == null
                                val isSettling = !isReviewingHistory && sq == settleSq
                                val scaleXMul = when {
                                    isMagneticSelected -> 1f + 0.04f * liftFrac
                                    isSettling -> settleScaleX.value
                                    else -> 1f
                                }
                                val scaleYMul = when {
                                    isMagneticSelected -> 1f + 0.04f * liftFrac
                                    isSettling -> settleScaleY.value
                                    else -> 1f
                                }
                                val liftY = if (isMagneticSelected) 3.dp.toPx() * liftFrac else 0f
                                val drawW = (basePiecePx * scaleXMul).roundToInt().coerceAtLeast(1)
                                val drawH = (basePiecePx * scaleYMul).roundToInt().coerceAtLeast(1)
                                val cx = (c + 0.5f) * cell
                                val cy = (r + 0.5f) * cell - liftY

                                drawImage(
                                    image = sprite,
                                    dstOffset = IntOffset(
                                        (cx - drawW / 2f).roundToInt(),
                                        (cy - drawH / 2f).roundToInt()
                                    ),
                                    dstSize = IntSize(drawW, drawH),
                                    filterQuality = FilterQuality.High
                                )
                            }

                            if (!isReviewingHistory) {
                                // Captured Ghost Fade
                                val capSq = capturedGhostSq
                                val capPiece = capturedGhostPiece
                                val capAlpha = captureOutAnim.value.coerceIn(0f, 1f)
                                if (capSq != null && capPiece != null && capAlpha > 0.02f) {
                                    ChessBoardGeometry.squareToVisualCell(capSq, isFlipped)?.let { (cr, cc) ->
                                        val capPx = (basePiecePx * (0.6f + 0.4f * capAlpha)).roundToInt().coerceAtLeast(1)
                                        val cx = (cc + 0.5f) * cell
                                        val cy = (cr + 0.5f) * cell
                                        val sprite = ChessPieceSpriteCache.getSprite(capPiece, pieceDrawSize)
                                        drawImage(
                                            image = sprite,
                                            dstOffset = IntOffset((cx - capPx / 2f).roundToInt(), (cy - capPx / 2f).roundToInt()),
                                            dstSize = IntSize(capPx, capPx),
                                            alpha = capAlpha,
                                            filterQuality = FilterQuality.High
                                        )
                                    }
                                }

                                // Gliding Piece with dynamic Knight arc lift & grounded drop shadow
                                val gFrom = glideFromSq
                                val gTo = glideToSq
                                val gPiece = glidePiece
                                if (gFrom != null && gTo != null && gPiece != null) {
                                    val startCell = ChessBoardGeometry.squareToVisualCell(gFrom, isFlipped)
                                    val endCell = ChessBoardGeometry.squareToVisualCell(gTo, isFlipped)
                                    if (startCell != null && endCell != null) {
                                        val t = glideProgress.value
                                        val arcFactor = sin(t * PI).toFloat()
                                        val isKnight = gPiece.type == ChessPieceType.KNIGHT
                                        val curCol = startCell.second + (endCell.second - startCell.second) * t
                                        val curRow = startCell.first + (endCell.first - startCell.first) * t
                                        val arcHeight = arcFactor * cell * (if (isKnight) 0.38f else 0.06f)
                                        val cx = (curCol + 0.5f) * cell
                                        val cy = (curRow + 0.5f) * cell - arcHeight
                                        if (isKnight && arcFactor > 0.04f) {
                                            // Grounded leap shadow tracks the square below the leaping knight
                                            val shadowW = cell * (0.58f + 0.16f * arcFactor)
                                            val shadowH = cell * (0.18f + 0.06f * arcFactor)
                                            drawOval(
                                                color = Color.Black.copy(alpha = 0.28f * (1f - 0.35f * arcFactor)),
                                                topLeft = Offset(cx - shadowW / 2f, (curRow + 0.78f) * cell - shadowH / 2f),
                                                size = Size(shadowW, shadowH)
                                            )
                                        }
                                        val leapScale = if (isKnight) (1f + 0.12f * arcFactor) else 1f
                                        val leapPx = (pieceDrawSize * leapScale).roundToInt().coerceAtLeast(1)
                                        val sprite = ChessPieceSpriteCache.getSprite(gPiece, pieceDrawSize)
                                        drawImage(
                                            image = sprite,
                                            dstOffset = IntOffset(
                                                (cx - leapPx / 2f).roundToInt(),
                                                (cy - leapPx / 2f).roundToInt()
                                            ),
                                            dstSize = IntSize(leapPx, leapPx),
                                            filterQuality = FilterQuality.High
                                        )
                                    }
                                }

                                val rFrom = glideRookFromSq
                                val rTo = glideRookToSq
                                val rSide = glideRookSide
                                if (rFrom != null && rTo != null && rSide != null) {
                                    val startCell = ChessBoardGeometry.squareToVisualCell(rFrom, isFlipped)
                                    val endCell = ChessBoardGeometry.squareToVisualCell(rTo, isFlipped)
                                    if (startCell != null && endCell != null) {
                                        val t = glideProgress.value
                                        val curCol = startCell.second + (endCell.second - startCell.second) * t
                                        val curRow = startCell.first + (endCell.first - startCell.first) * t
                                        val sprite = ChessPieceSpriteCache.getSprite(ChessPieceType.ROOK, rSide, pieceDrawSize)
                                        drawImage(
                                            image = sprite,
                                            dstOffset = IntOffset((curCol * cell).roundToInt(), (curRow * cell).roundToInt()),
                                            dstSize = IntSize(pieceDrawSize, pieceDrawSize),
                                            filterQuality = FilterQuality.High
                                        )
                                    }
                                }

                                // Lifted Dragging Piece
                                val dragSq = draggingSquare
                                if (dragSq != null) {
                                    boardPieces[dragSq]?.let { dragPiece ->
                                        val liftedSize = (cell * 1.18f).roundToInt()
                                        val isRot180 = boardHitTestRotationDeg == 180
                                        val centerX = if (isRot180) size.width - dragPointerOffset.x else dragPointerOffset.x
                                        val centerY = if (isRot180) {
                                            (size.height - dragPointerOffset.y) + cell * 0.35f
                                        } else {
                                            dragPointerOffset.y - cell * 0.35f
                                        }
                                        drawCircle(
                                            color = Color(0x45000000),
                                            radius = cell * 0.36f,
                                            center = Offset(centerX, centerY + if (isRot180) -cell * 0.30f else cell * 0.30f)
                                        )
                                        val sprite = ChessPieceSpriteCache.getSprite(dragPiece, pieceDrawSize)
                                        drawImage(
                                            image = sprite,
                                            dstOffset = IntOffset(
                                                (centerX - liftedSize / 2f).roundToInt(),
                                                (centerY - liftedSize / 2f).roundToInt()
                                            ),
                                            dstSize = IntSize(liftedSize, liftedSize),
                                            filterQuality = FilterQuality.High
                                        )
                                    }
                                }
                            }
                        }
                        }

                        // Centered Pawn Promotion Picker Modal
                        val promo = pendingPromotion
                        if (promo != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.54f))
                                    .clickable { pendingPromotion = null },
                                contentAlignment = Alignment.Center
                            ) {
                                MorganTonalCard(
                                    modifier = Modifier
                                        .padding(20.dp)
                                        .clickable(enabled = false) {}
                                ) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = "Promote Pawn",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = DisplayFontFamily,
                                                fontWeight = FontWeight.ExtraBold
                                            ),
                                            color = colors.textPrimary
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            listOf(
                                                ChessPieceType.QUEEN to "q",
                                                ChessPieceType.ROOK to "r",
                                                ChessPieceType.BISHOP to "b",
                                                ChessPieceType.KNIGHT to "n"
                                            ).forEach { (pieceType, uciCode) ->
                                                val sprite = remember(pieceType, activeSide) {
                                                    ChessPieceSpriteCache.getSprite(pieceType, activeSide, 256)
                                                }
                                                val tileBg = if (activeSide == ChessSide.WHITE) {
                                                    selectedTheme.darkSquare
                                                } else {
                                                    selectedTheme.lightSquare
                                                }
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Surface(
                                                        onClick = {
                                                            pendingPromotion = null
                                                            if (!canLocalPlayerMove) return@Surface
                                                            val isCap = ChessEngineHelper.getLegalTargetsFrom(game.fen, promo.fromSquare)
                                                                .firstOrNull { it.toSquare == promo.toSquare }?.isCapture == true
                                                            lastLocalSfxMoveSeq = game.moveSeq + 1
                                                            GameSoundEngine.play(
                                                                if (isCap) GameSoundEngine.GameSfxCue.TOKEN_CAPTURE
                                                                else GameSoundEngine.GameSfxCue.CHESS_MOVE
                                                            )
                                                            GameHaptics.onMajorEvent(view)
                                                            onMakeMove(promo.fromSquare, promo.toSquare, uciCode)
                                                        },
                                                        shape = RoundedCornerShape(14.dp),
                                                        color = tileBg,
                                                        border = BorderStroke(1.3.dp, colors.hairline.copy(alpha = 0.72f)),
                                                        modifier = Modifier
                                                            .size(60.dp)
                                                            .testTag("chess_promote_$uciCode")
                                                    ) {
                                                        Box(
                                                            contentAlignment = Alignment.Center,
                                                            modifier = Modifier.padding(4.dp)
                                                        ) {
                                                            Image(
                                                                bitmap = sprite,
                                                                contentDescription = pieceType.wire,
                                                                modifier = Modifier.fillMaxSize()
                                                            )
                                                        }
                                                    }
                                                    Text(
                                                        text = pieceType.sanLetter.ifBlank { "Q" },
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFamily = GeistMonoFontFamily,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 10.sp
                                                        ),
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
                }

                // 5. Bottom Player Strip (52dp, 12dp horizontal padding)
                ChessCompactPlayerStrip(
                    player = bottomPlayer,
                    side = bottomSide,
                    isTurn = game.phaseEnum == ChessRoomStatus.PLAYING && game.turnSideEnum == bottomSide,
                    isOnline = bottomPlayer != null && (bottomPlayer.uid == currentUserId || room.connected[bottomPlayer.uid] == true),
                    isInVoice = isInVoice,
                    isAiThinking = isAiMatch && uiState.isAiThinking && bottomSide == aiSideEnum,
                    capturedPieces = if (bottomSide == ChessSide.WHITE) materialSummary.capturedByWhite else materialSummary.capturedByBlack,
                    capturedPieceSide = bottomSide.opposite,
                    materialAdvantage = if (bottomSide == ChessSide.WHITE) materialSummary.whiteAdvantage else materialSummary.blackAdvantage,
                    timeRemainingMs = if (bottomSide == ChessSide.WHITE) clockSnapshot.whiteMs else clockSnapshot.blackMs,
                    isUnlimited = clockSnapshot.isUnlimited,
                    clockTestTag = "chess_bottom_clock",
                    isTypingInChat = chatPresence.isMemberTyping(bottomPlayer?.uid.orEmpty()),
                    isInChat = chatPresence.isMemberInChat(bottomPlayer?.uid.orEmpty()),
                    onPlayerClick = bottomPlayer?.takeIf { it.uid != currentUserId && it.uid != "local_ai" }?.let { p ->
                        {
                            voicePlayers.firstOrNull { it.uid == p.uid }?.let { openPlayerAction(it) }
                        }
                    }
                )
            }

            // 6. Slim Single-Row Bottom Action Dock (Draw, Resign, Quick Emoji Tray)
            val myDrawOfferSent = myPendingOffer?.isDraw == true
            val myResignOfferSent = myPendingOffer?.isResign == true
            val incomingDrawOffer = incomingOffer?.isDraw == true
            val isAnyOfferPending = pendingOffer != null
            Column(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    color = colors.surface,
                    border = BorderStroke(0.5.dp, colors.hairline.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ChessDockActionButton(
                            icon = Icons.Rounded.Handshake,
                            label = when {
                                incomingDrawOffer -> "Accept Draw"
                                myDrawOfferSent -> "Draw Sent"
                                else -> "Offer Draw"
                            },
                            highlighted = incomingDrawOffer || myDrawOfferSent,
                            enabled = game.phaseEnum == ChessRoomStatus.PLAYING &&
                                !uiState.isOfferActionInFlight &&
                                (!isAnyOfferPending || incomingDrawOffer),
                            onClick = {
                                FeedbackManager.playUiTap()
                                if (incomingDrawOffer) onRespondToOffer(true) else onOfferDraw()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chess_offer_draw_button")
                        )

                        ChessDockActionButton(
                            icon = Icons.Rounded.Flag,
                            label = if (myResignOfferSent) "Resign Sent" else "Resign",
                            danger = true,
                            highlighted = myResignOfferSent,
                            enabled = game.phaseEnum == ChessRoomStatus.PLAYING &&
                                !uiState.isOfferActionInFlight &&
                                !isAnyOfferPending,
                            onClick = {
                                FeedbackManager.playUiTap()
                                showResignDialog = true
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chess_resign_button")
                        )

                        ChessDockActionButton(
                            icon = Icons.Rounded.EmojiEmotions,
                            label = "React",
                            highlighted = showEmojiTray,
                            onClick = {
                                FeedbackManager.playUiTap()
                                val next = !showEmojiTray
                                showEmojiTray = next
                                if (!next) showFullEmojiPicker = false
                            },
                            modifier = Modifier
                                .weight(0.85f)
                                .testTag("chess_emoji_tray_button")
                        )
                    }
                }
            }
        }

        // Non-shifting Floating Emoji Reaction Overlay (never resizes or shifts the chessboard)
        if (showEmojiTray) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(20f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            showFullEmojiPicker = false
                            showEmojiTray = false
                        }
                    )
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.8f)),
                    shadowElevation = 14.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 10.dp, end = 10.dp, bottom = 58.dp)
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .testTag("chess_emoji_overlay_panel")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf("👏", "🔥", "😮", "😂", "🤝", "♟️").forEach { emoji ->
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            FeedbackManager.playEmojiPop()
                                            onSendReaction(emoji)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = emoji, fontSize = 21.sp)
                                }
                            }
                            Surface(
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    showFullEmojiPicker = !showFullEmojiPicker
                                },
                                shape = CircleShape,
                                color = if (showFullEmojiPicker) colors.primary.copy(alpha = 0.2f) else colors.surface,
                                border = BorderStroke(
                                    width = 0.9.dp,
                                    color = if (showFullEmojiPicker) colors.primary else colors.hairline.copy(alpha = 0.7f)
                                ),
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("chess_emoji_expand_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = if (showFullEmojiPicker) "−" else "+",
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (showFullEmojiPicker) colors.primary else colors.textPrimary
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    showFullEmojiPicker = false
                                    showEmojiTray = false
                                },
                                modifier = Modifier
                                    .size(32.dp)
                                    .testTag("chess_emoji_close_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close emoji panel",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }

                        if (showFullEmojiPicker) {
                            val categories = remember { CHESS_EMOJI_CATEGORIES }
                            val safeCatIdx = selectedEmojiCategory.coerceIn(0, categories.lastIndex)
                            val activeCategory = categories[safeCatIdx]

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                itemsIndexed(categories) { idx, cat ->
                                    val selected = idx == safeCatIdx
                                    Surface(
                                        onClick = {
                                            FeedbackManager.playUiTap()
                                            selectedEmojiCategory = idx
                                        },
                                        shape = CircleShape,
                                        color = if (selected) colors.primary.copy(alpha = 0.18f) else colors.surface,
                                        border = BorderStroke(
                                            width = if (selected) 1.1.dp else 0.7.dp,
                                            color = if (selected) colors.primary else colors.hairline.copy(alpha = 0.6f)
                                        ),
                                        modifier = Modifier.testTag("chess_emoji_tab_${cat.label.lowercase()}")
                                    ) {
                                        Text(
                                            text = "${cat.icon} ${cat.label}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                fontSize = 11.sp
                                            ),
                                            color = if (selected) colors.primary else colors.textSecondary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }

                            LazyVerticalGrid(
                                columns = GridCells.Fixed(7),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(176.dp)
                            ) {
                                gridItems(activeCategory.emojis) { emoji ->
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                FeedbackManager.playEmojiPop()
                                                onSendReaction(emoji)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(text = emoji, fontSize = 22.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating Reaction Toast
        AnimatedVisibility(
            visible = activeReactionBubble != null,
            enter = fadeIn() + scaleIn(initialScale = 0.7f),
            exit = fadeOut() + scaleOut(targetScale = 0.8f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 88.dp)
        ) {
            activeReactionBubble?.let { pair ->
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.2.dp, colors.accentGold.copy(alpha = 0.7f)),
                    shadowElevation = 8.dp,
                    modifier = Modifier.widthIn(max = 280.dp)
                ) {
                    val isSingle = com.example.ludo.isSingleEmojiReaction(pair.second)
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = pair.second,
                            fontSize = if (isSingle) 22.sp else 19.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            text = pair.first,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Non-Blocking 4-Second Incoming Message Preview Pill ("Opponent: Nice fork! · Reply")
        AnimatedVisibility(
            visible = activeSpeechPill != null && !showChatSheet,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut() + scaleOut(targetScale = 0.92f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 66.dp, start = 14.dp, end = 14.dp)
        ) {
            val pill = activeSpeechPill
            if (pill != null) {
                Surface(
                    onClick = {
                        FeedbackManager.playUiTap()
                        activeSpeechPill = null
                        openChatSheet(replyTarget = pill)
                    },
                    shape = RoundedCornerShape(20.dp),
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.25.dp, colors.primary.copy(alpha = 0.7f)),
                    shadowElevation = 10.dp,
                    modifier = Modifier.testTag("chess_incoming_msg_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text(
                            text = "${pill.senderName}:",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.primary
                        )
                        Text(
                            text = pill.text.ifBlank { "Sent a sticker ✨" },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 176.dp)
                        )
                        Text(
                            text = "· Reply",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.accentGold
                        )
                    }
                }
            }
        }

        // Finished Match Result Card + Confetti + Flex Card + Rematch
        if (isFinished) {
            val iWon = game.winnerUid == currentUserId
            val isDraw = game.winnerUid.isBlank()
            val celebrateBig = !isDraw && (iWon || room.meta.isLocalPassAndPlay)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f)),
                contentAlignment = Alignment.Center
            ) {
                MorganTonalCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .tokenFResultReveal(visible = true, showGoldSweep = iWon, cornerRadius = 22.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = if (isDraw) colors.secondary else colors.accentGold,
                            modifier = Modifier.size(44.dp)
                        )
                        val winnerPlayer = room.players[game.winnerUid]
                        Text(
                            text = when {
                                isDraw -> "Draw · ${game.resultReason}"
                                iWon -> "Victory! ${game.resultReason}"
                                else -> "${winnerPlayer?.bestName ?: "Opponent"} Won"
                            },
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "${game.resultReason} · ${tc.pillLabel} · ${game.moveHistorySan.size} half-moves",
                            style = MaterialTheme.typography.bodySmall.withTabularDigits(),
                            color = colors.textSecondary
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOfNotNull(room.whitePlayer, room.blackPlayer).forEach { p ->
                                val isWinner = p.uid == game.winnerUid
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(RoundedCornerShape(18.dp))
                                            .border(
                                                width = if (isWinner) 2.5.dp else 1.dp,
                                                color = if (isWinner) colors.accentGold else colors.hairline,
                                                shape = RoundedCornerShape(18.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        MorganSquircleAvatar(
                                            name = p.bestName,
                                            photoUrl = p.avatarUrl,
                                            size = 46.dp
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = p.bestName,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = colors.textPrimary,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = p.sideEnum.label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }

                        val myReady = game.rematchReady[currentUserId] == true
                        val readyCount = room.players.keys.count { game.rematchReady[it] == true }
                        var showChessFlexCard by remember(room.meta.roomCode, game.moveSeq) { mutableStateOf(false) }

                        com.example.ui.flex.FlexCardActionButton(
                            text = "Flex Card",
                            onClick = { showChessFlexCard = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("chess_flex_card_button")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MorganPillButton(
                                text = "Lobby",
                                secondary = true,
                                onClick = onLeaveRoom,
                                height = 48.dp,
                                modifier = Modifier.weight(1f)
                            )
                            MorganPillButton(
                                text = if (myReady) "Ready ✓ ($readyCount/2)" else "Rematch",
                                enabled = !myReady,
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    onRequestRematch()
                                },
                                height = 48.dp,
                                modifier = Modifier
                                    .weight(1.4f)
                                    .testTag("chess_rematch_button")
                            )
                        }

                        if (showChessFlexCard) {
                            val flexData = remember(room.meta.roomCode, game.moveSeq, currentUserId) {
                                com.example.ui.flex.FlexCardData.ChessMatchFlex.fromChessRoom(
                                    room = room,
                                    currentUserId = currentUserId
                                )
                            }
                            com.example.ui.flex.FlexCardPreviewSheet(
                                data = flexData,
                                onDismiss = { showChessFlexCard = false }
                            )
                        }
                    }
                }
            }
            // Non-blocking lively particle confetti bursting above the finished match card
            com.example.games.VictoryConfettiCannon(
                triggerKey = "chess_${room.meta.roomCode}_${game.moveSeq}_${game.winnerUid}",
                style = if (isDraw) com.example.games.ConfettiStyle.COMPLETION else com.example.games.ConfettiStyle.CHESS,
                isBigWin = celebrateBig,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Modern Compact Floating Room Chat Sheet with live Typing & In Chat presence
        if (showChatSheet) {
            val hostAccentHex = if (colors.isNothing) "#D71921" else "#34D399"
            val guestAccentHex = if (colors.isNothing) "#A1A1A6" else "#EAB308"
            val modernMessages = remember(room.chat, room.players, room.meta.hostUid, hostAccentHex, guestAccentHex) {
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
                        accentColorHex = if (m.senderUid == room.meta.hostUid) hostAccentHex else guestAccentHex,
                        photoUrl = sender?.avatarUrl.orEmpty(),
                        replyToSenderName = m.replyToSenderName,
                        replyToText = m.replyToText
                    )
                }
            }
            ModernRoomChatSheet(
                messages = modernMessages,
                currentUserId = currentUserId,
                quickTaunts = listOf("GG", "Nice move!", "Oops 😅", "Rematch?", "Good luck!"),
                presenceSnapshot = chatPresence,
                subtitleOverride = "vs ${oppPlayer?.bestName ?: oppSide.label}",
                playerCount = room.players.size,
                onDraftChanged = { chatPresenceManager?.onDraftChanged(it) },
                onClearTyping = { chatPresenceManager?.clearTyping() },
                onSetInChat = { chatPresenceManager?.setInChat(it) },
                replyTargetLabel = pendingReplyTarget?.senderName,
                replyTargetSnippet = pendingReplyTarget?.text?.ifBlank {
                    when {
                        pendingReplyTarget?.stickerId?.startsWith("http", ignoreCase = true) == true -> "GIF"
                        pendingReplyTarget?.stickerId?.isNotBlank() == true -> "Sticker"
                        else -> ""
                    }
                },
                onCancelReply = { pendingReplyTarget = null },
                onMessageTapForReply = { tapped ->
                    pendingReplyTarget = room.chat.firstOrNull { it.id == tapped.id }
                },
                onSendMessage = { text ->
                    onSendChatMessage(text, "", pendingReplyTarget)
                    pendingReplyTarget = null
                },
                onSendGif = { media ->
                    onSendChatMessage("", media.removePrefix("sticker://"), pendingReplyTarget)
                    pendingReplyTarget = null
                },
                gifUploadChatId = "chess_chat",
                onDismiss = {
                    showChatSheet = false
                    pendingReplyTarget = null
                },
                sheetTestTag = "chess_in_game_chat_sheet"
            )
        }

        com.example.video.GameVideoBubblesOverlay(
            gameKey = "chess",
            participants = remember(voicePlayers) {
                voicePlayers.map { vp ->
                    com.example.video.GameVideoParticipantMeta(
                        uid = vp.uid,
                        displayName = vp.name,
                        ringColor = vp.accentColor
                    )
                }
            },
            onToggleRemoteMute = { targetUid -> VoiceCallManager.toggleLocalMute(targetUid) }
        )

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
                channelId = voiceChannelId,
                isInVoice = isInVoice,
                isRoomHost = isRoomHost,
                onJoinVoice = { joinVoice() },
                onDismiss = { selectedPlayerForAction = null }
            )
        }

        // Smart 10s Pre-Game Prep Countdown (clocks stay paused until board & both players are ready)
        if (isPrepActive) {
            com.example.games.GamePrepOverlay(
                gameKind = com.example.games.MorganGameKind.CHESS,
                myUid = currentUserId,
                activePlayerUids = room.players.keys.toList(),
                rtdbReadyPath = "chessRooms/$roomCode/readyPlayers",
                onPrepComplete = {
                    prepCompletedForMatch = true
                    onPrepFinished()
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    if (showLeaveDialog) {
        val onDangerColor = if (0.299f * colors.danger.red + 0.587f * colors.danger.green + 0.114f * colors.danger.blue > 0.55f) {
            Color(0xFF1A0909)
        } else {
            Color.White
        }
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            containerColor = colors.surface,
            title = { Text("Leave Chess Match?", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Leaving closes this live room for both players.",
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaveDialog = false
                        onLeaveRoom()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.danger)
                ) { Text("Leave", color = onDangerColor) }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }) { Text("Stay") }
            }
        )
    }

    if (showResignDialog) {
        val isOnlineMatch = !room.meta.isLocalPassAndPlay && roomCode.isNotBlank()
        val onDangerColor = if (0.299f * colors.danger.red + 0.587f * colors.danger.green + 0.114f * colors.danger.blue > 0.55f) {
            Color(0xFF1A0909)
        } else {
            Color.White
        }
        AlertDialog(
            onDismissRequest = { showResignDialog = false },
            containerColor = colors.surface,
            title = {
                Text(
                    if (isOnlineMatch) "Send Resign Offer?" else "Resign Match?",
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    if (isOnlineMatch) {
                        "Your opponent must accept before the match ends. Accepting ends the match as their win."
                    } else {
                        "Your opponent will win this game by resignation. You can still rematch right after."
                    },
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResignDialog = false
                        onResign()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.danger)
                ) { Text(if (isOnlineMatch) "Send Offer" else "Resign", color = onDangerColor) }
            },
            dismissButton = {
                TextButton(onClick = { showResignDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ChessCompactPlayerStrip(
    player: ChessPlayer?,
    side: ChessSide,
    isTurn: Boolean,
    isOnline: Boolean,
    isInVoice: Boolean,
    capturedPieces: List<ChessPieceType>,
    capturedPieceSide: ChessSide,
    materialAdvantage: Int,
    timeRemainingMs: Long,
    isUnlimited: Boolean,
    clockTestTag: String,
    isTypingInChat: Boolean = false,
    isInChat: Boolean = false,
    isAiThinking: Boolean = false,
    onPlayerClick: (() -> Unit)? = null
) {
    val colors = MorganTheme.colors
    val isLowTime = !isUnlimited && timeRemainingMs in 1L..19_999L
    val reduceMotion = LocalReducedMotion.current
    val clockPulse = if (isLowTime && isTurn && !reduceMotion) {
        rememberInfiniteTransition(label = "chess_clock_pulse").animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(700, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "chess_clock_pulse_value"
            ).value
    } else 1f
    val isSpeaking = rememberIsPlayerSpeaking(player?.uid.orEmpty(), isInVoice)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .then(
                if (onPlayerClick != null) {
                    Modifier.clickable {
                        FeedbackManager.playUiTap()
                        onPlayerClick()
                    }
                } else Modifier
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(13.dp))
                .border(
                    width = if (isSpeaking) 2.dp else if (isTurn) 1.5.dp else 1.dp,
                    color = when {
                        isSpeaking -> colors.secondary
                        isTurn -> colors.primary
                        else -> colors.hairline.copy(alpha = 0.65f)
                    },
                    shape = RoundedCornerShape(13.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            MorganSquircleAvatar(
                name = player?.bestName ?: side.label,
                photoUrl = player?.avatarUrl.orEmpty(),
                size = 36.dp,
                isOnline = isOnline
            )
            VoiceAvatarMuteBadge(
                uid = player?.uid.orEmpty(),
                isInVoice = isInVoice,
                badgeSize = 14.dp,
                modifier = Modifier.align(Alignment.BottomEnd)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = player?.bestName ?: side.label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = side.label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    color = colors.textSecondary,
                    maxLines = 1
                )
                if (isAiThinking) {
                    Surface(
                        shape = CircleShape,
                        color = colors.primary.copy(alpha = 0.14f),
                        border = BorderStroke(0.7.dp, colors.primary.copy(alpha = 0.55f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                        ) {
                            NothingMatrixLoader(sizeDp = 11.dp)
                            Text(
                                text = "Thinking...",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = GeistMonoFontFamily,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.primary,
                                maxLines = 1
                            )
                        }
                    }
                } else if (isTypingInChat || isInChat) {
                    val presenceTint = if (colors.isNothing) {
                        nothingTokensFor(colors.isDark).nothingRedText
                    } else {
                        colors.success
                    }
                    Surface(
                        shape = CircleShape,
                        color = presenceTint.copy(alpha = 0.16f),
                        border = BorderStroke(0.7.dp, presenceTint.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = if (isTypingInChat) "Typing..." else "In chat",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = if (isTypingInChat) FontWeight.Bold else FontWeight.SemiBold
                            ),
                            color = presenceTint,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(1.5.dp),
                modifier = Modifier.height(17.dp)
            ) {
                capturedPieces.take(12).forEach { pieceType ->
                    val sprite = remember(pieceType, capturedPieceSide) {
                        ChessPieceSpriteCache.getSprite(pieceType, capturedPieceSide, 96)
                    }
                    Image(
                        bitmap = sprite,
                        contentDescription = pieceType.wire,
                        modifier = Modifier.size(15.dp)
                    )
                }
                if (materialAdvantage > 0) {
                    Spacer(modifier = Modifier.width(3.dp))
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = colors.secondary.copy(alpha = 0.16f),
                        border = BorderStroke(0.5.dp, colors.secondary.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "+$materialAdvantage",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold
                            ).withTabularDigits(),
                            color = colors.secondary,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 0.5.dp)
                        )
                    }
                }
            }
        }

        // Digital Chess Clock Pill (minWidth = 88dp, 18sp Bold Tabular Geist Mono)
        val clockText = remember(isUnlimited, timeRemainingMs) {
            ChessClockEngine.formatClock(timeRemainingMs, isUnlimited)
        }
        val clockBg = when {
            isUnlimited -> if (isTurn) colors.primary.copy(alpha = 0.22f) else colors.surfaceElevated
            isLowTime && isTurn -> colors.danger.copy(alpha = if (reduceMotion) 1f else 0.84f + 0.16f * clockPulse)
            isTurn -> colors.primary
            else -> colors.surfaceElevated
        }
        val clockFg = when {
            isUnlimited -> if (isTurn) colors.primary else colors.textSecondary
            isLowTime && isTurn -> if (0.299f * colors.danger.red + 0.587f * colors.danger.green + 0.114f * colors.danger.blue > 0.55f) Color(0xFF1A0909) else Color.White
            isTurn -> colors.onPrimary
            else -> colors.textPrimary
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = clockBg,
            border = if (!isTurn || isUnlimited) {
                BorderStroke(1.dp, if (isTurn) colors.primary.copy(alpha = 0.7f) else colors.hairline.copy(alpha = 0.65f))
            } else null,
            modifier = Modifier
                .widthIn(min = 88.dp)
                .height(36.dp)
                .graphicsLayer {
                    val pulseScale = if (isLowTime && isTurn && !reduceMotion) 1f + 0.035f * clockPulse else 1f
                    scaleX = pulseScale
                    scaleY = pulseScale
                }
                .testTag(clockTestTag)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = 10.dp)
            ) {
                Text(
                    text = clockText,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = GeistMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp
                    ).withTabularDigits(),
                    color = clockFg,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ChessDockActionButton(
    icon: ImageVector,
    label: String,
    badgeCount: Int = 0,
    highlighted: Boolean = false,
    danger: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val tint = when {
        !enabled -> colors.textSecondary.copy(alpha = 0.4f)
        danger -> colors.danger
        highlighted -> colors.primary
        else -> colors.textPrimary
    }
    val bg = when {
        !enabled -> Color.Transparent
        danger -> colors.dangerContainer.copy(alpha = 0.55f)
        highlighted -> colors.primaryContainer.copy(alpha = 0.55f)
        else -> colors.surfaceElevated.copy(alpha = 0.75f)
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = bg,
        modifier = modifier.height(44.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
                if (badgeCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(colors.primary)
                    )
                }
            }
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = tint,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChessInviteFriendSheet(
    roomCode: String,
    timeControlLabel: String,
    currentUserId: String,
    availableChats: List<ChatRoom>,
    directoryUsers: List<UserProfile>,
    onInviteUser: (targetUid: String) -> Unit,
    onInviteChat: (chatId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MorganTheme.colors
    val friends = remember(directoryUsers, currentUserId) {
        directoryUsers.filter { (it.uid.ifBlank { it.id }) != currentUserId && !it.hiddenFromWorld }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Invite to Chess #$roomCode",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary
                )
                Surface(
                    shape = CircleShape,
                    color = colors.primaryContainer
                ) {
                    Text(
                        text = timeControlLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = colors.primary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
            ) {
                items(friends.take(25), key = { it.uid.ifBlank { it.id } }, contentType = { "chess_friend_invite" }) { user ->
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
                        color = colors.surfaceElevated,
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
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (user.username.isNotBlank()) {
                                    Text(
                                        text = "@${user.username}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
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
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun ChessConfettiOverlay(modifier: Modifier = Modifier) {
    val palette = remember {
        listOf(
            Color(0xFFE06D44),
            Color(0xFFE2B866),
            Color(0xFF4AA97C),
            Color(0xFFFAF6F0),
            Color(0xFFE05A8D)
        )
    }
    var frameTick by remember { mutableIntStateOf(0) }
    val particles = remember { mutableListOf<ChessConfettiParticle>() }

    LaunchedEffect(Unit) {
        val rng = Random(System.currentTimeMillis())
        fun spawnWave(yStart: Float) {
            repeat(42) {
                val angle = rng.nextDouble(-PI * 0.85, -PI * 0.15)
                val speed = rng.nextFloat() * 680f + 360f
                particles.add(
                    ChessConfettiParticle(
                        x = 0.2f + rng.nextFloat() * 0.6f,
                        y = yStart,
                        vx = (cos(angle) * speed).toFloat(),
                        vy = (sin(angle) * speed).toFloat(),
                        rotation = rng.nextFloat() * 360f,
                        vRot = rng.nextFloat() * 360f - 180f,
                        width = rng.nextFloat() * 9f + 7f,
                        height = rng.nextFloat() * 6f + 4f,
                        color = palette[rng.nextInt(palette.size)]
                    )
                )
            }
        }
        spawnWave(0.75f)
        var spawnedSecond = false
        var lastNs = 0L
        var elapsedSec = 0f
        while (elapsedSec < 4.2f) {
            withFrameNanos { ns ->
                if (lastNs == 0L) lastNs = ns
                val dt = ((ns - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNs = ns
                elapsedSec += dt
                if (!spawnedSecond && elapsedSec > 0.65f) {
                    spawnedSecond = true
                    spawnWave(0.65f)
                }
                for (p in particles) {
                    p.x += (p.vx * dt) / 1000f
                    p.y += (p.vy * dt) / 1000f
                    p.vy += 1280f * dt
                    p.rotation += p.vRot * dt
                }
                frameTick++
            }
        }
    }

    Canvas(modifier = modifier) {
        if (frameTick < 0) return@Canvas
        for (p in particles) {
            val px = p.x * size.width
            val py = p.y * size.height
            if (py > size.height + 40f) continue
            rotate(degrees = p.rotation, pivot = Offset(px, py)) {
                drawRect(
                    color = p.color,
                    topLeft = Offset(px - p.width / 2f, py - p.height / 2f),
                    size = Size(p.width, p.height)
                )
            }
        }
    }
}
