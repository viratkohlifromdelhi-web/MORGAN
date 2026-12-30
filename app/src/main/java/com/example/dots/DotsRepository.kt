package com.example.dots

import com.example.data.MAX_ROOM_CHAT_MESSAGES
import com.example.data.RoomTxOutcome
import com.example.data.applyPathUpdates
import com.example.data.commitRoomTransactionWithRetry
import com.example.data.commitSeat
import com.example.data.pruneRoomChat

import android.util.Log
import com.example.data.AppAuditLogger
import com.example.data.FirebaseProvider
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.MutableData
import com.google.firebase.database.ValueEventListener
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Isolated Firebase Realtime Database repository for friends-only 2–4 player **Dots & Boxes**
 * (`dotsRooms/{roomCode}` and `dotsInvites/{targetUid}`).
 */
class DotsRepository {
    companion object {
        private const val TAG = "DotsRepository"
        const val ROOT_ROOMS = "dotsRooms"
        const val ROOT_INVITES = "dotsInvites"
        const val TURN_DURATION_MS = 45_000L
        private const val CODE_ALPHABET = "0123456789"
        private const val OPEN_ROOM_STALE_MS = 45 * 60_000L
        private val secureRandom = SecureRandom()
    }

    private var activePresenceConnectedRef: DatabaseReference? = null
    private var activePresenceListener: ValueEventListener? = null
    private var activePresenceNodeRef: DatabaseReference? = null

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

    suspend fun createRoom(
        hostUid: String,
        hostDisplayName: String,
        hostUsername: String,
        hostAvatarUrl: String,
        gridSize: DotsGridSize,
        boardTheme: DotsBoardTheme,
        maxPlayers: Int
    ): Result<String> {
        return try {
            val db = rtdb()
            val nowMs = System.currentTimeMillis()
            val roomCode = generateRoomCode()
            val clampedMax = maxPlayers.coerceIn(2, 4)
            val safeName = hostDisplayName.trim().ifBlank { hostUsername.trim().ifBlank { "Player" } }
            val handle = hostUsername.trim().ifBlank { safeName }
            val roomRef = db.reference.child(ROOT_ROOMS).child(roomCode)

            val payload = mapOf(
                "meta" to mapOf(
                    "roomCode" to roomCode,
                    "hostUid" to hostUid,
                    "status" to DotsRoomStatus.WAITING.wire,
                    "gridSize" to gridSize.wire,
                    "boardTheme" to boardTheme.wire,
                    "maxPlayers" to clampedMax,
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
                        "colorHex" to DOTS_SEAT_HEX_PALETTE[0],
                        "initial" to buildInitials(safeName, hostUsername)
                    )
                ),
                "connected" to mapOf(hostUid to true),
                "game" to mapOf(
                    "phase" to DotsRoomStatus.WAITING.wire,
                    "currentTurnUid" to hostUid,
                    "moveSeq" to 0,
                    "edges" to emptyMap<String, String>(),
                    "boxes" to emptyMap<String, String>(),
                    "scores" to mapOf(hostUid to 0),
                    "lastEdgeKey" to "",
                    "lastMoveUid" to "",
                    "lastClaimedBoxes" to emptyList<String>(),
                    "currentChainCount" to 0,
                    "turnStartedAt" to 0L,
                    "turnExpiresAt" to 0L,
                    "winnerUids" to emptyList<String>(),
                    "rematchReady" to emptyMap<String, Boolean>(),
                    "roundNumber" to 1
                ),
                "chat" to mapOf(
                    "sys_${nowMs}" to mapOf(
                        "senderUid" to "system",
                        "senderName" to "Morgan",
                        "text" to "@$handle created the room (${gridSize.label})",
                        "stickerId" to "",
                        "isSystem" to true,
                        "timestamp" to nowMs
                    )
                )
            )
            roomRef.setValue(payload).await()
            attachPresence(roomCode, hostUid)

            AppAuditLogger.log(
                category = AppAuditLogger.CAT_DOTS,
                action = "DOTS_ROOM_CREATED",
                actorUid = hostUid,
                actorUsername = handle,
                summary = "Created Dots & Boxes room #$roomCode (${gridSize.label}, ${clampedMax}P)",
                roomCode = roomCode,
                details = mapOf(
                    "gridSize" to gridSize.wire,
                    "maxPlayers" to clampedMax,
                    "boardTheme" to boardTheme.wire
                )
            )
            Result.success(roomCode)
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
        avatarUrl: String
    ): Result<String> {
        return try {
            val roomCode = rawRoomCode.filter { it.isDigit() }.take(4)
            if (roomCode.length != 4) return Result.failure(IllegalArgumentException("Enter a valid 4-digit room code."))

            val db = rtdb()
            val roomRef = db.reference.child(ROOT_ROOMS).child(roomCode)
            val snap = roomRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("Dots & Boxes room #$roomCode was not found."))
            }
            val room = parseRoom(snap, roomCode)
            if (room.meta.statusEnum == DotsRoomStatus.CLOSED) {
                return Result.failure(IllegalStateException("Room #$roomCode has already closed."))
            }
            if (room.players.containsKey(uid)) {
                attachPresence(roomCode, uid)
                return Result.success(roomCode)
            }
            if (room.meta.statusEnum != DotsRoomStatus.WAITING) {
                return Result.failure(IllegalStateException("Room #$roomCode has already started."))
            }
            if (room.players.size >= room.meta.maxPlayers) {
                return Result.failure(IllegalStateException("Room #$roomCode is already full."))
            }

            val takenSeats = room.players.values.map { it.seatIndex }.toSet()
            val openSeat = (0 until room.meta.maxPlayers).firstOrNull { it !in takenSeats }
                ?: return Result.failure(IllegalStateException("No open seats available."))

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
                    "seatIndex" to openSeat,
                    "colorHex" to DOTS_SEAT_HEX_PALETTE[openSeat % DOTS_SEAT_HEX_PALETTE.size],
                    "initial" to buildInitials(safeName, username)
                ),
                "connected/$uid" to true,
                "game/scores/$uid" to 0,
                "meta/lastActivityAt" to nowMs,
                "chat/$msgId" to mapOf(
                    "senderUid" to "system",
                    "senderName" to "Morgan",
                    "text" to "@$handle joined the room",
                    "stickerId" to "",
                    "isSystem" to true,
                    "timestamp" to nowMs
                )
            )
            roomRef.commitSeat(snap, updates)
            attachPresence(roomCode, uid)
            Result.success(roomCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "joinRoom failed", e)
            Result.failure(e)
        }
    }

    suspend fun startMatch(room: DotsRoom, hostUid: String): Result<Unit> {
        return try {
            if (room.meta.hostUid != hostUid) {
                return Result.failure(IllegalStateException("Only the host can start the match."))
            }
            val ordered = room.orderedPlayers
            if (ordered.size < 2) {
                return Result.failure(IllegalStateException("Need at least 2 players to start."))
            }
            val nowMs = System.currentTimeMillis()
            val firstUid = ordered.first().uid
            val scores = ordered.associate { it.uid to 0 }
            val updates = mapOf<String, Any?>(
                "meta/status" to DotsRoomStatus.PLAYING.wire,
                "meta/lastActivityAt" to nowMs,
                "game/phase" to DotsRoomStatus.PLAYING.wire,
                "game/currentTurnUid" to firstUid,
                "game/scores" to scores,
                "game/turnStartedAt" to nowMs,
                "game/turnExpiresAt" to (nowMs + TURN_DURATION_MS)
            )
            rtdb().reference.child(ROOT_ROOMS).child(room.meta.roomCode).updateChildren(updates).await()

            val host = room.players[hostUid]
            AppAuditLogger.log(
                category = AppAuditLogger.CAT_DOTS,
                action = "DOTS_MATCH_STARTED",
                actorUid = hostUid,
                actorUsername = host?.username?.ifBlank { host.bestName } ?: "Host",
                summary = "Started Dots & Boxes #${room.meta.roomCode} (${ordered.size}P, ${room.meta.gridSizeEnum.label})",
                roomCode = room.meta.roomCode,
                details = mapOf("players" to ordered.size, "gridSize" to room.meta.gridSize)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun drawEdge(room: DotsRoom, myUid: String, edgeKey: String): Result<Int> {
        return try {
            val roomCode = room.meta.roomCode
            val expectedSeq = room.game.moveSeq
            val expectedRound = room.game.roundNumber
            val roomRef = rtdb().reference.child(ROOT_ROOMS).child(roomCode)

            var claimedCount = 0
            var finishedNow = false
            var committedGrid = room.meta.gridSizeEnum
            var committedWinnerUids = emptyList<String>()
            var actorName = room.players[myUid]?.bestName ?: "Player"

            roomRef.commitRoomTransactionWithRetry { data ->
                val metaSnap = data.child("meta")
                val metaStatus = DotsRoomStatus.fromWire(metaSnap.child("status").value as? String)
                val grid = DotsGridSize.fromWire(metaSnap.child("gridSize").value as? String)
                val gSnap = data.child("game")
                val livePhase = DotsRoomStatus.fromWire(gSnap.child("phase").value as? String ?: metaStatus.wire)
                val liveTurnUid = gSnap.child("currentTurnUid").value as? String ?: ""
                val liveMoveSeq = (gSnap.child("moveSeq").value as? Number)?.toInt() ?: 0
                val liveRound = (gSnap.child("roundNumber").value as? Number)?.toInt() ?: 1

                if (livePhase != DotsRoomStatus.PLAYING || metaStatus != DotsRoomStatus.PLAYING) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Match is not active.", retryable = false)
                }
                if (liveRound != expectedRound || liveMoveSeq != expectedSeq) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Turn already advanced.", retryable = false)
                }
                if (liveTurnUid != myUid) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Wait for your turn.", retryable = false)
                }
                if (!DotsRulesEngine.isValidEdgeKey(edgeKey, grid)) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Invalid edge.", retryable = false)
                }

                val liveEdges = LinkedHashMap<String, String>()
                gSnap.child("edges").children.forEach { eChild ->
                    val k = eChild.key ?: return@forEach
                    val v = eChild.value as? String ?: return@forEach
                    liveEdges[k] = v
                }
                if (liveEdges.containsKey(edgeKey)) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Line already claimed.", retryable = false)
                }

                val liveOrderedPlayers = mutableListOf<DotsPlayer>()
                data.child("players").children.forEach { pChild ->
                    val uid = pChild.key ?: return@forEach
                    val seat = (pChild.child("seatIndex").value as? Number)?.toInt() ?: 0
                    val name = pChild.child("displayName").value as? String ?: ""
                    val uname = pChild.child("username").value as? String ?: ""
                    liveOrderedPlayers.add(
                        DotsPlayer(
                            uid = (pChild.child("uid").value as? String)?.ifBlank { uid } ?: uid,
                            displayName = name,
                            username = uname,
                            seatIndex = seat
                        )
                    )
                }
                liveOrderedPlayers.sortBy { it.seatIndex }
                if (liveOrderedPlayers.isEmpty()) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("No active players in room.", retryable = false)
                }

                val liveBoxes = LinkedHashMap<String, String>()
                gSnap.child("boxes").children.forEach { bChild ->
                    val k = bChild.key ?: return@forEach
                    val v = bChild.value as? String ?: return@forEach
                    liveBoxes[k] = v
                }

                val liveScores = LinkedHashMap<String, Int>()
                gSnap.child("scores").children.forEach { sChild ->
                    val k = sChild.key ?: return@forEach
                    liveScores[k] = (sChild.value as? Number)?.toInt() ?: 0
                }
                liveOrderedPlayers.forEach { if (!liveScores.containsKey(it.uid)) liveScores[it.uid] = 0 }

                val liveChain = (gSnap.child("currentChainCount").value as? Number)?.toInt() ?: 0

                val updatedEdges = liveEdges.toMutableMap().apply { put(edgeKey, myUid) }
                val newlyClaimed = DotsRulesEngine.findCompletedBoxesForEdge(
                    edgeKey = edgeKey,
                    updatedEdges = updatedEdges,
                    existingBoxes = liveBoxes,
                    grid = grid
                )
                val updatedBoxes = liveBoxes.toMutableMap().apply {
                    newlyClaimed.forEach { put(it, myUid) }
                }
                if (newlyClaimed.isNotEmpty()) {
                    liveScores[myUid] = (liveScores[myUid] ?: 0) + newlyClaimed.size
                }

                val myIdx = liveOrderedPlayers.indexOfFirst { it.uid == myUid }.coerceAtLeast(0)
                val nextTurnUid = if (newlyClaimed.isNotEmpty()) {
                    myUid
                } else {
                    liveOrderedPlayers[(myIdx + 1) % liveOrderedPlayers.size].uid
                }
                val nextChainCount = if (newlyClaimed.isNotEmpty()) {
                    liveChain + newlyClaimed.size
                } else {
                    0
                }

                val nowMs = System.currentTimeMillis()
                val isFinished = updatedBoxes.size >= grid.totalBoxes
                val winnerUids = if (isFinished) {
                    val maxScore = liveScores.values.maxOrNull() ?: 0
                    liveOrderedPlayers.filter { (liveScores[it.uid] ?: 0) == maxScore }.map { it.uid }
                } else {
                    emptyList()
                }

                val updates = mutableMapOf<String, Any?>(
                    "meta/lastActivityAt" to nowMs,
                    "game/edges/$edgeKey" to myUid,
                    "game/scores" to liveScores,
                    "game/currentTurnUid" to nextTurnUid,
                    "game/moveSeq" to (liveMoveSeq + 1),
                    "game/lastEdgeKey" to edgeKey,
                    "game/lastMoveUid" to myUid,
                    "game/lastClaimedBoxes" to newlyClaimed,
                    "game/currentChainCount" to nextChainCount,
                    "game/turnStartedAt" to nowMs,
                    "game/turnExpiresAt" to (nowMs + TURN_DURATION_MS)
                )
                newlyClaimed.forEach { bKey ->
                    updates["game/boxes/$bKey"] = myUid
                }
                if (isFinished) {
                    updates["meta/status"] = DotsRoomStatus.FINISHED.wire
                    updates["game/phase"] = DotsRoomStatus.FINISHED.wire
                    updates["game/winnerUids"] = winnerUids
                    updates["game/rematchReady"] = emptyMap<String, Boolean>()
                }

                data.applyPathUpdates(updates)
                claimedCount = newlyClaimed.size
                finishedNow = isFinished
                committedGrid = grid
                committedWinnerUids = winnerUids
                actorName = liveOrderedPlayers.firstOrNull { it.uid == myUid }?.bestName ?: actorName
                RoomTxOutcome.Applied
            }

            if (finishedNow) {
                AppAuditLogger.log(
                    category = AppAuditLogger.CAT_DOTS,
                    action = "DOTS_MATCH_FINISHED",
                    actorUid = myUid,
                    actorUsername = actorName,
                    summary = "Dots & Boxes #$roomCode finished (${committedGrid.label}, winners=${committedWinnerUids.size})",
                    roomCode = roomCode,
                    details = mapOf("winnerUids" to committedWinnerUids.joinToString(","), "gridSize" to committedGrid.wire)
                )
            }
            Result.success(claimedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "drawEdge failed", e)
            Result.failure(e)
        }
    }

    suspend fun requestRematch(room: DotsRoom, myUid: String): Result<Unit> {
        return try {
            val nowMs = System.currentTimeMillis()
            val nextReady = room.game.rematchReady.toMutableMap().apply { put(myUid, true) }
            val activeUids = room.orderedPlayers.map { it.uid }
            val allReady = activeUids.size >= 2 && activeUids.all { nextReady[it] == true }

            val roomRef = rtdb().reference.child(ROOT_ROOMS).child(room.meta.roomCode)
            if (!allReady) {
                roomRef.updateChildren(
                    mapOf(
                        "meta/lastActivityAt" to nowMs,
                        "game/rematchReady/$myUid" to true
                    )
                ).await()
            } else {
                val nextRound = room.game.roundNumber + 1
                val starterUid = activeUids[(nextRound - 1) % activeUids.size]
                val resetScores = activeUids.associateWith { 0 }
                val msgId = "sys_${nowMs}_${UUID.randomUUID().toString().take(4)}"
                roomRef.updateChildren(
                    mapOf<String, Any?>(
                        "meta/status" to DotsRoomStatus.PLAYING.wire,
                        "meta/lastActivityAt" to nowMs,
                        "game/phase" to DotsRoomStatus.PLAYING.wire,
                        "game/currentTurnUid" to starterUid,
                        "game/moveSeq" to 0,
                        "game/edges" to null,
                        "game/boxes" to null,
                        "game/scores" to resetScores,
                        "game/lastEdgeKey" to "",
                        "game/lastMoveUid" to "",
                        "game/lastClaimedBoxes" to emptyList<String>(),
                        "game/currentChainCount" to 0,
                        "game/turnStartedAt" to nowMs,
                        "game/turnExpiresAt" to (nowMs + TURN_DURATION_MS),
                        "game/winnerUids" to emptyList<String>(),
                        "game/rematchReady" to emptyMap<String, Boolean>(),
                        "game/roundNumber" to nextRound,
                        "chat/$msgId" to mapOf(
                            "senderUid" to "system",
                            "senderName" to "Morgan",
                            "text" to "Round $nextRound started — starting turn rotated!",
                            "stickerId" to "",
                            "isSystem" to true,
                            "timestamp" to nowMs
                        )
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun leaveRoom(roomCode: String, myUid: String, myUsername: String): Result<Unit> {
        detachPresence()
        return try {
            val roomRef = rtdb().reference.child(ROOT_ROOMS).child(roomCode)
            runCatching { roomRef.child("connected").child(myUid).onDisconnect().cancel().await() }
            val snap = roomRef.get().await()
            if (!snap.exists()) return Result.success(Unit)
            val room = parseRoom(snap, roomCode)
            val remaining = room.players.values.filter { it.uid != myUid }.sortedBy { it.seatIndex }
            val nowMs = System.currentTimeMillis()
            val shouldClose = (room.meta.statusEnum == DotsRoomStatus.WAITING && room.meta.hostUid == myUid) ||
                (room.meta.statusEnum != DotsRoomStatus.WAITING && remaining.size < 2) ||
                remaining.isEmpty()

            val updates = mutableMapOf<String, Any?>(
                "connected/$myUid" to null,
                "players/$myUid" to null,
                "meta/lastActivityAt" to nowMs
            )
            if (shouldClose && room.meta.statusEnum != DotsRoomStatus.CLOSED) {
                updates["meta/status"] = DotsRoomStatus.CLOSED.wire
                updates["meta/closedReason"] = if (room.meta.hostUid == myUid) "Host closed room" else "Not enough players"
                updates["game/phase"] = DotsRoomStatus.CLOSED.wire
            } else if (room.game.currentTurnUid == myUid && remaining.isNotEmpty()) {
                updates["game/currentTurnUid"] = remaining.first().uid
                updates["game/turnStartedAt"] = nowMs
                updates["game/turnExpiresAt"] = nowMs + TURN_DURATION_MS
            }
            roomRef.updateChildren(updates).await()

            if (shouldClose) {
                AppAuditLogger.log(
                    category = AppAuditLogger.CAT_DOTS,
                    action = "DOTS_ROOM_CLOSED",
                    actorUid = myUid,
                    actorUsername = myUsername,
                    summary = "Dots & Boxes room #$roomCode closed",
                    roomCode = roomCode
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendReaction(roomCode: String, myUid: String, emoji: String) {
        runCatching {
            rtdb().reference.child(ROOT_ROOMS).child(roomCode).child("reactions").child(myUid)
                .setValue(mapOf("emoji" to emoji, "timestamp" to System.currentTimeMillis()))
                .await()
        }
    }

    suspend fun sendChatMessage(
        roomCode: String,
        myUid: String,
        senderName: String,
        text: String,
        stickerId: String = ""
    ) {
        val rawText = text.trim()
        val cleanSticker = stickerId.trim().take(600)
        val isUrlText = rawText.startsWith("http://") || rawText.startsWith("https://")
        val clean = rawText.take(if (isUrlText) 600 else 240)
        if (clean.isBlank() && cleanSticker.isBlank()) return
        runCatching {
            val nowMs = System.currentTimeMillis()
            val msgId = "${nowMs}_${UUID.randomUUID().toString().take(6)}"
            val roomChatRef = rtdb().reference.child(ROOT_ROOMS).child(roomCode).child("chat")
            roomChatRef.child(msgId)
                .setValue(
                    mapOf(
                        "senderUid" to myUid,
                        "senderName" to senderName.ifBlank { "Player" },
                        "text" to clean,
                        "stickerId" to cleanSticker,
                        "isSystem" to false,
                        "timestamp" to nowMs
                    )
                ).await()
            pruneRoomChat(roomChatRef)
        }
    }

    suspend fun sendInvite(
        targetUid: String,
        roomCode: String,
        fromUid: String,
        fromName: String,
        gridSize: DotsGridSize
    ): Result<Unit> {
        return try {
            val inviteId = "${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
            rtdb().reference.child(ROOT_INVITES).child(targetUid).child(inviteId)
                .setValue(
                    mapOf(
                        "roomCode" to roomCode,
                        "fromUid" to fromUid,
                        "fromName" to fromName,
                        "gridSize" to gridSize.label,
                        "timestamp" to System.currentTimeMillis()
                    )
                ).await()
            com.example.data.PushDispatcher.notifyGameInvite(
                gameType = "dots",
                roomCode = roomCode,
                senderId = fromUid,
                senderName = fromName.ifBlank { "Friend" },
                recipientUids = listOf(targetUid),
                preview = "Jump straight into Dots & Boxes room #$roomCode (${gridSize.label})"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun attachPresence(roomCode: String, uid: String) {
        detachPresence()
        runCatching {
            val db = rtdb()
            val connectedInfoRef = db.getReference(".info/connected")
            val nodeRef = db.reference.child(ROOT_ROOMS).child(roomCode).child("connected").child(uid)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    if (snapshot.value == true) {
                        nodeRef.onDisconnect().removeValue()
                        nodeRef.setValue(true)
                    }
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "Dots presence cancelled: ${error.message}")
                }
            }
            connectedInfoRef.addValueEventListener(listener)
            activePresenceConnectedRef = connectedInfoRef
            activePresenceListener = listener
            activePresenceNodeRef = nodeRef
        }
    }

    fun detachPresence() {
        val ref = activePresenceConnectedRef
        val listener = activePresenceListener
        if (ref != null && listener != null) {
            runCatching { ref.removeEventListener(listener) }
        }
        runCatching { activePresenceNodeRef?.onDisconnect()?.cancel() }
        activePresenceConnectedRef = null
        activePresenceListener = null
        activePresenceNodeRef = null
    }

    fun observeRoom(roomCode: String): Flow<DotsRoom?> = callbackFlow {
        val ref = runCatching { rtdb().reference.child(ROOT_ROOMS).child(roomCode) }.getOrNull()
        if (ref == null) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) {
                    trySend(null)
                    return
                }
                trySend(parseRoom(snapshot, roomCode))
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "observeRoom($roomCode) cancelled: ${error.message}")
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { runCatching { ref.removeEventListener(listener) } }
    }

    fun observeOpenRooms(): Flow<List<DotsOpenRoomSummary>> = callbackFlow {
        val ref = runCatching { rtdb().reference.child(ROOT_ROOMS).orderByChild("meta/status").equalTo("waiting") }.getOrNull()
        if (ref == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val nowMs = System.currentTimeMillis()
                val list = mutableListOf<DotsOpenRoomSummary>()
                for (child in snapshot.children) {
                    val code = child.key ?: continue
                    if (code.startsWith("SP_") || code.startsWith("TTT_")) continue
                    val room = parseRoom(child, code)
                    if (room.meta.statusEnum != DotsRoomStatus.WAITING) continue
                    if (room.players.isEmpty() || room.players.size >= room.meta.maxPlayers) continue
                    val age = nowMs - room.meta.lastActivityAt.coerceAtLeast(room.meta.createdAt)
                    if (age > OPEN_ROOM_STALE_MS) continue
                    val host = room.players[room.meta.hostUid] ?: room.orderedPlayers.firstOrNull() ?: continue
                    list.add(
                        DotsOpenRoomSummary(
                            roomCode = code,
                            hostName = host.bestName,
                            gridSize = room.meta.gridSizeEnum,
                            playerCount = room.players.size,
                            maxPlayers = room.meta.maxPlayers,
                            createdAt = room.meta.createdAt
                        )
                    )
                }
                trySend(list.sortedByDescending { it.createdAt }.take(15))
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "observeOpenRooms cancelled: ${error.message}")
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { runCatching { ref.removeEventListener(listener) } }
    }

    fun parseRoom(snapshot: DataSnapshot, fallbackCode: String): DotsRoom {
        val metaSnap = snapshot.child("meta")
        val meta = DotsRoomMeta(
            roomCode = (metaSnap.child("roomCode").value as? String)?.ifBlank { fallbackCode } ?: fallbackCode,
            hostUid = metaSnap.child("hostUid").value as? String ?: "",
            status = metaSnap.child("status").value as? String ?: DotsRoomStatus.WAITING.wire,
            gridSize = metaSnap.child("gridSize").value as? String ?: DotsGridSize.CLASSIC_5X5.wire,
            boardTheme = metaSnap.child("boardTheme").value as? String ?: DotsBoardTheme.ESPRESSO_NOTEBOOK.wire,
            maxPlayers = ((metaSnap.child("maxPlayers").value as? Number)?.toInt() ?: 2).coerceIn(2, 4),
            createdAt = (metaSnap.child("createdAt").value as? Number)?.toLong() ?: 0L,
            lastActivityAt = (metaSnap.child("lastActivityAt").value as? Number)?.toLong() ?: 0L,
            closedReason = metaSnap.child("closedReason").value as? String ?: ""
        )

        val players = LinkedHashMap<String, DotsPlayer>()
        for (pChild in snapshot.child("players").children) {
            val uid = pChild.key ?: continue
            val seat = (pChild.child("seatIndex").value as? Number)?.toInt() ?: 0
            players[uid] = DotsPlayer(
                uid = (pChild.child("uid").value as? String)?.ifBlank { uid } ?: uid,
                displayName = pChild.child("displayName").value as? String ?: "",
                username = pChild.child("username").value as? String ?: "",
                avatarUrl = pChild.child("avatarUrl").value as? String ?: "",
                seatIndex = seat,
                colorHex = (pChild.child("colorHex").value as? String)?.ifBlank {
                    DOTS_SEAT_HEX_PALETTE[seat % DOTS_SEAT_HEX_PALETTE.size]
                } ?: DOTS_SEAT_HEX_PALETTE[seat % DOTS_SEAT_HEX_PALETTE.size],
                initial = (pChild.child("initial").value as? String)?.ifBlank { "P" } ?: "P"
            )
        }

        val connected = LinkedHashMap<String, Boolean>()
        for (cChild in snapshot.child("connected").children) {
            val uid = cChild.key ?: continue
            connected[uid] = cChild.value == true
        }

        val gSnap = snapshot.child("game")
        val edges = LinkedHashMap<String, String>()
        for (eChild in gSnap.child("edges").children) {
            val k = eChild.key ?: continue
            val v = eChild.value as? String ?: continue
            edges[k] = v
        }
        val boxes = LinkedHashMap<String, String>()
        for (bChild in gSnap.child("boxes").children) {
            val k = bChild.key ?: continue
            val v = bChild.value as? String ?: continue
            boxes[k] = v
        }
        val scores = LinkedHashMap<String, Int>()
        for (sChild in gSnap.child("scores").children) {
            val k = sChild.key ?: continue
            scores[k] = (sChild.value as? Number)?.toInt() ?: 0
        }
        val rematchReady = LinkedHashMap<String, Boolean>()
        for (rChild in gSnap.child("rematchReady").children) {
            val k = rChild.key ?: continue
            rematchReady[k] = rChild.value == true
        }

        val game = DotsGameState(
            phase = gSnap.child("phase").value as? String ?: meta.status,
            currentTurnUid = gSnap.child("currentTurnUid").value as? String ?: "",
            moveSeq = (gSnap.child("moveSeq").value as? Number)?.toInt() ?: 0,
            edges = edges,
            boxes = boxes,
            scores = scores,
            lastEdgeKey = gSnap.child("lastEdgeKey").value as? String ?: "",
            lastMoveUid = gSnap.child("lastMoveUid").value as? String ?: "",
            lastClaimedBoxes = gSnap.child("lastClaimedBoxes").children.mapNotNull { it.value as? String },
            currentChainCount = (gSnap.child("currentChainCount").value as? Number)?.toInt() ?: 0,
            turnStartedAt = (gSnap.child("turnStartedAt").value as? Number)?.toLong() ?: 0L,
            turnExpiresAt = (gSnap.child("turnExpiresAt").value as? Number)?.toLong() ?: 0L,
            winnerUids = gSnap.child("winnerUids").children.mapNotNull { it.value as? String },
            rematchReady = rematchReady,
            roundNumber = (gSnap.child("roundNumber").value as? Number)?.toInt() ?: 1
        )

        val reactions = LinkedHashMap<String, DotsReaction>()
        for (rChild in snapshot.child("reactions").children) {
            val uid = rChild.key ?: continue
            val emoji = rChild.child("emoji").value as? String ?: continue
            val ts = (rChild.child("timestamp").value as? Number)?.toLong() ?: 0L
            reactions[uid] = DotsReaction(uid = uid, emoji = emoji, timestamp = ts)
        }

        val chat = snapshot.child("chat").children.mapNotNull { mChild ->
            val id = mChild.key ?: return@mapNotNull null
            DotsChatMessage(
                id = id,
                senderUid = mChild.child("senderUid").value as? String ?: "",
                senderName = mChild.child("senderName").value as? String ?: "Player",
                text = mChild.child("text").value as? String ?: "",
                stickerId = mChild.child("stickerId").value as? String ?: "",
                isSystem = mChild.child("isSystem").value == true,
                timestamp = (mChild.child("timestamp").value as? Number)?.toLong() ?: 0L
            )
        }.sortedBy { it.timestamp }.takeLast(MAX_ROOM_CHAT_MESSAGES)

        return DotsRoom(
            meta = meta,
            players = players,
            connected = connected,
            game = game,
            reactions = reactions,
            chat = chat
        )
    }
}
