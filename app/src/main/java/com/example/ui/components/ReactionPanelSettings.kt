package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.AddReaction
import androidx.compose.material.icons.rounded.AddReaction
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.FeedbackManager
import com.example.data.ReactionPreferences
import com.example.ludo.LudoSoundboardSting
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.GeistSansFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.NothingDarkTokens
import com.example.ui.theme.NothingLightTokens
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.morganDisplayFont
import com.example.ui.theme.withTabularDigits
import kotlinx.coroutines.delay

/**
 * Interactive preview strip showcasing all 22 normalized Google Actions soundboard reaction clips.
 */
@Composable
fun SoundboardPreviewStrip(
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    var lastPlayedKey by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Soundboard reactions (${LudoSoundboardSting.entries.size})",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = morganDisplayFont(),
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary
                )
            }
            Text(
                text = "Tap to preview",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(LudoSoundboardSting.entries, key = { it.key }, contentType = { "soundboard_sting" }) { sting ->
                val isRecent = lastPlayedKey == sting.key
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isRecent) colors.primary.copy(alpha = 0.20f) else colors.surfaceSubtle,
                    border = BorderStroke(
                        width = 0.9.dp,
                        color = if (isRecent) colors.primary.copy(alpha = 0.65f) else colors.hairline
                    ),
                    modifier = Modifier
                        .height(40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(enabled = enabled) {
                            lastPlayedKey = sting.key
                            FeedbackManager.playSoundboardSting(sting.key)
                        }
                        .testTag("settings_preview_sting_${sting.key}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(text = sting.emoji, fontSize = 15.sp)
                        Text(
                            text = sting.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isRecent) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (enabled) colors.textPrimary else colors.textSecondary.copy(alpha = 0.6f),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

private data class EditingReactionTarget(
    val isGame: Boolean,
    val slotIndex: Int,
    val currentEmoji: String
)

/**
 * Settings section letting users customize the 6-slot Chat and Game emoji reaction panels
 * while keeping the original built-in emojis as the default.
 */
@Composable
fun ReactionPanelCustomizerSection(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    remember(context) {
        ReactionPreferences.init(context)
        true
    }
    val colors = MorganTheme.colors
    val chatEmojis by ReactionPreferences.chatEmojis.collectAsStateWithLifecycle()
    val gameEmojis by ReactionPreferences.gameEmojis.collectAsStateWithLifecycle()
    var editingTarget by remember { mutableStateOf<EditingReactionTarget?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("reaction_panel_customizer_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AddReaction,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Emoji reaction panels",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = morganDisplayFont(),
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary
                )
                Text(
                    text = "Tap any slot to swap emojis for chat or gameplay",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }

        ReactionSlotRow(
            title = "Chat quick bar",
            emojis = chatEmojis,
            isDefault = chatEmojis == ReactionPreferences.DEFAULT_CHAT_EMOJIS,
            tagPrefix = "chat",
            onSlotClick = { idx, emoji ->
                FeedbackManager.playUiTap()
                editingTarget = EditingReactionTarget(isGame = false, slotIndex = idx, currentEmoji = emoji)
            },
            onReset = {
                FeedbackManager.playUiSelect()
                ReactionPreferences.resetChatEmojis(context)
            }
        )

        HorizontalDivider(thickness = 0.5.dp, color = colors.hairline.copy(alpha = 0.7f))

        ReactionSlotRow(
            title = "Game quick tray",
            emojis = gameEmojis,
            isDefault = gameEmojis == ReactionPreferences.DEFAULT_GAME_EMOJIS,
            tagPrefix = "game",
            onSlotClick = { idx, emoji ->
                FeedbackManager.playUiTap()
                editingTarget = EditingReactionTarget(isGame = true, slotIndex = idx, currentEmoji = emoji)
            },
            onReset = {
                FeedbackManager.playUiSelect()
                ReactionPreferences.resetGameEmojis(context)
            }
        )
    }

    editingTarget?.let { target ->
        val defaultEmoji = if (target.isGame) {
            ReactionPreferences.DEFAULT_GAME_EMOJIS.getOrElse(target.slotIndex) { target.currentEmoji }
        } else {
            ReactionPreferences.DEFAULT_CHAT_EMOJIS.getOrElse(target.slotIndex) { target.currentEmoji }
        }
        ReactionEmojiSlotPickerSheet(
            title = if (target.isGame) {
                "Game reaction slot ${target.slotIndex + 1}"
            } else {
                "Chat reaction slot ${target.slotIndex + 1}"
            },
            currentEmoji = target.currentEmoji,
            defaultEmoji = defaultEmoji,
            onPick = { chosen ->
                FeedbackManager.playUiSelect()
                if (target.isGame) {
                    ReactionPreferences.setGameEmojiAt(target.slotIndex, chosen, context)
                } else {
                    ReactionPreferences.setChatEmojiAt(target.slotIndex, chosen, context)
                }
                editingTarget = null
            },
            onDismiss = { editingTarget = null }
        )
    }
}

@Composable
private fun ReactionSlotRow(
    title: String,
    emojis: List<String>,
    isDefault: Boolean,
    tagPrefix: String,
    onSlotClick: (Int, String) -> Unit,
    onReset: () -> Unit
) {
    val colors = MorganTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary
            )
            if (!isDefault) {
                TextButton(
                    onClick = onReset,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.testTag("reaction_reset_$tagPrefix")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.size(4.dp))
                    Text("Reset", style = MaterialTheme.typography.labelSmall)
                }
            } else {
                Text(
                    text = "Default",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            emojis.forEachIndexed { idx, emoji ->
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surfaceSubtle)
                        .border(0.9.dp, colors.hairline, RoundedCornerShape(14.dp))
                        .morganBounceClick(pressedScale = 0.90f, haptic = true, playSound = false) {
                            onSlotClick(idx, emoji)
                        }
                        .testTag("reaction_slot_${tagPrefix}_$idx")
                ) {
                    Text(text = emoji, fontSize = 21.sp)
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(3.dp)
                            .size(13.dp)
                            .clip(CircleShape)
                            .background(colors.surface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit $title slot ${idx + 1}",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(8.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReactionEmojiSlotPickerSheet(
    title: String,
    currentEmoji: String,
    defaultEmoji: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MorganTheme.colors
    val isLight = !colors.isDark
    val isNothing = colors.isNothing
    val sheetSurface = when {
        isNothing && isLight -> Color(0xFFF9F9F6)
        isNothing -> Color(0xFF0C0C0F)
        else -> colors.surface
    }
    val cardSurface = when {
        isNothing && isLight -> NothingLightTokens.surfaceCard
        isNothing -> Color(0xFF141418)
        else -> colors.surfaceSubtle
    }
    val hairlineColor = when {
        isNothing && isLight -> NothingLightTokens.hairline
        isNothing -> Color(0xFF2A2A32)
        else -> colors.hairline
    }
    val inkPrimary = when {
        isNothing && isLight -> NothingLightTokens.inkPrimary
        isNothing -> NothingDarkTokens.inkPrimary
        else -> colors.textPrimary
    }
    val inkSecondary = when {
        isNothing && isLight -> NothingLightTokens.inkSecondary
        isNothing -> Color(0xFFB4B4BE)
        else -> colors.textSecondary
    }
    val accent = if (isNothing) {
        if (isLight) Color(0xFFD71921) else Color(0xFFFF453A)
    } else {
        colors.primary
    }

    var customInput by remember { mutableStateOf("") }
    var didPick by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val commitEmoji: (String) -> Unit = { emoji ->
        if (!didPick) {
            didPick = true
            keyboardController?.hide()
            onPick(emoji)
        }
    }

    LaunchedEffect(Unit) {
        delay(180L)
        runCatching { focusRequester.requestFocus() }
        keyboardController?.show()
    }

    ModalBottomSheet(
        onDismissRequest = {
            keyboardController?.hide()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = sheetSurface,
        scrimColor = Color.Black.copy(alpha = if (isLight) 0.14f else 0.28f),
        contentColor = inkPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(hairlineColor)
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "REACTION SLOT",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp
                        ).withTabularDigits(),
                        color = inkSecondary
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = if (isNothing) GeistSansFontFamily else morganDisplayFont(),
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (currentEmoji != defaultEmoji) {
                    TextButton(
                        onClick = { commitEmoji(defaultEmoji) },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(
                            text = "Use default",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = GeistSansFontFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = accent
                        )
                    }
                }
                IconButton(
                    onClick = {
                        keyboardController?.hide()
                        onDismiss()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(cardSurface)
                            .border(1.dp, hairlineColor, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close emoji slot picker",
                            tint = inkPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Current vs Default status strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SlotPreviewChip(
                    label = "CURRENT",
                    emoji = currentEmoji,
                    cardSurface = cardSurface,
                    hairlineColor = hairlineColor,
                    inkSecondary = inkSecondary,
                    modifier = Modifier.weight(1f)
                )
                SlotPreviewChip(
                    label = "DEFAULT",
                    emoji = defaultEmoji,
                    cardSurface = cardSurface,
                    hairlineColor = hairlineColor,
                    inkSecondary = inkSecondary,
                    modifier = Modifier.weight(1f)
                )
            }

            // Auto-focused native Android emoji keyboard input capsule — zero custom second grid
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cardSurface,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = if (isLight) 0.10f else 0.18f))
                            .border(0.75.dp, accent.copy(alpha = 0.34f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddReaction,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (customInput.isEmpty()) {
                            Text(
                                text = "Choose any emoji from your keyboard…",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = GeistSansFontFamily,
                                    fontSize = 14.sp
                                ),
                                color = inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = customInput,
                            onValueChange = { incoming ->
                                val picked = extractFirstEmojiGrapheme(incoming)
                                if (picked != null) {
                                    commitEmoji(picked)
                                } else {
                                    customInput = incoming.take(8)
                                }
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = GeistSansFontFamily,
                                fontSize = 20.sp,
                                color = inkPrimary
                            ),
                            cursorBrush = SolidColor(accent),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Text,
                                imeAction = ImeAction.Done,
                                autoCorrectEnabled = false
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    val picked = extractFirstEmojiGrapheme(customInput)
                                    if (picked != null) {
                                        commitEmoji(picked)
                                    } else {
                                        keyboardController?.hide()
                                        onDismiss()
                                    }
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .testTag("reaction_custom_emoji_input")
                        )
                    }

                    if (customInput.isNotEmpty()) {
                        IconButton(
                            onClick = { customInput = "" },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear emoji input",
                                tint = inkSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Text(
                text = "Tap the emoji key on your system keyboard — skin tones, flags & ZWJ emojis are applied immediately.",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = GeistSansFontFamily,
                    lineHeight = 17.sp
                ),
                color = inkSecondary
            )
        }
    }
}

@Composable
private fun SlotPreviewChip(
    label: String,
    emoji: String,
    cardSurface: Color,
    hairlineColor: Color,
    inkSecondary: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cardSurface,
        border = BorderStroke(1.dp, hairlineColor),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = GeistMonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp
                ).withTabularDigits(),
                color = inkSecondary
            )
            Text(text = emoji, fontSize = 20.sp)
        }
    }
}
