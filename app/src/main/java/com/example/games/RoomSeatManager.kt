package com.example.games

import androidx.compose.runtime.Immutable
import com.example.chess.ChessPlayer
import com.example.chess.ChessRoomStatus
import com.example.chess.ChessSide
import com.example.ludo.LudoEngine
import com.example.ludo.LudoPlayer
import com.example.ludo.LudoRoomStatus
import com.example.ludo.LudoSeat
import com.example.snakes.SnakesPlayer
import com.example.snakes.SnakesRoomStatus
import com.example.snakes.SnakesSeat
import com.example.tictactoe.TicTacToePhase
import com.example.tictactoe.TicTacToeSymbol
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.MutableData

enum class FirstTurnMode(val wire: String, val label: String) {
    RANDOM("RANDOM", "Random"),
    SEAT_ORDER("SEAT_ORDER", "#1 Seat");

    fun toggled(): FirstTurnMode = if (this == RANDOM) SEAT_ORDER else RANDOM

    companion object {
        fun fromWire(raw: String?): FirstTurnMode =
            if (raw.equals(SEAT_ORDER.wire, ignoreCase = true)) SEAT_ORDER else RANDOM
    }
}

@Immutable
data class RoomSeatChangeEvent(
    val seq: Long = 0L,
    val type: String = "",
    val byUid: String = "",
    val affectedUids: List<String> = emptyList(),
    val summary: String = "",
    val timestamp: Long = 0L
) {
    fun toWireMap(): Map<String, Any> = mapOf(
        "seq" to seq,
        "type" to type,
        "byUid" to byUid,
        "affectedUids" to affectedUids,
        "summary" to summary,
        "timestamp" to timestamp
    )

    companion object {
        const val TYPE_ASSIGN = "ASSIGN"
        const val TYPE_SWAP = "SWAP"
        const val TYPE_REORDER = "REORDER"
        const val TYPE_SIDE_SWAP = "SIDE_SWAP"

        fun fromSnapshot(snap: DataSnapshot): RoomSeatChangeEvent? {
            if (!snap.exists()) return null
            val seq = (snap.child("seq").value as? Number)?.toLong() ?: 0L
            val summary = (snap.child("summary").value as? String)?.trim().orEmpty()
            if (seq <= 0L && summary.isBlank()) return null
            val affected = snap.child("affectedUids").children
                .mapNotNull { it.value as? String }
                .filter { it.isNotBlank() }
            return RoomSeatChangeEvent(
                seq = seq,
                type = (snap.child("type").value as? String)?.trim().orEmpty(),
                byUid = (snap.child("byUid").value as? String)?.trim().orEmpty(),
                affectedUids = affected,
                summary = summary,
                timestamp = (snap.child("timestamp").value as? Number)?.toLong() ?: 0L
            )
        }

        fun nextSeqFromMutable(metaData: MutableData): Long {
            val current = (metaData.child("lastSeatChange").child("seq").value as? Number)?.toLong() ?: 0L
            return current + 1L
        }
    }
}

sealed class SeatPlanResult<out T> {
    data class Applied<T>(val value: T) : SeatPlanResult<T>()
    data class NoChange(val message: String = "") : SeatPlanResult<Nothing>()
    data class Rejected(val reason: String) : SeatPlanResult<Nothing>()
}

@Immutable
data class LudoSeatMutation(
    val updatedSeats: Map<String, Int>,
    val event: RoomSeatChangeEvent,
    val hasCustomSeatOrder: Boolean = true
)

@Immutable
data class SnakesSeatMutation(
    val updatedSeats: Map<String, Int>,
    val updatedColors: Map<String, Int>,
    val event: RoomSeatChangeEvent,
    val hasCustomSeatOrder: Boolean = true
)

@Immutable
data class ChessSideSwapMutation(
    val updatedSides: Map<String, ChessSide>,
    val newWhiteUid: String,
    val newBlackUid: String,
    val event: RoomSeatChangeEvent
)

@Immutable
data class TicTacToeSideSwapMutation(
    val updatedSymbols: Map<String, TicTacToeSymbol>,
    val newXUid: String,
    val newOUid: String,
    val newXColorHex: String,
    val newOColorHex: String,
    val event: RoomSeatChangeEvent
)

object RoomSeatPlanner {

    const val ERR_HOST_ONLY = "Only the room creator can change colors"
    const val ERR_LOCKED_STARTED = "Colors are locked once the match starts"
    const val ERR_PLAYER_LEFT = "Player left the room"
    const val ERR_INVALID_COLOR = "That color isn't available for this room size"
    const val ERR_INVALID_SEAT = "That seat position isn't available for this room size"

    private fun shortName(username: String, displayName: String, fallback: String): String {
        val cleanHandle = username.trim().removePrefix("@")
        return when {
            cleanHandle.isNotBlank() -> "@$cleanHandle"
            displayName.trim().isNotBlank() -> displayName.trim()
            else -> fallback
        }
    }

    // -------------------------------------------------------------------------
    // LUDO (color & board corner/yard/start/home-lane strictly coupled to seat)
    // -------------------------------------------------------------------------

    fun planLudoColorAssign(
        hostUid: String,
        status: LudoRoomStatus,
        maxPlayers: Int,
        players: Map<String, LudoPlayer>,
        actorUid: String,
        targetUid: String,
        targetSeat: Int,
        prevEventSeq: Long,
        nowMs: Long
    ): SeatPlanResult<LudoSeatMutation> {
        if (actorUid.isBlank() || actorUid != hostUid) {
            return SeatPlanResult.Rejected(ERR_HOST_ONLY)
        }
        if (status != LudoRoomStatus.WAITING) {
            return SeatPlanResult.Rejected(ERR_LOCKED_STARTED)
        }
        val allowedSeats = LudoEngine.seatOrderForMaxPlayers(maxPlayers.coerceIn(2, 6))
        if (targetSeat !in allowedSeats) {
            return SeatPlanResult.Rejected(ERR_INVALID_COLOR)
        }
        val activePlayers = players.values.filter { !it.isLeft }
        val targetPlayer = activePlayers.firstOrNull { it.uid == targetUid }
            ?: return SeatPlanResult.Rejected(ERR_PLAYER_LEFT)

        if (targetPlayer.seat == targetSeat) {
            return SeatPlanResult.NoChange()
        }

        val actorName = activePlayers.firstOrNull { it.uid == actorUid }
            ?.let { shortName(it.username, it.displayName, "Host") } ?: "Host"
        val targetName = shortName(targetPlayer.username, targetPlayer.displayName, "Player")
        val occupant = activePlayers.firstOrNull { it.seat == targetSeat && it.uid != targetUid }
        val targetColorLabel = LudoSeat.fromIndex(targetSeat).label

        return if (occupant != null) {
            val otherName = shortName(occupant.username, occupant.displayName, "Player")
            SeatPlanResult.Applied(
                LudoSeatMutation(
                    updatedSeats = mapOf(
                        targetPlayer.uid to targetSeat,
                        occupant.uid to targetPlayer.seat
                    ),
                    event = RoomSeatChangeEvent(
                        seq = prevEventSeq + 1L,
                        type = RoomSeatChangeEvent.TYPE_SWAP,
                        byUid = actorUid,
                        affectedUids = listOf(targetPlayer.uid, occupant.uid),
                        summary = "$actorName swapped $targetName & $otherName",
                        timestamp = nowMs
                    )
                )
            )
        } else {
            SeatPlanResult.Applied(
                LudoSeatMutation(
                    updatedSeats = mapOf(targetPlayer.uid to targetSeat),
                    event = RoomSeatChangeEvent(
                        seq = prevEventSeq + 1L,
                        type = RoomSeatChangeEvent.TYPE_ASSIGN,
                        byUid = actorUid,
                        affectedUids = listOf(targetPlayer.uid),
                        summary = "$actorName assigned $targetName to $targetColorLabel",
                        timestamp = nowMs
                    )
                )
            )
        }
    }

    fun planLudoPlayerSwap(
        hostUid: String,
        status: LudoRoomStatus,
        players: Map<String, LudoPlayer>,
        actorUid: String,
        uidA: String,
        uidB: String,
        prevEventSeq: Long,
        nowMs: Long
    ): SeatPlanResult<LudoSeatMutation> {
        if (actorUid.isBlank() || actorUid != hostUid) {
            return SeatPlanResult.Rejected(ERR_HOST_ONLY)
        }
        if (status != LudoRoomStatus.WAITING) {
            return SeatPlanResult.Rejected(ERR_LOCKED_STARTED)
        }
        if (uidA.isBlank() || uidB.isBlank() || uidA == uidB) {
            return SeatPlanResult.NoChange()
        }
        val activePlayers = players.values.filter { !it.isLeft }
        val playerA = activePlayers.firstOrNull { it.uid == uidA }
            ?: return SeatPlanResult.Rejected(ERR_PLAYER_LEFT)
        val playerB = activePlayers.firstOrNull { it.uid == uidB }
            ?: return SeatPlanResult.Rejected(ERR_PLAYER_LEFT)

        val actorName = activePlayers.firstOrNull { it.uid == actorUid }
            ?.let { shortName(it.username, it.displayName, "Host") } ?: "Host"
        val nameA = shortName(playerA.username, playerA.displayName, "Player")
        val nameB = shortName(playerB.username, playerB.displayName, "Player")

        return SeatPlanResult.Applied(
            LudoSeatMutation(
                updatedSeats = mapOf(
                    playerA.uid to playerB.seat,
                    playerB.uid to playerA.seat
                ),
                event = RoomSeatChangeEvent(
                    seq = prevEventSeq + 1L,
                    type = RoomSeatChangeEvent.TYPE_SWAP,
                    byUid = actorUid,
                    affectedUids = listOf(playerA.uid, playerB.uid),
                    summary = "$actorName swapped $nameA & $nameB",
                    timestamp = nowMs
                )
            )
        )
    }

    fun resolveLudoStartingSeat(
        activeSeats: List<Int>,
        firstTurnMode: FirstTurnMode,
        randomPicker: (List<Int>) -> Int
    ): Int {
        if (activeSeats.isEmpty()) return 0
        return when (firstTurnMode) {
            FirstTurnMode.SEAT_ORDER -> activeSeats.minOrNull() ?: activeSeats.first()
            FirstTurnMode.RANDOM -> randomPicker(activeSeats)
        }
    }

    // -------------------------------------------------------------------------
    // SNAKES & LADDERS (independent colorIndex 0..5 vs turn-order seat 0..N-1)
    // -------------------------------------------------------------------------

    fun planSnakesColorAssign(
        hostUid: String,
        status: SnakesRoomStatus,
        players: Map<String, SnakesPlayer>,
        actorUid: String,
        targetUid: String,
        targetColorIndex: Int,
        prevEventSeq: Long,
        nowMs: Long
    ): SeatPlanResult<SnakesSeatMutation> {
        if (actorUid.isBlank() || actorUid != hostUid) {
            return SeatPlanResult.Rejected(ERR_HOST_ONLY)
        }
        if (status != SnakesRoomStatus.WAITING) {
            return SeatPlanResult.Rejected(ERR_LOCKED_STARTED)
        }
        if (targetColorIndex !in 0..5) {
            return SeatPlanResult.Rejected(ERR_INVALID_COLOR)
        }
        val activePlayers = players.values.filter { !it.isLeft }
        val targetPlayer = activePlayers.firstOrNull { it.uid == targetUid }
            ?: return SeatPlanResult.Rejected(ERR_PLAYER_LEFT)

        if (targetPlayer.colorIndex == targetColorIndex) {
            return SeatPlanResult.NoChange()
        }

        val actorName = activePlayers.firstOrNull { it.uid == actorUid }
            ?.let { shortName(it.username, it.displayName, "Host") } ?: "Host"
        val targetName = shortName(targetPlayer.username, targetPlayer.displayName, "Player")
        val occupant = activePlayers.firstOrNull { it.colorIndex == targetColorIndex && it.uid != targetUid }
        val colorLabel = SnakesSeat.fromIndex(targetColorIndex).label

        return if (occupant != null) {
            val otherName = shortName(occupant.username, occupant.displayName, "Player")
            SeatPlanResult.Applied(
                SnakesSeatMutation(
                    updatedSeats = emptyMap(),
                    updatedColors = mapOf(
                        targetPlayer.uid to targetColorIndex,
                        occupant.uid to targetPlayer.colorIndex
                    ),
                    event = RoomSeatChangeEvent(
                        seq = prevEventSeq + 1L,
                        type = RoomSeatChangeEvent.TYPE_SWAP,
                        byUid = actorUid,
                        affectedUids = listOf(targetPlayer.uid, occupant.uid),
                        summary = "$actorName swapped $targetName & $otherName colors",
                        timestamp = nowMs
                    )
                )
            )
        } else {
            SeatPlanResult.Applied(
                SnakesSeatMutation(
                    updatedSeats = emptyMap(),
                    updatedColors = mapOf(targetPlayer.uid to targetColorIndex),
                    event = RoomSeatChangeEvent(
                        seq = prevEventSeq + 1L,
                        type = RoomSeatChangeEvent.TYPE_ASSIGN,
                        byUid = actorUid,
                        affectedUids = listOf(targetPlayer.uid),
                        summary = "$actorName assigned $targetName to $colorLabel",
                        timestamp = nowMs
                    )
                )
            )
        }
    }

    fun planSnakesSeatMove(
        hostUid: String,
        status: SnakesRoomStatus,
        maxPlayers: Int,
        players: Map<String, SnakesPlayer>,
        actorUid: String,
        targetUid: String,
        targetSeatIndex: Int,
        prevEventSeq: Long,
        nowMs: Long
    ): SeatPlanResult<SnakesSeatMutation> {
        if (actorUid.isBlank() || actorUid != hostUid) {
            return SeatPlanResult.Rejected(ERR_HOST_ONLY)
        }
        if (status != SnakesRoomStatus.WAITING) {
            return SeatPlanResult.Rejected(ERR_LOCKED_STARTED)
        }
        val clampedMax = maxPlayers.coerceIn(2, 6)
        if (targetSeatIndex !in 0 until clampedMax) {
            return SeatPlanResult.Rejected(ERR_INVALID_SEAT)
        }
        val activePlayers = players.values.filter { !it.isLeft }
        val targetPlayer = activePlayers.firstOrNull { it.uid == targetUid }
            ?: return SeatPlanResult.Rejected(ERR_PLAYER_LEFT)

        if (targetPlayer.seat == targetSeatIndex) {
            return SeatPlanResult.NoChange()
        }

        val actorName = activePlayers.firstOrNull { it.uid == actorUid }
            ?.let { shortName(it.username, it.displayName, "Host") } ?: "Host"
        val targetName = shortName(targetPlayer.username, targetPlayer.displayName, "Player")
        val occupant = activePlayers.firstOrNull { it.seat == targetSeatIndex && it.uid != targetUid }

        return if (occupant != null) {
            val otherName = shortName(occupant.username, occupant.displayName, "Player")
            SeatPlanResult.Applied(
                SnakesSeatMutation(
                    updatedSeats = mapOf(
                        targetPlayer.uid to targetSeatIndex,
                        occupant.uid to targetPlayer.seat
                    ),
                    updatedColors = emptyMap(),
                    event = RoomSeatChangeEvent(
                        seq = prevEventSeq + 1L,
                        type = RoomSeatChangeEvent.TYPE_REORDER,
                        byUid = actorUid,
                        affectedUids = listOf(targetPlayer.uid, occupant.uid),
                        summary = "$actorName swapped turn order of $targetName & $otherName",
                        timestamp = nowMs
                    )
                )
            )
        } else {
            SeatPlanResult.Applied(
                SnakesSeatMutation(
                    updatedSeats = mapOf(targetPlayer.uid to targetSeatIndex),
                    updatedColors = emptyMap(),
                    event = RoomSeatChangeEvent(
                        seq = prevEventSeq + 1L,
                        type = RoomSeatChangeEvent.TYPE_REORDER,
                        byUid = actorUid,
                        affectedUids = listOf(targetPlayer.uid),
                        summary = "$actorName moved $targetName to Seat #${targetSeatIndex + 1}",
                        timestamp = nowMs
                    )
                )
            )
        }
    }

    fun planSnakesPlayerSwap(
        hostUid: String,
        status: SnakesRoomStatus,
        players: Map<String, SnakesPlayer>,
        actorUid: String,
        uidA: String,
        uidB: String,
        swapColors: Boolean,
        prevEventSeq: Long,
        nowMs: Long
    ): SeatPlanResult<SnakesSeatMutation> {
        if (actorUid.isBlank() || actorUid != hostUid) {
            return SeatPlanResult.Rejected(ERR_HOST_ONLY)
        }
        if (status != SnakesRoomStatus.WAITING) {
            return SeatPlanResult.Rejected(ERR_LOCKED_STARTED)
        }
        if (uidA.isBlank() || uidB.isBlank() || uidA == uidB) {
            return SeatPlanResult.NoChange()
        }
        val activePlayers = players.values.filter { !it.isLeft }
        val playerA = activePlayers.firstOrNull { it.uid == uidA }
            ?: return SeatPlanResult.Rejected(ERR_PLAYER_LEFT)
        val playerB = activePlayers.firstOrNull { it.uid == uidB }
            ?: return SeatPlanResult.Rejected(ERR_PLAYER_LEFT)

        val actorName = activePlayers.firstOrNull { it.uid == actorUid }
            ?.let { shortName(it.username, it.displayName, "Host") } ?: "Host"
        val nameA = shortName(playerA.username, playerA.displayName, "Player")
        val nameB = shortName(playerB.username, playerB.displayName, "Player")

        val colorUpdates = if (swapColors) {
            mapOf(playerA.uid to playerB.colorIndex, playerB.uid to playerA.colorIndex)
        } else {
            emptyMap()
        }

        return SeatPlanResult.Applied(
            SnakesSeatMutation(
                updatedSeats = mapOf(
                    playerA.uid to playerB.seat,
                    playerB.uid to playerA.seat
                ),
                updatedColors = colorUpdates,
                event = RoomSeatChangeEvent(
                    seq = prevEventSeq + 1L,
                    type = RoomSeatChangeEvent.TYPE_SWAP,
                    byUid = actorUid,
                    affectedUids = listOf(playerA.uid, playerB.uid),
                    summary = "$actorName swapped $nameA & $nameB",
                    timestamp = nowMs
                )
            )
        )
    }

    fun resolveSnakesStartingPlayer(
        activePlayers: List<SnakesPlayer>,
        firstTurnMode: FirstTurnMode,
        randomIndexPicker: (Int) -> Int
    ): SnakesPlayer? {
        val ordered = activePlayers.filter { !it.isLeft }.sortedBy { it.seat }
        if (ordered.isEmpty()) return null
        return when (firstTurnMode) {
            FirstTurnMode.SEAT_ORDER -> ordered.first()
            FirstTurnMode.RANDOM -> ordered[randomIndexPicker(ordered.size).coerceIn(0, ordered.lastIndex)]
        }
    }

    // -------------------------------------------------------------------------
    // CHESS (atomic White ↔ Black swap)
    // -------------------------------------------------------------------------

    fun planChessSideSwap(
        hostUid: String,
        status: ChessRoomStatus,
        phase: ChessRoomStatus,
        players: Map<String, ChessPlayer>,
        currentWhiteUid: String,
        currentBlackUid: String,
        actorUid: String,
        prevEventSeq: Long,
        nowMs: Long
    ): SeatPlanResult<ChessSideSwapMutation> {
        if (actorUid.isBlank() || actorUid != hostUid) {
            return SeatPlanResult.Rejected(ERR_HOST_ONLY)
        }
        if (status != ChessRoomStatus.WAITING || phase != ChessRoomStatus.WAITING) {
            return SeatPlanResult.Rejected(ERR_LOCKED_STARTED)
        }
        if (players.isEmpty()) {
            return SeatPlanResult.Rejected("No players in the room")
        }

        val updatedSides = LinkedHashMap<String, ChessSide>()
        players.values.forEach { p ->
            updatedSides[p.uid] = p.sideEnum.opposite
        }
        val resolvedWhite = currentWhiteUid.ifBlank {
            players.values.firstOrNull { it.sideEnum == ChessSide.WHITE }?.uid.orEmpty()
        }
        val resolvedBlack = currentBlackUid.ifBlank {
            players.values.firstOrNull { it.sideEnum == ChessSide.BLACK }?.uid.orEmpty()
        }
        val newWhiteUid = resolvedBlack
        val newBlackUid = resolvedWhite

        val actorName = players[actorUid]?.let { shortName(it.username, it.displayName, "Host") } ?: "Host"
        val summary = if (players.size >= 2) {
            "$actorName swapped White & Black sides"
        } else {
            val sole = players.values.first()
            val nextSide = updatedSides[sole.uid] ?: sole.sideEnum.opposite
            "$actorName switched to ${nextSide.label}"
        }

        return SeatPlanResult.Applied(
            ChessSideSwapMutation(
                updatedSides = updatedSides,
                newWhiteUid = newWhiteUid,
                newBlackUid = newBlackUid,
                event = RoomSeatChangeEvent(
                    seq = prevEventSeq + 1L,
                    type = RoomSeatChangeEvent.TYPE_SIDE_SWAP,
                    byUid = actorUid,
                    affectedUids = updatedSides.keys.toList(),
                    summary = summary,
                    timestamp = nowMs
                )
            )
        )
    }

    // -------------------------------------------------------------------------
    // TIC TAC TOE (atomic X ↔ O swap while WAITING)
    // -------------------------------------------------------------------------

    fun planTicTacToeSideSwap(
        hostUid: String,
        phase: TicTacToePhase,
        playerNamesByUid: Map<String, String>,
        currentXUid: String,
        currentOUid: String,
        currentXColorHex: String,
        currentOColorHex: String,
        actorUid: String,
        prevEventSeq: Long,
        nowMs: Long
    ): SeatPlanResult<TicTacToeSideSwapMutation> {
        if (actorUid.isBlank() || actorUid != hostUid) {
            return SeatPlanResult.Rejected(ERR_HOST_ONLY)
        }
        if (phase != TicTacToePhase.WAITING) {
            return SeatPlanResult.Rejected(ERR_LOCKED_STARTED)
        }
        if (playerNamesByUid.isEmpty()) {
            return SeatPlanResult.Rejected("No players in the room")
        }

        val updatedSymbols = LinkedHashMap<String, TicTacToeSymbol>()
        val newXUid = currentOUid
        val newOUid = currentXUid
        playerNamesByUid.keys.forEach { uid ->
            when (uid) {
                newXUid -> updatedSymbols[uid] = TicTacToeSymbol.X
                newOUid -> updatedSymbols[uid] = TicTacToeSymbol.O
                currentXUid -> updatedSymbols[uid] = TicTacToeSymbol.O
                currentOUid -> updatedSymbols[uid] = TicTacToeSymbol.X
                else -> updatedSymbols[uid] = TicTacToeSymbol.O
            }
        }
        val actorName = playerNamesByUid[actorUid]?.takeIf { it.isNotBlank() } ?: "Host"
        val summary = if (playerNamesByUid.size >= 2) {
            "$actorName swapped X & O sides"
        } else {
            val soleUid = playerNamesByUid.keys.first()
            val nextSym = updatedSymbols[soleUid] ?: TicTacToeSymbol.O
            "$actorName switched to ${nextSym.label}"
        }

        return SeatPlanResult.Applied(
            TicTacToeSideSwapMutation(
                updatedSymbols = updatedSymbols,
                newXUid = newXUid,
                newOUid = newOUid,
                newXColorHex = currentOColorHex,
                newOColorHex = currentXColorHex,
                event = RoomSeatChangeEvent(
                    seq = prevEventSeq + 1L,
                    type = RoomSeatChangeEvent.TYPE_SIDE_SWAP,
                    byUid = actorUid,
                    affectedUids = updatedSymbols.keys.toList(),
                    summary = summary,
                    timestamp = nowMs
                )
            )
        )
    }
}
