package com.example.strikepitch

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure Kotlin 60Hz football air-hockey physics & simulation engine for **Strike Pitch**.
 *
 * Canonical pitch coordinate space: `WIDTH = 360f`, `HEIGHT = 560f`.
 * - Player 1 (Host / Local 1P) defends the BOTTOM goal (`y = HEIGHT`) and attacks TOP (`y = 0`).
 * - Player 2 (Guest / AI) defends the TOP goal (`y = 0`) and attacks BOTTOM (`y = HEIGHT`).
 *
 * Guest clients simply mirror rendering and touch input via `(WIDTH - x, HEIGHT - y)` so both
 * players always defend their bottom goal and attack upward on their own phone.
 */
object StrikePitchPhysicsConstants {
    const val PITCH_W = 360f
    const val PITCH_H = 560f
    const val HALF_H = PITCH_H / 2f
    const val GOAL_WIDTH = 136f
    const val GOAL_LEFT = (PITCH_W - GOAL_WIDTH) / 2f
    const val GOAL_RIGHT = (PITCH_W + GOAL_WIDTH) / 2f
    const val CORNER_RADIUS = 34f
    const val BASE_STRIKER_RADIUS = 23f
    const val BALL_RADIUS = 13.5f
    const val MAX_BALL_SPEED = 780f
    const val MIN_BALL_FRICTION = 0.9945f
    const val DASH_RECHARGE_SEC = 3.6f
    const val DASH_ACTIVE_SEC = 0.24f
    const val GOAL_CELEBRATION_SEC = 1.65f
    const val POWERUP_SPAWN_INTERVAL_SEC = 9.5f
    const val MIN_DT = 0.001f
    const val MAX_DT = 0.05f

    /** Clamps raw frame delta time to [MIN_DT, MAX_DT] to prevent physics tunneling/spikes. */
    fun clampDeltaTime(dtRaw: Float): Float =
        if (dtRaw.isNaN() || dtRaw.isInfinite()) MIN_DT else dtRaw.coerceIn(MIN_DT, MAX_DT)
}

enum class StrikePitchSoundEvent {
    HIT,
    POWER_HIT,
    POST,
    WALL,
    GOAL,
    POWERUP,
    WHISTLE,
    FULLTIME
}

data class StrikePitchTrailPoint(
    val x: Float,
    val y: Float
)

data class StrikePitchOrbState(
    val type: StrikePitchPowerUpType,
    val x: Float,
    val y: Float,
    val pulsePhase: Float = 0f
)

data class StrikePitchSnapshot(
    val seq: Int = 0,
    val hostTimestampMs: Long = 0L,
    val ballX: Float = StrikePitchPhysicsConstants.PITCH_W / 2f,
    val ballY: Float = StrikePitchPhysicsConstants.HALF_H,
    val ballVx: Float = 0f,
    val ballVy: Float = 0f,
    val ballSpin: Float = 0f,
    val p1X: Float = StrikePitchPhysicsConstants.PITCH_W / 2f,
    val p1Y: Float = StrikePitchPhysicsConstants.PITCH_H - 86f,
    val p1Vx: Float = 0f,
    val p1Vy: Float = 0f,
    val p2X: Float = StrikePitchPhysicsConstants.PITCH_W / 2f,
    val p2Y: Float = 86f,
    val p2Vx: Float = 0f,
    val p2Vy: Float = 0f,
    val p1Score: Int = 0,
    val p2Score: Int = 0,
    val p1Shots: Int = 0,
    val p2Shots: Int = 0,
    val p1Saves: Int = 0,
    val p2Saves: Int = 0,
    val p1DashCharge: Float = 1f,
    val p2DashCharge: Float = 1f,
    val p1DashTimer: Float = 0f,
    val p2DashTimer: Float = 0f,
    val p1BigTimer: Float = 0f,
    val p2BigTimer: Float = 0f,
    val p1FreezeTimer: Float = 0f,
    val p2FreezeTimer: Float = 0f,
    val p1BarrierTimer: Float = 0f,
    val p2BarrierTimer: Float = 0f,
    val p1TurboTimer: Float = 0f,
    val p2TurboTimer: Float = 0f,
    val orb: StrikePitchOrbState? = null,
    val timeRemainingSec: Float = 0f,
    val isGoldenGoal: Boolean = false,
    val goalCelebrationTimer: Float = 0f,
    val lastGoalByP1: Boolean? = null,
    val goalSeq: Int = 0,
    val finished: Boolean = false,
    val p1Won: Boolean? = null,
    val finishReason: String = "",
    val replayTrail: List<StrikePitchTrailPoint> = emptyList()
) {
    fun encodeWire(seqNum: Int, timestampMs: Long): String {
        val oType = orb?.type?.wire.orEmpty()
        val ox = orb?.x ?: -1f
        val oy = orb?.y ?: -1f
        val lastGoalCode = when (lastGoalByP1) {
            true -> 1
            false -> 2
            null -> 0
        }
        val wonCode = when (p1Won) {
            true -> 1
            false -> 2
            null -> 0
        }
        return buildString(180) {
            append("sp2|")
            append(seqNum).append('|')
            append(timestampMs).append('|')
            append(fmt(ballX)).append('|').append(fmt(ballY)).append('|')
            append(fmt(ballVx)).append('|').append(fmt(ballVy)).append('|')
            append(fmt(ballSpin)).append('|')
            append(fmt(p1X)).append('|').append(fmt(p1Y)).append('|')
            append(fmt(p2X)).append('|').append(fmt(p2Y)).append('|')
            append(p1Score).append('|').append(p2Score).append('|')
            append(p1Shots).append('|').append(p2Shots).append('|')
            append(p1Saves).append('|').append(p2Saves).append('|')
            append(fmt(p1DashCharge)).append('|').append(fmt(p2DashCharge)).append('|')
            append(fmt(p1DashTimer)).append('|').append(fmt(p2DashTimer)).append('|')
            append(fmt(p1BigTimer)).append('|').append(fmt(p2BigTimer)).append('|')
            append(fmt(p1FreezeTimer)).append('|').append(fmt(p2FreezeTimer)).append('|')
            append(fmt(p1BarrierTimer)).append('|').append(fmt(p2BarrierTimer)).append('|')
            append(fmt(p1TurboTimer)).append('|').append(fmt(p2TurboTimer)).append('|')
            append(oType).append('|').append(fmt(ox)).append('|').append(fmt(oy)).append('|')
            append(fmt(timeRemainingSec)).append('|')
            append(if (isGoldenGoal) 1 else 0).append('|')
            append(fmt(goalCelebrationTimer)).append('|')
            append(lastGoalCode).append('|')
            append(goalSeq).append('|')
            append(if (finished) 1 else 0).append('|')
            append(wonCode).append('|')
            append(finishReason.replace("|", " "))
        }
    }

    companion object {
        private fun fmt(v: Float): String = ((v * 100f).toInt() / 100f).toString()

        fun decodeWire(raw: String): StrikePitchSnapshot? {
            if (!raw.startsWith("sp2|")) return null
            val parts = raw.split('|')
            if (parts.size < 41) return null
            return runCatching {
                val oType = parts[30]
                val ox = parts[31].toFloat()
                val oy = parts[32].toFloat()
                val orb = if (oType.isNotBlank() && ox >= 0f && oy >= 0f) {
                    StrikePitchOrbState(
                        type = StrikePitchPowerUpType.fromWire(oType),
                        x = ox,
                        y = oy
                    )
                } else null
                StrikePitchSnapshot(
                    seq = parts[1].toInt(),
                    hostTimestampMs = parts[2].toLong(),
                    ballX = parts[3].toFloat(),
                    ballY = parts[4].toFloat(),
                    ballVx = parts[5].toFloat(),
                    ballVy = parts[6].toFloat(),
                    ballSpin = parts[7].toFloat(),
                    p1X = parts[8].toFloat(),
                    p1Y = parts[9].toFloat(),
                    p2X = parts[10].toFloat(),
                    p2Y = parts[11].toFloat(),
                    p1Score = parts[12].toInt(),
                    p2Score = parts[13].toInt(),
                    p1Shots = parts[14].toInt(),
                    p2Shots = parts[15].toInt(),
                    p1Saves = parts[16].toInt(),
                    p2Saves = parts[17].toInt(),
                    p1DashCharge = parts[18].toFloat(),
                    p2DashCharge = parts[19].toFloat(),
                    p1DashTimer = parts[20].toFloat(),
                    p2DashTimer = parts[21].toFloat(),
                    p1BigTimer = parts[22].toFloat(),
                    p2BigTimer = parts[23].toFloat(),
                    p1FreezeTimer = parts[24].toFloat(),
                    p2FreezeTimer = parts[25].toFloat(),
                    p1BarrierTimer = parts[26].toFloat(),
                    p2BarrierTimer = parts[27].toFloat(),
                    p1TurboTimer = parts[28].toFloat(),
                    p2TurboTimer = parts[29].toFloat(),
                    orb = orb,
                    timeRemainingSec = parts[33].toFloat(),
                    isGoldenGoal = parts[34] == "1",
                    goalCelebrationTimer = parts[35].toFloat(),
                    lastGoalByP1 = when (parts[36]) {
                        "1" -> true
                        "2" -> false
                        else -> null
                    },
                    goalSeq = parts[37].toInt(),
                    finished = parts[38] == "1",
                    p1Won = when (parts[39]) {
                        "1" -> true
                        "2" -> false
                        else -> null
                    },
                    finishReason = parts.getOrNull(40).orEmpty()
                )
            }.getOrNull()
        }
    }
}

class StrikePitchEngine(
    private val mode: StrikePitchMode,
    private val difficulty: StrikePitchDifficulty,
    private val stadium: StrikePitchStadium,
    private val matchFormat: StrikePitchMatchFormat,
    private val powerUpsEnabled: Boolean,
    private val random: Random = Random.Default
) {
    private val W = StrikePitchPhysicsConstants.PITCH_W
    private val H = StrikePitchPhysicsConstants.PITCH_H
    private val halfH = StrikePitchPhysicsConstants.HALF_H
    private val ballR = StrikePitchPhysicsConstants.BALL_RADIUS

    private var seq = 0
    private var ballX = W / 2f
    private var ballY = halfH
    private var ballVx = 0f
    private var ballVy = 0f
    private var ballSpin = 0f

    private var p1X = W / 2f
    private var p1Y = H - 86f
    private var p1Vx = 0f
    private var p1Vy = 0f
    private var p1TargetX = W / 2f
    private var p1TargetY = H - 86f
    private var p1Active = false

    private var p2X = W / 2f
    private var p2Y = 86f
    private var p2Vx = 0f
    private var p2Vy = 0f
    private var p2TargetX = W / 2f
    private var p2TargetY = 86f
    private var p2Active = false

    private var p1Score = 0
    private var p2Score = 0
    private var p1Shots = 0
    private var p2Shots = 0
    private var p1Saves = 0
    private var p2Saves = 0

    private var p1DashCharge = 1f
    private var p2DashCharge = 1f
    private var p1DashTimer = 0f
    private var p2DashTimer = 0f

    private var p1BigTimer = 0f
    private var p2BigTimer = 0f
    private var p1FreezeTimer = 0f
    private var p2FreezeTimer = 0f
    private var p1BarrierTimer = 0f
    private var p2BarrierTimer = 0f
    private var p1TurboTimer = 0f
    private var p2TurboTimer = 0f

    private var orb: StrikePitchOrbState? = null
    private var orbPulsePhase = 0f
    private var powerUpCooldown = 5.5f
    private var lastTouchIsP1: Boolean? = null
    private var lastTouchShotCooldown = 0f

    private var timeRemainingSec = if (matchFormat.durationSec > 0) matchFormat.durationSec.toFloat() else 0f
    private var isGoldenGoal = false
    private var goalCelebrationTimer = 0f
    private var lastGoalByP1: Boolean? = null
    private var goalSeq = 0
    private var finished = false
    private var p1Won: Boolean? = null
    private var finishReason = ""
    private var aiDashCooldown = 2.0f
    private var aiSkirtSide = 1f

    private val trailCap = 24
    private val trailX = FloatArray(trailCap)
    private val trailY = FloatArray(trailCap)
    private var trailHead = 0
    private var trailCount = 0
    private var frozenGoalTrail: List<StrikePitchTrailPoint> = emptyList()

    fun resetMatch() {
        seq = 0
        p1Score = 0
        p2Score = 0
        p1Shots = 0
        p2Shots = 0
        p1Saves = 0
        p2Saves = 0
        p1DashCharge = 1f
        p2DashCharge = 1f
        timeRemainingSec = if (matchFormat.durationSec > 0) matchFormat.durationSec.toFloat() else 0f
        isGoldenGoal = false
        goalCelebrationTimer = 0f
        lastGoalByP1 = null
        goalSeq = 0
        finished = false
        p1Won = null
        finishReason = ""
        orb = null
        orbPulsePhase = 0f
        powerUpCooldown = 5.5f
        aiSkirtSide = 1f
        aiDashCooldown = 1.6f
        clearPowerEffects()
        resetKickoff(kickTowardP1 = random.nextBoolean())
    }

    private fun clearPowerEffects() {
        p1DashTimer = 0f
        p2DashTimer = 0f
        p1BigTimer = 0f
        p2BigTimer = 0f
        p1FreezeTimer = 0f
        p2FreezeTimer = 0f
        p1BarrierTimer = 0f
        p2BarrierTimer = 0f
        p1TurboTimer = 0f
        p2TurboTimer = 0f
    }

    private fun resetKickoff(kickTowardP1: Boolean) {
        ballX = W / 2f
        ballY = halfH
        val kickAngle = (random.nextFloat() - 0.5f) * 0.55f
        val kickSpeed = 85f
        ballVx = sin(kickAngle) * kickSpeed
        ballVy = (if (kickTowardP1) 1f else -1f) * cos(kickAngle) * kickSpeed
        ballSpin = 0f

        p1X = W / 2f
        p1Y = H - 86f
        p1Vx = 0f
        p1Vy = 0f
        p1TargetX = p1X
        p1TargetY = p1Y

        p2X = W / 2f
        p2Y = 86f
        p2Vx = 0f
        p2Vy = 0f
        p2TargetX = p2X
        p2TargetY = p2Y

        trailHead = 0
        trailCount = 0
        frozenGoalTrail = emptyList()
        lastTouchIsP1 = null
    }

    fun setP1Input(x: Float, y: Float, active: Boolean) {
        val r = strikerRadius(isP1 = true)
        p1TargetX = x.coerceIn(r, W - r)
        p1TargetY = y.coerceIn(halfH + r, H - r)
        p1Active = active
    }

    fun setP2Input(x: Float, y: Float, active: Boolean) {
        val r = strikerRadius(isP1 = false)
        p2TargetX = x.coerceIn(r, W - r)
        p2TargetY = y.coerceIn(r, halfH - r)
        p2Active = active
    }

    fun triggerDash(isP1: Boolean): Boolean {
        if (finished || goalCelebrationTimer > 0f) return false
        if (isP1) {
            if (p1DashCharge < 1f) return false
            p1DashCharge = 0f
            p1DashTimer = StrikePitchPhysicsConstants.DASH_ACTIVE_SEC
            val dx = ballX - p1X
            val dy = (ballY - p1Y).coerceAtMost(-10f)
            val dist = hypot(dx, dy).coerceAtLeast(1f)
            p1Vx += (dx / dist) * 520f
            p1Vy += (dy / dist) * 520f
            return true
        } else {
            if (p2DashCharge < 1f) return false
            p2DashCharge = 0f
            p2DashTimer = StrikePitchPhysicsConstants.DASH_ACTIVE_SEC
            val dx = ballX - p2X
            val dy = (ballY - p2Y).coerceAtLeast(10f)
            val dist = hypot(dx, dy).coerceAtLeast(1f)
            p2Vx += (dx / dist) * 520f
            p2Vy += (dy / dist) * 520f
            return true
        }
    }

    private fun strikerRadius(isP1: Boolean): Float {
        val big = if (isP1) p1BigTimer > 0f else p2BigTimer > 0f
        return StrikePitchPhysicsConstants.BASE_STRIKER_RADIUS * if (big) 1.42f else 1f
    }

    fun step(dtRaw: Float, emitEvent: (StrikePitchSoundEvent) -> Unit = {}): StrikePitchSnapshot {
        advancePhysics(dtRaw, emitEvent)
        return snapshot()
    }

    /** Advances simulation with clamped dt and writes directly into [out] with zero heap allocations. */
    fun stepInto(
        dtRaw: Float,
        out: StrikePitchRenderState,
        emitEvent: (StrikePitchSoundEvent) -> Unit = {}
    ) {
        advancePhysics(dtRaw, emitEvent)
        writeTo(out)
    }

    private fun advancePhysics(dtRaw: Float, emitEvent: (StrikePitchSoundEvent) -> Unit) {
        val dt = StrikePitchPhysicsConstants.clampDeltaTime(dtRaw)
        seq++

        if (finished) return

        val rechargeStep = dt / StrikePitchPhysicsConstants.DASH_RECHARGE_SEC
        p1DashCharge = (p1DashCharge + rechargeStep).coerceAtMost(1f)
        p2DashCharge = (p2DashCharge + rechargeStep).coerceAtMost(1f)

        // Goal slow-motion celebration window
        if (goalCelebrationTimer > 0f) {
            goalCelebrationTimer = (goalCelebrationTimer - dt).coerceAtLeast(0f)
            // Slow-mo drift of ball inside goal net
            ballX += ballVx * dt * 0.22f
            ballY += ballVy * dt * 0.22f
            ballVx *= 0.90f
            ballVy *= 0.90f
            if (goalCelebrationTimer <= 0f) {
                if (checkMatchCompletion(emitEvent)) {
                    return
                }
                resetKickoff(kickTowardP1 = lastGoalByP1 == false)
                emitEvent(StrikePitchSoundEvent.WHISTLE)
            }
            return
        }

        // Countdown timer for 90s + Golden Goal
        if (matchFormat.durationSec > 0 && !isGoldenGoal) {
            timeRemainingSec = (timeRemainingSec - dt).coerceAtLeast(0f)
            if (timeRemainingSec <= 0f) {
                if (p1Score != p2Score) {
                    finished = true
                    p1Won = p1Score > p2Score
                    finishReason = "Full Time"
                    emitEvent(StrikePitchSoundEvent.FULLTIME)
                    return
                } else {
                    isGoldenGoal = true
                    emitEvent(StrikePitchSoundEvent.WHISTLE)
                }
            }
        }

        // Decay active power-up timers
        if (p1DashTimer > 0f) p1DashTimer = (p1DashTimer - dt).coerceAtLeast(0f)
        if (p2DashTimer > 0f) p2DashTimer = (p2DashTimer - dt).coerceAtLeast(0f)
        if (p1BigTimer > 0f) p1BigTimer = (p1BigTimer - dt).coerceAtLeast(0f)
        if (p2BigTimer > 0f) p2BigTimer = (p2BigTimer - dt).coerceAtLeast(0f)
        if (p1FreezeTimer > 0f) p1FreezeTimer = (p1FreezeTimer - dt).coerceAtLeast(0f)
        if (p2FreezeTimer > 0f) p2FreezeTimer = (p2FreezeTimer - dt).coerceAtLeast(0f)
        if (p1BarrierTimer > 0f) p1BarrierTimer = (p1BarrierTimer - dt).coerceAtLeast(0f)
        if (p2BarrierTimer > 0f) p2BarrierTimer = (p2BarrierTimer - dt).coerceAtLeast(0f)
        if (p1TurboTimer > 0f) p1TurboTimer = (p1TurboTimer - dt).coerceAtLeast(0f)
        if (p2TurboTimer > 0f) p2TurboTimer = (p2TurboTimer - dt).coerceAtLeast(0f)
        if (lastTouchShotCooldown > 0f) lastTouchShotCooldown = (lastTouchShotCooldown - dt).coerceAtLeast(0f)

        // Update AI target if 1P mode
        if (mode == StrikePitchMode.SOLO_AI) {
            updateAiTarget(dt)
        }

        // Sub-step strikers & ball together (3x) to eliminate high-speed dash tunneling
        val p1Scale = if (p1FreezeTimer > 0f) 0.45f else 1f
        val p2Scale = if (p2FreezeTimer > 0f) 0.45f else 1f
        val subSteps = 3
        val subDt = dt / subSteps
        repeat(subSteps) {
            if (goalCelebrationTimer <= 0f) {
                integrateStriker(isP1 = true, dt = subDt, speedScale = p1Scale)
                integrateStriker(isP1 = false, dt = subDt, speedScale = p2Scale)
                stepBallPhysics(subDt, emitEvent)
            }
        }

        // Record ball trail into fixed ring buffer (zero heap allocation)
        trailX[trailHead] = ballX
        trailY[trailHead] = ballY
        trailHead = (trailHead + 1) % trailCap
        if (trailCount < trailCap) trailCount++

        // Spawn & collect Arcade Power-Ups
        if (powerUpsEnabled) {
            stepPowerUps(dt, emitEvent)
        }
    }

    private fun integrateStriker(isP1: Boolean, dt: Float, speedScale: Float) {
        val r = strikerRadius(isP1)
        val responsiveness = (if (isP1) 21f else if (mode == StrikePitchMode.SOLO_AI) aiResponsiveness() else 21f) * speedScale
        if (isP1) {
            val prevX = p1X
            val prevY = p1Y
            val lerpAlpha = (responsiveness * dt).coerceIn(0.05f, 0.85f)
            val nextX = if (p1DashTimer > 0f) p1X + p1Vx * dt else p1X + (p1TargetX - p1X) * lerpAlpha
            val nextY = if (p1DashTimer > 0f) p1Y + p1Vy * dt else p1Y + (p1TargetY - p1Y) * lerpAlpha
            p1X = nextX.coerceIn(r + 4f, W - r - 4f)
            p1Y = nextY.coerceIn(halfH + r + 2f, H - r - 4f)
            if (p1DashTimer <= 0f) {
                p1Vx = (p1X - prevX) / dt
                p1Vy = (p1Y - prevY) / dt
            }
        } else {
            val prevX = p2X
            val prevY = p2Y
            val lerpAlpha = (responsiveness * dt).coerceIn(0.05f, 0.85f)
            val nextX = if (p2DashTimer > 0f) p2X + p2Vx * dt else p2X + (p2TargetX - p2X) * lerpAlpha
            val nextY = if (p2DashTimer > 0f) p2Y + p2Vy * dt else p2Y + (p2TargetY - p2Y) * lerpAlpha
            p2X = nextX.coerceIn(r + 4f, W - r - 4f)
            p2Y = nextY.coerceIn(r + 4f, halfH - r - 2f)
            if (p2DashTimer <= 0f) {
                p2Vx = (p2X - prevX) / dt
                p2Vy = (p2Y - prevY) / dt
            }
        }
    }

    private fun aiResponsiveness(): Float = when (difficulty) {
        StrikePitchDifficulty.ROOKIE -> 7.5f
        StrikePitchDifficulty.SEMI_PRO -> 11.2f
        StrikePitchDifficulty.PRO -> 15.5f
        StrikePitchDifficulty.WORLD_CLASS -> 20.5f
    }

    private fun reflectBallX(rawX: Float, maxBounces: Int): Float {
        val minX = 4f + ballR
        val maxX = W - 4f - ballR
        val span = (maxX - minX).coerceAtLeast(1f)
        var rel = rawX - minX
        var bounces = 0
        while ((rel < 0f || rel > span) && bounces < maxBounces) {
            rel = when {
                rel < 0f -> -rel
                rel > span -> 2f * span - rel
                else -> rel
            }
            bounces++
        }
        return (minX + rel).coerceIn(minX, maxX)
    }

    private fun updateAiTarget(dt: Float) {
        aiDashCooldown = (aiDashCooldown - dt).coerceAtLeast(0f)
        val r = strikerRadius(isP1 = false)
        val maxAiY = halfH - r - 2f
        val ballComingUp = ballVy < -20f
        val isHighTier = difficulty == StrikePitchDifficulty.PRO || difficulty == StrikePitchDifficulty.WORLD_CLASS
        val inTopHalf = ballY < halfH - r + 10f
        val activeOrb = orb
        val orbSafeInMyHalf = activeOrb != null &&
            activeOrb.y in (r + 12f)..(halfH - r - 10f) &&
            !ballComingUp &&
            ballY > halfH + 35f

        when {
            inTopHalf -> {
                val ballBehindAi = ballY < p2Y + 8f
                val ballThreatensGoal = ballY < p2Y + 4f &&
                    ballX in (StrikePitchPhysicsConstants.GOAL_LEFT - 24f)..(StrikePitchPhysicsConstants.GOAL_RIGHT + 24f) &&
                    ballVy < 110f

                if (ballBehindAi && ballThreatensGoal) {
                    // Protect the open net directly between the ball and goal center instead of dodging away
                    val goalCenterX = W / 2f
                    val guardX = (ballX * 0.72f + goalCenterX * 0.28f).coerceIn(
                        StrikePitchPhysicsConstants.GOAL_LEFT + r * 0.45f,
                        StrikePitchPhysicsConstants.GOAL_RIGHT - r * 0.45f
                    )
                    p2TargetX = guardX
                    p2TargetY = (ballY - r * 0.65f).coerceIn(r + 4f, maxAiY)
                } else if (ballBehindAi) {
                    // Skirt laterally around the ball with hysteresis so AI does not flip side at center X
                    if (ballX > W / 2f + 14f) aiSkirtSide = -1f
                    else if (ballX < W / 2f - 14f) aiSkirtSide = 1f
                    p2TargetX = (ballX + aiSkirtSide * (r * 2.15f + ballR))
                        .coerceIn(r + 6f, W - r - 6f)
                    p2TargetY = (ballY - r * 1.15f).coerceIn(r + 8f, maxAiY)
                } else {
                    // Aim toward the open corner away from Player 1 on higher difficulties
                    val cornerBias = when (difficulty) {
                        StrikePitchDifficulty.ROOKIE -> 0f
                        StrikePitchDifficulty.SEMI_PRO -> (ballX - W / 2f) * 0.14f
                        StrikePitchDifficulty.PRO -> {
                            val openCornerSign = if (p1X >= W / 2f) 1f else -1f
                            openCornerSign * (r * 0.36f) + (ballX - W / 2f) * 0.16f
                        }
                        StrikePitchDifficulty.WORLD_CLASS -> {
                            val openCornerSign = if (p1X >= W / 2f) 1f else -1f
                            openCornerSign * (r * 0.50f) + (ballX - W / 2f) * 0.20f
                        }
                    }
                    p2TargetX = (ballX + cornerBias).coerceIn(r + 6f, W - r - 6f)
                    p2TargetY = (ballY - r * 0.88f).coerceIn(r + 10f, maxAiY)
                }

                if (isHighTier && aiDashCooldown <= 0f && p2DashCharge >= 1f) {
                    val offensiveStrike = ballY in (p2Y + 26f)..(halfH - 22f) && abs(ballX - p2X) < 58f
                    val defensiveSave = ballVy < -250f &&
                        ballY < halfH &&
                        ballX in (StrikePitchPhysicsConstants.GOAL_LEFT - 32f)..(StrikePitchPhysicsConstants.GOAL_RIGHT + 32f) &&
                        abs(ballX - p2X) > r * 1.15f
                    if (offensiveStrike || defensiveSave) {
                        triggerDash(isP1 = false)
                        aiDashCooldown = if (difficulty == StrikePitchDifficulty.WORLD_CLASS) 3.1f else 4.3f
                    }
                }
            }
            ballComingUp -> {
                // Predict intercept X at defender line (with wall bounce reflection for PRO & WORLD_CLASS)
                val defY = when (difficulty) {
                    StrikePitchDifficulty.ROOKIE -> 72f
                    StrikePitchDifficulty.SEMI_PRO -> 80f
                    StrikePitchDifficulty.PRO -> 86f
                    StrikePitchDifficulty.WORLD_CLASS -> 90f
                }
                val timeToDef = ((defY - ballY) / ballVy).coerceIn(0f, 1.15f)
                val rawX = ballX + ballVx * timeToDef
                val reflectedX = when (difficulty) {
                    StrikePitchDifficulty.ROOKIE -> rawX
                    StrikePitchDifficulty.SEMI_PRO -> reflectBallX(rawX, maxBounces = 1)
                    StrikePitchDifficulty.PRO -> reflectBallX(rawX, maxBounces = 2)
                    StrikePitchDifficulty.WORLD_CLASS -> reflectBallX(rawX, maxBounces = 4)
                }
                val clampPad = if (difficulty == StrikePitchDifficulty.WORLD_CLASS) 8f else 0f
                p2TargetX = reflectedX.coerceIn(
                    StrikePitchPhysicsConstants.GOAL_LEFT - clampPad,
                    StrikePitchPhysicsConstants.GOAL_RIGHT + clampPad
                )
                p2TargetY = defY

                if (isHighTier &&
                    aiDashCooldown <= 0f &&
                    p2DashCharge >= 1f &&
                    ballVy < -310f &&
                    ballY < halfH + 95f &&
                    reflectedX in (StrikePitchPhysicsConstants.GOAL_LEFT - 16f)..(StrikePitchPhysicsConstants.GOAL_RIGHT + 16f) &&
                    abs(reflectedX - p2X) > r * 1.4f
                ) {
                    triggerDash(isP1 = false)
                    aiDashCooldown = if (difficulty == StrikePitchDifficulty.WORLD_CLASS) 3.1f else 4.3f
                }
            }
            orbSafeInMyHalf && isHighTier && activeOrb != null -> {
                // Grab safe Power-Up orbs in AI's own half when the ball is safely away
                p2TargetX = activeOrb.x.coerceIn(r + 8f, W - r - 8f)
                p2TargetY = activeOrb.y.coerceIn(r + 12f, maxAiY)
            }
            else -> {
                // Patrol goal mouth
                val followFactor = if (difficulty == StrikePitchDifficulty.WORLD_CLASS) 0.44f else 0.35f
                p2TargetX = (W / 2f + (ballX - W / 2f) * followFactor).coerceIn(
                    StrikePitchPhysicsConstants.GOAL_LEFT + 10f,
                    StrikePitchPhysicsConstants.GOAL_RIGHT - 10f
                )
                p2TargetY = 74f
            }
        }
    }

    private fun stepBallPhysics(dt: Float, emitEvent: (StrikePitchSoundEvent) -> Unit) {
        // Magnus spin curve force
        if (abs(ballSpin) > 0.05f) {
            val curveFactor = 0.24f * ballSpin * dt
            val prevVx = ballVx
            ballVx += -ballVy * curveFactor
            ballVy += prevVx * curveFactor
            ballSpin *= (1f - 1.15f * dt).coerceAtLeast(0.85f)
        }

        ballX += ballVx * dt
        ballY += ballVy * dt

        val friction = when (stadium) {
            StrikePitchStadium.NEON -> 0.9962f
            StrikePitchStadium.STREET -> 0.9935f
            StrikePitchStadium.CHAMPIONS -> StrikePitchPhysicsConstants.MIN_BALL_FRICTION
        }
        ballVx *= friction
        ballVy *= friction

        // Collide with Striker P1 & P2
        collideStriker(isP1 = true, emitEvent = emitEvent)
        collideStriker(isP1 = false, emitEvent = emitEvent)

        // Collide with active Goal Barriers (Arcade Power-Up)
        if (p1BarrierTimer > 0f &&
            ballVy > 0f &&
            ballY + ballR >= H - 24f &&
            ballY - ballR <= H - 14f &&
            ballX in (StrikePitchPhysicsConstants.GOAL_LEFT - 10f)..(StrikePitchPhysicsConstants.GOAL_RIGHT + 10f)
        ) {
            ballY = H - 24f - ballR
            ballVy = -abs(ballVy).coerceAtLeast(240f)
            p1Saves++
            emitEvent(StrikePitchSoundEvent.POST)
        }
        if (p2BarrierTimer > 0f &&
            ballVy < 0f &&
            ballY - ballR <= 24f &&
            ballY + ballR >= 14f &&
            ballX in (StrikePitchPhysicsConstants.GOAL_LEFT - 10f)..(StrikePitchPhysicsConstants.GOAL_RIGHT + 10f)
        ) {
            ballY = 24f + ballR
            ballVy = abs(ballVy).coerceAtLeast(240f)
            p2Saves++
            emitEvent(StrikePitchSoundEvent.POST)
        }

        // Stadium-specific arena deflectors
        if (stadium == StrikePitchStadium.STREET) {
            // Two midfield side bumper posts
            collideCirclePost(16f, halfH, 11f, restitution = 1.06f, emitEvent)
            collideCirclePost(W - 16f, halfH, 11f, restitution = 1.06f, emitEvent)
        } else if (stadium == StrikePitchStadium.NEON) {
            // Four glowing corner bumper nodes
            val off = 28f
            collideCirclePost(off, off, 12f, restitution = 1.12f, emitEvent)
            collideCirclePost(W - off, off, 12f, restitution = 1.12f, emitEvent)
            collideCirclePost(off, H - off, 12f, restitution = 1.12f, emitEvent)
            collideCirclePost(W - off, H - off, 12f, restitution = 1.12f, emitEvent)
        }

        // Goal Posts (4 solid posts framing top & bottom goals)
        collideCirclePost(StrikePitchPhysicsConstants.GOAL_LEFT, 4f, 6.5f, restitution = 0.94f, emitEvent, isGoalPost = true)
        collideCirclePost(StrikePitchPhysicsConstants.GOAL_RIGHT, 4f, 6.5f, restitution = 0.94f, emitEvent, isGoalPost = true)
        collideCirclePost(StrikePitchPhysicsConstants.GOAL_LEFT, H - 4f, 6.5f, restitution = 0.94f, emitEvent, isGoalPost = true)
        collideCirclePost(StrikePitchPhysicsConstants.GOAL_RIGHT, H - 4f, 6.5f, restitution = 0.94f, emitEvent, isGoalPost = true)

        // Curved Pitch Corners (CORNER_RADIUS quarter-circles)
        val wallBoost = if (stadium == StrikePitchStadium.NEON) 1.03f else 0.96f
        collideCornerArcs(wallBoost = wallBoost, emitEvent = emitEvent)

        // Side Walls
        if (ballX - ballR < 4f) {
            ballX = 4f + ballR
            ballVx = abs(ballVx) * wallBoost
            if (abs(ballVx) > 130f) emitEvent(StrikePitchSoundEvent.WALL)
        } else if (ballX + ballR > W - 4f) {
            ballX = W - 4f - ballR
            ballVx = -abs(ballVx) * wallBoost
            if (abs(ballVx) > 130f) emitEvent(StrikePitchSoundEvent.WALL)
        }

        // Top & Bottom Endlines / Goals
        val inGoalX = ballX in (StrikePitchPhysicsConstants.GOAL_LEFT + ballR * 0.35f)..(StrikePitchPhysicsConstants.GOAL_RIGHT - ballR * 0.35f)
        if (ballY - ballR < 2f) {
            if (inGoalX) {
                if (ballY < -4f) {
                    scoreGoal(byP1 = true, emitEvent = emitEvent)
                }
            } else {
                ballY = 4f + ballR
                ballVy = abs(ballVy) * wallBoost
                if (abs(ballVy) > 130f) emitEvent(StrikePitchSoundEvent.WALL)
            }
        } else if (ballY + ballR > H - 2f) {
            if (inGoalX) {
                if (ballY > H + 4f) {
                    scoreGoal(byP1 = false, emitEvent = emitEvent)
                }
            } else {
                ballY = H - 4f - ballR
                ballVy = -abs(ballVy) * wallBoost
                if (abs(ballVy) > 130f) emitEvent(StrikePitchSoundEvent.WALL)
            }
        }

        // Cap ball velocity cleanly
        val speed = hypot(ballVx, ballVy)
        if (speed > StrikePitchPhysicsConstants.MAX_BALL_SPEED) {
            val scale = StrikePitchPhysicsConstants.MAX_BALL_SPEED / speed
            ballVx *= scale
            ballVy *= scale
        }
    }

    private fun collideStriker(isP1: Boolean, emitEvent: (StrikePitchSoundEvent) -> Unit) {
        val sx = if (isP1) p1X else p2X
        val sy = if (isP1) p1Y else p2Y
        val svx = if (isP1) p1Vx else p2Vx
        val svy = if (isP1) p1Vy else p2Vy
        val sr = strikerRadius(isP1)

        val dx = ballX - sx
        val dy = ballY - sy
        val dist = hypot(dx, dy)
        val minDist = sr + ballR
        if (dist <= 0.0001f || dist >= minDist) return

        val nx = dx / dist
        val ny = dy / dist
        // Separate ball outside striker
        ballX = sx + nx * (minDist + 0.5f)
        ballY = sy + ny * (minDist + 0.5f)

        val relVx = ballVx - svx
        val relVy = ballVy - svy
        val relNormal = relVx * nx + relVy * ny

        val isDashing = if (isP1) p1DashTimer > 0f else p2DashTimer > 0f
        val hasTurbo = if (isP1) p1TurboTimer > 0f else p2TurboTimer > 0f
        val powerBoost = when {
            isDashing && hasTurbo -> 1.52f
            isDashing || hasTurbo -> 1.32f
            else -> 1.0f
        }

        if (relNormal < 0f) {
            val restitution = 0.88f
            val impulse = -(1f + restitution) * relNormal
            ballVx += impulse * nx
            ballVy += impulse * ny
        }
        // Transfer striker momentum + power boost
        ballVx = (ballVx + svx * 0.42f) * powerBoost
        ballVy = (ballVy + svy * 0.42f) * powerBoost

        // Minimum kick speed so gentle touches still move cleanly
        val newSpeed = hypot(ballVx, ballVy)
        val minKick = if (isDashing || hasTurbo) 480f else 185f
        if (newSpeed < minKick) {
            val boost = minKick / max(newSpeed, 1f)
            ballVx *= boost
            ballVy *= boost
        }

        // Tangential spin from lateral slice!
        val tangentX = -ny
        val tangentY = nx
        val lateralSpeed = svx * tangentX + svy * tangentY
        ballSpin = (ballSpin * 0.4f + (lateralSpeed / 260f)).coerceIn(-2.4f, 2.4f)

        // Track shots & saves
        if (lastTouchShotCooldown <= 0f) {
            val shootingUp = isP1 && ballVy < -240f
            val shootingDown = !isP1 && ballVy > 240f
            if (shootingUp) p1Shots++
            if (shootingDown) p2Shots++
            if (isP1 && ballY > H - 150f && svy < 80f && lastTouchIsP1 == false) p1Saves++
            if (!isP1 && ballY < 150f && svy > -80f && lastTouchIsP1 == true) p2Saves++
            lastTouchShotCooldown = 0.35f
        }
        lastTouchIsP1 = isP1
        if (hasTurbo) {
            if (isP1) p1TurboTimer = 0f else p2TurboTimer = 0f
        }

        emitEvent(if (isDashing || hasTurbo) StrikePitchSoundEvent.POWER_HIT else StrikePitchSoundEvent.HIT)
    }

    private fun collideCornerArcs(wallBoost: Float, emitEvent: (StrikePitchSoundEvent) -> Unit) {
        val pad = 4f
        val cr = StrikePitchPhysicsConstants.CORNER_RADIUS
        val maxDistFromArcCenter = (cr - ballR).coerceAtLeast(2f)
        val leftX = pad + cr
        val rightX = W - pad - cr
        val topY = pad + cr
        val botY = H - pad - cr

        val arcCenterX: Float
        val arcCenterY: Float
        when {
            ballX < leftX && ballY < topY -> {
                arcCenterX = leftX
                arcCenterY = topY
            }
            ballX > rightX && ballY < topY -> {
                arcCenterX = rightX
                arcCenterY = topY
            }
            ballX < leftX && ballY > botY -> {
                arcCenterX = leftX
                arcCenterY = botY
            }
            ballX > rightX && ballY > botY -> {
                arcCenterX = rightX
                arcCenterY = botY
            }
            else -> return
        }

        val dx = ballX - arcCenterX
        val dy = ballY - arcCenterY
        val dist = hypot(dx, dy)
        if (dist <= maxDistFromArcCenter || dist <= 0.0001f) return

        // Inward unit normal points toward the corner arc center
        val nx = -dx / dist
        val ny = -dy / dist
        ballX = arcCenterX - nx * maxDistFromArcCenter
        ballY = arcCenterY - ny * maxDistFromArcCenter

        val dot = ballVx * nx + ballVy * ny
        if (dot < 0f) {
            ballVx = (ballVx - 2f * dot * nx) * wallBoost
            ballVy = (ballVy - 2f * dot * ny) * wallBoost
            if (hypot(ballVx, ballVy) > 140f) {
                emitEvent(StrikePitchSoundEvent.WALL)
            }
        }
    }

    private fun collideCirclePost(
        cx: Float,
        cy: Float,
        cr: Float,
        restitution: Float,
        emitEvent: (StrikePitchSoundEvent) -> Unit,
        isGoalPost: Boolean = false
    ) {
        val dx = ballX - cx
        val dy = ballY - cy
        val dist = hypot(dx, dy)
        val minDist = cr + ballR
        if (dist <= 0.0001f || dist >= minDist) return
        val nx = dx / dist
        val ny = dy / dist
        ballX = cx + nx * (minDist + 0.5f)
        ballY = cy + ny * (minDist + 0.5f)
        val dot = ballVx * nx + ballVy * ny
        if (dot < 0f) {
            ballVx -= (1f + restitution) * dot * nx
            ballVy -= (1f + restitution) * dot * ny
            emitEvent(if (isGoalPost) StrikePitchSoundEvent.POST else StrikePitchSoundEvent.WALL)
        }
    }

    private fun buildTrailList(): List<StrikePitchTrailPoint> {
        if (trailCount == 0) return emptyList()
        val list = ArrayList<StrikePitchTrailPoint>(trailCount)
        val start = if (trailCount < trailCap) 0 else trailHead
        for (i in 0 until trailCount) {
            val idx = (start + i) % trailCap
            list.add(StrikePitchTrailPoint(trailX[idx], trailY[idx]))
        }
        return list
    }

    private fun scoreGoal(byP1: Boolean, emitEvent: (StrikePitchSoundEvent) -> Unit) {
        if (goalCelebrationTimer > 0f) return
        if (byP1) p1Score++ else p2Score++
        lastGoalByP1 = byP1
        goalSeq++
        goalCelebrationTimer = StrikePitchPhysicsConstants.GOAL_CELEBRATION_SEC
        frozenGoalTrail = buildTrailList()
        emitEvent(StrikePitchSoundEvent.GOAL)
    }

    private fun checkMatchCompletion(emitEvent: (StrikePitchSoundEvent) -> Unit): Boolean {
        if (isGoldenGoal && p1Score != p2Score) {
            finished = true
            p1Won = p1Score > p2Score
            finishReason = "Golden Goal"
            emitEvent(StrikePitchSoundEvent.FULLTIME)
            return true
        }
        val target = matchFormat.targetGoals
        if (target > 0 && (p1Score >= target || p2Score >= target)) {
            finished = true
            p1Won = p1Score > p2Score
            finishReason = "First to $target"
            emitEvent(StrikePitchSoundEvent.FULLTIME)
            return true
        }
        return false
    }

    private fun stepPowerUps(dt: Float, emitEvent: (StrikePitchSoundEvent) -> Unit) {
        val current = orb
        if (current == null) {
            powerUpCooldown -= dt
            if (powerUpCooldown <= 0f) {
                val allTypes = StrikePitchPowerUpType.entries
                val picked = allTypes[random.nextInt(allTypes.size)]
                val ox = 72f + random.nextFloat() * (W - 144f)
                val oy = halfH + (random.nextFloat() - 0.5f) * 90f
                orb = StrikePitchOrbState(type = picked, x = ox, y = oy)
                orbPulsePhase = 0f
                powerUpCooldown = StrikePitchPhysicsConstants.POWERUP_SPAWN_INTERVAL_SEC
            }
        } else {
            orbPulsePhase = (orbPulsePhase + dt * 4.5f) % (2f * PI.toFloat())
            val dP1 = hypot(p1X - current.x, p1Y - current.y)
            val dP2 = hypot(p2X - current.x, p2Y - current.y)
            val dBall = hypot(ballX - current.x, ballY - current.y)
            val collectorIsP1: Boolean? = when {
                dP1 <= strikerRadius(true) + 18f -> true
                dP2 <= strikerRadius(false) + 18f -> false
                dBall <= ballR + 18f -> lastTouchIsP1 ?: (ballVy < 0f)
                else -> null
            }
            if (collectorIsP1 != null) {
                applyPowerUp(current.type, collectorIsP1)
                orb = null
                orbPulsePhase = 0f
                powerUpCooldown = StrikePitchPhysicsConstants.POWERUP_SPAWN_INTERVAL_SEC
                emitEvent(StrikePitchSoundEvent.POWERUP)
            }
        }
    }

    private fun applyPowerUp(type: StrikePitchPowerUpType, toP1: Boolean) {
        when (type) {
            StrikePitchPowerUpType.GIANT_STRIKER -> {
                if (toP1) p1BigTimer = 7.0f else p2BigTimer = 7.0f
            }
            StrikePitchPowerUpType.ICE_FREEZE -> {
                if (toP1) p2FreezeTimer = 4.5f else p1FreezeTimer = 4.5f
            }
            StrikePitchPowerUpType.GOAL_BARRIER -> {
                if (toP1) p1BarrierTimer = 6.5f else p2BarrierTimer = 6.5f
            }
            StrikePitchPowerUpType.POWER_SHOT -> {
                if (toP1) p1TurboTimer = 8.0f else p2TurboTimer = 8.0f
            }
        }
    }

    /** Copies live engine state into [out] without allocating any objects. */
    fun writeTo(out: StrikePitchRenderState) {
        out.seq = seq
        out.ballX = ballX
        out.ballY = ballY
        out.ballVx = ballVx
        out.ballVy = ballVy
        out.ballSpin = ballSpin
        out.p1X = p1X
        out.p1Y = p1Y
        out.p2X = p2X
        out.p2Y = p2Y
        out.p1Score = p1Score
        out.p2Score = p2Score
        out.p1Shots = p1Shots
        out.p2Shots = p2Shots
        out.p1Saves = p1Saves
        out.p2Saves = p2Saves
        out.p1DashCharge = p1DashCharge
        out.p2DashCharge = p2DashCharge
        out.p1DashTimer = p1DashTimer
        out.p2DashTimer = p2DashTimer
        out.p1BigTimer = p1BigTimer
        out.p2BigTimer = p2BigTimer
        out.p1FreezeTimer = p1FreezeTimer
        out.p2FreezeTimer = p2FreezeTimer
        out.p1BarrierTimer = p1BarrierTimer
        out.p2BarrierTimer = p2BarrierTimer
        out.p1TurboTimer = p1TurboTimer
        out.p2TurboTimer = p2TurboTimer
        val currentOrb = orb
        if (currentOrb != null) {
            out.orbTypeOrdinal = currentOrb.type.ordinal
            out.orbX = currentOrb.x
            out.orbY = currentOrb.y
            out.orbPulsePhase = orbPulsePhase
        } else {
            out.orbTypeOrdinal = -1
        }
        out.timeRemainingSec = timeRemainingSec
        out.isGoldenGoal = isGoldenGoal
        out.goalCelebrationTimer = goalCelebrationTimer
        out.lastGoalByP1 = lastGoalByP1
        out.goalSeq = goalSeq
        out.finished = finished
        out.p1Won = p1Won
        out.finishReason = finishReason
        out.copyTrailFrom(trailX, trailY, trailHead, trailCount, trailCap)
    }

    fun snapshot(): StrikePitchSnapshot = StrikePitchSnapshot(
        seq = seq,
        hostTimestampMs = System.currentTimeMillis(),
        ballX = ballX,
        ballY = ballY,
        ballVx = ballVx,
        ballVy = ballVy,
        ballSpin = ballSpin,
        p1X = p1X,
        p1Y = p1Y,
        p1Vx = p1Vx,
        p1Vy = p1Vy,
        p2X = p2X,
        p2Y = p2Y,
        p2Vx = p2Vx,
        p2Vy = p2Vy,
        p1Score = p1Score,
        p2Score = p2Score,
        p1Shots = p1Shots,
        p2Shots = p2Shots,
        p1Saves = p1Saves,
        p2Saves = p2Saves,
        p1DashCharge = p1DashCharge,
        p2DashCharge = p2DashCharge,
        p1DashTimer = p1DashTimer,
        p2DashTimer = p2DashTimer,
        p1BigTimer = p1BigTimer,
        p2BigTimer = p2BigTimer,
        p1FreezeTimer = p1FreezeTimer,
        p2FreezeTimer = p2FreezeTimer,
        p1BarrierTimer = p1BarrierTimer,
        p2BarrierTimer = p2BarrierTimer,
        p1TurboTimer = p1TurboTimer,
        p2TurboTimer = p2TurboTimer,
        orb = orb?.copy(pulsePhase = orbPulsePhase),
        timeRemainingSec = timeRemainingSec,
        isGoldenGoal = isGoldenGoal,
        goalCelebrationTimer = goalCelebrationTimer,
        lastGoalByP1 = lastGoalByP1,
        goalSeq = goalSeq,
        finished = finished,
        p1Won = p1Won,
        finishReason = finishReason,
        replayTrail = if (goalCelebrationTimer > 0f) frozenGoalTrail else buildTrailList()
    )

    companion object {
        /** Converts local screen-space pitch coords (bottom-attacking) into Host canonical coords. */
        fun toHostCoords(x: Float, y: Float, isGuestPerspective: Boolean): Pair<Float, Float> =
            if (isGuestPerspective) {
                (StrikePitchPhysicsConstants.PITCH_W - x) to (StrikePitchPhysicsConstants.PITCH_H - y)
            } else {
                x to y
            }

        /** Smoothly interpolates a Guest visual snapshot toward the latest Host snapshot. */
        fun blendSnapshots(
            current: StrikePitchSnapshot,
            target: StrikePitchSnapshot,
            alpha: Float
        ): StrikePitchSnapshot {
            val t = alpha.coerceIn(0.15f, 1f)
            fun lerp(a: Float, b: Float) = a + (b - a) * t
            // Snap cleanly if goal kickoff jumped across the field
            val jumpDist = hypot(target.ballX - current.ballX, target.ballY - current.ballY)
            val snapBall = jumpDist > 110f || target.goalSeq != current.goalSeq
            return target.copy(
                ballX = if (snapBall) target.ballX else lerp(current.ballX, target.ballX),
                ballY = if (snapBall) target.ballY else lerp(current.ballY, target.ballY),
                p1X = lerp(current.p1X, target.p1X),
                p1Y = lerp(current.p1Y, target.p1Y),
                p2X = lerp(current.p2X, target.p2X),
                p2Y = lerp(current.p2Y, target.p2Y)
            )
        }
    }
}

/**
 * Pure Kotlin mutable state holder updated every physics frame with zero heap allocations.
 * Read inside the Compose Canvas draw phase (invalidated via a separate draw-only frame tick)
 * so 60fps movement never triggers full-screen recomposition.
 */
class StrikePitchRenderState {
    var seq: Int = 0
    var ballX: Float = StrikePitchPhysicsConstants.PITCH_W / 2f
    var ballY: Float = StrikePitchPhysicsConstants.HALF_H
    var ballVx: Float = 0f
    var ballVy: Float = 0f
    var ballSpin: Float = 0f
    var p1X: Float = StrikePitchPhysicsConstants.PITCH_W / 2f
    var p1Y: Float = StrikePitchPhysicsConstants.PITCH_H - 86f
    var p2X: Float = StrikePitchPhysicsConstants.PITCH_W / 2f
    var p2Y: Float = 86f
    var p1Score: Int = 0
    var p2Score: Int = 0
    var p1Shots: Int = 0
    var p2Shots: Int = 0
    var p1Saves: Int = 0
    var p2Saves: Int = 0
    var p1DashCharge: Float = 1f
    var p2DashCharge: Float = 1f
    var p1DashTimer: Float = 0f
    var p2DashTimer: Float = 0f
    var p1BigTimer: Float = 0f
    var p2BigTimer: Float = 0f
    var p1FreezeTimer: Float = 0f
    var p2FreezeTimer: Float = 0f
    var p1BarrierTimer: Float = 0f
    var p2BarrierTimer: Float = 0f
    var p1TurboTimer: Float = 0f
    var p2TurboTimer: Float = 0f
    var orbTypeOrdinal: Int = -1
    var orbX: Float = -1f
    var orbY: Float = -1f
    var orbPulsePhase: Float = 0f
    var timeRemainingSec: Float = 0f
    var isGoldenGoal: Boolean = false
    var goalCelebrationTimer: Float = 0f
    var lastGoalByP1: Boolean? = null
    var goalSeq: Int = 0
    var finished: Boolean = false
    var p1Won: Boolean? = null
    var finishReason: String = ""

    // Pre-allocated ball trail ring buffer (oldest -> newest order copied directly from engine).
    val trailCap: Int = 24
    val trailX: FloatArray = FloatArray(trailCap)
    val trailY: FloatArray = FloatArray(trailCap)
    var trailCount: Int = 0

    // Pre-allocated impact spark ring buffer (zero GC allocations during play).
    val sparkCap: Int = 14
    val sparkX: FloatArray = FloatArray(sparkCap)
    val sparkY: FloatArray = FloatArray(sparkCap)
    val sparkVx: FloatArray = FloatArray(sparkCap)
    val sparkVy: FloatArray = FloatArray(sparkCap)
    val sparkLife: FloatArray = FloatArray(sparkCap)
    val sparkKind: IntArray = IntArray(sparkCap)
    private var sparkCursor: Int = 0
    private var prevVx: Float = 0f
    private var prevVy: Float = 0f
    private var prevVelInitialized: Boolean = false

    fun copyTrailFrom(srcX: FloatArray, srcY: FloatArray, head: Int, count: Int, cap: Int) {
        val n = count.coerceAtMost(trailCap)
        val start = if (count < cap) 0 else head
        val offset = (count - n).coerceAtLeast(0)
        for (i in 0 until n) {
            val idx = (start + offset + i) % cap
            trailX[i] = srcX[idx]
            trailY[i] = srcY[idx]
        }
        trailCount = n
    }

    /** Smoothly interpolates toward a remote Host snapshot with zero heap allocations. */
    fun interpolateFrom(target: StrikePitchSnapshot, alpha: Float) {
        val t = alpha.coerceIn(0.15f, 1f)
        val isFirst = seq == 0
        val jumpDist = hypot(target.ballX - ballX, target.ballY - ballY)
        val snapBall = isFirst || jumpDist > 110f || target.goalSeq != goalSeq

        seq = target.seq
        ballX = if (snapBall) target.ballX else ballX + (target.ballX - ballX) * t
        ballY = if (snapBall) target.ballY else ballY + (target.ballY - ballY) * t
        ballVx = target.ballVx
        ballVy = target.ballVy
        ballSpin = target.ballSpin
        p1X = if (isFirst) target.p1X else p1X + (target.p1X - p1X) * t
        p1Y = if (isFirst) target.p1Y else p1Y + (target.p1Y - p1Y) * t
        p2X = if (isFirst) target.p2X else p2X + (target.p2X - p2X) * t
        p2Y = if (isFirst) target.p2Y else p2Y + (target.p2Y - p2Y) * t
        p1Score = target.p1Score
        p2Score = target.p2Score
        p1Shots = target.p1Shots
        p2Shots = target.p2Shots
        p1Saves = target.p1Saves
        p2Saves = target.p2Saves
        p1DashCharge = target.p1DashCharge
        p2DashCharge = target.p2DashCharge
        p1DashTimer = target.p1DashTimer
        p2DashTimer = target.p2DashTimer
        p1BigTimer = target.p1BigTimer
        p2BigTimer = target.p2BigTimer
        p1FreezeTimer = target.p1FreezeTimer
        p2FreezeTimer = target.p2FreezeTimer
        p1BarrierTimer = target.p1BarrierTimer
        p2BarrierTimer = target.p2BarrierTimer
        p1TurboTimer = target.p1TurboTimer
        p2TurboTimer = target.p2TurboTimer
        val orb = target.orb
        if (orb != null) {
            orbTypeOrdinal = orb.type.ordinal
            orbX = orb.x
            orbY = orb.y
            orbPulsePhase = orb.pulsePhase
        } else {
            orbTypeOrdinal = -1
        }
        timeRemainingSec = target.timeRemainingSec
        isGoldenGoal = target.isGoldenGoal
        goalCelebrationTimer = target.goalCelebrationTimer
        lastGoalByP1 = target.lastGoalByP1
        goalSeq = target.goalSeq
        finished = target.finished
        p1Won = target.p1Won
        finishReason = target.finishReason

        val srcTrail = target.replayTrail
        if (srcTrail.isNotEmpty()) {
            val n = srcTrail.size.coerceAtMost(trailCap)
            val start = srcTrail.size - n
            for (i in 0 until n) {
                trailX[i] = srcTrail[start + i].x
                trailY[i] = srcTrail[start + i].y
            }
            trailCount = n
        } else if (snapBall) {
            trailCount = 0
        } else {
            // Shift trail buffer for smooth local guest ribbon
            if (trailCount < trailCap) {
                trailX[trailCount] = ballX
                trailY[trailCount] = ballY
                trailCount++
            } else {
                System.arraycopy(trailX, 1, trailX, 0, trailCap - 1)
                System.arraycopy(trailY, 1, trailY, 0, trailCap - 1)
                trailX[trailCap - 1] = ballX
                trailY[trailCap - 1] = ballY
            }
        }
    }

    /** Updates impact sparks directly from the frame loop (no coroutine launch per frame). */
    fun stepSparks() {
        val vx = ballVx
        val vy = ballVy
        if (!prevVelInitialized) {
            prevVx = vx
            prevVy = vy
            prevVelInitialized = true
            return
        }
        val dvx = vx - prevVx
        val dvy = vy - prevVy
        val deltaSq = dvx * dvx + dvy * dvy
        prevVx = vx
        prevVy = vy

        for (i in 0 until sparkCap) {
            if (sparkLife[i] > 0f) {
                sparkX[i] += sparkVx[i]
                sparkY[i] += sparkVy[i]
                sparkVx[i] *= 0.86f
                sparkVy[i] *= 0.86f
                sparkLife[i] = (sparkLife[i] - 0.14f).coerceAtLeast(0f)
            }
        }

        if (deltaSq > 160_000f && goalCelebrationTimer <= 0f) {
            val nearGoalLine = ballY <= 48f || ballY >= StrikePitchPhysicsConstants.PITCH_H - 48f
            val outsideMouth = ballX < StrikePitchPhysicsConstants.GOAL_LEFT || ballX > StrikePitchPhysicsConstants.GOAL_RIGHT
            val isMiss = nearGoalLine && outsideMouth
            val burstCount = if (isMiss) 6 else 5
            val baseAngle = atan2(dvy, dvx)
            for (k in 0 until burstCount) {
                val idx = sparkCursor % sparkCap
                sparkCursor++
                val spread = (k - burstCount / 2f) * 0.52f + ((seq + k) % 3) * 0.11f
                val angle = baseAngle + spread
                val spd = if (isMiss) (4.2f + (k % 3) * 1.5f) else (3.4f + (k % 3) * 1.3f)
                sparkX[idx] = ballX
                sparkY[idx] = ballY
                sparkVx[idx] = cos(angle) * spd
                sparkVy[idx] = sin(angle) * spd
                sparkLife[idx] = 1f
                sparkKind[idx] = if (isMiss) 1 else 0
            }
        }
    }
}

