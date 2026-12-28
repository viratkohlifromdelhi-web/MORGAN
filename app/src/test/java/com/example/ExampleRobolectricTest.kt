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
// Do not start background sync before the activity initializes Firebase.
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "w360dp-h800dp-xhdpi")
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createEmptyComposeRule()

    @Test
    // Robolectric includes the method name in the Windows SQLite database path.
    fun coldStartFirebaseAndAuth() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        FirebaseApp.getApps(context).forEach { it.delete() }
        val hasGoogleServices = context.resources.getIdentifier("google_app_id", "string", context.packageName) != 0
        if (!hasGoogleServices) {
            FirebaseApp.initializeApp(
                context,
                com.google.firebase.FirebaseOptions.Builder()
                    .setApplicationId("1:123456789012:android:0123456789abcdef012345")
                    .setApiKey("AIzaSyTestOnlyKeyNotReal00000000000000")
                    .setProjectId("demo-morgan-test")
                    .setDatabaseUrl("https://demo-morgan-test-default-rtdb.firebaseio.com")
                    .build()
            )
        }

        // Robolectric API 36 reports an infinite lightZ to ThreadedRenderer on Windows.
        // Use software rendering for this auth semantics test only.
        val pm = context.packageManager
        val component = android.content.ComponentName(context, MainActivity::class.java)
        val info = pm.getActivityInfo(component, 0)
        info.flags = info.flags and android.content.pm.ActivityInfo.FLAG_HARDWARE_ACCELERATED.inv()
        org.robolectric.Shadows.shadowOf(pm).addOrUpdateActivity(info)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeTestRule.waitForIdle()
            assertTrue(FirebaseApp.getApps(context).isNotEmpty())
            val continueBtn = composeTestRule.onAllNodes(
                androidx.compose.ui.test.hasTestTag("startup_permissions_continue_button")
            )
            if (continueBtn.fetchSemanticsNodes().isNotEmpty()) {
                composeTestRule.onNodeWithTag("startup_permissions_continue_button").performClick()
                composeTestRule.waitForIdle()
            }
            // Robolectric can complete the splash transition before measuring the window.
            scenario.onActivity { activity ->
                val root = activity.window.decorView
                if (root.width == 0 || root.height == 0) {
                    val display = activity.resources.displayMetrics
                    fun exact(px: Int) = android.view.View.MeasureSpec.makeMeasureSpec(
                        px, android.view.View.MeasureSpec.EXACTLY)
                    root.requestLayout()
                    root.measure(exact(display.widthPixels), exact(display.heightPixels))
                    root.layout(0, 0, display.widthPixels, display.heightPixels)
                }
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
    // Robolectric includes the method name in the Windows SQLite database path.
    fun safeBootFallback() {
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
