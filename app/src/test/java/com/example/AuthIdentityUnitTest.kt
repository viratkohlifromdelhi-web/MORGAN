package com.example

import com.example.data.AuthIdentityHelper
import com.example.data.AuthSyncWarningStore
import com.example.data.ChatSchemaConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuthIdentityUnitTest {

    @Test
    fun normalizeUserId_stripsSpacesAtSignAndLowercases() {
        assertEquals("rahul_07", AuthIdentityHelper.normalizeUserId("  Rahul_07  "))
        assertEquals("rahul_07", AuthIdentityHelper.normalizeUserId("@Rahul_07 "))
        assertEquals("rahul_07", AuthIdentityHelper.normalizeUserId(" rahul _07 "))
    }

    @Test
    fun toSyntheticEmail_unifiesUserIdAndDirectEmail() {
        assertEquals("rahul_07@chatapp.local", AuthIdentityHelper.toSyntheticEmail("Rahul_07 "))
        assertEquals("rahul_07@chatapp.local", AuthIdentityHelper.toSyntheticEmail("@rahul_07"))
        assertEquals("user@gmail.com", AuthIdentityHelper.toSyntheticEmail("  USER@Gmail.com  "))
        assertEquals(
            AuthIdentityHelper.toSyntheticEmail("rahul_07"),
            ChatSchemaConstants.syntheticAuthEmail("rahul_07")
        )
    }

    @Test
    fun buildLoginEmailCandidates_preservesOrderDeduplicatesAndAlwaysIncludesFallback() {
        val withStoredAndPending = AuthIdentityHelper.buildLoginEmailCandidates(
            rawInput = "  Rahul_07 ",
            storedAuthEmail = "rahul.verified@gmail.com",
            storedPendingEmail = "rahul.new@gmail.com"
        )
        assertEquals(
            listOf(
                "rahul.verified@gmail.com",
                "rahul.new@gmail.com",
                "rahul_07@chatapp.local"
            ),
            withStoredAndPending
        )

        val duplicateStoredSynthetic = AuthIdentityHelper.buildLoginEmailCandidates(
            rawInput = "rahul_07",
            storedAuthEmail = "rahul_07@chatapp.local",
            storedPendingEmail = "rahul_07@chatapp.local"
        )
        assertEquals(listOf("rahul_07@chatapp.local"), duplicateStoredSynthetic)

        val noFirestoreDocFallback = AuthIdentityHelper.buildLoginEmailCandidates(
            rawInput = "  @Rahul_07  ",
            storedAuthEmail = null,
            storedPendingEmail = null
        )
        assertEquals(listOf("rahul_07@chatapp.local"), noFirestoreDocFallback)

        val directGmail = AuthIdentityHelper.buildLoginEmailCandidates(
            rawInput = "  Alice@Gmail.COM ",
            storedAuthEmail = "ignored@chatapp.local",
            storedPendingEmail = "ignored2@gmail.com"
        )
        assertEquals(listOf("alice@gmail.com"), directGmail)
    }

    @Test
    fun authSyncWarningStore_postsAndClearsWarnings() {
        AuthSyncWarningStore.clear()
        assertNull(AuthSyncWarningStore.warning.value)

        AuthSyncWarningStore.post("Firestore users/uid write failed")
        assertEquals("Firestore users/uid write failed", AuthSyncWarningStore.warning.value)

        AuthSyncWarningStore.clear()
        assertNull(AuthSyncWarningStore.warning.value)
    }
}
