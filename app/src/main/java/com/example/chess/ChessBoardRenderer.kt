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

    private data class CacheKey(val sizePx: Int, val theme: ChessBoardTheme, val isFlipped: Boolean)

    private val cache = LinkedHashMap<CacheKey, ImageBitmap>(MAX_CACHED_BOARDS + 1, 0.75f, true)

    @Synchronized
    fun getOrCreate(sizePx: Int, theme: ChessBoardTheme, isFlipped: Boolean): ImageBitmap {
        val safeSize = sizePx.coerceIn(160, 2048)
        val key = CacheKey(safeSize, theme, isFlipped)
        cache[key]?.let { return it }

        val bmp = renderBoardBitmap(safeSize, theme, isFlipped)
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
        isFlipped: Boolean
    ): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bmp)
        val cell = sizePx / 8f

        val lightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.lightSquare.toArgb()
            style = Paint.Style.FILL
        }
        val darkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.darkSquare.toArgb()
            style = Paint.Style.FILL
        }

        val coordSize = (cell * 0.21f).coerceIn(13f, 29f)
        val coordOnLightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.coordOnLight.toArgb()
            textSize = coordSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            fontFeatureSettings = "tnum"
        }
        val coordOnDarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.coordOnDark.toArgb()
            textSize = coordSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            fontFeatureSettings = "tnum"
        }

        val rankBaselineOffset = cell * 0.065f - coordOnLightPaint.fontMetrics.ascent
        val fileBaselineOffset = cell * 0.065f + coordOnLightPaint.fontMetrics.descent

        // Keep Tournament Green 100% flat & crisp with zero inner gridlines or faux sheen
        val drawWoodSheen = theme == ChessBoardTheme.ESPRESSO_WALNUT
        val grainPaint = if (drawWoodSheen) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x0CFFFFFF
                style = Paint.Style.FILL
            }
        } else {
            null
        }

        for (row in 0 until 8) {
            for (col in 0 until 8) {
                val left = col * cell
                val top = row * cell
                val right = (col + 1) * cell
                val bottom = (row + 1) * cell
                // a8 (row 0, col 0) and h1 (row 7, col 7) are ALWAYS light squares (#EEEED2)
                val isLight = ((row + col) % 2) == 0

                canvas.drawRect(left, top, right, bottom, if (isLight) lightPaint else darkPaint)
                if (!isLight && grainPaint != null) {
                    canvas.drawRect(
                        RectF(left, top, right, top + cell * 0.05f),
                        grainPaint
                    )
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
        return bmp
    }
}
