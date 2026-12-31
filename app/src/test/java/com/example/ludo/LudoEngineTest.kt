package com.example.ludo

import com.example.admin.AdminPinHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
    fun tripleSixForfeitRemovedAndThirdRollInOneToFiveContinuesTurn() {
        val activeSeats = listOf(0, 2)
        val initial = LudoGameState(
            seq = 5,
            turnSeat = 0,
            phase = LudoGamePhase.ROLL,
            consecutiveSixes = 2,
            tokens = mapOf(0 to listOf(0, -1, -1, -1), 2 to listOf(-1, -1, -1, -1))
        )
        val outcome = LudoEngine.applyRoll(initial, seat = 0, dice = 4, activeSeats = activeSeats, nowMs = 1000L)
        assertNotNull(outcome)
        assertFalse(outcome!!.wasTripleSix)
        assertEquals(0, outcome.nextState.turnSeat)
        assertEquals(LudoGamePhase.MOVE, outcome.nextState.phase)
        assertEquals(0, outcome.nextState.consecutiveSixes)
        assertEquals(LudoActionType.ROLL, outcome.nextState.lastAction.type)
        assertEquals(listOf(0), outcome.validTokenIndices)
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

        val invite = LudoInviteCodec.formatInviteMessage("4829")
        assertEquals("🎲 Join my Ludo Room: 4829", invite)
        assertEquals("4829", LudoInviteCodec.extractRoomCode(invite))
        assertNull(LudoInviteCodec.extractRoomCode("Hello world"))
    }

    @Test
    fun adminNoTripleSixPenaltyAllowsThirdSixAndKeepsTurn() {
        val activeSeats = listOf(0, 2)
        val initial = LudoGameState(
            seq = 5,
            turnSeat = 0,
            phase = LudoGamePhase.ROLL,
            consecutiveSixes = 2,
            tokens = mapOf(0 to listOf(0, -1, -1, -1), 2 to listOf(-1, -1, -1, -1))
        )
        val outcome = LudoEngine.applyRoll(
            game = initial,
            seat = 0,
            dice = 6,
            activeSeats = activeSeats,
            nowMs = 1500L,
            ignoreTripleSixPenalty = true
        )
        assertNotNull(outcome)
        assertFalse(outcome!!.wasTripleSix)
        assertEquals(0, outcome.nextState.turnSeat)
        assertEquals(LudoGamePhase.MOVE, outcome.nextState.phase)
        assertEquals(6, outcome.nextState.diceValue)
    }

    @Test
    fun adminTokenShieldPreventsOpponentCaptureOnNonSafeTile() {
        val activeSeats = listOf(0, 2)
        // Seat 2 is shielded at step 2 (global 28, non-safe); Seat 0 lands on global 28 with dice 3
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
        val move = LudoEngine.applyMove(
            game = game,
            seat = 0,
            tokenIdx = 0,
            activeSeats = activeSeats,
            nowMs = 2000L,
            shieldedSeats = setOf(2)
        )
        assertNotNull(move)
        assertFalse(move!!.captured)
        assertEquals(2, move.nextState.tokensForSeat(2)[0]) // Shielded token remains safe on board!
        assertEquals(28, move.nextState.tokensForSeat(0)[0])
        assertEquals(2, move.nextState.turnSeat) // Opponent does NOT get capture bonus turn
    }

    @Test
    fun adminAutoLuckyPrioritizesHomeThenCaptureThenUnlockThenSafe() {
        // Priority 1: exact Home entry (52 + 4 = 56) beats Capture on 3 and Unlock on 6
        val homeGame = LudoGameState(
            turnSeat = 0,
            phase = LudoGamePhase.ROLL,
            tokens = mapOf(
                0 to listOf(-1, 52, 25, -1),
                2 to listOf(2, -1, -1, -1) // global 28 -> seat 0 at 25 could capture on 3
            )
        )
        assertEquals(4, LudoEngine.pickSmartAdminDice(homeGame, seat = 0))

        // Priority 2: capture opponent (25 + 3 = 28) beats unlock on 6
        val captureGame = LudoGameState(
            turnSeat = 0,
            phase = LudoGamePhase.ROLL,
            tokens = mapOf(
                0 to listOf(-1, 10, 25, -1),
                2 to listOf(2, -1, -1, -1)
            )
        )
        assertEquals(3, LudoEngine.pickSmartAdminDice(captureGame, seat = 0))

        // Priority 3: unlock token from base on 6 when no home or capture available
        val unlockGame = LudoGameState(
            turnSeat = 0,
            phase = LudoGamePhase.ROLL,
            tokens = mapOf(
                0 to listOf(-1, -1, -1, -1),
                2 to listOf(-1, -1, -1, -1)
            )
        )
        assertEquals(6, LudoEngine.pickSmartAdminDice(unlockGame, seat = 0))
    }

    @Test
    fun adminInstantTokenToolsWorkPurelyAndCleanly() {
        val activeSeats = listOf(0, 2)
        val baseGame = LudoGameState(
            seq = 12,
            turnSeat = 2,
            phase = LudoGamePhase.ROLL,
            tokens = mapOf(
                0 to listOf(-1, 14, -1, -1),
                2 to listOf(5, -1, -1, -1)
            )
        )

        val unlocked = LudoEngine.applyForceUnlockToken(baseGame, seat = 0, nowMs = 3000L)
        assertNotNull(unlocked)
        assertEquals(0, unlocked!!.tokensForSeat(0)[0])
        assertEquals(13L, unlocked.seq)

        val extraTurn = LudoEngine.applyGrantExtraTurn(unlocked, seat = 0, nowMs = 3100L)
        assertNotNull(extraTurn)
        assertEquals(0, extraTurn!!.turnSeat)
        assertEquals(LudoGamePhase.ROLL, extraTurn.phase)

        val jumpedHome = LudoEngine.applyJumpTokenHome(extraTurn, seat = 0, activeSeats = activeSeats, nowMs = 3200L)
        assertNotNull(jumpedHome)
        // Token 1 was furthest (step 14), so it jumps straight into HOME_STEP (56)
        assertEquals(LudoEngine.HOME_STEP, jumpedHome!!.nextState.tokensForSeat(0)[1])
    }

    @Test
    fun adminPinHasherProducesSaltedSha256AndVerifiesAccurately() {
        val hashA = AdminPinHasher.hashPin(uid = "admin_uid_1", rawPin = "2468")
        val hashB = AdminPinHasher.hashPin(uid = "admin_uid_2", rawPin = "2468")
        assertEquals(64, hashA.length)
        assertNotEquals(hashA, hashB)
        assertTrue(AdminPinHasher.verifyPin("admin_uid_1", "2468", hashA))
        assertFalse(AdminPinHasher.verifyPin("admin_uid_1", "1111", hashA))
        assertTrue(AdminPinHasher.verifyPin("admin_uid_1", "", ""))
    }

    @Test
    fun sixPlayerUniform78TileLoopGeometryAndRulesWorkEndToEnd() {
        assertEquals(78, LudoEngine.outerLoopSize(isSixPlayer = true))
        assertEquals(76, LudoEngine.outerLastStep(isSixPlayer = true))
        assertEquals(77, LudoEngine.homeLaneStartStep(isSixPlayer = true))
        assertEquals(81, LudoEngine.homeLaneEndStep(isSixPlayer = true))
        assertEquals(82, LudoEngine.homeStep(isSixPlayer = true))
        assertEquals(listOf(0, 13, 26, 39, 52, 65), LudoEngine.SIX_SEAT_START_OFFSETS.toList())
        assertEquals(setOf(8, 21, 34, 47, 60, 73), LudoEngine.SIX_STAR_GLOBAL_INDICES)

        // All 78 outer track tiles on HexLudoGeometry must be unique, uniform arm rectangles (no corner wedge!)
        val geom = HexLudoGeometry(boardSize = 1000f, anchorSeat = 0)
        val uniqueCenters = (0 until LudoEngine.SIX_OUTER_LOOP_SIZE)
            .map { idx -> geom.outerTileCenter(idx) }
            .map { pt -> "${(pt.x * 10f).toInt()},${(pt.y * 10f).toInt()}" }
            .toSet()
        assertEquals(78, uniqueCenters.size)

        // Adjacent global indices step smoothly without large jumps across arm junctions
        val firstEdgeDist = kotlin.math.hypot(
            geom.outerTileCenter(5).x - geom.outerTileCenter(4).x,
            geom.outerTileCenter(5).y - geom.outerTileCenter(4).y
        )
        assertTrue("Direct arm-to-arm transition distance should stay compact, got $firstEdgeDist", firstEdgeDist < geom.colW * 2.2f)

        // Test capture & home entry in 6-player mode
        val activeSeats = listOf(0, 1, 2, 3, 4, 5)
        // Seat 1 at step 0 -> global 13; step 1 -> global 14 (non-safe). Seat 0 at step 12 + dice 2 -> step 14 (global 14) captures!
        val captureGame = LudoGameState(
            seq = 10,
            turnSeat = 0,
            phase = LudoGamePhase.MOVE,
            diceValue = 2,
            tokens = mapOf(
                0 to listOf(12, -1, -1, -1),
                1 to listOf(1, -1, -1, -1)
            )
        )
        val capOutcome = LudoEngine.applyMove(captureGame, seat = 0, tokenIdx = 0, activeSeats = activeSeats, nowMs = 1000L, isSixPlayer = true)
        assertNotNull(capOutcome)
        assertTrue(capOutcome!!.captured)
        assertEquals(LudoEngine.BASE_STEP, capOutcome.nextState.tokensForSeat(1)[0])
        assertEquals(0, capOutcome.nextState.turnSeat)
    }

    @Test
    fun diceTumbleScheduleDeceleratesAndTransitionsIntoTargetFace() {
        assertEquals(370L, LUDO_DICE_TUMBLE_DELAYS_MS.sum())
        assertTrue(LUDO_DICE_TUMBLE_DELAYS_MS.zipWithNext().all { (a, b) -> a >= b })

        for (target in 1..6) {
            val seq = buildDeceleratingTumbleSequence(targetFace = target, seed = 100L + target)
            assertEquals(LUDO_DICE_TUMBLE_DELAYS_MS.size, seq.size)
            assertTrue(seq.all { it in 1..6 })
            assertTrue(seq.zipWithNext().all { (a, b) -> a != b })
            assertNotEquals(target, seq.last())
        }
    }

    @Test
    fun getNextActivePlayerIndexStrictlySkipsLeftAndRemovedPlayers() {
        val players = listOf(
            LudoPlayer(uid = "p0", seat = 0, status = "ACTIVE", removedByHost = false),
            LudoPlayer(uid = "p1", seat = 1, status = "LEFT", removedByHost = true),
            LudoPlayer(uid = "p2", seat = 2, status = "LEFT", removedByHost = false),
            LudoPlayer(uid = "p3", seat = 3, status = "ACTIVE", removedByHost = false)
        )
        assertEquals(3, LudoEngine.getNextActivePlayerIndex(players, currentSeat = 0))
        assertEquals(0, LudoEngine.getNextActivePlayerIndex(players, currentSeat = 3))
        assertEquals(0, LudoEngine.getNextActivePlayerIndex(players, currentSeat = 1, finishOrder = listOf(3)))

        val allRemoved = players.map { it.copy(status = "LEFT", removedByHost = true) }
        assertEquals(-1, LudoEngine.getNextActivePlayerIndex(allRemoved, currentSeat = 0))
    }

    @Test
    fun fastDiceTumbleScheduleAppliesStrictlyToFastScheduleWithoutMutatingNormalSchedule() {
        assertEquals(190L, LUDO_DICE_FAST_TUMBLE_DELAYS_MS.sum())
        assertEquals(370L, LUDO_DICE_TUMBLE_DELAYS_MS.sum())
        assertTrue(LUDO_DICE_FAST_TUMBLE_DELAYS_MS.zipWithNext().all { (a, b) -> a >= b })

        for (target in 1..6) {
            val fastSeq = buildDeceleratingTumbleSequence(
                targetFace = target,
                seed = 77L + target,
                count = LUDO_DICE_FAST_TUMBLE_DELAYS_MS.size
            )
            assertEquals(LUDO_DICE_FAST_TUMBLE_DELAYS_MS.size, fastSeq.size)
            assertTrue(fastSeq.all { it in 1..6 })
            assertTrue(fastSeq.zipWithNext().all { (a, b) -> a != b })
            assertNotEquals(target, fastSeq.last())
        }
    }

    @Test
    fun turnTimeoutConstantsMatch60SecondDeadMansSwitch() {
        assertEquals(60_000L, LudoEngine.TURN_DURATION_MS)
        assertEquals(60, LudoEngine.TURN_DURATION_SECONDS)
    }

    @Test
    fun isTokenInDanger_ignoresProtectedTwoTokenStack() {
        // Seat 0 at step 10 (global 10, non-safe); Seat 2 at step 33 -> global (26+33)%52 = 7 (3 behind global 10)
        val exposedTokens = mapOf(
            0 to listOf(10, -1, -1, -1),
            2 to listOf(33, -1, -1, -1)
        )
        assertTrue(LudoEngine.isTokenInDanger(exposedTokens, seat = 0, step = 10))

        // Stack two seat-0 tokens on step 10 -> invincible block, no longer in danger
        val stackedTokens = mapOf(
            0 to listOf(10, 10, -1, -1),
            2 to listOf(33, -1, -1, -1)
        )
        assertFalse(LudoEngine.isTokenInDanger(stackedTokens, seat = 0, step = 10))
    }
}
