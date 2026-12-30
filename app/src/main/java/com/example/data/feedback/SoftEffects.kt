package com.example.data.feedback

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Deterministic 48 kHz mono PCM16 generators for Morgan's nonmusical contact and air effects.
 * Pure Kotlin with zero Android Context or Compose dependencies.
 */
enum class SoftEffectId(
    val resName: String,
    val fileName: String,
    val seed: Int,
    val totalMs: Int,
    val attackMs: Int,
    val decayMs: Int,
    val fadeMs: Int,
    val centerHz: Double,
    val bandwidthHz: Double,
    val lowPassHz: Double,
    val peak: Float,
    val baseGain: Float,
    val hasPaperRamp: Boolean = false,
    /** Weight and pitch of a short, damped body resonance under the filtered contact noise. */
    val bodyHz: Double = 0.0,
    val bodyMix: Double = 0.0
) {
    FELT(
        resName = "sfx_ui_tap",
        fileName = "sfx_ui_tap.wav",
        seed = 4101,
        totalMs = 24,
        attackMs = 2,
        decayMs = 5,
        fadeMs = 5,
        centerHz = 1480.0,
        bandwidthHz = 950.0,
        lowPassHz = 2650.0,
        peak = 0.26f,
        baseGain = 0.16f,
        bodyHz = 830.0,
        bodyMix = 0.80
    ),
    LATCH(
        resName = "sfx_ui_latch",
        fileName = "sfx_ui_latch.wav",
        seed = 4102,
        totalMs = 52,
        attackMs = 3,
        decayMs = 13,
        fadeMs = 9,
        centerHz = 810.0,
        bandwidthHz = 690.0,
        lowPassHz = 2500.0,
        peak = 0.32f,
        baseGain = 0.205f,
        bodyHz = 390.0,
        bodyMix = 0.18
    ),
    CLOSE(
        resName = "sfx_ui_close",
        fileName = "sfx_ui_close.wav",
        seed = 4103,
        totalMs = 48,
        attackMs = 4,
        decayMs = 11,
        fadeMs = 9,
        centerHz = 495.0,
        bandwidthHz = 440.0,
        lowPassHz = 1950.0,
        peak = 0.30f,
        baseGain = 0.19f
    ),
    PAPER(
        resName = "sfx_msg_sent",
        fileName = "sfx_msg_sent.wav",
        seed = 4104,
        totalMs = 118,
        attackMs = 5,
        decayMs = 28,
        fadeMs = 20,
        centerHz = 1350.0,
        bandwidthHz = 900.0,
        lowPassHz = 3200.0,
        peak = 0.34f,
        baseGain = 0.235f,
        hasPaperRamp = true,
        bodyHz = 587.33,
        bodyMix = 0.92
    ),
    BRUSH(
        resName = "sfx_msg_received",
        fileName = "sfx_msg_received.wav",
        seed = 4105,
        totalMs = 72,
        attackMs = 8,
        decayMs = 18,
        fadeMs = 14,
        centerHz = 780.0,
        bandwidthHz = 740.0,
        lowPassHz = 2500.0,
        peak = 0.30f,
        baseGain = 0.18f
    ),
    BUBBLE(
        resName = "sfx_emoji_pop",
        fileName = "sfx_emoji_pop.wav",
        seed = 4106,
        totalMs = 63,
        attackMs = 4,
        decayMs = 14,
        fadeMs = 12,
        centerHz = 720.0,
        bandwidthHz = 410.0,
        lowPassHz = 2500.0,
        peak = 0.36f,
        baseGain = 0.25f
    ),
    GRIP(
        resName = "sfx_ui_grip",
        fileName = "sfx_ui_grip.wav",
        seed = 4107,
        totalMs = 50,
        attackMs = 4,
        decayMs = 12,
        fadeMs = 10,
        centerHz = 560.0,
        bandwidthHz = 510.0,
        lowPassHz = 1950.0,
        peak = 0.33f,
        baseGain = 0.21f
    ),
    WOOD(
        resName = "sfx_board_wood",
        fileName = "sfx_board_wood.wav",
        seed = 4108,
        totalMs = 58,
        attackMs = 3,
        decayMs = 14,
        fadeMs = 10,
        centerHz = 620.0,
        bandwidthHz = 520.0,
        lowPassHz = 1950.0,
        peak = 0.36f,
        baseGain = 0.25f
    ),
    HEAVY(
        resName = "sfx_board_heavy",
        fileName = "sfx_board_heavy.wav",
        seed = 4109,
        totalMs = 84,
        attackMs = 4,
        decayMs = 22,
        fadeMs = 15,
        centerHz = 450.0,
        bandwidthHz = 390.0,
        lowPassHz = 1950.0,
        peak = 0.40f,
        baseGain = 0.28f
    ),
    GRAIN(
        resName = "sfx_board_grain",
        fileName = "sfx_board_grain.wav",
        seed = 4110,
        totalMs = 27,
        attackMs = 3,
        decayMs = 6,
        fadeMs = 6,
        centerHz = 900.0,
        bandwidthHz = 780.0,
        lowPassHz = 2500.0,
        peak = 0.24f,
        baseGain = 0.16f
    ),
    STOP(
        resName = "sfx_action_stop",
        fileName = "sfx_action_stop.wav",
        seed = 4111,
        totalMs = 86,
        attackMs = 5,
        decayMs = 20,
        fadeMs = 16,
        centerHz = 520.0,
        bandwidthHz = 450.0,
        lowPassHz = 1950.0,
        peak = 0.36f,
        baseGain = 0.23f
    ),
    PUFF(
        resName = "sfx_event_puff",
        fileName = "sfx_event_puff.wav",
        seed = 4112,
        totalMs = 115,
        attackMs = 9,
        decayMs = 30,
        fadeMs = 22,
        centerHz = 970.0,
        bandwidthHz = 880.0,
        lowPassHz = 2500.0,
        peak = 0.38f,
        baseGain = 0.25f
    );

    val sampleCount: Int
        get() = (totalMs * 48.0).roundToInt()
}

object SoftEffects {
    const val SAMPLE_RATE = 48_000
    const val WAV_HEADER_BYTES = 44

    private fun smoothStep(u: Double): Double {
        val v = u.coerceIn(0.0, 1.0)
        return v * v * (3.0 - 2.0 * v)
    }

    fun generate(effect: SoftEffectId): FloatArray = when (effect) {
        SoftEffectId.FELT -> generateCeramicTick(effect)
        SoftEffectId.PAPER -> generateSendLift(effect)
        else -> generateFilteredContact(effect)
    }

    /**
     * Subtle ultra-crisp ceramic/wood micro-tick (~24ms): warm damped resonant body +
     * gentle ceramic overtone + tiny filtered contact transient, tuned for small phone speakers.
     */
    private fun generateCeramicTick(effect: SoftEffectId): FloatArray {
        val n = effect.sampleCount
        require(n >= 2) { "Sample count must be >= 2" }

        val rng = Random(effect.seed)
        val raw = DoubleArray(n)

        val w = 2.0 * PI * effect.centerHz / SAMPLE_RATE.toDouble()
        val q = effect.centerHz / effect.bandwidthHz
        val alpha = sin(w) / (2.0 * q)
        val a0 = 1.0 + alpha
        val b0 = alpha / a0
        val b2 = -alpha / a0
        val a1 = (-2.0 * cos(w)) / a0
        val a2 = (1.0 - alpha) / a0

        var x1 = 0.0
        var x2 = 0.0
        var y1 = 0.0
        var y2 = 0.0

        val lpK = 1.0 - exp(-2.0 * PI * effect.lowPassHz / SAMPLE_RATE.toDouble())
        var lpState = 0.0
        var phi1 = 0.0
        var phi2 = 0.0
        var phi3 = 0.0
        var maxAbs = 0.0

        for (i in 0 until n) {
            val t = i / 48.0
            val remaining = (n - 1 - i) / 48.0

            val x = 2.0 * rng.nextDouble() - 1.0
            val bp = b0 * x + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = x
            y2 = y1
            y1 = bp

            val f1 = effect.bodyHz + 310.0 * exp(-t / 3.4)
            val f2 = f1 * 2.12
            val f3 = (effect.bodyHz * 0.5) + 90.0 * exp(-t / 4.2)
            phi1 += 2.0 * PI * f1 / SAMPLE_RATE.toDouble()
            phi2 += 2.0 * PI * f2 / SAMPLE_RATE.toDouble()
            phi3 += 2.0 * PI * f3 / SAMPLE_RATE.toDouble()

            val body = sin(phi1) * exp(-max(0.0, t - 1.0) / 5.4) +
                0.30 * sin(phi2) * exp(-max(0.0, t - 0.6) / 3.0) +
                0.22 * sin(phi3) * exp(-max(0.0, t - 1.0) / 4.2)
            val transient = bp * exp(-t / 1.8) * 0.24
            val env = smoothStep(t / 1.4) * smoothStep(remaining / 5.2)

            lpState += lpK * (((body + transient) * env) - lpState)
            val shaped = if (i == 0 || i == n - 1) 0.0 else lpState
            check(shaped.isFinite()) { "Non-finite sample generated for ${effect.name} at $i" }
            raw[i] = shaped
            val a = abs(shaped)
            if (a > maxAbs) maxAbs = a
        }

        return normalizeZeroAnchored(effect, raw, maxAbs)
    }

    /**
     * Sleek airy ascending bubble-pop / soft silk marimba two-note lift (~118ms, D5 -> A5).
     */
    private fun generateSendLift(effect: SoftEffectId): FloatArray {
        val n = effect.sampleCount
        require(n >= 2) { "Sample count must be >= 2" }

        val rng = Random(effect.seed)
        val raw = DoubleArray(n)

        val w = 2.0 * PI * effect.centerHz / SAMPLE_RATE.toDouble()
        val q = effect.centerHz / effect.bandwidthHz
        val alpha = sin(w) / (2.0 * q)
        val a0 = 1.0 + alpha
        val b0 = alpha / a0
        val b2 = -alpha / a0
        val a1 = (-2.0 * cos(w)) / a0
        val a2 = (1.0 - alpha) / a0

        var x1 = 0.0
        var x2 = 0.0
        var y1 = 0.0
        var y2 = 0.0

        val lpK = 1.0 - exp(-2.0 * PI * effect.lowPassHz / SAMPLE_RATE.toDouble())
        var lpState = 0.0
        var phi1 = 0.0
        var phi1h = 0.0
        var phi2 = 0.0
        var phi2h = 0.0
        var maxAbs = 0.0

        for (i in 0 until n) {
            val t = i / 48.0
            val remaining = (n - 1 - i) / 48.0

            val x = 2.0 * rng.nextDouble() - 1.0
            val bp = b0 * x + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = x
            y2 = y1
            y1 = bp

            val f1 = 466.16 + (effect.bodyHz - 466.16) * (1.0 - exp(-t / 11.0))
            phi1 += 2.0 * PI * f1 / SAMPLE_RATE.toDouble()
            phi1h += 2.0 * PI * (f1 * 2.0) / SAMPLE_RATE.toDouble()
            val env1 = smoothStep(t / 4.2) * exp(-max(0.0, t - 4.2) / 24.0)
            val note1 = (sin(phi1) + 0.18 * sin(phi1h) * exp(-t / 12.0)) * env1 * 0.78

            val t2 = t - 38.0
            val note2: Double
            val air: Double
            if (t2 > 0.0) {
                val f2 = 739.99 + (880.0 - 739.99) * (1.0 - exp(-t2 / 10.0))
                phi2 += 2.0 * PI * f2 / SAMPLE_RATE.toDouble()
                phi2h += 2.0 * PI * (f2 * 2.0) / SAMPLE_RATE.toDouble()
                val env2 = smoothStep(t2 / 5.0) * exp(-max(0.0, t2 - 5.0) / 28.0)
                note2 = (sin(phi2) + 0.14 * sin(phi2h) * exp(-t2 / 13.0)) * env2 * 0.96
                air = bp * smoothStep(t2 / 4.0) * exp(-t2 / 9.0) * 0.08
            } else {
                note2 = 0.0
                air = bp * smoothStep(t / 5.0) * exp(-t / 10.0) * 0.05
            }

            val tail = smoothStep(remaining / effect.fadeMs.toDouble())
            val sample = tanh((note1 + note2 + air) * 1.08) * tail
            lpState += lpK * (sample - lpState)
            val shaped = if (i == 0 || i == n - 1) 0.0 else lpState
            check(shaped.isFinite()) { "Non-finite sample generated for ${effect.name} at $i" }
            raw[i] = shaped
            val a = abs(shaped)
            if (a > maxAbs) maxAbs = a
        }

        return normalizeZeroAnchored(effect, raw, maxAbs)
    }

    private fun generateFilteredContact(effect: SoftEffectId): FloatArray {
        val n = effect.sampleCount
        require(n >= 2) { "Sample count must be >= 2" }

        val rng = Random(effect.seed)
        val raw = DoubleArray(n)

        // Constant-peak bandpass biquad coefficients in Double
        val w = 2.0 * PI * effect.centerHz / SAMPLE_RATE.toDouble()
        val q = effect.centerHz / effect.bandwidthHz
        val alpha = sin(w) / (2.0 * q)
        val a0 = 1.0 + alpha
        val b0 = alpha / a0
        val b1 = 0.0
        val b2 = -alpha / a0
        val a1 = (-2.0 * cos(w)) / a0
        val a2 = (1.0 - alpha) / a0

        var x1 = 0.0
        var x2 = 0.0
        var y1 = 0.0
        var y2 = 0.0

        // Two cascaded one-pole low-pass stages
        val lpK = 1.0 - exp(-2.0 * PI * effect.lowPassHz / SAMPLE_RATE.toDouble())
        var lpState1 = 0.0
        var lpState2 = 0.0

        val attackMs = effect.attackMs.toDouble()
        val decayMs = effect.decayMs.toDouble()
        val fadeMs = effect.fadeMs.toDouble()

        var maxAbs = 0.0
        for (i in 0 until n) {
            val x = 2.0 * rng.nextDouble() - 1.0
            val bp = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = x
            y2 = y1
            y1 = bp

            lpState1 += lpK * (bp - lpState1)
            lpState2 += lpK * (lpState1 - lpState2)

            val t = i / 48.0
            val remaining = (n - 1 - i) / 48.0
            val env = smoothStep(t / attackMs) *
                exp(-max(0.0, t - attackMs) / decayMs) *
                smoothStep(remaining / fadeMs)
            val paperRamp = if (effect.hasPaperRamp) {
                0.72 + 0.28 * (t / 18.0).coerceIn(0.0, 1.0)
            } else {
                1.0
            }

            val body = if (effect.bodyMix > 0.0) {
                sin(2.0 * PI * effect.bodyHz * (t / 1000.0)) *
                    exp(-max(0.0, t - attackMs) / (decayMs * 0.72))
            } else {
                0.0
            }
            val contact = lpState2 * (1.0 - effect.bodyMix) + body * effect.bodyMix
            val shaped = if (i == 0 || i == n - 1) 0.0 else contact * env * paperRamp
            check(shaped.isFinite()) { "Non-finite sample generated for ${effect.name} at $i" }
            raw[i] = shaped
            val a = abs(shaped)
            if (a > maxAbs) maxAbs = a
        }

        return normalizeZeroAnchored(effect, raw, maxAbs)
    }

    private fun normalizeZeroAnchored(effect: SoftEffectId, raw: DoubleArray, maxAbs: Double): FloatArray {
        val n = raw.size
        check(maxAbs > 1e-9) { "Unexpected silence generated for ${effect.name}" }
        val scale = effect.peak.toDouble() / maxAbs
        val out = FloatArray(n)
        var verifiedMax = 0f
        for (i in 0 until n) {
            val v = (raw[i] * scale).toFloat()
            check(v.isFinite()) { "Non-finite scaled sample for ${effect.name} at $i" }
            check(abs(v) <= 1.0f) { "Clipped sample $v for ${effect.name} at $i" }
            out[i] = if (i == 0 || i == n - 1) 0f else v
            val a = abs(out[i])
            if (a > verifiedMax) verifiedMax = a
        }
        check(verifiedMax > 0.01f) { "Scaled sample unexpectedly silent for ${effect.name}" }
        return out
    }

    fun isValidWavFile(file: File, expectedSamples: Int): Boolean {
        val expectedDataLen = expectedSamples * 2
        val expectedFileLen = WAV_HEADER_BYTES + expectedDataLen
        if (!file.exists() || !file.isFile || file.length() != expectedFileLen.toLong()) return false
        return runCatching {
            val header = ByteArray(WAV_HEADER_BYTES)
            FileInputStream(file).use { input ->
                var read = 0
                while (read < WAV_HEADER_BYTES) {
                    val count = input.read(header, read, WAV_HEADER_BYTES - read)
                    if (count <= 0) return false
                    read += count
                }
            }
            fun ascii(offset: Int, expected: String): Boolean =
                expected.indices.all { idx -> header[offset + idx].toInt().toChar() == expected[idx] }

            fun leInt(offset: Int): Int =
                (header[offset].toInt() and 0xFF) or
                    ((header[offset + 1].toInt() and 0xFF) shl 8) or
                    ((header[offset + 2].toInt() and 0xFF) shl 16) or
                    ((header[offset + 3].toInt() and 0xFF) shl 24)

            fun leShort(offset: Int): Int =
                (header[offset].toInt() and 0xFF) or
                    ((header[offset + 1].toInt() and 0xFF) shl 8)

            ascii(0, "RIFF") &&
                leInt(4) == 36 + expectedDataLen &&
                ascii(8, "WAVE") &&
                ascii(12, "fmt ") &&
                leInt(16) == 16 &&
                leShort(20) == 1 && // PCM
                leShort(22) == 1 && // Mono
                leInt(24) == SAMPLE_RATE &&
                leInt(28) == SAMPLE_RATE * 2 &&
                leShort(32) == 2 &&
                leShort(34) == 16 &&
                ascii(36, "data") &&
                leInt(40) == expectedDataLen
        }.getOrDefault(false)
    }

    fun writeWavAtomic(targetFile: File, samples: FloatArray) {
        val parent = targetFile.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        val tmpFile = File(parent, "${targetFile.name}.${System.nanoTime()}.tmp")
        try {
            writeWavStream(tmpFile, samples)
            check(isValidWavFile(tmpFile, samples.size)) {
                "Written temp WAV failed validation: ${tmpFile.absolutePath}"
            }
            val moved = runCatching {
                Files.move(
                    tmpFile.toPath(),
                    targetFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                )
                true
            }.getOrElse {
                runCatching {
                    Files.move(
                        tmpFile.toPath(),
                        targetFile.toPath(),
                        StandardCopyOption.REPLACE_EXISTING
                    )
                    true
                }.getOrDefault(false)
            }
            if (!moved) {
                if (targetFile.exists()) targetFile.delete()
                if (!tmpFile.renameTo(targetFile)) {
                    throw IllegalStateException("Could not atomically replace ${targetFile.absolutePath}")
                }
            }
        } catch (t: Throwable) {
            runCatching { tmpFile.delete() }
            throw t
        }
    }

    private fun writeWavStream(file: File, samples: FloatArray) {
        val numSamples = samples.size
        val dataSize = numSamples * 2
        val byteRate = SAMPLE_RATE * 2
        val totalDataLen = 36 + dataSize

        BufferedOutputStream(FileOutputStream(file)).use { out ->
            fun writeString(s: String) {
                for (ch in s) out.write(ch.code)
            }
            fun writeIntLE(v: Int) {
                out.write(v and 0xFF)
                out.write((v shr 8) and 0xFF)
                out.write((v shr 16) and 0xFF)
                out.write((v shr 24) and 0xFF)
            }
            fun writeShortLE(v: Int) {
                out.write(v and 0xFF)
                out.write((v shr 8) and 0xFF)
            }

            writeString("RIFF")
            writeIntLE(totalDataLen)
            writeString("WAVE")
            writeString("fmt ")
            writeIntLE(16)
            writeShortLE(1)
            writeShortLE(1)
            writeIntLE(SAMPLE_RATE)
            writeIntLE(byteRate)
            writeShortLE(2)
            writeShortLE(16)
            writeString("data")
            writeIntLE(dataSize)

            for (i in 0 until numSamples) {
                val sample = samples[i]
                check(sample.isFinite()) { "Non-finite sample at $i" }
                val pcm = (sample * 32767f).roundToInt().coerceIn(-32768, 32767)
                writeShortLE(pcm)
            }
            out.flush()
        }
    }
}
