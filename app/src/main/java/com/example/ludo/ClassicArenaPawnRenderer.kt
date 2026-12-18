package com.example.ludo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Refined jewel-toned material specification for the 4th Ludo board (`LudoBoardTheme.CLASSIC_ARENA`).
 * Strictly scoped to Classic Arena pawns so the other 3 themes remain 100% untouched.
 */
private data class ClassicArenaJewelSpec(
    val highlight: Color,
    val mid: Color,
    val deep: Color,
    val subsurfaceGlow: Color,
    val trimBright: Color,
    val trimMid: Color,
    val trimDark: Color
)

/**
 * 3x supersampled offscreen pawn sprite cache (192x240 ARGB_8888 ImageBitmaps) for `CLASSIC_ARENA`.
 * Each of the 4 team pawns is synthesized ONCE using a 7-layer studio shading pipeline and
 * downsampled on the board with `FilterQuality.High` for razor-sharp anti-aliased curves and
 * zero per-frame path allocation.
 */
object ClassicArenaPawnSpriteCache {
    const val SPRITE_WIDTH_PX = 192
    const val SPRITE_HEIGHT_PX = 240

    // Normalized jewel center & radius inside the 192x240 sprite (used for living sheen clipping)
    const val JEWEL_CENTER_X_NORM = 0.50f
    const val JEWEL_CENTER_Y_NORM = 92f / 240f
    const val JEWEL_RADIUS_X_NORM = 44f / 192f

    private val cache = ConcurrentHashMap<LudoSeat, ImageBitmap>()

    private fun specFor(seat: LudoSeat): ClassicArenaJewelSpec = when (seat) {
        LudoSeat.RED -> ClassicArenaJewelSpec(
            highlight = Color(0xFFFF7A85),
            mid = Color(0xFFE5242B),
            deep = Color(0xFF8C0B14),
            subsurfaceGlow = Color(0xFFFF5A5F),
            trimBright = Color(0xFFFFF2C6),
            trimMid = Color(0xFFD8A84A),
            trimDark = Color(0xFF8A6018)
        )
        LudoSeat.BLUE -> ClassicArenaJewelSpec(
            highlight = Color(0xFF7AD8FF),
            mid = Color(0xFF1496E8),
            deep = Color(0xFF084785),
            subsurfaceGlow = Color(0xFF5CC8FF),
            trimBright = Color(0xFFFFFFFF),
            trimMid = Color(0xFFC9D6E3),
            trimDark = Color(0xFF6D7E91)
        )
        LudoSeat.YELLOW -> ClassicArenaJewelSpec(
            highlight = Color(0xFFFFF39C),
            mid = Color(0xFFEAB308),
            deep = Color(0xFF8C5E00),
            subsurfaceGlow = Color(0xFFFFE266),
            trimBright = Color(0xFFFFF9E0),
            trimMid = Color(0xFFE5BE5C),
            trimDark = Color(0xFF916818)
        )
        LudoSeat.GREEN -> ClassicArenaJewelSpec(
            highlight = Color(0xFF6EE7A8),
            mid = Color(0xFF00A651),
            deep = Color(0xFF03572B),
            subsurfaceGlow = Color(0xFF4ADE80),
            trimBright = Color(0xFFFFF2C6),
            trimMid = Color(0xFFD8A84A),
            trimDark = Color(0xFF8A6018)
        )
        LudoSeat.PURPLE -> ClassicArenaJewelSpec(
            highlight = Color(0xFFE9D5FF),
            mid = Color(0xFFA855F7),
            deep = Color(0xFF581C87),
            subsurfaceGlow = Color(0xFFC084FC),
            trimBright = Color(0xFFFFFFFF),
            trimMid = Color(0xFFD6CEE6),
            trimDark = Color(0xFF6B5B8A)
        )
        LudoSeat.ORANGE -> ClassicArenaJewelSpec(
            highlight = Color(0xFFFED7AA),
            mid = Color(0xFFF97316),
            deep = Color(0xFF9A3412),
            subsurfaceGlow = Color(0xFFFB923C),
            trimBright = Color(0xFFFFF4D6),
            trimMid = Color(0xFFE5B55C),
            trimDark = Color(0xFF8C5A16)
        )
    }

    fun getSprite(seatIndex: Int): ImageBitmap {
        val seat = LudoSeat.fromIndex(seatIndex)
        return cache.getOrPut(seat) {
            renderRoyalPawnSprite(specFor(seat))
        }
    }

    fun clear() {
        cache.clear()
    }

    private fun renderRoyalPawnSprite(spec: ClassicArenaJewelSpec): ImageBitmap {
        val bitmap = ImageBitmap(
            width = SPRITE_WIDTH_PX,
            height = SPRITE_HEIGHT_PX,
            config = ImageBitmapConfig.Argb8888
        )
        val canvas = ComposeCanvas(bitmap)
        val drawScope = CanvasDrawScope()
        drawScope.draw(
            density = Density(1f, 1f),
            layoutDirection = LayoutDirection.Ltr,
            canvas = canvas,
            size = Size(SPRITE_WIDTH_PX.toFloat(), SPRITE_HEIGHT_PX.toFloat())
        ) {
            drawSevenLayerRoyalPawn(spec)
        }
        return bitmap
    }

    private fun DrawScope.drawSevenLayerRoyalPawn(spec: ClassicArenaJewelSpec) {
        val cx = 96f

        // =====================================================================
        // Layer 7 (under-base): Crisp Soft Contact Ring (ambient occlusion hairline)
        // =====================================================================
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0x66160D06),
                    Color(0x2E160D06),
                    Color.Transparent
                ),
                center = Offset(cx, 224f),
                radius = 64f
            ),
            topLeft = Offset(cx - 62f, 212f),
            size = Size(124f, 24f)
        )

        // =====================================================================
        // Layer 1: Sculpted 3D Metallic Pedestal Base (bottom ~22% of sprite)
        // =====================================================================
        val plinthWallPath = Path().apply {
            moveTo(cx - 53f, 206f)
            lineTo(cx - 56f, 218f)
            cubicTo(cx - 56f, 232f, cx + 56f, 232f, cx + 56f, 218f)
            lineTo(cx + 53f, 206f)
            close()
        }
        // Horizontal 3-stop brushed metallic plinth wall catching light left-to-right
        drawPath(
            path = plinthWallPath,
            brush = Brush.horizontalGradient(
                colorStops = arrayOf(
                    0.00f to spec.trimDark,
                    0.22f to spec.trimMid,
                    0.46f to spec.trimBright,
                    0.76f to spec.trimMid,
                    1.00f to spec.trimDark
                ),
                startX = cx - 56f,
                endX = cx + 56f
            )
        )
        // Bottom bevel lip catch-light
        drawOval(
            color = spec.trimDark.copy(alpha = 0.70f),
            topLeft = Offset(cx - 56f, 208f),
            size = Size(112f, 22f),
            style = Stroke(width = 2.0f)
        )
        // Beveled upper pedestal disc
        drawOval(
            brush = Brush.horizontalGradient(
                colorStops = arrayOf(
                    0.00f to spec.trimMid,
                    0.34f to spec.trimBright,
                    0.68f to spec.trimMid,
                    1.00f to spec.trimDark
                ),
                startX = cx - 53f,
                endX = cx + 53f
            ),
            topLeft = Offset(cx - 53f, 194f),
            size = Size(106f, 23f)
        )
        // Upper stepped metallic collar ring where the chalice stem seats
        drawOval(
            brush = Brush.horizontalGradient(
                colors = listOf(spec.trimDark, spec.trimBright, spec.trimMid, spec.trimDark),
                startX = cx - 38f,
                endX = cx + 38f
            ),
            topLeft = Offset(cx - 38f, 187f),
            size = Size(76f, 18f)
        )
        // Subtle recessed socket shadow under the porcelain stem
        drawOval(
            color = Color(0x48140C04),
            topLeft = Offset(cx - 30f, 189f),
            size = Size(60f, 13f)
        )

        // =====================================================================
        // Layer 2: Graceful Tapered Teardrop-Chalice Body & Pearlescent Enamel
        // =====================================================================
        val bodyPath = Path().apply {
            // Start at left side of stem seating on pedestal
            moveTo(cx - 25f, 195f)
            // Taper gracefully inward along waist then flare smoothly into full royal crown
            cubicTo(
                cx - 17f, 174f,
                cx - 30f, 152f,
                cx - 52f, 128f
            )
            cubicTo(
                cx - 72f, 106f,
                cx - 70f, 52f,
                cx - 42f, 30f
            )
            cubicTo(
                cx - 18f, 12f,
                cx + 18f, 12f,
                cx + 42f, 30f
            )
            cubicTo(
                cx + 70f, 52f,
                cx + 72f, 106f,
                cx + 52f, 128f
            )
            cubicTo(
                cx + 30f, 152f,
                cx + 17f, 174f,
                cx + 25f, 195f
            )
            // Soft curved base contour meeting the metallic collar
            cubicTo(
                cx + 12f, 201f,
                cx - 12f, 201f,
                cx - 25f, 195f
            )
            close()
        }

        // Pearlescent porcelain-ivory enamel fill (#FFFFFF top-left -> #F2EFE9 mid -> #C8C2B8 bottom-right)
        drawPath(
            path = bodyPath,
            brush = Brush.linearGradient(
                colorStops = arrayOf(
                    0.00f to Color(0xFFFFFFFF),
                    0.46f to Color(0xFFF2EFE9),
                    0.82f to Color(0xFFDAD4CA),
                    1.00f to Color(0xFFC8C2B8)
                ),
                start = Offset(cx - 58f, 22f),
                end = Offset(cx + 62f, 198f)
            )
        )
        // Soft sculpted internal volume shading + reflected porcelain cheek rim light
        clipPath(bodyPath) {
            // Subtle warm bounce glow on right cheek
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x88FFFFFF), Color.Transparent),
                    center = Offset(cx + 46f, 122f),
                    radius = 48f
                ),
                radius = 48f,
                center = Offset(cx + 46f, 122f)
            )
            // Subtle sculptural shading under stem neck
            drawOval(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color(0x28544A3D)),
                    startY = 148f,
                    endY = 200f
                ),
                topLeft = Offset(cx - 40f, 148f),
                size = Size(80f, 56f)
            )
            // Crisp specular shoulder highlight on left stem curve
            drawLine(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color(0xB8FFFFFF), Color.Transparent),
                    startY = 136f,
                    endY = 190f
                ),
                start = Offset(cx - 26f, 140f),
                end = Offset(cx - 16f, 188f),
                strokeWidth = 5.5f,
                cap = StrokeCap.Round
            )
        }
        // Thin brushed metallic outer hairline rim (ZERO harsh dark black border!)
        drawPath(
            path = bodyPath,
            brush = Brush.linearGradient(
                colors = listOf(
                    spec.trimBright.copy(alpha = 0.92f),
                    spec.trimMid.copy(alpha = 0.95f),
                    spec.trimDark.copy(alpha = 0.85f)
                ),
                start = Offset(cx - 64f, 20f),
                end = Offset(cx + 64f, 196f)
            ),
            style = Stroke(width = 3.6f, join = StrokeJoin.Round)
        )

        // =====================================================================
        // Layer 3: Recessed Circular Metallic Bezel Well
        // =====================================================================
        val gemCenter = Offset(cx, 92f)
        val bezelOuterR = 50.5f
        val gemR = 43.5f

        // Raised metallic bezel flange
        drawCircle(
            brush = Brush.linearGradient(
                colorStops = arrayOf(
                    0.00f to spec.trimDark,
                    0.32f to spec.trimBright,
                    0.68f to spec.trimMid,
                    1.00f to spec.trimDark
                ),
                start = Offset(gemCenter.x - bezelOuterR, gemCenter.y - bezelOuterR),
                end = Offset(gemCenter.x + bezelOuterR, gemCenter.y + bezelOuterR)
            ),
            radius = bezelOuterR,
            center = gemCenter
        )
        // Engraved inner well depth: top inner shadow + bright lower inner catch-light
        drawCircle(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0x55000000), Color(0x18000000), Color(0xCCFFFFFF)),
                startY = gemCenter.y - gemR - 4f,
                endY = gemCenter.y + gemR + 4f
            ),
            radius = gemR + 3.2f,
            center = gemCenter
        )

        // =====================================================================
        // Layer 4: Deep Translucent Cabochon Jewel Core + Subsurface Caustic Glow
        // =====================================================================
        val gemClipPath = Path().apply {
            addOval(Rect(center = gemCenter, radius = gemR))
        }
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.00f to spec.highlight,
                    0.30f to spec.mid,
                    0.78f to spec.deep,
                    1.00f to Color(0xFF0A0608).copy(alpha = 0.92f)
                ),
                center = Offset(gemCenter.x - gemR * 0.24f, gemCenter.y - gemR * 0.24f),
                radius = gemR * 1.28f
            ),
            radius = gemR,
            center = gemCenter
        )

        clipPath(gemClipPath) {
            // Luminous subsurface caustic glow refracting along the lower-right interior of the gem
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.00f to spec.subsurfaceGlow.copy(alpha = 0.88f),
                        0.52f to spec.subsurfaceGlow.copy(alpha = 0.36f),
                        1.00f to Color.Transparent
                    ),
                    center = Offset(gemCenter.x + gemR * 0.34f, gemCenter.y + gemR * 0.44f),
                    radius = gemR * 0.82f
                ),
                radius = gemR * 0.82f,
                center = Offset(gemCenter.x + gemR * 0.34f, gemCenter.y + gemR * 0.44f)
            )
            // Crisp lower-right caustic crescent arc inside the cabochon rim
            drawArc(
                color = spec.subsurfaceGlow.copy(alpha = 0.72f),
                startAngle = 18f,
                sweepAngle = 76f,
                useCenter = false,
                topLeft = Offset(gemCenter.x - gemR * 0.84f, gemCenter.y - gemR * 0.84f),
                size = Size(gemR * 1.68f, gemR * 1.68f),
                style = Stroke(width = 7.5f, cap = StrokeCap.Round)
            )
            // Deep top-left interior rim shadow for cabochon thickness
            drawArc(
                color = Color(0x55000000),
                startAngle = 195f,
                sweepAngle = 95f,
                useCenter = false,
                topLeft = Offset(gemCenter.x - gemR * 0.96f, gemCenter.y - gemR * 0.96f),
                size = Size(gemR * 1.92f, gemR * 1.92f),
                style = Stroke(width = 6.0f, cap = StrokeCap.Round)
            )

            // =================================================================
            // Layer 5: Subtle Translucent 4-Point Diamond/Star Micro-Emblem
            // =================================================================
            val emblemPath = buildFourPointDiamondPath(
                centerX = gemCenter.x,
                centerY = gemCenter.y,
                outerR = 20f,
                innerR = 6.2f
            )
            drawPath(
                path = emblemPath,
                color = Color.White.copy(alpha = 0.22f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.20f),
                radius = 5.0f,
                center = gemCenter
            )

            // =================================================================
            // Layer 6: Dual Curved Glass Specular Highlights
            // =================================================================
            // Primary crisp curved crescent highlight along upper-left edge of jewel
            drawArc(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xE6FFFFFF), Color(0x55FFFFFF), Color.Transparent),
                    start = Offset(gemCenter.x - gemR * 0.82f, gemCenter.y - gemR * 0.82f),
                    end = Offset(gemCenter.x + gemR * 0.15f, gemCenter.y - gemR * 0.05f)
                ),
                startAngle = 198f,
                sweepAngle = 74f,
                useCenter = false,
                topLeft = Offset(gemCenter.x - gemR * 0.78f, gemCenter.y - gemR * 0.78f),
                size = Size(gemR * 1.56f, gemR * 1.56f),
                style = Stroke(width = 9.5f, cap = StrokeCap.Round)
            )
            // Secondary sharp pinpoint specular dot near top-left crown
            drawCircle(
                color = Color(0xFFFFFFFF),
                radius = 6.4f,
                center = Offset(gemCenter.x - 18.5f, gemCenter.y - 21.0f)
            )
            // Tiny companion glint dot
            drawCircle(
                color = Color(0xCCFFFFFF),
                radius = 2.8f,
                center = Offset(gemCenter.x - 7.5f, gemCenter.y - 27.5f)
            )
        }

        // Crisp inner hairline catch-light along bottom edge of bezel
        drawArc(
            color = Color(0xCCFFFFFF),
            startAngle = 22f,
            sweepAngle = 92f,
            useCenter = false,
            topLeft = Offset(gemCenter.x - gemR - 1.2f, gemCenter.y - gemR - 1.2f),
            size = Size((gemR + 1.2f) * 2f, (gemR + 1.2f) * 2f),
            style = Stroke(width = 2.2f, cap = StrokeCap.Round)
        )
    }

    private fun buildFourPointDiamondPath(
        centerX: Float,
        centerY: Float,
        outerR: Float,
        innerR: Float
    ): Path {
        val path = Path()
        for (i in 0 until 8) {
            val r = if (i % 2 == 0) outerR else innerR
            val angle = (i * PI / 4.0) - PI / 2.0
            val x = centerX + (r * cos(angle)).toFloat()
            val y = centerY + (r * sin(angle)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }
}

/**
 * 2.5D Standing Royal Pawn composable for `LudoBoardTheme.CLASSIC_ARENA`:
 * - Decoupled tile-floor ambient shadow that shrinks (`1.0f -> 0.62f`) and softens (`0.42f -> 0.16f`) during hops.
 * - Sleek rotating broken-arc champagne-gold floor halo on selectable turns.
 * - Downsampled 3x supersampled 192x240 sprite anchored by its pedestal bottom with ~20% 2.5D crown rise,
 *   buoyant `-3.5.dp` hover lift, periodic diagonal jewel sheen sweep, and seamless graphicsLayer integration
 *   with the 3-stage cut animation (hit-flash, stomp squash-and-pop, and 720-deg tumbling retreat).
 */
@Composable
internal fun ClassicArenaPawnPiece(
    seat: Int,
    isSelectable: Boolean,
    cellPx: Float,
    scale: Float,
    liftPx: Float,
    liftFraction: Float,
    hopTiltDeg: Float,
    rotationZ: Float,
    squashX: Float,
    squashY: Float,
    hitFlashAlpha: Float,
    isAnimating: Boolean,
    pulseProgress: androidx.compose.runtime.State<Float>,
    ringRotationDeg: androidx.compose.runtime.State<Float>,
    shimmerProgress: androidx.compose.runtime.State<Float>,
    hoverBobMaxPx: Float,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
    shadowScaleMult: Float = 1f,
    scaleProvider: (() -> Float)? = null,
    liftPxProvider: (() -> Float)? = null,
    liftFractionProvider: (() -> Float)? = null,
    hopTiltDegProvider: (() -> Float)? = null,
    squashXProvider: (() -> Float)? = null,
    squashYProvider: (() -> Float)? = null,
    alphaProvider: (() -> Float)? = null,
    shadowScaleMultProvider: (() -> Float)? = null
) {
    val sprite = remember(seat) { ClassicArenaPawnSpriteCache.getSprite(seat) }
    fun currentScale() = scaleProvider?.invoke() ?: scale
    fun currentLiftPx() = liftPxProvider?.invoke() ?: liftPx
    fun currentLiftFraction() = liftFractionProvider?.invoke() ?: liftFraction
    fun currentHopTiltDeg() = hopTiltDegProvider?.invoke() ?: hopTiltDeg
    fun currentSquashX() = squashXProvider?.invoke() ?: squashX
    fun currentSquashY() = squashYProvider?.invoke() ?: squashY
    fun currentAlpha() = alphaProvider?.invoke() ?: alpha
    fun currentShadowScaleMult() = shadowScaleMultProvider?.invoke() ?: shadowScaleMult
    fun hoverBobPx() = if (isSelectable && !isAnimating) hoverBobMaxPx * (0.42f + 0.58f * pulseProgress.value) else 0f
    fun totalLiftPx() = currentLiftPx() + hoverBobPx()
    fun effectiveLiftFraction() = (currentLiftFraction() + if (isSelectable && !isAnimating) 0.14f * pulseProgress.value else 0f)
        .coerceIn(0f, 1f)

    Box(modifier = modifier) {
        // 1. Tile-Floor Layer (Unrotated): Rotating champagne-gold broken-arc halo + decoupled contact shadow
        Canvas(modifier = Modifier.fillMaxSize()) {
            val s = currentScale()
            val a = currentAlpha()
            val sMult = currentShadowScaleMult()
            val center = Offset(size.width / 2f, size.height / 2f)
            val floorY = center.y + cellPx * 0.22f * s

            if (isSelectable) {
                val champagneGold = Color(0xFFE9C36B)
                val brightGold = Color(0xFFFFF3C4)
                val haloR = cellPx * (0.46f + 0.04f * pulseProgress.value) * s.coerceAtLeast(0.84f)
                val ovalW = haloR * 2.08f
                val ovalH = haloR * 1.16f
                val arcTopLeft = Offset(center.x - ovalW / 2f, floorY - ovalH / 2f)
                val arcSize = Size(ovalW, ovalH)

                // Soft luminous floor pool beneath pedestal
                drawOval(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            champagneGold.copy(alpha = 0.26f + 0.08f * pulseProgress.value),
                            Color.Transparent
                        ),
                        center = Offset(center.x, floorY),
                        radius = haloR * 1.15f
                    ),
                    topLeft = Offset(center.x - haloR * 1.15f, floorY - haloR * 0.65f),
                    size = Size(haloR * 2.30f, haloR * 1.30f)
                )

                // 3 rotating broken champagne-gold arcs on the floor plane
                val strokeW = (cellPx * 0.075f).coerceAtLeast(1.8f)
                for (arcIdx in 0 until 3) {
                    val startAngle = ringRotationDeg.value + arcIdx * 120f
                    drawArc(
                        color = if (arcIdx == 0) brightGold else champagneGold,
                        startAngle = startAngle,
                        sweepAngle = 74f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                }
            }

            // Decoupled Ground Contact Shadow: tightens 20% at contact & softens when lifted
            val shadowScale = (1.0f - 0.38f * effectiveLiftFraction()).coerceIn(0.62f, 1f) * sMult
            val shadowAlpha = ((0.42f - 0.26f * effectiveLiftFraction()).coerceIn(0.16f, 0.42f)) * a
            val shadowRx = cellPx * 0.36f * s * shadowScale
            val shadowRy = cellPx * 0.145f * s * shadowScale
            val shadowCenter = Offset(center.x, floorY + cellPx * 0.03f)

            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = shadowAlpha),
                        Color.Black.copy(alpha = shadowAlpha * 0.42f),
                        Color.Transparent
                    ),
                    center = shadowCenter,
                    radius = shadowRx.coerceAtLeast(1f)
                ),
                topLeft = Offset(shadowCenter.x - shadowRx, shadowCenter.y - shadowRy),
                size = Size(shadowRx * 2f, shadowRy * 2f)
            )
        }

        // 2. Elevated 2.5D Standing Sprite Layer (GPU graphicsLayer for lift, hop tilt, 720-deg tumble & squash/pop)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = -totalLiftPx()
                    this.rotationZ = rotationZ + currentHopTiltDeg()
                    this.scaleX = currentSquashX()
                    this.scaleY = currentSquashY()
                    this.alpha = currentAlpha()
                }
        ) {
            val s = currentScale()
            val center = Offset(size.width / 2f, size.height / 2f)
            val spriteW = (cellPx * 1.12f * s).roundToInt().coerceAtLeast(14)
            val spriteH = (cellPx * 1.40f * s).roundToInt().coerceAtLeast(18)

            // Anchor pedestal bottom cleanly at tile floor so crown rises ~28% above upper tile edge
            val floorY = center.y + cellPx * 0.25f * s
            val dstLeft = (center.x - spriteW / 2f).roundToInt()
            val dstTop = (floorY - spriteH * 0.94f).roundToInt()

            drawImage(
                image = sprite,
                dstOffset = IntOffset(dstLeft, dstTop),
                dstSize = IntSize(spriteW, spriteH),
                filterQuality = FilterQuality.High
            )

            // Subtle periodic diagonal specular sheen sweep clipped cleanly to the jewel head when selectable
            if (isSelectable && !isAnimating && shimmerProgress.value in 0f..0.48f) {
                val sweepT = (shimmerProgress.value / 0.48f).coerceIn(0f, 1f) // glides across in first ~860ms of 1.8s cycle
                val jewelCx = dstLeft + spriteW * ClassicArenaPawnSpriteCache.JEWEL_CENTER_X_NORM
                val jewelCy = dstTop + spriteH * ClassicArenaPawnSpriteCache.JEWEL_CENTER_Y_NORM
                val jewelR = spriteW * ClassicArenaPawnSpriteCache.JEWEL_RADIUS_X_NORM
                val clipCircle = Path().apply {
                    addOval(Rect(center = Offset(jewelCx, jewelCy), radius = jewelR))
                }
                val bandOffset = (sweepT * 2.6f - 1.3f) * jewelR
                val bandStart = Offset(jewelCx + bandOffset - jewelR * 0.55f, jewelCy - jewelR * 0.55f)
                val bandEnd = Offset(jewelCx + bandOffset + jewelR * 0.55f, jewelCy + jewelR * 0.55f)
                clipPath(clipCircle) {
                    drawCircle(
                        brush = Brush.linearGradient(
                            colorStops = arrayOf(
                                0.00f to Color.Transparent,
                                0.42f to Color.White.copy(alpha = 0.0f),
                                0.50f to Color.White.copy(alpha = 0.45f),
                                0.58f to Color.White.copy(alpha = 0.0f),
                                1.00f to Color.Transparent
                            ),
                            start = bandStart,
                            end = bandEnd
                        ),
                        radius = jewelR,
                        center = Offset(jewelCx, jewelCy)
                    )
                }
            }

            // Stage C capture hit-flash overlay clipped cleanly over the jewel head & upper silhouette
            if (hitFlashAlpha > 0.01f) {
                val jewelCx = dstLeft + spriteW * ClassicArenaPawnSpriteCache.JEWEL_CENTER_X_NORM
                val jewelCy = dstTop + spriteH * ClassicArenaPawnSpriteCache.JEWEL_CENTER_Y_NORM
                val headR = spriteW * 0.34f
                drawCircle(
                    color = Color(0xFFFF3B4E).copy(alpha = 0.52f * hitFlashAlpha),
                    radius = headR * 1.18f,
                    center = Offset(jewelCx, jewelCy)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.84f * hitFlashAlpha),
                    radius = headR * 0.86f,
                    center = Offset(jewelCx, jewelCy)
                )
            }
        }
    }
}
