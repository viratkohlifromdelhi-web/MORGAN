package com.example.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PushPin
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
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
import kotlin.math.roundToInt

/**
 * Compact 240.dp frosted obsidian-glass popover replacing the stock wide M3 DropdownMenu
 * in the chat header overflow (`⋮`) menu.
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
    onDeleteChat: () -> Unit
) {
    val density = LocalDensity.current
    val xOffsetPx = with(density) { (-8).dp.toPx().roundToInt() }
    val yOffsetPx = with(density) { 46.dp.toPx().roundToInt() }

    val entrance = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        entrance.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)
        )
    }

    val isLight = chatTheme == MorganChatTheme.OAT_LIGHT
    val containerBg = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> Color(0xFF0F1720).copy(alpha = 0.96f)
        MorganChatTheme.ESPRESSO_DARK -> Color(0xFF1C1816).copy(alpha = 0.97f)
        MorganChatTheme.OAT_LIGHT -> Color(0xFFFCF9F4).copy(alpha = 0.98f)
    }
    val tileBg = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> Color(0xFF182433)
        MorganChatTheme.ESPRESSO_DARK -> Color(0xFF28221E)
        MorganChatTheme.OAT_LIGHT -> Color(0xFFEFEAE1)
    }
    val accentTint = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> Color(0xFF5AE4B7)
        MorganChatTheme.ESPRESSO_DARK -> Color(0xFFE07A5F)
        MorganChatTheme.OAT_LIGHT -> Color(0xFFC85D3E)
    }
    val textPrimary = if (isLight) Color(0xFF1D1916) else Color(0xFFF3F6FA)
    val textMuted = if (isLight) Color(0xFF6B625A) else Color(0xFF93A1B0)
    val hairline = if (isLight) Color(0x14000000) else Color(0x12FFFFFF)
    val rimBrush = if (isLight) {
        Brush.verticalGradient(
            listOf(Color.Black.copy(alpha = 0.12f), Color.Black.copy(alpha = 0.04f))
        )
    } else {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.05f))
        )
    }
    val badgeBg = if (isLight) Color(0x12000000) else Color(0x14FFFFFF)
    val destructiveRed = Color(0xFFFF646E)

    val themeShortName = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> "Carnival"
        MorganChatTheme.ESPRESSO_DARK -> "Espresso"
        MorganChatTheme.OAT_LIGHT -> "Oat"
    }
    val themeSwatchColor = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> Color(0xFF39D2A2)
        MorganChatTheme.ESPRESSO_DARK -> Color(0xFFD96B43)
        MorganChatTheme.OAT_LIGHT -> Color(0xFFE5C9A8)
    }

    Popup(
        alignment = Alignment.TopEnd,
        offset = IntOffset(xOffsetPx, yOffsetPx),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true)
    ) {
        val progress = entrance.value
        val scale = 0.88f + (0.12f * progress)

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = containerBg,
            shadowElevation = 18.dp,
            border = BorderStroke(1.dp, rimBrush),
            modifier = Modifier
                .width(240.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    alpha = progress
                    transformOrigin = TransformOrigin(0.92f, 0.0f)
                }
                .testTag("chat_overflow_glass_popover")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Top 2-column Quick-Action Tile Strip (Search | Mute)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OverflowQuickTile(
                        icon = Icons.Rounded.Search,
                        label = if (isSearchOpen) "Close" else "Search",
                        isActive = isSearchOpen,
                        tileBg = tileBg,
                        activeColor = accentTint,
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
                        tileBg = tileBg,
                        activeColor = accentTint,
                        textColor = textPrimary,
                        onClick = onToggleMute,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("header_pill_mute")
                    )
                }

                HorizontalDivider(color = hairline, thickness = 0.5.dp)

                // Compact Action Rows (42.dp height, 28.dp tinted icon badges)
                if (chat.isGroup || !chat.isDemoChat) {
                    OverflowGlassRow(
                        icon = if (chat.isGroup) Icons.Outlined.Info else Icons.Outlined.PersonOutline,
                        label = if (chat.isGroup) "Group Info" else "View Profile",
                        iconTint = accentTint,
                        badgeBg = accentTint.copy(alpha = 0.14f),
                        textColor = textPrimary,
                        onClick = onOpenProfileOrGroupInfo,
                        modifier = Modifier.testTag(
                            if (chat.isGroup) "header_pill_group_info" else "header_pill_view_profile"
                        )
                    )
                    HorizontalDivider(
                        color = hairline,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                }

                OverflowGlassRow(
                    icon = Icons.Outlined.PushPin,
                    label = if (hasPinnedMessage) "Pinned Messages" else "Pin Message",
                    iconTint = if (hasPinnedMessage) accentTint else textPrimary.copy(alpha = 0.86f),
                    badgeBg = if (hasPinnedMessage) accentTint.copy(alpha = 0.14f) else badgeBg,
                    textColor = textPrimary,
                    trailing = if (hasPinnedMessage) {
                        {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(accentTint)
                            )
                        }
                    } else {
                        null
                    },
                    onClick = onPinnedMessages,
                    modifier = Modifier.testTag("header_pill_pin")
                )

                HorizontalDivider(
                    color = hairline,
                    thickness = 0.5.dp,
                    modifier = Modifier.padding(horizontal = 14.dp)
                )

                OverflowGlassRow(
                    icon = if (isChatLocked) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                    label = "Chat Lock",
                    iconTint = if (isChatLocked) accentTint else textPrimary.copy(alpha = 0.86f),
                    badgeBg = if (isChatLocked) accentTint.copy(alpha = 0.14f) else badgeBg,
                    textColor = textPrimary,
                    trailing = {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isChatLocked) accentTint.copy(alpha = 0.18f) else badgeBg
                        ) {
                            Text(
                                text = if (isChatLocked) "On" else "Off",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = if (isChatLocked) accentTint else textMuted,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    },
                    onClick = onToggleLock,
                    modifier = Modifier.testTag("header_pill_lock")
                )

                HorizontalDivider(
                    color = hairline,
                    thickness = 0.5.dp,
                    modifier = Modifier.padding(horizontal = 14.dp)
                )

                OverflowGlassRow(
                    icon = Icons.Outlined.Palette,
                    label = "Chat Theme",
                    iconTint = textPrimary.copy(alpha = 0.86f),
                    badgeBg = badgeBg,
                    textColor = textPrimary,
                    trailing = {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = tileBg,
                            border = BorderStroke(0.5.dp, hairline)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(themeSwatchColor)
                                )
                                Text(
                                    text = themeShortName,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = textPrimary.copy(alpha = 0.9f),
                                    maxLines = 1
                                )
                            }
                        }
                    },
                    onClick = onOpenChatTheme,
                    modifier = Modifier.testTag("chat_theme_switch_button")
                )

                if (!isAdminSpectating) {
                    HorizontalDivider(color = hairline, thickness = 0.5.dp)
                    OverflowGlassRow(
                        icon = Icons.Outlined.DeleteOutline,
                        label = if (isExitAndDelete) "Exit & Delete Chat" else "Delete Chat",
                        iconTint = destructiveRed,
                        badgeBg = destructiveRed.copy(alpha = 0.14f),
                        textColor = destructiveRed,
                        isBold = true,
                        onClick = onDeleteChat,
                        modifier = Modifier
                            .padding(bottom = 2.dp)
                            .testTag("conversation_menu_delete_chat")
                    )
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
    tileBg: Color,
    activeColor: Color,
    textColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (isActive) activeColor.copy(alpha = 0.16f) else tileBg
    val fg = if (isActive) activeColor else textColor
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .then(
                if (isActive) {
                    Modifier.border(0.75.dp, activeColor.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium
            ),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun OverflowGlassRow(
    icon: ImageVector,
    label: String,
    iconTint: Color,
    badgeBg: Color,
    textColor: Color,
    isBold: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp)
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
                modifier = Modifier.size(16.dp)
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
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}
