package com.example.ludo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom

class LudoDiceRngTest {

    @Test
    fun distributionAndAntiTripleBan_100kDraws() {
        val draws = 100_000
        val random = SecureRandom()
        var bag = PlayerDiceBag()
        val counts = IntArray(7)
        val tripleCounts = IntArray(7)
        var prev2 = 0
        var prev1 = 0

        for (i in 0 until draws) {
            val (face, nextBag) = LudoDiceRng.drawNextRoll(bag = bag, random = random)
            assertTrue("Face out of range: $face", face in 1..6)
            assertTrue("recentRolls exceeded max size 2: ${nextBag.recentRolls}", nextBag.recentRolls.size <= 2)
            counts[face]++
            if (prev2 == face && prev1 == face) {
                tripleCounts[face]++
            }
            prev2 = prev1
            prev1 = face
            bag = nextBag
        }

        val pctSummary = (1..6).joinToString(", ") { f ->
            val pct = counts[f] * 100.0 / draws
            "$f=${"%.2f".format(pct)}% (${counts[f]})"
        }
        val tripleSummary = (1..6).joinToString(", ") { f -> "$f:${tripleCounts[f]}" }
        println("LUDO_RNG_DISTRIBUTION_100K: $pctSummary")
        println("LUDO_RNG_TRIPLES_100K: $tripleSummary")

        for (face in 1..6) {
            val pct = counts[face] * 100.0 / draws
            assertTrue(
                "Face $face percentage $pct% outside [16.0%, 17.4%]",
                pct in 16.0..17.4
            )
            assertEquals("Triple $face-$face-$face must never occur", 0, tripleCounts[face])
        }
    }

    @Test
    fun forcedBlockedFace6_10kTrialsFromFreshBagReturnsStrictly1To5() {
        val trials = 10_000
        val random = SecureRandom()
        var sixCount = 0
        val counts = IntArray(7)

        for (i in 0 until trials) {
            val (face, nextBag) = LudoDiceRng.drawNextRoll(
                bag = PlayerDiceBag(),
                forcedBlockedFace = 6,
                random = random
            )
            assertTrue("forcedBlockedFace=6 must return 1..5, got $face", face in 1..5)
            assertTrue("nextBag.recentRolls size must be <= 2", nextBag.recentRolls.size <= 2)
            if (face == 6) sixCount++
            counts[face]++
        }

        println(
            "LUDO_RNG_FORCED_BLOCK_6_10K: sixes=$sixCount | " +
                (1..5).joinToString(", ") { f -> "$f=${"%.2f".format(counts[f] * 100.0 / trials)}%" }
        )
        assertEquals("Zero sixes allowed when forcedBlockedFace=6", 0, sixCount)
    }

    @Test
    fun endgameTwoPlayerFairness_10kMatchesOneStepFromHome() {
        val matches = 10_000
        val random = SecureRandom()
        val activeSeats = listOf(0, 2)

        // Part A: Randomized first turn -> P1 & P2 each 47%–53%
        var p1WinsRandomFirst = 0
        var p2WinsRandomFirst = 0
        var p1FirstCount = 0

        for (m in 0 until matches) {
            val startSeat = LudoDiceRng.pickRandomStartingSeat(activeSeats, random)
            if (startSeat == 0) p1FirstCount++
            var game = LudoGameState(
                seq = 1L,
                turnSeat = startSeat,
                phase = LudoGamePhase.ROLL,
                tokens = mapOf(
                    0 to listOf(56, 56, 56, 55),
                    2 to listOf(56, 56, 56, 55)
                )
            )
            val bags = mutableMapOf(0 to PlayerDiceBag(), 2 to PlayerDiceBag())
            var guard = 0
            while (game.phase != LudoGamePhase.FINISHED && guard < 1000) {
                guard++
                val seat = game.turnSeat
                val forcedBlock = if (game.consecutiveSixes >= 2) 6 else null
                val (dice, nextBag) = LudoDiceRng.drawNextRoll(bags[seat]!!, forcedBlock, random)
                bags[seat] = nextBag

                val rollOut = LudoEngine.applyRoll(game, seat, dice, activeSeats, nowMs = guard * 100L)!!
                if (rollOut.validTokenIndices.isEmpty()) {
                    game = LudoEngine.applySkipNoMoves(rollOut.nextState, activeSeats, nowMs = guard * 100L + 50L)!!
                } else {
                    val moveOut = LudoEngine.applyMove(
                        rollOut.nextState,
                        seat,
                        rollOut.validTokenIndices.first(),
                        activeSeats,
                        nowMs = guard * 100L + 50L
                    )!!
                    game = moveOut.nextState
                }
            }
            assertEquals("Endgame match must finish cleanly", LudoGamePhase.FINISHED, game.phase)
            if (game.finishOrder.first() == 0) p1WinsRandomFirst++ else p2WinsRandomFirst++
        }

        val p1RandomPct = p1WinsRandomFirst * 100.0 / matches
        val p2RandomPct = p2WinsRandomFirst * 100.0 / matches
        val p1StartPct = p1FirstCount * 100.0 / matches
        println(
            "LUDO_ENDGAME_RANDOM_FIRST_10K: p1Start=${"%.2f".format(p1StartPct)}% | " +
                "p1Win=${"%.2f".format(p1RandomPct)}% ($p1WinsRandomFirst) | " +
                "p2Win=${"%.2f".format(p2RandomPct)}% ($p2WinsRandomFirst)"
        )
        assertTrue("P1 win rate $p1RandomPct% outside [47%, 53%]", p1RandomPct in 47.0..53.0)
        assertTrue("P2 win rate $p2RandomPct% outside [47%, 53%]", p2RandomPct in 47.0..53.0)

        // Part B: Forced P1-first -> P2 still wins 42%–49% (exact geometric theory ≈ 5/11 = 45.45%)
        var p1WinsForcedFirst = 0
        var p2WinsForcedFirst = 0
        for (m in 0 until matches) {
            var game = LudoGameState(
                seq = 1L,
                turnSeat = 0,
                phase = LudoGamePhase.ROLL,
                tokens = mapOf(
                    0 to listOf(56, 56, 56, 55),
                    2 to listOf(56, 56, 56, 55)
                )
            )
            val bags = mutableMapOf(0 to PlayerDiceBag(), 2 to PlayerDiceBag())
            var guard = 0
            while (game.phase != LudoGamePhase.FINISHED && guard < 1000) {
                guard++
                val seat = game.turnSeat
                val forcedBlock = if (game.consecutiveSixes >= 2) 6 else null
                val (dice, nextBag) = LudoDiceRng.drawNextRoll(bags[seat]!!, forcedBlock, random)
                bags[seat] = nextBag

                val rollOut = LudoEngine.applyRoll(game, seat, dice, activeSeats, nowMs = guard * 100L)!!
                if (rollOut.validTokenIndices.isEmpty()) {
                    game = LudoEngine.applySkipNoMoves(rollOut.nextState, activeSeats, nowMs = guard * 100L + 50L)!!
                } else {
                    val moveOut = LudoEngine.applyMove(
                        rollOut.nextState,
                        seat,
                        rollOut.validTokenIndices.first(),
                        activeSeats,
                        nowMs = guard * 100L + 50L
                    )!!
                    game = moveOut.nextState
                }
            }
            if (game.finishOrder.first() == 0) p1WinsForcedFirst++ else p2WinsForcedFirst++
        }

        val p1ForcedPct = p1WinsForcedFirst * 100.0 / matches
        val p2ForcedPct = p2WinsForcedFirst * 100.0 / matches
        println(
            "LUDO_ENDGAME_FORCED_P1_FIRST_10K: p1Win=${"%.2f".format(p1ForcedPct)}% ($p1WinsForcedFirst) | " +
                "p2Win=${"%.2f".format(p2ForcedPct)}% ($p2WinsForcedFirst)"
        )
        assertTrue("P2 win rate $p2ForcedPct% outside [42%, 49%]", p2ForcedPct in 42.0..49.0)
    }

    @Test
    fun overshootIsIllegalNeverClamps_andAfterDoubleSixThirdRollIsPlayable() {
        val activeSeats = listOf(0, 2)

        // Exact overshoot legality (pos = 55 with rolls 2..6 illegal; pos = 53 with roll 5 illegal)
        for (roll in 2..6) {
            assertFalse("55 + $roll must be illegal (overshoot)", LudoEngine.canTokenMove(55, roll))
        }
        assertTrue("55 + 1 must be legal (exact finish to 56)", LudoEngine.canTokenMove(55, 1))
        assertFalse("53 + 5 must be illegal (overshoot)", LudoEngine.canTokenMove(53, 5))
        assertTrue("53 + 3 must be legal (exact finish to 56)", LudoEngine.canTokenMove(53, 3))

        // Verify applyMove rejects overshoot and never clamps to 55 or 56
        val overshootState = LudoGameState(
            seq = 10L,
            turnSeat = 0,
            phase = LudoGamePhase.MOVE,
            diceValue = 5,
            tokens = mapOf(
                0 to listOf(56, 56, 56, 53),
                2 to listOf(10, -1, -1, -1)
            )
        )
        assertEquals(emptyList<Int>(), LudoEngine.getValidTokenIndices(overshootState, 0, 5))
        assertEquals(null, LudoEngine.applyMove(overshootState, 0, 3, activeSeats, nowMs = 5000L))
        assertEquals(53, overshootState.tokensForSeat(0)[3])

        // After 6 -> 6 (consecutiveSixes == 2), 3rd roll via LudoDiceEngineRouter is strictly 1..5,
        // resets consecutiveSixes = 0, keeps same turnSeat, and allows playing that 3rd move cleanly!
        var game = LudoGameState(
            seq = 20L,
            turnSeat = 0,
            phase = LudoGamePhase.ROLL,
            consecutiveSixes = 2,
            tokens = mapOf(
                0 to listOf(10, 20, -1, -1),
                2 to listOf(5, -1, -1, -1)
            ),
            rngState = LudoRngState(recentRolls = mapOf("p0" to listOf(6, 6)))
        )
        val rolled = LudoDiceEngineRouter.rollDiceWithConfig(
            cfg = LudoDiceEngineConfig(enabled = false),
            game = game,
            seat = 0,
            uid = "p0",
            activeSeats = activeSeats
        )
        assertTrue("3rd roll after 6->6 must be in 1..5, got ${rolled.dice}", rolled.dice in 1..5)
        val outcome = LudoEngine.applyRoll(game, seat = 0, dice = rolled.dice, activeSeats = activeSeats, nowMs = 6000L)
        assertNotNull(outcome)
        assertFalse("No triple-six forfeit allowed", outcome!!.wasTripleSix)
        assertEquals(0, outcome.nextState.turnSeat)
        assertEquals(LudoGamePhase.MOVE, outcome.nextState.phase)
        assertEquals(0, outcome.nextState.consecutiveSixes)
        assertTrue("Movable tokens must exist after 6->6->${rolled.dice}", outcome.validTokenIndices.isNotEmpty())

        val moveOutcome = LudoEngine.applyMove(
            outcome.nextState,
            seat = 0,
            tokenIdx = outcome.validTokenIndices.first(),
            activeSeats = activeSeats,
            nowMs = 6100L
        )
        assertNotNull(moveOutcome)
        assertEquals(10 + rolled.dice, moveOutcome!!.nextState.tokensForSeat(0)[0])
        assertEquals(2, moveOutcome.nextState.turnSeat)
        assertEquals(0, moveOutcome.nextState.consecutiveSixes)
        println("LUDO_OVERSHOOT_AND_DOUBLE_SIX_OK: thirdRoll=${rolled.dice}, movedTo=${10 + rolled.dice}")
    }

    @Test
    fun blockedFaceRandomSwap_doesNotClumpSixOnNextRollAfterDoubleSix() {
        val trials = 10_000
        val random = SecureRandom()
        var sixesOnFollowUp = 0

        for (i in 0 until trials) {
            val freshBag = LudoDiceRng.createShuffledShoe(random)
            val preBag = PlayerDiceBag(remaining = freshBag, recentRolls = listOf(6, 6))
            val (blockedTurnFace, afterBlocked) = LudoDiceRng.drawNextRoll(
                bag = preBag,
                forcedBlockedFace = 6,
                random = random
            )
            assertTrue("Blocked turn must be 1..5", blockedTurnFace in 1..5)
            val (followUpFace, _) = LudoDiceRng.drawNextRoll(
                bag = afterBlocked,
                random = random
            )
            if (followUpFace == 6) sixesOnFollowUp++
        }

        val followUpPct = sixesOnFollowUp * 100.0 / trials
        println("LUDO_RNG_AFTER_66_FOLLOWUP_6: ${"%.2f".format(followUpPct)}%")
        assertTrue(
            "Deferred 6 should not clump on the immediate follow-up roll (got $followUpPct%)",
            followUpPct in 12.0..23.0
        )
    }

    @Test
    fun weightedShoeDraw_preservesAntiTripleAndRefillsForUrgentFace() {
        val rng = Xoshiro256PlusPlus(0xBEEF_1234L)
        val heavySix = doubleArrayOf(1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 50.0)

        // Anti-triple must win even when face 6 carries 50x multiplier
        repeat(500) {
            val bag = PlayerDiceBag(
                remaining = listOf(6, 6, 6, 1, 2, 3, 4, 5),
                recentRolls = listOf(6, 6)
            )
            val (face, nextBag) = LudoDiceRng.drawWeightedFromShoe(
                bag = bag,
                faceMultipliers = heavySix,
                forcedBlockedFace = 6,
                urgentFaces = setOf(6),
                nextInt = { rng.nextInt(it) },
                nextDouble = { rng.nextDouble() }
            )
            assertTrue("Anti-triple must forbid 6 even under heavy weight, got $face", face in 1..5)
            assertTrue(nextBag.recentRolls.size <= 2)
        }

        // Urgent face missing from a small shoe (size <= 12) triggers a fresh balanced refill so 6 can be drawn
        var sawSixAfterRefill = false
        repeat(200) {
            val bagWithoutSix = PlayerDiceBag(
                remaining = listOf(1, 2, 3, 4, 5, 1, 2, 3, 4),
                recentRolls = listOf(2, 4)
            )
            val (face, _) = LudoDiceRng.drawWeightedFromShoe(
                bag = bagWithoutSix,
                faceMultipliers = heavySix,
                urgentFaces = setOf(6),
                urgentRefillThreshold = 12,
                nextInt = { rng.nextInt(it) },
                nextDouble = { rng.nextDouble() }
            )
            if (face == 6) sawSixAfterRefill = true
        }
        assertTrue("Urgent refill should make missing urgent face available in fresh shoe", sawSixAfterRefill)
    }

    @Test
    fun allDiceModes_20kRollsChiSquareAndSeatSwapInvariance() {
        val rollsPerMode = 20_000
        val expected = rollsPerMode / 6.0
        val random = SecureRandom()

        for (mode in listOf(DiceMode.BALANCED_SHOE, DiceMode.CLASSIC_PURE, DiceMode.SHARED_POOL)) {
            val rules = LudoRulesConfig(diceMode = mode, tripleSixRule = TripleSixRule.BANNED)
            var state = LudoRngState()
            val counts = IntArray(7)
            val seatCounts = Array(4) { IntArray(7) }

            for (i in 0 until rollsPerMode) {
                val seat = i % 4
                val key = "seat_$seat"
                val (face, nextState) = LudoDiceRng.rollForRules(
                    rngState = state,
                    key = key,
                    rules = rules,
                    random = random
                )
                assertTrue("$mode face out of 1..6: $face", face in 1..6)
                counts[face]++
                seatCounts[seat][face]++
                state = nextState
            }

            // Chi-square goodness-of-fit (df = 5, p < 0.001 critical = 20.52; allow comfortable 30.0 for zero flake)
            var chiSq = 0.0
            for (f in 1..6) {
                val diff = counts[f] - expected
                chiSq += (diff * diff) / expected
            }
            assertTrue("$mode chi-square=$chiSq too high across $rollsPerMode rolls", chiSq < 30.0)

            // Seat-swap invariance: average face across seats 0..3 stays near 3.50 (within [3.25, 3.75])
            for (seat in 0..3) {
                val totalSeat = seatCounts[seat].sum()
                val avgSeat = (1..6).sumOf { f -> f * seatCounts[seat][f] }.toDouble() / totalSeat
                assertTrue(
                    "$mode seat $seat average $avgSeat outside [3.25, 3.75]",
                    avgSeat in 3.25..3.75
                )
            }
        }
    }

    @Test
    fun houseRules_exitOnOneOrSix_blockade_bonusToggles_forfeitTurn_firstOnly_and2v2() {
        val active4 = listOf(0, 1, 2, 3)

        // 1. exitOnOneOrSix
        val quickExitRules = LudoRulesConfig(exitOnOneOrSix = true)
        assertTrue(LudoEngine.canTokenMove(LudoEngine.BASE_STEP, 1, exitOnOneOrSix = true))
        assertFalse(LudoEngine.canTokenMove(LudoEngine.BASE_STEP, 1, exitOnOneOrSix = false))
        assertTrue(LudoEngine.canTokenMove(LudoEngine.BASE_STEP, 6, exitOnOneOrSix = true))

        val baseState = LudoGameState(
            seq = 1L,
            turnSeat = 0,
            phase = LudoGamePhase.ROLL,
            tokens = LudoGameState.defaultTokenMap(active4)
        )
        val exitRoll = LudoEngine.applyRoll(baseState, 0, 1, active4, 1000L, rules = quickExitRules)!!
        assertEquals(listOf(0, 1, 2, 3), exitRoll.validTokenIndices)

        // 2. BLOCKADE prevents passing/landing on 2+ stacked opponent tokens
        val blockadeRules = LudoRulesConfig(safeBlocks = SafeBlockMode.BLOCKADE)
        // Seat 0 at step 2; Seat 1 starts at global index 13 (= seat 0 step 13? Let's place seat 1 on seat 0's step 5!)
        val targetGlobal = LudoEngine.toGlobalOuterIndex(0, 5, isSixPlayer = false)!!
        val seat1StepForTarget = (0..50).first { LudoEngine.toGlobalOuterIndex(1, it, false) == targetGlobal }
        val blockadeGame = LudoGameState(
            seq = 5L,
            turnSeat = 0,
            phase = LudoGamePhase.MOVE,
            diceValue = 5, // would jump from step 2 over step 5 to step 7
            tokens = mapOf(
                0 to listOf(2, -1, -1, -1),
                1 to listOf(seat1StepForTarget, seat1StepForTarget, -1, -1),
                2 to listOf(-1, -1, -1, -1),
                3 to listOf(-1, -1, -1, -1)
            )
        )
        assertTrue(LudoEngine.getValidTokenIndices(blockadeGame, 0, 5, rules = blockadeRules).isEmpty())
        assertEquals(null, LudoEngine.applyMove(blockadeGame, 0, 0, active4, 2000L, rules = blockadeRules))
        // Under PASSABLE, jumping over the blockade is legal
        assertEquals(listOf(0), LudoEngine.getValidTokenIndices(blockadeGame, 0, 5, rules = LudoRulesConfig.CLASSIC))

        // 3. FORFEIT_TURN on triple 6 vs default BANNED
        val forfeitRules = LudoRulesConfig(tripleSixRule = TripleSixRule.FORFEIT_TURN)
        val doubleSixGame = LudoGameState(
            seq = 7L,
            turnSeat = 0,
            phase = LudoGamePhase.ROLL,
            consecutiveSixes = 2,
            tokens = mapOf(0 to listOf(5, -1, -1, -1), 2 to listOf(10, -1, -1, -1))
        )
        val forfeited = LudoEngine.applyRoll(doubleSixGame, 0, 6, listOf(0, 2), 3000L, rules = forfeitRules)!!
        assertTrue(forfeited.wasTripleSix)
        assertEquals(2, forfeited.nextState.turnSeat)
        assertEquals(LudoGamePhase.ROLL, forfeited.nextState.phase)
        assertEquals(0, forfeited.nextState.consecutiveSixes)

        // 4. bonusOnCapture = false passes turn after capture
        val noCutBonus = LudoRulesConfig(bonusOnCapture = false)
        val capGlobal = LudoEngine.toGlobalOuterIndex(0, 6, false)!!
        val victimStep = (0..50).first { LudoEngine.toGlobalOuterIndex(2, it, false) == capGlobal }
        val captureGame = LudoGameState(
            seq = 8L,
            turnSeat = 0,
            phase = LudoGamePhase.MOVE,
            diceValue = 2,
            tokens = mapOf(0 to listOf(4, -1, -1, -1), 2 to listOf(victimStep, -1, -1, -1))
        )
        val capOutNoBonus = LudoEngine.applyMove(captureGame, 0, 0, listOf(0, 2), 4000L, rules = noCutBonus)!!
        assertTrue(capOutNoBonus.captured)
        assertEquals(2, capOutNoBonus.nextState.turnSeat)

        // 5. finishMode = FIRST_ONLY & tokensPerPlayer = 2 Blitz ends match immediately on 2nd token Home
        val blitzRules = LudoRulesConfig(tokensPerPlayer = 2, finishMode = FinishMode.FIRST_ONLY)
        val blitzGame = LudoGameState(
            seq = 9L,
            turnSeat = 0,
            phase = LudoGamePhase.MOVE,
            diceValue = 1,
            tokens = mapOf(
                0 to listOf(56, 55),
                1 to listOf(10, -1),
                2 to listOf(5, -1),
                3 to listOf(2, -1)
            )
        )
        val blitzWin = LudoEngine.applyMove(blitzGame, 0, 1, active4, 5000L, tokensToWin = 2, rules = blitzRules)!!
        assertTrue(blitzWin.seatFinishedNow)
        assertTrue(blitzWin.matchFinished)
        assertEquals(LudoGamePhase.FINISHED, blitzWin.nextState.phase)

        // 6. 2v2 teamMode: teammate cannot capture partner, and finished seat rolls for partner
        val teamRules = LudoRulesConfig(teamMode2v2 = true)
        val partnerStep = (0..50).first { LudoEngine.toGlobalOuterIndex(2, it, false) == capGlobal }
        val teamNoCap = LudoEngine.findCapturableOpponent(
            tokens = mapOf(0 to listOf(6, -1, -1, -1), 2 to listOf(partnerStep, -1, -1, -1)),
            movingSeat = 0,
            targetStep = 6,
            rules = teamRules
        )
        assertEquals(null, teamNoCap)

        val finishedPartnerState = LudoGameState(
            seq = 12L,
            turnSeat = 0,
            phase = LudoGamePhase.MOVE,
            diceValue = 3,
            finishOrder = listOf(0),
            tokens = mapOf(
                0 to listOf(56, 56, 56, 56),
                1 to listOf(10, -1, -1, -1),
                2 to listOf(20, -1, -1, -1),
                3 to listOf(5, -1, -1, -1)
            )
        )
        assertEquals(2, LudoEngine.effectiveControllableSeat(finishedPartnerState.tokens, 0, listOf(0), teamRules))
        val helperMove = LudoEngine.applyMove(finishedPartnerState, 0, 0, active4, 6000L, rules = teamRules)!!
        assertEquals(23, helperMove.nextState.tokensForSeat(2)[0])
        assertEquals(2, helperMove.nextState.lastAction.seat)
    }

    @Test
    fun ludoRulesConfigAndRollLog_rtdbRoundTrip() {
        val original = LudoRulesConfig(
            diceMode = DiceMode.SHARED_POOL,
            tokensPerPlayer = 2,
            exitOnOneOrSix = true,
            bonusOnCapture = false,
            bonusOnHome = true,
            tripleSixRule = TripleSixRule.FORFEIT_TURN,
            safeBlocks = SafeBlockMode.BLOCKADE,
            finishMode = FinishMode.FIRST_ONLY,
            teamMode2v2 = false,
            colorblindShapes = true
        )
        val restored = LudoRulesConfig.fromRtdbMap(original.toRtdbMap())
        assertEquals(original, restored)
        assertTrue(restored.summaryBadges().isNotEmpty())

        val logEntry = LudoRollLogEntry(rollId = 7L, seat = 2, uid = "u2", value = 6, ts = 123456L)
        assertEquals(logEntry, LudoRollLogEntry.fromRtdbMap(logEntry.toRtdbMap()))
    }

    @Test
    fun snakesFast64AndShieldsBoostsRules() {
        // Verify FAST_64 endpoints are disjoint and strictly in 1..63
        val allFast64 = com.example.snakes.SnakesBoardPresets.FAST_64_LADDERS.keys +
            com.example.snakes.SnakesBoardPresets.FAST_64_LADDERS.values +
            com.example.snakes.SnakesBoardPresets.FAST_64_SNAKES.keys +
            com.example.snakes.SnakesBoardPresets.FAST_64_SNAKES.values
        assertEquals("All FAST_64 endpoints must be unique", 20, allFast64.size)
        assertTrue(allFast64.all { it in 1..63 })

        val p1 = com.example.snakes.SnakesPlayer(uid = "p1", displayName = "P1", seat = 0)
        val p2 = com.example.snakes.SnakesPlayer(uid = "p2", displayName = "P2", seat = 1)
        val fastPreset = com.example.snakes.SnakesBoardPresets.forGameMode(
            com.example.snakes.SnakesBoardTheme.CLASSIC_MINT,
            SnakesGameMode.FAST_64
        )
        val fastRoom = com.example.snakes.SnakesRoom(
            meta = com.example.snakes.SnakesRoomMeta(
                roomCode = "F64",
                hostUid = "p1",
                gameMode = SnakesGameMode.FAST_64,
                status = com.example.snakes.SnakesRoomStatus.PLAYING
            ),
            players = linkedMapOf("p1" to p1, "p2" to p2),
            positions = linkedMapOf("p1" to 61, "p2" to 10),
            game = com.example.snakes.SnakesGameState(turnUid = "p1", phase = com.example.snakes.SnakesGamePhase.ROLLING)
        )
        val fastWin = com.example.snakes.SnakesRulesEngine.resolveRoll(fastRoom, "p1", 3, fastPreset, 1000L)
        assertEquals(64, fastWin.lastRoll.finalPos)
        assertEquals(com.example.snakes.SnakesGamePhase.FINISHED, fastWin.nextPhase)

        // Verify +2 Boost and 1-time Snake Shield pickup & block/consume
        val sbPreset = com.example.snakes.SnakesBoardPresets.forGameMode(
            com.example.snakes.SnakesBoardTheme.CLASSIC_MINT,
            SnakesGameMode.SHIELDS_BOOSTS
        )
        val boostRoom = com.example.snakes.SnakesRoom(
            meta = com.example.snakes.SnakesRoomMeta(
                roomCode = "SB1",
                hostUid = "p1",
                gameMode = SnakesGameMode.SHIELDS_BOOSTS,
                status = com.example.snakes.SnakesRoomStatus.PLAYING
            ),
            players = linkedMapOf("p1" to p1, "p2" to p2),
            positions = linkedMapOf("p1" to 10, "p2" to 5),
            game = com.example.snakes.SnakesGameState(turnUid = "p1", phase = com.example.snakes.SnakesGamePhase.ROLLING)
        )
        val boosted = com.example.snakes.SnakesRulesEngine.resolveRoll(boostRoom, "p1", 2, sbPreset, 2000L)
        assertEquals(12, boosted.lastRoll.walkEndPos)
        assertEquals(14, boosted.lastRoll.finalPos)
        assertEquals(com.example.snakes.SnakesEventType.BOOST, boosted.lastRoll.eventType)

        val shieldPickup = com.example.snakes.SnakesRulesEngine.resolveRoll(boostRoom, "p1", 1, sbPreset, 3000L)
        assertEquals(com.example.snakes.SnakesEventType.SHIELD_PICKUP, shieldPickup.lastRoll.eventType)
        assertEquals(1, shieldPickup.updatedShields["p1"])

        val snakeAhead = boostRoom.copy(positions = linkedMapOf("p1" to 14, "p2" to 5), shields = mapOf("p1" to 1))
        val blocked = com.example.snakes.SnakesRulesEngine.resolveRoll(snakeAhead, "p1", 2, sbPreset, 4000L)
        assertEquals(16, blocked.lastRoll.finalPos)
        assertEquals(com.example.snakes.SnakesEventType.SHIELD_BLOCK, blocked.lastRoll.eventType)
        assertEquals(0, blocked.updatedShields["p1"])
    }
}
