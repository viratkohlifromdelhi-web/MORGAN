package com.example.ludo

import kotlin.math.floor

/**
 * Single source of truth for the standard 4P (15×15 logical grid) Ludo board geometry.
 * Exact parity with Android's shortened corner yards (`5.70` / `38%`) and widened 3-lane track (`3.60` / `24%`).
 */
object LudoBoardGeometry {
    const val BOARD_UNITS: Float = 15f
    const val PREVIOUS_YARD_UNITS: Float = 6f
    const val LOGICAL_TRACK_START: Float = 6f
    const val LOGICAL_TRACK_END: Float = 9f
    const val LOGICAL_TRACK_SPAN: Float = LOGICAL_TRACK_END - LOGICAL_TRACK_START

    const val YARD_UNITS: Float = 5.70f
    const val VISUAL_TRACK_START: Float = YARD_UNITS
    const val VISUAL_TRACK_END: Float = BOARD_UNITS - YARD_UNITS
    const val TRACK_SPAN_UNITS: Float = VISUAL_TRACK_END - VISUAL_TRACK_START

    const val YARD_RATIO: Float = YARD_UNITS / BOARD_UNITS
    const val TRACK_RATIO: Float = TRACK_SPAN_UNITS / BOARD_UNITS
    const val PREVIOUS_YARD_RATIO: Float = PREVIOUS_YARD_UNITS / BOARD_UNITS

    private const val YARD_SCALE: Float = YARD_UNITS / LOGICAL_TRACK_START
    private const val TRACK_SCALE: Float = TRACK_SPAN_UNITS / LOGICAL_TRACK_SPAN

    const val CELL_CROSS_UNITS: Float = TRACK_SPAN_UNITS / 3f
    const val CELL_LENGTH_UNITS: Float = YARD_UNITS / 6f
    const val BOARD_CENTER_UNITS: Float = BOARD_UNITS * 0.5f

    fun mapLogicalToVisualUnit(logical: Float): Float {
        val u = logical.coerceIn(0f, BOARD_UNITS)
        return when {
            u <= LOGICAL_TRACK_START -> u * YARD_SCALE
            u <= LOGICAL_TRACK_END -> VISUAL_TRACK_START + (u - LOGICAL_TRACK_START) * TRACK_SCALE
            else -> VISUAL_TRACK_END + (u - LOGICAL_TRACK_END) * YARD_SCALE
        }
    }

    fun unmapVisualToLogicalUnit(visual: Float): Float {
        val v = visual.coerceIn(0f, BOARD_UNITS)
        return when {
            v <= VISUAL_TRACK_START -> v / YARD_SCALE
            v <= VISUAL_TRACK_END -> LOGICAL_TRACK_START + (v - VISUAL_TRACK_START) / TRACK_SCALE
            else -> LOGICAL_TRACK_END + (v - VISUAL_TRACK_END) / YARD_SCALE
        }
    }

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

    fun yardSizePx(boardSizePx: Float): Float = boardSizePx * YARD_RATIO
    fun homeSanctuarySizePx(boardSizePx: Float): Float = boardSizePx * TRACK_RATIO
    fun cellCrossSizePx(boardSizePx: Float): Float = (boardSizePx / BOARD_UNITS) * CELL_CROSS_UNITS
    fun cellLengthSizePx(boardSizePx: Float): Float = (boardSizePx / BOARD_UNITS) * CELL_LENGTH_UNITS
    fun trackCellMinSizePx(boardSizePx: Float): Float =
        minOf(cellCrossSizePx(boardSizePx), cellLengthSizePx(boardSizePx))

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
