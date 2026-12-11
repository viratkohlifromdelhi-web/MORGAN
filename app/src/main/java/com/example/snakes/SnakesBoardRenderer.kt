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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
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
    val bodyDark: Color,
    val bodyMid: Color,
    val bodyHighlight: Color,
    val scaleAccent: Color,
    val bellyTint: Color,
    val eyeIris: Color
)

/**
 * Shared board geometry & parametric curve math used by BOTH the static offscreen board renderer
 * and the live animated pawn path evaluator so climbing pawns stay locked on ladder rungs and
 * sliding pawns glide down the exact Bézier/S-curve spine of each snake.
 */
object SnakesBoardGeometry {
    /** Exact center pixel coordinate of square `1..100` inside a square canvas of `boardSizePx`. */
    fun squareCenterPx(square: Int, boardSizePx: Float): Offset {
        val cell = boardSizePx / 10f
        val (row, col) = squareToGridCell(square)
        return Offset(
            x = (col + 0.5f) * cell,
            y = (row + 0.5f) * cell
        )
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

    /**
     * Exact parametric multi-wave S-curve spine for snake `(headSq -> tailSq)`.
     * `t = 0f` is the snake's head center, `t = 1f` is the pointed tail tip.
     */
    fun evaluateSnakePoint(
        headSq: Int,
        tailSq: Int,
        t: Float,
        boardSizePx: Float
    ): Offset {
        val clampedT = t.coerceIn(0f, 1f)
        val head = squareCenterPx(headSq, boardSizePx)
        val tail = squareCenterPx(tailSq, boardSizePx)
        val dx = tail.x - head.x
        val dy = tail.y - head.y
        val length = hypot(dx, dy).coerceAtLeast(1f)

        // Unit perpendicular vector
        val nx = -dy / length
        val ny = dx / length

        // Deterministic organic wave parameters per snake
        val cell = boardSizePx / 10f
        val cycles = if (length > cell * 4.5f) 2.0f else 1.5f
        val sign = if ((headSq + tailSq) % 2 == 0) 1f else -1f
        val maxAmp = (cell * 0.52f).coerceAtMost(length * 0.16f)

        // Smoothly taper amplitude at head (t=0) and tail (t=1) via sin(pi*t) envelope
        val envelope = sin(PI * clampedT.toDouble()).toFloat()
        val wave = sin(2.0 * PI * cycles * clampedT.toDouble()).toFloat() * sign * maxAmp * envelope

        val baseX = head.x + dx * clampedT
        val baseY = head.y + dy * clampedT
        return Offset(
            x = baseX + nx * wave,
            y = baseY + ny * wave
        )
    }
}

/**
 * Offscreen `ImageBitmap` board cache keyed by `(boardSizePx, theme)` so the 10×10 grid,
 * tabular numbers, wayfinding chevrons, Crown 100 emblem, wooden/brass ladders, and S-curved
 * illustrated snakes render ONCE per layout/theme change — guaranteeing locked 60fps animation.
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

    private fun snakePalettesFor(theme: SnakesBoardTheme): List<SnakeJewelPalette> = when (theme) {
        SnakesBoardTheme.CLASSIC_HERITAGE -> listOf(
            SnakeJewelPalette(Color(0xFF0E6142), Color(0xFF1FA671), Color(0xFF7BE8B7), Color(0xFFFFE082), Color(0xFFD6F7E5), Color(0xFFFFE066)),
            SnakeJewelPalette(Color(0xFF8C1D24), Color(0xFFDF3C46), Color(0xFFFF9A9E), Color(0xFFFFD166), Color(0xFFFFD6D9), Color(0xFFFFF0A6)),
            SnakeJewelPalette(Color(0xFF144B7D), Color(0xFF2889D4), Color(0xFF8BD4FF), Color(0xFFA7F3D0), Color(0xFFD6EFFF), Color(0xFFFFE066)),
            SnakeJewelPalette(Color(0xFF5D267A), Color(0xFF9F49CC), Color(0xFFDF9EFF), Color(0xFFFDE68A), Color(0xFFF2DEFF), Color(0xFFFFEC99)),
            SnakeJewelPalette(Color(0xFF8F4510), Color(0xFFE07A28), Color(0xFFFFC178), Color(0xFFFEF3C7), Color(0xFFFFE7C8), Color(0xFFFFF3B0))
        )
        SnakesBoardTheme.ESPRESSO_ROYAL -> listOf(
            SnakeJewelPalette(Color(0xFF0D5943), Color(0xFF20B382), Color(0xFF80F2C8), Color(0xFFFFD56F), Color(0xFFBDF7E2), Color(0xFFFFE67A)),
            SnakeJewelPalette(Color(0xFF8A1D2D), Color(0xFFE63E55), Color(0xFFFF98A6), Color(0xFFFFD479), Color(0xFFFFCED6), Color(0xFFFFF099)),
            SnakeJewelPalette(Color(0xFF155E75), Color(0xFF22B8CF), Color(0xFF99E9F2), Color(0xFFFEE296), Color(0xFFCFFAFE), Color(0xFFFFE67A)),
            SnakeJewelPalette(Color(0xFF6B21A8), Color(0xFFC056F5), Color(0xFFE9B3FF), Color(0xFFFDE68A), Color(0xFFF3E8FF), Color(0xFFFFF0A6)),
            SnakeJewelPalette(Color(0xFF9A3412), Color(0xFFEA6A2B), Color(0xFFFFB284), Color(0xFFFFE6A0), Color(0xFFFFDFC8), Color(0xFFFFF3B0))
        )
        SnakesBoardTheme.VIPERS_DEN -> listOf(
            SnakeJewelPalette(Color(0xFF0B6E4F), Color(0xFF10D48E), Color(0xFF8CFFD2), Color(0xFFFFE47A), Color(0xFFC6FFEE), Color(0xFFFFEA70)),
            SnakeJewelPalette(Color(0xFF9E1838), Color(0xFFFF3B6B), Color(0xFFFF9CB4), Color(0xFFFFD166), Color(0xFFFFD1DC), Color(0xFFFFF0A0)),
            SnakeJewelPalette(Color(0xFF0F5685), Color(0xFF22B8FF), Color(0xFF9BE2FF), Color(0xFFA7F3D0), Color(0xFFD1F1FF), Color(0xFFFFE47A)),
            SnakeJewelPalette(Color(0xFF6E229E), Color(0xFFCC5CFF), Color(0xFFF0B8FF), Color(0xFFFDE047), Color(0xFFF5D8FF), Color(0xFFFFF0A6)),
            SnakeJewelPalette(Color(0xFFA14D08), Color(0xFFFF922B), Color(0xFFFFD08A), Color(0xFFFEF08A), Color(0xFFFFE8C8), Color(0xFFFFF3B0))
        )
    }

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
        val snakePalettes = snakePalettesFor(theme)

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

            // 2. Illustrated Wooden / Brass Ladders (drawn beneath snakes)
            preset.ladders.forEach { (startSq, endSq) ->
                drawIllustratedLadder(startSq, endSq, boardF, cell, palette)
            }

            // 3. Expressive Multi-Wave Bézier S-Curved Snakes
            preset.snakes.entries.forEachIndexed { idx, (headSq, tailSq) ->
                val sp = snakePalettes[idx % snakePalettes.size]
                drawIllustratedSnake(headSq, tailSq, boardF, cell, sp)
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
            textSize = (cell * 0.255f).coerceIn(11f, 34f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            fontFeatureSettings = "tnum"
        }
        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = (cell * 0.165f).coerceIn(8f, 22f)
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

                // Square 100: Recessed Golden Crown Sanctuary Emblem
                if (sq == 100) {
                    val cx = left + cell * 0.54f
                    val cy = top + cell * 0.56f
                    val glowR = cell * 0.36f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                palette.crownGoldBright.copy(alpha = 0.48f),
                                palette.crownGoldDeep.copy(alpha = 0.14f),
                                Color.Transparent
                            ),
                            center = Offset(cx, cy),
                            radius = glowR
                        ),
                        radius = glowR,
                        center = Offset(cx, cy)
                    )
                    // Crown vector silhouette
                    val cw = cell * 0.44f
                    val ch = cell * 0.30f
                    val crownPath = Path().apply {
                        moveTo(cx - cw * 0.5f, cy + ch * 0.45f)
                        lineTo(cx - cw * 0.55f, cy - ch * 0.30f)
                        lineTo(cx - cw * 0.20f, cy + ch * 0.06f)
                        lineTo(cx, cy - ch * 0.52f)
                        lineTo(cx + cw * 0.20f, cy + ch * 0.06f)
                        lineTo(cx + cw * 0.55f, cy - ch * 0.30f)
                        lineTo(cx + cw * 0.5f, cy + ch * 0.45f)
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
                        color = Color(0x99FFFFFF),
                        style = Stroke(width = (cell * 0.025f).coerceAtLeast(1f), join = StrokeJoin.Round)
                    )
                }

                // Square 1: Subtle START pill indicator
                if (sq == 1) {
                    val badgeW = cell * 0.72f
                    val badgeH = cell * 0.26f
                    val bx = left + (cell - badgeW) / 2f
                    val by = top + cell * 0.64f
                    drawRoundRect(
                        color = Color(0xFF1F9D6B).copy(alpha = 0.28f),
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
                    val r = cell * 0.09f
                    val chev = Path().apply {
                        moveTo(cx - r, cy + r * 0.45f)
                        lineTo(cx, cy - r * 0.55f)
                        lineTo(cx + r, cy + r * 0.45f)
                    }
                    drawPath(
                        path = chev,
                        color = palette.chevronColor,
                        style = Stroke(width = (cell * 0.036f).coerceAtLeast(1.4f), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                } else if (sq in 2..99 && sq % 10 == 5) {
                    // Subtle mid-row flow chevron showing rightward vs leftward direction
                    val rowFromBottom = (sq - 1) / 10
                    val dir = if (rowFromBottom % 2 == 0) 1f else -1f
                    val cx = left + cell * 0.80f
                    val cy = top + cell * 0.22f
                    val r = cell * 0.075f
                    val chev = Path().apply {
                        moveTo(cx - r * dir * 0.4f, cy - r * 0.7f)
                        lineTo(cx + r * dir * 0.5f, cy)
                        lineTo(cx - r * dir * 0.4f, cy + r * 0.7f)
                    }
                    drawPath(
                        path = chev,
                        color = palette.chevronColor,
                        style = Stroke(width = (cell * 0.030f).coerceAtLeast(1.2f), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                // Crisp Top-Left Tabular Square Number
                numPaint.color = if (sq == 1 || sq == 100) {
                    palette.numberOnAccent.toArgb()
                } else {
                    palette.numberColor.toArgb()
                }
                drawContext.canvas.nativeCanvas.drawText(
                    sq.toString(),
                    left + cell * 0.11f,
                    top + cell * 0.30f,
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

        val railHalfGap = cell * 0.175f
        val railWidth = (cell * 0.078f).coerceAtLeast(2.6f)
        val rungWidth = (cell * 0.062f).coerceAtLeast(2.1f)
        val shadowOffset = Offset(cell * 0.045f, cell * 0.06f)

        val l0 = Offset(p0.x + nx * railHalfGap, p0.y + ny * railHalfGap)
        val l1 = Offset(p1.x + nx * railHalfGap, p1.y + ny * railHalfGap)
        val r0 = Offset(p0.x - nx * railHalfGap, p0.y - ny * railHalfGap)
        val r1 = Offset(p1.x - nx * railHalfGap, p1.y - ny * railHalfGap)

        val rungCount = (usableLen / (cell * 0.44f)).roundToInt().coerceIn(3, 14)

        // 1. Offset Drop Shadows (rungs + rails)
        for (i in 1..rungCount) {
            val f = i.toFloat() / (rungCount + 1).toFloat()
            val a = Offset(l0.x + (l1.x - l0.x) * f + shadowOffset.x, l0.y + (l1.y - l0.y) * f + shadowOffset.y)
            val b = Offset(r0.x + (r1.x - r0.x) * f + shadowOffset.x, r0.y + (r1.y - r0.y) * f + shadowOffset.y)
            drawLine(palette.ladderShadow, a, b, strokeWidth = rungWidth * 1.15f, cap = StrokeCap.Round)
        }
        drawLine(palette.ladderShadow, l0 + shadowOffset, l1 + shadowOffset, strokeWidth = railWidth * 1.18f, cap = StrokeCap.Round)
        drawLine(palette.ladderShadow, r0 + shadowOffset, r1 + shadowOffset, strokeWidth = railWidth * 1.18f, cap = StrokeCap.Round)

        // 2. Cross-Rungs (dark base + lighter center highlight)
        for (i in 1..rungCount) {
            val f = i.toFloat() / (rungCount + 1).toFloat()
            val a = Offset(l0.x + (l1.x - l0.x) * f, l0.y + (l1.y - l0.y) * f)
            val b = Offset(r0.x + (r1.x - r0.x) * f, r0.y + (r1.y - r0.y) * f)
            drawLine(palette.ladderRailDark, a, b, strokeWidth = rungWidth * 1.15f, cap = StrokeCap.Round)
            drawLine(palette.ladderRungColor, a, b, strokeWidth = rungWidth * 0.72f, cap = StrokeCap.Round)
        }

        // 3. Parallel Rails (3-layer wood/brass shading)
        listOf(l0 to l1, r0 to r1).forEach { (a, b) ->
            drawLine(palette.ladderRailDark, a, b, strokeWidth = railWidth * 1.18f, cap = StrokeCap.Round)
            drawLine(palette.ladderRailMid, a, b, strokeWidth = railWidth * 0.82f, cap = StrokeCap.Round)
            drawLine(
                color = palette.ladderRailHighlight.copy(alpha = 0.75f),
                start = Offset(a.x - nx * railWidth * 0.14f, a.y - ny * railWidth * 0.14f),
                end = Offset(b.x - nx * railWidth * 0.14f, b.y - ny * railWidth * 0.14f),
                strokeWidth = railWidth * 0.28f,
                cap = StrokeCap.Round
            )
        }

        // 4. Subtle metallic peg dots where rungs join rails
        val pegR = (railWidth * 0.22f).coerceAtLeast(1.1f)
        for (i in 1..rungCount) {
            val f = i.toFloat() / (rungCount + 1).toFloat()
            val a = Offset(l0.x + (l1.x - l0.x) * f, l0.y + (l1.y - l0.y) * f)
            val b = Offset(r0.x + (r1.x - r0.x) * f, r0.y + (r1.y - r0.y) * f)
            drawCircle(palette.ladderRailHighlight.copy(alpha = 0.85f), radius = pegR, center = a)
            drawCircle(palette.ladderRailHighlight.copy(alpha = 0.85f), radius = pegR, center = b)
        }
    }

    private fun DrawScope.drawIllustratedSnake(
        headSq: Int,
        tailSq: Int,
        boardF: Float,
        cell: Float,
        sp: SnakeJewelPalette
    ) {
        val sampleCount = 56
        val pts = Array(sampleCount + 1) { i ->
            val t = i.toFloat() / sampleCount.toFloat()
            SnakesBoardGeometry.evaluateSnakePoint(headSq, tailSq, t, boardF)
        }
        val maxBodyR = cell * 0.155f
        val minTailR = cell * 0.032f
        val shadowShift = Offset(cell * 0.055f, cell * 0.075f)

        fun radiusAt(t: Float): Float {
            // Plump neck just behind head, smoothly tapering to pointed whip tail
            val neckBulge = if (t < 0.14f) 0.88f + (t / 0.14f) * 0.12f else 1f
            val taper = (1f - t * 0.82f).coerceIn(0.15f, 1f)
            return (minTailR + (maxBodyR - minTailR) * taper * neckBulge)
        }

        // 1. Soft Drop Shadow beneath snake body
        for (i in 0 until sampleCount) {
            val t = i.toFloat() / sampleCount.toFloat()
            val r = radiusAt(t) * 1.12f
            drawLine(
                color = Color(0x46000000),
                start = pts[i] + shadowShift,
                end = pts[i + 1] + shadowShift,
                strokeWidth = r * 2f,
                cap = StrokeCap.Round
            )
        }

        // 2. Dark Outer Contour / Belly Edge (gives crisp separation over light or dark boards)
        for (i in 0 until sampleCount) {
            val t = i.toFloat() / sampleCount.toFloat()
            val r = radiusAt(t) * 1.10f
            drawLine(
                color = sp.bodyDark,
                start = pts[i],
                end = pts[i + 1],
                strokeWidth = r * 2f,
                cap = StrokeCap.Round
            )
        }

        // 3. Vibrant Mid-Tone Serpent Body
        for (i in 0 until sampleCount) {
            val t = i.toFloat() / sampleCount.toFloat()
            val r = radiusAt(t) * 0.84f
            drawLine(
                color = sp.bodyMid,
                start = pts[i],
                end = pts[i + 1],
                strokeWidth = r * 2f,
                cap = StrokeCap.Round
            )
        }

        // 4. Glossy Dorsal Highlight Spine
        for (i in 0 until sampleCount - 2) {
            val t = i.toFloat() / sampleCount.toFloat()
            val r = radiusAt(t) * 0.34f
            val shift = Offset(-r * 0.45f, -r * 0.55f)
            drawLine(
                color = sp.bodyHighlight.copy(alpha = 0.65f),
                start = pts[i] + shift,
                end = pts[i + 1] + shift,
                strokeWidth = (r * 1.4f).coerceAtLeast(1.2f),
                cap = StrokeCap.Round
            )
        }

        // 5. Contrasting Scale Diamonds / Stripes along the body
        for (i in 4 until sampleCount - 4 step 4) {
            val t = i.toFloat() / sampleCount.toFloat()
            val r = radiusAt(t)
            val p = pts[i]
            val prev = pts[(i - 1).coerceAtLeast(0)]
            val next = pts[(i + 1).coerceAtMost(sampleCount)]
            val vx = next.x - prev.x
            val vy = next.y - prev.y
            val len = hypot(vx, vy).coerceAtLeast(1f)
            val ux = vx / len
            val uy = vy / len
            val nx = -uy
            val ny = ux

            val bandHalf = r * 0.56f
            val bandA = Offset(p.x + nx * bandHalf, p.y + ny * bandHalf)
            val bandB = Offset(p.x - nx * bandHalf, p.y - ny * bandHalf)
            drawLine(
                color = sp.scaleAccent.copy(alpha = 0.72f),
                start = bandA,
                end = bandB,
                strokeWidth = (r * 0.42f).coerceAtLeast(1.4f),
                cap = StrokeCap.Round
            )
        }

        // 6. Oriented Serpent Head at `pts[0]` (facing opposite the neck tangent so snout looks lively)
        val headCenter = pts[0]
        val neckPoint = pts[2]
        val backDx = neckPoint.x - headCenter.x
        val backDy = neckPoint.y - headCenter.y
        val forwardAngle = atan2(-backDy, -backDx)
        val fx = cos(forwardAngle)
        val fy = sin(forwardAngle)
        val rx = -fy
        val ry = fx

        val headLen = cell * 0.25f
        val headWidth = cell * 0.21f

        // Forked Crimson Tongue flicking ahead of snout
        val tongueBase = Offset(headCenter.x + fx * headLen * 0.90f, headCenter.y + fy * headLen * 0.90f)
        val tongueMid = Offset(headCenter.x + fx * headLen * 1.48f, headCenter.y + fy * headLen * 1.48f)
        val forkLen = headLen * 0.42f
        val forkSpread = headWidth * 0.36f
        val forkL = Offset(
            tongueMid.x + fx * forkLen + rx * forkSpread,
            tongueMid.y + fy * forkLen + ry * forkSpread
        )
        val forkR = Offset(
            tongueMid.x + fx * forkLen - rx * forkSpread,
            tongueMid.y + fy * forkLen - ry * forkSpread
        )
        val tongueStroke = (cell * 0.032f).coerceAtLeast(1.2f)
        drawLine(Color(0xFFFF334B), tongueBase, tongueMid, strokeWidth = tongueStroke, cap = StrokeCap.Round)
        drawLine(Color(0xFFFF334B), tongueMid, forkL, strokeWidth = tongueStroke * 0.85f, cap = StrokeCap.Round)
        drawLine(Color(0xFFFF334B), tongueMid, forkR, strokeWidth = tongueStroke * 0.85f, cap = StrokeCap.Round)

        // Sculpted Head Silhouette (tapered teardrop oval oriented along forwardAngle)
        val snoutTip = Offset(headCenter.x + fx * headLen, headCenter.y + fy * headLen)
        val cheekL = Offset(headCenter.x + rx * headWidth - fx * headLen * 0.15f, headCenter.y + ry * headWidth - fy * headLen * 0.15f)
        val cheekR = Offset(headCenter.x - rx * headWidth - fx * headLen * 0.15f, headCenter.y - ry * headWidth - fy * headLen * 0.15f)
        val jawBack = Offset(headCenter.x - fx * headLen * 0.85f, headCenter.y - fy * headLen * 0.85f)

        val headPath = Path().apply {
            moveTo(snoutTip.x, snoutTip.y)
            quadraticTo(
                headCenter.x + fx * headLen * 0.55f + rx * headWidth * 1.05f,
                headCenter.y + fy * headLen * 0.55f + ry * headWidth * 1.05f,
                cheekL.x,
                cheekL.y
            )
            quadraticTo(
                jawBack.x + rx * headWidth * 0.65f,
                jawBack.y + ry * headWidth * 0.65f,
                jawBack.x,
                jawBack.y
            )
            quadraticTo(
                jawBack.x - rx * headWidth * 0.65f,
                jawBack.y - ry * headWidth * 0.65f,
                cheekR.x,
                cheekR.y
            )
            quadraticTo(
                headCenter.x + fx * headLen * 0.55f - rx * headWidth * 1.05f,
                headCenter.y + fy * headLen * 0.55f - ry * headWidth * 1.05f,
                snoutTip.x,
                snoutTip.y
            )
            close()
        }

        // Head shadow + rich fill + rim highlight
        drawCircle(
            color = Color(0x45000000),
            radius = headWidth * 1.15f,
            center = headCenter + shadowShift
        )
        drawPath(path = headPath, color = sp.bodyDark)
        drawPath(
            path = headPath,
            color = sp.bodyMid,
            style = Stroke(width = (cell * 0.03f).coerceAtLeast(1.2f), join = StrokeJoin.Round)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(sp.bodyHighlight.copy(alpha = 0.80f), sp.bodyMid, sp.bodyDark),
                center = Offset(headCenter.x + fx * headLen * 0.10f, headCenter.y + fy * headLen * 0.10f),
                radius = headWidth * 0.92f
            ),
            radius = headWidth * 0.82f,
            center = headCenter
        )

        // Twin Glossy Eyes + Dark Slit Pupils + Specular Glints
        val eyeForward = headLen * 0.24f
        val eyeSide = headWidth * 0.52f
        val eyeR = (cell * 0.068f).coerceAtLeast(2.2f)
        val eyeL = Offset(headCenter.x + fx * eyeForward + rx * eyeSide, headCenter.y + fy * eyeForward + ry * eyeSide)
        val eyeRPos = Offset(headCenter.x + fx * eyeForward - rx * eyeSide, headCenter.y + fy * eyeForward - ry * eyeSide)
        listOf(eyeL, eyeRPos).forEach { eye ->
            drawCircle(Color(0xFF140D09), radius = eyeR * 1.18f, center = eye)
            drawCircle(sp.eyeIris, radius = eyeR, center = eye)
            drawCircle(
                Color(0xFF0E0907),
                radius = eyeR * 0.52f,
                center = Offset(eye.x + fx * eyeR * 0.18f, eye.y + fy * eyeR * 0.18f)
            )
            drawCircle(
                Color.White,
                radius = eyeR * 0.26f,
                center = Offset(eye.x - eyeR * 0.26f, eye.y - eyeR * 0.26f)
            )
        }
    }
}
