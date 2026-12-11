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
        description = "Xoshiro256++ + 24-face fair deck + warm Boltzmann pacing. Natural cuts & safe-star saves remain organic."
    ),
    FAIR_DICE_DECK(
        wire = "FAIR_DICE_DECK",
        label = "Fair Dice Deck",
        description = "Catan-style 24-face shuffled deck (4× each face, reshuffled early at ≤7 cards). Zero board-context adjustments."
    ),
    PURE_XOSHIRO(
        wire = "PURE_XOSHIRO",
        label = "Pure Xoshiro256++",
        description = "Unbiased Blackman & Vigna Xoshiro256++ 1..6 rolls seeded via SplitMix64. Authentic triple-six burn."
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
 * Catan-style Partial-Refill 24-Face Fair Dice Deck:
 * 4 copies of each face (1..6), shuffled with [Xoshiro256PlusPlus], and reshuffled early
 * whenever `<= 7` cards remain so players can never card-count the last draws while still
 * preventing extreme mathematical droughts. Zero board-context adjustments.
 */
object FairDiceDeckEngine {
    const val DECK_COPIES_PER_FACE = 4
    const val RESHUFFLE_THRESHOLD = 7

    fun createShuffledDeck(rng: Xoshiro256PlusPlus): MutableList<Int> {
        val deck = ArrayList<Int>(DECK_COPIES_PER_FACE * 6)
        repeat(DECK_COPIES_PER_FACE) {
            for (face in 1..6) deck.add(face)
        }
        rng.shuffle(deck)
        return deck
    }

    fun ensureDeck(existing: List<Int>?, rng: Xoshiro256PlusPlus): MutableList<Int> {
        val valid = existing?.filter { it in 1..6 }.orEmpty()
        return if (valid.size <= RESHUFFLE_THRESHOLD) {
            createShuffledDeck(rng)
        } else {
            valid.toMutableList()
        }
    }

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
        val rngState = game.rngState
        val deck = ensureDeck(rngState.bags[uid], rng)
        val drawIndex = rng.nextInt(deck.size)
        val face = deck.removeAt(drawIndex)
        val storedDeck = if (deck.size <= RESHUFFLE_THRESHOLD) {
            createShuffledDeck(rng)
        } else {
            deck
        }

        val prevRollsSinceSix = rngState.rollsSinceSix[uid] ?: (game.pity[uid] ?: 0)
        val nextRollsSinceSix = if (face == 6) 0 else (prevRollsSinceSix + 1)
        val nextRecent = (rngState.recentRolls[uid].orEmpty() + face).takeLast(4)
        val nextPlayerCount = (rngState.playerRollCount[uid] ?: 0) + 1
        val nextSixCount = if (face == 6) {
            rngState.sixCount + (uid to ((rngState.sixCount[uid] ?: 0) + 1))
        } else {
            rngState.sixCount
        }

        val nextRng = rngState.copy(
            bags = rngState.bags + (uid to storedDeck),
            recentRolls = rngState.recentRolls + (uid to nextRecent),
            rollsSinceSix = rngState.rollsSinceSix + (uid to nextRollsSinceSix),
            totalMatchRolls = rngState.totalMatchRolls + 1,
            playerRollCount = rngState.playerRollCount + (uid to nextPlayerCount),
            sixCount = nextSixCount
        )
        return DirectorLudoDiceEngine.DirectorRollResult(
            dice = face,
            nextRngState = nextRng,
            flavorTag = if (face == 6) "SIX" else ""
        )
    }
}

/**
 * Pure unbiased Xoshiro256++ dice engine (1..6, zero deck/context adjustments).
 * Authentic 3-consecutive-6 turn burn is preserved natively in [LudoEngine.applyRoll].
 */
object PureXoshiroDiceEngine {
    fun roll(
        game: LudoGameState,
        uid: String,
        rng: Xoshiro256PlusPlus = Xoshiro256PlusPlus()
    ): DirectorLudoDiceEngine.DirectorRollResult {
        val rngState = game.rngState
        val face = rng.nextDieFace()
        val prevRollsSinceSix = rngState.rollsSinceSix[uid] ?: (game.pity[uid] ?: 0)
        val nextRollsSinceSix = if (face == 6) 0 else (prevRollsSinceSix + 1)
        val nextRecent = (rngState.recentRolls[uid].orEmpty() + face).takeLast(4)
        val nextPlayerCount = (rngState.playerRollCount[uid] ?: 0) + 1
        val nextSixCount = if (face == 6) {
            rngState.sixCount + (uid to ((rngState.sixCount[uid] ?: 0) + 1))
        } else {
            rngState.sixCount
        }

        val nextRng = rngState.copy(
            recentRolls = rngState.recentRolls + (uid to nextRecent),
            rollsSinceSix = rngState.rollsSinceSix + (uid to nextRollsSinceSix),
            totalMatchRolls = rngState.totalMatchRolls + 1,
            playerRollCount = rngState.playerRollCount + (uid to nextPlayerCount),
            sixCount = nextSixCount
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
        shieldedSeats: Set<Int> = emptySet()
    ): DirectorLudoDiceEngine.DirectorRollResult {
        ensureLiveConfigSync()
        val cfg = _config.value
        val baseResult = if (!cfg.enabled) {
            DirectorLudoDiceEngine.rollDice(
                game = game,
                seat = seat,
                uid = uid,
                activeSeats = activeSeats,
                tokensToWin = tokensToWin,
                shieldedSeats = shieldedSeats
            )
        } else {
            when (cfg.engineMode) {
                LudoDiceEngineMode.PLOT_TWIST_REALISTIC -> PlotTwistLudoDiceEngine.rollDice(
                    game = game,
                    seat = seat,
                    uid = uid,
                    activeSeats = activeSeats,
                    activeUids = activeUids,
                    tokensToWin = tokensToWin,
                    shieldedSeats = shieldedSeats
                )
                LudoDiceEngineMode.FAIR_DICE_DECK -> FairDiceDeckEngine.roll(
                    game = game,
                    uid = uid
                )
                LudoDiceEngineMode.PURE_XOSHIRO -> PureXoshiroDiceEngine.roll(
                    game = game,
                    uid = uid
                )
            }
        }
        return LudoUniversalFairnessGuard.applyGuardrails(
            baseResult = baseResult,
            preRollGame = game,
            seat = seat,
            uid = uid,
            activeSeats = activeSeats,
            activeUids = activeUids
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
        ensureLiveConfigSync()
        val cfg = _config.value
        if (!cfg.enabled) {
            return DirectorLudoDiceEngine.onMoveResolved(
                rngState = rngState,
                uid = uid,
                captured = captured,
                landedSafeStar = landedSafeStar,
                reachedHome = reachedHome,
                unlockedTokenIdx = unlockedTokenIdx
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
