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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.games.GameHaptics
import com.example.games.GameSoundEngine
import com.example.ui.theme.LocalReducedMotion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Strictly decelerating pip-swap delays (ms) for a crisp physical 2.5D dice spin (`sum == 480ms`):
 * rapid blur at lift-off (`45 -> 65 -> 85 -> 120 -> 165`) right before locking onto the rolled value.
 */
internal val LUDO_DICE_TUMBLE_DELAYS_MS: List<Long> = listOf(65L, 65L, 65L, 65L, 65L, 35L)
internal const val LUDO_DICE_TUMBLE_TOTAL_MS: Long = 360L
internal const val LUDO_DICE_MIN_OPTIMISTIC_SPIN_MS: Long = 360L
internal const val LUDO_DICE_AI_MIN_SPIN_MS: Long = 200L
internal const val LUDO_DICE_SETTLE_MS: Long = 130L
internal const val LUDO_DICE_DECOY_INTERVAL_MS: Long = 65L
internal val LUDO_DICE_FAST_TUMBLE_DELAYS_MS: List<Long> = listOf(65L, 65L, 70L)
internal const val LUDO_DICE_FAST_TUMBLE_TOTAL_MS: Long = 200L

private val TERRACOTTA_SIX_PIP = Color(0xFFE4582E)
private val GOLD_SIX_BORDER = Color(0xFFF59E0B)
private val GOLD_SIX_HALO = Color(0xFFFFC93C)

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

/**
 * Shared 2-stage physical 2.5D Ludo die with strict anti-spoiler `displayedFace` separation:
 * - Stage A (`spinning == true`): continuous frame-driven tumble (`rotZ` advances smoothly,
 *   clamped `±26°` `rotX`/`rotY` wobble, decoy faces cycling every `65ms`) with zero mid-air stalls.
 * - Stage B (`spinning -> false`): locks `displayedFace = diceValue` instantly, snaps `rotZ`
 *   forward to the nearest `360°` multiple (never unwinds backwards), and settles with a crisp
 *   `130ms` spring (`stiffness = 620f`, scale `1.14f -> 1.0f`).
 */
@Composable
fun Ludo3DTumbleDice(
    diceValue: Int,
    isRolling: Boolean,
    canRoll: Boolean,
    accentColor: Color,
    accentHighlight: Color = accentColor,
    accentDark: Color = accentColor,
    dieSize: Dp = 43.dp,
    touchTargetSize: Dp = 48.dp,
    isProminent: Boolean = true,
    tintBody: Boolean = false,
    pauseIdleAnimations: Boolean = false,
    tumbleDurationMs: Int = 360,
    hasRolled: Boolean = diceValue in 1..6,
    rollId: Long = 0L,
    isLocalRollPending: Boolean = false,
    testTag: String? = null,
    modifier: Modifier = Modifier,
    onRoll: () -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    val view = LocalView.current
    val spinning = isRolling || isLocalRollPending

    val readyScale = if (canRoll && !spinning && !reducedMotion && !pauseIdleAnimations) {
        val pulse = rememberInfiniteTransition(label = "ludo_3d_dice_ready")
        pulse.animateFloat(
            initialValue = 1f,
            targetValue = 1.055f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 650, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "ludo_3d_dice_ready_scale"
        ).value
    } else {
        1f
    }

    val rotX = remember { Animatable(0f) }
    val rotY = remember { Animatable(0f) }
    val rotZ = remember { Animatable(0f) }
    val hopScale = remember { Animatable(1f) }
    val shadowLift = remember { Animatable(0f) }
    val sixGlowAlpha = remember { Animatable(0f) }
    val settleProgress = remember { Animatable(if (!spinning && hasRolled && diceValue in 1..6) 1f else 0f) }
    var wasSpinning by remember { mutableStateOf(false) }

    // Decoupled visual face: 0 = neutral ready pip; 1..6 = decoy (while spinning) or landed result.
    var internalDisplayedFace by remember {
        mutableIntStateOf(if (!spinning && hasRolled && diceValue in 1..6) diceValue else 0)
    }

    LaunchedEffect(spinning, if (spinning) null else rollId, if (spinning) null else diceValue, hasRolled, reducedMotion, isProminent) {
        if (spinning) {
            wasSpinning = true
            settleProgress.snapTo(0f)
            if (internalDisplayedFace !in 1..6) {
                internalDisplayedFace = if (diceValue in 1..6) ((diceValue % 6) + 1) else 2
            }
            if (!reducedMotion) {
                sixGlowAlpha.snapTo(0f)
                coroutineScope {
                    // Stage A: Continuous frame-driven spin — never stops/freezes while awaiting RTDB!
                    launch {
                        val spinStartNanos = androidx.compose.runtime.withFrameNanos { it }
                        val baseRotZ = rotZ.value % 360f
                        var prevNanos = spinStartNanos
                        var accumZ = baseRotZ
                        while (isActive) {
                            val nowNanos = androidx.compose.runtime.withFrameNanos { it }
                            val dtMs = ((nowNanos - prevNanos) / 1_000_000f).coerceIn(0f, 34f)
                            prevNanos = nowNanos
                            val elapsedSec = (nowNanos - spinStartNanos) / 1_000_000_000f
                            // Steady 760 deg/s spin + smooth clamped ±26° 2.5D wobble (never hits 90° sliver)
                            accumZ += dtMs * 0.76f
                            rotZ.snapTo(accumZ)
                            rotX.snapTo((kotlin.math.sin(elapsedSec * 15.5) * 24.0).toFloat().coerceIn(-26f, 26f))
                            rotY.snapTo((kotlin.math.cos(elapsedSec * 13.0) * 26.0).toFloat().coerceIn(-26f, 26f))
                        }
                    }
                    launch {
                        hopScale.animateTo(1.14f, tween(durationMillis = 120, easing = FastOutSlowInEasing))
                    }
                    launch {
                        shadowLift.animateTo(1f, tween(durationMillis = 120, easing = FastOutSlowInEasing))
                    }
                    launch {
                        // Cycle strictly through non-repeating decoy faces every 65ms
                        var idx = 0
                        val spinSeed = System.nanoTime() xor rollId
                        while (isActive) {
                            internalDisplayedFace = nextDistinctDecoyFace(internalDisplayedFace, idx, spinSeed)
                            idx++
                            delay(LUDO_DICE_DECOY_INTERVAL_MS)
                        }
                    }
                }
            }
        } else {
            val landedFromSpin = wasSpinning
            wasSpinning = false

            if (hasRolled && diceValue in 1..6) {
                // Stage B: Lock authoritative face IMMEDIATELY on landing frame
                settleProgress.snapTo(1f)
                internalDisplayedFace = diceValue
                if (diceValue == 6 && isProminent) {
                    sixGlowAlpha.snapTo(1f)
                } else {
                    sixGlowAlpha.snapTo(0f)
                }
                if (!reducedMotion && landedFromSpin) {
                    // Forward-only snap target to exact next 360° multiple so die NEVER unwinds backwards or jumps
                    val currentZ = rotZ.value
                    val modZ = ((currentZ % 360f) + 360f) % 360f
                    val remainingZ = if (modZ < 2f || modZ > 358f) 0f else (360f - modZ)
                    val targetZ = currentZ + remainingZ
                    val settleMs = LUDO_DICE_SETTLE_MS.toInt()
                    coroutineScope {
                        launch {
                            if (targetZ != currentZ) {
                                rotZ.animateTo(targetZ, tween(durationMillis = settleMs, easing = FastOutSlowInEasing))
                            }
                            rotZ.snapTo(0f)
                        }
                        launch {
                            rotX.animateTo(0f, tween(durationMillis = 100, easing = FastOutSlowInEasing))
                        }
                        launch {
                            rotY.animateTo(0f, tween(durationMillis = 100, easing = FastOutSlowInEasing))
                        }
                        launch {
                            shadowLift.animateTo(0f, tween(durationMillis = 110, easing = FastOutSlowInEasing))
                        }
                        launch {
                            hopScale.snapTo(1.14f)
                            hopScale.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = 620f
                                )
                            )
                        }
                        if (diceValue == 6 && isProminent) {
                            launch {
                                sixGlowAlpha.animateTo(
                                    targetValue = 0.45f,
                                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                                )
                            }
                        }
                    }
                } else {
                    rotX.snapTo(0f)
                    rotY.snapTo(0f)
                    rotZ.snapTo(0f)
                    shadowLift.snapTo(0f)
                    hopScale.snapTo(1f)
                    if (diceValue == 6 && isProminent) {
                        sixGlowAlpha.snapTo(0.45f)
                    }
                }
            } else {
                // Pre-roll / waiting turn state: neutral state, never leak next or previous turn's 6 glow
                rotX.snapTo(0f)
                rotY.snapTo(0f)
                rotZ.snapTo(0f)
                shadowLift.snapTo(0f)
                settleProgress.snapTo(0f)
                internalDisplayedFace = if (!hasRolled) 0 else diceValue.coerceIn(1, 6)
                hopScale.snapTo(1f)
                sixGlowAlpha.snapTo(0f)
            }
        }
    }

    // While spinning, never fall back to authoritative diceValue; only show decoy internalDisplayedFace
    val activeVisualFace = if (spinning) {
        internalDisplayedFace.coerceIn(1, 6)
    } else if (hasRolled && settleProgress.value >= 0.85f && diceValue in 1..6) {
        diceValue
    } else {
        internalDisplayedFace
    }
    val showNeutral = activeVisualFace !in 1..6
    val face = activeVisualFace.coerceIn(1, 6)
    val isGoldSix = !spinning && !showNeutral && face == 6 && isProminent
    val diceAlpha = when {
        spinning || isProminent || canRoll -> 1f
        showNeutral -> 0.68f
        else -> 0.78f
    }
    val minTouch = touchTargetSize.coerceAtLeast(48.dp)

    Box(
        modifier = modifier
            .sizeIn(minWidth = minTouch, minHeight = minTouch)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = canRoll && !spinning) {
                GameHaptics.onDiceTap(view)
                GameSoundEngine.play(GameSoundEngine.GameSfxCue.DICE_SHAKE)
                onRoll()
            }
            .semantics {
                contentDescription = when {
                    spinning -> "Rolling Ludo dice"
                    showNeutral && canRoll -> "Roll Ludo dice"
                    showNeutral -> "Waiting for turn"
                    else -> "Ludo dice showing $face"
                }
            }
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        // Dynamic ground shadow: shrinks and softens while the die lifts, sharpens on landing
        Canvas(modifier = Modifier.size(dieSize)) {
            val w = size.width
            val h = size.height
            val lift = shadowLift.value.coerceIn(0f, 1f)
            val shadowScale = 1f - 0.24f * lift
            val shadowAlpha = (0.42f - 0.28f * lift).coerceIn(0.10f, 0.45f)
            val sw = w * shadowScale
            val sh = h * shadowScale
            val sx = (w - sw) * 0.5f
            val sy = (h - sh) * 0.5f + (2.5.dp.toPx() + 2.dp.toPx() * lift)
            drawRoundRect(
                color = Color.Black.copy(alpha = shadowAlpha),
                topLeft = Offset(sx, sy),
                size = Size(sw, sh),
                cornerRadius = CornerRadius(sw * 0.24f, sh * 0.24f)
            )
        }

        // Elevated 3D die cube + vector pips
        Canvas(
            modifier = Modifier
                .size(dieSize)
                .graphicsLayer {
                    cameraDistance = 12f * density
                    alpha = diceAlpha
                    val totalScale = readyScale * hopScale.value
                    scaleX = totalScale
                    scaleY = totalScale
                    rotationX = rotX.value.coerceIn(-28f, 28f)
                    rotationY = rotY.value.coerceIn(-28f, 28f)
                    rotationZ = rotZ.value
                    translationY = -shadowLift.value * 5.dp.toPx()
                }
        ) {
            val w = size.width
            val h = size.height
            val corner = CornerRadius(w * 0.23f, h * 0.23f)

            // Radiant gold halo when a 6 lands
            if (isGoldSix && sixGlowAlpha.value > 0.02f) {
                val pad = 3.dp.toPx()
                drawRoundRect(
                    color = GOLD_SIX_HALO.copy(alpha = 0.44f * sixGlowAlpha.value),
                    topLeft = Offset(-pad, -pad),
                    size = Size(w + pad * 2f, h + pad * 2f),
                    cornerRadius = CornerRadius(w * 0.28f, h * 0.28f)
                )
            }

            // Sculpted rounded die face gradient
            val bodyColors = when {
                tintBody -> listOf(accentHighlight, accentColor, accentDark)
                isGoldSix -> listOf(Color(0xFFFFFDF0), Color(0xFFFFE9A3))
                canRoll -> listOf(Color(0xFFFFFFFF), Color(0xFFF1EFE9))
                else -> listOf(Color(0xFFF8FAFC), Color(0xFFE2E8F0))
            }
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = bodyColors,
                    start = Offset.Zero,
                    end = Offset(w, h)
                ),
                size = Size(w, h),
                cornerRadius = corner
            )

            // Top-left inner specular highlight & bottom-right subtle bevel shading
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (tintBody) 0.36f else 0.72f),
                        Color.Transparent,
                        Color.Black.copy(alpha = if (tintBody) 0.22f else 0.10f)
                    )
                ),
                topLeft = Offset(1.5f, 1.5f),
                size = Size(w - 3f, h - 3f),
                cornerRadius = CornerRadius(w * 0.20f, h * 0.20f)
            )

            // Outer bevel border
            val borderStroke = when {
                isGoldSix -> GOLD_SIX_BORDER
                canRoll -> accentColor
                tintBody -> Color.Black.copy(alpha = 0.42f)
                else -> Color(0xFF94A3B8)
            }
            drawRoundRect(
                color = borderStroke,
                size = Size(w, h),
                cornerRadius = corner,
                style = Stroke(width = if (isGoldSix || canRoll) 2.6.dp.toPx() else 1.5.dp.toPx())
            )

            // Inner specular rim
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (tintBody) 0.58f else 0.85f),
                        Color.White.copy(alpha = 0.10f)
                    )
                ),
                topLeft = Offset(2.8f, 2.8f),
                size = Size(w - 5.6f, h - 5.6f),
                cornerRadius = CornerRadius(w * 0.17f, h * 0.17f),
                style = Stroke(width = 1.1.dp.toPx())
            )

            // Crisp vector pips (neutral ready center ring/dot before tap; 6 pips in Terracotta/Gold)
            val pipR = w * if (tintBody) 0.105f else 0.092f
            val l = w * 0.27f
            val c = w * 0.50f
            val r = w * 0.73f
            if (showNeutral) {
                drawCircle(
                    color = accentColor.copy(alpha = if (canRoll) 0.32f else 0.18f),
                    radius = pipR * 1.9f,
                    center = Offset(c, c),
                    style = Stroke(width = 1.6.dp.toPx())
                )
                drawCircle(
                    color = accentColor.copy(alpha = if (canRoll) 0.92f else 0.55f),
                    radius = pipR * 1.05f,
                    center = Offset(c, c)
                )
            } else {
                val pips = when (face) {
                    1 -> listOf(Offset(c, c))
                    2 -> listOf(Offset(l, l), Offset(r, r))
                    3 -> listOf(Offset(l, l), Offset(c, c), Offset(r, r))
                    4 -> listOf(Offset(l, l), Offset(r, l), Offset(l, r), Offset(r, r))
                    5 -> listOf(Offset(l, l), Offset(r, l), Offset(c, c), Offset(l, r), Offset(r, r))
                    else -> listOf(
                        Offset(l, l), Offset(r, l),
                        Offset(l, c), Offset(r, c),
                        Offset(l, r), Offset(r, r)
                    )
                }
                val pipColor = when {
                    tintBody -> if (face == 6) Color(0xFFFFF3B0) else Color(0xFFFFFDF7)
                    face == 6 -> TERRACOTTA_SIX_PIP
                    else -> Color(0xFF14171F)
                }
                pips.forEach { pt ->
                    drawCircle(
                        color = Color.Black.copy(alpha = if (tintBody) 0.45f else 0.16f),
                        radius = pipR + 0.8f,
                        center = Offset(pt.x, pt.y + 0.8f)
                    )
                    drawCircle(
                        color = pipColor,
                        radius = pipR,
                        center = pt
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = if (tintBody) 0.75f else 0.30f),
                        radius = pipR * 0.30f,
                        center = Offset(pt.x - pipR * 0.22f, pt.y - pipR * 0.22f)
                    )
                }
            }
        }
    }
}
