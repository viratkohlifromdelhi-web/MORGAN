package com.example.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Strict 8.dp design rhythm tokens for Morgan.
 */
object MorganSpacing {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 20.dp
    val xxl: Dp = 24.dp
}

/**
 * Consistent corner radii across cards, chat bubbles, sheets, and pills.
 */
object MorganRadii {
    val chip: Dp = 12.dp
    val card: Dp = 16.dp
    val bubble: Dp = 22.dp
    val sheet: Dp = 24.dp
    val pill: Dp = 999.dp
}

object MorganDesign {
    @Composable
    fun hairlineColor(): Color = MorganThemeDefaults.chatColors.hairlineBorder

    @Composable
    fun hairlineBorder(width: Dp = 1.dp): BorderStroke =
        BorderStroke(width = width, color = hairlineColor())

    @Composable
    fun cardContainerColor(elevated: Boolean = false): Color = if (elevated) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }

    val signatureGradient: Brush
        get() = Brush.linearGradient(
            listOf(NoirGradientPurple, NoirGradientMagenta, NoirGradientAmber)
        )
}

/**
 * Crisp 16.dp card with subtle 1.dp hairline border and zero harsh drop shadows.
 */
@Composable
fun MorganCard(
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    containerColor: Color? = null,
    borderColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val bg = containerColor ?: MorganDesign.cardContainerColor(elevated)
    val border = BorderStroke(1.dp, borderColor ?: MorganDesign.hairlineColor())
    val shape = RoundedCornerShape(MorganRadii.card)

    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = shape,
            color = bg,
            border = border,
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
            modifier = modifier
        ) {
            Column(content = content)
        }
    } else {
        Surface(
            shape = shape,
            color = bg,
            border = border,
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
            modifier = modifier
        ) {
            Column(content = content)
        }
    }
}

/**
 * Compact borderless 36.dp circular header icon button with subtle tonal fill.
 */
@Composable
fun MorganHeaderIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    highlighted: Boolean = false
) {
    val chatColors = MorganThemeDefaults.chatColors
    val bg = when {
        highlighted -> ObsidianIndigoEnd.copy(alpha = if (chatColors.isNoirDark) 0.18f else 0.12f)
        chatColors.isNoirDark -> ObsidianGhostButtonBg
        else -> Color(0xFFECEAE2)
    }
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = bg,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = modifier.size(36.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * Custom-content overload of [MorganHeaderIconButton] for rich emblems (such as Ludo or custom icons).
 */
@Composable
fun MorganHeaderIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    content: @Composable () -> Unit
) {
    val chatColors = MorganThemeDefaults.chatColors
    val bg = when {
        highlighted -> ObsidianIndigoEnd.copy(alpha = if (chatColors.isNoirDark) 0.18f else 0.12f)
        chatColors.isNoirDark -> ObsidianGhostButtonBg
        else -> Color(0xFFECEAE2)
    }
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = bg,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = modifier.size(36.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

/**
 * Sleek borderless 30.dp pill filter chip with subtle tonal contrast and haptic tick.
 */
@Composable
fun MorganFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingDotColor: Color? = null
) {
    val chatColors = MorganThemeDefaults.chatColors
    val haptics = LocalHapticFeedback.current
    val bg = when {
        selected && chatColors.isNoirDark -> ObsidianChipActiveBg
        selected && !chatColors.isNoirDark -> CandyInk
        chatColors.isNoirDark -> ObsidianChipInactiveBg
        else -> Color(0xFFECEAE2)
    }
    val fg = when {
        selected && chatColors.isNoirDark -> ObsidianChipActiveText
        selected && !chatColors.isNoirDark -> Color.White
        chatColors.isNoirDark -> ObsidianChipInactiveText
        else -> Color(0xFF5A5D6A)
    }

    Surface(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        shape = CircleShape,
        color = bg,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = modifier.height(30.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingDotColor != null) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(leadingDotColor)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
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
 * Expressive, uncluttered empty state with crisp icon medallion, clear hierarchy, and optional actions.
 */
@Composable
fun MorganEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    badgeLabel: String? = null,
    primaryActionLabel: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    primaryActionTag: String? = null,
    secondaryActionTag: String? = null
) {
    val chatColors = MorganThemeDefaults.chatColors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = MorganSpacing.xxl, vertical = MorganSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (!badgeLabel.isNullOrBlank()) {
            Surface(
                shape = CircleShape,
                color = if (chatColors.isNoirDark) {
                    NoirGradientPurple.copy(alpha = 0.16f)
                } else {
                    CandyAcidLime
                },
                border = BorderStroke(
                    1.dp,
                    if (chatColors.isNoirDark) NoirGradientPurple.copy(alpha = 0.35f) else CandyInk.copy(alpha = 0.08f)
                )
            ) {
                Text(
                    text = badgeLabel.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = if (chatColors.isNoirDark) NoirOffWhiteText else CandyAcidLimeInk,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(MorganSpacing.lg))
        }

        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(
                    if (chatColors.isNoirDark) {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    } else {
                        CandySurface
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Transparent,
                border = MorganDesign.hairlineBorder(),
                modifier = Modifier.size(68.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = chatColors.displayAccent,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(MorganSpacing.lg))

        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(MorganSpacing.sm))

        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 310.dp)
        )

        if (!primaryActionLabel.isNullOrBlank() && onPrimaryAction != null) {
            Spacer(modifier = Modifier.height(MorganSpacing.xl))
            Box(
                modifier = Modifier
                    .widthIn(min = 200.dp, max = 280.dp)
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(chatColors.ctaGradientBrush)
                    .clickable(onClick = onPrimaryAction)
                    .then(if (primaryActionTag != null) Modifier.testTag(primaryActionTag) else Modifier)
                    .padding(horizontal = MorganSpacing.xl),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = primaryActionLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (!secondaryActionLabel.isNullOrBlank() && onSecondaryAction != null) {
            Spacer(modifier = Modifier.height(MorganSpacing.md))
            Surface(
                onClick = onSecondaryAction,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = MorganDesign.hairlineBorder(),
                modifier = Modifier
                    .widthIn(min = 200.dp, max = 280.dp)
                    .height(44.dp)
                    .then(if (secondaryActionTag != null) Modifier.testTag(secondaryActionTag) else Modifier)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = MorganSpacing.lg)
                ) {
                    Text(
                        text = secondaryActionLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
