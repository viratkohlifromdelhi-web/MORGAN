package com.example.history

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/**
 * Thread-safe, zero-I/O in-memory telemetry buffer capturing match events during active gameplay.
 * Flushed exactly once to Firestore when a match ends via [MatchHistoryRepository.saveMatchOnce].
 */
object MatchTelemetryTracker {
    private class SessionBuffer(
        val sessionKey: String,
        val startedAtMs: Long,
        val seqCounter: AtomicInteger = AtomicInteger(0),
        val events: CopyOnWriteArrayList<MatchReplayEvent> = CopyOnWriteArrayList(),
        @Volatile var saved: Boolean = false,
        @Volatile var ruleset: String = "",
        val cutsMade: ConcurrentHashMap<String, Int> = ConcurrentHashMap(),
        val bountyCuts: ConcurrentHashMap<String, Int> = ConcurrentHashMap(),
        val powersUsed: ConcurrentHashMap<String, Int> = ConcurrentHashMap(),
        val snakesBlocked: ConcurrentHashMap<String, Int> = ConcurrentHashMap(),
        val biggestComebackTiles: ConcurrentHashMap<String, Int> = ConcurrentHashMap()
    )

    data class SessionArenaSnapshot(
        val ruleset: String = "",
        val cutsMade: Map<String, Int> = emptyMap(),
        val bountyCuts: Map<String, Int> = emptyMap(),
        val powersUsed: Map<String, Int> = emptyMap(),
        val snakesBlocked: Map<String, Int> = emptyMap(),
        val biggestComebackTiles: Map<String, Int> = emptyMap()
    )

    private val sessions = ConcurrentHashMap<String, SessionBuffer>()

    /**
     * Tracks the active matchId per roomCode/context so in-game audio recordings
     * can auto-link cleanly to the current match's History document.
     */
    private val activeMatchIdByRoom = ConcurrentHashMap<String, String>()

    @Volatile
    var latestActiveMatchId: String = ""
        private set

    fun startSession(roomId: String, startedAtMs: Long = System.currentTimeMillis()): String {
        val key = roomId.trim().ifBlank { "solo_${startedAtMs}" }
        val existing = sessions[key]
        if (existing != null && !existing.saved && (startedAtMs - existing.startedAtMs) < 3_600_000L) {
            return MatchAnalyzer.buildMatchId(key, existing.startedAtMs)
        }
        val buf = SessionBuffer(sessionKey = key, startedAtMs = startedAtMs)
        sessions[key] = buf
        val matchId = MatchAnalyzer.buildMatchId(key, startedAtMs)
        activeMatchIdByRoom[key] = matchId
        latestActiveMatchId = matchId
        return matchId
    }

    fun setRuleset(roomId: String, ruleset: String) {
        val key = roomId.trim().ifBlank { return }
        val buf = sessions.computeIfAbsent(key) { SessionBuffer(key, System.currentTimeMillis()) }
        buf.ruleset = ruleset
    }

    fun recordPowerUsed(roomId: String, uid: String) {
        val key = roomId.trim().ifBlank { return }
        if (uid.isBlank()) return
        val buf = sessions.computeIfAbsent(key) { SessionBuffer(key, System.currentTimeMillis()) }
        buf.powersUsed.merge(uid, 1, Int::plus)
    }

    fun recordCut(roomId: String, uid: String, isBounty: Boolean = false) {
        val key = roomId.trim().ifBlank { return }
        if (uid.isBlank()) return
        val buf = sessions.computeIfAbsent(key) { SessionBuffer(key, System.currentTimeMillis()) }
        buf.cutsMade.merge(uid, 1, Int::plus)
        if (isBounty) {
            buf.bountyCuts.merge(uid, 1, Int::plus)
        }
    }

    fun recordSnakeBlocked(roomId: String, uid: String) {
        val key = roomId.trim().ifBlank { return }
        if (uid.isBlank()) return
        val buf = sessions.computeIfAbsent(key) { SessionBuffer(key, System.currentTimeMillis()) }
        buf.snakesBlocked.merge(uid, 1, Int::plus)
    }

    fun recordComebackPeak(roomId: String, uid: String, deficitTiles: Int) {
        val key = roomId.trim().ifBlank { return }
        if (uid.isBlank() || deficitTiles <= 0) return
        val buf = sessions.computeIfAbsent(key) { SessionBuffer(key, System.currentTimeMillis()) }
        buf.biggestComebackTiles.merge(uid, deficitTiles) { a, b -> maxOf(a, b) }
    }

    fun snapshotArenaStats(roomId: String): SessionArenaSnapshot {
        val buf = sessions[roomId.trim()] ?: return SessionArenaSnapshot()
        return SessionArenaSnapshot(
            ruleset = buf.ruleset,
            cutsMade = buf.cutsMade.toMap(),
            bountyCuts = buf.bountyCuts.toMap(),
            powersUsed = buf.powersUsed.toMap(),
            snakesBlocked = buf.snakesBlocked.toMap(),
            biggestComebackTiles = buf.biggestComebackTiles.toMap()
        )
    }

    fun getStartedAtMs(roomId: String): Long {
        val key = roomId.trim()
        return sessions[key]?.startedAtMs ?: System.currentTimeMillis()
    }

    fun currentMatchId(roomId: String): String {
        val key = roomId.trim()
        if (key.isNotBlank()) {
            activeMatchIdByRoom[key]?.let { return it }
        }
        return latestActiveMatchId
    }

    fun recordEvent(
        roomId: String,
        actorUid: String,
        actorName: String,
        type: String,
        summary: String,
        isKeyMoment: Boolean = false,
        diceValue: Int = 0,
        fromPos: Int = -1,
        toPos: Int = -1,
        san: String = "",
        uci: String = "",
        fenAfter: String = "",
        materialDiffWhite: Int = 0,
        scoreDelta: Int = 0
    ) {
        val key = roomId.trim().ifBlank { return }
        val buf = sessions.computeIfAbsent(key) { SessionBuffer(key, System.currentTimeMillis()) }
        if (buf.saved || buf.events.size >= 1500) return
        val seq = buf.seqCounter.incrementAndGet()
        val offset = (System.currentTimeMillis() - buf.startedAtMs).coerceAtLeast(0L)
        buf.events.add(
            MatchReplayEvent(
                seq = seq,
                tsOffsetMs = offset,
                actorUid = actorUid,
                actorName = actorName,
                type = type,
                summary = summary.take(180),
                isKeyMoment = isKeyMoment,
                diceValue = diceValue,
                fromPos = fromPos,
                toPos = toPos,
                san = san,
                uci = uci,
                fenAfter = fenAfter,
                materialDiffWhite = materialDiffWhite,
                scoreDelta = scoreDelta
            )
        )
    }

    fun snapshotEvents(roomId: String): List<MatchReplayEvent> =
        sessions[roomId.trim()]?.events?.toList().orEmpty()

    fun consumeAndMarkSaved(roomId: String): Pair<Long, List<MatchReplayEvent>>? {
        val key = roomId.trim()
        val buf = sessions[key] ?: return null
        synchronized(buf) {
            if (buf.saved) return null
            buf.saved = true
            return buf.startedAtMs to buf.events.toList()
        }
    }

    fun clearSession(roomId: String) {
        val key = roomId.trim()
        sessions.remove(key)
        activeMatchIdByRoom.remove(key)
    }
}
