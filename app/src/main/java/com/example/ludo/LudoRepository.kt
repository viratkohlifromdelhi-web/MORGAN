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
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume
import kotlin.random.Random

/**
 * Ultra-low-latency Firebase Realtime Database repository for multiplayer Ludo.
 *
 * Keeps meta+players, game state, and in-game chat strictly decoupled on separate listeners
 * so chat messages never trigger board recompositions.
 * Uses FirebaseProvider with an explicit RTDB URL so it NEVER crashes when google-services.json
 * lacks a firebase_url field.
 */
class LudoRepository(
    private val databaseProvider: () -> FirebaseDatabase = {
        FirebaseProvider.getRealtimeDatabase().getOrThrow()
    }
) {
    private var cachedDatabase: FirebaseDatabase? = null

    private fun requireDatabase(): FirebaseDatabase {
        cachedDatabase?.let { return it }
        val db = databaseProvider()
        cachedDatabase = db
        return db
    }

    private val roomsRef: DatabaseReference get() = requireDatabase().getReference("ludoRooms")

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
                trySend(snapshot.getValue(Long::class.java) ?: 0L)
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
        val db = runCatching { requireDatabase() }.getOrNull() ?: return
        val connectedRef = db.getReference(".info/connected")
        val onlineRef = db.getReference("ludoRooms").child(roomCode).child("players").child(uid).child("online")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val connected = snapshot.getValue(Boolean::class.java) == true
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
                    val candidate = LudoEngine.generateRoomCode()
                    val snap = roomsRef.child(candidate).child("meta").get().await()
                    if (!snap.exists()) {
                        chosenCode = candidate
                        return@repeat
                    }
                }
                val allocated = chosenCode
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

                roomsRef.child(allocated).setValue(payload).await()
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
            val roomRef = roomsRef.child(roomCode)
            // Quick existence check before transaction so users get immediate feedback
            val initialSnap = withTimeout(RTDB_OP_TIMEOUT_MS) {
                roomRef.child("meta").get().await()
            }
            if (!initialSnap.exists()) {
                return Result.failure(IllegalStateException("Room $roomCode was not found."))
            }

            var rejectReason: String? = null
            val txResult = withTimeout(RTDB_OP_TIMEOUT_MS) {
                runRtdbTransaction(roomRef) { currentData ->
                val rawMap = currentData.value as? Map<*, *>
                    ?: return@runRtdbTransaction Transaction.success(currentData)

                val metaMap = rawMap["meta"] as? Map<*, *>
                if (metaMap == null) {
                    rejectReason = "Room $roomCode no longer exists."
                    return@runRtdbTransaction Transaction.abort()
                }
                val status = LudoRoomStatus.fromWire(metaMap["status"] as? String)
                val maxPlayers = ((metaMap["maxPlayers"] as? Number)?.toInt() ?: 4).coerceIn(2, 4)

                val playersNode = currentData.child("players")
                val existingPlayers = parsePlayersFromMutable(playersNode)

                // Rejoining an existing seat is always allowed (even if match is already playing)
                val existingSelf = existingPlayers[uid]
                if (existingSelf != null) {
                    playersNode.child(uid).child("online").value = true
                    playersNode.child(uid).child("displayName").value =
                        displayName.ifBlank { existingSelf.displayName }
                    playersNode.child(uid).child("photoUrl").value = photoUrl.ifBlank { existingSelf.photoUrl }
                    return@runRtdbTransaction Transaction.success(currentData)
                }

                if (status != LudoRoomStatus.WAITING) {
                    rejectReason = "Match already started in room $roomCode."
                    return@runRtdbTransaction Transaction.abort()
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
                Transaction.success(currentData)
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

    suspend fun startMatch(roomCode: String, hostUid: String): Result<Unit> {
        return try {
            val roomRef = roomsRef.child(roomCode)
            var rejectReason: String? = null
            val txResult = runRtdbTransaction(roomRef) { currentData ->
                val rawMap = currentData.value as? Map<*, *>
                    ?: return@runRtdbTransaction Transaction.success(currentData)
                val metaMap = rawMap["meta"] as? Map<*, *>
                if (metaMap == null) {
                    rejectReason = "Room not found."
                    return@runRtdbTransaction Transaction.abort()
                }
                val actualHost = metaMap["hostUid"] as? String
                if (actualHost != hostUid) {
                    rejectReason = "Only the room host can start the match."
                    return@runRtdbTransaction Transaction.abort()
                }
                val players = parsePlayersFromMutable(currentData.child("players"))
                val onlinePlayers = players.values.filter { it.online }
                if (onlinePlayers.size < 2) {
                    rejectReason = "At least 2 online players are needed to start."
                    return@runRtdbTransaction Transaction.abort()
                }

                val activeSeats = players.values.map { it.seat }.sorted()
                val freshGame = LudoGameState(
                    seq = 1L,
                    turnSeat = activeSeats.first(),
                    phase = LudoGamePhase.ROLL,
                    diceValue = 0,
                    consecutiveSixes = 0,
                    turnStartedAt = 0L,
                    tokens = LudoGameState.defaultTokenMap(activeSeats),
                    lastAction = LudoLastAction(seq = 1L, type = LudoActionType.NONE, seat = activeSeats.first()),
                    finishOrder = emptyList()
                )
                currentData.child("meta").child("status").value = LudoRoomStatus.PLAYING.wire
                currentData.child("game").value = gameStateToWireMap(freshGame, useServerTurnTimestamp = true)
                players.keys.forEach { pid ->
                    currentData.child("players").child(pid).child("missedTurns").value = 0
                }
                Transaction.success(currentData)
            }
            if (txResult.error != null) {
                Result.failure(Exception(friendlyRtdbError(txResult.error.toException())))
            } else if (!txResult.committed) {
                Result.failure(IllegalStateException(rejectReason ?: "Could not start match."))
            } else {
                Result.success(Unit)
            }
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    suspend fun requestRematch(roomCode: String): Result<Unit> {
        return try {
            val roomRef = roomsRef.child(roomCode)
            val txResult = runRtdbTransaction(roomRef) { currentData ->
                if (currentData.value == null) return@runRtdbTransaction Transaction.success(currentData)
                val players = parsePlayersFromMutable(currentData.child("players"))
                if (players.size < 2) return@runRtdbTransaction Transaction.abort()

                val activeSeats = players.values.map { it.seat }.sorted()
                val prevSeq = (currentData.child("game").child("seq").value as? Number)?.toLong() ?: 0L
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
                currentData.child("meta").child("status").value = LudoRoomStatus.PLAYING.wire
                currentData.child("game").value = gameStateToWireMap(freshGame, useServerTurnTimestamp = true)
                currentData.child("adminOverrides").child("nextDice").value = null
                players.keys.forEach { pid ->
                    currentData.child("players").child(pid).child("missedTurns").value = 0
                }
                Transaction.success(currentData)
            }
            if (txResult.error != null) {
                Result.failure(Exception(friendlyRtdbError(txResult.error.toException())))
            } else {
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
            val roomRef = roomsRef.child(roomCode)
            var resolvedDice: Int? = null
            val txResult = runRtdbTransaction(roomRef) { currentData ->
                if (currentData.value == null) return@runRtdbTransaction Transaction.success(currentData)
                val players = parsePlayersFromMutable(currentData.child("players"))
                val activeSeats = players.values.map { it.seat }.sorted()
                val game = parseGameFromMutable(currentData.child("game"), activeSeats)
                val roomAllowCustom = (currentData.child("meta").child("allowCustomDiceForAll").value as? Boolean) == true

                // Check for a pending Admin opponent roll override and consume it atomically
                val overrideNode = currentData.child("adminOverrides").child("nextDice").child(seat.toString())
                val queuedOverride = (overrideNode.value as? Number)?.toInt()?.takeIf { it in 1..6 }

                val effectiveDice = when {
                    queuedOverride != null -> {
                        overrideNode.value = null
                        queuedOverride
                    }
                    forcedDice != null && forcedDice in 1..6 && (allowForcedDice || roomAllowCustom) -> forcedDice
                    else -> dice
                }

                val outcome = LudoEngine.applyRoll(
                    game = game,
                    seat = seat,
                    dice = effectiveDice,
                    activeSeats = activeSeats,
                    nowMs = System.currentTimeMillis(),
                    ignoreTripleSixPenalty = ignoreTripleSixPenalty
                ) ?: return@runRtdbTransaction Transaction.abort()

                resolvedDice = effectiveDice
                currentData.child("game").value = gameStateToWireMap(
                    outcome.nextState,
                    useServerTurnTimestamp = true
                )
                if (resetMissedTurns && players.containsKey(actorUid)) {
                    currentData.child("players").child(actorUid).child("missedTurns").value = 0
                }
                Transaction.success(currentData)
            }
            if (txResult.error != null) {
                Result.failure(Exception(friendlyRtdbError(txResult.error.toException())))
            } else {
                Result.success(if (txResult.committed) resolvedDice else null)
            }
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    suspend fun commitSkipNoMoves(roomCode: String, expectedSeq: Long): Result<Boolean> {
        return try {
            val roomRef = roomsRef.child(roomCode)
            val txResult = runRtdbTransaction(roomRef) { currentData ->
                if (currentData.value == null) return@runRtdbTransaction Transaction.success(currentData)
                val players = parsePlayersFromMutable(currentData.child("players"))
                val activeSeats = players.values.map { it.seat }.sorted()
                val game = parseGameFromMutable(currentData.child("game"), activeSeats)
                if (game.seq != expectedSeq) return@runRtdbTransaction Transaction.abort()

                val next = LudoEngine.applySkipNoMoves(
                    game = game,
                    activeSeats = activeSeats,
                    nowMs = System.currentTimeMillis()
                ) ?: return@runRtdbTransaction Transaction.abort()

                currentData.child("game").value = gameStateToWireMap(next, useServerTurnTimestamp = true)
                Transaction.success(currentData)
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
            val roomRef = roomsRef.child(roomCode)
            val txResult = runRtdbTransaction(roomRef) { currentData ->
                if (currentData.value == null) return@runRtdbTransaction Transaction.success(currentData)
                val players = parsePlayersFromMutable(currentData.child("players"))
                val activeSeats = players.values.map { it.seat }.sorted()
                val game = parseGameFromMutable(currentData.child("game"), activeSeats)
                val shieldedSeats = parseShieldedSeatsFromAny(
                    currentData.child("adminOverrides").child("shieldedSeats").value
                )

                val outcome = LudoEngine.applyMove(
                    game = game,
                    seat = seat,
                    tokenIdx = tokenIdx,
                    activeSeats = activeSeats,
                    nowMs = System.currentTimeMillis(),
                    shieldedSeats = shieldedSeats
                ) ?: return@runRtdbTransaction Transaction.abort()

                currentData.child("game").value = gameStateToWireMap(
                    outcome.nextState,
                    useServerTurnTimestamp = true
                )
                if (outcome.matchFinished) {
                    currentData.child("meta").child("status").value = LudoRoomStatus.FINISHED.wire
                }
                if (resetMissedTurns && players.containsKey(actorUid)) {
                    currentData.child("players").child(actorUid).child("missedTurns").value = 0
                }
                Transaction.success(currentData)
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

    /**
     * Deterministic autopilot transaction triggered when the 18s timer expires or the active player
     * is offline >5s. Commits roll + best move atomically and increments missedTurns.
     */
    suspend fun commitTimeoutAutoPlay(
        roomCode: String,
        expectedSeq: Long,
        activeSeat: Int
    ): Result<Boolean> {
        return try {
            val roomRef = roomsRef.child(roomCode)
            val txResult = runRtdbTransaction(roomRef) { currentData ->
                if (currentData.value == null) return@runRtdbTransaction Transaction.success(currentData)
                val players = parsePlayersFromMutable(currentData.child("players"))
                val activeSeats = players.values.map { it.seat }.sorted()
                val game = parseGameFromMutable(currentData.child("game"), activeSeats)
                val shieldedSeats = parseShieldedSeatsFromAny(
                    currentData.child("adminOverrides").child("shieldedSeats").value
                )

                if (game.seq != expectedSeq || game.turnSeat != activeSeat || game.phase == LudoGamePhase.FINISHED) {
                    return@runRtdbTransaction Transaction.abort()
                }

                val nowMs = System.currentTimeMillis()
                var workingState = game
                var matchFinished = false

                if (workingState.phase == LudoGamePhase.ROLL) {
                    val overrideNode = currentData.child("adminOverrides").child("nextDice").child(activeSeat.toString())
                    val queuedOverride = (overrideNode.value as? Number)?.toInt()?.takeIf { it in 1..6 }
                    val rolledDice = if (queuedOverride != null) {
                        overrideNode.value = null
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

                currentData.child("game").value = gameStateToWireMap(
                    workingState,
                    useServerTurnTimestamp = true
                )
                if (matchFinished) {
                    currentData.child("meta").child("status").value = LudoRoomStatus.FINISHED.wire
                }
                val activePlayer = players.values.firstOrNull { it.seat == activeSeat }
                if (activePlayer != null) {
                    val nextMissed = (activePlayer.missedTurns + 1).coerceAtMost(99)
                    currentData.child("players").child(activePlayer.uid).child("missedTurns").value = nextMissed
                }
                Transaction.success(currentData)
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

    suspend fun leaveRoom(roomCode: String, uid: String) {
        detachPresence()
        runCatching {
            val roomRef = roomsRef.child(roomCode)
            val snap = roomRef.get().await()
            if (!snap.exists()) return
            val status = LudoRoomStatus.fromWire(snap.child("meta").child("status").getValue(String::class.java))
            val hostUid = snap.child("meta").child("hostUid").getValue(String::class.java).orEmpty()
            val players = parsePlayersFromSnapshot(snap.child("players"))

            if (status == LudoRoomStatus.WAITING) {
                val remaining = players.filterKeys { it != uid }
                if (remaining.isEmpty() || remaining.values.none { it.online }) {
                    roomRef.removeValue().await()
                } else {
                    roomRef.child("players").child(uid).removeValue().await()
                    if (hostUid == uid) {
                        val nextHost = remaining.values.sortedBy { it.seat }.firstOrNull { it.online }
                            ?: remaining.values.sortedBy { it.seat }.first()
                        roomRef.child("meta").child("hostUid").setValue(nextHost.uid).await()
                    }
                }
            } else {
                // Playing or finished: mark offline and clean up room if nobody else is online
                val othersOnline = players.filterKeys { it != uid }.values.any { it.online }
                if (!othersOnline) {
                    roomRef.removeValue().await()
                } else {
                    roomRef.child("players").child(uid).child("online").setValue(false).await()
                }
            }
        }.onFailure {
            Log.w(TAG, "leaveRoom cleanup warning: ${it.message}")
        }
    }

    /**
     * Decoupled listener for room meta & players ONLY (never triggered by chat messages or game ticks).
     */
    fun observeMetaAndPlayers(roomCode: String): Flow<Pair<LudoRoomMeta, Map<String, LudoPlayer>>?> =
        callbackFlow {
            val roomRef = roomsRef.child(roomCode)
            val metaRef = roomRef.child("meta")
            val playersRef = roomRef.child("players")

            var latestMeta: LudoRoomMeta? = null
            var latestPlayers: Map<String, LudoPlayer> = emptyMap()
            var metaSeen = false

            fun emitCombined() {
                if (!metaSeen) return
                val meta = latestMeta
                if (meta == null) {
                    trySend(null)
                } else {
                    trySend(meta to latestPlayers)
                }
            }

            val metaListener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    metaSeen = true
                    latestMeta = if (!snapshot.exists()) null else parseMetaFromSnapshot(snapshot)
                    emitCombined()
                }

                override fun onCancelled(error: DatabaseError) {
                    close(Exception(friendlyRtdbError(error.toException())))
                }
            }
            val playersListener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    latestPlayers = parsePlayersFromSnapshot(snapshot)
                    emitCombined()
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
    fun observeGameState(roomCode: String): Flow<LudoGameState?> = callbackFlow {
        val gameRef = roomsRef.child(roomCode).child("game")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) {
                    trySend(null)
                } else {
                    trySend(parseGameFromSnapshot(snapshot))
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
        val chatQuery = roomsRef.child(roomCode).child("chat").orderByChild("ts").limitToLast(30)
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
        val cleanText = rawText.trim().take(180)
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
            roomsRef.child(roomCode).child("chat").push().setValue(payload).await()
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    // --- Admin Overrides & Instant Token Tools (RTDB) ---

    fun observeAdminOverrides(roomCode: String): Flow<LudoAdminOverrides> = callbackFlow {
        val db = runCatching { requireDatabase() }.getOrNull()
        if (db == null) {
            trySend(LudoAdminOverrides())
            close()
            return@callbackFlow
        }
        val ref = db.getReference("ludoRooms").child(roomCode).child("adminOverrides")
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
            val node = roomsRef.child(roomCode)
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
            val node = roomsRef.child(roomCode)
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
            val overridesRef = roomsRef.child(roomCode).child("adminOverrides")
            overridesRef.child("nextDice").removeValue().await()
            if (seat != null) {
                overridesRef.child("shieldedSeats").child(seat.toString()).removeValue().await()
            }
        }.onFailure { Log.w(TAG, "clearAdminOverridesForRoom warning: ${it.message}") }
    }

    suspend fun commitForceUnlockToken(roomCode: String, seat: Int): Result<Boolean> {
        return try {
            val roomRef = roomsRef.child(roomCode)
            val txResult = runRtdbTransaction(roomRef) { currentData ->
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
            val roomRef = roomsRef.child(roomCode)
            val txResult = runRtdbTransaction(roomRef) { currentData ->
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
            val roomRef = roomsRef.child(roomCode)
            val txResult = runRtdbTransaction(roomRef) { currentData ->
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

    private fun parseMetaFromSnapshot(snap: DataSnapshot): LudoRoomMeta = LudoRoomMeta(
        roomCode = snap.child("roomCode").getValue(String::class.java).orEmpty(),
        hostUid = snap.child("hostUid").getValue(String::class.java).orEmpty(),
        maxPlayers = (snap.child("maxPlayers").getValue(Long::class.java)?.toInt() ?: 4).coerceIn(2, 4),
        status = LudoRoomStatus.fromWire(snap.child("status").getValue(String::class.java)),
        createdAt = snap.child("createdAt").getValue(Long::class.java) ?: 0L,
        allowCustomDiceForAll = snap.child("allowCustomDiceForAll").getValue(Boolean::class.java) ?: false
    )

    private fun parsePlayersFromSnapshot(snap: DataSnapshot): Map<String, LudoPlayer> {
        val out = LinkedHashMap<String, LudoPlayer>()
        for (child in snap.children) {
            val uid = child.child("uid").getValue(String::class.java) ?: child.key ?: continue
            out[uid] = LudoPlayer(
                uid = uid,
                username = child.child("username").getValue(String::class.java).orEmpty(),
                displayName = child.child("displayName").getValue(String::class.java).orEmpty(),
                photoUrl = child.child("photoUrl").getValue(String::class.java).orEmpty(),
                seat = child.child("seat").getValue(Long::class.java)?.toInt() ?: 0,
                ready = child.child("ready").getValue(Boolean::class.java) ?: true,
                online = child.child("online").getValue(Boolean::class.java) ?: false,
                missedTurns = child.child("missedTurns").getValue(Long::class.java)?.toInt() ?: 0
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

    private fun parseGameFromSnapshot(snap: DataSnapshot): LudoGameState {
        val tokens = parseTokensFromAny(snap.child("tokens").value, emptyList())
        val lastSnap = snap.child("lastAction")
        val lastAction = LudoLastAction(
            seq = lastSnap.child("seq").getValue(Long::class.java) ?: 0L,
            type = LudoActionType.fromWire(lastSnap.child("type").getValue(String::class.java)),
            seat = lastSnap.child("seat").getValue(Long::class.java)?.toInt() ?: 0,
            tokenIdx = lastSnap.child("tokenIdx").getValue(Long::class.java)?.toInt() ?: -1,
            fromStep = lastSnap.child("fromStep").getValue(Long::class.java)?.toInt() ?: -1,
            toStep = lastSnap.child("toStep").getValue(Long::class.java)?.toInt() ?: -1,
            capturedSeat = lastSnap.child("capturedSeat").getValue(Long::class.java)?.toInt() ?: -1,
            capturedTokenIdx = lastSnap.child("capturedTokenIdx").getValue(Long::class.java)?.toInt() ?: -1,
            dice = lastSnap.child("dice").getValue(Long::class.java)?.toInt() ?: 0
        )
        val finishOrder = parseIntListFromAny(snap.child("finishOrder").value)
        return LudoGameState(
            seq = snap.child("seq").getValue(Long::class.java) ?: 0L,
            turnSeat = snap.child("turnSeat").getValue(Long::class.java)?.toInt() ?: 0,
            phase = LudoGamePhase.fromWire(snap.child("phase").getValue(String::class.java)),
            diceValue = snap.child("diceValue").getValue(Long::class.java)?.toInt() ?: 0,
            consecutiveSixes = snap.child("consecutiveSixes").getValue(Long::class.java)?.toInt() ?: 0,
            turnStartedAt = snap.child("turnStartedAt").getValue(Long::class.java) ?: 0L,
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
        val text = snap.child("text").getValue(String::class.java) ?: return null
        return LudoChatMessage(
            id = id,
            senderUid = snap.child("senderUid").getValue(String::class.java).orEmpty(),
            senderName = snap.child("senderName").getValue(String::class.java).orEmpty(),
            seat = snap.child("seat").getValue(Long::class.java)?.toInt() ?: 0,
            text = text,
            isQuickEmoji = snap.child("isQuickEmoji").getValue(Boolean::class.java) ?: false,
            ts = snap.child("ts").getValue(Long::class.java) ?: 0L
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
    ): RtdbTxResult = suspendCancellableCoroutine { cont ->
        ref.runTransaction(object : Transaction.Handler {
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
        })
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
