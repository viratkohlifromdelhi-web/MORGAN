package com.example.snakes

import com.example.data.MAX_ROOM_CHAT_MESSAGES
import com.example.data.NonRetryableRoomConflict
import com.example.data.RoomTxOutcome
import com.example.data.applyPathUpdates
import com.example.data.childPath
import com.example.data.commitRoomTransactionWithRetry
import com.example.data.commitSeat
import com.example.data.pruneRoomChat
import com.example.games.FirstTurnMode
import com.example.games.RoomSeatChangeEvent
import com.example.games.RoomSeatPlanner
import com.example.games.SeatPlanResult

import android.util.Log
import com.example.data.AppAuditLogger
import com.example.data.FirebaseProvider
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.MutableData
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom
import java.util.UUID

/**
 * Result of resolving a single dice roll deterministically for both RTDB multiplayer and Solo vs Bot.
 */
data class SnakesRollResolution(
    val lastRoll: SnakesLastRoll,
    val updatedPositions: Map<String, Int>,
    val nextTurnUid: String,
    val nextConsecutiveSixes: Int,
    val nextTurnStartPos: Int,
    val nextPhase: SnakesGamePhase,
    val nextStatus: SnakesRoomStatus,
    val winnerUid: String,
    val finishOrder: List<String>,
    val statusText: String,
    val grantedExtraTurn: Boolean,
    val updatedShields: Map<String, Int> = emptyMap()
)

/**
 * Pure, deterministic Snakes & Ladders turn-resolution engine supporting
 * [SnakesMode.CLASSIC], [SnakesMode.RIVAL_CHAOS], and [com.example.ludo.SnakesGameMode] presets.
 */
object SnakesRulesEngine {
    val SNAKES: Map<Int, Int> get() = SnakesBoardPresets.SNAKES
    val LADDERS: Map<Int, Int> get() = SnakesBoardPresets.LADDERS

    fun resolveRoll(
        room: SnakesRoom,
        rollerUid: String,
        diceValue: Int,
        preset: SnakesBoardPreset,
        nowMs: Long = System.currentTimeMillis()
    ): SnakesRollResolution {
        val roller = room.players[rollerUid]
        val rollerName = roller?.bestName ?: "Player"
        val ordered = room.activePlayers.ifEmpty { room.orderedPlayers.filter { !it.isLeft && !it.removedByHost } }
        val targetSquare = preset.targetSquare.coerceAtLeast(1)
        val currentPositions = room.positions.toMutableMap()
        val currentShields = room.shields.toMutableMap()
        val fromPos = (currentPositions[rollerUid] ?: 0).coerceIn(0, targetSquare)
        val consecutiveOnes = room.game.consecutiveSixes.coerceAtLeast(0)
        val turnStartPos = if (consecutiveOnes == 0) fromPos else room.game.turnStartPos.coerceIn(0, targetSquare)
        val rollId = "${nowMs}_${UUID.randomUUID().toString().take(6)}"

        // 1. Home Unlock Rule: while at Start (pos == 0), ONLY rolling 1 unlocks onto Sq 1 (+ extra roll).
        if (fromPos == 0) {
            if (diceValue != 1) {
                val nextUid = nextPlayerUid(ordered, rollerUid)
                val nextStart = currentPositions[nextUid] ?: 0
                val lastRoll = SnakesLastRoll(
                    rollId = rollId,
                    rollerUid = rollerUid,
                    value = diceValue,
                    fromPos = 0,
                    walkEndPos = 0,
                    finalPos = 0,
                    eventType = SnakesEventType.LOCKED_NEED_ONE,
                    timestamp = nowMs
                )
                return SnakesRollResolution(
                    lastRoll = lastRoll,
                    updatedPositions = currentPositions,
                    nextTurnUid = nextUid,
                    nextConsecutiveSixes = 0,
                    nextTurnStartPos = nextStart,
                    nextPhase = SnakesGamePhase.ROLLING,
                    nextStatus = SnakesRoomStatus.PLAYING,
                    winnerUid = room.game.winnerUid,
                    finishOrder = room.game.finishOrder,
                    statusText = "$rollerName rolled $diceValue • Need 1 to unlock!",
                    grantedExtraTurn = false,
                    updatedShields = currentShields
                )
            } else {
                currentPositions[rollerUid] = 1
                val lastRoll = SnakesLastRoll(
                    rollId = rollId,
                    rollerUid = rollerUid,
                    value = 1,
                    fromPos = 0,
                    walkEndPos = 1,
                    finalPos = 1,
                    eventType = SnakesEventType.NORMAL,
                    timestamp = nowMs
                )
                return SnakesRollResolution(
                    lastRoll = lastRoll,
                    updatedPositions = currentPositions,
                    nextTurnUid = rollerUid,
                    nextConsecutiveSixes = 1,
                    nextTurnStartPos = 0,
                    nextPhase = SnakesGamePhase.ROLLING,
                    nextStatus = SnakesRoomStatus.PLAYING,
                    winnerUid = room.game.winnerUid,
                    finishOrder = room.game.finishOrder,
                    statusText = "$rollerName rolled 1! Unlocked onto Sq 1 • Roll again!",
                    grantedExtraTurn = true,
                    updatedShields = currentShields
                )
            }
        }

        // 2. Triple-1 burn rule (rolling 1 three times in a row burns the 3rd roll and restores turnStartPos)
        if (diceValue == 1 && consecutiveOnes + 1 >= 3) {
            currentPositions[rollerUid] = turnStartPos
            val nextUid = nextPlayerUid(ordered, rollerUid)
            val nextStart = currentPositions[nextUid] ?: 0
            val lastRoll = SnakesLastRoll(
                rollId = rollId,
                rollerUid = rollerUid,
                value = diceValue,
                fromPos = fromPos,
                walkEndPos = fromPos,
                finalPos = turnStartPos,
                eventType = SnakesEventType.TRIPLE_ONE,
                timestamp = nowMs
            )
            val destLabel = if (turnStartPos <= 0) "Start" else "Sq $turnStartPos"
            return SnakesRollResolution(
                lastRoll = lastRoll,
                updatedPositions = currentPositions,
                nextTurnUid = nextUid,
                nextConsecutiveSixes = 0,
                nextTurnStartPos = nextStart,
                nextPhase = SnakesGamePhase.ROLLING,
                nextStatus = SnakesRoomStatus.PLAYING,
                winnerUid = room.game.winnerUid,
                finishOrder = room.game.finishOrder,
                statusText = "$rollerName rolled 3 ONES! Turn burned • Back to $destLabel",
                grantedExtraTurn = false,
                updatedShields = currentShields
            )
        }

        val tentative = fromPos + diceValue
        var walkEndPos: Int
        var finalPos: Int
        var eventType: SnakesEventType
        var bouncedOffFinish = false
        var shieldBlockedSnake = false
        var shieldPickedUp = false
        var boostedForward = false

        if (tentative > targetSquare) {
            if (room.meta.mode == SnakesMode.CLASSIC) {
                // Classic exact-target rule: overshoot stays put
                val nextUid = nextPlayerUid(ordered, rollerUid)
                val nextStart = currentPositions[nextUid] ?: 0
                val lastRoll = SnakesLastRoll(
                    rollId = rollId,
                    rollerUid = rollerUid,
                    value = diceValue,
                    fromPos = fromPos,
                    walkEndPos = fromPos,
                    finalPos = fromPos,
                    eventType = SnakesEventType.OVERSHOOT,
                    timestamp = nowMs
                )
                return SnakesRollResolution(
                    lastRoll = lastRoll,
                    updatedPositions = currentPositions,
                    nextTurnUid = nextUid,
                    nextConsecutiveSixes = 0,
                    nextTurnStartPos = nextStart,
                    nextPhase = SnakesGamePhase.ROLLING,
                    nextStatus = SnakesRoomStatus.PLAYING,
                    winnerUid = room.game.winnerUid,
                    finishOrder = room.game.finishOrder,
                    statusText = "$rollerName needs exact ${targetSquare - fromPos} to crown $targetSquare",
                    grantedExtraTurn = false,
                    updatedShields = currentShields
                )
            } else {
                // Rival Chaos bounce-back off target finish square
                bouncedOffFinish = true
                walkEndPos = (targetSquare - (tentative - targetSquare)).coerceIn(1, targetSquare - 1)
                val snakeTail = preset.snakes[walkEndPos]
                val ladderTop = preset.ladders[walkEndPos]
                when {
                    snakeTail != null -> {
                        val heldShield = (currentShields[rollerUid] ?: 0) > 0
                        if (heldShield) {
                            currentShields[rollerUid] = (currentShields[rollerUid] ?: 1) - 1
                            finalPos = walkEndPos
                            eventType = SnakesEventType.SHIELD_BLOCK
                            shieldBlockedSnake = true
                        } else {
                            finalPos = snakeTail
                            eventType = SnakesEventType.SNAKE
                        }
                    }
                    ladderTop != null -> {
                        finalPos = ladderTop
                        eventType = SnakesEventType.LADDER
                    }
                    else -> {
                        finalPos = walkEndPos
                        eventType = SnakesEventType.BOUNCE
                    }
                }
            }
        } else {
            walkEndPos = tentative
            val ladderTop = preset.ladders[walkEndPos]
            val snakeTail = preset.snakes[walkEndPos]
            when {
                ladderTop != null -> {
                    finalPos = ladderTop
                    eventType = SnakesEventType.LADDER
                }
                snakeTail != null -> {
                    val heldShield = (currentShields[rollerUid] ?: 0) > 0
                    if (heldShield) {
                        currentShields[rollerUid] = (currentShields[rollerUid] ?: 1) - 1
                        finalPos = walkEndPos
                        eventType = SnakesEventType.SHIELD_BLOCK
                        shieldBlockedSnake = true
                    } else {
                        finalPos = snakeTail
                        eventType = SnakesEventType.SNAKE
                    }
                }
                walkEndPos in preset.boostTiles -> {
                    finalPos = (walkEndPos + 2).coerceAtMost(targetSquare)
                    eventType = SnakesEventType.BOOST
                    boostedForward = true
                }
                walkEndPos in preset.shieldTiles -> {
                    finalPos = walkEndPos
                    currentShields[rollerUid] = 1
                    eventType = SnakesEventType.SHIELD_PICKUP
                    shieldPickedUp = true
                }
                else -> {
                    finalPos = walkEndPos
                    eventType = SnakesEventType.NORMAL
                }
            }
        }

        currentPositions[rollerUid] = finalPos

        // Rival Chaos Tile Bump: landing on another player's tile nudges them back 2 tiles
        var bumpedVictimUid = ""
        var bumpedToPos = 0
        var bumpedVictimName = ""
        if (room.meta.mode == SnakesMode.RIVAL_CHAOS && finalPos in 2 until targetSquare) {
            val victim = ordered.firstOrNull { p ->
                p.uid != rollerUid && (currentPositions[p.uid] ?: 0) == finalPos
            }
            if (victim != null) {
                val rawNudge = (finalPos - 2).coerceAtLeast(1)
                val resolvedNudge = preset.ladders[rawNudge]?.takeIf { it < targetSquare }
                    ?: preset.snakes[rawNudge]
                    ?: rawNudge
                currentPositions[victim.uid] = resolvedNudge
                bumpedVictimUid = victim.uid
                bumpedToPos = resolvedNudge
                bumpedVictimName = victim.bestName
                if (eventType == SnakesEventType.NORMAL) {
                    eventType = SnakesEventType.BUMP
                }
            }
        }

        val lastRoll = SnakesLastRoll(
            rollId = rollId,
            rollerUid = rollerUid,
            value = diceValue,
            fromPos = fromPos,
            walkEndPos = walkEndPos,
            finalPos = finalPos,
            eventType = eventType,
            bumpedVictimUid = bumpedVictimUid,
            bumpedToPos = bumpedToPos,
            timestamp = nowMs
        )

        // Victory check
        if (finalPos >= targetSquare) {
            val updatedFinish = (room.game.finishOrder + rollerUid).distinct()
            val remainingByPos = ordered
                .filter { it.uid !in updatedFinish }
                .sortedByDescending { currentPositions[it.uid] ?: 0 }
                .map { it.uid }
            val finalRankings = updatedFinish + remainingByPos
            return SnakesRollResolution(
                lastRoll = lastRoll,
                updatedPositions = currentPositions,
                nextTurnUid = rollerUid,
                nextConsecutiveSixes = 0,
                nextTurnStartPos = targetSquare,
                nextPhase = SnakesGamePhase.FINISHED,
                nextStatus = SnakesRoomStatus.FINISHED,
                winnerUid = rollerUid,
                finishOrder = finalRankings,
                statusText = "$rollerName reached Crown $targetSquare and won!",
                grantedExtraTurn = false,
                updatedShields = currentShields
            )
        }

        // Bonus roll ONLY on rolling 1 (and ladder climb in Rival Chaos) — NEVER on rolling 6!
        val extraRollForOne = diceValue == 1
        val extraRollForLadder = room.meta.mode == SnakesMode.RIVAL_CHAOS && eventType == SnakesEventType.LADDER
        val grantedExtraTurn = extraRollForOne || extraRollForLadder

        val nextUid = if (grantedExtraTurn) rollerUid else nextPlayerUid(ordered, rollerUid)
        val nextOnes = if (extraRollForOne) consecutiveOnes + 1 else 0
        val nextStart = if (extraRollForOne) turnStartPos else (currentPositions[nextUid] ?: 0)

        val statusText = when {
            shieldBlockedSnake ->
                "🛡 Shield saved $rollerName from snake at Sq $walkEndPos!"
            shieldPickedUp ->
                "🛡 $rollerName gained a 1× Snake Shield at Sq $finalPos!"
            boostedForward ->
                "⚡ +2 Boost! $rollerName zoomed $walkEndPos → $finalPos!"
            eventType == SnakesEventType.LADDER && grantedExtraTurn ->
                "$rollerName climbed $walkEndPos → $finalPos! Bonus roll!"
            eventType == SnakesEventType.LADDER ->
                "$rollerName climbed ladder $walkEndPos → $finalPos!"
            eventType == SnakesEventType.SNAKE && bouncedOffFinish ->
                "$rollerName bounced to $walkEndPos & slid down to $finalPos!"
            eventType == SnakesEventType.SNAKE && extraRollForOne ->
                "Ouch! $rollerName slid $walkEndPos → $finalPos • Bonus 1 roll!"
            eventType == SnakesEventType.SNAKE ->
                "Ouch! $rollerName slid $walkEndPos → $finalPos"
            eventType == SnakesEventType.BUMP && extraRollForOne ->
                "$rollerName bumped $bumpedVictimName to Sq $bumpedToPos • Roll again!"
            eventType == SnakesEventType.BUMP ->
                "$rollerName bumped $bumpedVictimName back to Sq $bumpedToPos!"
            eventType == SnakesEventType.BOUNCE ->
                "$rollerName bounced off $targetSquare back to Sq $finalPos"
            bumpedVictimUid.isNotBlank() ->
                "$rollerName hit Sq $finalPos & bumped $bumpedVictimName to $bumpedToPos!"
            extraRollForOne ->
                "$rollerName rolled 1 → Sq $finalPos • Roll again!"
            else ->
                "$rollerName rolled $diceValue → Sq $finalPos"
        }

        return SnakesRollResolution(
            lastRoll = lastRoll,
            updatedPositions = currentPositions,
            nextTurnUid = nextUid,
            nextConsecutiveSixes = nextOnes,
            nextTurnStartPos = nextStart,
            nextPhase = SnakesGamePhase.ROLLING,
            nextStatus = SnakesRoomStatus.PLAYING,
            winnerUid = room.game.winnerUid,
            finishOrder = room.game.finishOrder,
            statusText = statusText,
            grantedExtraTurn = grantedExtraTurn,
            updatedShields = currentShields
        )
    }

    /**
     * Returns the index inside [players] of the next non-left, non-removed player after [currentUid],
     * or `-1` if no active players remain.
     */
    fun getNextActivePlayerIndex(players: List<SnakesPlayer>, currentUid: String): Int {
        if (players.isEmpty()) return -1
        val currentIdx = players.indexOfFirst { it.uid == currentUid }
        if (currentIdx < 0) {
            return players.indexOfFirst { !it.isLeft && !it.removedByHost }
        }
        for (offset in 1..players.size) {
            val candidateIdx = (currentIdx + offset) % players.size
            val candidate = players[candidateIdx]
            if (!candidate.isLeft && !candidate.removedByHost) {
                return candidateIdx
            }
        }
        return -1
    }

    private fun nextPlayerUid(ordered: List<SnakesPlayer>, currentUid: String): String {
        val nextIdx = getNextActivePlayerIndex(ordered, currentUid)
        return if (nextIdx >= 0) ordered[nextIdx].uid else currentUid
    }
}

/**
 * Isolated Firebase Realtime Database repository for Snakes & Ladders (`snakesRooms/{roomCode}`
 * and `snakesInvites/{targetUid}`). Never reads or writes `ludoRooms`.
 */
class SnakesRepository(
    private val rtdbProvider: () -> FirebaseDatabase? = {
        FirebaseProvider.getRealtimeDatabase().getOrNull()
    }
) {
    companion object {
        private const val TAG = "SnakesRepository"
        const val NODE_SNAKES_ROOMS = "snakesRooms"
        const val NODE_SNAKES_INVITES = "snakesInvites"
        private const val CODE_ALPHABET = "0123456789"
        private val codeRng = SecureRandom()
    }

    private fun requireRtdb(): FirebaseDatabase =
        rtdbProvider() ?: throw IllegalStateException("Realtime Database is not available.")

    fun observeServerTimeOffset(): Flow<Long> = callbackFlow {
        val db = rtdbProvider()
        if (db == null) {
            trySend(0L)
            close()
            return@callbackFlow
        }
        val offsetRef = db.getReference(".info/serverTimeOffset")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend((snapshot.value as? Number)?.toLong() ?: 0L)
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Snakes server time offset cancelled: ${error.message}")
            }
        }
        offsetRef.addValueEventListener(listener)
        awaitClose { offsetRef.removeEventListener(listener) }
    }

    private fun generateRoomCode(): String = buildString(4) {
        repeat(4) {
            append(CODE_ALPHABET[codeRng.nextInt(CODE_ALPHABET.length)])
        }
    }

    suspend fun createRoom(
        hostUid: String,
        username: String,
        displayName: String,
        photoUrl: String,
        maxPlayers: Int,
        mode: SnakesMode,
        theme: SnakesBoardTheme,
        gameMode: com.example.ludo.SnakesGameMode = com.example.ludo.SnakesGameMode.CLASSIC_100
    ): Result<String> {
        return try {
            val db = requireRtdb()
            val roomCode = generateRoomCode()
            val nowMs = System.currentTimeMillis()
            val safeName = displayName.trim().ifBlank { username.trim().removePrefix("@").ifBlank { "Player" } }

            val clampedMax = maxPlayers.coerceIn(2, 6)
            val payload = mapOf(
                "meta" to mapOf(
                    "roomCode" to roomCode,
                    "hostUid" to hostUid,
                    "maxPlayers" to clampedMax,
                    "mode" to mode.wire,
                    "gameMode" to gameMode.wire,
                    "boardTheme" to theme.wire,
                    "status" to SnakesRoomStatus.WAITING.wire,
                    "createdAt" to nowMs,
                    "lastActivityAt" to nowMs,
                    "isSoloBot" to false,
                    "hasCustomSeatOrder" to false,
                    "firstTurnMode" to FirstTurnMode.RANDOM.wire
                ),
                "players" to mapOf(
                    hostUid to mapOf(
                        "uid" to hostUid,
                        "username" to username.trim(),
                        "displayName" to safeName,
                        "photoUrl" to photoUrl.trim(),
                        "seat" to 0,
                        "colorIndex" to 0,
                        "isBot" to false,
                        "joinedAt" to nowMs,
                        "isOnline" to true,
                        "lastSeen" to ServerValue.TIMESTAMP,
                        "status" to "ACTIVE",
                        "removedByHost" to false
                    )
                ),
                "positions" to mapOf(hostUid to 0),
                "connected" to mapOf(hostUid to true),
                "game" to mapOf(
                    "turnUid" to hostUid,
                    "phase" to SnakesGamePhase.WAITING.wire,
                    "diceValue" to 0,
                    "consecutiveSixes" to 0,
                    "turnStartPos" to 0,
                    "winnerUid" to "",
                    "finishOrder" to emptyList<String>(),
                    "statusText" to "Waiting for players in #$roomCode…",
                    "turnStartedAt" to nowMs,
                    "turnNumber" to 0
                )
            )

            val roomRef = db.getReference(NODE_SNAKES_ROOMS).child(roomCode)
            roomRef.setValue(payload).await()
            attachDisconnectPresence(roomCode, hostUid)

            AppAuditLogger.log(
                category = AppAuditLogger.CAT_SNAKES,
                action = "SNAKES_ROOM_CREATED",
                actorUid = hostUid,
                actorUsername = username,
                summary = "Created Snakes & Ladders room #$roomCode (${mode.label}, ${theme.label})",
                details = mapOf(
                    "mode" to mode.wire,
                    "boardTheme" to theme.wire,
                    "maxPlayers" to clampedMax
                ),
                roomCode = roomCode
            )
            Result.success(roomCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun joinRoom(
        rawCode: String,
        uid: String,
        username: String,
        displayName: String,
        photoUrl: String
    ): Result<String> {
        val roomCode = rawCode.trim().filter { it.isDigit() }.take(4)
        if (roomCode.length != 4) {
            return Result.failure(IllegalArgumentException("Enter a valid 4-digit room code."))
        }
        return try {
            val db = requireRtdb()
            val roomRef = db.getReference(NODE_SNAKES_ROOMS).child(roomCode)
            val snap = roomRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("Snakes room #$roomCode was not found."))
            }
            val parsed = parseRoom(snap, roomCode)
            if (parsed.meta.status == SnakesRoomStatus.CLOSED) {
                return Result.failure(IllegalStateException("Room #$roomCode is already closed."))
            }
            val nowMs = System.currentTimeMillis()
            val existing = parsed.players[uid]
            if (existing == null) {
                if (parsed.meta.status != SnakesRoomStatus.WAITING) {
                    return Result.failure(IllegalStateException("Match #$roomCode has already started."))
                }
                val activePlayers = parsed.activePlayers
                if (activePlayers.size >= parsed.meta.maxPlayers) {
                    return Result.failure(IllegalStateException("Room #$roomCode is full."))
                }
                val takenSeats = activePlayers.map { it.seat }.toSet()
                val takenColors = activePlayers.map { it.colorIndex }.toSet()
                val freeSeat = (0 until parsed.meta.maxPlayers).firstOrNull { it !in takenSeats }
                    ?: return Result.failure(IllegalStateException("No seats remaining in #$roomCode."))
                val freeColor = if (freeSeat !in takenColors) {
                    freeSeat
                } else {
                    (0..5).firstOrNull { it !in takenColors } ?: freeSeat
                }
                val safeName = displayName.trim().ifBlank { username.trim().removePrefix("@").ifBlank { "Player" } }
                val updates = mapOf<String, Any>(
                    "players/$uid" to mapOf(
                        "uid" to uid,
                        "username" to username.trim(),
                        "displayName" to safeName,
                        "photoUrl" to photoUrl.trim(),
                        "seat" to freeSeat,
                        "colorIndex" to freeColor,
                        "isBot" to false,
                        "joinedAt" to nowMs,
                        "isOnline" to true,
                        "lastSeen" to ServerValue.TIMESTAMP,
                        "status" to "ACTIVE",
                        "removedByHost" to false
                    ),
                    "positions/$uid" to 0,
                    "connected/$uid" to true,
                    "meta/lastActivityAt" to nowMs
                )
                roomRef.commitSeat(snap, updates)
            } else {
                if (existing.isLeft || existing.removedByHost) {
                    return Result.failure(IllegalStateException("You were removed by the room host"))
                }
                roomRef.updateChildren(
                    mapOf(
                        "players/$uid/isOnline" to true,
                        "players/$uid/lastSeen" to ServerValue.TIMESTAMP,
                        "connected/$uid" to true,
                        "meta/lastActivityAt" to nowMs
                    )
                ).await()
            }
            attachDisconnectPresence(roomCode, uid)
            Result.success(roomCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun startMatch(room: SnakesRoom, actorUid: String, actorUsername: String): Result<Unit> {
        return try {
            val ordered = room.activePlayers
            if (ordered.size < 2) {
                return Result.failure(IllegalStateException("Need at least 2 players to start."))
            }
            val db = requireRtdb()
            val roomCode = room.meta.roomCode
            val nowMs = System.currentTimeMillis()
            val firstPlayer = RoomSeatPlanner.resolveSnakesStartingPlayer(
                activePlayers = ordered,
                firstTurnMode = room.meta.firstTurnModeEnum,
                randomIndexPicker = { size -> codeRng.nextInt(size) }
            ) ?: ordered.first()
            val resetPositions = ordered.associate { it.uid to 0 }
            val updates = mapOf<String, Any>(
                "meta/status" to SnakesRoomStatus.PLAYING.wire,
                "meta/lastActivityAt" to nowMs,
                "positions" to resetPositions,
                "game" to mapOf(
                    "turnUid" to firstPlayer.uid,
                    "phase" to SnakesGamePhase.ROLLING.wire,
                    "diceValue" to 0,
                    "consecutiveSixes" to 0,
                    "turnStartPos" to 0,
                    "winnerUid" to "",
                    "finishOrder" to emptyList<String>(),
                    "statusText" to "${firstPlayer.bestName}'s turn — roll 1 to unlock!",
                    "turnStartedAt" to nowMs,
                    "turnNumber" to 0,
                    "lastRoll" to null
                )
            )
            db.getReference(NODE_SNAKES_ROOMS).child(roomCode).updateChildren(updates).await()
            SnakesLaddersDiceEngine.clearRoomState(roomCode)

            AppAuditLogger.log(
                category = AppAuditLogger.CAT_SNAKES,
                action = "SNAKES_MATCH_STARTED",
                actorUid = actorUid,
                actorUsername = actorUsername,
                summary = "Started Snakes & Ladders #$roomCode with ${ordered.size} players",
                details = mapOf(
                    "playerCount" to ordered.size,
                    "mode" to room.meta.mode.wire,
                    "boardTheme" to room.meta.boardTheme.wire
                ),
                roomCode = roomCode
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Host-only atomic RTDB transaction to assign a Snakes & Ladders token color independently of turn order.
     */
    suspend fun assignPlayerColor(
        roomCode: String,
        actorUid: String,
        targetUid: String,
        targetColorIndex: Int
    ): Result<RoomSeatChangeEvent?> {
        return try {
            val db = requireRtdb()
            var committedEvent: RoomSeatChangeEvent? = null
            db.getReference(NODE_SNAKES_ROOMS).child(roomCode).commitRoomTransactionWithRetry { data ->
                val metaData = data.child("meta")
                val hostUid = (metaData.child("hostUid").value as? String).orEmpty()
                val status = SnakesRoomStatus.fromWire(metaData.child("status").value as? String)
                val prevSeq = (metaData.child("lastSeatChange").child("seq").value as? Number)?.toLong() ?: 0L
                val playersMap = parseSnakesPlayersFromMutable(data.child("players"))
                val plan = RoomSeatPlanner.planSnakesColorAssign(
                    hostUid = hostUid,
                    status = status,
                    players = playersMap,
                    actorUid = actorUid,
                    targetUid = targetUid,
                    targetColorIndex = targetColorIndex,
                    prevEventSeq = prevSeq,
                    nowMs = System.currentTimeMillis()
                )
                when (plan) {
                    is SeatPlanResult.Rejected -> RoomTxOutcome.Abort(plan.reason, retryable = false)
                    is SeatPlanResult.NoChange -> {
                        committedEvent = null
                        RoomTxOutcome.Applied
                    }
                    is SeatPlanResult.Applied -> {
                        val mutation = plan.value
                        val updates = LinkedHashMap<String, Any?>()
                        mutation.updatedColors.forEach { (uidKey, colorIdx) ->
                            updates["players/$uidKey/colorIndex"] = colorIdx
                        }
                        updates["meta/hasCustomSeatOrder"] = mutation.hasCustomSeatOrder
                        updates["meta/lastSeatChange"] = mutation.event.toWireMap()
                        updates["meta/lastActivityAt"] = System.currentTimeMillis()
                        data.applyPathUpdates(updates)
                        committedEvent = mutation.event
                        RoomTxOutcome.Applied
                    }
                }
            }
            Result.success(committedEvent)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Host-only atomic RTDB transaction to reorder a player's turn-order seat independently of token color.
     */
    suspend fun movePlayerToSeat(
        roomCode: String,
        actorUid: String,
        targetUid: String,
        targetSeatIndex: Int
    ): Result<RoomSeatChangeEvent?> {
        return try {
            val db = requireRtdb()
            var committedEvent: RoomSeatChangeEvent? = null
            db.getReference(NODE_SNAKES_ROOMS).child(roomCode).commitRoomTransactionWithRetry { data ->
                val metaData = data.child("meta")
                val hostUid = (metaData.child("hostUid").value as? String).orEmpty()
                val status = SnakesRoomStatus.fromWire(metaData.child("status").value as? String)
                val maxPlayers = ((metaData.child("maxPlayers").value as? Number)?.toInt() ?: 4).coerceIn(2, 6)
                val prevSeq = (metaData.child("lastSeatChange").child("seq").value as? Number)?.toLong() ?: 0L
                val playersMap = parseSnakesPlayersFromMutable(data.child("players"))
                val plan = RoomSeatPlanner.planSnakesSeatMove(
                    hostUid = hostUid,
                    status = status,
                    maxPlayers = maxPlayers,
                    players = playersMap,
                    actorUid = actorUid,
                    targetUid = targetUid,
                    targetSeatIndex = targetSeatIndex,
                    prevEventSeq = prevSeq,
                    nowMs = System.currentTimeMillis()
                )
                when (plan) {
                    is SeatPlanResult.Rejected -> RoomTxOutcome.Abort(plan.reason, retryable = false)
                    is SeatPlanResult.NoChange -> {
                        committedEvent = null
                        RoomTxOutcome.Applied
                    }
                    is SeatPlanResult.Applied -> {
                        val mutation = plan.value
                        val updates = LinkedHashMap<String, Any?>()
                        mutation.updatedSeats.forEach { (uidKey, newSeat) ->
                            updates["players/$uidKey/seat"] = newSeat
                        }
                        updates["meta/hasCustomSeatOrder"] = mutation.hasCustomSeatOrder
                        updates["meta/lastSeatChange"] = mutation.event.toWireMap()
                        updates["meta/lastActivityAt"] = System.currentTimeMillis()
                        data.applyPathUpdates(updates)
                        committedEvent = mutation.event
                        RoomTxOutcome.Applied
                    }
                }
            }
            Result.success(committedEvent)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Host-only atomic RTDB transaction to swap two players' turn-order positions and (by default) token colors.
     */
    suspend fun swapPlayersPositionAndColor(
        roomCode: String,
        actorUid: String,
        uidA: String,
        uidB: String,
        swapColors: Boolean = true
    ): Result<RoomSeatChangeEvent?> {
        return try {
            val db = requireRtdb()
            var committedEvent: RoomSeatChangeEvent? = null
            db.getReference(NODE_SNAKES_ROOMS).child(roomCode).commitRoomTransactionWithRetry { data ->
                val metaData = data.child("meta")
                val hostUid = (metaData.child("hostUid").value as? String).orEmpty()
                val status = SnakesRoomStatus.fromWire(metaData.child("status").value as? String)
                val prevSeq = (metaData.child("lastSeatChange").child("seq").value as? Number)?.toLong() ?: 0L
                val playersMap = parseSnakesPlayersFromMutable(data.child("players"))
                val plan = RoomSeatPlanner.planSnakesPlayerSwap(
                    hostUid = hostUid,
                    status = status,
                    players = playersMap,
                    actorUid = actorUid,
                    uidA = uidA,
                    uidB = uidB,
                    swapColors = swapColors,
                    prevEventSeq = prevSeq,
                    nowMs = System.currentTimeMillis()
                )
                when (plan) {
                    is SeatPlanResult.Rejected -> RoomTxOutcome.Abort(plan.reason, retryable = false)
                    is SeatPlanResult.NoChange -> {
                        committedEvent = null
                        RoomTxOutcome.Applied
                    }
                    is SeatPlanResult.Applied -> {
                        val mutation = plan.value
                        val updates = LinkedHashMap<String, Any?>()
                        mutation.updatedSeats.forEach { (uidKey, newSeat) ->
                            updates["players/$uidKey/seat"] = newSeat
                        }
                        mutation.updatedColors.forEach { (uidKey, newColor) ->
                            updates["players/$uidKey/colorIndex"] = newColor
                        }
                        updates["meta/hasCustomSeatOrder"] = mutation.hasCustomSeatOrder
                        updates["meta/lastSeatChange"] = mutation.event.toWireMap()
                        updates["meta/lastActivityAt"] = System.currentTimeMillis()
                        data.applyPathUpdates(updates)
                        committedEvent = mutation.event
                        RoomTxOutcome.Applied
                    }
                }
            }
            Result.success(committedEvent)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateFirstTurnMode(
        roomCode: String,
        actorUid: String,
        mode: FirstTurnMode
    ): Result<Unit> {
        return try {
            val db = requireRtdb()
            db.getReference(NODE_SNAKES_ROOMS).child(roomCode).commitRoomTransactionWithRetry { data ->
                val metaData = data.child("meta")
                val hostUid = (metaData.child("hostUid").value as? String).orEmpty()
                val status = SnakesRoomStatus.fromWire(metaData.child("status").value as? String)
                if (actorUid.isBlank() || actorUid != hostUid) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort(
                        RoomSeatPlanner.ERR_HOST_ONLY,
                        retryable = false
                    )
                }
                if (status != SnakesRoomStatus.WAITING) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort(
                        RoomSeatPlanner.ERR_LOCKED_STARTED,
                        retryable = false
                    )
                }
                data.applyPathUpdates(
                    mapOf(
                        "meta/firstTurnMode" to mode.wire,
                        "meta/lastActivityAt" to System.currentTimeMillis()
                    )
                )
                RoomTxOutcome.Applied
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseSnakesPlayersFromMutable(playersData: MutableData): Map<String, SnakesPlayer> {
        val out = LinkedHashMap<String, SnakesPlayer>()
        for (child in playersData.children) {
            val uid = child.key?.trim().orEmpty()
            if (uid.isBlank()) continue
            val seat = ((child.child("seat").value as? Number)?.toInt() ?: out.size).coerceIn(0, 5)
            val colorIndex = ((child.child("colorIndex").value as? Number)?.toInt() ?: seat).coerceIn(0, 5)
            val statusVal = (child.child("status").value as? String)?.trim().orEmpty().ifBlank { "ACTIVE" }
            val removed = child.child("removedByHost").value as? Boolean ?: false
            out[uid] = SnakesPlayer(
                uid = uid,
                username = (child.child("username").value as? String)?.trim().orEmpty(),
                displayName = (child.child("displayName").value as? String)?.trim().orEmpty(),
                photoUrl = (child.child("photoUrl").value as? String)?.trim().orEmpty(),
                seat = seat,
                status = statusVal,
                removedByHost = removed,
                colorIndex = colorIndex
            )
        }
        return out
    }

    /**
     * Single-commit atomic dice roll + movement + ladder/snake/bump resolution evaluated directly
     * inside RTDB `runTransaction` against the live server snapshot (3x backoff on transient drops).
     */
    suspend fun commitRoll(
        room: SnakesRoom,
        rollerUid: String,
        rollerUsername: String,
        diceValue: Int,
        preset: SnakesBoardPreset
    ): Result<SnakesRollResolution> {
        return try {
            val db = requireRtdb()
            val roomCode = room.meta.roomCode
            val expectedTurnNumber = room.game.turnNumber
            var committedResolution: SnakesRollResolution? = null
            var committedTurnNumber = expectedTurnNumber + 1
            var committedRoomMode = room.meta.mode
            var committedRollerName = room.players[rollerUid]?.bestName ?: "Winner"

            db.getReference(NODE_SNAKES_ROOMS).child(roomCode).commitRoomTransactionWithRetry(
                retryBackoffsMs = longArrayOf(100L, 220L),
                singleAttemptTimeoutMs = 4_500L
            ) { data ->
                val liveRoom = parseRoomFromMutableData(data, roomCode)
                if (liveRoom.meta.status != SnakesRoomStatus.PLAYING ||
                    liveRoom.game.phase != SnakesGamePhase.ROLLING
                ) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Match is not active.", retryable = false)
                }
                if (liveRoom.game.turnUid != rollerUid || liveRoom.game.turnNumber != expectedTurnNumber) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Turn already rolled or advanced.", retryable = false)
                }
                val liveRoller = liveRoom.players[rollerUid]
                if (liveRoller == null || liveRoller.isLeft || liveRoller.removedByHost) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Player is no longer active.", retryable = false)
                }

                val nowMs = System.currentTimeMillis()
                val livePreset = SnakesBoardPresets.forGameMode(liveRoom.meta.boardTheme, liveRoom.meta.gameMode)
                val res = SnakesRulesEngine.resolveRoll(
                    room = liveRoom,
                    rollerUid = rollerUid,
                    diceValue = diceValue,
                    preset = livePreset,
                    nowMs = nowMs
                )
                val nextTurnNumber = liveRoom.game.turnNumber + 1
                val lastRollMap = mapOf(
                    "rollId" to res.lastRoll.rollId,
                    "rollerUid" to res.lastRoll.rollerUid,
                    "value" to res.lastRoll.value,
                    "fromPos" to res.lastRoll.fromPos,
                    "walkEndPos" to res.lastRoll.walkEndPos,
                    "finalPos" to res.lastRoll.finalPos,
                    "eventType" to res.lastRoll.eventType.wire,
                    "bumpedVictimUid" to res.lastRoll.bumpedVictimUid,
                    "bumpedToPos" to res.lastRoll.bumpedToPos,
                    "timestamp" to res.lastRoll.timestamp
                )
                val updates = linkedMapOf<String, Any?>(
                    "meta/lastActivityAt" to nowMs,
                    "meta/status" to res.nextStatus.wire,
                    "positions" to res.updatedPositions,
                    "shields" to res.updatedShields,
                    "game/turnUid" to res.nextTurnUid,
                    "game/phase" to res.nextPhase.wire,
                    "game/diceValue" to diceValue,
                    "game/consecutiveSixes" to res.nextConsecutiveSixes,
                    "game/turnStartPos" to res.nextTurnStartPos,
                    "game/winnerUid" to res.winnerUid,
                    "game/finishOrder" to res.finishOrder,
                    "game/statusText" to res.statusText,
                    "game/turnStartedAt" to nowMs,
                    "game/turnNumber" to nextTurnNumber,
                    "game/lastRoll" to lastRollMap
                )
                data.applyPathUpdates(updates)
                committedResolution = res
                committedTurnNumber = nextTurnNumber
                committedRoomMode = liveRoom.meta.mode
                committedRollerName = liveRoller.bestName
                RoomTxOutcome.Applied
            }

            val res = committedResolution
                ?: return Result.failure(IllegalStateException("Roll transaction did not produce a result."))
            SnakesLaddersDiceEngine.recordOutcome(roomCode, rollerUid, committedTurnNumber, res.lastRoll)

            // Log notable audit milestones (ladder climbs, snake bites, match finish)
            when (res.lastRoll.eventType) {
                SnakesEventType.LADDER -> AppAuditLogger.log(
                    category = AppAuditLogger.CAT_SNAKES,
                    action = "SNAKES_LADDER_CLIMB",
                    actorUid = rollerUid,
                    actorUsername = rollerUsername,
                    summary = "Climbed ladder ${res.lastRoll.walkEndPos} → ${res.lastRoll.finalPos} in #$roomCode",
                    details = mapOf("from" to res.lastRoll.walkEndPos, "to" to res.lastRoll.finalPos),
                    roomCode = roomCode
                )
                SnakesEventType.SNAKE -> AppAuditLogger.log(
                    category = AppAuditLogger.CAT_SNAKES,
                    action = "SNAKES_SNAKE_BITE",
                    actorUid = rollerUid,
                    actorUsername = rollerUsername,
                    summary = "Slid down snake ${res.lastRoll.walkEndPos} → ${res.lastRoll.finalPos} in #$roomCode",
                    details = mapOf("from" to res.lastRoll.walkEndPos, "to" to res.lastRoll.finalPos),
                    roomCode = roomCode
                )
                else -> Unit
            }
            if (res.nextPhase == SnakesGamePhase.FINISHED) {
                AppAuditLogger.log(
                    category = AppAuditLogger.CAT_SNAKES,
                    action = "SNAKES_MATCH_FINISHED",
                    actorUid = rollerUid,
                    actorUsername = rollerUsername,
                    summary = "$committedRollerName won Snakes & Ladders #$roomCode!",
                    details = mapOf("turns" to committedTurnNumber, "mode" to committedRoomMode.wire),
                    roomCode = roomCode
                )
            }
            Result.success(res)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseRoomFromMutableData(snap: MutableData, fallbackCode: String): SnakesRoom {
        val metaSnap = snap.child("meta")
        val meta = SnakesRoomMeta(
            roomCode = (metaSnap.child("roomCode").value as? String)?.trim()?.ifBlank { fallbackCode } ?: fallbackCode,
            hostUid = (metaSnap.child("hostUid").value as? String)?.trim().orEmpty(),
            maxPlayers = ((metaSnap.child("maxPlayers").value as? Number)?.toInt() ?: 4).coerceIn(2, 6),
            mode = SnakesMode.fromWire(metaSnap.child("mode").value as? String),
            gameMode = com.example.ludo.SnakesGameMode.fromWire(metaSnap.child("gameMode").value as? String),
            boardTheme = SnakesBoardTheme.fromWire(metaSnap.child("boardTheme").value as? String),
            status = SnakesRoomStatus.fromWire(metaSnap.child("status").value as? String),
            createdAt = (metaSnap.child("createdAt").value as? Number)?.toLong() ?: 0L,
            lastActivityAt = (metaSnap.child("lastActivityAt").value as? Number)?.toLong() ?: 0L,
            closedAt = (metaSnap.child("closedAt").value as? Number)?.toLong() ?: 0L,
            closedReason = (metaSnap.child("closedReason").value as? String)?.trim().orEmpty(),
            isSoloBot = metaSnap.child("isSoloBot").value as? Boolean ?: false
        )

        val connected = LinkedHashSet<String>()
        snap.child("connected").children.forEach { child ->
            val cUid = child.key?.trim().orEmpty()
            if (cUid.isNotBlank() && child.value == true) {
                connected.add(cUid)
            }
        }

        val players = LinkedHashMap<String, SnakesPlayer>()
        snap.child("players").children.forEach { child ->
            val pUid = child.key?.trim().orEmpty()
            if (pUid.isBlank()) return@forEach
            val isBot = child.child("isBot").value as? Boolean ?: false
            val onlineRaw = child.child("isOnline").value as? Boolean
            val isOnlineVal = onlineRaw ?: (isBot || (pUid in connected))
            val statusVal = (child.child("status").value as? String)?.trim().orEmpty().ifBlank { "ACTIVE" }
            val removedFlag = child.child("removedByHost").value as? Boolean ?: false
            players[pUid] = SnakesPlayer(
                uid = pUid,
                username = (child.child("username").value as? String)?.trim().orEmpty(),
                displayName = (child.child("displayName").value as? String)?.trim().orEmpty(),
                photoUrl = (child.child("photoUrl").value as? String)?.trim().orEmpty(),
                seat = ((child.child("seat").value as? Number)?.toInt() ?: players.size).coerceIn(0, 5),
                isBot = isBot,
                joinedAt = (child.child("joinedAt").value as? Number)?.toLong() ?: 0L,
                isOnline = isOnlineVal && !removedFlag && !statusVal.equals("LEFT", ignoreCase = true),
                lastSeen = (child.child("lastSeen").value as? Number)?.toLong() ?: 0L,
                status = statusVal,
                removedByHost = removedFlag
            )
        }

        val positions = LinkedHashMap<String, Int>()
        snap.child("positions").children.forEach { child ->
            val pUid = child.key?.trim().orEmpty()
            if (pUid.isNotBlank()) {
                positions[pUid] = ((child.value as? Number)?.toInt() ?: 0).coerceIn(0, meta.gameMode.targetSquare)
            }
        }
        players.values.filter { !it.isLeft }.forEach { p -> positions.putIfAbsent(p.uid, 0) }

        val shields = LinkedHashMap<String, Int>()
        snap.child("shields").children.forEach { child ->
            val sUid = child.key?.trim().orEmpty()
            if (sUid.isNotBlank()) {
                shields[sUid] = ((child.value as? Number)?.toInt() ?: 0).coerceIn(0, 3)
            }
        }

        val gameSnap = snap.child("game")
        val finishOrder = gameSnap.child("finishOrder").children
            .mapNotNull { it.value as? String }
            .filter { it.isNotBlank() }

        val game = SnakesGameState(
            turnUid = (gameSnap.child("turnUid").value as? String)?.trim().orEmpty(),
            phase = SnakesGamePhase.fromWire(gameSnap.child("phase").value as? String),
            diceValue = (gameSnap.child("diceValue").value as? Number)?.toInt() ?: 0,
            consecutiveSixes = (gameSnap.child("consecutiveSixes").value as? Number)?.toInt() ?: 0,
            turnStartPos = (gameSnap.child("turnStartPos").value as? Number)?.toInt() ?: 0,
            winnerUid = (gameSnap.child("winnerUid").value as? String)?.trim().orEmpty(),
            finishOrder = finishOrder,
            statusText = (gameSnap.child("statusText").value as? String)?.trim().orEmpty(),
            turnStartedAt = (gameSnap.child("turnStartedAt").value as? Number)?.toLong() ?: 0L,
            turnNumber = (gameSnap.child("turnNumber").value as? Number)?.toInt() ?: 0
        )

        return SnakesRoom(
            meta = meta,
            players = players,
            positions = positions,
            shields = shields,
            connectedUids = connected,
            game = game
        )
    }

    suspend fun updateRoomTheme(roomCode: String, theme: SnakesBoardTheme): Result<Unit> = runCatching {
        val db = requireRtdb()
        db.getReference(NODE_SNAKES_ROOMS).child(roomCode)
            .updateChildren(
                mapOf(
                    "meta/boardTheme" to theme.wire,
                    "meta/lastActivityAt" to System.currentTimeMillis()
                )
            ).await()
    }

    suspend fun sendReaction(roomCode: String, uid: String, emoji: String): Result<Unit> = runCatching {
        val db = requireRtdb()
        val nowMs = System.currentTimeMillis()
        db.getReference(NODE_SNAKES_ROOMS).child(roomCode)
            .child("reactions").child(uid)
            .setValue(mapOf("emoji" to emoji, "timestamp" to nowMs))
            .await()
    }

    suspend fun sendChatMessage(
        roomCode: String,
        senderUid: String,
        senderName: String,
        seat: Int,
        text: String,
        isSticker: Boolean = false
    ): Result<Unit> = runCatching {
        val clean = text.trim()
        if (clean.isBlank()) return@runCatching
        val db = requireRtdb()
        val nowMs = System.currentTimeMillis()
        val roomChatRef = db.getReference(NODE_SNAKES_ROOMS).child(roomCode).child("chat")
        val chatRef = roomChatRef.push()
        val maxLen = if (isSticker || clean.startsWith("http://") || clean.startsWith("https://")) 600 else 240
        chatRef.setValue(
            mapOf(
                "senderUid" to senderUid,
                "senderName" to senderName.ifBlank { "Player" },
                "seat" to seat,
                "text" to clean.take(maxLen),
                "isSticker" to isSticker,
                "timestamp" to nowMs
            )
        ).await()
        pruneRoomChat(roomChatRef)
    }

    suspend fun sendInvites(
        targetUids: List<String>,
        roomCode: String,
        fromUid: String,
        fromName: String,
        mode: SnakesMode,
        theme: SnakesBoardTheme
    ) {
        val db = rtdbProvider() ?: return
        val nowMs = System.currentTimeMillis()
        val normalizedCode = roomCode.trim().uppercase()
        val cleanTargets = targetUids.distinct().filter { it.isNotBlank() && it != fromUid }
        cleanTargets.forEach { targetUid ->
            runCatching {
                db.getReference(NODE_SNAKES_INVITES).child(targetUid).push()
                    .setValue(
                        mapOf(
                            "roomCode" to normalizedCode,
                            "fromUid" to fromUid,
                            "fromName" to fromName.ifBlank { "A friend" },
                            "mode" to mode.wire,
                            "theme" to theme.wire,
                            "timestamp" to nowMs
                        )
                    ).await()
            }
        }
        if (cleanTargets.isNotEmpty()) {
            com.example.data.PushDispatcher.notifyGameInvite(
                gameType = "snakes",
                roomCode = normalizedCode,
                senderId = fromUid,
                senderName = fromName.ifBlank { "A friend" },
                recipientUids = cleanTargets,
                preview = "Jump straight into Snakes & Ladders room #$normalizedCode"
            )
        }
    }

    suspend fun leaveRoomCleanly(
        room: SnakesRoom?,
        uid: String,
        username: String
    ) {
        val roomCode = room?.meta?.roomCode?.trim()?.uppercase().orEmpty()
        if (roomCode.isBlank()) return
        val db = rtdbProvider() ?: return
        val roomRef = db.getReference(NODE_SNAKES_ROOMS).child(roomCode)
        val nowMs = System.currentTimeMillis()
        runCatching {
            roomRef.child("connected").child(uid).onDisconnect().cancel().await()
            roomRef.child("connected").child(uid).removeValue().await()

            val remainingConnected = room?.connectedUids.orEmpty() - uid
            val remainingPlayers = room?.players.orEmpty().keys - uid
            val shouldClose = remainingConnected.isEmpty() ||
                (room?.meta?.status == SnakesRoomStatus.WAITING && room.meta.hostUid == uid && remainingPlayers.isEmpty())

            if (shouldClose) {
                roomRef.updateChildren(
                    mapOf(
                        "meta/status" to SnakesRoomStatus.CLOSED.wire,
                        "meta/closedAt" to nowMs,
                        "meta/closedReason" to "All players left",
                        "meta/lastActivityAt" to nowMs,
                        "game/phase" to SnakesGamePhase.CLOSED.wire
                    )
                ).await()
                AppAuditLogger.log(
                    category = AppAuditLogger.CAT_SNAKES,
                    action = "SNAKES_ROOM_CLOSED",
                    actorUid = uid,
                    actorUsername = username,
                    summary = "Closed Snakes & Ladders room #$roomCode",
                    roomCode = roomCode
                )
            } else if (room?.meta?.status == SnakesRoomStatus.WAITING) {
                val updates = mutableMapOf<String, Any?>(
                    "players/$uid" to null,
                    "positions/$uid" to null,
                    "meta/lastActivityAt" to nowMs
                )
                if (room.meta.hostUid == uid) {
                    val nextHost = room.orderedPlayers.firstOrNull { it.uid != uid }?.uid
                    if (!nextHost.isNullOrBlank()) {
                        updates["meta/hostUid"] = nextHost
                    }
                }
                roomRef.updateChildren(updates).await()
            } else if (room?.meta?.status == SnakesRoomStatus.PLAYING && room.game.turnUid == uid) {
                val nextActive = room.activePlayers.firstOrNull { it.uid != uid && it.uid in remainingConnected }
                    ?: room.activePlayers.firstOrNull { it.uid != uid }
                if (nextActive != null) {
                    roomRef.updateChildren(
                        mapOf(
                            "game/turnUid" to nextActive.uid,
                            "game/consecutiveSixes" to 0,
                            "game/turnStartedAt" to nowMs,
                            "meta/lastActivityAt" to nowMs
                        )
                    ).await()
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "leaveRoomCleanly failed for #$roomCode: ${err.message}")
        }
    }

    fun attachDisconnectPresence(roomCode: String, uid: String) {
        val db = rtdbProvider() ?: return
        runCatching {
            val roomRef = db.getReference(NODE_SNAKES_ROOMS).child(roomCode)
            val connRef = roomRef.child("connected").child(uid)
            connRef.onDisconnect().removeValue()
            connRef.setValue(true)

            val playerRef = roomRef.child("players").child(uid)
            playerRef.onDisconnect().updateChildren(
                mapOf(
                    "isOnline" to false,
                    "lastSeen" to ServerValue.TIMESTAMP
                )
            )
            playerRef.updateChildren(
                mapOf(
                    "isOnline" to true,
                    "lastSeen" to ServerValue.TIMESTAMP
                )
            )
        }
    }

    /**
     * Room Creator (Host) ONLY: removes a player cleanly from Snakes & Ladders.
     * - Sets `status = "LEFT"`, `removedByHost = true`, `isOnline = false`, clears position.
     * - Strictly NO AI ever takes turns for them.
     * - Auto-wins if only 1 active player remains during PLAYING, or advances turn if kicked player held it.
     */
    suspend fun removePlayerByHost(
        room: SnakesRoom,
        hostUid: String,
        targetUid: String
    ): Result<String> {
        return try {
            if (room.meta.hostUid != hostUid) {
                return Result.failure(IllegalStateException("Only the room host can remove players."))
            }
            if (targetUid.isBlank() || targetUid == hostUid) {
                return Result.failure(IllegalStateException("Cannot remove the room host."))
            }
            val target = room.players[targetUid]
                ?: return Result.failure(IllegalStateException("Player not found in room."))
            if (target.isLeft) return Result.success(target.handle)

            val db = requireRtdb()
            val roomCode = room.meta.roomCode
            val nowMs = System.currentTimeMillis()
            val remainingActive = room.activePlayers.filter { it.uid != targetUid }

            val updates = linkedMapOf<String, Any?>(
                "players/$targetUid/status" to "LEFT",
                "players/$targetUid/removedByHost" to true,
                "players/$targetUid/isOnline" to false,
                "players/$targetUid/lastSeen" to ServerValue.TIMESTAMP,
                "connected/$targetUid" to null,
                "positions/$targetUid" to null,
                "meta/lastActivityAt" to nowMs
            )

            if (room.meta.status == SnakesRoomStatus.PLAYING && room.game.phase != SnakesGamePhase.FINISHED) {
                if (remainingActive.size <= 1) {
                    val winner = remainingActive.firstOrNull()
                    val winnerUid = winner?.uid.orEmpty()
                    val winnerName = winner?.bestName ?: "Winner"
                    updates["meta/status"] = SnakesRoomStatus.FINISHED.wire
                    updates["game/phase"] = SnakesGamePhase.FINISHED.wire
                    updates["game/winnerUid"] = winnerUid
                    updates["game/finishOrder"] = if (winnerUid.isNotBlank()) listOf(winnerUid) else emptyList<String>()
                    updates["game/statusText"] = "$winnerName wins as the last active player!"
                    updates["game/turnStartedAt"] = nowMs
                    updates["game/turnNumber"] = room.game.turnNumber + 1
                } else if (room.game.turnUid == targetUid) {
                    val orderedAll = room.orderedPlayers
                    val nextIdx = SnakesRulesEngine.getNextActivePlayerIndex(orderedAll, targetUid)
                    val nextPlayer = if (nextIdx >= 0 && orderedAll[nextIdx].uid != targetUid) {
                        orderedAll[nextIdx]
                    } else {
                        remainingActive.first()
                    }
                    updates["game/turnUid"] = nextPlayer.uid
                    updates["game/consecutiveSixes"] = 0
                    updates["game/turnStartPos"] = room.positions[nextPlayer.uid] ?: 0
                    updates["game/turnStartedAt"] = nowMs
                    updates["game/turnNumber"] = room.game.turnNumber + 1
                    updates["game/statusText"] = "${target.bestName} left • ${nextPlayer.bestName}'s turn"
                }
            }

            db.getReference(NODE_SNAKES_ROOMS).child(roomCode).updateChildren(updates).await()
            Result.success(target.handle)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeRoom(roomCode: String): Flow<Result<SnakesRoom?>> = callbackFlow {
        val db = rtdbProvider()
        if (db == null) {
            trySend(Result.failure(IllegalStateException("Realtime Database is not available.")))
            close()
            return@callbackFlow
        }
        val normalized = roomCode.trim().uppercase()
        val ref = db.getReference(NODE_SNAKES_ROOMS).child(normalized)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) {
                    trySend(Result.success(null))
                } else {
                    trySend(Result.success(parseRoom(snapshot, normalized)))
                }
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(Result.failure(Exception("RTDB snakesRooms/$normalized cancelled: ${error.message}", error.toException())))
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    fun parseRoom(snap: DataSnapshot, fallbackCode: String): SnakesRoom {
        val metaSnap = snap.child("meta")
        val meta = SnakesRoomMeta(
            roomCode = (metaSnap.child("roomCode").value as? String)?.trim()?.ifBlank { fallbackCode } ?: fallbackCode,
            hostUid = (metaSnap.child("hostUid").value as? String)?.trim().orEmpty(),
            maxPlayers = ((metaSnap.child("maxPlayers").value as? Number)?.toInt() ?: 4).coerceIn(2, 6),
            mode = SnakesMode.fromWire(metaSnap.child("mode").value as? String),
            gameMode = com.example.ludo.SnakesGameMode.fromWire(metaSnap.child("gameMode").value as? String),
            boardTheme = SnakesBoardTheme.fromWire(metaSnap.child("boardTheme").value as? String),
            status = SnakesRoomStatus.fromWire(metaSnap.child("status").value as? String),
            createdAt = (metaSnap.child("createdAt").value as? Number)?.toLong() ?: 0L,
            lastActivityAt = (metaSnap.child("lastActivityAt").value as? Number)?.toLong() ?: 0L,
            closedAt = (metaSnap.child("closedAt").value as? Number)?.toLong() ?: 0L,
            closedReason = (metaSnap.child("closedReason").value as? String)?.trim().orEmpty(),
            isSoloBot = metaSnap.child("isSoloBot").value as? Boolean ?: false,
            hasCustomSeatOrder = metaSnap.child("hasCustomSeatOrder").value as? Boolean ?: false,
            firstTurnMode = (metaSnap.child("firstTurnMode").value as? String)?.trim().orEmpty().ifBlank { FirstTurnMode.RANDOM.wire },
            lastSeatChange = RoomSeatChangeEvent.fromSnapshot(metaSnap.child("lastSeatChange"))
        )

        val connected = LinkedHashSet<String>()
        snap.child("connected").children.forEach { child ->
            val cUid = child.key?.trim().orEmpty()
            if (cUid.isNotBlank() && child.value == true) {
                connected.add(cUid)
            }
        }

        val players = LinkedHashMap<String, SnakesPlayer>()
        snap.child("players").children.forEach { child ->
            val pUid = child.key?.trim().orEmpty()
            if (pUid.isBlank()) return@forEach
            val isBot = child.child("isBot").value as? Boolean ?: false
            val isOnlineVal = if (child.hasChild("isOnline")) {
                child.child("isOnline").value as? Boolean ?: (pUid in connected)
            } else {
                isBot || (pUid in connected)
            }
            val statusVal = (child.child("status").value as? String)?.trim().orEmpty().ifBlank { "ACTIVE" }
            val removedFlag = child.child("removedByHost").value as? Boolean ?: false
            val parsedSeat = ((child.child("seat").value as? Number)?.toInt() ?: players.size).coerceIn(0, 5)
            val parsedColor = ((child.child("colorIndex").value as? Number)?.toInt() ?: parsedSeat).coerceIn(0, 5)
            players[pUid] = SnakesPlayer(
                uid = pUid,
                username = (child.child("username").value as? String)?.trim().orEmpty(),
                displayName = (child.child("displayName").value as? String)?.trim().orEmpty(),
                photoUrl = (child.child("photoUrl").value as? String)?.trim().orEmpty(),
                seat = parsedSeat,
                isBot = isBot,
                joinedAt = (child.child("joinedAt").value as? Number)?.toLong() ?: 0L,
                isOnline = isOnlineVal && !removedFlag && !statusVal.equals("LEFT", ignoreCase = true),
                lastSeen = (child.child("lastSeen").value as? Number)?.toLong() ?: 0L,
                status = statusVal,
                removedByHost = removedFlag,
                colorIndex = parsedColor
            )
        }

        val positions = LinkedHashMap<String, Int>()
        snap.child("positions").children.forEach { child ->
            val pUid = child.key?.trim().orEmpty()
            if (pUid.isNotBlank()) {
                positions[pUid] = ((child.value as? Number)?.toInt() ?: 0).coerceIn(0, meta.gameMode.targetSquare)
            }
        }
        players.values.filter { !it.isLeft }.forEach { p -> positions.putIfAbsent(p.uid, 0) }

        val shields = LinkedHashMap<String, Int>()
        snap.child("shields").children.forEach { child ->
            val sUid = child.key?.trim().orEmpty()
            if (sUid.isNotBlank()) {
                shields[sUid] = ((child.value as? Number)?.toInt() ?: 0).coerceIn(0, 3)
            }
        }

        val gameSnap = snap.child("game")
        val lastRollSnap = gameSnap.child("lastRoll")
        val lastRoll = if (lastRollSnap.exists()) {
            SnakesLastRoll(
                rollId = (lastRollSnap.child("rollId").value as? String)?.trim().orEmpty(),
                rollerUid = (lastRollSnap.child("rollerUid").value as? String)?.trim().orEmpty(),
                value = (lastRollSnap.child("value").value as? Number)?.toInt() ?: 0,
                fromPos = (lastRollSnap.child("fromPos").value as? Number)?.toInt() ?: 0,
                walkEndPos = (lastRollSnap.child("walkEndPos").value as? Number)?.toInt() ?: 0,
                finalPos = (lastRollSnap.child("finalPos").value as? Number)?.toInt() ?: 0,
                eventType = SnakesEventType.fromWire(lastRollSnap.child("eventType").value as? String),
                bumpedVictimUid = (lastRollSnap.child("bumpedVictimUid").value as? String)?.trim().orEmpty(),
                bumpedToPos = (lastRollSnap.child("bumpedToPos").value as? Number)?.toInt() ?: 0,
                timestamp = (lastRollSnap.child("timestamp").value as? Number)?.toLong() ?: 0L
            )
        } else {
            null
        }

        val finishOrder = gameSnap.child("finishOrder").children
            .mapNotNull { it.value as? String }
            .filter { it.isNotBlank() }

        val game = SnakesGameState(
            turnUid = (gameSnap.child("turnUid").value as? String)?.trim().orEmpty(),
            phase = SnakesGamePhase.fromWire(gameSnap.child("phase").value as? String),
            diceValue = (gameSnap.child("diceValue").value as? Number)?.toInt() ?: 0,
            consecutiveSixes = (gameSnap.child("consecutiveSixes").value as? Number)?.toInt() ?: 0,
            turnStartPos = (gameSnap.child("turnStartPos").value as? Number)?.toInt() ?: 0,
            winnerUid = (gameSnap.child("winnerUid").value as? String)?.trim().orEmpty(),
            finishOrder = finishOrder,
            statusText = (gameSnap.child("statusText").value as? String)?.trim().orEmpty(),
            turnStartedAt = (gameSnap.child("turnStartedAt").value as? Number)?.toLong() ?: 0L,
            turnNumber = (gameSnap.child("turnNumber").value as? Number)?.toInt() ?: 0,
            lastRoll = lastRoll
        )

        val reactions = LinkedHashMap<String, SnakesReaction>()
        snap.child("reactions").children.forEach { child ->
            val rUid = child.key?.trim().orEmpty()
            val emoji = (child.child("emoji").value as? String)?.trim().orEmpty()
            val ts = (child.child("timestamp").value as? Number)?.toLong() ?: 0L
            if (rUid.isNotBlank() && emoji.isNotBlank()) {
                reactions[rUid] = SnakesReaction(uid = rUid, emoji = emoji, timestamp = ts)
            }
        }

        val chatMessages = snap.child("chat").children.mapNotNull { child ->
            val id = child.key?.trim().orEmpty()
            val text = (child.child("text").value as? String)?.trim().orEmpty()
            if (id.isBlank() || text.isBlank()) return@mapNotNull null
            SnakesChatMessage(
                id = id,
                senderUid = (child.child("senderUid").value as? String)?.trim().orEmpty(),
                senderName = (child.child("senderName").value as? String)?.trim().orEmpty(),
                seat = ((child.child("seat").value as? Number)?.toInt() ?: 0).coerceIn(0, 5),
                text = text,
                isSticker = child.child("isSticker").value as? Boolean ?: false,
                timestamp = (child.child("timestamp").value as? Number)?.toLong() ?: 0L
            )
        }.sortedBy { it.timestamp }.takeLast(MAX_ROOM_CHAT_MESSAGES)

        return SnakesRoom(
            meta = meta,
            players = players,
            positions = positions,
            shields = shields,
            connectedUids = connected,
            game = game,
            reactions = reactions,
            chatMessages = chatMessages
        )
    }
}
