package com.example.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import io.agora.rtc2.ChannelMediaOptions
import io.agora.rtc2.Constants
import io.agora.rtc2.IRtcEngineEventHandler
import io.agora.rtc2.RtcEngine
import io.agora.rtc2.RtcEngineConfig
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
    private const val DJ_VOLUME_RTDB_THROTTLE_MS = 120L
    private const val DJ_REMOTE_VOLUME_GUARD_MS = 650L
    private const val SPEECH_DUCK_HOLD_MS = 700L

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
            Constants.AUDIO_PROFILE_MUSIC_HIGH_QUALITY
        } else {
            Constants.AUDIO_PROFILE_MUSIC_STANDARD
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
        val cacheName = SharedMusicRepository.cacheFileName(track.id)
        val cachedFile = ctx?.let { MediaFileCache.getNamedFile(it, cacheName) }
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
     * Broadcasts an online radio station, Audius track, or cached Vault MP3 directly through the
     * active Agora voice channel (`loopback = false`) so every participant hears zero-drift audio.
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

        val volume = _djState.value.musicVolume.coerceIn(0, 100)
        val cycle = audioMixingCycleFor(track.sourceType)
        val safeDjName = djUsername.trim().ifBlank { "DJ" }
        val djUid = voice.localFirebaseUid.orEmpty()
        val rawMixSource = mixSourcePathOverride?.takeIf { it.isNotBlank() } ?: track.streamUrl.trim()
        if (rawMixSource.isBlank()) {
            _djState.update { it.copy(toastMessage = DJ_STREAM_UNAVAILABLE_MSG) }
            return
        }

        // Stop local Solo Music only when a Room DJ broadcast explicitly starts so tracks never duplicate.
        SoloMusicPlayer.stop()

        val generation = djPlaybackGeneration.incrementAndGet()
        mixStartedGeneration = 0L
        activeDjRetryAttempted = false
        activeDjOriginalRetryAttempted = false
        activeDjUsername = safeDjName

        synchronized(engineLock) {
            val engine = rtcEngine
            if (engine == null) {
                _djState.update { it.copy(toastMessage = DJ_STREAM_UNAVAILABLE_MSG) }
                return
            }
            // Stop any active stream cleanly before starting the next track.
            runCatching { engine.stopAudioMixing() }
        }

        _djState.value = LocalDjControlState(
            activeTrack = track,
            activeChannelId = channelId,
            status = DjPlaybackStatus.BUFFERING,
            musicVolume = volume,
            toastMessage = null
        )

        publishDjStateToRtdb(
            sanitizedChannel = channelId,
            track = track,
            djUid = djUid,
            djUsername = safeDjName,
            isPlaying = false,
            isBuffering = true,
            volume = volume
        )

        djBgScope.launch {
            // Wait briefly for Agora channel join to complete before calling startAudioMixing,
            // since starting audio mixing while JOINING/RECONNECTING fails silently on SDK 4.x.
            if (_state.value.connectionState == VoiceConnectionState.JOINING ||
                _state.value.connectionState == VoiceConnectionState.RECONNECTING
            ) {
                val settled = withTimeoutOrNull(6_000L) {
                    _state.first {
                        it.connectionState == VoiceConnectionState.CONNECTED || !it.isInVoice
                    }
                }
                if (djPlaybackGeneration.get() != generation) return@launch
                if (settled != null && !settled.isInVoice) return@launch
            }

            val resolvedSource = if (
                rawMixSource.startsWith("http://", ignoreCase = true) ||
                rawMixSource.startsWith("https://", ignoreCase = true)
            ) {
                RoomDjRepository.resolvePlayableStreamUrl(rawMixSource, track.sourceType)
            } else {
                rawMixSource
            }

            if (djPlaybackGeneration.get() != generation) return@launch
            activeDjMixSource = resolvedSource

            val startCode = startAgoraMixIfCurrent(
                source = resolvedSource,
                cycle = cycle,
                volume = _djState.value.musicVolume.coerceIn(0, 100),
                generation = generation
            )

            if (startCode == 0 || djPlaybackGeneration.get() != generation) return@launch

            // Automatic fallback #1: If pre-resolved URL differed from original streamUrl, retry original once.
            if (!activeDjOriginalRetryAttempted &&
                track.streamUrl.isNotBlank() &&
                !resolvedSource.equals(track.streamUrl, ignoreCase = true)
            ) {
                activeDjOriginalRetryAttempted = true
                activeDjMixSource = track.streamUrl
                val retryCode = startAgoraMixIfCurrent(
                    source = track.streamUrl,
                    cycle = cycle,
                    volume = _djState.value.musicVolume.coerceIn(0, 100),
                    generation = generation
                )
                if (retryCode == 0 || djPlaybackGeneration.get() != generation) return@launch
            }

            // Automatic fallback #2: For finite MP3 tracks (Vault & Audius), download to local disk and mix
            // directly from file — bypasses Agora native FFmpeg HTTPS/redirect/TLS 1.3 issues.
            val ctx = appContext
            val cacheName = RoomDjRepository.cacheFileNameForTrack(track)
            if (cacheName.isNotBlank() && ctx != null && track.streamUrl.isNotBlank()) {
                activeDjRetryAttempted = true
                if (!resolvedSource.startsWith("http", ignoreCase = true)) {
                    MediaFileCache.evictNamedFile(ctx, cacheName)
                }
                val localFile = MediaFileCache.getOrDownloadNamedFile(
                    context = ctx,
                    fileName = cacheName,
                    rawUrl = track.streamUrl
                )
                if (djPlaybackGeneration.get() != generation) return@launch
                if (localFile != null && localFile.exists() && localFile.length() > 0L) {
                    activeDjMixSource = localFile.absolutePath
                    val localCode = startAgoraMixIfCurrent(
                        source = localFile.absolutePath,
                        cycle = 1,
                        volume = _djState.value.musicVolume.coerceIn(0, 100),
                        generation = generation
                    )
                    if (localCode == 0 || djPlaybackGeneration.get() != generation) return@launch
                }
            }

            Log.w(TAG, "Agora startAudioMixing failed with code=$startCode for ${track.title} ($resolvedSource)")
            synchronized(engineLock) {
                runCatching { rtcEngine?.stopAudioMixing() }
            }
            if (djPlaybackGeneration.get() == generation) {
                mixStartedGeneration = 0L
                clearDjStateFromRtdb()
                _djState.value = LocalDjControlState(
                    musicVolume = _djState.value.musicVolume,
                    toastMessage = "$DJ_STREAM_UNAVAILABLE_MSG (code $startCode)"
                )
            }
        }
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
        val clamped = volume.coerceIn(0, 100)
        runCatching { engine.adjustAudioMixingVolume(clamped) }
        runCatching { engine.adjustAudioMixingPlayoutVolume(clamped) }
        runCatching { engine.adjustAudioMixingPublishVolume(clamped) }
    }

    fun togglePauseResume() {
        val currentDj = _djState.value
        val track = currentDj.activeTrack ?: return
        val channelId = currentDj.activeChannelId ?: _state.value.activeChannelId ?: return
        when (currentDj.status) {
            DjPlaybackStatus.PLAYING -> {
                synchronized(engineLock) {
                    runCatching { rtcEngine?.pauseAudioMixing() }
                }
                _djState.update { it.copy(status = DjPlaybackStatus.PAUSED) }
                updateRtdbDjPlaybackFlags(channelId, isPlaying = false, isBuffering = false)
            }
            DjPlaybackStatus.PAUSED -> {
                synchronized(engineLock) {
                    val engine = rtcEngine
                    if (engine != null) {
                        runCatching {
                            engine.resumeAudioMixing()
                            applyMixingVolumeLocked(engine, currentDj.musicVolume)
                        }
                    }
                }
                _djState.update { it.copy(status = DjPlaybackStatus.PLAYING) }
                updateRtdbDjPlaybackFlags(channelId, isPlaying = true, isBuffering = false)
            }
            else -> {
                // If user taps play on a failed/idle state with a loaded track, re-trigger play.
                if (currentDj.status == DjPlaybackStatus.FAILED) {
                    playTrack(track, djUsername = activeDjUsername)
                }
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
        updateRtdbDjPlaybackFlags(
            sanitizedChannel = channelId,
            isPlaying = !roomDjState.isPlaying,
            isBuffering = false
        )
    }

    fun stopDj() {
        djPlaybackGeneration.incrementAndGet()
        mixStartedGeneration = 0L
        activeDjMixSource = ""
        val currentVolume = _djState.value.musicVolume
        val activeChannel = _djState.value.activeChannelId ?: _state.value.activeChannelId
        synchronized(engineLock) {
            runCatching { rtcEngine?.stopAudioMixing() }
        }
        clearDjStateFromRtdb(channelOverride = activeChannel)
        _djState.value = LocalDjControlState(musicVolume = currentVolume)
    }

    /**
     * Collaborative Volume control usable by ANY room member in the active voice channel.
     */
    fun setMusicVolume(volume: Int, forceRtdbSync: Boolean = false) {
        val clamped = volume.coerceIn(0, 100)
        lastLocalVolumeTouchMs = SystemClock.elapsedRealtime()
        _djState.update { it.copy(musicVolume = clamped) }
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
            if (forceRtdbSync || (delta >= 4 && nowMs - lastRtdbVolumeSentMs >= DJ_VOLUME_RTDB_THROTTLE_MS)) {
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
            RoomDjState(
                channelId = sanitizedChannel,
                trackId = (snapshot.child("trackId").value as? String)?.trim().orEmpty(),
                title = title,
                subtitle = (snapshot.child("subtitle").value as? String)?.trim().orEmpty(),
                artworkUrl = (snapshot.child("artworkUrl").value as? String)?.trim().orEmpty(),
                streamUrl = (snapshot.child("streamUrl").value as? String)?.trim().orEmpty(),
                sourceType = DjSourceType.fromWire(snapshot.child("sourceType").value as? String),
                djUid = (snapshot.child("djUid").value as? String)?.trim().orEmpty(),
                djUsername = (snapshot.child("djUsername").value as? String)?.trim().orEmpty(),
                isPlaying = snapshot.child("isPlaying").value as? Boolean ?: false,
                isBuffering = snapshot.child("isBuffering").value as? Boolean ?: false,
                volume = ((snapshot.child("volume").value as? Number)?.toInt() ?: DEFAULT_DJ_VOLUME).coerceIn(0, 100),
                updatedAt = (snapshot.child("updatedAt").value as? Number)?.toLong() ?: 0L
            )
        }.getOrNull()
    }

    private fun attachDjStateObserver(sanitizedChannel: String) {
        detachDjStateObserver()
        val authUser = FirebaseProvider.getAuth().getOrNull()?.currentUser ?: return
        val myUid = authUser.uid.trim()
        if (myUid.isBlank()) return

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
                        // Room DJ stopped by any member: abort local mixing cleanly.
                        if (currentDj.isBroadcasting || mixStartedGeneration != 0L || activeDjStateRef != null) {
                            stopLocalMixingOnRemoteTakeoverOrStop(preserveVolume = currentDj.musicVolume)
                        }
                        return
                    }

                    val remoteUid = remoteState.djUid.trim()
                    if (remoteUid.isNotBlank() && remoteUid != myUid) {
                        // Another room member took over DJ: yield immediately so two songs NEVER overlap.
                        if (remoteState.isPlaying) {
                            SoloMusicPlayer.stop()
                        }
                        if (currentDj.isBroadcasting || mixStartedGeneration != 0L || activeDjStateRef != null) {
                            stopLocalMixingOnRemoteTakeoverOrStop(preserveVolume = remoteState.volume)
                        } else if (nowMs - lastLocalVolumeTouchMs > DJ_REMOTE_VOLUME_GUARD_MS &&
                            currentDj.musicVolume != remoteState.volume
                        ) {
                            _djState.update { it.copy(musicVolume = remoteState.volume) }
                        }
                        return
                    }

                    if (remoteUid == myUid && currentDj.isBroadcasting) {
                        // React to remote Play/Pause/Volume changes pushed by any room member.
                        if (!remoteState.isBuffering) {
                            if (!remoteState.isPlaying && currentDj.status == DjPlaybackStatus.PLAYING) {
                                synchronized(engineLock) {
                                    runCatching { rtcEngine?.pauseAudioMixing() }
                                }
                                _djState.update { it.copy(status = DjPlaybackStatus.PAUSED) }
                            } else if (remoteState.isPlaying && currentDj.status == DjPlaybackStatus.PAUSED) {
                                val targetVol = remoteState.volume
                                synchronized(engineLock) {
                                    rtcEngine?.let { engine ->
                                        runCatching {
                                            engine.resumeAudioMixing()
                                            applyMixingVolumeLocked(engine, targetVol)
                                        }
                                    }
                                }
                                _djState.update { it.copy(status = DjPlaybackStatus.PLAYING, musicVolume = targetVol) }
                            }
                        }

                        if (nowMs - lastLocalVolumeTouchMs > DJ_REMOTE_VOLUME_GUARD_MS &&
                            remoteState.volume != currentDj.musicVolume
                        ) {
                            val clamped = remoteState.volume.coerceIn(0, 100)
                            _djState.update { it.copy(musicVolume = clamped) }
                            synchronized(engineLock) {
                                rtcEngine?.let { applyMixingVolumeLocked(it, clamped) }
                            }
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
            // Cancel onDisconnect ONLY; never delete another DJ's RTDB node!
            runCatching { ownedRef.onDisconnect().cancel() }
        }
        synchronized(engineLock) {
            runCatching { rtcEngine?.stopAudioMixing() }
        }
        _djState.value = LocalDjControlState(musicVolume = preserveVolume.coerceIn(0, 100))
    }

    private fun publishDjStateToRtdb(
        sanitizedChannel: String,
        track: DjTrack,
        djUid: String,
        djUsername: String,
        isPlaying: Boolean,
        isBuffering: Boolean,
        volume: Int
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
                    "title" to track.title,
                    "subtitle" to track.subtitle,
                    "artworkUrl" to track.artworkUrl,
                    "streamUrl" to track.streamUrl,
                    "sourceType" to track.sourceType.wireValue,
                    "djUid" to djUid,
                    "djUsername" to djUsername,
                    "isPlaying" to isPlaying,
                    "isBuffering" to isBuffering,
                    "volume" to volume.coerceIn(0, 100),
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
        isBuffering: Boolean
    ) {
        val cleanChannel = sanitizeChannelId(sanitizedChannel)
        runCatching {
            FirebaseProvider.rtdb()
                .getReference(VOICE_DJ_STATE_ROOT)
                .child(cleanChannel)
                .updateChildren(
                    mapOf(
                        "isPlaying" to isPlaying,
                        "isBuffering" to isBuffering,
                        "updatedAt" to ServerValue.TIMESTAMP
                    )
                )
        }.onFailure { err ->
            Log.w(TAG, "Failed to update RTDB voiceDjState flags", err)
        }
    }

    private fun updateRtdbDjVolume(
        sanitizedChannel: String,
        volume: Int
    ) {
        val cleanChannel = sanitizeChannelId(sanitizedChannel)
        runCatching {
            FirebaseProvider.rtdb()
                .getReference(VOICE_DJ_STATE_ROOT)
                .child(cleanChannel)
                .updateChildren(
                    mapOf(
                        "volume" to volume.coerceIn(0, 100),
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
        defaultSpeaker: Boolean = true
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
                engine.muteLocalAudioStream(false)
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
                knownParticipantUids.add(safeUid)

                _state.value = VoiceCallUiState(
                    activeChannelId = sanitizedChannel,
                    activeContextLabel = contextLabel.trim().ifBlank { "Live Voice" },
                    localFirebaseUid = safeUid,
                    localAgoraUid = localAgoraUid,
                    connectionState = VoiceConnectionState.JOINING,
                    isMuted = false,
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

    fun leaveChannel() {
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
        clearVoicePresence()
        FeedbackManager.setVoiceDucking(false)
        stopSpeechAutoDucking()
        joinInFlight.set(false)
        _state.value = VoiceCallUiState()
    }

    private fun triggerSpeechAutoDucking() {
        SoloMusicPlayer.setVoiceSpeechDucking(true)
        speechDuckRestoreJob?.cancel()
        speechDuckRestoreJob = djBgScope.launch {
            delay(SPEECH_DUCK_HOLD_MS)
            SoloMusicPlayer.setVoiceSpeechDucking(false)
        }
    }

    private fun stopSpeechAutoDucking() {
        speechDuckRestoreJob?.cancel()
        speechDuckRestoreJob = null
        SoloMusicPlayer.setVoiceSpeechDucking(false)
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
                    speakingAgoraUids = state.speakingAgoraUids - uid
                )
            }
            handleUserOfflineNetworkCleanup(uid)
        }

        override fun onNetworkQuality(uid: Int, txQuality: Int, rxQuality: Int) {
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
                _djState.value = LocalDjControlState(musicVolume = _djState.value.musicVolume)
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
