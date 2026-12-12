package com.example.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import com.example.data.FeedbackManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Unified hardware-accelerated spring-physics motion language across Morgan.
 * All scale/translation/alpha animations are strictly deferred to `Modifier.graphicsLayer {}`
 * or `Modifier.offset { IntOffset(...) }` so Compose never re-runs Composition on animation frames.
 */
object MorganMotion {
    /** Crisp tactile press-down and release rebound for buttons, pills, tiles, and rows. */
    val TactilePressSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.62f,
        stiffness = 900f
    )

    /** Fast, zero-overshoot glide for screen push/pop transitions and overlays. */
    val SnappyPanelSpring: SpringSpec<IntOffset> = spring(
        dampingRatio = 0.88f,
        stiffness = 520f
    )

    /** Smooth horizontal pill spring for Bottom Nav & Rail active indicator glides. */
    val TabIndicatorSpring: SpringSpec<Dp> = spring(
        dampingRatio = 0.78f,
        stiffness = 550f
    )

    /** Elastic pop spring for double-tap hearts, reaction chips, legal chess dots, and captured boxes. */
    val ReactionPopSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.52f,
        stiffness = 680f
    )

    /** Weighty physical spring for 3D dice landings, pawn hops, ladder climbs, and ink line snaps. */
    val GamePhysicsSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.68f,
        stiffness = 420f
    )
}

/**
 * Tactile spring bounce click modifier.
 * Animates scale strictly in the Draw/GPU `graphicsLayer` phase (zero composition overhead).
 */
fun Modifier.morganBounceClick(
    pressedScale: Float = 0.94f,
    haptic: Boolean = true,
    playSound: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = MorganMotion.TactilePressSpring,
        label = "morgan_bounce_scale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = {
                if (haptic) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                if (playSound) {
                    FeedbackManager.playUiTap()
                }
                onClick()
            }
        )
}

/**
 * Combined click + long-click tactile spring bounce modifier (for chat rows and cards).
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.morganBounceCombinedClick(
    pressedScale: Float = 0.985f,
    haptic: Boolean = false,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = MorganMotion.TactilePressSpring,
        label = "morgan_combined_bounce_scale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = {
                if (haptic) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onClick()
            },
            onLongClick = onLongClick
        )
}

/**
 * Pure GPU-layer press scale without overriding an existing clickable / Surface onClick.
 */
fun Modifier.morganPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.94f,
    enabled: Boolean = true
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = MorganMotion.TactilePressSpring,
        label = "morgan_press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Hardware-accelerated floating ❤️ burst for double-tap message reactions:
 * springs `0.3f -> 1.35f -> 1.0f` while drifting upward and fading out strictly inside `graphicsLayer`.
 */
@Composable
fun FloatingHeartBurst(
    burstTrigger: Int,
    modifier: Modifier = Modifier,
    emoji: String = "❤️",
    fontSizeSp: Float = 32f
) {
    val scaleAnim = remember { Animatable(0f) }
    val alphaAnim = remember { Animatable(0f) }
    val driftYAnim = remember { Animatable(0f) }

    LaunchedEffect(burstTrigger) {
        if (burstTrigger <= 0) return@LaunchedEffect
        scaleAnim.snapTo(0.3f)
        alphaAnim.snapTo(1f)
        driftYAnim.snapTo(0f)

        val driftJob = launch {
            driftYAnim.animateTo(
                targetValue = -54f,
                animationSpec = tween(durationMillis = 480)
            )
        }
        scaleAnim.animateTo(
            targetValue = 1.35f,
            animationSpec = MorganMotion.ReactionPopSpring
        )
        scaleAnim.animateTo(
            targetValue = 1.0f,
            animationSpec = tween(durationMillis = 100)
        )
        delay(120L)
        alphaAnim.animateTo(0f, tween(durationMillis = 190))
        driftJob.cancel()
        scaleAnim.snapTo(0f)
    }

    Text(
        text = emoji,
        fontSize = fontSizeSp.sp,
        modifier = modifier.graphicsLayer {
            val s = scaleAnim.value
            val a = alphaAnim.value
            scaleX = s
            scaleY = s
            alpha = a
            translationY = driftYAnim.value
        }
    )
}
