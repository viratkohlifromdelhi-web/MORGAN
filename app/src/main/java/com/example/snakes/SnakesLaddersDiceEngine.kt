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

/**
 * Symmetric Snakes & Ladders Dice Engine with live Super Admin RTDB switch
 * (`adminOverrides/snakesDiceEngine`).
 *
 * - Default OFF (`Fair Shuffle Deck`):
 *   Per-player 18-face Fisher-Yates shuffle bag (3 copies of `1..6`, reshuffled when `<= 5` remain)
 *   driven by `Xoshiro256PlusPlus` seeded from `SecureRandom`. Zero streaks of 8+ misses, zero bias.
 * - Optional ON (`DYNAMIC_PACING`):
 *   Symmetric, fair, human-paced Warm Softmax (`T = 2.4`) clamped strictly within `[0.11, 0.24]`:
 *   1. Opening Grace Period: First 3 rolls per player are 100% pure Fair Shuffle Deck.
 *   2. Assist-Parity Lock: No player can pull ahead in mild assists (`assistedCount[uid]`).
 *   3. Leader Neutrality: Any player `> 22` squares ahead of the runner-up receives zero positive nudges.
 *   4. 38% Check + 3-Turn Post-Event Cooldown: Over 62% of rolls stay purely raw.
 *   5. Strictly 4 mild Snakes & Ladders contexts (`<= +0.16` logit bias):
 *      - Post-Snake Recovery: after a `>= 20` tile drop, mild nudge toward a ladder on the next turn.
 *      - Quiet-Board Wakeup: after `>= 6` quiet turns globally, mild nudge toward a ladder or Rival Chaos bump.
 *      - Endgame Stall Empathy: after `>= 4` consecutive overshoots inside `95..99`, mild nudge toward exact finish.
 *      - Natural Hazards: Snakes are NEVER suppressed.
 */
object SnakesLaddersDiceEngine {
    private const val TAG = "SnakesDiceEngine"
    const val RTDB_ROOT_NODE = "adminOverrides"
    const val RTDB_ENGINE_CHILD = "snakesDiceEngine"
    const val MODE_DYNAMIC_PACING = "DYNAMIC_PACING"

    private const val TEMPERATURE = 2.4
    private const val PROB_MIN = 0.11
    private const val PROB_MAX = 0.24
    private const val ACTIVATION_PROB = 0.38
    private const val OPENING_GRACE_ROLLS = 3
    private const val COOLDOWN_TURNS = 3
    private const val LEADER_MARGIN_SQUARES = 22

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
        val lastAssistedTurnByUid: MutableMap<String, Int> = mutableMapOf(),
        val bigSnakeDropTurnByUid: MutableMap<String, Int> = mutableMapOf(),
        val overshootStreakByUid: MutableMap<String, Int> = mutableMapOf(),
        val lockedMissStreakByUid: MutableMap<String, Int> = mutableMapOf(),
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
        val prefix = "${roomKey.trim().uppercase()}:"
        roomTrackers.remove(roomKey.trim().uppercase())
        shuffleBags.keys.removeAll { it.startsWith(prefix) }
    }

    /**
     * Generates the next die value `1..6` using either Fair Shuffle Deck (OFF) or
     * Dynamic Pacing Director (ON).
     */
    fun roll(
        roomKey: String,
        rollerUid: String,
        room: SnakesRoom,
        preset: SnakesBoardPreset
    ): Int {
        val normalizedRoom = roomKey.trim().uppercase().ifBlank { "SOLO" }
        val tracker = roomTrackers.computeIfAbsent(normalizedRoom) { RoomPacingTracker() }

        synchronized(tracker) {
            val turnNum = room.game.turnNumber + 1
            val currentRolls = (tracker.rollCountByUid[rollerUid] ?: 0) + 1
            tracker.rollCountByUid[rollerUid] = currentRolls

            val myStartPos = room.positionOf(rollerUid)
            // Anti-frustration Home Unlock Guardrail (applies fairly to every player at pos == 0)
            if (myStartPos == 0) {
                val missStreak = tracker.lockedMissStreakByUid[rollerUid] ?: 0
                if (missStreak >= 4) {
                    // 5th consecutive attempt at Start -> guarantee a 1 so nobody gets stuck indefinitely
                    consumeFaceFromBagIfPresent(normalizedRoom, rollerUid, 1)
                    return 1
                }
                if (missStreak == 3 && nextUnitDouble() < 0.35) {
                    // 4th attempt after 3 misses -> gentle lift toward rolling 1
                    consumeFaceFromBagIfPresent(normalizedRoom, rollerUid, 1)
                    return 1
                }
                return drawFromFairShuffleDeck(normalizedRoom, rollerUid)
            }

            val cfg = _config.value
            val useDirector = cfg.enabled && cfg.engineMode.equals(MODE_DYNAMIC_PACING, ignoreCase = true)
            if (!useDirector) {
                return drawFromFairShuffleDeck(normalizedRoom, rollerUid)
            }

            // Guardrail 1: Opening Grace Period (first 3 rolls per player stay 100% pure shuffle deck)
            if (currentRolls <= OPENING_GRACE_ROLLS) {
                return drawFromFairShuffleDeck(normalizedRoom, rollerUid)
            }

            // Guardrail 2: Assist-Parity Lock (player cannot pull ahead of the room's lowest assist count)
            val activeUids = room.orderedPlayers.map { it.uid }.ifEmpty { listOf(rollerUid) }
            val myAssists = tracker.assistedCountByUid[rollerUid] ?: 0
            val minRoomAssists = activeUids.minOfOrNull { tracker.assistedCountByUid[it] ?: 0 } ?: 0
            if (myAssists > minRoomAssists) {
                return drawFromFairShuffleDeck(normalizedRoom, rollerUid)
            }

            // Guardrail 3: Leader Neutrality (> 22 squares ahead of runner-up gets zero positive nudges)
            val myPos = room.positionOf(rollerUid)
            val bestRivalPos = activeUids
                .filter { it != rollerUid }
                .maxOfOrNull { room.positionOf(it) } ?: 0
            if (activeUids.size >= 2 && myPos - bestRivalPos > LEADER_MARGIN_SQUARES) {
                return drawFromFairShuffleDeck(normalizedRoom, rollerUid)
            }

            // Guardrail 4: Post-Event Cooldown (3 turns) + 38% probabilistic activation gate
            val lastAssistTurn = tracker.lastAssistedTurnByUid[rollerUid] ?: -99
            if (turnNum - lastAssistTurn <= COOLDOWN_TURNS) {
                return drawFromFairShuffleDeck(normalizedRoom, rollerUid)
            }
            if (nextUnitDouble() >= ACTIVATION_PROB) {
                return drawFromFairShuffleDeck(normalizedRoom, rollerUid)
            }

            // Evaluate the 4 mild Snakes & Ladders contexts (NEVER suppress snakes!)
            val biases = DoubleArray(6) { 0.0 }
            var triggeredContext = false

            val hadRecentBigSnakeDrop = (turnNum - (tracker.bigSnakeDropTurnByUid[rollerUid] ?: -99)) <= 2
            val overshootStreak = tracker.overshootStreakByUid[rollerUid] ?: 0
            val quietWakeup = tracker.quietGlobalTurns >= 6
            val rivalPositions = activeUids
                .filter { it != rollerUid }
                .map { room.positionOf(it) }
                .filter { it in 2..99 }
                .toSet()

            for (face in 1..6) {
                val target = myPos + face
                val isLadderLanding = target in 1..100 && preset.ladders.containsKey(target)
                val isExactFinish = myPos in 95..99 && target == 100
                val isRivalBump = room.meta.mode == SnakesMode.RIVAL_CHAOS &&
                    target in 2..99 &&
                    target in rivalPositions

                var faceBias = 0.0
                // Context 1: Post-Snake Recovery (>= 20 tile drop -> gentle lift toward a ladder)
                if (hadRecentBigSnakeDrop && isLadderLanding) {
                    faceBias += 0.14
                    triggeredContext = true
                }
                // Context 2: Quiet-Board Wakeup (>= 6 quiet turns -> ladder or Rival Chaos bump)
                if (quietWakeup && (isLadderLanding || isRivalBump)) {
                    faceBias += 0.12
                    triggeredContext = true
                }
                // Context 3: Endgame Stall Empathy (>= 4 overshoots inside 95..99 -> mild finish nudge)
                if (overshootStreak >= 4 && isExactFinish) {
                    faceBias += 0.16
                    triggeredContext = true
                }
                // Context 4: Natural Hazards — snakes are NEVER penalized or suppressed.
                biases[face - 1] = faceBias.coerceAtMost(0.16)
            }

            if (!triggeredContext) {
                return drawFromFairShuffleDeck(normalizedRoom, rollerUid)
            }

            // Warm Softmax (T = 2.4) + strict [0.11, 0.24] probability clamp + re-normalize
            val rawExp = DoubleArray(6) { idx -> exp(biases[idx] / TEMPERATURE) }
            val rawSum = rawExp.sum().coerceAtLeast(1e-9)
            val clamped = DoubleArray(6) { idx -> (rawExp[idx] / rawSum).coerceIn(PROB_MIN, PROB_MAX) }
            val clampedSum = clamped.sum().coerceAtLeast(1e-9)

            val draw = nextUnitDouble()
            var acc = 0.0
            var chosenFace = 6
            for (i in 0 until 6) {
                acc += clamped[i] / clampedSum
                if (draw <= acc) {
                    chosenFace = i + 1
                    break
                }
            }

            tracker.assistedCountByUid[rollerUid] = myAssists + 1
            tracker.lastAssistedTurnByUid[rollerUid] = turnNum
            return chosenFace
        }
    }

    /**
     * Feeds committed roll outcomes back into pacing memory (big snake drops, quiet streaks,
     * endgame overshoots) so the Director stays strictly symmetric and reactive.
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
            when (roll.eventType) {
                SnakesEventType.SNAKE -> {
                    val drop = roll.walkEndPos - roll.finalPos
                    if (drop >= 20) {
                        tracker.bigSnakeDropTurnByUid[rollerUid] = turnNumber
                    }
                    tracker.quietGlobalTurns = 0
                    tracker.overshootStreakByUid[rollerUid] = 0
                }
                SnakesEventType.LADDER, SnakesEventType.BUMP -> {
                    tracker.quietGlobalTurns = 0
                    tracker.overshootStreakByUid[rollerUid] = 0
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
                    tracker.lockedMissStreakByUid[rollerUid] =
                        (tracker.lockedMissStreakByUid[rollerUid] ?: 0) + 1
                    tracker.quietGlobalTurns += 1
                }
                SnakesEventType.NORMAL, SnakesEventType.TRIPLE_ONE, SnakesEventType.TRIPLE_SIX -> {
                    tracker.quietGlobalTurns += 1
                    if (roll.finalPos < 95 || roll.finalPos == 100) {
                        tracker.overshootStreakByUid[rollerUid] = 0
                    }
                }
            }
            if (roll.finalPos > 0) {
                tracker.lockedMissStreakByUid[rollerUid] = 0
            }
        }
    }

    private fun consumeFaceFromBagIfPresent(roomKey: String, uid: String, face: Int) {
        val bagKey = "$roomKey:$uid"
        val bag = shuffleBags[bagKey] ?: return
        synchronized(bag) {
            val idx = bag.indexOf(face)
            if (idx >= 0) {
                bag.removeAt(idx)
            }
        }
    }

    /**
     * 18-face Fisher-Yates Fair Shuffle Bag (3 copies of 1..6, reshuffled when `<= 5` remain).
     */
    private fun drawFromFairShuffleDeck(roomKey: String, uid: String): Int {
        val bagKey = "$roomKey:$uid"
        val bag = shuffleBags.computeIfAbsent(bagKey) { mutableListOf() }
        synchronized(bag) {
            if (bag.size <= 5) {
                bag.clear()
                repeat(3) {
                    for (face in 1..6) {
                        bag.add(face)
                    }
                }
                // Fisher-Yates shuffle with Xoshiro256++
                for (i in bag.lastIndex downTo 1) {
                    val j = nextIntBound(i + 1)
                    val tmp = bag[i]
                    bag[i] = bag[j]
                    bag[j] = tmp
                }
            }
            return bag.removeAt(bag.lastIndex)
        }
    }

    private fun nextIntBound(bound: Int): Int = synchronized(rngLock) {
        if (bound <= 1) return 0
        ((prng.nextLong() ushr 1) % bound.toLong()).toInt()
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
