package com.example.ludo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Pure-Kotlin JVM simulation suite verifying the redesigned Ludo dice algorithm:
 *  1. Natural asymmetric pacing (no forced mirrored 6-parity or identical bags)
 *  2. Organic multi-piece deployment (rolls 1-2 pure, smooth 2nd/3rd piece deployment)
 *  3. Graduated 51..55 home-stretch resolution & disabled comeback boosts when opponent is finishing
 *  4. Clean behavior across all 4 Admin dice modes (Standard, Plot-Twist Realistic, Fair Dice Deck, Pure Xoshiro256++)
 */
class LudoDiceBalanceTest {

    private data class SimulationSummary(
        val label: String,
        val matchesCompleted: Int,
        val avgMatchRolls: Double,
        val openingSixRate: Double,
        val avgTurnsTo2ndPiece: Double,
        val avgTurnsTo3rdPiece: Double,
        val avgHomeStretchStalls: Double,
        val maxHomeStretchStallsDecisive: Int,
        val maxHomeStretchStallsOverall: Int,
        val avgAbsSixSpread: Double,
        val pctMatchesSixSpreadGe2: Double,
        val pctMatchesSixSpreadGe3: Double,
        val asymmetricMidGameRate: Double,
        val p1WinRate: Double
    )

    private fun newTwoPlayerMatch(matchIndex: Int): LudoGameState {
        return LudoGameState(
            seq = 1L,
            actionSeq = 1L,
            matchId = "sim_$matchIndex",
            turnSeat = 0,
            phase = LudoGamePhase.ROLL,
            diceValue = 0,
            consecutiveSixes = 0,
            tokens = mapOf(
                0 to listOf(-1, -1, -1, -1),
                2 to listOf(-1, -1, -1, -1)
            ),
            finishOrder = emptyList(),
            rngState = LudoRngState(),
            matchStats = LudoMatchStats()
        )
    }

    private fun simulateMatches(
        label: String,
        config: LudoDiceEngineConfig,
        matchCount: Int,
        baseSeed: Long
    ): SimulationSummary {
        val activeSeats = listOf(0, 2)
        val seatToUid = mapOf(0 to "p1", 2 to "p2")
        val activeUids = listOf("p1", "p2")

        var completed = 0
        var totalRollsAcrossMatches = 0L
        var openingRolls = 0L
        var openingSixes = 0L
        val turnsTo2ndPiece = mutableListOf<Int>()
        val turnsTo3rdPiece = mutableListOf<Int>()

        val homeStretchStallRuns = mutableListOf<Int>()
        var maxStallsDecisive = 0
        var maxStallsOverall = 0

        val sixSpreads = mutableListOf<Int>()
        var midGameTotalChecks = 0L
        var midGameAsymmetricChecks = 0L
        var p1Wins = 0

        for (m in 0 until matchCount) {
            val rng = Xoshiro256PlusPlus(baseSeed + m * 7919L + 17L)
            var game = newTwoPlayerMatch(m)

            val playerRolls = mutableMapOf("p1" to 0, "p2" to 0)
            val reached2nd = mutableMapOf("p1" to false, "p2" to false)
            val reached3rd = mutableMapOf("p1" to false, "p2" to false)
            val activeStallRun = mutableMapOf("p1" to 0, "p2" to 0)
            val activeStallWasDecisive = mutableMapOf("p1" to false, "p2" to false)

            var stepGuard = 0
            var nowMs = 1_000L

            while (game.phase != LudoGamePhase.FINISHED && stepGuard < 900) {
                stepGuard++
                nowMs += 1_000L
                val seat = game.turnSeat
                val uid = seatToUid[seat] ?: "p1"
                val preRollGame = game
                val preRollCount = playerRolls[uid] ?: 0

                val rollRes = LudoDiceEngineRouter.rollDiceWithConfig(
                    cfg = config,
                    game = preRollGame,
                    seat = seat,
                    uid = uid,
                    activeSeats = activeSeats,
                    activeUids = activeUids,
                    tokensToWin = 4,
                    shieldedSeats = emptySet(),
                    rng = rng
                )
                val dice = rollRes.dice
                playerRolls[uid] = preRollCount + 1

                if (preRollCount < 2) {
                    openingRolls++
                    if (dice == 6) openingSixes++
                }

                // Track home-stretch stall run prior to applying roll
                val myTokensBefore = preRollGame.tokensForSeat(seat)
                val myUnfinishedBefore = myTokensBefore.filter { it < LudoEngine.HOME_STEP }
                val inHomeStretchNow = myUnfinishedBefore.isNotEmpty() &&
                    myUnfinishedBefore.all { it in LudoEngine.HOME_LANE_START_STEP until LudoEngine.HOME_STEP }

                val myRem = myTokensBefore.sumOf {
                    when {
                        it >= LudoEngine.HOME_STEP -> 0
                        it < 0 -> LudoEngine.HOME_STEP + 1
                        else -> (LudoEngine.HOME_STEP - it).coerceAtLeast(0)
                    }
                }
                val oppSeat = if (seat == 0) 2 else 0
                val oppRem = preRollGame.tokensForSeat(oppSeat).sumOf {
                    when {
                        it >= LudoEngine.HOME_STEP -> 0
                        it < 0 -> LudoEngine.HOME_STEP + 1
                        else -> (LudoEngine.HOME_STEP - it).coerceAtLeast(0)
                    }
                }
                val isDecisiveLead = (oppRem - myRem) >= 18

                val rollOutcome = LudoEngine.applyRoll(
                    game = preRollGame.copy(rngState = rollRes.nextRngState),
                    seat = seat,
                    dice = dice,
                    activeSeats = activeSeats,
                    nowMs = nowMs
                ) ?: break

                var nextGame = rollOutcome.nextState
                val (updatedRng, updatedStats) = LudoUniversalFairnessGuard.updateAfterRoll(
                    preRollGame = preRollGame,
                    postRollState = nextGame,
                    rngState = rollRes.nextRngState,
                    seat = seat,
                    uid = uid,
                    dice = dice,
                    wasTripleSixBurn = rollOutcome.wasTripleSix,
                    validTokenIndices = rollOutcome.validTokenIndices,
                    seatToUid = seatToUid
                )
                nextGame = nextGame.copy(rngState = updatedRng, matchStats = updatedStats)

                var movedReachedHome = false
                if (!rollOutcome.wasTripleSix) {
                    if (rollOutcome.validTokenIndices.isEmpty()) {
                        nextGame = LudoEngine.applySkipNoMoves(nextGame, activeSeats, nowMs + 100L) ?: break
                    } else {
                        val tokenIdx = LudoEngine.chooseSmartAutoMove(nextGame, seat, dice)
                            ?: rollOutcome.validTokenIndices.first()
                        val moveOutcome = LudoEngine.applyMove(
                            game = nextGame,
                            seat = seat,
                            tokenIdx = tokenIdx,
                            activeSeats = activeSeats,
                            nowMs = nowMs + 100L
                        ) ?: break
                        movedReachedHome = moveOutcome.reachedHome
                        val fromStep = nextGame.tokensForSeat(seat)[tokenIdx]
                        val toStep = moveOutcome.nextState.tokensForSeat(seat)[tokenIdx]
                        val fromGlobal = LudoEngine.toGlobalOuterIndex(seat, fromStep)
                        val toGlobal = LudoEngine.toGlobalOuterIndex(seat, toStep)
                        val landedSafeStar = toGlobal != null && toGlobal in LudoEngine.SAFE_GLOBAL_INDICES
                        val movedOffSafeStar = fromGlobal != null && fromGlobal in LudoEngine.SAFE_GLOBAL_INDICES && !landedSafeStar
                        val unlockedIdx = if (fromStep == LudoEngine.BASE_STEP && toStep == LudoEngine.START_STEP) tokenIdx else null
                        val postMoveRng = if (config.enabled && config.engineMode == LudoDiceEngineMode.PLOT_TWIST_REALISTIC) {
                            PlotTwistLudoDiceEngine.onMoveResolved(
                                rngState = moveOutcome.nextState.rngState,
                                uid = uid,
                                captured = moveOutcome.captured,
                                landedSafeStar = landedSafeStar,
                                reachedHome = moveOutcome.reachedHome,
                                unlockedTokenIdx = unlockedIdx,
                                victimUid = if (moveOutcome.captured) seatToUid[oppSeat] else null,
                                movedOffSafeStar = movedOffSafeStar
                            )
                        } else {
                            DirectorLudoDiceEngine.onMoveResolved(
                                rngState = moveOutcome.nextState.rngState,
                                uid = uid,
                                captured = moveOutcome.captured,
                                landedSafeStar = landedSafeStar,
                                reachedHome = moveOutcome.reachedHome,
                                unlockedTokenIdx = unlockedIdx
                            )
                        }
                        nextGame = moveOutcome.nextState.copy(rngState = postMoveRng)
                    }
                }

                // Update home-stretch stall measurement
                if (inHomeStretchNow) {
                    val hadValidMove = !rollOutcome.wasTripleSix && rollOutcome.validTokenIndices.isNotEmpty()
                    if (hadValidMove) {
                        val currentRun = activeStallRun[uid] ?: 0
                        homeStretchStallRuns.add(currentRun)
                        if (currentRun > maxStallsOverall) maxStallsOverall = currentRun
                        if (isDecisiveLead && currentRun > maxStallsDecisive) {
                            maxStallsDecisive = currentRun
                        }
                        activeStallRun[uid] = 0
                        activeStallWasDecisive[uid] = false
                    } else {
                        val newRun = (activeStallRun[uid] ?: 0) + 1
                        activeStallRun[uid] = newRun
                        if (newRun > maxStallsOverall) maxStallsOverall = newRun
                        if (isDecisiveLead && newRun > maxStallsDecisive) maxStallsDecisive = newRun
                    }
                } else {
                    activeStallRun[uid] = 0
                    activeStallWasDecisive[uid] = false
                }

                // Track 2nd & 3rd piece unlock turn counts (number of pieces out of base or already home)
                val unlockedNow = nextGame.tokensForSeat(seat).count { it >= 0 }
                if (unlockedNow >= 2 && reached2nd[uid] != true) {
                    reached2nd[uid] = true
                    turnsTo2ndPiece.add(playerRolls[uid] ?: 0)
                }
                if (unlockedNow >= 3 && reached3rd[uid] != true) {
                    reached3rd[uid] = true
                    turnsTo3rdPiece.add(playerRolls[uid] ?: 0)
                }

                // Mid-game board asymmetry check (rolls 12..80)
                if (stepGuard in 12..80 && nextGame.phase != LudoGamePhase.FINISHED) {
                    val p1Out = nextGame.tokensForSeat(0).count { it in 0 until LudoEngine.HOME_STEP }
                    val p2Out = nextGame.tokensForSeat(2).count { it in 0 until LudoEngine.HOME_STEP }
                    midGameTotalChecks++
                    if (p1Out != p2Out) midGameAsymmetricChecks++
                }

                game = nextGame
            }

            if (game.phase == LudoGamePhase.FINISHED) {
                completed++
                totalRollsAcrossMatches += stepGuard
                val p1Six = game.sixes[0] ?: 0
                val p2Six = game.sixes[2] ?: 0
                sixSpreads.add(abs(p1Six - p2Six))
                if (game.finishOrder.firstOrNull() == 0) p1Wins++
            }
        }

        val spreadGe2 = sixSpreads.count { it >= 2 }.toDouble() / sixSpreads.size.coerceAtLeast(1)
        val spreadGe3 = sixSpreads.count { it >= 3 }.toDouble() / sixSpreads.size.coerceAtLeast(1)

        val summary = SimulationSummary(
            label = label,
            matchesCompleted = completed,
            avgMatchRolls = totalRollsAcrossMatches.toDouble() / completed.coerceAtLeast(1),
            openingSixRate = openingSixes.toDouble() / openingRolls.coerceAtLeast(1),
            avgTurnsTo2ndPiece = turnsTo2ndPiece.average(),
            avgTurnsTo3rdPiece = turnsTo3rdPiece.average(),
            avgHomeStretchStalls = if (homeStretchStallRuns.isEmpty()) 0.0 else homeStretchStallRuns.average(),
            maxHomeStretchStallsDecisive = maxStallsDecisive,
            maxHomeStretchStallsOverall = maxStallsOverall,
            avgAbsSixSpread = if (sixSpreads.isEmpty()) 0.0 else sixSpreads.average(),
            pctMatchesSixSpreadGe2 = spreadGe2 * 100.0,
            pctMatchesSixSpreadGe3 = spreadGe3 * 100.0,
            asymmetricMidGameRate = (midGameAsymmetricChecks.toDouble() / midGameTotalChecks.coerceAtLeast(1)) * 100.0,
            p1WinRate = (p1Wins.toDouble() / completed.coerceAtLeast(1)) * 100.0
        )

        println(
            "SIM_METRICS [$label] completed=${summary.matchesCompleted}/$matchCount | " +
                "avgRolls=${"%.1f".format(summary.avgMatchRolls)} | " +
                "openingSix=${"%.1f".format(summary.openingSixRate * 100)}% | " +
                "avgTurnsTo2nd=${"%.2f".format(summary.avgTurnsTo2ndPiece)} | " +
                "avgTurnsTo3rd=${"%.2f".format(summary.avgTurnsTo3rdPiece)} | " +
                "avgHomeStalls=${"%.2f".format(summary.avgHomeStretchStalls)} | " +
                "maxHomeStallsDecisive=${summary.maxHomeStretchStallsDecisive} | " +
                "maxHomeStallsOverall=${summary.maxHomeStretchStallsOverall} | " +
                "avgSixSpread=${"%.2f".format(summary.avgAbsSixSpread)} | " +
                "spread>=2=${"%.1f".format(summary.pctMatchesSixSpreadGe2)}% | " +
                "spread>=3=${"%.1f".format(summary.pctMatchesSixSpreadGe3)}% | " +
                "midGameAsymmetry=${"%.1f".format(summary.asymmetricMidGameRate)}% | " +
                "p1Win=${"%.1f".format(summary.p1WinRate)}%"
        )
        return summary
    }

    @Test
    fun standardEngine_200Matches_balancedAsymmetricAndFairEndgame() {
        val summary = simulateMatches(
            label = "Standard",
            config = LudoDiceEngineConfig(enabled = false, engineMode = LudoDiceEngineMode.PLOT_TWIST_REALISTIC),
            matchCount = 200,
            baseSeed = 0x5A17_0001L
        )

        assertEquals("All 200 Standard matches should finish cleanly", 200, summary.matchesCompleted)
        assertTrue(
            "Opening rolls 1-2 must stay pure (~16.7%), got ${summary.openingSixRate}",
            summary.openingSixRate in 0.11..0.24
        )
        assertTrue(
            "2nd piece should unlock organically without dragging into 1-piece monotony, got ${summary.avgTurnsTo2ndPiece}",
            summary.avgTurnsTo2ndPiece in 5.5..14.5
        )
        assertTrue(
            "3rd piece should deploy naturally mid-game, got ${summary.avgTurnsTo3rdPiece}",
            summary.avgTurnsTo3rdPiece in 10.0..26.0
        )
        assertTrue(
            "Decisive-lead 51..55 stall cap must never exceed 4 stalled turns (finishes by turn 5), got ${summary.maxHomeStretchStallsDecisive}",
            summary.maxHomeStretchStallsDecisive <= 4
        )
        assertTrue(
            "Universal 51..55 home-stretch stall cap must never exceed 5 stalled turns, got ${summary.maxHomeStretchStallsOverall}",
            summary.maxHomeStretchStallsOverall <= 5
        )
        assertTrue(
            "Natural 6-spread must allow real asymmetric momentum (avg |diff| >= 1.5), got ${summary.avgAbsSixSpread}",
            summary.avgAbsSixSpread >= 1.5
        )
        assertTrue(
            "At least 40% of matches should show natural 6-spread >= 2, got ${summary.pctMatchesSixSpreadGe2}%",
            summary.pctMatchesSixSpreadGe2 >= 40.0
        )
        assertTrue(
            "Mid-game boards should frequently be asymmetric (>= 45%), got ${summary.asymmetricMidGameRate}%",
            summary.asymmetricMidGameRate >= 45.0
        )
    }

    @Test
    fun plotTwistRealistic_200Matches_asymmetricExcitingAndFairEndgame() {
        val summary = simulateMatches(
            label = "PlotTwistRealistic",
            config = LudoDiceEngineConfig(enabled = true, engineMode = LudoDiceEngineMode.PLOT_TWIST_REALISTIC),
            matchCount = 200,
            baseSeed = 0x9C31_0002L
        )

        assertEquals("All 200 Plot-Twist matches should finish cleanly", 200, summary.matchesCompleted)
        assertTrue(
            "Opening rolls 1-2 must stay pure (~16.7%), got ${summary.openingSixRate}",
            summary.openingSixRate in 0.11..0.24
        )
        assertTrue(
            "2nd piece should unlock organically, got ${summary.avgTurnsTo2ndPiece}",
            summary.avgTurnsTo2ndPiece in 5.5..14.5
        )
        assertTrue(
            "Decisive-lead 51..55 stall cap must never exceed 4 stalled turns, got ${summary.maxHomeStretchStallsDecisive}",
            summary.maxHomeStretchStallsDecisive <= 4
        )
        assertTrue(
            "Universal 51..55 stall cap must never exceed 5 stalled turns, got ${summary.maxHomeStretchStallsOverall}",
            summary.maxHomeStretchStallsOverall <= 5
        )
        assertTrue(
            "Natural 6-spread must remain organic (avg |diff| >= 1.5), got ${summary.avgAbsSixSpread}",
            summary.avgAbsSixSpread >= 1.5
        )
        assertTrue(
            "Mid-game boards should frequently be asymmetric (>= 45%), got ${summary.asymmetricMidGameRate}%",
            summary.asymmetricMidGameRate >= 45.0
        )
    }

    @Test
    fun endgameDecisiveLeadVsBase_neverLosesAndDisablesComebackBoosts() {
        val modes = listOf(
            "Standard" to LudoDiceEngineConfig(enabled = false, engineMode = LudoDiceEngineMode.PLOT_TWIST_REALISTIC),
            "PlotTwistRealistic" to LudoDiceEngineConfig(enabled = true, engineMode = LudoDiceEngineMode.PLOT_TWIST_REALISTIC),
            "FairDiceDeck" to LudoDiceEngineConfig(enabled = true, engineMode = LudoDiceEngineMode.FAIR_DICE_DECK)
        )
        val activeSeats = listOf(0, 2)
        val seatToUid = mapOf(0 to "p1", 2 to "p2")
        val activeUids = listOf("p1", "p2")

        for ((label, cfg) in modes) {
            var p1Wins = 0
            var maxP1RollsToWin = 0
            var totalP1Rolls = 0
            var illegalComebackTags = 0

            for (trial in 0 until 100) {
                val rng = Xoshiro256PlusPlus(0xE1D0_0000L + trial * 3571L + label.hashCode().toLong())
                // P1 needs exact 1 on tile 55 with 3 tokens already home; P2 still has all 4 in base!
                var game = LudoGameState(
                    seq = 100L,
                    actionSeq = 100L,
                    matchId = "endgame_${label}_$trial",
                    turnSeat = 0,
                    phase = LudoGamePhase.ROLL,
                    tokens = mapOf(
                        0 to listOf(56, 56, 56, 55),
                        2 to listOf(-1, -1, -1, -1)
                    ),
                    rngState = LudoRngState(
                        totalMatchRolls = 60,
                        playerRollCount = mapOf("p1" to 30, "p2" to 30)
                    )
                )

                var p1Rolls = 0
                var guard = 0
                var nowMs = 50_000L

                while (game.phase != LudoGamePhase.FINISHED && guard < 100) {
                    guard++
                    nowMs += 1_000L
                    val seat = game.turnSeat
                    val uid = seatToUid[seat] ?: "p1"
                    val preRoll = game

                    val rollRes = LudoDiceEngineRouter.rollDiceWithConfig(
                        cfg = cfg,
                        game = preRoll,
                        seat = seat,
                        uid = uid,
                        activeSeats = activeSeats,
                        activeUids = activeUids,
                        tokensToWin = 4,
                        shieldedSeats = emptySet(),
                        rng = rng
                    )
                    if (seat == 0) p1Rolls++
                    if (seat == 2 && (rollRes.flavorTag.contains("comeback") || rollRes.flavorTag.contains("mercy"))) {
                        illegalComebackTags++
                    }

                    val rollOutcome = LudoEngine.applyRoll(
                        game = preRoll.copy(rngState = rollRes.nextRngState),
                        seat = seat,
                        dice = rollRes.dice,
                        activeSeats = activeSeats,
                        nowMs = nowMs
                    ) ?: break
                    var next = rollOutcome.nextState
                    val (updatedRng, updatedStats) = LudoUniversalFairnessGuard.updateAfterRoll(
                        preRollGame = preRoll,
                        postRollState = next,
                        rngState = rollRes.nextRngState,
                        seat = seat,
                        uid = uid,
                        dice = rollRes.dice,
                        wasTripleSixBurn = rollOutcome.wasTripleSix,
                        validTokenIndices = rollOutcome.validTokenIndices,
                        seatToUid = seatToUid
                    )
                    next = next.copy(rngState = updatedRng, matchStats = updatedStats)

                    if (!rollOutcome.wasTripleSix) {
                        if (rollOutcome.validTokenIndices.isEmpty()) {
                            next = LudoEngine.applySkipNoMoves(next, activeSeats, nowMs + 100L) ?: break
                        } else {
                            val idx = LudoEngine.chooseSmartAutoMove(next, seat, rollRes.dice)
                                ?: rollOutcome.validTokenIndices.first()
                            val move = LudoEngine.applyMove(next, seat, idx, activeSeats, nowMs + 100L) ?: break
                            next = move.nextState
                        }
                    }
                    game = next
                }

                if (game.finishOrder.firstOrNull() == 0) p1Wins++
                totalP1Rolls += p1Rolls
                if (p1Rolls > maxP1RollsToWin) maxP1RollsToWin = p1Rolls
            }

            println(
                "ENDGAME_TEST [$label] p1Wins=$p1Wins/100 | " +
                    "avgP1Rolls=${"%.2f".format(totalP1Rolls / 100.0)} | " +
                    "maxP1Rolls=$maxP1RollsToWin | illegalComebackTags=$illegalComebackTags"
            )
            val expectedMaxRolls = if (cfg.enabled && cfg.engineMode == LudoDiceEngineMode.FAIR_DICE_DECK) 6 else 5
            assertEquals("[$label] Decisive-lead player on tile 55 must win 100/100 vs all-base opponent", 100, p1Wins)
            assertTrue("[$label] Decisive-lead player must finish within $expectedMaxRolls rolls, got $maxP1RollsToWin", maxP1RollsToWin <= expectedMaxRolls)
            assertEquals("[$label] Comeback boosts must be disabled when opponent is in 51..55", 0, illegalComebackTags)
        }
    }

    @Test
    fun fairDiceDeckAndPureXoshiro_smokeAndGuardrailProfileVerification() {
        val deckSummary = simulateMatches(
            label = "FairDiceDeck",
            config = LudoDiceEngineConfig(enabled = true, engineMode = LudoDiceEngineMode.FAIR_DICE_DECK),
            matchCount = 40,
            baseSeed = 0x1111_0003L
        )
        assertEquals(40, deckSummary.matchesCompleted)
        assertTrue(
            "Fair Dice Deck still enforces universal anti-softlock ceiling (<= 5 stalls)",
            deckSummary.maxHomeStretchStallsOverall <= 5
        )

        val pureSummary = simulateMatches(
            label = "PureXoshiro",
            config = LudoDiceEngineConfig(enabled = true, engineMode = LudoDiceEngineMode.PURE_XOSHIRO),
            matchCount = 40,
            baseSeed = 0x2222_0004L
        )
        assertEquals(40, pureSummary.matchesCompleted)
        assertTrue(
            "Pure Xoshiro opening six rate should be close to 1/6, got ${pureSummary.openingSixRate}",
            pureSummary.openingSixRate in 0.08..0.28
        )
    }
}
