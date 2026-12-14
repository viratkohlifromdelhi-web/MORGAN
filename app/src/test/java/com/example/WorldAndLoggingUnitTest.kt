package com.example

import com.example.data.ActivityLogEntry
import com.example.data.ActivityLogEvent
import com.example.data.ActivityLogger
import com.example.data.ChatSchemaConstants
import com.example.ui.components.avatarGradientForSeed
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class WorldAndLoggingUnitTest {

    @Test
    fun `buildSearchKeywords generates username prefixes, name tokens, city, and interests`() {
        val keywords = ChatSchemaConstants.buildSearchKeywords(
            username = "@Morgan_Dev",
            displayName = "Alex Rivera",
            city = "San Francisco",
            interests = listOf("Ludo", "Design", "Coffee")
        )

        assertTrue(keywords.contains("morgan_dev"))
        assertTrue(keywords.contains("mor"))
        assertTrue(keywords.contains("morg"))
        assertTrue(keywords.contains("alex"))
        assertTrue(keywords.contains("rivera"))
        assertTrue(keywords.contains("san"))
        assertTrue(keywords.contains("francisco"))
        assertTrue(keywords.contains("ludo"))
        assertTrue(keywords.contains("design"))
        assertTrue(keywords.size <= 24)
    }

    @Test
    fun `formatJoinedRelative formats today, yesterday, days, weeks, and months accurately`() {
        val now = 1_760_000_000_000L
        val oneDayMs = 86_400_000L

        assertEquals("Joined recently", ChatSchemaConstants.formatJoinedRelative(null, now))
        assertEquals(
            "Joined today",
            ChatSchemaConstants.formatJoinedRelative(Timestamp(Date(now - 3_600_000L)), now)
        )
        assertEquals(
            "Joined yesterday",
            ChatSchemaConstants.formatJoinedRelative(Timestamp(Date(now - oneDayMs)), now)
        )
        assertEquals(
            "Joined 4d ago",
            ChatSchemaConstants.formatJoinedRelative(Timestamp(Date(now - 4 * oneDayMs)), now)
        )
        assertEquals(
            "Joined 2w ago",
            ChatSchemaConstants.formatJoinedRelative(Timestamp(Date(now - 15 * oneDayMs)), now)
        )
        val longAgo = ChatSchemaConstants.formatJoinedRelative(Timestamp(Date(now - 90 * oneDayMs)), now)
        assertTrue(longAgo.startsWith("Joined "))
        assertFalse(longAgo.endsWith("ago"))
    }

    @Test
    fun `avatarGradientForSeed is deterministic and case-insensitive`() {
        val first = avatarGradientForSeed("Aria_Chen")
        val second = avatarGradientForSeed("  aria_chen  ")
        assertEquals(2, first.size)
        assertEquals(first, second)

        val emptyFallback = avatarGradientForSeed("")
        assertEquals(2, emptyFallback.size)

        val distinctPalettes = listOf("alice", "bob", "charlie", "diana", "evan", "frank", "grace", "heidi")
            .map { avatarGradientForSeed(it) }
            .toSet()
        assertTrue(distinctPalettes.size >= 3)
        assertNotEquals(emptyList<Any>(), distinctPalettes)
    }

    @Test
    fun `ActivityLogger buildLogDocumentMap produces complete append-only schema`() {
        val doc = ActivityLogger.buildLogDocumentMap(
            logId = "log_001",
            eventType = ActivityLogEvent.DM_CREATED,
            uid = "uid_alpha",
            username = "alpha_user",
            screen = "World",
            sessionId = "sess_123",
            clientTimeMs = 1_760_000_123_456L,
            deviceInfo = mapOf("model" to "Redmi Pad 2 Pro", "sdkInt" to 35),
            payload = mapOf("targetUid" to "uid_beta", "targetUsername" to "beta_user"),
            timestampValue = "SERVER_TS"
        )

        assertEquals("log_001", doc["logId"])
        assertEquals("DM_CREATED", doc["eventType"])
        assertEquals("uid_alpha", doc["uid"])
        assertEquals("alpha_user", doc["username"])
        assertEquals("World", doc["screen"])
        assertEquals("sess_123", doc["sessionId"])
        assertEquals("SERVER_TS", doc["timestamp"])
        assertEquals(1_760_000_123_456L, doc["clientTimeMs"])
        assertTrue((doc["deviceInfo"] as Map<*, *>)["model"] == "Redmi Pad 2 Pro")
        assertTrue((doc["payload"] as Map<*, *>)["targetUsername"] == "beta_user")
    }

    @Test
    fun `ActivityLogger exportLogsToJson produces valid structured JSON with escaping`() {
        val entries = listOf(
            ActivityLogEntry(
                logId = "log_a",
                eventType = ActivityLogEvent.SIGN_UP,
                uid = "uid_1",
                username = "morgan_one",
                screen = "Auth",
                sessionId = "sess_1",
                clientTimeMs = 1_760_000_000_000L,
                deviceInfo = mapOf("manufacturer" to "Xiaomi", "sdkInt" to 35),
                payload = mapOf("method" to "userid", "note" to "Hello \"World\"\nLine2")
            ),
            ActivityLogEntry(
                logId = "log_b",
                eventType = ActivityLogEvent.LUDO_MATCH_FINISHED,
                uid = "uid_1",
                username = "morgan_one",
                screen = "LudoGame",
                sessionId = "sess_1",
                clientTimeMs = 1_760_000_500_000L,
                deviceInfo = mapOf("manufacturer" to "Xiaomi", "sdkInt" to 35),
                payload = mapOf("roomCode" to "ABCD", "won" to true)
            )
        )

        val jsonText = ActivityLogger.exportLogsToJson(entries)

        assertTrue(jsonText.startsWith("{"))
        assertTrue(jsonText.endsWith("}"))
        assertTrue(jsonText.contains("\"count\": 2"))
        assertTrue(jsonText.contains("\"logId\": \"log_a\""))
        assertTrue(jsonText.contains("\"eventType\": \"SIGN_UP\""))
        assertTrue(jsonText.contains("\"note\": \"Hello \\\"World\\\"\\nLine2\""))
        assertTrue(jsonText.contains("\"eventType\": \"LUDO_MATCH_FINISHED\""))
        assertTrue(jsonText.contains("\"won\": true"))
    }

    @Test
    fun staleUnreadCountDoesNotResurfaceAfterReading() {
        val room = com.example.data.ChatRoom(
            unreadCount = mapOf("me" to 2, "other" to 1),
            lastMessageSenderId = "friend", lastMessageTimestampMs = 100L,
            readCursors = mapOf("me" to 100L)
        )
        assertEquals(0, room.unreadCountFor("me"))
        assertEquals(1, room.unreadCountFor("other"))
        assertEquals(2, room.copy(lastMessageTimestampMs = 101L).unreadCountFor("me"))
        assertEquals(2, room.copy(lastMessageTimestampMs = 0L).unreadCountFor("me"))
        assertEquals(0, room.copy(lastMessageTimestampMs = 101L, lastMessageSenderId = "me").unreadCountFor("me"))
    }
}
