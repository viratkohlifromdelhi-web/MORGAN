package com.example.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.example.R
import com.example.data.MorganChatTheme
import com.example.ui.theme.CarnivalFeedBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val TWO_PI = (2.0 * PI).toFloat()

/**
 * Off-main-thread cached decoder for the Midnight Carnival chat wallpaper.
 */
object ChatWallpaperCache {
    @Volatile
    private var cachedBitmap: ImageBitmap? = null

    fun peek(): ImageBitmap? = cachedBitmap

    fun warmUp(context: Context): ImageBitmap? {
        cachedBitmap?.let { return it }
        return synchronized(this) {
            cachedBitmap?.let { return@synchronized it }
            runCatching {
                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
                }
                BitmapFactory.decodeResource(
                    context.applicationContext.resources,
                    R.drawable.morgan_valley,
                    opts
                )?.asImageBitmap()
            }.getOrNull().also { bmp ->
                if (bmp != null) cachedBitmap = bmp
            }
        }
    }
}

/**
 * Full-bleed Midnight Carnival chat wallpaper backed by `morgan_valley.png`.
 */
@Composable
fun MidnightCarnivalWallpaper(
    modifier: Modifier = Modifier,
    shade: Float = .46f
) {
    val context = LocalContext.current
    var bitmap by remember { mutableStateOf(ChatWallpaperCache.peek()) }

    LaunchedEffect(Unit) {
        if (bitmap == null) {
            bitmap = withContext(Dispatchers.Default) {
                ChatWallpaperCache.warmUp(context)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CarnivalFeedBackdrop)
    ) {
        val resolved = bitmap
        if (resolved != null) {
            Image(
                bitmap = resolved,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(Modifier.matchParentSize().background(CarnivalFeedBackdrop.copy(alpha = shade)))
        }
    }
}

/**
 * Renders continuously animated, bespoke procedural atmospheric artwork for every [MorganChatTheme].
 * A single 24-second seamless cycle drives all motion inside the DrawScope so there are zero
 * recompositions per frame and every loop wraps smoothly with no jumps.
 */
@Composable
fun ChatThemeWallpaper(
    chatTheme: MorganChatTheme,
    modifier: Modifier = Modifier,
    compactPreview: Boolean = false
) {
    val transition = rememberInfiniteTransition(label = "chat_theme_ambient_${chatTheme.name}")
    val cycleState = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 24_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "chat_theme_cycle"
    )

    if (chatTheme == MorganChatTheme.MIDNIGHT_CARNIVAL && !compactPreview) {
        Box(modifier = modifier.fillMaxSize()) {
            MidnightCarnivalWallpaper(modifier = Modifier.fillMaxSize())
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawGoldenValleyOverlay(cycle = cycleState.value)
            }
        }
        return
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val cycle = cycleState.value
        when (chatTheme) {
            MorganChatTheme.MIDNIGHT_CARNIVAL -> drawGoldenValleyPreview(cycle)
            MorganChatTheme.SAKURA_DUSK -> drawSakuraDuskArtwork(compactPreview, cycle)
            MorganChatTheme.MATCHA_PAPER -> drawMatchaStudioArtwork(compactPreview, cycle)
            MorganChatTheme.OCEAN_ABYSS -> drawOceanAbyssArtwork(compactPreview, cycle)
            MorganChatTheme.AMBER_VINYL -> drawAmberVinylArtwork(compactPreview, cycle)
            MorganChatTheme.ESPRESSO_DARK -> drawStormInkArtwork(compactPreview, cycle)
            MorganChatTheme.OAT_LIGHT -> drawRicePaperArtwork(compactPreview, cycle)
        }
    }
}

private fun DrawScope.drawGoldenValleyOverlay(cycle: Float) {
    val breath = 0.5f + 0.5f * sin(cycle * TWO_PI * 2f)
    // Soft drifting sunlit mist halo near the upper sky
    val haloCenter = Offset(
        size.width * (0.62f + 0.05f * sin(cycle * TWO_PI)),
        size.height * (0.20f + 0.02f * cos(cycle * TWO_PI))
    )
    val haloR = size.minDimension * (0.58f + 0.06f * breath)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFF6C66A).copy(alpha = 0.09f + 0.05f * breath), Color.Transparent),
            center = haloCenter,
            radius = haloR
        ),
        center = haloCenter,
        radius = haloR
    )
    // Warm golden fireflies drifting gently across the valley
    val fireflies = listOf(
        Triple(0.16f, 0.24f, 0.0f),
        Triple(0.38f, 0.16f, 1.1f),
        Triple(0.68f, 0.28f, 2.3f),
        Triple(0.84f, 0.18f, 3.4f),
        Triple(0.24f, 0.52f, 4.2f),
        Triple(0.76f, 0.48f, 5.1f),
        Triple(0.50f, 0.68f, 1.9f),
        Triple(0.12f, 0.78f, 2.8f),
        Triple(0.88f, 0.74f, 4.7f)
    )
    fireflies.forEachIndexed { idx, (bx, by, offset) ->
        val twinkle = 0.5f + 0.5f * sin(cycle * TWO_PI * (2 + idx % 2) + offset)
        val x = size.width * (bx + 0.025f * sin(cycle * TWO_PI + offset))
        val y = size.height * (by + 0.020f * cos(cycle * TWO_PI * 2f + offset))
        val coreR = (2.0f + (idx % 3) * 0.8f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFE199).copy(alpha = 0.26f * twinkle), Color.Transparent),
                center = Offset(x, y),
                radius = coreR * 4.5f
            ),
            radius = coreR * 4.5f,
            center = Offset(x, y)
        )
        drawCircle(
            color = Color(0xFFFFF4CC).copy(alpha = 0.30f + 0.45f * twinkle),
            radius = coreR,
            center = Offset(x, y)
        )
    }
}

private fun DrawScope.drawGoldenValleyPreview(cycle: Float) {
    val breath = 0.5f + 0.5f * sin(cycle * TWO_PI * 2f)
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF0A1B29), Color(0xFF133345), Color(0xFF2B3A42))
        )
    )
    // Spacious upper sun/moon glow positioned clearly above the preview bubbles
    val orbCenter = Offset(
        size.width * (0.58f + 0.02f * sin(cycle * TWO_PI)),
        size.height * 0.29f
    )
    val haloRadius = size.minDimension * (0.64f + 0.06f * breath)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFF9CF7A).copy(alpha = 0.48f + 0.14f * breath), Color.Transparent),
            center = orbCenter,
            radius = haloRadius
        ),
        center = orbCenter,
        radius = haloRadius
    )
    drawCircle(
        color = Color(0xFFFFEAC0).copy(alpha = 0.52f + 0.18f * breath),
        radius = size.minDimension * 0.105f,
        center = orbCenter
    )
    // Gentle twinkling night stars
    listOf(0.18f to 0.20f, 0.36f to 0.14f, 0.78f to 0.18f, 0.26f to 0.36f).forEachIndexed { idx, (fx, fy) ->
        val twinkle = 0.45f + 0.55f * sin(cycle * TWO_PI * 3f + idx * 1.7f)
        drawCircle(
            color = Color(0xFFFFF2D1).copy(alpha = 0.25f + 0.5f * twinkle),
            radius = 1.9f,
            center = Offset(size.width * fx, size.height * fy)
        )
    }
    // Floating golden fireflies
    for (i in 0..2) {
        val t = (cycle * 2f + i * 0.33f) % 1f
        val x = size.width * (0.20f + i * 0.28f + 0.04f * sin(cycle * TWO_PI * 2f + i))
        val y = size.height * (0.48f - 0.18f * t)
        val alpha = sin(t * PI.toFloat()).coerceIn(0f, 1f)
        drawCircle(
            color = Color(0xFFFFDC8C).copy(alpha = 0.55f * alpha),
            radius = 2.2f,
            center = Offset(x, y)
        )
    }
    val ridge1 = Path().apply {
        moveTo(0f, size.height * 0.78f)
        cubicTo(
            size.width * 0.28f, size.height * 0.58f,
            size.width * 0.58f, size.height * 0.86f,
            size.width, size.height * 0.64f
        )
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        close()
    }
    drawPath(ridge1, Color(0xFF0C2230).copy(alpha = 0.76f))
    val ridge2 = Path().apply {
        moveTo(0f, size.height * 0.88f)
        cubicTo(
            size.width * 0.35f, size.height * 0.74f,
            size.width * 0.72f, size.height * 0.94f,
            size.width, size.height * 0.78f
        )
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        close()
    }
    drawPath(ridge2, Color(0xFF071520).copy(alpha = 0.90f))
}

private fun DrawScope.drawSakuraDuskArtwork(compact: Boolean, cycle: Float) {
    val breath = 0.5f + 0.5f * sin(cycle * TWO_PI * 2f)
    val sway = sin(cycle * TWO_PI * 2f)
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFF171022),
                Color(0xFF23152C),
                Color(0xFF2E1931),
                Color(0xFF181020)
            )
        )
    )
    // Spacious rose moon positioned comfortably below the top edge & clear of corner badge
    val moonCenter = Offset(
        size.width * (if (compact) 0.66f else 0.74f),
        size.height * (if (compact) 0.29f else 0.22f)
    )
    val moonHaloR = size.minDimension * (0.76f + 0.09f * breath)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFF6A8C9).copy(alpha = (if (compact) 0.36f else 0.22f) + 0.06f * breath),
                Color(0xFFB55D9E).copy(alpha = 0.09f),
                Color.Transparent
            ),
            center = moonCenter,
            radius = moonHaloR
        ),
        center = moonCenter,
        radius = moonHaloR
    )
    drawCircle(
        color = Color(0xFFFDE6F0).copy(alpha = (if (compact) 0.34f else 0.14f) + 0.05f * breath),
        radius = size.minDimension * (if (compact) 0.115f else 0.105f),
        center = moonCenter
    )
    // Subtle lower horizon lavender glow
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF8E4D8C).copy(alpha = 0.14f + 0.04f * breath), Color.Transparent),
            center = Offset(size.width * 0.14f, size.height * 0.88f),
            radius = size.minDimension * 0.9f
        ),
        center = Offset(size.width * 0.14f, size.height * 0.88f),
        radius = size.minDimension * 0.9f
    )
    // Gently swaying cherry branch across upper-left with generous headroom
    val branchBaseY = size.height * (if (compact) 0.24f else 0.17f)
    val branchTipOffset = size.height * 0.015f * sway
    val branch = Path().apply {
        moveTo(-size.width * 0.04f, branchBaseY)
        cubicTo(
            size.width * 0.18f, branchBaseY + size.height * 0.04f + branchTipOffset * 0.35f,
            size.width * 0.34f, branchBaseY - size.height * 0.04f + branchTipOffset * 0.7f,
            size.width * 0.50f, branchBaseY + size.height * 0.05f + branchTipOffset
        )
    }
    drawPath(
        path = branch,
        color = Color(0xFF47284E).copy(alpha = if (compact) 0.80f else 0.46f),
        style = Stroke(width = if (compact) 3.8f else 5.2f, cap = StrokeCap.Round)
    )
    // Small blossom clusters resting on the branch
    listOf(0.14f to 0.015f, 0.29f to -0.008f, 0.44f to 0.025f).forEachIndexed { i, (bx, dy) ->
        val cx = size.width * bx
        val cy = branchBaseY + size.height * dy + branchTipOffset * (i + 1) * 0.3f
        val clusterR = size.minDimension * (if (compact) 0.036f else 0.018f)
        drawCircle(
            color = Color(0xFFF9BCD6).copy(alpha = if (compact) 0.44f else 0.24f),
            radius = clusterR,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = Color(0xFFFFEEF5).copy(alpha = if (compact) 0.50f else 0.28f),
            radius = clusterR * 0.45f,
            center = Offset(cx + clusterR * 0.25f, cy - clusterR * 0.15f)
        )
    }
    // Continuously drifting and tumbling cherry blossom petals (seamless wrap)
    val petals = listOf(
        Triple(0.16f, 0.08f, 2f),
        Triple(0.38f, 0.22f, 1f),
        Triple(0.68f, 0.36f, 2f),
        Triple(0.10f, 0.46f, 1f),
        Triple(0.84f, 0.54f, 2f),
        Triple(0.30f, 0.64f, 1f),
        Triple(0.60f, 0.72f, 2f),
        Triple(0.22f, 0.86f, 1f),
        Triple(0.76f, 0.90f, 2f),
        Triple(0.48f, 0.44f, 1f),
        Triple(0.56f, 0.16f, 2f)
    )
    val petalBase = size.minDimension * (if (compact) 0.044f else 0.023f)
    petals.forEachIndexed { idx, (fx, startY, speed) ->
        val progress = (startY + cycle * speed) % 1f
        val x = size.width * (fx + 0.055f * sin(progress * TWO_PI + idx * 0.9f))
        val y = size.height * (-0.06f + progress * 1.12f)
        val angle = (cycle * 360f * speed * (if (idx % 2 == 0) 1f else -1f)) + idx * 33f
        val r = petalBase * (0.78f + (idx % 3) * 0.24f)
        val edgeFade = sin(progress * PI.toFloat()).coerceIn(0f, 1f)
        rotate(degrees = angle, pivot = Offset(x, y)) {
            val petal = Path().apply {
                moveTo(x, y - r)
                cubicTo(x + r * 0.85f, y - r * 0.35f, x + r * 0.65f, y + r * 0.85f, x, y + r)
                cubicTo(x - r * 0.65f, y + r * 0.85f, x - r * 0.85f, y - r * 0.35f, x, y - r)
                close()
            }
            val a = ((if (compact) 0.32f else 0.17f) + (idx % 3) * 0.04f) * (0.35f + 0.65f * edgeFade)
            drawPath(petal, Color(0xFFF6A8C9).copy(alpha = a))
        }
    }
    // Twinkling twilight stars
    listOf(0.14f to 0.14f, 0.50f to 0.16f, 0.86f to 0.38f, 0.28f to 0.46f, 0.72f to 0.62f).forEachIndexed { idx, (fx, fy) ->
        val twinkle = 0.35f + 0.65f * (0.5f + 0.5f * sin(cycle * TWO_PI * (3 + idx % 2) + idx * 1.4f))
        drawCircle(
            color = Color(0xFFFFEDF4).copy(alpha = (if (compact) 0.45f else 0.30f) * twinkle),
            radius = if (compact) 2.2f else 2.4f,
            center = Offset(size.width * fx, size.height * fy)
        )
    }
}

private fun DrawScope.drawMatchaStudioArtwork(compact: Boolean, cycle: Float) {
    val breath = 0.5f + 0.5f * sin(cycle * TWO_PI * 2f)
    val sway = sin(cycle * TWO_PI * 2f)
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFFF6F8F0), Color(0xFFEBEFE2), Color(0xFFE2E9D7))
        )
    )
    // Warm sunlit morning wash gently breathing in the spacious upper-left sky
    val sunCenter = Offset(
        size.width * (0.24f + 0.03f * sin(cycle * TWO_PI)),
        size.height * (0.22f + 0.02f * cos(cycle * TWO_PI))
    )
    val sunR = size.minDimension * (0.86f + 0.08f * breath)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFFBEA).copy(alpha = 0.72f + 0.16f * breath), Color.Transparent),
            center = sunCenter,
            radius = sunR
        ),
        center = sunCenter,
        radius = sunR
    )
    // Subtle sun disc artifact peeking cleanly in upper-left
    drawCircle(
        color = Color(0xFFE4E8CF).copy(alpha = (if (compact) 0.42f else 0.24f) + 0.08f * breath),
        radius = size.minDimension * (if (compact) 0.12f else 0.095f),
        center = sunCenter
    )
    drawCircle(
        color = Color(0xFF4A785B).copy(alpha = (if (compact) 0.18f else 0.09f)),
        radius = size.minDimension * (if (compact) 0.17f else 0.135f + 0.008f * breath),
        center = sunCenter,
        style = Stroke(width = 1.4f)
    )

    // Gently swaying botanical leaf arcs
    val leafColor = Color(0xFF4A785B)
    val tip1Y = size.height * (0.48f + 0.022f * sway)
    val leaf1 = Path().apply {
        moveTo(size.width * 1.04f, size.height * 0.22f)
        quadraticTo(size.width * 0.64f, size.height * 0.28f, size.width * 0.72f, tip1Y)
        quadraticTo(size.width * 0.92f, size.height * 0.40f, size.width * 1.04f, size.height * 0.22f)
        close()
    }
    drawPath(leaf1, leafColor.copy(alpha = if (compact) 0.18f else 0.09f))

    val leaf2 = Path().apply {
        moveTo(-size.width * 0.05f, size.height * 0.88f)
        quadraticTo(
            size.width * 0.28f,
            size.height * (0.68f - 0.018f * sway),
            size.width * 0.40f,
            size.height * 0.92f
        )
        quadraticTo(size.width * 0.18f, size.height * 1.02f, -size.width * 0.05f, size.height * 0.88f)
        close()
    }
    drawPath(leaf2, leafColor.copy(alpha = if (compact) 0.14f else 0.075f))

    // Gently undulating minimalist botanical contour line
    val contour = Path().apply {
        moveTo(0f, size.height * (0.38f + 0.014f * sway))
        cubicTo(
            size.width * 0.32f, size.height * (0.30f - 0.018f * sway),
            size.width * 0.64f, size.height * (0.46f + 0.018f * sway),
            size.width, size.height * (0.40f - 0.012f * sway)
        )
    }
    drawPath(
        contour,
        color = Color(0xFF2E5A44).copy(alpha = if (compact) 0.18f else 0.085f),
        style = Stroke(width = 2.2f)
    )
    // Floating sunlit pollen & washi linen flecks
    listOf(
        0.16f to 0.26f, 0.46f to 0.18f, 0.72f to 0.24f, 0.28f to 0.48f,
        0.58f to 0.56f, 0.84f to 0.68f, 0.14f to 0.74f, 0.44f to 0.82f
    ).forEachIndexed { idx, (fx, fy) ->
        val t = (cycle * 2f + idx * 0.17f) % 1f
        val driftX = 0.025f * sin(cycle * TWO_PI + idx * 1.1f)
        val driftY = -0.035f * t
        val env = sin(t * PI.toFloat()).coerceIn(0f, 1f)
        val alpha = 0.22f * env
        drawCircle(
            color = Color(0xFF4A6B4D).copy(alpha = alpha),
            radius = if (compact) 1.8f else 2.2f,
            center = Offset(size.width * (fx + driftX), size.height * (fy + driftY))
        )
    }
}

private fun DrawScope.drawOceanAbyssArtwork(compact: Boolean, cycle: Float) {
    val breath = 0.5f + 0.5f * sin(cycle * TWO_PI * 2f)
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFF0A283C),
                Color(0xFF081C2A),
                Color(0xFF06131D),
                Color(0xFF0B2634)
            )
        )
    )
    // Breathing upper surface caustic light bloom with generous top visibility
    val bloomCenter = Offset(
        size.width * (0.48f + 0.04f * sin(cycle * TWO_PI)),
        size.height * (if (compact) 0.16f else 0.10f)
    )
    val bloomR = size.minDimension * (1.05f + 0.10f * breath)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFF3BD8F8).copy(alpha = (if (compact) 0.34f else 0.22f) + 0.06f * breath),
                Color(0xFF0EA5C6).copy(alpha = 0.08f),
                Color.Transparent
            ),
            center = bloomCenter,
            radius = bloomR
        ),
        center = bloomCenter,
        radius = bloomR
    )
    // Subtle swaying volumetric sun rays descending from top
    for (rIdx in 0..2) {
        val baseX = size.width * (0.28f + rIdx * 0.22f + 0.03f * sin(cycle * TWO_PI * 2f + rIdx * 1.4f))
        val rayWidth = size.width * 0.08f
        val rayPath = Path().apply {
            moveTo(baseX - rayWidth * 0.4f, 0f)
            lineTo(baseX + rayWidth * 0.4f, 0f)
            lineTo(baseX + rayWidth * 1.5f, size.height * 0.55f)
            lineTo(baseX - rayWidth * 0.8f, size.height * 0.55f)
            close()
        }
        drawPath(
            rayPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF7BE7FF).copy(alpha = (if (compact) 0.12f else 0.06f) * (0.65f + 0.35f * breath)),
                    Color.Transparent
                ),
                startY = 0f,
                endY = size.height * 0.55f
            )
        )
    }
    // Continuously flowing translucent sea-glass wave ribbons
    for (waveIdx in 0..3) {
        val yBase = size.height * (if (compact) (0.24f + waveIdx * 0.18f) else (0.19f + waveIdx * 0.20f))
        val amp = size.height * (if (compact) 0.045f else 0.030f)
        val phase = waveIdx * 1.35f + cycle * TWO_PI * (if (waveIdx % 2 == 0) 3f else -2f)
        val path = Path().apply {
            moveTo(0f, yBase + sin(phase) * amp)
            val steps = 28
            for (s in 1..steps) {
                val t = s.toFloat() / steps
                val x = size.width * t
                val y = yBase + sin(t * TWO_PI + phase) * amp
                lineTo(x, y)
            }
        }
        drawPath(
            path = path,
            color = Color(0xFF56D4F5).copy(alpha = (if (compact) 0.22f else 0.105f) - waveIdx * 0.015f),
            style = Stroke(width = if (compact) 2.2f else 2.6f, cap = StrokeCap.Round)
        )
    }
    // Pearl bubbles continuously rising upward with sinusoidal sway
    val bubbles = listOf(
        Triple(0.18f, 0.12f, 0.022f),
        Triple(0.28f, 0.54f, 0.013f),
        Triple(0.72f, 0.32f, 0.018f),
        Triple(0.84f, 0.66f, 0.024f),
        Triple(0.60f, 0.80f, 0.014f),
        Triple(0.42f, 0.26f, 0.012f),
        Triple(0.50f, 0.62f, 0.016f)
    )
    bubbles.forEachIndexed { idx, (fx, startY, fr) ->
        val speed = if (idx % 2 == 0) 2 else 3
        val progress = (startY + cycle * speed) % 1f
        val y = size.height * (1.06f - progress * 1.12f)
        val x = size.width * (fx + 0.024f * sin(progress * TWO_PI * 2f + idx))
        val r = size.minDimension * fr * (if (compact) 1.45f else 1f)
        val fade = sin(progress * PI.toFloat()).coerceIn(0f, 1f)
        drawCircle(
            color = Color(0xFF8BE8FF).copy(alpha = (if (compact) 0.30f else 0.18f) * fade),
            radius = r,
            center = Offset(x, y),
            style = Stroke(width = 1.4f)
        )
        drawCircle(
            color = Color.White.copy(alpha = (if (compact) 0.36f else 0.22f) * fade),
            radius = r * 0.24f,
            center = Offset(x - r * 0.32f, y - r * 0.32f)
        )
    }
}

private fun DrawScope.drawAmberVinylArtwork(compact: Boolean, cycle: Float) {
    val breath = 0.5f + 0.5f * sin(cycle * TWO_PI * 2f)
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFF1F160F),
                Color(0xFF18110C),
                Color(0xFF25190F)
            )
        )
    )
    // Warm tungsten listening-room lamp gently breathing with ample headroom
    val lampCenter = Offset(size.width * 0.24f, size.height * (if (compact) 0.24f else 0.19f))
    val lampR = size.minDimension * (0.90f + 0.09f * breath)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFF3BA62).copy(alpha = (if (compact) 0.32f else 0.19f) + 0.06f * breath),
                Color(0xFFC26D2D).copy(alpha = 0.06f),
                Color.Transparent
            ),
            center = lampCenter,
            radius = lampR
        ),
        center = lampCenter,
        radius = lampR
    )
    drawCircle(
        color = Color(0xFFFFDE9E).copy(alpha = (if (compact) 0.30f else 0.15f) + 0.06f * breath),
        radius = size.minDimension * (if (compact) 0.08f else 0.065f),
        center = lampCenter
    )
    // Iconic concentric vinyl record grooves peeking gracefully from lower-right
    val discCenter = Offset(size.width * 0.94f, size.height * 0.84f)
    val maxR = size.minDimension * (if (compact) 0.90f else 0.72f)
    val grooveCount = if (compact) 8 else 14
    for (i in 1..grooveCount) {
        val ratio = i.toFloat() / grooveCount
        val r = maxR * (0.28f + 0.72f * ratio)
        drawCircle(
            color = Color(0xFFE8AE5C).copy(alpha = (if (compact) 0.16f else 0.08f) * (1f - ratio * 0.42f)),
            radius = r,
            center = discCenter,
            style = Stroke(width = 1.2f)
        )
    }
    // Continuously rotating specular sheen sweeping over the spinning vinyl record
    rotate(degrees = cycle * 360f * 2f, pivot = discCenter) {
        drawArc(
            color = Color(0xFFFFD891).copy(alpha = if (compact) 0.22f else 0.12f),
            startAngle = -26f,
            sweepAngle = 52f,
            useCenter = true,
            topLeft = Offset(discCenter.x - maxR, discCenter.y - maxR),
            size = Size(maxR * 2f, maxR * 2f)
        )
        drawArc(
            color = Color(0xFFFFD891).copy(alpha = if (compact) 0.16f else 0.09f),
            startAngle = 154f,
            sweepAngle = 48f,
            useCenter = true,
            topLeft = Offset(discCenter.x - maxR, discCenter.y - maxR),
            size = Size(maxR * 2f, maxR * 2f)
        )
    }
    // Warm amber record label core pulsing softly
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFE8AE5C).copy(alpha = (if (compact) 0.36f else 0.20f) + 0.06f * breath),
                Color(0xFF8C4A1C).copy(alpha = if (compact) 0.22f else 0.11f),
                Color.Transparent
            ),
            center = discCenter,
            radius = maxR * 0.28f
        ),
        center = discCenter,
        radius = maxR * 0.28f
    )
    // Floating brass dust motes drifting slowly through the warm lamp light
    listOf(0.28f to 0.38f, 0.62f to 0.24f, 0.42f to 0.62f, 0.18f to 0.72f, 0.72f to 0.50f, 0.50f to 0.32f).forEachIndexed { idx, (fx, fy) ->
        val t = (cycle * 2f + idx * 0.19f) % 1f
        val x = size.width * (fx + 0.025f * sin(cycle * TWO_PI + idx * 1.3f))
        val y = size.height * (fy - 0.045f * t)
        val a = 0.12f + 0.22f * sin(t * PI.toFloat()).coerceIn(0f, 1f)
        drawCircle(
            color = Color(0xFFF6D28B).copy(alpha = a),
            radius = if (compact) 2.0f else 2.3f,
            center = Offset(x, y)
        )
    }
}

private fun DrawScope.drawStormInkArtwork(compact: Boolean, cycle: Float) {
    val breath = 0.5f + 0.5f * sin(cycle * TWO_PI * 2f)
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF141316), Color(0xFF1B1718), Color(0xFF111013))
        )
    )
    // Vermilion eclipse ring positioned with generous headroom above the top edge & clear of badge
    val sunCenter = Offset(
        size.width * (if (compact) 0.66f else 0.72f),
        size.height * (if (compact) 0.29f else 0.24f)
    )
    val glowR = size.minDimension * (0.62f + 0.08f * breath)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFE85D2A).copy(alpha = (if (compact) 0.30f else 0.16f) + 0.06f * breath),
                Color.Transparent
            ),
            center = sunCenter,
            radius = glowR
        ),
        center = sunCenter,
        radius = glowR
    )
    val eclipseR = size.minDimension * (if (compact) 0.125f else 0.115f)
    drawCircle(
        color = Color(0xFFE85D2A).copy(alpha = (if (compact) 0.38f else 0.18f)),
        radius = eclipseR,
        center = sunCenter,
        style = Stroke(width = if (compact) 2.0f else 2.5f)
    )
    // Slowly orbiting bright corona arc around the eclipse ring
    drawArc(
        color = Color(0xFFFF8F61).copy(alpha = if (compact) 0.58f else 0.32f),
        startAngle = cycle * 360f * 2f,
        sweepAngle = 78f,
        useCenter = false,
        topLeft = Offset(sunCenter.x - eclipseR, sunCenter.y - eclipseR),
        size = Size(eclipseR * 2f, eclipseR * 2f),
        style = Stroke(width = if (compact) 2.4f else 3f, cap = StrokeCap.Round)
    )
    // Continuously falling diagonal sumi rain streaks wrapping seamlessly
    val streakColor = Color(0xFFEDE8DF).copy(alpha = if (compact) 0.12f else 0.06f)
    val count = if (compact) 8 else 16
    for (i in 0 until count) {
        val seed = (i * 0.37f) % 1f
        val progress = (seed + cycle * 6f) % 1f
        val len = size.height * 0.11f
        val y = -len + progress * (size.height + len * 2f)
        val x = size.width * ((i + 0.4f) / count) - progress * size.width * 0.05f
        drawLine(
            color = streakColor,
            start = Offset(x, y),
            end = Offset(x - len * 0.22f, y + len),
            strokeWidth = 1.25f,
            cap = StrokeCap.Round
        )
    }
    // Layered sumi mountain wash with gentle drifting mist along ridge
    val mistShift = size.height * 0.015f * sin(cycle * TWO_PI)
    val wash = Path().apply {
        moveTo(0f, size.height * 0.80f + mistShift)
        cubicTo(
            size.width * 0.32f, size.height * 0.66f - mistShift * 0.5f,
            size.width * 0.66f, size.height * 0.88f + mistShift * 0.5f,
            size.width, size.height * 0.72f - mistShift
        )
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        close()
    }
    drawPath(wash, Color(0xFF282224).copy(alpha = 0.58f))
}

private fun DrawScope.drawRicePaperArtwork(compact: Boolean, cycle: Float) {
    val breath = 0.5f + 0.5f * sin(cycle * TWO_PI * 2f)
    val sway = sin(cycle * TWO_PI * 2f)
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFFFAF5EC), Color(0xFFF3ECE0), Color(0xFFECE3D3))
        )
    )
    // Delicate cinnabar sun seal circle with generous headroom above the top edge & clear of badge
    val sealCenter = Offset(
        size.width * (if (compact) 0.66f else 0.72f),
        size.height * (if (compact) 0.29f else 0.24f)
    )
    drawCircle(
        color = Color(0xFFD14B32).copy(alpha = (if (compact) 0.22f else 0.11f) + 0.05f * breath),
        radius = size.minDimension * (if (compact) 0.135f else 0.125f),
        center = sealCenter
    )
    // Gently breathing outer ink seal ring
    drawCircle(
        color = Color(0xFFD14B32).copy(alpha = (if (compact) 0.28f else 0.14f) * (0.65f + 0.35f * breath)),
        radius = size.minDimension * ((if (compact) 0.195f else 0.18f) + 0.020f * breath),
        center = sealCenter,
        style = Stroke(width = 1.4f)
    )
    // Softly undulating topographic paper arcs
    for (i in 0..2) {
        val y = size.height * (0.50f + i * 0.15f)
        val wave = size.height * 0.016f * sin(cycle * TWO_PI * 2f + i * 1.1f)
        val arc = Path().apply {
            moveTo(0f, y + wave)
            cubicTo(
                size.width * 0.35f, y - size.height * 0.08f - wave,
                size.width * 0.70f, y + size.height * 0.07f + wave,
                size.width, y - size.height * 0.03f - wave * 0.5f
            )
        }
        drawPath(
            arc,
            color = Color(0xFF8C7A66).copy(alpha = if (compact) 0.18f else 0.085f),
            style = Stroke(width = 1.5f)
        )
    }
    // Gently drifting organic paper grain specks
    val speck = Color(0xFF7D6C58).copy(alpha = 0.095f)
    for (i in 0 until 12) {
        val angle = i * 2.3f
        val fx = (0.5f + 0.42f * cos(angle) + 0.015f * sin(cycle * TWO_PI + i)).coerceIn(0.05f, 0.95f)
        val fy = (0.5f + 0.42f * sin(angle * 1.4f) + 0.018f * sway * (if (i % 2 == 0) 1f else -1f)).coerceIn(0.05f, 0.95f)
        drawCircle(speck, radius = 1.7f, center = Offset(size.width * fx, size.height * fy))
    }
}
