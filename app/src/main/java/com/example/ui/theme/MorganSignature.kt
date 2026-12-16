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

/** Wind passes once on entry or a Home replay. Pager position is read only during drawing. */
@Composable
fun MorganTabHeaderBackdrop(
    colors: MorganColors = MorganTheme.colors,
    height: Dp = 152.dp,
    replayKey: Int = 0,
    pagerProgress: () -> Float = { 0f },
    modifier: Modifier = Modifier
) {
    val safeTop = safeCutoutTopPadding(extraTop = 14.dp)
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
    Box(modifier.fillMaxWidth().height(safeTop + height).graphicsLayer { clip = true }) {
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
