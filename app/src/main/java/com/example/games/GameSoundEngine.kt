package com.example.games

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.util.Log
import com.example.data.FeedbackManager
import com.example.data.feedback.FeedbackLevel
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Tight, zero-latency in-memory [SoundPool] SFX engine for Morgan's board games.
 *
 * Design invariants:
 * - Strictly `USAGE_GAME` + `CONTENT_TYPE_SONIFICATION`, `maxStreams = 8`.
 * - NEVER uses `MediaPlayer` for short game SFX and NEVER requests exclusive `AudioFocus`
 *   so Agora Voice, Smart Auto-Ducking, and Room DJ play uninterrupted.
 * - Pre-loads tightly trimmed (0ms leading silence) 16-bit mono 44.1 kHz PCM WAV cues
 *   into RAM once per game entry so UI/animation triggers execute in <1ms.
 */
object GameSoundEngine {
    private const val TAG = "GameSoundEngine"
    private const val SAMPLE_RATE = 44_100
    private const val CACHE_DIR_NAME = "game_sfx_v1"

    enum class GameSfxCue(
        val fileName: String,
        val baseVolume: Float
    ) {
        DICE_SHAKE("cue_dice_shake.wav", 0.90f),
        DICE_LAND("cue_dice_land.wav", 0.94f),
        TOKEN_HOP("cue_token_hop.wav", 0.88f),
        TOKEN_CAPTURE("cue_token_capture.wav", 0.96f),
        TOKEN_HOME("cue_token_home.wav", 0.94f),
        LADDER_CLIMB("cue_ladder_climb.wav", 0.92f),
        SNAKE_SLIDE("cue_snake_slide.wav", 0.92f),
        LINE_DRAW("cue_line_draw.wav", 0.88f),
        BOX_CLAIM("cue_box_claim.wav", 0.94f),
        CHESS_MOVE("cue_chess_move.wav", 0.90f),
        TURN_CHIME("cue_turn_chime.wav", 0.82f)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initStarted = AtomicBoolean(false)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var soundPool: SoundPool? = null

    private data class PendingCue(
        val cue: GameSfxCue,
        val rate: Float,
        val volumeScale: Float,
        val isRemote: Boolean,
        val queuedAtMs: Long
    )

    private val cueToSampleId = ConcurrentHashMap<GameSfxCue, Int>()
    private val loadedSampleIds = ConcurrentHashMap<Int, Boolean>()
    private val pendingCuesLock = Any()
    private val pendingCues = ArrayDeque<PendingCue>()

    fun warmUp(context: Context) {
        val app = context.applicationContext
        appContext = app
        FeedbackManager.initHapticsOnly(app)
        if (!initStarted.compareAndSet(false, true)) return

        scope.launch {
            val pool = runCatching {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                SoundPool.Builder()
                    .setMaxStreams(8)
                    .setAudioAttributes(attrs)
                    .build()
            }.onFailure { err ->
                Log.w(TAG, "SoundPool unavailable", err)
            }.getOrNull()

            if (pool == null) {
                initStarted.set(false)
                return@launch
            }

            soundPool = pool
            pool.setOnLoadCompleteListener { _, sampleId, status ->
                if (status == 0) {
                    loadedSampleIds[sampleId] = true
                    drainPendingCues(sampleId)
                } else {
                    Log.d(TAG, "Failed loading sampleId=$sampleId status=$status")
                }
            }

            val dir = File(app.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
            for (cue in GameSfxCue.entries) {
                runCatching {
                    val wavFile = File(dir, cue.fileName)
                    if (!wavFile.exists() || wavFile.length() < 64L) {
                        val pcm = synthesizeCuePcm(cue)
                        writeWavFile(wavFile, pcm)
                    }
                    val sampleId = pool.load(wavFile.absolutePath, 1)
                    if (sampleId > 0) {
                        cueToSampleId[cue] = sampleId
                    }
                }.onFailure { err ->
                    Log.w(TAG, "Failed preparing ${cue.name}: ${err.message}")
                }
            }
        }
    }

    fun play(
        cue: GameSfxCue,
        rate: Float = 1.0f,
        volumeScale: Float = 1.0f,
        isRemote: Boolean = false
    ) {
        if (!isPlaybackAllowed()) return
        val pool = soundPool ?: run {
            enqueuePendingCue(cue, rate, volumeScale, isRemote)
            appContext?.let { warmUp(it) }
            return
        }
        val sampleId = cueToSampleId[cue] ?: run {
            enqueuePendingCue(cue, rate, volumeScale, isRemote)
            return
        }
        if (loadedSampleIds[sampleId] != true) {
            enqueuePendingCue(cue, rate, volumeScale, isRemote)
            return
        }

        val gain = computeGain(cue.baseVolume, volumeScale, isRemote)
        if (gain <= 0.001f) return

        val priority = when (cue) {
            GameSfxCue.TOKEN_CAPTURE, GameSfxCue.TOKEN_HOME, GameSfxCue.BOX_CLAIM -> 3
            GameSfxCue.DICE_LAND, GameSfxCue.LADDER_CLIMB, GameSfxCue.SNAKE_SLIDE -> 2
            else -> 1
        }
        runCatching {
            pool.play(
                sampleId,
                gain,
                gain,
                priority,
                0,
                rate.coerceIn(0.5f, 2.0f)
            )
        }
    }

    fun playTokenHop(stepIndex: Int, isRemote: Boolean = false) {
        play(
            cue = GameSfxCue.TOKEN_HOP,
            rate = hopPlaybackRate(stepIndex),
            volumeScale = if (isRemote) 0.72f else 1.0f,
            isRemote = isRemote
        )
    }

    fun hopPlaybackRate(stepIndex: Int): Float =
        (1.0f + stepIndex.coerceAtLeast(0) * 0.03f).coerceIn(1.0f, 1.48f)

    fun stopAllStreams() {
        val pool = soundPool ?: return
        runCatching { pool.autoPause() }
    }

    private fun isPlaybackAllowed(): Boolean {
        if (!FeedbackManager.soundEnabled.value) return false
        val prefs = FeedbackManager.preferencesState.value
        if (prefs.gameLevel == FeedbackLevel.OFF) return false
        val env = FeedbackManager.environment.value
        if (env.isMicRecording) return false
        return true
    }

    private fun computeGain(baseVolume: Float, volumeScale: Float, isRemote: Boolean): Float {
        val prefs = FeedbackManager.preferencesState.value
        val env = FeedbackManager.environment.value
        val levelScale = when (prefs.gameLevel) {
            FeedbackLevel.OFF -> 0f
            FeedbackLevel.WHISPER -> 0.55f
            FeedbackLevel.SOFT -> 0.85f
            FeedbackLevel.CLEAR -> 1.0f
        }
        val voiceDuck = if (env.inLiveVoiceCall) 0.20f else 1.0f
        val originScale = if (isRemote) 0.65f else 1.0f
        return (baseVolume * volumeScale * levelScale * voiceDuck * originScale).coerceIn(0f, 1f)
    }

    private fun enqueuePendingCue(
        cue: GameSfxCue,
        rate: Float,
        volumeScale: Float,
        isRemote: Boolean
    ) {
        val now = android.os.SystemClock.elapsedRealtime()
        synchronized(pendingCuesLock) {
            while (pendingCues.size >= 4) {
                pendingCues.removeFirst()
            }
            pendingCues.addLast(PendingCue(cue, rate, volumeScale, isRemote, now))
        }
    }

    private fun drainPendingCues(loadedSampleId: Int) {
        val now = android.os.SystemClock.elapsedRealtime()
        val readyToPlay = mutableListOf<PendingCue>()
        synchronized(pendingCuesLock) {
            val iter = pendingCues.iterator()
            while (iter.hasNext()) {
                val pending = iter.next()
                if (now - pending.queuedAtMs > 400L) {
                    iter.remove()
                } else if (cueToSampleId[pending.cue] == loadedSampleId) {
                    readyToPlay.add(pending)
                    iter.remove()
                }
            }
        }
        readyToPlay.forEach { p ->
            play(cue = p.cue, rate = p.rate, volumeScale = p.volumeScale, isRemote = p.isRemote)
        }
    }

    // -------------------------------------------------------------------------
    // Tightly Trimmed (0ms Attack, <= 300ms) Procedural PCM Foley Synthesizer
    // -------------------------------------------------------------------------

    private fun synthesizeCuePcm(cue: GameSfxCue): ShortArray {
        return when (cue) {
            GameSfxCue.DICE_SHAKE -> renderDiceShake()
            GameSfxCue.DICE_LAND -> renderDiceLand()
            GameSfxCue.TOKEN_HOP -> renderTokenHop()
            GameSfxCue.TOKEN_CAPTURE -> renderTokenCapture()
            GameSfxCue.TOKEN_HOME -> renderTokenHome()
            GameSfxCue.LADDER_CLIMB -> renderLadderClimb()
            GameSfxCue.SNAKE_SLIDE -> renderSnakeSlide()
            GameSfxCue.LINE_DRAW -> renderLineDraw()
            GameSfxCue.BOX_CLAIM -> renderBoxClaim()
            GameSfxCue.CHESS_MOVE -> renderChessMove()
            GameSfxCue.TURN_CHIME -> renderTurnChime()
        }
    }

    private fun renderDiceShake(): ShortArray {
        val dur = 0.165f
        val n = (SAMPLE_RATE * dur).toInt()
        val out = ShortArray(n)
        val rng = Random(101)
        val knocks = floatArrayOf(0.0f, 0.036f, 0.078f, 0.122f)
        for (i in 0 until n) {
            val t = i / SAMPLE_RATE.toFloat()
            var s = 0.0
            for (k in knocks.indices) {
                val dt = t - knocks[k]
                if (dt in 0f..0.042f) {
                    val env = exp(-dt * 92.0)
                    val tone = sin(2.0 * PI * (480.0 + k * 75.0) * dt) * 0.62 +
                        sin(2.0 * PI * (1280.0 + k * 90.0) * dt) * 0.25 +
                        (rng.nextDouble() * 2.0 - 1.0) * 0.34
                    s += env * tone * (0.76 - k * 0.08)
                }
            }
            out[i] = clampSample(s * 0.72)
        }
        return out
    }

    private fun renderDiceLand(): ShortArray {
        val dur = 0.115f
        val n = (SAMPLE_RATE * dur).toInt()
        val out = ShortArray(n)
        val rng = Random(202)
        for (i in 0 until n) {
            val t = i / SAMPLE_RATE.toFloat()
            val thudEnv = exp(-t * 48.0)
            val clickEnv = exp(-t * 170.0)
            val thudFreq = 190.0 * exp(-t * 18.0) + 78.0
            val thud = sin(2.0 * PI * thudFreq * t) * thudEnv * 0.75
            val woodClick = (sin(2.0 * PI * 980.0 * t) * 0.45 + (rng.nextDouble() * 2.0 - 1.0) * 0.35) * clickEnv
            val settleBounce = if (t > 0.042f) {
                val dt = t - 0.042f
                sin(2.0 * PI * 240.0 * dt) * exp(-dt * 88.0) * 0.30
            } else {
                0.0
            }
            out[i] = clampSample((thud + woodClick + settleBounce) * 0.88)
        }
        return out
    }

    private fun renderTokenHop(): ShortArray {
        val dur = 0.072f
        val n = (SAMPLE_RATE * dur).toInt()
        val out = ShortArray(n)
        for (i in 0 until n) {
            val t = i / SAMPLE_RATE.toFloat()
            val env = exp(-t * 72.0)
            val transient = exp(-t * 240.0)
            val pitch = 520.0 + 180.0 * exp(-t * 60.0)
            val body = sin(2.0 * PI * pitch * t) * 0.68 +
                sin(2.0 * PI * pitch * 2.04 * t) * 0.24
            val tap = sin(2.0 * PI * 1450.0 * t) * transient * 0.28
            out[i] = clampSample((body * env + tap) * 0.84)
        }
        return out
    }

    private fun renderTokenCapture(): ShortArray {
        val dur = 0.175f
        val n = (SAMPLE_RATE * dur).toInt()
        val out = ShortArray(n)
        val rng = Random(303)
        for (i in 0 until n) {
            val t = i / SAMPLE_RATE.toFloat()
            val slapEnv = exp(-t * 80.0)
            val popEnv = exp(-t * 34.0)
            val dropPitch = 640.0 * exp(-t * 14.0) + 140.0
            val slap = (rng.nextDouble() * 2.0 - 1.0) * slapEnv * 0.45
            val pop = (sin(2.0 * PI * dropPitch * t) + sin(2.0 * PI * dropPitch * 1.5 * t) * 0.35) * popEnv * 0.65
            out[i] = clampSample((slap + pop) * 0.86)
        }
        return out
    }

    private fun renderTokenHome(): ShortArray {
        val dur = 0.260f
        val n = (SAMPLE_RATE * dur).toInt()
        val out = ShortArray(n)
        val notes = doubleArrayOf(587.33, 739.99, 880.0, 1174.66) // D5 F#5 A5 D6
        val offsets = floatArrayOf(0.0f, 0.045f, 0.090f, 0.135f)
        for (i in 0 until n) {
            val t = i / SAMPLE_RATE.toFloat()
            var s = 0.0
            for (k in notes.indices) {
                val dt = t - offsets[k]
                if (dt >= 0f) {
                    val env = exp(-dt * 19.0)
                    s += (sin(2.0 * PI * notes[k] * dt) + sin(2.0 * PI * notes[k] * 2.0 * dt) * 0.22) * env * 0.38
                }
            }
            out[i] = clampSample(s)
        }
        return out
    }

    private fun renderLadderClimb(): ShortArray {
        val dur = 0.240f
        val n = (SAMPLE_RATE * dur).toInt()
        val out = ShortArray(n)
        val rungs = doubleArrayOf(440.0, 523.25, 659.25, 783.99, 987.77)
        val offsets = floatArrayOf(0.0f, 0.038f, 0.076f, 0.114f, 0.152f)
        for (i in 0 until n) {
            val t = i / SAMPLE_RATE.toFloat()
            var s = 0.0
            for (k in rungs.indices) {
                val dt = t - offsets[k]
                if (dt >= 0f) {
                    val env = exp(-dt * 28.0)
                    s += (sin(2.0 * PI * rungs[k] * dt) + sin(2.0 * PI * rungs[k] * 1.98 * dt) * 0.2) * env * 0.36
                }
            }
            out[i] = clampSample(s)
        }
        return out
    }

    private fun renderSnakeSlide(): ShortArray {
        val dur = 0.260f
        val n = (SAMPLE_RATE * dur).toInt()
        val out = ShortArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i / SAMPLE_RATE.toFloat()
            val norm = (t / dur).coerceIn(0f, 1f)
            val freq = 760.0 * exp(-norm * 1.55) + 165.0
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = exp(-t * 10.5) * (1.0 - norm * 0.25)
            val body = sin(phase) * 0.65 + sin(phase * 1.5) * 0.22
            out[i] = clampSample(body * env * 0.78)
        }
        return out
    }

    private fun renderLineDraw(): ShortArray {
        val dur = 0.068f
        val n = (SAMPLE_RATE * dur).toInt()
        val out = ShortArray(n)
        val rng = Random(404)
        for (i in 0 until n) {
            val t = i / SAMPLE_RATE.toFloat()
            val env = exp(-t * 82.0)
            val snap = sin(2.0 * PI * 920.0 * t) * 0.55 +
                sin(2.0 * PI * 1640.0 * t) * 0.22 +
                (rng.nextDouble() * 2.0 - 1.0) * 0.18
            out[i] = clampSample(snap * env * 0.80)
        }
        return out
    }

    private fun renderBoxClaim(): ShortArray {
        val dur = 0.205f
        val n = (SAMPLE_RATE * dur).toInt()
        val out = ShortArray(n)
        val f1 = 659.25
        val f2 = 987.77
        for (i in 0 until n) {
            val t = i / SAMPLE_RATE.toFloat()
            val env1 = exp(-t * 24.0)
            val dt2 = (t - 0.036f).coerceAtLeast(0f)
            val env2 = if (t >= 0.036f) exp(-dt2 * 18.0) else 0.0
            val s = sin(2.0 * PI * f1 * t) * env1 * 0.50 +
                (sin(2.0 * PI * f2 * dt2) + sin(2.0 * PI * f2 * 2.0 * dt2) * 0.22) * env2 * 0.52
            out[i] = clampSample(s * 0.86)
        }
        return out
    }

    private fun renderChessMove(): ShortArray {
        val dur = 0.092f
        val n = (SAMPLE_RATE * dur).toInt()
        val out = ShortArray(n)
        val rng = Random(505)
        for (i in 0 until n) {
            val t = i / SAMPLE_RATE.toFloat()
            val bodyEnv = exp(-t * 58.0)
            val clickEnv = exp(-t * 210.0)
            val body = sin(2.0 * PI * 210.0 * t) * 0.72 + sin(2.0 * PI * 425.0 * t) * 0.24
            val click = (sin(2.0 * PI * 1120.0 * t) * 0.35 + (rng.nextDouble() * 2.0 - 1.0) * 0.25) * clickEnv
            out[i] = clampSample((body * bodyEnv + click) * 0.88)
        }
        return out
    }

    private fun renderTurnChime(): ShortArray {
        val dur = 0.180f
        val n = (SAMPLE_RATE * dur).toInt()
        val out = ShortArray(n)
        for (i in 0 until n) {
            val t = i / SAMPLE_RATE.toFloat()
            val env = exp(-t * 22.0)
            val s = sin(2.0 * PI * 783.99 * t) * 0.62 +
                sin(2.0 * PI * 1174.66 * t) * 0.26
            out[i] = clampSample(s * env * 0.75)
        }
        return out
    }

    private fun clampSample(value: Double): Short {
        val shaped = tanh(value * 1.15)
        return (shaped * 31_000.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }

    private fun writeWavFile(file: File, pcm: ShortArray) {
        val dataSize = pcm.size * 2
        val byteRate = SAMPLE_RATE * 2
        val totalDataLen = dataSize + 36
        BufferedOutputStream(FileOutputStream(file)).use { os ->
            fun writeAscii(s: String) {
                os.write(s.toByteArray(Charsets.US_ASCII))
            }
            fun writeIntLE(v: Int) {
                os.write(v and 0xFF)
                os.write((v shr 8) and 0xFF)
                os.write((v shr 16) and 0xFF)
                os.write((v shr 24) and 0xFF)
            }
            fun writeShortLE(v: Int) {
                os.write(v and 0xFF)
                os.write((v shr 8) and 0xFF)
            }

            writeAscii("RIFF")
            writeIntLE(totalDataLen)
            writeAscii("WAVE")
            writeAscii("fmt ")
            writeIntLE(16) // PCM chunk size
            writeShortLE(1) // AudioFormat = PCM
            writeShortLE(1) // Mono
            writeIntLE(SAMPLE_RATE)
            writeIntLE(byteRate)
            writeShortLE(2) // BlockAlign
            writeShortLE(16) // BitsPerSample
            writeAscii("data")
            writeIntLE(dataSize)
            for (sample in pcm) {
                writeShortLE(sample.toInt())
            }
        }
    }
}
