package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material.icons.automirrored.outlined.Forward
import androidx.compose.material.icons.automirrored.outlined.Reply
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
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
import com.example.data.MorganChatTheme
import androidx.compose.ui.graphics.graphicsLayer
import com.example.ui.theme.MorganMotion
import com.example.ui.theme.MorganThemeDefaults
import com.example.ui.theme.morganBounceClick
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
    onDelete: (ChatMessage) -> Unit,
    chatTheme: MorganChatTheme = MorganChatTheme.MIDNIGHT_CARNIVAL
) {
    val overlay = MorganThemeDefaults.overlayColors
    val isLight = chatTheme == MorganChatTheme.OAT_LIGHT
    val glassBg = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> Color(0xFF0F1720).copy(alpha = 0.96f)
        MorganChatTheme.ESPRESSO_DARK -> Color(0xFF1C1816).copy(alpha = 0.97f)
        MorganChatTheme.OAT_LIGHT -> Color(0xFFFCF9F4).copy(alpha = 0.98f)
    }
    val tileBg = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> Color(0xFF182433)
        MorganChatTheme.ESPRESSO_DARK -> Color(0xFF28221E)
        MorganChatTheme.OAT_LIGHT -> Color(0xFFEFEAE1)
    }
    val accentColor = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> Color(0xFF5AE4B7)
        MorganChatTheme.ESPRESSO_DARK -> Color(0xFFE07A5F)
        MorganChatTheme.OAT_LIGHT -> Color(0xFFC85D3E)
    }
    val textPrimary = if (isLight) Color(0xFF1D1916) else Color(0xFFF3F6FA)
    val textSecondary = if (isLight) Color(0xFF6B625A) else Color(0xFF97A6B6)
    val insetHairline = if (isLight) Color(0x14000000) else Color(0x12FFFFFF)
    val rimBrush = if (isLight) {
        Brush.verticalGradient(
            listOf(Color.Black.copy(alpha = 0.13f), Color.Black.copy(alpha = 0.04f))
        )
    } else {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.06f))
        )
    }
    val badgeBg = if (isLight) Color(0x12000000) else Color(0x14FFFFFF)
    val destructive = Color(0xFFFF646E)

    if (target != null) {
        BackHandler(onBack = onDismiss)
    }

    AnimatedVisibility(
        visible = target != null,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(120))
    ) {
        val retained = remember { androidx.compose.runtime.mutableStateOf(target) }
        if (target != null) androidx.compose.runtime.SideEffect { retained.value = target }
        val message = target ?: retained.value ?: return@AnimatedVisibility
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
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // PART 1: Slim 46.dp Floating Reaction Capsule
                if (!isDeleted && !message.isSystemMessage) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = glassBg,
                        shadowElevation = 14.dp,
                        border = BorderStroke(1.dp, rimBrush),
                        modifier = Modifier.testTag("reaction_pill_bar")
                    ) {
                        Row(
                            modifier = Modifier
                                .height(46.dp)
                                .padding(horizontal = 9.dp),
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
                                        animationSpec = MorganMotion.ReactionPopSpring
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .graphicsLayer {
                                            val s = emojiScale.value
                                            scaleX = s
                                            scaleY = s
                                        }
                                        .clip(CircleShape)
                                        .then(
                                            if (userReacted) {
                                                Modifier
                                                    .background(accentColor.copy(alpha = 0.20f))
                                                    .border(1.dp, accentColor.copy(alpha = 0.65f), CircleShape)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .morganBounceClick(pressedScale = 0.88f, haptic = false, playSound = false) {
                                            FeedbackManager.dispatchUi(
                                                if (userReacted) com.example.data.feedback.FeedbackEventKind.MSG_REACTION_REMOVE
                                                else com.example.data.feedback.FeedbackEventKind.MSG_REACTION_ADD,
                                                id = "ctx_react_${message.id}_$emoji"
                                            )
                                            onReact(message, emoji)
                                            onDismiss()
                                        }
                                        .testTag("react_emoji_$emoji"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = emoji, fontSize = 20.sp)
                                }
                            }

                            Spacer(modifier = Modifier.width(2.dp))

                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(tileBg)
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
                                    tint = textPrimary,
                                    modifier = Modifier.size(16.dp)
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
                            color = glassBg,
                            shadowElevation = 12.dp,
                            border = BorderStroke(1.dp, rimBrush),
                            modifier = Modifier.testTag("reaction_more_row")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MORE_EMOJIS.forEach { emoji ->
                                    val userReacted = message.reactions[emoji]?.contains(currentUserId) == true
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .then(
                                                if (userReacted) {
                                                    Modifier
                                                        .background(accentColor.copy(alpha = 0.20f))
                                                        .border(1.dp, accentColor.copy(alpha = 0.65f), CircleShape)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .clickable {
                                                FeedbackManager.dispatchUi(
                                                    if (userReacted) com.example.data.feedback.FeedbackEventKind.MSG_REACTION_REMOVE
                                                    else com.example.data.feedback.FeedbackEventKind.MSG_REACTION_ADD,
                                                    id = "ctx_more_react_${message.id}_$emoji"
                                                )
                                                onReact(message, emoji)
                                                onDismiss()
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(text = emoji, fontSize = 19.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                // PART 2: Authentic Focused Message Preview Bubble (zero "You" header on own/1-on-1 messages)
                FocusedSpotlightBubble(
                    message = message,
                    isOwn = isOwn,
                    isGroupChat = isGroupChat,
                    receiptStatus = receiptStatus,
                    accentColor = accentColor,
                    modifier = Modifier.graphicsLayer {
                        val s = bubbleScale.value
                        scaleX = s
                        scaleY = s
                    }
                )

                // PART 3 & PART 4: Hybrid Horizontal Quick-Action Strip + Compact Secondary Detail Card (264.dp)
                Column(
                    modifier = Modifier.width(264.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // PART 3: Horizontal 4-Tile Quick-Action Strip (Reply | Copy | Forward | Pin)
                    if (!isDeleted && !message.isSystemMessage) {
                        val hasCopyable = message.text.isNotBlank() || !message.mediaUrl.isNullOrBlank()
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = glassBg,
                            shadowElevation = 16.dp,
                            border = BorderStroke(1.dp, rimBrush),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("message_context_actions")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(6.dp),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SpotlightQuickTile(
                                    label = stringResource(R.string.action_reply),
                                    icon = Icons.AutoMirrored.Outlined.Reply,
                                    iconTint = textPrimary,
                                    labelColor = textPrimary,
                                    tileBg = tileBg,
                                    onClick = {
                                        FeedbackManager.playUiTap()
                                        onDismiss()
                                        onReply(message)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("message_action_reply")
                                )

                                if (hasCopyable) {
                                    SpotlightQuickTile(
                                        label = "Copy",
                                        icon = Icons.Outlined.ContentCopy,
                                        iconTint = textPrimary,
                                        labelColor = textPrimary,
                                        tileBg = tileBg,
                                        onClick = {
                                            FeedbackManager.playUiTap()
                                            onDismiss()
                                            onCopy(message)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("message_action_copy")
                                    )
                                }

                                SpotlightQuickTile(
                                    label = "Forward",
                                    icon = Icons.AutoMirrored.Outlined.Forward,
                                    iconTint = textPrimary,
                                    labelColor = textPrimary,
                                    tileBg = tileBg,
                                    onClick = {
                                        FeedbackManager.playUiTap()
                                        onDismiss()
                                        onForward(message)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("message_action_forward")
                                )

                                if (canPin) {
                                    SpotlightQuickTile(
                                        label = if (isPinned) "Unpin" else "Pin",
                                        icon = Icons.Outlined.PushPin,
                                        iconTint = if (isPinned) accentColor else textPrimary,
                                        labelColor = if (isPinned) accentColor else textPrimary,
                                        tileBg = if (isPinned) accentColor.copy(alpha = 0.16f) else tileBg,
                                        onClick = {
                                            FeedbackManager.playUiTap()
                                            onDismiss()
                                            onPinToggle(message)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("message_action_pin")
                                    )
                                }
                            }
                        }
                    }

                    // PART 4: Compact Secondary Detail Card (Edit, Message Info + status pill, expandable Delete)
                    if (!message.isSystemMessage) {
                        val showEditRow = !isDeleted && canEdit
                        val showInfoRow = !isDeleted && (isOwn || isGroupChat)
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = glassBg,
                            shadowElevation = 16.dp,
                            border = BorderStroke(1.dp, rimBrush),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("message_context_destructive_card")
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                var renderedAnyRow = false

                                if (showEditRow) {
                                    SpotlightDetailRow(
                                        label = stringResource(R.string.action_edit),
                                        icon = Icons.Outlined.Edit,
                                        iconTint = accentColor,
                                        badgeBg = accentColor.copy(alpha = 0.14f),
                                        textColor = textPrimary,
                                        trailingPill = "15m",
                                        pillBg = accentColor.copy(alpha = 0.15f),
                                        pillTextColor = accentColor,
                                        onClick = {
                                            FeedbackManager.playUiTap()
                                            onDismiss()
                                            onEdit(message)
                                        },
                                        modifier = Modifier.testTag("message_action_edit")
                                    )
                                    renderedAnyRow = true
                                }

                                if (showInfoRow) {
                                    if (renderedAnyRow) {
                                        SpotlightInsetDivider(color = insetHairline)
                                    }
                                    val (statusPillBg, statusPillFg) = when (receiptStatus) {
                                        MessageDeliveryStatus.SEEN -> accentColor.copy(alpha = 0.18f) to accentColor
                                        MessageDeliveryStatus.DELIVERED -> Color(0xFF6FA8DC).copy(alpha = 0.18f) to Color(0xFF7CB7EC)
                                        else -> badgeBg to textSecondary
                                    }
                                    SpotlightDetailRow(
                                        label = "Message Info",
                                        icon = Icons.Outlined.Info,
                                        iconTint = textPrimary.copy(alpha = 0.9f),
                                        badgeBg = badgeBg,
                                        textColor = textPrimary,
                                        trailingPill = seenSummary,
                                        pillBg = statusPillBg,
                                        pillTextColor = statusPillFg,
                                        onClick = {
                                            FeedbackManager.playUiTap()
                                            onDismiss()
                                            onInfo(message)
                                        },
                                        modifier = Modifier.testTag("message_action_info")
                                    )
                                    renderedAnyRow = true
                                }

                                if (renderedAnyRow) {
                                    HorizontalDivider(color = insetHairline, thickness = 0.5.dp)
                                }

                                // Inline Expandable Delete Row
                                if (!isDeleted && canDeleteForEveryone) {
                                    val chevronRotation by animateFloatAsState(
                                        targetValue = if (deleteExpanded) 180f else 0f,
                                        animationSpec = tween(160),
                                        label = "deleteChevron"
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(44.dp)
                                            .clickable {
                                                FeedbackManager.playUiTap()
                                                deleteExpanded = !deleteExpanded
                                            }
                                            .padding(horizontal = 12.dp)
                                            .testTag("message_action_delete_toggle"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(destructive.copy(alpha = 0.14f))
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = null,
                                                tint = destructive,
                                                modifier = Modifier.size(16.5.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = "Delete",
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = destructive,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = destructive.copy(alpha = 0.8f),
                                            modifier = Modifier
                                                .size(18.dp)
                                                .rotate(chevronRotation)
                                        )
                                    }

                                    AnimatedVisibility(
                                        visible = deleteExpanded,
                                        enter = expandVertically(tween(150)) + fadeIn(tween(130)),
                                        exit = shrinkVertically(tween(120)) + fadeOut(tween(100))
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(if (isLight) Color(0x08000000) else Color(0x0AFFFFFF))
                                        ) {
                                            HorizontalDivider(color = insetHairline, thickness = 0.5.dp)
                                            SpotlightDetailRow(
                                                label = "Delete for Me",
                                                icon = Icons.Outlined.VisibilityOff,
                                                iconTint = textSecondary,
                                                badgeBg = badgeBg,
                                                textColor = textPrimary,
                                                onClick = {
                                                    FeedbackManager.dispatchUi(
                                                        com.example.data.feedback.FeedbackEventKind.UI_DESTRUCTIVE_CONFIRM,
                                                        id = "del_me_${message.id}"
                                                    )
                                                    onDismiss()
                                                    onDeleteForMe(message)
                                                },
                                                modifier = Modifier.testTag("message_action_delete_for_me")
                                            )
                                            SpotlightInsetDivider(color = insetHairline)
                                            SpotlightDetailRow(
                                                label = if (isOwn) "Delete for Everyone" else "Delete for Everyone (Admin)",
                                                icon = Icons.Outlined.DeleteOutline,
                                                iconTint = destructive,
                                                badgeBg = destructive.copy(alpha = 0.14f),
                                                textColor = destructive,
                                                isBold = true,
                                                onClick = {
                                                    FeedbackManager.dispatchUi(
                                                        com.example.data.feedback.FeedbackEventKind.UI_DESTRUCTIVE_CONFIRM,
                                                        id = "del_all_${message.id}"
                                                    )
                                                    onDismiss()
                                                    onDelete(message)
                                                },
                                                modifier = Modifier.testTag("message_action_delete")
                                            )
                                        }
                                    }
                                } else {
                                    SpotlightDetailRow(
                                        label = "Delete for Me",
                                        icon = Icons.Outlined.VisibilityOff,
                                        iconTint = destructive,
                                        badgeBg = destructive.copy(alpha = 0.14f),
                                        textColor = destructive,
                                        isBold = true,
                                        onClick = {
                                            FeedbackManager.dispatchUi(
                                                com.example.data.feedback.FeedbackEventKind.UI_DESTRUCTIVE_CONFIRM,
                                                id = "del_me_single_${message.id}"
                                            )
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
private fun SpotlightQuickTile(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    labelColor: Color,
    tileBg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .background(tileBg)
            .morganBounceClick(pressedScale = 0.91f, haptic = false, playSound = false, onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = iconTint,
            modifier = Modifier.size(19.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            ),
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SpotlightDetailRow(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    badgeBg: Color,
    textColor: Color,
    isBold: Boolean = false,
    trailingPill: String? = null,
    pillBg: Color = Color.Transparent,
    pillTextColor: Color = Color.Unspecified,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .morganBounceClick(pressedScale = 0.968f, haptic = false, playSound = false, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(badgeBg)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(16.5.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.5.sp,
                fontWeight = if (isBold) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (!trailingPill.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(6.dp))
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = pillBg
            ) {
                Text(
                    text = trailingPill,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ).withTabularDigits(),
                    color = pillTextColor,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp)
                )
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
    accentColor: Color,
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
                    color = accentColor,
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
private fun SpotlightInsetDivider(color: Color) {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = color,
        modifier = Modifier.padding(start = 50.dp, end = 12.dp)
    )
}
