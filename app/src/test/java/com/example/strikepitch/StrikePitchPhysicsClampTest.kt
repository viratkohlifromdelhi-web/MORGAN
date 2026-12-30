package com.example.strikepitch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class StrikePitchPhysicsClampTest {

    @Test
    fun clampDeltaTimeCapsLargeValuesAtPointZeroFiveSeconds() {
        assertEquals(0.05f, StrikePitchPhysicsConstants.clampDeltaTime(0.051f), 0.0001f)
        assertEquals(0.05f, StrikePitchPhysicsConstants.clampDeltaTime(0.25f), 0.0001f)
        assertEquals(0.05f, StrikePitchPhysicsConstants.clampDeltaTime(12.0f), 0.0001f)
    }

    @Test
    fun clampDeltaTimePreservesNormalFrameDeltasAndHandlesInvalidValues() {
        assertEquals(0.016f, StrikePitchPhysicsConstants.clampDeltaTime(0.016f), 0.0001f)
        assertEquals(0.033f, StrikePitchPhysicsConstants.clampDeltaTime(0.033f), 0.0001f)
        assertEquals(StrikePitchPhysicsConstants.MIN_DT, StrikePitchPhysicsConstants.clampDeltaTime(0f), 0.0001f)
        assertEquals(StrikePitchPhysicsConstants.MIN_DT, StrikePitchPhysicsConstants.clampDeltaTime(-0.5f), 0.0001f)
        assertEquals(StrikePitchPhysicsConstants.MIN_DT, StrikePitchPhysicsConstants.clampDeltaTime(Float.NaN), 0.0001f)
        assertEquals(StrikePitchPhysicsConstants.MIN_DT, StrikePitchPhysicsConstants.clampDeltaTime(Float.POSITIVE_INFINITY), 0.0001f)
    }

    @Test
    fun engineStepClampsHugeDeltaTimeOnTimedClock() {
        val engine = StrikePitchEngine(
            mode = StrikePitchMode.SOLO_AI,
            difficulty = StrikePitchDifficulty.ROOKIE,
            stadium = StrikePitchStadium.CHAMPIONS,
            matchFormat = StrikePitchMatchFormat.TIMED_90S,
            powerUpsEnabled = false,
            random = Random(1)
        )
        engine.resetMatch()
        val snap = engine.step(0.5f)
        assertEquals(90f - 0.05f, snap.timeRemainingSec, 0.001f)
    }

    @Test
    fun stepIntoKeepsBallAndStrikersWithinFieldBoundsUnderLargeDt() {
        val engine = StrikePitchEngine(
            mode = StrikePitchMode.SOLO_AI,
            difficulty = StrikePitchDifficulty.PRO,
            stadium = StrikePitchStadium.CHAMPIONS,
            matchFormat = StrikePitchMatchFormat.FIRST_TO_5,
            powerUpsEnabled = false,
            random = Random(5)
        )
        engine.resetMatch()
        val state = StrikePitchRenderState()

        // Try driving strikers outside boundaries while passing oversized dt values
        engine.setP1Input(-100f, StrikePitchPhysicsConstants.PITCH_H + 200f, true)
        engine.triggerDash(isP1 = true)
        repeat(120) { i ->
            if (i == 40) {
                engine.setP1Input(StrikePitchPhysicsConstants.PITCH_W + 150f, -50f, true)
            }
            engine.stepInto(0.5f, state)
            assertTrue(
                "Ball X out of field bounds: ${state.ballX}",
                state.ballX in 4f..(StrikePitchPhysicsConstants.PITCH_W - 4f)
            )
            val inGoalMouthX = state.ballX in StrikePitchPhysicsConstants.GOAL_LEFT..StrikePitchPhysicsConstants.GOAL_RIGHT
            assertTrue(
                "Ball Y out of field bounds outside goal mouth: ${state.ballY}",
                inGoalMouthX || state.goalCelebrationTimer > 0f || state.ballY in 2f..(StrikePitchPhysicsConstants.PITCH_H - 2f)
            )
            assertTrue(
                "P1 X out of bounds: ${state.p1X}",
                state.p1X in StrikePitchPhysicsConstants.BASE_STRIKER_RADIUS..(StrikePitchPhysicsConstants.PITCH_W - StrikePitchPhysicsConstants.BASE_STRIKER_RADIUS)
            )
            assertTrue(
                "P1 Y out of bottom half: ${state.p1Y}",
                state.p1Y in StrikePitchPhysicsConstants.HALF_H..StrikePitchPhysicsConstants.PITCH_H
            )
            assertTrue(
                "P2 Y out of top half: ${state.p2Y}",
                state.p2Y in 0f..StrikePitchPhysicsConstants.HALF_H
            )
        }
    }
}
