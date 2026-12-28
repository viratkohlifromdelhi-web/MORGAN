package com.example.ludo

import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

/**
 * Player-count-aware Ludo pacing profile tuned explicitly for 2P, 3P, 4P, 5P, and 6P matches.
 *
 * Wait times grow sharply from 2P (roll every ~2 turns on a 52-tile loop) to 5P–6P (roll every
 * 5–6 turns on a 78-tile loop). Scaling drought pity, stall relief, quiet-board thresholds, and
 * gentle comeback bounds by active player count keeps 5P–6P lively without muting 2P tactics.
 */
data class LudoPacingProfile(
    val playerCount: Int,
    val isSixPlayerBoard: Boolean,
    val openingGraceRolls: Int,
    val baseUnlockDroughtStart: Int,
    val baseUnlockSoftCap: Int,
    val baseUnlockFloorProb: Double,
    val baseUnlockCapProb: Double,
    val multiPieceDroughtStart: Int,
    val multiPieceMaxProb: Double,
    val homeStretchStallStart: Int,
    val homeStretchStallCap: Int,
    val invalidTurnSoftCap: Int,
    val captureUtility: Double,
    val escapeUtility: Double,
    val homeFinishUtility: Double,
    val safeStarUtility: Double,
    val comebackProgressGap: Double,
    val comebackSixLiftMax: Double,
    val comebackMinTotalRolls: Int,
    val leaderSoftenGap: Double,
    val leaderSixGapThreshold: Int,
    val leaderSixDampen: Double,
    val quietBoardTurnsThreshold: Int,
    val temperature: Double,
    val probFloor: Double,
    val probCeiling: Double,
    val decisiveLeadSteps: Int
) {
    /**
     * Progressive soft target probability for rolling a 6 while stuck with 0 active tokens out.
     * Never reaches 1.0 (stays probabilistic and non-exploitable while capping extreme dry spells).
     */
    fun unlockSixTargetProbability(
        rollsWithoutSix: Int,
        activeTokensOut: Int,
        plotTwistExtra: Double = 0.0
    ): Double? {
        if (activeTokensOut > 0) return null
        if (rollsWithoutSix < baseUnlockDroughtStart) return null
        val span = (baseUnlockSoftCap - baseUnlockDroughtStart).coerceAtLeast(1).toDouble()
        val top = (baseUnlockCapProb + plotTwistExtra).coerceAtMost(0.80)
        return when {
            rollsWithoutSix <= baseUnlockSoftCap -> {
                val t = ((rollsWithoutSix - baseUnlockDroughtStart).toDouble() / span).coerceIn(0.0, 1.0)
                baseUnlockFloorProb + (top - baseUnlockFloorProb) * t.pow(1.2)
            }
            rollsWithoutSix == baseUnlockSoftCap + 1 -> min(0.86, top + 0.14)
            else -> min(0.92, top + 0.22)
        }
    }

    /**
     * Graduated soft target probability for the set of legal exact-advancing faces inside the
     * home lane after [homeStretchStallStart] consecutive unusable rolls.
     */
    fun homeStretchExactTargetProbability(
        stallTurns: Int,
        validFaceCount: Int,
        isDecisiveLead: Boolean
    ): Double? {
        if (validFaceCount <= 0 || validFaceCount >= 6) return null
        val effectiveStart = if (isDecisiveLead) (homeStretchStallStart - 1).coerceAtLeast(2) else homeStretchStallStart
        if (stallTurns < effectiveStart) return null
        val effectiveCap = if (isDecisiveLead) (homeStretchStallCap - 1).coerceAtLeast(effectiveStart + 1) else homeStretchStallCap
        val naturalProb = validFaceCount.toDouble() / 6.0
        val startProb = (naturalProb + 0.16).coerceIn(0.34, 0.72)
        val stepsPast = (stallTurns - effectiveStart).coerceAtLeast(0)
        val ramped = startProb + stepsPast * 0.16
        return when {
            stallTurns < effectiveCap -> min(0.76, ramped)
            stallTurns == effectiveCap -> min(0.86, maxOf(0.76, ramped))
            else -> min(0.92, maxOf(0.86, ramped))
        }
    }

    /**
     * Soft anti-softlock uplift for non-endgame consecutive invalid turns (e.g., stuck in yard or
     * blocked from advancing).
     */
    fun invalidTurnTargetProbability(
        consecutiveInvalidTurns: Int,
        isDecisiveLead: Boolean
    ): Double? {
        val threshold = if (isDecisiveLead) (invalidTurnSoftCap - 1).coerceAtLeast(3) else invalidTurnSoftCap
        if (consecutiveInvalidTurns < threshold) return null
        val stepsPast = consecutiveInvalidTurns - threshold
        return min(0.88, 0.56 + stepsPast * 0.14)
    }

    companion object {
        fun forPlayerCount(playerCount: Int, isSixPlayerBoard: Boolean = false): LudoPacingProfile {
            val n = playerCount.coerceIn(2, 6)
            val bigBoard = isSixPlayerBoard || n >= 5
            val decisiveSteps = if (bigBoard) 26 else 18
            return when (n) {
                2 -> LudoPacingProfile(
                    playerCount = 2,
                    isSixPlayerBoard = bigBoard,
                    openingGraceRolls = 2,
                    baseUnlockDroughtStart = 3,
                    baseUnlockSoftCap = 6,
                    baseUnlockFloorProb = 0.25,
                    baseUnlockCapProb = 0.64,
                    multiPieceDroughtStart = 5,
                    multiPieceMaxProb = 0.26,
                    homeStretchStallStart = 3,
                    homeStretchStallCap = 6,
                    invalidTurnSoftCap = 5,
                    captureUtility = 0.42,
                    escapeUtility = 0.34,
                    homeFinishUtility = 0.30,
                    safeStarUtility = 0.14,
                    comebackProgressGap = 0.20,
                    comebackSixLiftMax = 0.24,
                    comebackMinTotalRolls = 14,
                    leaderSoftenGap = 0.26,
                    leaderSixGapThreshold = 4,
                    leaderSixDampen = -0.22,
                    quietBoardTurnsThreshold = 6,
                    temperature = 2.30,
                    probFloor = 0.10,
                    probCeiling = 0.28,
                    decisiveLeadSteps = decisiveSteps
                )
                3 -> LudoPacingProfile(
                    playerCount = 3,
                    isSixPlayerBoard = bigBoard,
                    openingGraceRolls = 2,
                    baseUnlockDroughtStart = 3,
                    baseUnlockSoftCap = 5,
                    baseUnlockFloorProb = 0.26,
                    baseUnlockCapProb = 0.66,
                    multiPieceDroughtStart = 4,
                    multiPieceMaxProb = 0.28,
                    homeStretchStallStart = 3,
                    homeStretchStallCap = 6,
                    invalidTurnSoftCap = 5,
                    captureUtility = 0.32,
                    escapeUtility = 0.30,
                    homeFinishUtility = 0.32,
                    safeStarUtility = 0.12,
                    comebackProgressGap = 0.22,
                    comebackSixLiftMax = 0.26,
                    comebackMinTotalRolls = 16,
                    leaderSoftenGap = 0.26,
                    leaderSixGapThreshold = 3,
                    leaderSixDampen = -0.20,
                    quietBoardTurnsThreshold = 6,
                    temperature = 2.20,
                    probFloor = 0.10,
                    probCeiling = 0.29,
                    decisiveLeadSteps = decisiveSteps
                )
                4 -> LudoPacingProfile(
                    playerCount = 4,
                    isSixPlayerBoard = bigBoard,
                    openingGraceRolls = 2,
                    baseUnlockDroughtStart = 2,
                    baseUnlockSoftCap = 5,
                    baseUnlockFloorProb = 0.27,
                    baseUnlockCapProb = 0.68,
                    multiPieceDroughtStart = 4,
                    multiPieceMaxProb = 0.30,
                    homeStretchStallStart = 2,
                    homeStretchStallCap = 5,
                    invalidTurnSoftCap = 4,
                    captureUtility = 0.24,
                    escapeUtility = 0.28,
                    homeFinishUtility = 0.36,
                    safeStarUtility = 0.12,
                    comebackProgressGap = 0.22,
                    comebackSixLiftMax = 0.28,
                    comebackMinTotalRolls = 18,
                    leaderSoftenGap = 0.24,
                    leaderSixGapThreshold = 3,
                    leaderSixDampen = -0.20,
                    quietBoardTurnsThreshold = 8,
                    temperature = 2.10,
                    probFloor = 0.10,
                    probCeiling = 0.30,
                    decisiveLeadSteps = decisiveSteps
                )
                5 -> LudoPacingProfile(
                    playerCount = 5,
                    isSixPlayerBoard = true,
                    openingGraceRolls = 2,
                    baseUnlockDroughtStart = 2,
                    baseUnlockSoftCap = 4,
                    baseUnlockFloorProb = 0.28,
                    baseUnlockCapProb = 0.72,
                    multiPieceDroughtStart = 3,
                    multiPieceMaxProb = 0.33,
                    homeStretchStallStart = 2,
                    homeStretchStallCap = 5,
                    invalidTurnSoftCap = 4,
                    captureUtility = 0.20,
                    escapeUtility = 0.26,
                    homeFinishUtility = 0.40,
                    safeStarUtility = 0.10,
                    comebackProgressGap = 0.20,
                    comebackSixLiftMax = 0.32,
                    comebackMinTotalRolls = 18,
                    leaderSoftenGap = 0.22,
                    leaderSixGapThreshold = 3,
                    leaderSixDampen = -0.22,
                    quietBoardTurnsThreshold = 5,
                    temperature = 2.00,
                    probFloor = 0.09,
                    probCeiling = 0.32,
                    decisiveLeadSteps = decisiveSteps
                )
                else -> LudoPacingProfile(
                    playerCount = 6,
                    isSixPlayerBoard = true,
                    openingGraceRolls = 2,
                    baseUnlockDroughtStart = 2,
                    baseUnlockSoftCap = 4,
                    baseUnlockFloorProb = 0.28,
                    baseUnlockCapProb = 0.72,
                    multiPieceDroughtStart = 3,
                    multiPieceMaxProb = 0.35,
                    homeStretchStallStart = 2,
                    homeStretchStallCap = 5,
                    invalidTurnSoftCap = 4,
                    captureUtility = 0.18,
                    escapeUtility = 0.24,
                    homeFinishUtility = 0.44,
                    safeStarUtility = 0.10,
                    comebackProgressGap = 0.18,
                    comebackSixLiftMax = 0.34,
                    comebackMinTotalRolls = 20,
                    leaderSoftenGap = 0.22,
                    leaderSixGapThreshold = 3,
                    leaderSixDampen = -0.24,
                    quietBoardTurnsThreshold = 6,
                    temperature = 1.95,
                    probFloor = 0.09,
                    probCeiling = 0.33,
                    decisiveLeadSteps = decisiveSteps
                )
            }
        }
    }
}

/**
 * Mathematically balanced Ludo dice & tactical move evaluator:
 *
 * 1. Player-Count-Aware Softmax Dice (`computeDiceLogits`, `rollSoftmaxDice`):
 *    - Pure opening grace rolls (first 2 rolls per player).
 *    - Soft progressive unlock pity scaled by 2P–6P turn-cycle wait time (never forced 100%).
 *    - Gentle anti-repeat dampener on low faces (`1` / `2`) and recent-window repeats.
 *    - Bounded micro-tension nudges for capture opportunities, safe-zone escapes, and exact Home.
 *    - Anti-triple-6 enforcement (`consecutiveSixes >= 2` blocks face `6`).
 *
 * 2. Potential-Based Reward Shaping (PBRS) + Exact Binomial Threat Probability (`evaluateMove`, `chooseBestMove`):
 *    - Exact capture risk at non-safe outer tile x: `pCut(x) = 1 - (5/6)^nBehind`.
 *    - State potential: `Phi(s) = sum(1.2 * progress + safeBonus + homeStretchBonus - 0.55 * progress * pCut)`.
 *    - Net move score: `Score(m) = (Phi(s') - Phi(s)) + eventBonus(m)`.
 */
object LudoMathEngine {

    const val RECENT_ROLL_WINDOW = 6
    private const val STREAK_DAMPENER_BETA = 0.10
    private const val MAX_TENSION_LOGIT = 0.18
    private const val ONE_TOKEN_PITY_CAP = 0.90

    data class MoveEvaluation(
        val tokenIdx: Int,
        val fromStep: Int,
        val toStep: Int,
        val phiBefore: Double,
        val phiAfter: Double,
        val eventBonus: Double,
        val score: Double
    )

    fun nextPityCount(previousRollsWithoutSix: Int, rolledDice: Int): Int =
        if (rolledDice == 6) 0 else (previousRollsWithoutSix.coerceAtLeast(0) + 1).coerceAtMost(99)

    fun nextRecentRolls(previousRolls: List<Int>, rolledDice: Int): List<Int> {
        val validPrev = previousRolls.filter { it in 1..6 }
        return if (rolledDice in 1..6) {
            (validPrev + rolledDice).takeLast(RECENT_ROLL_WINDOW)
        } else {
            validPrev.takeLast(RECENT_ROLL_WINDOW)
        }
    }

    /**
     * Computes Softmax probability distribution over faces 1..6 (index 0..5) with temperature tau = 1.0.
     * Strictly zeros face 6 when `game.consecutiveSixes >= 2`.
     */
    fun computeDiceProbabilities(
        game: LudoGameState,
        seat: Int,
        rollsWithoutSix: Int,
        recentRolls: List<Int>,
        shieldedSeats: Set<Int> = emptySet(),
        isSixPlayer: Boolean = false,
        excludedSeats: Set<Int> = emptySet()
    ): DoubleArray {
        val logits = computeDiceLogits(
            game = game,
            seat = seat,
            rollsWithoutSix = rollsWithoutSix,
            recentRolls = recentRolls,
            shieldedSeats = shieldedSeats,
            isSixPlayer = isSixPlayer,
            excludedSeats = excludedSeats
        )
        val blockSix = game.consecutiveSixes >= 2
        val maxLogit = (0 until 6)
            .filter { !(blockSix && it == 5) }
            .maxOfOrNull { logits[it] } ?: 0.0
        val exps = DoubleArray(6)
        var sumExp = 0.0
        for (i in 0 until 6) {
            if (blockSix && i == 5) {
                exps[i] = 0.0
                continue
            }
            val e = exp(logits[i] - maxLogit)
            exps[i] = e
            sumExp += e
        }
        val probs = DoubleArray(6)
        val denom = if (sumExp > 0.0) sumExp else 1.0
        for (i in 0 until 6) {
            probs[i] = exps[i] / denom
        }
        return probs
    }

    fun computeDiceLogits(
        game: LudoGameState,
        seat: Int,
        rollsWithoutSix: Int,
        recentRolls: List<Int>,
        shieldedSeats: Set<Int> = emptySet(),
        isSixPlayer: Boolean = false,
        excludedSeats: Set<Int> = emptySet()
    ): DoubleArray {
        val z = DoubleArray(6) { 0.0 }
        val activeCount = (game.tokens.keys - excludedSeats).size.coerceIn(2, 6)
        val profile = LudoPacingProfile.forPlayerCount(activeCount, isSixPlayerBoard = isSixPlayer)
        val window = recentRolls.filter { it in 1..6 }.takeLast(RECENT_ROLL_WINDOW)

        // Keep opening rolls pure and natural across all player counts.
        val seatTokens = game.tokensForSeat(seat)
        val allInBase = seatTokens.all { it == LudoEngine.BASE_STEP }
        if (window.size < profile.openingGraceRolls && allInBase && rollsWithoutSix < profile.baseUnlockDroughtStart) {
            return z
        }

        val homeLaneEnd = LudoEngine.homeLaneEndStep(isSixPlayer)
        val homeStep = LudoEngine.homeStep(isSixPlayer)
        val outerLast = LudoEngine.outerLastStep(isSixPlayer)
        val laneStart = LudoEngine.homeLaneStartStep(isSixPlayer)
        val starIndices = LudoEngine.starGlobalIndices(isSixPlayer)

        // 1. Gentle streak dampener (prevents repetitive low-face doldrums without hurting 6-excitement)
        for (face in 1..6) {
            val count = window.count { it == face }
            if (count >= 2 && face <= 5) {
                z[face - 1] -= STREAK_DAMPENER_BETA * (count - 1).toDouble()
            }
        }
        val lastRoll = window.lastOrNull()
        if (lastRoll == 1 || lastRoll == 2) {
            z[lastRoll - 1] -= 0.08
        }

        // 2. Player-count-scaled soft unlock pity (never boosts 6 when consecutiveSixes >= 2)
        val activeTokensOut = seatTokens.count { it in LudoEngine.START_STEP..homeLaneEnd }
        val hasBaseToken = seatTokens.any { it == LudoEngine.BASE_STEP }
        if (game.consecutiveSixes < 2 && hasBaseToken) {
            if (activeTokensOut == 0) {
                val targetSix = profile.unlockSixTargetProbability(rollsWithoutSix, 0)
                if (targetSix != null) {
                    val avgOther = (0..4).sumOf { exp(z[it]) } / 5.0
                    val odds = (targetSix / (1.0 - targetSix)).coerceIn(0.2, 12.0)
                    z[5] = kotlin.math.ln(odds * 5.0 * avgOther).coerceIn(z[5], 3.2)
                }
            } else if (activeTokensOut in 1..2 && rollsWithoutSix >= profile.multiPieceDroughtStart) {
                val delta = (rollsWithoutSix - profile.multiPieceDroughtStart + 1).toDouble()
                z[5] += min(ONE_TOKEN_PITY_CAP, 0.16 * delta * delta)
            }
        }

        // 3. Bounded micro-tension nudges (capture, safe escape, exact Home)
        for (dice in 1..6) {
            if (game.consecutiveSixes >= 2 && dice == 6) continue
            var tension = 0.0
            for (step in seatTokens) {
                if (!LudoEngine.canTokenMove(step, dice, isSixPlayer)) continue
                val toStep = if (step == LudoEngine.BASE_STEP) LudoEngine.START_STEP else step + dice
                if (toStep == homeStep) {
                    tension = maxOf(tension, MAX_TENSION_LOGIT)
                    continue
                }
                val captures = LudoEngine.findCapturableOpponent(
                    tokens = game.tokens,
                    movingSeat = seat,
                    targetStep = toStep,
                    shieldedSeats = shieldedSeats,
                    isSixPlayer = isSixPlayer,
                    excludedSeats = excludedSeats
                ) != null
                if (captures) {
                    tension = maxOf(tension, MAX_TENSION_LOGIT)
                    continue
                }
                val inDangerNow = step in LudoEngine.START_STEP..outerLast &&
                    LudoEngine.isTokenInDanger(game.tokens, seat, step, isSixPlayer, excludedSeats)
                val targetGlobal = LudoEngine.toGlobalOuterIndex(seat, toStep, isSixPlayer)
                val targetSafe = toStep >= laneStart || (targetGlobal != null && targetGlobal in starIndices)
                if (inDangerNow && targetSafe) {
                    tension = maxOf(tension, MAX_TENSION_LOGIT * 0.85)
                }
            }
            z[dice - 1] += tension
        }

        return z
    }

    /**
     * Samples a die face in `1..6` using [computeDiceProbabilities] and [random], strictly
     * blocking face `6` when `game.consecutiveSixes >= 2`.
     */
    fun rollSoftmaxDice(
        game: LudoGameState,
        seat: Int,
        rollsWithoutSix: Int,
        recentRolls: List<Int>,
        shieldedSeats: Set<Int> = emptySet(),
        random: Random = Random.Default,
        isSixPlayer: Boolean = false,
        excludedSeats: Set<Int> = emptySet()
    ): Int {
        val probs = computeDiceProbabilities(
            game = game,
            seat = seat,
            rollsWithoutSix = rollsWithoutSix,
            recentRolls = recentRolls,
            shieldedSeats = shieldedSeats,
            isSixPlayer = isSixPlayer,
            excludedSeats = excludedSeats
        )
        val blockSix = game.consecutiveSixes >= 2
        val maxFace = if (blockSix) 5 else 6
        val draw = random.nextDouble()
        var acc = 0.0
        for (face in 1..maxFace) {
            acc += probs[face - 1]
            if (draw <= acc) return face
        }
        return maxFace
    }

    /**
     * Exact binomial probability that an opponent captures a token sitting at `step` for `seat`
     * on the next turn cycle: `pCut(x) = 1 - (5/6)^nBehind`.
     * Returns 0.0 for shielded seats, base tokens, Safe Stars, start tiles, colored home stretches,
     * Home, or protected same-color stacks (2+ tokens on the same square).
     */
    fun captureProbability(
        tokens: Map<Int, List<Int>>,
        seat: Int,
        step: Int,
        shieldedSeats: Set<Int> = emptySet(),
        isSixPlayer: Boolean = false,
        excludedSeats: Set<Int> = emptySet()
    ): Double {
        if (seat in shieldedSeats) return 0.0
        val outerLast = LudoEngine.outerLastStep(isSixPlayer)
        if (step !in LudoEngine.START_STEP..outerLast) return 0.0
        val myGlobal = LudoEngine.toGlobalOuterIndex(seat, step, isSixPlayer) ?: return 0.0
        if (LudoEngine.isSafeGlobalTile(myGlobal, isSixPlayer)) return 0.0

        // Protected same-color stack (2+ tokens of `seat` on the same outer square cannot be cut)
        val myTokens = tokens[seat].orEmpty()
        val sameTileCount = myTokens.count { s -> LudoEngine.toGlobalOuterIndex(seat, s, isSixPlayer) == myGlobal }
        if (sameTileCount >= 2) return 0.0

        val loopSize = LudoEngine.outerLoopSize(isSixPlayer)
        var nBehind = 0
        for ((oppSeat, oppTokens) in tokens) {
            if (oppSeat == seat || oppSeat in excludedSeats) continue
            for (oppStep in oppTokens) {
                if (oppStep !in LudoEngine.START_STEP..outerLast) continue
                val oppGlobal = LudoEngine.toGlobalOuterIndex(oppSeat, oppStep, isSixPlayer) ?: continue
                val distanceBehind = (myGlobal - oppGlobal + loopSize) % loopSize
                if (distanceBehind in 1..6 && oppStep + distanceBehind <= outerLast) {
                    nBehind++
                }
            }
        }
        return if (nBehind <= 0) 0.0 else 1.0 - (5.0 / 6.0).pow(nBehind)
    }

    /**
     * Potential-Based Reward Shaping (PBRS) board potential `Phi(state)` summed across `seat`'s 4 tokens:
     * `Phi = sum(1.2 * progress + (if (isSafe) 8.0 else 0.0) + (if (inHomeStretch) 14.0 else 0.0) - 0.55 * progress * pCut(pos))`
     */
    fun computePotential(
        tokens: Map<Int, List<Int>>,
        seat: Int,
        shieldedSeats: Set<Int> = emptySet(),
        isSixPlayer: Boolean = false,
        excludedSeats: Set<Int> = emptySet()
    ): Double {
        val seatTokens = tokens[seat] ?: return 0.0
        val homeStep = LudoEngine.homeStep(isSixPlayer)
        val homeLaneStart = LudoEngine.homeLaneStartStep(isSixPlayer)
        var phi = 0.0
        for (step in seatTokens) {
            if (step == LudoEngine.BASE_STEP) continue
            val progress = (step + 1).coerceIn(1, homeStep + 1).toDouble()
            val inHomeStretch = step >= homeLaneStart
            val globalIdx = LudoEngine.toGlobalOuterIndex(seat, step, isSixPlayer)
            val isSafe = inHomeStretch || (globalIdx != null && LudoEngine.isSafeGlobalTile(globalIdx, isSixPlayer))
            val pCut = captureProbability(tokens, seat, step, shieldedSeats, isSixPlayer, excludedSeats)

            phi += 1.2 * progress
            if (isSafe) phi += 8.0
            if (inHomeStretch) phi += 14.0
            phi -= 0.55 * progress * pCut
        }
        return phi
    }

    /**
     * Evaluates a single candidate token move `m` using PBRS delta potential + event bonus:
     * `Score(m) = (Phi(after) - Phi(before)) + eventBonus(m)`
     */
    fun evaluateMove(
        game: LudoGameState,
        seat: Int,
        tokenIdx: Int,
        dice: Int,
        shieldedSeats: Set<Int> = emptySet(),
        isSixPlayer: Boolean = false,
        excludedSeats: Set<Int> = emptySet()
    ): MoveEvaluation? {
        val seatTokens = game.tokensForSeat(seat)
        if (tokenIdx !in seatTokens.indices) return null
        val fromStep = seatTokens[tokenIdx]
        if (!LudoEngine.canTokenMove(fromStep, dice, isSixPlayer)) return null

        val homeStep = LudoEngine.homeStep(isSixPlayer)
        val homeLaneEnd = LudoEngine.homeLaneEndStep(isSixPlayer)
        val toStep = if (fromStep == LudoEngine.BASE_STEP) LudoEngine.START_STEP else fromStep + dice
        val phiBefore = computePotential(game.tokens, seat, shieldedSeats, isSixPlayer, excludedSeats)

        val mutableTokens = game.tokens.mapValues { it.value.toMutableList() }.toMutableMap()
        val updatedSeatTokens = mutableTokens.getOrPut(seat) { MutableList(LudoEngine.TOKENS_PER_SEAT) { LudoEngine.BASE_STEP } }
        updatedSeatTokens[tokenIdx] = toStep

        val captureTarget = LudoEngine.findCapturableOpponent(
            tokens = mutableTokens.mapValues { it.value.toList() },
            movingSeat = seat,
            targetStep = toStep,
            shieldedSeats = shieldedSeats,
            isSixPlayer = isSixPlayer,
            excludedSeats = excludedSeats
        )
        var capturedOppProgress = 0.0
        if (captureTarget != null) {
            val (oppSeat, oppTokenIdx) = captureTarget
            val oppStep = game.tokensForSeat(oppSeat).getOrElse(oppTokenIdx) { LudoEngine.START_STEP }
            capturedOppProgress = (oppStep + 1).coerceIn(1, homeStep + 1).toDouble()
            mutableTokens[oppSeat]?.set(oppTokenIdx, LudoEngine.BASE_STEP)
        }

        val afterTokens = mutableTokens.mapValues { it.value.toList() }
        val phiAfter = computePotential(afterTokens, seat, shieldedSeats, isSixPlayer, excludedSeats)

        var eventBonus = 0.0
        if (toStep == homeStep) {
            eventBonus += 55.0
        }
        if (captureTarget != null) {
            eventBonus += 28.0 + 0.50 * capturedOppProgress
        }
        if (fromStep == LudoEngine.BASE_STEP) {
            val activeTokensOut = seatTokens.count { it in LudoEngine.START_STEP..homeLaneEnd }
            eventBonus += if (activeTokensOut < 2) 24.0 else 12.0
        }

        val score = (phiAfter - phiBefore) + eventBonus
        return MoveEvaluation(
            tokenIdx = tokenIdx,
            fromStep = fromStep,
            toStep = toStep,
            phiBefore = phiBefore,
            phiAfter = phiAfter,
            eventBonus = eventBonus,
            score = score
        )
    }

    /**
     * Ranks all legal moves for `(seat, dice)` using PBRS + exact binomial threat probability
     * and returns the highest-scoring token index (with tiny ±0.5 random tie-breaker).
     */
    fun chooseBestMove(
        game: LudoGameState,
        seat: Int,
        dice: Int,
        shieldedSeats: Set<Int> = emptySet(),
        tieBreakerJitter: Double = 0.5,
        random: Random = Random.Default,
        isSixPlayer: Boolean = false,
        excludedSeats: Set<Int> = emptySet()
    ): Int? {
        val valid = LudoEngine.getValidTokenIndices(game, seat, dice, isSixPlayer)
        if (valid.isEmpty()) return null
        if (valid.size == 1) return valid.first()

        var bestIdx: Int? = null
        var bestScore = Double.NEGATIVE_INFINITY
        for (idx in valid) {
            val eval = evaluateMove(game, seat, idx, dice, shieldedSeats, isSixPlayer, excludedSeats) ?: continue
            val jitter = if (tieBreakerJitter > 0.0) {
                random.nextDouble(-tieBreakerJitter, tieBreakerJitter)
            } else {
                0.0
            }
            val candidateScore = eval.score + jitter
            if (candidateScore > bestScore) {
                bestScore = candidateScore
                bestIdx = idx
            }
        }
        return bestIdx ?: valid.first()
    }
}
