package com.example.ui

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.example.data.MorganChatTheme
import com.example.data.ThemeMode
import com.example.data.UserPresenceInfo
import com.example.data.UserProfile
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.profileAccentForTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 36], application = Application::class, qualifiers = "w360dp-h800dp")
class ThemeAndProfileSignatureTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun themeModeRoundTripsAllModesAndLegacyAliases() {
        val modes = ThemeMode.entries
        assertEquals(7, modes.size)
        for (mode in modes) {
            assertEquals(mode, ThemeMode.fromStored(mode.name))
            var walked = mode
            repeat(modes.size) { walked = walked.next() }
            assertEquals(mode, walked)
        }
        assertEquals(ThemeMode.ESPRESSO_DARK, ThemeMode.fromStored("noir"))
        assertEquals(ThemeMode.ESPRESSO_DARK, ThemeMode.fromStored("ESPRESSO_DARK"))
        assertEquals(ThemeMode.ESPRESSO_DARK, ThemeMode.fromStored("dark"))
        assertEquals(ThemeMode.OAT_LIGHT, ThemeMode.fromStored("light"))
        assertEquals(ThemeMode.DOOMSDAY, ThemeMode.fromStored("stale_unknown_value"))
        assertEquals(ThemeMode.DOOMSDAY, ThemeMode.fromStored(null))
        assertEquals(ThemeMode.DOOMSDAY, com.example.data.ThemeSettings().themeMode)
    }

    @Test
    fun profileAccentSignatureCoversAllModesWithExpectedLabelsAndContrast() {
        val expectedLabels = mapOf(
            ThemeMode.ESPRESSO_DARK to "Ran",
            ThemeMode.DOOMSDAY to "Doomsday",
            ThemeMode.NARUTO to "Naruto",
            ThemeMode.DUNE to "Dune",
            ThemeMode.LOTR to "LOTR",
            ThemeMode.INCEPTION to "Inception",
            ThemeMode.OAT_LIGHT to "Rice Paper"
        )
        for (mode in ThemeMode.entries) {
            val signature = profileAccentForTheme(mode)
            assertEquals(mode, signature.mode)
            assertEquals(expectedLabels.getValue(mode), signature.label)
            assertTrue(signature.accentColor != signature.secondaryColor)
            if (mode == ThemeMode.ESPRESSO_DARK || mode == ThemeMode.OAT_LIGHT) {
                assertEquals(null, signature.headerDrawableRes)
            } else {
                assertNotNull(signature.headerDrawableRes)
            }
        }
    }

    @Test
    fun chatThemeRoundTripsAllSevenModesAndExposesIsLight() {
        val themes = MorganChatTheme.entries
        assertEquals(7, themes.size)
        for (theme in themes) {
            assertEquals(theme, MorganChatTheme.fromStored(theme.name))
            assertEquals(theme, MorganChatTheme.fromStored(theme.name.lowercase()))
            var walked = theme
            repeat(themes.size) { walked = walked.next() }
            assertEquals(theme, walked)
        }
        assertEquals(MorganChatTheme.ESPRESSO_DARK, MorganChatTheme.fromStored("dark"))
        assertEquals(MorganChatTheme.OAT_LIGHT, MorganChatTheme.fromStored("light"))
        assertEquals(MorganChatTheme.MIDNIGHT_CARNIVAL, MorganChatTheme.fromStored("unknown"))
        assertEquals(MorganChatTheme.MIDNIGHT_CARNIVAL, MorganChatTheme.fromStored(null))

        val lightThemes = themes.filter { it.isLight }.toSet()
        assertEquals(setOf(MorganChatTheme.OAT_LIGHT, MorganChatTheme.MATCHA_PAPER), lightThemes)
        for (theme in themes) {
            if (theme == MorganChatTheme.OAT_LIGHT || theme == MorganChatTheme.MATCHA_PAPER) {
                assertTrue("${theme.name} should be light", theme.isLight)
            } else {
                assertFalse("${theme.name} should not be light", theme.isLight)
            }
        }
    }

    @Test
    fun contactProfileRendersPeerThemeSignatureBadge() {
        compose.setContent {
            CompositionLocalProvider(LocalWarmOverlayActive provides false) {
                MorganTheme {
                    ContactProfileScreen(
                        contact = UserProfile(
                            uid = "peer-doom",
                            username = "doomsdayfan",
                            displayName = "Doomsday Fan",
                            theme = "DOOMSDAY"
                        ),
                        currentUserId = "me",
                        presence = UserPresenceInfo(),
                        chat = null,
                        chatTheme = MorganChatTheme.MIDNIGHT_CARNIVAL,
                        isChatMuted = false,
                        isBlockedByMe = false,
                        isBlockedByThem = false,
                        onBack = {},
                        onStartVoiceCall = {},
                        onChallengeGame = {},
                        onSearchInChat = {},
                        onToggleMute = {},
                        onSelectChatTheme = {},
                        onJumpToPinned = {},
                        onDeleteChat = {},
                        onBlockUser = {},
                        onUnblockUser = {},
                        onReportUser = { _, _ -> },
                        onLoadSharedMedia = { emptyList() },
                        onShowSnackbar = {}
                    )
                }
            }
        }
        compose.onNodeWithTag("contact_profile_theme_badge").assertIsDisplayed()
        compose.onNode(
            hasTestTag("contact_profile_theme_badge") and hasAnyDescendant(hasText("Doomsday"))
        ).assertIsDisplayed()
    }
}
