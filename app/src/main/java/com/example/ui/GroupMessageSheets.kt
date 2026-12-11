package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ChatMessage
import com.example.data.ChatRoom
import com.example.data.ChatSchemaConstants
import com.example.data.FeedbackManager
import com.example.data.PollData
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.components.MorganTonalCard
import com.example.ui.components.MorganTonalTextField
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.withTabularDigits
import kotlin.math.roundToInt

private data class ReceiptRowItem(
    val uid: String,
    val displayName: String,
    val username: String,
    val photoUrl: String,
    val timestampMs: Long
)

/**
 * WhatsApp-grade "Message Info" ("Who Read" / "Delivered to" / "Remaining") bottom sheet.
 * Cross-checks per-message `readBy` / `deliveredTo` maps and room-level cursors so exact timestamps
 * and delivery status are always accurate for both direct messages and group chats.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageInfoSheet(
    message: ChatMessage,
    chat: ChatRoom,
    currentUserId: String,
    onDismiss: () -> Unit
) {
    val colors = MorganTheme.colors
    val otherUids = remember(chat.participantIds, message.senderId) {
        chat.participantIds
            .distinct()
            .filter { it.isNotBlank() && it != message.senderId }
    }

    val (readItems, deliveredItems, remainingItems) = remember(
        otherUids,
        message.readBy,
        message.deliveredTo,
        message.serverTimestampMs,
        chat.readCursors,
        chat.deliveryCursors,
        chat.participantInfo
    ) {
        val msgTs = message.serverTimestampMs
        val readList = mutableListOf<ReceiptRowItem>()
        val deliveredList = mutableListOf<ReceiptRowItem>()
        val remainingList = mutableListOf<ReceiptRowItem>()

        otherUids.forEach { uid ->
            val info = chat.participantInfo[uid]
            val name = info?.displayName?.takeIf { it.isNotBlank() }
                ?: info?.username?.takeIf { it.isNotBlank() }
                ?: "Member"
            val username = info?.username.orEmpty()
            val photoUrl = info?.photoURL.orEmpty()

            val directReadTs = message.readBy[uid] ?: 0L
            val cursorReadTs = if (msgTs > 0L && (chat.readCursors[uid] ?: 0L) >= msgTs) {
                chat.readCursors[uid] ?: 0L
            } else {
                0L
            }
            val effectiveReadTs = when {
                directReadTs > 0L -> directReadTs
                cursorReadTs > 0L -> cursorReadTs
                else -> 0L
            }

            if (effectiveReadTs > 0L) {
                readList += ReceiptRowItem(uid, name, username, photoUrl, effectiveReadTs)
            } else {
                val directDelTs = message.deliveredTo[uid] ?: 0L
                val cursorDelTs = if (msgTs > 0L && (chat.deliveryCursors[uid] ?: 0L) >= msgTs) {
                    chat.deliveryCursors[uid] ?: 0L
                } else {
                    0L
                }
                val effectiveDelTs = when {
                    directDelTs > 0L -> directDelTs
                    cursorDelTs > 0L -> cursorDelTs
                    else -> 0L
                }
                if (effectiveDelTs > 0L) {
                    deliveredList += ReceiptRowItem(uid, name, username, photoUrl, effectiveDelTs)
                } else {
                    remainingList += ReceiptRowItem(uid, name, username, photoUrl, 0L)
                }
            }
        }
        Triple(
            readList.sortedByDescending { it.timestampMs },
            deliveredList.sortedByDescending { it.timestampMs },
            remainingList.sortedBy { it.displayName.lowercase() }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 22.dp)
                .testTag("message_info_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Message Info",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Sent ${ChatSchemaConstants.formatReceiptTimestamp(message.serverTimestampMs.takeIf { it > 0L } ?: (message.createdAt?.toDate()?.time ?: 0L))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = colors.textSecondary)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Compact message preview
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceElevated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = if (message.senderId == currentUserId) "You" else message.senderName.ifBlank { "Member" },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.primary
                    )
                    Text(
                        text = message.previewSnippet(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Read by section
                item(key = "section_read") {
                    ReceiptSectionCard(
                        title = "Read by (${readItems.size})",
                        icon = Icons.Rounded.DoneAll,
                        iconTint = Color(0xFFFFD87D),
                        emptyText = "No one has read this message yet.",
                        items = readItems
                    )
                }

                // Delivered to section
                item(key = "section_delivered") {
                    ReceiptSectionCard(
                        title = "Delivered to (${deliveredItems.size})",
                        icon = Icons.Rounded.DoneAll,
                        iconTint = colors.textSecondary,
                        emptyText = if (readItems.size == otherUids.size && otherUids.isNotEmpty()) {
                            "Everyone has already read this message."
                        } else {
                            "No pending delivered receipts."
                        },
                        items = deliveredItems
                    )
                }

                // Remaining section
                if (remainingItems.isNotEmpty()) {
                    item(key = "section_remaining") {
                        ReceiptSectionCard(
                            title = "Remaining (${remainingItems.size})",
                            icon = Icons.Rounded.Schedule,
                            iconTint = colors.textSecondary.copy(alpha = 0.72f),
                            emptyText = "",
                            items = remainingItems,
                            fallbackTimeLabel = "Not delivered yet"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiptSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    emptyText: String,
    items: List<ReceiptRowItem>,
    fallbackTimeLabel: String = ""
) {
    val colors = MorganTheme.colors
    MorganTonalCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = colors.surfaceElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (items.isEmpty()) {
                if (emptyText.isNotBlank()) {
                    Text(
                        text = emptyText,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                }
            } else {
                items.forEachIndexed { idx, row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MorganSquircleAvatar(
                            name = row.displayName,
                            photoUrl = row.photoUrl,
                            size = 36.dp,
                            seed = row.uid
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = row.displayName,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val tsText = ChatSchemaConstants.formatReceiptTimestamp(row.timestampMs)
                                .ifBlank { fallbackTimeLabel }
                            if (tsText.isNotBlank()) {
                                Text(
                                    text = tsText,
                                    style = MaterialTheme.typography.labelSmall.withTabularDigits(),
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                    if (idx < items.lastIndex) {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = colors.hairline,
                            modifier = Modifier.padding(start = 60.dp, end = 14.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Forward Message bottom sheet over cached chats (DMs & Groups).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForwardMessageSheet(
    sourceMessage: ChatMessage,
    chats: List<ChatRoom>,
    currentUserId: String,
    isSuperAdmin: Boolean,
    onSelectChat: (ChatRoom) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MorganTheme.colors
    var query by remember { mutableStateOf("") }

    val availableChats = remember(chats, query, currentUserId) {
        val q = query.trim().lowercase()
        chats
            .filter { !it.deletedForEveryone && !it.isDemoChat }
            .filter { chat ->
                if (q.isEmpty()) true
                else chat.displayTitle(currentUserId).lowercase().contains(q)
            }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(bottom = 18.dp)
                .testTag("forward_message_sheet")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Forward,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Forward to…",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = colors.textSecondary)
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceElevated,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text(
                    text = sourceMessage.previewSnippet(),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            MorganTonalTextField(
                value = query,
                onValueChange = { query = it.take(40) },
                placeholder = "Search chats and groups",
                leadingIcon = Icons.Rounded.Search,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            if (availableChats.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No matching conversations",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(availableChats, key = { "fwd_${it.id}" }) { targetChat ->
                        val canSend = targetChat.canSendMessages(currentUserId, isSuperAdmin)
                        val title = targetChat.displayTitle(currentUserId)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(if (canSend) 1f else 0.5f)
                                .clickable(enabled = canSend) {
                                    FeedbackManager.playUiTap()
                                    onSelectChat(targetChat)
                                    onDismiss()
                                }
                                .padding(horizontal = 18.dp, vertical = 10.dp)
                                .testTag("forward_target_${targetChat.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            MorganSquircleAvatar(
                                name = title,
                                photoUrl = targetChat.displayPhotoUrl(currentUserId),
                                size = 44.dp,
                                seed = targetChat.id,
                                isGroup = targetChat.isGroup
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        !canSend -> "Only admins can send messages"
                                        targetChat.isGroup -> "${targetChat.participantIds.size} members"
                                        else -> targetChat.displayHandle(currentUserId).ifBlank { "Direct chat" }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!canSend) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "Locked",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Surface(
                                    shape = CircleShape,
                                    color = colors.primaryContainer
                                ) {
                                    Text(
                                        text = "Send",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = colors.primary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Poll Votes Breakdown Dialog showing voters for each option.
 */
@Composable
fun PollVotesDialog(
    poll: PollData,
    chat: ChatRoom,
    currentUserId: String,
    onDismiss: () -> Unit
) {
    val colors = MorganTheme.colors
    val totalVotes = poll.totalVotes

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Poll,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Poll Votes",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "poll_question_header") {
                    Text(
                        text = poll.question,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary
                    )
                    Text(
                        text = "$totalVotes total vote${if (totalVotes == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }

                items(poll.options, key = { "votes_${it.id}" }) { option ->
                    val pct = if (totalVotes > 0) ((option.votes.size.toFloat() / totalVotes) * 100f).roundToInt() else 0
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceElevated,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = option.text,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${option.votes.size} ($pct%)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold).withTabularDigits(),
                                    color = colors.primary
                                )
                            }
                            if (option.votes.isEmpty()) {
                                Text(
                                    text = "No votes yet",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            } else {
                                option.votes.forEach { voterUid ->
                                    val info = chat.participantInfo[voterUid]
                                    val label = if (voterUid == currentUserId) {
                                        "You"
                                    } else {
                                        info?.displayName?.takeIf { it.isNotBlank() }
                                            ?: info?.username?.takeIf { it.isNotBlank() }
                                            ?: "Member"
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        MorganSquircleAvatar(
                                            name = label,
                                            photoUrl = info?.photoURL.orEmpty(),
                                            size = 24.dp,
                                            seed = voterUid
                                        )
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = colors.primary, fontWeight = FontWeight.Bold)
            }
        }
    )
}
