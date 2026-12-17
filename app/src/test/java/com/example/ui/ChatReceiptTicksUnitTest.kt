package com.example.ui

import com.example.data.ChatRoom
import com.example.data.MessageDeliveryStatus
import com.example.data.ParticipantSummary
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class ChatReceiptTicksUnitTest {

    private fun dmChat(
        lastMsgText: String = "Hey there",
        lastSender: String = "me",
        lastTsMs: Long = 10_000L,
        lastMessageStatus: String = "sent",
        deliveredMs: Long? = null,
        readMs: Long? = null,
        unreadForMe: Int = 0
    ): ChatRoom = ChatRoom(
        id = "dm_1",
        isGroup = false,
        participantIds = listOf("me", "peer"),
        participantInfo = mapOf(
            "me" to ParticipantSummary(displayName = "Me", username = "me"),
            "peer" to ParticipantSummary(displayName = "Peer", username = "peer")
        ),
        lastMessageText = lastMsgText,
        lastMessageSenderId = lastSender,
        lastMessageTimestampMs = lastTsMs,
        lastMessageAt = Timestamp(Date(lastTsMs)),
        lastMessageStatus = lastMessageStatus,
        lastDeliveredAt = if (deliveredMs != null) mapOf("peer" to Timestamp(Date(deliveredMs))) else emptyMap(),
        lastReadAt = if (readMs != null) mapOf("peer" to Timestamp(Date(readMs))) else emptyMap(),
        unreadCount = if (unreadForMe > 0) mapOf("me" to unreadForMe) else emptyMap()
    )

    @Test
    fun dmReceiptTicksProgressThroughSentDeliveredAndSeen() {
        val sentRoom = dmChat(lastTsMs = 10_000L, lastMessageStatus = "sent")
        assertEquals(
            MessageDeliveryStatus.SENT,
            sentRoom.receiptStatusFor("me", 10_000L, useRoomLastStatusFallback = true)
        )

        val deliveredByTs = dmChat(lastTsMs = 10_000L, lastMessageStatus = "sent", deliveredMs = 10_500L)
        assertEquals(
            MessageDeliveryStatus.DELIVERED,
            deliveredByTs.receiptStatusFor("me", 10_000L, useRoomLastStatusFallback = true)
        )

        val seenByTs = dmChat(
            lastTsMs = 10_000L,
            lastMessageStatus = "delivered",
            deliveredMs = 10_500L,
            readMs = 11_000L
        )
        assertEquals(
            MessageDeliveryStatus.SEEN,
            seenByTs.receiptStatusFor("me", 10_000L, useRoomLastStatusFallback = true)
        )

        // Newer outgoing message invalidates older read timestamp -> must drop back to SENT
        val newerSent = dmChat(
            lastTsMs = 15_000L,
            lastMessageStatus = "sent",
            deliveredMs = 10_500L,
            readMs = 11_000L
        )
        assertEquals(
            MessageDeliveryStatus.SENT,
            newerSent.receiptStatusFor("me", 15_000L, useRoomLastStatusFallback = true)
        )
    }

    @Test
    fun groupReceiptTicksRequireAllRecipientsForDeliveredAndSeen() {
        val groupPartialSeen = ChatRoom(
            id = "grp_1",
            isGroup = true,
            groupName = "Weekend Squad",
            participantIds = listOf("me", "alice", "bob"),
            lastMessageText = "Ready?",
            lastMessageSenderId = "me",
            lastMessageTimestampMs = 20_000L,
            lastDeliveredAt = mapOf(
                "alice" to Timestamp(Date(20_500L)),
                "bob" to Timestamp(Date(20_600L))
            ),
            lastReadAt = mapOf(
                "alice" to Timestamp(Date(21_000L))
                // bob has not read yet
            )
        )
        assertEquals(
            MessageDeliveryStatus.DELIVERED,
            groupPartialSeen.receiptStatusFor("me", 20_000L, useRoomLastStatusFallback = true)
        )

        val groupAllSeen = groupPartialSeen.copy(
            lastReadAt = mapOf(
                "alice" to Timestamp(Date(21_000L)),
                "bob" to Timestamp(Date(22_000L))
            )
        )
        assertEquals(
            MessageDeliveryStatus.SEEN,
            groupAllSeen.receiptStatusFor("me", 20_000L, useRoomLastStatusFallback = true)
        )
    }

    @Test
    fun buildUiChatRowsAppliesTicksAcrossAllContentTypesAndClearsReadUnreads() {
        val rows = UiDisplayModelMapper.buildUiChatRows(
            chats = listOf(
                dmChat(lastMsgText = "🔥❤️", lastTsMs = 5_000L, deliveredMs = 5_100L).copy(id = "emoji"),
                dmChat(lastMsgText = "🎲 Invited you to Ludo · Room LUDO99", lastTsMs = 6_000L, readMs = 6_200L)
                    .copy(id = "invite"),
                dmChat(lastMsgText = "", lastTsMs = 6_500L, readMs = 6_800L).copy(id = "media_timestamp_only"),
                dmChat(lastMsgText = "Incoming msg", lastSender = "peer", lastTsMs = 7_000L, unreadForMe = 2).copy(
                    id = "incoming_read",
                    lastReadAt = mapOf("me" to Timestamp(Date(7_500L)))
                ),
                dmChat(lastMsgText = "This message was deleted", lastTsMs = 8_000L, readMs = 8_500L).copy(
                    id = "deleted"
                )
            ),
            currentUserId = "me",
            onlineUserIds = emptySet(),
            typingByChatId = emptyMap(),
            nowMillis = 20_000L
        )

        val byId = rows.associateBy { it.chatId }

        val emojiRow = byId.getValue("emoji")
        assertTrue(emojiRow.isLastMessageOutgoing)
        assertEquals(MessageDeliveryStatus.DELIVERED, emojiRow.lastReceiptStatus)

        val inviteRow = byId.getValue("invite")
        assertTrue(inviteRow.isLastMessageOutgoing)
        assertEquals(MessageDeliveryStatus.SEEN, inviteRow.lastReceiptStatus)

        val mediaRow = byId.getValue("media_timestamp_only")
        assertTrue(mediaRow.isLastMessageOutgoing)
        assertEquals(MessageDeliveryStatus.SEEN, mediaRow.lastReceiptStatus)

        val incomingReadRow = byId.getValue("incoming_read")
        assertFalse(incomingReadRow.isLastMessageOutgoing)
        // Stale unreadCount must be masked out when read timestamp covers lastMessageTimestampMs
        assertEquals(0, incomingReadRow.unreadCount)

        val deletedRow = byId.getValue("deleted")
        assertFalse(deletedRow.isLastMessageOutgoing)
    }
}
