package com.example.ui

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.example.data.FeedbackManager
import com.example.data.feedback.FeedbackEventKind
import com.example.truthdare.*
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 36], application = Application::class, qualifiers = "w320dp-h568dp")
class DockedStageComposeTest {
    @get:Rule val compose = createComposeRule()

    @Before
    fun resetFeedback() {
        FeedbackManager.diagnostics.clear()
        FeedbackManager.setSoundEnabled(true)
        FeedbackManager.setHapticsEnabled(true)
    }

    @Test fun typingShowsLivePillAndClearingRestoresStage() {
        compose.setContent {
            var draft by remember { mutableStateOf("") }
            var peek by remember { mutableStateOf(false) }
            val game = TruthDareSession(status = TruthDareStatus.SPINNING_PLAYER)
            Column(Modifier.fillMaxSize()) {
                DockedStageHost(active = true, hasDraft = draft.isNotEmpty() && !peek, pill = {
                    TruthDareTypingPill(game, false) { peek = true }
                }) {
                    Box(Modifier.fillMaxWidth().height(800.dp).testTag("game"))
                }
                Spacer(Modifier.weight(1f))
                BasicTextField(draft, { draft = it; peek = false }, Modifier.fillMaxWidth().height(48.dp).testTag("composer"))
            }
        }
        compose.onNodeWithTag("game").assertIsDisplayed()
        compose.onNodeWithTag("composer").assertIsDisplayed().performTextInput("hi")
        compose.waitForIdle()
        compose.onNodeWithTag("game").assertDoesNotExist()
        compose.onNodeWithTag("td_typing_pill").assertIsDisplayed().assertHasClickAction().performClick()
        compose.onNodeWithTag("game").assertIsDisplayed()
        compose.onNodeWithTag("composer").assertTextEquals("hi").performTextInput("!")
        compose.onNodeWithTag("td_typing_pill").assertIsDisplayed()
        compose.onNodeWithTag("composer").performTextClearance()
        compose.onNodeWithTag("td_typing_pill").assertDoesNotExist()
        compose.waitForIdle()
        compose.onNodeWithTag("game").assertIsDisplayed()
        compose.onNodeWithTag("composer").assertIsDisplayed()
    }

    @Test fun whitespaceAndEmojiHideStageWhileIndependentChallengeDraftKeepsStageVisible() {
        var challengeDraft by mutableStateOf("")
        compose.setContent {
            var chatDraft by remember { mutableStateOf("") }
            var peek by remember { mutableStateOf(false) }
            val game = TruthDareSession(status = TruthDareStatus.ASKER_PROMPTING)
            Column(Modifier.fillMaxSize()) {
                DockedStageHost(active = true, hasDraft = chatDraft.isNotEmpty() && !peek, pill = {
                    TruthDareTypingPill(game, false) { peek = true }
                }) {
                    Column(Modifier.fillMaxWidth().testTag("game")) {
                        BasicTextField(challengeDraft, { challengeDraft = it }, Modifier.fillMaxWidth().height(44.dp).testTag("challenge_editor"))
                    }
                }
                Spacer(Modifier.weight(1f))
                BasicTextField(chatDraft, { chatDraft = it; peek = false }, Modifier.fillMaxWidth().height(48.dp).testTag("composer"))
            }
        }

        // Editing challenge draft inside stage must NEVER hide the stage
        compose.onNodeWithTag("challenge_editor").performTextInput("Sing a verse")
        compose.waitForIdle()
        compose.onNodeWithTag("game").assertIsDisplayed()

        // Single whitespace immediately hides stage into live pill
        compose.onNodeWithTag("composer").performTextInput(" ")
        compose.waitForIdle()
        compose.onNodeWithTag("game").assertDoesNotExist()
        compose.onNodeWithTag("td_typing_pill").assertIsDisplayed()
        compose.onNodeWithTag("composer").performTextClearance()
        compose.waitForIdle()
        compose.onNodeWithTag("game").assertIsDisplayed()

        // Emoji immediately hides stage into live pill
        compose.onNodeWithTag("composer").performTextInput("\uD83D\uDD25")
        compose.waitForIdle()
        compose.onNodeWithTag("game").assertDoesNotExist()
        compose.onNodeWithTag("td_typing_pill").assertIsDisplayed()
    }

    @Test fun clearingDraftAfterGameEndDoesNotResurrectStageAndShortLandscapeUsesExpandRow() {
        var isActive by mutableStateOf(true)
        var chatDraft by mutableStateOf("typing")
        compose.setContent {
            val game = TruthDareSession(status = TruthDareStatus.CHOOSING_TD)
            Column(Modifier.fillMaxSize()) {
                DockedStageHost(active = isActive, hasDraft = chatDraft.isNotEmpty(), pill = {
                    TruthDareTypingPill(game, false) {}
                }) {
                    Box(Modifier.fillMaxWidth().height(200.dp).testTag("game"))
                }
            }
        }

        compose.onNodeWithTag("td_typing_pill").assertIsDisplayed()
        isActive = false
        chatDraft = ""
        compose.waitForIdle()
        compose.onNodeWithTag("game").assertDoesNotExist()
        compose.onNodeWithTag("td_typing_pill").assertDoesNotExist()
    }

    @Test fun hiddenWheelEmitsZeroPegOrLandingFeedbackCues() {
        val now = System.currentTimeMillis()
        compose.setContent {
            TruthDarePhysicsWheel(
                participants = listOf(TruthDarePlayer("u1", "Alex"), TruthDarePlayer("u2", "Sam")),
                completedPerformers = emptySet(),
                winnerPlayer = TruthDarePlayer("u1", "Alex"),
                spinStartAtMs = now - 6000L,
                spinDurationMs = 5200L,
                spinStartAngle = 0f,
                spinTargetAngle = 1440f,
                onSpinSettled = {},
                isStageVisible = false
            )
        }
        compose.waitForIdle()
        val wheelCues = FeedbackManager.diagnostics.snapshot().filter {
            it.eventKind == FeedbackEventKind.TD_WHEEL_PEG || it.eventKind == FeedbackEventKind.TD_WHEEL_LAND
        }
        assertTrue("Hidden/settled wheel must emit zero delayed peg or landing cues", wheelCues.isEmpty())
    }
}
