package com.example.snakes

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import com.example.data.FeedbackManager
import com.example.data.VoiceCallManager
import com.example.ludo.ClassicArenaPawnSpriteCache
import com.example.ui.components.MorganPillButton
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private val QUICK_SNAKES_EMOJIS = listOf("🙏", "🔥", "💀", "😂", "😤", "👏")
private val QUICK_SNAKES_STICKERS = listOf(
    "🐍 Watch out!",
    "🪜 Climb time!",
    "🎲 Lucky 6!",
    "🏆 Crown 100!",
    "💥 Bumped!",
    "GG! 👏"
)
private const val TURN_TIMER_MS = 25_000L

private data class ActivePawnMotion(
    val uid: String,
    val xPx: Float,
    val yPx: Float,
    val liftPx: Float = 0f,
    val wobbleDeg: Float = 0f,
    val scaleBoost: Float = 1f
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
 * Full-screen studio-grade Snakes & Ladders gameplay screen with zero-overlap vertical layout,
 * offscreen-cached 10×10 board, 2.5D sculpted pawns, 4-stage frame-synced animations,
 * Agora Live Voice (`snakes_${roomCode}`), emoji/speech-pill popups, and isolated chat drawer.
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
    onRematch: () -> Unit,
    onLeaveRoom: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = MorganTheme.colors
    val room = uiState.room ?: return
    val meta = room.meta
    val game = room.game
    val orderedPlayers = room.orderedPlayers
    val effectiveTheme = uiState.effectiveTheme
    val preset = remember(meta.boardTheme, uiState.isSoloMode, effectiveTheme) {
        // In solo mode allow changing preset freely; in online rooms lock gameplay paths to room.meta.boardTheme
        SnakesBoardPresets.forTheme(if (uiState.isSoloMode) effectiveTheme else meta.boardTheme)
    }

    val soundEnabled by FeedbackManager.soundEnabled.collectAsStateWithLifecycle()
    val hapticsEnabled by FeedbackManager.hapticsEnabled.collectAsStateWithLifecycle()
    val voiceState by VoiceCallManager.state.collectAsStateWithLifecycle()

    val snakesVoiceChannelId = remember(meta.roomCode, uiState.isSoloMode) {
        if (!uiState.isSoloMode && meta.roomCode.isNotBlank()) "snakes_${meta.roomCode}" else null
    }
    val isInVoice = snakesVoiceChannelId != null && voiceState.isInChannel(snakesVoiceChannelId)

    val myPlayer = room.players[currentUserId]
    val opponents = remember(orderedPlayers, currentUserId) {
        orderedPlayers.filter { it.uid != currentUserId }
    }
    val isMyTurn = meta.status == SnakesRoomStatus.PLAYING &&
        game.phase == SnakesGamePhase.ROLLING &&
        game.turnUid == currentUserId
    val isFinished = meta.status == SnakesRoomStatus.FINISHED || game.phase == SnakesGamePhase.FINISHED

    var showLeaveDialog by remember { mutableStateOf(false) }
    var showThemeMenu by remember { mutableStateOf(false) }
    var boardSizePx by remember { mutableIntStateOf(0) }

    // Visual display positions per UID (held back during animations so pawns never teleport)
    val visualPositions = remember(meta.roomCode) { mutableStateMapOf<String, Int>() }
    var activeMotion by remember { mutableStateOf<ActivePawnMotion?>(null) }
    var isAnimatingRoll by remember { mutableStateOf(false) }
    var displayedDiceValue by remember { mutableIntStateOf(game.diceValue.coerceIn(1, 6)) }
    val diceShakeAnim = remember { Animatable(0f) }
    val diceScaleAnim = remember { Animatable(1f) }
    var lastAnimatedRollId by remember(meta.roomCode) { mutableStateOf("") }
    var showVictoryConfetti by remember(meta.roomCode) { mutableStateOf(false) }
    val confettiProgress = remember { Animatable(0f) }

    // Speech-pill popups (auto-dismiss after 6 seconds)
    val activeSpeechByUid = remember(meta.roomCode) { mutableStateMapOf<String, Pair<String, Long>>() }

    // Sync voice permission launcher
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
            Toast.makeText(context, "Microphone permission is required for live voice.", Toast.LENGTH_SHORT).show()
        }
    }

    val handleLeaveConfirmed: () -> Unit = {
        snakesVoiceChannelId?.let { VoiceCallManager.leaveIfInChannel(it) }
        onLeaveRoom()
    }

    DisposableEffect(snakesVoiceChannelId) {
        onDispose {
            snakesVoiceChannelId?.let { VoiceCallManager.leaveIfInChannel(it) }
        }
    }

    BackHandler(enabled = true) {
        when {
            uiState.isChatOpen -> onToggleChatDrawer(false)
            isFinished || uiState.isSoloMode -> handleLeaveConfirmed()
            else -> showLeaveDialog = true
        }
    }

    // Initialize visual positions for any player not currently animating
    LaunchedEffect(room.positions, isAnimatingRoll) {
        if (!isAnimatingRoll) {
            room.positions.forEach { (uid, pos) ->
                visualPositions[uid] = pos
            }
        }
    }

    // Turn alert audio when turn switches to local player
    var prevTurnUid by remember(meta.roomCode) { mutableStateOf("") }
    LaunchedEffect(game.turnUid, meta.status) {
        if (meta.status == SnakesRoomStatus.PLAYING &&
            game.turnUid == currentUserId &&
            prevTurnUid.isNotBlank() &&
            prevTurnUid != currentUserId
        ) {
            FeedbackManager.playTurnAlert()
        }
        prevTurnUid = game.turnUid
    }

    // Watch reactions & chat messages for 6-second floating speech-pill popups
    LaunchedEffect(room.reactions) {
        val now = System.currentTimeMillis()
        room.reactions.forEach { (uid, reaction) ->
            if (now - reaction.timestamp <= 6_000L) {
                val existing = activeSpeechByUid[uid]
                if (existing == null || reaction.timestamp > existing.second) {
                    activeSpeechByUid[uid] = reaction.emoji to reaction.timestamp
                    if (uid != currentUserId) FeedbackManager.playEmojiPop()
                }
            }
        }
    }
    LaunchedEffect(room.chatMessages.lastOrNull()?.id) {
        val latest = room.chatMessages.lastOrNull() ?: return@LaunchedEffect
        val now = System.currentTimeMillis()
        if (now - latest.timestamp <= 6_000L) {
            activeSpeechByUid[latest.senderUid] = latest.text.take(36) to latest.timestamp
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            val now = System.currentTimeMillis()
            val expired = activeSpeechByUid.entries
                .filter { now - it.value.second > 6_000L }
                .map { it.key }
            expired.forEach { activeSpeechByUid.remove(it) }
        }
    }

    // 4-Stage Frame-Synced Roll -> Tile Hop -> Ladder/Snake Slide -> Crown Victory Pipeline
    val latestRoll = game.lastRoll
    LaunchedEffect(latestRoll?.rollId, boardSizePx) {
        val roll = latestRoll ?: return@LaunchedEffect
        if (roll.rollId.isBlank() || roll.rollId == lastAnimatedRollId) return@LaunchedEffect
        if (boardSizePx <= 0) return@LaunchedEffect

        lastAnimatedRollId = roll.rollId
        isAnimatingRoll = true
        val boardF = boardSizePx.toFloat()
        val cellPx = boardF / 10f

        try {
            // Hold roller visually at fromPos while dice tumbles
            visualPositions[roll.rollerUid] = roll.fromPos

            // Stage 1: Dice Tumble (425ms)
            FeedbackManager.playDiceRoll(isRemote = roll.rollerUid != currentUserId)
            val tumbleFrames = 7
            val frameMs = 425L / tumbleFrames
            repeat(tumbleFrames - 1) { idx ->
                displayedDiceValue = ((idx * 2 + roll.value) % 6) + 1
                diceShakeAnim.animateTo(
                    targetValue = if (idx % 2 == 0) 14f else -14f,
                    animationSpec = tween(frameMs.toInt(), easing = LinearEasing)
                )
            }
            displayedDiceValue = roll.value.coerceIn(1, 6)
            diceShakeAnim.animateTo(0f, animationSpec = spring(stiffness = Spring.StiffnessMedium))
            diceScaleAnim.snapTo(1.20f)
            diceScaleAnim.animateTo(1f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy))
            if (roll.value == 6) {
                FeedbackManager.playRollSix()
            }

            // Stage 2: Tile-by-Tile Parabolic Hops (180ms/tile)
            val walkSteps = buildWalkSequence(roll)
            var currentPos = roll.fromPos
            walkSteps.forEachIndexed { stepIdx, nextSq ->
                val startPt = if (currentPos <= 0) {
                    val sq1 = SnakesBoardGeometry.squareCenterPx(1, boardF)
                    Offset(sq1.x, boardF + cellPx * 0.20f)
                } else {
                    SnakesBoardGeometry.squareCenterPx(currentPos, boardF)
                }
                val endPt = SnakesBoardGeometry.squareCenterPx(nextSq, boardF)
                val hopAnim = Animatable(0f)
                FeedbackManager.playTokenHop(stepIndex = stepIdx)
                hopAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                ) {
                    val t = value
                    val px = startPt.x + (endPt.x - startPt.x) * t
                    val py = startPt.y + (endPt.y - startPt.y) * t
                    val arcLift = sin(PI * t.toDouble()).toFloat() * cellPx * 0.44f
                    activeMotion = ActivePawnMotion(
                        uid = roll.rollerUid,
                        xPx = px,
                        yPx = py,
                        liftPx = arcLift,
                        wobbleDeg = sin(PI * t.toDouble()).toFloat() * 6f
                    )
                }
                currentPos = nextSq
                visualPositions[roll.rollerUid] = nextSq
            }

            // Stage 3: Ladder Climb (560ms) or Bézier Snake Slide (680ms) or Bump/Triple-6 feedback
            when (roll.eventType) {
                SnakesEventType.LADDER -> {
                    FeedbackManager.playLadderClimb()
                    val climbAnim = Animatable(0f)
                    climbAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
                    ) {
                        val pt = SnakesBoardGeometry.evaluateLadderPoint(
                            startSq = roll.walkEndPos,
                            endSq = roll.finalPos,
                            t = value,
                            boardSizePx = boardF
                        )
                        val rungHop = kotlin.math.abs(sin(value * 5.0 * PI)).toFloat() * cellPx * 0.14f
                        activeMotion = ActivePawnMotion(
                            uid = roll.rollerUid,
                            xPx = pt.x,
                            yPx = pt.y,
                            liftPx = rungHop,
                            scaleBoost = 1.08f
                        )
                    }
                }
                SnakesEventType.SNAKE -> {
                    FeedbackManager.playSnakeSlide()
                    val slideAnim = Animatable(0f)
                    slideAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing)
                    ) {
                        val pt = SnakesBoardGeometry.evaluateSnakePoint(
                            headSq = roll.walkEndPos,
                            tailSq = roll.finalPos,
                            t = value,
                            boardSizePx = boardF
                        )
                        val wobble = sin(value * 6.0 * PI).toFloat() * 14f
                        activeMotion = ActivePawnMotion(
                            uid = roll.rollerUid,
                            xPx = pt.x,
                            yPx = pt.y,
                            liftPx = cellPx * 0.08f,
                            wobbleDeg = wobble,
                            scaleBoost = 0.96f
                        )
                    }
                }
                SnakesEventType.TRIPLE_SIX, SnakesEventType.OVERSHOOT -> {
                    FeedbackManager.playInvalidAction()
                }
                SnakesEventType.BUMP -> {
                    FeedbackManager.playCaptureCut()
                }
                else -> Unit
            }

            // If a rival was bumped in Rival Chaos, animate/update victim cleanly
            if (roll.bumpedVictimUid.isNotBlank()) {
                if (roll.eventType != SnakesEventType.BUMP) {
                    FeedbackManager.playCaptureCut()
                }
                visualPositions[roll.bumpedVictimUid] = roll.bumpedToPos
            }

            visualPositions[roll.rollerUid] = roll.finalPos

            // Stage 4: Square 100 Victory Fanfare + Confetti
            if (roll.finalPos >= 100) {
                showVictoryConfetti = true
                FeedbackManager.playVictoryFanfare()
                confettiProgress.snapTo(0f)
                confettiProgress.animateTo(1f, animationSpec = tween(2_200, easing = LinearEasing))
                FeedbackManager.playVictoryEncore()
            }
        } finally {
            // Critical safety net: never leave any pawn frozen mid-air on recomposition/cancellation
            activeMotion = null
            isAnimatingRoll = false
            room.positions.forEach { (uid, pos) ->
                visualPositions[uid] = pos
            }
        }
    }

    // Turn Countdown Timer (0f..1f remaining fraction)
    var turnRemainingFraction by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(game.turnUid, game.turnStartedAt, meta.status) {
        if (meta.status != SnakesRoomStatus.PLAYING) {
            turnRemainingFraction = 1f
            return@LaunchedEffect
        }
        while (true) {
            val elapsed = (System.currentTimeMillis() - game.turnStartedAt).coerceAtLeast(0L)
            turnRemainingFraction = (1f - elapsed.toFloat() / TURN_TIMER_MS.toFloat()).coerceIn(0f, 1f)
            delay(80L)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .testTag("snakes_game_screen")
    ) {
        // Main Non-Overlapping Vertical Layout
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Compact Top App Bar (48dp)
            SnakesTopAppBar(
                roomCode = meta.roomCode,
                mode = meta.mode,
                isSoloMode = uiState.isSoloMode,
                isInVoice = isInVoice,
                isVoiceMuted = voiceState.isMuted,
                soundEnabled = soundEnabled,
                hapticsEnabled = hapticsEnabled,
                showThemeMenu = showThemeMenu,
                selectedTheme = effectiveTheme,
                onBack = {
                    if (isFinished || uiState.isSoloMode) handleLeaveConfirmed() else showLeaveDialog = true
                },
                onVoiceClick = {
                    if (uiState.isSoloMode) {
                        Toast.makeText(context, "Voice chat is available in multiplayer rooms.", Toast.LENGTH_SHORT).show()
                    } else if (isInVoice) {
                        VoiceCallManager.toggleMute()
                    } else {
                        val hasMic = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasMic) startJoinVoice() else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onThemeMenuToggle = { showThemeMenu = it },
                onSelectTheme = { theme ->
                    showThemeMenu = false
                    SnakesBoardThemePrefs.selectTheme(context, theme)
                    onSelectTheme(theme)
                },
                onToggleSound = { FeedbackManager.setSoundEnabled(!soundEnabled) },
                onToggleHaptics = { FeedbackManager.setHapticsEnabled(!hapticsEnabled) }
            )

            // 2. Fixed 38.dp Out-of-Board Status Ticker
            SnakesStatusTicker(
                statusText = game.statusText.ifBlank {
                    val activeName = room.players[game.turnUid]?.bestName ?: "Player"
                    "$activeName's turn"
                },
                eventType = game.lastRoll?.eventType,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
            )

            // 3. Opponent HUD Row (cleanly separated above the board)
            if (opponents.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    opponents.forEach { opp ->
                        val oppPos = visualPositions[opp.uid] ?: room.positionOf(opp.uid)
                        val isOppTurn = meta.status == SnakesRoomStatus.PLAYING && game.turnUid == opp.uid
                        val isSpeaking = isInVoice && voiceState.speakingAgoraUids.contains(
                            VoiceCallManager.toAgoraUid(opp.uid)
                        )
                        SnakesPlayerHudPod(
                            player = opp,
                            position = oppPos,
                            isTurn = isOppTurn,
                            timerFraction = if (isOppTurn) turnRemainingFraction else 0f,
                            isSpeaking = isSpeaking,
                            speechText = activeSpeechByUid[opp.uid]?.first,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 4. Centered 10×10 Illustrated Board + Attached Start Tray
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                val maxBoardDp = minOf(maxWidth, (maxHeight - 36.dp).coerceAtLeast(220.dp), 480.dp)
                val density = LocalDensity.current

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    // Square 10x10 Illustrated Board
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        shadowElevation = 10.dp,
                        border = BorderStroke(2.dp, colors.hairline.copy(alpha = 0.75f)),
                        modifier = Modifier
                            .size(maxBoardDp)
                            .onSizeChanged { boardSizePx = it.width }
                            .testTag("snakes_board_canvas")
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            val cachedBitmap = remember(boardSizePx, effectiveTheme) {
                                if (boardSizePx > 0) {
                                    SnakesBoardCache.getOrRender(boardSizePx, effectiveTheme)
                                } else {
                                    null
                                }
                            }

                            // Static Pre-Rendered 10x10 Illustrated Board
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                cachedBitmap?.let { bmp ->
                                    drawImage(
                                        image = bmp,
                                        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                                        filterQuality = FilterQuality.High
                                    )
                                }
                            }

                            // Dynamic 2.5D Sculpted Pawns Layer
                            if (boardSizePx > 0) {
                                val boardF = boardSizePx.toFloat()
                                val cellPx = boardF / 10f

                                // Group stationary on-board pawns (`1..100`) by tile for quadrant mini-clusters
                                val stationaryOnBoard = orderedPlayers
                                    .filter { p -> activeMotion?.uid != p.uid }
                                    .mapNotNull { p ->
                                        val sq = (visualPositions[p.uid] ?: room.positionOf(p.uid))
                                        if (sq in 1..100) p to sq else null
                                    }
                                    .groupBy { it.second }

                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    stationaryOnBoard.forEach { (square, entries) ->
                                        val center = SnakesBoardGeometry.squareCenterPx(square, boardF)
                                        val count = entries.size
                                        val clusterOffsets = clusterOffsetsFor(count, cellPx)
                                        val scale = when (count) {
                                            1 -> 1.0f
                                            2 -> 0.78f
                                            else -> 0.68f
                                        }
                                        entries.forEachIndexed { idx, (player, _) ->
                                            val off = clusterOffsets[idx.coerceAtMost(clusterOffsets.lastIndex)]
                                            drawSculptedSnakesPawn(
                                                seat = player.seat,
                                                center = center + off,
                                                cellPx = cellPx,
                                                scale = scale,
                                                liftPx = 0f,
                                                isTurn = game.turnUid == player.uid && meta.status == SnakesRoomStatus.PLAYING
                                            )
                                        }
                                    }

                                    // Draw actively animating pawn on top
                                    activeMotion?.let { motion ->
                                        val player = room.players[motion.uid]
                                        if (player != null) {
                                            drawSculptedSnakesPawn(
                                                seat = player.seat,
                                                center = Offset(motion.xPx, motion.yPx),
                                                cellPx = cellPx,
                                                scale = 1.05f * motion.scaleBoost,
                                                liftPx = motion.liftPx,
                                                isTurn = true
                                            )
                                        }
                                    }
                                }
                            }

                            // Confetti Cannon Overlay on Square 100 Victory
                            if (showVictoryConfetti && confettiProgress.value < 0.99f) {
                                VictoryConfettiLayer(
                                    progress = confettiProgress.value,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }

                    // Compact Attached "Start" Tray directly underneath Square 1 (for off-board pawns at position 0)
                    val waitingAtStart = orderedPlayers.filter { p ->
                        activeMotion?.uid != p.uid && (visualPositions[p.uid] ?: room.positionOf(p.uid)) == 0
                    }
                    Row(
                        modifier = Modifier
                            .width(maxBoardDp)
                            .height(30.dp)
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colors.surfaceElevated,
                            border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.7f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "START",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.8.sp,
                                        fontSize = 10.sp
                                    ),
                                    color = colors.textSecondary
                                )
                                if (waitingAtStart.isEmpty()) {
                                    Text(
                                        text = "All pawns on board",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = colors.textSecondary.copy(alpha = 0.7f)
                                    )
                                } else {
                                    waitingAtStart.forEach { p ->
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(p.seatEnum.accentColor)
                                                .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. Local Player HUD + Tappable 3D Dice
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (myPlayer != null) {
                    val myPos = visualPositions[myPlayer.uid] ?: room.positionOf(myPlayer.uid)
                    val isMeSpeaking = isInVoice && voiceState.speakingAgoraUids.contains(
                        VoiceCallManager.toAgoraUid(myPlayer.uid)
                    )
                    SnakesPlayerHudPod(
                        player = myPlayer,
                        position = myPos,
                        isTurn = isMyTurn,
                        timerFraction = if (isMyTurn) turnRemainingFraction else 0f,
                        isSpeaking = isMeSpeaking,
                        speechText = activeSpeechByUid[myPlayer.uid]?.first,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Tappable 3D Rounded Dice
                Snakes3DDiceButton(
                    value = displayedDiceValue,
                    canRoll = isMyTurn && !isAnimatingRoll && !uiState.isSubmittingRoll,
                    tiltDeg = diceShakeAnim.value,
                    scale = diceScaleAnim.value,
                    accentColor = myPlayer?.seatEnum?.accentColor ?: colors.primary,
                    onClick = {
                        if (isMyTurn && !isAnimatingRoll && !uiState.isSubmittingRoll) {
                            onRollDice()
                        } else {
                            FeedbackManager.playInvalidAction()
                        }
                    }
                )
            }

            // 6. Floating Bottom Dock (54.dp): 6 Emoji Quick-Reactions + Terracotta Chat Button
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = colors.surfaceElevated,
                border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.75f)),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .height(54.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        QUICK_SNAKES_EMOJIS.forEach { emoji ->
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        FeedbackManager.playEmojiPop()
                                        onSendReaction(emoji)
                                    }
                                    .testTag("snakes_emoji_$emoji"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = emoji, fontSize = 20.sp)
                            }
                        }
                    }

                    // Terracotta Chat Drawer Trigger with Unread Badge
                    Box {
                        Surface(
                            onClick = {
                                FeedbackManager.playUiTap()
                                onToggleChatDrawer(true)
                            },
                            shape = CircleShape,
                            color = colors.primary,
                            modifier = Modifier
                                .height(40.dp)
                                .testTag("snakes_open_chat_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ChatBubble,
                                    contentDescription = "Open game chat",
                                    tint = colors.onPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Chat",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = colors.onPrimary
                                )
                            }
                        }
                        if (uiState.unreadChatCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 3.dp, y = (-3).dp)
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(colors.danger),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = uiState.unreadChatCount.coerceAtMost(9).toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }

        // Isolated Scrim Chat Drawer Overlay
        AnimatedVisibility(
            visible = uiState.isChatOpen,
            enter = fadeIn(tween(180)) + slideInVertically(initialOffsetY = { it / 2 }),
            exit = fadeOut(tween(160)) + slideOutVertically(targetOffsetY = { it / 2 }),
            modifier = Modifier.fillMaxSize()
        ) {
            SnakesChatDrawerOverlay(
                messages = room.chatMessages,
                currentUserId = currentUserId,
                onSendText = { text -> onSendChatMessage(text, false) },
                onSendSticker = { sticker -> onSendChatMessage(sticker, true) },
                onClose = { onToggleChatDrawer(false) }
            )
        }

        // Victory Podium Overlay (after Crown 100 reached)
        AnimatedVisibility(
            visible = isFinished && !isAnimatingRoll,
            enter = fadeIn(tween(260)) + scaleIn(initialScale = 0.90f),
            exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.95f),
            modifier = Modifier.fillMaxSize()
        ) {
            SnakesVictoryPodiumOverlay(
                room = room,
                currentUserId = currentUserId,
                onRematch = onRematch,
                onBackToLobby = handleLeaveConfirmed
            )
        }
    }

    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            title = { Text("Leave Match?") },
            text = { Text("Leave Snakes & Ladders room #${meta.roomCode}? If everyone leaves, the room closes automatically.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveDialog = false
                        handleLeaveConfirmed()
                    }
                ) {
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
}

private fun buildWalkSequence(roll: SnakesLastRoll): List<Int> {
    if (roll.eventType == SnakesEventType.OVERSHOOT || roll.eventType == SnakesEventType.TRIPLE_SIX) {
        return emptyList()
    }
    val rawTarget = roll.fromPos + roll.value
    if (rawTarget <= 100) {
        if (roll.walkEndPos <= roll.fromPos) return emptyList()
        return ((roll.fromPos + 1)..roll.walkEndPos).toList()
    }
    // Rival Chaos bounce off 100: walk up to 100, then bounce backward to walkEndPos
    val up = ((roll.fromPos + 1)..100).toList()
    val down = if (roll.walkEndPos < 100) (99 downTo roll.walkEndPos).toList() else emptyList()
    return up + down
}

private fun clusterOffsetsFor(count: Int, cellPx: Float): List<Offset> {
    val d = cellPx * 0.21f
    return when (count) {
        1 -> listOf(Offset.Zero)
        2 -> listOf(Offset(-d, -d * 0.35f), Offset(d, d * 0.35f))
        3 -> listOf(Offset(0f, -d), Offset(-d, d * 0.75f), Offset(d, d * 0.75f))
        else -> listOf(Offset(-d, -d), Offset(d, -d), Offset(-d, d), Offset(d, d))
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSculptedSnakesPawn(
    seat: Int,
    center: Offset,
    cellPx: Float,
    scale: Float,
    liftPx: Float,
    isTurn: Boolean
) {
    val sprite = ClassicArenaPawnSpriteCache.getSprite(seat)
    val floorY = center.y + cellPx * 0.24f * scale

    // Highlight floor halo on active player's turn
    if (isTurn) {
        val seatColor = SnakesSeat.fromIndex(seat).accentColor
        drawOval(
            color = seatColor.copy(alpha = 0.28f),
            topLeft = Offset(center.x - cellPx * 0.42f * scale, floorY - cellPx * 0.19f * scale),
            size = Size(cellPx * 0.84f * scale, cellPx * 0.38f * scale)
        )
    }

    // Decoupled Ground Shadow
    val liftFrac = (liftPx / (cellPx * 0.5f)).coerceIn(0f, 1f)
    val shadowScale = (1f - 0.35f * liftFrac).coerceIn(0.62f, 1f)
    val shadowRx = cellPx * 0.30f * scale * shadowScale
    val shadowRy = cellPx * 0.12f * scale * shadowScale
    drawOval(
        color = Color.Black.copy(alpha = 0.38f * shadowScale),
        topLeft = Offset(center.x - shadowRx, floorY - shadowRy * 0.4f),
        size = Size(shadowRx * 2f, shadowRy * 2f)
    )

    // 2.5D Sculpted Royal Pawn Sprite
    val spriteW = (cellPx * 0.78f * scale).roundToInt().coerceAtLeast(12)
    val spriteH = (cellPx * 0.98f * scale).roundToInt().coerceAtLeast(15)
    val dstLeft = (center.x - spriteW / 2f).roundToInt()
    val dstTop = (floorY - spriteH * 0.92f - liftPx).roundToInt()
    drawImage(
        image = sprite,
        dstOffset = IntOffset(dstLeft, dstTop),
        dstSize = IntSize(spriteW, spriteH),
        filterQuality = FilterQuality.High
    )
}

@Composable
private fun SnakesTopAppBar(
    roomCode: String,
    mode: SnakesMode,
    isSoloMode: Boolean,
    isInVoice: Boolean,
    isVoiceMuted: Boolean,
    soundEnabled: Boolean,
    hapticsEnabled: Boolean,
    showThemeMenu: Boolean,
    selectedTheme: SnakesBoardTheme,
    onBack: () -> Unit,
    onVoiceClick: () -> Unit,
    onThemeMenuToggle: (Boolean) -> Unit,
    onSelectTheme: (SnakesBoardTheme) -> Unit,
    onToggleSound: () -> Unit,
    onToggleHaptics: () -> Unit
) {
    val colors = MorganTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .size(48.dp)
                .testTag("snakes_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = colors.textPrimary
            )
        }

        // Room Code + Mode Pill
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
                    text = if (isSoloMode) "SOLO" else "#$roomCode",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    ),
                    color = colors.textPrimary
                )
                Text(
                    text = "•",
                    color = colors.textSecondary
                )
                Text(
                    text = mode.label,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (mode == SnakesMode.RIVAL_CHAOS) colors.accentGold else colors.secondary
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // Agora Live Voice Button
        if (!isSoloMode) {
            IconButton(
                onClick = onVoiceClick,
                modifier = Modifier
                    .size(44.dp)
                    .testTag("snakes_voice_button")
            ) {
                val tint = when {
                    isInVoice && !isVoiceMuted -> colors.secondary
                    isInVoice && isVoiceMuted -> colors.danger
                    else -> colors.textSecondary
                }
                Icon(
                    imageVector = when {
                        isInVoice && isVoiceMuted -> Icons.Rounded.MicOff
                        isInVoice -> Icons.Rounded.Mic
                        else -> Icons.Rounded.HeadsetMic
                    },
                    contentDescription = if (isInVoice) "Toggle voice mute" else "Join live voice",
                    tint = tint,
                    modifier = Modifier.size(21.dp)
                )
            }
        }

        // Theme Switcher
        Box {
            IconButton(
                onClick = { onThemeMenuToggle(true) },
                modifier = Modifier
                    .size(44.dp)
                    .testTag("snakes_theme_switcher")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Palette,
                    contentDescription = "Switch board theme",
                    tint = colors.accentGold,
                    modifier = Modifier.size(20.dp)
                )
            }
            DropdownMenu(
                expanded = showThemeMenu,
                onDismissRequest = { onThemeMenuToggle(false) }
            ) {
                SnakesBoardTheme.entries.forEach { theme ->
                    DropdownMenuItem(
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(theme.swatchPrimary)
                                        .border(1.5.dp, theme.swatchAccent, CircleShape)
                                )
                                Text(
                                    text = theme.label,
                                    fontWeight = if (theme == selectedTheme) FontWeight.ExtraBold else FontWeight.Normal
                                )
                            }
                        },
                        onClick = { onSelectTheme(theme) }
                    )
                }
            }
        }

        IconButton(
            onClick = onToggleSound,
            modifier = Modifier.size(42.dp)
        ) {
            Icon(
                imageVector = if (soundEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                contentDescription = "Toggle sound",
                tint = if (soundEnabled) colors.textPrimary else colors.textSecondary.copy(alpha = 0.55f),
                modifier = Modifier.size(20.dp)
            )
        }

        IconButton(
            onClick = onToggleHaptics,
            modifier = Modifier.size(42.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Vibration,
                contentDescription = "Toggle haptics",
                tint = if (hapticsEnabled) colors.textPrimary else colors.textSecondary.copy(alpha = 0.55f),
                modifier = Modifier.size(19.dp)
            )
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
        SnakesEventType.LADDER -> colors.secondary
        SnakesEventType.SNAKE -> colors.danger
        SnakesEventType.BUMP, SnakesEventType.BOUNCE -> colors.accentGold
        SnakesEventType.TRIPLE_SIX -> colors.danger
        else -> colors.primary
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.38f)),
        modifier = modifier.height(38.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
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
    isSpeaking: Boolean,
    speechText: String?,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val seatColor = player.seatEnum.accentColor
    Box(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (isTurn) colors.surfaceElevated else colors.surface,
            border = BorderStroke(
                width = if (isTurn) 1.6.dp else 1.dp,
                color = if (isTurn) seatColor else colors.hairline.copy(alpha = 0.65f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .border(
                                width = if (isSpeaking) 2.2.dp else 1.5.dp,
                                color = if (isSpeaking) colors.secondary else seatColor,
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
                                Text(text = "🐍", fontSize = 16.sp)
                            }
                        } else {
                            MorganSquircleAvatar(
                                name = player.bestName,
                                photoUrl = player.photoUrl,
                                size = 30.dp
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = player.bestName,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (position <= 0) "At Start" else "Sq $position / 100",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = if (isTurn) seatColor else colors.textSecondary,
                            maxLines = 1
                        )
                    }
                }

                // Full-width bottom countdown bar on active turn
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(colors.hairline.copy(alpha = 0.4f))
                ) {
                    if (isTurn) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(timerFraction.coerceIn(0f, 1f))
                                .background(
                                    if (timerFraction < 0.28f) colors.danger else seatColor
                                )
                        )
                    }
                }
            }
        }

        // Floating 6s Speech-Pill Popup
        AnimatedVisibility(
            visible = !speechText.isNullOrBlank(),
            enter = fadeIn() + scaleIn(initialScale = 0.8f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = (-4).dp, y = (-12).dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.primary,
                shadowElevation = 6.dp
            ) {
                Text(
                    text = speechText.orEmpty(),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.onPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun Snakes3DDiceButton(
    value: Int,
    canRoll: Boolean,
    tiltDeg: Float,
    scale: Float,
    accentColor: Color,
    onClick: () -> Unit
) {
    val pulseTransition = rememberInfiniteTransition(label = "snakes_dice_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(720, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "snakes_dice_scale"
    )
    val effectiveScale = scale * if (canRoll) pulseScale else 1f

    Box(
        modifier = Modifier
            .size(64.dp)
            .graphicsLayer {
                rotationZ = tiltDeg
                scaleX = effectiveScale
                scaleY = effectiveScale
            }
            .shadow(
                elevation = if (canRoll) 12.dp else 4.dp,
                shape = RoundedCornerShape(16.dp),
                ambientColor = accentColor,
                spotColor = accentColor
            )
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFFFFFDF7), Color(0xFFF2E5CE))
                )
            )
            .border(
                width = if (canRoll) 2.5.dp else 1.2.dp,
                color = if (canRoll) accentColor else Color(0x558B7355),
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .testTag("snakes_roll_dice_button"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(11.dp)) {
            val w = size.width
            val h = size.height
            val pipR = (size.minDimension * 0.115f).coerceAtLeast(3f)
            val pipColor = if (value == 6) Color(0xFFD93829) else Color(0xFF1F1711)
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
                drawCircle(color = pipColor, radius = pipR, center = pos)
            }
        }
    }
}

@Composable
private fun SnakesChatDrawerOverlay(
    messages: List<SnakesChatMessage>,
    currentUserId: String,
    onSendText: (String) -> Unit,
    onSendSticker: (String) -> Unit,
    onClose: () -> Unit
) {
    val colors = MorganTheme.colors
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClose
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = colors.surface,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .fillMaxHeight(0.56f)
                .imePadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("snakes_chat_drawer")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Table Chat",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.textPrimary
                    )
                    IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close chat",
                            tint = colors.textSecondary
                        )
                    }
                }

                // Quick Sticker Chips
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(QUICK_SNAKES_STICKERS) { sticker ->
                        Surface(
                            onClick = {
                                FeedbackManager.playEmojiPop()
                                onSendSticker(sticker)
                            },
                            shape = CircleShape,
                            color = colors.surfaceElevated,
                            border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.65f))
                        ) {
                            Text(
                                text = sticker,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                // Messages List
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    if (messages.isEmpty()) {
                        item {
                            Text(
                                text = "Send a quick sticker or message to the table!",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp)
                            )
                        }
                    } else {
                        items(messages, key = { it.id }) { msg ->
                            val isMine = msg.senderUid == currentUserId
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isMine) colors.primary else colors.surfaceElevated
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
                                        if (!isMine) {
                                            Text(
                                                text = msg.senderName,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = SnakesSeat.fromIndex(msg.seat).accentColor
                                            )
                                        }
                                        Text(
                                            text = msg.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (isMine) colors.onPrimary else colors.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Composer Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it.take(200) },
                        placeholder = { Text("Say something…") },
                        singleLine = true,
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primary,
                            unfocusedBorderColor = colors.hairline.copy(alpha = 0.7f)
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                val clean = draft.trim()
                                if (clean.isNotBlank()) {
                                    onSendText(clean)
                                    draft = ""
                                }
                            }
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        onClick = {
                            val clean = draft.trim()
                            if (clean.isNotBlank()) {
                                FeedbackManager.playMessageSent()
                                onSendText(clean)
                                draft = ""
                            }
                        },
                        shape = CircleShape,
                        color = colors.primary,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send",
                                tint = colors.onPrimary,
                                modifier = Modifier.size(20.dp)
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
            .background(Color.Black.copy(alpha = 0.70f))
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
