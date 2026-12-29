package com.example.ludo

import java.security.SecureRandom

/**
 * Per-player strictly board-blind 18-die shoe state stored in RTDB under
 * `rooms/{roomId}/game/rngState/bags/{uid}` and `rooms/{roomId}/game/rngState/recentRolls/{uid}`.
 *
 * Zero board, seat, turn, token, or winner fields exist here.
 */
data class PlayerDiceBag(
    val remaining: List<Int> = emptyList(), // shuffled multiset of {1,2,3,4,5,6} x 3
    val recentRolls: List<Int> = emptyList() // last 2 rolled values only (max size 2)
)

/**
 * Strictly board-blind, cryptographically shuffled 18-die shoe RNG with symmetric anti-triple
 * protection (`6 -> 6 -> 6` and `1,1,1`..`5,5,5` are all strictly impossible).
 *
 * No function in this file accepts board state, token positions, seat index, turn order,
 * player identity, or winner status.
 */
object LudoDiceRng {

    const val COPIES_PER_FACE = 3
    const val SHOE_SIZE = 6 * COPIES_PER_FACE // 18 dice: {1,2,3,4,5,6} x 3
    const val REFILL_THRESHOLD = 4            // Refill fresh shoe when remaining.size <= 4
    const val RECENT_HISTORY_LIMIT = 2        // Track only the last 2 rolled values

    const val SHARED_POOL_COPIES_PER_FACE = 6
    const val SHARED_POOL_SIZE = 6 * SHARED_POOL_COPIES_PER_FACE // 36 dice: {1..6} x 6
    const val SHARED_POOL_REFILL_THRESHOLD = 8                   // Refill when shared pool <= 8

    /** Creates a fresh 18-die shoe ({1..6} x 3), Fisher-Yates shuffled with [random]. */
    fun createShuffledShoe(random: SecureRandom = SecureRandom()): MutableList<Int> {
        val pool = ArrayList<Int>(SHOE_SIZE)
        repeat(COPIES_PER_FACE) {
            for (face in 1..6) {
                pool.add(face)
            }
        }
        // Unbiased Fisher-Yates shuffle using SecureRandom
        for (i in pool.size - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = pool[i]
            pool[i] = pool[j]
            pool[j] = tmp
        }
        return pool
    }

    /** Creates a fresh 36-die shared table shoe ({1..6} x 6), Fisher-Yates shuffled with [random]. */
    fun createShuffledSharedPool(random: SecureRandom = SecureRandom()): MutableList<Int> {
        val pool = ArrayList<Int>(SHARED_POOL_SIZE)
        repeat(SHARED_POOL_COPIES_PER_FACE) {
            for (face in 1..6) {
                pool.add(face)
            }
        }
        for (i in pool.size - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = pool[i]
            pool[i] = pool[j]
            pool[j] = tmp
        }
        return pool
    }

    /**
     * Draws an independent cryptographically secure roll in `1..6`.
     * Strictly board-blind. Honors [forcedBlockedFace] only when provided by the caller.
     */
    fun drawClassicPureRoll(
        recentRolls: List<Int> = emptyList(),
        forcedBlockedFace: Int? = null,
        applyAntiTriple: Boolean = false,
        random: SecureRandom = SecureRandom()
    ): Pair<Int, List<Int>> {
        val cleanRecent = recentRolls.filter { it in 1..6 }.takeLast(RECENT_HISTORY_LIMIT)
        val blockedFace = if (applyAntiTriple || forcedBlockedFace != null) {
            resolveBlockedFace(cleanRecent, forcedBlockedFace)
        } else {
            null
        }
        val rolled = if (blockedFace != null) {
            val allowed = (1..6).filter { it != blockedFace }
            allowed[random.nextInt(allowed.size)]
        } else {
            random.nextInt(6) + 1
        }
        val nextRecent = (cleanRecent + rolled).takeLast(RECENT_HISTORY_LIMIT)
        return rolled to nextRecent
    }

    /**
     * Draws from a shared 36-die table shoe ({1..6} x 6), refilling at `<= 8` remaining.
     * Strictly board-blind: zero inspection of seat, player identity, or board state.
     */
    fun drawSharedPoolRoll(
        sharedPool: List<Int>,
        recentRolls: List<Int> = emptyList(),
        forcedBlockedFace: Int? = null,
        random: SecureRandom = SecureRandom()
    ): Triple<Int, List<Int>, List<Int>> {
        val cleanPool = sharedPool.filter { it in 1..6 }
        val cleanRecent = recentRolls.filter { it in 1..6 }.takeLast(RECENT_HISTORY_LIMIT)

        val pool: MutableList<Int> = if (cleanPool.size <= SHARED_POOL_REFILL_THRESHOLD) {
            createShuffledSharedPool(random)
        } else {
            cleanPool.toMutableList()
        }

        val blockedFace = resolveBlockedFace(cleanRecent, forcedBlockedFace)
        if (blockedFace != null && pool[0] == blockedFace) {
            val swapCandidates = (1 until pool.size).filter { pool[it] != blockedFace }
            if (swapCandidates.isNotEmpty()) {
                val swapIdx = swapCandidates[random.nextInt(swapCandidates.size)]
                val tmp = pool[0]
                pool[0] = pool[swapIdx]
                pool[swapIdx] = tmp
            }
        }

        val rolled = pool.removeAt(0)
        val nextRecent = (cleanRecent + rolled).takeLast(RECENT_HISTORY_LIMIT)
        return Triple(rolled, pool, nextRecent)
    }

    /**
     * Draws the next fair die face in `1..6` using ONLY [bag], optional [forcedBlockedFace],
     * and [random].
     *
     * Rules:
     * 1. Refill: Whenever `bag.remaining.size <= 4` (before drawing), discard stale tail and
     *    create a fresh 18-die shoe (`1..6` x 3) shuffled via Fisher-Yates with [SecureRandom].
     * 2. Symmetric anti-triple block:
     *    - `blockedFace` = [forcedBlockedFace] if in `1..6`,
     *    - else `bag.recentRolls[0]` if `bag.recentRolls.size == 2 && bag.recentRolls[0] == bag.recentRolls[1]`,
     *    - else `null`.
     * 3. Uniform random swap guarantee: if `blockedFace != null && pool[0] == blockedFace`, swap
     *    `pool[0]` with a uniformly random index `i > 0` where `pool[i] != blockedFace` so the
     *    deferred face does not clump at the front of the shoe on the very next roll.
     * 4. Pop index 0 and update `recentRolls = (bag.recentRolls + rolled).takeLast(2)`.
     */
    fun drawNextRoll(
        bag: PlayerDiceBag,
        forcedBlockedFace: Int? = null,
        random: SecureRandom = SecureRandom()
    ): Pair<Int, PlayerDiceBag> {
        val cleanRemaining = bag.remaining.filter { it in 1..6 }
        val cleanRecent = bag.recentRolls.filter { it in 1..6 }.takeLast(RECENT_HISTORY_LIMIT)

        val pool: MutableList<Int> = if (cleanRemaining.size <= REFILL_THRESHOLD) {
            createShuffledShoe(random)
        } else {
            cleanRemaining.toMutableList()
        }

        val blockedFace: Int? = resolveBlockedFace(cleanRecent, forcedBlockedFace)

        if (blockedFace != null && pool[0] == blockedFace) {
            val swapCandidates = (1 until pool.size).filter { pool[it] != blockedFace }
            if (swapCandidates.isNotEmpty()) {
                val swapIdx = swapCandidates[random.nextInt(swapCandidates.size)]
                val tmp = pool[0]
                pool[0] = pool[swapIdx]
                pool[swapIdx] = tmp
            }
        }

        val rolled = pool.removeAt(0)
        val nextRecent = (cleanRecent + rolled).takeLast(RECENT_HISTORY_LIMIT)
        return rolled to PlayerDiceBag(
            remaining = pool,
            recentRolls = nextRecent
        )
    }

    /**
     * Draws a card from the player's 18-die shoe using soft per-face [faceMultipliers]
     * (indices `1..6`, default `1.0`). When all multipliers are equal, this is mathematically
     * identical to a uniform draw from the remaining shoe.
     *
     * Preserves shoe-level variance damping (drawing a boosted face removes one copy from the
     * shoe, naturally softening immediate repeats) and symmetric anti-triple blocking.
     * If [urgentFaces] is non-empty and none of the eligible urgent faces remain in a shoe with
     * `size <= urgentRefillThreshold`, refills a fresh balanced 18-die shoe first.
     */
    fun drawWeightedFromShoe(
        bag: PlayerDiceBag,
        faceMultipliers: DoubleArray,
        forcedBlockedFace: Int? = null,
        urgentFaces: Set<Int> = emptySet(),
        urgentRefillThreshold: Int = 12,
        nextInt: (Int) -> Int,
        nextDouble: () -> Double
    ): Pair<Int, PlayerDiceBag> {
        val cleanRemaining = bag.remaining.filter { it in 1..6 }
        val cleanRecent = bag.recentRolls.filter { it in 1..6 }.takeLast(RECENT_HISTORY_LIMIT)
        val blockedFace: Int? = resolveBlockedFace(cleanRecent, forcedBlockedFace)

        val eligibleUrgent = urgentFaces.filter { it in 1..6 && it != blockedFace }
        val needsUrgentRefill = eligibleUrgent.isNotEmpty() &&
            cleanRemaining.size <= urgentRefillThreshold &&
            cleanRemaining.none { it in eligibleUrgent }

        val pool: MutableList<Int> = if (cleanRemaining.size <= REFILL_THRESHOLD || needsUrgentRefill) {
            createShuffledShoeWith(nextInt)
        } else {
            cleanRemaining.toMutableList()
        }

        val eligibleIndices = pool.indices.filter { pool[it] != blockedFace }
            .ifEmpty { pool.indices.toList() }

        var totalWeight = 0.0
        val weights = DoubleArray(eligibleIndices.size)
        for (k in eligibleIndices.indices) {
            val face = pool[eligibleIndices[k]]
            val w = faceMultipliers.getOrElse(face) { 1.0 }
                .takeIf { it.isFinite() && it > 0.0 } ?: 1.0
            weights[k] = w
            totalWeight += w
        }

        val chosenIdx = if (totalWeight <= 0.0 || !totalWeight.isFinite()) {
            eligibleIndices[nextInt(eligibleIndices.size)]
        } else {
            val target = nextDouble().coerceIn(0.0, 0.999999999999) * totalWeight
            var acc = 0.0
            var picked = eligibleIndices.last()
            for (k in eligibleIndices.indices) {
                acc += weights[k]
                if (target <= acc) {
                    picked = eligibleIndices[k]
                    break
                }
            }
            picked
        }

        val rolled = pool.removeAt(chosenIdx)
        val nextRecent = (cleanRecent + rolled).takeLast(RECENT_HISTORY_LIMIT)
        return rolled to PlayerDiceBag(
            remaining = pool,
            recentRolls = nextRecent
        )
    }

    /**
     * Creates a fresh 18-die shoe shuffled with an arbitrary unbiased [nextInt] source.
     */
    fun createShuffledShoeWith(nextInt: (Int) -> Int): MutableList<Int> {
        val pool = ArrayList<Int>(SHOE_SIZE)
        repeat(COPIES_PER_FACE) {
            for (face in 1..6) {
                pool.add(face)
            }
        }
        for (i in pool.size - 1 downTo 1) {
            val j = nextInt(i + 1)
            val tmp = pool[i]
            pool[i] = pool[j]
            pool[j] = tmp
        }
        return pool
    }

    internal fun resolveBlockedFace(
        cleanRecent: List<Int>,
        forcedBlockedFace: Int?
    ): Int? = when {
        forcedBlockedFace != null && forcedBlockedFace in 1..6 -> forcedBlockedFace
        cleanRecent.size == RECENT_HISTORY_LIMIT && cleanRecent[0] == cleanRecent[1] -> cleanRecent[0]
        else -> null
    }

    /**
     * Draws a strictly board-blind roll honoring [rules.diceMode] and [rules.tripleSixRule].
     * Zero board, seat, host, bot, token, or leader inspection exists here.
     */
    fun rollForRules(
        rngState: LudoRngState,
        key: String,
        rules: LudoRulesConfig,
        forcedBlockedFace: Int? = null,
        random: SecureRandom = SecureRandom()
    ): Pair<Int, LudoRngState> {
        val effectiveBlocked = if (rules.tripleSixRule == TripleSixRule.FORFEIT_TURN) {
            null
        } else {
            forcedBlockedFace
        }
        return when (rules.diceMode) {
            DiceMode.BALANCED_SHOE -> rollForPlayerBag(
                rngState = rngState,
                key = key,
                forcedBlockedFace = effectiveBlocked,
                random = random
            )
            DiceMode.CLASSIC_PURE -> {
                val prevRecent = rngState.recentRolls[key].orEmpty().takeLast(RECENT_HISTORY_LIMIT)
                val (rolled, nextRecent) = drawClassicPureRoll(
                    recentRolls = prevRecent,
                    forcedBlockedFace = effectiveBlocked,
                    applyAntiTriple = rules.tripleSixRule == TripleSixRule.BANNED,
                    random = random
                )
                val nextBag = PlayerDiceBag(
                    remaining = rngState.bags[key].orEmpty(),
                    recentRolls = nextRecent
                )
                rolled to updateRngStateAfterDraw(rngState, key, rolled, nextBag)
            }
            DiceMode.SHARED_POOL -> {
                val prevRecent = rngState.recentRolls[key].orEmpty().takeLast(RECENT_HISTORY_LIMIT)
                val (rolled, nextPool, nextRecent) = drawSharedPoolRoll(
                    sharedPool = rngState.sharedPool,
                    recentRolls = prevRecent,
                    forcedBlockedFace = effectiveBlocked,
                    random = random
                )
                val nextBag = PlayerDiceBag(
                    remaining = rngState.bags[key].orEmpty(),
                    recentRolls = nextRecent
                )
                val updated = updateRngStateAfterDraw(rngState, key, rolled, nextBag)
                rolled to updated.copy(sharedPool = nextPool)
            }
        }
    }

    /**
     * Draws a roll strictly from the active player's shoe stored in [rngState] under [key],
     * updating ONLY that player's bag & last-2 roll history (plus write-only telemetry counters
     * that are never read back by the RNG).
     */
    fun rollForPlayerBag(
        rngState: LudoRngState,
        key: String,
        forcedBlockedFace: Int? = null,
        random: SecureRandom = SecureRandom()
    ): Pair<Int, LudoRngState> {
        val currentBag = PlayerDiceBag(
            remaining = rngState.bags[key].orEmpty(),
            recentRolls = rngState.recentRolls[key].orEmpty().takeLast(RECENT_HISTORY_LIMIT)
        )
        val (rolled, nextBag) = drawNextRoll(
            bag = currentBag,
            forcedBlockedFace = forcedBlockedFace,
            random = random
        )
        return rolled to updateRngStateAfterDraw(rngState, key, rolled, nextBag)
    }

    /**
     * Draws a soft-weighted roll from the active player's 18-die shoe and updates [rngState].
     */
    fun rollWeightedForPlayerBag(
        rngState: LudoRngState,
        key: String,
        faceMultipliers: DoubleArray,
        forcedBlockedFace: Int? = null,
        urgentFaces: Set<Int> = emptySet(),
        nextInt: (Int) -> Int,
        nextDouble: () -> Double
    ): Pair<Int, LudoRngState> {
        val currentBag = PlayerDiceBag(
            remaining = rngState.bags[key].orEmpty(),
            recentRolls = rngState.recentRolls[key].orEmpty().takeLast(RECENT_HISTORY_LIMIT)
        )
        val (rolled, nextBag) = drawWeightedFromShoe(
            bag = currentBag,
            faceMultipliers = faceMultipliers,
            forcedBlockedFace = forcedBlockedFace,
            urgentFaces = urgentFaces,
            nextInt = nextInt,
            nextDouble = nextDouble
        )
        return rolled to updateRngStateAfterDraw(rngState, key, rolled, nextBag)
    }

    internal fun updateRngStateAfterDraw(
        rngState: LudoRngState,
        key: String,
        rolled: Int,
        nextBag: PlayerDiceBag
    ): LudoRngState {
        val nextPlayerCount = (rngState.playerRollCount[key] ?: 0) + 1
        val nextSixCount = if (rolled == 6) {
            rngState.sixCount + (key to ((rngState.sixCount[key] ?: 0) + 1))
        } else {
            rngState.sixCount
        }
        val nextRollsSinceSix = if (rolled == 6) {
            0
        } else {
            (rngState.rollsSinceSix[key] ?: 0) + 1
        }
        return rngState.copy(
            bags = rngState.bags + (key to nextBag.remaining),
            recentRolls = rngState.recentRolls + (key to nextBag.recentRolls),
            rollsSinceSix = rngState.rollsSinceSix + (key to nextRollsSinceSix),
            totalMatchRolls = rngState.totalMatchRolls + 1,
            playerRollCount = rngState.playerRollCount + (key to nextPlayerCount),
            sixCount = nextSixCount
        )
    }

    /**
     * Picks a uniformly random starting seat from [activeSeats] via [SecureRandom]
     * to eliminate Seat 0 / Host first-player bias.
     */
    fun pickRandomStartingSeat(
        activeSeats: List<Int>,
        random: SecureRandom = SecureRandom()
    ): Int {
        if (activeSeats.isEmpty()) return 0
        return activeSeats[random.nextInt(activeSeats.size)]
    }
}
