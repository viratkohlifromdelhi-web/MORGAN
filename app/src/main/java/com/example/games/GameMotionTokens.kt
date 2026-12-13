package com.example.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.FeedbackManager
import com.example.data.feedback.FeedbackEvent
import com.example.data.feedback.FeedbackEventKind
import com.example.data.feedback.FeedbackOrigin
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorganMotion
import com.example.ui.theme.MorganTheme
import kotlinx.coroutines.launch

/**
 * Resolution priority for overlapping board game events (Section 7):
 * terminal result > local check > capture/home > special landing > routine contact > intermediate grain.
 */
enum class GameContactCategory(val priority: Int) {
    INTERMEDIATE_GRAIN(1),
    ROUTINE_LANDING(2),
    SPECIAL_LANDING(3),
    CAPTURE_OR_HOME(4),
    LOCAL_CHECK(5),
    TERMINAL_RESULT(6)
}

data class ResolvedGameContact(
    val category: GameContactCategory,
    val eventKind: FeedbackEventKind,
    val origin: FeedbackOrigin
)

/**
 * Resolves overlapping same-contact cues deterministically to at most one event.
 */
fun resolveGameContactPrecedence(
    isTerminalWin: Boolean = false,
    isTerminalDrawOrLoss: Boolean = false,
    isLocalCheck: Boolean = false,
    isCapture: Boolean = false,
    isHomeReached: Boolean = false,
    isSpecialLanding: Boolean = false,
    isRoutineLanding: Boolean = false,
    isIntermediateGrain: Boolean = false,
    origin: FeedbackOrigin = FeedbackOrigin.LOCAL
): ResolvedGameContact? {
    return when {
        isTerminalWin -> ResolvedGameContact(
            GameContactCategory.TERMINAL_RESULT,
            FeedbackEventKind.GAME_MATCH_WIN,
            FeedbackOrigin.LOCAL
        )
        isTerminalDrawOrLoss -> null // Loss / draw uses a quiet neutral Raised card
        isLocalCheck -> ResolvedGameContact(
            GameContactCategory.LOCAL_CHECK,
            FeedbackEventKind.GAME_CHESS_CHECK_LOCAL,
            FeedbackOrigin.LOCAL // Local alert remains tactile even on remote opponent's move
        )
        isCapture -> ResolvedGameContact(
            GameContactCategory.CAPTURE_OR_HOME,
            FeedbackEventKind.GAME_CAPTURE,
            origin
        )
        isHomeReached -> ResolvedGameContact(
            GameContactCategory.CAPTURE_OR_HOME,
            FeedbackEventKind.GAME_SPECIAL_LAND,
            origin
        )
        isSpecialLanding -> ResolvedGameContact(
            GameContactCategory.SPECIAL_LANDING,
            FeedbackEventKind.GAME_SPECIAL_LAND,
            origin
        )
        isRoutineLanding -> ResolvedGameContact(
            GameContactCategory.ROUTINE_LANDING,
            FeedbackEventKind.GAME_BOARD_LAND,
            origin
        )
        isIntermediateGrain -> ResolvedGameContact(
            GameContactCategory.INTERMEDIATE_GRAIN,
            FeedbackEventKind.GAME_HOP_GRAIN,
            origin
        )
        else -> null
    }
}

/**
 * Tracks a single board timeline's last dispatched move/hop revision and deduplicates contact pulses.
 */
class GameContactTimeline(
    initialRevision: Long = 0L
) {
    var lastSettledRevision: Long = initialRevision
        private set

    fun seedRevision(revision: Long) {
        lastSettledRevision = revision
    }

    fun tryDispatchContact(
        roomId: String,
        revision: Long,
        contact: ResolvedGameContact?,
        contactTag: String = "land",
        dispatch: (FeedbackEvent) -> Unit = { FeedbackManager.dispatch(it) }
    ): Boolean {
        if (revision <= lastSettledRevision) return false
        lastSettledRevision = revision
        val resolved = contact ?: return false
        dispatch(
            FeedbackEvent(
                id = "${roomId}_${revision}_$contactTag",
                kind = resolved.eventKind,
                origin = resolved.origin,
                roomId = roomId,
                revision = revision
            )
        )
        return true
    }
}

/**
 * Drives Token G board contact squash (`scaleX 1.035f`, `scaleY 0.965f` at 40 ms,
 * restored by 130 ms) plus a 20% shadow radius tightening (`1f -> 0.8f -> 1f`).
 */
@Stable
class ContactSquashState {
    internal var triggerCount by mutableIntStateOf(0)
    internal val scaleXAnim = Animatable(1f)
    internal val scaleYAnim = Animatable(1f)
    internal val shadowScaleAnim = Animatable(1f)

    val scaleX: Float get() = scaleXAnim.value
    val scaleY: Float get() = scaleYAnim.value
    val shadowScale: Float get() = shadowScaleAnim.value

    fun pulse() {
        triggerCount++
    }
}

@Composable
fun rememberContactSquashState(key: Any? = Unit): ContactSquashState {
    val state = remember(key) { ContactSquashState() }
    val reducedMotion = LocalReducedMotion.current
    LaunchedEffect(state.triggerCount, reducedMotion) {
        if (state.triggerCount <= 0) return@LaunchedEffect
        if (reducedMotion) {
            state.scaleXAnim.snapTo(1f)
            state.scaleYAnim.snapTo(1f)
            state.shadowScaleAnim.snapTo(1f)
        } else {
            launch {
                state.scaleXAnim.animateTo(1.035f, tween(durationMillis = 40, easing = MorganMotion.ArriveEasing))
                state.scaleXAnim.animateTo(1f, tween(durationMillis = 90, easing = MorganMotion.ArriveEasing))
            }
            launch {
                state.scaleYAnim.animateTo(0.965f, tween(durationMillis = 40, easing = MorganMotion.ArriveEasing))
                state.scaleYAnim.animateTo(1f, tween(durationMillis = 90, easing = MorganMotion.ArriveEasing))
            }
            state.shadowScaleAnim.animateTo(0.80f, tween(durationMillis = 40, easing = MorganMotion.ArriveEasing))
            state.shadowScaleAnim.animateTo(1f, tween(durationMillis = 90, easing = MorganMotion.ArriveEasing))
        }
    }
    return state
}

/**
 * Token F match-result reveal: `0.975f` scale and `+8.dp` translation settling in `230 ms`,
 * paired with a single `360 ms` clipped gold rim sweep that turns static afterwards.
 */
fun Modifier.tokenFResultReveal(
    visible: Boolean,
    showGoldSweep: Boolean = true,
    cornerRadius: Dp = 20.dp
): Modifier = composed {
    val reducedMotion = LocalReducedMotion.current
    val colors = MorganTheme.colors
    // Result cards enter composition already visible. Start a real timeline on insertion.
    val reveal = remember { Animatable(0f) }
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(visible, reducedMotion) {
        val target = if (visible) 1f else 0f
        if (reducedMotion) reveal.snapTo(target)
        else reveal.animateTo(target, MorganMotion.ResultRevealTween)
    }
    LaunchedEffect(visible, showGoldSweep, reducedMotion) {
        sweep.snapTo(0f)
        if (visible && showGoldSweep && !reducedMotion)
            sweep.animateTo(1f, tween(440, easing = MorganMotion.ArriveEasing))
    }
    this
        .graphicsLayer {
            val progress = reveal.value
            val s = if (reducedMotion) 1f else 0.975f + 0.025f * progress
            scaleX = s
            scaleY = s
            translationY = if (reducedMotion) 0f else (1f - progress) * 8.dp.toPx()
            alpha = if (reducedMotion) (if (visible) 1f else 0f) else progress
        }
        .drawWithContent {
            drawContent()
            if (showGoldSweep && !reducedMotion && sweep.value > 0.01f && sweep.value < 0.99f) {
                val r = cornerRadius.toPx()
                val x = size.width * sweep.value
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, colors.gold.copy(alpha = 0.7f), Color.Transparent),
                        startX = x - 56.dp.toPx(),
                        endX = x + 56.dp.toPx()
                    ),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }
}
