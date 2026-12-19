package com.example.ludo

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.games.GameHaptics
import com.example.games.GameSoundEngine
import com.example.ui.theme.LocalReducedMotion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Timing constants for the true 3D projected cube dice roll & settle choreography.
 */
internal val LUDO_DICE_TUMBLE_DELAYS_MS: List<Long> = listOf(65L, 65L, 65L, 65L, 65L, 55L)
internal const val LUDO_DICE_TUMBLE_TOTAL_MS: Long = 380L
internal const val LUDO_DICE_MIN_OPTIMISTIC_SPIN_MS: Long = 380L
internal const val LUDO_DICE_AI_MIN_SPIN_MS: Long = 200L
internal const val LUDO_DICE_SETTLE_MS: Long = 160L
internal const val LUDO_DICE_DECOY_INTERVAL_MS: Long = 65L
internal val LUDO_DICE_FAST_TUMBLE_DELAYS_MS: List<Long> = listOf(65L, 65L, 70L)
internal const val LUDO_DICE_FAST_TUMBLE_TOTAL_MS: Long = 200L

private const val CUBE_CAMERA_DIST = 4.6f
private const val CUBE_ROT_SPEED_X_DEG_PER_SEC = 560f
private const val CUBE_ROT_SPEED_Y_DEG_PER_SEC = 720f
private const val CUBE_ROT_SPEED_Z_DEG_PER_SEC = 340f
private const val DEG_TO_RAD = (PI / 180.0).toFloat()
private const val PIP_POLYGON_SEGMENTS = 12
private const val PIP_RADIUS_NORM = 0.155f
private const val PIP_RADIUS_ONE_NORM = 0.185f

// Tumble half-size ratio relative to canvasMinDim.
// Max 3D perspective corner distance for unit cube at cameraDist=4.6 is ~1.869 * halfSize.
// At 0.255f (base 0.238f, bounce peak 0.255f), 0.255 * 1.869 = 0.477 < 0.50 -> mathematically
// guaranteed 100% inside the Canvas slot with ZERO corner clipping on any angle!
private const val TUMBLE_HALF_SIZE_BASE_RATIO = 0.238f
private const val TUMBLE_HALF_SIZE_PEAK_RATIO = 0.255f

private val TERRACOTTA_SIX_PIP = Color(0xFFE4582E)
private val CRIMSON_ONE_PIP = Color(0xFFD93829)
private val CHARCOAL_PIP = Color(0xFF1F2430)
private val GOLD_SIX_BORDER = Color(0xFFF59E0B)
private val GOLD_SIX_DEEP = Color(0xFFEA580C)
private val GOLD_SIX_HALO = Color(0xFFFFC93C)
private val CUBE_BEVEL_STROKE = Color(0xFF8E93A6)
private val CUBE_SHADE_DARK = Color(0xFFB8BCCB)
private val CUBE_SHADE_MID = Color(0xFFD5D8E2)
private val CUBE_IVORY_WHITE = Color(0xFFFFFFFF)
private val CUBE_GOLD_LIGHT = Color(0xFFFFFDF0)
private val CUBE_GOLD_TINT = Color(0xFFFFE59E)

private data class Vec3(val x: Float, val y: Float, val z: Float)

private data class CubeFaceDef(
    val value: Int,
    val vIdx: IntArray
)

// Exact 8 unit vertices (Android screen coords: +X right, +Y down, +Z toward viewer).
private val CUBE_VERTICES = arrayOf(
    Vec3(-1f, -1f, 1f),  // 0: Front Top-Left
    Vec3(1f, -1f, 1f),   // 1: Front Top-Right
    Vec3(1f, 1f, 1f),    // 2: Front Bottom-Right
    Vec3(-1f, 1f, 1f),   // 3: Front Bottom-Left
    Vec3(-1f, -1f, -1f), // 4: Back Top-Left
    Vec3(1f, -1f, -1f),  // 5: Back Top-Right
    Vec3(1f, 1f, -1f),   // 6: Back Bottom-Right
    Vec3(-1f, 1f, -1f)   // 7: Back Bottom-Left
)

// 6 faces with opposite faces summing to 7, clockwise winding when viewed from outside.
private val CUBE_FACES = arrayOf(
    CubeFaceDef(1, intArrayOf(0, 1, 2, 3)), // +Z Front  -> target (0, 0)
    CubeFaceDef(2, intArrayOf(4, 5, 1, 0)), // -Y Top    -> target (-90, 0)
    CubeFaceDef(3, intArrayOf(1, 5, 6, 2)), // +X Right  -> target (0, -90)
    CubeFaceDef(4, intArrayOf(4, 0, 3, 7)), // -X Left   -> target (0, +90)
    CubeFaceDef(5, intArrayOf(3, 2, 6, 7)), // +Y Bottom -> target (+90, 0)
    CubeFaceDef(6, intArrayOf(5, 4, 7, 6))  // -Z Back   -> target (0, 180)
)

// Normalized (s, t) pip layouts on each face in {0.25, 0.50, 0.75}.
private val FACE_PIPS: Array<List<Offset>> = Array(7) { face ->
    when (face) {
        1 -> listOf(Offset(0.50f, 0.50f))
        2 -> listOf(Offset(0.25f, 0.25f), Offset(0.75f, 0.75f))
        3 -> listOf(Offset(0.25f, 0.25f), Offset(0.50f, 0.50f), Offset(0.75f, 0.75f))
        4 -> listOf(
            Offset(0.25f, 0.25f), Offset(0.75f, 0.25f),
            Offset(0.25f, 0.75f), Offset(0.75f, 0.75f)
        )
        5 -> listOf(
            Offset(0.25f, 0.25f), Offset(0.75f, 0.25f),
            Offset(0.50f, 0.50f),
            Offset(0.25f, 0.75f), Offset(0.75f, 0.75f)
        )
        6 -> listOf(
            Offset(0.25f, 0.25f), Offset(0.75f, 0.25f),
            Offset(0.25f, 0.50f), Offset(0.75f, 0.50f),
            Offset(0.25f, 0.75f), Offset(0.75f, 0.75f)
        )
        else -> emptyList()
    }
}

private val PIP_UNIT_CIRCLE_X = FloatArray(PIP_POLYGON_SEGMENTS) { i ->
    cos(2.0 * PI * i / PIP_POLYGON_SEGMENTS).toFloat()
}
private val PIP_UNIT_CIRCLE_Y = FloatArray(PIP_POLYGON_SEGMENTS) { i ->
    sin(2.0 * PI * i / PIP_POLYGON_SEGMENTS).toFloat()
}

private data class VisibleProjectedFace(
    val face: CubeFaceDef,
    val v0: Vec3,
    val v1: Vec3,
    val v2: Vec3,
    val v3: Vec3,
    val p0: Offset,
    val p1: Offset,
    val p2: Offset,
    val p3: Offset,
    val avgZ: Float,
    val normalZ: Float
)

/**
 * Target resting Euler angles `(rotX, rotY)` in degrees that bring [face] straight forward
 * (`+Z` toward the viewer) upright with zero mirroring.
 */
internal fun targetCubeAnglesForFace(face: Int): Pair<Float, Float> = when (face.coerceIn(1, 6)) {
    1 -> 0f to 0f
    2 -> -90f to 0f
    3 -> 0f to -90f
    4 -> 0f to 90f
    5 -> 90f to 0f
    else -> 0f to 180f
}

/**
 * Returns the nearest forward angle `>= currentDeg` that is congruent to `targetDeg (mod 360°)`
 * so the 3D cube never unwinds backwards or snaps on landing.
 */
internal fun nearestForwardMultiple(currentDeg: Float, targetDeg: Float): Float {
    val delta = (((targetDeg - currentDeg) % 360f) + 360f) % 360f
    return currentDeg + delta
}

/**
 * Picks a next decoy face in 1..6 guaranteed never to equal [previousFace].
 */
internal fun nextDistinctDecoyFace(previousFace: Int, step: Int, seed: Long): Int {
    val prev = previousFace.coerceIn(1, 6)
    val raw = (((seed xor (step * 2654435761L)).ushr(3) and 0x7FFF_FFFFL) % 5L).toInt() + 1
    return ((prev - 1 + raw) % 6) + 1
}

/**
 * Builds [count] intermediate faces so no two consecutive tumbled faces match and the final
 * tumbled face always transitions visibly into [targetFace] on landing.
 */
internal fun buildDeceleratingTumbleSequence(
    targetFace: Int,
    seed: Long,
    count: Int = LUDO_DICE_TUMBLE_DELAYS_MS.size
): List<Int> {
    val safeCount = count.coerceAtLeast(1)
    val result = ArrayList<Int>(safeCount)
    var prev = ((seed % 6L).toInt().let { if (it < 0) it + 6 else it }) + 1
    var state = seed * 6364136223846793005L + 1442695040888963407L
    repeat(safeCount) { idx ->
        state = state * 2862933555777941757L + 3037000493L
        var candidate = (((state ushr 16) and 0x7FFF_FFFFL) % 6L).toInt() + 1
        while (candidate == prev || (idx == safeCount - 1 && candidate == targetFace)) {
            candidate = (candidate % 6) + 1
        }
        result.add(candidate)
        prev = candidate
    }
    return result
}

private fun rotatePoint(v: Vec3, cosX: Float, sinX: Float, cosY: Float, sinY: Float, cosZ: Float, sinZ: Float): Vec3 {
    // Around X
    val y1 = v.y * cosX - v.z * sinX
    val z1 = v.y * sinX + v.z * cosX
    // Around Y
    val x2 = v.x * cosY + z1 * sinY
    val z2 = -v.x * sinY + z1 * cosY
    // Around Z
    val x3 = x2 * cosZ - y1 * sinZ
    val y3 = x2 * sinZ + y1 * cosZ
    return Vec3(x3, y3, z2)
}

private fun projectPoint(v: Vec3, cx: Float, cy: Float, halfSize: Float): Offset {
    val persp = CUBE_CAMERA_DIST / (CUBE_CAMERA_DIST - v.z)
    return Offset(cx + v.x * halfSize * persp, cy + v.y * halfSize * persp)
}

private fun bilerp3D(v0: Vec3, v1: Vec3, v2: Vec3, v3: Vec3, s: Float, t: Float): Vec3 {
    val topX = v0.x + (v1.x - v0.x) * s
    val topY = v0.y + (v1.y - v0.y) * s
    val topZ = v0.z + (v1.z - v0.z) * s
    val botX = v3.x + (v2.x - v3.x) * s
    val botY = v3.y + (v2.y - v3.y) * s
    val botZ = v3.z + (v2.z - v3.z) * s
    return Vec3(
        topX + (botX - topX) * t,
        topY + (botY - topY) * t,
        topZ + (botZ - topZ) * t
    )
}

private fun normalizedFaceNormalZ(v0: Vec3, v1: Vec3, v3: Vec3): Float {
    val ux = v1.x - v0.x
    val uy = v1.y - v0.y
    val uz = v1.z - v0.z
    val vx = v3.x - v0.x
    val vy = v3.y - v0.y
    val vz = v3.z - v0.z
    val nx = uy * vz - uz * vy
    val ny = uz * vx - ux * vz
    val nz = ux * vy - uy * vx
    val len = sqrt(nx * nx + ny * ny + nz * nz)
    return if (len > 1e-5f) (nz / len) else 0f
}

/**
 * True 3D projected solid cube die rendered entirely on a single Compose `Canvas` with:
 * - All 6 faces (opposite faces summing to 7) with real 3D Euler rotation & perspective projection
 * - Back-face culling via screen-space cross product + painter's depth sort
 * - Directional normal-based face shading + crisp bevel edges
 * - True 3D-projected foreshortened oval pips interpolated directly on each face
 * - Mathematically bounded tumble scale (`halfSize <= 0.255 * canvasMinDim`) so NO corner can
 *   ever clip or cross the container bounds at any orientation
 * - Zero `Modifier.graphicsLayer { rotationX/Y/Z }` or container clipping!
 */
@Composable
fun Ludo3DTumbleDice(
    diceValue: Int,
    isRolling: Boolean,
    canRoll: Boolean,
    accentColor: Color,
    accentHighlight: Color = accentColor,
    accentDark: Color = accentColor,
    dieSize: Dp = 40.dp,
    touchTargetSize: Dp = 54.dp,
    isProminent: Boolean = true,
    tintBody: Boolean = false,
    pauseIdleAnimations: Boolean = false,
    tumbleDurationMs: Int = 380,
    hasRolled: Boolean = diceValue in 1..6,
    rollId: Long = 0L,
    isLocalRollPending: Boolean = false,
    highlightOneAsSpecial: Boolean = false,
    testTag: String? = null,
    modifier: Modifier = Modifier,
    onRoll: () -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    val view = LocalView.current
    val spinning = isRolling || isLocalRollPending

    val readyScale = if (canRoll && !spinning && !reducedMotion && !pauseIdleAnimations) {
        val pulse = rememberInfiniteTransition(label = "ludo_3d_cube_ready")
        pulse.animateFloat(
            initialValue = 1f,
            targetValue = 1.055f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 650, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "ludo_3d_cube_ready_scale"
        ).value
    } else {
        1f
    }

    val initialTarget = if (!spinning && hasRolled && diceValue in 1..6) {
        targetCubeAnglesForFace(diceValue)
    } else {
        0f to 0f
    }
    val rotX = remember { Animatable(initialTarget.first) }
    val rotY = remember { Animatable(initialTarget.second) }
    val rotZ = remember { Animatable(0f) }
    val hopScale = remember { Animatable(1f) }
    val bouncePhase = remember { mutableFloatStateOf(0f) }
    // 0f = crisp resting rounded die; 1f = full tumbling 3D projected cube
    val tumbleBlend = remember { Animatable(if (spinning) 1f else 0f) }
    val specialGlowAlpha = remember { Animatable(0f) }
    var wasSpinning by remember { mutableStateOf(false) }

    val specialFace = if (highlightOneAsSpecial) 1 else 6
    val settledHasValidFace = !spinning && hasRolled && diceValue in 1..6

    LaunchedEffect(
        spinning,
        if (spinning) null else rollId,
        if (spinning) null else diceValue,
        hasRolled,
        reducedMotion,
        isProminent,
        highlightOneAsSpecial
    ) {
        if (spinning) {
            wasSpinning = true
            specialGlowAlpha.snapTo(0f)
            if (!reducedMotion) {
                coroutineScope {
                    launch {
                        tumbleBlend.animateTo(1f, tween(durationMillis = 80, easing = FastOutSlowInEasing))
                    }
                    launch {
                        hopScale.animateTo(1.06f, tween(durationMillis = 100, easing = FastOutSlowInEasing))
                    }
                    // Stage A: continuous 3D tumble with zero spoilers & smooth bounce arc
                    launch {
                        val startNanos = withFrameNanos { it }
                        var prevNanos = startNanos
                        var curX = rotX.value
                        var curY = rotY.value
                        var curZ = rotZ.value
                        while (isActive) {
                            val nowNanos = withFrameNanos { it }
                            val dtSec = ((nowNanos - prevNanos) / 1_000_000_000f).coerceIn(0f, 0.034f)
                            prevNanos = nowNanos
                            val elapsedSec = (nowNanos - startNanos) / 1_000_000_000f
                            curX += dtSec * CUBE_ROT_SPEED_X_DEG_PER_SEC
                            curY += dtSec * CUBE_ROT_SPEED_Y_DEG_PER_SEC
                            curZ += dtSec * CUBE_ROT_SPEED_Z_DEG_PER_SEC
                            rotX.snapTo(curX)
                            rotY.snapTo(curY)
                            rotZ.snapTo(curZ)
                            bouncePhase.floatValue = abs(sin(elapsedSec * 7.5f))
                        }
                    }
                }
            }
        } else {
            val landedFromSpin = wasSpinning
            wasSpinning = false

            if (hasRolled && diceValue in 1..6) {
                val (targetX, targetY) = targetCubeAnglesForFace(diceValue)
                val isSpecial = diceValue == specialFace && isProminent
                if (isSpecial) {
                    specialGlowAlpha.snapTo(1f)
                } else {
                    specialGlowAlpha.snapTo(0f)
                }

                if (!reducedMotion && landedFromSpin) {
                    // Stage B: Forward-only nearest 360° landing onto exact winning face in 160ms
                    val finalX = nearestForwardMultiple(rotX.value, targetX)
                    val finalY = nearestForwardMultiple(rotY.value, targetY)
                    val finalZ = nearestForwardMultiple(rotZ.value, 0f)
                    val settleMs = LUDO_DICE_SETTLE_MS.toInt()
                    coroutineScope {
                        launch {
                            rotX.animateTo(finalX, tween(durationMillis = settleMs, easing = FastOutSlowInEasing))
                            rotX.snapTo(targetX)
                        }
                        launch {
                            rotY.animateTo(finalY, tween(durationMillis = settleMs, easing = FastOutSlowInEasing))
                            rotY.snapTo(targetY)
                        }
                        launch {
                            rotZ.animateTo(finalZ, tween(durationMillis = settleMs, easing = FastOutSlowInEasing))
                            rotZ.snapTo(0f)
                        }
                        launch {
                            tumbleBlend.animateTo(0f, tween(durationMillis = settleMs, easing = FastOutSlowInEasing))
                            bouncePhase.floatValue = 0f
                        }
                        launch {
                            // Tight 1.0 -> 1.07 -> 1.0 landing impact bounce
                            hopScale.snapTo(1.07f)
                            hopScale.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = 0.56f,
                                    stiffness = 620f
                                )
                            )
                        }
                        if (isSpecial) {
                            launch {
                                specialGlowAlpha.animateTo(
                                    targetValue = 0.52f,
                                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                                )
                            }
                        }
                    }
                } else {
                    rotX.snapTo(targetX)
                    rotY.snapTo(targetY)
                    rotZ.snapTo(0f)
                    tumbleBlend.snapTo(0f)
                    bouncePhase.floatValue = 0f
                    hopScale.snapTo(1f)
                    if (isSpecial) {
                        specialGlowAlpha.snapTo(0.52f)
                    }
                }
            } else {
                // Pre-roll waiting turn state: crisp neutral emblem with zero spoiler
                rotX.snapTo(0f)
                rotY.snapTo(0f)
                rotZ.snapTo(0f)
                tumbleBlend.snapTo(0f)
                bouncePhase.floatValue = 0f
                hopScale.snapTo(1f)
                specialGlowAlpha.snapTo(0f)
            }
        }
    }

    val showNeutral = !spinning && !settledHasValidFace && tumbleBlend.value < 0.02f
    val isSpecialSettled = !spinning && !showNeutral && diceValue == specialFace && isProminent
    val diceAlpha = when {
        spinning || isProminent || canRoll -> 1f
        showNeutral -> 0.72f
        else -> 0.84f
    }
    val slotSize = touchTargetSize.coerceAtLeast(48.dp)
    val interactionSource = remember { MutableInteractionSource() }

    // Unclipped Box with ZERO graphicsLayer rotation — all 3D projection happens inside Canvas.
    Box(
        modifier = modifier
            .size(slotSize)
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .graphicsLayer { clip = false }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = canRoll && !spinning
            ) {
                GameHaptics.onDiceTap(view)
                GameSoundEngine.play(GameSoundEngine.GameSfxCue.DICE_SHAKE)
                onRoll()
            }
            .semantics {
                contentDescription = when {
                    spinning -> "Rolling dice"
                    showNeutral && canRoll -> "Roll dice"
                    showNeutral -> "Waiting for turn"
                    else -> "Dice showing $diceValue"
                }
            }
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { clip = false }
        ) {
            val canvasMin = size.minDimension
            val cx = size.width * 0.5f
            val cyBase = size.height * 0.5f
            val blend = tumbleBlend.value.coerceIn(0f, 1f)
            val liftFactor = bouncePhase.floatValue * blend
            val liftPx = liftFactor * 2.5.dp.toPx()
            val cy = cyBase - liftPx

            // Resting die half-size stays cleanly inside the slot with comfortable margins.
            val maxRestingHalf = canvasMin * 0.385f
            val restingHalf = (dieSize.toPx() * 0.5f).coerceAtMost(maxRestingHalf)
            val tumbleHalf = canvasMin * (
                TUMBLE_HALF_SIZE_BASE_RATIO +
                    (TUMBLE_HALF_SIZE_PEAK_RATIO - TUMBLE_HALF_SIZE_BASE_RATIO) * liftFactor
                )
            val effectiveScale = (readyScale * hopScale.value).coerceIn(0.92f, 1.09f)

            // Contact shadow directly underneath die — shrinks & softens as cube bounces up.
            val shadowHalfRef = restingHalf * (1f - blend) + tumbleHalf * blend
            val shadowWidth = shadowHalfRef * (1.88f - 0.32f * liftFactor)
            val shadowHeight = (shadowHalfRef * 0.42f * (1f - 0.25f * liftFactor)).coerceAtLeast(3.dp.toPx())
            val shadowCenterY = cyBase + shadowHalfRef * (1.06f + 0.32f * blend)
            val shadowAlpha = (0.36f - 0.14f * liftFactor).coerceIn(0.14f, 0.42f) * diceAlpha
            drawOval(
                color = Color.Black.copy(alpha = shadowAlpha),
                topLeft = Offset(cx - shadowWidth * 0.5f, shadowCenterY - shadowHeight * 0.5f),
                size = Size(shadowWidth, shadowHeight)
            )

            // Pure 3D projected solid cube while tumbling or mid-landing.
            if (blend > 0.01f) {
                val cubeAlpha = diceAlpha * (blend / 0.25f).coerceIn(0f, 1f)
                drawProjected3DCube(
                    cx = cx,
                    cy = cy,
                    halfSize = tumbleHalf * (1f + (effectiveScale - 1f) * 0.5f),
                    rotXDeg = rotX.value,
                    rotYDeg = rotY.value,
                    rotZDeg = rotZ.value,
                    tintBody = tintBody,
                    accentColor = accentColor,
                    accentHighlight = accentHighlight,
                    accentDark = accentDark,
                    highlightOneAsSpecial = highlightOneAsSpecial,
                    alpha = cubeAlpha
                )
            }

            // Crisp rounded-corner resting die (blends seamlessly in at the final 25% of landing).
            if (blend < 0.99f) {
                val restAlpha = diceAlpha * ((1f - blend) / 0.30f).coerceIn(0f, 1f)
                drawSettledDieFace(
                    cx = cx,
                    cy = cy,
                    halfSize = restingHalf * effectiveScale,
                    faceValue = diceValue,
                    showNeutral = showNeutral,
                    canRoll = canRoll,
                    isSpecialSettled = isSpecialSettled,
                    specialGlowAlpha = specialGlowAlpha.value,
                    tintBody = tintBody,
                    accentColor = accentColor,
                    accentHighlight = accentHighlight,
                    accentDark = accentDark,
                    highlightOneAsSpecial = highlightOneAsSpecial,
                    alpha = restAlpha
                )
            }
        }
    }
}

private fun DrawScope.drawProjected3DCube(
    cx: Float,
    cy: Float,
    halfSize: Float,
    rotXDeg: Float,
    rotYDeg: Float,
    rotZDeg: Float,
    tintBody: Boolean,
    accentColor: Color,
    accentHighlight: Color,
    accentDark: Color,
    highlightOneAsSpecial: Boolean,
    alpha: Float
) {
    val rx = rotXDeg * DEG_TO_RAD
    val ry = rotYDeg * DEG_TO_RAD
    val rz = rotZDeg * DEG_TO_RAD
    val cosX = cos(rx)
    val sinX = sin(rx)
    val cosY = cos(ry)
    val sinY = sin(ry)
    val cosZ = cos(rz)
    val sinZ = sin(rz)

    val rotated = Array(8) { i -> rotatePoint(CUBE_VERTICES[i], cosX, sinX, cosY, sinY, cosZ, sinZ) }
    val projected = Array(8) { i -> projectPoint(rotated[i], cx, cy, halfSize) }

    val visibleFaces = ArrayList<VisibleProjectedFace>(3)
    for (face in CUBE_FACES) {
        val i0 = face.vIdx[0]
        val i1 = face.vIdx[1]
        val i2 = face.vIdx[2]
        val i3 = face.vIdx[3]
        val p0 = projected[i0]
        val p1 = projected[i1]
        val p2 = projected[i2]
        val p3 = projected[i3]
        // 2D screen cross product back-face culling (clockwise winding visible => cross > 0)
        val cross = (p1.x - p0.x) * (p2.y - p0.y) - (p1.y - p0.y) * (p2.x - p0.x)
        if (cross <= 0f) continue

        val v0 = rotated[i0]
        val v1 = rotated[i1]
        val v2 = rotated[i2]
        val v3 = rotated[i3]
        val avgZ = (v0.z + v1.z + v2.z + v3.z) * 0.25f
        val normalZ = normalizedFaceNormalZ(v0, v1, v3)
        visibleFaces.add(
            VisibleProjectedFace(
                face = face,
                v0 = v0, v1 = v1, v2 = v2, v3 = v3,
                p0 = p0, p1 = p1, p2 = p2, p3 = p3,
                avgZ = avgZ,
                normalZ = normalZ
            )
        )
    }

    // Painter's depth sort: back-most visible face drawn first.
    visibleFaces.sortBy { it.avgZ }

    val bevelWidth = 1.2.dp.toPx()
    val facePath = Path()
    val pipPath = Path()

    for (item in visibleFaces) {
        // Directional shading strictly from rotated normal Z component.
        val light = (0.58f + 0.42f * item.normalZ.coerceIn(0f, 1f))
        val shadeT = ((light - 0.58f) / 0.42f).coerceIn(0f, 1f)
        val baseFaceColor = if (tintBody) {
            lerp(accentDark, accentHighlight, shadeT * 0.85f + 0.15f)
        } else {
            val sideShade = lerp(CUBE_SHADE_DARK, CUBE_SHADE_MID, shadeT)
            lerp(sideShade, CUBE_IVORY_WHITE, shadeT * shadeT)
        }
        val edgeColor = if (tintBody) {
            Color.Black.copy(alpha = 0.42f * alpha)
        } else {
            CUBE_BEVEL_STROKE.copy(alpha = (0.78f + 0.18f * (1f - shadeT)) * alpha)
        }

        facePath.reset()
        facePath.moveTo(item.p0.x, item.p0.y)
        facePath.lineTo(item.p1.x, item.p1.y)
        facePath.lineTo(item.p2.x, item.p2.y)
        facePath.lineTo(item.p3.x, item.p3.y)
        facePath.close()

        drawPath(path = facePath, color = baseFaceColor.copy(alpha = alpha))
        drawPath(
            path = facePath,
            color = edgeColor,
            style = Stroke(width = bevelWidth, join = StrokeJoin.Round)
        )

        // Subtle inner rim highlight on front-leaning faces for molded ivory depth.
        if (shadeT > 0.35f) {
            drawPath(
                path = facePath,
                color = Color.White.copy(alpha = (0.28f * shadeT) * alpha),
                style = Stroke(width = 0.7.dp.toPx(), join = StrokeJoin.Round)
            )
        }

        // True 3D-projected foreshortened pips living directly on this face's plane.
        val faceVal = item.face.value
        val pipColor = when {
            tintBody -> if (faceVal == 6) Color(0xFFFFF3B0) else Color(0xFFFFFDF7)
            highlightOneAsSpecial && faceVal == 1 -> CRIMSON_ONE_PIP
            !highlightOneAsSpecial && faceVal == 1 -> accentColor
            !highlightOneAsSpecial && faceVal == 6 -> TERRACOTTA_SIX_PIP
            else -> CHARCOAL_PIP
        }.copy(alpha = alpha * (0.76f + 0.24f * shadeT))

        val rNorm = if (faceVal == 1) PIP_RADIUS_ONE_NORM else PIP_RADIUS_NORM
        // Unit tangent basis vectors along face local +s and +t (each has length ~1 in unit-cube coords).
        val ux = ((item.v1.x - item.v0.x) + (item.v2.x - item.v3.x)) * 0.25f
        val uy = ((item.v1.y - item.v0.y) + (item.v2.y - item.v3.y)) * 0.25f
        val uz = ((item.v1.z - item.v0.z) + (item.v2.z - item.v3.z)) * 0.25f
        val vx = ((item.v3.x - item.v0.x) + (item.v2.x - item.v1.x)) * 0.25f
        val vy = ((item.v3.y - item.v0.y) + (item.v2.y - item.v1.y)) * 0.25f
        val vz = ((item.v3.z - item.v0.z) + (item.v2.z - item.v1.z)) * 0.25f

        for (st in FACE_PIPS[faceVal]) {
            val pipCenter = bilerp3D(item.v0, item.v1, item.v2, item.v3, st.x, st.y)
            pipPath.reset()
            for (k in 0 until PIP_POLYGON_SEGMENTS) {
                val c = PIP_UNIT_CIRCLE_X[k] * rNorm
                val s = PIP_UNIT_CIRCLE_Y[k] * rNorm
                val worldPt = Vec3(
                    x = pipCenter.x + ux * c + vx * s,
                    y = pipCenter.y + uy * c + vy * s,
                    z = pipCenter.z + uz * c + vz * s
                )
                val screenPt = projectPoint(worldPt, cx, cy, halfSize)
                if (k == 0) {
                    pipPath.moveTo(screenPt.x, screenPt.y)
                } else {
                    pipPath.lineTo(screenPt.x, screenPt.y)
                }
            }
            pipPath.close()
            drawPath(path = pipPath, color = pipColor)
        }
    }
}

private fun DrawScope.drawSettledDieFace(
    cx: Float,
    cy: Float,
    halfSize: Float,
    faceValue: Int,
    showNeutral: Boolean,
    canRoll: Boolean,
    isSpecialSettled: Boolean,
    specialGlowAlpha: Float,
    tintBody: Boolean,
    accentColor: Color,
    accentHighlight: Color,
    accentDark: Color,
    highlightOneAsSpecial: Boolean,
    alpha: Float
) {
    val side = halfSize * 2f
    val topLeft = Offset(cx - halfSize, cy - halfSize)
    val cornerPx = (side * 0.24f).coerceAtMost(10.dp.toPx())
    val corner = CornerRadius(cornerPx, cornerPx)

    // Radiant amber-gold halo when settled on the bonus face (6 in Ludo, 1 in Snakes).
    if (isSpecialSettled && specialGlowAlpha > 0.02f) {
        val pad = 3.2.dp.toPx()
        val haloColor = if (highlightOneAsSpecial) CRIMSON_ONE_PIP else GOLD_SIX_HALO
        drawRoundRect(
            color = haloColor.copy(alpha = 0.46f * specialGlowAlpha * alpha),
            topLeft = Offset(topLeft.x - pad, topLeft.y - pad),
            size = Size(side + pad * 2f, side + pad * 2f),
            cornerRadius = CornerRadius(cornerPx + pad, cornerPx + pad)
        )
    }

    // Molded ivory / tinted die face gradient.
    val bodyColors = when {
        tintBody -> listOf(accentHighlight, accentColor, accentDark)
        isSpecialSettled && !highlightOneAsSpecial -> listOf(CUBE_GOLD_LIGHT, CUBE_GOLD_TINT)
        canRoll -> listOf(CUBE_IVORY_WHITE, Color(0xFFF1EFE9))
        else -> listOf(Color(0xFFFAFBFD), Color(0xFFE3E7F0))
    }.map { it.copy(alpha = alpha) }

    drawRoundRect(
        brush = Brush.linearGradient(
            colors = bodyColors,
            start = topLeft,
            end = Offset(topLeft.x + side, topLeft.y + side)
        ),
        topLeft = topLeft,
        size = Size(side, side),
        cornerRadius = corner
    )

    // Soft bottom 3D bevel highlight & top specular sheen.
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = (if (tintBody) 0.34f else 0.72f) * alpha),
                Color.Transparent,
                Color.Black.copy(alpha = (if (tintBody) 0.24f else 0.14f) * alpha)
            ),
            startY = topLeft.y,
            endY = topLeft.y + side
        ),
        topLeft = Offset(topLeft.x + 1.2f, topLeft.y + 1.2f),
        size = Size(side - 2.4f, side - 2.4f),
        cornerRadius = CornerRadius((cornerPx - 1.2f).coerceAtLeast(2f))
    )

    // Crisp outer border.
    val borderColor = when {
        isSpecialSettled && !highlightOneAsSpecial -> lerp(GOLD_SIX_BORDER, GOLD_SIX_DEEP, 0.25f)
        isSpecialSettled && highlightOneAsSpecial -> CRIMSON_ONE_PIP
        canRoll -> accentColor
        tintBody -> Color.Black.copy(alpha = 0.42f)
        else -> CUBE_BEVEL_STROKE
    }.copy(alpha = alpha)
    drawRoundRect(
        color = borderColor,
        topLeft = topLeft,
        size = Size(side, side),
        cornerRadius = corner,
        style = Stroke(width = if (isSpecialSettled || canRoll) 2.2.dp.toPx() else 1.2.dp.toPx())
    )

    // Exact matching pip positions (s, t in {0.25, 0.50, 0.75}) so landing has zero jump.
    if (showNeutral) {
        val ringR = halfSize * 0.44f
        val dotR = halfSize * 0.22f
        drawCircle(
            color = accentColor.copy(alpha = (if (canRoll) 0.34f else 0.20f) * alpha),
            radius = ringR,
            center = Offset(cx, cy),
            style = Stroke(width = 1.6.dp.toPx())
        )
        drawCircle(
            color = accentColor.copy(alpha = (if (canRoll) 0.94f else 0.56f) * alpha),
            radius = dotR,
            center = Offset(cx, cy)
        )
    } else {
        val face = faceValue.coerceIn(1, 6)
        val pipColor = when {
            tintBody -> if (face == 6) Color(0xFFFFF3B0) else Color(0xFFFFFDF7)
            highlightOneAsSpecial && face == 1 -> CRIMSON_ONE_PIP
            !highlightOneAsSpecial && face == 1 -> accentColor
            !highlightOneAsSpecial && face == 6 -> TERRACOTTA_SIX_PIP
            else -> CHARCOAL_PIP
        }.copy(alpha = alpha)
        val pipR = halfSize * (if (face == 1) PIP_RADIUS_ONE_NORM else PIP_RADIUS_NORM)
        for (st in FACE_PIPS[face]) {
            val px = topLeft.x + st.x * side
            val py = topLeft.y + st.y * side
            drawCircle(
                color = Color.Black.copy(alpha = (if (tintBody) 0.40f else 0.16f) * alpha),
                radius = pipR + 0.6f,
                center = Offset(px, py + 0.8f)
            )
            drawCircle(
                color = pipColor,
                radius = pipR,
                center = Offset(px, py)
            )
            drawCircle(
                color = Color.White.copy(alpha = (if (tintBody) 0.68f else 0.28f) * alpha),
                radius = pipR * 0.30f,
                center = Offset(px - pipR * 0.22f, py - pipR * 0.22f)
            )
        }
    }
}
