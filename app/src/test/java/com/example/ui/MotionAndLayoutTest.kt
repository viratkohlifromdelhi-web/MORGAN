package com.example.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.FeedbackManager
import com.example.ui.components.FeedbackSettingsSection
import com.example.ui.theme.CarnivalAccentGold
import com.example.ui.theme.CarnivalCanvas
import com.example.ui.theme.CarnivalDanger
import com.example.ui.theme.CarnivalFocus
import com.example.ui.theme.CarnivalOnPrimary
import com.example.ui.theme.CarnivalPrimary
import com.example.ui.theme.CarnivalSecondary
import com.example.ui.theme.CarnivalTextPrimary
import com.example.ui.theme.EspressoAccentGold
import com.example.ui.theme.EspressoCanvas
import com.example.ui.theme.EspressoDanger
import com.example.ui.theme.EspressoFocus
import com.example.ui.theme.EspressoOnPrimary
import com.example.ui.theme.EspressoPrimary
import com.example.ui.theme.EspressoSecondary
import com.example.ui.theme.EspressoTextPrimary
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.OatAccentGold
import com.example.ui.theme.OatCanvas
import com.example.ui.theme.OatDanger
import com.example.ui.theme.OatFocus
import com.example.ui.theme.OatOnPrimary
import com.example.ui.theme.OatPrimary
import com.example.ui.theme.OatSecondary
import com.example.ui.theme.OatTextPrimary
import com.example.ui.theme.contrastRatio
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.resolveContrastForeground
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 36], application = Application::class, qualifiers = "w360dp-h800dp")
class MotionAndLayoutTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun eclipseThemePersistsAndCyclesWithoutChangingLegacyKeys() {
        val modes = com.example.data.ThemeMode.entries
        for (mode in modes) {
            assertEquals(mode, com.example.data.ThemeMode.fromStored(mode.name))
            var walked = mode
            repeat(modes.size) { walked = walked.next() }
            assertEquals(mode, walked)
        }
        val cinematicModes = listOf(
            com.example.data.ThemeMode.DOOMSDAY,
            com.example.data.ThemeMode.NARUTO,
            com.example.data.ThemeMode.DUNE,
            com.example.data.ThemeMode.LOTR,
            com.example.data.ThemeMode.INCEPTION
        )
        val distinctPrimaries = cinematicModes.map { mode ->
            val palette = com.example.ui.theme.morganColorsForMode(mode)
            assertTrue("${mode.name} isCinematicTheme", palette.isCinematicTheme)
            assertTrue("${mode.name} primary contrast", contrastRatio(palette.primary, palette.onPrimary) >= 4.5)
            assertTrue("${mode.name} textPrimary contrast", contrastRatio(palette.textPrimary, palette.canvas) >= 4.5)
            assertTrue("${mode.name} textSecondary contrast", contrastRatio(palette.textSecondary, palette.surfaceElevated) >= 4.5)
            palette.primary
        }.toSet()
        assertEquals(cinematicModes.size, distinctPrimaries.size)
    }

    @Test
    fun eclipseFollowsAppAndRespectsPaperChat() {
        val mode = androidx.compose.runtime.mutableStateOf(com.example.data.ThemeMode.DOOMSDAY)
        val chat = androidx.compose.runtime.mutableStateOf(com.example.data.MorganChatTheme.MIDNIGHT_CARNIVAL)
        compose.setContent {
            MorganTheme(themeSettings = com.example.data.ThemeSettings(themeMode = mode.value)) {
                com.example.ui.theme.MorganChatWindowTheme(chatTheme = chat.value) {
                    val palette = MorganTheme.colors
                    androidx.compose.material3.Text(when {
                        palette.isDoomsday -> "Eclipse"
                        palette.isDark -> "Valley"
                        else -> "Paper"
                    })
                }
            }
        }
        compose.onNodeWithText("Eclipse").assertIsDisplayed()
        compose.runOnIdle { chat.value = com.example.data.MorganChatTheme.OAT_LIGHT }
        compose.onNodeWithText("Paper").assertIsDisplayed()
        compose.runOnIdle {
            chat.value = com.example.data.MorganChatTheme.MIDNIGHT_CARNIVAL
            mode.value = com.example.data.ThemeMode.ESPRESSO_DARK
        }
        compose.onNodeWithText("Valley").assertIsDisplayed()
    }

    @Test
    fun gameBannersSwitchAtLargeFontScale() {
        val selected = androidx.compose.runtime.mutableIntStateOf(0)
        compose.setContent {
            CompositionLocalProvider(LocalReducedMotion provides true,
                LocalDensity provides Density(LocalDensity.current.density, 1.6f)) {
                com.example.ui.theme.GameBanners(selected.intValue) { selected.intValue = it }
            }
        }
        listOf("snakes", "chess", "dots", "strike", "ttt", "ludo").forEach { tag ->
            compose.onNodeWithTag("hub_tab_$tag").assertIsDisplayed().performClick().assertIsSelected()
        }
    }

    @Test
    fun strikePitchLobbyLaunchesSoloWithFormatAndCustomKitWithoutLocal2p() {
        val launched = mutableListOf<com.example.strikepitch.StrikePitchLaunchConfig>()
        compose.setContent {
            MorganTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    com.example.strikepitch.StrikePitchLobbySection(onLaunch = { launched.add(it) })
                }
            }
        }
        compose.onNodeWithTag("strike_p1_club_fcb").performScrollTo().performClick()
        compose.onNodeWithTag("strike_p2_club_rma").performScrollTo().performClick()
        compose.onNodeWithTag("strike_stadium_neon").performScrollTo().performClick()
        compose.onNodeWithTag("strike_format_90s").performScrollTo().performClick()
        compose.onNodeWithTag("strike_diff_world").performScrollTo().performClick()
        compose.onNodeWithTag("strike_pitch_play_1p_button").performScrollTo().performClick()
        compose.onNodeWithTag("strike_pitch_play_2p_button").assertDoesNotExist()
        compose.onNodeWithTag("strike_pitch_create_room_button").assertExists()
        compose.waitForIdle()
        assertEquals(1, launched.size)
        assertEquals(com.example.strikepitch.StrikePitchMode.SOLO_AI, launched[0].mode)
        assertEquals(com.example.strikepitch.StrikePitchClub.BARCELONA, launched[0].p1Club)
        assertEquals(com.example.strikepitch.StrikePitchClub.REAL_MADRID, launched[0].p2Club)
        assertEquals(com.example.strikepitch.StrikePitchStadium.NEON, launched[0].stadium)
        assertEquals(com.example.strikepitch.StrikePitchMatchFormat.TIMED_90S, launched[0].matchFormat)
        assertEquals(com.example.strikepitch.StrikePitchDifficulty.WORLD_CLASS, launched[0].difficulty)
        assertTrue(launched[0].autoStart)
    }

    @Test
    fun strikePitchLobbyOnlineCreateAndJoinCallbacksWork() {
        var createdClub: com.example.strikepitch.StrikePitchClub? = null
        var createdFormat: com.example.strikepitch.StrikePitchMatchFormat? = null
        var joinedPair: Pair<String, com.example.strikepitch.StrikePitchClub>? = null
        compose.setContent {
            MorganTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    com.example.strikepitch.StrikePitchLobbySection(
                        onLaunch = {},
                        lobbyState = com.example.strikepitch.StrikePitchLobbyUiState(joinCodeInput = "4829"),
                        onCreateOnlineRoom = { _, fmt, p1, _, _, _, _ ->
                            createdClub = p1
                            createdFormat = fmt
                        },
                        onJoinOnlineRoom = { code, club, _ -> joinedPair = code to club }
                    )
                }
            }
        }
        compose.onNodeWithTag("strike_p1_club_ars").performScrollTo().performClick()
        compose.onNodeWithTag("strike_format_ft7").performScrollTo().performClick()
        compose.onNodeWithTag("strike_pitch_create_room_button").performScrollTo().performClick()
        compose.onNodeWithTag("strike_pitch_join_room_button").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(com.example.strikepitch.StrikePitchClub.ARSENAL, createdClub)
        assertEquals(com.example.strikepitch.StrikePitchMatchFormat.FIRST_TO_7, createdFormat)
        assertEquals("4829", joinedPair?.first)
        assertEquals(com.example.strikepitch.StrikePitchClub.ARSENAL, joinedPair?.second)
    }

    @Test
    fun launchBrandFitsSmallScreenWithMotionDisabled() {
        compose.setContent {
            CompositionLocalProvider(com.example.ui.theme.LocalReducedMotion provides true) {
                com.example.ui.theme.MorganLaunchSignature()
            }
        }
        compose.onNodeWithText("MORGAN.").assertIsDisplayed()
    }

    @Test
    fun avatarInitialsRemainLegibleAcrossSeedPalette() {
        for (seed in 0..63) {
            val stops = com.example.ui.components.avatarGradientForSeed(seed.toString())
            for (stop in stops) {
                assertTrue(contrastRatio(androidx.compose.ui.graphics.Color(0xFFFFFAF1), stop) >= 4.5)
            }
        }
    }

    @Test
    fun allThreeThemesAndFocusRolesMeetWcagContrastThresholds() {
        // Text vs Canvas >= 4.5:1
        assertTrue(contrastRatio(EspressoTextPrimary, EspressoCanvas) >= 4.5)
        assertTrue(contrastRatio(OatTextPrimary, OatCanvas) >= 4.5)
        assertTrue(contrastRatio(CarnivalTextPrimary, CarnivalCanvas) >= 4.5)

        // Solid Accent vs On-Accent >= 4.5:1
        assertTrue(contrastRatio(EspressoOnPrimary, EspressoPrimary) >= 4.5)
        assertTrue(contrastRatio(OatOnPrimary, OatPrimary) >= 4.5)
        assertTrue(contrastRatio(CarnivalOnPrimary, CarnivalPrimary) >= 4.5)

        // Focus ring vs Canvas >= 3.0:1
        assertTrue(contrastRatio(EspressoFocus, EspressoCanvas) >= 3.0)
        assertTrue(contrastRatio(OatFocus, OatCanvas) >= 3.0)
        assertTrue(contrastRatio(CarnivalFocus, CarnivalCanvas) >= 3.0)

        // Semantic success, gold, danger vs Canvas >= 3.0:1
        listOf(EspressoSecondary, EspressoAccentGold, EspressoDanger).forEach {
            assertTrue(contrastRatio(it, EspressoCanvas) >= 3.0)
        }
        listOf(OatSecondary, OatAccentGold, OatDanger).forEach {
            assertTrue(contrastRatio(it, OatCanvas) >= 3.0)
        }
        listOf(CarnivalSecondary, CarnivalAccentGold, CarnivalDanger).forEach {
            assertTrue(contrastRatio(it, CarnivalCanvas) >= 3.0)
        }

        // Dynamic contrast solver guarantees >= 4.5:1 against arbitrary custom fills
        val customAccentFg = resolveContrastForeground(CarnivalPrimary)
        assertTrue(contrastRatio(customAccentFg, CarnivalPrimary) >= 4.5)
    }

    @Test
    fun targetRemainsTappableAtEdgeDuringPressAndReducedMotion() {
        var edgeTaps = 0
        var reducedTaps = 0
        compose.mainClock.autoAdvance = false

        compose.setContent {
            MorganTheme {
                Column {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .morganBounceClick(onClick = { edgeTaps++ })
                            .testTag("target_48dp")
                    )
                    CompositionLocalProvider(LocalReducedMotion provides true) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .morganBounceClick(onClick = { reducedTaps++ })
                                .testTag("reduced_target")
                        )
                    }
                }
            }
        }

        compose.onNodeWithTag("target_48dp").performTouchInput {
            click(Offset(x = visibleSize.width - 2f, y = visibleSize.height - 2f))
        }
        compose.mainClock.advanceTimeBy(160L)
        compose.waitForIdle()
        assertEquals(1, edgeTaps)

        compose.onNodeWithTag("reduced_target").performClick()
        compose.mainClock.advanceTimeBy(16L)
        compose.waitForIdle()
        assertEquals(1, reducedTaps)
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp")
    fun feedbackSettingsAndPreviewsRenderCleanlyAt200PercentFontScaleAndCompactScreen() {
        FeedbackManager.diagnostics.clear()
        FeedbackManager.setSoundEnabled(true)
        FeedbackManager.setHapticsEnabled(true)

        compose.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 2.0f)
            ) {
                MorganTheme {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        FeedbackSettingsSection(showMasterToggles = true, modifier = Modifier.padding(4.dp))
                    }
                }
            }
        }

        compose.onNodeWithTag("feedback_settings_section").assertIsDisplayed()
        compose.onNodeWithTag("preview_tap_btn").assertDoesNotExist()
        compose.onNodeWithText("Fine-tune feedback").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithTag("preview_tap_btn").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithTag("preview_send_btn").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithTag("preview_game_piece_btn").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithTag("restore_gentle_defaults_btn").performScrollTo().assertIsDisplayed().performClick()
        compose.waitForIdle()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp")
    fun homeHasASingleGamesActionOnSmallScreens() {
        var opens = 0
        compose.setContent {
            MorganTheme {
                ChatListPane(
                    currentUserId = "me", currentUser = null,
                    chatsState = com.example.data.UiState.Success(emptyList()),
                    selectedChatId = null, themeMode = com.example.data.ThemeMode.ESPRESSO_DARK,
                    onSelectFilter = {}, onSelectChat = {}, onOpenNewChat = {},
                    onStartDemoChat = {}, onOpenProfile = {}, onCycleTheme = {},
                    onOpenLudo = { opens++ }
                )
            }
        }
        compose.onNodeWithText("Home").assertIsDisplayed()
        compose.onNodeWithTag("header_search_chat_button").assertDoesNotExist()
        compose.onNodeWithTag("header_compose_button").assertDoesNotExist()
        compose.onNodeWithTag("header_ludo_button").assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertEquals(1, opens)
    }

    @Test
    fun draggingAcrossChatRowsDoesNotDispatchAClick() {
        var opened = 0
        compose.setContent {
            MorganTheme {
                Column(Modifier.size(220.dp).verticalScroll(rememberScrollState()).testTag("scroll_rows")) {
                    repeat(10) {
                        Box(Modifier.size(180.dp).morganBounceClick { opened++ })
                    }
                }
            }
        }
        compose.onNodeWithTag("scroll_rows").performTouchInput { swipeUp() }
        compose.waitForIdle()
        assertEquals(0, opened)
    }

    @Test
    fun draftBadgeFollowsTheRightChatAndDoesNotChangeUnreadCounts() {
        val rooms = listOf("room-a", "room-b").map {
            com.example.data.ChatRoom(id = it, isGroup = true, groupName = it, lastMessageText = "Hello")
        }
        val home = UiDisplayModelMapper.buildHomeFilteredLists(
            rooms, "me", emptySet(), emptyMap(), emptyMap(), draftIds = setOf("room-b")
        )
        assertEquals(listOf("room-b"), home.all.filter { it.hasDraft }.map { it.chatId })
        assertEquals(0, home.unreadCount)
        compose.setContent {
            MorganTheme {
                ChatListPane(
                    currentUserId = "me", currentUser = null,
                    chatsState = com.example.data.UiState.Success(rooms),
                    selectedChatId = null, themeMode = com.example.data.ThemeMode.ESPRESSO_DARK,
                    homeFilteredListsFlow = kotlinx.coroutines.flow.MutableStateFlow(home),
                    onSelectFilter = {}, onSelectChat = {}, onOpenNewChat = {},
                    onStartDemoChat = {}, onOpenProfile = {}, onCycleTheme = {}
                )
            }
        }
        compose.onNodeWithTag("home_draft_room-b", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("home_draft_room-a", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("Home").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("chat_item_room-b").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp")
    fun dockCanSelectProfileWithLargeText() {
        var chosen = com.example.ui.components.WorkspaceNavTab.CHATS
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                MorganTheme {
                    com.example.ui.components.FloatingPillNavDock(
                        activeTab = com.example.ui.components.WorkspaceNavTab.CHATS, onSelectTab = { chosen = it }
                    )
                }
            }
        }
        compose.onNodeWithTag("dock_tab_chats").assertIsSelected()
        compose.onNodeWithTag("dock_tab_profile").assertIsDisplayed().performClick()
        assertEquals(com.example.ui.components.WorkspaceNavTab.PROFILE, chosen)
    }

    @Test
    fun profileWallpaperStageLeavesClearanceAboveFollowersAndSwitchesThemes() {
        val currentMode = androidx.compose.runtime.mutableStateOf(com.example.data.ThemeMode.DOOMSDAY)
        compose.setContent {
            MorganTheme(themeSettings = com.example.data.ThemeSettings(themeMode = currentMode.value)) {
                MagazineProfileScreen(
                    userProfile = com.example.data.UserProfile(
                        uid = "u1",
                        displayName = "Morgan Player",
                        followersCount = 12,
                        followingCount = 8
                    ),
                    privateDetails = null,
                    recentSessions = emptyList(),
                    chats = emptyList(),
                    themeSettings = com.example.data.ThemeSettings(themeMode = currentMode.value),
                    isUploadingAvatar = false,
                    isVerifyingGmail = false,
                    onUploadAvatar = {},
                    onVerifyGmail = {},
                    onCheckGmailStatus = {},
                    onEditProfile = {},
                    onSelectThemeMode = { currentMode.value = it },
                    onSignOut = {}
                )
            }
        }

        val titleBounds = compose.onNodeWithText("Profile").fetchSemanticsNode().boundsInRoot
        val followersBounds = compose.onNodeWithTag("profile_followers_stat").fetchSemanticsNode().boundsInRoot
        val stageGapPx = followersBounds.top - titleBounds.bottom
        val minClearancePx = with(compose.density) { 100.dp.toPx() }
        assertTrue(
            "Expected >= 100dp wallpaper clearance between Profile title and Followers table, got ${stageGapPx}px",
            stageGapPx >= minClearancePx
        )

        compose.onNodeWithTag("profile_theme_quote").assertIsDisplayed()
        compose.onNodeWithTag("profile_appearance_disclosure").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("profile_theme_naruto_card").performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals(com.example.data.ThemeMode.NARUTO, currentMode.value)
        assertEquals(
            com.example.ui.components.BuiltInHeaderTheme.NARUTO,
            com.example.ui.components.SessionHeaderManager.activeEntry.value.theme
        )
    }
}
