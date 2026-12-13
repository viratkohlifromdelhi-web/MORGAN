package com.example.data

import org.junit.Assert.*
import org.junit.Test

class MorganReleaseTest {
    private val release = MorganRelease(90, "1.89",
        "https://github.com/team/Morgan/releases/download/v1.89-90/Morgan-v1.89.apk",
        "https://team.github.io/Morgan/", "Notes")

    @Test fun promptRespectsInstalledBuildAndSnooze() {
        assertFalse(release.needsPrompt(90, 100, 0))
        assertFalse(release.needsPrompt(89, 99, 100))
        assertTrue(release.needsPrompt(89, 100, 100))
        assertTrue(release.copy(mandatory = true).needsPrompt(89, 99, 100))
        assertFalse(release.copy(mandatory = true).needsPrompt(91, 99, 100))
    }

    @Test fun pinInstallerToVersionedRelease() {
        assertEquals(release, release.validate())
        assertTrue(runCatching { release.copy(code = 91).validate() }.isFailure)
        assertTrue(runCatching { release.copy(apk = release.page).validate() }.isFailure)
    }
}
