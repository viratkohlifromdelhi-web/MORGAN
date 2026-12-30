package com.example.ui.theme

import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.*
import com.example.R
import com.example.data.ThemeMode

val MorganEditorial = FontFamily(Font(R.font.fraunces))

/**
 * Shared safe top inset combining status bars AND display cutouts (tall punch-holes & Android 15+
 * dynamic cutout pills) plus optional extra breathing room.
 */
@Composable
fun safeCutoutTopPadding(extraTop: Dp = 0.dp): Dp =
    WindowInsets.statusBars
        .union(WindowInsets.displayCutout)
        .asPaddingValues()
        .calculateTopPadding() + extraTop

/**
 * Modifier version of [safeCutoutTopPadding] so headers and top action bars always sit cleanly
 * below notches and dynamic cutout pills while allowing full-bleed backgrounds behind the cutout.
 */
@Composable
fun Modifier.safeCutoutTopPadding(extraTop: Dp = 0.dp): Modifier =
    this
        .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
        .padding(top = extraTop)

/** Fine engraved waves on a pool of reflected accent light. All paths are cached per size. */
fun Modifier.morganEngraving(colors: MorganColors, compact: Boolean = false): Modifier =
    drawWithCache {
        val w = size.width
        val h = minOf(size.height, (if (compact) 145.dp else 310.dp).toPx())
        val glow = Brush.radialGradient(
            listOf(colors.primary.copy(alpha = if (colors.isDark) .19f else .11f),
                colors.primary.copy(alpha = 0f)), Offset(w * .91f, 0f), maxOf(w * .72f, 1f))
        val ink = Brush.horizontalGradient(listOf(Color.Transparent, colors.primary.copy(.04f),
            colors.accentGold.copy(.23f), colors.primary.copy(.09f)))
        val lines = List(19) { index ->
            val t = index / 18f
            Path().apply {
                moveTo(0f, h * (.23f + t * .47f))
                cubicTo(w * .46f, h * (.92f - t * .69f), w * .65f, h * (-.31f + .35f * t),
                    w, h * (.17f + t * .45f))
            }
        }
        val stroke = Stroke(.6.dp.toPx())
        onDrawBehind {
            drawRect(glow, size = androidx.compose.ui.geometry.Size(w, minOf(size.height, w * .72f)))
            lines.forEach { drawPath(it, ink, style = stroke) }
        }
    }

@Composable
fun MorganSeal(side: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(side).background(
        Brush.linearGradient(listOf(Color(0xFF284771), Color(0xFF141F32), Color(0xFF0C111B))),
        RoundedCornerShape(32)), contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.ic_morgan_fg), null,
            Modifier.fillMaxSize().graphicsLayer { scaleX = 1.43f; scaleY = 1.43f })
    }
}

@Composable
fun MorganLaunchSignature() {
    val launchColors = MorganTheme.colors
    val reduced = LocalReducedMotion.current
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(reduced) {
        if (reduced) reveal.snapTo(1f)
        else reveal.animateTo(1f, tween(420, easing = LinearOutSlowInEasing))
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(
                when {
                    launchColors.isNothing || launchColors.isCinematicTheme -> launchColors.canvas
                    else -> Color(0xFF0C1220)
                }
            )
    ) {
        if (launchColors.isNothing) {
            val tokens = nothingTokensFor(launchColors.isDark)
            Box(
                Modifier
                    .matchParentSize()
                    .background(tokens.bgBase)
                    .nothingHardwareDotGrid(
                        dotSpacing = 18.dp,
                        dotRadius = 0.85.dp,
                        color = tokens.dotGridColor
                    )
            )
        } else if (launchColors.isCinematicTheme) {
            HorizonPainting(Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0f to launchColors.canvas.copy(alpha = 0.78f),
                .45f to launchColors.canvas.copy(alpha = 0.34f),
                1f to launchColors.canvas.copy(alpha = 0.92f)
            )))
        } else {
            com.example.ui.components.MidnightCarnivalWallpaper(shade = 0.08f)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0f to Color(0xD008101B), .45f to Color.Transparent, 1f to Color(0xEA080F19)
            )))
        }
        Column(Modifier.align(if (launchColors.isCinematicTheme || launchColors.isNothing) Alignment.Center else Alignment.TopCenter).safeCutoutTopPadding(26.dp)
            .graphicsLayer {
                alpha = .7f + reveal.value * .3f
                translationY = (1f - reveal.value) * 10.dp.toPx()
            }, horizontalAlignment = Alignment.CenterHorizontally) {
            com.example.ui.components.MorganLogoBadge(size = 36.dp, cornerRadius = 10.dp)
            Text(
                text = if (launchColors.isNothing) "MORGAN." else "Morgan",
                color = if (launchColors.isCinematicTheme || launchColors.isNothing) launchColors.textPrimary else Color(0xFFFFF4DC),
                fontFamily = when {
                    launchColors.isNothing || launchColors.isCinematicTheme -> morganDisplayFont()
                    else -> MorganEditorial
                },
                fontSize = if (launchColors.isNothing) 34.sp else 44.sp,
                letterSpacing = if (launchColors.isNothing) 2.sp else (-1).sp
            )
        }
        if (!reduced) {
            val sweepTransition = rememberInfiniteTransition(label = "morgan_launch_sweep")
            val sweep by sweepTransition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "morgan_launch_sweep_pos"
            )
            val barColor = when {
                launchColors.isNothing -> NothingSignalRed
                launchColors.isCinematicTheme -> launchColors.primary
                else -> Color(0xFFFFCD67)
            }
            val trackColor = if (launchColors.isNothing && !launchColors.isDark) {
                NothingLightTokens.hairline
            } else {
                Color.White.copy(alpha = 0.28f)
            }
            androidx.compose.foundation.Canvas(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 36.dp)
                    .size(width = 96.dp, height = 2.5.dp)
            ) {
                val radius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f, size.height / 2f)
                drawRoundRect(color = trackColor, cornerRadius = radius)
                val segWidth = size.width * 0.36f
                val left = (size.width + segWidth) * sweep - segWidth
                val clampedLeft = left.coerceIn(0f, size.width)
                val clampedRight = (left + segWidth).coerceIn(0f, size.width)
                val activeW = clampedRight - clampedLeft
                if (activeW > 0.5f) {
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(clampedLeft, 0f),
                        size = androidx.compose.ui.geometry.Size(activeW, size.height),
                        cornerRadius = radius
                    )
                }
            }
        }
    }
}

/** A single directional wash on first entry. Never hides content or intercepts taps. */
@Composable
fun Modifier.morganArrival(): Modifier {
    if (LocalReducedMotion.current) return this
    val entry = remember { Animatable(0f) }
    LaunchedEffect(Unit) { entry.animateTo(1f, tween(350, easing = LinearOutSlowInEasing)) }
    return graphicsLayer {
        val rest = 1f - entry.value
        translationY = 9.dp.toPx() * rest
        alpha = 1f - .24f * rest
    }
}

/**
 * Cached artwork for the editorial tab masthead. Sky bleeds edge-to-edge behind the status bar
 * and display cutout while the crescent moon stays anchored to the Title row (`topInsetPx + 34.dp`)
 * and twilight mountain ridges rise crisply right below the moon before fading into `c.canvas`.
 */
@Composable
fun Modifier.homeSky(
    c: MorganColors,
    replay: Int,
    page: () -> Float,
    topInsetPx: Float = 0f,
    moonCenterXFraction: Float = 0.46f
): Modifier {
    val quiet = LocalReducedMotion.current
    val rise = remember { Animatable(if (quiet) 1f else 0f) }
    LaunchedEffect(quiet, replay) {
        if (quiet) rise.snapTo(1f) else {
            rise.snapTo(0f)
            rise.animateTo(1f, tween(880, easing = LinearEasing))
        }
    }
    return drawWithCache {
        val w = size.width
        val h = size.height
        val artTop = topInsetPx.coerceIn(0f, h * 0.50f)
        val night = c.isDark
        val gold = if (night) Color(0xFFFFDE9F) else Color(0xFFFFAA5F)
        val sky = if (night) Color(0xFF24243F) else Color(0xFFB4D9D5)
        val glow = if (night) Color(0xFFAD6266) else Color(0xFFFFCB91)

        // Single shared safeTop-anchored horizon blueprint (identical in Light & Dark Mode)
        val skyEndY = (artTop + 132.dp.toPx()).coerceAtMost(h)
        val mountainBaseY = (artTop + 128.dp.toPx()).coerceAtMost(h)
        val cx = w * moonCenterXFraction.coerceIn(0.25f, 0.75f)
        val r = 18.dp.toPx().coerceAtMost(w * 0.050f)
        val moonRestY = artTop + 30.dp.toPx()

        val wash = Brush.verticalGradient(
            0f to sky,
            0.34f to lerp(sky, glow, .30f),
            0.64f to lerp(glow, c.canvas, .38f),
            0.90f to c.canvas.copy(alpha = 0.94f),
            1f to c.canvas,
            startY = 0f,
            endY = skyEndY
        )
        val haze = Brush.radialGradient(
            listOf(gold.copy(if (night) .38f else .42f), gold.copy(0f)),
            Offset(cx, moonRestY),
            maxOf(1f, r * 3.1f)
        )
        val shade = Brush.horizontalGradient(
            0f to c.canvas.copy(if (night) .84f else .62f),
            .20f to c.canvas.copy(if (night) .58f else .38f),
            .40f to c.canvas.copy(0f),
            .76f to c.canvas.copy(0f),
            1f to c.canvas.copy(if (night) .24f else .14f)
        )
        val mist = Brush.verticalGradient(
            0f to c.canvas.copy(alpha = 0f),
            0.48f to c.canvas.copy(alpha = 0.56f),
            0.84f to c.canvas.copy(alpha = 0.94f),
            1f to c.canvas,
            startY = (artTop + 88.dp.toPx()).coerceAtMost(skyEndY),
            endY = skyEndY
        )

        // Strict dp-anchored peak bands right beneath Sun/Moon (zero size.height dependency):
        // Layer 0 (Far):  safeTop + 54..66.dp
        // Layer 1 (Mid):  safeTop + 64..76.dp
        // Layer 2 (Near): safeTop + 72..86.dp
        val peakBandsDp = listOf(
            54f to 66f,
            64f to 76f,
            72f to 86f
        )
        val ridgePairs = List(3) { layer ->
            val (minPeakDp, maxPeakDp) = peakBandsDp[layer]
            val midDp = (minPeakDp + maxPeakDp) * 0.5f
            val ampDp = (maxPeakDp - minPeakDp) * 0.5f
            val fillPath = Path()
            val crestPath = Path()
            fillPath.moveTo(-w * .12f, mountainBaseY)
            for (i in -6..56) {
                val x = i / 50f
                val wave = (0.62f * kotlin.math.cos((x - .48f) * 10.2f + layer * .55f) +
                    0.28f * kotlin.math.sin(i * .78f + layer * 1.1f) +
                    0.10f * kotlin.math.cos(i * 2.25f)).coerceIn(-1f, 1f)
                val px = w * x
                val py = (artTop + (midDp + ampDp * wave).dp.toPx()).coerceAtMost(mountainBaseY - 4.dp.toPx())
                fillPath.lineTo(px, py)
                if (i == -6) crestPath.moveTo(px, py) else crestPath.lineTo(px, py)
            }
            fillPath.lineTo(w * 1.12f, mountainBaseY)
            fillPath.close()
            fillPath to crestPath
        }
        val ridgeColors = if (night) {
            listOf(
                Color(0xFF28223C).copy(alpha = 0.72f),
                Color(0xFF1F1A30).copy(alpha = 0.80f),
                Color(0xFF161324).copy(alpha = 0.88f)
            )
        } else {
            listOf(
                Color(0xFF9ABCB2).copy(alpha = 0.70f),
                Color(0xFF5D9288).copy(alpha = 0.76f),
                Color(0xFF2E665E).copy(alpha = 0.82f)
            )
        }
        val ridgeRimColor = if (night) {
            Color(0xFFA798C2).copy(alpha = 0.48f)
        } else {
            gold.copy(alpha = 0.50f)
        }
        val hair = Stroke(.65.dp.toPx())
        val ridgeRimStroke = Stroke(
            width = 1.dp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        val stars = List(22) { i ->
            Offset(
                w * (.22f + .62f * ((i * 37) % 61) / 61f),
                artTop + (14.dp.toPx() + 34.dp.toPx() * ((i * 19) % 31) / 31f)
            )
        }
        onDrawBehind {
            val t = rise.value
            val p = if (quiet) 0f else page().coerceIn(0f, 2f)
            val lift = 1f - LinearOutSlowInEasing.transform(t)
            drawRect(color = c.canvas)
            drawRect(brush = wash, size = androidx.compose.ui.geometry.Size(w, skyEndY))
            drawRect(brush = haze, size = androidx.compose.ui.geometry.Size(w, skyEndY))
            if (night) {
                stars.forEachIndexed { i, point ->
                    val at = point - Offset(p * w * .008f, 0f)
                    drawCircle(gold.copy(.58f), if (i % 5 == 0) 1.05.dp.toPx() else .55.dp.toPx(), at)
                    if (i % 5 == 0) {
                        val ray = Offset(0f, 2.4.dp.toPx())
                        drawLine(gold.copy(.78f), at - ray, at + ray, hair.width)
                    }
                }
                if (t < 1f) {
                    val at = Offset(w * (.74f - .30f * t), artTop + 14.dp.toPx() + 28.dp.toPx() * t)
                    val alpha = kotlin.math.sin(t * 3.14159f).coerceIn(0f, 1f)
                    for (i in 0..11) {
                        val step = Offset(w * .007f, -4.dp.toPx())
                        drawLine(
                            gold.copy(alpha * (1f - i / 12f)),
                            at + step * i.toFloat(),
                            at + step * (i + 1).toFloat(),
                            hair.width * 1.5f
                        )
                    }
                }
            }
            val orb = Offset(cx - p * w * .011f, moonRestY + 8.dp.toPx() * lift)
            drawCircle(gold.copy(.34f), r * 1.24f, orb, style = hair)
            drawCircle(gold, r, orb)
            if (night) {
                drawCircle(lerp(sky, glow, .24f), r * .86f, orb + Offset(r * .37f, -r * .24f))
            } else {
                for (i in 0..2) {
                    val at = Offset(w * (.31f + .042f * i + .08f * t), artTop + 20.dp.toPx() + 8.dp.toPx() * (i % 2))
                    val wing = 3.8.dp.toPx()
                    drawLine(ridgeColors[2], at, at + Offset(-wing, -wing * .5f), hair.width * 2)
                    drawLine(ridgeColors[2], at, at + Offset(wing, -wing * .65f), hair.width * 2)
                }
            }
            val ridgeLiftStepPx = 6.dp.toPx()
            ridgePairs.forEachIndexed { i, (fillPath, crestPath) ->
                withTransform({
                    translate(-w * .012f * (i + 1) * p, ridgeLiftStepPx * (i + 1) * lift)
                }) {
                    drawPath(fillPath, ridgeColors[i])
                    drawPath(crestPath, ridgeRimColor, style = ridgeRimStroke)
                }
            }
            drawRect(brush = shade, size = androidx.compose.ui.geometry.Size(w, skyEndY))
            drawRect(brush = mist, size = androidx.compose.ui.geometry.Size(w, skyEndY))
            // Guarantee zero mountain or haze pixels leak below safeTop + 132.dp
            if (h > skyEndY) {
                drawRect(
                    color = c.canvas,
                    topLeft = Offset(0f, skyEndY),
                    size = androidx.compose.ui.geometry.Size(w, h - skyEndY)
                )
            }
        }
    }
}

/** A layered horizon. The left side stays clear for large headings. */
fun Modifier.morganHorizon(c: MorganColors): Modifier = if (c.isCinematicTheme) this else drawWithCache {
    val w = size.width
    val h = minOf(size.height, 166.dp.toPx())
    val sun = Offset(w * .72f, h * .47f)
    val radius = h * .245f
    val light = Brush.radialGradient(listOf(c.accentGold.copy(.35f), c.primary.copy(.15f),
        c.primary.copy(0f)), sun, maxOf(1f, h * 1.45f))
    val disk = Brush.verticalGradient(listOf(c.accentGold.copy(.86f), c.primary.copy(.26f)),
        sun.y - radius, sun.y + radius)
    val hills = List(4) { i ->
        val dy = i * .087f
        Path().apply {
            moveTo(0f,h)
            cubicTo(.32f*w,h*(.4f+dy),.45f*w,h*(.98f-dy),.67f*w,h*(.55f+dy))
            cubicTo(.81f*w,h*(.24f+dy),.89f*w,h*(.73f+dy),w,h*(.29f+dy))
            lineTo(w,h)
            close()
        }
    }
    val fills = List(4) { i ->
        Brush.horizontalGradient(listOf(Color.Transparent, c.canvas.copy(.92f),
            lerp(c.canvas,c.primary,.32f-i*.082f),lerp(c.canvas,c.accentGold,.19f-i*.055f)))
    }
    val fade = Brush.verticalGradient(listOf(c.canvas.copy(0f),c.canvas),h*.63f,h)
    val edge = Stroke(.7.dp.toPx())
    onDrawBehind {
        val bounds = androidx.compose.ui.geometry.Size(w,h)
        drawRect(light,size=bounds)
        drawCircle(disk,radius,sun)
        drawCircle(c.accentGold.copy(.29f),radius*1.19f,sun,style=edge)
        hills.forEachIndexed { index, path ->
            drawPath(path,fills[index])
            drawPath(path,c.accentGold.copy(.13f),style=edge)
        }
        drawRect(fade,size=bounds)
    }
}

/**
 * Unified atmospheric header backdrop shared across Home, World, Groups, and Profile.
 * Delegates to [TabHeaderArtwork] so all 4 tabs rotate once per app open across the
 * 7 built-in themes (Crescent Sky, Doomsday, Naruto, Dune, LOTR, Inception, Nothing OS).
 */
@Composable
fun MorganTabHeaderBackdrop(
    colors: MorganColors = MorganTheme.colors,
    height: Dp = 160.dp,
    extraFadeTail: Dp = 24.dp,
    replayKey: Int = 0,
    pagerProgress: () -> Float = { 0f },
    moonCenterXFraction: Float = 0.50f,
    selectionMode: String = LocalMorganHeaderArtworkMode.current,
    alignDoomExtremeRight: Boolean = false,
    modifier: Modifier = Modifier
) {
    TabHeaderArtwork(
        colors = colors,
        height = height,
        extraFadeTail = extraFadeTail,
        replayKey = replayKey,
        pagerProgress = pagerProgress,
        moonCenterXFraction = moonCenterXFraction,
        selectionMode = selectionMode,
        alignDoomExtremeRight = alignDoomExtremeRight,
        modifier = modifier
    )
}

/** Wind passes once on entry or a Home replay. Pager position is read only during drawing. */
@Composable
fun CinematicTabHeaderBackdrop(
    colors: MorganColors = MorganTheme.colors,
    replayKey: Int = 0,
    pagerProgress: () -> Float = { 0f },
    artworkResOverride: Int? = null,
    moteColorOverride: Color? = null,
    applyInternalScrims: Boolean = true,
    isDoomsday: Boolean = false,
    isProfileHeader: Boolean = false,
    alignDoomExtremeRight: Boolean = false,
    topInsetDp: Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    val quiet = LocalReducedMotion.current
    val wind = remember { Animatable(1f) }
    LaunchedEffect(quiet, replayKey) {
        if (!quiet) {
            wind.snapTo(0f)
            wind.animateTo(1f, tween(1400, easing = LinearEasing))
        }
    }
    val ink = colors.canvas
    val moteColor = moteColorOverride ?: if (colors.isCinematicTheme) colors.primary else Color(0xFFFFD67A)
    Box(modifier.graphicsLayer { clip = true }) {
        if (isDoomsday && artworkResOverride != null) {
            // Downscaled, mask-anchored framing for morgan_doomsday (1280x720, mask at x=0.71, eyes y=0.36).
            // When alignDoomExtremeRight is set (Auth/Login page), anchor Doom flush against the
            // extreme right edge so the character never overlaps the left-aligned headline text.
            val doomAmbientBg = Color(0xFF070C0A)
            BoxWithConstraints(
                modifier = Modifier
                    .matchParentSize()
                    .background(doomAmbientBg)
            ) {
                val desiredHeight = when {
                    alignDoomExtremeRight -> if (maxWidth < 380.dp) 132.dp else 144.dp
                    isProfileHeader -> 152.dp
                    else -> 138.dp
                }
                val artHeight = desiredHeight.coerceAtMost(maxHeight)
                val artWidth = artHeight * (16f / 9f)
                val offsetX = if (alignDoomExtremeRight) {
                    (maxWidth - artWidth).coerceAtLeast(0.dp)
                } else {
                    val targetMaskX = if (isProfileHeader) maxWidth * 0.78f else maxWidth * 0.61f
                    targetMaskX - artWidth * 0.71f
                }
                val offsetY = (when {
                    alignDoomExtremeRight -> topInsetDp + 12.dp
                    isProfileHeader -> topInsetDp + 18.dp
                    else -> topInsetDp + 2.dp
                }).coerceIn(0.dp, (maxHeight - artHeight).coerceAtLeast(0.dp))
                val rightEdgeFadeColor = if (!alignDoomExtremeRight && offsetX + artWidth < maxWidth - 2.dp) {
                    doomAmbientBg
                } else {
                    Color.Transparent
                }
                val leftFadeEnd = if (alignDoomExtremeRight) 0.42f else 0.22f

                Box(
                    modifier = Modifier
                        .size(width = artWidth, height = artHeight)
                        .offset(x = offsetX, y = offsetY)
                ) {
                    coil.compose.AsyncImage(
                        model = artworkResOverride,
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    // Dissolve Doom's left/right image bounds seamlessly into ambient emerald-black fog
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    0.00f to doomAmbientBg,
                                    leftFadeEnd to Color.Transparent,
                                    0.86f to Color.Transparent,
                                    1.00f to rightEdgeFadeColor
                                )
                            )
                    )
                    // Soft top edge feather so hood never hits a hard top line during gyro tilt
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    0.00f to doomAmbientBg.copy(alpha = 0.65f),
                                    0.12f to Color.Transparent,
                                    0.84f to Color.Transparent,
                                    1.00f to doomAmbientBg.copy(alpha = 0.45f)
                                )
                            )
                    )
                }
            }
        } else if (artworkResOverride == R.drawable.morgan_naruto) {
            // Rasengan-anchored framing for morgan_naruto (16:9, Rasengan core at x=0.80, y=0.28).
            // Shifts the glowing Rasengan cleanly into the middle of the header so the top-right
            // GAMES toggle never overlaps it while preserving the cliff village underneath.
            val narutoAmbientBg = Color(0xFF070C16)
            BoxWithConstraints(
                modifier = Modifier
                    .matchParentSize()
                    .background(narutoAmbientBg)
            ) {
                val artHeight = (if (isProfileHeader) maxHeight * 1.15f else maxHeight * 1.08f)
                    .coerceAtLeast(156.dp)
                val artWidth = artHeight * (16f / 9f)
                val targetRasenganX = if (isProfileHeader) maxWidth * 0.56f else maxWidth * 0.52f
                val targetRasenganY = if (isProfileHeader) topInsetDp + 50.dp else topInsetDp + 38.dp
                val offsetX = targetRasenganX - artWidth * 0.80f
                val offsetY = (targetRasenganY - artHeight * 0.30f)
                    .coerceIn(-(artHeight * 0.14f), (maxHeight - artHeight + 16.dp).coerceAtLeast(0.dp))

                Box(
                    modifier = Modifier
                        .size(width = artWidth, height = artHeight)
                        .offset(x = offsetX, y = offsetY)
                ) {
                    coil.compose.AsyncImage(
                        model = artworkResOverride,
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    // Dissolve left/right bounds seamlessly into deep Konoha midnight-indigo
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    0.00f to narutoAmbientBg,
                                    0.22f to Color.Transparent,
                                    0.84f to Color.Transparent,
                                    1.00f to narutoAmbientBg
                                )
                            )
                    )
                    // Soft top/bottom vertical feather so zero hard edge ever appears during tilt
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    0.00f to narutoAmbientBg.copy(alpha = 0.62f),
                                    0.18f to Color.Transparent,
                                    0.82f to Color.Transparent,
                                    1.00f to narutoAmbientBg.copy(alpha = 0.65f)
                                )
                            )
                    )
                }
                // Subtle ambient glow fading the far-right pocket behind the GAMES toggle
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                0.00f to Color.Transparent,
                                0.62f to Color.Transparent,
                                1.00f to narutoAmbientBg.copy(alpha = 0.88f)
                            )
                        )
                )
            }
        } else {
            HorizonPainting(
                modifier = Modifier.matchParentSize(),
                alignment = androidx.compose.ui.BiasAlignment(.3f, 0f),
                artworkResOverride = artworkResOverride
            )
        }
        if (applyInternalScrims) {
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                0f to ink, .27f to ink.copy(.90f), .55f to ink.copy(.06f), 1f to ink.copy(.22f)
            )).background(Brush.verticalGradient(
                0f to ink.copy(.63f), .22f to Color.Transparent, .56f to Color.Transparent,
                .78f to ink.copy(.87f), 1f to ink
            )))
        }
        if (!quiet) androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            val t = wind.value
            if (t >= 1f) return@Canvas
            val drift = pagerProgress() * .03f
            repeat(13) { i ->
                val x = ((i * .173f + t * .36f + drift) % 1f) * size.width
                val y = (.41f + .032f * (i % 8) - .09f * t) * size.height
                drawLine(moteColor, Offset(x, y),
                    Offset(x + (3+i%6).dp.toPx(), y - 1.dp.toPx()), 1.dp.toPx(),
                    alpha = 3f*t*(1f-t))
            }
        }
    }
}

@Composable
fun HorizonPainting(
    modifier: Modifier,
    alignment: Alignment = Alignment.Center,
    artworkResOverride: Int? = null
) {
    val c = MorganTheme.colors
    if (artworkResOverride == null && c.themeMode.isNothingFamily) {
        val isLight = c.themeMode == ThemeMode.NOTHING_LIGHT
        Box(
            modifier = modifier
                .background(if (isLight) NothingLightTokens.bgBase else NothingDarkTokens.bgBase)
                .nothingHardwareDotGrid(
                    dotSpacing = 18.dp,
                    dotRadius = 0.9.dp,
                    color = if (isLight) NothingLightTokens.dotGridColor else NothingDarkTokens.dotGridColor
                )
        )
        return
    }
    val artworkRes = artworkResOverride ?: when (c.themeMode) {
        ThemeMode.OAT_LIGHT -> R.drawable.morgan_horizon
        ThemeMode.DOOMSDAY -> R.drawable.morgan_doomsday
        ThemeMode.NARUTO -> R.drawable.morgan_naruto
        ThemeMode.DUNE -> R.drawable.morgan_dune
        ThemeMode.LOTR -> R.drawable.morgan_lotr
        ThemeMode.INCEPTION -> R.drawable.morgan_inception
        ThemeMode.ESPRESSO_DARK -> if (c.isDark) R.drawable.morgan_ran else R.drawable.morgan_horizon
        ThemeMode.NOTHING, ThemeMode.NOTHING_LIGHT -> R.drawable.morgan_doomsday
    }
    coil.compose.AsyncImage(
        model = artworkRes,
        contentDescription = null,
        alignment = alignment,
        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        modifier = modifier
    )
}

private fun Modifier.graphiteLight(colors: MorganColors = DoomsdayColors): Modifier = drawWithCache {
    val primaryGlow = Brush.radialGradient(
        listOf(colors.primary.copy(alpha = 0.16f), colors.primary.copy(alpha = 0.04f), Color.Transparent),
        center = Offset(size.width * 0.82f, size.height * 0.08f),
        radius = maxOf(1f, size.width * 0.72f)
    )
    val secondaryGlow = Brush.radialGradient(
        listOf(colors.secondary.copy(alpha = 0.11f), Color.Transparent),
        center = Offset(size.width * 0.14f, size.height * 0.78f),
        radius = maxOf(1f, size.width * 0.68f)
    )
    val horizonWash = Brush.verticalGradient(
        colors = listOf(
            colors.surfaceSubtle.copy(alpha = 0.88f),
            colors.canvas,
            colors.surfaceSubtle.copy(alpha = 0.94f)
        )
    )
    onDrawBehind {
        drawRect(horizonWash)
        drawRect(primaryGlow)
        drawRect(secondaryGlow)
    }
}

@Composable
fun GraphiteBackdrop(colors: MorganColors = DoomsdayColors) {
    Box(Modifier.fillMaxSize().background(colors.canvas).graphiteLight(colors))
}
