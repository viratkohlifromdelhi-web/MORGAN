package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
                            Color.White.copy(alpha = 0.08f),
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
                        val endBg = if (isNothingLight) nothingTokens.surfaceElevated else Color(0xFF060608)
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
        ) {
            GameHeroArtwork(
                index = safeIndex,
                accent = accent,
                secondary = accent2,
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
                            isNothingLight -> nothingTokens.surfaceElevated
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

        // Recessed Game Switcher Dock
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .background(dockBg)
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            val compact = maxWidth.value / scale < 265f
            val across = if (compact) 2 else if (maxWidth.value >= 340f) 5 else 3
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
                        isNothingLight && active -> nothingTokens.surfaceCard
                        isNothingDark && active -> Color(0xFF1A1A1E)
                        active -> itemTint.copy(alpha = 0.18f)
                        else -> Color.Transparent
                    },
                    animationSpec = tween(if (quiet) 0 else 180),
                    label = "tab_bg"
                )
                val tabShape = RoundedCornerShape(if (isNothing) 10.dp else 16.dp)
                val borderAlpha = if (active) 0.72f else if (isNothing) 0.35f else 0.0f
                val borderColor = when {
                    isNothingLight && !active -> nothingTokens.hairline
                    isNothingDark && !active -> Color(0xFF222226)
                    else -> itemTint.copy(alpha = borderAlpha)
                }
                val indicatorWidth by animateDpAsState(
                    targetValue = if (active) 20.dp else 0.dp,
                    animationSpec = if (quiet) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
                    label = "tab_ind"
                )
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
                        tint = if (active) {
                            when {
                                isNothingLight -> nothingTokens.inkPrimary
                                isNothingDark -> Color.White
                                else -> itemTint
                            }
                        } else {
                            if (isNothingLight) nothingTokens.inkTertiary else Color(0xFF9BA3B4)
                        }
                    )
                    Text(
                        text = if (isNothing) item.name.uppercase() else item.name,
                        fontFamily = if (isNothing) DotGothicFontFamily else BodyFontFamily,
                        color = if (active) {
                            if (isNothingLight) nothingTokens.inkPrimary else Color(0xFFFFFFFF)
                        } else {
                            if (isNothingLight) nothingTokens.inkSecondary else Color(0xFFA7B0C0)
                        },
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
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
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
            isNothingLight -> nothingTokens.surfaceElevated
            isNothing -> Color(0xFF0E0E10)
            else -> Color.White.copy(alpha = 0.07f)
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
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.80f
        val cy = h * 0.44f

        // Ambient radial spotlight behind the right-side emblem
        drawCircle(
            brush = Brush.radialGradient(
                0f to accent.copy(alpha = 0.28f),
                0.55f to secondary.copy(alpha = 0.09f),
                1f to Color.Transparent,
                center = Offset(cx, cy),
                radius = h * 0.92f
            ),
            radius = h * 0.92f,
            center = Offset(cx, cy)
        )

        when (index) {
            0 -> {
                // Ludo: tilted die + 4 color quadrant nodes orbiting it
                val dieSize = h * 0.56f
                rotate(degrees = -14f, pivot = Offset(cx, cy)) {
                    val topLeft = Offset(cx - dieSize / 2f, cy - dieSize / 2f)
                    drawRoundRect(
                        color = accent.copy(alpha = 0.16f),
                        topLeft = topLeft,
                        size = Size(dieSize, dieSize),
                        cornerRadius = CornerRadius(dieSize * 0.22f)
                    )
                    drawRoundRect(
                        color = accent.copy(alpha = 0.65f),
                        topLeft = topLeft,
                        size = Size(dieSize, dieSize),
                        cornerRadius = CornerRadius(dieSize * 0.22f),
                        style = Stroke(width = 2.4.dp.toPx())
                    )
                    val p = dieSize * 0.24f
                    val r = dieSize * 0.075f
                    drawCircle(Color(0xFFFFF4DC).copy(alpha = 0.9f), r, Offset(cx - p, cy - p))
                    drawCircle(Color(0xFFFFF4DC).copy(alpha = 0.9f), r, Offset(cx + p, cy - p))
                    drawCircle(accent, r * 1.15f, Offset(cx, cy))
                    drawCircle(Color(0xFFFFF4DC).copy(alpha = 0.9f), r, Offset(cx - p, cy + p))
                    drawCircle(Color(0xFFFFF4DC).copy(alpha = 0.9f), r, Offset(cx + p, cy + p))
                }
                val ringR = h * 0.44f
                listOf(
                    Color(0xFFFF5E5B) to -35.0,
                    Color(0xFFFFCE57) to 55.0,
                    Color(0xFF4CD97B) to 145.0,
                    Color(0xFF5DA9FF) to 235.0
                ).forEach { (col, deg) ->
                    val rad = deg * PI / 180.0
                    val pt = Offset(cx + (cos(rad) * ringR).toFloat(), cy + (sin(rad) * ringR).toFloat())
                    drawCircle(col.copy(alpha = 0.25f), 11.dp.toPx(), pt)
                    drawCircle(col.copy(alpha = 0.85f), 4.5.dp.toPx(), pt)
                }
            }
            1 -> {
                // Snakes & Ladders: sweeping golden ladder + sinuous path
                val ladderX = cx - h * 0.08f
                rotate(degrees = 18f, pivot = Offset(cx, cy)) {
                    val lh = h * 0.86f
                    val lw = h * 0.24f
                    val leftX = ladderX - lw / 2f
                    val rightX = ladderX + lw / 2f
                    val topY = cy - lh / 2f
                    val botY = cy + lh / 2f
                    drawLine(secondary.copy(alpha = 0.55f), Offset(leftX, topY), Offset(leftX, botY), 3.dp.toPx(), StrokeCap.Round)
                    drawLine(secondary.copy(alpha = 0.55f), Offset(rightX, topY), Offset(rightX, botY), 3.dp.toPx(), StrokeCap.Round)
                    for (r in 1..5) {
                        val ry = topY + (lh / 6f) * r
                        drawLine(accent.copy(alpha = 0.72f), Offset(leftX, ry), Offset(rightX, ry), 2.4.dp.toPx(), StrokeCap.Round)
                    }
                }
                val snake = Path().apply {
                    moveTo(cx + h * 0.32f, h * 0.14f)
                    cubicTo(cx - h * 0.10f, h * 0.18f, cx + h * 0.42f, h * 0.56f, cx - h * 0.22f, h * 0.82f)
                }
                drawPath(snake, accent.copy(alpha = 0.55f), style = Stroke(4.5.dp.toPx(), cap = StrokeCap.Round))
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
                                    color = accent.copy(alpha = if (row == 0 && col == 0) 0.28f else 0.12f),
                                    topLeft = Offset(cx + col * cell - cell / 2f, cy + row * cell - cell / 2f),
                                    size = Size(cell - 2.dp.toPx(), cell - 2.dp.toPx()),
                                    cornerRadius = CornerRadius(3.dp.toPx())
                                )
                            }
                        }
                    }
                }
                drawCircle(accent.copy(alpha = 0.55f), h * 0.15f, Offset(cx, cy), style = Stroke(2.dp.toPx()))
                drawLine(secondary.copy(alpha = 0.75f), Offset(cx, cy - h * 0.23f), Offset(cx, cy - h * 0.13f), 2.5.dp.toPx(), StrokeCap.Round)
                drawLine(secondary.copy(alpha = 0.75f), Offset(cx - h * 0.05f, cy - h * 0.19f), Offset(cx + h * 0.05f, cy - h * 0.19f), 2.5.dp.toPx(), StrokeCap.Round)
            }
            3 -> {
                // Dots & Boxes: glowing dotted lattice + claimed squares
                val step = h * 0.24f
                val ox = cx - step * 1.5f
                val oy = cy - step * 1.1f
                // Claimed box fill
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
                // Highlighted edges
                drawLine(accent.copy(alpha = 0.8f), Offset(ox + step, oy), Offset(ox + step * 2, oy), 2.8.dp.toPx(), StrokeCap.Round)
                drawLine(accent.copy(alpha = 0.8f), Offset(ox + step * 2, oy), Offset(ox + step * 2, oy + step), 2.8.dp.toPx(), StrokeCap.Round)
                drawLine(secondary.copy(alpha = 0.8f), Offset(ox, oy + step), Offset(ox + step, oy + step), 2.8.dp.toPx(), StrokeCap.Round)
                drawLine(secondary.copy(alpha = 0.8f), Offset(ox, oy + step), Offset(ox, oy + step * 2), 2.8.dp.toPx(), StrokeCap.Round)
                drawLine(secondary.copy(alpha = 0.8f), Offset(ox, oy + step * 2), Offset(ox + step, oy + step * 2), 2.8.dp.toPx(), StrokeCap.Round)
                for (r in 0..2) {
                    for (c in 0..3) {
                        drawCircle(
                            color = Color(0xFFFFF4DC).copy(alpha = 0.78f),
                            radius = 3.2.dp.toPx(),
                            center = Offset(ox + c * step, oy + r * step)
                        )
                    }
                }
            }
            else -> {
                // Strike Pitch: pitch markings, center circle & glowing striker orb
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
                        color = accent.copy(alpha = 0.45f),
                        topLeft = Offset(left, top),
                        size = Size(pw, ph),
                        cornerRadius = CornerRadius(10.dp.toPx()),
                        style = Stroke(1.8.dp.toPx())
                    )
                    drawLine(accent.copy(alpha = 0.45f), Offset(cx, top), Offset(cx, top + ph), 1.6.dp.toPx())
                    drawCircle(accent.copy(alpha = 0.5f), ph * 0.24f, Offset(cx, cy), style = Stroke(1.8.dp.toPx()))
                }
                drawCircle(Color(0xFFFFF8E8).copy(alpha = 0.92f), 7.dp.toPx(), Offset(cx + h * 0.08f, cy - h * 0.04f))
                drawCircle(secondary.copy(alpha = 0.6f), 14.dp.toPx(), Offset(cx + h * 0.08f, cy - h * 0.04f), style = Stroke(1.8.dp.toPx()))
            }
        }
    }
}

@Composable
private fun GameMark(index: Int, tint: Color) {
    Canvas(Modifier.size(20.dp)) {
        val u = size.width / 24
        fun point(x: Int, y: Int) = Offset(u * x, u * y)
        val stroke = Stroke(2 * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (index) {
            0 -> {
                drawRoundRect(
                    tint,
                    point(2, 2),
                    Size(20 * u, 20 * u),
                    CornerRadius(4 * u),
                    style = stroke
                )
                for (x in listOf(7, 17)) for (y in listOf(7, 17)) drawCircle(tint, 1.7f * u, point(x, y))
                drawCircle(tint, 1.7f * u)
            }
            1 -> {
                drawPath(
                    Path().apply {
                        moveTo(19 * u, 4 * u)
                        lineTo(8 * u, 4 * u)
                        cubicTo(1 * u, 4 * u, 1 * u, 12 * u, 8 * u, 12 * u)
                        lineTo(16 * u, 12 * u)
                        cubicTo(23 * u, 12 * u, 23 * u, 20 * u, 16 * u, 20 * u)
                        lineTo(4 * u, 20 * u)
                    },
                    tint,
                    style = Stroke(3 * u, cap = StrokeCap.Round)
                )
                drawCircle(tint, 3 * u, point(19, 4))
            }
            2 -> {
                drawPath(
                    Path().apply {
                        moveTo(4 * u, 2 * u)
                        for ((x, y) in listOf(
                            8 to 2, 8 to 6, 10 to 6, 10 to 2, 14 to 2, 14 to 6,
                            16 to 6, 16 to 2, 20 to 2, 20 to 9, 17 to 11, 18 to 18,
                            6 to 18, 7 to 11, 4 to 9
                        )) lineTo(x * u, y * u)
                        close()
                    },
                    tint
                )
                drawLine(tint, point(4, 21), point(20, 21), 2 * u)
            }
            3 -> {
                drawRect(tint, point(4, 4), Size(16 * u, 16 * u), style = stroke)
                for (x in listOf(4, 20)) for (y in listOf(4, 20)) drawCircle(tint, 3 * u, point(x, y))
            }
            else -> {
                val r = 9.2f * u
                drawCircle(tint, radius = r, style = stroke)
                val innerR = 3.7f * u
                val cx = 12f * u
                val cy = 12f * u
                val seamStroke = Stroke(1.5f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val pentagon = Path()
                for (k in 0 until 5) {
                    val angle = (-90.0 + k * 72.0) * (PI / 180.0)
                    val px = cx + (innerR * cos(angle)).toFloat()
                    val py = cy + (innerR * sin(angle)).toFloat()
                    if (k == 0) pentagon.moveTo(px, py) else pentagon.lineTo(px, py)
                    val ox = cx + (r * cos(angle)).toFloat()
                    val oy = cy + (r * sin(angle)).toFloat()
                    drawLine(tint, Offset(px, py), Offset(ox, oy), strokeWidth = 1.4f * u, cap = StrokeCap.Round)
                }
                pentagon.close()
                drawPath(pentagon, tint, style = seamStroke)
            }
        }
    }
}
