package com.example.truthdare

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import com.example.ui.components.NothingMatrixLoader
import com.example.ui.theme.nothingTokensFor
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.data.AudioPlaybackUiState
import com.example.data.FeedbackManager
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.withTabularDigits

internal val TdTruthTeal = Color(0xFF1FA696)
internal val TdDareEmber = Color(0xFFE85A34)
internal val TdStageGold = Color(0xFFFFC145)
internal val TdPassEmerald = Color(0xFF22C55E)
internal val TdFailCoral = Color(0xFFFF5C6C)

internal fun formatSecondsMmSs(totalSec: Int): String {
    val safe = totalSec.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "$mins:${secs.toString().padStart(2, '0')}"
}

/**
 * Compact announcement pill posted into the GC the instant the selected player chooses TRUTH or DARE.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TruthDareChoiceChatPill(
    parsed: ParsedTruthDareChoicePill,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val isDare = parsed.choice == TruthDareChoice.DARE
    val accent = if (isDare) TdDareEmber else TdTruthTeal
    val bg = if (colors.isDark) {
        if (isDare) Color(0xFF291612) else Color(0xFF102422)
    } else {
        if (isDare) Color(0xFFFFEFEA) else Color(0xFFE7F8F5)
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.1.dp, accent.copy(alpha = 0.60f)),
        shadowElevation = 2.dp,
        modifier = modifier
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
                onLongClick = { onLongPress() }
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(
                imageVector = if (isDare) Icons.Rounded.LocalFireDepartment else Icons.Rounded.Casino,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = "${parsed.performerName} chose ${parsed.choice.label}!",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp
                ),
                color = accent
            )
            Text(
                text = "R${parsed.roundNumber}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp
                ),
                color = colors.textSecondary
            )
        }
    }
}

/**
 * Styled editorial Truth & Dare Challenge Card rendered inside the Group Chat timeline,
 * supporting both typed prompts and inline playable Voice Note prompts.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TruthDareChallengeChatCard(
    messageId: String,
    parsed: ParsedTruthDareChallenge,
    audioState: AudioPlaybackUiState,
    onToggleAudioPlay: (String, String) -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val isDare = parsed.choice == TruthDareChoice.DARE
    val accent = if (isDare) TdDareEmber else TdTruthTeal
    val bgTop = if (colors.isDark) {
        if (isDare) Color(0xFF2B1612) else Color(0xFF102422)
    } else {
        if (isDare) Color(0xFFFFEFEA) else Color(0xFFE7F8F5)
    }
    val bgBottom = if (colors.isDark) Color(0xFF171312) else Color(0xFFFFFBF4)

    val audioPlayId = "td_msg_$messageId"
    val isThisAudioActive = audioState.activeMessageId == audioPlayId
    val isPlaying = isThisAudioActive && audioState.isPlaying
    val isBuffering = isThisAudioActive && audioState.isBuffering

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        border = BorderStroke(1.25.dp, accent.copy(alpha = 0.65f)),
        shadowElevation = 4.dp,
        modifier = modifier
            .widthIn(min = 238.dp, max = 308.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
                onLongClick = { onLongPress() }
            )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = accent
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isDare) Icons.Rounded.LocalFireDepartment else Icons.Rounded.Casino,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "${parsed.choice.label} · R${parsed.roundNumber}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = 10.sp,
                                letterSpacing = 0.6.sp
                            ),
                            color = Color.White
                        )
                    }
                }
                Text(
                    text = "${parsed.askerName} → ${parsed.performerName}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp
                    ),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (parsed.promptText.isNotBlank()) {
                Text(
                    text = parsed.promptText,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.5.sp,
                        lineHeight = 21.sp
                    ),
                    color = colors.textPrimary
                )
            }

            if (parsed.audioUrl.isNotBlank()) {
                TruthDareVoicePromptPill(
                    label = "Voice ${parsed.choice.label}",
                    durationSec = parsed.audioDurationSec,
                    accent = accent,
                    isPlaying = isPlaying,
                    isBuffering = isBuffering,
                    onClick = {
                        FeedbackManager.playUiTap()
                        onToggleAudioPlay(audioPlayId, parsed.audioUrl)
                    }
                )
            }

            Text(
                text = "Complete it right here with text, VN, photo/video, or Agora Live Voice!",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                color = accent.copy(alpha = 0.9f)
            )
        }
    }
}

@Composable
internal fun TruthDareVoicePromptPill(
    label: String,
    durationSec: Int,
    accent: Color,
    isPlaying: Boolean,
    isBuffering: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .morganBounceClick(pressedScale = 0.97f, onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center
            ) {
                if (isBuffering) {
                    NothingMatrixLoader(
                        sizeDp = 18.dp,
                        tokens = nothingTokensFor(isDark = true).copy(
                            inkPrimary = Color.White,
                            nothingRed = Color.White
                        )
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause voice challenge" else "Play voice challenge",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isPlaying) "Playing $label…" else label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = formatSecondsMmSs(durationSec.coerceAtLeast(1)),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp
                        ).withTabularDigits(),
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

/**
 * Compact styled Round Result milestone pill auto-posted into the chat timeline.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TruthDareResultChatPill(
    parsed: ParsedTruthDareResult,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val accent = TdPassEmerald
    val bgColor = if (colors.isDark) Color(0xFF11231A) else Color(0xFFEAFBF1)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = BorderStroke(1.1.dp, accent.copy(alpha = 0.55f)),
        shadowElevation = 2.dp,
        modifier = modifier
            .widthIn(min = 210.dp, max = 300.dp)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
                onLongClick = { onLongPress() }
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "R${parsed.roundNumber} · ${parsed.scoreLabel} / 10  ✓",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.5.sp
                    ).withTabularDigits(),
                    color = accent
                )
                Text(
                    text = "${parsed.performerName} completed ${parsed.choice.label} · Crossed off wheel",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = colors.textSecondary
                )
            }
        }
    }
}

/**
 * Permanent Editorial Leaderboard Card rendered for `type = "td_leaderboard"` messages
 * saved directly into the Group Chat's Firestore history.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TruthDareLeaderboardChatCard(
    parsed: ParsedTruthDareLeaderboard,
    onShareFlexCard: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val bgTop = if (colors.isDark) Color(0xFF251B14) else Color(0xFFFFF8EB)
    val bgBottom = if (colors.isDark) Color(0xFF151210) else Color(0xFFFFFDF8)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent,
        border = BorderStroke(
            width = 1.4.dp,
            brush = Brush.verticalGradient(listOf(TdStageGold, TdDareEmber.copy(alpha = 0.75f)))
        ),
        shadowElevation = 6.dp,
        modifier = modifier
            .widthIn(min = 264.dp, max = 324.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
                onLongClick = { onLongPress() }
            )
            .testTag("td_saved_leaderboard_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = TdStageGold.copy(alpha = 0.20f),
                    border = BorderStroke(1.dp, TdStageGold.copy(alpha = 0.65f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = TdStageGold,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "TRUTH & DARE LEADERBOARD",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = 9.5.sp,
                                letterSpacing = 0.6.sp
                            ),
                            color = TdStageGold
                        )
                    }
                }
                if (parsed.dateLabel.isNotBlank()) {
                    Text(
                        text = parsed.dateLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = colors.textSecondary
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                parsed.entries.forEachIndexed { idx, row ->
                    val medal = when (idx) {
                        0 -> "🥇"
                        1 -> "🥈"
                        2 -> "🥉"
                        else -> "#${row.rank}"
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (idx == 0) {
                            TdStageGold.copy(alpha = if (colors.isDark) 0.18f else 0.22f)
                        } else {
                            colors.surfaceElevated.copy(alpha = 0.85f)
                        },
                        border = BorderStroke(
                            width = if (idx == 0) 1.1.dp else 0.75.dp,
                            color = if (idx == 0) TdStageGold.copy(alpha = 0.65f) else colors.hairline.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = medal,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.Black
                                ),
                                color = if (idx == 0) TdStageGold else colors.textSecondary,
                                modifier = Modifier.width(26.dp)
                            )
                            MorganSquircleAvatar(
                                name = row.name,
                                photoUrl = row.photoUrl,
                                size = 28.dp,
                                seed = row.uid.ifBlank { row.name }
                            )
                            Text(
                                text = row.name,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (idx == 0) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    fontSize = 13.sp
                                ),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${row.scoreLabel} / 10",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp
                                ).withTabularDigits(),
                                color = if (idx == 0) TdStageGold else TdPassEmerald
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    FeedbackManager.playUiTap()
                    onShareFlexCard()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = TdStageGold,
                    contentColor = Color(0xFF141110)
                ),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .testTag("td_saved_leaderboard_share_flex_btn")
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Share Flex Card",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    )
                )
            }
        }
    }
}
