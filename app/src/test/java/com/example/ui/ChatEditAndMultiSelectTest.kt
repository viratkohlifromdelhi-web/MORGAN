package com.example.ui

import com.example.data.ChatMessage
import com.example.data.ChatSchemaConstants
import com.example.data.MessageDeliveryStatus
import com.example.data.MessageEditValidator
import com.example.data.MessageMultiSelectHelper
import com.example.data.MessageType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatEditAndMultiSelectTest {

    @Test
    fun editEligibility_allowsOnlyOwnSentTextOrCaptionedMedia() {
        val ownText = ChatMessage(id = "m1", senderId = "u1", type = MessageType.TEXT.wireValue, text = "hello")
        val ownCaptionedPhoto = ChatMessage(id = "m2", senderId = "u1", type = MessageType.IMAGE.wireValue, text = "pic")
        val ownPhotoNoCaption = ChatMessage(id = "m3", senderId = "u1", type = MessageType.IMAGE.wireValue, text = "")
        val otherText = ChatMessage(id = "m4", senderId = "u2", type = MessageType.TEXT.wireValue, text = "hi")
        val ownDeleted = ownText.copy(id = "m5", deleted = true)
        val ownSending = ownText.copy(id = "m6", isPendingLocal = true)
        val ownFailed = ownText.copy(id = "m7", deliveryStatus = MessageDeliveryStatus.FAILED)
        val ownVoice = ChatMessage(id = "m8", senderId = "u1", type = MessageType.AUDIO.wireValue, text = "")
        val ownVideoNote = ChatMessage(id = "m9", senderId = "u1", type = MessageType.VIDEO_NOTE.wireValue, text = "")
        val systemMsg = ChatMessage(id = "m10", senderId = ChatSchemaConstants.SYSTEM_SENDER_ID, type = MessageType.SYSTEM.wireValue, text = "joined")

        assertTrue(ownText.canBeEditedBy("u1"))
        assertTrue(ownCaptionedPhoto.canBeEditedBy("u1"))
        assertFalse(ownPhotoNoCaption.canBeEditedBy("u1"))
        assertFalse(otherText.canBeEditedBy("u1"))
        assertFalse(ownDeleted.canBeEditedBy("u1"))
        assertFalse(ownSending.canBeEditedBy("u1"))
        assertFalse(ownFailed.canBeEditedBy("u1"))
        assertFalse(ownVoice.canBeEditedBy("u1"))
        assertFalse(ownVideoNote.canBeEditedBy("u1"))
        assertFalse(systemMsg.canBeEditedBy("u1"))
        assertFalse(ownText.canBeEditedBy(""))
    }

    @Test
    fun editValidator_rejectsBlankUnchangedAndOversized() {
        assertTrue(MessageEditValidator.isValidEdit("hello", "hello world"))
        assertFalse(MessageEditValidator.isValidEdit("hello", ""))
        assertFalse(MessageEditValidator.isValidEdit("hello", "   \n\t  "))
        assertFalse(MessageEditValidator.isValidEdit("hello", "  hello  "))
        assertFalse(MessageEditValidator.isValidEdit("hello", "a".repeat(ChatSchemaConstants.MAX_MESSAGE_LENGTH + 1)))
    }

    @Test
    fun multiSelectToggle_addsRemovesAndIgnoresBlank() {
        var selected = emptySet<String>()
        selected = MessageMultiSelectHelper.toggleId(selected, "")
        assertTrue(selected.isEmpty())

        selected = MessageMultiSelectHelper.toggleId(selected, "m1")
        selected = MessageMultiSelectHelper.toggleId(selected, "m2")
        assertEquals(setOf("m1", "m2"), selected)

        selected = MessageMultiSelectHelper.toggleId(selected, "m1")
        assertEquals(setOf("m2"), selected)
    }

    @Test
    fun multiSelectDeleteForEveryone_requiresAllOwnUnlessAdminOverride() {
        val own1 = ChatMessage(id = "m1", senderId = "u1", text = "a")
        val own2 = ChatMessage(id = "m2", senderId = "u1", text = "b")
        val other = ChatMessage(id = "m3", senderId = "u2", text = "c")
        val deleted = own1.copy(id = "m4", deletedForEveryone = true)
        val system = ChatMessage(id = "m5", senderId = "system", type = MessageType.SYSTEM.wireValue, text = "sys")

        assertFalse(MessageMultiSelectHelper.canDeleteAllForEveryone(emptyList(), "u1"))
        assertTrue(MessageMultiSelectHelper.canDeleteAllForEveryone(listOf(own1, own2), "u1"))
        assertFalse(MessageMultiSelectHelper.canDeleteAllForEveryone(listOf(own1, other), "u1"))
        assertTrue(MessageMultiSelectHelper.canDeleteAllForEveryone(listOf(own1, other), "u1", allowAdminOverride = true))
        assertFalse(MessageMultiSelectHelper.canDeleteAllForEveryone(listOf(own1, deleted), "u1", allowAdminOverride = true))
        assertFalse(MessageMultiSelectHelper.canDeleteAllForEveryone(listOf(own1, system), "u1", allowAdminOverride = true))
    }

    @Test
    fun multiSelectCopyFormatting_sortsSkipsDeletedAndLabelsMedia() {
        val messages = listOf(
            ChatMessage(id = "m2", senderId = "u1", type = MessageType.IMAGE.wireValue, text = "", serverTimestampMs = 200L),
            ChatMessage(id = "m1", senderId = "u1", type = MessageType.TEXT.wireValue, text = "  first  ", serverTimestampMs = 100L),
            ChatMessage(id = "m3", senderId = "u2", type = MessageType.TEXT.wireValue, text = "deleted", deleted = true, serverTimestampMs = 250L),
            ChatMessage(id = "m4", senderId = "system", type = MessageType.SYSTEM.wireValue, text = "sys", serverTimestampMs = 260L),
            ChatMessage(id = "m5", senderId = "u1", type = MessageType.FILE.wireValue, text = "", fileName = "notes.pdf", serverTimestampMs = 300L),
            ChatMessage(id = "m6", senderId = "u2", type = MessageType.IMAGE.wireValue, text = "sunset caption", serverTimestampMs = 400L)
        )
        assertEquals(
            "first\n[Photo]\n[File: notes.pdf]\nsunset caption",
            MessageMultiSelectHelper.formatCopyText(messages)
        )
    }
}
