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
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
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
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.DjPlaybackStatus
import com.example.data.DjSourceType
import com.example.data.FeedbackManager
import com.example.data.RoomDjState
import com.example.data.SoloMusicPlayer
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
 * Unified, clutter-free 48.dp notch-safe top bar shared across Ludo, Snakes & Ladders,
 * Chess, Dots & Boxes, and Strike Pitch.
 *
 * Game-mode badge pills (`LUDO · 3P`, `SNAKES · NP`, `CHESS`, `DOTS`, `PITCH`) are moved out
 * of the main top bar into a lightweight header inside the `⋮` overflow menu so the entire
 * center `weight(1f)` span is dedicated to the expanded Voice & Audio / Room DJ dock:
 * - Left: `40.dp` circular Back (`←`) button.
 * - Center (`weight(1f)`): Expanded [GameAudioTopPill] (`40.dp` height, `RoundedCornerShape(20.dp)`).
 * - Right: `40.dp` circular Room Chat (`💬` with unread dot) + `40.dp` circular Overflow (`⋮`).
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
        colors.textPrimary.copy(alpha = 0.09f)
    } else {
        colors.textPrimary.copy(alpha = 0.075f)
    }
    val menuBg = colors.surfaceElevated
    val emeraldTint = if (colors.isDark) Color(0xFF34D399) else Color(0xFF047857)
    val skyTint = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0369A1)
    val errorTint = if (colors.isDark) Color(0xFFF87171) else Color(0xFFB91C1C)
    val unreadBadgeTint = if (colors.isDark) Color(0xFFF97316) else Color(0xFFC2410C)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (applyCutoutPadding) Modifier.safeCutoutTopPadding(extraTop = 8.dp) else Modifier)
            .heightIn(min = 48.dp)
            .padding(horizontal = 4.dp)
            .testTag("unified_game_top_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        // 1. Left: 40.dp circular Back button inside 48.dp accessible touch target
        IconButton(
            onClick = {
                FeedbackManager.playUiTap()
                onBack()
            },
            modifier = Modifier.testTag("game_top_bar_back")
        ) {
            Box(
                modifier = Modifier
                    .requiredSize(40.dp)
                    .clip(CircleShape)
                    .background(surfacePill),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        // 2. Center (weight(1f)): Expanded Voice & Audio / Room DJ Playback Dock
        GameAudioTopPill(
            isSoloMode = isSoloMode,
            voiceChannelId = voiceChannelId,
            voicePlayers = voicePlayers,
            roomDjState = roomDjState,
            djPalette = djPalette,
            surfacePill = surfacePill,
            onJoinVoice = onJoinVoice,
            onOpenVoiceSheet = onOpenVoiceSheet,
            onOpenRoomDj = onOpenRoomDj,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp)
        )

        // 3. Right: 40.dp circular Chat button + unread badge dot inside 48.dp touch target
        if (onOpenChat != null) {
            IconButton(
                onClick = {
                    FeedbackManager.playUiTap()
                    onOpenChat()
                },
                modifier = Modifier.testTag("game_top_bar_chat")
            ) {
                Box(
                    modifier = Modifier.requiredSize(40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .requiredSize(40.dp)
                            .clip(CircleShape)
                            .background(surfacePill),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChatBubble,
                            contentDescription = "Open Room Chat",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (unreadChatCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 2.dp, end = 2.dp)
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(unreadBadgeTint)
                        )
                    }
                }
            }
        }

        // 4. Right: 40.dp circular Overflow menu (`⋮`) inside 48.dp touch target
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
                        .requiredSize(40.dp)
                        .clip(CircleShape)
                        .background(surfacePill),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Game menu",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(19.dp)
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
                // Retain match mode / player count cleanly as a lightweight menu header
                if (titleLabel.isNotBlank()) {
                    Text(
                        text = titleLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 11.sp,
                            letterSpacing = 0.6.sp
                        ),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                            .testTag("game_overflow_mode_header")
                    )
                    HorizontalDivider(
                        color = colors.textPrimary.copy(alpha = 0.08f),
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }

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
                                tint = skyTint,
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
                            imageVector = if (soundEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                            contentDescription = null,
                            tint = if (soundEnabled) emeraldTint else colors.textSecondary,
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
                            tint = if (hapticsEnabled) emeraldTint else colors.textSecondary,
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
                            color = errorTint
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                            contentDescription = null,
                            tint = errorTint,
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
 * Leaf-isolated center dock occupying the full reclaimed `weight(1f)` span inside [GameTopBar].
 * Collects ONLY low-frequency Voice & playback state (never `SoloMusicPlayer.progress`) so game
 * boards suffer zero recompositions during music playback.
 */
@Composable
fun GameAudioTopPill(
    isSoloMode: Boolean,
    voiceChannelId: String?,
    voicePlayers: List<GameVoicePlayer>,
    roomDjState: RoomDjState?,
    djPalette: RoomDjPalette,
    surfacePill: Color,
    onJoinVoice: () -> Unit,
    onOpenVoiceSheet: () -> Unit,
    onOpenRoomDj: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val voiceState by VoiceCallManager.state.collectAsStateWithLifecycle()
    val localDj by VoiceCallManager.djState.collectAsStateWithLifecycle()
    val soloState by SoloMusicPlayer.state.collectAsStateWithLifecycle()
    val speakTargets by VoiceCallManager.speakTargetUids.collectAsStateWithLifecycle()
    val speakingUids by VoiceCallManager.speakingAgoraUidsFlow.collectAsStateWithLifecycle()

    val canUseVoice = !isSoloMode && voiceChannelId != null
    val isInVoice = canUseVoice && voiceState.isInChannel(voiceChannelId)
    val anyoneSpeaking = isInVoice && speakingUids.isNotEmpty()
    val hasSelectiveTarget = isInVoice && speakTargets.isNotEmpty()
    val liveVoiceCount = (1 + voiceState.remoteAgoraUids.size).coerceAtLeast(1)

    val isLocalVoiceDj = isInVoice && localDj.isBroadcasting && localDj.activeTrack != null
    val isRemoteVoiceDj = isInVoice && !isLocalVoiceDj && roomDjState != null && roomDjState.isActive
    val isSoloActive = !isInVoice && soloState.isActive && soloState.activeTrack != null
    val isMusicActive = isLocalVoiceDj || isRemoteVoiceDj || isSoloActive

    val rawTitle = when {
        isLocalVoiceDj -> localDj.activeTrack?.title.orEmpty()
        isRemoteVoiceDj -> roomDjState.title
        isSoloActive -> soloState.activeTrack?.title.orEmpty()
        else -> ""
    }
    val activeSourceType = when {
        isLocalVoiceDj -> localDj.activeTrack?.sourceType
        isRemoteVoiceDj -> roomDjState.sourceType
        isSoloActive -> soloState.activeTrack?.sourceType
        else -> null
    }
    val trackTitle = if (activeSourceType == DjSourceType.VAULT) {
        cleanTrackDisplayName(rawTitle).ifBlank { rawTitle }
    } else {
        rawTitle
    }
    val showMusicBar = isMusicActive && trackTitle.isNotBlank()

    val isPlaying = when {
        isLocalVoiceDj -> localDj.status == DjPlaybackStatus.PLAYING
        isRemoteVoiceDj -> roomDjState.isPlaying
        isSoloActive -> soloState.isPlaying
        else -> false
    }
    val isBuffering = when {
        isLocalVoiceDj -> localDj.status == DjPlaybackStatus.BUFFERING
        isRemoteVoiceDj -> roomDjState.isBuffering
        isSoloActive -> soloState.isBuffering
        else -> false
    }

    val emerald = if (colors.isDark) Color(0xFF34D399) else Color(0xFF047857)
    val warmAccent = if (colors.isDark) Color(0xFFF97316) else Color(0xFFC2410C)
    val crimson = if (colors.isDark) Color(0xFFF87171) else Color(0xFFB91C1C)

    val voiceTint by animateColorAsState(
        targetValue = when {
            !isInVoice -> colors.textPrimary
            voiceState.isHostMutedMe || voiceState.isMuted -> crimson
            hasSelectiveTarget -> warmAccent
            else -> emerald
        },
        animationSpec = tween(180),
        label = "audio_top_pill_voice_tint"
    )

    val voiceStatusText = when {
        !isInVoice -> "Voice"
        voiceState.isHostMutedMe -> "Host muted"
        voiceState.isMuted -> "Muted • $liveVoiceCount live"
        hasSelectiveTarget && speakTargets.size == 1 -> {
            val targetUid = speakTargets.first()
            val handle = voicePlayers.firstOrNull { it.uid == targetUid }?.cleanHandle
            if (!handle.isNullOrBlank()) "To @$handle" else "To 1 player"
        }
        hasSelectiveTarget -> "To ${speakTargets.size} players"
        anyoneSpeaking -> "Voice • $liveVoiceCount live"
        else -> "Voice • $liveVoiceCount live"
    }

    when {
        // State 1: Audio / Music active (Room DJ or Solo Music) — full-width marquee bar + inline Play/Pause (& Mic if in Voice)
        showMusicBar -> {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = djPalette.pillBg.copy(alpha = 0.94f),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isPlaying) djPalette.accent.copy(alpha = 0.55f) else djPalette.borderSubtle
                ),
                modifier = modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .testTag("game_top_bar_music_pill")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Single generous touch target covering equalizer/music icon + track title + voice subtitle
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable {
                                FeedbackManager.playUiTap()
                                onOpenRoomDj()
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                isBuffering -> {
                                    CircularProgressIndicator(
                                        strokeWidth = 1.8.dp,
                                        color = djPalette.accent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                isPlaying -> {
                                    AnimatedEqualizerBars(
                                        isPlaying = true,
                                        barColor = djPalette.accent,
                                        barCount = 3,
                                        barWidth = 2.4.dp,
                                        maxHeight = 14.dp
                                    )
                                }
                                else -> {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = "Music paused",
                                        tint = djPalette.accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = trackTitle,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (isInVoice) 11.5.sp else 12.5.sp,
                                    lineHeight = if (isInVoice) 13.sp else 15.sp
                                ),
                                color = djPalette.textPrimary,
                                maxLines = 1,
                                modifier = Modifier.basicMarquee()
                            )
                            if (isInVoice) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (anyoneSpeaking && !voiceState.isMuted && !voiceState.isHostMutedMe) {
                                        SpeakingPulseDot(color = voiceTint, dotSize = 5.5.dp)
                                    }
                                    Text(
                                        text = voiceStatusText,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 9.5.sp,
                                            lineHeight = 11.sp
                                        ),
                                        color = voiceTint.copy(alpha = 0.92f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Inline Play/Pause quick button (32.dp visual inside 48.dp touch target)
                    IconButton(
                        onClick = {
                            FeedbackManager.playUiTap()
                            if (isLocalVoiceDj || isRemoteVoiceDj) {
                                VoiceCallManager.toggleRoomDjPauseResume(roomDjState)
                            } else {
                                SoloMusicPlayer.togglePauseResume()
                            }
                        },
                        enabled = !isBuffering,
                        modifier = Modifier
                            .semantics {
                                contentDescription = if (isPlaying) "Pause music" else "Resume music"
                            }
                            .testTag("game_top_bar_music_pill_toggle")
                    ) {
                        Box(
                            modifier = Modifier
                                .requiredSize(32.dp)
                                .clip(CircleShape)
                                .background(djPalette.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = djPalette.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Inline Mic Mute quick toggle when Voice is also active (32.dp visual inside 48.dp touch target)
                    if (isInVoice) {
                        IconButton(
                            onClick = {
                                FeedbackManager.playUiTap()
                                if (voiceState.isHostMutedMe) {
                                    onOpenVoiceSheet()
                                } else {
                                    VoiceCallManager.toggleMute()
                                }
                            },
                            modifier = Modifier
                                .semantics {
                                    contentDescription = when {
                                        voiceState.isHostMutedMe -> "Muted by host — open voice controls"
                                        voiceState.isMuted -> "Unmute microphone"
                                        else -> "Mute microphone"
                                    }
                                }
                                .testTag("game_top_bar_mic_toggle")
                        ) {
                            Box(
                                modifier = Modifier
                                    .requiredSize(32.dp)
                                    .clip(CircleShape)
                                    .background(voiceTint.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when {
                                        voiceState.isHostMutedMe -> Icons.Rounded.Lock
                                        voiceState.isMuted -> Icons.Rounded.MicOff
                                        hasSelectiveTarget -> Icons.Rounded.RecordVoiceOver
                                        else -> Icons.Rounded.Mic
                                    },
                                    contentDescription = null,
                                    tint = voiceTint,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // State 2: Voice active without Music — expanded live Voice pill with inline Music shortcut & Mic Mute toggle
        isInVoice -> {
            val bgColor = when {
                voiceState.isHostMutedMe || voiceState.isMuted -> crimson.copy(alpha = 0.16f)
                hasSelectiveTarget -> warmAccent.copy(alpha = 0.20f)
                else -> emerald.copy(alpha = 0.16f)
            }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = bgColor,
                border = BorderStroke(
                    width = 1.dp,
                    color = voiceTint.copy(alpha = if (anyoneSpeaking) 0.72f else 0.36f)
                ),
                modifier = modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .testTag("game_top_bar_voice_pill")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // Tappable live status area opens Voice control sheet
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable {
                                FeedbackManager.playUiTap()
                                onOpenVoiceSheet()
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        if (anyoneSpeaking && !voiceState.isMuted && !voiceState.isHostMutedMe) {
                            SpeakingPulseDot(color = voiceTint, dotSize = 8.dp)
                        } else {
                            Icon(
                                imageVector = when {
                                    voiceState.isHostMutedMe -> Icons.Rounded.Lock
                                    voiceState.isMuted -> Icons.Rounded.MicOff
                                    hasSelectiveTarget -> Icons.Rounded.RecordVoiceOver
                                    else -> Icons.Rounded.Mic
                                },
                                contentDescription = "Open voice controls",
                                tint = voiceTint,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        Text(
                            text = voiceStatusText,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            ),
                            color = voiceTint,
                            maxLines = 1,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .basicMarquee()
                        )
                    }

                    // 1-tap reset back to Everyone when speaking privately (26.dp visual inside 48.dp target)
                    if (hasSelectiveTarget) {
                        IconButton(
                            onClick = {
                                FeedbackManager.playUiTap()
                                VoiceCallManager.resetSpeakTargetsToEveryone()
                            },
                            modifier = Modifier.testTag("game_voice_pill_reset_everyone")
                        ) {
                            Box(
                                modifier = Modifier
                                    .requiredSize(26.dp)
                                    .clip(CircleShape)
                                    .background(warmAccent.copy(alpha = if (colors.isDark) 0.28f else 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Reset speak to Everyone",
                                    tint = if (colors.isDark) Color.White else warmAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }

                    // Quick Music / DJ Vault launcher (32.dp visual inside 48.dp target)
                    IconButton(
                        onClick = {
                            FeedbackManager.playUiTap()
                            onOpenRoomDj()
                        },
                        modifier = Modifier
                            .semantics { contentDescription = "Open Room DJ and Music Vault" }
                            .testTag("game_top_bar_music_pill")
                    ) {
                        Box(
                            modifier = Modifier
                                .requiredSize(32.dp)
                                .clip(CircleShape)
                                .background(colors.textPrimary.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = djPalette.accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    // Inline Mic Mute toggle (32.dp visual inside 48.dp target)
                    IconButton(
                        onClick = {
                            FeedbackManager.playUiTap()
                            if (voiceState.isHostMutedMe) {
                                onOpenVoiceSheet()
                            } else {
                                VoiceCallManager.toggleMute()
                            }
                        },
                        modifier = Modifier
                            .semantics {
                                contentDescription = when {
                                    voiceState.isHostMutedMe -> "Muted by host — open voice controls"
                                    voiceState.isMuted -> "Unmute microphone"
                                    else -> "Mute microphone"
                                }
                            }
                            .testTag("game_top_bar_mic_toggle")
                    ) {
                        Box(
                            modifier = Modifier
                                .requiredSize(32.dp)
                                .clip(CircleShape)
                                .background(voiceTint.copy(alpha = 0.20f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when {
                                    voiceState.isHostMutedMe -> Icons.Rounded.Lock
                                    voiceState.isMuted -> Icons.Rounded.MicOff
                                    else -> Icons.Rounded.Mic
                                },
                                contentDescription = null,
                                tint = voiceTint,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // State 3: Idle (neither Voice nor Music active) — clean, balanced twin Voice & Music pills
        else -> {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canUseVoice) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = surfacePill,
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(min = 76.dp)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable {
                                FeedbackManager.playUiTap()
                                onJoinVoice()
                            }
                            .testTag("game_top_bar_voice_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.HeadsetMic,
                                contentDescription = "Join live voice",
                                tint = emerald,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Voice",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp
                                ),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = surfacePill,
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(min = 76.dp)
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable {
                            FeedbackManager.playUiTap()
                            onOpenRoomDj()
                        }
                        .testTag("game_top_bar_music_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = "Open Music and Room DJ",
                            tint = djPalette.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Music",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeakingPulseDot(
    color: Color,
    dotSize: androidx.compose.ui.unit.Dp = 8.dp
) {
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
            .size(dotSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(color)
    )
}
