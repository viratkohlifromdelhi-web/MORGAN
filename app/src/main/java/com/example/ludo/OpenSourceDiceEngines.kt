package com.example.ludo

import android.util.Log
import androidx.compose.runtime.Immutable
import com.example.data.FirebaseProvider
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom
import kotlin.math.exp
import kotlin.math.ln

/**
 * Super Admin selectable realistic Ludo dice engines when the Enhanced Engine switch is ON.
 * When the switch is OFF (default), [DirectorLudoDiceEngine] continues running untouched.
 */
enum class LudoDiceEngineMode(
    val wire: String,
    val label: String,
    val description: String
) {
    PLOT_TWIST_REALISTIC(
        wire = "PLOT_TWIST_REALISTIC",
        label = "Plot-Twist Realistic",
        description = "Asymmetric 24-face jittered deck + multi-piece pacing + warm Boltzmann twists (comeback off in 51..55 endgame)."
    ),
    FAIR_DICE_DECK(
        wire = "FAIR_DICE_DECK",
        label = "Fair Dice Deck",
        description = "Pure per-player 24-face jittered deck (reshuffled at random 6–11 cards) + anti-softlock caps only."
    ),
    PURE_XOSHIRO(
        wire = "PURE_XOSHIRO",
        label = "Pure Xoshiro256++",
        description = "Unbiased Xoshiro256++ raw RNG control mode with zero artificial nudges (authentic 3-sixes burn only)."
    );

    companion object {
        fun fromWire(raw: String?): LudoDiceEngineMode =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) }
                ?: PLOT_TWIST_REALISTIC
    }
}

@Immutable
data class LudoDiceEngineConfig(
    val enabled: Boolean = false,
    val engineMode: LudoDiceEngineMode = LudoDiceEngineMode.PLOT_TWIST_REALISTIC,
    val updatedAt: Long = 0L,
    val updatedBy: String = ""
)

/**
 * Sebastiano Vigna's SplitMix64 (public domain) — canonical 64-bit state seeder for Xoshiro256++.
 */
class SplitMix64(seed: Long) {
    private var state: Long = seed

    fun nextLong(): Long {
        state += -7046029254386353131L // 0x9E3779B97F4A7C15
        var z = state
        z = (z xor (z ushr 30)) * -4658895280553007687L // 0xBF58476D1CE4E5B9
        z = (z xor (z ushr 27)) * -7723592293110705685L // 0x94D049BB133111EB
        return z xor (z ushr 31)
    }
}

/**
 * David Blackman & Sebastiano Vigna's Xoshiro256++ 1.0 (public domain) —
 * fast, statistically clean 256-bit all-purpose PRNG passing BigCrush/PractRand.
 */
class Xoshiro256PlusPlus(seed: Long = defaultSeed()) {
    private var s0: Long
    private var s1: Long
    private var s2: Long
    private var s3: Long

    init {
        val seeder = SplitMix64(seed)
        s0 = seeder.nextLong()
        s1 = seeder.nextLong()
        s2 = seeder.nextLong()
        s3 = seeder.nextLong()
        if ((s0 or s1 or s2 or s3) == 0L) {
            s0 = -7046029254386353131L
        }
    }

    fun nextLong(): Long {
        val result = java.lang.Long.rotateLeft(s0 + s3, 23) + s0
        val t = s1 shl 17
        s2 = s2 xor s0
        s3 = s3 xor s1
        s1 = s1 xor s2
        s0 = s0 xor s3
        s2 = s2 xor t
        s3 = java.lang.Long.rotateLeft(s3, 45)
        return result
    }

    /** Uniform double in [0.0, 1.0) using the top 53 high-quality bits. */
    fun nextDouble(): Double = (nextLong() ushr 11).toDouble() * DOUBLE_UNIT

    /** Unbiased integer in [0, bound) via rejection sampling (zero modulo bias). */
    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive: $bound" }
        val limit = Int.MAX_VALUE - (Int.MAX_VALUE % bound)
        while (true) {
            val bits = (nextLong() ushr 33).toInt()
            if (bits < limit) return bits % bound
        }
    }

    /** Uniform unbiased die face in 1..6. */
    fun nextDieFace(): Int = nextInt(6) + 1

    /** Unbiased Fisher–Yates in-place shuffle. */
    fun shuffle(list: MutableList<Int>) {
        for (i in list.size - 1 downTo 1) {
            val j = nextInt(i + 1)
            val tmp = list[i]
            list[i] = list[j]
            list[j] = tmp
        }
    }

    companion object {
        private const val DOUBLE_UNIT = 1.0 / (1L shl 53).toDouble()
        private val secureRandom = SecureRandom()

        fun defaultSeed(): Long = secureRandom.nextLong() xor System.nanoTime()
    }
}

/**
 * De-synchronized 24-Face Fair Dice Deck:
 * 4 copies of each face (`1..6`), shuffled via [Xoshiro256PlusPlus], with a per-player
 * randomized early reshuffle threshold (`reshuffleAt` in `6..11`) stored in `rngState` so
 * players naturally diverge in tempo instead of mirroring identical deck boundaries.
 */
object FairDiceDeckEngine {
    const val DECK_COPIES_PER_FACE = 4
    const val RESHUFFLE_MIN = 6
    const val RESHUFFLE_MAX = 11
    const val RESHUFFLE_THRESHOLD = 7

    fun nextReshuffleThreshold(rng: Xoshiro256PlusPlus): Int =
        RESHUFFLE_MIN + rng.nextInt(RESHUFFLE_MAX - RESHUFFLE_MIN + 1)

    fun createShuffledDeck(rng: Xoshiro256PlusPlus): MutableList<Int> {
        val deck = ArrayList<Int>(DECK_COPIES_PER_FACE * 6)
        repeat(DECK_COPIES_PER_FACE) {
            for (face in 1..6) deck.add(face)
        }
        rng.shuffle(deck)
        return deck
    }

    fun ensureDeckWithThreshold(
        existing: List<Int>?,
        existingThreshold: Int?,
        rng: Xoshiro256PlusPlus
    ): Pair<MutableList<Int>, Int> {
        val valid = existing?.filter { it in 1..6 }.orEmpty()
        val threshold = existingThreshold?.takeIf { it in RESHUFFLE_MIN..RESHUFFLE_MAX }
            ?: nextReshuffleThreshold(rng)
        return if (valid.size <= threshold) {
            createShuffledDeck(rng) to nextReshuffleThreshold(rng)
        } else {
            valid.toMutableList() to threshold
        }
    }

    fun finalizeDeckAfterDraw(
        deck: MutableList<Int>,
        threshold: Int,
        rng: Xoshiro256PlusPlus
    ): Pair<List<Int>, Int> {
        return if (deck.size <= threshold) {
            createShuffledDeck(rng).toList() to nextReshuffleThreshold(rng)
        } else {
            deck.toList() to threshold
        }
    }

    fun ensureDeck(existing: List<Int>?, rng: Xoshiro256PlusPlus): MutableList<Int> =
        ensureDeckWithThreshold(existing, RESHUFFLE_THRESHOLD, rng).first

    /**
     * Smooth face prior in index 1..6 derived from the remaining 24-face deck
     * (85% remaining-deck proportion + 15% uniform prior so no face ever drops to 0.0).
     */
    fun smoothDeckPriors(deck: List<Int>): DoubleArray {
        val counts = IntArray(7)
        deck.forEach { if (it in 1..6) counts[it]++ }
        val total = deck.size.coerceAtLeast(1).toDouble()
        val priors = DoubleArray(7)
        for (d in 1..6) {
            priors[d] = 0.85 * (counts[d].toDouble() / total) + 0.15 * (1.0 / 6.0)
        }
        return priors
    }

    fun roll(
        game: LudoGameState,
        uid: String,
        rng: Xoshiro256PlusPlus = Xoshiro256PlusPlus()
    ): DirectorLudoDiceEngine.DirectorRollResult {
        val key = uid.ifBlank { "player" }
        val forcedBlockedFace = if (game.consecutiveSixes >= 2) 6 else null
        val cleanRecent = game.rngState.recentRolls[key].orEmpty()
            .filter { it in 1..6 }
            .takeLast(LudoDiceRng.RECENT_HISTORY_LIMIT)
        val blockedFace = LudoDiceRng.resolveBlockedFace(cleanRecent, forcedBlockedFace)

        val (deck, threshold) = ensureDeckWithThreshold(
            existing = game.rngState.bags[key],
            existingThreshold = game.rngState.reshuffleAt[key],
            rng = rng
        )
        if (blockedFace != null && deck[0] == blockedFace) {
            val swapCandidates = (1 until deck.size).filter { deck[it] != blockedFace }
            if (swapCandidates.isNotEmpty()) {
                val swapIdx = swapCandidates[rng.nextInt(swapCandidates.size)]
                val tmp = deck[0]
                deck[0] = deck[swapIdx]
                deck[swapIdx] = tmp
            }
        }
        val face = deck.removeAt(0)
        val (finalDeck, nextThreshold) = finalizeDeckAfterDraw(deck, threshold, rng)
        val nextRecent = (cleanRecent + face).takeLast(LudoDiceRng.RECENT_HISTORY_LIMIT)
        val nextRng = LudoDiceRng.updateRngStateAfterDraw(
            rngState = game.rngState,
            key = key,
            rolled = face,
            nextBag = PlayerDiceBag(remaining = finalDeck, recentRolls = nextRecent)
        ).let { updated ->
            updated.copy(reshuffleAt = updated.reshuffleAt + (key to nextThreshold))
        }
        return DirectorLudoDiceEngine.DirectorRollResult(
            dice = face,
            nextRngState = nextRng,
            flavorTag = if (face == 6) "SIX" else ""
        )
    }
}

/**
 * Pure unbiased [Xoshiro256PlusPlus] control engine with zero artificial nudges.
 * Only enforces `forcedBlockedFace = 6` after `6 -> 6` so triple-6 forfeit stays prevented.
 */
object PureXoshiroDiceEngine {
    fun roll(
        game: LudoGameState,
        uid: String,
        rng: Xoshiro256PlusPlus = Xoshiro256PlusPlus()
    ): DirectorLudoDiceEngine.DirectorRollResult {
        val key = uid.ifBlank { "player" }
        val face = if (game.consecutiveSixes >= 2) {
            rng.nextInt(5) + 1
        } else {
            rng.nextDieFace()
        }
        val cleanRecent = game.rngState.recentRolls[key].orEmpty()
            .filter { it in 1..6 }
            .takeLast(LudoDiceRng.RECENT_HISTORY_LIMIT)
        val nextRecent = (cleanRecent + face).takeLast(LudoDiceRng.RECENT_HISTORY_LIMIT)
        val nextRng = LudoDiceRng.updateRngStateAfterDraw(
            rngState = game.rngState,
            key = key,
            rolled = face,
            nextBag = PlayerDiceBag(
                remaining = game.rngState.bags[key].orEmpty(),
                recentRolls = nextRecent
            )
        )
        return DirectorLudoDiceEngine.DirectorRollResult(
            dice = face,
            nextRngState = nextRng,
            flavorTag = if (face == 6) "SIX" else ""
        )
    }
}

/**
 * Boltzmann / Gibbs Softmax probabilistic sampler with warm temperature and bounded simplex clamp:
 * `score[d] = ln(baseProbs[d]) + (utility[d] / temperature)`
 * Softmax keeps every face meaningfully possible and prevents deterministic "rigged" streaks.
 */
object BoltzmannSoftmaxSampler {
    fun computeProbabilities(
        baseProbs: DoubleArray,
        utility: DoubleArray,
        temperature: Double = 2.1,
        floor: Double = 0.09,
        ceiling: Double = 0.31,
        relaxedSixCeiling: Double = 0.31
    ): DoubleArray {
        val safeTemp = temperature.coerceAtLeast(0.5)
        val scores = DoubleArray(7)
        var maxScore = Double.NEGATIVE_INFINITY
        for (d in 1..6) {
            val base = baseProbs.getOrElse(d) { 1.0 / 6.0 }.coerceAtLeast(1e-6)
            val u = utility.getOrElse(d) { 0.0 }
            val s = ln(base) + (u / safeTemp)
            scores[d] = s
            if (s > maxScore) maxScore = s
        }

        val probs = DoubleArray(7)
        var sum = 0.0
        for (d in 1..6) {
            val e = exp(scores[d] - maxScore)
            probs[d] = e
            sum += e
        }
        if (sum <= 0.0 || !sum.isFinite()) {
            for (d in 1..6) probs[d] = 1.0 / 6.0
        } else {
            for (d in 1..6) probs[d] /= sum
        }

        // Iterative bounded simplex projection so every face honors [floor, ceiling(d)] and sums to 1.0.
        val caps = DoubleArray(7) { d -> if (d == 6) relaxedSixCeiling else ceiling }
        repeat(16) {
            var fixedSum = 0.0
            var freeSum = 0.0
            val locked = BooleanArray(7)
            for (d in 1..6) {
                when {
                    probs[d] <= floor -> {
                        probs[d] = floor
                        locked[d] = true
                        fixedSum += floor
                    }
                    probs[d] >= caps[d] -> {
                        probs[d] = caps[d]
                        locked[d] = true
                        fixedSum += caps[d]
                    }
                    else -> freeSum += probs[d]
                }
            }
            val remaining = (1.0 - fixedSum).coerceAtLeast(0.0)
            if (freeSum <= 1e-9) return probs
            val scale = remaining / freeSum
            var violated = false
            for (d in 1..6) {
                if (!locked[d]) {
                    val next = probs[d] * scale
                    probs[d] = next
                    if (next < floor - 1e-6 || next > caps[d] + 1e-6) {
                        violated = true
                    }
                }
            }
            if (!violated) return probs
        }

        // Final normalization safeguard
        var finalSum = 0.0
        for (d in 1..6) {
            probs[d] = probs[d].coerceIn(floor, caps[d])
            finalSum += probs[d]
        }
        if (finalSum > 0.0) {
            for (d in 1..6) probs[d] /= finalSum
        }
        return probs
    }

    fun sampleFace(probs: DoubleArray, rng: Xoshiro256PlusPlus): Int {
        val target = rng.nextDouble()
        var cumulative = 0.0
        for (d in 1..6) {
            cumulative += probs.getOrElse(d) { 1.0 / 6.0 }
            if (target <= cumulative) return d
        }
        return 6
    }
}

/**
 * Real-time RTDB-backed router for the Super Admin Ludo Dice Engine switch
 * (`adminOverrides/ludoDiceEngine`).
 *
 * - Defaults safely to `enabled = false`, delegating 100% untouched to [DirectorLudoDiceEngine].
 * - When `enabled = true`, routes live to [PlotTwistLudoDiceEngine], [FairDiceDeckEngine],
 *   or [PureXoshiroDiceEngine] across both online RTDB rooms and local Solo/Sandbox mode.
 */
object LudoDiceEngineRouter {
    private const val TAG = "LudoDiceEngineRouter"
    const val RTDB_ROOT_NODE = "adminOverrides"
    const val RTDB_ENGINE_CHILD = "ludoDiceEngine"

    private val _config = MutableStateFlow(LudoDiceEngineConfig())
    val config: StateFlow<LudoDiceEngineConfig> = _config.asStateFlow()

    @Volatile
    private var listenerAttached = false

    fun ensureLiveConfigSync() {
        if (listenerAttached) return
        synchronized(this) {
            if (listenerAttached) return
            val db = FirebaseProvider.getRealtimeDatabase().getOrNull() ?: return
            val ref = db.getReference(RTDB_ROOT_NODE).child(RTDB_ENGINE_CHILD)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    _config.value = parseConfig(snapshot)
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "adminOverrides/ludoDiceEngine listener cancelled: ${error.message}")
                    listenerAttached = false
                }
            }
            ref.addValueEventListener(listener)
            listenerAttached = true
        }
    }

    fun parseConfig(snapshot: DataSnapshot?): LudoDiceEngineConfig {
        if (snapshot == null || !snapshot.exists()) return LudoDiceEngineConfig()
        val enabled = when (val raw = snapshot.child("enabled").value) {
            is Boolean -> raw
            is String -> raw.equals("true", ignoreCase = true)
            is Number -> raw.toInt() != 0
            else -> false
        }
        val modeWire = snapshot.child("engineMode").value?.toString()
        val updatedAt = (snapshot.child("updatedAt").value as? Number)?.toLong() ?: 0L
        val updatedBy = snapshot.child("updatedBy").value?.toString().orEmpty()
        return LudoDiceEngineConfig(
            enabled = enabled,
            engineMode = LudoDiceEngineMode.fromWire(modeWire),
            updatedAt = updatedAt,
            updatedBy = updatedBy
        )
    }

    fun rollDice(
        game: LudoGameState,
        seat: Int,
        uid: String,
        activeSeats: List<Int>,
        activeUids: List<String> = emptyList(),
        tokensToWin: Int = 4,
        shieldedSeats: Set<Int> = emptySet(),
        isSixPlayer: Boolean = false
    ): DirectorLudoDiceEngine.DirectorRollResult {
        ensureLiveConfigSync()
        return rollDiceWithConfig(
            cfg = _config.value,
            game = game,
            seat = seat,
            uid = uid,
            activeSeats = activeSeats,
            activeUids = activeUids,
            tokensToWin = tokensToWin,
            shieldedSeats = shieldedSeats,
            isSixPlayer = isSixPlayer
        )
    }

    /**
     * Pure deterministic/testable entry point used by both live gameplay and JVM unit simulations.
     */
    fun rollDiceWithConfig(
        cfg: LudoDiceEngineConfig,
        game: LudoGameState,
        seat: Int,
        uid: String,
        activeSeats: List<Int>,
        activeUids: List<String> = emptyList(),
        tokensToWin: Int = 4,
        shieldedSeats: Set<Int> = emptySet(),
        rng: Xoshiro256PlusPlus = Xoshiro256PlusPlus(),
        isSixPlayer: Boolean = false
    ): DirectorLudoDiceEngine.DirectorRollResult {
        val key = uid.ifBlank { "seat_$seat" }
        val bigBoard = isSixPlayer || activeSeats.distinct().size >= 5
        val resolvedUids = if (activeUids.isNotEmpty()) activeUids else activeSeats.map { "seat_$it" }

        val (rawResult, profile, alreadyPaced) = if (!cfg.enabled) {
            Triple(
                DirectorLudoDiceEngine.rollDiceDeterministic(
                    game = game,
                    seat = seat,
                    uid = key,
                    activeSeats = activeSeats,
                    activeUids = resolvedUids,
                    shieldedSeats = shieldedSeats,
                    xoshiro = rng,
                    isSixPlayer = bigBoard
                ),
                LudoUniversalFairnessGuard.GuardrailProfile.FULL_ORGANIC,
                true
            )
        } else {
            when (cfg.engineMode) {
                LudoDiceEngineMode.PLOT_TWIST_REALISTIC -> Triple(
                    PlotTwistLudoDiceEngine.rollDice(
                        game = game,
                        seat = seat,
                        uid = key,
                        activeSeats = activeSeats,
                        activeUids = resolvedUids,
                        tokensToWin = tokensToWin,
                        shieldedSeats = shieldedSeats,
                        rng = rng,
                        isSixPlayer = bigBoard
                    ),
                    LudoUniversalFairnessGuard.GuardrailProfile.FULL_ORGANIC,
                    true
                )
                LudoDiceEngineMode.FAIR_DICE_DECK -> Triple(
                    FairDiceDeckEngine.roll(
                        game = game,
                        uid = key,
                        rng = rng
                    ),
                    LudoUniversalFairnessGuard.GuardrailProfile.ANTI_SOFTLOCK_ONLY,
                    false
                )
                LudoDiceEngineMode.PURE_XOSHIRO -> Triple(
                    PureXoshiroDiceEngine.roll(
                        game = game,
                        uid = key,
                        rng = rng
                    ),
                    LudoUniversalFairnessGuard.GuardrailProfile.NONE,
                    false
                )
            }
        }

        return LudoUniversalFairnessGuard.applyGuardrailsInternal(
            baseResult = rawResult,
            preRollGame = game,
            seat = seat,
            uid = key,
            activeSeats = activeSeats,
            activeUids = resolvedUids,
            profile = profile,
            rng = rng,
            isSixPlayer = bigBoard,
            alreadyPaced = alreadyPaced
        )
    }

    fun onMoveResolved(
        rngState: LudoRngState,
        uid: String,
        captured: Boolean,
        landedSafeStar: Boolean,
        reachedHome: Boolean,
        unlockedTokenIdx: Int? = null,
        victimUid: String? = null,
        victimOldStep: Int = -1,
        movedOffSafeStar: Boolean = false
    ): LudoRngState {
        // Normal rolls start config sync. Resolving a local forced move needs no network.
        val cfg = _config.value
        if (!cfg.enabled) {
            return LudoPacingEvaluator.updatePostMoveTelemetry(
                rngState = rngState,
                uid = uid,
                captured = captured,
                landedSafeStar = landedSafeStar,
                reachedHome = reachedHome,
                unlockedTokenIdx = unlockedTokenIdx,
                movedOffSafeStar = movedOffSafeStar
            )
        }
        return when (cfg.engineMode) {
            LudoDiceEngineMode.PLOT_TWIST_REALISTIC -> PlotTwistLudoDiceEngine.onMoveResolved(
                rngState = rngState,
                uid = uid,
                captured = captured,
                landedSafeStar = landedSafeStar,
                reachedHome = reachedHome,
                unlockedTokenIdx = unlockedTokenIdx,
                victimUid = victimUid,
                victimOldStep = victimOldStep,
                movedOffSafeStar = movedOffSafeStar
            )
            LudoDiceEngineMode.FAIR_DICE_DECK,
            LudoDiceEngineMode.PURE_XOSHIRO -> {
                val nextUnlocked = if (unlockedTokenIdx != null) {
                    rngState.lastUnlockedToken + (uid to unlockedTokenIdx)
                } else {
                    rngState.lastUnlockedToken
                }
                rngState.copy(lastUnlockedToken = nextUnlocked)
            }
        }
    }
}
