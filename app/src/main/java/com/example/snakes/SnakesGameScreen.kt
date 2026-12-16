package com.example.snakes

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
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
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import com.example.data.DjPlaybackStatus
import com.example.data.FeedbackManager
import com.example.data.RoomDjState
import com.example.data.VoiceCallManager
import com.example.data.feedback.FeedbackEvent
import com.example.data.feedback.FeedbackEventKind
import com.example.data.feedback.FeedbackOrigin
import com.example.games.tokenFResultReveal
import com.example.ludo.LudoSoundboardSting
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
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorganMotion
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.safeCutoutTopPadding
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

private data class ActivePawnMotion(
    val uid: String,
    val xPx: Float,
    val yPx: Float,
    val liftPx: Float = 0f,
    val wobbleDeg: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val showSharedHalo: Boolean = false
)

private data class TileBurstEffect(
    val square: Int,
    val isLadder: Boolean,
    val progress: Float
)

private data class LadderSparkleTrail(
    val startSq: Int,
    val endSq: Int,
    val progress: Float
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
    val isMyTurn = meta.status == SnakesRoomStatus.PLAYING &&
        game.phase == SnakesGamePhase.ROLLING &&
        game.turnUid == currentUserId
    val isFinished = meta.status == SnakesRoomStatus.FINISHED || game.phase == SnakesGamePhase.FINISHED
    val isRoomHost = !uiState.isSoloMode && meta.hostUid == currentUserId && currentUserId.isNotBlank()

    var showLeaveDialog by remember { mutableStateOf(false) }
    var showHostPlayersDialog by remember(meta.roomCode) { mutableStateOf(false) }
    var pendingRemovePlayer by remember(meta.roomCode) { mutableStateOf<SnakesPlayer?>(null) }
    var showThemeMenu by remember { mutableStateOf(false) }
    var showQuickReactionTray by remember { mutableStateOf(false) }
    var boardSizePx by remember { mutableIntStateOf(0) }
    var replyQuoteTarget by remember { mutableStateOf<String?>(null) }

    val dismissAllLocalSheets: () -> Unit = {
        showRoomDjSheet = false
        showVoiceControlSheet = false
        selectedPlayerForAction = null
        showQuickReactionTray = false
    }

    // Strict visual separation: pawns, HUD square numbers, and top ticker are driven ONLY by
    // the 4-stage animation state machine — never spoiling or teleporting ahead of the motion!
    val displayedPositions = remember(meta.roomCode) { mutableStateMapOf<String, Int>() }
    var activeMotion by remember { mutableStateOf<ActivePawnMotion?>(null) }
    var activeBurst by remember { mutableStateOf<TileBurstEffect?>(null) }
    var activeSparkles by remember { mutableStateOf<LadderSparkleTrail?>(null) }
    var isAnimatingTurn by remember { mutableStateOf(false) }
    var displayedDiceValue by remember(meta.roomCode) { mutableIntStateOf(game.diceValue.coerceIn(1, 6)) }
    val diceTiltAnim = remember { Animatable(0f) }
    val diceScaleAnim = remember { Animatable(1f) }
    val boardShakeAnim = remember { Animatable(0f) }
    var lockedShakeUid by remember { mutableStateOf<String?>(null) }
    val lockedShakeAnim = remember { Animatable(0f) }

    var displayedTickerText by remember(meta.roomCode) {
        mutableStateOf(
            if (isMyTurn) "Your Turn • Roll 1 to unlock"
            else "${room.players[game.turnUid]?.bestName ?: "Player"}'s Turn"
        )
    }
    var displayedEventType by remember(meta.roomCode) { mutableStateOf<SnakesEventType?>(SnakesEventType.NORMAL) }
    val reducedMotion = LocalReducedMotion.current
    var lastAnimatedRollId by remember(meta.roomCode) { mutableStateOf("") }
    var showVictoryConfetti by remember(meta.roomCode) { mutableStateOf(false) }
    val confettiProgress = remember { Animatable(0f) }

    LaunchedEffect(meta.roomCode) {
        FeedbackManager.initializeRoomRevision(meta.roomCode, game.turnNumber.toLong())
    }

    // Tappable 6-second speech-pill popups per player UID
    val activeSpeechByUid = remember(meta.roomCode) { mutableStateMapOf<String, ActiveSpeechPopup>() }

    // Keep latest references available inside roll animation without restarting LaunchedEffect
    val latestRoom by rememberUpdatedState(room)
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

    val hostKeyboardController = LocalSoftwareKeyboardController.current
    val hostFocusManager = LocalFocusManager.current
    LaunchedEffect(uiState.isChatOpen) {
        if (!uiState.isChatOpen) {
            hostFocusManager.clearFocus(force = true)
            hostKeyboardController?.hide()
        }
    }

    BackHandler(enabled = true) {
        if (uiState.isChatOpen) {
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
                val myPos = room.positionOf(currentUserId)
                displayedTickerText = when {
                    isFinished -> "🏆 ${room.players[game.winnerUid]?.bestName ?: "Winner"} Wins!"
                    isMyTurn && myPos == 0 -> "Your Turn • Roll 1 to unlock"
                    isMyTurn -> "Your Turn • Tap Dice"
                    uiState.isSoloMode && game.turnUid == SnakesViewModel.BOT_VIPER_UID -> "Viper Bot is thinking..."
                    else -> "${room.players[game.turnUid]?.bestName ?: "Player"}'s Turn"
                }
            }
        }
    }

    // Turn alert chime when turn hands over to local player after animations complete
    var prevMyTurn by remember(meta.roomCode) { mutableStateOf(false) }
    LaunchedEffect(isMyTurn, isAnimatingTurn) {
        if (isMyTurn && !isAnimatingTurn && !prevMyTurn && game.turnNumber > 0) {
            FeedbackManager.playTurnAlert()
        }
        prevMyTurn = isMyTurn && !isAnimatingTurn
    }

    // Turn timer countdown (paused while animating a turn)
    var turnRemainingFraction by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(game.turnUid, game.turnStartedAt, game.phase, isAnimatingTurn) {
        if (game.phase != SnakesGamePhase.ROLLING || isFinished) {
            turnRemainingFraction = 0f
            return@LaunchedEffect
        }
        if (isAnimatingTurn) {
            turnRemainingFraction = 1f
            return@LaunchedEffect
        }
        val startAt = if (game.turnStartedAt > 0L) game.turnStartedAt else System.currentTimeMillis()
        while (true) {
            val elapsed = (System.currentTimeMillis() - startAt).coerceAtLeast(0L)
            turnRemainingFraction = (1f - elapsed.toFloat() / TURN_TIMER_MS.toFloat()).coerceIn(0f, 1f)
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
    // 4-STAGE STRICT SEQUENTIAL TURN CHOREOGRAPHY (keyed strictly on `game.lastRoll?.rollId`)
    // ============================================================================================
    var isDiceRolling by remember(meta.roomCode) { mutableStateOf(false) }
    var isDiceRollingFast by remember(meta.roomCode) { mutableStateOf(false) }
    val currentRollId = game.lastRoll?.rollId.orEmpty()
    LaunchedEffect(currentRollId) {
        val roll = latestRoom.game.lastRoll ?: return@LaunchedEffect
        if (roll.rollId.isBlank() || roll.rollId == lastAnimatedRollId) return@LaunchedEffect

        // Wait up to 15 frames if board measurement hasn't completed yet
        var waitFrames = 0
        while (boardSizePx <= 0 && waitFrames < 15) {
            withFrameNanos { }
            waitFrames++
        }
        val boardF = boardSizePx.coerceAtLeast(360).toFloat()
        val cellPx = boardF / 10f

        lastAnimatedRollId = roll.rollId
        isAnimatingTurn = true
        latestOnTurnAnimStarted(roll.rollId)

        val rollerName = latestRoom.players[roll.rollerUid]?.bestName ?: "Player"
        val isMyRoll = roll.rollerUid == currentUserId
        val rollOrigin = if (isMyRoll) FeedbackOrigin.LOCAL else FeedbackOrigin.REMOTE
        val fourDpPx = with(density) { 4.dp.toPx() }

        if (reducedMotion) {
            displayedDiceValue = roll.value.coerceIn(1, 6)
            isDiceRolling = false
            isDiceRollingFast = false
            displayedPositions[roll.rollerUid] = roll.finalPos
            if (roll.bumpedVictimUid.isNotBlank() && roll.bumpedToPos > 0) {
                displayedPositions[roll.bumpedVictimUid] = roll.bumpedToPos
            }
            activeMotion = null
            activeBurst = null
            activeSparkles = null
            val kind = when {
                roll.bumpedVictimUid.isNotBlank() -> FeedbackEventKind.GAME_CAPTURE
                roll.eventType == SnakesEventType.LADDER || roll.eventType == SnakesEventType.SNAKE -> FeedbackEventKind.GAME_SNAKE_OR_LADDER
                roll.eventType == SnakesEventType.LOCKED_NEED_ONE || roll.eventType == SnakesEventType.TRIPLE_ONE ||
                    roll.eventType == SnakesEventType.TRIPLE_SIX || roll.eventType == SnakesEventType.OVERSHOOT -> FeedbackEventKind.GAME_INVALID
                roll.fromPos == 0 && roll.finalPos == 1 -> FeedbackEventKind.GAME_SPECIAL_LAND
                else -> FeedbackEventKind.GAME_BOARD_LAND
            }
            FeedbackManager.dispatch(
                FeedbackEvent(
                    id = "snakes_reduced_${roll.rollId}",
                    kind = kind,
                    origin = rollOrigin,
                    roomId = meta.roomCode,
                    revision = roll.rollId.hashCode().toLong()
                )
            )
            lastAnimatedRollId = roll.rollId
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
            val center = SnakesBoardGeometry.squareCenterPx(square, boardF)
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
            // STAGE 1: Per-turn Frame-Synced 3D Dice Tumble (fast ONLY for offline/paused AI turns)
            // ------------------------------------------------------------------------------------
            val rollerPlayer = latestRoom.players[roll.rollerUid]
            val isRollerOfflineAi = !uiState.isSoloMode &&
                rollerPlayer != null &&
                !rollerPlayer.isLeft &&
                !rollerPlayer.isBot &&
                !rollerPlayer.isOnline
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
            displayedTickerText = "$rollerName is rolling..."
            displayedEventType = SnakesEventType.NORMAL
            isDiceRollingFast = isRollerOfflineAi
            isDiceRolling = true
            withFrameNanos { }

            tumbleDelays.forEachIndexed { stepIdx, stepDelayMs ->
                displayedDiceValue = tumbleFaces.getOrElse(stepIdx) { ((stepIdx * 2 + roll.value) % 6) + 1 }
                delay(stepDelayMs)
            }
            displayedDiceValue = roll.value.coerceIn(1, 6)
            isDiceRolling = false
            isDiceRollingFast = false
            FeedbackManager.dispatch(
                FeedbackEvent(
                    id = "snakes_dice_${roll.rollId}",
                    kind = if (roll.value == 1) FeedbackEventKind.GAME_DICE_SETTLE_SIX else FeedbackEventKind.GAME_DICE_SETTLE,
                    origin = rollOrigin,
                    roomId = meta.roomCode,
                    revision = roll.rollId.hashCode().toLong()
                )
            )
            delay(95L)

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
                // STAGE 2: Butter-Smooth Continuous Parabolic Hop Chain (Zero Inter-Hop Stutter!)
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
                val hopProgress = Animatable(0f)

                walkSteps.forEachIndexed { stepIdx, targetSq ->
                    val isFinalWalkStep = stepIdx == walkSteps.lastIndex
                    val (endPt, endScale) = if (isFinalWalkStep && !hasFollowUpSlideOrClimb) {
                        slotForSquare(targetSq, roll.rollerUid)
                    } else {
                        SnakesBoardGeometry.squareCenterPx(targetSq, boardF) to 1.0f
                    }
                    val startPt = currPt
                    val startScale = currScale

                    hopProgress.snapTo(0f)
                    hopProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing)
                    ) {
                        val t = value
                        val x = startPt.x + (endPt.x - startPt.x) * t
                        val y = startPt.y + (endPt.y - startPt.y) * t
                        val parabolic = (4f * t * (1f - t)).coerceIn(0f, 1f)
                        val lift = parabolic * fourDpPx
                        val baseScale = startScale + (endScale - startScale) * t
                        val bounceScale = 1f + 0.15f * parabolic
                        val (stretchX, stretchY) = if (t > 0.85f) {
                            val u = (t - 0.85f) / 0.15f
                            (1f + 0.035f * (1f - u)) to (1f - 0.035f * (1f - u))
                        } else {
                            1f to 1f
                        }
                        activeMotion = ActivePawnMotion(
                            uid = roll.rollerUid,
                            xPx = x,
                            yPx = y,
                            liftPx = lift,
                            scaleX = baseScale * bounceScale * stretchX,
                            scaleY = baseScale * bounceScale * stretchY,
                            showSharedHalo = isFinalWalkStep && !hasFollowUpSlideOrClimb && endScale < 0.95f && t > 0.72f
                        )
                    }
                    displayedPositions[roll.rollerUid] = targetSq
                    if (isFinalWalkStep && !hasFollowUpSlideOrClimb && roll.bumpedVictimUid.isBlank()) {
                        val landingKind = if (roll.fromPos == 0 && roll.finalPos == 1) {
                            FeedbackEventKind.GAME_SPECIAL_LAND
                        } else {
                            FeedbackEventKind.GAME_BOARD_LAND
                        }
                        FeedbackManager.dispatch(
                            FeedbackEvent(
                                id = "snakes_land_${roll.rollId}",
                                kind = landingKind,
                                origin = rollOrigin,
                                roomId = meta.roomCode
                            )
                        )
                    } else if (!isFinalWalkStep) {
                        FeedbackManager.dispatch(
                            FeedbackEvent(
                                id = "snakes_hop_${roll.rollId}_$stepIdx",
                                kind = FeedbackEventKind.GAME_HOP_GRAIN,
                                origin = rollOrigin,
                                roomId = meta.roomCode
                            )
                        )
                    }
                    currPt = endPt
                    currScale = endScale
                }

                if (roll.eventType == SnakesEventType.OVERSHOOT) {
                    displayedTickerText = "$rollerName needs exact ${100 - roll.fromPos} to win!"
                    displayedEventType = SnakesEventType.OVERSHOOT
                    FeedbackManager.playInvalidAction()
                    delay(460L)
                }

                // --------------------------------------------------------------------------------
                // STAGE 3: Audio-Locked Ladder Climb / Bézier Snake Slide / Triple-1 Burn / Bump
                // --------------------------------------------------------------------------------
                when (roll.eventType) {
                    SnakesEventType.LADDER -> {
                        val ladderBaseCenter = SnakesBoardGeometry.squareCenterPx(roll.walkEndPos, boardF)
                        val (finalPt, finalScale) = slotForSquare(roll.finalPos, roll.rollerUid)
                        val finalOffsetFromCenter = finalPt - SnakesBoardGeometry.squareCenterPx(roll.finalPos, boardF)

                        // Brief 200ms golden aura at ladder base while keeping pawn seamlessly anchored
                        val burstAnim = Animatable(0f)
                        burstAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
                        ) {
                            activeMotion = ActivePawnMotion(
                                uid = roll.rollerUid,
                                xPx = ladderBaseCenter.x,
                                yPx = ladderBaseCenter.y,
                                liftPx = value * cellPx * 0.10f,
                                scaleX = 1f + value * 0.06f,
                                scaleY = 1f + value * 0.06f
                            )
                            activeBurst = TileBurstEffect(
                                square = roll.walkEndPos,
                                isLadder = true,
                                progress = value
                            )
                        }
                        activeBurst = null

                        // Follow smooth eased path; single WOOD/H2 contact at destination (skip intermediate rattle)
                        displayedTickerText = "🪜 $rollerName climbing ${roll.walkEndPos} → ${roll.finalPos}!"
                        displayedEventType = SnakesEventType.LADDER
                        withFrameNanos { }

                        val bobAmpPx = with(density) { 2.6.dp.toPx() }
                        val climbAnim = Animatable(0f)
                        climbAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 520, easing = MorganMotion.ArriveEasing)
                        ) {
                            val t = value
                            val pt = SnakesBoardGeometry.evaluateLadderPoint(
                                startSq = roll.walkEndPos,
                                endSq = roll.finalPos,
                                t = t,
                                boardSizePx = boardF,
                                theme = effectiveTheme
                            )
                            val slotBlend = ((t - 0.70f) / 0.30f).coerceIn(0f, 1f)
                            val x = pt.x + finalOffsetFromCenter.x * slotBlend
                            val y = pt.y + finalOffsetFromCenter.y * slotBlend
                            val bob = kotlin.math.abs(sin(t * PI * 4.0)).toFloat() * bobAmpPx * (1f - slotBlend * 0.8f)
                            val curScale = 1.02f * (1f - slotBlend) + finalScale * slotBlend
                            activeMotion = ActivePawnMotion(
                                uid = roll.rollerUid,
                                xPx = x,
                                yPx = y,
                                liftPx = bob + cellPx * 0.14f * (1f - slotBlend),
                                scaleX = curScale,
                                scaleY = curScale,
                                showSharedHalo = finalScale < 0.95f && slotBlend > 0.5f
                            )
                            activeSparkles = LadderSparkleTrail(
                                startSq = roll.walkEndPos,
                                endSq = roll.finalPos,
                                progress = t
                            )
                        }
                        if (roll.bumpedVictimUid.isBlank()) {
                            FeedbackManager.dispatch(
                                FeedbackEvent(
                                    id = "snakes_ladder_${roll.rollId}",
                                    kind = FeedbackEventKind.GAME_SNAKE_OR_LADDER,
                                    origin = rollOrigin,
                                    roomId = meta.roomCode
                                )
                            )
                        }
                        // Token G landing squash at ladder destination (1.035 / 0.965 in 40ms -> 130ms)
                        val topPop = Animatable(0f)
                        topPop.animateTo(1f, tween(durationMillis = 130, easing = MorganMotion.ArriveEasing)) {
                            val wave = sin(value * PI).toFloat()
                            activeMotion = ActivePawnMotion(
                                uid = roll.rollerUid,
                                xPx = finalPt.x,
                                yPx = finalPt.y,
                                liftPx = 0f,
                                scaleX = finalScale * (1f + 0.035f * wave),
                                scaleY = finalScale * (1f - 0.035f * wave),
                                showSharedHalo = finalScale < 0.95f
                            )
                        }
                        displayedPositions[roll.rollerUid] = roll.finalPos
                        activeSparkles = null
                        activeMotion = null
                        delay(120L)
                    }

                    SnakesEventType.SNAKE -> {
                        val (finalPt, finalScale) = slotForSquare(roll.finalPos, roll.rollerUid)
                        val finalOffsetFromCenter = finalPt - SnakesBoardGeometry.squareCenterPx(roll.finalPos, boardF)

                        // Follow smooth eased path without board tremor shake; single WOOD/H2 contact at destination
                        displayedTickerText = "🐍 Ouch! $rollerName slid ${roll.walkEndPos} → ${roll.finalPos}"
                        displayedEventType = SnakesEventType.SNAKE
                        withFrameNanos { }

                        val slideAnim = Animatable(0f)
                        slideAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 600, easing = MorganMotion.ArriveEasing)
                        ) {
                            val t = value
                            val pt = SnakesBoardGeometry.evaluateSnakePoint(
                                headSq = roll.walkEndPos,
                                tailSq = roll.finalPos,
                                t = t,
                                boardSizePx = boardF,
                                theme = effectiveTheme
                            )
                            val normal = SnakesBoardGeometry.evaluateSnakeNormal(
                                headSq = roll.walkEndPos,
                                tailSq = roll.finalPos,
                                t = t,
                                boardSizePx = boardF,
                                theme = effectiveTheme
                            )
                            val slotBlend = ((t - 0.72f) / 0.28f).coerceIn(0f, 1f)
                            val envelope = sin(t * PI).toFloat()
                            val sway = sin(t * PI * 5.0).toFloat() * (cellPx * 0.07f) * envelope
                            val x = pt.x + normal.x * sway + finalOffsetFromCenter.x * slotBlend
                            val y = pt.y + normal.y * sway + finalOffsetFromCenter.y * slotBlend
                            val curScale = 0.99f * (1f - slotBlend) + finalScale * slotBlend
                            activeMotion = ActivePawnMotion(
                                uid = roll.rollerUid,
                                xPx = x,
                                yPx = y,
                                liftPx = cellPx * 0.08f * (1f - slotBlend),
                                wobbleDeg = sin(t * PI * 5.0).toFloat() * 14f * envelope,
                                scaleX = curScale,
                                scaleY = curScale,
                                showSharedHalo = finalScale < 0.95f && slotBlend > 0.5f
                            )
                        }
                        if (roll.bumpedVictimUid.isBlank()) {
                            FeedbackManager.dispatch(
                                FeedbackEvent(
                                    id = "snakes_snake_${roll.rollId}",
                                    kind = FeedbackEventKind.GAME_SNAKE_OR_LADDER,
                                    origin = rollOrigin,
                                    roomId = meta.roomCode
                                )
                            )
                        }
                        // Token G landing squash at snake tail
                        val thudAnim = Animatable(0f)
                        thudAnim.animateTo(1f, tween(durationMillis = 130, easing = MorganMotion.ArriveEasing)) {
                            val wave = sin(value * PI).toFloat()
                            activeMotion = ActivePawnMotion(
                                uid = roll.rollerUid,
                                xPx = finalPt.x,
                                yPx = finalPt.y,
                                liftPx = 0f,
                                scaleX = finalScale * (1f + 0.035f * wave),
                                scaleY = finalScale * (1f - 0.035f * wave),
                                showSharedHalo = finalScale < 0.95f
                            )
                        }
                        displayedPositions[roll.rollerUid] = roll.finalPos
                        activeMotion = null
                        delay(140L)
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
                            val returnAnim = Animatable(0f)
                            returnAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing)
                            ) {
                                val t = value
                                val curScale = startScale + (endScale - startScale) * t
                                activeMotion = ActivePawnMotion(
                                    uid = roll.rollerUid,
                                    xPx = startPt.x + (endPt.x - startPt.x) * t,
                                    yPx = startPt.y + (endPt.y - startPt.y) * t,
                                    liftPx = sin(t * PI).toFloat() * (cellPx * 0.35f),
                                    scaleX = curScale,
                                    scaleY = curScale
                                )
                            }
                        }
                        displayedPositions[roll.rollerUid] = roll.finalPos
                        activeMotion = null
                        delay(240L)
                    }

                    else -> {
                        activeMotion = null
                    }
                }

                // Rival Chaos Tile Bump notification + smooth victim knockback glide
                if (roll.bumpedVictimUid.isNotBlank()) {
                    val victimName = latestRoom.players[roll.bumpedVictimUid]?.bestName ?: "Rival"
                    val victimFromSq = displayedPositions[roll.bumpedVictimUid] ?: roll.walkEndPos
                    FeedbackManager.dispatch(
                        FeedbackEvent(
                            id = "snakes_bump_${roll.rollId}",
                            kind = FeedbackEventKind.GAME_CAPTURE,
                            origin = rollOrigin,
                            roomId = meta.roomCode
                        )
                    )
                    displayedTickerText = "💥 $rollerName bumped $victimName to Sq ${roll.bumpedToPos}!"
                    displayedEventType = SnakesEventType.BUMP
                    if (victimFromSq in 1..100 && roll.bumpedToPos in 1..100 && victimFromSq != roll.bumpedToPos) {
                        val vStart = SnakesBoardGeometry.squareCenterPx(victimFromSq, boardF)
                        val (vEnd, vScale) = slotForSquare(roll.bumpedToPos, roll.bumpedVictimUid)
                        val bumpAnim = Animatable(0f)
                        bumpAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
                        ) {
                            val t = value
                            activeMotion = ActivePawnMotion(
                                uid = roll.bumpedVictimUid,
                                xPx = vStart.x + (vEnd.x - vStart.x) * t,
                                yPx = vStart.y + (vEnd.y - vStart.y) * t,
                                liftPx = sin(t * PI).toFloat() * (cellPx * 0.42f),
                                wobbleDeg = sin(t * PI * 3.0).toFloat() * 14f,
                                scaleX = 1f + (vScale - 1f) * t,
                                scaleY = 1f + (vScale - 1f) * t
                            )
                        }
                        activeMotion = null
                    }
                    displayedPositions[roll.bumpedVictimUid] = roll.bumpedToPos
                    delay(240L)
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
                    "Bonus Roll! • Tap Dice"
                nextUid == currentUserId && myPosNow == 0 ->
                    "Your Turn • Roll 1 to unlock"
                nextUid == currentUserId ->
                    "Your Turn • Tap Dice"
                uiState.isSoloMode && nextUid == SnakesViewModel.BOT_VIPER_UID ->
                    "Viper Bot is thinking..."
                else -> "$nextPlayerName's Turn"
            }
            displayedEventType = SnakesEventType.NORMAL
        } finally {
            isDiceRolling = false
            isDiceRollingFast = false
            activeMotion = null
            activeBurst = null
            activeSparkles = null
            lockedShakeUid = null
            boardShakeAnim.snapTo(0f)
            diceTiltAnim.snapTo(0f)
            diceScaleAnim.snapTo(1f)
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
            // Zone 1: Unified Slim 48.dp Top Bar (Max 4 items + dynamic DJ micro-pill when playing)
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

            GameTopBar(
                titleLabel = if (uiState.isSoloMode) "SNAKES · SOLO" else "SNAKES · ${orderedPlayers.size}P",
                voiceChannelId = snakesVoiceChannelId,
                voicePlayers = voicePlayers,
                isSoloMode = uiState.isSoloMode,
                roomDjState = roomDjState,
                djPalette = djPalette,
                soundEnabled = soundEnabled,
                hapticsEnabled = hapticsEnabled,
                unreadChatCount = uiState.unreadChatCount,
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
                applyCutoutPadding = false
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
                    val boardBitmap = remember(boardSizePx, effectiveTheme) {
                        if (boardSizePx > 0) SnakesBoardCache.getOrRender(boardSizePx, effectiveTheme) else null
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
                    val localHaloPulse = if (!reducedMotion) {
                        val pulseTransition = rememberInfiniteTransition(label = "snakes_local_token_halo")
                        pulseTransition.animateFloat(
                            initialValue = 0f,
                            targetValue = 1f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(1_250, easing = FastOutSlowInEasing),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "snakes_local_token_halo_t"
                        ).value
                    } else {
                        0.5f
                    }
                    // Dynamic Gameplay Overlay Canvas (bursts, sparkles, active & stationary pawns)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val bSize = size.minDimension
                        val cell = bSize / 10f

                        // Golden ladder glow ring OR crimson snake bite pulse
                        activeBurst?.let { burst ->
                            val center = SnakesBoardGeometry.squareCenterPx(burst.square, bSize)
                            val ringColor = if (burst.isLadder) Color(0xFFFFD166) else Color(0xFFE63946)
                            val radius = cell * (0.34f + burst.progress * 0.42f)
                            val alpha = (1f - burst.progress * 0.75f).coerceIn(0.15f, 0.9f)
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
                        activeSparkles?.let { trail ->
                            for (i in 0 until 6) {
                                val t = (trail.progress - i * 0.065f).coerceIn(0f, 1f)
                                if (t > 0.02f) {
                                    val pt = SnakesBoardGeometry.evaluateLadderPoint(
                                        startSq = trail.startSq,
                                        endSq = trail.endSq,
                                        t = t,
                                        boardSizePx = bSize,
                                        theme = effectiveTheme
                                    )
                                    val jitterX = sin((i * 1.9 + trail.progress * 12.0)).toFloat() * cell * 0.16f
                                    val sparkAlpha = ((1f - i * 0.15f) * (1f - trail.progress * 0.3f)).coerceIn(0.15f, 0.95f)
                                    drawCircle(
                                        color = Color(0xFFFFE588).copy(alpha = sparkAlpha),
                                        radius = (cell * (0.09f - i * 0.01f)).coerceAtLeast(2f),
                                        center = Offset(pt.x + jitterX, pt.y)
                                    )
                                }
                            }
                        }

                        // Group stationary on-board pawns (`pos in 1..100`) by square; removed (LEFT) players vanish completely
                        val stationaryBySquare = linkedMapOf<Int, MutableList<SnakesPlayer>>()
                        orderedPlayers.forEach { p ->
                            if (p.isLeft) return@forEach
                            if (activeMotion?.uid == p.uid) return@forEach
                            val pos = displayedPositions[p.uid] ?: room.positionOf(p.uid)
                            if (pos in 1..100) {
                                stationaryBySquare.getOrPut(pos) { mutableListOf() }.add(p)
                            }
                        }

                        // Subtle active-turn floor halo beneath stationary active player
                        orderedPlayers.forEach { p ->
                            if (!p.isLeft && !isFinished && game.turnUid == p.uid && activeMotion?.uid != p.uid) {
                                val pos = displayedPositions[p.uid] ?: room.positionOf(p.uid)
                                if (pos in 1..100) {
                                    val center = SnakesBoardGeometry.squareCenterPx(pos, bSize)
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
                            val baseCenter = SnakesBoardGeometry.squareCenterPx(sq, bSize)
                            val count = group.size
                            // Draw back-to-front by Y so lower-left pawn overlaps upper-right cleanly
                            val positioned = group.mapIndexed { idx, player ->
                                val (slotOffset, slotScale) = SnakesBoardGeometry.pawnSlotLayout(idx, count, cell)
                                Triple(player, baseCenter + slotOffset, slotScale)
                            }.sortedBy { it.second.y }

                            positioned.forEach { (player, centerPt, slotScale) ->
                                // Subtle pulsing halo identifying the local player's token on the upright 10x10 board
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

                        // Render actively hopping / climbing / sliding pawn on top with sub-pixel smoothness
                        activeMotion?.let { motion ->
                            val player = room.players[motion.uid]
                            if (player != null && !player.isLeft) {
                                drawSculptedSnakesPawn(
                                    seat = player.seatEnum,
                                    center = Offset(motion.xPx, motion.yPx),
                                    cellSizePx = cell,
                                    liftPx = motion.liftPx,
                                    scaleX = motion.scaleX,
                                    scaleY = motion.scaleY,
                                    wobbleDeg = motion.wobbleDeg,
                                    showSharedHalo = motion.showSharedHalo
                                )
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
                                Color(0xFFF59E0B).copy(alpha = 0.65f)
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
                                items(LudoSoundboardSting.entries, key = { it.key }) { sting ->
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
                                        color = Color(0xFFF59E0B).copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.55f)),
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
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                QUICK_SNAKES_EMOJIS.forEach { emoji ->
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
                        color = if (showSnakesSoundboard) Color(0xFFF59E0B).copy(alpha = 0.25f) else colors.surface,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (showSnakesSoundboard) Color(0xFFF59E0B) else colors.hairline.copy(alpha = 0.65f)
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

                // Strictly clipped Dice container so roll animation NEVER overflows the pod border!
                val canTapDice = isMyTurn && !isAnimatingTurn && !uiState.isSubmittingRoll && !isFinished
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clipToBounds(),
                    contentAlignment = Alignment.Center
                ) {
                    Snakes3DDiceButton(
                        value = displayedDiceValue,
                        canRoll = canTapDice,
                        isRolling = isDiceRolling,
                        tumbleDurationMs = if (isDiceRollingFast) 210 else 520,
                        accentColor = myPlayer?.seatEnum?.accentColor ?: colors.primary,
                        onClick = {
                            if (canTapDice) {
                                onRollDice()
                            } else if (!isFinished && !isAnimatingTurn) {
                                FeedbackManager.playInvalidAction()
                            }
                        }
                    )
                }
            }
        }

        // Victory Confetti Overlay
        if (showVictoryConfetti && confettiProgress.value < 0.99f) {
            VictoryConfettiLayer(
                progress = confettiProgress.value,
                modifier = Modifier.fillMaxSize()
            )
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

        // Isolated Table Chat Drawer Overlay (scrim prevents board resize on keyboard open!)
        if (uiState.isChatOpen) {
            SnakesChatDrawerOverlay(
                messages = room.chatMessages,
                currentUserId = currentUserId,
                replyQuote = replyQuoteTarget,
                onClearReplyQuote = { replyQuoteTarget = null },
                onSendText = { txt ->
                    val payload = if (!replyQuoteTarget.isNullOrBlank()) {
                        "↩️ ${replyQuoteTarget}\n$txt"
                    } else {
                        txt
                    }
                    replyQuoteTarget = null
                    onSendChatMessage(payload, false)
                },
                onSendSticker = { stickerPayload ->
                    replyQuoteTarget = null
                    onSendChatMessage(stickerPayload, true)
                },
                onClose = {
                    replyQuoteTarget = null
                    onToggleChatDrawer(false)
                }
            )
        }

        // Leave Confirmation Dialog
        if (showLeaveDialog) {
            AlertDialog(
                onDismissRequest = { showLeaveDialog = false },
                title = { Text("Leave Match?") },
                text = {
                    Text(
                        if (uiState.isSoloMode) "Exit your solo Snakes & Ladders game vs Viper Bot?"
                        else "Leave room #${meta.roomCode}? You can start or join a new match anytime."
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

    // Crisp espresso cutout + vivid seat-accented halo ring when 2+ pawns share a square
    if (showSharedHalo) {
        val haloCenter = Offset(center.x, center.y + cellSizePx * 0.10f)
        val haloRx = cellSizePx * 0.34f * avgScale
        val haloRy = cellSizePx * 0.165f * avgScale
        drawOval(
            color = Color(0xCC120D0A),
            topLeft = Offset(haloCenter.x - haloRx * 1.16f, haloCenter.y - haloRy * 1.18f),
            size = Size(haloRx * 2.32f, haloRy * 2.36f)
        )
        drawOval(
            color = seat.accentColor.copy(alpha = 0.28f),
            topLeft = Offset(haloCenter.x - haloRx, haloCenter.y - haloRy),
            size = Size(haloRx * 2f, haloRy * 2f)
        )
        drawOval(
            color = seat.accentColor.copy(alpha = 0.96f),
            topLeft = Offset(haloCenter.x - haloRx, haloCenter.y - haloRy),
            size = Size(haloRx * 2f, haloRy * 2f),
            style = Stroke(width = (cellSizePx * 0.052f).coerceAtLeast(1.8f))
        )
    }

    // Grounded elliptical shadow shrinks dynamically with jump lift height
    val shadowScale = (1f - (liftPx / (cellSizePx * 1.35f))).coerceIn(0.42f, 1f) * avgScale
    if (liftPx > 0.5f || showSharedHalo) {
        drawOval(
            color = Color(if (showSharedHalo) 0x62000000 else 0x52000000),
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



@Composable
private fun SnakesStatusTicker(
    statusText: String,
    eventType: SnakesEventType?,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val accent = when (eventType) {
        SnakesEventType.LADDER -> Color(0xFF315DA8) // cobalt: upward move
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
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp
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
    onTapPlayer: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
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
                    Box(modifier = Modifier.size(avatarOuterSize + 2.dp)) {
                        Box(
                            modifier = Modifier
                                .size(avatarOuterSize)
                                .align(Alignment.Center)
                                .clip(CircleShape)
                                .border(
                                    width = if (isSpeaking) 2.2.dp else 1.6.dp,
                                    color = if (isSpeaking) Color(0xFF34D399) else seatColor,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (player.isBot) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(seatColor.copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = "🐍", fontSize = if (isCompact) 12.sp else 15.sp)
                                }
                            } else {
                                MorganSquircleAvatar(
                                    name = player.bestName,
                                    photoUrl = player.photoUrl,
                                    size = avatarInnerSize
                                )
                            }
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
                                        style = MaterialTheme.typography.labelSmall.copy(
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
                                            text = if (isCompact) "Need 1" else "Start • Need 1",
                                            style = MaterialTheme.typography.labelSmall.copy(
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
                                    text = if (isCompact) "Sq $position" else "Sq $position / 100",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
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
                        color = if (popup.isSoundSting) Color(0xFFF59E0B) else colors.primary,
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
    tumbleDurationMs: Int = 520,
    accentColor: Color,
    onClick: () -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    val pulseScale = if (canRoll && !isRolling && !reducedMotion) {
        val pulseTransition = rememberInfiniteTransition(label = "snakes_dice_pulse")
        pulseTransition.animateFloat(
            initialValue = 0.98f,
            targetValue = 1.04f,
            animationSpec = infiniteRepeatable(
                animation = tween(700, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "snakes_dice_scale"
        ).value
    } else {
        1f
    }

    val rotX = remember { Animatable(0f) }
    val rotY = remember { Animatable(0f) }
    val rotZ = remember { Animatable(0f) }
    val bounceY = remember { Animatable(0f) }
    val squashX = remember { Animatable(1f) }
    val squashY = remember { Animatable(1f) }

    LaunchedEffect(isRolling, if (isRolling) null else value, reducedMotion, tumbleDurationMs) {
        if (isRolling && !reducedMotion) {
            val totalMs = tumbleDurationMs.coerceIn(160, 700)
            val hop1 = (totalMs * 0.27f).toInt().coerceAtLeast(45)
            val hop2 = (totalMs * 0.25f).toInt().coerceAtLeast(40)
            val hop3 = (totalMs * 0.21f).toInt().coerceAtLeast(35)
            val hop4 = (totalMs - hop1 - hop2 - hop3).coerceAtLeast(35)
            kotlinx.coroutines.coroutineScope {
                launch {
                    rotZ.animateTo(rotZ.value + 540f, tween(totalMs, easing = FastOutSlowInEasing))
                }
                launch {
                    rotX.animateTo(rotX.value + 360f, tween(totalMs, easing = FastOutSlowInEasing))
                }
                launch {
                    rotY.animateTo(rotY.value + 360f, tween(totalMs, easing = FastOutSlowInEasing))
                }
                launch {
                    bounceY.animateTo(-14f, tween(hop1, easing = FastOutSlowInEasing))
                    bounceY.animateTo(0f, tween(hop2, easing = FastOutSlowInEasing))
                    bounceY.animateTo(-6f, tween(hop3, easing = FastOutSlowInEasing))
                    bounceY.animateTo(0f, tween(hop4, easing = FastOutSlowInEasing))
                }
            }
        } else {
            rotX.snapTo(0f)
            rotY.snapTo(0f)
            rotZ.snapTo(0f)
            bounceY.snapTo(0f)
            if (!isRolling && value in 1..6 && !reducedMotion) {
                kotlinx.coroutines.coroutineScope {
                    launch {
                        squashX.animateTo(1.035f, tween(40))
                        squashX.animateTo(1f, tween(90))
                    }
                    launch {
                        squashY.animateTo(0.965f, tween(40))
                        squashY.animateTo(1f, tween(90))
                    }
                }
            } else {
                squashX.snapTo(1f)
                squashY.snapTo(1f)
            }
        }
    }

    Box(
        modifier = Modifier
            .size(54.dp)
            .graphicsLayer {
                cameraDistance = 12f * density
                val readyMul = if (canRoll && !isRolling) pulseScale else 1f
                scaleX = (readyMul * squashX.value).coerceIn(0.84f, 1.16f)
                scaleY = (readyMul * squashY.value).coerceIn(0.84f, 1.16f)
                rotationX = rotX.value
                rotationY = rotY.value
                rotationZ = rotZ.value
                translationY = bounceY.value
            }
            .shadow(
                elevation = if (canRoll) 8.dp else 3.dp,
                shape = RoundedCornerShape(14.dp),
                ambientColor = accentColor,
                spotColor = accentColor
            )
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFFFFFDF7), Color(0xFFF2E5CE))
                )
            )
            .border(
                width = if (canRoll) 2.2.dp else 1.1.dp,
                color = if (canRoll) accentColor else Color(0x558B7355),
                shape = RoundedCornerShape(14.dp)
            )
            .clickable {
                if (canRoll) FeedbackManager.dispatchUi(FeedbackEventKind.GAME_DICE_ROLL_REQUEST)
                onClick()
            }
            .testTag("snakes_roll_dice_button"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(9.dp)) {
            val w = size.width
            val h = size.height
            val pipR = (size.minDimension * 0.12f).coerceAtLeast(3f)
            // Highlight 1 in rich crimson-terracotta since 1 is the Unlock + Bonus Roll face!
            val pipColor = if (value == 1) Color(0xFFD93829) else Color(0xFF1F1711)
            val positions = when (value.coerceIn(1, 6)) {
                1 -> listOf(Offset(w * 0.5f, h * 0.5f))
                2 -> listOf(Offset(w * 0.22f, h * 0.22f), Offset(w * 0.78f, h * 0.78f))
                3 -> listOf(Offset(w * 0.22f, h * 0.22f), Offset(w * 0.5f, h * 0.5f), Offset(w * 0.78f, h * 0.78f))
                4 -> listOf(
                    Offset(w * 0.22f, h * 0.22f), Offset(w * 0.78f, h * 0.22f),
                    Offset(w * 0.22f, h * 0.78f), Offset(w * 0.78f, h * 0.78f)
                )
                5 -> listOf(
                    Offset(w * 0.22f, h * 0.22f), Offset(w * 0.78f, h * 0.22f),
                    Offset(w * 0.5f, h * 0.5f),
                    Offset(w * 0.22f, h * 0.78f), Offset(w * 0.78f, h * 0.78f)
                )
                else -> listOf(
                    Offset(w * 0.22f, h * 0.18f), Offset(w * 0.78f, h * 0.18f),
                    Offset(w * 0.22f, h * 0.5f), Offset(w * 0.78f, h * 0.5f),
                    Offset(w * 0.22f, h * 0.82f), Offset(w * 0.78f, h * 0.82f)
                )
            }
            positions.forEach { pos ->
                drawCircle(
                    color = pipColor,
                    radius = if (value == 1) pipR * 1.35f else pipR,
                    center = pos
                )
            }
        }
    }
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

    val dismissDrawer: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        onClose()
    }

    BackHandler(enabled = true) { dismissDrawer() }

    DisposableEffect(Unit) {
        onDispose {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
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
            Column(modifier = Modifier.fillMaxSize()) {
                // Slim 48dp header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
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
                                        color = Color.White.copy(alpha = 0.06f)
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
                            items(reversedMessages, key = { it.id }) { msg ->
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
                                            color = Color.White.copy(alpha = 0.06f)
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
                            items(KineticStickerCategory.entries) { cat ->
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
                            items(stickers, key = { it.id }) { sticker ->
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
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(QUICK_SNAKES_EMOJIS) { emoji ->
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
                        items(QUICK_SNAKES_BANTER) { banter ->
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
                    style = MaterialTheme.typography.labelMedium,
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
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace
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
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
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
