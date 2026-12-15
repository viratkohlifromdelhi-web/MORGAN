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
        /** Fair Dice Deck: Anti-softlock caps only (5-turn invalid cap + 6-turn home-stretch stall cap) */
        ANTI_SOFTLOCK_ONLY,
        /** Pure Xoshiro256++: Zero artificial nudges; sync stats/counters only */
        NONE
    }

    private const val OUTLIER_MIN_TOTAL_ROLLS = 20
    private const val OUTLIER_SIX_GAP = 4
    private const val HOME_STRETCH_MIN = 51
    private const val HOME_STRETCH_MAX = 55
    private const val DECISIVE_LEAD_STEPS = 18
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
    ): DirectorLudoDiceEngine.DirectorRollResult {
        val preRng = preRollGame.rngState
        val resolvedActiveUids = buildList {
            if (activeUids.size == activeSeats.size) {
                activeSeats.forEachIndexed { idx, s ->
                    if (s !in preRollGame.finishOrder) {
                        val candidateUid = activeUids[idx].ifBlank { "seat_$s" }
                        if (candidateUid !in preRollGame.winners) add(candidateUid)
                    }
                }
            } else {
                activeUids.forEach { u ->
                    if (u.isNotBlank() && u !in preRollGame.winners) add(u)
                }
            }
        }.distinct().ifEmpty { listOf(uid) }

        val homeStep = LudoEngine.homeStep(isSixPlayer)
        val homeStretchMin = LudoEngine.homeLaneStartStep(isSixPlayer)
        val homeStretchMax = LudoEngine.homeLaneEndStep(isSixPlayer)
        val myTokens = preRollGame.tokensForSeat(seat)
        val validFaces = (1..6).filter { face ->
            LudoEngine.computeMovableTokens(myTokens, face, isSixPlayer).isNotEmpty()
        }
        val unfinishedTokens = myTokens.filter { it < homeStep }
        val isHomeStretchEndgame = unfinishedTokens.isNotEmpty() &&
            unfinishedTokens.all { it in homeStretchMin..homeStretchMax }

        val weights = DoubleArray(6) { 1.0 / 6.0 }
        var modified = false

        if (profile == GuardrailProfile.FULL_ORGANIC) {
            // 1. Loose Extreme-Outlier-Only Six Net (totalMatchRolls >= 20, gap >= 4 sixes ONLY)
            if (preRng.totalMatchRolls >= OUTLIER_MIN_TOTAL_ROLLS && resolvedActiveUids.size >= 2) {
                val mySixes = preRng.sixCount[uid] ?: 0
                val minSixes = resolvedActiveUids.minOf { preRng.sixCount[it] ?: 0 }
                val maxSixes = resolvedActiveUids.maxOf { preRng.sixCount[it] ?: 0 }

                when {
                    mySixes - minSixes >= OUTLIER_SIX_GAP -> {
                        scaleFaceSix(weights, factor = 0.72, maxCap = 1.0)
                        modified = true
                    }
                    preRollGame.consecutiveSixes < 2 && maxSixes - mySixes >= OUTLIER_SIX_GAP -> {
                        scaleFaceSix(weights, factor = 1.30, maxCap = 0.28)
                        modified = true
                    }
                }
            }

            // 2. Multi-Piece Tactical Deployment Curve
            //    Pure natural dice on player rolls 1–2 (playerRolls < 2), skipped on double-6 or
            //    when no tokens remain in Base or when player is in the home stretch.
            val playerRolls = preRng.playerRollCount[uid] ?: 0
            val rollsSinceSix = preRng.rollsSinceSix[uid] ?: (preRollGame.pity[uid] ?: 0)
            val activeTrackCount = myTokens.count { it in LudoEngine.START_STEP..homeStretchMax }
            val inBaseCount = myTokens.count { it == LudoEngine.BASE_STEP }

            if (
                playerRolls >= 2 &&
                preRollGame.consecutiveSixes < 2 &&
                inBaseCount > 0 &&
                !isHomeStretchEndgame
            ) {
                val targetSixProb: Double? = when {
                    // Tier 1: Stranded with 0 active pieces out
                    activeTrackCount == 0 -> when {
                        rollsSinceSix >= 5 -> 1.0
                        rollsSinceSix == 4 -> 0.36
                        rollsSinceSix == 3 -> 0.25
                        else -> null
                    }
                    // Tier 2: Only 1 active piece out (>= 2 in base) — organic 2nd piece pacing
                    activeTrackCount == 1 && inBaseCount >= 2 -> when {
                        rollsSinceSix >= 7 -> 0.42
                        rollsSinceSix == 6 -> 0.33
                        rollsSinceSix == 5 -> 0.27
                        rollsSinceSix == 4 -> 0.22
                        else -> null
                    }
                    // Tier 3: 2 active pieces out (>= 1 in base) — gentle 3rd piece mid-game warmth
                    activeTrackCount == 2 && inBaseCount >= 1 -> when {
                        rollsSinceSix >= 8 -> 0.31
                        rollsSinceSix == 7 -> 0.27
                        rollsSinceSix == 6 -> 0.22
                        else -> null
                    }
                    // Tier 4: 3+ active pieces out — 0.0 deployment boost
                    else -> null
                }

                if (targetSixProb != null) {
                    if (targetSixProb >= 0.999) {
                        for (i in 0..4) weights[i] = 0.0
                        weights[5] = 1.0
                    } else if (weights[5] < targetSixProb) {
                        setFaceSixTarget(weights, targetSixProb)
                    }
                    modified = true
                }
            }
        }

        // 3. Graduated Home-Stretch Resolution (51..55) & Non-Endgame Invalid-Move Cap
        if (profile != GuardrailProfile.NONE && validFaces.isNotEmpty() && validFaces.size < 6) {
            if (isHomeStretchEndgame) {
                val stallTurns = preRng.homeStretchStallTurns[uid] ?: 0
                if (profile == GuardrailProfile.ANTI_SOFTLOCK_ONLY) {
                    // Fair Dice Deck: universal 6-turn home-stretch stall ceiling only
                    if (stallTurns >= 5) {
                        restrictToFaces(weights, validFaces)
                        modified = true
                    }
                } else {
                    val myRemaining = unfinishedTokens.sumOf { (homeStep - it).coerceAtLeast(0) }
                    val closestOpponentRemaining = activeSeats
                        .filter { it != seat && it !in preRollGame.finishOrder }
                        .minOfOrNull { oppSeat ->
                            preRollGame.tokensForSeat(oppSeat).sumOf { step ->
                                when {
                                    step >= homeStep -> 0
                                    step < 0 -> homeStep + 1
                                    else -> (homeStep - step).coerceAtLeast(0)
                                }
                            }
                        } ?: Int.MAX_VALUE
                    val hasDecisiveLead = (closestOpponentRemaining - myRemaining) >= DECISIVE_LEAD_STEPS

                    when {
                        // Stall turns 0 & 1 (attempts 1–2): 100% natural photo-finish suspense
                        stallTurns <= 1 -> Unit
                        // Stall turn 2 (3rd attempt)
                        stallTurns == 2 -> {
                            liftFaceSubsetToTarget(weights, validFaces, if (hasDecisiveLead) 0.38 else 0.32)
                            modified = true
                        }
                        // Stall turn 3 (4th attempt)
                        stallTurns == 3 -> {
                            liftFaceSubsetToTarget(weights, validFaces, if (hasDecisiveLead) 0.65 else 0.52)
                            modified = true
                        }
                        // Stall turn 4 (5th attempt): guaranteed finish/advance when decisively ahead
                        stallTurns == 4 -> {
                            if (hasDecisiveLead) {
                                restrictToFaces(weights, validFaces)
                            } else {
                                liftFaceSubsetToTarget(weights, validFaces, 0.72)
                            }
                            modified = true
                        }
                        // Stall turn 5+ (6th attempt, universal ceiling)
                        else -> {
                            restrictToFaces(weights, validFaces)
                            modified = true
                        }
                    }
                }
            } else {
                // Non-endgame Invalid-Move Cap (4–5 turns max)
                val invalidStreak = preRng.consecutiveInvalidTurns[uid] ?: 0
                when {
                    invalidStreak >= 4 -> {
                        restrictToFaces(weights, validFaces)
                        modified = true
                    }
                    invalidStreak == 3 && profile == GuardrailProfile.FULL_ORGANIC -> {
                        for (face in validFaces) {
                            weights[face - 1] *= 1.40
                        }
                        normalizeWeights(weights)
                        modified = true
                    }
                }
            }
        }

        val finalDice = if (modified) {
            sampleFromWeights(weights, rng).coerceIn(1, 6)
        } else {
            baseResult.dice.coerceIn(1, 6)
        }

        // Keep totalMatchRolls, playerRollCount, sixCount, recentRolls & rollsSinceSix
        // strictly synchronized across ALL 4 dice engines.
        val nextTotalMatchRolls = max(preRng.totalMatchRolls + 1, baseResult.nextRngState.totalMatchRolls)
        val nextPlayerRolls = (preRng.playerRollCount[uid] ?: 0) + 1
        val nextSixCount = (preRng.sixCount[uid] ?: 0) + if (finalDice == 6) 1 else 0
        val nextRollsSinceSix = if (finalDice == 6) 0 else (preRng.rollsSinceSix[uid] ?: 0) + 1
        val nextRecent = (preRng.recentRolls[uid].orEmpty() + finalDice).takeLast(4)

        // A forced face must consume that card, not the original draw. A full bag has
        // already crossed a reshuffle boundary. If the face is exhausted, start a new bag.
        val bags = baseResult.nextRngState.bags
        val remaining = bags[uid].orEmpty()
        val correctedBags = if (profile == GuardrailProfile.ANTI_SOFTLOCK_ONLY &&
            finalDice != baseResult.dice && remaining.size in 1..23) {
            val corrected = remaining.toMutableList()
            val index = corrected.indexOf(finalDice)
            if (index >= 0) corrected[index] = baseResult.dice
            else {
                corrected.clear()
                corrected.addAll(FairDiceDeckEngine.createShuffledDeck(rng ?: Xoshiro256PlusPlus()))
                corrected.remove(finalDice)
            }
            bags + (uid to corrected.toList())
        } else bags
        val synchronizedRng = baseResult.nextRngState.copy(
            bags = correctedBags,
            totalMatchRolls = nextTotalMatchRolls,
            playerRollCount = baseResult.nextRngState.playerRollCount + (uid to nextPlayerRolls),
            sixCount = baseResult.nextRngState.sixCount + (uid to nextSixCount),
            rollsSinceSix = baseResult.nextRngState.rollsSinceSix + (uid to nextRollsSinceSix),
            recentRolls = baseResult.nextRngState.recentRolls + (uid to nextRecent),
            consecutiveInvalidTurns = preRng.consecutiveInvalidTurns,
            homeStretchStallTurns = preRng.homeStretchStallTurns
        )

        val finalFlavor = when {
            finalDice != baseResult.dice && finalDice == 6 -> "SIX"
            finalDice != baseResult.dice -> ""
            else -> baseResult.flavorTag
        }

        return DirectorLudoDiceEngine.DirectorRollResult(
            dice = finalDice,
            nextRngState = synchronizedRng,
            flavorTag = finalFlavor
        )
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
