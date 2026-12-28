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
            "Natural 6-spread must allow real asymmetric momentum (avg |diff| >= 1.5), got ${summary.avgAbsSixSpread}",
            summary.avgAbsSixSpread >= 1.5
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
            assertEquals("[$label] Decisive-lead player on tile 55 must win 100/100 vs all-base opponent", 100, p1Wins)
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
            "Fair Dice Deck opening six rate should be close to 1/6, got ${deckSummary.openingSixRate}",
            deckSummary.openingSixRate in 0.08..0.28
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

    @Test
    fun playerCountScaling_2PThrough6P_profilesUnlockDroughtsAndStallsStayTight() {
        val p2 = LudoPacingProfile.forPlayerCount(2)
        val p3 = LudoPacingProfile.forPlayerCount(3)
        val p4 = LudoPacingProfile.forPlayerCount(4)
        val p5 = LudoPacingProfile.forPlayerCount(5, isSixPlayerBoard = true)
        val p6 = LudoPacingProfile.forPlayerCount(6, isSixPlayerBoard = true)

        assertTrue("Opening grace stays pure 2 rolls across 2P-6P", listOf(p2, p3, p4, p5, p6).all { it.openingGraceRolls == 2 })
        assertTrue("6P should start unlock pity no later than 2P", p6.baseUnlockDroughtStart <= p2.baseUnlockDroughtStart)
        assertTrue("6P soft unlock cap must be tighter than 2P", p6.baseUnlockSoftCap < p2.baseUnlockSoftCap)
        assertTrue("6P decisiveLeadSteps should scale for 78-tile board", p6.decisiveLeadSteps > p4.decisiveLeadSteps)
        assertTrue("5P decisiveLeadSteps should match 78-tile board", p5.decisiveLeadSteps == p6.decisiveLeadSteps)
        assertTrue("2P capture utility should stay sharper than crowded 6P board", p2.captureUtility > p6.captureUtility)
        assertTrue("6P home finish utility should be stronger than 2P to curb marathons", p6.homeFinishUtility > p2.homeFinishUtility)
        assertTrue("3P multi-piece drought start should not exceed 2P", p3.multiPieceDroughtStart <= p2.multiPieceDroughtStart)

        // Simulate 1,500 yard-unlock attempts per player count under Standard vs Pure Xoshiro
        fun measureUnlockTurns(playerCount: Int, cfg: LudoDiceEngineConfig, trials: Int = 1500): Pair<Double, Int> {
            val seats = LudoEngine.seatOrderForMaxPlayers(playerCount)
            val uids = seats.map { "p$it" }
            val isSix = playerCount >= 5
            val turns = mutableListOf<Int>()
            for (t in 0 until trials) {
                val rng = Xoshiro256PlusPlus(0xA11CE_0000L + playerCount * 97L + t * 31L)
                var game = LudoGameState(
                    turnSeat = seats.first(),
                    phase = LudoGamePhase.ROLL,
                    tokens = seats.associateWith { listOf(-1, -1, -1, -1) }
                )
                var rolledTurns = 0
                while (rolledTurns < 40) {
                    rolledTurns++
                    val res = LudoDiceEngineRouter.rollDiceWithConfig(
                        cfg = cfg,
                        game = game,
                        seat = seats.first(),
                        uid = uids.first(),
                        activeSeats = seats,
                        activeUids = uids,
                        rng = rng,
                        isSixPlayer = isSix
                    )
                    game = game.copy(rngState = res.nextRngState)
                    if (res.dice == 6) {
                        turns.add(rolledTurns)
                        break
                    }
                }
            }
            return turns.average() to (turns.maxOrNull() ?: 99)
        }

        val (pureMean, _) = measureUnlockTurns(6, LudoDiceEngineConfig(enabled = true, engineMode = LudoDiceEngineMode.PURE_XOSHIRO))
        val (twoMean, twoMax) = measureUnlockTurns(2, LudoDiceEngineConfig(enabled = false))
        val (fourMean, fourMax) = measureUnlockTurns(4, LudoDiceEngineConfig(enabled = false))
        val (sixMean, sixMax) = measureUnlockTurns(6, LudoDiceEngineConfig(enabled = false))
        println(
            "UNLOCK_2P_TO_6P: pure6=${"%.2f".format(pureMean)} | " +
                "2P=${"%.2f".format(twoMean)} (max=$twoMax) | " +
                "4P=${"%.2f".format(fourMean)} (max=$fourMax) | " +
                "6P=${"%.2f".format(sixMean)} (max=$sixMax)"
        )
        assertTrue("6P Standard should unlock meaningfully faster than Pure Xoshiro ($sixMean vs $pureMean)", sixMean < pureMean - 1.2)
        assertTrue("6P Standard should unlock at least as fast as 2P ($sixMean vs $twoMean)", sixMean <= twoMean)
        assertTrue("6P max unlock drought must stay tightly capped (got $sixMax)", sixMax <= 10)
        assertTrue("4P max unlock drought must stay capped (got $fourMax)", fourMax <= 11)
        assertTrue("2P max unlock drought must stay capped (got $twoMax)", twoMax <= 12)
    }

    @Test
    fun allFourModes_distinctBehaviorAndFairEndgame_6PlayerBoard() {
        val seats6 = listOf(0, 1, 2, 3, 4, 5)
        val uids6 = seats6.map { "u$it" }
        val baseGame = LudoGameState(
            turnSeat = 0,
            phase = LudoGamePhase.ROLL,
            tokens = seats6.associateWith { listOf(-1, -1, -1, -1) }
        )

        // FairDiceDeck uses 24-card jittered deck (23 left after 1 draw) and stores reshuffleAt in 6..11
        val deckRes = LudoDiceEngineRouter.rollDiceWithConfig(
            cfg = LudoDiceEngineConfig(enabled = true, engineMode = LudoDiceEngineMode.FAIR_DICE_DECK),
            game = baseGame,
            seat = 0,
            uid = "u0",
            activeSeats = seats6,
            activeUids = uids6,
            rng = Xoshiro256PlusPlus(1234L),
            isSixPlayer = true
        )
        assertEquals(23, deckRes.nextRngState.bags["u0"]?.size)
        val thresh = deckRes.nextRngState.reshuffleAt["u0"] ?: -1
        assertTrue("FairDiceDeck reshuffleAt should be in 6..11, got $thresh", thresh in 6..11)

        // PureXoshiro leaves bag empty and never sets assistedCount
        val pureRes = LudoDiceEngineRouter.rollDiceWithConfig(
            cfg = LudoDiceEngineConfig(enabled = true, engineMode = LudoDiceEngineMode.PURE_XOSHIRO),
            game = baseGame,
            seat = 0,
            uid = "u0",
            activeSeats = seats6,
            activeUids = uids6,
            rng = Xoshiro256PlusPlus(1234L),
            isSixPlayer = true
        )
        assertTrue(pureRes.nextRngState.bags["u0"].isNullOrEmpty())
        assertEquals(0, pureRes.nextRngState.assistedCount["u0"] ?: 0)

        // 6P endgame fairness: seat 0 at [82, 82, 82, 81] vs 5 opponents all in base -> zero comeback tags & wins 100/100
        val seatToUid = seats6.associateWith { "u$it" }
        var wins = 0
        var illegalComebacks = 0
        for (trial in 0 until 100) {
            val rng = Xoshiro256PlusPlus(0x6600_0000L + trial * 4099L)
            var game = LudoGameState(
                seq = 120L,
                turnSeat = 0,
                phase = LudoGamePhase.ROLL,
                tokens = mapOf(
                    0 to listOf(82, 82, 82, 81),
                    1 to listOf(-1, -1, -1, -1),
                    2 to listOf(-1, -1, -1, -1),
                    3 to listOf(-1, -1, -1, -1),
                    4 to listOf(-1, -1, -1, -1),
                    5 to listOf(-1, -1, -1, -1)
                ),
                rngState = LudoRngState(
                    totalMatchRolls = 120,
                    playerRollCount = uids6.associateWith { 20 }
                )
            )
            var guard = 0
            while (game.phase != LudoGamePhase.FINISHED && guard < 120) {
                guard++
                val s = game.turnSeat
                val u = seatToUid[s]!!
                val pre = game
                val res = LudoDiceEngineRouter.rollDiceWithConfig(
                    cfg = LudoDiceEngineConfig(enabled = true, engineMode = LudoDiceEngineMode.PLOT_TWIST_REALISTIC),
                    game = pre,
                    seat = s,
                    uid = u,
                    activeSeats = seats6,
                    activeUids = uids6,
                    rng = rng,
                    isSixPlayer = true
                )
                if (s != 0 && 0 !in pre.finishOrder &&
                    (res.flavorTag.contains("COMEBACK", ignoreCase = true) || res.flavorTag.contains("MERCY", ignoreCase = true))
                ) {
                    illegalComebacks++
                }
                val rollOut = LudoEngine.applyRoll(pre.copy(rngState = res.nextRngState), s, res.dice, seats6, guard * 1000L, isSixPlayer = true) ?: break
                var next = rollOut.nextState
                val (uRng, uStats) = LudoUniversalFairnessGuard.updateAfterRoll(pre, next, res.nextRngState, s, u, res.dice, rollOut.wasTripleSix, rollOut.validTokenIndices, seatToUid, isSixPlayer = true)
                next = next.copy(rngState = uRng, matchStats = uStats)
                if (rollOut.validTokenIndices.isEmpty()) {
                    next = LudoEngine.applySkipNoMoves(next, seats6, guard * 1000L + 50L, isSixPlayer = true) ?: break
                } else {
                    val idx = LudoEngine.chooseSmartAutoMove(next, s, res.dice, isSixPlayer = true) ?: rollOut.validTokenIndices.first()
                    val mv = LudoEngine.applyMove(next, s, idx, seats6, guard * 1000L + 50L, isSixPlayer = true) ?: break
                    next = mv.nextState
                }
                game = next
            }
            if (game.finishOrder.firstOrNull() == 0) wins++
        }
        assertEquals("6P decisive leader on step 81 must win 100/100", 100, wins)
        assertEquals("6P comeback boosts must stay disabled when leader is in home stretch", 0, illegalComebacks)
    }

    @Test
    fun captureAndEscapeExcitement_boostWithinFairnessBounds() {
        val seats = listOf(0, 2)
        val uids = listOf("p0", "p2")
        // Seat 0 at step 25 can capture Seat 2 at step 2 (global 28) by rolling 3!
        // Seat 0 also has a vulnerable token at step 20 threatened by Seat 2 at step 42? Keep single clear capture case.
        val captureGame = LudoGameState(
            turnSeat = 0,
            phase = LudoGamePhase.ROLL,
            tokens = mapOf(
                0 to listOf(25, -1, -1, -1),
                2 to listOf(2, 10, -1, -1)
            ),
            rngState = LudoRngState(
                totalMatchRolls = 20,
                playerRollCount = mapOf("p0" to 10, "p2" to 10),
                quietBoardTurns = 8
            )
        )
        val plan = LudoPacingEvaluator.buildRollPlan(
            game = captureGame,
            seat = 0,
            uid = "p0",
            activeSeats = seats,
            activeUids = uids,
            isSixPlayer = false,
            isPlotTwist = false
        )
        assertTrue("Capture face 3 should receive positive uplift (> 1.0), got ${plan.multipliers[3]}", plan.multipliers[3] > 1.0)
        assertTrue("Capture uplift must stay strictly bounded (<= 2.0), got ${plan.multipliers[3]}", plan.multipliers[3] <= 2.0)
        assertTrue("All face multipliers must stay inside fair floor/ceiling", (1..6).all { plan.multipliers[it] in 0.50..2.0 })
        assertEquals("CAPTURE_MOMENT", plan.flavorTag)

        // Comeback disabled when opponent is in home stretch (4P: 51..55, 6P: 77..81)
        val laneEnd4P = LudoGameState(
            turnSeat = 2,
            phase = LudoGamePhase.ROLL,
            tokens = mapOf(
                0 to listOf(56, 56, 56, 54),
                2 to listOf(10, 5, -1, -1)
            ),
            rngState = LudoRngState(
                totalMatchRolls = 50,
                playerRollCount = mapOf("p0" to 25, "p2" to 25),
                sixCount = mapOf("p0" to 10, "p2" to 2)
            )
        )
        assertTrue(LudoUniversalFairnessGuard.isAnyOpponentInHomeStretchEndgame(laneEnd4P, seat = 2, activeSeats = seats, isSixPlayer = false))
        val trailingPlan = LudoPacingEvaluator.buildRollPlan(
            game = laneEnd4P,
            seat = 2,
            uid = "p2",
            activeSeats = seats,
            activeUids = uids,
            isSixPlayer = false,
            isPlotTwist = true
        )
        assertTrue("Comeback tag must be suppressed during opponent home-stretch endgame", !trailingPlan.flavorTag.contains("COMEBACK", ignoreCase = true))
    }
}
