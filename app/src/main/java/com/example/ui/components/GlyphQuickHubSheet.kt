package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.GeistSansFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.NothingMotion
import com.example.ui.theme.NothingPaletteTokens
import com.example.ui.theme.NothingPillBadge
import com.example.ui.theme.NothingTextStyles
import com.example.ui.theme.nothingTokensFor

private val HUB_OBSIDIAN = Color(0xFF141416)
private val HUB_CERAMIC_TRAY = Color(0xFFEAEAE3)

/**
 * Full frosted Nothing OS Quick Hub modal sheet opened by tapping the mode badge or
 * long-pressing the `58.dp` Multi-Purpose Glyph Matrix Strip.
 *
 * - Large animated `7×7` Glyph display + active mode title/subtitle (strictly NO clock/time/date!)
 * - 6 mode selector pills (`ALERTS`, `MEDIA`, `GAMES`, `VOICE`, `SYNC`, `QUICK`)
 * - Quick action grid strictly respecting [ChatLockManager] (`canMarkRead = false` on locked items)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlyphQuickHubSheet(
    alertItem: GlyphNotificationItem,
    initialMode: GlyphMode = GlyphMode.ALERTS,
    totalAlertCount: Int = 1,
    mediaSnapshot: GlyphMediaSnapshot = GlyphMediaSnapshot(),
    gameSnapshot: GlyphGameSnapshot = GlyphGameSnapshot(),
    voiceRecSnapshot: GlyphVoiceRecSnapshot = GlyphVoiceRecSnapshot(),
    uploadSnapshot: GlyphUploadSnapshot = GlyphUploadSnapshot(),
    tokens: NothingPaletteTokens = nothingTokensFor(MorganTheme.colors.isDark),
    isDarkTheme: Boolean = tokens.isDark,
    onSelectMode: (GlyphMode) -> Unit = {},
    onOpen: (GlyphNotificationItem) -> Unit = {},
    onMarkRead: (GlyphNotificationItem) -> Unit = {},
    onDismissAlert: (GlyphNotificationItem) -> Unit = {},
    onNextAlert: () -> Unit = {},
    onMediaPlayPause: () -> Unit = {},
    onMediaSkipNext: () -> Unit = {},
    onToggleVoiceMute: () -> Unit = {},
    onToggleRecordingPause: () -> Unit = {},
    onStopRecording: () -> Unit = {},
    onOpenGames: () -> Unit = {},
    onResumeGame: (GlyphGameSnapshot) -> Unit = {},
    onOpenUpdate: () -> Unit = {},
    onNewChat: () -> Unit = {},
    onJoinCode: () -> Unit = {},
    onToggleTheme: () -> Unit = {},
    onDismissSheet: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    var selectedMode by remember(initialMode) { mutableStateOf(initialMode) }

    val activeItem = remember(
        selectedMode,
        alertItem,
        mediaSnapshot,
        gameSnapshot,
        voiceRecSnapshot,
        uploadSnapshot
    ) {
        buildGlyphItemForMode(
            mode = selectedMode,
            alertItem = alertItem,
            mediaSnapshot = mediaSnapshot,
            gameSnapshot = gameSnapshot,
            voiceRecSnapshot = voiceRecSnapshot,
            uploadSnapshot = uploadSnapshot
        )
    }

    val trayColor = if (tokens.isDark) tokens.surfaceElevated else HUB_CERAMIC_TRAY
    val modeRows = remember { GlyphMode.entries.chunked(3) }

    ModalBottomSheet(
        onDismissRequest = onDismissSheet,
        sheetState = sheetState,
        containerColor = tokens.surfaceCard,
        contentColor = tokens.inkPrimary,
        shape = RoundedCornerShape(
            topStart = NothingMotion.SheetCorner,
            topEnd = NothingMotion.SheetCorner
        ),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .background(tokens.hairlineStrong, RoundedCornerShape(999.dp))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .testTag("glyph_quick_hub_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top animated 7×7 display + active mode title/subtitle (strictly no clock/date)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                GlyphMatrixIcon(
                    pattern = activeItem.pattern,
                    gameKind = activeItem.gameKind,
                    isLiveRed = activeItem.isLiveRed,
                    sizeDp = 62.dp,
                    cornerRadius = 16.dp,
                    tokens = tokens,
                    uploadProgress = if (selectedMode == GlyphMode.UPLOADS && uploadSnapshot.isUploading) {
                        uploadSnapshot.progress
                    } else {
                        -1f
                    }
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    val badgeText = when {
                        activeItem.isLocked -> "LOCKED • PRIVATE"
                        activeItem.gameKind == GlyphGameKind.TICTACTOE &&
                            activeItem.pattern == GlyphPattern.GAME_INVITE &&
                            !activeItem.eyebrow.contains("TIC TAC TOE", ignoreCase = true) ->
                            "TIC TAC TOE INVITE"
                        else -> activeItem.eyebrow
                    }
                    NothingPillBadge(
                        text = badgeText,
                        isLive = activeItem.isLiveRed,
                        isRed = activeItem.isLiveRed,
                        tokens = tokens
                    )
                    Text(
                        text = if (activeItem.isLocked) {
                            "New message hidden • Unlock with PIN"
                        } else {
                            activeItem.headline
                        },
                        style = NothingTextStyles.SansPeerName.copy(
                            fontFamily = GeistSansFontFamily,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = tokens.inkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Recessed preview panel (strictly masked for locked conversations)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(trayColor, RoundedCornerShape(16.dp))
                    .border(BorderStroke(1.dp, tokens.hairline), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 11.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (activeItem.isLocked) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Locked",
                            tint = tokens.nothingRed,
                            modifier = Modifier.padding(top = 2.dp).size(16.dp)
                        )
                    }
                    Text(
                        text = if (activeItem.isLocked) {
                            "Content is masked while this chat is locked. Tap Unlock to verify your PIN."
                        } else {
                            activeItem.fullBody.ifBlank { activeItem.headline }
                        },
                        style = NothingTextStyles.SansBody.copy(
                            fontFamily = GeistSansFontFamily,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp
                        ),
                        color = tokens.inkSecondary
                    )
                }
            }

            // 6 Mode selector pills (3×2 grid so all 6 fit visibly on 360dp phones)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "GLYPH MODES",
                    style = NothingTextStyles.MonoMeta.copy(
                        fontSize = 9.5.sp,
                        letterSpacing = 1.1.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = tokens.inkTertiary,
                    modifier = Modifier.padding(start = 2.dp)
                )
                modeRows.forEach { rowModes ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowModes.forEach { mode ->
                            val isSelected = selectedMode == mode
                            val pillBg = when {
                                isSelected && tokens.isDark -> Color.White
                                isSelected -> HUB_OBSIDIAN
                                else -> trayColor
                            }
                            val pillFg = when {
                                isSelected && tokens.isDark -> HUB_OBSIDIAN
                                isSelected -> Color.White
                                else -> tokens.inkPrimary
                            }
                            val pillBorder = when {
                                isSelected -> pillBg
                                else -> tokens.hairline
                            }
                            Surface(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedMode = mode
                                    onSelectMode(mode)
                                },
                                shape = RoundedCornerShape(999.dp),
                                color = pillBg,
                                border = BorderStroke(1.dp, pillBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("glyph_hub_mode_${mode.name.lowercase()}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                ) {
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(tokens.nothingRed)
                                        )
                                    }
                                    Text(
                                        text = mode.badge,
                                        style = NothingTextStyles.MonoPill.copy(
                                            fontSize = 10.sp,
                                            letterSpacing = 0.6.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = pillFg,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Quick Action Grid (2-column, >= 48.dp targets, strict ChatLockManager masking)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "QUICK ACTIONS",
                    style = NothingTextStyles.MonoMeta.copy(
                        fontSize = 9.5.sp,
                        letterSpacing = 1.1.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = tokens.inkTertiary,
                    modifier = Modifier.padding(start = 2.dp)
                )

                val quickActions = buildList<HubActionSpec> {
                    if (activeItem.actionTarget != GlyphActionTarget.NONE) {
                        add(
                            HubActionSpec(
                                label = if (activeItem.isLocked) "Unlock" else "Open",
                                icon = Icons.AutoMirrored.Rounded.ArrowForward,
                                accent = true,
                                tag = "glyph_hub_open"
                            ) {
                                onDismissSheet()
                                if (activeItem.actionTarget == GlyphActionTarget.OPEN_UPDATE) {
                                    onOpenUpdate()
                                } else {
                                    onOpen(activeItem)
                                }
                            }
                        )
                    }
                    // Strict ChatLockManager privacy check: NEVER expose Mark Read on locked chats
                    if (activeItem.canMarkRead && !activeItem.isLocked) {
                        add(
                            HubActionSpec(
                                label = "Mark Read",
                                icon = Icons.Rounded.DoneAll,
                                tag = "glyph_hub_mark_read"
                            ) {
                                onDismissSheet()
                                onMarkRead(activeItem)
                            }
                        )
                    }
                    if (selectedMode == GlyphMode.ALERTS && activeItem.pattern != GlyphPattern.IDLE && !activeItem.key.startsWith("mode:")) {
                        add(
                            HubActionSpec(
                                label = "Dismiss",
                                icon = Icons.Rounded.Close,
                                tag = "glyph_hub_dismiss"
                            ) {
                                onDismissSheet()
                                onDismissAlert(activeItem)
                            }
                        )
                        if (totalAlertCount > 1) {
                            add(
                                HubActionSpec(
                                    label = "Next Alert",
                                    icon = Icons.Rounded.SkipNext,
                                    tag = "glyph_hub_next_alert"
                                ) {
                                    onNextAlert()
                                }
                            )
                        }
                    }
                    add(
                        HubActionSpec(
                            label = if (mediaSnapshot.isPlaying) "Pause Audio" else "Play Audio",
                            icon = if (mediaSnapshot.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            tag = "glyph_hub_media_toggle"
                        ) {
                            onMediaPlayPause()
                        }
                    )
                    if (voiceRecSnapshot.isRecording) {
                        add(
                            HubActionSpec(
                                label = "Stop REC",
                                icon = Icons.Rounded.Stop,
                                accent = true,
                                tag = "glyph_hub_rec_stop"
                            ) {
                                onStopRecording()
                            }
                        )
                        add(
                            HubActionSpec(
                                label = if (voiceRecSnapshot.isRecordingPaused) "Resume REC" else "Pause REC",
                                icon = if (voiceRecSnapshot.isRecordingPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                tag = "glyph_hub_rec_pause"
                            ) {
                                onToggleRecordingPause()
                            }
                        )
                    } else if (voiceRecSnapshot.isInVoice) {
                        add(
                            HubActionSpec(
                                label = if (voiceRecSnapshot.isMuted) "Unmute Mic" else "Mute Audio",
                                icon = if (voiceRecSnapshot.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                tag = "glyph_hub_voice_mute"
                            ) {
                                onToggleVoiceMute()
                            }
                        )
                    } else if (mediaSnapshot.isActive && mediaSnapshot.canSkip) {
                        add(
                            HubActionSpec(
                                label = "Skip Track",
                                icon = Icons.Rounded.SkipNext,
                                tag = "glyph_hub_media_skip"
                            ) {
                                onMediaSkipNext()
                            }
                        )
                    }
                    add(
                        HubActionSpec(
                            label = if (gameSnapshot.hasOngoingMatch) "Resume Game" else "Open Games",
                            icon = Icons.Rounded.SportsEsports,
                            tag = "glyph_hub_games"
                        ) {
                            onDismissSheet()
                            if (gameSnapshot.hasOngoingMatch) onResumeGame(gameSnapshot) else onOpenGames()
                        }
                    )
                    add(
                        HubActionSpec(
                            label = "New Chat",
                            icon = Icons.Rounded.Add,
                            tag = "glyph_hub_new_chat"
                        ) {
                            onDismissSheet()
                            onNewChat()
                        }
                    )
                    add(
                        HubActionSpec(
                            label = "Join Code",
                            icon = Icons.Rounded.Tag,
                            tag = "glyph_hub_join_code"
                        ) {
                            onDismissSheet()
                            onJoinCode()
                        }
                    )
                    add(
                        HubActionSpec(
                            label = if (isDarkTheme) "White Theme" else "Dark Theme",
                            icon = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            tag = "glyph_hub_theme_flip"
                        ) {
                            onToggleTheme()
                        }
                    )
                }

                quickActions.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { action ->
                            HubActionTile(
                                label = action.label,
                                icon = action.icon,
                                accent = action.accent,
                                tokens = tokens,
                                trayColor = trayColor,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    action.onClick()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag(action.tag)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

private data class HubActionSpec(
    val label: String,
    val icon: ImageVector,
    val accent: Boolean = false,
    val tag: String,
    val onClick: () -> Unit
)

@Composable
private fun HubActionTile(
    label: String,
    icon: ImageVector,
    accent: Boolean,
    tokens: NothingPaletteTokens,
    trayColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (accent) tokens.nothingRed else trayColor
    val fg = if (accent) Color.White else tokens.inkPrimary
    val rim = if (accent) tokens.nothingRed else tokens.hairline
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(1.dp, rim),
        modifier = modifier.height(48.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            modifier = Modifier.padding(horizontal = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = label,
                style = NothingTextStyles.SansBody.copy(
                    fontFamily = GeistSansFontFamily,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
