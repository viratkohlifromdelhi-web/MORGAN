package com.example.ludo

import android.util.Log
import com.example.data.DiagnosticErrorFormatter
import com.example.data.FirebaseProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlin.random.Random

sealed interface LudoRoomMetaEvent {
    data class Loaded(val meta: LudoRoomMeta, val players: Map<String, LudoPlayer>) : LudoRoomMetaEvent
    data object Missing : LudoRoomMetaEvent
    data class ParseError(val message: String) : LudoRoomMetaEvent
    data class ReadError(val message: String) : LudoRoomMetaEvent
}

data class LudoStartMatchResult(
    val roomCode: String,
    val meta: LudoRoomMeta,
    val players: Map<String, LudoPlayer>,
    val game: LudoGameState
)

/**
 * Ultra-low-latency Firebase Realtime Database repository for multiplayer Ludo.
 *
 * Keeps meta+players, game state, and in-game chat strictly decoupled on separate listeners
 * so chat messages never trigger board recompositions.
 * Uses FirebaseProvider.rtdb() with an explicit RTDB URL so it NEVER crashes when google-services.json
 * lacks a firebase_url field, and routes EVERY read/write/transaction/listener through [roomRef].
 */
class LudoRepository(
    private val databaseProvider: () -> FirebaseDatabase = {
        FirebaseProvider.rtdb()
    }
) {
    private var cachedDatabase: FirebaseDatabase? = null

    private fun requireDatabase(): FirebaseDatabase {
        cachedDatabase?.let { return it }
        val db = databaseProvider()
        cachedDatabase = db
        return db
    }

    private val transactionMutex = Mutex()

    /**
     * Single unified RTDB room reference helper used by every read, write, transaction, and listener.
     */
    fun roomRef(roomCode: String): DatabaseReference =
        requireDatabase().getReference("ludoRooms").child(roomCode.trim().uppercase())

    /**
     * Intentionally a no-op: calling keepSynced(true) on a parent node that has child queries
     * or transactions triggers a fatal AssertionError ("listen() called twice for same QuerySpec")
     * inside Firebase Database Android SDK 23.0.0.
     */
    @Suppress("UNUSED_PARAMETER")
    fun setRoomKeepSynced(roomCode: String, synced: Boolean) = Unit

    private var activePresenceRef: DatabaseReference? = null
    private var activeConnectedListener: ValueEventListener? = null
    private var activePresencePlayerRef: DatabaseReference? = null

    fun observeServerTimeOffset(): Flow<Long> = callbackFlow {
        val db = runCatching { requireDatabase() }.getOrNull()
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
                Log.w(TAG, "Server time offset cancelled: ${error.message}")
            }
        }
        offsetRef.addValueEventListener(listener)
        awaitClose { offsetRef.removeEventListener(listener) }
    }

    fun attachPresence(roomCode: String, uid: String) {
        detachPresence()
        val code = roomCode.trim().uppercase()
        if (code.isBlank() || uid.isBlank()) return
        val db = runCatching { requireDatabase() }.getOrNull() ?: return
        val connectedRef = db.getReference(".info/connected")
        // Only mark players/{uid}/online = false on disconnect; NEVER delete the room node automatically.
        val onlineRef = roomRef(code).child("players").child(uid).child("online")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val connected = (snapshot.value as? Boolean) == true
                if (connected) {
                    onlineRef.onDisconnect().setValue(false)
                    onlineRef.setValue(true)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Presence listener cancelled: ${error.message}")
            }
        }
        connectedRef.addValueEventListener(listener)
        activePresenceRef = connectedRef
        activeConnectedListener = listener
        activePresencePlayerRef = onlineRef
    }

    fun detachPresence() {
        val ref = activePresenceRef
        val listener = activeConnectedListener
        if (ref != null && listener != null) {
            ref.removeEventListener(listener)
        }
        runCatching { activePresencePlayerRef?.onDisconnect()?.cancel() }
        activePresenceRef = null
        activeConnectedListener = null
        activePresencePlayerRef = null
    }

    suspend fun createRoom(
        hostUid: String,
        username: String,
        displayName: String,
        photoUrl: String,
        maxPlayers: Int,
        allowCustomDiceForAll: Boolean = false,
        mode: LudoGameMode = LudoGameMode.CLASSIC,
        boardTheme: LudoBoardTheme = LudoBoardTheme.ROYAL_CLASSIC
    ): Result<String> {
        val clampedMax = maxPlayers.coerceIn(2, 4)
        val activeUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
        if (activeUser == null) {
            return Result.failure(
                IllegalStateException("FirebaseAuthException: You are not signed in (currentUser is null). Sign in before creating a Ludo room.")
            )
        }
        return try {
            val roomCode = withTimeout(RTDB_OP_TIMEOUT_MS) {
                var chosenCode: String? = null
                repeat(5) {
                    val candidate = LudoEngine.generateRoomCode().trim().uppercase()
                    val snap = roomRef(candidate).child("meta").get().await()
                    if (!snap.exists()) {
                        chosenCode = candidate
                        return@repeat
                    }
                }
                val allocated = chosenCode?.trim()?.uppercase()
                    ?: throw IllegalStateException("Could not allocate a unique room code. Try again.")

                val seats = LudoEngine.seatOrderForMaxPlayers(clampedMax)
                val initialMatchId = "${allocated}_${System.currentTimeMillis()}"
                val initialGame = LudoGameState(
                    seq = 0L,
                    matchId = initialMatchId,
                    turnSeat = seats.first(),
                    phase = LudoGamePhase.ROLL,
                    diceValue = 0,
                    consecutiveSixes = 0,
                    turnStartedAt = 0L,
                    tokens = LudoGameState.initialTokenMap(seats, mode),
                    lastAction = LudoLastAction(),
                    finishOrder = emptyList(),
                    winners = emptyList(),
                    captures = emptyMap(),
                    sixes = emptyMap(),
                    pity = emptyMap()
                )

                val payload = mapOf(
                    "meta" to mapOf(
                        "roomCode" to allocated,
                        "hostUid" to hostUid,
                        "maxPlayers" to clampedMax,
                        "status" to LudoRoomStatus.WAITING.wire,
                        "mode" to mode.wire,
                        "boardTheme" to boardTheme.wire,
                        "allowCustomDiceForAll" to allowCustomDiceForAll,
                        "createdAt" to ServerValue.TIMESTAMP
                    ),
                    "players" to mapOf(
                        hostUid to mapOf(
                            "uid" to hostUid,
                            "username" to username,
                            "displayName" to displayName.ifBlank { username.ifBlank { "Host" } },
                            "photoUrl" to photoUrl,
                            "seat" to 0,
                            "ready" to true,
                            "online" to true,
                            "missedTurns" to 0
                        )
                    ),
                    "game" to gameStateToWireMap(initialGame, useServerTurnTimestamp = true)
                )

                val targetRef = roomRef(allocated)
                targetRef.setValue(payload).await()
                allocated
            }
            attachPresence(roomCode, hostUid)
            Result.success(roomCode)
        } catch (t: Throwable) {
            Log.e(TAG, "createRoom failed", t)
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    suspend fun joinRoom(
        rawCode: String,
        uid: String,
        username: String,
        displayName: String,
        photoUrl: String
    ): Result<String> {
        val roomCode = LudoEngine.normalizeRoomCode(rawCode)
        if (!LudoEngine.isValidRoomCode(roomCode)) {
            return Result.failure(IllegalArgumentException("Enter a valid 6-character room code."))
        }
        val activeUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
        if (activeUser == null) {
            return Result.failure(
                IllegalStateException("FirebaseAuthException: You are not signed in (currentUser is null). Sign in before joining a Ludo room.")
            )
        }

        return try {
            val targetRef = roomRef(roomCode)
            // Explicit check before modifying so users get accurate feedback and seated players rejoin cleanly
            val initialSnap = withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.get().await()
            }
            if (!initialSnap.exists() || !initialSnap.child("meta").exists()) {
                return Result.failure(IllegalStateException("Room $roomCode was not found."))
            }

            val meta = parseMetaFromSnapshot(initialSnap.child("meta"), fallbackCode = roomCode)
            val maxPlayers = meta.maxPlayers.coerceIn(2, 4)

            // Fast non-destructive rejoin path for players already seated in this room
            val existingPlayersSnap = parsePlayersFromSnapshot(initialSnap.child("players"))
            val alreadySeated = existingPlayersSnap[uid] ?: existingPlayersSnap.values.firstOrNull { it.uid == uid }
            if (alreadySeated != null) {
                val playerKey = initialSnap.child("players").children
                    .firstOrNull { it.key == uid || (it.child("uid").value as? String) == uid }
                    ?.key ?: uid
                withTimeout(RTDB_OP_TIMEOUT_MS) {
                    targetRef.child("players").child(playerKey).updateChildren(
                        mapOf(
                            "online" to true,
                            "displayName" to displayName.ifBlank { alreadySeated.displayName },
                            "photoUrl" to photoUrl.ifBlank { alreadySeated.photoUrl }
                        )
                    ).await()
                }
                attachPresence(roomCode, uid)
                return Result.success(roomCode)
            }

            if (meta.status != LudoRoomStatus.WAITING) {
                return Result.failure(IllegalStateException("Match already started in room $roomCode."))
            }

            if (existingPlayersSnap.size >= maxPlayers) {
                return Result.failure(IllegalStateException("Room $roomCode is already full ($maxPlayers/$maxPlayers)."))
            }

            val occupiedSeats = existingPlayersSnap.values.map { it.seat }.toSet()
            val assignedSeat = LudoEngine.nextAvailableSeat(maxPlayers, occupiedSeats)
                ?: return Result.failure(IllegalStateException("No available seats left in room $roomCode."))

            // Targeted leaf write on `players/$uid` — never runs a transaction on root `ludoRooms/{code}`
            withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.child("players").child(uid).setValue(
                    mapOf(
                        "uid" to uid,
                        "username" to username,
                        "displayName" to displayName.ifBlank { username.ifBlank { "Player" } },
                        "photoUrl" to photoUrl,
                        "seat" to assignedSeat,
                        "ready" to true,
                        "online" to true,
                        "missedTurns" to 0
                    )
                ).await()
            }

            attachPresence(roomCode, uid)
            Result.success(roomCode)
        } catch (t: Throwable) {
            Log.e(TAG, "joinRoom failed", t)
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    /**
     * Starts a match using [DatabaseReference.updateChildren] (never setValue or a root transaction),
     * preserving existing `players`, `meta`, and `hostUid` without triggering a local null cache event.
     */
    suspend fun startMatch(roomCode: String, hostUid: String): Result<LudoStartMatchResult> {
        val code = roomCode.trim().uppercase()
        return try {
            val targetRef = roomRef(code)

            val snap = withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.get().await()
            }
            if (!snap.exists() || !snap.child("meta").exists()) {
                return Result.failure(IllegalStateException("Room $code was not found."))
            }

            val currentMeta = parseMetaFromSnapshot(snap.child("meta"), fallbackCode = code)
            if (currentMeta.hostUid != hostUid) {
                return Result.failure(IllegalStateException("Only the room host can start the match."))
            }

            val currentPlayers = parsePlayersFromSnapshot(snap.child("players"))
            val onlinePlayers = currentPlayers.values.filter { it.online || it.uid == hostUid }
            if (onlinePlayers.size < 2) {
                return Result.failure(IllegalStateException("At least 2 online players are needed to start."))
            }

            val activeSeats = currentPlayers.values.map { it.seat }.distinct().sorted()
            val firstActiveSeat = activeSeats.firstOrNull() ?: 0
            val initialTokens = LudoGameState.initialTokenMap(activeSeats, currentMeta.mode)
            val newMatchId = "${code}_${System.currentTimeMillis()}"
            val freshGame = LudoGameState(
                seq = 1L,
                matchId = newMatchId,
                turnSeat = firstActiveSeat,
                phase = LudoGamePhase.ROLL,
                diceValue = 0,
                consecutiveSixes = 0,
                turnStartedAt = System.currentTimeMillis(),
                tokens = initialTokens,
                lastAction = LudoLastAction(seq = 1L, type = LudoActionType.NONE, seat = firstActiveSeat),
                finishOrder = emptyList(),
                winners = emptyList(),
                captures = emptyMap(),
                sixes = emptyMap(),
                pity = emptyMap()
            )

            // Strictly String keys for updateChildren so existing meta/players/hostUid are NEVER wiped
            val updates = LinkedHashMap<String, Any?>()
            updates["meta/status"] = LudoRoomStatus.PLAYING.wire
            updates["game/seq"] = 1L
            updates["game/matchId"] = newMatchId
            updates["game/turnSeat"] = firstActiveSeat
            updates["game/phase"] = LudoGamePhase.ROLL.wire
            updates["game/diceValue"] = 0
            updates["game/consecutiveSixes"] = 0
            updates["game/turnStartedAt"] = ServerValue.TIMESTAMP
            updates["game/tokens"] = initialTokens.entries.associate { (seat, steps) ->
                seat.toString() to steps
            }
            updates["game/lastAction"] = mapOf(
                "seq" to 1L,
                "type" to LudoActionType.NONE.wire,
                "seat" to firstActiveSeat,
                "tokenIdx" to -1,
                "fromStep" to -1,
                "toStep" to -1,
                "capturedSeat" to -1,
                "capturedTokenIdx" to -1,
                "dice" to 0
            )
            updates["game/finishOrder"] = emptyList<Int>()
            updates["game/winners"] = emptyList<String>()
            updates["game/captures"] = emptyMap<String, Int>()
            updates["game/sixes"] = emptyMap<String, Int>()
            updates["game/lastConsumedOverrideId"] = ""
            updates["game/pity"] = emptyMap<String, Int>()
            updates["game/recentRolls"] = emptyMap<String, List<Int>>()
            updates["game/lastReaction"] = null
            currentPlayers.keys.forEach { pid ->
                updates["players/$pid/missedTurns"] = 0
            }
            if (currentPlayers.containsKey(hostUid)) {
                updates["players/$hostUid/online"] = true
            }

            withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.updateChildren(updates).await()
            }

            val updatedMeta = currentMeta.copy(status = LudoRoomStatus.PLAYING)
            val updatedPlayers = currentPlayers.mapValues { (uidKey, player) ->
                player.copy(
                    missedTurns = 0,
                    online = if (uidKey == hostUid) true else player.online
                )
            }
            Result.success(
                LudoStartMatchResult(
                    roomCode = code,
                    meta = updatedMeta,
                    players = updatedPlayers,
                    game = freshGame
                )
            )
        } catch (t: Throwable) {
            Log.e(TAG, "startMatch failed for $code", t)
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    /**
     * Explicit one-shot verification check against RTDB (used before declaring a room missing).
     * Returns `Result.success(null)` ONLY when the snapshot genuinely does not exist.
     * Parsing or network exceptions return `Result.failure(...)` so they are never misreported as "not found".
     */
    suspend fun verifyRoomExists(roomCode: String): Result<LudoRoomSnapshot?> {
        val code = roomCode.trim().uppercase()
        return try {
            val snap = withTimeout(RTDB_OP_TIMEOUT_MS) {
                roomRef(code).get().await()
            }
            if (!snap.exists() || !snap.child("meta").exists()) {
                return Result.success(null)
            }
            val meta = parseMetaFromSnapshot(snap.child("meta"), fallbackCode = code)
            val players = parsePlayersFromSnapshot(snap.child("players"))
            val activeSeats = players.values.map { it.seat }.distinct().sorted()
            val game = if (snap.child("game").exists()) {
                parseGameFromSnapshot(snap.child("game"), activeSeats)
            } else {
                LudoGameState(tokens = LudoGameState.defaultTokenMap(activeSeats))
            }
            Result.success(LudoRoomSnapshot(meta = meta, players = players, game = game))
        } catch (t: Throwable) {
            Log.w(TAG, "verifyRoomExists failed for $code", t)
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    suspend fun requestRematch(roomCode: String): Result<Unit> = transactionMutex.withLock {
        return try {
            val targetRef = roomRef(roomCode)
            val playersSnap = withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.child("players").get().await()
            }
            val players = parsePlayersFromSnapshot(playersSnap)
            if (players.size < 2) {
                return Result.failure(IllegalStateException("At least 2 players are needed for a rematch."))
            }
            val activeSeats = players.values.map { it.seat }.sorted()
            val modeWire = runCatching {
                targetRef.child("meta").child("mode").get().await().value as? String
            }.getOrNull()
            val gameMode = LudoGameMode.fromWire(modeWire)
            val gameSnap = withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.child("game").get().await()
            }
            val prevGame = if (gameSnap.exists()) parseGameFromSnapshot(gameSnap, activeSeats) else LudoGameState()
            val nextSeq = prevGame.seq + 1L
            val rematchId = "${roomCode.trim().uppercase()}_${System.currentTimeMillis()}"
            val freshGame = LudoGameState(
                seq = nextSeq,
                matchId = rematchId,
                turnSeat = activeSeats.first(),
                phase = LudoGamePhase.ROLL,
                diceValue = 0,
                consecutiveSixes = 0,
                turnStartedAt = 0L,
                tokens = LudoGameState.initialTokenMap(activeSeats, gameMode),
                lastAction = LudoLastAction(seq = nextSeq, type = LudoActionType.NONE, seat = activeSeats.first()),
                finishOrder = emptyList(),
                winners = emptyList(),
                captures = emptyMap(),
                sixes = emptyMap(),
                lastConsumedOverrideId = prevGame.lastConsumedOverrideId,
                pity = emptyMap(),
                recentRolls = emptyMap()
            )

            // Targeted updateChildren on `game` first, then `meta/status` — NEVER writes `adminOverrides`
            val gameUpdates = LinkedHashMap<String, Any?>()
            gameUpdates.putAll(gameStateToWireMap(freshGame, useServerTurnTimestamp = true))
            gameUpdates["lastReaction"] = null
            withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.child("game")
                    .updateChildren(gameUpdates)
                    .await()
            }
            val sideUpdates = LinkedHashMap<String, Any?>()
            sideUpdates["meta/status"] = LudoRoomStatus.PLAYING.wire
            players.keys.forEach { pid ->
                sideUpdates["players/$pid/missedTurns"] = 0
            }
            runCatching { targetRef.updateChildren(sideUpdates).await() }
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    /**
     * Unified dice roll path executed identically by Admin, Host, and Guest.
     * Uses targeted `updateChildren` on `game` only, NEVER runs `runTransaction`,
     * and NEVER writes or deletes `adminOverrides` (consumed overrides are recorded in `game/lastConsumedOverrideId`).
     * When no override or manual dice is supplied, computes a Softmax variance-damped roll via [LudoMathEngine].
     */
    suspend fun rollDice(
        roomCode: String,
        seat: Int,
        dice: Int? = null,
        actorUid: String,
        resetMissedTurns: Boolean,
        ignoreTripleSixPenalty: Boolean = false
    ): Result<Int?> = transactionMutex.withLock {
        return try {
            val targetRef = roomRef(roomCode)
            val playersSnap = withTimeout(RTDB_OP_TIMEOUT_MS) { targetRef.child("players").get().await() }
            val players = parsePlayersFromSnapshot(playersSnap)
            val activeSeats = players.values.map { it.seat }.sorted()
            if (activeSeats.isEmpty()) return Result.success(null)

            val gameSnap = withTimeout(RTDB_OP_TIMEOUT_MS) { targetRef.child("game").get().await() }
            if (!gameSnap.exists()) {
                return Result.failure(IllegalStateException("Game state node missing in room $roomCode."))
            }
            val game = parseGameFromSnapshot(gameSnap, activeSeats)

            // Read-only lookup of any admin nextDice override and shielded seats (NEVER written/deleted during turns)
            val overrideDice = runCatching {
                (targetRef.child("adminOverrides").child("nextDice").child(seat.toString()).get().await().value as? Number)
                    ?.toInt()?.takeIf { it in 1..6 }
            }.getOrNull()
            val overrideId = if (overrideDice != null) {
                val explicitId = runCatching {
                    targetRef.child("adminOverrides").child("nextDiceIds").child(seat.toString()).get().await().value as? String
                }.getOrNull()?.takeIf { it.isNotBlank() }
                explicitId ?: "legacy_${seat}_$overrideDice"
            } else {
                null
            }
            val shieldedSeats = runCatching {
                parseShieldedSeatsFromAny(
                    targetRef.child("adminOverrides").child("shieldedSeats").get().await().value
                )
            }.getOrDefault(emptySet())

            val shouldConsumeOverride = overrideDice != null &&
                overrideId != null &&
                overrideId != game.lastConsumedOverrideId

            val pityKey = actorUid.ifBlank {
                players.values.firstOrNull { it.seat == seat }?.uid ?: "seat_$seat"
            }
            val prevPity = game.pity[pityKey] ?: 0
            val prevRecent = game.recentRolls[pityKey].orEmpty()

            val effectiveDice = when {
                shouldConsumeOverride -> overrideDice!!
                dice != null && dice in 1..6 -> dice
                else -> LudoMathEngine.rollSoftmaxDice(
                    game = game,
                    seat = seat,
                    rollsWithoutSix = prevPity,
                    recentRolls = prevRecent,
                    shieldedSeats = shieldedSeats
                )
            }
            val outcome = LudoEngine.applyRoll(
                game = game,
                seat = seat,
                dice = effectiveDice,
                activeSeats = activeSeats,
                nowMs = System.currentTimeMillis(),
                ignoreTripleSixPenalty = ignoreTripleSixPenalty
            ) ?: return Result.success(null)

            val updatedPity = game.pity + (pityKey to LudoMathEngine.nextPityCount(prevPity, effectiveDice))
            val updatedRecent = game.recentRolls + (pityKey to LudoMathEngine.nextRecentRolls(prevRecent, effectiveDice))
            val nextState = outcome.nextState.copy(
                lastConsumedOverrideId = if (shouldConsumeOverride && overrideId != null) {
                    overrideId
                } else {
                    outcome.nextState.lastConsumedOverrideId
                },
                pity = updatedPity,
                recentRolls = updatedRecent
            )

            withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.child("game")
                    .updateChildren(gameStateToWireMap(nextState, useServerTurnTimestamp = true))
                    .await()
            }

            if (resetMissedTurns && (players[actorUid]?.missedTurns ?: 0) != 0) {
                runCatching {
                    targetRef.child("players").child(actorUid).child("missedTurns").setValue(0).await()
                }
            }
            Result.success(effectiveDice)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    /**
     * Unified turn pass path executed identically by Admin, Host, and Guest.
     * Uses targeted `updateChildren` on `game` only, NEVER runs `runTransaction`, and NEVER touches `adminOverrides`.
     */
    suspend fun passTurn(roomCode: String, expectedSeq: Long): Result<Boolean> = transactionMutex.withLock {
        return try {
            val targetRef = roomRef(roomCode)
            val playersSnap = withTimeout(RTDB_OP_TIMEOUT_MS) { targetRef.child("players").get().await() }
            val activeSeats = parsePlayersFromSnapshot(playersSnap).values.map { it.seat }.sorted()
            if (activeSeats.isEmpty()) return Result.success(false)

            val gameSnap = withTimeout(RTDB_OP_TIMEOUT_MS) { targetRef.child("game").get().await() }
            if (!gameSnap.exists()) return Result.success(false)
            val game = parseGameFromSnapshot(gameSnap, activeSeats)
            if (game.seq != expectedSeq) return Result.success(false)

            val next = LudoEngine.applySkipNoMoves(
                game = game,
                activeSeats = activeSeats,
                nowMs = System.currentTimeMillis()
            ) ?: return Result.success(false)

            withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.child("game")
                    .updateChildren(gameStateToWireMap(next, useServerTurnTimestamp = true))
                    .await()
            }
            Result.success(true)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    /**
     * Unified token move path executed identically by Admin, Host, and Guest.
     * Uses targeted `updateChildren` on `game` and `tokens` only, NEVER runs `runTransaction`,
     * and NEVER writes `adminOverrides`.
     */
    suspend fun moveToken(
        roomCode: String,
        seat: Int,
        tokenIdx: Int,
        actorUid: String,
        resetMissedTurns: Boolean
    ): Result<Boolean> = transactionMutex.withLock {
        return try {
            val targetRef = roomRef(roomCode)
            val playersSnap = withTimeout(RTDB_OP_TIMEOUT_MS) { targetRef.child("players").get().await() }
            val players = parsePlayersFromSnapshot(playersSnap)
            val activeSeats = players.values.map { it.seat }.sorted()
            if (activeSeats.isEmpty()) return Result.success(false)

            val gameSnap = withTimeout(RTDB_OP_TIMEOUT_MS) { targetRef.child("game").get().await() }
            if (!gameSnap.exists()) {
                return Result.failure(IllegalStateException("Game state node missing in room $roomCode."))
            }
            val game = parseGameFromSnapshot(gameSnap, activeSeats)

            // Read-only lookup of shielded seats & room mode (NEVER written during turns)
            val shieldedSeats = runCatching {
                parseShieldedSeatsFromAny(
                    targetRef.child("adminOverrides").child("shieldedSeats").get().await().value
                )
            }.getOrDefault(emptySet())
            val gameMode = LudoGameMode.fromWire(
                runCatching { targetRef.child("meta").child("mode").get().await().value as? String }.getOrNull()
            )

            val outcome = LudoEngine.applyMove(
                game = game,
                seat = seat,
                tokenIdx = tokenIdx,
                activeSeats = activeSeats,
                nowMs = System.currentTimeMillis(),
                shieldedSeats = shieldedSeats,
                tokensToWin = gameMode.tokensToWin
            )
            if (outcome == null) {
                Log.w(
                    TAG,
                    "moveToken skipped: room=$roomCode seat=$seat tokenIdx=$tokenIdx serverPhase=${game.phase} turnSeat=${game.turnSeat} dice=${game.diceValue}"
                )
                return Result.success(false)
            }

            val nextWithWinners = outcome.nextState.copy(
                winners = resolveWinnerUids(outcome.nextState.finishOrder, players)
            )

            // Update game + tokens (+ finish status / missedTurns) together in a single atomic updateChildren call
            val roomUpdates = LinkedHashMap<String, Any?>()
            gameStateToWireMap(nextWithWinners, useServerTurnTimestamp = true).forEach { (k, v) ->
                roomUpdates["game/$k"] = v
            }
            if (outcome.matchFinished) {
                roomUpdates["meta/status"] = LudoRoomStatus.FINISHED.wire
            }
            if (resetMissedTurns && (players[actorUid]?.missedTurns ?: 0) != 0) {
                roomUpdates["players/$actorUid/missedTurns"] = 0
            }

            withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.updateChildren(roomUpdates).await()
            }
            Result.success(true)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    /**
     * Deterministic autopilot update triggered when the 60s timer expires or the active player
     * is offline >5s. Uses targeted `updateChildren` on `game` only — NEVER writes `adminOverrides`.
     */
    suspend fun commitTimeoutAutoPlay(
        roomCode: String,
        expectedSeq: Long,
        activeSeat: Int
    ): Result<Boolean> = transactionMutex.withLock {
        return try {
            val targetRef = roomRef(roomCode)
            val playersSnap = withTimeout(RTDB_OP_TIMEOUT_MS) { targetRef.child("players").get().await() }
            val players = parsePlayersFromSnapshot(playersSnap)
            val activeSeats = players.values.map { it.seat }.sorted()
            if (activeSeats.isEmpty()) return Result.success(false)

            val gameSnap = withTimeout(RTDB_OP_TIMEOUT_MS) { targetRef.child("game").get().await() }
            if (!gameSnap.exists()) return Result.success(false)
            val game = parseGameFromSnapshot(gameSnap, activeSeats)
            if (game.seq != expectedSeq || game.turnSeat != activeSeat || game.phase == LudoGamePhase.FINISHED) {
                return Result.success(false)
            }

            val shieldedSeats = runCatching {
                parseShieldedSeatsFromAny(
                    targetRef.child("adminOverrides").child("shieldedSeats").get().await().value
                )
            }.getOrDefault(emptySet())
            val overrideDice = runCatching {
                (targetRef.child("adminOverrides").child("nextDice").child(activeSeat.toString()).get().await().value as? Number)
                    ?.toInt()?.takeIf { it in 1..6 }
            }.getOrNull()
            val overrideId = if (overrideDice != null) {
                val explicitId = runCatching {
                    targetRef.child("adminOverrides").child("nextDiceIds").child(activeSeat.toString()).get().await().value as? String
                }.getOrNull()?.takeIf { it.isNotBlank() }
                explicitId ?: "legacy_${activeSeat}_$overrideDice"
            } else {
                null
            }

            val gameMode = LudoGameMode.fromWire(
                runCatching { targetRef.child("meta").child("mode").get().await().value as? String }.getOrNull()
            )
            val activePlayer = players.values.firstOrNull { it.seat == activeSeat }
            val pityKey = activePlayer?.uid?.takeIf { it.isNotBlank() } ?: "seat_$activeSeat"

            val nowMs = System.currentTimeMillis()
            var workingState = game
            var matchFinished = false

            if (workingState.phase == LudoGamePhase.ROLL) {
                val useOverride = overrideDice != null && overrideId != null && overrideId != workingState.lastConsumedOverrideId
                val prevPity = workingState.pity[pityKey] ?: 0
                val prevRecent = workingState.recentRolls[pityKey].orEmpty()
                val rolledDice = if (useOverride) {
                    overrideDice!!
                } else {
                    LudoMathEngine.rollSoftmaxDice(
                        game = workingState,
                        seat = activeSeat,
                        rollsWithoutSix = prevPity,
                        recentRolls = prevRecent,
                        shieldedSeats = shieldedSeats
                    )
                }
                val rollOutcome = LudoEngine.applyRoll(
                    game = workingState,
                    seat = activeSeat,
                    dice = rolledDice,
                    activeSeats = activeSeats,
                    nowMs = nowMs
                ) ?: return Result.success(false)

                val updatedPity = workingState.pity + (pityKey to LudoMathEngine.nextPityCount(prevPity, rolledDice))
                val updatedRecent = workingState.recentRolls + (pityKey to LudoMathEngine.nextRecentRolls(prevRecent, rolledDice))
                workingState = rollOutcome.nextState.copy(
                    lastConsumedOverrideId = if (useOverride && overrideId != null) {
                        overrideId
                    } else {
                        rollOutcome.nextState.lastConsumedOverrideId
                    },
                    pity = updatedPity,
                    recentRolls = updatedRecent
                )
                if (!rollOutcome.wasTripleSix) {
                    val bestToken = LudoMathEngine.chooseBestMove(
                        game = workingState,
                        seat = activeSeat,
                        dice = rolledDice,
                        shieldedSeats = shieldedSeats
                    )
                    if (bestToken != null) {
                        val moveOutcome = LudoEngine.applyMove(
                            game = workingState,
                            seat = activeSeat,
                            tokenIdx = bestToken,
                            activeSeats = activeSeats,
                            nowMs = nowMs,
                            shieldedSeats = shieldedSeats,
                            tokensToWin = gameMode.tokensToWin
                        )
                        if (moveOutcome != null) {
                            workingState = moveOutcome.nextState
                            matchFinished = moveOutcome.matchFinished
                        }
                    } else {
                        workingState = LudoEngine.applySkipNoMoves(workingState, activeSeats, nowMs)
                            ?: workingState
                    }
                }
            } else if (workingState.phase == LudoGamePhase.MOVE) {
                val bestToken = LudoMathEngine.chooseBestMove(
                    game = workingState,
                    seat = activeSeat,
                    dice = workingState.diceValue,
                    shieldedSeats = shieldedSeats
                )
                if (bestToken != null) {
                    val moveOutcome = LudoEngine.applyMove(
                        game = workingState,
                        seat = activeSeat,
                        tokenIdx = bestToken,
                        activeSeats = activeSeats,
                        nowMs = nowMs,
                        shieldedSeats = shieldedSeats,
                        tokensToWin = gameMode.tokensToWin
                    )
                    if (moveOutcome != null) {
                        workingState = moveOutcome.nextState
                        matchFinished = moveOutcome.matchFinished
                    }
                } else {
                    workingState = LudoEngine.applySkipNoMoves(workingState, activeSeats, nowMs)
                        ?: workingState
                }
            }

            workingState = workingState.copy(
                winners = resolveWinnerUids(workingState.finishOrder, players)
            )

            withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.child("game")
                    .updateChildren(gameStateToWireMap(workingState, useServerTurnTimestamp = true))
                    .await()
            }

            if (matchFinished) {
                runCatching {
                    targetRef.child("meta").child("status").setValue(LudoRoomStatus.FINISHED.wire).await()
                }
            }
            if (activePlayer != null) {
                val nextMissed = (activePlayer.missedTurns + 1).coerceAtMost(99)
                runCatching {
                    targetRef.child("players").child(activePlayer.uid).child("missedTurns").setValue(nextMissed).await()
                }
            }
            Result.success(true)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    suspend fun leaveRoom(roomCode: String, uid: String) {
        val code = roomCode.trim().uppercase()
        detachPresence()
        setRoomKeepSynced(code, false)
        runCatching {
            val targetRef = roomRef(code)
            val snap = targetRef.get().await()
            if (!snap.exists()) return
            val status = LudoRoomStatus.fromWire(snap.child("meta").child("status").value as? String)
            val hostUid = (snap.child("meta").child("hostUid").value as? String).orEmpty()
            val players = parsePlayersFromSnapshot(snap.child("players"))

            if (status == LudoRoomStatus.WAITING) {
                val remaining = players.filterKeys { it != uid }
                if (remaining.isEmpty() || remaining.values.none { it.online }) {
                    targetRef.removeValue().await()
                } else {
                    targetRef.child("players").child(uid).removeValue().await()
                    if (hostUid == uid) {
                        val nextHost = remaining.values.sortedBy { it.seat }.firstOrNull { it.online }
                            ?: remaining.values.sortedBy { it.seat }.first()
                        targetRef.child("meta").child("hostUid").setValue(nextHost.uid).await()
                    }
                }
            } else {
                // Playing or finished: mark offline and clean up room if nobody else is online
                val othersOnline = players.filterKeys { it != uid }.values.any { it.online }
                if (!othersOnline) {
                    targetRef.removeValue().await()
                } else {
                    targetRef.child("players").child(uid).child("online").setValue(false).await()
                }
            }
        }.onFailure {
            Log.w(TAG, "leaveRoom cleanup warning: ${it.message}")
        }
    }

    /**
     * Decoupled listener for room meta & players ONLY (never triggered by chat messages or game ticks).
     * Parses snapshots manually with safe defaults so parse errors are NEVER reported as "Room not found".
     */
    fun observeMetaAndPlayers(roomCode: String): Flow<LudoRoomMetaEvent> =
        callbackFlow {
            val code = roomCode.trim().uppercase()
            val targetRef = roomRef(code)
            val metaRef = targetRef.child("meta")
            val playersRef = targetRef.child("players")

            var latestMeta: LudoRoomMeta? = null
            var latestPlayers: Map<String, LudoPlayer> = emptyMap()
            var metaSeen = false

            fun emitCombined() {
                if (!metaSeen) return
                val meta = latestMeta
                if (meta == null) {
                    trySend(LudoRoomMetaEvent.Missing)
                } else {
                    trySend(LudoRoomMetaEvent.Loaded(meta = meta, players = latestPlayers))
                }
            }

            val metaListener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    metaSeen = true
                    if (!snapshot.exists()) {
                        latestMeta = null
                        emitCombined()
                        return
                    }
                    runCatching { parseMetaFromSnapshot(snapshot, fallbackCode = code) }
                        .onSuccess { parsed ->
                            latestMeta = parsed
                            emitCombined()
                        }
                        .onFailure { err ->
                            Log.e(TAG, "Failed to parse meta for $code", err)
                            trySend(LudoRoomMetaEvent.ParseError(err.localizedMessage ?: "Malformed room metadata"))
                        }
                }

                override fun onCancelled(error: DatabaseError) {
                    trySend(LudoRoomMetaEvent.ReadError(friendlyRtdbError(error.toException())))
                }
            }
            val playersListener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    if (!snapshot.exists()) return
                    runCatching { parsePlayersFromSnapshot(snapshot) }
                        .onSuccess { parsed ->
                            if (parsed.isNotEmpty()) {
                                latestPlayers = parsed
                                emitCombined()
                            }
                        }
                        .onFailure { err ->
                            Log.e(TAG, "Failed to parse players for $code", err)
                            trySend(LudoRoomMetaEvent.ParseError(err.localizedMessage ?: "Malformed player list"))
                        }
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "Players listener cancelled: ${error.message}")
                    trySend(LudoRoomMetaEvent.ReadError(friendlyRtdbError(error.toException())))
                }
            }

            metaRef.addValueEventListener(metaListener)
            playersRef.addValueEventListener(playersListener)
            awaitClose {
                metaRef.removeEventListener(metaListener)
                playersRef.removeEventListener(playersListener)
            }
        }

    /**
     * Decoupled listener for game state ONLY (zero recomposition from chat traffic).
     */
    fun observeGameState(roomCode: String): Flow<Result<LudoGameState?>> = callbackFlow {
        val code = roomCode.trim().uppercase()
        val gameRef = roomRef(code).child("game")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) {
                    trySend(Result.success(null))
                } else {
                    val parsed = runCatching { parseGameFromSnapshot(snapshot) }
                    trySend(parsed)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(Result.failure(Exception(friendlyRtdbError(error.toException()))))
            }
        }
        gameRef.addValueEventListener(listener)
        awaitClose { gameRef.removeEventListener(listener) }
    }

    /**
     * Decoupled in-game chat listener restricted strictly to limitToLast(30).
     */
    fun observeInGameChat(roomCode: String): Flow<List<LudoChatMessage>> = callbackFlow {
        val chatQuery = roomRef(roomCode).child("chat").orderByChild("ts").limitToLast(30)
        val ordered = LinkedHashMap<String, LudoChatMessage>()

        fun emitList() {
            trySend(ordered.values.sortedBy { it.ts }.takeLast(30))
        }

        val listener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                val msg = parseChatMessage(snapshot) ?: return
                ordered[msg.id] = msg
                emitList()
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {
                val msg = parseChatMessage(snapshot) ?: return
                ordered[msg.id] = msg
                emitList()
            }

            override fun onChildRemoved(snapshot: DataSnapshot) {
                val key = snapshot.key ?: return
                ordered.remove(key)
                emitList()
            }

            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "In-game chat listener cancelled: ${error.message}")
            }
        }

        chatQuery.addChildEventListener(listener)
        awaitClose { chatQuery.removeEventListener(listener) }
    }

    suspend fun sendChatMessage(
        roomCode: String,
        senderUid: String,
        senderName: String,
        seat: Int,
        rawText: String,
        isQuickEmoji: Boolean
    ): Result<Unit> {
        val trimmed = rawText.trim()
        val maxLen = if (trimmed.startsWith("https://") || trimmed.startsWith("http://")) 600 else 180
        val cleanText = trimmed.take(maxLen)
        if (cleanText.isEmpty()) return Result.success(Unit)
        return try {
            val payload = mapOf(
                "senderUid" to senderUid,
                "senderName" to senderName.ifBlank { LudoSeat.fromIndex(seat).label },
                "seat" to seat,
                "text" to cleanText,
                "isQuickEmoji" to isQuickEmoji,
                "ts" to ServerValue.TIMESTAMP
            )
            roomRef(roomCode).child("chat").push().setValue(payload).await()
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    /**
     * Broadcasts a lightweight floating quick reaction above the sender's player corner
     * via `game/lastReaction` without opening the keyboard or touching turn `seq`/`tokens`.
     */
    suspend fun sendBoardReaction(
        roomCode: String,
        seat: Int,
        senderUid: String,
        text: String
    ): Result<Unit> {
        val cleanText = text.trim().take(40)
        if (cleanText.isEmpty()) return Result.success(Unit)
        return try {
            val reactionId = "${System.currentTimeMillis()}_${seat}_${Random.nextInt(1000, 9999)}"
            val payload = mapOf(
                "id" to reactionId,
                "seat" to seat,
                "senderUid" to senderUid,
                "text" to cleanText,
                "ts" to ServerValue.TIMESTAMP
            )
            withTimeout(RTDB_OP_TIMEOUT_MS) {
                roomRef(roomCode).child("game").child("lastReaction").setValue(payload).await()
            }
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    // --- Admin Overrides & Instant Token Tools (RTDB) ---

    fun observeAdminOverrides(roomCode: String): Flow<LudoAdminOverrides> = callbackFlow {
        val ref = runCatching { roomRef(roomCode).child("adminOverrides") }.getOrNull()
        if (ref == null) {
            trySend(LudoAdminOverrides())
            close()
            return@callbackFlow
        }
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val nextDice = parseNextDiceFromAny(snapshot.child("nextDice").value)
                val shielded = parseShieldedSeatsFromAny(snapshot.child("shieldedSeats").value)
                trySend(LudoAdminOverrides(nextDice = nextDice, shieldedSeats = shielded))
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Admin overrides listener cancelled: ${error.message}")
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    suspend fun setOpponentNextDice(roomCode: String, targetSeat: Int, diceOrNull: Int?): Result<Unit> {
        return try {
            val overridesRef = roomRef(roomCode).child("adminOverrides")
            val seatKey = targetSeat.toString()
            val updates = LinkedHashMap<String, Any?>()
            if (diceOrNull == null || diceOrNull !in 1..6) {
                updates["nextDice/$seatKey"] = null
                updates["nextDiceIds/$seatKey"] = null
            } else {
                updates["nextDice/$seatKey"] = diceOrNull
                updates["nextDiceIds/$seatKey"] = "${System.currentTimeMillis()}_${seatKey}_$diceOrNull"
            }
            withTimeout(RTDB_OP_TIMEOUT_MS) {
                overridesRef.updateChildren(updates).await()
            }
            Result.success(Unit)
        } catch (t: Throwable) {
            Log.w(TAG, "setOpponentNextDice warning: ${t.message}")
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    suspend fun syncSeatShield(roomCode: String, seat: Int, shielded: Boolean): Result<Unit> {
        return try {
            val node = roomRef(roomCode)
                .child("adminOverrides")
                .child("shieldedSeats")
                .child(seat.toString())
            withTimeout(RTDB_OP_TIMEOUT_MS) {
                if (shielded) {
                    node.setValue(true).await()
                } else {
                    node.removeValue().await()
                }
            }
            Result.success(Unit)
        } catch (t: Throwable) {
            Log.w(TAG, "syncSeatShield warning: ${t.message}")
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    suspend fun clearAdminOverridesForRoom(roomCode: String, seat: Int?): Result<Unit> {
        return try {
            val overridesRef = roomRef(roomCode).child("adminOverrides")
            val updates = LinkedHashMap<String, Any?>()
            updates["nextDice"] = null
            updates["nextDiceIds"] = null
            if (seat != null) {
                updates["shieldedSeats/$seat"] = null
            }
            withTimeout(RTDB_OP_TIMEOUT_MS) {
                overridesRef.updateChildren(updates).await()
            }
            Result.success(Unit)
        } catch (t: Throwable) {
            Log.w(TAG, "clearAdminOverridesForRoom warning: ${t.message}")
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    suspend fun commitForceUnlockToken(roomCode: String, seat: Int): Result<Boolean> = transactionMutex.withLock {
        return try {
            val targetRef = roomRef(roomCode)
            val playersSnap = withTimeout(RTDB_OP_TIMEOUT_MS) { targetRef.child("players").get().await() }
            val activeSeats = parsePlayersFromSnapshot(playersSnap).values.map { it.seat }.sorted()
            if (activeSeats.isEmpty()) return Result.success(false)

            val gameSnap = withTimeout(RTDB_OP_TIMEOUT_MS) { targetRef.child("game").get().await() }
            if (!gameSnap.exists()) return Result.success(false)
            val game = parseGameFromSnapshot(gameSnap, activeSeats)
            val next = LudoEngine.applyForceUnlockToken(game, seat, System.currentTimeMillis())
                ?: return Result.success(false)

            withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.child("game")
                    .updateChildren(gameStateToWireMap(next, useServerTurnTimestamp = true))
                    .await()
            }
            Result.success(true)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    suspend fun commitJumpTokenHome(roomCode: String, seat: Int): Result<Boolean> = transactionMutex.withLock {
        return try {
            val targetRef = roomRef(roomCode)
            val playersSnap = withTimeout(RTDB_OP_TIMEOUT_MS) { targetRef.child("players").get().await() }
            val players = parsePlayersFromSnapshot(playersSnap)
            val activeSeats = players.values.map { it.seat }.sorted()
            if (activeSeats.isEmpty()) return Result.success(false)

            val gameSnap = withTimeout(RTDB_OP_TIMEOUT_MS) { targetRef.child("game").get().await() }
            if (!gameSnap.exists()) return Result.success(false)
            val game = parseGameFromSnapshot(gameSnap, activeSeats)
            val gameMode = LudoGameMode.fromWire(
                runCatching { targetRef.child("meta").child("mode").get().await().value as? String }.getOrNull()
            )
            val outcome = LudoEngine.applyJumpTokenHome(
                game = game,
                seat = seat,
                activeSeats = activeSeats,
                nowMs = System.currentTimeMillis(),
                tokensToWin = gameMode.tokensToWin
            ) ?: return Result.success(false)

            val nextWithWinners = outcome.nextState.copy(
                winners = resolveWinnerUids(outcome.nextState.finishOrder, players)
            )

            withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.child("game")
                    .updateChildren(gameStateToWireMap(nextWithWinners, useServerTurnTimestamp = true))
                    .await()
            }
            if (outcome.matchFinished) {
                runCatching {
                    targetRef.child("meta").child("status").setValue(LudoRoomStatus.FINISHED.wire).await()
                }
            }
            Result.success(true)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    suspend fun commitGrantExtraTurn(roomCode: String, seat: Int): Result<Boolean> = transactionMutex.withLock {
        return try {
            val targetRef = roomRef(roomCode)
            val playersSnap = withTimeout(RTDB_OP_TIMEOUT_MS) { targetRef.child("players").get().await() }
            val activeSeats = parsePlayersFromSnapshot(playersSnap).values.map { it.seat }.sorted()
            if (activeSeats.isEmpty()) return Result.success(false)

            val gameSnap = withTimeout(RTDB_OP_TIMEOUT_MS) { targetRef.child("game").get().await() }
            if (!gameSnap.exists()) return Result.success(false)
            val game = parseGameFromSnapshot(gameSnap, activeSeats)
            val next = LudoEngine.applyGrantExtraTurn(game, seat, System.currentTimeMillis())
                ?: return Result.success(false)

            withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.child("game")
                    .updateChildren(gameStateToWireMap(next, useServerTurnTimestamp = true))
                    .await()
            }
            Result.success(true)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    private fun parseNextDiceFromAny(raw: Any?): Map<Int, Int> {
        val out = LinkedHashMap<Int, Int>()
        when (raw) {
            is Map<*, *> -> raw.forEach { (k, v) ->
                val seat = k?.toString()?.toIntOrNull()
                val dice = (v as? Number)?.toInt()
                if (seat != null && dice != null && dice in 1..6) out[seat] = dice
            }
            is List<*> -> raw.forEachIndexed { idx, v ->
                val dice = (v as? Number)?.toInt()
                if (dice != null && dice in 1..6) out[idx] = dice
            }
        }
        return out
    }

    private fun parseShieldedSeatsFromAny(raw: Any?): Set<Int> {
        val out = LinkedHashSet<Int>()
        when (raw) {
            is Map<*, *> -> raw.forEach { (k, v) ->
                val seat = k?.toString()?.toIntOrNull()
                if (seat != null && v == true) out.add(seat)
            }
            is List<*> -> raw.forEachIndexed { idx, v ->
                if (v == true) out.add(idx)
            }
        }
        return out
    }

    // --- Firestore Champions Leaderboard & Own Match Stats (Zero New Rules) ---

    /**
     * Updates ONLY the currently authenticated user's own `users/{uid}` document in Firestore.
     * Guarded by `lastCountedLudoMatchId` so reconnects/restarts never double-count a match.
     */
    suspend fun recordOwnMatchStats(uid: String, matchId: String, didWin: Boolean): Result<Boolean> {
        val cleanUid = uid.trim()
        val cleanMatchId = matchId.trim()
        if (cleanUid.isBlank() || cleanMatchId.isBlank()) return Result.success(false)
        val authUid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
        if (authUid.isNullOrBlank() || authUid != cleanUid) return Result.success(false)

        return runCatching {
            val firestore = FirebaseProvider.getFirestore().getOrThrow()
            val userRef = firestore.collection("users").document(cleanUid)
            val snap = withTimeout(8_000L) { userRef.get().await() }
            val alreadyCounted = snap.getString("lastCountedLudoMatchId")
            if (alreadyCounted == cleanMatchId) {
                return@runCatching false
            }
            val updates = hashMapOf<String, Any>(
                "lastCountedLudoMatchId" to cleanMatchId,
                "lastScreen" to "LudoGame",
                "lastActiveAt" to FieldValue.serverTimestamp(),
                "ludoMatchesPlayed" to FieldValue.increment(1L),
                "ludoMatches" to FieldValue.increment(1L)
            )
            if (didWin) {
                updates["ludoWins"] = FieldValue.increment(1L)
            }
            withTimeout(8_000L) {
                userRef.set(updates, SetOptions.merge()).await()
            }
            true
        }
    }

    /**
     * Fetches the top Ludo champions from Firestore `users` ordered by `ludoWins` descending.
     * Uses Firestore's single-field automatic index — no composite index or new security rules needed.
     */
    suspend fun fetchTopChampions(limit: Int = 3): List<LudoChampionEntry> {
        val currentAuth = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull() ?: return emptyList()
        if (currentAuth.uid.isBlank()) return emptyList()
        return runCatching {
            val firestore = FirebaseProvider.getFirestore().getOrThrow()
            val deletedUids = runCatching {
                withTimeout(4_000L) {
                    firestore.collection("deletedAccounts")
                        .limit(500L)
                        .get()
                        .await()
                        .documents
                        .map { it.id }
                        .toSet()
                }
            }.getOrDefault(emptySet())
            val querySnap = withTimeout(8_000L) {
                firestore.collection("users")
                    .orderBy("ludoWins", Query.Direction.DESCENDING)
                    .limit((limit * 4).coerceAtLeast(12).toLong())
                    .get()
                    .await()
            }
            querySnap.documents.mapNotNull { doc ->
                if (doc.id in deletedUids || doc.getBoolean("hiddenFromWorld") == true) return@mapNotNull null
                val wins = (doc.getLong("ludoWins") ?: 0L).toInt()
                if (wins <= 0) return@mapNotNull null
                val matches = (doc.getLong("ludoMatchesPlayed")
                    ?: doc.getLong("ludoMatches")
                    ?: wins.toLong()).toInt()
                val username = doc.getString("username").orEmpty()
                val displayName = doc.getString("displayName")
                    ?.takeIf { it.isNotBlank() }
                    ?: username.takeIf { it.isNotBlank() }
                    ?: "Player"
                LudoChampionEntry(
                    uid = doc.id,
                    displayName = displayName,
                    username = username,
                    photoUrl = doc.getString("photoURL")
                        ?.takeIf { it.isNotBlank() }
                        ?: doc.getString("photoUrl").orEmpty(),
                    ludoWins = wins,
                    ludoMatchesPlayed = matches
                )
            }.take(limit)
        }.getOrElse { err ->
            Log.w(TAG, "fetchTopChampions skipped: ${err.message}")
            emptyList()
        }
    }

    private fun resolveWinnerUids(
        finishOrder: List<Int>,
        players: Map<String, LudoPlayer>
    ): List<String> = finishOrder.mapNotNull { seat ->
        players.values.firstOrNull { it.seat == seat }?.uid?.takeIf { it.isNotBlank() }
    }

    // --- RTDB Wire Serialization & Parsing ---

    private fun gameStateToWireMap(
        game: LudoGameState,
        useServerTurnTimestamp: Boolean
    ): Map<String, Any> {
        val tokenWire = game.tokens.entries.associate { (seat, steps) ->
            seat.toString() to steps
        }
        val capturesWire = game.captures.entries.associate { (seat, count) ->
            seat.toString() to count
        }
        val sixesWire = game.sixes.entries.associate { (seat, count) ->
            seat.toString() to count
        }
        val lastActionWire = mapOf(
            "seq" to game.lastAction.seq,
            "type" to game.lastAction.type.wire,
            "seat" to game.lastAction.seat,
            "tokenIdx" to game.lastAction.tokenIdx,
            "fromStep" to game.lastAction.fromStep,
            "toStep" to game.lastAction.toStep,
            "capturedSeat" to game.lastAction.capturedSeat,
            "capturedTokenIdx" to game.lastAction.capturedTokenIdx,
            "dice" to game.lastAction.dice
        )
        return mapOf(
            "seq" to game.seq,
            "matchId" to game.matchId,
            "turnSeat" to game.turnSeat,
            "phase" to game.phase.wire,
            "diceValue" to game.diceValue,
            "consecutiveSixes" to game.consecutiveSixes,
            "turnStartedAt" to if (useServerTurnTimestamp) ServerValue.TIMESTAMP else game.turnStartedAt,
            "tokens" to tokenWire,
            "lastAction" to lastActionWire,
            "finishOrder" to game.finishOrder,
            "winners" to game.winners,
            "captures" to capturesWire,
            "sixes" to sixesWire,
            "lastConsumedOverrideId" to game.lastConsumedOverrideId,
            "pity" to game.pity,
            "recentRolls" to game.recentRolls
        )
    }

    private fun DataSnapshot.childString(key: String, default: String = ""): String =
        (child(key).value as? String) ?: child(key).value?.toString() ?: default

    private fun DataSnapshot.childLong(key: String, default: Long = 0L): Long =
        when (val raw = child(key).value) {
            is Number -> raw.toLong()
            is String -> raw.toLongOrNull() ?: default
            else -> default
        }

    private fun DataSnapshot.childInt(key: String, default: Int = 0): Int =
        when (val raw = child(key).value) {
            is Number -> raw.toInt()
            is String -> raw.toIntOrNull() ?: default
            else -> default
        }

    private fun DataSnapshot.childBoolean(key: String, default: Boolean = false): Boolean =
        when (val raw = child(key).value) {
            is Boolean -> raw
            is String -> raw.equals("true", ignoreCase = true)
            else -> default
        }

    private fun parseMetaFromSnapshot(snap: DataSnapshot, fallbackCode: String = ""): LudoRoomMeta {
        val rawCode = snap.childString("roomCode", fallbackCode).trim().uppercase()
        return LudoRoomMeta(
            roomCode = rawCode.ifBlank { fallbackCode.trim().uppercase() },
            hostUid = snap.childString("hostUid"),
            maxPlayers = snap.childInt("maxPlayers", 4).coerceIn(2, 4),
            status = LudoRoomStatus.fromWire(snap.childString("status", LudoRoomStatus.WAITING.wire)),
            createdAt = snap.childLong("createdAt", 0L),
            allowCustomDiceForAll = snap.childBoolean("allowCustomDiceForAll", false),
            mode = LudoGameMode.fromWire(snap.childString("mode", LudoGameMode.CLASSIC.wire)),
            boardTheme = LudoBoardTheme.fromWire(snap.childString("boardTheme", LudoBoardTheme.ROYAL_CLASSIC.wire))
        )
    }

    private fun parsePlayersFromSnapshot(snap: DataSnapshot): Map<String, LudoPlayer> {
        val out = LinkedHashMap<String, LudoPlayer>()
        for (child in snap.children) {
            val uid = child.childString("uid").ifBlank { child.key.orEmpty() }
            if (uid.isBlank()) continue
            out[uid] = LudoPlayer(
                uid = uid,
                username = child.childString("username"),
                displayName = child.childString("displayName"),
                photoUrl = child.childString("photoUrl"),
                seat = child.childInt("seat", 0).coerceIn(0, 3),
                ready = child.childBoolean("ready", true),
                online = child.childBoolean("online", false),
                missedTurns = child.childInt("missedTurns", 0)
            )
        }
        return out
    }

    private fun parseGameFromSnapshot(snap: DataSnapshot, fallbackSeats: List<Int> = emptyList()): LudoGameState {
        val tokens = parseTokensFromAny(snap.child("tokens").value, fallbackSeats)
        val lastSnap = snap.child("lastAction")
        val lastAction = LudoLastAction(
            seq = lastSnap.childLong("seq", 0L),
            type = LudoActionType.fromWire(lastSnap.childString("type", LudoActionType.NONE.wire)),
            seat = lastSnap.childInt("seat", 0),
            tokenIdx = lastSnap.childInt("tokenIdx", -1),
            fromStep = lastSnap.childInt("fromStep", -1),
            toStep = lastSnap.childInt("toStep", -1),
            capturedSeat = lastSnap.childInt("capturedSeat", -1),
            capturedTokenIdx = lastSnap.childInt("capturedTokenIdx", -1),
            dice = lastSnap.childInt("dice", 0)
        )
        val finishOrder = parseIntListFromAny(snap.child("finishOrder").value)
        val winners = parseStringListFromAny(snap.child("winners").value)
        val captures = parseSeatIntMapFromAny(snap.child("captures").value)
        val sixes = parseSeatIntMapFromAny(snap.child("sixes").value)
        val pity = parsePityMapFromAny(snap.child("pity").value)
        val recentRolls = parseRecentRollsMapFromAny(snap.child("recentRolls").value)
        val reactionSnap = snap.child("lastReaction")
        val lastReaction = if (reactionSnap.exists()) {
            val text = reactionSnap.childString("text")
            val id = reactionSnap.childString("id")
            if (text.isNotBlank() && id.isNotBlank()) {
                LudoLastReaction(
                    id = id,
                    seat = reactionSnap.childInt("seat", 0).coerceIn(0, 3),
                    senderUid = reactionSnap.childString("senderUid"),
                    text = text,
                    ts = reactionSnap.childLong("ts", 0L)
                )
            } else {
                null
            }
        } else {
            null
        }
        return LudoGameState(
            seq = snap.childLong("seq", 0L),
            matchId = snap.childString("matchId", ""),
            turnSeat = snap.childInt("turnSeat", 0),
            phase = LudoGamePhase.fromWire(snap.childString("phase", LudoGamePhase.ROLL.wire)),
            diceValue = snap.childInt("diceValue", 0),
            consecutiveSixes = snap.childInt("consecutiveSixes", 0),
            turnStartedAt = snap.childLong("turnStartedAt", 0L),
            tokens = tokens,
            lastAction = lastAction,
            finishOrder = finishOrder,
            winners = winners,
            captures = captures,
            sixes = sixes,
            lastConsumedOverrideId = snap.childString("lastConsumedOverrideId", ""),
            pity = pity,
            recentRolls = recentRolls,
            lastReaction = lastReaction
        )
    }

    private fun parseStringListFromAny(raw: Any?): List<String> = when (raw) {
        is List<*> -> raw.mapNotNull { it?.toString()?.takeIf { s -> s.isNotBlank() } }
        is Map<*, *> -> raw.entries
            .sortedBy { it.key?.toString()?.toIntOrNull() ?: Int.MAX_VALUE }
            .mapNotNull { it.value?.toString()?.takeIf { s -> s.isNotBlank() } }
        else -> emptyList()
    }

    private fun parseSeatIntMapFromAny(raw: Any?): Map<Int, Int> {
        val out = LinkedHashMap<Int, Int>()
        when (raw) {
            is Map<*, *> -> raw.forEach { (k, v) ->
                val seat = k?.toString()?.toIntOrNull() ?: return@forEach
                val count = (v as? Number)?.toInt() ?: v?.toString()?.toIntOrNull() ?: return@forEach
                out[seat] = count.coerceAtLeast(0)
            }
            is List<*> -> raw.forEachIndexed { idx, v ->
                val count = (v as? Number)?.toInt() ?: v?.toString()?.toIntOrNull() ?: return@forEachIndexed
                if (count > 0) out[idx] = count
            }
        }
        return out
    }

    private fun parsePityMapFromAny(raw: Any?): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        if (raw is Map<*, *>) {
            raw.forEach { (k, v) ->
                val uid = k?.toString()?.takeIf { it.isNotBlank() } ?: return@forEach
                val count = (v as? Number)?.toInt() ?: v?.toString()?.toIntOrNull() ?: return@forEach
                out[uid] = count.coerceAtLeast(0)
            }
        }
        return out
    }

    private fun parseRecentRollsMapFromAny(raw: Any?): Map<String, List<Int>> {
        val out = LinkedHashMap<String, List<Int>>()
        if (raw is Map<*, *>) {
            raw.forEach { (k, v) ->
                val uid = k?.toString()?.takeIf { it.isNotBlank() } ?: return@forEach
                val rolls = parseIntListFromAny(v)
                    .filter { it in 1..6 }
                    .takeLast(LudoMathEngine.RECENT_ROLL_WINDOW)
                if (rolls.isNotEmpty()) {
                    out[uid] = rolls
                }
            }
        }
        return out
    }

    /**
     * Handles Firebase RTDB's automatic coercion of integer-keyed maps into Lists cleanly,
     * and guarantees every active seat always has a clean 4-element List<Int>.
     */
    private fun parseTokensFromAny(raw: Any?, fallbackSeats: List<Int>): Map<Int, List<Int>> {
        val out = LinkedHashMap<Int, List<Int>>()
        when (raw) {
            is Map<*, *> -> {
                raw.forEach { (k, v) ->
                    val seat = k?.toString()?.toIntOrNull() ?: return@forEach
                    if (seat in 0..3) {
                        out[seat] = parseFixedFourSteps(v)
                    }
                }
            }
            is List<*> -> {
                raw.forEachIndexed { idx, v ->
                    if (idx in 0..3 && v != null) {
                        out[idx] = parseFixedFourSteps(v)
                    }
                }
            }
        }
        fallbackSeats.forEach { seat ->
            if (seat in 0..3 && !out.containsKey(seat)) {
                out[seat] = List(LudoEngine.TOKENS_PER_SEAT) { LudoEngine.BASE_STEP }
            }
        }
        return out
    }

    private fun parseFixedFourSteps(raw: Any?): List<Int> {
        val steps = MutableList(LudoEngine.TOKENS_PER_SEAT) { LudoEngine.BASE_STEP }
        fun toStepInt(value: Any?): Int =
            (value as? Number)?.toInt()
                ?: value?.toString()?.trim()?.toIntOrNull()
                ?: LudoEngine.BASE_STEP

        when (raw) {
            is List<*> -> {
                raw.forEachIndexed { idx, value ->
                    if (idx in 0 until LudoEngine.TOKENS_PER_SEAT && value != null) {
                        steps[idx] = toStepInt(value)
                    }
                }
            }
            is Map<*, *> -> {
                raw.forEach { (k, value) ->
                    val idx = k?.toString()?.trim()?.toIntOrNull()
                    if (idx != null && idx in 0 until LudoEngine.TOKENS_PER_SEAT && value != null) {
                        steps[idx] = toStepInt(value)
                    }
                }
            }
        }
        return steps
    }

    private fun parseIntListFromAny(raw: Any?): List<Int> = when (raw) {
        is List<*> -> raw.mapNotNull { (it as? Number)?.toInt() }
        is Map<*, *> -> raw.entries
            .sortedBy { it.key?.toString()?.toIntOrNull() ?: Int.MAX_VALUE }
            .mapNotNull { (it.value as? Number)?.toInt() }
        else -> emptyList()
    }

    private fun parseChatMessage(snap: DataSnapshot): LudoChatMessage? {
        val id = snap.key ?: return null
        val text = snap.childString("text")
        if (text.isBlank()) return null
        return LudoChatMessage(
            id = id,
            senderUid = snap.childString("senderUid"),
            senderName = snap.childString("senderName"),
            seat = snap.childInt("seat", 0),
            text = text,
            isQuickEmoji = snap.childBoolean("isQuickEmoji", false),
            ts = snap.childLong("ts", 0L)
        )
    }



    private fun friendlyRtdbError(t: Throwable): String {
        val exact = DiagnosticErrorFormatter.format(t)
        val url = runCatching { FirebaseProvider.resolveRealtimeDatabaseUrl() }.getOrDefault(FirebaseProvider.RTDB_URL)
        val raw = t.localizedMessage.orEmpty()
        return when {
            t is TimeoutCancellationException ->
                "Realtime Database timed out after ${RTDB_OP_TIMEOUT_MS / 1000}s. Verify your Realtime Database is active at $url and its Rules are published."
            raw.contains("Permission denied", ignoreCase = true) ->
                "Realtime Database permission denied. Publish database.rules.json in Firebase Console → Realtime Database → Rules.\n($exact | $url)"
            raw.contains("Failed to get FirebaseDatabase", ignoreCase = true) ||
                raw.contains("firebase_url", ignoreCase = true) ->
                "Firebase Realtime Database URL error.\n($exact | $url)"
            else -> "$exact\n(RTDB: $url)"
        }
    }

    companion object {
        private const val TAG = "LudoRepository"
        private const val RTDB_OP_TIMEOUT_MS = 12_000L
    }
}
