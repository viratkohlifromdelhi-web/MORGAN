package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ChatMessage
import com.example.data.MessageType
import com.example.ui.theme.MorganThemeDefaults

private val QUICK_EMOJIS = listOf("❤️", "😂", "😮", "😢", "🙏", "🔥")

@Composable
fun MessageContextOverlay(
    target: ChatMessage?,
    currentUserId: String,
    isPinned: Boolean,
    onDismiss: () -> Unit,
    onReact: (ChatMessage, String) -> Unit,
    onReply: (ChatMessage) -> Unit,
    onCopy: (ChatMessage) -> Unit,
    onEdit: (ChatMessage) -> Unit,
    onPinToggle: (ChatMessage) -> Unit,
    onDelete: (ChatMessage) -> Unit
) {
    val chatColors = MorganThemeDefaults.chatColors

    AnimatedVisibility(
        visible = target != null,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        val message = target ?: return@AnimatedVisibility
        val isOwn = message.senderId == currentUserId

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.52f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 28.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 340.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                horizontalAlignment = if (isOwn) Alignment.End else Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Floating Emoji Reaction Pill Bar with Spring Entrance
                if (!message.deleted) {
                    AnimatedVisibility(
                        visible = true,
                        enter = scaleIn(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        ) + fadeIn(),
                        exit = scaleOut() + fadeOut()
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            tonalElevation = 6.dp,
                            shadowElevation = 8.dp,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.testTag("reaction_pill_bar")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                QUICK_EMOJIS.forEach { emoji ->
                                    val userReacted = message.reactions[emoji]?.contains(currentUserId) == true
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (userReacted) MaterialTheme.colorScheme.primaryContainer
                                                else Color.Transparent
                                            )
                                            .clickable {
                                                onReact(message, emoji)
                                                onDismiss()
                                            }
                                            .testTag("react_emoji_$emoji"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(text = emoji, fontSize = 22.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                // Highlighted Selected Message Preview Card
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (isOwn) chatColors.outgoingBubble else chatColors.incomingBubble,
                    shadowElevation = 10.dp,
                    border = if (isOwn) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.widthIn(max = 310.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text(
                            text = message.senderName.ifBlank { "Member" },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isOwn) chatColors.outgoingTimestamp else MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = message.previewSnippet(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isOwn) chatColors.onOutgoingBubble else chatColors.onIncomingBubble,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Clean Action Card Below Bubble
                if (!message.deleted) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        tonalElevation = 6.dp,
                        shadowElevation = 10.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .widthIn(max = 260.dp)
                            .fillMaxWidth()
                            .testTag("message_context_actions")
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            val itemColors = ListItemDefaults.colors(containerColor = Color.Transparent)

                            ListItem(
                                headlineContent = { Text(stringResource(R.string.action_reply)) },
                                leadingContent = {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.Reply,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                colors = itemColors,
                                modifier = Modifier
                                    .clickable {
                                        onReply(message)
                                        onDismiss()
                                    }
                                    .testTag("message_action_reply")
                            )

                            val hasCopyable = message.text.isNotBlank() || !message.mediaUrl.isNullOrBlank()
                            if (hasCopyable) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                ListItem(
                                    headlineContent = { Text(stringResource(R.string.action_copy)) },
                                    leadingContent = {
                                        Icon(Icons.Outlined.ContentCopy, contentDescription = null)
                                    },
                                    colors = itemColors,
                                    modifier = Modifier
                                        .clickable {
                                            onCopy(message)
                                            onDismiss()
                                        }
                                        .testTag("message_action_copy")
                                )
                            }

                            if (isOwn && message.messageType == MessageType.TEXT) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                ListItem(
                                    headlineContent = { Text(stringResource(R.string.action_edit)) },
                                    leadingContent = {
                                        Icon(Icons.Outlined.Edit, contentDescription = null)
                                    },
                                    colors = itemColors,
                                    modifier = Modifier
                                        .clickable {
                                            onEdit(message)
                                            onDismiss()
                                        }
                                        .testTag("message_action_edit")
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            ListItem(
                                headlineContent = {
                                    Text(
                                        stringResource(if (isPinned) R.string.action_unpin else R.string.action_pin)
                                    )
                                },
                                leadingContent = {
                                    Icon(Icons.Outlined.PushPin, contentDescription = null)
                                },
                                colors = itemColors,
                                modifier = Modifier
                                    .clickable {
                                        onPinToggle(message)
                                        onDismiss()
                                    }
                                    .testTag("message_action_pin")
                            )

                            if (isOwn) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                ListItem(
                                    headlineContent = {
                                        Text(
                                            text = stringResource(R.string.action_delete),
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    leadingContent = {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    colors = itemColors,
                                    modifier = Modifier
                                        .clickable {
                                            onDelete(message)
                                            onDismiss()
                                        }
                                        .testTag("message_action_delete")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
