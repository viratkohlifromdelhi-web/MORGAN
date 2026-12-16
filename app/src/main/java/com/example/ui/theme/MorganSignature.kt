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
    Box(Modifier.fillMaxSize().background(if (launchColors.isCinematicTheme) launchColors.canvas else Color(0xFF0C1220))) {
        if (launchColors.isCinematicTheme) {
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
        Column(Modifier.align(if (launchColors.isCinematicTheme) Alignment.Center else Alignment.TopCenter).safeCutoutTopPadding(26.dp)
            .graphicsLayer {
                alpha = .7f + reveal.value * .3f
                translationY = (1f - reveal.value) * 10.dp.toPx()
            }, horizontalAlignment = Alignment.CenterHorizontally) {
            BannerSeal(28.dp)
            Text("Morgan", color = if (launchColors.isCinematicTheme) launchColors.textPrimary else Color(0xFFFFF4DC), fontFamily = if (launchColors.isCinematicTheme) FontFamily.SansSerif else MorganEditorial,
                fontSize = 44.sp, letterSpacing = (-1).sp)
        }
        if (!reduced) {
            androidx.compose.material3.LinearProgressIndicator(
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                    .padding(bottom = 36.dp).size(92.dp, 2.dp),
                color = if (launchColors.isCinematicTheme) launchColors.primary else Color(0xFFFFCD67), trackColor = Color(0x55FFFFFF))
        }
    }
}

@Composable
fun BannerSeal(side: Dp) {
    val c = MorganTheme.colors
    val cinematic = c.isCinematicTheme
    androidx.compose.foundation.Canvas(Modifier.size(side)) {
        val u = size.minDimension / 20
        drawRoundRect(if (cinematic) c.primary else Color(0xFFC43723), cornerRadius = androidx.compose.ui.geometry.CornerRadius(3*u))
        repeat(3) { i ->
            val x = (5 + i * 5) * u
            drawLine(if (cinematic) c.canvas else Color(0xFFFFEAC5), Offset(x, 4*u), Offset(x, if (i == 1) 16*u else 13*u), 2*u)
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
    moonCenterXFraction: Float = 0.50f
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
        val artH = (h - artTop).coerceAtLeast(1f)
        val night = c.isDark
        val gold = if (night) Color(0xFFFFDE9F) else Color(0xFFFFAA5F)
        val sky = if (night) Color(0xFF24243F) else Color(0xFFB4D9D5)
        val glow = if (night) Color(0xFFAD6266) else Color(0xFFFFCB91)
        val cx = w * moonCenterXFraction.coerceIn(0.25f, 0.75f)
        val r = 17.dp.toPx().coerceAtMost(w * 0.048f)
        val moonRestY = artTop + 34.dp.toPx()
        val wash = Brush.verticalGradient(
            0f to sky,
            0.34f to lerp(sky, glow, .28f),
            0.66f to lerp(glow, c.canvas, .34f),
            0.94f to c.canvas,
            1f to c.canvas,
            startY = 0f,
            endY = h
        )
        val haze = Brush.radialGradient(
            listOf(gold.copy(if (night) .36f else .40f), gold.copy(0f)),
            Offset(cx, moonRestY),
            maxOf(1f, r * 3.4f)
        )
        val shade = Brush.horizontalGradient(
            0f to c.canvas.copy(.92f),
            .19f to c.canvas.copy(.72f),
            .36f to c.canvas.copy(0f),
            .74f to c.canvas.copy(0f),
            1f to c.canvas.copy(.26f)
        )
        val mist = Brush.verticalGradient(
            listOf(c.canvas.copy(0f), c.canvas.copy(.74f), c.canvas),
            artTop + artH * .68f,
            h
        )
        val ridgeLiftPx = 22.dp.toPx()
        val ridgePairs = List(3) { layer ->
            val fillPath = Path()
            val crestPath = Path()
            fillPath.moveTo(-w * .12f, h)
            for (i in -6..56) {
                val x = i / 50f
                val yNorm = .56f + .068f * layer +
                    .082f * kotlin.math.cos((x - .52f) * 10.5f + layer * .42f) +
                    .026f * kotlin.math.sin(i * .81f + layer) +
                    .008f * kotlin.math.cos(i * 2.4f)
                val px = w * x
                val py = (artTop + artH * yNorm - ridgeLiftPx).coerceAtLeast(artTop + 44.dp.toPx())
                fillPath.lineTo(px, py)
                if (i == -6) crestPath.moveTo(px, py) else crestPath.lineTo(px, py)
            }
            fillPath.lineTo(w * 1.12f, h)
            fillPath.close()
            fillPath to crestPath
        }
        val ridgeColors = if (night) {
            listOf(
                Color(0xFF241D35).copy(alpha = 0.62f),
                Color(0xFF1D172B).copy(alpha = 0.66f),
                Color(0xFF161222).copy(alpha = 0.70f)
            )
        } else {
            listOf(
                Color(0xFF95B9AE).copy(alpha = 0.60f),
                Color(0xFF548A80).copy(alpha = 0.65f),
                Color(0xFF245C55).copy(alpha = 0.70f)
            )
        }
        val ridgeRimColor = if (night) {
            Color(0xFF9B8BB4).copy(alpha = 0.45f)
        } else {
            gold.copy(alpha = 0.45f)
        }
        val hair = Stroke(.65.dp.toPx())
        val ridgeRimStroke = Stroke(
            width = 1.dp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        val stars = List(24) { i ->
            Offset(
                w * (.24f + .60f * ((i * 37) % 61) / 61f),
                artTop + (8.dp.toPx() + 44.dp.toPx() * ((i * 19) % 31) / 31f)
            )
        }
        onDrawBehind {
            val t = rise.value
            val p = if (quiet) 0f else page().coerceIn(0f, 2f)
            val lift = 1f - LinearOutSlowInEasing.transform(t)
            drawRect(wash)
            drawRect(haze)
            if (night) {
                stars.forEachIndexed { i, point ->
                    val at = point - Offset(p * w * .009f, 0f)
                    drawCircle(gold.copy(.56f), if (i % 5 == 0) 1.05.dp.toPx() else .52.dp.toPx(), at)
                    if (i % 5 == 0) {
                        val ray = Offset(0f, 2.5.dp.toPx())
                        drawLine(gold.copy(.75f), at - ray, at + ray, hair.width)
                    }
                }
                if (t < 1f) {
                    val at = Offset(w * (.74f - .32f * t), artTop + 10.dp.toPx() + 34.dp.toPx() * t)
                    val alpha = kotlin.math.sin(t * 3.14159f).coerceIn(0f, 1f)
                    for (i in 0..11) {
                        val step = Offset(w * .007f, -artH * .005f)
                        drawLine(
                            gold.copy(alpha * (1f - i / 12f)),
                            at + step * i.toFloat(),
                            at + step * (i + 1).toFloat(),
                            hair.width * 1.6f
                        )
                    }
                }
            }
            val orb = Offset(cx - p * w * .013f, moonRestY + 10.dp.toPx() * lift)
            drawCircle(gold.copy(.34f), r * 1.24f, orb, style = hair)
            drawCircle(gold, r, orb)
            if (night) drawCircle(lerp(sky, glow, .24f), r * .86f, orb + Offset(r * .37f, -r * .24f))
            else for (i in 0..2) {
                val at = Offset(w * (.33f + .04f * i + .09f * t), artTop + 20.dp.toPx() + 8.dp.toPx() * (i % 2))
                val wing = 3.8.dp.toPx()
                drawLine(ridgeColors[2], at, at + Offset(-wing, -wing * .5f), hair.width * 2)
                drawLine(ridgeColors[2], at, at + Offset(wing, -wing * .65f), hair.width * 2)
            }
            ridgePairs.forEachIndexed { i, (fillPath, crestPath) ->
                withTransform({
                    translate(-w * .014f * (i + 1) * p, artH * .022f * (i + 1) * lift)
                }) {
                    drawPath(fillPath, ridgeColors[i])
                    drawPath(crestPath, ridgeRimColor, style = ridgeRimStroke)
                }
            }
            drawRect(shade)
            drawRect(mist)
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
 * Delegates to [TabHeaderArtwork] so all 4 tabs rotate every 3 hours between the animated
 * Sun/Moon [homeSky] default (or bespoke cinematic artwork) and any photo assets in `assets/headers/`.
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
        modifier = modifier
    )
}

/** Wind passes once on entry or a Home replay. Pager position is read only during drawing. */
@Composable
internal fun CinematicTabHeaderBackdrop(
    colors: MorganColors = MorganTheme.colors,
    replayKey: Int = 0,
    pagerProgress: () -> Float = { 0f },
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
    val moteColor = if (colors.isCinematicTheme) colors.primary else Color(0xFFFFD67A)
    Box(modifier.graphicsLayer { clip = true }) {
        HorizonPainting(Modifier.matchParentSize(), androidx.compose.ui.BiasAlignment(.3f, 0f))
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
            0f to ink, .27f to ink.copy(.90f), .55f to ink.copy(.06f), 1f to ink.copy(.22f)
        )).background(Brush.verticalGradient(
            0f to ink.copy(.63f), .22f to Color.Transparent, .56f to Color.Transparent,
            .78f to ink.copy(.87f), 1f to ink
        )))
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
fun HorizonPainting(modifier: Modifier, alignment: Alignment = Alignment.Center) {
    val c = MorganTheme.colors
    val artworkRes = when (c.themeMode) {
        ThemeMode.OAT_LIGHT -> R.drawable.morgan_horizon
        ThemeMode.DOOMSDAY -> R.drawable.morgan_doomsday
        ThemeMode.NARUTO -> R.drawable.morgan_naruto
        ThemeMode.DUNE -> R.drawable.morgan_dune
        ThemeMode.LOTR -> R.drawable.morgan_lotr
        ThemeMode.INCEPTION -> R.drawable.morgan_inception
        ThemeMode.ESPRESSO_DARK -> if (c.isDark) R.drawable.morgan_ran else R.drawable.morgan_horizon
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
        listOf(colors.primary.copy(.12f), Color.Transparent),
        center = Offset(size.width * .86f, 0f),
        radius = maxOf(1f, size.width * .58f)
    )
    val secondaryGlow = Brush.radialGradient(
        listOf(colors.secondary.copy(.065f), Color.Transparent),
        center = Offset(size.width * .12f, size.height * .82f),
        radius = maxOf(1f, size.width * .52f)
    )
    onDrawBehind {
        drawRect(primaryGlow)
        drawRect(secondaryGlow)
    }
}

@Composable
fun GraphiteBackdrop(colors: MorganColors = DoomsdayColors) {
    Box(Modifier.fillMaxSize().background(colors.canvas).graphiteLight(colors))
}
