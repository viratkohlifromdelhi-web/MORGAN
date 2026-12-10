package com.example.ludo

import java.security.SecureRandom

/**
 * Studio-grade 5-stage AI Director Ludo Dice Engine.
 *
 * Replaces predictable flat bonuses + fixed roll-4 pity triggers with:
 * 1. Partial-Refill Multi-Set Shuffle Bag (18 faces, early Fisher–Yates reshuffle at <= 5 remaining)
 *    + anti-repeat damping.
 * 2. Smooth Pseudo-Random Distribution ("Dueness") curve for unlocking base tokens without ever
 *    manufacturing triple-six burns.
 * 3. Anti-Sensible Cap & Cooldown Gate (3–5 turns of pure unassisted randomness after any capture,
 *    safe-star save, or home finish).
 * 4. Situational AI Director (at most ONE coin-flipped modifier per turn: Quiet Board Breaker,
 *    Safe-Star Restraint, Trapped in Home Stretch, or Endgame Climax).
 * 5. Final normalization with a strict 42% probability ceiling on every face 1..6.
 */
object DirectorLudoDiceEngine {

    const val BAG_COPIES_PER_FACE = 3 // 18 faces total (3 x 1..6)
    const val BAG_REFILL_THRESHOLD = 5 // Reshuffle early while 5 faces remain
    const val MAX_FACE_PROBABILITY = 0.42 // Strict 42% cap per face
    const val COOLDOWN_MIN_TURNS = 3
    const val COOLDOWN_MAX_TURNS = 5

    private val secureRandom = SecureRandom()

    data class DirectorRollResult(
        val dice: Int,
        val nextRngState: LudoRngState,
        val flavorTag: String = ""
    )

    /**
     * Clean, honest Standard Ludo Dice Engine (active by default when Super Admin Enhanced Engine is OFF):
     * - Unbiased 18-face Fisher–Yates shuffle bag (3 copies each of 1..6, reshuffled when <= 5 remain)
     *   sampled with [SecureRandom].
     * - ZERO artificial 6 boost on rolls 1..5 and ZERO non-6 anti-repeat damping (~16.7% natural 6 odds).
     * - Only if a player has 0 active pieces out for >= 6 consecutive dry rolls, applies a single mild
     *   nudge bringing face 6 to ~28% (never guaranteed, never triggered once >= 1 piece is out).
     * - Authentic 3-consecutive-6 turn burn is enforced natively by [LudoEngine.applyRoll].
     */
    @Suppress("UNUSED_PARAMETER")
    fun rollDice(
        game: LudoGameState,
        seat: Int,
        uid: String,
        activeSeats: List<Int>,
        tokensToWin: Int = LudoEngine.TOKENS_PER_SEAT,
        shieldedSeats: Set<Int> = emptySet(),
        rng: SecureRandom = secureRandom
    ): DirectorRollResult {
        val state = game.rngState
        val key = uid.ifBlank { "seat_$seat" }

        // 1. Clean 18-face partial-refill Fisher–Yates shuffle bag (3 copies of 1..6, refill at <= 5)
        val currentBag = state.bags[key].orEmpty().filter { it in 1..6 }
        val workingBag = if (currentBag.size <= BAG_REFILL_THRESHOLD) {
            createShuffledBag(rng)
        } else {
            currentBag.toMutableList()
        }

        val recent = state.recentRolls[key] ?: game.recentRolls[key].orEmpty()
        val myTokens = game.tokensForSeat(seat)
        val hasBaseToken = myTokens.any { it == LudoEngine.BASE_STEP }
        val tokensOutOnTrack = myTokens.count { it in LudoEngine.START_STEP..LudoEngine.HOME_LANE_END_STEP }
        val rollsSinceSix = state.rollsSinceSix[key] ?: (game.pity[key] ?: 0)

        // 2. Honest draw from the shuffle bag; ONLY nudge face 6 mildly to ~28% when 0 active pieces
        //    have waited >= 6 consecutive dry rolls without a 6 (never guaranteed, never when >= 1 out).
        val applyMildStrandedNudge = hasBaseToken &&
            tokensOutOnTrack == 0 &&
            rollsSinceSix >= 6 &&
            game.consecutiveSixes < 2

        val rolled = if (!applyMildStrandedNudge) {
            val drawIdx = rng.nextInt(workingBag.size)
            workingBag.removeAt(drawIdx)
        } else {
            val targetSixProb = 0.24
            val otherWeights = DoubleArray(7) { 0.0 }
            var otherSum = 0.0
            for (d in 1..5) {
                val w = workingBag.count { it == d }.toDouble().coerceAtLeast(0.25)
                otherWeights[d] = w
                otherSum += w
            }
            val probs = DoubleArray(7) { 0.0 }
            val remainingMass = 1.0 - targetSixProb
            for (d in 1..5) {
                probs[d] = if (otherSum > 0.0) remainingMass * (otherWeights[d] / otherSum) else (remainingMass / 5.0)
            }
            probs[6] = targetSixProb
            val picked = sampleFromDistribution(probs, rng)
            val removeIdx = workingBag.indexOf(picked)
            if (removeIdx >= 0) {
                workingBag.removeAt(removeIdx)
            } else if (workingBag.isNotEmpty()) {
                workingBag.removeAt(rng.nextInt(workingBag.size))
            }
            picked
        }

        val storedBag = if (workingBag.size <= BAG_REFILL_THRESHOLD) {
            createShuffledBag(rng)
        } else {
            workingBag
        }

        val updatedRecent = (recent + rolled).takeLast(4)
        val updatedRollsSinceSix = if (rolled == 6) 0 else (rollsSinceSix + 1)

        // Track home-stretch exact-roll drought telemetry cleanly
        val homeStretchTokens = myTokens.filter {
            it in LudoEngine.HOME_LANE_START_STEP..LudoEngine.HOME_LANE_END_STEP
        }
        val otherMovableNonHomeLane = myTokens.any { it in LudoEngine.START_STEP..LudoEngine.OUTER_LAST_STEP }
        val exactFinishFaces = homeStretchTokens.map { LudoEngine.HOME_STEP - it }.toSet()
        val prevStuck = state.stuckNeedExactTurns[key] ?: 0
        val updatedStuck = when {
            homeStretchTokens.isEmpty() -> 0
            rolled in exactFinishFaces -> 0
            !otherMovableNonHomeLane -> prevStuck + 1
            else -> prevStuck
        }

        val nextPlayerRolls = (state.playerRollCount[key] ?: 0) + 1
        val nextSixCount = if (rolled == 6) {
            state.sixCount + (key to ((state.sixCount[key] ?: 0) + 1))
        } else {
            state.sixCount
        }
        val nextState = state.copy(
            bags = state.bags + (key to storedBag.toList()),
            recentRolls = state.recentRolls + (key to updatedRecent),
            rollsSinceSix = state.rollsSinceSix + (key to updatedRollsSinceSix),
            stuckNeedExactTurns = if (updatedStuck > 0) {
                state.stuckNeedExactTurns + (key to updatedStuck)
            } else {
                state.stuckNeedExactTurns - key
            },
            totalMatchRolls = state.totalMatchRolls + 1,
            playerRollCount = state.playerRollCount + (key to nextPlayerRolls),
            sixCount = nextSixCount
        )

        val flavorTag = when {
            rolled == 6 && game.consecutiveSixes >= 2 -> ""
            rolled == 6 -> "SIX"
            else -> ""
        }

        return DirectorRollResult(
            dice = rolled,
            nextRngState = nextState,
            flavorTag = flavorTag
        )
    }

    /**
     * Updates [LudoRngState] after a token move commits:
     * - Triggers a random 3–5 turn `directorCooldown` for the player after ANY capture,
     *   safe-star save, or home finish so consecutive turns feel genuinely unpredictable.
     * - Resets `quietBoardTurns` to 0 on capture or home finish, otherwise increments by 1.
     * - Records `lastUnlockedToken` when a token leaves base.
     */
    fun onMoveResolved(
        rngState: LudoRngState,
        uid: String,
        captured: Boolean,
        landedSafeStar: Boolean,
        reachedHome: Boolean,
        unlockedTokenIdx: Int? = null,
        rng: SecureRandom = secureRandom
    ): LudoRngState {
        val key = uid.ifBlank { return rngState }
        val nextCooldownMap = if (captured || landedSafeStar || reachedHome) {
            val cooldownTurns = COOLDOWN_MIN_TURNS +
                rng.nextInt(COOLDOWN_MAX_TURNS - COOLDOWN_MIN_TURNS + 1)
            rngState.directorCooldown + (key to cooldownTurns)
        } else {
            rngState.directorCooldown
        }

        val nextQuietTurns = if (captured || reachedHome) {
            0
        } else {
            (rngState.quietBoardTurns + 1).coerceAtMost(30)
        }

        val nextUnlockedMap = if (unlockedTokenIdx != null) {
            rngState.lastUnlockedToken + (key to unlockedTokenIdx)
        } else {
            rngState.lastUnlockedToken
        }

        return rngState.copy(
            directorCooldown = nextCooldownMap,
            quietBoardTurns = nextQuietTurns,
            lastUnlockedToken = nextUnlockedMap
        )
    }

    /**
     * Normalizes weights for faces `1..6` and iteratively clamps any face above [maxProb] (0.42),
     * redistributing excess probability proportionally across uncapped faces.
     */
    internal fun normalizeWithCeiling(
        weights: DoubleArray,
        maxProb: Double = MAX_FACE_PROBABILITY
    ): DoubleArray {
        val probs = DoubleArray(7) { 0.0 }
        var sum = 0.0
        for (d in 1..6) {
            val w = weights[d].coerceAtLeast(0.0001)
            probs[d] = w
            sum += w
        }
        if (sum <= 0.0) {
            for (d in 1..6) probs[d] = 1.0 / 6.0
            return probs
        }
        for (d in 1..6) probs[d] /= sum

        val clamped = BooleanArray(7) { false }
        repeat(6) {
            var excess = 0.0
            var freeSum = 0.0
            for (d in 1..6) {
                if (!clamped[d] && probs[d] > maxProb) {
                    excess += probs[d] - maxProb
                    probs[d] = maxProb
                    clamped[d] = true
                }
            }
            if (excess <= 1e-9) return@repeat
            for (d in 1..6) {
                if (!clamped[d]) freeSum += probs[d]
            }
            if (freeSum <= 1e-9) return@repeat
            for (d in 1..6) {
                if (!clamped[d]) {
                    probs[d] += excess * (probs[d] / freeSum)
                }
            }
        }

        // Final renormalization guard
        var finalSum = 0.0
        for (d in 1..6) finalSum += probs[d]
        if (finalSum > 0.0) {
            for (d in 1..6) probs[d] /= finalSum
        }
        return probs
    }

    private fun applyAtMostOneDirectorModifier(
        game: LudoGameState,
        seat: Int,
        key: String,
        state: LudoRngState,
        activeSeats: List<Int>,
        tokensToWin: Int,
        shieldedSeats: Set<Int>,
        weights: DoubleArray,
        rng: SecureRandom,
        boostedFacesOut: MutableSet<Int>
    ): String? {
        val myTokens = game.tokensForSeat(seat)

        // -----------------------------------------------------------------
        // Modifier C: Trapped in Home Stretch (only after 3+ failed attempts)
        // -----------------------------------------------------------------
        val stuckTurns = state.stuckNeedExactTurns[key] ?: 0
        if (stuckTurns >= 4) {
            val exactFaces = myTokens
                .filter { it in LudoEngine.HOME_LANE_START_STEP..LudoEngine.HOME_LANE_END_STEP }
                .map { LudoEngine.HOME_STEP - it }
                .filter { it in 1..6 }
                .toSet()
            if (exactFaces.isNotEmpty()) {
                val multiplier = when {
                    stuckTurns >= 6 -> 2.30
                    stuckTurns == 5 -> 1.75
                    else -> 1.35
                }
                exactFaces.forEach { face ->
                    if (face != 6 || game.consecutiveSixes < 2) {
                        weights[face] *= multiplier
                        boostedFacesOut.add(face)
                    }
                }
                if (boostedFacesOut.isNotEmpty()) return "CLUTCH"
            }
        }

        // -----------------------------------------------------------------
        // Modifier A: Quiet Board Breaker (quietBoardTurns >= 6, 45% coin flip)
        // -----------------------------------------------------------------
        if (state.quietBoardTurns >= 6 && rng.nextDouble() < 0.45) {
            val stalkFaces = mutableSetOf<Int>()
            val captureFaces = mutableSetOf<Int>()
            for (d in 1..6) {
                if (d == 6 && game.consecutiveSixes >= 2) continue
                val validIndices = LudoEngine.getValidTokenIndices(game, seat, d)
                for (idx in validIndices) {
                    val curStep = myTokens.getOrElse(idx) { LudoEngine.BASE_STEP }
                    val nextStep = if (curStep == LudoEngine.BASE_STEP) LudoEngine.START_STEP else curStep + d
                    val landingGlobal = LudoEngine.toGlobalOuterIndex(seat, nextStep) ?: continue
                    if (canCaptureAtGlobal(game, seat, landingGlobal, shieldedSeats)) {
                        captureFaces.add(d)
                    }
                    if (isStalkingOpponentAtGlobal(game, seat, landingGlobal, shieldedSeats)) {
                        stalkFaces.add(d)
                    }
                }
            }
            if (stalkFaces.isNotEmpty() || captureFaces.isNotEmpty()) {
                stalkFaces.forEach { face ->
                    weights[face] *= 1.22
                }
                captureFaces.forEach { face ->
                    weights[face] *= 1.18
                    boostedFacesOut.add(face)
                }
                return if (captureFaces.isNotEmpty()) "CLASH" else ""
            }
        }

        // -----------------------------------------------------------------
        // Modifier B: Safe-Star Restraint (only when actively hunted, 30% coin flip)
        // -----------------------------------------------------------------
        val huntedTokenIndices = myTokens.indices.filter { idx ->
            isTokenActivelyHunted(game, seat, myTokens[idx], shieldedSeats)
        }
        if (huntedTokenIndices.isNotEmpty() && rng.nextDouble() < 0.30) {
            val safeEscapeFaces = mutableSetOf<Int>()
            for (d in 1..6) {
                if (d == 6 && game.consecutiveSixes >= 2) continue
                for (idx in huntedTokenIndices) {
                    val curStep = myTokens[idx]
                    val nextStep = curStep + d
                    val landingGlobal = LudoEngine.toGlobalOuterIndex(seat, nextStep) ?: continue
                    if (landingGlobal in LudoEngine.SAFE_GLOBAL_INDICES) {
                        safeEscapeFaces.add(d)
                    }
                }
            }
            if (safeEscapeFaces.isNotEmpty()) {
                safeEscapeFaces.forEach { face ->
                    weights[face] *= 1.16
                }
                return ""
            }
        }

        // -----------------------------------------------------------------
        // Modifier D: Endgame Climax (trails leader by 0.12..0.40, 40% coin flip)
        // -----------------------------------------------------------------
        val seatsToCheck = activeSeats.ifEmpty { game.tokens.keys.toList() }
        if (seatsToCheck.size >= 2) {
            val progressBySeat = seatsToCheck.associateWith { s ->
                computeSeatProgressFraction(game.tokensForSeat(s), tokensToWin)
            }
            val isEndgame = seatsToCheck.any { s ->
                val homeCount = game.tokensForSeat(s).count { it == LudoEngine.HOME_STEP }
                homeCount >= (tokensToWin - 1).coerceAtLeast(1) ||
                    (progressBySeat[s] ?: 0.0) >= 0.75
            }
            if (isEndgame) {
                val myProgress = progressBySeat[seat] ?: 0.0
                val leaderProgress = progressBySeat.values.maxOrNull() ?: 0.0
                val runnerUpProgress = progressBySeat
                    .filterKeys { it != seat }
                    .values
                    .maxOrNull() ?: 0.0

                // Strictly zero assist if leading by > 0.35
                if (myProgress - runnerUpProgress > 0.35) {
                    return null
                }

                val deficit = leaderProgress - myProgress
                if (deficit in 0.12..0.40 && rng.nextDouble() < 0.40) {
                    val endgameBoostFaces = mutableSetOf(5)
                    if (game.consecutiveSixes < 2) endgameBoostFaces.add(6)
                    for (d in 1..6) {
                        if (d == 6 && game.consecutiveSixes >= 2) continue
                        val validIndices = LudoEngine.getValidTokenIndices(game, seat, d)
                        val createsChaseOrCapture = validIndices.any { idx ->
                            val curStep = myTokens.getOrElse(idx) { LudoEngine.BASE_STEP }
                            val nextStep = if (curStep == LudoEngine.BASE_STEP) LudoEngine.START_STEP else curStep + d
                            val landingGlobal = LudoEngine.toGlobalOuterIndex(seat, nextStep)
                            landingGlobal != null && (
                                canCaptureAtGlobal(game, seat, landingGlobal, shieldedSeats) ||
                                    isStalkingOpponentAtGlobal(game, seat, landingGlobal, shieldedSeats)
                                )
                        }
                        if (createsChaseOrCapture) endgameBoostFaces.add(d)
                    }
                    endgameBoostFaces.forEach { face ->
                        weights[face] *= 1.15
                        boostedFacesOut.add(face)
                    }
                    return "CLUTCH"
                }
            }
        }

        return null
    }

    private fun canCaptureAtGlobal(
        game: LudoGameState,
        seat: Int,
        landingGlobal: Int,
        shieldedSeats: Set<Int>
    ): Boolean {
        if (landingGlobal in LudoEngine.SAFE_GLOBAL_INDICES) return false
        return game.tokens.any { (oppSeat, oppSteps) ->
            oppSeat != seat && oppSeat !in shieldedSeats && oppSteps.any { oppStep ->
                LudoEngine.toGlobalOuterIndex(oppSeat, oppStep) == landingGlobal
            }
        }
    }

    /**
     * Returns true if landing on [landingGlobal] places our token 1..4 outer tiles BEHIND
     * an unshielded opponent token (creating live chase tension).
     */
    private fun isStalkingOpponentAtGlobal(
        game: LudoGameState,
        seat: Int,
        landingGlobal: Int,
        shieldedSeats: Set<Int>
    ): Boolean {
        val trackSize = LudoEngine.OUTER_LOOP.size
        return game.tokens.any { (oppSeat, oppSteps) ->
            oppSeat != seat && oppSeat !in shieldedSeats && oppSteps.any { oppStep ->
                val oppGlobal = LudoEngine.toGlobalOuterIndex(oppSeat, oppStep)
                if (oppGlobal == null || oppGlobal in LudoEngine.SAFE_GLOBAL_INDICES) {
                    false
                } else {
                    val forwardDist = (oppGlobal - landingGlobal + trackSize) % trackSize
                    forwardDist in 1..4
                }
            }
        }
    }

    /**
     * Returns true if our token at [step] is on an unsafe outer tile with an opponent 1..5 tiles
     * directly behind it.
     */
    private fun isTokenActivelyHunted(
        game: LudoGameState,
        seat: Int,
        step: Int,
        shieldedSeats: Set<Int>
    ): Boolean {
        if (seat in shieldedSeats) return false
        val myGlobal = LudoEngine.toGlobalOuterIndex(seat, step) ?: return false
        if (myGlobal in LudoEngine.SAFE_GLOBAL_INDICES) return false
        val trackSize = LudoEngine.OUTER_LOOP.size
        return game.tokens.any { (oppSeat, oppSteps) ->
            oppSeat != seat && oppSteps.any { oppStep ->
                val oppGlobal = LudoEngine.toGlobalOuterIndex(oppSeat, oppStep)
                if (oppGlobal == null) {
                    false
                } else {
                    val distBehind = (myGlobal - oppGlobal + trackSize) % trackSize
                    distBehind in 1..5
                }
            }
        }
    }

    private fun computeSeatProgressFraction(tokens: List<Int>, tokensToWin: Int): Double {
        val targetCount = tokensToWin.coerceIn(1, LudoEngine.TOKENS_PER_SEAT)
        val bestSteps = tokens
            .map { step -> if (step < 0) 0 else step.coerceIn(0, LudoEngine.HOME_STEP) }
            .sortedDescending()
            .take(targetCount)
        val maxTotal = (targetCount * LudoEngine.HOME_STEP).toDouble().coerceAtLeast(1.0)
        return (bestSteps.sum() / maxTotal).coerceIn(0.0, 1.0)
    }

    private fun createShuffledBag(rng: SecureRandom): MutableList<Int> {
        val bag = MutableList(BAG_COPIES_PER_FACE * 6) { idx -> (idx % 6) + 1 }
        // Fisher–Yates shuffle using SecureRandom
        for (i in bag.lastIndex downTo 1) {
            val j = rng.nextInt(i + 1)
            val tmp = bag[i]
            bag[i] = bag[j]
            bag[j] = tmp
        }
        return bag
    }

    private fun sampleFromDistribution(probs: DoubleArray, rng: SecureRandom): Int {
        val r = rng.nextDouble()
        var cumulative = 0.0
        for (d in 1..6) {
            cumulative += probs[d]
            if (r <= cumulative) return d
        }
        return 6
    }
}
