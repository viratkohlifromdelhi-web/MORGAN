package com.example.data

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import android.view.TextureView
import io.agora.rtc2.ChannelMediaOptions
import io.agora.rtc2.Constants
import io.agora.rtc2.IRtcEngineEventHandler
import io.agora.rtc2.RtcEngine
import io.agora.rtc2.RtcEngineConfig
import io.agora.rtc2.internal.AudioRecordingConfiguration
import io.agora.rtc2.video.VideoCanvas
import io.agora.rtc2.video.VideoEncoderConfiguration
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

enum class VoiceConnectionState {
    IDLE,
    JOINING,
    CONNECTED,
    RECONNECTING
}

enum class AudioQualityMode(val label: String) {
    AUTO("Auto"),
    HIGH("HD"),
    STANDARD("Low-Lag")
}

enum class VideoEncoderProfile {
    GAME_BUBBLE,
    DM_CALL
}

internal enum class AppliedAudioTier {
    HIGH,
    STANDARD
}

internal data class AdaptiveQualityTrackerState(
    val mode: AudioQualityMode = AudioQualityMode.AUTO,
    val appliedTier: AppliedAudioTier = AppliedAudioTier.HIGH,
    val degradedSinceMs: Long = 0L,
    val goodSinceMs: Long = 0L,
    val isWeakNetwork: Boolean = false
)

internal object AdaptiveAudioQualityPolicy {
    const val STEP_DOWN_DELAY_MS = 4_000L
    const val STEP_UP_DELAY_MS = 10_000L

    fun evaluate(
        state: AdaptiveQualityTrackerState,
        worstValidQuality: Int?,
        nowMs: Long
    ): AdaptiveQualityTrackerState {
        val isDegraded = worstValidQuality != null && worstValidQuality in 3..6
        val isGood = worstValidQuality != null && worstValidQuality in 1..2
        val weakFlag = if (worstValidQuality == null) state.isWeakNetwork else isDegraded

        return when (state.mode) {
            AudioQualityMode.HIGH -> state.copy(
                appliedTier = AppliedAudioTier.HIGH,
                degradedSinceMs = 0L,
                goodSinceMs = 0L,
                isWeakNetwork = weakFlag
            )
            AudioQualityMode.STANDARD -> state.copy(
                appliedTier = AppliedAudioTier.STANDARD,
                degradedSinceMs = 0L,
                goodSinceMs = 0L,
                isWeakNetwork = weakFlag
            )
            AudioQualityMode.AUTO -> {
                if (isDegraded) {
                    val degradedStart = if (state.degradedSinceMs == 0L) nowMs else state.degradedSinceMs
                    val nextTier = if (state.appliedTier == AppliedAudioTier.HIGH &&
                        nowMs - degradedStart >= STEP_DOWN_DELAY_MS
                    ) {
                        AppliedAudioTier.STANDARD
                    } else {
                        state.appliedTier
                    }
                    state.copy(
                        appliedTier = nextTier,
                        degradedSinceMs = degradedStart,
                        goodSinceMs = 0L,
                        isWeakNetwork = true
                    )
                } else if (isGood) {
                    val goodStart = if (state.goodSinceMs == 0L) nowMs else state.goodSinceMs
                    val nextTier = if (state.appliedTier == AppliedAudioTier.STANDARD &&
                        nowMs - goodStart >= STEP_UP_DELAY_MS
                    ) {
                        AppliedAudioTier.HIGH
                    } else {
                        state.appliedTier
                    }
                    state.copy(
                        appliedTier = nextTier,
                        degradedSinceMs = 0L,
                        goodSinceMs = goodStart,
                        isWeakNetwork = false
                    )
                } else {
                    state
                }
            }
        }
    }
}

@Immutable
data class VoiceParticipant(
    val uid: String = "",
    val displayName: String = "",
    val agoraUid: Int = 0,
    val joinedAt: Long = 0L
)

@Immutable
data class SavedCallRecording(
    val filePath: String,
    val fileName: String,
    val durationMs: Long,
    val savedAtMs: Long,
    val contextLabel: String = "",
    val exportedToDevice: Boolean = false
)

@Immutable
data class VoiceCallUiState(
    val activeChannelId: String? = null,
    val activeContextLabel: String = "",
    val localFirebaseUid: String? = null,
    val localAgoraUid: Int = 0,
    val connectionState: VoiceConnectionState = VoiceConnectionState.IDLE,
    val isMuted: Boolean = false,
    val isHostMutedMe: Boolean = false,
    val isSpeakerOn: Boolean = true,
    val isDeafened: Boolean = false,
    val activeAudioRoute: Int = Constants.AUDIO_ROUTE_DEFAULT,
    val speakingAgoraUids: Set<Int> = emptySet(),
    val remoteAgoraUids: Set<Int> = emptySet(),
    val isLocalVideoEnabled: Boolean = false,
    val isFrontCamera: Boolean = true,
    val isCallPaused: Boolean = false,
    val hideAllRemoteVideo: Boolean = false,
    val remoteVideoEnabledUids: Set<Int> = emptySet(),
    val networkQualityLevel: Int = Constants.QUALITY_UNKNOWN,
    val isRecordingCall: Boolean = false,
    val recordingStartedAtMs: Long = 0L,
    val recordingFilePath: String? = null,
    val recordingError: String? = null,
    val errorMessage: String? = null
) {
    val isInVoice: Boolean
        get() = activeChannelId != null && connectionState != VoiceConnectionState.IDLE

    val isVoiceConnecting: Boolean
        get() = activeChannelId != null && connectionState == VoiceConnectionState.JOINING

    val isReconnecting: Boolean
        get() = isInVoice && connectionState == VoiceConnectionState.RECONNECTING

    val isHeadsetOrBluetoothActive: Boolean
        get() = activeAudioRoute == Constants.AUDIO_ROUTE_BLUETOOTH_DEVICE_A2DP ||
            activeAudioRoute == Constants.AUDIO_ROUTE_BLUETOOTH_DEVICE_HFP ||
            activeAudioRoute == Constants.AUDIO_ROUTE_HEADSET ||
            activeAudioRoute == Constants.AUDIO_ROUTE_HEADSETNOMIC ||
            activeAudioRoute == Constants.AUDIO_ROUTE_USB_HEADSET ||
            activeAudioRoute == Constants.AUDIO_ROUTE_USBDEVICE

    val routeLabel: String
        get() = when (activeAudioRoute) {
            Constants.AUDIO_ROUTE_BLUETOOTH_DEVICE_A2DP,
            Constants.AUDIO_ROUTE_BLUETOOTH_DEVICE_HFP -> "Bluetooth"
            Constants.AUDIO_ROUTE_HEADSET,
            Constants.AUDIO_ROUTE_HEADSETNOMIC,
            Constants.AUDIO_ROUTE_USB_HEADSET,
            Constants.AUDIO_ROUTE_USBDEVICE -> "Headset"
            Constants.AUDIO_ROUTE_EARPIECE -> "Earpiece"
            Constants.AUDIO_ROUTE_SPEAKERPHONE,
            Constants.AUDIO_ROUTE_LOUDSPEAKER -> "Speaker on"
            else -> if (isSpeakerOn) "Speaker on" else "Earpiece"
        }

    fun isInChannel(channelId: String): Boolean {
        return isInVoice && activeChannelId == VoiceCallManager.sanitizeChannelId(channelId)
    }
}

/**
 * Process-wide Agora Voice-Only SDK singleton for studio-grade 48 kHz full-band live voice across
 * Ludo, Chess, Snakes & Ladders, Dots & Boxes, and 1-on-1 / Group Chats.
 *
 * Audio Pipeline Highlights:
 * - Lazy `RtcEngine` creation strictly on demand inside [joinChannel] (NEVER at app cold start).
 * - Initializes with `CHANNEL_PROFILE_LIVE_BROADCASTING` + `AUDIO_SCENARIO_GAME_STREAMING` so
 *   Android stays on the full-band Media Volume stream (`STREAM_MUSIC`) and media microphone
 *   pipeline instead of narrowband phone-call mode (`MODE_IN_COMMUNICATION`).
 * - Configures `AUDIO_PROFILE_MUSIC_HIGH_QUALITY` (48 kHz full-band clarity), aggressive AI Noise
 *   Suppression (`setAINSMode(true, AUDIO_AINS_MODE_AGGRESSIVE)`), clean built-in AEC/AGC,
 *   natural voice (`VOICE_BEAUTIFIER_OFF`, `AUDIO_EFFECT_OFF`), unity 100/100 gain, and 200 ms
 *   speaking volume indication.
 * - Uses `setDefaultAudioRoutetoSpeakerphone(true)` so loudspeaker is default when unplugged while
 *   automatically yielding to wired headphones or Bluetooth earbuds (A2DP/HFP) upon connection.
 * - Authenticates via dynamic Agora AccessToken2 ("007") tokens generated by [AgoraTokenBuilder]
 *   with automatic `onTokenPrivilegeWillExpire` renewal and resilient 4G auto-reconnect.
 * - Syncs live voice presence to Firebase RTDB at `voicePresence/{channelId}/{uid}` with
 *   automatic `onDisconnect().removeValue()` cleanup.
 */
object VoiceCallManager {
    private const val TAG = "VoiceCallManager"
    private const val VOICE_PRESENCE_ROOT = "voicePresence"
    private const val VOICE_DJ_STATE_ROOT = "voiceDjState"
    private const val VOICE_CONTROLS_ROOT = "voiceControls"
    private const val SPEAKING_VOLUME_THRESHOLD = 15
    private const val SPEAKING_UI_THROTTLE_MS = 180L
    private const val TOKEN_EXPIRE_SECONDS = 86_400
    private const val DEFAULT_DJ_VOLUME = 40
    private const val DJ_STREAM_UNAVAILABLE_MSG = "Stream unavailable — try another station or track"
    private const val DJ_VOLUME_RTDB_THROTTLE_MS = 80L
    private const val DJ_REMOTE_VOLUME_GUARD_MS = 650L
    private const val SPEECH_DUCK_HOLD_MS = 700L
    private const val DJ_DUCK_FACTOR = 0.28f

    /**
     * Agora SDK 4.x `setAINSMode(enabled, mode)` AI Noise Suppression mode constants:
     * 0 = Balanced (`AUDIO_AINS_MODE_BALANCED`), 1 = Aggressive (`AUDIO_AINS_MODE_AGGRESSIVE`).
     */
    private const val AUDIO_AINS_MODE_BALANCED = 0

    private val engineLock = Any()
    private val adaptiveQualityLock = Any()
    private val memberNetworkQualities = HashMap<Int, Int>()
    private var adaptiveTrackerState = AdaptiveQualityTrackerState()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var rtcEngine: RtcEngine? = null

    @Volatile
    private var lastInitError: String? = null

    @Volatile
    private var activePresenceRef: DatabaseReference? = null

    @Volatile
    private var activeDjStateRef: DatabaseReference? = null

    @Volatile
    private var activeDjObserverRef: DatabaseReference? = null

    @Volatile
    private var activeDjObserverListener: ValueEventListener? = null

    @Volatile
    private var serverTimeOffsetMs: Long = 0L

    @Volatile
    private var serverOffsetRef: DatabaseReference? = null

    @Volatile
    private var serverOffsetListener: ValueEventListener? = null

    @Volatile
    private var lastSyncedTrackId: String = ""

    @Volatile
    private var lastSyncedSeekSeq: Long = -1L

    @Volatile
    private var lastSyncedIsPlaying: Boolean? = null

    @Volatile
    private var activeSpeechDuckMultiplier: Float = 1.0f

    @Volatile
    private var lastLocalVolumeTouchMs: Long = 0L

    @Volatile
    private var lastRtdbVolumeSentMs: Long = 0L

    @Volatile
    private var lastRtdbVolumeSentValue: Int = -1

    @Volatile
    private var activeControlsRef: DatabaseReference? = null

    @Volatile
    private var activeControlsListener: ValueEventListener? = null

    @Volatile
    private var activeLocalSpeakTargetRef: DatabaseReference? = null

    @Volatile
    private var lastSpeakingEmitMs: Long = 0L

    @Volatile
    private var userDesiredMuted: Boolean = false

    private val joinInFlight = AtomicBoolean(false)

    @Volatile
    private var speechDuckRestoreJob: Job? = null

    private val knownParticipantUids = LinkedHashSet<String>()

    private val _state = MutableStateFlow(VoiceCallUiState())
    val state: StateFlow<VoiceCallUiState> = _state.asStateFlow()

    private val _lastSavedRecording = MutableStateFlow<SavedCallRecording?>(null)
    val lastSavedRecording: StateFlow<SavedCallRecording?> = _lastSavedRecording.asStateFlow()

    /**
     * Isolated 180ms-throttled speaking-ring stream so leaf avatar badges animate smoothly at 60fps
     * without forcing parent game board Canvases to recompose on every Agora volume callback.
     */
    private val _speakingAgoraUidsFlow = MutableStateFlow<Set<Int>>(emptySet())
    val speakingAgoraUidsFlow: StateFlow<Set<Int>> = _speakingAgoraUidsFlow.asStateFlow()

    /** Selected adaptive/manual voice audio quality mode (`AUTO`, `HIGH`, `STANDARD`). */
    private val _audioQualityMode = MutableStateFlow(AudioQualityMode.AUTO)
    val audioQualityMode: StateFlow<AudioQualityMode> = _audioQualityMode.asStateFlow()

    /** Human-readable active Agora profile tier (e.g. `"HD (Auto)"`, `"Standard (Auto)"`, `"Low-Lag"`). */
    private val _activeAudioTier = MutableStateFlow("HD (Auto)")
    val activeAudioTier: StateFlow<String> = _activeAudioTier.asStateFlow()

    /** Network quality summary across active channel participants (`"Good Network"` vs `"Weak Network"`). */
    private val _networkQualityStatus = MutableStateFlow("Good Network")
    val networkQualityStatus: StateFlow<String> = _networkQualityStatus.asStateFlow()

    /** Remote Firebase UIDs muted strictly on this local device. */
    private val _locallyMutedUids = MutableStateFlow<Set<String>>(emptySet())
    val locallyMutedUids: StateFlow<Set<String>> = _locallyMutedUids.asStateFlow()

    /**
     * Local player's active "Speak To" target UIDs.
     * Empty set means speaking to **Everyone** ("ALL").
     */
    private val _speakTargetUids = MutableStateFlow<Set<String>>(emptySet())
    val speakTargetUids: StateFlow<Set<String>> = _speakTargetUids.asStateFlow()

    /** Firebase UIDs globally muted for everybody in the current room by the Room Host. */
    private val _hostMutedUids = MutableStateFlow<Set<String>>(emptySet())
    val hostMutedUids: StateFlow<Set<String>> = _hostMutedUids.asStateFlow()

    /**
     * Synced map of remote speaker UID -> selected target UIDs (`null` means `"ALL"`).
     */
    private val _remoteSpeakTargets = MutableStateFlow<Map<String, Set<String>?>>(emptyMap())
    val remoteSpeakTargets: StateFlow<Map<String, Set<String>?>> = _remoteSpeakTargets.asStateFlow()

    private val _djState = MutableStateFlow(LocalDjControlState(musicVolume = DEFAULT_DJ_VOLUME))
    val djState: StateFlow<LocalDjControlState> = _djState.asStateFlow()

    private val djBgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val djPlaybackGeneration = java.util.concurrent.atomic.AtomicLong(0L)

    @Volatile
    private var mixStartedGeneration: Long = 0L

    @Volatile
    private var activeDjMixSource: String = ""

    @Volatile
    private var activeDjRetryAttempted: Boolean = false
    @Volatile
    private var activeDjOriginalRetryAttempted: Boolean = false

    @Volatile
    private var activeDjUsername: String = "DJ"

    /**
     * Cold-start safe context binding ONLY.
     * NEVER calls `RtcEngine.create(...)` or loads Agora `.so` native libraries at startup —
     * `RtcEngine` is created strictly on-demand inside [joinChannel] when the user taps live voice.
     */
    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
            CameraHardwareArbiter.registerAgoraBridge(agoraCaptureBridge)
        }
    }

    @Volatile
    private var activeRoomVoiceStateRef: DatabaseReference? = null

    @Volatile
    private var activeVideoProfile: VideoEncoderProfile = VideoEncoderProfile.GAME_BUBBLE

    @Volatile
    private var isVideoSubsystemEnabled: Boolean = false

    fun isLocalVideoEnabled(): Boolean = _state.value.isLocalVideoEnabled

    fun isMicLive(): Boolean =
        _state.value.isInVoice && !_state.value.isCallPaused && !_state.value.isMuted && !_state.value.isHostMutedMe

    private val agoraCaptureBridge = object : AgoraCaptureBridge {
        override fun isCallActiveAndUnpaused(): Boolean = _state.value.isInVoice && !_state.value.isCallPaused
        override fun isLocalVideoEnabled(): Boolean = _state.value.isLocalVideoEnabled
        override fun isMicLive(): Boolean = this@VoiceCallManager.isMicLive()
        override suspend fun suspendLocalVideoForNote() {
            synchronized(engineLock) {
                disableLocalVideoHardwareLocked()
            }
            _state.update { it.copy(isLocalVideoEnabled = false) }
            updateVideoPresenceFlag(false)
        }
        override suspend fun suspendLocalMicForNote() {
            synchronized(engineLock) {
                val engine = rtcEngine ?: return
                runCatching { engine.muteLocalAudioStream(true) }
                runCatching { engine.enableLocalAudio(false) }
            }
        }
        override suspend fun restoreLocalMicAfterNote() {
            if (_state.value.isMuted || _state.value.isHostMutedMe || _state.value.isCallPaused) return
            synchronized(engineLock) {
                val engine = rtcEngine ?: return
                runCatching { engine.enableLocalAudio(true) }
                runCatching { engine.muteLocalAudioStream(false) }
            }
        }
        override suspend fun restoreLocalVideoAfterNote() {
            if (_state.value.isCallPaused || !_state.value.isInVoice) return
            setLocalCameraEnabled(enabled = true, profile = activeVideoProfile)
        }
    }

    fun sanitizeChannelId(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^A-Za-z0-9_-]"), "_")
        return cleaned.take(64).ifBlank { "morgan_voice" }
    }

    fun ludoChannelId(roomCode: String): String =
        sanitizeChannelId("ludo_${roomCode.trim().uppercase()}")

    fun chatChannelId(chatId: String): String =
        sanitizeChannelId("chat_${chatId.trim()}")

    fun toAgoraUid(firebaseUid: String): Int =
        (firebaseUid.hashCode() and 0x7FFFFFFF).coerceAtLeast(1)

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun clearDjToast() {
        _djState.update { it.copy(toastMessage = null) }
    }

    /**
     * Registers all known Firebase UIDs in the active game room so Agora per-remote mute rules
     * apply deterministically even as players join or reconnect.
     */
    fun registerRoomParticipantUids(uids: Collection<String>) {
        var changed = false
        synchronized(engineLock) {
            for (raw in uids) {
                val clean = raw.trim()
                if (clean.isNotBlank() && knownParticipantUids.add(clean)) {
                    changed = true
                }
            }
            if (changed && _state.value.isInVoice) {
                applyEffectiveRemoteMutesLocked()
            }
        }
    }

    /**
     * 1. Mute/unmute a remote player strictly on THIS device only.
     */
    fun toggleLocalMute(targetUid: String) {
        val cleanUid = targetUid.trim()
        val current = _state.value
        if (cleanUid.isBlank() || cleanUid == current.localFirebaseUid) return
        val next = _locallyMutedUids.value.let { existing ->
            if (cleanUid in existing) existing - cleanUid else existing + cleanUid
        }
        _locallyMutedUids.value = next
        synchronized(engineLock) {
            knownParticipantUids.add(cleanUid)
            if (_state.value.isInVoice) {
                applyEffectiveRemoteMutesLocked()
            }
        }
        if (cleanUid in next) {
            _speakingAgoraUidsFlow.update { it - toAgoraUid(cleanUid) }
        }
    }

    /**
     * 2. Selective "Speak To" targeting: empty set = Everyone ("ALL"); non-empty = only those UIDs.
     */
    fun setSpeakTargetUids(targetUids: Set<String>) {
        val current = _state.value
        val myUid = current.localFirebaseUid?.trim().orEmpty()
        val cleaned = targetUids
            .map { it.trim() }
            .filter { it.isNotBlank() && it != myUid }
            .toSet()
        _speakTargetUids.value = cleaned
        val channelId = current.activeChannelId
        if (current.isInVoice && !channelId.isNullOrBlank() && myUid.isNotBlank()) {
            publishSpeakTargetsToRtdb(channelId, myUid, cleaned)
        }
    }

    fun toggleSpeakTarget(targetUid: String) {
        val clean = targetUid.trim()
        val myUid = _state.value.localFirebaseUid?.trim().orEmpty()
        if (clean.isBlank() || clean == myUid) return
        val existing = _speakTargetUids.value
        val next = if (clean in existing) existing - clean else existing + clean
        setSpeakTargetUids(next)
    }

    fun resetSpeakTargetsToEveryone() {
        setSpeakTargetUids(emptySet())
    }

    /**
     * 3. Room Creator (Host/Admin) global mute/unmute for everybody in the room.
     * Caller MUST verify `hostUid == currentUserId` before invoking.
     */
    fun setHostGlobalMute(channelId: String, targetUid: String, muted: Boolean) {
        val sanitized = sanitizeChannelId(channelId)
        val cleanTarget = targetUid.trim()
        if (sanitized.isBlank() || cleanTarget.isBlank()) return
        runCatching {
            val ref = FirebaseProvider.rtdb()
                .getReference(VOICE_CONTROLS_ROOT)
                .child(sanitized)
                .child("hostMuted")
                .child(cleanTarget)
            if (muted) {
                ref.setValue(true)
            } else {
                ref.removeValue()
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to update hostMuted[$sanitized/$cleanTarget]=$muted", err)
        }
    }

    fun clearRoomVoiceControls(channelId: String) {
        val sanitized = sanitizeChannelId(channelId)
        if (sanitized.isBlank()) return
        runCatching {
            FirebaseProvider.rtdb()
                .getReference(VOICE_CONTROLS_ROOT)
                .child(sanitized)
                .removeValue()
        }.onFailure { err ->
            Log.w(TAG, "Failed to clear voiceControls[$sanitized]", err)
        }
    }

    private fun attachVoiceControlsObserver(sanitizedChannel: String) {
        detachVoiceControlsObserver()
        val authUser = FirebaseProvider.getAuth().getOrNull()?.currentUser ?: return
        if (authUser.uid.isBlank()) return

        runCatching {
            val ref = FirebaseProvider.rtdb()
                .getReference(VOICE_CONTROLS_ROOT)
                .child(sanitizedChannel)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val hostMuted = LinkedHashSet<String>()
                    val hostSnap = snapshot.child("hostMuted")
                    for (child in hostSnap.children) {
                        val uid = child.key?.trim().orEmpty()
                        val isMuted = child.value as? Boolean ?: false
                        if (uid.isNotBlank() && isMuted) {
                            hostMuted.add(uid)
                        }
                    }

                    val speakTargetsMap = LinkedHashMap<String, Set<String>?>()
                    val speakSnap = snapshot.child("speakTargets")
                    for (child in speakSnap.children) {
                        val speakerUid = child.key?.trim().orEmpty()
                        if (speakerUid.isBlank()) continue
                        val rawVal = child.value
                        when (rawVal) {
                            is String -> {
                                if (rawVal.equals("ALL", ignoreCase = true) || rawVal.isBlank()) {
                                    speakTargetsMap[speakerUid] = null
                                } else {
                                    val parsed = rawVal.split(",")
                                        .map { it.trim() }
                                        .filter { it.isNotBlank() }
                                        .toSet()
                                    speakTargetsMap[speakerUid] = parsed.ifEmpty { null }
                                }
                            }
                            is Map<*, *> -> {
                                val parsed = rawVal.entries
                                    .filter { it.value == true }
                                    .mapNotNull { it.key?.toString()?.trim()?.takeIf { k -> k.isNotBlank() } }
                                    .toSet()
                                speakTargetsMap[speakerUid] = parsed.ifEmpty { null }
                            }
                            else -> speakTargetsMap[speakerUid] = null
                        }
                    }

                    _hostMutedUids.value = hostMuted
                    _remoteSpeakTargets.value = speakTargetsMap

                    synchronized(engineLock) {
                        knownParticipantUids.addAll(hostMuted)
                        knownParticipantUids.addAll(speakTargetsMap.keys)
                        if (_state.value.isInVoice) {
                            applyHostLocalMuteLocked()
                            applyEffectiveRemoteMutesLocked()
                        }
                    }
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "voiceControls[$sanitizedChannel] listener cancelled: ${error.message}")
                }
            }
            activeControlsRef = ref
            activeControlsListener = listener
            ref.addValueEventListener(listener)
        }.onFailure { err ->
            Log.w(TAG, "Failed to attach voiceControls observer for $sanitizedChannel", err)
        }
    }

    private fun detachVoiceControlsObserver() {
        val ref = activeControlsRef
        val listener = activeControlsListener
        activeControlsRef = null
        activeControlsListener = null
        if (ref != null && listener != null) {
            runCatching { ref.removeEventListener(listener) }
        }
        val localTargetRef = activeLocalSpeakTargetRef
        activeLocalSpeakTargetRef = null
        if (localTargetRef != null) {
            runCatching {
                localTargetRef.onDisconnect().cancel()
                localTargetRef.removeValue()
            }
        }
    }

    private fun resetGranularVoiceState() {
        userDesiredMuted = false
        _locallyMutedUids.value = emptySet()
        _speakTargetUids.value = emptySet()
        _hostMutedUids.value = emptySet()
        _remoteSpeakTargets.value = emptyMap()
        _speakingAgoraUidsFlow.value = emptySet()
        synchronized(engineLock) {
            knownParticipantUids.clear()
        }
        resetAdaptiveNetworkTracking()
    }

    private fun formatActiveTierLabel(mode: AudioQualityMode, tier: AppliedAudioTier): String {
        return when (mode) {
            AudioQualityMode.AUTO -> if (tier == AppliedAudioTier.HIGH) "HD (Auto)" else "Standard (Auto)"
            AudioQualityMode.HIGH -> "HD"
            AudioQualityMode.STANDARD -> "Low-Lag"
        }
    }

    private fun toAgoraAudioProfile(tier: AppliedAudioTier): Int {
        return if (tier == AppliedAudioTier.HIGH) {
            Constants.AUDIO_PROFILE_MUSIC_HIGH_QUALITY_STEREO
        } else {
            Constants.AUDIO_PROFILE_MUSIC_STANDARD_STEREO
        }
    }

    private fun serverNowMs(): Long = System.currentTimeMillis() + serverTimeOffsetMs

    private fun ensureServerTimeOffsetObserver() {
        if (serverOffsetListener != null) return
        runCatching {
            val ref = FirebaseProvider.rtdb().getReference(".info/serverTimeOffset")
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    serverTimeOffsetMs = (snapshot.value as? Number)?.toLong() ?: 0L
                }
                override fun onCancelled(error: DatabaseError) = Unit
            }
            serverOffsetRef = ref
            serverOffsetListener = listener
            ref.addValueEventListener(listener)
        }
    }

    private fun resetAdaptiveNetworkTracking() {
        val mode = _audioQualityMode.value
        val initialTier = if (mode == AudioQualityMode.STANDARD) {
            AppliedAudioTier.STANDARD
        } else {
            AppliedAudioTier.HIGH
        }
        synchronized(adaptiveQualityLock) {
            memberNetworkQualities.clear()
            adaptiveTrackerState = AdaptiveQualityTrackerState(
                mode = mode,
                appliedTier = initialTier,
                degradedSinceMs = 0L,
                goodSinceMs = 0L,
                isWeakNetwork = false
            )
        }
        _activeAudioTier.value = formatActiveTierLabel(mode, initialTier)
        _networkQualityStatus.value = "Good Network"
    }

    fun setAudioQualityMode(mode: AudioQualityMode) {
        val targetTier: AppliedAudioTier
        val statusText: String
        val tierChanged: Boolean
        synchronized(adaptiveQualityLock) {
            val prevTier = adaptiveTrackerState.appliedTier
            val nextTier = when (mode) {
                AudioQualityMode.AUTO, AudioQualityMode.HIGH -> AppliedAudioTier.HIGH
                AudioQualityMode.STANDARD -> AppliedAudioTier.STANDARD
            }
            adaptiveTrackerState = adaptiveTrackerState.copy(
                mode = mode,
                appliedTier = nextTier,
                degradedSinceMs = 0L,
                goodSinceMs = 0L
            )
            targetTier = nextTier
            tierChanged = prevTier != targetTier
            statusText = if (adaptiveTrackerState.isWeakNetwork) "Weak Network" else "Good Network"
        }
        _audioQualityMode.value = mode
        _activeAudioTier.value = formatActiveTierLabel(mode, targetTier)
        _networkQualityStatus.value = statusText

        if (tierChanged && _state.value.isInVoice) {
            synchronized(engineLock) {
                rtcEngine?.let { engine ->
                    val profile = toAgoraAudioProfile(targetTier)
                    val code = runCatching { engine.setAudioProfile(profile) }.getOrDefault(-1)
                    Log.i(TAG, "Audio quality switched manually ($mode -> $targetTier, code=$code)")
                }
            }
        }
    }

    private fun handleNetworkQualityUpdate(
        uid: Int,
        txQuality: Int,
        rxQuality: Int,
        nowMs: Long = SystemClock.elapsedRealtime()
    ) {
        if (!_state.value.isInVoice) return
        val txValid = if (txQuality in 1..6) txQuality else 0
        val rxValid = if (rxQuality in 1..6) rxQuality else 0
        val combined = maxOf(txValid, rxValid)

        val transitionTier: AppliedAudioTier?
        val modeSnapshot: AudioQualityMode
        val tierSnapshot: AppliedAudioTier
        val weakSnapshot: Boolean

        synchronized(adaptiveQualityLock) {
            if (combined > 0) {
                memberNetworkQualities[uid] = combined
            }
            val worst = memberNetworkQualities.values.maxOrNull()
            val prev = adaptiveTrackerState
            val next = AdaptiveAudioQualityPolicy.evaluate(
                state = prev,
                worstValidQuality = worst,
                nowMs = nowMs
            )
            adaptiveTrackerState = next
            transitionTier = if (next.appliedTier != prev.appliedTier) next.appliedTier else null
            modeSnapshot = next.mode
            tierSnapshot = next.appliedTier
            weakSnapshot = next.isWeakNetwork
        }

        _activeAudioTier.value = formatActiveTierLabel(modeSnapshot, tierSnapshot)
        _networkQualityStatus.value = if (weakSnapshot) "Weak Network" else "Good Network"

        if (transitionTier != null) {
            synchronized(engineLock) {
                if (_state.value.isInVoice) {
                    rtcEngine?.let { engine ->
                        val profile = toAgoraAudioProfile(transitionTier)
                        val code = runCatching { engine.setAudioProfile(profile) }.getOrDefault(-1)
                        Log.i(TAG, "Adaptive Audio stepped to $transitionTier (profile=$profile, code=$code)")
                    }
                }
            }
        }
    }

    private fun handleUserOfflineNetworkCleanup(
        uid: Int,
        nowMs: Long = SystemClock.elapsedRealtime()
    ) {
        if (!_state.value.isInVoice) return
        val transitionTier: AppliedAudioTier?
        val modeSnapshot: AudioQualityMode
        val tierSnapshot: AppliedAudioTier
        val weakSnapshot: Boolean

        synchronized(adaptiveQualityLock) {
            memberNetworkQualities.remove(uid)
            val worst = memberNetworkQualities.values.maxOrNull()
            val prev = adaptiveTrackerState
            val next = AdaptiveAudioQualityPolicy.evaluate(
                state = prev,
                worstValidQuality = worst,
                nowMs = nowMs
            )
            adaptiveTrackerState = next
            transitionTier = if (next.appliedTier != prev.appliedTier) next.appliedTier else null
            modeSnapshot = next.mode
            tierSnapshot = next.appliedTier
            weakSnapshot = next.isWeakNetwork
        }

        _activeAudioTier.value = formatActiveTierLabel(modeSnapshot, tierSnapshot)
        _networkQualityStatus.value = if (weakSnapshot) "Weak Network" else "Good Network"

        if (transitionTier != null) {
            synchronized(engineLock) {
                if (_state.value.isInVoice) {
                    rtcEngine?.let { engine ->
                        val profile = toAgoraAudioProfile(transitionTier)
                        val code = runCatching { engine.setAudioProfile(profile) }.getOrDefault(-1)
                        Log.i(TAG, "Adaptive Audio updated after user offline -> $transitionTier (code=$code)")
                    }
                }
            }
        }
    }

    private fun publishSpeakTargetsToRtdb(
        sanitizedChannel: String,
        firebaseUid: String,
        targets: Set<String>
    ) {
        runCatching {
            val ref = FirebaseProvider.rtdb()
                .getReference(VOICE_CONTROLS_ROOT)
                .child(sanitizedChannel)
                .child("speakTargets")
                .child(firebaseUid)
            activeLocalSpeakTargetRef = ref
            ref.onDisconnect().removeValue()
            if (targets.isEmpty()) {
                ref.setValue("ALL")
            } else {
                val payload = LinkedHashMap<String, Boolean>(targets.size)
                targets.forEach { payload[it] = true }
                ref.setValue(payload)
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to publish speakTargets[$sanitizedChannel/$firebaseUid]", err)
        }
    }

    private fun applyHostLocalMuteLocked() {
        val current = _state.value
        val myUid = current.localFirebaseUid ?: return
        val hostMutedMe = myUid in _hostMutedUids.value
        if (hostMutedMe) {
            runCatching { rtcEngine?.muteLocalAudioStream(true) }
            if (!current.isHostMutedMe || !current.isMuted) {
                _state.update { it.copy(isHostMutedMe = true, isMuted = true) }
            }
            _speakingAgoraUidsFlow.update { it - current.localAgoraUid }
        } else if (current.isHostMutedMe) {
            val restoredMuted = userDesiredMuted
            runCatching { rtcEngine?.muteLocalAudioStream(restoredMuted) }
            _state.update { it.copy(isHostMutedMe = false, isMuted = restoredMuted) }
        }
    }

    private fun isRemoteMutedByRules(remoteUid: String, localUid: String?): Boolean {
        if (remoteUid.isBlank() || remoteUid == localUid) return false
        if (_state.value.isDeafened) return true
        if (remoteUid in _locallyMutedUids.value) return true
        if (remoteUid in _hostMutedUids.value) return true
        val remoteTargets = _remoteSpeakTargets.value[remoteUid]
        if (remoteTargets != null && !localUid.isNullOrBlank() && localUid !in remoteTargets) {
            return true
        }
        return false
    }

    private fun applyEffectiveRemoteMutesLocked() {
        val engine = rtcEngine ?: return
        val current = _state.value
        if (!current.isInVoice) return
        val myUid = current.localFirebaseUid
        val allKnown = LinkedHashSet<String>(knownParticipantUids).apply {
            addAll(_locallyMutedUids.value)
            addAll(_hostMutedUids.value)
            addAll(_remoteSpeakTargets.value.keys)
        }
        for (remoteUid in allKnown) {
            if (remoteUid.isBlank() || remoteUid == myUid) continue
            val shouldMute = isRemoteMutedByRules(remoteUid, myUid)
            val remoteAgoraUid = toAgoraUid(remoteUid)
            runCatching { engine.muteRemoteAudioStream(remoteAgoraUid, shouldMute) }
            if (shouldMute) {
                _speakingAgoraUidsFlow.update { it - remoteAgoraUid }
            }
        }
    }

    /**
     * Broadcasts a Community Music Vault `.mp3` track into the active Agora voice/game room.
     * - Checks `MediaFileCache` (`music_{trackId}.mp3`) first and mixes directly from local disk
     *   when available (instant playback, 0 KB repeat bandwidth).
     * - Otherwise streams immediately from `audioUrl` while prefetching to local disk in the
     *   background, and increments Firestore `playCount` via `FieldValue.increment(1)`.
     */
    fun playVaultTrack(track: SharedTrack, djUsername: String) {
        val voice = _state.value
        if (!voice.isInVoice || voice.activeChannelId.isNullOrBlank()) {
            _djState.update { it.copy(toastMessage = "Join a game or voice chat to play as Room DJ") }
            return
        }

        val ctx = appContext
        val cacheName = SharedMusicRepository.cacheFileName(track.id, track.fileExtension)
        val cachedFile = ctx?.let {
            MediaFileCache.getNamedFile(it, cacheName)?.takeIf { f -> f.length() > 0L }
                ?: MediaFileCache.getNamedFile(it, SharedMusicRepository.cacheFileName(track.id, "mp3"))
                    ?.takeIf { f -> f.length() > 0L }
        }
        if (cachedFile == null && ctx != null && track.audioUrl.isNotBlank()) {
            MediaFileCache.prefetchNamedFileInBackground(
                context = ctx,
                fileName = cacheName,
                rawUrl = track.audioUrl
            )
        }

        playTrack(
            track = track.toDjTrack(),
            djUsername = djUsername,
            mixSourcePathOverride = cachedFile?.absolutePath
        )

        djBgScope.launch {
            SharedMusicRepository.incrementPlayCount(track.id)
        }
    }

    /**
     * Broadcasts synchronized **direct HQ stereo playback** to every room member via RTDB `djState`
     * + local `ExoPlayer` (`SoloMusicPlayer`), keeping Agora strictly for Voice Chat + Smart Auto-Ducking.
     * Legacy Agora `startAudioMixing` is explicitly stopped so zero duplicate/echo audio plays.
     */
    fun playTrack(
        track: DjTrack,
        djUsername: String,
        mixSourcePathOverride: String? = null
    ) {
        val voice = _state.value
        val channelId = voice.activeChannelId
        if (!voice.isInVoice || channelId.isNullOrBlank()) {
            _djState.update { it.copy(toastMessage = "Join a game or voice chat to play as Room DJ") }
            return
        }
        val ctx = appContext
        if (ctx != null) {
            SoloMusicPlayer.init(ctx)
        }
        ensureServerTimeOffsetObserver()

        val volume = _djState.value.musicVolume.coerceIn(0, 100)
        val safeDjName = djUsername.trim().ifBlank { "DJ" }
        val djUid = voice.localFirebaseUid.orEmpty()
        val rawSource = mixSourcePathOverride?.takeIf { it.isNotBlank() } ?: track.streamUrl.trim()
        if (rawSource.isBlank()) {
            _djState.update { it.copy(toastMessage = DJ_STREAM_UNAVAILABLE_MSG) }
            return
        }

        val generation = djPlaybackGeneration.incrementAndGet()
        mixStartedGeneration = 0L
        activeDjMixSource = ""
        activeDjRetryAttempted = false
        activeDjOriginalRetryAttempted = false
        activeDjUsername = safeDjName
        val nextSeekSeq = (lastSyncedSeekSeq.coerceAtLeast(0L) + 1L)
        lastSyncedTrackId = track.id
        lastSyncedSeekSeq = nextSeekSeq
        lastSyncedIsPlaying = true

        // Stop any legacy Agora audio mixing so zero muffled/echo duplicate audio ever plays.
        synchronized(engineLock) {
            runCatching { rtcEngine?.stopAudioMixing() }
        }

        val initialDurationMs = if (!track.isRadio && track.durationSec > 0) {
            track.durationSec * 1000L
        } else 0L

        _djState.value = LocalDjControlState(
            activeTrack = track,
            activeChannelId = channelId,
            status = DjPlaybackStatus.BUFFERING,
            musicVolume = volume,
            localMuted = _djState.value.localMuted,
            errorMessage = null,
            toastMessage = null
        )

        publishDjStateToRtdb(
            sanitizedChannel = channelId,
            track = track,
            djUid = djUid,
            djUsername = safeDjName,
            isPlaying = true,
            isBuffering = true,
            volume = volume,
            durationMs = initialDurationMs,
            positionMs = 0L,
            seekSeq = nextSeekSeq
        )

        SoloMusicPlayer.playSyncedRoomTrack(
            track = track,
            startPositionMs = 0L,
            shouldPlay = true,
            volumePercent = volume,
            sourcePathOverride = mixSourcePathOverride,
            onStatusChanged = { status, durationMs, errorMsg ->
                if (djPlaybackGeneration.get() != generation) return@playSyncedRoomTrack
                _djState.update {
                    it.copy(
                        status = status,
                        errorMessage = errorMsg,
                        toastMessage = if (status == DjPlaybackStatus.FAILED) errorMsg else it.toastMessage
                    )
                }
                when (status) {
                    DjPlaybackStatus.PLAYING -> {
                        updateRtdbDjPlaybackFlags(
                            sanitizedChannel = channelId,
                            isPlaying = true,
                            isBuffering = false,
                            durationMs = durationMs,
                            positionMs = SoloMusicPlayer.getCurrentPositionMs()
                        )
                    }
                    DjPlaybackStatus.PAUSED -> {
                        updateRtdbDjPlaybackFlags(
                            sanitizedChannel = channelId,
                            isPlaying = false,
                            isBuffering = false,
                            durationMs = durationMs,
                            positionMs = SoloMusicPlayer.getCurrentPositionMs()
                        )
                    }
                    DjPlaybackStatus.BUFFERING -> {
                        updateRtdbDjPlaybackFlags(
                            sanitizedChannel = channelId,
                            isPlaying = true,
                            isBuffering = true,
                            durationMs = durationMs,
                            positionMs = SoloMusicPlayer.getCurrentPositionMs()
                        )
                    }
                    DjPlaybackStatus.FAILED -> {
                        updateRtdbDjPlaybackFlags(
                            sanitizedChannel = channelId,
                            isPlaying = false,
                            isBuffering = false,
                            durationMs = durationMs,
                            positionMs = SoloMusicPlayer.getCurrentPositionMs()
                        )
                    }
                    DjPlaybackStatus.IDLE -> {
                        // Track finished naturally.
                        clearDjStateFromRtdb(channelOverride = channelId)
                        _djState.value = LocalDjControlState(
                            musicVolume = _djState.value.musicVolume,
                            localMuted = _djState.value.localMuted
                        )
                    }
                }
            }
        )
    }

    internal fun audioMixingCycleFor(@Suppress("UNUSED_PARAMETER") sourceType: DjSourceType): Int = 1

    private fun startAgoraMixIfCurrent(
        source: String,
        cycle: Int,
        volume: Int,
        generation: Long
    ): Int {
        synchronized(engineLock) {
            if (djPlaybackGeneration.get() != generation || !_state.value.isInVoice) return -1
            val engine = rtcEngine ?: return -1
            return runCatching {
                mixStartedGeneration = generation
                val code = engine.startAudioMixing(source, false, cycle)
                if (code == 0) {
                    applyMixingVolumeLocked(engine, volume)
                } else {
                    mixStartedGeneration = 0L
                }
                code
            }.getOrElse { err ->
                mixStartedGeneration = 0L
                Log.e(TAG, "Agora startAudioMixing exception for $source", err)
                -1
            }
        }
    }

    private fun applyMixingVolumeLocked(engine: RtcEngine, volume: Int) {
        val effective = if (_djState.value.localMuted) {
            0
        } else {
            (volume.coerceIn(0, 100) * activeSpeechDuckMultiplier.coerceIn(0f, 1f)).toInt().coerceIn(0, 100)
        }
        runCatching { engine.adjustAudioMixingVolume(effective) }
        runCatching { engine.adjustAudioMixingPlayoutVolume(effective) }
        runCatching { engine.adjustAudioMixingPublishVolume(effective) }
    }

    fun toggleLocalMusicMute(): Boolean {
        val next = !_djState.value.localMuted
        _djState.update { it.copy(localMuted = next) }
        SoloMusicPlayer.setLocalMuted(next)
        synchronized(engineLock) {
            rtcEngine?.let { applyMixingVolumeLocked(it, _djState.value.musicVolume) }
        }
        return next
    }

    fun togglePauseResume() {
        val currentDj = _djState.value
        val track = currentDj.activeTrack ?: return
        val channelId = currentDj.activeChannelId ?: _state.value.activeChannelId ?: return
        val posMs = SoloMusicPlayer.getCurrentPositionMs()
        val durMs = SoloMusicPlayer.getCurrentDurationMs()
        when (currentDj.status) {
            DjPlaybackStatus.PLAYING -> {
                SoloMusicPlayer.togglePauseResume()
                lastSyncedIsPlaying = false
                _djState.update { it.copy(status = DjPlaybackStatus.PAUSED) }
                updateRtdbDjPlaybackFlags(channelId, isPlaying = false, isBuffering = false, durationMs = durMs, positionMs = posMs)
            }
            DjPlaybackStatus.PAUSED -> {
                SoloMusicPlayer.togglePauseResume()
                lastSyncedIsPlaying = true
                _djState.update { it.copy(status = DjPlaybackStatus.PLAYING, errorMessage = null) }
                updateRtdbDjPlaybackFlags(channelId, isPlaying = true, isBuffering = false, durationMs = durMs, positionMs = posMs)
            }
            DjPlaybackStatus.FAILED -> {
                SoloMusicPlayer.retryActiveTrack()
                _djState.update { it.copy(status = DjPlaybackStatus.BUFFERING, errorMessage = null) }
                updateRtdbDjPlaybackFlags(channelId, isPlaying = true, isBuffering = true, durationMs = durMs, positionMs = posMs)
            }
            else -> {
                playTrack(track, djUsername = activeDjUsername)
            }
        }
    }

    /**
     * Collaborative Play/Pause usable by ANY room member in the voice channel — whether this device
     * is the active DJ or a listener toggling the active DJ's stream via RTDB.
     */
    fun toggleRoomDjPauseResume(roomDjState: RoomDjState? = null) {
        val currentDj = _djState.value
        if (currentDj.isBroadcasting && currentDj.activeTrack != null) {
            togglePauseResume()
            return
        }
        val voice = _state.value
        val channelId = voice.activeChannelId ?: roomDjState?.channelId?.takeIf { it.isNotBlank() } ?: return
        if (!voice.isInVoice || roomDjState == null || !roomDjState.isActive || roomDjState.isBuffering) return
        val nextPlay = !roomDjState.isPlaying
        val posMs = if (SoloMusicPlayer.state.value.activeTrack?.id == roomDjState.trackId) {
            SoloMusicPlayer.getCurrentPositionMs()
        } else {
            roomDjState.estimatedPositionMs(serverNowMs())
        }
        val durMs = SoloMusicPlayer.getCurrentDurationMs().takeIf { it > 0L } ?: roomDjState.durationMs
        updateRtdbDjPlaybackFlags(
            sanitizedChannel = channelId,
            isPlaying = nextPlay,
            isBuffering = false,
            durationMs = durMs,
            positionMs = posMs
        )
    }

    /**
     * Collaborative timeline seek usable by ANY member in the active voice room.
     * Seeks locally immediately and commits atomically (`positionMs`, `positionUpdatedAt`, `seekSeq`).
     */
    fun seekRoomDj(targetMs: Long, roomDjState: RoomDjState?) {
        val voice = _state.value
        val channelId = _djState.value.activeChannelId ?: voice.activeChannelId
            ?: roomDjState?.channelId?.takeIf { it.isNotBlank() } ?: return
        val maxDur = SoloMusicPlayer.getCurrentDurationMs().takeIf { it > 0L } ?: (roomDjState?.durationMs ?: 0L)
        if (maxDur <= 0L) return
        val clampedTarget = targetMs.coerceIn(0L, maxDur)
        val nextSeekSeq = maxOf(lastSyncedSeekSeq.coerceAtLeast(0L), roomDjState?.seekSeq ?: 0L) + 1L
        lastSyncedSeekSeq = nextSeekSeq

        SoloMusicPlayer.seekTo(clampedTarget)

        val cleanChannel = sanitizeChannelId(channelId)
        val actorUid = voice.localFirebaseUid.orEmpty()
        val actorName = activeDjUsername.ifBlank { "Member" }
        runCatching {
            FirebaseProvider.rtdb()
                .getReference(VOICE_DJ_STATE_ROOT)
                .child(cleanChannel)
                .updateChildren(
                    mapOf(
                        "positionMs" to clampedTarget,
                        "positionUpdatedAt" to ServerValue.TIMESTAMP,
                        "durationMs" to maxDur,
                        "seekSeq" to nextSeekSeq,
                        "updatedByUid" to actorUid,
                        "updatedByName" to actorName,
                        "updatedAt" to ServerValue.TIMESTAMP
                    )
                )
        }.onFailure { err ->
            Log.w(TAG, "Failed to sync RTDB djState seek", err)
        }
    }

    fun stopDj() {
        djPlaybackGeneration.incrementAndGet()
        mixStartedGeneration = 0L
        activeDjMixSource = ""
        lastSyncedTrackId = ""
        lastSyncedSeekSeq = -1L
        lastSyncedIsPlaying = null
        val currentVolume = _djState.value.musicVolume
        val keepMuted = _djState.value.localMuted
        val activeChannel = _djState.value.activeChannelId ?: _state.value.activeChannelId
        synchronized(engineLock) {
            runCatching { rtcEngine?.stopAudioMixing() }
        }
        SoloMusicPlayer.stop(onlyIfRoomSynced = true)
        clearDjStateFromRtdb(channelOverride = activeChannel)
        _djState.value = LocalDjControlState(musicVolume = currentVolume, localMuted = keepMuted)
    }

    /**
     * Collaborative Volume control usable by ANY room member in the active voice channel.
     * Applies immediately locally, throttles RTDB updates to 80ms, and commits on drag end.
     */
    fun setMusicVolume(volume: Int, forceRtdbSync: Boolean = false) {
        val clamped = volume.coerceIn(0, 100)
        lastLocalVolumeTouchMs = SystemClock.elapsedRealtime()
        _djState.update { it.copy(musicVolume = clamped) }
        SoloMusicPlayer.setVolume(clamped)
        synchronized(engineLock) {
            if (_djState.value.isBroadcasting) {
                rtcEngine?.let { applyMixingVolumeLocked(it, clamped) }
            }
        }
        val voice = _state.value
        val channelId = _djState.value.activeChannelId ?: voice.activeChannelId
        if (voice.isInVoice && !channelId.isNullOrBlank()) {
            val nowMs = SystemClock.elapsedRealtime()
            val delta = kotlin.math.abs(clamped - lastRtdbVolumeSentValue)
            if (forceRtdbSync || (delta >= 2 && nowMs - lastRtdbVolumeSentMs >= DJ_VOLUME_RTDB_THROTTLE_MS)) {
                lastRtdbVolumeSentMs = nowMs
                lastRtdbVolumeSentValue = clamped
                updateRtdbDjVolume(channelId, clamped)
            }
        }
    }

    fun observeChannelDjState(channelId: String): Flow<RoomDjState?> = callbackFlow {
        val sanitized = sanitizeChannelId(channelId)
        val authUser = FirebaseProvider.getAuth().getOrNull()?.currentUser
        if (authUser == null) {
            trySend(null)
            awaitClose {}
            return@callbackFlow
        }

        val ref = runCatching {
            FirebaseProvider.rtdb().getReference(VOICE_DJ_STATE_ROOT).child(sanitized)
        }.getOrNull()

        if (ref == null) {
            trySend(null)
            awaitClose {}
            return@callbackFlow
        }

        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(parseRoomDjState(sanitized, snapshot))
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "voiceDjState[$sanitized] listener cancelled: ${error.message}")
            }
        }

        ref.addValueEventListener(listener)
        awaitClose {
            runCatching { ref.removeEventListener(listener) }
        }
    }

    private fun parseRoomDjState(sanitizedChannel: String, snapshot: DataSnapshot): RoomDjState? {
        if (!snapshot.exists()) return null
        return runCatching {
            val title = (snapshot.child("title").value as? String)?.trim().orEmpty()
            if (title.isBlank()) return@runCatching null
            val rawUrl = (snapshot.child("trackUrl").value as? String)?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: (snapshot.child("streamUrl").value as? String)?.trim().orEmpty()

            // Support BOTH normalized float (0.0..1.0) and legacy integer (0..100) volume safely.
            val rawVolNum = snapshot.child("volume").value as? Number
            val parsedVolumePercent = if (rawVolNum == null) {
                DEFAULT_DJ_VOLUME
            } else {
                val asDouble = rawVolNum.toDouble()
                if (asDouble in 0.0..1.0 && rawVolNum !is Long && rawVolNum !is Int) {
                    (asDouble * 100.0).toInt().coerceIn(0, 100)
                } else {
                    asDouble.toInt().coerceIn(0, 100)
                }
            }

            RoomDjState(
                channelId = sanitizedChannel,
                trackId = (snapshot.child("trackId").value as? String)?.trim().orEmpty(),
                title = title,
                subtitle = (snapshot.child("subtitle").value as? String)?.trim().orEmpty(),
                artworkUrl = (snapshot.child("artworkUrl").value as? String)?.trim().orEmpty(),
                streamUrl = rawUrl,
                sourceType = DjSourceType.fromWire(snapshot.child("sourceType").value as? String),
                djUid = (snapshot.child("djUid").value as? String)?.trim().orEmpty(),
                djUsername = (snapshot.child("djUsername").value as? String)?.trim().orEmpty(),
                isPlaying = snapshot.child("isPlaying").value as? Boolean ?: false,
                isBuffering = snapshot.child("isBuffering").value as? Boolean ?: false,
                volume = parsedVolumePercent,
                updatedAt = (snapshot.child("updatedAt").value as? Number)?.toLong() ?: 0L,
                durationMs = (snapshot.child("durationMs").value as? Number)?.toLong() ?: 0L,
                positionMs = (snapshot.child("positionMs").value as? Number)?.toLong() ?: 0L,
                positionUpdatedAt = (snapshot.child("positionUpdatedAt").value as? Number)?.toLong() ?: 0L,
                seekSeq = (snapshot.child("seekSeq").value as? Number)?.toLong() ?: 0L,
                volumeUpdatedBy = (snapshot.child("volumeUpdatedBy").value as? String)?.trim().orEmpty(),
                volumeUpdatedAt = (snapshot.child("volumeUpdatedAt").value as? Number)?.toLong() ?: 0L,
                updatedByUid = (snapshot.child("updatedByUid").value as? String)?.trim().orEmpty(),
                updatedByName = (snapshot.child("updatedByName").value as? String)?.trim().orEmpty(),
                isRoomSynced = snapshot.child("isRoomSynced").value as? Boolean ?: true,
                fileExtension = (snapshot.child("fileExtension").value as? String)?.trim().orEmpty().ifBlank { "mp3" },
                storageProvider = (snapshot.child("storageProvider").value as? String)?.trim().orEmpty(),
                storagePath = (snapshot.child("storagePath").value as? String)?.trim().orEmpty()
            )
        }.getOrNull()
    }

    private fun attachDjStateObserver(sanitizedChannel: String) {
        detachDjStateObserver()
        ensureServerTimeOffsetObserver()
        val authUser = FirebaseProvider.getAuth().getOrNull()?.currentUser ?: return
        val myUid = authUser.uid.trim()
        if (myUid.isBlank()) return
        appContext?.let { SoloMusicPlayer.init(it) }

        runCatching {
            val ref = FirebaseProvider.rtdb()
                .getReference(VOICE_DJ_STATE_ROOT)
                .child(sanitizedChannel)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val remoteState = parseRoomDjState(sanitizedChannel, snapshot)
                    val currentDj = _djState.value
                    val nowMs = SystemClock.elapsedRealtime()

                    if (remoteState == null) {
                        lastSyncedTrackId = ""
                        lastSyncedSeekSeq = -1L
                        lastSyncedIsPlaying = null
                        SoloMusicPlayer.stop(onlyIfRoomSynced = true)
                        if (currentDj.isBroadcasting || mixStartedGeneration != 0L || activeDjStateRef != null) {
                            stopLocalMixingOnRemoteTakeoverOrStop(preserveVolume = currentDj.musicVolume)
                        }
                        return
                    }

                    val canAcceptRemoteVolume = nowMs - lastLocalVolumeTouchMs > DJ_REMOTE_VOLUME_GUARD_MS
                    val effectiveVol = if (canAcceptRemoteVolume) remoteState.volume else currentDj.musicVolume

                    if (canAcceptRemoteVolume && currentDj.musicVolume != remoteState.volume) {
                        _djState.update { it.copy(musicVolume = remoteState.volume) }
                        SoloMusicPlayer.setVolume(remoteState.volume)
                    }

                    val estimatedPosMs = remoteState.estimatedPositionMs(serverNowMs())
                    val isNewTrack = remoteState.trackId != lastSyncedTrackId ||
                        SoloMusicPlayer.state.value.activeTrack?.id != remoteState.trackId
                    val seekChanged = remoteState.seekSeq != lastSyncedSeekSeq && remoteState.seekSeq > 0L
                    val playChanged = lastSyncedIsPlaying != remoteState.isPlaying
                    val isRemoteDj = remoteState.djUid.isNotBlank() && remoteState.djUid != myUid

                    if (isRemoteDj && (currentDj.isBroadcasting || activeDjStateRef != null)) {
                        // Cancel our onDisconnect so we never wipe another member's active track.
                        activeDjStateRef?.let { owned ->
                            runCatching { owned.onDisconnect().cancel() }
                        }
                        activeDjStateRef = null
                    }

                    // Ensure every active member plays the synced track directly in HQ stereo!
                    if (isNewTrack && remoteState.streamUrl.isNotBlank()) {
                        lastSyncedTrackId = remoteState.trackId
                        lastSyncedSeekSeq = remoteState.seekSeq
                        lastSyncedIsPlaying = remoteState.isPlaying
                        val trackObj = remoteState.toDjTrack()
                        synchronized(engineLock) {
                            runCatching { rtcEngine?.stopAudioMixing() }
                        }
                        _djState.update {
                            it.copy(
                                activeTrack = trackObj,
                                activeChannelId = sanitizedChannel,
                                status = if (remoteState.isPlaying) DjPlaybackStatus.BUFFERING else DjPlaybackStatus.PAUSED,
                                musicVolume = effectiveVol,
                                errorMessage = null
                            )
                        }
                        SoloMusicPlayer.playSyncedRoomTrack(
                            track = trackObj,
                            startPositionMs = estimatedPosMs,
                            shouldPlay = remoteState.isPlaying,
                            volumePercent = effectiveVol,
                            onStatusChanged = { status, _, errorMsg ->
                                _djState.update { it.copy(status = status, errorMessage = errorMsg) }
                            }
                        )
                    } else if (!isNewTrack && (seekChanged || playChanged || canAcceptRemoteVolume)) {
                        lastSyncedSeekSeq = remoteState.seekSeq
                        lastSyncedIsPlaying = remoteState.isPlaying
                        SoloMusicPlayer.applyRemoteRoomSync(
                            trackId = remoteState.trackId,
                            targetPositionMs = estimatedPosMs,
                            shouldPlay = remoteState.isPlaying,
                            volumePercent = effectiveVol,
                            forceSeek = seekChanged
                        )
                        if (playChanged) {
                            _djState.update {
                                it.copy(status = if (remoteState.isPlaying) DjPlaybackStatus.PLAYING else DjPlaybackStatus.PAUSED)
                            }
                        }
                    }

                    synchronized(engineLock) {
                        if (mixStartedGeneration != 0L) {
                            rtcEngine?.let { applyMixingVolumeLocked(it, effectiveVol) }
                        }
                    }
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "voiceDjState observer[$sanitizedChannel] cancelled: ${error.message}")
                }
            }
            activeDjObserverRef = ref
            activeDjObserverListener = listener
            ref.addValueEventListener(listener)
        }.onFailure { err ->
            Log.w(TAG, "Failed to attach voiceDjState observer for $sanitizedChannel", err)
        }
    }

    private fun detachDjStateObserver() {
        val ref = activeDjObserverRef
        val listener = activeDjObserverListener
        activeDjObserverRef = null
        activeDjObserverListener = null
        if (ref != null && listener != null) {
            runCatching { ref.removeEventListener(listener) }
        }
    }

    private fun stopLocalMixingOnRemoteTakeoverOrStop(preserveVolume: Int) {
        djPlaybackGeneration.incrementAndGet()
        mixStartedGeneration = 0L
        activeDjMixSource = ""
        val ownedRef = activeDjStateRef
        activeDjStateRef = null
        if (ownedRef != null) {
            runCatching { ownedRef.onDisconnect().cancel() }
        }
        synchronized(engineLock) {
            runCatching { rtcEngine?.stopAudioMixing() }
        }
        _djState.value = LocalDjControlState(
            musicVolume = preserveVolume.coerceIn(0, 100),
            localMuted = _djState.value.localMuted
        )
    }

    private fun publishDjStateToRtdb(
        sanitizedChannel: String,
        track: DjTrack,
        djUid: String,
        djUsername: String,
        isPlaying: Boolean,
        isBuffering: Boolean,
        volume: Int,
        durationMs: Long,
        positionMs: Long,
        seekSeq: Long
    ) {
        if (activeDjStateRef != null && activeDjStateRef?.key != sanitizedChannel) {
            clearDjStateFromRtdb()
        }
        runCatching {
            val ref = FirebaseProvider.rtdb()
                .getReference(VOICE_DJ_STATE_ROOT)
                .child(sanitizedChannel)
            activeDjStateRef = ref
            ref.onDisconnect().removeValue()
            ref.setValue(
                mapOf(
                    "trackId" to track.id,
                    "trackUrl" to track.streamUrl,
                    "streamUrl" to track.streamUrl,
                    "title" to track.title,
                    "subtitle" to track.subtitle,
                    "artworkUrl" to track.artworkUrl,
                    "sourceType" to track.sourceType.wireValue,
                    "djUid" to djUid,
                    "djUsername" to djUsername,
                    "isPlaying" to isPlaying,
                    "isBuffering" to isBuffering,
                    "durationMs" to durationMs.coerceAtLeast(0L),
                    "positionMs" to positionMs.coerceAtLeast(0L),
                    "positionUpdatedAt" to ServerValue.TIMESTAMP,
                    "seekSeq" to seekSeq,
                    "volume" to (volume.coerceIn(0, 100) / 100f),
                    "volumeUpdatedBy" to djUsername,
                    "volumeUpdatedAt" to ServerValue.TIMESTAMP,
                    "updatedByUid" to djUid,
                    "updatedByName" to djUsername,
                    "isRoomSynced" to true,
                    "fileExtension" to track.fileExtension.ifBlank { "mp3" },
                    "storageProvider" to track.storageProvider,
                    "storagePath" to track.storagePath,
                    "updatedAt" to ServerValue.TIMESTAMP
                )
            )
        }.onFailure { err ->
            Log.w(TAG, "Failed to publish RTDB voiceDjState", err)
        }
    }

    private fun updateRtdbDjPlaybackFlags(
        sanitizedChannel: String,
        isPlaying: Boolean,
        isBuffering: Boolean,
        durationMs: Long = 0L,
        positionMs: Long = -1L
    ) {
        val cleanChannel = sanitizeChannelId(sanitizedChannel)
        val updates = HashMap<String, Any>()
        updates["isPlaying"] = isPlaying
        updates["isBuffering"] = isBuffering
        updates["updatedAt"] = ServerValue.TIMESTAMP
        if (durationMs > 0L) updates["durationMs"] = durationMs
        if (positionMs >= 0L) {
            updates["positionMs"] = positionMs
            updates["positionUpdatedAt"] = ServerValue.TIMESTAMP
        }
        val voice = _state.value
        updates["updatedByUid"] = voice.localFirebaseUid.orEmpty()
        updates["updatedByName"] = activeDjUsername.ifBlank { "Member" }
        runCatching {
            FirebaseProvider.rtdb()
                .getReference(VOICE_DJ_STATE_ROOT)
                .child(cleanChannel)
                .updateChildren(updates)
        }.onFailure { err ->
            Log.w(TAG, "Failed to update RTDB voiceDjState flags", err)
        }
    }

    private fun updateRtdbDjVolume(
        sanitizedChannel: String,
        volume: Int
    ) {
        val cleanChannel = sanitizeChannelId(sanitizedChannel)
        val actorName = activeDjUsername.ifBlank { "Member" }
        runCatching {
            FirebaseProvider.rtdb()
                .getReference(VOICE_DJ_STATE_ROOT)
                .child(cleanChannel)
                .updateChildren(
                    mapOf(
                        "volume" to (volume.coerceIn(0, 100) / 100f),
                        "volumeUpdatedBy" to actorName,
                        "volumeUpdatedAt" to ServerValue.TIMESTAMP,
                        "updatedAt" to ServerValue.TIMESTAMP
                    )
                )
        }.onFailure { err ->
            Log.w(TAG, "Failed to update RTDB voiceDjState volume", err)
        }
    }

    private fun clearDjStateFromRtdb(channelOverride: String? = null) {
        val ref = activeDjStateRef
        activeDjStateRef = null
        if (ref != null) {
            runCatching {
                ref.onDisconnect().cancel()
                ref.removeValue()
            }
        } else if (!channelOverride.isNullOrBlank()) {
            runCatching {
                FirebaseProvider.rtdb()
                    .getReference(VOICE_DJ_STATE_ROOT)
                    .child(sanitizeChannelId(channelOverride))
                    .removeValue()
            }
        }
    }

    fun joinChannel(
        channelId: String,
        contextLabel: String,
        firebaseUid: String,
        displayName: String,
        defaultSpeaker: Boolean = true,
        startMuted: Boolean = false
    ) {
        val context = appContext
        if (context == null) {
            _state.update { it.copy(errorMessage = "Voice engine not ready yet. Please try again.") }
            return
        }

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            _state.update { it.copy(errorMessage = "Microphone permission is required for live voice.") }
            return
        }

        val appId = AgoraTokenBuilder.resolveAppId()
        val appCertificate = AgoraTokenBuilder.resolveAppCertificate()
        if (appId == null || appCertificate == null) {
            Log.e(TAG, "Agora credentials missing (${AgoraTokenBuilder.diagnosticCredentialStatus()})")
            _state.update {
                it.copy(
                    errorMessage = "Agora credentials missing (${AgoraTokenBuilder.diagnosticCredentialStatus()}). Add AGORA_APP_ID and AGORA_APP_CERTIFICATE in AI Studio Secrets and rebuild."
                )
            }
            return
        }

        val sanitizedChannel = sanitizeChannelId(channelId)
        val safeUid = firebaseUid.trim()
        if (safeUid.isBlank()) {
            _state.update { it.copy(errorMessage = "Sign in to join live voice.") }
            return
        }

        val current = _state.value
        if (current.isInVoice && current.activeChannelId == sanitizedChannel) {
            return
        }
        // Prevent rapid double-taps from triggering duplicate joinChannel calls.
        if (!joinInFlight.compareAndSet(false, true)) {
            return
        }

        try {
            if (current.isInVoice) {
                leaveChannel()
            }

            // Seamless audio coexistence: keep SoloMusicPlayer playing (Smart Auto-Ducking handles speech).
            val localAgoraUid = toAgoraUid(safeUid)
        val token = AgoraTokenBuilder.buildRtcTokenWithUid(
            appId = appId,
            appCertificate = appCertificate,
            channelName = sanitizedChannel,
            uid = localAgoraUid,
            expireSeconds = TOKEN_EXPIRE_SECONDS
        )
        if (!AgoraTokenBuilder.isValidTokenFormat(token)) {
            Log.e(TAG, "AgoraTokenBuilder failed sanity check for channel=$sanitizedChannel uid=$localAgoraUid")
            _state.update {
                it.copy(
                    errorMessage = "Could not generate valid Agora AccessToken2 (007). Check AGORA_APP_ID and AGORA_APP_CERTIFICATE format."
                )
            }
            return
        }

        synchronized(engineLock) {
            val engine = getOrCreateEngineLocked(context, appId)
            if (engine == null) {
                val detail = lastInitError?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                _state.update {
                    it.copy(
                        connectionState = VoiceConnectionState.IDLE,
                        activeChannelId = null,
                        errorMessage = "Could not initialize Agora Voice SDK on this device$detail."
                    )
                }
                return
            }

            try {
                // Phase 1-3: Configure full-band 48 kHz media pipeline, aggressive AINS,
                // natural AEC/AGC, unity gain, and headset-friendly speakerphone routing.
                configureStudioMediaAudioLocked(engine, defaultSpeaker = defaultSpeaker)
                engine.muteLocalAudioStream(startMuted)
                engine.muteAllRemoteAudioStreams(false)

                val options = ChannelMediaOptions().apply {
                    channelProfile = Constants.CHANNEL_PROFILE_LIVE_BROADCASTING
                    clientRoleType = Constants.CLIENT_ROLE_BROADCASTER
                    audienceLatencyLevel = Constants.AUDIENCE_LATENCY_LEVEL_ULTRA_LOW_LATENCY
                    autoSubscribeAudio = true
                    publishMicrophoneTrack = true
                }

                // Reset granular voice controls cleanly for the new channel session
                resetGranularVoiceState()
                userDesiredMuted = startMuted
                knownParticipantUids.add(safeUid)

                _state.value = VoiceCallUiState(
                    activeChannelId = sanitizedChannel,
                    activeContextLabel = contextLabel.trim().ifBlank { "Live Voice" },
                    localFirebaseUid = safeUid,
                    localAgoraUid = localAgoraUid,
                    connectionState = VoiceConnectionState.JOINING,
                    isMuted = startMuted,
                    isHostMutedMe = false,
                    isSpeakerOn = defaultSpeaker,
                    isDeafened = false,
                    activeAudioRoute = if (defaultSpeaker) Constants.AUDIO_ROUTE_SPEAKERPHONE else Constants.AUDIO_ROUTE_EARPIECE,
                    speakingAgoraUids = emptySet(),
                    remoteAgoraUids = emptySet(),
                    errorMessage = null
                )

                val result = engine.joinChannel(token, sanitizedChannel, localAgoraUid, options)
                if (result != 0) {
                    Log.e(TAG, "Agora joinChannel failed with code=$result for channel=$sanitizedChannel")
                    teardownAudioEngineLocked()
                    FeedbackManager.setVoiceDucking(false)
                    _state.value = VoiceCallUiState(
                        errorMessage = "Could not join voice channel (Agora code $result)."
                    )
                    return
                }

                FeedbackManager.setVoiceDucking(true)
                publishVoicePresence(
                    sanitizedChannel = sanitizedChannel,
                    firebaseUid = safeUid,
                    displayName = displayName.trim().ifBlank { "Player" },
                    agoraUid = localAgoraUid
                )
                attachVoiceControlsObserver(sanitizedChannel)
                attachDjStateObserver(sanitizedChannel)
                publishSpeakTargetsToRtdb(sanitizedChannel, safeUid, emptySet())
            } catch (err: Throwable) {
                Log.e(TAG, "Unexpected Agora joinChannel exception", err)
                teardownAudioEngineLocked()
                FeedbackManager.setVoiceDucking(false)
                detachDjStateObserver()
                detachVoiceControlsObserver()
                resetGranularVoiceState()
                clearVoicePresence()
                _state.value = VoiceCallUiState(
                    errorMessage = "Voice call error: ${err.message ?: "unknown error"}"
                )
            }
        }
        } finally {
            joinInFlight.set(false)
        }
    }

    fun toggleMute() {
        val current = _state.value
        if (!current.isInVoice) return
        // Host global mute locks the target player's mic until Host unmutes them.
        if (current.isHostMutedMe) {
            synchronized(engineLock) {
                runCatching { rtcEngine?.muteLocalAudioStream(true) }
            }
            return
        }
        val nextMuted = !current.isMuted
        userDesiredMuted = nextMuted
        synchronized(engineLock) {
            runCatching { rtcEngine?.muteLocalAudioStream(nextMuted) }
        }
        if (nextMuted) {
            _speakingAgoraUidsFlow.update { it - current.localAgoraUid }
        }
        _state.update { state ->
            state.copy(
                isMuted = nextMuted,
                speakingAgoraUids = if (nextMuted) {
                    state.speakingAgoraUids - state.localAgoraUid
                } else {
                    state.speakingAgoraUids
                }
            )
        }
    }

    fun toggleSpeaker() {
        val current = _state.value
        if (!current.isInVoice) return
        // When Bluetooth/wired headphones are attached, let Agora keep clean headset routing.
        if (current.isHeadsetOrBluetoothActive) return
        val nextSpeaker = !current.isSpeakerOn
        synchronized(engineLock) {
            runCatching { rtcEngine?.setEnableSpeakerphone(nextSpeaker) }
        }
        _state.update {
            it.copy(
                isSpeakerOn = nextSpeaker,
                activeAudioRoute = if (nextSpeaker) Constants.AUDIO_ROUTE_SPEAKERPHONE else Constants.AUDIO_ROUTE_EARPIECE
            )
        }
    }

    fun toggleDeafen() {
        val current = _state.value
        if (!current.isInVoice) return
        val nextDeafened = !current.isDeafened
        _state.update { state ->
            state.copy(
                isDeafened = nextDeafened,
                speakingAgoraUids = if (nextDeafened) {
                    state.speakingAgoraUids.filter { it == state.localAgoraUid }.toSet()
                } else {
                    state.speakingAgoraUids
                }
            )
        }
        if (nextDeafened) {
            _speakingAgoraUidsFlow.update { it.filter { id -> id == current.localAgoraUid }.toSet() }
        }
        synchronized(engineLock) {
            runCatching { rtcEngine?.muteAllRemoteAudioStreams(nextDeafened) }
            if (!nextDeafened) {
                applyEffectiveRemoteMutesLocked()
            }
        }
    }

    fun startCallRecording(context: Context): Result<String> {
        val current = _state.value
        if (!current.isInVoice) {
            return Result.failure(IllegalStateException("Join voice chat before recording."))
        }
        if (current.isRecordingCall && !current.recordingFilePath.isNullOrBlank()) {
            return Result.success(current.recordingFilePath)
        }
        val appCtx = context.applicationContext
        appContext = appCtx
        val recordingsDir = File(appCtx.filesDir, "call_recordings").apply { mkdirs() }
        val safeContext = current.activeContextLabel
            .ifBlank { current.activeChannelId.orEmpty() }
            .replace(Regex("[^a-zA-Z0-9]+"), "_")
            .trim('_')
            .take(24)
            .ifBlank { "game" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outFile = File(recordingsDir, "morgan_${safeContext}_${stamp}.aac")

        val rc = synchronized(engineLock) {
            val engine = rtcEngine ?: return@synchronized -1
            val hqConfig = AudioRecordingConfiguration().apply {
                filePath = outFile.absolutePath
                codec = true
                sampleRate = 48000
                fileRecordOption = Constants.AUDIO_FILE_RECORDING_MIXED
                quality = Constants.AUDIO_RECORDING_QUALITY_HIGH
                recordingChannel = 1
            }
            val firstTry = runCatching { engine.startAudioRecording(hqConfig) }
                .onFailure { Log.w(TAG, "48kHz startAudioRecording fallback: ${it.message}") }
                .getOrDefault(-2)
            if (firstTry == 0) {
                0
            } else {
                val fallbackConfig = AudioRecordingConfiguration().apply {
                    filePath = outFile.absolutePath
                    codec = true
                    sampleRate = 32000
                    fileRecordOption = Constants.AUDIO_FILE_RECORDING_MIXED
                    quality = Constants.AUDIO_RECORDING_QUALITY_HIGH
                    recordingChannel = 1
                }
                runCatching { engine.startAudioRecording(fallbackConfig) }
                    .onFailure { Log.e(TAG, "startAudioRecording threw", it) }
                    .getOrDefault(-2)
            }
        }

        return if (rc == 0) {
            _state.update {
                it.copy(
                    isRecordingCall = true,
                    recordingStartedAtMs = System.currentTimeMillis(),
                    recordingFilePath = outFile.absolutePath,
                    recordingError = null
                )
            }
            Result.success(outFile.absolutePath)
        } else {
            runCatching { if (outFile.exists()) outFile.delete() }
            val msg = if (rc == -1) "Voice engine not ready yet." else "Couldn't start recording (code $rc)."
            _state.update { it.copy(recordingError = msg) }
            Result.failure(IllegalStateException(msg))
        }
    }

    fun stopCallRecording(exportToMediaStore: Boolean = true): SavedCallRecording? {
        val saved = synchronized(engineLock) {
            stopCallRecordingLocked(exportToMediaStore = exportToMediaStore)
        }
        return saved
    }

    private fun stopCallRecordingLocked(exportToMediaStore: Boolean): SavedCallRecording? {
        val current = _state.value
        val activePath = current.recordingFilePath
        val startedAt = current.recordingStartedAtMs
        val contextLabel = current.activeContextLabel
        if (!current.isRecordingCall && activePath.isNullOrBlank()) return null

        runCatching { rtcEngine?.stopAudioRecording() }
            .onFailure { Log.w(TAG, "stopAudioRecording warning", it) }

        _state.update {
            it.copy(
                isRecordingCall = false,
                recordingStartedAtMs = 0L,
                recordingFilePath = null,
                recordingError = null
            )
        }

        val file = activePath?.let { File(it) } ?: return null
        val durationMs = if (startedAt > 0L) (System.currentTimeMillis() - startedAt).coerceAtLeast(0L) else 0L
        val record = SavedCallRecording(
            filePath = file.absolutePath,
            fileName = file.name,
            durationMs = durationMs,
            savedAtMs = System.currentTimeMillis(),
            contextLabel = contextLabel,
            exportedToDevice = false
        )
        _lastSavedRecording.value = record

        val ctx = appContext
        if (exportToMediaStore && ctx != null) {
            djBgScope.launch(Dispatchers.IO) {
                // Brief wait so Agora flushes the AAC trailer before copying.
                delay(250L)
                if (!file.exists() || file.length() <= 0L) return@launch
                val exported = exportRecordingToMediaStore(ctx, file)
                if (exported) {
                    _lastSavedRecording.update { existing ->
                        if (existing?.filePath == record.filePath) {
                            existing.copy(exportedToDevice = true)
                        } else {
                            existing
                        }
                    }
                }
            }
        }
        return record
    }

    private fun exportRecordingToMediaStore(context: Context, sourceFile: File): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return runCatching {
            val resolver = context.contentResolver
            val folder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "Recordings/Morgan" else "Music/Morgan"
            val mimeType = when (sourceFile.extension.lowercase()) {
                "m4a", "mp4" -> "audio/mp4"
                "wav" -> "audio/wav"
                "mp3" -> "audio/mpeg"
                "ogg" -> "audio/ogg"
                else -> "audio/aac"
            }
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, sourceFile.name)
                put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                put(MediaStore.Audio.Media.RELATIVE_PATH, folder)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                } ?: error("Could not open MediaStore audio stream")
                values.clear()
                values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                true
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        }.onFailure { err ->
            Log.w(TAG, "MediaStore recording export failed", err)
        }.getOrDefault(false)
    }

    fun clearLastSavedRecording() {
        _lastSavedRecording.value = null
    }

    fun clearRecordingError() {
        _state.update { it.copy(recordingError = null) }
    }

    fun listSavedCallRecordings(context: Context): List<File> {
        val dir = File(context.applicationContext.filesDir, "call_recordings")
        if (!dir.exists()) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && it.length() > 0L && (it.name.endsWith(".aac") || it.name.endsWith(".m4a") || it.name.endsWith(".wav")) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    @Volatile
    private var internalMuxAudioActive = false

    /**
     * Starts Agora mixed audio capture strictly for muxing into [com.example.video.LocalScreenRecorder].
     * Does not conflict with standalone audio-only call recording.
     */
    fun startInternalMixedAudioFile(outFile: File): Boolean {
        if (!_state.value.isInVoice) return false
        if (_state.value.isRecordingCall) return false
        val rc = synchronized(engineLock) {
            val engine = rtcEngine ?: return@synchronized -1
            val config = AudioRecordingConfiguration().apply {
                filePath = outFile.absolutePath
                codec = true
                sampleRate = 32000
                fileRecordOption = Constants.AUDIO_FILE_RECORDING_MIXED
                quality = Constants.AUDIO_RECORDING_QUALITY_HIGH
                recordingChannel = 1
            }
            runCatching { engine.startAudioRecording(config) }
                .onFailure { Log.w(TAG, "startInternalMixedAudioFile failed", it) }
                .getOrDefault(-2)
        }
        val ok = rc == 0
        if (ok) internalMuxAudioActive = true
        return ok
    }

    fun stopInternalMixedAudioFile() {
        if (!internalMuxAudioActive) return
        internalMuxAudioActive = false
        synchronized(engineLock) {
            runCatching { rtcEngine?.stopAudioRecording() }
                .onFailure { Log.w(TAG, "stopInternalMixedAudioFile warning", it) }
        }
    }

    fun leaveChannel() {
        djPlaybackGeneration.incrementAndGet()
        mixStartedGeneration = 0L
        activeDjMixSource = ""
        detachDjStateObserver()
        synchronized(engineLock) {
            if (_state.value.isRecordingCall || !_state.value.recordingFilePath.isNullOrBlank()) {
                stopCallRecordingLocked(exportToMediaStore = true)
            }
            teardownAudioEngineLocked()
        }
        clearDjStateFromRtdb()
        SoloMusicPlayer.stop(onlyIfRoomSynced = true)
        _djState.value = LocalDjControlState(musicVolume = _djState.value.musicVolume, localMuted = _djState.value.localMuted)
        detachVoiceControlsObserver()
        resetGranularVoiceState()
        clearVoicePresence()
        clearRoomVoiceState()
        isVideoSubsystemEnabled = false
        FeedbackManager.setVoiceDucking(false)
        stopSpeechAutoDucking()
        joinInFlight.set(false)
        _state.value = VoiceCallUiState()
        MorganMicAudit.scheduleCheck(appContext, "leave_channel")
    }

    /**
     * Joins a 1-on-1 DM voice or video call channel. Keeps voice-first semantics when [startWithVideo]
     * is false (never calls `enableVideo()` until user opts in).
     */
    fun joinDmCallChannel(
        callId: String,
        peerName: String,
        firebaseUid: String,
        displayName: String,
        startWithVideo: Boolean,
        startMuted: Boolean = false
    ) {
        val channel = sanitizeChannelId("dmcall_${callId.trim()}")
        joinChannel(
            channelId = channel,
            contextLabel = peerName.ifBlank { "Call" },
            firebaseUid = firebaseUid,
            displayName = displayName,
            defaultSpeaker = startWithVideo,
            startMuted = startMuted
        )
        if (startWithVideo) {
            djBgScope.launch {
                delay(280L)
                setLocalCameraEnabled(enabled = true, profile = VideoEncoderProfile.DM_CALL)
            }
        }
    }

    /**
     * Attaches an optional RTDB mirror at `rooms/{roomId}/voiceState/{uid}` so all game screens
     * know which seat currently has camera ON (cleaned up automatically via `onDisconnect()`).
     */
    fun bindRoomVoiceState(roomId: String?, firebaseUid: String?) {
        clearRoomVoiceState()
        val cleanRoom = roomId?.trim().orEmpty()
        val cleanUid = firebaseUid?.trim().orEmpty()
        if (cleanRoom.isBlank() || cleanUid.isBlank()) return
        runCatching {
            val ref = FirebaseProvider.rtdb()
                .getReference("rooms")
                .child(cleanRoom)
                .child("voiceState")
                .child(cleanUid)
            activeRoomVoiceStateRef = ref
            ref.onDisconnect().removeValue()
            ref.updateChildren(
                mapOf(
                    "uid" to cleanUid,
                    "agoraUid" to toAgoraUid(cleanUid),
                    "isCameraOn" to _state.value.isLocalVideoEnabled,
                    "updatedAt" to ServerValue.TIMESTAMP
                )
            )
        }
    }

    private fun clearRoomVoiceState() {
        val ref = activeRoomVoiceStateRef
        activeRoomVoiceStateRef = null
        if (ref != null) {
            runCatching {
                ref.onDisconnect().cancel()
                ref.removeValue()
            }
        }
    }

    private fun updateVideoPresenceFlag(isCameraOn: Boolean) {
        runCatching {
            activePresenceRef?.child("isCameraOn")?.setValue(isCameraOn)
        }
        runCatching {
            activeRoomVoiceStateRef?.updateChildren(
                mapOf(
                    "isCameraOn" to isCameraOn,
                    "updatedAt" to ServerValue.TIMESTAMP
                )
            )
        }
    }

    /**
     * Opt-in local camera toggle with true Camera2 hardware release on disable so Android 12+
     * green camera privacy indicator turns OFF immediately.
     */
    suspend fun setLocalCameraEnabled(
        enabled: Boolean,
        profile: VideoEncoderProfile = activeVideoProfile
    ): Boolean {
        val ctx = appContext ?: return false
        if (!_state.value.isInVoice) return false
        if (!enabled) {
            synchronized(engineLock) {
                disableLocalVideoHardwareLocked()
            }
            _state.update { it.copy(isLocalVideoEnabled = false) }
            updateVideoPresenceFlag(false)
            CameraHardwareArbiter.releaseAgoraIfOwned()
            MorganMicAudit.scheduleCheck(ctx, "camera_off")
            return true
        }
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            _state.update { it.copy(errorMessage = "Camera permission is required for video.") }
            return false
        }
        if (!CameraHardwareArbiter.tryAcquireForAgora()) {
            _state.update { it.copy(errorMessage = "Camera is in use by video note recording.") }
            return false
        }
        activeVideoProfile = profile
        synchronized(engineLock) {
            val engine = rtcEngine ?: return false
            if (!isVideoSubsystemEnabled) {
                engine.enableVideo()
                engine.enableDualStreamMode(true)
                isVideoSubsystemEnabled = true
            }
            val encoderConfig = when (profile) {
                VideoEncoderProfile.GAME_BUBBLE -> VideoEncoderConfiguration(
                    VideoEncoderConfiguration.VD_480x360,
                    VideoEncoderConfiguration.FRAME_RATE.FRAME_RATE_FPS_15,
                    VideoEncoderConfiguration.STANDARD_BITRATE,
                    VideoEncoderConfiguration.ORIENTATION_MODE.ORIENTATION_MODE_FIXED_PORTRAIT
                ).apply {
                    degradationPrefer = VideoEncoderConfiguration.DEGRADATION_PREFERENCE.MAINTAIN_BALANCED
                }
                VideoEncoderProfile.DM_CALL -> VideoEncoderConfiguration(
                    VideoEncoderConfiguration.VD_640x480,
                    VideoEncoderConfiguration.FRAME_RATE.FRAME_RATE_FPS_24,
                    VideoEncoderConfiguration.STANDARD_BITRATE,
                    VideoEncoderConfiguration.ORIENTATION_MODE.ORIENTATION_MODE_FIXED_PORTRAIT
                ).apply {
                    degradationPrefer = VideoEncoderConfiguration.DEGRADATION_PREFERENCE.MAINTAIN_BALANCED
                }
            }
            engine.setVideoEncoderConfiguration(encoderConfig)
            engine.enableLocalVideo(true)
            engine.startPreview()
            engine.muteLocalVideoStream(false)
            engine.updateChannelMediaOptions(
                ChannelMediaOptions().apply {
                    publishCameraTrack = true
                    autoSubscribeVideo = !_state.value.hideAllRemoteVideo
                }
            )
        }
        _state.update { it.copy(isLocalVideoEnabled = true, isCallPaused = false, errorMessage = null) }
        updateVideoPresenceFlag(true)
        return true
    }

    fun switchCamera() {
        if (!_state.value.isLocalVideoEnabled) return
        synchronized(engineLock) {
            runCatching { rtcEngine?.switchCamera() }
        }
        _state.update { it.copy(isFrontCamera = !it.isFrontCamera) }
    }

    fun setHideAllRemoteVideo(hide: Boolean) {
        synchronized(engineLock) {
            rtcEngine?.let { engine ->
                runCatching { engine.muteAllRemoteVideoStreams(hide) }
                runCatching {
                    engine.updateChannelMediaOptions(
                        ChannelMediaOptions().apply {
                            autoSubscribeVideo = !hide
                        }
                    )
                }
            }
        }
        _state.update { it.copy(hideAllRemoteVideo = hide) }
    }

    fun setRemoteVideoStreamType(agoraUid: Int, highQuality: Boolean) {
        if (agoraUid <= 0) return
        synchronized(engineLock) {
            val streamType = if (highQuality) Constants.VIDEO_STREAM_HIGH else Constants.VIDEO_STREAM_LOW
            runCatching { rtcEngine?.setRemoteVideoStreamType(agoraUid, streamType) }
        }
    }

    /**
     * Pauses/resumes a 1-on-1 DM call. When paused, BOTH camera AND microphone hardware are fully
     * released (`enableLocalVideo(false)` + `stopPreview()` + `enableLocalAudio(false)`) and
     * remote audio/video are muted so privacy indicators turn OFF immediately.
     */
    suspend fun setCallPaused(paused: Boolean) {
        val ctx = appContext
        if (paused) {
            synchronized(engineLock) {
                disableLocalVideoHardwareLocked()
                rtcEngine?.let { engine ->
                    runCatching { engine.muteLocalAudioStream(true) }
                    runCatching { engine.enableLocalAudio(false) }
                    runCatching { engine.muteAllRemoteAudioStreams(true) }
                    runCatching { engine.muteAllRemoteVideoStreams(true) }
                }
            }
            _state.update { it.copy(isCallPaused = true, isLocalVideoEnabled = false) }
            updateVideoPresenceFlag(false)
            CameraHardwareArbiter.releaseAgoraIfOwned()
            MorganMicAudit.scheduleCheck(ctx, "call_paused")
        } else {
            val shouldRestoreMic = !_state.value.isMuted && !_state.value.isHostMutedMe
            synchronized(engineLock) {
                rtcEngine?.let { engine ->
                    if (shouldRestoreMic) {
                        runCatching { engine.enableLocalAudio(true) }
                        runCatching { engine.muteLocalAudioStream(false) }
                    }
                    if (!_state.value.isDeafened) {
                        runCatching { engine.muteAllRemoteAudioStreams(false) }
                    }
                    if (!_state.value.hideAllRemoteVideo) {
                        runCatching { engine.muteAllRemoteVideoStreams(false) }
                    }
                }
            }
            _state.update { it.copy(isCallPaused = false) }
        }
    }

    fun bindLocalVideoView(textureView: TextureView?) {
        synchronized(engineLock) {
            val engine = rtcEngine ?: return
            if (textureView != null) {
                engine.setupLocalVideo(VideoCanvas(textureView, VideoCanvas.RENDER_MODE_HIDDEN, 0))
            } else {
                engine.setupLocalVideo(VideoCanvas(null, VideoCanvas.RENDER_MODE_HIDDEN, 0))
            }
        }
    }

    fun bindRemoteVideoView(agoraUid: Int, textureView: TextureView?) {
        if (agoraUid <= 0) return
        synchronized(engineLock) {
            val engine = rtcEngine ?: return
            engine.setupRemoteVideo(VideoCanvas(textureView, VideoCanvas.RENDER_MODE_HIDDEN, agoraUid))
        }
    }

    private fun disableLocalVideoHardwareLocked() {
        val engine = rtcEngine ?: return
        runCatching { engine.muteLocalVideoStream(true) }
        runCatching {
            engine.updateChannelMediaOptions(
                ChannelMediaOptions().apply { publishCameraTrack = false }
            )
        }
        runCatching { engine.stopPreview() }
        runCatching { engine.enableLocalVideo(false) }
    }

    private fun triggerSpeechAutoDucking() {
        activeSpeechDuckMultiplier = DJ_DUCK_FACTOR
        SoloMusicPlayer.setVoiceSpeechDucking(true)
        synchronized(engineLock) {
            if (mixStartedGeneration != 0L) {
                rtcEngine?.let { applyMixingVolumeLocked(it, _djState.value.musicVolume) }
            }
        }
        speechDuckRestoreJob?.cancel()
        speechDuckRestoreJob = djBgScope.launch {
            delay(SPEECH_DUCK_HOLD_MS)
            activeSpeechDuckMultiplier = 1.0f
            SoloMusicPlayer.setVoiceSpeechDucking(false)
            synchronized(engineLock) {
                if (mixStartedGeneration != 0L) {
                    rtcEngine?.let { applyMixingVolumeLocked(it, _djState.value.musicVolume) }
                }
            }
        }
    }

    private fun stopSpeechAutoDucking() {
        speechDuckRestoreJob?.cancel()
        speechDuckRestoreJob = null
        activeSpeechDuckMultiplier = 1.0f
        SoloMusicPlayer.setVoiceSpeechDucking(false)
        synchronized(engineLock) {
            if (mixStartedGeneration != 0L) {
                rtcEngine?.let { applyMixingVolumeLocked(it, _djState.value.musicVolume) }
            }
        }
    }

    fun leaveIfInChannel(channelId: String) {
        if (_state.value.isInChannel(channelId)) {
            leaveChannel()
        }
    }

    fun observeChannelPresence(channelId: String): Flow<List<VoiceParticipant>> = callbackFlow {
        val sanitized = sanitizeChannelId(channelId)
        val authUser = FirebaseProvider.getAuth().getOrNull()?.currentUser
        if (authUser == null) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }

        val ref = runCatching {
            FirebaseProvider.rtdb().getReference(VOICE_PRESENCE_ROOT).child(sanitized)
        }.getOrNull()

        if (ref == null) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }

        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(parseParticipants(snapshot))
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "voicePresence[$sanitized] listener cancelled: ${error.message}")
            }
        }

        ref.addValueEventListener(listener)
        awaitClose {
            runCatching { ref.removeEventListener(listener) }
        }
    }

    fun observeAllVoicePresence(): Flow<Map<String, List<VoiceParticipant>>> = callbackFlow {
        val authUser = FirebaseProvider.getAuth().getOrNull()?.currentUser
        if (authUser == null) {
            trySend(emptyMap())
            awaitClose {}
            return@callbackFlow
        }

        val ref = runCatching {
            FirebaseProvider.rtdb().getReference(VOICE_PRESENCE_ROOT)
        }.getOrNull()

        if (ref == null) {
            trySend(emptyMap())
            awaitClose {}
            return@callbackFlow
        }

        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                runCatching {
                    val byChannel = LinkedHashMap<String, List<VoiceParticipant>>()
                    for (channelSnap in snapshot.children) {
                        val key = channelSnap.key?.trim()?.takeIf { it.isNotBlank() } ?: continue
                        val list = parseParticipants(channelSnap)
                        if (list.isNotEmpty()) {
                            byChannel[key] = list
                        }
                    }
                    trySend(byChannel)
                }.onFailure { err ->
                    Log.w(TAG, "voicePresence snapshot parse error: ${err.message}")
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "voicePresence root listener cancelled: ${error.message}")
            }
        }

        ref.addValueEventListener(listener)
        awaitClose {
            runCatching { ref.removeEventListener(listener) }
        }
    }

    private fun parseParticipants(channelSnapshot: DataSnapshot): List<VoiceParticipant> {
        val list = mutableListOf<VoiceParticipant>()
        for (child in channelSnapshot.children) {
            runCatching {
                val rawUid = child.child("uid").value
                val uid = ((rawUid as? String) ?: rawUid?.toString() ?: child.key)?.trim()
                    ?.takeIf { it.isNotBlank() } ?: return@runCatching
                val rawName = child.child("displayName").value
                val name = ((rawName as? String) ?: rawName?.toString()).orEmpty()
                    .trim()
                    .ifBlank { "Player" }
                val agoraUid = (child.child("agoraUid").value as? Number)?.toInt() ?: toAgoraUid(uid)
                val joinedAt = (child.child("joinedAt").value as? Number)?.toLong() ?: 0L
                list.add(
                    VoiceParticipant(
                        uid = uid,
                        displayName = name,
                        agoraUid = agoraUid,
                        joinedAt = joinedAt
                    )
                )
            }
        }
        return list.sortedBy { it.joinedAt }
    }

    private fun publishVoicePresence(
        sanitizedChannel: String,
        firebaseUid: String,
        displayName: String,
        agoraUid: Int
    ) {
        clearVoicePresence()
        runCatching {
            val ref = FirebaseProvider.rtdb()
                .getReference(VOICE_PRESENCE_ROOT)
                .child(sanitizedChannel)
                .child(firebaseUid)
            activePresenceRef = ref
            ref.onDisconnect().removeValue()
            ref.setValue(
                mapOf(
                    "uid" to firebaseUid,
                    "displayName" to displayName,
                    "agoraUid" to agoraUid,
                    "joinedAt" to ServerValue.TIMESTAMP
                )
            )
        }.onFailure { err ->
            Log.w(TAG, "Failed to publish RTDB voice presence", err)
        }
    }

    private fun clearVoicePresence() {
        val ref = activePresenceRef
        activePresenceRef = null
        if (ref != null) {
            runCatching {
                ref.onDisconnect().cancel()
                ref.removeValue()
            }
        }
    }

    private fun renewActiveToken() {
        val current = _state.value
        val channel = current.activeChannelId ?: return
        val uid = current.localAgoraUid
        if (uid <= 0) return
        val freshToken = AgoraTokenBuilder.buildRtcTokenWithUid(
            channelName = channel,
            uid = uid,
            expireSeconds = TOKEN_EXPIRE_SECONDS
        )
        if (!AgoraTokenBuilder.isValidTokenFormat(freshToken)) {
            Log.w(TAG, "Token renewal skipped: could not build valid 007 token")
            return
        }
        synchronized(engineLock) {
            val code = runCatching { rtcEngine?.renewToken(freshToken) ?: -1 }.getOrDefault(-1)
            if (code != 0) {
                Log.w(TAG, "Agora renewToken returned code=$code")
            }
        }
    }

    /**
     * Applies Morgan's adaptive studio-grade media voice pipeline:
     * - `GAME_STREAMING` scenario keeps Android on Media Volume (`STREAM_MUSIC`) and media mic
     *   (NEVER `AudioManager.MODE_IN_COMMUNICATION`).
     * - Starts in `AUDIO_PROFILE_MUSIC_HIGH_QUALITY` (for `Auto` / `HD`) and dynamically adapts to
     *   `AUDIO_PROFILE_MUSIC_STANDARD` if any participant's network quality degrades for 4s+, then
     *   steps back up to HD after 10s of stable `EXCELLENT`/`GOOD` readings.
     * - `setAINSMode(true, AUDIO_AINS_MODE_BALANCED)` keeps built-in AEC/ANS active cleanly.
     * - Disables artificial voice beautifiers/effects, keeps unity 100/100 gain, uses balanced 250 ms
     *   speaking volume indication, and routes to Bluetooth/wired headsets automatically.
     */
    private fun configureStudioMediaAudioLocked(engine: RtcEngine, defaultSpeaker: Boolean) {
        val initialProfile = synchronized(adaptiveQualityLock) {
            toAgoraAudioProfile(adaptiveTrackerState.appliedTier)
        }
        engine.setChannelProfile(Constants.CHANNEL_PROFILE_LIVE_BROADCASTING)
        engine.setClientRole(Constants.CLIENT_ROLE_BROADCASTER)
        engine.setAudioScenario(Constants.AUDIO_SCENARIO_GAME_STREAMING)
        engine.setAudioProfile(initialProfile)
        engine.enableAudio()
        engine.enableLocalAudio(true)
        engine.setAINSMode(true, AUDIO_AINS_MODE_BALANCED)
        engine.setVoiceBeautifierPreset(Constants.VOICE_BEAUTIFIER_OFF)
        engine.setAudioEffectPreset(Constants.AUDIO_EFFECT_OFF)
        engine.adjustRecordingSignalVolume(100)
        engine.adjustPlaybackSignalVolume(100)
        engine.enableAudioVolumeIndication(250, 3, true)
        engine.setDefaultAudioRoutetoSpeakerphone(defaultSpeaker)
    }

    /**
     * Releases active microphone capture and audio session cleanly so Android's status-bar
     * microphone indicator turns off immediately upon leaving any voice room.
     */
    private fun teardownAudioEngineLocked() {
        val engine = rtcEngine ?: return
        if (isVideoSubsystemEnabled) {
            disableLocalVideoHardwareLocked()
            runCatching { engine.disableVideo() }
            isVideoSubsystemEnabled = false
        }
        runCatching { engine.stopAudioMixing() }
            .onFailure { err -> Log.w(TAG, "stopAudioMixing teardown warning", err) }
        runCatching { engine.muteLocalAudioStream(true) }
            .onFailure { err -> Log.w(TAG, "muteLocalAudioStream teardown warning", err) }
        runCatching { engine.enableLocalAudio(false) }
            .onFailure { err -> Log.w(TAG, "enableLocalAudio(false) teardown warning", err) }
        runCatching { engine.leaveChannel() }
            .onFailure { err -> Log.w(TAG, "leaveChannel warning", err) }
        runCatching { engine.disableAudio() }
            .onFailure { err -> Log.w(TAG, "disableAudio warning", err) }
    }

    private fun getOrCreateEngineLocked(context: Context, appId: String): RtcEngine? {
        rtcEngine?.let { return it }
        lastInitError = null
        return runCatching {
            val config = RtcEngineConfig().apply {
                mContext = context
                mAppId = appId
                mEventHandler = rtcEventHandler
                mChannelProfile = Constants.CHANNEL_PROFILE_LIVE_BROADCASTING
                mAudioScenario = Constants.AudioScenario.getValue(Constants.AudioScenario.GAME_STREAMING)
            }
            RtcEngine.create(config).also { engine ->
                configureStudioMediaAudioLocked(engine, defaultSpeaker = true)
                rtcEngine = engine
            }
        }.onFailure { err ->
            lastInitError = "${err.javaClass.simpleName}: ${err.message ?: "unknown"}"
            Log.e(TAG, "Failed to create Agora RtcEngine: $lastInitError", err)
        }.getOrNull()
    }

    private fun isFatalConnectionFailureReason(reason: Int): Boolean {
        return reason == Constants.CONNECTION_CHANGED_INVALID_APP_ID ||
            reason == Constants.CONNECTION_CHANGED_INVALID_CHANNEL_NAME ||
            reason == Constants.CONNECTION_CHANGED_INVALID_TOKEN ||
            reason == Constants.CONNECTION_CHANGED_TOKEN_EXPIRED ||
            reason == Constants.CONNECTION_CHANGED_BANNED_BY_SERVER ||
            reason == Constants.CONNECTION_CHANGED_REJECTED_BY_SERVER
    }

    private val rtcEventHandler = object : IRtcEngineEventHandler() {
        override fun onJoinChannelSuccess(channel: String?, uid: Int, elapsed: Int) {
            _state.update { state ->
                if (state.activeChannelId == null) state
                else state.copy(
                    connectionState = VoiceConnectionState.CONNECTED,
                    localAgoraUid = if (uid != 0) uid else state.localAgoraUid,
                    errorMessage = null
                )
            }
        }

        override fun onRejoinChannelSuccess(channel: String?, uid: Int, elapsed: Int) {
            Log.i(TAG, "Agora reconnected to channel=$channel uid=$uid")
            _state.update { state ->
                if (state.activeChannelId == null) state
                else state.copy(
                    connectionState = VoiceConnectionState.CONNECTED,
                    localAgoraUid = if (uid != 0) uid else state.localAgoraUid,
                    errorMessage = null
                )
            }
        }

        override fun onUserJoined(uid: Int, elapsed: Int) {
            _state.update { state ->
                state.copy(remoteAgoraUids = state.remoteAgoraUids + uid)
            }
            synchronized(engineLock) {
                applyEffectiveRemoteMutesLocked()
            }
        }

        override fun onUserOffline(uid: Int, reason: Int) {
            _speakingAgoraUidsFlow.update { it - uid }
            _state.update { state ->
                state.copy(
                    remoteAgoraUids = state.remoteAgoraUids - uid,
                    remoteVideoEnabledUids = state.remoteVideoEnabledUids - uid,
                    speakingAgoraUids = state.speakingAgoraUids - uid
                )
            }
            handleUserOfflineNetworkCleanup(uid)
        }

        override fun onRemoteVideoStateChanged(uid: Int, state: Int, reason: Int, elapsed: Int) {
            val active = state == Constants.REMOTE_VIDEO_STATE_STARTING ||
                state == Constants.REMOTE_VIDEO_STATE_DECODING
            val stopped = state == Constants.REMOTE_VIDEO_STATE_STOPPED ||
                state == Constants.REMOTE_VIDEO_STATE_FAILED
            if (active) {
                _state.update { it.copy(remoteVideoEnabledUids = it.remoteVideoEnabledUids + uid) }
            } else if (stopped) {
                _state.update { it.copy(remoteVideoEnabledUids = it.remoteVideoEnabledUids - uid) }
            }
        }

        override fun onNetworkQuality(uid: Int, txQuality: Int, rxQuality: Int) {
            if (uid == 0) {
                val worst = listOf(txQuality, rxQuality).filter { it in 1..6 }.maxOrNull() ?: Constants.QUALITY_UNKNOWN
                if (worst != Constants.QUALITY_UNKNOWN) {
                    _state.update { it.copy(networkQualityLevel = worst) }
                }
            }
            handleNetworkQualityUpdate(uid = uid, txQuality = txQuality, rxQuality = rxQuality)
        }

        override fun onAudioRouteChanged(routing: Int) {
            _state.update { state ->
                if (!state.isInVoice) state
                else {
                    val speakerActive = routing == Constants.AUDIO_ROUTE_SPEAKERPHONE ||
                        routing == Constants.AUDIO_ROUTE_LOUDSPEAKER
                    state.copy(
                        activeAudioRoute = routing,
                        isSpeakerOn = speakerActive
                    )
                }
            }
        }

        override fun onAudioVolumeIndication(speakers: Array<out AudioVolumeInfo>?, totalVolume: Int) {
            if (speakers == null) return
            val current = _state.value
            if (!current.isInVoice) return

            // 180ms throttle for 60fps board recomposition isolation
            val nowMs = SystemClock.elapsedRealtime()
            if (nowMs - lastSpeakingEmitMs < SPEAKING_UI_THROTTLE_MS) return
            lastSpeakingEmitMs = nowMs

            val myUid = current.localFirebaseUid
            val mutedAgoraUids = HashSet<Int>()
            for (uid in _locallyMutedUids.value) mutedAgoraUids.add(toAgoraUid(uid))
            for (uid in _hostMutedUids.value) mutedAgoraUids.add(toAgoraUid(uid))
            if (!myUid.isNullOrBlank()) {
                for ((speakerUid, targets) in _remoteSpeakTargets.value) {
                    if (targets != null && myUid !in targets) {
                        mutedAgoraUids.add(toAgoraUid(speakerUid))
                    }
                }
            }

            val activeSpeakers = HashSet<Int>()
            for (info in speakers) {
                if (info.volume > SPEAKING_VOLUME_THRESHOLD) {
                    if (info.uid == 0) {
                        if (!current.isMuted && !current.isHostMutedMe && current.localAgoraUid != 0) {
                            activeSpeakers.add(current.localAgoraUid)
                        }
                    } else if (!current.isDeafened && info.uid !in mutedAgoraUids) {
                        activeSpeakers.add(info.uid)
                    }
                }
            }
            if (activeSpeakers.isNotEmpty()) {
                triggerSpeechAutoDucking()
            }
            if (activeSpeakers != _speakingAgoraUidsFlow.value) {
                _speakingAgoraUidsFlow.value = activeSpeakers
            }
        }

        override fun onConnectionInterrupted() {
            Log.w(TAG, "Agora connection interrupted; holding voice session for automatic reconnect")
            _speakingAgoraUidsFlow.value = emptySet()
            _state.update { state ->
                if (state.activeChannelId == null) state
                else state.copy(
                    connectionState = VoiceConnectionState.RECONNECTING,
                    speakingAgoraUids = emptySet()
                )
            }
        }

        override fun onConnectionLost() {
            Log.w(TAG, "Agora connection lost on 4G/network dip; staying in RECONNECTING for seamless auto-rejoin")
            _speakingAgoraUidsFlow.value = emptySet()
            _state.update { state ->
                if (state.activeChannelId == null) state
                else state.copy(
                    connectionState = VoiceConnectionState.RECONNECTING,
                    speakingAgoraUids = emptySet()
                )
            }
        }

        override fun onConnectionStateChanged(state: Int, reason: Int) {
            when (state) {
                Constants.CONNECTION_STATE_CONNECTING -> {
                    _state.update { s ->
                        if (s.activeChannelId == null) s else s.copy(connectionState = VoiceConnectionState.JOINING)
                    }
                }
                Constants.CONNECTION_STATE_CONNECTED -> {
                    _state.update { s ->
                        if (s.activeChannelId == null) s
                        else s.copy(
                            connectionState = VoiceConnectionState.CONNECTED,
                            errorMessage = null
                        )
                    }
                    synchronized(engineLock) {
                        applyHostLocalMuteLocked()
                        applyEffectiveRemoteMutesLocked()
                    }
                }
                Constants.CONNECTION_STATE_RECONNECTING -> {
                    _speakingAgoraUidsFlow.value = emptySet()
                    _state.update { s ->
                        if (s.activeChannelId == null) s
                        else s.copy(
                            connectionState = VoiceConnectionState.RECONNECTING,
                            speakingAgoraUids = emptySet()
                        )
                    }
                }
                Constants.CONNECTION_STATE_FAILED -> {
                    if (isFatalConnectionFailureReason(reason)) {
                        djPlaybackGeneration.incrementAndGet()
                        mixStartedGeneration = 0L
                        activeDjMixSource = ""
                        detachDjStateObserver()
                        synchronized(engineLock) {
                            teardownAudioEngineLocked()
                        }
                        clearDjStateFromRtdb()
                        _djState.value = LocalDjControlState(musicVolume = _djState.value.musicVolume)
                        detachVoiceControlsObserver()
                        resetGranularVoiceState()
                        FeedbackManager.setVoiceDucking(false)
                        stopSpeechAutoDucking()
                        clearVoicePresence()
                        _state.value = VoiceCallUiState(
                            errorMessage = "Voice connection closed (reason $reason)."
                        )
                    } else {
                        // Brief 4G/network drop: keep user in room with non-blocking reconnecting status.
                        Log.w(TAG, "Transient CONNECTION_STATE_FAILED (reason=$reason); keeping RECONNECTING state")
                        _speakingAgoraUidsFlow.value = emptySet()
                        _state.update { s ->
                            if (s.activeChannelId == null) s
                            else s.copy(
                                connectionState = VoiceConnectionState.RECONNECTING,
                                speakingAgoraUids = emptySet()
                            )
                        }
                    }
                }
            }
        }

        override fun onTokenPrivilegeWillExpire(token: String?) {
            Log.i(TAG, "Agora token privilege expiring soon; renewing AccessToken2 (007)")
            renewActiveToken()
        }

        override fun onRequestToken() {
            Log.i(TAG, "Agora requested fresh token; renewing AccessToken2 (007)")
            renewActiveToken()
        }

        override fun onError(err: Int) {
            Log.e(TAG, "Agora onError code=$err")
            val reasonText = when (err) {
                Constants.ERR_INVALID_APP_ID -> "Invalid Agora App ID (code $err)."
                Constants.ERR_INVALID_TOKEN -> "Agora token rejected (code $err). Verify AGORA_APP_ID & AGORA_APP_CERTIFICATE."
                Constants.ERR_TOKEN_EXPIRED -> "Agora token expired (code $err). Rejoining..."
                else -> "Agora voice error (code $err)."
            }
            if (err == Constants.ERR_INVALID_APP_ID ||
                err == Constants.ERR_INVALID_TOKEN ||
                err == Constants.ERR_TOKEN_EXPIRED
            ) {
                djPlaybackGeneration.incrementAndGet()
                mixStartedGeneration = 0L
                activeDjMixSource = ""
                detachDjStateObserver()
                synchronized(engineLock) {
                    teardownAudioEngineLocked()
                }
                clearDjStateFromRtdb()
                SoloMusicPlayer.stop(onlyIfRoomSynced = true)
                _djState.value = LocalDjControlState(musicVolume = _djState.value.musicVolume, localMuted = _djState.value.localMuted)
                detachVoiceControlsObserver()
                resetGranularVoiceState()
                FeedbackManager.setVoiceDucking(false)
                stopSpeechAutoDucking()
                clearVoicePresence()
                _state.value = VoiceCallUiState(errorMessage = reasonText)
            } else {
                _state.update { it.copy(errorMessage = reasonText) }
            }
        }

        override fun onAudioMixingStateChanged(state: Int, reason: Int) {
            val currentDj = _djState.value
            val activeTrack = currentDj.activeTrack ?: return
            val channelId = currentDj.activeChannelId ?: _state.value.activeChannelId
            val generation = djPlaybackGeneration.get()
            if (generation == 0L || mixStartedGeneration != generation) return
            when (state) {
                Constants.AUDIO_MIXING_STATE_PLAYING -> {
                    synchronized(engineLock) {
                        rtcEngine?.let { applyMixingVolumeLocked(it, currentDj.musicVolume) }
                    }
                    _djState.update {
                        if (it.activeTrack == null) it
                        else it.copy(status = DjPlaybackStatus.PLAYING, toastMessage = null)
                    }
                    if (!channelId.isNullOrBlank()) {
                        updateRtdbDjPlaybackFlags(channelId, isPlaying = true, isBuffering = false)
                    }
                }
                Constants.AUDIO_MIXING_STATE_PAUSED -> {
                    _djState.update {
                        if (it.activeTrack == null) it
                        else it.copy(status = DjPlaybackStatus.PAUSED)
                    }
                    if (!channelId.isNullOrBlank()) {
                        updateRtdbDjPlaybackFlags(channelId, isPlaying = false, isBuffering = false)
                    }
                }
                Constants.AUDIO_MIXING_STATE_STOPPED -> {
                    // Ignore transitional STOPPED events emitted while switching immediately to a new track.
                    if (currentDj.status == DjPlaybackStatus.PLAYING || currentDj.status == DjPlaybackStatus.PAUSED) {
                        mixStartedGeneration = 0L
                        clearDjStateFromRtdb()
                        _djState.value = LocalDjControlState(musicVolume = currentDj.musicVolume)
                    }
                }
                Constants.AUDIO_MIXING_STATE_FAILED -> {
                    Log.w(TAG, "Agora audio mixing failed (reason=$reason) for ${activeTrack.title} ($activeDjMixSource)")

                    // Auto-recovery #1: If pre-resolved URL differed from original streamUrl, retry original once.
                    if (!activeDjOriginalRetryAttempted &&
                        activeTrack.streamUrl.isNotBlank() &&
                        !activeDjMixSource.equals(activeTrack.streamUrl, ignoreCase = true)
                    ) {
                        activeDjOriginalRetryAttempted = true
                        activeDjMixSource = activeTrack.streamUrl
                        val cycle = audioMixingCycleFor(activeTrack.sourceType)
                        val retryCode = startAgoraMixIfCurrent(
                            source = activeTrack.streamUrl,
                            cycle = cycle,
                            volume = currentDj.musicVolume,
                            generation = generation
                        )
                        if (retryCode == 0 || djPlaybackGeneration.get() != generation) return
                    }

                    // Auto-recovery #2: For finite MP3 tracks (Vault & Audius), download fresh copy to disk
                    // and mix locally so Agora avoids remote HTTPS/redirect/TLS failures.
                    val ctx = appContext
                    val cacheName = RoomDjRepository.cacheFileNameForTrack(activeTrack)
                    if (!activeDjRetryAttempted &&
                        cacheName.isNotBlank() &&
                        ctx != null &&
                        activeTrack.streamUrl.isNotBlank()
                    ) {
                        activeDjRetryAttempted = true
                        val failedSource = activeDjMixSource
                        djBgScope.launch {
                            if (!failedSource.startsWith("http", ignoreCase = true)) {
                                MediaFileCache.evictNamedFile(ctx, cacheName)
                            }
                            val localFile = MediaFileCache.getOrDownloadNamedFile(
                                context = ctx,
                                fileName = cacheName,
                                rawUrl = activeTrack.streamUrl
                            )
                            if (djPlaybackGeneration.get() != generation) return@launch
                            if (localFile != null && localFile.exists() && localFile.length() > 0L) {
                                activeDjMixSource = localFile.absolutePath
                                val code = startAgoraMixIfCurrent(
                                    source = localFile.absolutePath,
                                    cycle = 1,
                                    volume = _djState.value.musicVolume,
                                    generation = generation
                                )
                                if (code == 0 || djPlaybackGeneration.get() != generation) return@launch
                            }
                            if (djPlaybackGeneration.get() == generation) {
                                mixStartedGeneration = 0L
                                synchronized(engineLock) {
                                    runCatching { rtcEngine?.stopAudioMixing() }
                                }
                                clearDjStateFromRtdb()
                                _djState.value = LocalDjControlState(
                                    musicVolume = _djState.value.musicVolume,
                                    toastMessage = "$DJ_STREAM_UNAVAILABLE_MSG (reason $reason)"
                                )
                            }
                        }
                        return
                    }

                    if (djPlaybackGeneration.get() == generation) {
                        mixStartedGeneration = 0L
                        synchronized(engineLock) {
                            runCatching { rtcEngine?.stopAudioMixing() }
                        }
                        clearDjStateFromRtdb()
                        _djState.value = LocalDjControlState(
                            musicVolume = currentDj.musicVolume,
                            toastMessage = "$DJ_STREAM_UNAVAILABLE_MSG (reason $reason)"
                        )
                    }
                }
            }
        }

        override fun onLeaveChannel(stats: RtcStats?) {
            _speakingAgoraUidsFlow.value = emptySet()
            _state.update { state ->
                if (state.connectionState == VoiceConnectionState.IDLE) state
                else state.copy(
                    speakingAgoraUids = emptySet(),
                    remoteAgoraUids = emptySet()
                )
            }
        }
    }
}
