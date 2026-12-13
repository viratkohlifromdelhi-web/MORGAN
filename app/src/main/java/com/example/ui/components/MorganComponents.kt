package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseInOutSine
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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FeedbackManager
import com.example.data.feedback.FeedbackEventKind
import com.example.ui.theme.EspressoOnPrimary
import com.example.ui.theme.EspressoPrimary
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorganMotion
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.drawSlidingPillBase
import com.example.ui.theme.measureSlidingPillTab
import com.example.ui.theme.rememberSlidingPillDeckState
import com.example.ui.theme.resolveContrastForeground

/**
 * Squircle avatar shape (34% rounded square) for deliberate Material 3 Expressive shape contrast.
 */
val MorganSquircleShape = RoundedCornerShape(percent = 34)

/**
 * Tactile matte Terracotta monogram badge ("M" + die pip) matching the adaptive Android app icon.
 */
@Composable
fun MorganMonogramMark(
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(percent = 30))
            .background(EspressoPrimary),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val s = w / 108f
            val path = Path().apply {
                moveTo(31f * s, 75f * s)
                lineTo(31f * s, 35f * s)
                cubicTo(31f * s, 33.2f * s, 32.3f * s, 32f * s, 34f * s, 32f * s)
                lineTo(38.5f * s, 32f * s)
                cubicTo(40f * s, 32f * s, 41.2f * s, 32.7f * s, 42.1f * s, 34f * s)
                lineTo(54f * s, 52.2f * s)
                lineTo(65.9f * s, 34f * s)
                cubicTo(66.8f * s, 32.7f * s, 68f * s, 32f * s, 69.5f * s, 32f * s)
                lineTo(74f * s, 32f * s)
                cubicTo(75.7f * s, 32f * s, 77f * s, 33.2f * s, 77f * s, 35f * s)
                lineTo(77f * s, 75f * s)
                cubicTo(77f * s, 76.7f * s, 75.7f * s, 78f * s, 74f * s, 78f * s)
                lineTo(70.2f * s, 78f * s)
                cubicTo(68.5f * s, 78f * s, 67.2f * s, 76.7f * s, 67.2f * s, 75f * s)
                lineTo(67.2f * s, 49.4f * s)
                lineTo(57.5f * s, 64.2f * s)
                cubicTo(56.6f * s, 65.5f * s, 55.4f * s, 66.2f * s, 54f * s, 66.2f * s)
                cubicTo(52.6f * s, 66.2f * s, 51.4f * s, 65.5f * s, 50.5f * s, 64.2f * s)
                lineTo(40.8f * s, 49.4f * s)
                lineTo(40.8f * s, 75f * s)
                cubicTo(40.8f * s, 76.7f * s, 39.5f * s, 78f * s, 37.8f * s, 78f * s)
                lineTo(34f * s, 78f * s)
                cubicTo(32.3f * s, 78f * s, 31f * s, 76.7f * s, 31f * s, 75f * s)
                close()
            }
            drawPath(path = path, color = EspressoOnPrimary)
            drawCircle(
                color = EspressoOnPrimary,
                radius = 4.4f * s,
                center = Offset(54f * s, 32.5f * s)
            )
        }
    }
}

/**
 * Signature squircle avatar with warm earth-toned monogram fallback, sage online cutout dot,
 * and optional pulsing sage voice ring.
 */
@Composable
fun MorganSquircleAvatar(
    name: String,
    photoUrl: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    seed: String = name,
    isGroup: Boolean = false,
    isOnline: Boolean = false,
    isVoiceActive: Boolean = false
) {
    val colors = MorganTheme.colors
    if (isVoiceActive) {
        val pulse = rememberInfiniteTransition(label = "voice_ring")
        val ringAlpha by pulse.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(850, easing = EaseInOutSine),
                repeatMode = RepeatMode.Reverse
            ),
            label = "voice_ring_alpha"
        )
        Box(
            modifier = modifier.size(size + 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = ringAlpha }
                    .border(2.dp, colors.secondary, MorganSquircleShape)
            )
            MorganAvatar(
                name = name,
                photoUrl = photoUrl,
                size = size,
                seed = seed,
                isGroup = isGroup,
                isOnline = isOnline
            )
        }
    } else {
        MorganAvatar(
            name = name,
            photoUrl = photoUrl,
            size = size,
            seed = seed,
            isGroup = isGroup,
            isOnline = isOnline,
            modifier = modifier
        )
    }
}

/**
 * Borderless elevated tonal surface (`20.dp` radius, zero grey stroke border).
 */
@Composable
fun MorganTonalCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MorganTheme.colors.surface,
    cornerRadius: Dp = 20.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val elevation = if (!MorganTheme.colors.isDark && containerColor == MorganTheme.colors.surface) 1.dp else 0.dp
    if (onClick != null) {
        Surface(
            onClick = {
                FeedbackManager.dispatchUi(FeedbackEventKind.UI_ROW_OPEN, id = "tonal_card")
                onClick()
            },
            shape = shape,
            color = containerColor,
            shadowElevation = elevation,
            tonalElevation = 0.dp,
            modifier = modifier
        ) {
            Column(content = content)
        }
    } else {
        Surface(
            shape = shape,
            color = containerColor,
            shadowElevation = elevation,
            tonalElevation = 0.dp,
            modifier = modifier
        ) {
            Column(content = content)
        }
    }
}

/**
 * Full-pill CTA button (`52.dp` height) with tactile press-down spring scale (`0.96f`) and UI tap sound.
 */
@Composable
fun MorganPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    isLoading: Boolean = false,
    enabled: Boolean = true,
    secondary: Boolean = false,
    danger: Boolean = false,
    height: Dp = 52.dp
) {
    val colors = MorganTheme.colors
    val reducedMotion = LocalReducedMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !isLoading && !reducedMotion) 0.968f else 1f,
        animationSpec = if (reducedMotion) tween(0) else if (isPressed) MorganMotion.ControlDownTween else MorganMotion.TactilePressSpring,
        label = "pill_btn_scale"
    )

    val solidFill = when {
        danger -> colors.danger
        secondary -> colors.surfaceElevated
        else -> colors.primary
    }
    val bg = solidFill.copy(alpha = if (enabled && !isLoading) 1f else 0.45f)

    val fg = when {
        secondary -> colors.textPrimary
        else -> resolveContrastForeground(
            background = solidFill,
            darkInk = Color(0xFF141210),
            lightCream = Color(0xFFFAF8F4)
        )
    }.copy(alpha = if (enabled && !isLoading) 1f else 0.72f)

    Surface(
        onClick = {
            if (enabled && !isLoading) {
                FeedbackManager.dispatchUi(
                    if (danger) FeedbackEventKind.UI_DESTRUCTIVE_CONFIRM else FeedbackEventKind.UI_PRIMARY_CTA,
                    id = "pill_btn"
                )
                onClick()
            }
        },
        enabled = enabled && !isLoading,
        interactionSource = interactionSource,
        shape = CircleShape,
        color = bg,
        shadowElevation = 0.dp,
        modifier = modifier
            .height(height)
            .scale(scale)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.2.dp,
                    color = fg
                )
                Spacer(modifier = Modifier.width(10.dp))
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                ),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Borderless `16.dp` filled tonal text field (`surfaceElevated`), zero resting stroke,
 * smooth animated `1.5.dp` `primary` border ONLY when focused (or `danger` on error).
 */
@Composable
fun MorganTonalTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "",
    supportingText: String? = null,
    errorText: String? = null,
    leadingIcon: ImageVector? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 4,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default
) {
    val colors = MorganTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val hasError = !errorText.isNullOrBlank()

    val borderColor by animateColorAsState(
        targetValue = when {
            hasError -> colors.danger
            isFocused -> colors.primary
            else -> Color.Transparent
        },
        animationSpec = tween(160),
        label = "tonal_field_border"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (hasError) colors.danger else if (isFocused) colors.primary else colors.textSecondary,
                modifier = Modifier.padding(start = 4.dp)
            )
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.surfaceElevated,
            border = if (borderColor != Color.Transparent) BorderStroke(1.5.dp, borderColor) else null,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = if (isFocused) colors.primary else colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.textSecondary.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        enabled = enabled,
                        singleLine = singleLine,
                        maxLines = maxLines,
                        visualTransformation = visualTransformation,
                        keyboardOptions = keyboardOptions,
                        keyboardActions = keyboardActions,
                        interactionSource = interactionSource,
                        cursorBrush = SolidColor(colors.primary),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = colors.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (trailingContent != null) {
                    trailingContent()
                }
            }
        }

        val hint = errorText ?: supportingText
        if (!hint.isNullOrBlank()) {
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall,
                color = if (hasError) colors.danger else colors.textSecondary,
                modifier = Modifier.padding(start = 6.dp)
            )
        }
    }
}

/**
 * Smooth borderless sliding segmented pill toggle (`surfaceElevated` track, `primary` active capsule).
 */
@Composable
fun MorganSegmentedPill(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    swatchColors: List<Color?> = emptyList()
) {
    val colors = MorganTheme.colors
    val deckState = rememberSlidingPillDeckState()
    val safeSelected = selectedIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0))

    Surface(
        shape = CircleShape,
        color = colors.surfaceElevated,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
                .drawSlidingPillBase(
                    state = deckState,
                    selectedIndex = safeSelected,
                    indicatorColor = colors.primary,
                    cornerRadius = 999.dp
                ),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEachIndexed { idx, label ->
                val selected = idx == safeSelected
                val fg by animateColorAsState(
                    targetValue = if (selected) colors.onPrimary else colors.textSecondary,
                    animationSpec = tween(durationMillis = 180),
                    label = "seg_fg_$idx"
                )
                val swatch = swatchColors.getOrNull(idx)

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .measureSlidingPillTab(deckState, idx)
                        .height(42.dp)
                        .clip(CircleShape)
                        .clickable(enabled = enabled) {
                            if (!selected) {
                                FeedbackManager.dispatchUi(FeedbackEventKind.UI_FILTER_SELECT, id = "seg_$idx")
                                onSelect(idx)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.padding(horizontal = 10.dp)
                    ) {
                        if (swatch != null) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(
                                        1.dp,
                                        if (selected) colors.onPrimary.copy(alpha = 0.65f) else colors.hairline,
                                        CircleShape
                                    )
                            )
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp
                            ),
                            color = fg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
