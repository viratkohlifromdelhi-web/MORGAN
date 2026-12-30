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
import androidx.compose.ui.graphics.drawscope.clipPath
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

private data class EditorialBoardPalette(
    val isDark: Boolean,
    val tileA: Color,
    val tileB: Color,
    val tileTopSheen: Color,
    val gridSeam: Color,
    val numberColor: Color,
    val numberHaloColor: Color,
    val numberOnAccent: Color,
    val chevronColor: Color,
    val startPillBg: Color,
    val startPillBorder: Color,
    val startPillText: Color,
    val crownGlowBright: Color,
    val crownGoldBright: Color,
    val crownGoldDeep: Color,
    val frameOuterTop: Color,
    val frameOuterBottom: Color,
    val frameBrassHairline: Color
)

private data class EditorialSnakePalette(
    val bodyLight: Color,
    val bodyMid: Color,
    val bodyDark: Color,
    val outlineColor: Color,
    val dorsalPattern: Color,
    val eyeIris: Color
)

private data class ClassicMintSnakeStyle(
    val bodyColor: Color,
    val patternColor: Color,
    val bellyColor: Color,
    val facesLeft: Boolean,
    val useStripes: Boolean
)

/**
 * Shared board geometry & curve math used by BOTH the static offscreen board renderer
 * and the live animated pawn path evaluator:
 * - [SnakesBoardTheme.CLASSIC_MINT]: exact Catmull-Rom splines matching the 8 classic illustrated serpents.
 * - Editorial themes ([SnakesBoardTheme.ESPRESSO_ROYAL], [SnakesBoardTheme.CLASSIC_HERITAGE],
 *   [SnakesBoardTheme.VIPERS_DEN]): 64-point double-S sinusoidal serpent spines anchored cleanly clear of
 *   top-left tile numerals.
 */
object SnakesBoardGeometry {

    /** Exact center pixel coordinate of square `1..gridSize^2` inside a square canvas of `boardSizePx`. */
    fun squareCenterPx(square: Int, boardSizePx: Float, gridSize: Int = 10): Offset {
        val g = if (gridSize == 8) 8 else 10
        val cell = boardSizePx / g.toFloat()
        val (rowFromTop, col) = squareToRowCol(square, g)
        return Offset(
            x = (col + 0.5f) * cell,
            y = (rowFromTop + 0.5f) * cell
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
        count == 4 -> {
            val slot = when (index % 4) {
                0 -> Offset(-cellSizePx * 0.21f, cellSizePx * 0.19f)
                1 -> Offset(cellSizePx * 0.21f, cellSizePx * 0.19f)
                2 -> Offset(cellSizePx * 0.21f, -cellSizePx * 0.15f)
                else -> Offset(-cellSizePx * 0.18f, -cellSizePx * 0.15f)
            }
            slot to 0.66f
        }
        count == 5 -> {
            // 2 on upper row (shifted slightly right of top-left square numeral) + 3 on lower row
            val slot = when (index % 5) {
                0 -> Offset(-cellSizePx * 0.04f, -cellSizePx * 0.16f)
                1 -> Offset(cellSizePx * 0.24f, -cellSizePx * 0.16f)
                2 -> Offset(-cellSizePx * 0.26f, cellSizePx * 0.21f)
                3 -> Offset(0f, cellSizePx * 0.21f)
                else -> Offset(cellSizePx * 0.26f, cellSizePx * 0.21f)
            }
            slot to 0.58f
        }
        else -> {
            // 6 players: clean 2x3 mini-cluster so every seat color stays distinct and readable
            val col = index % 3
            val row = (index / 3) % 2
            val x = when (col) {
                0 -> -cellSizePx * 0.26f
                1 -> 0f
                else -> cellSizePx * 0.26f
            }
            val y = if (row == 0) -cellSizePx * 0.14f else cellSizePx * 0.22f
            Offset(x, y) to 0.54f
        }
    }

    /**
     * Exact ladder rail endpoints anchored strictly to [squareCenterPx] of `startSq` and `endSq`.
     */
    internal fun ladderEndpointsPx(
        startSq: Int,
        endSq: Int,
        boardSizePx: Float,
        theme: SnakesBoardTheme
    ): Pair<Offset, Offset> {
        val a = squareCenterPx(startSq, boardSizePx)
        val b = squareCenterPx(endSq, boardSizePx)
        return a to b
    }

    /** Exact point along ladder centerline from `startSq` (`t = 0f`) to `endSq` (`t = 1f`). */
    fun evaluateLadderPoint(
        startSq: Int,
        endSq: Int,
        t: Float,
        boardSizePx: Float,
        theme: SnakesBoardTheme = SnakesBoardTheme.CLASSIC_MINT
    ): Offset {
        val clampedT = t.coerceIn(0f, 1f)
        val (a, b) = ladderEndpointsPx(startSq, endSq, boardSizePx, theme)
        return Offset(
            x = a.x + (b.x - a.x) * clampedT,
            y = a.y + (b.y - a.y) * clampedT
        )
    }

    /**
     * Smooth double-S sinusoidal serpent spine anchored STRICTLY to:
     * - `t = 0f` -> exact [squareCenterPx] of `headSq`
     * - `t = 1f` -> exact [squareCenterPx] of `tailSq`
     *
     * Because `sin(u * PI)` is `0` at both `u = 0f` and `u = 1f`, every snake's head sits
     * centered strictly inside `headSq` and its tail tip ends strictly inside `tailSq`,
     * guaranteeing 100% visual-to-engine alignment across all 4 board themes.
     */
    private fun evaluateAnchoredSnakePoint(
        headSq: Int,
        tailSq: Int,
        t: Float,
        boardSizePx: Float
    ): Offset {
        val u = t.coerceIn(0f, 1f)
        val cell = boardSizePx / 10f
        val head = squareCenterPx(headSq, boardSizePx)
        val tail = squareCenterPx(tailSq, boardSizePx)

        val dx = tail.x - head.x
        val dy = tail.y - head.y
        val length = hypot(dx, dy).coerceAtLeast(1f)
        val nx = -dy / length
        val ny = dx / length

        val lengthCells = length / cell
        val waves = if (lengthCells >= 3.2f) 1.75f else 1.25f
        val chirality = if ((headSq + tailSq) % 2 == 0) 1f else -1f

        val envelope = sin(u * PI).coerceAtLeast(0.0).pow(0.85).toFloat()
        val sway = (cell * 0.38f) * envelope * sin(u * PI * 2.0 * waves).toFloat() * chirality

        return Offset(
            x = head.x + dx * u + nx * sway,
            y = head.y + dy * u + ny * sway
        )
    }

    /**
     * Exact serpent spine point for `(headSq -> tailSq)` under the active [theme].
     * `t = 0f` is the exact center of `headSq`, `t = 1f` is the exact center of `tailSq`.
     */
    fun evaluateSnakePoint(
        headSq: Int,
        tailSq: Int,
        t: Float,
        boardSizePx: Float,
        theme: SnakesBoardTheme = SnakesBoardTheme.CLASSIC_MINT
    ): Offset = evaluateAnchoredSnakePoint(headSq, tailSq, t, boardSizePx)

    /**
     * Unit normal vector perpendicular to the serpent spine tangent at parameter `t`.
     */
    fun evaluateSnakeNormal(
        headSq: Int,
        tailSq: Int,
        t: Float,
        boardSizePx: Float,
        theme: SnakesBoardTheme = SnakesBoardTheme.CLASSIC_MINT
    ): Offset {
        val eps = 0.008f
        val t0 = (t - eps).coerceIn(0f, 1f)
        val t1 = (t + eps).coerceIn(0f, 1f)
        val p0 = evaluateSnakePoint(headSq, tailSq, t0, boardSizePx, theme)
        val p1 = evaluateSnakePoint(headSq, tailSq, t1, boardSizePx, theme)
        val tx = p1.x - p0.x
        val ty = p1.y - p0.y
        val len = hypot(tx, ty).coerceAtLeast(1e-4f)
        return Offset(-ty / len, tx / len)
    }

    /**
     * Samples `samples + 1` points along the shared serpent spine for the given [theme].
     */
    fun buildSnakeCurvePoints(
        headSq: Int,
        tailSq: Int,
        boardSizePx: Float,
        theme: SnakesBoardTheme = SnakesBoardTheme.CLASSIC_MINT,
        samples: Int = 64
    ): List<Offset> {
        val safeSamples = samples.coerceAtLeast(16)
        return List(safeSamples + 1) { i ->
            evaluateSnakePoint(headSq, tailSq, i.toFloat() / safeSamples.toFloat(), boardSizePx, theme)
        }
    }
}

/**
 * Supersampled 2.5D sculpted royal pawn cache keyed strictly to [SnakesSeat] so every player's
 * board pawn matches their exact seat color (`RUBY`, `SAPPHIRE`, `AMBER`, `EMERALD`) with crisp
 * pedestal contrast on both bright mint/parchment and dark walnut/emerald boards.
 */
object SnakesPawnSpriteCache {
    private val cache = ConcurrentHashMap<SnakesSeat, ImageBitmap>()

    fun getSprite(seat: SnakesSeat): ImageBitmap = cache.getOrPut(seat) {
        renderSculptedPawn(seat)
    }

    fun clear() {
        cache.clear()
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

            // 1. Soft elliptical grounded contact shadow (strong contrast on Mint & Teal tiles)
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x88000000), Color(0x36000000), Color.Transparent),
                    center = Offset(cx, baseY + 12f),
                    radius = w * 0.37f
                ),
                topLeft = Offset(cx - w * 0.37f, baseY - 10f),
                size = Size(w * 0.74f, 46f)
            )

            // 2. Lower metallic gold plinth ring with crisp charcoal rim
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
                color = Color(0xAA12161A),
                topLeft = Offset(cx - w * 0.30f, baseY - 22f),
                size = Size(w * 0.60f, 38f),
                style = Stroke(width = 4.2f)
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

            // 4. Tapered hourglass royal pawn stem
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
                color = Color(0x88120C09),
                style = Stroke(width = 3.6f, join = StrokeJoin.Round)
            )

            // Specular highlight ribbon along left contour of stem
            val sheenPath = Path().apply {
                moveTo(cx - w * 0.13f, baseY - 22f)
                quadraticTo(cx - w * 0.08f, h * 0.62f, cx - w * 0.055f, neckY + 8f)
            }
            drawPath(
                path = sheenPath,
                color = Color.White.copy(alpha = 0.38f),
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
                color = Color(0x771A120A),
                topLeft = Offset(cx - w * 0.145f, neckY - 10f),
                size = Size(w * 0.29f, 22f),
                style = Stroke(width = 2.8f)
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
            drawCircle(
                color = Color(0x8012161A),
                radius = headRadius,
                center = headCenter,
                style = Stroke(width = 3.8f)
            )
            drawCircle(
                color = rimGold.copy(alpha = 0.55f),
                radius = headRadius - 2.2f,
                center = headCenter,
                style = Stroke(width = 2.0f)
            )
            drawOval(
                color = Color.White.copy(alpha = 0.74f),
                topLeft = Offset(headCenter.x - headRadius * 0.56f, headCenter.y - headRadius * 0.62f),
                size = Size(headRadius * 0.44f, headRadius * 0.28f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.48f),
                radius = headRadius * 0.10f,
                center = Offset(headCenter.x - headRadius * 0.12f, headCenter.y - headRadius * 0.28f)
            )
        }
        return bitmap
    }
}

/**
 * Offscreen `ImageBitmap` board cache keyed by `(boardSizePx, theme)` so all 4 curated board themes
 * render ONCE per layout/theme change — guaranteeing locked 60fps gameplay animation.
 */
object SnakesBoardCache {
    private data class CacheKey(
        val sizePx: Int,
        val theme: SnakesBoardTheme,
        val gameMode: com.example.ludo.SnakesGameMode
    )

    private val cache = ConcurrentHashMap<CacheKey, ImageBitmap>()

    private val CLASSIC_MINT_LIGHT = Color(0xFFDAF2DF)
    private val CLASSIC_MINT_TEAL = Color(0xFF469BA4)
    private val CLASSIC_MINT_INK = Color(0xFF1A2126)
    private val CLASSIC_MINT_NUM = Color(0xFF11161A)

    fun getOrRender(
        sizePx: Int,
        theme: SnakesBoardTheme,
        gameMode: com.example.ludo.SnakesGameMode = com.example.ludo.SnakesGameMode.CLASSIC_100
    ): ImageBitmap {
        val safeSize = sizePx.coerceIn(240, 1800)
        val key = CacheKey(safeSize, theme, gameMode)
        return cache.getOrPut(key) {
            if (cache.size > 10) {
                cache.clear()
            }
            renderStaticBoard(safeSize, theme, gameMode)
        }
    }

    fun clear() {
        cache.clear()
    }

    private fun editorialPaletteFor(theme: SnakesBoardTheme): EditorialBoardPalette = when (theme) {
        SnakesBoardTheme.ESPRESSO_ROYAL -> EditorialBoardPalette(
            isDark = true,
            tileA = Color(0xFF292735),
            tileB = Color(0xFF1B1A25),
            tileTopSheen = Color(0x10FFF8E9),
            gridSeam = Color(0xFF454356),
            numberColor = Color(0xFFFFF6E5),
            numberHaloColor = Color(0xB8000000),
            numberOnAccent = Color(0xFFFFEDC2),
            chevronColor = Color(0x3DFFF6E5),
            startPillBg = Color(0xFF9F3029),
            startPillBorder = Color(0x66FFB09B),
            startPillText = Color(0xFFFFF6E5),
            crownGlowBright = Color(0x44E8BA5A),
            crownGoldBright = Color(0xFFFFE184),
            crownGoldDeep = Color(0xFFC58A24),
            frameOuterTop = Color(0xFF373448),
            frameOuterBottom = Color(0xFF191821),
            frameBrassHairline = Color(0xFFE2B744)
        )
        SnakesBoardTheme.CLASSIC_HERITAGE -> EditorialBoardPalette(
            isDark = false,
            tileA = Color(0xFFFFF8EA),
            tileB = Color(0xFFEDE1CA),
            tileTopSheen = Color(0x18FFFFFF),
            gridSeam = Color(0x55755737),
            numberColor = Color(0xFF3B2A1E),
            numberHaloColor = Color(0xC0FAF3E6),
            numberOnAccent = Color(0xFF2A1C10),
            chevronColor = Color(0x3D3B2A1E),
            startPillBg = Color(0xFF244A88),
            startPillBorder = Color(0x6687B8FF),
            startPillText = Color(0xFFFFF8EA),
            crownGlowBright = Color(0x52E8BA5A),
            crownGoldBright = Color(0xFFFFD864),
            crownGoldDeep = Color(0xFFB87B16),
            frameOuterTop = Color(0xFF34354B),
            frameOuterBottom = Color(0xFF202130),
            frameBrassHairline = Color(0xFFE2B744)
        )
        else -> EditorialBoardPalette(
            isDark = true,
            tileA = Color(0xFF173027),
            tileB = Color(0xFF0E1F19),
            tileTopSheen = Color(0x0DA8FFE0),
            gridSeam = Color(0xFF335C4B),
            numberColor = Color(0xFFEBF7F1),
            numberHaloColor = Color(0xC0000000),
            numberOnAccent = Color(0xFFFFEBA8),
            chevronColor = Color(0x3DA8FFE0),
            startPillBg = Color(0xFF244A88),
            startPillBorder = Color(0x6687B8FF),
            startPillText = Color(0xFFFFF6E5),
            crownGlowBright = Color(0x44E8BA5A),
            crownGoldBright = Color(0xFFFFE07A),
            crownGoldDeep = Color(0xFFC4861C),
            frameOuterTop = Color(0xFF1F3D31),
            frameOuterBottom = Color(0xFF0B1914),
            frameBrassHairline = Color(0xFF658FE0)
        )
    }

    /**
     * Four rich editorial jewel palettes for the sinuous double-S serpents.
     */
    private fun editorialSnakePalettes(): List<EditorialSnakePalette> = listOf(
        // 1. Deep Emerald Jade
        EditorialSnakePalette(
            bodyLight = Color(0xFF269C68),
            bodyMid = Color(0xFF1B7750),
            bodyDark = Color(0xFF12583B),
            outlineColor = Color(0xFF120C08),
            dorsalPattern = Color(0xFFBDF5DB),
            eyeIris = Color(0xFFF6C654)
        ),
        // 2. Burnished Crimson
        EditorialSnakePalette(
            bodyLight = Color(0xFFD44545),
            bodyMid = Color(0xFFA62B2E),
            bodyDark = Color(0xFF731B1F),
            outlineColor = Color(0xFF120C08),
            dorsalPattern = Color(0xFFFFD0B8),
            eyeIris = Color(0xFFFFD966)
        ),
        // 3. Antique Amber-Gold
        EditorialSnakePalette(
            bodyLight = Color(0xFFDDA03A),
            bodyMid = Color(0xFFAE7322),
            bodyDark = Color(0xFF7A4B12),
            outlineColor = Color(0xFF120C08),
            dorsalPattern = Color(0xFFFFECC2),
            eyeIris = Color(0xFFFFE580)
        ),
        // 4. Royal Sapphire-Teal
        EditorialSnakePalette(
            bodyLight = Color(0xFF2A8FA8),
            bodyMid = Color(0xFF1D6B82),
            bodyDark = Color(0xFF12485B),
            outlineColor = Color(0xFF120C08),
            dorsalPattern = Color(0xFFC2ECF7),
            eyeIris = Color(0xFFF6C654)
        )
    )

    private fun classicMintSnakeStyleFor(headSq: Int): ClassicMintSnakeStyle = when (headSq) {
        98 -> ClassicMintSnakeStyle(
            bodyColor = Color(0xFFF5C731),
            patternColor = Color(0xFF7AA83B),
            bellyColor = Color(0xFFFDE88A),
            facesLeft = true,
            useStripes = false
        )
        95 -> ClassicMintSnakeStyle(
            bodyColor = Color(0xFFF46471),
            patternColor = Color(0xFFF9A49A),
            bellyColor = Color(0xFFFFD0CA),
            facesLeft = false,
            useStripes = true
        )
        92 -> ClassicMintSnakeStyle(
            bodyColor = Color(0xFF86C846),
            patternColor = Color(0xFF4B8B2D),
            bellyColor = Color(0xFFC2E88A),
            facesLeft = true,
            useStripes = true
        )
        87 -> ClassicMintSnakeStyle(
            bodyColor = Color(0xFF4CC6EE),
            patternColor = Color(0xFFF4CA4B),
            bellyColor = Color(0xFFAEE8FA),
            facesLeft = false,
            useStripes = false
        )
        67 -> ClassicMintSnakeStyle(
            bodyColor = Color(0xFFE9594D),
            patternColor = Color(0xFFF8B1A5),
            bellyColor = Color(0xFFFCAFA3),
            facesLeft = true,
            useStripes = false
        )
        63 -> ClassicMintSnakeStyle(
            bodyColor = Color(0xFFA844C7),
            patternColor = Color(0xFFDE8CE8),
            bellyColor = Color(0xFFE6B6F2),
            facesLeft = true,
            useStripes = false
        )
        60 -> ClassicMintSnakeStyle(
            bodyColor = Color(0xFFF26829),
            patternColor = Color(0xFFF9CE3C),
            bellyColor = Color(0xFFFFB76B),
            facesLeft = false,
            useStripes = false
        )
        else -> ClassicMintSnakeStyle(
            bodyColor = Color(0xFFF5C731),
            patternColor = Color(0xFFE95496),
            bellyColor = Color(0xFFFDE88A),
            facesLeft = true,
            useStripes = true
        )
    }

    private fun renderStaticBoard(
        sizePx: Int,
        theme: SnakesBoardTheme,
        gameMode: com.example.ludo.SnakesGameMode = com.example.ludo.SnakesGameMode.CLASSIC_100
    ): ImageBitmap {
        val bitmap = ImageBitmap(
            width = sizePx,
            height = sizePx,
            config = ImageBitmapConfig.Argb8888
        )
        val canvas = ComposeCanvas(bitmap)
        val drawScope = CanvasDrawScope()

        drawScope.draw(
            density = Density(1f, 1f),
            layoutDirection = LayoutDirection.Ltr,
            canvas = canvas,
            size = Size(sizePx.toFloat(), sizePx.toFloat())
        ) {
            val boardF = sizePx.toFloat()
            if (gameMode == com.example.ludo.SnakesGameMode.FAST_64) {
                renderFast64Board(boardF, theme)
            } else {
                if (theme == SnakesBoardTheme.CLASSIC_MINT) {
                    renderClassicMintBoard(boardF)
                } else {
                    renderEditorialTabletopBoard(boardF, theme)
                }
                if (gameMode == com.example.ludo.SnakesGameMode.SHIELDS_BOOSTS) {
                    drawModifierTileBadges(
                        cell = boardF / 10f,
                        gridSize = 10,
                        boostTiles = SnakesBoardPresets.BOOST_TILES,
                        shieldTiles = SnakesBoardPresets.SHIELD_TILES
                    )
                }
            }
        }
        return bitmap
    }

    private fun DrawScope.renderFast64Board(boardF: Float, theme: SnakesBoardTheme) {
        val g = 8
        val cell = boardF / g.toFloat()
        val isMint = theme == SnakesBoardTheme.CLASSIC_MINT
        val palette = if (isMint) null else editorialPaletteFor(theme)
        val tileLight = if (isMint) CLASSIC_MINT_LIGHT else palette!!.tileA
        val tileDark = if (isMint) CLASSIC_MINT_TEAL else palette!!.tileB
        val numColor = if (isMint) CLASSIC_MINT_NUM else palette!!.numberColor

        for (sq in 1..64) {
            val (row, col) = squareToRowCol(sq, g)
            val rowFromBottom = (g - 1) - row
            val isEven = (rowFromBottom + col) % 2 == 0
            val tl = Offset(col * cell, row * cell)
            drawRect(
                color = if (isEven) tileLight else tileDark,
                topLeft = tl,
                size = Size(cell + 0.5f, cell + 0.5f)
            )
            drawRect(
                color = Color.Black.copy(alpha = 0.08f),
                topLeft = tl,
                size = Size(cell, cell),
                style = Stroke(width = 1f)
            )
            if (sq == 64) {
                val c = Offset(tl.x + cell * 0.5f, tl.y + cell * 0.52f)
                drawCircle(color = Color(0xFFF59E0B).copy(alpha = 0.35f), radius = cell * 0.38f, center = c)
                drawCircle(color = Color(0xFFD97706), radius = cell * 0.25f, center = c, style = Stroke(width = cell * 0.055f))
            }
        }

        // Ladders (5 disjoint ascending rails + rungs)
        SnakesBoardPresets.FAST_64_LADDERS.forEach { (fromSq, toSq) ->
            val p0 = SnakesBoardGeometry.squareCenterPx(fromSq, boardF, g)
            val p1 = SnakesBoardGeometry.squareCenterPx(toSq, boardF, g)
            val dx = p1.x - p0.x
            val dy = p1.y - p0.y
            val len = hypot(dx, dy).coerceAtLeast(1f)
            val nx = -dy / len
            val ny = dx / len
            val halfW = cell * 0.16f
            val railW = (cell * 0.065f).coerceAtLeast(2.2f)
            val rungW = (cell * 0.048f).coerceAtLeast(1.8f)

            drawLine(Color(0x66000000), Offset(p0.x + nx * halfW + 2f, p0.y + ny * halfW + 3f), Offset(p1.x + nx * halfW + 2f, p1.y + ny * halfW + 3f), railW, StrokeCap.Round)
            drawLine(Color(0x66000000), Offset(p0.x - nx * halfW + 2f, p0.y - ny * halfW + 3f), Offset(p1.x - nx * halfW + 2f, p1.y - ny * halfW + 3f), railW, StrokeCap.Round)
            val rungs = (len / (cell * 0.42f)).toInt().coerceIn(3, 12)
            for (r in 1 until rungs) {
                val t = r.toFloat() / rungs.toFloat()
                val mx = p0.x + dx * t
                val my = p0.y + dy * t
                drawLine(Color(0xFFD6A85A), Offset(mx - nx * halfW, my - ny * halfW), Offset(mx + nx * halfW, my + ny * halfW), rungW, StrokeCap.Round)
            }
            drawLine(Color(0xFF9A5B25), Offset(p0.x + nx * halfW, p0.y + ny * halfW), Offset(p1.x + nx * halfW, p1.y + ny * halfW), railW, StrokeCap.Round)
            drawLine(Color(0xFF9A5B25), Offset(p0.x - nx * halfW, p0.y - ny * halfW), Offset(p1.x - nx * halfW, p1.y - ny * halfW), railW, StrokeCap.Round)
        }

        // Snakes (5 disjoint descending sinuous curves + crisp head/eyes)
        val snakePalette = listOf(Color(0xFFE03E3E), Color(0xFF8E44AD), Color(0xFFF26829), Color(0xFF16A085), Color(0xFFD97706))
        SnakesBoardPresets.FAST_64_SNAKES.entries.forEachIndexed { idx, (headSq, tailSq) ->
            val p0 = SnakesBoardGeometry.squareCenterPx(headSq, boardF, g)
            val p1 = SnakesBoardGeometry.squareCenterPx(tailSq, boardF, g)
            val dx = p1.x - p0.x
            val dy = p1.y - p0.y
            val len = hypot(dx, dy).coerceAtLeast(1f)
            val nx = -dy / len
            val ny = dx / len
            val amp = cell * 0.34f
            val path = Path().apply {
                moveTo(p0.x, p0.y)
                for (i in 1..24) {
                    val t = i / 24f
                    val wave = sin(t * PI * 2.0).toFloat() * amp * (1f - t * 0.35f)
                    lineTo(p0.x + dx * t + nx * wave, p0.y + dy * t + ny * wave)
                }
            }
            val bodyColor = snakePalette[idx % snakePalette.size]
            val bodyW = (cell * 0.16f).coerceAtLeast(5f)
            drawPath(path, Color(0x55000000), style = Stroke(width = bodyW * 1.15f, cap = StrokeCap.Round))
            drawPath(path, bodyColor, style = Stroke(width = bodyW, cap = StrokeCap.Round))
            drawPath(path, Color.White.copy(alpha = 0.25f), style = Stroke(width = bodyW * 0.35f, cap = StrokeCap.Round))
            drawCircle(bodyColor, radius = cell * 0.19f, center = p0)
            drawCircle(Color.White, radius = cell * 0.05f, center = Offset(p0.x - cell * 0.06f, p0.y - cell * 0.05f))
            drawCircle(Color.White, radius = cell * 0.05f, center = Offset(p0.x + cell * 0.06f, p0.y - cell * 0.05f))
            drawCircle(Color(0xFF111111), radius = cell * 0.024f, center = Offset(p0.x - cell * 0.06f, p0.y - cell * 0.05f))
            drawCircle(Color(0xFF111111), radius = cell * 0.024f, center = Offset(p0.x + cell * 0.06f, p0.y - cell * 0.05f))
        }

        // Top-layer crisp numerals 1..64
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = numColor.toArgb()
            textSize = (cell * 0.24f).coerceAtLeast(11f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        for (sq in 1..64) {
            val (row, col) = squareToRowCol(sq, g)
            drawContext.canvas.nativeCanvas.drawText(
                sq.toString(),
                col * cell + cell * 0.10f,
                row * cell + cell * 0.29f,
                textPaint
            )
        }
    }

    private fun DrawScope.drawModifierTileBadges(
        cell: Float,
        gridSize: Int,
        boostTiles: Set<Int>,
        shieldTiles: Set<Int>
    ) {
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = (cell * 0.24f).coerceAtLeast(10f)
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        boostTiles.forEach { sq ->
            val (row, col) = squareToRowCol(sq, gridSize)
            val cx = (col + 0.5f) * cell
            val cy = (row + 0.58f) * cell
            drawCircle(color = Color(0xFFD97706).copy(alpha = 0.24f), radius = cell * 0.36f, center = Offset(cx, cy))
            drawCircle(color = Color(0xFFF59E0B), radius = cell * 0.26f, center = Offset(cx, cy))
            drawContext.canvas.nativeCanvas.drawText("+2", cx, cy + cell * 0.09f, badgePaint)
        }
        shieldTiles.forEach { sq ->
            val (row, col) = squareToRowCol(sq, gridSize)
            val cx = (col + 0.5f) * cell
            val cy = (row + 0.58f) * cell
            val shieldPath = Path().apply {
                moveTo(cx, cy - cell * 0.27f)
                lineTo(cx + cell * 0.23f, cy - cell * 0.16f)
                lineTo(cx + cell * 0.20f, cy + cell * 0.07f)
                quadraticTo(cx, cy + cell * 0.29f, cx, cy + cell * 0.29f)
                quadraticTo(cx, cy + cell * 0.29f, cx - cell * 0.20f, cy + cell * 0.07f)
                lineTo(cx - cell * 0.23f, cy - cell * 0.16f)
                close()
            }
            drawCircle(color = Color(0xFF06B6D4).copy(alpha = 0.24f), radius = cell * 0.36f, center = Offset(cx, cy))
            drawPath(shieldPath, color = Color(0xFF0891B2))
            drawPath(shieldPath, color = Color.White, style = Stroke(width = (cell * 0.038f).coerceAtLeast(1.2f)))
            drawContext.canvas.nativeCanvas.drawText("S", cx, cy + cell * 0.08f, badgePaint)
        }
    }

    // ============================================================================================
    // THEME 4 (DEFAULT): CLASSIC MINT & TEAL — SCALABLE VECTOR BOARD
    // ============================================================================================

    private fun DrawScope.renderClassicMintBoard(boardF: Float) {
        val cell = boardF / 10f
        val preset = SnakesBoardPresets.classicMint

        // 1. Crisp 10×10 Mint-Cream (#DAF2DF) & Ocean Teal (#469BA4) grid with subtle cell borders + Sq 100 Trophy
        drawClassicMintGridSurface(cell, preset.ladders.keys, preset.snakes.keys)

        // 2. 8 Comic-Outlined White/Silver Ladders strictly anchored to squareCenterPx(startSq..endSq)
        preset.ladders.forEach { (startSq, endSq) ->
            drawClassicMintLadder(startSq, endSq, boardF, cell)
        }

        // 3. 8 Illustrated Comic-Outlined Snakes strictly anchored to squareCenterPx(headSq..tailSq)
        preset.snakes.forEach { (headSq, tailSq) ->
            drawClassicMintSnake(
                headSq = headSq,
                tailSq = tailSq,
                boardF = boardF,
                cell = cell,
                style = classicMintSnakeStyleFor(headSq)
            )
        }

        // 4. TOP LAYER: Legible corner numerals (1..100) rendered LAST via shared squareToRowCol(sq)
        drawClassicMintCornerNumerals(cell)

        // 5. Bold dark charcoal outer frame (#1A2126)
        val frameW = (cell * 0.135f).coerceIn(3.5f, 8.5f)
        drawRect(
            color = CLASSIC_MINT_INK,
            topLeft = Offset(frameW * 0.5f, frameW * 0.5f),
            size = Size(boardF - frameW, boardF - frameW),
            style = Stroke(width = frameW)
        )
    }

    private fun DrawScope.drawClassicMintGridSurface(
        cell: Float,
        ladderStarts: Set<Int>,
        snakeHeads: Set<Int>
    ) {
        val borderW = (cell * 0.022f).coerceIn(0.8f, 1.8f)
        val seamColor = CLASSIC_MINT_INK.copy(alpha = 0.22f)

        for (sq in 1..100) {
            val (row, col) = squareToRowCol(sq)
            val rowFromBottom = 9 - row
            val left = col * cell
            val top = row * cell
            // Sq 1 (rowFromBottom=0, col=0) is Mint-Cream; Sq 100 (rowFromBottom=9, col=0) is Ocean Teal
            val isMint = (rowFromBottom + col) % 2 == 0
            val tileColor = if (isMint) CLASSIC_MINT_LIGHT else CLASSIC_MINT_TEAL

            drawRect(
                color = tileColor,
                topLeft = Offset(left, top),
                size = Size(cell, cell)
            )

            if (sq in ladderStarts) {
                val center = Offset(left + cell * 0.50f, top + cell * 0.50f)
                drawCircle(
                    color = Color(0x281B8A5A),
                    radius = cell * 0.42f,
                    center = center
                )
            } else if (sq in snakeHeads) {
                val center = Offset(left + cell * 0.50f, top + cell * 0.50f)
                drawCircle(
                    color = Color(0x28D62828),
                    radius = cell * 0.42f,
                    center = center
                )
            }

            // Crisp subtle cell seam (~0.75dp) so every 10×10 box is cleanly delineated
            drawRect(
                color = seamColor,
                topLeft = Offset(left, top),
                size = Size(cell, cell),
                style = Stroke(width = borderW)
            )

            if (sq == 100) {
                drawClassicMintTrophy(left, top, cell)
            }
        }
    }

    private fun DrawScope.drawClassicMintCornerNumerals(cell: Float) {
        val textSizePx = (cell * 0.255f).coerceIn(11f, 34f)
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = textSizePx
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            fontFeatureSettings = "tnum"
            color = Color(0xD8FFFFFF).toArgb()
            style = Paint.Style.FILL_AND_STROKE
            strokeWidth = (cell * 0.055f).coerceIn(1.8f, 4.0f)
            strokeJoin = Paint.Join.ROUND
        }
        val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = textSizePx
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            fontFeatureSettings = "tnum"
            color = CLASSIC_MINT_NUM.toArgb()
        }

        for (sq in 1..100) {
            val (row, col) = squareToRowCol(sq)
            val x = col * cell + cell * 0.10f
            val y = row * cell + cell * 0.285f
            val label = sq.toString()
            drawContext.canvas.nativeCanvas.drawText(label, x, y, haloPaint)
            drawContext.canvas.nativeCanvas.drawText(label, x, y, numPaint)
        }
    }

    private fun DrawScope.drawClassicMintTrophy(left: Float, top: Float, cell: Float) {
        val cx = left + cell * 0.50f
        val inkW = (cell * 0.042f).coerceIn(1.3f, 3.0f)
        val goldBright = Color(0xFFF2B73B)
        val goldShade = Color(0xFFD98D26)
        val goldSpec = Color(0xFFFFE58F)
        val baseBrown = Color(0xFF8B5125)
        val baseBrownDark = Color(0xFF633616)

        val cupTopY = top + cell * 0.10f
        val cupBotY = top + cell * 0.45f
        val cupTopHalf = cell * 0.21f
        val cupMidHalf = cell * 0.165f
        val stemBotY = top + cell * 0.55f
        val pedBotY = top + cell * 0.64f

        // Curved left & right side handles
        val handleL = Path().apply {
            moveTo(cx - cupTopHalf * 0.90f, cupTopY + cell * 0.05f)
            cubicTo(
                cx - cell * 0.34f, cupTopY + cell * 0.04f,
                cx - cell * 0.33f, cupBotY - cell * 0.05f,
                cx - cupMidHalf * 0.65f, cupBotY - cell * 0.04f
            )
        }
        val handleR = Path().apply {
            moveTo(cx + cupTopHalf * 0.90f, cupTopY + cell * 0.05f)
            cubicTo(
                cx + cell * 0.34f, cupTopY + cell * 0.04f,
                cx + cell * 0.33f, cupBotY - cell * 0.05f,
                cx + cupMidHalf * 0.65f, cupBotY - cell * 0.04f
            )
        }
        listOf(handleL, handleR).forEach { hPath ->
            drawPath(hPath, CLASSIC_MINT_INK, style = Stroke(width = inkW * 2.15f, cap = StrokeCap.Round))
            drawPath(hPath, goldBright, style = Stroke(width = inkW * 1.05f, cap = StrokeCap.Round))
        }

        // Stem & trapezoidal pedestal
        val stemRectW = cell * 0.095f
        drawRect(
            color = goldShade,
            topLeft = Offset(cx - stemRectW * 0.5f, cupBotY - cell * 0.02f),
            size = Size(stemRectW, stemBotY - cupBotY + cell * 0.04f)
        )
        drawRect(
            color = CLASSIC_MINT_INK,
            topLeft = Offset(cx - stemRectW * 0.5f, cupBotY - cell * 0.02f),
            size = Size(stemRectW, stemBotY - cupBotY + cell * 0.04f),
            style = Stroke(width = inkW)
        )

        val pedPath = Path().apply {
            moveTo(cx - cell * 0.14f, stemBotY)
            lineTo(cx + cell * 0.14f, stemBotY)
            lineTo(cx + cell * 0.18f, pedBotY)
            lineTo(cx - cell * 0.18f, pedBotY)
            close()
        }
        drawPath(
            path = pedPath,
            brush = Brush.horizontalGradient(
                colors = listOf(baseBrown, baseBrownDark),
                startX = cx - cell * 0.18f,
                endX = cx + cell * 0.18f
            )
        )
        drawPath(pedPath, CLASSIC_MINT_INK, style = Stroke(width = inkW, join = StrokeJoin.Round))

        // Main goblet cup body
        val cupPath = Path().apply {
            moveTo(cx - cupTopHalf, cupTopY)
            lineTo(cx + cupTopHalf, cupTopY)
            cubicTo(
                cx + cupTopHalf * 0.96f, cupBotY - cell * 0.05f,
                cx + cupMidHalf * 0.55f, cupBotY,
                cx, cupBotY
            )
            cubicTo(
                cx - cupMidHalf * 0.55f, cupBotY,
                cx - cupTopHalf * 0.96f, cupBotY - cell * 0.05f,
                cx - cupTopHalf, cupTopY
            )
            close()
        }
        drawPath(
            path = cupPath,
            brush = Brush.horizontalGradient(
                colorStops = arrayOf(
                    0.00f to goldBright,
                    0.48f to goldBright,
                    0.56f to goldShade,
                    1.00f to goldShade
                ),
                startX = cx - cupTopHalf,
                endX = cx + cupTopHalf
            )
        )
        // Left specular glint inside cup
        clipPath(cupPath) {
            drawLine(
                color = goldSpec.copy(alpha = 0.85f),
                start = Offset(cx - cupTopHalf * 0.52f, cupTopY + cell * 0.05f),
                end = Offset(cx - cupTopHalf * 0.36f, cupBotY - cell * 0.08f),
                strokeWidth = (cell * 0.05f).coerceAtLeast(1.6f),
                cap = StrokeCap.Round
            )
        }
        drawPath(cupPath, CLASSIC_MINT_INK, style = Stroke(width = inkW, join = StrokeJoin.Round))

        // Two crisp white 4-point comic sparkles flanking the trophy
        drawSparkleStar(Offset(cx - cell * 0.29f, top + cell * 0.12f), cell * 0.062f)
        drawSparkleStar(Offset(cx + cell * 0.30f, top + cell * 0.44f), cell * 0.070f)
    }

    private fun DrawScope.drawSparkleStar(center: Offset, r: Float) {
        val inner = r * 0.26f
        val star = Path().apply {
            moveTo(center.x, center.y - r)
            lineTo(center.x + inner, center.y - inner)
            lineTo(center.x + r, center.y)
            lineTo(center.x + inner, center.y + inner)
            lineTo(center.x, center.y + r)
            lineTo(center.x - inner, center.y + inner)
            lineTo(center.x - r, center.y)
            lineTo(center.x - inner, center.y - inner)
            close()
        }
        drawPath(star, Color.White)
    }

    private fun DrawScope.drawClassicMintLadder(
        startSq: Int,
        endSq: Int,
        boardF: Float,
        cell: Float
    ) {
        val (rawA, rawB) = SnakesBoardGeometry.ladderEndpointsPx(
            startSq = startSq,
            endSq = endSq,
            boardSizePx = boardF,
            theme = SnakesBoardTheme.CLASSIC_MINT
        )
        val dx = rawB.x - rawA.x
        val dy = rawB.y - rawA.y
        val length = hypot(dx, dy).coerceAtLeast(1f)
        val ux = dx / length
        val uy = dy / length
        val nx = -uy
        val ny = ux

        val trimStart = if (startSq == 79 && endSq == 100) cell * 0.04f else cell * 0.08f
        val trimEnd = if (endSq == 100) cell * 0.02f else cell * 0.08f
        val p0 = Offset(rawA.x + ux * trimStart, rawA.y + uy * trimStart)
        val p1 = Offset(rawB.x - ux * trimEnd, rawB.y - uy * trimEnd)
        val usableLen = (length - trimStart - trimEnd).coerceAtLeast(cell * 0.45f)

        val railHalfGap = cell * 0.165f
        val railW = (cell * 0.082f).coerceAtLeast(3.0f)
        val rungW = (cell * 0.068f).coerceAtLeast(2.4f)
        val inkW = (cell * 0.045f).coerceIn(1.5f, 3.2f)

        val l0 = Offset(p0.x + nx * railHalfGap, p0.y + ny * railHalfGap)
        val l1 = Offset(p1.x + nx * railHalfGap, p1.y + ny * railHalfGap)
        val r0 = Offset(p0.x - nx * railHalfGap, p0.y - ny * railHalfGap)
        val r1 = Offset(p1.x - nx * railHalfGap, p1.y - ny * railHalfGap)

        val whiteRail = Color(0xFFF4F8F9)
        val coolGreyShade = Color(0xFFC2D4DA)
        val rungCount = (usableLen / (cell * 0.24f)).roundToInt().coerceIn(3, 18)

        // Subtle grounded drop shadow
        val sh = Offset(cell * 0.032f, cell * 0.042f)
        drawLine(Color(0x2B000000), l0 + sh, l1 + sh, strokeWidth = railW + inkW * 1.4f, cap = StrokeCap.Butt)
        drawLine(Color(0x2B000000), r0 + sh, r1 + sh, strokeWidth = railW + inkW * 1.4f, cap = StrokeCap.Butt)

        // 1. Tightly spaced comic-outlined rungs
        for (i in 1..rungCount) {
            val f = i.toFloat() / (rungCount + 1).toFloat()
            val a = Offset(l0.x + (l1.x - l0.x) * f, l0.y + (l1.y - l0.y) * f)
            val b = Offset(r0.x + (r1.x - r0.x) * f, r0.y + (r1.y - r0.y) * f)
            drawLine(CLASSIC_MINT_INK, a, b, strokeWidth = rungW + inkW * 1.6f, cap = StrokeCap.Butt)
            drawLine(whiteRail, a, b, strokeWidth = rungW, cap = StrokeCap.Butt)
            drawLine(
                color = coolGreyShade,
                start = Offset(a.x - ux * rungW * 0.24f, a.y - uy * rungW * 0.24f),
                end = Offset(b.x - ux * rungW * 0.24f, b.y - uy * rungW * 0.24f),
                strokeWidth = rungW * 0.34f,
                cap = StrokeCap.Butt
            )
        }

        // 2. Parallel comic-outlined white/silver rails
        listOf(l0 to l1, r0 to r1).forEach { (a, b) ->
            drawLine(CLASSIC_MINT_INK, a, b, strokeWidth = railW + inkW * 1.6f, cap = StrokeCap.Square)
            drawLine(whiteRail, a, b, strokeWidth = railW, cap = StrokeCap.Butt)
            drawLine(
                color = coolGreyShade,
                start = Offset(a.x - nx * railW * 0.24f, a.y - ny * railW * 0.24f),
                end = Offset(b.x - nx * railW * 0.24f, b.y - ny * railW * 0.24f),
                strokeWidth = railW * 0.38f,
                cap = StrokeCap.Butt
            )
        }
    }

    private fun DrawScope.drawClassicMintSnake(
        headSq: Int,
        tailSq: Int,
        boardF: Float,
        cell: Float,
        style: ClassicMintSnakeStyle
    ) {
        val sampleCount = 64
        val pts = SnakesBoardGeometry.buildSnakeCurvePoints(
            headSq = headSq,
            tailSq = tailSq,
            boardSizePx = boardF,
            theme = SnakesBoardTheme.CLASSIC_MINT,
            samples = sampleCount
        )
        val normals = List(sampleCount + 1) { i ->
            SnakesBoardGeometry.evaluateSnakeNormal(
                headSq = headSq,
                tailSq = tailSq,
                t = i.toFloat() / sampleCount.toFloat(),
                boardSizePx = boardF,
                theme = SnakesBoardTheme.CLASSIC_MINT
            )
        }

        fun halfWidthAt(t: Float): Float {
            val neckW = cell * 0.155f
            val bodyW = cell * 0.192f
            val tailW = cell * 0.025f
            return when {
                t < 0.10f -> {
                    val k = t / 0.10f
                    neckW + (bodyW - neckW) * sin(k * PI * 0.5).toFloat()
                }
                t <= 0.62f -> {
                    val k = (t - 0.10f) / 0.52f
                    bodyW - (bodyW - cell * 0.155f) * k
                }
                else -> {
                    val u = ((t - 0.62f) / 0.38f).coerceIn(0f, 1f)
                    val taper = (1f - u).pow(1.22f)
                    tailW + (cell * 0.155f - tailW) * taper
                }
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

        fun buildBodyPath(shift: Offset = Offset.Zero): Path = Path().apply {
            moveTo(leftEdge[0].x + shift.x, leftEdge[0].y + shift.y)
            for (i in 1..sampleCount) {
                lineTo(leftEdge[i].x + shift.x, leftEdge[i].y + shift.y)
            }
            lineTo(pts[sampleCount].x + shift.x, pts[sampleCount].y + shift.y)
            for (i in sampleCount downTo 0) {
                lineTo(rightEdge[i].x + shift.x, rightEdge[i].y + shift.y)
            }
            close()
        }

        val inkW = (cell * 0.052f).coerceIn(1.7f, 3.6f)
        val shadowPath = buildBodyPath(Offset(cell * 0.035f, cell * 0.05f))
        val bodyPath = buildBodyPath()

        // 1. Subtle soft contact shadow
        drawPath(shadowPath, Color(0x2E000000))

        // 2. Vibrant solid base fill + clipped pale belly ribbon + clipped dorsal spots/wavy stripes
        drawPath(bodyPath, style.bodyColor)

        clipPath(bodyPath) {
            // Pale highlight ribbon along belly/edge
            val bellyRibbon = Path().apply {
                for (i in 0..sampleCount) {
                    val w = halfWidthAt(i.toFloat() / sampleCount.toFloat())
                    val bx = pts[i].x + normals[i].x * (w * 0.62f)
                    val by = pts[i].y + normals[i].y * (w * 0.62f)
                    if (i == 0) moveTo(bx, by) else lineTo(bx, by)
                }
            }
            drawPath(
                path = bellyRibbon,
                color = style.bellyColor.copy(alpha = 0.72f),
                style = Stroke(width = cell * 0.12f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Dorsal spots or wavy side bands cleanly clipped inside the body polygon
            val step = if (style.useStripes) 5 else 6
            var sideToggle = 1f
            for (i in 4 until sampleCount - 4 step step) {
                val t = i.toFloat() / sampleCount.toFloat()
                val w = halfWidthAt(t)
                val p = pts[i]
                val n = normals[i]
                if (style.useStripes) {
                    val prev = pts[(i - 2).coerceAtLeast(0)]
                    val next = pts[(i + 2).coerceAtMost(sampleCount)]
                    val band = Path().apply {
                        moveTo(prev.x + n.x * w * 1.15f, prev.y + n.y * w * 1.15f)
                        quadraticTo(
                            p.x - n.x * w * 0.15f * sideToggle,
                            p.y - n.y * w * 0.15f * sideToggle,
                            next.x - n.x * w * 1.15f,
                            next.y - n.y * w * 1.15f
                        )
                    }
                    drawPath(
                        path = band,
                        color = style.patternColor,
                        style = Stroke(width = (w * 0.85f).coerceAtLeast(2.2f), cap = StrokeCap.Round)
                    )
                } else {
                    val spotCenter = Offset(
                        p.x - n.x * w * 0.28f * sideToggle,
                        p.y - n.y * w * 0.28f * sideToggle
                    )
                    drawCircle(
                        color = style.patternColor,
                        radius = (w * 0.76f).coerceAtLeast(2.0f),
                        center = spotCenter
                    )
                }
                sideToggle = -sideToggle
            }
        }

        // 3. Crisp uniform dark charcoal comic outline
        drawPath(
            path = bodyPath,
            color = CLASSIC_MINT_INK,
            style = Stroke(width = inkW, join = StrokeJoin.Round, cap = StrokeCap.Round)
        )

        // 4. Rounded Cartoon Comic Snake Head (facing left or right matching reference)
        drawClassicMintSnakeHead(
            headPos = pts[0],
            cell = cell,
            inkW = inkW,
            style = style
        )
    }

    private fun DrawScope.drawClassicMintSnakeHead(
        headPos: Offset,
        cell: Float,
        inkW: Float,
        style: ClassicMintSnakeStyle
    ) {
        val dir = if (style.facesLeft) -1f else 1f
        val headRx = cell * 0.225f
        val headRy = cell * 0.175f
        // Keep the cartoon head centered STRICTLY inside its headSq box so it never leaks into a neighbor
        val hc = headPos

        // Crimson forked tongue flicking cleanly from the snout
        val tongueStart = Offset(hc.x + dir * headRx * 0.78f, hc.y + headRy * 0.38f)
        val tongueMid = Offset(hc.x + dir * headRx * 1.16f, hc.y + headRy * 0.82f)
        val forkA = Offset(tongueMid.x + dir * cell * 0.06f, tongueMid.y + cell * 0.08f)
        val forkB = Offset(tongueMid.x - dir * cell * 0.04f, tongueMid.y + cell * 0.10f)
        val tongueColor = Color(0xFFE53935)
        val tongueStroke = (cell * 0.048f).coerceAtLeast(1.8f)

        drawLine(CLASSIC_MINT_INK, tongueStart, tongueMid, strokeWidth = tongueStroke + inkW * 0.8f, cap = StrokeCap.Round)
        drawLine(CLASSIC_MINT_INK, tongueMid, forkA, strokeWidth = tongueStroke * 0.85f + inkW * 0.6f, cap = StrokeCap.Round)
        drawLine(CLASSIC_MINT_INK, tongueMid, forkB, strokeWidth = tongueStroke * 0.85f + inkW * 0.6f, cap = StrokeCap.Round)
        drawLine(tongueColor, tongueStart, tongueMid, strokeWidth = tongueStroke, cap = StrokeCap.Round)
        drawLine(tongueColor, tongueMid, forkA, strokeWidth = tongueStroke * 0.8f, cap = StrokeCap.Round)
        drawLine(tongueColor, tongueMid, forkB, strokeWidth = tongueStroke * 0.8f, cap = StrokeCap.Round)

        // Rounded sculpted cartoon head silhouette
        val headPath = Path().apply {
            moveTo(hc.x - dir * headRx * 0.85f, hc.y - headRy * 0.45f)
            cubicTo(
                hc.x - dir * headRx * 0.15f, hc.y - headRy * 1.20f,
                hc.x + dir * headRx * 1.05f, hc.y - headRy * 0.90f,
                hc.x + dir * headRx, hc.y + headRy * 0.08f
            )
            cubicTo(
                hc.x + dir * headRx * 0.96f, hc.y + headRy * 0.96f,
                hc.x - dir * headRx * 0.35f, hc.y + headRy * 1.05f,
                hc.x - dir * headRx * 0.85f, hc.y + headRy * 0.42f
            )
            cubicTo(
                hc.x - dir * headRx * 1.05f, hc.y + headRy * 0.12f,
                hc.x - dir * headRx * 1.02f, hc.y - headRy * 0.22f,
                hc.x - dir * headRx * 0.85f, hc.y - headRy * 0.45f
            )
            close()
        }

        drawPath(headPath, style.bodyColor)
        clipPath(headPath) {
            // Soft pale cheek/snout highlight
            drawOval(
                color = style.bellyColor.copy(alpha = 0.55f),
                topLeft = Offset(hc.x - headRx * 0.55f, hc.y + headRy * 0.08f),
                size = Size(headRx * 1.15f, headRy * 0.95f)
            )
        }
        drawPath(headPath, CLASSIC_MINT_INK, style = Stroke(width = inkW, join = StrokeJoin.Round))

        // Cute subtle mouth smile line
        val smilePath = Path().apply {
            moveTo(hc.x + dir * headRx * 0.86f, hc.y + headRy * 0.28f)
            quadraticTo(
                hc.x + dir * headRx * 0.48f, hc.y + headRy * 0.56f,
                hc.x + dir * headRx * 0.12f, hc.y + headRy * 0.36f
            )
        }
        drawPath(
            path = smilePath,
            color = CLASSIC_MINT_INK,
            style = Stroke(width = inkW * 0.72f, cap = StrokeCap.Round)
        )

        // Two bright white comic oval eyes + glossy black pupils
        val eyeRx = cell * 0.072f
        val eyeRy = cell * 0.088f
        val frontEye = Offset(hc.x + dir * headRx * 0.42f, hc.y - headRy * 0.38f)
        val backEye = Offset(hc.x - dir * headRx * 0.08f, hc.y - headRy * 0.44f)
        listOf(backEye, frontEye).forEach { eye ->
            drawOval(
                color = Color.White,
                topLeft = Offset(eye.x - eyeRx, eye.y - eyeRy),
                size = Size(eyeRx * 2f, eyeRy * 2f)
            )
            drawOval(
                color = CLASSIC_MINT_INK,
                topLeft = Offset(eye.x - eyeRx, eye.y - eyeRy),
                size = Size(eyeRx * 2f, eyeRy * 2f),
                style = Stroke(width = inkW * 0.78f)
            )
            val pupilCenter = Offset(eye.x + dir * eyeRx * 0.26f, eye.y + eyeRy * 0.08f)
            drawCircle(
                color = CLASSIC_MINT_INK,
                radius = eyeRx * 0.54f,
                center = pupilCenter
            )
            drawCircle(
                color = Color.White,
                radius = eyeRx * 0.20f,
                center = Offset(pupilCenter.x - dir * eyeRx * 0.15f, pupilCenter.y - eyeRy * 0.20f)
            )
        }

        // Tiny nostril dots near snout tip
        val nostrilR = (cell * 0.017f).coerceAtLeast(1.0f)
        drawCircle(CLASSIC_MINT_INK, nostrilR, Offset(hc.x + dir * headRx * 0.68f, hc.y + headRy * 0.02f))
        drawCircle(CLASSIC_MINT_INK, nostrilR, Offset(hc.x + dir * headRx * 0.54f, hc.y + headRy * 0.06f))
    }

    // ============================================================================================
    // THEMES 1–3: EDITORIAL LUXURY TABLETOP (ESPRESSO ROYAL, CLASSIC HERITAGE, VIPER'S DEN)
    // ============================================================================================

    private fun DrawScope.renderEditorialTabletopBoard(boardF: Float, theme: SnakesBoardTheme) {
        val cell = boardF / 10f
        val palette = editorialPaletteFor(theme)
        val preset = SnakesBoardPresets.forTheme(theme)
        val snakePalettes = editorialSnakePalettes()

        // 1. Luxury checkerboard + floor glows (ladder starts & snake heads) + harmonized START / 100 emblems + subtle row-end turn hints ONLY
        drawEditorialGridSurface(
            cell = cell,
            palette = palette,
            ladderStarts = preset.ladders.keys,
            snakeHeads = preset.snakes.keys
        )

        // 2. Handcrafted warm mahogany/teak-to-honey-oak wooden ladders with brushed brass rivets
        preset.ladders.forEach { (startSq, endSq) ->
            drawEditorialWoodenLadder(startSq, endSq, boardF, cell)
        }

        // 3. Sinuous 64-point double-S sculpted jewel serpents with viper heads
        preset.snakes.entries.forEachIndexed { idx, (headSq, tailSq) ->
            drawEditorialDoubleSSnake(
                headSq = headSq,
                tailSq = tailSq,
                boardF = boardF,
                cell = cell,
                theme = theme,
                sp = snakePalettes[idx % snakePalettes.size]
            )
        }

        // 4. TOP LAYER: Crisp tabular tile numbers rendered LAST with subtle halo so 1..100 are 100% legible!
        drawEditorialTopLayerNumbers(cell = cell, palette = palette)

        // 5. Layered Mahogany/Walnut outer bezel + brushed-brass hairline + subtle inner vignette shadow
        drawEditorialOuterBezel(boardF = boardF, cell = cell, palette = palette)
    }

    private fun DrawScope.drawEditorialGridSurface(
        cell: Float,
        palette: EditorialBoardPalette,
        ladderStarts: Set<Int>,
        snakeHeads: Set<Int>
    ) {
        val seamStroke = (cell * 0.022f).coerceIn(0.8f, 1.8f)
        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = (cell * 0.16f).coerceIn(8f, 22f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.09f
        }

        for (sq in 1..100) {
            val (row, col) = squareToRowCol(sq)
            val left = col * cell
            val top = row * cell
            val isEven = (row + col) % 2 == 0
            val baseFill = if (isEven) palette.tileA else palette.tileB

                drawRect(
                    color = baseFill,
                    topLeft = Offset(left, top),
                    size = Size(cell, cell)
                )

                // Subtle top-edge warm sheen on each tile for tactile wood/stone depth
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(palette.tileTopSheen, Color.Transparent),
                        startY = top,
                        endY = top + cell * 0.32f
                    ),
                    topLeft = Offset(left, top),
                    size = Size(cell, cell * 0.32f)
                )

                // Subtle floor glow on Ladder start squares + tiny bottom-right climb pip
                if (sq in ladderStarts) {
                    val glowCenter = Offset(left + cell * 0.50f, top + cell * 0.54f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0x2E60C98D), Color(0x1460C98D), Color.Transparent),
                            center = glowCenter,
                            radius = cell * 0.52f
                        ),
                        radius = cell * 0.52f,
                        center = glowCenter
                    )
                    // Tiny bottom-right up-right climb pip
                    val px = left + cell * 0.80f
                    val py = top + cell * 0.80f
                    val r = cell * 0.068f
                    val pip = Path().apply {
                        moveTo(px - r, py + r)
                        lineTo(px + r, py - r)
                        moveTo(px - r * 0.15f, py - r)
                        lineTo(px + r, py - r)
                        lineTo(px + r, py + r * 0.15f)
                    }
                    drawPath(
                        path = pip,
                        color = Color(0x8860C98D),
                        style = Stroke(width = (cell * 0.032f).coerceAtLeast(1.2f), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                // Subtle crimson-amber danger vignette on Snake head squares
                if (sq in snakeHeads) {
                    val glowCenter = Offset(left + cell * 0.54f, top + cell * 0.54f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0x32E04F54), Color(0x12E04F54), Color.Transparent),
                            center = glowCenter,
                            radius = cell * 0.54f
                        ),
                        radius = cell * 0.54f,
                        center = glowCenter
                    )
                }

                // Fine recessed tile seam
                drawRect(
                    color = palette.gridSeam,
                    topLeft = Offset(left, top),
                    size = Size(cell, cell),
                    style = Stroke(width = seamStroke)
                )

                // Square 1: Harmonized olive-sage START pill tucked cleanly at bottom edge
                if (sq == 1) {
                    val badgeW = cell * 0.74f
                    val badgeH = cell * 0.26f
                    val bx = left + (cell - badgeW) * 0.5f
                    val by = top + cell * 0.67f
                    drawRoundRect(
                        color = palette.startPillBg,
                        topLeft = Offset(bx, by),
                        size = Size(badgeW, badgeH),
                        cornerRadius = CornerRadius(badgeH * 0.5f, badgeH * 0.5f)
                    )
                    drawRoundRect(
                        color = palette.startPillBorder,
                        topLeft = Offset(bx, by),
                        size = Size(badgeW, badgeH),
                        cornerRadius = CornerRadius(badgeH * 0.5f, badgeH * 0.5f),
                        style = Stroke(width = (cell * 0.025f).coerceAtLeast(1.0f))
                    )
                    tagPaint.color = palette.startPillText.toArgb()
                    drawContext.canvas.nativeCanvas.drawText(
                        "START",
                        left + cell * 0.50f,
                        by + badgeH * 0.74f,
                        tagPaint
                    )
                }

                // Square 100: Champagne-gold radial sunburst + jeweled vector crown in lower 60%
                if (sq == 100) {
                    drawEditorialCrownSanctuary(left, top, cell, palette)
                }

                // Ultra-subtle low-opacity upward chevron tucked ONLY in bottom-right of row-end turn tiles (10..90)
                if (sq % 10 == 0 && sq in 10..90) {
                    val cx = left + cell * 0.80f
                    val cy = top + cell * 0.80f
                    val r = cell * 0.075f
                    val chev = Path().apply {
                        moveTo(cx - r, cy + r * 0.42f)
                        lineTo(cx, cy - r * 0.50f)
                        lineTo(cx + r, cy + r * 0.42f)
                    }
                    drawPath(
                        path = chev,
                        color = palette.chevronColor,
                        style = Stroke(
                            width = (cell * 0.032f).coerceAtLeast(1.2f),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }
        }

    private fun DrawScope.drawEditorialCrownSanctuary(
        left: Float,
        top: Float,
        cell: Float,
        palette: EditorialBoardPalette
    ) {
        val cx = left + cell * 0.54f
        val cy = top + cell * 0.67f
        val glowR = cell * 0.42f

        // Warm champagne radial glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.crownGlowBright, palette.crownGoldDeep.copy(alpha = 0.12f), Color.Transparent),
                center = Offset(cx, cy),
                radius = glowR
            ),
            radius = glowR,
            center = Offset(cx, cy)
        )

        // Geometric sunburst rays behind crown
        val rayInner = cell * 0.16f
        val rayOuter = cell * 0.30f
        for (i in 0 until 8) {
            val angle = i * (PI / 4.0)
            val cosA = cos(angle).toFloat()
            val sinA = sin(angle).toFloat()
            drawLine(
                color = palette.crownGoldBright.copy(alpha = 0.24f),
                start = Offset(cx + cosA * rayInner, cy + sinA * rayInner),
                end = Offset(cx + cosA * rayOuter, cy + sinA * rayOuter),
                strokeWidth = (cell * 0.022f).coerceAtLeast(1.0f),
                cap = StrokeCap.Round
            )
        }

        // Crisp vector crown with jewel tips
        val cw = cell * 0.40f
        val ch = cell * 0.25f
        val leftTip = Offset(cx - cw * 0.52f, cy - ch * 0.26f)
        val midTip = Offset(cx, cy - ch * 0.54f)
        val rightTip = Offset(cx + cw * 0.52f, cy - ch * 0.26f)
        val crownPath = Path().apply {
            moveTo(cx - cw * 0.44f, cy + ch * 0.48f)
            lineTo(leftTip.x, leftTip.y)
            lineTo(cx - cw * 0.20f, cy + ch * 0.08f)
            lineTo(midTip.x, midTip.y)
            lineTo(cx + cw * 0.20f, cy + ch * 0.08f)
            lineTo(rightTip.x, rightTip.y)
            lineTo(cx + cw * 0.44f, cy + ch * 0.48f)
            close()
        }
        drawPath(
            path = crownPath,
            brush = Brush.verticalGradient(
                colors = listOf(palette.crownGoldBright, palette.crownGoldDeep),
                startY = cy - ch * 0.56f,
                endY = cy + ch * 0.52f
            )
        )
        drawPath(
            path = crownPath,
            color = Color(0x99FFF7D6),
            style = Stroke(width = (cell * 0.024f).coerceAtLeast(1.0f), join = StrokeJoin.Round)
        )
        // Crown base band + jewel tips
        val gemR = (cell * 0.030f).coerceAtLeast(1.4f)
        drawCircle(Color(0xFFFFF7D6), gemR, leftTip)
        drawCircle(Color(0xFFFFF7D6), gemR * 1.15f, midTip)
        drawCircle(Color(0xFFFFF7D6), gemR, rightTip)
    }

    /**
     * Handcrafted warm mahogany/teak-to-honey-oak wooden ladders with brushed brass rivets
     * and rounded tips trimmed cleanly inside their start/end squares.
     */
    private fun DrawScope.drawEditorialWoodenLadder(
        startSq: Int,
        endSq: Int,
        boardF: Float,
        cell: Float
    ) {
        val (start, end) = SnakesBoardGeometry.ladderEndpointsPx(
            startSq = startSq,
            endSq = endSq,
            boardSizePx = boardF,
            theme = SnakesBoardTheme.ESPRESSO_ROYAL
        )
        val dx = end.x - start.x
        val dy = end.y - start.y
        val length = hypot(dx, dy).coerceAtLeast(1f)
        val ux = dx / length
        val uy = dy / length
        val nx = -uy
        val ny = ux

        // Cleanly inset ends inside their start/end squares so rails never poke into adjacent tiles
        val inset = cell * 0.14f
        val p0 = Offset(start.x + ux * inset, start.y + uy * inset)
        val p1 = Offset(end.x - ux * inset, end.y - uy * inset)
        val usableLen = (length - inset * 2f).coerceAtLeast(cell * 0.42f)

        val railHalfGap = cell * 0.17f
        val railStroke = (cell * 0.085f).coerceAtLeast(3.0f)
        val rungStroke = (cell * 0.068f).coerceAtLeast(2.3f)
        val shadowOffset = Offset(cell * 0.068f, cell * 0.092f)

        val l0 = Offset(p0.x + nx * railHalfGap, p0.y + ny * railHalfGap)
        val l1 = Offset(p1.x + nx * railHalfGap, p1.y + ny * railHalfGap)
        val r0 = Offset(p0.x - nx * railHalfGap, p0.y - ny * railHalfGap)
        val r1 = Offset(p1.x - nx * railHalfGap, p1.y - ny * railHalfGap)

        val rungCount = (usableLen / (cell * 0.44f)).roundToInt().coerceIn(3, 12)
        val shadowColor = Color(0x66000000)
        val darkWoodContour = Color(0xFF3E200B)
        val teakDark = Color(0xFF8A501E)
        val honeyOak = Color(0xFFD99B43)
        val warmGoldEdge = Color(0xFFF2C974)
        val brassRivet = Color(0xFFFFF0C2)

        // 1. Soft ambient offset cast shadow + crisp tight contact drop shadows beneath rungs
        val tightShadow = Offset(cell * 0.032f, cell * 0.044f)
        for (i in 1..rungCount) {
            val f = i.toFloat() / (rungCount + 1).toFloat()
            val a = Offset(l0.x + (l1.x - l0.x) * f, l0.y + (l1.y - l0.y) * f)
            val b = Offset(r0.x + (r1.x - r0.x) * f, r0.y + (r1.y - r0.y) * f)
            drawLine(Color(0x42000000), a + shadowOffset, b + shadowOffset, strokeWidth = rungStroke * 1.24f, cap = StrokeCap.Round)
            drawLine(Color(0x68000000), a + tightShadow, b + tightShadow, strokeWidth = rungStroke * 0.94f, cap = StrokeCap.Round)
        }
        drawLine(shadowColor, l0 + shadowOffset, l1 + shadowOffset, strokeWidth = railStroke * 1.20f, cap = StrokeCap.Round)
        drawLine(shadowColor, r0 + shadowOffset, r1 + shadowOffset, strokeWidth = railStroke * 1.20f, cap = StrokeCap.Round)

        // 2. Sculpted beveled wooden cross-rungs (dark contour + lower bevel + oak fill + top specular ridge)
        for (i in 1..rungCount) {
            val f = i.toFloat() / (rungCount + 1).toFloat()
            val a = Offset(l0.x + (l1.x - l0.x) * f, l0.y + (l1.y - l0.y) * f)
            val b = Offset(r0.x + (r1.x - r0.x) * f, r0.y + (r1.y - r0.y) * f)
            drawLine(darkWoodContour, a, b, strokeWidth = rungStroke * 1.28f, cap = StrokeCap.Round)
            drawLine(
                brush = Brush.linearGradient(colors = listOf(teakDark, honeyOak, warmGoldEdge, honeyOak), start = a, end = b),
                start = a,
                end = b,
                strokeWidth = rungStroke * 0.84f,
                cap = StrokeCap.Round
            )
            // Lower bevel chamfer shadow
            drawLine(
                color = Color(0x552E1505),
                start = Offset(a.x + ux * rungStroke * 0.22f, a.y + uy * rungStroke * 0.22f),
                end = Offset(b.x + ux * rungStroke * 0.22f, b.y + uy * rungStroke * 0.22f),
                strokeWidth = rungStroke * 0.20f,
                cap = StrokeCap.Round
            )
            // Top bevel specular ridge
            drawLine(
                color = Color(0x88FFF4D2),
                start = Offset(a.x - ux * rungStroke * 0.20f, a.y - uy * rungStroke * 0.20f),
                end = Offset(b.x - ux * rungStroke * 0.20f, b.y - uy * rungStroke * 0.20f),
                strokeWidth = rungStroke * 0.22f,
                cap = StrokeCap.Round
            )
        }

        // 3. Sculpted warm teak-to-honey-oak parallel rails with specular inner highlight
        listOf(l0 to l1, r0 to r1).forEach { (a, b) ->
            drawLine(darkWoodContour, a, b, strokeWidth = railStroke * 1.26f, cap = StrokeCap.Round)
            drawLine(
                brush = Brush.linearGradient(colors = listOf(teakDark, honeyOak, warmGoldEdge), start = a, end = b),
                start = a,
                end = b,
                strokeWidth = railStroke * 0.88f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color(0x452A1304),
                start = Offset(a.x + nx * railStroke * 0.20f, a.y + ny * railStroke * 0.20f),
                end = Offset(b.x + nx * railStroke * 0.20f, b.y + ny * railStroke * 0.20f),
                strokeWidth = railStroke * 0.20f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color(0x90FFF4D2),
                start = Offset(a.x - nx * railStroke * 0.16f, a.y - ny * railStroke * 0.16f),
                end = Offset(b.x - nx * railStroke * 0.16f, b.y - ny * railStroke * 0.16f),
                strokeWidth = railStroke * 0.24f,
                cap = StrokeCap.Round
            )
        }

        // 4. Brushed-brass joint rivets with tiny glint where rungs meet rails
        val rivetR = (cell * 0.042f).coerceIn(1.5f, 3.4f)
        for (i in 1..rungCount) {
            val f = i.toFloat() / (rungCount + 1).toFloat()
            val a = Offset(l0.x + (l1.x - l0.x) * f, l0.y + (l1.y - l0.y) * f)
            val b = Offset(r0.x + (r1.x - r0.x) * f, r0.y + (r1.y - r0.y) * f)
            drawCircle(darkWoodContour, radius = rivetR * 1.32f, center = a)
            drawCircle(brassRivet, radius = rivetR, center = a)
            drawCircle(Color.White.copy(alpha = 0.72f), radius = rivetR * 0.36f, center = Offset(a.x - rivetR * 0.25f, a.y - rivetR * 0.25f))
            drawCircle(darkWoodContour, radius = rivetR * 1.32f, center = b)
            drawCircle(brassRivet, radius = rivetR, center = b)
            drawCircle(Color.White.copy(alpha = 0.72f), radius = rivetR * 0.36f, center = Offset(b.x - rivetR * 0.25f, b.y - rivetR * 0.25f))
        }
    }

    /**
     * Sinuous 64-point double-S sculpted serpent with slender natural taper, clipped dorsal
     * diamond scales, thin specular ridge, and sleek angled viper head.
     */
    private fun DrawScope.drawEditorialDoubleSSnake(
        headSq: Int,
        tailSq: Int,
        boardF: Float,
        cell: Float,
        theme: SnakesBoardTheme,
        sp: EditorialSnakePalette
    ) {
        val sampleCount = 64
        val pts = SnakesBoardGeometry.buildSnakeCurvePoints(headSq, tailSq, boardF, theme, sampleCount)
        val normals = List(sampleCount + 1) { i ->
            SnakesBoardGeometry.evaluateSnakeNormal(
                headSq = headSq,
                tailSq = tailSq,
                t = i.toFloat() / sampleCount.toFloat(),
                boardSizePx = boardF,
                theme = theme
            )
        }

        fun halfWidthAt(t: Float): Float {
            val neckW = cell * 0.095f
            val midW = cell * 0.162f
            val tailW = cell * 0.022f
            return when {
                t <= 0.10f -> {
                    val k = sin((t / 0.10f) * PI * 0.5).toFloat()
                    neckW + (cell * 0.155f - neckW) * k
                }
                t <= 0.60f -> {
                    val k = (t - 0.10f) / 0.50f
                    val swell = sin(k * PI).toFloat() * (cell * 0.010f)
                    cell * 0.155f + swell - (cell * 0.012f) * k
                }
                else -> {
                    val u = ((t - 0.60f) / 0.40f).coerceIn(0f, 1f)
                    val taper = (1f - u).pow(1.30f)
                    tailW + (cell * 0.143f - tailW) * taper
                }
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

        val shadowShift = Offset(cell * 0.068f, cell * 0.092f)

        fun buildRibbonPath(shift: Offset = Offset.Zero): Path = Path().apply {
            moveTo(leftEdge[0].x + shift.x, leftEdge[0].y + shift.y)
            for (i in 1..sampleCount) {
                lineTo(leftEdge[i].x + shift.x, leftEdge[i].y + shift.y)
            }
            lineTo(pts[sampleCount].x + shift.x, pts[sampleCount].y + shift.y)
            for (i in sampleCount downTo 0) {
                lineTo(rightEdge[i].x + shift.x, rightEdge[i].y + shift.y)
            }
            close()
        }

        val shadowPath = buildRibbonPath(shadowShift)
        val bodyPath = buildRibbonPath()

        // 1. Soft offset cast shadow
        drawPath(path = shadowPath, color = Color(0x61000000))

        // 2. Rich 3-stop jewel gradient fill
        drawPath(
            path = bodyPath,
            brush = Brush.linearGradient(
                colors = listOf(sp.bodyLight, sp.bodyMid, sp.bodyDark),
                start = pts.first(),
                end = pts.last()
            )
        )

        // 3. Clipped micro-scale texture, underside contour shadow, dorsal diamond scales & layered specular sheen
        clipPath(bodyPath) {
            val microScalePath = Path()
            for (i in 2 until sampleCount - 3 step 2) {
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

                // Subtle overlapping scalloped micro-scale arc across the curved body width
                microScalePath.reset()
                microScalePath.moveTo(p.x - nx * w * 0.92f, p.y - ny * w * 0.92f)
                microScalePath.quadraticTo(
                    p.x + ux * w * 0.42f,
                    p.y + uy * w * 0.42f,
                    p.x + nx * w * 0.92f,
                    p.y + ny * w * 0.92f
                )
                drawPath(
                    path = microScalePath,
                    color = sp.outlineColor.copy(alpha = 0.16f),
                    style = Stroke(width = (cell * 0.015f).coerceAtLeast(0.75f), cap = StrokeCap.Round)
                )

                // Low-contrast dorsal diamond markings on every other scale band
                if (i % 4 == 0 && i in 4 until sampleCount - 6) {
                    val halfLen = w * 0.78f
                    val halfSpan = w * 0.54f
                    val diamond = Path().apply {
                        moveTo(p.x - ux * halfLen, p.y - uy * halfLen)
                        lineTo(p.x + nx * halfSpan, p.y + ny * halfSpan)
                        lineTo(p.x + ux * halfLen, p.y + uy * halfLen)
                        lineTo(p.x - nx * halfSpan, p.y - ny * halfSpan)
                        close()
                    }
                    drawPath(path = diamond, color = sp.dorsalPattern.copy(alpha = 0.24f))
                    drawPath(
                        path = diamond,
                        color = sp.outlineColor.copy(alpha = 0.14f),
                        style = Stroke(width = (cell * 0.012f).coerceAtLeast(0.6f), join = StrokeJoin.Round)
                    )
                }
            }

            // Subtle underside belly ambient shadow for cylindrical volume
            val bellyShadowPath = Path().apply {
                for (i in 1 until sampleCount - 2) {
                    val w = halfWidthAt(i.toFloat() / sampleCount.toFloat())
                    val bx = pts[i].x - normals[i].x * (w * 0.52f)
                    val by = pts[i].y - normals[i].y * (w * 0.52f)
                    if (i == 1) moveTo(bx, by) else lineTo(bx, by)
                }
            }
            drawPath(
                path = bellyShadowPath,
                color = sp.outlineColor.copy(alpha = 0.22f),
                style = Stroke(width = (cell * 0.095f).coerceAtLeast(2.2f), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Two-pass glossy top specular sheen ribbon (soft broad glow + crisp fine highlight)
            val sheenPath = Path().apply {
                for (i in 1 until sampleCount - 3) {
                    val w = halfWidthAt(i.toFloat() / sampleCount.toFloat())
                    val sx = pts[i].x + normals[i].x * (w * 0.36f)
                    val sy = pts[i].y + normals[i].y * (w * 0.36f)
                    if (i == 1) moveTo(sx, sy) else lineTo(sx, sy)
                }
            }
            drawPath(
                path = sheenPath,
                color = Color(0x28FFFFFF),
                style = Stroke(width = (cell * 0.072f).coerceAtLeast(2.0f), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = sheenPath,
                color = Color(0x52FFFFFF),
                style = Stroke(width = (cell * 0.026f).coerceAtLeast(1.0f), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // 4. Crisp dark contour rim around serpent ribbon
        drawPath(
            path = bodyPath,
            color = sp.outlineColor.copy(alpha = 0.88f),
            style = Stroke(width = (cell * 0.028f).coerceAtLeast(1.1f), join = StrokeJoin.Round)
        )

        // 5. Sleek elongated arrowhead/viper head (0.44*cell × 0.30*cell) aligned to spine neck
        val headCenter = pts[0]
        val neckPoint = pts[3]
        val forwardAngle = atan2(headCenter.y - neckPoint.y, headCenter.x - neckPoint.x)
        val fx = cos(forwardAngle)
        val fy = sin(forwardAngle)
        val rx = -fy
        val ry = fx

        val headHalfLen = cell * 0.22f
        val headHalfW = cell * 0.15f

        // Delicate miniature crimson forked tongue (0.16*cell)
        val tongueBase = Offset(headCenter.x + fx * headHalfLen * 0.94f, headCenter.y + fy * headHalfLen * 0.94f)
        val tongueMid = Offset(headCenter.x + fx * (headHalfLen + cell * 0.10f), headCenter.y + fy * (headHalfLen + cell * 0.10f))
        val forkLen = cell * 0.06f
        val forkSpread = cell * 0.045f
        val forkL = Offset(tongueMid.x + fx * forkLen + rx * forkSpread, tongueMid.y + fy * forkLen + ry * forkSpread)
        val forkR = Offset(tongueMid.x + fx * forkLen - rx * forkSpread, tongueMid.y + fy * forkLen - ry * forkSpread)
        val tongueStroke = (cell * 0.024f).coerceAtLeast(1.0f)
        val tongueColor = Color(0xFFE03E4E)
        drawLine(tongueColor, tongueBase, tongueMid, strokeWidth = tongueStroke, cap = StrokeCap.Round)
        drawLine(tongueColor, tongueMid, forkL, strokeWidth = tongueStroke * 0.82f, cap = StrokeCap.Round)
        drawLine(tongueColor, tongueMid, forkR, strokeWidth = tongueStroke * 0.82f, cap = StrokeCap.Round)

        fun buildViperHeadPath(shift: Offset = Offset.Zero): Path {
            val hc = headCenter + shift
            val snout = Offset(hc.x + fx * headHalfLen, hc.y + fy * headHalfLen)
            val jawL = Offset(hc.x - fx * headHalfLen * 0.24f + rx * headHalfW, hc.y - fy * headHalfLen * 0.24f + ry * headHalfW)
            val jawR = Offset(hc.x - fx * headHalfLen * 0.24f - rx * headHalfW, hc.y - fy * headHalfLen * 0.24f - ry * headHalfW)
            val neckBack = Offset(hc.x - fx * headHalfLen * 0.95f, hc.y - fy * headHalfLen * 0.95f)
            return Path().apply {
                moveTo(snout.x, snout.y)
                quadraticTo(
                    hc.x + fx * headHalfLen * 0.32f + rx * headHalfW * 0.96f,
                    hc.y + fy * headHalfLen * 0.32f + ry * headHalfW * 0.96f,
                    jawL.x,
                    jawL.y
                )
                quadraticTo(
                    neckBack.x + rx * headHalfW * 0.45f,
                    neckBack.y + ry * headHalfW * 0.45f,
                    neckBack.x,
                    neckBack.y
                )
                quadraticTo(
                    neckBack.x - rx * headHalfW * 0.45f,
                    neckBack.y - ry * headHalfW * 0.45f,
                    jawR.x,
                    jawR.y
                )
                quadraticTo(
                    hc.x + fx * headHalfLen * 0.32f - rx * headHalfW * 0.96f,
                    hc.y + fy * headHalfLen * 0.32f - ry * headHalfW * 0.96f,
                    snout.x,
                    snout.y
                )
                close()
            }
        }

        drawPath(path = buildViperHeadPath(shadowShift), color = Color(0x5A000000))
        val headPath = buildViperHeadPath()
        drawPath(
            path = headPath,
            brush = Brush.radialGradient(
                colors = listOf(sp.bodyLight, sp.bodyDark),
                center = Offset(headCenter.x + fx * headHalfLen * 0.12f, headCenter.y + fy * headHalfLen * 0.12f),
                radius = headHalfLen * 1.35f
            )
        )
        drawPath(
            path = headPath,
            color = sp.outlineColor.copy(alpha = 0.92f),
            style = Stroke(width = (cell * 0.028f).coerceAtLeast(1.1f), join = StrokeJoin.Round)
        )

        // Angled amber-gold almond viper eyes with fine dark slit pupils
        val eyeForward = headHalfLen * 0.16f
        val eyeSide = headHalfW * 0.48f
        val eyeLen = (cell * 0.064f).coerceAtLeast(2.2f)
        val eyeWid = (cell * 0.038f).coerceAtLeast(1.5f)
        val eyeL = Offset(headCenter.x + fx * eyeForward + rx * eyeSide, headCenter.y + fy * eyeForward + ry * eyeSide)
        val eyeR = Offset(headCenter.x + fx * eyeForward - rx * eyeSide, headCenter.y + fy * eyeForward - ry * eyeSide)

        listOf(eyeL, eyeR).forEach { eye ->
            val almond = Path().apply {
                moveTo(eye.x + fx * eyeLen, eye.y + fy * eyeLen)
                quadraticTo(eye.x + rx * eyeWid, eye.y + ry * eyeWid, eye.x - fx * eyeLen, eye.y - fy * eyeLen)
                quadraticTo(eye.x - rx * eyeWid, eye.y - ry * eyeWid, eye.x + fx * eyeLen, eye.y + fy * eyeLen)
                close()
            }
            drawPath(almond, sp.eyeIris)
            drawPath(almond, sp.outlineColor, style = Stroke(width = (cell * 0.018f).coerceAtLeast(0.8f)))
            // Fine dark slit pupil
            drawLine(
                color = Color(0xFF120A06),
                start = Offset(eye.x - fx * eyeLen * 0.56f, eye.y - fy * eyeLen * 0.56f),
                end = Offset(eye.x + fx * eyeLen * 0.56f, eye.y + fy * eyeLen * 0.56f),
                strokeWidth = (eyeWid * 0.48f).coerceAtLeast(0.9f),
                cap = StrokeCap.Round
            )
        }
    }

    /**
     * Renders every tile numeral (`1..100`) on the TOP LAYER above ladders & serpents with a
     * subtle crisp halo so numbers are 100% unobstructed on every square.
     */
    private fun DrawScope.drawEditorialTopLayerNumbers(
        cell: Float,
        palette: EditorialBoardPalette
    ) {
        val textSizePx = (cell * 0.255f).coerceIn(11.5f, 36f)
        val haloOffset = (cell * 0.022f).coerceIn(0.8f, 2.2f)

        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = textSizePx
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            fontFeatureSettings = "tnum"
            color = palette.numberHaloColor.toArgb()
            style = Paint.Style.FILL_AND_STROKE
            strokeWidth = (cell * 0.055f).coerceIn(1.8f, 4.2f)
            strokeJoin = Paint.Join.ROUND
        }

        val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = textSizePx
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            fontFeatureSettings = "tnum"
        }

        for (sq in 1..100) {
            val (row, col) = squareToRowCol(sq)
            val x = col * cell + cell * 0.11f
            val y = row * cell + cell * 0.295f
            val label = sq.toString()

            drawContext.canvas.nativeCanvas.drawText(
                label,
                x + haloOffset,
                y + haloOffset,
                haloPaint
            )

            numPaint.color = if (sq == 1 || sq == 100) {
                palette.numberOnAccent.toArgb()
            } else {
                palette.numberColor.toArgb()
            }
            drawContext.canvas.nativeCanvas.drawText(label, x, y, numPaint)
        }
    }

    private fun DrawScope.drawEditorialOuterBezel(
        boardF: Float,
        cell: Float,
        palette: EditorialBoardPalette
    ) {
        val bezelW = (cell * 0.135f).coerceIn(3.5f, 8.5f)
        val brassW = (cell * 0.032f).coerceIn(1.1f, 2.4f)

        // Subtle inner board vignette shadow
        val vigW = cell * 0.16f
        drawRect(
            color = Color(0x36000000),
            topLeft = Offset(bezelW, bezelW),
            size = Size(boardF - bezelW * 2f, boardF - bezelW * 2f),
            style = Stroke(width = vigW * 0.45f)
        )

        // Outer mahogany / walnut / emerald bevel frame
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(palette.frameOuterTop, palette.frameOuterBottom),
                startY = 0f,
                endY = boardF
            ),
            topLeft = Offset(bezelW * 0.5f, bezelW * 0.5f),
            size = Size(boardF - bezelW, boardF - bezelW),
            style = Stroke(width = bezelW)
        )

        // Inset brushed-brass hairline
        val brassInset = bezelW + brassW * 0.5f
        drawRect(
            color = palette.frameBrassHairline.copy(alpha = 0.88f),
            topLeft = Offset(brassInset, brassInset),
            size = Size(boardF - brassInset * 2f, boardF - brassInset * 2f),
            style = Stroke(width = brassW)
        )
    }
}

/**
 * Renders roomSeed-generated Snakes & Ladders Dynamic Arena special event tiles
 * (`SPRINT_3`, `FREE_SHIELD`, `EXTRA_ROLL`, `WILDCARD`) cleanly over the cached static board.
 */
fun DrawScope.drawSnakesSpecialTileBadges(
    specialTiles: Map<Int, String>,
    boardSizePx: Float,
    gridSize: Int,
    pulse: Float = 0.5f
) {
    if (specialTiles.isEmpty() || boardSizePx <= 0f) return
    val g = if (gridSize == 8) 8 else 10
    val cell = boardSizePx / g.toFloat()
    val maxSq = g * g
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = (cell * 0.25f).coerceIn(9.5f, 20f)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    specialTiles.forEach { (sq, wire) ->
        if (sq !in 2 until maxSq) return@forEach
        val type = com.example.ludo.SnakesSpecialTileType.fromWire(wire) ?: return@forEach
        val center = SnakesBoardGeometry.squareCenterPx(sq, boardSizePx, g)
        val badgeColor = when (type) {
            com.example.ludo.SnakesSpecialTileType.SPRINT_3 -> Color(0xFFF59E0B)
            com.example.ludo.SnakesSpecialTileType.FREE_SHIELD -> Color(0xFF0891B2)
            com.example.ludo.SnakesSpecialTileType.EXTRA_ROLL -> Color(0xFFD71921)
            com.example.ludo.SnakesSpecialTileType.WILDCARD -> Color(0xFF7C3AED)
        }
        val label = when (type) {
            com.example.ludo.SnakesSpecialTileType.SPRINT_3 -> "+3"
            com.example.ludo.SnakesSpecialTileType.FREE_SHIELD -> "🛡"
            com.example.ludo.SnakesSpecialTileType.EXTRA_ROLL -> "+1"
            com.example.ludo.SnakesSpecialTileType.WILDCARD -> "?"
        }
        val cy = center.y + cell * 0.08f
        val r = cell * (0.28f + 0.03f * pulse)
        drawCircle(
            color = badgeColor.copy(alpha = 0.22f + 0.14f * pulse),
            radius = r * 1.28f,
            center = Offset(center.x, cy)
        )
        drawCircle(
            color = badgeColor,
            radius = r,
            center = Offset(center.x, cy)
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.88f),
            radius = r,
            center = Offset(center.x, cy),
            style = Stroke(width = (cell * 0.034f).coerceAtLeast(1.1f))
        )
        drawContext.canvas.nativeCanvas.drawText(
            label,
            center.x,
            cy + cell * 0.09f,
            textPaint
        )
    }
}

