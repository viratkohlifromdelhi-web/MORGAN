package com.example.snakes

import android.util.Log
import com.example.data.FirebaseProvider
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.exp
import kotlin.math.pow

/**
 * Player-count-aware pacing profile for 2P–6P Snakes & Ladders matches.
 *
 * Scales unlock pity (for Square 0 needing a 1), personal cooldowns, post-snake recovery windows,
 * quiet-board wakeup thresholds, and exact-100 overshoot relief so 5P–6P games stay lively without
 * distorting 2P fairness.
 */
data class SnakesPacingProfile(
    val playerCount: Int,
    val openingGraceRolls: Int,
    val unlockPityStart: Int,
    val unlockPityCap: Int,
    val cooldownPlayerRolls: Int,
    val postSnakeRecoveryRolls: Int,
    val quietGlobalTurnsThreshold: Int,
    val overshootStallStart: Int,
    val leaderMarginSquares: Int,
    val activationProb: Double
) {
    fun unlockOneTargetProbability(lockedStreak: Int): Double? {
        if (lockedStreak < unlockPityStart) return null
        val span = (unlockPityCap - unlockPityStart).coerceAtLeast(1).toDouble()
        val floorProb = if (playerCount >= 5) 0.28 else 0.25
        val capProb = if (playerCount >= 5) 0.70 else 0.62
        return when {
            lockedStreak <= unlockPityCap -> {
                val t = ((lockedStreak - unlockPityStart).toDouble() / span).coerceIn(0.0, 1.0)
                floorProb + (capProb - floorProb) * t.pow(1.15)
            }
            lockedStreak == unlockPityCap + 1 -> (capProb + 0.14).coerceAtMost(0.84)
            else -> (capProb + 0.20).coerceAtMost(0.88)
        }
    }

    fun exactFinishTargetProbability(overshootStreak: Int): Double? {
        if (overshootStreak < overshootStallStart) return null
        val stepsPast = overshootStreak - overshootStallStart
        return (0.34 + stepsPast * 0.16).coerceAtMost(0.84)
    }

    companion object {
        fun forPlayerCount(playerCount: Int): SnakesPacingProfile {
            val n = playerCount.coerceIn(2, 6)
            return when (n) {
                2 -> SnakesPacingProfile(
                    playerCount = 2,
                    openingGraceRolls = 3,
                    unlockPityStart = 4,
                    unlockPityCap = 7,
                    cooldownPlayerRolls = 2,
                    postSnakeRecoveryRolls = 2,
                    quietGlobalTurnsThreshold = 4,
                    overshootStallStart = 4,
                    leaderMarginSquares = 22,
                    activationProb = 0.40
                )
                3 -> SnakesPacingProfile(
                    playerCount = 3,
                    openingGraceRolls = 2,
                    unlockPityStart = 3,
                    unlockPityCap = 6,
                    cooldownPlayerRolls = 2,
                    postSnakeRecoveryRolls = 2,
                    quietGlobalTurnsThreshold = 5,
                    overshootStallStart = 4,
                    leaderMarginSquares = 22,
                    activationProb = 0.42
                )
                4 -> SnakesPacingProfile(
                    playerCount = 4,
                    openingGraceRolls = 2,
                    unlockPityStart = 3,
                    unlockPityCap = 6,
                    cooldownPlayerRolls = 2,
                    postSnakeRecoveryRolls = 2,
                    quietGlobalTurnsThreshold = 6,
                    overshootStallStart = 3,
                    leaderMarginSquares = 24,
                    activationProb = 0.45
                )
                5 -> SnakesPacingProfile(
                    playerCount = 5,
                    openingGraceRolls = 2,
                    unlockPityStart = 2,
                    unlockPityCap = 5,
                    cooldownPlayerRolls = 1,
                    postSnakeRecoveryRolls = 3,
                    quietGlobalTurnsThreshold = 7,
                    overshootStallStart = 3,
                    leaderMarginSquares = 26,
                    activationProb = 0.48
                )
                else -> SnakesPacingProfile(
                    playerCount = 6,
                    openingGraceRolls = 2,
                    unlockPityStart = 2,
                    unlockPityCap = 5,
                    cooldownPlayerRolls = 1,
                    postSnakeRecoveryRolls = 3,
                    quietGlobalTurnsThreshold = 8,
                    overshootStallStart = 3,
                    leaderMarginSquares = 26,
                    activationProb = 0.50
                )
            }
        }
    }
}

/**
 * Symmetric, player-count-aware (2P–6P) Snakes & Ladders Dice Engine with live Super Admin RTDB
 * switch (`adminOverrides/snakesDiceEngine`).
 *
 * - Default OFF (`Fair Paced Deck`):
 *   Per-player 18-face Fisher-Yates shuffle bag (3 copies of `1..6`, reshuffled when `<= 5` remain)
 *   driven by `Xoshiro256PlusPlus` with unbiased rejection sampling, symmetric anti-triple blocking
 *   (preventing `1->1->1` turn burns and repetitive streaks), and gentle player-count-scaled
 *   Square-0 unlock & exact-100 overshoot stall relief while keeping long-run frequencies fair.
 * - Optional ON (`DYNAMIC_PACING`):
 *   Adds symmetric Warm Softmax (`T = 2.1`) strictly projected inside `[0.10, 0.25]`:
 *   1. Opening Grace Period: First 2–3 rolls per player stay pure shuffle deck.
 *   2. Assist-Parity Lock: No player pulls ahead in mild excitement assists (`assistedCountByUid`).
 *   3. Leader Neutrality: Any player ahead by `> leaderMarginSquares` receives zero excitement lifts.
 *   4. Per-Player Cooldown (personal rolls, NOT global turns!) so 4P–6P players stay balanced.
 *   5. Fixed Per-Player Contexts:
 *      - Post-Snake Recovery: after a `>= 15` tile drop within the player's last 2–3 personal rolls,
 *        gentle lift toward a ladder.
 *      - Anti-Snake-Loop Relief: after 2+ snake bites within 4 personal rolls, mildly soften landing
 *        on another major snake head (`>= 15` drop) without suppressing snakes altogether.
 *      - Quiet-Board Wakeup: scaled by player count (`max(4, n + 2)` global turns), mild lift toward
 *        a ladder or `RIVAL_CHAOS` bump.
 *      - Endgame Stall Empathy: player-count-scaled overshoot relief inside `95..99`.
 */
object SnakesLaddersDiceEngine {
    private const val TAG = "SnakesDiceEngine"
    const val RTDB_ROOT_NODE = "adminOverrides"
    const val RTDB_ENGINE_CHILD = "snakesDiceEngine"
    const val MODE_DYNAMIC_PACING = "DYNAMIC_PACING"

    private const val TEMPERATURE = 2.1
    private const val PROB_MIN = 0.10
    private const val PROB_MAX = 0.25
    private const val BIG_SNAKE_DROP_MIN = 15
    private const val SNAKE_LOOP_WINDOW_ROLLS = 4
    private const val BAG_SIZE = 18
    private const val REFILL_THRESHOLD = 5
    private const val URGENT_REFILL_THRESHOLD = 12

    private val _config = MutableStateFlow(SnakesDiceEngineConfig())
    val config: StateFlow<SnakesDiceEngineConfig> = _config.asStateFlow()

    @Volatile
    private var attachedRef: DatabaseReference? = null

    @Volatile
    private var attachedListener: ValueEventListener? = null

    private val rngLock = Any()
    private val prng = Xoshiro256PlusPlus()
    private val shuffleBags = ConcurrentHashMap<String, MutableList<Int>>()
    private val roomTrackers = ConcurrentHashMap<String, RoomPacingTracker>()

    private data class RoomPacingTracker(
        val rollCountByUid: MutableMap<String, Int> = mutableMapOf(),
        val assistedCountByUid: MutableMap<String, Int> = mutableMapOf(),
        val lastAssistedRollByUid: MutableMap<String, Int> = mutableMapOf(),
        val bigSnakeDropRollByUid: MutableMap<String, Int> = mutableMapOf(),
        val recentSnakeRollsByUid: MutableMap<String, MutableList<Int>> = mutableMapOf(),
        val lockedAtZeroStreakByUid: MutableMap<String, Int> = mutableMapOf(),
        val overshootStreakByUid: MutableMap<String, Int> = mutableMapOf(),
        val recentRollsByUid: MutableMap<String, List<Int>> = mutableMapOf(),
        var quietGlobalTurns: Int = 0
    )

    @Synchronized
    fun ensureListening() {
        if (attachedListener != null) return
        val rtdb = FirebaseProvider.getRealtimeDatabase().getOrNull() ?: return
        val ref = rtdb.getReference(RTDB_ROOT_NODE).child(RTDB_ENGINE_CHILD)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                _config.value = parseConfig(snapshot)
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "adminOverrides/snakesDiceEngine listener cancelled: ${error.message}")
            }
        }
        ref.addValueEventListener(listener)
        attachedRef = ref
        attachedListener = listener
    }

    fun parseConfig(snapshot: DataSnapshot): SnakesDiceEngineConfig {
        val enabled = snapshot.child("enabled").value as? Boolean ?: false
        val mode = (snapshot.child("engineMode").value as? String)?.trim()
            ?.takeIf { it.isNotBlank() } ?: MODE_DYNAMIC_PACING
        val updatedAt = (snapshot.child("updatedAt").value as? Number)?.toLong() ?: 0L
        val updatedBy = (snapshot.child("updatedBy").value as? String)?.trim().orEmpty()
        return SnakesDiceEngineConfig(
            enabled = enabled,
            engineMode = mode,
            updatedAt = updatedAt,
            updatedBy = updatedBy
        )
    }

    fun clearRoomState(roomKey: String) {
        val normalized = roomKey.trim().uppercase().ifBlank { "SOLO" }
        val prefix = "$normalized:"
        roomTrackers.remove(normalized)
        shuffleBags.keys.removeAll { it.startsWith(prefix) }
    }

    /**
     * Generates the next die value `1..6` using either Fair Paced Deck (OFF) or
     * Dynamic Pacing Director (ON).
     */
    fun roll(
        roomKey: String,
        rollerUid: String,
        room: SnakesRoom,
        preset: SnakesBoardPreset
    ): Int = rollWithConfig(
        roomKey = roomKey,
        rollerUid = rollerUid,
        room = room,
        preset = preset,
        cfg = _config.value
    )

    /**
     * Explicit-config entry point enabling clean deterministic/mode testing across 2P–6P.
     */
    fun rollWithConfig(
        roomKey: String,
        rollerUid: String,
        room: SnakesRoom,
        preset: SnakesBoardPreset,
        cfg: SnakesDiceEngineConfig
    ): Int {
        val normalizedRoom = roomKey.trim().uppercase().ifBlank { "SOLO" }
        val tracker = roomTrackers.computeIfAbsent(normalizedRoom) { RoomPacingTracker() }

        synchronized(tracker) {
            val activePlayers = room.activePlayers.ifEmpty { room.orderedPlayers }
            val activeUids = activePlayers.map { it.uid }.ifEmpty { listOf(rollerUid) }
            val profile = SnakesPacingProfile.forPlayerCount(activeUids.size)

            val currentRoll = (tracker.rollCountByUid[rollerUid] ?: 0) + 1
            tracker.rollCountByUid[rollerUid] = currentRoll
            val myPos = room.positionOf(rollerUid)
            val recent = tracker.recentRollsByUid[rollerUid].orEmpty()
            val blockedFace = if (recent.size >= 2 && recent[recent.size - 1] == recent[recent.size - 2]) {
                recent.last()
            } else {
                null
            }

            // Always-on anti-softlock #1: Player-count-scaled Square-0 unlock relief (never 100% deterministic).
            if (myPos == 0) {
                val lockedStreak = tracker.lockedAtZeroStreakByUid[rollerUid] ?: 0
                val targetOne = profile.unlockOneTargetProbability(lockedStreak)
                if (targetOne != null && blockedFace != 1) {
                    val mults = buildSubsetMultipliers(setOf(1), targetOne, blockedFace)
                    val face = drawFromFairShuffleDeck(
                        roomKey = normalizedRoom,
                        uid = rollerUid,
                        recent = recent,
                        faceMultipliers = mults,
                        urgentFaces = setOf(1)
                    )
                    tracker.recentRollsByUid[rollerUid] = (recent + face).takeLast(2)
                    return face
                }
            }

            // Always-on anti-softlock #2: Exact-100 overshoot stall relief inside 95..99.
            if (myPos in 95..99 && room.meta.mode == SnakesMode.CLASSIC) {
                val exactNeed = 100 - myPos
                val overshootStreak = tracker.overshootStreakByUid[rollerUid] ?: 0
                val targetExact = profile.exactFinishTargetProbability(overshootStreak)
                if (targetExact != null && exactNeed in 1..6 && exactNeed != blockedFace) {
                    val validFaces = (1..exactNeed).filter { it != blockedFace }.toSet()
                    if (validFaces.isNotEmpty() && validFaces.size < 6) {
                        val mults = buildSubsetMultipliers(validFaces, targetExact, blockedFace)
                        val face = drawFromFairShuffleDeck(
                            roomKey = normalizedRoom,
                            uid = rollerUid,
                            recent = recent,
                            faceMultipliers = mults,
                            urgentFaces = setOf(exactNeed)
                        )
                        tracker.recentRollsByUid[rollerUid] = (recent + face).takeLast(2)
                        return face
                    }
                }
            }

            val useDirector = cfg.enabled && cfg.engineMode.equals(MODE_DYNAMIC_PACING, ignoreCase = true)
            if (!useDirector) {
                val face = drawFromFairShuffleDeck(normalizedRoom, rollerUid, recent)
                tracker.recentRollsByUid[rollerUid] = (recent + face).takeLast(2)
                return face
            }

            // Guardrail 1: Opening Grace Period (first 2–3 rolls per player stay pure shuffle deck)
            if (currentRoll <= profile.openingGraceRolls) {
                val face = drawFromFairShuffleDeck(normalizedRoom, rollerUid, recent)
                tracker.recentRollsByUid[rollerUid] = (recent + face).takeLast(2)
                return face
            }

            // Guardrail 2: Assist-Parity Lock (player cannot pull ahead of the room's lowest assist count)
            val myAssists = tracker.assistedCountByUid[rollerUid] ?: 0
            val minRoomAssists = activeUids.minOfOrNull { tracker.assistedCountByUid[it] ?: 0 } ?: 0
            if (myAssists > minRoomAssists) {
                val face = drawFromFairShuffleDeck(normalizedRoom, rollerUid, recent)
                tracker.recentRollsByUid[rollerUid] = (recent + face).takeLast(2)
                return face
            }

            // Guardrail 3: Leader Neutrality (far ahead of runner-up gets zero excitement lifts)
            val bestRivalPos = activeUids
                .filter { it != rollerUid }
                .maxOfOrNull { room.positionOf(it) } ?: 0
            if (activeUids.size >= 2 && myPos - bestRivalPos > profile.leaderMarginSquares) {
                val face = drawFromFairShuffleDeck(normalizedRoom, rollerUid, recent)
                tracker.recentRollsByUid[rollerUid] = (recent + face).takeLast(2)
                return face
            }

            // Guardrail 4: Per-player cooldown (FIXED: personal rolls, not global turnNumber!)
            val lastAssistRoll = tracker.lastAssistedRollByUid[rollerUid] ?: -99
            if (currentRoll - lastAssistRoll <= profile.cooldownPlayerRolls) {
                val face = drawFromFairShuffleDeck(normalizedRoom, rollerUid, recent)
                tracker.recentRollsByUid[rollerUid] = (recent + face).takeLast(2)
                return face
            }

            // Evaluate symmetric Snakes & Ladders pacing contexts
            val biases = DoubleArray(6) { 0.0 }
            var triggeredContext = false

            val lastBigSnakeRoll = tracker.bigSnakeDropRollByUid[rollerUid] ?: -99
            val hadRecentBigSnakeDrop = (currentRoll - lastBigSnakeRoll) <= profile.postSnakeRecoveryRolls
            val recentSnakesCount = tracker.recentSnakeRollsByUid[rollerUid]
                .orEmpty()
                .count { r -> (currentRoll - r) <= SNAKE_LOOP_WINDOW_ROLLS }
            val inSnakeLoop = recentSnakesCount >= 2
            val quietWakeup = tracker.quietGlobalTurns >= profile.quietGlobalTurnsThreshold
            val overshootStreak = tracker.overshootStreakByUid[rollerUid] ?: 0

            val rivalPositions = activeUids
                .filter { it != rollerUid }
                .map { room.positionOf(it) }
                .filter { it in 2..99 }
                .toSet()

            for (face in 1..6) {
                if (face == blockedFace) continue
                val target = myPos + face
                val isLadderLanding = target in 1..100 && preset.ladders.containsKey(target)
                val snakeTail = preset.snakes[target]
                val isBigSnakeLanding = snakeTail != null && (target - snakeTail) >= BIG_SNAKE_DROP_MIN
                val isExactFinish = myPos in 95..99 && target == 100
                val isRivalBump = room.meta.mode == SnakesMode.RIVAL_CHAOS &&
                    target in 2..99 &&
                    target in rivalPositions

                var faceBias = 0.0
                // Context 1: Post-Snake Recovery (per-player window so 3P–6P players actually receive it!)
                if (hadRecentBigSnakeDrop && isLadderLanding) {
                    faceBias += 0.24
                    triggeredContext = true
                }
                // Context 2: Anti-Snake-Loop Relief (only after 2+ snake bites inside 4 personal turns; never bans snakes!)
                if (inSnakeLoop && isBigSnakeLanding) {
                    faceBias -= 0.22
                    triggeredContext = true
                }
                // Context 3: Quiet-Board Wakeup (scaled by player count)
                if (quietWakeup && (isLadderLanding || isRivalBump)) {
                    faceBias += 0.20
                    triggeredContext = true
                }
                // Context 4: Endgame exact finish empathy
                if (overshootStreak >= (profile.overshootStallStart - 1).coerceAtLeast(2) && isExactFinish) {
                    faceBias += 0.26
                    triggeredContext = true
                }
                biases[face - 1] = faceBias.coerceIn(-0.28, 0.30)
            }

            if (!triggeredContext || (!inSnakeLoop && !hadRecentBigSnakeDrop && nextUnitDouble() >= profile.activationProb)) {
                val face = drawFromFairShuffleDeck(normalizedRoom, rollerUid, recent)
                tracker.recentRollsByUid[rollerUid] = (recent + face).takeLast(2)
                return face
            }

            // Warm Softmax (T = 2.1) with proper iterative bounded simplex projection into [PROB_MIN, PROB_MAX].
            val rawExp = DoubleArray(6) { idx ->
                if (idx + 1 == blockedFace) 0.0 else exp(biases[idx] / TEMPERATURE)
            }
            val probs = projectBoundedSimplex(
                rawWeights = rawExp,
                minProb = PROB_MIN,
                maxProb = PROB_MAX,
                blockedFace = blockedFace
            )
            val mults = DoubleArray(7) { d ->
                if (d in 1..6 && d != blockedFace) probs[d - 1] * 6.0 else 1.0
            }

            val chosenFace = drawFromFairShuffleDeck(
                roomKey = normalizedRoom,
                uid = rollerUid,
                recent = recent,
                faceMultipliers = mults
            )
            tracker.recentRollsByUid[rollerUid] = (recent + chosenFace).takeLast(2)
            tracker.assistedCountByUid[rollerUid] = myAssists + 1
            tracker.lastAssistedRollByUid[rollerUid] = currentRoll
            return chosenFace
        }
    }

    /**
     * Feeds committed roll outcomes back into pacing memory (big snake drops, snake-loop history,
     * quiet streaks, Square-0 unlock droughts, endgame overshoots) so the Director stays strictly
     * symmetric and reactive across 2P–6P.
     */
    fun recordOutcome(
        roomKey: String,
        rollerUid: String,
        turnNumber: Int,
        roll: SnakesLastRoll
    ) {
        val normalizedRoom = roomKey.trim().uppercase().ifBlank { "SOLO" }
        val tracker = roomTrackers.computeIfAbsent(normalizedRoom) { RoomPacingTracker() }
        synchronized(tracker) {
            val myRollCount = (tracker.rollCountByUid[rollerUid] ?: 1).coerceAtLeast(1)
            when (roll.eventType) {
                SnakesEventType.SNAKE -> {
                    val drop = roll.walkEndPos - roll.finalPos
                    val history = tracker.recentSnakeRollsByUid.getOrPut(rollerUid) { mutableListOf() }
                    history.add(myRollCount)
                    while (history.size > 4) history.removeAt(0)
                    if (drop >= BIG_SNAKE_DROP_MIN) {
                        tracker.bigSnakeDropRollByUid[rollerUid] = myRollCount
                    }
                    tracker.quietGlobalTurns = 0
                    tracker.overshootStreakByUid[rollerUid] = 0
                    tracker.lockedAtZeroStreakByUid[rollerUid] = 0
                }
                SnakesEventType.LADDER,
                SnakesEventType.BUMP,
                SnakesEventType.BOOST,
                SnakesEventType.SHIELD_PICKUP,
                SnakesEventType.SHIELD_BLOCK,
                SnakesEventType.SPRINT_3,
                SnakesEventType.EXTRA_ROLL,
                SnakesEventType.WILDCARD -> {
                    tracker.quietGlobalTurns = 0
                    tracker.overshootStreakByUid[rollerUid] = 0
                    tracker.lockedAtZeroStreakByUid[rollerUid] = 0
                }
                SnakesEventType.OVERSHOOT -> {
                    if (roll.fromPos in 95..99) {
                        tracker.overshootStreakByUid[rollerUid] =
                            (tracker.overshootStreakByUid[rollerUid] ?: 0) + 1
                    }
                    tracker.quietGlobalTurns += 1
                }
                SnakesEventType.BOUNCE -> {
                    tracker.quietGlobalTurns = 0
                    tracker.overshootStreakByUid[rollerUid] = 0
                }
                SnakesEventType.LOCKED_NEED_ONE -> {
                    tracker.lockedAtZeroStreakByUid[rollerUid] =
                        (tracker.lockedAtZeroStreakByUid[rollerUid] ?: 0) + 1
                    tracker.quietGlobalTurns += 1
                }
                SnakesEventType.NORMAL, SnakesEventType.TRIPLE_ONE, SnakesEventType.TRIPLE_SIX -> {
                    tracker.quietGlobalTurns += 1
                    if (roll.finalPos > 0) {
                        tracker.lockedAtZeroStreakByUid[rollerUid] = 0
                    }
                    if (roll.finalPos < 95 || roll.finalPos == 100) {
                        tracker.overshootStreakByUid[rollerUid] = 0
                    }
                }
            }
        }
    }

    fun computeDynamicTurnMs(activeCount: Int): Long =
        com.example.ludo.turnDurationMsForPlayers(activeCount, isSnakes = true)

    private fun buildSubsetMultipliers(
        targetFaces: Set<Int>,
        targetCombinedProb: Double,
        blockedFace: Int?
    ): DoubleArray {
        val mults = DoubleArray(7) { 1.0 }
        val valid = targetFaces.filter { it in 1..6 && it != blockedFace }
        val other = (1..6).filter { it !in valid && it != blockedFace }
        if (valid.isEmpty() || other.isEmpty()) return mults
        val clamped = targetCombinedProb.coerceIn(0.05, 0.90)
        val naturalProb = valid.size.toDouble() / (valid.size + other.size).toDouble()
        if (clamped <= naturalProb) return mults
        val scale = (clamped / (1.0 - clamped)) * (other.size.toDouble() / valid.size.toDouble())
        valid.forEach { f -> mults[f] = scale }
        return mults
    }

    private fun projectBoundedSimplex(
        rawWeights: DoubleArray,
        minProb: Double,
        maxProb: Double,
        blockedFace: Int?
    ): DoubleArray {
        val activeIndices = (0 until 6).filter { it + 1 != blockedFace }
        val probs = DoubleArray(6)
        val rawSum = activeIndices.sumOf { rawWeights[it] }.coerceAtLeast(1e-9)
        for (i in activeIndices) {
            probs[i] = rawWeights[i] / rawSum
        }
        repeat(16) {
            var fixedSum = 0.0
            var freeSum = 0.0
            val locked = BooleanArray(6)
            for (i in activeIndices) {
                when {
                    probs[i] <= minProb -> {
                        probs[i] = minProb
                        locked[i] = true
                        fixedSum += minProb
                    }
                    probs[i] >= maxProb -> {
                        probs[i] = maxProb
                        locked[i] = true
                        fixedSum += maxProb
                    }
                    else -> freeSum += probs[i]
                }
            }
            val remaining = (1.0 - fixedSum).coerceAtLeast(0.0)
            if (freeSum <= 1e-9) return probs
            val scale = remaining / freeSum
            var violated = false
            for (i in activeIndices) {
                if (!locked[i]) {
                    probs[i] *= scale
                    if (probs[i] < minProb - 1e-6 || probs[i] > maxProb + 1e-6) {
                        violated = true
                    }
                }
            }
            if (!violated) return probs
        }
        val finalSum = activeIndices.sumOf { probs[it].coerceIn(minProb, maxProb) }.coerceAtLeast(1e-9)
        for (i in activeIndices) {
            probs[i] = probs[i].coerceIn(minProb, maxProb) / finalSum
        }
        return probs
    }

    /**
     * 18-face Fisher-Yates Fair Shuffle Bag (3 copies of 1..6, reshuffled when `<= 5` remain)
     * with unbiased rejection sampling, symmetric anti-triple blocking, and optional soft weights.
     */
    private fun drawFromFairShuffleDeck(
        roomKey: String,
        uid: String,
        recent: List<Int>,
        faceMultipliers: DoubleArray? = null,
        urgentFaces: Set<Int> = emptySet()
    ): Int {
        val bagKey = "$roomKey:$uid"
        val bag = shuffleBags.computeIfAbsent(bagKey) { mutableListOf() }
        val blockedFace = if (recent.size >= 2 && recent[recent.size - 1] == recent[recent.size - 2]) {
            recent.last()
        } else {
            null
        }
        synchronized(bag) {
            val eligibleUrgent = urgentFaces.filter { it in 1..6 && it != blockedFace }
            val needsUrgentRefill = eligibleUrgent.isNotEmpty() &&
                bag.size <= URGENT_REFILL_THRESHOLD &&
                bag.none { it in eligibleUrgent }

            if (bag.size <= REFILL_THRESHOLD || needsUrgentRefill) {
                bag.clear()
                repeat(3) {
                    for (face in 1..6) {
                        bag.add(face)
                    }
                }
                for (i in bag.lastIndex downTo 1) {
                    val j = nextIntBound(i + 1)
                    val tmp = bag[i]
                    bag[i] = bag[j]
                    bag[j] = tmp
                }
            }

            val eligibleIndices = bag.indices.filter { bag[it] != blockedFace }
                .ifEmpty { bag.indices.toList() }

            val chosenBagIndex = if (faceMultipliers == null) {
                // Pick last eligible index; if blocked, swap with a random non-blocked slot to avoid clumping.
                val lastIdx = bag.lastIndex
                if (blockedFace == null || bag[lastIdx] != blockedFace) {
                    lastIdx
                } else {
                    eligibleIndices[nextIntBound(eligibleIndices.size)]
                }
            } else {
                var totalWeight = 0.0
                val weights = DoubleArray(eligibleIndices.size)
                for (k in eligibleIndices.indices) {
                    val f = bag[eligibleIndices[k]]
                    val w = faceMultipliers.getOrElse(f) { 1.0 }
                        .takeIf { it.isFinite() && it > 0.0 } ?: 1.0
                    weights[k] = w
                    totalWeight += w
                }
                val target = nextUnitDouble() * totalWeight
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
            return bag.removeAt(chosenBagIndex)
        }
    }

    /** Unbiased integer in `[0, bound)` via rejection sampling (eliminates modulo bias). */
    private fun nextIntBound(bound: Int): Int {
        if (bound <= 1) return 0
        val limit = Int.MAX_VALUE - (Int.MAX_VALUE % bound)
        return synchronized(rngLock) {
            var result = 0
            while (true) {
                val bits = (prng.nextLong() ushr 33).toInt()
                if (bits < limit) {
                    result = bits % bound
                    break
                }
            }
            result
        }
    }

    private fun nextUnitDouble(): Double = synchronized(rngLock) {
        (prng.nextLong() ushr 11) * (1.0 / (1L shl 53).toDouble())
    }

    /**
     * Public-domain Xoshiro256++ PRNG seeded via cryptographic `SecureRandom`.
     */
    private class Xoshiro256PlusPlus {
        private var s0: Long
        private var s1: Long
        private var s2: Long
        private var s3: Long

        init {
            val sr = SecureRandom()
            s0 = sr.nextLong().let { if (it == 0L) 0x9E3779B97F4A7C15UL.toLong() else it }
            s1 = sr.nextLong().let { if (it == 0L) 0xBF58476D1CE4E5B9UL.toLong() else it }
            s2 = sr.nextLong().let { if (it == 0L) 0x94D049BB133111EBUL.toLong() else it }
            s3 = sr.nextLong().let { if (it == 0L) 0xD6E8FEB86659FD93UL.toLong() else it }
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
    }
}
