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
}

object ChessBoardCache {
    private const val MAX_CACHED_BOARDS = 4

    private data class CacheKey(
        val sizePx: Int,
        val theme: ChessBoardTheme,
        val isFlipped: Boolean,
        val isNothingMode: Boolean
    )

    private val cache = LinkedHashMap<CacheKey, ImageBitmap>(MAX_CACHED_BOARDS + 1, 0.75f, true)

    @Synchronized
    fun getOrCreate(
        sizePx: Int,
        theme: ChessBoardTheme,
        isFlipped: Boolean,
        isNothingMode: Boolean = false
    ): ImageBitmap {
        val safeSize = sizePx.coerceIn(160, 2048)
        val key = CacheKey(safeSize, theme, isFlipped, isNothingMode)
        cache[key]?.let { return it }

        val bmp = renderBoardBitmap(safeSize, theme, isFlipped, isNothingMode)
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
        isNothingMode: Boolean
    ): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bmp)
        val cell = sizePx / 8f

        // In Nothing OS mode, render an etched frosted slate/ceramic board with crisp piece contrast.
        val lightColor = if (isNothingMode) 0xFF6E6E75.toInt() else theme.lightSquare.toArgb()
        val darkColor = if (isNothingMode) 0xFF34343B.toInt() else theme.darkSquare.toArgb()
        val coordOnLightColor = if (isNothingMode) 0xFF1C1C20.toInt() else theme.coordOnLight.toArgb()
        val coordOnDarkColor = if (isNothingMode) 0xFFD4D4DA.toInt() else theme.coordOnDark.toArgb()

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
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            fontFeatureSettings = "tnum"
        }
        val coordOnDarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = coordOnDarkColor
            textSize = coordSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            fontFeatureSettings = "tnum"
        }

        val rankBaselineOffset = cell * 0.065f - coordOnLightPaint.fontMetrics.ascent
        val fileBaselineOffset = cell * 0.065f + coordOnLightPaint.fontMetrics.descent

        // Deterministic PRNG per board theme keeps textures identical across cache rebuilds.
        val texturePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        val grainLightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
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
                when {
                    isNothingMode -> {
                        // Frosted etched slate/glass diagonal micro-etch + whisper corner tick on dark squares
                        texturePaint.strokeWidth = 1f
                        texturePaint.color = if (isLight) 0x0BFFFFFF else 0x07FFFFFF
                        val step = (cell / 9f).coerceAtLeast(6f)
                        canvas.save()
                        canvas.clipRect(left, top, right, bottom)
                        var offset = -cell
                        while (offset < cell * 2f) {
                            canvas.drawLine(left + offset, top, left + offset - cell * 0.35f, bottom, texturePaint)
                            offset += step
                        }
                        // Crisp frosted micro-stipple dots along alternating grid points
                        sheenPaint.color = if (isLight) 0x0A000000 else 0x0FFFFFFF
                        val dotR = (cell * 0.012f).coerceIn(0.6f, 1.3f)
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
                        // Etched square hairline
                        texturePaint.strokeWidth = 0.8f
                        texturePaint.color = if (isLight) 0x1AFFFFFF else 0x22000000
                        canvas.drawRect(left + 0.5f, top + 0.5f, right - 0.5f, bottom - 0.5f, texturePaint)
                        // Subtle hardware corner registration dot on dark squares
                        if (!isLight) {
                            sheenPaint.color = 0x1AFFFFFF
                            canvas.drawCircle(right - cell * 0.09f, top + cell * 0.09f, (cell * 0.015f).coerceIn(0.8f, 1.6f), sheenPaint)
                        }
                        canvas.restore()
                    }
                    theme == ChessBoardTheme.ESPRESSO_WALNUT -> {
                        // Organic walnut wood-grain streaks + warm top plank bevel
                        canvas.save()
                        canvas.clipRect(left, top, right, bottom)
                        val streakCount = if (isLight) 8 else 11
                        val baseAlpha = if (isLight) 0x0C else 0x14
                        for (s in 0 until streakCount) {
                            val hHash = ((sqSeed xor (s * 40503)) and 0xFFFF)
                            val yBase = top + (cell * (s + 0.35f) / streakCount) + ((hHash % 7) - 3) * (cell * 0.01f)
                            val amp = (cell * 0.022f) * (((hHash shr 4) and 3) - 1.5f)
                            val isHighlight = (s % 3 == 0)
                            grainLightPaint.strokeWidth = (cell * (0.011f + (hHash % 3) * 0.006f)).coerceIn(0.8f, 2.6f)
                            grainLightPaint.color = if (isHighlight) {
                                (baseAlpha shl 24) or 0xFFFFFF
                            } else {
                                ((baseAlpha + 4) shl 24) or 0x23140A
                            }
                            wavePath.reset()
                            wavePath.moveTo(left - 2f, yBase)
                            wavePath.cubicTo(
                                left + cell * 0.32f, yBase + amp,
                                left + cell * 0.68f, yBase - amp * 0.85f,
                                right + 2f, yBase + amp * 0.35f
                            )
                            canvas.drawPath(wavePath, grainLightPaint)
                        }
                        // Warm top edge wood-cut sheen
                        sheenPaint.color = if (isLight) 0x0AFFFFFF else 0x10FFFFFF
                        scratchRect.set(left, top, right, top + cell * 0.045f)
                        canvas.drawRect(scratchRect, sheenPaint)
                        sheenPaint.color = if (isLight) 0x0A24140B else 0x181B0F08
                        scratchRect.set(left, bottom - cell * 0.04f, right, bottom)
                        canvas.drawRect(scratchRect, sheenPaint)
                        canvas.restore()
                    }
                    theme == ChessBoardTheme.TOURNAMENT_GREEN -> {
                        // Ultra-fine matte linen weave (whisper-subtle, zero inner gridlines or faux sheen)
                        canvas.save()
                        canvas.clipRect(left, top, right, bottom)
                        val weaveStep = (cell / 14f).coerceIn(3f, 6f)
                        texturePaint.strokeWidth = 0.7f
                        var rowIdx = 0
                        var wy = top + weaveStep * 0.5f
                        while (wy < bottom) {
                            texturePaint.color = if (rowIdx % 2 == 0) 0x06FFFFFF else 0x06000000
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
                        canvas.restore()
                    }
                    else -> {
                        // Subtle satin matte linen grain for Matcha / Royal Slate / other board themes
                        canvas.save()
                        canvas.clipRect(left, top, right, bottom)
                        val weaveStep = (cell / 12f).coerceIn(3.5f, 7f)
                        texturePaint.strokeWidth = 0.75f
                        var i = 0
                        var wy = top + weaveStep * 0.5f
                        while (wy < bottom) {
                            texturePaint.color = if (i % 2 == 0) 0x06FFFFFF else 0x07000000
                            canvas.drawLine(left, wy, right, wy, texturePaint)
                            wy += weaveStep
                            i++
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
