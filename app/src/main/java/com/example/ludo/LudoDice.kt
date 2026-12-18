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
 * Strictly decelerating pip-swap delays (ms) for a crisp physical 3D dice tumble (`sum == 550ms`):
 * rapid blur at lift-off (`45 -> 65 -> 95 -> 130 -> 215`) right before locking onto the rolled value.
 */
internal val LUDO_DICE_TUMBLE_DELAYS_MS: List<Long> = listOf(45L, 65L, 95L, 130L, 215L)
internal const val LUDO_DICE_TUMBLE_TOTAL_MS: Long = 550L
internal const val LUDO_DICE_MIN_OPTIMISTIC_SPIN_MS: Long = 420L
internal val LUDO_DICE_FAST_TUMBLE_DELAYS_MS: List<Long> = listOf(35L, 45L, 60L, 80L)
internal const val LUDO_DICE_FAST_TUMBLE_TOTAL_MS: Long = 220L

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
 * Shared 3-phase physical 3D-tumble Ludo die with strict anti-spoiler `displayedFace` separation:
 * 1. Never renders incoming `diceValue` until spinning finishes and the landing settle (`>= 0.88f`) triggers.
 * 2. On click at `0ms`, fires immediate hardware haptic + SoundPool dice shake while starting 3D tumble.
 * 3. Before tap on a fresh turn (`!hasRolled && !spinning`), displays a clean neutral ready state.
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
    tumbleDurationMs: Int = 440,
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

    LaunchedEffect(spinning, if (spinning) null else rollId, if (spinning) null else diceValue, hasRolled, reducedMotion, isProminent, tumbleDurationMs) {
        if (spinning) {
            wasSpinning = true
            settleProgress.snapTo(0f)
            if (internalDisplayedFace !in 1..6) {
                internalDisplayedFace = if (diceValue in 1..6) ((diceValue % 6) + 1) else 2
            }
            if (!reducedMotion) {
                sixGlowAlpha.snapTo(0f)
                val totalMs = tumbleDurationMs.coerceIn(180, 680)
                val rotZ1 = (totalMs * 0.34f).toInt().coerceAtLeast(50)
                val rotZ2 = (totalMs * 0.36f).toInt().coerceAtLeast(50)
                val rotZ3 = (totalMs - rotZ1 - rotZ2).coerceAtLeast(50)
                val hopUpMs = (totalMs * 0.38f).toInt().coerceAtLeast(60)
                val hopDownMs = (totalMs * 0.41f).toInt().coerceAtLeast(60)
                coroutineScope {
                    launch {
                        rotX.animateTo(
                            targetValue = rotX.value + 360f,
                            animationSpec = tween(durationMillis = totalMs, easing = FastOutSlowInEasing)
                        )
                    }
                    launch {
                        rotY.animateTo(
                            targetValue = rotY.value + 420f,
                            animationSpec = tween(durationMillis = totalMs, easing = FastOutSlowInEasing)
                        )
                    }
                    launch {
                        rotZ.animateTo(18f, tween(rotZ1, easing = FastOutSlowInEasing))
                        rotZ.animateTo(-14f, tween(rotZ2, easing = FastOutSlowInEasing))
                        rotZ.animateTo(0f, tween(rotZ3, easing = FastOutSlowInEasing))
                    }
                    launch {
                        hopScale.animateTo(1.24f, tween(hopUpMs, easing = FastOutSlowInEasing))
                        hopScale.animateTo(0.94f, tween(hopDownMs, easing = FastOutSlowInEasing))
                        hopScale.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        )
                    }
                    launch {
                        shadowLift.animateTo(1f, tween(hopUpMs, easing = FastOutSlowInEasing))
                        shadowLift.animateTo(0f, tween(hopDownMs, easing = FastOutSlowInEasing))
                    }
                    launch {
                        settleProgress.animateTo(0.88f, tween(durationMillis = totalMs, easing = FastOutSlowInEasing))
                    }
                    launch {
                        // Cycle strictly through non-repeating decoy faces on decelerating schedule
                        val schedule = listOf(45L, 65L, 95L, 130L)
                        var idx = 0
                        val spinSeed = System.nanoTime() xor rollId
                        while (isActive) {
                            internalDisplayedFace = nextDistinctDecoyFace(internalDisplayedFace, idx, spinSeed)
                            val waitMs = schedule.getOrElse(idx) { 130L }
                            idx++
                            delay(waitMs)
                        }
                    }
                }
            }
        } else {
            val landedFromSpin = wasSpinning
            wasSpinning = false
            rotX.snapTo(0f)
            rotY.snapTo(0f)
            rotZ.snapTo(0f)
            shadowLift.snapTo(0f)

            if (hasRolled && diceValue in 1..6) {
                // Reveal authoritative dice face ONLY on landing (>= 0.88f / settle)
                settleProgress.snapTo(1f)
                internalDisplayedFace = diceValue
                if (diceValue == 6 && isProminent) {
                    sixGlowAlpha.snapTo(1f)
                } else {
                    sixGlowAlpha.snapTo(0f)
                }
                if (!reducedMotion && landedFromSpin) {
                    coroutineScope {
                        launch {
                            hopScale.snapTo(0.92f)
                            hopScale.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                )
                            )
                        }
                        if (diceValue == 6 && isProminent) {
                            launch {
                                sixGlowAlpha.animateTo(
                                    targetValue = 0.45f,
                                    animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
                                )
                            }
                        }
                    }
                } else {
                    hopScale.snapTo(1f)
                    if (diceValue == 6 && isProminent) {
                        sixGlowAlpha.snapTo(0.45f)
                    }
                }
            } else {
                // Pre-roll / waiting turn state: neutral or dimmed previous face, never next turn's number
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
    } else if (hasRolled && settleProgress.value >= 0.88f && diceValue in 1..6) {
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
                contentDescription = if (showNeutral) {
                    "Roll Ludo dice"
                } else {
                    "Ludo dice showing $face"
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
                    rotationX = rotX.value
                    rotationY = rotY.value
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
