package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class GameHubBanner(
    val name: String,
    val title: String,
    val tagline: String,
    val playersLabel: String,
    val tint: Color,
    val secondaryTint: Color
)

private val gameHubBanners = listOf(
    GameHubBanner(
        name = "Ludo",
        title = "Ludo Arena",
        tagline = "Classic, Quick & 6-arm hex boards with live dice",
        playersLabel = "2–6P",
        tint = Color(0xFFFF7A59),
        secondaryTint = Color(0xFFFFC15E)
    ),
    GameHubBanner(
        name = "Snakes",
        title = "Snakes & Ladders",
        tagline = "Sprint to 100, climb golden ladders & dodge bites",
        playersLabel = "2–4P",
        tint = Color(0xFFFFC847),
        secondaryTint = Color(0xFFFF8F3F)
    ),
    GameHubBanner(
        name = "Chess",
        title = "Grandmaster Chess",
        tagline = "Live clocks, engine review, ELO & move accuracy",
        playersLabel = "2P",
        tint = Color(0xFF7EB4FF),
        secondaryTint = Color(0xFFC6B8FF)
    ),
    GameHubBanner(
        name = "Dots",
        title = "Dots & Boxes",
        tagline = "Chain squares, outsmart friends & own the grid",
        playersLabel = "2–4P",
        tint = Color(0xFFFFE1A8),
        secondaryTint = Color(0xFFFF9E7D)
    ),
    GameHubBanner(
        name = "Strike",
        title = "Strike Pitch",
        tagline = "Fast arcade soccer — online duels or 2P split screen",
        playersLabel = "2P",
        tint = Color(0xFF4BE396),
        secondaryTint = Color(0xFF2CC2E8)
    ),
    GameHubBanner(
        name = "TTT",
        title = "Tic Tac Toe",
        tagline = "3×3 & 5×5 duels in 5 to 25-round series",
        playersLabel = "2P",
        tint = Color(0xFFD71921),
        secondaryTint = Color(0xFF7EB4FF)
    )
)

@Composable
fun GameBanners(index: Int, onSelect: (Int) -> Unit) {
    val safeIndex = index.coerceIn(0, gameHubBanners.lastIndex)
    val colors = MorganTheme.colors
    val cinematic = colors.isCinematicTheme
    val isNothing = colors.isNothing
    val isNothingDark = isNothing && colors.isDark
    val isNothingLight = isNothing && !colors.isDark
    val nothingTokens = nothingTokensFor(colors.isDark)
    val banner = gameHubBanners[safeIndex]
    val accent by animateColorAsState(
        targetValue = when {
            isNothing -> NothingSignalRed
            cinematic -> colors.primary
            else -> banner.tint
        },
        animationSpec = tween(if (LocalReducedMotion.current) 0 else 280),
        label = "hub_accent"
    )
    val accent2 by animateColorAsState(
        targetValue = when {
            isNothingLight -> nothingTokens.inkSecondary
            isNothingDark -> Color(0xFFE5E5EA)
            cinematic -> colors.accentGold
            else -> banner.secondaryTint
        },
        animationSpec = tween(if (LocalReducedMotion.current) 0 else 280),
        label = "hub_accent2"
    )
    val stageBg = when {
        isNothingLight -> nothingTokens.surfaceCard
        isNothingDark -> Color(0xFF000000)
        cinematic -> colors.canvas
        else -> Color(0xFF10131C)
    }
    val dockBg = when {
        isNothingLight -> nothingTokens.bgBase
        isNothingDark -> Color(0xFF08080A)
        cinematic -> colors.surface
        else -> Color(0xFF161B27)
    }
    val bannerShape = RoundedCornerShape(if (isNothing) 16.dp else 26.dp)
    val quiet = LocalReducedMotion.current
    val scale = LocalDensity.current.fontScale

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(bannerShape)
            .border(
                width = 1.dp,
                brush = if (isNothing) {
                    val b = if (isNothingLight) nothingTokens.hairlineStrong else Color(0xFF2A2A2E)
                    Brush.linearGradient(listOf(b, b))
                } else {
                    Brush.linearGradient(
                        listOf(
                            accent.copy(alpha = 0.42f),
                            if (colors.isDark) Color.White.copy(alpha = 0.08f) else colors.textPrimary.copy(alpha = 0.10f),
                            accent2.copy(alpha = 0.28f)
                        )
                    )
                },
                shape = bannerShape
            )
            .background(stageBg)
    ) {
        // Editorial Game Hero Stage with bespoke per-game Canvas artwork
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 152.dp)
                .background(
                    if (isNothing) {
                        val endBg = if (isNothingLight) nothingTokens.bgBase else Color(0xFF060608)
                        Brush.linearGradient(listOf(stageBg, endBg))
                    } else {
                        Brush.linearGradient(
                            0f to stageBg,
                            0.6f to Color(
                                red = stageBg.red * 0.85f + accent.red * 0.15f,
                                green = stageBg.green * 0.85f + accent.green * 0.15f,
                                blue = stageBg.blue * 0.85f + accent.blue * 0.15f
                            ),
                            1f to Color(
                                red = stageBg.red * 0.72f + accent2.red * 0.28f,
                                green = stageBg.green * 0.72f + accent2.green * 0.28f,
                                blue = stageBg.blue * 0.72f + accent2.blue * 0.28f
                            )
                        )
                    }
                )
                .nothingDotGridBackground(
                    enabled = isNothingLight,
                    dotColor = nothingTokens.dotGridColor,
                    spacing = 16.dp,
                    dotRadius = 1.dp,
                    isDark = false
                )
                .nothingRegistrationTicks(
                    enabled = isNothingLight,
                    isDark = false
                )
        ) {
            GameHeroArtwork(
                index = safeIndex,
                accent = accent,
                secondary = accent2,
                isLightStage = isNothingLight,
                modifier = Modifier.matchParentSize()
            )
            // Legibility vignette anchored left-to-right so text pops sharply
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            0f to stageBg.copy(alpha = 0.96f),
                            0.46f to stageBg.copy(alpha = 0.82f),
                            0.78f to stageBg.copy(alpha = 0.25f),
                            1f to Color.Transparent
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.75f to stageBg.copy(alpha = 0.3f),
                            1f to stageBg.copy(alpha = 0.85f)
                        )
                    )
            )

            key(safeIndex) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(0.84f)
                        .morganArrival()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Eyebrow index badge
                    Surface(
                        shape = if (isNothing) RoundedCornerShape(6.dp) else CircleShape,
                        color = when {
                            isNothingLight -> nothingTokens.surfaceLow
                            isNothingDark -> Color(0xFF121214)
                            else -> accent.copy(alpha = 0.16f)
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                isNothingLight -> nothingTokens.hairlineStrong
                                isNothingDark -> Color(0xFF2A2A2E)
                                else -> accent.copy(alpha = 0.42f)
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                            )
                            Text(
                                text = "GAME 0${safeIndex + 1} · ${banner.name.uppercase()}",
                                fontFamily = if (isNothing) DotGothicFontFamily else BodyFontFamily,
                                color = when {
                                    isNothingLight -> nothingTokens.inkPrimary
                                    isNothingDark -> Color(0xFFF5F5F5)
                                    else -> accent
                                },
                                fontSize = 10.sp,
                                letterSpacing = 1.6.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                        }
                    }

                    Text(
                        text = if (isNothing) banner.title.uppercase() else banner.title,
                        color = when {
                            isNothingLight -> nothingTokens.inkPrimary
                            isNothingDark -> Color(0xFFFFFFFF)
                            else -> Color(0xFFFFF8E8)
                        },
                        fontFamily = if (isNothing) DotGothicFontFamily else MorganEditorial,
                        fontSize = if (isNothing) 24.sp else 28.sp,
                        lineHeight = if (isNothing) 28.sp else 31.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(
                            shadow = if (isNothing) null else Shadow(
                                color = stageBg.copy(alpha = 0.8f),
                                offset = Offset(0f, 3f),
                                blurRadius = 10f
                            )
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = banner.tagline,
                        color = when {
                            isNothingLight -> nothingTokens.inkSecondary
                            isNothingDark -> Color(0xFF9A9A9E)
                            else -> Color(0xFFD8D5CC)
                        },
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    // Capability chips row
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HeroMetaChip(text = banner.playersLabel, tint = accent)
                        HeroMetaChip(
                            text = "4-DIGIT CODE",
                            tint = when {
                                isNothingLight -> nothingTokens.inkSecondary
                                isNothingDark -> Color(0xFFD0D0D5)
                                else -> Color(0xFFE8E2D2)
                            }
                        )
                        HeroMetaChip(text = "OFFLINE READY", tint = accent2)
                    }
                }
            }
        }

        // Recessed Game Switcher Dock (6 games in a balanced 2×3 grid on phones, 3×2 on compact font scale)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .background(dockBg)
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            val compact = maxWidth.value / scale < 265f
            val across = if (compact) 2 else 3
            val rows = remember(across) { gameHubBanners.indices.chunked(across) }

            @Composable
            fun Tab(i: Int, modifier: Modifier) {
                val item = gameHubBanners[i]
                val itemTint = when {
                    isNothing -> NothingSignalRed
                    cinematic -> colors.primary
                    else -> item.tint
                }
                val active = i == safeIndex
                val bg by animateColorAsState(
                    targetValue = when {
                        isNothingLight && active -> nothingTokens.dotMatrixActive
                        isNothingLight -> nothingTokens.surfaceLow
                        isNothingDark && active -> Color(0xFF1C1C20)
                        isNothingDark -> Color(0xFF0E0E10)
                        active -> itemTint.copy(alpha = 0.18f)
                        else -> Color.Transparent
                    },
                    animationSpec = tween(if (quiet) 0 else 180),
                    label = "tab_bg"
                )
                val tabShape = RoundedCornerShape(if (isNothing) 10.dp else 16.dp)
                val borderColor = when {
                    isNothingLight && active -> nothingTokens.dotMatrixActive
                    isNothingLight -> nothingTokens.hairline
                    isNothingDark && active -> nothingTokens.hairlineStrong
                    isNothingDark -> Color(0xFF222226)
                    active -> itemTint.copy(alpha = 0.72f)
                    else -> Color.Transparent
                }
                val indicatorWidth by animateDpAsState(
                    targetValue = if (active) 20.dp else 0.dp,
                    animationSpec = if (quiet) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
                    label = "tab_ind"
                )
                val contentInk = when {
                    isNothingLight && active -> Color.White
                    isNothingLight -> Color(0xFF3E3E44)
                    isNothingDark && active -> Color.White
                    isNothingDark -> Color(0xFF9BA3B4)
                    active -> itemTint
                    else -> Color(0xFFA7B0C0)
                }
                Column(
                    modifier = modifier
                        .clip(tabShape)
                        .background(bg)
                        .border(
                            width = 1.dp,
                            color = borderColor,
                            shape = tabShape
                        )
                        .testTag("hub_tab_" + item.name.lowercase())
                        .selectable(active, role = Role.Tab) { if (!active) onSelect(i) }
                        .heightIn(min = 58.dp)
                        .padding(horizontal = 4.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    GameMark(
                        index = i,
                        tint = contentInk
                    )
                    Text(
                        text = if (isNothing) item.name.uppercase() else item.name,
                        fontFamily = if (isNothing) DotGothicFontFamily else BodyFontFamily,
                        color = if (active && !isNothing) Color.White else contentInk,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        fontSize = if (isNothing) 10.sp else 11.sp,
                        lineHeight = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        modifier = Modifier
                            .height(2.5.dp)
                            .width(indicatorWidth)
                            .clip(CircleShape)
                            .background(itemTint)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .selectableGroup()
                    .testTag("games_hub_switcher"),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        row.forEach { Tab(it, Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroMetaChip(text: String, tint: Color) {
    val colors = MorganTheme.colors
    val isNothing = colors.isNothing
    val isNothingLight = isNothing && !colors.isDark
    val nothingTokens = nothingTokensFor(colors.isDark)
    Surface(
        shape = RoundedCornerShape(if (isNothing) 4.dp else 8.dp),
        color = when {
            isNothingLight -> nothingTokens.surfaceLow
            isNothing -> Color(0xFF0E0E10)
            colors.isDark -> Color.White.copy(alpha = 0.07f)
            else -> colors.textPrimary.copy(alpha = 0.06f)
        },
        border = BorderStroke(
            if (isNothing) 1.dp else 0.75.dp,
            when {
                isNothingLight -> nothingTokens.hairlineStrong
                isNothing -> Color(0xFF2A2A2E)
                else -> tint.copy(alpha = 0.34f)
            }
        )
    ) {
        Text(
            text = text,
            fontFamily = if (isNothing) DotGothicFontFamily else BodyFontFamily,
            color = tint,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.7.sp,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun GameHeroArtwork(
    index: Int,
    accent: Color,
    secondary: Color,
    modifier: Modifier = Modifier,
    isLightStage: Boolean = false
) {
    val neutralNodeInk = if (isLightStage) {
        Color(0xFF141416).copy(alpha = 0.88f)
    } else {
        Color(0xFFFFF4DC).copy(alpha = 0.90f)
    }
    val neutralOrbInk = if (isLightStage) {
        Color(0xFF141416).copy(alpha = 0.92f)
    } else {
        Color(0xFFFFF8E8).copy(alpha = 0.92f)
    }
    val gridLineInk = if (isLightStage) {
        Color(0xFF141416).copy(alpha = 0.28f)
    } else {
        Color.White.copy(alpha = 0.26f)
    }
    Box(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val cx = w * 0.80f
            val cy = h * 0.44f
            val spotlightRadius = (h * 0.92f).coerceAtLeast(1f)
            val spotlightBrush = Brush.radialGradient(
                0f to accent.copy(alpha = if (isLightStage) 0.16f else 0.28f),
                0.55f to secondary.copy(alpha = if (isLightStage) 0.06f else 0.09f),
                1f to Color.Transparent,
                center = Offset(cx, cy),
                radius = spotlightRadius
            )
            val stroke24 = Stroke(width = 2.4.dp.toPx())
            val stroke20 = Stroke(width = 2.0.dp.toPx())
            val stroke18 = Stroke(width = 1.8.dp.toPx())
            val strokeSnake = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round)
            val strokeMark = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val strokeWin = Stroke(width = 4.2.dp.toPx(), cap = StrokeCap.Round)
            val snakePath = if (index == 1) {
                Path().apply {
                    moveTo(cx + h * 0.32f, h * 0.14f)
                    cubicTo(cx - h * 0.10f, h * 0.18f, cx + h * 0.42f, h * 0.56f, cx - h * 0.22f, h * 0.82f)
                }
            } else {
                null
            }
            val ludoNodes = listOf(
                Color(0xFFFF5E5B) to -35.0,
                Color(0xFFFFCE57) to 55.0,
                Color(0xFF4CD97B) to 145.0,
                Color(0xFF5DA9FF) to 235.0
            )
            onDrawBehind {
                drawCircle(
                    brush = spotlightBrush,
                    radius = spotlightRadius,
                    center = Offset(cx, cy)
                )

                when (index) {
                    0 -> {
                        // Ludo: tilted die + 4 color quadrant nodes orbiting it
                        val dieSize = h * 0.56f
                        rotate(degrees = -14f, pivot = Offset(cx, cy)) {
                            val topLeft = Offset(cx - dieSize / 2f, cy - dieSize / 2f)
                            drawRoundRect(
                                color = accent.copy(alpha = if (isLightStage) 0.12f else 0.16f),
                                topLeft = topLeft,
                                size = Size(dieSize, dieSize),
                                cornerRadius = CornerRadius(dieSize * 0.22f)
                            )
                            drawRoundRect(
                                color = accent.copy(alpha = 0.72f),
                                topLeft = topLeft,
                                size = Size(dieSize, dieSize),
                                cornerRadius = CornerRadius(dieSize * 0.22f),
                                style = stroke24
                            )
                            val p = dieSize * 0.24f
                            val r = dieSize * 0.075f
                            drawCircle(neutralNodeInk, r, Offset(cx - p, cy - p))
                            drawCircle(neutralNodeInk, r, Offset(cx + p, cy - p))
                            drawCircle(accent, r * 1.15f, Offset(cx, cy))
                            drawCircle(neutralNodeInk, r, Offset(cx - p, cy + p))
                            drawCircle(neutralNodeInk, r, Offset(cx + p, cy + p))
                        }
                        val ringR = h * 0.44f
                        ludoNodes.forEach { (col, deg) ->
                            val rad = deg * PI / 180.0
                            val pt = Offset(cx + (cos(rad) * ringR).toFloat(), cy + (sin(rad) * ringR).toFloat())
                            drawCircle(col.copy(alpha = 0.25f), 11.dp.toPx(), pt)
                            drawCircle(col.copy(alpha = 0.88f), 4.5.dp.toPx(), pt)
                        }
                    }
                    1 -> {
                        // Snakes & Ladders: sweeping ladder + sinuous path
                        val ladderX = cx - h * 0.08f
                        rotate(degrees = 18f, pivot = Offset(cx, cy)) {
                            val lh = h * 0.86f
                            val lw = h * 0.24f
                            val leftX = ladderX - lw / 2f
                            val rightX = ladderX + lw / 2f
                            val topY = cy - lh / 2f
                            val botY = cy + lh / 2f
                            drawLine(secondary.copy(alpha = 0.65f), Offset(leftX, topY), Offset(leftX, botY), 3.dp.toPx(), StrokeCap.Round)
                            drawLine(secondary.copy(alpha = 0.65f), Offset(rightX, topY), Offset(rightX, botY), 3.dp.toPx(), StrokeCap.Round)
                            for (r in 1..5) {
                                val ry = topY + (lh / 6f) * r
                                drawLine(accent.copy(alpha = 0.78f), Offset(leftX, ry), Offset(rightX, ry), 2.4.dp.toPx(), StrokeCap.Round)
                            }
                        }
                        if (snakePath != null) {
                            drawPath(snakePath, accent.copy(alpha = 0.62f), style = strokeSnake)
                        }
                        drawCircle(accent, 6.dp.toPx(), Offset(cx + h * 0.32f, h * 0.14f))
                    }
                    2 -> {
                        // Chess: angled subtle board grid + crown silhouette glow
                        val cell = h * 0.19f
                        rotate(degrees = -12f, pivot = Offset(cx, cy)) {
                            for (row in -2..2) {
                                for (col in -2..2) {
                                    if ((row + col) % 2 == 0) {
                                        drawRoundRect(
                                            color = accent.copy(alpha = if (row == 0 && col == 0) 0.28f else 0.13f),
                                            topLeft = Offset(cx + col * cell - cell / 2f, cy + row * cell - cell / 2f),
                                            size = Size(cell - 2.dp.toPx(), cell - 2.dp.toPx()),
                                            cornerRadius = CornerRadius(3.dp.toPx())
                                        )
                                    }
                                }
                            }
                        }
                        drawCircle(accent.copy(alpha = 0.62f), h * 0.15f, Offset(cx, cy), style = stroke20)
                        drawLine(secondary.copy(alpha = 0.80f), Offset(cx, cy - h * 0.23f), Offset(cx, cy - h * 0.13f), 2.5.dp.toPx(), StrokeCap.Round)
                        drawLine(secondary.copy(alpha = 0.80f), Offset(cx - h * 0.05f, cy - h * 0.19f), Offset(cx + h * 0.05f, cy - h * 0.19f), 2.5.dp.toPx(), StrokeCap.Round)
                    }
                    3 -> {
                        // Dots & Boxes: dotted lattice + claimed squares
                        val step = h * 0.24f
                        val ox = cx - step * 1.5f
                        val oy = cy - step * 1.1f
                        drawRoundRect(
                            color = accent.copy(alpha = 0.22f),
                            topLeft = Offset(ox + step, oy),
                            size = Size(step, step),
                            cornerRadius = CornerRadius(4.dp.toPx())
                        )
                        drawRoundRect(
                            color = secondary.copy(alpha = 0.22f),
                            topLeft = Offset(ox, oy + step),
                            size = Size(step, step),
                            cornerRadius = CornerRadius(4.dp.toPx())
                        )
                        drawLine(accent.copy(alpha = 0.82f), Offset(ox + step, oy), Offset(ox + step * 2, oy), 2.8.dp.toPx(), StrokeCap.Round)
                        drawLine(accent.copy(alpha = 0.82f), Offset(ox + step * 2, oy), Offset(ox + step * 2, oy + step), 2.8.dp.toPx(), StrokeCap.Round)
                        drawLine(secondary.copy(alpha = 0.82f), Offset(ox, oy + step), Offset(ox + step, oy + step), 2.8.dp.toPx(), StrokeCap.Round)
                        drawLine(secondary.copy(alpha = 0.82f), Offset(ox, oy + step), Offset(ox, oy + step * 2), 2.8.dp.toPx(), StrokeCap.Round)
                        drawLine(secondary.copy(alpha = 0.82f), Offset(ox, oy + step * 2), Offset(ox + step, oy + step * 2), 2.8.dp.toPx(), StrokeCap.Round)
                        for (r in 0..2) {
                            for (c in 0..3) {
                                drawCircle(
                                    color = neutralNodeInk,
                                    radius = 3.2.dp.toPx(),
                                    center = Offset(ox + c * step, oy + r * step)
                                )
                            }
                        }
                    }
                    4 -> {
                        // Strike Pitch: pitch markings, center circle & striker orb
                        rotate(degrees = -16f, pivot = Offset(cx, cy)) {
                            val pw = h * 0.86f
                            val ph = h * 0.62f
                            val left = cx - pw / 2f
                            val top = cy - ph / 2f
                            drawRoundRect(
                                color = accent.copy(alpha = 0.12f),
                                topLeft = Offset(left, top),
                                size = Size(pw, ph),
                                cornerRadius = CornerRadius(10.dp.toPx())
                            )
                            drawRoundRect(
                                color = accent.copy(alpha = 0.50f),
                                topLeft = Offset(left, top),
                                size = Size(pw, ph),
                                cornerRadius = CornerRadius(10.dp.toPx()),
                                style = stroke18
                            )
                            drawLine(accent.copy(alpha = 0.50f), Offset(cx, top), Offset(cx, top + ph), 1.6.dp.toPx())
                            drawCircle(accent.copy(alpha = 0.55f), ph * 0.24f, Offset(cx, cy), style = stroke18)
                        }
                        drawCircle(neutralOrbInk, 7.dp.toPx(), Offset(cx + h * 0.08f, cy - h * 0.04f))
                        drawCircle(secondary.copy(alpha = 0.65f), 14.dp.toPx(), Offset(cx + h * 0.08f, cy - h * 0.04f), style = stroke18)
                    }
                    else -> {
                        // Tic Tac Toe: rotated 3x3 hairline grid with X, O & Nothing Red winning slash
                        val boardSize = h * 0.68f
                        val cell = boardSize / 3f
                        val left = cx - boardSize / 2f
                        val top = cy - boardSize / 2f
                        rotate(degrees = -10f, pivot = Offset(cx, cy)) {
                            for (k in 1..2) {
                                val gx = left + k * cell
                                val gy = top + k * cell
                                drawLine(gridLineInk, Offset(gx, top), Offset(gx, top + boardSize), 2.dp.toPx(), StrokeCap.Round)
                                drawLine(gridLineInk, Offset(left, gy), Offset(left + boardSize, gy), 2.dp.toPx(), StrokeCap.Round)
                            }
                            fun cellCenter(row: Int, col: Int) = Offset(left + (col + 0.5f) * cell, top + (row + 0.5f) * cell)
                            val markR = cell * 0.28f
                            // Diagonal winning X marks at (0,0), (1,1), (2,2)
                            listOf(0 to 0, 1 to 1, 2 to 2).forEach { (r, c) ->
                                val pt = cellCenter(r, c)
                                drawLine(accent, Offset(pt.x - markR, pt.y - markR), Offset(pt.x + markR, pt.y + markR), 3.dp.toPx(), StrokeCap.Round)
                                drawLine(accent, Offset(pt.x + markR, pt.y - markR), Offset(pt.x - markR, pt.y + markR), 3.dp.toPx(), StrokeCap.Round)
                            }
                            // O marks at (0,2) and (2,0)
                            listOf(0 to 2, 2 to 0).forEach { (r, c) ->
                                drawCircle(neutralNodeInk, markR, cellCenter(r, c), style = strokeMark)
                            }
                            // Winning strike line through main diagonal
                            val start = cellCenter(0, 0)
                            val end = cellCenter(2, 2)
                            drawLine(
                                color = accent.copy(alpha = 0.85f),
                                start = Offset(start.x - markR * 0.7f, start.y - markR * 0.7f),
                                end = Offset(end.x + markR * 0.7f, end.y + markR * 0.7f),
                                strokeWidth = strokeWin.width,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }
            }
        }
    )
}

@Composable
private fun GameMark(index: Int, tint: Color) {
    Box(
        modifier = Modifier
            .size(20.dp)
            .drawWithCache {
                val u = size.width / 24f
                fun point(x: Int, y: Int) = Offset(u * x, u * y)
                val stroke = Stroke(2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val snakeStroke = Stroke(3f * u, cap = StrokeCap.Round)
                val seamStroke = Stroke(1.5f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val cachedPath = when (index) {
                    1 -> Path().apply {
                        moveTo(19f * u, 4f * u)
                        lineTo(8f * u, 4f * u)
                        cubicTo(1f * u, 4f * u, 1f * u, 12f * u, 8f * u, 12f * u)
                        lineTo(16f * u, 12f * u)
                        cubicTo(23f * u, 12f * u, 23f * u, 20f * u, 16f * u, 20f * u)
                        lineTo(4f * u, 20f * u)
                    }
                    2 -> Path().apply {
                        moveTo(4f * u, 2f * u)
                        for ((x, y) in listOf(
                            8 to 2, 8 to 6, 10 to 6, 10 to 2, 14 to 2, 14 to 6,
                            16 to 6, 16 to 2, 20 to 2, 20 to 9, 17 to 11, 18 to 18,
                            6 to 18, 7 to 11, 4 to 9
                        )) lineTo(x * u, y * u)
                        close()
                    }
                    4 -> Path().apply {
                        val innerR = 3.7f * u
                        val cx = 12f * u
                        val cy = 12f * u
                        for (k in 0 until 5) {
                            val angle = (-90.0 + k * 72.0) * (PI / 180.0)
                            val px = cx + (innerR * cos(angle)).toFloat()
                            val py = cy + (innerR * sin(angle)).toFloat()
                            if (k == 0) moveTo(px, py) else lineTo(px, py)
                        }
                        close()
                    }
                    else -> null
                }
                onDrawBehind {
                    when (index) {
                        0 -> {
                            drawRoundRect(
                                tint,
                                point(2, 2),
                                Size(20f * u, 20f * u),
                                CornerRadius(4f * u),
                                style = stroke
                            )
                            for (x in listOf(7, 17)) for (y in listOf(7, 17)) drawCircle(tint, 1.7f * u, point(x, y))
                            drawCircle(tint, 1.7f * u)
                        }
                        1 -> {
                            if (cachedPath != null) drawPath(cachedPath, tint, style = snakeStroke)
                            drawCircle(tint, 3f * u, point(19, 4))
                        }
                        2 -> {
                            if (cachedPath != null) drawPath(cachedPath, tint)
                            drawLine(tint, point(4, 21), point(20, 21), 2f * u)
                        }
                        3 -> {
                            drawRect(tint, point(4, 4), Size(16f * u, 16f * u), style = stroke)
                            for (x in listOf(4, 20)) for (y in listOf(4, 20)) drawCircle(tint, 3f * u, point(x, y))
                        }
                        4 -> {
                            val r = 9.2f * u
                            val innerR = 3.7f * u
                            val cx = 12f * u
                            val cy = 12f * u
                            drawCircle(tint, radius = r, style = stroke)
                            for (k in 0 until 5) {
                                val angle = (-90.0 + k * 72.0) * (PI / 180.0)
                                val px = cx + (innerR * cos(angle)).toFloat()
                                val py = cy + (innerR * sin(angle)).toFloat()
                                val ox = cx + (r * cos(angle)).toFloat()
                                val oy = cy + (r * sin(angle)).toFloat()
                                drawLine(tint, Offset(px, py), Offset(ox, oy), strokeWidth = 1.4f * u, cap = StrokeCap.Round)
                            }
                            if (cachedPath != null) drawPath(cachedPath, tint, style = seamStroke)
                        }
                        else -> {
                            // Tic Tac Toe: crisp 3x3 grid icon with X, O & winning slash
                            drawLine(tint.copy(alpha = 0.7f), point(9, 2), point(9, 22), 1.5f * u, StrokeCap.Round)
                            drawLine(tint.copy(alpha = 0.7f), point(15, 2), point(15, 22), 1.5f * u, StrokeCap.Round)
                            drawLine(tint.copy(alpha = 0.7f), point(2, 9), point(22, 9), 1.5f * u, StrokeCap.Round)
                            drawLine(tint.copy(alpha = 0.7f), point(2, 15), point(22, 15), 1.5f * u, StrokeCap.Round)
                            // Top-left X
                            drawLine(tint, point(3, 3), point(7, 7), 1.8f * u, StrokeCap.Round)
                            drawLine(tint, point(7, 3), point(3, 7), 1.8f * u, StrokeCap.Round)
                            // Bottom-right O
                            drawCircle(tint, radius = 2.2f * u, center = point(19, 19), style = seamStroke)
                            // Diagonal signal slash
                            drawLine(tint, point(2, 22), point(22, 2), 1.9f * u, StrokeCap.Round)
                        }
                    }
                }
            }
    )
}
