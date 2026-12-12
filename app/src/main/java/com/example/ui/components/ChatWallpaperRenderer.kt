package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Offscreen-cached procedural whimsical night-carnival doodle wallpaper for the
 * Midnight Carnival theme.
 *
 * Rendered once per viewport `(widthPx, heightPx)` into an [ImageBitmap] so chat
 * scrolling remains locked at 60-120fps with zero per-frame vector redraw cost.
 * Strictly procedural geometric linework — contains zero external photos or avatars.
 */
@Composable
fun MidnightCarnivalWallpaper(
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier) {
        val widthPx = with(density) { maxWidth.toPx().toInt().coerceIn(320, 1440) }
        val heightPx = with(density) { maxHeight.toPx().toInt().coerceIn(480, 2880) }

        val cachedBitmap = remember(widthPx, heightPx) {
            renderMidnightCarnivalBitmap(
                widthPx = widthPx,
                heightPx = heightPx,
                density = density
            )
        }

        Image(
            bitmap = cachedBitmap,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize()
        )
    }
}

private fun renderMidnightCarnivalBitmap(
    widthPx: Int,
    heightPx: Int,
    density: androidx.compose.ui.unit.Density
): ImageBitmap {
    val bitmap = ImageBitmap(widthPx, heightPx)
    val canvas = Canvas(bitmap)
    val drawScope = CanvasDrawScope()
    val size = Size(widthPx.toFloat(), heightPx.toFloat())

    drawScope.draw(
        density = density,
        layoutDirection = LayoutDirection.Ltr,
        canvas = canvas,
        size = size
    ) {
        drawMidnightCarnivalScene()
    }
    return bitmap
}

private fun DrawScope.drawMidnightCarnivalScene() {
    val w = size.width
    val h = size.height
    val s = min(w, h) / 400f // normalized scale unit

    // 1. Calm muted teal-indigo base backdrop with subtle twilight depth
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFF0E293B),
                Color(0xFF102B3D),
                Color(0xFF123045),
                Color(0xFF0E2738)
            )
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFF17455E).copy(alpha = 0.28f),
                Color.Transparent
            ),
            center = Offset(w * 0.55f, h * 0.22f),
            radius = w * 0.85f
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFF1D3559).copy(alpha = 0.26f),
                Color.Transparent
            ),
            center = Offset(w * 0.25f, h * 0.68f),
            radius = w * 0.78f
        )
    )

    val fillTeal = Color(0xFF173D54)
    val fillIndigo = Color(0xFF1D3559)
    val fillAqua = Color(0xFF144B5E)
    val fillDeep = Color(0xFF0B202E)
    val lineColor = Color(0xFF21526E).copy(alpha = 0.72f)
    val softLine = Color(0xFF1A435B).copy(alpha = 0.68f)
    val strokeW = (2.1f * s).coerceAtLeast(1.4f)
    val stroke = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val thinStroke = Stroke(width = strokeW * 0.75f, cap = StrokeCap.Round, join = StrokeJoin.Round)

    // 2. Top-center whimsical crescent moon with sleepy smile
    drawCrescentMoon(
        center = Offset(w * 0.56f, h * 0.13f),
        radius = 48f * s,
        fill = fillAqua,
        cutout = Color(0xFF102B3D),
        line = lineColor,
        stroke = stroke
    )

    // 3. Top-left striped carnival big-top tent
    drawCarnivalTent(
        origin = Offset(w * 0.08f, h * 0.15f),
        width = 96f * s,
        height = 84f * s,
        primaryFill = fillIndigo,
        stripeFill = fillTeal,
        line = lineColor,
        stroke = stroke
    )

    // 4. Mid-upper disco globe & keyboard stage vignette
    drawDiscoGlobe(
        center = Offset(w * 0.44f, h * 0.25f),
        radius = 24f * s,
        fill = fillIndigo,
        accent = fillAqua,
        line = lineColor,
        stroke = thinStroke
    )
    drawMiniKeyboard(
        topLeft = Offset(w * 0.66f, h * 0.24f),
        width = 76f * s,
        height = 28f * s,
        fill = fillTeal,
        keyDark = fillDeep,
        line = lineColor,
        stroke = thinStroke
    )

    // 5. Left mid-lower curly carnival slide & whimsical tower
    drawCurlySlide(
        origin = Offset(w * 0.06f, h * 0.46f),
        width = 112f * s,
        height = 148f * s,
        towerFill = fillIndigo,
        slideFill = fillAqua,
        line = lineColor,
        stroke = stroke
    )

    // 6. Floating musical notes with sunglasses / stems
    drawMusicalNote(
        origin = Offset(w * 0.46f, h * 0.66f),
        scale = 1.05f * s,
        fill = fillTeal,
        line = lineColor,
        stroke = stroke
    )
    drawMusicalNote(
        origin = Offset(w * 0.78f, h * 0.36f),
        scale = 0.72f * s,
        fill = fillIndigo,
        line = lineColor,
        stroke = thinStroke
    )

    // 7. Smiling puffy clouds
    drawSmilingCloud(
        center = Offset(w * 0.72f, h * 0.49f),
        radius = 24f * s,
        fill = fillTeal,
        line = lineColor,
        stroke = thinStroke
    )
    drawSmilingCloud(
        center = Offset(w * 0.28f, h * 0.35f),
        radius = 20f * s,
        fill = fillAqua,
        line = lineColor,
        stroke = thinStroke
    )

    // 8. Festive bunting pennants across mid-lower canvas
    drawBuntingFlags(
        start = Offset(w * 0.36f, h * 0.73f),
        end = Offset(w * 0.94f, h * 0.70f),
        count = 6,
        fillA = fillIndigo,
        fillB = fillAqua,
        line = lineColor,
        stroke = thinStroke
    )

    // 9. Lower-left second striped booth & disco globe
    drawCarnivalTent(
        origin = Offset(w * 0.14f, h * 0.77f),
        width = 116f * s,
        height = 96f * s,
        primaryFill = fillTeal,
        stripeFill = fillIndigo,
        line = lineColor,
        stroke = stroke
    )
    drawDiscoGlobe(
        center = Offset(w * 0.22f, h * 0.85f),
        radius = 26f * s,
        fill = fillAqua,
        accent = fillIndigo,
        line = lineColor,
        stroke = thinStroke
    )

    // 10. Lower-right carnival snack truck / booth
    drawCarnivalBooth(
        topLeft = Offset(w * 0.56f, h * 0.76f),
        width = 128f * s,
        height = 76f * s,
        bodyFill = fillIndigo,
        awningFill = fillAqua,
        wheelFill = fillDeep,
        line = lineColor,
        stroke = stroke
    )

    // 11. Cute carnival cups & potted cactus/plants
    drawCarnivalCup(
        center = Offset(w * 0.17f, h * 0.64f),
        scale = 0.95f * s,
        fill = fillAqua,
        line = lineColor,
        stroke = thinStroke
    )
    drawCarnivalCup(
        center = Offset(w * 0.85f, h * 0.58f),
        scale = 0.85f * s,
        fill = fillTeal,
        line = lineColor,
        stroke = thinStroke
    )
    drawPottedPlant(
        base = Offset(w * 0.08f, h * 0.92f),
        scale = 1.0f * s,
        fill = fillAqua,
        potFill = fillIndigo,
        line = lineColor,
        stroke = thinStroke
    )
    drawPottedPlant(
        base = Offset(w * 0.63f, h * 0.39f),
        scale = 0.82f * s,
        fill = fillTeal,
        potFill = fillIndigo,
        line = lineColor,
        stroke = thinStroke
    )

    // 12. Subtle 4-point twinkling stars & confetti dots distributed across the sky
    val stars = listOf(
        Triple(0.32f, 0.09f, 11f),
        Triple(0.41f, 0.14f, 8f),
        Triple(0.84f, 0.11f, 12f),
        Triple(0.90f, 0.20f, 7f),
        Triple(0.18f, 0.29f, 9f),
        Triple(0.54f, 0.43f, 11f),
        Triple(0.88f, 0.45f, 9f),
        Triple(0.35f, 0.57f, 10f),
        Triple(0.64f, 0.63f, 8f),
        Triple(0.48f, 0.86f, 10f),
        Triple(0.82f, 0.91f, 9f)
    )
    for ((fx, fy, r) in stars) {
        drawFourPointStar(
            center = Offset(w * fx, h * fy),
            radius = r * s,
            fill = fillAqua,
            line = softLine,
            stroke = thinStroke
        )
    }

    val dots = listOf(
        Offset(w * 0.25f, h * 0.07f),
        Offset(w * 0.72f, h * 0.08f),
        Offset(w * 0.12f, h * 0.39f),
        Offset(w * 0.45f, h * 0.34f),
        Offset(w * 0.91f, h * 0.32f),
        Offset(w * 0.38f, h * 0.49f),
        Offset(w * 0.79f, h * 0.67f),
        Offset(w * 0.33f, h * 0.74f),
        Offset(w * 0.50f, h * 0.94f),
        Offset(w * 0.90f, h * 0.84f)
    )
    for (pt in dots) {
        drawCircle(color = softLine, radius = 3.2f * s, center = pt)
    }
}

private fun DrawScope.drawCrescentMoon(
    center: Offset,
    radius: Float,
    fill: Color,
    cutout: Color,
    line: Color,
    stroke: Stroke
) {
    drawCircle(color = fill, radius = radius, center = center)
    drawCircle(
        color = cutout,
        radius = radius * 0.76f,
        center = Offset(center.x - radius * 0.34f, center.y - radius * 0.12f)
    )
    drawCircle(color = line, radius = radius, center = center, style = stroke)
    // Tiny friendly cartoon eyes & smile on crescent
    val eyeY = center.y - radius * 0.12f
    drawCircle(color = line, radius = radius * 0.06f, center = Offset(center.x + radius * 0.20f, eyeY))
    drawCircle(color = line, radius = radius * 0.06f, center = Offset(center.x + radius * 0.42f, eyeY))
    val smile = Path().apply {
        moveTo(center.x + radius * 0.16f, center.y + radius * 0.12f)
        quadraticTo(
            center.x + radius * 0.32f,
            center.y + radius * 0.28f,
            center.x + radius * 0.48f,
            center.y + radius * 0.10f
        )
    }
    drawPath(smile, color = line, style = stroke)
}

private fun DrawScope.drawCarnivalTent(
    origin: Offset,
    width: Float,
    height: Float,
    primaryFill: Color,
    stripeFill: Color,
    line: Color,
    stroke: Stroke
) {
    val peak = Offset(origin.x + width * 0.5f, origin.y)
    val roofY = origin.y + height * 0.44f
    val bottomY = origin.y + height

    val roofPath = Path().apply {
        moveTo(peak.x, peak.y)
        lineTo(origin.x + width, roofY)
        lineTo(origin.x, roofY)
        close()
    }
    drawPath(roofPath, color = primaryFill)

    // Center stripe on roof
    val stripePath = Path().apply {
        moveTo(peak.x, peak.y)
        lineTo(origin.x + width * 0.68f, roofY)
        lineTo(origin.x + width * 0.32f, roofY)
        close()
    }
    drawPath(stripePath, color = stripeFill)
    drawPath(roofPath, color = line, style = stroke)

    // Tent walls
    drawRect(
        color = primaryFill.copy(alpha = 0.85f),
        topLeft = Offset(origin.x + width * 0.08f, roofY),
        size = Size(width * 0.84f, bottomY - roofY)
    )
    drawRect(
        color = line,
        topLeft = Offset(origin.x + width * 0.08f, roofY),
        size = Size(width * 0.84f, bottomY - roofY),
        style = stroke
    )

    // Vertical stripes & doorway arch
    drawLine(
        color = line,
        start = Offset(origin.x + width * 0.32f, roofY),
        end = Offset(origin.x + width * 0.32f, bottomY),
        strokeWidth = stroke.width * 0.8f
    )
    drawLine(
        color = line,
        start = Offset(origin.x + width * 0.68f, roofY),
        end = Offset(origin.x + width * 0.68f, bottomY),
        strokeWidth = stroke.width * 0.8f
    )

    // Little pennant flag on top
    drawLine(
        color = line,
        start = peak,
        end = Offset(peak.x, peak.y - height * 0.18f),
        strokeWidth = stroke.width
    )
    val flag = Path().apply {
        moveTo(peak.x, peak.y - height * 0.18f)
        lineTo(peak.x + width * 0.20f, peak.y - height * 0.12f)
        lineTo(peak.x, peak.y - height * 0.06f)
        close()
    }
    drawPath(flag, color = stripeFill)
    drawPath(flag, color = line, style = stroke)
}

private fun DrawScope.drawDiscoGlobe(
    center: Offset,
    radius: Float,
    fill: Color,
    accent: Color,
    line: Color,
    stroke: Stroke
) {
    drawCircle(color = fill, radius = radius, center = center)
    drawOval(
        color = accent,
        topLeft = Offset(center.x - radius * 0.55f, center.y - radius),
        size = Size(radius * 1.1f, radius * 2f)
    )
    drawCircle(color = line, radius = radius, center = center, style = stroke)
    drawOval(
        color = line,
        topLeft = Offset(center.x - radius * 0.52f, center.y - radius),
        size = Size(radius * 1.04f, radius * 2f),
        style = stroke
    )
    drawLine(
        color = line,
        start = Offset(center.x - radius, center.y),
        end = Offset(center.x + radius, center.y),
        strokeWidth = stroke.width
    )
    drawLine(
        color = line,
        start = Offset(center.x - radius * 0.85f, center.y - radius * 0.48f),
        end = Offset(center.x + radius * 0.85f, center.y - radius * 0.48f),
        strokeWidth = stroke.width
    )
    drawLine(
        color = line,
        start = Offset(center.x - radius * 0.85f, center.y + radius * 0.48f),
        end = Offset(center.x + radius * 0.85f, center.y + radius * 0.48f),
        strokeWidth = stroke.width
    )
}

private fun DrawScope.drawMiniKeyboard(
    topLeft: Offset,
    width: Float,
    height: Float,
    fill: Color,
    keyDark: Color,
    line: Color,
    stroke: Stroke
) {
    drawRoundRect(
        color = fill,
        topLeft = topLeft,
        size = Size(width, height),
        cornerRadius = CornerRadius(height * 0.2f, height * 0.2f)
    )
    drawRoundRect(
        color = line,
        topLeft = topLeft,
        size = Size(width, height),
        cornerRadius = CornerRadius(height * 0.2f, height * 0.2f),
        style = stroke
    )
    val keys = 7
    val keyW = width / keys
    for (i in 1 until keys) {
        val x = topLeft.x + i * keyW
        drawLine(
            color = line,
            start = Offset(x, topLeft.y),
            end = Offset(x, topLeft.y + height),
            strokeWidth = stroke.width * 0.8f
        )
        if (i != 3) {
            drawRect(
                color = keyDark,
                topLeft = Offset(x - keyW * 0.26f, topLeft.y),
                size = Size(keyW * 0.52f, height * 0.56f)
            )
        }
    }
}

private fun DrawScope.drawCurlySlide(
    origin: Offset,
    width: Float,
    height: Float,
    towerFill: Color,
    slideFill: Color,
    line: Color,
    stroke: Stroke
) {
    val towerLeft = origin.x + width * 0.14f
    val towerW = width * 0.58f
    drawRoundRect(
        color = towerFill,
        topLeft = Offset(towerLeft, origin.y),
        size = Size(towerW, height),
        cornerRadius = CornerRadius(towerW * 0.5f, towerW * 0.5f)
    )
    drawRoundRect(
        color = line,
        topLeft = Offset(towerLeft, origin.y),
        size = Size(towerW, height),
        cornerRadius = CornerRadius(towerW * 0.5f, towerW * 0.5f),
        style = stroke
    )

    // Two diagonal sweeping slide ribbons
    for (band in 0..1) {
        val y0 = origin.y + height * (0.28f + band * 0.34f)
        val slideRibbon = Path().apply {
            moveTo(origin.x, y0)
            quadraticTo(origin.x + width * 0.50f, y0 + height * 0.18f, origin.x + width, y0 + height * 0.22f)
            lineTo(origin.x + width, y0 + height * 0.31f)
            quadraticTo(origin.x + width * 0.50f, y0 + height * 0.27f, origin.x, y0 + height * 0.09f)
            close()
        }
        drawPath(slideRibbon, color = slideFill)
        drawPath(slideRibbon, color = line, style = stroke)
    }
}

private fun DrawScope.drawMusicalNote(
    origin: Offset,
    scale: Float,
    fill: Color,
    line: Color,
    stroke: Stroke
) {
    val headR = 11f * scale
    val stemH = 38f * scale
    val gap = 26f * scale
    val leftHead = Offset(origin.x, origin.y + stemH)
    val rightHead = Offset(origin.x + gap, origin.y + stemH - 6f * scale)

    // Connecting beam
    val beam = Path().apply {
        moveTo(leftHead.x + headR * 0.7f, origin.y + 4f * scale)
        lineTo(rightHead.x + headR * 0.7f, origin.y - 4f * scale)
        lineTo(rightHead.x + headR * 0.7f, origin.y + 5f * scale)
        lineTo(leftHead.x + headR * 0.7f, origin.y + 13f * scale)
        close()
    }
    drawPath(beam, color = fill)
    drawPath(beam, color = line, style = stroke)

    // Stems
    drawLine(
        color = line,
        start = Offset(leftHead.x + headR * 0.7f, leftHead.y),
        end = Offset(leftHead.x + headR * 0.7f, origin.y + 4f * scale),
        strokeWidth = stroke.width
    )
    drawLine(
        color = line,
        start = Offset(rightHead.x + headR * 0.7f, rightHead.y),
        end = Offset(rightHead.x + headR * 0.7f, origin.y - 4f * scale),
        strokeWidth = stroke.width
    )

    // Note heads
    drawCircle(color = fill, radius = headR, center = leftHead)
    drawCircle(color = line, radius = headR, center = leftHead, style = stroke)
    drawCircle(color = fill, radius = headR, center = rightHead)
    drawCircle(color = line, radius = headR, center = rightHead, style = stroke)
}

private fun DrawScope.drawSmilingCloud(
    center: Offset,
    radius: Float,
    fill: Color,
    line: Color,
    stroke: Stroke
) {
    val puffs = listOf(
        Offset(center.x - radius * 0.75f, center.y + radius * 0.15f) to radius * 0.62f,
        Offset(center.x, center.y - radius * 0.15f) to radius * 0.82f,
        Offset(center.x + radius * 0.78f, center.y + radius * 0.15f) to radius * 0.60f
    )
    for ((c, r) in puffs) {
        drawCircle(color = fill, radius = r, center = c)
    }
    drawRoundRect(
        color = fill,
        topLeft = Offset(center.x - radius * 1.1f, center.y),
        size = Size(radius * 2.2f, radius * 0.76f),
        cornerRadius = CornerRadius(radius * 0.4f, radius * 0.4f)
    )
    // Eyes & tiny smile
    drawCircle(color = line, radius = radius * 0.08f, center = Offset(center.x - radius * 0.25f, center.y + radius * 0.08f))
    drawCircle(color = line, radius = radius * 0.08f, center = Offset(center.x + radius * 0.25f, center.y + radius * 0.08f))
    val smile = Path().apply {
        moveTo(center.x - radius * 0.22f, center.y + radius * 0.30f)
        quadraticTo(center.x, center.y + radius * 0.48f, center.x + radius * 0.22f, center.y + radius * 0.30f)
    }
    drawPath(smile, color = line, style = stroke)
}

private fun DrawScope.drawBuntingFlags(
    start: Offset,
    end: Offset,
    count: Int,
    fillA: Color,
    fillB: Color,
    line: Color,
    stroke: Stroke
) {
    drawLine(color = line, start = start, end = end, strokeWidth = stroke.width)
    val dx = (end.x - start.x) / count
    val dy = (end.y - start.y) / count
    for (i in 0 until count) {
        val p1 = Offset(start.x + i * dx, start.y + i * dy)
        val p2 = Offset(start.x + (i + 1) * dx, start.y + (i + 1) * dy)
        val tip = Offset((p1.x + p2.x) * 0.5f, (p1.y + p2.y) * 0.5f + dx * 0.58f)
        val tri = Path().apply {
            moveTo(p1.x, p1.y)
            lineTo(p2.x, p2.y)
            lineTo(tip.x, tip.y)
            close()
        }
        drawPath(tri, color = if (i % 2 == 0) fillA else fillB)
        drawPath(tri, color = line, style = stroke)
    }
}

private fun DrawScope.drawCarnivalBooth(
    topLeft: Offset,
    width: Float,
    height: Float,
    bodyFill: Color,
    awningFill: Color,
    wheelFill: Color,
    line: Color,
    stroke: Stroke
) {
    val bodyH = height * 0.78f
    drawRoundRect(
        color = bodyFill,
        topLeft = topLeft,
        size = Size(width, bodyH),
        cornerRadius = CornerRadius(height * 0.14f, height * 0.14f)
    )
    // Awning scallops
    drawRoundRect(
        color = awningFill,
        topLeft = Offset(topLeft.x - width * 0.04f, topLeft.y),
        size = Size(width * 1.08f, height * 0.24f),
        cornerRadius = CornerRadius(height * 0.1f, height * 0.1f)
    )
    drawRoundRect(
        color = line,
        topLeft = topLeft,
        size = Size(width, bodyH),
        cornerRadius = CornerRadius(height * 0.14f, height * 0.14f),
        style = stroke
    )
    // Service window
    drawRoundRect(
        color = wheelFill.copy(alpha = 0.55f),
        topLeft = Offset(topLeft.x + width * 0.12f, topLeft.y + height * 0.29f),
        size = Size(width * 0.76f, height * 0.26f),
        cornerRadius = CornerRadius(height * 0.06f, height * 0.06f)
    )
    // Two wheels
    val wheelR = height * 0.18f
    val wheelY = topLeft.y + bodyH
    for (fx in listOf(0.24f, 0.76f)) {
        val c = Offset(topLeft.x + width * fx, wheelY)
        drawCircle(color = wheelFill, radius = wheelR, center = c)
        drawCircle(color = line, radius = wheelR, center = c, style = stroke)
        drawCircle(color = awningFill, radius = wheelR * 0.36f, center = c)
    }
}

private fun DrawScope.drawCarnivalCup(
    center: Offset,
    scale: Float,
    fill: Color,
    line: Color,
    stroke: Stroke
) {
    val topW = 24f * scale
    val botW = 16f * scale
    val h = 30f * scale
    // Straw
    drawLine(
        color = line,
        start = Offset(center.x + 2f * scale, center.y - h * 0.5f),
        end = Offset(center.x + 9f * scale, center.y - h * 0.88f),
        strokeWidth = stroke.width
    )
    val cup = Path().apply {
        moveTo(center.x - topW * 0.5f, center.y - h * 0.5f)
        lineTo(center.x + topW * 0.5f, center.y - h * 0.5f)
        lineTo(center.x + botW * 0.5f, center.y + h * 0.5f)
        lineTo(center.x - botW * 0.5f, center.y + h * 0.5f)
        close()
    }
    drawPath(cup, color = fill)
    drawPath(cup, color = line, style = stroke)
}

private fun DrawScope.drawPottedPlant(
    base: Offset,
    scale: Float,
    fill: Color,
    potFill: Color,
    line: Color,
    stroke: Stroke
) {
    val stemW = 14f * scale
    val stemH = 34f * scale
    drawRoundRect(
        color = fill,
        topLeft = Offset(base.x - stemW * 0.5f, base.y - stemH),
        size = Size(stemW, stemH),
        cornerRadius = CornerRadius(stemW * 0.5f, stemW * 0.5f)
    )
    drawRoundRect(
        color = line,
        topLeft = Offset(base.x - stemW * 0.5f, base.y - stemH),
        size = Size(stemW, stemH),
        cornerRadius = CornerRadius(stemW * 0.5f, stemW * 0.5f),
        style = stroke
    )
    // Left & right cactus arms
    drawRoundRect(
        color = fill,
        topLeft = Offset(base.x - stemW * 1.25f, base.y - stemH * 0.72f),
        size = Size(stemW * 0.8f, stemH * 0.36f),
        cornerRadius = CornerRadius(stemW * 0.4f, stemW * 0.4f)
    )
    drawRoundRect(
        color = fill,
        topLeft = Offset(base.x + stemW * 0.45f, base.y - stemH * 0.62f),
        size = Size(stemW * 0.8f, stemH * 0.34f),
        cornerRadius = CornerRadius(stemW * 0.4f, stemW * 0.4f)
    )
    // Small pot
    val potW = 24f * scale
    val potH = 14f * scale
    drawRoundRect(
        color = potFill,
        topLeft = Offset(base.x - potW * 0.5f, base.y - potH * 0.25f),
        size = Size(potW, potH),
        cornerRadius = CornerRadius(4f * scale, 4f * scale)
    )
    drawRoundRect(
        color = line,
        topLeft = Offset(base.x - potW * 0.5f, base.y - potH * 0.25f),
        size = Size(potW, potH),
        cornerRadius = CornerRadius(4f * scale, 4f * scale),
        style = stroke
    )
}

private fun DrawScope.drawFourPointStar(
    center: Offset,
    radius: Float,
    fill: Color,
    line: Color,
    stroke: Stroke
) {
    val path = Path()
    val inner = radius * 0.34f
    for (i in 0 until 8) {
        val angle = (i * PI / 4.0) - PI / 2.0
        val r = if (i % 2 == 0) radius else inner
        val x = center.x + (cos(angle) * r).toFloat()
        val y = center.y + (sin(angle) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color = fill)
    drawPath(path, color = line, style = stroke)
}
