package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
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
import com.example.data.ChatSchemaConstants
import com.example.data.FeedbackManager
import com.example.data.MessageDeliveryStatus
import com.example.data.MessageType
import com.example.ui.theme.MorganThemeDefaults
import com.example.ui.theme.withTabularDigits
import kotlinx.coroutines.delay

private val QUICK_EMOJIS = listOf("❤️", "😂", "🔥", "😮", "😢", "🙏")
private val MORE_EMOJIS = listOf("👍", "🎉", "💯", "😍", "🤯", "👏", "🤝", "👀")

@Composable
fun MessageContextOverlay(
    target: ChatMessage?,
    currentUserId: String,
    isPinned: Boolean,
    isGroupChat: Boolean = false,
    canEdit: Boolean = false,
    canPin: Boolean = true,
    canDeleteForEveryone: Boolean = false,
    receiptStatus: MessageDeliveryStatus = MessageDeliveryStatus.SENT,
    seenSummary: String? = null,
    onDismiss: () -> Unit,
    onReact: (ChatMessage, String) -> Unit,
    onInfo: (ChatMessage) -> Unit = {},
    onReply: (ChatMessage) -> Unit,
    onForward: (ChatMessage) -> Unit = {},
    onCopy: (ChatMessage) -> Unit,
    onEdit: (ChatMessage) -> Unit,
    onPinToggle: (ChatMessage) -> Unit,
    onDeleteForMe: (ChatMessage) -> Unit = {},
    onDelete: (ChatMessage) -> Unit
) {
    val chatColors = MorganThemeDefaults.chatColors
    val overlay = MorganThemeDefaults.overlayColors

    if (target != null) {
        BackHandler(onBack = onDismiss)
    }

    AnimatedVisibility(
        visible = target != null,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(120))
    ) {
        val message = target ?: return@AnimatedVisibility
        val isOwn = message.senderId == currentUserId
        val isDeleted = message.isDeletedEffective

        var showMoreEmojis by remember(message.id) { mutableStateOf(false) }
        var deleteExpanded by remember(message.id) { mutableStateOf(false) }

        val bubbleScale = remember(message.id) { Animatable(0.94f) }
        LaunchedEffect(message.id) {
            bubbleScale.snapTo(0.94f)
            bubbleScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = 460f
                )
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(overlay.scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            contentAlignment = if (isOwn) Alignment.CenterEnd else Alignment.CenterStart
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                horizontalAlignment = if (isOwn) Alignment.End else Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. Floating Obsidian-Glass Reaction Capsule
                if (!isDeleted && !message.isSystemMessage) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = overlay.base,
                        shadowElevation = 12.dp,
                        border = BorderStroke(1.dp, overlay.hairline),
                        modifier = Modifier.testTag("reaction_pill_bar")
                    ) {
                        Row(
                            modifier = Modifier
                                .height(50.dp)
                                .padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            QUICK_EMOJIS.forEachIndexed { idx, emoji ->
                                val userReacted = message.reactions[emoji]?.contains(currentUserId) == true
                                val emojiScale = remember(message.id, emoji) { Animatable(0.72f) }
                                LaunchedEffect(message.id, emoji) {
                                    delay(idx * 18L)
                                    emojiScale.animateTo(
                                        targetValue = 1f,
                                        animationSpec = spring(
                                            dampingRatio = 0.58f,
                                            stiffness = 520f
                                        )
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .scale(emojiScale.value)
                                        .clip(CircleShape)
                                        .then(
                                            if (userReacted) {
                                                Modifier
                                                    .background(overlay.accent.copy(alpha = 0.22f))
                                                    .border(1.dp, overlay.accent.copy(alpha = 0.65f), CircleShape)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable {
                                            FeedbackManager.playEmojiPop()
                                            onReact(message, emoji)
                                            onDismiss()
                                        }
                                        .testTag("react_emoji_$emoji"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = emoji, fontSize = 21.sp)
                                }
                            }

                            Spacer(modifier = Modifier.width(2.dp))

                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(overlay.pillSurface)
                                    .clickable {
                                        FeedbackManager.playUiTap()
                                        showMoreEmojis = !showMoreEmojis
                                    }
                                    .testTag("react_more_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (showMoreEmojis) Icons.Rounded.Close else Icons.Rounded.Add,
                                    contentDescription = if (showMoreEmojis) "Close extra reactions" else "More reactions",
                                    tint = overlay.textPrimary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = showMoreEmojis,
                        enter = expandVertically(spring(dampingRatio = 0.8f)) + fadeIn(tween(120)),
                        exit = shrinkVertically(tween(110)) + fadeOut(tween(100))
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = overlay.base,
                            shadowElevation = 10.dp,
                            border = BorderStroke(1.dp, overlay.hairline),
                            modifier = Modifier.testTag("reaction_more_row")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MORE_EMOJIS.forEach { emoji ->
                                    val userReacted = message.reactions[emoji]?.contains(currentUserId) == true
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .then(
                                                if (userReacted) {
                                                    Modifier
                                                        .background(overlay.accent.copy(alpha = 0.22f))
                                                        .border(1.dp, overlay.accent.copy(alpha = 0.65f), CircleShape)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .clickable {
                                                FeedbackManager.playEmojiPop()
                                                onReact(message, emoji)
                                                onDismiss()
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(text = emoji, fontSize = 20.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Authentic Focused Message Preview Bubble (zero "You" header on own/1-on-1 messages)
                FocusedSpotlightBubble(
                    message = message,
                    isOwn = isOwn,
                    isGroupChat = isGroupChat,
                    receiptStatus = receiptStatus,
                    modifier = Modifier.scale(bubbleScale.value)
                )

                // 3. Compact Editorial Two-Card Action Menu (248.dp)
                Column(
                    modifier = Modifier.width(248.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Card 1 — Core Actions
                    if (!isDeleted && !message.isSystemMessage) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = overlay.base,
                            shadowElevation = 14.dp,
                            border = BorderStroke(1.dp, overlay.hairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("message_context_actions")
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                var hasPrevious = false

                                SpotlightActionRow(
                                    label = stringResource(R.string.action_reply),
                                    icon = Icons.AutoMirrored.Rounded.Reply,
                                    iconTint = overlay.textPrimary,
                                    textColor = overlay.textPrimary,
                                    onClick = {
                                        FeedbackManager.playUiTap()
                                        onDismiss()
                                        onReply(message)
                                    },
                                    modifier = Modifier.testTag("message_action_reply")
                                )
                                hasPrevious = true

                                if (canEdit) {
                                    SpotlightInsetDivider(color = overlay.insetDivider)
                                    SpotlightActionRow(
                                        label = stringResource(R.string.action_edit),
                                        icon = Icons.Outlined.Edit,
                                        iconTint = overlay.accent,
                                        textColor = overlay.textPrimary,
                                        onClick = {
                                            FeedbackManager.playUiTap()
                                            onDismiss()
                                            onEdit(message)
                                        },
                                        modifier = Modifier.testTag("message_action_edit")
                                    )
                                }

                                val hasCopyable = message.text.isNotBlank() || !message.mediaUrl.isNullOrBlank()
                                if (hasCopyable) {
                                    SpotlightInsetDivider(color = overlay.insetDivider)
                                    SpotlightActionRow(
                                        label = stringResource(R.string.action_copy),
                                        icon = Icons.Outlined.ContentCopy,
                                        iconTint = overlay.textPrimary,
                                        textColor = overlay.textPrimary,
                                        onClick = {
                                            FeedbackManager.playUiTap()
                                            onDismiss()
                                            onCopy(message)
                                        },
                                        modifier = Modifier.testTag("message_action_copy")
                                    )
                                }

                                if (isOwn || isGroupChat) {
                                    SpotlightInsetDivider(color = overlay.insetDivider)
                                    SpotlightActionRow(
                                        label = "Message Info",
                                        icon = Icons.Outlined.Info,
                                        iconTint = overlay.textPrimary,
                                        textColor = overlay.textPrimary,
                                        trailingBadge = seenSummary,
                                        badgeBg = overlay.pillSurface,
                                        badgeTextColor = if (receiptStatus == MessageDeliveryStatus.SEEN) {
                                            overlay.accent
                                        } else {
                                            overlay.textSecondary
                                        },
                                        onClick = {
                                            FeedbackManager.playUiTap()
                                            onDismiss()
                                            onInfo(message)
                                        },
                                        modifier = Modifier.testTag("message_action_info")
                                    )
                                }

                                SpotlightInsetDivider(color = overlay.insetDivider)
                                SpotlightActionRow(
                                    label = "Forward",
                                    icon = Icons.AutoMirrored.Rounded.Forward,
                                    iconTint = overlay.textPrimary,
                                    textColor = overlay.textPrimary,
                                    onClick = {
                                        FeedbackManager.playUiTap()
                                        onDismiss()
                                        onForward(message)
                                    },
                                    modifier = Modifier.testTag("message_action_forward")
                                )

                                if (canPin) {
                                    SpotlightInsetDivider(color = overlay.insetDivider)
                                    SpotlightActionRow(
                                        label = stringResource(if (isPinned) R.string.action_unpin else R.string.action_pin),
                                        icon = Icons.Outlined.PushPin,
                                        iconTint = if (isPinned) overlay.accent else overlay.textPrimary,
                                        textColor = overlay.textPrimary,
                                        onClick = {
                                            FeedbackManager.playUiTap()
                                            onDismiss()
                                            onPinToggle(message)
                                        },
                                        modifier = Modifier.testTag("message_action_pin")
                                    )
                                }
                            }
                        }
                    }

                    // Card 2 — Detached Destructive Card
                    if (!message.isSystemMessage) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = overlay.base,
                            shadowElevation = 14.dp,
                            border = BorderStroke(1.dp, overlay.hairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("message_context_destructive_card")
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                if (!isDeleted && canDeleteForEveryone) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(44.dp)
                                            .clickable {
                                                FeedbackManager.playUiTap()
                                                deleteExpanded = !deleteExpanded
                                            }
                                            .padding(horizontal = 14.dp)
                                            .testTag("message_action_delete_toggle"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = null,
                                            tint = overlay.destructive,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Text(
                                            text = "Delete",
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = overlay.destructive,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            imageVector = if (deleteExpanded) {
                                                Icons.Rounded.KeyboardArrowUp
                                            } else {
                                                Icons.Rounded.KeyboardArrowDown
                                            },
                                            contentDescription = null,
                                            tint = overlay.destructive.copy(alpha = 0.8f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    AnimatedVisibility(
                                        visible = deleteExpanded,
                                        enter = expandVertically(tween(150)) + fadeIn(tween(130)),
                                        exit = shrinkVertically(tween(120)) + fadeOut(tween(100))
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            SpotlightInsetDivider(color = overlay.insetDivider)
                                            SpotlightActionRow(
                                                label = "Delete for Me",
                                                icon = Icons.Outlined.VisibilityOff,
                                                iconTint = overlay.textSecondary,
                                                textColor = overlay.textPrimary,
                                                onClick = {
                                                    FeedbackManager.playUiTap()
                                                    onDismiss()
                                                    onDeleteForMe(message)
                                                },
                                                modifier = Modifier.testTag("message_action_delete_for_me")
                                            )
                                            SpotlightInsetDivider(color = overlay.insetDivider)
                                            SpotlightActionRow(
                                                label = if (isOwn) "Delete for Everyone" else "Delete for Everyone (Admin)",
                                                icon = Icons.Outlined.DeleteOutline,
                                                iconTint = overlay.destructive,
                                                textColor = overlay.destructive,
                                                onClick = {
                                                    FeedbackManager.playUiTap()
                                                    onDismiss()
                                                    onDelete(message)
                                                },
                                                modifier = Modifier.testTag("message_action_delete")
                                            )
                                        }
                                    }
                                } else {
                                    SpotlightActionRow(
                                        label = "Delete for Me",
                                        icon = Icons.Outlined.VisibilityOff,
                                        iconTint = overlay.destructive,
                                        textColor = overlay.destructive,
                                        onClick = {
                                            FeedbackManager.playUiTap()
                                            onDismiss()
                                            onDeleteForMe(message)
                                        },
                                        modifier = Modifier.testTag("message_action_delete_for_me")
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

@Composable
private fun FocusedSpotlightBubble(
    message: ChatMessage,
    isOwn: Boolean,
    isGroupChat: Boolean,
    receiptStatus: MessageDeliveryStatus,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val overlay = MorganThemeDefaults.overlayColors
    val bubbleShape = RoundedCornerShape(22.dp)
    val textColor = if (isOwn) chatColors.onOutgoingBubble else chatColors.onIncomingBubble
    val timeColor = if (isOwn) chatColors.outgoingTimestamp else chatColors.incomingTimestamp
    val resolvedMedia = remember(message.id, message.mediaItems, message.mediaUrls, message.mediaUrl) {
        if (message.messageType == MessageType.IMAGE || message.messageType == MessageType.VIDEO) {
            message.resolvedMediaItems()
        } else {
            emptyList()
        }
    }
    val thumbUrl = resolvedMedia.firstOrNull()?.let { it.thumbnailUrl.ifBlank { it.url } }

    Box(
        modifier = modifier
            .widthIn(min = 64.dp, max = 304.dp)
            .defaultMinSize(minHeight = 40.dp)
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
            .padding(horizontal = 15.dp, vertical = 10.dp)
    ) {
        Column(
            horizontalAlignment = if (isOwn) Alignment.End else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Strictly omit "You" header; show sender name only on incoming group chat messages
            if (isGroupChat && !isOwn && message.senderName.isNotBlank()) {
                Text(
                    text = message.senderName,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = overlay.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!thumbUrl.isNullOrBlank() && !message.isDeletedEffective) {
                AsyncImage(
                    model = thumbUrl,
                    contentDescription = "Media preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 160.dp, height = 112.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
            }

            val snippet = message.previewSnippet()
            val showInlineMeta = thumbUrl.isNullOrBlank() && snippet.length <= 26 && !snippet.contains('\n')

            if (showInlineMeta) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = snippet,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = chatColors.bubbleFontFamily,
                            fontSize = 15.5.sp,
                            lineHeight = 21.sp,
                            fontStyle = if (message.isDeletedEffective) FontStyle.Italic else FontStyle.Normal
                        ),
                        color = if (message.isDeletedEffective) timeColor else textColor,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                    SpotlightMetaStamp(
                        message = message,
                        isOwn = isOwn,
                        receiptStatus = receiptStatus,
                        timeColor = timeColor
                    )
                }
            } else {
                if (snippet.isNotBlank() && (thumbUrl.isNullOrBlank() || message.text.isNotBlank())) {
                    Text(
                        text = snippet,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = chatColors.bubbleFontFamily,
                            fontSize = 15.sp,
                            lineHeight = 20.5.sp,
                            fontStyle = if (message.isDeletedEffective) FontStyle.Italic else FontStyle.Normal
                        ),
                        color = if (message.isDeletedEffective) timeColor else textColor,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                SpotlightMetaStamp(
                    message = message,
                    isOwn = isOwn,
                    receiptStatus = receiptStatus,
                    timeColor = timeColor,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
    }
}

@Composable
private fun SpotlightMetaStamp(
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
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 9.5.sp,
                    fontStyle = FontStyle.Italic
                ),
                color = timeColor.copy(alpha = 0.85f)
            )
        }
        Text(
            text = ChatSchemaConstants.formatMessageTime(message.createdAt),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Normal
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
private fun SpotlightActionRow(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    textColor: Color,
    onClick: () -> Unit,
    trailingBadge: String? = null,
    badgeBg: Color = Color.Transparent,
    badgeTextColor: Color = Color.Unspecified,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (!trailingBadge.isNullOrBlank()) {
            Surface(
                shape = CircleShape,
                color = badgeBg
            ) {
                Text(
                    text = trailingBadge,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ).withTabularDigits(),
                    color = badgeTextColor,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp)
                )
            }
        }
    }
}

@Composable
private fun SpotlightInsetDivider(color: Color) {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = color,
        modifier = Modifier.padding(start = 48.dp)
    )
}
