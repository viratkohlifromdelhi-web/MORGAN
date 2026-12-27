package com.example.data

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class CaptureOwner {
    NONE,
    AGORA_CALL,
    VIDEO_NOTE
}

/**
 * Abstraction over Agora capture hardware so [CameraHardwareArbiter] can cleanly suspend/restore
 * Agora camera and microphone capture (and stay fully unit-testable without real hardware).
 */
interface AgoraCaptureBridge {
    fun isCallActiveAndUnpaused(): Boolean
    fun isLocalVideoEnabled(): Boolean
    fun isMicLive(): Boolean
    suspend fun suspendLocalVideoForNote()
    suspend fun suspendLocalMicForNote()
    suspend fun restoreLocalMicAfterNote()
    suspend fun restoreLocalVideoAfterNote()
    fun notifyPeerRecordingNote(recording: Boolean) {}
}

/**
 * Process-wide Mutex-guarded single camera/microphone hardware owner arbiter.
 * Guarantees CameraX Video Notes and Agora Live Video Calls never fight over Camera2 or AudioRecord
 * simultaneously (preventing `CameraInUse` crashes and frozen previews on Redmi 10 / MIUI / HyperOS).
 */
object CameraHardwareArbiter {
    const val HAL_RELEASE_DELAY_MS = 120L

    private val mutex = Mutex()
    private val _activeOwner = MutableStateFlow(CaptureOwner.NONE)
    val activeOwner: StateFlow<CaptureOwner> = _activeOwner.asStateFlow()

    @Volatile
    var restoreAgoraVideoAfterNote: Boolean = false
        private set

    @Volatile
    var restoreAgoraMicAfterNote: Boolean = false
        private set

    @Volatile
    private var defaultAgoraBridge: AgoraCaptureBridge? = null

    fun registerAgoraBridge(bridge: AgoraCaptureBridge) {
        defaultAgoraBridge = bridge
    }

    /**
     * Marks Agora as the active hardware owner when turning ON local video or unmuted mic.
     * Refuses acquisition if a Video Note is currently recording.
     */
    suspend fun tryAcquireForAgora(): Boolean = mutex.withLock {
        if (_activeOwner.value == CaptureOwner.VIDEO_NOTE) {
            return@withLock false
        }
        _activeOwner.value = CaptureOwner.AGORA_CALL
        true
    }

    suspend fun releaseAgoraIfOwned(bridge: AgoraCaptureBridge? = defaultAgoraBridge) = mutex.withLock {
        if (_activeOwner.value == CaptureOwner.AGORA_CALL) {
            val stillHolding = bridge != null && (bridge.isLocalVideoEnabled() || bridge.isMicLive())
            if (!stillHolding) {
                _activeOwner.value = CaptureOwner.NONE
            }
        }
    }

    /**
     * Acquires exclusive camera & microphone ownership for a CameraX Video Note.
     * Cleanly suspends Agora local video and/or mic if live, remembering what to restore later.
     */
    suspend fun acquireForVideoNote(
        agoraManager: AgoraCaptureBridge? = defaultAgoraBridge,
        halReleaseDelayMs: Long = HAL_RELEASE_DELAY_MS
    ): CaptureOwner = mutex.withLock {
        restoreAgoraVideoAfterNote = false
        restoreAgoraMicAfterNote = false

        var suspendedAny = false
        if (agoraManager != null && agoraManager.isCallActiveAndUnpaused()) {
            val hadVideo = agoraManager.isLocalVideoEnabled()
            val hadMic = agoraManager.isMicLive()
            if (hadVideo) {
                restoreAgoraVideoAfterNote = true
                agoraManager.suspendLocalVideoForNote()
                suspendedAny = true
            }
            if (hadMic) {
                restoreAgoraMicAfterNote = true
                agoraManager.suspendLocalMicForNote()
                suspendedAny = true
            }
            if (suspendedAny) {
                agoraManager.notifyPeerRecordingNote(true)
            }
        }

        if (suspendedAny && halReleaseDelayMs > 0L) {
            delay(halReleaseDelayMs)
        }
        _activeOwner.value = CaptureOwner.VIDEO_NOTE
        _activeOwner.value
    }

    /**
     * Releases Video Note ownership AFTER CameraX `unbindAll()` completes, waits ~120ms for HAL
     * teardown, and restores Agora mic/camera ONLY if the call is still active and unpaused.
     */
    suspend fun releaseVideoNote(
        agoraManager: AgoraCaptureBridge? = defaultAgoraBridge,
        halReleaseDelayMs: Long = HAL_RELEASE_DELAY_MS
    ) = mutex.withLock {
        val shouldRestoreVideo = restoreAgoraVideoAfterNote
        val shouldRestoreMic = restoreAgoraMicAfterNote
        restoreAgoraVideoAfterNote = false
        restoreAgoraMicAfterNote = false

        if (_activeOwner.value == CaptureOwner.VIDEO_NOTE) {
            _activeOwner.value = CaptureOwner.NONE
        }

        if ((shouldRestoreVideo || shouldRestoreMic) && halReleaseDelayMs > 0L) {
            delay(halReleaseDelayMs)
        }

        if (agoraManager != null && agoraManager.isCallActiveAndUnpaused()) {
            if (shouldRestoreMic) {
                agoraManager.restoreLocalMicAfterNote()
            }
            if (shouldRestoreVideo) {
                agoraManager.restoreLocalVideoAfterNote()
            }
            if (shouldRestoreMic || shouldRestoreVideo) {
                agoraManager.notifyPeerRecordingNote(false)
            }
            if (shouldRestoreMic || shouldRestoreVideo) {
                _activeOwner.value = CaptureOwner.AGORA_CALL
            }
        }
    }

    /**
     * Test-only state reset helper.
     */
    fun resetForTest() {
        restoreAgoraVideoAfterNote = false
        restoreAgoraMicAfterNote = false
        _activeOwner.value = CaptureOwner.NONE
    }
}

/**
 * Debug-only hardware indicator verification logger (`MorganMicAudit`).
 * Logs active AudioRecord configurations, local video flag, and active arbiter owner
 * 1.5s after Pause, Camera Off, Video Note Cancel/Send, or End Call.
 */
object MorganMicAudit {
    private const val TAG = "MorganMicAudit"
    private const val AUDIT_DELAY_MS = 1_500L
    private val auditScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun scheduleCheck(
        context: Context?,
        reason: String,
        isLocalVideoEnabled: () -> Boolean = { VoiceCallManager.isLocalVideoEnabled() }
    ) {
        if (!BuildConfig.DEBUG) return
        val appCtx = context?.applicationContext
        auditScope.launch {
            delay(AUDIT_DELAY_MS)
            val activeRecordings = if (appCtx != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                runCatching {
                    val am = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                    am?.activeRecordingConfigurations?.size ?: -1
                }.getOrDefault(-1)
            } else {
                -1
            }
            Log.d(
                TAG,
                "[$reason] +1.5s audit -> activeRecordingConfigurations=$activeRecordings, " +
                    "isLocalVideoEnabled=${runCatching { isLocalVideoEnabled() }.getOrDefault(false)}, " +
                    "cameraOwner=${CameraHardwareArbiter.activeOwner.value}"
            )
        }
    }
}
