package com.example.history

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties

enum class MatchGameType(
    val wire: String,
    val label: String,
    val shortLabel: String
) {
    LUDO("LUDO", "Ludo", "Ludo"),
    SNAKES("SNAKES", "Snakes & Ladders", "Snakes"),
    CHESS("CHESS", "Chess", "Chess"),
    DOTS("DOTS", "Dots & Boxes", "Dots"),
    STRIKE("STRIKE", "Strike Pitch", "Strike"),
    TICTACTOE("TICTACTOE", "Tic Tac Toe", "TTT");

    companion object {
        fun fromWire(raw: String?): MatchGameType =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: LUDO
    }
}

enum class MatchMode(val wire: String, val label: String) {
    ONLINE("ONLINE", "Online"),
    SOLO("SOLO", "Solo");

    companion object {
        fun fromWire(raw: String?): MatchMode =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: ONLINE
    }
}

@Keep
@IgnoreExtraProperties
@Immutable
data class MatchPlayerEntry(
    val uid: String = "",
    val displayName: String = "",
    val username: String = "",
    val photoUrl: String = "",
    val seat: Int = 0,
    val colorHex: String = "#7C5CFF",
    val rank: Int = 1,
    val score: Int = 0,
    val isBot: Boolean = false,
    val isWinner: Boolean = false,
    val stats: Map<String, Long> = emptyMap(),
    val cutsMade: Int = 0,
    val bountyCuts: Int = 0,
    val powersUsed: Int = 0,
    val snakesBlocked: Int = 0,
    val biggestComebackTiles: Int = 0,
    val diceHistogram: DiceHistogramStats = DiceHistogramStats()
) {
    @get:Exclude
    val labelName: String
        get() = displayName.trim().ifBlank { username.trim().removePrefix("@").ifBlank { "Player" } }
}

@Keep
@IgnoreExtraProperties
@Immutable
data class MatchHighlight(
    val id: String = "",
    val label: String = "",
    val value: String = "",
    val summary: String = "",
    val tone: String = "sky" // "gold" | "emerald" | "crimson" | "sky"
)

@Keep
@IgnoreExtraProperties
@Immutable
data class DiceHistogramStats(
    val counts: List<Int> = listOf(0, 0, 0, 0, 0, 0),
    val totalRolls: Int = 0,
    val sixes: Int = 0,
    val doubleSixes: Int = 0,
    val overshoots: Int = 0,
    val luckDeltaPct: Double = 0.0
) {
    @get:Exclude
    val percentages: List<Double>
        get() = if (totalRolls <= 0) {
            listOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        } else {
            counts.map { (it * 100.0) / totalRolls.toDouble() }
        }
}

@Keep
@IgnoreExtraProperties
@Immutable
data class MatchReplayEvent(
    val seq: Int = 0,
    val tsOffsetMs: Long = 0L,
    val actorUid: String = "",
    val actorName: String = "",
    val type: String = "MOVE",
    val summary: String = "",
    val isKeyMoment: Boolean = false,
    val diceValue: Int = 0,
    val fromPos: Int = -1,
    val toPos: Int = -1,
    val san: String = "",
    val uci: String = "",
    val fenAfter: String = "",
    val materialDiffWhite: Int = 0,
    val scoreDelta: Int = 0
)

@Keep
@IgnoreExtraProperties
@Immutable
data class MatchHistoryRecord(
    val matchId: String = "",
    val roomId: String = "",
    val roomCode: String = "",
    val gameType: String = MatchGameType.LUDO.wire,
    val mode: String = MatchMode.ONLINE.wire,
    val startedAtMs: Long = 0L,
    val endedAtMs: Long = 0L,
    val durationMs: Long = 0L,
    val participantUids: List<String> = emptyList(),
    val players: List<MatchPlayerEntry> = emptyList(),
    val winnerUid: String = "",
    val winnerUids: List<String> = emptyList(),
    val winnerName: String = "",
    val resultReason: String = "",
    val isDraw: Boolean = false,
    val isLegacyRecord: Boolean = false,
    val hasDetailedReplay: Boolean = false,
    val replayChunkCount: Int = 0,
    val recordingIds: List<String> = emptyList(),
    val keyInsights: List<String> = emptyList(),
    val highlights: List<MatchHighlight> = emptyList(),
    val metrics: Map<String, Long> = emptyMap(),
    val diceHistogram: DiceHistogramStats = DiceHistogramStats(),
    val materialCurve: List<Int> = emptyList(),
    val scoreDiffCurve: List<Int> = emptyList(),
    val openingName: String = "",
    val movesSan: List<String> = emptyList(),
    val configLabel: String = "",
    val savedByUid: String = "",
    val ruleset: String = "",
    val cutsMade: Map<String, Int> = emptyMap(),
    val bountyCuts: Map<String, Int> = emptyMap(),
    val powersUsed: Map<String, Int> = emptyMap(),
    val snakesBlocked: Map<String, Int> = emptyMap(),
    val biggestComebackTiles: Map<String, Int> = emptyMap(),
    val playerDiceHistograms: Map<String, DiceHistogramStats> = emptyMap()
) {
    @get:Exclude
    val gameEnum: MatchGameType
        get() = MatchGameType.fromWire(gameType)

    @get:Exclude
    val modeEnum: MatchMode
        get() = MatchMode.fromWire(mode)

    @get:Exclude
    val hasRecording: Boolean
        get() = recordingIds.isNotEmpty()

    @get:Exclude
    val formattedDuration: String
        get() {
            val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
            val m = totalSec / 60L
            val s = totalSec % 60L
            return if (m >= 60L) {
                "%d:%02d:%02d".format(m / 60L, m % 60L, s)
            } else {
                "%d:%02d".format(m, s)
            }
        }
}

@Immutable
data class PlayerAggregateStats(
    val totalMatches: Int = 0,
    val wins: Int = 0,
    val losses: Int = 0,
    val draws: Int = 0,
    val winRatePct: Int = 0,
    val totalDurationMs: Long = 0L,
    val favoriteGame: MatchGameType? = null,
    val countsByGame: Map<MatchGameType, Int> = emptyMap()
)

@Immutable
data class MatchAnalysisReport(
    val record: MatchHistoryRecord,
    val events: List<MatchReplayEvent>
)
