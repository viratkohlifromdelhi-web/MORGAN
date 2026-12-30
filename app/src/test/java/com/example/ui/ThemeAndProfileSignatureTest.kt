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
        assertEquals(9, modes.size)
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
        assertEquals(ThemeMode.NOTHING, ThemeMode.fromStored("nothing_os"))
        assertEquals(ThemeMode.NOTHING_LIGHT, ThemeMode.fromStored("nothing_light"))
        assertEquals(ThemeMode.NOTHING_LIGHT, ThemeMode.fromStored("stale_unknown_value"))
        assertEquals(ThemeMode.NOTHING_LIGHT, ThemeMode.fromStored(null))
        assertEquals(ThemeMode.NOTHING_LIGHT, com.example.data.ThemeSettings().themeMode)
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
            ThemeMode.NOTHING to "Nothing Dark",
            ThemeMode.NOTHING_LIGHT to "Nothing Light",
            ThemeMode.OAT_LIGHT to "Rice Paper"
        )
        val nonDrawableModes = setOf(
            ThemeMode.ESPRESSO_DARK,
            ThemeMode.OAT_LIGHT,
            ThemeMode.NOTHING,
            ThemeMode.NOTHING_LIGHT
        )
        for (mode in ThemeMode.entries) {
            val signature = profileAccentForTheme(mode)
            assertEquals(mode, signature.mode)
            assertEquals(expectedLabels.getValue(mode), signature.label)
            assertTrue(signature.accentColor != signature.secondaryColor)
            if (mode in nonDrawableModes) {
                assertEquals(null, signature.headerDrawableRes)
            } else {
                assertNotNull(signature.headerDrawableRes)
            }
        }
    }

    @Test
    fun chatThemeRoundTripsAllSevenModesAndExposesIsLight() {
        val themes = MorganChatTheme.entries
        assertEquals(9, themes.size)
        for (theme in themes) {
            assertEquals(theme, MorganChatTheme.fromStored(theme.name))
            assertEquals(theme, MorganChatTheme.fromStored(theme.name.lowercase()))
            var walked = theme
            repeat(themes.size) { walked = walked.next() }
            assertEquals(theme, walked)
        }
        assertEquals(MorganChatTheme.ESPRESSO_DARK, MorganChatTheme.fromStored("dark"))
        assertEquals(MorganChatTheme.OAT_LIGHT, MorganChatTheme.fromStored("light"))
        assertEquals(MorganChatTheme.NOTHING, MorganChatTheme.fromStored("nothing_os"))
        assertEquals(MorganChatTheme.NOTHING_LIGHT, MorganChatTheme.fromStored("nothing_light"))
        assertEquals(MorganChatTheme.NOTHING_LIGHT, MorganChatTheme.fromStored("unknown"))
        assertEquals(MorganChatTheme.NOTHING_LIGHT, MorganChatTheme.fromStored(null))

        val expectedLightThemes = setOf(
            MorganChatTheme.OAT_LIGHT,
            MorganChatTheme.MATCHA_PAPER,
            MorganChatTheme.NOTHING_LIGHT
        )
        val lightThemes = themes.filter { it.isLight }.toSet()
        assertEquals(expectedLightThemes, lightThemes)
        for (theme in themes) {
            if (theme in expectedLightThemes) {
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
