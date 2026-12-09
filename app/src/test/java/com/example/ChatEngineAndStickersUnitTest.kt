package com.example

import com.example.data.ChatMessage
import com.example.data.MessageDeliveryStatus
import com.example.data.OptimisticMessageMerger
import com.example.ui.components.KineticStickerCategory
import com.example.ui.components.KineticStickerPack
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class ChatEngineAndStickersUnitTest {

    @Test
    fun kineticStickerPack_containsAtLeast36UniqueStickersAcrossAll4Categories() {
        val all = KineticStickerPack.all
        assertTrue("Expected at least 36 curated stickers, found ${all.size}", all.size >= 36)

        val uniqueIds = all.map { it.id }.toSet()
        assertEquals("Sticker IDs must be unique", all.size, uniqueIds.size)

        KineticStickerCategory.entries.forEach { category ->
            val items = KineticStickerPack.byCategory(category)
            assertTrue("Category $category should have >= 8 stickers", items.size >= 8)
        }
    }

    @Test
    fun kineticStickerPack_resolvesNewIdsLegacyAliasesAndSearch() {
        val ludoCut = KineticStickerPack.resolveByUrl("sticker://why_me_cry")
        assertNotNull(ludoCut)
        assertEquals("why_me_cry", ludoCut?.id)
        assertEquals(KineticStickerCategory.LUDO_BANTER, ludoCut?.category)

        val legacyFire = KineticStickerPack.resolveByUrl("sticker://fire|On fire!")
        assertNotNull(legacyFire)
        assertEquals("clutch_fire", legacyFire?.id)

        assertNull(KineticStickerPack.resolveByUrl("https://example.com/test.gif"))
        assertTrue(KineticStickerPack.isStickerWireText("sticker://home_run"))
        assertFalse(KineticStickerPack.isStickerWireText("hello world"))

        val searchLudo = KineticStickerPack.search("hurry")
        assertTrue(searchLudo.any { it.id == "hurry_up" })
    }

    @Test
    fun optimisticMerger_deduplicatesConfirmedIdsAndPreservesFailedForRetry() {
        val older = listOf(
            ChatMessage(
                id = "m1",
                senderId = "u1",
                text = "Earlier",
                createdAt = Timestamp(Date(1_000L))
            )
        )
        val live = listOf(
            ChatMessage(
                id = "m2",
                senderId = "u1",
                text = "Confirmed",
                createdAt = Timestamp(Date(2_000L)),
                deliveryStatus = MessageDeliveryStatus.SENT
            )
        )
        val optimistic = listOf(
            ChatMessage(
                id = "m2", // Same pre-generated ID as live -> must be deduplicated
                senderId = "u1",
                text = "Confirmed",
                createdAt = Timestamp(Date(2_000L)),
                isPendingLocal = true,
                deliveryStatus = MessageDeliveryStatus.SENDING
            ),
            ChatMessage(
                id = "m3",
                senderId = "u1",
                text = "In flight",
                createdAt = Timestamp(Date(3_000L)),
                isPendingLocal = true,
                deliveryStatus = MessageDeliveryStatus.SENDING
            ),
            ChatMessage(
                id = "m4",
                senderId = "u1",
                text = "Offline fail",
                createdAt = Timestamp(Date(4_000L)),
                isPendingLocal = false,
                deliveryStatus = MessageDeliveryStatus.FAILED
            )
        )

        val merged = OptimisticMessageMerger.merge(older, live, optimistic)
        assertEquals(listOf("m1", "m2", "m3", "m4"), merged.map { it.id })
        assertEquals(MessageDeliveryStatus.SENT, merged[1].deliveryStatus)
        assertTrue(merged[2].isSendingLocal)
        assertTrue(merged[3].isFailedLocal)

        val markedFailed = OptimisticMessageMerger.markFailed(optimistic, "m3")
        val failedM3 = markedFailed.first { it.id == "m3" }
        assertTrue(failedM3.isFailedLocal)
        assertFalse(failedM3.isPendingLocal)

        val retriedM3 = OptimisticMessageMerger.markSending(markedFailed, "m3").first { it.id == "m3" }
        assertTrue(retriedM3.isSendingLocal)
        assertTrue(retriedM3.isPendingLocal)
    }
}
