package com.example.data.feedback

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

class SoftEffectsTest {

    @Test
    fun allRecipesAreDeterministicFiniteZeroAnchoredWithinPeakToleranceAndUnclipped() {
        for (effect in SoftEffectId.entries) {
            val first = SoftEffects.generate(effect)
            val second = SoftEffects.generate(effect)

            assertArrayEquals("Deterministic output mismatch for ${effect.name}", first, second, 0f)
            assertEquals("Exact sample count for ${effect.name}", (effect.totalMs * 48), first.size)
            assertEquals("Silent start for ${effect.name}", 0f, first.first(), 1e-6f)
            assertEquals("Silent end for ${effect.name}", 0f, first.last(), 1e-6f)

            var maxAbs = 0f
            var maxDelta = 0f
            for (i in first.indices) {
                val v = first[i]
                assertTrue("Non-finite sample in ${effect.name} at $i", v.isFinite())
                val a = abs(v)
                assertTrue("Clipping in ${effect.name} at $i: $a", a <= 1.0f)
                maxAbs = max(maxAbs, a)
                if (i > 0) {
                    maxDelta = max(maxDelta, abs(v - first[i - 1]))
                }
            }
            assertTrue(
                "Peak $maxAbs for ${effect.name} exceeded tolerance ±0.002 around ${effect.peak}",
                abs(maxAbs - effect.peak) <= 0.002f
            )
            assertTrue("Unexpected discontinuity in ${effect.name}: maxDelta=$maxDelta", maxDelta < 0.20f)
        }
    }

    @Test
    fun feltPeakAfterGainMeetsDesignTargetAndHasLowerHighBandEnergyThanLegacyTap() {
        val felt = SoftEffects.generate(SoftEffectId.FELT)
        val feltPeak = felt.maxOf { abs(it) }
        val scaledPeak = feltPeak * SoftEffectId.FELT.baseGain
        assertTrue("Scaled FELT peak $scaledPeak must be <= 0.067", scaledPeak <= 0.067f)

        // Section 4: Legacy tap nominal peak 0.65 * 0.42 = 0.273 vs FELT 0.066 (> 12 dB peak drop)
        val peakReductionDb = 20.0 * kotlin.math.log10(0.273 / scaledPeak.toDouble())
        assertTrue("Expected >= 12.0 dB peak attenuation, got $peakReductionDb dB", peakReductionDb >= 12.0)

        // Legacy 26ms harsh click approximation (broadband 3.2-5.5 kHz transient at 0.273 nominal peak)
        val legacyN = 26 * 48
        val legacy = FloatArray(legacyN) { i ->
            val tMs = i / 48.0
            val phase = 2.0 * PI * (3200.0 + 1800.0 * (1.0 - tMs / 26.0)) * (tMs / 1000.0)
            val env = kotlin.math.exp(-max(0.0, tMs - 1.0) / 7.5) * (tMs.coerceAtMost(1.0))
            (0.65f * 0.42f * sin(phase) * env).toFloat()
        }

        val feltHighBandEnergy = bandEnergy(felt, SoftEffectId.FELT.baseGain, 3000..8000)
        val feltLowBandEnergy = bandEnergy(felt, SoftEffectId.FELT.baseGain, 200..1500)
        val legacyHighBandEnergy = bandEnergy(legacy, 1.0f, 3000..8000)
        assertTrue(
            "FELT 3-8 kHz energy ($feltHighBandEnergy) must be well below FELT body 200-1500 Hz ($feltLowBandEnergy)",
            feltHighBandEnergy < feltLowBandEnergy * 0.15
        )
        assertTrue(
            "FELT 3-8 kHz energy ($feltHighBandEnergy) should be strictly lower than legacy click ($legacyHighBandEnergy)",
            feltHighBandEnergy < legacyHighBandEnergy * 0.25
        )
    }

    private fun bandEnergy(samples: FloatArray, gain: Float, freqRange: IntRange): Double {
        var total = 0.0
        val sampleRate = 48_000.0
        for (freq in freqRange step 250) {
            var re = 0.0
            var im = 0.0
            val w = 2.0 * PI * freq / sampleRate
            for (n in samples.indices) {
                val x = samples[n] * gain
                re += x * cos(w * n)
                im -= x * sin(w * n)
            }
            total += re * re + im * im
        }
        return total
    }

    @Test
    fun uiUsesOneContactAndNoDragAudio() {
        val silent = setOf(FeedbackEventKind.UI_SWIPE_THRESHOLD, FeedbackEventKind.UI_REFRESH_ARM,
            FeedbackEventKind.UI_SLIDER_DETENT)
        for (kind in FeedbackEventKind.entries.filter { it.category == FeedbackCategory.UI_TAP }) {
            assertTrue(kind.name, if (kind in silent) kind.sound == null
                else kind.sound == SoftEffectId.FELT && kind.cooldownGroup == CooldownGroup.UI_CONTACT)
        }
        val effect = SoftEffectId.FELT
        assertTrue(effect.peak * effect.baseGain <= 0.042f)
    }
}
