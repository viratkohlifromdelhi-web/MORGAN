package com.example.chess

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ChessMatchSummary
import com.example.data.FeedbackManager
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.withTabularDigits
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MATCH_DATE_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.getDefault())

/**
 * Editorial Post-Match Chess Review modal launched from Profile's Chess Career recent matches.
 * Displays outcome, ELO rating delta, accuracy %, Brilliant/Great/Best move breakdown, and
 * a one-tap Play Again jump to the Chess Arena.
 */
@Composable
fun ChessPostMatchScreen(
    match: ChessMatchSummary,
    onDismiss: () -> Unit,
    onPlayChess: () -> Unit
) {
    val colors = MorganTheme.colors
    val outcomeUpper = match.result.uppercase()
    val outcomeColor = when (outcomeUpper) {
        "WIN" -> Color(0xFF4ADE80)
        "DRAW" -> colors.accentGold
        else -> Color(0xFFFF6B6B)
    }
    val outcomeTitle = when (outcomeUpper) {
        "WIN" -> "Victory"
        "DRAW" -> "Draw"
        else -> "Defeat"
    }
    val eloDeltaLabel = when {
        match.eloDelta > 0 -> "+${match.eloDelta} ELO"
        match.eloDelta < 0 -> "${match.eloDelta} ELO"
        else -> "0 ELO"
    }
    val dateLabel = remember(match.playedAtMs) {
        if (match.playedAtMs > 0L) {
            Instant.ofEpochMilli(match.playedAtMs)
                .atZone(ZoneId.systemDefault())
                .format(MATCH_DATE_FORMATTER)
        } else {
            ""
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.hairline),
            shadowElevation = 20.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 460.dp)
                .testTag("chess_post_match_review_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(outcomeColor.copy(alpha = 0.16f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEvents,
                                contentDescription = null,
                                tint = outcomeColor,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Chess Match Review",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.textPrimary
                            )
                            Text(
                                text = buildString {
                                    append("vs ${match.opponentName.ifBlank { "Opponent" }}")
                                    if (dateLabel.isNotBlank()) append(" • $dateLabel")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            FeedbackManager.playUiTap()
                            onDismiss()
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("chess_post_match_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close review",
                            tint = colors.textSecondary
                        )
                    }
                }

                // Outcome & Rating Delta Banner
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.dp, outcomeColor.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = outcomeTitle,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = outcomeColor
                            )
                            Text(
                                text = listOfNotNull(
                                    match.reason.takeIf { it.isNotBlank() },
                                    match.timeControl.takeIf { it.isNotBlank() },
                                    "${match.moveCount} plies"
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Surface(
                                shape = CircleShape,
                                color = outcomeColor.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = eloDeltaLabel,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.ExtraBold
                                    ).withTabularDigits(),
                                    color = outcomeColor,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Rating ${match.eloAfter}",
                                style = MaterialTheme.typography.labelSmall.withTabularDigits(),
                                color = colors.textSecondary
                            )
                        }
                    }
                }

                // Accuracy + Move Quality Tiles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReviewStatBox(
                        label = "Accuracy",
                        value = "${match.accuracyPercent}%",
                        accent = colors.primary,
                        modifier = Modifier.weight(1.15f)
                    )
                    ReviewStatBox(
                        label = "Brilliant",
                        value = match.brilliantMoves.toString(),
                        accent = Color(0xFF22D3EE),
                        icon = Icons.Rounded.AutoAwesome,
                        modifier = Modifier.weight(1f)
                    )
                    ReviewStatBox(
                        label = "Great",
                        value = match.greatMoves.toString(),
                        accent = Color(0xFF60A5FA),
                        icon = Icons.Rounded.Star,
                        modifier = Modifier.weight(1f)
                    )
                    ReviewStatBox(
                        label = "Best",
                        value = match.bestMoves.toString(),
                        accent = Color(0xFF4ADE80),
                        icon = Icons.Rounded.CheckCircle,
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(color = colors.hairline, thickness = 0.6.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceElevated,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Close",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary
                            )
                        }
                    }
                    Button(
                        onClick = {
                            FeedbackManager.playUiTap()
                            onDismiss()
                            onPlayChess()
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp)
                            .testTag("chess_post_match_play_again_button")
                    ) {
                        Text(
                            text = "Play Chess",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewStatBox(
    label: String,
    value: String,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceElevated)
            .padding(vertical = 10.dp, horizontal = 6.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(15.dp)
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            ).withTabularDigits(),
            color = accent,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
