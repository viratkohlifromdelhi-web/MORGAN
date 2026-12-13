package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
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
    private const val SAMPLE_RATE = 48_000
    private const val CACHE_DIR_NAME = "sfx_v7"

    private enum class Sfx(
        val rawResName: String,
        val fileName: String,
        val volume: Float = 0.88f,
        val preferProcedural: Boolean = false
    ) {
        SILENT_WARMUP("sfx_silent_warmup", "sfx_silent_warmup.wav", 0.001f, preferProcedural = true),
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
        MSG_SENT("sfx_msg_sent", "sfx_msg_sent.wav", 0.48f, preferProcedural = true),
        MSG_RECEIVED("sfx_msg_received", "sfx_msg_received.wav", 0.42f, preferProcedural = true),
        LADDER_CLIMB("sfx_ladder_climb", "sfx_ladder_climb.wav", 0.94f),
        SNAKE_SLIDE("sfx_snake_slide", "sfx_snake_slide.wav", 0.94f),
        CHESS_MOVE("sfx_chess_move", "sfx_chess_move.wav", 0.92f),
        CHESS_CAPTURE("sfx_chess_capture", "sfx_chess_capture.wav", 0.96f),
        CHESS_CASTLE("sfx_chess_castle", "sfx_chess_castle.wav", 0.94f),
        CHESS_CHECK("sfx_chess_check", "sfx_chess_check.wav", 0.94f),
        CHESS_PROMOTE("sfx_chess_promote", "sfx_chess_promote.wav", 0.95f),
        DOTS_LINE_DRAW("sfx_dots_line", "sfx_dots_line.wav", 0.88f),
        DOTS_BOX_CLAIM("sfx_dots_box", "sfx_dots_box.wav", 0.94f),
        STING_DRUMROLL("sfx_sting_drumroll", "sfx_sting_drumroll.wav", 0.94f),
        STING_SAD_TROMBONE("sfx_sting_sad_trombone", "sfx_sting_sad_trombone.wav", 0.94f),
        STING_SLOW_CLAP("sfx_sting_slow_clap", "sfx_sting_slow_clap.wav", 0.94f),
        STING_DRAMATIC("sfx_sting_dramatic", "sfx_sting_dramatic.wav", 0.96f),
        // Google Actions Sound Library reactions (res/raw/*.ogg)
        STING_LAUGH("sfx_sting_laugh", "sfx_sting_laugh.ogg", 0.98f),
        STING_CHEER("sfx_sting_cheer", "sfx_sting_cheer.ogg", 0.98f),
        STING_CLOWN_HORN("sfx_sting_clown_horn", "sfx_sting_clown_horn.ogg", 0.96f),
        STING_BOING("sfx_sting_boing", "sfx_sting_boing.ogg", 0.96f),
        STING_BONK("sfx_sting_bonk", "sfx_sting_bonk.ogg", 0.96f),
        STING_SLIDE_WHISTLE("sfx_sting_slide_whistle", "sfx_sting_slide_whistle.ogg", 0.96f),
        STING_CHARGE("sfx_sting_charge", "sfx_sting_charge.ogg", 0.96f),
        STING_SIREN("sfx_sting_siren", "sfx_sting_siren.ogg", 0.95f),
        STING_COWBELL("sfx_sting_cowbell", "sfx_sting_cowbell.ogg", 0.96f),
        STING_POP("sfx_sting_pop", "sfx_sting_pop.ogg", 0.96f),
        WHEEL_PEG_TICK("sfx_wheel_peg_tick", "sfx_wheel_peg_tick.wav", 0.86f, preferProcedural = true),
        WHEEL_LAND_CHIME("sfx_wheel_land_chime", "sfx_wheel_land_chime.wav", 0.94f, preferProcedural = true)
    }

    private val hapticsInitialized = AtomicBoolean(false)
    private val soundPoolInitStarted = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioExecutor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread({
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) }
            runnable.run()
        }, "MorganAudioDispatch").apply {
            isDaemon = true
            priority = Thread.MAX_PRIORITY
        }
    }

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
    private val stingLock = Any()

    @Volatile
    private var activeStingStreamId: Int = 0

    @Volatile
    private var activeStingMediaPlayer: MediaPlayer? = null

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
    private var lastWheelTickHapticAtMs: Long = 0L

    @Volatile
    private var voiceDuckingActive: Boolean = false

    @Volatile
    private var lastDiceVariantIndex: Int = -1

    private val diceVariants = arrayOf(Sfx.DICE_ROLL_0, Sfx.DICE_ROLL_1, Sfx.DICE_ROLL_2)

    private val _soundEnabled = MutableStateFlow(true)
    val soundEnabled: StateFlow<Boolean> = _soundEnabled.asStateFlow()

    private val _hapticsEnabled = MutableStateFlow(true)
    val hapticsEnabled: StateFlow<Boolean> = _hapticsEnabled.asStateFlow()

    /**
     * Ultra-lightweight startup init: prepares prefs & Vibrator haptics ONLY with zero SoundPool
     * creation or 48 kHz WAV decoding so cold start never pays audio initialization overhead.
     */
    fun initHapticsOnly(context: Context) {
        val app = context.applicationContext
        appContext = app
        if (!hapticsInitialized.compareAndSet(false, true)) return

        val sp = runCatching {
            app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }.getOrNull()
        prefs = sp
        if (sp != null) {
            _soundEnabled.value = sp.getBoolean(KEY_SOUND_ENABLED, true)
            _hapticsEnabled.value = sp.getBoolean(KEY_HAPTICS_ENABLED, true)
        }
        vibrator = resolveVibrator(app)
    }

    /**
     * Lazily initializes `SoundPool` and loads 48 kHz SFX banks on a low-priority background IO
     * thread (`THREAD_PRIORITY_BACKGROUND`) — called either post-idle by [AssetVaultManager] or
     * on-demand the first time audio playback is requested.
     */
    fun ensureSoundPoolLoadedAsync(context: Context? = appContext) {
        val app = context?.applicationContext ?: appContext ?: return
        initHapticsOnly(app)
        if (!soundPoolInitStarted.compareAndSet(false, true)) return

        scope.launch {
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
            val pool = runCatching {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                SoundPool.Builder()
                    .setMaxStreams(12)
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
                prepareAndLoadAllSounds(app, pool)
            }
        }
    }

    fun init(context: Context) {
        initHapticsOnly(context)
        ensureSoundPoolLoadedAsync(context)
    }

    /**
     * Releases heavy 48 kHz game SoundPool buffers and active sting streams when exiting a game
     * or Truth & Dare session. The next game launch reloads SoundPool cleanly on-demand.
     */
    fun releaseGameAudioStreams() {
        synchronized(stingLock) {
            runCatching {
                activeStingMediaPlayer?.let { mp ->
                    if (mp.isPlaying) mp.stop()
                    mp.reset()
                    mp.release()
                }
            }
            activeStingMediaPlayer = null
            activeStingStreamId = 0
        }
        val pool = soundPool
        soundPool = null
        soundIds.clear()
        loadedIds.clear()
        soundPoolInitStarted.set(false)
        if (pool != null) {
            scope.launch {
                runCatching { pool.autoPause() }
                runCatching { pool.release() }
            }
        }
    }

    fun get(context: Context): FeedbackManager {
        initHapticsOnly(context)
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

    /**
     * Snakes & Ladders: Joyful 6-note rising wooden marimba arpeggio (C5->D5->E5->G5->A5->C6)
     * paired with 5 ascending PRIMITIVE_TICK rung haptics.
     */
    fun playLadderClimb() {
        playSound(Sfx.LADDER_CLIMB)
        val played = vibrateCompositionIfSupported(
            requiredPrimitives = intArrayOf(
                VibrationEffect.Composition.PRIMITIVE_TICK,
                VibrationEffect.Composition.PRIMITIVE_CLICK
            ),
            build = { comp ->
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.48f, 0)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.58f, 72)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.68f, 72)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.78f, 72)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.88f, 72)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.96f, 76)
            }
        )
        if (!played) {
            vibrateWaveform(
                timings = longArrayOf(0L, 16L, 58L, 18L, 56L, 20L, 54L, 22L, 54L, 28L),
                amplitudes = intArrayOf(0, 110, 0, 135, 0, 160, 0, 190, 0, 230)
            )
        }
    }

    /**
     * Snakes & Ladders: Expressive descending slide whistle (880Hz->175Hz) with subtle onset hiss
     * and playful tail boing, paired with undulating haptic slide waveform.
     */
    fun playSnakeSlide() {
        playSound(Sfx.SNAKE_SLIDE)
        val played = vibrateCompositionIfSupported(
            requiredPrimitives = intArrayOf(
                VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
                VibrationEffect.Composition.PRIMITIVE_THUD
            ),
            build = { comp ->
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.65f, 0)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.52f, 110)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.60f, 110)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.45f, 110)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.82f, 120)
            }
        )
        if (!played) {
            vibrateWaveform(
                timings = longArrayOf(0L, 65L, 45L, 85L, 45L, 95L, 50L, 70L),
                amplitudes = intArrayOf(0, 150, 0, 180, 0, 135, 0, 215)
            )
        }
    }

    /** Chess: Crisp weighted wooden piece placement "tock" + PRIMITIVE_TICK. */
    fun playChessMove() {
        playSound(Sfx.CHESS_MOVE)
        vibratePrimitiveOrOneShot(
            primitiveId = VibrationEffect.Composition.PRIMITIVE_TICK,
            primitiveScale = 0.65f,
            fallbackDurationMs = 12L,
            fallbackAmplitude = 130
        )
    }

    /** Chess: Two-piece wooden knock + firmer impact thud + PRIMITIVE_CLICK. */
    fun playChessCapture() {
        playSound(Sfx.CHESS_CAPTURE)
        vibratePrimitiveOrOneShot(
            primitiveId = VibrationEffect.Composition.PRIMITIVE_CLICK,
            primitiveScale = 0.86f,
            fallbackDurationMs = 20L,
            fallbackAmplitude = 190
        )
    }

    /** Chess: Double wooden placement (King tap + Rook tap 110ms later) + double-tick haptic. */
    fun playChessCastle() {
        playSound(Sfx.CHESS_CASTLE)
        val played = vibrateCompositionIfSupported(
            requiredPrimitives = intArrayOf(VibrationEffect.Composition.PRIMITIVE_TICK),
            build = { comp ->
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.72f, 0)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.82f, 110)
            }
        )
        if (!played) {
            vibrateWaveform(
                timings = longArrayOf(0L, 16L, 94L, 18L),
                amplitudes = intArrayOf(0, 155, 0, 180)
            )
        }
    }

    /** Chess: Tense dual-harmonic check alert over wood placement + double sharp haptic nudge. */
    fun playChessCheck() {
        playSound(Sfx.CHESS_CHECK)
        val played = vibrateCompositionIfSupported(
            requiredPrimitives = intArrayOf(VibrationEffect.Composition.PRIMITIVE_CLICK),
            build = { comp ->
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.85f, 0)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.95f, 80)
            }
        )
        if (!played) {
            vibrateWaveform(
                timings = longArrayOf(0L, 30L, 50L, 40L),
                amplitudes = intArrayOf(0, 200, 0, 235)
            )
        }
    }

    /** Chess: Warm ascending 3-note promotion chime (C5->E5->G5) + celebratory click haptic. */
    fun playChessPromote() {
        playSound(Sfx.CHESS_PROMOTE)
        vibratePrimitiveOrOneShot(
            primitiveId = VibrationEffect.Composition.PRIMITIVE_CLICK,
            primitiveScale = 0.92f,
            fallbackDurationMs = 24L,
            fallbackAmplitude = 210
        )
    }

    /** Dots & Boxes: Tactile felt-pen / wooden peg snap + PRIMITIVE_TICK. */
    fun playDotsLineDraw() {
        playSound(Sfx.DOTS_LINE_DRAW)
        vibratePrimitiveOrOneShot(
            primitiveId = VibrationEffect.Composition.PRIMITIVE_TICK,
            primitiveScale = 0.62f,
            fallbackDurationMs = 10L,
            fallbackAmplitude = 120
        )
    }

    /**
     * Dots & Boxes: Warm marimba/chime double-pop whose pitch rises gently with [chainCount]
     * (`1.0f + (chainCount.coerceIn(1, 6) - 1) * 0.07f`) + crisp PRIMITIVE_CLICK.
     */
    fun playDotsBoxClaim(chainCount: Int = 1) {
        val rate = (1.0f + (chainCount.coerceIn(1, 6) - 1) * 0.07f).coerceIn(0.8f, 1.55f)
        playSound(Sfx.DOTS_BOX_CLAIM, rate = rate)
        vibratePrimitiveOrOneShot(
            primitiveId = VibrationEffect.Composition.PRIMITIVE_CLICK,
            primitiveScale = 0.84f,
            fallbackDurationMs = 18L,
            fallbackAmplitude = 185
        )
    }

    /**
     * Truth & Dare Physics Wheel: Crisp, low-latency wooden/plastic peg-flapper click
     * synchronized to every slice boundary passing the top pointer, paired with subtle tick haptic.
     */
    fun playWheelPegTick(speedFraction: Float = 0.5f) {
        val clampedSpeed = speedFraction.coerceIn(0f, 1f)
        val pitchRate = (0.92f + clampedSpeed * 0.22f).coerceIn(0.90f, 1.20f)
        val volScale = (0.78f + clampedSpeed * 0.22f).coerceIn(0.75f, 1.0f)
        playSound(Sfx.WHEEL_PEG_TICK, rate = pitchRate, volumeScale = volScale, priority = 2)

        val now = SystemClock.elapsedRealtime()
        if (now - lastWheelTickHapticAtMs >= 26L) {
            lastWheelTickHapticAtMs = now
            vibratePrimitiveOrOneShot(
                primitiveId = VibrationEffect.Composition.PRIMITIVE_TICK,
                primitiveScale = (0.42f + (1f - clampedSpeed) * 0.28f).coerceIn(0.40f, 0.72f),
                fallbackDurationMs = 8L,
                fallbackAmplitude = 95
            )
        }
    }

    /**
     * Truth & Dare Physics Wheel: Celebratory lock-in chime when the wheel settles on the selected player.
     */
    fun playWheelLandChime() {
        playSound(Sfx.WHEEL_LAND_CHIME, priority = 3)
        val played = vibrateCompositionIfSupported(
            requiredPrimitives = intArrayOf(
                VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                VibrationEffect.Composition.PRIMITIVE_CLICK
            ),
            build = { comp ->
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.78f, 0)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.94f, 60)
            }
        )
        if (!played) {
            vibrateWaveform(
                timings = longArrayOf(0L, 20L, 48L, 34L),
                amplitudes = intArrayOf(0, 160, 0, 225)
            )
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    /**
     * Soundboard Reactions: plays one of 14 comedy/drama/hype audio reactions (4 studio stings +
     * 10 curated Google Actions Sound Library `.ogg` clips), stopping any prior overlapping sting,
     * falling back seamlessly to an off-main-thread MediaPlayer if SoundPool is still warming up,
     * and firing [onAudioStarted] + tailored haptics at the exact millisecond audio playback begins.
     */
    fun playSoundboardSting(stingKey: String, onAudioStarted: (() -> Unit)? = null) {
        val sfx = when (stingKey.trim().lowercase()) {
            "drumroll" -> Sfx.STING_DRUMROLL
            "sad_trombone" -> Sfx.STING_SAD_TROMBONE
            "slow_clap" -> Sfx.STING_SLOW_CLAP
            "dramatic" -> Sfx.STING_DRAMATIC
            "laugh" -> Sfx.STING_LAUGH
            "cheer" -> Sfx.STING_CHEER
            "clown_horn" -> Sfx.STING_CLOWN_HORN
            "boing" -> Sfx.STING_BOING
            "bonk" -> Sfx.STING_BONK
            "slide_whistle" -> Sfx.STING_SLIDE_WHISTLE
            "charge" -> Sfx.STING_CHARGE
            "siren" -> Sfx.STING_SIREN
            "cowbell" -> Sfx.STING_COWBELL
            "pop" -> Sfx.STING_POP
            else -> {
                onAudioStarted?.let { runOnMain(it) }
                return
            }
        }
        val fireSyncedFeedback: () -> Unit = {
            triggerSoundboardHaptic(sfx)
            onAudioStarted?.let { runOnMain(it) }
        }
        playSoundboardAudioReliable(sfx, fireSyncedFeedback)
    }

    private fun triggerSoundboardHaptic(sfx: Sfx) {
        when (sfx) {
            Sfx.STING_DRUMROLL -> vibrateWaveform(
                timings = longArrayOf(0L, 18L, 38L, 18L, 36L, 20L, 34L, 28L),
                amplitudes = intArrayOf(0, 75, 0, 105, 0, 145, 0, 210)
            )
            Sfx.STING_SLOW_CLAP -> vibrateWaveform(
                timings = longArrayOf(0L, 22L, 388L, 22L, 388L, 24L),
                amplitudes = intArrayOf(0, 140, 0, 150, 0, 165)
            )
            Sfx.STING_DRAMATIC -> vibrateWaveform(
                timings = longArrayOf(0L, 38L, 145L, 38L, 145L, 95L),
                amplitudes = intArrayOf(0, 175, 0, 185, 0, 245)
            )
            Sfx.STING_LAUGH, Sfx.STING_CHEER -> vibrateWaveform(
                timings = longArrayOf(0L, 24L, 55L, 28L, 55L, 36L),
                amplitudes = intArrayOf(0, 130, 0, 170, 0, 210)
            )
            Sfx.STING_BONK, Sfx.STING_CLOWN_HORN -> vibratePrimitiveOrOneShot(
                primitiveId = VibrationEffect.Composition.PRIMITIVE_THUD,
                primitiveScale = 0.85f,
                fallbackDurationMs = 34L,
                fallbackAmplitude = 210
            )
            Sfx.STING_CHARGE, Sfx.STING_SIREN -> vibrateWaveform(
                timings = longArrayOf(0L, 30L, 60L, 30L, 60L, 55L),
                amplitudes = intArrayOf(0, 145, 0, 165, 0, 220)
            )
            Sfx.STING_BOING, Sfx.STING_SLIDE_WHISTLE -> vibratePrimitiveOrOneShot(
                primitiveId = VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                primitiveScale = 0.78f,
                fallbackDurationMs = 26L,
                fallbackAmplitude = 165
            )
            Sfx.STING_COWBELL, Sfx.STING_POP -> vibratePrimitiveOrOneShot(
                primitiveId = VibrationEffect.Composition.PRIMITIVE_CLICK,
                primitiveScale = 0.82f,
                fallbackDurationMs = 16L,
                fallbackAmplitude = 175
            )
            else -> vibratePrimitiveOrOneShot(
                primitiveId = VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
                primitiveScale = 0.72f,
                fallbackDurationMs = 24L,
                fallbackAmplitude = 150
            )
        }
    }

    private fun stopActiveStingLocked() {
        val prevStream = activeStingStreamId
        if (prevStream != 0) {
            runCatching { soundPool?.stop(prevStream) }
            activeStingStreamId = 0
        }
        val prevMp = activeStingMediaPlayer
        if (prevMp != null) {
            activeStingMediaPlayer = null
            runCatching {
                if (prevMp.isPlaying) prevMp.stop()
                prevMp.release()
            }
        }
    }

    /**
     * Plays a soundboard sting with zero UI stalls and zero silent drops: stops any previous sting,
     * plays immediately via preloaded SoundPool when ready, or prepares MediaPlayer on Dispatchers.IO
     * and invokes [onStarted] right as `player.start()` fires so audio + emoji stay frame-locked.
     */
    private fun playSoundboardAudioReliable(sfx: Sfx, onStarted: () -> Unit) {
        if (!_soundEnabled.value) {
            onStarted()
            return
        }
        val effectiveVolume = (
            sfx.volume * if (voiceDuckingActive) 0.30f else 1.0f
            ).coerceIn(0f, 1f)

        var playedViaPool = false
        synchronized(stingLock) {
            stopActiveStingLocked()
            val pool = soundPool
            val id = soundIds[sfx]
            if (pool != null && id != null && loadedIds[id] == true) {
                val streamId = runCatching {
                    pool.play(id, effectiveVolume, effectiveVolume, 3, 0, 1.0f)
                }.getOrDefault(0)
                if (streamId != 0) {
                    activeStingStreamId = streamId
                    playedViaPool = true
                }
            }
        }
        if (playedViaPool) {
            onStarted()
            return
        }

        // Off-main-thread MediaPlayer fallback: never stalls Compose frames during OGG decode
        val ctx = appContext
        if (ctx == null) {
            onStarted()
            return
        }
        scope.launch {
            val rawResId = runCatching {
                ctx.resources.getIdentifier(sfx.rawResName, "raw", ctx.packageName)
            }.getOrDefault(0)

            val mp = runCatching {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val player = MediaPlayer()
                player.setAudioAttributes(attrs)
                if (rawResId != 0) {
                    ctx.resources.openRawResourceFd(rawResId).use { afd ->
                        player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    }
                } else {
                    val file = File(sfxVaultDir(ctx), sfx.fileName)
                    if (!file.exists() || file.length() < 64L) {
                        val dir = file.parentFile
                        if (dir != null && !dir.exists()) dir.mkdirs()
                        writeWavFile(file, synthesize(sfx))
                    }
                    player.setDataSource(file.absolutePath)
                }
                player.setVolume(effectiveVolume, effectiveVolume)
                player.prepare()
                player.setOnCompletionListener { finished ->
                    synchronized(stingLock) {
                        if (activeStingMediaPlayer === finished) {
                            activeStingMediaPlayer = null
                        }
                    }
                    runCatching { finished.release() }
                }
                player.setOnErrorListener { failed, _, _ ->
                    synchronized(stingLock) {
                        if (activeStingMediaPlayer === failed) {
                            activeStingMediaPlayer = null
                        }
                    }
                    runCatching { failed.release() }
                    true
                }
                synchronized(stingLock) {
                    stopActiveStingLocked()
                    activeStingMediaPlayer = player
                    player.start()
                }
                player
            }.onFailure { err ->
                Log.w(TAG, "MediaPlayer fallback failed for ${sfx.rawResName}", err)
            }.getOrNull()

            // Fire synced pill + haptics on exact start (or immediately if playback errored)
            onStarted()
            if (mp == null) {
                Log.d(TAG, "Fallback audio unavailable for ${sfx.rawResName}; showed pill anyway")
            }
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
     * Plays a 10ms near-silent 48 kHz buffer at 0.001f volume when entering any game or chat
     * so Android's FastMixer audio HAL is already awake before Turn 1 — eliminating cold-start lag.
     */
    fun warmUpAudioMixer() {
        if (!_soundEnabled.value) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastAudioWarmUpAtMs < 4_000L) return
        val pool = soundPool
        if (pool == null) {
            ensureSoundPoolLoadedAsync()
            return
        }
        val id = soundIds[Sfx.SILENT_WARMUP] ?: soundIds[Sfx.UI_TAP] ?: soundIds[Sfx.MSG_SENT] ?: return
        if (loadedIds[id] != true) return
        lastAudioWarmUpAtMs = now
        audioExecutor.execute {
            runCatching {
                pool.play(id, 0.001f, 0.001f, 0, 0, 1.0f)
            }
        }
    }

    /**
     * Backward-compatible alias delegating to [warmUpAudioMixer].
     */
    fun warmUpChatAudio() = warmUpAudioMixer()

    fun playMessageSent() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastMsgSentAtMs < 110L) return
        lastMsgSentAtMs = now
        // Crisp, feather-light tactile tick paired with airy micro-pop
        vibratePrimitiveOrOneShot(
            primitiveId = VibrationEffect.Composition.PRIMITIVE_TICK,
            primitiveScale = 0.55f,
            fallbackDurationMs = 10L,
            fallbackAmplitude = 65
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
        val pool = soundPool
        if (pool == null) {
            ensureSoundPoolLoadedAsync()
            return
        }
        val id = soundIds[sfx] ?: return
        if (loadedIds[id] != true) return
        val effectiveVolume = (
            sfx.volume *
                volumeScale.coerceIn(0f, 1.5f) *
                if (voiceDuckingActive) voiceDuckMultiplier else 1.0f
            ).coerceIn(0f, 1f)
        audioExecutor.execute {
            runCatching {
                pool.play(id, effectiveVolume, effectiveVolume, priority, 0, rate)
            }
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

    internal fun sfxVaultDir(context: Context): File =
        File(File(context.applicationContext.filesDir, "sfx_vault"), CACHE_DIR_NAME)

    private fun prepareAndLoadAllSounds(context: Context, pool: SoundPool) {
        // Clean up legacy cacheDir procedural SFX folders so persistent filesDir vault holds sfx_v7 once
        listOf("sfx", "sfx_v2", "sfx_v3", "sfx_v4", "sfx_v5", "sfx_v6", CACHE_DIR_NAME).forEach { legacyDirName ->
            runCatching {
                val legacyDir = File(context.cacheDir, legacyDirName)
                if (legacyDir.exists()) {
                    legacyDir.deleteRecursively()
                }
            }
        }
        val dir = sfxVaultDir(context)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        // Load mixer warmup, instant chat/UI, core game movement/dice SFX, and soundboard clips FIRST
        val instantPriority = setOf(
            Sfx.SILENT_WARMUP,
            Sfx.MSG_SENT,
            Sfx.MSG_RECEIVED,
            Sfx.UI_TAP,
            Sfx.DICE_ROLL_0,
            Sfx.DICE_ROLL_1,
            Sfx.DICE_ROLL_2,
            Sfx.TOKEN_HOP,
            Sfx.TOKEN_UNLOCK,
            Sfx.CHESS_MOVE,
            Sfx.CHESS_CAPTURE,
            Sfx.DOTS_LINE_DRAW,
            Sfx.DOTS_BOX_CLAIM,
            Sfx.STING_LAUGH,
            Sfx.STING_CHEER,
            Sfx.STING_CLOWN_HORN,
            Sfx.STING_BOING,
            Sfx.STING_BONK,
            Sfx.STING_SLIDE_WHISTLE,
            Sfx.STING_CHARGE,
            Sfx.STING_SIREN,
            Sfx.STING_COWBELL,
            Sfx.STING_POP,
            Sfx.STING_DRUMROLL,
            Sfx.STING_SAD_TROMBONE,
            Sfx.STING_SLOW_CLAP,
            Sfx.STING_DRAMATIC,
            Sfx.WHEEL_PEG_TICK,
            Sfx.WHEEL_LAND_CHIME
        )
        val prioritizedSfx = instantPriority.toList() +
            Sfx.entries.filterNot { it in instantPriority }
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
        Sfx.SILENT_WARMUP -> FloatArray((SAMPLE_RATE * 0.010f).toInt())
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
        Sfx.LADDER_CLIMB -> synthLadderClimb()
        Sfx.SNAKE_SLIDE -> synthSnakeSlide()
        Sfx.CHESS_MOVE -> synthChessMove()
        Sfx.CHESS_CAPTURE -> synthChessCapture()
        Sfx.CHESS_CASTLE -> synthChessCastle()
        Sfx.CHESS_CHECK -> synthChessCheck()
        Sfx.CHESS_PROMOTE -> synthChessPromote()
        Sfx.DOTS_LINE_DRAW -> synthDotsLineDraw()
        Sfx.DOTS_BOX_CLAIM -> synthDotsBoxClaim()
        Sfx.STING_DRUMROLL -> synthStingDrumroll()
        Sfx.STING_SAD_TROMBONE -> synthStingSadTrombone()
        Sfx.STING_SLOW_CLAP -> synthStingSlowClap()
        Sfx.STING_DRAMATIC -> synthStingDramatic()
        // Google Actions Sound Library clips are bundled in res/raw/*.ogg; fallback to clean pop if ever missing
        Sfx.STING_LAUGH,
        Sfx.STING_CHEER,
        Sfx.STING_CLOWN_HORN,
        Sfx.STING_BOING,
        Sfx.STING_BONK,
        Sfx.STING_SLIDE_WHISTLE,
        Sfx.STING_CHARGE,
        Sfx.STING_SIREN,
        Sfx.STING_COWBELL,
        Sfx.STING_POP -> synthEmojiPop()
        Sfx.WHEEL_PEG_TICK -> synthWheelPegTick()
        Sfx.WHEEL_LAND_CHIME -> synthWheelLandChime()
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
     * Feather-light airy UI micro-pop/tick when sending a message (~38ms).
     * Zero bass below 700 Hz: smooth upward sine chirp (1150 Hz -> 1920 Hz over 26ms)
     * plus delicate 2800 Hz air shimmer (0.15x), 2ms soft-attack, tau = 9ms decay, peak 0.28f.
     */
    private fun synthMessageSent(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.038f).toInt()
        val buf = FloatArray(totalSamples)
        var phase = 0.0
        for (i in 0 until totalSamples) {
            val t = i.toFloat() / SAMPLE_RATE
            val attack = min(1f, t / 0.002f)
            val env = exp(-t / 0.009f) * attack
            val sweepFrac = (t / 0.026f).coerceIn(0f, 1f)
            val freq = 1150f + (1920f - 1150f) * sweepFrac
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val fundamental = sin(phase).toFloat()
            val shimmer = sin(2.0 * PI * 2800.0 * t).toFloat() * 0.15f * exp(-t / 0.006f)
            buf[i] = (fundamental + shimmer) * env
        }
        return normalize(buf, peak = 0.28f)
    }

    /**
     * Gentle companion airy micro-pip when receiving a live message (~32ms).
     * Smooth downward high-frequency sine glide (1450 Hz -> 1180 Hz) with 2ms soft-attack
     * and zero harsh low-end thud (peak 0.22f).
     */
    private fun synthMessageReceived(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.032f).toInt()
        val buf = FloatArray(totalSamples)
        var phase = 0.0
        for (i in 0 until totalSamples) {
            val t = i.toFloat() / SAMPLE_RATE
            val attack = min(1f, t / 0.002f)
            val env = exp(-t / 0.0085f) * attack
            val sweepFrac = (t / 0.024f).coerceIn(0f, 1f)
            val freq = 1450f - (1450f - 1180f) * sweepFrac
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val fundamental = sin(phase).toFloat()
            val shimmer = sin(2.0 * PI * 2350.0 * t).toFloat() * 0.12f * exp(-t / 0.0055f)
            buf[i] = (fundamental + shimmer) * env
        }
        return normalize(buf, peak = 0.22f)
    }

    /**
     * Joyful 6-note rising wooden marimba arpeggio (C5 -> D5 -> E5 -> G5 -> A5 -> C6) (~580ms)
     * with sparkling glass-bell crown overtone on the summit rung.
     */
    private fun synthLadderClimb(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.60f).toInt()
        val buf = FloatArray(totalSamples)
        val notes = floatArrayOf(523.25f, 587.33f, 659.25f, 783.99f, 880.00f, 1046.50f)
        val starts = floatArrayOf(0.00f, 0.068f, 0.136f, 0.204f, 0.272f, 0.342f)
        val amps = floatArrayOf(0.50f, 0.56f, 0.62f, 0.68f, 0.74f, 0.88f)
        for (i in notes.indices) {
            val isTop = i == notes.lastIndex
            val dur = if (isTop) 0.25f else 0.15f
            val dec = if (isTop) 9.0f else 18.0f
            addMarimbaTone(buf, startSec = starts[i], durSec = dur, freq = notes[i], amp = amps[i] * 0.78f, decay = dec)
            if (isTop) {
                addBellTone(buf, startSec = starts[i], durSec = 0.24f, freq = notes[i] * 2f, amp = 0.34f, decay = 11f)
            }
        }
        return normalize(applySoftReverb(buf, wet = 0.20f), peak = 0.90f)
    }

    /**
     * Playful descending slide whistle (880Hz -> 175Hz) with subtle filtered onset hiss and
     * gentle elastic tail boing (~660ms).
     */
    private fun synthSnakeSlide(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.66f).toInt()
        val buf = FloatArray(totalSamples)
        val rng = Random(7741)
        val hissBp = BiquadBandPass(centerFreq = 4_200f, q = 1.8f)

        var slidePhase = 0.0
        var boingPhase = 0.0

        for (i in 0 until totalSamples) {
            val t = i.toFloat() / SAMPLE_RATE
            val white = rng.nextFloat() * 2f - 1f
            var mix = 0f

            // Layer 1: Subtle onset serpent hiss (0..160ms)
            if (t <= 0.17f) {
                val hissEnv = exp(-t * 18f) * min(1f, t / 0.012f)
                mix += hissBp.process(white) * hissEnv * 0.42f
            }

            // Layer 2: Expressive descending slide whistle (880Hz -> 175Hz over 0.03..0.54s) with subtle S-vibrato
            if (t in 0.03f..0.55f) {
                val u = ((t - 0.03f) / 0.52f).coerceIn(0f, 1f)
                val vibrato = 1f + 0.035f * sin(2.0 * PI * 11.0 * (t - 0.03f)).toFloat()
                val baseFreq = 175f + 705f * exp(-u * 2.55f)
                val freq = baseFreq * vibrato
                slidePhase += 2.0 * PI * freq / SAMPLE_RATE
                val slideAttack = min(1f, (t - 0.03f) / 0.018f)
                val slideFade = if (u > 0.85f) (1f - u) / 0.15f else 1f
                val whistle = sin(slidePhase).toFloat() * 0.78f +
                    sin(slidePhase * 2.0).toFloat() * 0.16f
                mix += whistle * slideAttack * slideFade * 0.76f
            }

            // Layer 3: Playful elastic tail boing (0.50..0.65s)
            if (t in 0.50f..0.65f) {
                val tb = t - 0.50f
                val boingFreq = 140f + 95f * sin(2.0 * PI * 14.0 * tb).toFloat() * exp(-tb * 10f)
                boingPhase += 2.0 * PI * boingFreq.coerceAtLeast(80f) / SAMPLE_RATE
                val boingEnv = exp(-tb * 16f) * min(1f, tb / 0.005f)
                mix += sin(boingPhase).toFloat() * boingEnv * 0.72f
            }

            buf[i] = tanh((mix * 1.1f).toDouble()).toFloat()
        }
        return normalize(applySoftReverb(buf, wet = 0.16f), peak = 0.90f)
    }

    /** Chess Move (~95ms): Weighted mahogany wood placement "tock" (260Hz->145Hz) + glossy 1900Hz click. */
    private fun synthChessMove(): FloatArray {
        val len = (SAMPLE_RATE * 0.095f).toInt()
        val buf = FloatArray(len)
        val rng = Random(7101)
        val clickBp = BiquadBandPass(1900f, 3.0f)
        var bodyPhase = 0.0
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val bodyFreq = 145f + 115f * exp(-t / 0.009f)
            bodyPhase += 2.0 * PI * bodyFreq / SAMPLE_RATE
            val bodyEnv = exp(-t / 0.009f) * min(1f, t / 0.0008f)
            val body = (sin(bodyPhase).toFloat() * 0.78f + sin(bodyPhase * 2.15).toFloat() * 0.22f) * bodyEnv

            val clickEnv = exp(-t / 0.0025f)
            val noise = (rng.nextFloat() * 2f - 1f) * clickEnv
            val click = clickBp.process(noise) * 1.35f +
                sin(2.0 * PI * 1900.0 * t).toFloat() * clickEnv * 0.30f

            buf[i] = tanh(((body * 0.95f + click * 0.55f) * 1.25f).toDouble()).toFloat()
        }
        return normalize(buf, peak = 0.88f)
    }

    /** Chess Capture (~145ms): Two-piece wooden knock + firmer impact thud + 2600Hz clack transient. */
    private fun synthChessCapture(): FloatArray {
        val len = (SAMPLE_RATE * 0.145f).toInt()
        val buf = FloatArray(len)
        val rng = Random(7202)
        val clackBp = BiquadBandPass(2600f, 2.6f)
        var bodyPhase = 0.0
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            // Crisp piece-on-piece clack at 0ms
            val clackEnv = exp(-t / 0.0032f)
            val clack = clackBp.process((rng.nextFloat() * 2f - 1f) * clackEnv) * 1.8f +
                sin(2.0 * PI * 2600.0 * t).toFloat() * clackEnv * 0.35f

            // Heavier board thud peaking slightly after at 14ms
            val tb = (t - 0.014f).coerceAtLeast(0f)
            var thud = 0f
            if (t >= 0.014f) {
                val freq = 120f + 220f * exp(-tb / 0.012f)
                bodyPhase += 2.0 * PI * freq / SAMPLE_RATE
                val env = exp(-tb / 0.014f) * min(1f, tb / 0.001f)
                thud = (sin(bodyPhase).toFloat() * 0.85f + sin(bodyPhase * 2.0).toFloat() * 0.25f) * env
            }
            buf[i] = tanh(((clack * 0.72f + thud * 1.05f) * 1.2f).toDouble()).toFloat()
        }
        return normalize(buf, peak = 0.92f)
    }

    /** Chess Castle (~210ms): King wood tap at 0ms + slightly brighter Rook wood tap at 110ms. */
    private fun synthChessCastle(): FloatArray {
        val len = (SAMPLE_RATE * 0.215f).toInt()
        val buf = FloatArray(len)
        val rng = Random(7303)
        val bp1 = BiquadBandPass(1850f, 2.8f)
        val bp2 = BiquadBandPass(2250f, 2.8f)
        var phase1 = 0.0
        var phase2 = 0.0
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            var mix = 0f
            if (t < 0.095f) {
                val f1 = 140f + 120f * exp(-t / 0.009f)
                phase1 += 2.0 * PI * f1 / SAMPLE_RATE
                val e1 = exp(-t / 0.0095f)
                mix += sin(phase1).toFloat() * e1 * 0.85f + bp1.process((rng.nextFloat() * 2f - 1f) * exp(-t / 0.0025f)) * 0.6f
            }
            if (t >= 0.110f) {
                val t2 = t - 0.110f
                val f2 = 175f + 135f * exp(-t2 / 0.0085f)
                phase2 += 2.0 * PI * f2 / SAMPLE_RATE
                val e2 = exp(-t2 / 0.0088f)
                mix += sin(phase2).toFloat() * e2 * 0.88f + bp2.process((rng.nextFloat() * 2f - 1f) * exp(-t2 / 0.0024f)) * 0.65f
            }
            buf[i] = tanh((mix * 1.2f).toDouble()).toFloat()
        }
        return normalize(buf, peak = 0.90f)
    }

    /** Chess Check (~240ms): Wood placement layered with crisp dual-harmonic alert chime (880Hz + 1320Hz). */
    private fun synthChessCheck(): FloatArray {
        val len = (SAMPLE_RATE * 0.240f).toInt()
        val buf = FloatArray(len)
        val wood = synthChessMove()
        for (i in 0 until min(wood.size, buf.size)) {
            buf[i] += wood[i] * 0.68f
        }
        addBellTone(buf, startSec = 0.012f, durSec = 0.21f, freq = 880f, amp = 0.56f, decay = 13.5f)
        addBellTone(buf, startSec = 0.024f, durSec = 0.20f, freq = 1320f, amp = 0.44f, decay = 15.0f)
        return normalize(applySoftReverb(buf, wet = 0.14f), peak = 0.91f)
    }

    /** Chess Promotion (~300ms): Warm ascending 3-note chime (C5 -> E5 -> G5). */
    private fun synthChessPromote(): FloatArray {
        val len = (SAMPLE_RATE * 0.310f).toInt()
        val buf = FloatArray(len)
        addMarimbaTone(buf, startSec = 0.00f, durSec = 0.16f, freq = 523.25f, amp = 0.65f, decay = 11.5f)
        addMarimbaTone(buf, startSec = 0.075f, durSec = 0.17f, freq = 659.25f, amp = 0.72f, decay = 10.5f)
        addBellTone(buf, startSec = 0.150f, durSec = 0.16f, freq = 783.99f, amp = 0.78f, decay = 10.0f)
        return normalize(applySoftReverb(buf, wet = 0.18f), peak = 0.90f)
    }

    /** Dots & Boxes Line Draw (~85ms): Tactile felt-pen / wooden peg snap (240Hz->130Hz + 2100Hz tick). */
    private fun synthDotsLineDraw(): FloatArray {
        val len = (SAMPLE_RATE * 0.085f).toInt()
        val buf = FloatArray(len)
        val rng = Random(8101)
        val tickBp = BiquadBandPass(2100f, 3.2f)
        var phase = 0.0
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val freq = 130f + 110f * exp(-t / 0.0075f)
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val bodyEnv = exp(-t / 0.008f) * min(1f, t / 0.0008f)
            val body = sin(phase).toFloat() * bodyEnv * 0.85f
            val tickEnv = exp(-t / 0.0022f)
            val tick = tickBp.process((rng.nextFloat() * 2f - 1f) * tickEnv) * 1.4f +
                sin(2.0 * PI * 2100.0 * t).toFloat() * tickEnv * 0.28f
            buf[i] = tanh(((body + tick * 0.55f) * 1.25f).toDouble()).toFloat()
        }
        return normalize(buf, peak = 0.86f)
    }

    /** Dots & Boxes Box Claim (~220ms): Warm marimba/chime double-pop (523Hz -> 784Hz). */
    private fun synthDotsBoxClaim(): FloatArray {
        val len = (SAMPLE_RATE * 0.225f).toInt()
        val buf = FloatArray(len)
        addMarimbaTone(buf, startSec = 0.00f, durSec = 0.13f, freq = 523.25f, amp = 0.72f, decay = 13.5f)
        addBellTone(buf, startSec = 0.068f, durSec = 0.15f, freq = 783.99f, amp = 0.80f, decay = 11.0f)
        return normalize(applySoftReverb(buf, wet = 0.16f), peak = 0.90f)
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

    /** Mini Soundboard 1 — Drumroll (~1.10s): 18 rapid alternating snare hits swelling 0.25x->0.92x + cymbal crash. */
    private fun synthStingDrumroll(): FloatArray {
        val durationSec = 1.10f
        val totalSamples = (SAMPLE_RATE * durationSec).toInt()
        val buf = FloatArray(totalSamples)
        val rng = Random(4041)
        val snareBp = BiquadBandPass(1650f, 1.3f)
        val crashHp = BiquadHighPass(4200f, 0.85f)

        val hitCount = 18
        for (h in 0 until hitCount) {
            val frac = h.toFloat() / (hitCount - 1).toFloat()
            val startSec = frac * 0.78f
            val startIdx = (startSec * SAMPLE_RATE).toInt()
            val amp = 0.25f + 0.67f * (frac * frac)
            val altTone = if (h % 2 == 0) 205f else 222f
            val hitLen = (0.065f * SAMPLE_RATE).toInt()
            for (i in 0 until hitLen) {
                val idx = startIdx + i
                if (idx >= totalSamples) break
                val t = i.toFloat() / SAMPLE_RATE
                val noise = (rng.nextFloat() * 2f - 1f) * exp(-t * 48f)
                val shell = sin(2.0 * PI * altTone * t).toFloat() * exp(-t * 36f)
                buf[idx] += amp * (snareBp.process(noise) * 0.82f + shell * 0.32f)
            }
        }
        // Final cymbal crash at 0.80s
        val crashStart = (0.80f * SAMPLE_RATE).toInt()
        for (i in crashStart until totalSamples) {
            val t = (i - crashStart).toFloat() / SAMPLE_RATE
            val env = exp(-t * 6.5f) * min(1f, t / 0.006f)
            val white = rng.nextFloat() * 2f - 1f
            val shimmer = sin(2.0 * PI * 3240.0 * t).toFloat() * 0.22f +
                sin(2.0 * PI * 5180.0 * t).toFloat() * 0.16f +
                sin(2.0 * PI * 7420.0 * t).toFloat() * 0.12f
            buf[i] += 0.75f * env * (crashHp.process(white) * 0.75f + shimmer)
        }
        return normalize(buf, 0.90f)
    }

    /** Mini Soundboard 2 — Sad Trombone (~1.35s): descending 4-note brass D4->C#4->C4->B3 with vibrato droop. */
    private fun synthStingSadTrombone(): FloatArray {
        val durationSec = 1.35f
        val totalSamples = (SAMPLE_RATE * durationSec).toInt()
        val buf = FloatArray(totalSamples)
        val notes = listOf(
            Triple(0.00f, 0.24f, 293.66f), // D4
            Triple(0.26f, 0.24f, 277.18f), // C#4
            Triple(0.52f, 0.24f, 261.63f), // C4
            Triple(0.78f, 0.55f, 246.94f)  // B3 + comedic droop
        )
        notes.forEachIndexed { noteIdx, (startSec, lenSec, baseFreq) ->
            val startIdx = (startSec * SAMPLE_RATE).toInt()
            val lenSamples = (lenSec * SAMPLE_RATE).toInt()
            var phase = 0.0
            for (i in 0 until lenSamples) {
                val idx = startIdx + i
                if (idx >= totalSamples) break
                val t = i.toFloat() / SAMPLE_RATE
                val progress = i.toFloat() / lenSamples.toFloat()
                val freq = if (noteIdx == 3) {
                    val droop = 1f - 0.11f * progress * progress
                    val vib = 1f + 0.018f * sin(2.0 * PI * 6.4 * t).toFloat()
                    baseFreq * droop * vib
                } else {
                    val slightDip = 1f - 0.018f * progress
                    baseFreq * slightDip
                }
                phase += 2.0 * PI * freq / SAMPLE_RATE
                // Rich brass harmonic sum
                val brass = (
                    1.00f * sin(phase) +
                        0.72f * sin(2.0 * phase) +
                        0.48f * sin(3.0 * phase) +
                        0.28f * sin(4.0 * phase) +
                        0.15f * sin(5.0 * phase)
                    ).toFloat()
                val attack = min(1f, t / 0.022f)
                val release = if (progress > 0.82f) ((1f - progress) / 0.18f).coerceIn(0f, 1f) else 1f
                buf[idx] += 0.42f * attack * release * tanh(brass * 0.65).toFloat()
            }
        }
        return normalize(buf, 0.88f)
    }

    /** Mini Soundboard 3 — Slow Clap (~1.20s): 3 dry sarcastic claps at 0ms, 410ms, 820ms (band-pass 900–2400Hz). */
    private fun synthStingSlowClap(): FloatArray {
        val durationSec = 1.20f
        val totalSamples = (SAMPLE_RATE * durationSec).toInt()
        val buf = FloatArray(totalSamples)
        val rng = Random(8181)
        val clapOffsetsSec = listOf(0.00f, 0.41f, 0.82f)
        val bpLow = BiquadBandPass(1150f, 1.4f)
        val bpHigh = BiquadBandPass(2050f, 1.6f)

        clapOffsetsSec.forEachIndexed { cIdx, startSec ->
            val baseStart = (startSec * SAMPLE_RATE).toInt()
            // 3 tight micro-slap bursts per clap for realistic palm slap texture
            val microOffsets = intArrayOf(0, (0.009f * SAMPLE_RATE).toInt(), (0.019f * SAMPLE_RATE).toInt())
            val clapLen = (0.145f * SAMPLE_RATE).toInt()
            val gain = 0.84f + cIdx * 0.06f
            for (i in 0 until clapLen) {
                val idx = baseStart + i
                if (idx >= totalSamples) break
                var env = 0f
                for (m in microOffsets.indices) {
                    val rel = i - microOffsets[m]
                    if (rel >= 0) {
                        val rt = rel.toFloat() / SAMPLE_RATE
                        val weight = if (m == 2) 1.0f else 0.58f
                        val decay = if (m == 2) 26f else 85f
                        env += weight * exp(-rt * decay)
                    }
                }
                val noise = rng.nextFloat() * 2f - 1f
                val shaped = bpLow.process(noise) * 0.62f + bpHigh.process(noise) * 0.58f
                buf[idx] += gain * env * shaped
            }
        }
        return normalize(buf, 0.90f)
    }

    /** Mini Soundboard 4 — Dramatic (~0.95s): 3-hit "Dun–Dun–DUUUUN!" G3->G3->Eb3 + sub-octave G2->G2->Eb2. */
    private fun synthStingDramatic(): FloatArray {
        val durationSec = 0.95f
        val totalSamples = (SAMPLE_RATE * durationSec).toInt()
        val buf = FloatArray(totalSamples)
        val hits = listOf(
            Triple(0.00f, 0.14f, 196.00f), // G3 (+ G2)
            Triple(0.18f, 0.14f, 196.00f), // G3 (+ G2)
            Triple(0.36f, 0.58f, 155.56f)  // Eb3 (+ Eb2)
        )
        hits.forEachIndexed { hIdx, (startSec, lenSec, freqHigh) ->
            val startIdx = (startSec * SAMPLE_RATE).toInt()
            val lenSamples = (lenSec * SAMPLE_RATE).toInt()
            val freqLow = freqHigh * 0.5f
            val amp = if (hIdx == 2) 1.0f else 0.78f
            for (i in 0 until lenSamples) {
                val idx = startIdx + i
                if (idx >= totalSamples) break
                val t = i.toFloat() / SAMPLE_RATE
                val attack = min(1f, t / 0.012f)
                val decayRate = if (hIdx == 2) 3.4f else 11.5f
                val env = attack * exp(-t * decayRate)
                val main = (
                    0.85f * sin(2.0 * PI * freqHigh * t) +
                        0.55f * sin(2.0 * PI * freqHigh * 2.0 * t) +
                        0.32f * sin(2.0 * PI * freqHigh * 3.0 * t) +
                        0.95f * sin(2.0 * PI * freqLow * t) +
                        0.45f * sin(2.0 * PI * freqLow * 2.0 * t)
                    ).toFloat()
                buf[idx] += amp * env * tanh(main * 0.72).toFloat()
            }
        }
        return normalize(buf, 0.92f)
    }

    /**
     * Truth & Dare Wheel Peg Flapper Click (~26ms, 48 kHz mono):
     * Crisp wooden/acrylic peg strike (short 2ms bandpass impulse @ 2.5 kHz + damped 940 Hz & 2180 Hz wood modes).
     */
    private fun synthWheelPegTick(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.026f).toInt()
        val buf = FloatArray(totalSamples)
        val rng = Random(9_137)
        val clickLen = (SAMPLE_RATE * 0.0020f).toInt().coerceAtLeast(16)
        val bp = BiquadBandPass(centerFreq = 2_550f, q = 2.6f)

        for (i in 0 until totalSamples) {
            val t = i.toFloat() / SAMPLE_RATE
            val impulse = if (i < clickLen) {
                val win = sin(PI * i.toDouble() / clickLen.toDouble()).toFloat()
                (rng.nextFloat() * 2f - 1f) * win
            } else {
                0f
            }
            val snap = bp.process(impulse) * 0.62f
            val atk = min(1f, t / 0.0003f)
            val woodBody = (
                sin(2.0 * PI * 940.0 * t).toFloat() * exp(-t / 0.0042f) * 0.58f +
                    sin(2.0 * PI * 2_180.0 * t).toFloat() * exp(-t / 0.0024f) * 0.34f +
                    sin(2.0 * PI * 420.0 * t).toFloat() * exp(-t / 0.0060f) * 0.22f
                ) * atk
            buf[i] = snap + woodBody
        }
        return normalize(buf, 0.88f)
    }

    /**
     * Truth & Dare Wheel Lock-In Celebratory Chime (~0.52s, 48 kHz mono):
     * Warm ascending 4-note glockenspiel/marimba fanfare (G5 -> B5 -> D6 -> G6).
     */
    private fun synthWheelLandChime(): FloatArray {
        val totalSamples = (SAMPLE_RATE * 0.54f).toInt()
        val buf = FloatArray(totalSamples)
        val notes = listOf(
            Pair(0.00f, 783.99f),   // G5
            Pair(0.065f, 987.77f),  // B5
            Pair(0.130f, 1174.66f), // D6
            Pair(0.200f, 1567.98f)  // G6
        )
        notes.forEachIndexed { idx, (startSec, freq) ->
            val startIdx = (startSec * SAMPLE_RATE).toInt()
            val decay = if (idx == notes.lastIndex) 6.5f else 11.0f
            val amp = if (idx == notes.lastIndex) 0.95f else 0.72f
            for (i in startIdx until totalSamples) {
                val t = (i - startIdx).toFloat() / SAMPLE_RATE
                val atk = min(1f, t / 0.003f)
                val env = atk * exp(-t * decay)
                val tone = (
                    0.78f * sin(2.0 * PI * freq * t) +
                        0.28f * sin(2.0 * PI * freq * 2.0 * t) * exp(-t * 14f) +
                        0.12f * sin(2.0 * PI * freq * 3.0 * t) * exp(-t * 20f)
                    ).toFloat()
                buf[i] += amp * env * tone
            }
        }
        return normalize(buf, 0.90f)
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
