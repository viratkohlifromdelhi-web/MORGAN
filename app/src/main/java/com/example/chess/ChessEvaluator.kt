package com.example.chess

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Immutable evaluation result for a chess position, normalized from White's point of view.
 * Positive `cpWhite` / positive `mateIn` means White is better.
 */
data class PositionEval(
    val cpWhite: Int,
    val mateIn: Int? = null,
    val bestMoveUci: String = "",
    val bestMoveSan: String = "",
    val pvSan: List<String> = emptyList(),
    val depth: Int = 0,
    val nodes: Long = 0L,
    val source: String = "Local PeSTO"
) {
    /** Formatted evaluation badge like "+1.42", "-0.35", "0.00", "M3", or "-M2". */
    fun formatEval(): String {
        val m = mateIn
        if (m != null && m != 0) {
            return if (m > 0) "M$m" else "-M${abs(m)}"
        }
        val pawns = cpWhite / 100.0
        return when {
            abs(cpWhite) < 5 -> "0.00"
            cpWhite > 0 -> String.format(java.util.Locale.US, "+%.2f", pawns)
            else -> String.format(java.util.Locale.US, "%.2f", pawns)
        }
    }

    /** Normalized score capped for win-probability math. */
    fun effectiveCpForWinPct(): Int {
        val m = mateIn
        return if (m != null && m != 0) {
            if (m > 0) 10_000 - (abs(m).coerceAtMost(99) * 10)
            else -10_000 + (abs(m).coerceAtMost(99) * 10)
        } else {
            cpWhite.coerceIn(-4_000, 4_000)
        }
    }
}

/**
 * Pure-Kotlin tactical chess evaluator & search engine built on `kchesslib`:
 * - Tapered **PeSTO** evaluation (Ronald Friederich's MG/EG piece values & 64-square PSTs)
 *   augmented with bishop-pair, passed-pawn, open-file rook, and endgame material bonuses.
 * - Iterative-deepening **Negamax Alpha-Beta Search** with **Quiescence Search**,
 *   **MVV-LVA** capture ordering, **Killer Moves**, **History Heuristic**, **Check Extensions**,
 *   and a bounded **Transposition Table**.
 */
object ChessEvaluator {
    const val SOURCE_LOCAL = "Local PeSTO"
    const val MATE_SCORE = 30_000
    private const val MATE_THRESHOLD = 28_000
    private const val INF = 1_000_000
    private const val MAX_TT_ENTRIES = 65_536
    private const val MAX_QUIESCENCE_DEPTH = 6
    private const val MAX_SEARCH_PLY = 32

    private const val TT_EXACT = 0
    private const val TT_LOWER = 1
    private const val TT_UPPER = 2

    // Exact PeSTO base material values (Pawn, Knight, Bishop, Rook, Queen, King)
    private val MG_VALUE = intArrayOf(82, 337, 365, 477, 1025, 0)
    private val EG_VALUE = intArrayOf(94, 281, 297, 512, 936, 0)

    // Standard game phase weights (Knight=1, Bishop=1, Rook=2, Queen=4, max total=24)
    private val PHASE_INC = intArrayOf(0, 1, 1, 2, 4, 0)

    // Published PeSTO 64-square PSTs oriented a8..h1 (index 0 = a8, index 63 = h1) from White's POV
    private val MG_PAWN_TABLE = intArrayOf(
          0,   0,   0,   0,   0,   0,   0,   0,
         98, 134,  61,  95,  68, 126,  34, -11,
         -6,   7,  26,  31,  65,  56,  25, -20,
        -14,  13,   6,  21,  23,  12,  17, -23,
        -27,  -2,  -5,  12,  17,   6,  10, -25,
        -26,  -4,  -4, -10,   3,   3,  33, -12,
        -35,  -1, -20, -23, -15,  24,  38, -22,
          0,   0,   0,   0,   0,   0,   0,   0
    )

    private val EG_PAWN_TABLE = intArrayOf(
          0,   0,   0,   0,   0,   0,   0,   0,
        178, 173, 158, 134, 147, 132, 165, 187,
         94, 100,  85,  67,  56,  53,  82,  84,
         32,  24,  13,   5,  -2,   4,  17,  17,
         13,   9,  -3,  -7,  -7,  -8,   3,  -1,
          4,   7,  -6,   1,   0,  -5,  -1,  -8,
         13,   8,   8,  10,  13,   0,   2,  -7,
          0,   0,   0,   0,   0,   0,   0,   0
    )

    private val MG_KNIGHT_TABLE = intArrayOf(
        -167, -89, -34, -49,  61, -97, -15, -107,
         -73, -41,  72,  36,  23,  62,   7,  -17,
         -47,  60,  37,  65,  84, 129,  73,   44,
          -9,  17,  19,  53,  37,  69,  18,   22,
         -13,   4,  16,  13,  28,  19,  21,   -8,
         -23,  -9,  12,  10,  19,  17,  25,  -16,
         -29, -53, -12,  -3,  -1,  18, -14,  -19,
        -105, -21, -58, -33, -17, -28, -19,  -23
    )

    private val EG_KNIGHT_TABLE = intArrayOf(
        -58, -38, -13, -28, -31, -27, -63, -99,
        -25,  -8, -25,  -2,  -9, -25, -24, -52,
        -24, -20,  10,   9,  -1,  -9, -19, -41,
        -17,   3,  22,  22,  22,  11,   8, -18,
        -18,  -6,  16,  25,  16,  17,   4, -18,
        -23,  -3,  -1,  15,  10,  -3, -20, -22,
        -42, -20, -10,  -5,  -2, -20, -23, -44,
        -29, -51, -23, -15, -22, -18, -50, -64
    )

    private val MG_BISHOP_TABLE = intArrayOf(
        -29,   4, -82, -37, -25, -42,   7,  -8,
        -26,  16, -18, -13,  30,  59,  18, -47,
        -16,  37,  43,  40,  35,  50,  37,  -2,
         -4,   5,  19,  50,  37,  37,   7,  -2,
         -6,  13,  13,  26,  34,  12,  10,   4,
          0,  15,  15,  15,  14,  27,  18,  10,
          4,  15,  16,   0,   7,  21,  33,   1,
        -33,  -3, -14, -21, -13, -12, -39, -21
    )

    private val EG_BISHOP_TABLE = intArrayOf(
        -14, -21, -11,  -8,  -7,  -9, -17, -24,
         -8,  -4,   7, -12,  -3, -13,  -4, -14,
          2,  -8,   0,  -1,  -2,   6,   0,   4,
         -3,   9,  12,   9,  14,  10,   3,   2,
         -6,   3,  13,  19,   7,  10,  -3,  -9,
        -12,  -3,   8,  10,  13,   3,  -7, -15,
        -14, -18,  -7,  -1,   4,  -9, -15, -27,
        -23,  -9, -23,  -5,  -9, -16,  -5, -17
    )

    private val MG_ROOK_TABLE = intArrayOf(
         32,  42,  32,  51,  63,   9,  31,  43,
         27,  32,  58,  62,  80,  67,  26,  44,
         -5,  19,  26,  36,  17,  45,  61,  16,
        -24, -11,   7,  26,  24,  35,  -8, -20,
        -36, -26, -12,  -1,   9,  -7,   6, -23,
        -45, -25, -16, -17,   3,   0,  -5, -33,
        -44, -16, -20,  -9,  -1,  11,  -6, -71,
        -19, -13,   1,  17,  16,   7, -37, -26
    )

    private val EG_ROOK_TABLE = intArrayOf(
        13, 10, 18, 15, 12,  12,   8,   5,
        11, 13, 13, 11, -3,   3,   8,   3,
         7,  7,  7,  5,  4,  -3,  -5,  -3,
         4,  3, 13,  1,  2,   1,  -1,   2,
         3,  5,  8,  4, -5,  -6,  -8, -11,
        -4,  0, -5, -1, -7, -12,  -8, -16,
        -6, -6,  0,  2, -9,  -9, -11,  -3,
        -9,  2,  3, -1, -5, -13,   4, -20
    )

    private val MG_QUEEN_TABLE = intArrayOf(
        -28,   0,  29,  12,  59,  44,  43,  45,
        -24, -39,  -5,   1, -16,  57,  28,  54,
        -13, -17,   7,   8,  29,  56,  47,  57,
        -27, -27, -16, -16,  -1,  17,  -2,   1,
         -9, -26,  -9, -10,  -2,  -4,   3,  -3,
        -14,   2, -11,  -2,  -5,   2,  14,   5,
        -35,  -8,  11,   2,   8,  15,  -3,   1,
         -1, -18,  -9,  10, -15, -25, -31, -50
    )

    private val EG_QUEEN_TABLE = intArrayOf(
         -9,  22,  22,  27,  27,  19,  10,  20,
        -17,  20,  32,  41,  58,  25,  30,   0,
        -20,   6,   9,  49,  47,  35,  19,   9,
          3,  22,  24,  45,  57,  40,  57,  36,
        -18,  28,  19,  47,  31,  34,  39,  23,
        -16, -27,  15,   6,   9,  17,  10,   5,
        -22, -23, -30, -16, -16, -23, -36, -32,
        -33, -28, -22, -43,  -5, -32, -20, -41
    )

    private val MG_KING_TABLE = intArrayOf(
        -65,  23,  16, -15, -56, -34,   2,  13,
         29,  -1, -20,  -7,  -8,  -4, -38, -29,
         -9,  24,   2, -16, -20,   6,  22, -22,
        -17, -20, -12, -27, -30, -25, -14, -36,
        -49,  -1, -27, -39, -46, -44, -33, -51,
        -14, -14, -22, -46, -44, -30, -15, -27,
          1,   7,  -8, -64, -43, -16,   9,   8,
        -15,  36,  12, -54,   8, -28,  24,  14
    )

    private val EG_KING_TABLE = intArrayOf(
        -74, -35, -18, -18, -11,  15,   4, -17,
        -12,  17,  14,  17,  17,  38,  23,  11,
         10,  17,  23,  15,  20,  45,  44,  13,
         -8,  22,  24,  27,  26,  33,  26,   3,
        -18,  -4,  21,  24,  27,  23,   9, -11,
        -19,  -3,  11,  21,  23,  16,   7,  -9,
        -27, -11,   4,  13,  14,   4,  -5, -17,
        -53, -34, -21, -11, -28, -14, -24, -43
    )

    private val MG_TABLES = arrayOf(
        MG_PAWN_TABLE, MG_KNIGHT_TABLE, MG_BISHOP_TABLE, MG_ROOK_TABLE, MG_QUEEN_TABLE, MG_KING_TABLE
    )
    private val EG_TABLES = arrayOf(
        EG_PAWN_TABLE, EG_KNIGHT_TABLE, EG_BISHOP_TABLE, EG_ROOK_TABLE, EG_QUEEN_TABLE, EG_KING_TABLE
    )

    // Pre-indexed a8..h1 square coordinates keyed by kchesslib Square.ordinal (immune to enum order)
    private val SQ_TO_WHITE_PST_IDX = IntArray(Square.entries.size) { -1 }
    private val SQ_TO_BLACK_PST_IDX = IntArray(Square.entries.size) { -1 }
    private val SQ_FILE = IntArray(Square.entries.size) { -1 }
    private val SQ_RANK = IntArray(Square.entries.size) { -1 }

    // Pre-merged piece+square score tables: [side 0=W,1=B][pieceType 0..5][squareOrdinal]
    private val MG_COMBINED = Array(2) { Array(6) { IntArray(Square.entries.size) } }
    private val EG_COMBINED = Array(2) { Array(6) { IntArray(Square.entries.size) } }

    private val ALL_REAL_SQUARES: Array<Square>

    init {
        val list = ArrayList<Square>(64)
        for (sq in Square.entries) {
            if (sq == Square.NONE || sq.name.length != 2) continue
            list.add(sq)
            val file = sq.name[0] - 'A' // 0..7
            val rank = sq.name[1] - '1' // 0..7 (0=rank 1, 7=rank 8)
            val whiteIdx = (7 - rank) * 8 + file // 0=a8, 63=h1
            val blackIdx = rank * 8 + file       // vertically mirrored
            SQ_FILE[sq.ordinal] = file
            SQ_RANK[sq.ordinal] = rank
            SQ_TO_WHITE_PST_IDX[sq.ordinal] = whiteIdx
            SQ_TO_BLACK_PST_IDX[sq.ordinal] = blackIdx
            for (pt in 0..5) {
                MG_COMBINED[0][pt][sq.ordinal] = MG_VALUE[pt] + MG_TABLES[pt][whiteIdx]
                EG_COMBINED[0][pt][sq.ordinal] = EG_VALUE[pt] + EG_TABLES[pt][whiteIdx]
                MG_COMBINED[1][pt][sq.ordinal] = MG_VALUE[pt] + MG_TABLES[pt][blackIdx]
                EG_COMBINED[1][pt][sq.ordinal] = EG_VALUE[pt] + EG_TABLES[pt][blackIdx]
            }
        }
        ALL_REAL_SQUARES = list.toTypedArray()
    }

    private fun pieceTypeIndex(pt: PieceType?): Int = when (pt) {
        PieceType.PAWN -> 0
        PieceType.KNIGHT -> 1
        PieceType.BISHOP -> 2
        PieceType.ROOK -> 3
        PieceType.QUEEN -> 4
        PieceType.KING -> 5
        else -> -1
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

    /**
     * Static PeSTO tapered evaluation + lightweight structural bonuses.
     * Returned score is in centipawns from the **side to move's** perspective (for Negamax).
     */
    fun evaluateStatic(board: Board): Int {
        var mgWhite = 0
        var mgBlack = 0
        var egWhite = 0
        var egBlack = 0
        var phase = 0
        var whiteBishops = 0
        var blackBishops = 0

        val whitePawnFiles = IntArray(8)
        val blackPawnFiles = IntArray(8)
        val whiteRookFiles = IntArray(8)
        val blackRookFiles = IntArray(8)

        // Track max/min pawn rank per file for fast passed-pawn bonus
        val whitePawnMaxRank = IntArray(8) { -1 }
        val blackPawnMinRank = IntArray(8) { 8 }

        for (sq in ALL_REAL_SQUARES) {
            val piece = board.getPiece(sq)
            if (piece == Piece.NONE) continue
            val pt = pieceTypeIndex(piece.pieceType)
            if (pt < 0) continue
            val ord = sq.ordinal
            val file = SQ_FILE[ord]
            val rank = SQ_RANK[ord]
            phase += PHASE_INC[pt]

            if (piece.pieceSide == Side.WHITE) {
                mgWhite += MG_COMBINED[0][pt][ord]
                egWhite += EG_COMBINED[0][pt][ord]
                when (pt) {
                    0 -> {
                        whitePawnFiles[file]++
                        if (rank > whitePawnMaxRank[file]) whitePawnMaxRank[file] = rank
                    }
                    2 -> whiteBishops++
                    3 -> whiteRookFiles[file]++
                }
            } else {
                mgBlack += MG_COMBINED[1][pt][ord]
                egBlack += EG_COMBINED[1][pt][ord]
                when (pt) {
                    0 -> {
                        blackPawnFiles[file]++
                        if (rank < blackPawnMinRank[file]) blackPawnMinRank[file] = rank
                    }
                    2 -> blackBishops++
                    3 -> blackRookFiles[file]++
                }
            }
        }

        // Bishop pair bonus
        if (whiteBishops >= 2) {
            mgWhite += 30
            egWhite += 45
        }
        if (blackBishops >= 2) {
            mgBlack += 30
            egBlack += 45
        }

        // Doubled pawns penalty, open/semi-open file rook bonus, passed pawn bonus
        for (f in 0..7) {
            if (whitePawnFiles[f] > 1) {
                val p = (whitePawnFiles[f] - 1) * 12
                mgWhite -= p
                egWhite -= p + 6
            }
            if (blackPawnFiles[f] > 1) {
                val p = (blackPawnFiles[f] - 1) * 12
                mgBlack -= p
                egBlack -= p + 6
            }
            if (whiteRookFiles[f] > 0) {
                if (whitePawnFiles[f] == 0) {
                    val bonus = if (blackPawnFiles[f] == 0) 24 else 12
                    mgWhite += bonus * whiteRookFiles[f]
                    egWhite += (bonus / 2) * whiteRookFiles[f]
                }
            }
            if (blackRookFiles[f] > 0) {
                if (blackPawnFiles[f] == 0) {
                    val bonus = if (whitePawnFiles[f] == 0) 24 else 12
                    mgBlack += bonus * blackRookFiles[f]
                    egBlack += (bonus / 2) * blackRookFiles[f]
                }
            }
            // Passed pawn check
            val wRank = whitePawnMaxRank[f]
            if (wRank in 1..6) {
                var blocked = false
                val startF = max(0, f - 1)
                val endF = min(7, f + 1)
                for (ef in startF..endF) {
                    if (blackPawnMinRank[ef] <= 7 && blackPawnMinRank[ef] > wRank) {
                        blocked = true
                        break
                    }
                }
                if (!blocked) {
                    val advBonus = PASSED_PAWN_BONUS[wRank]
                    mgWhite += advBonus / 2
                    egWhite += advBonus
                }
            }
            val bRank = blackPawnMinRank[f]
            if (bRank in 1..6) {
                var blocked = false
                val startF = max(0, f - 1)
                val endF = min(7, f + 1)
                for (ef in startF..endF) {
                    if (whitePawnMaxRank[ef] >= 0 && whitePawnMaxRank[ef] < bRank) {
                        blocked = true
                        break
                    }
                }
                if (!blocked) {
                    val advBonus = PASSED_PAWN_BONUS[7 - bRank]
                    mgBlack += advBonus / 2
                    egBlack += advBonus
                }
            }
        }

        val mgPhase = min(phase, 24)
        val egPhase = 24 - mgPhase
        val mgScore = mgWhite - mgBlack
        val egScore = egWhite - egBlack
        var whiteEval = (mgScore * mgPhase + egScore * egPhase) / 24

        // Small tempo bonus
        whiteEval += if (board.sideToMove == Side.WHITE) 10 else -10

        return if (board.sideToMove == Side.WHITE) whiteEval else -whiteEval
    }

    private val PASSED_PAWN_BONUS = intArrayOf(0, 10, 16, 28, 52, 92, 150, 0)

    /**
     * Static evaluation strictly from White's perspective (zero search).
     */
    fun evaluateStaticWhite(fen: String): Int {
        val board = Board()
        runCatching { board.loadFromFen(fen.ifBlank { ChessEngineHelper.INITIAL_FEN }) }
            .onFailure { board.loadFromFen(ChessEngineHelper.INITIAL_FEN) }
        val stmScore = evaluateStatic(board)
        return if (board.sideToMove == Side.WHITE) stmScore else -stmScore
    }

    private class TTEntry(
        val depth: Int,
        val score: Int,
        val flag: Int,
        val bestMoveUci: String
    )

    private class SearchContext(
        val deadlineNanos: Long
    ) {
        val tt = HashMap<Long, TTEntry>(8_192)
        val killers = Array(MAX_SEARCH_PLY + 4) { arrayOfNulls<String>(2) }
        val history = IntArray(64 * 64)
        var nodes: Long = 0L
        var stopped: Boolean = false

        fun checkTime() {
            if ((nodes and 1023L) == 0L && System.nanoTime() >= deadlineNanos) {
                stopped = true
            }
        }

        fun recordKiller(ply: Int, uci: String) {
            if (ply !in killers.indices) return
            val row = killers[ply]
            if (row[0] != uci) {
                row[1] = row[0]
                row[0] = uci
            }
        }

        fun putTT(hash: Long, depth: Int, score: Int, flag: Int, bestMoveUci: String) {
            if (tt.size >= MAX_TT_ENTRIES) {
                tt.clear()
            }
            val prev = tt[hash]
            if (prev == null || depth >= prev.depth) {
                tt[hash] = TTEntry(depth, score, flag, bestMoveUci)
            }
        }
    }

    /**
     * Full iterative-deepening Negamax Alpha-Beta search with Quiescence search.
     *
     * @param fen Target position FEN.
     * @param maxDepth Maximum full search depth (recommended: 2–3 for fast full-game review, 4 for deep local analysis).
     * @param maxTimeMs Soft wall-clock budget per position in milliseconds.
     */
    fun evaluatePosition(
        fen: String,
        maxDepth: Int = 3,
        maxTimeMs: Long = 180L
    ): PositionEval {
        val board = Board()
        val safeFen = fen.trim().ifBlank { ChessEngineHelper.INITIAL_FEN }
        runCatching { board.loadFromFen(safeFen) }
            .onFailure { board.loadFromFen(ChessEngineHelper.INITIAL_FEN) }

        val whiteToMove = board.sideToMove == Side.WHITE

        // Handle terminal positions immediately
        if (board.isMated) {
            val whiteMate = if (whiteToMove) -1 else 1
            return PositionEval(
                cpWhite = if (whiteMate > 0) MATE_SCORE else -MATE_SCORE,
                mateIn = whiteMate,
                depth = 0,
                nodes = 1L,
                source = SOURCE_LOCAL
            )
        }
        if (board.isStaleMate || board.isInsufficientMaterial || board.halfMoveCounter >= 100) {
            return PositionEval(cpWhite = 0, depth = 0, nodes = 1L, source = SOURCE_LOCAL)
        }

        val rootLegal = runCatching { board.legalMoves() }.getOrElse { emptyList() }
        if (rootLegal.isEmpty()) {
            return PositionEval(cpWhite = 0, depth = 0, nodes = 1L, source = SOURCE_LOCAL)
        }

        val ctx = SearchContext(
            deadlineNanos = System.nanoTime() + (maxTimeMs.coerceAtLeast(25L) * 1_000_000L)
        )

        var bestScoreStm = evaluateStatic(board)
        var bestMove: Move = rootLegal.first()
        var bestUci = moveToUci(bestMove)
        var completedDepth = 0

        val clampedDepth = maxDepth.coerceIn(1, 6)
        for (depth in 1..clampedDepth) {
            val iterResult = searchRoot(board, depth, ctx, bestUci)
            if (ctx.stopped && depth > 1) break
            bestScoreStm = iterResult.first
            iterResult.second?.let {
                bestMove = it
                bestUci = moveToUci(it)
            }
            completedDepth = depth
            if (abs(bestScoreStm) > MATE_THRESHOLD) break
            if (System.nanoTime() >= ctx.deadlineNanos) break
        }

        val whiteScore = if (whiteToMove) bestScoreStm else -bestScoreStm
        val mateIn = if (abs(whiteScore) > MATE_THRESHOLD) {
            val pliesToMate = (MATE_SCORE - abs(whiteScore)).coerceAtLeast(1)
            val fullMoves = (pliesToMate + 1) / 2
            if (whiteScore > 0) fullMoves else -fullMoves
        } else {
            null
        }

        val pvSan = extractPvSan(safeFen, bestUci, ctx, maxPlies = 5)
        val bestSan = pvSan.firstOrNull().orEmpty().ifBlank {
            moveToSanSafe(safeFen, bestMove)
        }

        return PositionEval(
            cpWhite = if (mateIn != null) (if (mateIn > 0) MATE_SCORE - abs(mateIn) else -MATE_SCORE + abs(mateIn)) else whiteScore,
            mateIn = mateIn,
            bestMoveUci = bestUci,
            bestMoveSan = bestSan,
            pvSan = pvSan,
            depth = completedDepth,
            nodes = ctx.nodes,
            source = SOURCE_LOCAL
        )
    }

    private fun searchRoot(
        board: Board,
        depth: Int,
        ctx: SearchContext,
        preferredUci: String
    ): Pair<Int, Move?> {
        val legal = runCatching { board.legalMoves() }.getOrElse { return 0 to null }
        val ordered = orderMoves(board, legal, preferredUci, ply = 0, ctx = ctx)
        var alpha = -INF
        val beta = INF
        var bestMove: Move? = ordered.firstOrNull()
        var bestScore = -INF

        for (move in ordered) {
            ctx.checkTime()
            if (ctx.stopped && depth > 1) break
            if (!runCatching { board.doMove(move) }.getOrDefault(false)) continue
            val score = -negamax(board, depth - 1, -beta, -alpha, ply = 1, ctx = ctx)
            board.undoMove()
            if (score > bestScore) {
                bestScore = score
                bestMove = move
            }
            if (score > alpha) {
                alpha = score
            }
        }
        if (bestMove != null && !ctx.stopped) {
            ctx.putTT(board.zobristKey, depth, bestScore, TT_EXACT, moveToUci(bestMove))
        }
        return bestScore to bestMove
    }

    private fun negamax(
        board: Board,
        depthRemaining: Int,
        alphaInit: Int,
        betaInit: Int,
        ply: Int,
        ctx: SearchContext
    ): Int {
        ctx.nodes++
        ctx.checkTime()
        if (ctx.stopped) return 0

        if (ply >= MAX_SEARCH_PLY) return evaluateStatic(board)
        if (board.isInsufficientMaterial || board.halfMoveCounter >= 100) return 0

        val inCheck = board.isKingAttacked
        val effectiveDepth = if (inCheck && depthRemaining == 0 && ply < MAX_SEARCH_PLY - 2) 1 else depthRemaining

        if (effectiveDepth <= 0) {
            return quiescence(board, alphaInit, betaInit, ply, 0, ctx)
        }

        val hash = board.zobristKey
        val origAlpha = alphaInit
        var alpha = alphaInit
        var beta = betaInit
        val ttEntry = ctx.tt[hash]
        var ttMoveUci = ""
        if (ttEntry != null) {
            ttMoveUci = ttEntry.bestMoveUci
            if (ttEntry.depth >= effectiveDepth) {
                val ttScore = ttScoreFromTable(ttEntry.score, ply)
                when (ttEntry.flag) {
                    TT_EXACT -> return ttScore
                    TT_LOWER -> if (ttScore > alpha) alpha = ttScore
                    TT_UPPER -> if (ttScore < beta) beta = ttScore
                }
                if (alpha >= beta) return ttScore
            }
        }

        val legal = runCatching { board.legalMoves() }.getOrElse { emptyList() }
        if (legal.isEmpty()) {
            return if (inCheck) -MATE_SCORE + ply else 0
        }

        val ordered = orderMoves(board, legal, ttMoveUci, ply, ctx)
        var bestScore = -INF
        var bestUci = ""

        for (move in ordered) {
            if (!runCatching { board.doMove(move) }.getOrDefault(false)) continue
            val score = -negamax(board, effectiveDepth - 1, -beta, -alpha, ply + 1, ctx)
            board.undoMove()
            if (ctx.stopped) return 0

            if (score > bestScore) {
                bestScore = score
                bestUci = moveToUci(move)
            }
            if (score > alpha) {
                alpha = score
            }
            if (alpha >= beta) {
                val targetPiece = board.getPiece(move.to)
                if (targetPiece == Piece.NONE && move.promotion == Piece.NONE) {
                    ctx.recordKiller(ply, moveToUci(move))
                    val idx = moveIndex(move)
                    if (idx in ctx.history.indices) {
                        ctx.history[idx] = (ctx.history[idx] + effectiveDepth * effectiveDepth).coerceAtMost(50_000)
                    }
                }
                break
            }
        }

        val flag = when {
            bestScore <= origAlpha -> TT_UPPER
            bestScore >= beta -> TT_LOWER
            else -> TT_EXACT
        }
        ctx.putTT(hash, effectiveDepth, ttScoreToTable(bestScore, ply), flag, bestUci)
        return bestScore
    }

    private fun quiescence(
        board: Board,
        alphaInit: Int,
        beta: Int,
        ply: Int,
        qDepth: Int,
        ctx: SearchContext
    ): Int {
        ctx.nodes++
        ctx.checkTime()
        if (ctx.stopped) return 0

        if (board.isInsufficientMaterial) return 0
        val standPat = evaluateStatic(board)
        if (qDepth >= MAX_QUIESCENCE_DEPTH || ply >= MAX_SEARCH_PLY) return standPat

        var alpha = alphaInit
        if (standPat >= beta) return beta
        if (standPat > alpha) alpha = standPat

        val legal = runCatching { board.legalMoves() }.getOrElse { return standPat }
        val tactical = ArrayList<Move>(legal.size)
        for (m in legal) {
            val victim = board.getPiece(m.to)
            val isEp = victim == Piece.NONE &&
                board.getPiece(m.from).pieceType == PieceType.PAWN &&
                m.from.name[0] != m.to.name[0]
            if (victim != Piece.NONE || isEp || m.promotion != Piece.NONE) {
                tactical.add(m)
            }
        }
        if (tactical.isEmpty()) return standPat

        val ordered = tactical.sortedByDescending { scoreMove(board, it, "", ply, ctx) }
        for (move in ordered) {
            if (!runCatching { board.doMove(move) }.getOrDefault(false)) continue
            val score = -quiescence(board, -beta, -alpha, ply + 1, qDepth + 1, ctx)
            board.undoMove()
            if (ctx.stopped) return 0
            if (score >= beta) return beta
            if (score > alpha) alpha = score
        }
        return alpha
    }

    private fun orderMoves(
        board: Board,
        moves: List<Move>,
        ttMoveUci: String,
        ply: Int,
        ctx: SearchContext
    ): List<Move> = moves.sortedByDescending { scoreMove(board, it, ttMoveUci, ply, ctx) }

    private fun scoreMove(
        board: Board,
        move: Move,
        ttMoveUci: String,
        ply: Int,
        ctx: SearchContext
    ): Int {
        val uci = moveToUci(move)
        if (ttMoveUci.isNotEmpty() && uci == ttMoveUci) return 1_000_000

        var score = 0
        val moving = board.getPiece(move.from)
        val victim = board.getPiece(move.to)
        if (victim != Piece.NONE) {
            // MVV-LVA ordering
            score += 100_000 + mvvValue(victim.pieceType) * 16 - mvvValue(moving.pieceType)
        } else if (moving.pieceType == PieceType.PAWN && move.from.name[0] != move.to.name[0]) {
            // En passant
            score += 100_000 + 100 * 16 - 100
        }

        if (move.promotion != Piece.NONE) {
            score += 90_000 + mvvValue(move.promotion.pieceType)
        }

        if (score == 0 && ply in ctx.killers.indices) {
            val row = ctx.killers[ply]
            if (row[0] == uci) score += 80_000
            else if (row[1] == uci) score += 70_000
        }

        if (score == 0) {
            val idx = moveIndex(move)
            if (idx in ctx.history.indices) score += ctx.history[idx]
        }
        return score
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

    private fun moveIndex(move: Move): Int {
        val f = SQ_TO_WHITE_PST_IDX[move.from.ordinal]
        val t = SQ_TO_WHITE_PST_IDX[move.to.ordinal]
        return if (f in 0..63 && t in 0..63) (f shl 6) or t else -1
    }

    private fun moveToUci(move: Move): String {
        val promo = when (move.promotion.pieceType) {
            PieceType.QUEEN -> "q"
            PieceType.ROOK -> "r"
            PieceType.BISHOP -> "b"
            PieceType.KNIGHT -> "n"
            else -> ""
        }
        return "${move.from.name.lowercase()}${move.to.name.lowercase()}$promo"
    }

    private fun moveToSanSafe(fen: String, move: Move): String {
        val from = move.from.name.lowercase()
        val to = move.to.name.lowercase()
        val promo = when (move.promotion.pieceType) {
            PieceType.QUEEN -> "q"
            PieceType.ROOK -> "r"
            PieceType.BISHOP -> "b"
            PieceType.KNIGHT -> "n"
            else -> null
        }
        return ChessEngineHelper.applyMove(fen, emptyList(), from, to, promo)?.san ?: "$from$to"
    }

    private fun extractPvSan(
        startFen: String,
        firstMoveUci: String,
        ctx: SearchContext,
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
            val ok = runCatching { tempBoard.loadFromFen(curFen) }.isSuccess
            if (!ok) break
            curUci = ctx.tt[tempBoard.zobristKey]?.bestMoveUci.orEmpty()
        }
        return out
    }
}
