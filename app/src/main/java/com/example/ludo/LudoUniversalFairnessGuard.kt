package com.example.ludo

import androidx.compose.runtime.Immutable
import java.security.SecureRandom
import kotlin.math.max

/**
 * Shared post-engine fairness guardrail layer active across ALL Ludo dice engine modes
 * (Standard / DirectorLudoDiceEngine, Plot-Twist Realistic, Fair Dice Deck, Pure Xoshiro256++)
 * while leaving Super Admin one-shot manual test overrides untouched.
 *
 * Enforces two universal rules:
 * - Rule A (Six-Parity Balancing): After 12 match rolls AND once every active unfinished player
 *   has at least 5 rolls, smoothly prevents runaway 6-leads (0.35x at +2, 0.10x at +3+) and lifts
 *   unlucky trailers (1.55x <= 0.34 at -2, 2.15x <= 0.44 at -3+ when consecutiveSixes < 2).
 * - Rule B (Consecutive Invalid-Move Cap): Caps consecutive no-valid-move turns at 4–5 max
 *   (soft 1.40x valid-face boost at streak == 3, strict valid-face sampling at streak >= 4),
 *   WITH an explicit exception when a player's final remaining piece sits on home-column tiles
 *   51..55 so exact finish numbers stay genuinely earned.
 */
object LudoUniversalFairnessGuard {
    private const val WARMUP_TOTAL_ROLLS = 12
    private const val WARMUP_MIN_PLAYER_ROLLS = 5
    private const val HOME_STRETCH_MIN = 51
    private const val HOME_STRETCH_MAX = 55
    private const val TRAILING_BIG_MIN_ROLLS = 15
    private const val TRAILING_BIG_GAP_RATIO = 0.28f

    private val secureRandom = SecureRandom()

    fun applyGuardrails(
        baseResult: DirectorLudoDiceEngine.DirectorRollResult,
        preRollGame: LudoGameState,
        seat: Int,
        uid: String,
        activeSeats: List<Int>,
        activeUids: List<String>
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

        val weights = DoubleArray(6) { 1.0 / 6.0 }
        var modified = false

        // Rule A — Six-Parity Balancing after warm-up (totalMatchRolls >= 12 & all unfinished >= 5 rolls)
        val warmUpComplete = preRng.totalMatchRolls >= WARMUP_TOTAL_ROLLS &&
            resolvedActiveUids.size >= 2 &&
            resolvedActiveUids.all { (preRng.playerRollCount[it] ?: 0) >= WARMUP_MIN_PLAYER_ROLLS }

        if (warmUpComplete) {
            val mySixes = preRng.sixCount[uid] ?: 0
            val minSixes = resolvedActiveUids.minOf { preRng.sixCount[it] ?: 0 }
            val maxSixes = resolvedActiveUids.maxOf { preRng.sixCount[it] ?: 0 }

            when {
                mySixes - minSixes >= 3 -> {
                    scaleFaceSix(weights, factor = 0.10, maxCap = 1.0)
                    modified = true
                }
                mySixes - minSixes == 2 -> {
                    scaleFaceSix(weights, factor = 0.35, maxCap = 1.0)
                    modified = true
                }
                preRollGame.consecutiveSixes < 2 && maxSixes - mySixes >= 3 -> {
                    scaleFaceSix(weights, factor = 2.15, maxCap = 0.44)
                    modified = true
                }
                preRollGame.consecutiveSixes < 2 && maxSixes - mySixes == 2 -> {
                    scaleFaceSix(weights, factor = 1.55, maxCap = 0.34)
                    modified = true
                }
            }
        }

        // Rule B — Consecutive Invalid-Move Cap (4–5 max) with Home-Column Exception (51..55)
        val myTokens = preRollGame.tokensForSeat(seat)
        val validFaces = (1..6).filter { face ->
            LudoEngine.computeMovableTokens(myTokens, face).isNotEmpty()
        }
        val unfinishedTokens = myTokens.filter { it < LudoEngine.HOME_STEP }
        val isLastPieceInWinningLine = unfinishedTokens.size == 1 &&
            unfinishedTokens.first() in HOME_STRETCH_MIN..HOME_STRETCH_MAX

        if (!isLastPieceInWinningLine && validFaces.isNotEmpty() && validFaces.size < 6) {
            val invalidStreak = preRng.consecutiveInvalidTurns[uid] ?: 0
            when {
                invalidStreak >= 4 -> {
                    for (face in 1..6) {
                        if (face !in validFaces) weights[face - 1] = 0.0
                    }
                    normalizeWeights(weights)
                    modified = true
                }
                invalidStreak == 3 -> {
                    for (face in validFaces) {
                        weights[face - 1] *= 1.40
                    }
                    normalizeWeights(weights)
                    modified = true
                }
            }
        }

        val finalDice = if (modified) {
            sampleFromWeights(weights).coerceIn(1, 6)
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

        val synchronizedRng = baseResult.nextRngState.copy(
            totalMatchRolls = nextTotalMatchRolls,
            playerRollCount = baseResult.nextRngState.playerRollCount + (uid to nextPlayerRolls),
            sixCount = baseResult.nextRngState.sixCount + (uid to nextSixCount),
            rollsSinceSix = baseResult.nextRngState.rollsSinceSix + (uid to nextRollsSinceSix),
            recentRolls = baseResult.nextRngState.recentRolls + (uid to nextRecent),
            consecutiveInvalidTurns = preRng.consecutiveInvalidTurns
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
     * Updates both `rngState.consecutiveInvalidTurns` and `LudoMatchStats` after a roll
     * (including triple-6 burn and big-deficit comeback flags).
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
        seatToUid: Map<Int, String>
    ): Pair<LudoRngState, LudoMatchStats> {
        val isInvalidTurn = wasTripleSixBurn || validTokenIndices.isEmpty()
        val prevInvalid = rngState.consecutiveInvalidTurns[uid] ?: 0
        val nextInvalid = if (isInvalidTurn) prevInvalid + 1 else 0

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
            consecutiveInvalidTurns = rngState.consecutiveInvalidTurns + (uid to nextInvalid)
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
            seatToUid = seatToUid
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
        seatToUid: Map<Int, String>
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
            seatToUid = seatToUid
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
        seatToUid: Map<Int, String>
    ): Map<String, Boolean> {
        if (totalMatchRolls < TRAILING_BIG_MIN_ROLLS || seatToUid.size < 2) return existing
        val maxScore = 4 * LudoEngine.HOME_STEP // 224
        val progressByUid = LinkedHashMap<String, Float>()
        seatToUid.forEach { (seat, u) ->
            if (u.isBlank()) return@forEach
            val steps = tokens[seat] ?: return@forEach
            val sum = steps.sumOf { if (it < 0) 0 else it.coerceAtMost(LudoEngine.HOME_STEP) }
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
        val remaining = (1.0 - targetSix).coerceAtLeast(0.01)
        val nonSixSum = (0..4).sumOf { weights[it] }.coerceAtLeast(1e-9)
        for (i in 0..4) {
            weights[i] = (weights[i] / nonSixSum) * remaining
        }
        weights[5] = targetSix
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

    private fun sampleFromWeights(weights: DoubleArray): Int {
        val r = secureRandom.nextDouble()
        var acc = 0.0
        for (i in weights.indices) {
            acc += weights[i]
            if (r <= acc) return i + 1
        }
        // Fallback to highest non-zero weight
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
