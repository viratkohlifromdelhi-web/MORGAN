package com.example.chess

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Side
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/**
 * Industry-standard move quality classifications inspired by Lichess & Chess.com Game Review.
 */
enum class MoveClassification(
    val label: String,
    val symbol: String,
    val colorHex: Long
) {
    BOOK("Book", "B", 0xFFD4A373),
    BRILLIANT("Brilliant", "!!", 0xFF22D3EE),
    GREAT("Great", "!", 0xFF60A5FA),
    BEST("Best", "★", 0xFF4ADE80),
    EXCELLENT("Excellent", "✓", 0xFF86EFAC),
    GOOD("Good", "·", 0xFF94A3B8),
    INACCURACY("Inaccuracy", "?!", 0xFFFACC15),
    MISTAKE("Mistake", "?", 0xFFFB923C),
    MISS("Miss", "×", 0xFFF87171),
    BLUNDER("Blunder", "??", 0xFFEF4444)
}

data class AnalyzedMove(
    val ply: Int,
    val side: ChessSide,
    val san: String,
    val uci: String,
    val fenBefore: String,
    val fenAfter: String,
    val cpWhiteBefore: Int,
    val cpWhiteAfter: Int,
    val mateWhiteAfter: Int?,
    val winPctWhiteAfter: Double,
    val winPctLoss: Double,
    val cpLoss: Int,
    val moveAccuracy: Double,
    val bestMoveSan: String,
    val pvSan: List<String>,
    val classification: MoveClassification,
    val evalLabel: String,
    val source: String
)

data class PlayerAnalysisStats(
    val accuracyPercent: Int,
    val avgCentipawnLoss: Int,
    val bookMoves: Int,
    val brilliantMoves: Int,
    val greatMoves: Int,
    val bestMoves: Int,
    val excellentMoves: Int,
    val goodMoves: Int,
    val inaccuracies: Int,
    val mistakes: Int,
    val misses: Int,
    val blunders: Int
)

data class GameAnalysisReport(
    val opening: ChessOpeningBook.OpeningMatch?,
    val whiteStats: PlayerAnalysisStats,
    val blackStats: PlayerAnalysisStats,
    val moves: List<AnalyzedMove>,
    /** White win% `0..100` at ply 0 (initial position) followed by each ply after move. */
    val evalCurveWhiteWinPct: List<Int>,
    val analysisSource: String,
    val analyzedAtMs: Long = System.currentTimeMillis()
) {
    fun statsForSide(side: ChessSide): PlayerAnalysisStats =
        if (side == ChessSide.WHITE) whiteStats else blackStats
}

/**
 * Real position-by-position chess game analyzer implementing **Lichess (`lila`)** open-source
 * accuracy & win-probability formulas:
 * - `WinPercent.scala`: `win% = 100 / (1 + exp(-0.00368208 * cp))`
 * - `AccuracyPercent.scala`:
 *   - If `winAfter >= winBefore`: `100.0`
 *   - Else: `((103.1668100711649 * exp(-0.04354415386753951 * winDiff) - 3.166924740191411) + 1.0).coerceIn(0, 100)`
 *   - Game Accuracy = `0.5 * (volatilityWeightedMean + harmonicMean)` clamped to `0..100`.
 */
object ChessGameAnalyzer {

    // Exact coefficients from lichess-org/lila WinPercent.scala & AccuracyPercent.scala
    private const val LICHESS_WIN_K = -0.00368208
    private const val LICHESS_ACC_A = 103.1668100711649
    private const val LICHESS_ACC_B = -0.04354415386753951
    private const val LICHESS_ACC_C = -3.166924740191411

    /**
     * Exact Lichess win probability (`0.0..100.0`) from centipawns.
     * Verified: `cp = 0 -> 50.0%`, `cp = +500 -> ~86.3%`, `cp = -500 -> ~13.7%`.
     */
    fun winPercentFromCp(cp: Int): Double {
        val clamped = cp.coerceIn(-4_000, 4_000).toDouble()
        return 100.0 / (1.0 + exp(LICHESS_WIN_K * clamped))
    }

    /**
     * Win probability (`0.0..100.0`) from a [PositionEval], properly handling forced mates.
     */
    fun winPercentFromEval(eval: PositionEval): Double {
        val m = eval.mateIn
        if (m != null && m != 0) {
            return if (m > 0) 99.9 else 0.1
        }
        return winPercentFromCp(eval.cpWhite)
    }

    /**
     * Exact Lichess per-move accuracy (`0.0..100.0`) from player-perspective win% before/after move.
     */
    fun moveAccuracyPercent(winBefore: Double, winAfter: Double): Double {
        val b = winBefore.coerceIn(0.0, 100.0)
        val a = winAfter.coerceIn(0.0, 100.0)
        if (a >= b) return 100.0
        val winDiff = b - a
        val raw = (LICHESS_ACC_A * exp(LICHESS_ACC_B * winDiff) + LICHESS_ACC_C) + 1.0
        return raw.coerceIn(0.0, 100.0)
    }

    /**
     * Exact Lichess game accuracy combining volatility-weighted mean and harmonic mean.
     */
    fun aggregateGameAccuracy(
        winPctWindows: List<Double>,
        moveAccuracies: List<Double>
    ): Int {
        if (moveAccuracies.isEmpty()) return 0
        val count = moveAccuracies.size

        // Volatility weight from win% swings (matches Lichess's sliding window standard deviation floor 0.5..12.0)
        var weightedSum = 0.0
        var totalWeight = 0.0
        var harmonicDenom = 0.0
        for (i in 0 until count) {
            val acc = moveAccuracies[i].coerceIn(1.0, 100.0)
            val vol = winPctWindows.getOrNull(i)?.coerceIn(0.5, 12.0) ?: 1.0
            weightedSum += acc * vol
            totalWeight += vol
            harmonicDenom += 1.0 / acc
        }
        val weightedMean = if (totalWeight > 0.0) weightedSum / totalWeight else moveAccuracies.average()
        val harmonicMean = if (harmonicDenom > 0.0) count.toDouble() / harmonicDenom else weightedMean
        return ((weightedMean + harmonicMean) / 2.0).roundToInt().coerceIn(0, 100)
    }

    /**
     * Replays [moveHistorySan] from [initialFen], evaluates every position using:
     * - Local PeSTO alpha-beta engine (`ChessEvaluator`) for fast guaranteed coverage on all plies,
     * - Optional free open-source Stockfish cloud enrichment (`useCloud = true`): Lichess Cloud Eval
     *   for opening/known positions + Chess-API.com NNUE for top turning-point positions.
     */
    suspend fun analyzeGame(
        moveHistorySan: List<String>,
        initialFen: String = ChessEngineHelper.INITIAL_FEN,
        useCloud: Boolean = false,
        localDepth: Int = 2,
        localTimeMs: Long = 75L,
        maxPlies: Int = 140
    ): GameAnalysisReport = withContext(Dispatchers.Default) {
        val opening = ChessOpeningBook.identify(moveHistorySan)
        val bookPlyCount = opening?.bookPlyCount ?: 0

        if (moveHistorySan.isEmpty()) {
            val emptyStats = PlayerAnalysisStats(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
            return@withContext GameAnalysisReport(
                opening = opening,
                whiteStats = emptyStats,
                blackStats = emptyStats,
                moves = emptyList(),
                evalCurveWhiteWinPct = listOf(50),
                analysisSource = ChessEvaluator.SOURCE_LOCAL
            )
        }

        // Step 1: Replay SAN history via kchesslib to get exact FENs and UCI moves for every ply
        data class ReplayedPly(
            val ply: Int,
            val side: ChessSide,
            val san: String,
            val uci: String,
            val fenBefore: String,
            val fenAfter: String,
            val whiteMaterialDelta: Int // change in pure material for moving side (negative = sacrifice)
        )

        val board = Board()
        val safeInitial = initialFen.trim().ifBlank { ChessEngineHelper.INITIAL_FEN }
        runCatching { board.loadFromFen(safeInitial) }
            .onFailure { board.loadFromFen(ChessEngineHelper.INITIAL_FEN) }

        val replayed = ArrayList<ReplayedPly>(moveHistorySan.size.coerceAtMost(maxPlies))
        val fens = ArrayList<String>(moveHistorySan.size.coerceAtMost(maxPlies) + 1)
        val positionHashes = ArrayList<Long>(moveHistorySan.size.coerceAtMost(maxPlies) + 1)
        fens.add(board.fen)
        positionHashes.add(board.zobristKey)

        for ((idx, rawSan) in moveHistorySan.take(maxPlies).withIndex()) {
            val fenBefore = board.fen
            val side = if (board.sideToMove == Side.WHITE) ChessSide.WHITE else ChessSide.BLACK
            val matBefore = materialScoreForSide(fenBefore, side)
            val beforeSan = rawSan.trim()
            val moveOk = runCatching { board.doMove(beforeSan) }.getOrDefault(false)
            if (!moveOk) break
            val fenAfter = board.fen
            val lastMove = runCatching { board.backup.lastOrNull()?.move }.getOrNull()
            val uci = if (lastMove != null) {
                val promo = when (lastMove.promotion.pieceType) {
                    com.github.bhlangonijr.chesslib.PieceType.QUEEN -> "q"
                    com.github.bhlangonijr.chesslib.PieceType.ROOK -> "r"
                    com.github.bhlangonijr.chesslib.PieceType.BISHOP -> "b"
                    com.github.bhlangonijr.chesslib.PieceType.KNIGHT -> "n"
                    else -> ""
                }
                "${lastMove.from.name.lowercase()}${lastMove.to.name.lowercase()}$promo"
            } else {
                ""
            }
            val matAfter = materialScoreForSide(fenAfter, side)
            replayed.add(
                ReplayedPly(
                    ply = idx + 1,
                    side = side,
                    san = beforeSan,
                    uci = uci,
                    fenBefore = fenBefore,
                    fenAfter = fenAfter,
                    whiteMaterialDelta = matAfter - matBefore
                )
            )
            fens.add(fenAfter)
            positionHashes.add(board.zobristKey)
        }

        if (replayed.isEmpty()) {
            val emptyStats = PlayerAnalysisStats(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
            return@withContext GameAnalysisReport(
                opening = opening,
                whiteStats = emptyStats,
                blackStats = emptyStats,
                moves = emptyList(),
                evalCurveWhiteWinPct = listOf(50),
                analysisSource = ChessEvaluator.SOURCE_LOCAL
            )
        }

        // Step 2: Evaluate unique FENs with local PeSTO engine + optional Lichess Cloud Eval
        val evals = arrayOfNulls<PositionEval>(fens.size)
        var cloudHits = 0
        var localHits = 0

        if (useCloud) {
            // Query Lichess Cloud Eval in bounded parallel chunks for early/theory positions (first 24 plies)
            val cloudCandidateIndices = (0 until fens.size.coerceAtMost(26)).toList()
            val cloudResults = coroutineScope {
                cloudCandidateIndices.chunked(6).flatMap { chunk ->
                    chunk.map { i ->
                        async(Dispatchers.IO) {
                            i to ChessCloudAnalyzer.fetchLichessOnly(fens[i])
                        }
                    }.awaitAll()
                }
            }
            for ((idx, ev) in cloudResults) {
                if (ev != null) {
                    evals[idx] = ev
                    cloudHits++
                }
            }
        }

        // Fill every remaining position with fast local PeSTO alpha-beta search
        for (i in fens.indices) {
            if (evals[i] != null) continue
            val isVeryEarlyBook = i < bookPlyCount && i > 0
            val priorFrom = (i - 24).coerceAtLeast(0)
            val priorHashes = if (i > 0) positionHashes.subList(priorFrom, i).toLongArray() else LongArray(0)
            val ev = if (isVeryEarlyBook) {
                ChessEvaluator.evaluatePosition(fens[i], maxDepth = 1, maxTimeMs = 30L, priorPositionHashes = priorHashes)
            } else {
                ChessEvaluator.evaluatePosition(fens[i], maxDepth = localDepth, maxTimeMs = localTimeMs, priorPositionHashes = priorHashes)
            }
            evals[i] = ev
            localHits++
        }

        // Optional: upgrade top 6 largest local swing positions with Chess-API Stockfish NNUE
        if (useCloud) {
            val swingCandidates = replayed.indices
                .filter { idx -> idx >= bookPlyCount }
                .map { idx ->
                    val before = evals[idx] ?: PositionEval(0)
                    val after = evals[idx + 1] ?: PositionEval(0)
                    val swing = abs(winPercentFromEval(after) - winPercentFromEval(before))
                    idx to swing
                }
                .filter { (idx, swing) ->
                    swing >= 9.0 && evals[idx]?.source == ChessEvaluator.SOURCE_LOCAL
                }
                .sortedByDescending { it.second }
                .take(4)

            if (swingCandidates.isNotEmpty()) {
                coroutineScope {
                    swingCandidates.map { (idx, _) ->
                        async(Dispatchers.IO) {
                            val bEval = ChessCloudAnalyzer.evaluateWithCloudFallback(
                                fen = fens[idx],
                                allowChessApi = true,
                                localDepth = localDepth,
                                localTimeMs = localTimeMs
                            )
                            val aEval = ChessCloudAnalyzer.evaluateWithCloudFallback(
                                fen = fens[idx + 1],
                                allowChessApi = true,
                                localDepth = localDepth,
                                localTimeMs = localTimeMs
                            )
                            Triple(idx, bEval, aEval)
                        }
                    }.awaitAll().forEach { (idx, bEval, aEval) ->
                        if (bEval.source != ChessEvaluator.SOURCE_LOCAL) {
                            evals[idx] = bEval
                            cloudHits++
                        }
                        if (aEval.source != ChessEvaluator.SOURCE_LOCAL) {
                            evals[idx + 1] = aEval
                            cloudHits++
                        }
                    }
                }
            }
        }

        // Step 3: Classify every ply using exact Lichess Win% & Accuracy% formulas
        val analyzedMoves = ArrayList<AnalyzedMove>(replayed.size)
        val evalCurve = ArrayList<Int>(fens.size)
        evalCurve.add(winPercentFromEval(evals[0] ?: PositionEval(0)).roundToInt().coerceIn(0, 100))

        for (i in replayed.indices) {
            val r = replayed[i]
            val beforeEval = evals[i] ?: PositionEval(0)
            val afterEval = evals[i + 1] ?: PositionEval(0)

            val winWhiteBefore = winPercentFromEval(beforeEval)
            val winWhiteAfter = winPercentFromEval(afterEval)
            evalCurve.add(winWhiteAfter.roundToInt().coerceIn(0, 100))

            val winPlayerBefore = if (r.side == ChessSide.WHITE) winWhiteBefore else 100.0 - winWhiteBefore
            val winPlayerAfter = if (r.side == ChessSide.WHITE) winWhiteAfter else 100.0 - winWhiteAfter
            val winLoss = (winPlayerBefore - winPlayerAfter).coerceAtLeast(0.0)

            val cpPlayerBefore = if (r.side == ChessSide.WHITE) beforeEval.effectiveCpForWinPct() else -beforeEval.effectiveCpForWinPct()
            val cpPlayerAfter = if (r.side == ChessSide.WHITE) afterEval.effectiveCpForWinPct() else -afterEval.effectiveCpForWinPct()
            val cpLoss = (cpPlayerBefore - cpPlayerAfter).coerceIn(0, 1_500)

            val acc = if (r.ply <= bookPlyCount) {
                100.0
            } else {
                moveAccuracyPercent(winPlayerBefore, winPlayerAfter)
            }

            val playedMatchesBest = (r.uci.isNotBlank() && beforeEval.bestMoveUci.isNotBlank() &&
                r.uci.equals(beforeEval.bestMoveUci, ignoreCase = true)) ||
                (beforeEval.bestMoveSan.isNotBlank() && normalizeSan(r.san) == normalizeSan(beforeEval.bestMoveSan))

            // Genuine sacrifice: moving side drops >= 100cp of material immediately AND stays
            // down material after opponent's reply (or forces mate), avoiding normal trade recaptures.
            val netAfterNextPly = if (i + 1 < replayed.size) {
                val replyMatAfter = materialScoreForSide(replayed[i + 1].fenAfter, r.side)
                val beforeMat = materialScoreForSide(r.fenBefore, r.side)
                replyMatAfter - beforeMat
            } else {
                r.whiteMaterialDelta
            }
            val isSacrifice = r.whiteMaterialDelta <= -100 &&
                netAfterNextPly <= -100 &&
                !r.san.contains("=")
            val classification = classifyMove(
                isBook = r.ply <= bookPlyCount,
                isMatePlayed = r.san.endsWith("#"),
                playedMatchesBest = playedMatchesBest,
                winLoss = winLoss,
                winBefore = winPlayerBefore,
                winAfter = winPlayerAfter,
                cpBefore = cpPlayerBefore,
                cpAfter = cpPlayerAfter,
                hadForcedMate = beforeEval.mateIn != null &&
                    ((r.side == ChessSide.WHITE && beforeEval.mateIn > 0) ||
                        (r.side == ChessSide.BLACK && beforeEval.mateIn < 0)),
                mateStillForced = afterEval.mateIn != null &&
                    ((r.side == ChessSide.WHITE && afterEval.mateIn > 0) ||
                        (r.side == ChessSide.BLACK && afterEval.mateIn < 0)),
                isSacrifice = isSacrifice
            )

            analyzedMoves.add(
                AnalyzedMove(
                    ply = r.ply,
                    side = r.side,
                    san = r.san,
                    uci = r.uci,
                    fenBefore = r.fenBefore,
                    fenAfter = r.fenAfter,
                    cpWhiteBefore = beforeEval.cpWhite,
                    cpWhiteAfter = afterEval.cpWhite,
                    mateWhiteAfter = afterEval.mateIn,
                    winPctWhiteAfter = winWhiteAfter,
                    winPctLoss = winLoss,
                    cpLoss = cpLoss,
                    moveAccuracy = acc,
                    bestMoveSan = beforeEval.bestMoveSan,
                    pvSan = beforeEval.pvSan,
                    classification = classification,
                    evalLabel = afterEval.formatEval(),
                    source = afterEval.source
                )
            )
        }

        val whiteStats = buildPlayerStats(analyzedMoves.filter { it.side == ChessSide.WHITE }, evalCurve)
        val blackStats = buildPlayerStats(analyzedMoves.filter { it.side == ChessSide.BLACK }, evalCurve)

        val sourceLabel = when {
            cloudHits > 0 && localHits > 0 -> "Stockfish Cloud + PeSTO"
            cloudHits > 0 -> "Lichess Stockfish"
            else -> ChessEvaluator.SOURCE_LOCAL
        }

        GameAnalysisReport(
            opening = opening,
            whiteStats = whiteStats,
            blackStats = blackStats,
            moves = analyzedMoves,
            evalCurveWhiteWinPct = evalCurve,
            analysisSource = sourceLabel
        )
    }

    private fun classifyMove(
        isBook: Boolean,
        isMatePlayed: Boolean,
        playedMatchesBest: Boolean,
        winLoss: Double,
        winBefore: Double,
        winAfter: Double,
        cpBefore: Int,
        cpAfter: Int,
        hadForcedMate: Boolean,
        mateStillForced: Boolean,
        isSacrifice: Boolean
    ): MoveClassification {
        if (isBook) return MoveClassification.BOOK
        if (isMatePlayed) return MoveClassification.BEST

        // Sound material sacrifice that preserves a winning/strong position and matches best (or near-best) move
        if (isSacrifice && winLoss <= 2.5 && winAfter >= 58.0 && (playedMatchesBest || cpAfter >= 150)) {
            return MoveClassification.BRILLIANT
        }

        // Missed forced checkmate or dropped a clearly winning advantage without losing straight away
        if (hadForcedMate && !mateStillForced && winLoss > 8.0) {
            return MoveClassification.MISS
        }
        if (cpBefore >= 260 && winAfter < 56.0 && winLoss > 14.0 && winAfter >= 35.0) {
            return MoveClassification.MISS
        }

        // Great move: finds a winning tactical shot / keeps huge advantage when position was tense
        if (playedMatchesBest && winLoss <= 0.5 && winBefore in 25.0..75.0 && cpAfter >= cpBefore - 20 && abs(cpAfter) >= 120) {
            return MoveClassification.GREAT
        }

        if (playedMatchesBest || winLoss <= 0.6) return MoveClassification.BEST
        return when {
            winLoss <= 2.0 -> MoveClassification.EXCELLENT
            winLoss <= 5.0 -> MoveClassification.GOOD
            winLoss <= 10.0 -> MoveClassification.INACCURACY
            winLoss <= 20.0 -> MoveClassification.MISTAKE
            else -> MoveClassification.BLUNDER
        }
    }

    private fun buildPlayerStats(
        playerMoves: List<AnalyzedMove>,
        evalCurve: List<Int>
    ): PlayerAnalysisStats {
        if (playerMoves.isEmpty()) {
            return PlayerAnalysisStats(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
        }
        var book = 0
        var brilliant = 0
        var great = 0
        var best = 0
        var excellent = 0
        var good = 0
        var inaccuracy = 0
        var mistake = 0
        var miss = 0
        var blunder = 0
        val nonBookAcc = ArrayList<Double>()
        val nonBookVol = ArrayList<Double>()
        val nonBookCpLoss = ArrayList<Int>()

        for (m in playerMoves) {
            when (m.classification) {
                MoveClassification.BOOK -> book++
                MoveClassification.BRILLIANT -> brilliant++
                MoveClassification.GREAT -> great++
                MoveClassification.BEST -> best++
                MoveClassification.EXCELLENT -> excellent++
                MoveClassification.GOOD -> good++
                MoveClassification.INACCURACY -> inaccuracy++
                MoveClassification.MISTAKE -> mistake++
                MoveClassification.MISS -> miss++
                MoveClassification.BLUNDER -> blunder++
            }
            if (m.classification != MoveClassification.BOOK) {
                nonBookAcc.add(m.moveAccuracy)
                nonBookCpLoss.add(m.cpLoss)
                // Sliding window std-dev volatility from White win% curve
                val startIdx = (m.ply - 2).coerceAtLeast(0)
                val endIdx = (m.ply + 2).coerceAtMost(evalCurve.lastIndex)
                val slice = if (startIdx <= endIdx && evalCurve.isNotEmpty()) {
                    evalCurve.subList(startIdx, endIdx + 1).map { it.toDouble() }
                } else {
                    listOf(50.0)
                }
                nonBookVol.add(stdDev(slice))
            }
        }

        val accuracy = if (nonBookAcc.isNotEmpty()) {
            aggregateGameAccuracy(nonBookVol, nonBookAcc)
        } else {
            100 // 100% if entire game ended inside book theory
        }
        val acpl = if (nonBookCpLoss.isNotEmpty()) {
            nonBookCpLoss.average().roundToInt().coerceAtLeast(0)
        } else {
            0
        }

        return PlayerAnalysisStats(
            accuracyPercent = accuracy,
            avgCentipawnLoss = acpl,
            bookMoves = book,
            brilliantMoves = brilliant,
            greatMoves = great,
            bestMoves = best,
            excellentMoves = excellent,
            goodMoves = good,
            inaccuracies = inaccuracy,
            mistakes = mistake,
            misses = miss,
            blunders = blunder
        )
    }

    private fun stdDev(values: List<Double>): Double {
        if (values.size <= 1) return 1.0
        val mean = values.average()
        val variance = values.sumOf { (it - mean) * (it - mean) } / values.size.toDouble()
        return sqrt(variance).coerceAtLeast(0.5)
    }

    private fun materialScoreForSide(fen: String, side: ChessSide): Int {
        val board = Board()
        runCatching { board.loadFromFen(fen) }.onFailure { return 0 }
        var total = 0
        for (sq in com.github.bhlangonijr.chesslib.Square.entries) {
            if (sq == com.github.bhlangonijr.chesslib.Square.NONE) continue
            val p = board.getPiece(sq)
            if (p == com.github.bhlangonijr.chesslib.Piece.NONE) continue
            val valCp = when (p.pieceType) {
                com.github.bhlangonijr.chesslib.PieceType.PAWN -> 100
                com.github.bhlangonijr.chesslib.PieceType.KNIGHT -> 300
                com.github.bhlangonijr.chesslib.PieceType.BISHOP -> 320
                com.github.bhlangonijr.chesslib.PieceType.ROOK -> 500
                com.github.bhlangonijr.chesslib.PieceType.QUEEN -> 900
                else -> 0
            }
            if ((p.pieceSide == Side.WHITE) == (side == ChessSide.WHITE)) {
                total += valCp
            }
        }
        return total
    }

    private fun normalizeSan(raw: String): String =
        raw.trim().replace("+", "").replace("#", "").replace("!", "").replace("?", "")
}
