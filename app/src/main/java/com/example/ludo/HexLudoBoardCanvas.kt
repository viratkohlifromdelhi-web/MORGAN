package com.example.ludo

import android.graphics.Paint
import android.graphics.Typeface
import android.os.SystemClock
import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.BuildConfig
import com.example.data.FeedbackManager
import com.example.data.feedback.FeedbackEvent
import com.example.data.feedback.FeedbackEventKind
import com.example.data.feedback.FeedbackOrigin
import com.example.games.GameHaptics
import com.example.games.GameSoundEngine
import com.example.ui.theme.LocalReducedMotion
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class HexTileQuad(
    val p0: Offset,
    val p1: Offset,
    val p2: Offset,
    val p3: Offset,
    val center: Offset
)

private data class HexActiveHop(
    val seat: Int,
    val tokenIdx: Int,
    val fromStep: Int,
    val toStep: Int
)

/**
 * Shared 6-arm hexagonal Ludo geometry used by BOTH rendering and touch hit-testing.
 *
 * - 6 radial arms at 60° intervals around a compact central 6-slice Home Hexagon.
 * - Per-device rotation: [anchorSeat] (local player's seat, 0..5) ALWAYS sits at Bottom (6 o'clock, +90°),
 *   with their Home Yard immediately beside it at Bottom-Left (7 o'clock, +120°).
 * - Exact 78-tile uniform rectangular clockwise outer track (`0..77`, 13 per arm — zero pinched corner wedges),
 *   6 colored 5-tile home lanes (`steps 77..81`), and center Home Hexagon (`step 82`), matching [LudoEngine].
 */
internal class HexLudoGeometry(
    val boardSize: Float,
    anchorSeat: Int
) {
    val cx = boardSize * 0.5f
    val cy = boardSize * 0.5f
    val center = Offset(cx, cy)
    private val normalizedAnchor = anchorSeat.mod(6)

    // Shrink central hexagon ~12% and balance arm tile proportions so every tile fits inside canvas with clean margin
    val maxRadius = boardSize * 0.482f
    val colW = maxRadius / 8.55f
    val rowH = colW * 0.94f
    val armHalfWidth = colW * 1.5f
    // Regular hexagon apothem where side length S = 3 * colW
    val hexApothem = (3f * colW) * (kotlin.math.sqrt(3.0).toFloat() / 2f)
    val hexVertexRadius = 3f * colW

    fun armAngleRad(arm: Int): Double =
        LudoEngine.hexArmAngleDeg(arm, normalizedAnchor) * PI / 180.0

    /** Outward unit vector along arm [arm]. */
    fun armOutward(arm: Int): Offset {
        val rad = armAngleRad(arm)
        return Offset(cos(rad).toFloat(), sin(rad).toFloat())
    }

    /** Clockwise perpendicular unit vector along arm [arm] (in screen space where +y is down). */
    fun armCw(arm: Int): Offset {
        val rad = armAngleRad(arm)
        return Offset(-sin(rad).toFloat(), cos(rad).toFloat())
    }

    /** Exact board point in arm-local coordinates: `col in {-1, 0, +1}`, `row in 0..5` (0=inner, 5=tip). */
    fun armCellCenter(arm: Int, col: Int, row: Int): Offset {
        val u = armOutward(arm)
        val cw = armCw(arm)
        val radial = hexApothem + (row + 0.5f) * rowH
        val lateral = col * colW
        return Offset(
            x = cx + u.x * radial + cw.x * lateral,
            y = cy + u.y * radial + cw.y * lateral
        )
    }

    fun armCellQuad(arm: Int, col: Int, row: Int): HexTileQuad {
        val u = armOutward(arm)
        val cw = armCw(arm)
        val r0 = hexApothem + row * rowH
        val r1 = hexApothem + (row + 1) * rowH
        val c0 = (col - 0.5f) * colW
        val c1 = (col + 0.5f) * colW
        fun pt(r: Float, c: Float) = Offset(
            x = cx + u.x * r + cw.x * c,
            y = cy + u.y * r + cw.y * c
        )
        val p0 = pt(r0, c0)
        val p1 = pt(r0, c1)
        val p2 = pt(r1, c1)
        val p3 = pt(r1, c0)
        return HexTileQuad(p0, p1, p2, p3, armCellCenter(arm, col, row))
    }

    /**
     * Maps any 6-player global outer track index `0..77` directly onto uniform rectangular arm tiles:
     * - `(arm, col = +1, row = 0)` steps cleanly across the central hexagon vertex directly to `(nextArm, col = -1, row = 0)`.
     * - For seat `a`:
     *   - `global = a * 13` (`step = 0`, START) -> `(arm = a, col = +1, row = 4)`
     *   - `global = (a * 13 + 76) % 78` (`step = 76`) -> `(arm = a, col = 0, row = 5)` (tip center!)
     *   - `global = a * 13 + 8` (SAFE STAR) -> `(arm = (a + 1) % 6, col = -1, row = 3)`
     */
    fun outerTileQuad(globalIdx: Int): HexTileQuad {
        val g = globalIdx.mod(LudoEngine.SIX_OUTER_LOOP_SIZE)
        val shifted = (g + 2).mod(LudoEngine.SIX_OUTER_LOOP_SIZE)
        val arm = shifted / 13
        val local = shifted % 13
        val nextArm = (arm + 1) % 6
        return when (local) {
            0 -> armCellQuad(arm, col = 0, row = 5)
            1 -> armCellQuad(arm, col = +1, row = 5)
            2 -> armCellQuad(arm, col = +1, row = 4) // START tile for seat = arm
            3 -> armCellQuad(arm, col = +1, row = 3)
            4 -> armCellQuad(arm, col = +1, row = 2)
            5 -> armCellQuad(arm, col = +1, row = 1)
            6 -> armCellQuad(arm, col = +1, row = 0)
            7 -> armCellQuad(nextArm, col = -1, row = 0)
            8 -> armCellQuad(nextArm, col = -1, row = 1)
            9 -> armCellQuad(nextArm, col = -1, row = 2)
            10 -> armCellQuad(nextArm, col = -1, row = 3) // SAFE STAR tile
            11 -> armCellQuad(nextArm, col = -1, row = 4)
            else -> armCellQuad(nextArm, col = -1, row = 5)
        }
    }

    fun outerTileCenter(globalIdx: Int): Offset = outerTileQuad(globalIdx).center

    /** Center of seat [seat]'s home-stretch lane tile for `step in 77..81`. */
    fun homeLaneCenter(seat: Int, step: Int): Offset {
        val idx = (step - LudoEngine.SIX_HOME_LANE_START_STEP).coerceIn(0, 4)
        val row = 4 - idx // step 77 -> row 4, ..., step 81 -> row 0
        return armCellCenter(seat.mod(6), col = 0, row = row)
    }

    /** Seat [seat]'s triangular home sanctuary center inside the central hexagon (`step == 82`). */
    fun homeTriangleCenter(seat: Int): Offset {
        val u = armOutward(seat.mod(6))
        val dist = hexApothem * 0.56f
        return Offset(cx + u.x * dist, cy + u.y * dist)
    }

    /**
     * Wedge Home Yard center for seat [seat] sitting cleanly in the 60° sector between arm [seat]
     * and arm `(seat + 1) % 6`, with generous clearance from flanking arms.
     */
    fun yardCenter(seat: Int): Offset {
        val bisectorRad = armAngleRad(seat.mod(6)) + PI / 6.0
        val dist = hexVertexRadius + rowH * 3.72f
        return Offset(
            x = cx + cos(bisectorRad).toFloat() * dist,
            y = cy + sin(bisectorRad).toFloat() * dist
        )
    }

    /** 4 upright base token slots inside seat [seat]'s home yard (always aligned neatly in 2x2 screen grid). */
    fun yardSlotCenter(seat: Int, tokenIdx: Int): Offset {
        val yc = yardCenter(seat)
        val gap = colW * 0.60f
        val dx = if (tokenIdx % 2 == 0) -gap else gap
        val dy = if (tokenIdx < 2) -gap else gap
        return Offset(yc.x + dx, yc.y + dy)
    }

    /** Canonical screen position for any token of seat `0..5` at `step` (`-1`, `0..76`, `77..81`, `82`). */
    fun tokenPosition(seat: Int, tokenIdx: Int, step: Int): Offset {
        val s = seat.mod(6)
        return when {
            step == LudoEngine.BASE_STEP -> yardSlotCenter(s, tokenIdx)
            step in 0..LudoEngine.SIX_OUTER_LAST_STEP -> {
                val g = LudoEngine.toGlobalOuterIndex(s, step, isSixPlayer = true) ?: (s * 13)
                outerTileCenter(g)
            }
            step in LudoEngine.SIX_HOME_LANE_START_STEP..LudoEngine.SIX_HOME_LANE_END_STEP -> {
                homeLaneCenter(s, step)
            }
            else -> {
                val hc = homeTriangleCenter(s)
                val r = colW * 0.24f
                val angle = tokenIdx * (PI / 2.0) + PI / 4.0
                Offset(hc.x + cos(angle).toFloat() * r, hc.y + sin(angle).toFloat() * r)
            }
        }
    }

    /** Polygon corners of the 60° yard sector for seat [seat]. */
    fun yardPolygon(seat: Int): List<Offset> {
        val s = seat.mod(6)
        val next = (s + 1) % 6
        val uA = armOutward(s)
        val cwA = armCw(s)
        val uB = armOutward(next)
        val cwB = armCw(next)
        val innerR = hexApothem + rowH * 1.15f
        val outerR = hexApothem + rowH * 5.75f
        val margin = armHalfWidth + colW * 0.24f
        val p0 = Offset(cx + uA.x * innerR + cwA.x * margin, cy + uA.y * innerR + cwA.y * margin)
        val p1 = Offset(cx + uA.x * outerR + cwA.x * margin, cy + uA.y * outerR + cwA.y * margin)
        val bisectorRad = armAngleRad(s) + PI / 6.0
        val pTip = Offset(
            x = cx + cos(bisectorRad).toFloat() * (maxRadius * 0.97f),
            y = cy + sin(bisectorRad).toFloat() * (maxRadius * 0.97f)
        )
        val p2 = Offset(cx + uB.x * outerR - cwB.x * margin, cy + uB.y * outerR - cwB.y * margin)
        val p3 = Offset(cx + uB.x * innerR - cwB.x * margin, cy + uB.y * innerR - cwB.y * margin)
        return listOf(p0, p1, pTip, p2, p3)
    }

    /** Central hexagon vertices (indexed `0..5` between arms). */
    fun centerHexVertices(): List<Offset> = List(6) { i ->
        val rad = armAngleRad(i) + PI / 6.0
        Offset(
            x = cx + cos(rad).toFloat() * hexVertexRadius,
            y = cy + sin(rad).toFloat() * hexVertexRadius
        )
    }
}

private fun snapshotSixTokensMap(game: LudoGameState): Map<Int, List<Int>> =
    (0..5).associateWith { seat -> game.tokensForSeat(seat).toList() }

/**
 * Full-width, 6-Arm Hexagonal Ludo Board for 5–6 Player Matches.
 *
 * Features:
 * - Per-device 60° board rotation so every player sees their own arm at Bottom (6 o'clock)
 *   and their Home Yard right beside it at Bottom-Left.
 * - Optional smooth pinch-to-zoom (`1.0f..1.8f`), pan, and double-tap reset with exact inverse
 *   transform hit-testing so token selection is 100% accurate at any rotation or zoom level.
 * - Vanishes all pieces for seats in [leftSeats] and draws an upright muted `"Left"` pill in their yard.
 */
@Composable
fun HexLudoBoardCanvas(
    game: LudoGameState,
    activeSeats: List<Int>,
    leftSeats: Set<Int> = emptySet(),
    mySeat: Int?,
    isMyMovePhase: Boolean,
    isInputLocked: Boolean = false,
    validTokenIndices: List<Int>,
    onTokenTapped: (Int) -> Unit,
    boardTheme: LudoBoardTheme = LudoBoardTheme.ROYAL_CLASSIC,
    roomKey: String = game.matchId,
    diceTumbleUntilElapsedMs: Long = 0L,
    optimisticMoveKey: String? = null,
    offlineAiSeats: Set<Int> = emptySet(),
    onMotionChanged: (Boolean) -> Unit = {},
    pauseIdleAnimations: Boolean = false,
    rules: LudoRulesConfig = LudoRulesConfig.CLASSIC,
    instantTapMove: Boolean = true,
    twoTapConfirm: Boolean = false,
    showColorblindShapes: Boolean = rules.colorblindShapes,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val latestView by rememberUpdatedState(view)
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val reducedMotion = LocalReducedMotion.current
    val anchorSeat = (mySeat ?: 0).mod(6)
    var previewTokenIdx by remember(game.seq, game.diceValue, mySeat, isMyMovePhase, twoTapConfirm) {
        mutableStateOf<Int?>(null)
    }
    var ambiguousTokens by remember(game.seq, game.diceValue, mySeat, isMyMovePhase) {
        mutableStateOf<List<LudoTapCandidate>>(emptyList())
    }

    LaunchedEffect(context) {
        GameSoundEngine.warmUp(context)
        GameHaptics.warmUp(context)
    }

    val pulseProgressState: State<Float> = if (pauseIdleAnimations || reducedMotion) {
        remember { mutableStateOf(0.5f) }
    } else {
        val transition = rememberInfiniteTransition(label = "hex_ludo_pulse")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 860, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "hex_pulse"
        )
    }

    // Pinch-to-zoom (1.0f..1.8f) + pan + double-tap reset
    var zoomScale by remember(roomKey) { mutableFloatStateOf(1f) }
    var panOffset by remember(roomKey) { mutableStateOf(Offset.Zero) }

    val serverTokens = remember(game.tokens) { snapshotSixTokensMap(game) }
    val tokenSignature = remember(serverTokens) {
        (0..5).joinToString("|") { s -> "$s:${serverTokens[s]?.joinToString(",")}" }
    }
    val canonicalSeq = maxOf(game.seq, game.actionSeq)
    val animScope = rememberCoroutineScope()

    var displayedTokens by remember(roomKey) { mutableStateOf(serverTokens) }
    var committedTarget by remember(roomKey) { mutableStateOf(serverTokens) }
    var lastAnimatedSeq by remember(roomKey) { mutableLongStateOf(game.lastAction.seq) }
    var seeded by remember(roomKey) { mutableStateOf(false) }
    var activeHop by remember(roomKey) { mutableStateOf<HexActiveHop?>(null) }
    val hopProgress = remember { Animatable(1f) }
    var hopJob by remember(roomKey) { mutableStateOf<Job?>(null) }

    val latestServerTokens by rememberUpdatedState(serverTokens)
    val latestGame by rememberUpdatedState(game)
    val latestOnTokenTapped by rememberUpdatedState(onTokenTapped)
    val latestDiceTumbleUntilMs by rememberUpdatedState(diceTumbleUntilElapsedMs)
    val latestOptimisticMoveKey by rememberUpdatedState(optimisticMoveKey)
    var lastLocallyAnimatedMoveKey by remember(roomKey) { mutableStateOf("") }

    LaunchedEffect(roomKey, canonicalSeq, tokenSignature) {
        val target = latestServerTokens
        val action = latestGame.lastAction
        if (!seeded) {
            seeded = true
            displayedTokens = target
            committedTarget = target
            lastAnimatedSeq = action.seq
            return@LaunchedEffect
        }
        val isRoomReset = action.seq < lastAnimatedSeq
        if (isRoomReset) {
            lastAnimatedSeq = 0L
        }
        val optKey = latestOptimisticMoveKey
        if (!optKey.isNullOrBlank() &&
            optKey == lastLocallyAnimatedMoveKey &&
            target == committedTarget
        ) {
            if (action.seq > lastAnimatedSeq) lastAnimatedSeq = action.seq
            return@LaunchedEffect
        }
        if (target == displayedTokens && target == committedTarget) {
            if (action.seq > lastAnimatedSeq) lastAnimatedSeq = action.seq
            return@LaunchedEffect
        }
        if (target == committedTarget && hopJob?.isActive == true) {
            if (action.seq > lastAnimatedSeq) lastAnimatedSeq = action.seq
            return@LaunchedEffect
        }
        if (!optKey.isNullOrBlank()) {
            lastLocallyAnimatedMoveKey = optKey
        }
        val previousHopJob = hopJob
        if (isRoomReset) {
            previousHopJob?.cancel()
            displayedTokens = committedTarget
            activeHop = null
        }
        val startTokens = if (!isRoomReset && previousHopJob?.isActive == true) {
            committedTarget
        } else {
            displayedTokens
        }
        committedTarget = target
        onMotionChanged(true)
        lateinit var launchedJob: Job
        launchedJob = animScope.launch {
            if (!isRoomReset && previousHopJob?.isActive == true) {
                previousHopJob.join()
                onMotionChanged(true)
            }
            try {
                val isMove = action.seq > lastAnimatedSeq &&
                    (action.type == LudoActionType.MOVE || action.type == LudoActionType.CAPTURE) &&
                    action.seat in 0..5 &&
                    action.tokenIdx in 0..3 &&
                    action.fromStep != action.toStep

                if (isMove && !reducedMotion) {
                    lastAnimatedSeq = action.seq
                    val waitDice = (latestDiceTumbleUntilMs - android.os.SystemClock.elapsedRealtime())
                        .coerceIn(0L, 620L)
                    if (waitDice > 0L) delay(waitDice)

                    val moveOrigin = if (mySeat != null && action.seat == mySeat) {
                        FeedbackOrigin.LOCAL
                    } else {
                        FeedbackOrigin.REMOTE
                    }
                    val isLocalMove = moveOrigin == FeedbackOrigin.LOCAL
                    var working = startTokens.toMutableMap()
                    val path = LudoEngine.computeStepPath(action.fromStep, action.toStep)
                    val isSeatOfflineAi = action.seat in offlineAiSeats
                    val unlockMs = if (isSeatOfflineAi) LUDO_AI_UNLOCK_HOP_MS else LUDO_UNLOCK_HOP_MS
                    val hopMs = if (isSeatOfflineAi) LUDO_AI_HOP_DURATION_MS else LUDO_HOP_DURATION_MS
                    val homeMs = if (isSeatOfflineAi) LUDO_AI_HOME_HOP_MS else LUDO_HOME_HOP_MS
                    val cadenceMs = if (isSeatOfflineAi) LUDO_AI_HOP_CADENCE_MS else LUDO_HOP_CADENCE_MS
                    val totalHops = (path.size - 1).coerceAtLeast(1)
                    for (i in 0 until totalHops) {
                        val sFrom = path[i]
                        val sTo = path.getOrElse(i + 1) { action.toStep }
                        val isFinalHop = i == totalHops - 1
                        val isUnlockHop = sFrom == LudoEngine.BASE_STEP && sTo == LudoEngine.START_STEP
                        val stepDurationMs = when {
                            isUnlockHop -> unlockMs
                            isFinalHop && sTo == LudoEngine.SIX_HOME_STEP -> homeMs
                            else -> hopMs
                        }
                        activeHop = HexActiveHop(action.seat, action.tokenIdx, sFrom, sTo)
                        hopProgress.snapTo(0f)
                        GameSoundEngine.playTokenHop(i, isRemote = !isLocalMove)
                        if (isLocalMove) GameHaptics.onTileHop(latestView)
                        hopProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = stepDurationMs, easing = FastOutSlowInEasing)
                        )
                        val seatList = working[action.seat]?.toMutableList()
                            ?: MutableList(LudoEngine.TOKENS_PER_SEAT) { LudoEngine.BASE_STEP }
                        seatList[action.tokenIdx] = sTo
                        working[action.seat] = seatList
                        displayedTokens = working.toMap()
                        if (!isFinalHop) {
                            delay(cadenceMs)
                        }
                    }
                    activeHop = null
                    when {
                        action.type == LudoActionType.CAPTURE -> {
                            GameSoundEngine.play(GameSoundEngine.GameSfxCue.TOKEN_CAPTURE, isRemote = !isLocalMove)
                            if (isLocalMove) GameHaptics.onMajorEvent(latestView)
                        }
                        action.toStep == LudoEngine.SIX_HOME_STEP -> {
                            GameSoundEngine.play(GameSoundEngine.GameSfxCue.TOKEN_HOME, isRemote = !isLocalMove)
                            if (isLocalMove) GameHaptics.onMajorEvent(latestView)
                        }
                        else -> if (isLocalMove) GameHaptics.onLineOrMove(latestView)
                    }
                } else {
                    if (action.seq > lastAnimatedSeq) lastAnimatedSeq = action.seq
                }
            } finally {
                if (coroutineContext.isActive) {
                    if (hopJob == launchedJob) {
                        onMotionChanged(false)
                    }
                    displayedTokens = target
                    activeHop = null
                }
            }
        }
        hopJob = launchedJob
    }

    val validSet = remember(validTokenIndices) { validTokenIndices.toSet() }
    val canSelectToken = isMyMovePhase && !isInputLocked && mySeat != null && validSet.isNotEmpty()
    val seatsToRender = remember(activeSeats, leftSeats) {
        val base = if (activeSeats.isEmpty()) listOf(0, 1, 2, 3, 4, 5) else activeSeats
        base.filter { it in 0..5 && it !in leftSeats }.sorted()
    }

    val latestSeatsToRender by rememberUpdatedState(seatsToRender)
    val latestCanSelect by rememberUpdatedState(canSelectToken)
    val latestMySeat by rememberUpdatedState(mySeat)
    val latestValidSet by rememberUpdatedState(validSet)
    val latestDisplayedTokens by rememberUpdatedState(displayedTokens)
    val latestDiceValue by rememberUpdatedState(game.diceValue)

    val outerShape = RoundedCornerShape(18.dp)

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(outerShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(boardTheme.frameOuterStart, boardTheme.frameOuterEnd)
                )
            )
            .border(1.5.dp, boardTheme.innerBezel.copy(alpha = 0.72f), outerShape)
            .padding(3.dp)
            .clip(RoundedCornerShape(15.dp))
            .clipToBounds()
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .testTag("hex_ludo_board_canvas")
                .semantics { contentDescription = "6-player hexagonal Ludo board" }
        ) {
            val boardWidthPx = with(density) { maxWidth.toPx() }
            val geometry = remember(boardWidthPx, anchorSeat) {
                HexLudoGeometry(boardWidthPx.coerceAtLeast(100f), anchorSeat)
            }
            val latestGeometry by rememberUpdatedState(geometry)

            val hasRolled = game.diceValue in 1..6
            val latestCanSelect by rememberUpdatedState(canSelectToken)
            val latestIsInputLocked by rememberUpdatedState(isInputLocked)
            val latestIsAnimating by rememberUpdatedState(activeHop != null)
            val latestTwoTapConfirm by rememberUpdatedState(twoTapConfirm)
            val latestPreviewTokenIdx by rememberUpdatedState(previewTokenIdx)
            val latestRules by rememberUpdatedState(rules)
            var lastEmptyTapElapsedMs by remember(roomKey) { mutableLongStateOf(0L) }

            // Unified pinch-to-zoom + pan + instant 1-tap + long-press preview (ZERO onDoubleTap 300ms delay!)
            val gestureModifier = Modifier
                .pointerInput(roomKey, boardWidthPx, anchorSeat, hasRolled, isMyMovePhase, validSet, twoTapConfirm) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                        val downPos = down.position
                        val slopPx = viewConfiguration.touchSlop
                        val longPressMs = viewConfiguration.longPressTimeoutMillis
                        val doubleTapWindowMs = viewConfiguration.doubleTapTimeoutMillis
                        var multiTouchOrPan = false
                        var released = false

                        val waitResult = withTimeoutOrNull(longPressMs) {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount >= 2) {
                                    multiTouchOrPan = true
                                    break
                                }
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                    ?: break
                                if (!change.pressed) {
                                    released = true
                                    change.consume()
                                    break
                                }
                                val distMoved = hypot(
                                    change.position.x - downPos.x,
                                    change.position.y - downPos.y
                                )
                                if (distMoved > slopPx) {
                                    multiTouchOrPan = true
                                    break
                                }
                            }
                            true
                        }

                        if (multiTouchOrPan) {
                            // Continue smooth pinch-to-zoom & pan until all fingers lift
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount >= 2 || zoomScale > 1.01f) {
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    if (zoomChange != 1f || (zoomScale > 1.01f && panChange != Offset.Zero)) {
                                        val newScale = (zoomScale * zoomChange).coerceIn(1f, 1.8f)
                                        val maxPan = (boardWidthPx * (newScale - 1f)) * 0.5f
                                        val nextPan = if (newScale <= 1.01f) {
                                            Offset.Zero
                                        } else {
                                            Offset(
                                                x = (panOffset.x + panChange.x).coerceIn(-maxPan, maxPan),
                                                y = (panOffset.y + panChange.y).coerceIn(-maxPan, maxPan)
                                            )
                                        }
                                        zoomScale = newScale
                                        panOffset = nextPan
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                            return@awaitEachGesture
                        }

                        val seat = latestMySeat
                        val valid = latestValidSet
                        val isSubmitting = latestIsInputLocked
                        val isAnim = latestIsAnimating
                        val geom = latestGeometry
                        val boardTap = Offset(
                            x = geom.cx + (downPos.x - geom.cx - panOffset.x) / zoomScale,
                            y = geom.cy + (downPos.y - geom.cy - panOffset.y) / zoomScale
                        )
                        val diceVal = latestDiceValue
                        val seatSteps = seat?.let { latestDisplayedTokens[it] }
                            ?: List(LudoEngine.TOKENS_PER_SEAT) { LudoEngine.BASE_STEP }
                        val candidates = if (seat != null) {
                            val placements = computeHexTokenPlacements(
                                geom = geom,
                                displayedTokens = latestDisplayedTokens,
                                seatsToRender = latestSeatsToRender,
                                mySeat = seat,
                                canSelectToken = latestCanSelect,
                                validSet = valid,
                                activeHop = null,
                                hopProgress = 1f,
                                pulse = 0f
                            )
                            placements
                                .filter { it.seat == seat }
                                .map { tok ->
                                    val dest = if (tok.step == LudoEngine.BASE_STEP) LudoEngine.START_STEP else tok.step + diceVal
                                    LudoTapCandidate(
                                        tokenId = tok.tokenIdx,
                                        screenX = tok.pos.x,
                                        screenY = tok.pos.y,
                                        pos = tok.step,
                                        isMovable = latestCanSelect && tok.tokenIdx in valid,
                                        destinationPos = dest
                                    )
                                }
                        } else {
                            emptyList()
                        }
                        val minHitRadiusPx = maxOf(geom.colW * 1.55f, with(density) { 28.dp.toPx() })
                        val resolution = if (seat == null || !isMyMovePhase) {
                            LudoTapResolution.Ignored(if (seat == null) "no_seat" else "not_move_phase")
                        } else {
                            LudoEngine.resolveLudoTokenTap(
                                tapX = boardTap.x,
                                tapY = boardTap.y,
                                candidates = candidates,
                                cellSizePx = geom.colW,
                                minTapRadiusPx = minHitRadiusPx,
                                isSubmittingMove = isSubmitting
                            )
                        }

                        if (waitResult == null && !released) {
                            // Long-press: glowing destination preview without committing!
                            when (resolution) {
                                is LudoTapResolution.Move -> {
                                    GameHaptics.onLineOrMove(latestView)
                                    ambiguousTokens = emptyList()
                                    previewTokenIdx = resolution.tokenId
                                }
                                is LudoTapResolution.Ambiguous -> {
                                    GameHaptics.onLineOrMove(latestView)
                                    previewTokenIdx = null
                                    ambiguousTokens = resolution.matchingTokens
                                }
                                is LudoTapResolution.Ignored -> Unit
                            }
                            if (BuildConfig.DEBUG) {
                                Log.d(
                                    "MorganLudoAudit",
                                    "hexLongPress tap=(${downPos.x.roundToInt()},${downPos.y.roundToInt()}) resolution=$resolution movableCount=${valid.size} isAnimating=$isAnim isSubmitting=$isSubmitting dispatched=false"
                                )
                            }
                            do {
                                val ev = awaitPointerEvent(PointerEventPass.Main)
                                ev.changes.forEach { it.consume() }
                            } while (ev.changes.any { it.pressed })
                            return@awaitEachGesture
                        }

                        var dispatched = false
                        var matchedId: Int? = null
                        var matchedDist = -1f
                        var ignoreReason = ""
                        when (resolution) {
                            is LudoTapResolution.Move -> {
                                matchedId = resolution.tokenId
                                matchedDist = resolution.distancePx
                                lastEmptyTapElapsedMs = 0L
                                if (latestTwoTapConfirm && latestPreviewTokenIdx != resolution.tokenId) {
                                    GameHaptics.onLineOrMove(latestView)
                                    ambiguousTokens = emptyList()
                                    previewTokenIdx = resolution.tokenId
                                    ignoreReason = "two_tap_preview"
                                } else {
                                    previewTokenIdx = null
                                    ambiguousTokens = emptyList()
                                    GameHaptics.onLineOrMove(latestView)
                                    latestOnTokenTapped(resolution.tokenId)
                                    dispatched = true
                                }
                            }
                            is LudoTapResolution.Ambiguous -> {
                                lastEmptyTapElapsedMs = 0L
                                previewTokenIdx = null
                                ambiguousTokens = resolution.matchingTokens
                                GameHaptics.onLineOrMove(latestView)
                                ignoreReason = "ambiguous_distinct_outcomes(${resolution.matchingTokens.size})"
                            }
                            is LudoTapResolution.Ignored -> {
                                ignoreReason = resolution.reason
                                if (previewTokenIdx != null || ambiguousTokens.isNotEmpty()) {
                                    previewTokenIdx = null
                                    ambiguousTokens = emptyList()
                                }
                                var handledYard = false
                                if (!isSubmitting && seat != null && isMyMovePhase && valid.isNotEmpty() && resolution.reason == "out_of_radius") {
                                    val ownYard = geom.yardCenter(seat)
                                    if (hypot(boardTap.x - ownYard.x, boardTap.y - ownYard.y) <= maxOf(geom.colW * 2.35f, minHitRadiusPx)) {
                                        handledYard = true
                                        if (LudoEngine.isExitRoll(diceVal, latestRules.exitOnOneOrSix)) {
                                            val firstBase = valid.firstOrNull { idx ->
                                                seatSteps.getOrElse(idx) { LudoEngine.BASE_STEP } == LudoEngine.BASE_STEP
                                            }
                                            if (firstBase != null) {
                                                matchedId = firstBase
                                                GameHaptics.onLineOrMove(latestView)
                                                latestOnTokenTapped(firstBase)
                                                dispatched = true
                                                ignoreReason = ""
                                            }
                                        } else {
                                            FeedbackManager.playInvalidAction()
                                            ignoreReason = "yard_needs_exit_roll"
                                        }
                                    }
                                }
                                // Manual double-tap zoom reset on empty space (ZERO delay on legal token taps!)
                                if (!handledYard) {
                                    val nowMs = SystemClock.elapsedRealtime()
                                    if (nowMs - lastEmptyTapElapsedMs <= doubleTapWindowMs) {
                                        lastEmptyTapElapsedMs = 0L
                                        if (zoomScale > 1.05f) {
                                            zoomScale = 1f
                                            panOffset = Offset.Zero
                                        } else {
                                            zoomScale = 1.45f
                                            panOffset = Offset.Zero
                                        }
                                    } else {
                                        lastEmptyTapElapsedMs = nowMs
                                    }
                                }
                            }
                        }
                        if (BuildConfig.DEBUG) {
                            Log.d(
                                "MorganLudoAudit",
                                "hexTap=(${downPos.x.roundToInt()},${downPos.y.roundToInt()}) matchedTokenId=$matchedId distancePx=${matchedDist.roundToInt()} movableCount=${valid.size} isAnimating=$isAnim isSubmitting=$isSubmitting dispatched=$dispatched" +
                                    if (!dispatched && ignoreReason.isNotEmpty()) " reason=$ignoreReason" else ""
                            )
                        }
                    }
                }

            val boardSizeInt = boardWidthPx.roundToInt().coerceAtLeast(0)
            val cachedHexBoardBitmap = remember(
                boardSizeInt,
                boardTheme,
                anchorSeat,
                leftSeats,
                showColorblindShapes,
                density,
                layoutDirection
            ) {
                if (boardSizeInt >= 60) {
                    renderStaticHexBoardBitmap(
                        sizePx = boardSizeInt,
                        geom = geometry,
                        boardTheme = boardTheme,
                        leftSeats = leftSeats,
                        density = density,
                        layoutDirection = layoutDirection
                    )
                } else {
                    null
                }
            }

            // Static cached hexagonal board layer — zero redraws during token hops or pulses
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoomScale
                        scaleY = zoomScale
                        translationX = panOffset.x
                        translationY = panOffset.y
                    }
            ) {
                val bmp = cachedHexBoardBitmap
                if (bmp != null) {
                    drawImage(
                        image = bmp,
                        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                    )
                } else {
                    drawHexBoardBackground(
                        geom = geometry,
                        boardTheme = boardTheme,
                        leftSeats = leftSeats
                    )
                }
            }

            val hexDrawScratch = remember { HexDrawScratch() }

            // Dynamic tokens + long-press preview arc layer — reads pulseProgressState & hopProgress strictly in DrawScope
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .then(gestureModifier)
                    .graphicsLayer {
                        scaleX = zoomScale
                        scaleY = zoomScale
                        translationX = panOffset.x
                        translationY = panOffset.y
                    }
            ) {
                val pulseNow = pulseProgressState.value
                // Sudden Heat Hot Tile golden ring for 5-6P hex arena
                val hotIdx = game.hotTileGlobalIdx
                if (rules.ruleset == ArenaRuleset.DYNAMIC_ARENA &&
                    rules.hotTilesEnabled &&
                    hotIdx in 0 until LudoEngine.SIX_OUTER_LOOP_SIZE &&
                    game.phase != LudoGamePhase.FINISHED
                ) {
                    val hotCenter = geometry.outerTileCenter(hotIdx)
                    val hotR = geometry.colW * (0.50f + 0.08f * pulseNow)
                    drawCircle(
                        color = Color(0xFFF59E0B).copy(alpha = 0.20f + 0.16f * pulseNow),
                        radius = hotR,
                        center = hotCenter
                    )
                    drawCircle(
                        color = Color(0xFFFFD54F).copy(alpha = 0.80f + 0.20f * pulseNow),
                        radius = hotR,
                        center = hotCenter,
                        style = Stroke(width = (geometry.colW * 0.10f).coerceAtLeast(2.2f))
                    )
                }
                drawHexValidLandingGuides(
                    geom = geometry,
                    game = game,
                    mySeat = mySeat,
                    canSelectToken = canSelectToken,
                    validSet = validSet,
                    previewTokenIdx = previewTokenIdx,
                    pulse = pulseNow,
                    boardTheme = boardTheme,
                    scratch = hexDrawScratch,
                    rules = rules,
                    leftSeats = leftSeats
                )
                drawHexTokens(
                    geom = geometry,
                    displayedTokens = displayedTokens,
                    seatsToRender = seatsToRender,
                    mySeat = mySeat,
                    canSelectToken = canSelectToken,
                    validSet = validSet,
                    activeHop = activeHop,
                    hopProgress = hopProgress.value,
                    pulse = pulseNow,
                    boardTheme = boardTheme,
                    scratch = hexDrawScratch,
                    showColorblindShapes = showColorblindShapes
                )
            }

            // Long-press / two-tap floating destination pill badge on 6P board
            val pIdx = previewTokenIdx
            if (pIdx != null && canSelectToken && mySeat != null && pIdx in validSet && game.diceValue in 1..6) {
                val seatSteps = displayedTokens[mySeat] ?: game.tokensForSeat(mySeat)
                val pFrom = seatSteps.getOrElse(pIdx) { LudoEngine.BASE_STEP }
                val pTarget = if (pFrom == LudoEngine.BASE_STEP) LudoEngine.START_STEP else pFrom + game.diceValue
                val boardPt = geometry.tokenPosition(mySeat, pIdx, pTarget)
                val screenX = geometry.cx + (boardPt.x - geometry.cx) * zoomScale + panOffset.x
                val screenY = geometry.cy + (boardPt.y - geometry.cy) * zoomScale + panOffset.y
                val pCapture = LudoEngine.findCapturableOpponent(
                    tokens = game.tokens,
                    movingSeat = mySeat,
                    targetStep = pTarget,
                    isSixPlayer = true,
                    excludedSeats = leftSeats,
                    rules = rules
                ) != null
                val pHome = pTarget == LudoEngine.SIX_HOME_STEP
                val pGlobal = LudoEngine.toGlobalOuterIndex(mySeat, pTarget, isSixPlayer = true)
                val pSafe = pGlobal != null && pGlobal in LudoEngine.SIX_SAFE_GLOBAL_INDICES
                val pHunted = !pHome && !pSafe && pTarget in LudoEngine.START_STEP..LudoEngine.SIX_OUTER_LAST_STEP &&
                    LudoEngine.isTokenInDanger(game.tokens, mySeat, pTarget, isSixPlayer = true, excludedSeats = leftSeats)
                val (badgeText, badgeBg) = when {
                    pCapture -> "CUT!" to Color(0xFFD71921)
                    pHome -> "HOME!" to Color(0xFFB45309)
                    pSafe -> "SAFE ★" to Color(0xFF0F766E)
                    pHunted -> "HUNTED" to Color(0xFFC2410C)
                    else -> "MOVE" to Color(0xFF18181D)
                }
                val pillHalfW = with(density) { 36.dp.toPx() }
                val pillLift = with(density) { 28.dp.toPx() }
                val dotConfirm = remember { MutableInteractionSource() }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeBg,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.85f)),
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (screenX - pillHalfW).roundToInt().coerceIn(4, (boardWidthPx - pillHalfW * 2f - 4f).roundToInt().coerceAtLeast(4)),
                                (screenY - pillLift).roundToInt().coerceIn(4, (boardWidthPx - 48f).roundToInt().coerceAtLeast(4))
                            )
                        }
                        .zIndex(65f)
                        .clickable(interactionSource = dotConfirm, indication = null) {
                            GameHaptics.onLineOrMove(latestView)
                            previewTokenIdx = null
                            ambiguousTokens = emptyList()
                            latestOnTokenTapped(pIdx)
                        }
                ) {
                    Text(
                        text = badgeText,
                        style = androidx.compose.material3.MaterialTheme.typography.labelSmall.copy(
                            fontFamily = com.example.ui.theme.GeistMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Compact floating micro-picker ONLY when 2+ distinct-outcome movable tokens overlap awkwardly
            if (ambiguousTokens.size > 1 && canSelectToken && mySeat != null) {
                val avgX = ambiguousTokens.map { geometry.cx + (it.screenX - geometry.cx) * zoomScale + panOffset.x }.average().toFloat()
                val avgY = ambiguousTokens.map { geometry.cy + (it.screenY - geometry.cy) * zoomScale + panOffset.y }.average().toFloat()
                val pickerHalfW = with(density) { 54.dp.toPx() }
                val pickerLift = with(density) { 38.dp.toPx() }
                val seatColor = boardTheme.seatPalette(mySeat).primary
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xEE18181D),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.72f)),
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (avgX - pickerHalfW).roundToInt().coerceIn(4, (boardWidthPx - pickerHalfW * 2f - 4f).roundToInt().coerceAtLeast(4)),
                                (avgY - pickerLift).roundToInt().coerceIn(4, (boardWidthPx - 56f).roundToInt().coerceAtLeast(4))
                            )
                        }
                        .zIndex(70f)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        ambiguousTokens.forEach { candidate ->
                            val label = when {
                                candidate.destinationPos == LudoEngine.SIX_HOME_STEP -> "H"
                                candidate.pos == LudoEngine.BASE_STEP -> "OUT"
                                else -> "#${candidate.tokenId + 1}"
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(seatColor)
                                    .border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                                    .clickable {
                                        GameHaptics.onLineOrMove(latestView)
                                        ambiguousTokens = emptyList()
                                        previewTokenIdx = null
                                        latestOnTokenTapped(candidate.tokenId)
                                    }
                            ) {
                                Text(
                                    text = label,
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun renderStaticHexBoardBitmap(
    sizePx: Int,
    geom: HexLudoGeometry,
    boardTheme: LudoBoardTheme,
    leftSeats: Set<Int>,
    density: Density,
    layoutDirection: LayoutDirection
): ImageBitmap {
    val bitmap = ImageBitmap(sizePx, sizePx)
    val composeCanvas = ComposeCanvas(bitmap)
    val drawScope = CanvasDrawScope()
    drawScope.draw(
        density = density,
        layoutDirection = layoutDirection,
        canvas = composeCanvas,
        size = Size(sizePx.toFloat(), sizePx.toFloat())
    ) {
        drawHexBoardBackground(
            geom = geom,
            boardTheme = boardTheme,
            leftSeats = leftSeats
        )
    }
    return bitmap
}

private fun DrawScope.drawQuad(
    quad: HexTileQuad,
    fill: Color,
    stroke: Color,
    strokeWidth: Float
) {
    val path = Path().apply {
        moveTo(quad.p0.x, quad.p0.y)
        lineTo(quad.p1.x, quad.p1.y)
        lineTo(quad.p2.x, quad.p2.y)
        lineTo(quad.p3.x, quad.p3.y)
        close()
    }
    drawPath(path, fill)
    drawPath(path, stroke, style = Stroke(width = strokeWidth, join = StrokeJoin.Round))
}

private fun DrawScope.drawHexBoardBackground(
    geom: HexLudoGeometry,
    boardTheme: LudoBoardTheme,
    leftSeats: Set<Int>
) {
    // Rich radial backdrop behind hexagon
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(boardTheme.frameOuterStart, boardTheme.frameOuterEnd),
            center = geom.center,
            radius = geom.boardSize * 0.65f
        )
    )

    val seamW = (geom.colW * 0.055f).coerceIn(1.1f, 2.4f)
    val tileFill = boardTheme.tileFill
    val tileBorder = boardTheme.gridStroke.copy(alpha = 0.72f)

    // 1. 6 Colored Home Yards in the 60° wedges between arms
    for (seat in 0..5) {
        val pal = boardTheme.seatPalette(seat)
        val isLeft = seat in leftSeats
        val pts = geom.yardPolygon(seat)
        val yardPath = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
            close()
        }
        val yc = geom.yardCenter(seat)
        drawPath(
            path = yardPath,
            brush = Brush.radialGradient(
                colors = if (isLeft) {
                    listOf(Color(0xFF334155).copy(alpha = 0.75f), Color(0xFF1E293B).copy(alpha = 0.88f))
                } else {
                    listOf(pal.primary.copy(alpha = 0.92f), pal.dark.copy(alpha = 0.96f))
                },
                center = yc,
                radius = geom.colW * 2.4f
            )
        )
        drawPath(
            path = yardPath,
            color = if (isLeft) Color(0xFF64748B).copy(alpha = 0.55f) else pal.highlight.copy(alpha = 0.7f),
            style = Stroke(width = seamW * 1.2f, join = StrokeJoin.Round)
        )

        // Inner cream/dark nest card
        val nestR = geom.colW * 1.32f
        drawCircle(
            color = if (isLeft) Color(0xCC0F172A) else boardTheme.tileFill.copy(alpha = 0.94f),
            radius = nestR,
            center = yc
        )
        drawCircle(
            color = if (isLeft) Color(0x8894A3B8) else pal.primary.copy(alpha = 0.65f),
            radius = nestR,
            center = yc,
            style = Stroke(width = seamW * 1.1f)
        )

        if (isLeft) {
            // Upright muted "Left" pill/stamp centered inside the removed player's yard
            drawUprightLeftStamp(center = yc, pillWidth = geom.colW * 1.95f, pillHeight = geom.colW * 0.86f)
        } else {
            // 4 circular base token nests
            for (idx in 0..3) {
                val slot = geom.yardSlotCenter(seat, idx)
                drawCircle(
                    color = pal.primary.copy(alpha = 0.22f),
                    radius = geom.colW * 0.38f,
                    center = slot
                )
                drawCircle(
                    color = pal.primary.copy(alpha = 0.72f),
                    radius = geom.colW * 0.38f,
                    center = slot,
                    style = Stroke(width = seamW * 0.95f)
                )
            }
        }
    }

    // 2. 78 Uniform Rectangular Outer Perimeter Tiles (13 per arm, zero corner wedges)
    for (g in 0 until LudoEngine.SIX_OUTER_LOOP_SIZE) {
        val quad = geom.outerTileQuad(g)
        val startSeat = LudoEngine.SIX_SEAT_START_OFFSETS.indexOf(g)
        val isStar = g in LudoEngine.SIX_STAR_GLOBAL_INDICES
        val fillColor = when {
            startSeat in 0..5 -> boardTheme.seatPalette(startSeat).primary.copy(alpha = 0.88f)
            isStar -> boardTheme.starTileFill
            else -> tileFill
        }
        drawQuad(quad, fillColor, tileBorder, seamW)

        if (isStar) {
            drawHexSafeStar(quad.center, geom.colW * 0.33f, boardTheme.starTint)
        } else if (startSeat in 0..5) {
            drawHexSafeStar(quad.center, geom.colW * 0.28f, Color.White.copy(alpha = 0.92f))
        }
    }

    // 3. 6 Colored 5-Tile Home-Stretch Lanes (col = 0, row = 4..0)
    for (seat in 0..5) {
        val pal = boardTheme.seatPalette(seat)
        for (row in 0..4) {
            val quad = geom.armCellQuad(seat, col = 0, row = row)
            drawQuad(
                quad = quad,
                fill = pal.primary.copy(alpha = if (seat in leftSeats) 0.32f else 0.84f),
                stroke = tileBorder,
                strokeWidth = seamW
            )
        }
    }

    // 4. Central 6-Slice Home Hexagon
    val hexVerts = geom.centerHexVertices()
    for (seat in 0..5) {
        val v0 = hexVerts[(seat + 5) % 6]
        val v1 = hexVerts[seat]
        val pal = boardTheme.seatPalette(seat)
        val triPath = Path().apply {
            moveTo(geom.cx, geom.cy)
            lineTo(v0.x, v0.y)
            lineTo(v1.x, v1.y)
            close()
        }
        drawPath(
            path = triPath,
            color = pal.primary.copy(alpha = if (seat in leftSeats) 0.34f else 0.92f)
        )
        drawPath(
            path = triPath,
            color = boardTheme.accentGold.copy(alpha = 0.82f),
            style = Stroke(width = seamW * 1.1f, join = StrokeJoin.Round)
        )
    }
    // Center golden emblem dot
    drawCircle(
        color = boardTheme.accentGold,
        radius = geom.colW * 0.42f,
        center = geom.center
    )
    drawCircle(
        color = Color(0xFF1A1610),
        radius = geom.colW * 0.42f,
        center = geom.center,
        style = Stroke(width = seamW)
    )
    drawHexSafeStar(geom.center, geom.colW * 0.28f, Color(0xFFFFF8DC))
}

private val LEFT_STAMP_TYPEFACE: Typeface by lazy {
    Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
}

private val LEFT_STAMP_TEXT_PAINT: Paint by lazy {
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color(0xFFCBD5E1).toArgb()
        textAlign = Paint.Align.CENTER
        typeface = LEFT_STAMP_TYPEFACE
    }
}

private val LEFT_STAMP_BG_COLOR = Color(0xE61E293B)
private val LEFT_STAMP_BORDER_COLOR = Color(0xFF94A3B8).copy(alpha = 0.72f)
private val HEX_SAFE_STAR_PATH = Path()

internal fun DrawScope.drawUprightLeftStamp(
    center: Offset,
    pillWidth: Float,
    pillHeight: Float
) {
    val left = center.x - pillWidth * 0.5f
    val top = center.y - pillHeight * 0.5f
    val corner = androidx.compose.ui.geometry.CornerRadius(pillHeight * 0.5f, pillHeight * 0.5f)
    drawRoundRect(
        color = LEFT_STAMP_BG_COLOR,
        topLeft = Offset(left, top),
        size = Size(pillWidth, pillHeight),
        cornerRadius = corner
    )
    drawRoundRect(
        color = LEFT_STAMP_BORDER_COLOR,
        topLeft = Offset(left, top),
        size = Size(pillWidth, pillHeight),
        cornerRadius = corner,
        style = Stroke(width = (pillHeight * 0.08f).coerceIn(1.5f, 3.2f))
    )
    synchronized(LEFT_STAMP_TEXT_PAINT) {
        LEFT_STAMP_TEXT_PAINT.textSize = (pillHeight * 0.52f).coerceIn(14f, 44f)
        val fm = LEFT_STAMP_TEXT_PAINT.fontMetrics
        val baseline = center.y - (fm.ascent + fm.descent) * 0.5f
        drawContext.canvas.nativeCanvas.drawText("Left", center.x, baseline, LEFT_STAMP_TEXT_PAINT)
    }
}

private fun DrawScope.drawHexSafeStar(center: Offset, outerR: Float, color: Color) {
    val innerR = outerR * 0.44f
    HEX_SAFE_STAR_PATH.reset()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) outerR else innerR
        val angle = (-90.0 + i * 36.0) * PI / 180.0
        val x = center.x + cos(angle).toFloat() * r
        val y = center.y + sin(angle).toFloat() * r
        if (i == 0) HEX_SAFE_STAR_PATH.moveTo(x, y) else HEX_SAFE_STAR_PATH.lineTo(x, y)
    }
    HEX_SAFE_STAR_PATH.close()
    drawPath(HEX_SAFE_STAR_PATH, color)
}

private class HexDrawScratch {
    val previewArcPath = Path()
    private var cachedGuideStrokeW = -1f
    private var cachedGuideStroke = Stroke(width = 2f)
    private var cachedPreviewArcStrokeW = -1f
    private var cachedPreviewArcStroke = Stroke(
        width = 3f,
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f)
    )
    private var cachedWhiteHaloStrokeW = -1f
    private var cachedWhiteHaloStroke = Stroke(width = 2f)
    private var cachedGoldHaloStrokeW = -1f
    private var cachedGoldHaloStroke = Stroke(width = 2f)

    fun guideStroke(width: Float): Stroke {
        if (cachedGuideStrokeW != width) {
            cachedGuideStrokeW = width
            cachedGuideStroke = Stroke(width = width)
        }
        return cachedGuideStroke
    }

    fun previewArcStroke(width: Float): Stroke {
        if (cachedPreviewArcStrokeW != width) {
            cachedPreviewArcStrokeW = width
            cachedPreviewArcStroke = Stroke(
                width = width,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(width * 2.4f, width * 1.6f), 0f)
            )
        }
        return cachedPreviewArcStroke
    }

    fun whiteHaloStroke(width: Float): Stroke {
        if (cachedWhiteHaloStrokeW != width) {
            cachedWhiteHaloStrokeW = width
            cachedWhiteHaloStroke = Stroke(width = width)
        }
        return cachedWhiteHaloStroke
    }

    fun goldHaloStroke(width: Float): Stroke {
        if (cachedGoldHaloStrokeW != width) {
            cachedGoldHaloStrokeW = width
            cachedGoldHaloStroke = Stroke(width = width)
        }
        return cachedGoldHaloStroke
    }
}

/**
 * Supersampled sculpted porcelain-disc token cache keyed by `(boardTheme, seat)` so Hex Ludo
 * renders rich chamfered ceramic pawns with contact shadow, bevel collar, jewel dome, and
 * crisp specular cap at zero per-frame Brush/Stroke allocation cost.
 */
private object HexPorcelainTokenSpriteCache {
    private data class Key(val theme: LudoBoardTheme, val seat: Int)

    private val cache = ConcurrentHashMap<Key, ImageBitmap>()

    fun getSprite(theme: LudoBoardTheme, seat: Int): ImageBitmap {
        val safeSeat = seat.mod(6)
        return cache.getOrPut(Key(theme, safeSeat)) {
            if (cache.size > 24) {
                cache.clear()
            }
            renderPorcelainDisc(theme.seatPalette(safeSeat))
        }
    }

    private fun renderPorcelainDisc(pal: LudoSeatPalette): ImageBitmap {
        val px = 128
        val bitmap = ImageBitmap(px, px, ImageBitmapConfig.Argb8888)
        val canvas = ComposeCanvas(bitmap)
        val drawScope = CanvasDrawScope()
        drawScope.draw(
            density = Density(1f, 1f),
            layoutDirection = LayoutDirection.Ltr,
            canvas = canvas,
            size = Size(px.toFloat(), px.toFloat())
        ) {
            val c = Offset(px * 0.5f, px * 0.5f)
            val discR = px * 0.44f

            // 1. Subtle baked ambient contact rim
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x52000000), Color(0x1E000000), Color.Transparent),
                    center = Offset(c.x, c.y + px * 0.045f),
                    radius = px * 0.49f
                ),
                radius = px * 0.49f,
                center = Offset(c.x, c.y + px * 0.045f)
            )

            // 2. Sculpted dark underside base flange for tactile thickness
            drawCircle(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF4B5563), Color(0xFF1A1D24)),
                    startY = c.y - discR * 0.85f,
                    endY = c.y + discR * 1.15f
                ),
                radius = discR,
                center = Offset(c.x, c.y + px * 0.035f)
            )

            // 3. Chamfered porcelain-ivory base collar
            drawCircle(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFFFFFFF), Color(0xFFF3EFE6), Color(0xFFCFC8BC)),
                    startY = c.y - discR,
                    endY = c.y + discR
                ),
                radius = discR,
                center = c
            )
            drawCircle(
                color = Color(0x66000000),
                radius = discR,
                center = c,
                style = Stroke(width = 2.6f)
            )

            // 4. Recessed seat groove around jewel center
            drawCircle(
                color = pal.dark.copy(alpha = 0.88f),
                radius = discR * 0.81f,
                center = c
            )

            // 5. Radial-shaded enamel dome cap
            val domeCenter = Offset(c.x, c.y - discR * 0.03f)
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.00f to lerp(pal.highlight, Color.White, 0.42f),
                        0.28f to pal.highlight,
                        0.66f to pal.primary,
                        1.00f to pal.dark
                    ),
                    center = Offset(domeCenter.x - discR * 0.25f, domeCenter.y - discR * 0.26f),
                    radius = discR * 1.12f
                ),
                radius = discR * 0.74f,
                center = domeCenter
            )

            // 6. Fine inner chamfered porcelain ring
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.66f), pal.dark.copy(alpha = 0.46f)),
                    start = Offset(domeCenter.x - discR * 0.48f, domeCenter.y - discR * 0.48f),
                    end = Offset(domeCenter.x + discR * 0.48f, domeCenter.y + discR * 0.48f)
                ),
                radius = discR * 0.50f,
                center = domeCenter,
                style = Stroke(width = 3.2f)
            )

            // 7. Glossy curved specular crescent + pinpoint cap glint
            drawArc(
                color = Color.White.copy(alpha = 0.82f),
                startAngle = 204f,
                sweepAngle = 72f,
                useCenter = false,
                topLeft = Offset(domeCenter.x - discR * 0.50f, domeCenter.y - discR * 0.50f),
                size = Size(discR * 1.00f, discR * 1.00f),
                style = Stroke(width = 4.6f, cap = StrokeCap.Round)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.72f),
                radius = discR * 0.12f,
                center = Offset(domeCenter.x - discR * 0.22f, domeCenter.y - discR * 0.25f)
            )
        }
        return bitmap
    }
}

private fun DrawScope.drawHexValidLandingGuides(
    geom: HexLudoGeometry,
    game: LudoGameState,
    mySeat: Int?,
    canSelectToken: Boolean,
    validSet: Set<Int>,
    previewTokenIdx: Int? = null,
    pulse: Float,
    boardTheme: LudoBoardTheme,
    scratch: HexDrawScratch,
    rules: LudoRulesConfig = LudoRulesConfig.DYNAMIC_ARENA,
    leftSeats: Set<Int> = emptySet()
) {
    if (!canSelectToken || mySeat == null || game.diceValue !in 1..6) return
    val seatPal = boardTheme.seatPalette(mySeat)
    val seatTokens = game.tokensForSeat(mySeat)
    val hintsByToken = LudoEngine.computeCutAndDangerHints(
        game = game,
        seat = mySeat,
        dice = game.diceValue,
        isSixPlayer = true,
        rules = rules,
        excludedSeats = leftSeats
    ).associateBy { it.tokenIdx }
    val drawnTargets = HashSet<Int>()
    val arcStroke = scratch.previewArcStroke((geom.colW * 0.12f).coerceAtLeast(2.2f))
    val guideStroke = scratch.guideStroke((geom.colW * 0.08f).coerceAtLeast(2f))
    for (idx in validSet) {
        val isPreview = previewTokenIdx == idx
        val hint = hintsByToken[idx]
        val from = hint?.fromStep ?: seatTokens.getOrElse(idx) { LudoEngine.BASE_STEP }
        val to = hint?.toStep ?: if (from == LudoEngine.BASE_STEP) LudoEngine.START_STEP else from + game.diceValue
        val startPos = geom.tokenPosition(mySeat, idx, from)
        val targetPos = geom.tokenPosition(mySeat, idx, to)
        if (isPreview) {
            val midX = (startPos.x + targetPos.x) * 0.5f
            val midY = (startPos.y + targetPos.y) * 0.5f - geom.colW * 1.15f
            scratch.previewArcPath.reset()
            scratch.previewArcPath.moveTo(startPos.x, startPos.y)
            scratch.previewArcPath.quadraticTo(midX, midY, targetPos.x, targetPos.y)
            drawPath(
                path = scratch.previewArcPath,
                color = seatPal.highlight.copy(alpha = 0.88f),
                style = arcStroke
            )
        }
        if (!drawnTargets.add(to) && !isPreview) continue
        val r = geom.colW * (if (isPreview) 0.50f + 0.09f * pulse else 0.42f + 0.08f * pulse)
        val isCut = hint?.isCapture == true
        val isBounty = hint?.isBounty == true
        val isHot = hint?.isHotTile == true
        val isHome = hint?.isHome == true
        val isSafe = hint?.isSafe == true
        val isHunted = hint?.isHunted == true
        val fillCol = when {
            isCut -> Color(0xFFD71921)
            isHot || isHome -> Color(0xFFF59E0B)
            isSafe -> Color(0xFFFFD166)
            isPreview -> Color(0xFFD71921)
            else -> seatPal.primary
        }
        val ringCol = when {
            isCut -> Color(0xFFD71921)
            isHot || isHome || isSafe -> Color(0xFFFFE57F)
            isPreview -> Color.White
            else -> Color(0xFFFFE57F).copy(alpha = 0.85f)
        }
        drawCircle(
            color = fillCol.copy(alpha = if (isPreview || isCut) 0.34f else 0.22f + 0.14f * pulse),
            radius = r,
            center = targetPos
        )
        drawCircle(
            color = ringCol,
            radius = r,
            center = targetPos,
            style = guideStroke
        )
        if (isCut) {
            val tickIn = r * 0.72f
            val tickOut = r * 1.24f
            for (k in 0 until 4) {
                val rad = k * PI / 2.0
                val cx = cos(rad).toFloat()
                val sy = sin(rad).toFloat()
                drawLine(
                    color = Color(0xFFD71921),
                    start = Offset(targetPos.x + cx * tickIn, targetPos.y + sy * tickIn),
                    end = Offset(targetPos.x + cx * tickOut, targetPos.y + sy * tickOut),
                    strokeWidth = (geom.colW * 0.08f).coerceAtLeast(2f),
                    cap = StrokeCap.Round
                )
            }
            if (isBounty) {
                drawCircle(
                    color = Color(0xFFFFD166),
                    radius = r * 1.18f,
                    center = targetPos,
                    style = guideStroke
                )
            }
        }
        if (isHunted && !isHome && !isSafe) {
            drawCircle(
                color = Color(0xFFF59E0B),
                radius = geom.colW * 0.12f,
                center = Offset(targetPos.x + geom.colW * 0.30f, targetPos.y - geom.colW * 0.30f)
            )
        }
    }
}

private data class PlacedHexToken(
    val seat: Int,
    val tokenIdx: Int,
    val step: Int,
    val pos: Offset,
    val scale: Float,
    val liftPx: Float,
    val isSelectable: Boolean
)

/**
 * Computes exact screen positions & fan-out offsets for all tokens on the 6-player board.
 * Used identically by BOTH rendering and tap hit-testing so multi-token tiles tap cleanly.
 */
private fun computeHexTokenPlacements(
    geom: HexLudoGeometry,
    displayedTokens: Map<Int, List<Int>>,
    seatsToRender: List<Int>,
    mySeat: Int?,
    canSelectToken: Boolean,
    validSet: Set<Int>,
    activeHop: HexActiveHop?,
    hopProgress: Float,
    pulse: Float
): List<PlacedHexToken> {
    val byTileKey = linkedMapOf<String, MutableList<Pair<Int, Int>>>()
    for (seat in seatsToRender) {
        val list = displayedTokens[seat] ?: continue
        for (idx in 0 until LudoEngine.TOKENS_PER_SEAT) {
            if (activeHop != null && activeHop.seat == seat && activeHop.tokenIdx == idx) continue
            val step = list.getOrElse(idx) { LudoEngine.BASE_STEP }
            val key = when {
                step == LudoEngine.BASE_STEP -> "base_${seat}_$idx"
                step in 0..LudoEngine.SIX_OUTER_LAST_STEP -> {
                    val g = LudoEngine.toGlobalOuterIndex(seat, step, isSixPlayer = true) ?: (seat * 13)
                    "outer_$g"
                }
                step in LudoEngine.SIX_HOME_LANE_START_STEP..LudoEngine.SIX_HOME_LANE_END_STEP -> "lane_${seat}_$step"
                else -> "home_${seat}_$idx"
            }
            byTileKey.getOrPut(key) { mutableListOf() }.add(seat to idx)
        }
    }

    val drawList = mutableListOf<PlacedHexToken>()
    byTileKey.values.forEach { group ->
        val count = group.size
        group.forEachIndexed { order, (seat, idx) ->
            val step = displayedTokens[seat]?.getOrElse(idx) { LudoEngine.BASE_STEP } ?: LudoEngine.BASE_STEP
            val basePos = geom.tokenPosition(seat, idx, step)
            val offset = when {
                count <= 1 -> Offset.Zero
                count == 2 -> {
                    val sign = if (order == 0) -1f else 1f
                    Offset(sign * geom.colW * 0.24f, sign * geom.colW * 0.14f)
                }
                count == 3 -> {
                    val angle = (2.0 * PI * order / 3.0) - PI / 2.0
                    val r = geom.colW * 0.27f
                    Offset(cos(angle).toFloat() * r, sin(angle).toFloat() * r)
                }
                count == 4 -> {
                    val dx = if (order % 2 == 0) -1f else 1f
                    val dy = if (order < 2) -1f else 1f
                    Offset(dx * geom.colW * 0.23f, dy * geom.colW * 0.23f)
                }
                else -> {
                    val angle = (2.0 * PI * order / count) - PI / 4.0
                    val r = geom.colW * 0.29f
                    Offset(cos(angle).toFloat() * r, sin(angle).toFloat() * r)
                }
            }
            val scale = when {
                count <= 1 -> 1.0f
                count <= 4 -> 0.72f
                else -> 0.64f
            }
            val isSelectable = canSelectToken && seat == mySeat && idx in validSet
            drawList.add(
                PlacedHexToken(
                    seat = seat,
                    tokenIdx = idx,
                    step = step,
                    pos = basePos + offset,
                    scale = scale,
                    liftPx = if (isSelectable) geom.colW * 0.10f * pulse else 0f,
                    isSelectable = isSelectable
                )
            )
        }
    }

    if (activeHop != null && activeHop.seat in seatsToRender) {
        val fromPos = geom.tokenPosition(activeHop.seat, activeHop.tokenIdx, activeHop.fromStep)
        val toPos = geom.tokenPosition(activeHop.seat, activeHop.tokenIdx, activeHop.toStep)
        val t = hopProgress.coerceIn(0f, 1f)
        val sinArc = kotlin.math.sin(t * kotlin.math.PI).toFloat().coerceIn(0f, 1f)
        val isUnlockHop = activeHop.fromStep == LudoEngine.BASE_STEP && activeHop.toStep == LudoEngine.START_STEP
        val liftPeakPx = geom.colW * if (isUnlockHop) 0.62f else 0.45f
        val arc = sinArc * liftPeakPx
        drawList.add(
            PlacedHexToken(
                seat = activeHop.seat,
                tokenIdx = activeHop.tokenIdx,
                step = activeHop.toStep,
                pos = Offset(
                    x = fromPos.x + (toPos.x - fromPos.x) * t,
                    y = fromPos.y + (toPos.y - fromPos.y) * t
                ),
                scale = 1.0f + 0.22f * sinArc,
                liftPx = arc,
                isSelectable = false
            )
        )
    }
    return drawList
}

private fun DrawScope.drawSingleHexPorcelainToken(
    tok: PlacedHexToken,
    baseR: Float,
    colW: Float,
    pulse: Float,
    boardTheme: LudoBoardTheme,
    whiteHaloStroke: Stroke,
    goldHaloStroke: Stroke
) {
    val r = baseR * tok.scale
    val centerX = tok.pos.x
    val centerY = tok.pos.y - tok.liftPx

    // Pulsing white + champagne-gold dual halo ring for movable local pieces
    if (tok.isSelectable) {
        drawCircle(
            color = Color(0xFFFFE57F).copy(alpha = 0.24f + 0.18f * pulse),
            radius = r * (1.50f + 0.14f * pulse),
            center = tok.pos
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.88f),
            radius = r * (1.38f + 0.10f * pulse),
            center = tok.pos,
            style = whiteHaloStroke
        )
        drawCircle(
            color = Color(0xFFF4D06F),
            radius = r * (1.25f + 0.08f * pulse),
            center = tok.pos,
            style = goldHaloStroke
        )
    }

    // Dynamic ground shadow stays on board plane, softens 0.34f -> 0.16f and shrinks slightly at hop peak
    val liftFrac = (tok.liftPx / (colW * 0.50f).coerceAtLeast(1f)).coerceIn(0f, 1f)
    val shadowAlpha = 0.34f - 0.18f * liftFrac
    val shadowScale = 1f - 0.24f * liftFrac
    drawCircle(
        color = Color.Black.copy(alpha = shadowAlpha),
        radius = r * 0.94f * shadowScale,
        center = Offset(tok.pos.x, tok.pos.y + r * 0.20f)
    )

    // Supersampled sculpted porcelain-disc sprite (zero per-frame Brush/Stroke allocation)
    val sprite = HexPorcelainTokenSpriteCache.getSprite(boardTheme, tok.seat)
    val spriteDrawSize = (r / 0.44f).roundToInt().coerceAtLeast(4)
    val halfDraw = spriteDrawSize * 0.5f
    drawImage(
        image = sprite,
        dstOffset = IntOffset((centerX - halfDraw).roundToInt(), (centerY - halfDraw).roundToInt()),
        dstSize = IntSize(spriteDrawSize, spriteDrawSize),
        filterQuality = FilterQuality.High
    )
}

private fun DrawScope.drawHexTokens(
    geom: HexLudoGeometry,
    displayedTokens: Map<Int, List<Int>>,
    seatsToRender: List<Int>,
    mySeat: Int?,
    canSelectToken: Boolean,
    validSet: Set<Int>,
    activeHop: HexActiveHop?,
    hopProgress: Float,
    pulse: Float,
    boardTheme: LudoBoardTheme,
    scratch: HexDrawScratch,
    showColorblindShapes: Boolean = false
) {
    val drawList = computeHexTokenPlacements(
        geom = geom,
        displayedTokens = displayedTokens,
        seatsToRender = seatsToRender,
        mySeat = mySeat,
        canSelectToken = canSelectToken,
        validSet = validSet,
        activeHop = activeHop,
        hopProgress = hopProgress,
        pulse = pulse
    )

    val baseR = geom.colW * 0.41f
    val whiteHaloStroke = scratch.whiteHaloStroke((geom.colW * 0.065f).coerceAtLeast(1.8f))
    val goldHaloStroke = scratch.goldHaloStroke((geom.colW * 0.085f).coerceAtLeast(2.2f))

    // Zero-allocation two-pass render: grounded non-selectable first, selectable & hopping on top
    for (i in drawList.indices) {
        val tok = drawList[i]
        if (!tok.isSelectable && tok.liftPx <= 0.5f) {
            drawSingleHexPorcelainToken(tok, baseR, geom.colW, pulse, boardTheme, whiteHaloStroke, goldHaloStroke)
            if (showColorblindShapes) {
                drawLudoColorblindMicroShape(
                    seat = tok.seat,
                    center = Offset(tok.pos.x, tok.pos.y - tok.liftPx),
                    radius = (baseR * tok.scale * 0.46f).coerceAtLeast(2.2f)
                )
            }
        }
    }
    for (i in drawList.indices) {
        val tok = drawList[i]
        if (tok.isSelectable || tok.liftPx > 0.5f) {
            drawSingleHexPorcelainToken(tok, baseR, geom.colW, pulse, boardTheme, whiteHaloStroke, goldHaloStroke)
            if (showColorblindShapes) {
                drawLudoColorblindMicroShape(
                    seat = tok.seat,
                    center = Offset(tok.pos.x, tok.pos.y - tok.liftPx),
                    radius = (baseR * tok.scale * 0.46f).coerceAtLeast(2.2f)
                )
            }
        }
    }
}
