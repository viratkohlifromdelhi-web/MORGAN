package com.example.ui

import android.os.Looper
import android.os.MessageQueue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.zIndex
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorganMotion
import kotlin.coroutines.resume
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Ambient signal indicating whether the enclosing [WarmOverlaySlot] is currently visible & active.
 *
 * Pre-mounted screens parked in warm RAM read `LocalWarmOverlayActive.current` to:
 *  - disable `BackHandler` when closed so hidden overlays never intercept Back presses,
 *  - avoid marking conversations as foreground-resumed while hidden behind the Home screen,
 *  - defer non-essential per-open network refreshes until the overlay actually opens.
 *
 * Defaults to `true` for standalone / split-pane tablet compositions.
 */
val LocalWarmOverlayActive = compositionLocalOf { true }

/**
 * Snappy GPU spring shared across all Morgan secondary slide-over panels.
 */
val MorganSnappyOverlaySpring = spring<Float>(
    dampingRatio = 0.88f,
    stiffness = 480f
)

/**
 * Waits until at least 2 real UI frames have rendered AND the Main-thread MessageQueue reports idle
 * (with a safe 350ms upper bound so infinite subtle animations like a sync dot never starve it).
 * Guarantees zero background pre-mounting or heavy asset baking competes with Cold Start Frame 1!
 */
suspend fun awaitFirstFrameAndIdle() {
    withFrameNanos { }
    withFrameNanos { }
    withTimeoutOrNull(350L) {
        suspendCancellableCoroutine<Unit> { cont ->
            val queue = Looper.myQueue()
            val handler = MessageQueue.IdleHandler {
                if (cont.isActive) cont.resume(Unit)
                false
            }
            queue.addIdleHandler(handler)
            cont.invokeOnCancellation {
                runCatching { queue.removeIdleHandler(handler) }
            }
        }
    }
}

/**
 * Gentle post-first-frame-idle staggered pre-mount schedule protecting cold-start Frame 1 speed:
 *  - Frame 0:       Active `Chats` tab (`All` list only; HorizontalPager offscreen = 0)
 *  - Idle + 0 ms:   Flip HorizontalPager offscreen -> 3 (`Unread` / `Groups` / `Voice Live`)
 *  - Idle + 350 ms: Root Tabs (`World`, `Profile`) staggered 90ms apart
 *  - Idle + 750 ms: Single Warm `ConversationPane` shell + Stage-2 `preloadedMessagesByChatId`
 *  - Idle + 1150 ms: Warm Games Hub + Warm Contact Profile shell + (admin-only) AdminPanelScreen
 *  - Idle + 1600 ms: Low-priority `AssetVaultManager` 4-game boards/sprites + `SoundPool` bank
 */
object MorganOverlayPrewarmDelays {
    const val ROOT_TABS_IDLE_DELAY_MS = 450L
    const val ROOT_TAB_PER_MOUNT_STAGGER_MS = 120L
    const val CHAT_SHELL_MS = 850L
    const val GAMES_HUB_MS = 1_050L
    const val CONTACT_PROFILE_MS = 1_200L
    const val ADMIN_PANEL_MS = 1_350L
    const val ASSET_VAULT_IDLE_DELAY_MS = 1_650L
}

/**
 * Keep-Alive Reusable GPU Slide-Over Overlay Container.
 *
 * - Waits strictly for [awaitFirstFrameAndIdle] + [prewarmDelayMs] before pre-mounting its [content]
 *   in RAM (or mounts IMMEDIATELY on demand if the user taps early!).
 * - Opening & closing run strictly inside `Modifier.graphicsLayer` (`translationX`, `alpha`,
 *   `scaleX`/`scaleY`) using [MorganSnappyOverlaySpring] — zero layout reflow or screen inflation.
 * - When `!isOpen`, blocks all pointer events at [PointerEventPass.Initial], hides semantics from
 *   TalkBack via `invisibleToUser()`, and publishes `LocalWarmOverlayActive = false`.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun WarmOverlaySlot(
    isOpen: Boolean,
    prewarmDelayMs: Long? = null,
    shouldPrewarm: Boolean = true,
    disposeWhenClosed: Boolean = false,
    slideFraction: Float = 0.28f,
    slideDistance: Dp? = null,
    scaleFrom: Float = 1f,
    zIndex: Float = 1f,
    onProgressChanged: ((State<Float>) -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    var isMounted by remember { mutableStateOf(isOpen) }
    val reducedMotion = LocalReducedMotion.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    // On-demand override: if user taps before idle timer fires, mount immediately with zero wait.
    if (isOpen && !isMounted) {
        isMounted = true
    }

    // Optional post-first-frame-idle pre-mounting (disabled when prewarmDelayMs == null).
    LaunchedEffect(shouldPrewarm, prewarmDelayMs) {
        if (!isMounted && shouldPrewarm && prewarmDelayMs != null) {
            awaitFirstFrameAndIdle()
            delay(prewarmDelayMs)
            withFrameNanos { }
            isMounted = true
        }
    }

    val animation = animateFloatAsState(
        targetValue = if (isOpen) 1f else 0f,
        animationSpec = when {
            reducedMotion -> snap()
            isOpen -> MorganMotion.NavigationArriveTween
            else -> MorganMotion.NavigationPopTween
        },
        label = "warm_overlay_slot_progress"
    )

    val progress by animation
    SideEffect { onProgressChanged?.invoke(animation) }
    val inFlight by remember(animation) { derivedStateOf { animation.value > 0.004f } }

    val effectivelyVisible = isOpen || inFlight
    if (disposeWhenClosed && !effectivelyVisible) {
        if (isMounted) {
            isMounted = false
        }
        return
    }

    if (!isMounted) return

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(if (effectivelyVisible) zIndex else -1f)
            .graphicsLayer {
                translationX = when {
                    reducedMotion -> 0f
                    effectivelyVisible && slideDistance != null -> {
                        val travelPx = slideDistance.toPx() * (if (isRtl) -1f else 1f)
                        (1f - progress) * travelPx
                    }
                    effectivelyVisible -> (1f - progress) * size.width * slideFraction * (if (isRtl) -1f else 1f)
                    else -> size.width * 1.25f * (if (isRtl) -1f else 1f)
                }
                alpha = when {
                    !effectivelyVisible -> 0f
                    reducedMotion -> if (isOpen) 1f else 0f
                    else -> (0.82f + 0.18f * progress).coerceIn(0f, 1f)
                }
                val scale = if (reducedMotion || scaleFrom == 1f) {
                    1f
                } else {
                    scaleFrom + ((1f - scaleFrom) * progress)
                }
                scaleX = scale
                scaleY = scale
                clip = false
            }
            .then(
                if (!isOpen && effectivelyVisible) {
                    Modifier
                        .focusProperties { canFocus = false }
                        .semantics { invisibleToUser() }
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                } else if (!isOpen) {
                    Modifier
                        .focusProperties { canFocus = false }
                        .semantics { invisibleToUser() }
                } else {
                    Modifier
                }
            )
    ) {
        CompositionLocalProvider(LocalWarmOverlayActive provides isOpen) {
            content()
        }
    }
}

/**
 * Dedicated GPU-only overlay container for active live game sessions (Chess, Ludo, Snakes & Ladders,
 * Dots & Boxes, and Local Ludo Sandbox).
 *
 * Glides cleanly into view via `graphicsLayer` (Token N) with pre-baked boards
 * & sprites already warm in `AssetVaultManager`, and cleanly disposes the active game engine once
 * the exit transition completes so clocks, dice timers, and RTDB listeners never leak in memory.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun WarmGameOverlaySlot(
    isOpen: Boolean,
    zIndex: Float = 4f,
    onProgressChanged: ((State<Float>) -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val animation = animateFloatAsState(
        targetValue = if (isOpen) 1f else 0f,
        animationSpec = when {
            reducedMotion -> snap()
            isOpen -> MorganMotion.NavigationArriveTween
            else -> MorganMotion.NavigationPopTween
        },
        label = "warm_game_overlay_progress"
    )

    val progress by animation
    SideEffect { onProgressChanged?.invoke(animation) }
    val inFlight by remember(animation) { derivedStateOf { animation.value > 0.004f } }

    if (!isOpen && !inFlight) return

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(zIndex)
            .graphicsLayer {
                translationX = if (reducedMotion) {
                    0f
                } else {
                    val travel = size.width * 0.14f * (if (isRtl) -1f else 1f)
                    (1f - progress) * travel
                }
                alpha = if (reducedMotion) {
                    if (isOpen) 1f else 0f
                } else {
                    (0.82f + 0.18f * progress).coerceIn(0f, 1f)
                }
                val scale = if (reducedMotion) 1f else 0.985f + (0.015f * progress)
                scaleX = scale
                scaleY = scale
                clip = false
            }
            .then(
                if (!isOpen) {
                    Modifier
                        .focusProperties { canFocus = false }
                        .semantics { invisibleToUser() }
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                } else {
                    Modifier
                }
            )
    ) {
        CompositionLocalProvider(LocalWarmOverlayActive provides isOpen) {
            content()
        }
    }
}

/**
 * GPU-only dimming scrim layered between the parallax-shifted root workspace and sliding overlays.
 */
@Composable
fun ParallaxOverlayScrim(
    progress: () -> Float,
    maxAlpha: Float = 0.32f,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .focusProperties { canFocus = false }
            .graphicsLayer {
                alpha = (progress() * maxAlpha).coerceIn(0f, maxAlpha)
            }
            .background(Color.Black)
    )
}

/** Keep the last committed board until the exit animation disposes this slot. */
@Composable
internal fun <T> retainDuringExit(value: T): T {
    val active = LocalWarmOverlayActive.current
    val previous = remember { mutableStateOf(value) }
    if (active) SideEffect { previous.value = value }
    return if (active) value else previous.value
}
