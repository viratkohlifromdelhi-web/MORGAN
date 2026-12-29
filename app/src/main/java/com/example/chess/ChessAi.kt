package com.example.chess

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.Random
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

/**
 * Difficulty tiers for offline solo Chess AI and post-game Best Move Hint analysis.
 * Strictly disabled in live online PvP games (`ChessAi.isSearchAllowed(isOnlinePvp)`).
 */
enum class ChessAiDifficulty(
    val label: String,
    val subtitle: String,
    val maxDepth: Int,
    val timeBudgetMs: Long,
    val useOpeningBook: Boolean,
    val topKSoftmax: Int,
    val softmaxTemperatureCp: Double
) {
    CASUAL(
        label = "Casual",
        subtitle = "Relaxed · d2",
        maxDepth = 2,
        timeBudgetMs = 260L,
        useOpeningBook = true,
        topKSoftmax = 3,
        softmaxTemperatureCp = 85.0
    ),
    CLUB(
        label = "Club",
        subtitle = "Solid · d4",
        maxDepth = 4,
        timeBudgetMs = 400L,
        useOpeningBook = true,
        topKSoftmax = 1,
        softmaxTemperatureCp = 0.0
    ),
    TACTICAL(
        label = "Tactical",
        subtitle = "Sharp · d6",
        maxDepth = 6,
        timeBudgetMs = 900L,
        useOpeningBook = true,
        topKSoftmax = 1,
        softmaxTemperatureCp = 0.0
    ),
    MASTER(
        label = "Master",
        subtitle = "Deep · d8+",
        maxDepth = 10,
        timeBudgetMs = 1_800L,
        useOpeningBook = true,
        topKSoftmax = 1,
        softmaxTemperatureCp = 0.0
    );

    companion object {
        fun fromName(raw: String?): ChessAiDifficulty =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TACTICAL
    }
}

/**
 * Result returned by [ChessAi.findBestMove].
 */
data class ChessAiResult(
    val uci: String,
    val fromSquare: String,
    val toSquare: String,
    val promotion: String?,
    val san: String,
    val scoreCpWhite: Int,
    val scoreCpSideToMove: Int,
    val mateIn: Int? = null,
    val depth: Int = 0,
    val nodes: Long = 0L,
    val pvSan: List<String> = emptyList(),
    val fromOpeningBook: Boolean = false,
    val elapsedMs: Long = 0L
) {
    /** Formatted eval badge like `+1.42`, `-0.35`, `0.00`, `M2`, or `-M1`. */
    fun formatEval(): String {
        val m = mateIn
        if (m != null && m != 0) {
            return if (m > 0) "M$m" else "-M${abs(m)}"
        }
        if (abs(scoreCpWhite) < 5) return "0.00"
        val pawns = scoreCpWhite / 100.0
        return if (scoreCpWhite > 0) {
            String.format(Locale.US, "+%.2f", pawns)
        } else {
            String.format(Locale.US, "%.2f", pawns)
        }
    }

    /** Converts this search result into [PositionEval] for shared review UI bars. */
    fun toPositionEval(): PositionEval = PositionEval(
        cpWhite = scoreCpWhite,
        mateIn = mateIn,
        bestMoveUci = uci,
        bestMoveSan = san,
        pvSan = pvSan,
        depth = depth,
        nodes = nodes,
        source = if (fromOpeningBook) "Opening Book" else "Morgan AI d$depth"
    )
}

/**
 * Pure-Kotlin cancellable Chess AI built on `kchesslib` + tapered PeSTO [ChessEvaluator].
 *
 * Architecture:
 * - Strictly `Dispatchers.Default`, checked every 1,024 nodes for coroutine cancellation (`ensureActive()`)
 *   and wall-clock deadline (`System.nanoTime()`).
 * - Hard fair-play invariant: returns `null` immediately whenever `isOnlinePvp == true`.
 * - Negamax Alpha-Beta with Iterative Deepening & Aspiration Windows.
 * - Quiescence Search covering captures, promotions, and checks with stand-pat & delta pruning.
 * - Compact primitive-array Zobrist Transposition Table (`<= 5 MB`, strictly under 8 MB ceiling).
 * - Move ordering: TT/PV -> MVV-LVA captures -> Promotions (Queen first) -> 2 Killers/ply ->
 *   History Heuristic `[side][from][to]`.
 * - Terminal checks (`isMated`, `isStaleMate`, `isInsufficientMaterial`, 50-move, repetition)
 *   before every depth cutoff, with distance-aware mate scoring (`-MATE + ply`).
 */
object ChessAi {
    const val MATE_SCORE = 30_000
    private const val MATE_THRESHOLD = 28_000
    private const val INF = 1_000_000
    private const val MAX_PLY = 48
    private const val MAX_QUIESCENCE_DEPTH = 6
    private const val MAX_CHECK_Q_DEPTH = 2

    // 262,144 slots * 19 bytes (Long+Int+Int+Byte+Byte+Byte) = ~4.98 MB (<= 8 MB budget)
    private const val PRIMARY_TT_SIZE = 1 shl 18
    private const val PRIMARY_TT_MASK = PRIMARY_TT_SIZE - 1
    private const val SECONDARY_TT_SIZE = 1 shl 15 // ~608 KB fallback if concurrent search happens
    private const val SECONDARY_TT_MASK = SECONDARY_TT_SIZE - 1

    private const val TT_EMPTY: Byte = 0
    private const val TT_EXACT: Byte = 1
    private const val TT_LOWER: Byte = 2
    private const val TT_UPPER: Byte = 3

    private val SQ_TO_IDX = IntArray(Square.entries.size) { -1 }

    init {
        for (sq in Square.entries) {
            if (sq == Square.NONE || sq.name.length != 2) continue
            val file = sq.name[0] - 'A'
            val rank = sq.name[1] - '1'
            SQ_TO_IDX[sq.ordinal] = (7 - rank) * 8 + file // 0=a8..63=h1
        }
    }

    /**
     * Hard fair-play guard: search is strictly forbidden in live online PvP matches.
     */
    fun isSearchAllowed(isOnlinePvp: Boolean): Boolean = !isOnlinePvp

    private class TranspositionTable(size: Int, val mask: Int) {
        val keys = LongArray(size)
        val scores = IntArray(size)
        val moves = IntArray(size)
        val depths = ByteArray(size)
        val flags = ByteArray(size)
        val generations = ByteArray(size)
        var generation: Byte = 1

        fun nextGeneration() {
            val next = (generation.toInt() + 1) and 0x7F
            generation = if (next == 0) {
                flags.fill(TT_EMPTY)
                1
            } else {
                next.toByte()
            }
        }

        fun probeMove(hash: Long): Int {
            val idx = hash.toInt() and mask
            return if (flags[idx] != TT_EMPTY && keys[idx] == hash) moves[idx] else 0
        }

        fun put(hash: Long, depth: Int, score: Int, flag: Byte, packedMove: Int) {
            val idx = hash.toInt() and mask
            val existingFlag = flags[idx]
            val sameKey = existingFlag != TT_EMPTY && keys[idx] == hash
            val stale = existingFlag != TT_EMPTY && generations[idx] != generation
            if (existingFlag == TT_EMPTY || stale || sameKey || depth >= depths[idx].toInt()) {
                keys[idx] = hash
                scores[idx] = score
                depths[idx] = depth.coerceIn(0, 127).toByte()
                flags[idx] = flag
                generations[idx] = generation
                if (packedMove != 0 || !sameKey || stale) {
                    moves[idx] = packedMove
                }
            }
        }
    }

    private val sharedPrimaryTt = AtomicReference<TranspositionTable?>(
        TranspositionTable(PRIMARY_TT_SIZE, PRIMARY_TT_MASK)
    )

    private inline fun <T> withTranspositionTable(block: (TranspositionTable) -> T): T {
        val primary = sharedPrimaryTt.getAndSet(null)
        val tt = primary ?: TranspositionTable(SECONDARY_TT_SIZE, SECONDARY_TT_MASK)
        tt.nextGeneration()
        return try {
            block(tt)
        } finally {
            if (primary != null) {
                sharedPrimaryTt.set(primary)
            }
        }
    }

    private class SearchState(
        val tt: TranspositionTable,
        val deadlineNanos: Long,
        val recentHashes: LongArray,
        val cancelCheck: () -> Unit
    ) {
        val killers = Array(MAX_PLY + 4) { IntArray(2) }
        // History heuristic indexed strictly as [side 0=W, 1=B][from 0..63][to 0..63]
        val history = Array(2) { Array(64) { IntArray(64) } }
        val pathHashes = LongArray(MAX_PLY + 8)
        var nodes: Long = 0L
        var stopped: Boolean = false

        fun checkLimits() {
            if ((nodes and 1023L) == 0L) {
                cancelCheck()
                if (System.nanoTime() >= deadlineNanos) {
                    stopped = true
                }
            }
        }

        fun recordKiller(ply: Int, packed: Int) {
            if (packed == 0 || ply !in killers.indices) return
            val row = killers[ply]
            if (row[0] != packed) {
                row[1] = row[0]
                row[0] = packed
            }
        }

        fun recordHistory(sideIdx: Int, packed: Int, depth: Int) {
            val from = (packed ushr 12) and 63
            val to = (packed ushr 6) and 63
            val bonus = (depth * depth).coerceAtMost(400)
            val table = history[sideIdx][from]
            table[to] = (table[to] + bonus).coerceAtMost(60_000)
        }

        fun getHistory(sideIdx: Int, packed: Int): Int {
            val from = (packed ushr 12) and 63
            val to = (packed ushr 6) and 63
            return history[sideIdx][from][to]
        }

        fun isRepetition(hash: Long, ply: Int): Boolean {
            if (ply >= 2) {
                val limit = max(0, ply - 24)
                var i = ply - 2
                while (i >= limit) {
                    if (pathHashes[i] == hash) return true
                    i -= 2
                }
            }
            for (i in recentHashes.indices) {
                if (recentHashes[i] == hash) return true
            }
            return false
        }
    }

    /**
     * Converts a list of historical FENs into Zobrist keys for repetition avoidance.
     */
    fun computePositionHashes(fenHistory: List<String>): LongArray {
        if (fenHistory.isEmpty()) return LongArray(0)
        val board = Board()
        val hashes = LongArray(fenHistory.size)
        var count = 0
        for (raw in fenHistory) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) continue
            val parts = trimmed.split(Regex("\\s+"))
            val fullFen = when (parts.size) {
                4 -> "$trimmed 0 1"
                5 -> "$trimmed 1"
                else -> trimmed
            }
            val ok = runCatching { board.loadFromFen(fullFen) }.isSuccess
            if (ok) {
                hashes[count++] = board.zobristKey
            }
        }
        return if (count == hashes.size) hashes else hashes.copyOf(count)
    }

    /**
     * Searches for the best legal move in [fen] using [difficulty].
     *
     * **HARD GUARD:** Immediately returns `null` when `isOnlinePvp == true`.
     */
    suspend fun findBestMove(
        fen: String,
        difficulty: ChessAiDifficulty = ChessAiDifficulty.TACTICAL,
        isOnlinePvp: Boolean = false,
        recentHashes: LongArray = LongArray(0)
    ): ChessAiResult? {
        if (!isSearchAllowed(isOnlinePvp)) return null

        val ctx = currentCoroutineContext()
        return withContext(Dispatchers.Default) {
            if (!isSearchAllowed(isOnlinePvp)) return@withContext null
            ctx.ensureActive()

            val startNanos = System.nanoTime()
            val safeFen = fen.trim().ifBlank { ChessEngineHelper.INITIAL_FEN }
            val board = Board()
            val loaded = runCatching { board.loadFromFen(safeFen) }.isSuccess
            if (!loaded) return@withContext null

            if (board.isMated || board.isStaleMate || board.isInsufficientMaterial || board.halfMoveCounter >= 100) {
                return@withContext null
            }

            val rootLegal = runCatching { board.legalMoves() }.getOrElse { emptyList() }
            if (rootLegal.isEmpty()) return@withContext null

            // Opening book weighted random selection in first 4–6 moves (unless only 1 legal move)
            if (difficulty.useOpeningBook && rootLegal.size > 1) {
                val bookPick = ChessOpeningBook.chooseWeightedMove(safeFen, Random())
                if (bookPick != null) {
                    val bookRes = ChessEngineHelper.applyMove(
                        fen = safeFen,
                        moveHistorySan = emptyList(),
                        fromSquare = bookPick.fromSquare,
                        toSquare = bookPick.toSquare,
                        promotionPiece = bookPick.promotion
                    )
                    if (bookRes != null) {
                        val staticWhite = ChessEvaluator.evaluateStaticWhite(bookRes.newFen)
                        val staticStm = if (board.sideToMove == Side.WHITE) staticWhite else -staticWhite
                        val elapsedMs = ((System.nanoTime() - startNanos) / 1_000_000L).coerceAtLeast(0L)
                        return@withContext ChessAiResult(
                            uci = bookRes.uci,
                            fromSquare = bookPick.fromSquare,
                            toSquare = bookPick.toSquare,
                            promotion = bookPick.promotion,
                            san = bookRes.san,
                            scoreCpWhite = staticWhite,
                            scoreCpSideToMove = staticStm,
                            mateIn = null,
                            depth = 0,
                            nodes = 1L,
                            pvSan = listOf(bookRes.san),
                            fromOpeningBook = true,
                            elapsedMs = elapsedMs
                        )
                    }
                }
            }

            if (rootLegal.size == 1) {
                val onlyMove = rootLegal.first()
                val uci = moveToUci(onlyMove)
                val from = uci.substring(0, 2)
                val to = uci.substring(2, 4)
                val promo = if (uci.length >= 5) uci.substring(4, 5) else null
                val res = ChessEngineHelper.applyMove(safeFen, emptyList(), from, to, promo)
                val whiteEval = res?.let { ChessEvaluator.evaluateStaticWhite(it.newFen) } ?: 0
                val stmEval = if (board.sideToMove == Side.WHITE) whiteEval else -whiteEval
                val isMateNow = res?.gameOutcome == ChessEngineHelper.OUTCOME_CHECKMATE_WHITE ||
                    res?.gameOutcome == ChessEngineHelper.OUTCOME_CHECKMATE_BLACK
                val mateIn = if (isMateNow) (if (board.sideToMove == Side.WHITE) 1 else -1) else null
                return@withContext ChessAiResult(
                    uci = uci,
                    fromSquare = from,
                    toSquare = to,
                    promotion = promo,
                    san = res?.san ?: uci,
                    scoreCpWhite = if (mateIn != null) (if (mateIn > 0) MATE_SCORE - 1 else -MATE_SCORE + 1) else whiteEval,
                    scoreCpSideToMove = if (mateIn != null) MATE_SCORE - 1 else stmEval,
                    mateIn = mateIn,
                    depth = 1,
                    nodes = 1L,
                    pvSan = listOf(res?.san ?: uci),
                    fromOpeningBook = false,
                    elapsedMs = ((System.nanoTime() - startNanos) / 1_000_000L).coerceAtLeast(0L)
                )
            }

            val deadlineNanos = startNanos + (difficulty.timeBudgetMs.coerceAtLeast(40L) * 1_000_000L)
            val whiteToMove = board.sideToMove == Side.WHITE

            try {
                withTranspositionTable { tt ->
                    val state = SearchState(
                        tt = tt,
                        deadlineNanos = deadlineNanos,
                        recentHashes = recentHashes,
                        cancelCheck = { ctx.ensureActive() }
                    )
                    state.pathHashes[0] = board.zobristKey

                    if (difficulty.topKSoftmax > 1) {
                        return@withTranspositionTable searchCasualSoftmax(
                            board = board,
                            safeFen = safeFen,
                            rootLegal = rootLegal,
                            difficulty = difficulty,
                            state = state,
                            startNanos = startNanos,
                            whiteToMove = whiteToMove
                        )
                    }

                    var bestMove = rootLegal.first()
                    var bestPacked = packMove(bestMove)
                    var bestScoreStm = ChessEvaluator.evaluate(board)
                    var completedDepth = 0

                    for (depth in 1..difficulty.maxDepth) {
                        ctx.ensureActive()
                        var alpha = -INF
                        var beta = INF
                        var window = 60
                        if (depth >= 3 && abs(bestScoreStm) < MATE_THRESHOLD) {
                            alpha = (bestScoreStm - window).coerceAtLeast(-INF)
                            beta = (bestScoreStm + window).coerceAtMost(INF)
                        }

                        var iterScore: Int
                        var iterMove: Move?
                        while (true) {
                            val pair = searchRoot(board, rootLegal, depth, alpha, beta, state, bestPacked)
                            iterScore = pair.first
                            iterMove = pair.second
                            if (state.stopped && depth > 1) break
                            if (iterScore <= alpha && alpha > -INF) {
                                window *= 2
                                alpha = if (window >= 900) -INF else (iterScore - window).coerceAtLeast(-INF)
                            } else if (iterScore >= beta && beta < INF) {
                                window *= 2
                                beta = if (window >= 900) INF else (iterScore + window).coerceAtMost(INF)
                            } else {
                                break
                            }
                        }

                        if (state.stopped && depth > 1) break
                        bestScoreStm = iterScore
                        if (iterMove != null) {
                            bestMove = iterMove
                            bestPacked = packMove(iterMove)
                        }
                        completedDepth = depth
                        if (abs(bestScoreStm) > MATE_THRESHOLD) break
                        if (System.nanoTime() >= deadlineNanos) break
                    }

                    buildResult(
                        safeFen = safeFen,
                        bestMove = bestMove,
                        bestScoreStm = bestScoreStm,
                        whiteToMove = whiteToMove,
                        depth = completedDepth,
                        state = state,
                        startNanos = startNanos
                    )
                }
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    private fun searchCasualSoftmax(
        board: Board,
        safeFen: String,
        rootLegal: List<Move>,
        difficulty: ChessAiDifficulty,
        state: SearchState,
        startNanos: Long,
        whiteToMove: Boolean
    ): ChessAiResult {
        val scored = ArrayList<Pair<Move, Int>>(rootLegal.size)
        val targetDepth = difficulty.maxDepth.coerceIn(1, 2)
        for (move in rootLegal) {
            state.checkLimits()
            if (state.stopped && scored.isNotEmpty()) break
            if (!runCatching { board.doMove(move) }.getOrDefault(false)) continue
            state.pathHashes[1] = board.zobristKey
            val score = -negamax(board, targetDepth - 1, -INF, INF, ply = 1, state = state)
            board.undoMove()
            if (!state.stopped || scored.isEmpty()) {
                scored.add(move to score)
            }
        }
        if (scored.isEmpty()) {
            return buildResult(safeFen, rootLegal.first(), 0, whiteToMove, 1, state, startNanos)
        }
        scored.sortByDescending { it.second }

        // Take up to top-K moves while never gifting a forced mate when a safe alternative exists
        val topBest = scored.first().second
        val pool = scored.take(difficulty.topKSoftmax).filter { (_, s) ->
            topBest > MATE_THRESHOLD && s > MATE_THRESHOLD ||
                (topBest <= MATE_THRESHOLD && s > -MATE_THRESHOLD) ||
                s == topBest
        }.ifEmpty { listOf(scored.first()) }

        val maxS = pool.maxOf { it.second }.toDouble()
        val temp = difficulty.softmaxTemperatureCp.coerceAtLeast(10.0)
        val weights = DoubleArray(pool.size) { idx ->
            exp(((pool[idx].second.toDouble() - maxS) / temp).coerceIn(-20.0, 0.0))
        }
        val total = weights.sum()
        var r = Random().nextDouble() * total
        var chosen = pool.first()
        for (i in pool.indices) {
            r -= weights[i]
            if (r <= 0.0) {
                chosen = pool[i]
                break
            }
        }

        // Seed PV move for clean extractPvSan
        state.tt.put(board.zobristKey, targetDepth, chosen.second, TT_EXACT, packMove(chosen.first))
        return buildResult(safeFen, chosen.first, chosen.second, whiteToMove, targetDepth, state, startNanos)
    }

    private fun searchRoot(
        board: Board,
        legal: List<Move>,
        depth: Int,
        alphaInit: Int,
        beta: Int,
        state: SearchState,
        preferredPacked: Int
    ): Pair<Int, Move?> {
        val count = legal.size
        val sideIdx = if (board.sideToMove == Side.WHITE) 0 else 1
        val scores = IntArray(count)
        for (i in 0 until count) {
            scores[i] = scoreMove(board, legal[i], preferredPacked, ply = 0, sideIdx = sideIdx, state = state)
        }
        val order = IntArray(count) { it }

        var alpha = alphaInit
        var bestMove: Move? = null
        var bestPacked = 0
        var bestScore = -INF

        for (idx in 0 until count) {
            val move = legal[pickNextIndex(order, scores, idx, count)]
            state.checkLimits()
            if (state.stopped && depth > 1) break
            if (!runCatching { board.doMove(move) }.getOrDefault(false)) continue
            state.pathHashes[1] = board.zobristKey

            val score: Int
            if (idx == 0) {
                score = -negamax(board, depth - 1, -beta, -alpha, ply = 1, state = state)
            } else {
                var scout = -negamax(board, depth - 1, -alpha - 1, -alpha, ply = 1, state = state)
                if (scout > alpha && scout < beta && !state.stopped) {
                    scout = -negamax(board, depth - 1, -beta, -alpha, ply = 1, state = state)
                }
                score = scout
            }
            board.undoMove()

            if (state.stopped && depth > 1) break

            if (score > bestScore) {
                bestScore = score
                bestMove = move
                bestPacked = packMove(move)
            }
            if (score > alpha) {
                alpha = score
            }
            if (alpha >= beta) break
        }

        if (bestMove != null && !state.stopped && bestScore > alphaInit && bestScore < beta) {
            state.tt.put(board.zobristKey, depth, ttScoreToTable(bestScore, 0), TT_EXACT, bestPacked)
        }
        return bestScore to bestMove
    }

    private fun negamax(
        board: Board,
        depthRemaining: Int,
        alphaInit: Int,
        betaInit: Int,
        ply: Int,
        state: SearchState
    ): Int {
        state.nodes++
        state.checkLimits()
        if (state.stopped) return 0

        if (ply >= MAX_PLY) return ChessEvaluator.evaluate(board)

        // Terminal & draw checks strictly BEFORE depth cutoff
        val inCheck = board.isKingAttacked
        if (board.isInsufficientMaterial || board.halfMoveCounter >= 100) return 0
        val hash = board.zobristKey
        if (state.isRepetition(hash, ply)) return 0

        // Check extension keeps tactical checks accurate
        val effectiveDepth = if (inCheck && depthRemaining == 0 && ply < MAX_PLY - 2) 1 else depthRemaining
        if (effectiveDepth <= 0) {
            return quiescence(board, alphaInit, betaInit, ply, qDepth = 0, state = state)
        }

        val isPvNode = (betaInit - alphaInit) > 1
        val origAlpha = alphaInit
        var alpha = alphaInit
        var beta = betaInit

        // Probe Zobrist TT
        val ttIdx = hash.toInt() and state.tt.mask
        var ttMovePacked = 0
        if (state.tt.flags[ttIdx] != TT_EMPTY && state.tt.keys[ttIdx] == hash) {
            ttMovePacked = state.tt.moves[ttIdx]
            if (!isPvNode && state.tt.depths[ttIdx].toInt() >= effectiveDepth) {
                val ttScore = ttScoreFromTable(state.tt.scores[ttIdx], ply)
                when (state.tt.flags[ttIdx]) {
                    TT_EXACT -> return ttScore
                    TT_LOWER -> if (ttScore > alpha) alpha = ttScore
                    TT_UPPER -> if (ttScore < beta) beta = ttScore
                }
                if (alpha >= beta) return ttScore
            }
        }

        // Checkmate / stalemate terminal check strictly BEFORE any pruning or cutoff
        val legal = runCatching { board.legalMoves() }.getOrElse { emptyList() }
        val count = legal.size
        if (count == 0) {
            return if (inCheck) -MATE_SCORE + ply else 0
        }

        // Reverse Futility Pruning in non-PV quiet nodes (safe now that stalemate/mate are ruled out)
        if (!isPvNode && !inCheck && effectiveDepth <= 2 && abs(beta) < MATE_THRESHOLD) {
            val staticEval = ChessEvaluator.evaluate(board)
            val margin = if (effectiveDepth == 1) 125 else 290
            if (staticEval - margin >= beta) return staticEval
        }

        val sideIdx = if (board.sideToMove == Side.WHITE) 0 else 1
        val scores = IntArray(count)
        for (i in 0 until count) {
            scores[i] = scoreMove(board, legal[i], ttMovePacked, ply, sideIdx, state)
        }
        val order = IntArray(count) { it }

        var bestScore = -INF
        var bestPacked = 0
        var legalMovesSearched = 0

        for (idx in 0 until count) {
            val move = legal[pickNextIndex(order, scores, idx, count)]
            val packed = packMove(move)
            val movingPiece = board.getPiece(move.from)
            val victimPiece = board.getPiece(move.to)
            val isEp = victimPiece == Piece.NONE &&
                movingPiece.pieceType == PieceType.PAWN &&
                move.from.name[0] != move.to.name[0]
            val isCaptureOrPromo = victimPiece != Piece.NONE || isEp || move.promotion != Piece.NONE

            if (!runCatching { board.doMove(move) }.getOrDefault(false)) continue
            state.pathHashes[ply + 1] = board.zobristKey
            val givesCheck = board.isKingAttacked

            val score: Int
            if (legalMovesSearched == 0) {
                score = -negamax(board, effectiveDepth - 1, -beta, -alpha, ply + 1, state)
            } else {
                val canReduce = effectiveDepth >= 3 &&
                    legalMovesSearched >= 4 &&
                    !inCheck &&
                    !givesCheck &&
                    !isCaptureOrPromo &&
                    !isKiller(ply, packed, state)
                val reduction = if (canReduce) {
                    if (effectiveDepth >= 5 && legalMovesSearched >= 10) 2 else 1
                } else {
                    0
                }
                var scout = -negamax(board, effectiveDepth - 1 - reduction, -alpha - 1, -alpha, ply + 1, state)
                if (reduction > 0 && scout > alpha && !state.stopped) {
                    scout = -negamax(board, effectiveDepth - 1, -alpha - 1, -alpha, ply + 1, state)
                }
                if (scout > alpha && scout < beta && !state.stopped) {
                    scout = -negamax(board, effectiveDepth - 1, -beta, -alpha, ply + 1, state)
                }
                score = scout
            }

            board.undoMove()
            if (state.stopped) return 0
            legalMovesSearched++

            if (score > bestScore) {
                bestScore = score
                bestPacked = packed
            }
            if (score > alpha) {
                alpha = score
            }
            if (alpha >= beta) {
                if (!isCaptureOrPromo) {
                    state.recordKiller(ply, packed)
                    state.recordHistory(sideIdx, packed, effectiveDepth)
                }
                break
            }
        }

        val flag = when {
            bestScore <= origAlpha -> TT_UPPER
            bestScore >= beta -> TT_LOWER
            else -> TT_EXACT
        }
        state.tt.put(hash, effectiveDepth, ttScoreToTable(bestScore, ply), flag, bestPacked)
        return bestScore
    }

    /**
     * Quiescence search covering captures, promotions, and checks (up to [MAX_CHECK_Q_DEPTH])
     * with stand-pat cutoff and delta pruning.
     */
    private fun quiescence(
        board: Board,
        alphaInit: Int,
        beta: Int,
        ply: Int,
        qDepth: Int,
        state: SearchState
    ): Int {
        state.nodes++
        state.checkLimits()
        if (state.stopped) return 0

        if (board.isInsufficientMaterial || board.halfMoveCounter >= 100) return 0
        val inCheck = board.isKingAttacked
        val legal = runCatching { board.legalMoves() }.getOrElse { emptyList() }
        // Terminal check strictly before stand-pat so winning stalemate lines evaluate to 0
        if (legal.isEmpty()) {
            return if (inCheck) -MATE_SCORE + ply else 0
        }

        var alpha = alphaInit
        val standPat = if (inCheck) -INF else ChessEvaluator.evaluate(board)
        if (!inCheck) {
            if (qDepth >= MAX_QUIESCENCE_DEPTH || ply >= MAX_PLY) return standPat
            if (standPat >= beta) return beta
            if (standPat > alpha) alpha = standPat
        } else if (ply >= MAX_PLY || qDepth >= MAX_QUIESCENCE_DEPTH + 4) {
            return ChessEvaluator.evaluate(board)
        }

        val sideIdx = if (board.sideToMove == Side.WHITE) 0 else 1
        val candidates: ArrayList<Move>
        if (inCheck) {
            candidates = ArrayList(legal)
        } else {
            val allowQuietChecks = qDepth < MAX_CHECK_Q_DEPTH
            candidates = ArrayList(legal.size)
            for (m in legal) {
                val victim = board.getPiece(m.to)
                val isEp = victim == Piece.NONE &&
                    board.getPiece(m.from).pieceType == PieceType.PAWN &&
                    m.from.name[0] != m.to.name[0]
                val isPromo = m.promotion != Piece.NONE
                if (victim != Piece.NONE || isEp || isPromo) {
                    if (!isPromo) {
                        val gain = if (isEp) 100 else mvvValue(victim.pieceType)
                        if (standPat + gain + 200 < alpha) continue
                    }
                    candidates.add(m)
                } else if (allowQuietChecks) {
                    if (runCatching { board.doMove(m) }.getOrDefault(false)) {
                        val checksEnemy = board.isKingAttacked
                        board.undoMove()
                        if (checksEnemy) {
                            candidates.add(m)
                        }
                    }
                }
            }
            if (candidates.isEmpty()) return standPat
        }

        val count = candidates.size
        val scores = IntArray(count)
        for (i in 0 until count) {
            scores[i] = scoreMove(board, candidates[i], ttMovePacked = 0, ply = ply, sideIdx = sideIdx, state = state)
        }
        val order = IntArray(count) { it }

        for (idx in 0 until count) {
            val move = candidates[pickNextIndex(order, scores, idx, count)]
            if (!runCatching { board.doMove(move) }.getOrDefault(false)) continue
            val score = -quiescence(board, -beta, -alpha, ply + 1, qDepth + 1, state)
            board.undoMove()
            if (state.stopped) return 0
            if (score >= beta) return beta
            if (score > alpha) alpha = score
        }
        return alpha
    }

    /**
     * Move ordering:
     * 1. TT / PV move (`1_000_000`)
     * 2. MVV-LVA captures (`200_000 + victim*16 - attacker`)
     * 3. Promotions — Queen first (`150_000 + promoValue`)
     * 4. 2 Killers per ply (`90_000` / `80_000`)
     * 5. History Heuristic `[side][from][to]`
     */
    private fun scoreMove(
        board: Board,
        move: Move,
        ttMovePacked: Int,
        ply: Int,
        sideIdx: Int,
        state: SearchState
    ): Int {
        val packed = packMove(move)
        if (ttMovePacked != 0 && packed == ttMovePacked) return 1_000_000

        var score = 0
        val moving = board.getPiece(move.from)
        val victim = board.getPiece(move.to)
        if (victim != Piece.NONE) {
            score += 200_000 + mvvValue(victim.pieceType) * 16 - mvvValue(moving.pieceType)
        } else if (moving.pieceType == PieceType.PAWN && move.from.name[0] != move.to.name[0]) {
            // En passant capture
            score += 200_000 + 100 * 16 - 100
        }

        if (move.promotion != Piece.NONE) {
            // Queen promotion ranked strictly first
            score += 150_000 + mvvValue(move.promotion.pieceType)
        }

        if (score == 0 && ply in state.killers.indices) {
            val row = state.killers[ply]
            if (row[0] == packed) score = 90_000
            else if (row[1] == packed) score = 80_000
        }

        if (score == 0) {
            score = state.getHistory(sideIdx, packed)
        }
        return score
    }

    private fun pickNextIndex(order: IntArray, scores: IntArray, idx: Int, count: Int): Int {
        var bestPos = idx
        var bestScore = scores[order[idx]]
        for (j in (idx + 1) until count) {
            val s = scores[order[j]]
            if (s > bestScore) {
                bestScore = s
                bestPos = j
            }
        }
        if (bestPos != idx) {
            val tmp = order[idx]
            order[idx] = order[bestPos]
            order[bestPos] = tmp
        }
        return order[idx]
    }

    private fun isKiller(ply: Int, packed: Int, state: SearchState): Boolean {
        if (ply !in state.killers.indices) return false
        val row = state.killers[ply]
        return row[0] == packed || row[1] == packed
    }

    private fun mvvValue(pt: PieceType?): Int = when (pt) {
        PieceType.PAWN -> 100
        PieceType.KNIGHT -> 320
        PieceType.BISHOP -> 335
        PieceType.ROOK -> 500
        PieceType.QUEEN -> 950
        PieceType.KING -> 20_000
        else -> 0
    }

    private fun promoCode(pt: PieceType?): Int = when (pt) {
        PieceType.QUEEN -> 1
        PieceType.ROOK -> 2
        PieceType.BISHOP -> 3
        PieceType.KNIGHT -> 4
        else -> 0
    }

    private fun promoSuffix(code: Int): String = when (code) {
        1 -> "q"
        2 -> "r"
        3 -> "b"
        4 -> "n"
        else -> ""
    }

    private fun packMove(move: Move): Int {
        val f = SQ_TO_IDX[move.from.ordinal]
        val t = SQ_TO_IDX[move.to.ordinal]
        if (f !in 0..63 || t !in 0..63) return 0
        return (f shl 12) or (t shl 6) or promoCode(move.promotion.pieceType)
    }

    private fun moveToUci(move: Move): String {
        val suffix = promoSuffix(promoCode(move.promotion.pieceType))
        return "${move.from.name.lowercase()}${move.to.name.lowercase()}$suffix"
    }

    private fun ttScoreToTable(score: Int, ply: Int): Int = when {
        score > MATE_THRESHOLD -> score + ply
        score < -MATE_THRESHOLD -> score - ply
        else -> score
    }

    private fun ttScoreFromTable(score: Int, ply: Int): Int = when {
        score > MATE_THRESHOLD -> score - ply
        score < -MATE_THRESHOLD -> score + ply
        else -> score
    }

    private fun buildResult(
        safeFen: String,
        bestMove: Move,
        bestScoreStm: Int,
        whiteToMove: Boolean,
        depth: Int,
        state: SearchState,
        startNanos: Long
    ): ChessAiResult {
        val uci = moveToUci(bestMove)
        val from = uci.substring(0, 2)
        val to = uci.substring(2, 4)
        val promo = if (uci.length >= 5) uci.substring(4, 5) else null

        val pvSan = extractPvSan(safeFen, uci, state.tt, maxPlies = 6)
        val san = pvSan.firstOrNull().orEmpty().ifBlank {
            ChessEngineHelper.applyMove(safeFen, emptyList(), from, to, promo)?.san ?: uci
        }

        val whiteScore = if (whiteToMove) bestScoreStm else -bestScoreStm
        val mateIn = if (abs(whiteScore) > MATE_THRESHOLD) {
            val pliesToMate = (MATE_SCORE - abs(whiteScore)).coerceAtLeast(1)
            val fullMoves = (pliesToMate + 1) / 2
            if (whiteScore > 0) fullMoves else -fullMoves
        } else {
            null
        }
        val cpWhite = if (mateIn != null) {
            if (mateIn > 0) MATE_SCORE - abs(mateIn) else -MATE_SCORE + abs(mateIn)
        } else {
            whiteScore
        }
        val cpStm = if (whiteToMove) cpWhite else -cpWhite
        val elapsedMs = ((System.nanoTime() - startNanos) / 1_000_000L).coerceAtLeast(0L)

        return ChessAiResult(
            uci = uci,
            fromSquare = from,
            toSquare = to,
            promotion = promo,
            san = san,
            scoreCpWhite = cpWhite,
            scoreCpSideToMove = cpStm,
            mateIn = mateIn,
            depth = depth,
            nodes = state.nodes,
            pvSan = pvSan,
            fromOpeningBook = false,
            elapsedMs = elapsedMs
        )
    }

    private fun extractPvSan(
        startFen: String,
        firstMoveUci: String,
        tt: TranspositionTable,
        maxPlies: Int
    ): List<String> {
        val out = ArrayList<String>(maxPlies)
        var curFen = startFen
        var curUci = firstMoveUci
        val seenKeys = HashSet<String>()
        val tempBoard = Board()

        for (step in 0 until maxPlies) {
            if (curUci.length < 4) break
            val key = ChessEngineHelper.positionKey(curFen)
            if (!seenKeys.add(key)) break
            val from = curUci.substring(0, 2)
            val to = curUci.substring(2, 4)
            val promo = if (curUci.length >= 5) curUci.substring(4, 5) else null
            val res = ChessEngineHelper.applyMove(curFen, emptyList(), from, to, promo) ?: break
            out.add(res.san)
            curFen = res.newFen
            if (res.gameOutcome != ChessEngineHelper.OUTCOME_ONGOING) break
            if (runCatching { tempBoard.loadFromFen(curFen) }.isFailure) break
            val packed = tt.probeMove(tempBoard.zobristKey)
            if (packed == 0) break
            val fIdx = (packed ushr 12) and 63
            val tIdx = (packed ushr 6) and 63
            val pCode = packed and 7
            val fFile = ('a' + (fIdx % 8))
            val fRank = ('8' - (fIdx / 8))
            val tFile = ('a' + (tIdx % 8))
            val tRank = ('8' - (tIdx / 8))
            curUci = "$fFile$fRank$tFile$tRank${promoSuffix(pCode)}"
        }
        return out
    }
}
