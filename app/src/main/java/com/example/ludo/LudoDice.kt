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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint as AndroidPaint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import com.example.data.SurfaceStyle
import com.example.games.GameHaptics
import com.example.games.GameSoundEngine
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.LocalAppearanceStudioPrefs
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.nothingTokensFor
import com.example.ui.theme.withTabularDigits
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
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

private val NOTHING_RED_SIX_PIP = Color(0xFFD71921)
private val CRIMSON_ONE_PIP = Color(0xFFD93829)
private val CHARCOAL_PIP = Color(0xFF1F2430)
private val FROST_PIP_LIGHT = Color(0xFFF4F4F1)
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
private val CUBE_OLED_SHELL_DARK = Color(0xFF16161B)
private val CUBE_OLED_SHELL_MID = Color(0xFF282830)
private val CUBE_OLED_PLATE_TOP = Color(0xFF2E2E36)
private val CUBE_OLED_PLATE_BOT = Color(0xFF18181D)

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

private class MutableVec3(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f) {
    fun set(nx: Float, ny: Float, nz: Float) {
        x = nx
        y = ny
        z = nz
    }
}

private class VisibleFaceSlot {
    var face: CubeFaceDef = CUBE_FACES[0]
    var v0: MutableVec3 = MutableVec3()
    var v1: MutableVec3 = MutableVec3()
    var v2: MutableVec3 = MutableVec3()
    var v3: MutableVec3 = MutableVec3()
    var p0x: Float = 0f
    var p0y: Float = 0f
    var p1x: Float = 0f
    var p1y: Float = 0f
    var p2x: Float = 0f
    var p2y: Float = 0f
    var p3x: Float = 0f
    var p3y: Float = 0f
    var avgZ: Float = 0f
    var normalZ: Float = 0f
    var lightFactor: Float = 0f
}

private class FaceGradientCache {
    var c0: Int = 0
    var c1: Int = 0
    var shader: LinearGradient? = null
    val matrix = Matrix()
}

private class DiceCubeScratchBuffer {
    val rotated = Array(8) { MutableVec3() }
    val projX = FloatArray(8)
    val projY = FloatArray(8)
    val faceSlots = Array(3) { VisibleFaceSlot() }
    val visibleOrder = IntArray(3)
    val shellPath = Path()
    val platePath = Path()
    val pipPath = Path()
    val tmpCenter = MutableVec3()
    val tmpShadowCenter = MutableVec3()
    val tmpGlintCenter = MutableVec3()
    val tmpWorldPt = MutableVec3()
    val platePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.FILL
    }
    val faceGradients = Array(6) { FaceGradientCache() }

    private var cachedShellStrokeWidth = -1f
    private var cachedShellStroke = Stroke(width = 1f, join = StrokeJoin.Round)
    private var cachedPlateStrokeWidth = -1f
    private var cachedPlateStroke = Stroke(width = 1f, join = StrokeJoin.Round)
    private var cachedNeutralStrokeWidth = -1f
    private var cachedNeutralStroke = Stroke(width = 1f)
    private var cachedDustStrokeWidth = -1f
    private var cachedDustStroke = Stroke(width = 1f)

    fun dustStroke(width: Float): Stroke {
        if (cachedDustStrokeWidth != width) {
            cachedDustStrokeWidth = width
            cachedDustStroke = Stroke(width = width)
        }
        return cachedDustStroke
    }

    fun shellStroke(width: Float): Stroke {
        if (cachedShellStrokeWidth != width) {
            cachedShellStrokeWidth = width
            cachedShellStroke = Stroke(width = width, join = StrokeJoin.Round)
        }
        return cachedShellStroke
    }

    fun plateStroke(width: Float): Stroke {
        if (cachedPlateStrokeWidth != width) {
            cachedPlateStrokeWidth = width
            cachedPlateStroke = Stroke(width = width, join = StrokeJoin.Round)
        }
        return cachedPlateStroke
    }

    fun neutralStroke(width: Float): Stroke {
        if (cachedNeutralStrokeWidth != width) {
            cachedNeutralStrokeWidth = width
            cachedNeutralStroke = Stroke(width = width)
        }
        return cachedNeutralStroke
    }

    fun updatePlateGradient(faceIndex: Int, c0: Int, c1: Int, p0x: Float, p0y: Float, p2x: Float, p2y: Float): LinearGradient {
        val cache = faceGradients[faceIndex.coerceIn(0, 5)]
        var shader = cache.shader
        if (shader == null || cache.c0 != c0 || cache.c1 != c1) {
            cache.c0 = c0
            cache.c1 = c1
            shader = LinearGradient(0f, 0f, 1f, 0f, c0, c1, Shader.TileMode.CLAMP)
            cache.shader = shader
        }
        val dx = p2x - p0x
        val dy = p2y - p0y
        val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
        val angleDeg = (kotlin.math.atan2(dy.toDouble(), dx.toDouble()) * (180.0 / PI)).toFloat()
        cache.matrix.reset()
        cache.matrix.setScale(len, len)
        cache.matrix.postRotate(angleDeg)
        cache.matrix.postTranslate(p0x, p0y)
        shader.setLocalMatrix(cache.matrix)
        return shader
    }

    // Cached native RadialGradient + Matrix + Paint for ready & special glow halos (zero per-frame allocations)
    private var cachedHaloRgb: Int = 0
    private var cachedHaloShader: RadialGradient? = null
    private val haloMatrix = Matrix()
    private val haloPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.FILL
    }

    fun drawHalo(
        canvas: android.graphics.Canvas,
        color: Color,
        alpha: Float,
        cx: Float,
        cy: Float,
        radius: Float
    ) {
        val safeR = radius.coerceAtLeast(1f)
        val rgb = color.toArgb() and 0x00FFFFFF
        var shader = cachedHaloShader
        if (shader == null || cachedHaloRgb != rgb) {
            cachedHaloRgb = rgb
            val centerColor = (0xFF shl 24) or rgb
            val edgeColor = rgb // alpha = 0
            shader = RadialGradient(0f, 0f, 1f, centerColor, edgeColor, Shader.TileMode.CLAMP)
            cachedHaloShader = shader
            haloPaint.shader = shader
        }
        haloMatrix.reset()
        haloMatrix.setScale(safeR, safeR)
        haloMatrix.postTranslate(cx, cy)
        shader.setLocalMatrix(haloMatrix)
        haloPaint.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        canvas.drawCircle(cx, cy, safeR, haloPaint)
    }
}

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

private fun rotatePointInto(
    v: Vec3,
    cosX: Float, sinX: Float,
    cosY: Float, sinY: Float,
    cosZ: Float, sinZ: Float,
    out: MutableVec3
) {
    val y1 = v.y * cosX - v.z * sinX
    val z1 = v.y * sinX + v.z * cosX
    val x2 = v.x * cosY + z1 * sinY
    val z2 = -v.x * sinY + z1 * cosY
    val x3 = x2 * cosZ - y1 * sinZ
    val y3 = x2 * sinZ + y1 * cosZ
    out.set(x3, y3, z2)
}

private fun projectX(x: Float, z: Float, cx: Float, halfSize: Float): Float {
    val persp = CUBE_CAMERA_DIST / (CUBE_CAMERA_DIST - z)
    return cx + x * halfSize * persp
}

private fun projectY(y: Float, z: Float, cy: Float, halfSize: Float): Float {
    val persp = CUBE_CAMERA_DIST / (CUBE_CAMERA_DIST - z)
    return cy + y * halfSize * persp
}

private fun bilerp3DInto(
    v0: MutableVec3, v1: MutableVec3, v2: MutableVec3, v3: MutableVec3,
    s: Float, t: Float,
    out: MutableVec3
) {
    val topX = v0.x + (v1.x - v0.x) * s
    val topY = v0.y + (v1.y - v0.y) * s
    val topZ = v0.z + (v1.z - v0.z) * s
    val botX = v3.x + (v2.x - v3.x) * s
    val botY = v3.y + (v2.y - v3.y) * s
    val botZ = v3.z + (v2.z - v3.z) * s
    out.set(
        topX + (botX - topX) * t,
        topY + (botY - topY) * t,
        topZ + (botZ - topZ) * t
    )
}

private fun bilerp2DX(p0x: Float, p1x: Float, p2x: Float, p3x: Float, s: Float, t: Float): Float {
    val topX = p0x + (p1x - p0x) * s
    val botX = p3x + (p2x - p3x) * s
    return topX + (botX - topX) * t
}

private fun bilerp2DY(p0y: Float, p1y: Float, p2y: Float, p3y: Float, s: Float, t: Float): Float {
    val topY = p0y + (p1y - p0y) * s
    val botY = p3y + (p2y - p3y) * s
    return topY + (botY - topY) * t
}

private fun buildRoundedQuadPath(
    path: Path,
    p0x: Float, p0y: Float,
    p1x: Float, p1y: Float,
    p2x: Float, p2y: Float,
    p3x: Float, p3y: Float,
    inset: Float,
    roundFrac: Float
) {
    val q0x: Float
    val q0y: Float
    val q1x: Float
    val q1y: Float
    val q2x: Float
    val q2y: Float
    val q3x: Float
    val q3y: Float
    if (inset > 0f) {
        val inv = 1f - inset
        q0x = bilerp2DX(p0x, p1x, p2x, p3x, inset, inset)
        q0y = bilerp2DY(p0y, p1y, p2y, p3y, inset, inset)
        q1x = bilerp2DX(p0x, p1x, p2x, p3x, inv, inset)
        q1y = bilerp2DY(p0y, p1y, p2y, p3y, inv, inset)
        q2x = bilerp2DX(p0x, p1x, p2x, p3x, inv, inv)
        q2y = bilerp2DY(p0y, p1y, p2y, p3y, inv, inv)
        q3x = bilerp2DX(p0x, p1x, p2x, p3x, inset, inv)
        q3y = bilerp2DY(p0y, p1y, p2y, p3y, inset, inv)
    } else {
        q0x = p0x; q0y = p0y
        q1x = p1x; q1y = p1y
        q2x = p2x; q2y = p2y
        q3x = p3x; q3y = p3y
    }

    val s01x = q0x + (q1x - q0x) * roundFrac
    val s01y = q0y + (q1y - q0y) * roundFrac
    val e01x = q1x + (q0x - q1x) * roundFrac
    val e01y = q1y + (q0y - q1y) * roundFrac
    val s12x = q1x + (q2x - q1x) * roundFrac
    val s12y = q1y + (q2y - q1y) * roundFrac
    val e12x = q2x + (q1x - q2x) * roundFrac
    val e12y = q2y + (q1y - q2y) * roundFrac
    val s23x = q2x + (q3x - q2x) * roundFrac
    val s23y = q2y + (q3y - q2y) * roundFrac
    val e23x = q3x + (q2x - q3x) * roundFrac
    val e23y = q3y + (q2y - q3y) * roundFrac
    val s30x = q3x + (q0x - q3x) * roundFrac
    val s30y = q3y + (q0y - q3y) * roundFrac
    val e30x = q0x + (q3x - q0x) * roundFrac
    val e30y = q0y + (q3y - q0y) * roundFrac

    path.reset()
    path.moveTo(s01x, s01y)
    path.lineTo(e01x, e01y)
    path.quadraticTo(q1x, q1y, s12x, s12y)
    path.lineTo(e12x, e12y)
    path.quadraticTo(q2x, q2y, s23x, s23y)
    path.lineTo(e23x, e23y)
    path.quadraticTo(q3x, q3y, s30x, s30y)
    path.lineTo(e30x, e30y)
    path.quadraticTo(q0x, q0y, s01x, s01y)
    path.close()
}

private fun faceNormalZ(v0: MutableVec3, v1: MutableVec3, v3: MutableVec3): Float {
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
    return if (len <= 1e-5f) 0f else nz / len
}

private fun faceLightFactor(v0: MutableVec3, v1: MutableVec3, v3: MutableVec3): Float {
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
    if (len <= 1e-5f) return 0.5f
    val nnx = nx / len
    val nny = ny / len
    val nnz = nz / len
    // Soft studio key light from slightly top-left-front.
    return (nnx * -0.26f + nny * -0.34f + nnz * 0.90f).coerceIn(0f, 1f)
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
    val haptic = LocalHapticFeedback.current
    val isDarkTheme = MorganTheme.colors.isDark
    val surfaceStyle = LocalAppearanceStudioPrefs.current.surfaceStyle
    val useOledCubeFinish = !tintBody && isDarkTheme &&
        (surfaceStyle == SurfaceStyle.OLED_MATTE || surfaceStyle == SurfaceStyle.HARDWARE_GRID)
    val useFrostedCubeFinish = !tintBody && surfaceStyle == SurfaceStyle.LUCENT_FROSTED
    val spinning = isRolling || isLocalRollPending

    val readyScaleState: State<Float>? = if (canRoll && !spinning && !reducedMotion && !pauseIdleAnimations) {
        val pulse = rememberInfiniteTransition(label = "ludo_3d_cube_ready")
        pulse.animateFloat(
            initialValue = 1f,
            targetValue = 1.045f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 650, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "ludo_3d_cube_ready_scale"
        )
    } else {
        null
    }
    val latestOnRoll by rememberUpdatedState(onRoll)

    val initialTarget = if (!spinning && hasRolled && diceValue in 1..6) {
        targetCubeAnglesForFace(diceValue)
    } else {
        0f to 0f
    }
    val rotX = remember { Animatable(initialTarget.first) }
    val rotY = remember { Animatable(initialTarget.second) }
    val rotZ = remember { Animatable(0f) }
    val hopScale = remember { Animatable(1f) }
    val settleShake = remember { Animatable(0f) }
    val dustRingProgress = remember { Animatable(0f) }
    val chargeLevel = remember { Animatable(0f) }
    val bouncePhase = remember { mutableFloatStateOf(0f) }
    val specialGlowAlpha = remember { Animatable(0f) }
    val scratch = remember { DiceCubeScratchBuffer() }
    var wasSpinning by remember { mutableStateOf(false) }
    var lastChargeBoost by remember { mutableFloatStateOf(1f) }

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
            dustRingProgress.snapTo(0f)
            if (!reducedMotion) {
                val spinSpeedMult = lastChargeBoost.coerceIn(1f, 2.20f)
                coroutineScope {
                    launch {
                        hopScale.animateTo(
                            if (spinSpeedMult > 1.25f) 1.048f else 1.04f,
                            tween(durationMillis = 85, easing = FastOutSlowInEasing)
                        )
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
                            curX += dtSec * CUBE_ROT_SPEED_X_DEG_PER_SEC * spinSpeedMult
                            curY += dtSec * CUBE_ROT_SPEED_Y_DEG_PER_SEC * spinSpeedMult
                            curZ += dtSec * CUBE_ROT_SPEED_Z_DEG_PER_SEC * spinSpeedMult
                            rotX.snapTo(curX)
                            rotY.snapTo(curY)
                            rotZ.snapTo(curZ)
                            bouncePhase.floatValue = abs(sin(elapsedSec * (8.0f + (spinSpeedMult - 1f) * 3.0f)))
                        }
                    }
                }
            }
        } else {
            val landedFromSpin = wasSpinning
            wasSpinning = false
            val releaseBoost = lastChargeBoost
            lastChargeBoost = 1f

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
                            hopScale.snapTo(if (releaseBoost > 1.25f) 1.05f else 1.045f)
                            hopScale.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = if (releaseBoost > 1.25f) 0.50f else 0.58f,
                                    stiffness = if (releaseBoost > 1.25f) 620f else 680f
                                )
                            )
                        }
                        launch {
                            settleShake.snapTo(1f)
                            settleShake.animateTo(
                                targetValue = 0f,
                                animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)
                            )
                        }
                        launch {
                            dustRingProgress.snapTo(0.01f)
                            dustRingProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = if (isSpecial) 420 else 280, easing = FastOutSlowInEasing)
                            )
                            dustRingProgress.snapTo(0f)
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
                    settleShake.snapTo(0f)
                    dustRingProgress.snapTo(0f)
                    specialGlowAlpha.snapTo(if (isSpecial) 0.48f else 0f)
                }
            } else {
                // Pre-roll waiting state: exact same front-facing rounded die showing neutral target emblem.
                rotX.snapTo(0f)
                rotY.snapTo(0f)
                rotZ.snapTo(0f)
                bouncePhase.floatValue = 0f
                hopScale.snapTo(1f)
                settleShake.snapTo(0f)
                dustRingProgress.snapTo(0f)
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
    val rollEnabled = canRoll && !spinning

    Box(
        modifier = modifier
            .size(slotSize)
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .graphicsLayer { clip = false }
            .pointerInput(rollEnabled, reducedMotion) {
                if (!rollEnabled) return@pointerInput
                detectTapGestures(
                    onPress = {
                        coroutineScope {
                            val preChargeX = rotX.value
                            val preChargeY = rotY.value
                            val preChargeZ = rotZ.value
                            val chargeJob = launch {
                                if (reducedMotion) return@launch
                                val startNanos = withFrameNanos { it }
                                var prevNanos = startNanos
                                var nextTickMs = 110L
                                var tickIntervalMs = 155L
                                var curX = preChargeX
                                var curY = preChargeY
                                var curZ = preChargeZ
                                while (isActive) {
                                    val nowNanos = withFrameNanos { it }
                                    val dtSec = ((nowNanos - prevNanos) / 1_000_000_000f).coerceIn(0f, 0.034f)
                                    prevNanos = nowNanos
                                    val elapsedMs = (nowNanos - startNanos) / 1_000_000L
                                    val pct = (elapsedMs / 820f).coerceIn(0f, 1f)
                                    chargeLevel.snapTo(pct)
                                    // Progressive accelerating 3D charge spin while held
                                    val rateMult = 0.25f + pct * pct * 1.45f
                                    curX += dtSec * CUBE_ROT_SPEED_X_DEG_PER_SEC * rateMult
                                    curY += dtSec * CUBE_ROT_SPEED_Y_DEG_PER_SEC * rateMult
                                    curZ += dtSec * CUBE_ROT_SPEED_Z_DEG_PER_SEC * rateMult * 0.65f
                                    rotX.snapTo(curX)
                                    rotY.snapTo(curY)
                                    rotZ.snapTo(curZ)
                                    if (elapsedMs >= nextTickMs && pct > 0.08f) {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        tickIntervalMs = (tickIntervalMs * 0.76f).toLong().coerceAtLeast(52L)
                                        nextTickMs = elapsedMs + tickIntervalMs
                                    }
                                }
                            }
                            val released = tryAwaitRelease()
                            chargeJob.cancel()
                            val finalCharge = chargeLevel.value
                            chargeLevel.snapTo(0f)
                            if (released) {
                                lastChargeBoost = 1f + finalCharge * 1.15f
                                GameHaptics.onDiceTap(view)
                                GameSoundEngine.play(GameSoundEngine.GameSfxCue.DICE_SHAKE)
                                latestOnRoll()
                            } else {
                                rotX.snapTo(preChargeX)
                                rotY.snapTo(preChargeY)
                                rotZ.snapTo(preChargeZ)
                            }
                        }
                    }
                )
            }
            .semantics {
                contentDescription = when {
                    spinning -> "Rolling dice"
                    showNeutral && canRoll -> "Roll dice (hold to charge spin)"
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
            val readyScale = readyScaleState?.value ?: 1f
            val charge = chargeLevel.value
            val shakeP = settleShake.value
            val shakeOffsetX = when {
                shakeP > 0.01f -> sin((1f - shakeP) * 20f) * shakeP * 1.15.dp.toPx()
                charge > 0.08f -> sin(charge * 56f) * charge * 0.85.dp.toPx()
                else -> 0f
            }
            val cx = size.width * 0.5f + shakeOffsetX
            val cyBase = size.height * 0.5f
            val liftFactor = if (spinning) bouncePhase.floatValue else (charge * 0.92f)
            val liftPx = liftFactor * 2.5.dp.toPx()
            val cy = cyBase - liftPx

            // Single unified 3D cube size across spin, landing, AND resting — ZERO size jump!
            val baseHalf = canvasMin * CUBE_HALF_SIZE_RATIO
            val chargeLevitationScale = 1f + charge * 0.042f
            val effectiveScale = (readyScale * hopScale.value * chargeLevitationScale).coerceIn(0.92f, 1.05f)
            val cubeHalf = baseHalf * effectiveScale
            val frontFaceHalf = cubeHalf * (CUBE_CAMERA_DIST / (CUBE_CAMERA_DIST - 1f))

            // Dual-layer ambient table contact shadow beneath the cube.
            val shadowWidth = frontFaceHalf * (1.88f - 0.28f * liftFactor)
            val shadowHeight = (frontFaceHalf * 0.42f * (1f - 0.22f * liftFactor)).coerceAtLeast(3.dp.toPx())
            val shadowCenterY = cyBase + frontFaceHalf * (1.06f + 0.14f * liftFactor)
            val ambientAlpha = (0.20f - 0.08f * liftFactor).coerceIn(0.08f, 0.24f) * diceAlpha
            val coreAlpha = (0.34f - 0.13f * liftFactor).coerceIn(0.14f, 0.38f) * diceAlpha
            drawOval(
                color = Color.Black.copy(alpha = ambientAlpha),
                topLeft = Offset(cx - shadowWidth * 0.56f, shadowCenterY - shadowHeight * 0.62f),
                size = Size(shadowWidth * 1.12f, shadowHeight * 1.24f)
            )
            drawOval(
                color = Color.Black.copy(alpha = coreAlpha),
                topLeft = Offset(cx - shadowWidth * 0.42f, shadowCenterY - shadowHeight * 0.38f),
                size = Size(shadowWidth * 0.84f, shadowHeight * 0.76f)
            )

            // Hold-to-charge subtle power ring
            if (charge > 0.04f && !spinning) {
                val ringR = frontFaceHalf * (1.18f + charge * 0.16f)
                drawArc(
                    color = NOTHING_RED_SIX_PIP.copy(alpha = 0.75f * charge),
                    startAngle = -90f,
                    sweepAngle = 360f * charge,
                    useCenter = false,
                    topLeft = Offset(cx - ringR, cy - ringR),
                    size = Size(ringR * 2f, ringR * 2f),
                    style = scratch.dustStroke(2.2.dp.toPx())
                )
            }

            // Touchdown dust ring expanding from beneath the landed cube (zero allocations!)
            val dustP = dustRingProgress.value
            if (dustP > 0.01f) {
                val ringColor = if (isSpecialSettled) {
                    if (highlightOneAsSpecial) CRIMSON_ONE_PIP else NOTHING_RED_SIX_PIP
                } else {
                    Color.White
                }
                val dustAlpha = (1f - dustP) * (if (isSpecialSettled) 0.55f else 0.32f)
                val rx = frontFaceHalf * (0.95f + dustP * 0.78f)
                val ry = shadowHeight * (0.85f + dustP * 1.25f)
                drawOval(
                    color = ringColor.copy(alpha = dustAlpha),
                    topLeft = Offset(cx - rx, shadowCenterY - ry * 0.5f),
                    size = Size(rx * 2f, ry),
                    style = scratch.dustStroke((if (isSpecialSettled) 2.2f else 1.4f).dp.toPx())
                )
            }

            // Breathing turn-ready aura (zero allocations via cached native RadialGradient + Matrix).
            val canRollNow = canRoll && !spinning
            if (isSpecialSettled && specialGlowAlpha.value > 0.02f) {
                val haloColor = if (highlightOneAsSpecial) CRIMSON_ONE_PIP else GOLD_SIX_HALO
                val haloR = frontFaceHalf * 1.38f
                val haloAlpha = 0.50f * specialGlowAlpha.value * diceAlpha
                scratch.drawHalo(drawContext.canvas.nativeCanvas, haloColor, haloAlpha, cx, cy, haloR)
            } else if (canRollNow && !reducedMotion && !pauseIdleAnimations) {
                val readyFrac = ((readyScale - 1f) / 0.045f).coerceIn(0f, 1f)
                val readyHaloR = frontFaceHalf * (1.28f + 0.10f * readyFrac)
                val readyHaloAlpha = (0.16f + 0.18f * readyFrac) * diceAlpha
                scratch.drawHalo(drawContext.canvas.nativeCanvas, accentColor, readyHaloAlpha, cx, cy, readyHaloR)
            }

            // ONE unified true 3D rounded cube for tumbling, landing ease, AND resting outcome.
            drawProjected3DCube(
                scratch = scratch,
                cx = cx,
                cy = cy,
                halfSize = cubeHalf,
                rotXDeg = rotX.value,
                rotYDeg = rotY.value,
                rotZDeg = rotZ.value,
                showNeutralEmblem = showNeutral,
                highlightCanRoll = canRollNow,
                highlightSpecialFace = isSpecialSettled,
                tintBody = tintBody,
                useOledCubeFinish = useOledCubeFinish,
                useFrostedCubeFinish = useFrostedCubeFinish,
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
    scratch: DiceCubeScratchBuffer,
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
    useOledCubeFinish: Boolean,
    useFrostedCubeFinish: Boolean,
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

    val rotated = scratch.rotated
    val projX = scratch.projX
    val projY = scratch.projY
    for (i in 0 until 8) {
        val rv = rotated[i]
        rotatePointInto(CUBE_VERTICES[i], cosX, sinX, cosY, sinY, cosZ, sinZ, rv)
        projX[i] = projectX(rv.x, rv.z, cx, halfSize)
        projY[i] = projectY(rv.y, rv.z, cy, halfSize)
    }

    val faceSlots = scratch.faceSlots
    val visibleOrder = scratch.visibleOrder
    var visibleCount = 0
    for (faceIdx in CUBE_FACES.indices) {
        val face = CUBE_FACES[faceIdx]
        val i0 = face.vIdx[0]
        val i1 = face.vIdx[1]
        val i2 = face.vIdx[2]
        val i3 = face.vIdx[3]
        val p0x = projX[i0]; val p0y = projY[i0]
        val p1x = projX[i1]; val p1y = projY[i1]
        val p2x = projX[i2]; val p2y = projY[i2]
        val p3x = projX[i3]; val p3y = projY[i3]
        // 2D screen cross product back-face culling (clockwise winding visible => cross > 0)
        val cross = (p1x - p0x) * (p2y - p0y) - (p1y - p0y) * (p2x - p0x)
        if (cross <= 0f || visibleCount >= 3) continue

        val v0 = rotated[i0]
        val v1 = rotated[i1]
        val v2 = rotated[i2]
        val v3 = rotated[i3]
        val slot = faceSlots[visibleCount]
        slot.face = face
        slot.v0 = v0; slot.v1 = v1; slot.v2 = v2; slot.v3 = v3
        slot.p0x = p0x; slot.p0y = p0y
        slot.p1x = p1x; slot.p1y = p1y
        slot.p2x = p2x; slot.p2y = p2y
        slot.p3x = p3x; slot.p3y = p3y
        slot.avgZ = (v0.z + v1.z + v2.z + v3.z) * 0.25f
        slot.normalZ = faceNormalZ(v0, v1, v3)
        slot.lightFactor = faceLightFactor(v0, v1, v3)
        visibleOrder[visibleCount] = visibleCount
        visibleCount++
    }

    // Zero-allocation insertion sort (max 3 visible faces): back-most drawn first.
    for (i in 1 until visibleCount) {
        val keyIdx = visibleOrder[i]
        val keyZ = faceSlots[keyIdx].avgZ
        var j = i - 1
        while (j >= 0 && faceSlots[visibleOrder[j]].avgZ > keyZ) {
            visibleOrder[j + 1] = visibleOrder[j]
            j--
        }
        visibleOrder[j + 1] = keyIdx
    }

    val shellPath = scratch.shellPath
    val platePath = scratch.platePath
    val pipPath = scratch.pipPath
    val shellSealStroke = scratch.shellStroke(1.6.dp.toPx())
    val plateStroke = scratch.plateStroke(if (highlightCanRoll || highlightSpecialFace) 1.7.dp.toPx() else 1.0.dp.toPx())
    val neutralRingStroke = scratch.neutralStroke(1.6.dp.toPx())
    val tmpCenter = scratch.tmpCenter
    val tmpShadowCenter = scratch.tmpShadowCenter
    val tmpGlintCenter = scratch.tmpGlintCenter
    val tmpWorldPt = scratch.tmpWorldPt

    for (orderPos in 0 until visibleCount) {
        val item = faceSlots[visibleOrder[orderPos]]
        val faceVal = item.face.value
        val isFrontMost = orderPos == visibleCount - 1
        val isSpecialFace = (!highlightOneAsSpecial && faceVal == 6) || (highlightOneAsSpecial && faceVal == 1)
        val shadeT = item.lightFactor.coerceIn(0f, 1f)

        // 1. Solid rounded-edge outer cube shell — seals edges cleanly so zero cracks appear while spinning.
        val shellColor = if (tintBody) {
            lerp(accentDark.copy(alpha = 1f), accentColor, shadeT * 0.55f)
        } else if (useOledCubeFinish) {
            lerp(CUBE_OLED_SHELL_DARK, CUBE_OLED_SHELL_MID, shadeT)
        } else if (useFrostedCubeFinish) {
            lerp(Color(0xFFC2C8D6), Color(0xFFE4E8F2), shadeT)
        } else {
            if (isSpecialFace && !highlightOneAsSpecial && !showNeutralEmblem) {
                lerp(Color(0xFFD5A94E), Color(0xFFF3D27C), shadeT)
            } else {
                lerp(CUBE_SHELL_DARK, CUBE_SHELL_MID, shadeT)
            }
        }.copy(alpha = alpha)

        buildRoundedQuadPath(
            path = shellPath,
            p0x = item.p0x, p0y = item.p0y,
            p1x = item.p1x, p1y = item.p1y,
            p2x = item.p2x, p2y = item.p2y,
            p3x = item.p3x, p3y = item.p3y,
            inset = 0f,
            roundFrac = 0.16f
        )
        drawPath(path = shellPath, color = shellColor)
        drawPath(
            path = shellPath,
            color = when {
                tintBody -> Color.Black.copy(alpha = 0.34f * alpha)
                useOledCubeFinish -> Color.White.copy(alpha = 0.18f * alpha)
                else -> CUBE_BEVEL_STROKE.copy(alpha = 0.52f * alpha)
            },
            style = shellSealStroke
        )

        // 2. Molded rounded face plate (cached native LinearGradient + Matrix — zero per-frame List/Brush alloc).
        val plateStartColor: Color
        val plateEndColor: Color
        when {
            tintBody -> {
                plateStartColor = lerp(accentColor, accentHighlight, 0.35f + 0.50f * shadeT)
                plateEndColor = lerp(accentDark, accentColor, 0.25f + 0.55f * shadeT)
            }
            useOledCubeFinish -> {
                plateStartColor = lerp(CUBE_OLED_PLATE_BOT, CUBE_OLED_PLATE_TOP, 0.38f + 0.62f * shadeT)
                plateEndColor = lerp(Color(0xFF101014), Color(0xFF202026), 0.35f + 0.65f * shadeT)
            }
            useFrostedCubeFinish -> {
                plateStartColor = lerp(Color(0xFFE7ECF5), Color(0xFFFDFEFF), 0.42f + 0.58f * shadeT)
                plateEndColor = lerp(Color(0xFFD2DAEA), Color(0xFFECF1FA), 0.40f + 0.60f * shadeT)
            }
            isSpecialFace && !highlightOneAsSpecial && !showNeutralEmblem -> {
                plateStartColor = lerp(Color(0xFFF4E4BA), CUBE_GOLD_LIGHT, shadeT)
                plateEndColor = lerp(Color(0xFFE7C77C), CUBE_GOLD_TINT, shadeT)
            }
            else -> {
                plateStartColor = lerp(Color(0xFFE2E0DA), CUBE_IVORY_LIGHT, 0.38f + 0.62f * shadeT)
                plateEndColor = lerp(Color(0xFFCBC9C3), CUBE_IVORY_SHADE, 0.38f + 0.62f * shadeT)
            }
        }

        buildRoundedQuadPath(
            path = platePath,
            p0x = item.p0x, p0y = item.p0y,
            p1x = item.p1x, p1y = item.p1y,
            p2x = item.p2x, p2y = item.p2y,
            p3x = item.p3x, p3y = item.p3y,
            inset = FACE_PLATE_INSET,
            roundFrac = FACE_CORNER_ROUND
        )
        val c0Argb = plateStartColor.copy(alpha = alpha).toArgb()
        val c1Argb = plateEndColor.copy(alpha = alpha).toArgb()
        val shader = scratch.updatePlateGradient(faceVal - 1, c0Argb, c1Argb, item.p0x, item.p0y, item.p2x, item.p2y)
        scratch.platePaint.shader = shader
        drawContext.canvas.nativeCanvas.drawPath(platePath.asAndroidPath(), scratch.platePaint)

        // Specular bevel rim highlight / accent outline.
        val rimColor = when {
            isFrontMost && highlightSpecialFace && !highlightOneAsSpecial ->
                NOTHING_RED_SIX_PIP
            isFrontMost && highlightSpecialFace && highlightOneAsSpecial ->
                CRIMSON_ONE_PIP
            isFrontMost && highlightCanRoll ->
                accentColor
            tintBody ->
                Color.White.copy(alpha = 0.28f + 0.16f * shadeT)
            useOledCubeFinish ->
                Color.White.copy(alpha = 0.16f + 0.18f * shadeT)
            else ->
                Color.White.copy(alpha = 0.40f + 0.30f * shadeT)
        }.copy(alpha = alpha)

        drawPath(
            path = platePath,
            color = rimColor,
            style = plateStroke
        )

        // 3. Draw face emblem (neutral waiting target OR true 3D-projected recessed pips).
        val ux = ((item.v1.x - item.v0.x) + (item.v2.x - item.v3.x)) * 0.25f
        val uy = ((item.v1.y - item.v0.y) + (item.v2.y - item.v3.y)) * 0.25f
        val uz = ((item.v1.z - item.v0.z) + (item.v2.z - item.v3.z)) * 0.25f
        val vx = ((item.v3.x - item.v0.x) + (item.v2.x - item.v1.x)) * 0.25f
        val vy = ((item.v3.y - item.v0.y) + (item.v2.y - item.v1.y)) * 0.25f
        val vz = ((item.v3.z - item.v0.z) + (item.v2.z - item.v1.z)) * 0.25f

        if (showNeutralEmblem && isFrontMost) {
            bilerp3DInto(item.v0, item.v1, item.v2, item.v3, 0.50f, 0.50f, tmpCenter)
            val emblemColor = if (!tintBody && !useOledCubeFinish && (0.299f * accentColor.red + 0.587f * accentColor.green + 0.114f * accentColor.blue) > 0.62f) {
                accentDark
            } else {
                accentColor
            }
            drawProjectedCircle(
                pipPath = pipPath,
                tmpWorldPt = tmpWorldPt,
                center = tmpCenter,
                ux = ux, uy = uy, uz = uz,
                vx = vx, vy = vy, vz = vz,
                rNorm = 0.42f,
                cx = cx, cy = cy, halfSize = halfSize,
                color = emblemColor.copy(alpha = (if (highlightCanRoll) 0.32f else 0.20f) * alpha),
                stroke = neutralRingStroke
            )
            drawProjectedCircle(
                pipPath = pipPath,
                tmpWorldPt = tmpWorldPt,
                center = tmpCenter,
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
            !highlightOneAsSpecial && faceVal == 1 -> if (!useOledCubeFinish && accentLuma > 0.62f) accentDark else accentColor
            !highlightOneAsSpecial && faceVal == 6 -> NOTHING_RED_SIX_PIP
            useOledCubeFinish -> FROST_PIP_LIGHT
            else -> CHARCOAL_PIP
        }.copy(alpha = alpha * (0.82f + 0.18f * shadeT))

        val rNorm = if (faceVal == 1) PIP_RADIUS_ONE_NORM else PIP_RADIUS_NORM
        val shadowAlpha = (if (tintBody) 0.38f else 0.22f) * alpha
        val bevelRimAlpha = (if (tintBody) 0.26f else 0.45f) * alpha
        val glintAlpha = (if (tintBody) 0.62f else 0.34f) * alpha
        val pips = FACE_PIPS[faceVal]

        for (pIdx in pips.indices) {
            val st = pips[pIdx]
            bilerp3DInto(item.v0, item.v1, item.v2, item.v3, st.x, st.y, tmpCenter)
            // Recessed bottom bevel highlight (light catches lower rim of milled dimple).
            tmpShadowCenter.set(
                tmpCenter.x + vx * 0.032f + ux * 0.015f,
                tmpCenter.y + vy * 0.032f + uy * 0.015f,
                tmpCenter.z + vz * 0.032f + uz * 0.015f
            )
            drawProjectedCircle(
                pipPath = pipPath,
                tmpWorldPt = tmpWorldPt,
                center = tmpShadowCenter,
                ux = ux, uy = uy, uz = uz,
                vx = vx, vy = vy, vz = vz,
                rNorm = rNorm * 1.07f,
                cx = cx, cy = cy, halfSize = halfSize,
                color = Color.White.copy(alpha = bevelRimAlpha)
            )
            // Inner recessed dimple shadow shifted slightly top-left.
            tmpShadowCenter.set(
                tmpCenter.x - vx * 0.022f - ux * 0.012f,
                tmpCenter.y - vy * 0.022f - uy * 0.012f,
                tmpCenter.z - vz * 0.022f - uz * 0.012f
            )
            drawProjectedCircle(
                pipPath = pipPath,
                tmpWorldPt = tmpWorldPt,
                center = tmpShadowCenter,
                ux = ux, uy = uy, uz = uz,
                vx = vx, vy = vy, vz = vz,
                rNorm = rNorm * 1.06f,
                cx = cx, cy = cy, halfSize = halfSize,
                color = Color.Black.copy(alpha = shadowAlpha)
            )
            // Main 3D-projected recessed pip body.
            drawProjectedCircle(
                pipPath = pipPath,
                tmpWorldPt = tmpWorldPt,
                center = tmpCenter,
                ux = ux, uy = uy, uz = uz,
                vx = vx, vy = vy, vz = vz,
                rNorm = rNorm,
                cx = cx, cy = cy, halfSize = halfSize,
                color = pipColor
            )
            // Tiny top-left specular glint projected inside the exact same 3D plane.
            tmpGlintCenter.set(
                tmpCenter.x - (ux * 0.25f + vx * 0.25f) * rNorm,
                tmpCenter.y - (uy * 0.25f + vy * 0.25f) * rNorm,
                tmpCenter.z - (uz * 0.25f + vz * 0.25f) * rNorm
            )
            drawProjectedCircle(
                pipPath = pipPath,
                tmpWorldPt = tmpWorldPt,
                center = tmpGlintCenter,
                ux = ux, uy = uy, uz = uz,
                vx = vx, vy = vy, vz = vz,
                rNorm = rNorm * 0.27f,
                cx = cx, cy = cy, halfSize = halfSize,
                color = Color.White.copy(alpha = glintAlpha)
            )
        }
    }
}

private fun DrawScope.drawProjectedCircle(
    pipPath: Path,
    tmpWorldPt: MutableVec3,
    center: MutableVec3,
    ux: Float, uy: Float, uz: Float,
    vx: Float, vy: Float, vz: Float,
    rNorm: Float,
    cx: Float, cy: Float, halfSize: Float,
    color: Color,
    stroke: Stroke? = null
) {
    pipPath.reset()
    for (k in 0 until PIP_POLYGON_SEGMENTS) {
        val c = PIP_UNIT_CIRCLE_X[k] * rNorm
        val s = PIP_UNIT_CIRCLE_Y[k] * rNorm
        tmpWorldPt.set(
            center.x + ux * c + vx * s,
            center.y + uy * c + vy * s,
            center.z + uz * c + vz * s
        )
        val sx = projectX(tmpWorldPt.x, tmpWorldPt.z, cx, halfSize)
        val sy = projectY(tmpWorldPt.y, tmpWorldPt.z, cy, halfSize)
        if (k == 0) {
            pipPath.moveTo(sx, sy)
        } else {
            pipPath.lineTo(sx, sy)
        }
    }
    pipPath.close()
    if (stroke != null) {
        drawPath(path = pipPath, color = color, style = stroke)
    } else {
        drawPath(path = pipPath, color = color)
    }
}

/**
 * Twin-Dice Picker Well rendered inside the HUD when `pendingTwinDice.size == 2`.
 * Displays two crisp side-by-side 3D cubes inside a White Nothing OS ceramic (or Dark OLED) tray.
 * Tapping either cube triggers haptic tick + preview highlight / commit cleanly.
 */
@Composable
fun TwinDiceWell(
    pendingTwinDice: List<Int>,
    accentColor: Color,
    accentHighlight: Color = accentColor,
    accentDark: Color = accentColor,
    selectedIndex: Int? = null,
    disabledIndices: Set<Int> = emptySet(),
    highlightOneAsSpecial: Boolean = false,
    onDieTapped: (index: Int, value: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (pendingTwinDice.size != 2) return
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val wellShape = RoundedCornerShape(18.dp)

    Row(
        modifier = modifier
            .background(tokens.surfaceCard, wellShape)
            .border(1.2.dp, tokens.hairlineStrong.copy(alpha = if (colors.isDark) 0.55f else 0.25f), wellShape)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .graphicsLayer { clip = false }
            .testTag("twin_dice_well"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        pendingTwinDice.forEachIndexed { idx, value ->
            val isSelected = selectedIndex == idx
            val isDisabled = idx in disabledIndices
            val cellShape = RoundedCornerShape(14.dp)
            val borderCol = when {
                isSelected -> tokens.nothingRed
                isDisabled -> tokens.hairline.copy(alpha = 0.45f)
                else -> tokens.hairline
            }
            val cellBg = when {
                isSelected -> tokens.nothingRedDim
                isDisabled -> tokens.surfaceLow.copy(alpha = 0.6f)
                else -> tokens.surfaceElevated.copy(alpha = 0.55f)
            }
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(cellShape)
                    .background(cellBg)
                    .border(if (isSelected) 1.6.dp else 1.dp, borderCol, cellShape)
                    .graphicsLayer {
                        alpha = if (isDisabled) 0.42f else 1f
                        clip = false
                    }
                    .clickable(enabled = !isDisabled) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        GameHaptics.onDiceTap(view)
                        onDieTapped(idx, value)
                    }
                    .semantics {
                        contentDescription = when {
                            isDisabled -> "Twin die ${idx + 1} showing $value, unavailable"
                            isSelected -> "Twin die ${idx + 1} showing $value, selected — tap again to commit"
                            else -> "Choose twin die ${idx + 1} showing $value"
                        }
                    }
                    .testTag("twin_dice_option_$idx"),
                contentAlignment = Alignment.Center
            ) {
                Ludo3DTumbleDice(
                    diceValue = value.coerceIn(1, 6),
                    isRolling = false,
                    canRoll = false,
                    accentColor = accentColor,
                    accentHighlight = accentHighlight,
                    accentDark = accentDark,
                    dieSize = 30.dp,
                    touchTargetSize = 48.dp,
                    isProminent = !isDisabled,
                    tintBody = false,
                    pauseIdleAnimations = true,
                    hasRolled = value in 1..6,
                    highlightOneAsSpecial = highlightOneAsSpecial,
                    onRoll = {
                        if (!isDisabled) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            GameHaptics.onDiceTap(view)
                            onDieTapped(idx, value)
                        }
                    }
                )
            }
            if (idx == 0) {
                Text(
                    text = "OR",
                    fontFamily = GeistMonoFontFamily,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = tokens.inkTertiary,
                    modifier = Modifier.padding(horizontal = 1.dp)
                )
            }
        }
    }
}

/**
 * Draw-phase circular Momentum Gauge arc (`0..100`) drawn around player avatars with
 * subtle dot-glow when a tactical card is ready at `100%`. Zero allocations per frame.
 */
fun DrawScope.drawMomentumGaugeArc(
    momentumPercent: Int,
    hasReadyCard: Boolean,
    accentColor: Color,
    trackColor: Color,
    readyGlowColor: Color = NOTHING_RED_SIX_PIP,
    strokeWidthPx: Float = 2.2.dp.toPx(),
    insetPx: Float = 0f
) {
    val clamped = momentumPercent.coerceIn(0, 100)
    if (clamped <= 0 && !hasReadyCard) return
    val d = (size.minDimension - insetPx * 2f).coerceAtLeast(1f)
    val tl = Offset((size.width - d) * 0.5f, (size.height - d) * 0.5f)
    val arcSize = Size(d, d)
    drawArc(
        color = trackColor,
        startAngle = 135f,
        sweepAngle = 270f,
        useCenter = false,
        topLeft = tl,
        size = arcSize,
        style = Stroke(width = strokeWidthPx * 0.72f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    )
    val sweep = (clamped / 100f) * 270f
    if (sweep > 0.5f) {
        drawArc(
            color = if (hasReadyCard) readyGlowColor else accentColor,
            startAngle = 135f,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = tl,
            size = arcSize,
            style = Stroke(width = strokeWidthPx, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        )
    }
}

/**
 * Compact Nothing OS hardware pill beside the dice well for activating a player's ready tactical card.
 * When [isNudgeArmed] is true, switches cleanly into `[-1]` / `[+1]` buttons (disabling invalid directions).
 */
@Composable
fun TacticalCardActionPill(
    cardPillLabel: String,
    isEnabled: Boolean,
    isNudgeArmed: Boolean = false,
    canNudgeMinus: Boolean = false,
    canNudgePlus: Boolean = false,
    onActivateCard: () -> Unit,
    onNudgeDelta: (Int) -> Unit = {},
    testTag: String = "tactical_card_action_pill",
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)
    val view = LocalView.current
    val shape = RoundedCornerShape(999.dp)

    if (isNudgeArmed) {
        Row(
            modifier = modifier
                .background(tokens.surfaceCard, shape)
                .border(1.2.dp, tokens.nothingRed, shape)
                .padding(horizontal = 3.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            listOf(-1 to canNudgeMinus, 1 to canNudgePlus).forEach { (delta, allowed) ->
                val label = if (delta < 0) "-1" else "+1"
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 38.dp, minHeight = 36.dp)
                        .clip(shape)
                        .background(if (allowed) tokens.nothingRed else tokens.surfaceElevated)
                        .clickable(enabled = allowed) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onNudgeDelta(delta)
                        }
                        .testTag("tactical_nudge_${if (delta < 0) "minus" else "plus"}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = androidx.compose.ui.text.TextStyle(
                            fontFamily = GeistMonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (allowed) Color.White else tokens.inkTertiary,
                            fontFeatureSettings = "tnum"
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
            }
        }
    } else {
        Box(
            modifier = modifier
                .sizeIn(minHeight = 36.dp)
                .clip(shape)
                .background(if (isEnabled) tokens.nothingRed else tokens.surfaceCard)
                .border(
                    width = 1.dp,
                    color = if (isEnabled) tokens.nothingRed else tokens.hairlineStrong.copy(alpha = 0.5f),
                    shape = shape
                )
                .clickable(enabled = isEnabled) {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    GameHaptics.onDiceTap(view)
                    onActivateCard()
                }
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .graphicsLayer { alpha = if (isEnabled) 1f else 0.55f }
                .testTag(testTag),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = cardPillLabel,
                style = androidx.compose.ui.text.TextStyle(
                    fontFamily = GeistMonoFontFamily,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.4.sp,
                    color = if (isEnabled) Color.White else tokens.inkSecondary,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1
            )
        }
    }
}

/**
 * Brief non-blocking 1.3s drama pill rendered in White Nothing OS ceramic / Dark OLED style.
 */
@Composable
fun ArenaDramaPill(
    text: String,
    isAccentRed: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)
    val bg = if (isAccentRed) tokens.nothingRed else tokens.surfaceCard
    val borderCol = if (isAccentRed) Color.White.copy(alpha = 0.38f) else tokens.hairlineStrong
    val fg = if (isAccentRed) Color.White else tokens.inkPrimary
    val shape = RoundedCornerShape(999.dp)

    Box(
        modifier = modifier
            .background(bg, shape)
            .border(1.2.dp, borderCol, shape)
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .testTag("arena_drama_pill"),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = androidx.compose.ui.text.TextStyle(
                fontFamily = GeistMonoFontFamily,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.7.sp,
                color = fg,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1
        )
    }
}

