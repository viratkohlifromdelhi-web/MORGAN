package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Forward
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.ChatMessage
import com.example.data.MessageDeliveryStatus
import com.example.data.MorganChatTheme
import com.example.data.ReactionPreferences
import com.example.ui.theme.buildChatColors

/**
 * Thin compatibility wrapper delegating chat long-press menus to the compact anchored
 * [MessageActionPopup] (whisper-light `0.14f` / `0.28f` scrim, `44.dp` reaction pill,
 * `196.dp` slim action card — zero radial glow, zero blur, zero duplicated bubble).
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
    chatTheme: MorganChatTheme = MorganChatTheme.NOTHING_LIGHT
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

    val replyLabel = stringResource(R.string.action_reply)
    val editLabel = stringResource(R.string.action_edit)

    val actions = if (message != null && !message.isSystemMessage) {
        val isOwn = message.senderId == currentUserId
        val isDeleted = message.isDeletedEffective
        buildList {
            if (!isDeleted) {
                add(
                    MessagePopupAction(
                        id = "reply",
                        label = replyLabel,
                        icon = Icons.AutoMirrored.Outlined.Reply,
                        testTag = "message_action_reply",
                        isHighlighted = true,
                        onClick = { onReply(message) }
                    )
                )
                val hasCopyable = message.text.isNotBlank() || !message.mediaUrl.isNullOrBlank()
                if (hasCopyable) {
                    add(
                        MessagePopupAction(
                            id = "copy",
                            label = "Copy",
                            icon = Icons.Outlined.ContentCopy,
                            testTag = "message_action_copy",
                            onClick = { onCopy(message) }
                        )
                    )
                }
                add(
                    MessagePopupAction(
                        id = "forward",
                        label = "Forward",
                        icon = Icons.AutoMirrored.Outlined.Forward,
                        testTag = "message_action_forward",
                        onClick = { onForward(message) }
                    )
                )
                if (canEdit) {
                    add(
                        MessagePopupAction(
                            id = "edit",
                            label = editLabel,
                            icon = Icons.Outlined.Edit,
                            testTag = "message_action_edit",
                            trailingBadge = "15m",
                            onClick = { onEdit(message) }
                        )
                    )
                }
                if (canPin) {
                    add(
                        MessagePopupAction(
                            id = "pin",
                            label = if (isPinned) "Unpin" else "Pin",
                            icon = Icons.Outlined.PushPin,
                            testTag = "message_action_pin",
                            isHighlighted = isPinned,
                            onClick = { onPinToggle(message) }
                        )
                    )
                }
                if (canSave) {
                    add(
                        MessagePopupAction(
                            id = "save",
                            label = "Save",
                            icon = Icons.Rounded.Download,
                            testTag = "message_action_save",
                            onClick = { onSave(message) }
                        )
                    )
                }
                if (isOwn || isGroupChat) {
                    val (statusLabel, tickIcon) = when (receiptStatus) {
                        MessageDeliveryStatus.SEEN -> (
                            if (isGroupChat && !seenSummary.isNullOrBlank()) seenSummary else "Read"
                            ) to Icons.Rounded.DoneAll
                        MessageDeliveryStatus.DELIVERED -> (
                            if (isGroupChat && !seenSummary.isNullOrBlank()) seenSummary else "Delivered"
                            ) to Icons.Rounded.DoneAll
                        else -> (seenSummary ?: "Sent") to Icons.Rounded.Done
                    }
                    add(
                        MessagePopupAction(
                            id = "info",
                            label = "Info",
                            icon = Icons.Outlined.Info,
                            testTag = "message_action_info",
                            trailingBadge = statusLabel,
                            trailingIcon = tickIcon,
                            onClick = { onInfo(message) }
                        )
                    )
                }
            }
        }
    } else {
        emptyList()
    }

    val selectedReactions = remember(message?.id, message?.reactions, currentUserId) {
        if (message == null) emptySet()
        else message.reactions.filterValues { currentUserId in it }.keys
    }

    val isOwn = message?.senderId == currentUserId
    val showReactions = message != null && !message.isDeletedEffective && !message.isSystemMessage
    val showDelete = message != null && !message.isSystemMessage

    MessageActionPopup(
        visible = isVisible,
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
        actions = actions,
        showDeleteSection = showDelete,
        canDeleteForEveryone = message != null && !message.isDeletedEffective && canDeleteForEveryone,
        deleteForEveryoneLabel = if (isOwn) "Delete for Everyone" else "Delete (Admin)",
        onDeleteForMe = if (message != null) { { onDeleteForMe(message) } } else null,
        onDeleteForEveryone = if (message != null && canDeleteForEveryone) { { onDelete(message) } } else null,
        onDismiss = onDismiss
    )
}
