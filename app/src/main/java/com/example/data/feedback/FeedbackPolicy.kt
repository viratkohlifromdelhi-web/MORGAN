package com.example.data.feedback

import kotlin.math.min
import kotlin.math.roundToInt

enum class ReduceMotionPreference {
    FOLLOW_SYSTEM,
    REDUCE;

    companion object {
        fun fromStored(raw: String?): ReduceMotionPreference =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: FOLLOW_SYSTEM
    }
}

data class FeedbackPreferencesState(
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val uiLevel: FeedbackLevel = FeedbackLevel.SOFT,
    val messageLevel: FeedbackLevel = FeedbackLevel.SOFT,
    val gameLevel: FeedbackLevel = FeedbackLevel.SOFT,
    val soundboardEnabled: Boolean = true,
    val soundboardVolumeCap: Float = 1.0f,
    val hapticStrength: HapticStrength = HapticStrength.GENTLE,
    val reduceMotionOverride: ReduceMotionPreference = ReduceMotionPreference.FOLLOW_SYSTEM,
    val quietWhileTyping: Boolean = true
) {
    fun levelFor(category: FeedbackCategory): FeedbackLevel = when (category) {
        FeedbackCategory.UI_TAP -> uiLevel
        FeedbackCategory.MESSAGE -> messageLevel
        FeedbackCategory.GAME -> gameLevel
        FeedbackCategory.SOUNDBOARD -> if (soundboardEnabled) FeedbackLevel.SOFT else FeedbackLevel.OFF
    }

    fun withGentleDefaultsPreservingMasters(): FeedbackPreferencesState = copy(
        uiLevel = FeedbackLevel.SOFT,
        messageLevel = FeedbackLevel.SOFT,
        gameLevel = FeedbackLevel.SOFT,
        soundboardEnabled = true,
        soundboardVolumeCap = 1.0f,
        hapticStrength = HapticStrength.GENTLE,
        reduceMotionOverride = ReduceMotionPreference.FOLLOW_SYSTEM,
        quietWhileTyping = true
    )
}

data class FeedbackEnvironment(
    val inLiveVoiceCall: Boolean = false,
    val isMicRecording: Boolean = false,
    val isVoiceNotePlaying: Boolean = false,
    val isTypingDraftNonEmpty: Boolean = false,
    val foregroundConversationId: String? = null,
    val systemTouchHapticsEnabled: Boolean = true
)

data class FeedbackCapabilities(
    val sdkInt: Int = 34,
    val hasVibrator: Boolean = true,
    val hasAmplitudeControl: Boolean = true,
    val supportedPrimitives: Set<Int> = emptySet()
)

data class HapticDecision(
    val allow: Boolean,
    val kind: HapticKind,
    val primitiveScale: Float = 0f,
    val durationMs: Long = 0L,
    val amplitude: Int = 0,
    val useFrameworkFallbackOnly: Boolean = false,
    val suppressionReason: SuppressionReason = SuppressionReason.NONE
)

data class FeedbackDecision(
    val audioAllowed: Boolean,
    val soundEffect: SoftEffectId?,
    val gain: Float,
    val haptic: HapticDecision,
    val suppressionReason: SuppressionReason = SuppressionReason.NONE
)

fun interface MonotonicClock {
    fun nowNanos(): Long
}

class FeedbackPolicyEngine(
    private val clock: MonotonicClock = MonotonicClock { System.nanoTime() },
    private val maxRecentEvents: Int = 128,
    private val recentExpiryMs: Long = 5_000L,
    private val routineHapticGateMs: Long = 85L
) {
    private val recentIds = LinkedHashMap<String, Long>(maxRecentEvents, 0.75f, false)
    private val roomRevisions = HashMap<String, Long>()
    private val groupCooldowns = HashMap<CooldownGroup, Long>()
    private val incomingConversationCooldowns = HashMap<String, Long>()
    private var lastRoutineHapticMs: Long = Long.MIN_VALUE / 4

    fun nowMs(): Long = clock.nowNanos() / 1_000_000L

    fun initializeRoomRevision(roomId: String, revision: Long) {
        val current = roomRevisions[roomId]
        if (current == null || revision > current) {
            roomRevisions[roomId] = revision
        }
    }

    fun resetRoomRevision(roomId: String) {
        roomRevisions.remove(roomId)
    }

    fun markIfNew(event: FeedbackEvent, nowMs: Long = nowMs()): SuppressionReason {
        if (!event.isPreview && event.roomId != null && event.revision != null) {
            val prevRev = roomRevisions[event.roomId]
            if (prevRev != null && event.revision <= prevRev) {
                return SuppressionReason.STALE_ROOM_REVISION
            }
            roomRevisions[event.roomId] = event.revision
        }

        if (event.id.isNotEmpty()) {
            val expiredBefore = nowMs - recentExpiryMs
            val iter = recentIds.entries.iterator()
            while (iter.hasNext()) {
                val entry = iter.next()
                if (entry.value < expiredBefore) {
                    iter.remove()
                } else {
                    break
                }
            }
            val dedupKey = "${event.kind.name}:${event.id}"
            val existingAt = recentIds[dedupKey]
            if (existingAt != null && nowMs - existingAt < recentExpiryMs) {
                return SuppressionReason.DUPLICATE_EVENT
            }
            if (recentIds.size >= maxRecentEvents) {
                val oldest = recentIds.entries.firstOrNull()?.key
                if (oldest != null) recentIds.remove(oldest)
            }
            recentIds[dedupKey] = nowMs
        }
        return SuppressionReason.NONE
    }

    fun resolve(
        event: FeedbackEvent,
        prefs: FeedbackPreferencesState,
        env: FeedbackEnvironment,
        caps: FeedbackCapabilities,
        nowMs: Long = nowMs()
    ): FeedbackDecision {
        val dedupStatus = markIfNew(event, nowMs)
        if (dedupStatus != SuppressionReason.NONE) {
            return FeedbackDecision(
                audioAllowed = false,
                soundEffect = null,
                gain = 0f,
                haptic = HapticDecision(allow = false, kind = HapticKind.H0, suppressionReason = dedupStatus),
                suppressionReason = dedupStatus
            )
        }

        val kind = event.kind
        val group = kind.cooldownGroup

        var audioAllowed = true
        var audioSuppression = SuppressionReason.NONE
        val effect = kind.sound
        var gain = 0f

        if (effect == null) {
            audioAllowed = false
        } else if (!prefs.soundEnabled) {
            audioAllowed = false
            audioSuppression = SuppressionReason.SOUND_DISABLED
        } else {
            val categoryLevel = prefs.levelFor(kind.category).multiplierFor(kind.category)
            if (categoryLevel <= 0f) {
                audioAllowed = false
                audioSuppression = SuppressionReason.CATEGORY_OFF
            } else if (env.isMicRecording) {
                // Recording mutes all app-generated effects including previews.
                audioAllowed = false
                audioSuppression = SuppressionReason.MIC_RECORDING_ACTIVE
            } else if (!event.isPreview &&
                kind == FeedbackEventKind.MSG_INCOMING &&
                prefs.quietWhileTyping &&
                env.isTypingDraftNonEmpty
            ) {
                audioAllowed = false
                audioSuppression = SuppressionReason.QUIET_WHILE_TYPING
            } else {
                val originFactor = if (event.origin == FeedbackOrigin.REMOTE) 0.45f else 1.0f
                val duckFactor = computeDuckFactor(kind.category, env)
                if (duckFactor <= 0f) {
                    audioAllowed = false
                    audioSuppression = SuppressionReason.LIVE_VOICE_DUCKED_TO_ZERO
                } else if (!event.isPreview && isInAudioCooldown(event, group, nowMs)) {
                    audioAllowed = false
                    audioSuppression = SuppressionReason.COOLDOWN_GROUP
                } else {
                    gain = (effect.baseGain * categoryLevel * originFactor * duckFactor).coerceIn(0f, 1f)
                    if (gain <= 0f) {
                        audioAllowed = false
                    } else if (!event.isPreview) {
                        recordAudioCooldown(event, group, nowMs)
                    }
                }
            }
        }

        val effectiveHapticKind = if (event.origin == FeedbackOrigin.REMOTE) HapticKind.H0 else kind.haptic
        val hapticDecision = resolveHaptic(
            kind = effectiveHapticKind,
            isPreview = event.isPreview,
            prefs = prefs,
            env = env,
            caps = caps,
            nowMs = nowMs
        )

        val topSuppression = when {
            audioAllowed || hapticDecision.allow -> SuppressionReason.NONE
            audioSuppression != SuppressionReason.NONE -> audioSuppression
            else -> hapticDecision.suppressionReason
        }

        return FeedbackDecision(
            audioAllowed = audioAllowed,
            soundEffect = if (audioAllowed) effect else null,
            gain = gain,
            haptic = hapticDecision,
            suppressionReason = topSuppression
        )
    }

    private fun computeDuckFactor(category: FeedbackCategory, env: FeedbackEnvironment): Float {
        if (env.isMicRecording) return 0f
        var duck = 1.0f
        if (env.inLiveVoiceCall) {
            val callDuck = when (category) {
                FeedbackCategory.UI_TAP, FeedbackCategory.MESSAGE -> 0f
                FeedbackCategory.GAME -> 0.20f
                FeedbackCategory.SOUNDBOARD -> 0.20f
            }
            duck = min(duck, callDuck)
        }
        if (env.isVoiceNotePlaying) {
            val noteDuck = when (category) {
                FeedbackCategory.UI_TAP, FeedbackCategory.MESSAGE -> 0.20f
                FeedbackCategory.GAME, FeedbackCategory.SOUNDBOARD -> 1.0f
            }
            duck = min(duck, noteDuck)
        }
        return duck
    }

    private fun isInAudioCooldown(event: FeedbackEvent, group: CooldownGroup, nowMs: Long): Boolean {
        val lastAt = if (group == CooldownGroup.INCOMING && !event.conversationId.isNullOrBlank()) {
            incomingConversationCooldowns[event.conversationId]
        } else {
            groupCooldowns[group]
        }
        return lastAt != null && nowMs - lastAt < group.minIntervalMs
    }

    private fun recordAudioCooldown(event: FeedbackEvent, group: CooldownGroup, nowMs: Long) {
        if (group == CooldownGroup.INCOMING && !event.conversationId.isNullOrBlank()) {
            incomingConversationCooldowns[event.conversationId] = nowMs
        } else {
            groupCooldowns[group] = nowMs
        }
    }

    private fun resolveHaptic(
        kind: HapticKind,
        isPreview: Boolean,
        prefs: FeedbackPreferencesState,
        env: FeedbackEnvironment,
        caps: FeedbackCapabilities,
        nowMs: Long
    ): HapticDecision {
        if (kind == HapticKind.H0) {
            return HapticDecision(allow = false, kind = kind, suppressionReason = SuppressionReason.NONE)
        }
        if (!prefs.hapticsEnabled || !env.systemTouchHapticsEnabled) {
            return HapticDecision(allow = false, kind = kind, suppressionReason = SuppressionReason.HAPTICS_DISABLED)
        }
        if (env.isMicRecording) {
            return HapticDecision(allow = false, kind = kind, suppressionReason = SuppressionReason.MIC_RECORDING_ACTIVE)
        }
        if (!caps.hasVibrator) {
            return HapticDecision(allow = false, kind = kind, suppressionReason = SuppressionReason.NO_VIBRATOR)
        }
        if (!isPreview && kind.isRoutine && nowMs - lastRoutineHapticMs < routineHapticGateMs) {
            return HapticDecision(allow = false, kind = kind, suppressionReason = SuppressionReason.ROUTINE_HAPTIC_GATE)
        }

        val mult = prefs.hapticStrength.multiplier
        val primitiveScale = (kind.primitiveScaleAtGentle * mult).coerceIn(0.01f, 0.50f)
        val fallbackAmp = (kind.fallbackAmplitudeAtGentle * mult).roundToInt().coerceIn(1, 90)
        val durationMs = kind.fallbackDurationMs

        if (!caps.hasAmplitudeControl) {
            // Section 5: without amplitude control, H1 skips routine vibration; H2..H5 use framework or skip.
            if (kind == HapticKind.H1) {
                return HapticDecision(
                    allow = false,
                    kind = kind,
                    suppressionReason = SuppressionReason.NO_AMPLITUDE_CONTROL
                )
            }
            if (!isPreview && kind.isRoutine) lastRoutineHapticMs = nowMs
            return HapticDecision(
                allow = true,
                kind = kind,
                primitiveScale = primitiveScale,
                durationMs = durationMs,
                amplitude = fallbackAmp,
                useFrameworkFallbackOnly = true
            )
        }

        if (!isPreview && kind.isRoutine) {
            lastRoutineHapticMs = nowMs
        }
        return HapticDecision(
            allow = true,
            kind = kind,
            primitiveScale = primitiveScale,
            durationMs = durationMs,
            amplitude = fallbackAmp,
            useFrameworkFallbackOnly = false
        )
    }

    fun clear() {
        recentIds.clear()
        roomRevisions.clear()
        groupCooldowns.clear()
        incomingConversationCooldowns.clear()
        lastRoutineHapticMs = Long.MIN_VALUE / 4
    }
}
