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
        val buildTagged = release.copy(
            code = 118,
            name = "2.16",
            apk = "https://github.com/team/Morgan/releases/download/v2.16-118/Morgan-v2.16-b118.apk"
        )
        assertEquals(buildTagged, buildTagged.validate())
        assertTrue(runCatching { release.copy(code = 91).validate() }.isFailure)
        assertTrue(runCatching { buildTagged.copy(code = 119).validate() }.isFailure)
        assertTrue(runCatching { release.copy(apk = release.page).validate() }.isFailure)
    }
}
