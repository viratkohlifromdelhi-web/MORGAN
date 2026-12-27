package com.example.video

import com.example.call.DmCallStateRules
import com.example.call.DmCallStatus
import com.example.data.AgoraCaptureBridge
import com.example.data.CameraHardwareArbiter
import com.example.data.CaptureOwner
import com.example.data.ChatMessage
import com.example.data.MessageType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class VideoNoteAndCallStateTest {

    private class FakeAgoraBridge(
        var callActiveAndUnpaused: Boolean = true,
        var localVideoEnabled: Boolean = true,
        var micLive: Boolean = true
    ) : AgoraCaptureBridge {
        val events = mutableListOf<String>()

        override fun isCallActiveAndUnpaused(): Boolean = callActiveAndUnpaused
        override fun isLocalVideoEnabled(): Boolean = localVideoEnabled
        override fun isMicLive(): Boolean = micLive

        override suspend fun suspendLocalVideoForNote() {
            events.add("suspend_video")
            localVideoEnabled = false
        }

        override suspend fun suspendLocalMicForNote() {
            events.add("suspend_mic")
            micLive = false
        }

        override suspend fun restoreLocalMicAfterNote() {
            events.add("restore_mic")
            micLive = true
        }

        override suspend fun restoreLocalVideoAfterNote() {
            events.add("restore_video")
            localVideoEnabled = true
        }

        override fun notifyPeerRecordingNote(recording: Boolean) {
            events.add("peer_recording_$recording")
        }
    }

    @Before
    fun setUp() {
        CameraHardwareArbiter.resetForTest()
    }

    @After
    fun tearDown() {
        CameraHardwareArbiter.resetForTest()
    }

    // --- VideoNoteStateMachine ---

    @Test
    fun videoNote_startTickRelease_sendsWhenAboveMinDuration() {
        val started = VideoNoteStateMachine.startRecording("vn_1")
        assertEquals(VideoNotePhase.RECORDING, started.phase)
        assertEquals(VideoNoteFacing.FRONT, started.facing)

        val ticked = VideoNoteStateMachine.onTick(started, 2_500L)
        assertEquals(2_500L, ticked.elapsedMs)

        val sent = VideoNoteStateMachine.onRelease(ticked)
        assertEquals(VideoNotePhase.SENT, sent.phase)
    }

    @Test
    fun videoNote_releaseUnderMinDuration_discards() {
        val started = VideoNoteStateMachine.startRecording("vn_short")
        val ticked = VideoNoteStateMachine.onTick(started, VideoNoteConstants.MIN_DURATION_MS - 1L)
        val released = VideoNoteStateMachine.onRelease(ticked)
        assertEquals(VideoNotePhase.DISCARDED, released.phase)
    }

    @Test
    fun videoNote_slideLeftBeyondThreshold_cancels() {
        val started = VideoNoteStateMachine.startRecording("vn_cancel")
        val dragged = VideoNoteStateMachine.onDrag(started, -VideoNoteConstants.CANCEL_THRESHOLD_DP, 0f)
        assertTrue(dragged.isCancelArmed)
        val released = VideoNoteStateMachine.onRelease(dragged)
        assertEquals(VideoNotePhase.CANCELLED, released.phase)
    }

    @Test
    fun videoNote_slideUpLock_pauseResumeSend() {
        val started = VideoNoteStateMachine.startRecording("vn_lock")
        val locked = VideoNoteStateMachine.onDrag(started, 0f, -VideoNoteConstants.LOCK_THRESHOLD_DP)
        assertEquals(VideoNotePhase.LOCKED, locked.phase)

        val ticked = VideoNoteStateMachine.onTick(locked, 3_000L)
        val paused = VideoNoteStateMachine.onPause(ticked)
        assertEquals(VideoNotePhase.PAUSED, paused.phase)

        val resumed = VideoNoteStateMachine.onResume(paused)
        assertEquals(VideoNotePhase.LOCKED, resumed.phase)

        val sent = VideoNoteStateMachine.onSend(resumed)
        assertEquals(VideoNotePhase.SENT, sent.phase)
    }

    @Test
    fun videoNote_maxDurationTick_autoSends() {
        val started = VideoNoteStateMachine.startRecording("vn_max")
        val done = VideoNoteStateMachine.onTick(started, VideoNoteConstants.MAX_DURATION_MS)
        assertEquals(VideoNotePhase.SENT, done.phase)
        assertEquals(VideoNoteConstants.MAX_DURATION_MS, done.elapsedMs)
    }

    @Test
    fun videoNote_flipToFront_resetsTorch() {
        val backWithTorch = VideoNoteStateMachine.startRecording("vn_flip", VideoNoteFacing.BACK)
            .copy(hasTorchAvailable = true)
            .let { VideoNoteStateMachine.onToggleTorch(it) }
        assertTrue(backWithTorch.torchEnabled)

        val flipped = VideoNoteStateMachine.onFlipCamera(backWithTorch)
        assertEquals(VideoNoteFacing.FRONT, flipped.facing)
        assertFalse(flipped.torchEnabled)
    }

    // --- CameraHardwareArbiter ---

    @Test
    fun arbiter_suspendsAndRestoresAgoraInOrder() = runBlocking {
        val bridge = FakeAgoraBridge(callActiveAndUnpaused = true, localVideoEnabled = true, micLive = true)

        val owner = CameraHardwareArbiter.acquireForVideoNote(bridge, halReleaseDelayMs = 0L)
        assertEquals(CaptureOwner.VIDEO_NOTE, owner)
        assertFalse(CameraHardwareArbiter.tryAcquireForAgora())
        assertTrue(CameraHardwareArbiter.restoreAgoraVideoAfterNote)
        assertTrue(CameraHardwareArbiter.restoreAgoraMicAfterNote)
        assertEquals(listOf("suspend_video", "suspend_mic", "peer_recording_true"), bridge.events)

        bridge.events.clear()
        CameraHardwareArbiter.releaseVideoNote(bridge, halReleaseDelayMs = 0L)
        assertEquals(CaptureOwner.AGORA_CALL, CameraHardwareArbiter.activeOwner.value)
        assertEquals(listOf("restore_mic", "restore_video", "peer_recording_false"), bridge.events)
    }

    @Test
    fun arbiter_doesNotRestoreIfCallEndedOrPausedDuringNote() = runBlocking {
        val bridge = FakeAgoraBridge(callActiveAndUnpaused = true, localVideoEnabled = true, micLive = true)
        CameraHardwareArbiter.acquireForVideoNote(bridge, halReleaseDelayMs = 0L)
        bridge.events.clear()

        // Simulate user ending or pausing call while recording a Video Note
        bridge.callActiveAndUnpaused = false
        CameraHardwareArbiter.releaseVideoNote(bridge, halReleaseDelayMs = 0L)

        assertEquals(CaptureOwner.NONE, CameraHardwareArbiter.activeOwner.value)
        assertTrue(bridge.events.isEmpty())
    }

    // --- DmCallStateRules ---

    @Test
    fun callStateRules_validAndInvalidTransitions() {
        assertTrue(DmCallStateRules.canTransition(DmCallStatus.IDLE, DmCallStatus.RINGING))
        assertTrue(DmCallStateRules.canTransition(DmCallStatus.RINGING, DmCallStatus.ACCEPTED))
        assertTrue(DmCallStateRules.canTransition(DmCallStatus.RINGING, DmCallStatus.DECLINED))
        assertTrue(DmCallStateRules.canTransition(DmCallStatus.RINGING, DmCallStatus.MISSED))
        assertTrue(DmCallStateRules.canTransition(DmCallStatus.RINGING, DmCallStatus.BUSY))
        assertTrue(DmCallStateRules.canTransition(DmCallStatus.RINGING, DmCallStatus.ENDED))
        assertTrue(DmCallStateRules.canTransition(DmCallStatus.ACCEPTED, DmCallStatus.ENDED))

        assertFalse(DmCallStateRules.canTransition(DmCallStatus.IDLE, DmCallStatus.ACCEPTED))
        assertFalse(DmCallStateRules.canTransition(DmCallStatus.ACCEPTED, DmCallStatus.RINGING))
        assertFalse(DmCallStateRules.canTransition(DmCallStatus.DECLINED, DmCallStatus.ENDED))
        assertFalse(DmCallStateRules.canTransition(DmCallStatus.MISSED, DmCallStatus.ACCEPTED))
        assertFalse(DmCallStateRules.canTransition(DmCallStatus.BUSY, DmCallStatus.RINGING))
        assertFalse(DmCallStateRules.canTransition(DmCallStatus.ENDED, DmCallStatus.RINGING))
    }

    @Test
    fun callStateRules_ringTimeoutBoundary() {
        val start = 1_000_000L
        assertFalse(DmCallStateRules.isRingTimedOut(start, start + 34_999L))
        assertTrue(DmCallStateRules.isRingTimedOut(start, start + 35_000L))
    }

    // --- ChatMessage preview snippets ---

    @Test
    fun previewSnippet_videoNoteAndCallEvents() {
        val vn = ChatMessage(
            id = "m1",
            type = MessageType.VIDEO_NOTE.wireValue,
            mediaDurationMs = 12_000L
        )
        assertTrue(vn.previewSnippet().contains("Video note"))
        assertTrue(vn.previewSnippet().contains("0:12"))

        assertEquals(
            "Missed video call",
            ChatMessage(id = "c1", type = MessageType.CALL_EVENT.wireValue, callType = "video", callState = "MISSED").previewSnippet()
        )
        assertEquals(
            "Declined voice call",
            ChatMessage(id = "c2", type = MessageType.CALL_EVENT.wireValue, callType = "voice", callState = "DECLINED").previewSnippet()
        )
        assertEquals(
            "Busy • video call",
            ChatMessage(id = "c3", type = MessageType.CALL_EVENT.wireValue, callType = "video", callState = "BUSY").previewSnippet()
        )
        assertEquals(
            "Video call • 1:05",
            ChatMessage(id = "c4", type = MessageType.CALL_EVENT.wireValue, callType = "video", callState = "ENDED", callDurationMs = 65_000L).previewSnippet()
        )
    }
}
