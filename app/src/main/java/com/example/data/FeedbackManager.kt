package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Unified app-wide SoundPool + VibratorManager feedback engine.
 *
 * - Synthesizes crisp 16-bit 44.1 kHz mono PCM .wav sound effects procedurally on Dispatchers.IO
 *   into `cacheDir/sfx_v1/` at startup and loads them into a low-latency SoundPool.
 * - Triggers real Android VibrationEffect waveforms via VibratorManager (API 31+) / Vibrator
 *   (older APIs) so haptics work reliably across MIUI/HyperOS/Pixel/Samsung devices.
 * - Persists Sound and Haptics toggles in SharedPreferences (both enabled by default).
 */
object FeedbackManager {
    private const val TAG = "FeedbackManager"
    private const val PREFS_NAME = "morgan_feedback_prefs"
    private const val KEY_SOUND_ENABLED = "sound_enabled"
    private const val KEY_HAPTICS_ENABLED = "haptics_enabled"
    private const val SAMPLE_RATE = 44_100
    private const val CACHE_DIR_NAME = "sfx_v1"

    private enum class Sfx(val fileName: String, val volume: Float = 0.85f) {
        DICE_ROLL("dice_roll.wav", 0.90f),
        ROLL_SIX("roll_six.wav", 0.92f),
        TOKEN_HOP("token_hop.wav", 0.88f),
        TOKEN_UNLOCK("token_unlock.wav", 0.88f),
        CAPTURE_CUT("capture_cut.wav", 0.95f),
        SAFE_STAR("safe_star.wav", 0.85f),
        HOME_REACHED("home_reached.wav", 0.92f),
        VICTORY("victory.wav", 0.95f),
        TURN_ALERT("turn_alert.wav", 0.78f),
        UI_TAP("ui_tap.wav", 0.42f),
        MSG_SENT("msg_sent.wav", 0.62f),
        MSG_RECEIVED("msg_received.wav", 0.58f)
    }

    private val initialized = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    private var vibrator: Vibrator? = null

    @Volatile
    private var soundPool: SoundPool? = null

    private val soundIds = ConcurrentHashMap<Sfx, Int>()
    private val loadedIds = ConcurrentHashMap<Int, Boolean>()

    @Volatile
    private var lastUiTapAtMs: Long = 0L

    private val _soundEnabled = MutableStateFlow(true)
    val soundEnabled: StateFlow<Boolean> = _soundEnabled.asStateFlow()

    private val _hapticsEnabled = MutableStateFlow(true)
    val hapticsEnabled: StateFlow<Boolean> = _hapticsEnabled.asStateFlow()

    fun init(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        val app = context.applicationContext
        appContext = app

        val sp = runCatching {
            app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }.getOrNull()
        prefs = sp
        if (sp != null) {
            _soundEnabled.value = sp.getBoolean(KEY_SOUND_ENABLED, true)
            _hapticsEnabled.value = sp.getBoolean(KEY_HAPTICS_ENABLED, true)
        }

        vibrator = resolveVibrator(app)

        val pool = runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            SoundPool.Builder()
                .setMaxStreams(6)
                .setAudioAttributes(attrs)
                .build()
        }.onFailure { err ->
            Log.w(TAG, "SoundPool unavailable on this device", err)
        }.getOrNull()

        soundPool = pool
        pool?.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                loadedIds[sampleId] = true
            }
        }

        if (pool != null) {
            scope.launch {
                prepareAndLoadAllSounds(app, pool)
            }
        }
    }

    fun get(context: Context): FeedbackManager {
        init(context)
        return this
    }

    fun setSoundEnabled(enabled: Boolean) {
        _soundEnabled.value = enabled
        runCatching {
            prefs?.edit()?.putBoolean(KEY_SOUND_ENABLED, enabled)?.apply()
        }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        _hapticsEnabled.value = enabled
        runCatching {
            prefs?.edit()?.putBoolean(KEY_HAPTICS_ENABLED, enabled)?.apply()
        }
    }

    fun toggleSound(): Boolean {
        val next = !_soundEnabled.value
        setSoundEnabled(next)
        return next
    }

    fun toggleHaptics(): Boolean {
        val next = !_hapticsEnabled.value
        setHapticsEnabled(next)
        if (next) {
            vibrateOneShot(18L, 120)
        }
        return next
    }

    // -------------------------------------------------------------------------
    // Public Game, Chat & UI Event Triggers
    // -------------------------------------------------------------------------

    fun playDiceRoll() {
        playSound(Sfx.DICE_ROLL)
        vibrateWaveform(
            timings = longArrayOf(0L, 15L, 70L, 15L, 70L, 15L, 70L, 15L),
            amplitudes = intArrayOf(0, 115, 0, 130, 0, 120, 0, 145)
        )
    }

    fun playRollSix() {
        playSound(Sfx.ROLL_SIX)
        vibrateWaveform(
            timings = longArrayOf(0L, 25L, 55L, 40L),
            amplitudes = intArrayOf(0, 165, 0, 230)
        )
    }

    fun playTokenHop(pitchBoost: Float = 1.0f) {
        playSound(Sfx.TOKEN_HOP, rate = pitchBoost.coerceIn(0.92f, 1.18f))
        vibrateOneShot(18L, 125)
    }

    fun playTokenUnlock() {
        playSound(Sfx.TOKEN_UNLOCK)
        vibrateOneShot(28L, 165)
    }

    fun playCaptureCut() {
        playSound(Sfx.CAPTURE_CUT)
        vibrateWaveform(
            timings = longArrayOf(0L, 55L, 40L, 85L),
            amplitudes = intArrayOf(0, 225, 0, 255)
        )
    }

    fun playSafeStar() {
        playSound(Sfx.SAFE_STAR)
        vibrateOneShot(24L, 150)
    }

    fun playHomeReached() {
        playSound(Sfx.HOME_REACHED)
        vibrateWaveform(
            timings = longArrayOf(0L, 30L, 50L, 35L, 50L, 65L),
            amplitudes = intArrayOf(0, 150, 0, 185, 0, 240)
        )
    }

    fun playVictory() {
        playSound(Sfx.VICTORY)
        vibrateWaveform(
            timings = longArrayOf(0L, 40L, 55L, 45L, 55L, 95L),
            amplitudes = intArrayOf(0, 180, 0, 210, 0, 255)
        )
    }

    fun playTurnAlert() {
        playSound(Sfx.TURN_ALERT)
        vibrateOneShot(22L, 140)
    }

    fun playUiTap() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastUiTapAtMs < 35L) return
        lastUiTapAtMs = now
        playSound(Sfx.UI_TAP)
        vibrateOneShot(10L, 75)
    }

    fun playMessageSent() {
        playSound(Sfx.MSG_SENT)
        vibrateOneShot(12L, 95)
    }

    fun playMessageReceived() {
        playSound(Sfx.MSG_RECEIVED)
        vibrateOneShot(10L, 70)
    }

    // -------------------------------------------------------------------------
    // Internal Playback & Haptics
    // -------------------------------------------------------------------------

    private fun playSound(sfx: Sfx, rate: Float = 1.0f) {
        if (!_soundEnabled.value) return
        val pool = soundPool ?: return
        val id = soundIds[sfx] ?: return
        if (loadedIds[id] != true) return
        runCatching {
            pool.play(id, sfx.volume, sfx.volume, 1, 0, rate)
        }
    }

    private fun vibrateOneShot(durationMs: Long, amplitude: Int) {
        if (!_hapticsEnabled.value) return
        val vib = vibrator ?: return
        runCatching {
            if (!vib.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amp = if (vib.hasAmplitudeControl()) {
                    amplitude.coerceIn(1, 255)
                } else {
                    VibrationEffect.DEFAULT_AMPLITUDE
                }
                vib.vibrate(VibrationEffect.createOneShot(durationMs.coerceAtLeast(1L), amp))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(durationMs.coerceAtLeast(1L))
            }
        }
    }

    private fun vibrateWaveform(timings: LongArray, amplitudes: IntArray) {
        if (!_hapticsEnabled.value) return
        val vib = vibrator ?: return
        runCatching {
            if (!vib.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = if (vib.hasAmplitudeControl()) {
                    VibrationEffect.createWaveform(timings, amplitudes, -1)
                } else {
                    VibrationEffect.createWaveform(timings, -1)
                }
                vib.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(timings, -1)
            }
        }
    }

    private fun resolveVibrator(context: Context): Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            mgr?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    // -------------------------------------------------------------------------
    // Procedural 16-bit 44.1 kHz Mono PCM .WAV Synthesizer
    // -------------------------------------------------------------------------

    private fun prepareAndLoadAllSounds(context: Context, pool: SoundPool) {
        val dir = File(context.cacheDir, CACHE_DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        Sfx.entries.forEach { sfx ->
            runCatching {
                val file = File(dir, sfx.fileName)
                if (!file.exists() || file.length() < 64L) {
                    val samples = synthesize(sfx)
                    writeWavFile(file, samples)
                }
                val id = pool.load(file.absolutePath, 1)
                if (id > 0) {
                    soundIds[sfx] = id
                }
            }.onFailure { err ->
                Log.w(TAG, "Failed preparing SFX ${sfx.fileName}", err)
            }
        }
    }

    private fun synthesize(sfx: Sfx): FloatArray = when (sfx) {
        Sfx.DICE_ROLL -> synthDiceRoll()
        Sfx.ROLL_SIX -> synthRollSix()
        Sfx.TOKEN_HOP -> synthTokenHop()
        Sfx.TOKEN_UNLOCK -> synthTokenUnlock()
        Sfx.CAPTURE_CUT -> synthCaptureCut()
        Sfx.SAFE_STAR -> synthSafeStar()
        Sfx.HOME_REACHED -> synthHomeReached()
        Sfx.VICTORY -> synthVictory()
        Sfx.TURN_ALERT -> synthTurnAlert()
        Sfx.UI_TAP -> synthUiTap()
        Sfx.MSG_SENT -> synthMessageSent()
        Sfx.MSG_RECEIVED -> synthMessageReceived()
    }

    /** 5 crisp wooden cup rattle clicks over ~420ms. */
    private fun synthDiceRoll(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.43f).toInt()
        val buf = FloatArray(totalSamples)
        val rng = Random(4207)
        val clickTimes = floatArrayOf(0.015f, 0.088f, 0.165f, 0.252f, 0.345f)
        val clickFreqs = floatArrayOf(1180f, 1520f, 1040f, 1680f, 1290f)
        val clickGains = floatArrayOf(0.80f, 0.92f, 0.78f, 0.96f, 0.84f)

        for (c in clickTimes.indices) {
            val start = (clickTimes[c] * SAMPLE_RATE).toInt()
            val len = (0.042f * SAMPLE_RATE).toInt()
            val freq = clickFreqs[c]
            val gain = clickGains[c]
            var lp = 0f
            for (i in 0 until len) {
                val idx = start + i
                if (idx >= totalSamples) break
                val t = i.toFloat() / SAMPLE_RATE
                val env = exp(-t * 95f) * min(1f, t / 0.0015f)
                val noise = (rng.nextFloat() * 2f - 1f)
                lp = lp * 0.55f + noise * 0.45f
                val wood = sin(2.0 * PI * freq * t).toFloat() * 0.62f +
                    sin(2.0 * PI * (freq * 1.62f) * t).toFloat() * 0.25f +
                    lp * 0.42f
                buf[idx] += wood * env * gain
            }
        }
        return normalize(buf, peak = 0.88f)
    }

    /** Bright ascending 3-note major chime (C5 -> E5 -> G5) with sparkle overtone. */
    private fun synthRollSix(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.46f).toInt()
        val buf = FloatArray(totalSamples)
        addTone(buf, startSec = 0.00f, durSec = 0.20f, freq = 523.25f, amp = 0.55f, decay = 13f, harmonic2 = 0.25f)
        addTone(buf, startSec = 0.085f, durSec = 0.22f, freq = 659.25f, amp = 0.62f, decay = 12f, harmonic2 = 0.28f)
        addTone(buf, startSec = 0.17f, durSec = 0.28f, freq = 783.99f, amp = 0.72f, decay = 9.5f, harmonic2 = 0.30f)
        addTone(buf, startSec = 0.17f, durSec = 0.25f, freq = 1046.50f, amp = 0.32f, decay = 14f, harmonic2 = 0.12f)
        return normalize(buf, peak = 0.90f)
    }

    /** Warm wooden marimba tap (~60ms) per tile hop. */
    private fun synthTokenHop(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.068f).toInt()
        val buf = FloatArray(totalSamples)
        for (i in 0 until totalSamples) {
            val t = i.toFloat() / SAMPLE_RATE
            val attack = min(1f, t / 0.002f)
            val env = exp(-t * 58f) * attack
            val freq = 420f + 190f * exp(-t * 85f)
            val body = sin(2.0 * PI * freq * t).toFloat() * 0.76f +
                sin(2.0 * PI * (freq * 2.75f) * t).toFloat() * 0.24f * exp(-t * 110f)
            buf[i] = body * env
        }
        return normalize(buf, peak = 0.85f)
    }

    /** Bright upward 2-note wooden pluck when a token unlocks from base. */
    private fun synthTokenUnlock(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.22f).toInt()
        val buf = FloatArray(totalSamples)
        addTone(buf, startSec = 0.00f, durSec = 0.11f, freq = 440f, amp = 0.58f, decay = 26f, harmonic2 = 0.22f)
        addTone(buf, startSec = 0.065f, durSec = 0.15f, freq = 659.25f, amp = 0.76f, decay = 20f, harmonic2 = 0.26f)
        return normalize(buf, peak = 0.88f)
    }

    /** Punchy low sub-thump + sharp descending knockout crunch (~270ms). */
    private fun synthCaptureCut(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.28f).toInt()
        val buf = FloatArray(totalSamples)
        val rng = Random(9911)
        var phase = 0.0
        var lp = 0f
        for (i in 0 until totalSamples) {
            val t = i.toFloat() / SAMPLE_RATE
            // Sub-bass punch dropping 155 Hz -> 42 Hz
            val subFreq = 42f + 115f * exp(-t * 24f)
            phase += 2.0 * PI * subFreq / SAMPLE_RATE
            val subEnv = exp(-t * 14f) * min(1f, t / 0.002f)
            val sub = sin(phase).toFloat() * subEnv * 0.92f

            // Sharp impact crunch in first 120ms
            val noise = rng.nextFloat() * 2f - 1f
            lp = lp * 0.42f + noise * 0.58f
            val crunchEnv = exp(-t * 32f) * min(1f, t / 0.001f)
            val crunch = tanh((lp * 1.9f).toDouble()).toFloat() * crunchEnv * 0.55f

            // Descending knockout buzz
            val dropFreq = 520f * exp(-t * 7.5f)
            val drop = sin(2.0 * PI * dropFreq * t).toFloat() * exp(-t * 17f) * 0.34f

            buf[i] = sub + crunch + drop
        }
        return normalize(buf, peak = 0.94f)
    }

    /** Soft crystalline bell ding for Safe Stars. */
    private fun synthSafeStar(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.34f).toInt()
        val buf = FloatArray(totalSamples)
        addTone(buf, startSec = 0.00f, durSec = 0.32f, freq = 1046.50f, amp = 0.60f, decay = 10f, harmonic2 = 0.35f)
        addTone(buf, startSec = 0.00f, durSec = 0.24f, freq = 1567.98f, amp = 0.34f, decay = 13f, harmonic2 = 0.15f)
        addTone(buf, startSec = 0.045f, durSec = 0.26f, freq = 2093.00f, amp = 0.24f, decay = 15f, harmonic2 = 0.08f)
        return normalize(buf, peak = 0.84f)
    }

    /** Triumphant ascending 4-note fanfare when reaching Home. */
    private fun synthHomeReached(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.56f).toInt()
        val buf = FloatArray(totalSamples)
        addTone(buf, startSec = 0.00f, durSec = 0.16f, freq = 523.25f, amp = 0.52f, decay = 15f, harmonic2 = 0.25f)
        addTone(buf, startSec = 0.085f, durSec = 0.16f, freq = 659.25f, amp = 0.58f, decay = 14f, harmonic2 = 0.25f)
        addTone(buf, startSec = 0.17f, durSec = 0.18f, freq = 783.99f, amp = 0.65f, decay = 13f, harmonic2 = 0.28f)
        addTone(buf, startSec = 0.26f, durSec = 0.30f, freq = 1046.50f, amp = 0.80f, decay = 8.5f, harmonic2 = 0.30f)
        addTone(buf, startSec = 0.26f, durSec = 0.28f, freq = 783.99f, amp = 0.32f, decay = 9.5f, harmonic2 = 0.12f)
        return normalize(buf, peak = 0.90f)
    }

    /** Celebratory 4-note victory fanfare with warm major chord sustain. */
    private fun synthVictory(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.78f).toInt()
        val buf = FloatArray(totalSamples)
        addTone(buf, startSec = 0.00f, durSec = 0.18f, freq = 523.25f, amp = 0.50f, decay = 13f, harmonic2 = 0.28f)
        addTone(buf, startSec = 0.10f, durSec = 0.18f, freq = 659.25f, amp = 0.56f, decay = 12f, harmonic2 = 0.28f)
        addTone(buf, startSec = 0.20f, durSec = 0.20f, freq = 783.99f, amp = 0.62f, decay = 11f, harmonic2 = 0.28f)
        // Final radiant C-major chord
        addTone(buf, startSec = 0.31f, durSec = 0.46f, freq = 1046.50f, amp = 0.72f, decay = 5.5f, harmonic2 = 0.24f)
        addTone(buf, startSec = 0.31f, durSec = 0.44f, freq = 783.99f, amp = 0.40f, decay = 6.2f, harmonic2 = 0.15f)
        addTone(buf, startSec = 0.31f, durSec = 0.42f, freq = 659.25f, amp = 0.36f, decay = 6.5f, harmonic2 = 0.12f)
        return normalize(buf, peak = 0.92f)
    }

    /** Gentle double-pop when it becomes the local player's turn. */
    private fun synthTurnAlert(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.19f).toInt()
        val buf = FloatArray(totalSamples)
        addTone(buf, startSec = 0.00f, durSec = 0.08f, freq = 587.33f, amp = 0.55f, decay = 32f, harmonic2 = 0.15f)
        addTone(buf, startSec = 0.075f, durSec = 0.11f, freq = 783.99f, amp = 0.70f, decay = 26f, harmonic2 = 0.18f)
        return normalize(buf, peak = 0.78f)
    }

    /** Ultra-crisp subtle tactile UI click (~24ms). */
    private fun synthUiTap(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.026f).toInt()
        val buf = FloatArray(totalSamples)
        for (i in 0 until totalSamples) {
            val t = i.toFloat() / SAMPLE_RATE
            val env = exp(-t * 170f) * min(1f, t / 0.001f)
            val freq = 960f - 320f * (t / 0.026f)
            buf[i] = sin(2.0 * PI * freq * t).toFloat() * env
        }
        return normalize(buf, peak = 0.65f)
    }

    /** Soft upward pop when sending a chat message (~75ms). */
    private fun synthMessageSent(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.078f).toInt()
        val buf = FloatArray(totalSamples)
        var phase = 0.0
        for (i in 0 until totalSamples) {
            val t = i.toFloat() / SAMPLE_RATE
            val env = exp(-t * 42f) * min(1f, t / 0.003f)
            val freq = 520f + 340f * (1f - exp(-t * 36f))
            phase += 2.0 * PI * freq / SAMPLE_RATE
            buf[i] = (sin(phase).toFloat() * 0.85f + sin(phase * 2.0).toFloat() * 0.15f) * env
        }
        return normalize(buf, peak = 0.75f)
    }

    /** Muted gentle downward blip when receiving an incoming chat message (~85ms). */
    private fun synthMessageReceived(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.088f).toInt()
        val buf = FloatArray(totalSamples)
        var phase = 0.0
        for (i in 0 until totalSamples) {
            val t = i.toFloat() / SAMPLE_RATE
            val env = exp(-t * 36f) * min(1f, t / 0.004f)
            val freq = 660f - 210f * (1f - exp(-t * 28f))
            phase += 2.0 * PI * freq / SAMPLE_RATE
            buf[i] = sin(phase).toFloat() * env
        }
        return normalize(buf, peak = 0.70f)
    }

    private fun addTone(
        buf: FloatArray,
        startSec: Float,
        durSec: Float,
        freq: Float,
        amp: Float,
        decay: Float,
        harmonic2: Float = 0.2f
    ) {
        val start = (startSec * SAMPLE_RATE).toInt()
        val len = (durSec * SAMPLE_RATE).toInt()
        for (i in 0 until len) {
            val idx = start + i
            if (idx >= buf.size) break
            val t = i.toFloat() / SAMPLE_RATE
            val attack = min(1f, t / 0.004f)
            val env = exp(-t * decay) * attack
            val wave = sin(2.0 * PI * freq * t).toFloat() +
                sin(2.0 * PI * freq * 2.0 * t).toFloat() * harmonic2
            buf[idx] += wave * env * amp
        }
    }

    private fun normalize(buf: FloatArray, peak: Float = 0.9f): FloatArray {
        var maxAbs = 0.0001f
        for (v in buf) {
            val a = kotlin.math.abs(v)
            if (a > maxAbs) maxAbs = a
        }
        val scale = peak / maxAbs
        for (i in buf.indices) {
            buf[i] = (buf[i] * scale).coerceIn(-1f, 1f)
        }
        return buf
    }

    private fun writeWavFile(file: File, samples: FloatArray) {
        val numSamples = samples.size
        val dataSize = numSamples * 2
        val byteRate = SAMPLE_RATE * 2
        val totalDataLen = 36 + dataSize

        BufferedOutputStream(FileOutputStream(file)).use { out ->
            fun writeString(s: String) {
                for (ch in s) out.write(ch.code)
            }
            fun writeIntLE(v: Int) {
                out.write(v and 0xFF)
                out.write((v shr 8) and 0xFF)
                out.write((v shr 16) and 0xFF)
                out.write((v shr 24) and 0xFF)
            }
            fun writeShortLE(v: Int) {
                out.write(v and 0xFF)
                out.write((v shr 8) and 0xFF)
            }

            // RIFF header
            writeString("RIFF")
            writeIntLE(totalDataLen)
            writeString("WAVE")

            // fmt subchunk (PCM = 1, Mono = 1, 16-bit)
            writeString("fmt ")
            writeIntLE(16)
            writeShortLE(1)
            writeShortLE(1)
            writeIntLE(SAMPLE_RATE)
            writeIntLE(byteRate)
            writeShortLE(2)
            writeShortLE(16)

            // data subchunk
            writeString("data")
            writeIntLE(dataSize)
            for (i in 0 until numSamples) {
                val pcm = (samples[i] * 32767f).toInt().coerceIn(-32768, 32767)
                writeShortLE(pcm)
            }
        }
    }
}
