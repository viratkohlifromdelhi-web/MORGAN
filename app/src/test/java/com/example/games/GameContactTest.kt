package com.example.games

import com.example.data.feedback.FeedbackCapabilities
import com.example.data.feedback.FeedbackEnvironment
import com.example.data.feedback.FeedbackEvent
import com.example.data.feedback.FeedbackEventKind
import com.example.data.feedback.FeedbackOrigin
import com.example.data.feedback.FeedbackPolicyEngine
import com.example.data.feedback.FeedbackPreferencesState
import com.example.data.feedback.HapticKind
import com.example.data.feedback.MonotonicClock
import com.example.data.feedback.SoftEffectId
import com.example.data.feedback.SuppressionReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameContactTest {

    @Test
    fun precedenceOrdersTerminalCheckCaptureHomeSpecialRoutineAndGrainCorrectly() {
        val win = resolveGameContactPrecedence(
            isTerminalWin = true,
            isLocalCheck = true,
            isCapture = true,
            isHomeReached = true,
            isSpecialLanding = true,
            isRoutineLanding = true
        )
        assertEquals(FeedbackEventKind.GAME_MATCH_WIN, win?.eventKind)

        val drawOrLoss = resolveGameContactPrecedence(isTerminalDrawOrLoss = true, isCapture = true)
        assertNull(drawOrLoss)

        val check = resolveGameContactPrecedence(
            isLocalCheck = true,
            isCapture = true,
            origin = FeedbackOrigin.REMOTE
        )
        assertEquals(FeedbackEventKind.GAME_CHESS_CHECK_LOCAL, check?.eventKind)
        assertEquals(FeedbackOrigin.LOCAL, check?.origin)

        val capture = resolveGameContactPrecedence(
            isCapture = true,
            isHomeReached = true,
            isRoutineLanding = true,
            origin = FeedbackOrigin.REMOTE
        )
        assertEquals(FeedbackEventKind.GAME_CAPTURE, capture?.eventKind)
        assertEquals(FeedbackOrigin.REMOTE, capture?.origin)

        val home = resolveGameContactPrecedence(isHomeReached = true, isRoutineLanding = true)
        assertEquals(FeedbackEventKind.GAME_SPECIAL_LAND, home?.eventKind)

        val routine = resolveGameContactPrecedence(isRoutineLanding = true, isIntermediateGrain = true)
        assertEquals(FeedbackEventKind.GAME_BOARD_LAND, routine?.eventKind)

        val grain = resolveGameContactPrecedence(isIntermediateGrain = true)
        assertEquals(FeedbackEventKind.GAME_HOP_GRAIN, grain?.eventKind)
    }

    @Test
    fun timelineEmitsOnceOnMultiRevisionJumpSuppressesReconnectsAndResetsOnRematch() {
        val timeline = GameContactTimeline(initialRevision = 5L)
        val emitted = mutableListOf<FeedbackEvent>()

        // Reconnect / stale revision <= 5 produces zero cues
        assertFalse(
            timeline.tryDispatchContact(
                roomId = "room_9",
                revision = 5L,
                contact = resolveGameContactPrecedence(isRoutineLanding = true),
                dispatch = { emitted.add(it) }
            )
        )
        assertEquals(0, emitted.size)

        // Advancing directly from rev 5 -> rev 10 produces single resolved landing cue, zero missed-frame burst
        assertTrue(
            timeline.tryDispatchContact(
                roomId = "room_9",
                revision = 10L,
                contact = resolveGameContactPrecedence(isCapture = true),
                dispatch = { emitted.add(it) }
            )
        )
        assertEquals(1, emitted.size)
        assertEquals(FeedbackEventKind.GAME_CAPTURE, emitted.first().kind)

        // Rematch reset allows seq 1 to fire cleanly again
        timeline.seedRevision(0L)
        assertTrue(
            timeline.tryDispatchContact(
                roomId = "room_9",
                revision = 1L,
                contact = resolveGameContactPrecedence(isRoutineLanding = true, origin = FeedbackOrigin.REMOTE),
                dispatch = { emitted.add(it) }
            )
        )
        assertEquals(2, emitted.size)

        // Verify remote origin preserves 0.45 gain & H0 haptic
        val engine = FeedbackPolicyEngine(clock = MonotonicClock { 5_000_000_000L })
        val decision = engine.resolve(
            event = emitted.last(),
            prefs = FeedbackPreferencesState(),
            env = FeedbackEnvironment(),
            caps = FeedbackCapabilities(supportedPrimitives = setOf(1, 7))
        )
        assertEquals(SoftEffectId.WOOD.baseGain * 0.45f, decision.gain, 1e-4f)
        assertFalse(decision.haptic.allow)
        assertEquals(HapticKind.H0, decision.haptic.kind)
        assertEquals(SuppressionReason.NONE, decision.suppressionReason)
    }
}
