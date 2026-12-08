package com.example.ludo

import android.media.AudioManager
import android.media.ToneGenerator
import android.util.Log

/**
 * Lightweight zero-asset synthesized sound cues using Android ToneGenerator.
 */
class LudoSoundEffects {
    private var generator: ToneGenerator? = null
    @Volatile
    var isMuted: Boolean = false

    private fun ensureGenerator(): ToneGenerator? {
        if (isMuted) return null
        if (generator == null) {
            generator = runCatching {
                ToneGenerator(AudioManager.STREAM_MUSIC, 55)
            }.onFailure {
                Log.w(TAG, "ToneGenerator unavailable on this device", it)
            }.getOrNull()
        }
        return generator
    }

    fun playDiceRoll() {
        runCatching { ensureGenerator()?.startTone(ToneGenerator.TONE_PROP_BEEP, 70) }
    }

    fun playTokenHop() {
        runCatching { ensureGenerator()?.startTone(ToneGenerator.TONE_PROP_ACK, 38) }
    }

    fun playCapture() {
        runCatching { ensureGenerator()?.startTone(ToneGenerator.TONE_PROP_BEEP2, 160) }
    }

    fun playHomeArrival() {
        runCatching { ensureGenerator()?.startTone(ToneGenerator.TONE_PROP_PROMPT, 180) }
    }

    fun playWinFanfare() {
        runCatching { ensureGenerator()?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 320) }
    }

    fun release() {
        runCatching { generator?.release() }
        generator = null
    }

    companion object {
        private const val TAG = "LudoSoundEffects"
    }
}
