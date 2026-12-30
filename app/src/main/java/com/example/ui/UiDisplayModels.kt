package com.example.ui

import androidx.compose.runtime.Immutable
import com.example.data.ChatMessage
import com.example.data.ChatRoom
import com.example.data.ChatSchemaConstants
import com.example.data.GameInviteCodec
import com.example.data.MediaItem
import com.example.data.MessageDeliveryStatus
import com.example.data.MessageType
import com.example.data.ResolvedGameInvite
import com.example.data.TypingMemberInfo
import com.example.data.VoiceCallManager
import com.example.data.VoiceParticipant
import com.example.ludo.LudoInviteCodec
import java.text.BreakIterator

@Immutable
enum class MessageClusterPosition {
    SINGLE,
    TOP,
    MIDDLE,
    BOTTOM
}

@Immutable
enum class ChatPreviewBadgeKind {
    LUDO,
    SNAKES,
    CHESS,
    DOTS,
    TICTACTOE
}

@Immutable
data class ResolvedChatPreview(
    val text: String,
    val badgeKind: ChatPreviewBadgeKind? = null,
    val senderPrefix: String? = null,
    val isEmptyPlaceholder: Boolean = false
)

/**
 * Pre-computed, immutable UI model for a single Chat List row.
 * All string formatting, timestamp calculations, typing previews, game-invite badge detection,
 * and tick state are resolved off the main thread on Dispatchers.Default so LazyColumn scrolling
 * stays locked at 60-120fps without main-thread allocations.
 */
@Immutable
data class UiChatRow(
    val chatId: String,
    val chat: ChatRoom,
    val title: String,
    val photoUrl: String,
    val formattedTimestamp: String,
    val previewText: String,
    val previewBadgeKind: ChatPreviewBadgeKind? = null,
    val previewSenderPrefix: String? = null,
    val isPreviewEmpty: Boolean = false,
    val typingPreview: String?,
    val isGroup: Boolean,
    val isDemoChat: Boolean,
    val isMuted: Boolean,
    val isOnline: Boolean,
    val liveVoiceCount: Int = 0,
    val unreadCount: Int,
    val isLastMessageOutgoing: Boolean,
    val lastReceiptStatus: MessageDeliveryStatus,
    val contentType: String,
    val hasDraft: Boolean = false,
    val sortTimestampMs: Long = 0L,
    val isLocked: Boolean = false
)

/**
 * Pre-computed immutable slices for all Home filter pills (`All`, `Unread`, `Groups`, `Voice Live`)
 * plus the Live Voice / Online Now rail, calculated on `Dispatchers.Default` so switching filter
 * pills performs zero filtering, sorting, or object allocation on the main thread.
 */
@Immutable
data class HomeFilteredLists(
    val all: List<UiChatRow> = emptyList(),
    val unread: List<UiChatRow> = emptyList(),
    val personal: List<UiChatRow> = emptyList(),
    val groups: List<UiChatRow> = emptyList(),
    val voiceLive: List<UiChatRow> = emptyList(),
    val locked: List<UiChatRow> = emptyList(),
    val activeRailChats: List<ChatRoom> = emptyList(),
    val unreadCount: Int = 0,
    val voiceLiveCount: Int = 0,
    val lockedCount: Int = 0
) {
    fun rowsFor(filter: ChatHubFilter): List<UiChatRow> = when (filter) {
        ChatHubFilter.ALL -> all
        ChatHubFilter.UNREAD -> unread
        ChatHubFilter.PERSONAL -> personal
        ChatHubFilter.GROUPS -> groups
        ChatHubFilter.VOICE_LIVE -> voiceLive
        ChatHubFilter.LOCKED -> locked
    }
}

/**
 * Pre-computed, immutable UI model for a single row in ConversationPane's LazyColumn.
 * Consolidates single messages and clustered captionless media albums, plus pre-formatted
 * timestamps, day headers, cluster geometry, emoji-only detection, and Ludo invite codes.
 */
@Immutable
data class UiMessageItem(
    val key: String,
    val message: ChatMessage,
    val firstMessage: ChatMessage,
    val containedMessageIds: Set<String>,
    val dayKey: String,
    val showDayDivider: Boolean,
    val dayHeaderLabel: String,
    val formattedTime: String,
    val isOwnMessage: Boolean,
    val isGroupChat: Boolean,
    val isSystemMessage: Boolean,
    val senderPhotoUrl: String,
    val senderDisplayName: String,
    val showSenderName: Boolean,
    val clusterPosition: MessageClusterPosition,
    val isFirstInGroup: Boolean,
    val isLastInGroup: Boolean,
    val receiptStatus: MessageDeliveryStatus,
    val groupedMediaItems: List<MediaItem>?,
    val resolvedMediaItems: List<MediaItem>,
    val isEmojiOnly: Boolean,
    val emojiOnlyCount: Int,
    val emojiFontSizeSp: Int,
    val ludoInviteCode: String?,
    val gameInvite: ResolvedGameInvite? = null,
    val contentType: String
) {
    val stableId: String
        get() = key

    fun containsMessageId(id: String): Boolean = id in containedMessageIds
}

/**
 * Strictly `@Immutable` wrapper around `List<UiMessageItem>` so Compose treats
 * `ChatMessageList`'s list parameter as stable and skips unchanged rows on send.
 */
@Immutable
data class UiMessageList(
    val items: List<UiMessageItem> = emptyList(),
    val chatId: String? = null
)

object UiDisplayModelMapper {

    fun buildUiChatRows(
        chats: List<ChatRoom>,
        currentUserId: String,
        onlineUserIds: Set<String>,
        typingByChatId: Map<String, List<TypingMemberInfo>>,
        activeVoiceByChannel: Map<String, List<VoiceParticipant>> = emptyMap(),
        nowMillis: Long = System.currentTimeMillis(),
        lockedChatIds: Set<String> = emptySet(),
        suppressedUnreadChatIds: Set<String> = emptySet()
    ): List<UiChatRow> {
        if (chats.isEmpty()) return emptyList()
        val orderedChats = chats.sortedWith(
            compareByDescending<ChatRoom> { it.effectiveSortTimestampMs }
                .thenBy { it.id }
        )
        val seenIds = HashSet<String>(orderedChats.size)
        val rows = ArrayList<UiChatRow>(orderedChats.size)
        for (chat in orderedChats) {
            val chatId = chat.id.trim()
            if (chatId.isEmpty() || !seenIds.add(chatId)) continue
            val row = runCatching {
                val title = chat.displayTitle(currentUserId).ifBlank {
                    if (chat.isGroup) "Group Chat" else "Conversation"
                }
                val photoUrl = chat.displayPhotoUrl(currentUserId)
                val formattedTimestamp = ChatSchemaConstants.formatRelativeTimestamp(
                    timestamp = chat.lastMessageAt ?: chat.createdAt,
                    nowMillis = nowMillis
                )
                val typingMembers = typingByChatId[chatId].orEmpty()
                val typingPreview = formatTypingPreview(typingMembers, chat)
                val resolvedPreview = resolveChatPreview(chat, currentUserId)
                val otherUid = if (!chat.isGroup) {
                    chat.participantIds.firstOrNull { it.isNotBlank() && it != currentUserId }
                } else {
                    null
                }
                val isOnline = otherUid != null && otherUid in onlineUserIds
                val liveVoiceCount = if (chat.isDemoChat) {
                    0
                } else {
                    activeVoiceByChannel[VoiceCallManager.chatChannelId(chatId)].orEmpty().size
                }
                val isDeletedSummary = chat.lastMessageText.trim().let { trimmed ->
                    trimmed.equals("🚫 Message deleted", ignoreCase = true) ||
                        trimmed.equals("This message was deleted", ignoreCase = true) ||
                        trimmed.equals("You deleted this message", ignoreCase = true)
                }
                val hasLastMessageContent = chat.lastMessageText.isNotBlank() ||
                    chat.lastMessageTimestampMs > 0L ||
                    chat.lastMessageAt != null
                val isLastMessageOutgoing = chat.lastMessageSenderId == currentUserId &&
                    hasLastMessageContent &&
                    !isDeletedSummary
                val effectiveLastTs = maxOf(
                    chat.lastMessageTimestampMs,
                    chat.lastMessageAt?.toDate()?.time ?: 0L
                )
                val lastReceiptStatus = if (isLastMessageOutgoing) {
                    chat.receiptStatusFor(
                        currentUserId = currentUserId,
                        messageTimestampMs = effectiveLastTs,
                        useRoomLastStatusFallback = true
                    )
                } else {
                    MessageDeliveryStatus.SENT
                }
                val effectiveUnreadCount = if (chatId in suppressedUnreadChatIds) {
                    0
                } else {
                    chat.unreadCountFor(currentUserId)
                }
                UiChatRow(
                    chatId = chatId,
                    chat = chat,
                    title = title,
                    photoUrl = photoUrl,
                    formattedTimestamp = formattedTimestamp,
                    previewText = resolvedPreview.text,
                    previewBadgeKind = resolvedPreview.badgeKind,
                    previewSenderPrefix = resolvedPreview.senderPrefix,
                    isPreviewEmpty = resolvedPreview.isEmptyPlaceholder,
                    typingPreview = typingPreview,
                    isGroup = chat.isGroup,
                    isDemoChat = chat.isDemoChat,
                    isMuted = chat.isMutedBy(currentUserId),
                    isOnline = isOnline,
                    liveVoiceCount = liveVoiceCount,
                    unreadCount = effectiveUnreadCount,
                    isLastMessageOutgoing = isLastMessageOutgoing,
                    lastReceiptStatus = lastReceiptStatus,
                    contentType = if (chat.isGroup) "group_thread" else "dm_thread",
                    sortTimestampMs = chat.effectiveSortTimestampMs,
                    isLocked = chatId in lockedChatIds
                )
            }.getOrNull()
            if (row != null) {
                rows.add(row)
            }
        }
        return rows
    }

    fun buildHomeFilteredLists(
        chats: List<ChatRoom>,
        currentUserId: String,
        onlineUserIds: Set<String>,
        typingByChatId: Map<String, List<TypingMemberInfo>> = emptyMap(),
        activeVoiceByChannel: Map<String, List<VoiceParticipant>>,
        nowMillis: Long = System.currentTimeMillis(),
        draftIds: Set<String> = emptySet(),
        lockedChatIds: Set<String> = emptySet(),
        suppressedUnreadChatIds: Set<String> = emptySet()
    ): HomeFilteredLists {
        if (chats.isEmpty()) return HomeFilteredLists()
        val rows = buildUiChatRows(
            chats = chats,
            currentUserId = currentUserId,
            onlineUserIds = onlineUserIds,
            typingByChatId = typingByChatId,
            activeVoiceByChannel = activeVoiceByChannel,
            nowMillis = nowMillis,
            lockedChatIds = lockedChatIds,
            suppressedUnreadChatIds = suppressedUnreadChatIds
        )
        val allRows = if (draftIds.isEmpty()) rows else rows.map { row ->
            if (row.chatId in draftIds) row.copy(hasDraft = true) else row
        }
        val unreadRows = ArrayList<UiChatRow>()
        val personalRows = ArrayList<UiChatRow>()
        val groupRows = ArrayList<UiChatRow>()
        val voiceLiveRows = ArrayList<UiChatRow>()
        val lockedRows = ArrayList<UiChatRow>()
        val liveVoiceRail = ArrayList<ChatRoom>()
        val onlineFriendRail = ArrayList<ChatRoom>()

        for (row in allRows) {
            if (row.unreadCount > 0) unreadRows.add(row)
            if (row.isGroup) groupRows.add(row) else personalRows.add(row)
            if (row.isLocked) lockedRows.add(row)
            if (!row.isDemoChat && row.liveVoiceCount > 0) {
                voiceLiveRows.add(row)
                liveVoiceRail.add(row.chat)
            } else if (!row.isGroup && row.isOnline) {
                onlineFriendRail.add(row.chat)
            }
        }

        val activeRail = ArrayList<ChatRoom>(minOf(14, liveVoiceRail.size + onlineFriendRail.size))
        for (c in liveVoiceRail) {
            if (activeRail.size >= 14) break
            activeRail.add(c)
        }
        for (c in onlineFriendRail) {
            if (activeRail.size >= 14) break
            activeRail.add(c)
        }

        return HomeFilteredLists(
            all = allRows,
            unread = unreadRows,
            personal = personalRows,
            groups = groupRows,
            voiceLive = voiceLiveRows,
            locked = lockedRows,
            activeRailChats = activeRail,
            unreadCount = unreadRows.size,
            voiceLiveCount = voiceLiveRows.size,
            lockedCount = lockedRows.size
        )
    }

    /**
     * Builds reversed (newest-at-index-0 for reverseLayout = true) pre-computed UiMessageItems.
     * When [previousItemsByKey] is supplied, unchanged historical messages reuse their exact
     * previous [UiMessageItem] instance — skipping timestamp formatting, BreakIterator emoji
     * counting, Ludo regex extraction, and object allocation for all untouched bubbles.
     */
    fun buildReversedUiMessageItems(
        messages: List<ChatMessage>,
        chat: ChatRoom,
        currentUserId: String,
        nowMillis: Long = System.currentTimeMillis(),
        previousItemsByKey: Map<String, UiMessageItem> = emptyMap()
    ): List<UiMessageItem> {
        if (messages.isEmpty()) return emptyList()

        // Step 1: Group consecutive captionless media messages into WhatsApp-style albums
        data class RawEntry(
            val key: String,
            val kindTag: String,
            val dayKey: String,
            val firstMessage: ChatMessage,
            val representative: ChatMessage,
            val containedIds: Set<String>,
            val albumMediaItems: List<MediaItem>?
        )

        val dayKeys = Array(messages.size) { idx ->
            ChatSchemaConstants.dayBucketKey(messages[idx].createdAt)
        }

        val rawEntries = ArrayList<RawEntry>(messages.size)
        var i = 0
        while (i < messages.size) {
            val current = messages[i]
            val currentDay = dayKeys[i]
            if (!current.isClusterableCaptionlessMedia()) {
                rawEntries.add(
                    RawEntry(
                        key = current.id,
                        kindTag = "single",
                        dayKey = currentDay,
                        firstMessage = current,
                        representative = current,
                        containedIds = setOf(current.id),
                        albumMediaItems = null
                    )
                )
                i++
                continue
            }
            val run = mutableListOf(current)
            var j = i + 1
            while (j < messages.size) {
                val candidate = messages[j]
                val candidateDay = dayKeys[j]
                val prevInRun = run.last()
                val canMerge = candidateDay == currentDay &&
                    candidate.isClusterableCaptionlessMedia() &&
                    candidate.senderId == current.senderId &&
                    ChatSchemaConstants.isWithinGroupingWindow(
                        prevInRun.createdAt,
                        candidate.createdAt,
                        maxGapMillis = 120_000L
                    )
                if (canMerge) {
                    run.add(candidate)
                    j++
                } else {
                    break
                }
            }
            if (run.size >= 2) {
                val allItems = run.flatMap { it.resolvedMediaItems() }
                rawEntries.add(
                    RawEntry(
                        key = "album_${run.first().id}_${run.last().id}",
                        kindTag = "album",
                        dayKey = currentDay,
                        firstMessage = run.first(),
                        representative = run.last(),
                        containedIds = run.mapTo(HashSet(run.size)) { it.id },
                        albumMediaItems = allItems
                    )
                )
            } else {
                rawEntries.add(
                    RawEntry(
                        key = current.id,
                        kindTag = "single",
                        dayKey = currentDay,
                        firstMessage = current,
                        representative = current,
                        containedIds = setOf(current.id),
                        albumMediaItems = null
                    )
                )
            }
            i = j
        }

        // Step 2: Compute cluster geometry, pre-formatted timestamps, emoji-only flags, and content types
        val total = rawEntries.size
        val result = ArrayList<UiMessageItem>(total)
        for (revIdx in 0 until total) {
            val chronoIndex = total - 1 - revIdx
            val entry = rawEntries[chronoIndex]
            val msg = entry.representative
            val firstMsg = entry.firstMessage
            val prevEntry = rawEntries.getOrNull(chronoIndex - 1)
            val nextEntry = rawEntries.getOrNull(chronoIndex + 1)
            val prev = prevEntry?.representative
            val next = nextEntry?.firstMessage

            val currentDay = entry.dayKey
            val prevDay = prevEntry?.dayKey
            val nextDay = nextEntry?.dayKey
            val showDayDivider = chronoIndex == 0 || currentDay != prevDay

            val groupedWithPrev = !showDayDivider &&
                !firstMsg.isSystemMessage &&
                prev != null &&
                !prev.isSystemMessage &&
                prev.senderId == firstMsg.senderId &&
                ChatSchemaConstants.isWithinGroupingWindow(
                    prev.createdAt,
                    firstMsg.createdAt,
                    maxGapMillis = 180_000L
                )
            val groupedWithNext = !msg.isSystemMessage &&
                next != null &&
                !next.isSystemMessage &&
                nextDay == currentDay &&
                next.senderId == msg.senderId &&
                ChatSchemaConstants.isWithinGroupingWindow(
                    msg.createdAt,
                    next.createdAt,
                    maxGapMillis = 180_000L
                )

            val clusterPosition = when {
                !groupedWithPrev && !groupedWithNext -> MessageClusterPosition.SINGLE
                !groupedWithPrev && groupedWithNext -> MessageClusterPosition.TOP
                groupedWithPrev && groupedWithNext -> MessageClusterPosition.MIDDLE
                else -> MessageClusterPosition.BOTTOM
            }

            val isOwn = msg.senderId == currentUserId
            val cachedItem = previousItemsByKey[entry.key]
            val rawReceiptStatus = if (isOwn && !msg.isSystemMessage) {
                chat.resolveOutgoingTickState(msg = msg, myUid = currentUserId)
            } else {
                MessageDeliveryStatus.SENT
            }
            // Monotonic status advancement: outgoing messages advance SENDING -> SENT -> DELIVERED -> SEEN
            // and never regress/oscillate backwards when cache/live snapshots merge; incoming messages stay fixed.
            val receiptStatus = if (isOwn && !msg.isSystemMessage && cachedItem != null && rawReceiptStatus != MessageDeliveryStatus.FAILED) {
                fun statusRank(s: MessageDeliveryStatus): Int = when (s) {
                    MessageDeliveryStatus.SENDING -> 0
                    MessageDeliveryStatus.SENT -> 1
                    MessageDeliveryStatus.DELIVERED -> 2
                    MessageDeliveryStatus.SEEN -> 3
                    MessageDeliveryStatus.FAILED -> -1
                }
                if (statusRank(cachedItem.receiptStatus) > statusRank(rawReceiptStatus)) {
                    cachedItem.receiptStatus
                } else {
                    rawReceiptStatus
                }
            } else {
                rawReceiptStatus
            }
            val senderPhotoUrl = chat.participantInfo[msg.senderId]?.photoURL.orEmpty()
            val senderDisplayName = msg.senderName.ifBlank {
                chat.participantInfo[msg.senderId]?.displayName.orEmpty().ifBlank { "Member" }
            }
            val showSenderName = chat.isGroup && !isOwn && !groupedWithPrev

            // Fast-path incremental reuse: if this bubble's rendered inputs didn't change
            // (ignoring incoming readBy/deliveredTo mutations that don't affect received bubbles),
            // return the exact existing @Immutable UiMessageItem instance with zero re-allocation.
            val messageEquivalent = if (cachedItem == null) {
                false
            } else if (cachedItem.message == msg) {
                true
            } else if (!isOwn) {
                val prevMsg = cachedItem.message
                prevMsg.id == msg.id &&
                    prevMsg.text == msg.text &&
                    prevMsg.edited == msg.edited &&
                    prevMsg.deleted == msg.deleted &&
                    prevMsg.deletedForEveryone == msg.deletedForEveryone &&
                    prevMsg.reactions == msg.reactions &&
                    prevMsg.poll == msg.poll &&
                    prevMsg.mediaUrl == msg.mediaUrl &&
                    prevMsg.mediaUrls == msg.mediaUrls &&
                    prevMsg.mediaItems == msg.mediaItems &&
                    prevMsg.gameType == msg.gameType &&
                    prevMsg.roomCode == msg.roomCode &&
                    prevMsg.createdAt == msg.createdAt
            } else {
                false
            }
            if (cachedItem != null &&
                messageEquivalent &&
                cachedItem.firstMessage.id == firstMsg.id &&
                cachedItem.dayKey == currentDay &&
                cachedItem.showDayDivider == showDayDivider &&
                cachedItem.isOwnMessage == isOwn &&
                cachedItem.isGroupChat == chat.isGroup &&
                cachedItem.senderPhotoUrl == senderPhotoUrl &&
                cachedItem.senderDisplayName == senderDisplayName &&
                cachedItem.showSenderName == showSenderName &&
                cachedItem.clusterPosition == clusterPosition &&
                cachedItem.receiptStatus == receiptStatus &&
                cachedItem.groupedMediaItems == entry.albumMediaItems
            ) {
                result.add(cachedItem)
                continue
            }

            val isDeleted = msg.isDeletedEffective
            val resolvedGameInvite = if (!isDeleted) msg.resolvedGameInvite() else null
            val ludoCode = if (resolvedGameInvite?.normalizedType == GameInviteCodec.TYPE_LUDO) {
                resolvedGameInvite.roomCode
            } else {
                null
            }

            val emojiCount = if (
                !isDeleted &&
                !msg.forwarded &&
                !msg.isSystemMessage &&
                msg.messageType == MessageType.TEXT &&
                msg.replyTo == null &&
                resolvedGameInvite == null
            ) {
                countEmojiOnlyGraphemesFast(msg.text)
            } else {
                0
            }
            val isEmojiOnly = emojiCount in 1..5
            val emojiFontSizeSp = if (emojiCount <= 3) 34 else 28

            val resolvedMedia = entry.albumMediaItems ?: if (
                msg.messageType == MessageType.IMAGE || msg.messageType == MessageType.VIDEO
            ) {
                msg.resolvedMediaItems()
            } else {
                emptyList()
            }

            val contentType = when {
                msg.isSystemMessage -> "system_pill"
                entry.albumMediaItems != null -> if (isOwn) "media_album_out" else "media_album_in"
                isEmojiOnly -> if (isOwn) "emoji_only_out" else "emoji_only_in"
                resolvedGameInvite != null -> if (isOwn) "game_invite_out" else "game_invite_in"
                else -> "${msg.type}_${if (isOwn) "out" else "in"}"
            }

            result.add(
                UiMessageItem(
                    key = entry.key,
                    message = msg,
                    firstMessage = firstMsg,
                    containedMessageIds = entry.containedIds,
                    dayKey = currentDay,
                    showDayDivider = showDayDivider,
                    dayHeaderLabel = if (showDayDivider) {
                        ChatSchemaConstants.formatDayHeader(firstMsg.createdAt, nowMillis)
                    } else {
                        ""
                    },
                    formattedTime = ChatSchemaConstants.formatMessageTime(msg.createdAt),
                    isOwnMessage = isOwn,
                    isGroupChat = chat.isGroup,
                    isSystemMessage = msg.isSystemMessage,
                    senderPhotoUrl = senderPhotoUrl,
                    senderDisplayName = senderDisplayName,
                    showSenderName = showSenderName,
                    clusterPosition = clusterPosition,
                    isFirstInGroup = !groupedWithPrev,
                    isLastInGroup = !groupedWithNext,
                    receiptStatus = receiptStatus,
                    groupedMediaItems = entry.albumMediaItems,
                    resolvedMediaItems = resolvedMedia,
                    isEmojiOnly = isEmojiOnly,
                    emojiOnlyCount = emojiCount,
                    emojiFontSizeSp = emojiFontSizeSp,
                    ludoInviteCode = ludoCode,
                    gameInvite = resolvedGameInvite,
                    contentType = contentType
                )
            )
        }
        return result
    }

    private fun ChatMessage.isClusterableCaptionlessMedia(): Boolean {
        if (isDeletedEffective || isSystemMessage || replyTo != null || forwarded) return false
        if (messageType != MessageType.IMAGE && messageType != MessageType.VIDEO) return false
        if (text.isNotBlank()) return false
        return resolvedMediaItems().isNotEmpty()
    }

    private fun formatTypingPreview(
        members: List<TypingMemberInfo>,
        chat: ChatRoom
    ): String? {
        if (members.isEmpty()) return null
        if (!chat.isGroup) return "typing..."
        val names = members.map { m ->
            m.name.ifBlank {
                chat.participantInfo[m.uid]?.displayName.orEmpty()
            }.substringBefore(" ").ifBlank { "Someone" }
        }
        return when (names.size) {
            1 -> "${names[0]} is typing..."
            2 -> "${names[0]} and ${names[1]} are typing..."
            else -> "${names[0]} and ${names.size - 1} others are typing..."
        }
    }

    fun resolveChatPreview(chat: ChatRoom, currentUserId: String): ResolvedChatPreview {
        val raw = chat.lastMessageText.trim()
        if (raw.isEmpty()) {
            return ResolvedChatPreview(
                text = "No messages yet",
                isEmptyPlaceholder = true
            )
        }

        // Concise sender label for Group Chats ONLY — 1-on-1 DMs drop redundant "You: " since inline ticks show ownership
        val groupSenderPrefix: String? = if (chat.isGroup) {
            if (chat.lastMessageSenderId == currentUserId) {
                "You:"
            } else {
                chat.participantInfo[chat.lastMessageSenderId]?.displayName
                    ?.substringBefore(" ")
                    ?.takeIf { it.isNotBlank() }
                    ?.let { "$it:" }
            }
        } else {
            null
        }

        // Friendly preview for Truth & Dare Challenge cards dropped into chat
        com.example.truthdare.TruthDareChallengeCodec.previewSummary(raw)?.let { tdSummary ->
            return ResolvedChatPreview(
                text = tdSummary,
                senderPrefix = groupSenderPrefix
            )
        }

        // Detect game invite previews and map to compact styled micro-badges
        val lower = raw.lowercase()
        val badgeKind: ChatPreviewBadgeKind? = when {
            LudoInviteCodec.extractRoomCode(raw) != null ||
                lower.contains("join my ludo") ||
                lower.contains("invited you to ludo") -> ChatPreviewBadgeKind.LUDO
            lower.contains("join my snakes") ||
                lower.contains("snakes & ladders room") ||
                lower.contains("invited you to snakes") -> ChatPreviewBadgeKind.SNAKES
            lower.contains("join my chess") ||
                lower.contains("chess match:") ||
                lower.contains("invited you to chess") -> ChatPreviewBadgeKind.CHESS
            lower.contains("join my dots") ||
                lower.contains("dots & boxes room") ||
                lower.contains("invited you to dots") -> ChatPreviewBadgeKind.DOTS
            lower.contains("join my tic tac toe") ||
                lower.contains("tic tac toe room") ||
                lower.contains("invited you to tic tac toe") -> ChatPreviewBadgeKind.TICTACTOE
            else -> null
        }

        if (badgeKind != null) {
            return ResolvedChatPreview(
                text = "",
                badgeKind = badgeKind,
                senderPrefix = groupSenderPrefix
            )
        }

        val cleanedBody = normalizeSpecialPreviewText(raw, lower)
        val finalPreview = if (groupSenderPrefix != null) {
            "$groupSenderPrefix $cleanedBody"
        } else {
            cleanedBody
        }
        return ResolvedChatPreview(
            text = finalPreview,
            badgeKind = null,
            senderPrefix = null
        )
    }

    private fun normalizeSpecialPreviewText(raw: String, lower: String): String = when {
        lower == "this message was deleted" ||
            lower == "message deleted" ||
            lower == "you deleted this message" ||
            lower.startsWith("🚫") -> "🚫 Message deleted"
        lower == "photo" || lower == "[photo]" || lower == "image" || lower == "[image]" -> "📷 Photo"
        lower.startsWith("photo:") -> "📷 ${raw.substringAfter(":").trim().ifBlank { "Photo" }}"
        lower == "video" || lower == "[video]" -> "🎥 Video"
        lower.startsWith("video:") -> "🎥 ${raw.substringAfter(":").trim().ifBlank { "Video" }}"
        lower == "poll" || lower == "[poll]" -> "📊 Poll"
        lower.startsWith("poll:") -> "📊 ${raw.substringAfter(":").trim().ifBlank { "Poll" }}"
        else -> raw
    }

    fun countEmojiOnlyGraphemesFast(raw: String): Int {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > 48) return 0
        val iterator = BreakIterator.getCharacterInstance()
        iterator.setText(trimmed)
        var start = iterator.first()
        var end = iterator.next()
        var emojiCount = 0
        while (end != BreakIterator.DONE) {
            val cluster = trimmed.substring(start, end)
            if (!cluster.all { it.isWhitespace() }) {
                if (!isEmojiClusterFast(cluster)) return 0
                emojiCount++
                if (emojiCount > 5) return 0
            }
            start = end
            end = iterator.next()
        }
        return emojiCount
    }

    private fun isEmojiClusterFast(cluster: String): Boolean {
        var hasEmojiCore = false
        var i = 0
        while (i < cluster.length) {
            val cp = cluster.codePointAt(i)
            i += Character.charCount(cp)
            val isModifierOrJoiner = cp == 0x200D ||
                cp == 0xFE0F ||
                cp == 0xFE0E ||
                cp == 0x20E3 ||
                cp in 0x1F3FB..0x1F3FF
            if (isModifierOrJoiner) continue
            val isEmojiCp = cp in 0x1F300..0x1FAFF ||
                cp in 0x2600..0x27BF ||
                cp in 0x2300..0x23FF ||
                cp in 0x1F1E6..0x1F1FF ||
                cp == 0x2B50 ||
                cp == 0x2B55 ||
                cp == 0x3030 ||
                cp == 0x303D ||
                cp == 0x3297 ||
                cp == 0x3299 ||
                cp == 0x203C ||
                cp == 0x2049 ||
                cp in 0x2194..0x21AA ||
                cp in 0x2934..0x2935 ||
                cp in 0x2B05..0x2B07
            if (!isEmojiCp) return false
            hasEmojiCore = true
        }
        return hasEmojiCore
    }
}
