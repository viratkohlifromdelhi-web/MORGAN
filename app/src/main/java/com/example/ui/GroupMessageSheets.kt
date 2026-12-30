package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.outlined.Edit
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ChatMessage
import com.example.data.ChatRoom
import com.example.data.ChatSchemaConstants
import com.example.data.FeedbackManager
import com.example.data.MessageDeliveryStatus
import com.example.data.MessageType
import com.example.data.PollData
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.components.MorganTonalCard
import com.example.ui.components.MorganTonalTextField
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.GeistSansFontFamily
import com.example.ui.theme.MorganOverlayColors
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.MorganThemeDefaults
import com.example.ui.theme.NothingDarkTokens
import com.example.ui.theme.NothingLightTokens
import com.example.ui.theme.withTabularDigits
import kotlin.math.roundToInt

private data class ReceiptRowItem(
    val uid: String,
    val displayName: String,
    val username: String,
    val photoUrl: String,
    val readTsMs: Long = 0L,
    val deliveredTsMs: Long = 0L
) {
    val primaryTsMs: Long get() = if (readTsMs > 0L) readTsMs else deliveredTsMs
}

/**
 * Hardware-crafted "Message Info" bottom sheet:
 * - Mini chat-stage preview card showing the real styled bubble + live ticks.
 * - Dedicated 1-on-1 DM stepped receipt timeline (`Sent` -> `Delivered` -> `Seen`, plus `Edited`)
 *   with horizontal dot-matrix/pill status ticks and `GeistMono` `tnum` timestamps.
 * - Group Chat 3-chip summary bar (`Read · N`, `Delivered · M`, `Waiting · K`) + member cards.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageInfoSheet(
    message: ChatMessage,
    chat: ChatRoom,
    currentUserId: String,
    onDismiss: () -> Unit
) {
    val chatColors = MorganThemeDefaults.chatColors
    val baseOverlay = MorganThemeDefaults.overlayColors
    val isLight = !MorganTheme.colors.isDark
    val isNothing = chatColors.isNothing
    val overlay = remember(baseOverlay, isLight, isNothing) {
        when {
            isNothing && isLight -> baseOverlay.copy(
                scrim = Color.Black.copy(alpha = 0.14f),
                base = Color(0xFFF9F9F6),
                sheetBase = Color(0xFFF9F9F6),
                elevated = NothingLightTokens.surfaceCard,
                stageRecessed = NothingLightTokens.bgBase,
                hairline = NothingLightTokens.hairline,
                insetDivider = NothingLightTokens.hairline.copy(alpha = 0.72f),
                pillSurface = NothingLightTokens.surfaceLow,
                accent = Color(0xFFD71921),
                textPrimary = NothingLightTokens.inkPrimary,
                textSecondary = NothingLightTokens.inkSecondary,
                railPending = NothingLightTokens.hairline,
                destructive = Color(0xFFD71921)
            )
            isNothing && !isLight -> baseOverlay.copy(
                scrim = Color.Black.copy(alpha = 0.28f),
                base = Color(0xFF0C0C0F),
                sheetBase = Color(0xFF0C0C0F),
                elevated = Color(0xFF141418),
                stageRecessed = Color(0xFF0A0A0D),
                hairline = Color(0xFF2A2A32),
                insetDivider = Color(0xFF24242C),
                pillSurface = Color(0xFF1E1E24),
                accent = Color(0xFFFF453A),
                textPrimary = NothingDarkTokens.inkPrimary,
                textSecondary = Color(0xFFB4B4BE),
                railPending = Color(0xFF2A2A32),
                destructive = Color(0xFFFF453A)
            )
            else -> baseOverlay.copy(
                scrim = Color.Black.copy(alpha = if (isLight) 0.14f else 0.28f)
            )
        }
    }
    val sentAccent = if (isLight) Color(0xFF1D4ED8) else Color(0xFF60A5FA)
    val deliveredAccent = if (isLight) Color(0xFF0E9F6E) else Color(0xFF34D399)
    val seenAccent = if (isLight) Color(0xFFD71921) else Color(0xFFFF453A)
    val readAccent = if (isNothing) seenAccent else overlay.accent
    val isOwn = message.senderId == currentUserId

    val otherUids = remember(chat.participantIds, message.senderId) {
        chat.participantIds
            .distinct()
            .filter { it.isNotBlank() && it != message.senderId }
    }

    val sentTimestampMs = remember(message.serverTimestampMs, message.createdAt) {
        message.serverTimestampMs.takeIf { it > 0L } ?: (message.createdAt?.toDate()?.time ?: 0L)
    }

    val receiptStatus = remember(message, chat.readCursors, chat.deliveryCursors, chat.participantIds, currentUserId) {
        if (isOwn && !message.isSystemMessage) {
            chat.resolveOutgoingTickState(msg = message, myUid = currentUserId)
        } else {
            MessageDeliveryStatus.SENT
        }
    }

    val allRecipients = remember(
        otherUids,
        message.readBy,
        message.deliveredTo,
        message.deliveredAt,
        message.readAt,
        message.status,
        message.serverTimestampMs,
        chat.readCursors,
        chat.deliveryCursors,
        chat.participantInfo
    ) {
        val msgTs = message.serverTimestampMs
        otherUids.map { uid ->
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
            val legacyReadTs = if (!chat.isGroup && (message.status.equals("read", ignoreCase = true) || message.status.equals("seen", ignoreCase = true))) {
                message.readAt ?: 0L
            } else {
                0L
            }
            val effectiveReadTs = listOf(directReadTs, cursorReadTs, legacyReadTs).firstOrNull { it > 0L } ?: 0L

            val directDelTs = message.deliveredTo[uid] ?: 0L
            val cursorDelTs = if (msgTs > 0L && (chat.deliveryCursors[uid] ?: 0L) >= msgTs) {
                chat.deliveryCursors[uid] ?: 0L
            } else {
                0L
            }
            val legacyDelTs = if (!chat.isGroup && (message.status.equals("delivered", ignoreCase = true) || effectiveReadTs > 0L)) {
                message.deliveredAt ?: 0L
            } else {
                0L
            }
            val effectiveDelTs = listOf(directDelTs, cursorDelTs, legacyDelTs, effectiveReadTs).firstOrNull { it > 0L } ?: 0L

            ReceiptRowItem(
                uid = uid,
                displayName = name,
                username = username,
                photoUrl = photoUrl,
                readTsMs = effectiveReadTs,
                deliveredTsMs = effectiveDelTs
            )
        }
    }

    val readItems = remember(allRecipients) {
        allRecipients.filter { it.readTsMs > 0L }.sortedByDescending { it.readTsMs }
    }
    val deliveredItems = remember(allRecipients) {
        allRecipients.filter { it.readTsMs == 0L && it.deliveredTsMs > 0L }.sortedByDescending { it.deliveredTsMs }
    }
    val waitingItems = remember(allRecipients) {
        allRecipients.filter { it.readTsMs == 0L && it.deliveredTsMs == 0L }.sortedBy { it.displayName.lowercase() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = overlay.sheetBase,
        scrimColor = overlay.scrim,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(overlay.hairline)
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 22.dp)
                .testTag("message_info_sheet")
        ) {
            // 1. Editorial Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MESSAGE STATUS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp
                        ).withTabularDigits(),
                        color = overlay.textSecondary
                    )
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                        text = "Message Info",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = GeistSansFontFamily,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.2).sp
                        ),
                        color = overlay.textPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val sentFormatted = ChatSchemaConstants.formatReceiptTimestamp(sentTimestampMs)
                    Text(
                        text = if (sentFormatted.isNotBlank()) "Sent $sentFormatted" else "Sent just now",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontSize = 11.5.sp
                        ).withTabularDigits(),
                        color = overlay.textSecondary
                    )
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(overlay.elevated)
                        .border(1.dp, overlay.hairline, CircleShape)
                        .clickable {
                            FeedbackManager.playUiTap()
                            onDismiss()
                        }
                        .testTag("message_info_close_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = overlay.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 2. Mini Chat-Stage Preview Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = overlay.stageRecessed,
                border = BorderStroke(1.dp, overlay.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    contentAlignment = if (isOwn) Alignment.CenterEnd else Alignment.CenterStart
                ) {
                    val bubbleShape = RoundedCornerShape(18.dp)
                    val bubbleTextColor = if (isOwn) chatColors.onOutgoingBubble else chatColors.onIncomingBubble
                    val bubbleTimeColor = if (isOwn) chatColors.outgoingTimestamp else chatColors.incomingTimestamp
                    val mediaThumb = remember(message.id, message.mediaItems, message.mediaUrls, message.mediaUrl) {
                        if (message.messageType == MessageType.IMAGE || message.messageType == MessageType.VIDEO) {
                            message.resolvedMediaItems().firstOrNull()?.let { it.thumbnailUrl.ifBlank { it.url } }
                        } else {
                            null
                        }
                    }

                    Box(
                        modifier = Modifier
                            .widthIn(min = 68.dp, max = 270.dp)
                            .defaultMinSize(minHeight = 38.dp)
                            .clip(bubbleShape)
                            .then(
                                if (isOwn) {
                                    Modifier.background(chatColors.outgoingBubbleBrush, shape = bubbleShape)
                                } else {
                                    Modifier
                                        .background(chatColors.incomingBubble, shape = bubbleShape)
                                        .border(0.75.dp, overlay.hairline, bubbleShape)
                                }
                            )
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Column(
                            horizontalAlignment = if (isOwn) Alignment.End else Alignment.Start,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (!mediaThumb.isNullOrBlank() && !message.isDeletedEffective) {
                                AsyncImage(
                                    model = mediaThumb,
                                    contentDescription = "Media preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(width = 148.dp, height = 98.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            }
                            val snippet = message.previewSnippet()
                            val inlineStamp = mediaThumb.isNullOrBlank() && snippet.length <= 24 && !snippet.contains('\n')
                            if (inlineStamp) {
                                Row(
                                    verticalAlignment = Alignment.Bottom,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = snippet,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = chatColors.bubbleFontFamily,
                                            fontSize = 15.sp,
                                            lineHeight = 20.sp
                                        ),
                                        color = bubbleTextColor,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    InfoStageMetaStamp(
                                        message = message,
                                        isOwn = isOwn,
                                        receiptStatus = receiptStatus,
                                        timeColor = bubbleTimeColor
                                    )
                                }
                            } else {
                                if (snippet.isNotBlank() && (mediaThumb.isNullOrBlank() || message.text.isNotBlank())) {
                                    Text(
                                        text = snippet,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = chatColors.bubbleFontFamily,
                                            fontSize = 14.5.sp,
                                            lineHeight = 20.sp
                                        ),
                                        color = bubbleTextColor,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                InfoStageMetaStamp(
                                    message = message,
                                    isOwn = isOwn,
                                    receiptStatus = receiptStatus,
                                    timeColor = bubbleTimeColor,
                                    modifier = Modifier.align(Alignment.End)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (!chat.isGroup) {
                val recipient = allRecipients.firstOrNull()
                DirectMessageReceiptTimelineCard(
                    recipient = recipient,
                    message = message,
                    sentTimestampMs = sentTimestampMs,
                    receiptStatus = receiptStatus,
                    sentAccent = sentAccent,
                    deliveredAccent = deliveredAccent,
                    seenAccent = readAccent,
                    overlay = overlay
                )
            } else {
                // Group Chat 3-Chip Summary Bar with subtle status dots & GeistMono counts
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GroupReceiptSummaryChip(
                        label = "Read",
                        count = readItems.size,
                        highlighted = readItems.isNotEmpty(),
                        accent = deliveredAccent,
                        overlay = overlay,
                        modifier = Modifier.weight(1f)
                    )
                    GroupReceiptSummaryChip(
                        label = "Delivered",
                        count = deliveredItems.size,
                        highlighted = deliveredItems.isNotEmpty(),
                        accent = sentAccent,
                        overlay = overlay,
                        modifier = Modifier.weight(1f)
                    )
                    GroupReceiptSummaryChip(
                        label = "Waiting",
                        count = waitingItems.size,
                        highlighted = waitingItems.isNotEmpty(),
                        accent = seenAccent,
                        overlay = overlay,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (readItems.isNotEmpty()) {
                        androidx.compose.runtime.key("group_section_read") {
                            GroupReceiptSectionCard(
                                title = "Read by",
                                count = readItems.size,
                                icon = Icons.Rounded.DoneAll,
                                iconTint = deliveredAccent,
                                items = readItems,
                                overlay = overlay
                            )
                        }
                    }

                    if (deliveredItems.isNotEmpty()) {
                        androidx.compose.runtime.key("group_section_delivered") {
                            GroupReceiptSectionCard(
                                title = "Delivered to",
                                count = deliveredItems.size,
                                icon = Icons.Rounded.DoneAll,
                                iconTint = sentAccent,
                                items = deliveredItems,
                                overlay = overlay
                            )
                        }
                    }

                    if (waitingItems.isNotEmpty()) {
                        androidx.compose.runtime.key("group_section_waiting") {
                            GroupReceiptSectionCard(
                                title = "Waiting",
                                count = waitingItems.size,
                                icon = Icons.Rounded.Schedule,
                                iconTint = seenAccent.copy(alpha = 0.85f),
                                items = waitingItems,
                                fallbackTimeLabel = "Pending",
                                overlay = overlay
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoStageMetaStamp(
    message: ChatMessage,
    isOwn: Boolean,
    receiptStatus: MessageDeliveryStatus,
    timeColor: Color,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (message.isEditedEffective && !message.isDeletedEffective) {
            Text(
                text = stringResource(R.string.chats_edited_tag),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = GeistSansFontFamily,
                    fontSize = 9.5.sp,
                    fontStyle = FontStyle.Italic
                ),
                color = timeColor.copy(alpha = 0.85f)
            )
        }
        Text(
            text = ChatSchemaConstants.formatMessageTime(message.createdAt),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = GeistMonoFontFamily,
                fontSize = 10.sp
            ).withTabularDigits(),
            color = timeColor.copy(alpha = 0.82f),
            maxLines = 1
        )
        if (isOwn && !message.isDeletedEffective) {
            val (icon, tint) = when (receiptStatus) {
                MessageDeliveryStatus.SEEN -> Icons.Rounded.DoneAll to chatColors.outgoingReadTick
                MessageDeliveryStatus.DELIVERED -> Icons.Rounded.DoneAll to timeColor.copy(alpha = 0.90f)
                else -> Icons.Rounded.Done to timeColor.copy(alpha = 0.78f)
            }
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(13.5.dp)
            )
        }
    }
}

@Composable
private fun DirectMessageReceiptTimelineCard(
    recipient: ReceiptRowItem?,
    message: ChatMessage,
    sentTimestampMs: Long,
    receiptStatus: MessageDeliveryStatus,
    sentAccent: Color,
    deliveredAccent: Color,
    seenAccent: Color,
    overlay: MorganOverlayColors
) {
    val isRead = (recipient?.readTsMs ?: 0L) > 0L || receiptStatus == MessageDeliveryStatus.SEEN
    val isDelivered = isRead || (recipient?.deliveredTsMs ?: 0L) > 0L || receiptStatus == MessageDeliveryStatus.DELIVERED
    val statusBadgeText = when {
        isRead -> "SEEN"
        isDelivered -> "DELIVERED"
        else -> "SENT"
    }
    val statusBadgeColor = when {
        isRead -> seenAccent
        isDelivered -> deliveredAccent
        else -> sentAccent
    }
    val editedTs = message.editedAt ?: 0L
    val showEditedStep = message.isEditedEffective && editedTs > 0L

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = overlay.elevated,
        border = BorderStroke(1.dp, overlay.hairline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dm_receipt_timeline_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top Recipient Row
            if (recipient != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MorganSquircleAvatar(
                        name = recipient.displayName,
                        photoUrl = recipient.photoUrl,
                        size = 36.dp,
                        seed = recipient.uid
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = recipient.displayName,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = GeistSansFontFamily,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = overlay.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (recipient.username.isNotBlank()) {
                            Text(
                                text = "@${recipient.username}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = GeistMonoFontFamily,
                                    fontSize = 11.sp
                                ),
                                color = overlay.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = statusBadgeColor.copy(alpha = 0.13f),
                        border = BorderStroke(0.75.dp, statusBadgeColor.copy(alpha = 0.36f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(statusBadgeColor)
                            )
                            Text(
                                text = statusBadgeText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = GeistMonoFontFamily,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.4.sp
                                ).withTabularDigits(),
                                color = statusBadgeColor
                            )
                        }
                    }
                }
                HorizontalDivider(
                    thickness = 0.75.dp,
                    color = overlay.insetDivider,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            // Horizontal Stepped Hardware Progress Rail (Sent -> Delivered -> Seen)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HardwareStepBadge(
                    label = "SENT",
                    completed = true,
                    accent = sentAccent,
                    overlay = overlay
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp)
                        .height(2.dp)
                        .clip(CircleShape)
                        .background(if (isDelivered) deliveredAccent.copy(alpha = 0.78f) else overlay.railPending)
                )
                HardwareStepBadge(
                    label = "DELIVERED",
                    completed = isDelivered,
                    accent = deliveredAccent,
                    overlay = overlay
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp)
                        .height(2.dp)
                        .clip(CircleShape)
                        .background(if (isRead) seenAccent.copy(alpha = 0.85f) else overlay.railPending)
                )
                HardwareStepBadge(
                    label = "SEEN",
                    completed = isRead,
                    accent = seenAccent,
                    overlay = overlay
                )
            }

            HorizontalDivider(
                thickness = 0.5.dp,
                color = overlay.insetDivider,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            // Stepped Vertical Milestone Timeline (Sent -> Delivered -> Seen / Read, plus optional Edited)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                val readTimeStr = recipient?.readTsMs?.takeIf { it > 0L }?.let {
                    ChatSchemaConstants.formatReceiptTimestamp(it)
                }
                val deliveredTimeStr = recipient?.deliveredTsMs?.takeIf { it > 0L }?.let {
                    ChatSchemaConstants.formatReceiptTimestamp(it)
                }
                val sentTimeStr = ChatSchemaConstants.formatReceiptTimestamp(sentTimestampMs)
                    .ifBlank { ChatSchemaConstants.formatMessageTime(message.createdAt) }

                TimelineMilestoneRow(
                    title = "Sent",
                    timestamp = sentTimeStr.ifBlank { "Sent" },
                    icon = Icons.Rounded.Done,
                    completed = true,
                    accent = sentAccent,
                    railColorBelow = if (isDelivered) deliveredAccent.copy(alpha = 0.65f) else overlay.railPending,
                    showRailBelow = true,
                    overlay = overlay
                )

                TimelineMilestoneRow(
                    title = "Delivered",
                    timestamp = if (isDelivered) (deliveredTimeStr ?: "Delivered") else "Pending",
                    icon = Icons.Rounded.DoneAll,
                    completed = isDelivered,
                    accent = deliveredAccent,
                    railColorBelow = if (isRead) seenAccent.copy(alpha = 0.72f) else overlay.railPending,
                    showRailBelow = true,
                    overlay = overlay
                )

                TimelineMilestoneRow(
                    title = "Read",
                    timestamp = if (isRead) (readTimeStr ?: "Seen") else "Not read yet",
                    icon = Icons.Rounded.DoneAll,
                    completed = isRead,
                    accent = seenAccent,
                    railColorBelow = overlay.railPending,
                    showRailBelow = showEditedStep,
                    overlay = overlay
                )

                if (showEditedStep) {
                    TimelineMilestoneRow(
                        title = "Edited",
                        timestamp = ChatSchemaConstants.formatReceiptTimestamp(editedTs).ifBlank { "Edited" },
                        icon = Icons.Outlined.Edit,
                        completed = true,
                        accent = overlay.accent,
                        railColorBelow = Color.Transparent,
                        showRailBelow = false,
                        overlay = overlay
                    )
                }
            }
        }
    }
}

@Composable
private fun HardwareStepBadge(
    label: String,
    completed: Boolean,
    accent: Color,
    overlay: MorganOverlayColors
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (completed) accent.copy(alpha = 0.12f) else overlay.pillSurface,
        border = BorderStroke(
            0.75.dp,
            if (completed) accent.copy(alpha = 0.42f) else overlay.hairline
        )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(if (completed) accent else overlay.textSecondary.copy(alpha = 0.40f))
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = GeistMonoFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.4.sp
                ).withTabularDigits(),
                color = if (completed) accent else overlay.textSecondary.copy(alpha = 0.72f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TimelineMilestoneRow(
    title: String,
    timestamp: String,
    icon: ImageVector,
    completed: Boolean,
    accent: Color,
    railColorBelow: Color,
    showRailBelow: Boolean,
    overlay: MorganOverlayColors
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(26.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (completed) accent.copy(alpha = 0.14f) else overlay.pillSurface)
                    .border(
                        0.75.dp,
                        if (completed) accent.copy(alpha = 0.36f) else overlay.hairline,
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (completed) accent else overlay.textSecondary.copy(alpha = 0.55f),
                    modifier = Modifier.size(13.5.dp)
                )
            }
            if (showRailBelow) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(22.dp)
                        .background(railColorBelow)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Row(
            modifier = Modifier
                .weight(1f)
                .padding(top = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = GeistSansFontFamily,
                    fontSize = 14.sp,
                    fontWeight = if (completed) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (completed) overlay.textPrimary else overlay.textSecondary
            )
            Text(
                text = timestamp,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = GeistMonoFontFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Normal
                ).withTabularDigits(),
                color = if (completed) overlay.textSecondary else overlay.textSecondary.copy(alpha = 0.65f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun GroupReceiptSummaryChip(
    label: String,
    count: Int,
    highlighted: Boolean,
    accent: Color,
    overlay: MorganOverlayColors,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) accent.copy(alpha = 0.11f) else overlay.elevated,
        border = BorderStroke(
            width = 1.dp,
            color = if (highlighted) accent.copy(alpha = 0.34f) else overlay.hairline
        ),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(if (highlighted) accent else overlay.textSecondary.copy(alpha = 0.40f))
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = "$label · $count",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = GeistMonoFontFamily,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold
                ).withTabularDigits(),
                color = if (highlighted) accent else overlay.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GroupReceiptSectionCard(
    title: String,
    count: Int,
    icon: ImageVector,
    iconTint: Color,
    items: List<ReceiptRowItem>,
    overlay: MorganOverlayColors,
    fallbackTimeLabel: String = ""
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = overlay.elevated,
        border = BorderStroke(1.dp, overlay.hairline),
        modifier = Modifier.fillMaxWidth()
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
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(iconTint.copy(alpha = 0.13f))
                        .border(0.75.dp, iconTint.copy(alpha = 0.30f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(13.5.dp)
                    )
                }
                Text(
                    text = "$title · $count",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = GeistMonoFontFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.3.sp
                    ).withTabularDigits(),
                    color = overlay.textPrimary
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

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
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = GeistSansFontFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = overlay.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (row.username.isNotBlank()) {
                            Text(
                                text = "@${row.username}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = GeistMonoFontFamily,
                                    fontSize = 10.5.sp
                                ),
                                color = overlay.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    val tsText = ChatSchemaConstants.formatReceiptTimestamp(row.primaryTsMs)
                        .ifBlank { fallbackTimeLabel }
                    if (tsText.isNotBlank()) {
                        Text(
                            text = tsText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontSize = 11.sp
                            ).withTabularDigits(),
                            color = overlay.textSecondary,
                            maxLines = 1
                        )
                    }
                }
                if (idx < items.lastIndex) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = overlay.insetDivider,
                        modifier = Modifier.padding(start = 60.dp, end = 14.dp)
                    )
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
                        .weight(1f, fill = false),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(availableChats, key = { "fwd_${it.id}" }, contentType = { "forward_chat_row" }) { targetChat ->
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
        shape = RoundedCornerShape(24.dp),
        containerColor = colors.surface,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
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
                item(key = "poll_question_header", contentType = "poll_header") {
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

                items(poll.options, key = { "votes_${it.id}" }, contentType = { "poll_option_row" }) { option ->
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
