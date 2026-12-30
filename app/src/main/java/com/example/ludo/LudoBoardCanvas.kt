package com.example.ludo

import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.unit.Dp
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
import com.example.games.rememberContactSquashState
import com.example.games.resolveGameContactPrecedence
import com.example.ui.theme.LocalReducedMotion
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

internal const val LUDO_HOP_DURATION_MS: Int = 275
internal const val LUDO_HOP_CADENCE_MS: Long = 45L
internal const val LUDO_AI_HOP_DURATION_MS: Int = 145
internal const val LUDO_AI_HOP_CADENCE_MS: Long = 15L
internal const val LUDO_UNLOCK_HOP_MS: Int = 275
internal const val LUDO_AI_UNLOCK_HOP_MS: Int = 175
internal const val LUDO_HOME_HOP_MS: Int = 280
internal const val LUDO_AI_HOME_HOP_MS: Int = 190
internal const val LUDO_CAPTURE_IMPACT_PAUSE_MS: Long = 120L
internal const val LUDO_CAPTURE_RETURN_MS: Int = 420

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

private data class ActiveStompToken(
    val seat: Int,
    val tokenIdx: Int
)

private data class CaptureSparkSpec(
    val angleRad: Float,
    val speedMul: Float,
    val sizeMul: Float,
    val isGold: Boolean,
    val isShard: Boolean
)

private data class CaptureImpactFx(
    val canonicalPoint: BoardPoint,
    val accentColor: Color,
    val sparks: List<CaptureSparkSpec>
)

private data class TransformedRect(
    val topLeft: Offset,
    val size: Size
)

private fun buildCaptureSparks(seed: Long): List<CaptureSparkSpec> {
    val count = 14
    return List(count) { idx ->
        val baseAngle = (2.0 * PI * idx / count)
        val jitter = ((((seed * 31L + idx * 17L) % 100L) / 100.0) - 0.5) * 0.24
        val speedMul = 0.72f + ((((seed + idx * 23L) % 100L).toFloat() / 100f) * 0.72f)
        val sizeMul = 0.72f + ((((seed + idx * 13L) % 100L).toFloat() / 100f) * 0.56f)
        CaptureSparkSpec(
            angleRad = (baseAngle + jitter).toFloat(),
            speedMul = speedMul,
            sizeMul = sizeMul,
            isGold = idx % 3 == 0,
            isShard = idx % 2 == 0
        )
    }
}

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
    val (tx, ty) = LudoEngine.boardPointToScreenCenter(
        colF = u,
        rowF = v,
        boardSizePx = cell * 15f,
        seatRotationDeg = rotationSteps.mod(4) * 90
    )
    return Offset(tx, ty)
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
 * Evaluates victim flight scale along Stage C tumbling retreat:
 * 1.0f -> 1.15f (early launch) -> 0.78f (late descent) -> 1.0f (nest arrival).
 */
private fun evaluateRetreatScale(t: Float): Float {
    val clamped = t.coerceIn(0f, 1f)
    return when {
        clamped < 0.25f -> 1.0f + 0.15f * (clamped / 0.25f)
        clamped < 0.80f -> 1.15f - 0.37f * ((clamped - 0.25f) / 0.55f)
        else -> 0.78f + 0.22f * ((clamped - 0.80f) / 0.20f)
    }
}

/**
 * Evaluates attacker victorious stomp squash-and-pop over 220ms:
 * 1.0f -> 1.24f -> 0.90f -> 1.0f.
 */
private fun evaluateStompScales(p: Float): Pair<Float, Float> {
    val t = p.coerceIn(0f, 1f)
    val sx = when {
        t < 0.34f -> 1.0f + 0.24f * (t / 0.34f)
        t < 0.68f -> 1.24f - 0.34f * ((t - 0.34f) / 0.34f)
        else -> 0.90f + 0.10f * ((t - 0.68f) / 0.32f)
    }
    val sy = when {
        t < 0.34f -> 1.0f + 0.22f * (t / 0.34f)
        t < 0.68f -> 1.22f - 0.34f * ((t - 0.34f) / 0.34f)
        else -> 0.88f + 0.12f * ((t - 0.68f) / 0.32f)
    }
    return sx to sy
}

/**
 * Evaluates victim crisp landing squash bounce inside its yard nest over 130ms.
 */
private fun evaluateNestBounceScales(p: Float): Pair<Float, Float> {
    val t = p.coerceIn(0f, 1f)
    val wave = sin(t * PI).toFloat() * (1f - t * 0.45f)
    return (1.0f + 0.20f * wave) to (1.0f - 0.18f * wave)
}

private class LudoDynamicDrawScratch {
    val previewArcPath = Path()
    val cornerRadiusSmall = CornerRadius(12f, 12f)
    private var cachedCornerCell = -1f
    private var cachedStrokeCell = -1f
    private var cachedCornerRadius = CornerRadius(12f, 12f)
    private var impactOuterStroke = Stroke(width = 3f)
    private var impactInnerStroke = Stroke(width = 2f)
    private var homeOuterStroke = Stroke(width = 3f)
    private var homeInnerStroke = Stroke(width = 2f)
    private var nearHomeStroke = Stroke(width = 2f)
    private var previewArcStroke = Stroke(
        width = 4f,
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
    )
    private var previewRingStroke = Stroke(width = 3f)

    fun leftYardCornerRadius(cell: Float): CornerRadius {
        if (abs(cachedCornerCell - cell) > 0.25f) {
            cachedCornerCell = cell
            cachedCornerRadius = CornerRadius(cell * 0.25f, cell * 0.25f)
        }
        return cachedCornerRadius
    }

    fun impactOuterStroke(width: Float): Stroke {
        val q = (width * 2f).roundToInt() * 0.5f
        if (abs(impactOuterStroke.width - q) >= 0.5f) {
            impactOuterStroke = Stroke(width = q.coerceAtLeast(1f))
        }
        return impactOuterStroke
    }

    fun impactInnerStroke(width: Float): Stroke {
        val q = (width * 2f).roundToInt() * 0.5f
        if (abs(impactInnerStroke.width - q) >= 0.5f) {
            impactInnerStroke = Stroke(width = q.coerceAtLeast(1f))
        }
        return impactInnerStroke
    }

    fun homeOuterStroke(width: Float): Stroke {
        val q = (width * 2f).roundToInt() * 0.5f
        if (abs(homeOuterStroke.width - q) >= 0.5f) {
            homeOuterStroke = Stroke(width = q.coerceAtLeast(1f))
        }
        return homeOuterStroke
    }

    fun homeInnerStroke(width: Float): Stroke {
        val q = (width * 2f).roundToInt() * 0.5f
        if (abs(homeInnerStroke.width - q) >= 0.5f) {
            homeInnerStroke = Stroke(width = q.coerceAtLeast(1f))
        }
        return homeInnerStroke
    }

    fun ensureCellStrokes(cell: Float) {
        if (abs(cachedStrokeCell - cell) > 0.5f) {
            cachedStrokeCell = cell
            nearHomeStroke = Stroke(width = (cell * 0.055f).coerceAtLeast(1f))
            previewArcStroke = Stroke(
                width = (cell * 0.11f).coerceAtLeast(2.5f),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(cell * 0.26f, cell * 0.16f), 0f)
            )
            previewRingStroke = Stroke(width = (cell * 0.09f).coerceAtLeast(2f))
        }
    }

    fun nearHomeStroke(cell: Float): Stroke {
        ensureCellStrokes(cell)
        return nearHomeStroke
    }

    fun previewArcStroke(cell: Float): Stroke {
        ensureCellStrokes(cell)
        return previewArcStroke
    }

    fun previewRingStroke(cell: Float): Stroke {
        ensureCellStrokes(cell)
        return previewRingStroke
    }
}

private val cbStrokeCache = mutableMapOf<Int, Stroke>()

private fun cachedCbStroke(width: Float): Stroke {
    val key = (width.coerceAtLeast(0.75f) * 4f).roundToInt()
    return cbStrokeCache.getOrPut(key) {
        if (cbStrokeCache.size > 24) cbStrokeCache.clear()
        Stroke(width = key / 4f)
    }
}

/**
 * High-performance offscreen-cached 15x15 Ludo board with per-player local perspective,
 * decoupled tile-by-tile hop animation, dramatic 3-stage capture ("cut") choreography,
 * and sculpted 3D tabletop pawns across all 4 board themes.
 */
@Composable
fun LudoBoardCanvas(
    game: LudoGameState,
    activeSeats: List<Int>,
    leftSeats: Set<Int> = emptySet(),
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
    val rotationSteps = mySeatCorner.mod(4)
    val effectiveMoveSeat = if (mySeat != null) {
        LudoEngine.effectiveControllableSeat(game.tokens, mySeat, game.finishOrder, rules, isSixPlayer = false)
    } else null
    var previewTokenIdx by remember(game.seq, game.diceValue, effectiveMoveSeat, isMyMovePhase, twoTapConfirm) {
        mutableStateOf<Int?>(null)
    }
    var ambiguousTokens by remember(game.seq, game.diceValue, effectiveMoveSeat, isMyMovePhase) {
        mutableStateOf<List<LudoTapCandidate>>(emptyList())
    }

    LaunchedEffect(context) {
        GameSoundEngine.warmUp(context)
        GameHaptics.warmUp(context)
    }

    // Smooth pulse, slow ring rotation & 1.8s gemstone sheen sweep (paused cleanly while chat sheet open or reduced motion)
    val pulseProgress: androidx.compose.runtime.State<Float>
    val ringRotationDeg: androidx.compose.runtime.State<Float>
    val shimmerProgress: androidx.compose.runtime.State<Float>
    if (pauseIdleAnimations || reducedMotion) {
        pulseProgress = remember { mutableStateOf(0.5f) }
        ringRotationDeg = remember { mutableStateOf(0f) }
        shimmerProgress = remember { mutableStateOf(1f) }
    } else {
        val pulseTransition = rememberInfiniteTransition(label = "ludo_token_pulse")
        pulseProgress = pulseTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 920, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "movable_pulse"
        )
        ringRotationDeg = pulseTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2_800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "movable_ring_spin"
        )
        shimmerProgress = pulseTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1_800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "classic_arena_shimmer"
        )
    }

    val serverTokens = remember(game.tokens) { snapshotTokensMap(game) }
    val tokenPositionsSignature = remember(serverTokens) {
        (0..3).joinToString("|") { seat ->
            "$seat:${serverTokens[seat]?.joinToString(",") ?: "-1,-1,-1,-1"}"
        }
    }
    val canonicalActionSeq = maxOf(game.seq, game.actionSeq)
    val animScope = rememberCoroutineScope()
    androidx.compose.runtime.DisposableEffect(roomKey) { onDispose { onMotionChanged(false) } }

    // Decoupled visual token positions + per-step hop & 3-stage capture animation states keyed per room/match
    var displayedTokens by remember(roomKey) { mutableStateOf(serverTokens) }
    var committedTargetTokens by remember(roomKey) { mutableStateOf(serverTokens) }
    var lastAnimatedSeq by remember(roomKey) { mutableLongStateOf(game.lastAction.seq) }
    var seededRoom by remember(roomKey) { mutableStateOf(false) }
    var activeHop by remember(roomKey) { mutableStateOf<SingleStepHop?>(null) }
    var activeCaptureReturn by remember(roomKey) { mutableStateOf<ActiveCaptureReturn?>(null) }
    var activeVictimFlash by remember(roomKey) { mutableStateOf<ActiveStompToken?>(null) }
    var activeAttackerStomp by remember(roomKey) { mutableStateOf<ActiveStompToken?>(null) }
    var activeVictimBounce by remember(roomKey) { mutableStateOf<ActiveStompToken?>(null) }
    var captureImpact by remember(roomKey) { mutableStateOf<CaptureImpactFx?>(null) }
    var homeBurstActive by remember(roomKey) { mutableStateOf(false) }
    var homeBurstAccent by remember(roomKey) { mutableStateOf(Color(0xFFFFD54F)) }
    var hopJob by remember(roomKey) { mutableStateOf<Job?>(null) }
    var homeBurstJob by remember(roomKey) { mutableStateOf<Job?>(null) }

    val hopProgress = remember { Animatable(1f) }
    val captureReturnProgress = remember { Animatable(1f) }
    val impactProgress = remember { Animatable(1f) }
    val boardShakeProgress = remember { Animatable(1f) }
    val boardZoom = remember { Animatable(1f) }
    var punchOrigin by remember { mutableStateOf(TransformOrigin(0.5f, 0.5f)) }
    val attackerStompProgress = remember { Animatable(1f) }
    val victimFlashProgress = remember { Animatable(1f) }
    val victimBounceProgress = remember { Animatable(1f) }
    val homeBurstProgress = remember { Animatable(1f) }
    val contactSquash = rememberContactSquashState(roomKey)
    var contactSquashToken by remember(roomKey) { mutableStateOf<ActiveStompToken?>(null) }

    val latestServerTokens by rememberUpdatedState(serverTokens)
    val latestGameState by rememberUpdatedState(game)
    val latestOnTokenTapped by rememberUpdatedState(onTokenTapped)
    val latestDiceTumbleUntilMs by rememberUpdatedState(diceTumbleUntilElapsedMs)
    val latestOptimisticMoveKey by rememberUpdatedState(optimisticMoveKey)
    var lastLocallyAnimatedMoveKey by remember(roomKey) { mutableStateOf("") }

    fun originForSeat(seat: Int): FeedbackOrigin {
        val local = mySeat
        return if (local != null && seat == local) FeedbackOrigin.LOCAL else FeedbackOrigin.REMOTE
    }

    fun triggerHomeCameraPunch() {
        // Section 7: Keep board static on landings. No shake or flash.
    }

    suspend fun runCaptureChoreography(
        attackerSeat: Int,
        attackerTokenIdx: Int,
        impactStep: Int,
        victimSeat: Int,
        victimTokenIdx: Int,
        victimFromStep: Int,
        sparkSeed: Long,
        onVictimLanded: () -> Unit
    ) {
        // Capture replaces normal landing sound: HEAVY + H3 (or REMOTE .45 / H0).
        // Captured pawn fades to .25 while shrinking to .88 in 125 ms, then returns to base. Board stays static.
        val origin = originForSeat(attackerSeat)
        GameSoundEngine.play(GameSoundEngine.GameSfxCue.TOKEN_CAPTURE, isRemote = origin != FeedbackOrigin.LOCAL)
        if (origin == FeedbackOrigin.LOCAL) GameHaptics.onMajorEvent(latestView)
        contactSquashToken = ActiveStompToken(attackerSeat, attackerTokenIdx)
        contactSquash.pulse()

        if (reducedMotion) {
            onVictimLanded()
            return
        }

        val impactPt = LudoEngine.tokenBoardCenter(attackerSeat, attackerTokenIdx, impactStep)
        captureImpact = CaptureImpactFx(
            canonicalPoint = impactPt,
            accentColor = Color(0xFFFF4D5A),
            sparks = buildCaptureSparks(sparkSeed)
        )
        activeVictimFlash = ActiveStompToken(victimSeat, victimTokenIdx)
        impactProgress.snapTo(0f)
        victimFlashProgress.snapTo(0f)
        captureReturnProgress.snapTo(0f)
        victimBounceProgress.snapTo(1f)

        coroutineScope {
            launch {
                impactProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                )
            }
            // 120 ms impact pause (fade to 0.25 alpha & shrink to 0.88 scale) before smooth 420ms arc glide to yard
            launch {
                victimFlashProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = LUDO_CAPTURE_IMPACT_PAUSE_MS.toInt(), easing = FastOutSlowInEasing)
                )
                activeVictimFlash = null
                activeCaptureReturn = ActiveCaptureReturn(
                    seat = victimSeat,
                    tokenIdx = victimTokenIdx,
                    fromStep = victimFromStep
                )
                captureReturnProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = LUDO_CAPTURE_RETURN_MS, easing = FastOutSlowInEasing)
                )
                onVictimLanded()
                activeCaptureReturn = null
            }
        }
        captureImpact = null
        activeAttackerStomp = null
        activeVictimFlash = null
        activeVictimBounce = null
    }

    // Keyed ONLY on roomKey + actionSeq + tokenPositionsSignature (NEVER on timer ticks!)
    LaunchedEffect(roomKey, canonicalActionSeq, tokenPositionsSignature) {
        val targetTokens = latestServerTokens
        val action = latestGameState.lastAction
        val phase = latestGameState.phase

        if (!seededRoom) {
            seededRoom = true
            displayedTokens = targetTokens
            committedTargetTokens = targetTokens
            lastAnimatedSeq = action.seq
            FeedbackManager.initializeRoomRevision(roomKey, action.seq)
            return@LaunchedEffect
        }

        val isRoomReset = action.seq < lastAnimatedSeq
        if (isRoomReset) {
            FeedbackManager.resetRoomRevision(roomKey)
            lastAnimatedSeq = 0L
        }

        val optKey = latestOptimisticMoveKey
        if (!optKey.isNullOrBlank() &&
            optKey == lastLocallyAnimatedMoveKey &&
            targetTokens == committedTargetTokens
        ) {
            if (action.seq > lastAnimatedSeq) {
                lastAnimatedSeq = action.seq
            }
            return@LaunchedEffect
        }

        if (targetTokens == displayedTokens && targetTokens == committedTargetTokens) {
            if (action.seq > lastAnimatedSeq) {
                lastAnimatedSeq = action.seq
            }
            return@LaunchedEffect
        }

        if (targetTokens == committedTargetTokens && hopJob?.isActive == true) {
            if (action.seq > lastAnimatedSeq) {
                lastAnimatedSeq = action.seq
            }
            return@LaunchedEffect
        }
        if (!optKey.isNullOrBlank()) {
            lastLocallyAnimatedMoveKey = optKey
        }

        val previousHopJob = hopJob
        if (isRoomReset) {
            previousHopJob?.cancel()
            displayedTokens = committedTargetTokens
            activeHop = null
            activeCaptureReturn = null
            activeVictimFlash = null
            activeAttackerStomp = null
            activeVictimBounce = null
            captureImpact = null
            boardShakeProgress.snapTo(1f)
        }
        val startingTokens = if (!isRoomReset && previousHopJob?.isActive == true) {
            committedTargetTokens
        } else {
            displayedTokens
        }
        committedTargetTokens = targetTokens

        onMotionChanged(true)
        lateinit var launchedJob: Job
        launchedJob = animScope.launch {
            if (!isRoomReset && previousHopJob?.isActive == true) {
                previousHopJob.join()
                onMotionChanged(true)
            }
            try {
                val isCanonicalMoveAction = action.seq > lastAnimatedSeq &&
                    (action.type == LudoActionType.MOVE || action.type == LudoActionType.CAPTURE) &&
                    action.seat in 0..3 &&
                    action.tokenIdx in 0..3 &&
                    action.fromStep != action.toStep

                if (isCanonicalMoveAction) {
                    lastAnimatedSeq = action.seq
                    val moveOrigin = originForSeat(action.seat)
                    val isCapture = action.type == LudoActionType.CAPTURE &&
                        action.capturedSeat in 0..3 &&
                        action.capturedTokenIdx in 0..3
                    val landedGlobal = LudoEngine.toGlobalOuterIndex(action.seat, action.toStep)
                    val isSafeStar = !isCapture && landedGlobal != null && landedGlobal in LudoEngine.STAR_GLOBAL_INDICES
                    val isHomeArrival = !isCapture && action.toStep == LudoEngine.HOME_STEP
                    val isUnlock = action.fromStep == LudoEngine.BASE_STEP && action.toStep == LudoEngine.START_STEP

                    if (reducedMotion) {
                        displayedTokens = targetTokens
                        activeHop = null
                        val resolved = resolveGameContactPrecedence(
                            isCapture = isCapture,
                            isHomeReached = isHomeArrival && phase != LudoGamePhase.FINISHED,
                            isSpecialLanding = isUnlock || isSafeStar,
                            isRoutineLanding = !isCapture && !isHomeArrival && !isUnlock && !isSafeStar,
                            origin = moveOrigin
                        )
                        if (resolved != null) {
                            FeedbackManager.dispatch(
                                FeedbackEvent(
                                    id = "ludo_reduced_${action.seq}",
                                    kind = resolved.eventKind,
                                    origin = resolved.origin,
                                    roomId = roomKey,
                                    revision = action.seq
                                )
                            )
                        }
                        return@launch
                    }

                    // Wait briefly for any active dice tumble to finish before hopping (never stall local optimistic taps!)
                    val waitForDiceMs = if (moveOrigin == FeedbackOrigin.LOCAL && !optKey.isNullOrBlank()) {
                        0L
                    } else {
                        (latestDiceTumbleUntilMs - android.os.SystemClock.elapsedRealtime())
                            .coerceIn(0L, 480L)
                    }
                    if (waitForDiceMs > 0L) {
                        kotlinx.coroutines.delay(waitForDiceMs)
                    }

                    // Stage A — Hold Until Contact: freeze victim on victimOld while attacker hops tile-by-tile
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

                    // 1. Animate attacker: high-arc yard unlock (270ms/14dp) OR smooth weighty tile hops (210ms + 22ms cadence)
                    val isSeatOfflineAi = action.seat in offlineAiSeats
                    val unlockDurationMs = if (isSeatOfflineAi) LUDO_AI_UNLOCK_HOP_MS else LUDO_UNLOCK_HOP_MS
                    val hopDurationMs = if (isSeatOfflineAi) LUDO_AI_HOP_DURATION_MS else LUDO_HOP_DURATION_MS
                    val hopCadenceMs = if (isSeatOfflineAi) LUDO_AI_HOP_CADENCE_MS else LUDO_HOP_CADENCE_MS
                    val homeHopDurationMs = if (isSeatOfflineAi) LUDO_AI_HOME_HOP_MS else LUDO_HOME_HOP_MS
                    if (isUnlock) {
                        activeHop = SingleStepHop(
                            seat = action.seat,
                            tokenIdx = action.tokenIdx,
                            fromStep = LudoEngine.BASE_STEP,
                            toStep = LudoEngine.START_STEP,
                            isUnlock = true
                        )
                        hopProgress.snapTo(0f)
                        GameSoundEngine.playTokenHop(0, isRemote = moveOrigin != FeedbackOrigin.LOCAL)
                        if (moveOrigin == FeedbackOrigin.LOCAL) GameHaptics.onTileHop(latestView)
                        hopProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = unlockDurationMs, easing = FastOutSlowInEasing)
                        )
                        workingTokens = updateDisplayedTokenStep(
                            workingTokens,
                            action.seat,
                            action.tokenIdx,
                            LudoEngine.START_STEP
                        )
                        displayedTokens = workingTokens
                        activeHop = null
                        contactSquashToken = ActiveStompToken(action.seat, action.tokenIdx)
                        contactSquash.pulse()
                        if (moveOrigin == FeedbackOrigin.LOCAL) GameHaptics.onMajorEvent(latestView)
                    } else {
                        val path = LudoEngine.computeStepPath(action.fromStep, action.toStep)
                        val totalHops = (path.size - 1).coerceAtLeast(1)
                        for (hopIdx in 0 until totalHops) {
                            val stepFrom = path[hopIdx]
                            val stepTo = path[hopIdx + 1]
                            val isFinalHop = hopIdx == totalHops - 1
                            val stepDurationMs = if (isFinalHop && stepTo == LudoEngine.HOME_STEP) {
                                homeHopDurationMs
                            } else {
                                hopDurationMs
                            }
                            activeHop = SingleStepHop(
                                seat = action.seat,
                                tokenIdx = action.tokenIdx,
                                fromStep = stepFrom,
                                toStep = stepTo,
                                isUnlock = false
                            )
                            hopProgress.snapTo(0f)
                            GameSoundEngine.playTokenHop(hopIdx, isRemote = moveOrigin != FeedbackOrigin.LOCAL)
                            if (moveOrigin == FeedbackOrigin.LOCAL) GameHaptics.onTileHop(latestView)
                            hopProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = stepDurationMs, easing = FastOutSlowInEasing)
                            )
                            workingTokens = updateDisplayedTokenStep(
                                workingTokens,
                                action.seat,
                                action.tokenIdx,
                                stepTo
                            )
                            displayedTokens = workingTokens
                            // Tactile 22ms landing cadence between hops
                            if (!isFinalHop) {
                                delay(hopCadenceMs)
                            }
                        }
                        activeHop = null
                    }

                    // 2. Final landing resolution (capture > home > safe star > ordinary landing)
                    if (isCapture) {
                        runCaptureChoreography(
                            attackerSeat = action.seat,
                            attackerTokenIdx = action.tokenIdx,
                            impactStep = action.toStep,
                            victimSeat = action.capturedSeat,
                            victimTokenIdx = action.capturedTokenIdx,
                            victimFromStep = capturedFromStep,
                            sparkSeed = action.seq.coerceAtLeast(1L),
                            onVictimLanded = {
                                workingTokens = updateDisplayedTokenStep(
                                    workingTokens,
                                    action.capturedSeat,
                                    action.capturedTokenIdx,
                                    LudoEngine.BASE_STEP
                                )
                                displayedTokens = workingTokens
                            }
                        )
                    } else if (isHomeArrival) {
                        contactSquashToken = ActiveStompToken(action.seat, action.tokenIdx)
                        contactSquash.pulse()
                        if (phase != LudoGamePhase.FINISHED) {
                            GameSoundEngine.play(GameSoundEngine.GameSfxCue.TOKEN_HOME, isRemote = moveOrigin != FeedbackOrigin.LOCAL)
                            if (moveOrigin == FeedbackOrigin.LOCAL) GameHaptics.onMajorEvent(latestView)
                        }
                        homeBurstAccent = boardTheme.seatPalette(action.seat).primary
                        homeBurstJob?.cancel()
                        homeBurstJob = animScope.launch {
                            homeBurstActive = true
                            homeBurstProgress.snapTo(0f)
                            homeBurstProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
                            )
                            homeBurstActive = false
                        }
                    } else if (isSafeStar) {
                        contactSquashToken = ActiveStompToken(action.seat, action.tokenIdx)
                        contactSquash.pulse()
                        if (moveOrigin == FeedbackOrigin.LOCAL) GameHaptics.onLineOrMove(latestView)
                    } else if (!isUnlock) {
                        contactSquashToken = ActiveStompToken(action.seat, action.tokenIdx)
                        contactSquash.pulse()
                        if (moveOrigin == FeedbackOrigin.LOCAL) GameHaptics.onLineOrMove(latestView)
                    }
                } else {
                    // Fallback diff animation (handles compacted updates while still staging forward moves BEFORE captures)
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
                    val forwardDiffs = diffs.filter { (_, _, r) -> r.second > r.first }
                    val captureDiffs = diffs.filter { (_, _, r) ->
                        r.first >= LudoEngine.START_STEP && r.second == LudoEngine.BASE_STEP
                    }

                    // Keep victims frozen on oldS while forward attacker hops
                    var working = startingTokens
                    for ((seat, idx, range) in forwardDiffs) {
                        val (oldS, newS) = range
                        val isCapturer = captureDiffs.isNotEmpty()
                            val seatOrigin = originForSeat(seat)
                            val fbIsAi = seat in offlineAiSeats
                            val fbUnlockMs = if (fbIsAi) LUDO_AI_UNLOCK_HOP_MS else LUDO_UNLOCK_HOP_MS
                            val fbHopMs = if (fbIsAi) LUDO_AI_HOP_DURATION_MS else LUDO_HOP_DURATION_MS
                            val fbCadenceMs = if (fbIsAi) LUDO_AI_HOP_CADENCE_MS else LUDO_HOP_CADENCE_MS
                            val fbHomeMs = if (fbIsAi) LUDO_AI_HOME_HOP_MS else LUDO_HOME_HOP_MS
                            if (oldS == LudoEngine.BASE_STEP && newS == LudoEngine.START_STEP) {
                                activeHop = SingleStepHop(seat, idx, oldS, newS, isUnlock = true)
                                hopProgress.snapTo(0f)
                                if (!reducedMotion) {
                                    GameSoundEngine.playTokenHop(0, isRemote = seatOrigin != FeedbackOrigin.LOCAL)
                                    if (seatOrigin == FeedbackOrigin.LOCAL) GameHaptics.onTileHop(latestView)
                                    hopProgress.animateTo(1f, tween(durationMillis = fbUnlockMs, easing = FastOutSlowInEasing))
                                }
                                working = updateDisplayedTokenStep(working, seat, idx, newS)
                                displayedTokens = working
                                activeHop = null
                                contactSquashToken = ActiveStompToken(seat, idx)
                                contactSquash.pulse()
                                if (seatOrigin == FeedbackOrigin.LOCAL) GameHaptics.onMajorEvent(latestView)
                            } else if ((oldS == LudoEngine.BASE_STEP && newS in (LudoEngine.START_STEP + 1)..12) ||
                                (oldS >= LudoEngine.START_STEP && newS > oldS && (newS - oldS) <= 12)
                            ) {
                                val hopStart = if (oldS == LudoEngine.BASE_STEP) LudoEngine.START_STEP else oldS
                                if (!reducedMotion) {
                                    if (oldS == LudoEngine.BASE_STEP) {
                                        activeHop = SingleStepHop(seat, idx, oldS, LudoEngine.START_STEP, isUnlock = true)
                                        hopProgress.snapTo(0f)
                                        GameSoundEngine.playTokenHop(0, isRemote = seatOrigin != FeedbackOrigin.LOCAL)
                                        if (seatOrigin == FeedbackOrigin.LOCAL) GameHaptics.onTileHop(latestView)
                                        hopProgress.animateTo(1f, tween(durationMillis = fbUnlockMs, easing = FastOutSlowInEasing))
                                        working = updateDisplayedTokenStep(working, seat, idx, LudoEngine.START_STEP)
                                        displayedTokens = working
                                        delay(fbCadenceMs)
                                    }
                                    for (s in hopStart until newS) {
                                        val fbHopIdx = s - hopStart
                                        val isFinalFallbackHop = s == newS - 1
                                        val stepMs = if (isFinalFallbackHop && s + 1 == LudoEngine.HOME_STEP) {
                                            fbHomeMs
                                        } else {
                                            fbHopMs
                                        }
                                        activeHop = SingleStepHop(seat, idx, s, s + 1, isUnlock = false)
                                        hopProgress.snapTo(0f)
                                        GameSoundEngine.playTokenHop(fbHopIdx, isRemote = seatOrigin != FeedbackOrigin.LOCAL)
                                        if (seatOrigin == FeedbackOrigin.LOCAL) GameHaptics.onTileHop(latestView)
                                        hopProgress.animateTo(
                                            targetValue = 1f,
                                            animationSpec = tween(durationMillis = stepMs, easing = FastOutSlowInEasing)
                                        )
                                        working = updateDisplayedTokenStep(working, seat, idx, s + 1)
                                        displayedTokens = working
                                        if (!isFinalFallbackHop) {
                                            delay(fbCadenceMs)
                                        }
                                    }
                                    activeHop = null
                                } else {
                                    working = updateDisplayedTokenStep(working, seat, idx, newS)
                                    displayedTokens = working
                                }
                                if (newS == LudoEngine.HOME_STEP) {
                                    contactSquashToken = ActiveStompToken(seat, idx)
                                    contactSquash.pulse()
                                    if (phase != LudoGamePhase.FINISHED) {
                                        GameSoundEngine.play(GameSoundEngine.GameSfxCue.TOKEN_HOME, isRemote = seatOrigin != FeedbackOrigin.LOCAL)
                                        if (seatOrigin == FeedbackOrigin.LOCAL) GameHaptics.onMajorEvent(latestView)
                                    }
                                    homeBurstAccent = boardTheme.seatPalette(seat).primary
                                    homeBurstJob?.cancel()
                                    homeBurstJob = animScope.launch {
                                        homeBurstActive = true
                                        homeBurstProgress.snapTo(0f)
                                        homeBurstProgress.animateTo(
                                            targetValue = 1f,
                                            animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
                                        )
                                        homeBurstActive = false
                                    }
                                } else if (!isCapturer) {
                                    contactSquashToken = ActiveStompToken(seat, idx)
                                    contactSquash.pulse()
                                    if (seatOrigin == FeedbackOrigin.LOCAL) GameHaptics.onLineOrMove(latestView)
                                }
                            }
                    }

                    val primaryAttacker = forwardDiffs.firstOrNull()
                    for ((vSeat, vIdx, vRange) in captureDiffs) {
                        val (vOldS, _) = vRange
                        val atkSeat = primaryAttacker?.first ?: vSeat
                        val atkIdx = primaryAttacker?.second ?: vIdx
                        val impactStep = primaryAttacker?.third?.second ?: vOldS
                        runCaptureChoreography(
                            attackerSeat = atkSeat,
                            attackerTokenIdx = atkIdx,
                            impactStep = impactStep,
                            victimSeat = vSeat,
                            victimTokenIdx = vIdx,
                            victimFromStep = vOldS,
                            sparkSeed = canonicalActionSeq + vSeat * 7L + vIdx,
                            onVictimLanded = {
                                working = updateDisplayedTokenStep(working, vSeat, vIdx, LudoEngine.BASE_STEP)
                                displayedTokens = working
                            }
                        )
                    }
                    if (action.seq > lastAnimatedSeq) {
                        lastAnimatedSeq = action.seq
                    }
                }
            } finally {
                // A superseded hop must not clear onMotionChanged while a chained hop is active.
                if (coroutineContext.isActive) {
                    if (hopJob == launchedJob) {
                        onMotionChanged(false)
                    }
                    displayedTokens = targetTokens
                    activeHop = null
                    activeCaptureReturn = null
                    activeVictimFlash = null
                    activeAttackerStomp = null
                    activeVictimBounce = null
                    captureImpact = null
                    boardShakeProgress.snapTo(1f)
                }
            }
        }
        hopJob = launchedJob
    }

    val isClassicArena = boardTheme == LudoBoardTheme.CLASSIC_ARENA
    val outerFrameShape = RoundedCornerShape(if (isClassicArena) 5.dp else 18.dp)
    val innerBoardShape = RoundedCornerShape(if (isClassicArena) 3.dp else 12.dp)
    val seatsToRender = remember(activeSeats, leftSeats) {
        val base = if (activeSeats.isEmpty()) listOf(0, 1, 2, 3) else activeSeats
        base.filter { it in 0..3 && it !in leftSeats }.sorted()
    }
    val validSet = remember(validTokenIndices) { validTokenIndices.toSet() }
    // NEVER lock taps behind local hop animation flags — ViewModel's isInputLocked is the sole input gate!
    val canSelectToken = isMyMovePhase && !isInputLocked && mySeat != null && validSet.isNotEmpty()
    val shakePeakPx = with(density) { 5.dp.toPx() }

    // Elevated Tabletop Bezel Frame with clipped Micro-Camera Punch + damped micro-shake in GPU graphicsLayer
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clipToBounds()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val zoom = boardZoom.value
                    scaleX = zoom
                    scaleY = zoom
                    transformOrigin = punchOrigin
                    val sp = boardShakeProgress.value
                    if (sp < 1f) {
                        val decay = exp(-sp * 4.6f) * (1f - sp)
                        translationX = sin(sp * 6.5 * PI).toFloat() * shakePeakPx * decay
                        translationY = cos(sp * 5.0 * PI).toFloat() * (shakePeakPx * 0.62f) * decay
                    }
                }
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
                    width = if (isClassicArena) 1.2.dp else 1.8.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            boardTheme.innerBezel.copy(alpha = 0.92f),
                            boardTheme.innerBezel.copy(alpha = 0.34f),
                            boardTheme.innerBezel.copy(alpha = 0.85f)
                        )
                    ),
                    shape = outerFrameShape
                )
                .padding(if (isClassicArena) 2.5.dp else 5.dp)
        ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clip(innerBoardShape)
                .testTag("ludo_board_canvas")
                .semantics { contentDescription = "Ludo 15 by 15 game board (${boardTheme.displayName})" }
        ) {
            val boardWidthPx = with(density) { maxWidth.toPx() }
            val boardSizeInt = boardWidthPx.roundToInt().coerceAtLeast(0)
            val cellPx = boardWidthPx / 15f

            // 1. Offscreen-Cached HD Static 15x15 Board ImageBitmap (rebuilt ONLY on size/theme/style/rotation/colorblind change!)
            val cachedBoardBitmap = remember(
                boardSizeInt,
                boardTheme,
                isClassicArena,
                rotationSteps,
                showColorblindShapes,
                density,
                layoutDirection
            ) {
                if (boardSizeInt >= 60) {
                    renderStaticLudoBoardBitmap(
                        sizePx = boardSizeInt,
                        boardTheme = boardTheme,
                        rotationSteps = rotationSteps,
                        density = density,
                        layoutDirection = layoutDirection
                    )
                } else {
                    null
                }
            }

            // Single-blit static board layer — isolated RenderNode, 0 redraws of 225 grid tiles during hops or pulses
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {}
            ) {
                val bmp = cachedBoardBitmap
                if (bmp != null) {
                    drawImage(
                        image = bmp,
                        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                    )
                } else {
                    drawRect(color = boardTheme.tileFill)
                }
            }

            val hopArcHeightPx = with(density) { 10.dp.toPx() }
            val unlockArcHeightPx = with(density) { 14.dp.toPx() }
            val minTapRadiusPx = maxOf(cellPx * 0.68f, with(density) { 26.dp.toPx() })
            val drawScratch = remember { LudoDynamicDrawScratch() }
            val stationaryPlacements = remember(
                displayedTokens,
                seatsToRender,
                rotationSteps,
                activeHop,
                activeCaptureReturn,
                cellPx,
                isClassicArena
            ) {
                if (boardWidthPx > 0f) {
                    computeTokenVisualPlacements(
                        displayedTokens = displayedTokens,
                        seatsToRender = seatsToRender,
                        rotationSteps = rotationSteps,
                        activeHop = activeHop,
                        hopProgress = 1f,
                        activeCaptureReturn = activeCaptureReturn,
                        captureReturnProgress = 1f,
                        activeAttackerStomp = null,
                        attackerStompProgress = 1f,
                        activeVictimFlash = null,
                        victimFlashProgress = 1f,
                        activeVictimBounce = null,
                        victimBounceProgress = 1f,
                        contactSquashToken = null,
                        contactSquashX = 1f,
                        contactSquashY = 1f,
                        contactShadowScale = 1f,
                        cellPx = cellPx,
                        isClassicArena = isClassicArena,
                        fourDpPx = hopArcHeightPx,
                        includeDynamicOverlays = false
                    )
                } else {
                    emptyList()
                }
            }

            // 2. Unified Single-Source-of-Truth Gesture Handler + Zero-GC Dynamic Effects Canvas
            val hasRolled = game.diceValue in 1..6
            val latestCanSelect by rememberUpdatedState(canSelectToken)
            val latestIsInputLocked by rememberUpdatedState(isInputLocked)
            val latestIsAnimating by rememberUpdatedState(activeHop != null || activeCaptureReturn != null)
            val latestMySeat by rememberUpdatedState(mySeat)
            val latestEffectiveMoveSeat by rememberUpdatedState(effectiveMoveSeat ?: mySeat)
            val latestValidSet by rememberUpdatedState(validSet)
            val latestDisplayedTokens by rememberUpdatedState(displayedTokens)
            val latestGameTokens by rememberUpdatedState(game.tokens)
            val latestDiceValue by rememberUpdatedState(game.diceValue)
            val latestRules by rememberUpdatedState(rules)
            val latestShieldedSeats by rememberUpdatedState(shieldedSeats)
            val latestPlacements by rememberUpdatedState(stationaryPlacements)
            val latestTwoTapConfirm by rememberUpdatedState(twoTapConfirm)
            val latestPreviewTokenIdx by rememberUpdatedState(previewTokenIdx)
            val latestMinTapRadiusPx by rememberUpdatedState(minTapRadiusPx)
            val latestRotationSteps by rememberUpdatedState(rotationSteps)
            val latestBoardWidthPx by rememberUpdatedState(boardWidthPx)

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(50f)
                    .pointerInput(rotationSteps, hasRolled, isMyMovePhase, validSet, twoTapConfirm, boardWidthPx) {
                        if (boardWidthPx <= 0f) return@pointerInput
                        val tapCellPx = boardWidthPx / 15f
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                            val downPos = down.position
                            val slopPx = viewConfiguration.touchSlop
                            val longPressMs = viewConfiguration.longPressTimeoutMillis

                            // Wait for release OR drag beyond slop OR long-press timeout (ZERO double-tap delay!)
                            var cancelledByDrag = false
                            var released = false
                            val waitResult = withTimeoutOrNull(longPressMs) {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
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
                                        cancelledByDrag = true
                                        break
                                    }
                                }
                                true
                            }

                            if (cancelledByDrag) return@awaitEachGesture

                            val controlSeat = latestEffectiveMoveSeat
                            val valid = latestValidSet
                            val isSubmitting = latestIsInputLocked
                            val isAnim = latestIsAnimating
                            val seatSteps = controlSeat?.let { latestDisplayedTokens[it] }
                                ?: List(LudoEngine.TOKENS_PER_SEAT) { LudoEngine.BASE_STEP }
                            val diceVal = latestDiceValue
                            val candidates = if (controlSeat != null) {
                                latestPlacements
                                    .filter { it.seat == controlSeat }
                                    .map { p ->
                                        val curPos = seatSteps.getOrElse(p.tokenIdx) { LudoEngine.BASE_STEP }
                                        val destPos = if (curPos == LudoEngine.BASE_STEP) LudoEngine.START_STEP else curPos + diceVal
                                        LudoTapCandidate(
                                            tokenId = p.tokenIdx,
                                            screenX = p.center.x,
                                            screenY = p.center.y,
                                            pos = curPos,
                                            isMovable = latestCanSelect && p.tokenIdx in valid,
                                            destinationPos = destPos
                                        )
                                    }
                            } else {
                                emptyList()
                            }

                            val resolution = if (controlSeat == null || !isMyMovePhase) {
                                LudoTapResolution.Ignored(if (controlSeat == null) "no_seat" else "not_move_phase")
                            } else {
                                LudoEngine.resolveLudoTokenTap(
                                    tapX = downPos.x,
                                    tapY = downPos.y,
                                    candidates = candidates,
                                    cellSizePx = tapCellPx,
                                    minTapRadiusPx = latestMinTapRadiusPx,
                                    isSubmittingMove = isSubmitting
                                )
                            }

                            if (waitResult == null && !released) {
                                // Long-press: show glowing destination preview arc without committing!
                                when (resolution) {
                                    is LudoTapResolution.Move -> {
                                        GameHaptics.onLineOrMove(latestView)
                                        ambiguousTokens = emptyList()
                                        previewTokenIdx = resolution.tokenId
                                        if (BuildConfig.DEBUG) {
                                            Log.d(
                                                "MorganLudoAudit",
                                                "longPress tap=(${downPos.x.roundToInt()},${downPos.y.roundToInt()}) matchedTokenId=${resolution.tokenId} distancePx=${resolution.distancePx.roundToInt()} movableCount=${valid.size} isAnimating=$isAnim isSubmitting=$isSubmitting dispatched=false reason=long_press_preview"
                                            )
                                        }
                                    }
                                    is LudoTapResolution.Ambiguous -> {
                                        GameHaptics.onLineOrMove(latestView)
                                        previewTokenIdx = null
                                        ambiguousTokens = resolution.matchingTokens
                                    }
                                    is LudoTapResolution.Ignored -> {
                                        if (BuildConfig.DEBUG) {
                                            Log.d(
                                                "MorganLudoAudit",
                                                "longPress tap=(${downPos.x.roundToInt()},${downPos.y.roundToInt()}) matchedTokenId=null distancePx=-1 movableCount=${valid.size} isAnimating=$isAnim isSubmitting=$isSubmitting dispatched=false reason=${resolution.reason}"
                                            )
                                        }
                                    }
                                }
                                // Drain until finger lifts so release never triggers an accidental tap commit
                                do {
                                    val ev = awaitPointerEvent(PointerEventPass.Main)
                                    ev.changes.forEach { it.consume() }
                                } while (ev.changes.any { it.pressed })
                                return@awaitEachGesture
                            }

                            // Instant Short Tap (0ms double-tap wait!)
                            var dispatched = false
                            var matchedId: Int? = null
                            var matchedDist = -1f
                            var ignoreReason = ""
                            when (resolution) {
                                is LudoTapResolution.Move -> {
                                    matchedId = resolution.tokenId
                                    matchedDist = resolution.distancePx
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
                                    // Home-Yard Region Fallback: own 6x6 yard is rotated to bottom-left (0..6, 9..15)
                                    if (!isSubmitting &&
                                        controlSeat != null &&
                                        isMyMovePhase &&
                                        valid.isNotEmpty() &&
                                        resolution.reason == "out_of_radius" &&
                                        downPos.x in 0f..(6f * tapCellPx) &&
                                        downPos.y in (9f * tapCellPx)..(15f * tapCellPx)
                                    ) {
                                        if (LudoEngine.isExitRoll(diceVal, latestRules.exitOnOneOrSix)) {
                                            val firstBaseIdx = valid.firstOrNull { idx ->
                                                seatSteps.getOrElse(idx) { LudoEngine.BASE_STEP } == LudoEngine.BASE_STEP
                                            }
                                            if (firstBaseIdx != null) {
                                                matchedId = firstBaseIdx
                                                GameHaptics.onLineOrMove(latestView)
                                                latestOnTokenTapped(firstBaseIdx)
                                                dispatched = true
                                                ignoreReason = ""
                                            }
                                        } else if (seatSteps.any { it == LudoEngine.BASE_STEP }) {
                                            FeedbackManager.playInvalidAction()
                                            ignoreReason = "yard_needs_exit_roll"
                                        }
                                    }
                                }
                            }
                            if (BuildConfig.DEBUG) {
                                Log.d(
                                    "MorganLudoAudit",
                                    "tap=(${downPos.x.roundToInt()},${downPos.y.roundToInt()}) matchedTokenId=$matchedId distancePx=${matchedDist.roundToInt()} movableCount=${valid.size} isAnimating=$isAnim isSubmitting=$isSubmitting dispatched=$dispatched" +
                                        if (!dispatched && ignoreReason.isNotEmpty()) " reason=$ignoreReason" else ""
                                )
                            }
                        }
                    }
            ) {
                val cell = size.width / 15f
                val rotDeg = latestRotationSteps * 90

                val moveSeatForHints = effectiveMoveSeat ?: mySeat
                val pulseNow = pulseProgress.value

                // 2.0 Sudden Heat Hot Tile golden beacon (DYNAMIC_ARENA + hotTilesEnabled)
                val hotGlobal = game.hotTileGlobalIdx
                if (rules.ruleset == ArenaRuleset.DYNAMIC_ARENA &&
                    rules.hotTilesEnabled &&
                    hotGlobal in LudoEngine.OUTER_LOOP.indices &&
                    game.phase != LudoGamePhase.FINISHED
                ) {
                    val hotCoord = LudoEngine.OUTER_LOOP[hotGlobal]
                    val hotCenter = transformGridOffset(hotCoord.col + 0.5f, hotCoord.row + 0.5f, rotationSteps, cell)
                    val hotGold = Color(0xFFF59E0B)
                    val hotBright = Color(0xFFFFD54F)
                    val hotRectSize = cell * 0.92f
                    val hotTL = Offset(hotCenter.x - hotRectSize * 0.5f, hotCenter.y - hotRectSize * 0.5f)
                    drawRoundRect(
                        color = hotGold.copy(alpha = 0.16f + 0.14f * pulseNow),
                        topLeft = hotTL,
                        size = Size(hotRectSize, hotRectSize),
                        cornerRadius = CornerRadius(cell * 0.22f, cell * 0.22f)
                    )
                    drawRoundRect(
                        color = hotBright.copy(alpha = 0.72f + 0.26f * pulseNow),
                        topLeft = hotTL,
                        size = Size(hotRectSize, hotRectSize),
                        cornerRadius = CornerRadius(cell * 0.22f, cell * 0.22f),
                        style = Stroke(width = cell * 0.082f)
                    )
                    drawCircle(
                        color = Color(0xFFFFF8DC).copy(alpha = 0.75f + 0.25f * pulseNow),
                        radius = cell * (0.11f + 0.03f * pulseNow),
                        center = Offset(hotCenter.x + cell * 0.30f, hotCenter.y - cell * 0.30f)
                    )
                }

                // 2A. Danger Sense — Continuous 52-tile circular threat scan behind my exposed outer-track pawns
                if (moveSeatForHints != null && game.phase != LudoGamePhase.FINISHED) {
                    val myTokens = displayedTokens[moveSeatForHints] ?: game.tokensForSeat(moveSeatForHints)
                    val scannedSteps = HashSet<Int>()
                    myTokens.forEachIndexed { idx, myStep ->
                        if (myStep !in 0..50) return@forEachIndexed
                        val myGlobal = LudoEngine.toGlobalOuterIndex(moveSeatForHints, myStep) ?: return@forEachIndexed
                        if (myGlobal in LudoEngine.SAFE_GLOBAL_INDICES) return@forEachIndexed
                        if (!scannedSteps.add(myStep)) return@forEachIndexed

                        var minThreatDist = Int.MAX_VALUE
                        for (oppSeat in seatsToRender) {
                            if (oppSeat == moveSeatForHints || oppSeat in leftSeats) continue
                            val oppTokens = displayedTokens[oppSeat] ?: game.tokensForSeat(oppSeat)
                            for (oppStep in oppTokens) {
                                if (oppStep !in 0..50) continue
                                val oppGlobal = LudoEngine.toGlobalOuterIndex(oppSeat, oppStep) ?: continue
                                val dist = (myGlobal - oppGlobal + 52) % 52
                                if (dist in 1..6 && oppStep + dist <= 50) {
                                    if (dist < minThreatDist) minThreatDist = dist
                                }
                            }
                        }

                        if (minThreatDist in 1..6) {
                            val pt = LudoEngine.tokenBoardCenter(moveSeatForHints, idx, myStep)
                            val center = transformGridOffset(pt.colF, pt.rowF, rotationSteps, cell)
                            val isHighDanger = minThreatDist <= 3
                            val auraColor = if (isHighDanger) Color(0xFFFF4D5A) else Color(0xFFF59E0B)
                            val auraAlpha = (if (isHighDanger) 0.28f else 0.20f) + 0.14f * pulseNow
                            val rectSize = cell * 0.90f
                            val topLeft = Offset(center.x - rectSize / 2f, center.y - rectSize / 2f)

                            drawRoundRect(
                                color = auraColor.copy(alpha = auraAlpha),
                                topLeft = topLeft,
                                size = Size(rectSize, rectSize),
                                cornerRadius = CornerRadius(cell * 0.20f, cell * 0.20f)
                            )
                            drawRoundRect(
                                color = auraColor.copy(alpha = 0.72f + 0.22f * pulseNow),
                                topLeft = topLeft,
                                size = Size(rectSize, rectSize),
                                cornerRadius = CornerRadius(cell * 0.20f, cell * 0.20f),
                                style = Stroke(width = cell * (if (isHighDanger) 0.085f else 0.065f))
                            )
                            if (isHighDanger) {
                                // Tiny crisp floating '!' danger pip badge at top-right corner of tile
                                val pipCenter = Offset(center.x + cell * 0.34f, center.y - cell * 0.34f)
                                val pipR = cell * 0.19f
                                drawCircle(color = Color(0xFFFF4D5A), radius = pipR, center = pipCenter)
                                drawCircle(
                                    color = Color.White,
                                    radius = pipR,
                                    center = pipCenter,
                                    style = Stroke(width = cell * 0.035f)
                                )
                                drawLine(
                                    color = Color.White,
                                    start = Offset(pipCenter.x, pipCenter.y - pipR * 0.48f),
                                    end = Offset(pipCenter.x, pipCenter.y + pipR * 0.08f),
                                    strokeWidth = cell * 0.055f,
                                    cap = StrokeCap.Round
                                )
                                drawCircle(
                                    color = Color.White,
                                    radius = cell * 0.035f,
                                    center = Offset(pipCenter.x, pipCenter.y + pipR * 0.42f)
                                )
                            }
                        }
                    }
                }

                // 2B. Ghost Landing Previews + Guide Arcs + Predator Sense + Tactical Hints (above cached board, below pawns)
                if (canSelectToken && moveSeatForHints != null && game.diceValue in 1..6) {
                    val seatPal = boardTheme.seatPalette(moveSeatForHints)
                    val seatTokens = displayedTokens[moveSeatForHints] ?: game.tokensForSeat(moveSeatForHints)
                    val moveHintsByToken = LudoEngine.computeCutAndDangerHints(
                        game = game,
                        seat = moveSeatForHints,
                        dice = game.diceValue,
                        isSixPlayer = false,
                        rules = rules,
                        excludedSeats = leftSeats,
                        shieldedSeats = shieldedSeats
                    ).associateBy { it.tokenIdx }
                    val drawnTargetSteps = HashSet<Int>()
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(cell * 0.18f, cell * 0.14f), 0f)
                    val ghostAlpha = 0.30f + 0.28f * pulseNow

                    for (tokenIdx in validSet) {
                        val hint = moveHintsByToken[tokenIdx]
                        val fromStep = hint?.fromStep ?: seatTokens.getOrElse(tokenIdx) { LudoEngine.BASE_STEP }
                        val targetStep = hint?.toStep ?: if (fromStep == LudoEngine.BASE_STEP) LudoEngine.START_STEP else fromStep + game.diceValue
                        val fromPt = LudoEngine.tokenBoardCenter(moveSeatForHints, tokenIdx, fromStep)
                        val fromCenter = transformGridOffset(fromPt.colF, fromPt.rowF, rotDeg / 90, cell)
                        val targetPt = LudoEngine.tokenBoardCenter(moveSeatForHints, tokenIdx, targetStep)
                        val targetCenter = transformGridOffset(targetPt.colF, targetPt.rowF, rotDeg / 90, cell)

                        val isPreviewed = previewTokenIdx == tokenIdx
                        val willCapture = hint?.isCapture ?: (LudoEngine.findCapturableOpponent(
                            tokens = game.tokens,
                            movingSeat = moveSeatForHints,
                            targetStep = targetStep,
                            shieldedSeats = shieldedSeats,
                            rules = rules
                        ) != null)
                        val willBounty = hint?.isBounty == true
                        val willHotTile = hint?.isHotTile == true
                        val willHunted = hint?.isHunted == true
                        val willReachHome = hint?.isHome ?: (targetStep == LudoEngine.HOME_STEP)
                        val targetGlobal = hint?.globalIdx ?: LudoEngine.toGlobalOuterIndex(moveSeatForHints, targetStep)
                        val willLandSafeStar = hint?.isSafe ?: (targetGlobal != null && targetGlobal in LudoEngine.STAR_GLOBAL_INDICES)

                        // Curved guide arc from source tile center to destination tile center (solid on long-press preview, dashed otherwise)
                        if (fromStep >= LudoEngine.START_STEP && (previewTokenIdx == null || isPreviewed)) {
                            val midX = (fromCenter.x + targetCenter.x) * 0.5f
                            val midY = (fromCenter.y + targetCenter.y) * 0.5f - cell * (if (isPreviewed) 1.05f else 0.55f)
                            drawScratch.previewArcPath.reset()
                            drawScratch.previewArcPath.moveTo(fromCenter.x, fromCenter.y)
                            drawScratch.previewArcPath.quadraticTo(midX, midY, targetCenter.x, targetCenter.y)
                            val arcColor = when {
                                willCapture -> Color(0xFFD71921)
                                willReachHome || willHotTile || willLandSafeStar -> Color(0xFFFFD166)
                                willHunted -> Color(0xFFF59E0B)
                                isPreviewed -> Color(0xFFFFFFFF)
                                else -> seatPal.primary
                            }
                            drawPath(
                                path = drawScratch.previewArcPath,
                                color = arcColor.copy(alpha = if (isPreviewed) 0.92f else (0.52f + 0.22f * pulseNow)),
                                style = if (isPreviewed) {
                                    drawScratch.previewArcStroke(cell)
                                } else {
                                    Stroke(
                                        width = cell * 0.065f,
                                        cap = StrokeCap.Round,
                                        pathEffect = dashEffect
                                    )
                                }
                            )
                        }

                        // Predator Sense gleam ring on the attacking pawn itself when this move scores a capture
                        if (willCapture) {
                            val gleamR = cell * (0.48f + 0.06f * pulseNow)
                            drawCircle(
                                color = Color(0xFFD71921).copy(alpha = 0.26f),
                                radius = gleamR,
                                center = fromCenter
                            )
                            drawCircle(
                                brush = Brush.sweepGradient(
                                    colors = listOf(
                                        Color(0xFFD71921),
                                        Color(0xFFFFD166),
                                        Color(0xFFD71921)
                                    ),
                                    center = fromCenter
                                ),
                                radius = gleamR,
                                center = fromCenter,
                                style = Stroke(width = cell * 0.085f)
                            )
                        }

                        if (!drawnTargetSteps.add(targetStep) && !isPreviewed) continue

                        // Outcome Halo Layer
                        when {
                            willCapture -> {
                                // Predator Sense / Bounty Cut: pulsing Nothing Red (#D71921) crosshair ring around target
                                val targetRed = Color(0xFFD71921)
                                val ringRadius = cell * (0.45f + 0.06f * pulseNow)
                                drawCircle(
                                    color = targetRed.copy(alpha = 0.26f),
                                    radius = ringRadius,
                                    center = targetCenter
                                )
                                drawCircle(
                                    color = targetRed,
                                    radius = ringRadius,
                                    center = targetCenter,
                                    style = Stroke(width = cell * 0.095f)
                                )
                                if (willBounty) {
                                    drawCircle(
                                        color = Color(0xFFFFD166).copy(alpha = 0.95f),
                                        radius = ringRadius * 1.16f,
                                        center = targetCenter,
                                        style = Stroke(width = cell * 0.06f)
                                    )
                                }
                                drawCircle(
                                    color = Color(0xFFFFD166).copy(alpha = 0.85f),
                                    radius = ringRadius * 0.56f,
                                    center = targetCenter,
                                    style = Stroke(width = cell * 0.045f)
                                )
                                val tickInner = ringRadius * 0.72f
                                val tickOuter = ringRadius * 1.26f
                                val strokeW = cell * 0.08f
                                for (k in 0 until 4) {
                                    val rad = ((ringRotationDeg.value + k * 90f) * PI / 180.0)
                                    val c = cos(rad).toFloat()
                                    val s = sin(rad).toFloat()
                                    drawLine(
                                        color = targetRed,
                                        start = Offset(targetCenter.x + c * tickInner, targetCenter.y + s * tickInner),
                                        end = Offset(targetCenter.x + c * tickOuter, targetCenter.y + s * tickOuter),
                                        strokeWidth = strokeW,
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                            willReachHome -> {
                                // Golden Crown / Star Burst Beacon in Home sanctuary
                                val homeCenter = Offset(7.5f * cell, 7.5f * cell)
                                val goldMain = Color(0xFFFFD166)
                                val beaconR = cell * (0.64f + 0.14f * pulseNow)
                                drawCircle(
                                    color = goldMain.copy(alpha = 0.28f + 0.12f * pulseNow),
                                    radius = beaconR,
                                    center = homeCenter
                                )
                                drawCircle(
                                    color = goldMain.copy(alpha = 0.94f),
                                    radius = beaconR * 0.86f,
                                    center = homeCenter,
                                    style = Stroke(width = cell * 0.085f)
                                )
                                val beaconStar = buildStarPath(
                                    centerX = homeCenter.x,
                                    centerY = homeCenter.y,
                                    outerR = cell * (0.42f + 0.06f * pulseNow),
                                    innerR = cell * 0.19f
                                )
                                drawPath(path = beaconStar, color = Color(0xFFFFF8DC))
                                drawPath(
                                    path = beaconStar,
                                    color = goldMain,
                                    style = Stroke(width = cell * 0.055f, join = StrokeJoin.Round)
                                )
                            }
                            willHotTile -> {
                                val hotR = cell * (0.46f + 0.07f * pulseNow)
                                drawCircle(
                                    color = Color(0xFFF59E0B).copy(alpha = 0.30f),
                                    radius = hotR,
                                    center = targetCenter
                                )
                                drawCircle(
                                    color = Color(0xFFFFD54F),
                                    radius = hotR,
                                    center = targetCenter,
                                    style = Stroke(width = cell * 0.09f)
                                )
                            }
                            willLandSafeStar -> {
                                // Calm Shimmer Ring on Safe Star / Home-Lane landing square
                                val shieldGold = Color(0xFFFFD166)
                                val shieldR = cell * (0.44f + 0.05f * pulseNow)
                                drawCircle(
                                    color = shieldGold.copy(alpha = 0.24f),
                                    radius = shieldR,
                                    center = targetCenter
                                )
                                drawCircle(
                                    color = shieldGold,
                                    radius = shieldR,
                                    center = targetCenter,
                                    style = Stroke(width = cell * 0.085f)
                                )
                            }
                            else -> {
                                // Normal Move: Dashed team rounded-square border
                                val sq = cell * 0.84f
                                drawRoundRect(
                                    color = seatPal.primary.copy(alpha = 0.16f + 0.10f * pulseNow),
                                    topLeft = Offset(targetCenter.x - sq / 2f, targetCenter.y - sq / 2f),
                                    size = Size(sq, sq),
                                    cornerRadius = CornerRadius(cell * 0.20f, cell * 0.20f)
                                )
                                drawRoundRect(
                                    color = if (isPreviewed) Color.White.copy(alpha = 0.92f) else seatPal.primary.copy(alpha = 0.82f),
                                    topLeft = Offset(targetCenter.x - sq / 2f, targetCenter.y - sq / 2f),
                                    size = Size(sq, sq),
                                    cornerRadius = CornerRadius(cell * 0.20f, cell * 0.20f),
                                    style = if (isPreviewed) drawScratch.previewRingStroke(cell) else Stroke(width = cell * 0.065f, pathEffect = dashEffect)
                                )
                            }
                        }

                        // Subtle amber HUNTED tick on destination square if 1–6 ahead of an enemy
                        if (willHunted && !willReachHome && !willLandSafeStar) {
                            val tickR = cell * 0.11f
                            val tickCenter = Offset(targetCenter.x + cell * 0.30f, targetCenter.y - cell * 0.30f)
                            drawCircle(
                                color = Color(0xFFF59E0B),
                                radius = tickR,
                                center = tickCenter
                            )
                            drawCircle(
                                color = Color.White,
                                radius = tickR,
                                center = tickCenter,
                                style = Stroke(width = cell * 0.025f)
                            )
                        }

                        // Pulsing Translucent Ghost Pawn Silhouette at destination tile (alpha 0.30..0.58)
                        val ghostCenter = if (willReachHome) Offset(7.5f * cell, 7.5f * cell) else targetCenter
                        val ghostBaseY = ghostCenter.y + cell * 0.20f
                        val ghostHeadY = ghostCenter.y - cell * 0.18f
                        val ghostHeadR = cell * 0.22f
                        val ghostTint = when {
                            willCapture -> Color(0xFFD71921)
                            willHotTile -> Color(0xFFF59E0B)
                            else -> seatPal.primary
                        }
                        val ghostBodyPath = Path().apply {
                            moveTo(ghostCenter.x - cell * 0.26f, ghostBaseY)
                            quadraticTo(ghostCenter.x - cell * 0.14f, ghostCenter.y - cell * 0.02f, ghostCenter.x, ghostHeadY)
                            quadraticTo(ghostCenter.x + cell * 0.14f, ghostCenter.y - cell * 0.02f, ghostCenter.x + cell * 0.26f, ghostBaseY)
                            close()
                        }
                        drawPath(path = ghostBodyPath, color = ghostTint.copy(alpha = ghostAlpha))
                        drawPath(
                            path = ghostBodyPath,
                            color = Color.White.copy(alpha = (ghostAlpha + 0.22f).coerceAtMost(0.9f)),
                            style = Stroke(width = cell * 0.045f, join = StrokeJoin.Round)
                        )
                        drawCircle(
                            color = ghostTint.copy(alpha = (ghostAlpha + 0.10f).coerceAtMost(0.85f)),
                            radius = ghostHeadR,
                            center = Offset(ghostCenter.x, ghostHeadY)
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = (ghostAlpha + 0.25f).coerceAtMost(0.95f)),
                            radius = ghostHeadR,
                            center = Offset(ghostCenter.x, ghostHeadY),
                            style = Stroke(width = cell * 0.045f)
                        )
                    }
                }

                // Stage C: 4-dot faded ghost trail behind retreating captured victim
                activeCaptureReturn?.let { ret ->
                    val tNow = captureReturnProgress.value.coerceIn(0f, 1f)
                    val fromPt = LudoEngine.tokenBoardCenter(ret.seat, ret.tokenIdx, ret.fromStep)
                    val toPt = LudoEngine.tokenBoardCenter(ret.seat, ret.tokenIdx, LudoEngine.BASE_STEP)
                    val fromOffset = transformGridOffset(fromPt.colF, fromPt.rowF, rotationSteps, cell)
                    val toOffset = transformGridOffset(toPt.colF, toPt.rowF, rotationSteps, cell)
                    val victimColor = boardTheme.seatPalette(ret.seat).primary
                    val peakArc = cell * 1.18f

                    for (dotIdx in 1..4) {
                        val tGhost = (tNow - dotIdx * 0.058f)
                        if (tGhost <= 0.01f || tGhost >= 0.98f) continue
                        val gx = fromOffset.x + (toOffset.x - fromOffset.x) * tGhost
                        val gy = fromOffset.y + (toOffset.y - fromOffset.y) * tGhost - sin(tGhost * PI).toFloat() * peakArc
                        val ghostAlpha = (0.48f - dotIdx * 0.10f).coerceAtLeast(0.08f) * (1f - tNow * 0.4f)
                        val ghostRadius = cell * (0.22f - dotIdx * 0.032f).coerceAtLeast(0.08f)
                        drawCircle(
                            color = victimColor.copy(alpha = ghostAlpha),
                            radius = ghostRadius,
                            center = Offset(gx, gy)
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = ghostAlpha * 0.65f),
                            radius = ghostRadius * 0.48f,
                            center = Offset(gx, gy)
                        )
                    }
                }

                // Stage B: Dual-Ring Impact Shockwave (#FF3B4E outer + #FFD166 inner) + 14 Radial Sparks/Shards (420ms)
                captureImpact?.let { fx ->
                    val rawP = impactProgress.value.coerceIn(0f, 1f)
                    val burstP = (rawP / 0.80f).coerceIn(0f, 1f) // 420ms of 520ms window
                    val impactCenter = transformGridOffset(
                        fx.canonicalPoint.colF,
                        fx.canonicalPoint.rowF,
                        rotationSteps,
                        cell
                    )
                    if (burstP < 1f) {
                        val flashFade = (1f - burstP).coerceIn(0f, 1f)
                        val crimson = Color(0xFFFF3B4E)
                        val warmGold = Color(0xFFFFD166)

                        // Bright impact core bloom
                        if (burstP < 0.35f) {
                            val coreFade = (1f - burstP / 0.35f).coerceIn(0f, 1f)
                            drawCircle(
                                color = Color.White.copy(alpha = 0.72f * coreFade),
                                radius = cell * (0.42f + 0.55f * burstP),
                                center = impactCenter
                            )
                        }
                        // Crimson soft aura
                        drawCircle(
                            color = crimson.copy(alpha = 0.34f * flashFade),
                            radius = cell * (0.40f + 1.05f * burstP),
                            center = impactCenter
                        )
                        // Outer crimson shockwave ring (#FF3B4E)
                        drawCircle(
                            color = crimson.copy(alpha = 0.96f * flashFade),
                            radius = cell * (0.36f + 1.38f * burstP),
                            center = impactCenter,
                            style = drawScratch.impactOuterStroke(cell * (0.16f * (1f - burstP * 0.65f)))
                        )
                        // Inner warm gold shockwave ring (#FFD166)
                        drawCircle(
                            color = warmGold.copy(alpha = 0.94f * flashFade),
                            radius = cell * (0.24f + 0.94f * burstP),
                            center = impactCenter,
                            style = drawScratch.impactInnerStroke(cell * (0.115f * (1f - burstP * 0.55f)))
                        )

                        // 14 radial sparks/shards bursting outward with gravity drop and smooth fade
                        val gravityDropPx = cell * 0.62f * burstP * burstP
                        for (spark in fx.sparks) {
                            val dist = cell * (0.22f + 1.55f * spark.speedMul * (1f - (1f - burstP) * (1f - burstP)))
                            val sx = impactCenter.x + cos(spark.angleRad) * dist
                            val sy = impactCenter.y + sin(spark.angleRad) * dist + gravityDropPx
                            val sparkColor = if (spark.isGold) warmGold else crimson
                            val sparkAlpha = (flashFade * 1.15f).coerceIn(0f, 1f)
                            val sparkR = cell * 0.088f * spark.sizeMul * (1f - burstP * 0.45f)

                            if (spark.isShard) {
                                val tailDist = (dist - cell * 0.24f * (1f - burstP * 0.4f)).coerceAtLeast(0f)
                                val tx = impactCenter.x + cos(spark.angleRad) * tailDist
                                val ty = impactCenter.y + sin(spark.angleRad) * tailDist + gravityDropPx * 0.72f
                                drawLine(
                                    color = sparkColor.copy(alpha = sparkAlpha),
                                    start = Offset(tx, ty),
                                    end = Offset(sx, sy),
                                    strokeWidth = sparkR * 1.45f,
                                    cap = StrokeCap.Round
                                )
                            } else {
                                drawCircle(
                                    color = sparkColor.copy(alpha = sparkAlpha),
                                    radius = sparkR,
                                    center = Offset(sx, sy)
                                )
                                drawCircle(
                                    color = Color.White.copy(alpha = sparkAlpha * 0.75f),
                                    radius = sparkR * 0.46f,
                                    center = Offset(sx, sy)
                                )
                            }
                        }
                    }
                }

                // Non-blocking Golden Starburst Ring over center Home triangle (~700ms) when any piece reaches pos == 56
                if (homeBurstActive) {
                    val p = homeBurstProgress.value.coerceIn(0f, 1f)
                    val fade = (1f - p).coerceIn(0f, 1f)
                    val homeCenter = Offset(7.5f * cell, 7.5f * cell)
                    val goldPrimary = Color(0xFFFFD54F)
                    val goldLight = Color(0xFFFFF8DC)

                    drawCircle(
                        color = goldPrimary.copy(alpha = 0.34f * fade),
                        radius = cell * (0.55f + 1.55f * p),
                        center = homeCenter
                    )
                    drawCircle(
                        color = goldPrimary.copy(alpha = 0.95f * fade),
                        radius = cell * (0.45f + 1.85f * p),
                        center = homeCenter,
                        style = drawScratch.homeOuterStroke(cell * (0.16f * (1f - p * 0.55f)))
                    )
                    drawCircle(
                        color = homeBurstAccent.copy(alpha = 0.78f * fade),
                        radius = cell * (0.30f + 1.25f * p),
                        center = homeCenter,
                        style = drawScratch.homeInnerStroke(cell * (0.10f * (1f - p * 0.45f)))
                    )
                    val rayCount = 12
                    val innerR = cell * (0.42f + 0.55f * p)
                    val outerR = cell * (0.85f + 1.65f * p)
                    for (rIdx in 0 until rayCount) {
                        val angleRad = (rIdx * (360.0 / rayCount) + p * 24.0) * PI / 180.0
                        val cosA = cos(angleRad).toFloat()
                        val sinA = sin(angleRad).toFloat()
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
                } else if (game.phase != LudoGamePhase.FINISHED) {
                    var anyNearHome = false
                    for (seat in seatsToRender) {
                        val seatSteps = displayedTokens[seat] ?: continue
                        for (s in seatSteps) {
                            if (s in 51..55) {
                                anyNearHome = true
                                break
                            }
                        }
                        if (anyNearHome) break
                    }
                    if (anyNearHome) {
                        val p = pulseProgress.value
                        val homeCenter = Offset(7.5f * cell, 7.5f * cell)
                        val finishR = cell * (0.72f + 0.14f * p)
                        drawCircle(
                            color = Color(0xFFF4D06F).copy(alpha = 0.10f + 0.10f * p),
                            radius = finishR,
                            center = homeCenter
                        )
                        drawCircle(
                            color = Color(0xFFFFE58F).copy(alpha = 0.24f + 0.26f * p),
                            radius = finishR * 0.90f,
                            center = homeCenter,
                            style = drawScratch.nearHomeStroke(cell)
                        )
                    }
                }

                // Upright muted "Left" stamp + subtle yard dim veil for any seat removed by host
                val leftCornerRadius = drawScratch.leftYardCornerRadius(cell)
                for (leftSeat in leftSeats) {
                    if (leftSeat !in 0..3) continue
                    val vCorner = LudoEngine.canonicalSeatToVisualCorner(leftSeat, mySeatCorner)
                    val (yLeft, yTop) = when (vCorner) {
                        0 -> 0f to 9f
                        1 -> 0f to 0f
                        2 -> 9f to 0f
                        else -> 9f to 9f
                    }
                    drawRoundRect(
                        color = Color(0x990F172A),
                        topLeft = Offset(yLeft * cell, yTop * cell),
                        size = Size(6f * cell, 6f * cell),
                        cornerRadius = leftCornerRadius
                    )
                    drawUprightLeftStamp(
                        center = Offset((yLeft + 3f) * cell, (yTop + 3f) * cell),
                        pillWidth = cell * 3.1f,
                        pillHeight = cell * 1.25f
                    )
                }
            }

            // 3. Visual Pawn Layers + Long-press preview pill + Distinct-overlap micro-picker
            if (boardWidthPx > 0f) {
                val cellDp = maxWidth / 15f
                val tokenTouchDp = maxOf(46.dp, cellDp * 1.55f)
                val tokenTouchPx = with(density) { tokenTouchDp.toPx() }
                val halfTouchPx = tokenTouchPx / 2f
                val hoverBobMaxPx = with(density) { 2.5.dp.toPx() }
                val classicHoverBobMaxPx = with(density) { 3.5.dp.toPx() }

                // Long-press / two-tap floating destination pill badge ("CUT!", "SAFE ★", "HOME!", "HUNTED", "MOVE")
                val moveSeat = effectiveMoveSeat ?: mySeat
                if (canSelectToken && moveSeat != null && game.diceValue in 1..6) {
                    val seatTokens = displayedTokens[moveSeat] ?: game.tokensForSeat(moveSeat)
                    val pIdx = previewTokenIdx
                    if (pIdx != null && pIdx in validSet) {
                        val pFrom = seatTokens.getOrElse(pIdx) { LudoEngine.BASE_STEP }
                        val pTarget = if (pFrom == LudoEngine.BASE_STEP) LudoEngine.START_STEP else pFrom + game.diceValue
                        val (px, py) = LudoEngine.tokenBoardCenter(moveSeat, pIdx, pTarget).let { pt ->
                            LudoEngine.boardPointToScreenCenter(pt.colF, pt.rowF, boardWidthPx, rotationSteps * 90)
                        }
                        val pHints = LudoEngine.computeCutAndDangerHints(
                            game = game,
                            seat = moveSeat,
                            dice = game.diceValue,
                            isSixPlayer = false,
                            rules = rules,
                            excludedSeats = leftSeats,
                            shieldedSeats = shieldedSeats
                        )
                        val pHint = pHints.firstOrNull { it.tokenIdx == pIdx }
                        val pCapture = pHint?.isCapture == true
                        val pBounty = pHint?.isBounty == true
                        val pHot = pHint?.isHotTile == true
                        val pHome = pHint?.isHome ?: (pTarget == LudoEngine.HOME_STEP)
                        val pSafe = pHint?.isSafe ?: (LudoEngine.toGlobalOuterIndex(moveSeat, pTarget)?.let { it in LudoEngine.STAR_GLOBAL_INDICES } == true)
                        val pHunted = pHint?.isHunted == true
                        val (badgeText, badgeBg) = when {
                            pBounty -> "BOUNTY CUT! 🎯" to Color(0xFFD71921)
                            pCapture -> "CUT! 🎯" to Color(0xFFD71921)
                            pHot -> "HOT TILE! +1" to Color(0xFFD97706)
                            pHome -> "HOME! 🏠" to Color(0xFFB45309)
                            pSafe -> "SAFE ★" to Color(0xFF0F766E)
                            pHunted -> "HUNTED" to Color(0xFFB45309)
                            else -> "TAP TO MOVE" to Color(0xFF18181D)
                        }
                        val pillHalfW = with(density) { 36.dp.toPx() }
                        val pillLift = with(density) { 30.dp.toPx() }
                        val dotConfirm = remember { MutableInteractionSource() }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = badgeBg,
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.85f)),
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        (px - pillHalfW).roundToInt().coerceIn(4, (boardWidthPx - pillHalfW * 2f - 4f).roundToInt().coerceAtLeast(4)),
                                        (py - pillLift).roundToInt().coerceIn(4, (boardWidthPx - 48f).roundToInt().coerceAtLeast(4))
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
                    if (ambiguousTokens.size > 1) {
                        val anchorX = ambiguousTokens.map { it.screenX }.average().toFloat()
                        val anchorY = ambiguousTokens.map { it.screenY }.average().toFloat()
                        val pickerHalfW = with(density) { 56.dp.toPx() }
                        val pickerLift = with(density) { 40.dp.toPx() }
                        val seatColor = boardTheme.seatPalette(moveSeat).primary
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xEE18181D),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.72f)),
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        (anchorX - pickerHalfW).roundToInt().coerceIn(4, (boardWidthPx - pickerHalfW * 2f - 4f).roundToInt().coerceAtLeast(4)),
                                        (anchorY - pickerLift).roundToInt().coerceIn(4, (boardWidthPx - 56f).roundToInt().coerceAtLeast(4))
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
                                    val destLabel = when {
                                        candidate.destinationPos == LudoEngine.HOME_STEP -> "H"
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
                                            text = destLabel,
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

                stationaryPlacements.forEach { placement ->
                    key(placement.seat, placement.tokenIdx) {
                        val pal = boardTheme.seatPalette(placement.seat)
                        val isSelectable = canSelectToken &&
                            placement.seat == (effectiveMoveSeat ?: mySeat) &&
                            placement.tokenIdx in validSet
                        val isSquashTarget = contactSquashToken?.seat == placement.seat &&
                            contactSquashToken?.tokenIdx == placement.tokenIdx
                        val isVictimFlashTarget = activeVictimFlash?.seat == placement.seat &&
                            activeVictimFlash?.tokenIdx == placement.tokenIdx
                        val yDepthBias = if (isClassicArena && boardWidthPx > 0f) {
                            (placement.center.y / boardWidthPx).coerceIn(0f, 1f) * 6f
                        } else {
                            0f
                        }
                        val tokenZ = when {
                            isSelectable -> 24f + yDepthBias * 0.5f
                            isSquashTarget || isVictimFlashTarget -> 18f + yDepthBias * 0.3f
                            else -> 10f + yDepthBias + placement.stackOrder * 0.1f
                        }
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

                        val scaleProv: (() -> Float)? = if (isVictimFlashTarget) {
                            { placement.scale * (1f - 0.12f * victimFlashProgress.value.coerceIn(0f, 1f)) }
                        } else {
                            null
                        }
                        val alphaProv: (() -> Float)? = if (isVictimFlashTarget) {
                            { 1f - 0.75f * victimFlashProgress.value.coerceIn(0f, 1f) }
                        } else {
                            null
                        }
                        val sxProv: (() -> Float)? = if (isSquashTarget) ({ contactSquash.scaleX }) else null
                        val syProv: (() -> Float)? = if (isSquashTarget) ({ contactSquash.scaleY }) else null
                        val shadowProv: (() -> Float)? = if (isSquashTarget) ({ contactSquash.shadowScale }) else null

                        if (isClassicArena) {
                            ClassicArenaPawnPiece(
                                seat = placement.seat,
                                isSelectable = isSelectable,
                                cellPx = cellPx,
                                scale = placement.scale,
                                liftPx = placement.liftPx,
                                liftFraction = placement.liftFraction,
                                hopTiltDeg = placement.hopTiltDeg,
                                rotationZ = placement.rotationZ,
                                squashX = placement.squashX,
                                squashY = placement.squashY,
                                hitFlashAlpha = placement.hitFlashAlpha,
                                isAnimating = isSquashTarget || isVictimFlashTarget,
                                pulseProgress = pulseProgress,
                                ringRotationDeg = ringRotationDeg,
                                shimmerProgress = shimmerProgress,
                                hoverBobMaxPx = classicHoverBobMaxPx,
                                modifier = tokenModifier,
                                alpha = placement.alpha,
                                shadowScaleMult = placement.shadowScale,
                                scaleProvider = scaleProv,
                                squashXProvider = sxProv,
                                squashYProvider = syProv,
                                alphaProvider = alphaProv,
                                shadowScaleMultProvider = shadowProv
                            )
                        } else {
                            LudoPawnPiece(
                                palette = pal,
                                isClassicArena = false,
                                isSelectable = isSelectable,
                                cellPx = cellPx,
                                placement = placement,
                                pulseProgress = pulseProgress,
                                ringRotationDeg = ringRotationDeg,
                                hoverBobMaxPx = hoverBobMaxPx,
                                modifier = tokenModifier,
                                scaleProvider = scaleProv,
                                squashXProvider = sxProv,
                                squashYProvider = syProv,
                                alphaProvider = alphaProv,
                                shadowScaleMultProvider = shadowProv
                            )
                        }
                        if (showColorblindShapes) {
                            val badgeSizeDp = maxOf(10.dp, cellDp * 0.42f)
                            val badgeHalfPx = with(density) { badgeSizeDp.toPx() } * 0.5f
                            Canvas(
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            (placement.center.x - badgeHalfPx).roundToInt(),
                                            (placement.center.y - badgeHalfPx * 0.55f).roundToInt()
                                        )
                                    }
                                    .size(badgeSizeDp)
                                    .zIndex(28f + yDepthBias)
                            ) {
                                drawLudoColorblindMicroShape(
                                    seat = placement.seat,
                                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                                    radius = size.minDimension * 0.36f
                                )
                            }
                        }
                    }
                }

                // Actively hopping token — reads hopProgress.value strictly in offset/graphicsLayer/Canvas (0 recompositions!)
                activeHop?.let { hop ->
                    key("active_hop_token", hop.seat, hop.tokenIdx) {
                        val pal = boardTheme.seatPalette(hop.seat)
                        val fromPt = remember(hop) { LudoEngine.tokenBoardCenter(hop.seat, hop.tokenIdx, hop.fromStep) }
                        val toPt = remember(hop) { LudoEngine.tokenBoardCenter(hop.seat, hop.tokenIdx, hop.toStep) }
                        val fromOffset = remember(fromPt, rotationSteps, cellPx) {
                            transformGridOffset(fromPt.colF, fromPt.rowF, rotationSteps, cellPx)
                        }
                        val toOffset = remember(toPt, rotationSteps, cellPx) {
                            transformGridOffset(toPt.colF, toPt.rowF, rotationSteps, cellPx)
                        }
                        val tiltSign = if (toOffset.x >= fromOffset.x) 1f else -1f
                        fun hopScaleNow(): Float {
                            val t = hopProgress.value.coerceIn(0f, 1f)
                            val arc = sin(t * PI).toFloat().coerceIn(0f, 1f)
                            return 1.0f + 0.22f * arc
                        }
                        fun hopLiftFracNow(): Float {
                            val t = hopProgress.value.coerceIn(0f, 1f)
                            return sin(t * PI).toFloat().coerceIn(0f, 1f)
                        }
                        val peakArcPx = if (hop.isUnlock) unlockArcHeightPx else hopArcHeightPx
                        fun hopLiftPxNow(): Float = hopLiftFracNow() * peakArcPx
                        fun hopTiltNow(): Float = hopLiftFracNow() * 3f * tiltSign

                        val movingModifier = Modifier
                            .offset {
                                val t = hopProgress.value.coerceIn(0f, 1f)
                                val cx = fromOffset.x + (toOffset.x - fromOffset.x) * t
                                val cy = fromOffset.y + (toOffset.y - fromOffset.y) * t
                                IntOffset((cx - halfTouchPx).roundToInt(), (cy - halfTouchPx).roundToInt())
                            }
                            .size(tokenTouchDp)
                            .zIndex(28f)

                        if (isClassicArena) {
                            ClassicArenaPawnPiece(
                                seat = hop.seat,
                                isSelectable = false,
                                cellPx = cellPx,
                                scale = 1f,
                                liftPx = 0f,
                                liftFraction = 0f,
                                hopTiltDeg = 0f,
                                rotationZ = 0f,
                                squashX = 1f,
                                squashY = 1f,
                                hitFlashAlpha = 0f,
                                isAnimating = true,
                                pulseProgress = pulseProgress,
                                ringRotationDeg = ringRotationDeg,
                                shimmerProgress = shimmerProgress,
                                hoverBobMaxPx = classicHoverBobMaxPx,
                                modifier = movingModifier,
                                scaleProvider = ::hopScaleNow,
                                liftPxProvider = ::hopLiftPxNow,
                                liftFractionProvider = ::hopLiftFracNow,
                                hopTiltDegProvider = ::hopTiltNow
                            )
                        } else {
                            LudoPawnPiece(
                                palette = pal,
                                isClassicArena = false,
                                isSelectable = false,
                                cellPx = cellPx,
                                placement = TokenVisualPlacement(
                                    seat = hop.seat,
                                    tokenIdx = hop.tokenIdx,
                                    center = fromOffset,
                                    scale = 1f,
                                    liftPx = 0f,
                                    liftFraction = 0f,
                                    isAnimating = true
                                ),
                                pulseProgress = pulseProgress,
                                ringRotationDeg = ringRotationDeg,
                                hoverBobMaxPx = hoverBobMaxPx,
                                modifier = movingModifier,
                                scaleProvider = ::hopScaleNow,
                                liftPxProvider = ::hopLiftPxNow,
                                liftFractionProvider = ::hopLiftFracNow
                            )
                        }
                    }
                }

                // Captured retreating victim — reads captureReturnProgress.value strictly in offset/graphicsLayer/Canvas
                activeCaptureReturn?.let { ret ->
                    key("active_retreat_token", ret.seat, ret.tokenIdx) {
                        val pal = boardTheme.seatPalette(ret.seat)
                        val fromPt = remember(ret) { LudoEngine.tokenBoardCenter(ret.seat, ret.tokenIdx, ret.fromStep) }
                        val toPt = remember(ret) { LudoEngine.tokenBoardCenter(ret.seat, ret.tokenIdx, LudoEngine.BASE_STEP) }
                        val fromOffset = remember(fromPt, rotationSteps, cellPx) {
                            transformGridOffset(fromPt.colF, fromPt.rowF, rotationSteps, cellPx)
                        }
                        val toOffset = remember(toPt, rotationSteps, cellPx) {
                            transformGridOffset(toPt.colF, toPt.rowF, rotationSteps, cellPx)
                        }
                        fun retreatAlphaNow(): Float = 0.25f + 0.75f * captureReturnProgress.value.coerceIn(0f, 1f)
                        fun retreatLiftFracNow(): Float = sin(captureReturnProgress.value.coerceIn(0f, 1f) * PI).toFloat().coerceIn(0f, 1f)
                        fun retreatLiftPxNow(): Float = retreatLiftFracNow() * unlockArcHeightPx

                        val retreatModifier = Modifier
                            .offset {
                                val t = captureReturnProgress.value.coerceIn(0f, 1f)
                                val cx = fromOffset.x + (toOffset.x - fromOffset.x) * t
                                val cy = fromOffset.y + (toOffset.y - fromOffset.y) * t
                                IntOffset((cx - halfTouchPx).roundToInt(), (cy - halfTouchPx).roundToInt())
                            }
                            .size(tokenTouchDp)
                            .zIndex(32f)

                        if (isClassicArena) {
                            ClassicArenaPawnPiece(
                                seat = ret.seat,
                                isSelectable = false,
                                cellPx = cellPx,
                                scale = 0.88f,
                                liftPx = 0f,
                                liftFraction = 0f,
                                hopTiltDeg = 0f,
                                rotationZ = 0f,
                                squashX = 1f,
                                squashY = 1f,
                                hitFlashAlpha = 0f,
                                isAnimating = true,
                                pulseProgress = pulseProgress,
                                ringRotationDeg = ringRotationDeg,
                                shimmerProgress = shimmerProgress,
                                hoverBobMaxPx = classicHoverBobMaxPx,
                                modifier = retreatModifier,
                                alphaProvider = ::retreatAlphaNow,
                                liftPxProvider = ::retreatLiftPxNow,
                                liftFractionProvider = ::retreatLiftFracNow
                            )
                        } else {
                            LudoPawnPiece(
                                palette = pal,
                                isClassicArena = false,
                                isSelectable = false,
                                cellPx = cellPx,
                                placement = TokenVisualPlacement(
                                    seat = ret.seat,
                                    tokenIdx = ret.tokenIdx,
                                    center = fromOffset,
                                    scale = 0.88f,
                                    liftPx = 0f,
                                    liftFraction = 0f,
                                    isAnimating = true,
                                    isRetreating = true
                                ),
                                pulseProgress = pulseProgress,
                                ringRotationDeg = ringRotationDeg,
                                hoverBobMaxPx = hoverBobMaxPx,
                                modifier = retreatModifier,
                                alphaProvider = ::retreatAlphaNow,
                                liftPxProvider = ::retreatLiftPxNow,
                                liftFractionProvider = ::retreatLiftFracNow
                            )
                        }
                    }
                }
            }

            // Upright floating "KNOCKOUT!" badge anchored at transformed capture tile coordinates (non-interactive)
            captureImpact?.let { fx ->
                if (boardWidthPx > 0f) {
                    val cell = boardWidthPx / 15f
                    val center = transformGridOffset(
                        fx.canonicalPoint.colF,
                        fx.canonicalPoint.rowF,
                        rotationSteps,
                        cell
                    )
                    val estHalfWidthPx = with(density) { 46.dp.toPx() }
                    val clampedX = (center.x - estHalfWidthPx).coerceIn(
                        8f,
                        (boardWidthPx - estHalfWidthPx * 2f - 8f).coerceAtLeast(8f)
                    )

                    Box(
                        modifier = Modifier
                            .offset {
                                val p = impactProgress.value.coerceIn(0f, 1f)
                                val floatUpPx = cell * (0.62f + 0.82f * p)
                                val clampedY = (center.y - floatUpPx).coerceIn(8f, (boardWidthPx - 48f).coerceAtLeast(8f))
                                IntOffset(clampedX.roundToInt(), clampedY.roundToInt())
                            }
                            .zIndex(36f)
                            .graphicsLayer {
                                val p = impactProgress.value.coerceIn(0f, 1f)
                                alpha = when {
                                    p < 0.14f -> p / 0.14f
                                    p < 0.72f -> 1f
                                    else -> ((1f - p) / 0.28f).coerceIn(0f, 1f)
                                }
                            }
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xFFFF3B4E))
                            .border(1.5.dp, Color(0xFFFFD166), RoundedCornerShape(999.dp))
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
                            .zIndex(30f)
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
}

/**
 * Dedicated tactile 3D Ludo pawn composable:
 * - Anchors dynamic ground shadow & rotating selection ring at tile floor (unrotated).
 * - Renders sculpted 3D pawn body inside a GPU-accelerated [graphicsLayer] for silky hover bob,
 *   jump elevation, stomp squash-and-pop, and 720-degree capture tumble.
 */
private class PawnDrawCache(
    private val palette: LudoSeatPalette,
    private val isClassicArena: Boolean
) {
    val pinPath = Path()

    private var cachedCellPx = -1f
    private var cachedRadius = -1f
    private var cachedCx = Float.NaN
    private var cachedCy = Float.NaN

    // Ground layer cached strokes
    var haloRingStroke = Stroke(width = 2f)
        private set
    var haloTickStroke = Stroke(width = 1.5f, cap = StrokeCap.Round)

    // Classic teardrop pin cached brushes & strokes
    var pinBodyBrush: Brush? = null
        private set
    var pinOutlineStroke = Stroke(width = 1.5f, join = StrokeJoin.Round)
        private set
    var headBrush: Brush? = null
        private set
    var bulbStroke = Stroke(width = 1.25f)
        private set
    var dotStroke = Stroke(width = 1.0f)
        private set
    var classicSpecStroke = Stroke(width = 1.5f, cap = StrokeCap.Round)
        private set

    // Sculpted 3D tabletop pawn cached brushes & strokes
    var baseDiscBrush: Brush? = null
        private set
    var collarBrush: Brush? = null
        private set
    var domeBrush: Brush? = null
        private set
    var innerRingBrush: Brush? = null
        private set
    var innerRingStroke = Stroke(width = 1.2f)
        private set
    var domeSpecStroke = Stroke(width = 1.5f, cap = StrokeCap.Round)
        private set

    fun ensureGroundStrokes(cellPx: Float) {
        if (abs(cachedCellPx - cellPx) > 0.25f) {
            cachedCellPx = cellPx
            haloRingStroke = Stroke(width = (cellPx * 0.092f).coerceAtLeast(1f))
            haloTickStroke = Stroke(width = (cellPx * 0.062f).coerceAtLeast(1f), cap = StrokeCap.Round)
        }
    }

    fun ensureBody(cx: Float, cy: Float, radius: Float) {
        if (abs(cachedRadius - radius) <= 0.1f &&
            abs(cachedCx - cx) <= 0.1f &&
            abs(cachedCy - cy) <= 0.1f &&
            (pinBodyBrush != null || baseDiscBrush != null)
        ) {
            return
        }
        cachedRadius = radius
        cachedCx = cx
        cachedCy = cy

        if (isClassicArena) {
            val tipY = cy + radius * 0.76f
            val headCenterY = cy - radius * 0.42f
            val headR = radius * 0.98f

            pinPath.reset()
            pinPath.moveTo(cx, tipY)
            pinPath.cubicTo(
                cx - headR * 0.98f,
                cy + radius * 0.16f,
                cx - headR * 1.06f,
                headCenterY - headR * 0.46f,
                cx,
                headCenterY - headR * 0.98f
            )
            pinPath.cubicTo(
                cx + headR * 1.06f,
                headCenterY - headR * 0.46f,
                cx + headR * 0.98f,
                cy + radius * 0.16f,
                cx,
                tipY
            )
            pinPath.close()

            pinBodyBrush = Brush.verticalGradient(
                colors = listOf(Color(0xFFFFFFFF), Color(0xFFF1F4F9), Color(0xFFD6DCE6)),
                startY = headCenterY - headR,
                endY = tipY
            )
            pinOutlineStroke = Stroke(width = (radius * 0.11f).coerceAtLeast(1.4f), join = StrokeJoin.Round)
            headBrush = Brush.radialGradient(
                colors = listOf(palette.highlight, palette.primary, palette.dark),
                center = Offset(cx - headR * 0.24f, headCenterY - headR * 0.24f),
                radius = (headR * 0.88f).coerceAtLeast(1f)
            )
            bulbStroke = Stroke(width = 1.25f)
            dotStroke = Stroke(width = 1.0f)
            classicSpecStroke = Stroke(width = (headR * 0.15f).coerceAtLeast(1.5f), cap = StrokeCap.Round)
        } else {
            val domeCenterY = cy - radius * 0.05f
            baseDiscBrush = Brush.verticalGradient(
                colors = listOf(Color(0xFF474E61), Color(0xFF1A1E28)),
                startY = cy - radius * 0.85f,
                endY = cy + radius * 1.15f
            )
            collarBrush = Brush.verticalGradient(
                colors = listOf(Color(0xFFFFFFFF), Color(0xFFEDE8DC), Color(0xFFC4BCAE)),
                startY = cy - radius,
                endY = cy + radius
            )
            domeBrush = Brush.radialGradient(
                colors = listOf(palette.highlight, palette.primary, palette.dark),
                center = Offset(cx - radius * 0.28f, domeCenterY - radius * 0.30f),
                radius = (radius * 1.10f).coerceAtLeast(1f)
            )
            innerRingBrush = Brush.linearGradient(
                colors = listOf(Color.White.copy(alpha = 0.68f), palette.dark.copy(alpha = 0.45f)),
                start = Offset(cx - radius * 0.45f, domeCenterY - radius * 0.45f),
                end = Offset(cx + radius * 0.45f, domeCenterY + radius * 0.45f)
            )
            innerRingStroke = Stroke(width = (radius * 0.095f).coerceAtLeast(1.2f))
            domeSpecStroke = Stroke(width = (radius * 0.145f).coerceAtLeast(1.5f), cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun LudoPawnPiece(
    palette: LudoSeatPalette,
    isClassicArena: Boolean,
    isSelectable: Boolean,
    cellPx: Float,
    placement: TokenVisualPlacement,
    pulseProgress: androidx.compose.runtime.State<Float>,
    ringRotationDeg: androidx.compose.runtime.State<Float>,
    hoverBobMaxPx: Float,
    modifier: Modifier = Modifier,
    scaleProvider: (() -> Float)? = null,
    liftPxProvider: (() -> Float)? = null,
    liftFractionProvider: (() -> Float)? = null,
    squashXProvider: (() -> Float)? = null,
    squashYProvider: (() -> Float)? = null,
    alphaProvider: (() -> Float)? = null,
    shadowScaleMultProvider: (() -> Float)? = null
) {
    val drawCache = remember(palette, isClassicArena) { PawnDrawCache(palette, isClassicArena) }

    fun currentScale() = scaleProvider?.invoke() ?: placement.scale
    fun currentLiftPx() = liftPxProvider?.invoke() ?: placement.liftPx
    fun currentLiftFraction() = liftFractionProvider?.invoke() ?: placement.liftFraction
    fun currentSquashX() = squashXProvider?.invoke() ?: placement.squashX
    fun currentSquashY() = squashYProvider?.invoke() ?: placement.squashY
    fun currentAlpha() = alphaProvider?.invoke() ?: placement.alpha
    fun currentShadowScale() = shadowScaleMultProvider?.invoke() ?: placement.shadowScale
    fun hoverBobPx() = if (isSelectable && !placement.isAnimating) hoverBobMaxPx * pulseProgress.value else 0f
    fun totalLiftPx() = currentLiftPx() + hoverBobPx()
    fun effectiveLiftFraction() = (currentLiftFraction() + if (isSelectable && !placement.isAnimating) 0.14f * pulseProgress.value else 0f)
        .coerceIn(0f, 1f)

    Box(modifier = modifier) {
        // Ground Layer: Rotating/pulsing selection ring + dynamic shrinking ground shadow anchored at tile floor
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCache.ensureGroundStrokes(cellPx)
            val s = currentScale()
            val a = currentAlpha()
            val sMult = currentShadowScale()
            val center = Offset(size.width / 2f, size.height / 2f)
            val movableLiftScale = if (isSelectable) 1.05f + 0.03f * pulseProgress.value else 1f
            val radius = cellPx * 0.45f * s * movableLiftScale

            if (isSelectable) {
                val haloRadius = radius * (1.28f + 0.18f * pulseProgress.value)
                val ringColor = if (isClassicArena) Color(0xFFF4D06F) else Color.White
                drawCircle(
                    color = (if (isClassicArena) Color(0xFFF4D06F) else palette.primary).copy(
                        alpha = 0.22f + 0.10f * (1f - pulseProgress.value)
                    ),
                    radius = haloRadius * 0.96f,
                    center = center
                )
                drawCircle(
                    color = ringColor.copy(alpha = 0.88f - 0.24f * pulseProgress.value),
                    radius = haloRadius,
                    center = center,
                    style = drawCache.haloRingStroke
                )
                // 3 crisp rotating orbital ticks around the selection ring
                val tickR = haloRadius + cellPx * 0.04f
                for (arcIdx in 0 until 3) {
                    val startAngle = ringRotationDeg.value + arcIdx * 120f
                    drawArc(
                        color = if (isClassicArena) Color(0xFFFFF8DC) else palette.highlight,
                        startAngle = startAngle,
                        sweepAngle = 42f,
                        useCenter = false,
                        topLeft = Offset(center.x - tickR, center.y - tickR),
                        size = Size(tickR * 2f, tickR * 2f),
                        style = drawCache.haloTickStroke
                    )
                }
            }

            // Dynamic Ground Shadow: stays grounded on board plane, softens 0.34f -> 0.16f and shrinks slightly at peak
            val liftFrac = effectiveLiftFraction().coerceIn(0f, 1f)
            val shadowScale = (1.0f - 0.24f * liftFrac).coerceIn(0.76f, 1f) * sMult
            val groundShadowAlpha = (0.34f - 0.18f * liftFrac) * a
            val shadowShiftY = (totalLiftPx() * 0.10f).coerceAtMost(cellPx * 0.22f)

            if (isClassicArena) {
                drawOval(
                    color = Color.Black.copy(alpha = groundShadowAlpha),
                    topLeft = Offset(
                        center.x - radius * 0.84f * shadowScale,
                        center.y + radius * 0.44f + shadowShiftY
                    ),
                    size = Size(radius * 1.68f * shadowScale, radius * 0.54f * shadowScale)
                )
            } else {
                val shadowAlphaMul = (groundShadowAlpha / 0.34f).coerceIn(0.32f, 1f)
                // Soft ambient oval shadow
                drawOval(
                    color = Color.Black.copy(alpha = 0.28f * shadowAlphaMul),
                    topLeft = Offset(
                        center.x - radius * 1.12f * shadowScale,
                        center.y - radius * 0.42f * shadowScale + cellPx * 0.16f + shadowShiftY
                    ),
                    size = Size(radius * 2.24f * shadowScale, radius * 1.38f * shadowScale)
                )
                // Tighter contact oval shadow
                drawOval(
                    color = Color.Black.copy(alpha = 0.44f * shadowAlphaMul),
                    topLeft = Offset(
                        center.x - radius * 0.90f * shadowScale,
                        center.y - radius * 0.34f * shadowScale + cellPx * 0.10f + shadowShiftY * 0.7f
                    ),
                    size = Size(radius * 1.80f * shadowScale, radius * 1.12f * shadowScale)
                )
            }
        }

        // Elevated Pawn Body Layer: GPU graphicsLayer handles vertical lift, 720-deg spin, and squash/pop
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = -totalLiftPx()
                    rotationZ = placement.rotationZ
                    scaleX = currentSquashX()
                    scaleY = currentSquashY()
                    alpha = currentAlpha()
                }
        ) {
            val s = currentScale()
            val center = Offset(size.width / 2f, size.height / 2f)
            val movableLiftScale = if (isSelectable) 1.05f + 0.03f * pulseProgress.value else 1f
            val radius = cellPx * 0.45f * s * movableLiftScale
            drawCache.ensureBody(center.x, center.y, radius)

            if (isClassicArena) {
                // Glossy 3D Teardrop Map-Pin Pawn with cached Path/Brush/Stroke (zero per-frame alloc)
                val tipY = center.y + radius * 0.76f
                val headCenterY = center.y - radius * 0.42f
                val headR = radius * 0.98f

                // Subtle bottom pin collar shadow
                drawOval(
                    color = Color(0xFF1F232A).copy(alpha = 0.38f),
                    topLeft = Offset(center.x - radius * 0.38f, tipY - radius * 0.12f),
                    size = Size(radius * 0.76f, radius * 0.24f)
                )

                drawCache.pinBodyBrush?.let { bodyBrush ->
                    drawPath(path = drawCache.pinPath, brush = bodyBrush)
                }
                drawPath(
                    path = drawCache.pinPath,
                    color = Color(0xFF252932),
                    style = drawCache.pinOutlineStroke
                )

                // Radial-shaded team color head
                val bulbCenter = Offset(center.x, headCenterY)
                drawCache.headBrush?.let { hBrush ->
                    drawCircle(
                        brush = hBrush,
                        radius = headR * 0.64f,
                        center = bulbCenter
                    )
                }
                drawCircle(
                    color = palette.dark.copy(alpha = 0.62f),
                    radius = headR * 0.64f,
                    center = bulbCenter,
                    style = drawCache.bulbStroke
                )
                // Inner recessed center dot
                drawCircle(
                    color = palette.dark.copy(alpha = 0.32f),
                    radius = headR * 0.22f,
                    center = Offset(bulbCenter.x, bulbCenter.y + headR * 0.04f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.45f),
                    radius = headR * 0.17f,
                    center = bulbCenter,
                    style = drawCache.dotStroke
                )
                // Curved glass specular crescent highlight
                drawArc(
                    color = Color.White.copy(alpha = 0.78f),
                    startAngle = 205f,
                    sweepAngle = 72f,
                    useCenter = false,
                    topLeft = Offset(bulbCenter.x - headR * 0.46f, bulbCenter.y - headR * 0.46f),
                    size = Size(headR * 0.92f, headR * 0.92f),
                    style = drawCache.classicSpecStroke
                )

                // Hit-flash overlay during Stage C impact stun
                if (placement.hitFlashAlpha > 0.01f) {
                    drawPath(
                        path = drawCache.pinPath,
                        color = Color(0xFFFF3B4E).copy(alpha = 0.55f * placement.hitFlashAlpha)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.85f * placement.hitFlashAlpha),
                        radius = headR * 0.68f,
                        center = bulbCenter
                    )
                }
            } else {
                // Sculpted 3D Tabletop Pawn using cached brushes & strokes (zero per-frame alloc)
                drawCache.baseDiscBrush?.let { discBrush ->
                    drawCircle(
                        brush = discBrush,
                        radius = radius * 1.03f,
                        center = Offset(center.x, center.y + radius * 0.09f)
                    )
                }
                drawCache.collarBrush?.let { cBrush ->
                    drawCircle(
                        brush = cBrush,
                        radius = radius,
                        center = center
                    )
                }
                drawCircle(
                    color = palette.dark,
                    radius = radius * 0.86f,
                    center = center
                )
                val domeCenter = Offset(center.x, center.y - radius * 0.05f)
                drawCache.domeBrush?.let { dBrush ->
                    drawCircle(
                        brush = dBrush,
                        radius = radius * 0.77f,
                        center = domeCenter
                    )
                }
                drawCache.innerRingBrush?.let { rBrush ->
                    drawCircle(
                        brush = rBrush,
                        radius = radius * 0.54f,
                        center = domeCenter,
                        style = drawCache.innerRingStroke
                    )
                }
                drawArc(
                    color = Color.White.copy(alpha = 0.82f),
                    startAngle = 200f,
                    sweepAngle = 78f,
                    useCenter = false,
                    topLeft = Offset(domeCenter.x - radius * 0.52f, domeCenter.y - radius * 0.52f),
                    size = Size(radius * 1.04f, radius * 1.04f),
                    style = drawCache.domeSpecStroke
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.65f),
                    radius = radius * 0.12f,
                    center = Offset(domeCenter.x - radius * 0.24f, domeCenter.y - radius * 0.28f)
                )

                // Hit-flash overlay during Stage C impact stun
                if (placement.hitFlashAlpha > 0.01f) {
                    drawCircle(
                        color = Color(0xFFFF3B4E).copy(alpha = 0.58f * placement.hitFlashAlpha),
                        radius = radius * 1.04f,
                        center = center
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.86f * placement.hitFlashAlpha),
                        radius = radius * 0.78f,
                        center = domeCenter
                    )
                }
            }
        }
    }
}

/**
 * Pre-renders the entire static 15x15 Ludo board into an offscreen [ImageBitmap] once per
 * `(sizePx, boardTheme, rotationSteps)` combination so frame-by-frame pawn hops, pulses,
 * and particle bursts never re-tessellate all 225 squares, yards, arrows, and stars.
 */
private fun renderStaticLudoBoardBitmap(
    sizePx: Int,
    boardTheme: LudoBoardTheme,
    rotationSteps: Int,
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
        drawStaticBoardGeometry(
            boardTheme = boardTheme,
            rotationSteps = rotationSteps
        )
    }
    return bitmap
}

private fun DrawScope.drawStaticBoardGeometry(
    boardTheme: LudoBoardTheme,
    rotationSteps: Int
) {
    val cell = size.width / 15f
    val steps = rotationSteps
    val theme = boardTheme
    val tileFill = theme.tileFill
    val starTileFill = theme.starTileFill
    val gridLine = theme.gridStroke
    val yardInnerBg = theme.yardInnerBg
    val starColor = theme.starTint
    val isClassic = theme == LudoBoardTheme.CLASSIC_ARENA

    fun snap(v: Float): Float = v.roundToInt().toFloat()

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

    // 1. Board base fill
    drawRect(color = tileFill)

    // 2. Outer track cells (52 tiles) with pixel-aligned crisp strokes & soft-tinted start tiles
    LudoEngine.OUTER_LOOP.forEachIndexed { globalIdx, coord ->
        val rawRect = transformGridRect(
            u0 = coord.col.toFloat(),
            v0 = coord.row.toFloat(),
            u1 = (coord.col + 1).toFloat(),
            v1 = (coord.row + 1).toFloat(),
            rotationSteps = steps,
            cell = cell
        )
        val tl = Offset(snap(rawRect.topLeft.x), snap(rawRect.topLeft.y))
        val br = Offset(
            snap(rawRect.topLeft.x + rawRect.size.width),
            snap(rawRect.topLeft.y + rawRect.size.height)
        )
        val alignedSize = Size((br.x - tl.x).coerceAtLeast(1f), (br.y - tl.y).coerceAtLeast(1f))

        val startSeatIdx = LudoEngine.SEAT_START_OFFSETS.indexOf(globalIdx)
        val cellBg = when {
            startSeatIdx >= 0 -> theme.seatPalette(startSeatIdx).primary
            globalIdx in LudoEngine.STAR_GLOBAL_INDICES -> starTileFill
            else -> tileFill
        }
        drawRect(color = cellBg, topLeft = tl, size = alignedSize)
        if (startSeatIdx >= 0) {
            // Subtle top-left gloss sheen + crisp inner bevel on start square
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.24f), Color.Transparent),
                    start = tl,
                    end = br
                ),
                topLeft = tl,
                size = alignedSize
            )
            drawRect(
                color = Color.White.copy(alpha = 0.26f),
                topLeft = Offset(tl.x + 1f, tl.y + 1f),
                size = Size((alignedSize.width - 2f).coerceAtLeast(1f), (alignedSize.height - 2f).coerceAtLeast(1f)),
                style = Stroke(width = 1.4f)
            )
        } else if (globalIdx in LudoEngine.STAR_GLOBAL_INDICES && !isClassic) {
            drawRect(
                color = starColor.copy(alpha = if (theme.isDarkBoard) 0.14f else 0.10f),
                topLeft = tl,
                size = alignedSize
            )
        }
        drawRect(
            color = gridLine,
            topLeft = tl,
            size = alignedSize,
            style = Stroke(width = 1.1f)
        )
    }

    // 3. 4 Colored Home Lanes (5 tiles each) with subtle vertical depth & crisp borders
    LudoEngine.HOME_LANES.forEach { (seatIdx, coords) ->
        val pal = theme.seatPalette(seatIdx)
        val laneColor = pal.primary.copy(alpha = if (theme.isDarkBoard) 0.84f else 0.92f)
        coords.forEach { coord ->
            val rawRect = transformGridRect(
                u0 = coord.col.toFloat(),
                v0 = coord.row.toFloat(),
                u1 = (coord.col + 1).toFloat(),
                v1 = (coord.row + 1).toFloat(),
                rotationSteps = steps,
                cell = cell
            )
            val tl = Offset(snap(rawRect.topLeft.x), snap(rawRect.topLeft.y))
            val br = Offset(
                snap(rawRect.topLeft.x + rawRect.size.width),
                snap(rawRect.topLeft.y + rawRect.size.height)
            )
            val alignedSize = Size((br.x - tl.x).coerceAtLeast(1f), (br.y - tl.y).coerceAtLeast(1f))

            drawRect(color = laneColor, topLeft = tl, size = alignedSize)
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = if (theme.isDarkBoard) 0.12f else 0.22f), Color.Transparent),
                    start = tl,
                    end = br
                ),
                topLeft = tl,
                size = alignedSize
            )
            drawRect(
                color = Color.White.copy(alpha = if (theme.isDarkBoard) 0.14f else 0.24f),
                topLeft = Offset(tl.x + 1.5f, tl.y + 1.5f),
                size = Size((alignedSize.width - 3f).coerceAtLeast(1f), (alignedSize.height - 3f).coerceAtLeast(1f)),
                style = Stroke(width = 1f)
            )
            drawRect(
                color = gridLine,
                topLeft = tl,
                size = alignedSize,
                style = Stroke(width = 1.1f)
            )
        }
    }

    // 4. 4 Corner Yards (6x6 each) with subtle diagonal sheen/vignette, recessed pad & metallic/tinted token nests
    val canonicalYards = listOf(
        0 to (0f to 0f),   // Red: canonical top-left
        1 to (9f to 0f),   // Green: canonical top-right
        2 to (9f to 9f),   // Yellow: canonical bottom-right
        3 to (0f to 9f)    // Blue: canonical bottom-left
    )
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
        val yardEnd = Offset(
            yardRect.topLeft.x + yardRect.size.width,
            yardRect.topLeft.y + yardRect.size.height
        )
        val yardCenter = Offset(
            yardRect.topLeft.x + yardRect.size.width * 0.5f,
            yardRect.topLeft.y + yardRect.size.height * 0.5f
        )
        // Base yard gradient
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(pal.yardOuter, pal.dark),
                start = yardRect.topLeft,
                end = yardEnd
            ),
            topLeft = yardRect.topLeft,
            size = yardRect.size
        )
        // Subtle diagonal tabletop sheen + soft edge vignette
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (isClassic) 0.14f else 0.18f),
                    Color.Transparent,
                    Color.Black.copy(alpha = if (isClassic) 0.08f else 0.18f)
                ),
                start = yardRect.topLeft,
                end = yardEnd
            ),
            topLeft = yardRect.topLeft,
            size = yardRect.size
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, Color.Black.copy(alpha = if (isClassic) 0.06f else 0.16f)),
                center = yardCenter,
                radius = yardRect.size.width * 0.72f
            ),
            topLeft = yardRect.topLeft,
            size = yardRect.size
        )
        // Crisp luminous/brass yard border
        drawRect(
            color = if (theme.isDarkBoard) pal.primary.copy(alpha = 0.88f) else theme.innerBezel.copy(alpha = 0.62f),
            topLeft = yardRect.topLeft,
            size = yardRect.size,
            style = Stroke(width = if (theme.isDarkBoard) 2.2f else 1.5f)
        )

        // Recessed inner rounded yard pad with ambient drop shadow & crisp hairline rim
        val inset = cell * 0.72f
        val innerSize = Size(yardRect.size.width - inset * 2f, yardRect.size.height - inset * 2f)
        val cornerR = CornerRadius(cell * 0.58f, cell * 0.58f)
        val innerTL = Offset(yardRect.topLeft.x + inset, yardRect.topLeft.y + inset)
        drawRoundRect(
            color = Color.Black.copy(alpha = if (theme.isDarkBoard) 0.44f else 0.18f),
            topLeft = Offset(innerTL.x, innerTL.y + cell * 0.09f),
            size = innerSize,
            cornerRadius = cornerR
        )
        drawRoundRect(
            color = yardInnerBg,
            topLeft = innerTL,
            size = innerSize,
            cornerRadius = cornerR
        )
        drawRoundRect(
            color = if (theme.isDarkBoard) pal.primary.copy(alpha = 0.58f) else pal.primary.copy(alpha = 0.28f),
            topLeft = innerTL,
            size = innerSize,
            cornerRadius = cornerR,
            style = Stroke(width = 1.6f)
        )

        // 4 recessed circular base nests with soft inner shadow + metallic/tinted rim
        LudoEngine.BASE_SLOT_CENTERS[seatIdx]?.forEach { pt ->
            val slotCenter = transformGridOffset(pt.colF, pt.rowF, steps, cell)
            if (isClassic) {
                // Crisp solid vivid colored circular nests on pure white pad with subtle recessed cup depth
                drawCircle(
                    color = pal.primary,
                    radius = cell * 0.56f,
                    center = slotCenter
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.18f)),
                        center = Offset(slotCenter.x, slotCenter.y + cell * 0.08f),
                        radius = cell * 0.58f
                    ),
                    radius = cell * 0.56f,
                    center = slotCenter
                )
                drawCircle(
                    color = pal.dark.copy(alpha = 0.48f),
                    radius = cell * 0.56f,
                    center = slotCenter,
                    style = Stroke(width = 1.5f)
                )
            } else {
                // Outer soft halo
                drawCircle(
                    color = pal.primary.copy(alpha = if (theme.isDarkBoard) 0.24f else 0.16f),
                    radius = cell * 0.59f,
                    center = slotCenter
                )
                // Recessed cup fill + inner top shadow gradient
                drawCircle(
                    color = theme.nestFill,
                    radius = cell * 0.50f,
                    center = slotCenter
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = if (theme.isDarkBoard) 0.42f else 0.16f)),
                        center = Offset(slotCenter.x, slotCenter.y + cell * 0.10f),
                        radius = cell * 0.52f
                    ),
                    radius = cell * 0.50f,
                    center = slotCenter
                )
                // Metallic/tinted seat ring
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(pal.highlight, pal.primary, pal.dark),
                        start = Offset(slotCenter.x - cell * 0.5f, slotCenter.y - cell * 0.5f),
                        end = Offset(slotCenter.x + cell * 0.5f, slotCenter.y + cell * 0.5f)
                    ),
                    radius = cell * 0.50f,
                    center = slotCenter,
                    style = Stroke(width = cell * 0.098f)
                )
                // Crisp inner inset rim
                drawCircle(
                    color = Color.White.copy(alpha = if (theme.isDarkBoard) 0.18f else 0.58f),
                    radius = cell * 0.37f,
                    center = slotCenter,
                    style = Stroke(width = 1.2f)
                )
            }
        }
    }

    // 5. Razor-sharp etched 5-point Safe-Star Medallions on transformed {8, 21, 34, 47}
    LudoEngine.STAR_GLOBAL_INDICES.forEach { globalIdx ->
        val coord = LudoEngine.OUTER_LOOP[globalIdx]
        val center = transformGridOffset(coord.col + 0.5f, coord.row + 0.5f, steps, cell)
        val starPath = buildStarPath(
            centerX = center.x,
            centerY = center.y,
            outerR = cell * 0.35f,
            innerR = cell * 0.155f
        )
        if (isClassic) {
            // Crisp etched circular medallion ring behind classic arena safe star
            drawCircle(
                color = Color(0xFF000000).copy(alpha = 0.05f),
                radius = cell * 0.42f,
                center = center
            )
            drawCircle(
                color = Color(0xFF4B4B4B).copy(alpha = 0.24f),
                radius = cell * 0.42f,
                center = center,
                style = Stroke(width = 1.25f)
            )
            drawPath(path = starPath, color = Color(0xFFE8E8E8))
            drawPath(
                path = starPath,
                color = Color(0xFF4B4B4B),
                style = Stroke(width = 1.85f, join = StrokeJoin.Round)
            )
        } else {
            // Recessed etched medallion well + metallic bevel rim + luminous safe star
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        starColor.copy(alpha = if (theme.isDarkBoard) 0.28f else 0.22f),
                        starColor.copy(alpha = if (theme.isDarkBoard) 0.08f else 0.06f)
                    ),
                    center = Offset(center.x, center.y + cell * 0.04f),
                    radius = cell * 0.43f
                ),
                radius = cell * 0.42f,
                center = center
            )
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (theme.isDarkBoard) 0.28f else 0.52f),
                        starColor.copy(alpha = if (theme.isDarkBoard) 0.68f else 0.42f),
                        Color.Black.copy(alpha = if (theme.isDarkBoard) 0.45f else 0.16f)
                    ),
                    start = Offset(center.x - cell * 0.35f, center.y - cell * 0.35f),
                    end = Offset(center.x + cell * 0.35f, center.y + cell * 0.35f)
                ),
                radius = cell * 0.41f,
                center = center,
                style = Stroke(width = (cell * 0.045f).coerceAtLeast(1.25f))
            )
            drawCircle(
                color = starColor.copy(alpha = if (theme.isDarkBoard) 0.24f else 0.18f),
                radius = cell * 0.33f,
                center = center,
                style = Stroke(width = 0.9f)
            )
            drawPath(
                path = starPath,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.88f),
                        starColor,
                        starColor.copy(alpha = 0.82f)
                    ),
                    start = Offset(center.x - cell * 0.28f, center.y - cell * 0.28f),
                    end = Offset(center.x + cell * 0.28f, center.y + cell * 0.28f)
                )
            )
            drawPath(
                path = starPath,
                color = Color.White.copy(alpha = if (theme.isDarkBoard) 0.68f else 0.52f),
                style = Stroke(width = 1.15f, join = StrokeJoin.Round)
            )
        }
    }

    // 6. Directional Start Arrows on transformed {0, 13, 26, 39} rotated by -90f * rotationSteps
    listOf(
        0 to 0f,     // Red: canonical right
        13 to 90f,   // Green: canonical down
        26 to 180f,  // Yellow: canonical left
        39 to 270f   // Blue: canonical up
    ).forEach { (globalIdx, canonicalDeg) ->
        val coord = LudoEngine.OUTER_LOOP[globalIdx]
        val center = transformGridOffset(coord.col + 0.5f, coord.row + 0.5f, steps, cell)
        val arrowPath = buildArrowPath(
            centerX = center.x,
            centerY = center.y,
            radius = cell * 0.27f,
            angleDeg = canonicalDeg - 90f * steps
        )
        drawPath(
            path = arrowPath,
            color = Color.Black.copy(alpha = 0.28f),
            style = Stroke(
                width = cell * 0.165f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
        drawPath(
            path = arrowPath,
            color = Color.White,
            style = Stroke(
                width = cell * 0.118f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }

    // 7. Colored Home-Entry Arrows on the 4 outer approach squares pointing into each seat's Home Lane
    listOf(
        Triple(0, 50, 0f),    // Red: (7, 0) -> right into (7, 1)
        Triple(1, 11, 90f),   // Green: (0, 7) -> down into (1, 7)
        Triple(2, 24, 180f),  // Yellow: (7, 14) -> left into (7, 13)
        Triple(3, 37, 270f)   // Blue: (14, 7) -> up into (13, 7)
    ).forEach { (seatIdx, globalIdx, canonicalDeg) ->
        val coord = LudoEngine.OUTER_LOOP[globalIdx]
        val center = transformGridOffset(coord.col + 0.5f, coord.row + 0.5f, steps, cell)
        val pal = theme.seatPalette(seatIdx)
        val entryArrow = buildArrowPath(
            centerX = center.x,
            centerY = center.y,
            radius = cell * 0.24f,
            angleDeg = canonicalDeg - 90f * steps
        )
        drawPath(
            path = entryArrow,
            color = Color.Black.copy(alpha = if (theme.isDarkBoard) 0.45f else 0.22f),
            style = Stroke(
                width = cell * 0.155f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
        drawPath(
            path = entryArrow,
            color = pal.primary.copy(alpha = if (theme.isDarkBoard) 0.94f else 0.92f),
            style = Stroke(
                width = cell * 0.105f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }

    // 8. Center 3x3 Home Sanctuary Triangles with subtle sheen, crisp dividing bevels & refined golden crown emblem
    val redTri = transformedTriangle(6f to 6f, 7.5f to 7.5f, 6f to 9f)
    val greenTri = transformedTriangle(6f to 6f, 9f to 6f, 7.5f to 7.5f)
    val yellowTri = transformedTriangle(9f to 6f, 9f to 9f, 7.5f to 7.5f)
    val blueTri = transformedTriangle(6f to 9f, 7.5f to 7.5f, 9f to 9f)

    drawPath(redTri, color = theme.redSeat.primary)
    drawPath(greenTri, color = theme.greenSeat.primary)
    drawPath(yellowTri, color = theme.yellowSeat.primary)
    drawPath(blueTri, color = theme.blueSeat.primary)

    val cx = 7.5f * cell
    val cy = 7.5f * cell
    val leftX = 6f * cell
    val rightX = 9f * cell
    val topY = 6f * cell
    val bottomY = 9f * cell

    // Subtle sheen across the 3x3 center sanctuary
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(Color.White.copy(alpha = 0.14f), Color.Transparent, Color.Black.copy(alpha = 0.12f)),
            start = Offset(leftX, topY),
            end = Offset(rightX, bottomY)
        ),
        topLeft = Offset(leftX, topY),
        size = Size(3f * cell, 3f * cell)
    )

    if (isClassic) {
        drawLine(Color(0xFF424242), Offset(leftX, topY), Offset(rightX, bottomY), strokeWidth = 1.7f)
        drawLine(Color(0xFF424242), Offset(rightX, topY), Offset(leftX, bottomY), strokeWidth = 1.7f)
        drawRect(
            color = Color(0xFF424242),
            topLeft = Offset(leftX, topY),
            size = Size(3f * cell, 3f * cell),
            style = Stroke(width = 1.8f)
        )
    } else {
        val dividerColor = if (theme.isDarkBoard) Color(0xFF0A0D16) else Color.White.copy(alpha = 0.94f)
        drawLine(dividerColor, Offset(leftX, topY), Offset(rightX, bottomY), strokeWidth = 2.4f)
        drawLine(dividerColor, Offset(rightX, topY), Offset(leftX, bottomY), strokeWidth = 2.4f)
        drawRect(
            color = theme.innerBezel.copy(alpha = 0.94f),
            topLeft = Offset(leftX, topY),
            size = Size(3f * cell, 3f * cell),
            style = Stroke(width = 2.8f)
        )

        // Refined Center Sanctuary Medallion + Golden Crown Emblem
        val crownPath = buildCrownPath(cx, cy, cell * 0.44f)
        drawCircle(
            color = Color.Black.copy(alpha = 0.42f),
            radius = cell * 0.74f,
            center = Offset(cx, cy + cell * 0.06f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(theme.centerBg.copy(alpha = 0.96f), Color(0xFF090B12)),
                center = Offset(cx - cell * 0.18f, cy - cell * 0.18f),
                radius = cell * 0.82f
            ),
            radius = cell * 0.69f,
            center = Offset(cx, cy)
        )
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFFFF1B8), theme.innerBezel, Color(0xFF9C7624)),
                start = Offset(cx - cell * 0.65f, cy - cell * 0.65f),
                end = Offset(cx + cell * 0.65f, cy + cell * 0.65f)
            ),
            radius = cell * 0.69f,
            center = Offset(cx, cy),
            style = Stroke(width = cell * 0.095f)
        )
        drawPath(
            path = crownPath,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFFFF5C2), theme.centerCrownColor, Color(0xFFD9941A)),
                startY = cy - cell * 0.35f,
                endY = cy + cell * 0.30f
            )
        )
        drawPath(
            path = crownPath,
            color = Color.White.copy(alpha = 0.55f),
            style = Stroke(width = 1.1f, join = StrokeJoin.Round)
        )
    }

    // 9. Crisp hairline inner trim around 15x15 field
    val cornerPx = if (isClassic) 3.dp.toPx() else 12.dp.toPx()
    drawRoundRect(
        color = theme.innerBezel.copy(alpha = 0.80f),
        size = size,
        cornerRadius = CornerRadius(cornerPx, cornerPx),
        style = Stroke(width = 1.6.dp.toPx())
    )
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
    val hopTiltDeg: Float = 0f,
    val rotationZ: Float = 0f,
    val squashX: Float = 1f,
    val squashY: Float = 1f,
    val shadowScale: Float = 1f,
    val alpha: Float = 1f,
    val hitFlashAlpha: Float = 0f,
    val isAnimating: Boolean = false,
    val isRetreating: Boolean = false,
    val stackOrder: Int = 0
)

private fun computeTokenVisualPlacements(
    displayedTokens: Map<Int, List<Int>>,
    seatsToRender: List<Int>,
    rotationSteps: Int,
    activeHop: SingleStepHop?,
    hopProgress: Float,
    activeCaptureReturn: ActiveCaptureReturn?,
    captureReturnProgress: Float,
    activeAttackerStomp: ActiveStompToken?,
    attackerStompProgress: Float,
    activeVictimFlash: ActiveStompToken?,
    victimFlashProgress: Float,
    activeVictimBounce: ActiveStompToken?,
    victimBounceProgress: Float,
    contactSquashToken: ActiveStompToken? = null,
    contactSquashX: Float = 1f,
    contactSquashY: Float = 1f,
    contactShadowScale: Float = 1f,
    cellPx: Float,
    isClassicArena: Boolean = false,
    fourDpPx: Float = cellPx * 0.25f,
    includeDynamicOverlays: Boolean = true
): List<TokenVisualPlacement> {
    val result = ArrayList<TokenVisualPlacement>(16)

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

    // Balanced stacked-token mini-clusters (base nest 1.18x, solo track 1.0x, 2..4 stack 0.82x)
    groups.values.forEach { bucket ->
        val count = bucket.size
        val isSingleBaseNest = count == 1 && bucket.first().step == LudoEngine.BASE_STEP
        val scale = when {
            isSingleBaseNest -> 1.18f
            count <= 1 -> 1.0f
            count in 2..4 -> 0.82f
            else -> 0.68f
        }
        bucket.forEachIndexed { idx, ref ->
            val (stackDx, stackDy) = LudoEngine.tokenStackOffset(idx, count, cellPx)
            val (sxCenter, syCenter) = LudoEngine.boardPointToScreenCenter(
                colF = ref.basePoint.colF,
                rowF = ref.basePoint.rowF,
                boardSizePx = cellPx * 15f,
                seatRotationDeg = rotationSteps.mod(4) * 90,
                stackOffsetX = stackDx,
                stackOffsetY = stackDy
            )
            var sx = 1f
            var sy = 1f
            var shadowMul = 1f
            var tokenScale = scale
            var tokenAlpha = 1f
            var flashAlpha = 0f
            var isAnim = false

            if (includeDynamicOverlays && contactSquashToken?.seat == ref.seat && contactSquashToken.tokenIdx == ref.tokenIdx) {
                sx = contactSquashX
                sy = contactSquashY
                shadowMul = contactShadowScale
                isAnim = true
            }
            if (includeDynamicOverlays && activeVictimFlash?.seat == ref.seat && activeVictimFlash.tokenIdx == ref.tokenIdx) {
                // Captured pawn fades to .25 while shrinking to .88 in 125 ms
                val p = victimFlashProgress.coerceIn(0f, 1f)
                tokenAlpha = 1f - 0.75f * p
                tokenScale = scale * (1f - 0.12f * p)
                isAnim = true
            }

            result.add(
                TokenVisualPlacement(
                    seat = ref.seat,
                    tokenIdx = ref.tokenIdx,
                    center = Offset(sxCenter, syCenter),
                    scale = tokenScale,
                    liftPx = 0f,
                    liftFraction = 0f,
                    squashX = sx,
                    squashY = sy,
                    shadowScale = shadowMul,
                    alpha = tokenAlpha,
                    hitFlashAlpha = flashAlpha,
                    isAnimating = isAnim,
                    stackOrder = idx
                )
            )
        }
    }

    if (!includeDynamicOverlays) {
        return result
    }

    // Actively hopping token with crisp 4.dp parabolic vertical jump arc 4*p*(1-p)
    activeHop?.let { hop ->
        val t = hopProgress.coerceIn(0f, 1f)
        val fromPt = LudoEngine.tokenBoardCenter(hop.seat, hop.tokenIdx, hop.fromStep)
        val toPt = LudoEngine.tokenBoardCenter(hop.seat, hop.tokenIdx, hop.toStep)
        val fromOffset = transformGridOffset(fromPt.colF, fromPt.rowF, rotationSteps, cellPx)
        val toOffset = transformGridOffset(toPt.colF, toPt.rowF, rotationSteps, cellPx)
        val x = fromOffset.x + (toOffset.x - fromOffset.x) * t
        val y = fromOffset.y + (toOffset.y - fromOffset.y) * t
        val parabolic = sin(t * PI).toFloat().coerceIn(0f, 1f)
        val arcHeight = fourDpPx
        val tiltSign = if (toOffset.x >= fromOffset.x) 1f else -1f
        result.add(
            TokenVisualPlacement(
                seat = hop.seat,
                tokenIdx = hop.tokenIdx,
                center = Offset(x, y),
                scale = 1.0f + 0.22f * parabolic,
                liftPx = parabolic * arcHeight,
                liftFraction = parabolic,
                hopTiltDeg = parabolic * 3f * tiltSign,
                isAnimating = true
            )
        )
    }

    // Captured victim finishes returning silently to base at .25 alpha & .88 scale
    activeCaptureReturn?.let { ret ->
        val t = captureReturnProgress.coerceIn(0f, 1f)
        val fromPt = LudoEngine.tokenBoardCenter(ret.seat, ret.tokenIdx, ret.fromStep)
        val toPt = LudoEngine.tokenBoardCenter(ret.seat, ret.tokenIdx, LudoEngine.BASE_STEP)
        val fromOffset = transformGridOffset(fromPt.colF, fromPt.rowF, rotationSteps, cellPx)
        val toOffset = transformGridOffset(toPt.colF, toPt.rowF, rotationSteps, cellPx)
        val x = fromOffset.x + (toOffset.x - fromOffset.x) * t
        val y = fromOffset.y + (toOffset.y - fromOffset.y) * t
        result.add(
            TokenVisualPlacement(
                seat = ret.seat,
                tokenIdx = ret.tokenIdx,
                center = Offset(x, y),
                scale = 0.88f,
                liftPx = 0f,
                liftFraction = 0f,
                alpha = 0.25f + 0.75f * t,
                isAnimating = true,
                isRetreating = true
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
 * Crisp custom-drawn classic 4-color Ludo board emblem for Messages & Chat headers:
 * - 2x2 rounded squares (Red #F43F5E, Green #22C55E, Blue #3B82F6, Yellow #FACC15)
 * - Centered solid White circle with tiny dark espresso/navy center dot
 */
@Composable
fun LudoTopBarEmblem(
    hasActiveRoom: Boolean,
    size: Dp = 22.dp,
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
        val gap = w * (1.5f / 22f)
        val quad = (w - gap) / 2f
        val corner = CornerRadius(w * (2.5f / 22f), w * (2.5f / 22f))

        if (hasActiveRoom) {
            drawCircle(
                color = Color(0xFF22C55E).copy(alpha = glowAlpha * 0.42f),
                radius = w * 0.62f,
                center = Offset(w / 2f, h / 2f)
            )
        }

        // 2x2 tight vibrant rounded squares
        drawRoundRect(
            color = Color(0xFFF43F5E),
            topLeft = Offset(0f, 0f),
            size = Size(quad, quad),
            cornerRadius = corner
        )
        drawRoundRect(
            color = Color(0xFF22C55E),
            topLeft = Offset(quad + gap, 0f),
            size = Size(quad, quad),
            cornerRadius = corner
        )
        drawRoundRect(
            color = Color(0xFF3B82F6),
            topLeft = Offset(0f, quad + gap),
            size = Size(quad, quad),
            cornerRadius = corner
        )
        drawRoundRect(
            color = Color(0xFFFACC15),
            topLeft = Offset(quad + gap, quad + gap),
            size = Size(quad, quad),
            cornerRadius = corner
        )

        // Centered solid White circle (diameter = 8.dp @ 22.dp) + dark center dot (diameter = 2.5.dp @ 22.dp)
        val cx = w / 2f
        val cy = h / 2f
        drawCircle(
            color = Color.White,
            radius = w * (4.0f / 22f),
            center = Offset(cx, cy)
        )
        drawCircle(
            color = Color(0xFF18151C),
            radius = w * (1.25f / 22f),
            center = Offset(cx, cy)
        )

        // Subtle live active room indicator dot
        if (hasActiveRoom) {
            drawCircle(
                color = Color(0xFF14110F),
                radius = w * 0.16f,
                center = Offset(w * 0.88f, h * 0.14f)
            )
            drawCircle(
                color = Color(0xFF22C55E),
                radius = w * 0.11f,
                center = Offset(w * 0.88f, h * 0.14f)
            )
        }
    }
}

private val cbMicroPath = Path()

/**
 * Embossed high-contrast colorblind micro-shape per seat (`0..5`):
 * 0 = Dot, 1 = Triangle, 2 = Diamond, 3 = Square, 4 = Star, 5 = Ring.
 * Zero per-frame allocation (reuses module path only on Compose UI thread).
 */
internal fun DrawScope.drawLudoColorblindMicroShape(
    seat: Int,
    center: Offset,
    radius: Float,
    color: Color = Color.White,
    outlineColor: Color = Color(0xCC0D0D0F)
) {
    val r = radius.coerceAtLeast(1.5f)
    when (seat.mod(6)) {
        0 -> {
            drawCircle(color = outlineColor, radius = r * 1.15f, center = center)
            drawCircle(color = color, radius = r * 0.78f, center = center)
        }
        1 -> {
            cbMicroPath.reset()
            cbMicroPath.moveTo(center.x, center.y - r)
            cbMicroPath.lineTo(center.x + r * 0.92f, center.y + r * 0.75f)
            cbMicroPath.lineTo(center.x - r * 0.92f, center.y + r * 0.75f)
            cbMicroPath.close()
            drawPath(cbMicroPath, color = color)
            drawPath(cbMicroPath, color = outlineColor, style = cachedCbStroke(r * 0.25f))
        }
        2 -> {
            cbMicroPath.reset()
            cbMicroPath.moveTo(center.x, center.y - r * 1.05f)
            cbMicroPath.lineTo(center.x + r * 0.95f, center.y)
            cbMicroPath.lineTo(center.x, center.y + r * 1.05f)
            cbMicroPath.lineTo(center.x - r * 0.95f, center.y)
            cbMicroPath.close()
            drawPath(cbMicroPath, color = color)
            drawPath(cbMicroPath, color = outlineColor, style = cachedCbStroke(r * 0.25f))
        }
        3 -> {
            val s = r * 1.5f
            val tl = Offset(center.x - s * 0.5f, center.y - s * 0.5f)
            drawRect(color = color, topLeft = tl, size = Size(s, s))
            drawRect(color = outlineColor, topLeft = tl, size = Size(s, s), style = cachedCbStroke(r * 0.25f))
        }
        4 -> {
            cbMicroPath.reset()
            for (i in 0 until 10) {
                val ang = -PI / 2.0 + i * PI / 5.0
                val rad = if (i % 2 == 0) r * 1.08f else r * 0.48f
                val px = center.x + cos(ang).toFloat() * rad
                val py = center.y + sin(ang).toFloat() * rad
                if (i == 0) cbMicroPath.moveTo(px, py) else cbMicroPath.lineTo(px, py)
            }
            cbMicroPath.close()
            drawPath(cbMicroPath, color = color)
            drawPath(cbMicroPath, color = outlineColor, style = cachedCbStroke(r * 0.22f))
        }
        else -> {
            drawCircle(color = outlineColor, radius = r * 1.02f, center = center, style = cachedCbStroke((r * 0.55f).coerceAtLeast(1.2f)))
            drawCircle(color = color, radius = r * 0.92f, center = center, style = cachedCbStroke((r * 0.34f).coerceAtLeast(0.9f)))
        }
    }
}
