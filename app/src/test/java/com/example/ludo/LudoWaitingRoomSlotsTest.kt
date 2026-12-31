package com.example.ludo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LudoWaitingRoomSlotsTest {

    private fun player(
        uid: String,
        name: String = "P_$uid",
        username: String = uid,
        photoUrl: String = "",
        seat: Int = 0,
        ready: Boolean = true,
        online: Boolean = true,
        lastSeen: Long = 100L,
        status: String = "ACTIVE",
        removedByHost: Boolean = false,
        joinedAt: Long = 0L
    ) = LudoPlayer(
        uid = uid,
        username = username,
        displayName = name,
        photoUrl = photoUrl,
        seat = seat,
        ready = ready,
        online = online,
        isOnline = online,
        lastSeen = lastSeen,
        status = status,
        removedByHost = removedByHost,
        joinedAt = joinedAt
    )

    @Test
    fun sortOrderPlacesHostFirstThenJoinedAtThenSeatThenUid() {
        val raw = listOf(
            player("u_z", seat = 1, joinedAt = 0L),
            player("u_a", seat = 1, joinedAt = 0L),
            player("u_early", seat = 3, joinedAt = 200L),
            player("u_late", seat = 2, joinedAt = 500L),
            player("u_host", seat = 4, joinedAt = 999L)
        )

        val ordered = normalizeLudoWaitingRoomPlayers(raw, hostUid = "u_host", maxPlayers = 6)
        assertEquals("u_host", ordered.first().uid)

        // Check deterministic tie-breaking when joinedAt is absent
        val noTimestamps = listOf(
            player("u_b", seat = 2),
            player("u_c", seat = 0),
            player("u_a", seat = 2),
            player("u_host", seat = 3)
        )
        val orderedNoTs = normalizeLudoWaitingRoomPlayers(noTimestamps, hostUid = "u_host", maxPlayers = 4)
        assertEquals(
            listOf("u_host", "u_c", "u_a", "u_b"),
            orderedNoTs.map { it.uid }
        )

        // Check joinedAt ascending beats seat index
        val withTimestamps = listOf(
            player("u_second", seat = 1, joinedAt = 300L),
            player("u_first", seat = 3, joinedAt = 100L),
            player("u_host", seat = 2, joinedAt = 900L)
        )
        val orderedWithTs = normalizeLudoWaitingRoomPlayers(withTimestamps, hostUid = "u_host", maxPlayers = 4)
        assertEquals(
            listOf("u_host", "u_first", "u_second"),
            orderedWithTs.map { it.uid }
        )
    }

    @Test
    fun deduplicatesOverlappingOptimisticAndServerEntries() {
        val optimistic = player("u1", name = "", photoUrl = "", lastSeen = 100L, seat = 1)
        val server = player("u1", name = "Aarav", photoUrl = "https://img/a.png", lastSeen = 100L, seat = 1)
        val stale = player("u1", name = "OldName", lastSeen = 50L, seat = 2)
        val blankUid = player("   ", name = "Ghost", seat = 0)

        val result = normalizeLudoWaitingRoomPlayers(
            rawPlayers = listOf(optimistic, stale, server, blankUid),
            hostUid = "u1",
            maxPlayers = 4
        )
        assertEquals(1, result.size)
        assertEquals("Aarav", result.first().displayName)
        assertEquals("https://img/a.png", result.first().photoUrl)
    }

    @Test
    fun capsPlayersAndClampsMaxPlayersSafelyBetweenTwoAndSix() {
        val sevenPlayers = (0 until 7).map { i -> player("u$i", seat = i % 6, joinedAt = (i + 1) * 10L) }

        val clampedLow = buildLudoWaitingRoomSlots(
            rawPlayers = sevenPlayers,
            hostUid = "u0",
            currentUserId = "u0",
            maxPlayers = 1
        )
        assertEquals(2, clampedLow.size)
        assertTrue(clampedLow.all { it is LudoWaitingSlot.Filled })

        val clampedHigh = buildLudoWaitingRoomSlots(
            rawPlayers = sevenPlayers,
            hostUid = "u0",
            currentUserId = "u0",
            maxPlayers = 9
        )
        assertEquals(6, clampedHigh.size)
        assertTrue(clampedHigh.all { it is LudoWaitingSlot.Filled })
    }

    @Test
    fun padsRemainingSlotsForAllLobbySizesTwoThroughSix() {
        val host = player("host", name = "Host", seat = 0)
        for (size in 2..6) {
            val slots = buildLudoWaitingRoomSlots(
                rawPlayers = listOf(host),
                hostUid = "host",
                currentUserId = "host",
                maxPlayers = size
            )
            assertEquals("Expected exact slot count for ${size}P", size, slots.size)
            assertEquals(1, slots.count { it is LudoWaitingSlot.Filled })
            assertEquals(size - 1, slots.count { it is LudoWaitingSlot.Empty })
            // Keys must be globally unique
            assertEquals(size, slots.map { it.key }.distinct().size)
        }
    }

    @Test
    fun leavingOrRemovedPlayerVacatesSlotWithoutShiftingRemainingPlayers() {
        val host = player("host", name = "Host", seat = 0, joinedAt = 10L)
        val guestA = player("guestA", name = "Maya", seat = 1, joinedAt = 20L)
        val guestB = player("guestB", name = "Rohan", seat = 2, joinedAt = 30L)

        val before = buildLudoWaitingRoomSlots(
            rawPlayers = listOf(host, guestA, guestB),
            hostUid = "host",
            currentUserId = "host",
            maxPlayers = 4
        )
        assertEquals(3, before.count { it is LudoWaitingSlot.Filled })

        val guestBLeft = guestB.copy(status = "LEFT")
        val after = buildLudoWaitingRoomSlots(
            rawPlayers = listOf(host, guestA, guestBLeft),
            hostUid = "host",
            currentUserId = "host",
            maxPlayers = 4
        )
        assertEquals(4, after.size)
        assertEquals("host", (after[0] as LudoWaitingSlot.Filled).uid)
        assertTrue((after[0] as LudoWaitingSlot.Filled).isHost)
        assertEquals("guestA", (after[1] as LudoWaitingSlot.Filled).uid)
        assertFalse((after[1] as LudoWaitingSlot.Filled).isHost)
        assertTrue(after[2] is LudoWaitingSlot.Empty)
        assertTrue(after[3] is LudoWaitingSlot.Empty)
    }

    @Test
    fun helperTextCoversHostAndGuestStatesWithoutBlankStrings() {
        assertEquals(
            "Waiting for 1 more player to start",
            ludoWaitingRoomHelperText(playerCount = 1, maxPlayers = 4, isHost = true, hostName = "Host")
        )
        assertEquals(
            "Ready to start (3/4 joined)",
            ludoWaitingRoomHelperText(playerCount = 3, maxPlayers = 4, isHost = true, hostName = "Host")
        )
        assertEquals(
            "Lobby full — ready to start!",
            ludoWaitingRoomHelperText(playerCount = 6, maxPlayers = 6, isHost = true, hostName = "Host")
        )
        assertEquals(
            "Waiting for @Karan to start…",
            ludoWaitingRoomHelperText(playerCount = 2, maxPlayers = 4, isHost = false, hostName = "@Karan")
        )
    }
}
