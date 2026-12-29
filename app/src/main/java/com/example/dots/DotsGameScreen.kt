package com.example.dots

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Paint as AndroidPaint
import android.graphics.Typeface
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import com.example.ui.theme.GeistMonoFontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.ChatRoom
import com.example.data.FeedbackManager
import com.example.data.UserProfile
import com.example.data.VoiceCallManager
import com.example.data.feedback.FeedbackEvent
import com.example.data.feedback.FeedbackEventKind
import com.example.data.feedback.FeedbackOrigin
import com.example.games.GameChatPresenceManager
import com.example.games.GameHaptics
import com.example.games.GameSoundEngine
import com.example.games.GameWaitingRoomView
import com.example.games.ModernRoomChatMessage
import com.example.games.ModernRoomChatSheet
import com.example.games.WaitingRoomChatMessage
import com.example.games.WaitingRoomSeat
import com.example.games.tokenFResultReveal
import com.example.ui.components.GamePlayerActionSheet
import com.example.ui.components.GameTopBar
import com.example.ui.components.GameVoiceControlSheet
import com.example.ui.components.GameVoicePlayer
import com.example.ui.components.KineticStickerCard
import com.example.ui.components.KineticStickerPack
import com.example.ui.components.MorganPillButton
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.components.MorganTonalCard
import com.example.ui.components.RoomDjPalette
import com.example.ui.components.RoomDjSheet
import com.example.ui.components.VoiceAvatarMuteBadge
import com.example.ui.components.rememberIsPlayerSpeaking
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorganMotion
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.safeCutoutTopPadding
import com.example.ui.theme.withTabularDigits
import kotlinx.coroutines.flow.flowOf
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val DOTS_QUICK_EMOJIS = listOf("🙏", "🔥", "💀", "😂", "😤", "👏")
private val DOTS_QUICK_BANTER = listOf(
    "Nice chain! 🔥",
    "My box! 📦",
    "Careful! 👀",
    "Big trap! 💀",
    "GG! 👏"
)

private data class DotsConfettiParticle(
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
 * Tactile 2–4 player Dots & Boxes gameplay & waiting room screen.
 *
 * - While `phase == "waiting"`: renders [GameWaitingRoomView] with live RTDB room chat, quick
 *   chips, stickers, Agora Voice, Copy/Invite, and Host Start Match.
 * - While `phase == "playing"` or `"finished"`: renders the bespoke interactive [DotsBoardCanvas]
 *   with forgiving tap + dot-to-dot drag edge claiming, 170ms animated edge drawing, 240ms spring
 *   box-claim pop bursts & sparks, pitch-rising chain combo audio, Agora Live Voice, 6-emoji +
 *   speech-pill chat dock, and Confetti Podium + Rematch.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DotsGameScreen(
    uiState: DotsUiState,
    currentUserId: String,
    currentUserName: String,
    availableChats: List<ChatRoom>,
    directoryUsers: List<UserProfile>,
    onStartMatch: () -> Unit,
    onDrawEdge: (edgeKey: String) -> Unit,
    onRequestRematch: () -> Unit,
    onSendReaction: (String) -> Unit,
    onSendChatMessage: (text: String, stickerId: String) -> Unit,
    onSendDirectInvite: (targetUid: String) -> Unit,
    onSendInviteToChat: (chatId: String, roomCode: String) -> Unit,
    onLeaveRoom: () -> Unit,
    onMinimizeToChat: () -> Unit = onLeaveRoom,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val context = LocalContext.current
    val room = uiState.room
    val selectedTheme by DotsBoardThemePrefs.selectedTheme.collectAsStateWithLifecycle()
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
    var unreadChatCount by remember(room?.meta?.roomCode) { mutableIntStateOf(0) }
    var lastSeenChatCount by remember(room?.meta?.roomCode) { mutableIntStateOf(0) }
    var activeSpeechPill by remember(room?.meta?.roomCode) { mutableStateOf<DotsChatMessage?>(null) }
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
        showChatDrawer = false
        selectedPlayerForAction = null
        showVoiceControlSheet = true
    }

    fun openDjSheet() {
        dismissHostKeyboardNow()
        showVoiceControlSheet = false
        showChatDrawer = false
        selectedPlayerForAction = null
        showRoomDjSheet = true
    }

    fun openChatSheet() {
        showVoiceControlSheet = false
        showRoomDjSheet = false
        selectedPlayerForAction = null
        showChatDrawer = true
    }

    fun openPlayerAction(target: GameVoicePlayer) {
        dismissHostKeyboardNow()
        showVoiceControlSheet = false
        showRoomDjSheet = false
        showChatDrawer = false
        selectedPlayerForAction = target
    }

    val roomCode = room?.meta?.roomCode.orEmpty()
    val voiceChannelId = remember(roomCode) {
        VoiceCallManager.sanitizeChannelId("dots_${roomCode.uppercase()}")
    }
    val isInVoice = voiceState.isInChannel(voiceChannelId)
    val roomDjFlow = remember(voiceChannelId, roomCode) {
        if (roomCode.isNotBlank()) VoiceCallManager.observeChannelDjState(voiceChannelId)
        else flowOf(null)
    }
    val roomDjState by roomDjFlow.collectAsStateWithLifecycle(initialValue = null)
    val djPalette = RoomDjPalette.forCurrentTheme(isChatMidnight = false)

    val presenceScope = rememberCoroutineScope()
    val myColorHexForPresence = room?.players?.get(currentUserId)?.colorHex.orEmpty()
    val chatPresenceManager = remember(roomCode, currentUserId, room?.meta?.isLocalPassAndPlay) {
        if (roomCode.isNotBlank() && currentUserId.isNotBlank() && room?.meta?.isLocalPassAndPlay != true) {
            GameChatPresenceManager(
                roomRoot = DotsRepository.ROOT_ROOMS,
                roomKey = roomCode.trim().uppercase(),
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
        chatPresenceManager?.snapshot ?: flowOf(com.example.games.GameChatPresenceSnapshot())
    }
    val chatPresence by chatPresenceFlow.collectAsStateWithLifecycle(
        initialValue = com.example.games.GameChatPresenceSnapshot()
    )

    LaunchedEffect(localDjState.toastMessage, showRoomDjSheet) {
        if (!showRoomDjSheet) {
            val msg = localDjState.toastMessage ?: return@LaunchedEffect
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            VoiceCallManager.clearDjToast()
        }
    }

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
                contextLabel = "Dots & Boxes #$roomCode",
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
                contextLabel = "Dots & Boxes #$roomCode",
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
            showChatDrawer -> {
                dismissHostKeyboardNow()
                showChatDrawer = false
            }
            room != null && room.game.phaseEnum == DotsRoomStatus.PLAYING -> showLeaveDialog = true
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
                    text = if (uiState.roomMissingConfirmed) "Dots & Boxes room closed." else "Loading room…",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                MorganPillButton(text = "Back to Games", onClick = onLeaveRoom)
            }
        }
        return
    }

    if (room.game.phaseEnum == DotsRoomStatus.CLOSED) {
        Box(
            modifier = modifier.fillMaxSize().background(colors.canvas).safeCutoutTopPadding(extraTop = 10.dp).navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    room.meta.closedReason.ifBlank { "Dots & Boxes room is closed." },
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                MorganPillButton(text = "Back to Games", onClick = onLeaveRoom)
            }
        }
        return
    }

    // Waiting Room — uses shared GameWaitingRoomView with live room chat + Agora voice
    if (room.game.phaseEnum == DotsRoomStatus.WAITING) {
        val hostPlayer = room.players[room.meta.hostUid] ?: room.orderedPlayers.firstOrNull()
        val seats = remember(room.players, room.meta.hostUid) {
            room.orderedPlayers.map { p ->
                WaitingRoomSeat(
                    uid = p.uid,
                    displayName = p.bestName,
                    avatarUrl = p.avatarUrl,
                    teamColor = p.color,
                    isHost = p.uid == room.meta.hostUid,
                    badgeText = p.initial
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
            gameTitle = "Dots & Boxes",
            configPill = "Dots & Boxes · ${room.meta.gridSizeEnum.shortBadge} · ${room.meta.maxPlayers}P",
            roomCode = room.meta.roomCode,
            voiceChannelId = voiceChannelId,
            currentUserId = currentUserId,
            currentUserName = currentUserName,
            hostUid = room.meta.hostUid,
            hostName = hostPlayer?.bestName ?: "Host",
            maxPlayers = room.meta.maxPlayers,
            seats = seats,
            messages = waitingMessages,
            autoStartsOnFull = false,
            onBack = onMinimizeToChat,
            onInviteFriends = { showInviteSheet = true },
            onSendMessage = onSendChatMessage,
            onStartMatch = onStartMatch,
            onLeaveRoom = onLeaveRoom,
            modifier = modifier
        )

        if (showInviteSheet) {
            DotsInviteFriendSheet(
                roomCode = room.meta.roomCode,
                currentUserId = currentUserId,
                availableChats = availableChats,
                directoryUsers = directoryUsers,
                onInviteUser = { targetUid ->
                    onSendDirectInvite(targetUid)
                    Toast.makeText(context, "Dots & Boxes invite sent!", Toast.LENGTH_SHORT).show()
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

    // Active / Finished Match UI
    val game = room.game
    val grid = room.meta.gridSizeEnum
    val orderedPlayers = room.orderedPlayers
    val myPlayer = room.players[currentUserId]
    val isLocalPassAndPlay = room.meta.isLocalPassAndPlay
    val isMyTurn = game.phaseEnum == DotsRoomStatus.PLAYING && (isLocalPassAndPlay || game.currentTurnUid == currentUserId)
    val isFinished = game.phaseEnum == DotsRoomStatus.FINISHED
    val turnPlayer = room.players[game.currentTurnUid]

    // Track incoming chat messages for 6s speech pills
    LaunchedEffect(room.chat.size) {
        if (lastSeenChatCount == 0) {
            lastSeenChatCount = room.chat.size
            return@LaunchedEffect
        }
        if (room.chat.size > lastSeenChatCount) {
            val newest = room.chat.lastOrNull()
            lastSeenChatCount = room.chat.size
            if (newest != null && !newest.isSystem && newest.senderUid != currentUserId) {
                if (!showChatDrawer) {
                    unreadChatCount++
                    activeSpeechPill = newest
                }
            }
        }
    }
    LaunchedEffect(activeSpeechPill?.id) {
        if (activeSpeechPill != null) {
            delay(6_000L)
            activeSpeechPill = null
        }
    }
    LaunchedEffect(showChatDrawer) {
        if (showChatDrawer) {
            unreadChatCount = 0
            activeSpeechPill = null
        } else {
            dismissHostKeyboardNow()
        }
    }

    // Reaction floating bubble
    val latestReaction = remember(room.reactions) { room.reactions.values.maxByOrNull { it.timestamp } }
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

    // Authoritative 25-second countdown progress
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(game.phase, game.turnExpiresAt) {
        if (game.phaseEnum == DotsRoomStatus.PLAYING && game.turnExpiresAt > 0L) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(200L)
            }
        }
    }
    val turnProgress = remember(game.turnExpiresAt, nowMs) {
        if (game.turnExpiresAt <= 0L) 1f
        else ((game.turnExpiresAt - nowMs).toFloat() / DotsRepository.TURN_DURATION_MS.toFloat()).coerceIn(0f, 1f)
    }

    // Synced edge-draw (170ms) + box-claim spring pop (240ms) animations + instant SoundPool audio & haptics
    val view = LocalView.current
    val reducedMotion = LocalReducedMotion.current
    val edgeDrawAnim = remember { Animatable(1f) }
    val boxPopAnim = remember { Animatable(1f) }
    val sparkAnim = remember { Animatable(1f) }
    var animatedEdgeKey by remember(roomCode) { mutableStateOf("") }
    var animatedBoxes by remember(roomCode) { mutableStateOf<List<String>>(emptyList()) }
    var lastAnimatedSeq by remember(roomCode) { mutableIntStateOf(game.moveSeq) }
    var lastRound by remember(roomCode) { mutableIntStateOf(game.roundNumber) }
    var isMoveAnimationSettled by remember(roomCode) { mutableStateOf(true) }
    var lastLocalSfxEdgeKey by remember(roomCode) { mutableStateOf("") }

    // Warm Android audio HAL + SoundPool on room entry & initialize room revision silently
    LaunchedEffect(roomCode, context) {
        GameSoundEngine.warmUp(context)
        GameHaptics.warmUp(context)
        FeedbackManager.warmUpAudioMixer()
        FeedbackManager.initializeRoomRevision(roomCode, game.moveSeq.toLong())
    }

    LaunchedEffect(game.roundNumber, game.moveSeq) {
        // A rematch starts a fresh sequence at zero. Discard the prior round's cursor
        // and animation payload so moves in the new round can animate normally.
        if (game.roundNumber != lastRound || game.moveSeq < lastAnimatedSeq) {
            lastRound = game.roundNumber
            lastAnimatedSeq = 0
            lastLocalSfxEdgeKey = ""
            FeedbackManager.resetRoomRevision(roomCode)
            animatedEdgeKey = ""
            animatedBoxes = emptyList()
            edgeDrawAnim.snapTo(1f)
            boxPopAnim.snapTo(1f)
            sparkAnim.snapTo(1f)
            isMoveAnimationSettled = true
        }
        if (game.moveSeq > lastAnimatedSeq && game.lastEdgeKey.isNotBlank()) {
            lastAnimatedSeq = game.moveSeq
            isMoveAnimationSettled = false
            animatedEdgeKey = game.lastEdgeKey
            animatedBoxes = game.lastClaimedBoxes
            val moveOrigin = if (game.lastMoveUid == currentUserId) FeedbackOrigin.LOCAL else FeedbackOrigin.REMOTE
            val isRemoteMove = moveOrigin != FeedbackOrigin.LOCAL

            if (game.lastEdgeKey != lastLocalSfxEdgeKey) {
                val claimed = game.lastClaimedBoxes.isNotEmpty()
                GameSoundEngine.play(
                    if (claimed) GameSoundEngine.GameSfxCue.BOX_CLAIM else GameSoundEngine.GameSfxCue.LINE_DRAW,
                    isRemote = isRemoteMove
                )
                if (!isRemoteMove) {
                    if (claimed) GameHaptics.onMajorEvent(view) else GameHaptics.onLineOrMove(view)
                }
            } else {
                lastLocalSfxEdgeKey = ""
            }

            withFrameNanos { }
            // Section 7: Dots line (GRAIN/H1) or completed box (PUFF/H3, one impact even for double box)
            FeedbackManager.dispatch(
                FeedbackEvent(
                    id = "dots_${roomCode}_${game.roundNumber}_${game.moveSeq}",
                    kind = if (game.lastClaimedBoxes.isNotEmpty()) FeedbackEventKind.GAME_SPECIAL_LAND else FeedbackEventKind.GAME_DOTS_LINE,
                    origin = moveOrigin,
                    roomId = roomCode,
                    revision = game.moveSeq.toLong()
                )
            )

            if (reducedMotion) {
                edgeDrawAnim.snapTo(1f)
                boxPopAnim.snapTo(1f)
                sparkAnim.snapTo(1f)
            } else {
                kotlinx.coroutines.coroutineScope {
                    val edgeJob = launch {
                        edgeDrawAnim.snapTo(0f)
                        edgeDrawAnim.animateTo(1f, tween(durationMillis = 95, easing = MorganMotion.ArriveEasing))
                    }
                    val boxJob = if (game.lastClaimedBoxes.isNotEmpty()) launch {
                        boxPopAnim.snapTo(0f)
                        boxPopAnim.animateTo(1f, tween(durationMillis = 150, easing = MorganMotion.ArriveEasing))
                    } else null
                    val sparkJob = if (game.lastClaimedBoxes.isNotEmpty()) launch {
                        sparkAnim.snapTo(0f)
                        sparkAnim.animateTo(1f, tween(durationMillis = 150, easing = MorganMotion.ArriveEasing))
                    } else null
                    edgeJob.join()
                    boxJob?.join()
                    sparkJob?.join()
                }
            }
            isMoveAnimationSettled = true
        }
    }

    // Victory fanfare once for local win after final line/box settles
    var celebratedFinishRound by remember(roomCode) { mutableIntStateOf(-1) }
    val resultReady = isMoveAnimationSettled && lastRound == game.roundNumber &&
        (game.lastEdgeKey.isBlank() || game.moveSeq == lastAnimatedSeq)
    LaunchedEffect(roomCode, game.moveSeq) {
        if (game.moveSeq > 0 && game.lastEdgeKey.isNotBlank()) {
            com.example.history.MatchHistoryRecorder.observeDotsMove(room)
        }
    }
    LaunchedEffect(game.phase, game.roundNumber, resultReady) {
        if (game.phaseEnum == DotsRoomStatus.FINISHED && resultReady && celebratedFinishRound != game.roundNumber) {
            celebratedFinishRound = game.roundNumber
            val isLocalWin = game.winnerUids.size == 1 && currentUserId in game.winnerUids
            FeedbackManager.playVictoryFanfare(
                matchResultId = "dots_win_${roomCode}_${game.roundNumber}",
                isLocalWin = isLocalWin
            )
            com.example.history.MatchHistoryRecorder.saveDotsFinish(
                room = room,
                savedByUid = currentUserId
            )
        }
    }

    val isRoomHost = currentUserId == room.meta.hostUid
    val voicePlayers = remember(orderedPlayers, room.meta.hostUid, currentUserId) {
        orderedPlayers.map { p ->
            GameVoicePlayer(
                uid = p.uid,
                name = p.bestName,
                handle = p.username.ifBlank { p.bestName },
                photoUrl = p.avatarUrl,
                accentColor = p.color,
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Unified 48.dp Zero-Clutter Top Utility Bar
            GameTopBar(
                titleLabel = if (isLocalPassAndPlay) "DOTS · LOCAL ${grid.shortBadge}" else "DOTS · ${grid.shortBadge}",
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
                    if (game.phaseEnum == DotsRoomStatus.PLAYING) showLeaveDialog = true
                    else onLeaveRoom()
                },
                onJoinVoice = { joinVoice() },
                onOpenVoiceSheet = { openVoiceSheet() },
                onOpenRoomDj = { openDjSheet() },
                onOpenChat = { openChatSheet() },
                onOpenTheme = {
                    val themes = DotsBoardTheme.entries
                    val next = themes[(themes.indexOf(selectedTheme) + 1) % themes.size]
                    DotsBoardThemePrefs.selectTheme(context, next)
                    Toast.makeText(context, "Theme: ${next.label}", Toast.LENGTH_SHORT).show()
                },
                onToggleSound = { FeedbackManager.setSoundEnabled(!soundEnabled) },
                onToggleHaptics = { FeedbackManager.setHapticsEnabled(!hapticsEnabled) },
                onLeaveMatch = {
                    if (game.phaseEnum == DotsRoomStatus.PLAYING) showLeaveDialog = true
                    else onLeaveRoom()
                },
                applyCutoutPadding = false
            )

            // 2. Fixed 36dp Out-of-Board Status Ticker
            val statusMessage = remember(game.phase, isMyTurn, isLocalPassAndPlay, turnPlayer, game.lastClaimedBoxes, game.currentChainCount, game.lastMoveUid) {
                val activeName = turnPlayer?.bestName ?: "Player"
                val isLastActor = isLocalPassAndPlay || game.lastMoveUid == currentUserId
                when {
                    isFinished -> "Match complete! ${game.boxes.size}/${grid.totalBoxes} boxes claimed"
                    game.lastClaimedBoxes.size >= 2 && isLastActor ->
                        "🔥 DOUBLE BOX! $activeName's Bonus Turn!"
                    game.currentChainCount >= 3 && isLastActor ->
                        "⚡ CHAIN ×${game.currentChainCount}! $activeName keeps going!"
                    game.lastClaimedBoxes.isNotEmpty() && isLastActor ->
                        "✨ Box Claimed! $activeName's Bonus Turn!"
                    isLocalPassAndPlay -> "$activeName's Turn · Draw a line"
                    isMyTurn -> "Your Turn · Draw a line"
                    else -> "$activeName's Turn"
                }
            }

            val isNothing = colors.isNothing
            val nothingTokens = com.example.ui.theme.nothingTokensFor(colors.isDark)
            val turnAccent = if (isNothing) nothingTokens.nothingRed else colors.primary
            val turnBg = when {
                !isMyTurn -> colors.surfaceElevated
                isNothing -> nothingTokens.nothingRedDim
                else -> colors.primary.copy(alpha = if (colors.isDark) 0.18f else 0.12f)
            }
            val turnBorder = if (isMyTurn) turnAccent.copy(alpha = 0.72f) else colors.hairline.copy(alpha = 0.65f)
            val turnInk = if (isMyTurn) {
                if (isNothing) nothingTokens.inkPrimary else colors.primary
            } else {
                colors.textPrimary
            }
            val boxCountInk = if (isNothing) nothingTokens.inkSecondary else colors.accentGold

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = turnBg,
                border = BorderStroke(1.dp, turnBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = turnInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(end = 8.dp)
                    )
                    Text(
                        text = "${game.boxes.size}/${grid.totalBoxes}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ).withTabularDigits(),
                        color = boxCountInk
                    )
                }
            }

            // 3. Live Player Scoreboard Strip (2-4 compact pods, leaf-isolated speaking + tap-for-voice-controls)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                orderedPlayers.forEach { player ->
                    val isTurn = game.phaseEnum == DotsRoomStatus.PLAYING && game.currentTurnUid == player.uid
                    val score = game.scores[player.uid] ?: 0
                    DotsPlayerScorePod(
                        player = player,
                        isSelf = player.uid == currentUserId,
                        isTurn = isTurn,
                        isInVoice = isInVoice,
                        score = score,
                        turnProgress = turnProgress,
                        isTypingInChat = chatPresence.isMemberTyping(player.uid),
                        isInChat = chatPresence.isMemberInChat(player.uid),
                        onTapOpponent = if (player.uid != currentUserId) {
                            {
                                voicePlayers.firstOrNull { it.uid == player.uid }?.let { openPlayerAction(it) }
                            }
                        } else null,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 4. Interactive DotsBoardCanvas (Centered Square Board)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                val boardDp = minOf(maxWidth, maxHeight)
                DotsBoardCanvas(
                    grid = grid,
                    theme = selectedTheme,
                    edges = game.edges,
                    boxes = game.boxes,
                    players = room.players,
                    myColor = myPlayer?.color ?: colors.primary,
                    isMyTurn = isMyTurn,
                    lastEdgeKey = game.lastEdgeKey,
                    animatedEdgeKey = animatedEdgeKey,
                    edgeDrawProgressState = edgeDrawAnim.asState(),
                    animatedBoxes = animatedBoxes,
                    boxPopScaleState = boxPopAnim.asState(),
                    sparkProgressState = sparkAnim.asState(),
                    onClaimEdge = { edgeKey ->
                        val claimsBox = doesEdgeClaimBox(grid, game.edges, edgeKey)
                        lastLocalSfxEdgeKey = edgeKey
                        GameSoundEngine.play(
                            if (claimsBox) GameSoundEngine.GameSfxCue.BOX_CLAIM else GameSoundEngine.GameSfxCue.LINE_DRAW
                        )
                        if (claimsBox) GameHaptics.onMajorEvent(view) else GameHaptics.onLineOrMove(view)
                        onDrawEdge(edgeKey)
                    },
                    modifier = Modifier
                        .size(boardDp)
                        .testTag("dots_board_canvas")
                )
            }

            // 5. Slim 48.dp Quick Emoji Dock (Chat & Voice live cleanly in unified GameTopBar)
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = colors.surfaceElevated,
                border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.65f)),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                val gameEmojis by com.example.data.ReactionPreferences.gameEmojis.collectAsStateWithLifecycle()
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    gameEmojis.forEach { emoji ->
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
                            Text(text = emoji, fontSize = 20.sp)
                        }
                    }
                }
            }
        }

        com.example.video.GameVideoBubblesOverlay(
            gameKey = "dots",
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

        // Reaction Floating Toast
        AnimatedVisibility(
            visible = activeReactionBubble != null,
            enter = fadeIn() + scaleIn(initialScale = 0.7f),
            exit = fadeOut() + scaleOut(targetScale = 0.8f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 92.dp)
        ) {
            val pair = activeReactionBubble
            if (pair != null) {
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

        // 6-second Speech Pill for Incoming Chat
        AnimatedVisibility(
            visible = activeSpeechPill != null && !showChatDrawer,
            enter = fadeIn() + scaleIn(initialScale = 0.9f),
            exit = fadeOut() + scaleOut(targetScale = 0.92f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 66.dp, start = 18.dp, end = 18.dp)
        ) {
            val pill = activeSpeechPill
            if (pill != null) {
                Surface(
                    onClick = { openChatSheet() },
                    shape = RoundedCornerShape(20.dp),
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.2.dp, colors.primary.copy(alpha = 0.65f)),
                    shadowElevation = 10.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${pill.senderName}:",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.primary
                        )
                        Text(
                            text = if (pill.text.isNotBlank()) pill.text else "Sent a sticker ✨",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 220.dp)
                        )
                    }
                }
            }
        }

        // Victory Confetti & Ranked Podium Overlay
        if (isFinished && resultReady) {
            val isLocalWinner = game.winnerUids.size == 1 && currentUserId in game.winnerUids
            val ranked = remember(orderedPlayers, game.scores) {
                orderedPlayers.sortedByDescending { game.scores[it.uid] ?: 0 }
            }
            val isTie = game.winnerUids.size > 1
            val topWinner = room.players[game.winnerUids.firstOrNull().orEmpty()]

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
                        .tokenFResultReveal(visible = true, showGoldSweep = isLocalWinner, cornerRadius = 22.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = colors.accentGold,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = if (isTie) {
                                "It's a Tie!"
                            } else if (currentUserId in game.winnerUids) {
                                "You Won! 🏆"
                            } else {
                                "${topWinner?.bestName ?: "Friend"} Won!"
                            },
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center
                        )

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            ranked.forEachIndexed { idx, player ->
                                val score = game.scores[player.uid] ?: 0
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (idx == 0) player.color.copy(alpha = 0.16f) else colors.surfaceElevated,
                                    border = BorderStroke(
                                        1.dp,
                                        if (idx == 0) player.color else colors.hairline.copy(alpha = 0.6f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "#${idx + 1}",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontFamily = GeistMonoFontFamily,
                                                fontWeight = FontWeight.ExtraBold
                                            ).withTabularDigits(),
                                            color = if (idx == 0) colors.accentGold else colors.textSecondary
                                        )
                                        MorganSquircleAvatar(
                                            name = player.bestName,
                                            photoUrl = player.avatarUrl,
                                            size = 32.dp
                                        )
                                        Text(
                                            text = player.bestName,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                            color = colors.textPrimary,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "$score boxes",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontFamily = GeistMonoFontFamily,
                                                fontWeight = FontWeight.ExtraBold
                                            ).withTabularDigits(),
                                            color = player.color
                                        )
                                    }
                                }
                            }
                        }

                        val myReady = game.rematchReady[currentUserId] == true
                        val readyCount = orderedPlayers.count { game.rematchReady[it.uid] == true }
                        var showDotsFlexCard by remember(room.meta.roomCode, game.roundNumber) { mutableStateOf(false) }

                        com.example.ui.flex.FlexCardActionButton(
                            text = "Share Flex Card",
                            onClick = { showDotsFlexCard = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dots_flex_card_button")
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
                                text = if (myReady) "Ready ✓ ($readyCount/${orderedPlayers.size})" else "Rematch",
                                enabled = !myReady,
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    onRequestRematch()
                                },
                                height = 48.dp,
                                modifier = Modifier
                                    .weight(1.4f)
                                    .testTag("dots_rematch_button")
                            )
                        }

                        if (showDotsFlexCard) {
                            val flexData = remember(room.meta.roomCode, game.roundNumber, currentUserId) {
                                com.example.ui.flex.FlexCardData.TabletopMatchFlex.fromDotsRoom(
                                    room = room,
                                    currentUserId = currentUserId
                                )
                            }
                            com.example.ui.flex.FlexCardPreviewSheet(
                                data = flexData,
                                onDismiss = { showDotsFlexCard = false }
                            )
                        }
                    }
                }
            }
            // Non-blocking lively particle confetti bursting above the finished match card
            com.example.games.VictoryConfettiCannon(
                triggerKey = "dots_${room.meta.roomCode}_${game.roundNumber}_${game.winnerUids.joinToString(",")}",
                style = if (isTie) com.example.games.ConfettiStyle.COMPLETION else com.example.games.ConfettiStyle.DOTS,
                isBigWin = !isTie && (isLocalWinner || room.meta.isLocalPassAndPlay),
                modifier = Modifier.fillMaxSize()
            )
        }

        // Modern Compact Floating Room Chat Sheet with live Typing & In Chat presence
        if (showChatDrawer) {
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
                quickTaunts = DOTS_QUICK_BANTER,
                presenceSnapshot = chatPresence,
                playerCount = room.players.size,
                onDraftChanged = { chatPresenceManager?.onDraftChanged(it) },
                onClearTyping = { chatPresenceManager?.clearTyping() },
                onSetInChat = { chatPresenceManager?.setInChat(it) },
                onSendMessage = { text -> onSendChatMessage(text, "") },
                onSendGif = { media -> onSendChatMessage("", media.removePrefix("sticker://")) },
                gifUploadChatId = "dots_chat",
                onDismiss = { showChatDrawer = false },
                sheetTestTag = "dots_chat_overlay"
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
            shape = RoundedCornerShape(24.dp),
            containerColor = colors.surface,
            title = {
                Text(
                    "Leave Dots & Boxes?",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    "If fewer than 2 players remain, this room will close.",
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
}

private fun doesEdgeClaimBox(
    grid: DotsGridSize,
    existingEdges: Map<String, String>,
    edgeKey: String
): Boolean {
    val parts = edgeKey.split("_")
    if (parts.size != 3) return false
    val r = parts[1].toIntOrNull() ?: return false
    val c = parts[2].toIntOrNull() ?: return false
    fun has(k: String) = existingEdges.containsKey(k)
    return when (parts[0]) {
        "h" -> {
            val above = r > 0 && has("h_${r - 1}_$c") && has("v_${r - 1}_$c") && has("v_${r - 1}_${c + 1}")
            val below = r < grid.rows && has("h_${r + 1}_$c") && has("v_${r}_$c") && has("v_${r}_${c + 1}")
            above || below
        }
        "v" -> {
            val left = c > 0 && has("v_${r}_${c - 1}") && has("h_${r}_${c - 1}") && has("h_${r + 1}_${c - 1}")
            val right = c < grid.cols && has("v_${r}_${c + 1}") && has("h_${r}_$c") && has("h_${r + 1}_$c")
            left || right
        }
        else -> false
    }
}

/**
 * 60/120fps Interactive Dots & Boxes Canvas supporting BOTH forgiving Tap-Near-Edge (`0.40 * cellSize`)
 * and smooth Dot-to-Dot Drag with glowing dashed candidate preview.
 */
@Composable
private fun DotsBoardCanvas(
    grid: DotsGridSize,
    theme: DotsBoardTheme,
    edges: Map<String, String>,
    boxes: Map<String, String>,
    players: Map<String, DotsPlayer>,
    myColor: Color,
    isMyTurn: Boolean,
    lastEdgeKey: String,
    animatedEdgeKey: String,
    edgeDrawProgressState: State<Float>,
    animatedBoxes: List<String>,
    boxPopScaleState: State<Float>,
    sparkProgressState: State<Float>,
    onClaimEdge: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var canvasPx by remember { mutableIntStateOf(0) }
    var dragStartDot by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var dragCandidateEdge by remember { mutableStateOf<String?>(null) }

    fun dotCenter(r: Int, c: Int, boardPx: Float): Offset {
        val pad = boardPx * 0.085f
        val usable = boardPx - pad * 2f
        val stepX = usable / grid.cols.toFloat()
        val stepY = usable / grid.rows.toFloat()
        return Offset(pad + c * stepX, pad + r * stepY)
    }

    val densityLocal = LocalDensity.current
    val minEdgeHitPx = with(densityLocal) { 22.dp.toPx() }

    fun findClosestUnclaimedEdge(tap: Offset, boardPx: Float): String? {
        if (boardPx <= 0f) return null
        val pad = boardPx * 0.085f
        val usable = boardPx - pad * 2f
        val cellSize = usable / maxOf(grid.rows, grid.cols).toFloat()
        val threshold = (cellSize * 0.46f).coerceAtLeast(minEdgeHitPx)

        var bestKey: String? = null
        var bestDist = threshold

        fun distToSegment(p: Offset, a: Offset, b: Offset): Float {
            val dx = b.x - a.x
            val dy = b.y - a.y
            val lenSq = dx * dx + dy * dy
            if (lenSq <= 0.0001f) return hypot(p.x - a.x, p.y - a.y)
            val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0f, 1f)
            val projX = a.x + t * dx
            val projY = a.y + t * dy
            return hypot(p.x - projX, p.y - projY)
        }

        for (r in 0..grid.rows) {
            for (c in 0 until grid.cols) {
                val key = "h_${r}_${c}"
                if (edges.containsKey(key)) continue
                val d = distToSegment(tap, dotCenter(r, c, boardPx), dotCenter(r, c + 1, boardPx))
                if (d < bestDist) {
                    bestDist = d
                    bestKey = key
                }
            }
        }
        for (r in 0 until grid.rows) {
            for (c in 0..grid.cols) {
                val key = "v_${r}_${c}"
                if (edges.containsKey(key)) continue
                val d = distToSegment(tap, dotCenter(r, c, boardPx), dotCenter(r + 1, c, boardPx))
                if (d < bestDist) {
                    bestDist = d
                    bestKey = key
                }
            }
        }
        return bestKey
    }

    fun findNearestDot(pos: Offset, boardPx: Float): Pair<Int, Int>? {
        if (boardPx <= 0f) return null
        val pad = boardPx * 0.085f
        val usable = boardPx - pad * 2f
        val cellSize = usable / maxOf(grid.rows, grid.cols).toFloat()
        var best: Pair<Int, Int>? = null
        var bestDist = cellSize * 0.48f
        for (r in 0..grid.rows) {
            for (c in 0..grid.cols) {
                val pt = dotCenter(r, c, boardPx)
                val d = hypot(pos.x - pt.x, pos.y - pt.y)
                if (d < bestDist) {
                    bestDist = d
                    best = r to c
                }
            }
        }
        return best
    }

    fun resolveDragEdge(startDot: Pair<Int, Int>, currentPos: Offset, boardPx: Float): String? {
        val origin = dotCenter(startDot.first, startDot.second, boardPx)
        val dx = currentPos.x - origin.x
        val dy = currentPos.y - origin.y
        val pad = boardPx * 0.085f
        val cellSize = (boardPx - pad * 2f) / maxOf(grid.rows, grid.cols).toFloat()
        if (hypot(dx, dy) < cellSize * 0.22f) return null

        val candidate = if (abs(dx) >= abs(dy)) {
            if (dx > 0 && startDot.second < grid.cols) "h_${startDot.first}_${startDot.second}"
            else if (dx < 0 && startDot.second > 0) "h_${startDot.first}_${startDot.second - 1}"
            else null
        } else {
            if (dy > 0 && startDot.first < grid.rows) "v_${startDot.first}_${startDot.second}"
            else if (dy < 0 && startDot.first > 0) "v_${startDot.first - 1}_${startDot.second}"
            else null
        }
        return candidate?.takeIf { !edges.containsKey(it) }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = theme.paperBg,
        border = BorderStroke(2.dp, theme.frameBorder),
        shadowElevation = 10.dp,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { canvasPx = it.width }
                .pointerInput(grid, edges, isMyTurn, canvasPx) {
                    detectTapGestures { offset ->
                        if (!isMyTurn || canvasPx <= 0) return@detectTapGestures
                        val found = findClosestUnclaimedEdge(offset, canvasPx.toFloat())
                        if (found != null) {
                            onClaimEdge(found)
                        } else {
                            FeedbackManager.playInvalidAction()
                        }
                    }
                }
                .pointerInput(grid, edges, isMyTurn, canvasPx) {
                    detectDragGestures(
                        onDragStart = { start ->
                            if (!isMyTurn || canvasPx <= 0) return@detectDragGestures
                            dragStartDot = findNearestDot(start, canvasPx.toFloat())
                            dragCandidateEdge = null
                        },
                        onDrag = { change, _ ->
                            val startDot = dragStartDot ?: return@detectDragGestures
                            change.consume()
                            dragCandidateEdge = resolveDragEdge(startDot, change.position, canvasPx.toFloat())
                        },
                        onDragEnd = {
                            val chosen = dragCandidateEdge
                            dragStartDot = null
                            dragCandidateEdge = null
                            if (chosen != null && isMyTurn) {
                                onClaimEdge(chosen)
                            }
                        },
                        onDragCancel = {
                            dragStartDot = null
                            dragCandidateEdge = null
                        }
                    )
                }
        ) {
            // Static Guide Tracks Layer — cached Path via drawWithCache so guide lines never recalculate on animation frames
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {}
                    .drawWithCache {
                        val w = size.width
                        val pad = w * 0.085f
                        val usable = w - pad * 2f
                        val stepX = usable / grid.cols.toFloat()
                        val stepY = usable / grid.rows.toFloat()
                        fun pt(r: Int, c: Int) = Offset(pad + c * stepX, pad + r * stepY)

                        val guidePath = Path().apply {
                            for (r in 0..grid.rows) {
                                for (c in 0 until grid.cols) {
                                    val a = pt(r, c)
                                    val b = pt(r, c + 1)
                                    moveTo(a.x, a.y)
                                    lineTo(b.x, b.y)
                                }
                            }
                            for (r in 0 until grid.rows) {
                                for (c in 0..grid.cols) {
                                    val a = pt(r, c)
                                    val b = pt(r + 1, c)
                                    moveTo(a.x, a.y)
                                    lineTo(b.x, b.y)
                                }
                            }
                        }
                        val guideColor = theme.guideLine
                        onDrawBehind {
                            drawPath(
                                path = guidePath,
                                color = guideColor,
                                style = Stroke(width = 2.5f, cap = StrokeCap.Round)
                            )
                        }
                    }
            )

            // Hoist all paints, PathEffects, scratch Paths, gradients, and coordinate parsing out of onDraw (B-09).
            val boldSansTypeface = remember { Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
            val monogramPaint = remember(boldSansTypeface) {
                AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                    textAlign = AndroidPaint.Align.CENTER
                    typeface = boldSansTypeface
                }
            }
            val monogramShadowPaint = remember(boldSansTypeface) {
                AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                    textAlign = AndroidPaint.Align.CENTER
                    typeface = boldSansTypeface
                    color = 0x55000000
                }
            }
            val candidateDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(16f, 12f), 0f) }
            val boxClipPath = remember { Path() }
            val hatchPath = remember { Path() }
            val studDomeBrush = remember(theme.dotFill, theme.dotBorder) {
                val highlight = androidx.compose.ui.graphics.lerp(theme.dotFill, Color.White, 0.36f)
                val shadow = androidx.compose.ui.graphics.lerp(theme.dotFill, theme.dotBorder, 0.45f)
                Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to highlight,
                        0.58f to theme.dotFill,
                        1.0f to shadow
                    ),
                    center = Offset(-0.28f, -0.30f),
                    radius = 1.32f
                )
            }
            val parsedBoxes = remember(boxes) {
                buildList(boxes.size) {
                    for ((boxKey, ownerUid) in boxes) {
                        val u1 = boxKey.indexOf('_')
                        val u2 = if (u1 >= 0) boxKey.indexOf('_', u1 + 1) else -1
                        if (u1 < 0 || u2 < 0) continue
                        val br = boxKey.substring(u1 + 1, u2).toIntOrNull() ?: continue
                        val bc = boxKey.substring(u2 + 1).toIntOrNull() ?: continue
                        add(DotsParsedBox(boxKey, br, bc, ownerUid))
                    }
                }
            }
            val parsedEdges = remember(edges) {
                buildList(edges.size) {
                    for ((edgeKey, ownerUid) in edges) {
                        val u1 = edgeKey.indexOf('_')
                        val u2 = if (u1 >= 0) edgeKey.indexOf('_', u1 + 1) else -1
                        if (u1 < 0 || u2 < 0) continue
                        val isHoriz = when (edgeKey[0]) {
                            'h' -> true
                            'v' -> false
                            else -> continue
                        }
                        val er = edgeKey.substring(u1 + 1, u2).toIntOrNull() ?: continue
                        val ec = edgeKey.substring(u2 + 1).toIntOrNull() ?: continue
                        add(DotsParsedEdge(edgeKey, isHoriz, er, ec, ownerUid))
                    }
                }
            }
            val parsedCandidate = remember(dragCandidateEdge) {
                val cand = dragCandidateEdge ?: return@remember null
                val u1 = cand.indexOf('_')
                val u2 = if (u1 >= 0) cand.indexOf('_', u1 + 1) else -1
                if (u1 < 0 || u2 < 0) return@remember null
                val isHoriz = when (cand[0]) {
                    'h' -> true
                    'v' -> false
                    else -> return@remember null
                }
                val er = cand.substring(u1 + 1, u2).toIntOrNull() ?: return@remember null
                val ec = cand.substring(u2 + 1).toIntOrNull() ?: return@remember null
                DotsParsedEdge(cand, isHoriz, er, ec, "")
            }
            val animatedEdgeVertices = remember(animatedEdgeKey) {
                if (animatedEdgeKey.isBlank()) return@remember null
                val u1 = animatedEdgeKey.indexOf('_')
                val u2 = if (u1 >= 0) animatedEdgeKey.indexOf('_', u1 + 1) else -1
                if (u1 < 0 || u2 < 0) return@remember null
                val er = animatedEdgeKey.substring(u1 + 1, u2).toIntOrNull() ?: return@remember null
                val ec = animatedEdgeKey.substring(u2 + 1).toIntOrNull() ?: return@remember null
                when (animatedEdgeKey[0]) {
                    'h' -> (er to ec) to (er to (ec + 1))
                    'v' -> (er to ec) to ((er + 1) to ec)
                    else -> null
                }
            }
            val animatedBoxSet = remember(animatedBoxes) { animatedBoxes.toSet() }
            val boxRimStroke = remember(densityLocal) { with(densityLocal) { Stroke(width = 1.dp.toPx()) } }
            val hatchStroke = remember(densityLocal) { with(densityLocal) { Stroke(width = 1.1.dp.toPx()) } }
            val comboPulseStroke = remember(densityLocal) { with(densityLocal) { Stroke(width = 2.4.dp.toPx()) } }
            val comboGlowStroke = remember(densityLocal) { with(densityLocal) { Stroke(width = 5.5.dp.toPx()) } }

            // Dynamic Claimed Boxes, Ink Edges & Beveled Metallic Studs Layer (reads Animatable States strictly in DrawScope)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val edgeDrawProgress = edgeDrawProgressState.value
                val boxPopScale = boxPopScaleState.value
                val sparkProgress = sparkProgressState.value
                val w = size.width
                val pad = w * 0.085f
                val usable = w - pad * 2f
                val stepX = usable / grid.cols.toFloat()
                val stepY = usable / grid.rows.toFloat()
                val strokeWidth = (stepX * 0.14f).coerceIn(7f, 15f)
                val dotRadius = (stepX * 0.125f).coerceIn(6.5f, 12.5f)
                val cornerR = stepX * 0.14f
                val inset = stepX * 0.10f
                val boxW = stepX - inset * 2f
                val boxH = stepY - inset * 2f

                monogramPaint.textSize = (stepX * 0.36f).coerceIn(18f, 44f)
                monogramShadowPaint.textSize = monogramPaint.textSize
                val fontMetrics = monogramPaint.fontMetrics
                val baselineShift = -(fontMetrics.ascent + fontMetrics.descent) / 2f

                fun ptX(c: Int) = pad + c * stepX
                fun ptY(r: Int) = pad + r * stepY

                // 2. Claimed Boxes with Foil Diagonal Cross-Hatch, Embossed Monogram & Chain Combo Pulse
                for (i in parsedBoxes.indices) {
                    val box = parsedBoxes[i]
                    val owner = players[box.ownerUid]
                    val ownerColor = owner?.color ?: myColor
                    val isNewlyPopped = box.key in animatedBoxSet
                    val fillFraction = if (isNewlyPopped) boxPopScale.coerceIn(0f, 1f) else 1f

                    val left = ptX(box.col) + inset
                    val top = ptY(box.row) + inset
                    val cx = left + boxW * 0.5f
                    val cy = top + boxH * 0.5f

                    drawRoundRect(
                        color = ownerColor.copy(alpha = 0.20f * fillFraction),
                        topLeft = Offset(left, top),
                        size = Size(boxW, boxH),
                        cornerRadius = CornerRadius(cornerR, cornerR)
                    )

                    // Subtle diagonal foil cross-hatch clipped to rounded box interior
                    boxClipPath.reset()
                    boxClipPath.addRoundRect(
                        RoundRect(left, top, left + boxW, top + boxH, CornerRadius(cornerR, cornerR))
                    )
                    clipPath(boxClipPath) {
                        hatchPath.reset()
                        val hStep = (boxW / 4.5f).coerceAtLeast(10f)
                        var hx = left - boxH
                        while (hx < left + boxW + boxH) {
                            hatchPath.moveTo(hx, top + boxH)
                            hatchPath.lineTo(hx + boxH, top)
                            hx += hStep
                        }
                        drawPath(
                            path = hatchPath,
                            color = ownerColor.copy(alpha = 0.12f * fillFraction),
                            style = hatchStroke
                        )
                    }

                    // Crisp inner foil hairline rim
                    drawRoundRect(
                        color = ownerColor.copy(alpha = 0.42f * fillFraction),
                        topLeft = Offset(left + 0.5f, top + 0.5f),
                        size = Size(boxW - 1f, boxH - 1f),
                        cornerRadius = CornerRadius(cornerR, cornerR),
                        style = boxRimStroke
                    )

                    // Embossed player monogram initial (1.5px shadow + crisp ink)
                    val initial = owner?.initial ?: "P"
                    val textY = cy + baselineShift
                    monogramShadowPaint.alpha = (if (theme.monogramTextOnDark) 115 else 65)
                    drawContext.canvas.nativeCanvas.drawText(initial, cx, textY + 1.5f, monogramShadowPaint)
                    monogramPaint.color = if (theme.monogramTextOnDark) {
                        ownerColor.copy(alpha = 0.96f).toArgb()
                    } else {
                        ownerColor.toArgb()
                    }
                    drawContext.canvas.nativeCanvas.drawText(initial, cx, textY, monogramPaint)

                    // Chain combo pulse glow halo + crisp ring + radial mini-sparks on newly claimed box
                    if (isNewlyPopped && sparkProgress < 1f) {
                        val sparkAlpha = (1f - sparkProgress).coerceIn(0f, 1f)
                        val isMultiChain = animatedBoxSet.size >= 2
                        val pulseInset = inset * (1f - sparkProgress * 0.65f)
                        val glowColor = if (isMultiChain) Color(0xFFF59E0B) else ownerColor
                        drawRoundRect(
                            color = glowColor.copy(alpha = (if (isMultiChain) 0.34f else 0.22f) * sparkAlpha),
                            topLeft = Offset(ptX(box.col) + pulseInset, ptY(box.row) + pulseInset),
                            size = Size(stepX - pulseInset * 2f, stepY - pulseInset * 2f),
                            cornerRadius = CornerRadius(cornerR * 1.15f, cornerR * 1.15f),
                            style = comboGlowStroke
                        )
                        drawRoundRect(
                            color = ownerColor.copy(alpha = 0.72f * sparkAlpha),
                            topLeft = Offset(ptX(box.col) + pulseInset, ptY(box.row) + pulseInset),
                            size = Size(stepX - pulseInset * 2f, stepY - pulseInset * 2f),
                            cornerRadius = CornerRadius(cornerR * 1.1f, cornerR * 1.1f),
                            style = comboPulseStroke
                        )
                        val sparkDist = stepX * (0.18f + 0.42f * sparkProgress)
                        val sparkCount = if (isMultiChain) 10 else 8
                        for (k in 0 until sparkCount) {
                            val angle = (k * (2.0 * PI / sparkCount)).toFloat()
                            drawCircle(
                                color = (if (isMultiChain && k % 2 == 0) glowColor else ownerColor).copy(alpha = sparkAlpha),
                                radius = (4.8f * (1f - sparkProgress * 0.45f)).coerceAtLeast(1.6f),
                                center = Offset(cx + cos(angle) * sparkDist, cy + sin(angle) * sparkDist)
                            )
                        }
                    }
                }

                // 3. Drag-to-Draw Dashed Glowing Candidate Line
                parsedCandidate?.let { cand ->
                    val ax = ptX(cand.col)
                    val ay = ptY(cand.row)
                    val bx = ptX(if (cand.isHoriz) cand.col + 1 else cand.col)
                    val by = ptY(if (cand.isHoriz) cand.row else cand.row + 1)
                    drawLine(
                        color = myColor.copy(alpha = 0.35f),
                        start = Offset(ax, ay),
                        end = Offset(bx, by),
                        strokeWidth = strokeWidth * 1.7f,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = myColor,
                        start = Offset(ax, ay),
                        end = Offset(bx, by),
                        strokeWidth = strokeWidth * 0.9f,
                        cap = StrokeCap.Round,
                        pathEffect = candidateDashEffect
                    )
                }

                // 4. Elevated Claimed Edges (soft shadow + body + thin inner specular ridge)
                val pulseEndpoints = if (edgeDrawProgress in 0.01f..1.15f) animatedEdgeVertices else null
                val pv1 = pulseEndpoints?.first
                val pv2 = pulseEndpoints?.second

                for (i in parsedEdges.indices) {
                    val edge = parsedEdges[i]
                    val ax = ptX(edge.col)
                    val ay = ptY(edge.row)
                    val bx = ptX(if (edge.isHoriz) edge.col + 1 else edge.col)
                    val by = ptY(if (edge.isHoriz) edge.row else edge.row + 1)
                    val ownerColor = players[edge.ownerUid]?.color ?: myColor
                    val isLast = edge.key == lastEdgeKey
                    val t = if (edge.key == animatedEdgeKey) edgeDrawProgress.coerceIn(0f, 1f) else 1f
                    val midX = (ax + bx) * 0.5f
                    val midY = (ay + by) * 0.5f
                    val sx = midX + (ax - midX) * t
                    val sy = midY + (ay - midY) * t
                    val ex = midX + (bx - midX) * t
                    val ey = midY + (by - midY) * t
                    val startPt = Offset(sx, sy)
                    val endPt = Offset(ex, ey)

                    if (isLast) {
                        drawLine(
                            color = ownerColor.copy(alpha = 0.32f),
                            start = startPt,
                            end = endPt,
                            strokeWidth = strokeWidth * 2.0f,
                            cap = StrokeCap.Round
                        )
                    }
                    // Soft grounded elevation shadow
                    val shadowOffY = strokeWidth * 0.22f
                    drawLine(
                        color = Color.Black.copy(alpha = 0.26f),
                        start = Offset(sx, sy + shadowOffY),
                        end = Offset(ex, ey + shadowOffY),
                        strokeWidth = strokeWidth * 1.06f,
                        cap = StrokeCap.Round
                    )
                    // Primary ink stroke
                    drawLine(
                        color = ownerColor,
                        start = startPt,
                        end = endPt,
                        strokeWidth = strokeWidth,
                        cap = StrokeCap.Round
                    )
                    // Thin inner top/left specular ridge
                    val ridgeOff = -strokeWidth * 0.22f
                    drawLine(
                        color = Color.White.copy(alpha = 0.30f),
                        start = if (edge.isHoriz) Offset(sx, sy + ridgeOff) else Offset(sx + ridgeOff, sy),
                        end = if (edge.isHoriz) Offset(ex, ey + ridgeOff) else Offset(ex + ridgeOff, ey),
                        strokeWidth = (strokeWidth * 0.28f).coerceAtLeast(1.5f),
                        cap = StrokeCap.Round
                    )
                }

                // 5. Beveled Metallic Studs on Top (contact shadow + machined rim + radial dome + specular glint)
                val vertexPulseMul = 1f + 0.24f * kotlin.math.sin(edgeDrawProgress.coerceIn(0f, 1f) * PI).toFloat()
                for (r in 0..grid.rows) {
                    val cy = ptY(r)
                    for (c in 0..grid.cols) {
                        val cx = ptX(c)
                        val center = Offset(cx, cy)
                        val isDragOrigin = dragStartDot?.let { it.first == r && it.second == c } == true
                        val isConnectedPulse = (pv1 != null && pv1.first == r && pv1.second == c) ||
                            (pv2 != null && pv2.first == r && pv2.second == c)
                        val rScaled = if (isConnectedPulse) dotRadius * vertexPulseMul else dotRadius
                        if (isDragOrigin) {
                            drawCircle(
                                color = myColor.copy(alpha = 0.35f),
                                radius = dotRadius * 1.9f,
                                center = center
                            )
                        }
                        // Contact shadow
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.32f),
                            radius = rScaled + 2.0f,
                            center = Offset(cx, cy + 2.0f)
                        )
                        // Outer chamfered bezel rim
                        drawCircle(
                            color = theme.dotBorder,
                            radius = rScaled + 1.8f,
                            center = center
                        )
                        // Radial metallic dome gradient (zero alloc via unit-space transform)
                        withTransform({
                            translate(cx, cy)
                            scale(rScaled, rScaled, pivot = Offset.Zero)
                        }) {
                            drawCircle(brush = studDomeBrush, radius = 1f, center = Offset.Zero)
                        }
                        // Crisp top-left specular glint
                        drawCircle(
                            color = Color.White.copy(alpha = 0.56f),
                            radius = (rScaled * 0.24f).coerceAtLeast(1.2f),
                            center = Offset(cx - rScaled * 0.30f, cy - rScaled * 0.32f)
                        )
                    }
                }
            }
        }
    }
}

private class DotsParsedBox(val key: String, val row: Int, val col: Int, val ownerUid: String)
private class DotsParsedEdge(val key: String, val isHoriz: Boolean, val row: Int, val col: Int, val ownerUid: String)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DotsInGameChatOverlay(
    messages: List<DotsChatMessage>,
    currentUserId: String,
    onSendMessage: (text: String, stickerId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MorganTheme.colors
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val view = LocalView.current
    val focusRequester = remember { FocusRequester() }
    val coroutineScope = rememberCoroutineScope()
    var draft by remember { mutableStateOf("") }
    var showStickers by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val isImeVisible = WindowInsets.isImeVisible
    var quickBarManualOverride by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(isImeVisible) {
        // Collapse quick bar automatically when typing so messages get maximum height
        quickBarManualOverride = null
    }
    val showQuickBar = quickBarManualOverride ?: !isImeVisible

    val reversedMessages = remember(messages) { messages.asReversed() }
    val isScrolledUp by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 1 || listState.firstVisibleItemScrollOffset > 80
        }
    }

    fun dismissKeyboardNow() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
    }

    fun dismissClean() {
        dismissKeyboardNow()
        onDismiss()
    }

    BackHandler(enabled = true) { dismissClean() }

    DisposableEffect(Unit) {
        onDispose {
            dismissKeyboardNow()
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty() && !isScrolledUp) {
            runCatching { listState.animateScrollToItem(0) }
        }
    }

    fun sendNow() {
        val clean = draft.trim()
        if (clean.isEmpty()) return
        FeedbackManager.playMessageSent()
        onSendMessage(clean, "")
        draft = ""
        showStickers = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { dismissClean() }
            )
            .padding(top = safeCutoutTopPadding(extraTop = 12.dp)),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = colors.surface,
            border = BorderStroke(0.8.dp, colors.hairline.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .fillMaxHeight(0.84f)
                .imePadding()
                .navigationBarsPadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("dots_chat_overlay")
        ) {
            val swipeDismissThresholdPx = with(LocalDensity.current) { 36.dp.toPx() }
            Column(modifier = Modifier.fillMaxSize()) {
                // Slim 48dp header (swipe down to dismiss)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .pointerInput(Unit) {
                            var dragSum = 0f
                            var dismissed = false
                            detectVerticalDragGestures(
                                onDragStart = {
                                    dragSum = 0f
                                    dismissed = false
                                },
                                onDragEnd = {
                                    dragSum = 0f
                                    dismissed = false
                                },
                                onDragCancel = {
                                    dragSum = 0f
                                    dismissed = false
                                },
                                onVerticalDrag = { _, dragAmount ->
                                    if (!dismissed && dragAmount > 0f) {
                                        dragSum += dragAmount
                                        if (dragSum >= swipeDismissThresholdPx) {
                                            dismissed = true
                                            dismissClean()
                                        }
                                    }
                                }
                            )
                        }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChatBubble,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Room Chat",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            ),
                            color = colors.textPrimary
                        )
                    }
                    Surface(
                        onClick = { dismissClean() },
                        shape = CircleShape,
                        color = colors.surfaceElevated.copy(alpha = 0.85f),
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("dots_close_chat_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close chat",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(
                    thickness = 0.8.dp,
                    color = colors.hairline.copy(alpha = 0.35f)
                )

                // Weighted Message Viewport (reverseLayout = true)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    LazyColumn(
                        state = listState,
                        reverseLayout = true,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (reversedMessages.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (colors.isDark) Color.White.copy(alpha = 0.06f) else colors.surfaceElevated
                                    ) {
                                        Text(
                                            text = "Say hello to the room!",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                            color = colors.textSecondary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            items(
                                items = reversedMessages,
                                key = { it.id },
                                contentType = { msg ->
                                    when {
                                        msg.isSystem || msg.senderUid == "system" || msg.senderUid.isBlank() -> "system"
                                        msg.stickerId.isNotBlank() -> "sticker"
                                        else -> "text"
                                    }
                                }
                            ) { msg ->
                                val isMine = msg.senderUid == currentUserId
                                if (msg.isSystem || msg.senderUid == "system" || msg.senderUid.isBlank()) {
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = if (colors.isDark) Color.White.copy(alpha = 0.06f) else colors.surfaceElevated
                                        ) {
                                            Text(
                                                text = msg.text,
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                                color = colors.textSecondary,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                } else {
                                    val kinetic = remember(msg.stickerId) {
                                        if (msg.stickerId.isNotBlank()) {
                                            KineticStickerPack.all.firstOrNull { it.id == msg.stickerId }
                                        } else null
                                    }
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        if (!isMine && (kinetic != null || msg.stickerId.startsWith("http", ignoreCase = true))) {
                                            Text(
                                                text = msg.senderName,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp
                                                ),
                                                color = colors.accentGold
                                            )
                                        }
                                        if (kinetic != null) {
                                            Box(
                                                modifier = Modifier
                                                    .size(86.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                            ) {
                                                KineticStickerCard(
                                                    sticker = kinetic,
                                                    compact = true,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        } else if (msg.stickerId.startsWith("http", ignoreCase = true)) {
                                            AsyncImage(
                                                model = msg.stickerId,
                                                contentDescription = "Sticker",
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier
                                                    .size(86.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                            )
                                        } else {
                                            Surface(
                                                shape = RoundedCornerShape(16.dp),
                                                color = if (isMine) {
                                                    colors.primary.copy(alpha = 0.22f)
                                                } else {
                                                    colors.surfaceElevated.copy(alpha = 0.92f)
                                                },
                                                modifier = Modifier.widthIn(max = 280.dp)
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    if (!isMine) {
                                                        Text(
                                                            text = msg.senderName,
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                fontWeight = FontWeight.Bold,
                                                                fontSize = 11.sp
                                                            ),
                                                            color = colors.accentGold
                                                        )
                                                    }
                                                    Text(
                                                        text = msg.text,
                                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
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

                    androidx.compose.animation.AnimatedVisibility(
                        visible = isScrolledUp && reversedMessages.isNotEmpty(),
                        enter = fadeIn() + scaleIn(),
                        exit = fadeOut() + scaleOut(),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 8.dp)
                    ) {
                        Surface(
                            onClick = {
                                coroutineScope.launch {
                                    runCatching { listState.animateScrollToItem(0) }
                                }
                            },
                            shape = RoundedCornerShape(50),
                            color = colors.primary,
                            shadowElevation = 4.dp
                        ) {
                            Text(
                                text = "↓ Latest messages",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.onPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showStickers,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(KineticStickerPack.all.take(10), key = { it.id }, contentType = { "sticker_chip" }) { st ->
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        FeedbackManager.playEmojiPop()
                                        onSendMessage("", st.id)
                                        showStickers = false
                                    }
                            ) {
                                KineticStickerCard(
                                    sticker = st,
                                    compact = true,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }

                // Single Auto-Collapsing 36dp Quick Bar (emojis + tonal banter chips)
                AnimatedVisibility(
                    visible = showQuickBar && !showStickers,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    val gameEmojis by com.example.data.ReactionPreferences.gameEmojis.collectAsStateWithLifecycle()
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(gameEmojis, key = { it }, contentType = { "emoji_chip" }) { emoji ->
                            Surface(
                                onClick = {
                                    FeedbackManager.playEmojiPop()
                                    onSendMessage(emoji, "")
                                },
                                shape = CircleShape,
                                color = colors.surfaceElevated.copy(alpha = 0.9f),
                                modifier = Modifier.size(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(text = emoji, fontSize = 15.sp)
                                }
                            }
                        }
                        items(DOTS_QUICK_BANTER, key = { it }, contentType = { "banter_chip" }) { banter ->
                            Surface(
                                onClick = {
                                    FeedbackManager.playEmojiPop()
                                    onSendMessage(banter, "")
                                },
                                shape = RoundedCornerShape(50),
                                color = colors.surfaceElevated.copy(alpha = 0.9f),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 11.dp)
                                ) {
                                    Text(
                                        text = banter,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp
                                        ),
                                        color = colors.textPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // Sleek 44dp borderless tonal composer bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            if (!showStickers) {
                                keyboardController?.hide()
                                focusManager.clearFocus(force = true)
                            }
                            showStickers = !showStickers
                        },
                        shape = CircleShape,
                        color = if (showStickers) colors.primary.copy(alpha = 0.22f) else colors.surfaceElevated,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("dots_sticker_toggle_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEmotions,
                                contentDescription = "Stickers",
                                tint = if (showStickers) colors.primary else colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            showStickers = false
                            quickBarManualOverride = !showQuickBar
                        },
                        shape = CircleShape,
                        color = if (showQuickBar) colors.primary.copy(alpha = 0.22f) else colors.surfaceElevated,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("dots_quick_bar_toggle_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = "Toggle quick reactions",
                                tint = if (showQuickBar) colors.primary else colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = colors.surfaceElevated,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (draft.isEmpty()) {
                                Text(
                                    text = "Message the room…",
                                    color = colors.textSecondary,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp)
                                )
                            }
                            BasicTextField(
                                value = draft,
                                onValueChange = { draft = it.take(240) },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = colors.textPrimary,
                                    fontSize = 14.sp
                                ),
                                cursorBrush = SolidColor(colors.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { sendNow() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .testTag("dots_chat_input")
                            )
                        }
                    }

                    Surface(
                        onClick = { sendNow() },
                        shape = CircleShape,
                        color = if (draft.isNotBlank()) colors.primary else colors.surfaceElevated,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("dots_chat_send_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send",
                                tint = if (draft.isNotBlank()) colors.onPrimary else colors.textSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DotsInviteFriendSheet(
    roomCode: String,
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
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Invite Friends to Dots #$roomCode",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = colors.textPrimary
            )
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
            ) {
                items(friends.take(25), key = { it.uid.ifBlank { it.id } }, contentType = { "invite_friend_row" }) { user ->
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
private fun DotsConfettiOverlay(modifier: Modifier = Modifier) {
    val palette = remember {
        listOf(
            Color(0xFFE06D44),
            Color(0xFF4AA97C),
            Color(0xFFEAB308),
            Color(0xFFE05A8D),
            Color(0xFFFAF6F0)
        )
    }
    var frameTick by remember { mutableIntStateOf(0) }
    val particles = remember { mutableListOf<DotsConfettiParticle>() }

    LaunchedEffect(Unit) {
        val rng = Random(System.currentTimeMillis())
        fun spawnWave(yStart: Float) {
            repeat(42) {
                val angle = rng.nextDouble(-PI * 0.85, -PI * 0.15)
                val speed = rng.nextFloat() * 680f + 360f
                particles.add(
                    DotsConfettiParticle(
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

@Composable
private fun DotsPlayerScorePod(
    player: DotsPlayer,
    isSelf: Boolean,
    isTurn: Boolean,
    isInVoice: Boolean,
    score: Int,
    turnProgress: Float,
    isTypingInChat: Boolean = false,
    isInChat: Boolean = false,
    onTapOpponent: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val isSpeaking = rememberIsPlayerSpeaking(player.uid, isInVoice)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isTurn) colors.surfaceElevated else colors.surface,
        border = BorderStroke(
            width = if (isTurn) 1.6.dp else 1.dp,
            color = if (isTurn) player.color else colors.hairline.copy(alpha = 0.65f)
        ),
        modifier = modifier.then(
            if (onTapOpponent != null) {
                Modifier.clickable {
                    FeedbackManager.playUiTap()
                    onTapOpponent()
                }
            } else Modifier
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(player.color)
            )
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(
                            width = if (isSpeaking) 2.dp else 1.dp,
                            color = if (isSpeaking) colors.secondary else player.color.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    MorganSquircleAvatar(
                        name = player.bestName,
                        photoUrl = player.avatarUrl,
                        size = 28.dp
                    )
                    VoiceAvatarMuteBadge(
                        uid = player.uid,
                        isInVoice = isInVoice,
                        badgeSize = 14.dp,
                        modifier = Modifier.align(Alignment.BottomEnd)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = player.bestName,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val presenceText = when {
                        isTypingInChat -> "Typing..."
                        isInChat -> "In chat"
                        isSelf -> "You"
                        else -> "P${player.seatIndex + 1}"
                    }
                    val presenceTint = if (colors.isNothing) {
                        com.example.ui.theme.nothingTokensFor(colors.isDark).nothingRedText
                    } else {
                        colors.success
                    }
                    Text(
                        text = presenceText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = if (isTypingInChat) FontWeight.Bold else FontWeight.Normal
                        ),
                        color = when {
                            isTypingInChat -> presenceTint
                            isInChat -> presenceTint.copy(alpha = 0.85f)
                            else -> player.color
                        },
                        maxLines = 1
                    )
                }
                Text(
                    text = "$score",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = GeistMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    ).withTabularDigits(),
                    color = player.color
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(colors.hairline.copy(alpha = 0.25f))
            ) {
                if (isTurn) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(turnProgress)
                            .height(3.dp)
                            .background(player.color)
                    )
                }
            }
        }
    }
}

