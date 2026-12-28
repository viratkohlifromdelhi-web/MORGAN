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
}
