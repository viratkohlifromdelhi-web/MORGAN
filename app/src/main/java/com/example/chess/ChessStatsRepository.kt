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
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/**
 * Firestore persistence layer for Chess Career stats & pairwise Chess head-to-head rivalries.
 *
 * Powered by:
 * - **Mark Glickman's Glicko-2** rating engine (`ChessRatingEngine`) with Rating Deviation (`RD`)
 *   and volatility (`σ`) tracking.
 * - **Real position-by-position Game Analyzer** (`ChessGameAnalyzer`) using Ronald Friederich's
 *   PeSTO tapered alpha-beta evaluator + Lichess open-source `WinPercent` / `AccuracyPercent`
 *   formulas + ECO opening book + optional Lichess Cloud Stockfish enrichment.
 */
object ChessStatsRepository {
    private const val TAG = "ChessStatsRepository"
    private const val OP_TIMEOUT_MS = 8_000L
    private const val DEFAULT_ELO = 1000
    private const val DEFAULT_RD = 350.0
    private const val DEFAULT_VOLATILITY = 0.06
    private const val MAX_RECENT_MATCHES = 10
    private const val MAX_SAVED_MOVES = 140

    data class MoveQualitySummary(
        val accuracyPercent: Int,
        val opponentAccuracyPercent: Int = 0,
        val brilliantMoves: Int,
        val greatMoves: Int,
        val bestMoves: Int,
        val goodMoves: Int = 0,
        val inaccuracies: Int = 0,
        val mistakes: Int = 0,
        val misses: Int = 0,
        val blunders: Int = 0,
        val avgCentipawnLoss: Int = 0,
        val openingEco: String = "",
        val openingName: String = "",
        val analysisSource: String = ChessEvaluator.SOURCE_LOCAL,
        val evalCurveWhiteWinPct: List<Int> = emptyList()
    )

    /**
     * Real position-evaluating move quality analyzer replacing the legacy SAN regex heuristic.
     * Runs synchronously on the calling background coroutine using `ChessGameAnalyzer` (fast
     * local PeSTO alpha-beta + Lichess Win%/Accuracy% math; optional Stockfish cloud enrichment).
     */
    suspend fun analyzeMoveQuality(
        moveHistorySan: List<String>,
        mySide: ChessSide,
        useCloud: Boolean = true
    ): MoveQualitySummary {
        val report = ChessGameAnalyzer.analyzeGame(
            moveHistorySan = moveHistorySan,
            useCloud = useCloud,
            localDepth = 2,
            localTimeMs = 60L,
            maxPlies = MAX_SAVED_MOVES
        )
        val mine = report.statsForSide(mySide)
        val opp = report.statsForSide(mySide.opposite)
        return MoveQualitySummary(
            accuracyPercent = mine.accuracyPercent,
            opponentAccuracyPercent = opp.accuracyPercent,
            brilliantMoves = mine.brilliantMoves,
            greatMoves = mine.greatMoves,
            bestMoves = mine.bestMoves,
            goodMoves = mine.goodMoves + mine.excellentMoves,
            inaccuracies = mine.inaccuracies,
            mistakes = mine.mistakes,
            misses = mine.misses,
            blunders = mine.blunders,
            avgCentipawnLoss = mine.avgCentipawnLoss,
            openingEco = report.opening?.eco.orEmpty(),
            openingName = report.opening?.name.orEmpty(),
            analysisSource = report.analysisSource,
            evalCurveWhiteWinPct = report.evalCurveWhiteWinPct
        )
    }

    /**
     * Records a completed online Chess match into:
     * 1) `users/{myUid}.chessStats` (idempotent via `lastRecordedMatchId`) using Glicko-2 + real engine review.
     * 2) `rivalries/{pairId}` Chess H2H fields (idempotent via `lastChessMatchId`).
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

        // Run real board-position analysis (PeSTO alpha-beta + Lichess Cloud Stockfish enrichment)
        val moveQuality = runCatching {
            analyzeMoveQuality(
                moveHistorySan = room.game.moveHistorySan,
                mySide = me.sideEnum,
                useCloud = true
            )
        }.getOrElse {
            MoveQualitySummary(
                accuracyPercent = 0,
                brilliantMoves = 0,
                greatMoves = 0,
                bestMoves = 0,
                analysisSource = ChessEvaluator.SOURCE_LOCAL
            )
        }

        return runCatching {
            val firestore = FirebaseProvider.getFirestore().getOrThrow()

            // Best-effort lookup of opponent rating & Glicko-2 RD (cached first, then Firestore)
            val (opponentElo, opponentRd) = runCatching {
                val cachedOpp = AppPreloader.usersById.value[opponentUid]?.effectiveChessStats
                if (cachedOpp != null && cachedOpp.eloRating >= 100) {
                    cachedOpp.eloRating to cachedOpp.ratingDeviation.coerceIn(30.0, 350.0)
                } else if (opponentUid.isNotBlank()) {
                    val oppSnap = withTimeout(4_000L) {
                        firestore.collection("users").document(opponentUid).get().await()
                    }
                    val rawOppChess = oppSnap.get("chessStats") as? Map<*, *>
                    val oppElo = ((rawOppChess?.get("eloRating") as? Number)?.toInt() ?: DEFAULT_ELO).coerceAtLeast(100)
                    val oppRd = ((rawOppChess?.get("ratingDeviation") as? Number)?.toDouble() ?: DEFAULT_RD).coerceIn(30.0, 350.0)
                    oppElo to oppRd
                } else {
                    DEFAULT_ELO to DEFAULT_RD
                }
            }.getOrDefault(DEFAULT_ELO to DEFAULT_RD)

            val savedMovesSan = room.game.moveHistorySan.take(MAX_SAVED_MOVES)
            val userRef = firestore.collection("users").document(cleanUid)
            val nowMs = System.currentTimeMillis()
            val updatedStats = withTimeout(OP_TIMEOUT_MS) {
                firestore.runTransaction { tx ->
                    val snap = tx.get(userRef)
                    val existing = snap.get("chessStats") as? Map<*, *>
                    val lastRecorded = existing?.get("lastRecordedMatchId")?.toString().orEmpty()
                    val curElo = ((existing?.get("eloRating") as? Number)?.toInt() ?: DEFAULT_ELO).coerceAtLeast(100)
                    val curRd = ((existing?.get("ratingDeviation") as? Number)?.toDouble() ?: DEFAULT_RD).coerceIn(30.0, 350.0)
                    val curVol = ((existing?.get("ratingVolatility") as? Number)?.toDouble() ?: DEFAULT_VOLATILITY).coerceIn(0.01, 0.15)
                    val curPeak = ((existing?.get("peakElo") as? Number)?.toInt() ?: curElo).coerceAtLeast(curElo)
                    val curPlayed = (existing?.get("gamesPlayed") as? Number)?.toInt() ?: 0
                    val curWins = (existing?.get("wins") as? Number)?.toInt() ?: 0
                    val curDraws = (existing?.get("draws") as? Number)?.toInt() ?: 0
                    val curLosses = (existing?.get("losses") as? Number)?.toInt() ?: 0
                    val curTotalAcc = (existing?.get("totalAccuracySum") as? Number)?.toInt() ?: 0
                    val curAvgAcc = (existing?.get("avgAccuracyPercent") as? Number)?.toInt()
                        ?: if (curPlayed > 0) (curTotalAcc / curPlayed).coerceIn(0, 100) else 0
                    val curAcpl = (existing?.get("avgCentipawnLoss") as? Number)?.toInt() ?: 0
                    val curBrilliant = (existing?.get("brilliantMoves") as? Number)?.toInt() ?: 0
                    val curGreat = (existing?.get("greatMoves") as? Number)?.toInt() ?: 0
                    val curBest = (existing?.get("bestMoves") as? Number)?.toInt() ?: 0
                    val curInacc = (existing?.get("inaccuracies") as? Number)?.toInt() ?: 0
                    val curMistakes = (existing?.get("mistakes") as? Number)?.toInt() ?: 0
                    val curMisses = (existing?.get("misses") as? Number)?.toInt() ?: 0
                    val curBlunders = (existing?.get("blunders") as? Number)?.toInt() ?: 0
                    val curRecentRaw = (existing?.get("recentMatches") as? List<*>)
                        ?.mapNotNull { it as? Map<*, *> }
                        .orEmpty()

                    val parsedExistingRecent = curRecentRaw.map { m ->
                        parseMatchSummary(m, curElo)
                    }.take(MAX_RECENT_MATCHES)

                    if (lastRecorded == matchSessionId || parsedExistingRecent.any { it.matchId == matchSessionId }) {
                        return@runTransaction ChessProfileStats(
                            eloRating = curElo,
                            ratingDeviation = curRd,
                            ratingVolatility = curVol,
                            peakElo = curPeak,
                            gamesPlayed = curPlayed,
                            wins = curWins,
                            draws = curDraws,
                            losses = curLosses,
                            avgAccuracyPercent = curAvgAcc,
                            totalAccuracySum = curTotalAcc,
                            avgCentipawnLoss = curAcpl,
                            brilliantMoves = curBrilliant,
                            greatMoves = curGreat,
                            bestMoves = curBest,
                            inaccuracies = curInacc,
                            mistakes = curMistakes,
                            misses = curMisses,
                            blunders = curBlunders,
                            lastRecordedMatchId = lastRecorded,
                            recentMatches = parsedExistingRecent
                        )
                    }

                    // Mark Glickman's Glicko-2 update (replaces fixed K=32 + artificial ±4 clamp)
                    val glicko = ChessRatingEngine.updateRating(
                        playerRating = curElo.toDouble(),
                        playerRd = curRd,
                        playerVolatility = curVol,
                        opponentRating = opponentElo.toDouble(),
                        opponentRd = opponentRd,
                        score = scoreActual
                    )
                    val nextElo = glicko.newRating
                    val eloDelta = glicko.ratingDelta
                    val nextPeak = maxOf(curPeak, nextElo)
                    val nextPlayed = curPlayed + 1
                    val nextWins = curWins + if (outcome == "WIN") 1 else 0
                    val nextDraws = curDraws + if (outcome == "DRAW") 1 else 0
                    val nextLosses = curLosses + if (outcome == "LOSS") 1 else 0
                    val nextTotalAcc = curTotalAcc + moveQuality.accuracyPercent
                    val nextAvgAcc = (nextTotalAcc / nextPlayed).coerceIn(0, 100)
                    val nextAvgAcpl = if (curPlayed <= 0) {
                        moveQuality.avgCentipawnLoss
                    } else {
                        ((curAcpl * curPlayed) + moveQuality.avgCentipawnLoss) / nextPlayed
                    }
                    val nextBrilliant = curBrilliant + moveQuality.brilliantMoves
                    val nextGreat = curGreat + moveQuality.greatMoves
                    val nextBest = curBest + moveQuality.bestMoves
                    val nextInacc = curInacc + moveQuality.inaccuracies
                    val nextMistakes = curMistakes + moveQuality.mistakes
                    val nextMisses = curMisses + moveQuality.misses
                    val nextBlunders = curBlunders + moveQuality.blunders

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
                        opponentAccuracyPercent = moveQuality.opponentAccuracyPercent,
                        brilliantMoves = moveQuality.brilliantMoves,
                        greatMoves = moveQuality.greatMoves,
                        bestMoves = moveQuality.bestMoves,
                        goodMoves = moveQuality.goodMoves,
                        inaccuracies = moveQuality.inaccuracies,
                        mistakes = moveQuality.mistakes,
                        misses = moveQuality.misses,
                        blunders = moveQuality.blunders,
                        avgCentipawnLoss = moveQuality.avgCentipawnLoss,
                        openingEco = moveQuality.openingEco,
                        openingName = moveQuality.openingName,
                        analysisSource = moveQuality.analysisSource,
                        ratingDeviationAfter = glicko.newRd,
                        eloDelta = eloDelta,
                        eloAfter = nextElo,
                        moveCount = room.game.moveHistorySan.size,
                        movesSan = savedMovesSan,
                        evalCurveWhiteWinPct = moveQuality.evalCurveWhiteWinPct.take(MAX_SAVED_MOVES + 1),
                        playedAtMs = nowMs
                    )

                    val nextRecent = (listOf(newSummary) + parsedExistingRecent).take(MAX_RECENT_MATCHES)
                    val recentMaps = nextRecent.map { s -> matchSummaryToMap(s) }

                    val statsMap = mapOf(
                        "eloRating" to nextElo,
                        "ratingDeviation" to glicko.newRd,
                        "ratingVolatility" to glicko.newVolatility,
                        "peakElo" to nextPeak,
                        "gamesPlayed" to nextPlayed,
                        "wins" to nextWins,
                        "draws" to nextDraws,
                        "losses" to nextLosses,
                        "avgAccuracyPercent" to nextAvgAcc,
                        "totalAccuracySum" to nextTotalAcc,
                        "avgCentipawnLoss" to nextAvgAcpl,
                        "brilliantMoves" to nextBrilliant,
                        "greatMoves" to nextGreat,
                        "bestMoves" to nextBest,
                        "inaccuracies" to nextInacc,
                        "mistakes" to nextMistakes,
                        "misses" to nextMisses,
                        "blunders" to nextBlunders,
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
                        ratingDeviation = glicko.newRd,
                        ratingVolatility = glicko.newVolatility,
                        peakElo = nextPeak,
                        gamesPlayed = nextPlayed,
                        wins = nextWins,
                        draws = nextDraws,
                        losses = nextLosses,
                        avgAccuracyPercent = nextAvgAcc,
                        totalAccuracySum = nextTotalAcc,
                        avgCentipawnLoss = nextAvgAcpl,
                        brilliantMoves = nextBrilliant,
                        greatMoves = nextGreat,
                        bestMoves = nextBest,
                        inaccuracies = nextInacc,
                        mistakes = nextMistakes,
                        misses = nextMisses,
                        blunders = nextBlunders,
                        lastRecordedMatchId = matchSessionId,
                        recentMatches = nextRecent
                    )
                }.await()
            }

            // Update local cached profile immediately so Profile screen reflects new rating right away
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

    private fun parseMatchSummary(m: Map<*, *>, fallbackElo: Int): ChessMatchSummary =
        ChessMatchSummary(
            matchId = m["matchId"]?.toString().orEmpty(),
            opponentUid = m["opponentUid"]?.toString().orEmpty(),
            opponentName = m["opponentName"]?.toString().orEmpty(),
            result = m["result"]?.toString().orEmpty().ifBlank { "DRAW" },
            reason = m["reason"]?.toString().orEmpty(),
            mySide = m["mySide"]?.toString().orEmpty().ifBlank { "WHITE" },
            timeControl = m["timeControl"]?.toString().orEmpty().ifBlank { "5 min" },
            accuracyPercent = (m["accuracyPercent"] as? Number)?.toInt() ?: 0,
            opponentAccuracyPercent = (m["opponentAccuracyPercent"] as? Number)?.toInt() ?: 0,
            brilliantMoves = (m["brilliantMoves"] as? Number)?.toInt() ?: 0,
            greatMoves = (m["greatMoves"] as? Number)?.toInt() ?: 0,
            bestMoves = (m["bestMoves"] as? Number)?.toInt() ?: 0,
            goodMoves = (m["goodMoves"] as? Number)?.toInt() ?: 0,
            inaccuracies = (m["inaccuracies"] as? Number)?.toInt() ?: 0,
            mistakes = (m["mistakes"] as? Number)?.toInt() ?: 0,
            misses = (m["misses"] as? Number)?.toInt() ?: 0,
            blunders = (m["blunders"] as? Number)?.toInt() ?: 0,
            avgCentipawnLoss = (m["avgCentipawnLoss"] as? Number)?.toInt() ?: 0,
            openingEco = m["openingEco"]?.toString().orEmpty(),
            openingName = m["openingName"]?.toString().orEmpty(),
            analysisSource = m["analysisSource"]?.toString().orEmpty(),
            ratingDeviationAfter = (m["ratingDeviationAfter"] as? Number)?.toDouble() ?: DEFAULT_RD,
            eloDelta = (m["eloDelta"] as? Number)?.toInt() ?: 0,
            eloAfter = (m["eloAfter"] as? Number)?.toInt() ?: fallbackElo,
            moveCount = (m["moveCount"] as? Number)?.toInt() ?: 0,
            movesSan = (m["movesSan"] as? List<*>)?.mapNotNull { it?.toString() }.orEmpty().take(MAX_SAVED_MOVES),
            evalCurveWhiteWinPct = (m["evalCurveWhiteWinPct"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }.orEmpty().take(MAX_SAVED_MOVES + 1),
            playedAtMs = (m["playedAtMs"] as? Number)?.toLong() ?: 0L
        )

    private fun matchSummaryToMap(s: ChessMatchSummary): Map<String, Any> = mapOf(
        "matchId" to s.matchId,
        "opponentUid" to s.opponentUid,
        "opponentName" to s.opponentName,
        "result" to s.result,
        "reason" to s.reason,
        "mySide" to s.mySide,
        "timeControl" to s.timeControl,
        "accuracyPercent" to s.accuracyPercent,
        "opponentAccuracyPercent" to s.opponentAccuracyPercent,
        "brilliantMoves" to s.brilliantMoves,
        "greatMoves" to s.greatMoves,
        "bestMoves" to s.bestMoves,
        "goodMoves" to s.goodMoves,
        "inaccuracies" to s.inaccuracies,
        "mistakes" to s.mistakes,
        "misses" to s.misses,
        "blunders" to s.blunders,
        "avgCentipawnLoss" to s.avgCentipawnLoss,
        "openingEco" to s.openingEco,
        "openingName" to s.openingName,
        "analysisSource" to s.analysisSource,
        "ratingDeviationAfter" to s.ratingDeviationAfter,
        "eloDelta" to s.eloDelta,
        "eloAfter" to s.eloAfter,
        "moveCount" to s.moveCount,
        "movesSan" to s.movesSan.take(MAX_SAVED_MOVES),
        "evalCurveWhiteWinPct" to s.evalCurveWhiteWinPct.take(MAX_SAVED_MOVES + 1),
        "playedAtMs" to s.playedAtMs
    )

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
