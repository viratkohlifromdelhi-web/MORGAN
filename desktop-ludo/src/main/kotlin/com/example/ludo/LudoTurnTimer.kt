package com.example.ludo

import kotlin.math.ceil

/**
 * Pure monotonic countdown math for Ludo's 60-second turn timer on JVM.
 * Anchors remaining time once per immutable [turnKey] onto `System.nanoTime() / 1_000_000L`
 * so RTDB/wall-clock drift, backward jumps, and frame jitter cannot flicker the progress bar.
 */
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

    fun monotonicMillis(): Long = System.nanoTime() / 1_000_000L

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

    fun clampMonotonicProgress(candidate: Float, previous: Float): Float =
        candidate.coerceIn(0f, 1f).coerceAtMost(previous.coerceIn(0f, 1f))

    fun clampMonotonicSeconds(candidate: Int, previous: Int, maxSeconds: Int): Int {
        val safeMax = maxSeconds.coerceAtLeast(1)
        return candidate.coerceIn(0, safeMax).coerceAtMost(previous.coerceIn(0, safeMax))
    }

    fun formatCompactSeconds(seconds: Int): String = "${seconds.coerceAtLeast(0)}s"
}
