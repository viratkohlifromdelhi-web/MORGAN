package com.example.tictactoe

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.example.data.AppAuditLogger
import com.example.data.FirebaseProvider
import com.example.data.NonRetryableRoomConflict
import com.example.data.PushDispatcher
import com.example.data.RoomTxOutcome
import com.example.data.applyPathUpdates
import com.example.data.childPath
import com.example.data.commitRoomTransactionWithRetry
import com.example.data.commitSeat
import com.example.data.pruneRoomChat
import com.example.games.RoomSeatChangeEvent
import com.example.games.RoomSeatPlanner
import com.example.games.SeatPlanResult
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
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

fun parseTicTacToeColor(hex: String, fallback: Color = Color(0xFFD71921)): Color {
    return runCatching {
        val clean = hex.trim().removePrefix("#")
        if (clean.length == 6) Color(("FF$clean").toLong(16)) else fallback
    }.getOrDefault(fallback)
}

@Immutable
data class TicTacToePlayer(
    val uid: String = "",
    val displayName: String = "",
    val username: String = "",
    val avatarUrl: String = "",
    val seatIndex: Int = 0,
    val symbol: String = "X",
    val colorHex: String = TTT_DEFAULT_X_COLOR_HEX,
    val initial: String = "X"
) {
    val bestName: String
        get() = displayName.trim().ifBlank { username.trim().removePrefix("@").ifBlank { "Player" } }

    val symbolEnum: TicTacToeSymbol
        get() = TicTacToeSymbol.fromWire(symbol)

    fun resolvedColor(isDark: Boolean): Color {
        val parsed = parseTicTacToeColor(colorHex, if (symbolEnum == TicTacToeSymbol.X) Color(0xFFD71921) else Color(0xFF141416))
        // Ensure default obsidian O stays crisp white on dark OLED boards
        return if (isDark && colorHex.equals("#141416", ignoreCase = true)) {
            Color(0xFFFFFFFF)
        } else if (!isDark && colorHex.equals("#FFFFFF", ignoreCase = true)) {
            Color(0xFF141416)
        } else {
            parsed
        }
    }
}

@Immutable
data class TicTacToeRoomMeta(
    val roomCode: String = "",
    val hostUid: String = "",
    val status: String = "waiting", // strictly lowercase: waiting | playing | finished | closed
    val gameType: String = "TICTACTOE",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val closedReason: String = "",
    val firstTurnMode: String = TicTacToeFirstTurnMode.RANDOM.wire,
    val lastSeatChange: RoomSeatChangeEvent? = null,
    val isSoloMode: Boolean = false
) {
    val isClosed: Boolean
        get() = status.equals("closed", ignoreCase = true)

    val firstTurnModeEnum: TicTacToeFirstTurnMode
        get() = TicTacToeFirstTurnMode.fromWire(firstTurnMode)
}

@Immutable
data class TicTacToePendingOffer(
    val type: String = "", // "DRAW" | "RESIGN"
    val offeredByUid: String = "",
    val offeredByName: String = "",
    val offerId: String = "",
    val createdAt: Long = 0L
) {
    val isDraw: Boolean get() = type.equals("DRAW", ignoreCase = true)
    val isResign: Boolean get() = type.equals("RESIGN", ignoreCase = true)
}

@Immutable
data class TicTacToeOfferResponse(
    val status: String = "", // "ACCEPTED" | "DECLINED"
    val type: String = "",
    val byUid: String = "",
    val byName: String = "",
    val seq: String = "",
    val createdAt: Long = 0L
)

@Immutable
data class TicTacToeChatMessage(
    val id: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val text: String = "",
    val stickerId: String = "",
    val isSystem: Boolean = false,
    val timestamp: Long = 0L
)

@Immutable
data class TicTacToeGameData(
    val phase: String = TicTacToePhase.WAITING.wire,
    val boardSize: Int = 3,
    val winLength: Int = 3,
    val totalRounds: Int = 10,
    val currentRound: Int = 1,
    val board: String = TicTacToeEngine.emptyBoard(3),
    val xUid: String = "",
    val oUid: String = "",
    val xColorHex: String = TTT_DEFAULT_X_COLOR_HEX,
    val oColorHex: String = TTT_DEFAULT_O_COLOR_HEX,
    val round1Starter: String = TicTacToeSymbol.X.wire,
    val turn: String = TicTacToeSymbol.X.wire,
    val moveSeq: Int = 0,
    val xWins: Int = 0,
    val oWins: Int = 0,
    val draws: Int = 0,
    val roundHistory: List<TicTacToeRoundRecord> = emptyList(),
    val winningLine: List<Int> = emptyList(),
    val lastMoveIndex: Int = -1,
    val roundEndedAtMs: Long = 0L,
    val turnStartedAtMs: Long = 0L,
    val pendingOffer: TicTacToePendingOffer? = null,
    val lastOfferResponse: TicTacToeOfferResponse? = null,
    val seriesWinnerUid: String = "",
    val startedAtMs: Long = 0L,
    val resultReason: String = "",
    val endReason: String = "",
    val rematchNonce: Long = 0L,
    val lastReactionUid: String = "",
    val lastReactionEmoji: String = "",
    val lastReactionTs: Long = 0L
) {
    val phaseEnum: TicTacToePhase get() = TicTacToePhase.fromWire(phase)
    val boardSizeEnum: TicTacToeBoardSize get() = TicTacToeBoardSize.fromInt(boardSize)
    val turnEnum: TicTacToeSymbol get() = TicTacToeSymbol.fromWire(turn)
    val round1StarterEnum: TicTacToeSymbol get() = TicTacToeSymbol.fromWire(round1Starter)

    fun toSeriesState(): TicTacToeSeriesState = TicTacToeSeriesState(
        phase = phaseEnum,
        boardSize = boardSize,
        winLength = winLength,
        totalRounds = totalRounds,
        currentRound = currentRound,
        board = TicTacToeEngine.normalizeBoard(board, boardSize),
        xUid = xUid,
        oUid = oUid,
        xColorHex = xColorHex,
        oColorHex = oColorHex,
        round1Starter = round1StarterEnum,
        turn = turnEnum,
        moveSeq = moveSeq.coerceAtLeast(0),
        xWins = xWins.coerceAtLeast(0),
        oWins = oWins.coerceAtLeast(0),
        draws = draws.coerceAtLeast(0),
        roundHistory = roundHistory,
        winningLine = winningLine,
        lastMoveIndex = lastMoveIndex,
        roundEndedAtMs = roundEndedAtMs,
        seriesWinnerUid = seriesWinnerUid
    )
}

@Immutable
data class TicTacToeRoom(
    val meta: TicTacToeRoomMeta = TicTacToeRoomMeta(),
    val players: Map<String, TicTacToePlayer> = emptyMap(),
    val connected: Map<String, Boolean> = emptyMap(),
    val game: TicTacToeGameData = TicTacToeGameData(),
    val chat: List<TicTacToeChatMessage> = emptyList()
) {
    val orderedPlayers: List<TicTacToePlayer>
        get() = players.values.sortedWith(
            compareBy<TicTacToePlayer> { if (it.uid == game.xUid) 0 else if (it.uid == game.oUid) 1 else 2 }
                .thenBy { it.seatIndex }
        )

    fun mySymbolOrNull(uid: String): TicTacToeSymbol? = when {
        uid.isBlank() -> null
        uid == game.xUid -> TicTacToeSymbol.X
        uid == game.oUid -> TicTacToeSymbol.O
        else -> players[uid]?.symbolEnum
    }

    fun playerForSymbol(symbol: TicTacToeSymbol): TicTacToePlayer? {
        val targetUid = if (symbol == TicTacToeSymbol.X) game.xUid else game.oUid
        return players[targetUid] ?: players.values.firstOrNull { it.symbolEnum == symbol }
    }

    fun currentTurnUid(): String = if (game.turnEnum == TicTacToeSymbol.X) game.xUid else game.oUid

    fun toSeriesState(): TicTacToeSeriesState = game.toSeriesState()
}

@Immutable
data class TicTacToeOpenRoomSummary(
    val roomCode: String = "",
    val hostName: String = "",
    val boardSize: Int = 3,
    val winLength: Int = 3,
    val totalRounds: Int = 10,
    val playerCount: Int = 1,
    val createdAt: Long = 0L
)

/**
 * Firebase Realtime Database repository for 2-player online **Tic Tac Toe** series.
 *
 * Strictly complies with deployed `database.rules.json` (NO rule edits):
 * - Rooms live at `dotsRooms/TTT_{roomCode}`
 * - Invites live at `dotsInvites/{targetUid}` tagged `gameType = "TICTACTOE"`
 * - `meta/status` is strictly lowercase: `'waiting' | 'playing' | 'finished' | 'closed'`
 * - Uppercase Tic Tac Toe phase (`WAITING | PLAYING | ROUND_OVER | FINISHED | DRAW | RESIGNED`)
 *   lives under `game/phase`.
 * - `game/moveSeq` is strictly non-negative (`>= 0`).
 * - Online PvP has ZERO AI logic; Draw & Resign use Chess's mutual `pendingOffer` handshake.
 */
class TicTacToeRepository {
    companion object {
        private const val TAG = "TicTacToeRepository"
        const val ROOT_ROOMS = "dotsRooms"
        const val ROOT_INVITES = "dotsInvites"
        const val KEY_PREFIX = "TTT_"
        const val GAME_TYPE = "TICTACTOE"
        const val TURN_DURATION_MS = 25_000L
        const val ROUND_OVER_AUTO_ADVANCE_MS = 1_800L
        private const val WRITE_TIMEOUT_MS = 15_000L
        private const val OPEN_ROOM_STALE_MS = 45L * 60L * 1000L
        private const val CODE_ALPHABET = "0123456789"
        private val secureRandom = SecureRandom()

        fun normalizeCode(raw: String): String {
            val cleaned = raw.trim().uppercase()
            val stripped = if (cleaned.startsWith(KEY_PREFIX)) cleaned.removePrefix(KEY_PREFIX) else cleaned
            return stripped.filter { it.isDigit() }.take(4)
        }

        fun roomKey(rawCode: String): String = "$KEY_PREFIX${normalizeCode(rawCode)}"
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

    fun ensureRealtimeConnected() {
        runCatching { rtdb().goOnline() }
    }

    suspend fun createRoom(
        hostUid: String,
        hostDisplayName: String,
        hostUsername: String,
        hostAvatarUrl: String,
        boardSize: TicTacToeBoardSize,
        winLength: Int,
        totalRounds: TicTacToeSeriesLength,
        firstTurnMode: TicTacToeFirstTurnMode
    ): Result<String> {
        return try {
            val db = rtdb()
            db.goOnline()
            val nowMs = System.currentTimeMillis()
            val roomCode = generateRoomCode()
            val safeWinLen = TicTacToeEngine.normalizeWinLength(boardSize.size, winLength)
            val safeName = hostDisplayName.trim().ifBlank { hostUsername.trim().ifBlank { "Player" } }
            val handle = hostUsername.trim().ifBlank { safeName }
            val roomRef = db.reference.child(ROOT_ROOMS).child(roomKey(roomCode))

            val payload = mapOf(
                "meta" to mapOf(
                    "roomCode" to roomCode,
                    "hostUid" to hostUid,
                    "status" to "waiting",
                    "gameType" to GAME_TYPE,
                    "firstTurnMode" to firstTurnMode.wire,
                    "maxPlayers" to 2,
                    "createdAt" to nowMs,
                    "updatedAt" to nowMs,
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
                        "symbol" to TicTacToeSymbol.X.wire,
                        "colorHex" to TTT_DEFAULT_X_COLOR_HEX,
                        "initial" to buildInitials(safeName, hostUsername)
                    )
                ),
                "connected" to mapOf(hostUid to true),
                "game" to mapOf(
                    "phase" to TicTacToePhase.WAITING.wire,
                    "boardSize" to boardSize.size,
                    "winLength" to safeWinLen,
                    "totalRounds" to totalRounds.rounds,
                    "currentRound" to 1,
                    "board" to TicTacToeEngine.emptyBoard(boardSize.size),
                    "xUid" to hostUid,
                    "oUid" to "",
                    "xColorHex" to TTT_DEFAULT_X_COLOR_HEX,
                    "oColorHex" to TTT_DEFAULT_O_COLOR_HEX,
                    "round1Starter" to TicTacToeSymbol.X.wire,
                    "turn" to TicTacToeSymbol.X.wire,
                    "moveSeq" to 0,
                    "xWins" to 0,
                    "oWins" to 0,
                    "draws" to 0,
                    "roundHistory" to emptyList<Map<String, Any>>(),
                    "winningLine" to emptyList<Int>(),
                    "lastMoveIndex" to -1,
                    "roundEndedAtMs" to 0L,
                    "turnStartedAtMs" to 0L,
                    "seriesWinnerUid" to "",
                    "startedAtMs" to 0L,
                    "resultReason" to "",
                    "endReason" to "",
                    "rematchNonce" to 0L
                ),
                "chat" to mapOf(
                    "sys_$nowMs" to mapOf(
                        "senderUid" to "system",
                        "senderName" to "Morgan",
                        "text" to "@$handle opened a Tic Tac Toe series (${boardSize.shortBadge} • $safeWinLen-in-row • ${totalRounds.rounds} matches)",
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
                category = AppAuditLogger.CAT_TICTACTOE,
                action = "TTT_ROOM_CREATED",
                actorUid = hostUid,
                actorUsername = handle,
                summary = "Created Tic Tac Toe room #$roomCode (${boardSize.shortBadge}, $safeWinLen-in-row, ${totalRounds.rounds} rounds)",
                roomCode = roomCode,
                details = mapOf(
                    "boardSize" to boardSize.size,
                    "winLength" to safeWinLen,
                    "totalRounds" to totalRounds.rounds
                )
            )
            Result.success(roomCode)
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "createRoom timed out", e)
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
        avatarUrl: String
    ): Result<String> {
        return try {
            val roomCode = normalizeCode(rawRoomCode)
            if (roomCode.length != 4) {
                return Result.failure(IllegalArgumentException("Enter a valid 4-digit room code."))
            }
            val db = rtdb()
            db.goOnline()
            val roomRef = db.reference.child(ROOT_ROOMS).child(roomKey(roomCode))
            val snap = withTimeout(WRITE_TIMEOUT_MS) { roomRef.get().await() }
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("Tic Tac Toe room #$roomCode was not found."))
            }
            val room = parseRoom(snap, roomCode)
            if (room.meta.isClosed) {
                return Result.failure(IllegalStateException("Room #$roomCode has already closed."))
            }
            if (room.players.containsKey(uid)) {
                attachPresence(roomCode, uid)
                return Result.success(roomCode)
            }
            if (room.game.phaseEnum != TicTacToePhase.WAITING || !room.meta.status.equals("waiting", ignoreCase = true)) {
                return Result.failure(IllegalStateException("Series #$roomCode has already started."))
            }
            if (room.players.size >= 2) {
                return Result.failure(IllegalStateException("Room #$roomCode is already full (2/2)."))
            }

            val assignSymbol = if (room.game.xUid.isBlank()) TicTacToeSymbol.X else TicTacToeSymbol.O
            val colorHex = if (assignSymbol == TicTacToeSymbol.X) room.game.xColorHex else room.game.oColorHex
            val nowMs = System.currentTimeMillis()
            val safeName = displayName.trim().ifBlank { username.trim().ifBlank { "Player" } }
            val handle = username.trim().ifBlank { safeName }
            val msgId = "sys_${nowMs}_${UUID.randomUUID().toString().take(4)}"

            val updates = mutableMapOf<String, Any?>(
                "players/$uid" to mapOf(
                    "uid" to uid,
                    "displayName" to safeName,
                    "username" to username.trim(),
                    "avatarUrl" to avatarUrl.trim(),
                    "seatIndex" to if (assignSymbol == TicTacToeSymbol.X) 0 else 1,
                    "symbol" to assignSymbol.wire,
                    "colorHex" to colorHex,
                    "initial" to buildInitials(safeName, username)
                ),
                "connected/$uid" to true,
                "meta/updatedAt" to nowMs,
                "meta/lastActivityAt" to nowMs,
                "chat/$msgId" to mapOf(
                    "senderUid" to "system",
                    "senderName" to "Morgan",
                    "text" to "@$handle joined as ${assignSymbol.label}",
                    "stickerId" to "",
                    "isSystem" to true,
                    "timestamp" to nowMs
                )
            )
            if (assignSymbol == TicTacToeSymbol.X) {
                updates["game/xUid"] = uid
            } else {
                updates["game/oUid"] = uid
            }

            withTimeout(WRITE_TIMEOUT_MS) {
                roomRef.commitSeat(snap, updates)
            }
            attachPresence(roomCode, uid)
            Result.success(roomCode)
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "joinRoom timed out", e)
            Result.failure(IllegalStateException("Connection timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "joinRoom failed", e)
            Result.failure(e)
        }
    }

    suspend fun updateHostConfig(
        roomCode: String,
        actorUid: String,
        boardSize: TicTacToeBoardSize,
        winLength: Int,
        totalRounds: TicTacToeSeriesLength,
        firstTurnMode: TicTacToeFirstTurnMode
    ): Result<Unit> {
        return try {
            val safeWinLen = TicTacToeEngine.normalizeWinLength(boardSize.size, winLength)
            rtdb().reference.child(ROOT_ROOMS).child(roomKey(roomCode)).commitRoomTransactionWithRetry { data ->
                val hostUid = (data.childPath("meta/hostUid").value as? String).orEmpty()
                val phase = TicTacToePhase.fromWire(data.childPath("game/phase").value as? String)
                if (actorUid != hostUid) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Only the room creator can change rules.", retryable = false)
                }
                if (phase != TicTacToePhase.WAITING) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Rules are locked once the series starts.", retryable = false)
                }
                data.applyPathUpdates(
                    mapOf(
                        "meta/firstTurnMode" to firstTurnMode.wire,
                        "meta/updatedAt" to ServerValue.TIMESTAMP,
                        "meta/lastActivityAt" to ServerValue.TIMESTAMP,
                        "game/boardSize" to boardSize.size,
                        "game/winLength" to safeWinLen,
                        "game/totalRounds" to totalRounds.rounds,
                        "game/board" to TicTacToeEngine.emptyBoard(boardSize.size)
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

    suspend fun swapSides(roomCode: String, actorUid: String): Result<Unit> {
        return try {
            val nowMs = System.currentTimeMillis()
            rtdb().reference.child(ROOT_ROOMS).child(roomKey(roomCode)).commitRoomTransactionWithRetry { data ->
                val hostUid = (data.childPath("meta/hostUid").value as? String).orEmpty()
                val phase = TicTacToePhase.fromWire(data.childPath("game/phase").value as? String)
                val xUid = (data.childPath("game/xUid").value as? String).orEmpty()
                val oUid = (data.childPath("game/oUid").value as? String).orEmpty()
                val xColor = (data.childPath("game/xColorHex").value as? String).orEmpty().ifBlank { TTT_DEFAULT_X_COLOR_HEX }
                val oColor = (data.childPath("game/oColorHex").value as? String).orEmpty().ifBlank { TTT_DEFAULT_O_COLOR_HEX }
                val prevSeq = (data.childPath("meta/lastSeatChange/seq").value as? Number)?.toLong() ?: 0L

                val playerNames = LinkedHashMap<String, String>()
                data.childPath("players").children.forEach { child ->
                    val pUid = child.key ?: return@forEach
                    val name = (child.child("username").value as? String)?.ifBlank {
                        child.child("displayName").value as? String
                    }.orEmpty().ifBlank { "Player" }
                    playerNames[pUid] = name
                }

                val plan = RoomSeatPlanner.planTicTacToeSideSwap(
                    hostUid = hostUid,
                    phase = phase,
                    playerNamesByUid = playerNames,
                    currentXUid = xUid,
                    currentOUid = oUid,
                    currentXColorHex = xColor,
                    currentOColorHex = oColor,
                    actorUid = actorUid,
                    prevEventSeq = prevSeq,
                    nowMs = nowMs
                )
                when (plan) {
                    is SeatPlanResult.Rejected -> RoomTxOutcome.Abort(plan.reason, retryable = false)
                    is SeatPlanResult.NoChange -> RoomTxOutcome.Applied
                    is SeatPlanResult.Applied -> {
                        val mutation = plan.value
                        val updates = mutableMapOf<String, Any?>(
                            "meta/updatedAt" to ServerValue.TIMESTAMP,
                            "meta/lastActivityAt" to ServerValue.TIMESTAMP,
                            "meta/lastSeatChange" to mutation.event.toWireMap(),
                            "game/xUid" to mutation.newXUid,
                            "game/oUid" to mutation.newOUid,
                            "game/xColorHex" to mutation.newXColorHex,
                            "game/oColorHex" to mutation.newOColorHex
                        )
                        mutation.updatedSymbols.forEach { (uid, sym) ->
                            updates["players/$uid/symbol"] = sym.wire
                            updates["players/$uid/seatIndex"] = if (sym == TicTacToeSymbol.X) 0 else 1
                            updates["players/$uid/colorHex"] = if (sym == TicTacToeSymbol.X) mutation.newXColorHex else mutation.newOColorHex
                        }
                        data.applyPathUpdates(updates)
                        RoomTxOutcome.Applied
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updatePlayerColor(roomCode: String, actorUid: String, targetUid: String, colorHex: String): Result<Unit> {
        if (!TicTacToeEngine.validateColorHex(colorHex)) {
            return Result.failure(IllegalArgumentException("Invalid color hex."))
        }
        return try {
            rtdb().reference.child(ROOT_ROOMS).child(roomKey(roomCode)).commitRoomTransactionWithRetry { data ->
                val hostUid = (data.childPath("meta/hostUid").value as? String).orEmpty()
                val phase = TicTacToePhase.fromWire(data.childPath("game/phase").value as? String)
                if (actorUid != hostUid) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Only the room creator can change colors.", retryable = false)
                }
                if (phase != TicTacToePhase.WAITING) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Colors are locked once the series starts.", retryable = false)
                }
                val xUid = (data.childPath("game/xUid").value as? String).orEmpty()
                val oUid = (data.childPath("game/oUid").value as? String).orEmpty()
                val updates = mutableMapOf<String, Any?>(
                    "meta/updatedAt" to ServerValue.TIMESTAMP,
                    "meta/lastActivityAt" to ServerValue.TIMESTAMP,
                    "players/$targetUid/colorHex" to colorHex
                )
                if (targetUid == xUid) updates["game/xColorHex"] = colorHex
                if (targetUid == oUid) updates["game/oColorHex"] = colorHex
                data.applyPathUpdates(updates)
                RoomTxOutcome.Applied
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun startMatch(roomCode: String, actorUid: String): Result<Unit> {
        return try {
            val nowMs = System.currentTimeMillis()
            rtdb().reference.child(ROOT_ROOMS).child(roomKey(roomCode)).commitRoomTransactionWithRetry { data ->
                val hostUid = (data.childPath("meta/hostUid").value as? String).orEmpty()
                val phase = TicTacToePhase.fromWire(data.childPath("game/phase").value as? String)
                if (actorUid != hostUid) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Only the host can start the series.", retryable = false)
                }
                if (phase != TicTacToePhase.WAITING) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Applied
                }
                val playerUids = data.childPath("players").children.mapNotNull { it.key }
                if (playerUids.size < 2) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Waiting for a second player to join.", retryable = false)
                }
                var xUid = (data.childPath("game/xUid").value as? String).orEmpty()
                var oUid = (data.childPath("game/oUid").value as? String).orEmpty()
                if (xUid.isBlank() || oUid.isBlank()) {
                    xUid = playerUids[0]
                    oUid = playerUids[1]
                }
                val boardSize = (data.childPath("game/boardSize").value as? Number)?.toInt() ?: 3
                val winLength = TicTacToeEngine.normalizeWinLength(
                    boardSize,
                    (data.childPath("game/winLength").value as? Number)?.toInt() ?: 3
                )
                val firstTurnMode = TicTacToeFirstTurnMode.fromWire(data.childPath("meta/firstTurnMode").value as? String)
                val starter = if (firstTurnMode == TicTacToeFirstTurnMode.RANDOM) {
                    if (secureRandom.nextBoolean()) TicTacToeSymbol.X else TicTacToeSymbol.O
                } else {
                    TicTacToeSymbol.X
                }
                data.applyPathUpdates(
                    mapOf(
                        "meta/status" to "playing",
                        "meta/updatedAt" to ServerValue.TIMESTAMP,
                        "meta/lastActivityAt" to ServerValue.TIMESTAMP,
                        "game/phase" to TicTacToePhase.PLAYING.wire,
                        "game/xUid" to xUid,
                        "game/oUid" to oUid,
                        "game/boardSize" to boardSize,
                        "game/winLength" to winLength,
                        "game/currentRound" to 1,
                        "game/board" to TicTacToeEngine.emptyBoard(boardSize),
                        "game/round1Starter" to starter.wire,
                        "game/turn" to starter.wire,
                        "game/moveSeq" to 0,
                        "game/xWins" to 0,
                        "game/oWins" to 0,
                        "game/draws" to 0,
                        "game/roundHistory" to emptyList<Map<String, Any>>(),
                        "game/winningLine" to emptyList<Int>(),
                        "game/lastMoveIndex" to -1,
                        "game/roundEndedAtMs" to 0L,
                        "game/turnStartedAtMs" to nowMs,
                        "game/startedAtMs" to nowMs,
                        "game/pendingOffer" to null,
                        "game/lastOfferResponse" to null,
                        "game/seriesWinnerUid" to "",
                        "game/resultReason" to "",
                        "game/endReason" to ""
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

    suspend fun submitMove(
        roomCode: String,
        actorUid: String,
        cellIndex: Int,
        expectedMoveSeq: Int
    ): Result<Unit> {
        return try {
            val nowMs = System.currentTimeMillis()
            rtdb().reference.child(ROOT_ROOMS).child(roomKey(roomCode)).commitRoomTransactionWithRetry { data ->
                val metaStatus = (data.childPath("meta/status").value as? String).orEmpty()
                if (!metaStatus.equals("playing", ignoreCase = true)) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Match is not active.", retryable = false)
                }
                val gameData = parseGameDataFromMutable(data.childPath("game"))
                val currentState = gameData.toSeriesState()
                val outcome = TicTacToeEngine.applyMove(
                    state = currentState,
                    cellIndex = cellIndex,
                    actorUid = actorUid,
                    expectedMoveSeq = expectedMoveSeq,
                    nowMs = nowMs
                )
                when (outcome) {
                    is TicTacToeMoveResult.Rejected -> RoomTxOutcome.Abort(outcome.reason, retryable = false)
                    is TicTacToeMoveResult.Applied -> {
                        val next = outcome.state
                        val updates = mutableMapOf<String, Any?>(
                            "meta/status" to next.phase.toMetaStatusLowercase(),
                            "meta/updatedAt" to ServerValue.TIMESTAMP,
                            "meta/lastActivityAt" to ServerValue.TIMESTAMP,
                            "game/phase" to next.phase.wire,
                            "game/board" to next.board,
                            "game/turn" to next.turn.wire,
                            "game/moveSeq" to next.moveSeq.coerceAtLeast(0),
                            "game/xWins" to next.xWins,
                            "game/oWins" to next.oWins,
                            "game/draws" to next.draws,
                            "game/winningLine" to next.winningLine,
                            "game/lastMoveIndex" to next.lastMoveIndex,
                            "game/roundEndedAtMs" to next.roundEndedAtMs,
                            "game/turnStartedAtMs" to if (next.phase == TicTacToePhase.PLAYING) nowMs else 0L
                        )
                        if (outcome.roundEnded) {
                            updates["game/roundHistory"] = next.roundHistory.map { rec ->
                                mapOf(
                                    "round" to rec.round,
                                    "winner" to rec.winner,
                                    "moves" to rec.moves,
                                    "winCells" to rec.winCells,
                                    "starter" to rec.starter
                                )
                            }
                        }
                        if (outcome.seriesEnded) {
                            updates["game/seriesWinnerUid"] = next.seriesWinnerUid
                            updates["game/pendingOffer"] = null
                            updates["game/endReason"] = "SERIES_COMPLETE"
                            updates["game/resultReason"] = when {
                                next.xWins > next.oWins -> "Series Complete (${next.xWins}–${next.oWins})"
                                next.oWins > next.xWins -> "Series Complete (${next.oWins}–${next.xWins})"
                                else -> "Tied Series (${next.xWins}–${next.oWins})"
                            }
                        }
                        data.applyPathUpdates(updates)
                        RoomTxOutcome.Applied
                    }
                }
            }
            Result.success(Unit)
        } catch (e: NonRetryableRoomConflict) {
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "submitMove failed", e)
            Result.failure(e)
        }
    }

    suspend fun advanceRound(roomCode: String, expectedRound: Int): Result<Unit> {
        return try {
            val nowMs = System.currentTimeMillis()
            rtdb().reference.child(ROOT_ROOMS).child(roomKey(roomCode)).commitRoomTransactionWithRetry { data ->
                val gameData = parseGameDataFromMutable(data.childPath("game"))
                if (gameData.phaseEnum != TicTacToePhase.ROUND_OVER) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Applied
                }
                if (gameData.currentRound != expectedRound) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Applied
                }
                val next = TicTacToeEngine.advanceToNextRound(gameData.toSeriesState())
                data.applyPathUpdates(
                    mapOf(
                        "meta/status" to next.phase.toMetaStatusLowercase(),
                        "meta/updatedAt" to ServerValue.TIMESTAMP,
                        "meta/lastActivityAt" to ServerValue.TIMESTAMP,
                        "game/phase" to next.phase.wire,
                        "game/currentRound" to next.currentRound,
                        "game/board" to next.board,
                        "game/turn" to next.turn.wire,
                        "game/winningLine" to emptyList<Int>(),
                        "game/lastMoveIndex" to -1,
                        "game/roundEndedAtMs" to 0L,
                        "game/turnStartedAtMs" to if (next.phase == TicTacToePhase.PLAYING) nowMs else 0L,
                        "game/seriesWinnerUid" to next.seriesWinnerUid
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

    suspend fun rematchSeries(
        roomCode: String,
        actorUid: String,
        newTotalRounds: TicTacToeSeriesLength? = null,
        newBoardSize: TicTacToeBoardSize? = null,
        newWinLength: Int? = null
    ): Result<Unit> {
        return try {
            val nowMs = System.currentTimeMillis()
            rtdb().reference.child(ROOT_ROOMS).child(roomKey(roomCode)).commitRoomTransactionWithRetry { data ->
                if (data.childPath("players/$actorUid").value == null) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("You are not seated in this room.", retryable = false)
                }
                val gameData = parseGameDataFromMutable(data.childPath("game"))
                val targetSize = newBoardSize?.size ?: gameData.boardSize
                val targetWinLen = TicTacToeEngine.normalizeWinLength(targetSize, newWinLength ?: gameData.winLength)
                val targetRounds = newTotalRounds?.rounds ?: gameData.totalRounds
                val nextStarter = gameData.round1StarterEnum.opposite
                data.applyPathUpdates(
                    mapOf(
                        "meta/status" to "playing",
                        "meta/updatedAt" to ServerValue.TIMESTAMP,
                        "meta/lastActivityAt" to ServerValue.TIMESTAMP,
                        "game/phase" to TicTacToePhase.PLAYING.wire,
                        "game/boardSize" to targetSize,
                        "game/winLength" to targetWinLen,
                        "game/totalRounds" to targetRounds,
                        "game/currentRound" to 1,
                        "game/board" to TicTacToeEngine.emptyBoard(targetSize),
                        "game/round1Starter" to nextStarter.wire,
                        "game/turn" to nextStarter.wire,
                        "game/moveSeq" to 0,
                        "game/xWins" to 0,
                        "game/oWins" to 0,
                        "game/draws" to 0,
                        "game/roundHistory" to emptyList<Map<String, Any>>(),
                        "game/winningLine" to emptyList<Int>(),
                        "game/lastMoveIndex" to -1,
                        "game/roundEndedAtMs" to 0L,
                        "game/turnStartedAtMs" to nowMs,
                        "game/startedAtMs" to nowMs,
                        "game/pendingOffer" to null,
                        "game/lastOfferResponse" to null,
                        "game/seriesWinnerUid" to "",
                        "game/resultReason" to "",
                        "game/endReason" to "",
                        "game/rematchNonce" to (gameData.rematchNonce + 1L)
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

    // -------------------------------------------------------------------------
    // Mutual Draw / Resign Handshake (mirrors ChessRepository.kt:773-995)
    // -------------------------------------------------------------------------

    suspend fun sendOffer(
        roomCode: String,
        myUid: String,
        myDisplayName: String,
        type: String // "DRAW" | "RESIGN"
    ): Result<String> {
        return try {
            val offerId = UUID.randomUUID().toString()
            val safeName = myDisplayName.trim().ifBlank { "Player" }
            val cleanType = if (type.equals("RESIGN", ignoreCase = true)) "RESIGN" else "DRAW"
            rtdb().reference.child(ROOT_ROOMS).child(roomKey(roomCode)).commitRoomTransactionWithRetry { data ->
                val metaStatus = (data.childPath("meta/status").value as? String).orEmpty()
                val phase = TicTacToePhase.fromWire(data.childPath("game/phase").value as? String)
                if (!metaStatus.equals("playing", ignoreCase = true) || (phase != TicTacToePhase.PLAYING && phase != TicTacToePhase.ROUND_OVER)) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Series is not active.", retryable = false)
                }
                if (data.childPath("players/$myUid").value == null) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("You are not seated in this series.", retryable = false)
                }
                val existingId = (data.childPath("game/pendingOffer/offerId").value as? String).orEmpty()
                if (existingId.isNotBlank()) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("An offer is already pending.", retryable = false)
                }
                data.applyPathUpdates(
                    mapOf(
                        "meta/updatedAt" to ServerValue.TIMESTAMP,
                        "meta/lastActivityAt" to ServerValue.TIMESTAMP,
                        "game/pendingOffer" to mapOf(
                            "type" to cleanType,
                            "offeredByUid" to myUid,
                            "offeredByName" to safeName,
                            "offerId" to offerId,
                            "createdAt" to ServerValue.TIMESTAMP
                        )
                    )
                )
                RoomTxOutcome.Applied
            }
            Result.success(offerId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun cancelOffer(
        roomCode: String,
        myUid: String,
        offerId: String? = null
    ): Result<Unit> {
        return try {
            rtdb().reference.child(ROOT_ROOMS).child(roomKey(roomCode)).commitRoomTransactionWithRetry { data ->
                val offerNode = data.childPath("game/pendingOffer")
                val byUid = (offerNode.child("offeredByUid").value as? String).orEmpty()
                val existingId = (offerNode.child("offerId").value as? String).orEmpty()
                if (byUid.isBlank()) return@commitRoomTransactionWithRetry RoomTxOutcome.Applied
                if (byUid != myUid || (!offerId.isNullOrBlank() && existingId != offerId)) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Offer can no longer be cancelled.", retryable = false)
                }
                data.applyPathUpdates(
                    mapOf(
                        "meta/updatedAt" to ServerValue.TIMESTAMP,
                        "meta/lastActivityAt" to ServerValue.TIMESTAMP,
                        "game/pendingOffer" to null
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

    suspend fun respondToOffer(
        roomCode: String,
        myUid: String,
        myDisplayName: String,
        expectedOfferId: String,
        accept: Boolean
    ): Result<Unit> {
        return try {
            val safeName = myDisplayName.trim().ifBlank { "Player" }
            rtdb().reference.child(ROOT_ROOMS).child(roomKey(roomCode)).commitRoomTransactionWithRetry { data ->
                val metaStatus = (data.childPath("meta/status").value as? String).orEmpty()
                val phase = TicTacToePhase.fromWire(data.childPath("game/phase").value as? String)
                if (!metaStatus.equals("playing", ignoreCase = true) || (phase != TicTacToePhase.PLAYING && phase != TicTacToePhase.ROUND_OVER)) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Series is already finished.", retryable = false)
                }
                if (data.childPath("players/$myUid").value == null) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("You are not seated in this series.", retryable = false)
                }
                val offerNode = data.childPath("game/pendingOffer")
                val offerId = (offerNode.child("offerId").value as? String).orEmpty()
                val offerByUid = (offerNode.child("offeredByUid").value as? String).orEmpty()
                val offerType = (offerNode.child("type").value as? String).orEmpty().uppercase()
                if (offerId.isBlank() || (offerType != "DRAW" && offerType != "RESIGN")) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Offer is no longer active.", retryable = false)
                }
                if (expectedOfferId.isNotBlank() && offerId != expectedOfferId) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Offer was updated or cancelled.", retryable = false)
                }
                if (offerByUid == myUid) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Wait for your opponent to respond.", retryable = false)
                }

                val updates = mutableMapOf<String, Any?>(
                    "meta/updatedAt" to ServerValue.TIMESTAMP,
                    "meta/lastActivityAt" to ServerValue.TIMESTAMP,
                    "game/pendingOffer" to null,
                    "game/lastOfferResponse" to mapOf(
                        "status" to (if (accept) "ACCEPTED" else "DECLINED"),
                        "type" to offerType,
                        "byUid" to myUid,
                        "byName" to safeName,
                        "seq" to offerId,
                        "createdAt" to ServerValue.TIMESTAMP
                    )
                )
                if (accept) {
                    updates["meta/status"] = "finished"
                    if (offerType == "DRAW") {
                        updates["game/phase"] = TicTacToePhase.DRAW.wire
                        updates["game/seriesWinnerUid"] = ""
                        updates["game/resultReason"] = "Series Drawn (Agreed)"
                        updates["game/endReason"] = "DRAW_ACCEPTED"
                    } else {
                        updates["game/phase"] = TicTacToePhase.RESIGNED.wire
                        updates["game/seriesWinnerUid"] = myUid
                        updates["game/resultReason"] = "Resignation (Accepted)"
                        updates["game/endReason"] = "RESIGN_ACCEPTED"
                    }
                }
                data.applyPathUpdates(updates)
                RoomTxOutcome.Applied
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
            rtdb().reference.child(ROOT_ROOMS).child(roomKey(roomCode)).child("game")
                .updateChildren(
                    mapOf(
                        "lastReactionUid" to myUid,
                        "lastReactionEmoji" to emoji.take(12),
                        "lastReactionTs" to System.currentTimeMillis()
                    )
                ).await()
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
            val roomChatRef = rtdb().reference.child(ROOT_ROOMS).child(roomKey(roomCode)).child("chat")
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
        boardSize: Int,
        winLength: Int,
        totalRounds: Int
    ): Result<Unit> {
        return try {
            val cleanCode = normalizeCode(roomCode)
            val safeFrom = fromName.trim().ifBlank { "Friend" }.take(80)
            val inviteId = "${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
            rtdb().reference.child(ROOT_INVITES).child(targetUid).child(inviteId)
                .setValue(
                    mapOf(
                        "roomCode" to cleanCode,
                        "fromUid" to fromUid,
                        "fromName" to safeFrom,
                        "gameType" to GAME_TYPE,
                        "boardSize" to boardSize,
                        "winLength" to winLength,
                        "totalRounds" to totalRounds,
                        "timestamp" to System.currentTimeMillis()
                    )
                ).await()
            PushDispatcher.notifyGameInvite(
                gameType = "tictactoe",
                roomCode = cleanCode,
                senderId = fromUid,
                senderName = safeFrom,
                recipientUids = listOf(targetUid),
                preview = "Join my Tic Tac Toe series #$cleanCode (${boardSize}×${boardSize} • $winLength-in-row • $totalRounds Rd)"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun leaveOrCloseRoom(roomCode: String, uid: String) {
        detachPresence()
        runCatching {
            val ref = rtdb().reference.child(ROOT_ROOMS).child(roomKey(roomCode))
            ref.commitRoomTransactionWithRetry { data ->
                val hostUid = (data.childPath("meta/hostUid").value as? String).orEmpty()
                val status = (data.childPath("meta/status").value as? String).orEmpty().lowercase()
                val phase = TicTacToePhase.fromWire(data.childPath("game/phase").value as? String)
                if (status == "waiting") {
                    if (uid == hostUid) {
                        data.applyPathUpdates(
                            mapOf(
                                "meta/status" to "closed",
                                "meta/closedReason" to "Host closed the room.",
                                "meta/updatedAt" to ServerValue.TIMESTAMP,
                                "connected/$uid" to null
                            )
                        )
                    } else {
                        val xUid = (data.childPath("game/xUid").value as? String).orEmpty()
                        val oUid = (data.childPath("game/oUid").value as? String).orEmpty()
                        val updates = mutableMapOf<String, Any?>(
                            "players/$uid" to null,
                            "connected/$uid" to null,
                            "meta/updatedAt" to ServerValue.TIMESTAMP
                        )
                        if (uid == xUid) updates["game/xUid"] = ""
                        if (uid == oUid) updates["game/oUid"] = ""
                        data.applyPathUpdates(updates)
                    }
                } else if (!phase.isSeriesOver) {
                    data.applyPathUpdates(
                        mapOf(
                            "connected/$uid" to false,
                            "meta/updatedAt" to ServerValue.TIMESTAMP
                        )
                    )
                } else {
                    data.applyPathUpdates(mapOf("connected/$uid" to null))
                }
                RoomTxOutcome.Applied
            }
        }
    }

    fun attachPresence(roomCode: String, uid: String) {
        detachPresence()
        runCatching {
            val db = rtdb()
            val connectedInfoRef = db.getReference(".info/connected")
            val nodeRef = db.reference.child(ROOT_ROOMS).child(roomKey(roomCode)).child("connected").child(uid)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    if (snapshot.value == true) {
                        nodeRef.onDisconnect().removeValue()
                        nodeRef.setValue(true)
                    }
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "Presence cancelled: ${error.message}")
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
        runCatching { activePresenceNodeRef?.removeValue() }
        activePresenceConnectedRef = null
        activePresenceListener = null
        activePresenceNodeRef = null
    }

    fun observeRoom(roomCode: String): Flow<TicTacToeRoom?> = callbackFlow {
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
                    return
                }
                trySend(parseRoom(snapshot, normalizeCode(roomCode)))
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "observeRoom($roomCode) cancelled: ${error.message}")
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { runCatching { ref.removeEventListener(listener) } }
    }

    fun observeOpenRooms(): Flow<List<TicTacToeOpenRoomSummary>> = callbackFlow {
        val ref = runCatching { rtdb().reference.child(ROOT_ROOMS).orderByChild("meta/status").equalTo("waiting") }.getOrNull()
        if (ref == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val nowMs = System.currentTimeMillis()
                val list = mutableListOf<TicTacToeOpenRoomSummary>()
                for (child in snapshot.children) {
                    val key = child.key ?: continue
                    if (!key.startsWith(KEY_PREFIX)) continue
                    val cleanCode = key.removePrefix(KEY_PREFIX)
                    val room = parseRoom(child, cleanCode)
                    if (!room.meta.status.equals("waiting", ignoreCase = true)) continue
                    if (room.game.phaseEnum != TicTacToePhase.WAITING) continue
                    if (room.players.isEmpty() || room.players.size >= 2) continue
                    val age = nowMs - room.meta.updatedAt.coerceAtLeast(room.meta.createdAt)
                    if (age > OPEN_ROOM_STALE_MS) continue
                    val host = room.players[room.meta.hostUid] ?: room.orderedPlayers.firstOrNull() ?: continue
                    list.add(
                        TicTacToeOpenRoomSummary(
                            roomCode = cleanCode,
                            hostName = host.bestName,
                            boardSize = room.game.boardSize,
                            winLength = room.game.winLength,
                            totalRounds = room.game.totalRounds,
                            playerCount = room.players.size,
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

    private fun parseGameDataFromMutable(gameNode: com.google.firebase.database.MutableData): TicTacToeGameData {
        val boardSize = (gameNode.child("boardSize").value as? Number)?.toInt() ?: 3
        val winLength = TicTacToeEngine.normalizeWinLength(boardSize, (gameNode.child("winLength").value as? Number)?.toInt() ?: 3)
        val history = mutableListOf<TicTacToeRoundRecord>()
        gameNode.child("roundHistory").children.forEach { rec ->
            val roundNum = (rec.child("round").value as? Number)?.toInt() ?: return@forEach
            val winCells = rec.child("winCells").children.mapNotNull { (it.value as? Number)?.toInt() }
            history.add(
                TicTacToeRoundRecord(
                    round = roundNum,
                    winner = (rec.child("winner").value as? String).orEmpty().ifBlank { "DRAW" },
                    moves = (rec.child("moves").value as? Number)?.toInt() ?: 0,
                    winCells = winCells,
                    starter = (rec.child("starter").value as? String).orEmpty().ifBlank { "X" }
                )
            )
        }
        val winLine = gameNode.child("winningLine").children.mapNotNull { (it.value as? Number)?.toInt() }
        return TicTacToeGameData(
            phase = (gameNode.child("phase").value as? String).orEmpty().ifBlank { TicTacToePhase.WAITING.wire },
            boardSize = boardSize,
            winLength = winLength,
            totalRounds = ((gameNode.child("totalRounds").value as? Number)?.toInt() ?: 10).coerceIn(5, 25),
            currentRound = ((gameNode.child("currentRound").value as? Number)?.toInt() ?: 1).coerceAtLeast(1),
            board = TicTacToeEngine.normalizeBoard(gameNode.child("board").value as? String, boardSize),
            xUid = (gameNode.child("xUid").value as? String).orEmpty(),
            oUid = (gameNode.child("oUid").value as? String).orEmpty(),
            xColorHex = (gameNode.child("xColorHex").value as? String).orEmpty().ifBlank { TTT_DEFAULT_X_COLOR_HEX },
            oColorHex = (gameNode.child("oColorHex").value as? String).orEmpty().ifBlank { TTT_DEFAULT_O_COLOR_HEX },
            round1Starter = (gameNode.child("round1Starter").value as? String).orEmpty().ifBlank { "X" },
            turn = (gameNode.child("turn").value as? String).orEmpty().ifBlank { "X" },
            moveSeq = ((gameNode.child("moveSeq").value as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            xWins = ((gameNode.child("xWins").value as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            oWins = ((gameNode.child("oWins").value as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            draws = ((gameNode.child("draws").value as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            roundHistory = history.sortedBy { it.round },
            winningLine = winLine,
            lastMoveIndex = (gameNode.child("lastMoveIndex").value as? Number)?.toInt() ?: -1,
            roundEndedAtMs = (gameNode.child("roundEndedAtMs").value as? Number)?.toLong() ?: 0L,
            turnStartedAtMs = (gameNode.child("turnStartedAtMs").value as? Number)?.toLong() ?: 0L,
            seriesWinnerUid = (gameNode.child("seriesWinnerUid").value as? String).orEmpty(),
            startedAtMs = (gameNode.child("startedAtMs").value as? Number)?.toLong() ?: 0L,
            resultReason = (gameNode.child("resultReason").value as? String).orEmpty(),
            endReason = (gameNode.child("endReason").value as? String).orEmpty(),
            rematchNonce = (gameNode.child("rematchNonce").value as? Number)?.toLong() ?: 0L
        )
    }

    fun parseRoom(snapshot: DataSnapshot, fallbackCode: String): TicTacToeRoom {
        val metaSnap = snapshot.child("meta")
        val meta = TicTacToeRoomMeta(
            roomCode = (metaSnap.child("roomCode").value as? String)?.ifBlank { fallbackCode } ?: fallbackCode,
            hostUid = (metaSnap.child("hostUid").value as? String).orEmpty(),
            status = (metaSnap.child("status").value as? String)?.lowercase().orEmpty().ifBlank { "waiting" },
            gameType = (metaSnap.child("gameType").value as? String).orEmpty().ifBlank { GAME_TYPE },
            createdAt = (metaSnap.child("createdAt").value as? Number)?.toLong() ?: 0L,
            updatedAt = ((metaSnap.child("updatedAt").value as? Number)?.toLong()
                ?: (metaSnap.child("lastActivityAt").value as? Number)?.toLong() ?: 0L),
            closedReason = (metaSnap.child("closedReason").value as? String).orEmpty(),
            firstTurnMode = (metaSnap.child("firstTurnMode").value as? String).orEmpty().ifBlank { TicTacToeFirstTurnMode.RANDOM.wire },
            lastSeatChange = RoomSeatChangeEvent.fromSnapshot(metaSnap.child("lastSeatChange"))
        )

        val players = LinkedHashMap<String, TicTacToePlayer>()
        snapshot.child("players").children.forEach { pChild ->
            val uid = pChild.key ?: return@forEach
            val dName = (pChild.child("displayName").value as? String).orEmpty()
            val uName = (pChild.child("username").value as? String).orEmpty()
            val sym = (pChild.child("symbol").value as? String).orEmpty().ifBlank {
                if (players.isEmpty()) "X" else "O"
            }
            players[uid] = TicTacToePlayer(
                uid = uid,
                displayName = dName,
                username = uName,
                avatarUrl = (pChild.child("avatarUrl").value as? String).orEmpty(),
                seatIndex = (pChild.child("seatIndex").value as? Number)?.toInt() ?: players.size,
                symbol = sym,
                colorHex = (pChild.child("colorHex").value as? String).orEmpty().ifBlank {
                    if (sym == "X") TTT_DEFAULT_X_COLOR_HEX else TTT_DEFAULT_O_COLOR_HEX
                },
                initial = (pChild.child("initial").value as? String).orEmpty().ifBlank { buildInitials(dName, uName) }
            )
        }

        val connected = LinkedHashMap<String, Boolean>()
        snapshot.child("connected").children.forEach { cChild ->
            val uid = cChild.key ?: return@forEach
            connected[uid] = cChild.value == true
        }

        val gameSnap = snapshot.child("game")
        val boardSize = (gameSnap.child("boardSize").value as? Number)?.toInt() ?: 3
        val winLength = TicTacToeEngine.normalizeWinLength(
            boardSize,
            (gameSnap.child("winLength").value as? Number)?.toInt() ?: 3
        )
        val history = mutableListOf<TicTacToeRoundRecord>()
        gameSnap.child("roundHistory").children.forEach { rec ->
            val roundNum = (rec.child("round").value as? Number)?.toInt() ?: return@forEach
            val winCells = rec.child("winCells").children.mapNotNull { (it.value as? Number)?.toInt() }
            history.add(
                TicTacToeRoundRecord(
                    round = roundNum,
                    winner = (rec.child("winner").value as? String).orEmpty().ifBlank { "DRAW" },
                    moves = (rec.child("moves").value as? Number)?.toInt() ?: 0,
                    winCells = winCells,
                    starter = (rec.child("starter").value as? String).orEmpty().ifBlank { "X" }
                )
            )
        }
        val winLine = gameSnap.child("winningLine").children.mapNotNull { (it.value as? Number)?.toInt() }

        val offerSnap = gameSnap.child("pendingOffer")
        val pendingOffer = if (offerSnap.exists()) {
            val id = (offerSnap.child("offerId").value as? String).orEmpty()
            val type = (offerSnap.child("type").value as? String).orEmpty()
            if (id.isNotBlank() && type.isNotBlank()) {
                TicTacToePendingOffer(
                    type = type,
                    offeredByUid = (offerSnap.child("offeredByUid").value as? String).orEmpty(),
                    offeredByName = (offerSnap.child("offeredByName").value as? String).orEmpty(),
                    offerId = id,
                    createdAt = (offerSnap.child("createdAt").value as? Number)?.toLong() ?: 0L
                )
            } else null
        } else null

        val respSnap = gameSnap.child("lastOfferResponse")
        val lastOfferResponse = if (respSnap.exists()) {
            val status = (respSnap.child("status").value as? String).orEmpty()
            if (status.isNotBlank()) {
                TicTacToeOfferResponse(
                    status = status,
                    type = (respSnap.child("type").value as? String).orEmpty(),
                    byUid = (respSnap.child("byUid").value as? String).orEmpty(),
                    byName = (respSnap.child("byName").value as? String).orEmpty(),
                    seq = (respSnap.child("seq").value as? String).orEmpty(),
                    createdAt = (respSnap.child("createdAt").value as? Number)?.toLong() ?: 0L
                )
            } else null
        } else null

        val game = TicTacToeGameData(
            phase = (gameSnap.child("phase").value as? String).orEmpty().ifBlank { TicTacToePhase.WAITING.wire },
            boardSize = boardSize,
            winLength = winLength,
            totalRounds = ((gameSnap.child("totalRounds").value as? Number)?.toInt() ?: 10).coerceIn(5, 25),
            currentRound = ((gameSnap.child("currentRound").value as? Number)?.toInt() ?: 1).coerceAtLeast(1),
            board = TicTacToeEngine.normalizeBoard(gameSnap.child("board").value as? String, boardSize),
            xUid = (gameSnap.child("xUid").value as? String).orEmpty(),
            oUid = (gameSnap.child("oUid").value as? String).orEmpty(),
            xColorHex = (gameSnap.child("xColorHex").value as? String).orEmpty().ifBlank { TTT_DEFAULT_X_COLOR_HEX },
            oColorHex = (gameSnap.child("oColorHex").value as? String).orEmpty().ifBlank { TTT_DEFAULT_O_COLOR_HEX },
            round1Starter = (gameSnap.child("round1Starter").value as? String).orEmpty().ifBlank { "X" },
            turn = (gameSnap.child("turn").value as? String).orEmpty().ifBlank { "X" },
            moveSeq = ((gameSnap.child("moveSeq").value as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            xWins = ((gameSnap.child("xWins").value as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            oWins = ((gameSnap.child("oWins").value as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            draws = ((gameSnap.child("draws").value as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            roundHistory = history.sortedBy { it.round },
            winningLine = winLine,
            lastMoveIndex = (gameSnap.child("lastMoveIndex").value as? Number)?.toInt() ?: -1,
            roundEndedAtMs = (gameSnap.child("roundEndedAtMs").value as? Number)?.toLong() ?: 0L,
            turnStartedAtMs = (gameSnap.child("turnStartedAtMs").value as? Number)?.toLong() ?: 0L,
            pendingOffer = pendingOffer,
            lastOfferResponse = lastOfferResponse,
            seriesWinnerUid = (gameSnap.child("seriesWinnerUid").value as? String).orEmpty(),
            startedAtMs = (gameSnap.child("startedAtMs").value as? Number)?.toLong() ?: 0L,
            resultReason = (gameSnap.child("resultReason").value as? String).orEmpty(),
            endReason = (gameSnap.child("endReason").value as? String).orEmpty(),
            rematchNonce = (gameSnap.child("rematchNonce").value as? Number)?.toLong() ?: 0L,
            lastReactionUid = (gameSnap.child("lastReactionUid").value as? String).orEmpty(),
            lastReactionEmoji = (gameSnap.child("lastReactionEmoji").value as? String).orEmpty(),
            lastReactionTs = (gameSnap.child("lastReactionTs").value as? Number)?.toLong() ?: 0L
        )

        val chat = mutableListOf<TicTacToeChatMessage>()
        snapshot.child("chat").children.forEach { mChild ->
            val id = mChild.key ?: return@forEach
            chat.add(
                TicTacToeChatMessage(
                    id = id,
                    senderUid = (mChild.child("senderUid").value as? String).orEmpty(),
                    senderName = (mChild.child("senderName").value as? String).orEmpty(),
                    text = (mChild.child("text").value as? String).orEmpty(),
                    stickerId = (mChild.child("stickerId").value as? String).orEmpty(),
                    isSystem = mChild.child("isSystem").value == true,
                    timestamp = (mChild.child("timestamp").value as? Number)?.toLong() ?: 0L
                )
            )
        }

        return TicTacToeRoom(
            meta = meta,
            players = players,
            connected = connected,
            game = game,
            chat = chat.sortedBy { it.timestamp }
        )
    }
}
