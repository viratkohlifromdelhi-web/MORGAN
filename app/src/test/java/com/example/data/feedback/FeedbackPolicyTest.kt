package com.example.data.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackPolicyTest {

    private val fullCaps = FeedbackCapabilities(
        sdkInt = 34,
        hasVibrator = true,
        hasAmplitudeControl = true,
        supportedPrimitives = setOf(1, 7) // PRIMITIVE_CLICK = 1, PRIMITIVE_TICK = 7
    )

    @Test
    fun masterCategoryRemoteOriginAndDuckingRulesApplyCleanly() {
        var nowMs = 1_000L
        val engine = FeedbackPolicyEngine(clock = MonotonicClock { nowMs * 1_000_000L })

        // Master sound off suppresses audio while leaving haptics independent
        val noSound = engine.resolve(
            event = FeedbackEvent("e1", FeedbackEventKind.UI_CONTACT),
            prefs = FeedbackPreferencesState(soundEnabled = false, hapticsEnabled = true),
            env = FeedbackEnvironment(),
            caps = fullCaps
        )
        assertFalse(noSound.audioAllowed)
        assertTrue(noSound.haptic.allow)

        nowMs += 200L
        // Master haptics off suppresses motor while keeping sound
        val noHaptics = engine.resolve(
            event = FeedbackEvent("e2", FeedbackEventKind.UI_CONTACT),
            prefs = FeedbackPreferencesState(soundEnabled = true, hapticsEnabled = false),
            env = FeedbackEnvironment(),
            caps = fullCaps
        )
        assertTrue(noHaptics.audioAllowed)
        assertFalse(noHaptics.haptic.allow)

        nowMs += 200L
        // Remote origin uses 0.45x gain & H0 haptic
        val remoteMove = engine.resolve(
            event = FeedbackEvent("e3", FeedbackEventKind.GAME_BOARD_LAND, origin = FeedbackOrigin.REMOTE),
            prefs = FeedbackPreferencesState(),
            env = FeedbackEnvironment(),
            caps = fullCaps
        )
        assertTrue(remoteMove.audioAllowed)
        assertEquals(SoftEffectId.WOOD.baseGain * 0.45f, remoteMove.gain, 1e-4f)
        assertFalse(remoteMove.haptic.allow)
        assertEquals(HapticKind.H0, remoteMove.haptic.kind)

        nowMs += 200L
        // Overlapping voice note (0.20) + live voice (board 0.20, ui 0.0): smallest duck factor wins; mic mutes previews too
        val liveVoiceUi = engine.resolve(
            event = FeedbackEvent("e4", FeedbackEventKind.UI_CONTACT),
            prefs = FeedbackPreferencesState(),
            env = FeedbackEnvironment(inLiveVoiceCall = true, isVoiceNotePlaying = true),
            caps = fullCaps
        )
        assertFalse(liveVoiceUi.audioAllowed)

        nowMs += 200L
        val micRecordingPreview = engine.resolve(
            event = FeedbackEvent("e5", FeedbackEventKind.UI_CONTACT, isPreview = true),
            prefs = FeedbackPreferencesState(),
            env = FeedbackEnvironment(isMicRecording = true),
            caps = fullCaps
        )
        assertFalse(micRecordingPreview.audioAllowed)
    }

    @Test
    fun rapidTapsAt0And20And80MsAllowTwoRoutineSoundsAndGateHapticAt85Ms() {
        var nowMs = 10_000L
        val engine = FeedbackPolicyEngine(clock = MonotonicClock { nowMs * 1_000_000L })
        val prefs = FeedbackPreferencesState()
        val env = FeedbackEnvironment()

        // Tap 1 at 0 ms: both FELT audio & H1 haptic allowed
        val d0 = engine.resolve(FeedbackEvent("t0", FeedbackEventKind.UI_CONTACT), prefs, env, fullCaps)
        assertTrue(d0.audioAllowed)
        assertTrue(d0.haptic.allow)

        // Tap 2 at 20 ms: both audio (75ms group cooldown) and haptic (85ms gate) suppressed
        nowMs += 20L
        val d20 = engine.resolve(FeedbackEvent("t20", FeedbackEventKind.UI_CONTACT), prefs, env, fullCaps)
        assertFalse(d20.audioAllowed)
        assertFalse(d20.haptic.allow)

        // Tap 3 at 80 ms: audio passes 75ms cooldown, H1 still suppressed by 85ms routine haptic gate
        nowMs += 60L
        val d80 = engine.resolve(FeedbackEvent("t80", FeedbackEventKind.UI_CONTACT), prefs, env, fullCaps)
        assertTrue("80ms tap should pass 75ms audio cooldown", d80.audioAllowed)
        assertFalse("80ms H1 should remain suppressed by 85ms gate", d80.haptic.allow)
        assertEquals(SuppressionReason.ROUTINE_HAPTIC_GATE, d80.haptic.suppressionReason)

        // Concurrent local send at 82 ms is unaffected by routine UI audio cooldown;
        // H2 (routine) stays gated until 85 ms while H3 (board impact) takes priority immediately.
        nowMs += 2L
        val sendDecision = engine.resolve(
            FeedbackEvent("s1", FeedbackEventKind.MSG_LOCAL_SEND, conversationId = "chat_1"),
            prefs,
            env,
            fullCaps
        )
        assertTrue("Send audio must never be dropped by UI cooldown", sendDecision.audioAllowed)
        assertFalse("Routine H2 at 82 ms respects 85 ms global haptic gate", sendDecision.haptic.allow)

        nowMs += 1L
        val captureDecision = engine.resolve(
            FeedbackEvent("g1", FeedbackEventKind.GAME_CAPTURE, roomId = "r1", revision = 1L),
            prefs,
            env,
            fullCaps
        )
        assertTrue("High-priority H3 capture haptic must override routine gate", captureDecision.haptic.allow)

        nowMs += 3L
        val sendAfterGate = engine.resolve(
            FeedbackEvent("s2", FeedbackEventKind.MSG_LOCAL_SEND, conversationId = "chat_1"),
            prefs,
            env,
            fullCaps
        )
        assertTrue(sendAfterGate.haptic.allow)
    }

    @Test
    fun capabilityFallbacksAndQuietWhileTypingBehaveSafely() {
        var nowMs = 5_000L
        val engine = FeedbackPolicyEngine(clock = MonotonicClock { nowMs * 1_000_000L })

        val noVibrator = engine.resolve(
            event = FeedbackEvent("v1", FeedbackEventKind.GAME_BOARD_LAND),
            prefs = FeedbackPreferencesState(),
            env = FeedbackEnvironment(),
            caps = FeedbackCapabilities(hasVibrator = false, hasAmplitudeControl = false)
        )
        assertTrue(noVibrator.audioAllowed)
        assertFalse(noVibrator.haptic.allow)
        assertEquals(SuppressionReason.NO_VIBRATOR, noVibrator.haptic.suppressionReason)

        nowMs += 200L
        val noAmpH1 = engine.resolve(
            event = FeedbackEvent("v2", FeedbackEventKind.UI_CONTACT),
            prefs = FeedbackPreferencesState(),
            env = FeedbackEnvironment(),
            caps = FeedbackCapabilities(sdkInt = 29, hasVibrator = true, hasAmplitudeControl = false)
        )
        assertFalse("H1 without amplitude control skips routine vibration", noAmpH1.haptic.allow)

        nowMs += 200L
        val incomingWhileTyping = engine.resolve(
            event = FeedbackEvent("in1", FeedbackEventKind.MSG_INCOMING, conversationId = "chat_a"),
            prefs = FeedbackPreferencesState(quietWhileTyping = true),
            env = FeedbackEnvironment(isTypingDraftNonEmpty = true, foregroundConversationId = "chat_a"),
            caps = fullCaps
        )
        assertFalse(incomingWhileTyping.audioAllowed)
        assertEquals(SuppressionReason.QUIET_WHILE_TYPING, incomingWhileTyping.suppressionReason)
    }
}
