package com.example.data.feedback

enum class FeedbackCategory {
    UI_TAP,
    MESSAGE,
    GAME,
    SOUNDBOARD
}

enum class FeedbackLevel(
    val label: String,
    val uiMultiplier: Float,
    val mediaMultiplier: Float
) {
    OFF("Off", 0f, 0f),
    WHISPER("Whisper", 0.55f, 0.55f),
    SOFT("Soft", 1.0f, 1.0f),
    CLEAR("Clear", 1.25f, 1.15f);

    fun multiplierFor(category: FeedbackCategory): Float = when (category) {
        FeedbackCategory.UI_TAP -> uiMultiplier
        FeedbackCategory.MESSAGE, FeedbackCategory.GAME -> mediaMultiplier
        FeedbackCategory.SOUNDBOARD -> 1.0f
    }

    companion object {
        fun fromStored(raw: String?, default: FeedbackLevel = SOFT): FeedbackLevel =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: default
    }
}

enum class HapticStrength(
    val label: String,
    val multiplier: Float
) {
    LIGHT("Light", 0.65f),
    GENTLE("Gentle", 1.0f),
    FIRM("Firm", 1.25f);

    companion object {
        fun fromStored(raw: String?, default: HapticStrength = GENTLE): HapticStrength =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: default
    }
}

enum class HapticKind(
    val primitiveScaleAtGentle: Float,
    val fallbackDurationMs: Long,
    val fallbackAmplitudeAtGentle: Int,
    val isRoutine: Boolean
) {
    H0(0f, 0L, 0, isRoutine = true),
    H1(0.14f, 6L, 25, isRoutine = true),
    H2(0.24f, 8L, 40, isRoutine = true),
    H3(0.30f, 10L, 56, isRoutine = false),
    H4(0.32f, 12L, 62, isRoutine = false),
    H5(0.40f, 14L, 72, isRoutine = false)
}

enum class CooldownGroup(
    val priority: Int,
    val minIntervalMs: Long
) {
    UI_CONTACT(priority = 1, minIntervalMs = 75L),
    WHEEL_GRAIN(priority = 1, minIntervalMs = 85L),
    SELECTION_REACTION(priority = 2, minIntervalMs = 85L),
    INCOMING(priority = 2, minIntervalMs = 450L),
    LOCAL_SEND(priority = 3, minIntervalMs = 100L),
    BOARD_LANDING(priority = 3, minIntervalMs = 110L),
    INVALID_OR_RESULT(priority = 4, minIntervalMs = 400L)
}

enum class FeedbackOrigin {
    LOCAL,
    REMOTE
}

enum class MotionToken {
    P,
    R,
    T,
    N,
    S,
    B,
    E,
    V,
    G,
    Q,
    F
}

enum class FeedbackSourceKind {
    UI,
    CHAT,
    GAME,
    WHEEL,
    VOICE,
    PREVIEW
}

enum class FeedbackEventKind(
    val sound: SoftEffectId?,
    val haptic: HapticKind,
    val category: FeedbackCategory,
    val cooldownGroup: CooldownGroup,
    val motion: MotionToken,
    val sourceKind: FeedbackSourceKind,
    val boardSlot: Boolean = false
) {
    UI_CONTACT(SoftEffectId.FELT, HapticKind.H1, FeedbackCategory.UI_TAP, CooldownGroup.UI_CONTACT, MotionToken.P, FeedbackSourceKind.UI),
    UI_ROW_OPEN(SoftEffectId.FELT, HapticKind.H1, FeedbackCategory.UI_TAP, CooldownGroup.UI_CONTACT, MotionToken.R, FeedbackSourceKind.UI),
    UI_SELECT(SoftEffectId.LATCH, HapticKind.H2, FeedbackCategory.UI_TAP, CooldownGroup.SELECTION_REACTION, MotionToken.T, FeedbackSourceKind.UI),
    UI_FILTER_SELECT(SoftEffectId.LATCH, HapticKind.H1, FeedbackCategory.UI_TAP, CooldownGroup.SELECTION_REACTION, MotionToken.T, FeedbackSourceKind.UI),
    UI_TOGGLE_OFF(SoftEffectId.CLOSE, HapticKind.H1, FeedbackCategory.UI_TAP, CooldownGroup.UI_CONTACT, MotionToken.T, FeedbackSourceKind.UI),
    UI_BACK_CLOSE(SoftEffectId.CLOSE, HapticKind.H1, FeedbackCategory.UI_TAP, CooldownGroup.UI_CONTACT, MotionToken.N, FeedbackSourceKind.UI),
    UI_PRIMARY_CTA(SoftEffectId.FELT, HapticKind.H2, FeedbackCategory.UI_TAP, CooldownGroup.UI_CONTACT, MotionToken.P, FeedbackSourceKind.UI),
    UI_LONG_PRESS(SoftEffectId.GRIP, HapticKind.H2, FeedbackCategory.UI_TAP, CooldownGroup.SELECTION_REACTION, MotionToken.S, FeedbackSourceKind.UI),
    UI_DESTRUCTIVE_CONFIRM(SoftEffectId.CLOSE, HapticKind.H3, FeedbackCategory.UI_TAP, CooldownGroup.INVALID_OR_RESULT, MotionToken.P, FeedbackSourceKind.UI),
    UI_SWIPE_THRESHOLD(null, HapticKind.H2, FeedbackCategory.UI_TAP, CooldownGroup.SELECTION_REACTION, MotionToken.Q, FeedbackSourceKind.UI),
    UI_REFRESH_ARM(null, HapticKind.H1, FeedbackCategory.UI_TAP, CooldownGroup.UI_CONTACT, MotionToken.Q, FeedbackSourceKind.UI),
    UI_SLIDER_DETENT(null, HapticKind.H1, FeedbackCategory.UI_TAP, CooldownGroup.UI_CONTACT, MotionToken.Q, FeedbackSourceKind.UI),
    UI_VALIDATION_FAIL(SoftEffectId.STOP, HapticKind.H4, FeedbackCategory.UI_TAP, CooldownGroup.INVALID_OR_RESULT, MotionToken.V, FeedbackSourceKind.UI),

    MSG_LOCAL_SEND(SoftEffectId.PAPER, HapticKind.H2, FeedbackCategory.MESSAGE, CooldownGroup.LOCAL_SEND, MotionToken.B, FeedbackSourceKind.CHAT),
    MSG_EDIT_COMMIT(SoftEffectId.LATCH, HapticKind.H1, FeedbackCategory.MESSAGE, CooldownGroup.SELECTION_REACTION, MotionToken.Q, FeedbackSourceKind.CHAT),
    MSG_INCOMING(SoftEffectId.BRUSH, HapticKind.H0, FeedbackCategory.MESSAGE, CooldownGroup.INCOMING, MotionToken.B, FeedbackSourceKind.CHAT),
    MSG_REACTION_ADD(SoftEffectId.BUBBLE, HapticKind.H2, FeedbackCategory.MESSAGE, CooldownGroup.SELECTION_REACTION, MotionToken.E, FeedbackSourceKind.CHAT),
    MSG_REACTION_REMOVE(SoftEffectId.CLOSE, HapticKind.H1, FeedbackCategory.MESSAGE, CooldownGroup.SELECTION_REACTION, MotionToken.E, FeedbackSourceKind.CHAT),
    VOICE_RECORD_START(null, HapticKind.H2, FeedbackCategory.MESSAGE, CooldownGroup.SELECTION_REACTION, MotionToken.Q, FeedbackSourceKind.VOICE),
    VOICE_RECORD_STOP(null, HapticKind.H2, FeedbackCategory.MESSAGE, CooldownGroup.SELECTION_REACTION, MotionToken.Q, FeedbackSourceKind.VOICE),
    VOICE_NOTE_TOGGLE(null, HapticKind.H1, FeedbackCategory.MESSAGE, CooldownGroup.UI_CONTACT, MotionToken.Q, FeedbackSourceKind.VOICE),
    VOICE_CALL_STATE(null, HapticKind.H2, FeedbackCategory.MESSAGE, CooldownGroup.SELECTION_REACTION, MotionToken.Q, FeedbackSourceKind.VOICE),
    VOICE_MUTE_TOGGLE(null, HapticKind.H1, FeedbackCategory.MESSAGE, CooldownGroup.UI_CONTACT, MotionToken.Q, FeedbackSourceKind.VOICE),

    TD_TRUTH_CHOOSE(SoftEffectId.BUBBLE, HapticKind.H2, FeedbackCategory.GAME, CooldownGroup.SELECTION_REACTION, MotionToken.P, FeedbackSourceKind.WHEEL),
    TD_DARE_CHOOSE(SoftEffectId.LATCH, HapticKind.H2, FeedbackCategory.GAME, CooldownGroup.SELECTION_REACTION, MotionToken.P, FeedbackSourceKind.WHEEL),
    TD_SPIN_START(SoftEffectId.GRIP, HapticKind.H2, FeedbackCategory.GAME, CooldownGroup.SELECTION_REACTION, MotionToken.P, FeedbackSourceKind.WHEEL),
    TD_WHEEL_PEG(SoftEffectId.GRAIN, HapticKind.H0, FeedbackCategory.GAME, CooldownGroup.WHEEL_GRAIN, MotionToken.G, FeedbackSourceKind.WHEEL, boardSlot = true),
    TD_WHEEL_LAND(SoftEffectId.PUFF, HapticKind.H3, FeedbackCategory.GAME, CooldownGroup.INVALID_OR_RESULT, MotionToken.F, FeedbackSourceKind.WHEEL, boardSlot = true),

    GAME_TURN_LOCAL(SoftEffectId.GRIP, HapticKind.H2, FeedbackCategory.GAME, CooldownGroup.BOARD_LANDING, MotionToken.P, FeedbackSourceKind.GAME, boardSlot = true),
    GAME_DICE_ROLL_REQUEST(null, HapticKind.H1, FeedbackCategory.GAME, CooldownGroup.UI_CONTACT, MotionToken.P, FeedbackSourceKind.GAME),
    GAME_DICE_SETTLE(SoftEffectId.WOOD, HapticKind.H3, FeedbackCategory.GAME, CooldownGroup.BOARD_LANDING, MotionToken.G, FeedbackSourceKind.GAME, boardSlot = true),
    GAME_DICE_SETTLE_SIX(SoftEffectId.HEAVY, HapticKind.H3, FeedbackCategory.GAME, CooldownGroup.BOARD_LANDING, MotionToken.G, FeedbackSourceKind.GAME, boardSlot = true),
    GAME_TOKEN_SELECT(SoftEffectId.LATCH, HapticKind.H1, FeedbackCategory.GAME, CooldownGroup.SELECTION_REACTION, MotionToken.T, FeedbackSourceKind.GAME),
    GAME_HOP_GRAIN(SoftEffectId.GRAIN, HapticKind.H0, FeedbackCategory.GAME, CooldownGroup.WHEEL_GRAIN, MotionToken.G, FeedbackSourceKind.GAME, boardSlot = true),
    GAME_BOARD_LAND(SoftEffectId.WOOD, HapticKind.H2, FeedbackCategory.GAME, CooldownGroup.BOARD_LANDING, MotionToken.G, FeedbackSourceKind.GAME, boardSlot = true),
    GAME_SPECIAL_LAND(SoftEffectId.PUFF, HapticKind.H3, FeedbackCategory.GAME, CooldownGroup.BOARD_LANDING, MotionToken.G, FeedbackSourceKind.GAME, boardSlot = true),
    GAME_CAPTURE(SoftEffectId.HEAVY, HapticKind.H3, FeedbackCategory.GAME, CooldownGroup.BOARD_LANDING, MotionToken.G, FeedbackSourceKind.GAME, boardSlot = true),
    GAME_SNAKE_OR_LADDER(SoftEffectId.WOOD, HapticKind.H2, FeedbackCategory.GAME, CooldownGroup.BOARD_LANDING, MotionToken.G, FeedbackSourceKind.GAME, boardSlot = true),
    GAME_PIECE_PICKUP(null, HapticKind.H1, FeedbackCategory.GAME, CooldownGroup.UI_CONTACT, MotionToken.P, FeedbackSourceKind.GAME),
    GAME_CHESS_CHECK_LOCAL(SoftEffectId.STOP, HapticKind.H3, FeedbackCategory.GAME, CooldownGroup.BOARD_LANDING, MotionToken.V, FeedbackSourceKind.GAME, boardSlot = true),
    GAME_DOTS_LINE(SoftEffectId.GRAIN, HapticKind.H1, FeedbackCategory.GAME, CooldownGroup.BOARD_LANDING, MotionToken.G, FeedbackSourceKind.GAME, boardSlot = true),
    GAME_MATCH_WIN(SoftEffectId.PUFF, HapticKind.H5, FeedbackCategory.GAME, CooldownGroup.INVALID_OR_RESULT, MotionToken.F, FeedbackSourceKind.GAME, boardSlot = true),
    GAME_INVALID(SoftEffectId.STOP, HapticKind.H4, FeedbackCategory.GAME, CooldownGroup.INVALID_OR_RESULT, MotionToken.V, FeedbackSourceKind.GAME)
}

data class FeedbackEvent(
    val id: String,
    val kind: FeedbackEventKind,
    val origin: FeedbackOrigin = FeedbackOrigin.LOCAL,
    val conversationId: String? = null,
    val roomId: String? = null,
    val revision: Long? = null,
    val isPreview: Boolean = false
)

enum class SuppressionReason {
    NONE,
    DUPLICATE_EVENT,
    STALE_ROOM_REVISION,
    SOUND_DISABLED,
    HAPTICS_DISABLED,
    CATEGORY_OFF,
    COOLDOWN_GROUP,
    ROUTINE_HAPTIC_GATE,
    QUIET_WHILE_TYPING,
    MIC_RECORDING_ACTIVE,
    LIVE_VOICE_DUCKED_TO_ZERO,
    SAMPLE_NOT_READY,
    ZERO_STREAM_ID,
    NO_VIBRATOR,
    NO_AMPLITUDE_CONTROL,
    POOL_SLOT_SATURATED
}

data class FeedbackEventRecord(
    val eventIdHash: Int,
    val sourceKind: FeedbackSourceKind,
    val eventKind: FeedbackEventKind,
    val acceptedAtNanos: Long,
    val visualChangedAtNanos: Long,
    val audioRequestedAtNanos: Long,
    val hapticRequestedAtNanos: Long,
    val firstObservedFrameNanos: Long,
    val sampleReady: Boolean,
    val playbackFailed: Boolean,
    val suppressionReason: SuppressionReason
)

class FeedbackDiagnosticsRingBuffer(private val capacity: Int = 256) {
    private val lock = Any()
    private val records = ArrayDeque<FeedbackEventRecord>(capacity)

    fun record(entry: FeedbackEventRecord) {
        synchronized(lock) {
            if (records.size >= capacity) {
                records.removeFirst()
            }
            records.addLast(entry)
        }
    }

    fun snapshot(): List<FeedbackEventRecord> = synchronized(lock) { records.toList() }

    fun clear() = synchronized(lock) { records.clear() }
}
