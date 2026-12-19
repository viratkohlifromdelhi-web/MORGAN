package com.example.chess

import com.example.data.MAX_ROOM_CHAT_MESSAGES
import com.example.data.commitIfCurrent
import com.example.data.commitSeat
import com.example.data.pruneRoomChat

import android.util.Log
import com.example.data.AppAuditLogger
import com.example.data.FirebaseProvider
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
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
                    "winnerUid" to "",
                    "winnerSide" to "",
                    "resultReason" to "",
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
                "meta/status" to ChessRoomStatus.PLAYING.wire,
                "meta/lastActivityAt" to nowMs,
                "game/phase" to ChessRoomStatus.PLAYING.wire,
                "game/turnSide" to ChessSide.WHITE.wire,
                "game/activeTurn" to ChessSide.WHITE.wire,
                "game/turnStartedAt" to ServerValue.TIMESTAMP,
                "game/lastTurnStartedAt" to ServerValue.TIMESTAMP,
                "chat/$msgId" to mapOf(
                    "senderUid" to "system",
                    "senderName" to "Morgan",
                    "text" to "@${username.ifBlank { safeName }} joined as ${openSide.label} — Match started!",
                    "stickerId" to "",
                    "isSystem" to true,
                    "timestamp" to nowMs
                )
            )
            roomRef.commitSeat(snap, updates)
            attachPresence(roomCode, uid)

            AppAuditLogger.log(
                category = AppAuditLogger.CAT_CHESS,
                action = "CHESS_MATCH_STARTED",
                actorUid = uid,
                actorUsername = username.ifBlank { safeName },
                summary = "Joined Chess room #$roomCode as ${openSide.label}; match started",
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

    suspend fun makeMove(
        room: ChessRoom,
        myUid: String,
        fromSquare: String,
        toSquare: String,
        promotionPiece: String? = null
    ): Result<ChessMoveResult> {
        return try {
            val game = room.game
            if (game.phaseEnum != ChessRoomStatus.PLAYING) {
                return Result.failure(IllegalStateException("Match is not active."))
            }
            val me = room.players[myUid]
                ?: return Result.failure(IllegalStateException("You are not seated in this match."))
            if (me.sideEnum != game.turnSideEnum) {
                return Result.failure(IllegalStateException("Wait for your turn."))
            }

            val nowServerMs = ChessClockEngine.nowServerMs()
            val tc = room.meta.timeControlEnum
            val isUnlimited = game.isUnlimited || tc.isUnlimited
            val incrementMs = if (game.incrementMs > 0L) game.incrementMs else tc.incrementMs
            var whiteTime = game.whiteTimeMs
            var blackTime = game.blackTimeMs

            // Server-offset authoritative deduction + atomic Fischer increment (+5s for 10+5 / 20+5)
            val turnStart = game.effectiveTurnStartedAt
            if (!isUnlimited && turnStart > 0L) {
                val elapsed = (nowServerMs - turnStart).coerceAtLeast(0L)
                if (me.sideEnum == ChessSide.WHITE) {
                    whiteTime = (whiteTime - elapsed).coerceAtLeast(0L)
                    if (whiteTime <= 0L) {
                        claimTimeout(room, timedOutSide = ChessSide.WHITE)
                        return Result.failure(IllegalStateException("Time expired!"))
                    }
                    whiteTime += incrementMs
                } else {
                    blackTime = (blackTime - elapsed).coerceAtLeast(0L)
                    if (blackTime <= 0L) {
                        claimTimeout(room, timedOutSide = ChessSide.BLACK)
                        return Result.failure(IllegalStateException("Time expired!"))
                    }
                    blackTime += incrementMs
                }
            }

            val result = ChessEngineHelper.applyMove(
                fen = game.fen,
                moveHistorySan = game.moveHistorySan,
                fromSquare = fromSquare,
                toSquare = toSquare,
                promotionPiece = promotionPiece,
                fenHistory = game.fenHistory
            ) ?: return Result.failure(IllegalArgumentException("Illegal chess move."))

            val nextMoveHistory = game.moveHistorySan + result.san
            val nextFenHistory = (game.fenHistory + result.positionKey).takeLast(120)
            val nextTurnSide = me.sideEnum.opposite

            val isFinished = result.gameOutcome != ChessEngineHelper.OUTCOME_ONGOING
            var winnerUid = ""
            var winnerSide = ""
            var resultReason = ""
            if (isFinished) {
                when (result.gameOutcome) {
                    ChessEngineHelper.OUTCOME_CHECKMATE_WHITE -> {
                        winnerSide = ChessSide.WHITE.wire
                        winnerUid = room.whitePlayer?.uid.orEmpty()
                        resultReason = "Checkmate"
                    }
                    ChessEngineHelper.OUTCOME_CHECKMATE_BLACK -> {
                        winnerSide = ChessSide.BLACK.wire
                        winnerUid = room.blackPlayer?.uid.orEmpty()
                        resultReason = "Checkmate"
                    }
                    ChessEngineHelper.OUTCOME_STALEMATE -> resultReason = "Stalemate"
                    ChessEngineHelper.OUTCOME_DRAW_INSUFFICIENT -> resultReason = "Insufficient Material"
                    ChessEngineHelper.OUTCOME_DRAW_REPETITION -> resultReason = "Threefold Repetition"
                    ChessEngineHelper.OUTCOME_DRAW_50_MOVE -> resultReason = "50-Move Rule"
                }
            }

            val updates = mutableMapOf<String, Any?>(
                "meta/lastActivityAt" to ServerValue.TIMESTAMP,
                "game/fen" to result.newFen,
                "game/turnSide" to nextTurnSide.wire,
                "game/activeTurn" to nextTurnSide.wire,
                "game/moveSeq" to (game.moveSeq + 1),
                "game/moveCount" to (game.moveSeq + 1),
                "game/lastMoveUci" to result.uci,
                "game/lastMoveSan" to result.san,
                "game/lastMoveEvent" to result.eventType,
                "game/checkedKingSquare" to result.checkedKingSquare.orEmpty(),
                "game/moveHistorySan" to nextMoveHistory,
                "game/fenHistory" to nextFenHistory,
                "game/whiteTimeMs" to whiteTime,
                "game/blackTimeMs" to blackTime,
                "game/incrementMs" to incrementMs,
                "game/isUnlimited" to isUnlimited,
                "game/timeControlLabel" to tc.label,
                "game/turnStartedAt" to ServerValue.TIMESTAMP,
                "game/lastTurnStartedAt" to ServerValue.TIMESTAMP,
                "game/drawOfferByUid" to ""
            )

            if (isFinished) {
                updates["meta/status"] = ChessRoomStatus.FINISHED.wire
                updates["game/phase"] = ChessRoomStatus.FINISHED.wire
                updates["game/winnerUid"] = winnerUid
                updates["game/winnerSide"] = winnerSide
                updates["game/resultReason"] = resultReason
                updates["game/rematchReady"] = emptyMap<String, Boolean>()
            }

            rtdb().reference.child(ROOT_ROOMS).child(room.meta.roomCode)
                .commitIfCurrent(updates, "game/moveSeq" to room.game.moveSeq,
                    "game/phase" to ChessRoomStatus.PLAYING.wire, "game/turnStartedAt" to room.game.turnStartedAt)

            if (isFinished) {
                AppAuditLogger.log(
                    category = AppAuditLogger.CAT_CHESS,
                    action = "CHESS_MATCH_FINISHED",
                    actorUid = myUid,
                    actorUsername = me.username.ifBlank { me.bestName },
                    summary = "Chess room #${room.meta.roomCode} finished: $resultReason (${nextMoveHistory.size} plies)",
                    roomCode = room.meta.roomCode,
                    details = mapOf(
                        "winnerUid" to winnerUid,
                        "winnerSide" to winnerSide,
                        "reason" to resultReason,
                        "moves" to nextMoveHistory.size
                    )
                )
            }
            Result.success(result)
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

    suspend fun offerDraw(roomCode: String, myUid: String): Result<Unit> {
        return try {
            val nowMs = System.currentTimeMillis()
            rtdb().reference.child(ROOT_ROOMS).child(roomCode).updateChildren(
                mapOf(
                    "meta/lastActivityAt" to nowMs,
                    "game/drawOfferByUid" to myUid
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun respondToDraw(room: ChessRoom, myUid: String, accept: Boolean): Result<Unit> {
        return try {
            val nowMs = System.currentTimeMillis()
            val updates = if (accept) {
                mapOf<String, Any?>(
                    "meta/status" to ChessRoomStatus.FINISHED.wire,
                    "meta/lastActivityAt" to nowMs,
                    "game/phase" to ChessRoomStatus.FINISHED.wire,
                    "game/drawOfferByUid" to "",
                    "game/winnerUid" to "",
                    "game/winnerSide" to "",
                    "game/resultReason" to "Draw Agreed",
                    "game/lastMoveEvent" to "DRAW",
                    "game/rematchReady" to emptyMap<String, Boolean>()
                )
            } else {
                mapOf<String, Any?>(
                    "meta/lastActivityAt" to nowMs,
                    "game/drawOfferByUid" to ""
                )
            }
            rtdb().reference.child(ROOT_ROOMS).child(room.meta.roomCode).updateChildren(updates).await()
            if (accept) {
                val me = room.players[myUid]
                AppAuditLogger.log(
                    category = AppAuditLogger.CAT_CHESS,
                    action = "CHESS_MATCH_FINISHED",
                    actorUid = myUid,
                    actorUsername = me?.bestName ?: "Player",
                    summary = "Chess room #${room.meta.roomCode} ended in Draw Agreed",
                    roomCode = room.meta.roomCode,
                    details = mapOf("reason" to "Draw Agreed")
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun resign(room: ChessRoom, myUid: String): Result<Unit> {
        return try {
            if (room.game.phaseEnum != ChessRoomStatus.PLAYING) return Result.success(Unit)
            val me = room.players[myUid] ?: return Result.success(Unit)
            val oppSide = me.sideEnum.opposite
            val opp = room.playerForSide(oppSide)
            val nowMs = System.currentTimeMillis()
            val updates = mapOf<String, Any?>(
                "meta/status" to ChessRoomStatus.FINISHED.wire,
                "meta/lastActivityAt" to nowMs,
                "game/phase" to ChessRoomStatus.FINISHED.wire,
                "game/winnerUid" to opp?.uid.orEmpty(),
                "game/winnerSide" to oppSide.wire,
                "game/resultReason" to "Resignation",
                "game/drawOfferByUid" to "",
                "game/rematchReady" to emptyMap<String, Boolean>()
            )
            rtdb().reference.child(ROOT_ROOMS).child(room.meta.roomCode).updateChildren(updates).await()
            AppAuditLogger.log(
                category = AppAuditLogger.CAT_CHESS,
                action = "CHESS_MATCH_FINISHED",
                actorUid = myUid,
                actorUsername = me.bestName,
                summary = "${me.bestName} resigned in Chess room #${room.meta.roomCode}",
                roomCode = room.meta.roomCode,
                details = mapOf("reason" to "Resignation", "winnerSide" to oppSide.wire)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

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
                    "game/moveSeq" to 0,
                    "game/moveCount" to 0,
                    "game/lastMoveUci" to "",
                    "game/lastMoveSan" to "",
                    "game/lastMoveEvent" to "MOVE",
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
                    "game/winnerUid" to "",
                    "game/winnerSide" to "",
                    "game/resultReason" to "",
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
        val clean = text.trim().take(240)
        if (clean.isBlank() && stickerId.isBlank()) return
        runCatching {
            val nowMs = ChessClockEngine.nowServerMs()
            val msgId = "${nowMs}_${UUID.randomUUID().toString().take(6)}"
            val payload = mutableMapOf<String, Any>(
                "senderUid" to myUid,
                "senderName" to senderName.ifBlank { "Player" },
                "text" to clean,
                "stickerId" to stickerId,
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
            closedReason = metaSnap.child("closedReason").value as? String ?: ""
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

        val game = ChessGameState(
            phase = gSnap.child("phase").value as? String ?: meta.status,
            fen = (gSnap.child("fen").value as? String)?.ifBlank { ChessEngineHelper.INITIAL_FEN }
                ?: ChessEngineHelper.INITIAL_FEN,
            turnSide = rawActiveTurn,
            moveSeq = (gSnap.child("moveSeq").value as? Number)?.toInt()
                ?: (gSnap.child("moveCount").value as? Number)?.toInt()
                ?: 0,
            lastMoveUci = gSnap.child("lastMoveUci").value as? String ?: "",
            lastMoveSan = gSnap.child("lastMoveSan").value as? String ?: "",
            lastMoveEvent = gSnap.child("lastMoveEvent").value as? String ?: "MOVE",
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
            drawOfferByUid = gSnap.child("drawOfferByUid").value as? String ?: "",
            winnerUid = gSnap.child("winnerUid").value as? String ?: "",
            winnerSide = gSnap.child("winnerSide").value as? String ?: "",
            resultReason = gSnap.child("resultReason").value as? String ?: "",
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
