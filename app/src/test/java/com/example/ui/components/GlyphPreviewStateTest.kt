package com.example.ui.components

import com.example.data.ChatRoom
import com.example.data.DjPlaybackStatus
import com.example.data.DjSourceType
import com.example.data.DjTrack
import com.example.data.InAppBannerKind
import com.example.data.InAppNotificationBanner
import com.example.data.ParticipantSummary
import com.example.data.SoloPlaybackState
import com.example.data.TypingMemberInfo
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlyphPreviewStateTest {

    private val me = "uid_me"

    private fun chat(
        id: String,
        name: String,
        lastText: String,
        unread: Int,
        tsMs: Long,
        muted: Boolean = false
    ): ChatRoom = ChatRoom(
        id = id,
        isGroup = false,
        participantIds = listOf(me, "uid_$id"),
        participantInfo = mapOf(
            "uid_$id" to ParticipantSummary(displayName = name, username = name.lowercase())
        ),
        lastMessageText = lastText,
        lastMessageSenderId = "uid_$id",
        lastMessageAt = Timestamp(tsMs / 1000L, 0),
        unreadCount = mapOf(me to unread),
        mutedBy = if (muted) listOf(me) else emptyList(),
        lastMessageTimestampMs = tsMs
    )

    @Test
    fun emptyInputs_returnsIdleFallback() {
        val feed = buildGlyphFeed(
            currentUserId = me,
            chats = emptyList(),
            lockedChatIds = emptySet(),
            typingByChatId = emptyMap()
        )
        assertEquals(1, feed.size)
        assertEquals(GlyphPattern.IDLE, feed.first().pattern)
        assertEquals("ALL CLEAR • NO NEW ALERTS", feed.first().headline)
        assertFalse(feed.first().isLiveRed)
    }

    @Test
    fun priorityOrder_matchesSpec() {
        val mutedChat = chat("muted", "MutedFriend", "Muted ping", unread = 2, tsMs = 900_000L, muted = true)
        val normalChat = chat("norm", "Aarav", "Hey!", unread = 1, tsMs = 500_000L, muted = false)
        val call = GlyphCallAlert(id = "c1", chatId = "call_chat", callerName = "Riya", isVideo = false, isMissed = true, timestampMs = 100L)
        val invite = InAppNotificationBanner(
            id = "inv1",
            kind = InAppBannerKind.CHESS_INVITE,
            title = "Kabir",
            body = "Join chess match",
            badgeLabel = "CHESS",
            roomCode = "CH42",
            timestampMs = 200L
        )
        val track = DjTrack(
            id = "t1",
            title = "Midnight Signal",
            subtitle = "Nothing",
            streamUrl = "https://example.com/a.mp3",
            sourceType = DjSourceType.VAULT
        )
        val feed = buildGlyphFeed(
            currentUserId = me,
            chats = listOf(mutedChat, normalChat),
            lockedChatIds = emptySet(),
            typingByChatId = mapOf("typing_1" to listOf(TypingMemberInfo("u2", "Neha", 400L))),
            callAlerts = listOf(call),
            gameInviteBanners = listOf(invite),
            updateAlert = GlyphUpdateAlert(versionCode = 162, versionName = "2.35", notes = "Fixes"),
            soloMusicState = SoloPlaybackState(activeTrack = track, status = DjPlaybackStatus.PLAYING)
        )

        assertEquals(
            listOf(
                GlyphPattern.CALL_EVENT,
                GlyphPattern.GAME_INVITE,
                GlyphPattern.MESSAGE, // unmuted before muted
                GlyphPattern.MESSAGE, // muted
                GlyphPattern.TYPING,
                GlyphPattern.APP_UPDATE,
                GlyphPattern.AUDIO_PLAYING
            ),
            feed.map { it.pattern }
        )
        assertEquals(GlyphGameKind.CHESS, feed[1].gameKind)
        assertTrue(feed[2].eyebrow.contains("AARAV"))
        assertTrue(feed[3].isMuted)
    }

    @Test
    fun lockedChat_strictlyMasksMessageCallAndTyping() {
        val secretText = "My bank OTP is 984210"
        val lockedChat = chat("secret", "SecretContact", secretText, unread = 3, tsMs = 700_000L)
        val lockedCall = GlyphCallAlert(id = "lc1", chatId = "secret", callerName = "SecretContact", isMissed = true, timestampMs = 800_000L)
        val feed = buildGlyphFeed(
            currentUserId = me,
            chats = listOf(lockedChat),
            lockedChatIds = setOf("secret"),
            typingByChatId = mapOf("secret" to listOf(TypingMemberInfo("u_s", "SecretContact", 900_000L))),
            callAlerts = listOf(lockedCall)
        )

        assertEquals(3, feed.size)
        feed.forEach { item ->
            assertTrue("Expected locked flag on ${item.pattern}", item.isLocked)
            assertFalse("Expected canMarkRead=false on locked ${item.pattern}", item.canMarkRead)
            assertEquals("LOCKED", item.eyebrow)
            assertFalse("Leaked secret text in headline", item.headline.contains(secretText))
            assertFalse("Leaked secret text in body", item.fullBody.contains(secretText))
            assertFalse("Leaked caller name in headline", item.headline.contains("SecretContact"))
            assertFalse("Leaked caller name in body", item.fullBody.contains("SecretContact"))
        }
        assertEquals(GlyphPattern.LOCKED_CALL, feed[0].pattern)
        assertEquals("MISSED CALL • TAP TO UNLOCK", feed[0].headline)
        assertEquals(GlyphPattern.LOCKED_MESSAGE, feed[1].pattern)
        assertEquals("NEW MESSAGE • TAP TO UNLOCK", feed[1].headline)
        assertEquals(GlyphPattern.TYPING, feed[2].pattern)
        assertEquals("TYPING • TAP TO UNLOCK", feed[2].headline)
    }

    @Test
    fun sessionDismissal_hidesAlertWithoutMutatingUnreadCount() {
        val unreadChat = chat("u1", "Maya", "See you at 8", unread = 4, tsMs = 600_000L)
        val initialFeed = buildGlyphFeed(
            currentUserId = me,
            chats = listOf(unreadChat),
            lockedChatIds = emptySet(),
            typingByChatId = emptyMap()
        )
        assertEquals(1, initialFeed.size)
        val key = initialFeed.first().key

        val afterDismiss = buildGlyphFeed(
            currentUserId = me,
            chats = listOf(unreadChat),
            lockedChatIds = emptySet(),
            typingByChatId = emptyMap(),
            dismissedKeys = setOf(key)
        )
        assertEquals(1, afterDismiss.size)
        assertEquals(GlyphPattern.IDLE, afterDismiss.first().pattern)
        // Original chat unread count must remain untouched
        assertEquals(4, unreadChat.unreadCountFor(me))
    }

    @Test
    fun unreadCap_limitsToEightNewest() {
        val many = (1..12).map { i ->
            chat("c$i", "User$i", "Msg $i", unread = 1, tsMs = i * 1000L)
        }
        val feed = buildGlyphFeed(
            currentUserId = me,
            chats = many,
            lockedChatIds = emptySet(),
            typingByChatId = emptyMap()
        )
        assertEquals(8, feed.size)
        assertTrue(feed.first().eyebrow.contains("USER12"))
        assertTrue(feed.last().eyebrow.contains("USER5"))
    }

    @Test
    fun indexCycling_wrapsAroundCleanly() {
        assertEquals(1, nextGlyphIndex(0, 3))
        assertEquals(2, nextGlyphIndex(1, 3))
        assertEquals(0, nextGlyphIndex(2, 3))
        assertEquals(2, prevGlyphIndex(0, 3))
        assertEquals(1, prevGlyphIndex(2, 3))
        assertEquals(0, nextGlyphIndex(0, 1))
        assertEquals(0, prevGlyphIndex(0, 1))
    }
}
