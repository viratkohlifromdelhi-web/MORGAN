package com.example.video

import java.util.Locale

enum class VideoNotePhase {
    IDLE,
    RECORDING,
    LOCKED,
    PAUSED,
    SENT,
    CANCELLED,
    DISCARDED
}

enum class VideoNoteFacing(val wireValue: String) {
    FRONT("front"),
    BACK("back");

    fun flipped(): VideoNoteFacing = if (this == FRONT) BACK else FRONT
}

data class VideoNoteSessionState(
    val phase: VideoNotePhase = VideoNotePhase.IDLE,
    val elapsedMs: Long = 0L,
    val dragXdp: Float = 0f,
    val dragYdp: Float = 0f,
    val facing: VideoNoteFacing = VideoNoteFacing.FRONT,
    val torchEnabled: Boolean = false,
    val clientTempId: String = "",
    val hasTorchAvailable: Boolean = false
) {
    val isActive: Boolean
        get() = phase == VideoNotePhase.RECORDING || phase == VideoNotePhase.LOCKED || phase == VideoNotePhase.PAUSED

    val isLockedOrPaused: Boolean
        get() = phase == VideoNotePhase.LOCKED || phase == VideoNotePhase.PAUSED

    val isCancelArmed: Boolean
        get() = phase == VideoNotePhase.RECORDING && dragXdp <= -VideoNoteConstants.CANCEL_THRESHOLD_DP

    val isLockArmed: Boolean
        get() = phase == VideoNotePhase.RECORDING && dragYdp <= -VideoNoteConstants.LOCK_THRESHOLD_DP

    val progressFraction: Float
        get() = (elapsedMs.toFloat() / VideoNoteConstants.MAX_DURATION_MS.toFloat()).coerceIn(0f, 1f)
}

object VideoNoteConstants {
    const val MIN_DURATION_MS = 700L
    const val MAX_DURATION_MS = 60_000L
    const val CANCEL_THRESHOLD_DP = 88f
    const val LOCK_THRESHOLD_DP = 76f
    const val MIN_FREE_STORAGE_BYTES = 100L * 1024L * 1024L
    const val POSTER_SIZE_PX = 320
    const val POSTER_QUALITY = 78

    fun formatTimer(elapsedMs: Long): String {
        val totalSec = (elapsedMs.coerceAtLeast(0L) / 1000L).toInt()
        val min = totalSec / 60
        val sec = totalSec % 60
        return String.format(Locale.US, "%02d:%02d", min, sec)
    }
}

/**
 * Pure Kotlin state machine for Telegram/WhatsApp-style Video Note recording gestures.
 * Kept free of Android framework dependencies so every transition can be unit-tested directly.
 */
object VideoNoteStateMachine {

    fun startRecording(
        clientTempId: String,
        facing: VideoNoteFacing = VideoNoteFacing.FRONT
    ): VideoNoteSessionState = VideoNoteSessionState(
        phase = VideoNotePhase.RECORDING,
        elapsedMs = 0L,
        dragXdp = 0f,
        dragYdp = 0f,
        facing = facing,
        torchEnabled = false,
        clientTempId = clientTempId
    )

    fun onDrag(
        state: VideoNoteSessionState,
        deltaXdp: Float,
        deltaYdp: Float
    ): VideoNoteSessionState {
        if (state.phase != VideoNotePhase.RECORDING) return state
        val nextX = (state.dragXdp + deltaXdp).coerceAtMost(0f)
        val nextY = (state.dragYdp + deltaYdp).coerceAtMost(0f)
        if (nextY <= -VideoNoteConstants.LOCK_THRESHOLD_DP) {
            return state.copy(
                phase = VideoNotePhase.LOCKED,
                dragXdp = 0f,
                dragYdp = 0f
            )
        }
        return state.copy(dragXdp = nextX, dragYdp = nextY)
    }

    fun onTick(
        state: VideoNoteSessionState,
        elapsedMs: Long
    ): VideoNoteSessionState {
        if (state.phase != VideoNotePhase.RECORDING && state.phase != VideoNotePhase.LOCKED) {
            return state
        }
        val clamped = elapsedMs.coerceIn(0L, VideoNoteConstants.MAX_DURATION_MS)
        return if (clamped >= VideoNoteConstants.MAX_DURATION_MS) {
            state.copy(phase = VideoNotePhase.SENT, elapsedMs = VideoNoteConstants.MAX_DURATION_MS)
        } else {
            state.copy(elapsedMs = clamped)
        }
    }

    fun onRelease(state: VideoNoteSessionState): VideoNoteSessionState {
        if (state.phase != VideoNotePhase.RECORDING) return state
        return when {
            state.dragXdp <= -VideoNoteConstants.CANCEL_THRESHOLD_DP ->
                state.copy(phase = VideoNotePhase.CANCELLED, dragXdp = 0f, dragYdp = 0f)
            state.dragYdp <= -VideoNoteConstants.LOCK_THRESHOLD_DP ->
                state.copy(phase = VideoNotePhase.LOCKED, dragXdp = 0f, dragYdp = 0f)
            state.elapsedMs < VideoNoteConstants.MIN_DURATION_MS ->
                state.copy(phase = VideoNotePhase.DISCARDED, dragXdp = 0f, dragYdp = 0f)
            else ->
                state.copy(phase = VideoNotePhase.SENT, dragXdp = 0f, dragYdp = 0f)
        }
    }

    fun onPause(state: VideoNoteSessionState): VideoNoteSessionState =
        if (state.phase == VideoNotePhase.LOCKED || state.phase == VideoNotePhase.RECORDING) {
            state.copy(phase = VideoNotePhase.PAUSED, dragXdp = 0f, dragYdp = 0f)
        } else {
            state
        }

    fun onResume(state: VideoNoteSessionState): VideoNoteSessionState =
        if (state.phase == VideoNotePhase.PAUSED) {
            state.copy(phase = VideoNotePhase.LOCKED)
        } else {
            state
        }

    fun onFlipCamera(state: VideoNoteSessionState): VideoNoteSessionState {
        if (!state.isActive) return state
        val nextFacing = state.facing.flipped()
        return state.copy(
            facing = nextFacing,
            torchEnabled = if (nextFacing == VideoNoteFacing.FRONT) false else state.torchEnabled
        )
    }

    fun onToggleTorch(state: VideoNoteSessionState): VideoNoteSessionState {
        if (!state.isActive || state.facing != VideoNoteFacing.BACK || !state.hasTorchAvailable) {
            return state.copy(torchEnabled = false)
        }
        return state.copy(torchEnabled = !state.torchEnabled)
    }

    fun onCancel(state: VideoNoteSessionState): VideoNoteSessionState =
        if (state.isActive) state.copy(phase = VideoNotePhase.CANCELLED, dragXdp = 0f, dragYdp = 0f, torchEnabled = false)
        else state

    fun onSend(state: VideoNoteSessionState): VideoNoteSessionState {
        if (!state.isActive) return state
        return if (state.elapsedMs < VideoNoteConstants.MIN_DURATION_MS) {
            state.copy(phase = VideoNotePhase.DISCARDED, dragXdp = 0f, dragYdp = 0f, torchEnabled = false)
        } else {
            state.copy(phase = VideoNotePhase.SENT, dragXdp = 0f, dragYdp = 0f, torchEnabled = false)
        }
    }
}
