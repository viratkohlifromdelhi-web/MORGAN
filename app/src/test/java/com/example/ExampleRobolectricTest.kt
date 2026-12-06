package com.example

import android.content.Context
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import com.example.data.ChatSchemaConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app resources and fonts resolve cleanly for Morgan`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Morgan", context.getString(R.string.app_name))
        assertNotNull(ResourcesCompat.getDrawable(context.resources, R.drawable.img_auth_hero_1796446419450, null))
        assertNotNull(ResourcesCompat.getDrawable(context.resources, R.drawable.img_empty_chat_1796446417801, null))
        assertNotNull(context.resources.openRawResource(R.font.fraunces))
        assertNotNull(context.resources.openRawResource(R.font.plus_jakarta_sans))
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
