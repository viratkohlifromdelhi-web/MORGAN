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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import com.example.ui.theme.NothingDarkTokens
import com.example.ui.theme.NothingLightTokens
import com.example.ui.theme.NothingSignalRed
import com.example.ui.theme.buildChatColors
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.morganDisplayFont

private val PopoverCrimsonDark = Color(0xFFFF6B7D)
private val PopoverCrimsonLight = Color(0xFFC92E42)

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
            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)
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
            isNothingDark -> Color(0xFF0C0C0E)
            isLight -> lerp(palette.opaqueBarBg, themeAccent, 0.06f)
            else -> lerp(palette.opaqueBarBg, themeAccent, 0.14f)
        }
    }
    val bottomSurface = remember(chatTheme, isLight, isNothing) {
        when {
            isNothingLight -> Color(0xFFF6F6F2)
            isNothingDark -> Color(0xFF040405)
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
        isNothingLight -> Brush.verticalGradient(listOf(Color(0xFFCFCFC7), Color(0xFFBDBDB5)))
        isNothingDark -> Brush.verticalGradient(listOf(Color(0xFF3E3E44), Color(0xFF26262A)))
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
        isLight -> Color(0xFF1A1614)
        else -> Color(0xFFF6F7FA)
    }
    val textMuted = when {
        isNothingLight -> NothingLightTokens.inkSecondary
        isNothingDark -> Color(0xFF9A9AA0)
        isLight -> Color(0xFF635A52)
        else -> Color(0xFFA6B0C2)
    }
    val dividerColor = when {
        isNothingLight -> Color(0xFFE0E0DA)
        isNothingDark -> Color(0xFF222226)
        isLight -> themeAccent.copy(alpha = 0.12f)
        else -> Color.White.copy(alpha = 0.08f)
    }
    val wellBg = when {
        isNothingLight -> Color(0xFFEFEEEA)
        isNothingDark -> Color(0xFF131316)
        isLight -> Color.Black.copy(alpha = 0.045f)
        else -> Color.White.copy(alpha = 0.055f)
    }
    val wellBorder = when {
        isNothingLight -> NothingLightTokens.hairline
        isNothingDark -> Color(0xFF2B2B30)
        isLight -> Color.Black.copy(alpha = 0.09f)
        else -> Color.White.copy(alpha = 0.09f)
    }

    // Distinct color-coded icon accents per action (monochrome + Signal Red in Nothing OS)
    val nothingInk = if (isLight) NothingLightTokens.inkPrimary else Color(0xFFF5F5F7)
    val searchTint = when {
        isNothing -> nothingInk
        isLight -> Color(0xFF1B6EA5)
        else -> Color(0xFF5CC8FF)
    }
    val muteTint = when {
        isNothing -> if (isChatMuted) NothingSignalRed else nothingInk
        isLight -> Color(0xFFA4660E)
        else -> Color(0xFFF5B65A)
    }
    val profileTint = when {
        isNothing -> nothingInk
        isLight -> Color(0xFF1A7A54)
        else -> Color(0xFF58D6A3)
    }
    val djTint = when {
        isNothing -> nothingInk
        isLight -> Color(0xFFC25617)
        else -> Color(0xFFFF9E64)
    }
    val pinTint = when {
        isNothing -> if (hasPinnedMessage) NothingSignalRed else nothingInk
        isLight -> Color(0xFFA26D0A)
        else -> Color(0xFFF7C968)
    }
    val lockTint = when {
        isNothing -> if (isChatLocked) NothingSignalRed else nothingInk
        isLight -> Color(0xFF5848C4)
        else -> Color(0xFF9FA0FF)
    }
    val themeIconTint = if (isNothing) NothingSignalRed else themeAccent
    val destructiveTint = if (isLight) PopoverCrimsonLight else PopoverCrimsonDark
    val destructiveBg = destructiveTint.copy(
        alpha = when {
            isLight -> 0.08f
            isNothingDark -> 0.12f
            else -> 0.11f
        }
    )
    val destructiveBorder = destructiveTint.copy(alpha = if (isLight) 0.24f else 0.26f)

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

    val popoverShape = RoundedCornerShape(if (isNothing) 16.dp else 20.dp)
    val scrimAlpha = (if (isLight) 0.12f else 0.28f) * entrance.value
    val anchorTopDp = with(density) { anchorTopPx.coerceAtLeast(0).toDp() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(40f)
            .background(Color(0xFF141416).copy(alpha = scrimAlpha))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .navigationBarsPadding()
                .padding(top = anchorTopDp, end = 10.dp, bottom = 12.dp)
                .width(236.dp)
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
                    val glowCenter = Offset(size.width * 0.88f, size.height * 0.04f)
                    val glowRadius = size.width * 0.78f
                    val glowBrush = Brush.radialGradient(
                        colors = listOf(
                            themeAccent.copy(
                                alpha = when {
                                    isNothingLight -> 0.07f
                                    isNothingDark -> 0.14f
                                    isLight -> 0.12f
                                    else -> 0.20f
                                }
                            ),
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
                        textColor = textPrimary,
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
                        textColor = textPrimary,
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
                    textColor = textPrimary,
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
                    textColor = textPrimary,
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
                    textColor = textPrimary,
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

                // Destructive action footer with full 48.dp touch target
                if (!isAdminSpectating) {
                    Spacer(modifier = Modifier.height(2.dp))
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
                                .clip(RoundedCornerShape(if (isNothing) 10.dp else 12.dp))
                                .background(destructiveBg)
                                .border(
                                    0.7.dp,
                                    destructiveBorder,
                                    RoundedCornerShape(if (isNothing) 10.dp else 12.dp)
                                )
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
    textColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tileShape = RoundedCornerShape(if (isNothing) 10.dp else 13.dp)
    val bgBrush = if (isActive) {
        Brush.verticalGradient(
            listOf(iconTint.copy(alpha = if (isLight) 0.16f else 0.24f), iconTint.copy(alpha = if (isLight) 0.08f else 0.12f))
        )
    } else {
        Brush.verticalGradient(listOf(wellBg, wellBg.copy(alpha = wellBg.alpha * 0.75f)))
    }
    val borderColor = if (isActive) iconTint.copy(alpha = 0.55f) else wellBorder
    val badgeBg = when {
        isNothing && isLight -> if (isActive) iconTint.copy(alpha = 0.16f) else Color(0xFFE3E3DC)
        isNothing -> if (isActive) NothingSignalRed.copy(alpha = 0.18f) else Color(0xFF1D1D22)
        else -> iconTint.copy(alpha = if (isActive) 0.24f else 0.15f)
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
    textColor: Color,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chipBg = when {
        isNothing && isLight -> Color(0xFFECECE6)
        isNothing -> Color(0xFF18181C)
        isLight -> iconTint.copy(alpha = 0.13f)
        else -> iconTint.copy(alpha = 0.17f)
    }
    val chipBorder = when {
        isNothing && isLight -> NothingLightTokens.hairline
        isNothing -> Color(0xFF2E2E34)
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
