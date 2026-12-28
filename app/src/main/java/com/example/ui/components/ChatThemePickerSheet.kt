package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import com.example.ui.theme.buildChatColors
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.morganDisplayFont

/**
 * Visual 2-column Chat Theme gallery bottom sheet replacing the plain radio-button AlertDialog.
 * Each card previews the theme's live procedural wallpaper, incoming/outgoing bubble gradient,
 * read tick, and accent color.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatThemePickerSheet(
    currentTheme: MorganChatTheme,
    onSelectTheme: (MorganChatTheme) -> Unit,
    onDismiss: () -> Unit
) {
    val activeColors = remember(currentTheme) { buildChatColors(currentTheme) }
    val isLight = currentTheme.isLight
    val sheetBg = if (isLight) Color(0xFFFAF6F0) else activeColors.opaqueBarBg
    val textPrimary = if (isLight) Color(0xFF1D1916) else Color(0xFFF5F6F8)
    val textMuted = if (isLight) Color(0xFF6B625A) else Color(0xFF9EA5B4)
    val pillBg = if (isLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.08f)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetBg,
        contentColor = textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("chat_theme_picker_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 18.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Chat Theme",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = morganDisplayFont(),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 20.sp
                        ),
                        color = textPrimary
                    )
                    Text(
                        text = "Atmosphere, wallpaper & bubble palette for this chat",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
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
                            .background(pillBg),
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
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(500.dp)
            ) {
                items(
                    items = MorganChatTheme.entries,
                    key = { it.name }
                ) { option ->
                    ThemeGalleryCard(
                        option = option,
                        isSelected = option == currentTheme,
                        titleColor = textPrimary,
                        subtitleColor = textMuted,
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
    onClick: () -> Unit
) {
    val palette = remember(option) { buildChatColors(option) }
    val borderColor = when {
        isSelected -> palette.displayAccent
        palette.isNothing -> Color(0xFF2A2A2E)
        option.isLight -> Color.Black.copy(alpha = 0.10f)
        else -> Color.White.copy(alpha = 0.11f)
    }
    val shape = RoundedCornerShape(if (palette.isNothing) 14.dp else 20.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .morganBounceClick(pressedScale = 0.96f, haptic = true, playSound = false, onClick = onClick)
            .testTag("chat_theme_option_${option.name.lowercase()}")
    ) {
        Surface(
            shape = shape,
            color = palette.chatFeedCanvas,
            shadowElevation = if (isSelected) 10.dp else 4.dp,
            border = BorderStroke(if (isSelected) 2.dp else 0.9.dp, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .height(144.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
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
                            .height(26.dp)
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
                                    0f to palette.headerAccent.copy(alpha = if (option.isLight) 0.14f else 0.20f),
                                    0.55f to Color.Transparent
                                )
                            )
                            .padding(horizontal = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(palette.headerAccent.copy(alpha = 0.85f))
                        )
                        Box(
                            modifier = Modifier
                                .width(42.dp)
                                .height(4.5.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (option.isLight) Color.Black.copy(alpha = 0.55f)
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

                // Realistic miniature conversation preview anchored low to leave generous room for top header & wallpaper
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.Bottom)
                ) {
                    // Incoming mini bubble
                    Surface(
                        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomEnd = 12.dp, bottomStart = 4.dp),
                        color = palette.incomingBubble,
                        border = BorderStroke(
                            0.6.dp,
                            if (option.isLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.08f)
                        ),
                        modifier = Modifier
                            .align(Alignment.Start)
                            .widthIn(max = 106.dp)
                    ) {
                        Text(
                            text = "Hey, free tonight?",
                            fontSize = 9.sp,
                            lineHeight = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.onIncomingBubble,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    // Outgoing mini gradient bubble with vivid blue read tick
                    Box(
                        modifier = Modifier
                            .align(Alignment.End)
                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 12.dp, bottomEnd = 4.dp))
                            .background(palette.outgoingBubbleBrush)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        val isTickBright = (
                            0.299f * palette.outgoingReadTick.red +
                                0.587f * palette.outgoingReadTick.green +
                                0.114f * palette.outgoingReadTick.blue
                            ) > 0.45f
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Always ✨",
                                fontSize = 9.sp,
                                lineHeight = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.onOutgoingBubble,
                                maxLines = 1
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        if (isTickBright) Color.Black.copy(alpha = 0.22f)
                                        else Color.White.copy(alpha = 0.72f)
                                    )
                                    .padding(horizontal = 2.5.dp, vertical = 1.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DoneAll,
                                    contentDescription = null,
                                    tint = palette.outgoingReadTick,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                    }
                }

                // Active checkmark badge or subtle swatch dot inside header corner
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(palette.displayAccent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected theme",
                            tint = if (option.isLight || palette.isNothing) Color.White else Color(0xFF101318),
                            modifier = Modifier.size(12.dp)
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(palette.displayAccent.copy(alpha = 0.90f))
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
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = 13.5.sp
                ),
                color = if (isSelected) palette.displayAccent else titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (option == MorganChatTheme.MIDNIGHT_CARNIVAL) {
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "· Default",
                    fontSize = 10.5.sp,
                    color = subtitleColor
                )
            }
        }
        Text(
            text = option.subtitle,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = subtitleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
    }
}
