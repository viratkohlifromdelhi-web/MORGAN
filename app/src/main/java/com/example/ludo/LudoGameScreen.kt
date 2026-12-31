package com.example.ludo

import kotlinx.coroutines.flow.first

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import com.example.ui.components.KineticStickerMiniPill
import com.example.ui.components.KineticStickerPack
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import com.example.ui.components.NothingMatrixLoader
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.HeadsetOff
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.admin.AdminSettings
import com.example.data.DjPlaybackStatus
import com.example.data.FeedbackManager
import com.example.data.FirebaseProvider
import com.example.data.RoomDjState
import com.example.data.VoiceCallManager
import com.example.data.VoiceCallUiState
import com.example.data.VoiceConnectionState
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
import androidx.compose.ui.platform.LocalView
import com.example.ui.components.CopyableErrorBanner
import com.example.ui.components.GameOverflowAction
import com.example.ui.components.GamePlayerActionSheet
import com.example.ui.components.GameTopBar
import com.example.ui.components.GameVoiceControlSheet
import com.example.ui.components.GameVoicePlayer
import com.example.ui.components.GradientActionButton
import com.example.ui.components.RoomDjPalette
import com.example.ui.components.RoomDjSheet
import com.example.ui.components.UserAvatar
import com.example.ui.components.VoiceAvatarMuteBadge
import com.example.ui.components.rememberIsPlayerSpeaking
import com.example.ui.theme.CandyOrange
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.MorganThemeDefaults
import com.example.ui.theme.NoirGradientAmber
import com.example.ui.theme.safeCutoutTopPadding
import com.example.ui.theme.withTabularDigits
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val LUDO_AUDIT_TAG = "MorganLudoAudit"
private const val LUDO_CONTROL_PREFS = "morgan_ludo_prefs"
private const val KEY_TWO_TAP_CONFIRM = "two_tap_confirm"

internal object LudoControlPrefs {
    private val _twoTapConfirm = MutableStateFlow(false)
    val twoTapConfirm: StateFlow<Boolean> = _twoTapConfirm.asStateFlow()
    private var initialized = false

    fun ensureLoaded(context: Context) {
        if (initialized) return
        val sp = context.applicationContext.getSharedPreferences(LUDO_CONTROL_PREFS, Context.MODE_PRIVATE)
        // Item 8: 2-tap confirm removed — clear any legacy persisted toggle and enforce instant 1-tap play
        if (sp.contains(KEY_TWO_TAP_CONFIRM)) {
            sp.edit().remove(KEY_TWO_TAP_CONFIRM).apply()
        }
        _twoTapConfirm.value = false
        initialized = true
    }

    @Suppress("UNUSED_PARAMETER")
    fun setTwoTapConfirm(context: Context, enabled: Boolean) {
        initialized = true
        _twoTapConfirm.value = false
        context.applicationContext
            .getSharedPreferences(LUDO_CONTROL_PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_TWO_TAP_CONFIRM)
            .apply()
    }
}

/**
 * Debug-only layout stability probe that logs board vertical jumps (`topY`) or size changes > 1px.
 * Zero runtime overhead in release builds.
 */
@Composable
internal fun Modifier.ludoBoardAuditLogger(label: String): Modifier {
    if (!BuildConfig.DEBUG) return this
    val lastTopY = remember(label) { mutableFloatStateOf(Float.NaN) }
    val lastW = remember(label) { mutableIntStateOf(-1) }
    val lastH = remember(label) { mutableIntStateOf(-1) }
    return this
        .onSizeChanged { sz ->
            val prevW = lastW.intValue
            val prevH = lastH.intValue
            if (prevW < 0 || abs(sz.width - prevW) > 1 || abs(sz.height - prevH) > 1) {
                if (prevW >= 0) {
                    Log.d(LUDO_AUDIT_TAG, "$label size=${sz.width}x${sz.height} (prev=${prevW}x${prevH})")
                }
                lastW.intValue = sz.width
                lastH.intValue = sz.height
            }
        }
        .onGloballyPositioned { coords ->
            val topY = coords.positionInRoot().y
            val prevY = lastTopY.floatValue
            if (prevY.isNaN() || abs(topY - prevY) > 1f) {
                if (!prevY.isNaN()) {
                    Log.d(LUDO_AUDIT_TAG, "$label boardTopY=$topY deltaY=${topY - prevY}")
                }
                lastTopY.floatValue = topY
            }
        }
}

@Composable
fun LudoGameScreen(
    currentUserId: String,
    boardState: LudoBoardUiState,
    chatMessagesFlow: StateFlow<List<LudoChatMessage>>,
    isChatExpandedFlow: StateFlow<Boolean>,
    unreadCountFlow: StateFlow<Int>,
    reactionBubblesFlow: StateFlow<Map<Int, LudoReactionBubble>>,
    queuedDiceFlow: StateFlow<Int?>,
    isAdminDockExpandedFlow: StateFlow<Boolean>,
    adminOverridesFlow: StateFlow<LudoAdminOverrides>,
    isAdmin: Boolean,
    adminSettings: AdminSettings,
    isMuted: Boolean,
    onMinimizeToChats: () -> Unit,
    onToggleMute: () -> Unit,
    onRollDice: (Int?) -> Unit,
    onTokenTapped: (Int) -> Unit,
    onToggleChatExpanded: () -> Unit,
    onSendQuickReaction: (String) -> Unit,
    onSendBoardReaction: (String) -> Unit = onSendQuickReaction,
    onSendSoundboardSting: (LudoSoundboardSting) -> Unit = {},
    activeSoundboardEventFlow: StateFlow<LudoSoundboardEvent?>? = null,
    rivalryBadgeText: String? = null,
    onSendChatMessage: (String) -> Unit,
    onSendChatMessageWithReply: (text: String, replyToSender: String, replyToPreview: String) -> Unit = { text, _, _ ->
        onSendChatMessage(text)
    },
    onToggleAdminDock: () -> Unit,
    onCloseAdminDock: () -> Unit,
    onQueueDice: (Int?) -> Unit,
    onToggleAdminAutoLucky: (Boolean) -> Unit,
    onToggleAdminTokenShield: (Boolean) -> Unit,
    onToggleAdminNoTripleSix: (Boolean) -> Unit,
    onSetOpponentNextDice: (seat: Int, diceOrNull: Int?) -> Unit,
    onForceUnlockAdminToken: () -> Unit,
    onGrantAdminExtraTurn: () -> Unit,
    onJumpAdminTokenHome: () -> Unit,
    onPanicPlayNormal: () -> Unit,
    onRematch: () -> Unit,
    onLeaveRoom: () -> Unit,
    onRemovePlayer: (String) -> Unit = {},
    onRetryRoom: () -> Unit = {},
    onBackToLobby: () -> Unit = onLeaveRoom,
    onDismissDebugBanner: () -> Unit = {},
    isLocalTestMode: Boolean = false,
    isFullSandbox: Boolean = false,
    onRestartLocalMatch: (() -> Unit)? = null,
    onUiTurnAnimatingChanged: (Boolean) -> Unit = {},
    onActivateReadyCard: () -> Unit = {},
    onChooseTwinDie: (Int) -> Unit = {},
    onApplyNudge: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val boardTheme by LudoBoardThemePrefs.selectedTheme.collectAsStateWithLifecycle()
    val reactionBubbles by reactionBubblesFlow.collectAsStateWithLifecycle()
    val adminOverrides by adminOverridesFlow.collectAsStateWithLifecycle()
    val isChatExpandedNow by isChatExpandedFlow.collectAsStateWithLifecycle()
    val hostKeyboardController = LocalSoftwareKeyboardController.current
    val hostFocusManager = LocalFocusManager.current
    val hostView = LocalView.current
    var wasChatExpanded by remember { mutableStateOf(false) }
    LaunchedEffect(isChatExpandedNow) {
        if (isChatExpandedNow) {
            wasChatExpanded = true
        } else {
            if (wasChatExpanded) {
                wasChatExpanded = false
            }
            hostFocusManager.clearFocus(force = true)
            hostKeyboardController?.hide()
            val imm = hostView.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(hostView.windowToken, 0)
        }
    }

    val ludoRoomCodeForPresence = boardState.meta?.roomCode.orEmpty()
    val ludoMyPlayer = boardState.playerByUid(currentUserId)
    val ludoMySeatColorHex = remember(ludoMyPlayer?.seat) {
        when (ludoMyPlayer?.seat) {
            0 -> "#EF4444"
            1 -> "#22C55E"
            2 -> "#EAB308"
            3 -> "#3B82F6"
            4 -> "#A855F7"
            5 -> "#F97316"
            else -> "#34D399"
        }
    }
    val ludoPresenceScope = rememberCoroutineScope()
    val chatPresenceManager = remember(ludoRoomCodeForPresence, currentUserId, isLocalTestMode) {
        if (!isLocalTestMode && ludoRoomCodeForPresence.isNotBlank() && currentUserId.isNotBlank()) {
            GameChatPresenceManager(
                roomRoot = "ludoRooms",
                roomKey = ludoRoomCodeForPresence.trim().uppercase(),
                selfUid = currentUserId,
                selfDisplayName = ludoMyPlayer?.displayName?.ifBlank { ludoMyPlayer.handle } ?: "Player",
                selfColorHex = ludoMySeatColorHex,
                selfPhotoUrl = ludoMyPlayer?.photoUrl.orEmpty(),
                scope = ludoPresenceScope
            )
        } else {
            null
        }
    }
    LaunchedEffect(chatPresenceManager, ludoMyPlayer?.displayName, ludoMyPlayer?.handle, ludoMySeatColorHex, ludoMyPlayer?.photoUrl) {
        chatPresenceManager?.updateSelfProfile(
            displayName = ludoMyPlayer?.displayName?.ifBlank { ludoMyPlayer.handle } ?: "Player",
            colorHex = ludoMySeatColorHex,
            photoUrl = ludoMyPlayer?.photoUrl.orEmpty()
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
    val emptySoundboardFlow = remember { kotlinx.coroutines.flow.MutableStateFlow<LudoSoundboardEvent?>(null) }
    val activeSoundboardEvent by (activeSoundboardEventFlow ?: emptySoundboardFlow).collectAsStateWithLifecycle()
    var showLeaveConfirm by remember { mutableStateOf(false) }
    var showThemePicker by remember { mutableStateOf(false) }
    var showModeRulesSheet by remember { mutableStateOf(false) }
    var showHostPlayersDialog by remember { mutableStateOf(false) }
    var pendingRemovePlayer by remember { mutableStateOf<LudoPlayer?>(null) }
    var activeReplyTarget by remember { mutableStateOf<LudoChatMessage?>(null) }
    var activeDramaBanner by remember(boardState.activeRoomCode) { mutableStateOf<String?>(null) }
    var lastShownDramaSeq by remember(boardState.activeRoomCode) { mutableLongStateOf(0L) }

    val handleBubbleTapped: (LudoReactionBubble) -> Unit = { bubble ->
        val senderPlayer = boardState.playerByUid(bubble.senderUid)
            ?: boardState.playerBySeat(bubble.seat)
        val resolvedName = bubble.senderName.ifBlank {
            senderPlayer?.displayName?.ifBlank { senderPlayer.handle }
                ?: LudoSeat.fromIndex(bubble.seat).label
        }
        activeReplyTarget = LudoChatMessage(
            id = bubble.messageId,
            senderUid = bubble.senderUid,
            senderName = resolvedName,
            seat = bubble.seat,
            text = bubble.text,
            type = bubble.type,
            stickerUrl = bubble.stickerUrl,
            mediaUrl = bubble.mediaUrl,
            ts = System.currentTimeMillis()
        )
        if (!isChatExpandedNow) {
            onToggleChatExpanded()
        }
    }

    val meta = boardState.meta
    val game = boardState.displayGame
    val context = LocalContext.current
    val view = LocalView.current
    remember(context) { LudoControlPrefs.ensureLoaded(context); true }
    val twoTapConfirm by LudoControlPrefs.twoTapConfirm.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        GameSoundEngine.warmUp(context)
        GameHaptics.warmUp(context)
    }

    val orderedPlayers = remember(boardState.players) { boardState.players.values.sortedBy { it.seat } }

    val authUid = FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid?.takeIf { it.isNotBlank() }
    val effectiveUid = authUid ?: currentUserId
    val isRoomHost = !isLocalTestMode && meta?.hostUid == effectiveUid && effectiveUid.isNotBlank()
    val myPlayer = boardState.playerByUid(effectiveUid) ?: boardState.playerByUid(currentUserId)
    val mySeat = myPlayer?.seat
    val mySeatCorner = if (mySeat != null && !boardState.isSixPlayerBoard) LudoEngine.seatToCanonicalCorner(mySeat) else 0
    val effectiveSeat = if (isFullSandbox) game.turnSeat else mySeat
    val isMyTurn = effectiveSeat != null && game.turnSeat == effectiveSeat && game.phase != LudoGamePhase.FINISHED

    // Synchronized local + remote dice tumble state driven strictly by `game.lastRoll.rollId`
    // + instant 0ms optimistic local roll before Firebase RTDB confirms!
    val diceRoomKey = "${boardState.activeRoomCode.orEmpty()}_${game.matchId}"
    val diceCalloutScope = rememberCoroutineScope()
    var lastAnimatedRollId by remember(diceRoomKey) { mutableLongStateOf(game.lastRoll.rollId) }
    var inFlightRollId by remember(diceRoomKey) { mutableLongStateOf(0L) }
    var rollObserverSeeded by remember(diceRoomKey) { mutableStateOf(false) }
    var tumblingSeat by remember(diceRoomKey) { mutableStateOf<Int?>(null) }
    var tumblingDisplayFace by remember(diceRoomKey) { mutableIntStateOf(1) }
    var tumblingIsFast by remember(diceRoomKey) { mutableStateOf(false) }
    var lastRolledFaceBySeat by remember(diceRoomKey) { mutableStateOf<Map<Int, Int>>(emptyMap()) }
    var rollCalloutBySeat by remember(diceRoomKey) { mutableStateOf<Map<Int, LudoDiceCallout>>(emptyMap()) }
    var boardMoving by remember(diceRoomKey) { mutableStateOf(false) }
    val onBoardMotionChanged = remember(diceRoomKey) {
        { moving: Boolean -> boardMoving = moving }
    }
    var diceTumbleUntilElapsedMs by remember(diceRoomKey) { mutableLongStateOf(0L) }

    val hasAnimatedCurrentRoll = game.lastRoll.rollId == 0L || game.lastRoll.rollId <= lastAnimatedRollId
    val isDiceBusy = tumblingSeat != null || boardState.isDiceRollingOptimistic || !hasAnimatedCurrentRoll
    val isMyRollPhase = isMyTurn && game.phase == LudoGamePhase.ROLL && !boardState.isSubmitting && !isDiceBusy
    val isMyMovePhase = isMyTurn && game.phase == LudoGamePhase.MOVE && !boardState.isSubmitting && !isDiceBusy

    val latestLastRoll by rememberUpdatedState(game.lastRoll)
    val latestPlayers by rememberUpdatedState(boardState.players)
    val latestLastAction by rememberUpdatedState(game.lastAction)
    val latestTurnSeat by rememberUpdatedState(game.turnSeat)
    val latestEffectiveUid by rememberUpdatedState(effectiveUid)
    val latestMySeat by rememberUpdatedState(mySeat)
    val latestIsDiceRollingOptimistic by rememberUpdatedState(boardState.isDiceRollingOptimistic)
    val latestOnUiTurnAnimatingChanged by rememberUpdatedState(onUiTurnAnimatingChanged)
    val latestView by rememberUpdatedState(view)

    val isUiTurnAnimating = boardMoving || isDiceBusy
    // Dynamic visual turn-handoff gate: hold displayedTurnSeat while piece hops & capture/home choreography finishes
    var visualTurnSeat by remember(diceRoomKey) { mutableIntStateOf(game.turnSeat) }
    LaunchedEffect(diceRoomKey, game.turnSeat, boardMoving) {
        if (game.turnSeat == visualTurnSeat) return@LaunchedEffect
        if (!boardMoving) {
            visualTurnSeat = game.turnSeat
        } else {
            val action = latestLastAction
            val stepCount = when {
                action.fromStep == LudoEngine.BASE_STEP && action.toStep >= LudoEngine.START_STEP ->
                    (action.toStep - LudoEngine.START_STEP + 1).coerceAtLeast(1)
                action.toStep > action.fromStep ->
                    (action.toStep - action.fromStep).coerceAtLeast(1)
                else -> game.diceValue.coerceIn(1, 6)
            }
            val captureBonusMs = if (action.capturedSeat in 0..5) 750L else 0L
            val maxAnimGateMs = (stepCount * 260L + 500L).coerceAtLeast(1_600L) + captureBonusMs
            val gateStartMs = SystemClock.elapsedRealtime()
            while (boardMoving && SystemClock.elapsedRealtime() - gateStartMs < maxAnimGateMs) {
                delay(24L)
            }
            visualTurnSeat = game.turnSeat
        }
    }
    LaunchedEffect(diceRoomKey, game.turnSeat) {
        // Clear previous seat's orange 6 callout glow cleanly on turn change
        if (rollCalloutBySeat.isNotEmpty() && game.phase == LudoGamePhase.ROLL) {
            rollCalloutBySeat = rollCalloutBySeat.filterKeys { it == game.turnSeat }
        }
    }
    LaunchedEffect(isUiTurnAnimating) {
        latestOnUiTurnAnimatingChanged(isUiTurnAnimating)
    }
    DisposableEffect(Unit) {
        onDispose { latestOnUiTurnAnimatingChanged(false) }
    }

    val reducedMotion = LocalReducedMotion.current
    var prevOptimisticRolling by remember(diceRoomKey) { mutableStateOf(false) }
    val optimisticSpinJobRef = remember(diceRoomKey) { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    DisposableEffect(diceRoomKey) {
        onDispose {
            optimisticSpinJobRef.value?.cancel()
            optimisticSpinJobRef.value = null
        }
    }

    // 0ms Instant Optimistic Local Dice Spin: fires the exact frame player taps Roll (zero RTDB stall)
    LaunchedEffect(diceRoomKey, boardState.isDiceRollingOptimistic) {
        val nowOptimistic = boardState.isDiceRollingOptimistic
        if (nowOptimistic && !prevOptimisticRolling) {
            prevOptimisticRolling = true
            optimisticSpinJobRef.value?.cancel()
            optimisticSpinJobRef.value = diceCalloutScope.launch {
                val spinStartMs = SystemClock.elapsedRealtime()
                val spinSeat = latestMySeat ?: latestTurnSeat
                val seed = System.nanoTime()
                var stepIdx = 0
                var lastDecoyAtMs = spinStartMs

                if (!reducedMotion) {
                    tumblingIsFast = false
                    tumblingSeat = spinSeat
                    diceTumbleUntilElapsedMs = spinStartMs + LUDO_DICE_MIN_OPTIMISTIC_SPIN_MS
                    tumblingDisplayFace = nextDistinctDecoyFace(tumblingDisplayFace, stepIdx, seed)
                }

                while (true) {
                    val rollNow = latestLastRoll
                    val nowMs = SystemClock.elapsedRealtime()
                    val elapsed = nowMs - spinStartMs
                    val committedNewRoll = rollNow.rollId > lastAnimatedRollId && rollNow.value in 1..6
                    val minElapsedMet = if (reducedMotion) true else elapsed >= LUDO_DICE_MIN_OPTIMISTIC_SPIN_MS

                    if (committedNewRoll && minElapsedMet) {
                        inFlightRollId = rollNow.rollId
                        lastAnimatedRollId = rollNow.rollId
                        lastRolledFaceBySeat = lastRolledFaceBySeat + (spinSeat to rollNow.value)
                        tumblingSeat = null
                        tumblingIsFast = false
                        diceTumbleUntilElapsedMs = 0L

                        val isSix = rollNow.value == 6 && !rollNow.isTripleSixBurn
                        GameSoundEngine.play(GameSoundEngine.GameSfxCue.DICE_LAND)
                        GameHaptics.onDiceLand(latestView, isSpecial = isSix)

                        val rollerName = latestPlayers.values.firstOrNull { it.seat == spinSeat }?.let {
                            it.displayName.ifBlank { it.handle }
                        } ?: LudoSeat.fromIndex(spinSeat).label
                        val calloutText = when {
                            rollNow.isTripleSixBurn -> "💀 $rollerName burned 3 SIXES!"
                            rollNow.value == 6 -> "🔥 $rollerName rolled a SIX!"
                            else -> "$rollerName rolled ${rollNow.value}"
                        }
                        val callout = LudoDiceCallout(
                            rollId = rollNow.rollId,
                            text = calloutText,
                            isSix = isSix,
                            isBurn = rollNow.isTripleSixBurn
                        )
                        rollCalloutBySeat = mapOf(spinSeat to callout)
                        diceCalloutScope.launch {
                            delay(1_800L)
                            if (rollCalloutBySeat[spinSeat]?.rollId == rollNow.rollId) {
                                rollCalloutBySeat = emptyMap()
                            }
                        }
                        break
                    }

                    if ((!latestIsDiceRollingOptimistic && !committedNewRoll && elapsed >= 140L) ||
                        (!committedNewRoll && elapsed >= LUDO_DICE_MAX_OPTIMISTIC_SPIN_MS)
                    ) {
                        // Transaction failed/aborted or stalled: stop spinning cleanly instead of spinning 4-5s.
                        tumblingSeat = null
                        tumblingIsFast = false
                        diceTumbleUntilElapsedMs = 0L
                        break
                    }

                    if (!reducedMotion && nowMs - lastDecoyAtMs >= LUDO_DICE_DECOY_INTERVAL_MS) {
                        lastDecoyAtMs = nowMs
                        tumblingDisplayFace = nextDistinctDecoyFace(tumblingDisplayFace, stepIdx, seed)
                        stepIdx++
                    }
                    // Tight 16ms polling eliminates end-of-roll overshoot stall once committed result lands
                    delay(16L)
                }
            }
        } else if (!nowOptimistic) {
            prevOptimisticRolling = false
        }
    }

    // Remote / AI / Offline / Solo-Sandbox synchronized roll handler (never double-spins local optimistic rolls!)
    LaunchedEffect(diceRoomKey, game.lastRoll.rollId) {
        val roll = latestLastRoll
        if (!rollObserverSeeded) {
            rollObserverSeeded = true
            lastAnimatedRollId = roll.rollId
            if (roll.value in 1..6) {
                val seedSeat = latestPlayers[roll.rollerUid]?.seat
                    ?: latestPlayers.values.firstOrNull { it.uid == roll.rollerUid }?.seat
                    ?: latestLastAction.seat.takeIf { it in 0..5 }
                if (seedSeat != null) {
                    lastRolledFaceBySeat = lastRolledFaceBySeat + (seedSeat to roll.value)
                }
            }
            return@LaunchedEffect
        }

        if (roll.rollId <= lastAnimatedRollId || roll.rollId == inFlightRollId || roll.value !in 1..6) {
            return@LaunchedEffect
        }
        // If optimistic local spin coroutine is currently running and will resolve this rollId, let it finish smoothly
        if (optimisticSpinJobRef.value?.isActive == true) {
            return@LaunchedEffect
        }
        inFlightRollId = roll.rollId

        val rollerPlayer = latestPlayers[roll.rollerUid]
            ?: latestPlayers.values.firstOrNull { it.uid == roll.rollerUid }
            ?: latestLastAction.seat.takeIf { it in 0..5 }?.let { s ->
                latestPlayers.values.firstOrNull { it.seat == s }
            }
        val rollerSeat = rollerPlayer?.seat
            ?: latestLastAction.seat.takeIf { it in 0..5 }
            ?: latestTurnSeat
        val isLocalRoller = roll.rollerUid == latestEffectiveUid ||
            (latestMySeat != null && rollerSeat == latestMySeat && !isFullSandbox)
        // Strict per-roller scoping: fast dice ONLY when the rolling player is offline/paused AI
        val isRollerOfflineAi = !isLocalTestMode &&
            rollerPlayer != null &&
            !rollerPlayer.isLeft &&
            !rollerPlayer.isEffectivelyOnline

        if (!isLocalRoller) {
            GameSoundEngine.play(GameSoundEngine.GameSfxCue.DICE_SHAKE, isRemote = true)
        }

        if (!reducedMotion) {
            val tumbleStartMs = SystemClock.elapsedRealtime()
            val tumbleDelays = if (isRollerOfflineAi) {
                LUDO_DICE_FAST_TUMBLE_DELAYS_MS
            } else {
                LUDO_DICE_TUMBLE_DELAYS_MS
            }
            val tumbleDurationMs = if (isRollerOfflineAi) {
                LUDO_DICE_FAST_TUMBLE_TOTAL_MS
            } else {
                LUDO_DICE_TUMBLE_TOTAL_MS
            }
            tumblingIsFast = isRollerOfflineAi
            tumblingSeat = rollerSeat
            diceTumbleUntilElapsedMs = tumbleStartMs + tumbleDurationMs

            val tumbleFaces = buildDeceleratingTumbleSequence(
                targetFace = roll.value,
                seed = roll.rollId,
                count = tumbleDelays.size
            )
            var cumulativeMs = 0L
            tumbleFaces.forEachIndexed { idx, face ->
                tumblingDisplayFace = face
                cumulativeMs += tumbleDelays.getOrElse(idx) { 110L }
                val targetElapsedMs = tumbleStartMs + cumulativeMs
                val remainingMs = targetElapsedMs - SystemClock.elapsedRealtime()
                if (remainingMs > 0L) {
                    delay(remainingMs)
                }
            }
        }

        // Reveal rolled face ONLY on landing!
        lastAnimatedRollId = roll.rollId
        lastRolledFaceBySeat = lastRolledFaceBySeat + (rollerSeat to roll.value)
        tumblingSeat = null
        tumblingIsFast = false
        diceTumbleUntilElapsedMs = 0L

        val isSix = roll.value == 6 && !roll.isTripleSixBurn
        GameSoundEngine.play(GameSoundEngine.GameSfxCue.DICE_LAND, isRemote = !isLocalRoller)
        if (isLocalRoller) {
            GameHaptics.onDiceLand(latestView, isSpecial = isSix)
        }

        val rollerPlayerName = latestPlayers.values.firstOrNull { it.seat == rollerSeat }?.let {
            it.displayName.ifBlank { it.handle }
        } ?: LudoSeat.fromIndex(rollerSeat).label
        val calloutText = when {
            roll.isTripleSixBurn -> "💀 $rollerPlayerName burned 3 SIXES!"
            roll.value == 6 -> "🔥 $rollerPlayerName rolled a SIX!"
            else -> "$rollerPlayerName rolled ${roll.value}"
        }
        val callout = LudoDiceCallout(
            rollId = roll.rollId,
            text = calloutText,
            isSix = isSix,
            isBurn = roll.isTripleSixBurn
        )
        rollCalloutBySeat = mapOf(rollerSeat to callout)
        diceCalloutScope.launch {
            delay(1_800L)
            rollCalloutBySeat = if (rollCalloutBySeat[rollerSeat]?.rollId == roll.rollId) {
                emptyMap()
            } else {
                rollCalloutBySeat
            }
        }
    }

    // Gentle turn alert chime whenever it becomes the local player's ROLL turn
    var lastTurnAlertKey by remember { mutableStateOf<String?>(null) }
    var turnAlertSeeded by remember { mutableStateOf(false) }
    LaunchedEffect(game.turnSeat, game.phase, game.seq, mySeat, meta?.status) {
        val key = "${game.seq}_${game.turnSeat}_${game.phase}"
        if (!turnAlertSeeded) {
            turnAlertSeeded = true
            lastTurnAlertKey = key
            return@LaunchedEffect
        }
        val isLocalRollNow = meta?.status == LudoRoomStatus.PLAYING &&
            !isFullSandbox &&
            mySeat != null &&
            game.turnSeat == mySeat &&
            game.phase == LudoGamePhase.ROLL
        if (isLocalRollNow && key != lastTurnAlertKey) {
            lastTurnAlertKey = key
            androidx.compose.runtime.withFrameNanos { }
            androidx.compose.runtime.snapshotFlow { !boardMoving && tumblingSeat == null }.first { it }
            GameSoundEngine.play(GameSoundEngine.GameSfxCue.TURN_CHIME)
            GameHaptics.onLineOrMove(latestView)
        } else if (game.turnSeat != mySeat) {
            lastTurnAlertKey = key
        }
    }

    val activeRules = boardState.meta?.effectiveRules ?: LudoRulesConfig.CLASSIC
    val showColorblindShapes = activeRules.colorblindShapes || boardState.isSixPlayerBoard

    // Recompute legal moves whenever turn phase, dice, tokens, rules, or input lock changes (never stale emptyList!)
    val validTokenIndices = remember(
        game.seq,
        game.actionSeq,
        game.tokens,
        effectiveSeat,
        game.phase,
        game.diceValue,
        isMyMovePhase,
        boardState.isSixPlayerBoard,
        activeRules,
        boardState.leftSeats
    ) {
        if (isMyMovePhase && effectiveSeat != null) {
            LudoEngine.getValidTokenIndices(
                game = game,
                seat = effectiveSeat,
                dice = game.diceValue,
                isSixPlayer = boardState.isSixPlayerBoard,
                rules = activeRules,
                excludedSeats = boardState.leftSeats
            )
        } else {
            emptyList()
        }
    }

    val isMatchFinished = meta?.status == LudoRoomStatus.FINISHED || game.phase == LudoGamePhase.FINISHED
    val showAdminTopTrigger = isAdmin && adminSettings.masterEnabled && !isMatchFinished

    // One result per match after last board movement; no automatic encore
    val isLocalWinner = isMatchFinished && (game.finishOrder.firstOrNull() == mySeat || isFullSandbox)
    var victoryWaveStage by remember(diceRoomKey) { mutableIntStateOf(0) }
    LaunchedEffect(diceRoomKey, game.lastRoll.rollId) {
        if (game.lastRoll.rollId > 0L && game.lastRoll.value in 1..6) {
            com.example.history.MatchHistoryRecorder.observeLudoRoll(
                roomKey = diceRoomKey,
                game = game,
                players = boardState.players
            )
        }
    }
    LaunchedEffect(diceRoomKey, game.lastAction.seq) {
        if (game.lastAction.seq > 0L) {
            com.example.history.MatchHistoryRecorder.observeLudoAction(
                roomKey = diceRoomKey,
                game = game,
                players = boardState.players
            )
        }
    }
    LaunchedEffect(diceRoomKey, isMatchFinished) {
        if (!isMatchFinished) {
            victoryWaveStage = 0
            return@LaunchedEffect
        }
        if (victoryWaveStage == 0) {
            androidx.compose.runtime.withFrameNanos { }
            androidx.compose.runtime.snapshotFlow { !boardMoving && tumblingSeat == null }.first { it }
            victoryWaveStage = 2
            FeedbackManager.playVictoryFanfare(
                matchResultId = "${diceRoomKey}_win",
                isLocalWin = isLocalWinner
            )
            com.example.history.MatchHistoryRecorder.saveLudoFinishIfReady(
                roomKey = diceRoomKey,
                meta = meta,
                game = game,
                players = boardState.players,
                isSoloMode = isLocalTestMode,
                savedByUid = currentUserId
            )
        }
    }

    // Reuse LudoGameScreen outer context/view declarations
    val voiceState by VoiceCallManager.state.collectAsStateWithLifecycle()
    val localDjState by VoiceCallManager.djState.collectAsStateWithLifecycle()
    val activeRoomCodeForVoice = (meta?.roomCode ?: boardState.activeRoomCode).orEmpty().trim()
    val ludoVoiceChannelId = remember(activeRoomCodeForVoice, isLocalTestMode) {
        if (!isLocalTestMode && activeRoomCodeForVoice.isNotBlank()) {
            VoiceCallManager.ludoChannelId(activeRoomCodeForVoice)
        } else {
            null
        }
    }
    val isInThisLudoVoice = ludoVoiceChannelId != null && voiceState.isInChannel(ludoVoiceChannelId)
    val hapticsEnabled by FeedbackManager.hapticsEnabled.collectAsStateWithLifecycle()
    val roomDjFlow = remember(ludoVoiceChannelId) {
        if (ludoVoiceChannelId != null) VoiceCallManager.observeChannelDjState(ludoVoiceChannelId)
        else flowOf(null)
    }
    val roomDjState by roomDjFlow.collectAsStateWithLifecycle(initialValue = null)
    var showRoomDjSheet by remember(ludoVoiceChannelId) { mutableStateOf(false) }
    var showVoiceControlSheet by remember(ludoVoiceChannelId) { mutableStateOf(false) }
    var selectedPlayerForAction by remember(ludoVoiceChannelId) { mutableStateOf<GameVoicePlayer?>(null) }
    val djPalette = remember { RoomDjPalette.espressoGame() }

    val voicePlayers = remember(orderedPlayers, effectiveUid, meta?.hostUid, boardTheme) {
        orderedPlayers.map { p ->
            GameVoicePlayer(
                uid = p.uid,
                name = p.displayName.ifBlank { p.username }.ifBlank { "Player" },
                handle = p.handle,
                photoUrl = p.photoUrl,
                accentColor = boardTheme.seatPalette(p.seat).primary,
                isSelf = p.uid == effectiveUid,
                isHost = p.uid == meta?.hostUid,
                isBot = false,
                isLeft = p.isLeft,
                isOfflineAi = !p.isLeft && !p.isEffectivelyOnline
            )
        }
    }

    LaunchedEffect(orderedPlayers) {
        VoiceCallManager.registerRoomParticipantUids(orderedPlayers.map { it.uid })
    }

    val dismissAllLudoSheets: () -> Unit = {
        showRoomDjSheet = false
        showVoiceControlSheet = false
        selectedPlayerForAction = null
        showThemePicker = false
    }

    LaunchedEffect(diceRoomKey, game.dramaBannerSeq, game.dramaBanner) {
        if (game.dramaBannerSeq > lastShownDramaSeq && game.dramaBanner.isNotBlank()) {
            lastShownDramaSeq = game.dramaBannerSeq
            activeDramaBanner = game.dramaBanner
            delay(1_300L)
            if (lastShownDramaSeq == game.dramaBannerSeq) {
                activeDramaBanner = null
            }
        }
    }

    val handleTapLudoPlayer: (LudoPlayer) -> Unit = { target ->
        if (!isLocalTestMode && !target.isLeft && target.uid != effectiveUid) {
            val vp = voicePlayers.firstOrNull { it.uid == target.uid }
            if (vp != null) {
                FeedbackManager.playUiTap()
                dismissAllLudoSheets()
                if (isChatExpandedNow) onToggleChatExpanded()
                selectedPlayerForAction = vp
            }
        }
    }

    LaunchedEffect(voiceState.errorMessage) {
        val err = voiceState.errorMessage ?: return@LaunchedEffect
        Toast.makeText(context, err, Toast.LENGTH_LONG).show()
        VoiceCallManager.clearError()
    }

    LaunchedEffect(localDjState.toastMessage, showRoomDjSheet) {
        if (!showRoomDjSheet) {
            val msg = localDjState.toastMessage ?: return@LaunchedEffect
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            VoiceCallManager.clearDjToast()
        }
    }

    val startJoinLudoVoice: () -> Unit = {
        val channelId = ludoVoiceChannelId
        if (channelId != null) {
            val myName = myPlayer?.displayName?.ifBlank { myPlayer.username } ?: "Player"
            VoiceCallManager.joinChannel(
                channelId = channelId,
                contextLabel = "Ludo $activeRoomCodeForVoice",
                firebaseUid = effectiveUid,
                displayName = myName,
                defaultSpeaker = true
            )
        }
    }

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startJoinLudoVoice()
        } else {
            Toast.makeText(
                context,
                "Microphone permission is required for live Ludo voice chat.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val handleJoinLudoVoice: () -> Unit = {
        FeedbackManager.playUiTap()
        val hasMicPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMicPermission) {
            startJoinLudoVoice()
        } else {
            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val handleExplicitLeaveRoom: () -> Unit = {
        ludoVoiceChannelId?.let { VoiceCallManager.leaveIfInChannel(it) }
        onLeaveRoom()
    }

    val handleRequestLeave = {
        if (isMatchFinished || isLocalTestMode) handleExplicitLeaveRoom() else showLeaveConfirm = true
    }

    val isChatExpanded by isChatExpandedFlow.collectAsStateWithLifecycle()
    val unreadChatCount by unreadCountFlow.collectAsStateWithLifecycle()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(boardTheme.screenBgTop, boardTheme.screenBgBottom)
                )
            )
    ) {
        if (boardTheme == LudoBoardTheme.CLASSIC_ARENA) {
            ClassicArenaGeometricWallpaper(modifier = Modifier.fillMaxSize())
        }
        // ZERO FALLBACKS: Only show initial loading spinner before the very first room snapshot arrives.
        // Once a room is loaded, transient nulls/reconnects keep the live board rendered with a slim Reconnecting pill.
        if (!isLocalTestMode && boardState.isLoadingRoom && meta == null) {
            LudoRoomStatusPlaceholder(
                roomCode = boardState.activeRoomCode.orEmpty(),
                isLoading = true,
                errorMessage = null,
                onMinimizeToChats = onMinimizeToChats,
                onRetry = onRetryRoom,
                onBackToLobby = onBackToLobby
            )
            return@BoxWithConstraints
        }

        val isTabletSplitArena = maxWidth >= 840.dp && maxWidth > maxHeight

        if (isTabletSplitArena) {
            // Expanded Landscape Split Arena (e.g., Redmi Pad 2 Pro 12.1-inch 2560x1600):
            // Left ~62%: Compact Top Bar + 1:1 Square Ludo Board + 4 Corner HUDs | Right ~38% (min 320dp): Docked Live Chat + Admin Dock
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .safeCutoutTopPadding(extraTop = 10.dp)
                    .navigationBarsPadding()
                    .padding(end = 14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.62f)
                        .fillMaxHeight()
                ) {
                    val ludoTitleLabel = when {
                        isFullSandbox -> "LUDO · SANDBOX"
                        isLocalTestMode -> "LUDO · SOLO"
                        else -> "LUDO · ${orderedPlayers.size.coerceAtLeast(2)}P"
                    }
                    val ludoOverflowActions = remember(
                        isLocalTestMode,
                        showAdminTopTrigger,
                        isRoomHost,
                        isMatchFinished
                    ) {
                        buildList {
                            if (isRoomHost && !isMatchFinished) {
                                add(
                                    GameOverflowAction(
                                        id = "manage_players",
                                        label = "Manage Players",
                                        icon = Icons.Rounded.Groups,
                                        onClick = {
                                            dismissAllLudoSheets()
                                            showHostPlayersDialog = true
                                        }
                                    )
                                )
                            }
                            if (showAdminTopTrigger) {
                                add(
                                    GameOverflowAction(
                                        id = "admin_dock",
                                        label = "Dice Controls",
                                        icon = Icons.Rounded.AutoAwesome,
                                        onClick = onToggleAdminDock
                                    )
                                )
                            }
                            if (isLocalTestMode && onRestartLocalMatch != null) {
                                add(
                                    GameOverflowAction(
                                        id = "restart_solo",
                                        label = "Restart Match",
                                        icon = Icons.Rounded.Refresh,
                                        onClick = onRestartLocalMatch
                                    )
                                )
                            }
                            add(
                                GameOverflowAction(
                                    id = "minimize_to_chats",
                                    label = "Minimize",
                                    icon = Icons.AutoMirrored.Rounded.Reply,
                                    onClick = onMinimizeToChats
                                )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GameTopBar(
                            titleLabel = ludoTitleLabel,
                            voiceChannelId = ludoVoiceChannelId,
                            voicePlayers = voicePlayers,
                            isSoloMode = isLocalTestMode,
                            roomDjState = roomDjState,
                            djPalette = djPalette,
                            isOnDarkSurface = true,
                            soundEnabled = !isMuted,
                            hapticsEnabled = hapticsEnabled,
                            unreadChatCount = unreadChatCount,
                            isAnyoneTypingInChat = chatPresence.isAnyoneTyping,
                            inChatCount = chatPresence.inChatCount,
                            onBack = handleRequestLeave,
                            onJoinVoice = handleJoinLudoVoice,
                            onOpenVoiceSheet = {
                                dismissAllLudoSheets()
                                showVoiceControlSheet = true
                            },
                            onOpenRoomDj = {
                                dismissAllLudoSheets()
                                showRoomDjSheet = true
                            },
                            onOpenChat = null, // Docked chat is already visible in tablet split pane
                            onOpenTheme = {
                                dismissAllLudoSheets()
                                showThemePicker = true
                            },
                            onToggleSound = onToggleMute,
                            onToggleHaptics = { FeedbackManager.setHapticsEnabled(!hapticsEnabled) },
                            extraOverflowActions = ludoOverflowActions,
                            onLeaveMatch = handleRequestLeave,
                            applyCutoutPadding = false,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (boardState.isSixPlayerBoard) {
                        val latestRollCallout = rollCalloutBySeat.values.firstOrNull()
                        val firstBaseUnlockIdx = remember(isMyMovePhase, validTokenIndices, game.diceValue, effectiveSeat, game.tokens) {
                            if (isMyMovePhase && !isMatchFinished && effectiveSeat != null && game.diceValue == 6) {
                                val seatTokens = game.tokensForSeat(effectiveSeat)
                                validTokenIndices.firstOrNull { idx ->
                                    seatTokens.getOrElse(idx) { LudoEngine.BASE_STEP } == LudoEngine.BASE_STEP
                                }
                            } else null
                        }
                        LudoSixPlayerArenaContent(
                            boardState = boardState,
                            boardTheme = boardTheme,
                            game = game,
                            mySeat = effectiveSeat,
                            isMyRollPhase = isMyRollPhase,
                            isMyMovePhase = isMyMovePhase,
                            validTokenIndices = validTokenIndices,
                            isMatchFinished = isMatchFinished,
                            isFullSandbox = isFullSandbox,
                            isRoomHost = isRoomHost,
                            effectiveUid = effectiveUid,
                            isInVoice = isInThisLudoVoice,
                            tumblingSeat = tumblingSeat,
                            tumblingDisplayFace = tumblingDisplayFace,
                            lastAnimatedRollId = lastAnimatedRollId,
                            lastRolledFaceBySeat = lastRolledFaceBySeat,
                            diceTumbleUntilElapsedMs = diceTumbleUntilElapsedMs,
                            diceTumbleDurationMs = if (tumblingIsFast) 240 else 480,
                            pauseIdleAnimations = isChatExpanded,
                            maxHudWidth = 660.dp,
                            onMotionChanged = onBoardMotionChanged,
                            onRollDice = { onRollDice(null) },
                            onDirectRollDice = { face -> onRollDice(face) },
                            onTokenTapped = onTokenTapped,
                            onTapPlayer = handleTapLudoPlayer,
                            twoTapConfirm = twoTapConfirm,
                            showColorblindShapes = showColorblindShapes,
                            onActivateReadyCard = onActivateReadyCard,
                            onChooseTwinDie = onChooseTwinDie,
                            onApplyNudge = onApplyNudge,
                            statusTickerContent = {
                                LudoOutOfBoardStatusTicker(
                                    boardState = boardState,
                                    boardTheme = boardTheme,
                                    game = game,
                                    mySeat = effectiveSeat,
                                    visualTurnSeat = visualTurnSeat,
                                    isMyRollPhase = isMyRollPhase,
                                    isMyMovePhase = isMyMovePhase,
                                    validTokenIndices = validTokenIndices,
                                    isMatchFinished = isMatchFinished,
                                    tumblingSeat = tumblingSeat,
                                    latestRollCallout = latestRollCallout,
                                    firstBaseUnlockIdx = firstBaseUnlockIdx,
                                    onRetryDice = { onRollDice(null) },
                                    onQuickUnlock = onTokenTapped,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .widthIn(max = 660.dp)
                                        .padding(horizontal = 4.dp)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    } else {
                        LudoArenaContent(
                            boardState = boardState,
                            boardTheme = boardTheme,
                            game = game,
                            mySeat = effectiveSeat,
                            mySeatCorner = mySeatCorner,
                            showColorblindShapes = showColorblindShapes,
                            twoTapConfirm = twoTapConfirm,
                            isMyRollPhase = isMyRollPhase,
                            isMyMovePhase = isMyMovePhase,
                            validTokenIndices = validTokenIndices,
                            isMatchFinished = isMatchFinished,
                            isAdmin = isAdmin,
                            adminSettings = adminSettings,
                            isFullSandbox = isFullSandbox,
                            isRoomHost = isRoomHost,
                            effectiveUid = effectiveUid,
                            reactionBubbles = reactionBubbles,
                            shieldedSeats = adminOverrides.shieldedSeats,
                            isInVoice = isInThisLudoVoice,
                            isLocalVoiceMuted = isInThisLudoVoice && voiceState.isMuted,
                            tumblingSeat = tumblingSeat,
                            tumblingDisplayFace = tumblingDisplayFace,
                            lastAnimatedRollId = lastAnimatedRollId,
                            lastRolledFaceBySeat = lastRolledFaceBySeat,
                            rollCalloutBySeat = rollCalloutBySeat,
                            diceTumbleUntilElapsedMs = diceTumbleUntilElapsedMs,
                            diceTumbleDurationMs = if (tumblingIsFast) 240 else 480,
                            visualTurnSeat = visualTurnSeat,
                            onMotionChanged = onBoardMotionChanged,
                            isNoirDark = chatColors.isNoirDark,
                            pauseIdleAnimations = isChatExpanded,
                            maxHudWidth = 660.dp,
                            onToggleAdminDock = onToggleAdminDock,
                            onRollDice = { onRollDice(null) },
                            onDirectRollDice = { face -> onRollDice(face) },
                            onTokenTapped = onTokenTapped,
                            onBubbleTapped = handleBubbleTapped,
                            onTapPlayer = handleTapLudoPlayer,
                            chatPresence = chatPresence,
                            onActivateReadyCard = onActivateReadyCard,
                            onChooseTwinDie = onChooseTwinDie,
                            onApplyNudge = onApplyNudge,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(0.38f)
                        .widthIn(min = 320.dp)
                        .fillMaxHeight()
                        .padding(start = 8.dp, top = 10.dp, bottom = 10.dp)
                ) {
                    LudoDockedChatPanel(
                        chatMessagesFlow = chatMessagesFlow,
                        currentUserUid = effectiveUid,
                        replyTarget = activeReplyTarget,
                        onClearReplyTarget = { activeReplyTarget = null },
                        onSelectReplyTarget = { activeReplyTarget = it },
                        onSendQuickReaction = onSendQuickReaction,
                        onSendTextMessage = onSendChatMessageWithReply,
                        onSendBoardReaction = onSendBoardReaction,
                        modifier = Modifier.weight(1f)
                    )

                    LudoAdminOverlay(
                        isAdmin = isAdmin,
                        adminSettings = adminSettings,
                        allowCustomDiceForAll = meta?.allowCustomDiceForAll == true,
                        isMatchFinished = isMatchFinished,
                        mySeat = mySeat,
                        isMyRollPhase = isMyRollPhase,
                        orderedPlayers = orderedPlayers,
                        queuedDiceFlow = queuedDiceFlow,
                        isAdminDockExpandedFlow = isAdminDockExpandedFlow,
                        adminOverridesFlow = adminOverridesFlow,
                        onQueueDice = onQueueDice,
                        onDirectRollDice = { face -> onRollDice(face) },
                        onCloseAdminDock = onCloseAdminDock,
                        onToggleAutoLucky = onToggleAdminAutoLucky,
                        onToggleTokenShield = onToggleAdminTokenShield,
                        onToggleNoTripleSix = onToggleAdminNoTripleSix,
                        onSetOpponentNextDice = onSetOpponentNextDice,
                        onForceUnlockToken = onForceUnlockAdminToken,
                        onGrantExtraTurn = onGrantAdminExtraTurn,
                        onJumpTokenHome = onJumpAdminTokenHome,
                        onPanicPlayNormal = onPanicPlayNormal,
                        embeddedInSidePane = true
                    )
                }
            }
        } else if (boardTheme == LudoBoardTheme.CLASSIC_ARENA && !boardState.isSixPlayerBoard) {
            // Dedicated Full-Width Center-Dice Classic Arena Layout (matches reference panel)
            // Completely decoupled from IME so opening in-game chat NEVER resizes or lags the 15x15 board!
            val latestRollCallout = rollCalloutBySeat.values.firstOrNull()
            val firstBaseUnlockIdx = remember(isMyMovePhase, validTokenIndices, game.diceValue, effectiveSeat, game.tokens) {
                if (isMyMovePhase && !isMatchFinished && effectiveSeat != null && game.diceValue == 6) {
                    val seatTokens = game.tokensForSeat(effectiveSeat)
                    validTokenIndices.firstOrNull { idx ->
                        seatTokens.getOrElse(idx) { LudoEngine.BASE_STEP } == LudoEngine.BASE_STEP
                    }
                } else {
                    null
                }
            }

            val classicTitleLabel = when {
                isFullSandbox -> "LUDO · SANDBOX"
                isLocalTestMode -> "LUDO · SOLO"
                else -> "LUDO · ${orderedPlayers.size.coerceAtLeast(2)}P"
            }
            val classicOverflowActions = remember(
                isLocalTestMode,
                showAdminTopTrigger,
                isRoomHost,
                isMatchFinished
            ) {
                buildList {
                    if (isRoomHost && !isMatchFinished) {
                        add(
                            GameOverflowAction(
                                id = "manage_players",
                                label = "Manage Players",
                                icon = Icons.Rounded.Groups,
                                onClick = {
                                    dismissAllLudoSheets()
                                    showHostPlayersDialog = true
                                }
                            )
                        )
                    }
                    if (showAdminTopTrigger) {
                        add(
                            GameOverflowAction(
                                id = "admin_dock",
                                label = "Dice Controls",
                                icon = Icons.Rounded.AutoAwesome,
                                onClick = onToggleAdminDock
                            )
                        )
                    }
                    if (isLocalTestMode && onRestartLocalMatch != null) {
                        add(
                            GameOverflowAction(
                                id = "restart_solo",
                                label = "Restart Match",
                                icon = Icons.Rounded.Refresh,
                                onClick = onRestartLocalMatch
                            )
                        )
                    }
                    add(
                        GameOverflowAction(
                            id = "mode_rules",
                            label = "Mode Rules",
                            icon = Icons.Rounded.Info,
                            onClick = {
                                dismissAllLudoSheets()
                                showModeRulesSheet = true
                            }
                        )
                    )
                    add(
                        GameOverflowAction(
                            id = "minimize_to_chats",
                            label = "Minimize",
                            icon = Icons.AutoMirrored.Rounded.Reply,
                            onClick = onMinimizeToChats
                        )
                    )
                }
            }

            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .safeCutoutTopPadding()
                        .height(56.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GameTopBar(
                        titleLabel = classicTitleLabel,
                        voiceChannelId = ludoVoiceChannelId,
                        voicePlayers = voicePlayers,
                        isSoloMode = isLocalTestMode,
                        roomDjState = roomDjState,
                        djPalette = djPalette,
                        isOnDarkSurface = true,
                        soundEnabled = !isMuted,
                        hapticsEnabled = hapticsEnabled,
                        unreadChatCount = unreadChatCount,
                        isAnyoneTypingInChat = chatPresence.isAnyoneTyping,
                        inChatCount = chatPresence.inChatCount,
                        onBack = handleRequestLeave,
                        onJoinVoice = handleJoinLudoVoice,
                        onOpenVoiceSheet = {
                            dismissAllLudoSheets()
                            if (isChatExpandedNow) onToggleChatExpanded()
                            showVoiceControlSheet = true
                        },
                        onOpenRoomDj = {
                            dismissAllLudoSheets()
                            if (isChatExpandedNow) onToggleChatExpanded()
                            showRoomDjSheet = true
                        },
                        onOpenChat = {
                            dismissAllLudoSheets()
                            onToggleChatExpanded()
                        },
                        onOpenTheme = {
                            dismissAllLudoSheets()
                            if (isChatExpandedNow) onToggleChatExpanded()
                            showThemePicker = true
                        },
                        onToggleSound = onToggleMute,
                        onToggleHaptics = { FeedbackManager.setHapticsEnabled(!hapticsEnabled) },
                        extraOverflowActions = classicOverflowActions,
                        onLeaveMatch = handleRequestLeave,
                        applyCutoutPadding = false,
                        modifier = Modifier.weight(1f)
                    )
                }

                LudoClassicArenaPanel(
                    boardState = boardState,
                    game = game,
                    mySeat = effectiveSeat,
                    mySeatCorner = mySeatCorner,
                    isMyRollPhase = isMyRollPhase,
                    isMyMovePhase = isMyMovePhase,
                    validTokenIndices = validTokenIndices,
                    isMatchFinished = isMatchFinished,
                    isChatExpanded = isChatExpanded,
                    unreadChatCount = unreadChatCount,
                    reactionBubbles = reactionBubbles,
                    shieldedSeats = adminOverrides.shieldedSeats,
                    isInVoice = isInThisLudoVoice,
                    isLocalVoiceMuted = isInThisLudoVoice && voiceState.isMuted,
                    tumblingSeat = tumblingSeat,
                    tumblingDisplayFace = tumblingDisplayFace,
                    lastAnimatedRollId = lastAnimatedRollId,
                    lastRolledFaceBySeat = lastRolledFaceBySeat,
                    rollCalloutBySeat = rollCalloutBySeat,
                    diceTumbleUntilElapsedMs = diceTumbleUntilElapsedMs,
                    diceTumbleDurationMs = if (tumblingIsFast) 240 else 480,
                    onMotionChanged = onBoardMotionChanged,
                    onRollDice = { onRollDice(null) },
                    onTokenTapped = onTokenTapped,
                    onToggleChatExpanded = {
                        dismissAllLudoSheets()
                        onToggleChatExpanded()
                    },
                    onSendBoardReaction = onSendBoardReaction,
                    onSendSoundboardSting = onSendSoundboardSting,
                    onBubbleTapped = handleBubbleTapped,
                    isRoomHost = isRoomHost,
                    onTapPlayer = handleTapLudoPlayer,
                    twoTapConfirm = twoTapConfirm,
                    showColorblindShapes = showColorblindShapes,
                    onActivateReadyCard = onActivateReadyCard,
                    onChooseTwinDie = onChooseTwinDie,
                    onApplyNudge = onApplyNudge,
                    statusTickerContent = {
                        LudoOutOfBoardStatusTicker(
                            boardState = boardState,
                            boardTheme = boardTheme,
                            game = game,
                            mySeat = effectiveSeat,
                            visualTurnSeat = visualTurnSeat,
                            isMyRollPhase = isMyRollPhase,
                            isMyMovePhase = isMyMovePhase,
                            validTokenIndices = validTokenIndices,
                            isMatchFinished = isMatchFinished,
                            tumblingSeat = tumblingSeat,
                            latestRollCallout = latestRollCallout,
                            firstBaseUnlockIdx = firstBaseUnlockIdx,
                            onRetryDice = { onRollDice(null) },
                            onQuickUnlock = onTokenTapped,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp)
                        )
                    },
                    adminOverlayContent = {
                        LudoAdminOverlay(
                            isAdmin = isAdmin,
                            adminSettings = adminSettings,
                            allowCustomDiceForAll = meta?.allowCustomDiceForAll == true,
                            isMatchFinished = isMatchFinished,
                            mySeat = mySeat,
                            isMyRollPhase = isMyRollPhase,
                            orderedPlayers = orderedPlayers,
                            queuedDiceFlow = queuedDiceFlow,
                            isAdminDockExpandedFlow = isAdminDockExpandedFlow,
                            adminOverridesFlow = adminOverridesFlow,
                            onQueueDice = onQueueDice,
                            onDirectRollDice = { face -> onRollDice(face) },
                            onCloseAdminDock = onCloseAdminDock,
                            onToggleAutoLucky = onToggleAdminAutoLucky,
                            onToggleTokenShield = onToggleAdminTokenShield,
                            onToggleNoTripleSix = onToggleAdminNoTripleSix,
                            onSetOpponentNextDice = onSetOpponentNextDice,
                            onForceUnlockToken = onForceUnlockAdminToken,
                            onGrantExtraTurn = onGrantAdminExtraTurn,
                            onJumpTokenHome = onJumpAdminTokenHome,
                            onPanicPlayNormal = onPanicPlayNormal,
                            embeddedInSidePane = true,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            // Modern Compact Floating Room Chat Sheet with live Typing & In Chat presence
            if (isChatExpandedNow) {
                val liveLudoMessages by chatMessagesFlow.collectAsStateWithLifecycle()
                val modernMessages = remember(liveLudoMessages, orderedPlayers) {
                    val playersByUid = orderedPlayers.associateBy { it.uid }
                    liveLudoMessages.map { m ->
                        val sender = playersByUid[m.senderUid]
                        val accentHex = when (m.seat) {
                            0 -> "#EF4444"
                            1 -> "#22C55E"
                            2 -> "#EAB308"
                            3 -> "#3B82F6"
                            4 -> "#A855F7"
                            5 -> "#F97316"
                            else -> "#34D399"
                        }
                        val rawStickerOrUrl = if (m.isStickerOrGif) m.resolvedStickerOrMediaUrl else ""
                        val isRemoteUrl = rawStickerOrUrl.startsWith("http://") || rawStickerOrUrl.startsWith("https://")
                        ModernRoomChatMessage(
                            id = m.id,
                            senderUid = m.senderUid,
                            senderName = m.senderName.ifBlank { sender?.handle ?: "Player" },
                            text = if (m.isStickerOrGif) "" else m.text,
                            stickerId = if (m.isStickerOrGif && !isRemoteUrl) rawStickerOrUrl.removePrefix("sticker://") else "",
                            mediaUrl = if (isRemoteUrl) rawStickerOrUrl else "",
                            timestampMs = m.ts,
                            isSystem = false,
                            accentColorHex = accentHex,
                            photoUrl = sender?.photoUrl.orEmpty(),
                            replyToSenderName = m.replyToSender,
                            replyToText = m.replyToPreview
                        )
                    }
                }
                ModernRoomChatSheet(
                    messages = modernMessages,
                    currentUserId = myPlayer?.uid ?: currentUserId,
                    quickTaunts = listOf("Roll a 6! 🎲", "Safe zone!", "Gotcha! 💥", "So close!", "GG!"),
                    presenceSnapshot = chatPresence,
                    subtitleOverride = if (isFullSandbox) "Sandbox" else if (isLocalTestMode) "Solo Arena" else null,
                    playerCount = orderedPlayers.size.coerceAtLeast(2),
                    onDraftChanged = { chatPresenceManager?.onDraftChanged(it) },
                    onClearTyping = { chatPresenceManager?.clearTyping() },
                    onSetInChat = { chatPresenceManager?.setInChat(it) },
                    replyTargetLabel = activeReplyTarget?.senderName,
                    replyTargetSnippet = activeReplyTarget?.text?.ifBlank {
                        when {
                            activeReplyTarget?.resolvedStickerOrMediaUrl?.startsWith("http", ignoreCase = true) == true -> "GIF"
                            activeReplyTarget?.isStickerOrGif == true -> "Sticker"
                            else -> ""
                        }
                    },
                    onCancelReply = { activeReplyTarget = null },
                    onMessageTapForReply = { tapped ->
                        activeReplyTarget = liveLudoMessages.firstOrNull { it.id == tapped.id }
                    },
                    onSendMessage = { txt ->
                        val rt = activeReplyTarget
                        onSendChatMessageWithReply(
                            txt,
                            rt?.senderName.orEmpty(),
                            rt?.text.orEmpty()
                        )
                        activeReplyTarget = null
                    },
                    onSendGif = { media ->
                        val rt = activeReplyTarget
                        onSendChatMessageWithReply(
                            media,
                            rt?.senderName.orEmpty(),
                            rt?.text.orEmpty()
                        )
                        activeReplyTarget = null
                    },
                    gifUploadChatId = "ludo_chat",
                    onDismiss = {
                        activeReplyTarget = null
                        onToggleChatExpanded()
                    },
                    sheetTestTag = "ludo_chat_sheet_tablet"
                )
            }
        } else {
            // Portrait / Compact Phone & Split-Window Mode (Royal Classic / Obsidian Neon / Emerald Parlor):
            // Strict non-overlapping Scaffold with NO imePadding() on bottomBar so opening the chat keyboard
            // NEVER shrinks or re-measures the 15x15 LudoBoardCanvas!
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    val portraitTitleLabel = when {
                        isFullSandbox -> "LUDO · SANDBOX"
                        isLocalTestMode -> "LUDO · SOLO"
                        else -> "LUDO · ${orderedPlayers.size.coerceAtLeast(2)}P"
                    }
                    val portraitOverflowActions = remember(
                        isLocalTestMode,
                        showAdminTopTrigger,
                        isRoomHost,
                        isMatchFinished
                    ) {
                        buildList {
                            if (isRoomHost && !isMatchFinished) {
                                add(
                                    GameOverflowAction(
                                        id = "manage_players",
                                        label = "Manage Players",
                                        icon = Icons.Rounded.Groups,
                                        onClick = {
                                            dismissAllLudoSheets()
                                            showHostPlayersDialog = true
                                        }
                                    )
                                )
                            }
                            if (showAdminTopTrigger) {
                                add(
                                    GameOverflowAction(
                                        id = "admin_dock",
                                        label = "Dice Controls",
                                        icon = Icons.Rounded.AutoAwesome,
                                        onClick = onToggleAdminDock
                                    )
                                )
                            }
                            if (isLocalTestMode && onRestartLocalMatch != null) {
                                add(
                                    GameOverflowAction(
                                        id = "restart_solo",
                                        label = "Restart Match",
                                        icon = Icons.Rounded.Refresh,
                                        onClick = onRestartLocalMatch
                                    )
                                )
                            }
                            add(
                                GameOverflowAction(
                                    id = "mode_rules",
                                    label = "Mode Rules",
                                    icon = Icons.Rounded.Info,
                                    onClick = {
                                        dismissAllLudoSheets()
                                        showModeRulesSheet = true
                                    }
                                )
                            )
                            add(
                                GameOverflowAction(
                                    id = "minimize_to_chats",
                                    label = "Minimize",
                                    icon = Icons.AutoMirrored.Rounded.Reply,
                                    onClick = onMinimizeToChats
                                )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .safeCutoutTopPadding()
                            .height(56.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GameTopBar(
                            titleLabel = portraitTitleLabel,
                            voiceChannelId = ludoVoiceChannelId,
                            voicePlayers = voicePlayers,
                            isSoloMode = isLocalTestMode,
                            roomDjState = roomDjState,
                            djPalette = djPalette,
                            isOnDarkSurface = true,
                            soundEnabled = !isMuted,
                            hapticsEnabled = hapticsEnabled,
                            unreadChatCount = unreadChatCount,
                            isAnyoneTypingInChat = chatPresence.isAnyoneTyping,
                            inChatCount = chatPresence.inChatCount,
                            onBack = handleRequestLeave,
                            onJoinVoice = handleJoinLudoVoice,
                            onOpenVoiceSheet = {
                                dismissAllLudoSheets()
                                if (isChatExpandedNow) onToggleChatExpanded()
                                showVoiceControlSheet = true
                            },
                            onOpenRoomDj = {
                                dismissAllLudoSheets()
                                if (isChatExpandedNow) onToggleChatExpanded()
                                showRoomDjSheet = true
                            },
                            onOpenChat = {
                                dismissAllLudoSheets()
                                onToggleChatExpanded()
                            },
                            onOpenTheme = {
                                dismissAllLudoSheets()
                                if (isChatExpandedNow) onToggleChatExpanded()
                                showThemePicker = true
                            },
                            onToggleSound = onToggleMute,
                            onToggleHaptics = { FeedbackManager.setHapticsEnabled(!hapticsEnabled) },
                            extraOverflowActions = portraitOverflowActions,
                            onLeaveMatch = handleRequestLeave,
                            applyCutoutPadding = false,
                            modifier = Modifier.weight(1f)
                        )
                    }
                },
                bottomBar = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                    ) {
                        // Expanded Admin Dice Dock / Party Custom Dice Strip pushes the weighted board up cleanly
                        LudoAdminOverlay(
                            isAdmin = isAdmin,
                            adminSettings = adminSettings,
                            allowCustomDiceForAll = meta?.allowCustomDiceForAll == true,
                            isMatchFinished = isMatchFinished,
                            mySeat = mySeat,
                            isMyRollPhase = isMyRollPhase,
                            orderedPlayers = orderedPlayers,
                            queuedDiceFlow = queuedDiceFlow,
                            isAdminDockExpandedFlow = isAdminDockExpandedFlow,
                            adminOverridesFlow = adminOverridesFlow,
                            onQueueDice = onQueueDice,
                            onDirectRollDice = { face -> onRollDice(face) },
                            onCloseAdminDock = onCloseAdminDock,
                            onToggleAutoLucky = onToggleAdminAutoLucky,
                            onToggleTokenShield = onToggleAdminTokenShield,
                            onToggleNoTripleSix = onToggleAdminNoTripleSix,
                            onSetOpponentNextDice = onSetOpponentNextDice,
                            onForceUnlockToken = onForceUnlockAdminToken,
                            onGrantExtraTurn = onGrantAdminExtraTurn,
                            onJumpTokenHome = onJumpAdminTokenHome,
                            onPanicPlayNormal = onPanicPlayNormal,
                            embeddedInSidePane = true,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )

                        LudoInGameChatBottomBar(
                            chatMessagesFlow = chatMessagesFlow,
                            isChatExpandedFlow = isChatExpandedFlow,
                            unreadCountFlow = unreadCountFlow,
                            onToggleExpanded = onToggleChatExpanded,
                            onSendQuickReaction = onSendQuickReaction,
                            onSendBoardReaction = onSendBoardReaction,
                            onSendSoundboardSting = onSendSoundboardSting
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            ) { innerPadding ->
                if (boardState.isSixPlayerBoard) {
                    val latestRollCallout = rollCalloutBySeat.values.firstOrNull()
                    val firstBaseUnlockIdx = remember(isMyMovePhase, validTokenIndices, game.diceValue, effectiveSeat, game.tokens) {
                        if (isMyMovePhase && !isMatchFinished && effectiveSeat != null && game.diceValue == 6) {
                            val seatTokens = game.tokensForSeat(effectiveSeat)
                            validTokenIndices.firstOrNull { idx ->
                                seatTokens.getOrElse(idx) { LudoEngine.BASE_STEP } == LudoEngine.BASE_STEP
                            }
                        } else null
                    }
                    LudoSixPlayerArenaContent(
                        boardState = boardState,
                        boardTheme = boardTheme,
                        game = game,
                        mySeat = effectiveSeat,
                        isMyRollPhase = isMyRollPhase,
                        isMyMovePhase = isMyMovePhase,
                        validTokenIndices = validTokenIndices,
                        isMatchFinished = isMatchFinished,
                        isFullSandbox = isFullSandbox,
                        isRoomHost = isRoomHost,
                        effectiveUid = effectiveUid,
                        isInVoice = isInThisLudoVoice,
                        tumblingSeat = tumblingSeat,
                        tumblingDisplayFace = tumblingDisplayFace,
                        lastAnimatedRollId = lastAnimatedRollId,
                        lastRolledFaceBySeat = lastRolledFaceBySeat,
                        diceTumbleUntilElapsedMs = diceTumbleUntilElapsedMs,
                        diceTumbleDurationMs = if (tumblingIsFast) 240 else 480,
                        pauseIdleAnimations = isChatExpanded,
                        maxHudWidth = 580.dp,
                        onMotionChanged = onBoardMotionChanged,
                        onRollDice = { onRollDice(null) },
                        onDirectRollDice = { face -> onRollDice(face) },
                        onTokenTapped = onTokenTapped,
                        onTapPlayer = handleTapLudoPlayer,
                        twoTapConfirm = twoTapConfirm,
                        showColorblindShapes = showColorblindShapes,
                        onActivateReadyCard = onActivateReadyCard,
                        onChooseTwinDie = onChooseTwinDie,
                        onApplyNudge = onApplyNudge,
                        statusTickerContent = {
                            LudoOutOfBoardStatusTicker(
                                boardState = boardState,
                                boardTheme = boardTheme,
                                game = game,
                                mySeat = effectiveSeat,
                                visualTurnSeat = visualTurnSeat,
                                isMyRollPhase = isMyRollPhase,
                                isMyMovePhase = isMyMovePhase,
                                validTokenIndices = validTokenIndices,
                                isMatchFinished = isMatchFinished,
                                tumblingSeat = tumblingSeat,
                                latestRollCallout = latestRollCallout,
                                firstBaseUnlockIdx = firstBaseUnlockIdx,
                                onRetryDice = { onRollDice(null) },
                                onQuickUnlock = onTokenTapped,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 580.dp)
                                    .padding(horizontal = 4.dp)
                            )
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    )
                } else {
                    LudoArenaContent(
                        boardState = boardState,
                        boardTheme = boardTheme,
                        game = game,
                        mySeat = effectiveSeat,
                        mySeatCorner = mySeatCorner,
                        showColorblindShapes = showColorblindShapes,
                        twoTapConfirm = twoTapConfirm,
                        isMyRollPhase = isMyRollPhase,
                        isMyMovePhase = isMyMovePhase,
                        validTokenIndices = validTokenIndices,
                        isMatchFinished = isMatchFinished,
                        isAdmin = isAdmin,
                        adminSettings = adminSettings,
                        isFullSandbox = isFullSandbox,
                        isRoomHost = isRoomHost,
                        effectiveUid = effectiveUid,
                        reactionBubbles = reactionBubbles,
                        shieldedSeats = adminOverrides.shieldedSeats,
                        isInVoice = isInThisLudoVoice,
                        isLocalVoiceMuted = isInThisLudoVoice && voiceState.isMuted,
                        tumblingSeat = tumblingSeat,
                        tumblingDisplayFace = tumblingDisplayFace,
                        lastAnimatedRollId = lastAnimatedRollId,
                        lastRolledFaceBySeat = lastRolledFaceBySeat,
                        rollCalloutBySeat = rollCalloutBySeat,
                        diceTumbleUntilElapsedMs = diceTumbleUntilElapsedMs,
                        diceTumbleDurationMs = if (tumblingIsFast) 240 else 480,
                        visualTurnSeat = visualTurnSeat,
                        onMotionChanged = onBoardMotionChanged,
                        isNoirDark = chatColors.isNoirDark,
                        pauseIdleAnimations = isChatExpanded,
                        maxHudWidth = 580.dp,
                        onToggleAdminDock = onToggleAdminDock,
                        onRollDice = { onRollDice(null) },
                        onDirectRollDice = { face -> onRollDice(face) },
                        onTokenTapped = onTokenTapped,
                        onBubbleTapped = handleBubbleTapped,
                        onTapPlayer = handleTapLudoPlayer,
                        chatPresence = chatPresence,
                        onActivateReadyCard = onActivateReadyCard,
                        onChooseTwinDie = onChooseTwinDie,
                        onApplyNudge = onApplyNudge,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(horizontal = 2.dp)
                    )
                }
            }

            // Modern Compact Floating Room Chat Sheet with live Typing & In Chat presence
            if (isChatExpandedNow) {
                val liveLudoMessages by chatMessagesFlow.collectAsStateWithLifecycle()
                val modernMessages = remember(liveLudoMessages, orderedPlayers) {
                    val playersByUid = orderedPlayers.associateBy { it.uid }
                    liveLudoMessages.map { m ->
                        val sender = playersByUid[m.senderUid]
                        val accentHex = when (m.seat) {
                            0 -> "#EF4444"
                            1 -> "#22C55E"
                            2 -> "#EAB308"
                            3 -> "#3B82F6"
                            4 -> "#A855F7"
                            5 -> "#F97316"
                            else -> "#34D399"
                        }
                        val rawStickerOrUrl = if (m.isStickerOrGif) m.resolvedStickerOrMediaUrl else ""
                        val isRemoteUrl = rawStickerOrUrl.startsWith("http://") || rawStickerOrUrl.startsWith("https://")
                        ModernRoomChatMessage(
                            id = m.id,
                            senderUid = m.senderUid,
                            senderName = m.senderName.ifBlank { sender?.handle ?: "Player" },
                            text = if (m.isStickerOrGif) "" else m.text,
                            stickerId = if (m.isStickerOrGif && !isRemoteUrl) rawStickerOrUrl.removePrefix("sticker://") else "",
                            mediaUrl = if (isRemoteUrl) rawStickerOrUrl else "",
                            timestampMs = m.ts,
                            isSystem = false,
                            accentColorHex = accentHex,
                            photoUrl = sender?.photoUrl.orEmpty(),
                            replyToSenderName = m.replyToSender,
                            replyToText = m.replyToPreview
                        )
                    }
                }
                ModernRoomChatSheet(
                    messages = modernMessages,
                    currentUserId = myPlayer?.uid ?: currentUserId,
                    quickTaunts = listOf("Roll a 6! 🎲", "Safe zone!", "Gotcha! 💥", "So close!", "GG!"),
                    presenceSnapshot = chatPresence,
                    subtitleOverride = if (isFullSandbox) "Sandbox" else if (isLocalTestMode) "Solo Arena" else null,
                    playerCount = orderedPlayers.size.coerceAtLeast(2),
                    onDraftChanged = { chatPresenceManager?.onDraftChanged(it) },
                    onClearTyping = { chatPresenceManager?.clearTyping() },
                    onSetInChat = { chatPresenceManager?.setInChat(it) },
                    replyTargetLabel = activeReplyTarget?.senderName,
                    replyTargetSnippet = activeReplyTarget?.text?.ifBlank {
                        when {
                            activeReplyTarget?.resolvedStickerOrMediaUrl?.startsWith("http", ignoreCase = true) == true -> "GIF"
                            activeReplyTarget?.isStickerOrGif == true -> "Sticker"
                            else -> ""
                        }
                    },
                    onCancelReply = { activeReplyTarget = null },
                    onMessageTapForReply = { tapped ->
                        activeReplyTarget = liveLudoMessages.firstOrNull { it.id == tapped.id }
                    },
                    onSendMessage = { txt ->
                        val rt = activeReplyTarget
                        onSendChatMessageWithReply(
                            txt,
                            rt?.senderName.orEmpty(),
                            rt?.text.orEmpty()
                        )
                        activeReplyTarget = null
                    },
                    onSendGif = { media ->
                        val rt = activeReplyTarget
                        onSendChatMessageWithReply(
                            media,
                            rt?.senderName.orEmpty(),
                            rt?.text.orEmpty()
                        )
                        activeReplyTarget = null
                    },
                    gifUploadChatId = "ludo_chat",
                    onDismiss = {
                        activeReplyTarget = null
                        onToggleChatExpanded()
                    },
                    sheetTestTag = "ludo_chat_sheet"
                )
            }
        }

        // Non-blocking slim Reconnecting pill on transient RTDB blips (keeps live board intact)
        if (!isLocalTestMode && boardState.isReconnecting && boardState.debugBanner == null) {
            Surface(
                onClick = onRetryRoom,
                shape = CircleShape,
                color = Color(0xEE1A1A26),
                border = BorderStroke(1.2.dp, NoirGradientAmber.copy(alpha = 0.85f)),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .safeCutoutTopPadding(extraTop = 60.dp)
                    .testTag("ludo_reconnecting_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NothingMatrixLoader(sizeDp = 14.dp)
                    Text(
                        text = "Reconnecting… Tap to refresh",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }
            }
        }

        // Non-destructive top debug banner on any RTDB read/write error (keeps player inside match)
        if (!isLocalTestMode && boardState.debugBanner != null) {
            CopyableErrorBanner(
                message = boardState.debugBanner,
                title = "Ludo RTDB Sync Warning",
                onDismiss = onDismissDebugBanner,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .safeCutoutTopPadding(extraTop = 60.dp)
                    .widthIn(max = 560.dp)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("ludo_game_debug_banner")
            )
        }

        // Floating opt-in Agora video bubbles overlay (renders nothing when nobody has camera ON)
        com.example.video.GameVideoBubblesOverlay(
            gameKey = "ludo",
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

        // Mid-match Live Board Theme Picker Overlay (rendered above video bubbles)
        if (showThemePicker) {
            LudoBoardThemePickerOverlay(
                selectedTheme = boardTheme,
                onSelectTheme = { picked ->
                    FeedbackManager.playUiTap()
                    LudoBoardThemePrefs.setTheme(picked)
                },
                onDismiss = { showThemePicker = false }
            )
        }

        if (showModeRulesSheet) {
            LudoModeRulesSheet(
                activeRules = activeRules,
                onDismiss = { showModeRulesSheet = false }
            )
        }

        // Single-sheet modal hygiene: only one sheet active at a time
        if (showRoomDjSheet) {
            RoomDjSheet(
                djUsername = myPlayer?.username?.ifBlank { myPlayer.displayName } ?: "Player",
                roomDjState = if (isInThisLudoVoice) roomDjState else null,
                palette = djPalette,
                onDismiss = { showRoomDjSheet = false }
            )
        } else if (showVoiceControlSheet && ludoVoiceChannelId != null) {
            GameVoiceControlSheet(
                channelId = ludoVoiceChannelId,
                players = voicePlayers,
                isRoomHost = isRoomHost,
                onDismiss = { showVoiceControlSheet = false },
                onRemovePlayer = if (isRoomHost && !isMatchFinished) {
                    { vp ->
                        showVoiceControlSheet = false
                        pendingRemovePlayer = boardState.playerByUid(vp.uid)
                    }
                } else null
            )
        } else {
            selectedPlayerForAction?.let { target ->
                GamePlayerActionSheet(
                    player = target,
                    channelId = ludoVoiceChannelId,
                    isInVoice = isInThisLudoVoice,
                    isRoomHost = isRoomHost,
                    onJoinVoice = if (!isLocalTestMode) handleJoinLudoVoice else null,
                    onRemovePlayer = if (isRoomHost && !isMatchFinished && !target.isSelf) {
                        { vp -> pendingRemovePlayer = boardState.playerByUid(vp.uid) }
                    } else null,
                    onDismiss = { selectedPlayerForAction = null }
                )
            }
        }

        // Non-blocking 1.3s drama pill overlay (fade + scale, zero board tap interception)
        val dramaTextNow = activeDramaBanner
        AnimatedVisibility(
            visible = !dramaTextNow.isNullOrBlank(),
            enter = if (reducedMotion) EnterTransition.None else fadeIn(tween(150)) + scaleIn(initialScale = 0.86f, animationSpec = spring(dampingRatio = 0.72f, stiffness = 580f)),
            exit = if (reducedMotion) ExitTransition.None else fadeOut(tween(180)) + scaleOut(targetScale = 0.90f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .safeCutoutTopPadding(extraTop = 64.dp)
                .zIndex(60f)
        ) {
            if (!dramaTextNow.isNullOrBlank()) {
                val isRed = dramaTextNow.contains("CUT", ignoreCase = true) ||
                    dramaTextNow.contains("DOUBLE 6", ignoreCase = true) ||
                    dramaTextNow.contains("EXACT", ignoreCase = true)
                ArenaDramaPill(
                    text = dramaTextNow,
                    isAccentRed = isRed
                )
            }
        }

        // Match Result Overlay (Token F reveal, static under reduced motion)
        AnimatedVisibility(
            visible = isMatchFinished && victoryWaveStage >= 2,
            enter = if (reducedMotion) EnterTransition.None else fadeIn(tween(150)),
            exit = if (reducedMotion) ExitTransition.None else fadeOut(tween(140))
        ) {
            LudoVictoryOverlay(
                boardState = boardState,
                boardTheme = boardTheme,
                rivalryBadgeText = rivalryBadgeText,
                isLocalWinner = isLocalWinner,
                onRematch = onRematch,
                onExit = handleExplicitLeaveRoom
            )
        }

        // Warm audio mixer on room entry so dice & soundboard reactions trigger with 0ms latency
        LaunchedEffect(Unit) {
            FeedbackManager.warmUpAudioMixer()
        }

        // Animated Floating Mini Soundboard Sting Pill (synced to clip duration with rhythmic emoji pulse)
        var lastSoundboardEvent by remember { mutableStateOf<LudoSoundboardEvent?>(null) }
        if (activeSoundboardEvent != null) {
            lastSoundboardEvent = activeSoundboardEvent
        }
        AnimatedVisibility(
            visible = activeSoundboardEvent != null,
            enter = fadeIn(tween(110)) + slideInVertically(tween(150)) { -it / 2 } + scaleIn(initialScale = 0.84f, animationSpec = tween(140)),
            exit = fadeOut(tween(160)) + slideOutVertically(tween(160)) { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .safeCutoutTopPadding(extraTop = 58.dp)
        ) {
            val ev = activeSoundboardEvent ?: lastSoundboardEvent
            val sting = ev?.let { LudoSoundboardSting.fromKey(it.stingKey) }
            if (ev != null && sting != null) {
                val stingPulseTransition = rememberInfiniteTransition(label = "ludo_sting_emoji_pulse")
                val emojiBounceState = stingPulseTransition.animateFloat(
                    initialValue = 0.96f,
                    targetValue = 1.18f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(240, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "ludo_sting_emoji_scale"
                )
                Surface(
                    shape = CircleShape,
                    color = Color(0xF0151828),
                    border = BorderStroke(1.2.dp, Color(0xFFFFD54F).copy(alpha = 0.85f)),
                    shadowElevation = 10.dp,
                    modifier = Modifier.testTag("ludo_soundboard_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = sting.emoji,
                            fontSize = 15.sp,
                            modifier = Modifier.graphicsLayer {
                                val s = emojiBounceState.value
                                scaleX = s
                                scaleY = s
                            }
                        )
                        Text(
                            text = "@${ev.username.ifBlank { "Player" }} · ${sting.label}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp
                            ),
                            color = Color(0xFFFFE58F),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Non-blocking 3-wave physics-based Victory Confetti Cannon (ZERO pointer consumption!)
        if (victoryWaveStage >= 1 && isMatchFinished) {
            com.example.games.VictoryConfettiCannon(
                triggerKey = "ludo_${diceRoomKey}_${game.finishOrder.joinToString(",")}",
                style = com.example.games.ConfettiStyle.LUDO,
                isBigWin = isLocalWinner || isLocalTestMode,
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    if (showHostPlayersDialog && isRoomHost) {
        LudoHostPlayersDialog(
            players = orderedPlayers,
            hostUid = meta?.hostUid.orEmpty(),
            boardTheme = boardTheme,
            onRequestRemove = { target ->
                showHostPlayersDialog = false
                pendingRemovePlayer = target
            },
            onDismiss = { showHostPlayersDialog = false }
        )
    }

    pendingRemovePlayer?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingRemovePlayer = null },
            title = { Text("Remove ${target.handle} from this match?") },
            text = {
                Text("Their pieces will vanish from the board, their seat will show Left, and they will not be able to rejoin.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRemovePlayer = null
                        onRemovePlayer(target.uid)
                    },
                    modifier = Modifier.testTag("ludo_confirm_remove_player_button")
                ) {
                    Text(
                        text = "Remove",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemovePlayer = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showLeaveConfirm) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirm = false },
            title = { Text(stringResource(R.string.ludo_leave_confirm_title)) },
            text = { Text(stringResource(R.string.ludo_leave_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveConfirm = false
                        handleExplicitLeaveRoom()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.ludo_leave_room),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveConfirm = false }) {
                    Text(stringResource(R.string.profile_reauth_cancel))
                }
            }
        )
    }
}

@Composable
internal fun LudoTopBarDiceStatsButton(
    onClick: () -> Unit,
    isOnDarkSurface: Boolean = MorganTheme.colors.isDark,
    modifier: Modifier = Modifier
) {
    val tokens = com.example.ui.theme.nothingTokensFor(isOnDarkSurface, MorganTheme.appearanceStudio.accentMode)
    IconButton(
        onClick = {
            FeedbackManager.playUiTap()
            onClick()
        },
        modifier = modifier.testTag("top_bar_dice_fairness_button")
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(tokens.surfaceGlass)
                .border(0.9.dp, tokens.hairline, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Casino,
                contentDescription = "Dice fairness & roll log",
                tint = tokens.inkPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun LudoRoomStatusPlaceholder(
    roomCode: String,
    isLoading: Boolean,
    errorMessage: String?,
    onMinimizeToChats: () -> Unit,
    onRetry: () -> Unit,
    onBackToLobby: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onMinimizeToChats,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("ludo_placeholder_minimize_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.chats_back_desc),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            if (roomCode.isNotBlank()) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(
                        text = roomCode,
                        style = MaterialTheme.typography.labelMedium.withTabularDigits().copy(
                            fontFamily = GeistMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (isLoading) {
                        NothingMatrixLoader(
                            sizeDp = 40.dp,
                            modifier = Modifier.testTag("ludo_room_loading_spinner")
                        )
                        Text(
                            text = if (roomCode.isNotBlank()) {
                                "Loading room $roomCode…"
                            } else {
                                "Loading Ludo match…"
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Syncing board state and players from Firebase Realtime Database.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = errorMessage ?: "Unable to load room $roomCode.",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("ludo_room_error_message")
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
                                    .testTag("ludo_error_back_lobby_button")
                            ) {
                                Text("Back to Lobby")
                            }
                            Button(
                                onClick = onRetry,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("ludo_error_retry_button")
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
            }
        }
    }
}



@Composable
private fun LudoArenaContent(
    boardState: LudoBoardUiState,
    boardTheme: LudoBoardTheme,
    game: LudoGameState,
    mySeat: Int?,
    mySeatCorner: Int,
    isMyRollPhase: Boolean,
    isMyMovePhase: Boolean,
    validTokenIndices: List<Int>,
    isMatchFinished: Boolean,
    isAdmin: Boolean,
    adminSettings: AdminSettings,
    isFullSandbox: Boolean,
    isRoomHost: Boolean = false,
    effectiveUid: String = "",
    reactionBubbles: Map<Int, LudoReactionBubble>,
    shieldedSeats: Set<Int>,
    isInVoice: Boolean = false,
    isLocalVoiceMuted: Boolean = false,
    tumblingSeat: Int? = null,
    tumblingDisplayFace: Int = 1,
    lastAnimatedRollId: Long = 0L,
    lastRolledFaceBySeat: Map<Int, Int> = emptyMap(),
    rollCalloutBySeat: Map<Int, LudoDiceCallout> = emptyMap(),
    diceTumbleUntilElapsedMs: Long = 0L,
    diceTumbleDurationMs: Int = 480,
    visualTurnSeat: Int = game.turnSeat,
    onMotionChanged: (Boolean) -> Unit,
    isNoirDark: Boolean,
    pauseIdleAnimations: Boolean = false,
    maxHudWidth: Dp,
    onToggleAdminDock: () -> Unit,
    onRollDice: () -> Unit,
    onDirectRollDice: (Int) -> Unit,
    onTokenTapped: (Int) -> Unit,
    onBubbleTapped: (LudoReactionBubble) -> Unit = {},
    onTapPlayer: (LudoPlayer) -> Unit = {},
    chatPresence: GameChatPresenceSnapshot = GameChatPresenceSnapshot(),
    twoTapConfirm: Boolean = false,
    instantTapMove: Boolean = !twoTapConfirm,
    showColorblindShapes: Boolean = boardState.meta?.effectiveRules?.colorblindShapes ?: false,
    onActivateReadyCard: () -> Unit = {},
    onChooseTwinDie: (Int) -> Unit = {},
    onApplyNudge: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val showAdminDot = isAdmin && adminSettings.masterEnabled && !isMatchFinished
    val tokensToWin = boardState.meta?.effectiveRules?.tokensPerPlayer ?: LudoEngine.TOKENS_PER_SEAT
    val effectiveRules = boardState.meta?.effectiveRules ?: LudoRulesConfig.CLASSIC
    val orderedPlayers = remember(boardState.players) { boardState.players.values.sortedBy { it.seat } }
    val playersBySeat = remember(orderedPlayers) { orderedPlayers.associateBy { it.seat } }
    val activeSeats = remember(orderedPlayers) { orderedPlayers.filter { !it.isLeft }.map { it.seat } }
    val leftSeats = remember(orderedPlayers) { orderedPlayers.filter { it.isLeft }.map { it.seat }.toSet() }
    val offlineAiSeats = remember(orderedPlayers) {
        orderedPlayers.filter { !it.isLeft && !it.isEffectivelyOnline }.map { it.seat }.toSet()
    }
    val roomKey = remember(boardState.activeRoomCode, game.matchId) {
        "${boardState.activeRoomCode.orEmpty()}_${game.matchId}"
    }
    val activeTurnDurationMs = if (game.turnDurationMs > 0L) game.turnDurationMs else LudoEngine.TURN_DURATION_MS
    val effectiveTurnTimerKey = boardState.turnTimerKey.ifBlank {
        LudoTurnTimerMath.buildTurnKey(game.matchId, game.turnSeat, game.phase, game.turnStartedAt, game.seq)
    }
    val liveTurnTimer = rememberLudoLiveTurnTimer(
        turnKey = effectiveTurnTimerKey,
        initialRemainingMs = boardState.turnRemainingMs,
        durationMs = activeTurnDurationMs,
        isActive = !isMatchFinished && boardState.meta?.status == LudoRoomStatus.PLAYING
    )
    val timerFractionProvider = remember(liveTurnTimer) { { liveTurnTimer.progressState.value } }
    val timerSecondsProvider = remember(liveTurnTimer) { { liveTurnTimer.wholeSecondsState.value } }
    val timerLowThreshold = liveTurnTimer.lowTimeThresholdFraction
    val topLeftSeatIdx = LudoEngine.visualCornerToCanonicalSeat(1, mySeatCorner)
    val topRightSeatIdx = LudoEngine.visualCornerToCanonicalSeat(2, mySeatCorner)
    val bottomLeftSeatIdx = LudoEngine.visualCornerToCanonicalSeat(0, mySeatCorner)
    val bottomRightSeatIdx = LudoEngine.visualCornerToCanonicalSeat(3, mySeatCorner)
    val localUid = mySeat?.let { boardState.playerBySeat(it)?.uid }.orEmpty()
    val rawLocalCard = LudoTacticalCard.fromWire(game.readyCard[localUid])
    val localCard = rawLocalCard?.takeIf { it != LudoTacticalCard.TWIN_DICE || effectiveRules.isTwinsEnabled }
    val showTwinDiceWell = effectiveRules.isTwinsEnabled && mySeat != null && game.turnSeat == mySeat && !isMatchFinished && game.pendingTwinDice.size == 2
    val isLocalTurn = mySeat != null && game.turnSeat == mySeat && !isMatchFinished
    val localInEndgame = mySeat != null && LudoEngine.isInEndgame(game.tokens, mySeat, isSixPlayer = false)
    val localHasYardToken = mySeat != null && game.tokensForSeat(mySeat).any { it == LudoEngine.BASE_STEP }
    val localNudgeArmed = isLocalTurn &&
        game.phase == LudoGamePhase.MOVE &&
        localCard == LudoTacticalCard.TACTICAL_NUDGE &&
        !game.nudgeAppliedThisTurn &&
        !localInEndgame &&
        game.diceValue in 1..6
    val canNudgeMinus = remember(localNudgeArmed, game.diceValue, game.tokens, mySeat) {
        if (!localNudgeArmed || mySeat == null) false
        else game.tokensForSeat(mySeat).any { st ->
            st >= LudoEngine.START_STEP &&
                LudoDiceRng.validateTacticalNudgeTarget(st, game.diceValue, -1, LudoEngine.HOME_STEP) != null
        }
    }
    val canNudgePlus = remember(localNudgeArmed, game.diceValue, game.tokens, mySeat) {
        if (!localNudgeArmed || mySeat == null) false
        else game.tokensForSeat(mySeat).any { st ->
            st >= LudoEngine.START_STEP &&
                LudoDiceRng.validateTacticalNudgeTarget(st, game.diceValue, 1, LudoEngine.HOME_STEP) != null
        }
    }
    val canActivateCard = when (localCard) {
        LudoTacticalCard.TWIN_DICE -> isLocalTurn && game.phase == LudoGamePhase.ROLL && game.pendingTwinDice.isEmpty() && !game.usedCardThisTurn && !localInEndgame
        LudoTacticalCard.REVENGE_DEPLOY -> isLocalTurn && game.phase == LudoGamePhase.ROLL && localHasYardToken && !game.usedCardThisTurn && !localInEndgame
        LudoTacticalCard.TACTICAL_NUDGE -> localNudgeArmed
        null -> false
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Top),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Dedicated Fixed-Height (34.dp + 4.dp spacing) Out-of-Board Status & Alert Ticker — ALWAYS reserves height so board NEVER jumps
        val latestRollCallout = rollCalloutBySeat.values.firstOrNull()
        val firstBaseUnlockIdx = remember(isMyMovePhase, validTokenIndices, game.diceValue, mySeat, game.tokens) {
            if (isMyMovePhase && !isMatchFinished && mySeat != null && game.diceValue == 6) {
                val seatTokens = game.tokensForSeat(mySeat)
                validTokenIndices.firstOrNull { idx ->
                    seatTokens.getOrElse(idx) { LudoEngine.BASE_STEP } == LudoEngine.BASE_STEP
                }
            } else {
                null
            }
        }
        LudoOutOfBoardStatusTicker(
            boardState = boardState,
            boardTheme = boardTheme,
            game = game,
            mySeat = mySeat,
            visualTurnSeat = visualTurnSeat,
            isMyRollPhase = isMyRollPhase,
            isMyMovePhase = isMyMovePhase,
            validTokenIndices = validTokenIndices,
            isMatchFinished = isMatchFinished,
            tumblingSeat = tumblingSeat,
            latestRollCallout = latestRollCallout,
            firstBaseUnlockIdx = firstBaseUnlockIdx,
            onRetryDice = onRollDice,
            onQuickUnlock = onTokenTapped,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = maxHudWidth)
                .padding(horizontal = 4.dp)
        )

        // Optional Full Sandbox Instant 1-6 Dice Picker Strip (active only in Full Sandbox mode)
        if (isFullSandbox && !isMatchFinished) {
            val activeSeatEnum = LudoSeat.fromIndex(game.turnSeat)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = maxHudWidth)
                    .height(38.dp)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${activeSeatEnum.label} roll:",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = activeSeatEnum.color,
                    maxLines = 1
                )
                (1..6).forEach { value ->
                    Surface(
                        onClick = { if (game.phase == LudoGamePhase.ROLL) onDirectRollDice(value) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (game.phase == LudoGamePhase.ROLL) {
                            activeSeatEnum.color.copy(alpha = 0.18f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = BorderStroke(
                            1.dp,
                            if (game.phase == LudoGamePhase.ROLL) activeSeatEnum.color else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .testTag("sandbox_dice_$value")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = value.toString(),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // 2. Top Corner Player HUD Row: Visual Top-Left (1) & Visual Top-Right (2) — strict fixed 58.dp height
        val hasAnimatedCurrentRoll = game.lastRoll.rollId == 0L || game.lastRoll.rollId <= lastAnimatedRollId
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .widthIn(max = maxHudWidth)
                .graphicsLayer { clip = false }
                .zIndex(10f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val topLeftPlayer = playersBySeat[topLeftSeatIdx]
            val topLeftRolling = tumblingSeat == topLeftSeatIdx
            val topLeftPending = boardState.isDiceRollingOptimistic && game.turnSeat == topLeftSeatIdx
            val topLeftHasRolled = game.phase != LudoGamePhase.ROLL && hasAnimatedCurrentRoll && game.turnSeat == topLeftSeatIdx
            val topLeftFace = when {
                topLeftRolling -> tumblingDisplayFace
                game.phase == LudoGamePhase.ROLL && game.turnSeat == topLeftSeatIdx -> 0
                topLeftHasRolled -> lastRolledFaceBySeat[topLeftSeatIdx] ?: 0
                else -> lastRolledFaceBySeat[topLeftSeatIdx] ?: 0
            }
            PlayerCornerHudCard(
                seat = LudoSeat.fromIndex(topLeftSeatIdx),
                boardTheme = boardTheme,
                player = topLeftPlayer,
                homeCount = game.tokensForSeat(topLeftSeatIdx).count { it == LudoEngine.HOME_STEP },
                tokensToWin = tokensToWin,
                isActiveTurn = visualTurnSeat == topLeftSeatIdx && !isMatchFinished,
                isMe = mySeat == topLeftSeatIdx,
                isInVoice = isInVoice,
                isVoiceMuted = mySeat == topLeftSeatIdx && isLocalVoiceMuted,
                momentumPercent = topLeftPlayer?.let { game.momentum[it.uid] } ?: 0,
                hasReadyCard = topLeftPlayer != null && !game.readyCard[topLeftPlayer.uid].isNullOrBlank(),
                canRoll = isMyRollPhase && mySeat == topLeftSeatIdx,
                diceValue = topLeftFace,
                isRolling = topLeftRolling,
                hasRolled = topLeftHasRolled,
                rollId = game.lastRoll.rollId,
                isLocalRollPending = topLeftPending,
                diceTumbleDurationMs = diceTumbleDurationMs,
                rollCallout = rollCalloutBySeat[topLeftSeatIdx],
                timerFractionProvider = timerFractionProvider,
                timerSeconds = boardState.turnRemainingSeconds,
                timerSecondsProvider = timerSecondsProvider,
                timerLowThreshold = timerLowThreshold,
                finishRank = game.finishOrder.indexOf(topLeftSeatIdx).takeIf { it >= 0 }?.plus(1),
                reactionBubble = reactionBubbles[topLeftSeatIdx],
                alignEnd = false,
                isTopRow = true,
                showAdminTrigger = showAdminDot && mySeat == topLeftSeatIdx,
                onToggleAdminDock = onToggleAdminDock,
                onRollDice = onRollDice,
                onBubbleTapped = onBubbleTapped,
                canTapPlayer = topLeftPlayer != null && !topLeftPlayer.isLeft && topLeftPlayer.uid != effectiveUid,
                onTapPlayer = { if (topLeftPlayer != null) onTapPlayer(topLeftPlayer) },
                isTypingInChat = chatPresence.isMemberTyping(topLeftPlayer?.uid.orEmpty()),
                isInChat = chatPresence.isMemberInChat(topLeftPlayer?.uid.orEmpty()),
                modifier = Modifier.weight(1f)
            )

            val topRightPlayer = playersBySeat[topRightSeatIdx]
            val topRightRolling = tumblingSeat == topRightSeatIdx
            val topRightPending = boardState.isDiceRollingOptimistic && game.turnSeat == topRightSeatIdx
            val topRightHasRolled = game.phase != LudoGamePhase.ROLL && hasAnimatedCurrentRoll && game.turnSeat == topRightSeatIdx
            val topRightFace = when {
                topRightRolling -> tumblingDisplayFace
                game.phase == LudoGamePhase.ROLL && game.turnSeat == topRightSeatIdx -> 0
                topRightHasRolled -> lastRolledFaceBySeat[topRightSeatIdx] ?: 0
                else -> lastRolledFaceBySeat[topRightSeatIdx] ?: 0
            }
            PlayerCornerHudCard(
                seat = LudoSeat.fromIndex(topRightSeatIdx),
                boardTheme = boardTheme,
                player = topRightPlayer,
                homeCount = game.tokensForSeat(topRightSeatIdx).count { it == LudoEngine.HOME_STEP },
                tokensToWin = tokensToWin,
                isActiveTurn = visualTurnSeat == topRightSeatIdx && !isMatchFinished,
                isMe = mySeat == topRightSeatIdx,
                isInVoice = isInVoice,
                isVoiceMuted = mySeat == topRightSeatIdx && isLocalVoiceMuted,
                momentumPercent = topRightPlayer?.let { game.momentum[it.uid] } ?: 0,
                hasReadyCard = topRightPlayer != null && !game.readyCard[topRightPlayer.uid].isNullOrBlank(),
                canRoll = isMyRollPhase && mySeat == topRightSeatIdx,
                diceValue = topRightFace,
                isRolling = topRightRolling,
                hasRolled = topRightHasRolled,
                rollId = game.lastRoll.rollId,
                isLocalRollPending = topRightPending,
                diceTumbleDurationMs = diceTumbleDurationMs,
                rollCallout = rollCalloutBySeat[topRightSeatIdx],
                timerFractionProvider = timerFractionProvider,
                timerSeconds = boardState.turnRemainingSeconds,
                timerSecondsProvider = timerSecondsProvider,
                timerLowThreshold = timerLowThreshold,
                finishRank = game.finishOrder.indexOf(topRightSeatIdx).takeIf { it >= 0 }?.plus(1),
                reactionBubble = reactionBubbles[topRightSeatIdx],
                alignEnd = true,
                isTopRow = true,
                showAdminTrigger = showAdminDot && mySeat == topRightSeatIdx,
                onToggleAdminDock = onToggleAdminDock,
                onRollDice = onRollDice,
                onBubbleTapped = onBubbleTapped,
                canTapPlayer = topRightPlayer != null && !topRightPlayer.isLeft && topRightPlayer.uid != effectiveUid,
                onTapPlayer = { if (topRightPlayer != null) onTapPlayer(topRightPlayer) },
                isTypingInChat = chatPresence.isMemberTyping(topRightPlayer?.uid.orEmpty()),
                isInChat = chatPresence.isMemberInChat(topRightPlayer?.uid.orEmpty()),
                modifier = Modifier.weight(1f)
            )
        }

        // 3. Unobstructed Square Ludo Board: dynamically sized to minOf(maxWidth, maxHeight) with ZERO text overlays
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .ludoBoardAuditLogger("square_board"),
            contentAlignment = Alignment.Center
        ) {
            val boardSize = minOf(maxWidth, maxHeight).coerceAtLeast(120.dp)
            LudoBoardCanvas(
                game = game,
                activeSeats = activeSeats,
                leftSeats = leftSeats,
                mySeat = mySeat,
                mySeatCorner = mySeatCorner,
                isMyMovePhase = isMyMovePhase,
                isInputLocked = boardState.isSubmitting,
                validTokenIndices = validTokenIndices,
                onTokenTapped = onTokenTapped,
                shieldedSeats = shieldedSeats,
                boardTheme = boardTheme,
                roomKey = roomKey,
                diceTumbleUntilElapsedMs = diceTumbleUntilElapsedMs,
                optimisticMoveKey = boardState.optimisticMoveKey,
                offlineAiSeats = offlineAiSeats,
                onMotionChanged = onMotionChanged,
                pauseIdleAnimations = pauseIdleAnimations,
                rules = effectiveRules,
                instantTapMove = instantTapMove,
                twoTapConfirm = twoTapConfirm,
                showColorblindShapes = showColorblindShapes,
                modifier = Modifier.size(boardSize)
            )
        }

        // Compact Tactical Card Action Pill / TwinDiceWell (TwinDiceWell strictly restricted to Alpha -> Twins)
        if ((localCard != null && !localInEndgame) || showTwinDiceWell) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = maxHudWidth)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showTwinDiceWell && mySeat != null) {
                    val disabled = game.pendingTwinDice.indices.filter { idx ->
                        val dieVal = game.pendingTwinDice[idx]
                        game.tokensForSeat(mySeat).none { st ->
                            st >= LudoEngine.START_STEP &&
                                LudoDiceRng.canUseTwinDiceForFinish(st, dieVal, LudoEngine.HOME_STEP)
                        } && game.tokensForSeat(mySeat).none { st -> st == LudoEngine.BASE_STEP && dieVal == 6 }
                    }.toSet()
                    val seatPal = boardTheme.seatPalette(mySeat)
                    TwinDiceWell(
                        pendingTwinDice = game.pendingTwinDice,
                        accentColor = seatPal.primary,
                        accentHighlight = seatPal.highlight,
                        accentDark = seatPal.dark,
                        disabledIndices = disabled,
                        onDieTapped = { _, die -> onChooseTwinDie(die) }
                    )
                } else if (localCard != null) {
                    val pillText = when (localCard) {
                        LudoTacticalCard.TWIN_DICE -> "🎲 ${localCard.shortPill}"
                        LudoTacticalCard.TACTICAL_NUDGE -> localCard.shortPill
                        LudoTacticalCard.REVENGE_DEPLOY -> "🚀 ${localCard.shortPill}"
                    }
                    TacticalCardActionPill(
                        cardPillLabel = pillText,
                        isEnabled = canActivateCard,
                        isNudgeArmed = localNudgeArmed,
                        canNudgeMinus = canNudgeMinus,
                        canNudgePlus = canNudgePlus,
                        onActivateCard = onActivateReadyCard,
                        onNudgeDelta = onApplyNudge
                    )
                }
            }
        }

        // 4. Bottom Corner Player HUD Row: Visual Bottom-Left (0 — ALWAYS local player) & Visual Bottom-Right (3)
        // Strict fixed 58.dp height tightly below the board and cleanly ABOVE Scaffold.bottomBar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .widthIn(max = maxHudWidth)
                .graphicsLayer { clip = false }
                .zIndex(10f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val bottomLeftPlayer = playersBySeat[bottomLeftSeatIdx]
            val bottomLeftRolling = tumblingSeat == bottomLeftSeatIdx
            val bottomLeftPending = boardState.isDiceRollingOptimistic && game.turnSeat == bottomLeftSeatIdx
            val bottomLeftHasRolled = game.phase != LudoGamePhase.ROLL && hasAnimatedCurrentRoll && game.turnSeat == bottomLeftSeatIdx
            val bottomLeftFace = when {
                bottomLeftRolling -> tumblingDisplayFace
                game.phase == LudoGamePhase.ROLL && game.turnSeat == bottomLeftSeatIdx -> 0
                bottomLeftHasRolled -> lastRolledFaceBySeat[bottomLeftSeatIdx] ?: 0
                else -> lastRolledFaceBySeat[bottomLeftSeatIdx] ?: 0
            }
            PlayerCornerHudCard(
                seat = LudoSeat.fromIndex(bottomLeftSeatIdx),
                boardTheme = boardTheme,
                player = bottomLeftPlayer,
                homeCount = game.tokensForSeat(bottomLeftSeatIdx).count { it == LudoEngine.HOME_STEP },
                tokensToWin = tokensToWin,
                isActiveTurn = visualTurnSeat == bottomLeftSeatIdx && !isMatchFinished,
                isMe = mySeat == bottomLeftSeatIdx,
                isInVoice = isInVoice,
                isVoiceMuted = mySeat == bottomLeftSeatIdx && isLocalVoiceMuted,
                momentumPercent = bottomLeftPlayer?.let { game.momentum[it.uid] } ?: 0,
                hasReadyCard = bottomLeftPlayer != null && !game.readyCard[bottomLeftPlayer.uid].isNullOrBlank(),
                canRoll = isMyRollPhase && mySeat == bottomLeftSeatIdx,
                diceValue = bottomLeftFace,
                isRolling = bottomLeftRolling,
                hasRolled = bottomLeftHasRolled,
                rollId = game.lastRoll.rollId,
                isLocalRollPending = bottomLeftPending,
                diceTumbleDurationMs = diceTumbleDurationMs,
                rollCallout = rollCalloutBySeat[bottomLeftSeatIdx],
                timerFractionProvider = timerFractionProvider,
                timerSeconds = boardState.turnRemainingSeconds,
                timerSecondsProvider = timerSecondsProvider,
                timerLowThreshold = timerLowThreshold,
                finishRank = game.finishOrder.indexOf(bottomLeftSeatIdx).takeIf { it >= 0 }?.plus(1),
                reactionBubble = reactionBubbles[bottomLeftSeatIdx],
                alignEnd = false,
                isTopRow = false,
                showAdminTrigger = showAdminDot && mySeat == bottomLeftSeatIdx,
                onToggleAdminDock = onToggleAdminDock,
                onRollDice = onRollDice,
                onBubbleTapped = onBubbleTapped,
                isTypingInChat = chatPresence.isMemberTyping(bottomLeftPlayer?.uid.orEmpty()),
                isInChat = chatPresence.isMemberInChat(bottomLeftPlayer?.uid.orEmpty()),
                modifier = Modifier.weight(1f)
            )

            val bottomRightPlayer = playersBySeat[bottomRightSeatIdx]
            val bottomRightRolling = tumblingSeat == bottomRightSeatIdx
            val bottomRightPending = boardState.isDiceRollingOptimistic && game.turnSeat == bottomRightSeatIdx
            val bottomRightHasRolled = game.phase != LudoGamePhase.ROLL && hasAnimatedCurrentRoll && game.turnSeat == bottomRightSeatIdx
            val bottomRightFace = when {
                bottomRightRolling -> tumblingDisplayFace
                game.phase == LudoGamePhase.ROLL && game.turnSeat == bottomRightSeatIdx -> 0
                bottomRightHasRolled -> lastRolledFaceBySeat[bottomRightSeatIdx] ?: 0
                else -> lastRolledFaceBySeat[bottomRightSeatIdx] ?: 0
            }
            PlayerCornerHudCard(
                seat = LudoSeat.fromIndex(bottomRightSeatIdx),
                boardTheme = boardTheme,
                player = bottomRightPlayer,
                homeCount = game.tokensForSeat(bottomRightSeatIdx).count { it == LudoEngine.HOME_STEP },
                tokensToWin = tokensToWin,
                isActiveTurn = visualTurnSeat == bottomRightSeatIdx && !isMatchFinished,
                isMe = mySeat == bottomRightSeatIdx,
                isInVoice = isInVoice,
                isVoiceMuted = mySeat == bottomRightSeatIdx && isLocalVoiceMuted,
                momentumPercent = bottomRightPlayer?.let { game.momentum[it.uid] } ?: 0,
                hasReadyCard = bottomRightPlayer != null && !game.readyCard[bottomRightPlayer.uid].isNullOrBlank(),
                canRoll = isMyRollPhase && mySeat == bottomRightSeatIdx,
                diceValue = bottomRightFace,
                isRolling = bottomRightRolling,
                hasRolled = bottomRightHasRolled,
                rollId = game.lastRoll.rollId,
                isLocalRollPending = bottomRightPending,
                diceTumbleDurationMs = diceTumbleDurationMs,
                rollCallout = rollCalloutBySeat[bottomRightSeatIdx],
                timerFractionProvider = timerFractionProvider,
                timerSeconds = boardState.turnRemainingSeconds,
                timerSecondsProvider = timerSecondsProvider,
                timerLowThreshold = timerLowThreshold,
                finishRank = game.finishOrder.indexOf(bottomRightSeatIdx).takeIf { it >= 0 }?.plus(1),
                reactionBubble = reactionBubbles[bottomRightSeatIdx],
                alignEnd = true,
                isTopRow = false,
                showAdminTrigger = showAdminDot && mySeat == bottomRightSeatIdx,
                onToggleAdminDock = onToggleAdminDock,
                onRollDice = onRollDice,
                onBubbleTapped = onBubbleTapped,
                canTapPlayer = bottomRightPlayer != null && !bottomRightPlayer.isLeft && bottomRightPlayer.uid != effectiveUid,
                onTapPlayer = { if (bottomRightPlayer != null) onTapPlayer(bottomRightPlayer) },
                isTypingInChat = chatPresence.isMemberTyping(bottomRightPlayer?.uid.orEmpty()),
                isInChat = chatPresence.isMemberInChat(bottomRightPlayer?.uid.orEmpty()),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

internal data class LudoDiceCallout(
    val rollId: Long,
    val text: String,
    val isSix: Boolean = false,
    val isBurn: Boolean = false
)

private data class LudoTickerDisplayState(
    val text: String,
    val bgColor: Color,
    val borderColor: Color,
    val textColor: Color,
    val dotColor: Color,
    val isRetryTap: Boolean = false,
    val unlockTokenIdx: Int? = null,
    val unlockAccent: Color = Color(0xFF22C55E)
)

/**
 * Dedicated Out-of-Board Status & Alert Ticker strictly fixed at 34.dp height
 * above the Top Player HUD Row so invalid-move alerts, rolls, captures, and Home events
 * NEVER collide with the 15x15 Ludo grid or shift board height when empty.
 */
@Composable
private fun LudoOutOfBoardStatusTicker(
    boardState: LudoBoardUiState,
    boardTheme: LudoBoardTheme,
    game: LudoGameState,
    mySeat: Int?,
    isMyRollPhase: Boolean,
    isMyMovePhase: Boolean,
    validTokenIndices: List<Int>,
    isMatchFinished: Boolean,
    tumblingSeat: Int?,
    latestRollCallout: LudoDiceCallout?,
    firstBaseUnlockIdx: Int?,
    onRetryDice: () -> Unit,
    onQuickUnlock: (Int) -> Unit,
    visualTurnSeat: Int = game.turnSeat,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val shownSeat = visualTurnSeat.coerceIn(0, 5)
    val activeSeatColor = boardTheme.seatPalette(shownSeat).primary
    val showRetryPill = boardState.showRetryDicePill && isMyRollPhase

    val morganColors = MorganTheme.colors
    val isDarkSurface = morganColors.isDark || !morganColors.isNothing
    val isLightNothing = morganColors.isNothing && !morganColors.isDark
    val errorBg = if (isLightNothing) Color(0xFFFFEBEE) else Color(0xFF3A141A)
    val errorFg = if (isLightNothing) Color(0xFFB91C1C) else Color(0xFFFF6B7A)
    val homeBg = if (isLightNothing) Color(0xFFECFDF5) else Color(0xFF142A1E)
    val homeBorder = if (isLightNothing) Color(0xFFD97706) else Color(0xFFF4D06F)
    val homeFg = if (isLightNothing) Color(0xFF92400E) else Color(0xFFFFE58F)
    val captureBg = if (isLightNothing) Color(0xFFFFF7ED) else Color(0xFF2B1710)
    val captureFg = if (isLightNothing) Color(0xFFC2410C) else Color(0xFFFFCC80)
    val neutralBg = if (isLightNothing) morganColors.surfaceElevated else if (morganColors.isNothing) morganColors.surface else Color(0xFF161B2B)
    val neutralBorder = if (isLightNothing || morganColors.isNothing) morganColors.hairline else Color(0xFF2B3148)
    val neutralFg = if (isLightNothing || morganColors.isNothing) morganColors.textPrimary else Color(0xFFF1F5F9)
    val subtleFg = if (isLightNothing || morganColors.isNothing) morganColors.textSecondary else Color(0xFFCBD5E1)
    val sixBg = if (isLightNothing) Color(0xFFFFFBEB) else Color(0xFF2B2108)

    val bannerMsg = boardState.bannerMessage
    val ticker = when {
        !bannerMsg.isNullOrBlank() -> {
            when (boardState.bannerKind) {
                LudoBannerKind.ERROR -> LudoTickerDisplayState(
                    text = bannerMsg,
                    bgColor = errorBg,
                    borderColor = errorFg,
                    textColor = errorFg,
                    dotColor = if (isLightNothing) morganColors.danger else Color(0xFFFF4D6D)
                )
                LudoBannerKind.HOME -> LudoTickerDisplayState(
                    text = bannerMsg,
                    bgColor = homeBg,
                    borderColor = homeBorder,
                    textColor = homeFg,
                    dotColor = homeBorder
                )
                LudoBannerKind.CAPTURE -> LudoTickerDisplayState(
                    text = bannerMsg,
                    bgColor = captureBg,
                    borderColor = if (isLightNothing) Color(0xFFEA580C) else Color(0xFFFFA726),
                    textColor = captureFg,
                    dotColor = if (isLightNothing) morganColors.danger else Color(0xFFFF5252)
                )
                LudoBannerKind.EVENT -> LudoTickerDisplayState(
                    text = bannerMsg,
                    bgColor = neutralBg,
                    borderColor = if (isDarkSurface) Color(0xFFF4D06F).copy(alpha = 0.78f) else morganColors.accentGold,
                    textColor = neutralFg,
                    dotColor = homeBorder
                )
            }
        }
        latestRollCallout != null -> {
            when {
                latestRollCallout.isBurn -> LudoTickerDisplayState(
                    text = latestRollCallout.text,
                    bgColor = errorBg,
                    borderColor = errorFg,
                    textColor = errorFg,
                    dotColor = if (isLightNothing) morganColors.danger else Color(0xFFFF4D6D)
                )
                latestRollCallout.isSix -> LudoTickerDisplayState(
                    text = latestRollCallout.text,
                    bgColor = sixBg,
                    borderColor = homeBorder,
                    textColor = homeFg,
                    dotColor = homeBorder,
                    unlockTokenIdx = firstBaseUnlockIdx,
                    unlockAccent = mySeat?.let { boardTheme.seatPalette(it).primary } ?: morganColors.success
                )
                else -> LudoTickerDisplayState(
                    text = latestRollCallout.text,
                    bgColor = neutralBg,
                    borderColor = activeSeatColor.copy(alpha = 0.72f),
                    textColor = neutralFg,
                    dotColor = activeSeatColor
                )
            }
        }
        isMatchFinished -> LudoTickerDisplayState(
            text = "🏆 Match Complete",
            bgColor = sixBg,
            borderColor = homeBorder,
            textColor = homeFg,
            dotColor = homeBorder
        )
        showRetryPill -> LudoTickerDisplayState(
            text = "Tap dice to retry roll",
            bgColor = captureBg,
            borderColor = if (isLightNothing) Color(0xFFEA580C) else Color(0xFFFF9800),
            textColor = captureFg,
            dotColor = if (isLightNothing) Color(0xFFEA580C) else Color(0xFFFFB74D),
            isRetryTap = true
        )
        isMyMovePhase && validTokenIndices.isEmpty() -> LudoTickerDisplayState(
            text = "No valid moves",
            bgColor = neutralBg,
            borderColor = neutralBorder,
            textColor = subtleFg,
            dotColor = subtleFg
        )
        else -> null
    }

    // ALWAYS reserve the fixed 34.dp slot height even when ticker == null so the board NEVER jumps vertically!
    Box(
        modifier = modifier
            .height(34.dp)
            .padding(horizontal = 6.dp)
            .clipToBounds()
            .testTag("ludo_status_ticker_bar"),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = ticker,
            transitionSpec = {
                val spec = if (reducedMotion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    fadeIn(tween(durationMillis = 120)) togetherWith fadeOut(tween(durationMillis = 100))
                }
                spec.using(null)
            },
            contentKey = { it?.let { s -> "${s.text}_${s.bgColor.value}" } ?: "empty" },
            label = "ludo_out_of_board_ticker"
        ) { state ->
            if (state == null) {
                Spacer(modifier = Modifier.height(32.dp))
                return@AnimatedContent
            }
            Surface(
                shape = CircleShape,
                color = state.bgColor,
                border = BorderStroke(1.2.dp, state.borderColor),
                modifier = Modifier
                    .height(32.dp)
                    .clickable(enabled = state.isRetryTap) { onRetryDice() }
                    .testTag("ludo_turn_status_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(state.dotColor)
                    )
                    Text(
                        text = state.text,
                        style = MaterialTheme.typography.labelMedium.withTabularDigits().copy(fontWeight = FontWeight.ExtraBold),
                        color = state.textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
        }
    }
}

// Decelerating tumble face sequence lives in LudoDice.kt (buildDeceleratingTumbleSequence).

internal fun countGraphemeClusters(raw: String): Int {
    if (raw.isEmpty()) return 0
    val iterator = java.text.BreakIterator.getCharacterInstance()
    iterator.setText(raw)
    var count = 0
    var start = iterator.first()
    while (iterator.next() != java.text.BreakIterator.DONE) {
        if (start >= 0) count++
        start = iterator.current()
    }
    return count
}

private fun hasEmojiOrSymbol(raw: String): Boolean {
    return raw.any { ch ->
        val type = Character.getType(ch)
        type == Character.OTHER_SYMBOL.toInt() ||
            type == Character.SURROGATE.toInt() ||
            ch.code >= 0x2600
    }
}

internal fun isSingleEmojiReaction(raw: String): Boolean {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return false
    if (trimmed.any { it.isLetterOrDigit() || it.isWhitespace() }) return false
    return countGraphemeClusters(trimmed) == 1 && hasEmojiOrSymbol(trimmed)
}

internal fun isMultiEmojiOnlyReaction(raw: String): Boolean {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return false
    if (trimmed.any { it.isLetterOrDigit() }) return false
    val compact = trimmed.filterNot { it.isWhitespace() }
    if (compact.isEmpty()) return false
    return countGraphemeClusters(compact) in 2..8 && hasEmojiOrSymbol(compact)
}

@Composable
private fun TurnTimerBar(
    isActiveTurn: Boolean,
    seatColor: Color,
    progressProvider: () -> Float,
    lowTimeThreshold: Float = LudoTurnTimerMath.LOW_TIME_WARNING_FRACTION,
    modifier: Modifier = Modifier
) {
    if (!isActiveTurn) return
    val colors = MorganTheme.colors
    val trackColor = if (colors.isNothing && !colors.isDark) {
        colors.textPrimary.copy(alpha = 0.10f)
    } else {
        Color.White.copy(alpha = 0.10f)
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .height(3.dp)
            .clip(CircleShape)
            .background(trackColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = progressProvider().coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
                .background(
                    color = if (progressProvider() <= lowTimeThreshold) Color(0xFFD71921) else seatColor
                )
        )
    }
}

@Composable
private fun TurnTimerRing(
    seatColor: Color,
    finishRank: Int?,
    isActiveTurn: Boolean,
    progressProvider: () -> Float,
    lowTimeThreshold: Float = LudoTurnTimerMath.LOW_TIME_WARNING_FRACTION,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val baseColor = if (finishRank == 1) Color(0xFFFFD54F).copy(alpha = 0.72f) else seatColor.copy(alpha = 0.28f)
        drawCircle(
            color = baseColor,
            style = Stroke(width = 2.6.dp.toPx())
        )
        if (isActiveTurn) {
            val frac = progressProvider().coerceIn(0f, 1f)
            val ringColor = if (frac <= lowTimeThreshold) Color(0xFFD71921) else seatColor
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = frac * 360f,
                useCenter = false,
                style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
private fun SpeakingHaloRing(
    uid: String,
    isInVoice: Boolean,
    isLeft: Boolean,
    modifier: Modifier = Modifier
) {
    val isSpeaking = rememberIsPlayerSpeaking(uid, isInVoice && !isLeft)
    if (!isSpeaking) return
    val reducedMotion = LocalReducedMotion.current
    val pulseState: State<Float>? = if (!reducedMotion) {
        val pulseTransition = rememberInfiniteTransition(label = "voice_speaking_pulse")
        pulseTransition.animateFloat(
            initialValue = 0.55f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 480, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "voice_ring_alpha"
        )
    } else {
        null
    }
    Canvas(modifier = modifier) {
        val pulse = pulseState?.value ?: 0.9f
        drawCircle(
            color = Color(0xFF22C55E).copy(alpha = 0.28f * pulse),
            radius = size.minDimension / 2f + 1.5.dp.toPx()
        )
        drawCircle(
            color = Color(0xFF22C55E).copy(alpha = pulse),
            style = Stroke(width = 3.2.dp.toPx())
        )
    }
}

@Composable
private fun PlayerCornerHudCard(
    seat: LudoSeat,
    boardTheme: LudoBoardTheme,
    player: LudoPlayer?,
    homeCount: Int,
    tokensToWin: Int,
    isActiveTurn: Boolean,
    isMe: Boolean,
    isInVoice: Boolean = false,
    isVoiceMuted: Boolean = false,
    momentumPercent: Int = 0,
    hasReadyCard: Boolean = false,
    canRoll: Boolean,
    diceValue: Int,
    isRolling: Boolean,
    hasRolled: Boolean = diceValue in 1..6,
    rollId: Long = 0L,
    isLocalRollPending: Boolean = false,
    diceTumbleDurationMs: Int = 480,
    rollCallout: LudoDiceCallout? = null,
    timerFractionProvider: () -> Float,
    timerSeconds: Int,
    timerSecondsProvider: (() -> Int)? = null,
    timerLowThreshold: Float = LudoTurnTimerMath.LOW_TIME_WARNING_FRACTION,
    finishRank: Int?,
    reactionBubble: LudoReactionBubble?,
    alignEnd: Boolean,
    isTopRow: Boolean = false,
    showAdminTrigger: Boolean,
    onToggleAdminDock: () -> Unit,
    onRollDice: () -> Unit,
    onBubbleTapped: (LudoReactionBubble) -> Unit = {},
    canTapPlayer: Boolean = false,
    onTapPlayer: () -> Unit = {},
    isTypingInChat: Boolean = false,
    isInChat: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (player == null) {
        Spacer(modifier = modifier.height(58.dp))
        return
    }
    val seatPal = boardTheme.seatPalette(seat.index)
    val isChampion = finishRank == 1
    val isDiceProminent = isActiveTurn || isRolling || rollCallout != null
    val morganColors = MorganTheme.colors
    val isLightNothing = morganColors.isNothing && !morganColors.isDark
    var lastBubble by remember { mutableStateOf(reactionBubble) }
    if (reactionBubble != null) {
        lastBubble = reactionBubble
    }

    val cardShape = remember { RoundedCornerShape(16.dp) }
    val cardBg = when {
        player.isLeft -> morganColors.surfaceSubtle.copy(alpha = 0.88f)
        isChampion -> if (isLightNothing) Color(0xFFFFFBEB) else Color(0xFF332609)
        isActiveTurn && isLightNothing -> morganColors.surfaceElevated
        isActiveTurn -> seatPal.dark.copy(alpha = 0.55f)
        else -> if (isLightNothing) morganColors.surface.copy(alpha = 0.96f) else boardTheme.hudCardBg.copy(alpha = 0.94f)
    }
    val cardBorderWidth = when {
        player.isLeft -> 1.dp
        isChampion -> 2.dp
        isActiveTurn -> 1.8.dp
        else -> 1.dp
    }
    val cardBorderColor = when {
        player.isLeft -> morganColors.hairline.copy(alpha = 0.72f)
        isChampion -> Color(0xFFF4D06F)
        isActiveTurn -> seatPal.primary
        else -> if (isLightNothing) morganColors.hairline else boardTheme.hudBorder.copy(alpha = 0.72f)
    }

    // Unclipped card container so the 3D tumbling cube, glow, and bounce arc are never sliced by card edges.
    Box(
        modifier = modifier
            .height(58.dp)
            .graphicsLayer { clip = false }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { clip = false }
                .background(cardBg, cardShape)
                .border(cardBorderWidth, cardBorderColor, cardShape)
                .then(
                    if (canTapPlayer) {
                        Modifier
                            .clickable(onClick = onTapPlayer)
                            .testTag("ludo_hud_player_${seat.index}")
                    } else Modifier
                )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { clip = false }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { clip = false }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (alignEnd) {
                        TumblingDiceBox(
                            seat = seat,
                            diceValue = diceValue,
                            isRolling = isRolling,
                            canRoll = canRoll,
                            isProminent = isDiceProminent,
                            hasRolled = hasRolled,
                            rollId = rollId,
                            isLocalRollPending = isLocalRollPending,
                            tumbleDurationMs = diceTumbleDurationMs,
                            onRoll = onRollDice
                        )
                        PlayerHudMetaText(
                            player = player,
                            seat = seat,
                            seatColor = seatPal.primary,
                            homeCount = homeCount,
                            tokensToWin = tokensToWin,
                            isMe = isMe,
                            isActiveTurn = isActiveTurn,
                            timerSeconds = timerSeconds,
                            timerSecondsProvider = timerSecondsProvider,
                            finishRank = finishRank,
                            alignEnd = true,
                            isTypingInChat = isTypingInChat,
                            isInChat = isInChat,
                            modifier = Modifier.weight(1f)
                        )
                        PlayerAvatarWithTimerRing(
                            player = player,
                            seatColor = seatPal.primary,
                            finishRank = finishRank,
                            isActiveTurn = isActiveTurn,
                            timerFractionProvider = timerFractionProvider,
                            timerLowThreshold = timerLowThreshold,
                            isInVoice = isInVoice,
                            isVoiceMuted = isVoiceMuted,
                            momentumPercent = momentumPercent,
                            hasReadyCard = hasReadyCard
                        )
                    } else {
                        PlayerAvatarWithTimerRing(
                            player = player,
                            seatColor = seatPal.primary,
                            finishRank = finishRank,
                            isActiveTurn = isActiveTurn,
                            timerFractionProvider = timerFractionProvider,
                            timerLowThreshold = timerLowThreshold,
                            isInVoice = isInVoice,
                            isVoiceMuted = isVoiceMuted,
                            momentumPercent = momentumPercent,
                            hasReadyCard = hasReadyCard
                        )
                        PlayerHudMetaText(
                            player = player,
                            seat = seat,
                            seatColor = seatPal.primary,
                            homeCount = homeCount,
                            tokensToWin = tokensToWin,
                            isMe = isMe,
                            isActiveTurn = isActiveTurn,
                            timerSeconds = timerSeconds,
                            timerSecondsProvider = timerSecondsProvider,
                            finishRank = finishRank,
                            alignEnd = false,
                            isTypingInChat = isTypingInChat,
                            isInChat = isInChat,
                            modifier = Modifier.weight(1f)
                        )
                        TumblingDiceBox(
                            seat = seat,
                            diceValue = diceValue,
                            isRolling = isRolling,
                            canRoll = canRoll,
                            isProminent = isDiceProminent,
                            hasRolled = hasRolled,
                            rollId = rollId,
                            isLocalRollPending = isLocalRollPending,
                            tumbleDurationMs = diceTumbleDurationMs,
                            onRoll = onRollDice
                        )
                    }
                }

                // Draw-phase bottom countdown progress bar inside the active player's pod (zero layout pass on timer ticks!)
                TurnTimerBar(
                    isActiveTurn = isActiveTurn,
                    seatColor = seatPal.primary,
                    progressProvider = timerFractionProvider,
                    lowTimeThreshold = timerLowThreshold,
                    modifier = Modifier.align(Alignment.BottomStart)
                )
            }
        }

        // Floating tappable emoji halo, sticker, or crisp rounded speech pill anchored cleanly outside the pod
        val anchorAlign = when {
            isTopRow && alignEnd -> Alignment.TopEnd
            isTopRow -> Alignment.TopStart
            alignEnd -> Alignment.BottomEnd
            else -> Alignment.BottomStart
        }
        AnimatedVisibility(
            visible = reactionBubble != null,
            enter = slideInVertically(
                initialOffsetY = { if (isTopRow) -it / 3 else it / 3 },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            ) + fadeIn(tween(150)) + scaleIn(
                initialScale = 0.72f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            ),
            exit = slideOutVertically(
                targetOffsetY = { if (isTopRow) -it / 3 else it / 3 },
                animationSpec = tween(220)
            ) + fadeOut(tween(200)) + scaleOut(targetScale = 0.84f, animationSpec = tween(200)),
            modifier = Modifier
                .align(anchorAlign)
                .wrapContentSize(align = anchorAlign, unbounded = true)
                .offset(
                    x = if (alignEnd) (-2).dp else 2.dp,
                    // Anchor top-row quick-chat toasts UP into the status gap instead of covering Green's yard top edge
                    y = if (isTopRow) (-44).dp else (-60).dp
                )
                .zIndex(30f)
        ) {
            val bubble = reactionBubble ?: lastBubble
            if (bubble != null) {
                val context = LocalContext.current
                val bubbleText = bubble.text.trim()
                val mediaUrl = bubble.resolvedStickerOrMediaUrl
                val resolvedSticker = remember(mediaUrl, bubbleText) {
                    KineticStickerPack.resolveByUrl(mediaUrl.ifBlank { bubbleText })
                }
                val isRemoteGif = resolvedSticker == null &&
                    (mediaUrl.startsWith("http://") || mediaUrl.startsWith("https://"))
                val isPureEmoji = !isRemoteGif && resolvedSticker == null && isSingleEmojiReaction(bubbleText)
                val isMultiEmoji = !isRemoteGif && resolvedSticker == null && !isPureEmoji && isMultiEmojiOnlyReaction(bubbleText)
                val handleTap = { onBubbleTapped(bubble) }
                if (resolvedSticker != null) {
                    KineticStickerMiniPill(
                        sticker = resolvedSticker,
                        modifier = Modifier
                            .clickable(onClick = handleTap)
                            .testTag("ludo_hud_sticker_toast_${seat.index}")
                    )
                } else if (isRemoteGif) {
                    val gifLoader = com.example.ui.components.rememberMorganGifImageLoader()
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    val reactionPx = remember(density) { with(density) { 84.dp.roundToPx() } }
                    val imageRequest = remember(context, mediaUrl, reactionPx) {
                        coil.request.ImageRequest.Builder(context)
                            .data(mediaUrl)
                            .size(reactionPx, reactionPx)
                            .precision(coil.size.Precision.INEXACT)
                            .crossfade(false)
                            .build()
                    }
                    var loadFailed by remember(mediaUrl) { mutableStateOf(false) }
                    Surface(
                        onClick = handleTap,
                        shape = RoundedCornerShape(14.dp),
                        color = Color.Black.copy(alpha = 0.84f),
                        border = BorderStroke(1.4.dp, seatPal.primary.copy(alpha = 0.8f)),
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .size(84.dp)
                            .testTag("ludo_hud_gif_toast_${seat.index}")
                    ) {
                        if (loadFailed) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Sticker",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        } else {
                            coil.compose.AsyncImage(
                                model = imageRequest,
                                imageLoader = gifLoader,
                                contentDescription = "Animated sticker — tap to reply",
                                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                onError = { loadFailed = true },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(4.dp)
                            )
                        }
                    }
                } else if (isPureEmoji) {
                    val toastBg = when {
                        morganColors.isNothing -> com.example.ui.theme.nothingTokensFor(morganColors.isDark).surfaceElevated
                        morganColors.isDark -> Color(0xF026221E)
                        else -> Color(0xFAFFFFFF)
                    }
                    Surface(
                        onClick = handleTap,
                        shape = CircleShape,
                        color = toastBg,
                        border = BorderStroke(1.2.dp, seatPal.primary.copy(alpha = 0.72f)),
                        shadowElevation = 10.dp,
                        modifier = Modifier
                            .size(46.dp)
                            .testTag("ludo_hud_chat_toast_${seat.index}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = bubbleText,
                                fontSize = 26.sp,
                                maxLines = 1
                            )
                        }
                    }
                } else if (isMultiEmoji) {
                    val toastBg = when {
                        morganColors.isNothing -> com.example.ui.theme.nothingTokensFor(morganColors.isDark).surfaceElevated
                        morganColors.isDark -> Color(0xF026221E)
                        else -> Color(0xFAFFFFFF)
                    }
                    Surface(
                        onClick = handleTap,
                        shape = RoundedCornerShape(999.dp),
                        color = toastBg,
                        border = BorderStroke(1.2.dp, seatPal.primary.copy(alpha = 0.72f)),
                        shadowElevation = 10.dp,
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .widthIn(min = 64.dp, max = 230.dp)
                            .testTag("ludo_hud_chat_toast_${seat.index}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = bubbleText,
                                fontSize = 22.sp,
                                lineHeight = 26.sp,
                                maxLines = 2,
                                softWrap = true
                            )
                        }
                    }
                } else {
                    val pillShape = RoundedCornerShape(
                        topStart = if (isTopRow && !alignEnd) 4.dp else 16.dp,
                        topEnd = if (isTopRow && alignEnd) 4.dp else 16.dp,
                        bottomStart = if (!isTopRow && !alignEnd) 4.dp else 16.dp,
                        bottomEnd = if (!isTopRow && alignEnd) 4.dp else 16.dp
                    )
                    val toastBg = when {
                        morganColors.isNothing -> com.example.ui.theme.nothingTokensFor(morganColors.isDark).surfaceElevated
                        morganColors.isDark -> Color(0xF726221E)
                        else -> Color(0xFAFFFFFF)
                    }
                    val toastBorder = when {
                        morganColors.isNothing -> com.example.ui.theme.nothingTokensFor(morganColors.isDark).hairline
                        morganColors.isDark -> Color(0x38F5F0E6)
                        else -> Color(0x24191C1A)
                    }
                    Surface(
                        onClick = handleTap,
                        shape = pillShape,
                        color = toastBg,
                        border = BorderStroke(width = 1.dp, color = toastBorder),
                        shadowElevation = 10.dp,
                        modifier = Modifier
                            .widthIn(min = 76.dp, max = 230.dp)
                            .testTag("ludo_hud_chat_toast_${seat.index}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = bubbleText,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 13.5.sp,
                                    lineHeight = 17.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = if (morganColors.isNothing) morganColors.textPrimary else if (morganColors.isDark) Color(0xFFF5F0E6) else Color(0xFF191C1A),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Reply,
                                    contentDescription = null,
                                    tint = morganColors.primary,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = "Tap to reply",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = morganColors.primary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Subtle low-opacity crown dot trigger strictly visible ONLY on Admin's own HUD card when Master is ON
        if (showAdminTrigger) {
            Surface(
                onClick = onToggleAdminDock,
                shape = CircleShape,
                color = Color(0xFF14141C).copy(alpha = 0.65f),
                border = BorderStroke(1.dp, NoirGradientAmber.copy(alpha = 0.55f)),
                modifier = Modifier
                    .align(if (alignEnd) Alignment.TopStart else Alignment.TopEnd)
                    .offset(x = if (alignEnd) (-4).dp else 4.dp, y = (-6).dp)
                    .size(22.dp)
                    .alpha(0.72f)
                    .testTag("ludo_admin_hud_trigger")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = stringResource(R.string.admin_dock_trigger_desc),
                        tint = NoirGradientAmber,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerAvatarWithTimerRing(
    player: LudoPlayer,
    seatColor: Color,
    finishRank: Int?,
    isActiveTurn: Boolean,
    timerFractionProvider: () -> Float,
    timerLowThreshold: Float = LudoTurnTimerMath.LOW_TIME_WARNING_FRACTION,
    isInVoice: Boolean = false,
    isVoiceMuted: Boolean = false,
    momentumPercent: Int = 0,
    hasReadyCard: Boolean = false
) {
    Box(
        modifier = Modifier.size(46.dp),
        contentAlignment = Alignment.Center
    ) {
        if (!player.isLeft && (momentumPercent > 0 || hasReadyCard)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawMomentumGaugeArc(
                    momentumPercent = momentumPercent,
                    hasReadyCard = hasReadyCard,
                    accentColor = seatColor,
                    trackColor = Color.White.copy(alpha = 0.14f),
                    readyGlowColor = Color(0xFFD71921),
                    strokeWidthPx = 2.dp.toPx()
                )
            }
        }
        // Leaf-isolated draw-phase countdown ring (zero recomposition of avatar on timer ticks!)
        TurnTimerRing(
            seatColor = seatColor,
            finishRank = finishRank,
            isActiveTurn = isActiveTurn,
            progressProvider = timerFractionProvider,
            lowTimeThreshold = timerLowThreshold,
            modifier = Modifier.fillMaxSize()
        )
        // Leaf-isolated speaking volume halo pulse (zero recomposition of avatar on audio ticks!)
        SpeakingHaloRing(
            uid = player.uid,
            isInVoice = isInVoice,
            isLeft = player.isLeft,
            modifier = Modifier.fillMaxSize()
        )
        UserAvatar(
            name = player.displayName.ifBlank { player.username },
            photoUrl = player.photoUrl,
            size = 34.dp
        )
        if (hasReadyCard && !player.isLeft && finishRank != 1) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFD71921))
                    .border(1.2.dp, Color.White, CircleShape)
            )
        }
        if (!player.isLeft) {
            VoiceAvatarMuteBadge(
                uid = player.uid,
                isInVoice = isInVoice,
                badgeSize = 15.dp,
                modifier = Modifier.align(Alignment.BottomEnd)
            )
        }
        // Live crown badge on winning player's avatar
        if (finishRank == 1) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 2.dp, y = (-3).dp)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFFD54F)),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "👑", fontSize = 10.sp)
            }
        }
        // Muted microphone indicator badge on local player when muted in voice
        if (isVoiceMuted) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .size(15.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF2B1218))
                    .padding(2.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MicOff,
                    contentDescription = "Microphone muted",
                    tint = Color(0xFFFF6B7A),
                    modifier = Modifier.size(10.dp)
                )
            }
        }
        // Live online indicator dot (TopStart avoids overlapping mute badge, local mic badge, and #1 crown)
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .size(10.dp)
                .clip(CircleShape)
                .background(Color(0xFF14161F))
                .padding(1.5.dp)
                .clip(CircleShape)
                .background(if (player.online) LudoSeat.GREEN.color else Color.Gray)
        )
    }
}

@Composable
private fun PlayerHudMetaText(
    player: LudoPlayer,
    seat: LudoSeat,
    seatColor: Color,
    homeCount: Int,
    tokensToWin: Int,
    isMe: Boolean,
    isActiveTurn: Boolean,
    timerSeconds: Int,
    timerSecondsProvider: (() -> Int)? = null,
    finishRank: Int?,
    alignEnd: Boolean,
    isTypingInChat: Boolean = false,
    isInChat: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    Column(
        modifier = modifier,
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
    ) {
        Text(
            text = player.handle,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = if (colors.isNothing && !colors.isDark) colors.textPrimary else Color.White,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        // Finished-token progress dots (e.g. ● ● ○ ○) + fixed-height status slot (zero vertical/horizontal jitter)
        Row(
            modifier = Modifier.height(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (!alignEnd) {
                HomeTokenProgressDots(
                    homeCount = homeCount,
                    total = tokensToWin,
                    activeColor = if (finishRank == 1) Color(0xFFF4D06F) else seatColor
                )
            }
            when {
                isTypingInChat -> {
                    Surface(
                        shape = CircleShape,
                        color = colors.success.copy(alpha = 0.2f),
                        border = BorderStroke(0.7.dp, colors.success.copy(alpha = 0.65f))
                    ) {
                        Text(
                            text = "Typing...",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 8.5.sp
                            ),
                            color = colors.success,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                isInChat -> {
                    Surface(
                        shape = CircleShape,
                        color = colors.success.copy(alpha = 0.14f),
                        border = BorderStroke(0.7.dp, colors.success.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "In chat",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 8.5.sp
                            ),
                            color = colors.success,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                player.isLeft -> {
                    Surface(
                        shape = CircleShape,
                        color = colors.surfaceSubtle
                    ) {
                        Text(
                            text = "Left",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.textSecondary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
                !player.isEffectivelyOnline -> {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF78350F).copy(alpha = 0.85f)
                    ) {
                        Text(
                            text = "Offline · AI",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.5.sp
                            ),
                            color = Color(0xFFFDE68A),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                finishRank != null -> {
                    val medal = when (finishRank) {
                        1 -> "👑 #1"
                        2 -> "🥈 #2"
                        3 -> "🥉 #3"
                        else -> "#$finishRank"
                    }
                    Text(
                        text = medal,
                        style = MaterialTheme.typography.labelSmall.withTabularDigits().copy(fontWeight = FontWeight.Black),
                        color = if (finishRank == 1) Color(0xFFF4D06F) else colors.textPrimary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                player.missedTurns >= 3 -> {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = "AFK",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                isActiveTurn -> {
                    val liveSeconds = timerSecondsProvider?.invoke() ?: timerSeconds
                    Text(
                        text = LudoTurnTimerMath.formatCompactSeconds(liveSeconds),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold
                        ).withTabularDigits(),
                        color = if (liveSeconds <= LudoTurnTimerMath.LOW_TIME_WARNING_SECONDS) {
                            Color(0xFFD71921)
                        } else {
                            seatColor
                        },
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.widthIn(min = 28.dp),
                        textAlign = if (alignEnd) TextAlign.End else TextAlign.Start
                    )
                }
                else -> {
                    if (isMe) {
                        Text(
                            text = "You",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFB6C0D4),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.widthIn(min = 28.dp),
                            textAlign = if (alignEnd) TextAlign.End else TextAlign.Start
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(seatColor)
                        )
                    }
                }
            }
            if (alignEnd) {
                HomeTokenProgressDots(
                    homeCount = homeCount,
                    total = tokensToWin,
                    activeColor = if (finishRank == 1) Color(0xFFFFD54F) else seatColor
                )
            }
        }
    }
}

@Composable
private fun HomeTokenProgressDots(
    homeCount: Int,
    total: Int,
    activeColor: Color
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until total.coerceIn(2, 4)) {
            val filled = i < homeCount
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (filled) activeColor else Color.White.copy(alpha = 0.16f))
            )
        }
    }
}

@Composable
private fun TumblingDiceBox(
    seat: LudoSeat,
    diceValue: Int,
    isRolling: Boolean,
    canRoll: Boolean,
    isProminent: Boolean = true,
    hasRolled: Boolean = diceValue in 1..6,
    rollId: Long = 0L,
    isLocalRollPending: Boolean = false,
    tumbleDurationMs: Int = 480,
    onRoll: () -> Unit
) {
    val visualSize = if (isProminent || canRoll) 40.dp else 34.dp
    Ludo3DTumbleDice(
        diceValue = diceValue,
        isRolling = isRolling,
        canRoll = canRoll,
        accentColor = seat.color,
        accentHighlight = seat.color,
        accentDark = seat.darkColor,
        dieSize = visualSize,
        touchTargetSize = 54.dp,
        isProminent = isProminent,
        tintBody = false,
        tumbleDurationMs = tumbleDurationMs,
        hasRolled = hasRolled,
        rollId = rollId,
        isLocalRollPending = isLocalRollPending,
        testTag = "ludo_dice_button_${seat.index}",
        modifier = Modifier.graphicsLayer { clip = false },
        onRoll = onRoll
    )
}

private class ConfettiParticle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var rotationDeg: Float,
    var rotationSpeed: Float,
    var flipPhase: Float,
    var flipSpeed: Float,
    var swayPhase: Float,
    var swayAmp: Float,
    var width: Float,
    var height: Float,
    val color: Color,
    val isStar: Boolean,
    var alpha: Float = 1f,
    val isRain: Boolean = false
)

/**
 * High-energy 2-Wave Physics-Based Canvas Victory Confetti Cannon:
 *  - Wave 1 (immediate): ~110 metallic gold, ruby, emerald, cyan & ivory ribbons + mini stars
 *    blasting upward from bottom-left & bottom-right corners with gravity, air drag, horizontal sway & 3D tumble.
 *  - Wave 2 (after 650ms alongside LudoVictoryOverlay): gentle continuous top-raining ribbons & stars.
 *  - Consumes ZERO pointer events so Rematch & Back to Lobby buttons stay 100% responsive!
 */
@Composable
private fun LudoConfettiOverlay(
    waveStage: Int,
    isMatchFinished: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = remember {
        listOf(
            Color(0xFFFFD54F), // Metallic Gold
            Color(0xFFFF3B5C), // Ruby
            Color(0xFF22C55E), // Emerald
            Color(0xFF38BDF8), // Cyan
            Color(0xFFFFFBEB)  // Ivory
        )
    }

    val particles = remember { mutableListOf<ConfettiParticle>() }
    var wave1Spawned by remember { mutableStateOf(false) }
    var wave2Spawned by remember { mutableStateOf(false) }
    var frameTick by remember { mutableLongStateOf(0L) }

    fun spawnWave1(width: Float, height: Float) {
        val rng = kotlin.random.Random(SystemClock.elapsedRealtime())
        val total = 112
        for (i in 0 until total) {
            val fromLeft = i % 2 == 0
            val originX = if (fromLeft) width * 0.06f else width * 0.94f
            val originY = height * 0.96f
            // Aim upward & inward across the arena
            val angleDeg = if (fromLeft) {
                -(46f + rng.nextFloat() * 34f)
            } else {
                -(100f + rng.nextFloat() * 34f)
            }
            val rad = angleDeg * kotlin.math.PI / 180.0
            val speed = (height * (0.85f + rng.nextFloat() * 0.72f)).coerceIn(680f, 1950f)
            val isStar = i % 5 == 0
            particles.add(
                ConfettiParticle(
                    x = originX + (rng.nextFloat() - 0.5f) * 28f,
                    y = originY + (rng.nextFloat() - 0.5f) * 18f,
                    vx = (cos(rad) * speed).toFloat(),
                    vy = (sin(rad) * speed).toFloat(),
                    rotationDeg = rng.nextFloat() * 360f,
                    rotationSpeed = (rng.nextFloat() - 0.5f) * 520f,
                    flipPhase = rng.nextFloat() * 6.28f,
                    flipSpeed = 5f + rng.nextFloat() * 8f,
                    swayPhase = rng.nextFloat() * 6.28f,
                    swayAmp = 24f + rng.nextFloat() * 44f,
                    width = if (isStar) 15f + rng.nextFloat() * 7f else 11f + rng.nextFloat() * 11f,
                    height = if (isStar) 15f + rng.nextFloat() * 7f else 6f + rng.nextFloat() * 6f,
                    color = palette[i % palette.size],
                    isStar = isStar,
                    alpha = 1f,
                    isRain = false
                )
            )
        }
    }

    fun spawnWave2(width: Float, height: Float) {
        val rng = kotlin.random.Random(SystemClock.elapsedRealtime() xor 0x5A5A5AL)
        val count = 58
        for (i in 0 until count) {
            val isStar = i % 6 == 0
            particles.add(
                ConfettiParticle(
                    x = rng.nextFloat() * width,
                    y = -rng.nextFloat() * height * 0.65f - 24f,
                    vx = (rng.nextFloat() - 0.5f) * 65f,
                    vy = 135f + rng.nextFloat() * 165f,
                    rotationDeg = rng.nextFloat() * 360f,
                    rotationSpeed = (rng.nextFloat() - 0.5f) * 260f,
                    flipPhase = rng.nextFloat() * 6.28f,
                    flipSpeed = 3.5f + rng.nextFloat() * 5.5f,
                    swayPhase = rng.nextFloat() * 6.28f,
                    swayAmp = 32f + rng.nextFloat() * 42f,
                    width = if (isStar) 13f + rng.nextFloat() * 6f else 10f + rng.nextFloat() * 9f,
                    height = if (isStar) 13f + rng.nextFloat() * 6f else 5f + rng.nextFloat() * 5f,
                    color = palette[(i + 2) % palette.size],
                    isStar = isStar,
                    alpha = 0.92f,
                    isRain = true
                )
            )
        }
    }

    var viewportW by remember { mutableStateOf(0f) }
    var viewportH by remember { mutableStateOf(0f) }

    LaunchedEffect(waveStage, viewportW, viewportH) {
        if (viewportW <= 10f || viewportH <= 10f) return@LaunchedEffect
        if (waveStage >= 1 && !wave1Spawned) {
            wave1Spawned = true
            spawnWave1(viewportW, viewportH)
        }
        if (waveStage >= 2 && !wave2Spawned) {
            wave2Spawned = true
            spawnWave2(viewportW, viewportH)
        }
    }

    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                val dt = if (lastNanos == 0L) {
                    0.016f
                } else {
                    ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                }
                lastNanos = frameNanos
                val w = viewportW
                val h = viewportH
                if (w > 10f && h > 10f && particles.isNotEmpty()) {
                    val gravity = 1180f
                    val iter = particles.iterator()
                    while (iter.hasNext()) {
                        val p = iter.next()
                        if (p.isRain) {
                            p.swayPhase += dt * 2.6f
                            p.x += (p.vx + cos(p.swayPhase) * p.swayAmp) * dt
                            p.y += p.vy * dt
                            p.rotationDeg += p.rotationSpeed * dt
                            p.flipPhase += p.flipSpeed * dt
                            if (p.y > h + 36f) {
                                if (isMatchFinished) {
                                    p.y = -24f
                                    p.x = ((p.x % w) + w) % w
                                } else {
                                    iter.remove()
                                }
                            }
                        } else {
                            // Air drag + gravity + flutter sway
                            val drag = (1f - 1.55f * dt).coerceAtLeast(0.86f)
                            p.vx *= drag
                            p.vy = p.vy * drag + gravity * dt
                            p.swayPhase += dt * 4.2f
                            p.x += (p.vx + sin(p.swayPhase) * p.swayAmp) * dt
                            p.y += p.vy * dt
                            p.rotationDeg += p.rotationSpeed * dt
                            p.flipPhase += p.flipSpeed * dt
                            if (p.y > h * 0.78f && p.vy > 0f) {
                                p.alpha = (p.alpha - dt * 1.15f).coerceAtLeast(0f)
                            }
                            if (p.y > h + 48f || p.alpha <= 0.02f) {
                                iter.remove()
                            }
                        }
                    }
                    frameTick = frameNanos
                }
            }
        }
    }

    val starPath = remember { Path() }
    Canvas(modifier = modifier) {
        if (viewportW != size.width || viewportH != size.height) {
            viewportW = size.width
            viewportH = size.height
        }
        // Subscribe to physics frame clock
        @Suppress("UNUSED_EXPRESSION")
        frameTick

        particles.forEach { p ->
            val flipScale = kotlin.math.abs(cos(p.flipPhase)).coerceIn(0.22f, 1f)
            val tint = p.color.copy(alpha = p.alpha.coerceIn(0f, 1f))
            rotate(degrees = p.rotationDeg, pivot = Offset(p.x, p.y)) {
                if (p.isStar) {
                    val outerR = p.width * 0.55f
                    val innerR = outerR * 0.45f
                    starPath.reset()
                    for (pt in 0 until 10) {
                        val r = if (pt % 2 == 0) outerR else innerR
                        val a = (-90.0 + pt * 36.0) * kotlin.math.PI / 180.0
                        val sx = p.x + (cos(a) * r).toFloat()
                        val sy = p.y + (sin(a) * r * flipScale).toFloat()
                        if (pt == 0) starPath.moveTo(sx, sy) else starPath.lineTo(sx, sy)
                    }
                    starPath.close()
                    drawPath(path = starPath, color = tint)
                } else {
                    val drawnH = (p.height * flipScale).coerceAtLeast(2f)
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(p.x - p.width / 2f, p.y - drawnH / 2f),
                        size = Size(p.width, drawnH),
                        cornerRadius = CornerRadius(2.5f, 2.5f)
                    )
                }
            }
        }
    }
}

@Composable
private fun LudoVictoryOverlay(
    boardState: LudoBoardUiState,
    boardTheme: LudoBoardTheme,
    rivalryBadgeText: String? = null,
    isLocalWinner: Boolean = true,
    onRematch: () -> Unit,
    onExit: () -> Unit
) {
    val rankings = remember(boardState.game.finishOrder, boardState.activeSeats) {
        val base = boardState.game.finishOrder.toMutableList()
        boardState.activeSeats.forEach { seat ->
            if (seat !in base) base.add(seat)
        }
        base.toList()
    }
    val tokensToWin = boardState.meta?.mode?.tokensToWin ?: LudoEngine.TOKENS_PER_SEAT
    val winnerSeat = rankings.firstOrNull()
    val winnerPlayer = winnerSeat?.let { boardState.playerBySeat(it) }
    val totalCaptures = boardState.game.captures.values.sum()
    val totalSixes = boardState.game.sixes.values.sum()
    val winnerHomeCount = winnerSeat?.let { s ->
        boardState.game.tokensForSeat(s).count { it == LudoEngine.HOME_STEP }
    } ?: tokensToWin
    val matchAwards = remember(boardState.orderedPlayers, boardState.game.matchStats, rankings) {
        LudoMatchAwardsCalculator.computeAwards(
            players = boardState.orderedPlayers,
            stats = boardState.game.matchStats,
            winnerOrder = rankings
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.78f))
            .testTag("ludo_podium_overlay"),
        contentAlignment = Alignment.Center
    ) {

        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF131622),
            border = BorderStroke(
                width = 1.6.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFFFD54F), boardTheme.innerBezel.copy(alpha = 0.4f))
                )
            ),
            shadowElevation = 20.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp)
                .widthIn(max = 440.dp)
                .tokenFResultReveal(visible = true, showGoldSweep = isLocalWinner, cornerRadius = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Crown + Top Winner Pill
                Surface(
                    shape = CircleShape,
                    color = Color(0x33FFD54F),
                    border = BorderStroke(1.2.dp, Color(0xFFFFD54F))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = Color(0xFFFFD54F),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "TOP WINNER",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.sp
                            ),
                            color = Color(0xFFFFE58F)
                        )
                    }
                }

                Text(
                    text = winnerPlayer?.displayName?.ifBlank { winnerPlayer.handle }
                        ?: winnerSeat?.let { LudoSeat.fromIndex(it).label }
                        ?: stringResource(R.string.ludo_match_complete_title),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                // 3-Tier Elevated Victory Podium (2nd left, elevated 1st center, 3rd right)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    val secondSeat = rankings.getOrNull(1)
                    val thirdSeat = rankings.getOrNull(2)

                    if (rankings.size >= 3) {
                        PodiumPedestalColumn(
                            rank = 2,
                            seatIdx = secondSeat,
                            player = secondSeat?.let { boardState.playerBySeat(it) },
                            boardTheme = boardTheme,
                            pedestalHeight = 56.dp,
                            modifier = Modifier.weight(1f)
                        )
                        PodiumPedestalColumn(
                            rank = 1,
                            seatIdx = winnerSeat,
                            player = winnerPlayer,
                            boardTheme = boardTheme,
                            pedestalHeight = 82.dp,
                            modifier = Modifier.weight(1.15f)
                        )
                        PodiumPedestalColumn(
                            rank = 3,
                            seatIdx = thirdSeat,
                            player = thirdSeat?.let { boardState.playerBySeat(it) },
                            boardTheme = boardTheme,
                            pedestalHeight = 44.dp,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        PodiumPedestalColumn(
                            rank = 1,
                            seatIdx = winnerSeat,
                            player = winnerPlayer,
                            boardTheme = boardTheme,
                            pedestalHeight = 76.dp,
                            modifier = Modifier.weight(1.15f)
                        )
                        PodiumPedestalColumn(
                            rank = 2,
                            seatIdx = secondSeat,
                            player = secondSeat?.let { boardState.playerBySeat(it) },
                            boardTheme = boardTheme,
                            pedestalHeight = 52.dp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // 4th place compact chip if 4P match
                val fourthSeat = rankings.getOrNull(3)
                if (fourthSeat != null) {
                    val fourthPlayer = boardState.playerBySeat(fourthSeat)
                    Text(
                        text = "#4  ${fourthPlayer?.displayName?.ifBlank { fourthPlayer.handle } ?: LudoSeat.fromIndex(fourthSeat).label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8)
                    )
                }

                // Match Highlights Strip (Tokens Home, Captures, Sixes)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VictoryStatChip(
                        label = "Home",
                        value = "$winnerHomeCount/$tokensToWin",
                        accent = Color(0xFF22C55E),
                        modifier = Modifier.weight(1f)
                    )
                    VictoryStatChip(
                        label = "Captures",
                        value = totalCaptures.toString(),
                        accent = Color(0xFFFF3B5C),
                        modifier = Modifier.weight(1f)
                    )
                    VictoryStatChip(
                        label = "Sixes",
                        value = totalSixes.toString(),
                        accent = Color(0xFFFFD54F),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Updated Head-to-Head Rivalry Badge
                if (!rivalryBadgeText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0x24FFD54F),
                        border = BorderStroke(1.dp, Color(0x99FFD54F)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ludo_victory_rivalry_badge")
                    ) {
                        Text(
                            text = rivalryBadgeText,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            ),
                            color = Color(0xFFFFE58F),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                // Funny Post-Match MVP Awards Strip
                if (matchAwards.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "MATCH AWARDS",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.1.sp,
                                fontSize = 10.sp
                            ),
                            color = Color(0xFFFFD54F)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .testTag("ludo_match_awards_row"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            matchAwards.forEach { award ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFF1D2234),
                                    border = BorderStroke(1.dp, Color(0x55FFD54F)),
                                    modifier = Modifier.width(148.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(text = award.emoji, fontSize = 15.sp)
                                            Text(
                                                text = award.title,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 11.sp
                                                ),
                                                color = Color(0xFFFFE58F),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = award.playerHandle,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp
                                            ),
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = award.subtitle,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = Color(0xFF94A3B8),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                var showLudoFlexCard by remember(boardState.meta?.roomCode) { mutableStateOf(false) }

                com.example.ui.flex.FlexCardActionButton(
                    text = "Share Flex Card",
                    onClick = { showLudoFlexCard = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ludo_flex_card_button")
                )

                GradientActionButton(
                    text = "Play Again (Rematch)",
                    icon = Icons.Rounded.Replay,
                    onClick = onRematch,
                    modifier = Modifier.testTag("ludo_rematch_button")
                )

                if (showLudoFlexCard) {
                    val flexData = remember(boardState.meta?.roomCode, rivalryBadgeText) {
                        com.example.ui.flex.FlexCardData.LudoMatchFlex.fromLudoBoard(
                            boardState = boardState,
                            rivalryBadgeText = rivalryBadgeText
                        )
                    }
                    com.example.ui.flex.FlexCardPreviewSheet(
                        data = flexData,
                        onDismiss = { showLudoFlexCard = false }
                    )
                }

                OutlinedButton(
                    onClick = onExit,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF3B445B)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("ludo_podium_exit_button")
                ) {
                    Text(
                        text = "Back to Lobby",
                        color = Color(0xFFE2E8F0),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun PodiumPedestalColumn(
    rank: Int,
    seatIdx: Int?,
    player: LudoPlayer?,
    boardTheme: LudoBoardTheme,
    pedestalHeight: Dp,
    modifier: Modifier = Modifier
) {
    val seatColor = seatIdx?.let { boardTheme.seatPalette(it).primary } ?: Color(0xFF64748B)
    val pedestalBrush = when (rank) {
        1 -> Brush.verticalGradient(listOf(Color(0xFFFFD54F), Color(0xFFB45309)))
        2 -> Brush.verticalGradient(listOf(Color(0xFFE2E8F0), Color(0xFF64748B)))
        else -> Brush.verticalGradient(listOf(Color(0xFFFDBA74), Color(0xFF9A3412)))
    }
    val rankLabel = when (rank) {
        1 -> "#1"
        2 -> "#2"
        else -> "#3"
    }
    val displayLabel = player?.displayName?.ifBlank { player.handle }
        ?: seatIdx?.let { LudoSeat.fromIndex(it).label }
        ?: "—"

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (rank == 1) {
            Text(text = "👑", fontSize = 18.sp)
        }
        Box(
            modifier = Modifier
                .size(if (rank == 1) 52.dp else 40.dp)
                .clip(CircleShape)
                .background(seatColor.copy(alpha = 0.28f))
                .padding(3.dp),
            contentAlignment = Alignment.Center
        ) {
            UserAvatar(
                name = displayLabel,
                photoUrl = player?.photoUrl.orEmpty(),
                size = if (rank == 1) 44.dp else 34.dp
            )
        }
        Text(
            text = displayLabel,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (rank == 1) FontWeight.ExtraBold else FontWeight.SemiBold
            ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(pedestalHeight)
                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 6.dp, bottomEnd = 6.dp))
                .background(pedestalBrush),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = rankLabel,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                color = if (rank <= 2) Color(0xFF1A1205) else Color.White
            )
        }
    }
}

@Composable
private fun VictoryStatChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF1B2032),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF94A3B8)
            )
        }
    }
}

