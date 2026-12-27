package com.example.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.example.data.ChatRoom
import com.example.data.MorganChatTheme
import com.example.ui.theme.buildChatColors
import com.example.ui.theme.morganBounceClick
import kotlin.math.roundToInt

private val PopoverCrimson = Color(0xFFF26678)

/**
 * Rich, theme-harmonized floating glass popover for the chat header overflow (`⋮`) menu.
 * Derives its ambient glow, top-lit frosted rim, icon chips, and live theme swatch straight from
 * [buildChatColors] so every chat theme gives the panel a distinctive bespoke look.
 */
@Composable
internal fun ChatOverflowGlassPopover(
    chat: ChatRoom,
    chatTheme: MorganChatTheme,
    isSearchOpen: Boolean,
    isChatMuted: Boolean,
    isChatLocked: Boolean,
    hasPinnedMessage: Boolean,
    isAdminSpectating: Boolean,
    isExitAndDelete: Boolean,
    onDismiss: () -> Unit,
    onToggleSearch: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenProfileOrGroupInfo: () -> Unit,
    onPinnedMessages: () -> Unit,
    onToggleLock: () -> Unit,
    onOpenChatTheme: () -> Unit,
    onOpenRoomDj: (() -> Unit)? = null,
    onDeleteChat: () -> Unit
) {
    val density = LocalDensity.current
    val xOffsetPx = with(density) { (-8).dp.toPx().roundToInt() }
    val yOffsetPx = with(density) { 46.dp.toPx().roundToInt() }

    val entrance = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        entrance.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 175, easing = FastOutSlowInEasing)
        )
    }

    val palette = remember(chatTheme) { buildChatColors(chatTheme) }
    val isLight = chatTheme.isLight
    val isNothing = palette.isNothing
    val themeAccent = palette.displayAccent
    val topSurface = remember(chatTheme, isLight, isNothing) {
        when {
            isNothing -> Color(0xFF0A0A0C)
            isLight -> lerp(palette.opaqueBarBg, themeAccent, 0.08f)
            else -> lerp(palette.opaqueBarBg, themeAccent, 0.14f)
        }
    }
    val bottomSurface = remember(chatTheme, isLight, isNothing) {
        when {
            isNothing -> Color(0xFF040405)
            isLight -> lerp(palette.chatFeedCanvas, Color.White, 0.65f)
            else -> lerp(palette.chatFeedCanvas, palette.opaqueBarBg, 0.55f)
        }
    }
    val containerBrush = Brush.verticalGradient(
        colors = listOf(
            topSurface.copy(alpha = if (isLight || isNothing) 0.99f else 0.96f),
            bottomSurface.copy(alpha = if (isLight || isNothing) 0.99f else 0.97f)
        )
    )
    val rimBrush = if (isNothing) {
        Brush.verticalGradient(listOf(Color(0xFF3A3A40), Color(0xFF2A2A2E)))
    } else {
        Brush.verticalGradient(
            colors = listOf(
                themeAccent.copy(alpha = if (isLight) 0.34f else 0.42f),
                if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.10f)
            )
        )
    }
    val textPrimary = if (isLight) Color(0xFF1A1614) else Color(0xFFF6F7FA)
    val textMuted = if (isLight) Color(0xFF635A52) else if (isNothing) Color(0xFF9A9A9E) else Color(0xFFA6AEBE)
    val dividerColor = if (isNothing) Color(0xFF222226) else if (isLight) themeAccent.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.08f)
    val chipBg = themeAccent.copy(alpha = if (isNothing) 0.16f else if (isLight) 0.12f else 0.15f)
    val wellBg = if (isNothing) Color(0xFF121214) else if (isLight) themeAccent.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.05f)
    val wellBorder = if (isNothing) Color(0xFF2A2A2E) else if (isLight) themeAccent.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.08f)
    val destructiveBg = PopoverCrimson.copy(alpha = if (isLight) 0.09f else 0.11f)
    val destructiveBorder = PopoverCrimson.copy(alpha = if (isLight) 0.22f else 0.24f)

    val themeShortName = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> "Valley"
        MorganChatTheme.ESPRESSO_DARK -> "Storm Ink"
        MorganChatTheme.OAT_LIGHT -> "Paper"
        MorganChatTheme.SAKURA_DUSK -> "Sakura"
        MorganChatTheme.MATCHA_PAPER -> "Matcha"
        MorganChatTheme.OCEAN_ABYSS -> "Abyss"
        MorganChatTheme.AMBER_VINYL -> "Amber"
        MorganChatTheme.NOTHING -> "Nothing"
    }
    val statusLine = buildString {
        append(if (chat.isGroup) "Group chat" else "Direct chat")
        if (isChatMuted) append(" · Muted")
        if (isChatLocked) append(" · Locked")
    }

    val popoverShape = RoundedCornerShape(if (isNothing) 16.dp else 24.dp)

    Popup(
        alignment = Alignment.TopEnd,
        offset = IntOffset(xOffsetPx, yOffsetPx),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true)
    ) {
        Surface(
            shape = popoverShape,
            color = Color.Transparent,
            shadowElevation = if (isNothing) 6.dp else 22.dp,
            border = BorderStroke(1.dp, rimBrush),
            modifier = Modifier
                .width(274.dp)
                .graphicsLayer {
                    val progress = entrance.value
                    val scale = 0.90f + (0.10f * progress)
                    scaleX = scale
                    scaleY = scale
                    alpha = progress
                    transformOrigin = TransformOrigin(0.92f, 0.0f)
                }
                .clip(popoverShape)
                .background(containerBrush)
                .drawBehind {
                    // Ambient luminous glow tucked softly into the upper-right glass corner
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                themeAccent.copy(alpha = if (isNothing) 0.14f else if (isLight) 0.14f else 0.22f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.88f, size.height * 0.04f),
                            radius = size.width * 0.78f
                        ),
                        center = Offset(size.width * 0.88f, size.height * 0.04f),
                        radius = size.width * 0.78f
                    )
                }
                .testTag("chat_overflow_glass_popover")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                // Atmospheric Header Strip identifying the active chat & theme tone
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(palette.outgoingBubbleBrush)
                            .border(1.dp, themeAccent.copy(alpha = 0.48f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (chat.isGroup) Icons.Rounded.Group else Icons.Rounded.Forum,
                            contentDescription = null,
                            tint = palette.onOutgoingBubble,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = chat.groupName?.takeIf { it.isNotBlank() }
                                ?: if (chat.isGroup) "Group Chat" else "Conversation",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = statusLine,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                color = textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isChatMuted) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsOff,
                                    contentDescription = null,
                                    tint = themeAccent,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                            if (isChatLocked) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = themeAccent,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                    }
                }

                // Dual Elevated Segmented Quick Actions (Search | Mute)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OverflowQuickTile(
                        icon = Icons.Rounded.Search,
                        label = if (isSearchOpen) "Close" else "Search",
                        isActive = isSearchOpen,
                        accentColor = themeAccent,
                        onAccent = palette.onOutgoingBubble,
                        wellBg = wellBg,
                        wellBorder = wellBorder,
                        textColor = textPrimary,
                        onClick = onToggleSearch,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("header_pill_search")
                    )
                    OverflowQuickTile(
                        icon = if (isChatMuted) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
                        label = if (isChatMuted) "Unmute" else "Mute",
                        isActive = isChatMuted,
                        accentColor = themeAccent,
                        onAccent = palette.onOutgoingBubble,
                        wellBg = wellBg,
                        wellBorder = wellBorder,
                        textColor = textPrimary,
                        onClick = onToggleMute,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("header_pill_mute")
                    )
                }

                HorizontalDivider(
                    color = dividerColor,
                    thickness = 0.7.dp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )

                // View Profile / Group Info
                if (chat.isGroup || !chat.isDemoChat) {
                    OverflowMenuRow(
                        icon = if (chat.isGroup) Icons.Outlined.Info else Icons.Outlined.PersonOutline,
                        label = if (chat.isGroup) "Group Info" else "View Profile",
                        chipBg = chipBg,
                        iconTint = themeAccent,
                        textColor = textPrimary,
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = textMuted.copy(alpha = 0.78f),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = onOpenProfileOrGroupInfo,
                        modifier = Modifier.testTag(
                            if (chat.isGroup) "header_pill_group_info" else "header_pill_view_profile"
                        )
                    )
                }

                // Room DJ & Music Vault
                if (onOpenRoomDj != null) {
                    OverflowMenuRow(
                        icon = Icons.Rounded.MusicNote,
                        label = "Room DJ & Vault",
                        chipBg = chipBg,
                        iconTint = themeAccent,
                        textColor = textPrimary,
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = textMuted.copy(alpha = 0.78f),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = onOpenRoomDj,
                        modifier = Modifier.testTag("header_overflow_room_dj")
                    )
                }

                // Pin Message / Pinned Messages
                OverflowMenuRow(
                    icon = Icons.Outlined.PushPin,
                    label = if (hasPinnedMessage) "Pinned Messages" else "Pin Message",
                    chipBg = if (hasPinnedMessage) themeAccent.copy(alpha = 0.24f) else chipBg,
                    iconTint = themeAccent,
                    textColor = textPrimary,
                    trailing = if (hasPinnedMessage) {
                        {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = themeAccent.copy(alpha = 0.16f),
                                border = BorderStroke(0.6.dp, themeAccent.copy(alpha = 0.36f))
                            ) {
                                Text(
                                    text = "Active",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = themeAccent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    } else null,
                    onClick = onPinnedMessages,
                    modifier = Modifier.testTag("header_pill_pin")
                )

                // Chat Lock
                OverflowMenuRow(
                    icon = if (isChatLocked) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                    label = if (isChatLocked) "Chat Lock" else "Lock Chat",
                    chipBg = if (isChatLocked) themeAccent.copy(alpha = 0.24f) else chipBg,
                    iconTint = themeAccent,
                    textColor = textPrimary,
                    trailing = {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isChatLocked) themeAccent.copy(alpha = 0.18f) else wellBg,
                            border = BorderStroke(
                                0.6.dp,
                                if (isChatLocked) themeAccent.copy(alpha = 0.42f) else wellBorder
                            )
                        ) {
                            Text(
                                text = if (isChatLocked) "On" else "Off",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = if (isChatLocked) themeAccent else textMuted,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                            )
                        }
                    },
                    onClick = onToggleLock,
                    modifier = Modifier.testTag("header_pill_lock")
                )

                // Chat Theme with live mini dual-tone palette preview badge
                OverflowMenuRow(
                    icon = Icons.Outlined.Palette,
                    label = "Chat Theme",
                    chipBg = chipBg,
                    iconTint = themeAccent,
                    textColor = textPrimary,
                    trailing = {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = wellBg,
                            border = BorderStroke(0.7.dp, themeAccent.copy(alpha = 0.30f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(start = 5.dp, end = 8.dp, top = 3.dp, bottom = 3.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(palette.outgoingBubbleBrush)
                                        .border(0.8.dp, themeAccent.copy(alpha = 0.55f), CircleShape)
                                )
                                Text(
                                    text = themeShortName,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = textPrimary.copy(alpha = 0.90f),
                                    maxLines = 1
                                )
                            }
                        }
                    },
                    onClick = onOpenChatTheme,
                    modifier = Modifier.testTag("chat_theme_switch_button")
                )

                // Softly framed destructive footer well
                if (!isAdminSpectating) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Surface(
                        shape = RoundedCornerShape(15.dp),
                        color = destructiveBg,
                        border = BorderStroke(0.75.dp, destructiveBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .height(48.dp)
                            .morganBounceClick(pressedScale = 0.97f, haptic = true, playSound = false, onClick = onDeleteChat)
                            .testTag("conversation_menu_delete_chat")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = PopoverCrimson,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isExitAndDelete) "Exit & Delete Chat" else "Delete Chat",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = PopoverCrimson,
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

@Composable
private fun OverflowQuickTile(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    accentColor: Color,
    onAccent: Color,
    wellBg: Color,
    wellBorder: Color,
    textColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgBrush = if (isActive) {
        Brush.verticalGradient(
            listOf(accentColor.copy(alpha = 0.28f), accentColor.copy(alpha = 0.14f))
        )
    } else {
        Brush.verticalGradient(listOf(wellBg, wellBg.copy(alpha = wellBg.alpha * 0.7f)))
    }
    val borderColor = if (isActive) accentColor.copy(alpha = 0.55f) else wellBorder
    val contentTint = if (isActive) accentColor else textColor.copy(alpha = 0.92f)
    val iconBadgeBg = if (isActive) accentColor.copy(alpha = 0.24f) else accentColor.copy(alpha = 0.11f)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        border = BorderStroke(0.85.dp, borderColor),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bgBrush)
            .height(62.dp)
            .morganBounceClick(pressedScale = 0.94f, haptic = true, playSound = false, onClick = onClick)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(iconBadgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (isActive) accentColor else accentColor.copy(alpha = 0.92f),
                    modifier = Modifier.size(16.5.dp)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                    letterSpacing = 0.1.sp
                ),
                color = contentTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OverflowMenuRow(
    icon: ImageVector,
    label: String,
    chipBg: Color,
    iconTint: Color,
    textColor: Color,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .height(48.dp)
            .morganBounceClick(pressedScale = 0.97f, haptic = true, playSound = false, onClick = onClick)
            .padding(horizontal = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(chipBg),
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
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}
