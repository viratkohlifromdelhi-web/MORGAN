package com.example.chess

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Side
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class ChessAiTest {

    private fun normalizeSan(raw: String): String =
        raw.trim().replace("+", "").replace("#", "").replace("!", "").replace("?", "")

    private fun resolveSanMove(fen: String, targetNormSan: String): ChessMoveResult? {
        val board = Board()
        board.loadFromFen(fen)
        val turnSide = if (board.sideToMove == Side.WHITE) ChessSide.WHITE else ChessSide.BLACK
        val pieces = ChessEngineHelper.getBoardPieces(fen)
        for ((sq, info) in pieces) {
            if (info.side != turnSide) continue
            for (target in ChessEngineHelper.getLegalTargetsFrom(fen, sq)) {
                val promos = if (target.isPromotion) listOf("q", "r", "b", "n") else listOf(null)
                for (promo in promos) {
                    val res = ChessEngineHelper.applyMove(fen, emptyList(), sq, target.toSquare, promo) ?: continue
                    if (normalizeSan(res.san) == targetNormSan) return res
                }
            }
        }
        return null
    }

    @Test
    fun `evaluate maintains exact vertical mirror symmetry across 14 diverse positions`() {
        val fens = listOf(
            // 1. Initial position
            ChessEngineHelper.INITIAL_FEN,
            // 2. Italian Game middlegame
            "r1bqk2r/pppp1ppp/2n2n2/2b1p3/2B1P3/3P1N2/PPP2PPP/RNBQK2R w KQkq - 0 5",
            // 3. Sicilian Najdorf tension
            "rnbqkb1r/1p2pppp/p2p1n2/8/3NP3/2N5/PPP2PPP/R1BQKB1R w KQkq - 0 6",
            // 4. Queen's Gambit Declined
            "rnbqkb1r/ppp2ppp/4pn2/3p4/2PP4/2N5/PP2PPPP/R1BQKBNR w KQkq - 2 4",
            // 5. Passed pawn vs rook
            "4k3/8/8/3P4/8/8/4r3/4K3 w - - 0 1",
            // 6. Bishop pair vs knight+bishop
            "4k3/pp3ppp/8/8/3BB3/8/PP3PPP/3n1bK1 w - - 0 1",
            // 7. Doubled and isolated pawns
            "4k3/p5pp/8/p7/P6P/P7/6PP/4K3 w - - 0 1",
            // 8. Connected pawn phalanx & chain
            "4k3/pp3ppp/8/4p3/3PP3/2P5/PP3PPP/4K3 w - - 0 1",
            // 9. Rook on 7th rank & open file
            "2r3k1/3R1ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1",
            // 10. Castled king with intact shield vs exposed king
            "r3k2r/ppp2ppp/2n5/8/8/5N2/PPP2PPP/R4RK1 w kq - 0 10",
            // 11. Endgame mop-up K+Q vs K
            "7k/5Q2/6K1/8/8/8/8/8 w - - 0 1",
            // 12. Black to move with en-passant square set
            "rnbqkbnr/ppp1pppp/8/8/3pP3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 2",
            // 13. Black knight outpost + bishop mobility
            "r2q1rk1/ppp2ppp/2nb1n2/3pp3/4P3/2NP1N2/PPP2PPP/R1BQ1RK1 b - - 0 8",
            // 14. Complex late middlegame
            "2rr2k1/1p3pp1/p3pn1p/3p4/1P1P4/P3PN2/2Q2PPP/2R1R1K1 w - - 0 20"
        )

        val board = Board()
        val mirrorBoard = Board()
        for ((idx, fen) in fens.withIndex()) {
            val mirroredFen = ChessEngineHelper.mirrorFen(fen)
            board.loadFromFen(fen)
            mirrorBoard.loadFromFen(mirroredFen)
            val originalEval = ChessEvaluator.evaluate(board)
            val mirroredEval = ChessEvaluator.evaluate(mirrorBoard)
            assertEquals(
                "Mirror symmetry broken for pos #${idx + 1}: fen=[$fen] mirror=[$mirroredFen]",
                originalEval,
                mirroredEval
            )
        }
    }

    @Test
    fun `isOnlinePvp strictly disables search and returns null across all difficulties`() = runBlocking {
        assertFalse(ChessAi.isSearchAllowed(isOnlinePvp = true))
        assertTrue(ChessAi.isSearchAllowed(isOnlinePvp = false))

        for (diff in ChessAiDifficulty.entries) {
            val res = ChessAi.findBestMove(
                fen = ChessEngineHelper.INITIAL_FEN,
                difficulty = diff,
                isOnlinePvp = true
            )
            assertNull("Expected null when isOnlinePvp=true for $diff", res)
        }
    }

    @Test
    fun `finds forced mate in one for white and black`() = runBlocking {
        // White Scholar's mate: Qxf7#
        val whiteMate1Fen = "r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4"
        val whiteRes = ChessAi.findBestMove(whiteMate1Fen, ChessAiDifficulty.TACTICAL, isOnlinePvp = false)
        assertNotNull(whiteRes)
        assertEquals("h5f7", whiteRes!!.uci)
        assertEquals(1, whiteRes.mateIn)
        assertTrue(whiteRes.san.contains("#"))

        // Black back-rank mate in 1: Re1#
        val blackMate1Fen = "6k1/5ppp/8/8/8/8/5PPP/4r1K1 b - - 0 1"
        val blackRes = ChessAi.findBestMove(blackMate1Fen, ChessAiDifficulty.TACTICAL, isOnlinePvp = false)
        assertNotNull(blackRes)
        assertEquals(-1, blackRes!!.mateIn)
        assertTrue(blackRes.san.contains("#"))
    }

    @Test
    fun `finds forced mate in two and prefers mate in one over longer mate`() = runBlocking {
        // Forced back-rank mate in 2: 1. Re8+ Rxe8 2. Rxe8#
        val mate2Fen = "2r3k1/5ppp/8/8/8/8/4R3/4R1K1 w - - 0 1"
        val mate2Res = ChessAi.findBestMove(mate2Fen, ChessAiDifficulty.TACTICAL, isOnlinePvp = false)
        assertNotNull(mate2Res)
        assertEquals("e2e8", mate2Res!!.uci)
        assertEquals(2, mate2Res.mateIn)

        // Position offering BOTH mate-in-1 (Qg7# or Qh8#) and slower mate-in-2 checks
        val fasterMateFen = "7k/5Q2/6K1/8/8/8/8/8 w - - 0 1"
        val fasterRes = ChessAi.findBestMove(fasterMateFen, ChessAiDifficulty.TACTICAL, isOnlinePvp = false)
        assertNotNull(fasterRes)
        assertEquals(1, fasterRes!!.mateIn)
        assertTrue("Expected immediate mate-in-1 #, got ${fasterRes.san}", fasterRes.san.contains("#"))
    }

    @Test
    fun `wins hanging queen immediately`() = runBlocking {
        val fen = "4k3/8/8/3q4/8/8/8/3R1K2 w - - 0 1"
        val res = ChessAi.findBestMove(fen, ChessAiDifficulty.CLUB, isOnlinePvp = false)
        assertNotNull(res)
        assertEquals("d1d5", res!!.uci)
        assertTrue("Expected strong winning score after Rxd5, got ${res.scoreCpWhite}", res.scoreCpWhite > 400)
    }

    @Test
    fun `quiescence prevents horizon blunder taking defended pawn with queen`() = runBlocking {
        // White Queen on d4 attacking pawn on d5 defended by Black Rook on d8
        val fen = "3r3k/8/8/3p4/3Q4/8/8/4K3 w - - 0 1"
        val res = ChessAi.findBestMove(fen, ChessAiDifficulty.CLUB, isOnlinePvp = false)
        assertNotNull(res)
        assertNotEquals(
            "AI must NOT blunder Queen on defended d5 pawn (Rxd5)!",
            "d4d5",
            res!!.uci
        )
        assertTrue("Expected White to stay clearly winning, got ${res.scoreCpWhite}", res.scoreCpWhite > 200)
    }

    @Test
    fun `avoids stalemate traps when winning`() = runBlocking {
        val winningTraps = listOf(
            "7k/8/4QK2/8/8/8/8/8 w - - 0 1",
            "7k/8/5K2/6Q1/8/8/8/8 w - - 0 1",
            "k7/3R4/1K6/8/8/8/8/8 w - - 0 1"
        )
        for (fen in winningTraps) {
            val res = ChessAi.findBestMove(fen, ChessAiDifficulty.TACTICAL, isOnlinePvp = false)
            assertNotNull("Expected move for $fen", res)
            val after = ChessEngineHelper.applyMove(fen, emptyList(), res!!.fromSquare, res.toSquare, res.promotion)
            assertNotNull("Move ${res.uci} must be legal in $fen", after)
            assertNotEquals(
                "AI stalemated in winning position $fen with ${res.san}",
                ChessEngineHelper.OUTCOME_STALEMATE,
                after!!.gameOutcome
            )
        }
    }

    @Test
    fun `en passant and castling remain fully legal`() = runBlocking {
        // En passant capture d5xd6 (e5->d6 removes d5)
        val epFen = "4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1"
        val epTargets = ChessEngineHelper.getLegalTargetsFrom(epFen, "e5")
        val epMove = epTargets.firstOrNull { it.toSquare == "d6" }
        assertNotNull("Expected en passant e5->d6 target", epMove)
        assertTrue(epMove!!.isEnPassant)
        val epApplied = ChessEngineHelper.applyMove(epFen, emptyList(), "e5", "d6", null)
        assertNotNull(epApplied)
        assertTrue(epApplied!!.isEnPassant)
        assertNull("Captured pawn on d5 must be removed", ChessEngineHelper.getBoardPieces(epApplied.newFen)["d5"])

        // Castling both wings legal and AI returns a legal move
        val castleFen = "r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"
        val kingTargets = ChessEngineHelper.getLegalTargetsFrom(castleFen, "e1")
        assertTrue(kingTargets.any { it.toSquare == "g1" && it.isCastle })
        assertTrue(kingTargets.any { it.toSquare == "c1" && it.isCastle })
        val aiRes = ChessAi.findBestMove(castleFen, ChessAiDifficulty.CLUB, isOnlinePvp = false)
        assertNotNull(aiRes)
        val applied = ChessEngineHelper.applyMove(castleFen, emptyList(), aiRes!!.fromSquare, aiRes.toSquare, aiRes.promotion)
        assertNotNull("AI move ${aiRes.uci} must be legal", applied)
    }

    @Test
    fun `promotion prefers queen when promoting pawn`() = runBlocking {
        val promoFen = "4k3/P7/8/8/8/8/8/4K3 w - - 0 1"
        val res = ChessAi.findBestMove(promoFen, ChessAiDifficulty.CLUB, isOnlinePvp = false)
        assertNotNull(res)
        assertEquals("a7", res!!.fromSquare)
        assertEquals("a8", res.toSquare)
        assertEquals("q", res.promotion)
    }

    @Test
    fun `all opening book entries replay legally and weighted selector works`() {
        assertTrue(
            "Expected at least 50 opening book lines, got ${ChessOpeningBook.entryCount}",
            ChessOpeningBook.entryCount >= 50
        )
        val allEntries = ChessOpeningBook.allEntriesForVerification()
        for ((label, moves) in allEntries) {
            var fen = ChessEngineHelper.INITIAL_FEN
            for ((plyIdx, normSan) in moves.withIndex()) {
                val res = resolveSanMove(fen, normSan)
                assertNotNull(
                    "Illegal opening book move '$normSan' at ply ${plyIdx + 1} in [$label] (fen=$fen)",
                    res
                )
                fen = res!!.newFen
            }
        }

        // Verify weighted random selection covers major classic first moves (e4, d4, c4, Nf3)
        val rng = Random(42L)
        val seenFirstMoves = HashSet<String>()
        repeat(120) {
            val pick = ChessOpeningBook.chooseWeightedMove(ChessEngineHelper.INITIAL_FEN, rng)
            assertNotNull(pick)
            seenFirstMoves.add(pick!!.san)
        }
        assertTrue("Expected e4 in opening book picks: $seenFirstMoves", "e4" in seenFirstMoves)
        assertTrue("Expected d4 in opening book picks: $seenFirstMoves", "d4" in seenFirstMoves)
    }
}
