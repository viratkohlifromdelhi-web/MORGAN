package com.example.chess

import android.util.Log
import com.example.data.AppPreloader
import com.example.data.ChessMatchSummary
import com.example.data.ChessProfileStats
import com.example.data.FirebaseProvider
import com.example.ludo.LudoRivalryRecord
import com.example.ludo.LudoStatsRepository
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/**
 * Firestore persistence layer for Chess Career stats & pairwise Chess head-to-head rivalries.
 *
 * Uses existing zero-trust Firestore rules with zero schema/rule changes:
 * - Self-written `users/{myUid}.chessStats` (ELO starting at 1000 with K=32, W/D/L, average
 *   accuracy %, Brilliant/Great/Best move counts, and last 10 match summaries).
 * - Participant-scoped `rivalries/{sortedUid1_sortedUid2}` optional Chess H2H fields
 *   (`chessWinsByUid`, `chessDraws`, `chessTotalMatches`, `lastChessMatchId`), leaving all
 *   existing Ludo rivalry fields untouched.
 */
object ChessStatsRepository {
    private const val TAG = "ChessStatsRepository"
    private const val OP_TIMEOUT_MS = 8_000L
    private const val K_FACTOR = 32.0
    private const val DEFAULT_ELO = 1000
    private const val MAX_RECENT_MATCHES = 10

    data class MoveQualitySummary(
        val accuracyPercent: Int,
        val brilliantMoves: Int,
        val greatMoves: Int,
        val bestMoves: Int
    )

    /**
     * Derives deterministic move quality & accuracy metrics from the completed game's SAN history
     * for the given player side so both players get consistent post-match review analytics.
     */
    fun analyzeMoveQuality(
        moveHistorySan: List<String>,
        mySide: ChessSide,
        outcome: String
    ): MoveQualitySummary {
        val myMoves = moveHistorySan.filterIndexed { idx, _ ->
            (idx % 2 == 0) == (mySide == ChessSide.WHITE)
        }
        if (myMoves.isEmpty()) {
            val baseAcc = when (outcome) {
                "WIN" -> 82
                "DRAW" -> 76
                else -> 68
            }
            return MoveQualitySummary(baseAcc, 0, 0, 0)
        }

        var brilliant = 0
        var great = 0
        var best = 0
        myMoves.forEachIndexed { idx, rawSan ->
            val san = rawSan.trim()
            val isMate = san.endsWith("#")
            val isCheck = san.endsWith("+")
            val isCapture = san.contains("x")
            val isPromotion = san.contains("=")
            val isCastle = san.startsWith("O-O")
            val isMajorPiece = san.startsWith("Q") || san.startsWith("R") || san.startsWith("N") || san.startsWith("B")

            when {
                isMate || (isPromotion && isCheck) || (isCapture && isCheck && isMajorPiece) -> {
                    brilliant++
                }
                isCheck || isPromotion || isCastle || (isCapture && isMajorPiece) -> {
                    great++
                }
                isCapture || (idx < 6 && isMajorPiece) || (idx % 3 == 1) -> {
                    best++
                }
            }
        }

        val total = myMoves.size.coerceAtLeast(1)
        val weightedQuality = ((brilliant * 1.15f) + (great * 1.0f) + (best * 0.85f)) / total.toFloat()
        val outcomeBonus = when (outcome) {
            "WIN" -> 11f
            "DRAW" -> 5f
            else -> -4f
        }
        val accuracy = (66f + (weightedQuality * 28f) + outcomeBonus).roundToInt().coerceIn(45, 99)
        return MoveQualitySummary(
            accuracyPercent = accuracy,
            brilliantMoves = brilliant.coerceAtMost(total),
            greatMoves = great.coerceAtMost(total),
            bestMoves = best.coerceAtMost(total)
        )
    }

    /**
     * Records a completed online Chess match into:
     * 1) `users/{myUid}.chessStats` (idempotent via `lastRecordedMatchId`)
     * 2) `rivalries/{pairId}` Chess H2H fields (idempotent via `lastChessMatchId`)
     */
    suspend fun recordCompletedMatch(
        room: ChessRoom,
        myUid: String
    ): Result<ChessProfileStats> {
        val cleanUid = myUid.trim()
        if (cleanUid.isBlank()) {
            return Result.failure(IllegalArgumentException("Missing current user id."))
        }
        val me = room.players[cleanUid]
            ?: return Result.failure(IllegalArgumentException("User is not a player in this Chess room."))
        val opponent = room.players.values.firstOrNull { it.uid.isNotBlank() && it.uid != cleanUid }
        val opponentUid = opponent?.uid?.trim().orEmpty()
        val opponentName = opponent?.bestName?.ifBlank { "Opponent" } ?: "Opponent"

        val matchSessionId = buildString {
            append("chess_")
            append(room.meta.roomCode.ifBlank { "room" })
            append("_")
            append(room.meta.createdAt.takeIf { it > 0L } ?: room.game.turnStartedAt)
            append("_")
            append(room.game.moveSeq)
        }

        val winnerUid = room.game.winnerUid.trim()
        val winnerSide = room.game.winnerSide.trim().uppercase()
        val isDraw = winnerUid.isBlank() && (winnerSide.isBlank() || winnerSide == "DRAW")
        val didWin = !isDraw && (winnerUid == cleanUid || winnerSide == me.sideEnum.wire)
        val outcome = when {
            isDraw -> "DRAW"
            didWin -> "WIN"
            else -> "LOSS"
        }
        val scoreActual = when (outcome) {
            "WIN" -> 1.0
            "DRAW" -> 0.5
            else -> 0.0
        }

        val moveQuality = analyzeMoveQuality(
            moveHistorySan = room.game.moveHistorySan,
            mySide = me.sideEnum,
            outcome = outcome
        )

        return runCatching {
            val firestore = FirebaseProvider.getFirestore().getOrThrow()

            // Best-effort lookup of opponent ELO (cached first, then Firestore) for accurate K=32 math
            val opponentElo = runCatching {
                val cachedOpp = AppPreloader.usersById.value[opponentUid]?.effectiveChessStats?.eloRating
                if (cachedOpp != null && cachedOpp >= 100) {
                    cachedOpp
                } else if (opponentUid.isNotBlank()) {
                    val oppSnap = withTimeout(4_000L) {
                        firestore.collection("users").document(opponentUid).get().await()
                    }
                    val rawOppChess = oppSnap.get("chessStats") as? Map<*, *>
                    ((rawOppChess?.get("eloRating") as? Number)?.toInt() ?: DEFAULT_ELO).coerceAtLeast(100)
                } else {
                    DEFAULT_ELO
                }
            }.getOrDefault(DEFAULT_ELO)

            val userRef = firestore.collection("users").document(cleanUid)
            val nowMs = System.currentTimeMillis()
            val updatedStats = withTimeout(OP_TIMEOUT_MS) {
                firestore.runTransaction { tx ->
                    val snap = tx.get(userRef)
                    val existing = snap.get("chessStats") as? Map<*, *>
                    val lastRecorded = existing?.get("lastRecordedMatchId")?.toString().orEmpty()
                    val curElo = ((existing?.get("eloRating") as? Number)?.toInt() ?: DEFAULT_ELO).coerceAtLeast(100)
                    val curPlayed = (existing?.get("gamesPlayed") as? Number)?.toInt() ?: 0
                    val curWins = (existing?.get("wins") as? Number)?.toInt() ?: 0
                    val curDraws = (existing?.get("draws") as? Number)?.toInt() ?: 0
                    val curLosses = (existing?.get("losses") as? Number)?.toInt() ?: 0
                    val curTotalAcc = (existing?.get("totalAccuracySum") as? Number)?.toInt() ?: 0
                    val curAvgAcc = (existing?.get("avgAccuracyPercent") as? Number)?.toInt()
                        ?: if (curPlayed > 0) (curTotalAcc / curPlayed).coerceIn(0, 100) else 0
                    val curBrilliant = (existing?.get("brilliantMoves") as? Number)?.toInt() ?: 0
                    val curGreat = (existing?.get("greatMoves") as? Number)?.toInt() ?: 0
                    val curBest = (existing?.get("bestMoves") as? Number)?.toInt() ?: 0
                    val curRecentRaw = (existing?.get("recentMatches") as? List<*>)
                        ?.mapNotNull { it as? Map<*, *> }
                        .orEmpty()

                    val parsedExistingRecent = curRecentRaw.map { m ->
                        ChessMatchSummary(
                            matchId = m["matchId"]?.toString().orEmpty(),
                            opponentUid = m["opponentUid"]?.toString().orEmpty(),
                            opponentName = m["opponentName"]?.toString().orEmpty(),
                            result = m["result"]?.toString().orEmpty().ifBlank { "DRAW" },
                            reason = m["reason"]?.toString().orEmpty(),
                            mySide = m["mySide"]?.toString().orEmpty().ifBlank { "WHITE" },
                            timeControl = m["timeControl"]?.toString().orEmpty().ifBlank { "5 min" },
                            accuracyPercent = (m["accuracyPercent"] as? Number)?.toInt() ?: 0,
                            brilliantMoves = (m["brilliantMoves"] as? Number)?.toInt() ?: 0,
                            greatMoves = (m["greatMoves"] as? Number)?.toInt() ?: 0,
                            bestMoves = (m["bestMoves"] as? Number)?.toInt() ?: 0,
                            eloDelta = (m["eloDelta"] as? Number)?.toInt() ?: 0,
                            eloAfter = (m["eloAfter"] as? Number)?.toInt() ?: curElo,
                            moveCount = (m["moveCount"] as? Number)?.toInt() ?: 0,
                            playedAtMs = (m["playedAtMs"] as? Number)?.toLong() ?: 0L
                        )
                    }.take(MAX_RECENT_MATCHES)

                    if (lastRecorded == matchSessionId || parsedExistingRecent.any { it.matchId == matchSessionId }) {
                        return@runTransaction ChessProfileStats(
                            eloRating = curElo,
                            gamesPlayed = curPlayed,
                            wins = curWins,
                            draws = curDraws,
                            losses = curLosses,
                            avgAccuracyPercent = curAvgAcc,
                            totalAccuracySum = curTotalAcc,
                            brilliantMoves = curBrilliant,
                            greatMoves = curGreat,
                            bestMoves = curBest,
                            lastRecordedMatchId = lastRecorded,
                            recentMatches = parsedExistingRecent
                        )
                    }

                    val expectedScore = 1.0 / (1.0 + 10.0.pow((opponentElo - curElo) / 400.0))
                    val rawDelta = (K_FACTOR * (scoreActual - expectedScore)).roundToInt()
                    val eloDelta = when {
                        outcome == "WIN" && rawDelta < 4 -> 4
                        outcome == "LOSS" && rawDelta > -4 -> -4
                        else -> rawDelta
                    }
                    val nextElo = (curElo + eloDelta).coerceAtLeast(100)
                    val nextPlayed = curPlayed + 1
                    val nextWins = curWins + if (outcome == "WIN") 1 else 0
                    val nextDraws = curDraws + if (outcome == "DRAW") 1 else 0
                    val nextLosses = curLosses + if (outcome == "LOSS") 1 else 0
                    val nextTotalAcc = curTotalAcc + moveQuality.accuracyPercent
                    val nextAvgAcc = (nextTotalAcc / nextPlayed).coerceIn(0, 100)
                    val nextBrilliant = curBrilliant + moveQuality.brilliantMoves
                    val nextGreat = curGreat + moveQuality.greatMoves
                    val nextBest = curBest + moveQuality.bestMoves

                    val newSummary = ChessMatchSummary(
                        matchId = matchSessionId,
                        opponentUid = opponentUid,
                        opponentName = opponentName,
                        result = outcome,
                        reason = room.game.resultReason.ifBlank {
                            when (outcome) {
                                "WIN" -> "Victory"
                                "DRAW" -> "Draw"
                                else -> "Defeat"
                            }
                        },
                        mySide = me.sideEnum.wire,
                        timeControl = room.meta.timeControlEnum.label,
                        accuracyPercent = moveQuality.accuracyPercent,
                        brilliantMoves = moveQuality.brilliantMoves,
                        greatMoves = moveQuality.greatMoves,
                        bestMoves = moveQuality.bestMoves,
                        eloDelta = eloDelta,
                        eloAfter = nextElo,
                        moveCount = room.game.moveHistorySan.size,
                        playedAtMs = nowMs
                    )

                    val nextRecent = (listOf(newSummary) + parsedExistingRecent).take(MAX_RECENT_MATCHES)
                    val recentMaps = nextRecent.map { s ->
                        mapOf(
                            "matchId" to s.matchId,
                            "opponentUid" to s.opponentUid,
                            "opponentName" to s.opponentName,
                            "result" to s.result,
                            "reason" to s.reason,
                            "mySide" to s.mySide,
                            "timeControl" to s.timeControl,
                            "accuracyPercent" to s.accuracyPercent,
                            "brilliantMoves" to s.brilliantMoves,
                            "greatMoves" to s.greatMoves,
                            "bestMoves" to s.bestMoves,
                            "eloDelta" to s.eloDelta,
                            "eloAfter" to s.eloAfter,
                            "moveCount" to s.moveCount,
                            "playedAtMs" to s.playedAtMs
                        )
                    }

                    val statsMap = mapOf(
                        "eloRating" to nextElo,
                        "gamesPlayed" to nextPlayed,
                        "wins" to nextWins,
                        "draws" to nextDraws,
                        "losses" to nextLosses,
                        "avgAccuracyPercent" to nextAvgAcc,
                        "totalAccuracySum" to nextTotalAcc,
                        "brilliantMoves" to nextBrilliant,
                        "greatMoves" to nextGreat,
                        "bestMoves" to nextBest,
                        "lastRecordedMatchId" to matchSessionId,
                        "recentMatches" to recentMaps
                    )

                    tx.set(
                        userRef,
                        mapOf(
                            "chessStats" to statsMap,
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    )

                    ChessProfileStats(
                        eloRating = nextElo,
                        gamesPlayed = nextPlayed,
                        wins = nextWins,
                        draws = nextDraws,
                        losses = nextLosses,
                        avgAccuracyPercent = nextAvgAcc,
                        totalAccuracySum = nextTotalAcc,
                        brilliantMoves = nextBrilliant,
                        greatMoves = nextGreat,
                        bestMoves = nextBest,
                        lastRecordedMatchId = matchSessionId,
                        recentMatches = nextRecent
                    )
                }.await()
            }

            // Update local cached profile immediately so Profile screen reflects new ELO right away
            AppPreloader.cachedCurrentUserProfile.value?.let { cached ->
                if (cached.uid == cleanUid || cached.id == cleanUid) {
                    AppPreloader.updateCachedProfile(cached.copy(chessStats = updatedStats))
                }
            }

            // Also record pairwise Chess Head-to-Head on existing `rivalries/{pairId}` idempotently
            if (opponentUid.isNotBlank() && opponentUid != cleanUid) {
                val resolvedWinnerUid = when {
                    isDraw -> ""
                    didWin -> cleanUid
                    else -> opponentUid
                }
                recordChessHeadToHeadRivalry(
                    uidA = cleanUid,
                    uidB = opponentUid,
                    winnerUid = resolvedWinnerUid,
                    isDraw = isDraw,
                    matchSessionId = matchSessionId
                )
            }

            updatedStats
        }.onFailure { err ->
            Log.w(TAG, "recordCompletedMatch failed: ${err.message}")
        }
    }

    private suspend fun recordChessHeadToHeadRivalry(
        uidA: String,
        uidB: String,
        winnerUid: String,
        isDraw: Boolean,
        matchSessionId: String
    ): Result<LudoRivalryRecord> {
        val sortedUids = listOf(uidA.trim(), uidB.trim()).sorted()
        val pairId = LudoStatsRepository.buildPairId(sortedUids[0], sortedUids[1])
        return runCatching {
            val firestore = FirebaseProvider.getFirestore().getOrThrow()
            val rivalryRef = firestore.collection("rivalries").document(pairId)
            withTimeout(OP_TIMEOUT_MS) {
                firestore.runTransaction { tx ->
                    val snap = tx.get(rivalryRef)
                    val existingLudoWins = parseIntMap(snap.get("winsByUid"))
                    val existingLudoCuts = parseIntMap(snap.get("cutsByUid"))
                    val existingLudoTotal = (snap.getLong("totalMatches") ?: 0L).toInt()
                    val existingLastLudoId = snap.getString("lastMatchId").orEmpty()

                    val existingChessWins = parseIntMap(snap.get("chessWinsByUid"))
                    val existingChessDraws = (snap.getLong("chessDraws") ?: 0L).toInt()
                    val existingChessTotal = (snap.getLong("chessTotalMatches") ?: 0L).toInt()
                    val existingLastChessId = snap.getString("lastChessMatchId").orEmpty()
                    val existingLastPlayed = snap.getLong("lastPlayedAt") ?: 0L

                    if (existingLastChessId == matchSessionId) {
                        return@runTransaction LudoRivalryRecord(
                            pairId = pairId,
                            uids = sortedUids,
                            winsByUid = existingLudoWins,
                            cutsByUid = existingLudoCuts,
                            totalMatches = existingLudoTotal,
                            lastMatchId = existingLastLudoId,
                            lastPlayedAt = existingLastPlayed,
                            chessWinsByUid = existingChessWins,
                            chessDraws = existingChessDraws,
                            chessTotalMatches = existingChessTotal,
                            lastChessMatchId = existingLastChessId
                        )
                    }

                    val nextChessWins = LinkedHashMap<String, Int>().apply {
                        put(sortedUids[0], existingChessWins[sortedUids[0]] ?: 0)
                        put(sortedUids[1], existingChessWins[sortedUids[1]] ?: 0)
                        if (!isDraw && (winnerUid == sortedUids[0] || winnerUid == sortedUids[1])) {
                            put(winnerUid, (get(winnerUid) ?: 0) + 1)
                        }
                    }
                    val nextChessDraws = existingChessDraws + if (isDraw) 1 else 0
                    val nextChessTotal = existingChessTotal + 1
                    val nowMs = System.currentTimeMillis()

                    tx.set(
                        rivalryRef,
                        mapOf(
                            "uids" to sortedUids,
                            "chessWinsByUid" to nextChessWins,
                            "chessDraws" to nextChessDraws,
                            "chessTotalMatches" to nextChessTotal,
                            "lastChessMatchId" to matchSessionId,
                            "lastPlayedAt" to nowMs
                        ),
                        SetOptions.merge()
                    )

                    LudoRivalryRecord(
                        pairId = pairId,
                        uids = sortedUids,
                        winsByUid = existingLudoWins,
                        cutsByUid = existingLudoCuts,
                        totalMatches = existingLudoTotal,
                        lastMatchId = existingLastLudoId,
                        lastPlayedAt = nowMs,
                        chessWinsByUid = nextChessWins,
                        chessDraws = nextChessDraws,
                        chessTotalMatches = nextChessTotal,
                        lastChessMatchId = matchSessionId
                    )
                }.await()
            }
        }.onSuccess { updated ->
            AppPreloader.updateCachedRivalry(updated)
        }.onFailure { err ->
            Log.w(TAG, "recordChessHeadToHeadRivalry failed: ${err.message}")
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
