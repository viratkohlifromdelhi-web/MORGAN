package com.example.ui

import androidx.compose.ui.graphics.Color
import com.example.data.MorganChatTheme
import com.example.data.ThemeMode
import com.example.data.ThemeSettings
import com.example.data.computeWhiteDefaultMigration
import com.example.ui.theme.NothingDarkTokens
import com.example.ui.theme.NothingLightColors
import com.example.ui.theme.NothingLightTokens
import com.example.ui.theme.buildChatColors
import com.example.ui.theme.contrastRatio
import com.example.ui.theme.nothingTokensFor
import com.example.ui.theme.resolveContrastForeground
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WhiteThemeDefaultAndContrastTest {

    @Test
    fun themeModeDefaultsAndFallbacksResolveToNothingLight() {
        assertEquals(ThemeMode.NOTHING_LIGHT, ThemeMode.fromStored(null))
        assertEquals(ThemeMode.NOTHING_LIGHT, ThemeMode.fromStored(""))
        assertEquals(ThemeMode.NOTHING_LIGHT, ThemeMode.fromStored("   "))
        assertEquals(ThemeMode.NOTHING_LIGHT, ThemeMode.fromStored("nonexistent_theme"))
        assertEquals(ThemeMode.NOTHING, ThemeMode.fromStored("NOTHING"))
        assertEquals(ThemeMode.NOTHING, ThemeMode.fromStored("nothing_dark"))
    }

    @Test
    fun chatThemeDefaultsAndFallbacksResolveToNothingLight() {
        assertEquals(MorganChatTheme.NOTHING_LIGHT, MorganChatTheme.fromStored(null))
        assertEquals(MorganChatTheme.NOTHING_LIGHT, MorganChatTheme.fromStored(""))
        assertEquals(MorganChatTheme.NOTHING_LIGHT, MorganChatTheme.fromStored("unknown_chat_theme"))
        assertEquals(MorganChatTheme.NOTHING, MorganChatTheme.fromStored("NOTHING"))
        assertTrue(MorganChatTheme.NOTHING_LIGHT.isLight)
        assertFalse(MorganChatTheme.NOTHING.isLight)
    }

    @Test
    fun themeSettingsDefaultsToWhiteNothingOsWithGlyphPrefsEnabled() {
        val defaults = ThemeSettings()
        assertEquals(ThemeMode.NOTHING_LIGHT, defaults.themeMode)
        assertEquals(MorganChatTheme.NOTHING_LIGHT, defaults.chatTheme)
        assertEquals(MorganChatTheme.NOTHING_LIGHT, defaults.effectiveChatTheme)
        assertFalse(defaults.chatThemeOverridesGlobal)
        assertFalse(defaults.oledPureBlack)
        assertTrue(defaults.showGlyphStrip)
        assertTrue(defaults.glyphAutoCycle)
        assertTrue(defaults.glyphGreetingOnOpen)
        assertTrue(defaults.glyphAutoSwitchMode)
    }

    @Test
    fun whiteDefaultMigrationRunsOnceOnOldFactoryDefaults() {
        val oldDefaults = listOf(null, "NOTHING", "DOOMSDAY", "MIDNIGHT_CARNIVAL", "DARK", "legacy_bogus")
        for (raw in oldDefaults) {
            val result = computeWhiteDefaultMigration(
                rawGlobal = raw,
                rawChat = null,
                alreadyMigratedWhite = false
            )
            assertTrue("Expected white migration flag for $raw", result.markWhiteMigrated)
            assertEquals("Expected NOTHING_LIGHT for $raw", ThemeMode.NOTHING_LIGHT.name, result.updatedThemeMode)
            assertEquals(MorganChatTheme.NOTHING_LIGHT.name, result.updatedChatTheme)
            assertTrue(result.clearChatOverride)
        }
    }

    @Test
    fun whiteDefaultMigrationPreservesExplicitNonDefaultThemesAndPostMigrationDarkChoice() {
        val explicitThemes = listOf("NARUTO", "DUNE", "LOTR", "INCEPTION", "OAT_LIGHT", "ESPRESSO_DARK", "NOTHING_LIGHT")
        for (raw in explicitThemes) {
            val firstRun = computeWhiteDefaultMigration(
                rawGlobal = raw,
                rawChat = MorganChatTheme.AMBER_VINYL.name,
                alreadyMigratedWhite = false
            )
            assertTrue(firstRun.markWhiteMigrated)
            assertNull("Should preserve explicit theme $raw", firstRun.updatedThemeMode)
            assertNull("Should preserve explicit chat theme for $raw", firstRun.updatedChatTheme)
            assertFalse(firstRun.clearChatOverride)
        }

        // After migration ran once, an explicit user switch back to Dark Nothing OS must stick.
        val afterSwitchToDark = computeWhiteDefaultMigration(
            rawGlobal = ThemeMode.NOTHING.name,
            rawChat = MorganChatTheme.NOTHING.name,
            alreadyMigratedWhite = true
        )
        assertFalse(afterSwitchToDark.markWhiteMigrated)
        assertNull(afterSwitchToDark.updatedThemeMode)
        assertNull(afterSwitchToDark.updatedChatTheme)
        assertFalse(afterSwitchToDark.clearChatOverride)
    }

    @Test
    fun whiteDefaultMigrationBackfillsMissingChatThemeEvenAfterMigrated() {
        val result = computeWhiteDefaultMigration(
            rawGlobal = ThemeMode.NOTHING.name,
            rawChat = null,
            alreadyMigratedWhite = true
        )
        assertFalse(result.markWhiteMigrated)
        assertNull(result.updatedThemeMode)
        assertEquals(MorganChatTheme.NOTHING_LIGHT.name, result.updatedChatTheme)
    }

    @Test
    fun ceramicTokenLadderDefinesAllSevenLayersAndBlueprintDotGrid() {
        assertEquals(Color(0xFFF3F3EE), NothingLightTokens.bgBase)
        assertEquals(Color(0xFFEAEAE3), NothingLightTokens.surfaceLow)
        assertEquals(Color(0xFFFFFFFF), NothingLightTokens.surfaceCard)
        assertEquals(Color(0xFFFFFFFF), NothingLightTokens.surfaceElevated)
        assertEquals(Color(0xDBF9F9F6), NothingLightTokens.surfaceGlass)
        assertEquals(Color(0xFFD4D4CC), NothingLightTokens.hairline)
        assertEquals(Color(0xFF17171A), NothingLightTokens.hairlineStrong)
        assertEquals(Color(0xFF111113), NothingLightTokens.inkPrimary)
        assertEquals(Color(0xFF4C4C52), NothingLightTokens.inkSecondary)
        assertEquals(Color(0xFF717178), NothingLightTokens.inkTertiary)
        assertEquals(Color(0xFFDADAD2), NothingLightTokens.dotMatrixInactive)
        assertEquals(Color(0xFF141416), NothingLightTokens.dotMatrixActive)
        assertEquals(Color(0xFFD71921), NothingLightTokens.nothingRed)
        assertEquals(Color(0x1AD71921), NothingLightTokens.nothingRedDim)
        assertTrue("dotGridColor should be translucent blueprint tint", NothingLightTokens.dotGridColor.alpha in 0.05f..0.12f)
        assertEquals(NothingLightTokens, nothingTokensFor(isDark = false))
        assertEquals(NothingDarkTokens, nothingTokensFor(isDark = true))
        assertNotEquals(NothingDarkTokens.bgBase, NothingDarkTokens.surfaceLow)
        assertNotEquals(NothingDarkTokens.surfaceLow, NothingDarkTokens.surfaceElevated)
        assertEquals(NothingLightTokens.surfaceLow, NothingLightColors.surfaceSubtle)
    }

    @Test
    fun whiteNothingOsTextAndControlsMeetWcagContrastThresholds() {
        // Core typography ink vs ceramic layers
        assertTrue(contrastRatio(NothingLightTokens.inkPrimary, NothingLightTokens.bgBase) >= 4.5)
        assertTrue(contrastRatio(NothingLightTokens.inkPrimary, NothingLightTokens.surfaceCard) >= 4.5)
        assertTrue(contrastRatio(NothingLightTokens.inkPrimary, NothingLightTokens.surfaceLow) >= 4.5)
        assertTrue(contrastRatio(NothingLightTokens.inkSecondary, NothingLightTokens.bgBase) >= 4.5)
        assertTrue(contrastRatio(NothingLightTokens.inkSecondary, NothingLightTokens.surfaceCard) >= 4.5)
        assertTrue(contrastRatio(NothingLightTokens.inkSecondary, NothingLightTokens.surfaceLow) >= 4.5)
        assertTrue(contrastRatio(NothingLightTokens.inkTertiary, NothingLightTokens.surfaceCard) >= 4.5)

        // GAMES toggle & hub tabs: selected (#FFFFFF on #141416) and unselected (#3E3E44 on #EAEAE3)
        val gamesSelectedContrast = contrastRatio(Color.White, Color(0xFF141416))
        val gamesUnselectedContrast = contrastRatio(Color(0xFF3E3E44), Color(0xFFEAEAE3))
        assertTrue("GAMES selected contrast=$gamesSelectedContrast", gamesSelectedContrast >= 4.5)
        assertTrue("GAMES unselected contrast=$gamesUnselectedContrast", gamesUnselectedContrast >= 4.5)

        // NothingToggleSwitch ON (red / obsidian) and OFF knob border visibility (non-text >= 3.0)
        assertTrue(contrastRatio(Color.White, NothingLightTokens.nothingRed) >= 4.5)
        assertTrue(contrastRatio(Color.White, NothingLightTokens.dotMatrixActive) >= 4.5)
        assertTrue(contrastRatio(Color(0xFF767670), Color.White) >= 3.0)
        assertTrue(contrastRatio(Color(0xFF767670), Color(0xFFDCDCD4)) >= 3.0)

        // Chat bubbles in NOTHING_LIGHT
        val lightChat = buildChatColors(MorganChatTheme.NOTHING_LIGHT)
        assertTrue(contrastRatio(lightChat.onOutgoingBubble, lightChat.outgoingBubble) >= 4.5)
        assertTrue(contrastRatio(lightChat.outgoingTimestamp, lightChat.outgoingBubble) >= 4.5)
        assertTrue(contrastRatio(lightChat.onIncomingBubble, lightChat.incomingBubble) >= 4.5)
        assertNotEquals(lightChat.incomingBubble, lightChat.incomingReplyBg)
        assertNotEquals(lightChat.incomingBubble, lightChat.quotedBubbleBg)

        // Luminance-aware checkmark picks dark ink on light accents
        val darkCheck = resolveContrastForeground(
            background = Color(0xFFD8E6CF),
            darkInk = Color(0xFF111113),
            lightCream = Color.White
        )
        assertEquals(Color(0xFF111113), darkCheck)
    }
}
