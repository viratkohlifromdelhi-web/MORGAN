package com.example.games

import com.example.ludo.ArenaBalanceConstants
import com.example.ludo.ArenaRuleset
import com.example.ludo.LudoDiceRng
import com.example.ludo.LudoEngine
import com.example.ludo.LudoGamePhase
import com.example.ludo.LudoGameState
import com.example.ludo.PlayerDiceBag
import com.example.ludo.SnakesSpecialTileType
import com.example.ludo.SnakesWildcardOutcome
import com.example.ludo.applyMomentumGain
import com.example.ludo.momentumGainLudo
import com.example.ludo.momentumGainSnakes
import com.example.snakes.SnakesDiceBag
import com.example.snakes.SnakesDiceRng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom
import kotlin.math.abs

/**
 * Monte Carlo fairness, symmetry, anti-triple, overshoot, and finish-guard verification
 * for Morgan v2.38 Dynamic Arena (`LudoDiceRng` + `SnakesDiceRng`).
 *
 * Includes a standalone [main] runner so exact Monte Carlo numbers can be verified directly
 * on the JVM even if Robolectric/Maven Central is unavailable.
 */
class DynamicDiceFairnessTest {

    @Test
    fun test1_ludoDynamicArenaFairness_2P_4P_6P() {
        val reports = runLudoDynamicArenaSuite(gamesPerMode = 5_000)
        for (r in reports) {
            assertTrue(r.summary, r.allSeatsBalanced)
            assertTrue(
                "${r.modeLabel}: avgTurnsTo2Active=${fmt2(r.avgTurnsToTwoActive)} > 5.0",
                r.avgTurnsToTwoActive <= 5.0
            )
            if (r.playerCount == 4) {
                assertTrue(
                    "${r.modeLabel}: avgCutsPerGame=${fmt2(r.avgCutsPerGame)} < 4.0",
                    r.avgCutsPerGame >= 4.0
                )
            }
            assertTrue(
                "${r.modeLabel}: comebackWinRateCond=${fmt2(r.comebackWinRatePct)}% < 12.0%",
                r.comebackWinRatePct >= 12.0
            )
        }
    }

    @Test
    fun test2_snakesDynamicArenaFairness_2P_4P_6P() {
        val reports = runSnakesDynamicArenaSuite(gamesPerMode = 5_000)
        for (r in reports) {
            assertTrue(r.summary, r.allSeatsBalanced)
            assertEquals("${r.modeLabel}: out-of-bounds detected", 0, r.outOfBoundsCount)
            assertTrue(
                "${r.modeLabel}: maxMoves=${r.maxMoves} >= 600 (possible loop)",
                r.maxMoves < 600
            )
        }
    }

    @Test
    fun test3_hundredThousandRolls_zeroTripleSixAndBalancedPureClassic() {
        val report = runDistributionAndAntiTripleSuite(draws = 100_000)
        assertEquals("Ludo 18-die shoe triple-6 count must be 0", 0, report.ludoTripleSixes)
        assertEquals("Ludo 18-die shoe any-triple count must be 0", 0, report.ludoAnyTriples)
        assertEquals("Snakes 18-die shoe triple-6 count must be 0", 0, report.snakesTripleSixes)
        assertEquals("Snakes 18-die shoe any-triple count must be 0", 0, report.snakesAnyTriples)
        assertEquals("Ludo PURE_CLASSIC triple-6 count must be 0", 0, report.pureClassicTripleSixes)
        assertEquals("Ludo PURE_CLASSIC must never use warmup or drought guard", 0, report.pureClassicGuardHits)
        assertEquals("Twin dice Ludo must never offer 6 after 6->6", 0, report.ludoTwinBannedSixHits)
        assertEquals("Twin dice Snakes must never offer 6 after 6->6", 0, report.snakesTwinBannedSixHits)
        for (face in 1..6) {
            val lp = report.ludoPurePcts[face]
            val sp = report.snakesPcts[face]
            assertTrue("Ludo PURE_CLASSIC face $face=${fmt2(lp)}% outside [16.0%, 17.4%]", lp in 16.0..17.4)
            assertTrue("Snakes 18-die face $face=${fmt2(sp)}% outside [16.0%, 17.4%]", sp in 16.0..17.4)
        }
    }

    @Test
    fun test4_zeroOvershootClamping_andFinishCardGuards() {
        verifyOvershootAndCardGuards(useJUnit = true)
    }

    @Test
    fun test5_endgameTwoPlayerRace_10kMatchesOneStepFromHome() {
        val report = runEndgameRaceSuite(matches = 10_000)
        assertTrue(
            "Randomized opener Seat 0 win=${fmt2(report.randomSeat0WinPct)}% outside [47.0%, 53.0%]",
            report.randomSeat0WinPct in 47.0..53.0
        )
        assertTrue(
            "Randomized opener Seat 2 win=${fmt2(report.randomSeat2WinPct)}% outside [47.0%, 53.0%]",
            report.randomSeat2WinPct in 47.0..53.0
        )
        assertTrue(
            "Fixed second roller win=${fmt2(report.fixedSecondWinPct)}% outside [42.0%, 49.0%]",
            report.fixedSecondWinPct in 42.0..49.0
        )
    }

    @Test
    fun test6_printAllExactObservedMetrics() {
        val r = runFullReport(gamesPerMode = 5_000, distributionDraws = 100_000, endgameMatches = 10_000)
        assertTrue("Full fairness suite must pass all checks", r)
    }

    companion object {
        private const val LUDO_BASE = -1
        private const val LUDO_START = 0
        private const val LUDO_4P_OUTER_LAST = 50
        private const val LUDO_4P_LANE_START = 51
        private const val LUDO_4P_HOME = 56
        private const val LUDO_4P_LOOP = 52
        private val LUDO_4P_OFFSETS = intArrayOf(0, 13, 26, 39)
        private val LUDO_4P_SAFE = setOf(0, 13, 26, 39, 8, 21, 34, 47)

        private const val LUDO_6P_OUTER_LAST = 76
        private const val LUDO_6P_LANE_START = 77
        private const val LUDO_6P_HOME = 82
        private const val LUDO_6P_LOOP = 78
        private val LUDO_6P_OFFSETS = intArrayOf(0, 13, 26, 39, 52, 65)
        private val LUDO_6P_SAFE = setOf(0, 13, 26, 39, 52, 65, 8, 21, 34, 47, 60, 73)

        // Exact mirror of SnakesBoardPresets.LADDERS / SNAKES (avoids Compose Color dependency in standalone main)
        private val SNAKES_100_LADDERS = linkedMapOf(
            8 to 27, 18 to 24, 25 to 54, 28 to 51,
            56 to 64, 68 to 88, 76 to 97, 79 to 100
        )
        private val SNAKES_100_SNAKES = linkedMapOf(
            98 to 77, 95 to 75, 92 to 69, 87 to 37,
            67 to 30, 63 to 19, 60 to 17, 16 to 7
        )
        private val FAST_64_LADDERS = linkedMapOf(
            4 to 14, 11 to 30, 22 to 41, 35 to 51, 47 to 61
        )
        private val FAST_64_SNAKES = linkedMapOf(
            62 to 42, 56 to 36, 48 to 26, 39 to 18, 25 to 7
        )

        @JvmStatic
        fun main(args: Array<String>) {
            val ok = runFullReport(
                gamesPerMode = 5_000,
                distributionDraws = 100_000,
                endgameMatches = 10_000
            )
            if (!ok) {
                throw AssertionError("DynamicDiceFairnessTest standalone verification failed")
            }
            println("ALL DYNAMIC DICE FAIRNESS CHECKS PASSED.")
        }

        private fun fmt2(v: Double): String = String.format(java.util.Locale.US, "%.2f", v)

        private fun requireInvariant(condition: Boolean, message: String) {
            if (!condition) throw AssertionError(message)
        }

        data class LudoSuiteReport(
            val playerCount: Int,
            val games: Int,
            val seatWinPcts: Map<Int, Double>,
            val allSeatsBalanced: Boolean,
            val avgTurnsToTwoActive: Double,
            val avgCutsPerGame: Double,
            val comebackWinRatePct: Double,
            val comebackAllGamesPct: Double,
            val comebackOpportunities: Int,
            val hotTileClaimsAvg: Double,
            val cardsUsedAvg: Double,
            val avgRollsPerGame: Double,
            val summary: String
        ) {
            val modeLabel: String get() = "${playerCount}P"
        }

        data class SnakesSuiteReport(
            val playerCount: Int,
            val games: Int,
            val seatWinPcts: List<Double>,
            val allSeatsBalanced: Boolean,
            val avgMoves: Double,
            val maxMoves: Int,
            val outOfBoundsCount: Int,
            val avgBumpsPerGame: Double,
            val avgShieldBlocksPerGame: Double,
            val avgSpecialHitsPerGame: Double,
            val summary: String
        ) {
            val modeLabel: String get() = "${playerCount}P"
        }

        data class DistributionReport(
            val draws: Int,
            val ludoPurePcts: DoubleArray,
            val snakesPcts: DoubleArray,
            val ludoTripleSixes: Int,
            val ludoAnyTriples: Int,
            val pureClassicTripleSixes: Int,
            val pureClassicGuardHits: Int,
            val snakesTripleSixes: Int,
            val snakesAnyTriples: Int,
            val ludoTwinBannedSixHits: Int,
            val snakesTwinBannedSixHits: Int
        )

        data class EndgameReport(
            val matches: Int,
            val randomStartSeat0Pct: Double,
            val randomSeat0WinPct: Double,
            val randomSeat2WinPct: Double,
            val fixedFirstWinPct: Double,
            val fixedSecondWinPct: Double
        )

        fun runFullReport(
            gamesPerMode: Int = 5_000,
            distributionDraws: Int = 100_000,
            endgameMatches: Int = 10_000
        ): Boolean {
            println("=== MORGAN v2.38 DYNAMIC DICE FAIRNESS REPORT ===")
            val ludoReports = runLudoDynamicArenaSuite(gamesPerMode)
            for (r in ludoReports) {
                println(r.summary)
                requireInvariant(r.allSeatsBalanced, "Seat imbalance in ${r.playerCount}P Ludo: ${r.summary}")
                requireInvariant(r.avgTurnsToTwoActive <= 5.0, "Ludo ${r.playerCount}P avgTurnsTo2Active=${fmt2(r.avgTurnsToTwoActive)} > 5.0")
                if (r.playerCount == 4) {
                    requireInvariant(r.avgCutsPerGame >= 4.0, "Ludo 4P avgCuts=${fmt2(r.avgCutsPerGame)} < 4.0")
                }
                requireInvariant(r.comebackWinRatePct >= 12.0, "Ludo ${r.playerCount}P comeback=${fmt2(r.comebackWinRatePct)}% < 12.0%")
            }

            val snakesReports = runSnakesDynamicArenaSuite(gamesPerMode)
            for (r in snakesReports) {
                println(r.summary)
                requireInvariant(r.allSeatsBalanced, "Seat imbalance in ${r.playerCount}P Snakes: ${r.summary}")
                requireInvariant(r.outOfBoundsCount == 0, "Out-of-bounds in ${r.playerCount}P Snakes")
                requireInvariant(r.maxMoves < 600, "Loop risk in ${r.playerCount}P Snakes: maxMoves=${r.maxMoves}")
            }

            val dist = runDistributionAndAntiTripleSuite(distributionDraws)
            val ludoFaceStr = (1..6).joinToString(", ") { "$it=${fmt2(dist.ludoPurePcts[it])}%" }
            val snakesFaceStr = (1..6).joinToString(", ") { "$it=${fmt2(dist.snakesPcts[it])}%" }
            println("DIST_LUDO_PURE_${distributionDraws}: $ludoFaceStr | 666=${dist.pureClassicTripleSixes} | shoe666=${dist.ludoTripleSixes} | shoeAnyTriple=${dist.ludoAnyTriples} | guardHits=${dist.pureClassicGuardHits} | twinBanned6=${dist.ludoTwinBannedSixHits}")
            println("DIST_SNAKES_18DIE_${distributionDraws}: $snakesFaceStr | 666=${dist.snakesTripleSixes} | anyTriple=${dist.snakesAnyTriples} | twinBanned6=${dist.snakesTwinBannedSixHits}")
            requireInvariant(dist.ludoTripleSixes == 0 && dist.ludoAnyTriples == 0, "Ludo triple detected")
            requireInvariant(dist.pureClassicTripleSixes == 0 && dist.pureClassicGuardHits == 0, "PURE_CLASSIC violation")
            requireInvariant(dist.snakesTripleSixes == 0 && dist.snakesAnyTriples == 0, "Snakes triple detected")
            requireInvariant(dist.ludoTwinBannedSixHits == 0 && dist.snakesTwinBannedSixHits == 0, "Twin dice banned 6 violation")
            for (f in 1..6) {
                requireInvariant(dist.ludoPurePcts[f] in 16.0..17.4, "Ludo PURE_CLASSIC face $f out of [16.0, 17.4]")
                requireInvariant(dist.snakesPcts[f] in 16.0..17.4, "Snakes face $f out of [16.0, 17.4]")
            }

            verifyOvershootAndCardGuards(useJUnit = false)
            println("GUARD_CHECKS: overshoot=0_clamping | ludo_nudge_home_blocked=true | ludo_twin_finish_blocked=true | snakes_final10_locked=true | hot_tiles_safe_disjoint=true | snakes_special_tiles_disjoint=true | wildcard_swap_guarded=true")

            val end = runEndgameRaceSuite(endgameMatches)
            println(
                "ENDGAME_RACE_${end.matches}_AT_STEP_55: " +
                    "randStartSeat0=${fmt2(end.randomStartSeat0Pct)}% | " +
                    "randWinS0=${fmt2(end.randomSeat0WinPct)}% | " +
                    "randWinS2=${fmt2(end.randomSeat2WinPct)}% | " +
                    "fixedFirstWin=${fmt2(end.fixedFirstWinPct)}% | " +
                    "fixedSecondWin=${fmt2(end.fixedSecondWinPct)}%"
            )
            requireInvariant(end.randomSeat0WinPct in 47.0..53.0, "Random opener S0 outside [47, 53]")
            requireInvariant(end.randomSeat2WinPct in 47.0..53.0, "Random opener S2 outside [47, 53]")
            requireInvariant(end.fixedSecondWinPct in 42.0..49.0, "Fixed second roller outside [42, 49]")
            return true
        }

        fun runLudoDynamicArenaSuite(gamesPerMode: Int = 5_000): List<LudoSuiteReport> {
            val random = SecureRandom()
            return listOf(2, 4, 6).map { n ->
                simulateLudoDynamicArena(playerCount = n, games = gamesPerMode, random = random)
            }
        }

        private fun simulateLudoDynamicArena(
            playerCount: Int,
            games: Int,
            random: SecureRandom
        ): LudoSuiteReport {
            val isSix = playerCount >= 5
            val loopSize = if (isSix) LUDO_6P_LOOP else LUDO_4P_LOOP
            val outerLast = if (isSix) LUDO_6P_OUTER_LAST else LUDO_4P_OUTER_LAST
            val laneStart = if (isSix) LUDO_6P_LANE_START else LUDO_4P_LANE_START
            val homeStep = if (isSix) LUDO_6P_HOME else LUDO_4P_HOME
            val safeSet = if (isSix) LUDO_6P_SAFE else LUDO_4P_SAFE
            val offsets = if (isSix) LUDO_6P_OFFSETS else LUDO_4P_OFFSETS
            val seats = if (playerCount == 2) listOf(0, 2) else (0 until playerCount).toList()

            val wins = mutableMapOf<Int, Int>().apply { seats.forEach { put(it, 0) } }
            var totalCuts = 0L
            var totalTurnsToTwo = 0L
            var twoActiveSamples = 0L
            var comebackWins = 0L
            var comebackOpps = 0L
            var totalHotClaims = 0L
            var totalCardsUsed = 0L
            var totalRolls = 0L

            for (g in 0 until games) {
                val roomSeed = random.nextLong()
                // Starter piece rule: token 0 at START_STEP (0), remaining tokens at BASE_STEP (-1)
                val tokens = mutableMapOf<Int, IntArray>().apply {
                    seats.forEach { put(it, intArrayOf(LUDO_START, LUDO_BASE, LUDO_BASE, LUDO_BASE)) }
                }
                val bags = mutableMapOf<Int, PlayerDiceBag>().apply {
                    seats.forEach { put(it, PlayerDiceBag()) }
                }
                val rollsSoFar = mutableMapOf<Int, Int>().apply { seats.forEach { put(it, 0) } }
                val nonSixTurns = mutableMapOf<Int, Int>().apply { seats.forEach { put(it, 0) } }
                val momentum = mutableMapOf<Int, Int>().apply { seats.forEach { put(it, 0) } }
                val cutStreak = mutableMapOf<Int, Int>().apply { seats.forEach { put(it, 0) } }
                val seatTurns = mutableMapOf<Int, Int>().apply { seats.forEach { put(it, 0) } }
                val firstTwoActiveTurn = mutableMapOf<Int, Int>()

                val startSeat = LudoDiceRng.pickRandomStartingSeat(seats, random)
                var turnIdx = seats.indexOf(startSeat).coerceAtLeast(0)
                var consecSixes = 0
                var gotSixThisTurn = false
                var capturedThisTurn = false
                var roundNumber = 0
                var turnsInRound = 0
                var hotTile = -1
                var midpointChecked = false
                val trailingBig = mutableSetOf<Int>()
                var winner = -1
                var guard = 0

                while (guard < 10_000 && winner == -1) {
                    guard++
                    val seat = seats[turnIdx]
                    if (consecSixes == 0) {
                        seatTurns[seat] = (seatTurns[seat] ?: 0) + 1
                    }
                    val ts = tokens[seat]!!
                    var activeOrFinished = ts.count { it >= LUDO_START }
                    var unlockedNotFinished = ts.count { it in LUDO_START until homeStep }
                    val inEndgame = ts.all { it == homeStep || it >= laneStart } ||
                        (ts.count { it == homeStep } == 3 && ts.any { it >= homeStep - 6 })

                    if (activeOrFinished >= 2 && seat !in firstTwoActiveTurn) {
                        firstTwoActiveTurn[seat] = seatTurns[seat] ?: 1
                    }

                    // Symmetric Momentum card usage outside endgame
                    var diceOverride: Int? = null
                    if (!inEndgame && (momentum[seat] ?: 0) >= ArenaBalanceConstants.MOMENTUM_CARD_THRESHOLD) {
                        val yardIdx = ts.indexOfFirst { it == LUDO_BASE }
                        if (yardIdx >= 0 && unlockedNotFinished < 2) {
                            // REVENGE_DEPLOY
                            ts[yardIdx] = LUDO_START
                            momentum[seat] = 0
                            totalCardsUsed++
                            activeOrFinished++
                            unlockedNotFinished++
                            if (activeOrFinished >= 2 && seat !in firstTwoActiveTurn) {
                                firstTwoActiveTurn[seat] = seatTurns[seat] ?: 1
                            }
                        } else if (ts.any { it in LUDO_START until (homeStep - 6) }) {
                            // TWIN_DICE (symmetric draw honoring anti-triple & finish lock)
                            val forcedBlock = if (consecSixes >= 2) 6 else null
                            val (pair, nextBag) = LudoDiceRng.drawTwinDicePair(
                                bag = bags[seat]!!,
                                inEndgame = false,
                                forcedBlockedFace = forcedBlock,
                                random = random
                            )
                            bags[seat] = nextBag
                            rollsSoFar[seat] = (rollsSoFar[seat] ?: 0) + 1
                            totalRolls++
                            momentum[seat] = 0
                            totalCardsUsed++
                            val d1Allowed = pair.first != 6 || consecSixes < 2
                            val d2Allowed = pair.second != 6 || consecSixes < 2
                            diceOverride = chooseBestTwinDie(
                                seat = seat,
                                ts = ts,
                                d1 = if (d1Allowed) pair.first else -1,
                                d2 = if (d2Allowed) pair.second else -1,
                                tokens = tokens,
                                seats = seats,
                                offsets = offsets,
                                loopSize = loopSize,
                                outerLast = outerLast,
                                laneStart = laneStart,
                                homeStep = homeStep,
                                safeSet = safeSet,
                                hotTile = hotTile
                            )
                        }
                    }

                    val dice = if (diceOverride != null && diceOverride in 1..6) {
                        diceOverride
                    } else {
                        val forcedBlock = if (consecSixes >= 2) 6 else null
                        val (rolled, nextBag, _) = LudoDiceRng.drawDynamicArenaRoll(
                            bag = bags[seat]!!,
                            activeOrFinishedCount = activeOrFinished,
                            unlockedNotFinishedCount = unlockedNotFinished,
                            playerRollsSoFar = rollsSoFar[seat] ?: 0,
                            consecutiveNonSixTurns = nonSixTurns[seat] ?: 0,
                            inEndgame = inEndgame,
                            ruleset = ArenaRuleset.DYNAMIC_ARENA,
                            forcedBlockedFace = forcedBlock,
                            random = random
                        )
                        bags[seat] = nextBag
                        rollsSoFar[seat] = (rollsSoFar[seat] ?: 0) + 1
                        totalRolls++
                        rolled
                    }

                    requireInvariant(!(consecSixes >= 2 && dice == 6), "Triple-6 must never happen in Ludo Dynamic Arena")
                    if (dice == 6) {
                        gotSixThisTurn = true
                        consecSixes++
                    } else {
                        consecSixes = 0
                    }

                    // Determine unique progress leader for Bounty Cut check
                    val progressMap = seats.associateWith { s ->
                        tokens[s]!!.sumOf { if (it < 0) 0 else it }
                    }
                    val maxProg = progressMap.values.maxOrNull() ?: 0
                    val leaderList = progressMap.filterValues { it == maxProg }.keys
                    val uniqueLeader = if (leaderList.size == 1) leaderList.first() else -1
                    val isTrailing = (progressMap[seat] ?: 0) < maxProg - 15

                    val valid = ts.indices.filter { idx ->
                        val p = ts[idx]
                        (p == LUDO_BASE && dice == 6) || (p in LUDO_START until homeStep && p + dice <= homeStep)
                    }

                    var extraTurn = dice == 6
                    if (valid.isEmpty()) {
                        val delta = momentumGainLudo(
                            noLegalMove = true,
                            isTrailing = isTrailing,
                            rolledLow = dice <= 2,
                            inEndgame = inEndgame
                        )
                        momentum[seat] = applyMomentumGain(momentum[seat] ?: 0, delta)
                        extraTurn = false
                    } else {
                        // Optional symmetrical TACTICAL_NUDGE when momentum full & no yard deploy
                        val chosenIdx = pickSmartLudoMove(
                            seat = seat,
                            ts = ts,
                            valid = valid,
                            dice = dice,
                            tokens = tokens,
                            seats = seats,
                            uniqueLeader = uniqueLeader,
                            offsets = offsets,
                            loopSize = loopSize,
                            outerLast = outerLast,
                            laneStart = laneStart,
                            homeStep = homeStep,
                            safeSet = safeSet,
                            hotTile = hotTile
                        )
                        val fromStep = ts[chosenIdx]
                        val toStep = if (fromStep == LUDO_BASE) LUDO_START else fromStep + dice
                        ts[chosenIdx] = toStep

                        var cutMade = false
                        var bountyCutMade = false
                        var landedHot = false

                        if (toStep == homeStep) {
                            extraTurn = true
                            if (ts.all { it == homeStep }) {
                                winner = seat
                            }
                        } else if (toStep in LUDO_START..outerLast) {
                            val gi = (offsets[seat] + toStep) % loopSize
                            if (gi !in safeSet) {
                                for (opp in seats) {
                                    if (opp == seat) continue
                                    val oppTokens = tokens[opp]!!
                                    val matchIndices = oppTokens.indices.filter { oi ->
                                        val op = oppTokens[oi]
                                        op in LUDO_START..outerLast && (offsets[opp] + op) % loopSize == gi
                                    }
                                    if (matchIndices.size == 1) {
                                        oppTokens[matchIndices[0]] = LUDO_BASE
                                        cutMade = true
                                        capturedThisTurn = true
                                        bountyCutMade = (!inEndgame && opp == uniqueLeader)
                                        totalCuts++
                                        extraTurn = true
                                        val victimEndgame = oppTokens.all { it == homeStep || it >= laneStart }
                                        val victimGain = momentumGainLudo(
                                            wasCutByEnemy = true,
                                            inEndgame = victimEndgame
                                        )
                                        momentum[opp] = applyMomentumGain(momentum[opp] ?: 0, victimGain)
                                        break
                                    }
                                }
                            }
                            if (gi == hotTile && hotTile >= 0) {
                                hotTile = -1
                                totalHotClaims++
                                if (!inEndgame) {
                                    landedHot = true
                                    extraTurn = true
                                }
                            }
                        }

                        val streakBonus = cutMade && (cutStreak[seat] ?: 0) >= 1
                        val gain = momentumGainLudo(
                            bountyCutMade = bountyCutMade,
                            cutMade = cutMade,
                            landedHotTile = landedHot,
                            isTrailing = isTrailing,
                            rolledLow = dice <= 2,
                            cutStreakBonus = streakBonus,
                            inEndgame = inEndgame
                        )
                        momentum[seat] = applyMomentumGain(momentum[seat] ?: 0, gain)

                        if (ts.count { it >= LUDO_START } >= 2 && seat !in firstTwoActiveTurn) {
                            firstTwoActiveTurn[seat] = seatTurns[seat] ?: 1
                        }
                    }

                    if (!midpointChecked) {
                        val updatedProg = seats.associateWith { s -> tokens[s]!!.sumOf { if (it < 0) 0 else it } }
                        val maxP = updatedProg.values.maxOrNull() ?: 0
                        if (maxP >= 0.5 * 4 * homeStep) {
                            midpointChecked = true
                            for ((s, pr) in updatedProg) {
                                if (maxP - pr >= 0.25 * maxP) {
                                    trailingBig.add(s)
                                }
                            }
                            if (trailingBig.isNotEmpty()) comebackOpps++
                        }
                    }

                    if (winner != -1) break

                    if (!extraTurn) {
                        nonSixTurns[seat] = if (gotSixThisTurn) 0 else (nonSixTurns[seat] ?: 0) + 1
                        cutStreak[seat] = if (capturedThisTurn) (cutStreak[seat] ?: 0) + 1 else 0
                        gotSixThisTurn = false
                        capturedThisTurn = false
                        consecSixes = 0
                        turnIdx = (turnIdx + 1) % seats.size
                        turnsInRound++
                        if (turnsInRound >= seats.size) {
                            turnsInRound = 0
                            roundNumber++
                            if (roundNumber % ArenaBalanceConstants.LUDO_HOT_TILE_INTERVAL_ROUNDS == 0) {
                                hotTile = LudoDiceRng.pickHotTileGlobalIdx(
                                    roomSeed = roomSeed,
                                    roundNumber = roundNumber,
                                    isSixPlayer = isSix,
                                    safeGlobalIndices = safeSet
                                )
                            }
                        }
                    }
                }

                requireInvariant(winner != -1, "Ludo ${playerCount}P game $g did not finish within 10000 rolls")
                wins[winner] = (wins[winner] ?: 0) + 1
                if (winner in trailingBig) comebackWins++
                for (s in seats) {
                    val t = firstTwoActiveTurn[s]
                    if (t != null) {
                        totalTurnsToTwo += t
                        twoActiveSamples++
                    }
                }
            }

            val expectedPct = 100.0 / playerCount
            val winPcts = seats.associateWith { s -> (wins[s] ?: 0) * 100.0 / games }
            val balanced = winPcts.values.all { abs(it - expectedPct) <= 3.5 }
            val avgTurnsToTwo = totalTurnsToTwo.toDouble() / twoActiveSamples.coerceAtLeast(1)
            val avgCuts = totalCuts.toDouble() / games
            val comebackCondPct = comebackWins * 100.0 / comebackOpps.coerceAtLeast(1)
            val comebackAllPct = comebackWins * 100.0 / games
            val hotAvg = totalHotClaims.toDouble() / games
            val cardAvg = totalCardsUsed.toDouble() / games
            val rollsAvg = totalRolls.toDouble() / games
            val winStr = winPcts.entries.joinToString(", ") { "S${it.key}=${fmt2(it.value)}%" }
            val summary = "LUDO_DYNAMIC_${playerCount}P (${games}g): [$winStr] (target ${fmt2(expectedPct)}±3.5%) | " +
                "avgTurnsTo2=${fmt2(avgTurnsToTwo)} | avgCuts=${fmt2(avgCuts)} | " +
                "comebackCond=${fmt2(comebackCondPct)}% (all=${fmt2(comebackAllPct)}%, opps=${comebackOpps}/${games}) | " +
                "hotClaims/g=${fmt2(hotAvg)} | cards/g=${fmt2(cardAvg)} | avgRolls/g=${fmt2(rollsAvg)}"

            return LudoSuiteReport(
                playerCount = playerCount,
                games = games,
                seatWinPcts = winPcts,
                allSeatsBalanced = balanced,
                avgTurnsToTwoActive = avgTurnsToTwo,
                avgCutsPerGame = avgCuts,
                comebackWinRatePct = comebackCondPct,
                comebackAllGamesPct = comebackAllPct,
                comebackOpportunities = comebackOpps.toInt(),
                hotTileClaimsAvg = hotAvg,
                cardsUsedAvg = cardAvg,
                avgRollsPerGame = rollsAvg,
                summary = summary
            )
        }

        private fun chooseBestTwinDie(
            seat: Int,
            ts: IntArray,
            d1: Int,
            d2: Int,
            tokens: Map<Int, IntArray>,
            seats: List<Int>,
            offsets: IntArray,
            loopSize: Int,
            outerLast: Int,
            laneStart: Int,
            homeStep: Int,
            safeSet: Set<Int>,
            hotTile: Int
        ): Int {
            val candidates = listOf(d1, d2).filter { it in 1..6 }
            if (candidates.isEmpty()) return 1
            var bestDie = candidates.first()
            var bestScore = Int.MIN_VALUE
            for (d in candidates) {
                val legal = ts.indices.filter { idx ->
                    val p = ts[idx]
                    (p == LUDO_BASE && d == 6) ||
                        (p in LUDO_START until homeStep && LudoDiceRng.canUseTwinDiceForFinish(p, d, homeStep))
                }
                if (legal.isEmpty()) continue
                val moveIdx = pickSmartLudoMove(
                    seat, ts, legal, d, tokens, seats, -1, offsets, loopSize, outerLast, laneStart, homeStep, safeSet, hotTile
                )
                val from = ts[moveIdx]
                val to = if (from == LUDO_BASE) LUDO_START else from + d
                val score = scoreLudoCandidate(seat, from, to, d, tokens, seats, -1, offsets, loopSize, outerLast, laneStart, homeStep, safeSet, hotTile)
                if (score > bestScore) {
                    bestScore = score
                    bestDie = d
                }
            }
            return bestDie
        }

        private fun pickSmartLudoMove(
            seat: Int,
            ts: IntArray,
            valid: List<Int>,
            dice: Int,
            tokens: Map<Int, IntArray>,
            seats: List<Int>,
            uniqueLeader: Int,
            offsets: IntArray,
            loopSize: Int,
            outerLast: Int,
            laneStart: Int,
            homeStep: Int,
            safeSet: Set<Int>,
            hotTile: Int
        ): Int {
            var bestIdx = valid.first()
            var bestScore = Int.MIN_VALUE
            for (idx in valid) {
                val from = ts[idx]
                val to = if (from == LUDO_BASE) LUDO_START else from + dice
                val score = scoreLudoCandidate(seat, from, to, dice, tokens, seats, uniqueLeader, offsets, loopSize, outerLast, laneStart, homeStep, safeSet, hotTile)
                if (score > bestScore) {
                    bestScore = score
                    bestIdx = idx
                }
            }
            return bestIdx
        }

        private fun scoreLudoCandidate(
            seat: Int,
            from: Int,
            to: Int,
            dice: Int,
            tokens: Map<Int, IntArray>,
            seats: List<Int>,
            uniqueLeader: Int,
            offsets: IntArray,
            loopSize: Int,
            outerLast: Int,
            laneStart: Int,
            homeStep: Int,
            safeSet: Set<Int>,
            hotTile: Int
        ): Int {
            if (to == homeStep) return 100_000 + from
            var score = to * 15 + dice
            if (from == LUDO_BASE) {
                val unlocked = tokens[seat]!!.count { it in LUDO_START until homeStep }
                score += if (unlocked < 2) 16_000 else 6_000
            }
            if (to >= laneStart) score += 40_000 + to * 20
            if (to in LUDO_START..outerLast) {
                val gi = (offsets[seat] + to) % loopSize
                if (gi !in safeSet) {
                    for (opp in seats) {
                        if (opp == seat) continue
                        val oppTokens = tokens[opp]!!
                        val countOnTile = oppTokens.count { op ->
                            op in LUDO_START..outerLast && (offsets[opp] + op) % loopSize == gi
                        }
                        if (countOnTile == 1) {
                            val baseBonus = if (opp == uniqueLeader) 38_000 else 30_000
                            score += if (from < outerLast - 20) baseBonus else baseBonus / 2
                            break
                        }
                    }
                } else {
                    score += 8_000
                }
                val ownCount = tokens[seat]!!.count { own ->
                    own in LUDO_START..outerLast && (offsets[seat] + own) % loopSize == gi
                }
                if (ownCount >= 1) score += 6_000
                if (gi == hotTile && hotTile >= 0) score += 14_000
            }
            return score
        }

        fun runSnakesDynamicArenaSuite(gamesPerMode: Int = 5_000): List<SnakesSuiteReport> {
            val random = SecureRandom()
            return listOf(2, 4, 6).map { n ->
                simulateSnakesDynamicArena(playerCount = n, games = gamesPerMode, random = random)
            }
        }

        private fun simulateSnakesDynamicArena(
            playerCount: Int,
            games: Int,
            random: SecureRandom
        ): SnakesSuiteReport {
            val target = 100
            val ladders = SNAKES_100_LADDERS
            val snakes = SNAKES_100_SNAKES
            val wins = IntArray(playerCount)
            var totalMoves = 0L
            var maxMoves = 0
            var outOfBounds = 0
            var totalBumps = 0L
            var totalShieldBlocks = 0L
            var totalSpecialHits = 0L

            for (g in 0 until games) {
                val roomSeed = random.nextLong()
                val specials = SnakesDiceRng.generateSpecialTiles(roomSeed, target, ladders, snakes)
                val uids = (0 until playerCount).map { "p$it" }
                val bags = Array(playerCount) { SnakesDiceBag() }
                val pos = IntArray(playerCount) // starts at 0, moves from Roll 1 (no LOCKED_NEED_ONE!)
                val shields = IntArray(playerCount)
                val momentum = IntArray(playerCount)

                val startUid = SnakesDiceRng.pickRandomStartingUid(uids, random)
                var turn = uids.indexOf(startUid).coerceAtLeast(0)
                var consecSixes = 0
                var ladderBonusUsed = false
                var moves = 0
                var winner = -1

                while (moves < 650 && winner == -1) {
                    moves++
                    var dice: Int
                    val forcedBlock = if (consecSixes >= 2) 6 else null

                    // Symmetric Twin Dice / Shield usage outside final 10 squares
                    if (momentum[turn] >= ArenaBalanceConstants.MOMENTUM_CARD_THRESHOLD &&
                        SnakesDiceRng.canApplyCardAt(pos[turn], target)
                    ) {
                        momentum[turn] = 0
                        if (shields[turn] == 0) {
                            shields[turn] = 1
                            val (rolled, nextBag) = SnakesDiceRng.drawNextRoll(bags[turn], forcedBlock, random)
                            bags[turn] = nextBag
                            dice = rolled
                        } else {
                            val (pair, nextBag) = SnakesDiceRng.drawTwinDicePair(bags[turn], forcedBlock, random)
                            bags[turn] = nextBag
                            val d1 = if (pair.first == 6 && consecSixes >= 2) 1 else pair.first
                            val d2 = if (pair.second == 6 && consecSixes >= 2) 1 else pair.second
                            dice = pickBestSnakesTwinDie(pos[turn], d1, d2, target, ladders, snakes)
                        }
                    } else {
                        val (rolled, nextBag) = SnakesDiceRng.drawNextRoll(bags[turn], forcedBlock, random)
                        bags[turn] = nextBag
                        dice = rolled
                    }

                    requireInvariant(!(consecSixes >= 2 && dice == 6), "Triple-6 must never happen in Snakes")
                    var extraTurn = dice == 6 && consecSixes < 2
                    consecSixes = if (dice == 6) consecSixes + 1 else 0

                    var nextPos = pos[turn] + dice
                    // Overshoot Bounce
                    if (nextPos > target) {
                        nextPos = target - (nextPos - target)
                    }
                    if (nextPos < 1 || nextPos > target) outOfBounds++

                    if (nextPos == target) {
                        pos[turn] = target
                        winner = turn
                        break
                    }

                    // Bump -4 (safely nudged off any snake head)
                    for (opp in 0 until playerCount) {
                        if (opp != turn && pos[opp] == nextPos && nextPos > 1) {
                            var bumped = (nextPos - ArenaBalanceConstants.SNAKES_BUMP_PENALTY).coerceAtLeast(1)
                            while (bumped in snakes.keys && bumped > 1) bumped--
                            pos[opp] = bumped
                            totalBumps++
                            val oppEnd = !SnakesDiceRng.canApplyCardAt(bumped, target)
                            momentum[opp] = applyMomentumGain(
                                momentum[opp],
                                momentumGainSnakes(wasBumpedByEnemy = true, inEndgame = oppEnd)
                            )
                            extraTurn = true
                        }
                    }

                    // Ladder + Golden Ladder Chain (once per turn outside final 10 squares)
                    val ladderTop = ladders[nextPos]
                    if (ladderTop != null) {
                        nextPos = ladderTop
                        if (nextPos == target) {
                            pos[turn] = target
                            winner = turn
                            break
                        }
                        if (!ladderBonusUsed && SnakesDiceRng.canApplyCardAt(nextPos, target)) {
                            ladderBonusUsed = true
                            extraTurn = true
                        }
                    }

                    // Snake bite / Shield block
                    val snakeTail = snakes[nextPos]
                    if (snakeTail != null) {
                        if (shields[turn] > 0) {
                            shields[turn]--
                            totalShieldBlocks++
                        } else {
                            val drop = nextPos - snakeTail
                            nextPos = snakeTail
                            val inEnd = !SnakesDiceRng.canApplyCardAt(nextPos, target)
                            momentum[turn] = applyMomentumGain(
                                momentum[turn],
                                momentumGainSnakes(snakeDropTiles = drop, inEndgame = inEnd)
                            )
                        }
                    }

                    // Deterministic Special Tiles
                    val sp = specials[nextPos]
                    if (sp != null) {
                        totalSpecialHits++
                        when (sp) {
                            SnakesSpecialTileType.SPRINT_3 -> {
                                nextPos = (nextPos + 3).coerceAtMost(target - 1)
                                val top2 = ladders[nextPos]
                                val tail2 = snakes[nextPos]
                                if (top2 != null) {
                                    nextPos = top2
                                    if (nextPos == target) {
                                        pos[turn] = target
                                        winner = turn
                                        break
                                    }
                                } else if (tail2 != null) {
                                    if (shields[turn] > 0) {
                                        shields[turn]--
                                        totalShieldBlocks++
                                    } else {
                                        nextPos = tail2
                                    }
                                }
                            }
                            SnakesSpecialTileType.FREE_SHIELD -> {
                                shields[turn] = (shields[turn] + 1).coerceAtMost(2)
                            }
                            SnakesSpecialTileType.EXTRA_ROLL -> {
                                if (SnakesDiceRng.canApplyCardAt(nextPos, target)) {
                                    extraTurn = true
                                }
                            }
                            SnakesSpecialTileType.WILDCARD -> {
                                val leaderPos = pos.maxOrNull() ?: 0
                                val behindLeader = nextPos < leaderPos
                                val outcome = SnakesDiceRng.rollWildcardOutcome(
                                    roomSeed = roomSeed,
                                    moveSeq = moves,
                                    actorBehindLeader = behindLeader,
                                    leaderPos = leaderPos,
                                    targetSquare = target
                                )
                                when (outcome) {
                                    SnakesWildcardOutcome.SWAP_NEAREST_AHEAD -> {
                                        requireInvariant(
                                            behindLeader && leaderPos < target - ArenaBalanceConstants.SNAKES_ENDGAME_LOCK_OFFSET,
                                            "Wildcard SWAP forbidden near finish or for leader"
                                        )
                                        val aheadIdx = (0 until playerCount)
                                            .filter { it != turn && pos[it] > nextPos }
                                            .minByOrNull { pos[it] }
                                        if (aheadIdx != null) {
                                            val swapPos = pos[aheadIdx]
                                            pos[aheadIdx] = nextPos
                                            nextPos = swapPos
                                        }
                                    }
                                    SnakesWildcardOutcome.ROCKET_5 -> {
                                        val maxRocket = target - ArenaBalanceConstants.SNAKES_ENDGAME_LOCK_OFFSET - 1
                                        nextPos = maxOf(nextPos, (nextPos + 5).coerceAtMost(maxRocket))
                                    }
                                    SnakesWildcardOutcome.SHIELD_UP -> {
                                        shields[turn] = (shields[turn] + 1).coerceAtMost(2)
                                    }
                                    SnakesWildcardOutcome.ALL_BACK_2 -> {
                                        for (opp in 0 until playerCount) {
                                            if (opp != turn && pos[opp] > 1) {
                                                var dropped = (pos[opp] - 2).coerceAtLeast(1)
                                                while (dropped in snakes.keys && dropped > 1) dropped--
                                                pos[opp] = dropped
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val leaderAfter = pos.maxOrNull() ?: 0
                    val trailing = nextPos < leaderAfter - 12
                    momentum[turn] = applyMomentumGain(
                        momentum[turn],
                        momentumGainSnakes(
                            rolledLow = dice <= 2,
                            isTrailing = trailing,
                            inEndgame = !SnakesDiceRng.canApplyCardAt(nextPos, target)
                        )
                    )

                    if (nextPos < 1 || nextPos > target) outOfBounds++
                    pos[turn] = nextPos

                    if (!extraTurn) {
                        turn = (turn + 1) % playerCount
                        consecSixes = 0
                        ladderBonusUsed = false
                    }
                }

                if (winner != -1) wins[winner]++
                totalMoves += moves
                if (moves > maxMoves) maxMoves = moves
            }

            val expectedPct = 100.0 / playerCount
            val winPcts = wins.map { it * 100.0 / games }
            val balanced = winPcts.all { abs(it - expectedPct) <= 3.5 }
            val avgMoves = totalMoves.toDouble() / games
            val winStr = winPcts.withIndex().joinToString(", ") { "S${it.index}=${fmt2(it.value)}%" }
            val summary = "SNAKES_DYNAMIC_${playerCount}P (${games}g): [$winStr] (target ${fmt2(expectedPct)}±3.5%) | " +
                "avgMoves=${fmt2(avgMoves)} | maxMoves=$maxMoves | oob=$outOfBounds | " +
                "bumps/g=${fmt2(totalBumps.toDouble() / games)} | shieldBlocks/g=${fmt2(totalShieldBlocks.toDouble() / games)} | " +
                "specials/g=${fmt2(totalSpecialHits.toDouble() / games)}"

            return SnakesSuiteReport(
                playerCount = playerCount,
                games = games,
                seatWinPcts = winPcts,
                allSeatsBalanced = balanced,
                avgMoves = avgMoves,
                maxMoves = maxMoves,
                outOfBoundsCount = outOfBounds,
                avgBumpsPerGame = totalBumps.toDouble() / games,
                avgShieldBlocksPerGame = totalShieldBlocks.toDouble() / games,
                avgSpecialHitsPerGame = totalSpecialHits.toDouble() / games,
                summary = summary
            )
        }

        private fun pickBestSnakesTwinDie(
            curPos: Int,
            d1: Int,
            d2: Int,
            target: Int,
            ladders: Map<Int, Int>,
            snakes: Map<Int, Int>
        ): Int {
            fun eval(d: Int): Int {
                var p = curPos + d
                if (p > target) p = target - (p - target)
                ladders[p]?.let { p = it }
                snakes[p]?.let { p = it }
                return p
            }
            return if (eval(d2) > eval(d1)) d2 else d1
        }

        fun runDistributionAndAntiTripleSuite(draws: Int = 100_000): DistributionReport {
            val random = SecureRandom()

            // Ludo balanced 18-die shoe
            var ludoBag = PlayerDiceBag()
            var lp2 = 0
            var lp1 = 0
            var ludoTriple6 = 0
            var ludoAnyTriple = 0
            repeat(draws) {
                val (f, nb) = LudoDiceRng.drawNextRoll(ludoBag, random = random)
                if (lp2 == f && lp1 == f) {
                    ludoAnyTriple++
                    if (f == 6) ludoTriple6++
                }
                lp2 = lp1; lp1 = f; ludoBag = nb
            }

            // Ludo PURE_CLASSIC via drawDynamicArenaRoll
            var pureBag = PlayerDiceBag()
            val pureCounts = IntArray(7)
            var pp2 = 0
            var pp1 = 0
            var pureTriple6 = 0
            var pureGuardHits = 0
            repeat(draws) {
                val (f, nb, usedGuard) = LudoDiceRng.drawDynamicArenaRoll(
                    bag = pureBag,
                    activeOrFinishedCount = 0,
                    unlockedNotFinishedCount = 0,
                    playerRollsSoFar = 0,
                    consecutiveNonSixTurns = 10,
                    inEndgame = false,
                    ruleset = ArenaRuleset.PURE_CLASSIC,
                    random = random
                )
                if (usedGuard) pureGuardHits++
                pureCounts[f]++
                if (pp2 == 6 && pp1 == 6 && f == 6) pureTriple6++
                pp2 = pp1; pp1 = f; pureBag = nb
            }

            // Snakes balanced 18-die shoe
            var snakesBag = SnakesDiceBag()
            val snakesCounts = IntArray(7)
            var sp2 = 0
            var sp1 = 0
            var snakesTriple6 = 0
            var snakesAnyTriple = 0
            repeat(draws) {
                val (f, nb) = SnakesDiceRng.drawNextRoll(snakesBag, random = random)
                snakesCounts[f]++
                if (sp2 == f && sp1 == f) {
                    snakesAnyTriple++
                    if (f == 6) snakesTriple6++
                }
                sp2 = sp1; sp1 = f; snakesBag = nb
            }

            // Twin dice anti-triple stress test (10,000 draws after 6->6)
            var ludoTwin6 = 0
            var snakesTwin6 = 0
            repeat(10_000) {
                val lBag = PlayerDiceBag(remaining = LudoDiceRng.createShuffledShoe(random), recentRolls = listOf(6, 6))
                val (lp, _) = LudoDiceRng.drawTwinDicePair(lBag, inEndgame = false, forcedBlockedFace = 6, random = random)
                if (lp.first == 6 || lp.second == 6) ludoTwin6++

                val sBag = SnakesDiceBag(remaining = SnakesDiceRng.createShuffledShoe(random), recentRolls = listOf(6, 6))
                val (sp, _) = SnakesDiceRng.drawTwinDicePair(sBag, forcedBlockedFace = 6, random = random)
                if (sp.first == 6 || sp.second == 6) snakesTwin6++
            }

            return DistributionReport(
                draws = draws,
                ludoPurePcts = DoubleArray(7) { f -> if (f in 1..6) pureCounts[f] * 100.0 / draws else 0.0 },
                snakesPcts = DoubleArray(7) { f -> if (f in 1..6) snakesCounts[f] * 100.0 / draws else 0.0 },
                ludoTripleSixes = ludoTriple6,
                ludoAnyTriples = ludoAnyTriple,
                pureClassicTripleSixes = pureTriple6,
                pureClassicGuardHits = pureGuardHits,
                snakesTripleSixes = snakesTriple6,
                snakesAnyTriples = snakesAnyTriple,
                ludoTwinBannedSixHits = ludoTwin6,
                snakesTwinBannedSixHits = snakesTwin6
            )
        }

        fun verifyOvershootAndCardGuards(useJUnit: Boolean) {
            fun checkEq(expected: Any?, actual: Any?, msg: String) {
                if (useJUnit) assertEquals(msg, expected, actual) else requireInvariant(expected == actual, "$msg (expected=$expected, actual=$actual)")
            }
            fun checkTrue(cond: Boolean, msg: String) {
                if (useJUnit) assertTrue(msg, cond) else requireInvariant(cond, msg)
            }
            fun checkFalse(cond: Boolean, msg: String) {
                if (useJUnit) assertFalse(msg, cond) else requireInvariant(!cond, msg)
            }
            fun checkNull(v: Any?, msg: String) {
                if (useJUnit) assertNull(msg, v) else requireInvariant(v == null, "$msg (got=$v)")
            }
            fun checkNotNull(v: Any?, msg: String) {
                if (useJUnit) assertNotNull(msg, v) else requireInvariant(v != null, msg)
            }

            // 1. Ludo zero-overshoot invariants on 0-indexed HOME_STEP = 56 & HOME_LANE_END_STEP = 55
            checkEq(56, LudoEngine.HOME_STEP, "HOME_STEP must stay 56")
            checkEq(55, LudoEngine.HOME_LANE_END_STEP, "HOME_LANE_END_STEP must stay 55")
            checkEq(82, LudoEngine.SIX_HOME_STEP, "SIX_HOME_STEP must stay 82")
            for (d in 2..6) {
                checkFalse(LudoEngine.canTokenMove(55, d), "55 + $d must be illegal (overshoot)")
            }
            checkTrue(LudoEngine.canTokenMove(55, 1), "55 + 1 must be exact finish to 56")
            val overshootState = LudoGameState(
                seq = 1L,
                turnSeat = 0,
                phase = LudoGamePhase.MOVE,
                diceValue = 5,
                tokens = mapOf(0 to listOf(56, 56, 56, 53), 2 to listOf(10, -1, -1, -1))
            )
            checkNull(LudoEngine.applyMove(overshootState, 0, 3, listOf(0, 2), 1_000L), "applyMove must reject overshoot")
            checkEq(53, overshootState.tokensForSeat(0)[3], "Token must never clamp to 55 or 56")

            // 2. Tactical Nudge finish-line guards (4P & 6P)
            checkNull(LudoDiceRng.validateTacticalNudgeTarget(55, 2, -1, 56), "Nudge onto HOME_STEP 56 forbidden")
            checkNull(LudoDiceRng.validateTacticalNudgeTarget(53, 2, 1, 56), "Nudge onto HOME_STEP 56 forbidden")
            checkNull(LudoDiceRng.validateTacticalNudgeTarget(50, 5, 1, 56), "Nudge onto HOME_STEP 56 forbidden")
            checkEq(5, LudoDiceRng.validateTacticalNudgeTarget(50, 4, 1, 56), "Legal nudge to 55 allowed")
            checkNull(LudoDiceRng.validateTacticalNudgeTarget(81, 2, -1, 82), "6P nudge onto SIX_HOME_STEP 82 forbidden")
            checkNull(LudoDiceRng.validateTacticalNudgeTarget(10, 6, 1, 56), "Result 7 out of 1..6 forbidden")
            checkNull(LudoDiceRng.validateTacticalNudgeTarget(10, 1, -1, 56), "Result 0 out of 1..6 forbidden")
            checkNull(LudoDiceRng.validateTacticalNudgeTarget(10, 3, 2, 56), "Delta 2 forbidden")

            // 3. Twin Dice finish-line guards (4P & 6P)
            for (step in 51..55) {
                for (die in 1..6) {
                    checkFalse(LudoDiceRng.canUseTwinDiceForFinish(step, die, 56), "Twin dice disabled at step $step")
                }
            }
            checkFalse(LudoDiceRng.canUseTwinDiceForFinish(50, 6, 56), "Twin dice cannot land on HOME_STEP 56")
            checkTrue(LudoDiceRng.canUseTwinDiceForFinish(50, 5, 56), "Twin dice allowed at 50 + 5 = 55")
            for (step in 77..81) {
                checkFalse(LudoDiceRng.canUseTwinDiceForFinish(step, 1, 82), "6P twin dice disabled at step $step")
            }
            checkFalse(LudoDiceRng.canUseTwinDiceForFinish(76, 6, 82), "6P twin dice cannot land on SIX_HOME_STEP 82")

            // 4. Snakes final-10 lock & Step Nudge finish guard
            checkTrue(SnakesDiceRng.canApplyCardAt(89, 100), "Card allowed at 89/100")
            checkFalse(SnakesDiceRng.canApplyCardAt(90, 100), "Card locked at 90/100")
            checkTrue(SnakesDiceRng.canApplyCardAt(53, 64), "Card allowed at 53/64")
            checkFalse(SnakesDiceRng.canApplyCardAt(54, 64), "Card locked at 54/64")
            checkNull(SnakesDiceRng.validateStepNudge(90, 2, -1, 100), "Step nudge locked at 90/100")
            checkNull(SnakesDiceRng.validateStepNudge(99, 2, -1, 100), "Step nudge onto 100 forbidden")
            checkEq(5, SnakesDiceRng.validateStepNudge(89, 4, 1, 100), "Step nudge allowed at 89/100")
            checkNull(SnakesDiceRng.validateStepNudge(54, 2, -1, 64), "Step nudge locked at 54/64")

            // 5. Hot tile determinism & safe-tile exclusion (4P & 6P)
            for (seed in 1L..500L) {
                val h4 = LudoDiceRng.pickHotTileGlobalIdx(seed * 997L, 6, false, LUDO_4P_SAFE)
                val h4Repeat = LudoDiceRng.pickHotTileGlobalIdx(seed * 997L, 6, false, LUDO_4P_SAFE)
                checkEq(h4, h4Repeat, "4P hot tile must be deterministic")
                checkTrue(h4 in 0 until 52 && h4 !in LUDO_4P_SAFE, "4P hot tile $h4 must be non-safe outer tile")

                val h6 = LudoDiceRng.pickHotTileGlobalIdx(seed * 997L, 6, true, LUDO_6P_SAFE)
                val h6Repeat = LudoDiceRng.pickHotTileGlobalIdx(seed * 997L, 6, true, LUDO_6P_SAFE)
                checkEq(h6, h6Repeat, "6P hot tile must be deterministic")
                checkTrue(h6 in 0 until 78 && h6 !in LUDO_6P_SAFE, "6P hot tile $h6 must be non-safe outer tile")
            }

            // 6. Snakes special tiles disjointness & determinism (100-sq & Fast-64)
            val forbidden100 = setOf(1, 100) + SNAKES_100_LADDERS.keys + SNAKES_100_LADDERS.values +
                SNAKES_100_SNAKES.keys + SNAKES_100_SNAKES.values
            val forbidden64 = setOf(1, 64) + FAST_64_LADDERS.keys + FAST_64_LADDERS.values +
                FAST_64_SNAKES.keys + FAST_64_SNAKES.values
            for (seed in 1L..100L) {
                val s100 = SnakesDiceRng.generateSpecialTiles(seed * 1337L, 100, SNAKES_100_LADDERS, SNAKES_100_SNAKES)
                val s100Repeat = SnakesDiceRng.generateSpecialTiles(seed * 1337L, 100, SNAKES_100_LADDERS, SNAKES_100_SNAKES)
                checkEq(s100, s100Repeat, "100-sq special tiles must be deterministic")
                checkEq(6, s100.size, "100-sq special tiles count should be 6")
                for (sq in s100.keys) {
                    checkTrue(sq in 10..88 && sq !in forbidden100, "100-sq special tile $sq invalid")
                }

                val s64 = SnakesDiceRng.generateSpecialTiles(seed * 1337L, 64, FAST_64_LADDERS, FAST_64_SNAKES)
                val s64Repeat = SnakesDiceRng.generateSpecialTiles(seed * 1337L, 64, FAST_64_LADDERS, FAST_64_SNAKES)
                checkEq(s64, s64Repeat, "Fast-64 special tiles must be deterministic")
                checkEq(5, s64.size, "Fast-64 special tiles count should be 5")
                for (sq in s64.keys) {
                    checkTrue(sq in 8..52 && sq !in forbidden64, "Fast-64 special tile $sq invalid")
                }
            }

            // 7. Wildcard comeback wheel swap guard
            for (seq in 1..1_000) {
                val leaderRoll = SnakesDiceRng.rollWildcardOutcome(42L, seq, actorBehindLeader = false, leaderPos = 50, targetSquare = 100)
                checkTrue(leaderRoll != SnakesWildcardOutcome.SWAP_NEAREST_AHEAD, "Leader must never roll SWAP_NEAREST_AHEAD")
                val endgameRoll = SnakesDiceRng.rollWildcardOutcome(42L, seq, actorBehindLeader = true, leaderPos = 90, targetSquare = 100)
                checkTrue(endgameRoll != SnakesWildcardOutcome.SWAP_NEAREST_AHEAD, "SWAP forbidden when leaderPos >= 90")
                val fastEndRoll = SnakesDiceRng.rollWildcardOutcome(42L, seq, actorBehindLeader = true, leaderPos = 54, targetSquare = 64)
                checkTrue(fastEndRoll != SnakesWildcardOutcome.SWAP_NEAREST_AHEAD, "SWAP forbidden when leaderPos >= 54 on Fast-64")
                val repeat = SnakesDiceRng.rollWildcardOutcome(42L, seq, actorBehindLeader = true, leaderPos = 60, targetSquare = 100)
                checkEq(repeat, SnakesDiceRng.rollWildcardOutcome(42L, seq, actorBehindLeader = true, leaderPos = 60, targetSquare = 100), "Wildcard must be deterministic")
            }

            // 8. Pure endgame roll disables warmup & drought guard even when playerRollsSoFar=0 & nonSix=10
            val (endDice, _, usedWarmup) = LudoDiceRng.drawDynamicArenaRoll(
                bag = PlayerDiceBag(),
                activeOrFinishedCount = 1,
                unlockedNotFinishedCount = 1,
                playerRollsSoFar = 0,
                consecutiveNonSixTurns = 10,
                inEndgame = true,
                ruleset = ArenaRuleset.DYNAMIC_ARENA
            )
            checkTrue(endDice in 1..6, "Endgame roll valid")
            checkFalse(usedWarmup, "inEndgame=true must never trigger warmup or drought guard")
            checkNotNull(LudoDiceRng.OPENING_WARMUP_SHOE, "Warmup shoe exists")
            checkEq(12, LudoDiceRng.OPENING_WARMUP_SHOE.size, "Warmup shoe must have 12 dice")
            checkEq(3, LudoDiceRng.OPENING_WARMUP_SHOE.count { it == 6 }, "Warmup shoe must have 25% sixes (3/12)")
        }

        fun runEndgameRaceSuite(matches: Int = 10_000): EndgameReport {
            val random = SecureRandom()
            val activeSeats = listOf(0, 2)

            var randStartS0 = 0
            var randS0Wins = 0
            var randS2Wins = 0
            for (m in 0 until matches) {
                val startSeat = LudoDiceRng.pickRandomStartingSeat(activeSeats, random)
                if (startSeat == 0) randStartS0++
                val winner = playSingleEndgameRace(startSeat, random)
                if (winner == 0) randS0Wins++ else randS2Wins++
            }

            var fixedS0Wins = 0
            var fixedS2Wins = 0
            for (m in 0 until matches) {
                val winner = playSingleEndgameRace(0, random)
                if (winner == 0) fixedS0Wins++ else fixedS2Wins++
            }

            return EndgameReport(
                matches = matches,
                randomStartSeat0Pct = randStartS0 * 100.0 / matches,
                randomSeat0WinPct = randS0Wins * 100.0 / matches,
                randomSeat2WinPct = randS2Wins * 100.0 / matches,
                fixedFirstWinPct = fixedS0Wins * 100.0 / matches,
                fixedSecondWinPct = fixedS2Wins * 100.0 / matches
            )
        }

        private fun playSingleEndgameRace(startSeat: Int, random: SecureRandom): Int {
            val bags = mutableMapOf(0 to PlayerDiceBag(), 2 to PlayerDiceBag())
            var seat = startSeat
            var consecSixes = 0
            var guard = 0
            while (guard < 1_000) {
                guard++
                val forcedBlock = if (consecSixes >= 2) 6 else null
                val (dice, nextBag, usedGuard) = LudoDiceRng.drawDynamicArenaRoll(
                    bag = bags[seat]!!,
                    activeOrFinishedCount = 4,
                    unlockedNotFinishedCount = 1,
                    playerRollsSoFar = 40,
                    consecutiveNonSixTurns = 5,
                    inEndgame = true,
                    ruleset = ArenaRuleset.DYNAMIC_ARENA,
                    forcedBlockedFace = forcedBlock,
                    random = random
                )
                requireInvariant(!usedGuard, "Endgame race must never use warmup or drought guard")
                bags[seat] = nextBag
                // Exact finish from step 55 -> HOME_STEP 56 requires exact roll 1
                if (dice == 1) return seat
                if (dice == 6 && consecSixes < 2) {
                    consecSixes++
                } else {
                    consecSixes = 0
                    seat = if (seat == 0) 2 else 0
                }
            }
            throw AssertionError("Endgame race exceeded 1000 rolls")
        }
    }
}
