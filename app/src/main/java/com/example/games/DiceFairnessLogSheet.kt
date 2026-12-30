package com.example.games

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FeedbackManager
import com.example.ludo.ArenaRuleset
import com.example.ludo.LudoRollLogEntry
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.MorganRadii
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.nothingTokensFor

/**
 * Lightweight player metadata passed to [DiceFairnessLogSheet] so both Ludo and Snakes & Ladders
 * can render identical White Nothing OS ceramic / Dark OLED fairness telemetry.
 */
@Immutable
data class DiceFairnessPlayerItem(
    val uid: String,
    val name: String,
    val accentColor: Color
)

/**
 * Crisp `ModalBottomSheet` showing live fairness invariants, per-player or combined `1..6` roll
 * histogram bars (drawn cleanly via Compose `Canvas` rects), last-30 roll chip strip, and match
 * action counters (`Cuts`, `Bounty Cuts`, `Snakes Blocked`, `Powers Used`).
 *
 * Adapted cleanly to White Nothing OS ceramic light & Dark OLED palettes using
 * [nothingTokensFor] + `Geist Mono` + tabular digits (`tnum`) throughout.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiceFairnessLogSheet(
    gameLabel: String,
    ruleset: ArenaRuleset,
    rollHistory: List<LudoRollLogEntry>,
    players: List<DiceFairnessPlayerItem>,
    cutsMade: Int = 0,
    bountyCuts: Int = 0,
    snakesBlocked: Int = 0,
    powersUsed: Int = 0,
    isSnakes: Boolean = false,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)

    // null = Combined table distribution; non-null = specific player uid
    var selectedUid by remember(players) { mutableStateOf<String?>(null) }

    val filteredRolls = remember(rollHistory, selectedUid) {
        if (selectedUid == null) {
            rollHistory.filter { it.value in 1..6 }
        } else {
            rollHistory.filter { it.uid == selectedUid && it.value in 1..6 }
        }
    }

    val countsByFace = remember(filteredRolls) {
        IntArray(6).also { arr ->
            filteredRolls.forEach { entry ->
                arr[entry.value - 1]++
            }
        }
    }
    val totalRolls = filteredRolls.size
    val maxCount = remember(countsByFace) { (countsByFace.maxOrNull() ?: 0).coerceAtLeast(1) }
    val last30Rolls = remember(filteredRolls) { filteredRolls.takeLast(30).asReversed() }
    val playersByUid = remember(players) { players.associateBy { it.uid } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surfaceCard,
        shape = RoundedCornerShape(topStart = MorganRadii.sheet, topEnd = MorganRadii.sheet),
        modifier = modifier.testTag("dice_fairness_log_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.nothingRedDim,
                    border = BorderStroke(1.dp, tokens.nothingRed.copy(alpha = 0.45f)),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Casino,
                            contentDescription = null,
                            tint = tokens.nothingRedText,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$gameLabel • DICE FAIRNESS LOG",
                        style = TextStyle(
                            fontFamily = GeistMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp,
                            color = tokens.inkPrimary,
                            fontFeatureSettings = "tnum"
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Live audit • $totalRolls roll${if (totalRolls == 1) "" else "s"} tracked",
                        style = TextStyle(
                            fontFamily = GeistMonoFontFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = tokens.inkSecondary,
                            fontFeatureSettings = "tnum"
                        ),
                        maxLines = 1
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("dice_fairness_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close dice fairness log",
                        tint = tokens.inkSecondary
                    )
                }
            }

            // Active Ruleset + Fairness Locks Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val isDynamic = ruleset == ArenaRuleset.DYNAMIC_ARENA
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isDynamic) tokens.nothingRed else tokens.surfaceElevated,
                    border = BorderStroke(1.dp, if (isDynamic) tokens.nothingRed else tokens.hairlineStrong.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = ruleset.label.uppercase(),
                        style = TextStyle(
                            fontFamily = GeistMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.6.sp,
                            color = if (isDynamic) Color.White else tokens.inkPrimary,
                            fontFeatureSettings = "tnum"
                        ),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                FairnessLockChip(
                    label = "6→6→6 BANNED",
                    tint = tokens.inkPrimary,
                    bg = tokens.surfaceElevated,
                    border = tokens.hairline
                )
                FairnessLockChip(
                    label = "PURE ENDGAME",
                    tint = tokens.sageGreenTint,
                    bg = tokens.surfaceElevated,
                    border = tokens.hairline
                )
            }

            // Filter Pills: All | Per Player
            if (players.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FairnessFilterChip(
                        label = "ALL (${rollHistory.size})",
                        selected = selectedUid == null,
                        dotColor = tokens.inkPrimary,
                        onClick = {
                            FeedbackManager.playUiTap()
                            selectedUid = null
                        },
                        modifier = Modifier.testTag("fairness_filter_all")
                    )
                    players.forEach { p ->
                        val pCount = rollHistory.count { it.uid == p.uid && it.value in 1..6 }
                        FairnessFilterChip(
                            label = "${p.name.take(9).uppercase()} ($pCount)",
                            selected = selectedUid == p.uid,
                            dotColor = p.accentColor,
                            onClick = {
                                FeedbackManager.playUiTap()
                                selectedUid = p.uid
                            },
                            modifier = Modifier.testTag("fairness_filter_${p.uid}")
                        )
                    }
                }
            }

            // 1..6 Histogram Bars (drawn cleanly via Compose Canvas rects)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = tokens.surfaceLow,
                border = BorderStroke(1.dp, tokens.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "1–6 DISTRIBUTION",
                            style = TextStyle(
                                fontFamily = GeistMonoFontFamily,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp,
                                color = tokens.inkSecondary
                            )
                        )
                        Text(
                            text = "EXPECTED ~16.7%",
                            style = TextStyle(
                                fontFamily = GeistMonoFontFamily,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.inkTertiary,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }

                    val expectedLineColor = tokens.hairlineStrong.copy(alpha = 0.35f)
                    val trackColor = tokens.hairline.copy(alpha = 0.55f)
                    val activeBarColor = if (selectedUid == null) {
                        tokens.inkPrimary
                    } else {
                        playersByUid[selectedUid]?.accentColor ?: tokens.inkPrimary
                    }
                    val redSixBar = tokens.nothingRed

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        for (faceIdx in 0 until 6) {
                            val face = faceIdx + 1
                            val count = countsByFace[faceIdx]
                            val pct = if (totalRolls > 0) (count * 100f / totalRolls) else 0f
                            val fillRatio = if (totalRolls > 0) (count.toFloat() / maxCount.toFloat()).coerceIn(0.05f, 1f) else 0f
                            val barTint = if (face == 6) redSixBar else activeBarColor
                            val expectedRatio = if (totalRolls > 0) {
                                ((totalRolls / 6f) / maxCount.toFloat()).coerceIn(0.05f, 1f)
                            } else {
                                0.5f
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (totalRolls > 0) "$count" else "0",
                                    style = TextStyle(
                                        fontFamily = GeistMonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (face == 6 && count > 0) tokens.nothingRedText else tokens.inkPrimary,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    maxLines = 1
                                )
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(92.dp)
                                ) {
                                    val w = size.width
                                    val h = size.height
                                    val barW = w * 0.68f
                                    val barX = (w - barW) * 0.5f
                                    // Track
                                    drawRoundRect(
                                        color = trackColor,
                                        topLeft = Offset(barX, 0f),
                                        size = Size(barW, h),
                                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                    )
                                    // Expected average tick line
                                    if (totalRolls >= 6) {
                                        val expY = (h * (1f - expectedRatio)).coerceIn(2f, h - 2f)
                                        drawLine(
                                            color = expectedLineColor,
                                            start = Offset(0f, expY),
                                            end = Offset(w, expY),
                                            strokeWidth = 1.dp.toPx()
                                        )
                                    }
                                    // Filled bar
                                    if (fillRatio > 0f) {
                                        val barH = (h * fillRatio).coerceAtLeast(6.dp.toPx())
                                        drawRoundRect(
                                            color = barTint,
                                            topLeft = Offset(barX, h - barH),
                                            size = Size(barW, barH),
                                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (face == 6) tokens.nothingRedDim else tokens.surfaceCard)
                                        .border(
                                            width = 1.dp,
                                            color = if (face == 6) tokens.nothingRed.copy(alpha = 0.65f) else tokens.hairline,
                                            shape = RoundedCornerShape(6.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = face.toString(),
                                        style = TextStyle(
                                            fontFamily = GeistMonoFontFamily,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Black,
                                            color = if (face == 6) tokens.nothingRedText else tokens.inkPrimary,
                                            fontFeatureSettings = "tnum"
                                        )
                                    )
                                }
                                Text(
                                    text = if (totalRolls > 0) "${pct.toInt()}%" else "—",
                                    style = TextStyle(
                                        fontFamily = GeistMonoFontFamily,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.inkTertiary,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Key Tactical Stats Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isSnakes) {
                    FairnessStatTile(
                        label = "SNAKES BLOCKED",
                        value = snakesBlocked.toString(),
                        accent = tokens.frostedBlueTint,
                        modifier = Modifier.weight(1f)
                    )
                    FairnessStatTile(
                        label = "BUMPS",
                        value = cutsMade.toString(),
                        accent = tokens.nothingRedText,
                        modifier = Modifier.weight(1f)
                    )
                    FairnessStatTile(
                        label = "POWERS",
                        value = powersUsed.toString(),
                        accent = tokens.sageGreenTint,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    FairnessStatTile(
                        label = "CUTS",
                        value = cutsMade.toString(),
                        accent = tokens.inkPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    FairnessStatTile(
                        label = "BOUNTY",
                        value = bountyCuts.toString(),
                        accent = tokens.nothingRedText,
                        modifier = Modifier.weight(1f)
                    )
                    FairnessStatTile(
                        label = "POWERS",
                        value = powersUsed.toString(),
                        accent = tokens.sageGreenTint,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            HorizontalDivider(color = tokens.hairline)

            // Last 30 Rolls Chip Strip
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "LAST ${last30Rolls.size.coerceAtMost(30)} ROLLS (NEWEST FIRST)",
                    style = TextStyle(
                        fontFamily = GeistMonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        color = tokens.inkSecondary,
                        fontFeatureSettings = "tnum"
                    )
                )
                if (last30Rolls.isEmpty()) {
                    Text(
                        text = "No rolls recorded yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.inkTertiary
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        last30Rolls.forEach { entry ->
                            val isSix = entry.value == 6
                            val ownerAccent = playersByUid[entry.uid]?.accentColor ?: tokens.inkSecondary
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSix) tokens.nothingRed else tokens.surfaceElevated)
                                    .border(
                                        width = 1.2.dp,
                                        color = if (isSix) tokens.nothingRed else ownerAccent.copy(alpha = 0.7f),
                                        shape = RoundedCornerShape(8.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = entry.value.toString(),
                                    style = TextStyle(
                                        fontFamily = GeistMonoFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Black,
                                        color = if (isSix) Color.White else tokens.inkPrimary,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FairnessLockChip(
    label: String,
    tint: Color,
    bg: Color,
    border: Color
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.VerifiedUser,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = label,
                style = TextStyle(
                    fontFamily = GeistMonoFontFamily,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    color = tint,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun FairnessFilterChip(
    label: String,
    selected: Boolean,
    dotColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) tokens.inkPrimary else tokens.surfaceElevated,
        border = BorderStroke(1.dp, if (selected) tokens.inkPrimary else tokens.hairline),
        modifier = modifier.heightIn(min = 36.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (selected) Color.White else dotColor)
            )
            Text(
                text = label,
                style = TextStyle(
                    fontFamily = GeistMonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) tokens.surfaceCard else tokens.inkPrimary,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun FairnessStatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tokens.surfaceElevated.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, tokens.hairline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = TextStyle(
                    fontFamily = GeistMonoFontFamily,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    color = tokens.inkSecondary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = TextStyle(
                    fontFamily = GeistMonoFontFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = accent,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1
            )
        }
    }
}
