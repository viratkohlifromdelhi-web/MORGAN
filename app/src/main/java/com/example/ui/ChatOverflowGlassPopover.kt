package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Wallpaper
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.ChatRoom
import com.example.data.MorganChatTheme
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.buildChatColors
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.morganDisplayFont
import com.example.ui.theme.nothingTokensFor

/**
 * Compact, theme-harmonized floating glass overflow menu for the chat header (`⋮`) button.
 *
 * Rendered directly inside the parent screen's root overlay layer (rather than an Android
 * `PopupWindow`) so it never produces a white rectangular backing window behind its rounded
 * corners on any API level, GPU, or emulator pipeline.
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
    anchorTopPx: Int,
    onDismiss: () -> Unit,
    onToggleSearch: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenProfileOrGroupInfo: () -> Unit,
    onPinnedMessages: () -> Unit,
    onToggleLock: () -> Unit,
    onOpenChatTheme: () -> Unit,
    onOpenBackdropPicker: (() -> Unit)? = null,
    activeBackdropLabel: String? = null,
    onOpenRoomDj: (() -> Unit)? = null,
    onDeleteChat: () -> Unit
) {
    BackHandler(onBack = onDismiss)

    val entrance = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        entrance.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)
        )
    }

    val themeColors = MorganTheme.colors
    val studioPrefs = MorganTheme.appearanceStudio
    val palette = remember(chatTheme) { buildChatColors(chatTheme) }
    val isLight = chatTheme.isLight
    val isNothing = palette.isNothing
    val nothingTokens = remember(isLight, studioPrefs.accentMode) {
        nothingTokensFor(isDark = !isLight, accentMode = studioPrefs.accentMode)
    }
    val themeAccent = if (isNothing) nothingTokens.signalAccent else palette.displayAccent

    val topSurface = remember(chatTheme, isLight, isNothing, nothingTokens) {
        when {
            isNothing -> nothingTokens.surfaceCard
            isLight -> lerp(palette.opaqueBarBg, themeAccent, 0.06f)
            else -> lerp(palette.opaqueBarBg, themeAccent, 0.14f)
        }
    }
    val bottomSurface = remember(chatTheme, isLight, isNothing, nothingTokens) {
        when {
            isNothing -> nothingTokens.bgBase
            isLight -> lerp(palette.chatFeedCanvas, themeColors.surface, 0.72f)
            else -> lerp(palette.chatFeedCanvas, palette.opaqueBarBg, 0.52f)
        }
    }
    val popoverBaseColor = remember(bottomSurface) { bottomSurface.copy(alpha = 1f) }
    val containerBrush = remember(topSurface, bottomSurface, isLight, isNothing) {
        Brush.verticalGradient(
            colors = listOf(
                topSurface.copy(alpha = if (isLight || isNothing) 0.99f else 0.97f),
                bottomSurface.copy(alpha = if (isLight || isNothing) 0.99f else 0.98f)
            )
        )
    }
    val rimBrush = remember(isNothing, isLight, themeAccent, nothingTokens) {
        if (isNothing) {
            Brush.verticalGradient(
                listOf(
                    if (isLight) nothingTokens.hairline else nothingTokens.hairlineStrong,
                    nothingTokens.hairline
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    themeAccent.copy(alpha = if (isLight) 0.34f else 0.44f),
                    if (isLight) themeColors.hairline.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.12f)
                )
            )
        }
    }
    val textPrimary = if (isNothing) nothingTokens.inkPrimary else themeColors.textPrimary
    val textMuted = if (isNothing) nothingTokens.inkSecondary else themeColors.textSecondary
    val dividerColor = when {
        isNothing -> nothingTokens.hairline
        isLight -> themeAccent.copy(alpha = 0.12f)
        else -> themeColors.hairline.copy(alpha = 0.65f)
    }
    val wellBg = when {
        isNothing -> nothingTokens.surfaceElevated
        isLight -> themeColors.textPrimary.copy(alpha = 0.045f)
        else -> Color.White.copy(alpha = 0.06f)
    }
    val wellBorder = when {
        isNothing -> nothingTokens.hairline
        isLight -> themeColors.textPrimary.copy(alpha = 0.09f)
        else -> Color.White.copy(alpha = 0.10f)
    }

    // Uniform theme-harmonized tinted circular icon badges (monochrome + signal accent in Nothing OS)
    val searchTint = if (isNothing) nothingTokens.inkPrimary else nothingTokens.frostedBlueTint
    val muteTint = when {
        isNothing -> if (isChatMuted) nothingTokens.signalAccent else nothingTokens.inkPrimary
        else -> nothingTokens.nothingYellow
    }
    val profileTint = if (isNothing) nothingTokens.inkPrimary else nothingTokens.sageGreenTint
    val djTint = if (isNothing) nothingTokens.inkPrimary else themeColors.secondary
    val pinTint = when {
        isNothing -> if (hasPinnedMessage) nothingTokens.signalAccent else nothingTokens.inkPrimary
        else -> themeColors.accentGold
    }
    val lockTint = when {
        isNothing -> if (isChatLocked) nothingTokens.signalAccent else nothingTokens.inkPrimary
        else -> lerp(themeAccent, nothingTokens.frostedBlueTint, 0.45f)
    }
    val themeIconTint = if (isNothing) nothingTokens.signalAccent else themeAccent
    val destructiveTint = themeColors.danger
    val destructiveBg = destructiveTint.copy(alpha = if (isNothing) 0.12f else if (isLight) 0.08f else 0.11f)
    val destructiveBorder = destructiveTint.copy(alpha = if (isLight) 0.22f else 0.28f)

    val themeShortName = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> "Valley"
        MorganChatTheme.ESPRESSO_DARK -> "Storm"
        MorganChatTheme.OAT_LIGHT -> "Paper"
        MorganChatTheme.SAKURA_DUSK -> "Sakura"
        MorganChatTheme.MATCHA_PAPER -> "Matcha"
        MorganChatTheme.OCEAN_ABYSS -> "Abyss"
        MorganChatTheme.AMBER_VINYL -> "Amber"
        MorganChatTheme.NOTHING -> "Nothing"
        MorganChatTheme.NOTHING_LIGHT -> "N-Light"
    }
    val statusLine = buildString {
        append(if (chat.isGroup) "Group chat" else "Direct chat")
        if (isChatMuted) append(" · Muted")
        if (isChatLocked) append(" · Locked")
    }

    val outerRadius = if (isNothing) 16.dp else 20.dp
    val popoverShape = remember(outerRadius) { RoundedCornerShape(outerRadius) }
    val innerRadius = 16.dp
    val scrimPeakAlpha = if (isLight) 0.16f else 0.28f
    val radialGlowAlpha = if (isNothing) (if (isLight) 0.07f else 0.14f) else if (isLight) 0.12f else 0.20f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(40f)
            .drawBehind {
                // Read entrance.value strictly in the draw phase to avoid per-frame recomposition.
                drawRect(color = Color.Black.copy(alpha = scrimPeakAlpha * entrance.value))
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(x = 0, y = anchorTopPx) }
                .padding(end = 10.dp)
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
                .width(236.dp)
                .heightIn(max = 520.dp)
                .graphicsLayer {
                    val progress = entrance.value
                    val scale = 0.90f + (0.10f * progress)
                    scaleX = scale
                    scaleY = scale
                    alpha = progress
                    transformOrigin = TransformOrigin(0.92f, 0.0f)
                    shape = popoverShape
                    clip = true
                    shadowElevation = if (isLight) 10.dp.toPx() * progress else 0f
                }
                .background(popoverBaseColor)
                .background(containerBrush)
                .drawWithCache {
                    val center = Offset(size.width * 0.88f, size.height * 0.04f)
                    val radius = size.width * 0.78f
                    val glowBrush = Brush.radialGradient(
                        colors = listOf(
                            themeAccent.copy(alpha = radialGlowAlpha),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius
                    )
                    onDrawBehind {
                        drawCircle(
                            brush = glowBrush,
                            center = center,
                            radius = radius
                        )
                    }
                }
                .border(1.dp, rimBrush, popoverShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("chat_overflow_glass_popover")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                // Compact header strip identifying active chat & status
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(palette.outgoingBubbleBrush)
                            .border(0.8.dp, themeAccent.copy(alpha = 0.45f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (chat.isGroup) Icons.Rounded.Group else Icons.Rounded.Forum,
                            contentDescription = null,
                            tint = palette.onOutgoingBubble,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = chat.groupName?.takeIf { it.isNotBlank() }
                                ?: if (chat.isGroup) "Group Chat" else "Direct Chat",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = if (isNothing) morganDisplayFont() else MaterialTheme.typography.bodyMedium.fontFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 15.sp
                            ),
                            color = textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = statusLine,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    lineHeight = 12.sp
                                ),
                                color = textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isChatMuted) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsOff,
                                    contentDescription = null,
                                    tint = muteTint,
                                    modifier = Modifier.size(10.dp)
                                )
                            }
                            if (isChatLocked) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = lockTint,
                                    modifier = Modifier.size(10.dp)
                                )
                            }
                        }
                    }
                }

                // Dual segmented quick actions (Search | Mute)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OverflowQuickTile(
                        icon = Icons.Rounded.Search,
                        label = if (isSearchOpen) "Close" else "Search",
                        isActive = isSearchOpen,
                        isNothing = isNothing,
                        isLight = isLight,
                        iconTint = searchTint,
                        wellBg = wellBg,
                        wellBorder = wellBorder,
                        chipSurface = nothingTokens.surfaceElevated,
                        textColor = textPrimary,
                        cornerRadius = innerRadius,
                        onClick = onToggleSearch,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("header_pill_search")
                    )
                    OverflowQuickTile(
                        icon = if (isChatMuted) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
                        label = if (isChatMuted) "Unmute" else "Mute",
                        isActive = isChatMuted,
                        isNothing = isNothing,
                        isLight = isLight,
                        iconTint = muteTint,
                        wellBg = wellBg,
                        wellBorder = wellBorder,
                        chipSurface = nothingTokens.surfaceElevated,
                        textColor = textPrimary,
                        cornerRadius = innerRadius,
                        onClick = onToggleMute,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("header_pill_mute")
                    )
                }

                HorizontalDivider(
                    color = dividerColor,
                    thickness = 0.7.dp,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                )

                // View Profile / Group Info
                if (chat.isGroup || !chat.isDemoChat) {
                    OverflowMenuRow(
                        icon = if (chat.isGroup) Icons.Outlined.Group else Icons.Outlined.PersonOutline,
                        label = if (chat.isGroup) "Group Info" else "View Profile",
                        iconTint = profileTint,
                        isNothing = isNothing,
                        isLight = isLight,
                        chipSurface = nothingTokens.surfaceElevated,
                        chipBorderColor = nothingTokens.hairline,
                        textColor = textPrimary,
                        rowRadius = innerRadius,
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = textMuted.copy(alpha = 0.75f),
                                modifier = Modifier.size(16.dp)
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
                        iconTint = djTint,
                        isNothing = isNothing,
                        isLight = isLight,
                        chipSurface = nothingTokens.surfaceElevated,
                        chipBorderColor = nothingTokens.hairline,
                        textColor = textPrimary,
                        rowRadius = innerRadius,
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = textMuted.copy(alpha = 0.75f),
                                modifier = Modifier.size(16.dp)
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
                    iconTint = pinTint,
                    isNothing = isNothing,
                    isLight = isLight,
                    chipSurface = nothingTokens.surfaceElevated,
                    chipBorderColor = nothingTokens.hairline,
                    textColor = textPrimary,
                    rowRadius = innerRadius,
                    trailing = if (hasPinnedMessage) {
                        {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = pinTint.copy(alpha = 0.16f),
                                border = BorderStroke(0.6.dp, pinTint.copy(alpha = 0.36f))
                            ) {
                                Text(
                                    text = "On",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = pinTint,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.5.dp)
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
                    iconTint = lockTint,
                    isNothing = isNothing,
                    isLight = isLight,
                    chipSurface = nothingTokens.surfaceElevated,
                    chipBorderColor = nothingTokens.hairline,
                    textColor = textPrimary,
                    rowRadius = innerRadius,
                    trailing = {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isChatLocked) lockTint.copy(alpha = 0.18f) else wellBg,
                            border = BorderStroke(
                                0.6.dp,
                                if (isChatLocked) lockTint.copy(alpha = 0.42f) else wellBorder
                            )
                        ) {
                            Text(
                                text = if (isChatLocked) "On" else "Off",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = if (isChatLocked) lockTint else textMuted,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.5.dp)
                            )
                        }
                    },
                    onClick = onToggleLock,
                    modifier = Modifier.testTag("header_pill_lock")
                )

                // Chat Theme with compact live swatch pill
                OverflowMenuRow(
                    icon = Icons.Outlined.Palette,
                    label = "Chat Theme",
                    iconTint = themeIconTint,
                    isNothing = isNothing,
                    isLight = isLight,
                    chipSurface = nothingTokens.surfaceElevated,
                    chipBorderColor = nothingTokens.hairline,
                    textColor = textPrimary,
                    rowRadius = innerRadius,
                    trailing = {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = wellBg,
                            border = BorderStroke(0.6.dp, themeAccent.copy(alpha = 0.30f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(start = 4.dp, end = 7.dp, top = 2.dp, bottom = 2.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(11.dp)
                                        .clip(CircleShape)
                                        .background(palette.outgoingBubbleBrush)
                                        .border(0.6.dp, themeAccent.copy(alpha = 0.55f), CircleShape)
                                )
                                Text(
                                    text = themeShortName,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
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

                // Per-chat Backdrop Studio shortcut
                if (onOpenBackdropPicker != null) {
                    OverflowMenuRow(
                        icon = Icons.Outlined.Wallpaper,
                        label = "Backdrop",
                        iconTint = themeIconTint,
                        isNothing = isNothing,
                        isLight = isLight,
                        chipSurface = nothingTokens.surfaceElevated,
                        chipBorderColor = nothingTokens.hairline,
                        textColor = textPrimary,
                        rowRadius = innerRadius,
                        trailing = activeBackdropLabel?.takeIf { it.isNotBlank() }?.let { label ->
                            {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = wellBg,
                                    border = BorderStroke(0.6.dp, wellBorder)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = textMuted,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.5.dp)
                                    )
                                }
                            }
                        },
                        onClick = onOpenBackdropPicker,
                        modifier = Modifier.testTag("chat_backdrop_picker_button")
                    )
                }

                // Destructive action footer with full 48.dp touch target
                if (!isAdminSpectating) {
                    Spacer(modifier = Modifier.height(2.dp))
                    val deleteShape = remember(innerRadius) { RoundedCornerShape(innerRadius) }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .morganBounceClick(
                                pressedScale = 0.97f,
                                haptic = true,
                                playSound = false,
                                onClick = onDeleteChat
                            )
                            .testTag("conversation_menu_delete_chat"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(38.dp)
                                .padding(horizontal = 2.dp)
                                .clip(deleteShape)
                                .background(destructiveBg)
                                .border(0.7.dp, destructiveBorder, deleteShape)
                                .padding(horizontal = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = destructiveTint,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isExitAndDelete) "Exit & Delete" else "Delete Chat",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = destructiveTint,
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
    isNothing: Boolean,
    isLight: Boolean,
    iconTint: Color,
    wellBg: Color,
    wellBorder: Color,
    chipSurface: Color,
    textColor: Color,
    cornerRadius: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tileShape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val bgBrush = remember(isActive, isLight, iconTint, wellBg) {
        if (isActive) {
            Brush.verticalGradient(
                listOf(
                    iconTint.copy(alpha = if (isLight) 0.16f else 0.24f),
                    iconTint.copy(alpha = if (isLight) 0.08f else 0.12f)
                )
            )
        } else {
            Brush.verticalGradient(listOf(wellBg, wellBg.copy(alpha = wellBg.alpha * 0.75f)))
        }
    }
    val borderColor = if (isActive) iconTint.copy(alpha = 0.55f) else wellBorder
    val badgeBg = if (isNothing) {
        if (isActive) iconTint.copy(alpha = if (isLight) 0.16f else 0.18f) else chipSurface
    } else {
        iconTint.copy(alpha = if (isActive) 0.24f else 0.15f)
    }

    Box(
        modifier = modifier
            .height(52.dp)
            .clip(tileShape)
            .background(bgBrush, tileShape)
            .border(0.8.dp, borderColor, tileShape)
            .morganBounceClick(pressedScale = 0.95f, haptic = true, playSound = false, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(23.dp)
                    .clip(CircleShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(14.dp)
                )
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.5.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                    lineHeight = 12.sp
                ),
                color = if (isActive) iconTint else textColor.copy(alpha = 0.92f),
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
    iconTint: Color,
    isNothing: Boolean,
    isLight: Boolean,
    chipSurface: Color,
    chipBorderColor: Color,
    textColor: Color,
    rowRadius: androidx.compose.ui.unit.Dp,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chipBg = when {
        isNothing -> chipSurface
        isLight -> iconTint.copy(alpha = 0.13f)
        else -> iconTint.copy(alpha = 0.17f)
    }
    val chipBorder = if (isNothing) chipBorderColor else iconTint.copy(alpha = if (isLight) 0.18f else 0.24f)
    val rowShape = remember(rowRadius) { RoundedCornerShape(rowRadius) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(rowShape)
            .morganBounceClick(pressedScale = 0.97f, haptic = true, playSound = false, onClick = onClick)
            .padding(horizontal = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(27.dp)
                .clip(CircleShape)
                .background(chipBg)
                .border(0.6.dp, chipBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(15.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) {
            Spacer(modifier = Modifier.width(6.dp))
            trailing()
        }
    }
}
