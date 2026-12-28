package com.example.ui

import com.example.data.HeaderArtworkModes
import com.example.ui.components.BuiltInHeaderTheme
import com.example.ui.components.computeNextLaunchHeaderIndex
import com.example.ui.theme.resolveBuiltInHeaderTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TabHeaderArtworkTest {

    @Test
    fun builtInHeaderThemesContainExactSixOriginalThemesFromArcaneAndInfine() {
        val themes = BuiltInHeaderTheme.entries
        assertEquals(7, themes.size)
        assertEquals(
            listOf(
                BuiltInHeaderTheme.CRESCENT_SKY,
                BuiltInHeaderTheme.DOOMSDAY,
                BuiltInHeaderTheme.NARUTO,
                BuiltInHeaderTheme.DUNE,
                BuiltInHeaderTheme.LOTR,
                BuiltInHeaderTheme.INCEPTION,
                BuiltInHeaderTheme.NOTHING
            ),
            themes
        )
        assertNull(BuiltInHeaderTheme.CRESCENT_SKY.drawableRes)
        assertNull(BuiltInHeaderTheme.NOTHING.drawableRes)
        themes.filter { it != BuiltInHeaderTheme.CRESCENT_SKY && it != BuiltInHeaderTheme.NOTHING }.forEach { cinematic ->
            assertNotNull("${cinematic.name} must reference an infine drawable", cinematic.drawableRes)
        }
    }

    @Test
    fun appOpenRotationAdvancesByOneAndWrapsCleanlyAcrossBuiltInThemes() {
        val totalThemes = BuiltInHeaderTheme.entries.size
        var prev = -1
        for (launch in 0 until totalThemes) {
            val next = computeNextLaunchHeaderIndex(prev, totalThemes)
            assertEquals(launch, next)
            prev = next
        }
        assertEquals(0, computeNextLaunchHeaderIndex(prev, totalThemes))
        assertEquals(0, computeNextLaunchHeaderIndex(-1, 0))
    }

    @Test
    fun autoAndManualBuiltInThemeOverridesResolveAndFallbackSafely() {
        assertEquals(
            BuiltInHeaderTheme.DUNE,
            resolveBuiltInHeaderTheme(HeaderArtworkModes.AUTO, sessionLaunchIndex = 3)
        )
        assertEquals(
            BuiltInHeaderTheme.LOTR,
            resolveBuiltInHeaderTheme("LOTR", sessionLaunchIndex = 0)
        )
        assertEquals(
            BuiltInHeaderTheme.CRESCENT_SKY,
            resolveBuiltInHeaderTheme(HeaderArtworkModes.DEFAULT_ANIMATED, sessionLaunchIndex = 4)
        )
        assertEquals(
            BuiltInHeaderTheme.CRESCENT_SKY,
            resolveBuiltInHeaderTheme("ASSET:deleted_header.jpeg", sessionLaunchIndex = 2)
        )
    }
}
