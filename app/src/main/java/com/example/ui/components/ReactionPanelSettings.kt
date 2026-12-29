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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddReaction
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.FeedbackManager
import com.example.data.ReactionPreferences
import com.example.ludo.LudoSoundboardSting
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.morganDisplayFont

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
    var customInput by remember { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = morganDisplayFont(),
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Current: $currentEmoji  ·  Default: $defaultEmoji",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                if (currentEmoji != defaultEmoji) {
                    TextButton(onClick = { onPick(defaultEmoji) }) {
                        Text("Use default")
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close emoji slot picker",
                        tint = colors.textSecondary
                    )
                }
            }

            // Custom single-emoji input so any emoji from the keyboard works
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customInput,
                    onValueChange = { customInput = it },
                    placeholder = { Text("Paste any emoji…") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reaction_custom_emoji_input")
                )
                Button(
                    onClick = {
                        ReactionPreferences.firstGrapheme(customInput)?.let(onPick)
                    },
                    enabled = ReactionPreferences.firstGrapheme(customInput) != null,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("reaction_custom_emoji_save")
                ) {
                    Text("Save")
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(ReactionPreferences.CURATED_EMOJI_GROUPS, key = { it.first }, contentType = { "emoji_group" }) { (groupName, emojis) ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = groupName,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textSecondary
                        )
                        emojis.chunked(6).forEach { rowEmojis ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                rowEmojis.forEach { emoji ->
                                    val selected = emoji == currentEmoji
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (selected) colors.primary.copy(alpha = 0.22f)
                                                else colors.surfaceSubtle
                                            )
                                            .then(
                                                if (selected) Modifier.border(1.4.dp, colors.primary, CircleShape)
                                                else Modifier
                                            )
                                            .clickable { onPick(emoji) }
                                    ) {
                                        Text(text = emoji, fontSize = 23.sp)
                                    }
                                }
                                repeat((6 - rowEmojis.size).coerceAtLeast(0)) {
                                    Spacer(modifier = Modifier.size(48.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
