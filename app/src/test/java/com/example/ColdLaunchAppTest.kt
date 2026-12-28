package com.example

import android.content.Context
import android.content.pm.ActivityInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = App::class, qualifiers = "w360dp-h800dp-xhdpi")
class ColdLaunchAppTest {

    @get:Rule
    val composeTestRule = createEmptyComposeRule()

    @Test
    fun `real App and MainActivity cold start renders AuthScreen without crash`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val hasGoogleServices = context.resources.getIdentifier("google_app_id", "string", context.packageName) != 0
        if (!hasGoogleServices && com.google.firebase.FirebaseApp.getApps(context).isEmpty()) {
            com.google.firebase.FirebaseApp.initializeApp(
                context,
                com.google.firebase.FirebaseOptions.Builder()
                    .setApplicationId("1:123456789012:android:0123456789abcdef012345")
                    .setApiKey("AIzaSyTestOnlyKeyNotReal00000000000000")
                    .setProjectId("demo-morgan-test")
                    .setDatabaseUrl("https://demo-morgan-test-default-rtdb.firebaseio.com")
                    .build()
            )
        }
        val pm = context.packageManager
        val component = android.content.ComponentName(context, MainActivity::class.java)
        val info = pm.getActivityInfo(component, 0)
        info.flags = info.flags and ActivityInfo.FLAG_HARDWARE_ACCELERATED.inv()
        Shadows.shadowOf(pm).addOrUpdateActivity(info)

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeTestRule.waitForIdle()
            scenario.onActivity { activity ->
                val root = activity.window.decorView
                if (root.width == 0 || root.height == 0) {
                    val display = activity.resources.displayMetrics
                    fun exact(px: Int) = android.view.View.MeasureSpec.makeMeasureSpec(
                        px,
                        android.view.View.MeasureSpec.EXACTLY
                    )
                    root.requestLayout()
                    root.measure(exact(display.widthPixels), exact(display.heightPixels))
                    root.layout(0, 0, display.widthPixels, display.heightPixels)
                }
            }
            composeTestRule.waitForIdle()
            assertNull("Expected no startup crash saved in CrashStore", CrashStore.readCrash(context))
            composeTestRule.onNodeWithTag("auth_screen").assertIsDisplayed()
            composeTestRule.onNodeWithTag("auth_tab_sign_in").assertIsDisplayed()
        }
    }

    @Test
    fun `CrashStore clears retried non-main crash reports and stale build crashes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        CrashStore.clearCrash(context)

        CrashStore.saveCrash(context, "OkHttp Dispatcher", RuntimeException("Transient network error"))
        // First read surfaces the crash report once
        val firstRead = CrashStore.readCrash(context)
        assertTrue(firstRead != null && firstRead.summary.contains("Transient network error"))
        // Second cold boot after a non-main thread crash auto-clears so startup is never locked out
        assertNull(CrashStore.readCrash(context))

        // Simulate stale version code from previous build
        CrashStore.saveCrash(context, "main", IllegalStateException("Old version crash"))
        context.applicationContext
            .getSharedPreferences("morgan_crash", Context.MODE_PRIVATE)
            .edit()
            .putInt("crash_version_code", -999)
            .commit()
        assertNull(CrashStore.readCrash(context))
    }
}
