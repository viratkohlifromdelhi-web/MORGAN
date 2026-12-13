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
import com.example.truthdare.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 36], application = Application::class, qualifiers = "w320dp-h568dp")
class DockedStageComposeTest {
    @get:Rule val compose = createComposeRule()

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
}
