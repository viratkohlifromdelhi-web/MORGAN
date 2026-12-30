package com.example.snakes

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.example.data.DjPlaybackStatus
import com.example.data.FeedbackManager
import com.example.data.RoomDjState
import com.example.data.VoiceCallManager
import com.example.data.feedback.FeedbackEvent
import com.example.data.feedback.FeedbackEventKind
import com.example.data.feedback.FeedbackOrigin
import com.example.games.GameChatPresenceManager
import com.example.games.GameChatPresenceSnapshot
import com.example.games.GameHaptics
import com.example.games.GameSoundEngine
import com.example.games.ModernRoomChatMessage
import com.example.games.ModernRoomChatSheet
import com.example.games.tokenFResultReveal
import com.example.ludo.LUDO_DICE_MIN_OPTIMISTIC_SPIN_MS
import com.example.ludo.LudoSoundboardSting
import com.example.ludo.drawMomentumGaugeArc
import com.example.ludo.nextDistinctDecoyFace
import com.example.ui.components.GameOverflowAction
import com.example.ui.components.GamePlayerActionSheet
import com.example.ui.components.GameTopBar
import com.example.ui.components.GameVoiceControlSheet
import com.example.ui.components.GameVoicePlayer
import com.example.ui.components.KineticStickerCard
import com.example.ui.components.KineticStickerCategory
import com.example.ui.components.KineticStickerMiniPill
import com.example.ui.components.KineticStickerPack
import com.example.ui.components.MorganPillButton
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.components.RoomDjPalette
import com.example.ui.components.RoomDjSheet
import com.example.ui.components.VoiceAvatarMuteBadge
import com.example.ui.components.rememberIsPlayerSpeaking
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorganMotion
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.safeCutoutTopPadding
import com.example.ui.theme.withTabularDigits
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private val QUICK_SNAKES_EMOJIS = listOf("🙏", "🔥", "💀", "😂", "😤", "👏")
private val QUICK_SNAKES_BANTER = listOf(
    "Lucky 1! 🎲",
    "Watch out! 🐍",
    "Climb time! 🪜",
    "So close! 😱",
    "Crown 100! 🏆",
    "GG! 👏"
)
private const val TURN_TIMER_MS = 25_000L

private sealed interface SnakesMotionSegment {
    val uid: String

    data class WalkHop(
        override val uid: String,
        val startPt: Offset,
        val endPt: Offset,
        val startScale: Float,
        val endScale: Float,
        val liftPeakPx: Float,
        val showSharedHaloAtEnd: Boolean
    ) : SnakesMotionSegment

    data class LadderBaseWait(
        override val uid: String,
        val center: Offset,
        val liftPeakPx: Float
    ) : SnakesMotionSegment

    data class LadderClimb(
        override val uid: String,
        val startSq: Int,
        val endSq: Int,
        val finalOffsetFromCenter: Offset,
        val finalScale: Float,
        val bobAmpPx: Float,
        val liftBasePx: Float,
        val showSharedHaloAtEnd: Boolean
    ) : SnakesMotionSegment

    data class SnakeSlide(
        override val uid: String,
        val headSq: Int,
        val tailSq: Int,
        val finalOffsetFromCenter: Offset,
        val finalScale: Float,
        val swayAmpPx: Float,
        val liftBasePx: Float,
        val showSharedHaloAtEnd: Boolean
    ) : SnakesMotionSegment

    data class ArrivalPop(
        override val uid: String,
        val center: Offset,
        val finalScale: Float,
        val showSharedHalo: Boolean
    ) : SnakesMotionSegment

    data class ReturnGlide(
        override val uid: String,
        val startPt: Offset,
        val endPt: Offset,
        val startScale: Float,
        val endScale: Float,
        val liftPeakPx: Float,
        val wobbleCycles: Double
    ) : SnakesMotionSegment
}

private data class TileBurstSpec(
    val square: Int,
    val isLadder: Boolean
)

private data class LadderSparkleSpec(
    val startSq: Int,
    val endSq: Int
)

private data class ActiveSpeechPopup(
    val senderName: String,
    val text: String,
    val timestamp: Long,
    val durationMs: Long = 6_000L,
    val isSoundSting: Boolean = false
)

private data class ConfettiParticle(
    val startXNorm: Float,
    val startYNorm: Float,
    val vx: Float,
    val vy: Float,
    val color: Color,
    val sizePx: Float,
    val spinRate: Float
)

/**
 * Full-screen studio-grade Snakes & Ladders gameplay screen with maximized edge-to-edge 10×10 board,
 * sculpted cubic-Bézier serpents, seat-matched 2.5D royal pawns, strict 4-stage sequential animations,
 * Agora Live Voice pill, tappable 6s speech pills, and isolated Table Chat with Kinetic Stickers.
 */
@Composable
fun SnakesGameScreen(
    currentUserId: String,
    uiState: SnakesUiState,
    onRollDice: () -> Unit,
    onSelectTheme: (SnakesBoardTheme) -> Unit,
    onSendReaction: (String) -> Unit,
    onSendChatMessage: (String, Boolean) -> Unit,
    onToggleChatDrawer: (Boolean) -> Unit,
    onTurnAnimationStarted: (String) -> Unit = {},
    onTurnAnimationFinished: (String) -> Unit = {},
    onRemovePlayer: (String) -> Unit = {},
    onRematch: () -> Unit,
    onLeaveRoom: () -> Unit,
    onActivateReadyCard: () -> Unit = {},
    onChooseTwinDie: (Int) -> Unit = {},
    onApplyStepNudge: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = MorganTheme.colors
    val density = LocalDensity.current
    val room = uiState.room ?: return
    val meta = room.meta
    val game = room.game
    val orderedPlayers = room.orderedPlayers
    // Multiplayer rules (snakes/ladders layout) are tied to the room theme. Keep
    // artwork pinned to that same theme even if the device preference changes.
    val effectiveTheme = if (uiState.isSoloMode) uiState.effectiveTheme else meta.boardTheme
    val preset = remember(meta.boardTheme, uiState.isSoloMode, effectiveTheme) {
        SnakesBoardPresets.forTheme(if (uiState.isSoloMode) effectiveTheme else meta.boardTheme)
    }

    val soundEnabled by FeedbackManager.soundEnabled.collectAsStateWithLifecycle()
    val hapticsEnabled by FeedbackManager.hapticsEnabled.collectAsStateWithLifecycle()
    val voiceState by VoiceCallManager.state.collectAsStateWithLifecycle()
    val localDjState by VoiceCallManager.djState.collectAsStateWithLifecycle()

    val snakesVoiceChannelId = remember(meta.roomCode, uiState.isSoloMode) {
        if (!uiState.isSoloMode && meta.roomCode.isNotBlank()) "snakes_${meta.roomCode}" else null
    }
    val isInVoice = snakesVoiceChannelId != null && voiceState.isInChannel(snakesVoiceChannelId)
    val roomDjFlow = remember(snakesVoiceChannelId) {
        if (snakesVoiceChannelId != null) VoiceCallManager.observeChannelDjState(snakesVoiceChannelId)
        else flowOf(null)
    }
    val roomDjState by roomDjFlow.collectAsStateWithLifecycle(initialValue = null)
    var showRoomDjSheet by remember(snakesVoiceChannelId) { mutableStateOf(false) }
    var showVoiceControlSheet by remember(snakesVoiceChannelId) { mutableStateOf(false) }
    var selectedPlayerForAction by remember(meta.roomCode) { mutableStateOf<GameVoicePlayer?>(null) }
    val djPalette = RoomDjPalette.forCurrentTheme(isChatMidnight = false)

    val voicePlayers = remember(orderedPlayers, currentUserId, meta.hostUid) {
        orderedPlayers.map { p ->
            GameVoicePlayer(
                uid = p.uid,
                name = p.bestName,
                handle = p.handle,
                photoUrl = p.photoUrl,
                accentColor = p.seatEnum.accentColor,
                isSelf = p.uid == currentUserId,
                isHost = p.uid == meta.hostUid,
                isBot = p.isBot,
                isLeft = p.isLeft,
                isOfflineAi = !p.isLeft && !p.isBot && !p.isOnline
            )
        }
    }

    LaunchedEffect(orderedPlayers) {
        VoiceCallManager.registerRoomParticipantUids(orderedPlayers.map { it.uid })
    }

    // Automatically apply gentle SFX ducking whenever Live Voice is active
    LaunchedEffect(isInVoice) {
        FeedbackManager.setVoiceDucking(isInVoice)
    }

    LaunchedEffect(localDjState.toastMessage, showRoomDjSheet) {
        if (!showRoomDjSheet) {
            val msg = localDjState.toastMessage ?: return@LaunchedEffect
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            VoiceCallManager.clearDjToast()
        }
    }

    val myPlayer = room.players[currentUserId]
    val opponents = remember(orderedPlayers, currentUserId) {
        orderedPlayers.filter { it.uid != currentUserId }
    }
    val isLocalPassAndPlay = meta.isLocalPassAndPlay
    val isMyTurn = meta.status == SnakesRoomStatus.PLAYING &&
        game.phase == SnakesGamePhase.ROLLING &&
        (isLocalPassAndPlay || game.turnUid == currentUserId)
    val activeTurnPlayer = room.players[game.turnUid]
    val isFinished = meta.status == SnakesRoomStatus.FINISHED || game.phase == SnakesGamePhase.FINISHED
    LaunchedEffect(meta.roomCode, game.lastRoll?.rollId) {
        if (game.lastRoll != null) {
            com.example.history.MatchHistoryRecorder.observeSnakesRoll(room)
        }
    }
    LaunchedEffect(meta.roomCode, isFinished) {
        if (isFinished) {
            com.example.history.MatchHistoryRecorder.saveSnakesFinish(
                room = room,
                isSoloMode = uiState.isSoloMode,
                savedByUid = currentUserId
            )
        }
    }
    val isRoomHost = !uiState.isSoloMode && meta.hostUid == currentUserId && currentUserId.isNotBlank()

    var showLeaveDialog by remember { mutableStateOf(false) }
    var showHostPlayersDialog by remember(meta.roomCode) { mutableStateOf(false) }
    var showDiceFairnessSheet by remember(meta.roomCode) { mutableStateOf(false) }
    var pendingRemovePlayer by remember(meta.roomCode) { mutableStateOf<SnakesPlayer?>(null) }
    var showThemeMenu by remember { mutableStateOf(false) }
    var showQuickReactionTray by remember { mutableStateOf(false) }
    var boardSizePx by remember { mutableIntStateOf(0) }
    var replyQuoteTarget by remember { mutableStateOf<String?>(null) }
    val isDynamicArena = meta.ruleset == com.example.ludo.ArenaRuleset.DYNAMIC_ARENA
    var activeDramaBanner by remember(meta.roomCode) { mutableStateOf<String?>(null) }
    var lastShownDramaSeq by remember(meta.roomCode) { mutableLongStateOf(0L) }

    val dismissAllLocalSheets: () -> Unit = {
        showRoomDjSheet = false
        showVoiceControlSheet = false
        selectedPlayerForAction = null
        showQuickReactionTray = false
        showDiceFairnessSheet = false
    }

    LaunchedEffect(meta.roomCode, game.dramaBannerSeq, game.dramaBanner) {
        if (game.dramaBannerSeq > lastShownDramaSeq && game.dramaBanner.isNotBlank()) {
            lastShownDramaSeq = game.dramaBannerSeq
            activeDramaBanner = game.dramaBanner
            delay(1_300L)
            if (lastShownDramaSeq == game.dramaBannerSeq) {
                activeDramaBanner = null
            }
        }
    }

    // Strict visual separation: pawns, HUD square numbers, and top ticker are driven ONLY by
    // the 4-stage animation state machine — never spoiling or teleporting ahead of the motion!
    val view = LocalView.current
    val diceScope = rememberCoroutineScope()
    val displayedPositions = remember(meta.roomCode) { mutableStateMapOf<String, Int>() }
    var activeMotionSegment by remember { mutableStateOf<SnakesMotionSegment?>(null) }
    var activeBurstSpec by remember { mutableStateOf<TileBurstSpec?>(null) }
    var activeSparkleSpec by remember { mutableStateOf<LadderSparkleSpec?>(null) }
    val motionAnim = remember { Animatable(0f) }
    val burstAnim = remember { Animatable(0f) }
    val sparkleAnim = remember { Animatable(0f) }
    var isAnimatingTurn by remember { mutableStateOf(false) }
    var displayedDiceValue by remember(meta.roomCode) {
        mutableIntStateOf(
            if (game.phase != SnakesGamePhase.ROLLING && game.lastRoll != null) {
                game.lastRoll.value.coerceIn(1, 6)
            } else {
                0
            }
        )
    }
    val boardShakeAnim = remember { Animatable(0f) }
    var lockedShakeUid by remember { mutableStateOf<String?>(null) }
    val lockedShakeAnim = remember { Animatable(0f) }

    var displayedTickerText by remember(meta.roomCode) {
        mutableStateOf(
            when {
                isDynamicArena && isLocalPassAndPlay -> "${activeTurnPlayer?.bestName ?: "Player 1"} • Go!"
                isLocalPassAndPlay -> "${activeTurnPlayer?.bestName ?: "Player 1"} • Roll 1"
                isDynamicArena && isMyTurn -> "READY"
                isMyTurn -> "Roll 1 to unlock"
                else -> "${activeTurnPlayer?.bestName ?: "Player"}'s Turn"
            }
        )
    }
    var displayedEventType by remember(meta.roomCode) { mutableStateOf<SnakesEventType?>(SnakesEventType.NORMAL) }
    val reducedMotion = LocalReducedMotion.current
    var lastAnimatedRollId by remember(meta.roomCode) { mutableStateOf(game.lastRoll?.rollId.orEmpty()) }
    var rollObserverSeeded by remember(meta.roomCode) { mutableStateOf(false) }
    var showVictoryConfetti by remember(meta.roomCode) { mutableStateOf(false) }
    val confettiProgress = remember { Animatable(0f) }

    LaunchedEffect(meta.roomCode) {
        FeedbackManager.initializeRoomRevision(meta.roomCode, game.turnNumber.toLong())
        GameSoundEngine.warmUp(context)
        GameHaptics.warmUp(context)
    }

    // Tappable 6-second speech-pill popups per player UID
    val activeSpeechByUid = remember(meta.roomCode) { mutableStateMapOf<String, ActiveSpeechPopup>() }

    // Keep latest references available inside roll animation without restarting LaunchedEffect
    val latestRoom by rememberUpdatedState(room)
    val latestView by rememberUpdatedState(view)
    val latestIsLocalRollPending by rememberUpdatedState(uiState.isLocalRollPending)
    val latestOnTurnAnimStarted by rememberUpdatedState(onTurnAnimationStarted)
    val latestOnTurnAnimFinished by rememberUpdatedState(onTurnAnimationFinished)
    val latestIsAnimatingTurn by rememberUpdatedState(isAnimatingTurn)

    // Voice permission launcher
    val startJoinVoice: () -> Unit = {
        val cid = snakesVoiceChannelId
        if (cid != null) {
            VoiceCallManager.joinChannel(
                channelId = cid,
                contextLabel = "Snakes ${meta.roomCode}",
                firebaseUid = currentUserId,
                displayName = myPlayer?.bestName ?: "Player",
                defaultSpeaker = true
            )
        }
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startJoinVoice()
        } else {
            Toast.makeText(context, "Microphone permission is required for Live Voice.", Toast.LENGTH_SHORT).show()
        }
    }

    val handleLeaveConfirmed: () -> Unit = {
        FeedbackManager.setVoiceDucking(false)
        snakesVoiceChannelId?.let { VoiceCallManager.leaveIfInChannel(it) }
        onLeaveRoom()
    }

    DisposableEffect(snakesVoiceChannelId) {
        onDispose {
            FeedbackManager.setVoiceDucking(false)
            snakesVoiceChannelId?.let { VoiceCallManager.leaveIfInChannel(it) }
        }
    }

    val presenceScope = rememberCoroutineScope()
    val snakesSelfColorHex = remember(myPlayer?.seatEnum) {
        when (myPlayer?.seatEnum) {
            SnakesSeat.RUBY -> "#E06D44"
            SnakesSeat.SAPPHIRE -> "#2E9BF0"
            SnakesSeat.AMBER -> "#EAB308"
            SnakesSeat.EMERALD -> "#22C55E"
            SnakesSeat.AMETHYST -> "#9333EA"
            SnakesSeat.TANGERINE -> "#F97316"
            else -> "#34D399"
        }
    }
    val chatPresenceManager = remember(meta.roomCode, currentUserId, uiState.isSoloMode, isLocalPassAndPlay) {
        if (!uiState.isSoloMode && !isLocalPassAndPlay && meta.roomCode.isNotBlank() && currentUserId.isNotBlank()) {
            GameChatPresenceManager(
                roomRoot = SnakesRepository.NODE_SNAKES_ROOMS,
                roomKey = meta.roomCode.trim().uppercase(),
                selfUid = currentUserId,
                selfDisplayName = myPlayer?.bestName ?: "Player",
                selfColorHex = snakesSelfColorHex,
                selfPhotoUrl = myPlayer?.photoUrl.orEmpty(),
                scope = presenceScope
            )
        } else {
            null
        }
    }
    LaunchedEffect(chatPresenceManager, myPlayer?.bestName, snakesSelfColorHex, myPlayer?.photoUrl) {
        chatPresenceManager?.updateSelfProfile(
            displayName = myPlayer?.bestName ?: "Player",
            colorHex = snakesSelfColorHex,
            photoUrl = myPlayer?.photoUrl.orEmpty()
        )
    }
    DisposableEffect(chatPresenceManager) {
        chatPresenceManager?.start()
        onDispose { chatPresenceManager?.leave() }
    }
    val chatPresenceFlow = remember(chatPresenceManager) {
        chatPresenceManager?.snapshot ?: kotlinx.coroutines.flow.flowOf(GameChatPresenceSnapshot())
    }
    val chatPresence by chatPresenceFlow.collectAsStateWithLifecycle(initialValue = GameChatPresenceSnapshot())

    val hostKeyboardController = LocalSoftwareKeyboardController.current
    val hostFocusManager = LocalFocusManager.current
    val hostView = LocalView.current

    fun dismissHostKeyboardNow() {
        hostFocusManager.clearFocus(force = true)
        hostKeyboardController?.hide()
        val imm = hostView.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(hostView.windowToken, 0)
    }

    LaunchedEffect(uiState.isChatOpen) {
        if (!uiState.isChatOpen) {
            dismissHostKeyboardNow()
        }
    }

    BackHandler(enabled = true) {
        if (uiState.isChatOpen) {
            dismissHostKeyboardNow()
            onToggleChatDrawer(false)
        } else if (isFinished) {
            handleLeaveConfirmed()
        } else {
            showLeaveDialog = true
        }
    }

    // Initialize visual positions for newly joined players or when idle
    LaunchedEffect(room.positions, isAnimatingTurn, game.lastRoll?.rollId) {
        if (!isAnimatingTurn && (game.lastRoll == null || game.lastRoll.rollId == lastAnimatedRollId)) {
            room.orderedPlayers.forEach { p ->
                displayedPositions[p.uid] = room.positionOf(p.uid)
            }
            if (game.lastRoll == null) {
                val activePos = room.positionOf(if (isLocalPassAndPlay) game.turnUid else currentUserId)
                val turnName = room.players[game.turnUid]?.bestName ?: "Player"
                displayedTickerText = when {
                    isFinished -> "🏆 ${room.players[game.winnerUid]?.bestName ?: "Winner"} Wins!"
                    !isDynamicArena && isLocalPassAndPlay && activePos == 0 -> "$turnName • Roll 1"
                    isLocalPassAndPlay -> "$turnName's Turn"
                    !isDynamicArena && isMyTurn && activePos == 0 -> "Roll 1 to unlock"
                    isMyTurn -> "READY"
                    uiState.isSoloMode && game.turnUid == SnakesViewModel.BOT_VIPER_UID -> "Viper Bot thinking…"
                    else -> "$turnName's Turn"
                }
            }
        }
    }

    // Turn alert chime when turn hands over to local player after animations complete
    var prevMyTurn by remember(meta.roomCode) { mutableStateOf(false) }
    LaunchedEffect(isMyTurn, isAnimatingTurn) {
        if (isMyTurn && !isAnimatingTurn && !prevMyTurn && game.turnNumber > 0) {
            GameSoundEngine.play(GameSoundEngine.GameSfxCue.TURN_CHIME)
            GameHaptics.onLineOrMove(latestView)
        }
        prevMyTurn = isMyTurn && !isAnimatingTurn
    }

    // Turn timer countdown (paused while animating a turn)
    var turnRemainingFraction by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(game.turnUid, game.turnStartedAt, game.phase, game.turnDurationMs, isAnimatingTurn) {
        if (game.phase != SnakesGamePhase.ROLLING || isFinished) {
            turnRemainingFraction = 0f
            return@LaunchedEffect
        }
        if (isAnimatingTurn) {
            turnRemainingFraction = 1f
            return@LaunchedEffect
        }
        val effectiveTurnMs = game.turnDurationMs.takeIf { it > 0L } ?: TURN_TIMER_MS
        val offsetMs = uiState.serverTimeOffsetMs
        val startAt = if (game.turnStartedAt > 0L) game.turnStartedAt else (System.currentTimeMillis() + offsetMs)
        while (true) {
            val elapsed = ((System.currentTimeMillis() + offsetMs) - startAt).coerceAtLeast(0L)
            turnRemainingFraction = (1f - elapsed.toFloat() / effectiveTurnMs.toFloat()).coerceIn(0f, 1f)
            if (turnRemainingFraction <= 0f) break
            delay(120L)
        }
    }

    // One result per match after last movement ends
    val finalRollSettled = !isAnimatingTurn && (game.lastRoll == null || game.lastRoll.rollId == lastAnimatedRollId)
    LaunchedEffect(isFinished, finalRollSettled) {
        if (isFinished && finalRollSettled && !showVictoryConfetti) {
            withFrameNanos { }
            if (latestIsAnimatingTurn) return@LaunchedEffect
            showVictoryConfetti = true
            FeedbackManager.playVictoryFanfare(
                matchResultId = "snakes_win_${meta.roomCode}_${game.turnNumber}",
                isLocalWin = game.winnerUid == currentUserId
            )
            if (!reducedMotion) {
                confettiProgress.snapTo(0f)
                confettiProgress.animateTo(1f, animationSpec = tween(1800, easing = LinearEasing))
            } else {
                confettiProgress.snapTo(1f)
            }
        } else if (!isFinished) {
            showVictoryConfetti = false
        }
    }

    // Watch incoming chat messages -> show 6-second tappable speech pill above sender HUD pod
    var lastPoppedChatId by remember(meta.roomCode) { mutableStateOf("") }
    LaunchedEffect(room.chatMessages.lastOrNull()?.id) {
        val last = room.chatMessages.lastOrNull() ?: return@LaunchedEffect
        if (last.id.isNotBlank() && last.id != lastPoppedChatId) {
            lastPoppedChatId = last.id
            activeSpeechByUid[last.senderUid] = ActiveSpeechPopup(
                senderName = last.senderName,
                text = last.text,
                timestamp = last.timestamp
            )
            if (last.senderUid != currentUserId) {
                FeedbackManager.playEmojiPop()
            }
        }
    }

    // Warm audio mixer on room entry so dice, hops, and soundboard reactions fire with 0ms latency
    LaunchedEffect(meta.roomCode) {
        FeedbackManager.warmUpAudioMixer()
    }

    // Watch incoming emoji & soundboard reactions -> show synced floating pill on HUD
    val seenReactionTs = remember(meta.roomCode) { mutableStateMapOf<String, Long>() }
    var reactionsInitialSeeded by remember(meta.roomCode) { mutableStateOf(false) }
    LaunchedEffect(room.reactions) {
        val nowMs = System.currentTimeMillis()
        if (!reactionsInitialSeeded) {
            reactionsInitialSeeded = true
            room.reactions.forEach { (uid, rx) ->
                if (rx.timestamp > 0L) {
                    seenReactionTs[uid] = rx.timestamp
                }
            }
            return@LaunchedEffect
        }
        room.reactions.forEach { (uid, rx) ->
            val prev = seenReactionTs[uid] ?: 0L
            if (rx.timestamp > prev && rx.emoji.isNotBlank()) {
                seenReactionTs[uid] = rx.timestamp
                // Local sender already fired audio + pill optimistically on tap — skip duplicate echo
                if (uid == currentUserId) return@forEach
                val senderName = room.players[uid]?.bestName ?: "Player"
                val isSoundSting = rx.emoji.startsWith("sfx:")
                val sting = if (isSoundSting) {
                    LudoSoundboardSting.fromKey(rx.emoji.removePrefix("sfx:"))
                } else null
                if (sting != null) {
                    FeedbackManager.playSoundboardSting(sting.key) {
                        activeSpeechByUid[uid] = ActiveSpeechPopup(
                            senderName = senderName,
                            text = "${sting.emoji} ${sting.label}",
                            timestamp = System.currentTimeMillis(),
                            durationMs = (sting.durationMs + 450L).coerceIn(1_800L, 3_600L),
                            isSoundSting = true
                        )
                    }
                } else {
                    FeedbackManager.playEmojiPop()
                    activeSpeechByUid[uid] = ActiveSpeechPopup(
                        senderName = senderName,
                        text = rx.emoji,
                        timestamp = nowMs,
                        durationMs = 4_200L,
                        isSoundSting = false
                    )
                }
            }
        }
    }

    // Auto-clear expired speech & soundboard pills based on each pill's exact clip duration
    LaunchedEffect(activeSpeechByUid.size) {
        while (activeSpeechByUid.isNotEmpty()) {
            delay(180L)
            val nowMs = System.currentTimeMillis()
            val expired = activeSpeechByUid.entries
                .filter { (_, popup) -> nowMs - popup.timestamp >= popup.durationMs }
                .map { it.key }
            expired.forEach { activeSpeechByUid.remove(it) }
        }
    }

    // ============================================================================================
    // 0ms OPTIMISTIC DICE SPIN + 4-STAGE STRICT SEQUENTIAL TURN CHOREOGRAPHY
    // ============================================================================================
    var isDiceRolling by remember(meta.roomCode) { mutableStateOf(false) }
    var isDiceRollingFast by remember(meta.roomCode) { mutableStateOf(false) }
    val optimisticSpinJobRef = remember(meta.roomCode) { mutableStateOf<Job?>(null) }
    val optimisticSpinStartMsRef = remember(meta.roomCode) { mutableLongStateOf(0L) }
    var prevLocalRollPending by remember(meta.roomCode) { mutableStateOf(false) }

    fun startOptimisticSnakesDiceSpin() {
        optimisticSpinJobRef.value?.cancel()
        val spinStartMs = SystemClock.elapsedRealtime()
        optimisticSpinStartMsRef.longValue = spinStartMs
        if (reducedMotion) return
        isDiceRollingFast = false
        isDiceRolling = true
        displayedTickerText = "${myPlayer?.bestName ?: "You"} is rolling..."
        displayedEventType = SnakesEventType.NORMAL
        optimisticSpinJobRef.value = diceScope.launch {
            val seed = System.nanoTime()
            var stepIdx = 0
            var lastDecoyAtMs = spinStartMs
            while (true) {
                val nowMs = SystemClock.elapsedRealtime()
                val elapsed = nowMs - spinStartMs
                val rollNow = latestRoom.game.lastRoll
                val hasNewRoll = rollNow != null && rollNow.rollId.isNotBlank() && rollNow.rollId != lastAnimatedRollId
                if ((!latestIsLocalRollPending && !hasNewRoll && elapsed >= 180L) ||
                    (!hasNewRoll && elapsed >= com.example.ludo.LUDO_DICE_MAX_OPTIMISTIC_SPIN_MS)
                ) {
                    // Online RTDB transaction failed/aborted or stalled: cleanly stop spinning instead of spinning 4-5s.
                    isDiceRolling = false
                    isDiceRollingFast = false
                    displayedTickerText = if (isMyTurn) "READY" else displayedTickerText
                    break
                }
                if (nowMs - lastDecoyAtMs >= com.example.ludo.LUDO_DICE_DECOY_INTERVAL_MS) {
                    lastDecoyAtMs = nowMs
                    displayedDiceValue = nextDistinctDecoyFace(displayedDiceValue, stepIdx, seed)
                    stepIdx++
                }
                delay(16L)
            }
        }
    }

    LaunchedEffect(meta.roomCode, uiState.isLocalRollPending) {
        val nowPending = uiState.isLocalRollPending
        if (nowPending && !prevLocalRollPending) {
            prevLocalRollPending = true
            if (optimisticSpinJobRef.value?.isActive != true) {
                startOptimisticSnakesDiceSpin()
            }
        } else if (!nowPending) {
            prevLocalRollPending = false
        }
    }

    DisposableEffect(meta.roomCode) {
        onDispose {
            optimisticSpinJobRef.value?.cancel()
            optimisticSpinJobRef.value = null
        }
    }

    val currentRollId = game.lastRoll?.rollId.orEmpty()
    LaunchedEffect(currentRollId) {
        val roll = latestRoom.game.lastRoll
        if (!rollObserverSeeded) {
            rollObserverSeeded = true
            lastAnimatedRollId = roll?.rollId.orEmpty()
            return@LaunchedEffect
        }
        if (roll == null || roll.rollId.isBlank() || roll.rollId == lastAnimatedRollId) return@LaunchedEffect

        // Wait up to 15 frames if board measurement hasn't completed yet
        var waitFrames = 0
        while (boardSizePx <= 0 && waitFrames < 15) {
            withFrameNanos { }
            waitFrames++
        }
        val boardF = boardSizePx.coerceAtLeast(360).toFloat()
        val cellPx = boardF / meta.gameMode.gridSize.toFloat()

        lastAnimatedRollId = roll.rollId
        isAnimatingTurn = true
        latestOnTurnAnimStarted(roll.rollId)

        val rollerName = latestRoom.players[roll.rollerUid]?.bestName ?: "Player"
        val isMyRoll = roll.rollerUid == currentUserId
        val tenDpPx = with(density) { 10.dp.toPx() }
        val fourteenDpPx = with(density) { 14.dp.toPx() }

        if (reducedMotion) {
            optimisticSpinJobRef.value?.cancel()
            displayedDiceValue = roll.value.coerceIn(1, 6)
            isDiceRolling = false
            isDiceRollingFast = false
            displayedPositions[roll.rollerUid] = roll.finalPos
            if (roll.bumpedVictimUid.isNotBlank() && roll.bumpedToPos > 0) {
                displayedPositions[roll.bumpedVictimUid] = roll.bumpedToPos
            }
            activeMotionSegment = null
            activeBurstSpec = null
            activeSparkleSpec = null
            GameSoundEngine.play(GameSoundEngine.GameSfxCue.DICE_LAND, isRemote = !isMyRoll)
            if (isMyRoll) GameHaptics.onDiceLand(latestView, isSpecial = roll.value == 1)
            when {
                roll.bumpedVictimUid.isNotBlank() -> {
                    GameSoundEngine.play(GameSoundEngine.GameSfxCue.TOKEN_CAPTURE, isRemote = !isMyRoll)
                    if (isMyRoll) GameHaptics.onMajorEvent(latestView)
                }
                roll.eventType == SnakesEventType.LADDER -> {
                    GameSoundEngine.play(GameSoundEngine.GameSfxCue.LADDER_CLIMB, isRemote = !isMyRoll)
                    if (isMyRoll) GameHaptics.onMajorEvent(latestView)
                }
                roll.eventType == SnakesEventType.SNAKE -> {
                    GameSoundEngine.play(GameSoundEngine.GameSfxCue.SNAKE_SLIDE, isRemote = !isMyRoll)
                    if (isMyRoll) GameHaptics.onMajorEvent(latestView)
                }
                roll.finalPos == meta.gameMode.targetSquare -> {
                    GameSoundEngine.play(GameSoundEngine.GameSfxCue.TOKEN_HOME, isRemote = !isMyRoll)
                    if (isMyRoll) GameHaptics.onMajorEvent(latestView)
                }
            }
            isAnimatingTurn = false
            latestOnTurnAnimFinished(roll.rollId)
            return@LaunchedEffect
        }

        // Pin visual position to `fromPos` before Stage 1 begins so there is ZERO early teleport
        displayedPositions[roll.rollerUid] = roll.fromPos

        // Resolve exact diagonal corner anchor & scale for any square (so pawns glide cleanly out of
        // and into shared squares with ZERO sudden center-to-corner snapping!)
        fun slotForSquare(square: Int, moverUid: String): Pair<Offset, Float> {
            if (square <= 0) {
                return Offset(cellPx * 0.5f, boardF - cellPx * 0.08f) to 1.0f
            }
            val center = SnakesBoardGeometry.squareCenterPx(square, boardF, meta.gameMode.gridSize)
            val occupants = latestRoom.orderedPlayers.filter { p ->
                if (p.isLeft) return@filter false
                val pPos = if (p.uid == moverUid) square else (displayedPositions[p.uid] ?: latestRoom.positionOf(p.uid))
                pPos == square
            }
            val idx = occupants.indexOfFirst { it.uid == moverUid }.coerceAtLeast(0)
            val (offset, slotScale) = SnakesBoardGeometry.pawnSlotLayout(idx, occupants.size.coerceAtLeast(1), cellPx)
            return (center + offset) to slotScale
        }

        try {
            // ------------------------------------------------------------------------------------
            // STAGE 1: 0ms Optimistic / Remote Synchronized 3D Dice Tumble (Zero Spoilers!)
            // ------------------------------------------------------------------------------------
            val rollerPlayer = latestRoom.players[roll.rollerUid]
            val isRollerOfflineAi = !uiState.isSoloMode &&
                rollerPlayer != null &&
                !rollerPlayer.isLeft &&
                !rollerPlayer.isBot &&
                !rollerPlayer.isOnline

            val wasOptimisticActive = optimisticSpinJobRef.value?.isActive == true
            optimisticSpinJobRef.value?.cancel()
            optimisticSpinJobRef.value = null

            displayedTickerText = "$rollerName is rolling..."
            displayedEventType = SnakesEventType.NORMAL

            if (wasOptimisticActive || (isMyRoll && optimisticSpinStartMsRef.longValue > 0L)) {
                isDiceRollingFast = false
                isDiceRolling = true
                val startedAt = optimisticSpinStartMsRef.longValue
                optimisticSpinStartMsRef.longValue = 0L
                val minSpinMs = if (isRollerOfflineAi) {
                    com.example.ludo.LUDO_DICE_AI_MIN_SPIN_MS
                } else {
                    LUDO_DICE_MIN_OPTIMISTIC_SPIN_MS
                }
                val seed = roll.rollId.hashCode().toLong()
                var stepIdx = 0
                var lastDecoyAtMs = SystemClock.elapsedRealtime()
                while ((SystemClock.elapsedRealtime() - startedAt) < minSpinMs) {
                    val nowMs = SystemClock.elapsedRealtime()
                    if (nowMs - lastDecoyAtMs >= com.example.ludo.LUDO_DICE_DECOY_INTERVAL_MS) {
                        lastDecoyAtMs = nowMs
                        displayedDiceValue = nextDistinctDecoyFace(displayedDiceValue, stepIdx, seed)
                        stepIdx++
                    }
                    val remaining = minSpinMs - (nowMs - startedAt)
                    if (remaining <= 0L) break
                    delay(minOf(remaining, 16L))
                }
            } else {
                if (!isMyRoll) {
                    GameSoundEngine.play(GameSoundEngine.GameSfxCue.DICE_SHAKE, isRemote = true)
                }
                val tumbleDelays = if (isRollerOfflineAi) {
                    com.example.ludo.LUDO_DICE_FAST_TUMBLE_DELAYS_MS
                } else {
                    com.example.ludo.LUDO_DICE_TUMBLE_DELAYS_MS
                }
                val tumbleFaces = com.example.ludo.buildDeceleratingTumbleSequence(
                    targetFace = roll.value.coerceIn(1, 6),
                    seed = roll.rollId.hashCode().toLong(),
                    count = tumbleDelays.size
                )
                isDiceRollingFast = isRollerOfflineAi
                isDiceRolling = true
                withFrameNanos { }

                tumbleDelays.forEachIndexed { stepIdx, stepDelayMs ->
                    displayedDiceValue = tumbleFaces.getOrElse(stepIdx) {
                        nextDistinctDecoyFace(displayedDiceValue, stepIdx, roll.rollId.hashCode().toLong())
                    }
                    delay(stepDelayMs)
                }
            }

            // Stage B: Reveal authoritative face IMMEDIATELY on landing frame with zero post-land dead stall!
            displayedDiceValue = roll.value.coerceIn(1, 6)
            isDiceRolling = false
            isDiceRollingFast = false
            GameSoundEngine.play(GameSoundEngine.GameSfxCue.DICE_LAND, isRemote = !isMyRoll)
            if (isMyRoll) {
                GameHaptics.onDiceLand(latestView, isSpecial = roll.value == 1)
            }

            // Announce rolled face BEFORE walking begins
            displayedTickerText = "$rollerName rolled ${roll.value}"
            displayedEventType = SnakesEventType.NORMAL

            if (roll.eventType == SnakesEventType.LOCKED_NEED_ONE) {
                displayedTickerText = "$rollerName rolled ${roll.value} • Need 1 to unlock!"
                displayedEventType = SnakesEventType.LOCKED_NEED_ONE
                FeedbackManager.playInvalidAction()
                lockedShakeUid = roll.rollerUid
                val shakePx = with(density) { 5.dp.toPx() }
                for (amp in listOf(shakePx, -shakePx, shakePx * 0.6f, -shakePx * 0.6f, 0f)) {
                    lockedShakeAnim.animateTo(amp, animationSpec = tween(70))
                }
                lockedShakeUid = null
                delay(240L)
            } else {
                if (roll.fromPos == 0 && roll.finalPos == 1 && roll.eventType != SnakesEventType.TRIPLE_ONE) {
                    displayedTickerText = "$rollerName rolled 1! Unlocked onto Sq 1!"
                }

                // --------------------------------------------------------------------------------
                // STAGE 2: Draw-Phase 60/120fps Continuous Parabolic Hop Chain (0 Recompositions!)
                // --------------------------------------------------------------------------------
                val walkSteps: List<Int> = when {
                    roll.eventType == SnakesEventType.TRIPLE_ONE ||
                        roll.eventType == SnakesEventType.TRIPLE_SIX ||
                        roll.eventType == SnakesEventType.OVERSHOOT -> emptyList()
                    roll.fromPos == 0 && roll.walkEndPos == 1 -> listOf(1)
                    roll.fromPos + roll.value > 100 && roll.walkEndPos != roll.fromPos -> {
                        val forward = ((roll.fromPos + 1)..100).toList()
                        val backward = (99 downTo roll.walkEndPos).toList()
                        forward + backward
                    }
                    roll.walkEndPos > roll.fromPos -> ((roll.fromPos + 1)..roll.walkEndPos).toList()
                    else -> emptyList()
                }

                val hasFollowUpSlideOrClimb = roll.eventType == SnakesEventType.LADDER ||
                    roll.eventType == SnakesEventType.SNAKE
                val startEntryPt = Offset(cellPx * 0.5f, boardF - cellPx * 0.08f)
                var (currPt, currScale) = slotForSquare(roll.fromPos, roll.rollerUid)

                val walkHopDurationMs = if (isRollerOfflineAi) 145 else 210
                val walkHopCadenceMs = if (isRollerOfflineAi) 15L else 22L
                val isUnlockFirstStep = roll.fromPos == 0 && roll.walkEndPos == 1
                walkSteps.forEachIndexed { stepIdx, targetSq ->
                    val isFinalWalkStep = stepIdx == walkSteps.lastIndex
                    val (endPt, endScale) = if (isFinalWalkStep && !hasFollowUpSlideOrClimb) {
                        slotForSquare(targetSq, roll.rollerUid)
                    } else {
                        SnakesBoardGeometry.squareCenterPx(targetSq, boardF, meta.gameMode.gridSize) to 1.0f
                    }
                    val stepDurationMs = if (isUnlockFirstStep && stepIdx == 0) {
                        if (isRollerOfflineAi) 175 else 270
                    } else {
                        walkHopDurationMs
                    }
                    val stepLiftPx = if (isUnlockFirstStep && stepIdx == 0) fourteenDpPx else tenDpPx
                    // Frame-accurate synchronous SFX + haptic right at hop launch
                    GameSoundEngine.playTokenHop(stepIdx, isRemote = !isMyRoll)
                    if (isMyRoll) GameHaptics.onTileHop(latestView)

                    activeMotionSegment = SnakesMotionSegment.WalkHop(
                        uid = roll.rollerUid,
                        startPt = currPt,
                        endPt = endPt,
                        startScale = currScale,
                        endScale = endScale,
                        liftPeakPx = stepLiftPx,
                        showSharedHaloAtEnd = isFinalWalkStep && !hasFollowUpSlideOrClimb && endScale < 0.95f
                    )
                    motionAnim.snapTo(0f)
                    motionAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = stepDurationMs, easing = FastOutSlowInEasing)
                    )
                    displayedPositions[roll.rollerUid] = targetSq

                    if (isFinalWalkStep && !hasFollowUpSlideOrClimb && roll.bumpedVictimUid.isBlank()) {
                        if (roll.finalPos == meta.gameMode.targetSquare) {
                            GameSoundEngine.play(GameSoundEngine.GameSfxCue.TOKEN_HOME, isRemote = !isMyRoll)
                            if (isMyRoll) GameHaptics.onMajorEvent(latestView)
                        } else if (roll.fromPos == 0 && roll.finalPos == 1) {
                            if (isMyRoll) GameHaptics.onMajorEvent(latestView)
                        }
                    } else if (!isFinalWalkStep) {
                        delay(walkHopCadenceMs)
                    }
                    currPt = endPt
                    currScale = endScale
                }

                if (roll.eventType == SnakesEventType.OVERSHOOT) {
                    displayedTickerText = "$rollerName needs exact ${meta.gameMode.targetSquare - roll.fromPos} to win!"
                    displayedEventType = SnakesEventType.OVERSHOOT
                    FeedbackManager.playInvalidAction()
                    delay(460L)
                }

                // --------------------------------------------------------------------------------
                // STAGE 3: Audio-Locked Ladder Climb / Bézier Snake Slide / Triple-1 Burn / Bump
                // --------------------------------------------------------------------------------
                when (roll.eventType) {
                    SnakesEventType.LADDER -> {
                        val ladderBaseCenter = SnakesBoardGeometry.squareCenterPx(roll.walkEndPos, boardF, meta.gameMode.gridSize)
                        val (finalPt, finalScale) = slotForSquare(roll.finalPos, roll.rollerUid)
                        val finalOffsetFromCenter = finalPt - SnakesBoardGeometry.squareCenterPx(roll.finalPos, boardF, meta.gameMode.gridSize)

                        activeMotionSegment = SnakesMotionSegment.LadderBaseWait(
                            uid = roll.rollerUid,
                            center = ladderBaseCenter,
                            liftPeakPx = cellPx * 0.10f
                        )
                        activeBurstSpec = TileBurstSpec(square = roll.walkEndPos, isLadder = true)
                        coroutineScope {
                            launch {
                                motionAnim.snapTo(0f)
                                motionAnim.animateTo(1f, tween(durationMillis = 180, easing = FastOutSlowInEasing))
                            }
                            launch {
                                burstAnim.snapTo(0f)
                                burstAnim.animateTo(1f, tween(durationMillis = 180, easing = FastOutSlowInEasing))
                            }
                        }
                        activeBurstSpec = null

                        displayedTickerText = "🪜 $rollerName climbing ${roll.walkEndPos} → ${roll.finalPos}!"
                        displayedEventType = SnakesEventType.LADDER
                        GameSoundEngine.play(GameSoundEngine.GameSfxCue.LADDER_CLIMB, isRemote = !isMyRoll)
                        if (isMyRoll) GameHaptics.onMajorEvent(latestView)

                        val bobAmpPx = with(density) { 2.6.dp.toPx() }
                        activeMotionSegment = SnakesMotionSegment.LadderClimb(
                            uid = roll.rollerUid,
                            startSq = roll.walkEndPos,
                            endSq = roll.finalPos,
                            finalOffsetFromCenter = finalOffsetFromCenter,
                            finalScale = finalScale,
                            bobAmpPx = bobAmpPx,
                            liftBasePx = cellPx * 0.14f,
                            showSharedHaloAtEnd = finalScale < 0.95f
                        )
                        activeSparkleSpec = LadderSparkleSpec(startSq = roll.walkEndPos, endSq = roll.finalPos)
                        val easeInOutCubic = androidx.compose.animation.core.CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
                        coroutineScope {
                            launch {
                                motionAnim.snapTo(0f)
                                motionAnim.animateTo(1f, tween(durationMillis = 520, easing = easeInOutCubic))
                            }
                            launch {
                                sparkleAnim.snapTo(0f)
                                sparkleAnim.animateTo(1f, tween(durationMillis = 520, easing = easeInOutCubic))
                            }
                        }
                        if (roll.finalPos == meta.gameMode.targetSquare) {
                            GameSoundEngine.play(GameSoundEngine.GameSfxCue.TOKEN_HOME, isRemote = !isMyRoll)
                            if (isMyRoll) GameHaptics.onMajorEvent(latestView)
                        }
                        activeMotionSegment = SnakesMotionSegment.ArrivalPop(
                            uid = roll.rollerUid,
                            center = finalPt,
                            finalScale = finalScale,
                            showSharedHalo = finalScale < 0.95f
                        )
                        motionAnim.snapTo(0f)
                        motionAnim.animateTo(1f, tween(durationMillis = 130, easing = MorganMotion.ArriveEasing))
                        displayedPositions[roll.rollerUid] = roll.finalPos
                        activeSparkleSpec = null
                        activeMotionSegment = null
                        delay(110L)
                    }

                    SnakesEventType.SNAKE -> {
                        val snakeHeadCenter = SnakesBoardGeometry.squareCenterPx(roll.walkEndPos, boardF, meta.gameMode.gridSize)
                        val (finalPt, finalScale) = slotForSquare(roll.finalPos, roll.rollerUid)
                        val finalOffsetFromCenter = finalPt - SnakesBoardGeometry.squareCenterPx(roll.finalPos, boardF, meta.gameMode.gridSize)

                        // Brief 180ms pause at snake head so players register the bite before sliding
                        activeMotionSegment = SnakesMotionSegment.LadderBaseWait(
                            uid = roll.rollerUid,
                            center = snakeHeadCenter,
                            liftPeakPx = cellPx * 0.08f
                        )
                        activeBurstSpec = TileBurstSpec(square = roll.walkEndPos, isLadder = false)
                        coroutineScope {
                            launch {
                                motionAnim.snapTo(0f)
                                motionAnim.animateTo(1f, tween(durationMillis = 180, easing = FastOutSlowInEasing))
                            }
                            launch {
                                burstAnim.snapTo(0f)
                                burstAnim.animateTo(1f, tween(durationMillis = 180, easing = FastOutSlowInEasing))
                            }
                        }
                        activeBurstSpec = null

                        displayedTickerText = "🐍 Ouch! $rollerName slid ${roll.walkEndPos} → ${roll.finalPos}"
                        displayedEventType = SnakesEventType.SNAKE
                        GameSoundEngine.play(GameSoundEngine.GameSfxCue.SNAKE_SLIDE, isRemote = !isMyRoll)
                        if (isMyRoll) GameHaptics.onMajorEvent(latestView)

                        activeMotionSegment = SnakesMotionSegment.SnakeSlide(
                            uid = roll.rollerUid,
                            headSq = roll.walkEndPos,
                            tailSq = roll.finalPos,
                            finalOffsetFromCenter = finalOffsetFromCenter,
                            finalScale = finalScale,
                            swayAmpPx = cellPx * 0.07f,
                            liftBasePx = cellPx * 0.08f,
                            showSharedHaloAtEnd = finalScale < 0.95f
                        )
                        val easeInOutCubic = androidx.compose.animation.core.CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
                        motionAnim.snapTo(0f)
                        motionAnim.animateTo(1f, tween(durationMillis = 520, easing = easeInOutCubic))

                        activeMotionSegment = SnakesMotionSegment.ArrivalPop(
                            uid = roll.rollerUid,
                            center = finalPt,
                            finalScale = finalScale,
                            showSharedHalo = finalScale < 0.95f
                        )
                        motionAnim.snapTo(0f)
                        motionAnim.animateTo(1f, tween(durationMillis = 130, easing = MorganMotion.ArriveEasing))
                        displayedPositions[roll.rollerUid] = roll.finalPos
                        activeMotionSegment = null
                        delay(130L)
                    }

                    SnakesEventType.TRIPLE_ONE, SnakesEventType.TRIPLE_SIX -> {
                        val destText = if (roll.finalPos <= 0) "Start" else "Sq ${roll.finalPos}"
                        displayedTickerText = "3 ONES! Turn burned • Back to $destText"
                        displayedEventType = SnakesEventType.TRIPLE_ONE
                        FeedbackManager.playInvalidAction()
                        if (roll.fromPos != roll.finalPos && roll.fromPos > 0) {
                            val (startPt, startScale) = slotForSquare(roll.fromPos, roll.rollerUid)
                            val (endPt, endScale) = if (roll.finalPos <= 0) {
                                startEntryPt to 1.0f
                            } else {
                                slotForSquare(roll.finalPos, roll.rollerUid)
                            }
                            activeMotionSegment = SnakesMotionSegment.ReturnGlide(
                                uid = roll.rollerUid,
                                startPt = startPt,
                                endPt = endPt,
                                startScale = startScale,
                                endScale = endScale,
                                liftPeakPx = cellPx * 0.35f,
                                wobbleCycles = 0.0
                            )
                            motionAnim.snapTo(0f)
                            motionAnim.animateTo(1f, tween(durationMillis = 480, easing = FastOutSlowInEasing))
                        }
                        displayedPositions[roll.rollerUid] = roll.finalPos
                        activeMotionSegment = null
                        delay(240L)
                    }

                    SnakesEventType.BOOST -> {
                        displayedTickerText = "⚡ +2 Boost! ${roll.walkEndPos} → ${roll.finalPos}"
                        displayedEventType = SnakesEventType.BOOST
                        activeBurstSpec = TileBurstSpec(square = roll.finalPos, isLadder = true)
                        burstAnim.snapTo(0f)
                        burstAnim.animateTo(1f, tween(durationMillis = 360, easing = FastOutSlowInEasing))
                        displayedPositions[roll.rollerUid] = roll.finalPos
                        activeMotionSegment = null
                        activeBurstSpec = null
                        delay(110L)
                    }

                    SnakesEventType.SHIELD_PICKUP -> {
                        displayedTickerText = "🛡 Shield gained at Sq ${roll.finalPos}!"
                        displayedEventType = SnakesEventType.SHIELD_PICKUP
                        activeBurstSpec = TileBurstSpec(square = roll.finalPos, isLadder = true)
                        burstAnim.snapTo(0f)
                        burstAnim.animateTo(1f, tween(durationMillis = 320, easing = FastOutSlowInEasing))
                        displayedPositions[roll.rollerUid] = roll.finalPos
                        activeMotionSegment = null
                        activeBurstSpec = null
                        delay(100L)
                    }

                    SnakesEventType.SHIELD_BLOCK -> {
                        displayedTickerText = "🛡 Shield blocked snake at Sq ${roll.walkEndPos}!"
                        displayedEventType = SnakesEventType.SHIELD_BLOCK
                        activeBurstSpec = TileBurstSpec(square = roll.walkEndPos, isLadder = false)
                        burstAnim.snapTo(0f)
                        burstAnim.animateTo(1f, tween(durationMillis = 420, easing = FastOutSlowInEasing))
                        displayedPositions[roll.rollerUid] = roll.finalPos
                        activeMotionSegment = null
                        activeBurstSpec = null
                        delay(160L)
                    }

                    else -> {
                        activeMotionSegment = null
                    }
                }

                // Rival Chaos Tile Bump notification + smooth victim knockback glide
                if (roll.bumpedVictimUid.isNotBlank()) {
                    val victimName = latestRoom.players[roll.bumpedVictimUid]?.bestName ?: "Rival"
                    val victimFromSq = displayedPositions[roll.bumpedVictimUid] ?: roll.walkEndPos
                    GameSoundEngine.play(GameSoundEngine.GameSfxCue.TOKEN_CAPTURE, isRemote = !isMyRoll)
                    if (isMyRoll) GameHaptics.onMajorEvent(latestView)
                    displayedTickerText = "💥 $rollerName bumped $victimName to Sq ${roll.bumpedToPos}!"
                    displayedEventType = SnakesEventType.BUMP
                    if (victimFromSq in 1..meta.gameMode.targetSquare && roll.bumpedToPos in 1..meta.gameMode.targetSquare && victimFromSq != roll.bumpedToPos) {
                        val vStart = SnakesBoardGeometry.squareCenterPx(victimFromSq, boardF, meta.gameMode.gridSize)
                        val (vEnd, vScale) = slotForSquare(roll.bumpedToPos, roll.bumpedVictimUid)
                        activeMotionSegment = SnakesMotionSegment.ReturnGlide(
                            uid = roll.bumpedVictimUid,
                            startPt = vStart,
                            endPt = vEnd,
                            startScale = 1f,
                            endScale = vScale,
                            liftPeakPx = cellPx * 0.42f,
                            wobbleCycles = 3.0
                        )
                        motionAnim.snapTo(0f)
                        motionAnim.animateTo(1f, tween(durationMillis = 320, easing = FastOutSlowInEasing))
                        activeMotionSegment = null
                    }
                    displayedPositions[roll.bumpedVictimUid] = roll.bumpedToPos
                    delay(220L)
                }
            }

            // ------------------------------------------------------------------------------------
            // STAGE 4: Calm Turn Handoff (340ms hold) -> Release UI & Trigger AI Bot Breathing Gap
            // ------------------------------------------------------------------------------------
            latestRoom.orderedPlayers.forEach { p ->
                displayedPositions[p.uid] = latestRoom.positionOf(p.uid)
            }
            delay(340L)

            val freshRoom = latestRoom
            val freshGame = freshRoom.game
            val freshFinished = freshRoom.meta.status == SnakesRoomStatus.FINISHED ||
                freshGame.phase == SnakesGamePhase.FINISHED
            val nextUid = freshGame.turnUid
            val nextPlayerName = freshRoom.players[nextUid]?.bestName ?: "Player"
            val myPosNow = displayedPositions[currentUserId] ?: freshRoom.positionOf(currentUserId)

            displayedTickerText = when {
                freshFinished -> "🏆 ${freshRoom.players[freshGame.winnerUid]?.bestName ?: "Winner"} Wins!"
                nextUid == currentUserId && roll.rollerUid == currentUserId ->
                    "BONUS ROLL! 🔥"
                !isDynamicArena && nextUid == currentUserId && myPosNow == 0 ->
                    "Roll 1 to unlock"
                nextUid == currentUserId ->
                    "READY"
                uiState.isSoloMode && nextUid == SnakesViewModel.BOT_VIPER_UID ->
                    "Viper Bot thinking…"
                else -> "$nextPlayerName's Turn"
            }
            displayedEventType = SnakesEventType.NORMAL
            if (!freshFinished && freshGame.phase == SnakesGamePhase.ROLLING) {
                displayedDiceValue = 0
            }
        } finally {
            isDiceRolling = false
            isDiceRollingFast = false
            activeMotionSegment = null
            activeBurstSpec = null
            activeSparkleSpec = null
            lockedShakeUid = null
            boardShakeAnim.snapTo(0f)
            latestRoom.orderedPlayers.forEach { p ->
                displayedPositions[p.uid] = latestRoom.positionOf(p.uid)
            }
            isAnimatingTurn = false
            latestOnTurnAnimFinished(roll.rollId)
        }
    }

    val openChatWithReply: (String?) -> Unit = { quote ->
        replyQuoteTarget = quote
        onToggleChatDrawer(true)
    }

    // Root container STRICTLY consumes all background taps so ZERO events ever bleed through
    // to the underlying Home/Chats FloatingPillNavDock (+) FAB!
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .testTag("snakes_game_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeCutoutTopPadding(extraTop = 8.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Zone 1: Unified Slim 48.dp Top Bar + tiny dice-stats icon opening DiceFairnessLogSheet
            val requestJoinSnakesVoice: () -> Unit = {
                val hasMic = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (hasMic) startJoinVoice()
                else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
            val snakesOverflowActions = remember(isRoomHost) {
                if (isRoomHost) {
                    listOf(
                        GameOverflowAction(
                            id = "manage_players",
                            label = "Manage Players (Host)",
                            icon = Icons.Rounded.Groups,
                            onClick = {
                                dismissAllLocalSheets()
                                onToggleChatDrawer(false)
                                showHostPlayersDialog = true
                            }
                        )
                    )
                } else {
                    emptyList()
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GameTopBar(
                    titleLabel = when {
                        isLocalPassAndPlay -> "SNAKES · LOCAL ${orderedPlayers.size}P"
                        uiState.isSoloMode -> "SNAKES · SOLO"
                        else -> "SNAKES · ${orderedPlayers.size}P"
                    },
                    voiceChannelId = snakesVoiceChannelId,
                    voicePlayers = voicePlayers,
                    isSoloMode = uiState.isSoloMode,
                    roomDjState = roomDjState,
                    djPalette = djPalette,
                    soundEnabled = soundEnabled,
                    hapticsEnabled = hapticsEnabled,
                    unreadChatCount = uiState.unreadChatCount,
                    isAnyoneTypingInChat = chatPresence.isAnyoneTyping,
                    inChatCount = chatPresence.inChatCount,
                    onBack = {
                        if (isFinished) handleLeaveConfirmed() else showLeaveDialog = true
                    },
                    onJoinVoice = requestJoinSnakesVoice,
                    onOpenVoiceSheet = {
                        dismissAllLocalSheets()
                        onToggleChatDrawer(false)
                        showVoiceControlSheet = true
                    },
                    onOpenRoomDj = {
                        dismissAllLocalSheets()
                        onToggleChatDrawer(false)
                        showRoomDjSheet = true
                    },
                    onOpenChat = {
                        dismissAllLocalSheets()
                        openChatWithReply(null)
                    },
                    onOpenTheme = {
                        dismissAllLocalSheets()
                        onToggleChatDrawer(false)
                        showThemeMenu = true
                    },
                    onToggleSound = { FeedbackManager.setSoundEnabled(!soundEnabled) },
                    onToggleHaptics = { FeedbackManager.setHapticsEnabled(!hapticsEnabled) },
                    extraOverflowActions = snakesOverflowActions,
                    onLeaveMatch = {
                        if (isFinished) handleLeaveConfirmed() else showLeaveDialog = true
                    },
                    applyCutoutPadding = false,
                    modifier = Modifier.weight(1f)
                )
                com.example.ludo.LudoTopBarDiceStatsButton(
                    onClick = {
                        dismissAllLocalSheets()
                        onToggleChatDrawer(false)
                        showDiceFairnessSheet = true
                    }
                )
            }

            // Floating opt-in Agora video bubbles overlay (renders nothing when nobody has camera ON)
            com.example.video.GameVideoBubblesOverlay(
                gameKey = "snakes",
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

            // Single-sheet modal hygiene: only one sheet active at a time
            if (showRoomDjSheet) {
                RoomDjSheet(
                    djUsername = myPlayer?.username?.ifBlank { myPlayer.displayName } ?: "Player",
                    roomDjState = if (isInVoice) roomDjState else null,
                    palette = djPalette,
                    onDismiss = { showRoomDjSheet = false }
                )
            } else if (showVoiceControlSheet && snakesVoiceChannelId != null) {
                GameVoiceControlSheet(
                    channelId = snakesVoiceChannelId,
                    players = voicePlayers,
                    isRoomHost = isRoomHost,
                    onDismiss = { showVoiceControlSheet = false },
                    onRemovePlayer = if (isRoomHost) {
                        { vp ->
                            showVoiceControlSheet = false
                            pendingRemovePlayer = room.players[vp.uid]
                        }
                    } else null
                )
            } else {
                selectedPlayerForAction?.let { target ->
                    GamePlayerActionSheet(
                        player = target,
                        channelId = snakesVoiceChannelId,
                        isInVoice = isInVoice,
                        isRoomHost = isRoomHost,
                        onJoinVoice = if (!uiState.isSoloMode) requestJoinSnakesVoice else null,
                        onRemovePlayer = if (isRoomHost && !target.isSelf && !target.isBot) {
                            { vp -> pendingRemovePlayer = room.players[vp.uid] }
                        } else null,
                        onDismiss = { selectedPlayerForAction = null }
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // 2. Slim Synced Status Ticker (28.dp)
            SnakesStatusTicker(
                statusText = displayedTickerText,
                eventType = displayedEventType,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )

            // 3. Compact Opponents Strip — 1 row for 2-4P, 2 neat compact rows for 5-6P
            if (opponents.isNotEmpty()) {
                val isCrowded = opponents.size > 3
                val podHeight = if (isCrowded) 42.dp else 48.dp
                val opponentRows = remember(opponents, isCrowded) {
                    if (isCrowded) opponents.chunked(3) else listOf(opponents)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    opponentRows.forEach { rowOpps ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            rowOpps.forEach { opp ->
                                val oppTurn = !isFinished && !opp.isLeft && game.turnUid == opp.uid
                                val oppVoicePlayer = voicePlayers.firstOrNull { it.uid == opp.uid }
                                val canTapOpp = !uiState.isSoloMode && !opp.isLeft && !opp.isBot && oppVoicePlayer != null
                                SnakesPlayerHudPod(
                                    player = opp,
                                    position = displayedPositions[opp.uid] ?: room.positionOf(opp.uid),
                                    isTurn = oppTurn,
                                    timerFraction = if (oppTurn && !isAnimatingTurn) turnRemainingFraction else 0f,
                                    isInVoice = isInVoice && !opp.isLeft,
                                    speechPopup = activeSpeechByUid[opp.uid],
                                    startBadgeShakePx = if (lockedShakeUid == opp.uid) lockedShakeAnim.value else 0f,
                                    podHeight = podHeight,
                                    isTypingInChat = chatPresence.isMemberTyping(opp.uid),
                                    isInChat = chatPresence.isMemberInChat(opp.uid),
                                    momentumPercent = game.momentum[opp.uid] ?: 0,
                                    hasReadyCard = !game.readyCard[opp.uid].isNullOrBlank(),
                                    targetSquare = meta.gameMode.targetSquare,
                                    isDynamicArena = isDynamicArena,
                                    onTapPlayer = if (canTapOpp) {
                                        {
                                            FeedbackManager.playUiTap()
                                            dismissAllLocalSheets()
                                            onToggleChatDrawer(false)
                                            selectedPlayerForAction = oppVoicePlayer
                                        }
                                    } else {
                                        null
                                    },
                                    onTapSpeechPill = { popup ->
                                        FeedbackManager.playUiTap()
                                        dismissAllLocalSheets()
                                        openChatWithReply("${popup.senderName}: ${popup.text.take(40)}")
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // 4. MAXIMIZED Ludo-King-Scale 10×10 Board (nearly edge-to-edge, zero wasted bottom bar!)
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 3.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                val boardDim = minOf(maxWidth, maxHeight)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = effectiveTheme.swatchPrimary,
                    shadowElevation = 10.dp,
                    border = BorderStroke(
                        width = if (effectiveTheme == SnakesBoardTheme.CLASSIC_MINT) 2.dp else 1.6.dp,
                        color = if (effectiveTheme == SnakesBoardTheme.CLASSIC_MINT) {
                            Color(0xFF1A2126)
                        } else {
                            effectiveTheme.swatchAccent.copy(alpha = 0.65f)
                        }
                    ),
                    modifier = Modifier
                        .size(boardDim)
                        .aspectRatio(1f)
                        .graphicsLayer {
                            translationX = boardShakeAnim.value
                        }
                        .onSizeChanged { sz ->
                            val dim = minOf(sz.width, sz.height)
                            if (dim > 0 && dim != boardSizePx) {
                                boardSizePx = dim
                            }
                        }
                        .testTag("snakes_board_canvas")
                ) {
                    val boardBitmap = remember(boardSizePx, effectiveTheme, meta.gameMode) {
                        if (boardSizePx > 0) SnakesBoardCache.getOrRender(boardSizePx, effectiveTheme, meta.gameMode) else null
                    }
                    // Static Board RenderNode — isolated from dynamic pawn/sparkle frames
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {}
                    ) {
                        if (boardBitmap != null) {
                            drawImage(
                                image = boardBitmap,
                                dstOffset = IntOffset.Zero,
                                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                                filterQuality = FilterQuality.High
                            )
                        }
                    }
                    val localHaloPulseState: State<Float> = if (!reducedMotion) {
                        val pulseTransition = rememberInfiniteTransition(label = "snakes_local_token_halo")
                        pulseTransition.animateFloat(
                            initialValue = 0f,
                            targetValue = 1f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(1_250, easing = FastOutSlowInEasing),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "snakes_local_token_halo_t"
                        )
                    } else {
                        remember { mutableFloatStateOf(0.5f) }
                    }
                    // Dynamic Gameplay Overlay Canvas (all Animatable/infinite reads happen strictly inside DrawScope!)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val bSize = size.minDimension
                        val cell = bSize / meta.gameMode.gridSize.toFloat()
                        val localHaloPulse = localHaloPulseState.value
                        val movingUid = activeMotionSegment?.uid

                        // Dynamic Arena special event tiles (`SPRINT_3`, `FREE_SHIELD`, `EXTRA_ROLL`, `WILDCARD`)
                        if (isDynamicArena) {
                            val activeSpecials = game.specialTiles.ifEmpty { meta.specialTiles }
                            if (activeSpecials.isNotEmpty()) {
                                drawSnakesSpecialTileBadges(
                                    specialTiles = activeSpecials,
                                    boardSizePx = bSize,
                                    gridSize = meta.gameMode.gridSize,
                                    pulse = localHaloPulse
                                )
                            }
                        }

                        // Golden ladder glow ring OR crimson snake bite pulse
                        activeBurstSpec?.let { burst ->
                            val burstT = burstAnim.value.coerceIn(0f, 1f)
                            val center = SnakesBoardGeometry.squareCenterPx(burst.square, bSize, meta.gameMode.gridSize)
                            val ringColor = if (burst.isLadder) Color(0xFFFFD166) else Color(0xFFE63946)
                            val radius = cell * (0.34f + burstT * 0.42f)
                            val alpha = (1f - burstT * 0.75f).coerceIn(0.15f, 0.9f)
                            drawCircle(
                                color = ringColor.copy(alpha = alpha * 0.25f),
                                radius = radius,
                                center = center
                            )
                            drawCircle(
                                color = ringColor.copy(alpha = alpha),
                                radius = radius,
                                center = center,
                                style = Stroke(width = (cell * 0.08f).coerceAtLeast(2.5f))
                            )
                        }

                        // Rising golden sparkle dots during ladder climb
                        activeSparkleSpec?.let { trail ->
                            val trailT = sparkleAnim.value.coerceIn(0f, 1f)
                            for (i in 0 until 6) {
                                val t = (trailT - i * 0.065f).coerceIn(0f, 1f)
                                if (t > 0.02f) {
                                    val pt = SnakesBoardGeometry.evaluateLadderPoint(
                                        startSq = trail.startSq,
                                        endSq = trail.endSq,
                                        t = t,
                                        boardSizePx = bSize,
                                        theme = effectiveTheme
                                    )
                                    val jitterX = sin((i * 1.9 + trailT * 12.0)).toFloat() * cell * 0.16f
                                    val sparkAlpha = ((1f - i * 0.15f) * (1f - trailT * 0.3f)).coerceIn(0.15f, 0.95f)
                                    drawCircle(
                                        color = Color(0xFFFFE588).copy(alpha = sparkAlpha),
                                        radius = (cell * (0.09f - i * 0.01f)).coerceAtLeast(2f),
                                        center = Offset(pt.x + jitterX, pt.y)
                                    )
                                }
                            }
                        }

                        // Group stationary on-board pawns (`pos in 1..meta.gameMode.targetSquare`) by square; removed (LEFT) players vanish completely
                        val stationaryBySquare = linkedMapOf<Int, MutableList<SnakesPlayer>>()
                        orderedPlayers.forEach { p ->
                            if (p.isLeft) return@forEach
                            if (movingUid == p.uid) return@forEach
                            val pos = displayedPositions[p.uid] ?: room.positionOf(p.uid)
                            if (pos in 1..meta.gameMode.targetSquare) {
                                stationaryBySquare.getOrPut(pos) { mutableListOf() }.add(p)
                            }
                        }

                        // Subtle active-turn floor halo beneath stationary active player
                        orderedPlayers.forEach { p ->
                            if (!p.isLeft && !isFinished && game.turnUid == p.uid && movingUid != p.uid) {
                                val pos = displayedPositions[p.uid] ?: room.positionOf(p.uid)
                                if (pos in 1..meta.gameMode.targetSquare) {
                                    val center = SnakesBoardGeometry.squareCenterPx(pos, bSize, meta.gameMode.gridSize)
                                    drawCircle(
                                        color = p.seatEnum.accentColor.copy(alpha = 0.30f),
                                        radius = cell * 0.44f,
                                        center = center
                                    )
                                }
                            }
                        }

                        // Render stationary 3D sculpted pawns in multi-seat clusters (up to 6P) with pulsing local-player halo
                        stationaryBySquare.forEach { (sq, group) ->
                            val baseCenter = SnakesBoardGeometry.squareCenterPx(sq, bSize, meta.gameMode.gridSize)
                            val count = group.size
                            val positioned = group.mapIndexed { idx, player ->
                                val (slotOffset, slotScale) = SnakesBoardGeometry.pawnSlotLayout(idx, count, cell)
                                Triple(player, baseCenter + slotOffset, slotScale)
                            }.sortedBy { it.second.y }

                            positioned.forEach { (player, centerPt, slotScale) ->
                                if (player.uid == currentUserId && !isFinished) {
                                    val haloRadius = cell * (0.31f + 0.08f * localHaloPulse) * slotScale.coerceAtLeast(0.7f)
                                    val haloAlpha = 0.55f - 0.25f * localHaloPulse
                                    drawCircle(
                                        color = Color.White.copy(alpha = haloAlpha * 0.32f),
                                        radius = haloRadius,
                                        center = Offset(centerPt.x, centerPt.y + cell * 0.06f)
                                    )
                                    drawCircle(
                                        color = Color.White.copy(alpha = haloAlpha),
                                        radius = haloRadius,
                                        center = Offset(centerPt.x, centerPt.y + cell * 0.06f),
                                        style = Stroke(width = (cell * 0.055f).coerceAtLeast(1.8f))
                                    )
                                }
                                drawSculptedSnakesPawn(
                                    seat = player.seatEnum,
                                    center = centerPt,
                                    cellSizePx = cell,
                                    liftPx = 0f,
                                    scaleX = slotScale,
                                    scaleY = slotScale,
                                    wobbleDeg = 0f,
                                    showSharedHalo = count >= 2
                                )
                            }
                        }

                        // Render actively hopping / climbing / sliding pawn strictly in DrawScope
                        activeMotionSegment?.let { seg ->
                            val player = room.players[seg.uid]
                            if (player != null && !player.isLeft) {
                                val t = motionAnim.value.coerceIn(0f, 1f)
                                when (seg) {
                                    is SnakesMotionSegment.WalkHop -> {
                                        val x = seg.startPt.x + (seg.endPt.x - seg.startPt.x) * t
                                        val y = seg.startPt.y + (seg.endPt.y - seg.startPt.y) * t
                                        val arc = sin(t * PI).toFloat().coerceIn(0f, 1f)
                                        val lift = arc * seg.liftPeakPx
                                        val baseScale = seg.startScale + (seg.endScale - seg.startScale) * t
                                        val bounceScale = 1f + 0.22f * arc
                                        val (stretchX, stretchY) = if (t > 0.85f) {
                                            val u = (t - 0.85f) / 0.15f
                                            (1f + 0.035f * (1f - u)) to (1f - 0.035f * (1f - u))
                                        } else {
                                            1f to 1f
                                        }
                                        drawSculptedSnakesPawn(
                                            seat = player.seatEnum,
                                            center = Offset(x, y),
                                            cellSizePx = cell,
                                            liftPx = lift,
                                            scaleX = baseScale * bounceScale * stretchX,
                                            scaleY = baseScale * bounceScale * stretchY,
                                            wobbleDeg = 0f,
                                            showSharedHalo = seg.showSharedHaloAtEnd && t > 0.72f
                                        )
                                    }

                                    is SnakesMotionSegment.LadderBaseWait -> {
                                        drawSculptedSnakesPawn(
                                            seat = player.seatEnum,
                                            center = seg.center,
                                            cellSizePx = cell,
                                            liftPx = t * seg.liftPeakPx,
                                            scaleX = 1f + t * 0.06f,
                                            scaleY = 1f + t * 0.06f,
                                            wobbleDeg = 0f,
                                            showSharedHalo = false
                                        )
                                    }

                                    is SnakesMotionSegment.LadderClimb -> {
                                        val pt = SnakesBoardGeometry.evaluateLadderPoint(
                                            startSq = seg.startSq,
                                            endSq = seg.endSq,
                                            t = t,
                                            boardSizePx = bSize,
                                            theme = effectiveTheme
                                        )
                                        val slotBlend = ((t - 0.70f) / 0.30f).coerceIn(0f, 1f)
                                        val x = pt.x + seg.finalOffsetFromCenter.x * slotBlend
                                        val y = pt.y + seg.finalOffsetFromCenter.y * slotBlend
                                        val bob = kotlin.math.abs(sin(t * PI * 4.0)).toFloat() * seg.bobAmpPx * (1f - slotBlend * 0.8f)
                                        val curScale = 1.02f * (1f - slotBlend) + seg.finalScale * slotBlend
                                        drawSculptedSnakesPawn(
                                            seat = player.seatEnum,
                                            center = Offset(x, y),
                                            cellSizePx = cell,
                                            liftPx = bob + seg.liftBasePx * (1f - slotBlend),
                                            scaleX = curScale,
                                            scaleY = curScale,
                                            wobbleDeg = 0f,
                                            showSharedHalo = seg.showSharedHaloAtEnd && slotBlend > 0.5f
                                        )
                                    }

                                    is SnakesMotionSegment.SnakeSlide -> {
                                        val pt = SnakesBoardGeometry.evaluateSnakePoint(
                                            headSq = seg.headSq,
                                            tailSq = seg.tailSq,
                                            t = t,
                                            boardSizePx = bSize,
                                            theme = effectiveTheme
                                        )
                                        val normal = SnakesBoardGeometry.evaluateSnakeNormal(
                                            headSq = seg.headSq,
                                            tailSq = seg.tailSq,
                                            t = t,
                                            boardSizePx = bSize,
                                            theme = effectiveTheme
                                        )
                                        val slotBlend = ((t - 0.72f) / 0.28f).coerceIn(0f, 1f)
                                        val envelope = sin(t * PI).toFloat()
                                        val sway = sin(t * PI * 5.0).toFloat() * seg.swayAmpPx * envelope
                                        val x = pt.x + normal.x * sway + seg.finalOffsetFromCenter.x * slotBlend
                                        val y = pt.y + normal.y * sway + seg.finalOffsetFromCenter.y * slotBlend
                                        val curScale = 0.99f * (1f - slotBlend) + seg.finalScale * slotBlend
                                        drawSculptedSnakesPawn(
                                            seat = player.seatEnum,
                                            center = Offset(x, y),
                                            cellSizePx = cell,
                                            liftPx = seg.liftBasePx * (1f - slotBlend),
                                            scaleX = curScale,
                                            scaleY = curScale,
                                            wobbleDeg = sin(t * PI * 5.0).toFloat() * 14f * envelope,
                                            showSharedHalo = seg.showSharedHaloAtEnd && slotBlend > 0.5f
                                        )
                                    }

                                    is SnakesMotionSegment.ArrivalPop -> {
                                        val wave = sin(t * PI).toFloat()
                                        drawSculptedSnakesPawn(
                                            seat = player.seatEnum,
                                            center = seg.center,
                                            cellSizePx = cell,
                                            liftPx = 0f,
                                            scaleX = seg.finalScale * (1f + 0.035f * wave),
                                            scaleY = seg.finalScale * (1f - 0.035f * wave),
                                            wobbleDeg = 0f,
                                            showSharedHalo = seg.showSharedHalo
                                        )
                                    }

                                    is SnakesMotionSegment.ReturnGlide -> {
                                        val curScale = seg.startScale + (seg.endScale - seg.startScale) * t
                                        val wobble = if (seg.wobbleCycles > 0.0) {
                                            sin(t * PI * seg.wobbleCycles).toFloat() * 14f
                                        } else {
                                            0f
                                        }
                                        drawSculptedSnakesPawn(
                                            seat = player.seatEnum,
                                            center = Offset(
                                                seg.startPt.x + (seg.endPt.x - seg.startPt.x) * t,
                                                seg.startPt.y + (seg.endPt.y - seg.startPt.y) * t
                                            ),
                                            cellSizePx = cell,
                                            liftPx = sin(t * PI).toFloat() * seg.liftPeakPx,
                                            scaleX = curScale,
                                            scaleY = curScale,
                                            wobbleDeg = wobble,
                                            showSharedHalo = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Optional compact floating Quick Reaction / Soundboard tray (only when toggled open)
            var showSnakesSoundboard by remember { mutableStateOf(false) }
            var lastSnakesStingMs by remember { mutableLongStateOf(0L) }
            AnimatedVisibility(
                visible = showQuickReactionTray,
                enter = expandVertically(tween(160)) + fadeIn(tween(140)),
                exit = shrinkVertically(tween(150)) + fadeOut(tween(120))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colors.surface,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (showSnakesSoundboard) {
                                colors.accentGold.copy(alpha = 0.65f)
                            } else {
                                colors.hairline.copy(alpha = 0.65f)
                            }
                        ),
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    ) {
                        if (showSnakesSoundboard) {
                            LazyRow(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                items(
                                    items = LudoSoundboardSting.entries,
                                    key = { it.key },
                                    contentType = { "snakes_sound_sting" }
                                ) { sting ->
                                    Surface(
                                        onClick = {
                                            val now = SystemClock.elapsedRealtime()
                                            if (now - lastSnakesStingMs >= 1_200L) {
                                                lastSnakesStingMs = now
                                                val senderName = myPlayer?.bestName ?: "You"
                                                FeedbackManager.playSoundboardSting(sting.key) {
                                                    activeSpeechByUid[currentUserId] = ActiveSpeechPopup(
                                                        senderName = senderName,
                                                        text = "${sting.emoji} ${sting.label}",
                                                        timestamp = System.currentTimeMillis(),
                                                        durationMs = (sting.durationMs + 450L).coerceIn(1_800L, 3_600L),
                                                        isSoundSting = true
                                                    )
                                                }
                                                onSendReaction("sfx:${sting.key}")
                                                showQuickReactionTray = false
                                            }
                                        },
                                        shape = RoundedCornerShape(16.dp),
                                        color = colors.accentGold.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, colors.accentGold.copy(alpha = 0.55f)),
                                        modifier = Modifier
                                            .height(30.dp)
                                            .testTag("snakes_soundboard_${sting.key}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(text = sting.emoji, fontSize = 14.sp)
                                            Text(
                                                text = sting.label,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 11.sp
                                                ),
                                                color = colors.textPrimary,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            val gameEmojis by com.example.data.ReactionPreferences.gameEmojis.collectAsStateWithLifecycle()
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                gameEmojis.forEach { emoji ->
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                FeedbackManager.playEmojiPop()
                                                activeSpeechByUid[currentUserId] = ActiveSpeechPopup(
                                                    senderName = myPlayer?.bestName ?: "You",
                                                    text = emoji,
                                                    timestamp = System.currentTimeMillis(),
                                                    durationMs = 4_200L,
                                                    isSoundSting = false
                                                )
                                                onSendReaction(emoji)
                                                showQuickReactionTray = false
                                            }
                                            .testTag("snakes_quick_emoji_$emoji"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(text = emoji, fontSize = 18.sp)
                                    }
                                }
                            }
                        }
                    }

                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            showSnakesSoundboard = !showSnakesSoundboard
                        },
                        shape = CircleShape,
                        color = if (showSnakesSoundboard) colors.accentGold.copy(alpha = 0.25f) else colors.surface,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (showSnakesSoundboard) colors.accentGold else colors.hairline.copy(alpha = 0.65f)
                        ),
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("snakes_soundboard_toggle_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(text = if (showSnakesSoundboard) "😀" else "🔊", fontSize = 15.sp)
                        }
                    }
                }
            }

            // Zone 2.5: Compact Tactical Card Action Pill / TwinDiceWell (only visible when ready or choosing twin die)
            val localUid = myPlayer?.uid ?: currentUserId
            val localPos = displayedPositions[localUid] ?: room.positionOf(localUid)
            val targetSq = meta.gameMode.targetSquare
            val localCard = com.example.ludo.SnakesTacticalCard.fromWire(game.readyCard[localUid])
            val canCardAtPos = isDynamicArena && SnakesDiceRng.canApplyCardAt(localPos, targetSq)
            val localNudgeArmed = isMyTurn &&
                !isFinished &&
                !isAnimatingTurn &&
                localCard == com.example.ludo.SnakesTacticalCard.STEP_NUDGE &&
                !game.nudgeAppliedThisTurn &&
                game.nudgeBaseDice in 1..6 &&
                canCardAtPos
            val canNudgeMinus = localNudgeArmed &&
                SnakesDiceRng.validateStepNudge(localPos, game.nudgeBaseDice, -1, targetSq) != null
            val canNudgePlus = localNudgeArmed &&
                SnakesDiceRng.validateStepNudge(localPos, game.nudgeBaseDice, 1, targetSq) != null
            val canActivateCard = when (localCard) {
                com.example.ludo.SnakesTacticalCard.TWIN_DICE -> isMyTurn && !isFinished && !isAnimatingTurn && game.pendingTwinDice.isEmpty() && canCardAtPos
                com.example.ludo.SnakesTacticalCard.SNAKE_SHIELD -> false // Auto-absorbs on snake bite!
                com.example.ludo.SnakesTacticalCard.STEP_NUDGE -> localNudgeArmed
                null -> false
            }

            if ((localCard != null && isDynamicArena) || (isMyTurn && game.pendingTwinDice.size == 2)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isMyTurn && game.pendingTwinDice.size == 2) {
                        val disabledTwin = game.pendingTwinDice.indices.filter { idx ->
                            !SnakesDiceRng.canApplyCardAt(localPos, targetSq) ||
                                (localPos + game.pendingTwinDice[idx]) >= targetSq
                        }.toSet()
                        com.example.ludo.TwinDiceWell(
                            pendingTwinDice = game.pendingTwinDice,
                            accentColor = myPlayer?.seatEnum?.accentColor ?: colors.primary,
                            disabledIndices = disabledTwin,
                            highlightOneAsSpecial = !isDynamicArena,
                            onDieTapped = { _, die -> onChooseTwinDie(die) }
                        )
                    } else if (localCard != null) {
                        val pillLabel = when (localCard) {
                            com.example.ludo.SnakesTacticalCard.TWIN_DICE -> "🎲 ${localCard.shortPill}"
                            com.example.ludo.SnakesTacticalCard.SNAKE_SHIELD -> "🛡️ ${localCard.shortPill} READY"
                            com.example.ludo.SnakesTacticalCard.STEP_NUDGE -> localCard.shortPill
                        }
                        com.example.ludo.TacticalCardActionPill(
                            cardPillLabel = pillLabel,
                            isEnabled = canActivateCard,
                            isNudgeArmed = localNudgeArmed,
                            canNudgeMinus = canNudgeMinus,
                            canNudgePlus = canNudgePlus,
                            onActivateCard = onActivateReadyCard,
                            onNudgeDelta = onApplyStepNudge
                        )
                    }
                }
            }

            // Zone 3: Slim Single-Row Bottom Action Dock (66.dp) — Local Player HUD + Quick Emoji + 3D Dice
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(66.dp)
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                val me = myPlayer ?: orderedPlayers.firstOrNull()
                if (me != null) {
                    SnakesPlayerHudPod(
                        player = me,
                        position = displayedPositions[me.uid] ?: room.positionOf(me.uid),
                        isTurn = isMyTurn && !isFinished,
                        timerFraction = if (isMyTurn && !isAnimatingTurn) turnRemainingFraction else 0f,
                        isInVoice = isInVoice,
                        speechPopup = activeSpeechByUid[me.uid],
                        startBadgeShakePx = if (lockedShakeUid == me.uid) lockedShakeAnim.value else 0f,
                        isTypingInChat = chatPresence.isMemberTyping(me.uid),
                        isInChat = chatPresence.isMemberInChat(me.uid),
                        momentumPercent = game.momentum[me.uid] ?: 0,
                        hasReadyCard = !game.readyCard[me.uid].isNullOrBlank(),
                        targetSquare = meta.gameMode.targetSquare,
                        isDynamicArena = isDynamicArena,
                        onTapSpeechPill = { popup ->
                            FeedbackManager.playUiTap()
                            dismissAllLocalSheets()
                            openChatWithReply("${popup.senderName}: ${popup.text.take(40)}")
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                Surface(
                    onClick = {
                        FeedbackManager.playUiTap()
                        showQuickReactionTray = !showQuickReactionTray
                    },
                    shape = CircleShape,
                    color = if (showQuickReactionTray) colors.primary.copy(alpha = 0.22f) else colors.surface,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (showQuickReactionTray) colors.primary else colors.hairline.copy(alpha = 0.65f)
                    ),
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("snakes_quick_emoji_trigger")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEmotions,
                            contentDescription = "Quick emojis and soundboard",
                            tint = if (showQuickReactionTray) colors.primary else colors.textPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                // Unclipped Dice slot hosting true 3D projected Canvas cube (mathematically impossible to clip!)
                val canTapDice = isMyTurn && !isAnimatingTurn && !uiState.isSubmittingRoll &&
                    !uiState.isLocalRollPending && !isFinished && !isDiceRolling && game.pendingTwinDice.isEmpty()
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .graphicsLayer { clip = false },
                    contentAlignment = Alignment.Center
                ) {
                    Snakes3DDiceButton(
                        value = displayedDiceValue,
                        canRoll = canTapDice,
                        isRolling = isDiceRolling,
                        hasRolled = game.phase != SnakesGamePhase.ROLLING && !isDiceRolling && game.lastRoll?.rollId == lastAnimatedRollId,
                        tumbleDurationMs = if (isDiceRollingFast) 210 else 380,
                        accentColor = myPlayer?.seatEnum?.accentColor ?: colors.primary,
                        highlightOneAsSpecial = !isDynamicArena,
                        onClick = {
                            if (canTapDice) {
                                startOptimisticSnakesDiceSpin()
                                onRollDice()
                            } else if (!isFinished && !isAnimatingTurn && !isDiceRolling) {
                                FeedbackManager.playInvalidAction()
                            }
                        }
                    )
                }
            }
        }

        // Non-blocking 1.3s drama pill overlay (fade + scale, zero board tap interception)
        val dramaTextNow = activeDramaBanner
        AnimatedVisibility(
            visible = !dramaTextNow.isNullOrBlank(),
            enter = if (reducedMotion) androidx.compose.animation.EnterTransition.None else fadeIn(tween(150)) + scaleIn(initialScale = 0.86f, animationSpec = spring(dampingRatio = 0.72f, stiffness = 580f)),
            exit = if (reducedMotion) androidx.compose.animation.ExitTransition.None else fadeOut(tween(180)) + scaleOut(targetScale = 0.90f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .safeCutoutTopPadding(extraTop = 64.dp)
        ) {
            if (!dramaTextNow.isNullOrBlank()) {
                val isRed = dramaTextNow.contains("BUMP", ignoreCase = true) ||
                    dramaTextNow.contains("BLOCKED", ignoreCase = true) ||
                    dramaTextNow.contains("EXACT", ignoreCase = true) ||
                    dramaTextNow.contains("DOUBLE 6", ignoreCase = true)
                com.example.ludo.ArenaDramaPill(
                    text = dramaTextNow,
                    isAccentRed = isRed
                )
            }
        }

        // 1.1s Wildcard Spin wheel overlay cycling outcomes cleanly into the landed badge
        val showWildcard = uiState.isWildcardSpinning || uiState.activeWildcardOutcome != null
        AnimatedVisibility(
            visible = showWildcard,
            enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.84f),
            exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.88f),
            modifier = Modifier.align(Alignment.Center)
        ) {
            var spinIdx by remember { mutableIntStateOf(0) }
            val wildcardEntries = com.example.ludo.SnakesWildcardOutcome.entries
            LaunchedEffect(uiState.isWildcardSpinning) {
                if (uiState.isWildcardSpinning) {
                    while (true) {
                        delay(110L)
                        spinIdx = (spinIdx + 1) % wildcardEntries.size
                    }
                }
            }
            val displayOutcome = if (uiState.isWildcardSpinning) {
                wildcardEntries[spinIdx]
            } else {
                uiState.activeWildcardOutcome ?: wildcardEntries.first()
            }
            val tokens = com.example.ui.theme.nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = tokens.surfaceCard,
                border = BorderStroke(1.6.dp, if (uiState.isWildcardSpinning) tokens.hairlineStrong else tokens.nothingRed),
                shadowElevation = 12.dp,
                modifier = Modifier.testTag("snakes_wildcard_wheel")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (uiState.isWildcardSpinning) "WILDCARD SPINNING…" else "WILDCARD LANDED",
                        style = androidx.compose.ui.text.TextStyle(
                            fontFamily = GeistMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp,
                            color = if (uiState.isWildcardSpinning) tokens.inkSecondary else tokens.nothingRedText
                        )
                    )
                    Text(
                        text = displayOutcome.shortBanner,
                        style = androidx.compose.ui.text.TextStyle(
                            fontFamily = GeistMonoFontFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.5.sp,
                            color = tokens.inkPrimary,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }
            }
        }

        // Victory Podium Overlay
        if (isFinished && !isAnimatingTurn && showVictoryConfetti) {
            SnakesVictoryPodiumOverlay(
                room = room,
                currentUserId = currentUserId,
                onRematch = onRematch,
                onBackToLobby = handleLeaveConfirmed
            )
        }

        // Lively non-blocking 3-wave Victory Confetti Cannon drawn over podium
        if (isFinished && !isAnimatingTurn && showVictoryConfetti) {
            val snakesCelebrateBig = game.winnerUid == currentUserId || meta.isLocalPassAndPlay
            com.example.games.VictoryConfettiCannon(
                triggerKey = "snakes_${meta.roomCode}_${game.turnNumber}_${game.winnerUid}",
                style = com.example.games.ConfettiStyle.SNAKES,
                isBigWin = snakesCelebrateBig,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Modern Compact Floating Room Chat Sheet with live Typing & In Chat presence
        if (uiState.isChatOpen) {
            val modernMessages = remember(room.chatMessages, room.players) {
                room.chatMessages.map { m ->
                    val sender = room.players[m.senderUid]
                    val accentHex = when (sender?.seatEnum) {
                        SnakesSeat.RUBY -> "#E06D44"
                        SnakesSeat.SAPPHIRE -> "#2E9BF0"
                        SnakesSeat.AMBER -> "#EAB308"
                        SnakesSeat.EMERALD -> "#22C55E"
                        SnakesSeat.AMETHYST -> "#9333EA"
                        SnakesSeat.TANGERINE -> "#F97316"
                        else -> "#34D399"
                    }
                    val isRemoteUrl = m.isSticker && (m.text.startsWith("http://") || m.text.startsWith("https://"))
                    ModernRoomChatMessage(
                        id = m.id,
                        senderUid = m.senderUid,
                        senderName = m.senderName.ifBlank { sender?.bestName ?: "Player" },
                        text = if (m.isSticker) "" else m.text,
                        stickerId = if (m.isSticker && !isRemoteUrl) m.text.removePrefix("sticker://") else "",
                        mediaUrl = if (isRemoteUrl) m.text else "",
                        timestampMs = m.timestamp,
                        isSystem = false,
                        accentColorHex = accentHex,
                        photoUrl = sender?.photoUrl.orEmpty()
                    )
                }
            }
            ModernRoomChatSheet(
                messages = modernMessages,
                currentUserId = currentUserId,
                quickTaunts = listOf("Snake bite! 🐍", "Ladder luck! 🪜", "Roll a 6!", "So close!", "GG!"),
                presenceSnapshot = chatPresence,
                playerCount = room.players.size,
                onDraftChanged = { chatPresenceManager?.onDraftChanged(it) },
                onClearTyping = { chatPresenceManager?.clearTyping() },
                onSetInChat = { chatPresenceManager?.setInChat(it) },
                replyTargetSnippet = replyQuoteTarget,
                onCancelReply = { replyQuoteTarget = null },
                onMessageTapForReply = { tapped ->
                    if (tapped.text.isNotBlank()) {
                        replyQuoteTarget = "${tapped.senderName}: ${tapped.text.take(40)}"
                    }
                },
                onSendMessage = { txt ->
                    val payload = if (!replyQuoteTarget.isNullOrBlank()) {
                        "↩️ $replyQuoteTarget\n$txt"
                    } else {
                        txt
                    }
                    replyQuoteTarget = null
                    onSendChatMessage(payload, false)
                },
                onSendGif = { media ->
                    replyQuoteTarget = null
                    onSendChatMessage(media, true)
                },
                gifUploadChatId = "snakes_chat",
                onDismiss = {
                    replyQuoteTarget = null
                    onToggleChatDrawer(false)
                },
                sheetTestTag = "snakes_chat_sheet"
            )
        }

        // Leave Confirmation Dialog
        if (showLeaveDialog) {
            AlertDialog(
                onDismissRequest = { showLeaveDialog = false },
                title = { Text("Leave Match?") },
                text = {
                    Text(
                        when {
                            isLocalPassAndPlay -> "Exit your local Pass & Play Snakes & Ladders game?"
                            uiState.isSoloMode -> "Exit your solo Snakes & Ladders game vs Viper Bot?"
                            else -> "Leave room #${meta.roomCode}? You can start or join a new match anytime."
                        }
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        showLeaveDialog = false
                        handleLeaveConfirmed()
                    }) {
                        Text("Leave", color = colors.danger, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showLeaveDialog = false }) {
                        Text("Stay")
                    }
                }
            )
        }

        // Room Host: Manage Players Dialog
        if (isRoomHost && showHostPlayersDialog) {
            AlertDialog(
                onDismissRequest = { showHostPlayersDialog = false },
                title = {
                    Text(
                        text = "Room Players (${orderedPlayers.count { !it.isLeft }}/${orderedPlayers.size})",
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        orderedPlayers.forEach { p ->
                            val isSelf = p.uid == currentUserId
                            val statusLabel = when {
                                p.isLeft -> "Left"
                                isSelf -> "Host · You"
                                !p.isOnline && !p.isBot -> "Offline · AI"
                                else -> "Online"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.surfaceElevated)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(if (p.isLeft) colors.textSecondary.copy(alpha = 0.4f) else p.seatEnum.accentColor)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = p.handle,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (p.isLeft) colors.textSecondary else colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = statusLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when {
                                            p.isLeft -> colors.textSecondary
                                            !p.isOnline && !p.isBot -> colors.accentGold
                                            else -> colors.secondary
                                        }
                                    )
                                }
                                if (!isSelf && !p.isLeft && !p.isBot) {
                                    TextButton(
                                        onClick = {
                                            showHostPlayersDialog = false
                                            pendingRemovePlayer = p
                                        },
                                        modifier = Modifier.testTag("snakes_dialog_remove_${p.seat}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PersonRemove,
                                            contentDescription = "Remove ${p.handle}",
                                            tint = colors.danger,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Remove",
                                            color = colors.danger,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showHostPlayersDialog = false }) {
                        Text("Close")
                    }
                }
            )
        }

        // Room Host: Confirm Remove Player Dialog
        pendingRemovePlayer?.let { target ->
            AlertDialog(
                onDismissRequest = { pendingRemovePlayer = null },
                title = {
                    Text(
                        text = "Remove ${target.handle} from this match?",
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text("Their pawn will disappear immediately, AI will not play for them, and they cannot rejoin this match.")
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val uid = target.uid
                            pendingRemovePlayer = null
                            onRemovePlayer(uid)
                        },
                        modifier = Modifier.testTag("snakes_confirm_remove_player")
                    ) {
                        Text("Remove", color = colors.danger, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingRemovePlayer = null }) {
                        Text("Cancel")
                    }
                }
            )
        }

        if (showDiceFairnessSheet) {
            val fairnessPlayers = remember(orderedPlayers) {
                orderedPlayers.map { p ->
                    com.example.games.DiceFairnessPlayerItem(
                        uid = p.uid,
                        name = p.bestName,
                        accentColor = p.seatEnum.accentColor
                    )
                }
            }
            com.example.games.DiceFairnessLogSheet(
                gameLabel = "SNAKES",
                ruleset = meta.ruleset,
                rollHistory = game.rollHistory,
                players = fairnessPlayers,
                cutsMade = game.bumpsMade.values.sum(),
                snakesBlocked = game.snakesBlocked.values.sum(),
                powersUsed = game.powersUsed.values.sum(),
                isSnakes = true,
                onDismiss = { showDiceFairnessSheet = false }
            )
        }

        // Board Theme Picker Dialog (triggered from GameTopBar overflow menu)
        if (showThemeMenu) {
            AlertDialog(
                onDismissRequest = { showThemeMenu = false },
                title = { Text("Snakes Board Theme", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SnakesBoardTheme.entries.forEach { theme ->
                            val selected = theme == effectiveTheme
                            Surface(
                                onClick = {
                                    showThemeMenu = false
                                    SnakesBoardThemePrefs.selectTheme(context, theme)
                                    onSelectTheme(theme)
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) colors.primary.copy(alpha = 0.16f) else colors.surfaceElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) colors.primary else colors.hairline.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(theme.swatchPrimary)
                                            .border(2.dp, theme.swatchAccent, CircleShape)
                                    )
                                    Text(
                                        text = theme.label,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = colors.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (selected) {
                                        Text(
                                            text = "Active",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = colors.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showThemeMenu = false }) {
                        Text("Close")
                    }
                }
            )
        }
    }
}

private fun DrawScope.drawSculptedSnakesPawn(
    seat: SnakesSeat,
    center: Offset,
    cellSizePx: Float,
    liftPx: Float,
    scaleX: Float = 1f,
    scaleY: Float = 1f,
    wobbleDeg: Float = 0f,
    showSharedHalo: Boolean = false
) {
    // Supersampled seat-matched 2.5D sculpted royal pawn with sub-pixel smooth transform & shared-tile halo
    val sprite = SnakesPawnSpriteCache.getSprite(seat)
    val baseW = cellSizePx * 0.96f
    val baseH = cellSizePx * 1.22f
    val avgScale = ((scaleX + scaleY) * 0.5f).coerceIn(0.55f, 1.35f)

    // Soft radial ambient glow + crisp seat-accented halo ring when 2+ pawns share a square
    if (showSharedHalo) {
        val haloCenter = Offset(center.x, center.y + cellSizePx * 0.10f)
        val haloRx = cellSizePx * 0.36f * avgScale
        val haloRy = cellSizePx * 0.18f * avgScale
        val glowR = haloRx * 1.48f
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.00f to seat.accentColor.copy(alpha = 0.44f),
                    0.48f to seat.accentColor.copy(alpha = 0.20f),
                    1.00f to Color.Transparent
                ),
                center = haloCenter,
                radius = glowR
            ),
            radius = glowR,
            center = haloCenter
        )
        drawOval(
            color = Color(0x99120D0A),
            topLeft = Offset(haloCenter.x - haloRx * 1.08f, haloCenter.y - haloRy * 1.08f),
            size = Size(haloRx * 2.16f, haloRy * 2.16f),
            style = Stroke(width = (cellSizePx * 0.055f).coerceAtLeast(1.8f))
        )
        drawOval(
            color = seat.accentColor.copy(alpha = 0.96f),
            topLeft = Offset(haloCenter.x - haloRx, haloCenter.y - haloRy),
            size = Size(haloRx * 2f, haloRy * 2f),
            style = Stroke(width = (cellSizePx * 0.046f).coerceAtLeast(1.5f))
        )
    }

    // Grounded elliptical shadow stays on board plane, softens 0.34f -> 0.16f and shrinks slightly at hop peak
    val liftFrac = (liftPx / (cellSizePx * 0.40f).coerceAtLeast(1f)).coerceIn(0f, 1f)
    val shadowScale = (1f - 0.24f * liftFrac).coerceIn(0.76f, 1f) * avgScale
    if (liftPx > 0.5f || showSharedHalo) {
        val shadowAlpha = if (liftPx > 0.5f) 0.34f - 0.18f * liftFrac else 0.34f
        drawOval(
            color = Color.Black.copy(alpha = shadowAlpha),
            topLeft = Offset(
                center.x - cellSizePx * 0.29f * shadowScale,
                center.y + cellSizePx * 0.13f - cellSizePx * 0.08f * shadowScale
            ),
            size = Size(cellSizePx * 0.58f * shadowScale, cellSizePx * 0.20f * shadowScale)
        )
    }

    val dstW = baseW.roundToInt().coerceAtLeast(1)
    val dstH = baseH.roundToInt().coerceAtLeast(1)
    val pivotX = center.x
    val pivotY = center.y + cellSizePx * 0.10f - liftPx

    // Sub-pixel floating-point translate + elastic squash/stretch + slide wobble (zero 1px staircase jitter!)
    withTransform({
        translate(left = center.x - baseW * 0.5f, top = center.y - baseH * 0.72f - liftPx)
        scale(
            scaleX = scaleX,
            scaleY = scaleY,
            pivot = Offset(baseW * 0.5f, baseH * 0.82f)
        )
        if (kotlin.math.abs(wobbleDeg) > 0.15f) {
            rotate(degrees = wobbleDeg, pivot = Offset(baseW * 0.5f, baseH * 0.72f))
        }
    }) {
        drawImage(
            image = sprite,
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(dstW, dstH),
            filterQuality = FilterQuality.High
        )
    }
}

private val DOT_MATRIX_BOT_MASK = intArrayOf(
    0b00100,
    0b01110,
    0b10101,
    0b11111,
    0b01010
)

@Composable
private fun DotMatrixBotGlyph(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val step = size.minDimension / 5.4f
        val radius = step * 0.34f
        val startX = (size.width - step * 4f) * 0.5f
        val startY = (size.height - step * 4f) * 0.5f
        for (row in 0 until 5) {
            val bits = DOT_MATRIX_BOT_MASK[row]
            for (col in 0 until 5) {
                val isEyeRow = row == 2 && (col == 1 || col == 3)
                val on = ((bits shr (4 - col)) and 1) == 1
                if (on || isEyeRow) {
                    drawCircle(
                        color = if (isEyeRow) tint.copy(alpha = 0.25f) else tint,
                        radius = if (isEyeRow) radius * 0.72f else radius,
                        center = Offset(startX + col * step, startY + row * step)
                    )
                }
            }
        }
    }
}



@Composable
private fun SnakesStatusTicker(
    statusText: String,
    eventType: SnakesEventType?,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val accent = when (eventType) {
        SnakesEventType.LADDER -> Color(0xFF315DA8) // cobalt: upward move
        SnakesEventType.BOOST, SnakesEventType.SPRINT_3 -> Color(0xFFD97706) // amber: forward boost
        SnakesEventType.SHIELD_PICKUP, SnakesEventType.SHIELD_BLOCK -> Color(0xFF0891B2) // cyan: snake shield
        SnakesEventType.EXTRA_ROLL -> Color(0xFFD71921) // Nothing Red: bonus roll
        SnakesEventType.WILDCARD -> Color(0xFF7C3AED) // violet: wildcard spin
        SnakesEventType.SNAKE, SnakesEventType.TRIPLE_ONE, SnakesEventType.TRIPLE_SIX -> Color(0xFFD94836)
        SnakesEventType.BUMP, SnakesEventType.BOUNCE, SnakesEventType.LOCKED_NEED_ONE -> Color(0xFFC28A19)
        else -> Color(0xFF315DA8)
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
        modifier = modifier.height(30.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall.withTabularDigits().copy(
                    fontFamily = GeistMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun SnakesPlayerHudPod(
    player: SnakesPlayer,
    position: Int,
    isTurn: Boolean,
    timerFraction: Float,
    isInVoice: Boolean,
    speechPopup: ActiveSpeechPopup?,
    startBadgeShakePx: Float,
    onTapSpeechPill: (ActiveSpeechPopup) -> Unit,
    podHeight: androidx.compose.ui.unit.Dp = 50.dp,
    isTypingInChat: Boolean = false,
    isInChat: Boolean = false,
    momentumPercent: Int = 0,
    hasReadyCard: Boolean = false,
    targetSquare: Int = 100,
    isDynamicArena: Boolean = true,
    onTapPlayer: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val tokens = com.example.ui.theme.nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)
    val seatColor = if (player.isLeft) colors.textSecondary else player.seatEnum.accentColor
    val isOfflineAi = !player.isLeft && !player.isBot && !player.isOnline
    val isCompact = podHeight < 46.dp
    // Isolated leaf speaking ring so parent board Canvas never recomposes when someone talks
    val isSpeaking = rememberIsPlayerSpeaking(player.uid, isInVoice && !player.isLeft && !player.isBot)
    Box(modifier = modifier) {
        val cardModifier = Modifier
            .fillMaxWidth()
            .height(podHeight)
            .graphicsLayer { alpha = if (player.isLeft) 0.56f else 1f }
            .then(
                if (onTapPlayer != null) {
                    Modifier
                        .clickable(onClick = onTapPlayer)
                        .testTag("snakes_player_pod_${player.seat}")
                } else {
                    Modifier
                }
            )
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (isTurn) colors.surfaceElevated else colors.surface,
            border = BorderStroke(
                width = if (isTurn) 1.6.dp else 1.dp,
                color = if (isTurn) seatColor else colors.hairline.copy(alpha = 0.65f)
            ),
            modifier = cardModifier
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = if (isCompact) 6.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isCompact) 5.dp else 8.dp)
                ) {
                    val avatarOuterSize = if (isCompact) 26.dp else 32.dp
                    val avatarInnerSize = if (isCompact) 22.dp else 28.dp
                    Box(modifier = Modifier.size(avatarOuterSize + 6.dp)) {
                        if (!player.isLeft && isDynamicArena && (momentumPercent > 0 || hasReadyCard)) {
                            Canvas(modifier = Modifier.matchParentSize()) {
                                drawMomentumGaugeArc(
                                    momentumPercent = momentumPercent,
                                    hasReadyCard = hasReadyCard,
                                    accentColor = seatColor,
                                    trackColor = tokens.hairline.copy(alpha = 0.45f),
                                    readyGlowColor = tokens.nothingRed,
                                    strokeWidthPx = 2.dp.toPx()
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(avatarOuterSize)
                                .align(Alignment.Center)
                                .clip(CircleShape)
                                .border(
                                    width = if (isSpeaking) 2.2.dp else 1.6.dp,
                                    color = if (isSpeaking) colors.success else seatColor,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (player.isBot) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(seatColor.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    DotMatrixBotGlyph(
                                        tint = seatColor,
                                        modifier = Modifier.size(if (isCompact) 14.dp else 17.dp)
                                    )
                                }
                            } else {
                                MorganSquircleAvatar(
                                    name = player.bestName,
                                    photoUrl = player.photoUrl,
                                    size = avatarInnerSize
                                )
                            }
                        }
                        if (hasReadyCard && isDynamicArena && !player.isLeft) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(tokens.nothingRed)
                                    .border(1.dp, Color.White, CircleShape)
                            )
                        }
                        if (!player.isBot && !player.isLeft) {
                            VoiceAvatarMuteBadge(
                                uid = player.uid,
                                isInVoice = isInVoice,
                                badgeSize = if (isCompact) 13.dp else 14.dp,
                                modifier = Modifier.align(Alignment.BottomEnd)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = player.bestName,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = if (isCompact) 10.5.sp else 12.sp
                            ),
                            color = if (player.isLeft) colors.textSecondary else colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        when {
                            isTypingInChat -> {
                                Surface(
                                    shape = CircleShape,
                                    color = colors.success.copy(alpha = 0.16f),
                                    border = BorderStroke(0.7.dp, colors.success.copy(alpha = 0.55f))
                                ) {
                                    Text(
                                        text = "Typing...",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 8.5.sp
                                        ),
                                        color = colors.success,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            isInChat -> {
                                Surface(
                                    shape = CircleShape,
                                    color = colors.success.copy(alpha = 0.12f),
                                    border = BorderStroke(0.7.dp, colors.success.copy(alpha = 0.4f))
                                ) {
                                    Text(
                                        text = "In chat",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 8.5.sp
                                        ),
                                        color = colors.success,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            player.isLeft -> {
                                Surface(
                                    shape = CircleShape,
                                    color = colors.surfaceElevated,
                                    border = BorderStroke(0.7.dp, colors.hairline.copy(alpha = 0.7f))
                                ) {
                                    Text(
                                        text = "Left",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 8.5.sp
                                        ),
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            isOfflineAi -> {
                                Surface(
                                    shape = CircleShape,
                                    color = colors.accentGold.copy(alpha = 0.16f),
                                    border = BorderStroke(0.7.dp, colors.accentGold.copy(alpha = 0.55f))
                                ) {
                                    Text(
                                        text = if (position > 0) "Offline · AI · $position" else "Offline · AI",
                                        style = MaterialTheme.typography.labelSmall.withTabularDigits().copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 8.5.sp
                                        ),
                                        color = colors.accentGold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            position <= 0 -> {
                                Surface(
                                    shape = CircleShape,
                                    color = seatColor.copy(alpha = 0.16f),
                                    border = BorderStroke(0.8.dp, seatColor.copy(alpha = 0.55f)),
                                    modifier = Modifier.graphicsLayer {
                                        translationX = startBadgeShakePx
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(seatColor)
                                        )
                                        Text(
                                            text = when {
                                                isDynamicArena && isCompact -> "Start"
                                                isDynamicArena -> "Start • Ready"
                                                isCompact -> "Need 1"
                                                else -> "Start • Need 1"
                                            },
                                            style = MaterialTheme.typography.labelSmall.withTabularDigits().copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = if (isCompact) 8.5.sp else 9.5.sp
                                            ),
                                            color = seatColor,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            else -> {
                                Text(
                                    text = if (isCompact) "Sq $position" else "Sq $position / $targetSquare",
                                    style = MaterialTheme.typography.labelSmall.withTabularDigits().copy(
                                        fontFamily = GeistMonoFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = if (isCompact) 9.5.sp else 10.5.sp
                                    ),
                                    color = if (isTurn) seatColor else colors.textSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Slim bottom countdown bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(colors.hairline.copy(alpha = 0.35f))
                ) {
                    if (isTurn) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(timerFraction.coerceIn(0f, 1f))
                                .background(if (timerFraction < 0.28f) colors.danger else seatColor)
                        )
                    }
                }
            }
        }

        // Tappable Speech & Soundboard Pill Popup (pulses in lockstep during sound reactions!)
        AnimatedVisibility(
            visible = speechPopup != null && speechPopup.text.isNotBlank(),
            enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.78f, animationSpec = tween(140)),
            exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.86f, animationSpec = tween(180)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = (-4).dp, y = (-12).dp)
        ) {
            speechPopup?.let { popup ->
                val resolvedSticker = KineticStickerPack.resolveByUrl(popup.text)
                if (resolvedSticker != null) {
                    KineticStickerMiniPill(
                        sticker = resolvedSticker,
                        modifier = Modifier.clickable { onTapSpeechPill(popup) }
                    )
                } else {
                    val pulseAnim = rememberInfiniteTransition(label = "snakes_sting_pill_pulse")
                    val stingPulse by pulseAnim.animateFloat(
                        initialValue = 1.0f,
                        targetValue = 1.08f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(260, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "snakes_sting_pill_scale"
                    )
                    Surface(
                        onClick = { onTapSpeechPill(popup) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (popup.isSoundSting) colors.accentGold else colors.primary,
                        shadowElevation = 6.dp,
                        modifier = Modifier.graphicsLayer {
                            if (popup.isSoundSting) {
                                scaleX = stingPulse
                                scaleY = stingPulse
                            }
                        }
                    ) {
                        Text(
                            text = popup.text,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (popup.isSoundSting) Color(0xFF1A1208) else colors.onPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .widthIn(min = 36.dp, max = 180.dp)
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Snakes3DDiceButton(
    value: Int,
    canRoll: Boolean,
    isRolling: Boolean = false,
    hasRolled: Boolean = false,
    tumbleDurationMs: Int = 380,
    accentColor: Color,
    highlightOneAsSpecial: Boolean = true,
    onClick: () -> Unit
) {
    com.example.ludo.Ludo3DTumbleDice(
        diceValue = value,
        isRolling = isRolling,
        canRoll = canRoll,
        accentColor = accentColor,
        dieSize = 40.dp,
        touchTargetSize = 54.dp,
        isProminent = true,
        tintBody = false,
        tumbleDurationMs = tumbleDurationMs,
        hasRolled = hasRolled,
        highlightOneAsSpecial = highlightOneAsSpecial,
        testTag = "snakes_roll_dice_button",
        modifier = Modifier.graphicsLayer { clip = false },
        onRoll = onClick
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SnakesChatDrawerOverlay(
    messages: List<SnakesChatMessage>,
    currentUserId: String,
    replyQuote: String?,
    onClearReplyQuote: () -> Unit,
    onSendText: (String) -> Unit,
    onSendSticker: (String) -> Unit,
    onClose: () -> Unit
) {
    val colors = MorganTheme.colors
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val view = LocalView.current
    val focusRequester = remember { FocusRequester() }
    val coroutineScope = rememberCoroutineScope()
    var draft by remember { mutableStateOf("") }
    var showStickerPicker by remember { mutableStateOf(false) }
    var selectedStickerCategory by remember { mutableStateOf(KineticStickerCategory.LUDO_BANTER) }
    val listState = rememberLazyListState()

    val isImeVisible = WindowInsets.isImeVisible
    var quickBarManualOverride by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(isImeVisible) {
        // Collapse quick banter & emojis automatically when typing so messages get max space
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

    val dismissDrawer: () -> Unit = {
        dismissKeyboardNow()
        onClose()
    }

    BackHandler(enabled = true) { dismissDrawer() }

    DisposableEffect(Unit) {
        onDispose {
            dismissKeyboardNow()
        }
    }

    val submitDraft: () -> Unit = {
        val clean = draft.trim()
        if (clean.isNotBlank()) {
            FeedbackManager.playMessageSent()
            onSendText(clean)
            draft = ""
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty() && !isScrolledUp) {
            runCatching { listState.animateScrollToItem(0) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.68f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = dismissDrawer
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
                .testTag("snakes_chat_drawer")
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
                                            dismissDrawer()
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
                        onClick = dismissDrawer,
                        shape = CircleShape,
                        color = colors.surfaceElevated.copy(alpha = 0.85f),
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("snakes_close_chat_button")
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

                // Weighted Message Viewport (reverseLayout = true so newest sits right above composer)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    LazyColumn(
                        state = listState,
                        reverseLayout = true,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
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
                                            text = "Send a quick sticker or message to the table!",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                            color = colors.textSecondary,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            items(
                                items = reversedMessages,
                                key = { it.id },
                                contentType = { "snakes_chat_msg" }
                            ) { msg ->
                                val isMine = msg.senderUid == currentUserId
                                val isSystem = msg.senderUid.isBlank() ||
                                    msg.senderUid.equals("system", ignoreCase = true) ||
                                    msg.senderName.equals("System", ignoreCase = true)
                                if (isSystem) {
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
                                    val sticker = KineticStickerPack.resolveByUrl(msg.text)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                                    ) {
                                        if (sticker != null) {
                                            Column(
                                                horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                if (!isMine) {
                                                    Text(
                                                        text = msg.senderName,
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 11.sp
                                                        ),
                                                        color = SnakesSeat.fromIndex(msg.seat).accentColor
                                                    )
                                                }
                                                KineticStickerMiniPill(sticker = sticker)
                                            }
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
                                                            color = SnakesSeat.fromIndex(msg.seat).accentColor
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

                // Reply Quote Chip (when opened by tapping a player's HUD speech pill)
                if (!replyQuote.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.surfaceElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Replying to $replyQuote",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onClearReplyQuote,
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear reply",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }

                // Inline Kinetic Sticker Picker Grid
                AnimatedVisibility(
                    visible = showStickerPicker,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(178.dp)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(
                                items = KineticStickerCategory.entries,
                                key = { it.name },
                                contentType = { "sticker_category" }
                            ) { cat ->
                                val active = cat == selectedStickerCategory
                                Surface(
                                    onClick = { selectedStickerCategory = cat },
                                    shape = CircleShape,
                                    color = if (active) colors.primary else colors.surfaceElevated
                                ) {
                                    Text(
                                        text = "${cat.iconEmoji} ${cat.label}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (active) colors.onPrimary else colors.textSecondary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                        val stickers = remember(selectedStickerCategory) {
                            KineticStickerPack.byCategory(selectedStickerCategory)
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(
                                items = stickers,
                                key = { it.id },
                                contentType = { "sticker_card" }
                            ) { sticker ->
                                KineticStickerCard(
                                    sticker = sticker,
                                    compact = true,
                                    modifier = Modifier.clickable {
                                        FeedbackManager.playEmojiPop()
                                        onSendSticker(sticker.stickerUrl)
                                        showStickerPicker = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Single Auto-Collapsing 36dp Quick Bar (emojis + tonal banter chips)
                AnimatedVisibility(
                    visible = showQuickBar && !showStickerPicker,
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
                        items(
                            items = gameEmojis,
                            key = { "snakes_emoji_$it" },
                            contentType = { "quick_emoji" }
                        ) { emoji ->
                            Surface(
                                onClick = {
                                    FeedbackManager.playEmojiPop()
                                    onSendSticker(emoji)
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
                        items(
                            items = QUICK_SNAKES_BANTER,
                            key = { "snakes_banter_$it" },
                            contentType = { "quick_banter" }
                        ) { banter ->
                            Surface(
                                onClick = {
                                    FeedbackManager.playEmojiPop()
                                    onSendSticker(banter)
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
                            if (!showStickerPicker) {
                                keyboardController?.hide()
                                focusManager.clearFocus(force = true)
                            }
                            showStickerPicker = !showStickerPicker
                        },
                        shape = CircleShape,
                        color = if (showStickerPicker) colors.primary.copy(alpha = 0.22f) else colors.surfaceElevated,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("snakes_sticker_toggle_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (showStickerPicker) Icons.Rounded.Keyboard else Icons.Rounded.EmojiEmotions,
                                contentDescription = "Toggle stickers",
                                tint = if (showStickerPicker) colors.primary else colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            showStickerPicker = false
                            quickBarManualOverride = !showQuickBar
                        },
                        shape = CircleShape,
                        color = if (showQuickBar) colors.primary.copy(alpha = 0.22f) else colors.surfaceElevated,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("snakes_quick_bar_toggle_button")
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
                                    text = "Say something…",
                                    color = colors.textSecondary,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp)
                                )
                            }
                            BasicTextField(
                                value = draft,
                                onValueChange = { draft = it.take(200) },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = colors.textPrimary,
                                    fontSize = 14.sp
                                ),
                                cursorBrush = SolidColor(colors.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { submitDraft() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .testTag("snakes_chat_input")
                            )
                        }
                    }

                    Surface(
                        onClick = submitDraft,
                        shape = CircleShape,
                        color = if (draft.isNotBlank()) colors.primary else colors.surfaceElevated,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("snakes_chat_send_button")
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

@Composable
private fun SnakesVictoryPodiumOverlay(
    room: SnakesRoom,
    currentUserId: String,
    onRematch: () -> Unit,
    onBackToLobby: () -> Unit
) {
    val colors = MorganTheme.colors
    val winner = room.players[room.game.winnerUid]
    val iWon = room.game.winnerUid == currentUserId
    val rankings = room.game.finishOrder.ifEmpty {
        room.orderedPlayers.sortedByDescending { room.positionOf(it.uid) }.map { it.uid }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .padding(22.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = colors.surface,
            border = BorderStroke(1.5.dp, colors.accentGold.copy(alpha = 0.65f)),
            shadowElevation = 18.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .tokenFResultReveal(visible = true, showGoldSweep = iWon, cornerRadius = 26.dp)
                .testTag("snakes_victory_podium")
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(colors.accentGold.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EmojiEvents,
                        contentDescription = null,
                        tint = colors.accentGold,
                        modifier = Modifier.size(38.dp)
                    )
                }

                Text(
                    text = if (iWon) "Crown 100 Victory!" else "${winner?.bestName ?: "Winner"} Wins!",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "${room.meta.mode.label} • ${room.game.turnNumber} turns",
                    style = MaterialTheme.typography.labelMedium.withTabularDigits(),
                    color = colors.textSecondary
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rankings.forEachIndexed { idx, uid ->
                        val p = room.players[uid] ?: return@forEachIndexed
                        val pos = room.positionOf(uid)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (idx == 0) colors.accentGold.copy(alpha = 0.14f) else colors.surfaceElevated,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "#${idx + 1}",
                                    style = MaterialTheme.typography.titleSmall.withTabularDigits().copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = GeistMonoFontFamily
                                    ),
                                    color = if (idx == 0) colors.accentGold else colors.textSecondary
                                )
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(p.seatEnum.accentColor)
                                )
                                Text(
                                    text = p.bestName,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Sq $pos",
                                    style = MaterialTheme.typography.labelMedium.withTabularDigits().copy(fontFamily = GeistMonoFontFamily),
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }

                var showSnakesFlexCard by remember(room.meta.roomCode, room.game.turnNumber) { mutableStateOf(false) }

                com.example.ui.flex.FlexCardActionButton(
                    text = "Share Flex Card",
                    onClick = { showSnakesFlexCard = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("snakes_flex_card_button")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MorganPillButton(
                        text = "Lobby",
                        secondary = true,
                        onClick = onBackToLobby,
                        height = 48.dp,
                        modifier = Modifier.weight(1f)
                    )
                    MorganPillButton(
                        text = "Rematch",
                        onClick = onRematch,
                        height = 48.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("snakes_rematch_button")
                    )
                }

                if (showSnakesFlexCard) {
                    val flexData = remember(room.meta.roomCode, room.game.turnNumber, currentUserId) {
                        com.example.ui.flex.FlexCardData.TabletopMatchFlex.fromSnakesRoom(
                            room = room,
                            currentUserId = currentUserId
                        )
                    }
                    com.example.ui.flex.FlexCardPreviewSheet(
                        data = flexData,
                        onDismiss = { showSnakesFlexCard = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun VictoryConfettiLayer(
    progress: Float,
    modifier: Modifier = Modifier
) {
    val particles = remember {
        val rng = Random(1001)
        val palette = listOf(
            Color(0xFFFFD166),
            Color(0xFF06D6A0),
            Color(0xFFEF476F),
            Color(0xFF118AB2),
            Color(0xFFFF9F1C),
            Color(0xFFFFFFFF)
        )
        List(44) {
            val angle = rng.nextFloat() * 2f * PI.toFloat()
            val speed = 0.25f + rng.nextFloat() * 0.55f
            ConfettiParticle(
                startXNorm = 0.14f + rng.nextFloat() * 0.72f,
                startYNorm = 0.08f + rng.nextFloat() * 0.22f,
                vx = cos(angle) * speed * 0.45f,
                vy = -0.25f - rng.nextFloat() * 0.35f,
                color = palette[rng.nextInt(palette.size)],
                sizePx = 7f + rng.nextFloat() * 7f,
                spinRate = (rng.nextFloat() - 0.5f) * 360f
            )
        }
    }

    Canvas(modifier = modifier) {
        val alpha = (1f - progress * 0.85f).coerceIn(0f, 1f)
        particles.forEach { p ->
            val x = (p.startXNorm + p.vx * progress) * size.width
            val y = (p.startYNorm + p.vy * progress + 0.95f * progress * progress) * size.height
            if (x in -20f..(size.width + 20f) && y in -20f..(size.height + 20f)) {
                drawRoundRect(
                    color = p.color.copy(alpha = alpha),
                    topLeft = Offset(x, y),
                    size = Size(p.sizePx, p.sizePx * 0.55f),
                    cornerRadius = CornerRadius(2f, 2f)
                )
            }
        }
    }
}
