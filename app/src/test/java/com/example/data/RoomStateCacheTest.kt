package com.example.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RoomStateCacheTest {

    @Before
    fun setUp() {
        RoomStateCache.clearForTesting()
    }

    @After
    fun tearDown() {
        RoomStateCache.clearForTesting()
    }

    @Test
    fun normalizeStatus_mapsKnownAndUnknownTokens() {
        assertEquals(RoomStateCache.CachedRoomStatus.WAITING, RoomStateCache.normalizeStatus("waiting"))
        assertEquals(RoomStateCache.CachedRoomStatus.WAITING, RoomStateCache.normalizeStatus("OPEN"))
        assertEquals(RoomStateCache.CachedRoomStatus.PLAYING, RoomStateCache.normalizeStatus("playing"))
        assertEquals(RoomStateCache.CachedRoomStatus.PLAYING, RoomStateCache.normalizeStatus("IN_PROGRESS"))
        assertEquals(RoomStateCache.CachedRoomStatus.CLOSED, RoomStateCache.normalizeStatus("CLOSED"))
        assertEquals(RoomStateCache.CachedRoomStatus.CLOSED, RoomStateCache.normalizeStatus("all_players_left"))
        assertEquals(RoomStateCache.CachedRoomStatus.FINISHED, RoomStateCache.normalizeStatus("FINISHED"))
        assertEquals(RoomStateCache.CachedRoomStatus.FINISHED, RoomStateCache.normalizeStatus("checkmate"))
        assertEquals(RoomStateCache.CachedRoomStatus.EXPIRED, RoomStateCache.normalizeStatus("EXPIRED"))
        assertEquals(RoomStateCache.CachedRoomStatus.EXPIRED, RoomStateCache.normalizeStatus("NOT_FOUND"))
        assertEquals(RoomStateCache.CachedRoomStatus.CANCELLED, RoomStateCache.normalizeStatus("canceled"))
        assertEquals(RoomStateCache.CachedRoomStatus.CANCELLED, RoomStateCache.normalizeStatus("HOST_CLOSED"))
        assertEquals(RoomStateCache.CachedRoomStatus.UNKNOWN, RoomStateCache.normalizeStatus("weird_state"))
        assertEquals(RoomStateCache.CachedRoomStatus.EXPIRED, RoomStateCache.normalizeStatus("", notFound = true))
        assertEquals(RoomStateCache.CachedRoomStatus.EXPIRED, RoomStateCache.normalizeStatus("WAITING", notFound = true))
    }

    @Test
    fun isTerminalStatus_identifiesClosedStatesOnly() {
        assertFalse(RoomStateCache.isTerminalStatus(RoomStateCache.CachedRoomStatus.UNKNOWN))
        assertFalse(RoomStateCache.isTerminalStatus(RoomStateCache.CachedRoomStatus.WAITING))
        assertFalse(RoomStateCache.isTerminalStatus(RoomStateCache.CachedRoomStatus.PLAYING))
        assertTrue(RoomStateCache.isTerminalStatus(RoomStateCache.CachedRoomStatus.CLOSED))
        assertTrue(RoomStateCache.isTerminalStatus(RoomStateCache.CachedRoomStatus.FINISHED))
        assertTrue(RoomStateCache.isTerminalStatus(RoomStateCache.CachedRoomStatus.EXPIRED))
        assertTrue(RoomStateCache.isTerminalStatus(RoomStateCache.CachedRoomStatus.CANCELLED))
    }

    @Test
    fun keyNormalization_trimsAndUppercasesGameTypeAndRoomCode() {
        RoomStateCache.put("  ludo ", " ab12 ", "WAITING", nowMs = 1_000L)
        val entry = RoomStateCache.get("LUDO", "AB12")
        assertNotNull(entry)
        assertEquals("LUDO", entry?.gameType)
        assertEquals("AB12", entry?.roomCode)
        assertEquals(RoomStateCache.CachedRoomStatus.WAITING, entry?.status)
        assertEquals(entry, RoomStateCache.get(" Ludo", "ab12 "))
        assertNull(RoomStateCache.get("CHESS", "AB12"))
    }

    @Test
    fun monotoneFinality_terminalNeverRegressesToWaitingOrPlaying() {
        val closed = RoomStateCache.markClosed("LUDO", "9042", reason = "HOST_CLOSED", nowMs = 1_000L)
        assertTrue(closed.isClosedOrEnded)
        assertTrue(closed.isTerminal)

        val attemptWaiting = RoomStateCache.put("ludo", "9042", "WAITING", nowMs = 2_000L)
        assertTrue(attemptWaiting.isClosedOrEnded)
        assertEquals(RoomStateCache.CachedRoomStatus.CANCELLED, attemptWaiting.status)

        val attemptPlaying = RoomStateCache.put("LUDO", "9042", "PLAYING", nowMs = 3_000L)
        assertTrue(attemptPlaying.isClosedOrEnded)
        assertEquals(RoomStateCache.CachedRoomStatus.CANCELLED, attemptPlaying.status)

        val stored = RoomStateCache.get("LUDO", "9042")
        assertNotNull(stored)
        assertTrue(stored!!.isClosedOrEnded)
        assertFalse(RoomStateCache.shouldRevalidate(stored, nowMs = 999_999L))
    }

    @Test
    fun negativeCaching_notFoundRemainsTerminalAndNeverFlashesOpen() {
        val missing = RoomStateCache.put("CHESS", "DEAD", "NOT_FOUND", notFound = true, nowMs = 5_000L)
        assertTrue(missing.notFound)
        assertTrue(missing.isClosedOrEnded)
        assertEquals(RoomStateCache.CachedRoomStatus.EXPIRED, missing.status)

        val staleOpen = RoomStateCache.put("CHESS", "DEAD", "WAITING", notFound = false, nowMs = 10_000L)
        assertTrue(staleOpen.notFound)
        assertTrue(staleOpen.isClosedOrEnded)
        assertFalse(RoomStateCache.shouldRevalidate(staleOpen, nowMs = 1_000_000L))
    }

    @Test
    fun shouldRevalidate_respectsSwrTtlAndTerminalFinality() {
        assertTrue(RoomStateCache.shouldRevalidate(null, nowMs = 10_000L, maxAgeMs = 30_000L))

        val waiting = RoomStateCache.put("LUDO", "1234", "WAITING", nowMs = 10_000L)
        assertFalse(RoomStateCache.shouldRevalidate(waiting, nowMs = 25_000L, maxAgeMs = 30_000L))
        assertTrue(RoomStateCache.shouldRevalidate(waiting, nowMs = 40_000L, maxAgeMs = 30_000L))

        val finished = RoomStateCache.put("LUDO", "1234", "FINISHED", nowMs = 41_000L)
        assertTrue(finished.isClosedOrEnded)
        assertFalse(RoomStateCache.shouldRevalidate(finished, nowMs = 500_000L, maxAgeMs = 1L))
    }

    @Test
    fun markClosed_forcesTerminalEvenWhenReasonIsUnknownOrNonTerminal() {
        val entry = RoomStateCache.markClosed("STRIKEPITCH", "SP99", reason = "left_match", nowMs = 1234L)
        assertTrue(entry.isTerminal)
        assertTrue(entry.isClosedOrEnded)
        assertEquals(RoomStateCache.CachedRoomStatus.CLOSED, entry.status)
    }

    @Test
    fun mediaStableCacheKey_stripsExpiringTokensWhilePreservingDistinctPathsAndVersions() {
        val baseUrl = "https://cdn.example.com/chat/media/photo_1.jpg"
        val signedA = "$baseUrl?token=abc123&X-Amz-Signature=sigA&X-Amz-Date=20261230T000000Z&X-Amz-Credential=cred&X-Amz-Expires=3600&X-Amz-SignedHeaders=host&exp=100"
        val signedB = "$baseUrl?token=xyz789&signature=sigB&Expires=999999&sig=short"

        val keyA = MediaFileCache.stableCacheKey(signedA)
        val keyB = MediaFileCache.stableCacheKey(signedB)

        assertEquals(baseUrl, keyA)
        assertEquals(keyA, keyB)

        val versionedA = MediaFileCache.stableCacheKey("$baseUrl?v=1&token=t1")
        val versionedB = MediaFileCache.stableCacheKey("$baseUrl?v=2&token=t2")
        assertNotEquals(versionedA, versionedB)

        val otherPath = MediaFileCache.stableCacheKey("https://cdn.example.com/chat/media/photo_2.jpg?token=abc123")
        assertNotEquals(keyA, otherPath)
    }
}
