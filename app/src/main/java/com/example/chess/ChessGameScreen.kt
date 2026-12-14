package com.example.chess

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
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
import com.example.data.DjPlaybackStatus
import com.example.data.FeedbackManager
import com.example.data.UserProfile
import com.example.data.VoiceCallManager
import com.example.data.feedback.FeedbackEvent
import com.example.data.feedback.FeedbackEventKind
import com.example.data.feedback.FeedbackOrigin
import com.example.games.GameWaitingRoomView
import com.example.games.WaitingRoomChatMessage
import com.example.games.WaitingRoomSeat
import com.example.games.resolveGameContactPrecedence
import com.example.games.tokenFResultReveal
import com.example.ui.components.DjTriggerButton
import com.example.ui.components.MorganPillButton
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.components.MorganTonalCard
import com.example.ui.components.NowPlayingPill
import com.example.ui.components.RoomDjPalette
import com.example.ui.components.RoomDjSheet
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorganMotion
import com.example.ui.theme.MorganTheme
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
    onResign: () -> Unit,
    onRequestRematch: () -> Unit,
    onSendReaction: (String) -> Unit,
    onUpdateWaitingTimeControl: (ChessTimeControl) -> Unit = {},
    onSendChatMessage: (text: String, stickerId: String, replyTo: ChessChatMessage?) -> Unit,
    onSendDirectInvite: (targetUid: String) -> Unit,
    onSendInviteToChat: (chatId: String, roomCode: String) -> Unit,
    onLeaveRoom: () -> Unit,
    onMinimizeToChat: () -> Unit = onLeaveRoom,
    onPrepFinished: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val context = LocalContext.current
    val room = uiState.room
    val selectedTheme by ChessBoardThemePrefs.selectedTheme.collectAsStateWithLifecycle()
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
    var pendingReplyTarget by remember(room?.meta?.roomCode) { mutableStateOf<ChessChatMessage?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var manualFlipBoard by remember(room?.meta?.roomCode) { mutableStateOf(false) }
    var unreadChatCount by remember(room?.meta?.roomCode) { mutableIntStateOf(0) }
    var seenChatIds by remember(room?.meta?.roomCode) { mutableStateOf<Set<String>?>(null) }
    var activeSpeechPill by remember(room?.meta?.roomCode) { mutableStateOf<ChessChatMessage?>(null) }
    var activeReactionBubble by remember(room?.meta?.roomCode) { mutableStateOf<Pair<String, String>?>(null) }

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
    val isChessDjPlaying = isInVoice && (
        (localDjState.activeChannelId == voiceChannelId && localDjState.status == DjPlaybackStatus.PLAYING) ||
            (roomDjState?.isPlaying == true)
        )
    val isChessDjActive = isInVoice && (
        (localDjState.activeChannelId == voiceChannelId && localDjState.isBroadcasting) ||
            (roomDjState?.isActive == true)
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
                contextLabel = "Chess #$roomCode",
                firebaseUid = currentUserId,
                displayName = currentUserName.ifBlank { "Player" },
                defaultSpeaker = true
            )
        } else {
            Toast.makeText(context, "Microphone permission is required for live voice.", Toast.LENGTH_SHORT).show()
        }
    }

    fun toggleVoice() {
        FeedbackManager.playUiTap()
        if (isInVoice) {
            VoiceCallManager.leaveChannel()
        } else {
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
    }

    BackHandler {
        if (showChatSheet) {
            showChatSheet = false
            pendingReplyTarget = null
        } else if (room != null && room.game.phaseEnum == ChessRoomStatus.PLAYING) {
            showLeaveDialog = true
        } else {
            onLeaveRoom()
        }
    }

    if (room == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(colors.canvas)
                .statusBarsPadding()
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
            modifier = modifier.fillMaxSize().background(colors.canvas).statusBarsPadding().navigationBarsPadding(),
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
            autoStartsOnFull = true,
            onBack = onMinimizeToChat,
            onInviteFriends = { showInviteSheet = true },
            onSendMessage = { text, stickerId -> onSendChatMessage(text, stickerId, null) },
            onStartMatch = {},
            onLeaveRoom = onLeaveRoom,
            extraHeaderContent = if (isHost) {
                {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(ChessTimeControl.entries) { tc ->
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
    val mySide = room.mySide(currentUserId)
    val oppSide = mySide.opposite
    val isFlipped = (mySide == ChessSide.BLACK) xor manualFlipBoard
    val topSide = if (isFlipped) ChessSide.WHITE else ChessSide.BLACK
    val bottomSide = topSide.opposite
    val topPlayer = room.playerForSide(topSide)
    val bottomPlayer = room.playerForSide(bottomSide)
    val oppPlayer = room.playerForSide(oppSide)
    val isMyTurn = game.phaseEnum == ChessRoomStatus.PLAYING && game.turnSideEnum == mySide
    val isFinished = game.phaseEnum == ChessRoomStatus.FINISHED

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
    val hostKeyboardController = LocalSoftwareKeyboardController.current
    val hostFocusManager = LocalFocusManager.current
    LaunchedEffect(showChatSheet) {
        if (showChatSheet) {
            unreadChatCount = 0
            activeSpeechPill = null
        } else {
            hostFocusManager.clearFocus(force = true)
            hostKeyboardController?.hide()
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
                delay(100L)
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

    // Smooth 140ms glide animation + capture fade + Token G squash settle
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
    var lastAnimatedSeq by remember(roomCode) { mutableIntStateOf(game.moveSeq) }

    LaunchedEffect(roomCode) {
        FeedbackManager.warmUpAudioMixer()
        FeedbackManager.initializeRoomRevision(roomCode, game.moveSeq.toLong())
    }

    LaunchedEffect(game.moveSeq) {
        val livePieces = ChessEngineHelper.getBoardPieces(game.fen)
        val prevSnapshot = previousBoardPieces
        previousBoardPieces = livePieces
        if (game.moveSeq < lastAnimatedSeq) {
            lastAnimatedSeq = game.moveSeq
            FeedbackManager.resetRoomRevision(roomCode)
            return@LaunchedEffect
        }
        if (game.moveSeq > lastAnimatedSeq && game.lastMoveUci.length >= 4) {
            lastAnimatedSeq = game.moveSeq
            val from = game.lastMoveUci.substring(0, 2)
            val to = game.lastMoveUci.substring(2, 4)
            val moveEvent = game.lastMoveEvent
            val movedPiece = livePieces[to]
            val isLocalMove = movedPiece?.side == mySide
            val moveOrigin = if (isLocalMove) FeedbackOrigin.LOCAL else FeedbackOrigin.REMOTE
            val victimSquare = if (movedPiece?.type == ChessPieceType.PAWN && from[0] != to[0] &&
                prevSnapshot[to] == null) "${to[0]}${from[1]}" else to
            val victimPiece = prevSnapshot[victimSquare]?.takeIf { it.side != movedPiece?.side }

            fun dispatchMoveArrivalCue() {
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
                    glideProgress.animateTo(1f, tween(140, easing = FastOutSlowInEasing)) {
                        if (!soundFired && value >= 0.90f) {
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

            // Token G contact squash at landing (scaleX 1.035f, scaleY 0.965f at 40ms -> 1f at 130ms)
            settleSq = to
            kotlinx.coroutines.coroutineScope {
                launch {
                    settleScaleX.animateTo(1.035f, tween(40, easing = MorganMotion.ArriveEasing))
                    settleScaleX.animateTo(1f, tween(90, easing = MorganMotion.ArriveEasing))
                }
                launch {
                    settleScaleY.animateTo(0.965f, tween(40, easing = MorganMotion.ArriveEasing))
                    settleScaleY.animateTo(1f, tween(90, easing = MorganMotion.ArriveEasing))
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
        val to = ChessEngineHelper.normalizeCastleDestination(game.fen, from, toRaw)
        val targets = ChessEngineHelper.getLegalTargetsFrom(game.fen, from)
        val matched = targets.firstOrNull { it.toSquare == to }
        if (matched == null) {
            FeedbackManager.playInvalidAction()
            return
        }
        selectedSquare = null
        legalTargets = emptyList()
        if (ChessEngineHelper.isPawnPromotionMove(game.fen, from, to)) {
            pendingPromotion = PendingPromotion(fromSquare = from, toSquare = to)
        } else {
            onMakeMove(from, to, null)
        }
    }

    val checkPulseTransition = rememberInfiniteTransition(label = "chess_check_pulse")
    val checkPulse by checkPulseTransition.animateFloat(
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

    val incomingDrawOffer = game.drawOfferByUid.isNotBlank() &&
        game.drawOfferByUid != currentUserId &&
        game.phaseEnum == ChessRoomStatus.PLAYING

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Zero outer horizontal padding so the 1:1 Chessboard spans 100% edge-to-edge!
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Clean 48dp Top Utility Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = {
                        if (game.phaseEnum == ChessRoomStatus.PLAYING) showLeaveDialog = true
                        else onLeaveRoom()
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("chess_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary
                    )
                }

                Text(
                    text = "Chess",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp
                    ),
                    color = colors.textPrimary,
                    maxLines = 1
                )

                Surface(
                    shape = CircleShape,
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.7f))
                ) {
                    Text(
                        text = if (clockSnapshot.isUnlimited) "∞ Unlimited" else tc.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 11.sp
                        ).withTabularDigits(),
                        color = colors.accentGold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                // Agora Live Voice Toggle (compact 40dp rounded button)
                Surface(
                    onClick = { toggleVoice() },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isInVoice) colors.secondary.copy(alpha = 0.22f) else colors.surfaceElevated,
                    border = BorderStroke(
                        1.dp,
                        if (isInVoice) colors.secondary else colors.hairline.copy(alpha = 0.65f)
                    ),
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("chess_voice_toggle")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isInVoice && voiceState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            contentDescription = "Toggle live voice",
                            tint = if (isInVoice) colors.secondary else colors.textPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                if (isInVoice) {
                    DjTriggerButton(
                        isPlaying = isChessDjPlaying,
                        isActive = isChessDjActive,
                        accentColor = djPalette.accent,
                        onClick = {
                            FeedbackManager.playUiTap()
                            showRoomDjSheet = true
                        },
                        size = 40.dp,
                        compactCircle = false,
                        testTag = "chess_room_dj_button"
                    )
                }

                // Crisp In-Game Chat Toggle Button (40dp with unclipped Terracotta unread count badge)
                Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            pendingReplyTarget = null
                            showChatSheet = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (unreadChatCount > 0) colors.primary.copy(alpha = 0.2f) else colors.surfaceElevated,
                        border = BorderStroke(
                            1.dp,
                            if (unreadChatCount > 0) colors.primary else colors.hairline.copy(alpha = 0.65f)
                        ),
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("chess_top_chat_toggle")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Chat,
                                contentDescription = "Open in-game chat",
                                tint = if (unreadChatCount > 0) colors.primary else colors.textPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    if (unreadChatCount > 0) {
                        Surface(
                            shape = CircleShape,
                            color = colors.primary,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(18.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (unreadChatCount > 9) "9+" else "$unreadChatCount",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Black
                                    ),
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                // Overflow Menu (Flip Board, Board Theme, Sound, Haptics)
                Box {
                    IconButton(
                        onClick = {
                            FeedbackManager.playUiTap()
                            showOverflowMenu = true
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("chess_overflow_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Chess options",
                            tint = colors.textPrimary
                        )
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Flip Board") },
                            leadingIcon = { Icon(Icons.Rounded.SwapVert, contentDescription = null) },
                            onClick = {
                                showOverflowMenu = false
                                manualFlipBoard = !manualFlipBoard
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Board: ${selectedTheme.label}") },
                            leadingIcon = { Icon(Icons.Rounded.Palette, contentDescription = null) },
                            onClick = {
                                showOverflowMenu = false
                                val themes = ChessBoardTheme.entries
                                val next = themes[(themes.indexOf(selectedTheme) + 1) % themes.size]
                                ChessBoardThemePrefs.selectTheme(context, next)
                                Toast.makeText(context, "Board: ${next.label}", Toast.LENGTH_SHORT).show()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (soundEnabled) "Sound: On" else "Sound: Off") },
                            leadingIcon = {
                                Icon(
                                    if (soundEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                FeedbackManager.setSoundEnabled(!soundEnabled)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (hapticsEnabled) "Haptics: On" else "Haptics: Off") },
                            leadingIcon = { Icon(Icons.Rounded.Vibration, contentDescription = null) },
                            onClick = {
                                showOverflowMenu = false
                                FeedbackManager.setHapticsEnabled(!hapticsEnabled)
                            }
                        )
                    }
                }
            }

            NowPlayingPill(
                djState = roomDjState,
                palette = djPalette,
                onClick = {
                    FeedbackManager.playUiTap()
                    if (isInVoice) {
                        showRoomDjSheet = true
                    } else {
                        Toast.makeText(context, "Join Live Voice to open Room DJ.", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            )

            if (showRoomDjSheet && isInVoice) {
                RoomDjSheet(
                    djUsername = currentUserName.ifBlank { "Player" },
                    roomDjState = roomDjState,
                    palette = djPalette,
                    onDismiss = { showRoomDjSheet = false }
                )
            }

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
                        text = if (isMyTurn) "Your move (${mySide.label}) · Room #$roomCode"
                        else "Waiting for ${oppPlayer?.bestName ?: oppSide.label} · #$roomCode",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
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
                        itemsIndexed(pairs) { index, pair ->
                            val whiteMove = pair.getOrNull(0).orEmpty()
                            val blackMove = pair.getOrNull(1).orEmpty()
                            val isLatest = index == pairs.lastIndex && !isReviewingHistory
                            Text(
                                text = "${index + 1}. $whiteMove${if (blackMove.isNotBlank()) " $blackMove" else ""}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    fontWeight = if (isLatest) FontWeight.ExtraBold else FontWeight.Medium
                                ),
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
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Conditional Incoming Draw Offer Banner (zero vertical waste during normal moves!)
            AnimatedVisibility(
                visible = incomingDrawOffer,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.accentGold.copy(alpha = 0.16f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${oppPlayer?.bestName ?: "Opponent"} offered a draw",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        onClick = { onRespondToDraw(true) },
                        shape = CircleShape,
                        color = colors.secondary
                    ) {
                        Text(
                            text = "Accept",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        onClick = { onRespondToDraw(false) },
                        shape = CircleShape,
                        color = colors.danger.copy(alpha = 0.22f)
                    ) {
                        Text(
                            text = "Decline",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.danger,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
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
                    isSpeaking = topPlayer != null && isInVoice && voiceState.speakingAgoraUids.contains(
                        VoiceCallManager.toAgoraUid(topPlayer.uid)
                    ),
                    capturedPieces = if (topSide == ChessSide.WHITE) materialSummary.capturedByWhite else materialSummary.capturedByBlack,
                    capturedPieceSide = topSide.opposite,
                    materialAdvantage = if (topSide == ChessSide.WHITE) materialSummary.whiteAdvantage else materialSummary.blackAdvantage,
                    timeRemainingMs = if (topSide == ChessSide.WHITE) clockSnapshot.whiteMs else clockSnapshot.blackMs,
                    isUnlimited = clockSnapshot.isUnlimited,
                    clockTestTag = "chess_top_clock"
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
                            .pointerInput(game.fen, isMyTurn, isFlipped, pendingPromotion, boardSizePx, isReviewingHistory) {
                                detectTapGestures { offset ->
                                    if (isReviewingHistory) {
                                        reviewPlyIndex = null
                                        return@detectTapGestures
                                    }
                                    if (!isMyTurn || pendingPromotion != null || boardSizePx <= 0) return@detectTapGestures
                                    val cellPx = boardSizePx / 8f
                                    val col = (offset.x / cellPx).toInt().coerceIn(0, 7)
                                    val row = (offset.y / cellPx).toInt().coerceIn(0, 7)
                                    val tappedSq = ChessBoardGeometry.visualCellToSquare(row, col, isFlipped) ?: return@detectTapGestures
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

                                    if (tappedPiece != null && tappedPiece.side == mySide) {
                                        FeedbackManager.dispatchUi(FeedbackEventKind.GAME_PIECE_PICKUP)
                                        selectedSquare = tappedSq
                                        legalTargets = ChessEngineHelper.getLegalTargetsFrom(game.fen, tappedSq)
                                    } else {
                                        selectedSquare = null
                                        legalTargets = emptyList()
                                    }
                                }
                            }
                            .pointerInput(game.fen, isMyTurn, isFlipped, pendingPromotion, boardSizePx, isReviewingHistory) {
                                detectDragGestures(
                                    onDragStart = { startOffset ->
                                        if (isReviewingHistory || !isMyTurn || pendingPromotion != null || boardSizePx <= 0) {
                                            return@detectDragGestures
                                        }
                                        val cellPx = boardSizePx / 8f
                                        val col = (startOffset.x / cellPx).toInt().coerceIn(0, 7)
                                        val row = (startOffset.y / cellPx).toInt().coerceIn(0, 7)
                                        val sq = ChessBoardGeometry.visualCellToSquare(row, col, isFlipped) ?: return@detectDragGestures
                                        val piece = boardPieces[sq]
                                        if (piece != null && piece.side == mySide) {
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
                                            val cellPx = boardSizePx / 8f
                                            val col = (dragPointerOffset.x / cellPx).toInt().coerceIn(0, 7)
                                            val row = (dragPointerOffset.y / cellPx).toInt().coerceIn(0, 7)
                                            val destSq = ChessBoardGeometry.visualCellToSquare(row, col, isFlipped)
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
                        val cachedBoard = remember(boardSizePx, selectedTheme, isFlipped) {
                            if (boardSizePx > 0) {
                                ChessBoardCache.getOrCreate(boardSizePx, selectedTheme, isFlipped)
                            } else null
                        }

                        // Layer 1: Static 8x8 Edge-to-Edge Board Bitmap (with tucked edge coordinates)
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
                                // Last Move Highlight (#F6F669 / #BACA44 Chess.com style)
                                listOfNotNull(game.lastMoveFrom, game.lastMoveTo).forEach { sq ->
                                    if (sq == selectedSquare) return@forEach
                                    val (r, c) = ChessBoardGeometry.squareToVisualCell(sq, isFlipped) ?: return@forEach
                                    val isLight = ((r + c) % 2) == 0
                                    drawRect(
                                        color = if (isLight) Color(0xCCF6F669) else Color(0xCCBACA44),
                                        topLeft = Offset(c * cell, r * cell),
                                        size = Size(cell, cell)
                                    )
                                }

                                // Selected Square Highlight
                                selectedSquare?.let { sq ->
                                    val (r, c) = ChessBoardGeometry.squareToVisualCell(sq, isFlipped) ?: return@let
                                    drawRect(
                                        color = Color(0xD9F6F669),
                                        topLeft = Offset(c * cell, r * cell),
                                        size = Size(cell, cell)
                                    )
                                }

                                // Radial Crimson Check Glow behind checked King
                                if (game.checkedKingSquare.isNotBlank()) {
                                    val (r, c) = ChessBoardGeometry.squareToVisualCell(game.checkedKingSquare, isFlipped) ?: return@Canvas
                                    val center = Offset((c + 0.5f) * cell, (r + 0.5f) * cell)
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colors = listOf(
                                                Color(0xE0E83838).copy(alpha = (0.9f * checkPulse).coerceIn(0f, 1f)),
                                                Color(0x66E83838).copy(alpha = (0.48f * checkPulse).coerceIn(0f, 1f)),
                                                Color(0x00E83838)
                                            ),
                                            center = center,
                                            radius = cell * 0.68f
                                        ),
                                        center = center,
                                        radius = cell * 0.68f
                                    )
                                }

                                // Legal Move Dots & Capture Rings
                                val dotPop = legalDotsPop.value.coerceAtLeast(0.05f)
                                val cueColor = Color.Black.copy(alpha = 0.18f)
                                legalTargets.forEachIndexed { idx, target ->
                                    val (r, c) = ChessBoardGeometry.squareToVisualCell(target.toSquare, isFlipped) ?: return@forEachIndexed
                                    val center = Offset((c + 0.5f) * cell, (r + 0.5f) * cell)
                                    val stagger = (dotPop - idx * 0.03f).coerceIn(0f, 1.2f)
                                    if (target.isCapture) {
                                        drawCircle(
                                            color = cueColor,
                                            radius = cell * 0.43f * stagger.coerceAtMost(1.08f),
                                            center = center,
                                            style = Stroke(width = cell * 0.088f)
                                        )
                                    } else {
                                        drawCircle(
                                            color = cueColor,
                                            radius = cell * 0.165f * stagger,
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

                                // 140ms Gliding Piece + Castling Rook
                                val gFrom = glideFromSq
                                val gTo = glideToSq
                                val gPiece = glidePiece
                                if (gFrom != null && gTo != null && gPiece != null) {
                                    val startCell = ChessBoardGeometry.squareToVisualCell(gFrom, isFlipped)
                                    val endCell = ChessBoardGeometry.squareToVisualCell(gTo, isFlipped)
                                    if (startCell != null && endCell != null) {
                                        val t = glideProgress.value
                                        val curCol = startCell.second + (endCell.second - startCell.second) * t
                                        val curRow = startCell.first + (endCell.first - startCell.first) * t
                                        val arcHeight = if (gPiece.type == ChessPieceType.KNIGHT) {
                                            sin(t * PI).toFloat() * cell * 0.30f
                                        } else {
                                            sin(t * PI).toFloat() * cell * 0.06f
                                        }
                                        val cx = (curCol + 0.5f) * cell
                                        val cy = (curRow + 0.5f) * cell - arcHeight
                                        val sprite = ChessPieceSpriteCache.getSprite(gPiece, pieceDrawSize)
                                        drawImage(
                                            image = sprite,
                                            dstOffset = IntOffset(
                                                (cx - pieceDrawSize / 2f).roundToInt(),
                                                (cy - pieceDrawSize / 2f).roundToInt()
                                            ),
                                            dstSize = IntSize(pieceDrawSize, pieceDrawSize),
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
                                        val centerX = dragPointerOffset.x
                                        val centerY = dragPointerOffset.y - cell * 0.35f
                                        drawCircle(
                                            color = Color(0x45000000),
                                            radius = cell * 0.36f,
                                            center = Offset(centerX, centerY + cell * 0.30f)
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

                        // Centered Pawn Promotion Picker Overlay
                        val promo = pendingPromotion
                        if (promo != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.48f))
                                    .clickable { pendingPromotion = null },
                                contentAlignment = Alignment.Center
                            ) {
                                MorganTonalCard(
                                    modifier = Modifier
                                        .padding(20.dp)
                                        .clickable(enabled = false) {}
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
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
                                                val sprite = remember(pieceType, mySide) {
                                                    ChessPieceSpriteCache.getSprite(pieceType, mySide, 256)
                                                }
                                                val tileBg = if (mySide == ChessSide.WHITE) {
                                                    selectedTheme.darkSquare
                                                } else {
                                                    selectedTheme.lightSquare
                                                }
                                                Surface(
                                                    onClick = {
                                                        pendingPromotion = null
                                                        onMakeMove(promo.fromSquare, promo.toSquare, uciCode)
                                                    },
                                                    shape = RoundedCornerShape(14.dp),
                                                    color = tileBg,
                                                    border = BorderStroke(1.2.dp, colors.hairline.copy(alpha = 0.65f)),
                                                    modifier = Modifier
                                                        .size(58.dp)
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
                    isSpeaking = bottomPlayer != null && isInVoice && voiceState.speakingAgoraUids.contains(
                        VoiceCallManager.toAgoraUid(bottomPlayer.uid)
                    ),
                    capturedPieces = if (bottomSide == ChessSide.WHITE) materialSummary.capturedByWhite else materialSummary.capturedByBlack,
                    capturedPieceSide = bottomSide.opposite,
                    materialAdvantage = if (bottomSide == ChessSide.WHITE) materialSummary.whiteAdvantage else materialSummary.blackAdvantage,
                    timeRemainingMs = if (bottomSide == ChessSide.WHITE) clockSnapshot.whiteMs else clockSnapshot.blackMs,
                    isUnlimited = clockSnapshot.isUnlimited,
                    clockTestTag = "chess_bottom_clock"
                )
            }

            // 6. Clean 56dp Bottom Action Dock (Zero text truncation!)
            val alreadyOfferedDraw = game.drawOfferByUid == currentUserId
            Surface(
                color = colors.surface,
                border = BorderStroke(0.5.dp, colors.hairline.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ChessDockActionButton(
                        icon = Icons.AutoMirrored.Rounded.Chat,
                        label = "Chat",
                        badgeCount = unreadChatCount,
                        highlighted = unreadChatCount > 0,
                        onClick = {
                            FeedbackManager.playUiTap()
                            pendingReplyTarget = null
                            showChatSheet = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chess_open_chat_button")
                    )

                    ChessDockActionButton(
                        icon = Icons.Rounded.Handshake,
                        label = when {
                            incomingDrawOffer -> "Accept"
                            alreadyOfferedDraw -> "Sent"
                            else -> "Draw"
                        },
                        highlighted = incomingDrawOffer || alreadyOfferedDraw,
                        enabled = game.phaseEnum == ChessRoomStatus.PLAYING && !alreadyOfferedDraw,
                        onClick = {
                            FeedbackManager.playUiTap()
                            if (incomingDrawOffer) onRespondToDraw(true) else onOfferDraw()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chess_offer_draw_button")
                    )

                    ChessDockActionButton(
                        icon = Icons.Rounded.Flag,
                        label = "Resign",
                        danger = true,
                        enabled = game.phaseEnum == ChessRoomStatus.PLAYING,
                        onClick = {
                            FeedbackManager.playUiTap()
                            showResignDialog = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chess_resign_button")
                    )

                    ChessDockActionButton(
                        icon = if (isInVoice && voiceState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        label = if (isInVoice) "Live" else "Voice",
                        highlighted = isInVoice,
                        onClick = { toggleVoice() },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chess_dock_voice_button")
                    )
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
                    shape = CircleShape,
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.2.dp, colors.accentGold.copy(alpha = 0.7f)),
                    shadowElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(text = pair.second, fontSize = 22.sp)
                        Text(
                            text = pair.first,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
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
                        pendingReplyTarget = pill
                        activeSpeechPill = null
                        showChatSheet = true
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
            if (iWon && !reducedMotion) {
                ChessConfettiOverlay(modifier = Modifier.fillMaxSize())
            }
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
                            style = MaterialTheme.typography.bodySmall,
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
        }

        // Non-Blocking Half-Height In-Game Chat Sheet with Swipe/Tap Quote-Reply & imePadding()
        if (showChatSheet) {
            ChessInGameChatSheet(
                messages = room.chat,
                currentUserId = currentUserId,
                opponentName = oppPlayer?.bestName ?: oppSide.label,
                initialReplyTarget = pendingReplyTarget,
                onSendMessage = { text, stickerId, replyTo ->
                    onSendChatMessage(text, stickerId, replyTo)
                    pendingReplyTarget = null
                },
                onDismiss = {
                    showChatSheet = false
                    pendingReplyTarget = null
                }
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
                ) { Text("Leave", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }) { Text("Stay") }
            }
        )
    }

    if (showResignDialog) {
        AlertDialog(
            onDismissRequest = { showResignDialog = false },
            containerColor = colors.surface,
            title = { Text("Resign Match?", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Your opponent will win this game by resignation. You can still rematch right after.",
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
                ) { Text("Resign", color = Color.White) }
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
    isSpeaking: Boolean,
    capturedPieces: List<ChessPieceType>,
    capturedPieceSide: ChessSide,
    materialAdvantage: Int,
    timeRemainingMs: Long,
    isUnlimited: Boolean,
    clockTestTag: String
) {
    val colors = MorganTheme.colors
    val isLowTime = !isUnlimited && timeRemainingMs in 1L..19_999L

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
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
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(1.5.dp),
                modifier = Modifier.height(16.dp)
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
                    Text(
                        text = "+$materialAdvantage",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold
                        ).withTabularDigits(),
                        color = colors.secondary
                    )
                }
            }
        }

        // Digital Chess Clock Pill (minWidth = 88dp, 18sp Bold Tabular Monospace)
        val clockText = remember(isUnlimited, timeRemainingMs) {
            ChessClockEngine.formatClock(timeRemainingMs, isUnlimited)
        }
        val clockBg = when {
            isUnlimited -> if (isTurn) colors.primary.copy(alpha = 0.22f) else colors.surfaceElevated
            isLowTime && isTurn -> colors.danger
            isTurn -> colors.primary
            else -> colors.surfaceElevated
        }
        val clockFg = when {
            isUnlimited -> if (isTurn) colors.primary else colors.textSecondary
            isTurn -> Color.White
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
                .testTag(clockTestTag)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = 10.dp)
            ) {
                Text(
                    text = clockText,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = FontFamily.Monospace,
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
