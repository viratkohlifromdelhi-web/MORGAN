package com.example.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.database.ContentObserver
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log
import androidx.annotation.RequiresApi
import com.example.data.feedback.CooldownGroup
import com.example.data.feedback.FeedbackCapabilities
import com.example.data.feedback.FeedbackCategory
import com.example.data.feedback.FeedbackDecision
import com.example.data.feedback.FeedbackDiagnosticsRingBuffer
import com.example.data.feedback.FeedbackEnvironment
import com.example.data.feedback.FeedbackEvent
import com.example.data.feedback.FeedbackEventKind
import com.example.data.feedback.FeedbackEventRecord
import com.example.data.feedback.FeedbackLevel
import com.example.data.feedback.FeedbackOrigin
import com.example.data.feedback.FeedbackPolicyEngine
import com.example.data.feedback.FeedbackPreferencesState
import com.example.data.feedback.HapticDecision
import com.example.data.feedback.HapticKind
import com.example.data.feedback.HapticStrength
import com.example.data.feedback.MonotonicClock
import com.example.data.feedback.ReduceMotionPreference
import com.example.data.feedback.SoftEffectId
import com.example.data.feedback.SoftEffects
import com.example.data.feedback.SuppressionReason
import java.io.File
import java.io.BufferedOutputStream
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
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
    private const val KEY_UI_LEVEL = "ui_level"
    private const val KEY_MESSAGE_LEVEL = "message_level"
    private const val KEY_GAME_LEVEL = "game_level"
    private const val KEY_SOUNDBOARD_ENABLED = "soundboard_enabled"
    private const val KEY_SOUNDBOARD_CAP = "soundboard_volume_cap"
    private const val KEY_HAPTIC_STRENGTH = "haptic_strength"
    private const val KEY_REDUCE_MOTION = "reduce_motion"
    private const val KEY_QUIET_WHILE_TYPING = "quiet_while_typing"
    private const val SAMPLE_RATE = SoftEffects.SAMPLE_RATE
    private const val CACHE_DIR_NAME = "sfx_v10"

    private enum class Sfx(
        val rawResName: String,
        val fileName: String,
        val volume: Float = 0.88f,
        val preferProcedural: Boolean = false,
        val softEffect: SoftEffectId? = null
    ) {
        SILENT_WARMUP("sfx_silent_warmup", "sfx_silent_warmup.wav", 0.001f, preferProcedural = true),
        UI_TAP("sfx_ui_tap", "sfx_ui_tap.wav", SoftEffectId.FELT.baseGain, preferProcedural = true, softEffect = SoftEffectId.FELT),
        UI_LATCH("sfx_ui_latch", "sfx_ui_latch.wav", SoftEffectId.LATCH.baseGain, preferProcedural = true, softEffect = SoftEffectId.LATCH),
        UI_CLOSE("sfx_ui_close", "sfx_ui_close.wav", SoftEffectId.CLOSE.baseGain, preferProcedural = true, softEffect = SoftEffectId.CLOSE),
        MSG_SENT("sfx_msg_sent", "sfx_msg_sent.wav", SoftEffectId.PAPER.baseGain, preferProcedural = true, softEffect = SoftEffectId.PAPER),
        MSG_RECEIVED("sfx_msg_received", "sfx_msg_received.wav", SoftEffectId.BRUSH.baseGain, preferProcedural = true, softEffect = SoftEffectId.BRUSH),
        EMOJI_POP("sfx_emoji_pop", "sfx_emoji_pop.wav", SoftEffectId.BUBBLE.baseGain, preferProcedural = true, softEffect = SoftEffectId.BUBBLE),
        UI_GRIP("sfx_ui_grip", "sfx_ui_grip.wav", SoftEffectId.GRIP.baseGain, preferProcedural = true, softEffect = SoftEffectId.GRIP),
        BOARD_WOOD("sfx_board_wood", "sfx_board_wood.wav", SoftEffectId.WOOD.baseGain, preferProcedural = true, softEffect = SoftEffectId.WOOD),
        BOARD_HEAVY("sfx_board_heavy", "sfx_board_heavy.wav", SoftEffectId.HEAVY.baseGain, preferProcedural = true, softEffect = SoftEffectId.HEAVY),
        BOARD_GRAIN("sfx_board_grain", "sfx_board_grain.wav", SoftEffectId.GRAIN.baseGain, preferProcedural = true, softEffect = SoftEffectId.GRAIN),
        ACTION_STOP("sfx_action_stop", "sfx_action_stop.wav", SoftEffectId.STOP.baseGain, preferProcedural = true, softEffect = SoftEffectId.STOP),
        EVENT_PUFF("sfx_event_puff", "sfx_event_puff.wav", SoftEffectId.PUFF.baseGain, preferProcedural = true, softEffect = SoftEffectId.PUFF),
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
        INVALID_ACTION("sfx_invalid_tap", "sfx_invalid_tap.wav", SoftEffectId.STOP.baseGain, preferProcedural = true, softEffect = SoftEffectId.STOP),
        TURN_ALERT("sfx_turn_alert", "sfx_turn_alert.wav", 0.78f),
        LADDER_CLIMB("sfx_ladder_climb", "sfx_ladder_climb.wav", 0.94f),
        SNAKE_SLIDE("sfx_snake_slide", "sfx_snake_slide.wav", 0.94f),
        CHESS_MOVE("sfx_chess_move", "sfx_chess_move.wav", SoftEffectId.WOOD.baseGain, preferProcedural = true, softEffect = SoftEffectId.WOOD),
        CHESS_CAPTURE("sfx_chess_capture", "sfx_chess_capture.wav", SoftEffectId.HEAVY.baseGain, preferProcedural = true, softEffect = SoftEffectId.HEAVY),
        CHESS_CASTLE("sfx_chess_castle", "sfx_chess_castle.wav", SoftEffectId.WOOD.baseGain, preferProcedural = true, softEffect = SoftEffectId.WOOD),
        CHESS_CHECK("sfx_chess_check", "sfx_chess_check.wav", SoftEffectId.STOP.baseGain, preferProcedural = true, softEffect = SoftEffectId.STOP),
        CHESS_PROMOTE("sfx_chess_promote", "sfx_chess_promote.wav", SoftEffectId.PUFF.baseGain, preferProcedural = true, softEffect = SoftEffectId.PUFF),
        DOTS_LINE_DRAW("sfx_dots_line", "sfx_dots_line.wav", SoftEffectId.GRAIN.baseGain, preferProcedural = true, softEffect = SoftEffectId.GRAIN),
        DOTS_BOX_CLAIM("sfx_dots_box", "sfx_dots_box.wav", SoftEffectId.PUFF.baseGain, preferProcedural = true, softEffect = SoftEffectId.PUFF),
        STING_DRUMROLL("sfx_sting_drumroll", "sfx_sting_drumroll.ogg", 1.0f),
        STING_SAD_TROMBONE("sfx_sting_sad_trombone", "sfx_sting_sad_trombone.wav", 1.0f),
        STING_SLOW_CLAP("sfx_sting_slow_clap", "sfx_sting_slow_clap.ogg", 1.0f),
        STING_DRAMATIC("sfx_sting_dramatic", "sfx_sting_dramatic.ogg", 1.0f),
        // Google Actions Sound Library reactions (res/raw/*.ogg, normalized to -0.8 dBTP)
        STING_LAUGH("sfx_sting_laugh", "sfx_sting_laugh.ogg", 1.0f),
        STING_CHEER("sfx_sting_cheer", "sfx_sting_cheer.ogg", 1.0f),
        STING_CLOWN_HORN("sfx_sting_clown_horn", "sfx_sting_clown_horn.ogg", 1.0f),
        STING_BOING("sfx_sting_boing", "sfx_sting_boing.ogg", 1.0f),
        STING_BONK("sfx_sting_bonk", "sfx_sting_bonk.ogg", 1.0f),
        STING_SLIDE_WHISTLE("sfx_sting_slide_whistle", "sfx_sting_slide_whistle.ogg", 1.0f),
        STING_CHARGE("sfx_sting_charge", "sfx_sting_charge.ogg", 1.0f),
        STING_SIREN("sfx_sting_siren", "sfx_sting_siren.ogg", 1.0f),
        STING_COWBELL("sfx_sting_cowbell", "sfx_sting_cowbell.ogg", 1.0f),
        STING_POP("sfx_sting_pop", "sfx_sting_pop.ogg", 1.0f),
        STING_CLANG("sfx_sting_clang", "sfx_sting_clang.ogg", 1.0f),
        STING_MAGIC("sfx_sting_magic", "sfx_sting_magic.ogg", 1.0f),
        STING_CRASH("sfx_sting_crash", "sfx_sting_crash.ogg", 1.0f),
        STING_THUNDER("sfx_sting_thunder", "sfx_sting_thunder.ogg", 1.0f),
        STING_SIREN_WHISTLE("sfx_sting_siren_whistle", "sfx_sting_siren_whistle.ogg", 1.0f),
        STING_DINNER_BELL("sfx_sting_dinner_bell", "sfx_sting_dinner_bell.ogg", 1.0f),
        STING_CAR_HORN("sfx_sting_car_horn", "sfx_sting_car_horn.ogg", 1.0f),
        STING_CRICKETS("sfx_sting_crickets", "sfx_sting_crickets.ogg", 1.0f),
        WHEEL_PEG_TICK("sfx_wheel_peg_tick", "sfx_wheel_peg_tick.wav", SoftEffectId.GRAIN.baseGain, preferProcedural = true, softEffect = SoftEffectId.GRAIN),
        WHEEL_LAND_CHIME("sfx_wheel_land_chime", "sfx_wheel_land_chime.wav", SoftEffectId.PUFF.baseGain, preferProcedural = true, softEffect = SoftEffectId.PUFF);

        companion object {
            fun forSoftEffect(effect: SoftEffectId): Sfx = when (effect) {
                SoftEffectId.FELT -> UI_TAP
                SoftEffectId.LATCH -> UI_LATCH
                SoftEffectId.CLOSE -> UI_CLOSE
                SoftEffectId.PAPER -> MSG_SENT
                SoftEffectId.BRUSH -> MSG_RECEIVED
                SoftEffectId.BUBBLE -> EMOJI_POP
                SoftEffectId.GRIP -> UI_GRIP
                SoftEffectId.WOOD -> BOARD_WOOD
                SoftEffectId.HEAVY -> BOARD_HEAVY
                SoftEffectId.GRAIN -> BOARD_GRAIN
                SoftEffectId.STOP -> ACTION_STOP
                SoftEffectId.PUFF -> EVENT_PUFF
            }
        }
    }

    private val hapticsInitialized = AtomicBoolean(false)
    private val soundPoolInitStarted = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    private var vibrator: Vibrator? = null

    @Volatile private var deviceHasVibrator = false
    @Volatile private var deviceHasAmplitudeControl = false
    @Volatile private var supportedPrimitives: Set<Int> = emptySet()
    @Volatile private var systemTouchHapticsEnabled = true
    @Volatile private var touchHapticsObserver: ContentObserver? = null

    @Volatile
    private var soundPool: SoundPool? = null
    private val poolGeneration = AtomicInteger(0)

    private val soundIds = ConcurrentHashMap<Sfx, Int>()
    private val loadedIds = ConcurrentHashMap<Int, Boolean>()
    private val stingLock = Any()
    private val policyLock = Any()

    private val policyEngine = FeedbackPolicyEngine(
        clock = MonotonicClock { SystemClock.elapsedRealtimeNanos() }
    )
    val diagnostics = FeedbackDiagnosticsRingBuffer()
    private val localActionSeq = AtomicLong(0L)

    @Volatile
    private var activeStingStreamId: Int = 0

    @Volatile
    private var activeStingMediaPlayer: MediaPlayer? = null

    @Volatile
    private var activeRoutineSlotUntilMs: Long = 0L

    private val activeBoardSlotUntilMs = longArrayOf(0L, 0L)

    @Volatile
    private var lastAudioWarmUpAtMs: Long = 0L

    @Volatile
    private var voiceDuckingActive: Boolean = false

    @Volatile
    private var lastDiceVariantIndex: Int = -1

    private val diceVariants = arrayOf(Sfx.DICE_ROLL_0, Sfx.DICE_ROLL_1, Sfx.DICE_ROLL_2)

    private val _preferencesState = MutableStateFlow(FeedbackPreferencesState())
    val preferencesState: StateFlow<FeedbackPreferencesState> = _preferencesState.asStateFlow()

    private val _environment = MutableStateFlow(FeedbackEnvironment())
    val environment: StateFlow<FeedbackEnvironment> = _environment.asStateFlow()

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
        ReactionPreferences.init(app)
        if (!hapticsInitialized.compareAndSet(false, true)) return

        val sp = runCatching {
            app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }.getOrNull()
        prefs = sp
        if (sp != null) {
            val masterSound = sp.getBoolean(KEY_SOUND_ENABLED, true)
            val masterHaptics = sp.getBoolean(KEY_HAPTICS_ENABLED, true)
            val restored = FeedbackPreferencesState(
                soundEnabled = masterSound,
                hapticsEnabled = masterHaptics,
                uiLevel = FeedbackLevel.fromStored(sp.getString(KEY_UI_LEVEL, null)),
                messageLevel = FeedbackLevel.fromStored(sp.getString(KEY_MESSAGE_LEVEL, null)),
                gameLevel = FeedbackLevel.fromStored(sp.getString(KEY_GAME_LEVEL, null)),
                soundboardEnabled = sp.getBoolean(KEY_SOUNDBOARD_ENABLED, masterSound),
                soundboardVolumeCap = sp.getFloat(KEY_SOUNDBOARD_CAP, 1.0f).coerceIn(0f, 1f),
                hapticStrength = HapticStrength.fromStored(sp.getString(KEY_HAPTIC_STRENGTH, null)),
                reduceMotionOverride = ReduceMotionPreference.fromStored(sp.getString(KEY_REDUCE_MOTION, null)),
                quietWhileTyping = sp.getBoolean(KEY_QUIET_WHILE_TYPING, true)
            )
            _preferencesState.value = restored
            _soundEnabled.value = masterSound
            _hapticsEnabled.value = masterHaptics
        }
        vibrator = resolveVibrator(app)
        refreshSystemTouchHaptics(app)
        if (touchHapticsObserver == null) synchronized(this) {
            if (touchHapticsObserver == null) {
                val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) {
                        refreshSystemTouchHaptics(app)
                    }
                }
                runCatching {
                    app.contentResolver.registerContentObserver(
                        Settings.System.getUriFor(Settings.System.HAPTIC_FEEDBACK_ENABLED),
                        false,
                        observer
                    )
                    touchHapticsObserver = observer
                }
            }
        }
        // Capability queries cross Binder; do them once during startup, never in click/tick paths.
        val vib = vibrator
        if (vib != null) runCatching {
            deviceHasVibrator = vib.hasVibrator()
            if (deviceHasVibrator) {
                deviceHasAmplitudeControl = vib.hasAmplitudeControl()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val candidates = buildList {
                        add(VibrationEffect.Composition.PRIMITIVE_TICK)
                        add(VibrationEffect.Composition.PRIMITIVE_CLICK)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(VibrationEffect.Composition.PRIMITIVE_THUD)
                        add(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)
                    }
                    supportedPrimitives = candidates.filter { vib.areAllPrimitivesSupported(it) }.toSet()
                }
            }
        }
    }

    /**
     * Lazily initializes `SoundPool` and loads 48 kHz SFX banks on a background IO thread —
     * called either at startup, by [ScopedGameAssetLoader], or on-demand when playback is requested.
     */
    fun ensureSoundPoolLoadedAsync(context: Context? = appContext) {
        val app = context?.applicationContext ?: appContext ?: return
        initHapticsOnly(app)
        if (!soundPoolInitStarted.compareAndSet(false, true)) return

        val gen = poolGeneration.incrementAndGet()
        scope.launch {
            val pool = runCatching {
                // Mix seamlessly on top of Agora's 48 kHz GAME_STREAMING media stream:
                // strictly USAGE_GAME + CONTENT_TYPE_SONIFICATION and NEVER request AudioManager
                // audio focus (AUDIOFOCUS_GAIN / AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).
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

            if (pool == null) {
                soundPoolInitStarted.set(false)
                return@launch
            }
            soundPool = pool
            pool.setOnLoadCompleteListener { _, sampleId, status ->
                if (poolGeneration.get() != gen) return@setOnLoadCompleteListener
                if (status == 0) {
                    loadedIds[sampleId] = true
                    if (soundIds[Sfx.SILENT_WARMUP] == sampleId) warmUpAudioMixer()
                } else {
                    Log.d(TAG, "SoundPool sample load failed (sampleId=$sampleId, status=$status)")
                }
            }
            prepareAndLoadAllSounds(app, pool, gen)
            // Close the load-callback race: a very fast callback can run before soundIds is filled.
            warmUpAudioMixer()
        }
    }

    fun init(context: Context) {
        initHapticsOnly(context)
        ensureSoundPoolLoadedAsync(context)
    }

    /**
     * Stops game sting playback. The shared pool also serves chat and UI, so keep it alive.
     */
    fun releaseGameAudioStreams() {
        synchronized(stingLock) { stopActiveStingLocked() }
    }

    fun get(context: Context): FeedbackManager {
        initHapticsOnly(context)
        return this
    }

    private fun updatePreferences(transform: (FeedbackPreferencesState) -> FeedbackPreferencesState) {
        val next = transform(_preferencesState.value)
        _preferencesState.value = next
        _soundEnabled.value = next.soundEnabled
        _hapticsEnabled.value = next.hapticsEnabled
        runCatching {
            prefs?.edit()?.apply {
                putBoolean(KEY_SOUND_ENABLED, next.soundEnabled)
                putBoolean(KEY_HAPTICS_ENABLED, next.hapticsEnabled)
                putString(KEY_UI_LEVEL, next.uiLevel.name)
                putString(KEY_MESSAGE_LEVEL, next.messageLevel.name)
                putString(KEY_GAME_LEVEL, next.gameLevel.name)
                putBoolean(KEY_SOUNDBOARD_ENABLED, next.soundboardEnabled)
                putFloat(KEY_SOUNDBOARD_CAP, next.soundboardVolumeCap)
                putString(KEY_HAPTIC_STRENGTH, next.hapticStrength.name)
                putString(KEY_REDUCE_MOTION, next.reduceMotionOverride.name)
                putBoolean(KEY_QUIET_WHILE_TYPING, next.quietWhileTyping)
                apply()
            }
        }
    }

    fun setSoundEnabled(enabled: Boolean) {
        updatePreferences { it.copy(soundEnabled = enabled) }
        if (!enabled) {
            synchronized(stingLock) { stopActiveStingLocked() }
        }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        updatePreferences { it.copy(hapticsEnabled = enabled) }
        if (!enabled) {
            runCatching { vibrator?.cancel() }
        }
    }

    fun setUiLevel(level: FeedbackLevel) = updatePreferences { it.copy(uiLevel = level) }
    fun setMessageLevel(level: FeedbackLevel) = updatePreferences { it.copy(messageLevel = level) }
    fun setGameLevel(level: FeedbackLevel) = updatePreferences { it.copy(gameLevel = level) }
    fun setSoundboardEnabled(enabled: Boolean) {
        updatePreferences { it.copy(soundboardEnabled = enabled) }
        if (!enabled) synchronized(stingLock) { stopActiveStingLocked() }
    }
    fun setSoundboardVolumeCap(cap: Float) = updatePreferences {
        it.copy(soundboardVolumeCap = cap.coerceIn(0f, 1f))
    }
    fun setHapticStrength(strength: HapticStrength) = updatePreferences { it.copy(hapticStrength = strength) }
    fun setReduceMotionOverride(pref: ReduceMotionPreference) = updatePreferences {
        it.copy(reduceMotionOverride = pref)
    }
    fun setQuietWhileTyping(enabled: Boolean) = updatePreferences { it.copy(quietWhileTyping = enabled) }
    fun restoreGentleDefaults() = updatePreferences { it.withGentleDefaultsPreservingMasters() }

    fun toggleSound(): Boolean {
        val next = !_soundEnabled.value
        setSoundEnabled(next)
        return next
    }

    fun toggleHaptics(): Boolean {
        val next = !_hapticsEnabled.value
        setHapticsEnabled(next)
        if (next) {
            dispatchUi(FeedbackEventKind.UI_SELECT, id = "toggle_haptics_${nextLocalId()}")
        }
        return next
    }

    /**
     * Smoothly ducks SoundPool SFX during an active Agora live voice channel.
     */
    fun setVoiceDucking(active: Boolean) {
        voiceDuckingActive = active
        _environment.value = _environment.value.copy(inLiveVoiceCall = active)
    }

    fun setMicRecordingActive(active: Boolean) {
        _environment.value = _environment.value.copy(isMicRecording = active)
        if (active) synchronized(stingLock) { stopActiveStingLocked() }
    }

    fun setVoiceNotePlaying(active: Boolean) {
        _environment.value = _environment.value.copy(isVoiceNotePlaying = active)
    }

    fun setTypingDraftNonEmpty(nonEmpty: Boolean) {
        _environment.value = _environment.value.copy(isTypingDraftNonEmpty = nonEmpty)
    }

    fun setForegroundConversation(chatId: String?) {
        _environment.value = _environment.value.copy(foregroundConversationId = chatId?.takeIf { it.isNotBlank() })
    }

    fun initializeRoomRevision(roomId: String, revision: Long) {
        synchronized(policyLock) {
            policyEngine.initializeRoomRevision(roomId, revision)
        }
    }

    fun resetRoomRevision(roomId: String) {
        synchronized(policyLock) {
            policyEngine.resetRoomRevision(roomId)
        }
    }

    fun nextLocalId(): String = localActionSeq.incrementAndGet().toString()

    fun isSampleReady(effect: SoftEffectId): Boolean {
        val sfx = Sfx.forSoftEffect(effect)
        val id = soundIds[sfx] ?: return false
        return loadedIds[id] == true
    }

    fun dispatchUi(kind: FeedbackEventKind, id: String = nextLocalId()) {
        dispatch(
            FeedbackEvent(
                id = id,
                kind = kind,
                origin = FeedbackOrigin.LOCAL
            )
        )
    }

    /**
     * Dispatches policy-resolved haptics only (skipping SoundPool audio) for embedded WebViews
     * that synthesize their own spatial sound engine.
     */
    fun dispatchHapticOnly(kind: FeedbackEventKind, id: String = nextLocalId()) {
        val nowMs = SystemClock.elapsedRealtimeNanos() / 1_000_000L
        val decision = synchronized(policyLock) {
            policyEngine.resolve(
                event = FeedbackEvent(id = id, kind = kind, origin = FeedbackOrigin.LOCAL),
                prefs = _preferencesState.value,
                env = currentEnvironment(),
                caps = currentCapabilities(),
                nowMs = nowMs
            )
        }
        if (decision.haptic.allow) {
            performHapticDecision(decision.haptic)
        }
    }

    fun preview(kind: FeedbackEventKind) {
        dispatch(
            FeedbackEvent(
                id = "preview_${kind.name}_${nextLocalId()}",
                kind = kind,
                origin = FeedbackOrigin.LOCAL,
                isPreview = true
            )
        )
    }

    fun dispatch(
        event: FeedbackEvent,
        visualChangedAtNanos: Long = SystemClock.elapsedRealtimeNanos()
    ) {
        val acceptedAtNanos = SystemClock.elapsedRealtimeNanos()
        val env = currentEnvironment()
        val caps = currentCapabilities()
        val decision = synchronized(policyLock) {
            policyEngine.resolve(
                event = event,
                prefs = _preferencesState.value,
                env = env,
                caps = caps,
                nowMs = acceptedAtNanos / 1_000_000L
            )
        }

        var audioRequestedAtNanos = 0L
        var hapticRequestedAtNanos = 0L
        var sampleReady = false
        var playbackFailed = false
        var suppression = decision.suppressionReason

        if (decision.audioAllowed && decision.soundEffect != null) {
            val sfx = Sfx.forSoftEffect(decision.soundEffect)
            val pool = soundPool
            val sampleId = soundIds[sfx]
            sampleReady = pool != null && sampleId != null && loadedIds[sampleId] == true
            if (!sampleReady) {
                ensureSoundPoolLoadedAsync()
                if (suppression == SuppressionReason.NONE) {
                    suppression = SuppressionReason.SAMPLE_NOT_READY
                }
            } else {
                val nowMs = acceptedAtNanos / 1_000_000L
                val slotAvailable = claimLogicalSlot(
                    isBoardSlot = event.kind.boardSlot,
                    durationMs = decision.soundEffect.totalMs.toLong(),
                    nowMs = nowMs,
                    allowPreemptRoutine = event.kind == FeedbackEventKind.MSG_LOCAL_SEND
                )
                if (!slotAvailable) {
                    if (suppression == SuppressionReason.NONE) {
                        suppression = SuppressionReason.POOL_SLOT_SATURATED
                    }
                } else {
                    audioRequestedAtNanos = SystemClock.elapsedRealtimeNanos()
                    val streamId = runCatching {
                        pool!!.play(
                            sampleId!!,
                            decision.gain,
                            decision.gain,
                            event.kind.cooldownGroup.priority,
                            0,
                            1.0f
                        )
                    }.getOrDefault(0)
                    if (streamId == 0) {
                        playbackFailed = true
                        suppression = SuppressionReason.ZERO_STREAM_ID
                    }
                }
            }
        }

        if (decision.haptic.allow) {
            hapticRequestedAtNanos = SystemClock.elapsedRealtimeNanos()
            performHapticDecision(decision.haptic)
        }

        diagnostics.record(
            FeedbackEventRecord(
                eventIdHash = event.id.hashCode(),
                sourceKind = event.kind.sourceKind,
                eventKind = event.kind,
                acceptedAtNanos = acceptedAtNanos,
                visualChangedAtNanos = visualChangedAtNanos,
                audioRequestedAtNanos = audioRequestedAtNanos,
                hapticRequestedAtNanos = hapticRequestedAtNanos,
                firstObservedFrameNanos = acceptedAtNanos,
                sampleReady = sampleReady,
                playbackFailed = playbackFailed,
                suppressionReason = suppression
            )
        )
    }

    fun isSystemTouchHapticsEnabled(): Boolean = systemTouchHapticsEnabled

    private fun currentEnvironment(): FeedbackEnvironment {
        return _environment.value.copy(systemTouchHapticsEnabled = systemTouchHapticsEnabled)
    }

    private fun refreshSystemTouchHaptics(context: Context) {
        systemTouchHapticsEnabled = runCatching {
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.HAPTIC_FEEDBACK_ENABLED,
                1
            ) != 0
        }.getOrDefault(true)
    }

    private fun currentCapabilities(): FeedbackCapabilities = FeedbackCapabilities(
        sdkInt = Build.VERSION.SDK_INT,
        hasVibrator = deviceHasVibrator,
        hasAmplitudeControl = deviceHasAmplitudeControl,
        supportedPrimitives = supportedPrimitives
    )

    private fun claimLogicalSlot(
        isBoardSlot: Boolean,
        durationMs: Long,
        nowMs: Long,
        allowPreemptRoutine: Boolean = false
    ): Boolean =
        synchronized(policyLock) {
            if (!isBoardSlot) {
                if (!allowPreemptRoutine && nowMs < activeRoutineSlotUntilMs) return@synchronized false
                val nextUntil = nowMs + durationMs.coerceAtMost(90L)
                activeRoutineSlotUntilMs = if (nextUntil > activeRoutineSlotUntilMs) nextUntil else activeRoutineSlotUntilMs
                true
            } else {
                for (i in activeBoardSlotUntilMs.indices) {
                    if (nowMs >= activeBoardSlotUntilMs[i]) {
                        activeBoardSlotUntilMs[i] = nowMs + durationMs.coerceAtMost(140L)
                        return@synchronized true
                    }
                }
                false
            }
        }

    private fun performHapticDecision(decision: HapticDecision) {
        if (!decision.allow || decision.kind == HapticKind.H0) return
        val vib = vibrator ?: return
        if (!deviceHasVibrator) return
        if (decision.useFrameworkFallbackOnly) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vib.vibrate(
                        VibrationEffect.createOneShot(
                            decision.durationMs.coerceAtLeast(1L),
                            VibrationEffect.DEFAULT_AMPLITUDE
                        )
                    )
                } else {
                    @Suppress("DEPRECATION")
                    vib.vibrate(decision.durationMs.coerceAtLeast(1L))
                }
            }
            return
        }

        val usedPrimitive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            performPrimitiveForDecisionApi30(vib, decision)
        } else {
            false
        }
        if (!usedPrimitive && deviceHasAmplitudeControl) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vib.vibrate(
                        VibrationEffect.createOneShot(
                            decision.durationMs.coerceAtLeast(1L),
                            decision.amplitude.coerceIn(1, 90)
                        )
                    )
                } else {
                    @Suppress("DEPRECATION")
                    vib.vibrate(decision.durationMs.coerceAtLeast(1L))
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Public Game, Chat & UI Event Triggers
    // -------------------------------------------------------------------------

    fun playDiceRoll(isRemote: Boolean = false) {
        playDiceRollInternal(
            volumeScale = if (isRemote) 0.45f else 1.0f,
            isRemote = isRemote
        )
    }

    fun playDiceRoll(volumeScale: Float, remoteSubtleHaptic: Boolean = false) {
        playDiceRollInternal(
            volumeScale = if (remoteSubtleHaptic) 0.45f else volumeScale,
            isRemote = remoteSubtleHaptic
        )
    }

    private fun playDiceRollInternal(volumeScale: Float, isRemote: Boolean) {
        dispatch(
            FeedbackEvent(
                id = "dice_roll_${nextLocalId()}",
                kind = if (isRemote) FeedbackEventKind.GAME_BOARD_LAND else FeedbackEventKind.GAME_DICE_ROLL_REQUEST,
                origin = if (isRemote) FeedbackOrigin.REMOTE else FeedbackOrigin.LOCAL
            )
        )
        // Note: dice roll onset uses silent H1 on request; settled face plays WOOD / HEAVY via GAME_DICE_SETTLE*.
        if (volumeScale <= 0f) return
    }

    fun playRollSix() {
        dispatch(
            FeedbackEvent(
                id = "dice_six_${nextLocalId()}",
                kind = FeedbackEventKind.GAME_DICE_SETTLE_SIX,
                origin = FeedbackOrigin.LOCAL
            )
        )
    }

    fun playTokenHop(stepIndex: Int = 0, isRemote: Boolean = false) {
        dispatch(
            FeedbackEvent(
                id = "hop_${stepIndex}_${nextLocalId()}",
                kind = FeedbackEventKind.GAME_HOP_GRAIN,
                origin = if (isRemote) FeedbackOrigin.REMOTE else FeedbackOrigin.LOCAL
            )
        )
    }

    fun playTokenHop(pitchBoost: Float) {
        playTokenHop(stepIndex = ((pitchBoost - 1.0f) / 0.025f).toInt().coerceAtLeast(0), isRemote = false)
    }

    fun playTokenUnlock(isRemote: Boolean = false) {
        dispatch(
            FeedbackEvent(
                id = "unlock_${nextLocalId()}",
                kind = FeedbackEventKind.GAME_SPECIAL_LAND,
                origin = if (isRemote) FeedbackOrigin.REMOTE else FeedbackOrigin.LOCAL
            )
        )
    }

    fun playCaptureCut(isRemote: Boolean = false) {
        dispatch(
            FeedbackEvent(
                id = "capture_${nextLocalId()}",
                kind = FeedbackEventKind.GAME_CAPTURE,
                origin = if (isRemote) FeedbackOrigin.REMOTE else FeedbackOrigin.LOCAL
            )
        )
    }

    fun playSafeStar(isRemote: Boolean = false) {
        dispatch(
            FeedbackEvent(
                id = "safe_star_${nextLocalId()}",
                kind = FeedbackEventKind.GAME_SPECIAL_LAND,
                origin = if (isRemote) FeedbackOrigin.REMOTE else FeedbackOrigin.LOCAL
            )
        )
    }

    fun playHomeReached(isRemote: Boolean = false) {
        dispatch(
            FeedbackEvent(
                id = "home_reached_${nextLocalId()}",
                kind = FeedbackEventKind.GAME_SPECIAL_LAND,
                origin = if (isRemote) FeedbackOrigin.REMOTE else FeedbackOrigin.LOCAL
            )
        )
    }

    fun playVictoryFanfare(matchResultId: String = "match_${nextLocalId()}", isLocalWin: Boolean = true) {
        if (!isLocalWin) return
        dispatch(
            FeedbackEvent(
                id = "win_$matchResultId",
                kind = FeedbackEventKind.GAME_MATCH_WIN,
                origin = FeedbackOrigin.LOCAL
            )
        )
    }

    fun playVictory() = playVictoryFanfare()

    fun playVictoryEncore() {
        // Section 7: "One result per match. No automatic encore."
    }

    fun playLadderClimb(isRemote: Boolean = false) {
        dispatch(
            FeedbackEvent(
                id = "ladder_${nextLocalId()}",
                kind = FeedbackEventKind.GAME_SNAKE_OR_LADDER,
                origin = if (isRemote) FeedbackOrigin.REMOTE else FeedbackOrigin.LOCAL
            )
        )
    }

    fun playSnakeSlide(isRemote: Boolean = false) {
        dispatch(
            FeedbackEvent(
                id = "snake_${nextLocalId()}",
                kind = FeedbackEventKind.GAME_SNAKE_OR_LADDER,
                origin = if (isRemote) FeedbackOrigin.REMOTE else FeedbackOrigin.LOCAL
            )
        )
    }

    fun playChessMove(isRemote: Boolean = false) {
        dispatch(
            FeedbackEvent(
                id = "chess_move_${nextLocalId()}",
                kind = FeedbackEventKind.GAME_BOARD_LAND,
                origin = if (isRemote) FeedbackOrigin.REMOTE else FeedbackOrigin.LOCAL
            )
        )
    }

    fun playChessCapture(isRemote: Boolean = false) {
        dispatch(
            FeedbackEvent(
                id = "chess_capture_${nextLocalId()}",
                kind = FeedbackEventKind.GAME_CAPTURE,
                origin = if (isRemote) FeedbackOrigin.REMOTE else FeedbackOrigin.LOCAL
            )
        )
    }

    fun playChessCastle(isRemote: Boolean = false) {
        dispatch(
            FeedbackEvent(
                id = "chess_castle_${nextLocalId()}",
                kind = FeedbackEventKind.GAME_BOARD_LAND,
                origin = if (isRemote) FeedbackOrigin.REMOTE else FeedbackOrigin.LOCAL
            )
        )
    }

    fun playChessCheck(isLocalKingInCheck: Boolean = true) {
        if (!isLocalKingInCheck) return
        dispatch(
            FeedbackEvent(
                id = "chess_check_${nextLocalId()}",
                kind = FeedbackEventKind.GAME_CHESS_CHECK_LOCAL,
                origin = FeedbackOrigin.LOCAL
            )
        )
    }

    fun playChessPromote(isRemote: Boolean = false) {
        dispatch(
            FeedbackEvent(
                id = "chess_promote_${nextLocalId()}",
                kind = FeedbackEventKind.GAME_SPECIAL_LAND,
                origin = if (isRemote) FeedbackOrigin.REMOTE else FeedbackOrigin.LOCAL
            )
        )
    }

    fun playDotsLineDraw(isRemote: Boolean = false) {
        dispatch(
            FeedbackEvent(
                id = "dots_line_${nextLocalId()}",
                kind = FeedbackEventKind.GAME_DOTS_LINE,
                origin = if (isRemote) FeedbackOrigin.REMOTE else FeedbackOrigin.LOCAL
            )
        )
    }

    fun playDotsBoxClaim(chainCount: Int = 1, isRemote: Boolean = false) {
        dispatch(
            FeedbackEvent(
                id = "dots_box_${chainCount}_${nextLocalId()}",
                kind = FeedbackEventKind.GAME_SPECIAL_LAND,
                origin = if (isRemote) FeedbackOrigin.REMOTE else FeedbackOrigin.LOCAL
            )
        )
    }

    fun playWheelPegTick(speedFraction: Float = 0.5f, segmentId: String = nextLocalId()) {
        dispatch(
            FeedbackEvent(
                id = "wheel_peg_$segmentId",
                kind = FeedbackEventKind.TD_WHEEL_PEG,
                origin = FeedbackOrigin.LOCAL
            )
        )
    }

    fun playWheelLandChime(isLocalParticipant: Boolean = true, spinId: String = nextLocalId()) {
        dispatch(
            FeedbackEvent(
                id = "wheel_land_$spinId",
                kind = FeedbackEventKind.TD_WHEEL_LAND,
                origin = if (isLocalParticipant) FeedbackOrigin.LOCAL else FeedbackOrigin.REMOTE
            )
        )
    }

    fun playStrikeKick(isPower: Boolean = false, isRemote: Boolean = false) {
        dispatch(
            FeedbackEvent(
                id = "strike_kick_${nextLocalId()}",
                kind = if (isPower) FeedbackEventKind.GAME_CAPTURE else FeedbackEventKind.GAME_BOARD_LAND,
                origin = if (isRemote) FeedbackOrigin.REMOTE else FeedbackOrigin.LOCAL
            )
        )
    }

    fun playStrikePost() {
        dispatch(
            FeedbackEvent(
                id = "strike_post_${nextLocalId()}",
                kind = FeedbackEventKind.GAME_CHESS_CHECK_LOCAL,
                origin = FeedbackOrigin.LOCAL
            )
        )
    }

    fun playStrikeWall() {
        dispatch(
            FeedbackEvent(
                id = "strike_wall_${nextLocalId()}",
                kind = FeedbackEventKind.GAME_DOTS_LINE,
                origin = FeedbackOrigin.LOCAL
            )
        )
    }

    fun playStrikePowerUp() {
        dispatch(
            FeedbackEvent(
                id = "strike_powerup_${nextLocalId()}",
                kind = FeedbackEventKind.GAME_SPECIAL_LAND,
                origin = FeedbackOrigin.LOCAL
            )
        )
    }

    fun playStrikeGoal(isLocalScore: Boolean = true) {
        dispatch(
            FeedbackEvent(
                id = "strike_goal_${nextLocalId()}",
                kind = if (isLocalScore) FeedbackEventKind.GAME_MATCH_WIN else FeedbackEventKind.GAME_SPECIAL_LAND,
                origin = if (isLocalScore) FeedbackOrigin.LOCAL else FeedbackOrigin.REMOTE
            )
        )
    }

    fun playStrikeWhistle() {
        dispatch(
            FeedbackEvent(
                id = "strike_whistle_${nextLocalId()}",
                kind = FeedbackEventKind.GAME_TURN_LOCAL,
                origin = FeedbackOrigin.LOCAL
            )
        )
    }

    fun playStrikeFullTime(didWin: Boolean) {
        dispatch(
            FeedbackEvent(
                id = "strike_fulltime_${nextLocalId()}",
                kind = if (didWin) FeedbackEventKind.GAME_MATCH_WIN else FeedbackEventKind.GAME_INVALID,
                origin = FeedbackOrigin.LOCAL
            )
        )
    }

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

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
            "clang" -> Sfx.STING_CLANG
            "magic" -> Sfx.STING_MAGIC
            "crash" -> Sfx.STING_CRASH
            "thunder" -> Sfx.STING_THUNDER
            "siren_whistle" -> Sfx.STING_SIREN_WHISTLE
            "dinner_bell" -> Sfx.STING_DINNER_BELL
            "car_horn" -> Sfx.STING_CAR_HORN
            "crickets" -> Sfx.STING_CRICKETS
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
        if (!_hapticsEnabled.value || _environment.value.isMicRecording) return
        dispatchUi(FeedbackEventKind.UI_SELECT, id = "sting_haptic_${sfx.name}_${nextLocalId()}")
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
        val prefSnapshot = _preferencesState.value
        val envSnapshot = _environment.value
        if (!prefSnapshot.soundEnabled || !prefSnapshot.soundboardEnabled || envSnapshot.isMicRecording) {
            onStarted()
            return
        }
        val effectiveVolume = (
            sfx.volume *
                prefSnapshot.soundboardVolumeCap.coerceIn(0f, 1f) *
                if (envSnapshot.inLiveVoiceCall) 0.62f else 1.0f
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
                        SoftEffects.writeWavAtomic(file, synthesize(sfx))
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

    /** Soft rubber contact for reactions and positive votes. */
    fun playEmojiPop(reactionId: String = nextLocalId()) {
        dispatch(
            FeedbackEvent(
                id = "reaction_$reactionId",
                kind = FeedbackEventKind.MSG_REACTION_ADD,
                origin = FeedbackOrigin.LOCAL
            )
        )
    }

    /** Folded cloth against wood for explicit rejected actions / validation failure. */
    fun playInvalidAction(actionId: String = nextLocalId()) {
        dispatch(
            FeedbackEvent(
                id = "invalid_$actionId",
                kind = FeedbackEventKind.UI_VALIDATION_FAIL,
                origin = FeedbackOrigin.LOCAL
            )
        )
    }

    fun playTurnAlert(turnId: String = nextLocalId()) {
        dispatch(
            FeedbackEvent(
                id = "turn_$turnId",
                kind = FeedbackEventKind.GAME_TURN_LOCAL,
                origin = FeedbackOrigin.LOCAL
            )
        )
    }

    fun playUiTap(haptic: Boolean = true, actionId: String = nextLocalId()) {
        if (haptic) {
            dispatchUi(FeedbackEventKind.UI_CONTACT, id = "tap_$actionId")
        } else {
            // Audio-only contact when haptic is owned or suppressed by caller
            val acceptedAtNanos = SystemClock.elapsedRealtimeNanos()
            val env = currentEnvironment()
            val caps = currentCapabilities().copy(hasVibrator = false)
            val event = FeedbackEvent(id = "tap_audio_$actionId", kind = FeedbackEventKind.UI_CONTACT)
            val decision = synchronized(policyLock) {
                policyEngine.resolve(event, _preferencesState.value, env, caps, acceptedAtNanos / 1_000_000L)
            }
            if (decision.audioAllowed && decision.soundEffect != null) {
                val pool = soundPool
                val sampleId = soundIds[Sfx.UI_TAP]
                if (pool != null && sampleId != null && loadedIds[sampleId] == true) {
                    if (claimLogicalSlot(false, decision.soundEffect.totalMs.toLong(), acceptedAtNanos / 1_000_000L)) {
                        runCatching {
                            pool.play(sampleId, decision.gain, decision.gain, 1, 0, 1.0f)
                        }
                    }
                } else {
                    ensureSoundPoolLoadedAsync()
                }
            }
        }
    }

    fun playUiHapticOnly(kind: HapticKind = HapticKind.H1, actionId: String = nextLocalId()) {
        val acceptedAtNanos = SystemClock.elapsedRealtimeNanos()
        val env = currentEnvironment()
        val caps = currentCapabilities()
        val eventKind = when (kind) {
            HapticKind.H2 -> FeedbackEventKind.UI_LONG_PRESS
            HapticKind.H3 -> FeedbackEventKind.UI_DESTRUCTIVE_CONFIRM
            HapticKind.H4 -> FeedbackEventKind.UI_VALIDATION_FAIL
            HapticKind.H5 -> FeedbackEventKind.GAME_MATCH_WIN
            else -> FeedbackEventKind.UI_CONTACT
        }
        val event = FeedbackEvent(id = "haptic_$actionId", kind = eventKind)
        val decision = synchronized(policyLock) {
            policyEngine.resolve(
                event = event,
                prefs = _preferencesState.value.copy(soundEnabled = false),
                env = env,
                caps = caps,
                nowMs = acceptedAtNanos / 1_000_000L
            )
        }
        var hapticRequestedAtNanos = 0L
        if (decision.haptic.allow) {
            hapticRequestedAtNanos = SystemClock.elapsedRealtimeNanos()
            performHapticDecision(decision.haptic)
        }
        diagnostics.record(
            FeedbackEventRecord(
                eventIdHash = event.id.hashCode(),
                sourceKind = event.kind.sourceKind,
                eventKind = eventKind,
                acceptedAtNanos = acceptedAtNanos,
                visualChangedAtNanos = acceptedAtNanos,
                audioRequestedAtNanos = 0L,
                hapticRequestedAtNanos = hapticRequestedAtNanos,
                firstObservedFrameNanos = acceptedAtNanos,
                sampleReady = false,
                playbackFailed = false,
                suppressionReason = decision.haptic.suppressionReason
            )
        )
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun performPrimitiveForDecisionApi30(vib: Vibrator, decision: HapticDecision): Boolean {
        val primitiveId = when (decision.kind) {
            HapticKind.H1, HapticKind.H2 -> VibrationEffect.Composition.PRIMITIVE_TICK
            HapticKind.H3, HapticKind.H4, HapticKind.H5 -> VibrationEffect.Composition.PRIMITIVE_CLICK
            HapticKind.H0 -> return false
        }
        if (primitiveId !in supportedPrimitives) return false
        return runCatching {
            val comp = VibrationEffect.startComposition()
            comp.addPrimitive(primitiveId, decision.primitiveScale.coerceIn(0.01f, 0.50f), 0)
            vib.vibrate(comp.compose())
            true
        }.getOrDefault(false)
    }

    fun playUiSelect(actionId: String = nextLocalId()) {
        dispatchUi(FeedbackEventKind.UI_SELECT, id = "select_$actionId")
    }

    fun playUiClose(actionId: String = nextLocalId()) {
        dispatchUi(FeedbackEventKind.UI_BACK_CLOSE, id = "close_$actionId")
    }

    fun playUiGrip(actionId: String = nextLocalId()) {
        dispatchUi(FeedbackEventKind.UI_LONG_PRESS, id = "grip_$actionId")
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
        val id = soundIds[Sfx.SILENT_WARMUP] ?: return
        if (loadedIds[id] != true) return
        lastAudioWarmUpAtMs = now
        runCatching { pool.play(id, 0.001f, 0.001f, 0, 0, 1.0f) }
    }

    /**
     * Backward-compatible alias delegating to [warmUpAudioMixer].
     */
    fun warmUpChatAudio() = warmUpAudioMixer()

    fun playMessageSent(clientMessageId: String = nextLocalId(), conversationId: String? = null) {
        dispatch(
            FeedbackEvent(
                id = "send_$clientMessageId",
                kind = FeedbackEventKind.MSG_LOCAL_SEND,
                origin = FeedbackOrigin.LOCAL,
                conversationId = conversationId
            )
        )
    }

    fun playMessageReceived(serverMessageId: String = nextLocalId(), conversationId: String? = null) {
        dispatch(
            FeedbackEvent(
                id = "recv_$serverMessageId",
                kind = FeedbackEventKind.MSG_INCOMING,
                origin = FeedbackOrigin.REMOTE,
                conversationId = conversationId
            )
        )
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
        runCatching { pool.play(id, effectiveVolume, effectiveVolume, priority, 0, rate) }
    }

    private fun vibratePrimitiveOrOneShot(
        primitiveId: Int,
        primitiveScale: Float,
        fallbackDurationMs: Long,
        fallbackAmplitude: Int
    ) {
        val played = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            vibrateCompositionApi30(
                requiredPrimitives = intArrayOf(primitiveId),
                build = { comp -> addPrimitiveCompat(comp, primitiveId, primitiveScale) }
            )
        } else {
            false
        }
        if (!played) {
            vibrateOneShot(fallbackDurationMs, fallbackAmplitude)
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun addPrimitiveCompat(
        comp: VibrationEffect.Composition,
        primitiveId: Int,
        primitiveScale: Float
    ) {
        comp.addPrimitive(primitiveId, primitiveScale.coerceIn(0.1f, 1f), 0)
    }

    private fun vibrateCompositionIfSupported(
        requiredPrimitives: IntArray,
        build: (VibrationEffect.Composition) -> Unit
    ): Boolean {
        if (!_hapticsEnabled.value) return true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        return vibrateCompositionApi30(requiredPrimitives, build)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun vibrateCompositionApi30(
        requiredPrimitives: IntArray,
        build: (VibrationEffect.Composition) -> Unit
    ): Boolean {
        if (!_hapticsEnabled.value) return true
        val vib = vibrator ?: return false
        return runCatching {
            if (!deviceHasVibrator) return@runCatching true
            // PRIMITIVE_THUD and PRIMITIVE_LOW_TICK require API 31+
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && hasApi31Primitives(requiredPrimitives)) {
                return@runCatching false
            }
            if (requiredPrimitives.any { it !in supportedPrimitives }) {
                return@runCatching false
            }
            val comp = VibrationEffect.startComposition()
            build(comp)
            vib.vibrate(comp.compose())
            true
        }.getOrDefault(false)
    }

    @SuppressLint("InlinedApi")
    private fun hasApi31Primitives(requiredPrimitives: IntArray): Boolean = requiredPrimitives.any { p ->
        p == VibrationEffect.Composition.PRIMITIVE_THUD ||
            p == VibrationEffect.Composition.PRIMITIVE_LOW_TICK
    }

    private fun vibrateOneShot(durationMs: Long, amplitude: Int) {
        if (!_hapticsEnabled.value) return
        val vib = vibrator ?: return
        runCatching {
            if (!deviceHasVibrator) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amp = if (deviceHasAmplitudeControl) {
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
            if (!deviceHasVibrator) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = if (deviceHasAmplitudeControl) {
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

    private fun prepareAndLoadAllSounds(context: Context, pool: SoundPool, gen: Int) {
        val dir = sfxVaultDir(context)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        // Preload FELT, LATCH, CLOSE, PAPER, BRUSH (plus silent warmup) FIRST before dice, soundboard or game effects.
        val instantPriority = listOf(
            Sfx.SILENT_WARMUP,
            Sfx.UI_TAP,
            Sfx.UI_LATCH,
            Sfx.UI_CLOSE,
            Sfx.MSG_SENT,
            Sfx.MSG_RECEIVED,
            Sfx.EMOJI_POP,
            Sfx.UI_GRIP,
            Sfx.BOARD_WOOD,
            Sfx.BOARD_HEAVY,
            Sfx.BOARD_GRAIN,
            Sfx.ACTION_STOP,
            Sfx.EVENT_PUFF
        )
        val prioritizedSfx = instantPriority + Sfx.entries.filterNot { it in instantPriority }
        var allPrepared = true
        prioritizedSfx.forEach { sfx ->
            if (poolGeneration.get() != gen) return
            runCatching {
                val rawResId = if (sfx.preferProcedural) {
                    0
                } else {
                    context.resources.getIdentifier(sfx.rawResName, "raw", context.packageName)
                }
                val loadedId = if (rawResId != 0) {
                    pool.load(context, rawResId, 1)
                } else {
                    val file = File(dir, sfx.fileName)
                    val soft = sfx.softEffect
                    val validExisting = if (soft != null) {
                        SoftEffects.isValidWavFile(file, soft.sampleCount)
                    } else {
                        file.exists() && file.length() >= 64L
                    }
                    if (!validExisting) {
                        val samples = synthesize(sfx)
                        SoftEffects.writeWavAtomic(file, samples)
                    }
                    pool.load(file.absolutePath, 1)
                }
                if (loadedId > 0) {
                    soundIds[sfx] = loadedId
                }
            }.onFailure { err ->
                allPrepared = false
                Log.w(TAG, "Failed preparing SFX ${sfx.fileName}", err)
            }
        }
        if (allPrepared && poolGeneration.get() == gen) {
            cleanupObsoleteGeneratedSfxDirs(context)
        }
    }

    internal fun cleanupObsoleteGeneratedSfxDirs(context: Context) {
        val legacyNames = listOf("sfx", "sfx_v2", "sfx_v3", "sfx_v4", "sfx_v5", "sfx_v6", "sfx_v7", "sfx_v8", "sfx_v9")
        legacyNames.forEach { legacyDirName ->
            runCatching {
                val cacheLegacy = File(context.cacheDir, legacyDirName)
                if (cacheLegacy.exists()) cacheLegacy.deleteRecursively()
                val vaultLegacy = File(File(context.applicationContext.filesDir, "sfx_vault"), legacyDirName)
                if (vaultLegacy.exists()) vaultLegacy.deleteRecursively()
            }
        }
        // Also clean any stray legacy cache dir matching current name in cacheDir (since vault lives in filesDir)
        runCatching {
            val cacheCurrent = File(context.cacheDir, CACHE_DIR_NAME)
            if (cacheCurrent.exists()) cacheCurrent.deleteRecursively()
        }
    }

    private fun synthesize(sfx: Sfx): FloatArray {
        sfx.softEffect?.let { return SoftEffects.generate(it) }
        return when (sfx) {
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
            Sfx.TURN_ALERT -> synthTurnAlert()
            Sfx.LADDER_CLIMB -> synthLadderClimb()
            Sfx.SNAKE_SLIDE -> synthSnakeSlide()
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
            Sfx.STING_POP -> SoftEffects.generate(SoftEffectId.BUBBLE)
            else -> SoftEffects.generate(SoftEffectId.FELT)
        }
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
