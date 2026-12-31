package com.example.ludo

import java.security.SecureRandom

data class PlayerDiceBag(
    val remaining: List<Int> = emptyList(),
    val recentRolls: List<Int> = emptyList()
)

/**
 * Strictly board-blind, cryptographically shuffled 18-die shoe RNG with symmetric anti-triple
 * protection (`6 -> 6 -> 6` and `1,1,1`..`5,5,5` impossible). Exact parity with Android.
 */
object LudoDiceRng {

    const val COPIES_PER_FACE = 3
    const val SHOE_SIZE = 6 * COPIES_PER_FACE // 18
    const val REFILL_THRESHOLD = 4
    const val RECENT_HISTORY_LIMIT = 2

    const val SHARED_POOL_COPIES_PER_FACE = 6
    const val SHARED_POOL_SIZE = 6 * SHARED_POOL_COPIES_PER_FACE // 36
    const val SHARED_POOL_REFILL_THRESHOLD = 8

    val OPENING_WARMUP_SHOE: List<Int> = listOf(6, 6, 6, 5, 5, 4, 4, 3, 3, 2, 1, 1)
    const val WARMUP_ACTIVE_PIECE_THRESHOLD = 3
    const val WARMUP_MAX_PLAYER_ROLLS = 10
    const val YARD_DROUGHT_TRIGGER = 3

    fun createShuffledWarmupShoe(random: SecureRandom = SecureRandom()): MutableList<Int> {
        val pool = ArrayList<Int>(OPENING_WARMUP_SHOE)
        for (i in pool.size - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = pool[i]; pool[i] = pool[j]; pool[j] = tmp
        }
        return pool
    }

    fun createShuffledShoe(random: SecureRandom = SecureRandom()): MutableList<Int> {
        val pool = ArrayList<Int>(SHOE_SIZE)
        repeat(COPIES_PER_FACE) {
            for (face in 1..6) pool.add(face)
        }
        for (i in pool.size - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = pool[i]; pool[i] = pool[j]; pool[j] = tmp
        }
        return pool
    }

    fun createShuffledSharedPool(random: SecureRandom = SecureRandom()): MutableList<Int> {
        val pool = ArrayList<Int>(SHARED_POOL_SIZE)
        repeat(SHARED_POOL_COPIES_PER_FACE) {
            for (face in 1..6) pool.add(face)
        }
        for (i in pool.size - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = pool[i]; pool[i] = pool[j]; pool[j] = tmp
        }
        return pool
    }

    fun drawClassicPureRoll(
        recentRolls: List<Int> = emptyList(),
        forcedBlockedFace: Int? = null,
        applyAntiTriple: Boolean = false,
        random: SecureRandom = SecureRandom()
    ): Pair<Int, List<Int>> {
        val cleanRecent = recentRolls.filter { it in 1..6 }.takeLast(RECENT_HISTORY_LIMIT)
        val blockedFace = if (applyAntiTriple || forcedBlockedFace != null) {
            resolveBlockedFace(cleanRecent, forcedBlockedFace)
        } else null
        val rolled = if (blockedFace != null) {
            val allowed = (1..6).filter { it != blockedFace }
            allowed[random.nextInt(allowed.size)]
        } else {
            random.nextInt(6) + 1
        }
        return rolled to (cleanRecent + rolled).takeLast(RECENT_HISTORY_LIMIT)
    }

    fun drawSharedPoolRoll(
        sharedPool: List<Int>,
        recentRolls: List<Int> = emptyList(),
        forcedBlockedFace: Int? = null,
        random: SecureRandom = SecureRandom()
    ): Triple<Int, List<Int>, List<Int>> {
        val cleanPool = sharedPool.filter { it in 1..6 }
        val cleanRecent = recentRolls.filter { it in 1..6 }.takeLast(RECENT_HISTORY_LIMIT)
        val pool = if (cleanPool.size <= SHARED_POOL_REFILL_THRESHOLD) {
            createShuffledSharedPool(random)
        } else {
            cleanPool.toMutableList()
        }
        val blockedFace = resolveBlockedFace(cleanRecent, forcedBlockedFace)
        if (blockedFace != null && pool[0] == blockedFace) {
            val swapCandidates = (1 until pool.size).filter { pool[it] != blockedFace }
            if (swapCandidates.isNotEmpty()) {
                val swapIdx = swapCandidates[random.nextInt(swapCandidates.size)]
                val tmp = pool[0]; pool[0] = pool[swapIdx]; pool[swapIdx] = tmp
            }
        }
        val rolled = pool.removeAt(0)
        val nextRecent = (cleanRecent + rolled).takeLast(RECENT_HISTORY_LIMIT)
        return Triple(rolled, pool, nextRecent)
    }

    fun drawNextRoll(
        bag: PlayerDiceBag,
        forcedBlockedFace: Int? = null,
        random: SecureRandom = SecureRandom()
    ): Pair<Int, PlayerDiceBag> {
        val cleanRemaining = bag.remaining.filter { it in 1..6 }
        val cleanRecent = bag.recentRolls.filter { it in 1..6 }.takeLast(RECENT_HISTORY_LIMIT)
        val pool = if (cleanRemaining.size <= REFILL_THRESHOLD) {
            createShuffledShoe(random)
        } else {
            cleanRemaining.toMutableList()
        }
        val blockedFace = resolveBlockedFace(cleanRecent, forcedBlockedFace)
        if (blockedFace != null && pool[0] == blockedFace) {
            val swapCandidates = (1 until pool.size).filter { pool[it] != blockedFace }
            if (swapCandidates.isNotEmpty()) {
                val swapIdx = swapCandidates[random.nextInt(swapCandidates.size)]
                val tmp = pool[0]; pool[0] = pool[swapIdx]; pool[swapIdx] = tmp
            }
        }
        val rolled = pool.removeAt(0)
        val nextRecent = (cleanRecent + rolled).takeLast(RECENT_HISTORY_LIMIT)
        return rolled to PlayerDiceBag(remaining = pool, recentRolls = nextRecent)
    }

    internal fun resolveBlockedFace(cleanRecent: List<Int>, forcedBlockedFace: Int?): Int? = when {
        forcedBlockedFace != null && forcedBlockedFace in 1..6 -> forcedBlockedFace
        cleanRecent.size == RECENT_HISTORY_LIMIT && cleanRecent[0] == cleanRecent[1] -> cleanRecent[0]
        else -> null
    }

    fun rollForRules(
        rngState: LudoRngState,
        key: String,
        rules: LudoRulesConfig,
        forcedBlockedFace: Int? = null,
        random: SecureRandom = SecureRandom()
    ): Pair<Int, LudoRngState> {
        val effectiveBlocked = if (rules.tripleSixRule == TripleSixRule.FORFEIT_TURN) null else forcedBlockedFace
        return when (rules.diceMode) {
            DiceMode.BALANCED_SHOE -> rollForPlayerBag(rngState, key, effectiveBlocked, random)
            DiceMode.CLASSIC_PURE -> {
                val prevRecent = rngState.recentRolls[key].orEmpty().takeLast(RECENT_HISTORY_LIMIT)
                val (rolled, nextRecent) = drawClassicPureRoll(
                    recentRolls = prevRecent,
                    forcedBlockedFace = effectiveBlocked,
                    applyAntiTriple = rules.tripleSixRule == TripleSixRule.BANNED,
                    random = random
                )
                val nextBag = PlayerDiceBag(rngState.bags[key].orEmpty(), nextRecent)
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
                val nextBag = PlayerDiceBag(rngState.bags[key].orEmpty(), nextRecent)
                val updated = updateRngStateAfterDraw(rngState, key, rolled, nextBag)
                rolled to updated.copy(sharedPool = nextPool)
            }
        }
    }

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
        val (rolled, nextBag) = drawNextRoll(currentBag, forcedBlockedFace, random)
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
        val nextRollsSinceSix = if (rolled == 6) 0 else (rngState.rollsSinceSix[key] ?: 0) + 1
        return rngState.copy(
            bags = rngState.bags + (key to nextBag.remaining),
            recentRolls = rngState.recentRolls + (key to nextBag.recentRolls),
            rollsSinceSix = rngState.rollsSinceSix + (key to nextRollsSinceSix),
            totalMatchRolls = rngState.totalMatchRolls + 1,
            playerRollCount = rngState.playerRollCount + (key to nextPlayerCount),
            sixCount = nextSixCount
        )
    }

    fun drawTwinDicePair(
        bag: PlayerDiceBag,
        forcedBlockedFace: Int? = null,
        random: SecureRandom = SecureRandom()
    ): Pair<Pair<Int, Int>, PlayerDiceBag> {
        val cleanRecent = bag.recentRolls.filter { it in 1..6 }.takeLast(RECENT_HISTORY_LIMIT)
        val initialBlocked = resolveBlockedFace(cleanRecent, forcedBlockedFace)
        val (die1, bagAfter1) = drawNextRoll(bag, initialBlocked, random)
        val secondBlocked = initialBlocked ?: resolveBlockedFace(bagAfter1.recentRolls, null)
        val (die2, bagAfter2) = drawNextRoll(bagAfter1, secondBlocked, random)
        return (die1 to die2) to bagAfter2
    }

    fun validateTacticalNudgeTarget(
        fromStep: Int,
        baseDice: Int,
        nudgeDelta: Int,
        homeStep: Int
    ): Int? {
        if (baseDice !in 1..6) return null
        if (nudgeDelta != -1 && nudgeDelta != 1) return null
        val adjusted = baseDice + nudgeDelta
        if (adjusted !in 1..6) return null
        if (fromStep < -1 || fromStep >= homeStep) return null
        if (fromStep + adjusted >= homeStep) return null
        return adjusted
    }

    fun canUseTwinDiceForFinish(
        fromStep: Int,
        chosenDie: Int,
        homeStep: Int
    ): Boolean {
        if (chosenDie !in 1..6) return false
        if (fromStep >= homeStep - 5) return false
        if (fromStep + chosenDie >= homeStep) return false
        return true
    }

    fun pickRandomStartingSeat(
        activeSeats: List<Int>,
        random: SecureRandom = SecureRandom()
    ): Int = if (activeSeats.isEmpty()) 0 else activeSeats[random.nextInt(activeSeats.size)]
}
