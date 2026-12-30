package com.example.chess

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb

/**
 * Coordinate helper & offscreen-cached `ImageBitmap` renderer for the 8×8 Chess board.
 *
 * Caching the static 64-square board + algebraic labels per `(sizePx, theme, isFlipped)` keeps
 * drag-and-drop and glide animations locked at 60–120fps.
 */
object ChessBoardGeometry {
    /**
     * Converts algebraic square (e.g. `"e4"`) to visual `(row, col)` in `0..7` from top-left.
     * When `isFlipped == false` (White perspective): `a8` = (0, 0), `h1` = (7, 7).
     * When `isFlipped == true` (Black perspective): `h1` = (0, 0), `a8` = (7, 7).
     */
    fun squareToVisualCell(square: String, isFlipped: Boolean): Pair<Int, Int>? {
        val norm = square.trim().lowercase()
        if (norm.length != 2) return null
        val fileIdx = norm[0] - 'a'
        val rankIdx = norm[1] - '1'
        if (fileIdx !in 0..7 || rankIdx !in 0..7) return null
        return if (!isFlipped) {
            (7 - rankIdx) to fileIdx
        } else {
            rankIdx to (7 - fileIdx)
        }
    }

    /**
     * Converts visual `(row, col)` in `0..7` from top-left back to algebraic square (`"e4"`).
     */
    fun visualCellToSquare(row: Int, col: Int, isFlipped: Boolean): String? {
        if (row !in 0..7 || col !in 0..7) return null
        val fileIdx = if (!isFlipped) col else (7 - col)
        val rankIdx = if (!isFlipped) (7 - row) else row
        return "${'a' + fileIdx}${'1' + rankIdx}"
    }

    /**
     * Normalizes an arbitrary board rotation angle to either `0` or `180` degrees.
     */
    fun normalizeBoardRotation(rotationDegrees: Int): Int {
        val mod = ((rotationDegrees % 360) + 360) % 360
        return if (mod in 90..269) 180 else 0
    }

    /**
     * Maps a raw tap coordinate `(tapX, tapY)` on the square board canvas into the underlying
     * board cell `(row, col)` in `0..7`, accounting for GPU `graphicsLayer` rotation (`0°`/`180°`).
     */
    fun mapTapToBoardCell(
        tapX: Float,
        tapY: Float,
        boardSizePx: Float,
        rotationDegrees: Int = 0
    ): Pair<Int, Int>? {
        if (boardSizePx <= 0f) return null
        val cellPx = boardSizePx / 8f
        val visualCol = (tapX / cellPx).toInt().coerceIn(0, 7)
        val visualRow = (tapY / cellPx).toInt().coerceIn(0, 7)
        return if (normalizeBoardRotation(rotationDegrees) == 180) {
            (7 - visualRow) to (7 - visualCol)
        } else {
            visualRow to visualCol
        }
    }

    /**
     * Maps a raw tap coordinate `(tapX, tapY)` directly to an algebraic square (`"e4"`),
     * combining both base board flip state and live `graphicsLayer` rotation (`0°`/`180°`).
     */
    fun mapTapToSquare(
        tapX: Float,
        tapY: Float,
        boardSizePx: Float,
        isFlipped: Boolean,
        rotationDegrees: Int = 0
    ): String? {
        val (row, col) = mapTapToBoardCell(tapX, tapY, boardSizePx, rotationDegrees) ?: return null
        return visualCellToSquare(row, col, isFlipped)
    }
}

object ChessBoardCache {
    private const val MAX_CACHED_BOARDS = 6

    private data class CacheKey(
        val sizePx: Int,
        val theme: ChessBoardTheme,
        val isFlipped: Boolean,
        val isNothingMode: Boolean,
        val texture: ChessBoardTexture?
    )

    private val cache = LinkedHashMap<CacheKey, ImageBitmap>(MAX_CACHED_BOARDS + 1, 0.75f, true)

    @Synchronized
    fun getOrCreate(
        sizePx: Int,
        theme: ChessBoardTheme,
        isFlipped: Boolean,
        isNothingMode: Boolean = false,
        texture: ChessBoardTexture? = null
    ): ImageBitmap {
        val safeSize = sizePx.coerceIn(160, 2048)
        val key = CacheKey(safeSize, theme, isFlipped, isNothingMode, texture)
        cache[key]?.let { return it }

        val bmp = renderBoardBitmap(safeSize, theme, isFlipped, isNothingMode, texture)
        val imageBitmap = bmp.asImageBitmap()
        cache[key] = imageBitmap
        if (cache.size > MAX_CACHED_BOARDS) {
            val eldest = cache.entries.iterator().next().key
            cache.remove(eldest)
        }
        return imageBitmap
    }

    @Synchronized
    fun clear() {
        cache.clear()
    }

    private fun renderBoardBitmap(
        sizePx: Int,
        theme: ChessBoardTheme,
        isFlipped: Boolean,
        isNothingMode: Boolean,
        textureOverride: ChessBoardTexture?
    ): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bmp)
        val cell = sizePx / 8f

        val effectiveTexture = textureOverride ?: when {
            isNothingMode -> ChessBoardTexture.FROSTED_OLED
            theme == ChessBoardTheme.ESPRESSO_WALNUT -> ChessBoardTexture.WOOD
            else -> ChessBoardTexture.SLATE
        }

        // In Nothing OS mode or Frosted OLED texture, render high-contrast frosted slate/ceramic tones.
        val useFrostedPalette = isNothingMode || effectiveTexture == ChessBoardTexture.FROSTED_OLED
        val lightColor = if (useFrostedPalette) {
            if (isNothingMode) 0xFF6E6E75.toInt() else 0xFF8E919A.toInt()
        } else {
            theme.lightSquare.toArgb()
        }
        val darkColor = if (useFrostedPalette) {
            if (isNothingMode) 0xFF34343B.toInt() else 0xFF282A30.toInt()
        } else {
            theme.darkSquare.toArgb()
        }
        val coordOnLightColor = if (useFrostedPalette) 0xFF18181D.toInt() else theme.coordOnLight.toArgb()
        val coordOnDarkColor = if (useFrostedPalette) 0xFFE4E4EA.toInt() else theme.coordOnDark.toArgb()

        val lightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lightColor
            style = Paint.Style.FILL
        }
        val darkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkColor
            style = Paint.Style.FILL
        }

        val coordSize = (cell * 0.21f).coerceIn(13f, 29f)
        val coordOnLightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = coordOnLightColor
            textSize = coordSize
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            fontFeatureSettings = "tnum"
        }
        val coordOnDarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = coordOnDarkColor
            textSize = coordSize
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            fontFeatureSettings = "tnum"
        }

        val rankBaselineOffset = cell * 0.065f - coordOnLightPaint.fontMetrics.ascent
        val fileBaselineOffset = cell * 0.065f + coordOnLightPaint.fontMetrics.descent

        // Deterministic PRNG per square keeps textures identical across cache rebuilds.
        val texturePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        val grainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        val scratchRect = RectF()
        val wavePath = android.graphics.Path()

        for (row in 0 until 8) {
            for (col in 0 until 8) {
                val left = col * cell
                val top = row * cell
                val right = (col + 1) * cell
                val bottom = (row + 1) * cell
                // a8 (row 0, col 0) and h1 (row 7, col 7) are ALWAYS light squares
                val isLight = ((row + col) % 2) == 0
                val sqSeed = ((row * 31 + col * 17) * 2654435761L).toInt()

                canvas.drawRect(left, top, right, bottom, if (isLight) lightPaint else darkPaint)

                // Procedural surface craftsmanship baked once per cache key (0% per-frame cost)
                when (effectiveTexture) {
                    ChessBoardTexture.FROSTED_OLED -> {
                        // Frosted etched ceramic diagonal micro-etch + stipple dots + registration tick
                        texturePaint.strokeWidth = 1f
                        texturePaint.color = if (isLight) 0x0CFFFFFF else 0x09FFFFFF
                        val step = (cell / 9f).coerceAtLeast(6f)
                        canvas.save()
                        canvas.clipRect(left, top, right, bottom)
                        var offset = -cell
                        while (offset < cell * 2f) {
                            canvas.drawLine(left + offset, top, left + offset - cell * 0.35f, bottom, texturePaint)
                            offset += step
                        }
                        sheenPaint.color = if (isLight) 0x0C000000 else 0x11FFFFFF
                        val dotR = (cell * 0.012f).coerceIn(0.6f, 1.35f)
                        var sy = top + step * 0.5f
                        while (sy < bottom) {
                            var sx = left + step * 0.5f
                            while (sx < right) {
                                val hash = (sx.toInt() * 73856093 xor sy.toInt() * 19349663 xor sqSeed)
                                if ((hash and 7) == 0) {
                                    canvas.drawCircle(sx, sy, dotR, sheenPaint)
                                }
                                sx += step
                            }
                            sy += step
                        }
                        texturePaint.strokeWidth = 0.85f
                        texturePaint.color = if (isLight) 0x1EFFFFFF else 0x28000000
                        canvas.drawRect(left + 0.5f, top + 0.5f, right - 0.5f, bottom - 0.5f, texturePaint)
                        if (!isLight) {
                            sheenPaint.color = 0x22FFFFFF
                            canvas.drawCircle(
                                right - cell * 0.095f,
                                top + cell * 0.095f,
                                (cell * 0.015f).coerceIn(0.85f, 1.65f),
                                sheenPaint
                            )
                        }
                        canvas.restore()
                    }
                    ChessBoardTexture.WOOD -> {
                        // Organic walnut wood-grain streaks + warm top/bottom plank bevel
                        canvas.save()
                        canvas.clipRect(left, top, right, bottom)
                        val streakCount = if (isLight) 8 else 11
                        val baseAlpha = if (isLight) 0x0D else 0x16
                        for (s in 0 until streakCount) {
                            val hHash = ((sqSeed xor (s * 40503)) and 0xFFFF)
                            val yBase = top + (cell * (s + 0.35f) / streakCount) + ((hHash % 7) - 3) * (cell * 0.01f)
                            val amp = (cell * 0.025f) * (((hHash shr 4) and 3) - 1.5f)
                            val isHighlight = (s % 3 == 0)
                            grainPaint.strokeWidth = (cell * (0.011f + (hHash % 3) * 0.006f)).coerceIn(0.8f, 2.7f)
                            grainPaint.color = if (isHighlight) {
                                (baseAlpha shl 24) or 0xFFFFFF
                            } else {
                                ((baseAlpha + 5) shl 24) or 0x23140A
                            }
                            wavePath.reset()
                            wavePath.moveTo(left - 2f, yBase)
                            wavePath.cubicTo(
                                left + cell * 0.32f, yBase + amp,
                                left + cell * 0.68f, yBase - amp * 0.85f,
                                right + 2f, yBase + amp * 0.35f
                            )
                            canvas.drawPath(wavePath, grainPaint)
                        }
                        sheenPaint.color = if (isLight) 0x0CFFFFFF else 0x12FFFFFF
                        scratchRect.set(left, top, right, top + cell * 0.045f)
                        canvas.drawRect(scratchRect, sheenPaint)
                        sheenPaint.color = if (isLight) 0x0A24140B else 0x181B0F08
                        scratchRect.set(left, bottom - cell * 0.04f, right, bottom)
                        canvas.drawRect(scratchRect, sheenPaint)
                        canvas.restore()
                    }
                    ChessBoardTexture.MARBLE -> {
                        // Flowing mineral veins + subtle angled stone polish sheen
                        canvas.save()
                        canvas.clipRect(left, top, right, bottom)
                        val veinCount = 4
                        for (v in 0 until veinCount) {
                            val hHash = ((sqSeed xor (v * 6151 + 97)) and 0xFFFF)
                            val startY = top + (hHash % 100) / 100f * cell
                            val endY = top + ((hHash shr 5) % 100) / 100f * cell
                            val midX = left + cell * (0.3f + ((hHash shr 9) % 40) / 100f)
                            val midY = top + cell * (0.2f + ((hHash shr 3) % 60) / 100f)
                            // Soft wide outer vein halo
                            grainPaint.strokeWidth = (cell * 0.048f).coerceIn(1.8f, 6f)
                            grainPaint.color = if (isLight) 0x0D2C323B else 0x12FFFFFF
                            wavePath.reset()
                            wavePath.moveTo(left - 2f, startY)
                            wavePath.quadTo(midX, midY, right + 2f, endY)
                            canvas.drawPath(wavePath, grainPaint)
                            // Crisp inner hairline vein
                            grainPaint.strokeWidth = (cell * 0.014f).coerceIn(0.6f, 1.8f)
                            grainPaint.color = if (isLight) 0x1B1F262E else 0x1EFFFFFF
                            canvas.drawPath(wavePath, grainPaint)
                        }
                        // Satin top-left polish corner sheen
                        sheenPaint.color = if (isLight) 0x0EFFFFFF else 0x0BFFFFFF
                        wavePath.reset()
                        wavePath.moveTo(left, top)
                        wavePath.lineTo(left + cell * 0.65f, top)
                        wavePath.lineTo(left, top + cell * 0.65f)
                        wavePath.close()
                        canvas.drawPath(wavePath, sheenPaint)
                        canvas.restore()
                    }
                    ChessBoardTexture.SLATE -> {
                        // Ultra-fine matte linen/slate weave + subtle mineral speckle
                        canvas.save()
                        canvas.clipRect(left, top, right, bottom)
                        val weaveStep = (cell / 13f).coerceIn(3f, 6.5f)
                        texturePaint.strokeWidth = 0.7f
                        var rowIdx = 0
                        var wy = top + weaveStep * 0.5f
                        while (wy < bottom) {
                            texturePaint.color = if (rowIdx % 2 == 0) 0x07FFFFFF else 0x07000000
                            canvas.drawLine(left, wy, right, wy, texturePaint)
                            wy += weaveStep
                            rowIdx++
                        }
                        var colIdx = 0
                        var wx = left + weaveStep * 0.5f
                        while (wx < right) {
                            texturePaint.color = if (colIdx % 2 == 0) 0x05000000 else 0x05FFFFFF
                            canvas.drawLine(wx, top, wx, bottom, texturePaint)
                            wx += weaveStep
                            colIdx++
                        }
                        sheenPaint.color = if (isLight) 0x07000000 else 0x08FFFFFF
                        val speckR = (cell * 0.009f).coerceIn(0.5f, 1.0f)
                        for (sp in 0 until 10) {
                            val h = (sqSeed xor (sp * 2749 + 131)) and 0xFFFF
                            val sx = left + (h % 97) / 97f * cell
                            val sy = top + ((h shr 6) % 97) / 97f * cell
                            canvas.drawCircle(sx, sy, speckR, sheenPaint)
                        }
                        canvas.restore()
                    }
                }

                val coordPaint = if (isLight) coordOnLightPaint else coordOnDarkPaint
                // Rank labels (1-8) in top-left corner of left-most file
                if (col == 0) {
                    val rankChar = if (!isFlipped) ('8' - row) else ('1' + row)
                    coordPaint.textAlign = Paint.Align.LEFT
                    canvas.drawText(
                        rankChar.toString(),
                        left + cell * 0.07f,
                        top + rankBaselineOffset,
                        coordPaint
                    )
                }
                // File labels (a-h) in bottom-right corner of bottom rank
                if (row == 7) {
                    val fileChar = if (!isFlipped) ('a' + col) else ('h' - col)
                    coordPaint.textAlign = Paint.Align.RIGHT
                    canvas.drawText(
                        fileChar.toString(),
                        right - cell * 0.07f,
                        bottom - fileBaselineOffset,
                        coordPaint
                    )
                }
            }
        }

        // Machined outer bezel border baked onto the board perimeter
        val edge = sizePx.toFloat()
        val bevelW = (sizePx * 0.0045f).coerceIn(1.5f, 4f)
        texturePaint.strokeWidth = bevelW
        // Top & left crisp specular highlight ridge
        texturePaint.color = if (isNothingMode) 0x33FFFFFF else 0x26FFFFFF
        canvas.drawLine(0f, bevelW * 0.5f, edge, bevelW * 0.5f, texturePaint)
        canvas.drawLine(bevelW * 0.5f, 0f, bevelW * 0.5f, edge, texturePaint)
        // Bottom & right recessed bevel shadow
        texturePaint.color = if (isNothingMode) 0x66000000 else 0x45000000
        canvas.drawLine(0f, edge - bevelW * 0.5f, edge, edge - bevelW * 0.5f, texturePaint)
        canvas.drawLine(edge - bevelW * 0.5f, 0f, edge - bevelW * 0.5f, edge, texturePaint)
        // Hairline precision outer frame
        texturePaint.strokeWidth = 1.2f
        texturePaint.color = if (isNothingMode) 0xFF3D3D42.toInt() else theme.frameOuter.toArgb()
        canvas.drawRect(0.6f, 0.6f, edge - 0.6f, edge - 0.6f, texturePaint)

        return bmp
    }
}
