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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.ChatRoom
import com.example.data.FeedbackManager
import com.example.data.UserProfile
import com.example.data.VoiceCallManager
import com.example.games.GameWaitingRoomView
import com.example.games.WaitingRoomChatMessage
import com.example.games.WaitingRoomSeat
import com.example.ui.components.KineticStickerCard
import com.example.ui.components.KineticStickerPack
import com.example.ui.components.MorganPillButton
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.components.MorganTonalCard
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.withTabularDigits
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay

private val CHESS_QUICK_EMOJIS = listOf("🙏", "🔥", "💀", "😂", "😤", "👏")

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
 * Studio-grade Friends-Only Chess Match & Waiting Room screen.
 *
 * - While `phase == "waiting"`: delegates to Morgan's shared [GameWaitingRoomView] with live
 *   room chat, stickers, quick-ping chips, Agora Live Voice, and friend invites.
 * - While `phase == "playing"` or `"finished"`: renders the cached 8×8 board with supersampled
 *   Staunton vector pieces, tap + drag-and-drop moves, 200ms piece & castling-rook glide
 *   animations, pawn promotion modal, live ticking clocks, captured pieces & material diff,
 *   SAN move ribbon, Agora Live Voice, 6-emoji + speech-pill chat dock, and Confetti result card.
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
    onSendChatMessage: (text: String, stickerId: String) -> Unit,
    onSendDirectInvite: (targetUid: String) -> Unit,
    onSendInviteToChat: (chatId: String, roomCode: String) -> Unit,
    onLeaveRoom: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val context = LocalContext.current
    val room = uiState.room
    val selectedTheme by ChessBoardThemePrefs.selectedTheme.collectAsStateWithLifecycle()
    val soundEnabled by FeedbackManager.soundEnabled.collectAsStateWithLifecycle()
    val hapticsEnabled by FeedbackManager.hapticsEnabled.collectAsStateWithLifecycle()
    val voiceState by VoiceCallManager.state.collectAsStateWithLifecycle()

    var showLeaveDialog by remember { mutableStateOf(false) }
    var showResignDialog by remember { mutableStateOf(false) }
    var showInviteSheet by remember { mutableStateOf(false) }
    var showChatDrawer by remember { mutableStateOf(false) }
    var unreadChatCount by remember(room?.meta?.roomCode) { mutableIntStateOf(0) }
    var seenChatIds by remember(room?.meta?.roomCode) { mutableStateOf<Set<String>?>(null) }
    var activeSpeechPill by remember(room?.meta?.roomCode) { mutableStateOf<ChessChatMessage?>(null) }
    var activeReactionBubble by remember(room?.meta?.roomCode) { mutableStateOf<Pair<String, String>?>(null) }

    val roomCode = room?.meta?.roomCode.orEmpty()
    val voiceChannelId = remember(roomCode) {
        VoiceCallManager.sanitizeChannelId("chess_${roomCode.uppercase()}")
    }
    val isInVoice = voiceState.isInChannel(voiceChannelId)

    // Duck SFX during active voice and clean up voice on dispose if still on this chess channel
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
        if (showChatDrawer) {
            showChatDrawer = false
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

    // Waiting Room — uses shared GameWaitingRoomView with live room chat + Agora voice
    if (room.game.phaseEnum == ChessRoomStatus.WAITING) {
        val hostPlayer = room.players[room.meta.hostUid] ?: room.players.values.firstOrNull()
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
            configPill = "Chess · ${room.meta.timeControlEnum.label} · ${selectedTheme.label}",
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
            onBack = onLeaveRoom,
            onInviteFriends = { showInviteSheet = true },
            onSendMessage = onSendChatMessage,
            onStartMatch = {},
            onLeaveRoom = onLeaveRoom,
            modifier = modifier
        )

        if (showInviteSheet) {
            ChessInviteFriendSheet(
                roomCode = room.meta.roomCode,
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

    // Active / Finished Match UI
    val game = room.game
    val mySide = room.mySide(currentUserId)
    val oppSide = mySide.opposite
    val isFlipped = mySide == ChessSide.BLACK
    val myPlayer = room.playerForSide(mySide)
    val oppPlayer = room.playerForSide(oppSide)
    val isMyTurn = game.phaseEnum == ChessRoomStatus.PLAYING && game.turnSideEnum == mySide
    val isFinished = game.phaseEnum == ChessRoomStatus.FINISHED

    val boardPieces = remember(game.fen) { ChessEngineHelper.getBoardPieces(game.fen) }
    val materialSummary = remember(game.fen) { ChessEngineHelper.computeCapturedAndMaterial(game.fen) }

    // Track incoming chat messages by ID for 6s speech pills & unread indicator (immune to 80-msg cap)
    LaunchedEffect(room.chat) {
        val currentIds = room.chat.map { it.id }.toSet()
        val prevIds = seenChatIds
        seenChatIds = currentIds
        if (prevIds == null) return@LaunchedEffect
        val incoming = room.chat.filter {
            it.id !in prevIds && !it.isSystem && it.senderUid != currentUserId
        }
        if (incoming.isNotEmpty() && !showChatDrawer) {
            unreadChatCount += incoming.size
            activeSpeechPill = incoming.last()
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
        }
    }

    // Reactions floating toast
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

    // Live local ticking chess clocks (0 per-second RTDB spam!)
    var nowClockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var timeoutClaimedForSeq by remember(roomCode) { mutableIntStateOf(-1) }
    LaunchedEffect(game.phase, game.moveSeq, game.turnStartedAt, room.meta.timeControl) {
        if (game.phaseEnum == ChessRoomStatus.PLAYING && room.meta.timeControlEnum.isTimed) {
            while (true) {
                nowClockMs = System.currentTimeMillis()
                if (game.moveSeq >= 1 && game.turnStartedAt > 0L && timeoutClaimedForSeq != game.moveSeq) {
                    val elapsed = (nowClockMs - game.turnStartedAt).coerceAtLeast(0L)
                    val activeRemaining = if (game.turnSideEnum == ChessSide.WHITE) {
                        game.whiteTimeMs - elapsed
                    } else {
                        game.blackTimeMs - elapsed
                    }
                    if (activeRemaining <= 0L) {
                        timeoutClaimedForSeq = game.moveSeq
                        onClaimTimeout(game.turnSideEnum)
                    }
                }
                delay(100L)
            }
        }
    }

    val whiteDisplayMs = remember(game.whiteTimeMs, game.turnSide, game.turnStartedAt, game.moveSeq, game.phase, nowClockMs) {
        if (!room.meta.timeControlEnum.isTimed) 0L
        else if (game.phaseEnum == ChessRoomStatus.PLAYING && game.turnSideEnum == ChessSide.WHITE && game.moveSeq >= 1 && game.turnStartedAt > 0L) {
            (game.whiteTimeMs - (nowClockMs - game.turnStartedAt).coerceAtLeast(0L)).coerceAtLeast(0L)
        } else game.whiteTimeMs
    }
    val blackDisplayMs = remember(game.blackTimeMs, game.turnSide, game.turnStartedAt, game.moveSeq, game.phase, nowClockMs) {
        if (!room.meta.timeControlEnum.isTimed) 0L
        else if (game.phaseEnum == ChessRoomStatus.PLAYING && game.turnSideEnum == ChessSide.BLACK && game.moveSeq >= 1 && game.turnStartedAt > 0L) {
            (game.blackTimeMs - (nowClockMs - game.turnStartedAt).coerceAtLeast(0L)).coerceAtLeast(0L)
        } else game.blackTimeMs
    }

    // Move glide animation + capture fade-out + wooden settling bounce + legal-dot spring pop
    val glideProgress = remember { Animatable(1f) }
    val settleScale = remember { Animatable(1f) }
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

    // Warm Android audio HAL on room entry so Move 1 lands with zero cold-start delay
    LaunchedEffect(roomCode) {
        FeedbackManager.warmUpAudioMixer()
    }

    LaunchedEffect(game.moveSeq) {
        val prevSnapshot = previousBoardPieces
        previousBoardPieces = boardPieces
        if (game.moveSeq < lastAnimatedSeq) {
            lastAnimatedSeq = game.moveSeq
            return@LaunchedEffect
        }
        if (game.moveSeq > lastAnimatedSeq && game.lastMoveUci.length >= 4) {
            lastAnimatedSeq = game.moveSeq
            val from = game.lastMoveUci.substring(0, 2)
            val to = game.lastMoveUci.substring(2, 4)
            val moveEvent = game.lastMoveEvent
            val movedPiece = boardPieces[to]
            val victimPiece = prevSnapshot[to]?.takeIf { it.side != movedPiece?.side }
            glideFromSq = from
            glideToSq = to
            glidePiece = movedPiece
            settleSq = null

            if (victimPiece != null) {
                capturedGhostSq = to
                capturedGhostPiece = victimPiece
            } else {
                capturedGhostSq = null
                capturedGhostPiece = null
            }

            // Detect castling rook glide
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

            fun playArrivalSound() {
                when (moveEvent) {
                    "CHECKMATE" -> FeedbackManager.playVictoryFanfare()
                    "CHECK" -> FeedbackManager.playChessCheck()
                    "PROMOTION" -> FeedbackManager.playChessPromote()
                    "CASTLE" -> FeedbackManager.playChessCastle()
                    "CAPTURE" -> FeedbackManager.playChessCapture()
                    else -> FeedbackManager.playChessMove()
                }
            }

            var soundFired = false
            try {
                glideProgress.snapTo(0f)
                kotlinx.coroutines.coroutineScope {
                    if (victimPiece != null) {
                        launch {
                            captureOutAnim.snapTo(1f)
                            delay(90L)
                            captureOutAnim.animateTo(0f, tween(140, easing = FastOutSlowInEasing))
                            capturedGhostSq = null
                            capturedGhostPiece = null
                        }
                    }
                    glideProgress.animateTo(1f, tween(220, easing = FastOutSlowInEasing)) {
                        if (!soundFired && value >= 0.92f) {
                            soundFired = true
                            playArrivalSound()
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

            if (!soundFired) {
                playArrivalSound()
            }

            // Crisp wooden piece settling bounce (1.08 -> 0.97 -> 1.0)
            settleSq = to
            settleScale.snapTo(1.08f)
            settleScale.animateTo(0.97f, tween(65, easing = FastOutSlowInEasing))
            settleScale.animateTo(1.0f, com.example.ui.theme.MorganMotion.GamePhysicsSpring)
            settleSq = null
        }
    }

    // Play victory fanfare if game ends by resignation / timeout and I won
    var lastCelebratedResult by remember(roomCode) { mutableStateOf("") }
    LaunchedEffect(game.phase, game.winnerUid, game.resultReason) {
        val sig = "${game.phase}:${game.winnerUid}:${game.resultReason}"
        if (game.phaseEnum == ChessRoomStatus.FINISHED && sig != lastCelebratedResult) {
            lastCelebratedResult = sig
            if (game.winnerUid == currentUserId && game.lastMoveEvent != "CHECKMATE") {
                FeedbackManager.playVictoryFanfare()
            }
        }
    }

    // Interactive board selection + drag-and-drop + pawn promotion picker
    var selectedSquare by remember(game.fen) { mutableStateOf<String?>(null) }
    var legalTargets by remember(game.fen) { mutableStateOf<List<LegalTarget>>(emptyList()) }
    var draggingSquare by remember(game.fen) { mutableStateOf<String?>(null) }
    var dragPointerOffset by remember(game.fen) { mutableStateOf(Offset.Zero) }
    var pendingPromotion by remember(game.fen) { mutableStateOf<PendingPromotion?>(null) }
    var boardSizePx by remember { mutableIntStateOf(0) }

    LaunchedEffect(selectedSquare) {
        if (selectedSquare != null) {
            kotlinx.coroutines.coroutineScope {
                launch {
                    legalDotsPop.snapTo(0.25f)
                    legalDotsPop.animateTo(1f, com.example.ui.theme.MorganMotion.ReactionPopSpring)
                }
                launch {
                    selectedLiftAnim.snapTo(0f)
                    selectedLiftAnim.animateTo(1f, com.example.ui.theme.MorganMotion.TactilePressSpring)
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

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // 1. Top App Bar (52dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = {
                        if (game.phaseEnum == ChessRoomStatus.PLAYING) showLeaveDialog = true
                        else onLeaveRoom()
                    },
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary
                    )
                }

                // Room Code + Time Control Pill
                Surface(
                    shape = CircleShape,
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.7f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "#$roomCode",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = colors.accentGold
                        )
                        Text(
                            text = "· ${room.meta.timeControlEnum.label}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // Agora Voice Toggle Pill
                Surface(
                    onClick = { toggleVoice() },
                    shape = CircleShape,
                    color = if (isInVoice) colors.secondary.copy(alpha = 0.22f) else colors.surfaceElevated,
                    border = BorderStroke(
                        1.dp,
                        if (isInVoice) colors.secondary else colors.hairline.copy(alpha = 0.7f)
                    ),
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("chess_voice_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isInVoice && voiceState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            contentDescription = "Live Voice",
                            tint = if (isInVoice) colors.secondary else colors.textSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (isInVoice) "Live" else "Voice",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (isInVoice) colors.secondary else colors.textPrimary
                        )
                    }
                }

                // Board Theme Cycle Button
                IconButton(
                    onClick = {
                        FeedbackManager.playUiTap()
                        val themes = ChessBoardTheme.entries
                        val next = themes[(themes.indexOf(selectedTheme) + 1) % themes.size]
                        ChessBoardThemePrefs.selectTheme(context, next)
                        Toast.makeText(context, "Board: ${next.label}", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = "Switch board theme",
                        tint = colors.accentGold,
                        modifier = Modifier.size(19.dp)
                    )
                }

                // Sound Toggle
                IconButton(
                    onClick = { FeedbackManager.setSoundEnabled(!soundEnabled) },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = if (soundEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = "Toggle sound",
                        tint = if (soundEnabled) colors.textPrimary else colors.textSecondary.copy(alpha = 0.5f),
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Haptics Toggle
                IconButton(
                    onClick = { FeedbackManager.setHapticsEnabled(!hapticsEnabled) },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Vibration,
                        contentDescription = "Toggle haptics",
                        tint = if (hapticsEnabled) colors.textPrimary else colors.textSecondary.copy(alpha = 0.5f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // 2. Fixed 36dp Out-of-Board Status Strip (or Inline Draw Offer Banner)
            val incomingDrawOffer = game.drawOfferByUid.isNotBlank() &&
                game.drawOfferByUid != currentUserId &&
                game.phaseEnum == ChessRoomStatus.PLAYING

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = when {
                    incomingDrawOffer -> colors.accentGold.copy(alpha = 0.16f)
                    game.checkedKingSquare.isNotBlank() && game.phaseEnum == ChessRoomStatus.PLAYING -> colors.dangerContainer
                    isMyTurn -> colors.primary.copy(alpha = 0.14f)
                    else -> colors.surfaceElevated
                },
                border = BorderStroke(
                    1.dp,
                    when {
                        incomingDrawOffer -> colors.accentGold.copy(alpha = 0.65f)
                        game.checkedKingSquare.isNotBlank() && game.phaseEnum == ChessRoomStatus.PLAYING -> colors.danger.copy(alpha = 0.6f)
                        isMyTurn -> colors.primary.copy(alpha = 0.45f)
                        else -> colors.hairline.copy(alpha = 0.65f)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
            ) {
                if (incomingDrawOffer) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${oppPlayer?.bestName ?: "Opponent"} offered a draw",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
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
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                        Surface(
                            onClick = { onRespondToDraw(false) },
                            shape = CircleShape,
                            color = colors.danger.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = "Decline",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.danger,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val statusText = when {
                            isFinished -> "${game.resultReason.ifBlank { "Match Finished" }}"
                            game.checkedKingSquare.isNotBlank() ->
                                if (isMyTurn) "⚠️ Check! Defend your King" else "⚠️ Check on ${oppPlayer?.bestName ?: "Opponent"}!"
                            game.drawOfferByUid == currentUserId -> "Draw offer sent… waiting for reply"
                            isMyTurn -> "Your Turn (${mySide.label})"
                            else -> "${oppPlayer?.bestName ?: "Opponent"}'s Turn"
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (game.checkedKingSquare.isNotBlank() && !isFinished) colors.danger else colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (game.lastMoveSan.isNotBlank()) {
                            Surface(
                                shape = CircleShape,
                                color = colors.surface.copy(alpha = 0.85f)
                            ) {
                                val moveNum = (game.moveHistorySan.size + 1) / 2
                                Text(
                                    text = "$moveNum. ${game.lastMoveSan}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = colors.accentGold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 3. Opponent Player Bar (Directly Above Board)
            ChessPlayerHudBar(
                player = oppPlayer,
                side = oppSide,
                isTurn = game.phaseEnum == ChessRoomStatus.PLAYING && game.turnSideEnum == oppSide,
                isOnline = oppPlayer != null && room.connected[oppPlayer.uid] == true,
                isSpeaking = oppPlayer != null && isInVoice && voiceState.speakingAgoraUids.contains(
                    VoiceCallManager.toAgoraUid(oppPlayer.uid)
                ),
                capturedPieces = if (oppSide == ChessSide.WHITE) materialSummary.capturedByWhite else materialSummary.capturedByBlack,
                capturedPieceSide = oppSide.opposite,
                materialAdvantage = if (oppSide == ChessSide.WHITE) materialSummary.whiteAdvantage else materialSummary.blackAdvantage,
                timeRemainingMs = if (oppSide == ChessSide.WHITE) whiteDisplayMs else blackDisplayMs,
                isTimed = room.meta.timeControlEnum.isTimed
            )

            // 4. Cached 8x8 Chess Board with Tap + Drag-and-Drop + Glide Animations
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                val boardDp = minOf(maxWidth, maxHeight)
                val isClassicFlat = selectedTheme == ChessBoardTheme.TOURNAMENT_GREEN
                Surface(
                    shape = RoundedCornerShape(if (isClassicFlat) 8.dp else 14.dp),
                    color = if (isClassicFlat) Color.Transparent else selectedTheme.frameOuter,
                    border = if (isClassicFlat) null else BorderStroke(2.dp, selectedTheme.frameHairline.copy(alpha = 0.72f)),
                    shadowElevation = if (isClassicFlat) 6.dp else 10.dp,
                    modifier = Modifier
                        .size(boardDp)
                        .padding(if (isClassicFlat) 0.dp else 3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(if (isClassicFlat) 8.dp else 11.dp))
                            .onSizeChanged { boardSizePx = it.width }
                            .pointerInput(game.fen, isMyTurn, isFlipped, pendingPromotion, boardSizePx) {
                                detectTapGestures { offset ->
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
                                        // Allow friendly King -> Rook castling tap
                                        val normalizedDest = ChessEngineHelper.normalizeCastleDestination(game.fen, currentSel, tappedSq)
                                        if (legalTargets.any { it.toSquare == normalizedDest }) {
                                            attemptMove(currentSel, tappedSq)
                                            return@detectTapGestures
                                        }
                                    }

                                    // Select friendly piece
                                    if (tappedPiece != null && tappedPiece.side == mySide) {
                                        FeedbackManager.playUiTap()
                                        selectedSquare = tappedSq
                                        legalTargets = ChessEngineHelper.getLegalTargetsFrom(game.fen, tappedSq)
                                    } else {
                                        selectedSquare = null
                                        legalTargets = emptyList()
                                    }
                                }
                            }
                            .pointerInput(game.fen, isMyTurn, isFlipped, pendingPromotion, boardSizePx) {
                                detectDragGestures(
                                    onDragStart = { startOffset ->
                                        if (!isMyTurn || pendingPromotion != null || boardSizePx <= 0) return@detectDragGestures
                                        val cellPx = boardSizePx / 8f
                                        val col = (startOffset.x / cellPx).toInt().coerceIn(0, 7)
                                        val row = (startOffset.y / cellPx).toInt().coerceIn(0, 7)
                                        val sq = ChessBoardGeometry.visualCellToSquare(row, col, isFlipped) ?: return@detectDragGestures
                                        val piece = boardPieces[sq]
                                        if (piece != null && piece.side == mySide) {
                                            FeedbackManager.playUiTap()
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
                                    onDragCancel = {
                                        draggingSquare = null
                                    }
                                )
                            }
                            .testTag("chess_board_canvas")
                    ) {
                        val cachedBoard = remember(boardSizePx, selectedTheme, isFlipped) {
                            if (boardSizePx > 0) {
                                ChessBoardCache.getOrCreate(boardSizePx, selectedTheme, isFlipped)
                            } else null
                        }

                        // Layer 1: Static 8x8 Board isolated in its own GPU RenderNode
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

                        // Dynamic Pieces, Highlights, Glides & Drag Overlay Canvas
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cell = size.width / 8f

                            // Layer 2: Last Move (From & To) Warm Yellow-Lime Highlight (#BFF5F682)
                            listOfNotNull(game.lastMoveFrom, game.lastMoveTo).forEach { sq ->
                                if (sq == selectedSquare) return@forEach
                                val (r, c) = ChessBoardGeometry.squareToVisualCell(sq, isFlipped) ?: return@forEach
                                drawRect(
                                    color = Color(0xBFF5F682),
                                    topLeft = Offset(c * cell, r * cell),
                                    size = Size(cell, cell)
                                )
                            }

                            // Layer 3: Selected Square Translucent Warm Yellow-Lime (#BFF5F682)
                            selectedSquare?.let { sq ->
                                val (r, c) = ChessBoardGeometry.squareToVisualCell(sq, isFlipped) ?: return@let
                                drawRect(
                                    color = Color(0xBFF5F682),
                                    topLeft = Offset(c * cell, r * cell),
                                    size = Size(cell, cell)
                                )
                            }

                            // Layer 4: Soft Radial Crimson Check Glow (#D9E83838 -> #00E83838)
                            if (game.checkedKingSquare.isNotBlank()) {
                                val (r, c) = ChessBoardGeometry.squareToVisualCell(game.checkedKingSquare, isFlipped) ?: return@Canvas
                                val center = Offset((c + 0.5f) * cell, (r + 0.5f) * cell)
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            Color(0xD9E83838).copy(alpha = (0.85f * checkPulse).coerceIn(0f, 1f)),
                                            Color(0x66E83838).copy(alpha = (0.45f * checkPulse).coerceIn(0f, 1f)),
                                            Color(0x00E83838)
                                        ),
                                        center = center,
                                        radius = cell * 0.68f
                                    ),
                                    center = center,
                                    radius = cell * 0.68f
                                )
                            }

                            // Layer 5: Chess.com-Style Legal Move Indicators (16% dark alpha dots & hollow capture rings)
                            val dotPop = legalDotsPop.value.coerceAtLeast(0.05f)
                            val cueColor = Color.Black.copy(alpha = 0.16f)
                            legalTargets.forEachIndexed { idx, target ->
                                val (r, c) = ChessBoardGeometry.squareToVisualCell(target.toSquare, isFlipped) ?: return@forEachIndexed
                                val center = Offset((c + 0.5f) * cell, (r + 0.5f) * cell)
                                val stagger = ((dotPop - idx * 0.03f).coerceIn(0f, 1.25f))
                                if (target.isCapture) {
                                    drawCircle(
                                        color = cueColor,
                                        radius = cell * 0.43f * stagger.coerceAtMost(1.10f),
                                        center = center,
                                        style = Stroke(width = cell * 0.085f)
                                    )
                                } else {
                                    drawCircle(
                                        color = cueColor,
                                        radius = cell * 0.165f * stagger,
                                        center = center
                                    )
                                }
                            }

                            // Layer 6: Static High-DPI Neo Vector Pieces (84% visual height, baseline at y = 0.90*cell)
                            val piecePad = 0f
                            val basePiecePx = cell.coerceAtLeast(1f)
                            val pieceDrawSize = basePiecePx.roundToInt().coerceAtLeast(1)
                            val liftFrac = selectedLiftAnim.value.coerceIn(0f, 1.2f)
                            for ((sq, piece) in boardPieces) {
                                if (sq == draggingSquare) continue
                                if (sq == glideToSq && glideFromSq != null) continue
                                if (sq == glideRookToSq && glideRookFromSq != null) continue
                                val (r, c) = ChessBoardGeometry.squareToVisualCell(sq, isFlipped) ?: continue
                                val sprite = ChessPieceSpriteCache.getSprite(piece, pieceDrawSize)

                                val isMagneticSelected = sq == selectedSquare && draggingSquare == null
                                val isSettling = sq == settleSq
                                val scaleMul = when {
                                    isMagneticSelected -> 1f + 0.10f * liftFrac
                                    isSettling -> settleScale.value
                                    else -> 1f
                                }
                                val liftY = if (isMagneticSelected) 4.dp.toPx() * liftFrac else 0f
                                val drawPx = (basePiecePx * scaleMul).roundToInt().coerceAtLeast(1)
                                val cx = (c + 0.5f) * cell
                                val cy = (r + 0.5f) * cell - liftY

                                if (isMagneticSelected && liftFrac > 0.05f) {
                                    drawCircle(
                                        color = Color(0x38000000).copy(alpha = 0.28f * liftFrac.coerceIn(0f, 1f)),
                                        radius = cell * (0.34f + 0.06f * liftFrac),
                                        center = Offset(cx, (r + 0.56f) * cell)
                                    )
                                }

                                drawImage(
                                    image = sprite,
                                    dstOffset = IntOffset(
                                        (cx - drawPx / 2f).roundToInt(),
                                        (cy - drawPx / 2f).roundToInt()
                                    ),
                                    dstSize = IntSize(drawPx, drawPx),
                                    filterQuality = FilterQuality.High
                                )
                            }

                            // Layer 6B: Captured Piece 140ms Shrink + Fade Out
                            val capSq = capturedGhostSq
                            val capPiece = capturedGhostPiece
                            val capAlpha = captureOutAnim.value.coerceIn(0f, 1f)
                            if (capSq != null && capPiece != null && capAlpha > 0.02f) {
                                val cellCoord = ChessBoardGeometry.squareToVisualCell(capSq, isFlipped)
                                if (cellCoord != null) {
                                    val (cr, cc) = cellCoord
                                    val capScale = 0.55f + 0.45f * capAlpha
                                    val capPx = (basePiecePx * capScale).roundToInt().coerceAtLeast(1)
                                    val cx = (cc + 0.5f) * cell
                                    val cy = (cr + 0.5f) * cell
                                    val sprite = ChessPieceSpriteCache.getSprite(capPiece, pieceDrawSize)
                                    drawImage(
                                        image = sprite,
                                        dstOffset = IntOffset(
                                            (cx - capPx / 2f).roundToInt(),
                                            (cy - capPx / 2f).roundToInt()
                                        ),
                                        dstSize = IntSize(capPx, capPx),
                                        alpha = capAlpha,
                                        filterQuality = FilterQuality.High
                                    )
                                }
                            }

                            // Layer 7: Gliding Piece (220ms smooth interpolation + parabolic leap arc for Knights) + Castling Rook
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
                                        kotlin.math.sin(t * kotlin.math.PI).toFloat() * cell * 0.36f
                                    } else {
                                        kotlin.math.sin(t * kotlin.math.PI).toFloat() * cell * 0.08f
                                    }
                                    val arcScale = if (gPiece.type == ChessPieceType.KNIGHT) {
                                        1f + kotlin.math.sin(t * kotlin.math.PI).toFloat() * 0.14f
                                    } else {
                                        1.04f
                                    }
                                    val drawPx = (basePiecePx * arcScale).roundToInt().coerceAtLeast(1)
                                    val cx = (curCol + 0.5f) * cell
                                    val cy = (curRow + 0.5f) * cell - arcHeight
                                    if (arcHeight > 2f) {
                                        drawCircle(
                                            color = Color(0x30000000),
                                            radius = cell * 0.32f,
                                            center = Offset(cx, (curRow + 0.56f) * cell)
                                        )
                                    }
                                    val sprite = ChessPieceSpriteCache.getSprite(gPiece, pieceDrawSize)
                                    drawImage(
                                        image = sprite,
                                        dstOffset = IntOffset(
                                            (cx - drawPx / 2f).roundToInt(),
                                            (cy - drawPx / 2f).roundToInt()
                                        ),
                                        dstSize = IntSize(drawPx, drawPx),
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
                                        dstOffset = IntOffset(
                                            (curCol * cell + piecePad).roundToInt(),
                                            (curRow * cell + piecePad).roundToInt()
                                        ),
                                        dstSize = IntSize(pieceDrawSize, pieceDrawSize),
                                        filterQuality = FilterQuality.High
                                    )
                                }
                            }

                            // Layer 8: Lifted Dragging Piece (1.18x scale slightly above finger + soft drop shadow)
                            val dragSq = draggingSquare
                            if (dragSq != null) {
                                val dragPiece = boardPieces[dragSq]
                                if (dragPiece != null) {
                                    val liftedSize = (cell * 1.18f).roundToInt()
                                    val centerX = dragPointerOffset.x
                                    val centerY = dragPointerOffset.y - cell * 0.35f
                                    drawCircle(
                                        color = Color(0x45000000),
                                        radius = cell * 0.38f,
                                        center = Offset(centerX, centerY + cell * 0.32f)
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

                // Pawn Promotion Modal Overlay (Centered over board)
                val promo = pendingPromotion
                if (promo != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f))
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

            // 5. Local Player Bar (Directly Below Board)
            ChessPlayerHudBar(
                player = myPlayer,
                side = mySide,
                isTurn = isMyTurn,
                isOnline = true,
                isSpeaking = myPlayer != null && isInVoice && voiceState.speakingAgoraUids.contains(
                    VoiceCallManager.toAgoraUid(myPlayer.uid)
                ),
                capturedPieces = if (mySide == ChessSide.WHITE) materialSummary.capturedByWhite else materialSummary.capturedByBlack,
                capturedPieceSide = mySide.opposite,
                materialAdvantage = if (mySide == ChessSide.WHITE) materialSummary.whiteAdvantage else materialSummary.blackAdvantage,
                timeRemainingMs = if (mySide == ChessSide.WHITE) whiteDisplayMs else blackDisplayMs,
                isTimed = room.meta.timeControlEnum.isTimed
            )

            // 6. Compact SAN Move Ribbon + Offer Draw & Resign Action Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                ) {
                    if (game.moveHistorySan.isEmpty()) {
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        ) {
                            Text(
                                text = "Moves appear here…",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                    } else {
                        val pairs = remember(game.moveHistorySan) {
                            game.moveHistorySan.chunked(2)
                        }
                        LazyRow(
                            state = moveListState,
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(pairs) { index, pair ->
                                val whiteMove = pair.getOrNull(0).orEmpty()
                                val blackMove = pair.getOrNull(1).orEmpty()
                                Text(
                                    text = "${index + 1}. $whiteMove${if (blackMove.isNotBlank()) " $blackMove" else ""}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = if (index == pairs.lastIndex) FontWeight.ExtraBold else FontWeight.Medium
                                    ),
                                    color = if (index == pairs.lastIndex) colors.accentGold else colors.textPrimary
                                )
                            }
                        }
                    }
                }

                if (game.phaseEnum == ChessRoomStatus.PLAYING) {
                    val alreadyOffered = game.drawOfferByUid == currentUserId
                    Surface(
                        onClick = {
                            if (!alreadyOffered) {
                                FeedbackManager.playUiTap()
                                onOfferDraw()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (alreadyOffered) colors.accentGold.copy(alpha = 0.2f) else colors.surfaceElevated,
                        border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("chess_offer_draw_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Handshake,
                                contentDescription = "Offer draw",
                                tint = if (alreadyOffered) colors.accentGold else colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (alreadyOffered) "Sent" else "Draw",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (alreadyOffered) colors.accentGold else colors.textPrimary
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            showResignDialog = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = colors.dangerContainer,
                        border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("chess_resign_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 9.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Flag,
                                contentDescription = "Resign",
                                tint = colors.danger,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // 7. Floating 54dp Reaction & Speech-Pill Chat Dock
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = colors.surfaceElevated,
                border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.75f)),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CHESS_QUICK_EMOJIS.forEach { emoji ->
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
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

                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            showChatDrawer = true
                        },
                        shape = CircleShape,
                        color = colors.primaryContainer,
                        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("chess_open_chat_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Chat,
                                    contentDescription = "In-game chat",
                                    tint = colors.primary,
                                    modifier = Modifier.size(17.dp)
                                )
                                if (unreadChatCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(colors.danger)
                                    )
                                }
                            }
                            Text(
                                text = "Chat",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.primary
                            )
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
                .padding(top = 92.dp)
        ) {
            val pair = activeReactionBubble
            if (pair != null) {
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

        // Auto-sizing 6-second Speech Pill for Incoming Chat Messages (Clear of Board & Avatars)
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
                    onClick = { showChatDrawer = true },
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

        // Post-Game Victory Confetti Cannon & Result / Rematch Modal
        if (isFinished) {
            val iWon = game.winnerUid == currentUserId
            val isDraw = game.winnerUid.isBlank()
            if (iWon) {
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
                            text = "${game.resultReason} · ${game.moveHistorySan.size} half-moves",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )

                        // Player Avatars Summary Row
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

        // Isolated In-Game Chat Scrim Drawer (Zero Board Resize!)
        if (showChatDrawer) {
            ChessInGameChatOverlay(
                messages = room.chat,
                currentUserId = currentUserId,
                onSendMessage = onSendChatMessage,
                onDismiss = { showChatDrawer = false }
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
private fun ChessPlayerHudBar(
    player: ChessPlayer?,
    side: ChessSide,
    isTurn: Boolean,
    isOnline: Boolean,
    isSpeaking: Boolean,
    capturedPieces: List<ChessPieceType>,
    capturedPieceSide: ChessSide,
    materialAdvantage: Int,
    timeRemainingMs: Long,
    isTimed: Boolean
) {
    val colors = MorganTheme.colors
    val isLowTime = isTimed && timeRemainingMs in 1L..29_999L
    val isCriticalTime = isTimed && timeRemainingMs in 1L..9_999L

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isTurn) colors.surfaceElevated else colors.surface,
        border = BorderStroke(
            width = if (isTurn) 1.5.dp else 1.dp,
            color = if (isTurn) colors.primary else colors.hairline.copy(alpha = 0.65f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .border(
                        width = if (isSpeaking) 2.2.dp else 1.2.dp,
                        color = if (isSpeaking) colors.secondary else colors.hairline.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(15.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                MorganSquircleAvatar(
                    name = player?.bestName ?: side.label,
                    photoUrl = player?.avatarUrl.orEmpty(),
                    size = 38.dp,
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
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!player?.username.isNullOrBlank()) {
                        Text(
                            text = "@${player!!.username}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Captured pieces (16dp crisp vector sprites) + material diff pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.height(18.dp)
                ) {
                    capturedPieces.take(12).forEach { pieceType ->
                        val sprite = remember(pieceType, capturedPieceSide) {
                            ChessPieceSpriteCache.getSprite(pieceType, capturedPieceSide, 96)
                        }
                        Image(
                            bitmap = sprite,
                            contentDescription = pieceType.wire,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    if (materialAdvantage > 0) {
                        Spacer(modifier = Modifier.width(3.dp))
                        Surface(
                            shape = CircleShape,
                            color = colors.secondaryContainer
                        ) {
                            Text(
                                text = "+$materialAdvantage",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold
                                ).withTabularDigits(),
                                color = colors.secondary,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 0.5.dp)
                            )
                        }
                    }
                }
            }

            // Live Digital Chess Clock Pill
            val clockText = remember(isTimed, timeRemainingMs) {
                if (!isTimed) {
                    "∞"
                } else {
                    val safe = timeRemainingMs.coerceAtLeast(0L)
                    if (safe < 10_000L) {
                        val secs = safe / 1000L
                        val tenths = (safe % 1000L) / 100L
                        "%d.%d".format(secs, tenths)
                    } else {
                        val totalSec = safe / 1000L
                        val mins = totalSec / 60L
                        val secs = totalSec % 60L
                        "%d:%02d".format(mins, secs)
                    }
                }
            }

            val clockBg = when {
                isCriticalTime && isTurn -> colors.danger
                isLowTime && isTurn -> Color(0xFFD97706)
                isTurn -> colors.primary
                else -> colors.surfaceElevated
            }
            val clockFg = when {
                isTurn -> Color.White
                else -> colors.textPrimary
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = clockBg,
                border = if (!isTurn) BorderStroke(1.dp, colors.hairline.copy(alpha = 0.7f)) else null
            ) {
                Text(
                    text = clockText,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp
                    ).withTabularDigits(),
                    color = clockFg,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun ChessInGameChatOverlay(
    messages: List<ChessChatMessage>,
    currentUserId: String,
    onSendMessage: (text: String, stickerId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MorganTheme.colors
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var draft by remember { mutableStateOf("") }
    var showStickers by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(messages.lastIndex) }
        }
    }

    fun sendNow() {
        val clean = draft.trim()
        if (clean.isEmpty()) return
        FeedbackManager.playMessageSent()
        onSendMessage(clean, "")
        draft = ""
        showStickers = false
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
    }

    fun dismissClean() {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
        onDismiss()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable { dismissClean() }
            .imePadding(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = colors.surface,
            modifier = Modifier
                .fillMaxWidth()
                .height(370.dp)
                .clickable(enabled = false) {}
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Table Chat",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = colors.textPrimary
                    )
                    IconButton(onClick = { dismissClean() }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close chat", tint = colors.textSecondary)
                    }
                }

                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        val isMine = msg.senderUid == currentUserId
                        if (msg.isSystem || msg.senderUid == "system") {
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                        } else {
                            val kinetic = remember(msg.stickerId) {
                                if (msg.stickerId.isNotBlank()) {
                                    KineticStickerPack.all.firstOrNull { it.id == msg.stickerId }
                                } else null
                            }
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                            ) {
                                if (!isMine) {
                                    Text(
                                        text = msg.senderName,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = colors.accentGold
                                    )
                                }
                                if (kinetic != null) {
                                    Box(modifier = Modifier.size(86.dp).clip(RoundedCornerShape(14.dp))) {
                                        KineticStickerCard(sticker = kinetic, compact = true, modifier = Modifier.fillMaxSize())
                                    }
                                } else if (msg.stickerId.startsWith("http", ignoreCase = true)) {
                                    AsyncImage(
                                        model = msg.stickerId,
                                        contentDescription = "Sticker",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.size(86.dp).clip(RoundedCornerShape(12.dp))
                                    )
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (isMine) colors.primary else colors.surfaceElevated
                                    ) {
                                        Text(
                                            text = msg.text,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isMine) colors.onPrimary else colors.textPrimary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = showStickers) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(KineticStickerPack.all.take(10), key = { it.id }) { st ->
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
                                KineticStickerCard(sticker = st, compact = true, modifier = Modifier.fillMaxSize())
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(onClick = { showStickers = !showStickers }, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEmotions,
                            contentDescription = "Stickers",
                            tint = if (showStickers) colors.primary else colors.textSecondary
                        )
                    }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it.take(240) },
                        placeholder = { Text("Message opponent…", style = MaterialTheme.typography.bodySmall) },
                        singleLine = true,
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primary,
                            unfocusedBorderColor = colors.hairline.copy(alpha = 0.7f)
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { sendNow() }),
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        onClick = { sendNow() },
                        shape = CircleShape,
                        color = colors.primary,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send",
                                tint = colors.onPrimary,
                                modifier = Modifier.size(18.dp)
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
private fun ChessInviteFriendSheet(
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
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Invite Friend to Chess #$roomCode",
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
