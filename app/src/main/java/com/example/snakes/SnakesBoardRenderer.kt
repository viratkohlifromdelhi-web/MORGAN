package com.example.snakes

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private data class SnakesBoardPalette(
    val tileA: Color,
    val tileB: Color,
    val tileAccentStart: Color,
    val tileAccentCrown: Color,
    val gridHairline: Color,
    val numberColor: Color,
    val numberOnAccent: Color,
    val chevronColor: Color,
    val ladderShadow: Color,
    val ladderRailDark: Color,
    val ladderRailMid: Color,
    val ladderRailHighlight: Color,
    val ladderRungColor: Color,
    val crownGoldBright: Color,
    val crownGoldDeep: Color,
    val frameOuter: Color,
    val frameInnerBorder: Color
)

private data class SnakeJewelPalette(
    val bodyLight: Color,
    val bodyDark: Color,
    val outlineColor: Color,
    val dorsalPattern: Color,
    val specularTint: Color,
    val eyeIris: Color
)

/**
 * Shared board geometry & cubic Bézier curve math used by BOTH the static offscreen board renderer
 * and the live animated pawn path evaluator so climbing pawns stay locked on ladder rails and
 * sliding pawns glide down the exact cubic Bézier S-curve spine of each serpent.
 */
object SnakesBoardGeometry {
    private data class CubicSnakeCurve(
        val p0: Offset,
        val p1: Offset,
        val p2: Offset,
        val p3: Offset
    )

    /** Exact center pixel coordinate of square `1..100` inside a square canvas of `boardSizePx`. */
    fun squareCenterPx(square: Int, boardSizePx: Float): Offset {
        val cell = boardSizePx / 10f
        val (row, col) = squareToGridCell(square)
        return Offset(
            x = (col + 0.5f) * cell,
            y = (row + 0.5f) * cell
        )
    }

    /**
     * Deterministic diagonal-corner slot layout when 2+ pawns share a tile.
     * Keeps the top-left square number unobstructed and gives every pawn generous breathing room.
     * Returns `(offsetFromTileCenter, scaleFactor)`.
     */
    fun pawnSlotLayout(index: Int, count: Int, cellSizePx: Float): Pair<Offset, Float> = when {
        count <= 1 -> Offset.Zero to 1.0f
        count == 2 -> {
            // Diagonal corners: bottom-left & top-right (never covers top-left tile number!)
            val slot = if (index == 0) {
                Offset(-cellSizePx * 0.21f, cellSizePx * 0.17f)
            } else {
                Offset(cellSizePx * 0.21f, -cellSizePx * 0.13f)
            }
            slot to 0.78f
        }
        count == 3 -> {
            val slot = when (index) {
                0 -> Offset(-cellSizePx * 0.21f, cellSizePx * 0.19f)
                1 -> Offset(cellSizePx * 0.21f, cellSizePx * 0.19f)
                else -> Offset(cellSizePx * 0.19f, -cellSizePx * 0.16f)
            }
            slot to 0.71f
        }
        else -> {
            val slot = when (index % 4) {
                0 -> Offset(-cellSizePx * 0.21f, cellSizePx * 0.19f)
                1 -> Offset(cellSizePx * 0.21f, cellSizePx * 0.19f)
                2 -> Offset(cellSizePx * 0.21f, -cellSizePx * 0.15f)
                else -> Offset(-cellSizePx * 0.18f, -cellSizePx * 0.15f)
            }
            slot to 0.66f
        }
    }

    /** Exact point along ladder centerline from `startSq` (`t = 0f`) to `endSq` (`t = 1f`). */
    fun evaluateLadderPoint(
        startSq: Int,
        endSq: Int,
        t: Float,
        boardSizePx: Float
    ): Offset {
        val clampedT = t.coerceIn(0f, 1f)
        val a = squareCenterPx(startSq, boardSizePx)
        val b = squareCenterPx(endSq, boardSizePx)
        return Offset(
            x = a.x + (b.x - a.x) * clampedT,
            y = a.y + (b.y - a.y) * clampedT
        )
    }

    private fun buildCubicCurve(headSq: Int, tailSq: Int, boardSizePx: Float): CubicSnakeCurve {
        val head = squareCenterPx(headSq, boardSizePx)
        val tail = squareCenterPx(tailSq, boardSizePx)
        val dx = tail.x - head.x
        val dy = tail.y - head.y
        val length = hypot(dx, dy).coerceAtLeast(1f)

        // Unit perpendicular vector
        val nx = -dy / length
        val ny = dx / length

        val cell = boardSizePx / 10f
        val sign = if ((headSq + tailSq) % 2 == 0) 1f else -1f
        // Graceful S-curve amplitude scaled to segment length so serpents never tangle across lanes
        val amp = (cell * 0.85f).coerceAtMost(length * 0.28f).coerceAtLeast(cell * 0.42f)

        val cp1 = Offset(
            x = head.x + dx * 0.30f + nx * amp * sign,
            y = head.y + dy * 0.30f + ny * amp * sign
        )
        val cp2 = Offset(
            x = head.x + dx * 0.72f - nx * amp * sign * 0.92f,
            y = head.y + dy * 0.72f - ny * amp * sign * 0.92f
        )
        return CubicSnakeCurve(p0 = head, p1 = cp1, p2 = cp2, p3 = tail)
    }

    /**
     * Exact cubic Bézier S-curve point for serpent `(headSq -> tailSq)`.
     * `t = 0f` is the serpent's head center, `t = 1f` is the pointed whip tail tip.
     */
    fun evaluateSnakePoint(
        headSq: Int,
        tailSq: Int,
        t: Float,
        boardSizePx: Float
    ): Offset {
        val u = t.coerceIn(0f, 1f)
        val inv = 1f - u
        val c = buildCubicCurve(headSq, tailSq, boardSizePx)
        val b0 = inv * inv * inv
        val b1 = 3f * inv * inv * u
        val b2 = 3f * inv * u * u
        val b3 = u * u * u
        return Offset(
            x = b0 * c.p0.x + b1 * c.p1.x + b2 * c.p2.x + b3 * c.p3.x,
            y = b0 * c.p0.y + b1 * c.p1.y + b2 * c.p2.y + b3 * c.p3.y
        )
    }

    /**
     * Unit normal vector perpendicular to the serpent's cubic Bézier tangent at parameter `t`.
     */
    fun evaluateSnakeNormal(
        headSq: Int,
        tailSq: Int,
        t: Float,
        boardSizePx: Float
    ): Offset {
        val u = t.coerceIn(0f, 1f)
        val inv = 1f - u
        val c = buildCubicCurve(headSq, tailSq, boardSizePx)
        val tx = 3f * inv * inv * (c.p1.x - c.p0.x) +
            6f * inv * u * (c.p2.x - c.p1.x) +
            3f * u * u * (c.p3.x - c.p2.x)
        val ty = 3f * inv * inv * (c.p1.y - c.p0.y) +
            6f * inv * u * (c.p2.y - c.p1.y) +
            3f * u * u * (c.p3.y - c.p2.y)
        val len = hypot(tx, ty).coerceAtLeast(1e-4f)
        return Offset(-ty / len, tx / len)
    }

    /**
     * Samples `samples + 1` points along the shared cubic Bézier serpent spine.
     */
    fun buildSnakeCurvePoints(
        headSq: Int,
        tailSq: Int,
        boardSizePx: Float,
        samples: Int = 48
    ): List<Offset> {
        val safeSamples = samples.coerceAtLeast(12)
        return List(safeSamples + 1) { i ->
            evaluateSnakePoint(headSq, tailSq, i.toFloat() / safeSamples.toFloat(), boardSizePx)
        }
    }
}

/**
 * Supersampled 2.5D sculpted royal pawn cache keyed strictly to [SnakesSeat] so every player's
 * board pawn matches their exact seat color (`RUBY`, `SAPPHIRE`, `AMBER`, `EMERALD`) with zero
 * Ludo seat-color mismatches.
 */
object SnakesPawnSpriteCache {
    private val cache = ConcurrentHashMap<SnakesSeat, ImageBitmap>()

    fun getSprite(seat: SnakesSeat): ImageBitmap = cache.getOrPut(seat) {
        renderSculptedPawn(seat)
    }

    private fun renderSculptedPawn(seat: SnakesSeat): ImageBitmap {
        val w = 240
        val h = 300
        val bitmap = ImageBitmap(width = w, height = h, config = ImageBitmapConfig.Argb8888)
        val canvas = ComposeCanvas(bitmap)
        val drawScope = CanvasDrawScope()

        val base = seat.accentColor
        val deep = seat.darkTint
        val bright = lerp(base, Color.White, 0.44f)
        val rimGold = Color(0xFFF3D58D)
        val rimGoldDeep = Color(0xFF9C7228)

        drawScope.draw(
            density = Density(1f, 1f),
            layoutDirection = LayoutDirection.Ltr,
            canvas = canvas,
            size = Size(w.toFloat(), h.toFloat())
        ) {
            val cx = w * 0.50f
            val baseY = h * 0.855f

            // 1. Soft elliptical grounded contact shadow
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x6E000000), Color(0x28000000), Color.Transparent),
                    center = Offset(cx, baseY + 12f),
                    radius = w * 0.36f
                ),
                topLeft = Offset(cx - w * 0.36f, baseY - 10f),
                size = Size(w * 0.72f, 44f)
            )

            // 2. Lower metallic gold plinth ring (creates crisp separation on both dark & light boards)
            drawOval(
                brush = Brush.horizontalGradient(
                    colors = listOf(rimGoldDeep, rimGold, Color(0xFFFFF2C6), rimGoldDeep),
                    startX = cx - w * 0.30f,
                    endX = cx + w * 0.30f
                ),
                topLeft = Offset(cx - w * 0.30f, baseY - 22f),
                size = Size(w * 0.60f, 38f)
            )
            drawOval(
                color = Color(0x66000000),
                topLeft = Offset(cx - w * 0.30f, baseY - 22f),
                size = Size(w * 0.60f, 38f),
                style = Stroke(width = 3f)
            )

            // 3. Sculpted colored pedestal disc
            drawOval(
                brush = Brush.horizontalGradient(
                    colors = listOf(deep, base, bright, base, deep),
                    startX = cx - w * 0.27f,
                    endX = cx + w * 0.27f
                ),
                topLeft = Offset(cx - w * 0.27f, baseY - 30f),
                size = Size(w * 0.54f, 34f)
            )

            // 4. Tapered hourglass royal pawn stem (smoothly narrows to neck collar)
            val neckY = h * 0.44f
            val stemPath = Path().apply {
                moveTo(cx - w * 0.22f, baseY - 14f)
                cubicTo(
                    cx - w * 0.20f, h * 0.68f,
                    cx - w * 0.11f, h * 0.55f,
                    cx - w * 0.095f, neckY
                )
                lineTo(cx + w * 0.095f, neckY)
                cubicTo(
                    cx + w * 0.11f, h * 0.55f,
                    cx + w * 0.20f, h * 0.68f,
                    cx + w * 0.22f, baseY - 14f
                )
                quadraticTo(cx, baseY + 2f, cx - w * 0.22f, baseY - 14f)
                close()
            }
            drawPath(
                path = stemPath,
                brush = Brush.horizontalGradient(
                    colorStops = arrayOf(
                        0.00f to deep,
                        0.28f to bright,
                        0.55f to base,
                        0.85f to deep,
                        1.00f to Color(0xFF1A110C)
                    ),
                    startX = cx - w * 0.23f,
                    endX = cx + w * 0.23f
                )
            )
            drawPath(
                path = stemPath,
                color = Color(0x55120C09),
                style = Stroke(width = 3f, join = StrokeJoin.Round)
            )

            // Specular highlight ribbon along left contour of stem
            val sheenPath = Path().apply {
                moveTo(cx - w * 0.13f, baseY - 22f)
                quadraticTo(cx - w * 0.08f, h * 0.62f, cx - w * 0.055f, neckY + 8f)
            }
            drawPath(
                path = sheenPath,
                color = Color.White.copy(alpha = 0.36f),
                style = Stroke(width = 7f, cap = StrokeCap.Round)
            )

            // 5. Champagne-gold neck collar ring
            drawOval(
                brush = Brush.horizontalGradient(
                    colors = listOf(rimGoldDeep, Color(0xFFFFF0C2), rimGold, rimGoldDeep),
                    startX = cx - w * 0.145f,
                    endX = cx + w * 0.145f
                ),
                topLeft = Offset(cx - w * 0.145f, neckY - 10f),
                size = Size(w * 0.29f, 22f)
            )
            drawOval(
                color = Color(0x55221408),
                topLeft = Offset(cx - w * 0.145f, neckY - 10f),
                size = Size(w * 0.29f, 22f),
                style = Stroke(width = 2.4f)
            )

            // 6. Sculpted spherical jewel crown head
            val headCenter = Offset(cx, h * 0.285f)
            val headRadius = w * 0.215f
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.00f to Color.White.copy(alpha = 0.92f),
                        0.22f to bright,
                        0.58f to base,
                        0.90f to deep,
                        1.00f to lerp(deep, Color.Black, 0.35f)
                    ),
                    center = Offset(headCenter.x - headRadius * 0.34f, headCenter.y - headRadius * 0.34f),
                    radius = headRadius * 1.42f
                ),
                radius = headRadius,
                center = headCenter
            )
            // Subtle warm rim stroke around crown head
            drawCircle(
                color = rimGold.copy(alpha = 0.55f),
                radius = headRadius,
                center = headCenter,
                style = Stroke(width = 3.2f)
            )
            // Crisp jewel-core specular glint
            drawOval(
                color = Color.White.copy(alpha = 0.72f),
                topLeft = Offset(headCenter.x - headRadius * 0.56f, headCenter.y - headRadius * 0.62f),
                size = Size(headRadius * 0.44f, headRadius * 0.28f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.45f),
                radius = headRadius * 0.10f,
                center = Offset(headCenter.x - headRadius * 0.12f, headCenter.y - headRadius * 0.28f)
            )
        }
        return bitmap
    }
}

/**
 * Offscreen `ImageBitmap` board cache keyed by `(boardSizePx, theme)` so the 10×10 grid,
 * tabular numbers, wayfinding chevrons, Crown 100 emblem, chamfered wooden/brass ladders,
 * and sculpted tapered serpents render ONCE per layout/theme change — guaranteeing locked 60fps animation.
 */
object SnakesBoardCache {
    private data class CacheKey(val sizePx: Int, val theme: SnakesBoardTheme)

    private val cache = ConcurrentHashMap<CacheKey, ImageBitmap>()

    fun getOrRender(sizePx: Int, theme: SnakesBoardTheme): ImageBitmap {
        val safeSize = sizePx.coerceIn(240, 1800)
        val key = CacheKey(safeSize, theme)
        return cache.getOrPut(key) {
            if (cache.size > 6) {
                cache.clear()
            }
            renderStaticBoard(safeSize, theme)
        }
    }

    private fun paletteFor(theme: SnakesBoardTheme): SnakesBoardPalette = when (theme) {
        SnakesBoardTheme.CLASSIC_HERITAGE -> SnakesBoardPalette(
            tileA = Color(0xFFF7EEDB),
            tileB = Color(0xFFEAD7B7),
            tileAccentStart = Color(0xFFD5EEDB),
            tileAccentCrown = Color(0xFFFFE7A0),
            gridHairline = Color(0x285B4326),
            numberColor = Color(0xFF4F3B24),
            numberOnAccent = Color(0xFF2B2114),
            chevronColor = Color(0x456E5233),
            ladderShadow = Color(0x3D2A1908),
            ladderRailDark = Color(0xFF6B3F1D),
            ladderRailMid = Color(0xFFA96A34),
            ladderRailHighlight = Color(0xFFE4B06E),
            ladderRungColor = Color(0xFFC78446),
            crownGoldBright = Color(0xFFFFD864),
            crownGoldDeep = Color(0xFFC58A16),
            frameOuter = Color(0xFF5A371E),
            frameInnerBorder = Color(0x66D6A65B)
        )
        SnakesBoardTheme.ESPRESSO_ROYAL -> SnakesBoardPalette(
            tileA = Color(0xFF281F1A),
            tileB = Color(0xFF342822),
            tileAccentStart = Color(0xFF23372C),
            tileAccentCrown = Color(0xFF4A371A),
            gridHairline = Color(0x28E6C386),
            numberColor = Color(0xFFCDB9A3),
            numberOnAccent = Color(0xFFFFE5A0),
            chevronColor = Color(0x48E6C386),
            ladderShadow = Color(0x66070504),
            ladderRailDark = Color(0xFF7D5521),
            ladderRailMid = Color(0xFFD6A44E),
            ladderRailHighlight = Color(0xFFFFE7A8),
            ladderRungColor = Color(0xFFE7BA64),
            crownGoldBright = Color(0xFFFFE07A),
            crownGoldDeep = Color(0xFFB57B1B),
            frameOuter = Color(0xFF1A1411),
            frameInnerBorder = Color(0x70E6B655)
        )
        SnakesBoardTheme.VIPERS_DEN -> SnakesBoardPalette(
            tileA = Color(0xFF131C1B),
            tileB = Color(0xFF1B2826),
            tileAccentStart = Color(0xFF18362B),
            tileAccentCrown = Color(0xFF3E3118),
            gridHairline = Color(0x2856D8A4),
            numberColor = Color(0xFF9AC2B5),
            numberOnAccent = Color(0xFFFFE599),
            chevronColor = Color(0x4A34D399),
            ladderShadow = Color(0x70040908),
            ladderRailDark = Color(0xFF36534D),
            ladderRailMid = Color(0xFF73B59F),
            ladderRailHighlight = Color(0xFFC9F7E4),
            ladderRungColor = Color(0xFF9CDAC3),
            crownGoldBright = Color(0xFFFFDF73),
            crownGoldDeep = Color(0xFFC4861C),
            frameOuter = Color(0xFF0C1211),
            frameInnerBorder = Color(0x6634D399)
        )
    }

    /**
     * Sophisticated jewel & earth serpent gradients (zero neon worms, zero white polka dots).
     */
    private fun snakePalettes(): List<SnakeJewelPalette> = listOf(
        // 1. Deep Forest Emerald
        SnakeJewelPalette(
            bodyLight = Color(0xFF1F7A54),
            bodyDark = Color(0xFF0F3D2A),
            outlineColor = Color(0xFF082418),
            dorsalPattern = Color(0xFF9AE6C2),
            specularTint = Color(0xFFC8F7DF),
            eyeIris = Color(0xFFF6C654)
        ),
        // 2. Burnished Crimson
        SnakeJewelPalette(
            bodyLight = Color(0xFFB8383B),
            bodyDark = Color(0xFF63181A),
            outlineColor = Color(0xFF3C0C0E),
            dorsalPattern = Color(0xFFF2B89B),
            specularTint = Color(0xFFFFD8C8),
            eyeIris = Color(0xFFFFDA6B)
        ),
        // 3. Warm Ochre Gold
        SnakeJewelPalette(
            bodyLight = Color(0xFFC98A2E),
            bodyDark = Color(0xFF6E460F),
            outlineColor = Color(0xFF3E2606),
            dorsalPattern = Color(0xFFFBE4AE),
            specularTint = Color(0xFFFFF1CE),
            eyeIris = Color(0xFFFFE27A)
        ),
        // 4. Royal Indigo-Teal
        SnakeJewelPalette(
            bodyLight = Color(0xFF2B6B7F),
            bodyDark = Color(0xFF143642),
            outlineColor = Color(0xFF0A1E26),
            dorsalPattern = Color(0xFFA2D6E6),
            specularTint = Color(0xFFD6F1FA),
            eyeIris = Color(0xFFF6C654)
        )
    )

    private fun renderStaticBoard(sizePx: Int, theme: SnakesBoardTheme): ImageBitmap {
        val bitmap = ImageBitmap(
            width = sizePx,
            height = sizePx,
            config = ImageBitmapConfig.Argb8888
        )
        val canvas = ComposeCanvas(bitmap)
        val drawScope = CanvasDrawScope()
        val palette = paletteFor(theme)
        val preset = SnakesBoardPresets.forTheme(theme)
        val palettes = snakePalettes()

        drawScope.draw(
            density = Density(1f, 1f),
            layoutDirection = LayoutDirection.Ltr,
            canvas = canvas,
            size = Size(sizePx.toFloat(), sizePx.toFloat())
        ) {
            val boardF = sizePx.toFloat()
            val cell = boardF / 10f

            // 1. 10x10 Checkerboard Grid + Special Start/Crown Tiles + Wayfinding Chevrons
            drawCheckerboardAndNumbers(boardF, cell, palette)

            // 2. Chamfered Wooden / Champagne-Gold Ladders (drawn beneath serpents)
            preset.ladders.forEach { (startSq, endSq) ->
                drawIllustratedLadder(startSq, endSq, boardF, cell, palette)
            }

            // 3. Sculpted Tapered Cubic-Bézier Serpents
            preset.snakes.entries.forEachIndexed { idx, (headSq, tailSq) ->
                val sp = palettes[idx % palettes.size]
                drawSculptedSerpent(headSq, tailSq, boardF, cell, sp)
            }

            // 4. Subtle Perimeter Highlight Bevel
            drawRect(
                color = palette.frameInnerBorder,
                topLeft = Offset(1.5f, 1.5f),
                size = Size(boardF - 3f, boardF - 3f),
                style = Stroke(width = 3f)
            )
        }
        return bitmap
    }

    private fun DrawScope.drawCheckerboardAndNumbers(
        boardF: Float,
        cell: Float,
        palette: SnakesBoardPalette
    ) {
        val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = (cell * 0.245f).coerceIn(11f, 33f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            fontFeatureSettings = "tnum"
        }
        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = (cell * 0.16f).coerceIn(8f, 21f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.08f
        }

        for (row in 0 until 10) {
            for (col in 0 until 10) {
                val sq = gridCellToSquare(row, col)
                val left = col * cell
                val top = row * cell
                val isEven = (row + col) % 2 == 0
                val baseFill = when (sq) {
                    1 -> palette.tileAccentStart
                    100 -> palette.tileAccentCrown
                    else -> if (isEven) palette.tileA else palette.tileB
                }

                drawRect(
                    color = baseFill,
                    topLeft = Offset(left, top),
                    size = Size(cell, cell)
                )

                // Soft inner tile grid border
                drawRect(
                    color = palette.gridHairline,
                    topLeft = Offset(left, top),
                    size = Size(cell, cell),
                    style = Stroke(width = (cell * 0.018f).coerceAtLeast(1f))
                )

                // Square 100: Keep "100" crisp top-left and place refined golden crown cleanly underneath
                if (sq == 100) {
                    val cx = left + cell * 0.56f
                    val cy = top + cell * 0.67f
                    val glowR = cell * 0.29f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                palette.crownGoldBright.copy(alpha = 0.42f),
                                palette.crownGoldDeep.copy(alpha = 0.10f),
                                Color.Transparent
                            ),
                            center = Offset(cx, cy),
                            radius = glowR
                        ),
                        radius = glowR,
                        center = Offset(cx, cy)
                    )
                    val cw = cell * 0.36f
                    val ch = cell * 0.24f
                    val crownPath = Path().apply {
                        moveTo(cx - cw * 0.5f, cy + ch * 0.46f)
                        lineTo(cx - cw * 0.55f, cy - ch * 0.28f)
                        lineTo(cx - cw * 0.20f, cy + ch * 0.06f)
                        lineTo(cx, cy - ch * 0.52f)
                        lineTo(cx + cw * 0.20f, cy + ch * 0.06f)
                        lineTo(cx + cw * 0.55f, cy - ch * 0.28f)
                        lineTo(cx + cw * 0.5f, cy + ch * 0.46f)
                        close()
                    }
                    drawPath(
                        path = crownPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(palette.crownGoldBright, palette.crownGoldDeep),
                            startY = cy - ch * 0.55f,
                            endY = cy + ch * 0.5f
                        )
                    )
                    drawPath(
                        path = crownPath,
                        color = Color(0x88FFFFFF),
                        style = Stroke(width = (cell * 0.022f).coerceAtLeast(1f), join = StrokeJoin.Round)
                    )
                }

                // Square 1: Subtle START pill indicator
                if (sq == 1) {
                    val badgeW = cell * 0.72f
                    val badgeH = cell * 0.25f
                    val bx = left + (cell - badgeW) / 2f
                    val by = top + cell * 0.65f
                    drawRoundRect(
                        color = Color(0xFF1F9D6B).copy(alpha = 0.26f),
                        topLeft = Offset(bx, by),
                        size = Size(badgeW, badgeH),
                        cornerRadius = CornerRadius(badgeH / 2f, badgeH / 2f)
                    )
                    tagPaint.color = palette.numberOnAccent.toArgb()
                    drawContext.canvas.nativeCanvas.drawText(
                        "START",
                        left + cell * 0.5f,
                        by + badgeH * 0.74f,
                        tagPaint
                    )
                }

                // Subtle Wayfinding Chevrons on row-turn squares (10, 20, 30...90 -> upward turn)
                if (sq % 10 == 0 && sq in 10..90) {
                    val cx = left + cell * 0.78f
                    val cy = top + cell * 0.24f
                    val r = cell * 0.085f
                    val chev = Path().apply {
                        moveTo(cx - r, cy + r * 0.45f)
                        lineTo(cx, cy - r * 0.55f)
                        lineTo(cx + r, cy + r * 0.45f)
                    }
                    drawPath(
                        path = chev,
                        color = palette.chevronColor,
                        style = Stroke(width = (cell * 0.034f).coerceAtLeast(1.3f), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                } else if (sq in 2..99 && sq % 10 == 5) {
                    val rowFromBottom = (sq - 1) / 10
                    val dir = if (rowFromBottom % 2 == 0) 1f else -1f
                    val cx = left + cell * 0.80f
                    val cy = top + cell * 0.22f
                    val r = cell * 0.072f
                    val chev = Path().apply {
                        moveTo(cx - r * dir * 0.4f, cy - r * 0.7f)
                        lineTo(cx + r * dir * 0.5f, cy)
                        lineTo(cx - r * dir * 0.4f, cy + r * 0.7f)
                    }
                    drawPath(
                        path = chev,
                        color = palette.chevronColor,
                        style = Stroke(width = (cell * 0.028f).coerceAtLeast(1.1f), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                // Crisp Top-Left Tabular Square Number (never obscured on Square 100)
                numPaint.color = if (sq == 1 || sq == 100) {
                    palette.numberOnAccent.toArgb()
                } else {
                    palette.numberColor.toArgb()
                }
                drawContext.canvas.nativeCanvas.drawText(
                    sq.toString(),
                    left + cell * 0.10f,
                    top + cell * 0.285f,
                    numPaint
                )
            }
        }
    }

    private fun DrawScope.drawIllustratedLadder(
        startSq: Int,
        endSq: Int,
        boardF: Float,
        cell: Float,
        palette: SnakesBoardPalette
    ) {
        val start = SnakesBoardGeometry.squareCenterPx(startSq, boardF)
        val end = SnakesBoardGeometry.squareCenterPx(endSq, boardF)
        val dx = end.x - start.x
        val dy = end.y - start.y
        val length = hypot(dx, dy).coerceAtLeast(1f)
        val ux = dx / length
        val uy = dy / length
        val nx = -uy
        val ny = ux

        // Inset ends slightly so tile numbers stay readable
        val trim = cell * 0.14f
        val p0 = Offset(start.x + ux * trim, start.y + uy * trim)
        val p1 = Offset(end.x - ux * trim, end.y - uy * trim)
        val usableLen = (length - trim * 2f).coerceAtLeast(cell * 0.4f)

        val railHalfGap = cell * 0.19f
        val railWidth = (cell * 0.082f).coerceAtLeast(2.8f)
        val rungWidth = (cell * 0.064f).coerceAtLeast(2.2f)
        val shadowOffset = Offset(cell * 0.045f, cell * 0.065f)

        val l0 = Offset(p0.x + nx * railHalfGap, p0.y + ny * railHalfGap)
        val l1 = Offset(p1.x + nx * railHalfGap, p1.y + ny * railHalfGap)
        val r0 = Offset(p0.x - nx * railHalfGap, p0.y - ny * railHalfGap)
        val r1 = Offset(p1.x - nx * railHalfGap, p1.y - ny * railHalfGap)

        val rungCount = (usableLen / (cell * 0.42f)).roundToInt().coerceIn(3, 14)

        // 1. Offset Drop Shadows (rungs + rails)
        for (i in 1..rungCount) {
            val f = i.toFloat() / (rungCount + 1).toFloat()
            val a = Offset(l0.x + (l1.x - l0.x) * f + shadowOffset.x, l0.y + (l1.y - l0.y) * f + shadowOffset.y)
            val b = Offset(r0.x + (r1.x - r0.x) * f + shadowOffset.x, r0.y + (r1.y - r0.y) * f + shadowOffset.y)
            drawLine(palette.ladderShadow, a, b, strokeWidth = rungWidth * 1.15f, cap = StrokeCap.Round)
        }
        drawLine(palette.ladderShadow, l0 + shadowOffset, l1 + shadowOffset, strokeWidth = railWidth * 1.18f, cap = StrokeCap.Round)
        drawLine(palette.ladderShadow, r0 + shadowOffset, r1 + shadowOffset, strokeWidth = railWidth * 1.18f, cap = StrokeCap.Round)

        // 2. Chamfered Cross-Rungs
        for (i in 1..rungCount) {
            val f = i.toFloat() / (rungCount + 1).toFloat()
            val a = Offset(l0.x + (l1.x - l0.x) * f, l0.y + (l1.y - l0.y) * f)
            val b = Offset(r0.x + (r1.x - r0.x) * f, r0.y + (r1.y - r0.y) * f)
            drawLine(palette.ladderRailDark, a, b, strokeWidth = rungWidth * 1.18f, cap = StrokeCap.Round)
            drawLine(palette.ladderRungColor, a, b, strokeWidth = rungWidth * 0.74f, cap = StrokeCap.Round)
        }

        // 3. Two-Tone Chamfered Wood / Champagne-Gold Parallel Rails
        listOf(l0 to l1, r0 to r1).forEach { (a, b) ->
            drawLine(palette.ladderRailDark, a, b, strokeWidth = railWidth * 1.20f, cap = StrokeCap.Round)
            drawLine(palette.ladderRailMid, a, b, strokeWidth = railWidth * 0.84f, cap = StrokeCap.Round)
            drawLine(
                color = palette.ladderRailHighlight.copy(alpha = 0.78f),
                start = Offset(a.x - nx * railWidth * 0.14f, a.y - ny * railWidth * 0.14f),
                end = Offset(b.x - nx * railWidth * 0.14f, b.y - ny * railWidth * 0.14f),
                strokeWidth = railWidth * 0.30f,
                cap = StrokeCap.Round
            )
        }

        // 4. Crisp brass rivets where rungs join rails
        val pegR = (railWidth * 0.22f).coerceAtLeast(1.1f)
        for (i in 1..rungCount) {
            val f = i.toFloat() / (rungCount + 1).toFloat()
            val a = Offset(l0.x + (l1.x - l0.x) * f, l0.y + (l1.y - l0.y) * f)
            val b = Offset(r0.x + (r1.x - r0.x) * f, r0.y + (r1.y - r0.y) * f)
            drawCircle(palette.ladderRailHighlight.copy(alpha = 0.88f), radius = pegR, center = a)
            drawCircle(palette.ladderRailHighlight.copy(alpha = 0.88f), radius = pegR, center = b)
        }
    }

    /**
     * Renders an editorial, board-game-grade tapered serpent from a single closed filled polygon Path
     * built by sampling 48 points along the shared cubic Bézier spine with left/right normal offsets:
     * slender neck (`0.13*cell`) -> fuller mid-body (`0.21*cell`) -> pointed whip tail (`0.03*cell`).
     */
    private fun DrawScope.drawSculptedSerpent(
        headSq: Int,
        tailSq: Int,
        boardF: Float,
        cell: Float,
        sp: SnakeJewelPalette
    ) {
        val sampleCount = 48
        val pts = SnakesBoardGeometry.buildSnakeCurvePoints(headSq, tailSq, boardF, sampleCount)
        val normals = List(sampleCount + 1) { i ->
            SnakesBoardGeometry.evaluateSnakeNormal(headSq, tailSq, i.toFloat() / sampleCount.toFloat(), boardF)
        }

        fun halfWidthAt(t: Float): Float {
            // Smooth profile: neck 0.13*cell -> fuller mid-body 0.21*cell around t=0.28 -> pointed tail 0.03*cell
            val neckW = cell * 0.13f
            val midW = cell * 0.21f
            val tailW = cell * 0.03f
            return if (t <= 0.26f) {
                val k = sin((t / 0.26f) * (PI / 2.0)).toFloat()
                neckW + (midW - neckW) * k
            } else {
                val u = ((t - 0.26f) / 0.74f).coerceIn(0f, 1f)
                val taper = (1f - u).pow(1.28f)
                tailW + (midW - tailW) * taper
            }
        }

        val leftEdge = Array(sampleCount + 1) { i ->
            val w = halfWidthAt(i.toFloat() / sampleCount.toFloat())
            Offset(pts[i].x + normals[i].x * w, pts[i].y + normals[i].y * w)
        }
        val rightEdge = Array(sampleCount + 1) { i ->
            val w = halfWidthAt(i.toFloat() / sampleCount.toFloat())
            Offset(pts[i].x - normals[i].x * w, pts[i].y - normals[i].y * w)
        }

        val shadowShift = Offset(cell * 0.055f, cell * 0.075f)

        fun buildRibbonPath(shift: Offset = Offset.Zero): Path = Path().apply {
            moveTo(leftEdge[0].x + shift.x, leftEdge[0].y + shift.y)
            for (i in 1..sampleCount) {
                lineTo(leftEdge[i].x + shift.x, leftEdge[i].y + shift.y)
            }
            // Pointed whip tail tip
            lineTo(pts[sampleCount].x + shift.x, pts[sampleCount].y + shift.y)
            for (i in sampleCount downTo 0) {
                lineTo(rightEdge[i].x + shift.x, rightEdge[i].y + shift.y)
            }
            close()
        }

        val shadowPath = buildRibbonPath(shadowShift)
        val bodyPath = buildRibbonPath()

        // 1. Soft offset floor shadow
        drawPath(path = shadowPath, color = Color(0x4A000000))

        // 2. Crisp filled tapered serpent ribbon with rich jewel/earth gradient
        drawPath(
            path = bodyPath,
            brush = Brush.linearGradient(
                colors = listOf(sp.bodyLight, sp.bodyDark),
                start = pts.first(),
                end = pts.last()
            )
        )

        // 3. Subtle low-contrast translucent dorsal diamond/chevron bands (NO polka dots!)
        for (i in 4 until sampleCount - 5 step 4) {
            val t = i.toFloat() / sampleCount.toFloat()
            val w = halfWidthAt(t)
            val p = pts[i]
            val pNext = pts[(i + 1).coerceAtMost(sampleCount)]
            val pPrev = pts[(i - 1).coerceAtLeast(0)]
            val vx = pNext.x - pPrev.x
            val vy = pNext.y - pPrev.y
            val vLen = hypot(vx, vy).coerceAtLeast(1f)
            val ux = vx / vLen
            val uy = vy / vLen
            val nx = normals[i].x
            val ny = normals[i].y

            val halfLen = w * 0.72f
            val halfSpan = w * 0.62f
            val diamond = Path().apply {
                moveTo(p.x - ux * halfLen, p.y - uy * halfLen)
                lineTo(p.x + nx * halfSpan, p.y + ny * halfSpan)
                lineTo(p.x + ux * halfLen, p.y + uy * halfLen)
                lineTo(p.x - nx * halfSpan, p.y - ny * halfSpan)
                close()
            }
            drawPath(
                path = diamond,
                color = sp.dorsalPattern.copy(alpha = 0.22f)
            )
        }

        // 4. Clean single top-edge specular sheen line along upper body spine
        val sheenPath = Path().apply {
            for (i in 1 until sampleCount - 2) {
                val w = halfWidthAt(i.toFloat() / sampleCount.toFloat())
                val sx = pts[i].x + normals[i].x * (w * 0.34f)
                val sy = pts[i].y + normals[i].y * (w * 0.34f)
                if (i == 1) moveTo(sx, sy) else lineTo(sx, sy)
            }
        }
        drawPath(
            path = sheenPath,
            color = sp.specularTint.copy(alpha = 0.26f),
            style = Stroke(width = (cell * 0.042f).coerceAtLeast(1.3f), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // 5. Refined dark contour hairline around the ribbon
        drawPath(
            path = bodyPath,
            color = sp.outlineColor.copy(alpha = 0.85f),
            style = Stroke(width = (cell * 0.028f).coerceAtLeast(1.1f), join = StrokeJoin.Round)
        )

        // 6. Sculpted Tapered Diamond Serpent Head rotated along entry tangent
        val headCenter = pts[0]
        val neckPoint = pts[2]
        val forwardAngle = atan2(headCenter.y - neckPoint.y, headCenter.x - neckPoint.x)
        val fx = cos(forwardAngle)
        val fy = sin(forwardAngle)
        val rx = -fy
        val ry = fx

        val headLen = cell * 0.27f
        val headWidth = cell * 0.205f

        // Delicate crimson forked tongue flicking forward from snout
        val tongueBase = Offset(headCenter.x + fx * headLen * 0.92f, headCenter.y + fy * headLen * 0.92f)
        val tongueMid = Offset(headCenter.x + fx * headLen * 1.46f, headCenter.y + fy * headLen * 1.46f)
        val forkLen = headLen * 0.38f
        val forkSpread = headWidth * 0.34f
        val forkL = Offset(
            tongueMid.x + fx * forkLen + rx * forkSpread,
            tongueMid.y + fy * forkLen + ry * forkSpread
        )
        val forkR = Offset(
            tongueMid.x + fx * forkLen - rx * forkSpread,
            tongueMid.y + fy * forkLen - ry * forkSpread
        )
        val tongueStroke = (cell * 0.026f).coerceAtLeast(1.0f)
        val tongueColor = Color(0xFFD93848)
        drawLine(tongueColor, tongueBase, tongueMid, strokeWidth = tongueStroke, cap = StrokeCap.Round)
        drawLine(tongueColor, tongueMid, forkL, strokeWidth = tongueStroke * 0.82f, cap = StrokeCap.Round)
        drawLine(tongueColor, tongueMid, forkR, strokeWidth = tongueStroke * 0.82f, cap = StrokeCap.Round)

        fun buildHeadPath(shift: Offset = Offset.Zero): Path {
            val hc = headCenter + shift
            val snout = Offset(hc.x + fx * headLen, hc.y + fy * headLen)
            val templeL = Offset(hc.x - fx * headLen * 0.08f + rx * headWidth, hc.y - fy * headLen * 0.08f + ry * headWidth)
            val templeR = Offset(hc.x - fx * headLen * 0.08f - rx * headWidth, hc.y - fy * headLen * 0.08f - ry * headWidth)
            val neckBack = Offset(hc.x - fx * headLen * 0.72f, hc.y - fy * headLen * 0.72f)
            return Path().apply {
                moveTo(snout.x, snout.y)
                quadraticTo(
                    hc.x + fx * headLen * 0.45f + rx * headWidth * 0.92f,
                    hc.y + fy * headLen * 0.45f + ry * headWidth * 0.92f,
                    templeL.x,
                    templeL.y
                )
                quadraticTo(
                    neckBack.x + rx * headWidth * 0.56f,
                    neckBack.y + ry * headWidth * 0.56f,
                    neckBack.x,
                    neckBack.y
                )
                quadraticTo(
                    neckBack.x - rx * headWidth * 0.56f,
                    neckBack.y - ry * headWidth * 0.56f,
                    templeR.x,
                    templeR.y
                )
                quadraticTo(
                    hc.x + fx * headLen * 0.45f - rx * headWidth * 0.92f,
                    hc.y + fy * headLen * 0.45f - ry * headWidth * 0.92f,
                    snout.x,
                    snout.y
                )
                close()
            }
        }

        // Head floor shadow + rich jewel fill + outline
        drawPath(path = buildHeadPath(shadowShift), color = Color(0x4A000000))
        val headPath = buildHeadPath()
        drawPath(
            path = headPath,
            brush = Brush.radialGradient(
                colors = listOf(sp.bodyLight, sp.bodyDark),
                center = Offset(headCenter.x + fx * headLen * 0.14f, headCenter.y + fy * headLen * 0.14f),
                radius = headLen * 1.15f
            )
        )
        drawPath(
            path = headPath,
            color = sp.outlineColor.copy(alpha = 0.88f),
            style = Stroke(width = (cell * 0.028f).coerceAtLeast(1.1f), join = StrokeJoin.Round)
        )

        // Subtle crown crest sheen on head
        drawCircle(
            color = sp.specularTint.copy(alpha = 0.24f),
            radius = headWidth * 0.36f,
            center = Offset(headCenter.x + fx * headLen * 0.06f, headCenter.y + fy * headLen * 0.06f)
        )

        // Gold/amber slit eyes oriented along the diamond head
        val eyeForward = headLen * 0.22f
        val eyeSide = headWidth * 0.48f
        val eyeR = (cell * 0.056f).coerceAtLeast(2.0f)
        val eyeL = Offset(headCenter.x + fx * eyeForward + rx * eyeSide, headCenter.y + fy * eyeForward + ry * eyeSide)
        val eyeRPos = Offset(headCenter.x + fx * eyeForward - rx * eyeSide, headCenter.y + fy * eyeForward - ry * eyeSide)
        listOf(eyeL, eyeRPos).forEach { eye ->
            drawCircle(sp.outlineColor, radius = eyeR * 1.22f, center = eye)
            drawCircle(sp.eyeIris, radius = eyeR, center = eye)
            // Vertical-style viper slit aligned with forward axis
            drawLine(
                color = Color(0xFF120A06),
                start = Offset(eye.x - fx * eyeR * 0.62f, eye.y - fy * eyeR * 0.62f),
                end = Offset(eye.x + fx * eyeR * 0.62f, eye.y + fy * eyeR * 0.62f),
                strokeWidth = (eyeR * 0.44f).coerceAtLeast(1.0f),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.88f),
                radius = eyeR * 0.22f,
                center = Offset(eye.x - eyeR * 0.26f, eye.y - eyeR * 0.26f)
            )
        }
    }
}
