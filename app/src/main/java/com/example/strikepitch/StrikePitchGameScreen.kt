package com.example.strikepitch

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.FeedbackManager
import com.example.data.VoiceCallManager
import com.example.games.GameChatPresenceManager
import com.example.games.GameChatPresenceSnapshot
import com.example.games.ModernRoomChatMessage
import com.example.games.ModernRoomChatSheet
import com.example.ui.components.GamePlayerActionSheet
import com.example.ui.components.GameTopBar
import com.example.ui.components.GameVoiceControlSheet
import com.example.ui.components.GameVoicePlayer
import com.example.ui.components.KineticStickerCard
import com.example.ui.components.KineticStickerPack
import com.example.ui.components.MorganPillButton
import com.example.ui.components.MorganTonalCard
import com.example.ui.components.RoomDjPalette
import com.example.ui.components.RoomDjSheet
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.DotoDisplayFontFamily
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.safeCutoutTopPadding
import com.example.ui.theme.withTabularDigits
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * Pure native 60fps Jetpack Compose **Strike Pitch** arena supporting both 1P vs 4-tier AI and
 * 2-phone RTDB online play with Agora Voice, Room DJ, live chat/banter, Dash/Spin shots,
 * 90s + Golden Goal overtime, Guest bottom-up perspective lock, and Profile stats tracking.
 */
@Composable
fun StrikePitchGameScreen(
    launchConfig: StrikePitchLaunchConfig,
    onExit: () -> Unit,
    room: StrikePitchRoom? = null,
    currentUserId: String = "",
    currentUserName: String = "Player",
    repository: StrikePitchRepository? = null,
    isRealtimeConnected: Boolean = true,
    pingMs: Int? = null,
    onSendChatMessage: (text: String, stickerId: String) -> Unit = { _, _ -> },
    onSendReaction: (emoji: String) -> Unit = {},
    onFinishOnlineMatch: (
        winnerUid: String,
        p1Score: Int,
        p2Score: Int,
        p1Shots: Int,
        p2Shots: Int,
        p1Saves: Int,
        p2Saves: Int,
        reason: String
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onRequestRematch: () -> Unit = {},
    onRecordStats: (
        matchId: String,
        opponentName: String,
        myScore: Int,
        opponentScore: Int,
        shots: Int,
        saves: Int,
        stadiumLabel: String,
        formatBadge: String,
        isOnline: Boolean
    ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onPingMeasured: (Int?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val context = LocalContext.current
    val latestOnExit by rememberUpdatedState(onExit)
    val isLocal2P = launchConfig.mode == StrikePitchMode.LOCAL_2P
    val isSoloMode = launchConfig.onlineRole == StrikePitchOnlineRole.NONE
    val isGuest = launchConfig.onlineRole == StrikePitchOnlineRole.GUEST
    val isHost = launchConfig.onlineRole == StrikePitchOnlineRole.HOST
    val roomCode = launchConfig.roomCode
    val matchSeq = room?.matchSeq ?: 1

    var localStadium by remember(launchConfig.stadium) { mutableStateOf(launchConfig.stadium) }
    var soloRoundNonce by remember { mutableIntStateOf(0) }
    var isPaused by remember { mutableStateOf(false) }

    val soundEnabled by FeedbackManager.soundEnabled.collectAsStateWithLifecycle()
    val hapticsEnabled by FeedbackManager.hapticsEnabled.collectAsStateWithLifecycle()
    val voiceState by VoiceCallManager.state.collectAsStateWithLifecycle()
    val localDjState by VoiceCallManager.djState.collectAsStateWithLifecycle()

    var showVoiceControlSheet by remember { mutableStateOf(false) }
    var showRoomDjSheet by remember { mutableStateOf(false) }
    var showChatDrawer by remember { mutableStateOf(false) }
    var selectedPlayerForAction by remember { mutableStateOf<GameVoicePlayer?>(null) }

    val voiceChannelId = remember(roomCode, isSoloMode) {
        if (isSoloMode || roomCode.isBlank()) ""
        else VoiceCallManager.sanitizeChannelId("strike_${roomCode.uppercase()}")
    }
    val isInVoice = voiceChannelId.isNotBlank() && voiceState.isInChannel(voiceChannelId)
    val roomDjFlow = remember(voiceChannelId, isSoloMode) {
        if (!isSoloMode && voiceChannelId.isNotBlank()) VoiceCallManager.observeChannelDjState(voiceChannelId)
        else flowOf(null)
    }
    val roomDjState by roomDjFlow.collectAsStateWithLifecycle(initialValue = null)
    val djPalette = remember { RoomDjPalette.espressoGame() }

    val presenceScope = rememberCoroutineScope()
    val chatPresenceManager = remember(roomCode, currentUserId, isSoloMode) {
        if (!isSoloMode && roomCode.isNotBlank() && currentUserId.isNotBlank()) {
            GameChatPresenceManager(
                roomRoot = StrikePitchRepository.ROOT_ROOMS,
                roomKey = StrikePitchRepository.roomKey(roomCode),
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
            if (voiceChannelId.isNotBlank() && VoiceCallManager.state.value.isInChannel(voiceChannelId)) {
                VoiceCallManager.leaveChannel()
                FeedbackManager.setVoiceDucking(false)
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && voiceChannelId.isNotBlank()) {
            VoiceCallManager.joinChannel(
                channelId = voiceChannelId,
                contextLabel = "Strike Pitch #$roomCode",
                firebaseUid = currentUserId,
                displayName = currentUserName.ifBlank { "Player" },
                defaultSpeaker = true
            )
        } else if (!granted) {
            Toast.makeText(context, "Microphone permission is required for live voice.", Toast.LENGTH_SHORT).show()
        }
    }

    fun joinVoice() {
        if (voiceChannelId.isBlank()) return
        FeedbackManager.playUiTap()
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            VoiceCallManager.joinChannel(
                channelId = voiceChannelId,
                contextLabel = "Strike Pitch #$roomCode",
                firebaseUid = currentUserId,
                displayName = currentUserName.ifBlank { "Player" },
                defaultSpeaker = true
            )
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Track chat unread badge & incoming speech pill
    val messages = room?.chat.orEmpty()
    var lastSeenChatCount by remember(roomCode) { mutableIntStateOf(messages.size) }
    LaunchedEffect(showChatDrawer, messages.size) {
        if (showChatDrawer) lastSeenChatCount = messages.size
    }
    val unreadChatCount = (messages.size - lastSeenChatCount).coerceAtLeast(0)

    var activeSpeechPill by remember(roomCode) { mutableStateOf<StrikePitchChatMessage?>(null) }
    LaunchedEffect(messages.lastOrNull()?.id) {
        val newest = messages.lastOrNull() ?: return@LaunchedEffect
        if (!newest.isSystem && newest.senderUid != currentUserId && !showChatDrawer) {
            activeSpeechPill = newest
            delay(5_500L)
            if (activeSpeechPill?.id == newest.id) activeSpeechPill = null
        }
    }

    // Floating quick reaction toast
    var activeReactionBubble by remember(roomCode) { mutableStateOf<Pair<String, String>?>(null) }
    val latestReactionTs = room?.reactions?.values?.maxOfOrNull { it.timestamp } ?: 0L
    LaunchedEffect(latestReactionTs) {
        val newest = room?.reactions?.values?.maxByOrNull { it.timestamp } ?: return@LaunchedEffect
        if (System.currentTimeMillis() - newest.timestamp < 5_000L) {
            val senderName = room.players[newest.uid]?.bestName ?: "Player"
            activeReactionBubble = senderName to newest.emoji
            delay(2_800L)
            if (activeReactionBubble?.second == newest.emoji) activeReactionBubble = null
        }
    }

    // Opponent connection grace timer (12s grace before showing offline alert)
    val orderedPlayers = room?.orderedPlayers.orEmpty()
    val hostPlayer = orderedPlayers.firstOrNull { it.seatIndex == 0 } ?: orderedPlayers.firstOrNull()
    val guestPlayer = orderedPlayers.firstOrNull { it.seatIndex == 1 } ?: orderedPlayers.getOrNull(1)
    val opponentPlayer = if (isGuest) hostPlayer else guestPlayer
    val opponentConnected = if (isSoloMode || opponentPlayer == null) true else room?.connected?.get(opponentPlayer.uid) != false
    var reconnectGraceSec by remember(roomCode, matchSeq) { mutableIntStateOf(0) }
    LaunchedEffect(opponentConnected, isSoloMode) {
        if (!isSoloMode && !opponentConnected) {
            reconnectGraceSec = 12
            while (reconnectGraceSec > 0) {
                delay(1_000L)
                reconnectGraceSec--
            }
        } else {
            reconnectGraceSec = 0
        }
    }

    // Kits & names oriented to local user's perspective (bottom = local player, top = opponent/AI)
    val bottomKit = if (isGuest) launchConfig.p2Kit else launchConfig.p1Kit
    val topKit = if (isGuest) launchConfig.p1Kit else launchConfig.p2Kit
    val bottomName = when {
        isLocal2P -> "P1 (${bottomKit.tag})"
        isSoloMode -> "You (${bottomKit.tag})"
        else -> currentUserName.ifBlank { bottomKit.tag }
    }
    val topName = when {
        isLocal2P -> "P2 (${topKit.tag})"
        isSoloMode -> "${launchConfig.difficulty.label} AI"
        else -> opponentPlayer?.bestName ?: topKit.tag
    }

    // Lifecycle awareness: pause/cancel simulation loop cleanly when backgrounded or navigated away
    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isLifecycleResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isLifecycleResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Native Physics Engine (runs on 1P Solo and 2P Host; Guest interpolates Host state)
    val engine = remember(launchConfig, localStadium, matchSeq, soloRoundNonce) {
        StrikePitchEngine(
            mode = launchConfig.mode,
            difficulty = launchConfig.difficulty,
            stadium = localStadium,
            matchFormat = launchConfig.matchFormat,
            powerUpsEnabled = launchConfig.powerUpsEnabled
        ).apply { resetMatch() }
    }

    // Draw-phase-only mutable render state + invalidation tick (ZERO full-screen recomposition at 60fps)
    val renderState = remember(engine) {
        StrikePitchRenderState().also { engine.writeTo(it) }
    }
    val frameVersion = remember(engine) { mutableIntStateOf(0) }

    // Discrete HUD state — updated only when score, whole second, dash step, or match phase changes
    var hudState by remember(engine, isGuest) {
        mutableStateOf(StrikePitchHudState.fromRenderState(renderState, isGuest))
    }
    val targetGuestRef = remember(roomCode, matchSeq) { arrayOfNulls<StrikePitchSnapshot>(1) }
    var guestInputSeq by remember(roomCode, matchSeq) { mutableIntStateOf(0) }
    var guestDashNonce by remember(roomCode, matchSeq) { mutableIntStateOf(0) }
    var lastGuestInputSentAt by remember { mutableStateOf(0L) }

    fun syncHudFromRenderState() {
        val next = StrikePitchHudState.fromRenderState(renderState, isGuest)
        if (next != hudState) hudState = next
    }

    fun handleSoundEvent(ev: StrikePitchSoundEvent, state: StrikePitchRenderState) {
        when (ev) {
            StrikePitchSoundEvent.HIT -> FeedbackManager.playStrikeKick(isPower = false)
            StrikePitchSoundEvent.POWER_HIT -> FeedbackManager.playStrikeKick(isPower = true)
            StrikePitchSoundEvent.POST -> FeedbackManager.playStrikePost()
            StrikePitchSoundEvent.WALL -> FeedbackManager.playStrikeWall()
            StrikePitchSoundEvent.POWERUP -> FeedbackManager.playStrikePowerUp()
            StrikePitchSoundEvent.WHISTLE -> FeedbackManager.playStrikeWhistle()
            StrikePitchSoundEvent.GOAL -> {
                val localScored = if (isGuest) state.lastGoalByP1 == false else state.lastGoalByP1 == true
                FeedbackManager.playStrikeGoal(isLocalScore = localScored)
            }
            StrikePitchSoundEvent.FULLTIME -> {
                val won = if (isGuest) state.p1Won == false else state.p1Won == true
                FeedbackManager.playStrikeFullTime(didWin = won)
            }
        }
    }

    // 1P & Host 60Hz Fixed Simulation Loop (+ throttled ~25Hz RTDB state push for Host)
    LaunchedEffect(engine, isGuest, isPaused, isLifecycleResumed) {
        if (!isLifecycleResumed) return@LaunchedEffect
        if (isGuest) {
            var lastTime = 0L
            while (true) {
                withFrameNanos { now ->
                    if (lastTime == 0L) lastTime = now
                    val dt = StrikePitchPhysicsConstants.clampDeltaTime((now - lastTime) / 1_000_000_000f)
                    lastTime = now
                    val target = targetGuestRef[0]
                    if (target != null) {
                        val alpha = (dt * 24f).coerceIn(0.20f, 0.90f)
                        renderState.interpolateFrom(target, alpha)
                        renderState.stepSparks()
                        frameVersion.intValue++
                        syncHudFromRenderState()
                    }
                }
            }
        } else {
            var lastFrameNs = 0L
            var lastPushMs = 0L
            var wireSeq = 0
            val stepEvents = ArrayList<StrikePitchSoundEvent>(6)
            while (true) {
                withFrameNanos { now ->
                    if (lastFrameNs == 0L) lastFrameNs = now
                    val dt = StrikePitchPhysicsConstants.clampDeltaTime((now - lastFrameNs) / 1_000_000_000f)
                    lastFrameNs = now
                    if (!isPaused) {
                        stepEvents.clear()
                        engine.stepInto(dt, renderState) { ev -> stepEvents.add(ev) }
                        renderState.stepSparks()
                        frameVersion.intValue++
                        syncHudFromRenderState()
                        for (i in 0 until stepEvents.size) {
                            handleSoundEvent(stepEvents[i], renderState)
                        }
                        if (isHost && repository != null && roomCode.isNotBlank()) {
                            val nowMs = System.currentTimeMillis()
                            if (nowMs - lastPushMs >= 40L || renderState.finished || renderState.goalCelebrationTimer > 0f) {
                                lastPushMs = nowMs
                                wireSeq++
                                repository.pushHostState(roomCode, engine.snapshot().encodeWire(wireSeq, nowMs))
                            }
                        }
                    }
                }
            }
        }
    }

    // Host observes Guest input from RTDB
    LaunchedEffect(isHost, roomCode, repository, engine) {
        if (!isHost || repository == null || roomCode.isBlank()) return@LaunchedEffect
        var lastHandledDash = 0
        repository.observeGuestInput(roomCode).collect { input ->
            engine.setP2Input(input.x, input.y, input.active)
            if (input.dashNonce > lastHandledDash) {
                lastHandledDash = input.dashNonce
                engine.triggerDash(isP1 = false)
            }
            if (input.sentAtMs > 0L) {
                val rtt = abs(System.currentTimeMillis() - input.sentAtMs).toInt().coerceIn(8, 999)
                onPingMeasured(rtt)
            }
        }
    }

    // Guest observes Host wire state from RTDB & mirrors sound transitions
    LaunchedEffect(isGuest, roomCode, repository, matchSeq) {
        if (!isGuest || repository == null || roomCode.isBlank()) return@LaunchedEffect
        var lastGoalSeqSeen = 0
        var wasFinished = false
        repository.observeHostState(roomCode).collect { raw ->
            val decoded = StrikePitchSnapshot.decodeWire(raw) ?: return@collect
            targetGuestRef[0] = decoded
            if (decoded.hostTimestampMs > 0L) {
                val rtt = abs(System.currentTimeMillis() - decoded.hostTimestampMs).toInt().coerceIn(8, 999)
                onPingMeasured(rtt)
            }
            if (decoded.goalSeq > lastGoalSeqSeen) {
                lastGoalSeqSeen = decoded.goalSeq
                FeedbackManager.playStrikeGoal(isLocalScore = decoded.lastGoalByP1 == false)
            }
            if (decoded.finished && !wasFinished) {
                wasFinished = true
                FeedbackManager.playStrikeFullTime(didWin = decoded.p1Won == false)
            }
        }
    }

    // Publish online FINISHED status & persist Career Stats once per match
    var recordedMatchId by remember { mutableStateOf("") }
    LaunchedEffect(hudState.finished, room?.meta?.statusEnum, matchSeq, soloRoundNonce) {
        val isOnlineFinished = !isSoloMode && room?.meta?.statusEnum == StrikePitchRoomStatus.FINISHED
        if (!hudState.finished && !isOnlineFinished) return@LaunchedEffect

        val p1Score = if (isOnlineFinished && room != null) room.result.p1Score else renderState.p1Score
        val p2Score = if (isOnlineFinished && room != null) room.result.p2Score else renderState.p2Score
        val p1Shots = if (isOnlineFinished && room != null) room.result.p1Shots else renderState.p1Shots
        val p2Shots = if (isOnlineFinished && room != null) room.result.p2Shots else renderState.p2Shots
        val p1Saves = if (isOnlineFinished && room != null) room.result.p1Saves else renderState.p1Saves
        val p2Saves = if (isOnlineFinished && room != null) room.result.p2Saves else renderState.p2Saves
        val reason = if (isOnlineFinished && room != null && room.result.finishReason.isNotBlank()) {
            room.result.finishReason
        } else {
            renderState.finishReason.ifBlank { launchConfig.matchFormat.label }
        }

        if (isHost && hudState.finished && room?.meta?.statusEnum != StrikePitchRoomStatus.FINISHED) {
            val winnerUid = if (p1Score >= p2Score) hostPlayer?.uid.orEmpty() else guestPlayer?.uid.orEmpty()
            onFinishOnlineMatch(winnerUid, p1Score, p2Score, p1Shots, p2Shots, p1Saves, p2Saves, reason)
        }

        val matchKey = if (isSoloMode) {
            "sp_solo_${soloRoundNonce}_${launchConfig.matchFormat.wire}_${p1Score}_${p2Score}"
        } else {
            "sp_${roomCode}_${matchSeq}_${p1Score}_${p2Score}"
        }
        if (!isLocal2P && recordedMatchId != matchKey) {
            recordedMatchId = matchKey
            val myScore = if (isGuest) p2Score else p1Score
            val oppScore = if (isGuest) p1Score else p2Score
            val myShots = if (isGuest) p2Shots else p1Shots
            val mySaves = if (isGuest) p2Saves else p1Saves
            onRecordStats(
                matchKey,
                topName,
                myScore,
                oppScore,
                myShots,
                mySaves,
                localStadium.label,
                launchConfig.matchFormat.shortBadge,
                !isSoloMode
            )
            com.example.history.MatchHistoryRecorder.saveStrikePitchFinish(
                roomCode = roomCode,
                isSolo = isSoloMode,
                myUid = currentUserId,
                myName = currentUserName,
                opponentUid = room?.players?.keys?.firstOrNull { it != currentUserId }.orEmpty(),
                opponentName = topName,
                myScore = myScore,
                opponentScore = oppScore,
                shots = myShots,
                saves = mySaves,
                formatBadge = launchConfig.matchFormat.shortBadge,
                stadium = localStadium.label
            )
        }
    }

    // Hardware Back Precedence Fixed: dismiss drawers first, pause in 1P, or show native Leave dialog in 2P
    BackHandler(enabled = true) {
        when {
            selectedPlayerForAction != null -> selectedPlayerForAction = null
            showVoiceControlSheet -> showVoiceControlSheet = false
            showRoomDjSheet -> showRoomDjSheet = false
            showChatDrawer -> showChatDrawer = false
            isSoloMode && !hudState.finished -> isPaused = !isPaused
            else -> latestOnExit()
        }
    }

    val voicePlayers = remember(orderedPlayers, room?.meta?.hostUid, currentUserId) {
        orderedPlayers.map { p ->
            GameVoicePlayer(
                uid = p.uid,
                name = p.bestName,
                handle = p.username.ifBlank { p.bestName },
                photoUrl = p.avatarUrl,
                accentColor = Color(p.kitStyle.primaryHex),
                isSelf = p.uid == currentUserId,
                isHost = p.uid == room?.meta?.hostUid
            )
        }
    }
    LaunchedEffect(voicePlayers) {
        if (voicePlayers.isNotEmpty()) {
            VoiceCallManager.registerRoomParticipantUids(voicePlayers.map { it.uid })
        }
    }

    val myScore = hudState.myScore
    val oppScore = hudState.oppScore
    val isMatchFinished = hudState.finished || (!isSoloMode && room?.meta?.statusEnum == StrikePitchRoomStatus.FINISHED)

    fun triggerLocalDash() {
        if (isMatchFinished || isPaused) return
        if (isGuest) {
            if (renderState.p2DashCharge >= 1f && repository != null && roomCode.isNotBlank()) {
                guestDashNonce++
                guestInputSeq++
                FeedbackManager.playStrikeKick(isPower = true)
                repository.pushGuestInput(
                    roomCode = roomCode,
                    x = renderState.p2X,
                    y = renderState.p2Y,
                    active = true,
                    dashNonce = guestDashNonce,
                    seq = guestInputSeq
                )
            }
        } else {
            if (engine.triggerDash(isP1 = true)) {
                FeedbackManager.playStrikeKick(isPower = true)
            }
        }
    }

    val arenaBackdrop = if (colors.isNothing) {
        com.example.ui.theme.nothingTokensFor(colors.isDark).bgBase
    } else if (colors.isDark) {
        colors.canvas
    } else {
        Color(localStadium.turfAltHex).copy(alpha = 0.96f)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(arenaBackdrop)
            .safeCutoutTopPadding(extraTop = 6.dp)
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Unified GameTopBar (Voice, Room DJ, Chat, Stadium Theme, Sound, Haptics, Leave)
            GameTopBar(
                titleLabel = if (isLocal2P) "PITCH · 2P LOCAL" else "PITCH · ${launchConfig.matchFormat.shortBadge}",
                voiceChannelId = voiceChannelId.ifBlank { null },
                voicePlayers = voicePlayers,
                isSoloMode = isSoloMode,
                roomDjState = roomDjState,
                djPalette = djPalette,
                isOnDarkSurface = if (colors.isNothing) colors.isDark else true,
                soundEnabled = soundEnabled,
                hapticsEnabled = hapticsEnabled,
                unreadChatCount = unreadChatCount,
                isAnyoneTypingInChat = chatPresence.isAnyoneTyping,
                inChatCount = chatPresence.inChatCount,
                onBack = {
                    if (isSoloMode && !isMatchFinished) isPaused = !isPaused else latestOnExit()
                },
                onJoinVoice = { joinVoice() },
                onOpenVoiceSheet = {
                    showRoomDjSheet = false
                    showChatDrawer = false
                    showVoiceControlSheet = true
                },
                onOpenRoomDj = {
                    showVoiceControlSheet = false
                    showChatDrawer = false
                    showRoomDjSheet = true
                },
                onOpenChat = if (!isSoloMode) {
                    {
                        showVoiceControlSheet = false
                        showRoomDjSheet = false
                        showChatDrawer = true
                    }
                } else null,
                onOpenTheme = {
                    val all = StrikePitchStadium.entries
                    localStadium = all[(all.indexOf(localStadium) + 1) % all.size]
                    Toast.makeText(context, "Stadium: ${localStadium.label}", Toast.LENGTH_SHORT).show()
                },
                onToggleSound = { FeedbackManager.setSoundEnabled(!soundEnabled) },
                onToggleHaptics = { FeedbackManager.setHapticsEnabled(!hapticsEnabled) },
                onLeaveMatch = { latestOnExit() },
                applyCutoutPadding = false
            )

            // 2. Broadcast Scoreboard + Clock + Live Ping Strip
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, Color(localStadium.accentHex).copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Bottom Player (You)
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(Color(bottomKit.primaryHex))
                                .border(1.5.dp, Color(bottomKit.secondaryHex), CircleShape)
                        )
                        Text(
                            text = bottomName,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Center Score + Clock + Ping
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        val scoreAccentRaw = Color(localStadium.accentHex)
                        val scoreAccentLuma = 0.299f * scoreAccentRaw.red + 0.587f * scoreAccentRaw.green + 0.114f * scoreAccentRaw.blue
                        val readableScoreAccent = if (!colors.isDark && scoreAccentLuma > 0.52f) {
                            Color(
                                red = scoreAccentRaw.red * 0.58f,
                                green = scoreAccentRaw.green * 0.58f,
                                blue = scoreAccentRaw.blue * 0.58f,
                                alpha = 1f
                            )
                        } else {
                            scoreAccentRaw
                        }
                        Text(
                            text = "$myScore  :  $oppScore",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = if (colors.isNothing) DotoDisplayFontFamily else DisplayFontFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = if (colors.isNothing) 20.sp else 18.sp,
                                letterSpacing = if (colors.isNothing) 1.sp else 0.sp
                            ).withTabularDigits(),
                            color = readableScoreAccent
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val clockLabel = when {
                                hudState.isGoldenGoal -> "OT • GOLDEN"
                                launchConfig.matchFormat.durationSec > 0 -> {
                                    val totalSec = hudState.timerSec
                                    "%d:%02d".format(totalSec / 60, totalSec % 60)
                                }
                                else -> "FT${launchConfig.matchFormat.targetGoals}"
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (hudState.isGoldenGoal) colors.accentGold.copy(alpha = 0.16f) else colors.surface,
                                border = BorderStroke(
                                    0.8.dp,
                                    if (hudState.isGoldenGoal) colors.accentGold.copy(alpha = 0.55f) else colors.hairline.copy(alpha = 0.65f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(if (hudState.isGoldenGoal) colors.accentGold else colors.primary)
                                    )
                                    Text(
                                        text = clockLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = GeistMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 9.5.sp,
                                            letterSpacing = 0.4.sp
                                        ).withTabularDigits(),
                                        color = if (hudState.isGoldenGoal) colors.accentGold else colors.textSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                            if (!isSoloMode) {
                                val pingColor = when {
                                    !isRealtimeConnected || !opponentConnected -> colors.danger
                                    (pingMs ?: 40) < 95 -> colors.success
                                    else -> colors.accentGold
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Wifi,
                                        contentDescription = "Connection ping",
                                        tint = pingColor,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = if (!isRealtimeConnected) "Offline" else "${pingMs ?: 28}ms",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = GeistMonoFontFamily,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold
                                        ).withTabularDigits(),
                                        color = pingColor,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // Top Player (Opponent / AI)
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.End)
                    ) {
                        Text(
                            text = topName,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(Color(topKit.primaryHex))
                                .border(1.5.dp, Color(topKit.secondaryHex), CircleShape)
                        )
                    }
                }
            }

            // 3. Reconnecting / Opponent Grace Banner (non-blocking)
            if (!isSoloMode && (!isRealtimeConnected || !opponentConnected)) {
                val bannerBg = if (colors.isNothing) {
                    com.example.ui.theme.nothingTokensFor(colors.isDark).surfaceGlass
                } else {
                    colors.surfaceElevated.copy(alpha = 0.94f)
                }
                val bannerBorder = if (colors.isNothing) {
                    com.example.ui.theme.nothingTokensFor(colors.isDark).nothingRed.copy(alpha = 0.65f)
                } else {
                    colors.accentGold.copy(alpha = 0.65f)
                }
                Surface(
                    shape = CircleShape,
                    color = bannerBg,
                    border = BorderStroke(1.dp, bannerBorder),
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        com.example.ui.components.NothingMatrixLoader(sizeDp = 14.dp)
                        Text(
                            text = if (!isRealtimeConnected) {
                                "Reconnecting to match…"
                            } else {
                                "Opponent reconnecting (${reconnectGraceSec}s grace)…"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold).withTabularDigits(),
                            color = colors.textPrimary
                        )
                    }
                }
            }

            // 4. Native 60fps Football Pitch Canvas (draw-phase-only invalidation)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                StrikePitchBoardCanvas(
                    renderState = renderState,
                    frameVersion = frameVersion,
                    stadium = localStadium,
                    bottomKit = bottomKit,
                    topKit = topKit,
                    isGuestPerspective = isGuest,
                    isPaused = isPaused || isMatchFinished,
                    isCelebrating = hudState.celebrating,
                    scoredByBottom = hudState.scoredByBottom,
                    isGoldenGoalOvertime = hudState.isGoldenGoal && !hudState.finished,
                    onPointerUpdate = { cx, cy, active ->
                        if (isGuest) {
                            val nowMs = System.currentTimeMillis()
                            if (repository != null && roomCode.isNotBlank() && (!active || nowMs - lastGuestInputSentAt >= 28L)) {
                                lastGuestInputSentAt = nowMs
                                guestInputSeq++
                                repository.pushGuestInput(
                                    roomCode = roomCode,
                                    x = cx,
                                    y = cy,
                                    active = active,
                                    dashNonce = guestDashNonce,
                                    seq = guestInputSeq
                                )
                            }
                        } else {
                            engine.setP1Input(cx, cy, active)
                        }
                    },
                    onDoubleTapDash = { triggerLocalDash() },
                    onTopPointerUpdate = if (isLocal2P) {
                        { cx, cy, active -> engine.setP2Input(cx, cy, active) }
                    } else null,
                    onTopDoubleTapDash = if (isLocal2P) {
                        { engine.triggerDash(isP1 = false) }
                    } else null
                )
            }

            // 5. Simplified Bottom Control Dock: Generous Kick/Dash Button + Pause (1P) or Quick Emojis (2P)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val dashReady = hudState.dashReady
                val stadiumAccent = Color(localStadium.accentHex)
                val stadiumLuma = 0.299f * stadiumAccent.red + 0.587f * stadiumAccent.green + 0.114f * stadiumAccent.blue
                val onDashReady = if (stadiumLuma > 0.48f) Color(0xFF04130C) else Color.White
                val chargingAccent = if (!colors.isDark && stadiumLuma > 0.52f) {
                    Color(stadiumAccent.red * 0.58f, stadiumAccent.green * 0.58f, stadiumAccent.blue * 0.58f, 1f)
                } else {
                    stadiumAccent
                }
                Surface(
                    onClick = { triggerLocalDash() },
                    shape = RoundedCornerShape(26.dp),
                    color = if (dashReady) stadiumAccent else colors.surface,
                    border = BorderStroke(
                        1.2.dp,
                        if (dashReady) Color.White.copy(alpha = 0.6f) else colors.hairline.copy(alpha = 0.65f)
                    ),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("strike_pitch_dash_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = "Kick Boost",
                            tint = if (dashReady) onDashReady else chargingAccent,
                            modifier = Modifier.size(19.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = if (dashReady) "KICK READY" else "BOOST ${hudState.dashPctStep}%",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 10.5.sp
                                ).withTabularDigits(),
                                color = if (dashReady) onDashReady else colors.textPrimary
                            )
                            Box(
                                modifier = Modifier
                                    .width(72.dp)
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.22f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth((hudState.dashPctStep / 100f).coerceIn(0f, 1f))
                                        .clip(CircleShape)
                                        .background(if (dashReady) onDashReady else chargingAccent)
                                )
                            }
                        }
                    }
                }

                if (isLocal2P) {
                    val p2DashReady = hudState.p2DashReady
                    val p2KitColor = Color(topKit.primaryHex)
                    val p2KitLuma = 0.299f * p2KitColor.red + 0.587f * p2KitColor.green + 0.114f * p2KitColor.blue
                    val onP2DashReady = if (p2KitLuma > 0.48f) Color(0xFF04130C) else Color.White
                    val p2ChargingTint = if (!colors.isDark && p2KitLuma > 0.52f) {
                        Color(p2KitColor.red * 0.58f, p2KitColor.green * 0.58f, p2KitColor.blue * 0.58f, 1f)
                    } else {
                        p2KitColor
                    }
                    Surface(
                        onClick = { engine.triggerDash(isP1 = false) },
                        shape = RoundedCornerShape(26.dp),
                        color = if (p2DashReady) p2KitColor else colors.surface,
                        border = BorderStroke(
                            1.2.dp,
                            if (p2DashReady) Color.White.copy(alpha = 0.6f) else colors.hairline.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("strike_pitch_p2_dash_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = "P2 Power Dash",
                                tint = if (p2DashReady) onP2DashReady else p2ChargingTint,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (p2DashReady) "P2 DASH" else "P2",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 10.sp
                                ),
                                color = if (p2DashReady) onP2DashReady else colors.textPrimary
                            )
                        }
                    }
                }

                if (isSoloMode) {
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            isPaused = !isPaused
                        },
                        shape = RoundedCornerShape(24.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("strike_pitch_pause_button")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = if (isPaused) "Resume" else "Pause",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isPaused) "Resume" else "Pause",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            STRIKE_QUICK_EMOJIS.forEach { emoji ->
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            FeedbackManager.playEmojiPop()
                                            onSendReaction(emoji)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = emoji, fontSize = 19.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Reaction Floating Toast
        AnimatedVisibility(
            visible = activeReactionBubble != null,
            enter = fadeIn() + scaleIn(initialScale = 0.7f),
            exit = fadeOut() + scaleOut(targetScale = 0.8f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 104.dp)
        ) {
            activeReactionBubble?.let { (sender, emoji) ->
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.2.dp, colors.accentGold.copy(alpha = 0.7f)),
                    shadowElevation = 8.dp,
                    modifier = Modifier.widthIn(max = 280.dp)
                ) {
                    val isSingle = com.example.ludo.isSingleEmojiReaction(emoji)
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = emoji,
                            fontSize = if (isSingle) 22.sp else 19.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            text = sender,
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
            activeSpeechPill?.let { pill ->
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

        // 1P Solo Pause Overlay
        if (isSoloMode && isPaused && !isMatchFinished) {
            val modalAccent = Color(localStadium.accentHex).let { raw ->
                val luma = 0.299f * raw.red + 0.587f * raw.green + 0.114f * raw.blue
                if (!colors.isDark && luma > 0.52f) Color(raw.red * 0.58f, raw.green * 0.58f, raw.blue * 0.58f, 1f) else raw
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .clickable(enabled = true) {},
                contentAlignment = Alignment.Center
            ) {
                MorganTonalCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Match Paused",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "$bottomName $myScore - $oppScore $topName",
                            style = MaterialTheme.typography.titleMedium.withTabularDigits(),
                            color = modalAccent
                        )
                        MorganPillButton(
                            text = "Resume Match",
                            onClick = { isPaused = false },
                            modifier = Modifier.fillMaxWidth()
                        )
                        MorganPillButton(
                            text = "Restart Match",
                            secondary = true,
                            onClick = {
                                isPaused = false
                                soloRoundNonce++
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        MorganPillButton(
                            text = "Exit to Lobby",
                            secondary = true,
                            onClick = { latestOnExit() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Match Finished Podium & Rematch Overlay (1P & 2P Online)
        if (isMatchFinished) {
            val modalAccent = Color(localStadium.accentHex).let { raw ->
                val luma = 0.299f * raw.red + 0.587f * raw.green + 0.114f * raw.blue
                if (!colors.isDark && luma > 0.52f) Color(raw.red * 0.58f, raw.green * 0.58f, raw.blue * 0.58f, 1f) else raw
            }
            val didWin = myScore > oppScore
            val myShots = if (isGuest) (room?.result?.p2Shots?.takeIf { it > 0 } ?: renderState.p2Shots) else renderState.p1Shots
            val oppShots = if (isGuest) renderState.p1Shots else (room?.result?.p2Shots?.takeIf { it > 0 } ?: renderState.p2Shots)
            val mySaves = if (isGuest) (room?.result?.p2Saves?.takeIf { it > 0 } ?: renderState.p2Saves) else renderState.p1Saves
            val oppSaves = if (isGuest) renderState.p1Saves else (room?.result?.p2Saves?.takeIf { it > 0 } ?: renderState.p2Saves)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.66f))
                    .clickable(enabled = true) {},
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
                            tint = if (didWin) colors.accentGold else colors.textSecondary,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = if (didWin) "You Won! 🏆" else "$topName Won!",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "${bottomKit.tag}  $myScore  -  $oppScore  ${topKit.tag}",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Black
                            ).withTabularDigits(),
                            color = modalAccent
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MatchStatChip("Shots", "$myShots - $oppShots", Modifier.weight(1f))
                            MatchStatChip("Saves", "$mySaves - $oppSaves", Modifier.weight(1f))
                        }

                        val myReady = !isSoloMode && room?.result?.rematchReady?.get(currentUserId) == true
                        val readyCount = if (isSoloMode) 0 else orderedPlayers.count { room?.result?.rematchReady?.get(it.uid) == true }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MorganPillButton(
                                text = "Lobby",
                                secondary = true,
                                onClick = { latestOnExit() },
                                height = 48.dp,
                                modifier = Modifier.weight(1f)
                            )
                            MorganPillButton(
                                text = when {
                                    isSoloMode -> "Play Again"
                                    myReady -> "Ready ✓ ($readyCount/2)"
                                    else -> "Rematch"
                                },
                                enabled = isSoloMode || !myReady,
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    if (isSoloMode) {
                                        soloRoundNonce++
                                    } else {
                                        onRequestRematch()
                                    }
                                },
                                height = 48.dp,
                                modifier = Modifier
                                    .weight(1.4f)
                                    .testTag("strike_pitch_rematch_button")
                            )
                        }
                    }
                }
            }
        }

        if (!isSoloMode) {
            com.example.video.GameVideoBubblesOverlay(
                gameKey = "strike",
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
        }

        if (showRoomDjSheet && !isSoloMode) {
            RoomDjSheet(
                djUsername = currentUserName.ifBlank { "Player" },
                roomDjState = if (isInVoice) roomDjState else null,
                palette = djPalette,
                onDismiss = { showRoomDjSheet = false }
            )
        }

        if (showVoiceControlSheet && !isSoloMode) {
            GameVoiceControlSheet(
                channelId = voiceChannelId,
                players = voicePlayers,
                isRoomHost = isHost,
                onDismiss = { showVoiceControlSheet = false }
            )
        }

        selectedPlayerForAction?.let { target ->
            GamePlayerActionSheet(
                player = target,
                channelId = voiceChannelId,
                isInVoice = isInVoice,
                isRoomHost = isHost,
                onJoinVoice = { joinVoice() },
                onDismiss = { selectedPlayerForAction = null }
            )
        }

        if (showChatDrawer && !isSoloMode) {
            val modernMessages = remember(messages, room) {
                messages.map { m ->
                    val sender = room?.players?.get(m.senderUid)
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
                        accentColorHex = if (colors.isNothing) {
                            if (m.senderUid == room?.meta?.hostUid) "#D71921" else "#A1A1A6"
                        } else {
                            if (m.senderUid == room?.meta?.hostUid) "#34D399" else "#FBBF24"
                        },
                        photoUrl = sender?.avatarUrl.orEmpty()
                    )
                }
            }
            ModernRoomChatSheet(
                messages = modernMessages,
                currentUserId = currentUserId,
                quickTaunts = listOf("Nice goal! ⚽", "What a save! 🧤", "Close one!", "GG!", "Rematch?"),
                presenceSnapshot = chatPresence,
                playerCount = room?.players?.size ?: 2,
                onDraftChanged = { chatPresenceManager?.onDraftChanged(it) },
                onClearTyping = { chatPresenceManager?.clearTyping() },
                onSetInChat = { chatPresenceManager?.setInChat(it) },
                onSendMessage = { text -> onSendChatMessage(text, "") },
                onSendGif = { media -> onSendChatMessage("", media.removePrefix("sticker://")) },
                gifUploadChatId = "strike_pitch_chat",
                onDismiss = { showChatDrawer = false },
                sheetTestTag = "strike_pitch_chat_sheet"
            )
        }
    }
}

@Immutable
private data class StrikePitchHudState(
    val myScore: Int = 0,
    val oppScore: Int = 0,
    val timerSec: Int = 0,
    val isGoldenGoal: Boolean = false,
    val celebrating: Boolean = false,
    val scoredByBottom: Boolean = false,
    val finished: Boolean = false,
    val dashReady: Boolean = true,
    val dashPctStep: Int = 100,
    val p2DashReady: Boolean = true
) {
    companion object {
        fun fromRenderState(s: StrikePitchRenderState, isGuest: Boolean): StrikePitchHudState {
            val myDash = if (isGuest) s.p2DashCharge else s.p1DashCharge
            val rawPct = (myDash.coerceIn(0f, 1f) * 100f).toInt()
            // Quantize dash charge to 10% steps so the control bar never recomposes at 60Hz
            val pctStep = if (myDash >= 1f) 100 else (rawPct / 10) * 10
            return StrikePitchHudState(
                myScore = if (isGuest) s.p2Score else s.p1Score,
                oppScore = if (isGuest) s.p1Score else s.p2Score,
                timerSec = s.timeRemainingSec.toInt().coerceAtLeast(0),
                isGoldenGoal = s.isGoldenGoal,
                celebrating = s.goalCelebrationTimer > 0f && s.lastGoalByP1 != null,
                scoredByBottom = if (isGuest) s.lastGoalByP1 == false else s.lastGoalByP1 == true,
                finished = s.finished,
                dashReady = myDash >= 1f,
                dashPctStep = pctStep,
                p2DashReady = s.p2DashCharge >= 1f
            )
        }
    }
}

@Composable
private fun MatchStatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceElevated,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = GeistMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold
                ).withTabularDigits(),
                color = colors.textPrimary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
private fun StrikePitchInGameChatOverlay(
    messages: List<StrikePitchChatMessage>,
    currentUserId: String,
    onSendMessage: (text: String, stickerId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MorganTheme.colors
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()
    var draft by remember { mutableStateOf("") }
    var showStickers by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val reversed = remember(messages) { messages.asReversed() }

    LaunchedEffect(reversed.size) {
        if (reversed.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(0) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.48f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = colors.surface,
            modifier = Modifier
                .fillMaxWidth()
                .height(420.dp)
                .imePadding()
                .navigationBarsPadding()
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
                        text = "Match Chat",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.textPrimary
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close chat", tint = colors.textSecondary)
                    }
                }

                LazyColumn(
                    state = listState,
                    reverseLayout = true,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    items(
                        items = reversed,
                        key = { it.id },
                        contentType = { msg ->
                            when {
                                msg.isSystem -> "system"
                                msg.stickerId.isNotBlank() -> "sticker"
                                else -> "text"
                            }
                        }
                    ) { msg ->
                        val isMine = msg.senderUid == currentUserId
                        val align = if (msg.isSystem) Alignment.CenterHorizontally else if (isMine) Alignment.End else Alignment.Start
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = align
                        ) {
                            if (msg.isSystem) {
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            } else if (msg.stickerId.isNotBlank()) {
                                val sticker = remember(msg.stickerId) {
                                    KineticStickerPack.all.firstOrNull { it.id == msg.stickerId }
                                }
                                if (sticker != null) {
                                    KineticStickerCard(
                                        sticker = sticker,
                                        compact = true,
                                        modifier = Modifier.size(80.dp)
                                    )
                                }
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isMine) colors.primary.copy(alpha = 0.22f) else colors.surfaceElevated
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)) {
                                        if (!isMine) {
                                            Text(
                                                text = msg.senderName,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = colors.accentGold
                                            )
                                        }
                                        Text(
                                            text = msg.text,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textPrimary
                                        )
                                    }
                                }
                            }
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
                        items(KineticStickerPack.all.take(8), key = { it.id }, contentType = { "sticker_chip" }) { st ->
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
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

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(STRIKE_QUICK_BANTER, key = { it }, contentType = { "banter_chip" }) { banter ->
                        Surface(
                            onClick = {
                                FeedbackManager.playEmojiPop()
                                onSendMessage(banter, "")
                            },
                            shape = CircleShape,
                            color = colors.surfaceElevated,
                            modifier = Modifier.height(32.dp)
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(banter, style = MaterialTheme.typography.labelSmall, color = colors.textPrimary)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(onClick = { showStickers = !showStickers }) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEmotions,
                            contentDescription = "Stickers",
                            tint = if (showStickers) colors.primary else colors.textSecondary
                        )
                    }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it.take(240) },
                        singleLine = true,
                        placeholder = { Text("Message match…", style = MaterialTheme.typography.bodySmall) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                val clean = draft.trim()
                                if (clean.isNotEmpty()) {
                                    onSendMessage(clean, "")
                                    draft = ""
                                    keyboardController?.hide()
                                    focusManager.clearFocus(force = true)
                                }
                            }
                        ),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primary,
                            unfocusedBorderColor = colors.hairline
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            val clean = draft.trim()
                            if (clean.isNotEmpty()) {
                                onSendMessage(clean, "")
                                draft = ""
                                coroutineScope.launch { runCatching { listState.animateScrollToItem(0) } }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send",
                            tint = colors.primary
                        )
                    }
                }
            }
        }
    }
}
