package com.example.chess

/**
 * Curated ECO opening book (standard SAN move sequences) derived from public-domain chess
 * opening classification (ECO A00–E99). Identifies the deepest matching opening name and
 * book ply count so game analysis properly classifies opening theory moves as `BOOK`.
 */
object ChessOpeningBook {
    data class OpeningMatch(
        val eco: String,
        val name: String,
        val bookPlyCount: Int
    )

    private data class BookEntry(
        val eco: String,
        val name: String,
        val moves: List<String>
    )

    private fun line(eco: String, name: String, sanSeq: String): BookEntry =
        BookEntry(eco, name, sanSeq.trim().split(Regex("\\s+")).map { normalizeSan(it) })

    private fun normalizeSan(raw: String): String =
        raw.trim().replace("+", "").replace("#", "").replace("!", "").replace("?", "")

    private val ENTRIES: List<BookEntry> = listOf(
        // --- King's Pawn (1. e4) ---
        line("C20", "King's Pawn Opening", "e4"),
        line("C20", "King's Pawn Game", "e4 e5"),
        line("C23", "Bishop's Opening", "e4 e5 Bc4"),
        line("C25", "Vienna Game", "e4 e5 Nc3"),
        line("C30", "King's Gambit", "e4 e5 f4"),
        line("C40", "King's Knight Opening", "e4 e5 Nf3"),
        line("C41", "Philidor Defense", "e4 e5 Nf3 d6"),
        line("C42", "Petrov Defense", "e4 e5 Nf3 Nf6"),
        line("C43", "Petrov Modern Attack", "e4 e5 Nf3 Nf6 d4"),
        line("C44", "Scotch Game", "e4 e5 Nf3 Nc6 d4"),
        line("C45", "Scotch Game: Classical", "e4 e5 Nf3 Nc6 d4 exd4 Nxd4 Bc5"),
        line("C46", "Three Knights Game", "e4 e5 Nf3 Nc6 Nc3"),
        line("C47", "Four Knights Game", "e4 e5 Nf3 Nc6 Nc3 Nf6"),
        line("C48", "Four Knights: Spanish", "e4 e5 Nf3 Nc6 Nc3 Nf6 Bb5"),
        line("C49", "Four Knights: Symmetrical", "e4 e5 Nf3 Nc6 Nc3 Nf6 Bb5 Bb4"),
        line("C50", "Italian Game", "e4 e5 Nf3 Nc6 Bc4"),
        line("C51", "Evans Gambit", "e4 e5 Nf3 Nc6 Bc4 Bc5 b4"),
        line("C53", "Giuoco Piano", "e4 e5 Nf3 Nc6 Bc4 Bc5 c3"),
        line("C54", "Giuoco Piano: Classical", "e4 e5 Nf3 Nc6 Bc4 Bc5 c3 Nf6 d4"),
        line("C55", "Two Knights Defense", "e4 e5 Nf3 Nc6 Bc4 Nf6"),
        line("C57", "Fried Liver Attack", "e4 e5 Nf3 Nc6 Bc4 Nf6 Ng5 d5 exd5 Nxd5 Nxf7"),
        line("C58", "Two Knights: Polerio", "e4 e5 Nf3 Nc6 Bc4 Nf6 Ng5 d5 exd5 Na5"),
        line("C60", "Ruy Lopez", "e4 e5 Nf3 Nc6 Bb5"),
        line("C65", "Ruy Lopez: Berlin Defense", "e4 e5 Nf3 Nc6 Bb5 Nf6"),
        line("C68", "Ruy Lopez: Exchange", "e4 e5 Nf3 Nc6 Bb5 a6 Bxc6"),
        line("C70", "Ruy Lopez: Morphy Defense", "e4 e5 Nf3 Nc6 Bb5 a6 Ba4"),
        line("C78", "Ruy Lopez: Closed", "e4 e5 Nf3 Nc6 Bb5 a6 Ba4 Nf6 O-O"),
        line("C80", "Ruy Lopez: Open", "e4 e5 Nf3 Nc6 Bb5 a6 Ba4 Nf6 O-O Nxe4"),
        line("C84", "Ruy Lopez: Main Line", "e4 e5 Nf3 Nc6 Bb5 a6 Ba4 Nf6 O-O Be7"),

        // --- Sicilian Defense (1. e4 c5) ---
        line("B20", "Sicilian Defense", "e4 c5"),
        line("B21", "Sicilian: Smith-Morra Gambit", "e4 c5 d4 cxd4 c3"),
        line("B22", "Sicilian: Alapin Variation", "e4 c5 c3"),
        line("B23", "Sicilian: Closed", "e4 c5 Nc3"),
        line("B27", "Sicilian: Open", "e4 c5 Nf3"),
        line("B30", "Sicilian: Rossolimo", "e4 c5 Nf3 Nc6 Bb5"),
        line("B32", "Sicilian: Open (Nc6)", "e4 c5 Nf3 Nc6 d4 cxd4 Nxd4"),
        line("B33", "Sicilian: Sveshnikov", "e4 c5 Nf3 Nc6 d4 cxd4 Nxd4 Nf6 Nc3 e5"),
        line("B40", "Sicilian: French Variation", "e4 c5 Nf3 e6"),
        line("B42", "Sicilian: Kan", "e4 c5 Nf3 e6 d4 cxd4 Nxd4 a6"),
        line("B50", "Sicilian: Modern", "e4 c5 Nf3 d6"),
        line("B52", "Sicilian: Canal-Sokolsky", "e4 c5 Nf3 d6 Bb5+"),
        line("B54", "Sicilian: Open (d6)", "e4 c5 Nf3 d6 d4 cxd4 Nxd4"),
        line("B70", "Sicilian: Dragon", "e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 g6"),
        line("B80", "Sicilian: Scheveningen", "e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 e6"),
        line("B90", "Sicilian: Najdorf", "e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 a6"),

        // --- French Defense (1. e4 e6) ---
        line("C00", "French Defense", "e4 e6"),
        line("C01", "French: Exchange", "e4 e6 d4 d5 exd5"),
        line("C02", "French: Advance", "e4 e6 d4 d5 e5"),
        line("C03", "French: Tarrasch", "e4 e6 d4 d5 Nd2"),
        line("C11", "French: Classical", "e4 e6 d4 d5 Nc3 Nf6"),
        line("C15", "French: Winawer", "e4 e6 d4 d5 Nc3 Bb4"),

        // --- Caro-Kann Defense (1. e4 c6) ---
        line("B10", "Caro-Kann Defense", "e4 c6"),
        line("B12", "Caro-Kann: Advance", "e4 c6 d4 d5 e5"),
        line("B13", "Caro-Kann: Exchange", "e4 c6 d4 d5 exd5 cxd5"),
        line("B14", "Caro-Kann: Panov Attack", "e4 c6 d4 d5 exd5 cxd5 c4"),
        line("B18", "Caro-Kann: Classical", "e4 c6 d4 d5 Nc3 dxe4 Nxe4 Bf5"),

        // --- Other 1. e4 Defenses ---
        line("B01", "Scandinavian Defense", "e4 d5"),
        line("B01", "Scandinavian: Main Line", "e4 d5 exd5 Qxd5 Nc3 Qa5"),
        line("B02", "Alekhine Defense", "e4 Nf6"),
        line("B06", "Modern Defense", "e4 g6"),
        line("B07", "Pirc Defense", "e4 d6 d4 Nf6 Nc3"),
        line("B07", "Pirc: Austrian Attack", "e4 d6 d4 Nf6 Nc3 g6 f4"),

        // --- Queen's Pawn (1. d4) ---
        line("A40", "Queen's Pawn Game", "d4"),
        line("D00", "London System", "d4 d5 Bf4"),
        line("D00", "London System: Classical", "d4 d5 Nf3 Nf6 Bf4"),
        line("D02", "London System (Nf3)", "d4 Nf6 Nf3 d5 Bf4"),
        line("A45", "Trompowsky Attack", "d4 Nf6 Bg5"),
        line("D06", "Queen's Gambit", "d4 d5 c4"),
        line("D07", "QGD: Chigorin Defense", "d4 d5 c4 Nc6"),
        line("D10", "Slav Defense", "d4 d5 c4 c6"),
        line("D15", "Slav: Main Line", "d4 d5 c4 c6 Nf3 Nf6 Nc3"),
        line("D20", "Queen's Gambit Accepted", "d4 d5 c4 dxc4"),
        line("D30", "Queen's Gambit Declined", "d4 d5 c4 e6"),
        line("D32", "Tarrasch Defense", "d4 d5 c4 e6 Nc3 c5"),
        line("D37", "QGD: Classical", "d4 d5 c4 e6 Nc3 Nf6 Nf3"),
        line("D43", "Semi-Slav Defense", "d4 d5 c4 e6 Nc3 Nf6 Nf3 c6"),
        line("D50", "QGD: Modern Variation", "d4 d5 c4 e6 Nc3 Nf6 Bg5"),

        // --- Indian Defenses (1. d4 Nf6) ---
        line("A45", "Indian Defense", "d4 Nf6"),
        line("A57", "Benko Gambit", "d4 Nf6 c4 c5 d5 b5"),
        line("A60", "Modern Benoni", "d4 Nf6 c4 c5 d5 e6"),
        line("A80", "Dutch Defense", "d4 f5"),
        line("E00", "Catalan Opening", "d4 Nf6 c4 e6 g3"),
        line("E12", "Queen's Indian Defense", "d4 Nf6 c4 e6 Nf3 b6"),
        line("E20", "Nimzo-Indian Defense", "d4 Nf6 c4 e6 Nc3 Bb4"),
        line("E60", "King's Indian Defense", "d4 Nf6 c4 g6"),
        line("E61", "King's Indian: Classical", "d4 Nf6 c4 g6 Nc3 Bg7 e4 d6"),
        line("E80", "King's Indian: Samisch", "d4 Nf6 c4 g6 Nc3 Bg7 e4 d6 f3"),
        line("D80", "Grunfeld Defense", "d4 Nf6 c4 g6 Nc3 d5"),
        line("D85", "Grunfeld: Exchange", "d4 Nf6 c4 g6 Nc3 d5 cxd5 Nxd5 e4 Nxc3 bxc3"),

        // --- Flank Openings ---
        line("A00", "Polish Opening", "b4"),
        line("A01", "Nimzo-Larsen Attack", "b3"),
        line("A02", "Bird Opening", "f4"),
        line("A04", "Reti Opening", "Nf3"),
        line("A05", "King's Indian Attack", "Nf3 Nf6 g3"),
        line("A06", "Zukertort Opening", "Nf3 d5"),
        line("A10", "English Opening", "c4"),
        line("A15", "English: Anglo-Indian", "c4 Nf6"),
        line("A20", "English: Reversed Sicilian", "c4 e5"),
        line("A30", "English: Symmetrical", "c4 c5")
    )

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
}
