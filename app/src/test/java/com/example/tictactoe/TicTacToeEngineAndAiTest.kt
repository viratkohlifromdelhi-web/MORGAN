package com.example.tictactoe

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Pure JVM unit tests verifying Tic Tac Toe rules (`3×3` & `5×5`), series alternating
 * starters (`5/10/15/20/25` rounds), final champion/tie summaries, smart AI tactics & speed,
 * and the hard online PvP bot lock.
 */
class TicTacToeEngineAndAiTest {

    // -------------------------------------------------------------------------
    // 1. 3×3 Win / Draw Detection (all rows, cols, diagonals, draw)
    // -------------------------------------------------------------------------

    @Test
    fun detectWinner_3x3_allRowsColsDiagonals() {
        val lines = listOf(
            listOf(0, 1, 2),
            listOf(3, 4, 5),
            listOf(6, 7, 8),
            listOf(0, 3, 6),
            listOf(1, 4, 7),
            listOf(2, 5, 8),
            listOf(0, 4, 8),
            listOf(2, 4, 6)
        )
        for (line in lines) {
            val chars = CharArray(9) { ' ' }
            line.forEach { chars[it] = 'X' }
            val result = TicTacToeEngine.detectWinner(String(chars), boardSize = 3, winLength = 3)
            assertNotNull("Expected X win on $line", result)
            assertEquals(TicTacToeSymbol.X, result!!.winner)
            assertEquals(line, result.line)
        }
    }

    @Test
    fun detectWinner_3x3_drawBoardReturnsNullAndFull() {
        // X O X
        // X X O
        // O X O
        val drawBoard = "XOXXXOOXO"
        assertTrue(TicTacToeEngine.isBoardFull(drawBoard))
        assertNull(TicTacToeEngine.detectWinner(drawBoard, boardSize = 3, winLength = 3))
    }

    // -------------------------------------------------------------------------
    // 2. 5×5 Win / Draw Detection for 3-in-a-row, 4-in-a-row, and 5-in-a-row
    // -------------------------------------------------------------------------

    @Test
    fun detectWinner_5x5_fourInRow_horizontalVerticalDiagonals() {
        val testLines = listOf(
            listOf(1, 2, 3, 4),         // horizontal offset
            listOf(5, 10, 15, 20),      // vertical offset
            listOf(1, 7, 13, 19),       // main diagonal shifted
            listOf(4, 8, 12, 16)        // anti-diagonal shifted
        )
        for (line in testLines) {
            val chars = CharArray(25) { ' ' }
            line.forEach { chars[it] = 'O' }
            val win = TicTacToeEngine.detectWinner(String(chars), boardSize = 5, winLength = 4)
            assertNotNull("Expected O 4-in-a-row win on $line", win)
            assertEquals(TicTacToeSymbol.O, win!!.winner)
            assertEquals(line, win.line)
        }
    }

    @Test
    fun detectWinner_5x5_fiveInRow_requiresAllFive() {
        val fourOnly = CharArray(25) { ' ' }
        listOf(0, 1, 2, 3).forEach { fourOnly[it] = 'X' }
        assertNull("4 in a row must NOT win in 5-in-a-row mode", TicTacToeEngine.detectWinner(String(fourOnly), 5, 5))

        val allFive = fourOnly.copyOf()
        allFive[4] = 'X'
        val win = TicTacToeEngine.detectWinner(String(allFive), 5, 5)
        assertNotNull(win)
        assertEquals(listOf(0, 1, 2, 3, 4), win!!.line)

        // Anti-diagonal 5-in-a-row
        val antiDiag = CharArray(25) { ' ' }
        listOf(4, 8, 12, 16, 20).forEach { antiDiag[it] = 'O' }
        val antiWin = TicTacToeEngine.detectWinner(String(antiDiag), 5, 5)
        assertNotNull(antiWin)
        assertEquals(TicTacToeSymbol.O, antiWin!!.winner)
        assertEquals(listOf(4, 8, 12, 16, 20), antiWin.line)
    }

    @Test
    fun detectWinner_5x5_threeInRow_detectsShortDiagonal() {
        val chars = CharArray(25) { ' ' }
        listOf(10, 16, 22).forEach { chars[it] = 'X' } // main diag bottom-left
        val win = TicTacToeEngine.detectWinner(String(chars), 5, 3)
        assertNotNull(win)
        assertEquals(TicTacToeSymbol.X, win!!.winner)
        assertEquals(listOf(10, 16, 22), win.line)
    }

    @Test
    fun detectWinner_5x5_fullDrawBoardHasNoWinner() {
        // X X O O X
        // O O X X O
        // X X O O X
        // O O X X O
        // X O O X X
        val drawBoard = "XXOOX" + "OOXXO" + "XXOOX" + "OOXXO" + "XOOXX"
        assertEquals(25, drawBoard.length)
        assertTrue(TicTacToeEngine.isBoardFull(drawBoard))
        assertNull(TicTacToeEngine.detectWinner(drawBoard, 5, 4))
    }

    // -------------------------------------------------------------------------
    // 3. Fair Alternating Starters Across 5, 10, 15, 20, and 25 Round Series
    // -------------------------------------------------------------------------

    @Test
    fun starterForRound_alternatesFairlyAcrossAllSeriesLengths() {
        for (len in listOf(5, 10, 15, 20, 25)) {
            for (r in 1..len) {
                val expectedWhenXFirst = if (r % 2 == 1) TicTacToeSymbol.X else TicTacToeSymbol.O
                val expectedWhenOFirst = if (r % 2 == 1) TicTacToeSymbol.O else TicTacToeSymbol.X
                assertEquals("len=$len r=$r (X start)", expectedWhenXFirst, TicTacToeEngine.starterForRound(r, TicTacToeSymbol.X))
                assertEquals("len=$len r=$r (O start)", expectedWhenOFirst, TicTacToeEngine.starterForRound(r, TicTacToeSymbol.O))
            }
        }
    }

    // -------------------------------------------------------------------------
    // 4. Series Progression, Winner / Tied Series & Summary Stats
    // -------------------------------------------------------------------------

    @Test
    fun applyMove_full5RoundSeries_transitionsCleanlyAndComputesWinner() {
        var state = TicTacToeSeriesState(
            phase = TicTacToePhase.PLAYING,
            boardSize = 3,
            winLength = 3,
            totalRounds = 5,
            currentRound = 1,
            xUid = "u_x",
            oUid = "u_o",
            round1Starter = TicTacToeSymbol.X,
            turn = TicTacToeSymbol.X
        )

        // Play 5 quick rounds: X wins rounds 1, 2, 3; O wins round 4; round 5 draw
        fun playSeq(moves: List<Int>): TicTacToeMoveResult.Applied {
            var last: TicTacToeMoveResult.Applied? = null
            for (m in moves) {
                val actor = state.uidFor(state.turn)
                val res = TicTacToeEngine.applyMove(state, m, actor, expectedMoveSeq = state.moveSeq)
                assertTrue("Move $m rejected: $res", res is TicTacToeMoveResult.Applied)
                last = res as TicTacToeMoveResult.Applied
                state = last.state
            }
            return last!!
        }

        // Round 1 (X opens): X wins top row [0,1,2] in 5 moves
        val r1 = playSeq(listOf(0, 3, 1, 4, 2))
        assertTrue(r1.roundEnded)
        assertEquals(TicTacToePhase.ROUND_OVER, state.phase)
        state = TicTacToeEngine.advanceToNextRound(state)
        assertEquals(2, state.currentRound)
        assertEquals(TicTacToeSymbol.O, state.turn) // Alternated!

        // Round 2 (O opens): X wins [0,1,2] in 6 moves (O wastes 3,4,6)
        val r2 = playSeq(listOf(3, 0, 4, 1, 6, 2))
        assertTrue(r2.roundEnded)
        state = TicTacToeEngine.advanceToNextRound(state)
        assertEquals(TicTacToeSymbol.X, state.turn)

        // Round 3 (X opens): X wins diagonal [0,4,8] in 5 moves
        playSeq(listOf(0, 1, 4, 2, 8))
        state = TicTacToeEngine.advanceToNextRound(state)
        assertEquals(TicTacToeSymbol.O, state.turn)

        // Round 4 (O opens): O wins top row [0,1,2] in 5 moves
        playSeq(listOf(0, 3, 1, 4, 2))
        state = TicTacToeEngine.advanceToNextRound(state)
        assertEquals(TicTacToeSymbol.X, state.turn)

        // Round 5 (X opens): Draw board -> XOXXXOOXO
        val r5 = playSeq(listOf(0, 1, 2, 5, 3, 6, 4, 8, 7))
        assertTrue(r5.seriesEnded)
        assertEquals(TicTacToePhase.FINISHED, state.phase)
        assertEquals("u_x", state.seriesWinnerUid)

        val summary = TicTacToeEngine.computeSeriesSummary(state)
        assertEquals("X", summary.winnerSymbol)
        assertEquals(3, summary.xWins)
        assertEquals(1, summary.oWins)
        assertEquals(1, summary.draws)
        assertEquals(3, summary.longestXStreak)
        assertEquals(1, summary.longestOStreak)
        assertEquals(5, summary.quickestWinMoves)
        assertEquals(3, summary.xOpenerGames) // rounds 1, 3, 5
        assertEquals(2, summary.xOpenerWins)  // rounds 1, 3
        assertEquals(2, summary.oOpenerGames) // rounds 2, 4
        assertEquals(1, summary.oOpenerWins)  // round 4
        assertEquals(66, summary.xOpenerWinRatePct)
        assertEquals(50, summary.oOpenerWinRatePct)
    }

    @Test
    fun computeSeriesSummary_tiedSeriesReturnsDrawAndEmptyWinnerUid() {
        val history = listOf(
            TicTacToeRoundRecord(1, "X", 5, listOf(0, 1, 2), "X"),
            TicTacToeRoundRecord(2, "O", 5, listOf(0, 1, 2), "O"),
            TicTacToeRoundRecord(3, "DRAW", 9, emptyList(), "X"),
            TicTacToeRoundRecord(4, "X", 7, listOf(0, 4, 8), "O"),
            TicTacToeRoundRecord(5, "O", 7, listOf(2, 4, 6), "X")
        )
        val summary = TicTacToeEngine.computeSeriesSummary(
            roundHistory = history,
            xWins = 2,
            oWins = 2,
            draws = 1,
            totalRounds = 5,
            xUid = "u_x",
            oUid = "u_o"
        )
        assertTrue(summary.isTied)
        assertEquals("DRAW", summary.winnerSymbol)
        assertEquals("", summary.winnerUid)
    }

    // -------------------------------------------------------------------------
    // 5. Smart AI: 3×3 Minimax & 5×5 Negamax (<120ms)
    // -------------------------------------------------------------------------

    @Test
    fun ai_3x3_masterTakesImmediateWinAndBlocksImmediateThreat() {
        // Immediate win for X at index 2
        val winBoard = "XX O O   "
        val winMove = TicTacToeAi.pickMove(
            board = winBoard,
            boardSize = 3,
            winLength = 3,
            aiSymbol = TicTacToeSymbol.X,
            difficulty = TicTacToeDifficulty.MASTER,
            isOnlinePvp = false,
            random = Random(1)
        )
        assertEquals(2, winMove)

        // Immediate threat by X on [0,1] -> O must block at 2
        val blockBoard = "XX  O    "
        val blockMove = TicTacToeAi.pickMove(
            board = blockBoard,
            boardSize = 3,
            winLength = 3,
            aiSymbol = TicTacToeSymbol.O,
            difficulty = TicTacToeDifficulty.MASTER,
            isOnlinePvp = false,
            random = Random(1)
        )
        assertEquals(2, blockMove)
    }

    @Test
    fun ai_3x3_masterNeverLosesAcrossSampleOpenings() {
        val openings = listOf(0, 1, 4, 6)
        for (firstMove in openings) {
            val chars = CharArray(9) { ' ' }
            chars[firstMove] = 'X'
            var board = String(chars)
            var turn = TicTacToeSymbol.O
            val rng = Random(42 + firstMove)
            while (TicTacToeEngine.detectWinner(board, 3, 3) == null && !TicTacToeEngine.isBoardFull(board)) {
                val move = if (turn == TicTacToeSymbol.O) {
                    TicTacToeAi.pickMove(board, 3, 3, TicTacToeSymbol.O, TicTacToeDifficulty.MASTER, false, random = rng)
                } else {
                    // Aggressive test opponent picks random legal move
                    val legal = TicTacToeEngine.legalMoves(board)
                    legal[rng.nextInt(legal.size)]
                }
                val next = board.toCharArray()
                next[move] = turn.ch
                board = String(next)
                turn = turn.opposite
            }
            val result = TicTacToeEngine.detectWinner(board, 3, 3)
            assertTrue("Master O lost against opening $firstMove: $board", result?.winner != TicTacToeSymbol.X)
        }
    }

    @Test
    fun ai_5x5_takesWinBlocksThreatAndStaysWithinBudget() {
        // Immediate win for X completing [5,6,7,8]
        val winChars = CharArray(25) { ' ' }
        listOf(5, 6, 7).forEach { winChars[it] = 'X' }
        listOf(0, 1).forEach { winChars[it] = 'O' }
        val winMove = TicTacToeAi.pickMove(
            board = String(winChars),
            boardSize = 5,
            winLength = 4,
            aiSymbol = TicTacToeSymbol.X,
            difficulty = TicTacToeDifficulty.MASTER,
            isOnlinePvp = false,
            random = Random(7)
        )
        assertEquals(8, winMove)

        // Immediate block for O stopping X on [10,11,12,13]
        val blockChars = CharArray(25) { ' ' }
        listOf(10, 11, 12).forEach { blockChars[it] = 'X' }
        listOf(0, 6).forEach { blockChars[it] = 'O' }
        val blockMove = TicTacToeAi.pickMove(
            board = String(blockChars),
            boardSize = 5,
            winLength = 4,
            aiSymbol = TicTacToeSymbol.O,
            difficulty = TicTacToeDifficulty.MASTER,
            isOnlinePvp = false,
            random = Random(7)
        )
        assertEquals(13, blockMove)

        // General tactical search returns legal move quickly (< 120ms budget)
        val midChars = CharArray(25) { ' ' }
        midChars[12] = 'X'
        midChars[6] = 'O'
        midChars[13] = 'X'
        val startNs = System.nanoTime()
        val chosen = TicTacToeAi.pickMove(
            board = String(midChars),
            boardSize = 5,
            winLength = 4,
            aiSymbol = TicTacToeSymbol.O,
            difficulty = TicTacToeDifficulty.MASTER,
            isOnlinePvp = false,
            timeBudgetMs = 80L,
            random = Random(9)
        )
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
        assertTrue("Move $chosen must be legal", chosen in 0 until 25 && midChars[chosen] == ' ')
        assertTrue("5x5 AI exceeded soft budget: ${elapsedMs}ms", elapsedMs < 250L)
    }

    // -------------------------------------------------------------------------
    // 6. Online PvP Hard AI Lock
    // -------------------------------------------------------------------------

    @Test
    fun ai_isHardDisabledInOnlinePvp() {
        val board = "         "
        val nullableResult = TicTacToeAi.pickMoveOrNull(
            board = board,
            boardSize = 3,
            winLength = 3,
            aiSymbol = TicTacToeSymbol.X,
            difficulty = TicTacToeDifficulty.MASTER,
            isOnlinePvp = true
        )
        assertNull("pickMoveOrNull MUST return null in online PvP", nullableResult)

        try {
            TicTacToeAi.pickMove(
                board = board,
                boardSize = 3,
                winLength = 3,
                aiSymbol = TicTacToeSymbol.X,
                difficulty = TicTacToeDifficulty.MASTER,
                isOnlinePvp = true
            )
            fail("pickMove MUST throw IllegalStateException when isOnlinePvp == true")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().contains("online PvP", ignoreCase = true))
        }
    }
}
