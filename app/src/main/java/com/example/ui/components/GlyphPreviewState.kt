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

/**
 * Distinct 7×7 LED dot-matrix glyph patterns rendered on the Home Glyph Preview Strip.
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
    IDLE("IDLE")
}

/**
 * Specific board-game motif rendered inside the 7×7 matrix when [GlyphPattern.GAME_INVITE] is active.
 */
enum class GlyphGameKind(val label: String) {
    LUDO("LUDO"),
    SNAKES("SNAKES"),
    CHESS("CHESS"),
    DOTS("DOTS"),
    STRIKE("STRIKE"),
    GENERIC("GAME")
}

enum class GlyphActionTarget {
    OPEN_CHAT,
    JOIN_ROOM,
    OPEN_UPDATE,
    OPEN_VAULT,
    NONE
}

/**
 * Immutable display item for a single slide in the 52.dp Nothing OS Glyph Matrix Preview Strip.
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
    val actionTarget: GlyphActionTarget = GlyphActionTarget.NONE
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
            val gameKind = when (banner.kind) {
                InAppBannerKind.LUDO_INVITE -> GlyphGameKind.LUDO
                InAppBannerKind.SNAKES_INVITE -> GlyphGameKind.SNAKES
                InAppBannerKind.CHESS_INVITE -> GlyphGameKind.CHESS
                InAppBannerKind.DOTS_INVITE -> GlyphGameKind.DOTS
                InAppBannerKind.STRIKE_INVITE -> GlyphGameKind.STRIKE
                InAppBannerKind.CHAT_MESSAGE -> GlyphGameKind.GENERIC
            }
            val codeSuffix = banner.roomCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
            val body = banner.body.trim().ifBlank { "Tap to join ${gameKind.label} room$codeSuffix" }
            result.add(
                GlyphNotificationItem(
                    key = key,
                    pattern = GlyphPattern.GAME_INVITE,
                    eyebrow = "${gameKind.label} INVITE",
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

    // 7. Guaranteed IDLE fallback so strip always holds its fixed 52.dp frame
    if (result.isEmpty()) {
        return listOf(idleGlyphItem())
    }

    return result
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
        if (key.isBlank() || key == "idle") return
        _dismissedKeys.value = _dismissedKeys.value + key
    }

    fun clear() {
        _dismissedKeys.value = emptySet()
    }
}
