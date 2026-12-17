package com.example.ui

import com.example.data.HeaderArtworkModes
import com.example.ui.components.computeNextLaunchHeaderIndex
import com.example.ui.theme.HeaderThemeSlot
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
    fun appOpenRotationAdvancesByOneAndWrapsCleanlyAcrossUnifiedPool() {
        val totalSlots = 6 // 4 Canvas scenes + 2 custom headers
        var prev = -1
        for (launch in 0 until totalSlots) {
            val next = computeNextLaunchHeaderIndex(prev, totalSlots)
            assertEquals(launch, next)
            prev = next
        }
        // Wraps back to slot 0 cleanly on next cold launch
        assertEquals(0, computeNextLaunchHeaderIndex(prev, totalSlots))
        // Handles negative/empty counts safely
        assertEquals(0, computeNextLaunchHeaderIndex(-1, 0))
    }

    @Test
    fun emptyHeadersFolderFallsBackSafelyToAnimatedDefault() {
        val slots = sampleSlots(0)
        assertEquals(
            HeaderThemeSlot.DefaultAnimatedSky,
            resolveActiveHeaderSlot(slots, HeaderArtworkModes.AUTO, sessionLaunchIndex = 3)
        )
        assertEquals(
            HeaderThemeSlot.DefaultAnimatedSky,
            resolveActiveHeaderSlot(slots, HeaderArtworkModes.photoKey(3), sessionLaunchIndex = 1)
        )
    }

    @Test
    fun sessionAutoAndManualPreviewOverridesSelectExactSlotOrFallbackSafely() {
        val slots = sampleSlots(10)

        // Session launch auto-picks deterministically without any time-based formula
        val autoSlot4 = resolveActiveHeaderSlot(
            slots = slots,
            selectionMode = HeaderArtworkModes.AUTO,
            sessionLaunchIndex = 4
        )
        assertEquals(4, autoSlot4.slotIndex)

        val photo4 = resolveActiveHeaderSlot(
            slots = slots,
            selectionMode = HeaderArtworkModes.assetKey("header_04.jpeg"),
            sessionLaunchIndex = 2
        )
        assertEquals(4, photo4.slotIndex)

        val defaultSlot = resolveActiveHeaderSlot(
            slots = slots,
            selectionMode = HeaderArtworkModes.DEFAULT_ANIMATED,
            sessionLaunchIndex = 7
        )
        assertEquals(HeaderThemeSlot.DefaultAnimatedSky, defaultSlot)

        val missingAssetFallback = resolveActiveHeaderSlot(
            slots = slots,
            selectionMode = HeaderArtworkModes.assetKey("deleted_header.jpeg"),
            sessionLaunchIndex = 2
        )
        assertEquals(HeaderThemeSlot.DefaultAnimatedSky, missingAssetFallback)
    }
}
