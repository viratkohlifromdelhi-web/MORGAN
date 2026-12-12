package com.example.chess

import android.util.Log
import androidx.compose.runtime.Immutable
import com.example.data.FirebaseProvider
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class ChessClockSnapshot(
    val whiteMs: Long,
    val blackMs: Long,
    val isUnlimited: Boolean,
    val activeTurn: ChessSide,
    val isRunning: Boolean,
    val timedOutSide: ChessSide?
)

/**
 * Authoritative server-offset dual-clock engine for Morgan Chess.
 *
 * Observes Firebase RTDB `.info/serverTimeOffset` once (lazily when Chess opens) so both
 * White and Black phones compute elapsed time against the exact same Firebase server clock —
 * eliminating cross-device clock drift and preventing either player's clock from freezing.
 */
object ChessClockEngine {
    private const val TAG = "ChessClockEngine"

    private val attached = AtomicBoolean(false)
    private val _serverTimeOffsetMs = MutableStateFlow(0L)
    val serverTimeOffsetMs: StateFlow<Long> = _serverTimeOffsetMs.asStateFlow()

    /**
     * Ensures `.info/serverTimeOffset` listener is attached. Safe to call repeatedly.
     */
    fun ensureSyncStarted() {
        if (!attached.compareAndSet(false, true)) return
        runCatching {
            val db = FirebaseProvider.getRealtimeDatabase().getOrThrow()
            db.reference.child(".info/serverTimeOffset")
                .addValueEventListener(object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val offset = (snapshot.value as? Number)?.toLong() ?: 0L
                        _serverTimeOffsetMs.value = offset
                    }

                    override fun onCancelled(error: DatabaseError) {
                        Log.w(TAG, "serverTimeOffset listener cancelled: ${error.message}")
                        attached.set(false)
                    }
                })
        }.onFailure { err ->
            Log.w(TAG, "Unable to attach serverTimeOffset listener", err)
            attached.set(false)
        }
    }

    /**
     * Current estimated Firebase server epoch time in milliseconds.
     */
    fun nowServerMs(): Long = System.currentTimeMillis() + _serverTimeOffsetMs.value

    /**
     * Computes live remaining times for BOTH White and Black from the room's authoritative
     * server timestamp (`lastTurnStartedAt` / `turnStartedAt`) and `activeTurn`.
     *
     * Both phones execute this exact same pure function every 100ms, so whichever side is
     * currently to move ticks smoothly on BOTH devices simultaneously.
     */
    fun computeLiveClocks(
        game: ChessGameState,
        timeControl: ChessTimeControl,
        nowServerMs: Long = nowServerMs()
    ): ChessClockSnapshot {
        val unlimited = game.isUnlimited || !timeControl.isTimed
        val activeTurn = game.turnSideEnum
        if (unlimited) {
            return ChessClockSnapshot(
                whiteMs = 0L,
                blackMs = 0L,
                isUnlimited = true,
                activeTurn = activeTurn,
                isRunning = false,
                timedOutSide = null
            )
        }

        val turnStart = game.effectiveTurnStartedAt
        val isPlaying = game.phaseEnum == ChessRoomStatus.PLAYING && turnStart > 0L
        if (!isPlaying) {
            return ChessClockSnapshot(
                whiteMs = game.whiteTimeMs.coerceAtLeast(0L),
                blackMs = game.blackTimeMs.coerceAtLeast(0L),
                isUnlimited = false,
                activeTurn = activeTurn,
                isRunning = false,
                timedOutSide = null
            )
        }

        val elapsed = (nowServerMs - turnStart).coerceAtLeast(0L)
        val liveWhite = if (activeTurn == ChessSide.WHITE) {
            (game.whiteTimeMs - elapsed).coerceAtLeast(0L)
        } else {
            game.whiteTimeMs.coerceAtLeast(0L)
        }
        val liveBlack = if (activeTurn == ChessSide.BLACK) {
            (game.blackTimeMs - elapsed).coerceAtLeast(0L)
        } else {
            game.blackTimeMs.coerceAtLeast(0L)
        }
        val timedOut = when {
            activeTurn == ChessSide.WHITE && liveWhite <= 0L -> ChessSide.WHITE
            activeTurn == ChessSide.BLACK && liveBlack <= 0L -> ChessSide.BLACK
            else -> null
        }
        return ChessClockSnapshot(
            whiteMs = liveWhite,
            blackMs = liveBlack,
            isUnlimited = false,
            activeTurn = activeTurn,
            isRunning = true,
            timedOutSide = timedOut
        )
    }

    /**
     * Formats clock duration with Chess.com readability:
     * - Unlimited -> `∞`
     * - Under 20 seconds -> `0:19.4` (tenths of a second)
     * - 20+ seconds -> `MM:SS` (`10:05`, `19:42`)
     */
    fun formatClock(ms: Long, isUnlimited: Boolean): String {
        if (isUnlimited) return "∞"
        val safe = ms.coerceAtLeast(0L)
        return if (safe < 20_000L) {
            val secs = safe / 1000L
            val tenths = (safe % 1000L) / 100L
            String.format(Locale.US, "0:%02d.%d", secs, tenths)
        } else {
            val totalSecs = (safe + 999L) / 1000L // Ceiling seconds so 10:00.0 displays 10:00 cleanly
            val mins = totalSecs / 60L
            val secs = totalSecs % 60L
            String.format(Locale.US, "%d:%02d", mins, secs)
        }
    }
}
