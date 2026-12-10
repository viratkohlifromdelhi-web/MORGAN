package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ChatWallpaper
import com.example.data.FeedbackManager
import com.example.ui.theme.CandyAcidLime
import com.example.ui.theme.CandyCanvas
import com.example.ui.theme.CandyOrange
import com.example.ui.theme.MorganThemeDefaults
import com.example.ui.theme.NoirCanvas
import com.example.ui.theme.NoirCrimsonGlow
import com.example.ui.theme.NoirCrimsonMid
import com.example.ui.theme.NoirCrimsonTop
import com.example.ui.theme.NoirGradientAmber
import com.example.ui.theme.NoirGradientPurple
import com.example.ui.theme.NoirMidnightMid
import com.example.ui.theme.NoirMidnightTop
import com.example.ui.theme.NoirVioletMid
import com.example.ui.theme.NoirVioletTop
import com.example.ui.theme.PastelLavender
import com.example.ui.theme.PastelMint
import com.example.ui.theme.PastelPink
import com.example.ui.theme.PastelSky
import com.example.ui.theme.PastelYellow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class WorkspaceNavTab {
    CHATS,
    WORLD,
    GROUPS,
    PROFILE
}

/**
 * Custom Canvas scalloped neon-lime sticker badge inspired by editorial/pop date seals.
 */
@Composable
fun ScallopedStickerBadge(
    label: String,
    modifier: Modifier = Modifier,
    tiltDegrees: Float = -2.2f,
    compact: Boolean = true
) {
    val chatColors = MorganThemeDefaults.chatColors
    val fillColor = chatColors.scallopedBadgeBg
    val inkColor = chatColors.scallopedBadgeText
    val strokeColor = if (chatColors.isNoirDark) Color(0xFF0B0B0E) else Color(0xFF141806)

    Box(
        modifier = modifier
            .rotate(tiltDegrees),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier.matchParentSize()
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val rx = size.width / 2f - 2f
            val ry = size.height / 2f - 2f
            val lobes = if (compact) 16 else 18
            val amplitude = if (compact) 0.085f else 0.075f
            val steps = 144

            val path = Path()
            for (i in 0..steps) {
                val theta = (i.toFloat() / steps.toFloat()) * (2f * PI.toFloat())
                val wave = 1f + amplitude * sin(lobes * theta)
                val x = cx + rx * wave * cos(theta)
                val y = cy + ry * wave * sin(theta)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()

            drawPath(path = path, color = fillColor)
            drawPath(
                path = path,
                color = strokeColor.copy(alpha = 0.22f),
                style = Stroke(width = 1.6f)
            )
        }

        Text(
            text = label.uppercase(),
            style = if (compact) {
                MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.ExtraBold
                )
            } else {
                MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.ExtraBold
                )
            },
            color = inkColor,
            maxLines = 1,
            modifier = Modifier.padding(
                horizontal = if (compact) 16.dp else 22.dp,
                vertical = if (compact) 7.dp else 10.dp
            )
        )
    }
}

/**
 * Glowing multi-color pastel Voice Note Orb animated with rememberInfiniteTransition()
 * and live microphone/audio amplitude.
 */
@Composable
fun GlowingVoiceOrb(
    amplitudeFraction: Float,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp
) {
    val transition = rememberInfiniteTransition(label = "voice_orb")
    val orbitAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_orbit"
    )
    val breathe by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_breathe"
    )
    val smoothAmp by animateFloatAsState(
        targetValue = if (isActive) amplitudeFraction.coerceIn(0f, 1f) else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "orb_amp"
    )

    Canvas(
        modifier = modifier.size(size)
    ) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val baseRadius = this.size.minDimension * 0.34f * breathe * (1f + smoothAmp * 0.24f)
        val orbitDist = this.size.minDimension * (0.11f + smoothAmp * 0.06f)

        // Outer ambient halo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    PastelPink.copy(alpha = 0.42f + smoothAmp * 0.25f),
                    PastelLavender.copy(alpha = 0.26f),
                    Color.Transparent
                ),
                center = center,
                radius = this.size.minDimension * 0.54f
            ),
            radius = this.size.minDimension * 0.54f,
            center = center
        )

        // Orbiting pastel layers: Sky Blue, Acid Lime, Lavender, Pink
        val blobs = listOf(
            Triple(PastelSky, 0f, 0.96f),
            Triple(CandyAcidLime, (PI * 0.66).toFloat(), 0.88f),
            Triple(PastelLavender, (PI * 1.33).toFloat(), 0.94f),
            Triple(PastelPink, (PI * 1.8).toFloat(), 0.92f)
        )
        blobs.forEach { (color, phase, radiusFactor) ->
            val angle = orbitAngle + phase
            val blobCenter = Offset(
                x = center.x + cos(angle) * orbitDist,
                y = center.y + sin(angle) * orbitDist
            )
            val blobRadius = baseRadius * radiusFactor
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        color.copy(alpha = 0.88f),
                        color.copy(alpha = 0.32f),
                        Color.Transparent
                    ),
                    center = blobCenter,
                    radius = blobRadius * 1.25f
                ),
                radius = blobRadius * 1.25f,
                center = blobCenter
            )
        }

        // Luminous core sheen
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.88f),
                    PastelPink.copy(alpha = 0.65f),
                    NoirGradientPurple.copy(alpha = 0.28f),
                    Color.Transparent
                ),
                center = Offset(center.x - baseRadius * 0.14f, center.y - baseRadius * 0.14f),
                radius = baseRadius * 0.92f
            ),
            radius = baseRadius * 0.92f,
            center = center
        )
    }
}

/**
 * Floating 4-tab rounded-pill bottom navigation dock: Chats, World, Groups, and Profile.
 * Uses subtle spring transitions, haptic tick feedback, and crisp 1.dp hairline borders.
 */
@Composable
fun FloatingPillNavDock(
    activeTab: WorkspaceNavTab,
    onSelectTab: (WorkspaceNavTab) -> Unit,
    onNewChat: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val selectWithHaptic: (WorkspaceNavTab) -> Unit = { tab ->
        if (tab != activeTab) {
            FeedbackManager.playUiTap()
        }
        onSelectTab(tab)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = chatColors.dockBackground,
            shadowElevation = if (chatColors.isNoirDark) 0.dp else 4.dp,
            tonalElevation = 0.dp,
            border = BorderStroke(
                width = 0.5.dp,
                color = chatColors.dockBorder
            ),
            modifier = Modifier
                .height(56.dp)
                .testTag("floating_pill_nav_dock")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DockTabChip(
                    selected = activeTab == WorkspaceNavTab.CHATS,
                    label = stringResource(R.string.nav_tab_chats),
                    icon = if (activeTab == WorkspaceNavTab.CHATS) Icons.Rounded.ChatBubble else Icons.Outlined.ChatBubbleOutline,
                    onClick = { selectWithHaptic(WorkspaceNavTab.CHATS) },
                    modifier = Modifier.testTag("dock_tab_chats")
                )

                DockTabChip(
                    selected = activeTab == WorkspaceNavTab.WORLD,
                    label = stringResource(R.string.nav_tab_world),
                    icon = if (activeTab == WorkspaceNavTab.WORLD) Icons.Rounded.Public else Icons.Outlined.Public,
                    onClick = { selectWithHaptic(WorkspaceNavTab.WORLD) },
                    modifier = Modifier.testTag("dock_tab_world")
                )

                DockTabChip(
                    selected = activeTab == WorkspaceNavTab.GROUPS,
                    label = stringResource(R.string.nav_tab_groups),
                    icon = if (activeTab == WorkspaceNavTab.GROUPS) Icons.Rounded.Groups else Icons.Outlined.Groups,
                    onClick = { selectWithHaptic(WorkspaceNavTab.GROUPS) },
                    modifier = Modifier.testTag("dock_tab_groups")
                )

                DockTabChip(
                    selected = activeTab == WorkspaceNavTab.PROFILE,
                    label = stringResource(R.string.nav_tab_profile),
                    icon = if (activeTab == WorkspaceNavTab.PROFILE) Icons.Rounded.Person else Icons.Outlined.PersonOutline,
                    onClick = { selectWithHaptic(WorkspaceNavTab.PROFILE) },
                    modifier = Modifier.testTag("dock_tab_profile")
                )
            }
        }
    }
}

/**
 * Sleek left Navigation Rail for Medium & Expanded screens (>= 600.dp, including Redmi Pad 2 Pro).
 * Keeps Chats, World, Groups, Profile, New Chat, and Ludo cleanly accessible with 48dp+ touch targets.
 */
@Composable
fun MorganNavigationRail(
    activeTab: WorkspaceNavTab,
    hasOngoingLudoRoom: Boolean,
    onSelectTab: (WorkspaceNavTab) -> Unit,
    onNewChat: () -> Unit,
    onOpenLudo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val selectWithHaptic: (WorkspaceNavTab) -> Unit = { tab ->
        if (tab != activeTab) {
            FeedbackManager.playUiTap()
        }
        onSelectTab(tab)
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        modifier = modifier
            .width(84.dp)
            .fillMaxHeight()
            .testTag("morgan_navigation_rail")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(vertical = 16.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Primary '+' New Chat Gradient FAB
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(chatColors.ctaGradientBrush)
                    .clickable {
                        FeedbackManager.playUiTap()
                        onNewChat()
                    }
                    .testTag("rail_new_chat_fab"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.chats_new_chat),
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            RailNavItem(
                selected = activeTab == WorkspaceNavTab.CHATS,
                label = stringResource(R.string.nav_tab_chats),
                icon = if (activeTab == WorkspaceNavTab.CHATS) Icons.Rounded.ChatBubble else Icons.Outlined.ChatBubbleOutline,
                onClick = { selectWithHaptic(WorkspaceNavTab.CHATS) },
                modifier = Modifier.testTag("rail_tab_chats")
            )

            RailNavItem(
                selected = activeTab == WorkspaceNavTab.WORLD,
                label = stringResource(R.string.nav_tab_world),
                icon = if (activeTab == WorkspaceNavTab.WORLD) Icons.Rounded.Public else Icons.Outlined.Public,
                onClick = { selectWithHaptic(WorkspaceNavTab.WORLD) },
                modifier = Modifier.testTag("rail_tab_world")
            )

            RailNavItem(
                selected = activeTab == WorkspaceNavTab.GROUPS,
                label = stringResource(R.string.nav_tab_groups),
                icon = if (activeTab == WorkspaceNavTab.GROUPS) Icons.Rounded.Groups else Icons.Outlined.Groups,
                onClick = { selectWithHaptic(WorkspaceNavTab.GROUPS) },
                modifier = Modifier.testTag("rail_tab_groups")
            )

            RailNavItem(
                selected = activeTab == WorkspaceNavTab.PROFILE,
                label = stringResource(R.string.nav_tab_profile),
                icon = if (activeTab == WorkspaceNavTab.PROFILE) Icons.Rounded.Person else Icons.Outlined.PersonOutline,
                onClick = { selectWithHaptic(WorkspaceNavTab.PROFILE) },
                modifier = Modifier.testTag("rail_tab_profile")
            )

            Spacer(modifier = Modifier.weight(1f))

            // Quick Ludo Arena Rail Entry
            Surface(
                onClick = onOpenLudo,
                shape = RoundedCornerShape(16.dp),
                color = if (hasOngoingLudoRoom) {
                    chatColors.displayAccent.copy(alpha = 0.16f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                border = BorderStroke(
                    1.dp,
                    if (hasOngoingLudoRoom) chatColors.displayAccent else chatColors.hairlineBorder
                ),
                modifier = Modifier
                    .size(52.dp)
                    .testTag("rail_ludo_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    com.example.ludo.LudoTopBarEmblem(
                        hasActiveRoom = hasOngoingLudoRoom,
                        size = 24.dp
                    )
                }
            }
        }
    }
}

@Composable
private fun RailNavItem(
    selected: Boolean,
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val pillBg by animateColorAsState(
        targetValue = if (selected) chatColors.dockActivePill else Color.Transparent,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "rail_bg"
    )
    val iconFg by animateColorAsState(
        targetValue = if (selected) chatColors.dockActiveContent else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "rail_fg"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .width(56.dp)
                .height(36.dp)
                .clip(CircleShape)
                .background(pillBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconFg,
                modifier = Modifier.size(21.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DockTabChip(
    selected: Boolean,
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val bg by animateColorAsState(
        targetValue = if (selected) chatColors.dockActivePill else Color.Transparent,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "dock_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) chatColors.dockActiveContent else chatColors.dockContent,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "dock_fg"
    )

    Row(
        modifier = modifier
            .height(44.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = if (selected) 14.dp else 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(19.dp)
        )
        if (selected) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.sp
                ),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Full-width signature purple-to-amber (#9B5DE5 -> #FF9F1C) gradient CTA button.
 */
@Composable
fun GradientActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    isLoading: Boolean = false,
    enabled: Boolean = true
) {
    val chatColors = MorganThemeDefaults.chatColors
    val alpha = if (enabled && !isLoading) 1f else 0.55f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                brush = Brush.linearGradient(
                    colors = chatColors.ctaGradientColors.map { it.copy(alpha = alpha) }
                )
            )
            .clickable(enabled = enabled && !isLoading) {
                FeedbackManager.playUiTap()
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 20.dp)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.2.dp,
                    color = Color.White
                )
                Spacer(modifier = Modifier.width(10.dp))
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Circular avatar with signature gradient story ring and optional unread counter badge.
 */
@Composable
fun StoryRingAvatar(
    name: String,
    photoUrl: String,
    size: Dp = 58.dp,
    hasActiveRing: Boolean = true,
    unreadCount: Int = 0,
    isGroup: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val ringBrush = if (hasActiveRing) {
        chatColors.ctaGradientBrush
    } else {
        Brush.linearGradient(
            listOf(
                MaterialTheme.colorScheme.outlineVariant,
                MaterialTheme.colorScheme.outlineVariant
            )
        )
    }

    Box(
        modifier = modifier
            .size(size + 8.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size + 6.dp)
                .clip(CircleShape)
                .border(width = 2.5.dp, brush = ringBrush, shape = CircleShape)
                .padding(4.dp),
            contentAlignment = Alignment.Center
        ) {
            UserAvatar(
                name = name,
                photoUrl = photoUrl,
                size = size - 2.dp,
                isGroup = isGroup
            )
        }

        if (unreadCount > 0) {
            Surface(
                shape = CircleShape,
                color = if (chatColors.isNoirDark) CandyOrange else CandyAcidLime,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.background),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 2.dp, y = (-2).dp)
            ) {
                Text(
                    text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = if (chatColors.isNoirDark) Color.White else Color(0xFF0F1304),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }
        }
    }
}

/**
 * Full-bleed atmospheric chat room backdrop with dark readability scrim in Noir Social
 * and soft off-white ambient canvas in Candy Pop.
 */
@Composable
fun NoirMoodyWallpaperBackdrop(
    wallpaper: ChatWallpaper,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors

    Canvas(modifier = modifier.fillMaxSize()) {
        if (!chatColors.isNoirDark) {
            // Candy Pop Light Canvas with delicate ambient pastel aura
            drawRect(color = CandyCanvas)
            if (wallpaper != ChatWallpaper.CLEAN_MINIMAL) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(PastelPink.copy(alpha = 0.24f), Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.16f),
                        radius = size.maxDimension * 0.45f
                    ),
                    radius = size.maxDimension * 0.45f,
                    center = Offset(size.width * 0.88f, size.height * 0.16f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(PastelMint.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(size.width * 0.12f, size.height * 0.78f),
                        radius = size.maxDimension * 0.48f
                    ),
                    radius = size.maxDimension * 0.48f,
                    center = Offset(size.width * 0.12f, size.height * 0.78f)
                )
            }
            return@Canvas
        }

        // Noir Social Dark Editorial Wallpapers + Readability Scrim
        drawRect(color = NoirCanvas)
        when (wallpaper) {
            ChatWallpaper.CRIMSON_NOIR -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            NoirCrimsonTop.copy(alpha = 0.92f),
                            NoirCrimsonMid.copy(alpha = 0.78f),
                            NoirCanvas
                        )
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            NoirCrimsonGlow.copy(alpha = 0.45f),
                            NoirGradientAmber.copy(alpha = 0.16f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.52f, size.height * 0.28f),
                        radius = size.maxDimension * 0.52f
                    ),
                    radius = size.maxDimension * 0.52f,
                    center = Offset(size.width * 0.52f, size.height * 0.28f)
                )
            }

            ChatWallpaper.MIDNIGHT_INK -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            NoirMidnightTop.copy(alpha = 0.95f),
                            NoirMidnightMid.copy(alpha = 0.85f),
                            NoirCanvas
                        )
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF2E6FD9).copy(alpha = 0.34f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.72f, size.height * 0.24f),
                        radius = size.maxDimension * 0.48f
                    ),
                    radius = size.maxDimension * 0.48f,
                    center = Offset(size.width * 0.72f, size.height * 0.24f)
                )
            }

            ChatWallpaper.VIOLET_HAZE -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            NoirVioletTop.copy(alpha = 0.94f),
                            NoirVioletMid.copy(alpha = 0.84f),
                            NoirCanvas
                        )
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            NoirGradientPurple.copy(alpha = 0.38f),
                            NoirGradientAmber.copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.35f, size.height * 0.32f),
                        radius = size.maxDimension * 0.50f
                    ),
                    radius = size.maxDimension * 0.50f,
                    center = Offset(size.width * 0.35f, size.height * 0.32f)
                )
            }

            ChatWallpaper.CLEAN_MINIMAL -> {
                // Pure sleek #0B0B0E canvas
            }
        }

        // Subtle dark readability scrim so frosted bubbles & solid white sent bubbles stay high-contrast
        if (wallpaper != ChatWallpaper.CLEAN_MINIMAL) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = 0.36f),
                        Color.Black.copy(alpha = 0.20f),
                        Color.Black.copy(alpha = 0.54f)
                    )
                )
            )
        }
    }
}
