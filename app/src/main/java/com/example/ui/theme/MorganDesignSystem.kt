package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.runtime.getValue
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FeedbackManager
import com.example.data.feedback.FeedbackEventKind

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
 * Deliberate editorial shape contrast across squircles, cards, bubbles, sheets, and full pills.
 */
object MorganRadii {
    val chip: Dp = 14.dp
    val card: Dp = 20.dp
    val bubble: Dp = 20.dp
    val sheet: Dp = 26.dp
    val dock: Dp = 28.dp
    val pill: Dp = 999.dp
}

object MorganDesign {
    @Composable
    fun hairlineColor(): Color = MorganTheme.colors.hairline

    @Composable
    fun hairlineBorder(width: Dp = 1.dp): BorderStroke =
        BorderStroke(width = width, color = hairlineColor())

    @Composable
    fun cardContainerColor(elevated: Boolean = false): Color = if (elevated) {
        MorganTheme.colors.surfaceElevated
    } else {
        MorganTheme.colors.surface
    }

    val signatureGradient: Brush
        get() = Brush.linearGradient(
            listOf(EspressoPrimary, Color(0xFFCE5B34))
        )
}

/**
 * Borderless 20.dp tonal editorial card — relies on warm tonal surface elevation instead of grey outlines.
 * Optional explicit [borderColor] is honored only for semantic highlights (e.g., error states).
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
    val colors = MorganTheme.colors
    val bg = containerColor ?: MorganDesign.cardContainerColor(elevated)
    val effectiveBorderColor = when {
        borderColor != null && borderColor != Color.Transparent -> borderColor
        colors.isNothing -> colors.hairline
        else -> null
    }
    val border = effectiveBorderColor?.let { BorderStroke(1.dp, it) }
    val shape = RoundedCornerShape(if (colors.isNothing) 14.dp else MorganRadii.card)

    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = shape,
            color = bg,
            border = border,
            shadowElevation = if (!colors.isDark && containerColor == null) 1.dp else 0.dp,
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
            shadowElevation = if (!colors.isDark && containerColor == null) 1.dp else 0.dp,
            tonalElevation = 0.dp,
            modifier = modifier
        ) {
            Column(content = content)
        }
    }
}

/**
 * Compact 38.dp circular header icon button with warm tonal fill, subtle 1.dp hairline rim,
 * and spring tactile press physics.
 */
@Composable
fun MorganHeaderIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = if (MorganTheme.colors.isDark) Color(0xFFF4EBDC) else MorganTheme.colors.textPrimary,
    highlighted: Boolean = false,
    buttonSize: Dp = 40.dp,
    iconSize: Dp = 18.dp
) {
    val colors = MorganTheme.colors
    val bg = when {
        highlighted && colors.isNothing -> colors.secondaryContainer
        highlighted -> colors.primaryContainer
        colors.isNothing -> colors.surfaceElevated
        colors.isDark -> colors.surfaceElevated
        else -> colors.surface
    }
    val borderColor = when {
        highlighted && colors.isNothing -> colors.secondary.copy(alpha = 0.72f)
        highlighted -> colors.primary.copy(alpha = 0.28f)
        colors.isNothing -> colors.hairline
        colors.isDark -> Color(0x16FFFFFF)
        else -> Color(0x14000000)
    }
    val effectiveTint = when {
        highlighted && colors.isNothing -> colors.secondary
        highlighted -> colors.primary
        colors.isNothing -> colors.textPrimary
        else -> tint
    }
    val buttonShape = if (colors.isNothing) RoundedCornerShape(12.dp) else CircleShape
    Surface(
        shape = buttonShape,
        color = bg,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(buttonSize)
            .clip(CircleShape)
            .morganBounceClick(
                pressedScale = 0.96f,
                playSound = true,
                onClick = onClick
            )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = effectiveTint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/**
 * Custom-content overload of [MorganHeaderIconButton] for harmonized header emblems.
 */
@Composable
fun MorganHeaderIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    accentFilled: Boolean = false,
    buttonSize: Dp = 40.dp,
    content: @Composable () -> Unit
) {
    val colors = MorganTheme.colors
    val bg = when {
        accentFilled -> colors.primary
        highlighted && colors.isNothing -> colors.secondaryContainer
        highlighted -> colors.primaryContainer
        colors.isDark -> colors.surfaceElevated
        else -> colors.surface
    }
    val borderColor = when {
        accentFilled && colors.isNothing -> colors.primary
        accentFilled -> Color(0x24FFFFFF)
        highlighted && colors.isNothing -> colors.secondary.copy(alpha = 0.72f)
        highlighted -> colors.primary.copy(alpha = 0.28f)
        colors.isNothing -> colors.hairline
        colors.isDark -> Color(0x16FFFFFF)
        else -> Color(0x14000000)
    }
    val buttonShape = if (colors.isNothing) RoundedCornerShape(12.dp) else CircleShape
    Surface(
        shape = buttonShape,
        color = bg,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(buttonSize)
            .clip(buttonShape)
            .morganBounceClick(
                pressedScale = 0.96f,
                playSound = true,
                onClick = onClick
            )
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

/**
 * Crisp 34.dp pill filter chip with warm terracotta active state and lifted hairline-bordered
 * unselected surface so pills read cleanly even at low screen brightness.
 */
@Composable
fun MorganFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingDotColor: Color? = null
) {
    val colors = MorganTheme.colors
    val targetBg = when {
        selected -> colors.primary
        colors.isNothing -> colors.surface
        colors.isDark -> colors.surfaceElevated
        else -> colors.surfaceElevated
    }
    val targetFg = when {
        selected && colors.isNothing -> Color(0xFF000000)
        selected -> Color(0xFFFFF8F2)
        colors.isNothing -> colors.textSecondary
        colors.isDark -> Color(0xFFC9BEB2)
        else -> Color(0xFF52473E)
    }
    val targetBorder = when {
        selected && colors.isNothing -> colors.primary
        selected -> Color.Transparent
        colors.isNothing -> colors.hairline
        colors.isDark -> Color(0x1AFFFFFF)
        else -> Color(0x14000000)
    }
    val bg by animateColorAsState(
        targetValue = targetBg,
        animationSpec = tween(durationMillis = 150),
        label = "filter_chip_bg"
    )
    val fg by animateColorAsState(
        targetValue = targetFg,
        animationSpec = tween(durationMillis = 150),
        label = "filter_chip_fg"
    )
    val borderColor by animateColorAsState(
        targetValue = targetBorder,
        animationSpec = tween(durationMillis = 150),
        label = "filter_chip_border"
    )
    val pillShape = if (colors.isNothing) RoundedCornerShape(8.dp) else RoundedCornerShape(999.dp)

    Surface(
        shape = pillShape,
        color = bg,
        border = BorderStroke(width = 1.dp, color = borderColor),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = modifier
            .height(34.dp)
            .clip(pillShape)
            .morganBounceClick(
                pressedScale = 0.968f,
                haptic = false,
                playSound = false,
                onClick = {
                    if (!selected) {
                        FeedbackManager.dispatchUi(FeedbackEventKind.UI_FILTER_SELECT, id = "chip_${label}_${FeedbackManager.nextLocalId()}")
                    }
                    onClick()
                }
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val resolvedDot = leadingDotColor ?: if (selected && colors.isNothing) NothingSignalRed else null
            if (resolvedDot != null) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(resolvedDot)
                )
            }
            Text(
                text = if (colors.isNothing) label.uppercase() else label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = if (colors.isNothing) 11.5.sp else 13.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = if (colors.isNothing) 0.7.sp else 0.sp
                ),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Editorial, calm empty state with warm squircle medallion, clear typography, and solid pill CTA.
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
    val colors = MorganTheme.colors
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
                color = colors.primaryContainer
            ) {
                Text(
                    text = badgeLabel.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    ),
                    color = colors.primary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(MorganSpacing.lg))
        }

        Surface(
            shape = RoundedCornerShape(if (colors.isNothing) 16.dp else 24.dp),
            color = colors.surfaceElevated,
            border = if (colors.isNothing) BorderStroke(1.dp, colors.hairline) else null,
            modifier = Modifier.size(70.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (colors.isNothing) colors.secondary else colors.primary,
                    modifier = Modifier.size(30.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(MorganSpacing.lg))

        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(MorganSpacing.sm))

        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 300.dp)
        )

        if (!primaryActionLabel.isNullOrBlank() && onPrimaryAction != null) {
            Spacer(modifier = Modifier.height(MorganSpacing.xl))
            Surface(
                onClick = {
                    FeedbackManager.dispatchUi(FeedbackEventKind.UI_PRIMARY_CTA, id = "empty_primary_${FeedbackManager.nextLocalId()}")
                    onPrimaryAction()
                },
                shape = CircleShape,
                color = colors.primary,
                modifier = Modifier
                    .widthIn(min = 196.dp, max = 270.dp)
                    .height(50.dp)
                    .then(if (primaryActionTag != null) Modifier.testTag(primaryActionTag) else Modifier)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = MorganSpacing.xl)
                ) {
                    Text(
                        text = primaryActionLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (!secondaryActionLabel.isNullOrBlank() && onSecondaryAction != null) {
            Spacer(modifier = Modifier.height(MorganSpacing.md))
            Surface(
                onClick = {
                    FeedbackManager.dispatchUi(FeedbackEventKind.UI_CONTACT, id = "empty_secondary_${FeedbackManager.nextLocalId()}")
                    onSecondaryAction()
                },
                shape = CircleShape,
                color = colors.surfaceElevated,
                modifier = Modifier
                    .widthIn(min = 196.dp, max = 270.dp)
                    .height(46.dp)
                    .then(if (secondaryActionTag != null) Modifier.testTag(secondaryActionTag) else Modifier)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = MorganSpacing.lg)
                ) {
                    Text(
                        text = secondaryActionLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
