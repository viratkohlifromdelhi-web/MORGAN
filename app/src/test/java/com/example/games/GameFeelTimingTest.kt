package com.example.games

import com.example.ludo.LUDO_DICE_MIN_OPTIMISTIC_SPIN_MS
import com.example.ludo.LUDO_DICE_TUMBLE_DELAYS_MS
import com.example.ludo.buildDeceleratingTumbleSequence
import com.example.ludo.nextDistinctDecoyFace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameFeelTimingTest {

    @Test
    fun nextDistinctDecoyFace_neverRepeatsConsecutiveFacesAcrossSeeds() {
        for (seed in -10L..250L) {
            for (prev in 1..6) {
                for (step in 0..8) {
                    val next = nextDistinctDecoyFace(previousFace = prev, step = step, seed = seed)
                    assertTrue("Decoy face $next out of bounds 1..6", next in 1..6)
                    assertNotEquals("Decoy repeated previous face $prev", prev, next)
                }
            }
        }
    }

    @Test
    fun buildDeceleratingTumbleSequence_neverSpoilsLandingFaceAndNeverRepeats() {
        for (target in 1..6) {
            for (seed in 0L..120L) {
                val seq = buildDeceleratingTumbleSequence(targetFace = target, seed = seed)
                assertEquals(LUDO_DICE_TUMBLE_DELAYS_MS.size, seq.size)
                for (i in seq.indices) {
                    assertTrue("Face out of range at $i: ${seq[i]}", seq[i] in 1..6)
                    if (i > 0) {
                        assertNotEquals("Consecutive duplicate face at $i", seq[i - 1], seq[i])
                    }
                }
                assertNotEquals(
                    "Final decoy face before settle must differ from target=$target so landing visibly flips",
                    target,
                    seq.last()
                )
            }
        }
    }

    @Test
    fun diceTumbleSchedule_meetsMinimumSpinWindowAndDecelerates() {
        assertTrue(LUDO_DICE_MIN_OPTIMISTIC_SPIN_MS >= 340L)
        assertTrue(LUDO_DICE_TUMBLE_DELAYS_MS.sum() >= LUDO_DICE_MIN_OPTIMISTIC_SPIN_MS)
        assertTrue(LUDO_DICE_TUMBLE_DELAYS_MS.first() >= LUDO_DICE_TUMBLE_DELAYS_MS.last())
    }

    @Test
    fun hopPlaybackRate_increasesMonotonicallyAndClampsSafely() {
        assertEquals(1.0f, GameSoundEngine.hopPlaybackRate(0), 0.0001f)
        assertEquals(1.0f, GameSoundEngine.hopPlaybackRate(-3), 0.0001f)
        var prev = GameSoundEngine.hopPlaybackRate(0)
        for (step in 1..12) {
            val rate = GameSoundEngine.hopPlaybackRate(step)
            assertTrue("Expected rate $rate > $prev at step $step", rate > prev)
            prev = rate
        }
        assertEquals(1.48f, GameSoundEngine.hopPlaybackRate(50), 0.0001f)
    }
}
