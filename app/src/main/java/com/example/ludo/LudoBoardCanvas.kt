package com.example.ludo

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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.FeedbackManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private data class SingleStepHop(
    val seat: Int,
    val tokenIdx: Int,
    val fromStep: Int,
    val toStep: Int,
    val isUnlock: Boolean
)

private data class ActiveCaptureReturn(
    val seat: Int,
    val tokenIdx: Int,
    val fromStep: Int
)

private data class CaptureImpactFx(
    val canonicalPoint: BoardPoint,
    val accentColor: Color
)

private data class TransformedRect(
    val topLeft: Offset,
    val size: Size
)

private fun transformGridRect(
    u0: Float,
    v0: Float,
    u1: Float,
    v1: Float,
    rotationSteps: Int,
    cell: Float
): TransformedRect {
    val (tx0, ty0) = LudoEngine.transformBoardPoint(u0, v0, rotationSteps)
    val (tx1, ty1) = LudoEngine.transformBoardPoint(u1, v1, rotationSteps)
    val minX = minOf(tx0, tx1) * cell
    val minY = minOf(ty0, ty1) * cell
    return TransformedRect(
        topLeft = Offset(minX, minY),
        size = Size(abs(tx1 - tx0) * cell, abs(ty1 - ty0) * cell)
    )
}

private fun transformGridOffset(u: Float, v: Float, rotationSteps: Int, cell: Float): Offset {
    val (tu, tv) = LudoEngine.transformBoardPoint(u, v, rotationSteps)
    return Offset(tu * cell, tv * cell)
}

private fun snapshotTokensMap(game: LudoGameState): Map<Int, List<Int>> =
    (0..3).associateWith { seat -> game.tokensForSeat(seat).toList() }

private fun updateDisplayedTokenStep(
    current: Map<Int, List<Int>>,
    seat: Int,
    tokenIdx: Int,
    newStep: Int
): Map<Int, List<Int>> {
    val seatList = current[seat]?.toMutableList() ?: MutableList(LudoEngine.TOKENS_PER_SEAT) { LudoEngine.BASE_STEP }
    if (tokenIdx in seatList.indices) {
        seatList[tokenIdx] = newStep
    }
    return current + (seat to seatList)
}

/**
 * High-performance single-Canvas 15x15 Ludo board with per-player local perspective and
 * decoupled tile-by-tile hop animation:
 * - RTDB & game engine coordinates stay 100% canonical across all devices.
 * - [displayedTokens] decouples rendered positions from raw RTDB updates so tokens visibly walk
 *   one tile at a time (210ms per tile with a parabolic jump arc + wooden hop sound & haptic tick).
 * - Captured opponent tokens remain frozen on their tile until the attacker lands, then flash a
 *   red impact shockwave + KNOCKOUT! badge and slide smoothly back to base over 320ms.
 */
@Composable
fun LudoBoardCanvas(
    game: LudoGameState,
    activeSeats: List<Int>,
    mySeat: Int?,
    mySeatCorner: Int = 0,
    isMyMovePhase: Boolean,
    isInputLocked: Boolean = false,
    validTokenIndices: List<Int>,
    onTokenTapped: (Int) -> Unit,
    shieldedSeats: Set<Int> = emptySet(),
    boardTheme: LudoBoardTheme = LudoBoardTheme.ROYAL_CLASSIC,
    roomKey: String = game.matchId,
    diceTumbleUntilElapsedMs: Long = 0L,
    pauseIdleAnimations: Boolean = false,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val rotationSteps = mySeatCorner.mod(4)

    // Gentle pulse animation ONLY for movable token rings (paused cleanly while chat sheet is open)
    val pulseProgress = if (pauseIdleAnimations) {
        0.5f
    } else {
        val pulseTransition = rememberInfiniteTransition(label = "ludo_token_pulse")
        pulseTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 950, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "movable_pulse"
        ).value
    }

    val serverTokens = remember(game.tokens) { snapshotTokensMap(game) }
    val tokenPositionsSignature = remember(serverTokens) {
        (0..3).joinToString("|") { seat ->
            "$seat:${serverTokens[seat]?.joinToString(",") ?: "-1,-1,-1,-1"}"
        }
    }
    val canonicalActionSeq = maxOf(game.seq, game.actionSeq)
    val animScope = rememberCoroutineScope()

    // Decoupled visual token positions + per-step hop/capture animation states keyed per room/match
    var displayedTokens by remember(roomKey) { mutableStateOf(serverTokens) }
    var committedTargetTokens by remember(roomKey) { mutableStateOf(serverTokens) }
    var lastAnimatedSeq by remember(roomKey) { mutableLongStateOf(game.lastAction.seq) }
    var seededRoom by remember(roomKey) { mutableStateOf(false) }
    var activeHop by remember(roomKey) { mutableStateOf<SingleStepHop?>(null) }
    var activeCaptureReturn by remember(roomKey) { mutableStateOf<ActiveCaptureReturn?>(null) }
    var captureImpact by remember(roomKey) { mutableStateOf<CaptureImpactFx?>(null) }
    var homeBurstActive by remember(roomKey) { mutableStateOf(false) }
    var homeBurstAccent by remember(roomKey) { mutableStateOf(Color(0xFFFFD54F)) }
    var hopJob by remember(roomKey) { mutableStateOf<Job?>(null) }
    var homeBurstJob by remember(roomKey) { mutableStateOf<Job?>(null) }

    val hopProgress = remember { Animatable(1f) }
    val captureReturnProgress = remember { Animatable(1f) }
    val impactProgress = remember { Animatable(1f) }
    val homeBurstProgress = remember { Animatable(1f) }

    val latestServerTokens by rememberUpdatedState(serverTokens)
    val latestGameState by rememberUpdatedState(game)
    val latestOnTokenTapped by rememberUpdatedState(onTokenTapped)
    val latestDiceTumbleUntilMs by rememberUpdatedState(diceTumbleUntilElapsedMs)

    // Keyed ONLY on roomKey + actionSeq + tokenPositionsSignature (NEVER on timer ticks!)
    // Uses tracked hopJob inside animScope so rapid follow-up moves cancel cleanly and snap without locking taps.
    LaunchedEffect(roomKey, canonicalActionSeq, tokenPositionsSignature) {
        val targetTokens = latestServerTokens
        val action = latestGameState.lastAction
        val phase = latestGameState.phase

        if (!seededRoom) {
            seededRoom = true
            displayedTokens = targetTokens
            committedTargetTokens = targetTokens
            lastAnimatedSeq = action.seq
            return@LaunchedEffect
        }

        if (targetTokens == displayedTokens && targetTokens == committedTargetTokens) {
            if (action.seq > lastAnimatedSeq) {
                lastAnimatedSeq = action.seq
            }
            return@LaunchedEffect
        }

        // Cancel any in-flight hop job and snap to its prior target before animating the new actionSeq
        hopJob?.let { running ->
            if (running.isActive) {
                running.cancel()
                displayedTokens = committedTargetTokens
                activeHop = null
                activeCaptureReturn = null
                captureImpact = null
            }
        }
        val startingTokens = displayedTokens
        committedTargetTokens = targetTokens

        hopJob = animScope.launch {
            try {
                val isCanonicalMoveAction = action.seq > lastAnimatedSeq &&
                    (action.type == LudoActionType.MOVE || action.type == LudoActionType.CAPTURE) &&
                    action.seat in 0..3 &&
                    action.tokenIdx in 0..3 &&
                    action.fromStep != action.toStep

                if (isCanonicalMoveAction) {
                    lastAnimatedSeq = action.seq
                    // Wait for any active 460ms remote/local dice tumble to land before hopping tile-by-tile
                    val waitForDiceMs = (latestDiceTumbleUntilMs - android.os.SystemClock.elapsedRealtime())
                        .coerceIn(0L, 600L)
                    if (waitForDiceMs > 0L) {
                        kotlinx.coroutines.delay(waitForDiceMs)
                    }
                    val isCapture = action.type == LudoActionType.CAPTURE &&
                        action.capturedSeat in 0..3 &&
                        action.capturedTokenIdx in 0..3

                    // Freeze victim at its pre-capture tile until attacker finishes hopping onto it
                    val capturedFromStep = if (isCapture) {
                        val captureGlobal = LudoEngine.toGlobalOuterIndex(action.seat, action.toStep)
                        if (captureGlobal != null) {
                            val oppOffset = LudoEngine.SEAT_START_OFFSETS[action.capturedSeat]
                            (captureGlobal - oppOffset + LudoEngine.OUTER_LOOP.size) % LudoEngine.OUTER_LOOP.size
                        } else {
                            LudoEngine.START_STEP
                        }
                    } else {
                        LudoEngine.BASE_STEP
                    }

                    // Start visual state from attacker's pre-move step and frozen victim tile
                    var workingTokens = updateDisplayedTokenStep(
                        startingTokens,
                        action.seat,
                        action.tokenIdx,
                        action.fromStep
                    )
                    if (isCapture) {
                        workingTokens = updateDisplayedTokenStep(
                            workingTokens,
                            action.capturedSeat,
                            action.capturedTokenIdx,
                            capturedFromStep
                        )
                    }
                    displayedTokens = workingTokens

                    // 1. Animate attacker: unlock arc (-1 -> 0 over 220ms) OR step-by-step tile hops (190ms per tile)
                    if (action.fromStep == LudoEngine.BASE_STEP && action.toStep == LudoEngine.START_STEP) {
                        activeHop = SingleStepHop(
                            seat = action.seat,
                            tokenIdx = action.tokenIdx,
                            fromStep = LudoEngine.BASE_STEP,
                            toStep = LudoEngine.START_STEP,
                            isUnlock = true
                        )
                        hopProgress.snapTo(0f)
                        FeedbackManager.playTokenUnlock()
                        hopProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                        )
                        workingTokens = updateDisplayedTokenStep(
                            workingTokens,
                            action.seat,
                            action.tokenIdx,
                            LudoEngine.START_STEP
                        )
                        displayedTokens = workingTokens
                        activeHop = null
                    } else {
                        val path = LudoEngine.computeStepPath(action.fromStep, action.toStep)
                        val totalHops = (path.size - 1).coerceAtLeast(1)
                        for (hopIdx in 0 until totalHops) {
                            val stepFrom = path[hopIdx]
                            val stepTo = path[hopIdx + 1]
                            activeHop = SingleStepHop(
                                seat = action.seat,
                                tokenIdx = action.tokenIdx,
                                fromStep = stepFrom,
                                toStep = stepTo,
                                isUnlock = false
                            )
                            hopProgress.snapTo(0f)
                            hopProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
                            )
                            workingTokens = updateDisplayedTokenStep(
                                workingTokens,
                                action.seat,
                                action.tokenIdx,
                                stepTo
                            )
                            displayedTokens = workingTokens
                            FeedbackManager.playTokenHop(stepIndex = hopIdx)
                        }
                        activeHop = null
                    }

                    // 2. Synchronized post-landing feedback & capture knockout retreat (280ms)
                    if (isCapture) {
                        FeedbackManager.playCaptureCut()
                        val impactPt = LudoEngine.tokenBoardCenter(action.seat, action.tokenIdx, action.toStep)
                        captureImpact = CaptureImpactFx(
                            canonicalPoint = impactPt,
                            accentColor = Color(0xFFFF2442)
                        )
                        activeCaptureReturn = ActiveCaptureReturn(
                            seat = action.capturedSeat,
                            tokenIdx = action.capturedTokenIdx,
                            fromStep = capturedFromStep
                        )
                        impactProgress.snapTo(0f)
                        captureReturnProgress.snapTo(0f)

                        coroutineScope {
                            launch {
                                impactProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(durationMillis = 540, easing = FastOutSlowInEasing)
                                )
                            }
                            launch {
                                captureReturnProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                                )
                                workingTokens = updateDisplayedTokenStep(
                                    workingTokens,
                                    action.capturedSeat,
                                    action.capturedTokenIdx,
                                    LudoEngine.BASE_STEP
                                )
                                displayedTokens = workingTokens
                                activeCaptureReturn = null
                            }
                        }
                        captureImpact = null
                    } else if (action.toStep == LudoEngine.HOME_STEP) {
                        if (phase != LudoGamePhase.FINISHED) {
                            FeedbackManager.playHomeReached()
                        }
                        homeBurstAccent = boardTheme.seatPalette(action.seat).primary
                        homeBurstJob?.cancel()
                        homeBurstJob = animScope.launch {
                            homeBurstActive = true
                            homeBurstProgress.snapTo(0f)
                            homeBurstProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing)
                            )
                            homeBurstActive = false
                        }
                    } else {
                        val landedGlobal = LudoEngine.toGlobalOuterIndex(action.seat, action.toStep)
                        if (landedGlobal != null && landedGlobal in LudoEngine.STAR_GLOBAL_INDICES) {
                            FeedbackManager.playSafeStar()
                        }
                    }
                } else {
                    // Animate diffs directly even if action.seq was already seen or compacted
                    val diffs = mutableListOf<Triple<Int, Int, Pair<Int, Int>>>()
                    for (seat in 0..3) {
                        val oldList = startingTokens[seat] ?: List(LudoEngine.TOKENS_PER_SEAT) { LudoEngine.BASE_STEP }
                        val newList = targetTokens[seat] ?: List(LudoEngine.TOKENS_PER_SEAT) { LudoEngine.BASE_STEP }
                        for (idx in 0 until LudoEngine.TOKENS_PER_SEAT) {
                            val oldS = oldList.getOrElse(idx) { LudoEngine.BASE_STEP }
                            val newS = newList.getOrElse(idx) { LudoEngine.BASE_STEP }
                            if (oldS != newS) {
                                diffs.add(Triple(seat, idx, oldS to newS))
                            }
                        }
                    }
                    for ((seat, idx, range) in diffs) {
                        val (oldS, newS) = range
                        if (oldS == LudoEngine.BASE_STEP && newS == LudoEngine.START_STEP) {
                            activeHop = SingleStepHop(seat, idx, oldS, newS, isUnlock = true)
                            hopProgress.snapTo(0f)
                            FeedbackManager.playTokenUnlock()
                            hopProgress.animateTo(1f, tween(durationMillis = 220, easing = FastOutSlowInEasing))
                            displayedTokens = updateDisplayedTokenStep(displayedTokens, seat, idx, newS)
                            activeHop = null
                        } else if (oldS >= LudoEngine.START_STEP && newS > oldS && (newS - oldS) <= 6) {
                            var working = displayedTokens
                            for (s in oldS until newS) {
                                activeHop = SingleStepHop(seat, idx, s, s + 1, isUnlock = false)
                                hopProgress.snapTo(0f)
                                hopProgress.animateTo(1f, tween(durationMillis = 190, easing = FastOutSlowInEasing))
                                working = updateDisplayedTokenStep(working, seat, idx, s + 1)
                                displayedTokens = working
                                FeedbackManager.playTokenHop(stepIndex = s - oldS)
                            }
                            activeHop = null
                            if (newS == LudoEngine.HOME_STEP) {
                                if (phase != LudoGamePhase.FINISHED) {
                                    FeedbackManager.playHomeReached()
                                }
                                homeBurstAccent = boardTheme.seatPalette(seat).primary
                                homeBurstJob?.cancel()
                                homeBurstJob = animScope.launch {
                                    homeBurstActive = true
                                    homeBurstProgress.snapTo(0f)
                                    homeBurstProgress.animateTo(
                                        targetValue = 1f,
                                        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing)
                                    )
                                    homeBurstActive = false
                                }
                            }
                        } else if (oldS >= LudoEngine.START_STEP && newS == LudoEngine.BASE_STEP) {
                            FeedbackManager.playCaptureCut()
                            activeCaptureReturn = ActiveCaptureReturn(seat, idx, oldS)
                            captureReturnProgress.snapTo(0f)
                            captureReturnProgress.animateTo(1f, tween(durationMillis = 280, easing = FastOutSlowInEasing))
                            displayedTokens = updateDisplayedTokenStep(displayedTokens, seat, idx, LudoEngine.BASE_STEP)
                            activeCaptureReturn = null
                        }
                    }
                    if (action.seq > lastAnimatedSeq) {
                        lastAnimatedSeq = action.seq
                    }
                }
            } finally {
                // Guarantee visual tokens can NEVER stay frozen or desynced from RTDB
                displayedTokens = targetTokens
                activeHop = null
                activeCaptureReturn = null
                captureImpact = null
            }
        }
    }

    val isClassicArena = boardTheme == LudoBoardTheme.CLASSIC_ARENA
    val outerFrameShape = RoundedCornerShape(if (isClassicArena) 4.dp else 18.dp)
    val innerBoardShape = RoundedCornerShape(if (isClassicArena) 2.dp else 12.dp)
    val seatsToRender = remember(activeSeats) {
        if (activeSeats.isEmpty()) listOf(0, 1, 2, 3) else activeSeats.sorted()
    }
    val validSet = remember(validTokenIndices) { validTokenIndices.toSet() }
    // NEVER lock taps behind local hop animation flags — ViewModel's isInputLocked is the sole input gate!
    val canSelectToken = isMyMovePhase && !isInputLocked && mySeat != null && validSet.isNotEmpty()

    // Elevated Tabletop Bezel Frame (walnut wood / obsidian noir / emerald velvet / classic slim border)
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(outerFrameShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        boardTheme.frameOuterStart,
                        boardTheme.frameOuterEnd
                    )
                )
            )
            .border(
                width = if (isClassicArena) 1.dp else 1.5.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        boardTheme.innerBezel.copy(alpha = 0.88f),
                        boardTheme.innerBezel.copy(alpha = 0.38f),
                        boardTheme.innerBezel.copy(alpha = 0.78f)
                    )
                ),
                shape = outerFrameShape
            )
            .padding(if (isClassicArena) 2.dp else 6.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clip(innerBoardShape)
                .testTag("ludo_board_canvas")
                .semantics { contentDescription = "Ludo 15 by 15 game board (${boardTheme.displayName})" }
                // 1. GPU-cached static 15x15 board geometry transformed locally for this player's perspective
                .drawWithCache {
                    val cell = size.width / 15f
                    val steps = rotationSteps
                    val theme = boardTheme
                    val tileFill = theme.tileFill
                    val starTileFill = theme.starTileFill
                    val gridLine = theme.gridStroke
                    val yardInnerBg = theme.yardInnerBg
                    val starColor = theme.starTint

                    // Center home triangles transformed vertex-by-vertex
                    fun transformedTriangle(p1: Pair<Float, Float>, p2: Pair<Float, Float>, p3: Pair<Float, Float>): Path {
                        val o1 = transformGridOffset(p1.first, p1.second, steps, cell)
                        val o2 = transformGridOffset(p2.first, p2.second, steps, cell)
                        val o3 = transformGridOffset(p3.first, p3.second, steps, cell)
                        return Path().apply {
                            moveTo(o1.x, o1.y)
                            lineTo(o2.x, o2.y)
                            lineTo(o3.x, o3.y)
                            close()
                        }
                    }

                    val redTri = transformedTriangle(6f to 6f, 7.5f to 7.5f, 6f to 9f)
                    val greenTri = transformedTriangle(6f to 6f, 9f to 6f, 7.5f to 7.5f)
                    val yellowTri = transformedTriangle(9f to 6f, 9f to 9f, 7.5f to 7.5f)
                    val blueTri = transformedTriangle(6f to 9f, 7.5f to 7.5f, 9f to 9f)

                    // 4 five-point stars drawn UPRIGHT at transformed Safe Star centers {8, 21, 34, 47}
                    val starData = LudoEngine.STAR_GLOBAL_INDICES.map { globalIdx ->
                        val coord = LudoEngine.OUTER_LOOP[globalIdx]
                        val center = transformGridOffset(coord.col + 0.5f, coord.row + 0.5f, steps, cell)
                        center to buildStarPath(
                            centerX = center.x,
                            centerY = center.y,
                            outerR = cell * 0.35f,
                            innerR = cell * 0.155f
                        )
                    }

                    // 4 directional start arrows rotated strictly by -90f * rotationSteps
                    val startArrows = listOf(
                        0 to 0f,     // Red: canonical right
                        13 to 90f,   // Green: canonical down
                        26 to 180f,  // Yellow: canonical left
                        39 to 270f   // Blue: canonical up
                    ).map { (globalIdx, canonicalDeg) ->
                        val coord = LudoEngine.OUTER_LOOP[globalIdx]
                        val center = transformGridOffset(coord.col + 0.5f, coord.row + 0.5f, steps, cell)
                        center to buildArrowPath(
                            centerX = center.x,
                            centerY = center.y,
                            radius = cell * 0.26f,
                            angleDeg = canonicalDeg - 90f * steps
                        )
                    }

                    val cx = 7.5f * cell
                    val cy = 7.5f * cell
                    val leftX = 6f * cell
                    val rightX = 9f * cell
                    val topY = 6f * cell
                    val bottomY = 9f * cell
                    val crownPath = buildCrownPath(cx, cy, cell * 0.42f)

                    val canonicalYards = listOf(
                        0 to (0f to 0f),   // Red: canonical top-left
                        1 to (9f to 0f),   // Green: canonical top-right
                        2 to (9f to 9f),   // Yellow: canonical bottom-right
                        3 to (0f to 9f)    // Blue: canonical bottom-left
                    )

                    onDrawBehind {
                        // Board base fill
                        drawRect(color = tileFill)

                        // Outer track cells (52 tiles)
                        LudoEngine.OUTER_LOOP.forEachIndexed { globalIdx, coord ->
                            val rect = transformGridRect(
                                u0 = coord.col.toFloat(),
                                v0 = coord.row.toFloat(),
                                u1 = (coord.col + 1).toFloat(),
                                v1 = (coord.row + 1).toFloat(),
                                rotationSteps = steps,
                                cell = cell
                            )
                            val startSeatIdx = LudoEngine.SEAT_START_OFFSETS.indexOf(globalIdx)
                            val cellBg = when {
                                startSeatIdx >= 0 -> theme.seatPalette(startSeatIdx).primary
                                globalIdx in LudoEngine.STAR_GLOBAL_INDICES -> starTileFill
                                else -> tileFill
                            }
                            drawRect(color = cellBg, topLeft = rect.topLeft, size = rect.size)
                            if (startSeatIdx >= 0) {
                                // Subtle bevel highlight on safe start tile
                                drawRect(
                                    color = Color.White.copy(alpha = 0.22f),
                                    topLeft = rect.topLeft,
                                    size = rect.size,
                                    style = Stroke(width = 1.6f)
                                )
                            }
                            drawRect(
                                color = gridLine,
                                topLeft = rect.topLeft,
                                size = rect.size,
                                style = Stroke(width = 1.15f)
                            )
                        }

                        // 4 Colored Home Lanes (5 tiles each)
                        LudoEngine.HOME_LANES.forEach { (seatIdx, coords) ->
                            val pal = theme.seatPalette(seatIdx)
                            val laneColor = pal.primary.copy(alpha = if (theme.isDarkBoard) 0.82f else 0.90f)
                            coords.forEach { coord ->
                                val rect = transformGridRect(
                                    u0 = coord.col.toFloat(),
                                    v0 = coord.row.toFloat(),
                                    u1 = (coord.col + 1).toFloat(),
                                    v1 = (coord.row + 1).toFloat(),
                                    rotationSteps = steps,
                                    cell = cell
                                )
                                drawRect(color = laneColor, topLeft = rect.topLeft, size = rect.size)
                                drawRect(
                                    color = Color.White.copy(alpha = if (theme.isDarkBoard) 0.14f else 0.24f),
                                    topLeft = Offset(rect.topLeft.x + 1.5f, rect.topLeft.y + 1.5f),
                                    size = Size(rect.size.width - 3f, rect.size.height - 3f),
                                    style = Stroke(width = 1f)
                                )
                                drawRect(
                                    color = gridLine,
                                    topLeft = rect.topLeft,
                                    size = rect.size,
                                    style = Stroke(width = 1.15f)
                                )
                            }
                        }

                        // 4 Corner Yards (6x6 each) transformed locally
                        canonicalYards.forEach { (seatIdx, originGrid) ->
                            val pal = theme.seatPalette(seatIdx)
                            val yardRect = transformGridRect(
                                u0 = originGrid.first,
                                v0 = originGrid.second,
                                u1 = originGrid.first + 6f,
                                v1 = originGrid.second + 6f,
                                rotationSteps = steps,
                                cell = cell
                            )
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(pal.yardOuter, pal.dark),
                                    start = yardRect.topLeft,
                                    end = Offset(
                                        yardRect.topLeft.x + yardRect.size.width,
                                        yardRect.topLeft.y + yardRect.size.height
                                    )
                                ),
                                topLeft = yardRect.topLeft,
                                size = yardRect.size
                            )
                            // Subtle luminous/brass border on each yard
                            drawRect(
                                color = if (theme.isDarkBoard) pal.primary.copy(alpha = 0.85f) else theme.innerBezel.copy(alpha = 0.55f),
                                topLeft = yardRect.topLeft,
                                size = yardRect.size,
                                style = Stroke(width = if (theme.isDarkBoard) 2.2f else 1.5f)
                            )

                            // Recessed inner rounded yard panel with soft ambient drop shadow
                            val inset = cell * 0.72f
                            val innerSize = Size(yardRect.size.width - inset * 2f, yardRect.size.height - inset * 2f)
                            val cornerR = CornerRadius(cell * 0.58f, cell * 0.58f)
                            drawRoundRect(
                                color = Color.Black.copy(alpha = if (theme.isDarkBoard) 0.42f else 0.16f),
                                topLeft = Offset(yardRect.topLeft.x + inset, yardRect.topLeft.y + inset + cell * 0.08f),
                                size = innerSize,
                                cornerRadius = cornerR
                            )
                            drawRoundRect(
                                color = yardInnerBg,
                                topLeft = Offset(yardRect.topLeft.x + inset, yardRect.topLeft.y + inset),
                                size = innerSize,
                                cornerRadius = cornerR
                            )
                            drawRoundRect(
                                color = if (theme.isDarkBoard) pal.primary.copy(alpha = 0.55f) else pal.primary.copy(alpha = 0.25f),
                                topLeft = Offset(yardRect.topLeft.x + inset, yardRect.topLeft.y + inset),
                                size = innerSize,
                                cornerRadius = cornerR,
                                style = Stroke(width = 1.6f)
                            )

                            // 4 recessed circular base nests transformed locally
                            LudoEngine.BASE_SLOT_CENTERS[seatIdx]?.forEach { pt ->
                                val slotCenter = transformGridOffset(pt.colF, pt.rowF, steps, cell)
                                if (theme == LudoBoardTheme.CLASSIC_ARENA) {
                                    // Crisp solid colored circular nests on pure white pad (matches Classic Arena screenshot)
                                    drawCircle(
                                        color = pal.primary,
                                        radius = cell * 0.56f,
                                        center = slotCenter
                                    )
                                    drawCircle(
                                        color = pal.dark.copy(alpha = 0.35f),
                                        radius = cell * 0.56f,
                                        center = slotCenter,
                                        style = Stroke(width = 1.4f)
                                    )
                                } else {
                                    // Outer soft halo
                                    drawCircle(
                                        color = pal.primary.copy(alpha = if (theme.isDarkBoard) 0.22f else 0.14f),
                                        radius = cell * 0.58f,
                                        center = slotCenter
                                    )
                                    // Recessed cup fill
                                    drawCircle(
                                        color = theme.nestFill,
                                        radius = cell * 0.50f,
                                        center = slotCenter
                                    )
                                    // Colored seat ring
                                    drawCircle(
                                        color = pal.primary.copy(alpha = if (theme.isDarkBoard) 0.92f else 0.84f),
                                        radius = cell * 0.50f,
                                        center = slotCenter,
                                        style = Stroke(width = cell * 0.095f)
                                    )
                                    // Crisp inner inset ring
                                    drawCircle(
                                        color = Color.White.copy(alpha = if (theme.isDarkBoard) 0.14f else 0.55f),
                                        radius = cell * 0.37f,
                                        center = slotCenter,
                                        style = Stroke(width = 1.2f)
                                    )
                                }
                            }
                        }

                        // Safe Stars drawn upright on transformed {8, 21, 34, 47}
                        starData.forEach { (center, path) ->
                            if (theme == LudoBoardTheme.CLASSIC_ARENA) {
                                // Crisp outlined classic 5-point star on pure white tile
                                drawPath(
                                    path = path,
                                    color = Color(0xFF555555),
                                    style = Stroke(width = 1.8f, join = StrokeJoin.Round)
                                )
                            } else {
                                // Subtle glowing ring behind safe star
                                drawCircle(
                                    color = starColor.copy(alpha = if (theme.isDarkBoard) 0.20f else 0.16f),
                                    radius = cell * 0.38f,
                                    center = center
                                )
                                if (theme.isDarkBoard) {
                                    drawCircle(
                                        color = starColor.copy(alpha = 0.55f),
                                        radius = cell * 0.38f,
                                        center = center,
                                        style = Stroke(width = 1.3f)
                                    )
                                }
                                drawPath(path = path, color = starColor)
                                drawPath(
                                    path = path,
                                    color = Color.White.copy(alpha = if (theme.isDarkBoard) 0.55f else 0.35f),
                                    style = Stroke(width = 1f)
                                )
                            }
                        }

                        // Directional Start Arrows on transformed {0, 13, 26, 39}
                        startArrows.forEach { (_, path) ->
                            drawPath(
                                path = path,
                                color = Color.White,
                                style = Stroke(
                                    width = cell * 0.115f,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }

                        // Center 3x3 Home Sanctuary Triangles transformed locally
                        drawPath(redTri, color = theme.redSeat.primary)
                        drawPath(greenTri, color = theme.greenSeat.primary)
                        drawPath(yellowTri, color = theme.yellowSeat.primary)
                        drawPath(blueTri, color = theme.blueSeat.primary)

                        if (theme == LudoBoardTheme.CLASSIC_ARENA) {
                            // Sharp classic 4-triangle Home meeting cleanly at center with thin dark borders
                            drawLine(Color(0xFF444444), Offset(leftX, topY), Offset(rightX, bottomY), strokeWidth = 1.6f)
                            drawLine(Color(0xFF444444), Offset(rightX, topY), Offset(leftX, bottomY), strokeWidth = 1.6f)
                            drawRect(
                                color = Color(0xFF444444),
                                topLeft = Offset(leftX, topY),
                                size = Size(3f * cell, 3f * cell),
                                style = Stroke(width = 1.6f)
                            )
                        } else {
                            // Crisp sanctuary dividers + brass/obsidian frame
                            val dividerColor = if (theme.isDarkBoard) Color(0xFF0A0D16) else Color.White.copy(alpha = 0.92f)
                            drawLine(dividerColor, Offset(leftX, topY), Offset(rightX, bottomY), strokeWidth = 2.2f)
                            drawLine(dividerColor, Offset(rightX, topY), Offset(leftX, bottomY), strokeWidth = 2.2f)
                            drawRect(
                                color = theme.innerBezel.copy(alpha = 0.9f),
                                topLeft = Offset(leftX, topY),
                                size = Size(3f * cell, 3f * cell),
                                style = Stroke(width = 2.6f)
                            )

                            // Center Sanctuary Medallion + Golden Crown Emblem
                            drawCircle(
                                color = Color.Black.copy(alpha = 0.38f),
                                radius = cell * 0.72f,
                                center = Offset(cx, cy + cell * 0.06f)
                            )
                            drawCircle(
                                color = theme.centerBg,
                                radius = cell * 0.68f,
                                center = Offset(cx, cy)
                            )
                            drawCircle(
                                color = theme.innerBezel,
                                radius = cell * 0.68f,
                                center = Offset(cx, cy),
                                style = Stroke(width = cell * 0.09f)
                            )
                            drawPath(
                                path = crownPath,
                                color = theme.centerCrownColor
                            )
                            drawPath(
                                path = crownPath,
                                color = Color.White.copy(alpha = 0.45f),
                                style = Stroke(width = 1f)
                            )
                        }

                        // Inner crisp trim border around 15x15 field
                        drawRoundRect(
                            color = theme.innerBezel.copy(alpha = 0.75f),
                            size = size,
                            cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                            style = Stroke(width = 1.6.dp.toPx())
                        )
                    }
                }
        ) {
            val boardWidthPx = with(density) { maxWidth.toPx() }
            val cellPx = boardWidthPx / 15f
            val placements = if (boardWidthPx > 0f) {
                computeTokenVisualPlacements(
                    displayedTokens = displayedTokens,
                    seatsToRender = seatsToRender,
                    rotationSteps = rotationSteps,
                    activeHop = activeHop,
                    hopProgress = hopProgress.value,
                    activeCaptureReturn = activeCaptureReturn,
                    captureReturnProgress = captureReturnProgress.value,
                    cellPx = cellPx
                )
            } else {
                emptyList()
            }

            // 2. Preview & Capture FX Canvas + Board-Level Tap Fallback (closest movable token within 1.6*cellPx,
            //    OR tapping anywhere inside own 6x6 bottom-left home yard when dice == 6 to unlock first base piece)
            val latestCanSelect by rememberUpdatedState(canSelectToken)
            val latestMySeat by rememberUpdatedState(mySeat)
            val latestMySeatCorner by rememberUpdatedState(mySeatCorner)
            val latestValidIndices by rememberUpdatedState(validTokenIndices)
            val latestDisplayedTokens by rememberUpdatedState(displayedTokens)
            val latestDiceValue by rememberUpdatedState(game.diceValue)

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(boardWidthPx) {
                        if (boardWidthPx <= 0f) return@pointerInput
                        val tapCellPx = boardWidthPx / 15f
                        val hitRadiusPx = tapCellPx * 1.6f
                        detectTapGestures { tapOffset ->
                            val seat = latestMySeat ?: return@detectTapGestures
                            val valid = latestValidIndices
                            if (!latestCanSelect || valid.isEmpty()) return@detectTapGestures
                            val seatSteps = latestDisplayedTokens[seat]
                                ?: List(LudoEngine.TOKENS_PER_SEAT) { LudoEngine.BASE_STEP }

                            var bestTokenIdx: Int? = null
                            var bestDist = Float.MAX_VALUE
                            for (idx in valid) {
                                val progress = seatSteps.getOrElse(idx) { LudoEngine.BASE_STEP }
                                val (tu, tv) = LudoEngine.getTokenBoardGridPosition(
                                    seat = seat,
                                    tokenIndex = idx,
                                    progress = progress,
                                    mySeatCorner = latestMySeatCorner
                                )
                                val cx = tu * tapCellPx
                                val cy = tv * tapCellPx
                                val dist = hypot(tapOffset.x - cx, tapOffset.y - cy)
                                if (dist <= hitRadiusPx && dist < bestDist) {
                                    bestDist = dist
                                    bestTokenIdx = idx
                                }
                            }
                            if (bestTokenIdx != null) {
                                FeedbackManager.playUiTap()
                                latestOnTokenTapped(bestTokenIdx)
                                return@detectTapGestures
                            }

                            // Home-Yard Region Fallback: own 6x6 yard is ALWAYS rotated to bottom-left (0..6, 9..15)
                            if (latestDiceValue == 6 &&
                                tapOffset.x in 0f..(6f * tapCellPx) &&
                                tapOffset.y in (9f * tapCellPx)..(15f * tapCellPx)
                            ) {
                                val firstBaseIdx = valid.firstOrNull { idx ->
                                    seatSteps.getOrElse(idx) { LudoEngine.BASE_STEP } == LudoEngine.BASE_STEP
                                }
                                if (firstBaseIdx != null) {
                                    FeedbackManager.playUiTap()
                                    latestOnTokenTapped(firstBaseIdx)
                                }
                            }
                        }
                    }
            ) {
                val cell = size.width / 15f
                if (canSelectToken && mySeat != null && game.diceValue in 1..6) {
                    val seatEnum = LudoSeat.fromIndex(mySeat)
                    val seatTokens = game.tokensForSeat(mySeat)
                    val drawnTargetSteps = HashSet<Int>()
                    for (tokenIdx in validSet) {
                        val fromStep = seatTokens.getOrElse(tokenIdx) { LudoEngine.BASE_STEP }
                        val targetStep = if (fromStep == LudoEngine.BASE_STEP) LudoEngine.START_STEP else fromStep + game.diceValue
                        if (!drawnTargetSteps.add(targetStep)) continue

                        val targetPt = LudoEngine.tokenBoardCenter(mySeat, tokenIdx, targetStep)
                        val targetCenter = transformGridOffset(targetPt.colF, targetPt.rowF, rotationSteps, cell)
                        val willCapture = LudoEngine.findCapturableOpponent(
                            tokens = game.tokens,
                            movingSeat = mySeat,
                            targetStep = targetStep,
                            shieldedSeats = shieldedSeats
                        ) != null
                        if (willCapture) {
                            val targetRed = Color(0xFFFF2442)
                            val ringRadius = cell * (0.42f + 0.06f * pulseProgress)
                            drawCircle(
                                color = targetRed.copy(alpha = 0.22f),
                                radius = ringRadius,
                                center = targetCenter
                            )
                            drawCircle(
                                color = targetRed,
                                radius = ringRadius,
                                center = targetCenter,
                                style = Stroke(width = cell * 0.095f)
                            )
                            val tickInner = ringRadius * 0.74f
                            val tickOuter = ringRadius * 1.22f
                            val strokeW = cell * 0.08f
                            drawLine(targetRed, Offset(targetCenter.x, targetCenter.y - tickOuter), Offset(targetCenter.x, targetCenter.y - tickInner), strokeWidth = strokeW, cap = StrokeCap.Round)
                            drawLine(targetRed, Offset(targetCenter.x, targetCenter.y + tickInner), Offset(targetCenter.x, targetCenter.y + tickOuter), strokeWidth = strokeW, cap = StrokeCap.Round)
                            drawLine(targetRed, Offset(targetCenter.x - tickOuter, targetCenter.y), Offset(targetCenter.x - tickInner, targetCenter.y), strokeWidth = strokeW, cap = StrokeCap.Round)
                            drawLine(targetRed, Offset(targetCenter.x + tickInner, targetCenter.y), Offset(targetCenter.x + tickOuter, targetCenter.y), strokeWidth = strokeW, cap = StrokeCap.Round)
                        } else {
                            val haloR = cell * (0.24f + 0.05f * pulseProgress)
                            drawCircle(
                                color = seatEnum.color.copy(alpha = 0.20f),
                                radius = haloR,
                                center = targetCenter
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.92f),
                                radius = cell * 0.145f,
                                center = targetCenter
                            )
                            drawCircle(
                                color = seatEnum.color,
                                radius = cell * 0.10f,
                                center = targetCenter
                            )
                        }
                    }
                }

                // Dramatic RED IMPACT FLASH + shockwave ring right at the transformed capture tile
                captureImpact?.let { fx ->
                    val p = impactProgress.value.coerceIn(0f, 1f)
                    val impactCenter = transformGridOffset(
                        fx.canonicalPoint.colF,
                        fx.canonicalPoint.rowF,
                        rotationSteps,
                        cell
                    )
                    val flashAlpha = (1f - p).coerceIn(0f, 1f)
                    drawCircle(
                        color = fx.accentColor.copy(alpha = 0.45f * flashAlpha),
                        radius = cell * (0.45f + 0.95f * p),
                        center = impactCenter
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.85f * flashAlpha),
                        radius = cell * (0.38f + 1.15f * p),
                        center = impactCenter,
                        style = Stroke(width = cell * (0.16f * (1f - p * 0.65f)))
                    )
                    drawCircle(
                        color = fx.accentColor.copy(alpha = 0.95f * flashAlpha),
                        radius = cell * (0.30f + 0.88f * p),
                        center = impactCenter,
                        style = Stroke(width = cell * (0.12f * (1f - p * 0.5f)))
                    )
                }

                // Non-blocking Golden Starburst Ring over center Home triangle (~700ms) when any piece reaches pos == 56
                if (homeBurstActive) {
                    val p = homeBurstProgress.value.coerceIn(0f, 1f)
                    val fade = (1f - p).coerceIn(0f, 1f)
                    val homeCenter = Offset(7.5f * cell, 7.5f * cell)
                    val goldPrimary = Color(0xFFFFD54F)
                    val goldLight = Color(0xFFFFF8DC)

                    // Expanding warm golden aura
                    drawCircle(
                        color = goldPrimary.copy(alpha = 0.34f * fade),
                        radius = cell * (0.55f + 1.55f * p),
                        center = homeCenter
                    )
                    // Crisp outer golden shockwave ring
                    drawCircle(
                        color = goldPrimary.copy(alpha = 0.95f * fade),
                        radius = cell * (0.45f + 1.85f * p),
                        center = homeCenter,
                        style = Stroke(width = cell * (0.16f * (1f - p * 0.55f)))
                    )
                    // Secondary seat-tinted inner ring
                    drawCircle(
                        color = homeBurstAccent.copy(alpha = 0.78f * fade),
                        radius = cell * (0.30f + 1.25f * p),
                        center = homeCenter,
                        style = Stroke(width = cell * (0.10f * (1f - p * 0.45f)))
                    )
                    // 12 radiant golden starburst rays
                    val rayCount = 12
                    val innerR = cell * (0.42f + 0.55f * p)
                    val outerR = cell * (0.85f + 1.65f * p)
                    for (rIdx in 0 until rayCount) {
                        val angleRad = (rIdx * (360.0 / rayCount) + p * 24.0) * kotlin.math.PI / 180.0
                        val cosA = kotlin.math.cos(angleRad).toFloat()
                        val sinA = kotlin.math.sin(angleRad).toFloat()
                        val isMajor = rIdx % 2 == 0
                        val tipR = if (isMajor) outerR else outerR * 0.78f
                        drawLine(
                            color = (if (isMajor) goldLight else goldPrimary).copy(alpha = 0.92f * fade),
                            start = Offset(homeCenter.x + cosA * innerR, homeCenter.y + sinA * innerR),
                            end = Offset(homeCenter.x + cosA * tipR, homeCenter.y + sinA * tipR),
                            strokeWidth = cell * (if (isMajor) 0.11f else 0.075f) * fade.coerceAtLeast(0.25f),
                            cap = StrokeCap.Round
                        )
                    }
                }
            }

            // 3. Real Clickable Compose Token Layers positioned at exact getTokenBoardGridPosition coordinates
            if (boardWidthPx > 0f) {
                val cellDp = maxWidth / 15f
                val tokenTouchDp = maxOf(44.dp, cellDp * 1.45f)
                val tokenTouchPx = with(density) { tokenTouchDp.toPx() }
                val halfTouchPx = tokenTouchPx / 2f

                // Optional clickable landing dot targets (zIndex 5f — below selectable tokens at zIndex 20f)
                if (canSelectToken && mySeat != null && game.diceValue in 1..6) {
                    val seatTokens = game.tokensForSeat(mySeat)
                    val seenLandingSteps = HashSet<Int>()
                    validSet.forEach { tokenIdx ->
                        val fromStep = seatTokens.getOrElse(tokenIdx) { LudoEngine.BASE_STEP }
                        val targetStep = if (fromStep == LudoEngine.BASE_STEP) LudoEngine.START_STEP else fromStep + game.diceValue
                        if (!seenLandingSteps.add(targetStep)) return@forEach
                        val targetPt = LudoEngine.tokenBoardCenter(mySeat, tokenIdx, targetStep)
                        val targetCenter = transformGridOffset(targetPt.colF, targetPt.rowF, rotationSteps, cellPx)
                        val dotHitDp = maxOf(40.dp, cellDp * 1.15f)
                        val dotHalfPx = with(density) { dotHitDp.toPx() } / 2f
                        key("landing_dot_${mySeat}_$tokenIdx") {
                            val dotInteraction = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            (targetCenter.x - dotHalfPx).roundToInt(),
                                            (targetCenter.y - dotHalfPx).roundToInt()
                                        )
                                    }
                                    .size(dotHitDp)
                                    .zIndex(5f)
                                    .clickable(
                                        interactionSource = dotInteraction,
                                        indication = null
                                    ) {
                                        FeedbackManager.playUiTap()
                                        latestOnTokenTapped(tokenIdx)
                                    }
                                    .semantics {
                                        contentDescription = "Move token ${tokenIdx + 1} to destination"
                                    }
                            )
                        }
                    }
                }

                placements.forEach { placement ->
                    key(placement.seat, placement.tokenIdx) {
                        val pal = boardTheme.seatPalette(placement.seat)
                        val isSelectable = canSelectToken &&
                            placement.seat == mySeat &&
                            placement.tokenIdx in validSet
                        val tokenZ = when {
                            isSelectable -> 20f
                            placement.isAnimating -> 15f
                            else -> 5f
                        }
                        val tokenInteraction = remember { MutableInteractionSource() }
                        val tokenModifier = Modifier
                            .offset {
                                IntOffset(
                                    (placement.center.x - halfTouchPx).roundToInt(),
                                    (placement.center.y - halfTouchPx).roundToInt()
                                )
                            }
                            .size(tokenTouchDp)
                            .zIndex(tokenZ)
                            .testTag("ludo_token_${placement.seat}_${placement.tokenIdx}")
                            .semantics {
                                val seatName = LudoSeat.fromIndex(placement.seat).label
                                contentDescription = if (isSelectable) {
                                    "$seatName piece ${placement.tokenIdx + 1}, selectable"
                                } else {
                                    "$seatName piece ${placement.tokenIdx + 1}"
                                }
                            }
                            .clickable(
                                enabled = isSelectable || placement.seat == mySeat,
                                interactionSource = tokenInteraction,
                                indication = null
                            ) {
                                if (isSelectable) {
                                    FeedbackManager.playUiTap()
                                }
                                latestOnTokenTapped(placement.tokenIdx)
                            }

                        Box(modifier = tokenModifier) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val movableLiftScale = if (isSelectable) 1.07f + 0.04f * pulseProgress else 1f
                            val radius = cellPx * 0.37f * placement.scale * movableLiftScale

                            // Pulsing selection halo ONLY on movable tokens
                            if (isSelectable) {
                                val haloRadius = radius * (1.26f + 0.24f * pulseProgress)
                                val haloRingColor = if (isClassicArena) {
                                    Color(0xFFFFD54F).copy(alpha = 0.92f - 0.28f * pulseProgress)
                                } else {
                                    Color.White.copy(alpha = 0.78f - 0.32f * pulseProgress)
                                }
                                drawCircle(
                                    color = haloRingColor,
                                    radius = haloRadius,
                                    center = center,
                                    style = Stroke(width = cellPx * 0.105f)
                                )
                                drawCircle(
                                    color = (if (isClassicArena) Color(0xFFFFD54F) else pal.primary).copy(
                                        alpha = 0.26f + 0.10f * (1f - pulseProgress)
                                    ),
                                    radius = haloRadius * 0.94f,
                                    center = center
                                )
                            }

                            val shadowScale = (1f - placement.liftFraction * 0.28f).coerceIn(0.60f, 1f)
                            val liftedCenter = Offset(
                                x = center.x,
                                y = center.y - placement.liftPx - (if (isSelectable) cellPx * 0.04f else 0f)
                            )

                            if (isClassicArena) {
                                // 3D Glossy White-Rimmed Teardrop / Map-Pin Pawn
                                val tipY = liftedCenter.y + radius * 0.72f
                                val headCenterY = liftedCenter.y - radius * 0.42f
                                val headR = radius * 0.96f

                                // Ground contact shadow beneath pin tip
                                drawOval(
                                    color = Color.Black.copy(alpha = 0.34f),
                                    topLeft = Offset(
                                        center.x - radius * 0.78f * shadowScale,
                                        center.y + radius * 0.46f + placement.liftPx * 0.18f
                                    ),
                                    size = Size(radius * 1.56f * shadowScale, radius * 0.52f * shadowScale)
                                )

                                // Glossy white teardrop outer silhouette
                                val pinPath = Path().apply {
                                    moveTo(liftedCenter.x, tipY)
                                    cubicTo(
                                        liftedCenter.x - headR * 0.96f,
                                        liftedCenter.y + radius * 0.16f,
                                        liftedCenter.x - headR * 1.04f,
                                        headCenterY - headR * 0.45f,
                                        liftedCenter.x,
                                        headCenterY - headR * 0.96f
                                    )
                                    cubicTo(
                                        liftedCenter.x + headR * 1.04f,
                                        headCenterY - headR * 0.45f,
                                        liftedCenter.x + headR * 0.96f,
                                        liftedCenter.y + radius * 0.16f,
                                        liftedCenter.x,
                                        tipY
                                    )
                                    close()
                                }
                                drawPath(
                                    path = pinPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(Color(0xFFFFFFFF), Color(0xFFE6E9F0)),
                                        startY = headCenterY - headR,
                                        endY = tipY
                                    )
                                )
                                drawPath(
                                    path = pinPath,
                                    color = Color(0xFF282C34),
                                    style = Stroke(width = (radius * 0.11f).coerceAtLeast(1.4f), join = StrokeJoin.Round)
                                )

                                // Vibrant team-colored glossy circle inside the pin bulb
                                val bulbCenter = Offset(liftedCenter.x, headCenterY)
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(pal.highlight, pal.primary, pal.dark),
                                        center = Offset(bulbCenter.x - headR * 0.22f, bulbCenter.y - headR * 0.22f),
                                        radius = headR * 0.85f
                                    ),
                                    radius = headR * 0.62f,
                                    center = bulbCenter
                                )
                                drawCircle(
                                    color = pal.dark.copy(alpha = 0.55f),
                                    radius = headR * 0.62f,
                                    center = bulbCenter,
                                    style = Stroke(width = 1.2f)
                                )
                                // Top-left glossy specular dot
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.72f),
                                    radius = headR * 0.18f,
                                    center = Offset(bulbCenter.x - headR * 0.20f, bulbCenter.y - headR * 0.22f)
                                )
                            } else {
                                // 3D Layered Pawn: Soft ambient drop shadow + tighter contact shadow
                                drawCircle(
                                    color = Color.Black.copy(alpha = 0.26f),
                                    radius = radius * 1.14f * shadowScale,
                                    center = Offset(
                                        center.x,
                                        center.y + cellPx * 0.13f + placement.liftPx * 0.28f
                                    )
                                )
                                drawCircle(
                                    color = Color.Black.copy(alpha = 0.42f),
                                    radius = radius * 0.94f * shadowScale,
                                    center = Offset(
                                        center.x,
                                        center.y + cellPx * 0.08f + placement.liftPx * 0.18f
                                    )
                                )

                                // Layer 1: Metallic/ivory outer base rim
                                drawCircle(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(Color(0xFFFFFFFF), Color(0xFFDCD6C8)),
                                        startY = liftedCenter.y - radius,
                                        endY = liftedCenter.y + radius
                                    ),
                                    radius = radius,
                                    center = liftedCenter
                                )
                                // Layer 2: Recessed dark seat bevel ring for sculpted depth
                                drawCircle(
                                    color = pal.dark,
                                    radius = radius * 0.87f,
                                    center = liftedCenter
                                )
                                // Layer 3: Rich radial-gradient jewel/neon pawn dome
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            pal.highlight,
                                            pal.primary,
                                            pal.dark
                                        ),
                                        center = Offset(liftedCenter.x - radius * 0.26f, liftedCenter.y - radius * 0.28f),
                                        radius = radius * 1.12f
                                    ),
                                    radius = radius * 0.78f,
                                    center = liftedCenter
                                )
                                // Layer 4: Subtle elevated inner cap ring
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.34f),
                                    radius = radius * 0.56f,
                                    center = Offset(liftedCenter.x, liftedCenter.y - radius * 0.04f),
                                    style = Stroke(width = radius * 0.09f)
                                )
                                // Layer 5: Crisp top-left specular gleam dot + secondary micro sparkle
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.78f),
                                    radius = radius * 0.22f,
                                    center = Offset(liftedCenter.x - radius * 0.25f, liftedCenter.y - radius * 0.26f)
                                )
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.45f),
                                    radius = radius * 0.09f,
                                    center = Offset(liftedCenter.x - radius * 0.04f, liftedCenter.y - radius * 0.38f)
                                )
                            }
                        }
                        }
                    }
                }
            }

            // Upright floating "KNOCKOUT!" badge anchored at transformed capture tile coordinates (non-interactive)
            captureImpact?.let { fx ->
            if (boardWidthPx > 0f) {
                val cell = boardWidthPx / 15f
                val p = impactProgress.value.coerceIn(0f, 1f)
                val center = transformGridOffset(
                    fx.canonicalPoint.colF,
                    fx.canonicalPoint.rowF,
                    rotationSteps,
                    cell
                )
                val badgeAlpha = when {
                    p < 0.15f -> p / 0.15f
                    p < 0.72f -> 1f
                    else -> ((1f - p) / 0.28f).coerceIn(0f, 1f)
                }
                val floatUpPx = cell * (0.55f + 0.75f * p)
                val estHalfWidthPx = with(density) { 46.dp.toPx() }
                val clampedX = (center.x - estHalfWidthPx).coerceIn(
                    8f,
                    (boardWidthPx - estHalfWidthPx * 2f - 8f).coerceAtLeast(8f)
                )
                val clampedY = (center.y - floatUpPx).coerceIn(8f, (boardWidthPx - 48f).coerceAtLeast(8f))

                Box(
                    modifier = Modifier
                        .offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
                        .alpha(badgeAlpha)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFFE11D48))
                        .border(1.5.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "KNOCKOUT!",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.6.sp
                    )
                }
            }
        }

        // Upright Live On-Board Winning Signs locked onto finished players' color yards
        if (boardWidthPx > 0f && game.finishOrder.isNotEmpty()) {
            val cell = boardWidthPx / 15f
            val yardCenters = mapOf(
                0 to (3f to 3f),
                1 to (12f to 3f),
                2 to (12f to 12f),
                3 to (3f to 12f)
            )
            val estHalfWidthPx = with(density) { 52.dp.toPx() }
            val estHalfHeightPx = with(density) { 18.dp.toPx() }

            game.finishOrder.forEachIndexed { rankIdx, finishedSeat ->
                if (rankIdx > 2) return@forEachIndexed
                val gridCenter = yardCenters[finishedSeat] ?: return@forEachIndexed
                val screenCenter = transformGridOffset(
                    u = gridCenter.first,
                    v = gridCenter.second,
                    rotationSteps = rotationSteps,
                    cell = cell
                )
                val badgeBg = when (rankIdx) {
                    0 -> Brush.horizontalGradient(listOf(Color(0xFFFFD54F), Color(0xFFF59E0B)))
                    1 -> Brush.horizontalGradient(listOf(Color(0xFFE2E8F0), Color(0xFF94A3B8)))
                    else -> Brush.horizontalGradient(listOf(Color(0xFFFDBA74), Color(0xFFB45309)))
                }
                val badgeText = when (rankIdx) {
                    0 -> "👑 #1 WINNER"
                    1 -> "🥈 #2 PLACE"
                    else -> "🥉 #3 PLACE"
                }
                val textColor = if (rankIdx <= 1) Color(0xFF1A1205) else Color.White
                val x = (screenCenter.x - estHalfWidthPx).coerceIn(
                    4f,
                    (boardWidthPx - estHalfWidthPx * 2f - 4f).coerceAtLeast(4f)
                )
                val y = (screenCenter.y - estHalfHeightPx).coerceIn(
                    4f,
                    (boardWidthPx - estHalfHeightPx * 2f - 4f).coerceAtLeast(4f)
                )

                Box(
                    modifier = Modifier
                        .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                        .clip(RoundedCornerShape(999.dp))
                        .background(badgeBg)
                        .border(
                            width = if (rankIdx == 0) 2.dp else 1.4.dp,
                            color = Color.White.copy(alpha = 0.94f),
                            shape = RoundedCornerShape(999.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = badgeText,
                        color = textColor,
                        fontSize = if (rankIdx == 0) 11.sp else 10.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.5.sp
                    )
                }
            }
        }
        }
    }
}

private fun buildCrownPath(centerX: Float, centerY: Float, radius: Float): Path {
    val w = radius * 1.15f
    val h = radius * 0.85f
    val left = centerX - w
    val right = centerX + w
    val bottom = centerY + h * 0.58f
    val top = centerY - h * 0.72f
    val midY = centerY + h * 0.04f
    return Path().apply {
        moveTo(left + w * 0.14f, bottom)
        lineTo(left, top + h * 0.25f)
        lineTo(centerX - w * 0.42f, midY)
        lineTo(centerX, top)
        lineTo(centerX + w * 0.42f, midY)
        lineTo(right, top + h * 0.25f)
        lineTo(right - w * 0.14f, bottom)
        close()
    }
}

private data class TokenVisualPlacement(
    val seat: Int,
    val tokenIdx: Int,
    val center: Offset,
    val scale: Float,
    val liftPx: Float,
    val liftFraction: Float,
    val isAnimating: Boolean
)

private fun computeTokenVisualPlacements(
    displayedTokens: Map<Int, List<Int>>,
    seatsToRender: List<Int>,
    rotationSteps: Int,
    activeHop: SingleStepHop?,
    hopProgress: Float,
    activeCaptureReturn: ActiveCaptureReturn?,
    captureReturnProgress: Float,
    cellPx: Float
): List<TokenVisualPlacement> {
    val result = ArrayList<TokenVisualPlacement>(16)

    // Group stationary tokens by canonical tile so co-located tokens arrange in an upright mini-cluster
    data class StationaryRef(val seat: Int, val tokenIdx: Int, val step: Int, val basePoint: BoardPoint)
    val groups = LinkedHashMap<String, MutableList<StationaryRef>>()

    for (seat in seatsToRender) {
        val steps = displayedTokens[seat] ?: List(LudoEngine.TOKENS_PER_SEAT) { LudoEngine.BASE_STEP }
        for (tokenIdx in 0 until LudoEngine.TOKENS_PER_SEAT) {
            val isMoving = activeHop?.seat == seat && activeHop.tokenIdx == tokenIdx
            val isCaptured = activeCaptureReturn?.seat == seat && activeCaptureReturn.tokenIdx == tokenIdx
            if (isMoving || isCaptured) continue

            val step = steps.getOrElse(tokenIdx) { LudoEngine.BASE_STEP }
            val point = LudoEngine.tokenBoardCenter(seat, tokenIdx, step)
            val key = if (step == LudoEngine.BASE_STEP) {
                "base_${seat}_$tokenIdx"
            } else {
                val coord = LudoEngine.stepToGridCoord(seat, step)
                if (coord != null) "cell_${coord.row}_${coord.col}" else "pt_${point.rowF}_${point.colF}"
            }
            groups.getOrPut(key) { mutableListOf() }
                .add(StationaryRef(seat, tokenIdx, step, point))
        }
    }

    groups.values.forEach { bucket ->
        val count = bucket.size
        val scale = when {
            count <= 1 -> 1.0f
            count == 2 -> 0.78f
            count <= 4 -> 0.68f
            else -> 0.58f
        }
        bucket.forEachIndexed { idx, ref ->
            val (tu, tv) = LudoEngine.getTokenBoardGridPosition(
                seat = ref.seat,
                tokenIndex = ref.tokenIdx,
                progress = ref.step,
                mySeatCorner = rotationSteps
            )
            val tileCenter = Offset(tu * cellPx, tv * cellPx)
            val offset = when {
                count <= 1 -> Offset.Zero
                count == 2 -> {
                    val dx = if (idx == 0) -cellPx * 0.22f else cellPx * 0.22f
                    Offset(dx, 0f)
                }
                count <= 4 -> {
                    val dx = if (idx % 2 == 0) -cellPx * 0.20f else cellPx * 0.20f
                    val dy = if (idx < 2) -cellPx * 0.20f else cellPx * 0.20f
                    Offset(dx, dy)
                }
                else -> {
                    val clusterRadius = cellPx * 0.25f
                    val angle = (2.0 * PI * idx / count) - PI / 4.0
                    Offset(
                        x = (cos(angle) * clusterRadius).toFloat(),
                        y = (sin(angle) * clusterRadius).toFloat()
                    )
                }
            }
            result.add(
                TokenVisualPlacement(
                    seat = ref.seat,
                    tokenIdx = ref.tokenIdx,
                    center = Offset(tileCenter.x + offset.x, tileCenter.y + offset.y),
                    scale = scale,
                    liftPx = 0f,
                    liftFraction = 0f,
                    isAnimating = false
                )
            )
        }
    }

    // Add actively hopping single-tile token with parabolic vertical jump arc: sin(t * PI) * 0.35f * cellPx
    activeHop?.let { hop ->
        val t = hopProgress.coerceIn(0f, 1f)
        val fromPt = LudoEngine.tokenBoardCenter(hop.seat, hop.tokenIdx, hop.fromStep)
        val toPt = LudoEngine.tokenBoardCenter(hop.seat, hop.tokenIdx, hop.toStep)
        val fromOffset = transformGridOffset(fromPt.colF, fromPt.rowF, rotationSteps, cellPx)
        val toOffset = transformGridOffset(toPt.colF, toPt.rowF, rotationSteps, cellPx)
        val x = fromOffset.x + (toOffset.x - fromOffset.x) * t
        val y = fromOffset.y + (toOffset.y - fromOffset.y) * t
        val bounce = sin(t * PI).toFloat()
        val arcHeight = if (hop.isUnlock) cellPx * 0.44f else cellPx * 0.35f
        result.add(
            TokenVisualPlacement(
                seat = hop.seat,
                tokenIdx = hop.tokenIdx,
                center = Offset(x, y),
                scale = 1.06f + 0.10f * bounce,
                liftPx = bounce * arcHeight,
                liftFraction = bounce,
                isAnimating = true
            )
        )
    }

    // Add captured opponent token smoothly sliding back to base over 320ms
    activeCaptureReturn?.let { ret ->
        val t = captureReturnProgress.coerceIn(0f, 1f)
        val fromPt = LudoEngine.tokenBoardCenter(ret.seat, ret.tokenIdx, ret.fromStep)
        val toPt = LudoEngine.tokenBoardCenter(ret.seat, ret.tokenIdx, LudoEngine.BASE_STEP)
        val fromOffset = transformGridOffset(fromPt.colF, fromPt.rowF, rotationSteps, cellPx)
        val toOffset = transformGridOffset(toPt.colF, toPt.rowF, rotationSteps, cellPx)
        val x = fromOffset.x + (toOffset.x - fromOffset.x) * t
        val y = fromOffset.y + (toOffset.y - fromOffset.y) * t
        val arc = sin(t * PI).toFloat()
        result.add(
            TokenVisualPlacement(
                seat = ret.seat,
                tokenIdx = ret.tokenIdx,
                center = Offset(x, y),
                scale = (1.0f - 0.14f * arc).coerceAtLeast(0.84f),
                liftPx = arc * cellPx * 0.40f,
                liftFraction = arc,
                isAnimating = true
            )
        )
    }

    return result
}

private fun buildStarPath(centerX: Float, centerY: Float, outerR: Float, innerR: Float): Path {
    val path = Path()
    val points = 5
    for (i in 0 until points * 2) {
        val r = if (i % 2 == 0) outerR else innerR
        val angle = (i * PI / points) - PI / 2.0
        val x = centerX + (r * cos(angle)).toFloat()
        val y = centerY + (r * sin(angle)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

private fun buildArrowPath(centerX: Float, centerY: Float, radius: Float, angleDeg: Float): Path {
    val rad = angleDeg * (PI / 180.0)
    fun rot(dx: Float, dy: Float): Offset {
        val rx = (dx * cos(rad) - dy * sin(rad)).toFloat()
        val ry = (dx * sin(rad) + dy * cos(rad)).toFloat()
        return Offset(centerX + rx, centerY + ry)
    }
    val tail = rot(-radius * 0.75f, 0f)
    val tip = rot(radius * 0.82f, 0f)
    val wing1 = rot(radius * 0.15f, -radius * 0.58f)
    val wing2 = rot(radius * 0.15f, radius * 0.58f)
    return Path().apply {
        moveTo(tail.x, tail.y)
        lineTo(tip.x, tip.y)
        moveTo(wing1.x, wing1.y)
        lineTo(tip.x, tip.y)
        lineTo(wing2.x, wing2.y)
    }
}

/**
 * Crisp custom-drawn mini 4-color Ludo board/dice emblem for the Chats Hub Top App Bar.
 */
@Composable
fun LudoTopBarEmblem(
    hasActiveRoom: Boolean,
    size: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "ludo_emblem_glow")
    val glowAlpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_alpha"
    )

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val gap = w * 0.08f
        val quad = (w - gap * 3f) / 2f
        val corner = CornerRadius(w * 0.14f, w * 0.14f)

        if (hasActiveRoom) {
            drawCircle(
                color = LudoSeat.GREEN.color.copy(alpha = glowAlpha * 0.42f),
                radius = w * 0.64f,
                center = Offset(w / 2f, h / 2f)
            )
        }

        // 4 quadrant board squares (Red, Green, Blue, Yellow)
        drawRoundRect(
            color = LudoSeat.RED.color,
            topLeft = Offset(gap, gap),
            size = Size(quad, quad),
            cornerRadius = corner
        )
        drawRoundRect(
            color = LudoSeat.GREEN.color,
            topLeft = Offset(gap * 2f + quad, gap),
            size = Size(quad, quad),
            cornerRadius = corner
        )
        drawRoundRect(
            color = LudoSeat.BLUE.color,
            topLeft = Offset(gap, gap * 2f + quad),
            size = Size(quad, quad),
            cornerRadius = corner
        )
        drawRoundRect(
            color = LudoSeat.YELLOW.color,
            topLeft = Offset(gap * 2f + quad, gap * 2f + quad),
            size = Size(quad, quad),
            cornerRadius = corner
        )

        // Crisp center dice diamond
        val cx = w / 2f
        val cy = h / 2f
        val dr = w * 0.18f
        val diamond = Path().apply {
            moveTo(cx, cy - dr)
            lineTo(cx + dr, cy)
            lineTo(cx, cy + dr)
            lineTo(cx - dr, cy)
            close()
        }
        drawPath(diamond, color = Color.White)
        drawCircle(color = Color(0xFF121218), radius = w * 0.055f, center = Offset(cx, cy))

        // Live active room indicator dot
        if (hasActiveRoom) {
            drawCircle(
                color = Color(0xFF0B0B0E),
                radius = w * 0.17f,
                center = Offset(w * 0.88f, h * 0.14f)
            )
            drawCircle(
                color = LudoSeat.GREEN.color,
                radius = w * 0.12f,
                center = Offset(w * 0.88f, h * 0.14f)
            )
        }
    }
}
