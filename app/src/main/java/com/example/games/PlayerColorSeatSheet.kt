package com.example.games

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FeedbackManager
import com.example.ludo.LudoEngine
import com.example.ludo.LudoSeat
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.withTabularDigits
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Immutable
data class ColorSwatchOption(
    val colorIndex: Int,
    val label: String,
    val color: Color,
    val occupantUid: String? = null,
    val occupantName: String? = null,
    val isCurrent: Boolean = false
)

@Immutable
data class SeatPositionOption(
    val seatIndex: Int,
    val label: String,
    val occupantUid: String? = null,
    val occupantName: String? = null,
    val isCurrent: Boolean = false
)

/**
 * Reusable M3 bottom sheet for host-controlled player color assignment, atomic swap,
 * and optional turn-order position selection across Ludo and Snakes & Ladders lobbies.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlayerColorSeatSheet(
    targetUid: String,
    targetName: String,
    targetAvatarUrl: String,
    currentColorLabel: String,
    currentColor: Color,
    currentSeatLabel: String,
    colorOptions: List<ColorSwatchOption>,
    seatOptions: List<SeatPositionOption> = emptyList(),
    showSeparateSeatRow: Boolean = false,
    helperNote: String? = null,
    onSelectColor: (colorIndex: Int) -> Unit,
    onSelectSeat: (seatIndex: Int) -> Unit = {},
    onDismiss: () -> Unit
) {
    val colors = MorganTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val animatedRing by animateColorAsState(
        targetValue = currentColor,
        animationSpec = tween(220),
        label = "sheet_player_ring"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("player_color_seat_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(2.5.dp, animatedRing, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    MorganSquircleAvatar(
                        name = targetName,
                        photoUrl = targetAvatarUrl,
                        size = 46.dp
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Assign $targetName",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = animatedRing.copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, animatedRing.copy(alpha = 0.7f))
                        ) {
                            Text(
                                text = currentColorLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                        if (currentSeatLabel.isNotBlank()) {
                            Surface(
                                shape = CircleShape,
                                color = colors.surfaceElevated,
                                border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.65f))
                            ) {
                                Text(
                                    text = currentSeatLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (!helperNote.isNullOrBlank()) {
                Text(
                    text = helperNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }

            // Color Swatches Grid
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Color",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    colorOptions.forEach { option ->
                        val isOccupiedByOther = option.occupantUid != null && option.occupantUid != targetUid
                        val contentOnSwatch = if (option.color.luminance() > 0.55f) Color(0xFF1F1B16) else Color.White
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    FeedbackManager.playUiTap()
                                    if (!option.isCurrent) {
                                        onSelectColor(option.colorIndex)
                                    }
                                    onDismiss()
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("color_swatch_${option.colorIndex}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(option.color)
                                    .border(
                                        width = if (option.isCurrent) 3.dp else 1.5.dp,
                                        color = when {
                                            option.isCurrent -> colors.textPrimary
                                            isOccupiedByOther -> colors.accentGold
                                            else -> Color.White.copy(alpha = 0.55f)
                                        },
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                when {
                                    option.isCurrent -> {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Current color ${option.label}",
                                            tint = contentOnSwatch,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    isOccupiedByOther -> {
                                        val initial = option.occupantName
                                            ?.trim()
                                            ?.removePrefix("@")
                                            ?.firstOrNull()
                                            ?.uppercaseChar()
                                            ?.toString()
                                            .orEmpty()
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.Black.copy(alpha = 0.42f),
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = initial.ifBlank { "⇄" },
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontSize = 11.sp
                                                    ),
                                                    color = Color.White
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (option.isCurrent) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    fontSize = 11.sp
                                ),
                                color = colors.textPrimary,
                                maxLines = 1
                            )
                            Text(
                                text = when {
                                    option.isCurrent -> "Current"
                                    isOccupiedByOther -> "⇄ ${option.occupantName?.take(8).orEmpty()}"
                                    else -> "Free"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                color = if (isOccupiedByOther) colors.accentGold else colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            // Optional separate Turn-Order Position Row (e.g. Snakes & Ladders)
            if (showSeparateSeatRow && seatOptions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Turn Order Position",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        seatOptions.forEach { seatOpt ->
                            val occupiedByOther = seatOpt.occupantUid != null && seatOpt.occupantUid != targetUid
                            Surface(
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    if (!seatOpt.isCurrent) {
                                        onSelectSeat(seatOpt.seatIndex)
                                    }
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = if (seatOpt.isCurrent) colors.primaryContainer else colors.surfaceElevated,
                                border = BorderStroke(
                                    width = if (seatOpt.isCurrent) 1.5.dp else 1.dp,
                                    color = when {
                                        seatOpt.isCurrent -> colors.primary
                                        occupiedByOther -> colors.accentGold.copy(alpha = 0.65f)
                                        else -> colors.hairline.copy(alpha = 0.7f)
                                    }
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("seat_pill_${seatOpt.seatIndex}")
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = seatOpt.label,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold).withTabularDigits(),
                                        color = if (seatOpt.isCurrent) colors.primary else colors.textPrimary
                                    )
                                    Text(
                                        text = when {
                                            seatOpt.isCurrent -> "Current"
                                            occupiedByOther -> "⇄ Swap"
                                            else -> "Free"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                        color = if (occupiedByOther) colors.accentGold else colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

/**
 * Compact visual preview of Ludo board corners (4-corner square or 6-seat hex) showing
 * which player currently owns each corner/color while waiting in the lobby.
 */
@Composable
fun LudoMiniCornerPreview(
    maxPlayers: Int,
    seatInitials: Map<Int, String>,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val isNothing = colors.isNothing
    val nothingTokens = com.example.ui.theme.nothingTokensFor(colors.isDark)
    val allowedSeats = LudoEngine.seatOrderForMaxPlayers(maxPlayers.coerceIn(2, 6))
    val isHex = maxPlayers >= 5
    val occupiedCount = allowedSeats.count { seatInitials.containsKey(it) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isNothing) nothingTokens.surfaceCard else colors.surfaceElevated,
        border = BorderStroke(1.dp, if (isNothing) nothingTokens.hairline else colors.hairline.copy(alpha = 0.65f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(modifier = Modifier.size(54.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val boardR = CornerRadius(9.dp.toPx(), 9.dp.toPx())
                    // Base plate + crisp machined hairline bezel
                    drawRoundRect(
                        color = if (isNothing) nothingTokens.bgBase else colors.surface,
                        topLeft = Offset.Zero,
                        size = Size(w, h),
                        cornerRadius = boardR
                    )
                    drawRoundRect(
                        color = if (isNothing) nothingTokens.hairlineStrong else colors.hairline.copy(alpha = 0.7f),
                        topLeft = Offset(0.5f, 0.5f),
                        size = Size(w - 1f, h - 1f),
                        cornerRadius = boardR,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                    )
                    if (!isHex) {
                        val cell = w * 0.37f
                        val pad = w * 0.08f
                        val cornerPos = mapOf(
                            0 to Offset(pad, h - pad - cell), // Red bottom-left
                            1 to Offset(pad, pad),            // Green top-left
                            2 to Offset(w - pad - cell, pad), // Yellow top-right
                            3 to Offset(w - pad - cell, h - pad - cell) // Blue bottom-right
                        )
                        // Subtle center cross track cue
                        drawLine(
                            color = colors.hairline.copy(alpha = 0.38f),
                            start = Offset(w / 2f, pad),
                            end = Offset(w / 2f, h - pad),
                            strokeWidth = 1.dp.toPx()
                        )
                        drawLine(
                            color = colors.hairline.copy(alpha = 0.38f),
                            start = Offset(pad, h / 2f),
                            end = Offset(w - pad, h / 2f),
                            strokeWidth = 1.dp.toPx()
                        )
                        cornerPos.forEach { (seatIdx, pt) ->
                            val enabled = seatIdx in allowedSeats
                            val occupied = seatInitials.containsKey(seatIdx)
                            val seatColor = LudoSeat.fromIndex(seatIdx).color
                            val rCorner = CornerRadius(4.5.dp.toPx(), 4.5.dp.toPx())
                            drawRoundRect(
                                color = when {
                                    occupied -> seatColor
                                    enabled -> seatColor.copy(alpha = 0.24f)
                                    else -> colors.hairline.copy(alpha = 0.16f)
                                },
                                topLeft = pt,
                                size = Size(cell, cell),
                                cornerRadius = rCorner
                            )
                            if (occupied) {
                                // Crisp inner bezel + center ready pip
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.45f),
                                    topLeft = Offset(pt.x + 1f, pt.y + 1f),
                                    size = Size(cell - 2f, cell - 2f),
                                    cornerRadius = rCorner,
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.8.dp.toPx())
                                )
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.9f),
                                    radius = cell * 0.16f,
                                    center = Offset(pt.x + cell / 2f, pt.y + cell / 2f)
                                )
                            }
                        }
                        // Center home diamond dot
                        drawCircle(
                            color = if (isNothing) nothingTokens.nothingRed else colors.accentGold,
                            radius = w * 0.065f,
                            center = Offset(w / 2f, h / 2f)
                        )
                    } else {
                        val cx = w / 2f
                        val cy = h / 2f
                        val r = w * 0.34f
                        val dotR = w * 0.115f
                        drawCircle(
                            color = colors.hairline.copy(alpha = 0.45f),
                            radius = r,
                            center = Offset(cx, cy),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.9.dp.toPx())
                        )
                        for (i in 0 until 6) {
                            val angle = (-90.0 + i * 60.0) * PI / 180.0
                            val dx = (cx + cos(angle) * r).toFloat()
                            val dy = (cy + sin(angle) * r).toFloat()
                            val seatColor = LudoSeat.fromIndex(i).color
                            val occupied = seatInitials.containsKey(i)
                            drawCircle(
                                color = if (occupied) seatColor else seatColor.copy(alpha = 0.24f),
                                radius = dotR,
                                center = Offset(dx, dy)
                            )
                            if (occupied) {
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.65f),
                                    radius = dotR,
                                    center = Offset(dx, dy),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.9.dp.toPx())
                                )
                            }
                        }
                        drawCircle(
                            color = if (isNothing) nothingTokens.nothingRed else colors.accentGold,
                            radius = w * 0.06f,
                            center = Offset(cx, cy)
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isHex) "6-Corner Board Map" else "Corner & Color Map",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold).withTabularDigits(),
                        color = colors.textPrimary
                    )
                    Surface(
                        shape = CircleShape,
                        color = if (occupiedCount == allowedSeats.size) {
                            (if (isNothing) nothingTokens.nothingRed else colors.success).copy(alpha = 0.16f)
                        } else {
                            colors.surface
                        },
                        border = BorderStroke(
                            0.8.dp,
                            if (occupiedCount == allowedSeats.size) {
                                (if (isNothing) nothingTokens.nothingRed else colors.success).copy(alpha = 0.55f)
                            } else {
                                colors.hairline.copy(alpha = 0.7f)
                            }
                        )
                    ) {
                        Text(
                            text = "$occupiedCount/${allowedSeats.size} READY",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.4.sp
                            ).withTabularDigits(),
                            color = if (occupiedCount == allowedSeats.size) {
                                if (isNothing) nothingTokens.nothingRed else colors.success
                            } else {
                                colors.textSecondary
                            },
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                val summary = allowedSeats.joinToString(" · ") { idx ->
                    val label = LudoSeat.fromIndex(idx).label
                    val who = seatInitials[idx]
                    if (who != null) "$label ($who)" else "$label (Free)"
                }
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp).withTabularDigits(),
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
