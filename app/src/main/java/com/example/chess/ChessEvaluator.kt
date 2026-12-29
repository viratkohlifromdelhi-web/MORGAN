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
 * High-performance pure-Kotlin tactical chess evaluator & search engine built on `kchesslib`:
 *
 * Evaluation:
 * - Tapered **PeSTO** evaluation (MG/EG piece values & 64-square PSTs)
 * - Bishop pair, doubled pawns, **isolated pawns**, **all-pawn passed-pawn check**
 * - Open/semi-open file rooks, **rook on 7th rank**
 * - **King safety pawn shield** & open-file penalties around the castled king in the middlegame
 * - **Endgame mop-up bonus** (pushes losing king toward edges & brings winning king closer)
 *
 * Search:
 * - Iterative deepening with **Aspiration Windows**
 * - **Principal Variation Search (PVS)**
 * - **Reverse Futility Pruning (RFP)** & **Late Move Reductions (LMR)**
 * - **Quiescence Search** with **Delta Pruning** & MVV-LVA ordering
 * - Zero-allocation **packed Int move keys**, in-place selection sorting (pick-best)
 * - Fixed-size depth-preferred **Transposition Table** (zero mid-search wipes)
 * - **Killer Moves**, **History Heuristic** (with proper en-passant exclusion),
 *   **Check Extensions**, and **Zobrist Repetition Draw Detection**
 */
object ChessEvaluator {
    const val SOURCE_LOCAL = "Local PeSTO"
    const val MATE_SCORE = 30_000
    private const val MATE_THRESHOLD = 28_000
    private const val INF = 1_000_000
    private const val TT_SIZE = 65_536
    private const val TT_MASK = TT_SIZE - 1
    private const val MAX_QUIESCENCE_DEPTH = 6
    private const val MAX_SEARCH_PLY = 32

    private const val TT_EMPTY = 0
    private const val TT_EXACT = 1
    private const val TT_LOWER = 2
    private const val TT_UPPER = 3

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
         13,   8,  8,  10,  13,   0,   2,  -7,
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

    private val PASSED_PAWN_BONUS = intArrayOf(0, 10, 16, 28, 52, 92, 150, 0)

    // Pre-indexed a8..h1 square coordinates keyed by kchesslib Square.ordinal (immune to enum order)
    private val SQ_TO_WHITE_PST_IDX = IntArray(Square.entries.size) { -1 }
    private val SQ_FILE = IntArray(Square.entries.size) { -1 }
    private val SQ_RANK = IntArray(Square.entries.size) { -1 }
    private val CENTER_MANHATTAN_DIST = IntArray(64)

    // Precomputed knight attack bitboards indexed by sq64 = rank * 8 + file (0 = a1, 63 = h8)
    private val KNIGHT_ATTACKS = LongArray(64)

    // Zero-allocation per-thread scratch arrays for static evaluation
    private class EvalScratch {
        val whitePawnFiles = IntArray(8)
        val blackPawnFiles = IntArray(8)
        val whiteRookFiles = IntArray(8)
        val blackRookFiles = IntArray(8)
        val whitePawnRankMask = IntArray(8)
        val blackPawnRankMask = IntArray(8)

        fun clear() {
            whitePawnFiles.fill(0)
            blackPawnFiles.fill(0)
            whiteRookFiles.fill(0)
            blackRookFiles.fill(0)
            whitePawnRankMask.fill(0)
            blackPawnRankMask.fill(0)
        }
    }

    private val EVAL_SCRATCH: ThreadLocal<EvalScratch> = ThreadLocal.withInitial { EvalScratch() }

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
            for (pt in 0..5) {
                MG_COMBINED[0][pt][sq.ordinal] = MG_VALUE[pt] + MG_TABLES[pt][whiteIdx]
                EG_COMBINED[0][pt][sq.ordinal] = EG_VALUE[pt] + EG_TABLES[pt][whiteIdx]
                MG_COMBINED[1][pt][sq.ordinal] = MG_VALUE[pt] + MG_TABLES[pt][blackIdx]
                EG_COMBINED[1][pt][sq.ordinal] = EG_VALUE[pt] + EG_TABLES[pt][blackIdx]
            }
        }
        ALL_REAL_SQUARES = list.toTypedArray()

        // Distance of each square (indexed by file*8+rank) from the central 4 squares (d4,d5,e4,e5)
        // and knight attack bitboards (indexed by rank*8+file)
        val knightDf = intArrayOf(-2, -2, -1, -1, 1, 1, 2, 2)
        val knightDr = intArrayOf(-1, 1, -2, 2, -2, 2, -1, 1)
        for (f in 0..7) {
            for (r in 0..7) {
                val fd = max(3 - f, f - 4)
                val rd = max(3 - r, r - 4)
                CENTER_MANHATTAN_DIST[f * 8 + r] = fd + rd

                var mask = 0L
                for (k in 0 until 8) {
                    val nf = f + knightDf[k]
                    val nr = r + knightDr[k]
                    if (nf in 0..7 && nr in 0..7) {
                        mask = mask or (1L shl (nr * 8 + nf))
                    }
                }
                KNIGHT_ATTACKS[r * 8 + f] = mask
            }
        }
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
        val f = SQ_TO_WHITE_PST_IDX[move.from.ordinal]
        val t = SQ_TO_WHITE_PST_IDX[move.to.ordinal]
        if (f !in 0..63 || t !in 0..63) return 0
        return (f shl 12) or (t shl 6) or promoCode(move.promotion.pieceType)
    }

    private fun historyIndex(packed: Int): Int = (packed ushr 6) and 0xFFF

    private fun moveToUci(move: Move): String {
        val suffix = promoSuffix(promoCode(move.promotion.pieceType))
        return "${move.from.name.lowercase()}${move.to.name.lowercase()}$suffix"
    }

    /**
     * Public alias for [evaluateStatic]. Returns centipawn evaluation from side-to-move's
     * perspective, strictly mirror-symmetric (`evaluate(board) == evaluate(mirror(board))`).
     */
    fun evaluate(board: Board): Int = evaluateStatic(board)

    /**
     * Static PeSTO tapered evaluation + bishop pair, pawn structure (passed, isolated, doubled,
     * connected), rook open/semi-open/7th-rank, lightweight N/B/R mobility, middlegame king safety,
     * and endgame mop-up bonuses.
     *
     * Returned score is in centipawns from the **side to move's** perspective (for Negamax).
     */
    fun evaluateStatic(board: Board): Int {
        val scratch = EVAL_SCRATCH.get()!!
        scratch.clear()
        val whitePawnFiles = scratch.whitePawnFiles
        val blackPawnFiles = scratch.blackPawnFiles
        val whiteRookFiles = scratch.whiteRookFiles
        val blackRookFiles = scratch.blackRookFiles
        val whitePawnRankMask = scratch.whitePawnRankMask
        val blackPawnRankMask = scratch.blackPawnRankMask

        var mgWhite = 0
        var mgBlack = 0
        var egWhite = 0
        var egBlack = 0
        var phase = 0
        var whiteBishops = 0
        var blackBishops = 0
        var whiteKingFile = -1
        var whiteKingRank = -1
        var blackKingFile = -1
        var blackKingRank = -1
        var whiteRooksOn7th = 0
        var blackRooksOn7th = 0

        // Compact 64-bit occupancy & mobility piece bitboards (bit = rank * 8 + file)
        var whiteOcc = 0L
        var blackOcc = 0L
        var whiteKnightsBb = 0L
        var blackKnightsBb = 0L
        var whiteBishopsBb = 0L
        var blackBishopsBb = 0L
        var whiteRooksBb = 0L
        var blackRooksBb = 0L

        for (sq in ALL_REAL_SQUARES) {
            val piece = board.getPiece(sq)
            if (piece == Piece.NONE) continue
            val pt = pieceTypeIndex(piece.pieceType)
            if (pt < 0) continue
            val ord = sq.ordinal
            val file = SQ_FILE[ord]
            val rank = SQ_RANK[ord]
            val bit = 1L shl (rank * 8 + file)
            phase += PHASE_INC[pt]

            if (piece.pieceSide == Side.WHITE) {
                whiteOcc = whiteOcc or bit
                mgWhite += MG_COMBINED[0][pt][ord]
                egWhite += EG_COMBINED[0][pt][ord]
                when (pt) {
                    0 -> {
                        whitePawnFiles[file]++
                        whitePawnRankMask[file] = whitePawnRankMask[file] or (1 shl rank)
                    }
                    1 -> whiteKnightsBb = whiteKnightsBb or bit
                    2 -> {
                        whiteBishops++
                        whiteBishopsBb = whiteBishopsBb or bit
                    }
                    3 -> {
                        whiteRookFiles[file]++
                        whiteRooksBb = whiteRooksBb or bit
                        if (rank == 6) whiteRooksOn7th++
                    }
                    5 -> {
                        whiteKingFile = file
                        whiteKingRank = rank
                    }
                }
            } else {
                blackOcc = blackOcc or bit
                mgBlack += MG_COMBINED[1][pt][ord]
                egBlack += EG_COMBINED[1][pt][ord]
                when (pt) {
                    0 -> {
                        blackPawnFiles[file]++
                        blackPawnRankMask[file] = blackPawnRankMask[file] or (1 shl rank)
                    }
                    1 -> blackKnightsBb = blackKnightsBb or bit
                    2 -> {
                        blackBishops++
                        blackBishopsBb = blackBishopsBb or bit
                    }
                    3 -> {
                        blackRookFiles[file]++
                        blackRooksBb = blackRooksBb or bit
                        if (rank == 1) blackRooksOn7th++
                    }
                    5 -> {
                        blackKingFile = file
                        blackKingRank = rank
                    }
                }
            }
        }

        val allOcc = whiteOcc or blackOcc

        // Lightweight symmetric mobility bonus (Knight, Bishop, Rook)
        var bb = whiteKnightsBb
        while (bb != 0L) {
            val sq64 = java.lang.Long.numberOfTrailingZeros(bb)
            val mob = java.lang.Long.bitCount(KNIGHT_ATTACKS[sq64] and whiteOcc.inv())
            mgWhite += (mob - 4) * 3
            egWhite += (mob - 4) * 2
            bb = bb and (bb - 1L)
        }
        bb = blackKnightsBb
        while (bb != 0L) {
            val sq64 = java.lang.Long.numberOfTrailingZeros(bb)
            val mob = java.lang.Long.bitCount(KNIGHT_ATTACKS[sq64] and blackOcc.inv())
            mgBlack += (mob - 4) * 3
            egBlack += (mob - 4) * 2
            bb = bb and (bb - 1L)
        }

        bb = whiteBishopsBb
        while (bb != 0L) {
            val sq64 = java.lang.Long.numberOfTrailingZeros(bb)
            val mob = countDiagonalMobility(sq64, allOcc, whiteOcc)
            mgWhite += (mob - 6) * 3
            egWhite += (mob - 6) * 3
            bb = bb and (bb - 1L)
        }
        bb = blackBishopsBb
        while (bb != 0L) {
            val sq64 = java.lang.Long.numberOfTrailingZeros(bb)
            val mob = countDiagonalMobility(sq64, allOcc, blackOcc)
            mgBlack += (mob - 6) * 3
            egBlack += (mob - 6) * 3
            bb = bb and (bb - 1L)
        }

        bb = whiteRooksBb
        while (bb != 0L) {
            val sq64 = java.lang.Long.numberOfTrailingZeros(bb)
            val mob = countOrthogonalMobility(sq64, allOcc, whiteOcc)
            mgWhite += (mob - 7) * 2
            egWhite += (mob - 7) * 3
            bb = bb and (bb - 1L)
        }
        bb = blackRooksBb
        while (bb != 0L) {
            val sq64 = java.lang.Long.numberOfTrailingZeros(bb)
            val mob = countOrthogonalMobility(sq64, allOcc, blackOcc)
            mgBlack += (mob - 7) * 2
            egBlack += (mob - 7) * 3
            bb = bb and (bb - 1L)
        }

        // Bishop pair bonus (+32 MG / +50 EG)
        if (whiteBishops >= 2) {
            mgWhite += 32
            egWhite += 50
        }
        if (blackBishops >= 2) {
            mgBlack += 32
            egBlack += 50
        }

        // Rook on the 7th rank (strongest against enemy pawns / king trapped on back rank)
        if (whiteRooksOn7th > 0) {
            mgWhite += 20 * whiteRooksOn7th
            egWhite += 30 * whiteRooksOn7th
        }
        if (blackRooksOn7th > 0) {
            mgBlack += 20 * blackRooksOn7th
            egBlack += 30 * blackRooksOn7th
        }

        // Pawn structure (doubled, isolated, connected, passed) & rook file bonuses
        for (f in 0..7) {
            val wCount = whitePawnFiles[f]
            val bCount = blackPawnFiles[f]
            val hasLeftW = f > 0 && whitePawnFiles[f - 1] > 0
            val hasRightW = f < 7 && whitePawnFiles[f + 1] > 0
            val hasLeftB = f > 0 && blackPawnFiles[f - 1] > 0
            val hasRightB = f < 7 && blackPawnFiles[f + 1] > 0

            if (wCount > 1) {
                val p = (wCount - 1) * 12
                mgWhite -= p
                egWhite -= p + 6
            }
            if (bCount > 1) {
                val p = (bCount - 1) * 12
                mgBlack -= p
                egBlack -= p + 6
            }

            if (wCount > 0 && !hasLeftW && !hasRightW) {
                mgWhite -= 12 * wCount
                egWhite -= 16 * wCount
            }
            if (bCount > 0 && !hasLeftB && !hasRightB) {
                mgBlack -= 12 * bCount
                egBlack -= 16 * bCount
            }

            if (whiteRookFiles[f] > 0 && wCount == 0) {
                val bonus = if (bCount == 0) 24 else 12
                mgWhite += bonus * whiteRookFiles[f]
                egWhite += (bonus / 2) * whiteRookFiles[f]
            }
            if (blackRookFiles[f] > 0 && bCount == 0) {
                val bonus = if (wCount == 0) 24 else 12
                mgBlack += bonus * blackRookFiles[f]
                egBlack += (bonus / 2) * blackRookFiles[f]
            }

            // Accurate passed-pawn & connected-pawn checks across EVERY pawn on file f
            val startF = max(0, f - 1)
            val endF = min(7, f + 1)
            if (whitePawnRankMask[f] != 0) {
                val mask = whitePawnRankMask[f]
                val adjW = (if (f > 0) whitePawnRankMask[f - 1] else 0) or
                    (if (f < 7) whitePawnRankMask[f + 1] else 0)
                for (r in 1..6) {
                    if ((mask and (1 shl r)) == 0) continue
                    // Connected pawns: defended diagonally (rank r-1) or phalanx (rank r)
                    when {
                        (adjW and (1 shl (r - 1))) != 0 -> {
                            mgWhite += 6
                            egWhite += 8
                        }
                        (adjW and (1 shl r)) != 0 -> {
                            mgWhite += 4
                            egWhite += 4
                        }
                    }
                    val aheadMask = (-1 shl (r + 1)) and 0xFF // bits r+1..7
                    var blocked = false
                    for (ef in startF..endF) {
                        if ((blackPawnRankMask[ef] and aheadMask) != 0) {
                            blocked = true
                            break
                        }
                    }
                    if (!blocked) {
                        val advBonus = PASSED_PAWN_BONUS[r]
                        mgWhite += advBonus / 2
                        egWhite += advBonus
                    }
                }
            }
            if (blackPawnRankMask[f] != 0) {
                val mask = blackPawnRankMask[f]
                val adjB = (if (f > 0) blackPawnRankMask[f - 1] else 0) or
                    (if (f < 7) blackPawnRankMask[f + 1] else 0)
                for (r in 6 downTo 1) {
                    if ((mask and (1 shl r)) == 0) continue
                    // Connected pawns: defended diagonally (rank r+1) or phalanx (rank r)
                    when {
                        (adjB and (1 shl (r + 1))) != 0 -> {
                            mgBlack += 6
                            egBlack += 8
                        }
                        (adjB and (1 shl r)) != 0 -> {
                            mgBlack += 4
                            egBlack += 4
                        }
                    }
                    val aheadMask = (1 shl r) - 1 // bits 0..r-1
                    var blocked = false
                    for (ef in startF..endF) {
                        if ((whitePawnRankMask[ef] and aheadMask) != 0) {
                            blocked = true
                            break
                        }
                    }
                    if (!blocked) {
                        val advBonus = PASSED_PAWN_BONUS[7 - r]
                        mgBlack += advBonus / 2
                        egBlack += advBonus
                    }
                }
            }
        }

        val mgPhase = min(phase, 24)
        val egPhase = 24 - mgPhase

        // Middlegame King Safety: reward intact pawn shield & penalize open files next to castled king
        if (mgPhase >= 6) {
            if (whiteKingFile in 0..7 && whiteKingRank in 0..1) {
                mgWhite += kingShieldScore(
                    kingFile = whiteKingFile,
                    ownPawnMask = whitePawnRankMask,
                    enemyPawnFiles = blackPawnFiles,
                    isWhite = true
                )
            }
            if (blackKingFile in 0..7 && blackKingRank in 6..7) {
                mgBlack += kingShieldScore(
                    kingFile = blackKingFile,
                    ownPawnMask = blackPawnRankMask,
                    enemyPawnFiles = whitePawnFiles,
                    isWhite = false
                )
            }
        }

        val mgScore = mgWhite - mgBlack
        val egScore = egWhite - egBlack
        var whiteEval = (mgScore * mgPhase + egScore * egPhase) / 24

        // Endgame Mop-Up: when clearly winning in a low-phase endgame, drive the enemy king to the
        // rim and bring the winning king close so mates like K+Q vs K / K+R vs K convert quickly.
        if (mgPhase <= 8 && whiteKingFile >= 0 && blackKingFile >= 0 && abs(egScore) >= 400) {
            val kingDist = abs(whiteKingFile - blackKingFile) + abs(whiteKingRank - blackKingRank)
            val closeness = 14 - kingDist
            if (egScore > 0) {
                val loserEdge = CENTER_MANHATTAN_DIST[blackKingFile * 8 + blackKingRank]
                whiteEval += (loserEdge * 12 + closeness * 5) * egPhase / 24
            } else {
                val loserEdge = CENTER_MANHATTAN_DIST[whiteKingFile * 8 + whiteKingRank]
                whiteEval -= (loserEdge * 12 + closeness * 5) * egPhase / 24
            }
        }

        // Small tempo bonus (sign-symmetric from side-to-move's POV)
        whiteEval += if (board.sideToMove == Side.WHITE) 10 else -10

        return if (board.sideToMove == Side.WHITE) whiteEval else -whiteEval
    }

    private fun countDiagonalMobility(sq64: Int, allOcc: Long, ownOcc: Long): Int {
        val rank = sq64 ushr 3
        val file = sq64 and 7
        var count = 0
        count += countRayMobility(rank, file, 1, 1, allOcc, ownOcc)
        count += countRayMobility(rank, file, 1, -1, allOcc, ownOcc)
        count += countRayMobility(rank, file, -1, 1, allOcc, ownOcc)
        count += countRayMobility(rank, file, -1, -1, allOcc, ownOcc)
        return count
    }

    private fun countOrthogonalMobility(sq64: Int, allOcc: Long, ownOcc: Long): Int {
        val rank = sq64 ushr 3
        val file = sq64 and 7
        var count = 0
        count += countRayMobility(rank, file, 1, 0, allOcc, ownOcc)
        count += countRayMobility(rank, file, -1, 0, allOcc, ownOcc)
        count += countRayMobility(rank, file, 0, 1, allOcc, ownOcc)
        count += countRayMobility(rank, file, 0, -1, allOcc, ownOcc)
        return count
    }

    private fun countRayMobility(
        startRank: Int,
        startFile: Int,
        dr: Int,
        df: Int,
        allOcc: Long,
        ownOcc: Long
    ): Int {
        var r = startRank + dr
        var f = startFile + df
        var count = 0
        while (r in 0..7 && f in 0..7) {
            val bit = 1L shl (r * 8 + f)
            if ((ownOcc and bit) != 0L) break
            count++
            if ((allOcc and bit) != 0L) break
            r += dr
            f += df
        }
        return count
    }

    private fun kingShieldScore(
        kingFile: Int,
        ownPawnMask: IntArray,
        enemyPawnFiles: IntArray,
        isWhite: Boolean
    ): Int {
        // Only apply strong shield scoring on castled wings (a-c or f-h)
        if (kingFile in 3..4) return 0
        var score = 0
        val startF = max(0, kingFile - 1)
        val endF = min(7, kingFile + 1)
        val rank2Bit = if (isWhite) (1 shl 1) else (1 shl 6)
        val rank3Bit = if (isWhite) (1 shl 2) else (1 shl 5)

        for (f in startF..endF) {
            val mask = ownPawnMask[f]
            when {
                (mask and rank2Bit) != 0 -> score += 14 // Solid pawn on home rank
                (mask and rank3Bit) != 0 -> score += 6  // Slightly pushed pawn
                mask == 0 -> {
                    // Open or semi-open file right beside the king
                    score -= if (enemyPawnFiles[f] == 0) 24 else 14
                }
            }
        }
        return score
    }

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

    private class SearchContext(
        val deadlineNanos: Long,
        val priorPositionHashes: LongArray = LongArray(0)
    ) {
        // Fixed-size direct-mapped Transposition Table (zero HashMap boxing & zero mid-search wipes)
        val ttKeys = LongArray(TT_SIZE)
        val ttDepths = ByteArray(TT_SIZE)
        val ttFlags = ByteArray(TT_SIZE)
        val ttScores = IntArray(TT_SIZE)
        val ttMoves = IntArray(TT_SIZE)

        val killers = Array(MAX_SEARCH_PLY + 4) { IntArray(2) }
        val history = IntArray(64 * 64)
        val pathHashes = LongArray(MAX_SEARCH_PLY + 8)
        var nodes: Long = 0L
        var stopped: Boolean = false

        fun checkTime() {
            if ((nodes and 1023L) == 0L && System.nanoTime() >= deadlineNanos) {
                stopped = true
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

        fun isRepetition(hash: Long, ply: Int): Boolean {
            if (ply >= 2) {
                val limit = max(0, ply - 20)
                var i = ply - 2
                while (i >= limit) {
                    if (pathHashes[i] == hash) return true
                    i -= 2
                }
            }
            if (priorPositionHashes.isNotEmpty()) {
                for (i in priorPositionHashes.indices) {
                    if (priorPositionHashes[i] == hash) return true
                }
            }
            return false
        }

        fun putTT(hash: Long, depth: Int, score: Int, flag: Int, packedMove: Int) {
            val idx = hash.toInt() and TT_MASK
            val existingFlag = ttFlags[idx].toInt()
            val sameKey = existingFlag != TT_EMPTY && ttKeys[idx] == hash
            val existingDepth = ttDepths[idx].toInt()
            if (existingFlag == TT_EMPTY || sameKey || depth >= existingDepth) {
                ttKeys[idx] = hash
                ttDepths[idx] = depth.coerceIn(0, 127).toByte()
                ttFlags[idx] = flag.toByte()
                ttScores[idx] = score
                if (packedMove != 0 || !sameKey) {
                    ttMoves[idx] = packedMove
                }
            }
        }

        fun getTTMove(hash: Long): Int {
            val idx = hash.toInt() and TT_MASK
            return if (ttFlags[idx].toInt() != TT_EMPTY && ttKeys[idx] == hash) ttMoves[idx] else 0
        }
    }

    /**
     * Full iterative-deepening Negamax Alpha-Beta (PVS + LMR + RFP + Quiescence) search.
     *
     * @param fen Target position FEN.
     * @param maxDepth Maximum full search depth (recommended: 2–3 for fast full-game review, 4–5 for deep local analysis).
     * @param maxTimeMs Soft wall-clock budget per position in milliseconds.
     */
    fun evaluatePosition(
        fen: String,
        maxDepth: Int = 3,
        maxTimeMs: Long = 180L,
        priorPositionHashes: LongArray = LongArray(0)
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
            deadlineNanos = System.nanoTime() + (maxTimeMs.coerceAtLeast(25L) * 1_000_000L),
            priorPositionHashes = priorPositionHashes
        )
        ctx.pathHashes[0] = board.zobristKey

        var bestScoreStm = evaluateStatic(board)
        var bestMove: Move = rootLegal.first()
        var bestPacked = packMove(bestMove)
        var completedDepth = 0

        val clampedDepth = maxDepth.coerceIn(1, 6)
        for (depth in 1..clampedDepth) {
            var alpha = -INF
            var beta = INF
            var window = 50
            if (depth >= 3 && abs(bestScoreStm) < MATE_THRESHOLD) {
                alpha = (bestScoreStm - window).coerceAtLeast(-INF)
                beta = (bestScoreStm + window).coerceAtMost(INF)
            }

            var iterResult: Pair<Int, Move?>
            while (true) {
                iterResult = searchRoot(board, depth, alpha, beta, ctx, bestPacked)
                if (ctx.stopped && depth > 1) break
                val s = iterResult.first
                if (s <= alpha && alpha > -INF) {
                    window *= 2
                    alpha = if (window >= 800) -INF else (s - window).coerceAtLeast(-INF)
                } else if (s >= beta && beta < INF) {
                    window *= 2
                    beta = if (window >= 800) INF else (s + window).coerceAtMost(INF)
                } else {
                    break
                }
            }

            if (ctx.stopped && depth > 1) break
            bestScoreStm = iterResult.first
            iterResult.second?.let {
                bestMove = it
                bestPacked = packMove(it)
            }
            completedDepth = depth
            if (abs(bestScoreStm) > MATE_THRESHOLD) break
            if (System.nanoTime() >= ctx.deadlineNanos) break
        }

        val bestUci = moveToUci(bestMove)
        val whiteScore = if (whiteToMove) bestScoreStm else -bestScoreStm
        val mateIn = if (abs(whiteScore) > MATE_THRESHOLD) {
            val pliesToMate = (MATE_SCORE - abs(whiteScore)).coerceAtLeast(1)
            val fullMoves = (pliesToMate + 1) / 2
            if (whiteScore > 0) fullMoves else -fullMoves
        } else {
            null
        }

        val pvSan = extractPvSan(safeFen, bestUci, ctx, maxPlies = 6)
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
        alphaInit: Int,
        beta: Int,
        ctx: SearchContext,
        preferredPacked: Int
    ): Pair<Int, Move?> {
        val legal = runCatching { board.legalMoves() }.getOrElse { return 0 to null }
        val count = legal.size
        val scores = IntArray(count)
        for (i in 0 until count) {
            scores[i] = scoreMove(board, legal[i], preferredPacked, ply = 0, ctx = ctx)
        }
        val order = IntArray(count) { it }

        var alpha = alphaInit
        var bestMove: Move? = null
        var bestPacked = 0
        var bestScore = -INF

        for (idx in 0 until count) {
            val move = legal[pickNextIndex(order, scores, idx, count)]
            ctx.checkTime()
            if (ctx.stopped && depth > 1) break
            if (!runCatching { board.doMove(move) }.getOrDefault(false)) continue
            ctx.pathHashes[1] = board.zobristKey

            val score: Int
            if (idx == 0) {
                score = -negamax(board, depth - 1, -beta, -alpha, ply = 1, ctx = ctx)
            } else {
                // Principal Variation Search (zero-window scout search, re-search if improves alpha)
                var scout = -negamax(board, depth - 1, -alpha - 1, -alpha, ply = 1, ctx = ctx)
                if (scout > alpha && scout < beta && !ctx.stopped) {
                    scout = -negamax(board, depth - 1, -beta, -alpha, ply = 1, ctx = ctx)
                }
                score = scout
            }
            board.undoMove()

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
        if (bestMove != null && !ctx.stopped && bestScore > alphaInit && bestScore < beta) {
            ctx.putTT(board.zobristKey, depth, bestScore, TT_EXACT, bestPacked)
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

        val hash = board.zobristKey
        if (ctx.isRepetition(hash, ply)) return 0

        val inCheck = board.isKingAttacked
        val effectiveDepth = if (inCheck && depthRemaining == 0 && ply < MAX_SEARCH_PLY - 2) 1 else depthRemaining

        if (effectiveDepth <= 0) {
            return quiescence(board, alphaInit, betaInit, ply, 0, ctx)
        }

        val isPvNode = (betaInit - alphaInit) > 1
        val origAlpha = alphaInit
        var alpha = alphaInit
        var beta = betaInit

        val ttIdx = hash.toInt() and TT_MASK
        var ttMovePacked = 0
        if (ctx.ttFlags[ttIdx].toInt() != TT_EMPTY && ctx.ttKeys[ttIdx] == hash) {
            ttMovePacked = ctx.ttMoves[ttIdx]
            if (!isPvNode && ctx.ttDepths[ttIdx].toInt() >= effectiveDepth) {
                val ttScore = ttScoreFromTable(ctx.ttScores[ttIdx], ply)
                when (ctx.ttFlags[ttIdx].toInt()) {
                    TT_EXACT -> return ttScore
                    TT_LOWER -> if (ttScore > alpha) alpha = ttScore
                    TT_UPPER -> if (ttScore < beta) beta = ttScore
                }
                if (alpha >= beta) return ttScore
            }
        }

        // Reverse Futility Pruning (safe static stand-pat beta cutoff in non-PV quiet nodes)
        if (!isPvNode && !inCheck && effectiveDepth <= 2 && abs(beta) < MATE_THRESHOLD) {
            val staticEval = evaluateStatic(board)
            val margin = if (effectiveDepth == 1) 120 else 280
            if (staticEval - margin >= beta) {
                return staticEval
            }
        }

        val legal = runCatching { board.legalMoves() }.getOrElse { emptyList() }
        val count = legal.size
        if (count == 0) {
            return if (inCheck) -MATE_SCORE + ply else 0
        }

        val scores = IntArray(count)
        for (i in 0 until count) {
            scores[i] = scoreMove(board, legal[i], ttMovePacked, ply, ctx)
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
            ctx.pathHashes[ply + 1] = board.zobristKey
            val givesCheck = board.isKingAttacked

            val score: Int
            if (legalMovesSearched == 0) {
                score = -negamax(board, effectiveDepth - 1, -beta, -alpha, ply + 1, ctx)
            } else {
                // Late Move Reductions (LMR) for quiet non-checking late moves
                val canReduce = effectiveDepth >= 3 &&
                    legalMovesSearched >= 4 &&
                    !inCheck &&
                    !givesCheck &&
                    !isCaptureOrPromo &&
                    !isKiller(ply, packed, ctx)
                val reduction = if (canReduce) {
                    if (effectiveDepth >= 5 && legalMovesSearched >= 10) 2 else 1
                } else {
                    0
                }

                var scout = -negamax(board, effectiveDepth - 1 - reduction, -alpha - 1, -alpha, ply + 1, ctx)
                // Re-search at full depth with zero window if LMR failed high
                if (reduction > 0 && scout > alpha && !ctx.stopped) {
                    scout = -negamax(board, effectiveDepth - 1, -alpha - 1, -alpha, ply + 1, ctx)
                }
                // Full-window re-search if scout beats alpha inside a PV window
                if (scout > alpha && scout < beta && !ctx.stopped) {
                    scout = -negamax(board, effectiveDepth - 1, -beta, -alpha, ply + 1, ctx)
                }
                score = scout
            }

            board.undoMove()
            if (ctx.stopped) return 0
            legalMovesSearched++

            if (score > bestScore) {
                bestScore = score
                bestPacked = packed
            }
            if (score > alpha) {
                alpha = score
            }
            if (alpha >= beta) {
                // Properly exclude captures, en-passant, and promotions from quiet killer/history tables
                if (!isCaptureOrPromo) {
                    ctx.recordKiller(ply, packed)
                    val hIdx = historyIndex(packed)
                    if (hIdx in ctx.history.indices) {
                        ctx.history[hIdx] = (ctx.history[hIdx] + effectiveDepth * effectiveDepth).coerceAtMost(50_000)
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
        ctx.putTT(hash, effectiveDepth, ttScoreToTable(bestScore, ply), flag, bestPacked)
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
        val inCheck = runCatching { board.isKingAttacked }.getOrDefault(false)
        var alpha = alphaInit

        val standPat = if (inCheck) -INF else evaluateStatic(board)
        if (!inCheck) {
            if (qDepth >= MAX_QUIESCENCE_DEPTH || ply >= MAX_SEARCH_PLY) return standPat
            if (standPat >= beta) return beta
            if (standPat > alpha) alpha = standPat
        } else if (ply >= MAX_SEARCH_PLY || qDepth >= MAX_QUIESCENCE_DEPTH + 4) {
            return evaluateStatic(board)
        }

        val legal = runCatching { board.legalMoves() }.getOrElse {
            return if (inCheck) 0 else standPat
        }
        if (inCheck && legal.isEmpty()) {
            return -MATE_SCORE + ply
        }

        val candidates: ArrayList<Move>
        if (inCheck) {
            candidates = ArrayList(legal)
        } else {
            candidates = ArrayList(legal.size)
            for (m in legal) {
                val victim = board.getPiece(m.to)
                val isEp = victim == Piece.NONE &&
                    board.getPiece(m.from).pieceType == PieceType.PAWN &&
                    m.from.name[0] != m.to.name[0]
                if (victim != Piece.NONE || isEp || m.promotion != Piece.NONE) {
                    // Delta pruning: skip clearly hopeless captures that can't possibly raise alpha
                    if (m.promotion == Piece.NONE) {
                        val gain = if (isEp) 100 else mvvValue(victim.pieceType)
                        if (standPat + gain + 200 < alpha) continue
                    }
                    candidates.add(m)
                }
            }
            if (candidates.isEmpty()) return standPat
        }

        val count = candidates.size
        val scores = IntArray(count)
        for (i in 0 until count) {
            scores[i] = scoreMove(board, candidates[i], ttMovePacked = 0, ply = ply, ctx = ctx)
        }
        val order = IntArray(count) { it }

        for (idx in 0 until count) {
            val move = candidates[pickNextIndex(order, scores, idx, count)]
            if (!runCatching { board.doMove(move) }.getOrDefault(false)) continue
            val score = -quiescence(board, -beta, -alpha, ply + 1, qDepth + 1, ctx)
            board.undoMove()
            if (ctx.stopped) return 0
            if (score >= beta) return beta
            if (score > alpha) alpha = score
        }
        return alpha
    }

    /**
     * In-place selection sort step: moves the highest-scoring remaining element into position [idx]
     * so cutoffs never pay to sort the tail of the move list.
     */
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

    private fun isKiller(ply: Int, packed: Int, ctx: SearchContext): Boolean {
        if (ply !in ctx.killers.indices) return false
        val row = ctx.killers[ply]
        return row[0] == packed || row[1] == packed
    }

    private fun scoreMove(
        board: Board,
        move: Move,
        ttMovePacked: Int,
        ply: Int,
        ctx: SearchContext
    ): Int {
        val packed = packMove(move)
        if (ttMovePacked != 0 && packed == ttMovePacked) return 1_000_000

        var score = 0
        val moving = board.getPiece(move.from)
        val victim = board.getPiece(move.to)
        if (victim != Piece.NONE) {
            // MVV-LVA ordering
            score += 100_000 + mvvValue(victim.pieceType) * 16 - mvvValue(moving.pieceType)
        } else if (moving.pieceType == PieceType.PAWN && move.from.name[0] != move.to.name[0]) {
            // En passant capture
            score += 100_000 + 100 * 16 - 100
        }

        if (move.promotion != Piece.NONE) {
            score += 90_000 + mvvValue(move.promotion.pieceType)
        }

        if (score == 0 && ply in ctx.killers.indices) {
            val row = ctx.killers[ply]
            if (row[0] == packed) score += 80_000
            else if (row[1] == packed) score += 70_000
        }

        if (score == 0) {
            val hIdx = historyIndex(packed)
            if (hIdx in ctx.history.indices) score += ctx.history[hIdx]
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

    private fun moveToSanSafe(fen: String, move: Move): String {
        val from = move.from.name.lowercase()
        val to = move.to.name.lowercase()
        val promo = promoSuffix(promoCode(move.promotion.pieceType)).ifEmpty { null }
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
            val packed = ctx.getTTMove(tempBoard.zobristKey)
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
