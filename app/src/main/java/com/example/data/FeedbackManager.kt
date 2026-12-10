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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Unified app-wide SoundPool + VibratorManager feedback engine.
 *
 * Audio pipeline:
 * 1. Automatically resolves custom/CC0 `.wav`/`.ogg` resources in `app/src/main/res/raw/`
 *    by filename (`sfx_dice_roll`, `sfx_roll_six`, `sfx_token_hop`, `sfx_token_unlock`,
 *    `sfx_capture_cut`, `sfx_safe_star`, `sfx_home_entry`, `sfx_victory_fanfare`,
 *    `sfx_victory_confetti`, `sfx_emoji_pop`, `sfx_invalid_tap`, etc.).
 * 2. When any `res/raw/` asset is absent, synthesizes studio-grade 44.1 kHz 16-bit mono PCM
 *    `.wav` files into `cacheDir/sfx_v2/` using resonant band-pass Foley filtering, multi-harmonic
 *    marimba/bell synthesis, ADSR envelopes, and soft multi-tap reverb tails.
 * 3. `SoundPool` uses `maxStreams = 10` and smoothly ducks volume to `0.30f` during active Agora voice.
 *
 * Haptics pipeline:
 * - Uses `VibrationEffect.Composition` primitives (`PRIMITIVE_TICK`, `PRIMITIVE_CLICK`,
 *   `PRIMITIVE_THUD`, `PRIMITIVE_QUICK_RISE`, `PRIMITIVE_LOW_TICK`) on API 30+/31+ devices
 *   whenever `vibrator.areAllPrimitivesSupported(...)` succeeds, falling back cleanly to
 *   amplitude-shaped `VibrationEffect.createWaveform(...)` or basic one-shot patterns.
 */
object FeedbackManager {
    private const val TAG = "FeedbackManager"
    private const val PREFS_NAME = "morgan_feedback_prefs"
    private const val KEY_SOUND_ENABLED = "sound_enabled"
    private const val KEY_HAPTICS_ENABLED = "haptics_enabled"
    private const val SAMPLE_RATE = 44_100
    private const val CACHE_DIR_NAME = "sfx_v2"

    private enum class Sfx(
        val rawResName: String,
        val fileName: String,
        val volume: Float = 0.88f
    ) {
        DICE_ROLL("sfx_dice_roll", "sfx_dice_roll.wav", 0.92f),
        ROLL_SIX("sfx_roll_six", "sfx_roll_six.wav", 0.94f),
        TOKEN_HOP("sfx_token_hop", "sfx_token_hop.wav", 0.88f),
        TOKEN_UNLOCK("sfx_token_unlock", "sfx_token_unlock.wav", 0.90f),
        CAPTURE_CUT("sfx_capture_cut", "sfx_capture_cut.wav", 0.96f),
        SAFE_STAR("sfx_safe_star", "sfx_safe_star.wav", 0.88f),
        HOME_REACHED("sfx_home_entry", "sfx_home_entry.wav", 0.95f),
        VICTORY_FANFARE("sfx_victory_fanfare", "sfx_victory_fanfare.wav", 0.98f),
        VICTORY_ENCORE("sfx_victory_confetti", "sfx_victory_confetti.wav", 0.95f),
        EMOJI_POP("sfx_emoji_pop", "sfx_emoji_pop.wav", 0.78f),
        INVALID_ACTION("sfx_invalid_tap", "sfx_invalid_tap.wav", 0.72f),
        TURN_ALERT("sfx_turn_alert", "sfx_turn_alert.wav", 0.78f),
        UI_TAP("sfx_ui_tap", "sfx_ui_tap.wav", 0.42f),
        MSG_SENT("sfx_msg_sent", "sfx_msg_sent.wav", 0.62f),
        MSG_RECEIVED("sfx_msg_received", "sfx_msg_received.wav", 0.58f)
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

    @Volatile
    private var lastInvalidAtMs: Long = 0L

    @Volatile
    private var voiceDuckingActive: Boolean = false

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
                .setMaxStreams(10)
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
            vibratePrimitiveOrOneShot(
                primitiveId = VibrationEffect.Composition.PRIMITIVE_CLICK,
                primitiveScale = 0.65f,
                fallbackDurationMs = 16L,
                fallbackAmplitude = 120
            )
        }
        return next
    }

    /**
     * Smoothly ducks SoundPool SFX volume to 30% while an Agora live voice channel is active
     * so dice rolls, hops, and UI chimes never drown out voices.
     */
    fun setVoiceDucking(active: Boolean) {
        voiceDuckingActive = active
    }

    // -------------------------------------------------------------------------
    // Public Game, Chat & UI Event Triggers
    // -------------------------------------------------------------------------

    fun playDiceRoll(volumeScale: Float = 1.0f, remoteSubtleHaptic: Boolean = false) {
        playSound(Sfx.DICE_ROLL, volumeScale = volumeScale)
        if (remoteSubtleHaptic) {
            vibratePrimitiveOrOneShot(
                primitiveId = VibrationEffect.Composition.PRIMITIVE_TICK,
                primitiveScale = 0.45f,
                fallbackDurationMs = 12L,
                fallbackAmplitude = 80
            )
        } else {
            // 4 crisp descending rattle taps mimicking dice bouncing on wood
            val played = vibrateCompositionIfSupported(
                requiredPrimitives = intArrayOf(
                    VibrationEffect.Composition.PRIMITIVE_TICK,
                    VibrationEffect.Composition.PRIMITIVE_CLICK
                ),
                build = { comp ->
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.85f, 0)
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.72f, 75)
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.58f, 70)
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.44f, 65)
                }
            )
            if (!played) {
                vibrateWaveform(
                    timings = longArrayOf(0L, 16L, 68L, 14L, 64L, 12L, 60L, 10L),
                    amplitudes = intArrayOf(0, 165, 0, 135, 0, 110, 0, 88)
                )
            }
        }
    }

    fun playRollSix() {
        playSound(Sfx.ROLL_SIX)
        val played = vibrateCompositionIfSupported(
            requiredPrimitives = intArrayOf(
                VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                VibrationEffect.Composition.PRIMITIVE_CLICK
            ),
            build = { comp ->
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.85f, 0)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.80f, 55)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 45)
            }
        )
        if (!played) {
            vibrateWaveform(
                timings = longArrayOf(0L, 24L, 50L, 38L),
                amplitudes = intArrayOf(0, 170, 0, 235)
            )
        }
    }

    /**
     * Warm marimba/wooden-pawn tap with a musical +2.5% pitch rise per consecutive hop
     * (`stepIndex = 0, 1, 2, 3, 4, 5`).
     */
    fun playTokenHop(stepIndex: Int = 0) {
        val pitch = (1.0f + stepIndex.coerceIn(0, 10) * 0.025f).coerceIn(0.95f, 1.25f)
        playTokenHop(pitchBoost = pitch)
    }

    fun playTokenHop(pitchBoost: Float) {
        playSound(Sfx.TOKEN_HOP, rate = pitchBoost.coerceIn(0.92f, 1.28f))
        vibratePrimitiveOrOneShot(
            primitiveId = VibrationEffect.Composition.PRIMITIVE_TICK,
            primitiveScale = 0.65f,
            fallbackDurationMs = 16L,
            fallbackAmplitude = 120
        )
    }

    fun playTokenUnlock() {
        playSound(Sfx.TOKEN_UNLOCK)
        val played = vibrateCompositionIfSupported(
            requiredPrimitives = intArrayOf(
                VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                VibrationEffect.Composition.PRIMITIVE_CLICK
            ),
            build = { comp ->
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.72f, 0)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.88f, 55)
            }
        )
        if (!played) {
            vibrateOneShot(26L, 165)
        }
    }

    fun playCaptureCut() {
        playSound(Sfx.CAPTURE_CUT)
        val played = vibrateCompositionIfSupported(
            requiredPrimitives = intArrayOf(VibrationEffect.Composition.PRIMITIVE_THUD),
            build = { comp ->
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.85f, 0)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1.0f, 55)
            }
        )
        if (!played) {
            vibrateWaveform(
                timings = longArrayOf(0L, 45L, 40L, 75L),
                amplitudes = intArrayOf(0, 210, 0, 255)
            )
        }
    }

    fun playSafeStar() {
        playSound(Sfx.SAFE_STAR)
        vibratePrimitiveOrOneShot(
            primitiveId = VibrationEffect.Composition.PRIMITIVE_CLICK,
            primitiveScale = 0.78f,
            fallbackDurationMs = 24L,
            fallbackAmplitude = 150
        )
    }

    /**
     * Dedicated exciting Home Entry celebration chime + rising triple-pop haptics.
     */
    fun playHomeReached() {
        playSound(Sfx.HOME_REACHED)
        val played = vibrateCompositionIfSupported(
            requiredPrimitives = intArrayOf(
                VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                VibrationEffect.Composition.PRIMITIVE_CLICK,
                VibrationEffect.Composition.PRIMITIVE_THUD
            ),
            build = { comp ->
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.82f, 0)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.90f, 70)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.95f, 50)
            }
        )
        if (!played) {
            vibrateWaveform(
                timings = longArrayOf(0L, 28L, 52L, 34L, 48L, 64L),
                amplitudes = intArrayOf(0, 155, 0, 195, 0, 245)
            )
        }
    }

    /**
     * Grand celebratory Victory Fanfare + festive 4-beat haptic progression (Wave 1 confetti).
     */
    fun playVictoryFanfare() {
        playSound(Sfx.VICTORY_FANFARE)
        val played = vibrateCompositionIfSupported(
            requiredPrimitives = intArrayOf(
                VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                VibrationEffect.Composition.PRIMITIVE_CLICK,
                VibrationEffect.Composition.PRIMITIVE_THUD
            ),
            build = { comp ->
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.75f, 0)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.85f, 95)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.92f, 95)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1.0f, 110)
            }
        )
        if (!played) {
            vibrateWaveform(
                timings = longArrayOf(0L, 35L, 70L, 40L, 70L, 48L, 80L, 95L),
                amplitudes = intArrayOf(0, 170, 0, 195, 0, 220, 0, 255)
            )
        }
    }

    /** Backward-compatible alias delegating to [playVictoryFanfare]. */
    fun playVictory() = playVictoryFanfare()

    /**
     * Festive confetti-cannon pop burst + shimmering cascade chime (Wave 2 podium reveal).
     */
    fun playVictoryEncore() {
        playSound(Sfx.VICTORY_ENCORE)
        val played = vibrateCompositionIfSupported(
            requiredPrimitives = intArrayOf(
                VibrationEffect.Composition.PRIMITIVE_THUD,
                VibrationEffect.Composition.PRIMITIVE_TICK,
                VibrationEffect.Composition.PRIMITIVE_CLICK
            ),
            build = { comp ->
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.90f, 0)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.60f, 65)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.80f, 80)
            }
        )
        if (!played) {
            vibrateWaveform(
                timings = longArrayOf(0L, 42L, 55L, 24L, 65L, 38L),
                amplitudes = intArrayOf(0, 215, 0, 145, 0, 195)
            )
        }
    }

    /** Cute soft bubbly water-pop + crisp micro-tick for 6-emoji reactions. */
    fun playEmojiPop() {
        playSound(Sfx.EMOJI_POP)
        vibratePrimitiveOrOneShot(
            primitiveId = VibrationEffect.Composition.PRIMITIVE_TICK,
            primitiveScale = 0.55f,
            fallbackDurationMs = 10L,
            fallbackAmplitude = 90
        )
    }

    /** Soft muted low double-thud + double low-tick for invalid moves / locked controls. */
    fun playInvalidAction() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastInvalidAtMs < 180L) return
        lastInvalidAtMs = now
        playSound(Sfx.INVALID_ACTION)
        val played = vibrateCompositionIfSupported(
            requiredPrimitives = intArrayOf(VibrationEffect.Composition.PRIMITIVE_LOW_TICK),
            build = { comp ->
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.65f, 0)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.60f, 55)
            }
        )
        if (!played) {
            vibrateWaveform(
                timings = longArrayOf(0L, 18L, 35L, 18L),
                amplitudes = intArrayOf(0, 110, 0, 110)
            )
        }
    }

    fun playTurnAlert() {
        playSound(Sfx.TURN_ALERT)
        vibratePrimitiveOrOneShot(
            primitiveId = VibrationEffect.Composition.PRIMITIVE_CLICK,
            primitiveScale = 0.68f,
            fallbackDurationMs = 22L,
            fallbackAmplitude = 140
        )
    }

    fun playUiTap() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastUiTapAtMs < 35L) return
        lastUiTapAtMs = now
        playSound(Sfx.UI_TAP)
        vibratePrimitiveOrOneShot(
            primitiveId = VibrationEffect.Composition.PRIMITIVE_TICK,
            primitiveScale = 0.48f,
            fallbackDurationMs = 10L,
            fallbackAmplitude = 90
        )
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
    // Internal Playback & Modern Composition Haptics
    // -------------------------------------------------------------------------

    private fun playSound(sfx: Sfx, rate: Float = 1.0f, volumeScale: Float = 1.0f) {
        if (!_soundEnabled.value) return
        val pool = soundPool ?: return
        val id = soundIds[sfx] ?: return
        if (loadedIds[id] != true) return
        val effectiveVolume = (sfx.volume * volumeScale.coerceIn(0f, 1.5f) * if (voiceDuckingActive) 0.30f else 1.0f)
            .coerceIn(0f, 1f)
        runCatching {
            pool.play(id, effectiveVolume, effectiveVolume, 1, 0, rate)
        }
    }

    private fun vibratePrimitiveOrOneShot(
        primitiveId: Int,
        primitiveScale: Float,
        fallbackDurationMs: Long,
        fallbackAmplitude: Int
    ) {
        val played = vibrateCompositionIfSupported(
            requiredPrimitives = intArrayOf(primitiveId),
            build = { comp ->
                comp.addPrimitive(primitiveId, primitiveScale.coerceIn(0.1f, 1f), 0)
            }
        )
        if (!played) {
            vibrateOneShot(fallbackDurationMs, fallbackAmplitude)
        }
    }

    private fun vibrateCompositionIfSupported(
        requiredPrimitives: IntArray,
        build: (VibrationEffect.Composition) -> Unit
    ): Boolean {
        if (!_hapticsEnabled.value) return true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val vib = vibrator ?: return false
        return runCatching {
            if (!vib.hasVibrator()) return@runCatching true
            // PRIMITIVE_THUD and PRIMITIVE_LOW_TICK require API 31+
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                val needsApi31 = requiredPrimitives.any { p ->
                    p == VibrationEffect.Composition.PRIMITIVE_THUD ||
                        p == VibrationEffect.Composition.PRIMITIVE_LOW_TICK
                }
                if (needsApi31) return@runCatching false
            }
            if (!vib.areAllPrimitivesSupported(*requiredPrimitives)) {
                return@runCatching false
            }
            val comp = VibrationEffect.startComposition()
            build(comp)
            vib.vibrate(comp.compose())
            true
        }.getOrDefault(false)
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
    // Resource Loader (`res/raw/` first) + Studio 44.1 kHz PCM DSP Synthesizer
    // -------------------------------------------------------------------------

    private fun prepareAndLoadAllSounds(context: Context, pool: SoundPool) {
        val dir = File(context.cacheDir, CACHE_DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        Sfx.entries.forEach { sfx ->
            runCatching {
                // 1. Automatically pick up custom/CC0 .wav/.ogg dropped into app/src/main/res/raw/
                val rawResId = context.resources.getIdentifier(sfx.rawResName, "raw", context.packageName)
                val loadedId = if (rawResId != 0) {
                    pool.load(context, rawResId, 1)
                } else {
                    // 2. Studio-grade harmonic/Foley DSP fallback cached under cacheDir/sfx_v2/
                    val file = File(dir, sfx.fileName)
                    if (!file.exists() || file.length() < 64L) {
                        val samples = synthesize(sfx)
                        writeWavFile(file, samples)
                    }
                    pool.load(file.absolutePath, 1)
                }
                if (loadedId > 0) {
                    soundIds[sfx] = loadedId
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
        Sfx.VICTORY_FANFARE -> synthVictoryFanfare()
        Sfx.VICTORY_ENCORE -> synthVictoryEncore()
        Sfx.EMOJI_POP -> synthEmojiPop()
        Sfx.INVALID_ACTION -> synthInvalidAction()
        Sfx.TURN_ALERT -> synthTurnAlert()
        Sfx.UI_TAP -> synthUiTap()
        Sfx.MSG_SENT -> synthMessageSent()
        Sfx.MSG_RECEIVED -> synthMessageReceived()
    }

    /**
     * Realistic wooden dice clatter: 6 staggered band-pass filtered wood-knock transients
     * with slight pitch randomization + warm tabletop cavity resonance (~440ms).
     */
    private fun synthDiceRoll(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.45f).toInt()
        val buf = FloatArray(totalSamples)
        val rng = Random(7741)
        val knockTimes = floatArrayOf(0.012f, 0.072f, 0.138f, 0.210f, 0.290f, 0.365f)
        val knockFreqs = floatArrayOf(980f, 1340f, 1120f, 1510f, 1050f, 1260f)
        val knockGains = floatArrayOf(0.92f, 0.96f, 0.86f, 0.90f, 0.72f, 0.56f)

        for (k in knockTimes.indices) {
            val start = (knockTimes[k] * SAMPLE_RATE).toInt()
            val len = (0.048f * SAMPLE_RATE).toInt()
            val centerFreq = knockFreqs[k] * (0.96f + rng.nextFloat() * 0.08f)
            val gain = knockGains[k]

            // Resonant biquad band-pass filter state for authentic wood Foley transient
            val bp = BiquadBandPass(centerFreq = centerFreq, q = 3.6f)
            val bodyBp = BiquadBandPass(centerFreq = 320f + k * 25f, q = 2.4f)

            for (i in 0 until len) {
                val idx = start + i
                if (idx >= totalSamples) break
                val t = i.toFloat() / SAMPLE_RATE
                val attack = min(1f, t / 0.0012f)
                val env = exp(-t * 105f) * attack
                val impulse = (rng.nextFloat() * 2f - 1f) * (if (i < 45) 1.8f else 0.55f)
                val woodCrack = bp.process(impulse) * 1.45f
                val tableBody = bodyBp.process(impulse) * 0.65f +
                    sin(2.0 * PI * (centerFreq * 0.42f) * t).toFloat() * exp(-t * 135f) * 0.26f
                buf[idx] += (woodCrack + tableBody) * env * gain
            }
        }
        return normalize(applySoftReverb(buf, wet = 0.14f), peak = 0.90f)
    }

    /**
     * Warm glittering major-7th crystal chord swell (C5-E5-G5-B5) + bright top ping (~380ms).
     */
    private fun synthRollSix(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.42f).toInt()
        val buf = FloatArray(totalSamples)
        addBellTone(buf, startSec = 0.00f, durSec = 0.26f, freq = 523.25f, amp = 0.48f, decay = 11f)
        addBellTone(buf, startSec = 0.045f, durSec = 0.26f, freq = 659.25f, amp = 0.52f, decay = 10.5f)
        addBellTone(buf, startSec = 0.090f, durSec = 0.28f, freq = 783.99f, amp = 0.56f, decay = 9.5f)
        addBellTone(buf, startSec = 0.135f, durSec = 0.28f, freq = 987.77f, amp = 0.58f, decay = 9.0f)
        addBellTone(buf, startSec = 0.165f, durSec = 0.24f, freq = 1567.98f, amp = 0.36f, decay = 12.5f)
        return normalize(applySoftReverb(buf, wet = 0.22f), peak = 0.90f)
    }

    /**
     * Warm marimba / wooden-pawn tap (~78ms) designed to be pitch-shifted cleanly per hop.
     */
    private fun synthTokenHop(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.082f).toInt()
        val buf = FloatArray(totalSamples)
        val rng = Random(3109)
        val knockBp = BiquadBandPass(centerFreq = 1480f, q = 2.8f)
        for (i in 0 until totalSamples) {
            val t = i.toFloat() / SAMPLE_RATE
            val attack = min(1f, t / 0.0018f)
            val env = exp(-t * 48f) * attack
            val freq = 392f + 125f * exp(-t * 95f)
            val marimbaBody = sin(2.0 * PI * freq * t).toFloat() * 0.72f +
                sin(2.0 * PI * (freq * 3.98f) * t).toFloat() * 0.22f * exp(-t * 115f) +
                sin(2.0 * PI * (freq * 2.0f) * t).toFloat() * 0.14f * exp(-t * 70f)
            val malletClick = knockBp.process(rng.nextFloat() * 2f - 1f) * exp(-t * 190f) * 0.45f
            buf[i] = (marimbaBody + malletClick) * env
        }
        return normalize(buf, peak = 0.86f)
    }

    /**
     * Elastic upward wooden pop + bright two-note chime (~220ms).
     */
    private fun synthTokenUnlock(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.24f).toInt()
        val buf = FloatArray(totalSamples)
        var phase = 0.0
        for (i in 0 until (SAMPLE_RATE * 0.09f).toInt()) {
            val t = i.toFloat() / SAMPLE_RATE
            val env = exp(-t * 38f) * min(1f, t / 0.002f)
            val freq = 260f + 460f * (1f - exp(-t * 48f))
            phase += 2.0 * PI * freq / SAMPLE_RATE
            buf[i] += sin(phase).toFloat() * env * 0.65f
        }
        addMarimbaTone(buf, startSec = 0.035f, durSec = 0.14f, freq = 523.25f, amp = 0.56f, decay = 20f)
        addBellTone(buf, startSec = 0.090f, durSec = 0.15f, freq = 783.99f, amp = 0.68f, decay = 16f)
        return normalize(applySoftReverb(buf, wet = 0.16f), peak = 0.88f)
    }

    /**
     * Punchy sub-bass drop (140Hz -> 42Hz) layered with crisp metallic/wood crunch transient (~320ms).
     */
    private fun synthCaptureCut(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.33f).toInt()
        val buf = FloatArray(totalSamples)
        val rng = Random(9911)
        val crunchBp = BiquadBandPass(centerFreq = 1850f, q = 2.2f)
        var phase = 0.0
        for (i in 0 until totalSamples) {
            val t = i.toFloat() / SAMPLE_RATE
            val subFreq = 42f + 98f * exp(-t * 21f)
            phase += 2.0 * PI * subFreq / SAMPLE_RATE
            val subEnv = exp(-t * 11.5f) * min(1f, t / 0.0018f)
            val sub = sin(phase).toFloat() * subEnv * 0.96f

            val noise = rng.nextFloat() * 2f - 1f
            val filteredCrunch = crunchBp.process(noise)
            val crunchEnv = exp(-t * 34f) * min(1f, t / 0.001f)
            val crunch = tanh((filteredCrunch * 2.6f).toDouble()).toFloat() * crunchEnv * 0.68f

            val metalRing = sin(2.0 * PI * 640.0 * t).toFloat() *
                sin(2.0 * PI * 1490.0 * t).toFloat() * exp(-t * 26f) * 0.25f

            buf[i] = sub + crunch + metalRing
        }
        return normalize(applySoftReverb(buf, wet = 0.14f), peak = 0.94f)
    }

    /**
     * Pure glass-bell harmonic ring with gentle shimmer decay (~340ms).
     */
    private fun synthSafeStar(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.36f).toInt()
        val buf = FloatArray(totalSamples)
        addBellTone(buf, startSec = 0.00f, durSec = 0.34f, freq = 1046.50f, amp = 0.62f, decay = 9.5f)
        addBellTone(buf, startSec = 0.025f, durSec = 0.30f, freq = 1567.98f, amp = 0.40f, decay = 11.0f)
        addBellTone(buf, startSec = 0.060f, durSec = 0.28f, freq = 2093.00f, amp = 0.26f, decay = 13.5f)
        return normalize(applySoftReverb(buf, wet = 0.24f), peak = 0.85f)
    }

    /**
     * Dedicated Exciting Home Entry Sound (~820ms):
     * Rich triumphant 5-note rising sparkle arpeggio (C5 -> E5 -> G5 -> B5 -> C6)
     * layered with warm marimba body, crystalline high shimmer overtone, and reverberant tail.
     */
    private fun synthHomeReached(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.84f).toInt()
        val buf = FloatArray(totalSamples)
        val notes = floatArrayOf(523.25f, 659.25f, 783.99f, 987.77f, 1046.50f) // C5 E5 G5 B5 C6
        val starts = floatArrayOf(0.00f, 0.075f, 0.150f, 0.225f, 0.305f)
        val amps = floatArrayOf(0.50f, 0.55f, 0.60f, 0.65f, 0.82f)

        for (i in notes.indices) {
            val dur = if (i == notes.lastIndex) 0.50f else 0.26f
            val dec = if (i == notes.lastIndex) 5.2f else 10.5f
            addMarimbaTone(buf, startSec = starts[i], durSec = dur, freq = notes[i], amp = amps[i] * 0.72f, decay = dec)
            addBellTone(buf, startSec = starts[i], durSec = dur, freq = notes[i] * 2f, amp = amps[i] * 0.32f, decay = dec * 1.15f)
        }
        // Final warm C-major shimmer chord & sparkle overtone
        addBellTone(buf, startSec = 0.305f, durSec = 0.48f, freq = 1567.98f, amp = 0.30f, decay = 6.2f)
        addBellTone(buf, startSec = 0.340f, durSec = 0.45f, freq = 2093.00f, amp = 0.24f, decay = 7.0f)
        return normalize(applySoftReverb(buf, wet = 0.28f), peak = 0.92f)
    }

    /**
     * Grand celebratory Victory Fanfare (~1,400ms):
     * Warm brass/chime progression (C5 -> E5 -> G5 -> C6) into a triumphant major chord swell
     * with sparkling upper bells.
     */
    private fun synthVictoryFanfare(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 1.42f).toInt()
        val buf = FloatArray(totalSamples)

        // Brass-chime rising fanfare steps
        addWarmBrassChime(buf, startSec = 0.00f, durSec = 0.24f, freq = 523.25f, amp = 0.56f, decay = 7.5f)
        addWarmBrassChime(buf, startSec = 0.14f, durSec = 0.24f, freq = 659.25f, amp = 0.62f, decay = 7.2f)
        addWarmBrassChime(buf, startSec = 0.28f, durSec = 0.26f, freq = 783.99f, amp = 0.68f, decay = 6.8f)

        // Radiant final C-major chord swell (C4 bass + C5 + E5 + G5 + C6)
        addWarmBrassChime(buf, startSec = 0.44f, durSec = 0.92f, freq = 261.63f, amp = 0.44f, decay = 3.2f)
        addWarmBrassChime(buf, startSec = 0.44f, durSec = 0.92f, freq = 523.25f, amp = 0.52f, decay = 3.4f)
        addWarmBrassChime(buf, startSec = 0.44f, durSec = 0.92f, freq = 659.25f, amp = 0.50f, decay = 3.5f)
        addWarmBrassChime(buf, startSec = 0.44f, durSec = 0.92f, freq = 783.99f, amp = 0.56f, decay = 3.4f)
        addWarmBrassChime(buf, startSec = 0.44f, durSec = 0.94f, freq = 1046.50f, amp = 0.72f, decay = 3.0f)

        // Sparkly upper bell cascade during chord sustain
        addBellTone(buf, startSec = 0.50f, durSec = 0.50f, freq = 1318.51f, amp = 0.26f, decay = 5.5f)
        addBellTone(buf, startSec = 0.62f, durSec = 0.52f, freq = 1567.98f, amp = 0.28f, decay = 5.2f)
        addBellTone(buf, startSec = 0.75f, durSec = 0.58f, freq = 2093.00f, amp = 0.30f, decay = 4.6f)
        return normalize(applySoftReverb(buf, wet = 0.30f), peak = 0.93f)
    }

    /**
     * Festive Confetti-Cannon Pop Burst + Shimmering Cascade Chime (~750ms) played as Podium rises.
     */
    private fun synthVictoryEncore(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.76f).toInt()
        val buf = FloatArray(totalSamples)
        val rng = Random(2026)

        // Confetti-cannon pop transient (low thump + papery burst crackle)
        val paperBp = BiquadBandPass(centerFreq = 2600f, q = 1.6f)
        var popPhase = 0.0
        for (i in 0 until (SAMPLE_RATE * 0.18f).toInt()) {
            val t = i.toFloat() / SAMPLE_RATE
            val popFreq = 75f + 165f * exp(-t * 40f)
            popPhase += 2.0 * PI * popFreq / SAMPLE_RATE
            val popBody = sin(popPhase).toFloat() * exp(-t * 28f) * min(1f, t / 0.0015f) * 0.85f
            val paperCrackle = paperBp.process(rng.nextFloat() * 2f - 1f) * exp(-t * 22f) * 0.90f
            buf[i] += popBody + paperCrackle
        }

        // Secondary flutter crackles + shimmering high chime cascade
        val sparkleNotes = floatArrayOf(1046.50f, 1318.51f, 1567.98f, 1975.53f, 2093.00f)
        val sparkleTimes = floatArrayOf(0.06f, 0.13f, 0.20f, 0.28f, 0.36f)
        for (i in sparkleNotes.indices) {
            addBellTone(
                buf = buf,
                startSec = sparkleTimes[i],
                durSec = 0.38f,
                freq = sparkleNotes[i],
                amp = 0.42f + i * 0.05f,
                decay = 7.2f
            )
        }
        return normalize(applySoftReverb(buf, wet = 0.28f), peak = 0.90f)
    }

    /**
     * Cute soft bubbly water-pop (~90ms) when sending or receiving an emoji reaction.
     */
    private fun synthEmojiPop(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.095f).toInt()
        val buf = FloatArray(totalSamples)
        var phase = 0.0
        for (i in 0 until totalSamples) {
            val t = i.toFloat() / SAMPLE_RATE
            val attack = min(1f, t / 0.004f)
            val env = exp(-t * 36f) * attack
            // Classic liquid droplet upward chirp (340Hz -> 920Hz)
            val freq = 340f + 580f * (1f - exp(-t * 42f))
            phase += 2.0 * PI * freq / SAMPLE_RATE
            buf[i] = (sin(phase).toFloat() * 0.88f + sin(phase * 2.0).toFloat() * 0.12f) * env
        }
        return normalize(buf, peak = 0.82f)
    }

    /**
     * Soft muted low double-thud (~140ms) when tapping an illegal move or locked control.
     */
    private fun synthInvalidAction(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.155f).toInt()
        val buf = FloatArray(totalSamples)
        val starts = floatArrayOf(0.00f, 0.068f)
        val freqs = floatArrayOf(185f, 148f)
        for (k in starts.indices) {
            val start = (starts[k] * SAMPLE_RATE).toInt()
            val len = (0.062f * SAMPLE_RATE).toInt()
            val f0 = freqs[k]
            for (i in 0 until len) {
                val idx = start + i
                if (idx >= totalSamples) break
                val t = i.toFloat() / SAMPLE_RATE
                val env = exp(-t * 58f) * min(1f, t / 0.003f)
                val tone = sin(2.0 * PI * f0 * t).toFloat() * 0.80f +
                    sin(2.0 * PI * (f0 * 1.5f) * t).toFloat() * 0.20f
                buf[idx] += tone * env
            }
        }
        return normalize(buf, peak = 0.78f)
    }

    /** Gentle double-pop when it becomes the local player's turn. */
    private fun synthTurnAlert(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.20f).toInt()
        val buf = FloatArray(totalSamples)
        addMarimbaTone(buf, startSec = 0.00f, durSec = 0.09f, freq = 587.33f, amp = 0.55f, decay = 28f)
        addBellTone(buf, startSec = 0.075f, durSec = 0.12f, freq = 783.99f, amp = 0.68f, decay = 22f)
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

    // -------------------------------------------------------------------------
    // DSP Building Blocks (Marimba, Glass Bell, Warm Brass Chime, Biquad BP, Reverb)
    // -------------------------------------------------------------------------

    private fun addMarimbaTone(
        buf: FloatArray,
        startSec: Float,
        durSec: Float,
        freq: Float,
        amp: Float,
        decay: Float
    ) {
        val start = (startSec * SAMPLE_RATE).toInt()
        val len = (durSec * SAMPLE_RATE).toInt()
        for (i in 0 until len) {
            val idx = start + i
            if (idx >= buf.size) break
            val t = i.toFloat() / SAMPLE_RATE
            val attack = min(1f, t / 0.0025f)
            val env = exp(-t * decay) * attack
            val wave = sin(2.0 * PI * freq * t).toFloat() * 0.78f +
                sin(2.0 * PI * (freq * 3.98f) * t).toFloat() * 0.22f * exp(-t * (decay * 2.4f))
            buf[idx] += wave * env * amp
        }
    }

    private fun addBellTone(
        buf: FloatArray,
        startSec: Float,
        durSec: Float,
        freq: Float,
        amp: Float,
        decay: Float
    ) {
        val start = (startSec * SAMPLE_RATE).toInt()
        val len = (durSec * SAMPLE_RATE).toInt()
        for (i in 0 until len) {
            val idx = start + i
            if (idx >= buf.size) break
            val t = i.toFloat() / SAMPLE_RATE
            val attack = min(1f, t / 0.003f)
            val env = exp(-t * decay) * attack
            val wave = sin(2.0 * PI * freq * t).toFloat() * 0.68f +
                sin(2.0 * PI * (freq * 2.0f) * t).toFloat() * 0.22f * exp(-t * (decay * 1.3f)) +
                sin(2.0 * PI * (freq * 2.76f) * t).toFloat() * 0.14f * exp(-t * (decay * 1.9f))
            buf[idx] += wave * env * amp
        }
    }

    private fun addWarmBrassChime(
        buf: FloatArray,
        startSec: Float,
        durSec: Float,
        freq: Float,
        amp: Float,
        decay: Float
    ) {
        val start = (startSec * SAMPLE_RATE).toInt()
        val len = (durSec * SAMPLE_RATE).toInt()
        for (i in 0 until len) {
            val idx = start + i
            if (idx >= buf.size) break
            val t = i.toFloat() / SAMPLE_RATE
            val attack = min(1f, t / 0.016f)
            val env = exp(-t * decay) * attack
            val raw = sin(2.0 * PI * freq * t).toFloat() * 0.62f +
                sin(2.0 * PI * (freq * 2.0f) * t).toFloat() * 0.26f +
                sin(2.0 * PI * (freq * 3.0f) * t).toFloat() * 0.14f * exp(-t * (decay * 1.5f)) +
                sin(2.0 * PI * (freq * 4.0f) * t).toFloat() * 0.08f * exp(-t * (decay * 2.2f))
            // Gentle soft-saturation gives brass warmth without harsh clipping
            val warm = tanh((raw * 1.35f).toDouble()).toFloat()
            buf[idx] += warm * env * amp
        }
    }

    /** Lightweight 4-tap early-reflection reverb tail for studio polish. */
    private fun applySoftReverb(input: FloatArray, wet: Float = 0.20f): FloatArray {
        val out = input.copyOf()
        val delaysMs = intArrayOf(23, 47, 79, 118)
        val gains = floatArrayOf(0.45f, 0.32f, 0.21f, 0.13f)
        for (tap in delaysMs.indices) {
            val offset = (delaysMs[tap] * SAMPLE_RATE) / 1000
            val g = gains[tap] * wet
            for (i in offset until out.size) {
                out[i] += input[i - offset] * g
            }
        }
        return out
    }

    /** Direct Form II transposed biquad band-pass filter for natural wood/paper Foley transients. */
    private class BiquadBandPass(centerFreq: Float, q: Float) {
        private val b0: Float
        private val b2: Float
        private val a1: Float
        private val a2: Float
        private var x1 = 0f
        private var x2 = 0f
        private var y1 = 0f
        private var y2 = 0f

        init {
            val w0 = (2.0 * PI * centerFreq / SAMPLE_RATE).toFloat()
            val alpha = (sin(w0.toDouble()) / (2.0 * q)).toFloat()
            val a0 = 1f + alpha
            b0 = alpha / a0
            b2 = -alpha / a0
            a1 = (-2.0 * cos(w0.toDouble())).toFloat() / a0
            a2 = (1f - alpha) / a0
        }

        fun process(x: Float): Float {
            val y = b0 * x + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = x
            y2 = y1
            y1 = y
            return y
        }
    }

    private fun normalize(buf: FloatArray, peak: Float = 0.9f): FloatArray {
        var maxAbs = 0.0001f
        for (v in buf) {
            val a = abs(v)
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

            writeString("RIFF")
            writeIntLE(totalDataLen)
            writeString("WAVE")

            writeString("fmt ")
            writeIntLE(16)
            writeShortLE(1)
            writeShortLE(1)
            writeIntLE(SAMPLE_RATE)
            writeIntLE(byteRate)
            writeShortLE(2)
            writeShortLE(16)

            writeString("data")
            writeIntLE(dataSize)
            for (i in 0 until numSamples) {
                val pcm = (samples[i] * 32767f).toInt().coerceIn(-32768, 32767)
                writeShortLE(pcm)
            }
        }
    }
}
