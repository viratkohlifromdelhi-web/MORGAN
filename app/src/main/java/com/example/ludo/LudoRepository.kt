package com.example.ludo

import com.example.data.NonRetryableRoomConflict
import com.example.data.RoomTxOutcome
import com.example.data.applyPathUpdates
import com.example.data.childPath
import com.example.data.commitIfCurrent
import com.example.data.commitRoomTransactionWithRetry
import com.example.data.commitSeat
import com.example.games.FirstTurnMode
import com.example.games.RoomSeatChangeEvent
import com.example.games.RoomSeatPlanner
import com.example.games.SeatPlanResult

import android.util.Log
import com.example.data.DiagnosticErrorFormatter
import com.example.data.FirebaseProvider
import com.example.data.RoomStateCache
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.MutableData
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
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

    /** Real-time Super Admin Dice Engine toggle & mode synced from `adminOverrides/ludoDiceEngine`. */
    val diceEngineConfig: StateFlow<LudoDiceEngineConfig>
        get() = LudoDiceEngineRouter.config

    init {
        LudoDiceEngineRouter.ensureLiveConfigSync()
    }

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
    private var activePresenceConnectedNodeRef: DatabaseReference? = null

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

    fun goOnline() {
        runCatching { requireDatabase().goOnline() }
    }

    fun observeConnected(): Flow<Boolean> = callbackFlow {
        val db = runCatching { requireDatabase() }.getOrNull()
        if (db == null) {
            trySend(false)
            close()
            return@callbackFlow
        }
        val connectedRef = db.getReference(".info/connected")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend((snapshot.value as? Boolean) == true)
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "RTDB connected listener cancelled: ${error.message}")
            }
        }
        connectedRef.addValueEventListener(listener)
        awaitClose { connectedRef.removeEventListener(listener) }
    }

    private suspend fun commitRoomUpdateWithRetry(
        targetRef: DatabaseReference,
        roomUpdates: Map<String, Any?>
    ) {
        val backoffs = longArrayOf(150L, 350L, 700L)
        val attemptTimeoutMs = (RTDB_OP_TIMEOUT_MS / 2L).coerceAtLeast(8_000L)
        var lastError: Throwable? = null
        for (attempt in 0..backoffs.size) {
            if (attempt > 0) {
                Log.w(TAG, "RTDB write retry #$attempt; waking socket", lastError)
                delay(backoffs[attempt - 1])
            }
            goOnline()
            try {
                withTimeout(attemptTimeoutMs) {
                    targetRef.updateChildren(roomUpdates).await()
                }
                return
            } catch (err: Throwable) {
                if (err is kotlinx.coroutines.CancellationException && err !is TimeoutCancellationException) {
                    throw err
                }
                lastError = err
            }
        }
        throw (lastError ?: IllegalStateException("Realtime Database write failed after retries."))
    }

    fun attachPresence(roomCode: String, uid: String) {
        detachPresence()
        val code = roomCode.trim().uppercase()
        if (code.isBlank() || uid.isBlank()) return
        val db = runCatching { requireDatabase() }.getOrNull() ?: return
        val connectedRef = db.getReference(".info/connected")
        // Track players/{uid}/(online,isOnline,lastSeen) AND connected/{uid} with atomic onDisconnect cleanup.
        val playerNodeRef = roomRef(code).child("players").child(uid)
        val connectedNodeRef = roomRef(code).child("connected").child(uid)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val connected = (snapshot.value as? Boolean) == true
                if (connected) {
                    playerNodeRef.onDisconnect().updateChildren(
                        mapOf(
                            "online" to false,
                            "isOnline" to false,
                            "lastSeen" to ServerValue.TIMESTAMP
                        )
                    )
                    playerNodeRef.updateChildren(
                        mapOf(
                            "online" to true,
                            "isOnline" to true,
                            "lastSeen" to ServerValue.TIMESTAMP
                        )
                    )
                    connectedNodeRef.onDisconnect().removeValue()
                    connectedNodeRef.setValue(true)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Presence listener cancelled: ${error.message}")
            }
        }
        connectedRef.addValueEventListener(listener)
        activePresenceRef = connectedRef
        activeConnectedListener = listener
        activePresencePlayerRef = playerNodeRef
        activePresenceConnectedNodeRef = connectedNodeRef
    }

    fun detachPresence() {
        val ref = activePresenceRef
        val listener = activeConnectedListener
        if (ref != null && listener != null) {
            ref.removeEventListener(listener)
        }
        runCatching { activePresencePlayerRef?.onDisconnect()?.cancel() }
        runCatching { activePresenceConnectedNodeRef?.onDisconnect()?.cancel() }
        activePresenceRef = null
        activeConnectedListener = null
        activePresencePlayerRef = null
        activePresenceConnectedNodeRef = null
    }

    suspend fun createRoom(
        hostUid: String,
        username: String,
        displayName: String,
        photoUrl: String,
        maxPlayers: Int,
        allowCustomDiceForAll: Boolean = false,
        mode: LudoGameMode = LudoGameMode.CLASSIC,
        boardTheme: LudoBoardTheme = LudoBoardTheme.ROYAL_CLASSIC,
        rules: LudoRulesConfig = LudoRulesConfig.CLASSIC.copy(tokensPerPlayer = mode.tokensToWin)
    ): Result<String> {
        val clampedMax = maxPlayers.coerceIn(2, 6)
        val normalizedRules = rules.normalized(clampedMax)
        val effectiveMode = normalizedRules.legacyGameMode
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
                val roomSeed = java.security.SecureRandom().nextLong().let { if (it == 0L) 1L else it }
                val dynamicTurnMs = LudoEngine.computeDynamicTurnMs(seats.size)
                val initialTokens = LudoGameState.initialTokenMap(seats, effectiveMode, rules = normalizedRules)
                val initialGame = LudoGameState(
                    seq = 0L,
                    actionSeq = 0L,
                    matchId = initialMatchId,
                    turnSeat = LudoDiceRng.pickRandomStartingSeat(seats),
                    currentTurnUid = hostUid,
                    phase = LudoGamePhase.ROLL,
                    diceValue = 0,
                    consecutiveSixes = 0,
                    turnStartedAt = 0L,
                    turnExpiresAt = 0L,
                    tokens = initialTokens,
                    lastAction = LudoLastAction(),
                    finishOrder = emptyList(),
                    winners = emptyList(),
                    captures = emptyMap(),
                    sixes = emptyMap(),
                    pity = emptyMap(),
                    roomSeed = roomSeed,
                    roundNumber = 1,
                    hotTileGlobalIdx = -1,
                    hotTileExpiresRound = ArenaBalanceConstants.LUDO_HOT_TILE_INTERVAL_ROUNDS,
                    turnDurationMs = dynamicTurnMs
                )
                val hostInitialSteps = initialTokens[0] ?: List(normalizedRules.tokensPerPlayer) { LudoEngine.BASE_STEP }
                val rulesWire = normalizedRules.toRtdbMap()

                val nowCreatedMs = System.currentTimeMillis()
                val payload = mapOf(
                    "rules" to rulesWire,
                    "meta" to mapOf(
                        "roomCode" to allocated,
                        "hostUid" to hostUid,
                        "maxPlayers" to clampedMax,
                        "status" to LudoRoomStatus.WAITING.wire,
                        "mode" to effectiveMode.wire,
                        "rules" to rulesWire,
                        "boardTheme" to boardTheme.wire,
                        "allowCustomDiceForAll" to allowCustomDiceForAll,
                        "turnOrder" to listOf(hostUid),
                        "hasCustomSeatOrder" to false,
                        "firstTurnMode" to FirstTurnMode.RANDOM.wire,
                        "roomSeed" to roomSeed,
                        "createdAt" to ServerValue.TIMESTAMP,
                        "lastActivityAt" to nowCreatedMs
                    ),
                    "connected" to mapOf(
                        hostUid to true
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
                            "isOnline" to true,
                            "lastSeen" to ServerValue.TIMESTAMP,
                            "status" to "ACTIVE",
                            "removedByHost" to false,
                            "missedTurns" to 0
                        )
                    ),
                    "tokens" to mapOf(
                        hostUid to stepsToIndexMap(hostInitialSteps)
                    ),
                    "game" to gameStateToWireMap(initialGame, useServerTurnTimestamp = true)
                )

                val targetRef = roomRef(allocated)
                targetRef.setValue(payload).await()
                allocated
            }
            attachPresence(roomCode, hostUid)
            RoomStateCache.put("LUDO", roomCode, LudoRoomStatus.WAITING.wire)
            Result.success(roomCode)
        } catch (t: Throwable) {
            Log.e(TAG, "createRoom failed", t)
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    /**
     * Persists updated House Rules under `rooms/{roomId}/rules` and mirrors to `meta/rules` + `meta/mode`.
     */
    suspend fun updateRoomRules(
        roomCode: String,
        maxPlayers: Int,
        rules: LudoRulesConfig
    ): Result<Unit> {
        val code = roomCode.trim().uppercase()
        if (code.isBlank()) return Result.failure(IllegalArgumentException("Missing room code"))
        val normalized = rules.normalized(maxPlayers.coerceIn(2, 6))
        val wire = normalized.toRtdbMap()
        return runCatching {
            val updates = mapOf<String, Any?>(
                "rules" to wire,
                "meta/rules" to wire,
                "meta/mode" to normalized.legacyGameMode.wire,
                "meta/lastActivityAt" to System.currentTimeMillis()
            )
            withTimeout(RTDB_OP_TIMEOUT_MS) {
                roomRef(code).updateChildren(updates).await()
            }
        }.map { }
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
            return Result.failure(IllegalArgumentException("Enter a valid 4-digit room code."))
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
                RoomStateCache.put("LUDO", roomCode, "NOT_FOUND", notFound = true)
                return Result.failure(IllegalStateException("Room $roomCode was not found."))
            }

            val meta = parseMetaFromSnapshot(initialSnap.child("meta"), fallbackCode = roomCode)
            val maxPlayers = meta.maxPlayers.coerceIn(2, 6)
            RoomStateCache.put("LUDO", roomCode, meta.status.wire)

            if (meta.status == LudoRoomStatus.CLOSED) {
                RoomStateCache.markClosed("LUDO", roomCode, meta.closedReason.ifBlank { LudoRoomStatus.CLOSED.wire })
                return Result.failure(IllegalStateException("Room $roomCode has closed."))
            }

            // Fast non-destructive rejoin path for players already seated in this room
            val existingPlayersSnap = parsePlayersFromSnapshot(initialSnap.child("players"))
            val alreadySeated = existingPlayersSnap[uid] ?: existingPlayersSnap.values.firstOrNull { it.uid == uid }
            if (alreadySeated != null) {
                if (alreadySeated.isLeft || alreadySeated.removedByHost) {
                    return Result.failure(IllegalStateException("You were removed by the room host"))
                }
                val playerKey = initialSnap.child("players").children
                    .firstOrNull { it.key == uid || (it.child("uid").value as? String) == uid }
                    ?.key ?: uid
                withTimeout(RTDB_OP_TIMEOUT_MS) {
                    targetRef.updateChildren(
                        mapOf(
                            "players/$playerKey/online" to true,
                            "players/$playerKey/isOnline" to true,
                            "players/$playerKey/lastSeen" to ServerValue.TIMESTAMP,
                            "players/$playerKey/displayName" to displayName.ifBlank { alreadySeated.displayName },
                            "players/$playerKey/photoUrl" to photoUrl.ifBlank { alreadySeated.photoUrl },
                            "connected/$uid" to true,
                            "meta/lastActivityAt" to System.currentTimeMillis()
                        )
                    ).await()
                }
                attachPresence(roomCode, uid)
                return Result.success(roomCode)
            }

            if (meta.status != LudoRoomStatus.WAITING) {
                return Result.failure(IllegalStateException("Match already started in room $roomCode."))
            }

            val activeExistingPlayers = existingPlayersSnap.values.filter { !it.isLeft }
            if (activeExistingPlayers.size >= maxPlayers) {
                return Result.failure(IllegalStateException("Room $roomCode is already full ($maxPlayers/$maxPlayers)."))
            }

            val occupiedSeats = activeExistingPlayers.map { it.seat }.toSet()
            val assignedSeat = LudoEngine.nextAvailableSeat(maxPlayers, occupiedSeats)
                ?: return Result.failure(IllegalStateException("No available seats left in room $roomCode."))

            // Reserve only if the lobby still has the seats we observed.
            withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.commitSeat(initialSnap,
                    mapOf(
                        "players/$uid" to mapOf(
                            "uid" to uid,
                            "username" to username,
                            "displayName" to displayName.ifBlank { username.ifBlank { "Player" } },
                            "photoUrl" to photoUrl,
                            "seat" to assignedSeat,
                            "ready" to true,
                            "online" to true,
                            "isOnline" to true,
                            "lastSeen" to ServerValue.TIMESTAMP,
                            "status" to "ACTIVE",
                            "removedByHost" to false,
                            "missedTurns" to 0
                        ),
                        "connected/$uid" to true,
                        "meta/lastActivityAt" to System.currentTimeMillis()
                    )
                )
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
                RoomStateCache.put("LUDO", code, "NOT_FOUND", notFound = true)
                return Result.failure(IllegalStateException("Room $code was not found."))
            }

            val currentMeta = parseMetaFromSnapshot(snap.child("meta"), fallbackCode = code, rulesSnap = snap.child("rules"))
            if (currentMeta.hostUid != hostUid) {
                return Result.failure(IllegalStateException("Only the room host can start the match."))
            }

            val currentPlayers = parsePlayersFromSnapshot(snap.child("players"))
            val activePlayers = currentPlayers.values.filter { !it.isLeft }
            val onlinePlayers = activePlayers.filter { it.isEffectivelyOnline || it.uid == hostUid }
            if (onlinePlayers.size < 2) {
                return Result.failure(IllegalStateException("At least 2 online players are needed to start."))
            }

            val orderedPlayers = activePlayers.sortedBy { it.seat }
            val activeSeats = orderedPlayers.map { it.seat }.distinct()
            val turnOrder = orderedPlayers.map { it.uid }
            val firstActiveSeat = RoomSeatPlanner.resolveLudoStartingSeat(
                activeSeats = activeSeats,
                firstTurnMode = currentMeta.firstTurnModeEnum,
                randomPicker = { LudoDiceRng.pickRandomStartingSeat(it) }
            )
            val firstTurnUid = orderedPlayers.firstOrNull { it.seat == firstActiveSeat }?.uid.orEmpty()
            val effectiveRules = currentMeta.effectiveRules
            val roomSeed = currentMeta.roomSeed.takeIf { it != 0L }
                ?: java.security.SecureRandom().nextLong().let { if (it == 0L) 1L else it }
            val dynamicTurnMs = LudoEngine.computeDynamicTurnMs(activeSeats.size)
            val initialTokens = LudoGameState.initialTokenMap(activeSeats, currentMeta.mode, rules = effectiveRules)
            val nowMs = System.currentTimeMillis()
            val newMatchId = "${code}_$nowMs"
            val freshGame = LudoGameState(
                seq = 1L,
                actionSeq = 1L,
                matchId = newMatchId,
                turnSeat = firstActiveSeat,
                currentTurnUid = firstTurnUid,
                phase = LudoGamePhase.ROLL,
                diceValue = 0,
                consecutiveSixes = 0,
                turnStartedAt = nowMs,
                turnExpiresAt = nowMs + dynamicTurnMs,
                tokens = initialTokens,
                lastAction = LudoLastAction(seq = 1L, type = LudoActionType.NONE, seat = firstActiveSeat),
                finishOrder = emptyList(),
                winners = emptyList(),
                captures = emptyMap(),
                sixes = emptyMap(),
                pity = emptyMap(),
                roomSeed = roomSeed,
                roundNumber = 1,
                hotTileGlobalIdx = -1,
                hotTileExpiresRound = ArenaBalanceConstants.LUDO_HOT_TILE_INTERVAL_ROUNDS,
                turnDurationMs = dynamicTurnMs
            )

            // Strictly String keys for ONE atomic updateChildren so meta/players/hostUid are NEVER wiped
            val updates = LinkedHashMap<String, Any?>()
            updates["meta/status"] = LudoRoomStatus.PLAYING.wire
            updates["meta/turnOrder"] = turnOrder
            updates["meta/roomSeed"] = roomSeed
            updates["meta/lastActivityAt"] = nowMs
            gameStateToWireMap(freshGame, useServerTurnTimestamp = true).forEach { (k, v) ->
                updates["game/$k"] = v
            }
            updates["game/lastReaction"] = null
            updates["reactions"] = null
            orderedPlayers.forEach { player ->
                val seatSteps = initialTokens[player.seat]
                    ?: List(effectiveRules.tokensPerPlayer) { LudoEngine.BASE_STEP }
                updates["tokens/${player.uid}"] = stepsToIndexMap(seatSteps)
                updates["players/${player.uid}/missedTurns"] = 0
            }
            if (currentPlayers.containsKey(hostUid)) {
                updates["players/$hostUid/online"] = true
            }

            withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.commitSeat(snap, updates)
            }
            RoomStateCache.put("LUDO", code, LudoRoomStatus.PLAYING.wire)

            val updatedMeta = currentMeta.copy(
                status = LudoRoomStatus.PLAYING,
                turnOrder = turnOrder,
                roomSeed = roomSeed
            )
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
                RoomStateCache.put("LUDO", code, "NOT_FOUND", notFound = true)
                return Result.success(null)
            }
            val meta = parseMetaFromSnapshot(snap.child("meta"), fallbackCode = code, rulesSnap = snap.child("rules"))
            RoomStateCache.put("LUDO", code, meta.status.wire)
            val players = parsePlayersFromSnapshot(snap.child("players"))
            val activeSeats = players.values.filter { !it.isLeft }.map { it.seat }.distinct().sorted()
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

    suspend fun requestRematch(
        roomCode: String,
        currentSnapshot: LudoRoomSnapshot? = null,
        serverNowMs: Long = System.currentTimeMillis()
    ): Result<Unit> = transactionMutex.withLock {
        return try {
            val targetRef = roomRef(roomCode)
            val resolved = currentSnapshot?.takeIf { it.players.isNotEmpty() }
                ?: loadRoomSnapshotOnce(targetRef, roomCode)
                ?: return Result.failure(IllegalStateException("Room $roomCode was not found."))

            val players = resolved.players
            val orderedPlayers = players.values.filter { !it.isLeft }.sortedBy { it.seat }
            if (orderedPlayers.size < 2) {
                return Result.failure(IllegalStateException("At least 2 active players are needed for a rematch."))
            }
            val activeSeats = orderedPlayers.map { it.seat }.distinct()
            val turnOrder = orderedPlayers.map { it.uid }
            val firstSeat = RoomSeatPlanner.resolveLudoStartingSeat(
                activeSeats = activeSeats,
                firstTurnMode = resolved.meta.firstTurnModeEnum,
                randomPicker = { LudoDiceRng.pickRandomStartingSeat(it) }
            )
            val firstTurnUid = orderedPlayers.firstOrNull { it.seat == firstSeat }?.uid.orEmpty()
            val gameMode = resolved.meta.mode
            val effectiveRules = resolved.meta.effectiveRules
            val newSeed = java.security.SecureRandom().nextLong().let { if (it == 0L) 1L else it }
            val dynamicTurnMs = LudoEngine.computeDynamicTurnMs(activeSeats.size)
            val prevGame = resolved.game
            val nextSeq = maxOf(prevGame.seq, prevGame.actionSeq) + 1L
            val rematchId = "${roomCode.trim().uppercase()}_$serverNowMs"
            val initialTokens = LudoGameState.initialTokenMap(activeSeats, gameMode, rules = effectiveRules)
            val freshGame = LudoGameState(
                seq = nextSeq,
                actionSeq = nextSeq,
                matchId = rematchId,
                turnSeat = firstSeat,
                currentTurnUid = firstTurnUid,
                phase = LudoGamePhase.ROLL,
                diceValue = 0,
                consecutiveSixes = 0,
                turnStartedAt = serverNowMs,
                turnExpiresAt = serverNowMs + dynamicTurnMs,
                tokens = initialTokens,
                lastAction = LudoLastAction(seq = nextSeq, type = LudoActionType.NONE, seat = firstSeat),
                finishOrder = emptyList(),
                winners = emptyList(),
                captures = emptyMap(),
                sixes = emptyMap(),
                lastConsumedOverrideId = prevGame.lastConsumedOverrideId,
                pity = emptyMap(),
                recentRolls = emptyMap(),
                roomSeed = newSeed,
                roundNumber = 1,
                hotTileGlobalIdx = -1,
                hotTileExpiresRound = ArenaBalanceConstants.LUDO_HOT_TILE_INTERVAL_ROUNDS,
                turnDurationMs = dynamicTurnMs
            )

            // ONE atomic multi-path updateChildren — NEVER writes `adminOverrides`
            val updates = LinkedHashMap<String, Any?>()
            updates["meta/status"] = LudoRoomStatus.PLAYING.wire
            updates["meta/turnOrder"] = turnOrder
            updates["meta/roomSeed"] = newSeed
            gameStateToWireMap(freshGame, useServerTurnTimestamp = true).forEach { (k, v) ->
                updates["game/$k"] = v
            }
            updates["game/lastReaction"] = null
            updates["reactions"] = null
            orderedPlayers.forEach { player ->
                val seatSteps = initialTokens[player.seat]
                    ?: List(LudoEngine.TOKENS_PER_SEAT) { LudoEngine.BASE_STEP }
                updates["tokens/${player.uid}"] = stepsToIndexMap(seatSteps)
                updates["players/${player.uid}/missedTurns"] = 0
            }

            withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.updateChildren(updates).await()
            }
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    data class LudoRollCommitResult(
        val rollId: Long,
        val diceValue: Int,
        val nextState: LudoGameState,
        val wasTripleSixBurn: Boolean
    )

    /**
     * Unified dice roll path executed identically by Admin, Host, and Guest.
     * Operates on latest in-memory [currentSnapshot] when available and commits ONE atomic
     * RTDB transaction, returning the committed `(rollId, diceValue, nextState)` immediately
     * on `onComplete` so the UI never stalls waiting for a second ValueEventListener echo.
     */
    suspend fun rollDice(
        roomCode: String,
        seat: Int,
        dice: Int? = null,
        actorUid: String,
        resetMissedTurns: Boolean,
        ignoreTripleSixPenalty: Boolean = false,
        currentSnapshot: LudoRoomSnapshot? = null,
        serverNowMs: Long = System.currentTimeMillis(),
        cachedAdminOverrides: LudoAdminOverrides? = null
    ): Result<LudoRollCommitResult?> = transactionMutex.withLock {
        return try {
            val targetRef = roomRef(roomCode)
            val resolved = currentSnapshot?.takeIf { it.players.isNotEmpty() }
                ?: loadRoomSnapshotOnce(targetRef, roomCode)
                ?: return Result.failure(IllegalStateException("Game state node missing in room $roomCode."))

            val players = resolved.players
            val activeSeats = resolved.activeSeats
            val leftSeats = resolved.leftSeats
            val isSixPlayer = resolved.isSixPlayerBoard
            val rules = resolved.meta.effectiveRules
            if (activeSeats.isEmpty() || seat in leftSeats) return Result.success(null)
            val game = resolved.game
            if (game.phase != LudoGamePhase.ROLL || game.turnSeat != seat) {
                return Result.success(null)
            }

            val overrideDice = cachedAdminOverrides?.nextDice?.get(seat)?.takeIf { it in 1..6 }
            val overrideId = if (overrideDice != null) {
                "override_${seat}_${overrideDice}_${game.seq}"
            } else {
                null
            }
            val shieldedSeats = cachedAdminOverrides?.shieldedSeats.orEmpty()

            val shouldConsumeOverride = overrideDice != null &&
                overrideId != null &&
                overrideId != game.lastConsumedOverrideId

            val pityKey = resolveSeatUid(seat, players).ifBlank {
                actorUid.ifBlank { "seat_$seat" }
            }
            val activeUids = activeSeats.map { s -> resolveSeatUid(s, players).ifBlank { "seat_$s" } }
            val prevPity = game.pity[pityKey] ?: 0
            val prevRecent = game.recentRolls[pityKey].orEmpty()

            val useAdminRouter = LudoDiceEngineRouter.config.value.enabled
            val forcedBlockedSix = if (rules.tripleSixRule == TripleSixRule.BANNED && game.consecutiveSixes >= 2) 6 else null
            val seatTokens = game.tokensForSeat(seat)
            val goal = LudoEngine.homeStep(isSixPlayer)
            val seatInEndgame = LudoEngine.isInEndgame(game.tokens, seat, isSixPlayer)
            val useDynamicArena = rules.ruleset == ArenaRuleset.DYNAMIC_ARENA
            val boardBlindResult: Pair<Int, LudoRngState>?
            val directorResult: DirectorLudoDiceEngine.DirectorRollResult?
            when {
                shouldConsumeOverride || (dice != null && dice in 1..6) -> {
                    boardBlindResult = null
                    directorResult = null
                }
                useAdminRouter -> {
                    boardBlindResult = null
                    directorResult = LudoDiceEngineRouter.rollDice(
                        game = game,
                        seat = seat,
                        uid = pityKey,
                        activeSeats = activeSeats,
                        activeUids = activeUids,
                        tokensToWin = rules.tokensPerPlayer,
                        shieldedSeats = shieldedSeats,
                        isSixPlayer = isSixPlayer
                    )
                }
                useDynamicArena -> {
                    directorResult = null
                    val currentBag = PlayerDiceBag(
                        remaining = game.rngState.bags[pityKey].orEmpty(),
                        recentRolls = game.rngState.recentRolls[pityKey].orEmpty().takeLast(LudoDiceRng.RECENT_HISTORY_LIMIT)
                    )
                    val activeOrFinished = seatTokens.count { it >= LudoEngine.START_STEP }
                    val unlockedNotFinished = seatTokens.count { it in LudoEngine.START_STEP until goal }
                    val rollsSoFar = game.rngState.playerRollCount[pityKey] ?: 0
                    val nonSixTurns = game.consecutiveNonSixTurns[pityKey] ?: 0
                    val (rolled, nextBag, _) = LudoDiceRng.drawDynamicArenaRoll(
                        bag = currentBag,
                        activeOrFinishedCount = activeOrFinished,
                        unlockedNotFinishedCount = unlockedNotFinished,
                        playerRollsSoFar = rollsSoFar,
                        consecutiveNonSixTurns = nonSixTurns,
                        inEndgame = seatInEndgame,
                        ruleset = rules.ruleset,
                        forcedBlockedFace = forcedBlockedSix
                    )
                    boardBlindResult = rolled to LudoDiceRng.updateRngStateAfterDraw(game.rngState, pityKey, rolled, nextBag)
                }
                else -> {
                    directorResult = null
                    boardBlindResult = LudoDiceRng.rollForRules(
                        rngState = game.rngState,
                        key = pityKey,
                        rules = rules,
                        forcedBlockedFace = forcedBlockedSix
                    )
                }
            }
            val effectiveDice = when {
                shouldConsumeOverride -> overrideDice!!
                dice != null && dice in 1..6 -> dice
                directorResult != null -> directorResult.dice
                else -> boardBlindResult!!.first
            }
            val dynamicTurnMs = LudoEngine.computeDynamicTurnMs(activeSeats.size)
            val outcome = LudoEngine.applyRoll(
                game = game,
                seat = seat,
                dice = effectiveDice,
                activeSeats = activeSeats,
                nowMs = serverNowMs,
                ignoreTripleSixPenalty = ignoreTripleSixPenalty,
                isSixPlayer = isSixPlayer,
                rules = rules,
                excludedSeats = leftSeats,
                turnDurationMs = dynamicTurnMs
            ) ?: return Result.success(null)

            val seatToUid = activeSeats.associateWith { s -> resolveSeatUid(s, players).ifBlank { "seat_$s" } }
            val updatedPity = game.pity + (pityKey to LudoMathEngine.nextPityCount(prevPity, effectiveDice))
            val updatedRecent = game.recentRolls + (pityKey to LudoMathEngine.nextRecentRolls(prevRecent, effectiveDice))
            val baseRngAfterRoll = boardBlindResult?.second ?: directorResult?.nextRngState ?: game.rngState.copy(
                recentRolls = game.rngState.recentRolls + (pityKey to (game.rngState.recentRolls[pityKey].orEmpty() + effectiveDice).takeLast(LudoDiceRng.RECENT_HISTORY_LIMIT)),
                rollsSinceSix = game.rngState.rollsSinceSix + (pityKey to if (effectiveDice == 6) 0 else ((game.rngState.rollsSinceSix[pityKey] ?: prevPity) + 1)),
                totalMatchRolls = game.rngState.totalMatchRolls + 1,
                playerRollCount = game.rngState.playerRollCount + (pityKey to ((game.rngState.playerRollCount[pityKey] ?: 0) + 1)),
                sixCount = if (effectiveDice == 6) {
                    game.rngState.sixCount + (pityKey to ((game.rngState.sixCount[pityKey] ?: 0) + 1))
                } else {
                    game.rngState.sixCount
                }
            )
            val (nextRngState, nextMatchStats) = LudoUniversalFairnessGuard.updateAfterRoll(
                preRollGame = game,
                postRollState = outcome.nextState,
                rngState = baseRngAfterRoll,
                seat = seat,
                uid = pityKey,
                dice = effectiveDice,
                wasTripleSixBurn = outcome.wasTripleSix,
                validTokenIndices = outcome.validTokenIndices,
                seatToUid = seatToUid,
                isSixPlayer = isSixPlayer
            )
            val rollFlavor = when {
                outcome.wasTripleSix -> "TRIPLE_SIX"
                directorResult != null && directorResult.flavorTag.isNotBlank() -> directorResult.flavorTag
                effectiveDice == 6 -> "SIX"
                else -> ""
            }
            val nextRollId = game.lastRoll.rollId + 1L
            val nextLastRoll = LudoLastRoll(
                rollId = nextRollId,
                rollerUid = pityKey,
                value = effectiveDice,
                timestamp = serverNowMs,
                isTripleSixBurn = outcome.wasTripleSix,
                flavorTag = rollFlavor
            )
            val updatedRollHistory = (game.rollHistory + LudoRollLogEntry(
                rollId = nextRollId,
                seat = seat,
                uid = pityKey,
                value = effectiveDice,
                ts = serverNowMs
            )).takeLast(LudoRollLogEntry.MAX_HISTORY_SIZE)
            val nextNonSix = if (effectiveDice == 6) 0 else ((game.consecutiveNonSixTurns[pityKey] ?: 0) + 1)
            val preLeader = LudoEngine.leaderSeatByProgress(game.tokens, activeSeats, isSixPlayer)
            val isTrailing = preLeader != null && preLeader != seat
            var rollDrama = when {
                effectiveDice == 6 && game.consecutiveSixes == 1 -> "DOUBLE 6! 🔥"
                seatTokens.any { it == goal - 1 } -> "NEED EXACT 1!"
                else -> ""
            }
            val nextTurnUid = resolveSeatUid(outcome.nextState.turnSeat, players)
            var nextState = outcome.nextState.copy(
                currentTurnUid = nextTurnUid,
                lastRoll = nextLastRoll,
                rngState = nextRngState,
                matchStats = nextMatchStats,
                lastConsumedOverrideId = if (shouldConsumeOverride && overrideId != null) {
                    overrideId
                } else {
                    outcome.nextState.lastConsumedOverrideId
                },
                pity = updatedPity,
                recentRolls = updatedRecent,
                rollHistory = updatedRollHistory,
                consecutiveNonSixTurns = game.consecutiveNonSixTurns + (pityKey to nextNonSix),
                roomSeed = game.roomSeed.takeIf { it != 0L } ?: resolved.meta.roomSeed
            )
            if (useDynamicArena && rules.momentumCardsEnabled && !seatInEndgame && (effectiveDice in 1..2 || isTrailing)) {
                val gain = momentumGainLudo(rolledLow = effectiveDice in 1..2, isTrailing = isTrailing, inEndgame = false)
                val (afterMom, dealtCard) = LudoEngine.applyMomentumAndCard(
                    game = nextState,
                    uid = pityKey,
                    seat = seat,
                    gain = gain,
                    isSixPlayer = isSixPlayer,
                    rules = rules
                )
                nextState = afterMom
                if (dealtCard != null && isTrailing && rollDrama.isBlank()) {
                    rollDrama = "COMEBACK SURGE ⚡"
                }
            }
            if (rollDrama.isNotBlank()) {
                nextState = nextState.copy(
                    dramaBanner = rollDrama,
                    dramaBannerSeq = game.dramaBannerSeq + 1L
                )
            }

            // Commit strictly on `game/` so chat, reactions, and presence heartbeats NEVER abort or
            // retry a dice roll transaction (eliminating 4-5s roll stalls on live rooms!).
            val shouldResetTurnTimer = outcome.wasTripleSix || game.turnStartedAt <= 0L
            val gameUpdates = gameStateToWireMap(nextState, useServerTurnTimestamp = shouldResetTurnTimer)
            val sideEffectUpdates = LinkedHashMap<String, Any?>()
            sideEffectUpdates["meta/lastActivityAt"] = System.currentTimeMillis()
            if (shouldConsumeOverride) {
                sideEffectUpdates["adminOverrides/nextDice/$seat"] = null
                sideEffectUpdates["adminOverrides/nextDiceIds/$seat"] = null
            }
            if (resetMissedTurns && (players[actorUid]?.missedTurns ?: 0) != 0) {
                sideEffectUpdates["players/$actorUid/missedTurns"] = 0
            }

            val expectedSeq = maxOf(game.seq, game.actionSeq)
            withTimeout(10_500L) {
                targetRef.child("game").commitRoomTransactionWithRetry(
                    retryBackoffsMs = longArrayOf(100L, 220L),
                    singleAttemptTimeoutMs = 4_500L
                ) { liveGame ->
                    val liveSeq = (liveGame.child("seq").value as? Number)?.toLong() ?: 0L
                    val liveActionSeq = (liveGame.child("actionSeq").value as? Number)?.toLong() ?: liveSeq
                    val livePhase = liveGame.child("phase").value as? String
                    val liveTurnSeat = (liveGame.child("turnSeat").value as? Number)?.toInt() ?: -1
                    val liveConsecutiveSixes = (liveGame.child("consecutiveSixes").value as? Number)?.toInt() ?: 0
                    val matches = maxOf(liveSeq, liveActionSeq) == expectedSeq &&
                        livePhase == LudoGamePhase.ROLL.wire &&
                        liveTurnSeat == seat &&
                        liveConsecutiveSixes == game.consecutiveSixes
                    if (!matches) {
                        return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Turn already rolled or advanced.", retryable = false)
                    }
                    liveGame.applyPathUpdates(gameUpdates)
                    RoomTxOutcome.Applied
                }
            }
            // Non-blocking sibling metadata cleanup (never delays revealing the committed dice face).
            runCatching { targetRef.updateChildren(sideEffectUpdates) }
            Result.success(
                LudoRollCommitResult(
                    rollId = nextLastRoll.rollId,
                    diceValue = effectiveDice,
                    nextState = nextState,
                    wasTripleSixBurn = outcome.wasTripleSix
                )
            )
        } catch (_: NonRetryableRoomConflict) {
            Result.success(null)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    /**
     * Unified turn pass path executed identically by Admin, Host, and Guest.
     * Commits ONE atomic multi-path `updateChildren` call.
     */
    suspend fun passTurn(
        roomCode: String,
        expectedSeq: Long,
        currentSnapshot: LudoRoomSnapshot? = null,
        serverNowMs: Long = System.currentTimeMillis()
    ): Result<Boolean> = transactionMutex.withLock {
        return try {
            val targetRef = roomRef(roomCode)
            val resolved = currentSnapshot?.takeIf { it.players.isNotEmpty() }
                ?: loadRoomSnapshotOnce(targetRef, roomCode)
                ?: return Result.success(false)

            val players = resolved.players
            val activeSeats = resolved.activeSeats
            if (activeSeats.isEmpty()) return Result.success(false)
            val game = resolved.game
            if (maxOf(game.seq, game.actionSeq) != expectedSeq) return Result.success(false)

            val rules = resolved.meta.effectiveRules
            val isSixPlayer = resolved.isSixPlayerBoard
            val dynamicTurnMs = LudoEngine.computeDynamicTurnMs(activeSeats.size)
            val skippingSeat = game.turnSeat
            val skippingUid = resolveSeatUid(skippingSeat, players)
            var next = LudoEngine.applySkipNoMoves(
                game = game,
                activeSeats = activeSeats,
                nowMs = serverNowMs,
                isSixPlayer = isSixPlayer,
                rules = rules,
                excludedSeats = resolved.leftSeats,
                turnDurationMs = dynamicTurnMs
            ) ?: return Result.success(false)

            if (rules.ruleset == ArenaRuleset.DYNAMIC_ARENA && rules.momentumCardsEnabled && skippingUid.isNotBlank()) {
                val inEndgame = LudoEngine.isInEndgame(game.tokens, skippingSeat, isSixPlayer)
                val (afterMom, dealt) = LudoEngine.applyMomentumAndCard(
                    game = next,
                    uid = skippingUid,
                    seat = skippingSeat,
                    gain = LudoEngine.computeMomentumForNoMove(inEndgame),
                    isSixPlayer = isSixPlayer,
                    rules = rules
                )
                next = afterMom
                if (dealt != null) {
                    next = next.copy(
                        dramaBanner = "COMEBACK SURGE ⚡",
                        dramaBannerSeq = game.dramaBannerSeq + 1L
                    )
                }
            }
            if (next.turnSeat <= skippingSeat) {
                val nextRound = game.roundNumber + 1
                next = next.copy(roundNumber = nextRound)
                if (rules.ruleset == ArenaRuleset.DYNAMIC_ARENA &&
                    rules.hotTilesEnabled &&
                    nextRound >= ArenaBalanceConstants.LUDO_HOT_TILE_INTERVAL_ROUNDS &&
                    nextRound % ArenaBalanceConstants.LUDO_HOT_TILE_INTERVAL_ROUNDS == 0
                ) {
                    next = next.copy(
                        hotTileGlobalIdx = LudoDiceRng.pickHotTileGlobalIdx(
                            roomSeed = game.roomSeed.takeIf { it != 0L } ?: resolved.meta.roomSeed,
                            roundNumber = nextRound,
                            isSixPlayer = isSixPlayer,
                            safeGlobalIndices = LudoEngine.safeGlobalIndices(isSixPlayer)
                        ),
                        hotTileExpiresRound = nextRound + ArenaBalanceConstants.LUDO_HOT_TILE_INTERVAL_ROUNDS,
                        dramaBanner = "HOT TILE! +1",
                        dramaBannerSeq = next.dramaBannerSeq + 1L
                    )
                } else if (next.hotTileGlobalIdx >= 0 && nextRound >= next.hotTileExpiresRound) {
                    next = next.copy(hotTileGlobalIdx = -1)
                }
            }

            val nextWithUid = next.copy(
                currentTurnUid = resolveSeatUid(next.turnSeat, players)
            )

            val roomUpdates = LinkedHashMap<String, Any?>()
            roomUpdates["meta/lastActivityAt"] = System.currentTimeMillis()
            gameStateToWireMap(nextWithUid, useServerTurnTimestamp = true).forEach { (k, v) ->
                roomUpdates["game/$k"] = v
            }

            withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.commitIfCurrent(roomUpdates, "game/seq" to game.seq, "game/phase" to game.phase.wire, "game/turnStartedAt" to game.turnStartedAt)
            }
            Result.success(true)
        } catch (_: NonRetryableRoomConflict) {
            Result.success(false)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    /**
     * Unified token move path executed identically by Admin, Host, and Guest.
     * Commits game state + UID-keyed `tokens/{uid}/{tokenIndex}` (+ captured victim reset,
     * finish status, and missedTurns reset) in ONE single atomic multi-path `updateChildren` call.
     */
    suspend fun moveToken(
        roomCode: String,
        seat: Int,
        tokenIdx: Int,
        actorUid: String,
        resetMissedTurns: Boolean,
        currentSnapshot: LudoRoomSnapshot? = null,
        serverNowMs: Long = System.currentTimeMillis(),
        cachedAdminOverrides: LudoAdminOverrides? = null
    ): Result<Boolean> = transactionMutex.withLock {
        return try {
            val targetRef = roomRef(roomCode)
            val resolved = currentSnapshot?.takeIf { it.players.isNotEmpty() }
                ?: loadRoomSnapshotOnce(targetRef, roomCode)
                ?: return Result.failure(IllegalStateException("Game state node missing in room $roomCode."))

            val players = resolved.players
            val activeSeats = resolved.activeSeats
            val leftSeats = resolved.leftSeats
            val isSixPlayer = resolved.isSixPlayerBoard
            if (activeSeats.isEmpty() || seat in leftSeats) return Result.success(false)
            val game = resolved.game
            if (game.phase != LudoGamePhase.MOVE || game.turnSeat != seat) {
                Log.w(TAG, "moveToken blocked: room=$roomCode seat=$seat phase=${game.phase} turnSeat=${game.turnSeat}")
                return Result.success(false)
            }
            val movingUidCandidate = actorUid.ifBlank { resolveSeatUid(seat, players) }
            if (game.currentTurnUid.isNotBlank() && movingUidCandidate.isNotBlank() && game.currentTurnUid != movingUidCandidate) {
                Log.w(TAG, "moveToken blocked: room=$roomCode currentTurnUid=${game.currentTurnUid} actorUid=$movingUidCandidate")
                return Result.success(false)
            }
            val shieldedSeats = cachedAdminOverrides?.shieldedSeats.orEmpty()
            val rules = resolved.meta.effectiveRules
            val controlSeat = LudoEngine.effectiveControllableSeat(game.tokens, seat, game.finishOrder, rules, isSixPlayer)
            val currentPos = game.tokensForSeat(controlSeat).getOrElse(tokenIdx) { LudoEngine.BASE_STEP }
            if (currentPos == LudoEngine.BASE_STEP && !LudoEngine.isExitRoll(game.diceValue, rules.exitOnOneOrSix)) {
                Log.w(TAG, "moveToken blocked: room=$roomCode seat=$seat tokenIdx=$tokenIdx is in BASE (-1) with dice=${game.diceValue}")
                return Result.success(false)
            }

            val dynamicTurnMs = LudoEngine.computeDynamicTurnMs(activeSeats.size)
            val outcome = LudoEngine.applyMove(
                game = game,
                seat = seat,
                tokenIdx = tokenIdx,
                activeSeats = activeSeats,
                nowMs = serverNowMs,
                shieldedSeats = shieldedSeats,
                tokensToWin = rules.tokensPerPlayer,
                isSixPlayer = isSixPlayer,
                excludedSeats = leftSeats,
                rules = rules,
                turnDurationMs = dynamicTurnMs
            )
            if (outcome == null) {
                Log.w(
                    TAG,
                    "moveToken skipped: room=$roomCode seat=$seat tokenIdx=$tokenIdx phase=${game.phase} turnSeat=${game.turnSeat} dice=${game.diceValue}"
                )
                return Result.success(false)
            }

            val moveAction = outcome.nextState.lastAction
            val movingUid = actorUid.ifBlank { resolveSeatUid(seat, players) }
            val fromGlobal = LudoEngine.toGlobalOuterIndex(seat, moveAction.fromStep, isSixPlayer)
            val landedGlobal = LudoEngine.toGlobalOuterIndex(seat, moveAction.toStep, isSixPlayer)
            val safeIndices = LudoEngine.safeGlobalIndices(isSixPlayer)
            val landedSafeStar = landedGlobal != null && landedGlobal in safeIndices
            val movedOffSafeStar = fromGlobal != null && fromGlobal in safeIndices && !landedSafeStar
            val victimUid = if (moveAction.capturedSeat in 0..5) {
                resolveSeatUid(moveAction.capturedSeat, players).ifBlank { "seat_${moveAction.capturedSeat}" }
            } else {
                null
            }
            val victimOldStep = if (moveAction.capturedSeat in 0..5 && moveAction.capturedTokenIdx in 0..3) {
                game.tokensForSeat(moveAction.capturedSeat).getOrElse(moveAction.capturedTokenIdx) { -1 }
            } else {
                -1
            }
            val unlockedTokenIdx = if (moveAction.fromStep == LudoEngine.BASE_STEP && moveAction.toStep == LudoEngine.START_STEP) {
                tokenIdx
            } else {
                null
            }
            val updatedRngState = LudoDiceEngineRouter.onMoveResolved(
                rngState = game.rngState,
                uid = movingUid.ifBlank { "seat_$seat" },
                captured = outcome.captured,
                landedSafeStar = landedSafeStar,
                reachedHome = outcome.reachedHome,
                unlockedTokenIdx = unlockedTokenIdx,
                victimUid = victimUid,
                victimOldStep = victimOldStep,
                movedOffSafeStar = movedOffSafeStar
            )

            val seatToUid = activeSeats.associateWith { s -> resolveSeatUid(s, players).ifBlank { "seat_$s" } }
            val updatedMatchStats = LudoUniversalFairnessGuard.updateAfterMove(
                prevStats = game.matchStats,
                postMoveState = outcome.nextState,
                moverUid = movingUid.ifBlank { "seat_$seat" },
                victimUid = victimUid,
                captured = outcome.captured,
                landedSafeStar = landedSafeStar,
                totalMatchRolls = updatedRngState.totalMatchRolls,
                seatToUid = seatToUid,
                isSixPlayer = isSixPlayer
            )

            val twistedState = LudoEngine.enrichMoveOutcomeWithArenaTwists(
                preGame = game.copy(roomSeed = game.roomSeed.takeIf { it != 0L } ?: resolved.meta.roomSeed),
                outcome = outcome.copy(
                    nextState = outcome.nextState.copy(matchStats = updatedMatchStats)
                ),
                moverSeat = seat,
                moverUid = movingUid.ifBlank { "seat_$seat" },
                victimUid = victimUid,
                activeSeats = activeSeats,
                isSixPlayer = isSixPlayer,
                rules = rules
            )

            val nextWithWinners = twistedState.copy(
                currentTurnUid = resolveSeatUid(twistedState.turnSeat, players),
                winners = resolveWinnerUids(twistedState.finishOrder, players),
                lastRoll = game.lastRoll,
                rngState = updatedRngState
            )

            // ONE single atomic multi-path updateChildren call: game + UID-keyed tokens + finish + missedTurns
            val roomUpdates = LinkedHashMap<String, Any?>()
            roomUpdates["meta/lastActivityAt"] = System.currentTimeMillis()
            gameStateToWireMap(nextWithWinners, useServerTurnTimestamp = true).forEach { (k, v) ->
                roomUpdates["game/$k"] = v
            }
            val movedOwnerUid = resolveSeatUid(moveAction.seat, players).ifBlank { movingUid }
            if (movedOwnerUid.isNotBlank()) {
                roomUpdates["tokens/$movedOwnerUid/$tokenIdx"] = moveAction.toStep
            }
            if (moveAction.capturedSeat in 0..5 && moveAction.capturedTokenIdx in 0..3) {
                val capturedUid = resolveSeatUid(moveAction.capturedSeat, players)
                if (capturedUid.isNotBlank()) {
                    roomUpdates["tokens/$capturedUid/${moveAction.capturedTokenIdx}"] = LudoEngine.BASE_STEP
                }
            }
            if (outcome.matchFinished) {
                roomUpdates["meta/status"] = LudoRoomStatus.FINISHED.wire
                RoomStateCache.markClosed("LUDO", roomCode, LudoRoomStatus.FINISHED.wire)
            }
            if (resetMissedTurns && (players[actorUid]?.missedTurns ?: 0) != 0) {
                roomUpdates["players/$actorUid/missedTurns"] = 0
            }

            val expectedSeq = maxOf(game.seq, game.actionSeq)
            val expectedRollId = game.lastRoll.rollId
            val expectedDice = game.diceValue
            withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.commitRoomTransactionWithRetry { data ->
                    val liveMetaStatus = data.child("meta").child("status").value as? String
                    if (liveMetaStatus != null && liveMetaStatus != LudoRoomStatus.PLAYING.wire) {
                        return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Match is no longer active.", retryable = false)
                    }
                    val liveGame = data.child("game")
                    val liveSeq = (liveGame.child("seq").value as? Number)?.toLong() ?: 0L
                    val liveActionSeq = (liveGame.child("actionSeq").value as? Number)?.toLong() ?: liveSeq
                    val livePhase = liveGame.child("phase").value as? String
                    val liveTurnSeat = (liveGame.child("turnSeat").value as? Number)?.toInt() ?: -1
                    val liveDice = (liveGame.child("diceValue").value as? Number)?.toInt() ?: 0
                    val liveRollId = (liveGame.child("lastRoll").child("rollId").value as? Number)?.toLong() ?: 0L
                    val rollIdMatches = expectedRollId <= 0L || liveRollId == expectedRollId
                    val matches = maxOf(liveSeq, liveActionSeq) == expectedSeq &&
                        livePhase == LudoGamePhase.MOVE.wire &&
                        liveTurnSeat == seat &&
                        liveDice == expectedDice &&
                        rollIdMatches
                    if (!matches) {
                        return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Turn already moved or advanced.", retryable = false)
                    }
                    data.applyPathUpdates(roomUpdates)
                    RoomTxOutcome.Applied
                }
            }

            val attackerPlayer = players[movingUid] ?: players.values.firstOrNull { it.seat == seat }
            val attackerUsername = attackerPlayer?.username?.ifBlank { attackerPlayer.displayName }.orEmpty()
            if (outcome.captured && moveAction.capturedSeat in 0..5) {
                val victimPlayer = players.values.firstOrNull { it.seat == moveAction.capturedSeat }
                val victimUsername = victimPlayer?.username?.ifBlank { victimPlayer.displayName }
                    ?: LudoSeat.fromIndex(moveAction.capturedSeat).label
                com.example.data.AppAuditLogger.log(
                    category = com.example.data.AppAuditLogger.CAT_LUDO,
                    action = com.example.data.ActivityLogEvent.LUDO_CAPTURE,
                    actorUid = movingUid,
                    actorUsername = attackerUsername,
                    summary = "@${attackerUsername.ifBlank { "player" }} captured @$victimUsername on tile ${landedGlobal ?: moveAction.toStep} ($roomCode)",
                    details = mapOf(
                        "roomCode" to roomCode,
                        "attacker" to attackerUsername,
                        "victim" to victimUsername,
                        "tileIndex" to (landedGlobal ?: moveAction.toStep),
                        "tokenIdx" to tokenIdx
                    ),
                    targetUid = victimPlayer?.uid.orEmpty(),
                    roomCode = roomCode
                )
            }
            if (outcome.reachedHome) {
                val homeStep = LudoEngine.homeStep(isSixPlayer)
                val homeCount = nextWithWinners.tokensForSeat(seat).count { it == homeStep }
                com.example.data.AppAuditLogger.log(
                    category = com.example.data.AppAuditLogger.CAT_LUDO,
                    action = com.example.data.ActivityLogEvent.LUDO_HOME_ENTRY,
                    actorUid = movingUid,
                    actorUsername = attackerUsername,
                    summary = "@${attackerUsername.ifBlank { "player" }} reached Home ($homeCount/${rules.tokensPerPlayer}) in $roomCode",
                    details = mapOf(
                        "roomCode" to roomCode,
                        "player" to attackerUsername,
                        "tokensHome" to homeCount,
                        "tokensToWin" to rules.tokensPerPlayer,
                        "tokenIdx" to tokenIdx
                    ),
                    roomCode = roomCode
                )
            }
            Result.success(true)
        } catch (_: NonRetryableRoomConflict) {
            Result.success(false)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    /**
     * Deterministic autopilot update triggered ONLY when server time exceeds `turnExpiresAt + 5s`
     * or the active player is offline >=5s. Commits ONE single atomic multi-path `updateChildren` call.
     */
    suspend fun commitTimeoutAutoPlay(
        roomCode: String,
        expectedSeq: Long,
        activeSeat: Int,
        currentSnapshot: LudoRoomSnapshot? = null,
        serverNowMs: Long = System.currentTimeMillis(),
        cachedAdminOverrides: LudoAdminOverrides? = null
    ): Result<Boolean> = transactionMutex.withLock {
        return try {
            val targetRef = roomRef(roomCode)
            val resolved = currentSnapshot?.takeIf { it.players.isNotEmpty() }
                ?: loadRoomSnapshotOnce(targetRef, roomCode)
                ?: return Result.success(false)

            val players = resolved.players
            val activeSeats = resolved.activeSeats
            val leftSeats = resolved.leftSeats
            val isSixPlayer = resolved.isSixPlayerBoard
            if (activeSeats.isEmpty() || activeSeat in leftSeats) return Result.success(false)
            val game = resolved.game
            if (maxOf(game.seq, game.actionSeq) != expectedSeq ||
                game.turnSeat != activeSeat ||
                game.phase == LudoGamePhase.FINISHED
            ) {
                return Result.success(false)
            }

            val shieldedSeats = cachedAdminOverrides?.shieldedSeats.orEmpty()
            val overrideDice = cachedAdminOverrides?.nextDice?.get(activeSeat)?.takeIf { it in 1..6 }
            val overrideId = if (overrideDice != null) {
                "override_${activeSeat}_${overrideDice}_${game.seq}"
            } else {
                null
            }

            val rules = resolved.meta.effectiveRules
            val activePlayer = players.values.firstOrNull { it.seat == activeSeat }
            if (activePlayer?.isLeft == true) return Result.success(false)
            val pityKey = activePlayer?.uid?.takeIf { it.isNotBlank() } ?: "seat_$activeSeat"
            val safeIndices = LudoEngine.safeGlobalIndices(isSixPlayer)

            var workingState = game
            var consumedTimeoutOverride = false
            var matchFinished = false
            var movedTokenIdx: Int? = null
            var movedToStep: Int? = null
            var capturedSeat: Int = -1
            var capturedTokenIdx: Int = -1

            if (workingState.phase == LudoGamePhase.ROLL) {
                val useOverride = overrideDice != null && overrideId != null && overrideId != workingState.lastConsumedOverrideId
                consumedTimeoutOverride = useOverride
                val prevPity = workingState.pity[pityKey] ?: 0
                val prevRecent = workingState.recentRolls[pityKey].orEmpty()
                val activeUids = activeSeats.map { s -> resolveSeatUid(s, players).ifBlank { "seat_$s" } }
                val useAdminRouter = LudoDiceEngineRouter.config.value.enabled
                val forcedBlockedSix = if (rules.tripleSixRule == TripleSixRule.BANNED && workingState.consecutiveSixes >= 2) 6 else null
                val seatTokens = workingState.tokensForSeat(activeSeat)
                val goal = LudoEngine.homeStep(isSixPlayer)
                val seatInEndgame = LudoEngine.isInEndgame(workingState.tokens, activeSeat, isSixPlayer)
                val dynamicTurnMs = LudoEngine.computeDynamicTurnMs(activeSeats.size)
                val boardBlindResult: Pair<Int, LudoRngState>?
                val directorResult: DirectorLudoDiceEngine.DirectorRollResult?
                when {
                    useOverride -> {
                        boardBlindResult = null
                        directorResult = null
                    }
                    useAdminRouter -> {
                        boardBlindResult = null
                        directorResult = LudoDiceEngineRouter.rollDice(
                            game = workingState,
                            seat = activeSeat,
                            uid = pityKey,
                            activeSeats = activeSeats,
                            activeUids = activeUids,
                            tokensToWin = rules.tokensPerPlayer,
                            shieldedSeats = shieldedSeats,
                            isSixPlayer = isSixPlayer
                        )
                    }
                    rules.ruleset == ArenaRuleset.DYNAMIC_ARENA -> {
                        directorResult = null
                        val currentBag = PlayerDiceBag(
                            remaining = workingState.rngState.bags[pityKey].orEmpty(),
                            recentRolls = workingState.rngState.recentRolls[pityKey].orEmpty().takeLast(LudoDiceRng.RECENT_HISTORY_LIMIT)
                        )
                        val (rolled, nextBag, _) = LudoDiceRng.drawDynamicArenaRoll(
                            bag = currentBag,
                            activeOrFinishedCount = seatTokens.count { it >= LudoEngine.START_STEP },
                            unlockedNotFinishedCount = seatTokens.count { it in LudoEngine.START_STEP until goal },
                            playerRollsSoFar = workingState.rngState.playerRollCount[pityKey] ?: 0,
                            consecutiveNonSixTurns = workingState.consecutiveNonSixTurns[pityKey] ?: 0,
                            inEndgame = seatInEndgame,
                            ruleset = rules.ruleset,
                            forcedBlockedFace = forcedBlockedSix
                        )
                        boardBlindResult = rolled to LudoDiceRng.updateRngStateAfterDraw(workingState.rngState, pityKey, rolled, nextBag)
                    }
                    else -> {
                        directorResult = null
                        boardBlindResult = LudoDiceRng.rollForRules(
                            rngState = workingState.rngState,
                            key = pityKey,
                            rules = rules,
                            forcedBlockedFace = forcedBlockedSix
                        )
                    }
                }
                val rolledDice = when {
                    useOverride -> overrideDice!!
                    directorResult != null -> directorResult.dice
                    else -> boardBlindResult!!.first
                }
                val rollOutcome = LudoEngine.applyRoll(
                    game = workingState,
                    seat = activeSeat,
                    dice = rolledDice,
                    activeSeats = activeSeats,
                    nowMs = serverNowMs,
                    isSixPlayer = isSixPlayer,
                    rules = rules,
                    excludedSeats = leftSeats,
                    turnDurationMs = dynamicTurnMs
                ) ?: return Result.success(false)

                val seatToUid = activeSeats.associateWith { s -> resolveSeatUid(s, players).ifBlank { "seat_$s" } }
                val updatedPity = workingState.pity + (pityKey to LudoMathEngine.nextPityCount(prevPity, rolledDice))
                val updatedRecent = workingState.recentRolls + (pityKey to LudoMathEngine.nextRecentRolls(prevRecent, rolledDice))
                val baseRngAfterRoll = boardBlindResult?.second ?: directorResult?.nextRngState ?: workingState.rngState.copy(
                    recentRolls = workingState.rngState.recentRolls + (pityKey to (workingState.rngState.recentRolls[pityKey].orEmpty() + rolledDice).takeLast(LudoDiceRng.RECENT_HISTORY_LIMIT)),
                    rollsSinceSix = workingState.rngState.rollsSinceSix + (pityKey to if (rolledDice == 6) 0 else ((workingState.rngState.rollsSinceSix[pityKey] ?: prevPity) + 1)),
                    totalMatchRolls = workingState.rngState.totalMatchRolls + 1,
                    playerRollCount = workingState.rngState.playerRollCount + (pityKey to ((workingState.rngState.playerRollCount[pityKey] ?: 0) + 1)),
                    sixCount = if (rolledDice == 6) {
                        workingState.rngState.sixCount + (pityKey to ((workingState.rngState.sixCount[pityKey] ?: 0) + 1))
                    } else {
                        workingState.rngState.sixCount
                    }
                )
                val (nextRngAfterRoll, nextStatsAfterRoll) = LudoUniversalFairnessGuard.updateAfterRoll(
                    preRollGame = workingState,
                    postRollState = rollOutcome.nextState,
                    rngState = baseRngAfterRoll,
                    seat = activeSeat,
                    uid = pityKey,
                    dice = rolledDice,
                    wasTripleSixBurn = rollOutcome.wasTripleSix,
                    validTokenIndices = rollOutcome.validTokenIndices,
                    seatToUid = seatToUid,
                    isSixPlayer = isSixPlayer
                )
                val nextRollId = workingState.lastRoll.rollId + 1L
                val nextLastRoll = LudoLastRoll(
                    rollId = nextRollId,
                    rollerUid = pityKey,
                    value = rolledDice,
                    timestamp = serverNowMs,
                    isTripleSixBurn = rollOutcome.wasTripleSix,
                    flavorTag = if (rollOutcome.wasTripleSix) "TRIPLE_SIX" else (directorResult?.flavorTag.orEmpty().ifBlank { if (rolledDice == 6) "SIX" else "" })
                )
                val nextRollHistory = (workingState.rollHistory + LudoRollLogEntry(
                    rollId = nextRollId,
                    seat = activeSeat,
                    uid = pityKey,
                    value = rolledDice,
                    ts = serverNowMs
                )).takeLast(LudoRollLogEntry.MAX_HISTORY_SIZE)
                workingState = rollOutcome.nextState.copy(
                    lastRoll = nextLastRoll,
                    rngState = nextRngAfterRoll,
                    matchStats = nextStatsAfterRoll,
                    lastConsumedOverrideId = if (useOverride && overrideId != null) {
                        overrideId
                    } else {
                        rollOutcome.nextState.lastConsumedOverrideId
                    },
                    pity = updatedPity,
                    recentRolls = updatedRecent,
                    rollHistory = nextRollHistory
                )
                if (!rollOutcome.wasTripleSix) {
                    val bestToken = rollOutcome.validTokenIndices.firstOrNull()?.takeIf {
                        rules != LudoRulesConfig.CLASSIC
                    } ?: LudoMathEngine.chooseBestMove(
                        game = workingState,
                        seat = activeSeat,
                        dice = rolledDice,
                        shieldedSeats = shieldedSeats,
                        isSixPlayer = isSixPlayer,
                        excludedSeats = leftSeats
                    )?.takeIf { it in rollOutcome.validTokenIndices } ?: rollOutcome.validTokenIndices.firstOrNull()
                    if (bestToken != null) {
                        val moveOutcome = LudoEngine.applyMove(
                            game = workingState,
                            seat = activeSeat,
                            tokenIdx = bestToken,
                            activeSeats = activeSeats,
                            nowMs = serverNowMs,
                            shieldedSeats = shieldedSeats,
                            tokensToWin = rules.tokensPerPlayer,
                            isSixPlayer = isSixPlayer,
                            excludedSeats = leftSeats,
                            rules = rules,
                            turnDurationMs = dynamicTurnMs
                        )
                        if (moveOutcome != null) {
                            val act = moveOutcome.nextState.lastAction
                            val fromGlobal = LudoEngine.toGlobalOuterIndex(activeSeat, act.fromStep, isSixPlayer)
                            val landedGlobal = LudoEngine.toGlobalOuterIndex(activeSeat, act.toStep, isSixPlayer)
                            val landedSafe = landedGlobal != null && landedGlobal in safeIndices
                            val victimUid = if (act.capturedSeat in 0..5) {
                                resolveSeatUid(act.capturedSeat, players).ifBlank { "seat_${act.capturedSeat}" }
                            } else null
                            val victimOldStep = if (act.capturedSeat in 0..5 && act.capturedTokenIdx in 0..3) {
                                workingState.tokensForSeat(act.capturedSeat).getOrElse(act.capturedTokenIdx) { -1 }
                            } else -1
                            val updatedRngAfterMove = LudoDiceEngineRouter.onMoveResolved(
                                rngState = workingState.rngState,
                                uid = pityKey,
                                captured = moveOutcome.captured,
                                landedSafeStar = landedSafe,
                                reachedHome = moveOutcome.reachedHome,
                                unlockedTokenIdx = if (act.fromStep == LudoEngine.BASE_STEP && act.toStep == LudoEngine.START_STEP) bestToken else null,
                                victimUid = victimUid,
                                victimOldStep = victimOldStep,
                                movedOffSafeStar = fromGlobal != null && fromGlobal in safeIndices && !landedSafe
                            )
                            val updatedStatsAfterMove = LudoUniversalFairnessGuard.updateAfterMove(
                                prevStats = workingState.matchStats,
                                postMoveState = moveOutcome.nextState,
                                moverUid = pityKey,
                                victimUid = victimUid,
                                captured = moveOutcome.captured,
                                landedSafeStar = landedSafe,
                                totalMatchRolls = updatedRngAfterMove.totalMatchRolls,
                                seatToUid = seatToUid,
                                isSixPlayer = isSixPlayer
                            )
                            val twisted = LudoEngine.enrichMoveOutcomeWithArenaTwists(
                                preGame = workingState.copy(roomSeed = workingState.roomSeed.takeIf { it != 0L } ?: resolved.meta.roomSeed),
                                outcome = moveOutcome.copy(nextState = moveOutcome.nextState.copy(matchStats = updatedStatsAfterMove)),
                                moverSeat = activeSeat,
                                moverUid = pityKey,
                                victimUid = victimUid,
                                activeSeats = activeSeats,
                                isSixPlayer = isSixPlayer,
                                rules = rules
                            )
                            workingState = twisted.copy(
                                lastRoll = workingState.lastRoll,
                                rngState = updatedRngAfterMove,
                                rollHistory = workingState.rollHistory
                            )
                            matchFinished = moveOutcome.matchFinished
                            movedTokenIdx = bestToken
                            movedToStep = act.toStep
                            capturedSeat = act.capturedSeat
                            capturedTokenIdx = act.capturedTokenIdx
                        }
                    } else {
                        workingState = LudoEngine.applySkipNoMoves(
                            game = workingState,
                            activeSeats = activeSeats,
                            nowMs = serverNowMs,
                            isSixPlayer = isSixPlayer,
                            rules = rules,
                            excludedSeats = leftSeats,
                            turnDurationMs = dynamicTurnMs
                        )?.copy(
                            lastRoll = workingState.lastRoll,
                            rngState = workingState.rngState,
                            rollHistory = workingState.rollHistory
                        ) ?: workingState
                    }
                }
            } else if (workingState.phase == LudoGamePhase.MOVE) {
                val dynamicTurnMs = LudoEngine.computeDynamicTurnMs(activeSeats.size)
                val validIndices = LudoEngine.getValidTokenIndices(
                    game = workingState,
                    seat = activeSeat,
                    dice = workingState.diceValue,
                    isSixPlayer = isSixPlayer,
                    rules = rules,
                    excludedSeats = leftSeats
                )
                val bestToken = LudoMathEngine.chooseBestMove(
                    game = workingState,
                    seat = activeSeat,
                    dice = workingState.diceValue,
                    shieldedSeats = shieldedSeats,
                    isSixPlayer = isSixPlayer,
                    excludedSeats = leftSeats
                )?.takeIf { it in validIndices } ?: validIndices.firstOrNull()
                if (bestToken != null) {
                    val moveOutcome = LudoEngine.applyMove(
                        game = workingState,
                        seat = activeSeat,
                        tokenIdx = bestToken,
                        activeSeats = activeSeats,
                        nowMs = serverNowMs,
                        shieldedSeats = shieldedSeats,
                        tokensToWin = rules.tokensPerPlayer,
                        isSixPlayer = isSixPlayer,
                        excludedSeats = leftSeats,
                        rules = rules,
                        turnDurationMs = dynamicTurnMs
                    )
                    if (moveOutcome != null) {
                        val act = moveOutcome.nextState.lastAction
                        val fromGlobal = LudoEngine.toGlobalOuterIndex(activeSeat, act.fromStep, isSixPlayer)
                        val landedGlobal = LudoEngine.toGlobalOuterIndex(activeSeat, act.toStep, isSixPlayer)
                        val landedSafe = landedGlobal != null && landedGlobal in safeIndices
                        val victimUid = if (act.capturedSeat in 0..5) {
                            resolveSeatUid(act.capturedSeat, players).ifBlank { "seat_${act.capturedSeat}" }
                        } else null
                        val victimOldStep = if (act.capturedSeat in 0..5 && act.capturedTokenIdx in 0..3) {
                            workingState.tokensForSeat(act.capturedSeat).getOrElse(act.capturedTokenIdx) { -1 }
                        } else -1
                        val updatedRngAfterMove = LudoDiceEngineRouter.onMoveResolved(
                            rngState = workingState.rngState,
                            uid = pityKey,
                            captured = moveOutcome.captured,
                            landedSafeStar = landedSafe,
                            reachedHome = moveOutcome.reachedHome,
                            unlockedTokenIdx = if (act.fromStep == LudoEngine.BASE_STEP && act.toStep == LudoEngine.START_STEP) bestToken else null,
                            victimUid = victimUid,
                            victimOldStep = victimOldStep,
                            movedOffSafeStar = fromGlobal != null && fromGlobal in safeIndices && !landedSafe
                        )
                        val seatToUid = activeSeats.associateWith { s -> resolveSeatUid(s, players).ifBlank { "seat_$s" } }
                        val updatedStatsAfterMove = LudoUniversalFairnessGuard.updateAfterMove(
                            prevStats = workingState.matchStats,
                            postMoveState = moveOutcome.nextState,
                            moverUid = pityKey,
                            victimUid = victimUid,
                            captured = moveOutcome.captured,
                            landedSafeStar = landedSafe,
                            totalMatchRolls = updatedRngAfterMove.totalMatchRolls,
                            seatToUid = seatToUid,
                            isSixPlayer = isSixPlayer
                        )
                        val twisted = LudoEngine.enrichMoveOutcomeWithArenaTwists(
                            preGame = workingState.copy(roomSeed = workingState.roomSeed.takeIf { it != 0L } ?: resolved.meta.roomSeed),
                            outcome = moveOutcome.copy(nextState = moveOutcome.nextState.copy(matchStats = updatedStatsAfterMove)),
                            moverSeat = activeSeat,
                            moverUid = pityKey,
                            victimUid = victimUid,
                            activeSeats = activeSeats,
                            isSixPlayer = isSixPlayer,
                            rules = rules
                        )
                        workingState = twisted.copy(
                            lastRoll = workingState.lastRoll,
                            rngState = updatedRngAfterMove
                        )
                        matchFinished = moveOutcome.matchFinished
                        movedTokenIdx = bestToken
                        movedToStep = act.toStep
                        capturedSeat = act.capturedSeat
                        capturedTokenIdx = act.capturedTokenIdx
                    }
                } else {
                    workingState = LudoEngine.applySkipNoMoves(
                        workingState,
                        activeSeats,
                        serverNowMs,
                        isSixPlayer = isSixPlayer,
                        rules = rules,
                        excludedSeats = leftSeats,
                        turnDurationMs = dynamicTurnMs
                    )?.copy(lastRoll = workingState.lastRoll, rngState = workingState.rngState)
                        ?: workingState
                }
            }

            workingState = workingState.copy(
                currentTurnUid = resolveSeatUid(workingState.turnSeat, players),
                winners = resolveWinnerUids(workingState.finishOrder, players)
            )

            // ONE atomic multi-path updateChildren call
            val roomUpdates = LinkedHashMap<String, Any?>()
            gameStateToWireMap(workingState, useServerTurnTimestamp = true).forEach { (k, v) ->
                roomUpdates["game/$k"] = v
            }
            if (consumedTimeoutOverride) {
                roomUpdates["adminOverrides/nextDice/$activeSeat"] = null
                roomUpdates["adminOverrides/nextDiceIds/$activeSeat"] = null
            }
            if (activePlayer != null && movedTokenIdx != null && movedToStep != null) {
                roomUpdates["tokens/${activePlayer.uid}/$movedTokenIdx"] = movedToStep
            }
            if (capturedSeat in 0..5 && capturedTokenIdx in 0..3) {
                val victimUid = resolveSeatUid(capturedSeat, players)
                if (victimUid.isNotBlank()) {
                    roomUpdates["tokens/$victimUid/$capturedTokenIdx"] = LudoEngine.BASE_STEP
                }
            }
            if (matchFinished) {
                roomUpdates["meta/status"] = LudoRoomStatus.FINISHED.wire
                RoomStateCache.markClosed("LUDO", roomCode, LudoRoomStatus.FINISHED.wire)
            }
            if (activePlayer != null) {
                val nextMissed = (activePlayer.missedTurns + 1).coerceAtMost(99)
                roomUpdates["players/${activePlayer.uid}/missedTurns"] = nextMissed
            }

            withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.commitIfCurrent(roomUpdates, "game/seq" to game.seq, "game/phase" to game.phase.wire, "game/turnStartedAt" to game.turnStartedAt)
            }
            Result.success(true)
        } catch (_: NonRetryableRoomConflict) {
            Result.success(false)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    /**
     * Self-healing repair when `phase == MOVE` ever has an invalid `diceValue !in 1..6`.
     * Atomically resets the current player back to `ROLL` without wiping `lastRoll` or `rngState`.
     */
    suspend fun repairInvalidMoveState(
        roomCode: String,
        expectedSeq: Long,
        currentSnapshot: LudoRoomSnapshot? = null,
        serverNowMs: Long = System.currentTimeMillis()
    ): Result<Boolean> = transactionMutex.withLock {
        return try {
            val targetRef = roomRef(roomCode)
            val resolved = currentSnapshot?.takeIf { it.players.isNotEmpty() }
                ?: loadRoomSnapshotOnce(targetRef, roomCode)
                ?: return Result.success(false)

            val game = resolved.game
            val canonicalSeq = maxOf(game.seq, game.actionSeq)
            if (canonicalSeq != expectedSeq ||
                game.phase != LudoGamePhase.MOVE ||
                game.diceValue in 1..6
            ) {
                return Result.success(false)
            }

            val nextSeq = canonicalSeq + 1L
            val repaired = game.copy(
                seq = nextSeq,
                actionSeq = nextSeq,
                phase = LudoGamePhase.ROLL,
                diceValue = 0,
                turnStartedAt = serverNowMs,
                turnExpiresAt = serverNowMs + LudoEngine.TURN_DURATION_MS
            )
            val roomUpdates = LinkedHashMap<String, Any?>()
            gameStateToWireMap(repaired, useServerTurnTimestamp = true).forEach { (k, v) ->
                roomUpdates["game/$k"] = v
            }
            withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.commitIfCurrent(roomUpdates, "game/seq" to game.seq, "game/phase" to game.phase.wire, "game/turnStartedAt" to game.turnStartedAt)
            }
            Result.success(true)
        } catch (_: NonRetryableRoomConflict) {
            Result.success(false)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    /**
     * Self-healing guard when the turn is ever parked on a seat/UID that has already finished.
     * Advances cleanly to the next unfinished player (or finishes the match if <= 1 remain).
     */
    suspend fun advanceFinishedTurnSeat(
        roomCode: String,
        expectedSeq: Long,
        currentSnapshot: LudoRoomSnapshot? = null,
        serverNowMs: Long = System.currentTimeMillis()
    ): Result<Boolean> = transactionMutex.withLock {
        return try {
            val targetRef = roomRef(roomCode)
            val resolved = currentSnapshot?.takeIf { it.players.isNotEmpty() }
                ?: loadRoomSnapshotOnce(targetRef, roomCode)
                ?: return Result.success(false)

            val players = resolved.players
            val activeSeats = resolved.activeSeats
            val leftSeats = resolved.leftSeats
            if (activeSeats.isEmpty()) return Result.success(false)
            val game = resolved.game
            val canonicalSeq = maxOf(game.seq, game.actionSeq)
            if (canonicalSeq != expectedSeq || game.phase == LudoGamePhase.FINISHED) {
                return Result.success(false)
            }

            val finishedSeats = game.finishOrder.toMutableSet()
            game.winners.forEach { winUid ->
                players[winUid]?.seat?.let { finishedSeats.add(it) }
            }
            val turnParkedOnSkipped = game.turnSeat in finishedSeats ||
                game.turnSeat in leftSeats ||
                (game.currentTurnUid.isNotBlank() && game.currentTurnUid in game.winners)
            if (!turnParkedOnSkipped) return Result.success(false)

            val remainingSeats = activeSeats.filter { it !in finishedSeats }
            val nextSeq = canonicalSeq + 1L
            val nextOrder = game.finishOrder.toMutableList()
            val matchFinished = remainingSeats.size <= 1
            if (matchFinished) {
                remainingSeats.forEach { rem -> if (rem !in nextOrder) nextOrder.add(rem) }
            }
            val nextSeat = if (matchFinished) {
                remainingSeats.firstOrNull() ?: game.turnSeat
            } else {
                LudoEngine.nextActiveSeat(game.turnSeat, activeSeats, finishedSeats.toList())
            }

            val repaired = game.copy(
                seq = nextSeq,
                actionSeq = nextSeq,
                turnSeat = nextSeat,
                currentTurnUid = resolveSeatUid(nextSeat, players),
                phase = if (matchFinished) LudoGamePhase.FINISHED else LudoGamePhase.ROLL,
                diceValue = 0,
                consecutiveSixes = 0,
                turnStartedAt = serverNowMs,
                turnExpiresAt = serverNowMs + LudoEngine.TURN_DURATION_MS,
                finishOrder = nextOrder,
                winners = resolveWinnerUids(nextOrder, players)
            )
            val roomUpdates = LinkedHashMap<String, Any?>()
            gameStateToWireMap(repaired, useServerTurnTimestamp = true).forEach { (k, v) ->
                roomUpdates["game/$k"] = v
            }
            if (matchFinished) {
                roomUpdates["meta/status"] = LudoRoomStatus.FINISHED.wire
                RoomStateCache.markClosed("LUDO", roomCode, LudoRoomStatus.FINISHED.wire)
            }
            withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.commitIfCurrent(roomUpdates, "game/seq" to game.seq, "game/phase" to game.phase.wire, "game/turnStartedAt" to game.turnStartedAt)
            }
            Result.success(true)
        } catch (_: NonRetryableRoomConflict) {
            Result.success(false)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    /**
     * Host-only atomic RTDB transaction to assign a player to a Ludo color/corner (`seat`).
     * Occupied color/corner swaps atomically with the other player; free color moves directly.
     */
    suspend fun assignPlayerColor(
        roomCode: String,
        actorUid: String,
        targetUid: String,
        targetSeat: Int
    ): Result<RoomSeatChangeEvent?> {
        val code = roomCode.trim().uppercase()
        return try {
            var committedEvent: RoomSeatChangeEvent? = null
            roomRef(code).commitRoomTransactionWithRetry { data ->
                val metaData = data.child("meta")
                val hostUid = (metaData.child("hostUid").value as? String).orEmpty()
                val status = LudoRoomStatus.fromWire(metaData.child("status").value as? String)
                val maxPlayers = ((metaData.child("maxPlayers").value as? Number)?.toInt() ?: 4).coerceIn(2, 6)
                val prevSeq = (metaData.child("lastSeatChange").child("seq").value as? Number)?.toLong() ?: 0L
                val playersMap = parsePlayersFromMutable(data.child("players"))
                val plan = RoomSeatPlanner.planLudoColorAssign(
                    hostUid = hostUid,
                    status = status,
                    maxPlayers = maxPlayers,
                    players = playersMap,
                    actorUid = actorUid,
                    targetUid = targetUid,
                    targetSeat = targetSeat,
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
                        val nowMs = System.currentTimeMillis()
                        val updates = LinkedHashMap<String, Any?>()
                        mutation.updatedSeats.forEach { (uidKey, newSeat) ->
                            val playerKey = findPlayerKey(data.child("players"), uidKey)
                            updates["players/$playerKey/seat"] = newSeat
                        }
                        val effectiveSeats = playersMap.mapValues { (u, p) ->
                            mutation.updatedSeats[u] ?: p.seat
                        }
                        val nextOrder = playersMap.values
                            .filter { !it.isLeft }
                            .sortedBy { effectiveSeats[it.uid] ?: it.seat }
                            .map { it.uid }
                        updates["meta/turnOrder"] = nextOrder
                        updates["meta/hasCustomSeatOrder"] = mutation.hasCustomSeatOrder
                        updates["meta/lastSeatChange"] = mutation.event.toWireMap()
                        updates["meta/lastActivityAt"] = nowMs
                        data.applyPathUpdates(updates)
                        committedEvent = mutation.event
                        RoomTxOutcome.Applied
                    }
                }
            }
            Result.success(committedEvent)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    /**
     * Host-only atomic RTDB transaction to swap two players' board corners and colors.
     */
    suspend fun swapPlayersPositionAndColor(
        roomCode: String,
        actorUid: String,
        uidA: String,
        uidB: String
    ): Result<RoomSeatChangeEvent?> {
        val code = roomCode.trim().uppercase()
        return try {
            var committedEvent: RoomSeatChangeEvent? = null
            roomRef(code).commitRoomTransactionWithRetry { data ->
                val metaData = data.child("meta")
                val hostUid = (metaData.child("hostUid").value as? String).orEmpty()
                val status = LudoRoomStatus.fromWire(metaData.child("status").value as? String)
                val prevSeq = (metaData.child("lastSeatChange").child("seq").value as? Number)?.toLong() ?: 0L
                val playersMap = parsePlayersFromMutable(data.child("players"))
                val plan = RoomSeatPlanner.planLudoPlayerSwap(
                    hostUid = hostUid,
                    status = status,
                    players = playersMap,
                    actorUid = actorUid,
                    uidA = uidA,
                    uidB = uidB,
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
                        val nowMs = System.currentTimeMillis()
                        val updates = LinkedHashMap<String, Any?>()
                        mutation.updatedSeats.forEach { (uidKey, newSeat) ->
                            val playerKey = findPlayerKey(data.child("players"), uidKey)
                            updates["players/$playerKey/seat"] = newSeat
                        }
                        val effectiveSeats = playersMap.mapValues { (u, p) ->
                            mutation.updatedSeats[u] ?: p.seat
                        }
                        val nextOrder = playersMap.values
                            .filter { !it.isLeft }
                            .sortedBy { effectiveSeats[it.uid] ?: it.seat }
                            .map { it.uid }
                        updates["meta/turnOrder"] = nextOrder
                        updates["meta/hasCustomSeatOrder"] = mutation.hasCustomSeatOrder
                        updates["meta/lastSeatChange"] = mutation.event.toWireMap()
                        updates["meta/lastActivityAt"] = nowMs
                        data.applyPathUpdates(updates)
                        committedEvent = mutation.event
                        RoomTxOutcome.Applied
                    }
                }
            }
            Result.success(committedEvent)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    /**
     * Host-only toggle between `RANDOM` (default) and `SEAT_ORDER` (#1 seat starts).
     */
    suspend fun updateFirstTurnMode(
        roomCode: String,
        actorUid: String,
        mode: FirstTurnMode
    ): Result<Unit> {
        val code = roomCode.trim().uppercase()
        return try {
            roomRef(code).commitRoomTransactionWithRetry { data ->
                val metaData = data.child("meta")
                val hostUid = (metaData.child("hostUid").value as? String).orEmpty()
                val status = LudoRoomStatus.fromWire(metaData.child("status").value as? String)
                if (actorUid.isBlank() || actorUid != hostUid) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort(
                        RoomSeatPlanner.ERR_HOST_ONLY,
                        retryable = false
                    )
                }
                if (status != LudoRoomStatus.WAITING) {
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
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    private fun findPlayerKey(playersData: MutableData, targetUid: String): String {
        for (child in playersData.children) {
            val childUid = (child.child("uid").value as? String).orEmpty()
            if (child.key == targetUid || childUid == targetUid) {
                return child.key ?: targetUid
            }
        }
        return targetUid
    }

    private fun parsePlayersFromMutable(playersData: MutableData): Map<String, LudoPlayer> {
        val out = LinkedHashMap<String, LudoPlayer>()
        for (child in playersData.children) {
            val uid = (child.child("uid").value as? String)?.ifBlank { child.key.orEmpty() }
                ?: child.key.orEmpty()
            if (uid.isBlank()) continue
            val statusVal = (child.child("status").value as? String)?.ifBlank { "ACTIVE" } ?: "ACTIVE"
            val removed = (child.child("removedByHost").value as? Boolean) ?: false
            val seat = ((child.child("seat").value as? Number)?.toInt() ?: 0).coerceIn(0, 5)
            out[uid] = LudoPlayer(
                uid = uid,
                username = (child.child("username").value as? String).orEmpty(),
                displayName = (child.child("displayName").value as? String).orEmpty(),
                photoUrl = (child.child("photoUrl").value as? String).orEmpty(),
                seat = seat,
                status = statusVal,
                removedByHost = removed
            )
        }
        return out
    }

    /**
     * Room Creator (Host) ONLY: removes a player cleanly from the match.
     * - Writes `status = "LEFT"`, `removedByHost = true`, `online = false`, `isOnline = false`.
     * - Vanishes all their tokens from the board immediately.
     * - Permanently skips them in turn order (strictly NO AI ever takes their turn).
     * - If only 1 active non-left player remains during PLAYING, automatically declares them winner.
     */
    suspend fun removePlayerByHost(
        roomCode: String,
        hostUid: String,
        targetUid: String,
        currentSnapshot: LudoRoomSnapshot? = null,
        serverNowMs: Long = System.currentTimeMillis()
    ): Result<String> = transactionMutex.withLock {
        return try {
            val code = roomCode.trim().uppercase()
            val targetRef = roomRef(code)
            val resolved = currentSnapshot?.takeIf { it.players.isNotEmpty() }
                ?: loadRoomSnapshotOnce(targetRef, code)
                ?: return Result.failure(IllegalStateException("Room $code was not found."))

            if (resolved.meta.hostUid != hostUid) {
                return Result.failure(IllegalStateException("Only the room host can remove players."))
            }
            if (targetUid.isBlank() || targetUid == hostUid) {
                return Result.failure(IllegalStateException("Cannot remove the room host."))
            }
            val targetPlayer = resolved.players[targetUid]
                ?: resolved.players.values.firstOrNull { it.uid == targetUid }
                ?: return Result.failure(IllegalStateException("Player not found in room."))
            if (targetPlayer.isLeft) {
                return Result.success(targetPlayer.handle)
            }

            val targetSeat = targetPlayer.seat
            val nowMs = System.currentTimeMillis()
            val remainingActivePlayers = resolved.players.values
                .filter { it.uid != targetUid && !it.isLeft }
                .sortedBy { it.seat }
            val remainingActiveSeats = remainingActivePlayers.map { it.seat }.distinct()

            val updates = LinkedHashMap<String, Any?>()
            updates["players/$targetUid/status"] = "LEFT"
            updates["players/$targetUid/removedByHost"] = true
            updates["players/$targetUid/online"] = false
            updates["players/$targetUid/isOnline"] = false
            updates["players/$targetUid/lastSeen"] = ServerValue.TIMESTAMP
            updates["connected/$targetUid"] = null
            updates["tokens/$targetUid"] = null
            updates["meta/turnOrder"] = remainingActivePlayers.map { it.uid }
            updates["meta/lastActivityAt"] = nowMs

            val game = resolved.game
            val clearedTokensMap = game.tokens.toMutableMap().apply {
                remove(targetSeat)
            }
            updates["game/tokens/$targetSeat"] = null

            if (resolved.meta.status == LudoRoomStatus.PLAYING && game.phase != LudoGamePhase.FINISHED) {
                val finishedSeats = game.finishOrder.toSet()
                val remainingUnfinished = remainingActiveSeats.filter { it !in finishedSeats }
                val canonicalSeq = maxOf(game.seq, game.actionSeq)
                val nextSeq = canonicalSeq + 1L

                if (remainingActiveSeats.size <= 1 || remainingUnfinished.size <= 1) {
                    val finalOrder = game.finishOrder.filter { it != targetSeat }.toMutableList()
                    remainingUnfinished.forEach { s -> if (s !in finalOrder) finalOrder.add(s) }
                    val survivorSeat = finalOrder.firstOrNull() ?: remainingActiveSeats.firstOrNull() ?: game.turnSeat
                    val finishedGame = game.copy(
                        seq = nextSeq,
                        actionSeq = nextSeq,
                        turnSeat = survivorSeat,
                        currentTurnUid = resolveSeatUid(survivorSeat, resolved.players),
                        phase = LudoGamePhase.FINISHED,
                        diceValue = 0,
                        consecutiveSixes = 0,
                        tokens = clearedTokensMap,
                        finishOrder = finalOrder,
                        winners = resolveWinnerUids(finalOrder, resolved.players),
                        turnStartedAt = serverNowMs,
                        turnExpiresAt = serverNowMs + LudoEngine.TURN_DURATION_MS
                    )
                    gameStateToWireMap(finishedGame, useServerTurnTimestamp = true).forEach { (k, v) ->
                        updates["game/$k"] = v
                    }
                    updates["meta/status"] = LudoRoomStatus.FINISHED.wire
                    RoomStateCache.markClosed("LUDO", code, LudoRoomStatus.FINISHED.wire)
                } else if (game.turnSeat == targetSeat || game.currentTurnUid == targetUid) {
                    val nextSeat = LudoEngine.nextActiveSeat(targetSeat, remainingActiveSeats, finishedSeats.toList())
                    val advancedGame = game.copy(
                        seq = nextSeq,
                        actionSeq = nextSeq,
                        turnSeat = nextSeat,
                        currentTurnUid = resolveSeatUid(nextSeat, resolved.players),
                        phase = LudoGamePhase.ROLL,
                        diceValue = 0,
                        consecutiveSixes = 0,
                        tokens = clearedTokensMap,
                        turnStartedAt = serverNowMs,
                        turnExpiresAt = serverNowMs + LudoEngine.TURN_DURATION_MS
                    )
                    gameStateToWireMap(advancedGame, useServerTurnTimestamp = true).forEach { (k, v) ->
                        updates["game/$k"] = v
                    }
                }
            }

            commitRoomUpdateWithRetry(targetRef, updates)
            Result.success(targetPlayer.handle)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    private suspend fun loadRoomSnapshotOnce(
        targetRef: DatabaseReference,
        roomCode: String
    ): LudoRoomSnapshot? {
        val snap = withTimeout(RTDB_OP_TIMEOUT_MS) { targetRef.get().await() }
        if (!snap.exists() || !snap.child("meta").exists()) return null
        val meta = parseMetaFromSnapshot(snap.child("meta"), fallbackCode = roomCode, rulesSnap = snap.child("rules"))
        val players = parsePlayersFromSnapshot(snap.child("players"))
        val activeSeats = players.values.filter { !it.isLeft }.map { it.seat }.distinct().sorted()
        val game = if (snap.child("game").exists()) {
            parseGameFromSnapshot(snap.child("game"), activeSeats)
        } else {
            LudoGameState(tokens = LudoGameState.defaultTokenMap(activeSeats, meta.effectiveRules.tokensPerPlayer))
        }
        return LudoRoomSnapshot(meta = meta, players = players, game = game)
    }

    private fun resolveSeatUid(seat: Int, players: Map<String, LudoPlayer>): String =
        players.values.firstOrNull { it.seat == seat && !it.isLeft }?.uid.orEmpty()

    private fun stepsToIndexMap(steps: List<Int>): Map<String, Int> {
        val count = if (steps.size == 2) 2 else LudoEngine.TOKENS_PER_SEAT
        return (0 until count).associate { idx ->
            idx.toString() to steps.getOrElse(idx) { LudoEngine.BASE_STEP }
        }
    }

    suspend fun leaveRoom(
        roomCode: String,
        uid: String,
        username: String = ""
    ) {
        val code = roomCode.trim().uppercase()
        detachPresence()
        setRoomKeepSynced(code, false)
        runCatching {
            val targetRef = roomRef(code)
            val snap = targetRef.get().await()
            if (!snap.exists()) return
            val meta = parseMetaFromSnapshot(snap.child("meta"), fallbackCode = code)
            val status = meta.status
            val hostUid = meta.hostUid
            val players = parsePlayersFromSnapshot(snap.child("players"))
            val leavingPlayer = players[uid]
            val actorHandle = username.trim().ifBlank {
                leavingPlayer?.username?.ifBlank { leavingPlayer.displayName }.orEmpty()
            }
            val nowMs = System.currentTimeMillis()
            val remaining = players.filterKeys { it != uid }
            val remainingNames = remaining.values.sortedBy { it.seat }.map {
                it.username.ifBlank { it.displayName.ifBlank { it.uid.take(8) } }
            }

            // Always log the player quit event
            com.example.data.AppAuditLogger.log(
                category = com.example.data.AppAuditLogger.CAT_LUDO,
                action = com.example.data.ActivityLogEvent.LUDO_PLAYER_QUIT,
                actorUid = uid,
                actorUsername = actorHandle,
                summary = "@${actorHandle.ifBlank { uid.take(8) }} left room $code (${remaining.size} remaining)",
                details = mapOf(
                    "roomCode" to code,
                    "quittingPlayer" to actorHandle,
                    "remainingCount" to remaining.size,
                    "remainingPlayers" to remainingNames,
                    "previousStatus" to status.wire
                ),
                roomCode = code
            )

            val shouldCloseRoom = remaining.isEmpty() ||
                (status == LudoRoomStatus.WAITING && hostUid == uid) ||
                (status == LudoRoomStatus.PLAYING && remaining.size < 2) ||
                status == LudoRoomStatus.CLOSED

            val updates = LinkedHashMap<String, Any?>()
            updates["connected/$uid"] = null
            updates["players/$uid"] = null
            updates["meta/lastActivityAt"] = nowMs

            if (shouldCloseRoom) {
                val closeReason = when {
                    remaining.isEmpty() -> "ALL_PLAYERS_LEFT"
                    status == LudoRoomStatus.WAITING && hostUid == uid -> "HOST_CLOSED"
                    status == LudoRoomStatus.FINISHED -> "MATCH_FINISHED"
                    else -> "ALL_PLAYERS_LEFT"
                }
                updates["meta/status"] = LudoRoomStatus.CLOSED.wire
                updates["meta/closedAt"] = nowMs
                updates["meta/closedReason"] = closeReason
                updates["game/phase"] = LudoGamePhase.CLOSED.wire

                // Write-through synchronously BEFORE async RTDB write so returning to chat never flashes open
                RoomStateCache.markClosed("LUDO", code, closeReason, nowMs)
                targetRef.updateChildren(updates).await()

                com.example.data.AppAuditLogger.log(
                    category = com.example.data.AppAuditLogger.CAT_LUDO,
                    action = com.example.data.ActivityLogEvent.LUDO_ROOM_CLOSED,
                    actorUid = uid,
                    actorUsername = actorHandle,
                    summary = "Ludo room $code closed ($closeReason)",
                    details = mapOf(
                        "roomCode" to code,
                        "reason" to closeReason,
                        "triggeredBy" to actorHandle,
                        "remainingCount" to remaining.size
                    ),
                    roomCode = code
                )
            } else {
                // 3-4 player match with 2+ players still active, or waiting room where a non-host left
                if (hostUid == uid) {
                    val nextHost = remaining.values.sortedBy { it.seat }.firstOrNull { it.online }
                        ?: remaining.values.sortedBy { it.seat }.first()
                    updates["meta/hostUid"] = nextHost.uid
                }

                if (status == LudoRoomStatus.PLAYING && snap.child("game").exists()) {
                    val remainingOrdered = remaining.values.sortedBy { it.seat }
                    val remainingSeats = remainingOrdered.map { it.seat }.distinct()
                    val game = parseGameFromSnapshot(snap.child("game"), remainingSeats)
                    val quittingSeat = leavingPlayer?.seat
                    val heldTurn = game.currentTurnUid == uid || (quittingSeat != null && game.turnSeat == quittingSeat)
                    if (heldTurn && game.phase != LudoGamePhase.FINISHED && remainingSeats.isNotEmpty()) {
                        val finishedSeats = game.finishOrder.toSet()
                        val nextSeat = LudoEngine.nextActiveSeat(game.turnSeat, remainingSeats, finishedSeats.toList())
                        val nextTurnUid = resolveSeatUid(nextSeat, remaining)
                        val nextSeq = maxOf(game.seq, game.actionSeq) + 1L
                        val advanced = game.copy(
                            seq = nextSeq,
                            actionSeq = nextSeq,
                            turnSeat = nextSeat,
                            currentTurnUid = nextTurnUid,
                            phase = LudoGamePhase.ROLL,
                            diceValue = 0,
                            consecutiveSixes = 0,
                            turnStartedAt = nowMs,
                            turnExpiresAt = nowMs + LudoEngine.TURN_DURATION_MS
                        )
                        gameStateToWireMap(advanced, useServerTurnTimestamp = true).forEach { (k, v) ->
                            updates["game/$k"] = v
                        }
                    }
                    updates["meta/turnOrder"] = remainingOrdered.map { it.uid }
                }

                targetRef.updateChildren(updates).await()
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
            val rulesRef = targetRef.child("rules")

            var latestMeta: LudoRoomMeta? = null
            var latestPlayers: Map<String, LudoPlayer> = emptyMap()
            var latestRules: LudoRulesConfig? = null
            var metaSeen = false

            fun emitCombined() {
                if (!metaSeen) return
                val meta = latestMeta
                if (meta == null) {
                    RoomStateCache.put("LUDO", code, "NOT_FOUND", notFound = true)
                    trySend(LudoRoomMetaEvent.Missing)
                } else {
                    val merged = if (latestRules != null) meta.copy(rules = latestRules!!) else meta
                    RoomStateCache.put("LUDO", code, merged.status.wire)
                    trySend(LudoRoomMetaEvent.Loaded(meta = merged, players = latestPlayers))
                }
            }

            val rulesListener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val rawMap = snapshot.value as? Map<*, *> ?: return
                    latestRules = LudoRulesConfig.fromRtdbMap(
                        rawMap,
                        fallbackTokens = latestMeta?.mode?.tokensToWin ?: 4
                    )
                    emitCombined()
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "Rules listener cancelled: ${error.message}")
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
            rulesRef.addValueEventListener(rulesListener)
            awaitClose {
                metaRef.removeEventListener(metaListener)
                playersRef.removeEventListener(playersListener)
                rulesRef.removeEventListener(rulesListener)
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
        isQuickEmoji: Boolean,
        replyToSender: String = "",
        replyToPreview: String = ""
    ): Result<Unit> {
        val trimmed = rawText.trim()
        val isStickerOrMedia = trimmed.startsWith("https://") ||
            trimmed.startsWith("http://") ||
            trimmed.startsWith("sticker://")
        val maxLen = if (isStickerOrMedia) 600 else 180
        val cleanText = trimmed.take(maxLen)
        if (cleanText.isEmpty()) return Result.success(Unit)
        return try {
            val payload = LinkedHashMap<String, Any>()
            payload["senderUid"] = senderUid
            payload["senderName"] = senderName.ifBlank { LudoSeat.fromIndex(seat).label }
            payload["seat"] = seat
            payload["text"] = cleanText
            payload["isQuickEmoji"] = isQuickEmoji && !isStickerOrMedia
            payload["type"] = if (isStickerOrMedia) "sticker" else "text"
            if (isStickerOrMedia) {
                payload["stickerUrl"] = cleanText
                payload["mediaUrl"] = cleanText
            }
            if (replyToSender.isNotBlank()) payload["replyToSender"] = replyToSender.trim().take(36)
            if (replyToPreview.isNotBlank()) payload["replyToPreview"] = replyToPreview.trim().take(80)
            payload["ts"] = ServerValue.TIMESTAMP
            roomRef(roomCode).child("chat").push().setValue(payload).await()
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    /**
     * Broadcasts a lightweight floating quick reaction above the sender's player corner
     * via the completely decoupled sibling node `ludoRooms/{roomCode}/reactions/{senderUid}`
     * so reactions NEVER touch `game` or `tokens` or re-trigger turn listeners.
     */
    suspend fun sendBoardReaction(
        roomCode: String,
        seat: Int,
        senderUid: String,
        text: String
    ): Result<Unit> {
        val cleanText = text.trim().take(40)
        if (cleanText.isEmpty() || senderUid.isBlank()) return Result.success(Unit)
        return try {
            val reactionId = "${System.currentTimeMillis()}_${seat}_${Random.nextInt(1000, 9999)}"
            val payload = mapOf(
                "id" to reactionId,
                "reactionId" to reactionId,
                "seat" to seat,
                "senderUid" to senderUid,
                "emoji" to cleanText,
                "text" to cleanText,
                "ts" to ServerValue.TIMESTAMP,
                "timestamp" to ServerValue.TIMESTAMP
            )
            withTimeout(RTDB_OP_TIMEOUT_MS) {
                roomRef(roomCode).child("reactions").child(senderUid).setValue(payload).await()
            }
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    /**
     * Decoupled listener for floating quick board reactions under `ludoRooms/{roomCode}/reactions`.
     */
    fun observeBoardReactions(roomCode: String): Flow<LudoLastReaction> = callbackFlow {
        val reactionsRef = roomRef(roomCode).child("reactions")
        fun parseAndSend(snapshot: DataSnapshot) {
            val id = snapshot.childString("reactionId").ifBlank { snapshot.childString("id") }
            val text = snapshot.childString("emoji").ifBlank { snapshot.childString("text") }
            if (id.isBlank() || text.isBlank()) return
            val ts = snapshot.childLong("timestamp", 0L).takeIf { it > 0L }
                ?: snapshot.childLong("ts", 0L)
            trySend(
                LudoLastReaction(
                    id = id,
                    seat = snapshot.childInt("seat", 0).coerceIn(0, 5),
                    senderUid = snapshot.childString("senderUid", snapshot.key.orEmpty()),
                    text = text,
                    ts = ts
                )
            )
        }
        val listener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                parseAndSend(snapshot)
            }
            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {
                parseAndSend(snapshot)
            }
            override fun onChildRemoved(snapshot: DataSnapshot) = Unit
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Board reactions listener cancelled: ${error.message}")
            }
        }
        reactionsRef.addChildEventListener(listener)
        awaitClose { reactionsRef.removeEventListener(listener) }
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

    suspend fun commitForceUnlockToken(
        roomCode: String,
        seat: Int,
        currentSnapshot: LudoRoomSnapshot? = null,
        serverNowMs: Long = System.currentTimeMillis()
    ): Result<Boolean> = transactionMutex.withLock {
        return try {
            val targetRef = roomRef(roomCode)
            val resolved = currentSnapshot?.takeIf { it.players.isNotEmpty() }
                ?: loadRoomSnapshotOnce(targetRef, roomCode)
                ?: return Result.success(false)
            val players = resolved.players
            val next = LudoEngine.applyForceUnlockToken(resolved.game, seat, serverNowMs)
                ?: return Result.success(false)
            val nextWithUid = next.copy(currentTurnUid = resolveSeatUid(next.turnSeat, players))
            val roomUpdates = LinkedHashMap<String, Any?>()
            gameStateToWireMap(nextWithUid, useServerTurnTimestamp = true).forEach { (k, v) ->
                roomUpdates["game/$k"] = v
            }
            val seatUid = resolveSeatUid(seat, players)
            val unlockedIdx = nextWithUid.lastAction.tokenIdx
            if (seatUid.isNotBlank() && unlockedIdx in 0..3) {
                roomUpdates["tokens/$seatUid/$unlockedIdx"] = LudoEngine.START_STEP
            }

            withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.updateChildren(roomUpdates).await()
            }
            Result.success(true)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    suspend fun commitJumpTokenHome(
        roomCode: String,
        seat: Int,
        currentSnapshot: LudoRoomSnapshot? = null,
        serverNowMs: Long = System.currentTimeMillis()
    ): Result<Boolean> = transactionMutex.withLock {
        return try {
            val targetRef = roomRef(roomCode)
            val resolved = currentSnapshot?.takeIf { it.players.isNotEmpty() }
                ?: loadRoomSnapshotOnce(targetRef, roomCode)
                ?: return Result.success(false)
            val players = resolved.players
            val activeSeats = resolved.activeSeats
            val isSixPlayer = resolved.isSixPlayerBoard
            if (activeSeats.isEmpty()) return Result.success(false)
            val outcome = LudoEngine.applyJumpTokenHome(
                game = resolved.game,
                seat = seat,
                activeSeats = activeSeats,
                nowMs = serverNowMs,
                tokensToWin = resolved.meta.mode.tokensToWin,
                isSixPlayer = isSixPlayer
            ) ?: return Result.success(false)

            val nextWithWinners = outcome.nextState.copy(
                currentTurnUid = resolveSeatUid(outcome.nextState.turnSeat, players),
                winners = resolveWinnerUids(outcome.nextState.finishOrder, players)
            )

            val roomUpdates = LinkedHashMap<String, Any?>()
            gameStateToWireMap(nextWithWinners, useServerTurnTimestamp = true).forEach { (k, v) ->
                roomUpdates["game/$k"] = v
            }
            val seatUid = resolveSeatUid(seat, players)
            val jumpedIdx = nextWithWinners.lastAction.tokenIdx
            if (seatUid.isNotBlank() && jumpedIdx in 0..3) {
                roomUpdates["tokens/$seatUid/$jumpedIdx"] = LudoEngine.homeStep(isSixPlayer)
            }
            if (outcome.matchFinished) {
                roomUpdates["meta/status"] = LudoRoomStatus.FINISHED.wire
                RoomStateCache.markClosed("LUDO", roomCode, LudoRoomStatus.FINISHED.wire)
            }

            withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.updateChildren(roomUpdates).await()
            }
            Result.success(true)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    suspend fun commitGrantExtraTurn(
        roomCode: String,
        seat: Int,
        currentSnapshot: LudoRoomSnapshot? = null,
        serverNowMs: Long = System.currentTimeMillis()
    ): Result<Boolean> = transactionMutex.withLock {
        return try {
            val targetRef = roomRef(roomCode)
            val resolved = currentSnapshot?.takeIf { it.players.isNotEmpty() }
                ?: loadRoomSnapshotOnce(targetRef, roomCode)
                ?: return Result.success(false)
            val players = resolved.players
            val next = LudoEngine.applyGrantExtraTurn(resolved.game, seat, serverNowMs)
                ?: return Result.success(false)
            val nextWithUid = next.copy(currentTurnUid = resolveSeatUid(next.turnSeat, players))
            val roomUpdates = LinkedHashMap<String, Any?>()
            gameStateToWireMap(nextWithUid, useServerTurnTimestamp = true).forEach { (k, v) ->
                roomUpdates["game/$k"] = v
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
     * Atomic RTDB transaction activating `TWIN_DICE` before rolling: draws 2 fair dice
     * honoring anti-triple (`6->6->6` banned on BOTH offered dice) outside endgame.
     */
    suspend fun activateTwinDice(
        roomCode: String,
        seat: Int,
        actorUid: String,
        currentSnapshot: LudoRoomSnapshot? = null,
        serverNowMs: Long = System.currentTimeMillis()
    ): Result<List<Int>?> = transactionMutex.withLock {
        return try {
            val targetRef = roomRef(roomCode)
            val resolved = currentSnapshot?.takeIf { it.players.isNotEmpty() }
                ?: loadRoomSnapshotOnce(targetRef, roomCode)
                ?: return Result.success(null)
            val game = resolved.game
            val rules = resolved.meta.effectiveRules
            val isSixPlayer = resolved.isSixPlayerBoard
            if (rules.ruleset != ArenaRuleset.DYNAMIC_ARENA || !rules.momentumCardsEnabled) {
                return Result.success(null)
            }
            if (game.phase != LudoGamePhase.ROLL || game.turnSeat != seat || game.usedCardThisTurn || game.pendingTwinDice.isNotEmpty()) {
                return Result.success(null)
            }
            if (LudoEngine.isInEndgame(game.tokens, seat, isSixPlayer)) {
                return Result.success(null)
            }
            val uid = actorUid.ifBlank { resolveSeatUid(seat, resolved.players) }
            if (game.readyCard[uid] != LudoTacticalCard.TWIN_DICE.wire) {
                return Result.success(null)
            }
            val currentBag = PlayerDiceBag(
                remaining = game.rngState.bags[uid].orEmpty(),
                recentRolls = game.rngState.recentRolls[uid].orEmpty().takeLast(LudoDiceRng.RECENT_HISTORY_LIMIT)
            )
            val forcedBlockedSix = if (rules.tripleSixRule == TripleSixRule.BANNED && game.consecutiveSixes >= 2) 6 else null
            val (pair, nextBag) = LudoDiceRng.drawTwinDicePair(
                bag = currentBag,
                inEndgame = false,
                forcedBlockedFace = forcedBlockedSix
            )
            val offered = listOf(pair.first, pair.second)
            val nextPowers = (game.powersUsed[uid] ?: 0) + 1
            val nextSeq = maxOf(game.seq, game.actionSeq) + 1L
            val updates = linkedMapOf<String, Any?>(
                "seq" to nextSeq,
                "actionSeq" to nextSeq,
                "pendingTwinDice" to offered,
                "twinDiceActive" to true,
                "usedCardThisTurn" to true,
                "readyCard/$uid" to null,
                "powersUsed/$uid" to nextPowers,
                "matchStats/powersUsed/$uid" to nextPowers,
                "rngState/bags/$uid" to nextBag.remaining,
                "dramaBanner" to "TWIN DICE! 🎲",
                "dramaBannerSeq" to (game.dramaBannerSeq + 1L)
            )
            val expectedSeq = maxOf(game.seq, game.actionSeq)
            withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.child("game").commitRoomTransactionWithRetry { liveGame ->
                    val liveSeq = maxOf(
                        (liveGame.child("seq").value as? Number)?.toLong() ?: 0L,
                        (liveGame.child("actionSeq").value as? Number)?.toLong() ?: 0L
                    )
                    if (liveSeq != expectedSeq ||
                        liveGame.child("phase").value as? String != LudoGamePhase.ROLL.wire ||
                        (liveGame.child("turnSeat").value as? Number)?.toInt() != seat ||
                        liveGame.child("readyCard").child(uid).value as? String != LudoTacticalCard.TWIN_DICE.wire
                    ) {
                        return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Twin Dice unavailable.", retryable = false)
                    }
                    liveGame.applyPathUpdates(updates)
                    RoomTxOutcome.Applied
                }
            }
            Result.success(offered)
        } catch (_: NonRetryableRoomConflict) {
            Result.success(null)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    /**
     * Commits one chosen die from `pendingTwinDice`, rejecting if it would be used to finish.
     */
    suspend fun chooseTwinDie(
        roomCode: String,
        seat: Int,
        chosenDie: Int,
        actorUid: String,
        currentSnapshot: LudoRoomSnapshot? = null,
        serverNowMs: Long = System.currentTimeMillis()
    ): Result<LudoRollCommitResult?> = transactionMutex.withLock {
        return try {
            val targetRef = roomRef(roomCode)
            val resolved = currentSnapshot?.takeIf { it.players.isNotEmpty() }
                ?: loadRoomSnapshotOnce(targetRef, roomCode)
                ?: return Result.success(null)
            val game = resolved.game
            val isSixPlayer = resolved.isSixPlayerBoard
            val rules = resolved.meta.effectiveRules
            val goal = LudoEngine.homeStep(isSixPlayer)
            if (game.phase != LudoGamePhase.ROLL || game.turnSeat != seat || chosenDie !in game.pendingTwinDice) {
                return Result.success(null)
            }
            val seatTokens = game.tokensForSeat(seat)
            val validIfUsed = LudoEngine.getValidTokenIndices(game, seat, chosenDie, isSixPlayer, rules, resolved.leftSeats)
            if (validIfUsed.isNotEmpty() && validIfUsed.all { !LudoDiceRng.canUseTwinDiceForFinish(seatTokens[it], chosenDie, goal) }) {
                return Result.failure(IllegalStateException("Twin Dice cannot be used to finish."))
            }
            val uid = actorUid.ifBlank { resolveSeatUid(seat, resolved.players) }
            val dynamicTurnMs = LudoEngine.computeDynamicTurnMs(resolved.activeSeats.size)
            val outcome = LudoEngine.applyRoll(
                game = game,
                seat = seat,
                dice = chosenDie,
                activeSeats = resolved.activeSeats,
                nowMs = serverNowMs,
                ignoreTripleSixPenalty = false,
                isSixPlayer = isSixPlayer,
                rules = rules,
                excludedSeats = resolved.leftSeats,
                turnDurationMs = dynamicTurnMs
            ) ?: return Result.success(null)
            val nextRollId = game.lastRoll.rollId + 1L
            val nextBag = PlayerDiceBag(
                remaining = game.rngState.bags[uid].orEmpty(),
                recentRolls = (game.rngState.recentRolls[uid].orEmpty() + chosenDie).takeLast(LudoDiceRng.RECENT_HISTORY_LIMIT)
            )
            val nextRng = LudoDiceRng.updateRngStateAfterDraw(game.rngState, uid, chosenDie, nextBag)
            val nextLastRoll = LudoLastRoll(
                rollId = nextRollId,
                rollerUid = uid,
                value = chosenDie,
                timestamp = serverNowMs,
                flavorTag = "TWIN"
            )
            val nextHistory = (game.rollHistory + LudoRollLogEntry(nextRollId, seat, uid, chosenDie, serverNowMs))
                .takeLast(LudoRollLogEntry.MAX_HISTORY_SIZE)
            val nextState = outcome.nextState.copy(
                currentTurnUid = resolveSeatUid(outcome.nextState.turnSeat, resolved.players),
                lastRoll = nextLastRoll,
                rngState = nextRng,
                rollHistory = nextHistory,
                pendingTwinDice = emptyList(),
                twinDiceActive = true,
                usedCardThisTurn = true
            )
            val updates = gameStateToWireMap(nextState, useServerTurnTimestamp = false)
            val expectedSeq = maxOf(game.seq, game.actionSeq)
            withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.child("game").commitRoomTransactionWithRetry { liveGame ->
                    val liveSeq = maxOf(
                        (liveGame.child("seq").value as? Number)?.toLong() ?: 0L,
                        (liveGame.child("actionSeq").value as? Number)?.toLong() ?: 0L
                    )
                    if (liveSeq != expectedSeq || liveGame.child("phase").value as? String != LudoGamePhase.ROLL.wire) {
                        return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Twin Dice already resolved.", retryable = false)
                    }
                    liveGame.applyPathUpdates(updates)
                    RoomTxOutcome.Applied
                }
            }
            Result.success(LudoRollCommitResult(nextRollId, chosenDie, nextState, false))
        } catch (_: NonRetryableRoomConflict) {
            Result.success(null)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    /**
     * Applies a `-1` or `+1` `TACTICAL_NUDGE` during `MOVE` phase — strictly forbidden in endgame
     * or whenever the adjusted die would land onto `HOME_STEP` / `SIX_HOME_STEP`.
     */
    suspend fun applyTacticalNudge(
        roomCode: String,
        seat: Int,
        delta: Int,
        actorUid: String,
        currentSnapshot: LudoRoomSnapshot? = null
    ): Result<Int?> = transactionMutex.withLock {
        return try {
            val targetRef = roomRef(roomCode)
            val resolved = currentSnapshot?.takeIf { it.players.isNotEmpty() }
                ?: loadRoomSnapshotOnce(targetRef, roomCode)
                ?: return Result.success(null)
            val game = resolved.game
            val isSixPlayer = resolved.isSixPlayerBoard
            val rules = resolved.meta.effectiveRules
            val goal = LudoEngine.homeStep(isSixPlayer)
            val uid = actorUid.ifBlank { resolveSeatUid(seat, resolved.players) }
            if (rules.ruleset != ArenaRuleset.DYNAMIC_ARENA ||
                !rules.momentumCardsEnabled ||
                game.phase != LudoGamePhase.MOVE ||
                game.turnSeat != seat ||
                game.nudgeAppliedThisTurn ||
                game.readyCard[uid] != LudoTacticalCard.TACTICAL_NUDGE.wire ||
                LudoEngine.isInEndgame(game.tokens, seat, isSixPlayer)
            ) {
                return Result.success(null)
            }
            val seatTokens = game.tokensForSeat(seat)
            val adjusted = game.diceValue + delta
            if (delta !in listOf(-1, 1) || adjusted !in 1..6) return Result.success(null)
            val validNonFinish = seatTokens.indices.filter { idx ->
                val from = seatTokens[idx]
                LudoDiceRng.validateTacticalNudgeTarget(from, game.diceValue, delta, goal) != null &&
                    LudoEngine.canTokenMove(from, adjusted, isSixPlayer, rules.exitOnOneOrSix)
            }
            if (validNonFinish.isEmpty() || seatTokens.any { it != LudoEngine.BASE_STEP && it + adjusted == goal }) {
                return Result.failure(IllegalStateException("Cannot nudge directly onto Home."))
            }
            val nextPowers = (game.powersUsed[uid] ?: 0) + 1
            val nextSeq = maxOf(game.seq, game.actionSeq) + 1L
            val updates = linkedMapOf<String, Any?>(
                "seq" to nextSeq,
                "actionSeq" to nextSeq,
                "diceValue" to adjusted,
                "nudgeAppliedThisTurn" to true,
                "usedCardThisTurn" to true,
                "readyCard/$uid" to null,
                "powersUsed/$uid" to nextPowers,
                "matchStats/powersUsed/$uid" to nextPowers,
                "dramaBanner" to (if (delta > 0) "NUDGE +1! ⚡" else "NUDGE -1! ⚡"),
                "dramaBannerSeq" to (game.dramaBannerSeq + 1L)
            )
            val expectedSeq = maxOf(game.seq, game.actionSeq)
            withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.child("game").commitRoomTransactionWithRetry { liveGame ->
                    val liveSeq = maxOf(
                        (liveGame.child("seq").value as? Number)?.toLong() ?: 0L,
                        (liveGame.child("actionSeq").value as? Number)?.toLong() ?: 0L
                    )
                    if (liveSeq != expectedSeq ||
                        liveGame.child("phase").value as? String != LudoGamePhase.MOVE.wire ||
                        (liveGame.child("turnSeat").value as? Number)?.toInt() != seat ||
                        liveGame.child("readyCard").child(uid).value as? String != LudoTacticalCard.TACTICAL_NUDGE.wire
                    ) {
                        return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Nudge unavailable.", retryable = false)
                    }
                    liveGame.applyPathUpdates(updates)
                    RoomTxOutcome.Applied
                }
            }
            Result.success(adjusted)
        } catch (_: NonRetryableRoomConflict) {
            Result.success(null)
        } catch (t: Throwable) {
            Result.failure(Exception(friendlyRtdbError(t)))
        }
    }

    /**
     * Activates `REVENGE_DEPLOY`: moves 1 Yard token straight to `START_STEP (0)` and keeps normal `ROLL` phase.
     */
    suspend fun activateRevengeDeploy(
        roomCode: String,
        seat: Int,
        actorUid: String,
        currentSnapshot: LudoRoomSnapshot? = null
    ): Result<Int?> = transactionMutex.withLock {
        return try {
            val targetRef = roomRef(roomCode)
            val resolved = currentSnapshot?.takeIf { it.players.isNotEmpty() }
                ?: loadRoomSnapshotOnce(targetRef, roomCode)
                ?: return Result.success(null)
            val game = resolved.game
            val isSixPlayer = resolved.isSixPlayerBoard
            val rules = resolved.meta.effectiveRules
            val uid = actorUid.ifBlank { resolveSeatUid(seat, resolved.players) }
            if (rules.ruleset != ArenaRuleset.DYNAMIC_ARENA ||
                !rules.momentumCardsEnabled ||
                game.phase != LudoGamePhase.ROLL ||
                game.turnSeat != seat ||
                game.usedCardThisTurn ||
                game.readyCard[uid] != LudoTacticalCard.REVENGE_DEPLOY.wire ||
                LudoEngine.isInEndgame(game.tokens, seat, isSixPlayer)
            ) {
                return Result.success(null)
            }
            val seatTokens = game.tokensForSeat(seat)
            val yardIdx = seatTokens.indexOfFirst { it == LudoEngine.BASE_STEP }
            if (yardIdx < 0) return Result.success(null)
            val nextPowers = (game.powersUsed[uid] ?: 0) + 1
            val nextSeq = maxOf(game.seq, game.actionSeq) + 1L
            val updates = linkedMapOf<String, Any?>(
                "game/seq" to nextSeq,
                "game/actionSeq" to nextSeq,
                "game/tokens/$seat/$yardIdx" to LudoEngine.START_STEP,
                "tokens/$uid/$yardIdx" to LudoEngine.START_STEP,
                "game/usedCardThisTurn" to true,
                "game/readyCard/$uid" to null,
                "game/powersUsed/$uid" to nextPowers,
                "game/matchStats/powersUsed/$uid" to nextPowers,
                "game/dramaBanner" to "REVENGE DEPLOY! 🚀",
                "game/dramaBannerSeq" to (game.dramaBannerSeq + 1L),
                "game/lastAction" to mapOf(
                    "seq" to nextSeq,
                    "type" to LudoActionType.MOVE.wire,
                    "seat" to seat,
                    "tokenIdx" to yardIdx,
                    "fromStep" to LudoEngine.BASE_STEP,
                    "toStep" to LudoEngine.START_STEP,
                    "capturedSeat" to -1,
                    "capturedTokenIdx" to -1,
                    "dice" to 0
                )
            )
            val expectedSeq = maxOf(game.seq, game.actionSeq)
            withTimeout(RTDB_OP_TIMEOUT_MS) {
                targetRef.commitRoomTransactionWithRetry { data ->
                    val liveGame = data.child("game")
                    val liveSeq = maxOf(
                        (liveGame.child("seq").value as? Number)?.toLong() ?: 0L,
                        (liveGame.child("actionSeq").value as? Number)?.toLong() ?: 0L
                    )
                    if (liveSeq != expectedSeq ||
                        liveGame.child("phase").value as? String != LudoGamePhase.ROLL.wire ||
                        (liveGame.child("turnSeat").value as? Number)?.toInt() != seat ||
                        liveGame.child("readyCard").child(uid).value as? String != LudoTacticalCard.REVENGE_DEPLOY.wire
                    ) {
                        return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Deploy unavailable.", retryable = false)
                    }
                    data.applyPathUpdates(updates)
                    RoomTxOutcome.Applied
                }
            }
            Result.success(yardIdx)
        } catch (_: NonRetryableRoomConflict) {
            Result.success(null)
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
        val canonicalSeq = maxOf(game.seq, game.actionSeq)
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
        val lastRollWire = mapOf(
            "rollId" to game.lastRoll.rollId,
            "rollerUid" to game.lastRoll.rollerUid,
            "value" to game.lastRoll.value,
            "timestamp" to game.lastRoll.timestamp,
            "isTripleSixBurn" to game.lastRoll.isTripleSixBurn,
            "flavorTag" to game.lastRoll.flavorTag
        )
        val rngStateWire = mapOf(
            "bags" to game.rngState.bags,
            "recentRolls" to game.rngState.recentRolls,
            "rollsSinceSix" to game.rngState.rollsSinceSix,
            "stuckNeedExactTurns" to game.rngState.stuckNeedExactTurns,
            "directorCooldown" to game.rngState.directorCooldown,
            "quietBoardTurns" to game.rngState.quietBoardTurns,
            "lastUnlockedToken" to game.rngState.lastUnlockedToken,
            "totalMatchRolls" to game.rngState.totalMatchRolls,
            "playerRollCount" to game.rngState.playerRollCount,
            "rollsByUid" to game.rngState.playerRollCount,
            "sixCount" to game.rngState.sixCount,
            "sixCountByUid" to game.rngState.sixCount,
            "assistedCount" to game.rngState.assistedCount,
            "campedStarTurns" to game.rngState.campedStarTurns,
            "lastMajorCutRoll" to game.rngState.lastMajorCutRoll,
            "consecutiveInvalidTurns" to game.rngState.consecutiveInvalidTurns,
            "reshuffleAt" to game.rngState.reshuffleAt,
            "homeStretchStallTurns" to game.rngState.homeStretchStallTurns,
            "heat" to game.rngState.heat.toDouble(),
            "sharedPool" to game.rngState.sharedPool
        )
        val matchStatsWire = mapOf(
            "cutsMade" to game.matchStats.cutsMade,
            "timesCut" to game.matchStats.timesCut,
            "cutsByPair" to game.matchStats.cutsByPair,
            "sixesRolled" to game.matchStats.sixesRolled,
            "tripleSixBurns" to game.matchStats.tripleSixBurns,
            "safeStarLandings" to game.matchStats.safeStarLandings,
            "maxInvalidStreak" to game.matchStats.maxInvalidStreak,
            "wasTrailingBig" to game.matchStats.wasTrailingBig,
            "bountyCuts" to game.matchStats.bountyCuts,
            "powersUsed" to game.matchStats.powersUsed,
            "biggestComebackTiles" to game.matchStats.biggestComebackTiles
        )
        val rollHistoryWire = game.rollHistory
            .takeLast(LudoRollLogEntry.MAX_HISTORY_SIZE)
            .map { it.toRtdbMap() }
        return mapOf(
            "seq" to canonicalSeq,
            "actionSeq" to canonicalSeq,
            "matchId" to game.matchId,
            "turnSeat" to game.turnSeat,
            "currentTurnUid" to game.currentTurnUid,
            "phase" to game.phase.wire,
            "turnPhase" to game.phase.wire,
            "diceValue" to game.diceValue,
            "consecutiveSixes" to game.consecutiveSixes,
            "turnStartedAt" to if (useServerTurnTimestamp) ServerValue.TIMESTAMP else game.turnStartedAt,
            "turnExpiresAt" to if (useServerTurnTimestamp) 0L else game.turnExpiresAt,
            "tokens" to tokenWire,
            "lastAction" to lastActionWire,
            "lastRoll" to lastRollWire,
            "rngState" to rngStateWire,
            "matchStats" to matchStatsWire,
            "finishOrder" to game.finishOrder,
            "winners" to game.winners,
            "captures" to capturesWire,
            "sixes" to sixesWire,
            "lastConsumedOverrideId" to game.lastConsumedOverrideId,
            "pity" to game.pity,
            "recentRolls" to game.recentRolls,
            "rollHistory" to rollHistoryWire,
            "roomSeed" to game.roomSeed,
            "roundNumber" to game.roundNumber,
            "momentum" to game.momentum,
            "readyCard" to game.readyCard,
            "pendingTwinDice" to game.pendingTwinDice,
            "cutStreak" to game.cutStreak,
            "bountyCuts" to game.bountyCuts,
            "powersUsed" to game.powersUsed,
            "biggestComebackTiles" to game.biggestComebackTiles,
            "hotTileGlobalIdx" to game.hotTileGlobalIdx,
            "hotTileExpiresRound" to game.hotTileExpiresRound,
            "dramaBanner" to game.dramaBanner,
            "dramaBannerSeq" to game.dramaBannerSeq,
            "consecutiveNonSixTurns" to game.consecutiveNonSixTurns,
            "usedCardThisTurn" to game.usedCardThisTurn,
            "nudgeAppliedThisTurn" to game.nudgeAppliedThisTurn,
            "twinDiceActive" to game.twinDiceActive,
            "turnDurationMs" to game.turnDurationMs,
            "safeStarStayTurns" to game.safeStarStayTurns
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

    private fun parseMetaFromSnapshot(
        snap: DataSnapshot,
        fallbackCode: String = "",
        rulesSnap: DataSnapshot? = null
    ): LudoRoomMeta {
        val rawCode = snap.childString("roomCode", fallbackCode).trim().uppercase()
        val mode = LudoGameMode.fromWire(snap.childString("mode", LudoGameMode.CLASSIC.wire))
        val rawRulesMap = (rulesSnap?.value as? Map<*, *>)
            ?: (snap.child("rules").value as? Map<*, *>)
        val rules = LudoRulesConfig.fromRtdbMap(rawRulesMap, fallbackTokens = mode.tokensToWin)
        return LudoRoomMeta(
            roomCode = rawCode.ifBlank { fallbackCode.trim().uppercase() },
            hostUid = snap.childString("hostUid"),
            maxPlayers = snap.childInt("maxPlayers", 4).coerceIn(2, 6),
            status = LudoRoomStatus.fromWire(snap.childString("status", LudoRoomStatus.WAITING.wire)),
            createdAt = snap.childLong("createdAt", 0L),
            lastActivityAt = snap.childLong("lastActivityAt", 0L),
            closedAt = snap.childLong("closedAt", 0L),
            closedReason = snap.childString("closedReason", ""),
            allowCustomDiceForAll = snap.childBoolean("allowCustomDiceForAll", false),
            mode = mode,
            boardTheme = LudoBoardTheme.fromWire(snap.childString("boardTheme", LudoBoardTheme.ROYAL_CLASSIC.wire)),
            turnOrder = parseStringListFromAny(snap.child("turnOrder").value),
            hasCustomSeatOrder = snap.childBoolean("hasCustomSeatOrder", false),
            firstTurnMode = snap.childString("firstTurnMode", FirstTurnMode.RANDOM.wire),
            lastSeatChange = RoomSeatChangeEvent.fromSnapshot(snap.child("lastSeatChange")),
            rules = rules,
            roomSeed = snap.childLong("roomSeed", 0L)
        )
    }

    private fun parsePlayersFromSnapshot(snap: DataSnapshot): Map<String, LudoPlayer> {
        val out = LinkedHashMap<String, LudoPlayer>()
        for (child in snap.children) {
            val uid = child.childString("uid").ifBlank { child.key.orEmpty() }
            if (uid.isBlank()) continue
            val onlineFlag = child.childBoolean("online", false)
            val isOnlineFlag = if (child.hasChild("isOnline")) {
                child.childBoolean("isOnline", onlineFlag)
            } else {
                onlineFlag
            }
            out[uid] = LudoPlayer(
                uid = uid,
                username = child.childString("username"),
                displayName = child.childString("displayName"),
                photoUrl = child.childString("photoUrl"),
                seat = child.childInt("seat", 0).coerceIn(0, 5),
                ready = child.childBoolean("ready", true),
                online = onlineFlag || isOnlineFlag,
                isOnline = isOnlineFlag,
                lastSeen = child.childLong("lastSeen", 0L),
                status = child.childString("status", "ACTIVE").ifBlank { "ACTIVE" },
                removedByHost = child.childBoolean("removedByHost", false),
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
        val lastRollSnap = snap.child("lastRoll")
        val lastRoll = if (lastRollSnap.exists()) {
            LudoLastRoll(
                rollId = lastRollSnap.childLong("rollId", 0L),
                rollerUid = lastRollSnap.childString("rollerUid", ""),
                value = lastRollSnap.childInt("value", 0),
                timestamp = lastRollSnap.childLong("timestamp", 0L),
                isTripleSixBurn = lastRollSnap.childBoolean("isTripleSixBurn", false),
                flavorTag = lastRollSnap.childString("flavorTag", "")
            )
        } else {
            LudoLastRoll()
        }
        val rngSnap = snap.child("rngState")
        val rngState = if (rngSnap.exists()) {
            val parsedRollCount = parsePityMapFromAny(rngSnap.child("playerRollCount").value)
                .ifEmpty { parsePityMapFromAny(rngSnap.child("rollsByUid").value) }
            val parsedSixCount = parsePityMapFromAny(rngSnap.child("sixCount").value)
                .ifEmpty { parsePityMapFromAny(rngSnap.child("sixCountByUid").value) }
            LudoRngState(
                bags = parseUidIntListMapFromAny(rngSnap.child("bags").value, maxEntries = 24),
                recentRolls = parseUidIntListMapFromAny(rngSnap.child("recentRolls").value, maxEntries = LudoDiceRng.RECENT_HISTORY_LIMIT),
                rollsSinceSix = parsePityMapFromAny(rngSnap.child("rollsSinceSix").value),
                stuckNeedExactTurns = parsePityMapFromAny(rngSnap.child("stuckNeedExactTurns").value),
                directorCooldown = parsePityMapFromAny(rngSnap.child("directorCooldown").value),
                quietBoardTurns = rngSnap.childInt("quietBoardTurns", 0).coerceAtLeast(0),
                lastUnlockedToken = parsePityMapFromAny(rngSnap.child("lastUnlockedToken").value),
                totalMatchRolls = rngSnap.childInt("totalMatchRolls", 0).coerceAtLeast(0),
                playerRollCount = parsedRollCount,
                sixCount = parsedSixCount,
                assistedCount = parsePityMapFromAny(rngSnap.child("assistedCount").value),
                campedStarTurns = parsePityMapFromAny(rngSnap.child("campedStarTurns").value),
                lastMajorCutRoll = parsePityMapFromAny(rngSnap.child("lastMajorCutRoll").value),
                consecutiveInvalidTurns = parsePityMapFromAny(rngSnap.child("consecutiveInvalidTurns").value),
                reshuffleAt = parsePityMapFromAny(rngSnap.child("reshuffleAt").value),
                homeStretchStallTurns = parsePityMapFromAny(rngSnap.child("homeStretchStallTurns").value),
                heat = (rngSnap.child("heat").value as? Number)?.toFloat()?.coerceIn(0.05f, 1.0f) ?: 0.15f,
                sharedPool = parseIntListFromAny(rngSnap.child("sharedPool").value).filter { it in 1..6 }.take(LudoDiceRng.SHARED_POOL_SIZE)
            )
        } else {
            LudoRngState()
        }
        val statsSnap = snap.child("matchStats")
        val matchStats = if (statsSnap.exists()) {
            LudoMatchStats(
                cutsMade = parsePityMapFromAny(statsSnap.child("cutsMade").value),
                timesCut = parsePityMapFromAny(statsSnap.child("timesCut").value),
                cutsByPair = parsePityMapFromAny(statsSnap.child("cutsByPair").value),
                sixesRolled = parsePityMapFromAny(statsSnap.child("sixesRolled").value),
                tripleSixBurns = parsePityMapFromAny(statsSnap.child("tripleSixBurns").value),
                safeStarLandings = parsePityMapFromAny(statsSnap.child("safeStarLandings").value),
                maxInvalidStreak = parsePityMapFromAny(statsSnap.child("maxInvalidStreak").value),
                wasTrailingBig = parseBoolMapFromAny(statsSnap.child("wasTrailingBig").value),
                bountyCuts = parsePityMapFromAny(statsSnap.child("bountyCuts").value),
                powersUsed = parsePityMapFromAny(statsSnap.child("powersUsed").value),
                biggestComebackTiles = parsePityMapFromAny(statsSnap.child("biggestComebackTiles").value)
            )
        } else {
            LudoMatchStats()
        }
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
                    seat = reactionSnap.childInt("seat", 0).coerceIn(0, 5),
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
        val rawSeq = snap.childLong("seq", 0L)
        val rawActionSeq = snap.childLong("actionSeq", rawSeq)
        val canonicalSeq = maxOf(rawSeq, rawActionSeq)
        val rawPhase = snap.childString("phase", "").ifBlank {
            snap.childString("turnPhase", LudoGamePhase.ROLL.wire)
        }
        val turnStartedAt = snap.childLong("turnStartedAt", 0L)
        val rawTurnDurationMs = snap.childLong("turnDurationMs", LudoEngine.TURN_DURATION_MS)
            .takeIf { it > 0L } ?: LudoEngine.TURN_DURATION_MS
        val rawTurnExpiresAt = snap.childLong("turnExpiresAt", 0L)
        val effectiveExpiresAt = when {
            rawTurnExpiresAt > 0L -> rawTurnExpiresAt
            turnStartedAt > 0L -> turnStartedAt + rawTurnDurationMs
            else -> 0L
        }
        val rollHistoryRaw = snap.child("rollHistory").value
        val rollHistory: List<LudoRollLogEntry> = when (rollHistoryRaw) {
            is List<*> -> rollHistoryRaw.mapNotNull { LudoRollLogEntry.fromRtdbMap(it as? Map<*, *>) }
            is Map<*, *> -> rollHistoryRaw.entries
                .sortedBy { it.key?.toString()?.toIntOrNull() ?: Int.MAX_VALUE }
                .mapNotNull { LudoRollLogEntry.fromRtdbMap(it.value as? Map<*, *>) }
            else -> emptyList()
        }.takeLast(LudoRollLogEntry.MAX_HISTORY_SIZE)
        val readyCardMap = LinkedHashMap<String, String>()
        (snap.child("readyCard").value as? Map<*, *>)?.forEach { (k, v) ->
            val u = k?.toString()?.takeIf { it.isNotBlank() } ?: return@forEach
            val s = v?.toString()?.takeIf { it.isNotBlank() } ?: return@forEach
            readyCardMap[u] = s
        }
        return LudoGameState(
            seq = canonicalSeq,
            actionSeq = canonicalSeq,
            matchId = snap.childString("matchId", ""),
            turnSeat = snap.childInt("turnSeat", 0),
            currentTurnUid = snap.childString("currentTurnUid", ""),
            phase = LudoGamePhase.fromWire(rawPhase),
            diceValue = snap.childInt("diceValue", 0),
            consecutiveSixes = snap.childInt("consecutiveSixes", 0),
            turnStartedAt = turnStartedAt,
            turnExpiresAt = effectiveExpiresAt,
            tokens = tokens,
            lastAction = lastAction,
            lastRoll = lastRoll,
            rngState = rngState,
            matchStats = matchStats,
            finishOrder = finishOrder,
            winners = winners,
            captures = captures,
            sixes = sixes,
            lastConsumedOverrideId = snap.childString("lastConsumedOverrideId", ""),
            pity = pity,
            recentRolls = recentRolls,
            lastReaction = lastReaction,
            rollHistory = rollHistory,
            roomSeed = snap.childLong("roomSeed", 0L),
            roundNumber = snap.childInt("roundNumber", 1).coerceAtLeast(1),
            momentum = parsePityMapFromAny(snap.child("momentum").value),
            readyCard = readyCardMap,
            pendingTwinDice = parseIntListFromAny(snap.child("pendingTwinDice").value).filter { it in 1..6 }.take(2),
            cutStreak = parsePityMapFromAny(snap.child("cutStreak").value),
            bountyCuts = parsePityMapFromAny(snap.child("bountyCuts").value),
            powersUsed = parsePityMapFromAny(snap.child("powersUsed").value),
            biggestComebackTiles = parsePityMapFromAny(snap.child("biggestComebackTiles").value),
            hotTileGlobalIdx = snap.childInt("hotTileGlobalIdx", -1),
            hotTileExpiresRound = snap.childInt("hotTileExpiresRound", 0),
            dramaBanner = snap.childString("dramaBanner", ""),
            dramaBannerSeq = snap.childLong("dramaBannerSeq", 0L),
            consecutiveNonSixTurns = parsePityMapFromAny(snap.child("consecutiveNonSixTurns").value),
            usedCardThisTurn = snap.childBoolean("usedCardThisTurn", false),
            nudgeAppliedThisTurn = snap.childBoolean("nudgeAppliedThisTurn", false),
            twinDiceActive = snap.childBoolean("twinDiceActive", false),
            turnDurationMs = rawTurnDurationMs,
            safeStarStayTurns = parsePityMapFromAny(snap.child("safeStarStayTurns").value)
        )
    }

    private fun parseBoolMapFromAny(raw: Any?): Map<String, Boolean> {
        val out = LinkedHashMap<String, Boolean>()
        if (raw is Map<*, *>) {
            raw.forEach { (k, v) ->
                val key = k?.toString()?.takeIf { it.isNotBlank() } ?: return@forEach
                val flag = when (v) {
                    is Boolean -> v
                    is String -> v.equals("true", ignoreCase = true)
                    is Number -> v.toInt() != 0
                    else -> false
                }
                if (flag) out[key] = true
            }
        }
        return out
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

    private fun parseRecentRollsMapFromAny(raw: Any?): Map<String, List<Int>> =
        parseUidIntListMapFromAny(raw, maxEntries = LudoMathEngine.RECENT_ROLL_WINDOW)

    private fun parseUidIntListMapFromAny(raw: Any?, maxEntries: Int): Map<String, List<Int>> {
        val out = LinkedHashMap<String, List<Int>>()
        if (raw is Map<*, *>) {
            raw.forEach { (k, v) ->
                val uid = k?.toString()?.takeIf { it.isNotBlank() } ?: return@forEach
                val rolls = parseIntListFromAny(v)
                    .filter { it in 1..6 }
                    .takeLast(maxEntries)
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
                    if (seat in 0..5) {
                        out[seat] = parseFixedFourSteps(v)
                    }
                }
            }
            is List<*> -> {
                raw.forEachIndexed { idx, v ->
                    if (idx in 0..5 && v != null) {
                        out[idx] = parseFixedFourSteps(v)
                    }
                }
            }
        }
        fallbackSeats.forEach { seat ->
            if (seat in 0..5 && !out.containsKey(seat)) {
                out[seat] = List(LudoEngine.TOKENS_PER_SEAT) { LudoEngine.BASE_STEP }
            }
        }
        return out
    }

    private fun parseFixedFourSteps(raw: Any?): List<Int> {
        fun toStepInt(value: Any?): Int =
            (value as? Number)?.toInt()
                ?: value?.toString()?.trim()?.toIntOrNull()
                ?: LudoEngine.BASE_STEP

        val rawSize = when (raw) {
            is List<*> -> raw.size
            is Map<*, *> -> raw.keys.mapNotNull { it?.toString()?.trim()?.toIntOrNull() }.maxOrNull()?.plus(1) ?: 0
            else -> 0
        }
        val targetSize = if (rawSize == 2) 2 else LudoEngine.TOKENS_PER_SEAT
        val steps = MutableList(targetSize) { LudoEngine.BASE_STEP }

        when (raw) {
            is List<*> -> {
                raw.forEachIndexed { idx, value ->
                    if (idx in 0 until targetSize && value != null) {
                        steps[idx] = toStepInt(value)
                    }
                }
            }
            is Map<*, *> -> {
                raw.forEach { (k, value) ->
                    val idx = k?.toString()?.trim()?.toIntOrNull()
                    if (idx != null && idx in 0 until targetSize && value != null) {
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
        val stickerUrl = snap.childString("stickerUrl")
        val mediaUrl = snap.childString("mediaUrl").ifBlank { snap.childString("imageUrl") }
        val text = snap.childString("text").ifBlank { stickerUrl.ifBlank { mediaUrl } }
        if (text.isBlank()) return null
        val rawType = snap.childString("type")
        val resolvedType = when {
            rawType.isNotBlank() -> rawType
            stickerUrl.isNotBlank() || mediaUrl.isNotBlank() ||
                text.startsWith("sticker://") || text.startsWith("http://") || text.startsWith("https://") -> "sticker"
            else -> "text"
        }
        return LudoChatMessage(
            id = id,
            senderUid = snap.childString("senderUid"),
            senderName = snap.childString("senderName"),
            seat = snap.childInt("seat", 0),
            text = text,
            isQuickEmoji = snap.childBoolean("isQuickEmoji", false),
            type = resolvedType,
            stickerUrl = stickerUrl,
            mediaUrl = mediaUrl,
            replyToSender = snap.childString("replyToSender"),
            replyToPreview = snap.childString("replyToPreview"),
            ts = snap.childLong("ts", 0L)
        )
    }



    suspend fun sendSoundboardSting(
        roomCode: String,
        uid: String,
        username: String,
        stingKey: String,
        eventId: String = "${System.currentTimeMillis()}_${uid.take(6)}_$stingKey"
    ): Result<Unit> {
        val cleanCode = roomCode.trim().uppercase()
        if (cleanCode.isBlank() || uid.isBlank() || LudoSoundboardSting.fromKey(stingKey) == null) {
            return Result.failure(IllegalArgumentException("Invalid soundboard sting."))
        }
        return runCatching {
            val resolvedId = eventId.ifBlank { "${System.currentTimeMillis()}_${uid.take(6)}_$stingKey" }
            val payload = mapOf(
                "id" to resolvedId,
                "uid" to uid,
                "username" to username.ifBlank { "Player" },
                "stingKey" to stingKey,
                "timestamp" to ServerValue.TIMESTAMP
            )
            withTimeout(RTDB_OP_TIMEOUT_MS) {
                roomRef(cleanCode).child("soundboard").setValue(payload).await()
            }
        }.map { }
    }

    fun observeSoundboard(roomCode: String): Flow<LudoSoundboardEvent?> = callbackFlow {
        val cleanCode = roomCode.trim().uppercase()
        if (cleanCode.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val ref = roomRef(cleanCode).child("soundboard")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) {
                    trySend(null)
                    return
                }
                val stingKey = snapshot.childString("stingKey", "")
                val id = snapshot.childString("id", "")
                if (stingKey.isBlank() || id.isBlank()) {
                    trySend(null)
                    return
                }
                trySend(
                    LudoSoundboardEvent(
                        id = id,
                        uid = snapshot.childString("uid", ""),
                        username = snapshot.childString("username", ""),
                        stingKey = stingKey,
                        timestamp = snapshot.childLong("timestamp", 0L)
                    )
                )
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "observeSoundboard cancelled: ${error.message}")
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    suspend fun sendDirectLudoInvite(
        targetUid: String,
        roomCode: String,
        fromUid: String,
        fromName: String,
        mode: LudoGameMode = LudoGameMode.CLASSIC,
        boardTheme: LudoBoardTheme = LudoBoardTheme.ROYAL_CLASSIC
    ): Result<Unit> {
        val cleanTarget = targetUid.trim()
        val normalizedCode = roomCode.trim().uppercase()
        if (cleanTarget.isBlank() || normalizedCode.isBlank()) {
            return Result.failure(IllegalArgumentException("Missing recipient or room code."))
        }
        return runCatching {
            val inviteRef = requireDatabase()
                .getReference("ludoInvites")
                .child(cleanTarget)
                .push()
            val payload = mapOf(
                "roomCode" to normalizedCode,
                "fromUid" to fromUid,
                "fromName" to fromName.ifBlank { "Friend" },
                "mode" to mode.wire,
                "boardTheme" to boardTheme.wire,
                "timestamp" to ServerValue.TIMESTAMP,
                "status" to "pending"
            )
            withTimeout(RTDB_OP_TIMEOUT_MS) {
                inviteRef.setValue(payload).await()
            }
            com.example.data.PushDispatcher.notifyGameInvite(
                gameType = "ludo",
                roomCode = normalizedCode,
                senderId = fromUid,
                senderName = fromName.ifBlank { "Friend" },
                recipientUids = listOf(cleanTarget),
                preview = "Jump straight into Ludo room #$normalizedCode (${mode.wire})"
            )
        }.map { }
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
        private const val RTDB_OP_TIMEOUT_MS = 20_000L
    }
}
