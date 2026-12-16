package com.example.strikepitch

import android.util.Log
import com.example.data.AppAuditLogger
import com.example.data.FirebaseProvider
import com.example.data.commitSeat
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/**
 * Isolated Firebase Realtime Database repository for 2-player online **Strike Pitch** matches.
 *
 * Stores rooms under `dotsRooms/SP_{roomCode}` so they abide by the deployed `dotsRooms`
 * RTDB security rules without backend changes while remaining cleanly ignored by Dots & Boxes.
 */
class StrikePitchRepository {
    companion object {
        private const val TAG = "StrikePitchRepository"
        const val ROOT_ROOMS = "dotsRooms"
        const val KEY_PREFIX = "SP_"
        private const val WRITE_TIMEOUT_MS = 15_000L
        private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private val secureRandom = SecureRandom()

        fun normalizeCode(raw: String): String {
            val cleaned = raw.trim().uppercase()
            return if (cleaned.startsWith(KEY_PREFIX)) cleaned.removePrefix(KEY_PREFIX) else cleaned
        }

        fun roomKey(rawCode: String): String = "$KEY_PREFIX${normalizeCode(rawCode)}"
    }

    private fun rtdb(): FirebaseDatabase = FirebaseProvider.getRealtimeDatabase().getOrThrow()

    private fun generateRoomCode(): String = buildString(6) {
        repeat(6) { append(CODE_ALPHABET[secureRandom.nextInt(CODE_ALPHABET.length)]) }
    }

    private fun buildInitials(displayName: String, username: String): String {
        val raw = displayName.trim().ifBlank { username.trim() }.ifBlank { "P" }
        val parts = raw.split(" ").filter { it.isNotBlank() }
        return if (parts.size >= 2) {
            "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
        } else {
            raw.take(2).uppercase()
        }
    }

    fun ensureRealtimeConnected() {
        runCatching { rtdb().goOnline() }
    }

    suspend fun createRoom(
        hostUid: String,
        hostDisplayName: String,
        hostUsername: String,
        hostAvatarUrl: String,
        stadium: StrikePitchStadium,
        p1Club: StrikePitchClub,
        p2Club: StrikePitchClub,
        powerUpsEnabled: Boolean
    ): Result<String> {
        return try {
            val db = rtdb()
            db.goOnline()
            val nowMs = System.currentTimeMillis()
            val roomCode = generateRoomCode()
            val dbKey = roomKey(roomCode)
            val safeName = hostDisplayName.trim().ifBlank { hostUsername.trim().ifBlank { "Player" } }
            val handle = hostUsername.trim().ifBlank { safeName }
            val roomRef = db.reference.child(ROOT_ROOMS).child(dbKey)

            val payload = mapOf(
                "meta" to mapOf(
                    "roomCode" to roomCode,
                    "hostUid" to hostUid,
                    "status" to StrikePitchRoomStatus.WAITING.wire,
                    "stadium" to stadium.wire,
                    "p1Club" to p1Club.code,
                    "p2Club" to p2Club.code,
                    "powerUps" to powerUpsEnabled,
                    "maxPlayers" to 2,
                    "createdAt" to nowMs,
                    "lastActivityAt" to nowMs,
                    "closedReason" to ""
                ),
                "players" to mapOf(
                    hostUid to mapOf(
                        "uid" to hostUid,
                        "displayName" to safeName,
                        "username" to hostUsername.trim(),
                        "avatarUrl" to hostAvatarUrl.trim(),
                        "seatIndex" to 0,
                        "clubCode" to p1Club.code,
                        "initial" to buildInitials(safeName, hostUsername)
                    )
                ),
                "connected" to mapOf(hostUid to true),
                "game" to mapOf(
                    "matchSeq" to 1,
                    "rematchNonce" to 0L,
                    "state" to "",
                    "guestInput" to mapOf(
                        "x" to 360.0,
                        "y" to 260.0,
                        "a" to false,
                        "seq" to 0
                    )
                ),
                "chat" to mapOf(
                    "sys_$nowMs" to mapOf(
                        "senderUid" to "system",
                        "senderName" to "Morgan",
                        "text" to "@$handle created a Strike Pitch room (${p1Club.tag} · ${stadium.label})",
                        "stickerId" to "",
                        "isSystem" to true,
                        "timestamp" to nowMs
                    )
                )
            )
            withTimeout(WRITE_TIMEOUT_MS) {
                roomRef.setValue(payload).await()
            }
            attachPresence(roomCode, hostUid)

            AppAuditLogger.log(
                category = "STRIKE_PITCH",
                action = "STRIKE_PITCH_ROOM_CREATED",
                actorUid = hostUid,
                actorUsername = handle,
                summary = "Created Strike Pitch room #$roomCode (${stadium.label})",
                roomCode = roomCode,
                details = mapOf("p1Club" to p1Club.code, "p2Club" to p2Club.code, "powerUps" to powerUpsEnabled)
            )
            Result.success(roomCode)
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "Strike Pitch RTDB request timed out", e)
            Result.failure(IllegalStateException("Connection timed out. Please check your internet and try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "createRoom failed", e)
            Result.failure(e)
        }
    }

    suspend fun joinRoom(
        rawRoomCode: String,
        uid: String,
        displayName: String,
        username: String,
        avatarUrl: String,
        preferredClub: StrikePitchClub
    ): Result<String> {
        return try {
            val roomCode = normalizeCode(rawRoomCode)
            if (roomCode.length < 4) return Result.failure(IllegalArgumentException("Enter a valid room code."))

            val db = rtdb()
            db.goOnline()
            val roomRef = db.reference.child(ROOT_ROOMS).child(roomKey(roomCode))
            val snap = withTimeout(WRITE_TIMEOUT_MS) { roomRef.get().await() }
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("Strike Pitch room #$roomCode was not found."))
            }
            val room = parseRoom(snap, roomCode)
            if (room.meta.statusEnum == StrikePitchRoomStatus.CLOSED) {
                return Result.failure(IllegalStateException("Room #$roomCode has already closed."))
            }
            if (room.players.containsKey(uid)) {
                attachPresence(roomCode, uid)
                return Result.success(roomCode)
            }
            if (room.meta.statusEnum != StrikePitchRoomStatus.WAITING) {
                return Result.failure(IllegalStateException("Match #$roomCode has already started."))
            }
            if (room.players.size >= 2) {
                return Result.failure(IllegalStateException("Room #$roomCode is already full (2/2)."))
            }

            val p1Club = StrikePitchClub.fromCode(room.meta.p1Club)
            val resolvedGuestClub = if (preferredClub == p1Club) {
                StrikePitchClub.entries.first { it != p1Club }
            } else {
                preferredClub
            }

            val nowMs = System.currentTimeMillis()
            val safeName = displayName.trim().ifBlank { username.trim().ifBlank { "Player" } }
            val handle = username.trim().ifBlank { safeName }
            val msgId = "sys_${nowMs}_${UUID.randomUUID().toString().take(4)}"

            val updates = mapOf<String, Any?>(
                "players/$uid" to mapOf(
                    "uid" to uid,
                    "displayName" to safeName,
                    "username" to username.trim(),
                    "avatarUrl" to avatarUrl.trim(),
                    "seatIndex" to 1,
                    "clubCode" to resolvedGuestClub.code,
                    "initial" to buildInitials(safeName, username)
                ),
                "meta/p2Club" to resolvedGuestClub.code,
                "meta/lastActivityAt" to nowMs,
                "connected/$uid" to true,
                "chat/$msgId" to mapOf(
                    "senderUid" to "system",
                    "senderName" to "Morgan",
                    "text" to "@$handle joined (${resolvedGuestClub.tag})",
                    "stickerId" to "",
                    "isSystem" to true,
                    "timestamp" to nowMs
                )
            )
            withTimeout(WRITE_TIMEOUT_MS) {
                roomRef.commitSeat(snap, updates)
            }
            attachPresence(roomCode, uid)
            Result.success(roomCode)
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "Strike Pitch RTDB request timed out", e)
            Result.failure(IllegalStateException("Connection timed out. Please check your internet and try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "joinRoom failed", e)
            Result.failure(e)
        }
    }

    suspend fun startMatch(room: StrikePitchRoom, hostUid: String): Result<Unit> {
        return try {
            if (room.meta.hostUid != hostUid) {
                return Result.failure(IllegalStateException("Only the host can start kickoff."))
            }
            if (room.players.size < 2) {
                return Result.failure(IllegalStateException("Waiting for your opponent to join."))
            }
            val db = rtdb()
            db.goOnline()
            val nowMs = System.currentTimeMillis()
            val updates = mapOf<String, Any?>(
                "meta/status" to StrikePitchRoomStatus.PLAYING.wire,
                "meta/lastActivityAt" to nowMs,
                "game/matchSeq" to (room.matchSeq + 1)
            )
            withTimeout(WRITE_TIMEOUT_MS) {
                db.reference.child(ROOT_ROOMS).child(roomKey(room.meta.roomCode)).updateChildren(updates).await()
            }
            Result.success(Unit)
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "Strike Pitch RTDB request timed out", e)
            Result.failure(IllegalStateException("Connection timed out. Please check your internet and try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "startMatch failed", e)
            Result.failure(e)
        }
    }

    fun pushHostState(roomCode: String, json: String) {
        if (roomCode.isBlank() || json.isBlank()) return
        runCatching {
            val db = rtdb()
            db.goOnline()
            db.reference.child(ROOT_ROOMS).child(roomKey(roomCode)).child("game/state").setValue(json)
        }
    }

    fun pushGuestInput(roomCode: String, x: Double, y: Double, active: Boolean, seq: Int) {
        if (roomCode.isBlank()) return
        runCatching {
            val payload = mapOf(
                "x" to x,
                "y" to y,
                "a" to active,
                "seq" to seq
            )
            val db = rtdb()
            db.goOnline()
            db.reference.child(ROOT_ROOMS).child(roomKey(roomCode)).child("game/guestInput").setValue(payload)
        }
    }

    suspend fun requestRematch(roomCode: String): Result<Unit> {
        return try {
            val db = rtdb()
            db.goOnline()
            val updates = mapOf<String, Any?>(
                "game/rematchNonce" to System.currentTimeMillis(),
                "meta/lastActivityAt" to ServerValue.TIMESTAMP
            )
            withTimeout(WRITE_TIMEOUT_MS) {
                db.reference.child(ROOT_ROOMS).child(roomKey(roomCode)).updateChildren(updates).await()
            }
            Result.success(Unit)
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "Strike Pitch RTDB request timed out", e)
            Result.failure(IllegalStateException("Connection timed out. Please check your internet and try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendChat(
        roomCode: String,
        uid: String,
        senderName: String,
        text: String,
        stickerId: String = ""
    ): Result<Unit> {
        val cleanText = text.trim()
        val cleanSticker = stickerId.trim()
        if (cleanText.isBlank() && cleanSticker.isBlank()) return Result.success(Unit)
        return try {
            val db = rtdb()
            db.goOnline()
            val nowMs = System.currentTimeMillis()
            val msgId = "m_${nowMs}_${UUID.randomUUID().toString().take(5)}"
            val updates = mapOf<String, Any?>(
                "chat/$msgId" to mapOf(
                    "senderUid" to uid,
                    "senderName" to senderName.ifBlank { "Player" },
                    "text" to cleanText,
                    "stickerId" to cleanSticker,
                    "isSystem" to false,
                    "timestamp" to nowMs
                ),
                "meta/lastActivityAt" to nowMs
            )
            withTimeout(WRITE_TIMEOUT_MS) {
                db.reference.child(ROOT_ROOMS).child(roomKey(roomCode)).updateChildren(updates).await()
            }
            Result.success(Unit)
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "Strike Pitch RTDB request timed out", e)
            Result.failure(IllegalStateException("Connection timed out. Please check your internet and try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun leaveRoom(roomCode: String, uid: String, actorName: String) {
        if (roomCode.isBlank() || uid.isBlank()) return
        runCatching {
            val db = rtdb()
            db.goOnline()
            val roomRef = db.reference.child(ROOT_ROOMS).child(roomKey(roomCode))
            val snap = withTimeout(WRITE_TIMEOUT_MS) { roomRef.get().await() }
            if (!snap.exists()) return
            val room = parseRoom(snap, roomCode)
            val nowMs = System.currentTimeMillis()
            val updates = mutableMapOf<String, Any?>(
                "connected/$uid" to false,
                "meta/lastActivityAt" to nowMs
            )
            if (room.meta.statusEnum == StrikePitchRoomStatus.WAITING && room.meta.hostUid != uid) {
                updates["players/$uid"] = null
                updates["chat/sys_${nowMs}_${UUID.randomUUID().toString().take(4)}"] = mapOf(
                    "senderUid" to "system",
                    "senderName" to "Morgan",
                    "text" to "${actorName.ifBlank { "Player" }} left the room",
                    "stickerId" to "",
                    "isSystem" to true,
                    "timestamp" to nowMs
                )
            } else {
                updates["meta/status"] = StrikePitchRoomStatus.CLOSED.wire
                updates["meta/closedReason"] = "${actorName.ifBlank { "Player" }} left the Strike Pitch match."
            }
            withTimeout(WRITE_TIMEOUT_MS) {
                roomRef.updateChildren(updates).await()
            }
        }
    }

    fun attachPresence(roomCode: String, uid: String) {
        if (roomCode.isBlank() || uid.isBlank()) return
        runCatching {
            val db = rtdb()
            db.goOnline()
            val connRef = db.reference.child(ROOT_ROOMS).child(roomKey(roomCode)).child("connected").child(uid)
            connRef.onDisconnect().setValue(false)
            connRef.setValue(true)
        }
    }

    fun observeConnected(): Flow<Boolean> = callbackFlow {
        val ref = runCatching { rtdb().getReference(".info/connected") }.getOrNull()
        if (ref == null) {
            trySend(true)
            close()
            return@callbackFlow
        }
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(snapshot.getValue(Boolean::class.java) ?: false)
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(false)
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { runCatching { ref.removeEventListener(listener) } }
    }

    fun observeRoom(rawCode: String): Flow<StrikePitchRoom?> = callbackFlow {
        val roomCode = normalizeCode(rawCode)
        val ref = runCatching { rtdb().reference.child(ROOT_ROOMS).child(roomKey(roomCode)) }.getOrNull()
        if (ref == null) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) {
                    trySend(null)
                } else {
                    trySend(parseRoom(snapshot, roomCode))
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "observeRoom($roomCode) cancelled: ${error.message}")
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { runCatching { ref.removeEventListener(listener) } }
    }

    fun observeHostState(rawCode: String): Flow<String> = callbackFlow {
        val roomCode = normalizeCode(rawCode)
        val ref = runCatching { rtdb().reference.child(ROOT_ROOMS).child(roomKey(roomCode)).child("game/state") }.getOrNull()
        if (ref == null) {
            close()
            return@callbackFlow
        }
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val json = snapshot.getValue(String::class.java).orEmpty()
                if (json.isNotBlank()) trySend(json)
            }

            override fun onCancelled(error: DatabaseError) = Unit
        }
        ref.addValueEventListener(listener)
        awaitClose { runCatching { ref.removeEventListener(listener) } }
    }

    fun observeGuestInput(rawCode: String): Flow<StrikePitchGuestInput> = callbackFlow {
        val roomCode = normalizeCode(rawCode)
        val ref = runCatching { rtdb().reference.child(ROOT_ROOMS).child(roomKey(roomCode)).child("game/guestInput") }.getOrNull()
        if (ref == null) {
            close()
            return@callbackFlow
        }
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) return
                val x = (snapshot.child("x").value as? Number)?.toDouble() ?: 360.0
                val y = (snapshot.child("y").value as? Number)?.toDouble() ?: 260.0
                val active = snapshot.child("a").value as? Boolean ?: false
                val seq = (snapshot.child("seq").value as? Number)?.toInt() ?: 0
                trySend(StrikePitchGuestInput(x = x, y = y, active = active, seq = seq))
            }

            override fun onCancelled(error: DatabaseError) = Unit
        }
        ref.addValueEventListener(listener)
        awaitClose { runCatching { ref.removeEventListener(listener) } }
    }

    fun observeRematchNonce(rawCode: String): Flow<Long> = callbackFlow {
        val roomCode = normalizeCode(rawCode)
        val ref = runCatching { rtdb().reference.child(ROOT_ROOMS).child(roomKey(roomCode)).child("game/rematchNonce") }.getOrNull()
        if (ref == null) {
            close()
            return@callbackFlow
        }
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val nonce = (snapshot.value as? Number)?.toLong() ?: 0L
                trySend(nonce)
            }

            override fun onCancelled(error: DatabaseError) = Unit
        }
        ref.addValueEventListener(listener)
        awaitClose { runCatching { ref.removeEventListener(listener) } }
    }

    private fun parseRoom(snapshot: DataSnapshot, fallbackCode: String): StrikePitchRoom {
        val metaSnap = snapshot.child("meta")
        val meta = StrikePitchRoomMeta(
            roomCode = (metaSnap.child("roomCode").value as? String)?.ifBlank { fallbackCode } ?: fallbackCode,
            hostUid = metaSnap.child("hostUid").value as? String ?: "",
            status = metaSnap.child("status").value as? String ?: StrikePitchRoomStatus.WAITING.wire,
            stadium = metaSnap.child("stadium").value as? String ?: StrikePitchStadium.CHAMPIONS.wire,
            p1Club = metaSnap.child("p1Club").value as? String ?: StrikePitchClub.REAL_MADRID.code,
            p2Club = metaSnap.child("p2Club").value as? String ?: StrikePitchClub.BARCELONA.code,
            powerUps = metaSnap.child("powerUps").value as? Boolean ?: true,
            maxPlayers = (metaSnap.child("maxPlayers").value as? Number)?.toInt() ?: 2,
            createdAt = (metaSnap.child("createdAt").value as? Number)?.toLong() ?: 0L,
            lastActivityAt = (metaSnap.child("lastActivityAt").value as? Number)?.toLong() ?: 0L,
            closedReason = metaSnap.child("closedReason").value as? String ?: ""
        )

        val players = linkedMapOf<String, StrikePitchPlayer>()
        for (pSnap in snapshot.child("players").children) {
            val pUid = pSnap.key ?: continue
            players[pUid] = StrikePitchPlayer(
                uid = pUid,
                displayName = pSnap.child("displayName").value as? String ?: "",
                username = pSnap.child("username").value as? String ?: "",
                avatarUrl = pSnap.child("avatarUrl").value as? String ?: "",
                seatIndex = (pSnap.child("seatIndex").value as? Number)?.toInt() ?: 0,
                clubCode = pSnap.child("clubCode").value as? String ?: StrikePitchClub.REAL_MADRID.code,
                initial = pSnap.child("initial").value as? String ?: "P"
            )
        }

        val connected = snapshot.child("connected").children.mapNotNull { cSnap ->
            val key = cSnap.key ?: return@mapNotNull null
            key to (cSnap.value as? Boolean ?: false)
        }.toMap()

        val chat = snapshot.child("chat").children.mapNotNull { cSnap ->
            val id = cSnap.key ?: return@mapNotNull null
            StrikePitchChatMessage(
                id = id,
                senderUid = cSnap.child("senderUid").value as? String ?: "",
                senderName = cSnap.child("senderName").value as? String ?: "",
                text = cSnap.child("text").value as? String ?: "",
                stickerId = cSnap.child("stickerId").value as? String ?: "",
                isSystem = cSnap.child("isSystem").value as? Boolean ?: false,
                timestamp = (cSnap.child("timestamp").value as? Number)?.toLong() ?: 0L
            )
        }.sortedBy { it.timestamp }

        val matchSeq = (snapshot.child("game/matchSeq").value as? Number)?.toInt() ?: 1
        val rematchNonce = (snapshot.child("game/rematchNonce").value as? Number)?.toLong() ?: 0L

        return StrikePitchRoom(
            meta = meta,
            players = players,
            connected = connected,
            chat = chat,
            matchSeq = matchSeq,
            rematchNonce = rematchNonce
        )
    }
}
