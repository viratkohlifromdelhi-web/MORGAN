package com.example.ui

import com.example.data.ChatRoom
import com.example.data.MessageDeliveryStatus
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class ChatReceiptSyncUnitTest {

    private val me = "user_me"
    private val peerA = "user_peer_a"
    private val peerB = "user_peer_b"

    @Test
    fun dmReceiptStatusResolvesFromLastReadAtAndLastDeliveredAtWhenStatusMissing() {
        val msgTs = 1_700_000_000_000L
        val baseRoom = ChatRoom(
            id = "dm_1",
            isGroup = false,
            participantIds = listOf(me, peerA),
            lastMessageText = "Hey there",
            lastMessageSenderId = me,
            lastMessageStatus = "sent",
            lastMessageAt = Timestamp(Date(msgTs)),
            lastMessageTimestampMs = 0L // Simulate cache / pending server timestamp fallback
        )

        assertEquals(
            MessageDeliveryStatus.SENT,
            baseRoom.receiptStatusFor(
                currentUserId = me,
                messageTimestampMs = maxOf(baseRoom.lastMessageTimestampMs, baseRoom.lastMessageAt?.toDate()?.time ?: 0L),
                useRoomLastStatusFallback = true
            )
        )

        val deliveredByTimestamp = baseRoom.copy(
            lastDeliveredAt = mapOf(peerA to Timestamp(Date(msgTs + 500L)))
        )
        assertEquals(
            MessageDeliveryStatus.DELIVERED,
            deliveredByTimestamp.receiptStatusFor(
                currentUserId = me,
                messageTimestampMs = maxOf(deliveredByTimestamp.lastMessageTimestampMs, deliveredByTimestamp.lastMessageAt?.toDate()?.time ?: 0L),
                useRoomLastStatusFallback = true
            )
        )

        val seenByTimestamp = deliveredByTimestamp.copy(
            lastReadAt = mapOf(peerA to Timestamp(Date(msgTs + 1_000L)))
        )
        assertEquals(
            MessageDeliveryStatus.SEEN,
            seenByTimestamp.receiptStatusFor(
                currentUserId = me,
                messageTimestampMs = maxOf(seenByTimestamp.lastMessageTimestampMs, seenByTimestamp.lastMessageAt?.toDate()?.time ?: 0L),
                useRoomLastStatusFallback = true
            )
        )
    }

    @Test
    fun groupReceiptStatusRequiresAllOtherMembersAndPromotesCleanly() {
        val msgTs = 1_700_000_100_000L
        val partialDeliveredGroup = ChatRoom(
            id = "grp_1",
            isGroup = true,
            groupName = "Night Squad",
            participantIds = listOf(me, peerA, peerB),
            lastMessageText = "📷 Photo",
            lastMessageSenderId = me,
            lastMessageStatus = "sent",
            lastMessageAt = Timestamp(Date(msgTs)),
            deliveryCursors = mapOf(peerA to msgTs)
        )

        assertEquals(
            MessageDeliveryStatus.SENT,
            partialDeliveredGroup.receiptStatusFor(
                currentUserId = me,
                messageTimestampMs = maxOf(partialDeliveredGroup.lastMessageTimestampMs, partialDeliveredGroup.lastMessageAt?.toDate()?.time ?: 0L),
                useRoomLastStatusFallback = true
            )
        )

        val allDeliveredGroup = partialDeliveredGroup.copy(
            lastDeliveredAt = mapOf(peerB to Timestamp(Date(msgTs)))
        )
        assertEquals(
            MessageDeliveryStatus.DELIVERED,
            allDeliveredGroup.receiptStatusFor(
                currentUserId = me,
                messageTimestampMs = maxOf(allDeliveredGroup.lastMessageTimestampMs, allDeliveredGroup.lastMessageAt?.toDate()?.time ?: 0L),
                useRoomLastStatusFallback = true
            )
        )

        val allSeenGroup = allDeliveredGroup.copy(
            readCursors = mapOf(peerA to msgTs),
            lastReadAt = mapOf(peerB to Timestamp(Date(msgTs + 200L)))
        )
        assertEquals(
            MessageDeliveryStatus.SEEN,
            allSeenGroup.receiptStatusFor(
                currentUserId = me,
                messageTimestampMs = maxOf(allSeenGroup.lastMessageTimestampMs, allSeenGroup.lastMessageAt?.toDate()?.time ?: 0L),
                useRoomLastStatusFallback = true
            )
        )
    }

    @Test
    fun uiChatRowsPreserveOutgoingTicksAcrossTextEmojiMediaVoiceGifAndGameInvites() {
        val msgTs = 1_700_000_200_000L
        val previews = listOf(
            "text_dm" to Pair(false, "Hello world"),
            "emoji_dm" to Pair(false, "❤️🔥"),
            "photo_dm" to Pair(false, "📷 Photo"),
            "voice_dm" to Pair(false, "Voice note (0:06)"),
            "gif_dm" to Pair(false, "Sent a GIF"),
            "invite_grp" to Pair(true, "🎲 Join my Ludo match • Room ABCD12")
        )

        val rooms = previews.mapIndexed { index, (id, spec) ->
            ChatRoom(
                id = id,
                isGroup = spec.first,
                groupName = if (spec.first) "Squad" else null,
                participantIds = if (spec.first) listOf(me, peerA, peerB) else listOf(me, peerA),
                lastMessageText = spec.second,
                lastMessageSenderId = me,
                lastMessageStatus = "read",
                lastMessageAt = Timestamp(Date(msgTs + index)),
                lastMessageTimestampMs = msgTs + index
            )
        }

        val rows = UiDisplayModelMapper.buildUiChatRows(
            chats = rooms,
            currentUserId = me,
            onlineUserIds = emptySet(),
            typingByChatId = emptyMap()
        )

        assertEquals(previews.size, rows.size)
        rows.forEach { row ->
            assertTrue("Expected outgoing tick on ${row.chatId}", row.isLastMessageOutgoing)
            assertEquals("Expected SEEN on ${row.chatId}", MessageDeliveryStatus.SEEN, row.lastReceiptStatus)
        }

        val inviteRow = rows.firstOrNull { it.chatId == "invite_grp" }
        assertNotNull(inviteRow)
        assertEquals(ChatPreviewBadgeKind.LUDO, inviteRow?.previewBadgeKind)

        val emptyRoom = ChatRoom(
            id = "empty_dm",
            isGroup = false,
            participantIds = listOf(me, peerA),
            lastMessageText = "",
            lastMessageSenderId = ""
        )
        val emptyRow = UiDisplayModelMapper.buildUiChatRows(
            chats = listOf(emptyRoom),
            currentUserId = me,
            onlineUserIds = emptySet(),
            typingByChatId = emptyMap()
        ).first()
        assertFalse(emptyRow.isLastMessageOutgoing)
    }
}
