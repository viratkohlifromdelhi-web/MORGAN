package com.example.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FeedbackManager
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.morganDisplayFont
import com.example.ui.theme.withTabularDigits

private data class KeypadCell(
    val key: String,
    val subLabel: String = "",
    val kind: KeypadCellKind = KeypadCellKind.DIGIT
)

private enum class KeypadCellKind {
    DIGIT,
    CLEAR,
    BACKSPACE
}

private val KEYPAD_ROWS = listOf(
    listOf(
        KeypadCell("1", ""),
        KeypadCell("2", "ABC"),
        KeypadCell("3", "DEF")
    ),
    listOf(
        KeypadCell("4", "GHI"),
        KeypadCell("5", "JKL"),
        KeypadCell("6", "MNO")
    ),
    listOf(
        KeypadCell("7", "PQRS"),
        KeypadCell("8", "TUV"),
        KeypadCell("9", "WXYZ")
    ),
    listOf(
        KeypadCell("C", "", KeypadCellKind.CLEAR),
        KeypadCell("0", "+"),
        KeypadCell("DEL", "", KeypadCellKind.BACKSPACE)
    )
)

/**
 * Custom tactile 3×4 numeric keypad rendered directly in Compose UI.
 * Never invokes the Android system keyboard (zero TextField / BasicTextField).
 */
@Composable
fun PinKeypad(
    pinLength: Int,
    enabled: Boolean,
    isErrorTint: Boolean,
    onDigitPress: (String) -> Unit,
    onBackspacePress: () -> Unit,
    onClearPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val accent = if (isErrorTint) Color(0xFFEF4444) else MaterialTheme.colorScheme.primary
    val view = LocalView.current

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        val horizontalPadding = 24.dp
        val maxContentWidth = (maxWidth - horizontalPadding).coerceAtLeast(220.dp)
        // Responsive 64.dp - 74.dp keys and 16.dp - 22.dp spacing
        val gap = ((maxContentWidth - 216.dp) / 6f).coerceIn(16.dp, 22.dp)
        val rawKeySize = (maxContentWidth - (gap * 2f)) / 3f
        val keySize: Dp = rawKeySize.coerceIn(64.dp, 74.dp)

        Column(
            verticalArrangement = Arrangement.spacedBy(gap.coerceAtMost(18.dp)),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            KEYPAD_ROWS.forEach { row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(gap),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    row.forEach { cell ->
                        when (cell.kind) {
                            KeypadCellKind.DIGIT -> {
                                TactileKeypadButton(
                                    size = keySize,
                                    enabled = enabled,
                                    accentColor = accent,
                                    isDark = colors.isDark,
                                    isSpecial = false,
                                    contentDesc = "Digit ${cell.key}",
                                    testTag = "pin_key_${cell.key}",
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        FeedbackManager.playUiTap(haptic = false)
                                        onDigitPress(cell.key)
                                    }
                                ) { textColor, subColor ->
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = cell.key,
                                            style = MaterialTheme.typography.headlineSmall.copy(
                                                fontFamily = morganDisplayFont(),
                                                fontSize = if (keySize >= 70.dp) 27.sp else 24.sp,
                                                lineHeight = 28.sp,
                                                fontWeight = FontWeight.SemiBold
                                            ).withTabularDigits(),
                                            color = textColor,
                                            maxLines = 1
                                        )
                                        if (cell.subLabel.isNotEmpty()) {
                                            Text(
                                                text = cell.subLabel,
                                                style = if (colors.isNothing) {
                                                    com.example.ui.theme.NothingTextStyles.MonoPill.copy(
                                                        fontSize = 8.5.sp,
                                                        letterSpacing = 1.2.sp
                                                    )
                                                } else {
                                                    MaterialTheme.typography.labelSmall.copy(
                                                        fontSize = 9.5.sp,
                                                        lineHeight = 11.sp,
                                                        letterSpacing = 1.2.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                },
                                                color = subColor,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            KeypadCellKind.CLEAR -> {
                                val clearActive = enabled && pinLength > 0
                                TactileKeypadButton(
                                    size = keySize,
                                    enabled = clearActive,
                                    accentColor = accent,
                                    isDark = colors.isDark,
                                    isSpecial = true,
                                    contentDesc = "Clear PIN",
                                    testTag = "pin_key_clear",
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        FeedbackManager.playUiTap(haptic = false)
                                        onClearPress()
                                    }
                                ) { _, _ ->
                                    Text(
                                        text = "C",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = morganDisplayFont(),
                                            fontSize = 19.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (clearActive) {
                                            accent
                                        } else {
                                            colors.textSecondary.copy(alpha = 0.38f)
                                        },
                                        maxLines = 1
                                    )
                                }
                            }

                            KeypadCellKind.BACKSPACE -> {
                                val backActive = enabled && pinLength > 0
                                TactileKeypadButton(
                                    size = keySize,
                                    enabled = backActive,
                                    accentColor = accent,
                                    isDark = colors.isDark,
                                    isSpecial = true,
                                    contentDesc = "Backspace",
                                    testTag = "pin_key_backspace",
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        FeedbackManager.playUiTap(haptic = false)
                                        onBackspacePress()
                                    }
                                ) { _, _ ->
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                        contentDescription = "Backspace",
                                        tint = if (backActive) {
                                            colors.textPrimary
                                        } else {
                                            colors.textSecondary.copy(alpha = 0.38f)
                                        },
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TactileKeypadButton(
    size: Dp,
    enabled: Boolean,
    accentColor: Color,
    isDark: Boolean,
    isSpecial: Boolean,
    contentDesc: String,
    testTag: String,
    onClick: () -> Unit,
    content: @Composable (textColor: Color, subColor: Color) -> Unit
) {
    val colors = MorganTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.88f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = 620f
        ),
        label = "keypad_press_scale"
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (isPressed && enabled) 1f else 0f,
        animationSpec = tween(durationMillis = if (isPressed) 60 else 210),
        label = "keypad_glow_alpha"
    )
    val nothingTokens = com.example.ui.theme.nothingTokensFor(
        isDark = isDark,
        accentMode = MorganTheme.appearanceStudio.accentMode
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isPressed && enabled -> accentColor.copy(alpha = 0.78f)
            colors.isNothing -> nothingTokens.hairline
            isSpecial -> if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f)
            else -> if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.11f)
        },
        animationSpec = tween(140),
        label = "keypad_border"
    )
    val haloElevation by animateDpAsState(
        targetValue = if (isPressed && enabled && !colors.isNothing) 12.dp else 0.dp,
        animationSpec = tween(120),
        label = "keypad_halo"
    )

    val restingBg = when {
        colors.isNothing && isSpecial -> Color.Transparent
        colors.isNothing -> nothingTokens.surfaceCard
        isSpecial && isDark -> Color.White.copy(alpha = 0.045f)
        isSpecial && !isDark -> Color.Black.copy(alpha = 0.035f)
        isDark -> colors.surfaceElevated
        else -> colors.surface.copy(alpha = 0.92f)
    }
    val bottomRestingBg = when {
        colors.isNothing -> restingBg
        isDark -> colors.surface
        else -> colors.surfaceElevated
    }
    val pressedBg = if (colors.isNothing) nothingTokens.surfaceElevated else accentColor.copy(alpha = if (isDark) 0.24f else 0.15f)
    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(
            if (isPressed && enabled) pressedBg else if (isDark) restingBg.copy(alpha = 0.96f) else restingBg,
            if (isPressed && enabled) pressedBg.copy(alpha = 0.88f) else bottomRestingBg
        )
    )
    val bevelBorderBrush = remember(isPressed, enabled, isSpecial, isDark, accentColor, borderColor) {
        if (isPressed && enabled) {
            Brush.verticalGradient(listOf(accentColor.copy(alpha = 0.85f), accentColor.copy(alpha = 0.55f)))
        } else if (isSpecial) {
            Brush.verticalGradient(listOf(borderColor, borderColor.copy(alpha = borderColor.alpha * 0.6f)))
        } else {
            Brush.verticalGradient(
                listOf(
                    if (isDark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.88f),
                    if (isDark) Color.Black.copy(alpha = 0.35f) else borderColor
                )
            )
        }
    }

    val textColor = colors.textPrimary.copy(alpha = if (enabled) 1f else 0.42f)
    val subColor = colors.textSecondary.copy(alpha = if (enabled) 0.78f else 0.34f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .shadow(
                elevation = haloElevation,
                shape = CircleShape,
                ambientColor = accentColor.copy(alpha = 0.45f * glowAlpha),
                spotColor = accentColor.copy(alpha = 0.55f * glowAlpha)
            )
            .clip(CircleShape)
            .background(backgroundBrush)
            .border(
                width = if (isPressed && enabled) 1.5.dp else 1.dp,
                brush = bevelBorderBrush,
                shape = CircleShape
            )
            .alpha(if (enabled || isSpecial) 1f else 0.55f)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = accentColor.copy(alpha = 0.35f)),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .semantics {
                this.contentDescription = contentDesc
            }
            .testTag(testTag)
    ) {
        if (glowAlpha > 0.02f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.24f * glowAlpha),
                                Color.Transparent
                            )
                        )
                    )
            )
        }
        content(textColor, subColor)
    }
}
