package com.example.ludo

import kotlin.math.pow
import kotlin.random.Random

/**
 * Potential-Based Reward Shaping (PBRS) + Exact Binomial Threat Probability evaluator
 * for offline/bot autopilot in :desktop-ludo. Exact parity with Android's LudoMathEngine.
 */
object LudoMathEngine {

    data class MoveEvaluation(
        val tokenIdx: Int,
        val fromStep: Int,
        val toStep: Int,
        val phiBefore: Double,
        val phiAfter: Double,
        val eventBonus: Double,
        val score: Double
    )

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

    fun evaluateMove(
        game: LudoGameState,
        seat: Int,
        tokenIdx: Int,
        dice: Int,
        shieldedSeats: Set<Int> = emptySet(),
        isSixPlayer: Boolean = false,
        excludedSeats: Set<Int> = emptySet(),
        rules: LudoRulesConfig = LudoRulesConfig.CLASSIC
    ): MoveEvaluation? {
        val controlSeat = LudoEngine.effectiveControllableSeat(game.tokens, seat, game.finishOrder, rules, isSixPlayer)
        val seatTokens = game.tokensForSeat(controlSeat)
        if (tokenIdx !in seatTokens.indices) return null
        val fromStep = seatTokens[tokenIdx]
        if (!LudoEngine.canTokenMove(fromStep, dice, isSixPlayer, rules.exitOnOneOrSix)) return null

        val homeStep = LudoEngine.homeStep(isSixPlayer)
        val homeLaneEnd = LudoEngine.homeLaneEndStep(isSixPlayer)
        val toStep = if (fromStep == LudoEngine.BASE_STEP) LudoEngine.START_STEP else fromStep + dice
        val phiBefore = computePotential(game.tokens, controlSeat, shieldedSeats, isSixPlayer, excludedSeats)

        val mutableTokens = game.tokens.mapValues { it.value.toMutableList() }.toMutableMap()
        val updatedSeatTokens = mutableTokens.getOrPut(controlSeat) {
            MutableList(seatTokens.size.coerceAtLeast(2)) { LudoEngine.BASE_STEP }
        }
        updatedSeatTokens[tokenIdx] = toStep

        val captureTarget = LudoEngine.findCapturableOpponent(
            tokens = mutableTokens.mapValues { it.value.toList() },
            movingSeat = controlSeat,
            targetStep = toStep,
            shieldedSeats = shieldedSeats,
            isSixPlayer = isSixPlayer,
            excludedSeats = excludedSeats,
            rules = rules
        )
        var capturedOppProgress = 0.0
        if (captureTarget != null) {
            val (oppSeat, oppTokenIdx) = captureTarget
            val oppStep = game.tokensForSeat(oppSeat).getOrElse(oppTokenIdx) { LudoEngine.START_STEP }
            capturedOppProgress = (oppStep + 1).coerceIn(1, homeStep + 1).toDouble()
            mutableTokens[oppSeat]?.set(oppTokenIdx, LudoEngine.BASE_STEP)
        }

        val afterTokens = mutableTokens.mapValues { it.value.toList() }
        val phiAfter = computePotential(afterTokens, controlSeat, shieldedSeats, isSixPlayer, excludedSeats)

        var eventBonus = 0.0
        if (toStep == homeStep) eventBonus += 55.0
        if (captureTarget != null) eventBonus += 28.0 + 0.50 * capturedOppProgress
        if (fromStep == LudoEngine.BASE_STEP) {
            val activeTokensOut = seatTokens.count { it in LudoEngine.START_STEP..homeLaneEnd }
            eventBonus += if (activeTokensOut < 2) 24.0 else 12.0
        }

        val score = (phiAfter - phiBefore) + eventBonus
        return MoveEvaluation(tokenIdx, fromStep, toStep, phiBefore, phiAfter, eventBonus, score)
    }

    fun chooseBestMove(
        game: LudoGameState,
        seat: Int,
        dice: Int,
        shieldedSeats: Set<Int> = emptySet(),
        tieBreakerJitter: Double = 0.5,
        random: Random = Random.Default,
        isSixPlayer: Boolean = false,
        excludedSeats: Set<Int> = emptySet(),
        rules: LudoRulesConfig = LudoRulesConfig.CLASSIC
    ): Int? {
        val valid = LudoEngine.getValidTokenIndices(game, seat, dice, isSixPlayer, rules, excludedSeats)
        if (valid.isEmpty()) return null
        if (valid.size == 1) return valid.first()

        var bestIdx: Int? = null
        var bestScore = Double.NEGATIVE_INFINITY
        for (idx in valid) {
            val eval = evaluateMove(game, seat, idx, dice, shieldedSeats, isSixPlayer, excludedSeats, rules) ?: continue
            val jitter = if (tieBreakerJitter > 0.0) random.nextDouble(-tieBreakerJitter, tieBreakerJitter) else 0.0
            val candidateScore = eval.score + jitter
            if (candidateScore > bestScore) {
                bestScore = candidateScore
                bestIdx = idx
            }
        }
        return bestIdx ?: valid.first()
    }
}
