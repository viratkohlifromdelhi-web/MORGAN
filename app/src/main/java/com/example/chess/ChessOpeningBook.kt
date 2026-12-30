package com.example.chess

import java.util.Random

/**
 * Curated weighted ECO opening book (standard SAN move sequences) derived from public-domain
 * chess opening classification (ECO A00–E99).
 *
 * Serves two roles:
 * 1. [identify]: Returns the deepest matching ECO opening name and book ply count for game review.
 * 2. [chooseWeightedMove] / [getWeightedCandidates]: Weighted random opening selection during the
 *    first 4–6 moves (up to ply 12) for solo offline AI games, indexed by 4-field FEN position key
 *    so transpositions resolve cleanly and every candidate move is guaranteed legal.
 */
object ChessOpeningBook {
    const val DEFAULT_MAX_BOOK_PLY = 12

    data class OpeningMatch(
        val eco: String,
        val name: String,
        val bookPlyCount: Int
    )

    data class BookMoveCandidate(
        val uci: String,
        val fromSquare: String,
        val toSquare: String,
        val promotion: String?,
        val san: String,
        val weight: Int,
        val eco: String,
        val name: String
    )

    private data class BookEntry(
        val eco: String,
        val name: String,
        val moves: List<String>,
        val weight: Int
    )

    private fun line(eco: String, name: String, sanSeq: String, weight: Int = 10): BookEntry =
        BookEntry(
            eco = eco,
            name = name,
            moves = sanSeq.trim().split(Regex("\\s+")).map { normalizeSan(it) },
            weight = weight.coerceAtLeast(1)
        )

    private fun normalizeSan(raw: String): String =
        raw.trim().replace("+", "").replace("#", "").replace("!", "").replace("?", "")

    private val ENTRIES: List<BookEntry> = listOf(
        // --- King's Pawn (1. e4) ---
        line("C20", "King's Pawn Opening", "e4", weight = 40),
        line("C20", "King's Pawn Game", "e4 e5", weight = 30),
        line("C23", "Bishop's Opening", "e4 e5 Bc4", weight = 8),
        line("C24", "Bishop's Opening: Berlin", "e4 e5 Bc4 Nf6 d3", weight = 6),
        line("C25", "Vienna Game", "e4 e5 Nc3", weight = 8),
        line("C26", "Vienna: Falkbeer", "e4 e5 Nc3 Nf6 Bc4", weight = 6),
        line("C30", "King's Gambit", "e4 e5 f4", weight = 4),
        line("C40", "King's Knight Opening", "e4 e5 Nf3", weight = 32),
        line("C41", "Philidor Defense", "e4 e5 Nf3 d6", weight = 7),
        line("C42", "Petrov Defense", "e4 e5 Nf3 Nf6", weight = 12),
        line("C42", "Petrov: Classical", "e4 e5 Nf3 Nf6 Nxe5 d6 Nf3 Nxe4 d4 d5", weight = 10),
        line("C43", "Petrov Modern Attack", "e4 e5 Nf3 Nf6 d4", weight = 7),
        line("C44", "Scotch Game", "e4 e5 Nf3 Nc6 d4", weight = 14),
        line("C45", "Scotch Game: Classical", "e4 e5 Nf3 Nc6 d4 exd4 Nxd4 Bc5", weight = 12),
        line("C45", "Scotch: Schmidt", "e4 e5 Nf3 Nc6 d4 exd4 Nxd4 Nf6 Nc3 Bb4", weight = 10),
        line("C46", "Three Knights Game", "e4 e5 Nf3 Nc6 Nc3", weight = 7),
        line("C47", "Four Knights Game", "e4 e5 Nf3 Nc6 Nc3 Nf6", weight = 10),
        line("C48", "Four Knights: Spanish", "e4 e5 Nf3 Nc6 Nc3 Nf6 Bb5", weight = 8),
        line("C49", "Four Knights: Symmetrical", "e4 e5 Nf3 Nc6 Nc3 Nf6 Bb5 Bb4", weight = 7),
        line("C50", "Italian Game", "e4 e5 Nf3 Nc6 Bc4", weight = 26),
        line("C51", "Evans Gambit", "e4 e5 Nf3 Nc6 Bc4 Bc5 b4", weight = 5),
        line("C53", "Giuoco Piano", "e4 e5 Nf3 Nc6 Bc4 Bc5 c3", weight = 16),
        line("C53", "Giuoco Pianissimo", "e4 e5 Nf3 Nc6 Bc4 Bc5 d3 Nf6 c3 d6", weight = 14),
        line("C54", "Giuoco Piano: Classical", "e4 e5 Nf3 Nc6 Bc4 Bc5 c3 Nf6 d4", weight = 14),
        line("C54", "Giuoco Piano: Greco", "e4 e5 Nf3 Nc6 Bc4 Bc5 c3 Nf6 d4 exd4 cxd4 Bb4+", weight = 10),
        line("C55", "Two Knights Defense", "e4 e5 Nf3 Nc6 Bc4 Nf6", weight = 15),
        line("C55", "Two Knights: Modern Bishop", "e4 e5 Nf3 Nc6 Bc4 Nf6 d3 Be7 O-O O-O", weight = 11),
        line("C57", "Fried Liver Attack", "e4 e5 Nf3 Nc6 Bc4 Nf6 Ng5 d5 exd5 Nxd5 Nxf7", weight = 4),
        line("C58", "Two Knights: Polerio", "e4 e5 Nf3 Nc6 Bc4 Nf6 Ng5 d5 exd5 Na5", weight = 8),
        line("C60", "Ruy Lopez", "e4 e5 Nf3 Nc6 Bb5", weight = 28),
        line("C65", "Ruy Lopez: Berlin Defense", "e4 e5 Nf3 Nc6 Bb5 Nf6", weight = 16),
        line("C67", "Ruy Lopez: Berlin Endgame", "e4 e5 Nf3 Nc6 Bb5 Nf6 O-O Nxe4 d4 Nd6", weight = 12),
        line("C68", "Ruy Lopez: Exchange", "e4 e5 Nf3 Nc6 Bb5 a6 Bxc6", weight = 9),
        line("C70", "Ruy Lopez: Morphy Defense", "e4 e5 Nf3 Nc6 Bb5 a6 Ba4", weight = 22),
        line("C78", "Ruy Lopez: Closed", "e4 e5 Nf3 Nc6 Bb5 a6 Ba4 Nf6 O-O", weight = 18),
        line("C80", "Ruy Lopez: Open", "e4 e5 Nf3 Nc6 Bb5 a6 Ba4 Nf6 O-O Nxe4", weight = 10),
        line("C84", "Ruy Lopez: Main Line", "e4 e5 Nf3 Nc6 Bb5 a6 Ba4 Nf6 O-O Be7", weight = 18),
        line("C88", "Ruy Lopez: Marshall Line", "e4 e5 Nf3 Nc6 Bb5 a6 Ba4 Nf6 O-O Be7 Re1 b5 Bb3", weight = 15),

        // --- Sicilian Defense (1. e4 c5) ---
        line("B20", "Sicilian Defense", "e4 c5", weight = 30),
        line("B21", "Sicilian: Smith-Morra Gambit", "e4 c5 d4 cxd4 c3", weight = 5),
        line("B22", "Sicilian: Alapin Variation", "e4 c5 c3", weight = 12),
        line("B22", "Sicilian: Alapin Main", "e4 c5 c3 Nf6 e5 Nd5 d4 cxd4", weight = 10),
        line("B23", "Sicilian: Closed", "e4 c5 Nc3", weight = 11),
        line("B23", "Sicilian: Grand Prix", "e4 c5 Nc3 Nc6 f4 g6 Nf3 Bg7", weight = 7),
        line("B27", "Sicilian: Open", "e4 c5 Nf3", weight = 26),
        line("B30", "Sicilian: Rossolimo", "e4 c5 Nf3 Nc6 Bb5", weight = 13),
        line("B32", "Sicilian: Open (Nc6)", "e4 c5 Nf3 Nc6 d4 cxd4 Nxd4", weight = 16),
        line("B33", "Sicilian: Sveshnikov", "e4 c5 Nf3 Nc6 d4 cxd4 Nxd4 Nf6 Nc3 e5", weight = 14),
        line("B35", "Sicilian: Accelerated Dragon", "e4 c5 Nf3 Nc6 d4 cxd4 Nxd4 g6", weight = 12),
        line("B40", "Sicilian: French Variation", "e4 c5 Nf3 e6", weight = 16),
        line("B42", "Sicilian: Kan", "e4 c5 Nf3 e6 d4 cxd4 Nxd4 a6", weight = 11),
        line("B45", "Sicilian: Taimanov", "e4 c5 Nf3 e6 d4 cxd4 Nxd4 Nc6 Nc3 Qc7", weight = 11),
        line("B50", "Sicilian: Modern", "e4 c5 Nf3 d6", weight = 22),
        line("B52", "Sicilian: Canal-Sokolsky", "e4 c5 Nf3 d6 Bb5+", weight = 10),
        line("B54", "Sicilian: Open (d6)", "e4 c5 Nf3 d6 d4 cxd4 Nxd4", weight = 20),
        line("B60", "Sicilian: Richter-Rauzer", "e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 Nc6 Bg5", weight = 10),
        line("B70", "Sicilian: Dragon", "e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 g6", weight = 12),
        line("B76", "Sicilian: Dragon Yugoslav", "e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 g6 Be3 Bg7 f3", weight = 10),
        line("B80", "Sicilian: Scheveningen", "e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 e6", weight = 12),
        line("B90", "Sicilian: Najdorf", "e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 a6", weight = 22),
        line("B92", "Sicilian: Najdorf Opocensky", "e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 a6 Be2 e5", weight = 14),
        line("B96", "Sicilian: Najdorf English", "e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 a6 Be3 e5", weight = 14),

        // --- French Defense (1. e4 e6) ---
        line("C00", "French Defense", "e4 e6", weight = 16),
        line("C01", "French: Exchange", "e4 e6 d4 d5 exd5", weight = 8),
        line("C02", "French: Advance", "e4 e6 d4 d5 e5", weight = 14),
        line("C02", "French: Advance Main", "e4 e6 d4 d5 e5 c5 c3 Nc6 Nf3", weight = 12),
        line("C03", "French: Tarrasch", "e4 e6 d4 d5 Nd2", weight = 12),
        line("C07", "French: Tarrasch Open", "e4 e6 d4 d5 Nd2 c5 exd5 Qxd5", weight = 8),
        line("C11", "French: Classical", "e4 e6 d4 d5 Nc3 Nf6", weight = 14),
        line("C14", "French: Steinitz", "e4 e6 d4 d5 Nc3 Nf6 e5 Nfd7 f4 c5", weight = 10),
        line("C15", "French: Winawer", "e4 e6 d4 d5 Nc3 Bb4", weight = 12),
        line("C17", "French: Winawer Advance", "e4 e6 d4 d5 Nc3 Bb4 e5 c5 a3", weight = 10),

        // --- Caro-Kann Defense (1. e4 c6) ---
        line("B10", "Caro-Kann Defense", "e4 c6", weight = 18),
        line("B12", "Caro-Kann: Advance", "e4 c6 d4 d5 e5", weight = 15),
        line("B12", "Caro-Kann: Advance Short", "e4 c6 d4 d5 e5 Bf5 Nf3 e6 Be2", weight = 12),
        line("B13", "Caro-Kann: Exchange", "e4 c6 d4 d5 exd5 cxd5", weight = 10),
        line("B14", "Caro-Kann: Panov Attack", "e4 c6 d4 d5 exd5 cxd5 c4", weight = 9),
        line("B17", "Caro-Kann: Karpov", "e4 c6 d4 d5 Nc3 dxe4 Nxe4 Nd7", weight = 11),
        line("B18", "Caro-Kann: Classical", "e4 c6 d4 d5 Nc3 dxe4 Nxe4 Bf5", weight = 16),
        line("B19", "Caro-Kann: Classical Main", "e4 c6 d4 d5 Nc3 dxe4 Nxe4 Bf5 Ng3 Bg6 h4 h6", weight = 12),

        // --- Other 1. e4 Defenses ---
        line("B01", "Scandinavian Defense", "e4 d5", weight = 10),
        line("B01", "Scandinavian: Main Line", "e4 d5 exd5 Qxd5 Nc3 Qa5", weight = 9),
        line("B02", "Alekhine Defense", "e4 Nf6", weight = 5),
        line("B06", "Modern Defense", "e4 g6", weight = 6),
        line("B07", "Pirc Defense", "e4 d6 d4 Nf6 Nc3", weight = 9),
        line("B07", "Pirc: Austrian Attack", "e4 d6 d4 Nf6 Nc3 g6 f4", weight = 7),

        // --- Queen's Pawn (1. d4) ---
        line("A40", "Queen's Pawn Game", "d4", weight = 36),
        line("D00", "London System", "d4 d5 Bf4", weight = 18),
        line("D00", "London System: Classical", "d4 d5 Nf3 Nf6 Bf4", weight = 16),
        line("D00", "London: Main Setup", "d4 d5 Bf4 Nf6 e3 c5 c3 Nc6 Nf3", weight = 12),
        line("D02", "London System (Nf3)", "d4 Nf6 Nf3 d5 Bf4", weight = 14),
        line("D02", "London: e6 Setup", "d4 d5 Nf3 Nf6 Bf4 e6 e3 c5 c3", weight = 12),
        line("D04", "Colle System", "d4 d5 Nf3 Nf6 e3 e6 Bd3", weight = 6),
        line("A45", "Trompowsky Attack", "d4 Nf6 Bg5", weight = 7),
        line("D06", "Queen's Gambit", "d4 d5 c4", weight = 28),
        line("D07", "QGD: Chigorin Defense", "d4 d5 c4 Nc6", weight = 5),
        line("D10", "Slav Defense", "d4 d5 c4 c6", weight = 18),
        line("D11", "Slav: Quiet Setup", "d4 d5 c4 c6 Nf3 Nf6 e3", weight = 12),
        line("D15", "Slav: Main Line", "d4 d5 c4 c6 Nf3 Nf6 Nc3", weight = 16),
        line("D17", "Slav: Czech", "d4 d5 c4 c6 Nf3 Nf6 Nc3 dxc4 a4 Bf5", weight = 12),
        line("D20", "Queen's Gambit Accepted", "d4 d5 c4 dxc4", weight = 11),
        line("D27", "QGA: Classical", "d4 d5 c4 dxc4 Nf3 Nf6 e3 e6 Bxc4 c5", weight = 9),
        line("D30", "Queen's Gambit Declined", "d4 d5 c4 e6", weight = 24),
        line("D32", "Tarrasch Defense", "d4 d5 c4 e6 Nc3 c5", weight = 8),
        line("D35", "QGD: Exchange", "d4 d5 c4 e6 Nc3 Nf6 cxd5 exd5", weight = 13),
        line("D37", "QGD: Classical", "d4 d5 c4 e6 Nc3 Nf6 Nf3", weight = 16),
        line("D38", "QGD: Ragozin", "d4 d5 c4 e6 Nc3 Nf6 Nf3 Bb4", weight = 12),
        line("D43", "Semi-Slav Defense", "d4 d5 c4 e6 Nc3 Nf6 Nf3 c6", weight = 15),
        line("D45", "Semi-Slav: Meran Setup", "d4 d5 c4 e6 Nc3 Nf6 Nf3 c6 e3 Nbd7", weight = 12),
        line("D50", "QGD: Modern Variation", "d4 d5 c4 e6 Nc3 Nf6 Bg5", weight = 14),
        line("D53", "QGD: Tartakower Prep", "d4 d5 c4 e6 Nc3 Nf6 Bg5 Be7 e3 O-O", weight = 12),

        // --- Indian Defenses (1. d4 Nf6) ---
        line("A45", "Indian Defense", "d4 Nf6", weight = 28),
        line("A57", "Benko Gambit", "d4 Nf6 c4 c5 d5 b5", weight = 5),
        line("A60", "Modern Benoni", "d4 Nf6 c4 c5 d5 e6", weight = 7),
        line("A80", "Dutch Defense", "d4 f5", weight = 6),
        line("E00", "Catalan Opening", "d4 Nf6 c4 e6 g3", weight = 16),
        line("E04", "Catalan: Open", "d4 Nf6 c4 e6 g3 d5 Bg2 dxc4", weight = 12),
        line("E06", "Catalan: Closed", "d4 Nf6 c4 e6 g3 d5 Bg2 Be7 Nf3 O-O", weight = 12),
        line("E12", "Queen's Indian Defense", "d4 Nf6 c4 e6 Nf3 b6", weight = 12),
        line("E15", "Queen's Indian: Main", "d4 Nf6 c4 e6 Nf3 b6 g3 Ba6", weight = 10),
        line("E20", "Nimzo-Indian Defense", "d4 Nf6 c4 e6 Nc3 Bb4", weight = 18),
        line("E32", "Nimzo-Indian: Classical", "d4 Nf6 c4 e6 Nc3 Bb4 Qc2", weight = 12),
        line("E46", "Nimzo-Indian: Rubinstein", "d4 Nf6 c4 e6 Nc3 Bb4 e3 O-O", weight = 13),
        line("E60", "King's Indian Defense", "d4 Nf6 c4 g6", weight = 18),
        line("E61", "King's Indian: Classical", "d4 Nf6 c4 g6 Nc3 Bg7 e4 d6", weight = 16),
        line("E70", "King's Indian: Main", "d4 Nf6 c4 g6 Nc3 Bg7 e4 d6 Nf3 O-O", weight = 14),
        line("E80", "King's Indian: Samisch", "d4 Nf6 c4 g6 Nc3 Bg7 e4 d6 f3", weight = 8),
        line("D80", "Grunfeld Defense", "d4 Nf6 c4 g6 Nc3 d5", weight = 14),
        line("D85", "Grunfeld: Exchange", "d4 Nf6 c4 g6 Nc3 d5 cxd5 Nxd5 e4 Nxc3 bxc3", weight = 12),

        // --- Flank Openings (1. c4, 1. Nf3) ---
        line("A00", "Polish Opening", "b4", weight = 1),
        line("A01", "Nimzo-Larsen Attack", "b3", weight = 3),
        line("A02", "Bird Opening", "f4", weight = 2),
        line("A04", "Reti Opening", "Nf3", weight = 22),
        line("A05", "King's Indian Attack", "Nf3 Nf6 g3", weight = 10),
        line("A06", "Zukertort Opening", "Nf3 d5", weight = 16),
        line("A09", "Reti Gambit", "Nf3 d5 c4", weight = 12),
        line("A09", "Reti: Advance", "Nf3 d5 c4 d4 e3 Nc6 exd4 Nxd4", weight = 9),
        line("A10", "English Opening", "c4", weight = 22),
        line("A13", "English: Agincourt", "c4 e6 Nc3 d5 d4 Nf6", weight = 12),
        line("A15", "English: Anglo-Indian", "c4 Nf6", weight = 16),
        line("A16", "English: Anglo-Indian Nc3", "c4 Nf6 Nc3 d5 cxd5 Nxd5", weight = 10),
        line("A20", "English: Reversed Sicilian", "c4 e5", weight = 16),
        line("A21", "English: Reversed Sicilian Nc3", "c4 e5 Nc3 Nf6 Nf3 Nc6", weight = 12),
        line("A22", "English: Bremen", "c4 e5 Nc3 Nf6 g3 d5 cxd5 Nxd5", weight = 10),
        line("A30", "English: Symmetrical", "c4 c5", weight = 14),
        line("A34", "English: Symmetrical Main", "c4 c5 Nc3 Nc6 g3 g6 Bg2 Bg7", weight = 11)
    )

    val entryCount: Int get() = ENTRIES.size

    private val positionMoveIndex: Map<String, List<BookMoveCandidate>> by lazy {
        val buckets = HashMap<String, LinkedHashMap<String, BookMoveCandidate>>(512)
        for (entry in ENTRIES) {
            var curFen = ChessEngineHelper.INITIAL_FEN
            val maxPly = minOf(entry.moves.size, DEFAULT_MAX_BOOK_PLY)
            for (ply in 0 until maxPly) {
                val targetSan = entry.moves[ply]
                val resolved = findMoveMatchingSan(curFen, targetSan) ?: break
                val posKey = ChessEngineHelper.positionKey(curFen)
                val byUci = buckets.getOrPut(posKey) { LinkedHashMap() }
                val existing = byUci[resolved.uci]
                if (existing == null) {
                    byUci[resolved.uci] = BookMoveCandidate(
                        uci = resolved.uci,
                        fromSquare = resolved.uci.substring(0, 2),
                        toSquare = resolved.uci.substring(2, 4),
                        promotion = if (resolved.uci.length >= 5) resolved.uci.substring(4, 5) else null,
                        san = resolved.san,
                        weight = entry.weight,
                        eco = entry.eco,
                        name = entry.name
                    )
                } else {
                    byUci[resolved.uci] = existing.copy(weight = existing.weight + entry.weight)
                }
                curFen = resolved.newFen
            }
        }
        buckets.mapValues { (_, byUci) ->
            byUci.values.sortedByDescending { it.weight }
        }
    }

    /**
     * Resolves a normalized SAN token in [fen] to its legal [ChessMoveResult], or null if illegal.
     */
    private fun findMoveMatchingSan(fen: String, expectedNormSan: String): ChessMoveResult? {
        val pieces = ChessEngineHelper.getBoardPieces(fen)
        val board = com.github.bhlangonijr.chesslib.Board()
        if (runCatching { board.loadFromFen(fen) }.isFailure) return null
        val turnSide = if (board.sideToMove == com.github.bhlangonijr.chesslib.Side.WHITE) {
            ChessSide.WHITE
        } else {
            ChessSide.BLACK
        }
        for ((sq, piece) in pieces) {
            if (piece.side != turnSide) continue
            val targets = ChessEngineHelper.getLegalTargetsFrom(fen, sq)
            for (target in targets) {
                val promoOptions = if (target.isPromotion) listOf("q", "r", "b", "n") else listOf(null)
                for (promo in promoOptions) {
                    val res = ChessEngineHelper.applyMove(fen, emptyList(), sq, target.toSquare, promo) ?: continue
                    if (normalizeSan(res.san) == expectedNormSan) {
                        return res
                    }
                }
            }
        }
        return null
    }

    /**
     * Returns all weighted legal opening book moves available from [fen] within [DEFAULT_MAX_BOOK_PLY].
     */
    fun getWeightedCandidates(fen: String): List<BookMoveCandidate> {
        val safeFen = fen.trim().ifBlank { ChessEngineHelper.INITIAL_FEN }
        val key = ChessEngineHelper.positionKey(safeFen)
        return positionMoveIndex[key].orEmpty()
    }

    /**
     * Chooses a weighted random book move from [fen] when still in the opening phase
     * (`fullMoveNumber <= maxFullMoves`, default 6 full moves = 12 plies).
     */
    fun chooseWeightedMove(
        fen: String,
        rng: Random = Random(),
        maxFullMoves: Int = 6
    ): BookMoveCandidate? {
        val safeFen = fen.trim().ifBlank { ChessEngineHelper.INITIAL_FEN }
        val fullMoveNum = safeFen.split(Regex("\\s+")).getOrNull(5)?.toIntOrNull() ?: 1
        if (fullMoveNum > maxFullMoves) return null
        val candidates = getWeightedCandidates(safeFen)
        if (candidates.isEmpty()) return null
        val totalWeight = candidates.sumOf { it.weight.toLong() }
        if (totalWeight <= 0L) return null
        var pick = (rng.nextDouble() * totalWeight).toLong()
        for (c in candidates) {
            pick -= c.weight.toLong()
            if (pick < 0L) return c
        }
        return candidates.first()
    }

    /**
     * Returns the deepest matching ECO opening for the given game SAN move history.
     * Returns null only if no move was played or move 1 is an uncatalogued irregular opening.
     */
    fun identify(moveHistorySan: List<String>): OpeningMatch? {
        if (moveHistorySan.isEmpty()) return null
        val norm = moveHistorySan.take(14).map { normalizeSan(it) }
        var best: BookEntry? = null
        for (entry in ENTRIES) {
            if (entry.moves.size > norm.size) continue
            if (best != null && entry.moves.size <= best.moves.size) continue
            var matches = true
            for (i in entry.moves.indices) {
                if (norm[i] != entry.moves[i]) {
                    matches = false
                    break
                }
            }
            if (matches) {
                best = entry
            }
        }
        return best?.let {
            OpeningMatch(eco = it.eco, name = it.name, bookPlyCount = it.moves.size)
        }
    }

    /** Exposes `(name, moves)` pairs for unit-test legality verification of every book entry. */
    fun allEntriesForVerification(): List<Pair<String, List<String>>> =
        ENTRIES.map { "${it.eco} ${it.name}" to it.moves }
}
