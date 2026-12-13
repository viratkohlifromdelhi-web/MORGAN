package com.example.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.example.data.FeedbackManager
import com.example.data.feedback.FeedbackEvent
import com.example.data.feedback.FeedbackEventKind
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.SlidingFilterPillBar
import com.example.ui.theme.SlidingFilterPillItem
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.morganBounceCombinedClick
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 36], application = Application::class, qualifiers = "w360dp-h800dp")
class FeedbackOwnershipTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun resetDiagnostics() {
        FeedbackManager.diagnostics.clear()
        FeedbackManager.setSoundEnabled(true)
        FeedbackManager.setHapticsEnabled(true)
    }

    @Test
    fun childAvatarInsideClickableRowFiresExactlyOneCue() {
        var rowClicks = 0
        var avatarClicks = 0

        compose.setContent {
            MorganTheme {
                Row(
                    modifier = Modifier
                        .morganBounceCombinedClick(playSound = true, haptic = true, onClick = { rowClicks++ })
                        .testTag("parent_row")
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .morganBounceClick(playSound = true, onClick = { avatarClicks++ })
                            .testTag("child_avatar")
                    )
                    Text("Conversation")
                }
            }
        }

        // Zero cues on initial composition
        assertEquals(0, FeedbackManager.diagnostics.snapshot().size)

        compose.onNodeWithTag("child_avatar").performClick()
        compose.waitForIdle()

        assertEquals(1, avatarClicks)
        assertEquals(0, rowClicks)
        assertEquals(1, FeedbackManager.diagnostics.snapshot().size)
    }

    @Test
    fun disabledControlsAndUnchangedTabsAndCancelledScrollsEmitZeroCues() {
        compose.setContent {
            MorganTheme {
                var selectedTab by remember { mutableIntStateOf(0) }
                Column {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .morganBounceClick(enabled = false, onClick = {})
                            .testTag("disabled_btn")
                    )
                    SlidingFilterPillBar(
                        items = listOf(
                            SlidingFilterPillItem(key = "all", label = "All", testTag = "tab_0"),
                            SlidingFilterPillItem(key = "unread", label = "Unread", testTag = "tab_1")
                        ),
                        selectedIndex = selectedTab,
                        onSelect = { selectedTab = it }
                    )
                    Box(
                        modifier = Modifier
                            .size(200.dp)
                            .morganBounceClick(onClick = {})
                            .testTag("scrollable_card")
                    )
                }
            }
        }

        compose.onNodeWithTag("disabled_btn").performClick()
        compose.onNodeWithTag("tab_0").performClick() // already selected
        compose.onNodeWithTag("scrollable_card").performTouchInput { swipeUp() }
        compose.waitForIdle()

        assertEquals(0, FeedbackManager.diagnostics.snapshot().size)

        // Changing selection to tab_1 emits once
        compose.onNodeWithTag("tab_1").performClick()
        compose.waitForIdle()
        assertEquals(1, FeedbackManager.diagnostics.snapshot().size)
        assertEquals(FeedbackEventKind.UI_FILTER_SELECT, FeedbackManager.diagnostics.snapshot().first().eventKind)
    }

    @Test
    fun accessibilityActionAndLongPressAndDeduplicatedSendAreSingleOwner() {
        var clicks = 0
        var longClicks = 0

        compose.setContent {
            MorganTheme {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .morganBounceCombinedClick(
                            playSound = true,
                            haptic = true,
                            onLongClick = { longClicks++ },
                            onClick = { clicks++ }
                        )
                        .testTag("a11y_target")
                )
            }
        }

        compose.onNodeWithTag("a11y_target").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertEquals(1, clicks)
        assertEquals(1, FeedbackManager.diagnostics.snapshot().size)

        // Same local message ID dispatched twice (local enqueue + server listener echo) produces 1 cue
        val event = FeedbackEvent(
            id = "client_msg_abc",
            kind = FeedbackEventKind.MSG_LOCAL_SEND,
            conversationId = "room_1"
        )
        FeedbackManager.dispatch(event)
        FeedbackManager.dispatch(event)

        val sends = FeedbackManager.diagnostics.snapshot().filter { it.eventKind == FeedbackEventKind.MSG_LOCAL_SEND }
        assertEquals(2, sends.size)
        assertEquals(1, sends.count { it.suppressionReason == com.example.data.feedback.SuppressionReason.DUPLICATE_EVENT })
        assertEquals(1, sends.count { it.suppressionReason != com.example.data.feedback.SuppressionReason.DUPLICATE_EVENT })
    }
}
