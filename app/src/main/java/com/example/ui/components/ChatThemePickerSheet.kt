package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FeedbackManager
import com.example.data.MorganChatTheme
import com.example.data.SurfaceStyle
import com.example.data.TextureIntensity
import com.example.ui.theme.LocalAppearanceStudioPrefs
import com.example.ui.theme.NothingTextStyles
import com.example.ui.theme.buildChatColors
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.morganDisplayFont
import com.example.ui.theme.morganSurfaceTexture
import com.example.ui.theme.nothingTokensFor
import com.example.ui.theme.resolveContrastForeground

/**
 * Visual 2-column Chat Theme gallery bottom sheet with live miniature previews of each theme's
 * header bar, animated procedural wallpaper, texture pairing, incoming/outgoing bubbles, read tick,
 * and composer bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatThemePickerSheet(
    currentTheme: MorganChatTheme,
    onSelectTheme: (MorganChatTheme) -> Unit,
    onDismiss: () -> Unit
) {
    val studio = LocalAppearanceStudioPrefs.current
    val activeColors = remember(currentTheme) { buildChatColors(currentTheme) }
    val isLight = currentTheme.isLight
    val isNothing = activeColors.isNothing
    val tokens = nothingTokensFor(!isLight, studio.accentMode)
    val sheetBg = when {
        isNothing -> tokens.surfaceLow
        isLight -> activeColors.opaqueBarBg
        else -> activeColors.opaqueBarBg
    }
    val textPrimary = if (isNothing) tokens.inkPrimary else if (isLight) Color(0xFF1D1916) else Color(0xFFF5F6F8)
    val textMuted = when {
        isNothing -> tokens.inkTertiary
        isLight -> Color(0xFF6B625A)
        else -> Color(0xFF9EA5B4)
    }
    val pillBg = when {
        isNothing -> tokens.surfaceElevated
        isLight -> Color.Black.copy(alpha = 0.06f)
        else -> Color.White.copy(alpha = 0.08f)
    }
    val pillBorder = when {
        isNothing -> tokens.hairline
        isLight -> Color.Black.copy(alpha = 0.08f)
        else -> Color.White.copy(alpha = 0.10f)
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetCorner = if (isNothing) 18.dp else 28.dp

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetBg,
        contentColor = textPrimary,
        shape = RoundedCornerShape(topStart = sheetCorner, topEnd = sheetCorner),
        modifier = Modifier.testTag("chat_theme_picker_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Chat Theme",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = morganDisplayFont(),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 20.sp
                            ),
                            color = textPrimary
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = activeColors.displayAccent.copy(alpha = if (isLight) 0.12f else 0.16f),
                            border = BorderStroke(0.7.dp, activeColors.displayAccent.copy(alpha = 0.36f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(activeColors.displayAccent)
                                )
                                Text(
                                    text = currentTheme.displayLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = if (isNothing && !isLight) Color.White else activeColors.displayAccent,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Header, wallpaper, bubbles & composer palette",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = textMuted
                    )
                }
                IconButton(
                    onClick = {
                        FeedbackManager.playUiTap()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("chat_theme_picker_close")
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(pillBg)
                            .border(0.7.dp, pillBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close chat theme picker",
                            tint = textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
            ) {
                items(
                    items = MorganChatTheme.entries,
                    key = { it.name },
                    contentType = { "chat_theme_card" }
                ) { option ->
                    ThemeGalleryCard(
                        option = option,
                        isSelected = option == currentTheme,
                        titleColor = textPrimary,
                        subtitleColor = textMuted,
                        isParentNothing = isNothing,
                        onClick = {
                            FeedbackManager.playUiTap()
                            onSelectTheme(option)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeGalleryCard(
    option: MorganChatTheme,
    isSelected: Boolean,
    titleColor: Color,
    subtitleColor: Color,
    isParentNothing: Boolean,
    onClick: () -> Unit
) {
    val studio = LocalAppearanceStudioPrefs.current
    val palette = remember(option) { buildChatColors(option) }
    val optionTokens = nothingTokensFor(!option.isLight, studio.accentMode)
    val pairedSurfaceStyle = remember(option, studio.surfaceStyle) {
        when (option) {
            MorganChatTheme.NOTHING, MorganChatTheme.NOTHING_LIGHT -> studio.surfaceStyle
            MorganChatTheme.MATCHA_PAPER, MorganChatTheme.OAT_LIGHT -> SurfaceStyle.HARDWARE_GRID
            else -> if (studio.surfaceStyle == SurfaceStyle.LUCENT_FROSTED) {
                SurfaceStyle.LUCENT_FROSTED
            } else {
                SurfaceStyle.OLED_MATTE
            }
        }
    }
    val pairedTexture = remember(option, studio.textureIntensity) {
        when (option) {
            MorganChatTheme.NOTHING, MorganChatTheme.NOTHING_LIGHT -> studio.textureIntensity
            MorganChatTheme.MATCHA_PAPER, MorganChatTheme.OAT_LIGHT, MorganChatTheme.AMBER_VINYL -> TextureIntensity.TACTILE
            else -> if (studio.textureIntensity == TextureIntensity.OFF) TextureIntensity.OFF else TextureIntensity.SUBTLE
        }
    }
    val borderColor = when {
        isSelected -> palette.displayAccent
        palette.isNothing -> optionTokens.hairline
        option.isLight -> palette.hairlineBorder
        else -> palette.hairlineBorder
    }
    val shape = RoundedCornerShape(if (palette.isNothing) 14.dp else 18.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .morganBounceClick(pressedScale = 0.96f, haptic = true, playSound = false, onClick = onClick)
            .testTag("chat_theme_option_${option.name.lowercase()}")
    ) {
        Surface(
            shape = shape,
            color = palette.chatFeedCanvas,
            shadowElevation = if (isSelected) 8.dp else 2.dp,
            border = BorderStroke(if (isSelected) 2.dp else 0.9.dp, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .height(152.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .morganSurfaceTexture(
                        textureIntensity = pairedTexture,
                        surfaceStyle = pairedSurfaceStyle,
                        isDark = !option.isLight,
                        accentColor = palette.displayAccent
                    )
            ) {
                ChatThemeWallpaper(
                    chatTheme = option,
                    compactPreview = true,
                    modifier = Modifier.fillMaxSize()
                )

                // Mini themed chat header bar showcasing header gradient + accent hairline
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        palette.headerGradientStart,
                                        palette.headerGradientEnd
                                    )
                                )
                            )
                            .background(
                                Brush.horizontalGradient(
                                    0f to palette.headerAccent.copy(alpha = if (option.isLight) 0.14f else 0.22f),
                                    0.55f to Color.Transparent
                                )
                            )
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(palette.headerAccent.copy(alpha = 0.90f))
                        )
                        Box(
                            modifier = Modifier
                                .width(38.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (option.isLight) Color.Black.copy(alpha = 0.50f)
                                    else Color.White.copy(alpha = 0.72f)
                                )
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        palette.headerAccent.copy(alpha = 0.65f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                }

                // Miniature conversation bubbles floating between header & composer strip
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 9.dp, end = 9.dp, top = 28.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.Bottom)
                ) {
                    Surface(
                        shape = RoundedCornerShape(
                            topStart = 11.dp,
                            topEnd = 11.dp,
                            bottomEnd = 11.dp,
                            bottomStart = 4.dp
                        ),
                        color = palette.incomingBubble,
                        border = BorderStroke(
                            0.6.dp,
                            if (palette.isNothing) optionTokens.hairline
                            else if (option.isLight) Color.Black.copy(alpha = 0.08f)
                            else Color.White.copy(alpha = 0.09f)
                        ),
                        modifier = Modifier
                            .align(Alignment.Start)
                            .widthIn(max = 108.dp)
                    ) {
                        Text(
                            text = "Hey, free tonight?",
                            fontSize = 8.5.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.onIncomingBubble,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.5.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.End)
                            .clip(
                                RoundedCornerShape(
                                    topStart = 11.dp,
                                    topEnd = 11.dp,
                                    bottomStart = 11.dp,
                                    bottomEnd = 4.dp
                                )
                            )
                            .background(palette.outgoingBubbleBrush)
                            .padding(horizontal = 7.dp, vertical = 3.5.dp)
                    ) {
                        val isTickBright = (
                            0.299f * palette.outgoingReadTick.red +
                                0.587f * palette.outgoingReadTick.green +
                                0.114f * palette.outgoingReadTick.blue
                            ) > 0.45f
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.5.dp)
                        ) {
                            Text(
                                text = "Always ✨",
                                fontSize = 8.5.sp,
                                lineHeight = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.onOutgoingBubble,
                                maxLines = 1
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        if (isTickBright) Color.Black.copy(alpha = 0.18f)
                                        else Color.White.copy(alpha = 0.55f)
                                    )
                                    .padding(horizontal = 2.dp, vertical = 0.5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DoneAll,
                                    contentDescription = null,
                                    tint = palette.outgoingReadTick,
                                    modifier = Modifier.size(10.dp)
                                )
                            }
                        }
                    }
                }

                // Mini bottom composer bar previewing the full chat chrome
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(22.dp)
                        .background(palette.composerBarBg.copy(alpha = 0.94f))
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.composerPillBg)
                            .border(
                                0.5.dp,
                                palette.hairlineBorder,
                                RoundedCornerShape(999.dp)
                            )
                    )
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(palette.displayAccent)
                    )
                }

                // Active checkmark badge or subtle swatch dot inside top-right header corner
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(horizontal = 6.dp, vertical = 3.5.dp)
                            .size(17.dp)
                            .clip(CircleShape)
                            .background(palette.displayAccent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected theme",
                            tint = resolveContrastForeground(
                                background = palette.displayAccent,
                                darkInk = Color(0xFF111113),
                                lightCream = Color.White
                            ),
                            modifier = Modifier.size(11.dp)
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(palette.displayAccent.copy(alpha = 0.92f))
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 2.dp)
        ) {
            Text(
                text = option.displayLabel,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = if (isParentNothing || palette.isNothing) {
                        morganDisplayFont()
                    } else {
                        MaterialTheme.typography.bodyMedium.fontFamily
                    },
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = 13.sp
                ),
                color = if (isSelected) {
                    if (palette.isNothing) optionTokens.nothingRedText else palette.displayAccent
                } else {
                    titleColor
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (option == MorganChatTheme.NOTHING_LIGHT) {
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "· Default",
                    style = NothingTextStyles.MonoTimestamp,
                    fontSize = 10.sp,
                    color = subtitleColor
                )
            }
        }
        Text(
            text = option.subtitle,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
            color = subtitleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
    }
}
