package com.example.ludo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LudoTapAndLayoutTest {

    @Test
    fun boardTileToScreenCenterRoundTripsAcrossAllRotationsIncludingEdgeTile14_7() {
        val boardSizePx = 1080f
        val cell = boardSizePx / 15f
        val rotations = listOf(0, 90, 180, 270)
        val tiles = listOf(
            0 to 0,
            6 to 1,
            1 to 8,
            8 to 13,
            13 to 6,
            7 to 7,
            14 to 7,
            0 to 7,
            7 to 0,
            7 to 14,
            14 to 14
        )

        for (rot in rotations) {
            val steps = (rot / 90).mod(4)
            for ((col, row) in tiles) {
                val (sx, sy) = LudoEngine.boardTileToScreenCenter(
                    col = col,
                    row = row,
                    boardSizePx = boardSizePx,
                    seatRotationDeg = rot
                )
                assertTrue("sx out of bounds for ($col,$row) rot=$rot: $sx", sx in 0f..boardSizePx)
                assertTrue("sy out of bounds for ($col,$row) rot=$rot: $sy", sy in 0f..boardSizePx)

                val (roundCol, roundRow) = LudoEngine.screenCenterToBoardTile(
                    x = sx,
                    y = sy,
                    boardSizePx = boardSizePx,
                    seatRotationDeg = rot
                )
                assertEquals("col mismatch for ($col,$row) rot=$rot", col, roundCol)
                assertEquals("row mismatch for ($col,$row) rot=$rot", row, roundRow)

                val (invU, invV) = LudoBoardGeometry.screenToLogicalPoint(sx, sy, boardSizePx, steps)
                assertEquals(col + 0.5f, invU, 1e-3f)
                assertEquals(row + 0.5f, invV, 1e-3f)
            }
        }
    }

    @Test
    fun boardTileToScreenCenterMatchesExactOuterTile14_7RotationCoordinates() {
        val boardSizePx = 900f
        val unitPx = boardSizePx / 15f // 60f
        val expectedEdge = LudoBoardGeometry.mapLogicalToVisualUnit(14.5f) * unitPx // 14.525 * 60 = 871.5f
        val expectedMid = LudoBoardGeometry.mapLogicalToVisualUnit(7.5f) * unitPx   // 7.5 * 60 = 450.0f
        val expectedOpp = LudoBoardGeometry.mapLogicalToVisualUnit(0.5f) * unitPx   // 0.475 * 60 = 28.5f

        val r0 = LudoEngine.boardTileToScreenCenter(14, 7, boardSizePx, 0)
        assertEquals(expectedEdge, r0.first, 1e-3f)
        assertEquals(expectedMid, r0.second, 1e-3f)

        val r90 = LudoEngine.boardTileToScreenCenter(14, 7, boardSizePx, 90)
        assertEquals(expectedMid, r90.first, 1e-3f)
        assertEquals(expectedOpp, r90.second, 1e-3f)

        val r180 = LudoEngine.boardTileToScreenCenter(14, 7, boardSizePx, 180)
        assertEquals(expectedOpp, r180.first, 1e-3f)
        assertEquals(expectedMid, r180.second, 1e-3f)

        val r270 = LudoEngine.boardTileToScreenCenter(14, 7, boardSizePx, 270)
        assertEquals(expectedMid, r270.first, 1e-3f)
        assertEquals(expectedEdge, r270.second, 1e-3f)
    }

    @Test
    fun stackedFanOutOffsetsApplyCleanlyAndStayInsideTileBounds() {
        val boardSizePx = 1050f
        val cell = boardSizePx / 15f // 70f

        assertEquals(0f to 0f, LudoEngine.tokenStackOffset(index = 0, count = 1, cellSizePx = cell))

        for (count in 2..6) {
            val offsets = (0 until count).map { idx ->
                LudoEngine.tokenStackOffset(index = idx, count = count, cellSizePx = cell)
            }
            assertEquals("Expected distinct offsets for count=$count", count, offsets.toSet().size)

            val (baseX, baseY) = LudoEngine.boardTileToScreenCenter(14, 7, boardSizePx, 90)
            offsets.forEachIndexed { idx, (ox, oy) ->
                val (sx, sy) = LudoEngine.boardTileToScreenCenter(
                    col = 14,
                    row = 7,
                    boardSizePx = boardSizePx,
                    seatRotationDeg = 90,
                    stackOffsetX = ox,
                    stackOffsetY = oy
                )
                assertEquals(baseX + ox, sx, 1e-3f)
                assertEquals(baseY + oy, sy, 1e-3f)
                assertTrue("Offset x too large for count=$count idx=$idx", kotlin.math.abs(ox) < cell * 0.5f)
                assertTrue("Offset y too large for count=$count idx=$idx", kotlin.math.abs(oy) < cell * 0.5f)

                // Even with fan-out offset, tapping the fanned token maps back to tile (14, 7)
                val (roundCol, roundRow) = LudoEngine.screenCenterToBoardTile(sx, sy, boardSizePx, 90)
                assertEquals(14, roundCol)
                assertEquals(7, roundRow)
            }
        }
    }

    @Test
    fun hexArmAngleDegPlacesAnchorSeatAtBottom6OClock() {
        assertEquals(90.0, LudoEngine.hexArmAngleDeg(arm = 0, anchorSeat = 0), 1e-6)
        assertEquals(90.0, LudoEngine.hexArmAngleDeg(arm = 3, anchorSeat = 3), 1e-6)
        assertEquals(150.0, LudoEngine.hexArmAngleDeg(arm = 4, anchorSeat = 3), 1e-6)
        assertEquals(390.0, LudoEngine.hexArmAngleDeg(arm = 2, anchorSeat = 3), 1e-6)
    }

    @Test
    fun resolveLudoTokenTapPicksClosestLegalMovableTokenAndIgnoresBlockedCloserToken() {
        val cell = 72f
        val minRadius = 78f // > cell * 0.68f (48.96f)
        val candidates = listOf(
            LudoTapCandidate(tokenId = 0, screenX = 100f, screenY = 100f, pos = 10, isMovable = false, destinationPos = 10),
            LudoTapCandidate(tokenId = 1, screenX = 135f, screenY = 100f, pos = 15, isMovable = true, destinationPos = 18),
            LudoTapCandidate(tokenId = 2, screenX = 170f, screenY = 100f, pos = 22, isMovable = true, destinationPos = 25)
        )

        val res = LudoEngine.resolveLudoTokenTap(
            tapX = 102f,
            tapY = 100f,
            candidates = candidates,
            cellSizePx = cell,
            minTapRadiusPx = minRadius,
            isSubmittingMove = false
        )

        assertTrue("Expected Move but got $res", res is LudoTapResolution.Move)
        val move = res as LudoTapResolution.Move
        assertEquals(1, move.tokenId)
        assertEquals(33f, move.distancePx, 1e-2f)
    }

    @Test
    fun resolveLudoTokenTapDispatchesImmediatelyForIdenticalStackedTwins() {
        val cell = 72f
        val (ox0, oy0) = LudoEngine.tokenStackOffset(0, 2, cell)
        val (ox1, oy1) = LudoEngine.tokenStackOffset(1, 2, cell)
        val center = LudoEngine.boardTileToScreenCenter(14, 7, boardSizePx = cell * 15f, seatRotationDeg = 90)
        val candidates = listOf(
            LudoTapCandidate(
                tokenId = 0,
                screenX = center.first + ox0,
                screenY = center.second + oy0,
                pos = 12,
                isMovable = true,
                destinationPos = 16
            ),
            LudoTapCandidate(
                tokenId = 1,
                screenX = center.first + ox1,
                screenY = center.second + oy1,
                pos = 12,
                isMovable = true,
                destinationPos = 16
            )
        )

        // Tap dead center between both identical stacked twins -> instant Move (never Ambiguous)
        val res = LudoEngine.resolveLudoTokenTap(
            tapX = center.first,
            tapY = center.second,
            candidates = candidates,
            cellSizePx = cell,
            minTapRadiusPx = 78f
        )

        assertTrue("Identical stacked twins must resolve immediately to Move, got $res", res is LudoTapResolution.Move)
        assertEquals(0, (res as LudoTapResolution.Move).tokenId)
    }

    @Test
    fun resolveLudoTokenTapReturnsAmbiguousOnlyForDistinctOverlappingOutcomes() {
        val cell = 72f
        val distinctCandidates = listOf(
            LudoTapCandidate(tokenId = 0, screenX = 300f, screenY = 300f, pos = 10, isMovable = true, destinationPos = 14),
            LudoTapCandidate(tokenId = 1, screenX = 310f, screenY = 300f, pos = 20, isMovable = true, destinationPos = 24),
            // Twin of token 0 should deduplicate in Ambiguous representative list
            LudoTapCandidate(tokenId = 2, screenX = 302f, screenY = 302f, pos = 10, isMovable = true, destinationPos = 14)
        )

        val ambiguous = LudoEngine.resolveLudoTokenTap(
            tapX = 305f,
            tapY = 300f,
            candidates = distinctCandidates,
            cellSizePx = cell,
            minTapRadiusPx = 78f
        )

        assertTrue("Expected Ambiguous for distinct overlapping outcomes, got $ambiguous", ambiguous is LudoTapResolution.Ambiguous)
        val reps = (ambiguous as LudoTapResolution.Ambiguous).matchingTokens
        assertEquals(2, reps.size)
        assertNotEquals(reps[0].pos, reps[1].pos)

        // Separated beyond ambiguous band (cell * 0.28f = 20.16f) -> resolves cleanly to closest
        val separated = listOf(
            LudoTapCandidate(tokenId = 0, screenX = 300f, screenY = 300f, pos = 10, isMovable = true, destinationPos = 14),
            LudoTapCandidate(tokenId = 1, screenX = 340f, screenY = 300f, pos = 20, isMovable = true, destinationPos = 24)
        )
        val clearMove = LudoEngine.resolveLudoTokenTap(
            tapX = 302f,
            tapY = 300f,
            candidates = separated,
            cellSizePx = cell,
            minTapRadiusPx = 78f
        )
        assertTrue("Expected Move when outside ambiguous band, got $clearMove", clearMove is LudoTapResolution.Move)
        assertEquals(0, (clearMove as LudoTapResolution.Move).tokenId)
    }

    @Test
    fun resolveLudoTokenTapBlocksWhenSubmittingOrOutOfRadiusOrNoMovable() {
        val cell = 72f
        val candidates = listOf(
            LudoTapCandidate(tokenId = 0, screenX = 100f, screenY = 100f, pos = 5, isMovable = true, destinationPos = 9)
        )

        val submitting = LudoEngine.resolveLudoTokenTap(
            tapX = 100f,
            tapY = 100f,
            candidates = candidates,
            cellSizePx = cell,
            minTapRadiusPx = 78f,
            isSubmittingMove = true
        )
        assertEquals(LudoTapResolution.Ignored("isSubmittingMove"), submitting)

        val outOfRadius = LudoEngine.resolveLudoTokenTap(
            tapX = 250f,
            tapY = 100f,
            candidates = candidates,
            cellSizePx = cell,
            minTapRadiusPx = 78f
        )
        assertEquals(LudoTapResolution.Ignored("out_of_radius"), outOfRadius)

        val noneMovable = LudoEngine.resolveLudoTokenTap(
            tapX = 100f,
            tapY = 100f,
            candidates = listOf(candidates.first().copy(isMovable = false)),
            cellSizePx = cell,
            minTapRadiusPx = 78f
        )
        assertEquals(LudoTapResolution.Ignored("no_movable_tokens"), noneMovable)
    }

    @Test
    fun twoTapConfirmDefaultsFalseForInstantFirstTapMove() {
        assertFalse(
            "LudoControlPrefs.twoTapConfirm must default to false (instant 1-tap play)",
            LudoControlPrefs.twoTapConfirm.value
        )
    }
}
