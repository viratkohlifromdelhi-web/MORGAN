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
import com.google.firebase.database.MutableData
import com.google.firebase.database.ServerValue
import com.google.firebase.database.Transaction
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume
import kotlin.random.Random

sealed interface LudoRoomMetaEvent {
    data class Loaded(val meta: LudoRoomMeta, val players: Map<String, LudoPlayer>) : LudoRoomMetaEvent
    data object Missing : LudoRoomMetaEvent
    data class ParseError(val message: String) : LudoRoomMetaEvent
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
        allowCustomDiceForAll: Boolean = false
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
                val initialGame = LudoGameState(
                    seq = 0L,
                    turnSeat = seats.first(),
                    phase = LudoGamePhase.ROLL,
                    diceValue = 0,
                    consecutiveSixes = 0,
                    turnStartedAt = 0L,
                    tokens = LudoGameState.defaultTokenMap(seats),
                    lastAction = LudoLastAction(),
                    finishOrder = emptyList()
                )

                val payload = mapOf(
                    "meta" to mapOf(
                        "roomCode" to allocated,
                        "hostUid" to hostUid,
                        "maxPlayers" to clampedMax,
                        "status" to LudoRoomStatus.WAITING.wire,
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

            // Scope seat-claim transaction strictly to leaf `players` node (never parent roomRef)
            // to avoid Firebase RTDB 23.0.0 SyncTree QuerySpec double-listen AssertionError.
            var rejectReason: String? = null
            val txResult = withTimeout(RTDB_OP_TIMEOUT_MS) {
                runRtdbTransaction(targetRef.child("players")) { playersNode ->
                    val existingPlayers = parsePlayersFromMutable(playersNode)

                    // Rejoining an existing seat is always allowed
                    val existingSelf = existingPlayers[uid]
                    if (existingSelf != null) {
                        playersNode.child(uid).child("online").value = true
                        playersNode.child(uid).child("displayName").value =
                            displayName.ifBlank { existingSelf.displayName }
                        playersNode.child(uid).child("photoUrl").value = photoUrl.ifBlank { existingSelf.photoUrl }
                        return@runRtdbTransaction Transaction.success(playersNode)
                    }

                    if (existingPlayers.size >= maxPlayers) {
                        rejectReason = "Room $roomCode is already full ($maxPlayers/$maxPlayers)."
                        return@runRtdbTransaction Transaction.abort()
                    }

                    val occupiedSeats = existingPlayers.values.map { it.seat }.toSet()
                    val assignedSeat = LudoEngine.nextAvailableSeat(maxPlayers, occupiedSeats)
                    if (assignedSeat == null) {
                        rejectReason = "No available seats left in room $roomCode."
                        return@runRtdbTransaction Transaction.abort()
                    }

                    playersNode.child(uid).value = mapOf(
                        "uid" to uid,
                        "username" to username,
                        "displayName" to displayName.ifBlank { username.ifBlank { "Player" } },
                        "photoUrl" to photoUrl,
                        "seat" to assignedSeat,
                        "ready" to true,
                        "online" to true,
                        "missedTurns" to 0
                    )
                    Transaction.success(playersNode)
                }
            }

            if (txResult.error != null) {
                return Result.failure(Exception(friendlyRtdbError(txResult.error.toException())))
            }
            if (!txResult.committed) {
                return Result.failure(IllegalStateException(rejectReason ?: "Unable to join room $roomCode."))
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
            val defaultTokens = LudoGameState.defaultTokenMap(activeSeats)
            val freshGame = LudoGameState(
                seq = 1L,
                turnSeat = firstActiveSeat,
                phase = LudoGamePhase.ROLL,
                diceValue = 0,
                consecutiveSixes = 0,
                turnStartedAt = System.currentTimeMillis(),
                tokens = defaultTokens,
                lastAction = LudoLastAction(seq = 1L, type = LudoActionType.NONE, seat = firstActiveSeat),
                finishOrder = emptyList()
            )

            // Strictly String keys for updateChildren so existing meta/players/hostUid are NEVER wiped
            val updates = LinkedHashMap<String, Any?>()
            updates["meta/status"] = LudoRoomStatus.PLAYING.wire
            updates["game/seq"] = 1L
            updates["game/turnSeat"] = firstActiveSeat
            updates["game/phase"] = LudoGamePhase.ROLL.wire
            updates["game/diceValue"] = 0
            updates["game/consecutiveSixes"] = 0
            updates["game/turnStartedAt"] = ServerValue.TIMESTAMP
            updates["game/tokens"] = activeSeats.associate { seat ->
                seat.toString() to List(4) { LudoEngine.BASE_STEP }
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

    suspend fun requestRematch(roomCode: String): Result<Unit> {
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

            val txResult = runRtdbTransaction(targetRef.child("game")) { gameNode ->
                val prevSeq = (gameNode.child("seq").value as? Number)?.toLong() ?: 0L
                val freshGame = LudoGameState(
                    seq = prevSeq + 1L,
                    turnSeat = activeSeats.first(),
                    phase = LudoGamePhase.ROLL,
                    diceValue = 0,
                    consecutiveSixes = 0,
                    turnStartedAt = 0L,
                    tokens = LudoGameState.defaultTokenMap(activeSeats),
                    lastAction = LudoLastAction(seq = prevSeq + 1L, type = LudoActionType.NONE, seat = activeSeats.first()),
                    finishOrder = emptyList()
                )
                gameNode.value = gameStateToWireMap(freshGame, useServerTurnTimestamp = true)
                Transaction.success(gameNode)
            }
            if (txResult.error != null) {
                Result.failure(Exception(friendlyRtdbError(txResult.error.toException())))
            } else {
                val updates = mutableMapOf<String, Any?>(
                    "meta/status" to LudoRoomStatus.PLAYING.wire,
                    "adminOverrides/nextDice" to null
                )
                players.keys.forEach { pid ->
                    updates["players/$pid/missedTurns"] = 0
                }
                runCatching { targetRef.updateChildren(updates).await() }
                Result.success(Unit)
            }
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    suspend fun commitRoll(
        roomCode: String,
        seat: Int,
        dice: Int,
        actorUid: String,
        resetMissedTurns: Boolean,
        forcedDice: Int? = null,
        allowForcedDice: Boolean = false,
        ignoreTripleSixPenalty: Boolean = false
    ): Result<Int?> {
        return try {
            val targetRef = roomRef(roomCode)
            val playersSnap = withTimeout(RTDB_OP_TIMEOUT_MS) { targetRef.child("players").get().await() }
            val players = parsePlayersFromSnapshot(playersSnap)
            val activeSeats = players.values.map { it.seat }.sorted()
            if (activeSeats.isEmpty()) return Result.success(null)

            val roomAllowCustom = runCatching {
                (targetRef.child("meta").child("allowCustomDiceForAll").get().await().value as? Boolean) == true
            }.getOrDefault(false)
            val queuedOverride = runCatching {
                (targetRef.child("adminOverrides").child("nextDice").child(seat.toString()).get().await().value as? Number)
                    ?.toInt()?.takeIf { it in 1..6 }
            }.getOrNull()

            val effectiveDice = when {
                queuedOverride != null -> queuedOverride
                forcedDice != null && forcedDice in 1..6 && (allowForcedDice || roomAllowCustom) -> forcedDice
                else -> dice
            }

            var resolvedDice: Int? = null
            val txResult = runRtdbTransaction(targetRef.child("game")) { gameNode ->
                if (gameNode.value == null) return@runRtdbTransaction Transaction.success(gameNode)
                val game = parseGameFromMutable(gameNode, activeSeats)
                val outcome = LudoEngine.applyRoll(
                    game = game,
                    seat = seat,
                    dice = effectiveDice,
                    activeSeats = activeSeats,
                    nowMs = System.currentTimeMillis(),
                    ignoreTripleSixPenalty = ignoreTripleSixPenalty
                ) ?: return@runRtdbTransaction Transaction.abort()

                resolvedDice = effectiveDice
                gameNode.value = gameStateToWireMap(
                    outcome.nextState,
                    useServerTurnTimestamp = true
                )
                Transaction.success(gameNode)
            }
            if (txResult.error != null) {
                Result.failure(Exception(friendlyRtdbError(txResult.error.toException())))
            } else {
                if (txResult.committed) {
                    val sideUpdates = mutableMapOf<String, Any?>()
                    if (queuedOverride != null) {
                        sideUpdates["adminOverrides/nextDice/$seat"] = null
                    }
                    if (resetMissedTurns && players.containsKey(actorUid)) {
                        sideUpdates["players/$actorUid/missedTurns"] = 0
                    }
                    if (sideUpdates.isNotEmpty()) {
                        runCatching { targetRef.updateChildren(sideUpdates).await() }
                    }
                }
                Result.success(if (txResult.committed) resolvedDice else null)
            }
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    suspend fun commitSkipNoMoves(roomCode: String, expectedSeq: Long): Result<Boolean> {
        return try {
            val targetRef = roomRef(roomCode)
            val playersSnap = withTimeout(RTDB_OP_TIMEOUT_MS) { targetRef.child("players").get().await() }
            val activeSeats = parsePlayersFromSnapshot(playersSnap).values.map { it.seat }.sorted()
            if (activeSeats.isEmpty()) return Result.success(false)

            val txResult = runRtdbTransaction(targetRef.child("game")) { gameNode ->
                if (gameNode.value == null) return@runRtdbTransaction Transaction.success(gameNode)
                val game = parseGameFromMutable(gameNode, activeSeats)
                if (game.seq != expectedSeq) return@runRtdbTransaction Transaction.abort()

                val next = LudoEngine.applySkipNoMoves(
                    game = game,
                    activeSeats = activeSeats,
                    nowMs = System.currentTimeMillis()
                ) ?: return@runRtdbTransaction Transaction.abort()

                gameNode.value = gameStateToWireMap(next, useServerTurnTimestamp = true)
                Transaction.success(gameNode)
            }
            if (txResult.error != null) {
                Result.failure(Exception(friendlyRtdbError(txResult.error.toException())))
            } else {
                Result.success(txResult.committed)
            }
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    suspend fun commitMove(
        roomCode: String,
        seat: Int,
        tokenIdx: Int,
        actorUid: String,
        resetMissedTurns: Boolean
    ): Result<Boolean> {
        return try {
            val targetRef = roomRef(roomCode)
            val playersSnap = withTimeout(RTDB_OP_TIMEOUT_MS) { targetRef.child("players").get().await() }
            val players = parsePlayersFromSnapshot(playersSnap)
            val activeSeats = players.values.map { it.seat }.sorted()
            if (activeSeats.isEmpty()) return Result.success(false)

            val shieldedSeats = runCatching {
                parseShieldedSeatsFromAny(
                    targetRef.child("adminOverrides").child("shieldedSeats").get().await().value
                )
            }.getOrDefault(emptySet())

            var matchFinished = false
            val txResult = runRtdbTransaction(targetRef.child("game")) { gameNode ->
                if (gameNode.value == null) return@runRtdbTransaction Transaction.success(gameNode)
                val game = parseGameFromMutable(gameNode, activeSeats)
                val outcome = LudoEngine.applyMove(
                    game = game,
                    seat = seat,
                    tokenIdx = tokenIdx,
                    activeSeats = activeSeats,
                    nowMs = System.currentTimeMillis(),
                    shieldedSeats = shieldedSeats
                ) ?: return@runRtdbTransaction Transaction.abort()

                matchFinished = outcome.matchFinished
                gameNode.value = gameStateToWireMap(
                    outcome.nextState,
                    useServerTurnTimestamp = true
                )
                Transaction.success(gameNode)
            }
            if (txResult.error != null) {
                Result.failure(Exception(friendlyRtdbError(txResult.error.toException())))
            } else {
                if (txResult.committed) {
                    val sideUpdates = mutableMapOf<String, Any?>()
                    if (matchFinished) {
                        sideUpdates["meta/status"] = LudoRoomStatus.FINISHED.wire
                    }
                    if (resetMissedTurns && players.containsKey(actorUid)) {
                        sideUpdates["players/$actorUid/missedTurns"] = 0
                    }
                    if (sideUpdates.isNotEmpty()) {
                        runCatching { targetRef.updateChildren(sideUpdates).await() }
                    }
                }
                Result.success(txResult.committed)
            }
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    /**
     * Deterministic autopilot transaction triggered when the 60s timer expires or the active player
     * is offline >5s. Commits roll + best move atomically on the leaf `game` node and increments missedTurns.
     */
    suspend fun commitTimeoutAutoPlay(
        roomCode: String,
        expectedSeq: Long,
        activeSeat: Int
    ): Result<Boolean> {
        return try {
            val targetRef = roomRef(roomCode)
            val playersSnap = withTimeout(RTDB_OP_TIMEOUT_MS) { targetRef.child("players").get().await() }
            val players = parsePlayersFromSnapshot(playersSnap)
            val activeSeats = players.values.map { it.seat }.sorted()
            if (activeSeats.isEmpty()) return Result.success(false)

            val shieldedSeats = runCatching {
                parseShieldedSeatsFromAny(
                    targetRef.child("adminOverrides").child("shieldedSeats").get().await().value
                )
            }.getOrDefault(emptySet())
            val queuedOverride = runCatching {
                (targetRef.child("adminOverrides").child("nextDice").child(activeSeat.toString()).get().await().value as? Number)
                    ?.toInt()?.takeIf { it in 1..6 }
            }.getOrNull()

            var matchFinished = false
            var consumedOverride = false
            val txResult = runRtdbTransaction(targetRef.child("game")) { gameNode ->
                if (gameNode.value == null) return@runRtdbTransaction Transaction.success(gameNode)
                val game = parseGameFromMutable(gameNode, activeSeats)
                if (game.seq != expectedSeq || game.turnSeat != activeSeat || game.phase == LudoGamePhase.FINISHED) {
                    return@runRtdbTransaction Transaction.abort()
                }

                val nowMs = System.currentTimeMillis()
                var workingState = game
                matchFinished = false
                consumedOverride = false

                if (workingState.phase == LudoGamePhase.ROLL) {
                    val rolledDice = if (queuedOverride != null) {
                        consumedOverride = true
                        queuedOverride
                    } else {
                        Random.nextInt(1, 7)
                    }
                    val rollOutcome = LudoEngine.applyRoll(
                        game = workingState,
                        seat = activeSeat,
                        dice = rolledDice,
                        activeSeats = activeSeats,
                        nowMs = nowMs
                    ) ?: return@runRtdbTransaction Transaction.abort()

                    workingState = rollOutcome.nextState
                    if (!rollOutcome.wasTripleSix) {
                        val bestToken = LudoEngine.chooseSmartAutoMove(workingState, activeSeat, rolledDice)
                        if (bestToken != null) {
                            val moveOutcome = LudoEngine.applyMove(
                                game = workingState,
                                seat = activeSeat,
                                tokenIdx = bestToken,
                                activeSeats = activeSeats,
                                nowMs = nowMs,
                                shieldedSeats = shieldedSeats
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
                    val bestToken = LudoEngine.chooseSmartAutoMove(workingState, activeSeat, workingState.diceValue)
                    if (bestToken != null) {
                        val moveOutcome = LudoEngine.applyMove(
                            game = workingState,
                            seat = activeSeat,
                            tokenIdx = bestToken,
                            activeSeats = activeSeats,
                            nowMs = nowMs,
                            shieldedSeats = shieldedSeats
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

                gameNode.value = gameStateToWireMap(
                    workingState,
                    useServerTurnTimestamp = true
                )
                Transaction.success(gameNode)
            }
            if (txResult.error != null) {
                Result.failure(Exception(friendlyRtdbError(txResult.error.toException())))
            } else {
                if (txResult.committed) {
                    val sideUpdates = mutableMapOf<String, Any?>()
                    if (consumedOverride) {
                        sideUpdates["adminOverrides/nextDice/$activeSeat"] = null
                    }
                    if (matchFinished) {
                        sideUpdates["meta/status"] = LudoRoomStatus.FINISHED.wire
                    }
                    val activePlayer = players.values.firstOrNull { it.seat == activeSeat }
                    if (activePlayer != null) {
                        val nextMissed = (activePlayer.missedTurns + 1).coerceAtMost(99)
                        sideUpdates["players/${activePlayer.uid}/missedTurns"] = nextMissed
                    }
                    if (sideUpdates.isNotEmpty()) {
                        runCatching { targetRef.updateChildren(sideUpdates).await() }
                    }
                }
                Result.success(txResult.committed)
            }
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
                    close(Exception(friendlyRtdbError(error.toException())))
                }
            }
            val playersListener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    runCatching { parsePlayersFromSnapshot(snapshot) }
                        .onSuccess { parsed ->
                            latestPlayers = parsed
                            emitCombined()
                        }
                        .onFailure { err ->
                            Log.e(TAG, "Failed to parse players for $code", err)
                            trySend(LudoRoomMetaEvent.ParseError(err.localizedMessage ?: "Malformed player list"))
                        }
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "Players listener cancelled: ${error.message}")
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
                close(Exception(friendlyRtdbError(error.toException())))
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

    suspend fun setOpponentNextDice(roomCode: String, targetSeat: Int, diceOrNull: Int?) {
        runCatching {
            val node = roomRef(roomCode)
                .child("adminOverrides")
                .child("nextDice")
                .child(targetSeat.toString())
            if (diceOrNull == null || diceOrNull !in 1..6) {
                node.removeValue().await()
            } else {
                node.setValue(diceOrNull).await()
            }
        }.onFailure { Log.w(TAG, "setOpponentNextDice warning: ${it.message}") }
    }

    suspend fun syncSeatShield(roomCode: String, seat: Int, shielded: Boolean) {
        runCatching {
            val node = roomRef(roomCode)
                .child("adminOverrides")
                .child("shieldedSeats")
                .child(seat.toString())
            if (shielded) {
                node.setValue(true).await()
            } else {
                node.removeValue().await()
            }
        }.onFailure { Log.w(TAG, "syncSeatShield warning: ${it.message}") }
    }

    suspend fun clearAdminOverridesForRoom(roomCode: String, seat: Int?) {
        runCatching {
            val overridesRef = roomRef(roomCode).child("adminOverrides")
            overridesRef.child("nextDice").removeValue().await()
            if (seat != null) {
                overridesRef.child("shieldedSeats").child(seat.toString()).removeValue().await()
            }
        }.onFailure { Log.w(TAG, "clearAdminOverridesForRoom warning: ${it.message}") }
    }

    suspend fun commitForceUnlockToken(roomCode: String, seat: Int): Result<Boolean> {
        return try {
            val targetRef = roomRef(roomCode)
            val txResult = runRtdbTransaction(targetRef) { currentData ->
                if (currentData.value == null) return@runRtdbTransaction Transaction.success(currentData)
                val players = parsePlayersFromMutable(currentData.child("players"))
                val activeSeats = players.values.map { it.seat }.sorted()
                val game = parseGameFromMutable(currentData.child("game"), activeSeats)
                val next = LudoEngine.applyForceUnlockToken(game, seat, System.currentTimeMillis())
                    ?: return@runRtdbTransaction Transaction.abort()
                currentData.child("game").value = gameStateToWireMap(next, useServerTurnTimestamp = true)
                Transaction.success(currentData)
            }
            Result.success(txResult.committed)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    suspend fun commitJumpTokenHome(roomCode: String, seat: Int): Result<Boolean> {
        return try {
            val targetRef = roomRef(roomCode)
            val txResult = runRtdbTransaction(targetRef) { currentData ->
                if (currentData.value == null) return@runRtdbTransaction Transaction.success(currentData)
                val players = parsePlayersFromMutable(currentData.child("players"))
                val activeSeats = players.values.map { it.seat }.sorted()
                val game = parseGameFromMutable(currentData.child("game"), activeSeats)
                val outcome = LudoEngine.applyJumpTokenHome(game, seat, activeSeats, System.currentTimeMillis())
                    ?: return@runRtdbTransaction Transaction.abort()
                currentData.child("game").value = gameStateToWireMap(outcome.nextState, useServerTurnTimestamp = true)
                if (outcome.matchFinished) {
                    currentData.child("meta").child("status").value = LudoRoomStatus.FINISHED.wire
                }
                Transaction.success(currentData)
            }
            Result.success(txResult.committed)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    suspend fun commitGrantExtraTurn(roomCode: String, seat: Int): Result<Boolean> {
        return try {
            val targetRef = roomRef(roomCode)
            val txResult = runRtdbTransaction(targetRef) { currentData ->
                if (currentData.value == null) return@runRtdbTransaction Transaction.success(currentData)
                val players = parsePlayersFromMutable(currentData.child("players"))
                val activeSeats = players.values.map { it.seat }.sorted()
                val game = parseGameFromMutable(currentData.child("game"), activeSeats)
                val next = LudoEngine.applyGrantExtraTurn(game, seat, System.currentTimeMillis())
                    ?: return@runRtdbTransaction Transaction.abort()
                currentData.child("game").value = gameStateToWireMap(next, useServerTurnTimestamp = true)
                Transaction.success(currentData)
            }
            Result.success(txResult.committed)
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

    // --- RTDB Wire Serialization & Parsing ---

    private fun gameStateToWireMap(
        game: LudoGameState,
        useServerTurnTimestamp: Boolean
    ): Map<String, Any> {
        val tokenWire = game.tokens.entries.associate { (seat, steps) ->
            seat.toString() to steps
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
            "turnSeat" to game.turnSeat,
            "phase" to game.phase.wire,
            "diceValue" to game.diceValue,
            "consecutiveSixes" to game.consecutiveSixes,
            "turnStartedAt" to if (useServerTurnTimestamp) ServerValue.TIMESTAMP else game.turnStartedAt,
            "tokens" to tokenWire,
            "lastAction" to lastActionWire,
            "finishOrder" to game.finishOrder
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
            allowCustomDiceForAll = snap.childBoolean("allowCustomDiceForAll", false)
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

    private fun parsePlayersFromMutable(node: MutableData): Map<String, LudoPlayer> {
        val out = LinkedHashMap<String, LudoPlayer>()
        for (child in node.children) {
            val map = child.value as? Map<*, *> ?: continue
            val uid = (map["uid"] as? String) ?: child.key ?: continue
            out[uid] = LudoPlayer(
                uid = uid,
                username = (map["username"] as? String).orEmpty(),
                displayName = (map["displayName"] as? String).orEmpty(),
                photoUrl = (map["photoUrl"] as? String).orEmpty(),
                seat = (map["seat"] as? Number)?.toInt() ?: 0,
                ready = (map["ready"] as? Boolean) ?: true,
                online = (map["online"] as? Boolean) ?: false,
                missedTurns = (map["missedTurns"] as? Number)?.toInt() ?: 0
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
        return LudoGameState(
            seq = snap.childLong("seq", 0L),
            turnSeat = snap.childInt("turnSeat", 0),
            phase = LudoGamePhase.fromWire(snap.childString("phase", LudoGamePhase.ROLL.wire)),
            diceValue = snap.childInt("diceValue", 0),
            consecutiveSixes = snap.childInt("consecutiveSixes", 0),
            turnStartedAt = snap.childLong("turnStartedAt", 0L),
            tokens = tokens,
            lastAction = lastAction,
            finishOrder = finishOrder
        )
    }

    private fun parseGameFromMutable(node: MutableData, activeSeats: List<Int>): LudoGameState {
        val map = node.value as? Map<*, *> ?: return LudoGameState(
            tokens = LudoGameState.defaultTokenMap(activeSeats)
        )
        val tokens = parseTokensFromAny(map["tokens"], activeSeats)
        val lastMap = map["lastAction"] as? Map<*, *>
        val lastAction = if (lastMap != null) {
            LudoLastAction(
                seq = (lastMap["seq"] as? Number)?.toLong() ?: 0L,
                type = LudoActionType.fromWire(lastMap["type"] as? String),
                seat = (lastMap["seat"] as? Number)?.toInt() ?: 0,
                tokenIdx = (lastMap["tokenIdx"] as? Number)?.toInt() ?: -1,
                fromStep = (lastMap["fromStep"] as? Number)?.toInt() ?: -1,
                toStep = (lastMap["toStep"] as? Number)?.toInt() ?: -1,
                capturedSeat = (lastMap["capturedSeat"] as? Number)?.toInt() ?: -1,
                capturedTokenIdx = (lastMap["capturedTokenIdx"] as? Number)?.toInt() ?: -1,
                dice = (lastMap["dice"] as? Number)?.toInt() ?: 0
            )
        } else {
            LudoLastAction()
        }
        return LudoGameState(
            seq = (map["seq"] as? Number)?.toLong() ?: 0L,
            turnSeat = (map["turnSeat"] as? Number)?.toInt() ?: 0,
            phase = LudoGamePhase.fromWire(map["phase"] as? String),
            diceValue = (map["diceValue"] as? Number)?.toInt() ?: 0,
            consecutiveSixes = (map["consecutiveSixes"] as? Number)?.toInt() ?: 0,
            turnStartedAt = (map["turnStartedAt"] as? Number)?.toLong() ?: 0L,
            tokens = tokens,
            lastAction = lastAction,
            finishOrder = parseIntListFromAny(map["finishOrder"])
        )
    }

    /**
     * Handles Firebase RTDB's automatic coercion of integer-keyed maps into Lists cleanly.
     */
    private fun parseTokensFromAny(raw: Any?, fallbackSeats: List<Int>): Map<Int, List<Int>> {
        val out = LinkedHashMap<Int, List<Int>>()
        when (raw) {
            is Map<*, *> -> {
                raw.forEach { (k, v) ->
                    val seat = k?.toString()?.toIntOrNull() ?: return@forEach
                    val steps = parseFixedFourSteps(v)
                    out[seat] = steps
                }
            }
            is List<*> -> {
                raw.forEachIndexed { idx, v ->
                    if (v != null) {
                        out[idx] = parseFixedFourSteps(v)
                    }
                }
            }
        }
        if (out.isEmpty() && fallbackSeats.isNotEmpty()) {
            fallbackSeats.forEach { seat ->
                out[seat] = List(4) { LudoEngine.BASE_STEP }
            }
        }
        return out
    }

    private fun parseFixedFourSteps(raw: Any?): List<Int> {
        val steps = MutableList(4) { LudoEngine.BASE_STEP }
        when (raw) {
            is List<*> -> {
                raw.forEachIndexed { idx, value ->
                    if (idx in 0..3 && value is Number) {
                        steps[idx] = value.toInt()
                    }
                }
            }
            is Map<*, *> -> {
                raw.forEach { (k, value) ->
                    val idx = k?.toString()?.toIntOrNull()
                    if (idx != null && idx in 0..3 && value is Number) {
                        steps[idx] = value.toInt()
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

    private data class RtdbTxResult(
        val error: DatabaseError?,
        val committed: Boolean,
        val snapshot: DataSnapshot?
    )

    private suspend fun runRtdbTransaction(
        ref: DatabaseReference,
        doTransaction: (MutableData) -> Transaction.Result
    ): RtdbTxResult = transactionMutex.withLock {
        suspendCancellableCoroutine { cont ->
            ref.runTransaction(
                object : Transaction.Handler {
                    override fun doTransaction(currentData: MutableData): Transaction.Result =
                        doTransaction(currentData)

                    override fun onComplete(
                        error: DatabaseError?,
                        committed: Boolean,
                        currentData: DataSnapshot?
                    ) {
                        if (cont.isActive) {
                            cont.resume(RtdbTxResult(error, committed, currentData))
                        }
                    }
                },
                false
            )
        }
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
