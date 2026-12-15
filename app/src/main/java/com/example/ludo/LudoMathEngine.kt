package com.example.ludo

import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

/**
 * Mathematically balanced Ludo dice & tactical move evaluator:
 *
 * 1. Variance-Damped Softmax Dice (`rollSoftmaxDice`, temperature tau = 1.0):
 *    - Recent streak dampener: `-0.25 * count(d in last 6 rolls)` per player (`game/recentRolls/{uid}`).
 *    - Bounded quadratic hazard pity for rolling a 6 (`game/pity/{uid}`):
 *      - 0 tokens out & k >= 2: `+0.35 * (k - 1)^2` on z[6]; forces 6 at k >= 4 (if consecutiveSixes < 2).
 *      - 1 token out & k >= 3: `+min(1.1, 0.18 * (k - 2)^2)` on z[6] (~38% peak, never forced).
 *      - Never boosts 6 when consecutiveSixes >= 2.
 *    - Micro-tension cap: action nudges (capture, finish, safe star) strictly capped at `<= 0.12`
 *      logit per face (~2% max probability shift) so outcomes feel organic, never rigged.
 *
 * 2. Potential-Based Reward Shaping (PBRS) + Exact Binomial Threat Probability (`evaluateMove`, `chooseBestMove`):
 *    - Exact capture risk at non-safe outer tile x: `pCut(x) = 1 - (5/6)^nBehind`.
 *    - State potential: `Phi(s) = sum(1.2 * progress + safeBonus + homeStretchBonus - 0.55 * progress * pCut)`.
 *    - Net move score: `Score(m) = (Phi(s') - Phi(s)) + eventBonus(m)`.
 */
object LudoMathEngine {

    const val RECENT_ROLL_WINDOW = 6
    private const val STREAK_DAMPENER_BETA = 0.25
    private const val MAX_TENSION_LOGIT = 0.12
    private const val ONE_TOKEN_PITY_CAP = 1.1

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
        val maxLogit = logits.maxOrNull() ?: 0.0
        val exps = DoubleArray(6)
        var sumExp = 0.0
        for (i in 0 until 6) {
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
        val window = recentRolls.filter { it in 1..6 }.takeLast(RECENT_ROLL_WINDOW)
        val homeLaneEnd = LudoEngine.homeLaneEndStep(isSixPlayer)
        val homeStep = LudoEngine.homeStep(isSixPlayer)
        val starIndices = LudoEngine.starGlobalIndices(isSixPlayer)

        // 1. Recent streak dampener: -0.25 * count(d in last 6 rolls)
        for (face in 1..6) {
            val count = window.count { it == face }
            if (count > 0) {
                z[face - 1] -= STREAK_DAMPENER_BETA * count
            }
        }

        // 2. Bounded quadratic hazard pity for rolling a 6 (never boosts if consecutiveSixes >= 2)
        val seatTokens = game.tokensForSeat(seat)
        val activeTokensOut = seatTokens.count { it in LudoEngine.START_STEP..homeLaneEnd }
        val hasBaseToken = seatTokens.any { it == LudoEngine.BASE_STEP }
        val k = rollsWithoutSix.coerceAtLeast(0)

        if (game.consecutiveSixes < 2 && hasBaseToken) {
            when {
                activeTokensOut == 0 && k >= 2 -> {
                    val delta = (k - 1).toDouble()
                    z[5] += 0.35 * delta * delta
                }
                activeTokensOut == 1 && k >= 3 -> {
                    val delta = (k - 2).toDouble()
                    z[5] += min(ONE_TOKEN_PITY_CAP, 0.18 * delta * delta)
                }
            }
        }

        // 3. Micro-tension nudge strictly capped at <= 0.12 logit per face (~2% max shift)
        for (d in 1..6) {
            if (d == 6 && game.consecutiveSixes >= 2) continue
            var tension = 0.0
            for (step in seatTokens) {
                if (step !in LudoEngine.START_STEP..homeLaneEnd) continue
                if (!LudoEngine.canTokenMove(step, d, isSixPlayer)) continue
                val targetStep = step + d
                if (LudoEngine.findCapturableOpponent(game.tokens, seat, targetStep, shieldedSeats, isSixPlayer, excludedSeats) != null) {
                    tension = maxOf(tension, 0.12)
                }
                if (targetStep == homeStep) {
                    tension = maxOf(tension, 0.10)
                }
                val targetGlobal = LudoEngine.toGlobalOuterIndex(seat, targetStep, isSixPlayer)
                if (targetGlobal != null && targetGlobal in starIndices) {
                    tension = maxOf(tension, 0.06)
                }
            }
            z[d - 1] += min(MAX_TENSION_LOGIT, tension)
        }

        return z
    }

    /**
     * Samples a face 1..6 from the variance-damped Softmax distribution.
     * Forces a 6 ONLY when the player has 0 tokens out of base, has base tokens remaining,
     * `rollsWithoutSix >= 4`, and `consecutiveSixes < 2`.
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
        val homeLaneEnd = LudoEngine.homeLaneEndStep(isSixPlayer)
        val seatTokens = game.tokensForSeat(seat)
        val activeTokensOut = seatTokens.count { it in LudoEngine.START_STEP..homeLaneEnd }
        val hasBaseToken = seatTokens.any { it == LudoEngine.BASE_STEP }
        val k = rollsWithoutSix.coerceAtLeast(0)

        if (activeTokensOut == 0 && hasBaseToken && k >= 4 && game.consecutiveSixes < 2) {
            return 6
        }

        val probs = computeDiceProbabilities(
            game = game,
            seat = seat,
            rollsWithoutSix = k,
            recentRolls = recentRolls,
            shieldedSeats = shieldedSeats,
            isSixPlayer = isSixPlayer,
            excludedSeats = excludedSeats
        )
        val u = random.nextDouble()
        var cumulative = 0.0
        for (i in 0 until 6) {
            cumulative += probs[i]
            if (u <= cumulative) return i + 1
        }
        return 6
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
            eventBonus += 16.0 + 0.45 * capturedOppProgress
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
