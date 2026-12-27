package com.example.chess

import com.example.data.MAX_ROOM_CHAT_MESSAGES
import com.example.data.RoomTxOutcome
import com.example.data.applyPathUpdates
import com.example.data.childPath
import com.example.data.commitIfCurrent
import com.example.data.commitRoomTransactionWithRetry
import com.example.data.commitSeat
import com.example.data.pruneRoomChat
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
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Isolated Firebase Realtime Database repository for friends-only 2-player **Chess**
 * (`chessRooms/{roomCode}` and `chessInvites/{targetUid}`).
 *
 * Strictly leaves `ludoRooms` and `snakesRooms` untouched.
 */
class ChessRepository {
    companion object {
        private const val TAG = "ChessRepository"
        const val ROOT_ROOMS = "chessRooms"
        const val ROOT_INVITES = "chessInvites"
        private const val CODE_ALPHABET = "0123456789"
        private const val OPEN_ROOM_STALE_MS = 45 * 60_000L
        private val secureRandom = SecureRandom()
    }

    private fun rtdb(): FirebaseDatabase = FirebaseProvider.getRealtimeDatabase().getOrThrow()

    private fun generateRoomCode(): String = buildString(4) {
        repeat(4) { append(CODE_ALPHABET[secureRandom.nextInt(CODE_ALPHABET.length)]) }
    }

    suspend fun createRoom(
        hostUid: String,
        hostDisplayName: String,
        hostUsername: String,
        hostAvatarUrl: String,
        timeControl: ChessTimeControl,
        boardTheme: ChessBoardTheme,
        preferredSide: ChessPreferredSide
    ): Result<String> {
        return try {
            val db = rtdb()
            val nowMs = System.currentTimeMillis()
            val roomCode = generateRoomCode()
            val hostSide = when (preferredSide) {
                ChessPreferredSide.WHITE -> ChessSide.WHITE
                ChessPreferredSide.BLACK -> ChessSide.BLACK
                ChessPreferredSide.RANDOM -> if (secureRandom.nextBoolean()) ChessSide.WHITE else ChessSide.BLACK
            }
            val safeName = hostDisplayName.trim().ifBlank { hostUsername.trim().ifBlank { "Player" } }
            val roomRef = db.reference.child(ROOT_ROOMS).child(roomCode)

            val payload = mapOf(
                "meta" to mapOf(
                    "roomCode" to roomCode,
                    "hostUid" to hostUid,
                    "status" to ChessRoomStatus.WAITING.wire,
                    "timeControl" to timeControl.wire,
                    "boardTheme" to boardTheme.wire,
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
                        "side" to hostSide.wire,
                        "joinedAt" to nowMs
                    )
                ),
                "connected" to mapOf(hostUid to true),
                "game" to mapOf(
                    "phase" to ChessRoomStatus.WAITING.wire,
                    "fen" to ChessEngineHelper.INITIAL_FEN,
                    "turnSide" to ChessSide.WHITE.wire,
                    "activeTurn" to ChessSide.WHITE.wire,
                    "whiteUid" to (if (hostSide == ChessSide.WHITE) hostUid else ""),
                    "blackUid" to (if (hostSide == ChessSide.BLACK) hostUid else ""),
                    "moveSeq" to 0,
                    "moveCount" to 0,
                    "lastMoveUci" to "",
                    "lastMoveSan" to "",
                    "lastMoveEvent" to "MOVE",
                    "checkedKingSquare" to "",
                    "moveHistorySan" to emptyList<String>(),
                    "fenHistory" to listOf(ChessEngineHelper.positionKey(ChessEngineHelper.INITIAL_FEN)),
                    "whiteTimeMs" to timeControl.initialMs,
                    "blackTimeMs" to timeControl.initialMs,
                    "incrementMs" to timeControl.incrementMs,
                    "isUnlimited" to timeControl.isUnlimited,
                    "timeControlLabel" to timeControl.label,
                    "turnStartedAt" to 0L,
                    "lastTurnStartedAt" to 0L,
                    "drawOfferByUid" to "",
                    "pendingOffer" to null,
                    "lastOfferResponse" to null,
                    "winnerUid" to "",
                    "winnerSide" to "",
                    "resultReason" to "",
                    "endReason" to "",
                    "rematchReady" to emptyMap<String, Boolean>()
                ),
                "chat" to mapOf(
                    "sys_${nowMs}" to mapOf(
                        "senderUid" to "system",
                        "senderName" to "Morgan",
                        "text" to "@${hostUsername.ifBlank { safeName }} created the Chess table (${timeControl.label})",
                        "stickerId" to "",
                        "isSystem" to true,
                        "timestamp" to nowMs
                    )
                )
            )

            roomRef.setValue(payload).await()
            attachPresence(roomCode, hostUid)

            AppAuditLogger.log(
                category = AppAuditLogger.CAT_CHESS,
                action = "CHESS_ROOM_CREATED",
                actorUid = hostUid,
                actorUsername = hostUsername.ifBlank { safeName },
                summary = "Created Chess room #$roomCode (${timeControl.label}, ${hostSide.label})",
                roomCode = roomCode,
                details = mapOf(
                    "timeControl" to timeControl.wire,
                    "boardTheme" to boardTheme.wire,
                    "hostSide" to hostSide.wire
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
                return Result.failure(IllegalStateException("Chess room #$roomCode was not found."))
            }
            val room = parseRoom(snap, roomCode)
            if (room.meta.statusEnum == ChessRoomStatus.CLOSED) {
                return Result.failure(IllegalStateException("Chess room #$roomCode has already closed."))
            }

            // Rejoin if already seated
            if (room.players.containsKey(uid)) {
                attachPresence(roomCode, uid)
                return Result.success(roomCode)
            }

            if (room.meta.statusEnum != ChessRoomStatus.WAITING || room.players.size >= 2) {
                return Result.failure(IllegalStateException("Chess room #$roomCode is already full or in progress."))
            }

            val existingSide = room.players.values.firstOrNull()?.sideEnum ?: ChessSide.WHITE
            val openSide = existingSide.opposite
            val nowMs = System.currentTimeMillis()
            val safeName = displayName.trim().ifBlank { username.trim().ifBlank { "Player" } }
            val msgId = "sys_${nowMs}_${UUID.randomUUID().toString().take(4)}"

            val updates = mapOf<String, Any?>(
                "players/$uid" to mapOf(
                    "uid" to uid,
                    "displayName" to safeName,
                    "username" to username.trim(),
                    "avatarUrl" to avatarUrl.trim(),
                    "side" to openSide.wire,
                    "joinedAt" to nowMs
                ),
                "connected/$uid" to true,
                "meta/lastActivityAt" to nowMs,
                "game/whiteUid" to (if (openSide == ChessSide.WHITE) uid else room.resolvedWhiteUid()),
                "game/blackUid" to (if (openSide == ChessSide.BLACK) uid else room.resolvedBlackUid()),
                "chat/$msgId" to mapOf(
                    "senderUid" to "system",
                    "senderName" to "Morgan",
                    "text" to "@${username.ifBlank { safeName }} joined as ${openSide.label} — Waiting for host to start",
                    "stickerId" to "",
                    "isSystem" to true,
                    "timestamp" to nowMs
                )
            )
            roomRef.commitSeat(snap, updates)
            attachPresence(roomCode, uid)

            AppAuditLogger.log(
                category = AppAuditLogger.CAT_CHESS,
                action = "CHESS_PLAYER_JOINED",
                actorUid = uid,
                actorUsername = username.ifBlank { safeName },
                summary = "Joined Chess room #$roomCode as ${openSide.label}",
                roomCode = roomCode,
                details = mapOf(
                    "timeControl" to room.meta.timeControl,
                    "guestSide" to openSide.wire
                )
            )
            Result.success(roomCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "joinRoom failed", e)
            Result.failure(e)
        }
    }

    /**
     * Host-only atomic RTDB transaction to swap White ↔ Black sides while in WAITING.
     * Supports both 1-player waiting (flips host's side) and 2-player waiting (swaps both players).
     */
    suspend fun swapChessSides(
        roomCode: String,
        actorUid: String
    ): Result<RoomSeatChangeEvent?> {
        val code = roomCode.trim().uppercase()
        return try {
            var committedEvent: RoomSeatChangeEvent? = null
            val roomRef = rtdb().reference.child(ROOT_ROOMS).child(code)
            roomRef.commitRoomTransactionWithRetry { data ->
                val metaData = data.child("meta")
                val gameData = data.child("game")
                val hostUid = (metaData.child("hostUid").value as? String).orEmpty()
                val status = ChessRoomStatus.fromWire(metaData.child("status").value as? String)
                val phase = ChessRoomStatus.fromWire(gameData.child("phase").value as? String)
                val prevSeq = (metaData.child("lastSeatChange").child("seq").value as? Number)?.toLong() ?: 0L
                val playersMap = LinkedHashMap<String, ChessPlayer>()
                for (pChild in data.child("players").children) {
                    val pUid = pChild.key?.trim().orEmpty()
                    if (pUid.isBlank()) continue
                    playersMap[pUid] = ChessPlayer(
                        uid = (pChild.child("uid").value as? String)?.ifBlank { pUid } ?: pUid,
                        displayName = (pChild.child("displayName").value as? String).orEmpty(),
                        username = (pChild.child("username").value as? String).orEmpty(),
                        avatarUrl = (pChild.child("avatarUrl").value as? String).orEmpty(),
                        side = (pChild.child("side").value as? String) ?: ChessSide.WHITE.wire,
                        joinedAt = (pChild.child("joinedAt").value as? Number)?.toLong() ?: 0L
                    )
                }
                val whiteUid = (gameData.child("whiteUid").value as? String).orEmpty()
                val blackUid = (gameData.child("blackUid").value as? String).orEmpty()
                val plan = RoomSeatPlanner.planChessSideSwap(
                    hostUid = hostUid,
                    status = status,
                    phase = phase,
                    players = playersMap,
                    currentWhiteUid = whiteUid,
                    currentBlackUid = blackUid,
                    actorUid = actorUid,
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
                        mutation.updatedSides.forEach { (uidKey, newSide) ->
                            updates["players/$uidKey/side"] = newSide.wire
                        }
                        updates["game/whiteUid"] = mutation.newWhiteUid
                        updates["game/blackUid"] = mutation.newBlackUid
                        updates["meta/hasCustomSeatOrder"] = true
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
            Log.e(TAG, "swapChessSides failed", e)
            Result.failure(e)
        }
    }

    /**
     * Host-only atomic start once both players are seated and colors are finalized.
     */
    suspend fun startMatch(
        roomCode: String,
        actorUid: String
    ): Result<Unit> {
        val code = roomCode.trim().uppercase()
        return try {
            val roomRef = rtdb().reference.child(ROOT_ROOMS).child(code)
            val nowMs = System.currentTimeMillis()
            val msgId = "sys_${nowMs}_${UUID.randomUUID().toString().take(4)}"
            roomRef.commitRoomTransactionWithRetry { data ->
                val metaData = data.child("meta")
                val gameData = data.child("game")
                val hostUid = (metaData.child("hostUid").value as? String).orEmpty()
                val status = ChessRoomStatus.fromWire(metaData.child("status").value as? String)
                if (actorUid.isBlank() || actorUid != hostUid) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort(
                        "Only the room host can start the match.",
                        retryable = false
                    )
                }
                if (status != ChessRoomStatus.WAITING) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Applied
                }
                val playersCount = data.child("players").childrenCount
                if (playersCount < 2) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort(
                        "Waiting for 1 more player to join.",
                        retryable = false
                    )
                }
                var whiteUid = (gameData.child("whiteUid").value as? String).orEmpty()
                var blackUid = (gameData.child("blackUid").value as? String).orEmpty()
                if (whiteUid.isBlank() || blackUid.isBlank()) {
                    for (pChild in data.child("players").children) {
                        val uid = pChild.key ?: continue
                        val side = ChessSide.fromWire(pChild.child("side").value as? String)
                        if (side == ChessSide.WHITE && whiteUid.isBlank()) whiteUid = uid
                        if (side == ChessSide.BLACK && blackUid.isBlank()) blackUid = uid
                    }
                }
                data.applyPathUpdates(
                    mapOf(
                        "meta/status" to ChessRoomStatus.PLAYING.wire,
                        "meta/lastActivityAt" to nowMs,
                        "game/phase" to ChessRoomStatus.PLAYING.wire,
                        "game/turnSide" to ChessSide.WHITE.wire,
                        "game/activeTurn" to ChessSide.WHITE.wire,
                        "game/whiteUid" to whiteUid,
                        "game/blackUid" to blackUid,
                        "game/turnStartedAt" to ServerValue.TIMESTAMP,
                        "game/lastTurnStartedAt" to ServerValue.TIMESTAMP,
                        "chat/$msgId" to mapOf(
                            "senderUid" to "system",
                            "senderName" to "Morgan",
                            "text" to "Match started! White plays first.",
                            "stickerId" to "",
                            "isSystem" to true,
                            "timestamp" to nowMs
                        )
                    )
                )
                RoomTxOutcome.Applied
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "startMatch failed", e)
            Result.failure(e)
        }
    }

    /**
     * Resets `game/turnStartedAt` & `game/lastTurnStartedAt` to `ServerValue.TIMESTAMP` once the
     * pre-game prep countdown completes (strictly guarded to `phase == playing && moveSeq == 0`)
     * so neither player loses clock time during the Smart Prep Countdown.
     */
    suspend fun resetTurnClockAfterPrep(roomCode: String) {
        val code = roomCode.trim().uppercase()
        if (code.isBlank()) return
        runCatching {
            val roomRef = rtdb().reference.child(ROOT_ROOMS).child(code)
            val snap = roomRef.child("game").get().await()
            val phase = snap.child("phase").getValue(String::class.java).orEmpty()
            val moveSeq = (snap.child("moveSeq").value as? Number)?.toInt() ?: 0
            if (phase == ChessRoomStatus.PLAYING.wire && moveSeq == 0) {
                roomRef.updateChildren(
                    mapOf<String, Any?>(
                        "game/turnStartedAt" to ServerValue.TIMESTAMP,
                        "game/lastTurnStartedAt" to ServerValue.TIMESTAMP
                    )
                ).await()
            }
        }.onFailure { err ->
            Log.d(TAG, "resetTurnClockAfterPrep($code) skipped: ${err.message}")
        }
    }

    suspend fun updateWaitingTimeControl(
        roomCode: String,
        timeControl: ChessTimeControl
    ): Result<Unit> {
        return try {
            val nowMs = System.currentTimeMillis()
            rtdb().reference.child(ROOT_ROOMS).child(roomCode).updateChildren(
                mapOf(
                    "meta/timeControl" to timeControl.wire,
                    "meta/lastActivityAt" to nowMs,
                    "game/whiteTimeMs" to timeControl.initialMs,
                    "game/blackTimeMs" to timeControl.initialMs,
                    "game/incrementMs" to timeControl.incrementMs,
                    "game/isUnlimited" to timeControl.isUnlimited,
                    "game/timeControlLabel" to timeControl.label
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun resolveSeatUidFromTx(data: MutableData, side: ChessSide): String {
        val explicitKey = if (side == ChessSide.WHITE) "game/whiteUid" else "game/blackUid"
        val explicit = (data.childPath(explicitKey).value as? String)?.trim().orEmpty()
        if (explicit.isNotBlank()) return explicit
        for (p in data.childPath("players").children) {
            val pUid = (p.child("uid").value as? String)?.ifBlank { p.key.orEmpty() } ?: p.key.orEmpty()
            val pSide = p.child("side").value as? String
            if (pUid.isNotBlank() && ChessSide.fromWire(pSide) == side) return pUid
        }
        return ""
    }

    private fun readStringList(node: MutableData): List<String> {
        val raw = node.value
        return when (raw) {
            is List<*> -> raw.mapNotNull { it as? String }
            is Map<*, *> -> raw.entries
                .sortedBy { (it.key?.toString()?.toIntOrNull() ?: Int.MAX_VALUE) }
                .mapNotNull { it.value as? String }
            else -> emptyList()
        }
    }

    suspend fun makeMove(
        room: ChessRoom,
        myUid: String,
        myDisplayName: String = "",
        fromSquare: String,
        toSquare: String,
        promotionPiece: String? = null,
        expectedMoveSeq: Int = room.game.moveSeq
    ): Result<ChessMoveResult> {
        return try {
            val roomCode = room.meta.roomCode
            if (roomCode.isBlank()) {
                return Result.failure(IllegalStateException("Invalid room code."))
            }
            val tc = room.meta.timeControlEnum
            val nowServerMs = ChessClockEngine.nowServerMs()
            var committedResult: ChessMoveResult? = null
            var committedFinished = false
            var committedWinnerUid = ""
            var committedWinnerSide = ""
            var committedReason = ""
            var committedPlyCount = 0
            var timedOutSide: ChessSide? = null

            rtdb().reference.child(ROOT_ROOMS).child(roomCode).commitRoomTransactionWithRetry { data ->
                val metaStatus = (data.childPath("meta/status").value as? String).orEmpty()
                val gamePhase = (data.childPath("game/phase").value as? String)?.ifBlank { metaStatus }.orEmpty()
                if (ChessRoomStatus.fromWire(gamePhase) != ChessRoomStatus.PLAYING ||
                    ChessRoomStatus.fromWire(metaStatus) != ChessRoomStatus.PLAYING
                ) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Match is not active.", retryable = false)
                }

                val serverMoveSeq = (data.childPath("game/moveSeq").value as? Number)?.toInt()
                    ?: (data.childPath("game/moveCount").value as? Number)?.toInt()
                    ?: 0
                if (serverMoveSeq != expectedMoveSeq) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort(
                        "Board updated. Please check the latest position.",
                        retryable = false
                    )
                }

                val rawTurn = (data.childPath("game/activeTurn").value as? String)?.takeIf { it.isNotBlank() }
                    ?: (data.childPath("game/turnSide").value as? String)?.takeIf { it.isNotBlank() }
                    ?: ChessSide.WHITE.wire
                val serverTurnSide = ChessSide.fromWire(rawTurn)
                val whiteUid = resolveSeatUidFromTx(data, ChessSide.WHITE)
                val blackUid = resolveSeatUidFromTx(data, ChessSide.BLACK)
                val expectedTurnUid = if (serverTurnSide == ChessSide.WHITE) whiteUid else blackUid
                if (expectedTurnUid.isBlank() || myUid != expectedTurnUid) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Wait for your turn.", retryable = false)
                }

                val serverFen = (data.childPath("game/fen").value as? String)?.ifBlank { ChessEngineHelper.INITIAL_FEN }
                    ?: ChessEngineHelper.INITIAL_FEN
                val serverMoveHistory = readStringList(data.childPath("game/moveHistorySan"))
                val serverFenHistory = readStringList(data.childPath("game/fenHistory"))
                    .ifEmpty { listOf(ChessEngineHelper.positionKey(serverFen)) }

                val serverUnlimited = (data.childPath("game/isUnlimited").value as? Boolean) ?: tc.isUnlimited
                val serverIncrementMs = (data.childPath("game/incrementMs").value as? Number)?.toLong() ?: tc.incrementMs
                var whiteTime = (data.childPath("game/whiteTimeMs").value as? Number)?.toLong() ?: tc.initialMs
                var blackTime = (data.childPath("game/blackTimeMs").value as? Number)?.toLong() ?: tc.initialMs
                val rawLastStart = (data.childPath("game/lastTurnStartedAt").value as? Number)?.toLong() ?: 0L
                val rawStart = (data.childPath("game/turnStartedAt").value as? Number)?.toLong() ?: 0L
                val effectiveStart = if (rawLastStart > 0L) rawLastStart else rawStart

                if (!serverUnlimited && effectiveStart > 0L) {
                    val elapsed = (nowServerMs - effectiveStart).coerceAtLeast(0L)
                    if (serverTurnSide == ChessSide.WHITE) {
                        whiteTime = (whiteTime - elapsed).coerceAtLeast(0L)
                        if (whiteTime <= 0L) {
                            timedOutSide = ChessSide.WHITE
                            return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Time expired!", retryable = false)
                        }
                        whiteTime += serverIncrementMs
                    } else {
                        blackTime = (blackTime - elapsed).coerceAtLeast(0L)
                        if (blackTime <= 0L) {
                            timedOutSide = ChessSide.BLACK
                            return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Time expired!", retryable = false)
                        }
                        blackTime += serverIncrementMs
                    }
                }

                val result = ChessEngineHelper.applyMove(
                    fen = serverFen,
                    moveHistorySan = serverMoveHistory,
                    fromSquare = fromSquare,
                    toSquare = toSquare,
                    promotionPiece = promotionPiece,
                    fenHistory = serverFenHistory
                ) ?: return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Illegal chess move.", retryable = false)

                val nextMoveSeq = serverMoveSeq + 1
                val nextMoveHistory = serverMoveHistory + result.san
                val nextFenHistory = (serverFenHistory + result.positionKey).takeLast(120)
                val nextTurnSide = serverTurnSide.opposite

                val isFinished = result.gameOutcome != ChessEngineHelper.OUTCOME_ONGOING
                var winnerUid = ""
                var winnerSide = ""
                var resultReason = ""
                var endReason = ""
                if (isFinished) {
                    when (result.gameOutcome) {
                        ChessEngineHelper.OUTCOME_CHECKMATE_WHITE -> {
                            winnerSide = ChessSide.WHITE.wire
                            winnerUid = whiteUid
                            resultReason = "Checkmate"
                            endReason = "CHECKMATE"
                        }
                        ChessEngineHelper.OUTCOME_CHECKMATE_BLACK -> {
                            winnerSide = ChessSide.BLACK.wire
                            winnerUid = blackUid
                            resultReason = "Checkmate"
                            endReason = "CHECKMATE"
                        }
                        ChessEngineHelper.OUTCOME_STALEMATE -> {
                            resultReason = "Stalemate"
                            endReason = "STALEMATE"
                        }
                        ChessEngineHelper.OUTCOME_DRAW_INSUFFICIENT -> {
                            resultReason = "Insufficient Material"
                            endReason = "DRAW_INSUFFICIENT"
                        }
                        ChessEngineHelper.OUTCOME_DRAW_REPETITION -> {
                            resultReason = "Threefold Repetition"
                            endReason = "DRAW_REPETITION"
                        }
                        ChessEngineHelper.OUTCOME_DRAW_50_MOVE -> {
                            resultReason = "50-Move Rule"
                            endReason = "DRAW_50_MOVE"
                        }
                    }
                }

                val updates = mutableMapOf<String, Any?>(
                    "meta/lastActivityAt" to ServerValue.TIMESTAMP,
                    "game/fen" to result.newFen,
                    "game/turnSide" to nextTurnSide.wire,
                    "game/activeTurn" to nextTurnSide.wire,
                    "game/whiteUid" to whiteUid,
                    "game/blackUid" to blackUid,
                    "game/moveSeq" to nextMoveSeq,
                    "game/moveCount" to nextMoveSeq,
                    "game/lastMoveUci" to result.uci,
                    "game/lastMoveSan" to result.san,
                    "game/lastMoveEvent" to result.eventType,
                    "game/lastMove" to mapOf(
                        "from" to fromSquare.lowercase(),
                        "to" to toSquare.lowercase(),
                        "promotion" to promotionPiece?.lowercase(),
                        "byUid" to myUid,
                        "moveSeq" to nextMoveSeq
                    ),
                    "game/checkedKingSquare" to result.checkedKingSquare.orEmpty(),
                    "game/moveHistorySan" to nextMoveHistory,
                    "game/fenHistory" to nextFenHistory,
                    "game/whiteTimeMs" to whiteTime,
                    "game/blackTimeMs" to blackTime,
                    "game/incrementMs" to serverIncrementMs,
                    "game/isUnlimited" to serverUnlimited,
                    "game/timeControlLabel" to tc.label,
                    "game/turnStartedAt" to ServerValue.TIMESTAMP,
                    "game/lastTurnStartedAt" to ServerValue.TIMESTAMP
                )

                // Playing a move implicitly declines any incoming pendingOffer from the opponent.
                val offerNode = data.childPath("game/pendingOffer")
                val offerByUid = (offerNode.child("offeredByUid").value as? String).orEmpty()
                val offerType = (offerNode.child("type").value as? String).orEmpty()
                val offerId = (offerNode.child("offerId").value as? String).orEmpty()
                val legacyDrawBy = (data.childPath("game/drawOfferByUid").value as? String).orEmpty()
                if (offerByUid.isNotBlank() && offerByUid != myUid) {
                    updates["game/pendingOffer"] = null
                    updates["game/drawOfferByUid"] = ""
                    val safeActorName = myDisplayName.trim()
                        .ifBlank { room.players[myUid]?.bestName.orEmpty() }
                        .ifBlank { "Opponent" }
                    updates["game/lastOfferResponse"] = mapOf(
                        "status" to "DECLINED",
                        "type" to offerType.ifBlank { ChessPendingOfferType.DRAW.wire },
                        "byUid" to myUid,
                        "byName" to safeActorName,
                        "seq" to offerId.ifBlank { "mv_$nextMoveSeq" },
                        "createdAt" to ServerValue.TIMESTAMP
                    )
                } else if (legacyDrawBy.isNotBlank() && legacyDrawBy != myUid) {
                    updates["game/drawOfferByUid"] = ""
                }

                if (isFinished) {
                    updates["meta/status"] = ChessRoomStatus.FINISHED.wire
                    updates["game/phase"] = ChessRoomStatus.FINISHED.wire
                    updates["game/winnerUid"] = winnerUid
                    updates["game/winnerSide"] = winnerSide
                    updates["game/resultReason"] = resultReason
                    updates["game/endReason"] = endReason
                    updates["game/pendingOffer"] = null
                    updates["game/drawOfferByUid"] = ""
                    updates["game/rematchReady"] = emptyMap<String, Boolean>()
                }

                data.applyPathUpdates(updates)
                committedResult = result
                committedFinished = isFinished
                committedWinnerUid = winnerUid
                committedWinnerSide = winnerSide
                committedReason = resultReason
                committedPlyCount = nextMoveHistory.size
                RoomTxOutcome.Applied
            }

            timedOutSide?.let { side ->
                claimTimeout(room, timedOutSide = side)
                return Result.failure(IllegalStateException("Time expired!"))
            }

            val finalResult = committedResult
                ?: return Result.failure(IllegalStateException("Move could not be committed."))

            if (committedFinished) {
                val me = room.players[myUid]
                AppAuditLogger.log(
                    category = AppAuditLogger.CAT_CHESS,
                    action = "CHESS_MATCH_FINISHED",
                    actorUid = myUid,
                    actorUsername = me?.username?.ifBlank { me.bestName } ?: "Player",
                    summary = "Chess room #$roomCode finished: $committedReason ($committedPlyCount plies)",
                    roomCode = roomCode,
                    details = mapOf(
                        "winnerUid" to committedWinnerUid,
                        "winnerSide" to committedWinnerSide,
                        "reason" to committedReason,
                        "moves" to committedPlyCount
                    )
                )
            }
            Result.success(finalResult)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "makeMove failed", e)
            Result.failure(e)
        }
    }

    suspend fun claimTimeout(
        room: ChessRoom,
        timedOutSide: ChessSide = room.game.turnSideEnum
    ): Result<Unit> {
        return try {
            if (room.game.phaseEnum != ChessRoomStatus.PLAYING) return Result.success(Unit)
            if (!room.meta.timeControlEnum.isTimed) return Result.success(Unit)
            val nowMs = System.currentTimeMillis()
            val clock = if (timedOutSide == ChessSide.WHITE) room.game.whiteTimeMs else room.game.blackTimeMs
            if (timedOutSide != room.game.turnSideEnum || room.game.effectiveTurnStartedAt <= 0L ||
                ChessClockEngine.nowServerMs() - room.game.effectiveTurnStartedAt < clock) return Result.success(Unit)
            val winnerSide = timedOutSide.opposite
            val winner = room.playerForSide(winnerSide)
            val updates = mapOf<String, Any?>(
                "meta/status" to ChessRoomStatus.FINISHED.wire,
                "meta/lastActivityAt" to nowMs,
                "game/phase" to ChessRoomStatus.FINISHED.wire,
                "game/whiteTimeMs" to if (timedOutSide == ChessSide.WHITE) 0L else room.game.whiteTimeMs,
                "game/blackTimeMs" to if (timedOutSide == ChessSide.BLACK) 0L else room.game.blackTimeMs,
                "game/winnerUid" to winner?.uid.orEmpty(),
                "game/winnerSide" to winnerSide.wire,
                "game/resultReason" to "Timeout",
                "game/endReason" to "TIMEOUT",
                "game/pendingOffer" to null,
                "game/drawOfferByUid" to "",
                "game/rematchReady" to emptyMap<String, Boolean>()
            )
            rtdb().reference.child(ROOT_ROOMS).child(room.meta.roomCode)
                .commitIfCurrent(updates, "game/moveSeq" to room.game.moveSeq,
                    "game/phase" to ChessRoomStatus.PLAYING.wire, "game/turnStartedAt" to room.game.turnStartedAt)

            AppAuditLogger.log(
                category = AppAuditLogger.CAT_CHESS,
                action = "CHESS_MATCH_FINISHED",
                actorUid = winner?.uid.orEmpty(),
                actorUsername = winner?.bestName ?: "Player",
                summary = "Chess room #${room.meta.roomCode} ended on Timeout (${winnerSide.label} wins)",
                roomCode = room.meta.roomCode,
                details = mapOf("reason" to "Timeout", "winnerSide" to winnerSide.wire)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendOffer(
        roomCode: String,
        myUid: String,
        myDisplayName: String,
        type: ChessPendingOfferType
    ): Result<String> {
        return try {
            val offerId = UUID.randomUUID().toString()
            val safeName = myDisplayName.trim().ifBlank { "Player" }
            rtdb().reference.child(ROOT_ROOMS).child(roomCode).commitRoomTransactionWithRetry { data ->
                val metaStatus = (data.childPath("meta/status").value as? String).orEmpty()
                val gamePhase = (data.childPath("game/phase").value as? String)?.ifBlank { metaStatus }.orEmpty()
                if (ChessRoomStatus.fromWire(gamePhase) != ChessRoomStatus.PLAYING ||
                    ChessRoomStatus.fromWire(metaStatus) != ChessRoomStatus.PLAYING
                ) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Match is not active.", retryable = false)
                }
                if (data.childPath("players/$myUid").value == null) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("You are not seated in this match.", retryable = false)
                }
                val existingOfferId = (data.childPath("game/pendingOffer/offerId").value as? String).orEmpty()
                if (existingOfferId.isNotBlank()) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("An offer is already pending.", retryable = false)
                }

                data.applyPathUpdates(
                    mapOf(
                        "meta/lastActivityAt" to ServerValue.TIMESTAMP,
                        "game/pendingOffer" to mapOf(
                            "type" to type.wire,
                            "offeredByUid" to myUid,
                            "offeredByName" to safeName,
                            "offerId" to offerId,
                            "createdAt" to ServerValue.TIMESTAMP
                        ),
                        "game/drawOfferByUid" to (if (type == ChessPendingOfferType.DRAW) myUid else "")
                    )
                )
                RoomTxOutcome.Applied
            }
            Result.success(offerId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "sendOffer($type) failed", e)
            Result.failure(e)
        }
    }

    suspend fun cancelOffer(
        roomCode: String,
        myUid: String,
        offerId: String? = null
    ): Result<Unit> {
        return try {
            rtdb().reference.child(ROOT_ROOMS).child(roomCode).commitRoomTransactionWithRetry { data ->
                val offerNode = data.childPath("game/pendingOffer")
                val existingBy = (offerNode.child("offeredByUid").value as? String).orEmpty()
                val existingId = (offerNode.child("offerId").value as? String).orEmpty()
                if (existingBy.isBlank()) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Applied
                }
                if (existingBy != myUid || (!offerId.isNullOrBlank() && existingId != offerId)) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Offer can no longer be cancelled.", retryable = false)
                }
                data.applyPathUpdates(
                    mapOf(
                        "meta/lastActivityAt" to ServerValue.TIMESTAMP,
                        "game/pendingOffer" to null,
                        "game/drawOfferByUid" to ""
                    )
                )
                RoomTxOutcome.Applied
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "cancelOffer failed", e)
            Result.failure(e)
        }
    }

    suspend fun respondToOffer(
        room: ChessRoom,
        myUid: String,
        myDisplayName: String,
        expectedOfferId: String,
        accept: Boolean
    ): Result<Unit> {
        return try {
            val roomCode = room.meta.roomCode
            val safeName = myDisplayName.trim()
                .ifBlank { room.players[myUid]?.bestName.orEmpty() }
                .ifBlank { "Player" }
            var resolvedType = ""
            var finalized = false
            var finalizedReason = ""
            var finalizedWinnerSide = ""

            rtdb().reference.child(ROOT_ROOMS).child(roomCode).commitRoomTransactionWithRetry { data ->
                val metaStatus = (data.childPath("meta/status").value as? String).orEmpty()
                val gamePhase = (data.childPath("game/phase").value as? String)?.ifBlank { metaStatus }.orEmpty()
                if (ChessRoomStatus.fromWire(gamePhase) != ChessRoomStatus.PLAYING ||
                    ChessRoomStatus.fromWire(metaStatus) != ChessRoomStatus.PLAYING
                ) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Match is already finished.", retryable = false)
                }
                if (data.childPath("players/$myUid").value == null) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("You are not seated in this match.", retryable = false)
                }

                val offerNode = data.childPath("game/pendingOffer")
                val offerId = (offerNode.child("offerId").value as? String).orEmpty()
                val offerByUid = (offerNode.child("offeredByUid").value as? String).orEmpty()
                val offerTypeWire = (offerNode.child("type").value as? String).orEmpty()
                val offerType = ChessPendingOfferType.fromWire(offerTypeWire)
                    ?: return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Offer is no longer active.", retryable = false)

                if (expectedOfferId.isNotBlank() && offerId != expectedOfferId) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Offer was updated or cancelled.", retryable = false)
                }
                if (offerByUid == myUid) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Wait for your opponent to respond.", retryable = false)
                }

                resolvedType = offerType.wire
                val updates = mutableMapOf<String, Any?>(
                    "meta/lastActivityAt" to ServerValue.TIMESTAMP,
                    "game/pendingOffer" to null,
                    "game/drawOfferByUid" to "",
                    "game/lastOfferResponse" to mapOf(
                        "status" to (if (accept) "ACCEPTED" else "DECLINED"),
                        "type" to offerType.wire,
                        "byUid" to myUid,
                        "byName" to safeName,
                        "seq" to offerId,
                        "createdAt" to ServerValue.TIMESTAMP
                    )
                )

                if (accept) {
                    finalized = true
                    updates["meta/status"] = ChessRoomStatus.FINISHED.wire
                    updates["game/phase"] = ChessRoomStatus.FINISHED.wire
                    updates["game/rematchReady"] = emptyMap<String, Boolean>()
                    when (offerType) {
                        ChessPendingOfferType.DRAW -> {
                            finalizedReason = "Draw Agreed"
                            updates["game/winnerUid"] = ""
                            updates["game/winnerSide"] = ""
                            updates["game/resultReason"] = "Draw Agreed"
                            updates["game/endReason"] = "DRAW_ACCEPTED"
                            updates["game/lastMoveEvent"] = "DRAW"
                        }
                        ChessPendingOfferType.RESIGN -> {
                            val mySide = when {
                                resolveSeatUidFromTx(data, ChessSide.WHITE) == myUid -> ChessSide.WHITE
                                resolveSeatUidFromTx(data, ChessSide.BLACK) == myUid -> ChessSide.BLACK
                                else -> room.mySideOrNull(myUid) ?: ChessSide.WHITE
                            }
                            finalizedReason = "Resignation (Accepted)"
                            finalizedWinnerSide = mySide.wire
                            updates["game/winnerUid"] = myUid
                            updates["game/winnerSide"] = mySide.wire
                            updates["game/resultReason"] = "Resignation (Accepted)"
                            updates["game/endReason"] = "RESIGN_ACCEPTED"
                            updates["game/lastMoveEvent"] = "RESIGN"
                        }
                    }
                }

                data.applyPathUpdates(updates)
                RoomTxOutcome.Applied
            }

            if (finalized) {
                AppAuditLogger.log(
                    category = AppAuditLogger.CAT_CHESS,
                    action = "CHESS_MATCH_FINISHED",
                    actorUid = myUid,
                    actorUsername = safeName,
                    summary = "Chess room #$roomCode ended: $finalizedReason",
                    roomCode = roomCode,
                    details = buildMap {
                        put("reason", finalizedReason)
                        put("offerType", resolvedType)
                        if (finalizedWinnerSide.isNotBlank()) put("winnerSide", finalizedWinnerSide)
                    }
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "respondToOffer failed", e)
            Result.failure(e)
        }
    }

    suspend fun offerDraw(roomCode: String, myUid: String, myDisplayName: String = "Player"): Result<Unit> =
        sendOffer(roomCode, myUid, myDisplayName, ChessPendingOfferType.DRAW).map { Unit }

    suspend fun respondToDraw(room: ChessRoom, myUid: String, accept: Boolean, myDisplayName: String = ""): Result<Unit> =
        respondToOffer(
            room = room,
            myUid = myUid,
            myDisplayName = myDisplayName.ifBlank { room.players[myUid]?.bestName.orEmpty() },
            expectedOfferId = room.game.pendingOffer?.offerId.orEmpty(),
            accept = accept
        )

    /**
     * In online PvP Chess, resign NEVER terminates immediately — it sends a mutual `RESIGN` offer
     * via `pendingOffer` and only ends the match when the opponent explicitly taps Accept.
     */
    suspend fun resign(room: ChessRoom, myUid: String, myDisplayName: String = ""): Result<Unit> =
        sendOffer(
            roomCode = room.meta.roomCode,
            myUid = myUid,
            myDisplayName = myDisplayName.ifBlank { room.players[myUid]?.bestName.orEmpty() },
            type = ChessPendingOfferType.RESIGN
        ).map { Unit }

    suspend fun requestRematch(room: ChessRoom, myUid: String): Result<Unit> {
        return try {
            val nowMs = System.currentTimeMillis()
            val nextReady = room.game.rematchReady.toMutableMap().apply { put(myUid, true) }
            val allPlayersReady = room.players.size == 2 && room.players.keys.all { nextReady[it] == true }

            val roomRef = rtdb().reference.child(ROOT_ROOMS).child(room.meta.roomCode)
            if (!allPlayersReady) {
                roomRef.updateChildren(
                    mapOf(
                        "meta/lastActivityAt" to nowMs,
                        "game/rematchReady/$myUid" to true
                    )
                ).await()
            } else {
                // Swap White and Black sides automatically for Round 2!
                val tc = room.meta.timeControlEnum
                val updates = mutableMapOf<String, Any?>(
                    "meta/status" to ChessRoomStatus.PLAYING.wire,
                    "meta/lastActivityAt" to ServerValue.TIMESTAMP,
                    "game/phase" to ChessRoomStatus.PLAYING.wire,
                    "game/fen" to ChessEngineHelper.INITIAL_FEN,
                    "game/turnSide" to ChessSide.WHITE.wire,
                    "game/activeTurn" to ChessSide.WHITE.wire,
                    "game/whiteUid" to (room.blackPlayer?.uid.orEmpty()),
                    "game/blackUid" to (room.whitePlayer?.uid.orEmpty()),
                    "game/moveSeq" to 0,
                    "game/moveCount" to 0,
                    "game/lastMoveUci" to "",
                    "game/lastMoveSan" to "",
                    "game/lastMoveEvent" to "MOVE",
                    "game/lastMove" to null,
                    "game/checkedKingSquare" to "",
                    "game/moveHistorySan" to emptyList<String>(),
                    "game/fenHistory" to listOf(ChessEngineHelper.positionKey(ChessEngineHelper.INITIAL_FEN)),
                    "game/whiteTimeMs" to tc.initialMs,
                    "game/blackTimeMs" to tc.initialMs,
                    "game/incrementMs" to tc.incrementMs,
                    "game/isUnlimited" to tc.isUnlimited,
                    "game/timeControlLabel" to tc.label,
                    "game/turnStartedAt" to ServerValue.TIMESTAMP,
                    "game/lastTurnStartedAt" to ServerValue.TIMESTAMP,
                    "game/drawOfferByUid" to "",
                    "game/pendingOffer" to null,
                    "game/lastOfferResponse" to null,
                    "game/winnerUid" to "",
                    "game/winnerSide" to "",
                    "game/resultReason" to "",
                    "game/endReason" to "",
                    "game/rematchReady" to emptyMap<String, Boolean>()
                )
                room.players.values.forEach { p ->
                    updates["players/${p.uid}/side"] = p.sideEnum.opposite.wire
                }
                val msgId = "sys_${nowMs}_${UUID.randomUUID().toString().take(4)}"
                updates["chat/$msgId"] = mapOf(
                    "senderUid" to "system",
                    "senderName" to "Morgan",
                    "text" to "Rematch started — White & Black sides swapped!",
                    "stickerId" to "",
                    "isSystem" to true,
                    "timestamp" to nowMs
                )
                roomRef.updateChildren(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun leaveRoom(roomCode: String, myUid: String, myUsername: String): Result<Unit> {
        return try {
            val db = rtdb()
            val roomRef = db.reference.child(ROOT_ROOMS).child(roomCode)
            runCatching { roomRef.child("connected").child(myUid).onDisconnect().cancel().await() }
            val snap = roomRef.get().await()
            if (!snap.exists()) return Result.success(Unit)
            val room = parseRoom(snap, roomCode)
            val remainingCount = room.players.keys.count { it != myUid }
            val nowMs = System.currentTimeMillis()

            val updates = mutableMapOf<String, Any?>(
                "connected/$myUid" to null,
                "players/$myUid" to null,
                "meta/lastActivityAt" to nowMs
            )
            val shouldClose = room.meta.statusEnum == ChessRoomStatus.WAITING || remainingCount < 2
            if (shouldClose && room.meta.statusEnum != ChessRoomStatus.CLOSED) {
                updates["meta/status"] = ChessRoomStatus.CLOSED.wire
                updates["meta/closedReason"] = if (room.meta.statusEnum == ChessRoomStatus.WAITING) {
                    "Host left waiting room"
                } else {
                    "Player left match"
                }
                updates["game/phase"] = ChessRoomStatus.CLOSED.wire
            }
            roomRef.updateChildren(updates).await()

            if (shouldClose) {
                AppAuditLogger.log(
                    category = AppAuditLogger.CAT_CHESS,
                    action = "CHESS_ROOM_CLOSED",
                    actorUid = myUid,
                    actorUsername = myUsername,
                    summary = "Chess room #$roomCode closed after player left",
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
        stickerId: String = "",
        replyToMessageId: String = "",
        replyToSenderName: String = "",
        replyToText: String = ""
    ) {
        val rawText = text.trim()
        val cleanSticker = stickerId.trim().take(600)
        val isUrlText = rawText.startsWith("http://") || rawText.startsWith("https://")
        val clean = rawText.take(if (isUrlText) 600 else 240)
        if (clean.isBlank() && cleanSticker.isBlank()) return
        runCatching {
            val nowMs = ChessClockEngine.nowServerMs()
            val msgId = "${nowMs}_${UUID.randomUUID().toString().take(6)}"
            val payload = mutableMapOf<String, Any>(
                "senderUid" to myUid,
                "senderName" to senderName.ifBlank { "Player" },
                "text" to clean,
                "stickerId" to cleanSticker,
                "isSystem" to false,
                "timestamp" to nowMs
            )
            if (replyToMessageId.isNotBlank()) {
                payload["replyToMessageId"] = replyToMessageId
                payload["replyToSenderName"] = replyToSenderName.trim().take(48)
                payload["replyToText"] = replyToText.trim().take(120)
            }
            val roomChatRef = rtdb().reference.child(ROOT_ROOMS).child(roomCode).child("chat")
            roomChatRef.child(msgId).setValue(payload).await()
            pruneRoomChat(roomChatRef)
        }
    }

    suspend fun sendInvite(
        targetUid: String,
        roomCode: String,
        fromUid: String,
        fromName: String,
        timeControl: ChessTimeControl
    ): Result<Unit> {
        return try {
            val inviteId = "${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
            rtdb().reference.child(ROOT_INVITES).child(targetUid).child(inviteId)
                .setValue(
                    mapOf(
                        "roomCode" to roomCode,
                        "fromUid" to fromUid,
                        "fromName" to fromName,
                        "timeControl" to timeControl.label,
                        "timestamp" to System.currentTimeMillis()
                    )
                ).await()
            com.example.data.PushDispatcher.notifyGameInvite(
                gameType = "chess",
                roomCode = roomCode,
                senderId = fromUid,
                senderName = fromName.ifBlank { "Friend" },
                recipientUids = listOf(targetUid),
                preview = "Jump straight into Chess room #$roomCode (${timeControl.label})"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun attachPresence(roomCode: String, uid: String) {
        runCatching {
            val ref = rtdb().reference.child(ROOT_ROOMS).child(roomCode).child("connected").child(uid)
            ref.setValue(true)
            ref.onDisconnect().removeValue()
        }
    }

    fun observeRoom(roomCode: String): Flow<ChessRoom?> = callbackFlow {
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

    fun observeOpenRooms(): Flow<List<ChessOpenRoomSummary>> = callbackFlow {
        val ref = runCatching { rtdb().reference.child(ROOT_ROOMS).orderByChild("meta/status").equalTo("waiting") }.getOrNull()
        if (ref == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val nowMs = System.currentTimeMillis()
                val list = mutableListOf<ChessOpenRoomSummary>()
                for (child in snapshot.children) {
                    val code = child.key ?: continue
                    val room = parseRoom(child, code)
                    if (room.meta.statusEnum != ChessRoomStatus.WAITING) continue
                    if (room.players.size != 1) continue
                    val age = nowMs - room.meta.lastActivityAt.coerceAtLeast(room.meta.createdAt)
                    if (age > OPEN_ROOM_STALE_MS) continue
                    val host = room.players[room.meta.hostUid] ?: room.players.values.firstOrNull() ?: continue
                    list.add(
                        ChessOpenRoomSummary(
                            roomCode = code,
                            hostName = host.bestName,
                            hostSide = host.sideEnum,
                            timeControl = room.meta.timeControlEnum,
                            boardTheme = room.meta.boardThemeEnum,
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

    fun parseRoom(snapshot: DataSnapshot, fallbackCode: String): ChessRoom {
        val metaSnap = snapshot.child("meta")
        val meta = ChessRoomMeta(
            roomCode = (metaSnap.child("roomCode").value as? String)?.ifBlank { fallbackCode } ?: fallbackCode,
            hostUid = metaSnap.child("hostUid").value as? String ?: "",
            status = metaSnap.child("status").value as? String ?: ChessRoomStatus.WAITING.wire,
            timeControl = metaSnap.child("timeControl").value as? String ?: ChessTimeControl.BLITZ_5_0.wire,
            boardTheme = metaSnap.child("boardTheme").value as? String ?: ChessBoardTheme.TOURNAMENT_GREEN.wire,
            createdAt = (metaSnap.child("createdAt").value as? Number)?.toLong() ?: 0L,
            lastActivityAt = (metaSnap.child("lastActivityAt").value as? Number)?.toLong() ?: 0L,
            closedReason = metaSnap.child("closedReason").value as? String ?: "",
            hasCustomSeatOrder = metaSnap.child("hasCustomSeatOrder").value as? Boolean ?: false,
            firstTurnMode = (metaSnap.child("firstTurnMode").value as? String)?.ifBlank { "SEAT_ORDER" } ?: "SEAT_ORDER",
            lastSeatChange = RoomSeatChangeEvent.fromSnapshot(metaSnap.child("lastSeatChange"))
        )

        val players = LinkedHashMap<String, ChessPlayer>()
        for (pChild in snapshot.child("players").children) {
            val uid = pChild.key ?: continue
            players[uid] = ChessPlayer(
                uid = (pChild.child("uid").value as? String)?.ifBlank { uid } ?: uid,
                displayName = pChild.child("displayName").value as? String ?: "",
                username = pChild.child("username").value as? String ?: "",
                avatarUrl = pChild.child("avatarUrl").value as? String ?: "",
                side = pChild.child("side").value as? String ?: ChessSide.WHITE.wire,
                joinedAt = (pChild.child("joinedAt").value as? Number)?.toLong() ?: 0L
            )
        }

        val connected = LinkedHashMap<String, Boolean>()
        for (cChild in snapshot.child("connected").children) {
            val uid = cChild.key ?: continue
            connected[uid] = cChild.value == true
        }

        val gSnap = snapshot.child("game")
        val moveHistorySan = gSnap.child("moveHistorySan").children.mapNotNull { it.value as? String }
        val fenHistory = gSnap.child("fenHistory").children.mapNotNull { it.value as? String }
        val rematchReady = LinkedHashMap<String, Boolean>()
        for (rChild in gSnap.child("rematchReady").children) {
            val uid = rChild.key ?: continue
            rematchReady[uid] = rChild.value == true
        }

        val rawActiveTurn = (gSnap.child("activeTurn").value as? String)?.takeIf { it.isNotBlank() }
            ?: (gSnap.child("turnSide").value as? String)?.takeIf { it.isNotBlank() }
            ?: ChessSide.WHITE.wire
        val parsedTurnStartedAt = (gSnap.child("turnStartedAt").value as? Number)?.toLong() ?: 0L
        val parsedLastTurnStartedAt = (gSnap.child("lastTurnStartedAt").value as? Number)?.toLong() ?: parsedTurnStartedAt
        val parsedIncrementMs = (gSnap.child("incrementMs").value as? Number)?.toLong() ?: meta.timeControlEnum.incrementMs
        val parsedUnlimited = (gSnap.child("isUnlimited").value as? Boolean) ?: meta.timeControlEnum.isUnlimited
        val parsedTcLabel = (gSnap.child("timeControlLabel").value as? String)?.takeIf { it.isNotBlank() }
            ?: meta.timeControlEnum.label

        val parsedWhiteUid = (gSnap.child("whiteUid").value as? String)?.takeIf { it.isNotBlank() }
            ?: players.values.firstOrNull { it.sideEnum == ChessSide.WHITE }?.uid.orEmpty()
        val parsedBlackUid = (gSnap.child("blackUid").value as? String)?.takeIf { it.isNotBlank() }
            ?: players.values.firstOrNull { it.sideEnum == ChessSide.BLACK }?.uid.orEmpty()

        val lastMoveSnap = gSnap.child("lastMove")
        val parsedLastMove = if (lastMoveSnap.exists()) {
            val lFrom = lastMoveSnap.child("from").value as? String ?: ""
            val lTo = lastMoveSnap.child("to").value as? String ?: ""
            if (lFrom.length == 2 && lTo.length == 2) {
                ChessLastMove(
                    from = lFrom,
                    to = lTo,
                    promotion = lastMoveSnap.child("promotion").value as? String,
                    byUid = lastMoveSnap.child("byUid").value as? String ?: "",
                    moveSeq = (lastMoveSnap.child("moveSeq").value as? Number)?.toInt() ?: 0
                )
            } else null
        } else null

        val legacyDrawBy = gSnap.child("drawOfferByUid").value as? String ?: ""
        val offerSnap = gSnap.child("pendingOffer")
        val parsedPendingOffer = if (offerSnap.exists()) {
            val oType = offerSnap.child("type").value as? String ?: ""
            val oByUid = offerSnap.child("offeredByUid").value as? String ?: ""
            val oByName = offerSnap.child("offeredByName").value as? String ?: ""
            val oId = offerSnap.child("offerId").value as? String ?: ""
            val oAt = (offerSnap.child("createdAt").value as? Number)?.toLong() ?: 0L
            ChessPendingOffer(
                type = oType,
                offeredByUid = oByUid,
                offeredByName = oByName,
                offerId = oId,
                createdAt = oAt
            ).takeIf { it.isValid }
        } else if (legacyDrawBy.isNotBlank()) {
            ChessPendingOffer(
                type = ChessPendingOfferType.DRAW.wire,
                offeredByUid = legacyDrawBy,
                offeredByName = players[legacyDrawBy]?.bestName ?: "Opponent",
                offerId = "legacy_$legacyDrawBy",
                createdAt = 0L
            )
        } else null

        val respSnap = gSnap.child("lastOfferResponse")
        val parsedLastOfferResponse = if (respSnap.exists()) {
            val rSeq = respSnap.child("seq").value as? String ?: ""
            val rStatus = respSnap.child("status").value as? String ?: ""
            if (rSeq.isNotBlank() && rStatus.isNotBlank()) {
                ChessOfferResponse(
                    status = rStatus,
                    type = respSnap.child("type").value as? String ?: "",
                    byUid = respSnap.child("byUid").value as? String ?: "",
                    byName = respSnap.child("byName").value as? String ?: "Opponent",
                    seq = rSeq,
                    createdAt = (respSnap.child("createdAt").value as? Number)?.toLong() ?: 0L
                )
            } else null
        } else null

        val game = ChessGameState(
            phase = gSnap.child("phase").value as? String ?: meta.status,
            fen = (gSnap.child("fen").value as? String)?.ifBlank { ChessEngineHelper.INITIAL_FEN }
                ?: ChessEngineHelper.INITIAL_FEN,
            turnSide = rawActiveTurn,
            whiteUid = parsedWhiteUid,
            blackUid = parsedBlackUid,
            moveSeq = (gSnap.child("moveSeq").value as? Number)?.toInt()
                ?: (gSnap.child("moveCount").value as? Number)?.toInt()
                ?: 0,
            lastMoveUci = gSnap.child("lastMoveUci").value as? String ?: "",
            lastMoveSan = gSnap.child("lastMoveSan").value as? String ?: "",
            lastMoveEvent = gSnap.child("lastMoveEvent").value as? String ?: "MOVE",
            lastMove = parsedLastMove,
            checkedKingSquare = gSnap.child("checkedKingSquare").value as? String ?: "",
            moveHistorySan = moveHistorySan,
            fenHistory = fenHistory,
            whiteTimeMs = (gSnap.child("whiteTimeMs").value as? Number)?.toLong() ?: meta.timeControlEnum.initialMs,
            blackTimeMs = (gSnap.child("blackTimeMs").value as? Number)?.toLong() ?: meta.timeControlEnum.initialMs,
            incrementMs = parsedIncrementMs,
            isUnlimited = parsedUnlimited,
            timeControlLabel = parsedTcLabel,
            turnStartedAt = parsedTurnStartedAt,
            lastTurnStartedAt = parsedLastTurnStartedAt,
            drawOfferByUid = parsedPendingOffer?.takeIf { it.isDraw }?.offeredByUid ?: legacyDrawBy,
            pendingOffer = parsedPendingOffer,
            lastOfferResponse = parsedLastOfferResponse,
            winnerUid = gSnap.child("winnerUid").value as? String ?: "",
            winnerSide = gSnap.child("winnerSide").value as? String ?: "",
            resultReason = gSnap.child("resultReason").value as? String ?: "",
            endReason = gSnap.child("endReason").value as? String ?: "",
            rematchReady = rematchReady
        )

        val reactions = LinkedHashMap<String, ChessReaction>()
        for (rChild in snapshot.child("reactions").children) {
            val uid = rChild.key ?: continue
            val emoji = rChild.child("emoji").value as? String ?: continue
            val ts = (rChild.child("timestamp").value as? Number)?.toLong() ?: 0L
            reactions[uid] = ChessReaction(uid = uid, emoji = emoji, timestamp = ts)
        }

        val chat = snapshot.child("chat").children.mapNotNull { mChild ->
            val id = mChild.key ?: return@mapNotNull null
            ChessChatMessage(
                id = id,
                senderUid = mChild.child("senderUid").value as? String ?: "",
                senderName = mChild.child("senderName").value as? String ?: "Player",
                text = mChild.child("text").value as? String ?: "",
                stickerId = mChild.child("stickerId").value as? String ?: "",
                replyToMessageId = mChild.child("replyToMessageId").value as? String ?: "",
                replyToSenderName = mChild.child("replyToSenderName").value as? String ?: "",
                replyToText = mChild.child("replyToText").value as? String ?: "",
                isSystem = mChild.child("isSystem").value == true,
                timestamp = (mChild.child("timestamp").value as? Number)?.toLong() ?: 0L
            )
        }.sortedBy { it.timestamp }.takeLast(MAX_ROOM_CHAT_MESSAGES)

        return ChessRoom(
            meta = meta,
            players = players,
            connected = connected,
            game = game,
            reactions = reactions,
            chat = chat
        )
    }
}
