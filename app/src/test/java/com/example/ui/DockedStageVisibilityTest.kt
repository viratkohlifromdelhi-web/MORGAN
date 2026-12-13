package com.example.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DockedStageVisibilityTest {
    @Test fun typingAndClearingRestoresOnlyAnActiveGame() {
        assertTrue(showDockedStage(active = true, hasDraft = false))
        assertFalse(showDockedStage(active = true, hasDraft = true))
        assertTrue(showDockedStage(active = true, hasDraft = false))
        assertFalse(showDockedStage(active = false, hasDraft = true))
        assertFalse(showDockedStage(active = false, hasDraft = false))
    }
}
