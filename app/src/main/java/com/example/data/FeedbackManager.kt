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
    private const val CACHE_DIR_NAME = "sfx_v5"

    private enum class Sfx(
        val rawResName: String,
        val fileName: String,
        val volume: Float = 0.88f,
        val preferProcedural: Boolean = false
    ) {
        DICE_ROLL_0("sfx_dice_roll_0", "sfx_dice_roll_0.wav", 0.92f, preferProcedural = true),
        DICE_ROLL_1("sfx_dice_roll_1", "sfx_dice_roll_1.wav", 0.92f, preferProcedural = true),
        DICE_ROLL_2("sfx_dice_roll_2", "sfx_dice_roll_2.wav", 0.92f, preferProcedural = true),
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
    private var lastMsgSentAtMs: Long = 0L

    @Volatile
    private var lastMsgReceivedAtMs: Long = 0L

    @Volatile
    private var lastAudioWarmUpAtMs: Long = 0L

    @Volatile
    private var voiceDuckingActive: Boolean = false

    @Volatile
    private var lastDiceVariantIndex: Int = -1

    private val diceVariants = arrayOf(Sfx.DICE_ROLL_0, Sfx.DICE_ROLL_1, Sfx.DICE_ROLL_2)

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

    fun playDiceRoll(isRemote: Boolean = false) {
        playDiceRollInternal(
            volumeScale = if (isRemote) 0.60f else 1.0f,
            isRemote = isRemote
        )
    }

    fun playDiceRoll(volumeScale: Float, remoteSubtleHaptic: Boolean = false) {
        playDiceRollInternal(
            volumeScale = if (remoteSubtleHaptic) 0.60f else volumeScale,
            isRemote = remoteSubtleHaptic
        )
    }

    private fun playDiceRollInternal(volumeScale: Float, isRemote: Boolean) {
        // Pick one of 3 modal-synthesis variants cleanly without repeating consecutively
        val prev = lastDiceVariantIndex
        val nextIdx = if (prev in diceVariants.indices) {
            (prev + 1 + Random.nextInt(diceVariants.size - 1)) % diceVariants.size
        } else {
            Random.nextInt(diceVariants.size)
        }
        lastDiceVariantIndex = nextIdx
        val rate = 0.98f + Random.nextFloat() * 0.05f // 0.98f..1.03f
        playSound(
            sfx = diceVariants[nextIdx],
            rate = rate,
            volumeScale = volumeScale,
            voiceDuckMultiplier = 0.30f
        )

        if (isRemote) {
            vibrateOneShot(durationMs = 10L, amplitude = 75)
        } else {
            // Physics-matched decelerating bounce haptics ending with crisp settle click
            val playedFull = vibrateCompositionIfSupported(
                requiredPrimitives = intArrayOf(
                    VibrationEffect.Composition.PRIMITIVE_TICK,
                    VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
                    VibrationEffect.Composition.PRIMITIVE_CLICK
                ),
                build = { comp ->
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.85f, 0)
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.65f, 105)
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.48f, 82)
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.35f, 62)
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.55f, 95)
                }
            )
            val playedApi30 = if (!playedFull) {
                vibrateCompositionIfSupported(
                    requiredPrimitives = intArrayOf(
                        VibrationEffect.Composition.PRIMITIVE_TICK,
                        VibrationEffect.Composition.PRIMITIVE_CLICK
                    ),
                    build = { comp ->
                        comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.85f, 0)
                        comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.65f, 105)
                        comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.48f, 82)
                        comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.35f, 62)
                        comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.55f, 95)
                    }
                )
            } else {
                true
            }
            if (!playedApi30) {
                vibrateWaveform(
                    timings = longArrayOf(0L, 14L, 96L, 12L, 74L, 10L, 56L, 8L, 92L, 14L),
                    amplitudes = intArrayOf(0, 165, 0, 125, 0, 95, 0, 70, 0, 130)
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
            requiredPrimitives = intArrayOf(
                VibrationEffect.Composition.PRIMITIVE_THUD,
                VibrationEffect.Composition.PRIMITIVE_CLICK,
                VibrationEffect.Composition.PRIMITIVE_LOW_TICK
            ),
            build = { comp ->
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1.0f, 0)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.9f, 45)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.7f, 90)
            }
        )
        if (!played) {
            vibrateWaveform(
                timings = longArrayOf(0L, 50L, 35L, 75L, 110L, 30L),
                amplitudes = intArrayOf(0, 235, 0, 255, 0, 140)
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

    /**
     * Silently nudges SoundPool at 0 volume when entering a chat so Android's audio mixer
     * stays awake with zero cold-start latency when the next message is sent or received.
     */
    fun warmUpChatAudio() {
        if (!_soundEnabled.value) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastAudioWarmUpAtMs < 4_000L) return
        val pool = soundPool ?: return
        val id = soundIds[Sfx.MSG_SENT] ?: soundIds[Sfx.UI_TAP] ?: return
        if (loadedIds[id] != true) return
        lastAudioWarmUpAtMs = now
        runCatching {
            pool.play(id, 0f, 0f, 0, 0, 1.0f)
        }
    }

    fun playMessageSent() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastMsgSentAtMs < 110L) return
        lastMsgSentAtMs = now
        // Fire hardware-instant tactile tick FIRST before audio IPC so finger feels 0ms response
        vibratePrimitiveOrOneShot(
            primitiveId = VibrationEffect.Composition.PRIMITIVE_TICK,
            primitiveScale = 0.62f,
            fallbackDurationMs = 8L,
            fallbackAmplitude = 115
        )
        playSound(Sfx.MSG_SENT, priority = 2)
    }

    fun playMessageReceived() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastMsgReceivedAtMs < 150L) return
        lastMsgReceivedAtMs = now
        val played = vibrateCompositionIfSupported(
            requiredPrimitives = intArrayOf(VibrationEffect.Composition.PRIMITIVE_LOW_TICK),
            build = { comp ->
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.52f, 0)
            }
        )
        if (!played) {
            vibratePrimitiveOrOneShot(
                primitiveId = VibrationEffect.Composition.PRIMITIVE_TICK,
                primitiveScale = 0.45f,
                fallbackDurationMs = 7L,
                fallbackAmplitude = 85
            )
        }
        playSound(Sfx.MSG_RECEIVED, priority = 2)
    }

    // -------------------------------------------------------------------------
    // Internal Playback & Modern Composition Haptics
    // -------------------------------------------------------------------------

    private fun playSound(
        sfx: Sfx,
        rate: Float = 1.0f,
        volumeScale: Float = 1.0f,
        voiceDuckMultiplier: Float = 0.35f,
        priority: Int = 1
    ) {
        if (!_soundEnabled.value) return
        val pool = soundPool ?: return
        val id = soundIds[sfx] ?: return
        if (loadedIds[id] != true) return
        val effectiveVolume = (
            sfx.volume *
                volumeScale.coerceIn(0f, 1.5f) *
                if (voiceDuckingActive) voiceDuckMultiplier else 1.0f
            ).coerceIn(0f, 1f)
        runCatching {
            pool.play(id, effectiveVolume, effectiveVolume, priority, 0, rate)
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
        // Clean up legacy procedural SFX caches so sfx_v5 instant chat + dice sounds regenerate cleanly
        listOf("sfx", "sfx_v2", "sfx_v3", "sfx_v4").forEach { legacyDirName ->
            runCatching {
                val legacyDir = File(context.cacheDir, legacyDirName)
                if (legacyDir.exists()) {
                    legacyDir.deleteRecursively()
                }
            }
        }
        val dir = File(context.cacheDir, CACHE_DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        // Load instant chat & UI SFX first so messaging feedback is ready within milliseconds of app launch
        val prioritizedSfx = listOf(Sfx.MSG_SENT, Sfx.MSG_RECEIVED, Sfx.UI_TAP) +
            Sfx.entries.filterNot { it == Sfx.MSG_SENT || it == Sfx.MSG_RECEIVED || it == Sfx.UI_TAP }
        prioritizedSfx.forEach { sfx ->
            runCatching {
                // 1. Prefer procedural modal-synthesis variants for dice rolls; otherwise pick up res/raw overrides first
                val rawResId = if (sfx.preferProcedural) {
                    0
                } else {
                    context.resources.getIdentifier(sfx.rawResName, "raw", context.packageName)
                }
                val loadedId = if (rawResId != 0) {
                    pool.load(context, rawResId, 1)
                } else {
                    // 2. Studio-grade harmonic/modal DSP cached under cacheDir/sfx_v4/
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
        Sfx.DICE_ROLL_0 -> synthesizeCleanDiceRollWav(0)
        Sfx.DICE_ROLL_1 -> synthesizeCleanDiceRollWav(1)
        Sfx.DICE_ROLL_2 -> synthesizeCleanDiceRollWav(2)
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
     * Clean Modal Physical-Modeling Dice Roll Synthesizer (~470ms, 44.1 kHz mono):
     * - Elastic gravity-decay bounce schedule (3 distinct non-overlapping timing profiles)
     * - 3-layer per-impact modal synthesis (glossy edge click, 3 damped acrylic/ivory modes,
     *   tight 310Hz->255Hz tabletop body resonance, and crisp final settle snap)
     * - Mastering chain: 140Hz HPF -> -4.5dB @ 560Hz de-mud EQ -> 2 dry tabletop reflections
     *   (+11ms @ 0.11x, +19ms @ 0.05x) -> soft-clip + peak normalize to 0.85 (-1.4 dBFS) + 10ms tail fade.
     */
    private fun synthesizeCleanDiceRollWav(variantIndex: Int): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.47f).toInt()
        val buf = FloatArray(totalSamples)
        val clampedVariant = variantIndex.coerceIn(0, 2)
        val rng = Random(4_109 + clampedVariant * 997)

        val bounceScheduleMs = when (clampedVariant) {
            0 -> intArrayOf(0, 110, 196, 262, 312, 350, 380, 420)
            1 -> intArrayOf(0, 102, 184, 248, 298, 338, 372, 418)
            else -> intArrayOf(0, 118, 204, 270, 320, 358, 388, 422)
        }
        val bounceGains = floatArrayOf(0.95f, 0.78f, 0.64f, 0.50f, 0.38f, 0.28f, 0.20f, 0.34f)
        val variantPitchBias = when (clampedVariant) {
            0 -> 0.990f
            1 -> 1.005f
            else -> 1.018f
        }

        val clickBurstSamples = (0.0022f * SAMPLE_RATE).toInt().coerceAtLeast(16) // 2.2 ms
        val hitWindowSamples = (0.045f * SAMPLE_RATE).toInt() // 45 ms per impact (decays cleanly before next hit)

        for (b in bounceScheduleMs.indices) {
            val isSettle = b == bounceScheduleMs.lastIndex
            val startIdx = (bounceScheduleMs[b] * SAMPLE_RATE) / 1000
            val gain = bounceGains[b]

            // Deterministic ±4.5% per-bounce pitch jitter as different die corners/edges strike
            val pitchJitter = variantPitchBias * (1.0f + (rng.nextFloat() * 2f - 1f) * 0.045f)
            val edgeCenterHz = (2_700f + rng.nextFloat() * 900f) * (if (isSettle) 1.08f else 1.0f)
            val edgeBp = BiquadBandPass(centerFreq = edgeCenterHz, q = 2.4f)

            val modeScale = if (isSettle) 1.12f else 1.0f
            val f1 = 1_520f * pitchJitter * modeScale
            val f2 = 2_860f * pitchJitter * modeScale
            val f3 = 4_420f * pitchJitter * modeScale

            val tau1 = if (isSettle) 0.0024f else 0.0048f
            val tau2 = if (isSettle) 0.0018f else 0.0032f
            val tau3 = if (isSettle) 0.0013f else 0.0021f

            val bodyGain = if (isSettle) 0.38f * 0.40f else 0.38f
            val bodyTau = 0.0095f
            var bodyPhase = 0.0

            // Tiny deterministic phase offsets prevent unnatural metallic comb-locking
            val p1 = rng.nextDouble() * 0.35
            val p2 = rng.nextDouble() * 0.55
            val p3 = rng.nextDouble() * 0.75

            for (i in 0 until hitWindowSamples) {
                val idx = startIdx + i
                if (idx >= totalSamples) break
                val t = i.toFloat() / SAMPLE_RATE

                // Layer A: Glossy Edge Click (0..2.2ms half-Hann windowed impulse -> BP 2700..3600Hz, Q=2.4)
                val rawImpulse = if (i < clickBurstSamples) {
                    val halfHann = sin(PI * i.toDouble() / clickBurstSamples.toDouble()).toFloat()
                    (rng.nextFloat() * 2f - 1f) * halfHann
                } else {
                    0f
                }
                val edgeClick = if (i < clickBurstSamples * 3) {
                    edgeBp.process(rawImpulse) * 0.32f
                } else {
                    0f
                }

                // Layer B: Hard Acrylic/Ivory Die Body (3 tightly damped modal sines)
                val attack = min(1f, t / 0.00035f)
                val modalBody = (
                    sin(2.0 * PI * f1 * t + p1).toFloat() * exp(-t / tau1) * 0.42f +
                        sin(2.0 * PI * f2 * t + p2).toFloat() * exp(-t / tau2) * 0.28f +
                        sin(2.0 * PI * f3 * t + p3).toFloat() * exp(-t / tau3) * 0.14f
                    ) * attack

                // Layer C: Tight Wooden Tabletop Resonance (310Hz -> 255Hz over first 6ms, tau=9.5ms)
                val driftFrac = min(1f, t / 0.006f)
                val bodyFreq = 310f - 55f * driftFrac
                bodyPhase += 2.0 * PI * bodyFreq / SAMPLE_RATE
                val tableBody = sin(bodyPhase).toFloat() * exp(-t / bodyTau) * min(1f, t / 0.0009f) * bodyGain

                buf[idx] += (edgeClick + modalBody + tableBody) * gain
            }
        }

        // Mastering Chain Step 1: 140 Hz High-Pass Biquad (Q = 0.707) to remove sub-mud
        val hpf = BiquadHighPass(cutoffFreq = 140f, q = 0.707f)
        // Mastering Chain Step 2: -4.5 dB De-Mud Peaking EQ at 560 Hz (Q = 1.2)
        val deMudEq = BiquadPeakingEq(centerFreq = 560f, q = 1.2f, gainDb = -4.5f)
        val eqBuf = FloatArray(totalSamples)
        for (i in 0 until totalSamples) {
            eqBuf[i] = deMudEq.process(hpf.process(buf[i]))
        }

        // Mastering Chain Step 3: Two ultra-clean dry early tabletop reflections (+11ms @ 0.11x, +19ms @ 0.05x)
        val out = eqBuf.copyOf()
        val tap1 = (11 * SAMPLE_RATE) / 1000
        val tap2 = (19 * SAMPLE_RATE) / 1000
        for (i in 0 until totalSamples) {
            if (i >= tap1) out[i] += eqBuf[i - tap1] * 0.11f
            if (i >= tap2) out[i] += eqBuf[i - tap2] * 0.05f
        }

        // Mastering Chain Step 4: Soft-clip + Peak normalize to 0.85 (~ -1.4 dBFS) + 10ms tail fade-out
        for (i in 0 until totalSamples) {
            out[i] = tanh((out[i] * 1.08f).toDouble()).toFloat()
        }
        normalize(out, peak = 0.85f)

        val fadeSamples = (0.010f * SAMPLE_RATE).toInt().coerceAtMost(totalSamples)
        val fadeStart = totalSamples - fadeSamples
        for (i in 0 until fadeSamples) {
            val u = 1f - (i.toFloat() / fadeSamples.toFloat())
            out[fadeStart + i] *= u * u
        }
        return out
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
     * 4-layer knockout capture Foley (~580ms) with soft-clipping headroom:
     * 1) Sharp Impact Crack (0..45ms): high-energy band-pass transient + woody snap (1.8kHz-4.2kHz)
     * 2) Punchy Sub-Bass Knockout Thump (0..220ms): fast pitch-drop sine/triangle sweep (165Hz -> 40Hz)
     * 3) Spinning Retreat Swoosh (110..440ms): descending resonant whistle/zip (980Hz -> 230Hz) + filtered air swoosh
     * 4) Base-Nest Plop (440..560ms): muted hollow wooden thud (190Hz -> 95Hz)
     */
    private fun synthCaptureCut(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.58f).toInt()
        val buf = FloatArray(totalSamples)
        val rng = Random(9973)
        val crackBp = BiquadBandPass(centerFreq = 2_850f, q = 1.5f)
        val airBp = BiquadBandPass(centerFreq = 1_450f, q = 1.9f)
        val plopBp = BiquadBandPass(centerFreq = 420f, q = 2.4f)

        var subPhase = 0.0
        var swooshPhase = 0.0
        var plopPhase = 0.0

        for (i in 0 until totalSamples) {
            val t = i.toFloat() / SAMPLE_RATE
            val whiteNoise = rng.nextFloat() * 2f - 1f
            var mix = 0f

            // Layer 1: Sharp Impact Crack (0..45ms)
            if (t <= 0.055f) {
                val crackAttack = min(1f, t / 0.0008f)
                val crackDecay = exp(-t * 68f)
                val crackNoise = crackBp.process(whiteNoise) * 2.4f
                val woodSnap = (
                    sin(2.0 * PI * 1_920.0 * t).toFloat() * 0.58f +
                        sin(2.0 * PI * 3_760.0 * t).toFloat() * 0.42f
                    ) * exp(-t * 85f)
                mix += (crackNoise * 0.52f + woodSnap * 0.66f) * crackAttack * crackDecay
            }

            // Layer 2: Punchy Sub-Bass Knockout Thump (0..220ms)
            if (t <= 0.24f) {
                val subFreq = 40f + 125f * exp(-t * 24f)
                subPhase += 2.0 * PI * subFreq / SAMPLE_RATE
                val subAttack = min(1f, t / 0.002f)
                val subEnv = exp(-t * 14.5f) * subAttack
                val subSine = sin(subPhase).toFloat()
                val wrapped = ((subPhase / (2.0 * PI)) % 1.0).toFloat()
                val subTri = 1f - 4f * abs(wrapped - 0.5f)
                mix += (subSine * 0.78f + subTri * 0.22f) * subEnv * 0.94f
            }

            // Layer 3: Spinning Retreat Swoosh (110..440ms)
            if (t in 0.11f..0.44f) {
                val u = (t - 0.11f) / 0.33f // 0..1
                val zipFreq = 230f + 750f * exp(-u * 2.75f)
                swooshPhase += 2.0 * PI * zipFreq / SAMPLE_RATE
                // Bell-shaped envelope peaking mid-flight + subtle spin flutter modulation
                val arcEnv = sin(u * PI).toFloat().coerceAtLeast(0f)
                val spinFlutter = 0.82f + 0.18f * sin(2.0 * PI * 15.0 * (t - 0.11f)).toFloat()
                val zipTone = (
                    sin(swooshPhase).toFloat() * 0.68f +
                        sin(swooshPhase * 1.98).toFloat() * 0.24f
                    )
                val airWhoosh = airBp.process(whiteNoise) * 1.45f
                mix += (zipTone * 0.34f + airWhoosh * 0.24f) * arcEnv * spinFlutter
            }

            // Layer 4: Base-Nest Plop (440..560ms)
            if (t in 0.44f..0.57f) {
                val tp = t - 0.44f
                val plopFreq = 95f + 95f * exp(-tp * 28f)
                plopPhase += 2.0 * PI * plopFreq / SAMPLE_RATE
                val plopAttack = min(1f, tp / 0.0022f)
                val plopEnv = exp(-tp * 24f) * plopAttack
                val hollowWood = sin(plopPhase).toFloat() * 0.78f +
                    sin(plopPhase * 2.35).toFloat() * 0.22f * exp(-tp * 42f)
                val plopTap = plopBp.process(whiteNoise) * exp(-tp * 65f) * 0.35f
                mix += (hollowWood * 0.56f + plopTap) * plopEnv
            }

            // Soft-clipping (tanh) headroom to keep transients punchy without harsh digital clipping
            buf[i] = tanh((mix * 1.18f).toDouble()).toFloat()
        }
        return normalize(applySoftReverb(buf, wet = 0.13f), peak = 0.95f)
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

    /**
     * Zero-lag-feel crisp upward glass-tick pop when sending a message (~46ms).
     * Instant 0.5ms onset transient guarantees the ear locks onto t=0ms with zero perceived delay.
     */
    private fun synthMessageSent(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.048f).toInt()
        val buf = FloatArray(totalSamples)
        var phase = 0.0
        for (i in 0 until totalSamples) {
            val t = i.toFloat() / SAMPLE_RATE
            val attack = min(1f, t / 0.0005f)
            val env = exp(-t * 68f) * attack
            // Crisp 1.4ms tactile click at t=0 for immediate transient definition
            val clickEnv = exp(-t * 1400f) * attack
            val click = sin(2.0 * PI * 2450.0 * t).toFloat() * clickEnv * 0.28f
            val freq = 740f + 440f * (1f - exp(-t * 85f))
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val body = (sin(phase).toFloat() * 0.84f + sin(phase * 2.0).toFloat() * 0.16f) * env
            buf[i] = body + click
        }
        return normalize(buf, peak = 0.78f)
    }

    /**
     * Zero-lag-feel warm two-note crystalline ping when receiving a live message (~58ms).
     * Instant 0.5ms onset on F5 (698 Hz) + delicate A5 (880 Hz) bloom at 20ms.
     */
    private fun synthMessageReceived(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.060f).toInt()
        val buf = FloatArray(totalSamples)
        for (i in 0 until totalSamples) {
            val t = i.toFloat() / SAMPLE_RATE
            // Immediate first note (F5) with instant 0.5ms transient
            val a1 = min(1f, t / 0.0005f)
            val e1 = exp(-t * 72f) * a1
            val n1 = (sin(2.0 * PI * 698.46 * t).toFloat() * 0.82f +
                sin(2.0 * PI * 1396.91 * t).toFloat() * 0.18f * exp(-t * 120f)) * e1
            // Crisp harmonic bloom (A5) at +18ms
            var n2 = 0f
            val t2 = t - 0.018f
            if (t2 >= 0f) {
                val a2 = min(1f, t2 / 0.0006f)
                val e2 = exp(-t2 * 64f) * a2
                n2 = (sin(2.0 * PI * 880.0 * t2).toFloat() * 0.86f +
                    sin(2.0 * PI * 1760.0 * t2).toFloat() * 0.14f) * e2 * 0.78f
            }
            buf[i] = n1 * 0.85f + n2
        }
        return normalize(buf, peak = 0.74f)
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

    /** 2nd-order Butterworth/RBJ High-Pass Biquad filter for clean low-end speaker protection. */
    private class BiquadHighPass(cutoffFreq: Float, q: Float) {
        private val b0: Float
        private val b1: Float
        private val b2: Float
        private val a1: Float
        private val a2: Float
        private var x1 = 0f
        private var x2 = 0f
        private var y1 = 0f
        private var y2 = 0f

        init {
            val w0 = 2.0 * PI * cutoffFreq / SAMPLE_RATE
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val a0 = 1.0 + alpha
            b0 = (((1.0 + cosW0) * 0.5) / a0).toFloat()
            b1 = (-(1.0 + cosW0) / a0).toFloat()
            b2 = (((1.0 + cosW0) * 0.5) / a0).toFloat()
            a1 = ((-2.0 * cosW0) / a0).toFloat()
            a2 = ((1.0 - alpha) / a0).toFloat()
        }

        fun process(x: Float): Float {
            val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = x
            y2 = y1
            y1 = y
            return y
        }
    }

    /** RBJ Peaking EQ Biquad filter for surgical mid-low de-mud sculpting. */
    private class BiquadPeakingEq(centerFreq: Float, q: Float, gainDb: Float) {
        private val b0: Float
        private val b1: Float
        private val b2: Float
        private val a1: Float
        private val a2: Float
        private var x1 = 0f
        private var x2 = 0f
        private var y1 = 0f
        private var y2 = 0f

        init {
            val a = Math.pow(10.0, gainDb / 40.0)
            val w0 = 2.0 * PI * centerFreq / SAMPLE_RATE
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val a0 = 1.0 + alpha / a
            b0 = ((1.0 + alpha * a) / a0).toFloat()
            b1 = ((-2.0 * cosW0) / a0).toFloat()
            b2 = ((1.0 - alpha * a) / a0).toFloat()
            a1 = ((-2.0 * cosW0) / a0).toFloat()
            a2 = ((1.0 - alpha / a) / a0).toFloat()
        }

        fun process(x: Float): Float {
            val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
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
