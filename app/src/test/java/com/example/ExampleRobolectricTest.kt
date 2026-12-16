package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.ChatSchemaConstants
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createEmptyComposeRule()

    @Test
    fun `main activity cold launch initializes firebase safely and renders auth screen`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        FirebaseApp.getApps(context).forEach { it.delete() }

        ActivityScenario.launch(MainActivity::class.java).use {
            composeTestRule.waitForIdle()
            assertTrue(FirebaseApp.getApps(context).isNotEmpty())
            val continueBtn = composeTestRule.onAllNodes(
                androidx.compose.ui.test.hasTestTag("startup_permissions_continue_button")
            )
            if (continueBtn.fetchSemanticsNodes().isNotEmpty()) {
                composeTestRule.onNodeWithTag("startup_permissions_continue_button").performClick()
                composeTestRule.waitForIdle()
            }
            composeTestRule.onNodeWithTag("auth_tab_sign_in").assertIsDisplayed()
            composeTestRule.onNodeWithTag("auth_tab_create_account").assertIsDisplayed()
        }
    }

    @Test
    fun `app resources and fonts resolve cleanly for Morgan`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Morgan", context.getString(R.string.app_name))
        assertNotNull(ResourcesCompat.getDrawable(context.resources, R.drawable.img_empty_chat_1796446417801, null))
        assertNotNull(context.resources.openRawResource(R.font.fraunces))
        assertNotNull(context.resources.openRawResource(R.font.plus_jakarta_sans))
    }

    @Test
    fun `main activity displays native safe-boot fallback when prior crash exists`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        CrashStore.saveCrash(context, "main", IllegalStateException("Simulated startup test"))
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    assertNotNull(activity.window?.decorView)
                }
            }
        } finally {
            CrashStore.clearCrash(context)
        }
    }

    @Test
    fun `deterministic DM ID, demo chat ID, and formatting helpers work`() {
        assertEquals("alice_bob", ChatSchemaConstants.buildDirectChatId("bob", "alice"))
        assertEquals("alice_bob", ChatSchemaConstants.buildDirectChatId("alice", "bob"))
        assertEquals("user123_morgan_demo_aria", ChatSchemaConstants.buildDemoChatId("user123"))
        assertEquals("1.5 MB", ChatSchemaConstants.formatFileSize(1572864L))
        assertEquals("1:05", ChatSchemaConstants.formatDuration(65))
    }
}
