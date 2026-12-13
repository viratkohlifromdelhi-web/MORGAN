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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
    fun launchBrandFitsSmallScreenWithMotionDisabled() {
        compose.setContent {
            CompositionLocalProvider(com.example.ui.theme.LocalReducedMotion provides true) {
                com.example.ui.theme.MorganLaunchSignature()
            }
        }
        compose.onNodeWithText("Morgan").assertIsDisplayed()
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
        compose.onNodeWithTag("preview_tap_btn").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithTag("preview_send_btn").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithTag("preview_game_piece_btn").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithTag("restore_gentle_defaults_btn").performScrollTo().assertIsDisplayed().performClick()
        compose.waitForIdle()
    }
}
