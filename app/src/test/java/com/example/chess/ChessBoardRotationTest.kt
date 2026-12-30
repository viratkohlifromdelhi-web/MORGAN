package com.example.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChessBoardRotationTest {

    @Test
    fun `normalizeBoardRotation snaps angles to 0 or 180`() {
        assertEquals(0, ChessBoardGeometry.normalizeBoardRotation(0))
        assertEquals(0, ChessBoardGeometry.normalizeBoardRotation(360))
        assertEquals(0, ChessBoardGeometry.normalizeBoardRotation(-360))
        assertEquals(180, ChessBoardGeometry.normalizeBoardRotation(180))
        assertEquals(180, ChessBoardGeometry.normalizeBoardRotation(-180))
        assertEquals(180, ChessBoardGeometry.normalizeBoardRotation(540))
    }

    @Test
    fun `mapTapToBoardCell maps corners accurately in 0 and 180 orientations`() {
        val size = 800f // 100px per square

        // 0° orientation: visual matches underlying cell
        assertEquals(0 to 0, ChessBoardGeometry.mapTapToBoardCell(10f, 10f, size, 0))
        assertEquals(0 to 7, ChessBoardGeometry.mapTapToBoardCell(790f, 10f, size, 0))
        assertEquals(7 to 0, ChessBoardGeometry.mapTapToBoardCell(10f, 790f, size, 0))
        assertEquals(7 to 7, ChessBoardGeometry.mapTapToBoardCell(790f, 790f, size, 0))

        // 180° orientation: visual corners invert cleanly to opposite cells
        assertEquals(7 to 7, ChessBoardGeometry.mapTapToBoardCell(10f, 10f, size, 180))
        assertEquals(7 to 0, ChessBoardGeometry.mapTapToBoardCell(790f, 10f, size, 180))
        assertEquals(0 to 7, ChessBoardGeometry.mapTapToBoardCell(10f, 790f, size, 180))
        assertEquals(0 to 0, ChessBoardGeometry.mapTapToBoardCell(790f, 790f, size, 180))
    }

    @Test
    fun `mapTapToSquare matches algebraic squares in both 0 and 180 orientations`() {
        val size = 800f // 100px per square

        // White perspective (isFlipped = false), 0°
        assertEquals("a8", ChessBoardGeometry.mapTapToSquare(50f, 50f, size, isFlipped = false, rotationDegrees = 0))
        assertEquals("h8", ChessBoardGeometry.mapTapToSquare(750f, 50f, size, isFlipped = false, rotationDegrees = 0))
        assertEquals("a1", ChessBoardGeometry.mapTapToSquare(50f, 750f, size, isFlipped = false, rotationDegrees = 0))
        assertEquals("h1", ChessBoardGeometry.mapTapToSquare(750f, 750f, size, isFlipped = false, rotationDegrees = 0))
        assertEquals("e2", ChessBoardGeometry.mapTapToSquare(450f, 650f, size, isFlipped = false, rotationDegrees = 0))

        // White base bitmap rotated 180° for Black's turn in pass-and-play
        assertEquals("h1", ChessBoardGeometry.mapTapToSquare(50f, 50f, size, isFlipped = false, rotationDegrees = 180))
        assertEquals("a1", ChessBoardGeometry.mapTapToSquare(750f, 50f, size, isFlipped = false, rotationDegrees = 180))
        assertEquals("h8", ChessBoardGeometry.mapTapToSquare(50f, 750f, size, isFlipped = false, rotationDegrees = 180))
        assertEquals("a8", ChessBoardGeometry.mapTapToSquare(750f, 750f, size, isFlipped = false, rotationDegrees = 180))
        assertEquals("e7", ChessBoardGeometry.mapTapToSquare(350f, 650f, size, isFlipped = false, rotationDegrees = 180))

        // Base flipped bitmap (isFlipped = true) rotated 180° returns back to White perspective
        assertEquals("a8", ChessBoardGeometry.mapTapToSquare(50f, 50f, size, isFlipped = true, rotationDegrees = 180))
        assertEquals("h1", ChessBoardGeometry.mapTapToSquare(750f, 750f, size, isFlipped = true, rotationDegrees = 180))
    }

    @Test
    fun `mapTapToBoardCell clamps out of bounds taps and rejects non-positive size`() {
        assertNull(ChessBoardGeometry.mapTapToBoardCell(10f, 10f, 0f, 0))
        assertNull(ChessBoardGeometry.mapTapToSquare(10f, 10f, -100f, false, 180))
        assertEquals(0 to 0, ChessBoardGeometry.mapTapToBoardCell(-20f, -5f, 800f, 0))
        assertEquals(7 to 7, ChessBoardGeometry.mapTapToBoardCell(999f, 999f, 800f, 0))
        assertEquals(7 to 7, ChessBoardGeometry.mapTapToBoardCell(-20f, -5f, 800f, 180))
        assertEquals(0 to 0, ChessBoardGeometry.mapTapToBoardCell(999f, 999f, 800f, 180))
    }
}
