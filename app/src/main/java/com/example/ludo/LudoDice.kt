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
 * Timing constants for the unified true 3D rounded-cube dice roll & settle choreography.
 */
internal val LUDO_DICE_TUMBLE_DELAYS_MS: List<Long> = listOf(65L, 65L, 65L, 65L, 60L, 50L)
internal const val LUDO_DICE_TUMBLE_TOTAL_MS: Long = 370L
internal const val LUDO_DICE_MIN_OPTIMISTIC_SPIN_MS: Long = 340L
internal const val LUDO_DICE_MAX_OPTIMISTIC_SPIN_MS: Long = 2_600L
internal const val LUDO_DICE_AI_MIN_SPIN_MS: Long = 190L
internal const val LUDO_DICE_SETTLE_MS: Long = 150L
internal const val LUDO_DICE_DECOY_INTERVAL_MS: Long = 65L
internal val LUDO_DICE_FAST_TUMBLE_DELAYS_MS: List<Long> = listOf(65L, 65L, 60L)
internal const val LUDO_DICE_FAST_TUMBLE_TOTAL_MS: Long = 190L

// Camera distance & exact worst-case clip-free cube scale:
// For unit cube vertices (|v| = sqrt(3)), max projected extent at d = 5.6 is:
//   z* = 3 / 5.6 = 0.5357 -> sqrt(3 - z*^2) * 5.6 / (5.6 - z*) = 1.8213.
// With CUBE_HALF_SIZE_RATIO = 0.256f and max bounce scale 1.05f:
//   0.256 * 1.05 * 1.8213 = 0.4896 < 0.50 -> mathematically ZERO corner clipping at any angle.
// Resting front-face width = 2 * 0.256 * (5.6 / 4.6) = 0.623 * canvasMin.
private const val CUBE_CAMERA_DIST = 5.6f
private const val CUBE_HALF_SIZE_RATIO = 0.256f
private const val CUBE_ROT_SPEED_X_DEG_PER_SEC = 620f
private const val CUBE_ROT_SPEED_Y_DEG_PER_SEC = 800f
private const val CUBE_ROT_SPEED_Z_DEG_PER_SEC = 380f
private const val DEG_TO_RAD = (PI / 180.0).toFloat()
private const val PIP_POLYGON_SEGMENTS = 16
private const val PIP_RADIUS_NORM = 0.155f
private const val PIP_RADIUS_ONE_NORM = 0.19f
private const val FACE_PLATE_INSET = 0.055f
private const val FACE_CORNER_ROUND = 0.22f

private val TERRACOTTA_SIX_PIP = Color(0xFFE4582E)
private val CRIMSON_ONE_PIP = Color(0xFFD93829)
private val CHARCOAL_PIP = Color(0xFF1F2430)
private val GOLD_SIX_BORDER = Color(0xFFF59E0B)
private val GOLD_SIX_DEEP = Color(0xFFEA580C)
private val GOLD_SIX_HALO = Color(0xFFFFC93C)
private val CUBE_BEVEL_STROKE = Color(0xFF8B91A5)
private val CUBE_SHELL_DARK = Color(0xFFB5BAC9)
private val CUBE_SHELL_MID = Color(0xFFD6DAE4)
private val CUBE_IVORY_LIGHT = Color(0xFFFFFFFF)
private val CUBE_IVORY_SHADE = Color(0xFFECEAE3)
private val CUBE_GOLD_LIGHT = Color(0xFFFFFCEF)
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
    val normalZ: Float,
    val lightFactor: Float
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

private fun rotatePoint(
    v: Vec3,
    cosX: Float, sinX: Float,
    cosY: Float, sinY: Float,
    cosZ: Float, sinZ: Float
): Vec3 {
    val y1 = v.y * cosX - v.z * sinX
    val z1 = v.y * sinX + v.z * cosX
    val x2 = v.x * cosY + z1 * sinY
    val z2 = -v.x * sinY + z1 * cosY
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

private fun bilerp2D(p0: Offset, p1: Offset, p2: Offset, p3: Offset, s: Float, t: Float): Offset {
    val topX = p0.x + (p1.x - p0.x) * s
    val topY = p0.y + (p1.y - p0.y) * s
    val botX = p3.x + (p2.x - p3.x) * s
    val botY = p3.y + (p2.y - p3.y) * s
    return Offset(
        topX + (botX - topX) * t,
        topY + (botY - topY) * t
    )
}

private fun buildRoundedQuadPath(
    path: Path,
    p0: Offset,
    p1: Offset,
    p2: Offset,
    p3: Offset,
    inset: Float,
    roundFrac: Float
) {
    val q0 = if (inset > 0f) bilerp2D(p0, p1, p2, p3, inset, inset) else p0
    val q1 = if (inset > 0f) bilerp2D(p0, p1, p2, p3, 1f - inset, inset) else p1
    val q2 = if (inset > 0f) bilerp2D(p0, p1, p2, p3, 1f - inset, 1f - inset) else p2
    val q3 = if (inset > 0f) bilerp2D(p0, p1, p2, p3, inset, 1f - inset) else p3

    fun lerpPt(a: Offset, b: Offset, t: Float): Offset =
        Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

    val s01 = lerpPt(q0, q1, roundFrac)
    val e01 = lerpPt(q1, q0, roundFrac)
    val s12 = lerpPt(q1, q2, roundFrac)
    val e12 = lerpPt(q2, q1, roundFrac)
    val s23 = lerpPt(q2, q3, roundFrac)
    val e23 = lerpPt(q3, q2, roundFrac)
    val s30 = lerpPt(q3, q0, roundFrac)
    val e30 = lerpPt(q0, q3, roundFrac)

    path.reset()
    path.moveTo(s01.x, s01.y)
    path.lineTo(e01.x, e01.y)
    path.quadraticTo(q1.x, q1.y, s12.x, s12.y)
    path.lineTo(e12.x, e12.y)
    path.quadraticTo(q2.x, q2.y, s23.x, s23.y)
    path.lineTo(e23.x, e23.y)
    path.quadraticTo(q3.x, q3.y, s30.x, s30.y)
    path.lineTo(e30.x, e30.y)
    path.quadraticTo(q0.x, q0.y, s01.x, s01.y)
    path.close()
}

private fun faceLighting(v0: Vec3, v1: Vec3, v3: Vec3): Pair<Float, Float> {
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
    if (len <= 1e-5f) return 0f to 0.5f
    val nnx = nx / len
    val nny = ny / len
    val nnz = nz / len
    // Soft studio key light from slightly top-left-front.
    val lx = -0.26f
    val ly = -0.34f
    val lz = 0.90f
    val dot = (nnx * lx + nny * ly + nnz * lz).coerceIn(0f, 1f)
    return nnz to dot
}

/**
 * Unified true 3D rounded-face cube die rendered on a single Compose `Canvas`.
 *
 * Uses the EXACT SAME 3D cube geometry, camera projection, beveled rounded face plates,
 * face tinting, and 3D-projected recessed pips across tumbling, landing, AND resting states —
 * eliminating all crossfade morphing, size jumps, mismatched outcome faces, and corner clipping.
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
    tumbleDurationMs: Int = 370,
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
            targetValue = 1.045f,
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
                        hopScale.animateTo(1.04f, tween(durationMillis = 90, easing = FastOutSlowInEasing))
                    }
                    // Continuous true 3D tumble with zero spoilers & smooth hop bounce.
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
                            bouncePhase.floatValue = abs(sin(elapsedSec * 8.0f))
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

                if (!reducedMotion && landedFromSpin) {
                    // Forward-only nearest 360° ease-out onto the exact winning face in 150ms.
                    // ZERO crossfade or surface swap — the moving face itself settles straight ahead!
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
                            bouncePhase.floatValue = 0f
                            hopScale.snapTo(1.045f)
                            hopScale.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = 0.62f,
                                    stiffness = 680f
                                )
                            )
                        }
                        if (isSpecial) {
                            launch {
                                specialGlowAlpha.snapTo(0.95f)
                                specialGlowAlpha.animateTo(
                                    targetValue = 0.48f,
                                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
                                )
                            }
                        } else {
                            specialGlowAlpha.snapTo(0f)
                        }
                    }
                } else {
                    rotX.snapTo(targetX)
                    rotY.snapTo(targetY)
                    rotZ.snapTo(0f)
                    bouncePhase.floatValue = 0f
                    hopScale.snapTo(1f)
                    specialGlowAlpha.snapTo(if (isSpecial) 0.48f else 0f)
                }
            } else {
                // Pre-roll waiting state: exact same front-facing rounded die showing neutral target emblem.
                rotX.snapTo(0f)
                rotY.snapTo(0f)
                rotZ.snapTo(0f)
                bouncePhase.floatValue = 0f
                hopScale.snapTo(1f)
                specialGlowAlpha.snapTo(0f)
            }
        }
    }

    val showNeutral = !spinning && !settledHasValidFace
    val isSpecialSettled = !spinning && !showNeutral && diceValue == specialFace && isProminent
    val diceAlpha = when {
        spinning || isProminent || canRoll -> 1f
        showNeutral -> 0.78f
        else -> 0.88f
    }
    val slotSize = touchTargetSize.coerceAtLeast(48.dp)
    val interactionSource = remember { MutableInteractionSource() }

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
            val liftFactor = if (spinning) bouncePhase.floatValue else 0f
            val liftPx = liftFactor * 2.2.dp.toPx()
            val cy = cyBase - liftPx

            // Single unified 3D cube size across spin, landing, AND resting — ZERO size jump!
            val baseHalf = canvasMin * CUBE_HALF_SIZE_RATIO
            val effectiveScale = (readyScale * hopScale.value).coerceIn(0.94f, 1.05f)
            val cubeHalf = baseHalf * effectiveScale
            val frontFaceHalf = cubeHalf * (CUBE_CAMERA_DIST / (CUBE_CAMERA_DIST - 1f))

            // Grounded oval contact shadow beneath the cube.
            val shadowWidth = frontFaceHalf * (1.82f - 0.30f * liftFactor)
            val shadowHeight = (frontFaceHalf * 0.38f * (1f - 0.24f * liftFactor)).coerceAtLeast(3.dp.toPx())
            val shadowCenterY = cyBase + frontFaceHalf * (1.06f + 0.14f * liftFactor)
            val shadowAlpha = (0.34f - 0.13f * liftFactor).coerceIn(0.14f, 0.38f) * diceAlpha
            drawOval(
                color = Color.Black.copy(alpha = shadowAlpha),
                topLeft = Offset(cx - shadowWidth * 0.5f, shadowCenterY - shadowHeight * 0.5f),
                size = Size(shadowWidth, shadowHeight)
            )

            // Soft outer halo behind the bonus face when settled (6 in Ludo, 1 in Snakes).
            if (isSpecialSettled && specialGlowAlpha.value > 0.02f) {
                val haloColor = if (highlightOneAsSpecial) CRIMSON_ONE_PIP else GOLD_SIX_HALO
                val haloR = frontFaceHalf * 1.38f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            haloColor.copy(alpha = 0.50f * specialGlowAlpha.value * diceAlpha),
                            haloColor.copy(alpha = 0f)
                        ),
                        center = Offset(cx, cy),
                        radius = haloR
                    ),
                    center = Offset(cx, cy),
                    radius = haloR
                )
            }

            // ONE unified true 3D rounded cube for tumbling, landing ease, AND resting outcome.
            drawProjected3DCube(
                cx = cx,
                cy = cy,
                halfSize = cubeHalf,
                rotXDeg = rotX.value,
                rotYDeg = rotY.value,
                rotZDeg = rotZ.value,
                showNeutralEmblem = showNeutral,
                highlightCanRoll = canRoll && !spinning,
                highlightSpecialFace = isSpecialSettled,
                tintBody = tintBody,
                accentColor = accentColor,
                accentHighlight = accentHighlight,
                accentDark = accentDark,
                highlightOneAsSpecial = highlightOneAsSpecial,
                alpha = diceAlpha
            )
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
    showNeutralEmblem: Boolean,
    highlightCanRoll: Boolean,
    highlightSpecialFace: Boolean,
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
        val (normalZ, lightFactor) = faceLighting(v0, v1, v3)
        visibleFaces.add(
            VisibleProjectedFace(
                face = face,
                v0 = v0, v1 = v1, v2 = v2, v3 = v3,
                p0 = p0, p1 = p1, p2 = p2, p3 = p3,
                avgZ = avgZ,
                normalZ = normalZ,
                lightFactor = lightFactor
            )
        )
    }

    // Painter's depth sort: back-most visible face drawn first.
    visibleFaces.sortBy { it.avgZ }

    val shellPath = Path()
    val platePath = Path()
    val pipPath = Path()
    val shellSealStroke = 1.6.dp.toPx()
    val plateBorderWidth = if (highlightCanRoll || highlightSpecialFace) 1.7.dp.toPx() else 1.0.dp.toPx()

    for (item in visibleFaces) {
        val faceVal = item.face.value
        val isFrontMost = item === visibleFaces.last()
        val isSpecialFace = (!highlightOneAsSpecial && faceVal == 6) || (highlightOneAsSpecial && faceVal == 1)
        val shadeT = item.lightFactor.coerceIn(0f, 1f)

        // 1. Solid rounded-edge outer cube shell — seals edges cleanly so zero cracks appear while spinning.
        val shellColor = if (tintBody) {
            lerp(accentDark.copy(alpha = 1f), accentColor, shadeT * 0.55f)
        } else {
            val baseShell = if (isSpecialFace && !highlightOneAsSpecial && !showNeutralEmblem) {
                lerp(Color(0xFFD5A94E), Color(0xFFF3D27C), shadeT)
            } else {
                lerp(CUBE_SHELL_DARK, CUBE_SHELL_MID, shadeT)
            }
            baseShell
        }.copy(alpha = alpha)

        buildRoundedQuadPath(
            path = shellPath,
            p0 = item.p0, p1 = item.p1, p2 = item.p2, p3 = item.p3,
            inset = 0f,
            roundFrac = 0.16f
        )
        drawPath(path = shellPath, color = shellColor)
        drawPath(
            path = shellPath,
            color = if (tintBody) Color.Black.copy(alpha = 0.34f * alpha) else CUBE_BEVEL_STROKE.copy(alpha = 0.52f * alpha),
            style = Stroke(width = shellSealStroke, join = StrokeJoin.Round)
        )

        // 2. Molded rounded face plate (IDENTICAL during tumble AND resting — zero crossfade!).
        val plateStartColor: Color
        val plateEndColor: Color
        when {
            tintBody -> {
                plateStartColor = lerp(accentColor, accentHighlight, 0.35f + 0.50f * shadeT)
                plateEndColor = lerp(accentDark, accentColor, 0.25f + 0.55f * shadeT)
            }
            isSpecialFace && !highlightOneAsSpecial && !showNeutralEmblem -> {
                plateStartColor = lerp(Color(0xFFF4E4BA), CUBE_GOLD_LIGHT, shadeT)
                plateEndColor = lerp(Color(0xFFE7C77C), CUBE_GOLD_TINT, shadeT)
            }
            else -> {
                plateStartColor = lerp(Color(0xFFDCDFE8), CUBE_IVORY_LIGHT, 0.35f + 0.65f * shadeT)
                plateEndColor = lerp(Color(0xFFC8CDD9), CUBE_IVORY_SHADE, 0.35f + 0.65f * shadeT)
            }
        }

        buildRoundedQuadPath(
            path = platePath,
            p0 = item.p0, p1 = item.p1, p2 = item.p2, p3 = item.p3,
            inset = FACE_PLATE_INSET,
            roundFrac = FACE_CORNER_ROUND
        )
        drawPath(
            path = platePath,
            brush = Brush.linearGradient(
                colors = listOf(plateStartColor.copy(alpha = alpha), plateEndColor.copy(alpha = alpha)),
                start = item.p0,
                end = item.p2
            )
        )

        // Specular bevel rim highlight / accent outline.
        val rimColor = when {
            isFrontMost && highlightSpecialFace && !highlightOneAsSpecial ->
                lerp(GOLD_SIX_BORDER, GOLD_SIX_DEEP, 0.25f)
            isFrontMost && highlightSpecialFace && highlightOneAsSpecial ->
                CRIMSON_ONE_PIP
            isFrontMost && highlightCanRoll ->
                accentColor
            tintBody ->
                Color.White.copy(alpha = 0.26f + 0.16f * shadeT)
            else ->
                Color.White.copy(alpha = 0.35f + 0.30f * shadeT)
        }.copy(alpha = alpha)

        drawPath(
            path = platePath,
            color = rimColor,
            style = Stroke(width = plateBorderWidth, join = StrokeJoin.Round)
        )

        // 3. Draw face emblem (neutral waiting target OR true 3D-projected recessed pips).
        val ux = ((item.v1.x - item.v0.x) + (item.v2.x - item.v3.x)) * 0.25f
        val uy = ((item.v1.y - item.v0.y) + (item.v2.y - item.v3.y)) * 0.25f
        val uz = ((item.v1.z - item.v0.z) + (item.v2.z - item.v3.z)) * 0.25f
        val vx = ((item.v3.x - item.v0.x) + (item.v2.x - item.v1.x)) * 0.25f
        val vy = ((item.v3.y - item.v0.y) + (item.v2.y - item.v1.y)) * 0.25f
        val vz = ((item.v3.z - item.v0.z) + (item.v2.z - item.v1.z)) * 0.25f

        if (showNeutralEmblem && isFrontMost) {
            val center = bilerp3D(item.v0, item.v1, item.v2, item.v3, 0.50f, 0.50f)
            val emblemColor = if (!tintBody && (0.299f * accentColor.red + 0.587f * accentColor.green + 0.114f * accentColor.blue) > 0.62f) {
                accentDark
            } else {
                accentColor
            }
            drawProjectedCircle(
                pipPath = pipPath,
                center = center,
                ux = ux, uy = uy, uz = uz,
                vx = vx, vy = vy, vz = vz,
                rNorm = 0.42f,
                cx = cx, cy = cy, halfSize = halfSize,
                color = emblemColor.copy(alpha = (if (highlightCanRoll) 0.32f else 0.20f) * alpha),
                strokeWidth = 1.6.dp.toPx()
            )
            drawProjectedCircle(
                pipPath = pipPath,
                center = center,
                ux = ux, uy = uy, uz = uz,
                vx = vx, vy = vy, vz = vz,
                rNorm = 0.21f,
                cx = cx, cy = cy, halfSize = halfSize,
                color = emblemColor.copy(alpha = (if (highlightCanRoll) 0.94f else 0.58f) * alpha)
            )
            continue
        }

        val tintedPlateLuma = 0.299f * plateStartColor.red + 0.587f * plateStartColor.green + 0.114f * plateStartColor.blue
        val accentLuma = 0.299f * accentColor.red + 0.587f * accentColor.green + 0.114f * accentColor.blue
        val pipColor = when {
            tintBody && tintedPlateLuma > 0.62f -> CHARCOAL_PIP
            tintBody -> if (faceVal == 6) Color(0xFFFFF3B0) else Color(0xFFFFFDF7)
            highlightOneAsSpecial && faceVal == 1 -> CRIMSON_ONE_PIP
            !highlightOneAsSpecial && faceVal == 1 -> if (accentLuma > 0.62f) accentDark else accentColor
            !highlightOneAsSpecial && faceVal == 6 -> TERRACOTTA_SIX_PIP
            else -> CHARCOAL_PIP
        }.copy(alpha = alpha * (0.82f + 0.18f * shadeT))

        val rNorm = if (faceVal == 1) PIP_RADIUS_ONE_NORM else PIP_RADIUS_NORM
        val shadowAlpha = (if (tintBody) 0.36f else 0.16f) * alpha
        val glintAlpha = (if (tintBody) 0.58f else 0.28f) * alpha

        for (st in FACE_PIPS[faceVal]) {
            val pipCenter = bilerp3D(item.v0, item.v1, item.v2, item.v3, st.x, st.y)
            // Subtle recessed shadow rim shifted slightly down in the face's local +t plane.
            val shadowCenter = Vec3(
                x = pipCenter.x + vx * 0.025f,
                y = pipCenter.y + vy * 0.025f,
                z = pipCenter.z + vz * 0.025f
            )
            drawProjectedCircle(
                pipPath = pipPath,
                center = shadowCenter,
                ux = ux, uy = uy, uz = uz,
                vx = vx, vy = vy, vz = vz,
                rNorm = rNorm * 1.04f,
                cx = cx, cy = cy, halfSize = halfSize,
                color = Color.Black.copy(alpha = shadowAlpha)
            )
            // Main 3D-projected pip body.
            drawProjectedCircle(
                pipPath = pipPath,
                center = pipCenter,
                ux = ux, uy = uy, uz = uz,
                vx = vx, vy = vy, vz = vz,
                rNorm = rNorm,
                cx = cx, cy = cy, halfSize = halfSize,
                color = pipColor
            )
            // Tiny top-left specular glint projected inside the exact same 3D plane.
            val glintCenter = Vec3(
                x = pipCenter.x - (ux * 0.26f + vx * 0.26f) * rNorm,
                y = pipCenter.y - (uy * 0.26f + vy * 0.26f) * rNorm,
                z = pipCenter.z - (uz * 0.26f + vz * 0.26f) * rNorm
            )
            drawProjectedCircle(
                pipPath = pipPath,
                center = glintCenter,
                ux = ux, uy = uy, uz = uz,
                vx = vx, vy = vy, vz = vz,
                rNorm = rNorm * 0.28f,
                cx = cx, cy = cy, halfSize = halfSize,
                color = Color.White.copy(alpha = glintAlpha)
            )
        }
    }
}

private fun DrawScope.drawProjectedCircle(
    pipPath: Path,
    center: Vec3,
    ux: Float, uy: Float, uz: Float,
    vx: Float, vy: Float, vz: Float,
    rNorm: Float,
    cx: Float, cy: Float, halfSize: Float,
    color: Color,
    strokeWidth: Float? = null
) {
    pipPath.reset()
    for (k in 0 until PIP_POLYGON_SEGMENTS) {
        val c = PIP_UNIT_CIRCLE_X[k] * rNorm
        val s = PIP_UNIT_CIRCLE_Y[k] * rNorm
        val worldPt = Vec3(
            x = center.x + ux * c + vx * s,
            y = center.y + uy * c + vy * s,
            z = center.z + uz * c + vz * s
        )
        val screenPt = projectPoint(worldPt, cx, cy, halfSize)
        if (k == 0) {
            pipPath.moveTo(screenPt.x, screenPt.y)
        } else {
            pipPath.lineTo(screenPt.x, screenPt.y)
        }
    }
    pipPath.close()
    if (strokeWidth != null) {
        drawPath(path = pipPath, color = color, style = Stroke(width = strokeWidth))
    } else {
        drawPath(path = pipPath, color = color)
    }
}
