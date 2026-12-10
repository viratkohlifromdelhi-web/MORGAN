package com.example.ludo

import com.example.data.FeedbackManager

/**
 * Compatibility facade forwarding Ludo audio/haptic cues to the unified [FeedbackManager].
 */
class LudoSoundEffects {
    var isMuted: Boolean
        get() = !FeedbackManager.soundEnabled.value
        set(value) {
            FeedbackManager.setSoundEnabled(!value)
        }

    fun playDiceRoll() = FeedbackManager.playDiceRoll()
    fun playRollSix() = FeedbackManager.playRollSix()
    fun playTokenHop() = FeedbackManager.playTokenHop()
    fun playTokenUnlock() = FeedbackManager.playTokenUnlock()
    fun playCapture() = FeedbackManager.playCaptureCut()
    fun playSafeStar() = FeedbackManager.playSafeStar()
    fun playHomeArrival() = FeedbackManager.playHomeReached()
    fun playWinFanfare() = FeedbackManager.playVictory()
    fun playTurnAlert() = FeedbackManager.playTurnAlert()

    fun release() {
        // SoundPool is app-scoped in FeedbackManager.
    }
}
