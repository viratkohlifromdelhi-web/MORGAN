package com.example.ludo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LudoEngineTest {

    @Test
    fun outerLoopHas52UniqueValidGridCoordinates() {
        assertEquals(52, LudoEngine.OUTER_LOOP.size)
        assertEquals(52, LudoEngine.OUTER_LOOP.toSet().size)
        LudoEngine.OUTER_LOOP.forEach { coord ->
            assertTrue("Row out of bounds: $coord", coord.row in 0..14)
            assertTrue("Col out of bounds: $coord", coord.col in 0..14)
        }
        // Verify exact seat start tiles
        assertEquals(GridCoord(6, 1), LudoEngine.stepToGridCoord(0, 0))
        assertEquals(GridCoord(1, 8), LudoEngine.stepToGridCoord(1, 0))
        assertEquals(GridCoord(8, 13), LudoEngine.stepToGridCoord(2, 0))
        assertEquals(GridCoord(13, 6), LudoEngine.stepToGridCoord(3, 0))
    }

    @Test
    fun homeLanesAndHomeCellsMatchExact15x15BoardGeometry() {
        assertEquals(listOf(GridCoord(7, 1), GridCoord(7, 2), GridCoord(7, 3), GridCoord(7, 4), GridCoord(7, 5)), LudoEngine.HOME_LANES[0])
        assertEquals(listOf(GridCoord(1, 7), GridCoord(2, 7), GridCoord(3, 7), GridCoord(4, 7), GridCoord(5, 7)), LudoEngine.HOME_LANES[1])
        assertEquals(listOf(GridCoord(7, 13), GridCoord(7, 12), GridCoord(7, 11), GridCoord(7, 10), GridCoord(7, 9)), LudoEngine.HOME_LANES[2])
        assertEquals(listOf(GridCoord(13, 7), GridCoord(12, 7), GridCoord(11, 7), GridCoord(10, 7), GridCoord(9, 7)), LudoEngine.HOME_LANES[3])

        assertEquals(GridCoord(7, 6), LudoEngine.stepToGridCoord(0, LudoEngine.HOME_STEP))
        assertEquals(GridCoord(6, 7), LudoEngine.stepToGridCoord(1, LudoEngine.HOME_STEP))
        assertEquals(GridCoord(7, 8), LudoEngine.stepToGridCoord(2, LudoEngine.HOME_STEP))
        assertEquals(GridCoord(8, 7), LudoEngine.stepToGridCoord(3, LudoEngine.HOME_STEP))
    }

    @Test
    fun safeSquaresIncludeAllStartsAndStars() {
        assertEquals(setOf(0, 8, 13, 21, 26, 34, 39, 47), LudoEngine.SAFE_GLOBAL_INDICES)
        LudoEngine.SAFE_GLOBAL_INDICES.forEach { idx ->
            assertTrue(LudoEngine.isSafeGlobalTile(idx))
        }
        assertFalse(LudoEngine.isSafeGlobalTile(5))
    }

    @Test
    fun seatOrderAssignsDiagonalSeatsForTwoPlayers() {
        assertEquals(listOf(0, 2), LudoEngine.seatOrderForMaxPlayers(2))
        assertEquals(listOf(0, 1, 2), LudoEngine.seatOrderForMaxPlayers(3))
        assertEquals(listOf(0, 1, 2, 3), LudoEngine.seatOrderForMaxPlayers(4))
        assertEquals(2, LudoEngine.nextAvailableSeat(2, setOf(0)))
        assertNull(LudoEngine.nextAvailableSeat(2, setOf(0, 2)))
    }

    @Test
    fun unlockRequiresRollingSixAndExactHomeEntryPreventsOvershoot() {
        assertFalse(LudoEngine.canTokenMove(LudoEngine.BASE_STEP, 5))
        assertTrue(LudoEngine.canTokenMove(LudoEngine.BASE_STEP, 6))

        assertTrue(LudoEngine.canTokenMove(54, 2))
        assertFalse(LudoEngine.canTokenMove(54, 3))
        assertFalse(LudoEngine.canTokenMove(LudoEngine.HOME_STEP, 1))
    }

    @Test
    fun threeConsecutiveSixesForfeitsTurnImmediately() {
        val activeSeats = listOf(0, 2)
        val initial = LudoGameState(
            seq = 5,
            turnSeat = 0,
            phase = LudoGamePhase.ROLL,
            consecutiveSixes = 2,
            tokens = mapOf(0 to listOf(0, -1, -1, -1), 2 to listOf(-1, -1, -1, -1))
        )
        val outcome = LudoEngine.applyRoll(initial, seat = 0, dice = 6, activeSeats = activeSeats, nowMs = 1000L)
        assertNotNull(outcome)
        assertTrue(outcome!!.wasTripleSix)
        assertEquals(2, outcome.nextState.turnSeat)
        assertEquals(LudoGamePhase.ROLL, outcome.nextState.phase)
        assertEquals(0, outcome.nextState.consecutiveSixes)
        assertEquals(LudoActionType.TRIPLE_SIX, outcome.nextState.lastAction.type)
    }

    @Test
    fun singleOpponentOnNonSafeTileIsCapturedAndGrantsBonusTurn() {
        val activeSeats = listOf(0, 2)
        // Seat 2 at step 0 -> global 26; step 2 -> global 28 (non-safe).
        // Seat 0 at step 25 + dice 3 -> step 28 -> global 28!
        val game = LudoGameState(
            seq = 10,
            turnSeat = 0,
            phase = LudoGamePhase.MOVE,
            diceValue = 3,
            tokens = mapOf(
                0 to listOf(25, -1, -1, -1),
                2 to listOf(2, -1, -1, -1)
            )
        )
        val move = LudoEngine.applyMove(game, seat = 0, tokenIdx = 0, activeSeats = activeSeats, nowMs = 2000L)
        assertNotNull(move)
        assertTrue(move!!.captured)
        assertEquals(LudoEngine.BASE_STEP, move.nextState.tokensForSeat(2)[0])
        assertEquals(28, move.nextState.tokensForSeat(0)[0])
        assertEquals(0, move.nextState.turnSeat) // Bonus turn granted
        assertEquals(LudoActionType.CAPTURE, move.nextState.lastAction.type)
    }

    @Test
    fun stackedOpponentBlockAndSafeSquarePreventCapture() {
        val activeSeats = listOf(0, 2)
        // Two seat-2 tokens stacked at step 2 (global 28) -> protected block!
        val stackedGame = LudoGameState(
            seq = 10,
            turnSeat = 0,
            phase = LudoGamePhase.MOVE,
            diceValue = 3,
            tokens = mapOf(
                0 to listOf(25, -1, -1, -1),
                2 to listOf(2, 2, -1, -1)
            )
        )
        val move = LudoEngine.applyMove(stackedGame, seat = 0, tokenIdx = 0, activeSeats = activeSeats, nowMs = 2000L)
        assertNotNull(move)
        assertFalse(move!!.captured)
        assertEquals(listOf(2, 2, -1, -1), move.nextState.tokensForSeat(2))
        assertEquals(2, move.nextState.turnSeat) // Normal turn pass

        // Safe star tile (global 8): seat 0 lands on step 8 where seat 2 sits at step 34 ((26+34)%52 = 8)
        val safeGame = LudoGameState(
            seq = 11,
            turnSeat = 0,
            phase = LudoGamePhase.MOVE,
            diceValue = 2,
            tokens = mapOf(
                0 to listOf(6, -1, -1, -1),
                2 to listOf(34, -1, -1, -1)
            )
        )
        val safeMove = LudoEngine.applyMove(safeGame, seat = 0, tokenIdx = 0, activeSeats = activeSeats, nowMs = 3000L)
        assertNotNull(safeMove)
        assertFalse(safeMove!!.captured)
        assertEquals(34, safeMove.nextState.tokensForSeat(2)[0])
    }

    @Test
    fun reachingHomeGrantsBonusTurnAndFinishesMatchWhenAllFourArrive() {
        val activeSeats = listOf(0, 2)
        val gameNotDone = LudoGameState(
            seq = 20,
            turnSeat = 0,
            phase = LudoGamePhase.MOVE,
            diceValue = 2,
            tokens = mapOf(
                0 to listOf(54, 10, -1, -1),
                2 to listOf(12, -1, -1, -1)
            )
        )
        val homeMove = LudoEngine.applyMove(gameNotDone, seat = 0, tokenIdx = 0, activeSeats = activeSeats, nowMs = 4000L)
        assertNotNull(homeMove)
        assertTrue(homeMove!!.reachedHome)
        assertFalse(homeMove.matchFinished)
        assertEquals(0, homeMove.nextState.turnSeat) // Bonus roll for reaching Home

        // Now seat 0 brings 4th token home in 2P game -> match finishes!
        val gameFinal = LudoGameState(
            seq = 40,
            turnSeat = 0,
            phase = LudoGamePhase.MOVE,
            diceValue = 1,
            tokens = mapOf(
                0 to listOf(56, 56, 56, 55),
                2 to listOf(12, -1, -1, -1)
            )
        )
        val winMove = LudoEngine.applyMove(gameFinal, seat = 0, tokenIdx = 3, activeSeats = activeSeats, nowMs = 5000L)
        assertNotNull(winMove)
        assertTrue(winMove!!.seatFinishedNow)
        assertTrue(winMove.matchFinished)
        assertEquals(LudoGamePhase.FINISHED, winMove.nextState.phase)
        assertEquals(listOf(0, 2), winMove.nextState.finishOrder)
    }

    @Test
    fun smartAutoMovePrioritizesHomeOverCaptureOverUnlockOverFurthest() {
        val game = LudoGameState(
            turnSeat = 0,
            phase = LudoGamePhase.MOVE,
            diceValue = 6,
            tokens = mapOf(
                0 to listOf(-1, 50, 22, 10),
                // Seat 2 at step 2 -> global 28; seat 0 token 2 at 22+6=28 captures!
                2 to listOf(2, -1, -1, -1)
            )
        )
        // Token 1 is at 50 + 6 = 56 (HOME) -> highest priority
        assertEquals(1, LudoEngine.chooseSmartAutoMove(game, seat = 0, dice = 6))

        // Without home option, token 2 (capture at 28) beats token 0 (unlock) and token 3 (furthest)
        val capturePriorityGame = game.copy(
            tokens = mapOf(
                0 to listOf(-1, 5, 22, 30),
                2 to listOf(2, -1, -1, -1)
            )
        )
        assertEquals(2, LudoEngine.chooseSmartAutoMove(capturePriorityGame, seat = 0, dice = 6))

        // Without capture, unlock beats plain advance
        val unlockPriorityGame = game.copy(
            tokens = mapOf(
                0 to listOf(-1, 5, 10, 30),
                2 to listOf(-1, -1, -1, -1)
            )
        )
        assertEquals(0, LudoEngine.chooseSmartAutoMove(unlockPriorityGame, seat = 0, dice = 6))
    }

    @Test
    fun autoMoveDetectsSingleDistinctChoiceAndInviteCodecRoundTrips() {
        val singleOption = LudoGameState(
            turnSeat = 0,
            phase = LudoGamePhase.MOVE,
            diceValue = 6,
            tokens = mapOf(0 to listOf(-1, -1, -1, -1))
        )
        // All 4 tokens are at BASE_STEP (-1) -> only one distinct step choice -> auto-moves token 0
        assertEquals(0, LudoEngine.findAutoMoveTokenIndex(singleOption, seat = 0, dice = 6))

        val multiOption = LudoGameState(
            turnSeat = 0,
            phase = LudoGamePhase.MOVE,
            diceValue = 6,
            tokens = mapOf(0 to listOf(-1, 4, -1, -1))
        )
        assertNull(LudoEngine.findAutoMoveTokenIndex(multiOption, seat = 0, dice = 6))

        val invite = LudoInviteCodec.formatInviteMessage("K7M9QP")
        assertEquals("🎲 Join my Ludo Room: K7M9QP", invite)
        assertEquals("K7M9QP", LudoInviteCodec.extractRoomCode(invite))
        assertNull(LudoInviteCodec.extractRoomCode("Hello world"))
    }
}
