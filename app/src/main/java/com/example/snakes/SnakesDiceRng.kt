package com.example.snakes

import com.example.ludo.ArenaRuleset
import com.example.ludo.SnakesSpecialTileType
import com.example.ludo.SnakesWildcardOutcome
import java.security.SecureRandom

/**
 * Per-player strictly board-blind 18-die shoe state for Snakes & Ladders.
 *
 * Zero board position, seat index, host status, bot status, or leader fields exist here.
 */
data class SnakesDiceBag(
    val remaining: List<Int> = emptyList(), // shuffled multiset of {1,2,3,4,5,6} x 3
    val recentRolls: List<Int> = emptyList() // last 2 rolled values only (max size 2)
)

/**
 * Strictly board-blind, cryptographically shuffled 18-die shoe RNG and deterministic
 * special-tile / wildcard helpers for Snakes & Ladders (`DYNAMIC_ARENA` & `PURE_CLASSIC`).
 *
 * Symmetric anti-triple blocking prevents `6 -> 6 -> 6` (and `1,1,1`..`5,5,5`) while keeping
 * `6 -> 6 -> 1..5` playable. No RNG function accepts board positions, seat index, host status,
 * bot status, or leader state.
 */
object SnakesDiceRng {

    const val COPIES_PER_FACE = 3
    const val SHOE_SIZE = 6 * COPIES_PER_FACE // 18 dice: {1,2,3,4,5,6} x 3
    const val REFILL_THRESHOLD = 4            // Refill fresh shoe when remaining.size <= 4
    const val RECENT_HISTORY_LIMIT = 2        // Track only the last 2 rolled values
    const val CARD_SAFE_MARGIN = 10           // Cards & swaps forbidden at pos >= targetSquare - 10

    /** True when the selected [ruleset] enables Dynamic Arena mechanics. */
    fun isDynamicArena(ruleset: ArenaRuleset): Boolean =
        ruleset == ArenaRuleset.DYNAMIC_ARENA

    /** Creates a fresh 18-die shoe ({1..6} x 3), Fisher-Yates shuffled with [random]. */
    fun createShuffledShoe(random: SecureRandom = SecureRandom()): MutableList<Int> {
        val pool = ArrayList<Int>(SHOE_SIZE)
        repeat(COPIES_PER_FACE) {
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
     * Picks a uniformly random starting UID from [activeUids] via [SecureRandom]
     * to eliminate host / Seat-0 first-player bias.
     */
    fun pickRandomStartingUid(
        activeUids: List<String>,
        random: SecureRandom = SecureRandom()
    ): String {
        if (activeUids.isEmpty()) return ""
        return activeUids[random.nextInt(activeUids.size)]
    }

    /**
     * Draws the next fair die face in `1..6` using ONLY [bag], optional [forcedBlockedFace],
     * and [random].
     *
     * Rules:
     * 1. Refill fresh 18-die shoe (`{1..6} x 3`) whenever `bag.remaining.size <= 4`.
     * 2. Symmetric anti-triple block across `1..6` (`6 -> 6 -> 6` strictly banned; `6 -> 6 -> 1..5` playable).
     * 3. Uniform random swap when `pool[0] == blockedFace` so deferred faces never clump at index 0.
     * 4. Pop index 0 and update `recentRolls = (bag.recentRolls + rolled).takeLast(2)`.
     */
    fun drawNextRoll(
        bag: SnakesDiceBag,
        forcedBlockedFace: Int? = null,
        random: SecureRandom = SecureRandom()
    ): Pair<Int, SnakesDiceBag> {
        val cleanRemaining = bag.remaining.filter { it in 1..6 }
        val cleanRecent = bag.recentRolls.filter { it in 1..6 }.takeLast(RECENT_HISTORY_LIMIT)

        val pool: MutableList<Int> = if (cleanRemaining.size <= REFILL_THRESHOLD) {
            createShuffledShoe(random)
        } else {
            cleanRemaining.toMutableList()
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
        return rolled to SnakesDiceBag(
            remaining = pool,
            recentRolls = nextRecent
        )
    }

    /**
     * Draws 2 fair dice sequentially from the balanced 18-die shoe, honoring anti-triple
     * protection on BOTH offered dice so neither can offer a banned triple-6 (or any triple).
     */
    fun drawTwinDicePair(
        bag: SnakesDiceBag,
        forcedBlockedFace: Int? = null,
        random: SecureRandom = SecureRandom()
    ): Pair<Pair<Int, Int>, SnakesDiceBag> {
        val cleanRecent = bag.recentRolls.filter { it in 1..6 }.takeLast(RECENT_HISTORY_LIMIT)
        val initialBlocked = resolveBlockedFace(cleanRecent, forcedBlockedFace)

        val (die1, bagAfter1) = drawNextRoll(
            bag = bag,
            forcedBlockedFace = initialBlocked,
            random = random
        )
        val secondBlocked = initialBlocked ?: resolveBlockedFace(bagAfter1.recentRolls, null)
        val (die2, bagAfter2) = drawNextRoll(
            bag = bagAfter1,
            forcedBlockedFace = secondBlocked,
            random = random
        )
        return (die1 to die2) to bagAfter2
    }

    /**
     * Tactical cards and position swaps are strictly disabled in the final 10 squares
     * (`currentPos < 90` for 100-sq boards, `< 54` for Fast-64 boards).
     */
    fun canApplyCardAt(currentPos: Int, targetSquare: Int): Boolean =
        currentPos < targetSquare - CARD_SAFE_MARGIN

    /**
     * Validates a `STEP_NUDGE` adjustment (`-1` or `+1`) on [baseDice] at [currentPos].
     * Strictly forbids nudging inside the final 10 squares OR landing on / past [targetSquare].
     * Returns adjusted die in `1..6`, or `null` if invalid.
     */
    fun validateStepNudge(
        currentPos: Int,
        baseDice: Int,
        delta: Int,
        targetSquare: Int
    ): Int? {
        if (currentPos < 0 || !canApplyCardAt(currentPos, targetSquare)) return null
        if (baseDice !in 1..6) return null
        if (delta != -1 && delta != 1) return null
        val adjusted = baseDice + delta
        if (adjusted !in 1..6) return null
        if (currentPos + adjusted >= targetSquare) return null
        return adjusted
    }

    /**
     * Deterministically generates 5–6 disjoint special tiles from [roomSeed] across:
     * - Standard 100-sq boards (`targetSquare > 70`): `10..(targetSquare - 12)` (`10..88`), 6 tiles:
     *   `SPRINT_3` × 2, `FREE_SHIELD` × 1, `EXTRA_ROLL` × 1–2, `WILDCARD` × 1–2.
     * - Fast-64 boards (`targetSquare <= 70`): `8..(targetSquare - 12)` (`8..52`), 5 tiles:
     *   `SPRINT_3` × 2, `FREE_SHIELD` × 1, `EXTRA_ROLL` × 1, `WILDCARD` × 1.
     *
     * Never overlaps tile 1, [targetSquare], any ladder start/end, or any snake head/tail.
     */
    fun generateSpecialTiles(
        roomSeed: Long,
        targetSquare: Int,
        ladders: Map<Int, Int>,
        snakes: Map<Int, Int>
    ): Map<Int, SnakesSpecialTileType> {
        val isFast64 = targetSquare <= 70
        val minSq = if (isFast64) 8 else 10
        val maxSq = targetSquare - 12
        if (maxSq < minSq) return emptyMap()

        val forbidden = HashSet<Int>(ladders.size * 2 + snakes.size * 2 + 2)
        forbidden.add(1)
        forbidden.add(targetSquare)
        forbidden.addAll(ladders.keys)
        forbidden.addAll(ladders.values)
        forbidden.addAll(snakes.keys)
        forbidden.addAll(snakes.values)

        val candidates = (minSq..maxSq).filter { it !in forbidden }.toMutableList()
        if (candidates.isEmpty()) return emptyMap()

        var state = roomSeed xor (targetSquare.toLong() * -0x61c8864680b583ebL)
        fun nextLong(): Long {
            state += -0x61c8864680b583ebL
            var z = state
            z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
            z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
            return z xor (z ushr 31)
        }

        fun nextInt(bound: Int): Int {
            if (bound <= 1) return 0
            return Math.floorMod(nextLong(), bound.toLong()).toInt()
        }

        // Deterministic Fisher-Yates shuffle of all valid squares
        for (i in candidates.size - 1 downTo 1) {
            val j = nextInt(i + 1)
            val tmp = candidates[i]
            candidates[i] = candidates[j]
            candidates[j] = tmp
        }

        val deck = mutableListOf(
            SnakesSpecialTileType.SPRINT_3,
            SnakesSpecialTileType.SPRINT_3,
            SnakesSpecialTileType.FREE_SHIELD,
            SnakesSpecialTileType.EXTRA_ROLL,
            SnakesSpecialTileType.WILDCARD
        )
        if (!isFast64) {
            val bonusType = if (nextInt(2) == 0) {
                SnakesSpecialTileType.EXTRA_ROLL
            } else {
                SnakesSpecialTileType.WILDCARD
            }
            deck.add(bonusType)
        }

        val minSpacing = if (isFast64) 5 else 6
        val placed = LinkedHashMap<Int, SnakesSpecialTileType>()
        val used = HashSet<Int>()

        for (type in deck) {
            if (used.size >= candidates.size) break
            // First pass: respect spacing and avoid placing SPRINT_3 directly into a snake head
            var chosen: Int? = candidates.firstOrNull { sq ->
                sq !in used &&
                    used.all { kotlin.math.abs(sq - it) >= minSpacing } &&
                    (type != SnakesSpecialTileType.SPRINT_3 || (sq + 3) !in snakes.keys)
            }
            // Second pass: relax sprint destination check
            if (chosen == null) {
                chosen = candidates.firstOrNull { sq ->
                    sq !in used && used.all { kotlin.math.abs(sq - it) >= minSpacing }
                }
            }
            // Third pass: relax spacing completely so deck count stays exact whenever space permits
            if (chosen == null) {
                chosen = candidates.firstOrNull { sq ->
                    sq !in used &&
                        (type != SnakesSpecialTileType.SPRINT_3 || (sq + 3) !in snakes.keys)
                }
            }
            if (chosen == null) {
                chosen = candidates.firstOrNull { it !in used }
            }
            if (chosen != null) {
                used.add(chosen)
                placed[chosen] = type
            }
        }

        return placed.entries
            .sortedBy { it.key }
            .associateTo(LinkedHashMap()) { it.key to it.value }
    }

    /**
     * Deterministically selects a Wildcard comeback wheel outcome from `(roomSeed, moveSeq)`.
     * Strictly forbids [SnakesWildcardOutcome.SWAP_NEAREST_AHEAD] unless the actor is behind
     * the leader AND the leader is strictly outside the final 10 squares (`leaderPos < targetSquare - 10`).
     */
    fun rollWildcardOutcome(
        roomSeed: Long,
        moveSeq: Int,
        actorBehindLeader: Boolean,
        leaderPos: Int,
        targetSquare: Int
    ): SnakesWildcardOutcome {
        val canSwap = actorBehindLeader && canApplyCardAt(leaderPos, targetSquare)
        val pool = if (canSwap) {
            listOf(
                SnakesWildcardOutcome.SWAP_NEAREST_AHEAD,
                SnakesWildcardOutcome.ROCKET_5,
                SnakesWildcardOutcome.SHIELD_UP,
                SnakesWildcardOutcome.ALL_BACK_2
            )
        } else {
            listOf(
                SnakesWildcardOutcome.ROCKET_5,
                SnakesWildcardOutcome.SHIELD_UP,
                SnakesWildcardOutcome.ALL_BACK_2
            )
        }
        var z = roomSeed xor (moveSeq.toLong() * -0x61c8864680b583ebL) xor (targetSquare.toLong() * 0x517cc1b727220a95L)
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        z = z xor (z ushr 31)
        val idx = Math.floorMod(z, pool.size.toLong()).toInt()
        return pool[idx]
    }

    internal fun resolveBlockedFace(
        cleanRecent: List<Int>,
        forcedBlockedFace: Int?
    ): Int? = when {
        forcedBlockedFace != null && forcedBlockedFace in 1..6 -> forcedBlockedFace
        cleanRecent.size == RECENT_HISTORY_LIMIT && cleanRecent[0] == cleanRecent[1] -> cleanRecent[0]
        else -> null
    }
}
