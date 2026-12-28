package com.example.ludo

import androidx.compose.runtime.Immutable
import java.security.SecureRandom
import kotlin.math.max

/**
 * Shared post-engine fairness guardrail layer with per-mode [GuardrailProfile] support
 * while leaving Super Admin one-shot manual test overrides untouched.
 *
 * Enforces three redesigned organic Ludo rules under [GuardrailProfile.FULL_ORGANIC]:
 * - Rule 1 (Loose Outlier-Only Six Net): Only activates after 20+ match rolls and ONLY when a
 *   player leads or trails by >= 4 sixes (0.72x soften when +4 ahead, 1.30x <= 0.28 warm when -4
 *   behind), allowing natural 1–3 six swings and asymmetric momentum.
 * - Rule 2 (Multi-Piece Tactical Deployment Curve): Pure natural dice on player rolls 1–2, then
 *   organic warmth during dry spells when 0, 1, or 2 pieces are active so matches develop rich
 *   multi-piece tactics instead of boring 1-piece stretches.
 * - Rule 3 (Graduated Home-Stretch Resolution): Replaces harsh 51..55 lockouts with 2 natural
 *   suspense turns followed by a graduated ramp (capped at 5 attempts when decisively ahead and
 *   6 attempts universally), plus non-endgame 4–5 turn invalid-move capping.
 */
object LudoUniversalFairnessGuard {
    enum class GuardrailProfile {
        /** Standard & Plot-Twist: Outlier-only six net + Multi-piece deployment + Graduated endgame + Invalid cap */
        FULL_ORGANIC,
        /** Fair Dice Deck: Anti-softlock caps only (player-count-scaled invalid cap + home-stretch stall cap) */
        ANTI_SOFTLOCK_ONLY,
        /** Pure Xoshiro256++: Zero artificial nudges; enforce triple-6 block & sync stats/counters only */
        NONE
    }

    private const val TRAILING_BIG_MIN_ROLLS = 15
    private const val TRAILING_BIG_GAP_RATIO = 0.28f

    private val secureRandom = SecureRandom()

    fun applyGuardrails(
        baseResult: DirectorLudoDiceEngine.DirectorRollResult,
        preRollGame: LudoGameState,
        seat: Int,
        uid: String,
        activeSeats: List<Int>,
        activeUids: List<String>,
        profile: GuardrailProfile = GuardrailProfile.FULL_ORGANIC,
        rng: Xoshiro256PlusPlus? = null,
        isSixPlayer: Boolean = false
    ): DirectorLudoDiceEngine.DirectorRollResult = applyGuardrailsInternal(
        baseResult = baseResult,
        preRollGame = preRollGame,
        seat = seat,
        uid = uid,
        activeSeats = activeSeats,
        activeUids = activeUids,
        profile = profile,
        rng = rng,
        isSixPlayer = isSixPlayer,
        alreadyPaced = false
    )

    internal fun applyGuardrailsInternal(
        baseResult: DirectorLudoDiceEngine.DirectorRollResult,
        preRollGame: LudoGameState,
        seat: Int,
        uid: String,
        activeSeats: List<Int>,
        activeUids: List<String>,
        profile: GuardrailProfile = GuardrailProfile.FULL_ORGANIC,
        rng: Xoshiro256PlusPlus? = null,
        isSixPlayer: Boolean = false,
        alreadyPaced: Boolean = false
    ): DirectorLudoDiceEngine.DirectorRollResult {
        val playerCount = activeSeats.distinct().size.coerceIn(2, 6)
        val bigBoard = isSixPlayer || playerCount >= 5
        val pacing = LudoPacingProfile.forPlayerCount(playerCount, isSixPlayerBoard = bigBoard)
        val homeStep = LudoEngine.homeStep(bigBoard)
        val homeLaneStart = LudoEngine.homeLaneStartStep(bigBoard)
        val homeLaneEnd = LudoEngine.homeLaneEndStep(bigBoard)
        val blockSix = preRollGame.consecutiveSixes >= 2
        val preRng = preRollGame.rngState

        var finalDice = baseResult.dice.coerceIn(1, 6)
        var flavorTag = baseResult.flavorTag
        var assistedDelta = 0

        // Hard safety invariant: never allow a 3rd consecutive 6 regardless of mode.
        if (blockSix && finalDice == 6) {
            val validNonSix = (1..5).filter {
                LudoEngine.getValidTokenIndices(preRollGame, seat, it, bigBoard).isNotEmpty()
            }.ifEmpty { (1..5).toList() }
            val pickIdx = rng?.nextInt(validNonSix.size) ?: secureRandom.nextInt(validNonSix.size)
            finalDice = validNonSix[pickIdx]
        }

        if (profile != GuardrailProfile.NONE && !alreadyPaced) {
            val myTokens = preRollGame.tokensForSeat(seat)
            val myUnfinished = myTokens.filter { it < homeStep }
            val inHomeStretchEndgame = myUnfinished.isNotEmpty() &&
                myUnfinished.all { it in homeLaneStart..homeLaneEnd }
            val validFaces = (1..6).filter { d ->
                !(blockSix && d == 6) &&
                    LudoEngine.getValidTokenIndices(preRollGame, seat, d, bigBoard).isNotEmpty()
            }
            val isDecisiveLead = isDecisiveLead(preRollGame, seat, activeSeats, pacing.decisiveLeadSteps, bigBoard)

            // Anti-softlock Rule A (BOTH FULL_ORGANIC and ANTI_SOFTLOCK_ONLY):
            // Graduated home-stretch exact-roll stall breaker.
            val homeStall = preRng.homeStretchStallTurns[uid] ?: 0
            if (inHomeStretchEndgame && validFaces.isNotEmpty()) {
                val targetProb = pacing.homeStretchExactTargetProbability(
                    stallTurns = homeStall,
                    validFaceCount = validFaces.size,
                    isDecisiveLead = isDecisiveLead
                )
                if (targetProb != null && finalDice !in validFaces) {
                    val weights = DoubleArray(6) { if (blockSix && it == 5) 0.0 else 1.0 / 6.0 }
                    liftFaceSubsetToTarget(weights, validFaces, targetProb)
                    if (blockSix) weights[5] = 0.0
                    normalizeWeights(weights)
                    val resampled = sampleFromWeights(weights, rng)
                    if (resampled in validFaces) {
                        finalDice = resampled
                        flavorTag = "STALL_BREAKER"
                        assistedDelta = 1
                    }
                }
            } else {
                // Anti-softlock Rule B (non-endgame invalid-turn drought cap).
                val invalidStreak = preRng.consecutiveInvalidTurns[uid] ?: 0
                val invalidTarget = pacing.invalidTurnTargetProbability(invalidStreak, isDecisiveLead)
                if (invalidTarget != null && validFaces.isNotEmpty() && finalDice !in validFaces) {
                    val weights = DoubleArray(6) { if (blockSix && it == 5) 0.0 else 1.0 / 6.0 }
                    liftFaceSubsetToTarget(weights, validFaces, invalidTarget)
                    if (blockSix) weights[5] = 0.0
                    normalizeWeights(weights)
                    val resampled = sampleFromWeights(weights, rng)
                    if (resampled in validFaces) {
                        finalDice = resampled
                        flavorTag = if (validFaces == listOf(6)) "UNLOCK_BOOST" else "STALL_BREAKER"
                        assistedDelta = 1
                    }
                } else if (profile == GuardrailProfile.FULL_ORGANIC && !blockSix) {
                    val myRolls = preRng.playerRollCount[uid] ?: 0
                    val rollsSinceSix = preRng.rollsSinceSix[uid] ?: (preRollGame.pity[uid] ?: 0)
                    val activeOut = myTokens.count { it in LudoEngine.START_STEP..homeLaneEnd }
                    val opponentFinishing = isAnyOpponentInHomeStretchEndgame(
                        game = preRollGame,
                        seat = seat,
                        activeSeats = activeSeats,
                        isSixPlayer = bigBoard
                    )
                    if (myRolls >= pacing.openingGraceRolls) {
                        val unlockTarget = pacing.unlockSixTargetProbability(rollsSinceSix, activeOut)
                        if (unlockTarget != null && myTokens.any { it == LudoEngine.BASE_STEP } && finalDice != 6) {
                            val weights = DoubleArray(6) { 1.0 / 6.0 }
                            setFaceSixTarget(weights, unlockTarget)
                            if (sampleFromWeights(weights, rng) == 6) {
                                finalDice = 6
                                flavorTag = "UNLOCK_BOOST"
                                assistedDelta = 1
                            }
                        } else if (!opponentFinishing &&
                            preRng.totalMatchRolls >= pacing.comebackMinTotalRolls &&
                            activeUids.size >= 2
                        ) {
                            val mySixes = preRng.sixCount[uid] ?: 0
                            val otherSixes = activeUids.filter { it != uid }.map { preRng.sixCount[it] ?: 0 }
                            if (otherSixes.isNotEmpty()) {
                                val avgOther = otherSixes.average()
                                val diff = mySixes - avgOther
                                val myProg = normalizedProgress(myTokens, homeStep)
                                val runnerUpProg = activeSeats
                                    .filter { it != seat && it !in preRollGame.finishOrder }
                                    .maxOfOrNull { normalizedProgress(preRollGame.tokensForSeat(it), homeStep) } ?: 0.0
                                if (diff >= pacing.leaderSixGapThreshold &&
                                    myProg - runnerUpProg >= pacing.leaderSoftenGap &&
                                    finalDice == 6
                                ) {
                                    // Gentle runaway softening: only 28% chance to convert excess leader 6 into 1..5
                                    val draw = rng?.nextDouble() ?: secureRandom.nextDouble()
                                    if (draw < 0.28) {
                                        val weights = DoubleArray(6) { if (it == 5) 0.0 else 1.0 / 5.0 }
                                        finalDice = sampleFromWeights(weights, rng)
                                        flavorTag = ""
                                    }
                                } else if (-diff >= pacing.leaderSixGapThreshold &&
                                    runnerUpProg - myProg >= pacing.comebackProgressGap &&
                                    finalDice != 6
                                ) {
                                    val draw = rng?.nextDouble() ?: secureRandom.nextDouble()
                                    if (draw < 0.14) {
                                        finalDice = 6
                                        flavorTag = "COMEBACK"
                                        assistedDelta = 1
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sync counters cleanly (adjust sixCount/rollsSinceSix if guardrail modified the face).
        val adjustedSixDiff = (if (finalDice == 6) 1 else 0) - (if (baseResult.dice == 6) 1 else 0)
        val syncedSixCount = if (adjustedSixDiff != 0) {
            val prev = baseResult.nextRngState.sixCount[uid] ?: (preRng.sixCount[uid] ?: 0)
            baseResult.nextRngState.sixCount + (uid to (prev + adjustedSixDiff).coerceAtLeast(0))
        } else {
            baseResult.nextRngState.sixCount
        }
        val syncedRollsSinceSix = if (finalDice != baseResult.dice) {
            val nextSince = if (finalDice == 6) 0 else ((preRng.rollsSinceSix[uid] ?: 0) + 1)
            baseResult.nextRngState.rollsSinceSix + (uid to nextSince)
        } else {
            baseResult.nextRngState.rollsSinceSix
        }
        val syncedAssisted = if (assistedDelta > 0) {
            baseResult.nextRngState.assistedCount + (
                uid to ((baseResult.nextRngState.assistedCount[uid] ?: 0) + assistedDelta)
                )
        } else {
            baseResult.nextRngState.assistedCount
        }
        val syncedRecent = if (finalDice != baseResult.dice) {
            val prevRecent = preRng.recentRolls[uid].orEmpty().filter { it in 1..6 }
            baseResult.nextRngState.recentRolls + (
                uid to (prevRecent + finalDice).takeLast(LudoDiceRng.RECENT_HISTORY_LIMIT)
                )
        } else {
            baseResult.nextRngState.recentRolls
        }

        val synchronizedRng = baseResult.nextRngState.copy(
            totalMatchRolls = max(preRng.totalMatchRolls + 1, baseResult.nextRngState.totalMatchRolls),
            playerRollCount = baseResult.nextRngState.playerRollCount,
            sixCount = syncedSixCount,
            rollsSinceSix = syncedRollsSinceSix,
            recentRolls = syncedRecent,
            assistedCount = syncedAssisted,
            consecutiveInvalidTurns = preRng.consecutiveInvalidTurns,
            homeStretchStallTurns = preRng.homeStretchStallTurns
        )

        return DirectorLudoDiceEngine.DirectorRollResult(
            dice = finalDice,
            nextRngState = synchronizedRng,
            flavorTag = if (flavorTag.isBlank() && finalDice == 6) "SIX" else flavorTag
        )
    }

    /**
     * Normalized seat progress in `0.0..1.0` where base tokens count as `0` and Home counts as `homeStep`.
     */
    fun normalizedProgress(tokens: List<Int>, homeStep: Int): Double {
        if (tokens.isEmpty() || homeStep <= 0) return 0.0
        val maxTotal = (tokens.size * homeStep).toDouble()
        val sum = tokens.sumOf { if (it < 0) 0 else it.coerceAtMost(homeStep) }
        return (sum.toDouble() / maxTotal).coerceIn(0.0, 1.0)
    }

    /**
     * Returns true when any active unfinished opponent has all remaining tokens inside the home
     * lane (`homeLaneStart..homeLaneEnd`) or has a single unfinished token within 6 steps of Home.
     * Comeback boosts MUST be disabled whenever this returns true so deserved wins stay fair.
     */
    fun isAnyOpponentInHomeStretchEndgame(
        game: LudoGameState,
        seat: Int,
        activeSeats: List<Int>,
        isSixPlayer: Boolean = false
    ): Boolean {
        val homeStep = LudoEngine.homeStep(isSixPlayer)
        val laneStart = LudoEngine.homeLaneStartStep(isSixPlayer)
        val laneEnd = LudoEngine.homeLaneEndStep(isSixPlayer)
        return activeSeats.any { opp ->
            if (opp == seat || opp in game.finishOrder) return@any false
            val oppUnfinished = game.tokensForSeat(opp).filter { it < homeStep }
            oppUnfinished.isNotEmpty() && (
                oppUnfinished.all { it in laneStart..laneEnd } ||
                    (oppUnfinished.size == 1 && oppUnfinished.first() >= homeStep - 6)
                )
        }
    }

    /**
     * Returns true when [seat] leads the closest unfinished opponent by at least [leadStepsThreshold]
     * total remaining steps.
     */
    fun isDecisiveLead(
        game: LudoGameState,
        seat: Int,
        activeSeats: List<Int>,
        leadStepsThreshold: Int,
        isSixPlayer: Boolean = false
    ): Boolean {
        val homeStep = LudoEngine.homeStep(isSixPlayer)
        fun remainingSteps(s: Int): Int = game.tokensForSeat(s).sumOf { step ->
            when {
                step >= homeStep -> 0
                step < 0 -> homeStep + 1
                else -> (homeStep - step).coerceAtLeast(0)
            }
        }
        val myRem = remainingSteps(seat)
        val bestOppRem = activeSeats
            .filter { it != seat && it !in game.finishOrder }
            .minOfOrNull { remainingSteps(it) } ?: return false
        return (bestOppRem - myRem) >= leadStepsThreshold
    }

    /**
     * Updates `rngState.consecutiveInvalidTurns`, `rngState.homeStretchStallTurns`, and
     * `LudoMatchStats` after a roll (including triple-6 burn and big-deficit comeback flags).
     */
    fun updateAfterRoll(
        preRollGame: LudoGameState,
        postRollState: LudoGameState,
        rngState: LudoRngState,
        seat: Int,
        uid: String,
        dice: Int,
        wasTripleSixBurn: Boolean,
        validTokenIndices: List<Int>,
        seatToUid: Map<Int, String>,
        isSixPlayer: Boolean = false
    ): Pair<LudoRngState, LudoMatchStats> {
        val homeStep = LudoEngine.homeStep(isSixPlayer)
        val homeStretchMin = LudoEngine.homeLaneStartStep(isSixPlayer)
        val homeStretchMax = LudoEngine.homeLaneEndStep(isSixPlayer)
        val isInvalidTurn = wasTripleSixBurn || validTokenIndices.isEmpty()
        val prevInvalid = rngState.consecutiveInvalidTurns[uid] ?: 0
        val nextInvalid = if (isInvalidTurn) prevInvalid + 1 else 0

        val preUnfinished = preRollGame.tokensForSeat(seat).filter { it < homeStep }
        val wasHomeStretchEndgame = preUnfinished.isNotEmpty() &&
            preUnfinished.all { it in homeStretchMin..homeStretchMax }
        val prevHomeStall = rngState.homeStretchStallTurns[uid] ?: 0
        val nextHomeStall = when {
            !wasHomeStretchEndgame -> 0
            isInvalidTurn -> prevHomeStall + 1
            else -> 0
        }

        val updatedRng = rngState.copy(
            totalMatchRolls = max(preRollGame.rngState.totalMatchRolls + 1, rngState.totalMatchRolls),
            playerRollCount = rngState.playerRollCount + (
                uid to max((preRollGame.rngState.playerRollCount[uid] ?: 0) + 1, rngState.playerRollCount[uid] ?: 0)
            ),
            sixCount = if (dice == 6) {
                rngState.sixCount + (
                    uid to max((preRollGame.rngState.sixCount[uid] ?: 0) + 1, rngState.sixCount[uid] ?: 0)
                )
            } else {
                rngState.sixCount
            },
            consecutiveInvalidTurns = rngState.consecutiveInvalidTurns + (uid to nextInvalid),
            homeStretchStallTurns = rngState.homeStretchStallTurns + (uid to nextHomeStall)
        )

        val stats = preRollGame.matchStats
        val nextSixesRolled = if (dice == 6) {
            stats.sixesRolled + (uid to ((stats.sixesRolled[uid] ?: 0) + 1))
        } else {
            stats.sixesRolled
        }
        val nextTripleBurns = if (wasTripleSixBurn) {
            stats.tripleSixBurns + (uid to ((stats.tripleSixBurns[uid] ?: 0) + 1))
        } else {
            stats.tripleSixBurns
        }
        val prevMaxInvalid = stats.maxInvalidStreak[uid] ?: 0
        val nextMaxInvalid = if (nextInvalid > prevMaxInvalid) {
            stats.maxInvalidStreak + (uid to nextInvalid)
        } else {
            stats.maxInvalidStreak
        }
        val nextTrailing = evaluateTrailingBigFlags(
            existing = stats.wasTrailingBig,
            tokens = postRollState.tokens,
            totalMatchRolls = updatedRng.totalMatchRolls,
            seatToUid = seatToUid,
            isSixPlayer = isSixPlayer
        )

        val updatedStats = stats.copy(
            sixesRolled = nextSixesRolled,
            tripleSixBurns = nextTripleBurns,
            maxInvalidStreak = nextMaxInvalid,
            wasTrailingBig = nextTrailing
        )
        return updatedRng to updatedStats
    }

    /**
     * Updates `LudoMatchStats` after a token move (captures, safe-star landings, comeback tracking).
     */
    fun updateAfterMove(
        prevStats: LudoMatchStats,
        postMoveState: LudoGameState,
        moverUid: String,
        victimUid: String?,
        captured: Boolean,
        landedSafeStar: Boolean,
        totalMatchRolls: Int,
        seatToUid: Map<Int, String>,
        isSixPlayer: Boolean = false
    ): LudoMatchStats {
        var cutsMade = prevStats.cutsMade
        var timesCut = prevStats.timesCut
        var cutsByPair = prevStats.cutsByPair
        if (captured && moverUid.isNotBlank()) {
            cutsMade = cutsMade + (moverUid to ((cutsMade[moverUid] ?: 0) + 1))
            if (!victimUid.isNullOrBlank()) {
                timesCut = timesCut + (victimUid to ((timesCut[victimUid] ?: 0) + 1))
                val pairKey = "${moverUid}__${victimUid}"
                cutsByPair = cutsByPair + (pairKey to ((cutsByPair[pairKey] ?: 0) + 1))
            }
        }
        val safeStarLandings = if (landedSafeStar && moverUid.isNotBlank()) {
            prevStats.safeStarLandings + (moverUid to ((prevStats.safeStarLandings[moverUid] ?: 0) + 1))
        } else {
            prevStats.safeStarLandings
        }
        val nextTrailing = evaluateTrailingBigFlags(
            existing = prevStats.wasTrailingBig,
            tokens = postMoveState.tokens,
            totalMatchRolls = totalMatchRolls,
            seatToUid = seatToUid,
            isSixPlayer = isSixPlayer
        )
        return prevStats.copy(
            cutsMade = cutsMade,
            timesCut = timesCut,
            cutsByPair = cutsByPair,
            safeStarLandings = safeStarLandings,
            wasTrailingBig = nextTrailing
        )
    }

    private fun evaluateTrailingBigFlags(
        existing: Map<String, Boolean>,
        tokens: Map<Int, List<Int>>,
        totalMatchRolls: Int,
        seatToUid: Map<Int, String>,
        isSixPlayer: Boolean = false
    ): Map<String, Boolean> {
        if (totalMatchRolls < TRAILING_BIG_MIN_ROLLS || seatToUid.size < 2) return existing
        val homeStep = LudoEngine.homeStep(isSixPlayer)
        val maxScore = 4 * homeStep
        val progressByUid = LinkedHashMap<String, Float>()
        seatToUid.forEach { (seat, u) ->
            if (u.isBlank()) return@forEach
            val steps = tokens[seat] ?: return@forEach
            val sum = steps.sumOf { if (it < 0) 0 else it.coerceAtMost(homeStep) }
            progressByUid[u] = sum.toFloat() / maxScore.toFloat()
        }
        val leaderProgress = progressByUid.values.maxOrNull() ?: return existing
        var out = existing
        progressByUid.forEach { (u, prog) ->
            if (leaderProgress - prog >= TRAILING_BIG_GAP_RATIO && existing[u] != true) {
                out = out + (u to true)
            }
        }
        return out
    }

    private fun scaleFaceSix(weights: DoubleArray, factor: Double, maxCap: Double) {
        val currentSix = weights[5]
        val targetSix = (currentSix * factor).coerceIn(0.005, maxCap)
        setFaceSixTarget(weights, targetSix)
    }

    private fun setFaceSixTarget(weights: DoubleArray, targetSix: Double) {
        val clampedSix = targetSix.coerceIn(0.005, 0.995)
        val remaining = (1.0 - clampedSix).coerceAtLeast(0.005)
        val nonSixSum = (0..4).sumOf { weights[it] }.coerceAtLeast(1e-9)
        for (i in 0..4) {
            weights[i] = (weights[i] / nonSixSum) * remaining
        }
        weights[5] = clampedSix
    }

    private fun liftFaceSubsetToTarget(
        weights: DoubleArray,
        subsetFaces: List<Int>,
        targetCombinedProb: Double
    ) {
        val validSet = subsetFaces.filter { it in 1..6 }.toSet()
        if (validSet.isEmpty() || validSet.size >= 6) return
        val currentValidSum = validSet.sumOf { weights[it - 1] }
        if (currentValidSum >= targetCombinedProb) return
        val target = targetCombinedProb.coerceIn(0.05, 0.98)
        val remaining = (1.0 - target).coerceAtLeast(0.02)
        val invalidFaces = (1..6).filter { it !in validSet }
        val invalidSum = invalidFaces.sumOf { weights[it - 1] }.coerceAtLeast(1e-9)
        if (currentValidSum <= 1e-9) {
            val each = target / validSet.size.toDouble()
            validSet.forEach { f -> weights[f - 1] = each }
        } else {
            val scale = target / currentValidSum
            validSet.forEach { f -> weights[f - 1] *= scale }
        }
        invalidFaces.forEach { f -> weights[f - 1] = (weights[f - 1] / invalidSum) * remaining }
        normalizeWeights(weights)
    }

    private fun restrictToFaces(weights: DoubleArray, validFaces: List<Int>) {
        val validSet = validFaces.toSet()
        for (face in 1..6) {
            if (face !in validSet) weights[face - 1] = 0.0
        }
        val validSum = validSet.sumOf { weights[it - 1] }
        if (validSum <= 1e-9 && validSet.isNotEmpty()) {
            val each = 1.0 / validSet.size.toDouble()
            validSet.forEach { f -> weights[f - 1] = each }
        } else {
            normalizeWeights(weights)
        }
    }

    private fun normalizeWeights(weights: DoubleArray) {
        val total = weights.sum()
        if (total <= 1e-9) {
            for (i in weights.indices) weights[i] = 1.0 / weights.size
            return
        }
        for (i in weights.indices) {
            weights[i] /= total
        }
    }

    private fun sampleFromWeights(weights: DoubleArray, rng: Xoshiro256PlusPlus? = null): Int {
        val r = rng?.nextDouble() ?: secureRandom.nextDouble()
        var acc = 0.0
        for (i in weights.indices) {
            acc += weights[i]
            if (r <= acc) return i + 1
        }
        var bestIdx = 0
        var bestW = -1.0
        for (i in weights.indices) {
            if (weights[i] > bestW) {
                bestW = weights[i]
                bestIdx = i
            }
        }
        return bestIdx + 1
    }
}

@Immutable
data class LudoMatchAward(
    val id: String,
    val emoji: String,
    val title: String,
    val playerHandle: String,
    val subtitle: String
)

object LudoMatchAwardsCalculator {
    /**
     * Generates 2 to 4 funny, non-duplicate post-match awards from live `LudoMatchStats`.
     */
    fun computeAwards(
        players: List<LudoPlayer>,
        stats: LudoMatchStats,
        winnerOrder: List<Int>
    ): List<LudoMatchAward> {
        if (players.isEmpty()) return emptyList()
        val byUid = players.associateBy { it.uid }
        fun handleFor(uid: String): String {
            val p = byUid[uid] ?: return "Player"
            return p.handle
        }

        val candidates = mutableListOf<LudoMatchAward>()
        val usedIds = HashSet<String>()

        // 1. Serial Cutter (most cuts >= 2)
        stats.cutsMade.entries
            .filter { it.key in byUid && it.value >= 2 }
            .maxByOrNull { it.value }
            ?.let { (uid, cuts) ->
                if (usedIds.add("serial_cutter")) {
                    candidates += LudoMatchAward(
                        id = "serial_cutter",
                        emoji = "🔪",
                        title = "Serial Cutter",
                        playerHandle = handleFor(uid),
                        subtitle = "$cuts knockouts"
                    )
                }
            }

        // 2. Phoenix Comeback (winner who trailed by >= 28% mid-game)
        val championSeat = winnerOrder.firstOrNull()
        val championPlayer = players.firstOrNull { it.seat == championSeat }
        if (championPlayer != null && stats.wasTrailingBig[championPlayer.uid] == true) {
            if (usedIds.add("phoenix_comeback")) {
                candidates += LudoMatchAward(
                    id = "phoenix_comeback",
                    emoji = "🔥",
                    title = "Phoenix Comeback",
                    playerHandle = championPlayer.handle,
                    subtitle = "Rose from the ashes"
                )
            }
        }

        // 3. Bullet Magnet (most times cut >= 2)
        stats.timesCut.entries
            .filter { it.key in byUid && it.value >= 2 }
            .maxByOrNull { it.value }
            ?.let { (uid, times) ->
                if (usedIds.add("bullet_magnet")) {
                    candidates += LudoMatchAward(
                        id = "bullet_magnet",
                        emoji = "🎯",
                        title = "Bullet Magnet",
                        playerHandle = handleFor(uid),
                        subtitle = "Sent home $times times"
                    )
                }
            }

        // 4. Triple-6 Curse (most triple-6 burns >= 1)
        stats.tripleSixBurns.entries
            .filter { it.key in byUid && it.value >= 1 }
            .maxByOrNull { it.value }
            ?.let { (uid, burns) ->
                if (usedIds.add("triple_six_curse")) {
                    candidates += LudoMatchAward(
                        id = "triple_six_curse",
                        emoji = "💀",
                        title = "Triple-6 Curse",
                        playerHandle = handleFor(uid),
                        subtitle = if (burns == 1) "1 greedy burn" else "$burns greedy burns"
                    )
                }
            }

        // 5. Sixes Magnet (most 6s rolled >= 4)
        stats.sixesRolled.entries
            .filter { it.key in byUid && it.value >= 4 }
            .maxByOrNull { it.value }
            ?.let { (uid, sixes) ->
                if (usedIds.add("sixes_magnet")) {
                    candidates += LudoMatchAward(
                        id = "sixes_magnet",
                        emoji = "🎲",
                        title = "Sixes Magnet",
                        playerHandle = handleFor(uid),
                        subtitle = "$sixes sixes rolled"
                    )
                }
            }

        // 6. Star Camper (most safe-star landings >= 3)
        stats.safeStarLandings.entries
            .filter { it.key in byUid && it.value >= 3 }
            .maxByOrNull { it.value }
            ?.let { (uid, stars) ->
                if (usedIds.add("star_camper")) {
                    candidates += LudoMatchAward(
                        id = "star_camper",
                        emoji = "🏕️",
                        title = "Star Camper",
                        playerHandle = handleFor(uid),
                        subtitle = "$stars safe-star hides"
                    )
                }
            }

        // 7. Drought Survivor (highest consecutive invalid turns >= 3)
        stats.maxInvalidStreak.entries
            .filter { it.key in byUid && it.value >= 3 }
            .maxByOrNull { it.value }
            ?.let { (uid, streak) ->
                if (usedIds.add("drought_survivor")) {
                    candidates += LudoMatchAward(
                        id = "drought_survivor",
                        emoji = "🧊",
                        title = "Drought Survivor",
                        playerHandle = handleFor(uid),
                        subtitle = "$streak dry turns endured"
                    )
                }
            }

        // Always guarantee at least 2 fun awards using clean fallbacks
        if (candidates.size < 2 && championPlayer != null && usedIds.add("board_boss")) {
            val winnerCuts = stats.cutsMade[championPlayer.uid] ?: 0
            val winnerSixes = stats.sixesRolled[championPlayer.uid] ?: 0
            val sub = when {
                winnerCuts > 0 -> "$winnerCuts cuts · $winnerSixes sixes"
                winnerSixes > 0 -> "$winnerSixes sixes rolled"
                else -> "Controlled the board"
            }
            candidates += LudoMatchAward(
                id = "board_boss",
                emoji = "👑",
                title = "Board Boss",
                playerHandle = championPlayer.handle,
                subtitle = sub
            )
        }

        if (candidates.size < 2) {
            val topSixer = stats.sixesRolled.entries
                .filter { it.key in byUid && it.value > 0 }
                .maxByOrNull { it.value }
            if (topSixer != null && usedIds.add("sixes_magnet")) {
                candidates += LudoMatchAward(
                    id = "sixes_magnet",
                    emoji = "🎲",
                    title = "Sixes Magnet",
                    playerHandle = handleFor(topSixer.key),
                    subtitle = "${topSixer.value} sixes rolled"
                )
            } else {
                val runnerUpSeat = winnerOrder.getOrNull(1)
                val runnerUp = players.firstOrNull { it.seat == runnerUpSeat }
                    ?: players.firstOrNull { it.uid != championPlayer?.uid }
                if (runnerUp != null && usedIds.add("close_rival")) {
                    candidates += LudoMatchAward(
                        id = "close_rival",
                        emoji = "⚔️",
                        title = "Valiant Challenger",
                        playerHandle = runnerUp.handle,
                        subtitle = "Fought to the finish"
                    )
                }
            }
        }

        return candidates.take(4)
    }
}
