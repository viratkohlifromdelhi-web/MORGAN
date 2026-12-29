package com.example.chess

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move

/**
 * Clean FIDE-compliant wrapper around `kchesslib` (`io.github.cvb941:kchesslib:1.0.5`).
 *
 * Isolates all engine types (`Board`, `Square`, `Piece`, `Move`) behind immutable Morgan models
 * so repositories and Compose UI stay pure, fast, and deterministic.
 */
object ChessEngineHelper {
    const val INITIAL_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

    const val OUTCOME_ONGOING = "ONGOING"
    const val OUTCOME_CHECKMATE_WHITE = "CHECKMATE_WHITE"
    const val OUTCOME_CHECKMATE_BLACK = "CHECKMATE_BLACK"
    const val OUTCOME_STALEMATE = "STALEMATE"
    const val OUTCOME_DRAW_INSUFFICIENT = "DRAW_INSUFFICIENT"
    const val OUTCOME_DRAW_REPETITION = "DRAW_REPETITION"
    const val OUTCOME_DRAW_50_MOVE = "DRAW_50_MOVE"

    private val STARTING_NON_KING_COUNTS = mapOf(
        ChessPieceType.QUEEN to 1,
        ChessPieceType.ROOK to 2,
        ChessPieceType.BISHOP to 2,
        ChessPieceType.KNIGHT to 2,
        ChessPieceType.PAWN to 8
    )

    private val CAPTURE_SORT_ORDER = listOf(
        ChessPieceType.QUEEN,
        ChessPieceType.ROOK,
        ChessPieceType.BISHOP,
        ChessPieceType.KNIGHT,
        ChessPieceType.PAWN
    )

    /**
     * Returns the 4-field FEN position key (`placement side castling ep`) used for accurate
     * FIDE threefold repetition detection across moves.
     */
    fun positionKey(fen: String): String {
        val parts = fen.trim().split(Regex("\\s+"))
        return if (parts.size >= 4) {
            parts.take(4).joinToString(" ")
        } else {
            fen.trim()
        }
    }

    /**
     * Vertically mirrors a FEN position (swapping ranks 1..8 <-> 8..1, flipping piece colors,
     * side to move, castling rights KQkq <-> kqKQ, and en passant rank 3 <-> 6).
     * Used to verify exact evaluation mirror symmetry: `evaluate(board) == evaluate(mirror(board))`.
     */
    fun mirrorFen(fen: String): String {
        val parts = fen.trim().split(Regex("\\s+"))
        if (parts.isEmpty()) return INITIAL_FEN
        val ranks = parts[0].split("/")
        if (ranks.size != 8) return fen
        val mirroredPlacement = ranks.asReversed().joinToString("/") { rankStr ->
            buildString(rankStr.length) {
                for (ch in rankStr) {
                    append(
                        when {
                            ch.isUpperCase() -> ch.lowercaseChar()
                            ch.isLowerCase() -> ch.uppercaseChar()
                            else -> ch
                        }
                    )
                }
            }
        }
        val side = parts.getOrNull(1)?.lowercase() ?: "w"
        val mirroredSide = if (side == "w") "b" else "w"
        val castleRaw = parts.getOrNull(2) ?: "-"
        val mirroredCastle = if (castleRaw == "-") {
            "-"
        } else {
            val whiteRights = buildString {
                if ('k' in castleRaw) append('K')
                if ('q' in castleRaw) append('Q')
            }
            val blackRights = buildString {
                if ('K' in castleRaw) append('k')
                if ('Q' in castleRaw) append('q')
            }
            (whiteRights + blackRights).ifEmpty { "-" }
        }
        val epRaw = parts.getOrNull(3) ?: "-"
        val mirroredEp = if (epRaw.length == 2 && epRaw[1] in '1'..'8') {
            val mirroredRank = ('1' + ('8' - epRaw[1]))
            "${epRaw[0].lowercaseChar()}$mirroredRank"
        } else {
            "-"
        }
        val halfMove = parts.getOrNull(4) ?: "0"
        val fullMove = parts.getOrNull(5) ?: "1"
        return "$mirroredPlacement $mirroredSide $mirroredCastle $mirroredEp $halfMove $fullMove"
    }

    private fun loadBoard(fen: String): Board {
        val board = Board()
        val raw = fen.trim().ifBlank { INITIAL_FEN }
        val parts = raw.split(Regex("\\s+"))
        val safeFen = when (parts.size) {
            4 -> "$raw 0 1"
            5 -> "$raw 1"
            else -> raw
        }
        runCatching { board.loadFromFen(safeFen) }
            .onFailure { board.loadFromFen(INITIAL_FEN) }
        return board
    }

    private fun parseSquare(sq: String): Square? {
        val norm = sq.trim().uppercase()
        if (norm.length != 2) return null
        return runCatching { Square.valueOf(norm) }.getOrNull()?.takeIf { it != Square.NONE }
    }

    private fun Square.toAlgebraic(): String = name.lowercase()

    private fun Piece.toPieceInfo(): ChessPieceInfo? {
        if (this == Piece.NONE) return null
        val side = when (this.pieceSide) {
            Side.WHITE -> ChessSide.WHITE
            Side.BLACK -> ChessSide.BLACK
            else -> return null
        }
        val type = when (this.pieceType) {
            PieceType.KING -> ChessPieceType.KING
            PieceType.QUEEN -> ChessPieceType.QUEEN
            PieceType.ROOK -> ChessPieceType.ROOK
            PieceType.BISHOP -> ChessPieceType.BISHOP
            PieceType.KNIGHT -> ChessPieceType.KNIGHT
            PieceType.PAWN -> ChessPieceType.PAWN
            else -> return null
        }
        return ChessPieceInfo(type = type, side = side)
    }

    private fun toEnginePromotionPiece(side: Side, promo: String?): Piece {
        return when (promo?.lowercase()) {
            "r" -> if (side == Side.WHITE) Piece.WHITE_ROOK else Piece.BLACK_ROOK
            "b" -> if (side == Side.WHITE) Piece.WHITE_BISHOP else Piece.BLACK_BISHOP
            "n" -> if (side == Side.WHITE) Piece.WHITE_KNIGHT else Piece.BLACK_KNIGHT
            else -> if (side == Side.WHITE) Piece.WHITE_QUEEN else Piece.BLACK_QUEEN
        }
    }

    private fun promotionSuffix(piece: Piece): String = when (piece.pieceType) {
        PieceType.QUEEN -> "q"
        PieceType.ROOK -> "r"
        PieceType.BISHOP -> "b"
        PieceType.KNIGHT -> "n"
        else -> ""
    }

    private fun isCastleMove(board: Board, move: Move): Boolean {
        val moving = board.getPiece(move.from)
        if (moving.pieceType != PieceType.KING) return false
        val fromFile = move.from.name[0]
        val toFile = move.to.name[0]
        return kotlin.math.abs(toFile - fromFile) == 2
    }

    private fun isEnPassantMove(board: Board, move: Move): Boolean {
        val moving = board.getPiece(move.from)
        if (moving.pieceType != PieceType.PAWN) return false
        val targetPiece = board.getPiece(move.to)
        return targetPiece == Piece.NONE && move.from.name[0] != move.to.name[0]
    }

    fun getBoardPieces(fen: String): Map<String, ChessPieceInfo> {
        val board = loadBoard(fen)
        val result = LinkedHashMap<String, ChessPieceInfo>(32)
        for (sq in Square.entries) {
            if (sq == Square.NONE) continue
            val info = board.getPiece(sq).toPieceInfo() ?: continue
            result[sq.toAlgebraic()] = info
        }
        return result
    }

    fun getCheckedKingSquare(fen: String): String? {
        val board = loadBoard(fen)
        if (!board.isKingAttacked) return null
        val kingSq = board.getKingSquare(board.sideToMove)
        return kingSq?.takeIf { it != Square.NONE }?.toAlgebraic()
    }

    fun getLegalTargetsFrom(fen: String, fromSquare: String): List<LegalTarget> {
        val from = parseSquare(fromSquare) ?: return emptyList()
        val board = loadBoard(fen)
        val legal = runCatching { board.legalMoves() }.getOrElse { emptyList() }
        val byDest = LinkedHashMap<String, LegalTarget>()
        for (move in legal) {
            if (move.from != from) continue
            val toAlg = move.to.toAlgebraic()
            val isPromo = move.promotion != Piece.NONE
            if (byDest.containsKey(toAlg)) continue
            val isEp = isEnPassantMove(board, move)
            val isCap = isEp || board.getPiece(move.to) != Piece.NONE
            val isCastle = isCastleMove(board, move)
            val promoSuffix = if (isPromo) "q" else ""
            byDest[toAlg] = LegalTarget(
                toSquare = toAlg,
                isCapture = isCap,
                isPromotion = isPromo,
                isCastle = isCastle,
                isEnPassant = isEp,
                uciMove = "${from.toAlgebraic()}$toAlg$promoSuffix"
            )
        }
        return byDest.values.toList()
    }

    fun isPawnPromotionMove(fen: String, fromSquare: String, toSquare: String): Boolean {
        val from = parseSquare(fromSquare) ?: return false
        val to = parseSquare(toSquare) ?: return false
        val board = loadBoard(fen)
        val legal = runCatching { board.legalMoves() }.getOrElse { emptyList() }
        return legal.any { it.from == from && it.to == to && it.promotion != Piece.NONE }
    }

    /**
     * Resolves a friendly King-onto-Rook tap as standard castling when legal (e.g., `e1` -> `h1`
     * maps to `e1` -> `g1`, `e1` -> `a1` maps to `e1` -> `c1`).
     */
    fun normalizeCastleDestination(fen: String, fromSquare: String, toSquare: String): String {
        val from = parseSquare(fromSquare) ?: return toSquare
        val board = loadBoard(fen)
        val moving = board.getPiece(from)
        if (moving.pieceType != PieceType.KING) return toSquare
        val f = fromSquare.lowercase()
        val t = toSquare.lowercase()
        return when {
            f == "e1" && t == "h1" -> "g1"
            f == "e1" && t == "a1" -> "c1"
            f == "e8" && t == "h8" -> "g8"
            f == "e8" && t == "a8" -> "c8"
            else -> toSquare
        }
    }

    fun applyMove(
        fen: String,
        moveHistorySan: List<String>,
        fromSquare: String,
        toSquare: String,
        promotionPiece: String? = null,
        fenHistory: List<String> = emptyList()
    ): ChessMoveResult? {
        val board = loadBoard(fen)
        val from = parseSquare(fromSquare) ?: return null
        val normalizedToSq = normalizeCastleDestination(fen, fromSquare, toSquare)
        val to = parseSquare(normalizedToSq) ?: return null
        val sideMoving = board.sideToMove

        val legalMoves = runCatching { board.legalMoves() }.getOrElse { return null }
        val matchingMoves = legalMoves.filter { it.from == from && it.to == to }
        if (matchingMoves.isEmpty()) return null

        val chosenMove = if (matchingMoves.any { it.promotion != Piece.NONE }) {
            val wantedPromo = toEnginePromotionPiece(sideMoving, promotionPiece)
            matchingMoves.firstOrNull { it.promotion == wantedPromo }
                ?: matchingMoves.firstOrNull { it.promotion.pieceType == PieceType.QUEEN }
                ?: matchingMoves.first()
        } else {
            matchingMoves.first()
        }

        val movingPiece = board.getPiece(from)
        val isCastle = isCastleMove(board, chosenMove)
        val isEnPassant = isEnPassantMove(board, chosenMove)
        val isCapture = isEnPassant || board.getPiece(to) != Piece.NONE
        val isPromotion = chosenMove.promotion != Piece.NONE

        // Compute FIDE Standard Algebraic Notation prefix before mutating board
        val sanCore = buildSanPrefix(
            board = board,
            legalMoves = legalMoves,
            move = chosenMove,
            movingPiece = movingPiece,
            isCastle = isCastle,
            isCapture = isCapture,
            isPromotion = isPromotion
        )

        val didMove = runCatching { board.doMove(chosenMove) }.getOrDefault(false)
        if (!didMove) return null

        val newFen = board.fen
        val posKey = positionKey(newFen)
        val isCheck = board.isKingAttacked
        val isMated = board.isMated
        val isStaleMate = board.isStaleMate
        val isInsufficient = board.isInsufficientMaterial
        val is50Move = board.halfMoveCounter >= 100
        val priorCount = fenHistory.count { it == posKey }
        val isRepetition = (priorCount + 1) >= 3

        val checkedKingSq = if (isCheck) {
            board.getKingSquare(board.sideToMove)?.takeIf { it != Square.NONE }?.toAlgebraic()
        } else {
            null
        }

        val sanSuffix = when {
            isMated -> "#"
            isCheck -> "+"
            else -> ""
        }
        val fullSan = "$sanCore$sanSuffix"
        val uci = "${from.toAlgebraic()}${to.toAlgebraic()}${promotionSuffix(chosenMove.promotion)}"

        val outcome = when {
            isMated -> if (sideMoving == Side.WHITE) OUTCOME_CHECKMATE_WHITE else OUTCOME_CHECKMATE_BLACK
            isStaleMate -> OUTCOME_STALEMATE
            isInsufficient -> OUTCOME_DRAW_INSUFFICIENT
            isRepetition -> OUTCOME_DRAW_REPETITION
            is50Move -> OUTCOME_DRAW_50_MOVE
            else -> OUTCOME_ONGOING
        }

        val eventType = when {
            isMated -> "CHECKMATE"
            outcome != OUTCOME_ONGOING -> "DRAW"
            isCheck -> "CHECK"
            isPromotion -> "PROMOTION"
            isCastle -> "CASTLE"
            isCapture -> "CAPTURE"
            else -> "MOVE"
        }

        return ChessMoveResult(
            newFen = newFen,
            positionKey = posKey,
            uci = uci,
            san = fullSan,
            isCapture = isCapture,
            isCastle = isCastle,
            isEnPassant = isEnPassant,
            isPromotion = isPromotion,
            isCheck = isCheck,
            checkedKingSquare = checkedKingSq,
            eventType = eventType,
            gameOutcome = outcome
        )
    }

    private fun buildSanPrefix(
        board: Board,
        legalMoves: List<Move>,
        move: Move,
        movingPiece: Piece,
        isCastle: Boolean,
        isCapture: Boolean,
        isPromotion: Boolean
    ): String {
        val fromAlg = move.from.toAlgebraic()
        val toAlg = move.to.toAlgebraic()
        if (isCastle) {
            return if (toAlg[0] == 'g') "O-O" else "O-O-O"
        }
        val sb = StringBuilder()
        if (movingPiece.pieceType == PieceType.PAWN) {
            if (isCapture) {
                sb.append(fromAlg[0]).append('x')
            }
            sb.append(toAlg)
            if (isPromotion) {
                val promoChar = when (move.promotion.pieceType) {
                    PieceType.ROOK -> "R"
                    PieceType.BISHOP -> "B"
                    PieceType.KNIGHT -> "N"
                    else -> "Q"
                }
                sb.append('=').append(promoChar)
            }
            return sb.toString()
        }

        val pieceLetter = when (movingPiece.pieceType) {
            PieceType.KING -> "K"
            PieceType.QUEEN -> "Q"
            PieceType.ROOK -> "R"
            PieceType.BISHOP -> "B"
            PieceType.KNIGHT -> "N"
            else -> ""
        }
        sb.append(pieceLetter)

        // Disambiguation if another identical piece can legally move to the same target square
        val ambiguous = legalMoves.filter { other ->
            other.from != move.from &&
                other.to == move.to &&
                board.getPiece(other.from) == movingPiece
        }
        if (ambiguous.isNotEmpty()) {
            val sameFile = ambiguous.any { it.from.toAlgebraic()[0] == fromAlg[0] }
            val sameRank = ambiguous.any { it.from.toAlgebraic()[1] == fromAlg[1] }
            when {
                !sameFile -> sb.append(fromAlg[0])
                !sameRank -> sb.append(fromAlg[1])
                else -> sb.append(fromAlg)
            }
        }
        if (isCapture) sb.append('x')
        sb.append(toAlg)
        return sb.toString()
    }

    fun computeCapturedAndMaterial(fen: String): CapturedMaterialSummary {
        val pieces = getBoardPieces(fen).values
        val whiteCurrent = mutableMapOf<ChessPieceType, Int>()
        val blackCurrent = mutableMapOf<ChessPieceType, Int>()
        var whiteMaterial = 0
        var blackMaterial = 0

        for (p in pieces) {
            if (p.side == ChessSide.WHITE) {
                whiteCurrent[p.type] = (whiteCurrent[p.type] ?: 0) + 1
                whiteMaterial += p.type.materialValue
            } else {
                blackCurrent[p.type] = (blackCurrent[p.type] ?: 0) + 1
                blackMaterial += p.type.materialValue
            }
        }

        // Pieces captured BY White are missing Black pieces; pieces captured BY Black are missing White pieces
        val capturedByWhite = mutableListOf<ChessPieceType>()
        val capturedByBlack = mutableListOf<ChessPieceType>()
        for (type in CAPTURE_SORT_ORDER) {
            val startCount = STARTING_NON_KING_COUNTS[type] ?: 0
            val missingBlack = (startCount - (blackCurrent[type] ?: 0)).coerceAtLeast(0)
            repeat(missingBlack) { capturedByWhite.add(type) }

            val missingWhite = (startCount - (whiteCurrent[type] ?: 0)).coerceAtLeast(0)
            repeat(missingWhite) { capturedByBlack.add(type) }
        }

        val diff = whiteMaterial - blackMaterial
        return CapturedMaterialSummary(
            capturedByWhite = capturedByWhite,
            capturedByBlack = capturedByBlack,
            whiteAdvantage = diff.coerceAtLeast(0),
            blackAdvantage = (-diff).coerceAtLeast(0)
        )
    }
}
