package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.FeedbackManager
import com.example.data.RoomDjState
import com.example.data.VoiceCallManager
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.safeCutoutTopPadding

@Immutable
data class GameOverflowAction(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val tint: Color? = null,
    val trailingText: String? = null,
    val onClick: () -> Unit
)

/**
 * Unified, zero-clutter 48.dp notch-safe top bar shared across Ludo, Snakes & Ladders,
 * Chess, and Dots & Boxes.
 *
 * Strictly contains at most 4 items:
 * 1. Back (34.dp) + compact Game/Room label (e.g. `LUDO · 6P`, `CHESS · 5+0`).
 * 2. Unified Voice Pill (30.dp, opens [GameVoiceControlSheet] when live or joins when idle)
 *    + tiny dynamic 28.dp [GameMusicMicroPill] ONLY when music is actively playing.
 * 3. Chat icon (34.dp) + unread dot (when [onOpenChat] is non-null).
 * 4. Overflow menu (`⋮`, 34.dp) housing Room DJ / Music Vault, Board Theme, Sound FX,
 *    Haptics, game-specific actions, and Leave Match.
 */
@Composable
fun GameTopBar(
    titleLabel: String,
    voiceChannelId: String?,
    voicePlayers: List<GameVoicePlayer>,
    isSoloMode: Boolean,
    roomDjState: RoomDjState?,
    djPalette: RoomDjPalette,
    soundEnabled: Boolean,
    hapticsEnabled: Boolean,
    unreadChatCount: Int = 0,
    onBack: () -> Unit,
    onJoinVoice: () -> Unit,
    onOpenVoiceSheet: () -> Unit,
    onOpenRoomDj: () -> Unit,
    onOpenChat: (() -> Unit)? = null,
    onOpenTheme: (() -> Unit)? = null,
    onToggleSound: () -> Unit,
    onToggleHaptics: () -> Unit,
    extraOverflowActions: List<GameOverflowAction> = emptyList(),
    onLeaveMatch: () -> Unit = onBack,
    applyCutoutPadding: Boolean = true,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    var overflowExpanded by remember { mutableStateOf(false) }

    val surfacePill = if (colors.isDark) {
        Color.White.copy(alpha = 0.085f)
    } else {
        Color(0xFF1A1412).copy(alpha = 0.075f)
    }
    val menuBg = if (colors.isDark) Color(0xFF1E1815) else Color(0xFFFBF6EE)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (applyCutoutPadding) Modifier.safeCutoutTopPadding(extraTop = 8.dp) else Modifier)
            .height(48.dp)
            .padding(horizontal = 8.dp)
            .testTag("unified_game_top_bar"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 1. Left (Fixed Wrap): Back (48.dp tap target, 32.dp circle visual) + Compact Game/Room badge
        IconButton(
            onClick = {
                FeedbackManager.playUiTap()
                onBack()
            },
            modifier = Modifier.testTag("game_top_bar_back")
        ) {
            Box(
                modifier = Modifier
                    .requiredSize(32.dp)
                    .clip(CircleShape)
                    .background(surfacePill),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(17.dp)
                )
            }
        }

        Surface(
            shape = CircleShape,
            color = surfacePill,
            modifier = Modifier
                .height(28.dp)
                .widthIn(max = 88.dp)
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = titleLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp,
                        letterSpacing = 0.4.sp
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // 2. Center (weight(1f)): DJ Micro-Pill + Compact Voice Pill — gracefully ellipsizes DJ title
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GameTopBarMusicPillLeaf(
                isSoloMode = isSoloMode,
                voiceChannelId = voiceChannelId,
                roomDjState = roomDjState,
                djPalette = djPalette,
                onOpenRoomDj = onOpenRoomDj,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .widthIn(max = 172.dp)
            )

            if (!isSoloMode && voiceChannelId != null) {
                GameUnifiedVoicePill(
                    channelId = voiceChannelId,
                    players = voicePlayers,
                    compactForMusic = roomDjState?.isActive == true,
                    surfacePill = surfacePill,
                    onJoinVoice = onJoinVoice,
                    onOpenVoiceSheet = onOpenVoiceSheet
                )
            }
        }

        // 3. Right (Strictly Pinned): Chat Icon (48.dp tap target, 34.dp circle visual) + unread dot
        if (onOpenChat != null) {
            IconButton(
                onClick = {
                    FeedbackManager.playUiTap()
                    onOpenChat()
                },
                modifier = Modifier.testTag("game_top_bar_chat")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .requiredSize(34.dp)
                            .clip(CircleShape)
                            .background(surfacePill),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChatBubble,
                            contentDescription = "Open Room Chat",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    if (unreadChatCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFE85D2A))
                        )
                    }
                }
            }
        }

        // 4. Right (Strictly Pinned): Overflow Menu (`⋮`, 48.dp tap target, 34.dp circle visual)
        Box {
            IconButton(
                onClick = {
                    FeedbackManager.playUiTap()
                    overflowExpanded = true
                },
                modifier = Modifier.testTag("game_top_bar_overflow")
            ) {
                Box(
                    modifier = Modifier
                        .requiredSize(34.dp)
                        .clip(CircleShape)
                        .background(surfacePill),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Game menu",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            DropdownMenu(
                expanded = overflowExpanded,
                onDismissRequest = { overflowExpanded = false },
                containerColor = menuBg,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("game_top_bar_overflow_menu")
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Room DJ / Music Vault",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.5.sp,
                            color = colors.textPrimary
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = djPalette.accent,
                            modifier = Modifier.size(19.dp)
                        )
                    },
                    onClick = {
                        overflowExpanded = false
                        FeedbackManager.playUiTap()
                        onOpenRoomDj()
                    },
                    modifier = Modifier.testTag("game_overflow_room_dj")
                )

                if (onOpenTheme != null) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "Board Theme",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp,
                                color = colors.textPrimary
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(19.dp)
                            )
                        },
                        onClick = {
                            overflowExpanded = false
                            FeedbackManager.playUiTap()
                            onOpenTheme()
                        },
                        modifier = Modifier.testTag("game_overflow_theme")
                    )
                }

                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (soundEnabled) "Sound FX · On" else "Sound FX · Off",
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.5.sp,
                            color = colors.textPrimary
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (soundEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                            contentDescription = null,
                            tint = if (soundEnabled) Color(0xFF34D399) else colors.textSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    },
                    onClick = {
                        overflowExpanded = false
                        FeedbackManager.playUiTap()
                        onToggleSound()
                    },
                    modifier = Modifier.testTag("game_overflow_sound")
                )

                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (hapticsEnabled) "Haptics · On" else "Haptics · Off",
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.5.sp,
                            color = colors.textPrimary
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Vibration,
                            contentDescription = null,
                            tint = if (hapticsEnabled) Color(0xFF34D399) else colors.textSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    },
                    onClick = {
                        overflowExpanded = false
                        FeedbackManager.playUiTap()
                        onToggleHaptics()
                    },
                    modifier = Modifier.testTag("game_overflow_haptics")
                )

                extraOverflowActions.forEach { action ->
                    DropdownMenuItem(
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = action.label,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.5.sp,
                                    color = action.tint ?: colors.textPrimary
                                )
                                if (!action.trailingText.isNullOrBlank()) {
                                    Text(
                                        text = action.trailingText,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = action.icon,
                                contentDescription = null,
                                tint = action.tint ?: colors.textSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        },
                        onClick = {
                            overflowExpanded = false
                            FeedbackManager.playUiTap()
                            action.onClick()
                        },
                        modifier = Modifier.testTag("game_overflow_${action.id}")
                    )
                }

                HorizontalDivider(
                    color = colors.textPrimary.copy(alpha = 0.08f),
                    modifier = Modifier.padding(vertical = 4.dp)
                )

                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Leave Match",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            color = Color(0xFFEF4444)
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                            contentDescription = null,
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(19.dp)
                        )
                    },
                    onClick = {
                        overflowExpanded = false
                        FeedbackManager.playUiTap()
                        onLeaveMatch()
                    },
                    modifier = Modifier.testTag("game_overflow_leave")
                )
            }
        }
    }
}

/**
 * Leaf-isolated Unified Voice Pill (`30.dp` height) tucked into [GameTopBar].
 * Displays:
 * - Idle: `Voice` (tap to join live voice).
 * - Host Muted: crimson `Host Muted` (opens [GameVoiceControlSheet]).
 * - Local Muted: `Muted` (opens [GameVoiceControlSheet]).
 * - Selective Speak Target: warm accent `@user` / `To N` + 1-tap `×` reset back to `Everyone`.
 * - Active Everyone: emerald pulsing speaking dot + `Everyone` (or `Voice · N`).
 */
@Composable
private fun GameUnifiedVoicePill(
    channelId: String,
    players: List<GameVoicePlayer>,
    compactForMusic: Boolean,
    surfacePill: Color,
    onJoinVoice: () -> Unit,
    onOpenVoiceSheet: () -> Unit
) {
    val colors = MorganTheme.colors
    val voiceState by VoiceCallManager.state.collectAsStateWithLifecycle()
    val localDj by VoiceCallManager.djState.collectAsStateWithLifecycle()
    val speakTargets by VoiceCallManager.speakTargetUids.collectAsStateWithLifecycle()
    val speakingUids by VoiceCallManager.speakingAgoraUidsFlow.collectAsStateWithLifecycle()

    val isInVoice = voiceState.isInChannel(channelId)
    val anyoneSpeaking = isInVoice && speakingUids.isNotEmpty()
    val hasSelectiveTarget = isInVoice && speakTargets.isNotEmpty()
    val isMusicBesidePill = compactForMusic || (isInVoice && localDj.isBroadcasting)

    val emerald = Color(0xFF34D399)
    val warmAccent = Color(0xFFE85D2A)
    val crimson = Color(0xFFEF4444)

    val label = when {
        !isInVoice -> "Voice"
        voiceState.isHostMutedMe -> "Muted"
        voiceState.isMuted -> "Muted"
        hasSelectiveTarget && speakTargets.size == 1 -> {
            val targetUid = speakTargets.first()
            val handle = players.firstOrNull { it.uid == targetUid }?.cleanHandle
            if (!handle.isNullOrBlank()) "@$handle" else "1 player"
        }
        hasSelectiveTarget -> "To ${speakTargets.size}"
        isMusicBesidePill -> "All"
        else -> "Everyone"
    }

    val accentTint by animateColorAsState(
        targetValue = when {
            !isInVoice -> colors.textPrimary
            voiceState.isHostMutedMe || voiceState.isMuted -> crimson
            hasSelectiveTarget -> warmAccent
            else -> emerald
        },
        animationSpec = tween(180),
        label = "voice_pill_tint"
    )

    val bgColor = when {
        !isInVoice -> surfacePill
        voiceState.isHostMutedMe || voiceState.isMuted -> crimson.copy(alpha = 0.16f)
        hasSelectiveTarget -> warmAccent.copy(alpha = 0.20f)
        else -> emerald.copy(alpha = 0.16f)
    }

    val borderStroke = if (isInVoice) {
        BorderStroke(
            width = 1.dp,
            color = accentTint.copy(alpha = if (anyoneSpeaking) 0.72f else 0.36f)
        )
    } else {
        null
    }

    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable {
                FeedbackManager.playUiTap()
                if (isInVoice) onOpenVoiceSheet() else onJoinVoice()
            }
            .testTag("game_top_bar_voice_pill"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = bgColor,
            border = borderStroke,
            modifier = Modifier
                .height(28.dp)
                .widthIn(max = if (isMusicBesidePill) 64.dp else 118.dp)
        ) {
            Row(
                modifier = Modifier.padding(
                    start = 8.dp,
                    end = if (hasSelectiveTarget) 4.dp else 8.dp,
                    top = 5.dp,
                    bottom = 5.dp
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (anyoneSpeaking && !voiceState.isMuted && !voiceState.isHostMutedMe) {
                    SpeakingPulseDot(color = accentTint)
                } else {
                    Icon(
                        imageVector = when {
                            !isInVoice -> Icons.Rounded.HeadsetMic
                            voiceState.isHostMutedMe -> Icons.Rounded.Lock
                            voiceState.isMuted -> Icons.Rounded.MicOff
                            hasSelectiveTarget -> Icons.Rounded.RecordVoiceOver
                            else -> Icons.Rounded.Mic
                        },
                        contentDescription = if (isInVoice) "Open voice controls" else "Join live voice",
                        tint = accentTint,
                        modifier = Modifier.size(14.dp)
                    )
                }

                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    ),
                    color = accentTint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                // 1-tap reset chip back to Everyone when speaking privately
                if (hasSelectiveTarget) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(warmAccent.copy(alpha = 0.28f))
                            .clickable {
                                FeedbackManager.playUiTap()
                                VoiceCallManager.resetSpeakTargetsToEveryone()
                            }
                            .testTag("game_voice_pill_reset_everyone"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Reset speak to Everyone",
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeakingPulseDot(color: Color) {
    val transition = rememberInfiniteTransition(label = "voice_pulse_dot")
    val scale by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(520, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    Box(
        modifier = Modifier
            .size(8.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
private fun GameTopBarMusicPillLeaf(
    isSoloMode: Boolean,
    voiceChannelId: String?,
    roomDjState: RoomDjState?,
    djPalette: RoomDjPalette,
    onOpenRoomDj: () -> Unit,
    modifier: Modifier = Modifier
) {
    val voiceState by VoiceCallManager.state.collectAsStateWithLifecycle()
    val isInVoice = !isSoloMode && voiceChannelId != null && voiceState.isInChannel(voiceChannelId)
    GameMusicMicroPill(
        isInVoice = isInVoice,
        roomDjState = roomDjState,
        palette = djPalette,
        onOpenSheet = onOpenRoomDj,
        modifier = modifier,
        testTag = "game_top_bar_music_pill"
    )
}

