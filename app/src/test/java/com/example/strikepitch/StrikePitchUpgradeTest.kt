package com.example.strikepitch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class StrikePitchUpgradeTest {

    @Test
    fun snapshotWireRoundTripPreservesPhysicsAndPowerUpState() {
        val original = StrikePitchSnapshot(
            seq = 42,
            hostTimestampMs = 1730000123456L,
            ballX = 185.25f,
            ballY = 312.75f,
            ballVx = -240.5f,
            ballVy = 415.2f,
            ballSpin = 1.65f,
            p1X = 160.1f,
            p1Y = 480.4f,
            p2X = 210.9f,
            p2Y = 92.3f,
            p1Score = 3,
            p2Score = 2,
            p1Shots = 8,
            p2Shots = 5,
            p1Saves = 4,
            p2Saves = 3,
            p1DashCharge = 0.72f,
            p2DashCharge = 1.0f,
            p1DashTimer = 0.14f,
            p2DashTimer = 0f,
            p1BigTimer = 4.5f,
            p2BigTimer = 0f,
            p1FreezeTimer = 0f,
            p2FreezeTimer = 2.25f,
            p1BarrierTimer = 5.1f,
            p2BarrierTimer = 0f,
            p1TurboTimer = 3.3f,
            p2TurboTimer = 0f,
            orb = StrikePitchOrbState(StrikePitchPowerUpType.GOAL_BARRIER, 190f, 275f),
            timeRemainingSec = 48.5f,
            isGoldenGoal = true,
            goalCelebrationTimer = 0.8f,
            lastGoalByP1 = true,
            goalSeq = 5,
            finished = false,
            p1Won = null,
            finishReason = "Golden Goal"
        )

        val encoded = original.encodeWire(original.seq, original.hostTimestampMs)
        assertTrue(encoded.startsWith("sp2|"))
        val decoded = StrikePitchSnapshot.decodeWire(encoded)
        assertNotNull(decoded)
        decoded!!

        assertEquals(42, decoded.seq)
        assertEquals(1730000123456L, decoded.hostTimestampMs)
        assertEquals(3, decoded.p1Score)
        assertEquals(2, decoded.p2Score)
        assertEquals(8, decoded.p1Shots)
        assertEquals(4, decoded.p1Saves)
        assertTrue(decoded.isGoldenGoal)
        assertEquals(true, decoded.lastGoalByP1)
        assertEquals(StrikePitchPowerUpType.GOAL_BARRIER, decoded.orb?.type)
        assertEquals("Golden Goal", decoded.finishReason)
        assertTrue(abs(decoded.ballSpin - 1.65f) < 0.05f)
    }

    @Test
    fun guestPerspectiveCoordsMirrorHostCoordinatesSymmetrically() {
        val (hostX, hostY) = StrikePitchEngine.toHostCoords(90f, 440f, isGuestPerspective = true)
        assertEquals(StrikePitchPhysicsConstants.PITCH_W - 90f, hostX, 0.01f)
        assertEquals(StrikePitchPhysicsConstants.PITCH_H - 440f, hostY, 0.01f)

        val (sameX, sameY) = StrikePitchEngine.toHostCoords(90f, 440f, isGuestPerspective = false)
        assertEquals(90f, sameX, 0.01f)
        assertEquals(440f, sameY, 0.01f)
    }

    @Test
    fun timed90sMatchEntersGoldenGoalWhenTiedAtZero() {
        val engine = StrikePitchEngine(
            mode = StrikePitchMode.SOLO_AI,
            difficulty = StrikePitchDifficulty.PRO,
            stadium = StrikePitchStadium.CHAMPIONS,
            matchFormat = StrikePitchMatchFormat.TIMED_90S,
            powerUpsEnabled = false,
            random = Random(7)
        )
        engine.resetMatch()
        var latest = engine.snapshot()
        assertEquals(90f, latest.timeRemainingSec, 0.5f)
        assertFalse(latest.isGoldenGoal)

        // Advance simulation just past 90 seconds with 0-0 score
        // Note: simulate 2,800 frames of 0.033s (~92.4s) keeping strikers stationary away from ball
        repeat(2800) {
            latest = engine.step(0.033f)
            if (latest.isGoldenGoal) return@repeat
        }
        assertTrue("Expected tied 90s match to trigger Golden Goal", latest.isGoldenGoal)
        assertFalse(latest.finished)
    }

    @Test
    fun dashTriggersLungeAndRechargesOverTime() {
        val engine = StrikePitchEngine(
            mode = StrikePitchMode.SOLO_AI,
            difficulty = StrikePitchDifficulty.ROOKIE,
            stadium = StrikePitchStadium.NEON,
            matchFormat = StrikePitchMatchFormat.FIRST_TO_5,
            powerUpsEnabled = false,
            random = Random(11)
        )
        engine.resetMatch()
        assertTrue(engine.triggerDash(isP1 = true))
        // Immediately consuming charge prevents double dash
        assertFalse(engine.triggerDash(isP1 = true))

        // Step ~4 seconds to recharge
        repeat(130) {
            engine.step(0.033f)
        }
        assertEquals(1f, engine.snapshot().p1DashCharge, 0.05f)
        assertTrue(engine.triggerDash(isP1 = true))
    }

    @Test
    fun repositoryRoomKeyUsesSpPrefixAndCustomKitClampsTag() {
        assertEquals("SP_AB12CD", StrikePitchRepository.roomKey("ab12cd"))
        assertEquals("AB12CD", StrikePitchRepository.normalizeCode(" sp_ab12cd "))

        val kit = StrikePitchKitStyle.fromClub(
            club = StrikePitchClub.CUSTOM,
            customTag = "mrg123!",
            customPrimaryHex = 0xFF10B981,
            customSecondaryHex = 0xFFF59E0B
        )
        assertEquals("MRG", kit.tag)
        assertEquals("Custom (MRG)", kit.displayName)
    }

    @Test
    fun cornerArcDeflectionKeepsBallOutOfSharpCorners() {
        val engine = StrikePitchEngine(
            mode = StrikePitchMode.SOLO_AI,
            difficulty = StrikePitchDifficulty.ROOKIE,
            stadium = StrikePitchStadium.CHAMPIONS,
            matchFormat = StrikePitchMatchFormat.FIRST_TO_5,
            powerUpsEnabled = false,
            random = Random(3)
        )
        engine.resetMatch()
        // Drive player striker up & cornerward repeatedly to bounce ball into corners
        engine.setP1Input(StrikePitchPhysicsConstants.PITCH_W / 2f, StrikePitchPhysicsConstants.HALF_H + 30f, true)
        engine.triggerDash(isP1 = true)
        repeat(180) {
            val snap = engine.step(0.016f)
            assertTrue("Ball X should remain inside pitch walls", snap.ballX >= 4f && snap.ballX <= StrikePitchPhysicsConstants.PITCH_W - 4f)
            val inGoalMouthX = snap.ballX in StrikePitchPhysicsConstants.GOAL_LEFT..StrikePitchPhysicsConstants.GOAL_RIGHT
            assertTrue(
                "Ball outside goal mouth must stay inside pitch Y bounds",
                inGoalMouthX || snap.goalCelebrationTimer > 0f || snap.ballY in 2f..(StrikePitchPhysicsConstants.PITCH_H - 2f)
            )
            // Verify ball is never trapped inside sharp 90-degree corners outside the curved arc
            assertFalse(
                "Ball must not dwell inside top-left clipped sharp corner",
                snap.ballX < 14f && snap.ballY < 14f
            )
        }
    }
}
