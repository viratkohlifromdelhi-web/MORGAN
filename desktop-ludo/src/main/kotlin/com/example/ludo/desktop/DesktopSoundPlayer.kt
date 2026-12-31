package com.example.ludo.desktop

import kotlin.math.PI
import kotlin.math.sin
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine

/**
 * Lightweight synthesized JVM audio cues for Ludo Desktop.
 * Silently no-ops on headless / audio-less environments.
 */
object DesktopSoundPlayer {
    @Volatile
    var enabled: Boolean = true

    private const val SAMPLE_RATE = 22_050

    fun playDiceRoll() {
        if (!enabled) return
        playAsync {
            tone(320.0, 50, 0.14)
            tone(460.0, 55, 0.14)
            tone(610.0, 70, 0.12)
        }
    }

    fun playTokenStep() {
        if (!enabled) return
        playAsync {
            tone(520.0, 45, 0.12)
        }
    }

    fun playCapture() {
        if (!enabled) return
        playAsync {
            tone(280.0, 90, 0.20)
            tone(190.0, 140, 0.22)
        }
    }

    fun playHome() {
        if (!enabled) return
        playAsync {
            tone(523.25, 70, 0.18)
            tone(659.25, 70, 0.18)
            tone(783.99, 130, 0.20)
        }
    }

    fun playWin() {
        if (!enabled) return
        playAsync {
            tone(523.25, 90, 0.20)
            tone(659.25, 90, 0.20)
            tone(783.99, 90, 0.20)
            tone(1046.5, 220, 0.24)
        }
    }

    fun playClick() {
        if (!enabled) return
        playAsync {
            tone(740.0, 28, 0.08)
        }
    }

    private fun playAsync(block: () -> Unit) {
        Thread({ runCatching(block) }, "morgan-ludo-sfx").apply {
            isDaemon = true
            start()
        }
    }

    private fun tone(freqHz: Double, durationMs: Int, volume: Double) {
        val format = AudioFormat(SAMPLE_RATE.toFloat(), 16, 1, true, false)
        val info = DataLine.Info(SourceDataLine::class.java, format)
        if (!AudioSystem.isLineSupported(info)) return
        val line = AudioSystem.getLine(info) as? SourceDataLine ?: return
        line.open(format)
        line.start()
        try {
            val totalSamples = (SAMPLE_RATE * durationMs) / 1000
            val buffer = ByteArray(totalSamples * 2)
            for (i in 0 until totalSamples) {
                val env = (1.0 - i.toDouble() / totalSamples).coerceIn(0.0, 1.0)
                val sample = (sin(2.0 * PI * freqHz * i / SAMPLE_RATE) * 32767.0 * volume * env)
                    .toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                buffer[i * 2] = (sample and 0xFF).toByte()
                buffer[i * 2 + 1] = ((sample ushr 8) and 0xFF).toByte()
            }
            line.write(buffer, 0, buffer.size)
            line.drain()
        } finally {
            line.stop()
            line.close()
        }
    }
}
