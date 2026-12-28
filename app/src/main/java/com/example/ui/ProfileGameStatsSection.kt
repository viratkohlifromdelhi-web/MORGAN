package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ChessMatchSummary
import com.example.data.ChessProfileStats
import com.example.data.FeedbackManager
import com.example.data.LudoProfileStats
import com.example.data.StrikePitchProfileStats
import com.example.ui.components.MorganPillButton
import com.example.ui.components.MorganTonalCard
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganEditorial
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.withTabularDigits

private enum class StatsFocus(val label: String) {
    ALL("All"),
    LUDO("Ludo"),
    CHESS("Chess"),
    STRIKE("Strike Pitch")
}

private val LudoAccent = Color(0xFFFF7A59)
private val ChessAccent = Color(0xFF6EA8FF)
private val StrikeAccent = Color(0xFF3CD98D)

@Composable
internal fun ProfileGameStatsSection(
    ludoStats: LudoProfileStats,
    chessStats: ChessProfileStats,
    strikeStats: StrikePitchProfileStats,
    friendsCount: Int,
    onOpenChessHub: () -> Unit,
    onOpenStrikePitchHub: () -> Unit,
    onSelectReviewMatch: (ChessMatchSummary) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    var focus by remember { mutableStateOf(StatsFocus.ALL) }

    val totalMatches = ludoStats.gamesPlayed + chessStats.gamesPlayed + strikeStats.gamesPlayed
    val totalWins = ludoStats.gamesWon + chessStats.wins + strikeStats.wins
    val overallWinPct = if (totalMatches > 0) ((totalWins * 100f) / totalMatches).toInt().coerceIn(0, 100) else 0
    val bestStreak = maxOf(ludoStats.bestWinStreak, strikeStats.bestWinStreak)

    val ludoTint = if (colors.isDark) LudoAccent else Color(0xFFD94E30)
    val chessTint = if (colors.isDark) ChessAccent else Color(0xFF2563EB)
    val strikeTint = if (colors.isDark) StrikeAccent else Color(0xFF15803D)
    val drawTint = colors.accentGold
    val lossTint = colors.danger

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Unified Career Overview Hero Card
        CareerOverviewHeroCard(
            totalMatches = totalMatches,
            totalWins = totalWins,
            overallWinPct = overallWinPct,
            bestStreak = bestStreak,
            friendsCount = friendsCount,
            ludoGames = ludoStats.gamesPlayed,
            chessGames = chessStats.gamesPlayed,
            strikeGames = strikeStats.gamesPlayed,
            ludoTint = ludoTint,
            chessTint = chessTint,
            strikeTint = strikeTint
        )

        var showProfileMatchHistory by remember { mutableStateOf(false) }
        Surface(
            onClick = {
                FeedbackManager.playUiTap()
                showProfileMatchHistory = true
            },
            shape = RoundedCornerShape(14.dp),
            color = colors.primary.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("profile_open_match_history_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Match History & Key Analysis",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.primary
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = "Open match history",
                    tint = colors.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        if (showProfileMatchHistory) {
            androidx.compose.ui.window.Dialog(
                onDismissRequest = { showProfileMatchHistory = false },
                properties = androidx.compose.ui.window.DialogProperties(
                    usePlatformDefaultWidth = false,
                    decorFitsSystemWindows = false
                )
            ) {
                val myUid = remember {
                    com.example.data.FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid
                }
                com.example.history.GameHistoryScreen(
                    onBack = { showProfileMatchHistory = false },
                    initialFocusPlayerUid = myUid,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 2. Focus Filter Strip (defaults to ALL so all cards & testTags remain mounted)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatsFocus.entries.forEach { option ->
                val selected = option == focus
                val accent = when (option) {
                    StatsFocus.ALL -> colors.primary
                    StatsFocus.LUDO -> ludoTint
                    StatsFocus.CHESS -> chessTint
                    StatsFocus.STRIKE -> strikeTint
                }
                val bg by animateColorAsState(
                    targetValue = if (selected) accent.copy(alpha = 0.16f) else colors.surface,
                    animationSpec = tween(160),
                    label = "stats_filter_bg"
                )
                Surface(
                    onClick = {
                        FeedbackManager.playUiTap()
                        focus = option
                    },
                    shape = CircleShape,
                    color = bg,
                    border = BorderStroke(
                        width = if (selected) 1.2.dp else 0.8.dp,
                        color = if (selected) accent.copy(alpha = 0.65f) else colors.hairline.copy(alpha = 0.7f)
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("profile_stats_filter_${option.name.lowercase()}")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
                            ),
                            color = if (selected) accent else colors.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // 3. Ludo Career Card
        if (focus == StatsFocus.ALL || focus == StatsFocus.LUDO) {
            LudoStatsCard(
                stats = ludoStats,
                accent = ludoTint
            )
        }

        // 4. Chess Career Card
        if (focus == StatsFocus.ALL || focus == StatsFocus.CHESS) {
            ChessStatsCard(
                stats = chessStats,
                accent = chessTint,
                drawTint = drawTint,
                winTint = strikeTint,
                lossTint = lossTint,
                onPlayChess = onOpenChessHub,
                onReviewMatch = onSelectReviewMatch
            )
        }

        // 5. Strike Pitch Career Card
        if (focus == StatsFocus.ALL || focus == StatsFocus.STRIKE) {
            StrikePitchStatsCard(
                stats = strikeStats,
                accent = strikeTint,
                lossTint = lossTint,
                onPlayStrikePitch = onOpenStrikePitchHub
            )
        }
    }
}

@Composable
private fun CareerOverviewHeroCard(
    totalMatches: Int,
    totalWins: Int,
    overallWinPct: Int,
    bestStreak: Int,
    friendsCount: Int,
    ludoGames: Int,
    chessGames: Int,
    strikeGames: Int,
    ludoTint: Color,
    chessTint: Color,
    strikeTint: Color
) {
    val colors = MorganTheme.colors
    val isDark = colors.isDark
    val stageBg = when {
        !isDark -> colors.surface
        colors.isNothing -> colors.surface
        colors.isCinematicTheme -> colors.canvas
        else -> Color(0xFF10131D)
    }
    val cardGradient = when {
        !isDark -> listOf(colors.surface, colors.surfaceElevated, colors.surface)
        colors.isNothing -> listOf(colors.surface, colors.surfaceElevated, colors.surface)
        else -> listOf(stageBg, Color(0xFF181D2B), Color(0xFF1D1824))
    }
    val borderBrush = if (isDark) {
        Brush.linearGradient(
            listOf(
                colors.accentGold.copy(alpha = 0.45f),
                Color.White.copy(alpha = 0.08f),
                colors.primary.copy(alpha = 0.3f)
            )
        )
    } else {
        Brush.linearGradient(
            listOf(
                colors.accentGold.copy(alpha = 0.35f),
                colors.hairline,
                colors.primary.copy(alpha = 0.22f)
            )
        )
    }
    val titleInk = if (isDark) Color(0xFFFFF8E8) else colors.textPrimary
    val mutedInk = if (isDark) Color(0xFFB7BED0) else colors.textSecondary
    val legendInk = if (isDark) Color(0xFFD0D6E2) else colors.textSecondary
    val badgeBg = if (isDark) Color.White.copy(alpha = 0.08f) else colors.surfaceElevated
    val badgeBorder = if (isDark) Color.White.copy(alpha = 0.16f) else colors.hairline
    val badgeIconTint = if (isDark) Color(0xFFDCE3F0) else colors.textPrimary
    val trackColor = if (isDark) Color.White.copy(alpha = 0.12f) else colors.hairline.copy(alpha = 0.65f)
    val ringColor = if (totalMatches > 0) colors.accentGold else if (isDark) Color.White.copy(alpha = 0.25f) else colors.textSecondary.copy(alpha = 0.45f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .border(
                width = 1.dp,
                brush = borderBrush,
                shape = RoundedCornerShape(24.dp)
            )
            .background(Brush.linearGradient(cardGradient))
            .padding(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "GAMING CAREER",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            letterSpacing = 1.6.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = colors.accentGold
                    )
                    Text(
                        text = if (totalMatches > 0) "$totalWins Wins across $totalMatches Games" else "Your arena record starts here",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = MorganEditorial,
                            fontWeight = FontWeight.SemiBold
                        ).withTabularDigits(),
                        color = titleInk
                    )
                }

                // Friends badge kept cleanly separate from game win/match totals
                Surface(
                    shape = CircleShape,
                    color = badgeBg,
                    border = BorderStroke(0.75.dp, badgeBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = "Friends",
                            tint = badgeIconTint,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "$friendsCount",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold).withTabularDigits(),
                            color = titleInk
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Circular Win Rate Gauge Ring
                Box(
                    modifier = Modifier.size(84.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(84.dp)) {
                        val strokeW = 8.dp.toPx()
                        val inset = strokeW / 2f
                        val arcSize = Size(size.width - strokeW, size.height - strokeW)
                        drawArc(
                            color = trackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                        val sweep = (overallWinPct / 100f) * 360f
                        if (sweep > 0f) {
                            drawArc(
                                brush = Brush.sweepGradient(
                                    listOf(ludoTint, colors.accentGold, strikeTint, ludoTint)
                                ),
                                startAngle = -90f,
                                sweepAngle = sweep.coerceAtLeast(6f),
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokeW, cap = StrokeCap.Round)
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (totalMatches > 0) "$overallWinPct%" else "—",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ).withTabularDigits(),
                            color = ringColor
                        )
                        Text(
                            text = "WIN RATE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 8.5.sp,
                                letterSpacing = 0.8.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = mutedInk
                        )
                    }
                }

                // Trio of crisp KPI columns
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HeroStatPill(
                        value = totalMatches.toString(),
                        label = "Played",
                        tint = titleInk,
                        modifier = Modifier.weight(1f)
                    )
                    HeroStatPill(
                        value = totalWins.toString(),
                        label = "Wins",
                        tint = strikeTint,
                        modifier = Modifier.weight(1f)
                    )
                    HeroStatPill(
                        value = bestStreak.toString(),
                        label = "Streak",
                        tint = colors.accentGold,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Match distribution bar across games
            if (totalMatches > 0) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(CircleShape)
                            .background(trackColor)
                    ) {
                        if (ludoGames > 0) {
                            Box(
                                modifier = Modifier
                                    .weight(ludoGames.toFloat())
                                    .fillMaxHeight()
                                    .background(ludoTint)
                            )
                        }
                        if (chessGames > 0) {
                            Box(
                                modifier = Modifier
                                    .weight(chessGames.toFloat())
                                    .fillMaxHeight()
                                    .background(chessTint)
                            )
                        }
                        if (strikeGames > 0) {
                            Box(
                                modifier = Modifier
                                    .weight(strikeGames.toFloat())
                                    .fillMaxHeight()
                                    .background(strikeTint)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        LegendDotLabel("Ludo $ludoGames", ludoTint, legendInk)
                        LegendDotLabel("Chess $chessGames", chessTint, legendInk)
                        LegendDotLabel("Strike $strikeGames", strikeTint, legendInk)
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroStatPill(
    value: String,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val pillBg = if (colors.isDark) Color.White.copy(alpha = 0.06f) else colors.surfaceElevated
    val pillBorder = if (colors.isDark) Color.White.copy(alpha = 0.09f) else colors.hairline
    val labelInk = if (colors.isDark) Color(0xFFAAB2C4) else colors.textSecondary
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(pillBg)
            .border(0.75.dp, pillBorder, RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.ExtraBold
            ).withTabularDigits(),
            color = tint,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = labelInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LudoStatsCard(
    stats: LudoProfileStats,
    accent: Color
) {
    val colors = MorganTheme.colors
    GameCareerCardShell(
        accent = accent,
        modifier = Modifier.testTag("profile_ludo_stats_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            GameCardHeader(
                icon = Icons.Rounded.Casino,
                title = "Ludo Arena",
                subtitle = "Classic, Quick & Hex Boards",
                accent = accent
            )
            Surface(
                shape = CircleShape,
                color = colors.accentGold.copy(alpha = 0.14f),
                border = BorderStroke(0.75.dp, colors.accentGold.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalFireDepartment,
                        contentDescription = null,
                        tint = colors.accentGold,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Best ${stats.bestWinStreak}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold).withTabularDigits(),
                        color = colors.accentGold
                    )
                }
            }
        }

        // Win rate progress bar
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Win Conversion",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textSecondary
                )
                Text(
                    text = "${stats.gamesWon} / ${stats.gamesPlayed} won (${stats.winPercent}%)",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold).withTabularDigits(),
                    color = accent
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceElevated)
            ) {
                val frac = (stats.winPercent / 100f).coerceIn(0f, 1f)
                if (frac > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(frac)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(Brush.horizontalGradient(listOf(accent, colors.accentGold)))
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RefinedStatTile(stats.gamesPlayed.toString(), "Games", colors.primary, Modifier.weight(1f))
            RefinedStatTile("${stats.winPercent}%", "Win %", colors.accentGold, Modifier.weight(1f))
            RefinedStatTile(stats.totalCuts.toString(), "Cuts", colors.danger, Modifier.weight(1f))
            RefinedStatTile(stats.currentWinStreak.toString(), "Streak", accent, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ChessStatsCard(
    stats: ChessProfileStats,
    accent: Color,
    drawTint: Color,
    winTint: Color,
    lossTint: Color,
    onPlayChess: () -> Unit,
    onReviewMatch: (ChessMatchSummary) -> Unit
) {
    val colors = MorganTheme.colors
    GameCareerCardShell(
        accent = accent,
        modifier = Modifier.testTag("profile_chess_career_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            GameCardHeader(
                icon = Icons.Rounded.EmojiEvents,
                title = "Chess Career",
                subtitle = buildString {
                    append("${stats.eloRating} ELO")
                    if (stats.peakElo > stats.eloRating) append(" · Peak ${stats.peakElo}")
                    if (stats.isProvisional) append(" · Provisional")
                },
                accent = accent
            )
            Surface(
                onClick = {
                    FeedbackManager.playUiTap()
                    onPlayChess()
                },
                shape = CircleShape,
                color = accent.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("profile_chess_play_cta")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Play",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = accent
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Open Chess",
                        tint = accent,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }

        // W / D / L Segmented Distribution Bar
        SegmentedOutcomeBar(
            wins = stats.wins,
            draws = stats.draws,
            losses = stats.losses,
            winColor = winTint,
            drawColor = drawTint,
            lossColor = lossTint
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RefinedStatTile(
                value = "${stats.eloRating}",
                label = "ELO Rating",
                accentColor = accent,
                modifier = Modifier.weight(1f)
            )
            RefinedStatTile(
                value = if (stats.gamesPlayed > 0) "${stats.avgAccuracyPercent}%" else "—",
                label = "Avg Accuracy",
                accentColor = winTint,
                modifier = Modifier.weight(1.05f)
            )
            RefinedStatTile(
                value = if (stats.gamesPlayed > 0 && stats.avgCentipawnLoss > 0) "${stats.avgCentipawnLoss}" else "—",
                label = "Avg CPL",
                accentColor = colors.accentGold,
                modifier = Modifier.weight(0.95f)
            )
        }

        // Move Quality Chips (Brilliant / Great / Best)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MoveQualityChip(
                symbol = "!!",
                count = stats.brilliantMoves,
                label = "Brilliant",
                tint = if (colors.isDark) Color(0xFF22D3EE) else Color(0xFF0E7490),
                modifier = Modifier.weight(1f)
            )
            MoveQualityChip(
                symbol = "!",
                count = stats.greatMoves,
                label = "Great",
                tint = if (colors.isDark) Color(0xFF60A5FA) else Color(0xFF1D4ED8),
                modifier = Modifier.weight(1f)
            )
            MoveQualityChip(
                symbol = "★",
                count = stats.bestMoves,
                label = "Best",
                tint = winTint,
                modifier = Modifier.weight(1f)
            )
        }

        if (stats.inaccuracies > 0 || stats.mistakes > 0 || stats.blunders > 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "?! ${stats.inaccuracies} Inacc.",
                    style = MaterialTheme.typography.labelSmall.withTabularDigits(),
                    color = colors.accentGold
                )
                Text(
                    text = "? ${stats.mistakes} Mistakes",
                    style = MaterialTheme.typography.labelSmall.withTabularDigits(),
                    color = Color(0xFFF97316)
                )
                Text(
                    text = "?? ${stats.blunders} Blunders",
                    style = MaterialTheme.typography.labelSmall.withTabularDigits(),
                    color = lossTint
                )
            }
        }

        if (stats.recentMatches.isNotEmpty()) {
            HorizontalDivider(color = colors.hairline.copy(alpha = 0.7f), thickness = 0.6.dp)
            SectionEyebrow("RECENT MATCHES")
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                stats.recentMatches.take(4).forEachIndexed { idx, match ->
                    val resultUpper = match.result.uppercase()
                    val resultColor = when (resultUpper) {
                        "WIN" -> winTint
                        "DRAW" -> drawTint
                        else -> lossTint
                    }
                    val deltaText = if (match.eloDelta > 0) "+${match.eloDelta}" else "${match.eloDelta}"
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            onReviewMatch(match)
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceElevated,
                        border = BorderStroke(0.75.dp, resultColor.copy(alpha = 0.22f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_chess_recent_match_$idx")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutcomeBadge(resultUpper.take(1), resultColor)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "vs ${match.opponentName.ifBlank { "Opponent" }}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subtitle = buildString {
                                    append("${match.accuracyPercent}% acc")
                                    append(" · ${match.timeControl}")
                                    if (match.openingName.isNotBlank()) {
                                        append(" · ${match.openingName}")
                                    }
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall.withTabularDigits(),
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = resultColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = deltaText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold)
                                        .withTabularDigits(),
                                    color = resultColor,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "Review match",
                                tint = colors.textSecondary.copy(alpha = 0.7f),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        } else {
            EmptyStatsBanner(
                icon = Icons.Rounded.SportsEsports,
                text = "Finish an online Chess match to unlock your ELO graph, move accuracy breakdown & match reviews.",
                tint = accent
            )
        }
    }
}

@Composable
private fun StrikePitchStatsCard(
    stats: StrikePitchProfileStats,
    accent: Color,
    lossTint: Color,
    onPlayStrikePitch: () -> Unit
) {
    val colors = MorganTheme.colors
    val goalDiff = stats.goalsScored - stats.goalsConceded
    val goalDiffText = if (goalDiff > 0) "+$goalDiff" else "$goalDiff"
    val shotPct = if (stats.totalShots > 0) ((stats.goalsScored * 100f) / stats.totalShots).toInt().coerceIn(0, 100) else 0

    GameCareerCardShell(
        accent = accent,
        modifier = Modifier.testTag("profile_strike_pitch_stats_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            GameCardHeader(
                icon = Icons.Rounded.SportsSoccer,
                title = "Strike Pitch",
                subtitle = "${stats.goalsScored} Scored · ${stats.goalsConceded} Conceded ($goalDiffText GD)",
                accent = accent
            )
            MorganPillButton(
                text = "Play →",
                onClick = {
                    FeedbackManager.playUiTap()
                    onPlayStrikePitch()
                },
                modifier = Modifier.testTag("profile_open_strike_pitch_button")
            )
        }

        // W / L Segmented Bar
        SegmentedOutcomeBar(
            wins = stats.wins,
            draws = 0,
            losses = stats.losses,
            winColor = accent,
            drawColor = colors.accentGold,
            lossColor = lossTint,
            showDraws = false
        )

        // Goals For vs Against Comparison Bar
        val totalGoals = (stats.goalsScored + stats.goalsConceded).coerceAtLeast(1)
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Goals For ${stats.goalsScored}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold).withTabularDigits(),
                    color = accent
                )
                Text(
                    text = "Against ${stats.goalsConceded}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold).withTabularDigits(),
                    color = lossTint
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceElevated)
            ) {
                if (stats.goalsScored + stats.goalsConceded > 0) {
                    if (stats.goalsScored > 0) {
                        Box(
                            modifier = Modifier
                                .weight(stats.goalsScored.toFloat() / totalGoals)
                                .fillMaxHeight()
                                .background(accent)
                        )
                    }
                    if (stats.goalsConceded > 0) {
                        Box(
                            modifier = Modifier
                                .weight(stats.goalsConceded.toFloat() / totalGoals)
                                .fillMaxHeight()
                                .background(lossTint.copy(alpha = 0.85f))
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RefinedStatTile(
                value = if (stats.gamesPlayed > 0) "${stats.winPercent}%" else "—",
                label = "Win Rate",
                accentColor = accent,
                modifier = Modifier.weight(1f)
            )
            RefinedStatTile(
                value = stats.currentWinStreak.toString(),
                label = "Streak",
                accentColor = colors.primary,
                modifier = Modifier.weight(1f)
            )
            RefinedStatTile(
                value = stats.bestWinStreak.toString(),
                label = "Best Streak",
                accentColor = colors.accentGold,
                modifier = Modifier.weight(1f)
            )
        }

        if (stats.totalShots > 0 || stats.totalSaves > 0) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceElevated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Shots: ${stats.totalShots}" + if (stats.totalShots > 0) " ($shotPct%)" else "",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold).withTabularDigits(),
                        color = colors.textSecondary
                    )
                    Text(
                        text = "Saves: ${stats.totalSaves}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold).withTabularDigits(),
                        color = colors.textSecondary
                    )
                }
            }
        }

        if (stats.recentMatches.isNotEmpty()) {
            HorizontalDivider(color = colors.hairline.copy(alpha = 0.7f), thickness = 0.6.dp)
            SectionEyebrow("RECENT MATCHES")
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                stats.recentMatches.take(4).forEachIndexed { idx, match ->
                    val didWin = match.result.equals("WIN", ignoreCase = true)
                    val resColor = if (didWin) accent else lossTint
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceElevated,
                        border = BorderStroke(0.75.dp, resColor.copy(alpha = 0.22f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_strike_recent_match_$idx")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutcomeBadge(if (didWin) "W" else "L", resColor)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "vs ${match.opponentName.ifBlank { "Opponent" }}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${match.stadium.ifBlank { "Arena" }} · ${match.formatBadge.ifBlank { "FT5" }} · ${if (match.isOnline) "Online" else "1P AI"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = resColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "${match.myScore} – ${match.opponentScore}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold)
                                        .withTabularDigits(),
                                    color = resColor,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            EmptyStatsBanner(
                icon = Icons.Rounded.SportsSoccer,
                text = "Play Strike Pitch (1P AI or 2P Online) to track goals, shot conversion & streaks.",
                tint = accent
            )
        }
    }
}

@Composable
private fun GameCareerCardShell(
    accent: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = MorganTheme.colors
    MorganTonalCard(
        containerColor = colors.surface,
        cornerRadius = 22.dp,
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = accent.copy(alpha = 0.22f),
                shape = RoundedCornerShape(22.dp)
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Subtle accent top strip giving each game card instant visual identity
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(accent, accent.copy(alpha = 0.3f), Color.Transparent)
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun GameCardHeader(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color
) {
    val colors = MorganTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = accent.copy(alpha = 0.16f),
            border = BorderStroke(0.75.dp, accent.copy(alpha = 0.36f)),
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.withTabularDigits(),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RefinedStatTile(
    value: String,
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(accentColor.copy(alpha = if (colors.isDark) 0.10f else 0.08f))
            .border(0.75.dp, accentColor.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
            .padding(vertical = 11.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.ExtraBold
            ).withTabularDigits(),
            color = accentColor,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SegmentedOutcomeBar(
    wins: Int,
    draws: Int,
    losses: Int,
    winColor: Color,
    drawColor: Color,
    lossColor: Color,
    showDraws: Boolean = true
) {
    val colors = MorganTheme.colors
    val total = wins + draws + losses
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(colors.surfaceElevated)
        ) {
            if (total > 0) {
                if (wins > 0) {
                    Box(Modifier.weight(wins.toFloat()).fillMaxHeight().background(winColor))
                }
                if (draws > 0) {
                    Box(Modifier.weight(draws.toFloat()).fillMaxHeight().background(drawColor))
                }
                if (losses > 0) {
                    Box(Modifier.weight(losses.toFloat()).fillMaxHeight().background(lossColor))
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LegendDotLabel("${wins}W", winColor, colors.textSecondary)
            if (showDraws) LegendDotLabel("${draws}D", drawColor, colors.textSecondary)
            LegendDotLabel("${losses}L", lossColor, colors.textSecondary)
        }
    }
}

@Composable
private fun LegendDotLabel(text: String, dotColor: Color, textColor: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold).withTabularDigits(),
            color = textColor,
            maxLines = 1
        )
    }
}

@Composable
private fun MoveQualityChip(
    symbol: String,
    count: Int,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(tint.copy(alpha = if (colors.isDark) 0.12f else 0.09f))
            .border(0.75.dp, tint.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(
            text = "$symbol $count",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold).withTabularDigits(),
            color = tint,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun OutcomeBadge(letter: String, color: Color) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.4f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = letter,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = color
        )
    }
}

@Composable
private fun SectionEyebrow(text: String) {
    val colors = MorganTheme.colors
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.2.sp
        ),
        color = colors.textSecondary
    )
}

@Composable
private fun EmptyStatsBanner(
    icon: ImageVector,
    text: String,
    tint: Color
) {
    val colors = MorganTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(tint.copy(alpha = 0.08f))
            .border(0.75.dp, tint.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
    }
}
