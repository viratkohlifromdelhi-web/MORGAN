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
import com.example.ui.theme.MorganMotion
import com.example.ui.theme.MorganThemeDefaults
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.withTabularDigits
import kotlinx.coroutines.delay

private val QUICK_EMOJIS = listOf("❤️", "😂", "🔥", "😮", "😢", "🙏")
private val MORE_EMOJIS = listOf("👍", "🎉", "💯", "😍", "🤯", "👏", "🤝", "👀")

// Distinct semantic action accents for the tinted squircle quick grid
private val MintAccent = Color(0xFF34D399)
private val SkyAccent = Color(0xFF38BDF8)
private val VioletAccent = Color(0xFFA78BFA)
private val AmberAccent = Color(0xFFFBBF24)
private val CrimsonAccent = Color(0xFFF87171)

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
    val isLight = chatTheme.isLight
    val scrimColor = if (isLight) {
        Color(0xFF071118).copy(alpha = 0.54f)
    } else {
        Color(0xFF071118).copy(alpha = 0.72f)
    }
    val reactionCapsuleBg = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> Color(0xFF132633)
        MorganChatTheme.ESPRESSO_DARK -> Color(0xFF211A17)
        MorganChatTheme.OAT_LIGHT -> Color(0xFFFCF9F4)
        MorganChatTheme.SAKURA_DUSK -> Color(0xFF251C2C)
        MorganChatTheme.MATCHA_PAPER -> Color(0xFFFAFBF8)
        MorganChatTheme.OCEAN_ABYSS -> Color(0xFF10212B)
        MorganChatTheme.AMBER_VINYL -> Color(0xFF201912)
    }
    val plusButtonBg = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> Color(0xFF1E3A4C)
        MorganChatTheme.ESPRESSO_DARK -> Color(0xFF332924)
        MorganChatTheme.OAT_LIGHT -> Color(0xFFEBE4D8)
        MorganChatTheme.SAKURA_DUSK -> Color(0xFF2B2033)
        MorganChatTheme.MATCHA_PAPER -> Color(0xFFEEF2E8)
        MorganChatTheme.OCEAN_ABYSS -> Color(0xFF17303F)
        MorganChatTheme.AMBER_VINYL -> Color(0xFF2C2218)
    }
    val detailCardBg = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> Color(0xFF10202B)
        MorganChatTheme.ESPRESSO_DARK -> Color(0xFF1C1714)
        MorganChatTheme.OAT_LIGHT -> Color(0xFFFCF9F4)
        MorganChatTheme.SAKURA_DUSK -> Color(0xFF1D1522)
        MorganChatTheme.MATCHA_PAPER -> Color(0xFFFAFBF8)
        MorganChatTheme.OCEAN_ABYSS -> Color(0xFF10212B)
        MorganChatTheme.AMBER_VINYL -> Color(0xFF201912)
    }
    val tileBaseBg = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> Color(0xFF0E1D27)
        MorganChatTheme.ESPRESSO_DARK -> Color(0xFF1B1512)
        MorganChatTheme.OAT_LIGHT -> Color(0xFFFAF6F0)
        MorganChatTheme.SAKURA_DUSK -> Color(0xFF140F17)
        MorganChatTheme.MATCHA_PAPER -> Color(0xFFF2F4EE)
        MorganChatTheme.OCEAN_ABYSS -> Color(0xFF09151C)
        MorganChatTheme.AMBER_VINYL -> Color(0xFF16120E)
    }
    val accentColor = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> MintAccent
        MorganChatTheme.ESPRESSO_DARK -> Color(0xFFE85D2A)
        MorganChatTheme.OAT_LIGHT -> Color(0xFF4F7955)
        MorganChatTheme.SAKURA_DUSK -> Color(0xFFF49AC1)
        MorganChatTheme.MATCHA_PAPER -> Color(0xFF2E5A44)
        MorganChatTheme.OCEAN_ABYSS -> Color(0xFF4CC9F0)
        MorganChatTheme.AMBER_VINYL -> Color(0xFFE3A857)
    }
    val textPrimary = if (isLight) Color(0xFF1D1916) else Color(0xFFF3F7FA)
    val textSecondary = if (isLight) Color(0xFF6B625A) else Color(0xFF93A7B8)
    val insetHairline = if (isLight) Color(0x14000000) else Color.White.copy(alpha = 0.08f)
    val capsuleBorder = if (isLight) {
        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.12f), Color.Black.copy(alpha = 0.04f)))
    } else {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.06f)))
    }
    val detailCardBorder = if (isLight) Color.Black.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.09f)
    val dangerWellBg = if (isLight) Color(0xFFFDECEC) else Color(0xFF2A1419).copy(alpha = 0.55f)
    val dangerWellBorder = CrimsonAccent.copy(alpha = if (isLight) 0.28f else 0.18f)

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
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = reactionCapsuleBg,
                        shadowElevation = 10.dp,
                        border = BorderStroke(1.dp, capsuleBorder),
                        modifier = Modifier.testTag("reaction_pill_bar")
                    ) {
                        Row(
                            modifier = Modifier
                                .height(48.dp)
                                .padding(horizontal = 9.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            QUICK_EMOJIS.forEachIndexed { idx, emoji ->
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
                                                    .background(MintAccent.copy(alpha = 0.20f))
                                                    .border(1.dp, MintAccent.copy(alpha = 0.58f), CircleShape)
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
                                    .border(0.75.dp, Color.White.copy(alpha = if (isLight) 0.0f else 0.14f), CircleShape)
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
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = reactionCapsuleBg,
                            shadowElevation = 10.dp,
                            border = BorderStroke(1.dp, capsuleBorder),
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
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .then(
                                                if (userReacted) {
                                                    Modifier
                                                        .background(MintAccent.copy(alpha = 0.20f))
                                                        .border(1.dp, MintAccent.copy(alpha = 0.58f), CircleShape)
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

                // PART 2: Focused Message Bubble with soft elevation glow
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

                // PART 3 & PART 4: Floating Color-Tinted Quick Grid + Refined Info/Delete Card
                Column(
                    modifier = Modifier.width(284.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // PART 3: 4 Distinct Subtly Tinted Floating Squircle Tiles (NO outer double-border box!)
                    if (!isDeleted && !message.isSystemMessage) {
                        val hasCopyable = message.text.isNotBlank() || !message.mediaUrl.isNullOrBlank()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("message_context_actions"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TintedSpotlightQuickTile(
                                label = stringResource(R.string.action_reply),
                                icon = Icons.AutoMirrored.Outlined.Reply,
                                tint = MintAccent,
                                baseBg = tileBaseBg,
                                isLight = isLight,
                                labelColor = textPrimary,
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
                                TintedSpotlightQuickTile(
                                    label = "Copy",
                                    icon = Icons.Outlined.ContentCopy,
                                    tint = SkyAccent,
                                    baseBg = tileBaseBg,
                                    isLight = isLight,
                                    labelColor = textPrimary,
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

                            TintedSpotlightQuickTile(
                                label = "Forward",
                                icon = Icons.AutoMirrored.Outlined.Forward,
                                tint = VioletAccent,
                                baseBg = tileBaseBg,
                                isLight = isLight,
                                labelColor = textPrimary,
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
                                TintedSpotlightQuickTile(
                                    label = if (isPinned) "Unpin" else "Pin",
                                    icon = Icons.Outlined.PushPin,
                                    tint = AmberAccent,
                                    baseBg = tileBaseBg,
                                    isLight = isLight,
                                    labelColor = if (isPinned) AmberAccent else textPrimary,
                                    isHighlighted = isPinned,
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

                    // PART 4: Refined Info & Delete Card (#10202B, 20.dp radius, 9% white border)
                    if (!message.isSystemMessage) {
                        val showEditRow = !isDeleted && canEdit
                        val showInfoRow = !isDeleted && (isOwn || isGroupChat)
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = detailCardBg,
                            shadowElevation = 14.dp,
                            border = BorderStroke(1.dp, detailCardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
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
                                        badgeBg = accentColor.copy(alpha = 0.15f),
                                        textColor = textPrimary,
                                        trailingContent = {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = accentColor.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = "15m",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    ).withTabularDigits(),
                                                    color = accentColor,
                                                    maxLines = 1,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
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
                                            MintAccent,
                                            true
                                        )
                                        MessageDeliveryStatus.DELIVERED -> Triple(
                                            if (isGroupChat && !seenSummary.isNullOrBlank()) seenSummary else "Delivered",
                                            SkyAccent,
                                            true
                                        )
                                        else -> Triple(
                                            seenSummary ?: "Sent",
                                            textSecondary,
                                            false
                                        )
                                    }
                                    SpotlightDetailRow(
                                        label = "Message Info",
                                        icon = Icons.Outlined.Info,
                                        iconTint = SkyAccent,
                                        badgeBg = SkyAccent.copy(alpha = 0.15f),
                                        textColor = textPrimary,
                                        trailingContent = {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = statusTint.copy(alpha = 0.16f),
                                                border = BorderStroke(0.75.dp, statusTint.copy(alpha = 0.30f))
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (showDoubleTick) Icons.Rounded.DoneAll else Icons.Rounded.Done,
                                                        contentDescription = null,
                                                        tint = statusTint,
                                                        modifier = Modifier.size(12.5.dp)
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
                                        thickness = 0.75.dp,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                                    )
                                }

                                // Soft Crimson Expandable Delete Accordion with recessed Danger Well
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
                                            .height(44.dp)
                                            .clickable {
                                                FeedbackManager.playUiTap()
                                                deleteExpanded = !deleteExpanded
                                            }
                                            .padding(horizontal = 8.dp)
                                            .testTag("message_action_delete_toggle"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(CrimsonAccent.copy(alpha = 0.16f))
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = null,
                                                tint = CrimsonAccent,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = "Delete",
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = CrimsonAccent,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = CrimsonAccent.copy(alpha = 0.85f),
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
                                            border = BorderStroke(0.75.dp, dangerWellBorder),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 4.dp)
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 4.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                SpotlightDetailRow(
                                                    label = "Delete for Me",
                                                    icon = Icons.Outlined.VisibilityOff,
                                                    iconTint = textSecondary,
                                                    badgeBg = Color.White.copy(alpha = if (isLight) 0.55f else 0.08f),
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
                                                SpotlightDetailRow(
                                                    label = if (isOwn) "Delete for Everyone" else "Delete for Everyone (Admin)",
                                                    icon = Icons.Outlined.DeleteOutline,
                                                    iconTint = CrimsonAccent,
                                                    badgeBg = CrimsonAccent.copy(alpha = 0.18f),
                                                    textColor = CrimsonAccent,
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
                                        iconTint = CrimsonAccent,
                                        badgeBg = CrimsonAccent.copy(alpha = 0.16f),
                                        textColor = CrimsonAccent,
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
private fun TintedSpotlightQuickTile(
    label: String,
    icon: ImageVector,
    tint: Color,
    baseBg: Color,
    isLight: Boolean,
    labelColor: Color,
    isHighlighted: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)
    val fillAlpha = when {
        isHighlighted -> 0.24f
        isLight -> 0.16f
        else -> 0.14f
    }
    val borderAlpha = if (isHighlighted) 0.45f else 0.22f
    Surface(
        shape = shape,
        color = baseBg,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, tint.copy(alpha = borderAlpha)),
        modifier = modifier
            .height(68.dp)
            .morganBounceClick(pressedScale = 0.94f, haptic = true, playSound = false, onClick = onClick)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(tint.copy(alpha = fillAlpha))
                .padding(horizontal = 4.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(21.dp)
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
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
            .height(44.dp)
            .morganBounceClick(pressedScale = 0.97f, haptic = true, playSound = false, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(badgeBg)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(17.dp)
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
        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(6.dp))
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
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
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

    Surface(
        shape = bubbleShape,
        color = Color.Transparent,
        shadowElevation = 18.dp,
        border = BorderStroke(
            width = 1.dp,
            color = if (isOwn) accentColor.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.14f)
        ),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .widthIn(min = 64.dp, max = 304.dp)
                .defaultMinSize(minHeight = 40.dp)
                .clip(bubbleShape)
                .then(
                    if (isOwn) {
                        Modifier.background(chatColors.outgoingBubbleBrush, shape = bubbleShape)
                    } else {
                        Modifier.background(chatColors.incomingBubble, shape = bubbleShape)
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
