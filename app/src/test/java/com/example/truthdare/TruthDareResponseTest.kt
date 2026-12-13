package com.example.truthdare

import org.junit.Assert.*
import org.junit.Test

class TruthDareResponseTest {
    private val round = TruthDareRound(performerUid = "player", promptAtMs = 1000L)
    private fun qualifies(sender: String = "player", at: Long = 1001L,
        type: String = "text", text: String = "Done", media: Boolean = false,
        deleted: Boolean = false, pending: Boolean = false) =
        round.acceptsResponse(sender, at, type, text, media, deleted, pending)

    @Test fun onlyCurrentPerformerAfterPrompt() {
        assertFalse(qualifies(sender = "asker"))
        assertFalse(qualifies(at = 999))
        assertFalse(qualifies(at = 1000))
        assertTrue(qualifies())
        assertFalse(round.copy(promptAtMs = 0L).acceptsResponse("player", 1001, "text", "reply", false, false, false))
    }

    @Test fun excludeUnsentDeletedAndAutomaticMessages() {
        assertFalse(qualifies(text = "   "))
        assertFalse(qualifies(deleted = true))
        assertFalse(qualifies(pending = true))
        assertFalse(qualifies(type = "system"))
        assertFalse(qualifies(type = "td_leaderboard"))
        assertFalse(qualifies(text = TruthDareChallengeCodec.encodeChoiceAnnouncement(
            1, "@player", TruthDareChoice.TRUTH)))
    }

    @Test fun acceptActualMediaWithoutCaption() {
        for (type in listOf("audio", "image", "video", "gif", "file")) {
            assertFalse(qualifies(type = type, text = ""))
            assertTrue(qualifies(type = type, text = "", media = true))
        }
    }
}
