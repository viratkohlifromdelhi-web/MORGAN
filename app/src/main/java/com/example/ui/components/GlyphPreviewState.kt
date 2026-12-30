package com.example.ui.components

import androidx.compose.runtime.Immutable
import com.example.data.ChatRoom
import com.example.data.ChatSchemaConstants
import com.example.data.InAppBannerKind
import com.example.data.InAppNotificationBanner
import com.example.data.SoloPlaybackState
import com.example.data.TypingMemberInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Duration of the personalized app-open greeting sequence on the fixed 58.dp Glyph strip. */
const val GLYPH_GREETING_DURATION_MS = 3_800L

/** Background pause threshold before replaying the greeting when returning to the app. */
const val GLYPH_GREETING_RETURN_THRESHOLD_MS = 30_000L

/** How long a manual horizontal swipe keeps the chosen mode pinned before auto-switch resumes. */
const val GLYPH_MANUAL_MODE_PIN_MS = 20_000L

/** Resting height of the Home Glyph Matrix strip in dp (strictly fixed to prevent jitter). */
const val GLYPH_STRIP_HEIGHT_DP = 58

private const val GREETING_NAME_MAX_LEN = 14

/**
 * Distinct 7×7 LED dot-matrix glyph patterns rendered on the Home Glyph Matrix strip.
 * Strictly notification/activity driven — zero clock, time, or date display.
 */
enum class GlyphPattern(val chipLabel: String) {
    MESSAGE("MSG"),
    LOCKED_MESSAGE("LOCK"),
    LOCKED_CALL("CALL LOCK"),
    TYPING("TYPING"),
    GAME_INVITE("INVITE"),
    CALL_EVENT("CALL"),
    AUDIO_PLAYING("AUDIO"),
    APP_UPDATE("UPDATE"),
    IDLE("IDLE"),
    GREETING("GREET"),
    MEDIA("MEDIA"),
    UPLOAD("UPLOAD"),
    QUICK_ACTIONS("QUICK"),
    TICTACTOE("TIC-TAC-TOE")
}

/**
 * Specific board-game motif rendered inside the 7×7 matrix when [GlyphPattern.GAME_INVITE]
 * or [GlyphPattern.TICTACTOE] is active.
 */
enum class GlyphGameKind(val label: String) {
    LUDO("LUDO"),
    SNAKES("SNAKES"),
    CHESS("CHESS"),
    DOTS("DOTS"),
    STRIKE("STRIKE"),
    GENERIC("GAME"),
    TICTACTOE("TTT")
}

/**
 * Six switchable utility modes inside the single fixed 58.dp Glyph Matrix strip.
 */
enum class GlyphMode(val badge: String) {
    ALERTS("ALERTS"),
    MEDIA("MEDIA"),
    GAMES("GAMES"),
    VOICE_REC("VOICE"),
    UPLOADS("SYNC"),
    QUICK_ACTIONS("QUICK")
}

enum class GlyphActionTarget {
    OPEN_CHAT,
    JOIN_ROOM,
    OPEN_UPDATE,
    OPEN_VAULT,
    NONE
}

/**
 * Pure snapshot of active media playback for the `MEDIA` Glyph mode.
 */
@Immutable
data class GlyphMediaSnapshot(
    val isActive: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val title: String = "",
    val subtitle: String = "",
    val source: String = "SOLO",
    val canSkip: Boolean = true
)

/**
 * Pure snapshot of live match / quick-launch state for the `GAMES` Glyph mode.
 */
@Immutable
data class GlyphGameSnapshot(
    val hasOngoingMatch: Boolean = false,
    val isMyTurn: Boolean = false,
    val gameKind: GlyphGameKind = GlyphGameKind.GENERIC,
    val roomCode: String = "",
    val label: String = "",
    val roundBadge: String = "",
    val lastPlayedKind: GlyphGameKind = GlyphGameKind.TICTACTOE
)

/**
 * Pure snapshot of Agora voice or match audio recording state for the `VOICE_REC` Glyph mode.
 */
@Immutable
data class GlyphVoiceRecSnapshot(
    val isInVoice: Boolean = false,
    val isMuted: Boolean = false,
    val participantCount: Int = 0,
    val isRecording: Boolean = false,
    val isRecordingPaused: Boolean = false,
    val statusLabel: String = ""
)

/**
 * Pure snapshot of media upload / app update sync status for the `UPLOADS` Glyph mode.
 */
@Immutable
data class GlyphUploadSnapshot(
    val isUploading: Boolean = false,
    val progress: Float = 0f,
    val statusLabel: String = "",
    val failedError: String? = null,
    val updateAvailable: Boolean = false,
    val updateLabel: String = ""
)

/**
 * Dot-matrix emblem presets mirrored from non-locked smart notifications.
 * Strictly visual — zero clock, time, or date display.
 */
enum class GlyphHighlightEmblem(val wire: String) {
    SUN("SUN"),
    JOKE("JOKE"),
    PARTY("PARTY"),
    FIREWORK("FIREWORK"),
    TROPHY("TROPHY"),
    DICE("DICE"),
    CHAT("CHAT"),
    SNOW("SNOW"),
    ICE_CREAM("ICE_CREAM");

    companion object {
        fun fromWire(raw: String?): GlyphHighlightEmblem? {
            val normalized = raw?.trim()?.uppercase()?.replace('-', '_').orEmpty()
            if (normalized.isEmpty()) return null
            return entries.firstOrNull { it.wire == normalized || it.name == normalized }
        }
    }
}

/**
 * Immutable smart-notification echo displayed inside the fixed 58.dp greeting slot.
 * Strictly free of clock, time, or date fields.
 */
@Immutable
data class GlyphSmartHighlight(
    val title: String,
    val body: String = "",
    val subtext: String = "",
    val emblem: GlyphHighlightEmblem = GlyphHighlightEmblem.SUN,
    val deepLink: String = "open_app"
)

/**
 * In-memory reactive bridge carrying the latest non-locked smart notification highlight
 * from [com.example.notifications.SmartHighlightStore] to the Home Glyph Matrix strip.
 */
object GlyphSmartHighlightBridge {
    private val _latestHighlight = MutableStateFlow<GlyphSmartHighlight?>(null)
    val latestHighlight: StateFlow<GlyphSmartHighlight?> = _latestHighlight.asStateFlow()

    fun update(highlight: GlyphSmartHighlight?) {
        val cleaned = highlight?.takeIf { it.title.isNotBlank() || it.subtext.isNotBlank() }
        _latestHighlight.value = cleaned
    }

    fun clear() {
        _latestHighlight.value = null
    }
}

/**
 * Immutable display item for a single slide in the 58.dp Nothing OS Glyph Matrix Strip.
 */
@Immutable
data class GlyphNotificationItem(
    val key: String,
    val pattern: GlyphPattern,
    val eyebrow: String,
    val headline: String,
    val fullBody: String = headline,
    val isLiveRed: Boolean = false,
    val isLocked: Boolean = false,
    val isMuted: Boolean = false,
    val canMarkRead: Boolean = false,
    val priorityRank: Int = 99,
    val timestampMs: Long = 0L,
    val chatId: String? = null,
    val roomCode: String? = null,
    val gameKind: GlyphGameKind? = null,
    val actionTarget: GlyphActionTarget = GlyphActionTarget.NONE,
    val highlightEmblem: GlyphHighlightEmblem? = null
)

/**
 * Lightweight call alert input for the Glyph feed.
 */
@Immutable
data class GlyphCallAlert(
    val id: String,
    val chatId: String? = null,
    val callerName: String,
    val isVideo: Boolean = false,
    val isMissed: Boolean = true,
    val timestampMs: Long = 0L
)

/**
 * Lightweight app update input for the Glyph feed.
 */
@Immutable
data class GlyphUpdateAlert(
    val versionCode: Int,
    val versionName: String,
    val notes: String = ""
)

/**
 * Extracts a safe uppercase first-name token for the personalized greeting (fallback `"PLAYER"`).
 */
fun extractGreetingFirstName(rawName: String?): String {
    val firstToken = rawName
        ?.trim()
        ?.substringBefore(' ')
        ?.removePrefix("@")
        ?.filter { it.isLetterOrDigit() || it == '_' || it == '-' }
        ?.uppercase()
        ?.take(GREETING_NAME_MAX_LEN)
        .orEmpty()
    return firstToken.ifBlank { "PLAYER" }
}

/**
 * Returns crisp timeless greeting one-liners — strictly free of clock, time, or date references.
 */
fun greetingPhrasesFor(firstName: String): List<String> {
    val safeName = extractGreetingFirstName(firstName)
    return listOf(
        "HEY @$safeName • READY TO PLAY?",
        "WELCOME BACK",
        "ALL SYSTEMS SHARP",
        "CHALLENGE A FRIEND"
    )
}

/**
 * Builds the transient greeting item displayed on cold launch / return after 30s away.
 * When [latestHighlight] is supplied from a non-locked smart push, the strip echoes its
 * matching dot-matrix emblem and headline while preserving existing fallback phrases.
 */
fun buildGreetingGlyphItem(
    rawName: String?,
    phraseIndex: Int = 0,
    latestHighlight: GlyphSmartHighlight? = null
): GlyphNotificationItem {
    val firstName = extractGreetingFirstName(rawName)
    val phrases = greetingPhrasesFor(firstName)
    val safeIdx = phraseIndex.mod(phrases.size)
    val cleanHighlight = latestHighlight?.takeIf {
        it.title.isNotBlank() || it.subtext.isNotBlank()
    }
    if (cleanHighlight != null) {
        val eyebrow = cleanHighlight.subtext.trim().uppercase().ifBlank { "MORGAN • ONLINE" }
        val primaryLine = cleanHighlight.title.trim().replace('\n', ' ').ifBlank { phrases[safeIdx] }
        val headline = if (safeIdx % 2 == 0) primaryLine else phrases[0]
        val fullBody = cleanHighlight.body.trim().ifBlank { primaryLine }
        return GlyphNotificationItem(
            key = "greeting:$firstName",
            pattern = GlyphPattern.GREETING,
            eyebrow = eyebrow,
            headline = headline,
            fullBody = fullBody,
            isLiveRed = true,
            isLocked = false,
            canMarkRead = false,
            priorityRank = 0,
            actionTarget = GlyphActionTarget.NONE,
            highlightEmblem = cleanHighlight.emblem
        )
    }
    return GlyphNotificationItem(
        key = "greeting:$firstName",
        pattern = GlyphPattern.GREETING,
        eyebrow = "MORGAN • ONLINE",
        headline = phrases[safeIdx],
        fullBody = "HEY @$firstName — Morgan is online and ready to chat or jump into a match.",
        isLiveRed = true,
        isLocked = false,
        canMarkRead = false,
        priorityRank = 0,
        actionTarget = GlyphActionTarget.NONE
    )
}

/**
 * Returns true if an alert item should immediately interrupt the greeting sequence.
 */
fun isUrgentAlertItem(item: GlyphNotificationItem): Boolean =
    item.pattern == GlyphPattern.CALL_EVENT ||
        item.pattern == GlyphPattern.LOCKED_CALL ||
        item.pattern == GlyphPattern.GAME_INVITE

/**
 * Pure predicate deciding whether the transient app-open greeting should currently be visible.
 */
fun shouldShowGlyphGreeting(
    greetingEnabled: Boolean,
    greetingDismissed: Boolean,
    greetingStartedAtMs: Long,
    nowMs: Long,
    alertItems: List<GlyphNotificationItem> = emptyList(),
    durationMs: Long = GLYPH_GREETING_DURATION_MS
): Boolean {
    if (!greetingEnabled || greetingDismissed || greetingStartedAtMs <= 0L) return false
    if (alertItems.any(::isUrgentAlertItem)) return false
    val elapsed = nowMs - greetingStartedAtMs
    return elapsed in 0L until durationMs
}

/**
 * Returns true when the app has been paused long enough (>30s) to replay the greeting.
 */
fun shouldReplayGreetingOnResume(
    pausedAtMs: Long,
    resumedAtMs: Long,
    thresholdMs: Long = GLYPH_GREETING_RETURN_THRESHOLD_MS
): Boolean = pausedAtMs > 0L && (resumedAtMs - pausedAtMs) > thresholdMs

/**
 * Resolves an [InAppBannerKind] enum name to its matching [GlyphGameKind].
 * Name-based lookup safely supports `"TICTACTOE_INVITE"` both before and after enum wiring.
 */
fun resolveGlyphGameKindForBannerName(kindName: String): GlyphGameKind =
    when (kindName) {
        "LUDO_INVITE" -> GlyphGameKind.LUDO
        "SNAKES_INVITE" -> GlyphGameKind.SNAKES
        "CHESS_INVITE" -> GlyphGameKind.CHESS
        "DOTS_INVITE" -> GlyphGameKind.DOTS
        "STRIKE_INVITE" -> GlyphGameKind.STRIKE
        "TICTACTOE_INVITE" -> GlyphGameKind.TICTACTOE
        else -> GlyphGameKind.GENERIC
    }

/**
 * Human-readable short display name for game modes in the Glyph strip and hub sheet.
 */
fun glyphGameDisplayName(kind: GlyphGameKind): String =
    when (kind) {
        GlyphGameKind.TICTACTOE -> "TIC TAC TOE"
        GlyphGameKind.LUDO -> "LUDO"
        GlyphGameKind.SNAKES -> "SNAKES"
        GlyphGameKind.CHESS -> "CHESS"
        GlyphGameKind.DOTS -> "DOTS"
        GlyphGameKind.STRIKE -> "STRIKE PITCH"
        GlyphGameKind.GENERIC -> "GAMES"
    }

/**
 * Cycles forward through the 6 multi-purpose Glyph modes.
 */
fun nextGlyphMode(current: GlyphMode): GlyphMode {
    val entries = GlyphMode.entries
    return entries[(current.ordinal + 1).mod(entries.size)]
}

/**
 * Cycles backward through the 6 multi-purpose Glyph modes.
 */
fun prevGlyphMode(current: GlyphMode): GlyphMode {
    val entries = GlyphMode.entries
    return entries[(current.ordinal - 1).mod(entries.size)]
}

/**
 * Auto-Smart Priority selector for the 6-mode utility deck.
 *
 * Priority order (when [autoSwitchEnabled] is true and manual swipe pin has expired):
 * 1. Live upload / failed upload / active match recording (`UPLOADS` / `VOICE_REC`)
 * 2. Missed or live call (`ALERTS`) / ongoing match where it is my turn (`GAMES`) / game invite (`ALERTS`)
 * 3. Unread alert or live typing (`ALERTS`)
 * 4. Connected Agora voice (`VOICE_REC`)
 * 5. Active playing or buffering media (`MEDIA`)
 * 6. Pending app update (`UPLOADS`)
 * 7. Ongoing match waiting on opponent (`GAMES`)
 * 8. Calm default (`ALERTS`)
 */
fun resolveSmartGlyphMode(
    autoSwitchEnabled: Boolean,
    currentMode: GlyphMode,
    manualPinUntilMs: Long,
    nowMs: Long,
    alertItems: List<GlyphNotificationItem> = emptyList(),
    mediaSnapshot: GlyphMediaSnapshot = GlyphMediaSnapshot(),
    gameSnapshot: GlyphGameSnapshot = GlyphGameSnapshot(),
    voiceRecSnapshot: GlyphVoiceRecSnapshot = GlyphVoiceRecSnapshot(),
    uploadSnapshot: GlyphUploadSnapshot = GlyphUploadSnapshot()
): GlyphMode {
    if (!autoSwitchEnabled) return currentMode
    if (manualPinUntilMs > nowMs) return currentMode

    val hasUploadUrgent = uploadSnapshot.isUploading || !uploadSnapshot.failedError.isNullOrBlank()
    val hasActiveRecording = voiceRecSnapshot.isRecording
    val hasCallAlert = alertItems.any {
        it.pattern == GlyphPattern.CALL_EVENT || it.pattern == GlyphPattern.LOCKED_CALL
    }
    val hasGameInvite = alertItems.any { it.pattern == GlyphPattern.GAME_INVITE }
    val hasUnreadOrTyping = alertItems.any {
        it.pattern == GlyphPattern.MESSAGE ||
            it.pattern == GlyphPattern.LOCKED_MESSAGE ||
            it.pattern == GlyphPattern.TYPING
    }
    val hasUpdate = uploadSnapshot.updateAvailable ||
        alertItems.any { it.pattern == GlyphPattern.APP_UPDATE }

    return when {
        hasUploadUrgent -> GlyphMode.UPLOADS
        hasActiveRecording -> GlyphMode.VOICE_REC
        hasCallAlert -> GlyphMode.ALERTS
        gameSnapshot.hasOngoingMatch && gameSnapshot.isMyTurn -> GlyphMode.GAMES
        hasGameInvite -> GlyphMode.ALERTS
        hasUnreadOrTyping -> GlyphMode.ALERTS
        voiceRecSnapshot.isInVoice -> GlyphMode.VOICE_REC
        mediaSnapshot.isActive && (mediaSnapshot.isPlaying || mediaSnapshot.isBuffering) -> GlyphMode.MEDIA
        hasUpdate -> GlyphMode.UPLOADS
        gameSnapshot.hasOngoingMatch -> GlyphMode.GAMES
        else -> GlyphMode.ALERTS
    }
}

/**
 * Pure feed-builder prioritizing live alerts while strictly enforcing [ChatLockManager] masking
 * and session-only dismissals (never mutates Firestore unread counts or `SEEN` cursors).
 *
 * Priority Order:
 * 1. Missed / recent unhandled call event
 * 2. Live game invites / joinable active rooms
 * 3. Unread chats (`unreadCount > 0`, up to 8 newest, muted chats deprioritized)
 * 4. Live typing activity
 * 5. App update available
 * 6. Active local audio playback
 * 7. Fallback `IDLE` (`"ALL CLEAR • NO NEW ALERTS"`)
 */
fun buildGlyphFeed(
    currentUserId: String,
    chats: List<ChatRoom>,
    lockedChatIds: Set<String>,
    typingByChatId: Map<String, List<TypingMemberInfo>>,
    callAlerts: List<GlyphCallAlert> = emptyList(),
    gameInviteBanners: List<InAppNotificationBanner> = emptyList(),
    updateAlert: GlyphUpdateAlert? = null,
    soloMusicState: SoloPlaybackState = SoloPlaybackState(),
    dismissedKeys: Set<String> = emptySet(),
    deletedUserIds: Set<String> = emptySet(),
    maxUnreadItems: Int = 8
): List<GlyphNotificationItem> {
    val result = ArrayList<GlyphNotificationItem>(16)

    // 1. Call events (strictly masked if associated chat is locked)
    callAlerts
        .sortedByDescending { it.timestampMs }
        .forEach { call ->
            val key = "call:${call.id}"
            if (key in dismissedKeys) return@forEach
            val isLocked = !call.chatId.isNullOrBlank() && call.chatId in lockedChatIds
            val item = if (isLocked) {
                GlyphNotificationItem(
                    key = key,
                    pattern = GlyphPattern.LOCKED_CALL,
                    eyebrow = "LOCKED",
                    headline = "MISSED CALL • TAP TO UNLOCK",
                    fullBody = "Locked conversation • Missed call. Enter your PIN to view caller details.",
                    isLiveRed = true,
                    isLocked = true,
                    canMarkRead = false,
                    priorityRank = 1,
                    timestampMs = call.timestampMs,
                    chatId = call.chatId,
                    actionTarget = GlyphActionTarget.OPEN_CHAT
                )
            } else {
                val kindLabel = if (call.isVideo) "VIDEO CALL" else "VOICE CALL"
                val stateLabel = if (call.isMissed) "MISSED" else "LIVE"
                val name = call.callerName.trim().ifBlank { "Friend" }
                GlyphNotificationItem(
                    key = key,
                    pattern = GlyphPattern.CALL_EVENT,
                    eyebrow = "$stateLabel $kindLabel",
                    headline = name,
                    fullBody = if (call.isMissed) "Missed ${kindLabel.lowercase()} from $name" else "Incoming ${kindLabel.lowercase()} from $name",
                    isLiveRed = true,
                    isLocked = false,
                    canMarkRead = false,
                    priorityRank = 1,
                    timestampMs = call.timestampMs,
                    chatId = call.chatId,
                    actionTarget = if (!call.chatId.isNullOrBlank()) GlyphActionTarget.OPEN_CHAT else GlyphActionTarget.NONE
                )
            }
            result.add(item)
        }

    // 2. Live game invites
    gameInviteBanners
        .filter { it.kind != InAppBannerKind.CHAT_MESSAGE }
        .sortedByDescending { it.timestampMs }
        .forEach { banner ->
            val key = "invite:${banner.id}"
            if (key in dismissedKeys) return@forEach
            val gameKind = resolveGlyphGameKindForBannerName(banner.kind.name)
            val displayGameName = glyphGameDisplayName(gameKind)
            val codeSuffix = banner.roomCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
            val body = banner.body.trim().ifBlank { "Tap to join $displayGameName room$codeSuffix" }
            result.add(
                GlyphNotificationItem(
                    key = key,
                    pattern = GlyphPattern.GAME_INVITE,
                    eyebrow = "$displayGameName INVITE",
                    headline = body,
                    fullBody = buildString {
                        if (banner.title.isNotBlank()) append(banner.title).append(" — ")
                        append(body)
                    },
                    isLiveRed = true,
                    isLocked = false,
                    canMarkRead = false,
                    priorityRank = 2,
                    timestampMs = banner.timestampMs,
                    roomCode = banner.roomCode?.trim()?.uppercase(),
                    gameKind = gameKind,
                    actionTarget = GlyphActionTarget.JOIN_ROOM
                )
            )
        }

    // 3. Unread chats (up to 8 newest; muted chats deprioritized behind unmuted)
    val unreadSorted = chats
        .asSequence()
        .filter { it.id.isNotBlank() && it.unreadCountFor(currentUserId) > 0 }
        .sortedWith(
            compareBy<ChatRoom> { if (it.isMutedBy(currentUserId)) 1 else 0 }
                .thenByDescending { it.effectiveSortTimestampMs }
        )
        .take(maxUnreadItems)
        .toList()

    for (chat in unreadSorted) {
        val unread = chat.unreadCountFor(currentUserId)
        val ts = chat.effectiveSortTimestampMs
        val key = "msg:${chat.id}:$ts:$unread"
        if (key in dismissedKeys) continue
        val isLocked = chat.id in lockedChatIds
        val isMuted = chat.isMutedBy(currentUserId)
        if (isLocked) {
            result.add(
                GlyphNotificationItem(
                    key = key,
                    pattern = GlyphPattern.LOCKED_MESSAGE,
                    eyebrow = "LOCKED",
                    headline = "NEW MESSAGE • TAP TO UNLOCK",
                    fullBody = "Locked conversation • New message hidden for privacy. Enter your PIN to view.",
                    isLiveRed = !isMuted,
                    isLocked = true,
                    isMuted = isMuted,
                    canMarkRead = false, // NEVER expose Mark Read on locked chats from preview strip
                    priorityRank = if (isMuted) 4 else 3,
                    timestampMs = ts,
                    chatId = chat.id,
                    actionTarget = GlyphActionTarget.OPEN_CHAT
                )
            )
        } else {
            val senderTitle = chat.displayTitle(currentUserId, deletedUserIds).trim().ifBlank { "New Message" }
            val snippet = sanitizeMessagePreview(chat.lastMessageText, chat.isGroup)
            val eyebrow = if (unread > 1) "$senderTitle • $unread" else senderTitle
            result.add(
                GlyphNotificationItem(
                    key = key,
                    pattern = GlyphPattern.MESSAGE,
                    eyebrow = eyebrow.uppercase(),
                    headline = snippet,
                    fullBody = snippet,
                    isLiveRed = !isMuted,
                    isLocked = false,
                    isMuted = isMuted,
                    canMarkRead = true,
                    priorityRank = if (isMuted) 4 else 3,
                    timestampMs = ts,
                    chatId = chat.id,
                    actionTarget = GlyphActionTarget.OPEN_CHAT
                )
            )
        }
    }

    // 4. Live typing activity
    val chatsById = chats.associateBy { it.id }
    typingByChatId.forEach { (chatId, members) ->
        if (chatId.isBlank() || members.isEmpty()) return@forEach
        val key = "typing:$chatId"
        if (key in dismissedKeys) return@forEach
        val isLocked = chatId in lockedChatIds
        val chat = chatsById[chatId]
        val latestTypingTs = members.maxOfOrNull { it.updatedAtMs } ?: 0L
        if (isLocked) {
            result.add(
                GlyphNotificationItem(
                    key = key,
                    pattern = GlyphPattern.TYPING,
                    eyebrow = "LOCKED",
                    headline = "TYPING • TAP TO UNLOCK",
                    fullBody = "Someone is typing in a locked conversation.",
                    isLiveRed = true,
                    isLocked = true,
                    canMarkRead = false,
                    priorityRank = 5,
                    timestampMs = latestTypingTs,
                    chatId = chatId,
                    actionTarget = GlyphActionTarget.OPEN_CHAT
                )
            )
        } else {
            val title = chat?.displayTitle(currentUserId, deletedUserIds)?.trim().orEmpty()
                .ifBlank { members.firstOrNull()?.name?.trim().orEmpty().ifBlank { "Friend" } }
            val label = if (members.size > 1) "${members.size} people typing..." else "Typing..."
            result.add(
                GlyphNotificationItem(
                    key = key,
                    pattern = GlyphPattern.TYPING,
                    eyebrow = title.uppercase(),
                    headline = label,
                    fullBody = "$title — $label",
                    isLiveRed = true,
                    isLocked = false,
                    canMarkRead = false,
                    priorityRank = 5,
                    timestampMs = latestTypingTs,
                    chatId = chatId,
                    actionTarget = GlyphActionTarget.OPEN_CHAT
                )
            )
        }
    }

    // 5. App update available
    if (updateAlert != null && updateAlert.versionCode > 0) {
        val key = "update:${updateAlert.versionCode}"
        if (key !in dismissedKeys) {
            val versionTag = updateAlert.versionName.ifBlank { "b${updateAlert.versionCode}" }
            result.add(
                GlyphNotificationItem(
                    key = key,
                    pattern = GlyphPattern.APP_UPDATE,
                    eyebrow = "UPDATE READY",
                    headline = "Morgan v$versionTag available • Tap to install",
                    fullBody = updateAlert.notes.ifBlank { "Version $versionTag is approved and ready to install." },
                    isLiveRed = true,
                    isLocked = false,
                    canMarkRead = false,
                    priorityRank = 6,
                    timestampMs = 0L,
                    actionTarget = GlyphActionTarget.OPEN_UPDATE
                )
            )
        }
    }

    // 6. Active local audio playback
    val activeTrack = soloMusicState.activeTrack
    if (activeTrack != null && soloMusicState.isPlaying) {
        val key = "audio:${activeTrack.id}"
        if (key !in dismissedKeys) {
            val title = activeTrack.title.trim().ifBlank { "Music Vault" }
            val subtitle = activeTrack.subtitle.trim()
            val line = if (subtitle.isNotBlank()) "$title • $subtitle" else title
            result.add(
                GlyphNotificationItem(
                    key = key,
                    pattern = GlyphPattern.AUDIO_PLAYING,
                    eyebrow = "NOW PLAYING",
                    headline = line,
                    fullBody = line,
                    isLiveRed = true,
                    isLocked = false,
                    canMarkRead = false,
                    priorityRank = 7,
                    timestampMs = 0L,
                    actionTarget = GlyphActionTarget.OPEN_VAULT
                )
            )
        }
    }

    // 7. Guaranteed IDLE fallback so strip always holds its fixed 58.dp frame
    if (result.isEmpty()) {
        return listOf(idleGlyphItem())
    }

    return result
}

fun buildMediaGlyphItem(snapshot: GlyphMediaSnapshot): GlyphNotificationItem {
    val src = snapshot.source.trim().uppercase().ifBlank { "SOLO" }
    return if (snapshot.isActive) {
        val state = when {
            snapshot.isBuffering -> "BUFFERING"
            snapshot.isPlaying -> "PLAYING"
            else -> "PAUSED"
        }
        val title = snapshot.title.trim().ifBlank { "Music Vault" }
        val subtitle = snapshot.subtitle.trim()
        val line = if (subtitle.isNotBlank()) "$title • $subtitle" else title
        GlyphNotificationItem(
            key = "mode:media:$title:$state",
            pattern = GlyphPattern.MEDIA,
            eyebrow = "$src • $state",
            headline = line,
            fullBody = "$src ($state) — $line",
            isLiveRed = snapshot.isPlaying || snapshot.isBuffering,
            isLocked = false,
            canMarkRead = false,
            actionTarget = GlyphActionTarget.OPEN_VAULT
        )
    } else {
        GlyphNotificationItem(
            key = "mode:media:idle",
            pattern = GlyphPattern.MEDIA,
            eyebrow = "MEDIA DECK",
            headline = "READY • TAP TO PLAY",
            fullBody = "Open Music Vault or tap Play to resume your last track.",
            isLiveRed = false,
            isLocked = false,
            canMarkRead = false,
            actionTarget = GlyphActionTarget.OPEN_VAULT
        )
    }
}

fun buildGamesGlyphItem(snapshot: GlyphGameSnapshot): GlyphNotificationItem {
    return if (snapshot.hasOngoingMatch) {
        val kind = snapshot.gameKind
        val name = glyphGameDisplayName(kind)
        val round = snapshot.roundBadge.trim().uppercase()
        val code = snapshot.roomCode.trim().uppercase()
        val eyebrow = when {
            snapshot.isMyTurn -> "YOUR TURN • $name"
            else -> "$name • LIVE"
        }
        val headline = when {
            snapshot.label.isNotBlank() && round.isNotBlank() -> "${snapshot.label.trim()} • $round"
            snapshot.label.isNotBlank() -> snapshot.label.trim()
            round.isNotBlank() -> "$name • $round"
            code.isNotBlank() -> "RESUME ROOM • $code"
            else -> "MATCH IN PROGRESS"
        }
        GlyphNotificationItem(
            key = "mode:games:active:${kind.name}:$code:$round",
            pattern = if (kind == GlyphGameKind.TICTACTOE) GlyphPattern.TICTACTOE else GlyphPattern.GAME_INVITE,
            eyebrow = eyebrow,
            headline = headline,
            fullBody = buildString {
                append(if (snapshot.isMyTurn) "It is your turn in $name." else "$name match is active.")
                if (round.isNotBlank()) append(" $round.")
                if (code.isNotBlank()) append(" Room $code.")
            },
            isLiveRed = true,
            isLocked = false,
            canMarkRead = false,
            roomCode = code.ifBlank { null },
            gameKind = kind,
            actionTarget = if (code.isNotBlank()) GlyphActionTarget.JOIN_ROOM else GlyphActionTarget.NONE
        )
    } else {
        val kind = snapshot.lastPlayedKind
        val name = glyphGameDisplayName(kind)
        GlyphNotificationItem(
            key = "mode:games:idle:${kind.name}",
            pattern = if (kind == GlyphGameKind.TICTACTOE) GlyphPattern.TICTACTOE else GlyphPattern.GAME_INVITE,
            eyebrow = "GAMES HUB",
            headline = "QUICK PLAY • $name",
            fullBody = "Launch $name or open the Games Hub for multiplayer matches.",
            isLiveRed = false,
            isLocked = false,
            canMarkRead = false,
            gameKind = kind,
            actionTarget = GlyphActionTarget.NONE
        )
    }
}

fun buildVoiceRecGlyphItem(snapshot: GlyphVoiceRecSnapshot): GlyphNotificationItem {
    return when {
        snapshot.isRecording -> {
            val eyebrow = if (snapshot.isRecordingPaused) "REC • PAUSED" else "● REC LIVE"
            val headline = snapshot.statusLabel.trim().ifBlank {
                if (snapshot.isRecordingPaused) "Recording paused" else "Recording match audio"
            }
            GlyphNotificationItem(
                key = "mode:voice:rec:${snapshot.isRecordingPaused}",
                pattern = GlyphPattern.CALL_EVENT,
                eyebrow = eyebrow,
                headline = headline,
                fullBody = headline,
                isLiveRed = !snapshot.isRecordingPaused,
                isLocked = false,
                canMarkRead = false,
                actionTarget = GlyphActionTarget.NONE
            )
        }
        snapshot.isInVoice -> {
            val countPrefix = if (snapshot.participantCount > 0) "${snapshot.participantCount} LIVE • " else ""
            val stateLabel = if (snapshot.isMuted) "Mic muted" else "Mic live"
            val headline = snapshot.statusLabel.trim().ifBlank { "$countPrefix$stateLabel" }
            GlyphNotificationItem(
                key = "mode:voice:call:${snapshot.isMuted}:${snapshot.participantCount}",
                pattern = GlyphPattern.CALL_EVENT,
                eyebrow = if (snapshot.isMuted) "VOICE • MUTED" else "IN VOICE",
                headline = headline,
                fullBody = "Agora Voice active — $headline",
                isLiveRed = !snapshot.isMuted,
                isLocked = false,
                canMarkRead = false,
                actionTarget = GlyphActionTarget.NONE
            )
        }
        else -> {
            GlyphNotificationItem(
                key = "mode:voice:idle",
                pattern = GlyphPattern.IDLE,
                eyebrow = "VOICE / REC",
                headline = "VOICE READY",
                fullBody = "No active voice room or recording session.",
                isLiveRed = false,
                isLocked = false,
                canMarkRead = false,
                actionTarget = GlyphActionTarget.NONE
            )
        }
    }
}

fun buildUploadsGlyphItem(snapshot: GlyphUploadSnapshot): GlyphNotificationItem {
    return when {
        !snapshot.failedError.isNullOrBlank() -> {
            val err = snapshot.failedError.trim()
            GlyphNotificationItem(
                key = "mode:uploads:error",
                pattern = GlyphPattern.UPLOAD,
                eyebrow = "UPLOAD FAILED",
                headline = err,
                fullBody = "Sync failed: $err",
                isLiveRed = true,
                isLocked = false,
                canMarkRead = false,
                actionTarget = GlyphActionTarget.NONE
            )
        }
        snapshot.isUploading -> {
            val pct = (snapshot.progress.coerceIn(0f, 1f) * 100f).toInt()
            val label = snapshot.statusLabel.trim().ifBlank { "Uploading media • $pct%" }
            GlyphNotificationItem(
                key = "mode:uploads:active",
                pattern = GlyphPattern.UPLOAD,
                eyebrow = "SYNCING • $pct%",
                headline = label,
                fullBody = "$label ($pct%)",
                isLiveRed = true,
                isLocked = false,
                canMarkRead = false,
                actionTarget = GlyphActionTarget.NONE
            )
        }
        snapshot.updateAvailable -> {
            val label = snapshot.updateLabel.trim().ifBlank { "UPDATE READY • TAP" }
            GlyphNotificationItem(
                key = "mode:uploads:update",
                pattern = GlyphPattern.APP_UPDATE,
                eyebrow = "UPDATE READY",
                headline = label,
                fullBody = label,
                isLiveRed = true,
                isLocked = false,
                canMarkRead = false,
                actionTarget = GlyphActionTarget.OPEN_UPDATE
            )
        }
        else -> {
            GlyphNotificationItem(
                key = "mode:uploads:idle",
                pattern = GlyphPattern.UPLOAD,
                eyebrow = "UPLOADS / SYNC",
                headline = "ALL SYNCED • READY",
                fullBody = "No active uploads or pending app updates.",
                isLiveRed = false,
                isLocked = false,
                canMarkRead = false,
                actionTarget = GlyphActionTarget.NONE
            )
        }
    }
}

fun buildQuickActionsGlyphItem(): GlyphNotificationItem = GlyphNotificationItem(
    key = "mode:quick_actions",
    pattern = GlyphPattern.QUICK_ACTIONS,
    eyebrow = "QUICK ACTIONS",
    headline = "CHAT • CODE • THEME",
    fullBody = "Instant shortcuts: New Chat, Join Game Code, or flip White ↔ Dark Nothing OS.",
    isLiveRed = false,
    isLocked = false,
    canMarkRead = false,
    actionTarget = GlyphActionTarget.NONE
)

/**
 * Resolves the single active [GlyphNotificationItem] for the requested [GlyphMode].
 * Always preserves [ChatLockManager] masking flags carried on [alertItem].
 */
fun buildGlyphItemForMode(
    mode: GlyphMode,
    alertItem: GlyphNotificationItem,
    mediaSnapshot: GlyphMediaSnapshot = GlyphMediaSnapshot(),
    gameSnapshot: GlyphGameSnapshot = GlyphGameSnapshot(),
    voiceRecSnapshot: GlyphVoiceRecSnapshot = GlyphVoiceRecSnapshot(),
    uploadSnapshot: GlyphUploadSnapshot = GlyphUploadSnapshot()
): GlyphNotificationItem = when (mode) {
    GlyphMode.ALERTS -> alertItem
    GlyphMode.MEDIA -> buildMediaGlyphItem(mediaSnapshot)
    GlyphMode.GAMES -> buildGamesGlyphItem(gameSnapshot)
    GlyphMode.VOICE_REC -> buildVoiceRecGlyphItem(voiceRecSnapshot)
    GlyphMode.UPLOADS -> buildUploadsGlyphItem(uploadSnapshot)
    GlyphMode.QUICK_ACTIONS -> buildQuickActionsGlyphItem()
}

fun idleGlyphItem(): GlyphNotificationItem = GlyphNotificationItem(
    key = "idle",
    pattern = GlyphPattern.IDLE,
    eyebrow = "GLYPH MATRIX",
    headline = "ALL CLEAR • NO NEW ALERTS",
    fullBody = "No unread messages, game invites, or active calls.",
    isLiveRed = false,
    isLocked = false,
    canMarkRead = false,
    priorityRank = 99,
    actionTarget = GlyphActionTarget.NONE
)

fun nextGlyphIndex(currentIndex: Int, size: Int): Int {
    if (size <= 1) return 0
    return (currentIndex + 1).mod(size)
}

fun prevGlyphIndex(currentIndex: Int, size: Int): Int {
    if (size <= 1) return 0
    return (currentIndex - 1).mod(size)
}

/**
 * Stable identity for pinning the currently viewed alert slot when live typing indicators
 * appear/disappear or unread counts/timestamps increment in place.
 */
fun glyphAlertIdentity(item: GlyphNotificationItem): String = when {
    item.pattern == GlyphPattern.GREETING -> "greeting"
    item.pattern == GlyphPattern.IDLE -> "idle"
    item.pattern == GlyphPattern.GAME_INVITE && !item.roomCode.isNullOrBlank() -> "invite:${item.roomCode}"
    !item.chatId.isNullOrBlank() -> "chat:${item.chatId}"
    else -> item.key
}

/**
 * Visual transition key for AnimatedContent so updating headline text or timestampMs inside
 * the same alert slot updates smoothly in place instead of flashing/re-sliding.
 */
fun glyphVisualSlotKey(item: GlyphNotificationItem): String = when {
    item.pattern == GlyphPattern.GREETING -> "greeting"
    item.pattern == GlyphPattern.IDLE -> "idle"
    item.key.startsWith("mode:") -> item.key.substringBeforeLast(':').ifBlank { item.key }
    !item.chatId.isNullOrBlank() -> "slot:${item.pattern.name}:${item.chatId}"
    !item.roomCode.isNullOrBlank() -> "slot:${item.pattern.name}:${item.roomCode}"
    else -> "slot:${item.pattern.name}:${item.key}"
}

private fun sanitizeMessagePreview(raw: String, isGroup: Boolean): String {
    val clean = raw.trim().replace('\n', ' ')
    if (clean.isBlank()) return if (isGroup) "New group message" else "New message"
    return when {
        clean.startsWith(ChatSchemaConstants.SYSTEM_SENDER_ID) -> "Activity update"
        else -> clean
    }
}

/**
 * Session-scoped store of dismissed Glyph notification keys.
 * Dismissing an alert hides it from the Glyph preview strip for the current app session
 * without ever falsely marking Firestore messages as SEEN.
 */
object GlyphDismissStore {
    private val _dismissedKeys = MutableStateFlow<Set<String>>(emptySet())
    val dismissedKeys: StateFlow<Set<String>> = _dismissedKeys.asStateFlow()

    fun dismiss(key: String) {
        if (key.isBlank() || key == "idle" || key.startsWith("mode:") || key.startsWith("greeting:")) return
        _dismissedKeys.value = _dismissedKeys.value + key
    }

    fun clear() {
        _dismissedKeys.value = emptySet()
    }
}
