package com.example.strikepitch

import android.util.Log
import com.example.data.AppAuditLogger
import com.example.data.FirebaseProvider
import com.example.data.MAX_ROOM_CHAT_MESSAGES
import com.example.data.commitSeat
import com.example.data.pruneRoomChat
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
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
 * Firebase Realtime Database repository for 2-player online **Strike Pitch** matches.
 *
 * Stores rooms under `dotsRooms/SP_{roomCode}` and invites under `dotsInvites/{targetUid}`
 * (tagged `gameType = "STRIKE"`) so they abide by deployed RTDB security rules cleanly.
 */
class StrikePitchRepository {
    companion object {
        private const val TAG = "StrikePitchRepository"
        const val ROOT_ROOMS = "dotsRooms"
        const val ROOT_INVITES = "dotsInvites"
        const val KEY_PREFIX = "SP_"
        private const val WRITE_TIMEOUT_MS = 15_000L
        private const val CODE_ALPHABET = "0123456789"
        private val secureRandom = SecureRandom()

        fun normalizeCode(raw: String): String {
            val cleaned = raw.trim().uppercase()
            val stripped = if (cleaned.startsWith(KEY_PREFIX)) cleaned.removePrefix(KEY_PREFIX) else cleaned
            return stripped.filter { it.isDigit() }.take(4)
        }

        fun roomKey(rawCode: String): String = "$KEY_PREFIX${normalizeCode(rawCode)}"
    }

    private fun rtdb(): FirebaseDatabase = FirebaseProvider.getRealtimeDatabase().getOrThrow()

    private fun generateRoomCode(): String = buildString(4) {
        repeat(4) { append(CODE_ALPHABET[secureRandom.nextInt(CODE_ALPHABET.length)]) }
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
        matchFormat: StrikePitchMatchFormat,
        p1Club: StrikePitchClub,
        p2Club: StrikePitchClub,
        p1Kit: StrikePitchKitStyle,
        p2Kit: StrikePitchKitStyle,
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
                    "matchFormat" to matchFormat.wire,
                    "p1Club" to p1Club.code,
                    "p2Club" to p2Club.code,
                    "p1CustomTag" to p1Kit.tag,
                    "p1PrimaryHex" to p1Kit.primaryHex,
                    "p1SecondaryHex" to p1Kit.secondaryHex,
                    "p2CustomTag" to p2Kit.tag,
                    "p2PrimaryHex" to p2Kit.primaryHex,
                    "p2SecondaryHex" to p2Kit.secondaryHex,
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
                        "customTag" to p1Kit.tag,
                        "primaryHex" to p1Kit.primaryHex,
                        "secondaryHex" to p1Kit.secondaryHex,
                        "initial" to buildInitials(safeName, hostUsername)
                    )
                ),
                "connected" to mapOf(hostUid to true),
                "game" to mapOf(
                    "matchSeq" to 1,
                    "rematchNonce" to 0L,
                    "state" to "",
                    "guestInput" to mapOf(
                        "x" to 180.0,
                        "y" to 100.0,
                        "a" to false,
                        "dn" to 0,
                        "seq" to 0,
                        "ts" to nowMs
                    )
                ),
                "chat" to mapOf(
                    "sys_$nowMs" to mapOf(
                        "senderUid" to "system",
                        "senderName" to "Morgan",
                        "text" to "@$handle created a Strike Pitch room (${p1Kit.tag} · ${matchFormat.shortBadge} · ${stadium.label})",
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
                summary = "Created Strike Pitch room #$roomCode (${matchFormat.shortBadge} · ${stadium.label})",
                roomCode = roomCode,
                details = mapOf(
                    "p1Club" to p1Kit.tag,
                    "p2Club" to p2Kit.tag,
                    "format" to matchFormat.wire,
                    "powerUps" to powerUpsEnabled
                )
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
        preferredClub: StrikePitchClub,
        preferredKit: StrikePitchKitStyle? = null
    ): Result<String> {
        return try {
            val roomCode = normalizeCode(rawRoomCode)
            if (roomCode.length != 4) return Result.failure(IllegalArgumentException("Enter a valid 4-digit room code."))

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

            // Preserve the Guest's chosen kit cleanly without silent overrides
            val guestKit = preferredKit ?: StrikePitchKitStyle.fromClub(preferredClub)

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
                    "clubCode" to preferredClub.code,
                    "customTag" to guestKit.tag,
                    "primaryHex" to guestKit.primaryHex,
                    "secondaryHex" to guestKit.secondaryHex,
                    "initial" to buildInitials(safeName, username)
                ),
                "meta/p2Club" to preferredClub.code,
                "meta/p2CustomTag" to guestKit.tag,
                "meta/p2PrimaryHex" to guestKit.primaryHex,
                "meta/p2SecondaryHex" to guestKit.secondaryHex,
                "meta/lastActivityAt" to nowMs,
                "connected/$uid" to true,
                "chat/$msgId" to mapOf(
                    "senderUid" to "system",
                    "senderName" to "Morgan",
                    "text" to "@$handle joined (${guestKit.tag})",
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

    /**
     * Allows Host or Guest to switch their Club / Custom Kit right inside the Waiting Room.
     */
    suspend fun updatePlayerClubKit(
        room: StrikePitchRoom,
        uid: String,
        club: StrikePitchClub,
        kit: StrikePitchKitStyle = StrikePitchKitStyle.fromClub(club)
    ): Result<Unit> {
        val roomCode = room.meta.roomCode
        if (roomCode.isBlank() || uid.isBlank()) return Result.failure(IllegalArgumentException("Invalid room"))
        val isHost = room.meta.hostUid == uid
        val prefix = if (isHost) "p1" else "p2"
        val updates = mapOf<String, Any?>(
            "players/$uid/clubCode" to club.code,
            "players/$uid/customTag" to kit.tag,
            "players/$uid/primaryHex" to kit.primaryHex,
            "players/$uid/secondaryHex" to kit.secondaryHex,
            "meta/${prefix}Club" to club.code,
            "meta/${prefix}CustomTag" to kit.tag,
            "meta/${prefix}PrimaryHex" to kit.primaryHex,
            "meta/${prefix}SecondaryHex" to kit.secondaryHex,
            "meta/lastActivityAt" to System.currentTimeMillis()
        )
        return runCatching {
            withTimeout(WRITE_TIMEOUT_MS) {
                rtdb().reference.child(ROOT_ROOMS).child(roomKey(roomCode)).updateChildren(updates).await()
            }
        }.map { Unit }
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
                "game/matchSeq" to (room.matchSeq + 1),
                "game/state" to "",
                "game/result" to null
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

    suspend fun finishMatch(
        roomCode: String,
        winnerUid: String,
        p1Score: Int,
        p2Score: Int,
        p1Shots: Int,
        p2Shots: Int,
        p1Saves: Int,
        p2Saves: Int,
        finishReason: String
    ): Result<Unit> {
        if (roomCode.isBlank()) return Result.success(Unit)
        return runCatching {
            val nowMs = System.currentTimeMillis()
            val updates = mapOf<String, Any?>(
                "meta/status" to StrikePitchRoomStatus.FINISHED.wire,
                "meta/lastActivityAt" to nowMs,
                "game/result/winnerUid" to winnerUid,
                "game/result/p1Score" to p1Score,
                "game/result/p2Score" to p2Score,
                "game/result/p1Shots" to p1Shots,
                "game/result/p2Shots" to p2Shots,
                "game/result/p1Saves" to p1Saves,
                "game/result/p2Saves" to p2Saves,
                "game/result/finishReason" to finishReason
            )
            withTimeout(WRITE_TIMEOUT_MS) {
                rtdb().reference.child(ROOT_ROOMS).child(roomKey(roomCode)).updateChildren(updates).await()
            }
            Unit
        }
    }

    fun pushHostState(roomCode: String, wireState: String) {
        if (roomCode.isBlank() || wireState.isBlank()) return
        runCatching {
            val db = rtdb()
            db.goOnline()
            db.reference.child(ROOT_ROOMS).child(roomKey(roomCode)).child("game/state").setValue(wireState)
        }
    }

    fun pushGuestInput(
        roomCode: String,
        x: Float,
        y: Float,
        active: Boolean,
        dashNonce: Int,
        seq: Int
    ) {
        if (roomCode.isBlank()) return
        runCatching {
            val payload = mapOf(
                "x" to x.toDouble(),
                "y" to y.toDouble(),
                "a" to active,
                "dn" to dashNonce,
                "seq" to seq,
                "ts" to System.currentTimeMillis()
            )
            val db = rtdb()
            db.goOnline()
            db.reference.child(ROOT_ROOMS).child(roomKey(roomCode)).child("game/guestInput").setValue(payload)
        }
    }

    /**
     * Symmetric Host/Guest rematch vote. When both players are ready (2/2), starts the new match cleanly.
     */
    suspend fun requestRematch(room: StrikePitchRoom, uid: String): Result<Unit> {
        val roomCode = room.meta.roomCode
        if (roomCode.isBlank() || uid.isBlank()) return Result.failure(IllegalArgumentException("Invalid room"))
        return try {
            val db = rtdb()
            db.goOnline()
            val nowMs = System.currentTimeMillis()
            val readyMap = room.result.rematchReady.toMutableMap()
            readyMap[uid] = true
            val allReady = room.players.keys.isNotEmpty() && room.players.keys.all { readyMap[it] == true }

            val updates = mutableMapOf<String, Any?>(
                "game/result/rematchReady/$uid" to true,
                "game/rematchNonce" to nowMs,
                "meta/lastActivityAt" to nowMs
            )
            if (allReady) {
                val msgId = "sys_${nowMs}_${UUID.randomUUID().toString().take(4)}"
                updates["meta/status"] = StrikePitchRoomStatus.PLAYING.wire
                updates["game/matchSeq"] = room.matchSeq + 1
                updates["game/state"] = ""
                updates["game/result"] = null
                updates["chat/$msgId"] = mapOf(
                    "senderUid" to "system",
                    "senderName" to "Morgan",
                    "text" to "🔄 Rematch kickoff!",
                    "stickerId" to "",
                    "isSystem" to true,
                    "timestamp" to nowMs
                )
            }
            withTimeout(WRITE_TIMEOUT_MS) {
                db.reference.child(ROOT_ROOMS).child(roomKey(roomCode)).updateChildren(updates).await()
            }
            Result.success(Unit)
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "Strike Pitch RTDB rematch timed out", e)
            Result.failure(IllegalStateException("Connection timed out. Please check your internet and try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendReaction(roomCode: String, uid: String, emoji: String): Result<Unit> {
        if (roomCode.isBlank() || uid.isBlank() || emoji.isBlank()) return Result.success(Unit)
        return runCatching {
            val nowMs = System.currentTimeMillis()
            val payload = mapOf(
                "emoji" to emoji,
                "timestamp" to nowMs
            )
            rtdb().reference.child(ROOT_ROOMS).child(roomKey(roomCode))
                .child("reactions").child(uid).setValue(payload).await()
            Unit
        }
    }

    suspend fun sendDirectInvite(
        roomCode: String,
        fromUid: String,
        fromName: String,
        targetUid: String,
        stadium: StrikePitchStadium
    ): Result<Unit> {
        val cleanTarget = targetUid.trim()
        val cleanCode = normalizeCode(roomCode)
        if (cleanTarget.isBlank() || cleanCode.isBlank() || fromUid.isBlank() || cleanTarget == fromUid) {
            return Result.success(Unit)
        }
        return runCatching {
            val nowMs = System.currentTimeMillis()
            val inviteId = "sp_${cleanCode}_${nowMs}_${UUID.randomUUID().toString().take(4)}"
            val payload = mapOf(
                "gameType" to "STRIKE",
                "roomCode" to cleanCode,
                "fromUid" to fromUid,
                "fromName" to fromName.ifBlank { "Friend" },
                "stadium" to stadium.wire,
                "timestamp" to nowMs
            )
            rtdb().reference.child(ROOT_INVITES).child(cleanTarget).child(inviteId).setValue(payload).await()
            Unit
        }
    }

    suspend fun sendChat(
        roomCode: String,
        uid: String,
        senderName: String,
        text: String,
        stickerId: String = ""
    ): Result<Unit> {
        val rawText = text.trim()
        val isUrlText = rawText.startsWith("http://") || rawText.startsWith("https://")
        val cleanText = rawText.take(if (isUrlText) 600 else 240)
        val cleanSticker = stickerId.trim().take(600)
        if (cleanText.isBlank() && cleanSticker.isBlank()) return Result.success(Unit)
        return try {
            val db = rtdb()
            db.goOnline()
            val nowMs = System.currentTimeMillis()
            val msgId = "m_${nowMs}_${UUID.randomUUID().toString().take(5)}"
            val roomRef = db.reference.child(ROOT_ROOMS).child(roomKey(roomCode))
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
                roomRef.updateChildren(updates).await()
            }
            pruneRoomChat(roomRef.child("chat"))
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
                val raw = snapshot.getValue(String::class.java).orEmpty()
                if (raw.isNotBlank()) trySend(raw)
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
                val x = (snapshot.child("x").value as? Number)?.toFloat() ?: 180f
                val y = (snapshot.child("y").value as? Number)?.toFloat() ?: 100f
                val active = snapshot.child("a").value as? Boolean ?: false
                val dashNonce = (snapshot.child("dn").value as? Number)?.toInt() ?: 0
                val seq = (snapshot.child("seq").value as? Number)?.toInt() ?: 0
                val ts = (snapshot.child("ts").value as? Number)?.toLong() ?: 0L
                trySend(
                    StrikePitchGuestInput(
                        x = x,
                        y = y,
                        active = active,
                        dashNonce = dashNonce,
                        seq = seq,
                        sentAtMs = ts
                    )
                )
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
            matchFormat = metaSnap.child("matchFormat").value as? String ?: StrikePitchMatchFormat.FIRST_TO_5.wire,
            p1Club = metaSnap.child("p1Club").value as? String ?: StrikePitchClub.REAL_MADRID.code,
            p2Club = metaSnap.child("p2Club").value as? String ?: StrikePitchClub.BARCELONA.code,
            p1CustomTag = metaSnap.child("p1CustomTag").value as? String ?: "",
            p1PrimaryHex = (metaSnap.child("p1PrimaryHex").value as? Number)?.toLong() ?: 0L,
            p1SecondaryHex = (metaSnap.child("p1SecondaryHex").value as? Number)?.toLong() ?: 0L,
            p2CustomTag = metaSnap.child("p2CustomTag").value as? String ?: "",
            p2PrimaryHex = (metaSnap.child("p2PrimaryHex").value as? Number)?.toLong() ?: 0L,
            p2SecondaryHex = (metaSnap.child("p2SecondaryHex").value as? Number)?.toLong() ?: 0L,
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
                customTag = pSnap.child("customTag").value as? String ?: "",
                primaryHex = (pSnap.child("primaryHex").value as? Number)?.toLong() ?: 0L,
                secondaryHex = (pSnap.child("secondaryHex").value as? Number)?.toLong() ?: 0L,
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
        }.sortedBy { it.timestamp }.takeLast(MAX_ROOM_CHAT_MESSAGES)

        val reactions = linkedMapOf<String, StrikePitchReaction>()
        for (rSnap in snapshot.child("reactions").children) {
            val uid = rSnap.key ?: continue
            val emoji = rSnap.child("emoji").value as? String ?: continue
            val ts = (rSnap.child("timestamp").value as? Number)?.toLong() ?: 0L
            reactions[uid] = StrikePitchReaction(uid = uid, emoji = emoji, timestamp = ts)
        }

        val resultSnap = snapshot.child("game/result")
        val rematchReady = linkedMapOf<String, Boolean>()
        for (rChild in resultSnap.child("rematchReady").children) {
            val k = rChild.key ?: continue
            rematchReady[k] = rChild.value == true
        }
        val result = StrikePitchMatchResult(
            winnerUid = resultSnap.child("winnerUid").value as? String ?: "",
            p1Score = (resultSnap.child("p1Score").value as? Number)?.toInt() ?: 0,
            p2Score = (resultSnap.child("p2Score").value as? Number)?.toInt() ?: 0,
            p1Shots = (resultSnap.child("p1Shots").value as? Number)?.toInt() ?: 0,
            p2Shots = (resultSnap.child("p2Shots").value as? Number)?.toInt() ?: 0,
            p1Saves = (resultSnap.child("p1Saves").value as? Number)?.toInt() ?: 0,
            p2Saves = (resultSnap.child("p2Saves").value as? Number)?.toInt() ?: 0,
            finishReason = resultSnap.child("finishReason").value as? String ?: "",
            rematchReady = rematchReady
        )

        val matchSeq = (snapshot.child("game/matchSeq").value as? Number)?.toInt() ?: 1
        val rematchNonce = (snapshot.child("game/rematchNonce").value as? Number)?.toLong() ?: 0L

        return StrikePitchRoom(
            meta = meta,
            players = players,
            connected = connected,
            chat = chat,
            reactions = reactions,
            matchSeq = matchSeq,
            rematchNonce = rematchNonce,
            result = result
        )
    }
}
