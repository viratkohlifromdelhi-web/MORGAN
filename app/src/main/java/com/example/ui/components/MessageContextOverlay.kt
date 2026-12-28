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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.example.data.ReactionPreferences
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.lerp
import com.example.ui.theme.MorganMotion
import com.example.ui.theme.MorganThemeDefaults
import com.example.ui.theme.NothingDarkTokens
import com.example.ui.theme.NothingLightTokens
import com.example.ui.theme.buildChatColors
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.withTabularDigits
import kotlinx.coroutines.delay

private val MORE_EMOJIS = listOf("👍", "🎉", "💯", "😍", "🤯", "👏", "🤝", "👀")

// Subtle semantic destructive accent; all other actions harmonize with the active MorganChatTheme
private val CrimsonAccentDark = Color(0xFFF26678)
private val CrimsonAccentLight = Color(0xFFC92E42)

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
    val palette = remember(chatTheme) { buildChatColors(chatTheme) }
    val isLight = chatTheme.isLight
    val isNothing = palette.isNothing
    val isNothingLight = isNothing && isLight
    val isNothingDark = isNothing && !isLight
    val accentColor = palette.displayAccent
    val destructiveAccent = if (isLight) CrimsonAccentLight else CrimsonAccentDark

    // Subtle non-blurred translucent scrim keeps surrounding conversation clearly readable
    val scrimColor = when {
        isNothingLight -> Color(0xFF141416).copy(alpha = 0.20f)
        isNothingDark -> Color.Black.copy(alpha = 0.42f)
        isLight -> lerp(Color(0xFF14110E), accentColor, 0.14f).copy(alpha = 0.26f)
        else -> lerp(Color(0xFF060B10), palette.chatFeedCanvas, 0.45f).copy(alpha = 0.42f)
    }
    val topGlass = remember(chatTheme, isLight, isNothing) {
        when {
            isNothingLight -> NothingLightTokens.surfaceCard
            isNothingDark -> Color(0xFF0E0E10)
            isLight -> lerp(palette.opaqueBarBg, accentColor, 0.08f)
            else -> lerp(palette.opaqueBarBg, accentColor, 0.15f)
        }
    }
    val bottomGlass = remember(chatTheme, isLight, isNothing) {
        when {
            isNothingLight -> Color(0xFFF6F6F2)
            isNothingDark -> Color(0xFF060608)
            isLight -> lerp(palette.chatFeedCanvas, Color.White, 0.62f)
            else -> lerp(palette.chatFeedCanvas, palette.opaqueBarBg, 0.50f)
        }
    }
    val capsuleBrush = Brush.horizontalGradient(
        colors = listOf(
            topGlass.copy(alpha = if (isLight || isNothingDark) 0.99f else 0.96f),
            bottomGlass.copy(alpha = if (isLight || isNothingDark) 0.99f else 0.95f)
        )
    )
    val cardBrush = Brush.verticalGradient(
        colors = listOf(
            topGlass.copy(alpha = if (isLight || isNothingDark) 0.99f else 0.95f),
            bottomGlass.copy(alpha = if (isLight || isNothingDark) 0.99f else 0.96f)
        )
    )
    val plusButtonBg = accentColor.copy(alpha = if (isLight) 0.12f else 0.18f)
    val chipBg = accentColor.copy(alpha = if (isLight) 0.11f else 0.15f)
    val textPrimary = when {
        isNothingLight -> NothingLightTokens.inkPrimary
        isNothingDark -> NothingDarkTokens.inkPrimary
        isLight -> Color(0xFF1A1614)
        else -> Color(0xFFF6F7FA)
    }
    val textSecondary = when {
        isNothingLight -> NothingLightTokens.inkSecondary
        isNothingDark -> Color(0xFF9A9A9E)
        isLight -> Color(0xFF635A52)
        else -> Color(0xFFA6AEBE)
    }
    val insetHairline = when {
        isNothingLight -> Color(0xFFE0E0DA)
        isNothingDark -> Color(0xFF222226)
        isLight -> accentColor.copy(alpha = 0.12f)
        else -> Color.White.copy(alpha = 0.08f)
    }
    val capsuleBorder = when {
        isNothingLight -> Brush.verticalGradient(listOf(Color(0xFFCFCFC7), Color(0xFFBDBDB5)))
        isNothingDark -> Brush.verticalGradient(listOf(Color(0xFF3A3A40), Color(0xFF2A2A2E)))
        else -> Brush.verticalGradient(
            listOf(
                accentColor.copy(alpha = if (isLight) 0.36f else 0.44f),
                if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.10f)
            )
        )
    }
    val detailCardBorder = when {
        isNothingLight -> Brush.verticalGradient(listOf(Color(0xFFCFCFC7), Color(0xFFBDBDB5)))
        isNothingDark -> Brush.verticalGradient(listOf(Color(0xFF3A3A40), Color(0xFF2A2A2E)))
        else -> Brush.verticalGradient(
            listOf(
                accentColor.copy(alpha = if (isLight) 0.30f else 0.38f),
                if (isLight) Color.Black.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.08f)
            )
        )
    }
    val dangerWellBg = destructiveAccent.copy(alpha = if (isLight) 0.08f else 0.11f)
    val dangerWellBorder = destructiveAccent.copy(alpha = if (isLight) 0.24f else 0.24f)

    if (target != null) {
        BackHandler(onBack = onDismiss)
    }

    AnimatedVisibility(
        visible = target != null,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(120))
    ) {
        val retained = remember { mutableStateOf(target) }
        if (target != null) androidx.compose.runtime.SideEffect { retained.value = target }
        val message = target ?: retained.value ?: return@AnimatedVisibility
        val isOwn = message.senderId == currentUserId
        val isDeleted = message.isDeletedEffective

        var showMoreEmojis by remember(message.id) { mutableStateOf(false) }
        var deleteExpanded by remember(message.id) { mutableStateOf(false) }

        val bubbleScale = remember(message.id) { Animatable(0.93f) }
        LaunchedEffect(message.id) {
            bubbleScale.snapTo(0.93f)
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
                .background(scrimColor)
                .drawBehind {
                    // Subtle theme-tinted spotlight glow framing the focused message & reply panel
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = if (isLight) 0.10f else 0.14f),
                                Color.Transparent
                            ),
                            center = Offset(if (isOwn) size.width * 0.72f else size.width * 0.28f, size.height * 0.48f),
                            radius = size.minDimension * 0.75f
                        ),
                        center = Offset(if (isOwn) size.width * 0.72f else size.width * 0.28f, size.height * 0.48f),
                        radius = size.minDimension * 0.75f
                    )
                }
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
                // PART 1: Sleek Floating Emoji Reaction Capsule (#132633 + top-lit border + 25ms staggered pop)
                if (!isDeleted && !message.isSystemMessage) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(bottomGlass.copy(alpha = 1f), RoundedCornerShape(999.dp))
                            .background(capsuleBrush, RoundedCornerShape(999.dp))
                            .border(1.dp, capsuleBorder, RoundedCornerShape(999.dp))
                            .testTag("reaction_pill_bar")
                    ) {
                        Row(
                            modifier = Modifier
                                .height(48.dp)
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 9.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val quickEmojis by ReactionPreferences.chatEmojis.collectAsStateWithLifecycle()
                            quickEmojis.forEachIndexed { idx, emoji ->
                                val userReacted = message.reactions[emoji]?.contains(currentUserId) == true
                                val emojiScale = remember(message.id, emoji) { Animatable(0.6f) }
                                LaunchedEffect(message.id, emoji) {
                                    delay(idx * 25L)
                                    emojiScale.animateTo(
                                        targetValue = 1f,
                                        animationSpec = MorganMotion.ReactionPopSpring
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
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
                                                    .border(0.9.dp, accentColor.copy(alpha = 0.55f), CircleShape)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .morganBounceClick(pressedScale = 0.86f, haptic = true, playSound = false) {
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
                                    Text(text = emoji, fontSize = 21.sp)
                                }
                            }

                            Spacer(modifier = Modifier.width(3.dp))

                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(plusButtonBg)
                                    .border(
                                        0.75.dp,
                                        if (isLight) accentColor.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.14f),
                                        CircleShape
                                    )
                                    .morganBounceClick(pressedScale = 0.90f, haptic = true, playSound = false) {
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
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(bottomGlass.copy(alpha = 1f), RoundedCornerShape(999.dp))
                                .background(capsuleBrush, RoundedCornerShape(999.dp))
                                .border(1.dp, capsuleBorder, RoundedCornerShape(999.dp))
                                .testTag("reaction_more_row")
                        ) {
                            Row(
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 9.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MORE_EMOJIS.forEach { emoji ->
                                    val userReacted = message.reactions[emoji]?.contains(currentUserId) == true
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .then(
                                                if (userReacted) {
                                                    Modifier
                                                        .background(accentColor.copy(alpha = 0.20f))
                                                        .border(0.9.dp, accentColor.copy(alpha = 0.55f), CircleShape)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .morganBounceClick(pressedScale = 0.88f, haptic = true, playSound = false) {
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

                // PART 2: Focused Message Bubble with crisp elevated highlight rim (no whole-screen blur)
                FocusedSpotlightBubble(
                    message = message,
                    isOwn = isOwn,
                    isGroupChat = isGroupChat,
                    receiptStatus = receiptStatus,
                    accentColor = accentColor,
                    isLight = isLight,
                    isNothing = isNothing,
                    modifier = Modifier.graphicsLayer {
                        val s = bubbleScale.value
                        scaleX = s
                        scaleY = s
                        shadowElevation = 10.dp.toPx()
                        shape = RoundedCornerShape(22.dp)
                        clip = false
                    }
                )

                // PART 3 & PART 4: Luminous Theme-Tinted Quick Action Dock + Editorial Action Sheet
                val panelShape = RoundedCornerShape(if (isNothing) 18.dp else 22.dp)
                Column(
                    modifier = Modifier
                        .widthIn(max = 288.dp)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    // PART 3: Sculpted frosted quick-action dock with tinted icon badges (Reply highlighted)
                    if (!isDeleted && !message.isSystemMessage) {
                        val hasCopyable = message.text.isNotBlank() || !message.mediaUrl.isNullOrBlank()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    shadowElevation = if (isLight) 8.dp.toPx() else 0f
                                    shape = panelShape
                                    clip = true
                                }
                                .background(bottomGlass.copy(alpha = 1f), panelShape)
                                .background(cardBrush, panelShape)
                                .border(1.dp, detailCardBorder, panelShape)
                                .drawBehind {
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colors = listOf(accentColor.copy(alpha = if (isLight) 0.08f else 0.14f), Color.Transparent),
                                            center = Offset(size.width * 0.18f, 0f),
                                            radius = size.width * 0.55f
                                        ),
                                        center = Offset(size.width * 0.18f, 0f),
                                        radius = size.width * 0.55f
                                    )
                                }
                                .testTag("message_context_actions")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                SpotlightQuickActionItem(
                                    label = stringResource(R.string.action_reply),
                                    icon = Icons.AutoMirrored.Outlined.Reply,
                                    tint = accentColor,
                                    textTint = textPrimary,
                                    badgeBg = accentColor.copy(alpha = if (isLight) 0.18f else 0.24f),
                                    isHighlighted = true,
                                    accentColor = accentColor,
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
                                    SpotlightQuickActionItem(
                                        label = "Copy",
                                        icon = Icons.Outlined.ContentCopy,
                                        tint = accentColor.copy(alpha = 0.92f),
                                        textTint = textPrimary,
                                        badgeBg = chipBg,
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

                                SpotlightQuickActionItem(
                                    label = "Forward",
                                    icon = Icons.AutoMirrored.Outlined.Forward,
                                    tint = accentColor.copy(alpha = 0.92f),
                                    textTint = textPrimary,
                                    badgeBg = chipBg,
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
                                    SpotlightQuickActionItem(
                                        label = if (isPinned) "Unpin" else "Pin",
                                        icon = Icons.Outlined.PushPin,
                                        tint = accentColor,
                                        textTint = textPrimary,
                                        badgeBg = if (isPinned) accentColor.copy(alpha = 0.26f) else chipBg,
                                        isHighlighted = isPinned,
                                        accentColor = accentColor,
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

                    // PART 4: Elevated Theme-Tinted Details & Delete Card
                    if (!message.isSystemMessage) {
                        val showEditRow = !isDeleted && canEdit
                        val showInfoRow = !isDeleted && (isOwn || isGroupChat)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    shadowElevation = if (isLight) 8.dp.toPx() else 0f
                                    shape = panelShape
                                    clip = true
                                }
                                .background(bottomGlass.copy(alpha = 1f), panelShape)
                                .background(cardBrush, panelShape)
                                .border(1.dp, detailCardBorder, panelShape)
                                .testTag("message_context_destructive_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                var renderedAnyRow = false

                                if (showEditRow) {
                                    SpotlightDetailRow(
                                        label = stringResource(R.string.action_edit),
                                        icon = Icons.Outlined.Edit,
                                        iconTint = accentColor,
                                        badgeBg = chipBg,
                                        textColor = textPrimary,
                                        trailingContent = {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = accentColor.copy(alpha = if (isLight) 0.12f else 0.16f),
                                                border = BorderStroke(0.6.dp, accentColor.copy(alpha = 0.28f))
                                            ) {
                                                Text(
                                                    text = "15m left",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    ).withTabularDigits(),
                                                    color = accentColor,
                                                    maxLines = 1,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        },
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
                                    val (statusLabel, statusTint, showDoubleTick) = when (receiptStatus) {
                                        MessageDeliveryStatus.SEEN -> Triple(
                                            if (isGroupChat && !seenSummary.isNullOrBlank()) seenSummary else "Read",
                                            accentColor,
                                            true
                                        )
                                        MessageDeliveryStatus.DELIVERED -> Triple(
                                            if (isGroupChat && !seenSummary.isNullOrBlank()) seenSummary else "Delivered",
                                            textSecondary,
                                            true
                                        )
                                        else -> Triple(
                                            seenSummary ?: "Sent",
                                            textSecondary,
                                            false
                                        )
                                    }
                                    if (renderedAnyRow) {
                                        HorizontalDivider(
                                            color = insetHairline,
                                            thickness = 0.65.dp,
                                            modifier = Modifier.padding(horizontal = 16.dp)
                                        )
                                    }
                                    SpotlightDetailRow(
                                        label = "Message Info",
                                        icon = Icons.Outlined.Info,
                                        iconTint = accentColor,
                                        badgeBg = chipBg,
                                        textColor = textPrimary,
                                        trailingContent = {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = statusTint.copy(alpha = if (isLight) 0.12f else 0.15f),
                                                border = BorderStroke(0.6.dp, statusTint.copy(alpha = 0.28f))
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (showDoubleTick) Icons.Rounded.DoneAll else Icons.Rounded.Done,
                                                        contentDescription = null,
                                                        tint = statusTint,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    Text(
                                                        text = statusLabel,
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontSize = 10.5.sp,
                                                            fontWeight = FontWeight.SemiBold
                                                        ).withTabularDigits(),
                                                        color = statusTint,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        },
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
                                    HorizontalDivider(
                                        color = insetHairline,
                                        thickness = 0.7.dp,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                                    )
                                }

                                // Refined Crimson Expandable Delete Accordion
                                if (!isDeleted && canDeleteForEveryone) {
                                    val chevronRotation by animateFloatAsState(
                                        targetValue = if (deleteExpanded) 180f else 0f,
                                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
                                        label = "deleteChevron"
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 6.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .height(48.dp)
                                            .clickable {
                                                FeedbackManager.playUiTap()
                                                deleteExpanded = !deleteExpanded
                                            }
                                            .padding(horizontal = 8.dp)
                                            .testTag("message_action_delete_toggle"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(destructiveAccent.copy(alpha = if (isLight) 0.12f else 0.16f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = null,
                                                tint = destructiveAccent,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(11.dp))
                                        Text(
                                            text = "Delete",
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = destructiveAccent,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = destructiveAccent.copy(alpha = 0.80f),
                                            modifier = Modifier
                                                .size(19.dp)
                                                .rotate(chevronRotation)
                                        )
                                    }

                                    AnimatedVisibility(
                                        visible = deleteExpanded,
                                        enter = expandVertically(spring(dampingRatio = 0.82f, stiffness = 420f)) + fadeIn(tween(140)),
                                        exit = shrinkVertically(tween(130)) + fadeOut(tween(100))
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = dangerWellBg,
                                            border = BorderStroke(0.7.dp, dangerWellBorder),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 6.dp)
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 2.dp),
                                                verticalArrangement = Arrangement.spacedBy(0.dp)
                                            ) {
                                                SpotlightDetailRow(
                                                    label = "Delete for Me",
                                                    icon = Icons.Outlined.VisibilityOff,
                                                    iconTint = textSecondary,
                                                    badgeBg = Color.Transparent,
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
                                                HorizontalDivider(
                                                    color = dangerWellBorder,
                                                    thickness = 0.6.dp,
                                                    modifier = Modifier.padding(horizontal = 12.dp)
                                                )
                                                SpotlightDetailRow(
                                                    label = if (isOwn) "Delete for Everyone" else "Delete for Everyone (Admin)",
                                                    icon = Icons.Outlined.DeleteOutline,
                                                    iconTint = destructiveAccent,
                                                    badgeBg = Color.Transparent,
                                                    textColor = destructiveAccent,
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
                                    }
                                } else {
                                    SpotlightDetailRow(
                                        label = "Delete for Me",
                                        icon = Icons.Outlined.VisibilityOff,
                                        iconTint = destructiveAccent,
                                        badgeBg = destructiveAccent.copy(alpha = if (isLight) 0.12f else 0.16f),
                                        textColor = destructiveAccent,
                                        isBold = false,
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
private fun SpotlightQuickActionItem(
    label: String,
    icon: ImageVector,
    tint: Color,
    textTint: Color = tint,
    badgeBg: Color = Color.Transparent,
    isHighlighted: Boolean = false,
    accentColor: Color = tint,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgBrush = if (isHighlighted) {
        Brush.verticalGradient(listOf(accentColor.copy(alpha = 0.18f), accentColor.copy(alpha = 0.08f)))
    } else {
        Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bgBrush)
            .then(
                if (isHighlighted) Modifier.border(0.75.dp, accentColor.copy(alpha = 0.34f), RoundedCornerShape(16.dp))
                else Modifier
            )
            .height(64.dp)
            .morganBounceClick(pressedScale = 0.92f, haptic = true, playSound = false, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(badgeBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(17.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.SemiBold,
                letterSpacing = 0.1.sp
            ),
            color = textTint.copy(alpha = if (isHighlighted) 1f else 0.90f),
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
    trailingContent: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .height(48.dp)
            .morganBounceClick(pressedScale = 0.97f, haptic = true, playSound = false, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (badgeBg != Color.Transparent) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(modifier = Modifier.width(11.dp))
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                fontWeight = if (isBold) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailingContent()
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
    isLight: Boolean = false,
    isNothing: Boolean = false,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val bubbleShape = RoundedCornerShape(22.dp)
    val textColor = if (isOwn) chatColors.onOutgoingBubble else chatColors.onIncomingBubble
    val timeColor = if (isOwn) chatColors.outgoingTimestamp else chatColors.incomingTimestamp
    val rimColor = when {
        isOwn -> accentColor.copy(alpha = 0.55f)
        isNothing && isLight -> NothingLightTokens.hairlineStrong.copy(alpha = 0.30f)
        isLight -> Color.Black.copy(alpha = 0.14f)
        else -> Color.White.copy(alpha = 0.22f)
    }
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
                    Modifier.background(chatColors.incomingBubble.copy(alpha = 1f), shape = bubbleShape)
                }
            )
            .border(
                width = 1.25.dp,
                color = rimColor,
                shape = bubbleShape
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
