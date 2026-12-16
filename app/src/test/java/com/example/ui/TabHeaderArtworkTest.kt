package com.example.ui

import com.example.data.HeaderArtworkModes
import com.example.ui.theme.HEADER_ARTWORK_ROTATION_MS
import com.example.ui.theme.HeaderThemeSlot
import com.example.ui.theme.computeAutoHeaderSlotIndex
import com.example.ui.theme.resolveActiveHeaderSlot
import org.junit.Assert.assertEquals
import org.junit.Test

class TabHeaderArtworkTest {

    private fun sampleSlots(photoCount: Int): List<HeaderThemeSlot> = buildList {
        add(HeaderThemeSlot.DefaultAnimatedSky)
        for (i in 1..photoCount) {
            add(
                HeaderThemeSlot.PhotoAsset(
                    slotIndex = i,
                    fileName = "header_${i.toString().padStart(2, '0')}.jpeg",
                    assetPath = "file:///android_asset/headers/header_${i.toString().padStart(2, '0')}.jpeg"
                )
            )
        }
    }

    @Test
    fun autoRotationStepsEveryThreeHoursAcrossAllSlots() {
        val totalSlots = 11 // Index 0 (Animated Default) + 10 JPEG headers
        val threeHoursMs = 3L * 60L * 60L * 1000L
        assertEquals(threeHoursMs, HEADER_ARTWORK_ROTATION_MS)

        for (slot in 0 until totalSlots) {
            assertEquals(slot, computeAutoHeaderSlotIndex(slot * threeHoursMs, totalSlots))
            assertEquals(slot, computeAutoHeaderSlotIndex(slot * threeHoursMs + threeHoursMs - 1L, totalSlots))
        }
        // Wraps cleanly back to Index 0 (DefaultAnimatedSky) after 33 hours
        assertEquals(0, computeAutoHeaderSlotIndex(totalSlots * threeHoursMs, totalSlots))
    }

    @Test
    fun emptyHeadersFolderFallsBackSafelyToAnimatedDefault() {
        val slots = sampleSlots(0)
        assertEquals(0, computeAutoHeaderSlotIndex(System.currentTimeMillis(), slots.size))
        assertEquals(
            HeaderThemeSlot.DefaultAnimatedSky,
            resolveActiveHeaderSlot(slots, HeaderArtworkModes.AUTO, nowMs = 99_999_999L)
        )
        assertEquals(
            HeaderThemeSlot.DefaultAnimatedSky,
            resolveActiveHeaderSlot(slots, HeaderArtworkModes.photoKey(3), nowMs = 99_999_999L)
        )
    }

    @Test
    fun manualPreviewOverridesSelectExactSlotOrFallbackSafely() {
        val slots = sampleSlots(10)
        val photo4 = resolveActiveHeaderSlot(
            slots = slots,
            selectionMode = HeaderArtworkModes.assetKey("header_04.jpeg"),
            nowMs = 0L
        )
        assertEquals(4, photo4.slotIndex)

        val defaultSlot = resolveActiveHeaderSlot(
            slots = slots,
            selectionMode = HeaderArtworkModes.DEFAULT_ANIMATED,
            nowMs = HEADER_ARTWORK_ROTATION_MS * 5
        )
        assertEquals(HeaderThemeSlot.DefaultAnimatedSky, defaultSlot)

        val missingAssetFallback = resolveActiveHeaderSlot(
            slots = slots,
            selectionMode = HeaderArtworkModes.assetKey("deleted_header.jpeg"),
            nowMs = HEADER_ARTWORK_ROTATION_MS * 2
        )
        assertEquals(HeaderThemeSlot.DefaultAnimatedSky, missingAssetFallback)
    }
}
