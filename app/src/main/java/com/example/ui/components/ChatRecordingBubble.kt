package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.RecordingSyncState
import com.example.audio.VaultRecordingItem
import com.example.audio.VaultRecordingPlayer
import com.example.audio.formatPlaybackSpeed
import com.example.audio.formatRecordingBytes
import com.example.audio.formatRecordingDuration
import com.example.data.ChatMessage
import com.example.data.FeedbackManager
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.nothingTokensFor

/**
 * Flagship in-chat HQ Game Recording bubble (`MessageType.VAULT_RECORDING`) adaptive to
 * Dark / Light / Nothing OS themes. Uses the shared singleton [VaultRecordingPlayer] so
 * only one recording plays at a time and supports seeking + 1x/1.25x/1.5x/2x speed.
 */
@Composable
fun ChatRecordingBubble(
    message: ChatMessage,
    isOutgoing: Boolean,
    onOpenMatchAnalysis: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)
    val playback by VaultRecordingPlayer.state.collectAsStateWithLifecycle()

    val item = remember(
        message.id,
        message.text,
        message.mediaUrl,
        message.fileName,
        message.mediaDurationMs,
        message.durationSec,
        message.fileSize,
        message.metaLabel,
        message.gameType,
        message.roomCode,
        message.roomId,
        message.storageKey
    ) {
        val parts = message.metaLabel.split("|")
        val recId = parts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: message.id
        val quality = parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: "HQ"
        val recorder = parts.getOrNull(2)?.takeIf { it.isNotBlank() } ?: "member"
        val storageKey = message.storageKey.orEmpty()
        val mediaUrl = message.mediaUrl.orEmpty()
        val storageProvider = when {
            storageKey.startsWith("supabase:") -> "supabase"
            mediaUrl.startsWith("file:", ignoreCase = true) -> VaultRecordingItem.LOCAL_STORAGE_PROVIDER
            else -> "b2"
        }
        val syncState = when {
            mediaUrl.startsWith("http", ignoreCase = true) -> RecordingSyncState.CLOUD_ONLY.wire
            else -> RecordingSyncState.LOCAL_ONLY.wire
        }
        VaultRecordingItem(
            id = recId,
            title = message.text.ifBlank { message.fileName?.ifBlank { "Game Recording" } ?: "Game Recording" },
            gameType = message.gameType.ifBlank { "GAME" },
            roomCode = message.roomCode,
            matchId = message.roomId,
            qualityLabel = quality,
            durationMs = message.mediaDurationMs.takeIf { it > 0L } ?: ((message.durationSec ?: 0L) * 1000L),
            fileSizeBytes = message.fileSize ?: 0L,
            audioUrl = mediaUrl,
            remoteUrl = mediaUrl.takeIf { it.startsWith("http", ignoreCase = true) }.orEmpty(),
            storageProvider = storageProvider,
            storagePath = storageKey.removePrefix("supabase:"),
            storageKey = storageKey.removePrefix("supabase:"),
            recordedByUsername = recorder,
            syncState = syncState
        )
    }

    val isActive = playback.activeRecordingId == item.id
    val isPlaying = isActive && playback.isPlaying
    val isBuffering = isActive && playback.isBuffering
    val durationMs = if (isActive && playback.durationMs > 0L) playback.durationMs else item.durationMs.coerceAtLeast(1L)
    val positionMs = if (isActive) playback.positionMs.coerceIn(0L, durationMs) else 0L

    val accent = if (isOutgoing) colors.accentGold else colors.primary
    val onAccentIcon = if (accent.luminance() > 0.5f) Color(0xFF0B0B0D) else Color.White
    val qualityTint = if (colors.isDark) tokens.sageGreenTint else tokens.inkSecondary
    val bgColor = if (isOutgoing) colors.surfaceElevated else colors.surface
    val controlTokens = remember(tokens, accent, onAccentIcon) {
        tokens.copy(
            nothingRed = accent,
            dotMatrixActive = onAccentIcon,
            dotMatrixInactive = onAccentIcon.copy(alpha = 0.25f)
        )
    }
    val sliderTokens = remember(tokens, accent, colors.hairline) {
        tokens.copy(
            nothingRed = accent,
            dotMatrixActive = accent,
            hairlineStrong = colors.hairline.copy(alpha = 0.7f)
        )
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = bgColor,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
        modifier = modifier
            .widthIn(min = 240.dp, max = 304.dp)
            .testTag("chat_recording_bubble_${message.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Game Recording • ${item.gameType}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = GeistMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    ),
                    color = accent,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = qualityTint.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = item.qualityBadge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 9.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = qualityTint,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            // Title + Play button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = {
                        FeedbackManager.playUiTap()
                        VaultRecordingPlayer.togglePlay(context, item)
                    },
                    shape = CircleShape,
                    color = accent,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isBuffering) {
                            NothingMatrixLoader(
                                sizeDp = 22.dp,
                                tokens = controlTokens
                            )
                        } else {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause recording" else "Play recording",
                                tint = onAccentIcon
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "by @${item.recordedByUsername} • ${formatRecordingBytes(item.fileSizeBytes)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontSize = 10.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isActive && !playback.error.isNullOrBlank()) {
                Text(
                    text = playback.error.orEmpty(),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.danger
                )
            }

            // Seek slider + speed chip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatRecordingDuration(if (isActive) positionMs else item.durationMs),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = GeistMonoFontFamily,
                        fontSize = 10.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = colors.textSecondary
                )
                NothingSeekSlider(
                    progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                    onSeek = { frac -> VaultRecordingPlayer.seekTo(item.id, (frac * durationMs).toLong()) },
                    enabled = isActive,
                    tokens = sliderTokens,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp)
                )
                Surface(
                    onClick = { VaultRecordingPlayer.cycleSpeed() },
                    shape = RoundedCornerShape(8.dp),
                    color = colors.canvas,
                    border = BorderStroke(0.8.dp, colors.hairline),
                    modifier = Modifier.heightIn(min = 32.dp)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = formatPlaybackSpeed(playback.speed),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = colors.textPrimary
                        )
                    }
                }
            }

            if (item.matchId.isNotBlank() && onOpenMatchAnalysis != null) {
                Surface(
                    onClick = { onOpenMatchAnalysis(item.matchId) },
                    shape = RoundedCornerShape(10.dp),
                    color = colors.canvas,
                    border = BorderStroke(0.8.dp, colors.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 38.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "View Match Analysis",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = accent
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    }
}
