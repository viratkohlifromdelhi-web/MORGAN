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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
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
import androidx.compose.ui.draw.drawWithCache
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.ChatRoom
import com.example.data.MorganChatTheme
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.GeistSansFontFamily
import com.example.ui.theme.NothingDarkTokens
import com.example.ui.theme.NothingLightTokens
import com.example.ui.theme.NothingSignalRed
import com.example.ui.theme.buildChatColors
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.morganDisplayFont
import com.example.ui.theme.withTabularDigits

private val PopoverCrimsonDark = Color(0xFFFF453A)
private val PopoverCrimsonLight = Color(0xFFD71921)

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
    onOpenRoomDj: (() -> Unit)? = null,
    onDeleteChat: () -> Unit
) {
    BackHandler(onBack = onDismiss)

    val entrance = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        entrance.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing)
        )
    }

    val density = LocalDensity.current
    val palette = remember(chatTheme) { buildChatColors(chatTheme) }
    val isLight = chatTheme.isLight
    val isNothing = palette.isNothing
    val isNothingDark = isNothing && !isLight
    val isNothingLight = isNothing && isLight
    val themeAccent = palette.displayAccent

    val topSurface = remember(chatTheme, isLight, isNothing) {
        when {
            isNothingLight -> NothingLightTokens.surfaceCard
            isNothingDark -> Color(0xFF141418)
            isLight -> lerp(palette.opaqueBarBg, themeAccent, 0.05f)
            else -> lerp(palette.opaqueBarBg, themeAccent, 0.14f)
        }
    }
    val bottomSurface = remember(chatTheme, isLight, isNothing) {
        when {
            isNothingLight -> Color(0xFFF9F9F6)
            isNothingDark -> Color(0xFF111115)
            isLight -> lerp(palette.chatFeedCanvas, Color.White, 0.72f)
            else -> lerp(palette.chatFeedCanvas, palette.opaqueBarBg, 0.52f)
        }
    }
    val popoverBaseColor = bottomSurface.copy(alpha = 1f)
    val containerBrush = Brush.verticalGradient(
        colors = listOf(
            topSurface.copy(alpha = if (isLight || isNothingDark) 0.99f else 0.97f),
            bottomSurface.copy(alpha = if (isLight || isNothingDark) 0.99f else 0.98f)
        )
    )
    val rimBrush = when {
        isNothingLight -> Brush.verticalGradient(listOf(NothingLightTokens.hairline, NothingLightTokens.hairline))
        isNothingDark -> Brush.verticalGradient(listOf(Color(0xFF2A2A32), Color(0xFF23232A)))
        else -> Brush.verticalGradient(
            colors = listOf(
                themeAccent.copy(alpha = if (isLight) 0.34f else 0.44f),
                if (isLight) Color.Black.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.12f)
            )
        )
    }
    val textPrimary = when {
        isNothingLight -> NothingLightTokens.inkPrimary
        isNothingDark -> NothingDarkTokens.inkPrimary
        isLight -> Color(0xFF111113)
        else -> Color(0xFFF6F7FA)
    }
    val textMuted = when {
        isNothingLight -> NothingLightTokens.inkSecondary
        isNothingDark -> Color(0xFFB4B4BE)
        isLight -> Color(0xFF4C4C52)
        else -> Color(0xFFA6B0C2)
    }
    val dividerColor = when {
        isNothingLight -> NothingLightTokens.hairline.copy(alpha = 0.85f)
        isNothingDark -> Color(0xFF2A2A32)
        isLight -> themeAccent.copy(alpha = 0.12f)
        else -> Color.White.copy(alpha = 0.08f)
    }
    val wellBg = when {
        isNothingLight -> NothingLightTokens.bgBase
        isNothingDark -> Color(0xFF1D1D24)
        isLight -> Color.Black.copy(alpha = 0.045f)
        else -> Color.White.copy(alpha = 0.06f)
    }
    val wellBorder = when {
        isNothingLight -> NothingLightTokens.hairline
        isNothingDark -> Color(0xFF2E2E36)
        isLight -> Color.Black.copy(alpha = 0.09f)
        else -> Color.White.copy(alpha = 0.10f)
    }

    val nothingInk = if (isLight) NothingLightTokens.inkPrimary else Color(0xFFFFFFFF)
    val nothingRed = if (isLight) NothingSignalRed else PopoverCrimsonDark
    val statusGreen = if (isLight) Color(0xFF0E9F6E) else Color(0xFF34D399)
    val searchTint = when {
        isNothing -> if (isSearchOpen) nothingRed else nothingInk
        isLight -> Color(0xFF1D4ED8)
        else -> Color(0xFF60A5FA)
    }
    val muteTint = when {
        isNothing -> if (isChatMuted) nothingRed else nothingInk
        isLight -> Color(0xFFA4660E)
        else -> Color(0xFFF5B65A)
    }
    val profileTint = when {
        isNothing -> nothingInk
        isLight -> Color(0xFF0E9F6E)
        else -> Color(0xFF34D399)
    }
    val djTint = when {
        isNothing -> nothingInk
        isLight -> Color(0xFFC25617)
        else -> Color(0xFFFF9E64)
    }
    val pinTint = when {
        isNothing -> if (hasPinnedMessage) nothingRed else nothingInk
        isLight -> Color(0xFF1D4ED8)
        else -> Color(0xFF60A5FA)
    }
    val lockTint = when {
        isNothing -> if (isChatLocked) nothingRed else nothingInk
        isLight -> Color(0xFF5848C4)
        else -> Color(0xFF9FA0FF)
    }
    val themeIconTint = if (isNothing) nothingRed else themeAccent
    val destructiveTint = if (isLight) PopoverCrimsonLight else PopoverCrimsonDark
    val destructiveBg = destructiveTint.copy(alpha = if (isLight) 0.07f else 0.13f)
    val destructiveBorder = destructiveTint.copy(alpha = if (isLight) 0.24f else 0.28f)

    val themeShortName = when (chatTheme) {
        MorganChatTheme.MIDNIGHT_CARNIVAL -> "Valley"
        MorganChatTheme.ESPRESSO_DARK -> "Storm"
        MorganChatTheme.OAT_LIGHT -> "Paper"
        MorganChatTheme.SAKURA_DUSK -> "Sakura"
        MorganChatTheme.MATCHA_PAPER -> "Matcha"
        MorganChatTheme.OCEAN_ABYSS -> "Abyss"
        MorganChatTheme.AMBER_VINYL -> "Amber"
        MorganChatTheme.NOTHING -> "DARK"
        MorganChatTheme.NOTHING_LIGHT -> "LIGHT"
    }
    val statusLine = buildString {
        append(if (isNothing) (if (chat.isGroup) "GROUP" else "DIRECT") else (if (chat.isGroup) "Group chat" else "Direct chat"))
        if (isChatMuted) append(if (isNothing) " · MUTED" else " · Muted")
        if (isChatLocked) append(if (isNothing) " · LOCKED" else " · Locked")
    }
    val hasActiveAlertState = isChatMuted || isChatLocked

    val popoverShape = RoundedCornerShape(if (isNothing) 18.dp else 20.dp)
    val scrimAlpha = (if (isLight) 0.14f else 0.28f) * entrance.value
    val topInsetPx = WindowInsets.statusBars.union(WindowInsets.displayCutout).getTop(density)
    val bottomInsetPx = WindowInsets.navigationBars.union(WindowInsets.ime).getBottom(density)
    val minSafeTopPx = topInsetPx + with(density) { 8.dp.roundToPx() }
    val clampedAnchorTopPx = anchorTopPx.coerceAtLeast(minSafeTopPx)
    val anchorTopDp = with(density) { clampedAnchorTopPx.toDp() }
    val bottomInsetDp = with(density) { bottomInsetPx.toDp() }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(40f)
            .background(Color.Black.copy(alpha = scrimAlpha))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    ) {
        val maxPopoverHeight = (maxHeight - anchorTopDp - bottomInsetDp - 14.dp).coerceAtLeast(180.dp)

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = anchorTopDp, end = 12.dp, bottom = 12.dp)
                .width(248.dp)
                .heightIn(max = maxPopoverHeight)
                .graphicsLayer {
                    val progress = entrance.value
                    val scale = 0.92f + (0.08f * progress)
                    scaleX = scale
                    scaleY = scale
                    alpha = progress
                    transformOrigin = TransformOrigin(0.92f, 0.0f)
                    shape = popoverShape
                    clip = true
                    shadowElevation = if (isLight) 8.dp.toPx() * progress else 4.dp.toPx() * progress
                }
                .background(popoverBaseColor)
                .background(containerBrush)
                .then(
                    if (!isNothing) {
                        Modifier.drawWithCache {
                            val glowCenter = Offset(size.width * 0.88f, size.height * 0.04f)
                            val glowRadius = size.width * 0.78f
                            val glowBrush = Brush.radialGradient(
                                colors = listOf(
                                    themeAccent.copy(alpha = if (isLight) 0.11f else 0.18f),
                                    Color.Transparent
                                ),
                                center = glowCenter,
                                radius = glowRadius
                            )
                            onDrawBehind {
                                drawCircle(
                                    brush = glowBrush,
                                    center = glowCenter,
                                    radius = glowRadius
                                )
                            }
                        }
                    } else {
                        Modifier
                    }
                )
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
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                // Compact header strip identifying active chat & live dot status
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(if (isNothing) 9.dp else 15.dp))
                            .background(
                                if (isNothingLight) NothingLightTokens.bgBase
                                else if (isNothingDark) Color(0xFF1E1E24)
                                else Color.Transparent
                            )
                            .then(
                                if (!isNothing) Modifier.background(palette.outgoingBubbleBrush)
                                else Modifier
                            )
                            .border(
                                0.8.dp,
                                if (isNothing) wellBorder else themeAccent.copy(alpha = 0.45f),
                                RoundedCornerShape(if (isNothing) 9.dp else 15.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (chat.isGroup) Icons.Rounded.Group else Icons.Rounded.Forum,
                            contentDescription = null,
                            tint = if (isNothing) textPrimary else palette.onOutgoingBubble,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = chat.groupName?.takeIf { it.isNotBlank() }
                                ?: if (chat.isGroup) "Group Chat" else "Direct Chat",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = if (isNothing) GeistSansFontFamily else morganDisplayFont(),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 16.sp
                            ),
                            color = textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(if (hasActiveAlertState) nothingRed else statusGreen)
                            )
                            Text(
                                text = statusLine,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = if (isNothing) GeistMonoFontFamily else MaterialTheme.typography.labelSmall.fontFamily,
                                    fontSize = 9.5.sp,
                                    letterSpacing = if (isNothing) 0.4.sp else 0.sp,
                                    lineHeight = 12.sp
                                ).withTabularDigits(),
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

                // Dual segmented hardware quick actions (Search | Mute)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp, vertical = 6.dp),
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
                        isNothing = isNothing,
                        isLight = isLight,
                        iconTint = muteTint,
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
                    thickness = 0.85.dp,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )

                // Group 1: Info & Room Audio
                if (chat.isGroup || !chat.isDemoChat) {
                    OverflowMenuRow(
                        icon = if (chat.isGroup) Icons.Outlined.Group else Icons.Outlined.PersonOutline,
                        label = if (chat.isGroup) "Group Info" else "View Profile",
                        iconTint = profileTint,
                        isNothing = isNothing,
                        isLight = isLight,
                        textColor = textPrimary,
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = textMuted.copy(alpha = 0.80f),
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        onClick = onOpenProfileOrGroupInfo,
                        modifier = Modifier.testTag(
                            if (chat.isGroup) "header_pill_group_info" else "header_pill_view_profile"
                        )
                    )
                }

                if (onOpenRoomDj != null) {
                    if (chat.isGroup || !chat.isDemoChat) {
                        HorizontalDivider(
                            color = dividerColor.copy(alpha = 0.45f),
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(start = 44.dp, end = 8.dp)
                        )
                    }
                    OverflowMenuRow(
                        icon = Icons.Rounded.MusicNote,
                        label = "Room DJ & Vault",
                        iconTint = djTint,
                        isNothing = isNothing,
                        isLight = isLight,
                        textColor = textPrimary,
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = textMuted.copy(alpha = 0.80f),
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        onClick = onOpenRoomDj,
                        modifier = Modifier.testTag("header_overflow_room_dj")
                    )
                }

                if (chat.isGroup || !chat.isDemoChat || onOpenRoomDj != null) {
                    HorizontalDivider(
                        color = dividerColor,
                        thickness = 0.85.dp,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                // Group 2: Pinned, Lock & Theme Controls
                OverflowMenuRow(
                    icon = Icons.Outlined.PushPin,
                    label = if (hasPinnedMessage) "Pinned Messages" else "Pin Message",
                    iconTint = pinTint,
                    isNothing = isNothing,
                    isLight = isLight,
                    textColor = textPrimary,
                    trailing = if (hasPinnedMessage) {
                        {
                            OverflowStatePill(
                                label = "ON",
                                isActive = true,
                                activeColor = pinTint,
                                wellBg = wellBg,
                                wellBorder = wellBorder,
                                mutedInk = textMuted
                            )
                        }
                    } else null,
                    onClick = onPinnedMessages,
                    modifier = Modifier.testTag("header_pill_pin")
                )

                HorizontalDivider(
                    color = dividerColor.copy(alpha = 0.45f),
                    thickness = 0.5.dp,
                    modifier = Modifier.padding(start = 44.dp, end = 8.dp)
                )

                OverflowMenuRow(
                    icon = if (isChatLocked) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                    label = if (isChatLocked) "Chat Lock" else "Lock Chat",
                    iconTint = lockTint,
                    isNothing = isNothing,
                    isLight = isLight,
                    textColor = textPrimary,
                    trailing = {
                        OverflowStatePill(
                            label = if (isChatLocked) "ON" else "OFF",
                            isActive = isChatLocked,
                            activeColor = lockTint,
                            wellBg = wellBg,
                            wellBorder = wellBorder,
                            mutedInk = textMuted
                        )
                    },
                    onClick = onToggleLock,
                    modifier = Modifier.testTag("header_pill_lock")
                )

                HorizontalDivider(
                    color = dividerColor.copy(alpha = 0.45f),
                    thickness = 0.5.dp,
                    modifier = Modifier.padding(start = 44.dp, end = 8.dp)
                )

                OverflowMenuRow(
                    icon = Icons.Outlined.Palette,
                    label = "Chat Theme",
                    iconTint = themeIconTint,
                    isNothing = isNothing,
                    isLight = isLight,
                    textColor = textPrimary,
                    trailing = {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = wellBg,
                            border = BorderStroke(0.75.dp, if (isNothing) wellBorder else themeAccent.copy(alpha = 0.32f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(start = 5.dp, end = 8.dp, top = 2.5.dp, bottom = 2.5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(palette.outgoingBubbleBrush)
                                        .border(0.6.dp, themeAccent.copy(alpha = 0.55f), CircleShape)
                                )
                                Text(
                                    text = themeShortName,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = if (isNothing) GeistMonoFontFamily else MaterialTheme.typography.labelSmall.fontFamily,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = if (isNothing) 0.3.sp else 0.sp
                                    ).withTabularDigits(),
                                    color = textPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    },
                    onClick = onOpenChatTheme,
                    modifier = Modifier.testTag("chat_theme_switch_button")
                )

                // Group 3: Destructive action footer with full 48.dp touch target
                if (!isAdminSpectating) {
                    HorizontalDivider(
                        color = dividerColor,
                        thickness = 0.85.dp,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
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
                                .height(40.dp)
                                .padding(horizontal = 2.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(destructiveBg)
                                .border(0.8.dp, destructiveBorder, RoundedCornerShape(11.dp))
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
                                    fontFamily = GeistSansFontFamily,
                                    fontSize = 13.sp,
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
private fun OverflowStatePill(
    label: String,
    isActive: Boolean,
    activeColor: Color,
    wellBg: Color,
    wellBorder: Color,
    mutedInk: Color
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (isActive) activeColor.copy(alpha = 0.14f) else wellBg,
        border = BorderStroke(
            0.7.dp,
            if (isActive) activeColor.copy(alpha = 0.40f) else wellBorder
        )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(4.5.dp)
                    .clip(CircleShape)
                    .background(if (isActive) activeColor else mutedInk.copy(alpha = 0.45f))
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = GeistMonoFontFamily,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.3.sp
                ).withTabularDigits(),
                color = if (isActive) activeColor else mutedInk,
                maxLines = 1
            )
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
    textColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tileShape = RoundedCornerShape(if (isNothing) 11.dp else 13.dp)
    val bgBrush = if (isActive) {
        Brush.verticalGradient(
            listOf(
                iconTint.copy(alpha = if (isLight) 0.14f else 0.22f),
                iconTint.copy(alpha = if (isLight) 0.07f else 0.12f)
            )
        )
    } else {
        Brush.verticalGradient(listOf(wellBg, wellBg))
    }
    val borderColor = if (isActive) iconTint.copy(alpha = 0.50f) else wellBorder
    val badgeBg = when {
        isNothing && isLight -> if (isActive) iconTint.copy(alpha = 0.14f) else NothingLightTokens.surfaceCard
        isNothing -> if (isActive) iconTint.copy(alpha = 0.18f) else Color(0xFF141418)
        else -> iconTint.copy(alpha = if (isActive) 0.22f else 0.14f)
    }

    Box(
        modifier = modifier
            .height(54.dp)
            .clip(tileShape)
            .background(bgBrush, tileShape)
            .border(0.85.dp, borderColor, tileShape)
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
                    .size(25.dp)
                    .clip(CircleShape)
                    .background(badgeBg)
                    .border(
                        0.65.dp,
                        if (isActive) iconTint.copy(alpha = 0.35f) else wellBorder,
                        CircleShape
                    ),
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
                    fontFamily = GeistSansFontFamily,
                    fontSize = 11.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                    lineHeight = 13.sp
                ),
                color = if (isActive) iconTint else textColor,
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
    textColor: Color,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chipBg = when {
        isNothing && isLight -> NothingLightTokens.bgBase
        isNothing -> Color(0xFF1E1E24)
        isLight -> iconTint.copy(alpha = 0.12f)
        else -> iconTint.copy(alpha = 0.16f)
    }
    val chipBorder = when {
        isNothing && isLight -> NothingLightTokens.hairline.copy(alpha = 0.85f)
        isNothing -> Color(0xFF2E2E36)
        else -> iconTint.copy(alpha = if (isLight) 0.18f else 0.24f)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(if (isNothing) 10.dp else 12.dp))
            .morganBounceClick(pressedScale = 0.97f, haptic = true, playSound = false, onClick = onClick)
            .padding(horizontal = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(chipBg)
                .border(0.75.dp, chipBorder, CircleShape),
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
                fontFamily = GeistSansFontFamily,
                fontSize = 13.5.sp,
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
