package com.example.games

import com.example.chess.ChessPlayer
import com.example.chess.ChessRoomStatus
import com.example.chess.ChessSide
import com.example.ludo.LudoPlayer
import com.example.ludo.LudoRoomStatus
import com.example.snakes.SnakesPlayer
import com.example.snakes.SnakesRoomStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomColorSwapTest {

    @Test
    fun ludoMoveToUnoccupiedColorFreesOldSlotWithNoDuplicates() {
        val players = mapOf(
            "host" to LudoPlayer(uid = "host", username = "alice", displayName = "Alice", seat = 0),
            "guest" to LudoPlayer(uid = "guest", username = "bob", displayName = "Bob", seat = 1)
        )
        // 3P room allows seats [0, 1, 2]; move Bob from 1 -> 2 (unoccupied)
        val result = RoomSeatPlanner.planLudoColorAssign(
            hostUid = "host",
            status = LudoRoomStatus.WAITING,
            maxPlayers = 3,
            players = players,
            actorUid = "host",
            targetUid = "guest",
            targetSeat = 2,
            prevEventSeq = 0L,
            nowMs = 1000L
        )
        assertTrue(result is SeatPlanResult.Applied)
        val mutation = (result as SeatPlanResult.Applied).value
        assertEquals(mapOf("guest" to 2), mutation.updatedSeats)
        assertEquals(RoomSeatChangeEvent.TYPE_ASSIGN, mutation.event.type)
        assertEquals(1L, mutation.event.seq)

        val finalSeats = players.mapValues { (u, p) -> mutation.updatedSeats[u] ?: p.seat }
        assertEquals(finalSeats.size, finalSeats.values.toSet().size)
        assertEquals(0, finalSeats["host"])
        assertEquals(2, finalSeats["guest"])
    }

    @Test
    fun ludo4PAnd6PSwapOccupiedPlayersPreservesMetadataAndZeroDuplicates() {
        val players4 = mapOf(
            "h" to LudoPlayer(uid = "h", username = "host", seat = 0),
            "p1" to LudoPlayer(uid = "p1", username = "maya", seat = 1),
            "p2" to LudoPlayer(uid = "p2", username = "liam", seat = 2),
            "p3" to LudoPlayer(uid = "p3", username = "zoe", seat = 3)
        )
        val res4 = RoomSeatPlanner.planLudoColorAssign(
            hostUid = "h",
            status = LudoRoomStatus.WAITING,
            maxPlayers = 4,
            players = players4,
            actorUid = "h",
            targetUid = "p1",
            targetSeat = 3,
            prevEventSeq = 2L,
            nowMs = 2000L
        )
        assertTrue(res4 is SeatPlanResult.Applied)
        val m4 = (res4 as SeatPlanResult.Applied).value
        assertEquals(RoomSeatChangeEvent.TYPE_SWAP, m4.event.type)
        assertEquals(3L, m4.event.seq)
        assertEquals(mapOf("p1" to 3, "p3" to 1), m4.updatedSeats)
        val after4 = players4.mapValues { (u, p) -> m4.updatedSeats[u] ?: p.seat }
        assertEquals(setOf(0, 1, 2, 3), after4.values.toSet())

        val players6 = (0 until 6).associate { idx ->
            val uid = "u$idx"
            uid to LudoPlayer(uid = uid, username = "p$idx", seat = idx)
        }
        val res6 = RoomSeatPlanner.planLudoPlayerSwap(
            hostUid = "u0",
            status = LudoRoomStatus.WAITING,
            players = players6,
            actorUid = "u0",
            uidA = "u2",
            uidB = "u5",
            prevEventSeq = 5L,
            nowMs = 3000L
        )
        assertTrue(res6 is SeatPlanResult.Applied)
        val m6 = (res6 as SeatPlanResult.Applied).value
        assertEquals(mapOf("u2" to 5, "u5" to 2), m6.updatedSeats)
        val after6 = players6.mapValues { (u, p) -> m6.updatedSeats[u] ?: p.seat }
        assertEquals(setOf(0, 1, 2, 3, 4, 5), after6.values.toSet())
    }

    @Test
    fun rejectsNonHostAcrossAllThreeGames() {
        val ludoPlayers = mapOf(
            "h" to LudoPlayer(uid = "h", seat = 0),
            "g" to LudoPlayer(uid = "g", seat = 2)
        )
        val ludoRes = RoomSeatPlanner.planLudoColorAssign(
            hostUid = "h",
            status = LudoRoomStatus.WAITING,
            maxPlayers = 2,
            players = ludoPlayers,
            actorUid = "g",
            targetUid = "g",
            targetSeat = 0,
            prevEventSeq = 0L,
            nowMs = 1L
        )
        assertTrue(ludoRes is SeatPlanResult.Rejected)
        assertEquals(RoomSeatPlanner.ERR_HOST_ONLY, (ludoRes as SeatPlanResult.Rejected).reason)

        val snakesPlayers = mapOf(
            "h" to SnakesPlayer(uid = "h", seat = 0, colorIndex = 0),
            "g" to SnakesPlayer(uid = "g", seat = 1, colorIndex = 1)
        )
        val snakesRes = RoomSeatPlanner.planSnakesColorAssign(
            hostUid = "h",
            status = SnakesRoomStatus.WAITING,
            players = snakesPlayers,
            actorUid = "g",
            targetUid = "g",
            targetColorIndex = 3,
            prevEventSeq = 0L,
            nowMs = 1L
        )
        assertTrue(snakesRes is SeatPlanResult.Rejected)

        val chessPlayers = mapOf(
            "h" to ChessPlayer(uid = "h", side = ChessSide.WHITE.wire),
            "g" to ChessPlayer(uid = "g", side = ChessSide.BLACK.wire)
        )
        val chessRes = RoomSeatPlanner.planChessSideSwap(
            hostUid = "h",
            status = ChessRoomStatus.WAITING,
            phase = ChessRoomStatus.WAITING,
            players = chessPlayers,
            currentWhiteUid = "h",
            currentBlackUid = "g",
            actorUid = "g",
            prevEventSeq = 0L,
            nowMs = 1L
        )
        assertTrue(chessRes is SeatPlanResult.Rejected)
    }

    @Test
    fun rejectsColorAndSeatChangesOnceMatchStarted() {
        val ludoPlayers = mapOf(
            "h" to LudoPlayer(uid = "h", seat = 0),
            "g" to LudoPlayer(uid = "g", seat = 2)
        )
        val ludoRes = RoomSeatPlanner.planLudoPlayerSwap(
            hostUid = "h",
            status = LudoRoomStatus.PLAYING,
            players = ludoPlayers,
            actorUid = "h",
            uidA = "h",
            uidB = "g",
            prevEventSeq = 0L,
            nowMs = 1L
        )
        assertTrue(ludoRes is SeatPlanResult.Rejected)
        assertEquals(RoomSeatPlanner.ERR_LOCKED_STARTED, (ludoRes as SeatPlanResult.Rejected).reason)

        val chessPlayers = mapOf(
            "h" to ChessPlayer(uid = "h", side = ChessSide.WHITE.wire),
            "g" to ChessPlayer(uid = "g", side = ChessSide.BLACK.wire)
        )
        val chessRes = RoomSeatPlanner.planChessSideSwap(
            hostUid = "h",
            status = ChessRoomStatus.PLAYING,
            phase = ChessRoomStatus.PLAYING,
            players = chessPlayers,
            currentWhiteUid = "h",
            currentBlackUid = "g",
            actorUid = "h",
            prevEventSeq = 0L,
            nowMs = 1L
        )
        assertTrue(chessRes is SeatPlanResult.Rejected)
        assertEquals(RoomSeatPlanner.ERR_LOCKED_STARTED, (chessRes as SeatPlanResult.Rejected).reason)
    }

    @Test
    fun chessSwapSidesExchangesWhiteAndBlackAtomically() {
        val players = mapOf(
            "alice" to ChessPlayer(uid = "alice", username = "alice", side = ChessSide.WHITE.wire),
            "bob" to ChessPlayer(uid = "bob", username = "bob", side = ChessSide.BLACK.wire)
        )
        val res = RoomSeatPlanner.planChessSideSwap(
            hostUid = "alice",
            status = ChessRoomStatus.WAITING,
            phase = ChessRoomStatus.WAITING,
            players = players,
            currentWhiteUid = "alice",
            currentBlackUid = "bob",
            actorUid = "alice",
            prevEventSeq = 1L,
            nowMs = 5000L
        )
        assertTrue(res is SeatPlanResult.Applied)
        val mutation = (res as SeatPlanResult.Applied).value
        assertEquals("bob", mutation.newWhiteUid)
        assertEquals("alice", mutation.newBlackUid)
        assertEquals(ChessSide.BLACK, mutation.updatedSides["alice"])
        assertEquals(ChessSide.WHITE, mutation.updatedSides["bob"])
        assertEquals(RoomSeatChangeEvent.TYPE_SIDE_SWAP, mutation.event.type)
        assertEquals(2L, mutation.event.seq)
    }

    @Test
    fun snakesIndependentColorSwapAndSeatReorderPreserveNoDuplicates() {
        val players = mapOf(
            "a" to SnakesPlayer(uid = "a", username = "a", seat = 0, colorIndex = 0),
            "b" to SnakesPlayer(uid = "b", username = "b", seat = 1, colorIndex = 1),
            "c" to SnakesPlayer(uid = "c", username = "c", seat = 2, colorIndex = 2)
        )
        // Swap color of A and B without changing turn-order seats
        val colorSwap = RoomSeatPlanner.planSnakesColorAssign(
            hostUid = "a",
            status = SnakesRoomStatus.WAITING,
            players = players,
            actorUid = "a",
            targetUid = "a",
            targetColorIndex = 1,
            prevEventSeq = 0L,
            nowMs = 100L
        )
        assertTrue(colorSwap is SeatPlanResult.Applied)
        val cm = (colorSwap as SeatPlanResult.Applied).value
        assertTrue(cm.updatedSeats.isEmpty())
        assertEquals(mapOf("a" to 1, "b" to 0), cm.updatedColors)

        // Move C to turn-order Seat #1 (swaps with A) without touching colors
        val seatMove = RoomSeatPlanner.planSnakesSeatMove(
            hostUid = "a",
            status = SnakesRoomStatus.WAITING,
            maxPlayers = 4,
            players = players,
            actorUid = "a",
            targetUid = "c",
            targetSeatIndex = 0,
            prevEventSeq = 1L,
            nowMs = 200L
        )
        assertTrue(seatMove is SeatPlanResult.Applied)
        val sm = (seatMove as SeatPlanResult.Applied).value
        assertTrue(sm.updatedColors.isEmpty())
        assertEquals(mapOf("c" to 0, "a" to 2), sm.updatedSeats)

        val finalSeats = players.mapValues { (u, p) -> sm.updatedSeats[u] ?: p.seat }
        assertEquals(setOf(0, 1, 2), finalSeats.values.toSet())
    }
}
