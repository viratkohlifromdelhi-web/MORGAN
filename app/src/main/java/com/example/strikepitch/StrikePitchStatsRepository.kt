package com.example.strikepitch

import android.util.Log
import com.example.data.FirebaseProvider
import com.example.data.StrikePitchMatchSummary
import com.example.data.StrikePitchProfileStats
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/**
 * Firestore persistence layer for **Strike Pitch** career stats & recent match history
 * stored under `users/{myUid}.strikePitchStats`, following Morgan's existing zero-trust rules.
 */
object StrikePitchStatsRepository {
    private const val TAG = "StrikePitchStatsRepo"
    private const val OP_TIMEOUT_MS = 8_000L
    private const val MAX_RECENT_MATCHES = 10

    suspend fun recordMatch(
        myUid: String,
        matchId: String,
        opponentName: String,
        myScore: Int,
        opponentScore: Int,
        shots: Int,
        saves: Int,
        stadiumLabel: String,
        formatBadge: String,
        isOnline: Boolean
    ): Result<StrikePitchProfileStats> {
        val cleanUid = myUid.trim()
        if (cleanUid.isBlank()) return Result.failure(IllegalArgumentException("Missing user id"))
        val didWin = myScore > opponentScore
        val resultLabel = if (didWin) "WIN" else "LOSS"

        return try {
            val firestore = FirebaseProvider.getFirestore().getOrThrow()
            val userRef = firestore.collection("users").document(cleanUid)
            val nowMs = System.currentTimeMillis()
            val updated = withTimeout(OP_TIMEOUT_MS) {
                firestore.runTransaction { tx ->
                    val snap = tx.get(userRef)
                    val existing = snap.get("strikePitchStats") as? Map<*, *>
                    val lastRecorded = existing?.get("lastRecordedMatchId")?.toString().orEmpty()
                    val curPlayed = (existing?.get("gamesPlayed") as? Number)?.toInt() ?: 0
                    val curWins = (existing?.get("wins") as? Number)?.toInt() ?: 0
                    val curLosses = (existing?.get("losses") as? Number)?.toInt() ?: 0
                    val curGoalsFor = (existing?.get("goalsScored") as? Number)?.toInt() ?: 0
                    val curGoalsAgainst = (existing?.get("goalsConceded") as? Number)?.toInt() ?: 0
                    val curShots = (existing?.get("totalShots") as? Number)?.toInt() ?: 0
                    val curSaves = (existing?.get("totalSaves") as? Number)?.toInt() ?: 0
                    val curStreak = (existing?.get("currentWinStreak") as? Number)?.toInt() ?: 0
                    val curBest = (existing?.get("bestWinStreak") as? Number)?.toInt() ?: 0

                    val rawRecent = (existing?.get("recentMatches") as? List<*>)
                        ?.mapNotNull { it as? Map<*, *> }
                        .orEmpty()
                    val parsedRecent = rawRecent.map { m ->
                        StrikePitchMatchSummary(
                            matchId = m["matchId"]?.toString().orEmpty(),
                            opponentName = m["opponentName"]?.toString().orEmpty(),
                            result = m["result"]?.toString().orEmpty().ifBlank { "LOSS" },
                            myScore = (m["myScore"] as? Number)?.toInt() ?: 0,
                            opponentScore = (m["opponentScore"] as? Number)?.toInt() ?: 0,
                            shots = (m["shots"] as? Number)?.toInt() ?: 0,
                            saves = (m["saves"] as? Number)?.toInt() ?: 0,
                            stadium = m["stadium"]?.toString().orEmpty(),
                            formatBadge = m["formatBadge"]?.toString().orEmpty(),
                            isOnline = m["isOnline"] as? Boolean ?: false,
                            playedAtMs = (m["playedAtMs"] as? Number)?.toLong() ?: 0L
                        )
                    }.take(MAX_RECENT_MATCHES)

                    if (lastRecorded == matchId || parsedRecent.any { it.matchId == matchId }) {
                        return@runTransaction StrikePitchProfileStats(
                            gamesPlayed = curPlayed,
                            wins = curWins,
                            losses = curLosses,
                            goalsScored = curGoalsFor,
                            goalsConceded = curGoalsAgainst,
                            totalShots = curShots,
                            totalSaves = curSaves,
                            currentWinStreak = curStreak,
                            bestWinStreak = curBest,
                            lastRecordedMatchId = lastRecorded,
                            recentMatches = parsedRecent
                        )
                    }

                    val nextPlayed = curPlayed + 1
                    val nextWins = curWins + if (didWin) 1 else 0
                    val nextLosses = curLosses + if (didWin) 0 else 1
                    val nextGoalsFor = curGoalsFor + myScore
                    val nextGoalsAgainst = curGoalsAgainst + opponentScore
                    val nextShots = curShots + shots.coerceAtLeast(0)
                    val nextSaves = curSaves + saves.coerceAtLeast(0)
                    val nextStreak = if (didWin) curStreak + 1 else 0
                    val nextBest = maxOf(curBest, nextStreak)

                    val summary = StrikePitchMatchSummary(
                        matchId = matchId,
                        opponentName = opponentName.ifBlank { if (isOnline) "Opponent" else "Morgan AI" },
                        result = resultLabel,
                        myScore = myScore,
                        opponentScore = opponentScore,
                        shots = shots,
                        saves = saves,
                        stadium = stadiumLabel,
                        formatBadge = formatBadge,
                        isOnline = isOnline,
                        playedAtMs = nowMs
                    )
                    val nextRecent = (listOf(summary) + parsedRecent).take(MAX_RECENT_MATCHES)

                    val statsMap = mapOf(
                        "gamesPlayed" to nextPlayed,
                        "wins" to nextWins,
                        "losses" to nextLosses,
                        "goalsScored" to nextGoalsFor,
                        "goalsConceded" to nextGoalsAgainst,
                        "totalShots" to nextShots,
                        "totalSaves" to nextSaves,
                        "currentWinStreak" to nextStreak,
                        "bestWinStreak" to nextBest,
                        "lastRecordedMatchId" to matchId,
                        "recentMatches" to nextRecent.map { item ->
                            mapOf(
                                "matchId" to item.matchId,
                                "opponentName" to item.opponentName,
                                "result" to item.result,
                                "myScore" to item.myScore,
                                "opponentScore" to item.opponentScore,
                                "shots" to item.shots,
                                "saves" to item.saves,
                                "stadium" to item.stadium,
                                "formatBadge" to item.formatBadge,
                                "isOnline" to item.isOnline,
                                "playedAtMs" to item.playedAtMs
                            )
                        }
                    )
                    tx.set(userRef, mapOf("strikePitchStats" to statsMap), SetOptions.merge())

                    StrikePitchProfileStats(
                        gamesPlayed = nextPlayed,
                        wins = nextWins,
                        losses = nextLosses,
                        goalsScored = nextGoalsFor,
                        goalsConceded = nextGoalsAgainst,
                        totalShots = nextShots,
                        totalSaves = nextSaves,
                        currentWinStreak = nextStreak,
                        bestWinStreak = nextBest,
                        lastRecordedMatchId = matchId,
                        recentMatches = nextRecent
                    )
                }.await()
            }
            val cached = com.example.data.AppPreloader.cachedCurrentUserProfile.value
            if (cached != null && (cached.uid == cleanUid || cached.id == cleanUid)) {
                com.example.data.AppPreloader.updateCachedProfile(cached.copy(strikePitchStats = updated))
            }
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "recordMatch failed: ${e.message}", e)
            Result.failure(e)
        }
    }
}
