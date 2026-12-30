package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ChatMessage
import com.example.data.MessageDeliveryStatus
import com.example.data.MorganChatTheme
import com.example.data.ReactionPreferences
import com.example.ui.theme.buildChatColors

/**
 * Reactions-only long-press overlay delegating strictly to [MessageActionPopup]'s compact
 * emoji reaction strip (tapping `+` opens an inline native system emoji keyboard input
 * right inside the pill — zero custom secondary emoji grid). All non-reaction actions
 * (`Reply`, `Edit`, `Copy`, `Delete`, `Delete for Everyone`, `Info`, `Forward`, `Pin`, `Save`)
 * live in the WhatsApp-style contextual top header bar inside `ConversationPane`.
 */
@Composable
fun MessageContextOverlay(
    target: ChatMessage?,
    currentUserId: String,
    isPinned: Boolean,
    isGroupChat: Boolean = false,
    canEdit: Boolean = false,
    canPin: Boolean = true,
    canSave: Boolean = false,
    canDeleteForEveryone: Boolean = false,
    receiptStatus: MessageDeliveryStatus = MessageDeliveryStatus.SENT,
    seenSummary: String? = null,
    targetBoundsInRoot: Rect? = null,
    onDismiss: () -> Unit,
    onReact: (ChatMessage, String) -> Unit,
    onInfo: (ChatMessage) -> Unit = {},
    onReply: (ChatMessage) -> Unit,
    onForward: (ChatMessage) -> Unit = {},
    onCopy: (ChatMessage) -> Unit,
    onEdit: (ChatMessage) -> Unit,
    onPinToggle: (ChatMessage) -> Unit,
    onSave: (ChatMessage) -> Unit = {},
    onDeleteForMe: (ChatMessage) -> Unit = {},
    onDelete: (ChatMessage) -> Unit,
    chatTheme: MorganChatTheme = MorganChatTheme.NOTHING_LIGHT,
    useRootInsets: Boolean = false,
    onCustomEmojiInputActiveChanged: (Boolean) -> Unit = {}
) {
    val palette = remember(chatTheme) { buildChatColors(chatTheme) }
    val isLight = chatTheme.isLight
    val isNothing = palette.isNothing
    val accentColor = palette.displayAccent

    val retained = remember { mutableStateOf(target) }
    if (target != null) {
        SideEffect { retained.value = target }
    }
    val message = target ?: retained.value
    val isVisible = target != null && message != null

    val quickPrefs by ReactionPreferences.chatEmojis.collectAsStateWithLifecycle()
    val quickEmojis = remember(quickPrefs) {
        if (quickPrefs == ReactionPreferences.DEFAULT_CHAT_EMOJIS) {
            DEFAULT_POPUP_REACTIONS
        } else {
            quickPrefs
        }
    }

    val selectedReactions = remember(message?.id, message?.reactions, currentUserId) {
        if (message == null) emptySet()
        else message.reactions.filterValues { currentUserId in it }.keys
    }

    val isOwn = message?.senderId == currentUserId
    val showReactions = message != null && !message.isDeletedEffective && !message.isSystemMessage

    MessageActionPopup(
        visible = isVisible && showReactions,
        itemKey = message?.id ?: "none",
        targetBoundsInRoot = targetBoundsInRoot,
        isOwn = isOwn,
        isLight = isLight,
        isNothing = isNothing,
        accentColor = accentColor,
        showReactions = showReactions,
        quickEmojis = quickEmojis,
        selectedReactions = selectedReactions,
        onReact = if (message != null) { emoji -> onReact(message, emoji) } else null,
        actions = emptyList(),
        showDeleteSection = false,
        canDeleteForEveryone = false,
        onDeleteForMe = null,
        onDeleteForEveryone = null,
        onDismiss = onDismiss,
        useRootInsets = useRootInsets,
        onCustomEmojiInputActiveChanged = onCustomEmojiInputActiveChanged
    )
}
