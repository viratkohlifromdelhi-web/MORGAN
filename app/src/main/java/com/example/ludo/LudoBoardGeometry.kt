package com.example.ludo

import kotlin.math.floor

/**
 * Single source of truth for the standard 4P (15×15 logical grid) Ludo board geometry.
 *
 * Shortens each of the four corner Home yards symmetrically from `6.00` logical units (`40.0%`)
 * to `5.70` logical units (`38.0%`), giving the 3-lane track cross and central Home sanctuary
 * `3.60` logical units (`24.0%`, up from `20.0%`) for `+20%` wider playable track cells on narrow
 * portrait screens (e.g., Redmi 10 ~360dp).
 *
 * Because both rendering (`LudoBoardCanvas`) and inverse touch hit-testing (`LudoEngine`) route
 * through [mapLogicalToVisualUnit] / [unmapVisualToLogicalUnit], tile borders, home-lane arrows,
 * safe stars, base nest slots, pawn centers, and tap targets stay 100% aligned across all 4 board
 * rotations (0°, 90°, 180°, 270°).
 *
 * Note: 5P/6P hexagonal board geometry (`HexLudoBoardCanvas.kt`) uses its own radial hex helper.
 */
object LudoBoardGeometry {
    /** Total logical and visual grid span (15 units wide × 15 units tall). */
    const val BOARD_UNITS: Float = 15f

    /** Previous equal-cell corner yard span (6/15 = 0.400). */
    const val PREVIOUS_YARD_UNITS: Float = 6f

    /** Logical boundary separating the left/top yard from the 3-lane track cross. */
    const val LOGICAL_TRACK_START: Float = 6f

    /** Logical boundary separating the 3-lane track cross from the right/bottom yard. */
    const val LOGICAL_TRACK_END: Float = 9f

    /** Logical span of the 3-lane track cross (9 - 6 = 3). */
    const val LOGICAL_TRACK_SPAN: Float = LOGICAL_TRACK_END - LOGICAL_TRACK_START

    /** Shortened symmetric corner yard span in visual units (5.70 / 15 = 0.380). */
    const val YARD_UNITS: Float = 5.70f

    /** Visual boundary where the 3-lane track cross begins (`5.70`). */
    const val VISUAL_TRACK_START: Float = YARD_UNITS

    /** Visual boundary where the 3-lane track cross ends (`9.30`). */
    const val VISUAL_TRACK_END: Float = BOARD_UNITS - YARD_UNITS

    /** Expanded symmetric 3-lane track cross span (`3.60 / 15 = 0.240`, +20% wider). */
    const val TRACK_SPAN_UNITS: Float = VISUAL_TRACK_END - VISUAL_TRACK_START

    /** Corner yard fraction of total board width (`0.380` vs previous `0.400`). */
    const val YARD_RATIO: Float = YARD_UNITS / BOARD_UNITS

    /** Track cross fraction of total board width (`0.240` vs previous `0.200`). */
    const val TRACK_RATIO: Float = TRACK_SPAN_UNITS / BOARD_UNITS

    /** Previous yard fraction for geometry comparisons and tests. */
    const val PREVIOUS_YARD_RATIO: Float = PREVIOUS_YARD_UNITS / BOARD_UNITS

    /** Linear scale inside each corner yard (`5.70 / 6.00 = 0.95`). */
    private const val YARD_SCALE: Float = YARD_UNITS / LOGICAL_TRACK_START

    /** Linear scale across each 3-lane track arm (`3.60 / 3.00 = 1.20`). */
    private const val TRACK_SCALE: Float = TRACK_SPAN_UNITS / LOGICAL_TRACK_SPAN

    /** Visual width/height (in units) of a single cell across the 3-lane track (`1.20`). */
    const val CELL_CROSS_UNITS: Float = TRACK_SPAN_UNITS / 3f

    /** Visual length (in units) of a single cell along an outer track arm (`0.95`). */
    const val CELL_LENGTH_UNITS: Float = YARD_UNITS / 6f

    /** Symmetric visual center of the board in visual units (`7.50`). */
    const val BOARD_CENTER_UNITS: Float = BOARD_UNITS * 0.5f

    /**
     * Maps a logical coordinate in `[0, 15]` strictly monotonically into the visual `[0, 15]`
     * space with shortened symmetric corner yards and a widened 3-lane track cross.
     */
    fun mapLogicalToVisualUnit(logical: Float): Float {
        val u = logical.coerceIn(0f, BOARD_UNITS)
        return when {
            u <= LOGICAL_TRACK_START -> u * YARD_SCALE
            u <= LOGICAL_TRACK_END -> VISUAL_TRACK_START + (u - LOGICAL_TRACK_START) * TRACK_SCALE
            else -> VISUAL_TRACK_END + (u - LOGICAL_TRACK_END) * YARD_SCALE
        }
    }

    /**
     * Exact inverse of [mapLogicalToVisualUnit]: converts a visual unit coordinate in `[0, 15]`
     * back to its logical coordinate in `[0, 15]`.
     */
    fun unmapVisualToLogicalUnit(visual: Float): Float {
        val v = visual.coerceIn(0f, BOARD_UNITS)
        return when {
            v <= VISUAL_TRACK_START -> v / YARD_SCALE
            v <= VISUAL_TRACK_END -> LOGICAL_TRACK_START + (v - VISUAL_TRACK_START) / TRACK_SCALE
            else -> LOGICAL_TRACK_END + (v - VISUAL_TRACK_END) / YARD_SCALE
        }
    }

    /** Maps logical `(u, v)` in `[0, 15]²` into screen pixels for a given rotation (`0..3` steps CCW). */
    fun logicalPointToScreen(
        u: Float,
        v: Float,
        boardSizePx: Float,
        rotationSteps: Int,
        stackOffsetX: Float = 0f,
        stackOffsetY: Float = 0f
    ): Pair<Float, Float> {
        val unitPx = boardSizePx / BOARD_UNITS
        val (ru, rv) = LudoEngine.transformBoardPoint(u, v, rotationSteps.mod(4))
        val vx = mapLogicalToVisualUnit(ru)
        val vy = mapLogicalToVisualUnit(rv)
        return (vx * unitPx + stackOffsetX) to (vy * unitPx + stackOffsetY)
    }

    /** Exact inverse of [logicalPointToScreen]: screen pixel `(x, y)` → logical `(u, v)` in `[0, 15]²`. */
    fun screenToLogicalPoint(
        x: Float,
        y: Float,
        boardSizePx: Float,
        rotationSteps: Int
    ): Pair<Float, Float> {
        if (boardSizePx <= 0f) return 0f to 0f
        val unitPx = boardSizePx / BOARD_UNITS
        val ru = unmapVisualToLogicalUnit(x / unitPx)
        val rv = unmapVisualToLogicalUnit(y / unitPx)
        return LudoEngine.inverseTransformBoardPoint(ru, rv, rotationSteps.mod(4))
    }

    /** Exact screen pixel → canonical integer tile `(col, row)` in `0..14`. */
    fun screenToBoardTile(
        x: Float,
        y: Float,
        boardSizePx: Float,
        rotationSteps: Int
    ): Pair<Int, Int> {
        if (boardSizePx <= 0f) return 0 to 0
        val (cu, cv) = screenToLogicalPoint(x, y, boardSizePx, rotationSteps)
        return floor(cu).toInt().coerceIn(0, 14) to floor(cv).toInt().coerceIn(0, 14)
    }

    /** Visual pixel bounds `(left, top, right, bottom)` for a logical rectangle after rotation. */
    fun logicalRectToScreenBounds(
        u0: Float,
        v0: Float,
        u1: Float,
        v1: Float,
        boardSizePx: Float,
        rotationSteps: Int
    ): VisualBounds {
        val (x0, y0) = logicalPointToScreen(u0, v0, boardSizePx, rotationSteps)
        val (x1, y1) = logicalPointToScreen(u1, v1, boardSizePx, rotationSteps)
        return VisualBounds(
            left = minOf(x0, x1),
            top = minOf(y0, y1),
            right = maxOf(x0, x1),
            bottom = maxOf(y0, y1)
        )
    }

    /** Pixel width of a single corner yard on a square board of [boardSizePx]. */
    fun yardSizePx(boardSizePx: Float): Float = boardSizePx * YARD_RATIO

    /** Pixel width/height of the widened central Home sanctuary square. */
    fun homeSanctuarySizePx(boardSizePx: Float): Float = boardSizePx * TRACK_RATIO

    /** Cross-lane cell dimension in pixels (`28.48dp` on a 356dp board vs `23.6dp` before). */
    fun cellCrossSizePx(boardSizePx: Float): Float = (boardSizePx / BOARD_UNITS) * CELL_CROSS_UNITS

    /** Along-arm cell dimension in pixels (`22.55dp` on a 356dp board). */
    fun cellLengthSizePx(boardSizePx: Float): Float = (boardSizePx / BOARD_UNITS) * CELL_LENGTH_UNITS

    /** Safe minor dimension of any playable track tile (used for pawn sizing & icons). */
    fun trackCellMinSizePx(boardSizePx: Float): Float =
        minOf(cellCrossSizePx(boardSizePx), cellLengthSizePx(boardSizePx))

    /** Screen bounds of the local player's shortened bottom-left Home yard after rotation. */
    fun localHomeYardBounds(boardSizePx: Float): VisualBounds = VisualBounds(
        left = 0f,
        top = boardSizePx - yardSizePx(boardSizePx),
        right = yardSizePx(boardSizePx),
        bottom = boardSizePx
    )

    /** Visual center of a canonical seat's yard `(0..3)` in unrotated visual units `[0, 15]`. */
    fun canonicalYardCenterUnits(seat: Int): Pair<Float, Float> {
        val half = YARD_UNITS * 0.5f
        val far = BOARD_UNITS - half
        return when (seat.coerceIn(0, 3)) {
            0 -> half to half
            1 -> far to half
            2 -> far to far
            else -> half to far
        }
    }

    /** Visual center of a canonical seat's yard matching [LudoEngine.BASE_SLOT_CENTERS] corners. */
    fun yardCenterLogical(seat: Int): Pair<Float, Float> = when (seat.coerceIn(0, 3)) {
        0 -> 3f to 3f
        1 -> 12f to 3f
        2 -> 12f to 12f
        else -> 3f to 12f
    }

    /**
     * Visual pixel positions for the 4 base nest slots of [seat] inside its shortened yard.
     * Derived directly from [LudoEngine.BASE_SLOT_CENTERS] via [logicalPointToScreen] so rendering
     * and hit-testing can never diverge.
     */
    fun baseSlotCentersPx(
        seat: Int,
        boardSizePx: Float,
        rotationSteps: Int
    ): List<Pair<Float, Float>> = LudoEngine.BASE_SLOT_CENTERS[seat].orEmpty().map { pt ->
        logicalPointToScreen(pt.colF, pt.rowF, boardSizePx, rotationSteps)
    }

    data class VisualBounds(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    ) {
        val width: Float get() = right - left
        val height: Float get() = bottom - top
        val centerX: Float get() = (left + right) * 0.5f
        val centerY: Float get() = (top + bottom) * 0.5f
        fun contains(x: Float, y: Float): Boolean = x in left..right && y in top..bottom
    }
}
