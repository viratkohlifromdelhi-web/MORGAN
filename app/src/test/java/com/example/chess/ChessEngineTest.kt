package com.example.chess

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessEngineTest {

    @Test
    fun `pesto static eval starting position is nearly equal`() {
        val eval = ChessEvaluator.evaluateStaticWhite(ChessEngineHelper.INITIAL_FEN)
        // Tempo bonus for White to move is +10 cp
        assertTrue("Expected starting eval near 0..25cp, got $eval", eval in -25..25)
    }

    @Test
    fun `pesto static eval detects material advantages`() {
        // White up a Queen (Black queen removed from d8)
        val whiteUpQueenFen = "rnb1kbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        val qEval = ChessEvaluator.evaluateStaticWhite(whiteUpQueenFen)
        assertTrue("Expected White +Q eval > 850, got $qEval", qEval > 850)

        // Black up a Rook (White rook removed from a1)
        val blackUpRookFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/1NBQKBNR w Kkq - 0 1"
        val rEval = ChessEvaluator.evaluateStaticWhite(blackUpRookFen)
        assertTrue("Expected Black +R eval < -400, got $rEval", rEval < -400)
    }

    @Test
    fun `alpha beta search finds forced mate in one`() {
        // Scholar's mate setup: White to play Qxf7#
        val fen = "r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4"
        val result = ChessEvaluator.evaluatePosition(fen, maxDepth = 2, maxTimeMs = 1_000L)
        assertEquals("h5f7", result.bestMoveUci)
        assertEquals(1, result.mateIn)
        assertTrue(result.bestMoveSan.contains("#"))
    }

    @Test
    fun `alpha beta search captures hanging queen`() {
        // Black Queen hanging on d5, White Rook on d1 can capture cleanly
        val fen = "4k3/8/8/3q4/8/8/8/3R1K2 w - - 0 1"
        val result = ChessEvaluator.evaluatePosition(fen, maxDepth = 2, maxTimeMs = 1_000L)
        assertEquals("d1d5", result.bestMoveUci)
        assertTrue("Expected huge advantage after Rxd5, got ${result.cpWhite}", result.cpWhite > 400)
    }

    @Test
    fun `lichess win percent and accuracy formulas match reference math`() {
        // Win% exact symmetry and midpoint
        assertEquals(50.0, ChessGameAnalyzer.winPercentFromCp(0), 0.001)
        val plus500 = ChessGameAnalyzer.winPercentFromCp(500)
        val minus500 = ChessGameAnalyzer.winPercentFromCp(-500)
        assertEquals(100.0, plus500 + minus500, 0.001)
        assertTrue("Expected +500cp win% ~86.3%, got $plus500", plus500 in 85.5..87.0)

        // Accuracy% exact values
        assertEquals(100.0, ChessGameAnalyzer.moveAccuracyPercent(50.0, 52.0), 0.001)
        assertEquals(100.0, ChessGameAnalyzer.moveAccuracyPercent(50.0, 50.0), 0.001)
        val smallLoss = ChessGameAnalyzer.moveAccuracyPercent(55.0, 52.0) // 3% win loss
        val blunderLoss = ChessGameAnalyzer.moveAccuracyPercent(60.0, 20.0) // 40% win loss
        assertTrue("Expected small loss accuracy > 85%, got $smallLoss", smallLoss > 85.0)
        assertTrue("Expected blunder loss accuracy < 30%, got $blunderLoss", blunderLoss < 30.0)
    }

    @Test
    fun `eco opening book identifies standard lines`() {
        val italian = ChessOpeningBook.identify(listOf("e4", "e5", "Nf3", "Nc6", "Bc4", "Bc5"))
        assertNotNull(italian)
        assertEquals("C50", italian!!.eco)
        assertEquals("Italian Game", italian.name)

        val najdorf = ChessOpeningBook.identify(
            listOf("e4", "c5", "Nf3", "d6", "d4", "cxd4", "Nxd4", "Nf6", "Nc3", "a6")
        )
        assertNotNull(najdorf)
        assertEquals("B90", najdorf!!.eco)
        assertEquals("Sicilian: Najdorf", najdorf.name)

        val london = ChessOpeningBook.identify(listOf("d4", "d5", "Bf4", "Nf6"))
        assertNotNull(london)
        assertEquals("D00", london!!.eco)
        assertEquals("London System", london.name)
    }

    @Test
    fun `glicko2 rating engine obeys mathematical invariants`() {
        // Draw between equal players keeps rating unchanged and reduces RD
        val eqDraw = ChessRatingEngine.updateRating(
            playerRating = 1000.0,
            playerRd = 200.0,
            opponentRating = 1000.0,
            opponentRd = 200.0,
            score = 0.5
        )
        assertEquals(1000, eqDraw.newRating)
        assertTrue("RD should decrease after game", eqDraw.newRd < 200.0)

        // Beating a stronger opponent yields larger gain than beating a weaker opponent
        val beatStrong = ChessRatingEngine.updateRating(
            playerRating = 1000.0,
            playerRd = 150.0,
            opponentRating = 1300.0,
            opponentRd = 100.0,
            score = 1.0
        )
        val beatWeak = ChessRatingEngine.updateRating(
            playerRating = 1000.0,
            playerRd = 150.0,
            opponentRating = 700.0,
            opponentRd = 100.0,
            score = 1.0
        )
        assertTrue(beatStrong.ratingDelta > beatWeak.ratingDelta)
        assertTrue(beatStrong.ratingDelta > 0)

        // Provisional player (RD=350) adjusts faster than established player (RD=60)
        val provisionalWin = ChessRatingEngine.updateRating(
            playerRating = 1000.0,
            playerRd = 350.0,
            opponentRating = 1000.0,
            opponentRd = 100.0,
            score = 1.0
        )
        val establishedWin = ChessRatingEngine.updateRating(
            playerRating = 1000.0,
            playerRd = 60.0,
            opponentRating = 1000.0,
            opponentRd = 100.0,
            score = 1.0
        )
        assertTrue(provisionalWin.ratingDelta > establishedWin.ratingDelta)
    }

    @Test
    fun `game analyzer evaluates fools mate accurately offline`() = runTest {
        val report = ChessGameAnalyzer.analyzeGame(
            moveHistorySan = listOf("f3", "e5", "g4", "Qh4#"),
            useCloud = false,
            localDepth = 2,
            localTimeMs = 400L
        )
        assertEquals(4, report.moves.size)
        assertEquals(5, report.evalCurveWhiteWinPct.size)
        // Final position after Qh4# is checkmate for Black (~0% White win probability)
        assertTrue(
            "Expected White win% near 0 after Qh4#, got ${report.evalCurveWhiteWinPct.last()}",
            report.evalCurveWhiteWinPct.last() <= 5
        )
        // White blundered into mate in 1 on g4
        assertTrue(
            "Expected White to have at least 1 blunder/mistake, got bl=${report.whiteStats.blunders} mi=${report.whiteStats.mistakes}",
            (report.whiteStats.blunders + report.whiteStats.mistakes) >= 1
        )
        // Black played cleanly and beat White's accuracy convincingly
        assertTrue(
            "Expected Black accuracy (${report.blackStats.accuracyPercent}) > White (${report.whiteStats.accuracyPercent})",
            report.blackStats.accuracyPercent > report.whiteStats.accuracyPercent
        )
    }

    @Test
    fun `search finds forced mate in two`() {
        // Classic back-rank mate in 2: 1. Re8+ Rxe8 2. Rxe8#
        val fen = "2r3k1/5ppp/8/8/8/8/4R3/4R1K1 w - - 0 1"
        val result = ChessEvaluator.evaluatePosition(fen, maxDepth = 4, maxTimeMs = 2_000L)
        assertTrue(
            "Expected forced mate in 2 (+M2), got ${result.formatEval()} (${result.bestMoveSan})",
            result.mateIn == 2
        )
    }

    @Test
    fun `endgame mop up prefers pushing losing king to corner`() {
        // K+Q vs K: Black king trapped on h8 with White king close vs Black king in center e5
        val cornerFen = "7k/5Q2/6K1/8/8/8/8/8 w - - 0 1"
        val centerFen = "8/8/8/4k3/8/8/5Q2/6K1 w - - 0 1"
        val cornerEval = ChessEvaluator.evaluateStaticWhite(cornerFen)
        val centerEval = ChessEvaluator.evaluateStaticWhite(centerFen)
        assertTrue(
            "Expected cornered king ($cornerEval) to score higher than centered king ($centerEval)",
            cornerEval > centerEval
        )
    }

    @Test
    fun `static eval rewards rook on 7th rank and penalizes isolated pawn`() {
        val rook7th = ChessEvaluator.evaluateStaticWhite("4k3/3R4/8/8/8/8/8/4K3 w - - 0 1")
        val rook2nd = ChessEvaluator.evaluateStaticWhite("4k3/8/8/8/8/8/3R4/4K3 w - - 0 1")
        assertTrue(
            "Expected rook on 7th ($rook7th) > rook on 2nd ($rook2nd)",
            rook7th > rook2nd
        )

        // Connected pawns (e4, d4) vs isolated pawns (a4, h4)
        val connected = ChessEvaluator.evaluateStaticWhite("4k3/8/8/8/3PP3/8/8/4K3 w - - 0 1")
        val isolated = ChessEvaluator.evaluateStaticWhite("4k3/8/8/8/P6P/8/8/4K3 w - - 0 1")
        assertTrue(
            "Expected connected center pawns ($connected) > isolated wing pawns ($isolated)",
            connected > isolated
        )
    }
}
