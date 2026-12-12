package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ChatWallpaper
import com.example.data.FeedbackManager
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganMotion
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.MorganThemeDefaults
import com.example.ui.theme.morganBounceClick
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class WorkspaceNavTab {
    CHATS,
    WORLD,
    GROUPS,
    PROFILE
}

/**
 * Editorial scalloped seal badge using warm primaryContainer + primary ink.
 */
@Composable
fun ScallopedStickerBadge(
    label: String,
    modifier: Modifier = Modifier,
    tiltDegrees: Float = -2.2f,
    compact: Boolean = true
) {
    val colors = MorganTheme.colors
    val fillColor = colors.primaryContainer
    val inkColor = colors.primary

    Box(
        modifier = modifier.rotate(tiltDegrees),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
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
                color = inkColor.copy(alpha = 0.24f),
                style = Stroke(width = 1.5f)
            )
        }

        Text(
            text = label.uppercase(),
            style = if (compact) {
                MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold)
            } else {
                MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold)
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
 * Warm organic Voice Note Orb (Terracotta, Champagne Gold, Sage) animated with live amplitude.
 */
@Composable
fun GlowingVoiceOrb(
    amplitudeFraction: Float,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp
) {
    val colors = MorganTheme.colors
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

    Canvas(modifier = modifier.size(size)) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val baseRadius = this.size.minDimension * 0.34f * breathe * (1f + smoothAmp * 0.24f)
        val orbitDist = this.size.minDimension * (0.11f + smoothAmp * 0.06f)

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    colors.primary.copy(alpha = 0.38f + smoothAmp * 0.24f),
                    colors.accentGold.copy(alpha = 0.22f),
                    Color.Transparent
                ),
                center = center,
                radius = this.size.minDimension * 0.54f
            ),
            radius = this.size.minDimension * 0.54f,
            center = center
        )

        val blobs = listOf(
            Triple(colors.primary, 0f, 0.96f),
            Triple(colors.accentGold, (PI * 0.66).toFloat(), 0.88f),
            Triple(colors.secondary, (PI * 1.33).toFloat(), 0.94f),
            Triple(colors.primary.copy(alpha = 0.85f), (PI * 1.8).toFloat(), 0.90f)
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
                        color.copy(alpha = 0.85f),
                        color.copy(alpha = 0.28f),
                        Color.Transparent
                    ),
                    center = blobCenter,
                    radius = blobRadius * 1.25f
                ),
                radius = blobRadius * 1.25f,
                center = blobCenter
            )
        }

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    colors.onPrimary.copy(alpha = 0.88f),
                    colors.accentGold.copy(alpha = 0.52f),
                    colors.primary.copy(alpha = 0.25f),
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
 * Floating 4-tab rounded-pill (`28.dp`) bottom navigation dock: Chats, World, Groups, Profile.
 * Borderless elevated `surface`, `primaryContainer` active capsule + `primary` icon/label.
 */
@Composable
fun FloatingPillNavDock(
    activeTab: WorkspaceNavTab,
    onSelectTab: (WorkspaceNavTab) -> Unit,
    onNewChat: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val selectWithHaptic: (WorkspaceNavTab) -> Unit = { tab ->
        if (tab != activeTab) {
            FeedbackManager.playUiTap()
        }
        onSelectTab(tab)
    }

    val activeIndex = activeTab.ordinal
    val density = LocalDensity.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = colors.surface,
            shadowElevation = if (colors.isDark) 8.dp else 10.dp,
            tonalElevation = 0.dp,
            border = if (colors.isDark) BorderStroke(0.5.dp, colors.hairline) else null,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .height(60.dp)
                .testTag("floating_pill_nav_dock")
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                val tabCount = 4
                val slotWidth = maxWidth / tabCount
                val pillOffsetDp by animateDpAsState(
                    targetValue = slotWidth * activeIndex,
                    animationSpec = MorganMotion.TabIndicatorSpring,
                    label = "dock_sliding_pill"
                )

                // Gliding active indicator pill — offset deferred to layout/draw lambda
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = with(density) { pillOffsetDp.toPx().roundToInt() },
                                y = 0
                            )
                        }
                        .width(slotWidth)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(colors.primaryContainer)
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DockTabChip(
                        selected = activeTab == WorkspaceNavTab.CHATS,
                        label = stringResource(R.string.nav_tab_chats),
                        icon = if (activeTab == WorkspaceNavTab.CHATS) Icons.Rounded.ChatBubble else Icons.Outlined.ChatBubbleOutline,
                        onClick = { selectWithHaptic(WorkspaceNavTab.CHATS) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dock_tab_chats")
                    )

                    DockTabChip(
                        selected = activeTab == WorkspaceNavTab.WORLD,
                        label = stringResource(R.string.nav_tab_world),
                        icon = if (activeTab == WorkspaceNavTab.WORLD) Icons.Rounded.Public else Icons.Outlined.Public,
                        onClick = { selectWithHaptic(WorkspaceNavTab.WORLD) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dock_tab_world")
                    )

                    DockTabChip(
                        selected = activeTab == WorkspaceNavTab.GROUPS,
                        label = stringResource(R.string.nav_tab_groups),
                        icon = if (activeTab == WorkspaceNavTab.GROUPS) Icons.Rounded.Groups else Icons.Outlined.Groups,
                        onClick = { selectWithHaptic(WorkspaceNavTab.GROUPS) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dock_tab_groups")
                    )

                    DockTabChip(
                        selected = activeTab == WorkspaceNavTab.PROFILE,
                        label = stringResource(R.string.nav_tab_profile),
                        icon = if (activeTab == WorkspaceNavTab.PROFILE) Icons.Rounded.Person else Icons.Outlined.PersonOutline,
                        onClick = { selectWithHaptic(WorkspaceNavTab.PROFILE) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dock_tab_profile")
                    )
                }
            }
        }
    }
}

/**
 * Editorial borderless left Navigation Rail for Medium & Expanded screens (>= 600.dp).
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
    val colors = MorganTheme.colors
    val selectWithHaptic: (WorkspaceNavTab) -> Unit = { tab ->
        if (tab != activeTab) {
            FeedbackManager.playUiTap()
        }
        onSelectTab(tab)
    }

    Surface(
        color = colors.surfaceSubtle,
        tonalElevation = 0.dp,
        modifier = modifier
            .width(86.dp)
            .fillMaxHeight()
            .testTag("morgan_navigation_rail")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(vertical = 18.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Primary '+' New Chat Squircle FAB
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .morganBounceClick(pressedScale = 0.90f, playSound = true, onClick = onNewChat)
                    .clip(MorganSquircleShape)
                    .background(colors.primary)
                    .testTag("rail_new_chat_fab"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.chats_new_chat),
                    tint = colors.onPrimary,
                    modifier = Modifier.size(25.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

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

            // Borderless Ludo Arena Rail Entry
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .morganBounceClick(pressedScale = 0.90f, playSound = true, onClick = onOpenLudo)
                    .clip(MorganSquircleShape)
                    .background(if (hasOngoingLudoRoom) colors.primaryContainer else colors.surfaceElevated)
                    .testTag("rail_ludo_button"),
                contentAlignment = Alignment.Center
            ) {
                com.example.ludo.LudoTopBarEmblem(
                    hasActiveRoom = hasOngoingLudoRoom,
                    size = 24.dp
                )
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
    val colors = MorganTheme.colors
    val pillBg by animateColorAsState(
        targetValue = if (selected) colors.primaryContainer else Color.Transparent,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "rail_bg"
    )
    val iconFg by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.textSecondary,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "rail_fg"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.10f else 1.0f,
        animationSpec = MorganMotion.TactilePressSpring,
        label = "rail_icon_scale"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .fillMaxWidth()
            .morganBounceClick(pressedScale = 0.92f, haptic = true, onClick = onClick)
            .clip(RoundedCornerShape(16.dp))
            .padding(vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .width(56.dp)
                .height(38.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(pillBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconFg,
                modifier = Modifier
                    .size(21.dp)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    }
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = DisplayFontFamily,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) colors.textPrimary else colors.textSecondary,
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
    val colors = MorganTheme.colors
    val fg by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.textSecondary,
        animationSpec = tween(durationMillis = 150),
        label = "dock_fg"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 1.0f,
        animationSpec = MorganMotion.TactilePressSpring,
        label = "dock_icon_scale"
    )

    Row(
        modifier = modifier
            .fillMaxHeight()
            .morganBounceClick(pressedScale = 0.92f, haptic = true, onClick = onClick)
            .clip(CircleShape)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                }
        )
        if (selected) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = DisplayFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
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
 * Signature solid primary full-pill CTA button (delegates to tactile MorganPillButton).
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
    MorganPillButton(
        text = text,
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        icon = icon,
        isLoading = isLoading,
        enabled = enabled,
        height = 52.dp
    )
}

/**
 * Squircle avatar with warm Terracotta/Matcha active ring and optional unread badge.
 */
@Composable
fun StoryRingAvatar(
    name: String,
    photoUrl: String,
    size: Dp = 54.dp,
    hasActiveRing: Boolean = true,
    unreadCount: Int = 0,
    isGroup: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val ringColor = if (hasActiveRing) colors.secondary else colors.hairline

    Box(
        modifier = modifier
            .size(size + 8.dp)
            .morganBounceClick(pressedScale = 0.92f, playSound = true, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size + 6.dp)
                .clip(MorganSquircleShape)
                .border(width = 2.dp, color = ringColor, shape = MorganSquircleShape)
                .padding(3.dp),
            contentAlignment = Alignment.Center
        ) {
            MorganAvatar(
                name = name,
                photoUrl = photoUrl,
                size = size - 2.dp,
                isGroup = isGroup
            )
        }

        if (unreadCount > 0) {
            Surface(
                shape = CircleShape,
                color = colors.primary,
                border = BorderStroke(1.5.dp, colors.canvas),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 2.dp, y = (-2).dp)
            ) {
                Text(
                    text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.onPrimary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }
        }
    }
}

/**
 * Crafted editorial chat backdrop: solid tinted canvas (`#141210` Espresso or `#F6F3EC` Oat Paper)
 * overlaid with an ultra-subtle `2.5%` micro-dot linen grain so bubbles breathe effortlessly.
 */
@Composable
fun NoirMoodyWallpaperBackdrop(
    wallpaper: ChatWallpaper,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = colors.canvas)

        // Subtle warm ambient wash for non-minimal wallpapers (zero neon blue/purple)
        if (wallpaper != ChatWallpaper.CLEAN_MINIMAL) {
            val washColor = when (wallpaper) {
                ChatWallpaper.CRIMSON_NOIR -> colors.primary
                ChatWallpaper.MIDNIGHT_INK -> colors.secondary
                ChatWallpaper.VIOLET_HAZE -> colors.accentGold
                ChatWallpaper.CLEAN_MINIMAL -> Color.Transparent
            }
            val alphaTop = if (colors.isDark) 0.07f else 0.06f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(washColor.copy(alpha = alphaTop), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.14f),
                    radius = size.maxDimension * 0.55f
                ),
                radius = size.maxDimension * 0.55f,
                center = Offset(size.width * 0.85f, size.height * 0.14f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.secondary.copy(alpha = alphaTop * 0.8f), Color.Transparent),
                    center = Offset(size.width * 0.12f, size.height * 0.82f),
                    radius = size.maxDimension * 0.50f
                ),
                radius = size.maxDimension * 0.50f,
                center = Offset(size.width * 0.12f, size.height * 0.82f)
            )
        }

        // Ultra-subtle 2.5% micro-dot linen pattern
        val spacing = 22.dp.toPx()
        val dotRadius = 1.dp.toPx()
        val dotColor = colors.textPrimary.copy(alpha = 0.025f)
        var y = spacing * 0.5f
        var row = 0
        while (y < size.height) {
            var x = if (row % 2 == 0) spacing * 0.5f else spacing
            while (x < size.width) {
                drawCircle(color = dotColor, radius = dotRadius, center = Offset(x, y))
                x += spacing
            }
            y += spacing
            row++
        }
    }
}
