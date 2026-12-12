package com.example.ludo

import android.util.Log
import androidx.compose.runtime.Immutable
import com.example.data.FirebaseProvider
import com.example.data.LudoProfileStats
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

@Immutable
data class LudoRivalryRecord(
    val pairId: String = "",
    val uids: List<String> = emptyList(),
    val winsByUid: Map<String, Int> = emptyMap(),
    val cutsByUid: Map<String, Int> = emptyMap(),
    val totalMatches: Int = 0,
    val lastMatchId: String = "",
    val lastPlayedAt: Long = 0L,
    val chessWinsByUid: Map<String, Int> = emptyMap(),
    val chessDraws: Int = 0,
    val chessTotalMatches: Int = 0,
    val lastChessMatchId: String = ""
)

/**
 * Firestore persistence layer for:
 * 1. Persistent per-user Ludo profile stats & win streaks under `users/{myUid}.ludoStats`
 *    (strictly self-written so zero-trust Firestore user rules are always respected).
 * 2. Head-to-head friend rivalries under `rivalries/{sortedUid1_sortedUid2}`.
 *
 * All writes use idempotent Firestore transactions guarded by `lastRecordedMatchId` / `lastMatchId`
 * so duplicate deliveries or multi-device finishes never double-count.
 */
object LudoStatsRepository {
    private const val TAG = "LudoStatsRepository"
    private const val OP_TIMEOUT_MS = 8_000L

    fun buildPairId(uid1: String, uid2: String): String =
        listOf(uid1.trim(), uid2.trim()).sorted().joinToString("_")

    /**
     * Records a completed multiplayer Ludo match on `users/{myUid}` using an idempotent transaction.
     * Also keeps legacy `ludoMatchesPlayed` and `ludoWins` fields synchronized.
     */
    suspend fun recordOwnProfileStatsAfterMatch(
        myUid: String,
        won: Boolean,
        cutsMade: Int,
        matchSessionId: String
    ): Result<LudoProfileStats> {
        val cleanUid = myUid.trim()
        val cleanMatchId = matchSessionId.trim()
        if (cleanUid.isBlank() || cleanMatchId.isBlank()) {
            return Result.failure(IllegalArgumentException("Missing uid or matchSessionId."))
        }
        return runCatching {
            val firestore = FirebaseProvider.getFirestore().getOrThrow()
            val userRef = firestore.collection("users").document(cleanUid)
            withTimeout(OP_TIMEOUT_MS) {
                firestore.runTransaction { tx ->
                    val snap = tx.get(userRef)
                    val existingMap = snap.get("ludoStats") as? Map<*, *>
                    val lastRecorded = existingMap?.get("lastRecordedMatchId")?.toString().orEmpty()
                    val legacyPlayed = (snap.getLong("ludoMatchesPlayed") ?: 0L).toInt()
                    val legacyWins = (snap.getLong("ludoWins") ?: 0L).toInt()

                    val curPlayed = maxOf((existingMap?.get("gamesPlayed") as? Number)?.toInt() ?: 0, legacyPlayed)
                    val curWon = maxOf((existingMap?.get("gamesWon") as? Number)?.toInt() ?: 0, legacyWins)
                    val curCuts = (existingMap?.get("totalCuts") as? Number)?.toInt() ?: 0
                    val curStreak = (existingMap?.get("currentWinStreak") as? Number)?.toInt() ?: 0
                    val curBestStreak = (existingMap?.get("bestWinStreak") as? Number)?.toInt() ?: 0

                    if (lastRecorded == cleanMatchId) {
                        return@runTransaction LudoProfileStats(
                            gamesPlayed = curPlayed,
                            gamesWon = curWon,
                            totalCuts = curCuts,
                            currentWinStreak = curStreak,
                            bestWinStreak = curBestStreak,
                            lastRecordedMatchId = lastRecorded
                        )
                    }

                    val nextPlayed = curPlayed + 1
                    val nextWon = curWon + if (won) 1 else 0
                    val nextCuts = curCuts + cutsMade.coerceAtLeast(0)
                    val nextStreak = if (won) curStreak + 1 else 0
                    val nextBestStreak = maxOf(curBestStreak, nextStreak)

                    val nextStatsMap = mapOf(
                        "gamesPlayed" to nextPlayed,
                        "gamesWon" to nextWon,
                        "totalCuts" to nextCuts,
                        "currentWinStreak" to nextStreak,
                        "bestWinStreak" to nextBestStreak,
                        "lastRecordedMatchId" to cleanMatchId
                    )
                    tx.set(
                        userRef,
                        mapOf(
                            "ludoStats" to nextStatsMap,
                            "ludoMatchesPlayed" to nextPlayed,
                            "ludoWins" to nextWon,
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    )
                    LudoProfileStats(
                        gamesPlayed = nextPlayed,
                        gamesWon = nextWon,
                        totalCuts = nextCuts,
                        currentWinStreak = nextStreak,
                        bestWinStreak = nextBestStreak,
                        lastRecordedMatchId = cleanMatchId
                    )
                }.await()
            }
        }.onFailure { err ->
            Log.w(TAG, "recordOwnProfileStatsAfterMatch failed: ${err.message}")
        }
    }

    /**
     * Updates the pairwise head-to-head rivalry record at `rivalries/{pairId}` idempotently.
     */
    suspend fun recordHeadToHeadRivalry(
        uidA: String,
        uidB: String,
        winnerUid: String,
        cutsAByB: Int,
        cutsBByA: Int,
        matchSessionId: String
    ): Result<LudoRivalryRecord> {
        val cleanA = uidA.trim()
        val cleanB = uidB.trim()
        val cleanMatchId = matchSessionId.trim()
        if (cleanA.isBlank() || cleanB.isBlank() || cleanA == cleanB || cleanMatchId.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid rivalry participants."))
        }
        val sortedUids = listOf(cleanA, cleanB).sorted()
        val pairId = sortedUids.joinToString("_")
        return runCatching {
            val firestore = FirebaseProvider.getFirestore().getOrThrow()
            val rivalryRef = firestore.collection("rivalries").document(pairId)
            withTimeout(OP_TIMEOUT_MS) {
                firestore.runTransaction { tx ->
                    val snap = tx.get(rivalryRef)
                    val existingWins = parseIntMap(snap.get("winsByUid"))
                    val existingCuts = parseIntMap(snap.get("cutsByUid"))
                    val existingTotal = (snap.getLong("totalMatches") ?: 0L).toInt()
                    val existingLastMatchId = snap.getString("lastMatchId").orEmpty()
                    val existingLastPlayed = snap.getLong("lastPlayedAt") ?: 0L
                    val existingChessWins = parseIntMap(snap.get("chessWinsByUid"))
                    val existingChessDraws = (snap.getLong("chessDraws") ?: 0L).toInt()
                    val existingChessTotal = (snap.getLong("chessTotalMatches") ?: 0L).toInt()
                    val existingLastChessMatchId = snap.getString("lastChessMatchId").orEmpty()

                    if (existingLastMatchId == cleanMatchId) {
                        return@runTransaction LudoRivalryRecord(
                            pairId = pairId,
                            uids = sortedUids,
                            winsByUid = existingWins,
                            cutsByUid = existingCuts,
                            totalMatches = existingTotal,
                            lastMatchId = existingLastMatchId,
                            lastPlayedAt = existingLastPlayed,
                            chessWinsByUid = existingChessWins,
                            chessDraws = existingChessDraws,
                            chessTotalMatches = existingChessTotal,
                            lastChessMatchId = existingLastChessMatchId
                        )
                    }

                    val nextWins = LinkedHashMap<String, Int>().apply {
                        put(sortedUids[0], existingWins[sortedUids[0]] ?: 0)
                        put(sortedUids[1], existingWins[sortedUids[1]] ?: 0)
                        if (winnerUid == cleanA || winnerUid == cleanB) {
                            put(winnerUid, (get(winnerUid) ?: 0) + 1)
                        }
                    }
                    val nextCuts = LinkedHashMap<String, Int>().apply {
                        put(sortedUids[0], existingCuts[sortedUids[0]] ?: 0)
                        put(sortedUids[1], existingCuts[sortedUids[1]] ?: 0)
                        put(cleanA, (get(cleanA) ?: 0) + cutsAByB.coerceAtLeast(0))
                        put(cleanB, (get(cleanB) ?: 0) + cutsBByA.coerceAtLeast(0))
                    }
                    val nextTotal = existingTotal + 1
                    val nowMs = System.currentTimeMillis()

                    tx.set(
                        rivalryRef,
                        mapOf(
                            "uids" to sortedUids,
                            "winsByUid" to nextWins,
                            "cutsByUid" to nextCuts,
                            "totalMatches" to nextTotal,
                            "lastMatchId" to cleanMatchId,
                            "lastPlayedAt" to nowMs
                        ),
                        SetOptions.merge()
                    )

                    LudoRivalryRecord(
                        pairId = pairId,
                        uids = sortedUids,
                        winsByUid = nextWins,
                        cutsByUid = nextCuts,
                        totalMatches = nextTotal,
                        lastMatchId = cleanMatchId,
                        lastPlayedAt = nowMs,
                        chessWinsByUid = existingChessWins,
                        chessDraws = existingChessDraws,
                        chessTotalMatches = existingChessTotal,
                        lastChessMatchId = existingLastChessMatchId
                    )
                }.await()
            }
        }.onSuccess { updated ->
            com.example.data.AppPreloader.updateCachedRivalry(updated)
        }.onFailure { err ->
            Log.w(TAG, "recordHeadToHeadRivalry failed: ${err.message}")
        }
    }

    suspend fun fetchRivalry(uid1: String, uid2: String): LudoRivalryRecord? {
        val clean1 = uid1.trim()
        val clean2 = uid2.trim()
        if (clean1.isBlank() || clean2.isBlank() || clean1 == clean2) return null
        val sortedUids = listOf(clean1, clean2).sorted()
        val pairId = sortedUids.joinToString("_")
        val cached = com.example.data.AppPreloader.cachedRivalries.value[pairId]
        if (!com.example.data.NetworkMonitor.isOnline.value && cached != null) {
            return cached
        }
        return runCatching {
            val firestore = FirebaseProvider.getFirestore().getOrThrow()
            val snap = withTimeout(OP_TIMEOUT_MS) {
                firestore.collection("rivalries").document(pairId).get().await()
            }
            if (!snap.exists()) return@runCatching cached
            LudoRivalryRecord(
                pairId = pairId,
                uids = sortedUids,
                winsByUid = parseIntMap(snap.get("winsByUid")),
                cutsByUid = parseIntMap(snap.get("cutsByUid")),
                totalMatches = (snap.getLong("totalMatches") ?: 0L).toInt(),
                lastMatchId = snap.getString("lastMatchId").orEmpty(),
                lastPlayedAt = snap.getLong("lastPlayedAt") ?: 0L,
                chessWinsByUid = parseIntMap(snap.get("chessWinsByUid")),
                chessDraws = (snap.getLong("chessDraws") ?: 0L).toInt(),
                chessTotalMatches = (snap.getLong("chessTotalMatches") ?: 0L).toInt(),
                lastChessMatchId = snap.getString("lastChessMatchId").orEmpty()
            ).also { com.example.data.AppPreloader.updateCachedRivalry(it) }
        }.onFailure { err ->
            Log.w(TAG, "fetchRivalry skipped: ${err.message}")
        }.getOrNull() ?: cached
    }

    fun formatRivalryBadge(
        record: LudoRivalryRecord?,
        leftUid: String,
        leftHandle: String,
        rightUid: String,
        rightHandle: String
    ): String {
        if (record == null || record.totalMatches <= 0) {
            return "⚔️ First Clash!"
        }
        val leftWins = record.winsByUid[leftUid] ?: 0
        val rightWins = record.winsByUid[rightUid] ?: 0
        val leftCuts = record.cutsByUid[leftUid] ?: 0
        val rightCuts = record.cutsByUid[rightUid] ?: 0
        val leftLabel = leftHandle.ifBlank { "You" }
        val rightLabel = rightHandle.ifBlank { "Rival" }
        return if (leftCuts > 0 || rightCuts > 0) {
            "⚔️ $leftLabel $leftWins – $rightWins $rightLabel · Cuts $leftCuts–$rightCuts"
        } else {
            "⚔️ $leftLabel $leftWins – $rightWins $rightLabel"
        }
    }

    private fun parseIntMap(raw: Any?): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        if (raw is Map<*, *>) {
            raw.forEach { (k, v) ->
                val key = k?.toString()?.takeIf { it.isNotBlank() } ?: return@forEach
                val value = (v as? Number)?.toInt() ?: v?.toString()?.toIntOrNull() ?: return@forEach
                out[key] = value.coerceAtLeast(0)
            }
        }
        return out
    }
}
