package com.example.ludo

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import kotlin.math.ceil

/**
 * Pure monotonic countdown math for Ludo's 60-second turn timer.
 *
 * Anchoring remaining time once per immutable [turnKey] onto a monotonic clock
 * (`SystemClock.elapsedRealtime()`) prevents RTDB/wall-clock drift, backward jumps,
 * and coarse integer-second quantization flicker while keeping background → foreground
 * resume accurate.
 */
@Immutable
data class LudoTurnTimerAnchor(
    val turnKey: String,
    val anchorElapsedMs: Long,
    val initialRemainingMs: Long,
    val durationMs: Long
) {
    val safeDurationMs: Long = durationMs.coerceAtLeast(1_000L)
    val deadlineElapsedMs: Long = anchorElapsedMs + initialRemainingMs.coerceIn(0L, safeDurationMs)
    val maxWholeSeconds: Int = ((safeDurationMs + 999L) / 1000L).toInt().coerceAtLeast(1)

    fun remainingMsAt(nowElapsedMs: Long): Long =
        (deadlineElapsedMs - nowElapsedMs).coerceIn(0L, safeDurationMs)

    fun progressAt(nowElapsedMs: Long): Float =
        (remainingMsAt(nowElapsedMs).toFloat() / safeDurationMs.toFloat()).coerceIn(0f, 1f)

    fun wholeSecondsAt(nowElapsedMs: Long): Int {
        val rem = remainingMsAt(nowElapsedMs)
        if (rem <= 0L) return 0
        return ceil(rem.toDouble() / 1000.0).toInt().coerceIn(0, maxWholeSeconds)
    }
}

object LudoTurnTimerMath {
    const val LOW_TIME_WARNING_SECONDS = 10
    const val LOW_TIME_WARNING_FRACTION = 10f / 60f

    fun buildTurnKey(
        matchId: String,
        turnSeat: Int,
        phase: LudoGamePhase,
        turnStartedAt: Long,
        seq: Long = 0L
    ): String = "${matchId}_${turnSeat}_${phase.wire}_${turnStartedAt}_$seq"

    fun computeAuthoritativeRemainingMs(
        turnExpiresAt: Long,
        turnStartedAt: Long,
        turnDurationMs: Long,
        serverNowMs: Long
    ): Long {
        val safeDur = if (turnDurationMs > 0L) turnDurationMs else LudoEngine.TURN_DURATION_MS
        val effectiveExpiresAt = when {
            turnExpiresAt > 0L -> turnExpiresAt
            turnStartedAt > 0L -> turnStartedAt + safeDur
            else -> serverNowMs + safeDur
        }
        return (effectiveExpiresAt - serverNowMs).coerceIn(0L, safeDur)
    }

    /**
     * Advances a monotonic progress value without ever jumping backward within the same turn key.
     */
    fun clampMonotonicProgress(candidate: Float, previous: Float): Float =
        candidate.coerceIn(0f, 1f).coerceAtMost(previous.coerceIn(0f, 1f))

    /**
     * Computes whole displayed seconds (ceil clamped to `0..maxSeconds`), monotonic within a turn.
     */
    fun clampMonotonicSeconds(candidate: Int, previous: Int, maxSeconds: Int): Int {
        val safeMax = maxSeconds.coerceAtLeast(1)
        return candidate.coerceIn(0, safeMax).coerceAtMost(previous.coerceIn(0, safeMax))
    }

    fun formatCompactSeconds(seconds: Int): String = "${seconds.coerceAtLeast(0)}s"
}

/**
 * Leaf-isolated countdown state updated strictly on `withFrameNanos` inside a dedicated
 * coroutine so the board, header, and sibling player pods never recompose on frame ticks.
 */
@Immutable
data class LudoLiveTurnTimer(
    val progressState: State<Float>,
    val wholeSecondsState: State<Int>,
    val lowTimeThresholdFraction: Float = LudoTurnTimerMath.LOW_TIME_WARNING_FRACTION
)

@Composable
fun rememberLudoLiveTurnTimer(
    turnKey: String,
    initialRemainingMs: Long,
    durationMs: Long,
    isActive: Boolean
): LudoLiveTurnTimer {
    val safeDurationMs = if (durationMs > 0L) durationMs else LudoEngine.TURN_DURATION_MS
    val anchor = remember(turnKey, isActive) {
        val nowElapsed = SystemClock.elapsedRealtime()
        LudoTurnTimerAnchor(
            turnKey = turnKey,
            anchorElapsedMs = nowElapsed,
            initialRemainingMs = if (isActive) initialRemainingMs.coerceIn(0L, safeDurationMs) else safeDurationMs,
            durationMs = safeDurationMs
        )
    }
    val progressState = remember(turnKey, isActive) {
        mutableFloatStateOf(if (isActive) anchor.progressAt(anchor.anchorElapsedMs) else 1f)
    }
    val wholeSecondsState = remember(turnKey, isActive) {
        mutableIntStateOf(if (isActive) anchor.wholeSecondsAt(anchor.anchorElapsedMs) else anchor.maxWholeSeconds)
    }

    LaunchedEffect(anchor, isActive) {
        if (!isActive) {
            progressState.floatValue = 1f
            wholeSecondsState.intValue = anchor.maxWholeSeconds
            return@LaunchedEffect
        }
        var lastProgress = progressState.floatValue
        var lastSeconds = wholeSecondsState.intValue
        while (true) {
            val nowElapsed = SystemClock.elapsedRealtime()
            val nextProgress = LudoTurnTimerMath.clampMonotonicProgress(
                candidate = anchor.progressAt(nowElapsed),
                previous = lastProgress
            )
            if (nextProgress != lastProgress) {
                lastProgress = nextProgress
                progressState.floatValue = nextProgress
            }
            val nextSeconds = LudoTurnTimerMath.clampMonotonicSeconds(
                candidate = anchor.wholeSecondsAt(nowElapsed),
                previous = lastSeconds,
                maxSeconds = anchor.maxWholeSeconds
            )
            if (nextSeconds != lastSeconds) {
                lastSeconds = nextSeconds
                wholeSecondsState.intValue = nextSeconds
            }
            if (nextProgress <= 0f) break
            withFrameNanos { }
        }
    }

    return remember(progressState, wholeSecondsState, safeDurationMs) {
        LudoLiveTurnTimer(
            progressState = progressState,
            wholeSecondsState = wholeSecondsState,
            lowTimeThresholdFraction = (10_000f / safeDurationMs.toFloat()).coerceIn(0.05f, 0.35f)
        )
    }
}
