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
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.rounded.MusicNote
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
import com.example.ui.theme.morganBounceClick
import kotlin.math.roundToInt

private val PopoverMint = Color(0xFF34D399)
private val PopoverSky = Color(0xFF38BDF8)
private val PopoverAmber = Color(0xFFFBBF24)
private val PopoverIndigo = Color(0xFF818CF8)
private val PopoverRose = Color(0xFFFB7185)
private val PopoverSlate = Color(0xFF94A3B8)
private val PopoverCrimson = Color(0xFFF87171)

/**
 * High-craft 248.dp Floating Control Panel popover for the chat header overflow (`⋮`) menu.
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
            animationSpec = tween(durationMillis = 165, easing = FastOutSlowInEasing)
        )
    }

    val isLight = chatTheme.isLight
    val containerBg = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> Color(0xFF0F212C)
        MorganChatTheme.ESPRESSO_DARK -> Color(0xFF1D1714)
        MorganChatTheme.OAT_LIGHT -> Color(0xFFFCF9F4)
        MorganChatTheme.SAKURA_DUSK -> Color(0xFF1D1522)
        MorganChatTheme.MATCHA_PAPER -> Color(0xFFFAFBF8)
        MorganChatTheme.OCEAN_ABYSS -> Color(0xFF10212B)
        MorganChatTheme.AMBER_VINYL -> Color(0xFF201912)
    }
    val tileSurfaceBg = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> Color(0xFF162C3A)
        MorganChatTheme.ESPRESSO_DARK -> Color(0xFF28201C)
        MorganChatTheme.OAT_LIGHT -> Color(0xFFF1EAE0)
        MorganChatTheme.SAKURA_DUSK -> Color(0xFF2B2033)
        MorganChatTheme.MATCHA_PAPER -> Color(0xFFEEF2E8)
        MorganChatTheme.OCEAN_ABYSS -> Color(0xFF17303F)
        MorganChatTheme.AMBER_VINYL -> Color(0xFF2C2218)
    }
    val textPrimary = if (isLight) Color(0xFF1D1916) else Color(0xFFF3F7FA)
    val textMuted = if (isLight) Color(0xFF6B625A) else Color(0xFF93A7B8)
    val lowAlphaDivider = if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.06f)
    val rimBrush = if (isLight) {
        Brush.verticalGradient(
            listOf(Color.Black.copy(alpha = 0.11f), Color.Black.copy(alpha = 0.04f))
        )
    } else {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.06f))
        )
    }

    val themeShortName = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> "Valley"
        MorganChatTheme.ESPRESSO_DARK -> "Storm Ink"
        MorganChatTheme.OAT_LIGHT -> "Paper"
        MorganChatTheme.SAKURA_DUSK -> "Sakura"
        MorganChatTheme.MATCHA_PAPER -> "Matcha"
        MorganChatTheme.OCEAN_ABYSS -> "Abyss"
        MorganChatTheme.AMBER_VINYL -> "Amber"
    }
    val themeSwatchColor = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> PopoverMint
        MorganChatTheme.ESPRESSO_DARK -> Color(0xFFE85D2A)
        MorganChatTheme.OAT_LIGHT -> Color(0xFF6B8E6E)
        MorganChatTheme.SAKURA_DUSK -> Color(0xFFF49AC1)
        MorganChatTheme.MATCHA_PAPER -> Color(0xFF2E5A44)
        MorganChatTheme.OCEAN_ABYSS -> Color(0xFF4CC9F0)
        MorganChatTheme.AMBER_VINYL -> Color(0xFFE3A857)
    }

    Popup(
        alignment = Alignment.TopEnd,
        offset = IntOffset(xOffsetPx, yOffsetPx),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = containerBg,
            shadowElevation = 14.dp,
            border = BorderStroke(1.dp, rimBrush),
            modifier = Modifier
                .width(248.dp)
                .graphicsLayer {
                    val progress = entrance.value
                    val scale = 0.88f + (0.12f * progress)
                    scaleX = scale
                    scaleY = scale
                    alpha = progress
                    transformOrigin = TransformOrigin(0.92f, 0.0f)
                }
                .testTag("chat_overflow_glass_popover")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Top 2 Quick Action Tiles (Search in Sky Blue | Mute in Amber when muted / cool Slate when unmuted)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OverflowQuickTile(
                        icon = Icons.Rounded.Search,
                        label = if (isSearchOpen) "Close" else "Search",
                        iconTint = PopoverSky,
                        isActive = isSearchOpen,
                        tileSurfaceBg = tileSurfaceBg,
                        textColor = textPrimary,
                        onClick = onToggleSearch,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("header_pill_search")
                    )
                    OverflowQuickTile(
                        icon = if (isChatMuted) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
                        label = if (isChatMuted) "Unmute" else "Mute",
                        iconTint = if (isChatMuted) PopoverAmber else PopoverSlate,
                        isActive = isChatMuted,
                        tileSurfaceBg = tileSurfaceBg,
                        textColor = textPrimary,
                        onClick = onToggleMute,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("header_pill_mute")
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                // View Profile / Group Info (Soft Mint badge + chevron ›)
                if (chat.isGroup || !chat.isDemoChat) {
                    OverflowControlRow(
                        icon = if (chat.isGroup) Icons.Outlined.Info else Icons.Outlined.PersonOutline,
                        label = if (chat.isGroup) "Group Info" else "View Profile",
                        iconTint = PopoverMint,
                        badgeBg = PopoverMint.copy(alpha = 0.15f),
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

                // Room DJ / Music Vault (Warm Orange badge + chevron ›)
                if (onOpenRoomDj != null) {
                    val djOrange = Color(0xFFE85D2A)
                    OverflowControlRow(
                        icon = Icons.Rounded.MusicNote,
                        label = "Room DJ / Music Vault",
                        iconTint = djOrange,
                        badgeBg = djOrange.copy(alpha = 0.16f),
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

                // Pin Message / Pinned Messages (Soft Amber badge)
                OverflowControlRow(
                    icon = Icons.Outlined.PushPin,
                    label = if (hasPinnedMessage) "Pinned Messages" else "Pin Message",
                    iconTint = PopoverAmber,
                    badgeBg = PopoverAmber.copy(alpha = 0.15f),
                    textColor = textPrimary,
                    trailing = if (hasPinnedMessage) {
                        {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(PopoverAmber)
                            )
                        }
                    } else null,
                    onClick = onPinnedMessages,
                    modifier = Modifier.testTag("header_pill_pin")
                )

                // Chat Lock (Soft Indigo badge + compact Off / On in Mint pill toggle)
                OverflowControlRow(
                    icon = if (isChatLocked) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                    label = if (isChatLocked) "Chat Lock Settings" else "Lock Chat",
                    iconTint = PopoverIndigo,
                    badgeBg = PopoverIndigo.copy(alpha = 0.15f),
                    textColor = textPrimary,
                    trailing = {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isChatLocked) PopoverMint.copy(alpha = 0.18f) else tileSurfaceBg,
                            border = BorderStroke(
                                0.75.dp,
                                if (isChatLocked) PopoverMint.copy(alpha = 0.38f) else lowAlphaDivider
                            )
                        ) {
                            Text(
                                text = if (isChatLocked) "On" else "Off",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = if (isChatLocked) PopoverMint else textMuted,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.5.dp)
                            )
                        }
                    },
                    onClick = onToggleLock,
                    modifier = Modifier.testTag("header_pill_lock")
                )

                // Chat Theme (Soft Rose/Multi-color badge + live swatch dot pill)
                OverflowControlRow(
                    icon = Icons.Outlined.Palette,
                    label = "Chat Theme",
                    iconTint = PopoverRose,
                    badgeBrush = Brush.linearGradient(
                        colors = listOf(
                            PopoverRose.copy(alpha = 0.24f),
                            PopoverIndigo.copy(alpha = 0.20f)
                        )
                    ),
                    textColor = textPrimary,
                    trailing = {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = tileSurfaceBg,
                            border = BorderStroke(0.75.dp, themeSwatchColor.copy(alpha = 0.28f))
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
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = textPrimary.copy(alpha = 0.92f),
                                    maxLines = 1
                                )
                            }
                        }
                    },
                    onClick = onOpenChatTheme,
                    modifier = Modifier.testTag("chat_theme_switch_button")
                )

                // Separated Destructive Action (thin 1.dp 6% white divider + subtle Crimson row)
                if (!isAdminSpectating) {
                    HorizontalDivider(
                        color = lowAlphaDivider,
                        thickness = 1.dp,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                    OverflowControlRow(
                        icon = Icons.Outlined.DeleteOutline,
                        label = if (isExitAndDelete) "Exit & Delete Chat" else "Delete Chat",
                        iconTint = PopoverCrimson,
                        badgeBg = PopoverCrimson.copy(alpha = 0.16f),
                        rowBg = PopoverCrimson.copy(alpha = if (isLight) 0.08f else 0.07f),
                        textColor = PopoverCrimson,
                        isBold = true,
                        onClick = onDeleteChat,
                        modifier = Modifier.testTag("conversation_menu_delete_chat")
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
    iconTint: Color,
    isActive: Boolean,
    tileSurfaceBg: Color,
    textColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    val bgTint = if (isActive) iconTint.copy(alpha = 0.18f) else iconTint.copy(alpha = 0.06f)
    val borderColor = if (isActive) iconTint.copy(alpha = 0.42f) else iconTint.copy(alpha = 0.16f)
    Surface(
        shape = shape,
        color = tileSurfaceBg,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .height(64.dp)
            .morganBounceClick(pressedScale = 0.94f, haptic = true, playSound = false, onClick = onClick)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(bgTint)
                .padding(horizontal = 6.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = if (isActive) iconTint else textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OverflowControlRow(
    icon: ImageVector,
    label: String,
    iconTint: Color,
    badgeBg: Color = Color.Transparent,
    badgeBrush: Brush? = null,
    rowBg: Color = Color.Transparent,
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
            .clip(RoundedCornerShape(14.dp))
            .background(rowBg)
            .height(44.dp)
            .morganBounceClick(pressedScale = 0.97f, haptic = true, playSound = false, onClick = onClick)
            .padding(horizontal = 8.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .then(
                    if (badgeBrush != null) Modifier.background(badgeBrush)
                    else Modifier.background(badgeBg)
                )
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
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}
