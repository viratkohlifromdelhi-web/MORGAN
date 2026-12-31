package com.example.ludo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * Targeted regression suite for Ludo Items 4, 6, and 10:
 * - Item 4: Twins strictly isolated to Alpha Ludo -> Twins subtype (engine + rules + badges + legacy payloads)
 * - Item 6: Classical Ludo (default, zero twists) vs Alpha Ludo (all 5 real subtypes with unique descriptions)
 * - Item 10: Shared LudoBoardGeometry with shortened symmetric corner Home yards, continuous track lanes,
 *   exact inverse hit-testing across all 4 rotations, and non-overlapping base spawn slots.
 */
class LudoFinalBatchTest {

    @Test
    fun item6_classicalIsDefaultAndDisablesAllTwistsEvenWithLegacyFlags() {
        val defaultCfg = LudoRulesConfig()
        assertEquals(LudoMode.CLASSICAL, defaultCfg.mode)
        assertNull(defaultCfg.alphaSubtype)
        assertEquals(ArenaRuleset.PURE_CLASSIC, defaultCfg.ruleset)
        assertFalse(defaultCfg.isTwinsEnabled)
        assertFalse(defaultCfg.instantStarterPiece)
        assertFalse(defaultCfg.bountyCutEnabled)
        assertFalse(defaultCfg.momentumCardsEnabled)
        assertFalse(defaultCfg.hotTilesEnabled)
        assertFalse(defaultCfg.teamMode2v2)
        assertEquals("Classical", defaultCfg.modeBadgeText)

        // Legacy RTDB payload omitting "mode" MUST deserialize cleanly as CLASSICAL
        val legacy = LudoRulesConfig.fromRtdbMap(
            mapOf(
                "ruleset" to "DYNAMIC_ARENA",
                "twinsEnabled" to true,
                "instantStarterPiece" to true,
                "bountyCutEnabled" to true,
                "momentumCardsEnabled" to true,
                "hotTilesEnabled" to true,
                "teamMode2v2" to true
            )
        )
        assertEquals(LudoMode.CLASSICAL, legacy.mode)
        assertNull(legacy.alphaSubtype)
        assertFalse(legacy.isTwinsEnabled)
        assertFalse(legacy.instantStarterPiece)
        assertFalse(legacy.bountyCutEnabled)
        assertFalse(legacy.momentumCardsEnabled)
        assertFalse(legacy.hotTilesEnabled)
        assertFalse(legacy.teamMode2v2)
        assertTrue(legacy.summaryBadges().none { it.contains("Twin", ignoreCase = true) })
        assertTrue(legacy.summaryBadges().none { it.contains("Hot", ignoreCase = true) })
    }

    @Test
    fun item6_alphaLudoExposesAllFiveRealSubtypesWithUniqueDescriptions() {
        val subtypes = LudoAlphaSubtype.entries
        assertEquals(5, subtypes.size)
        assertEquals(subtypes.size, subtypes.map { it.label }.toSet().size)
        assertEquals(subtypes.size, subtypes.map { it.description }.toSet().size)

        subtypes.forEach { sub ->
            assertTrue("${sub.name} description must be non-empty", sub.description.isNotBlank())
            assertFalse(
                "${sub.name} description must not reference Hot Tile",
                sub.description.contains("Hot Tile", ignoreCase = true)
            )
            assertFalse(
                "${sub.name} description must not reference Need exact 1",
                sub.description.contains("Need exact 1", ignoreCase = true)
            )
            val cfg = LudoRulesConfig.alphaWithSubtype(sub, maxPlayers = 4)
            assertEquals(LudoMode.ALPHA, cfg.mode)
            assertEquals(sub, cfg.alphaSubtype)
            assertTrue(cfg.modeBadgeText.startsWith("Alpha · "))

            // RTDB round-trip preserves exact mode & subtype
            val restored = LudoRulesConfig.fromRtdbMap(cfg.toRtdbMap())
            assertEquals(cfg.mode, restored.mode)
            assertEquals(cfg.alphaSubtype, restored.alphaSubtype)
            assertEquals(cfg.isTwinsEnabled, restored.isTwinsEnabled)
        }
    }

    @Test
    fun item4_twinDiceStrictlyRestrictedToAlphaTwinsSubtype() {
        assertFalse(LudoRulesConfig.CLASSIC.isTwinsEnabled)
        assertFalse(LudoRulesConfig.DYNAMIC_ARENA.isTwinsEnabled)
        assertFalse(LudoRulesConfig.FAST_BLITZ.isTwinsEnabled)
        assertFalse(LudoRulesConfig.CHAOS_PARTY.isTwinsEnabled)
        assertFalse(LudoRulesConfig.TEAM_2V2.isTwinsEnabled)
        assertTrue(LudoRulesConfig.TWINS.isTwinsEnabled)

        // Even with 1000 deterministic seeds, card selection must NEVER deal TWIN_DICE unless allowTwinDice == true
        val tokens = mapOf(0 to listOf(-1, 5, 10, 15))
        for (seq in 0L until 1000L) {
            val nonTwinCard = LudoEngine.selectLudoCardForPlayer(
                tokens = tokens,
                seat = 0,
                roomSeed = 42L,
                seq = seq,
                wasJustCut = (seq % 2L == 0L),
                allowTwinDice = false
            )
            assertTrue(
                "Non-Twins card pool must never deal TWIN_DICE (got $nonTwinCard at seq=$seq)",
                nonTwinCard != LudoTacticalCard.TWIN_DICE
            )
        }

        // Alpha -> Twins DOES deal TWIN_DICE
        val dealtInTwins = (0L until 100L).map { seq ->
            LudoEngine.selectLudoCardForPlayer(
                tokens = tokens,
                seat = 0,
                roomSeed = 42L,
                seq = seq,
                wasJustCut = false,
                allowTwinDice = true
            )
        }
        assertTrue("Alpha -> Twins must deal TWIN_DICE", LudoTacticalCard.TWIN_DICE in dealtInTwins)

        // Non-Twins Alpha subtypes never deal TWIN_DICE via applyMomentumAndCard
        val baseGame = LudoGameState(
            phase = LudoGamePhase.MOVE,
            turnSeat = 0,
            roomSeed = 777L,
            tokens = tokens,
            momentum = mapOf("u0" to 95)
        )
        listOf(
            LudoRulesConfig.CLASSIC,
            LudoRulesConfig.DYNAMIC_ARENA,
            LudoRulesConfig.FAST_BLITZ,
            LudoRulesConfig.CHAOS_PARTY,
            LudoRulesConfig.TEAM_2V2
        ).forEach { rules ->
            for (seq in 1L..50L) {
                val (_, dealt) = LudoEngine.applyMomentumAndCard(
                    game = baseGame.copy(seq = seq, actionSeq = seq),
                    uid = "u0",
                    seat = 0,
                    gain = 20,
                    isSixPlayer = false,
                    rules = rules
                )
                assertTrue(
                    "Rules ${rules.modeBadgeText} must never deal TWIN_DICE",
                    dealt != LudoTacticalCard.TWIN_DICE
                )
            }
        }

        // CLASSICAL never deals any card or gains momentum at all
        val (afterClassical, classicalCard) = LudoEngine.applyMomentumAndCard(
            game = baseGame,
            uid = "u0",
            seat = 0,
            gain = 40,
            isSixPlayer = false,
            rules = LudoRulesConfig.CLASSIC
        )
        assertNull(classicalCard)
        assertEquals(95, afterClassical.momentum["u0"])
    }

    @Test
    fun item6_switchingBackToClassicalClearsAlphaSubtypeAndTwins() {
        val startedTwins = LudoRulesConfig.alphaWithSubtype(LudoAlphaSubtype.TWINS)
            .copy(colorblindShapes = true)
        assertTrue(startedTwins.isTwinsEnabled)

        val backToClassical = startedTwins.pureClassic().normalized(4)
        assertEquals(LudoMode.CLASSICAL, backToClassical.mode)
        assertNull(backToClassical.alphaSubtype)
        assertFalse(backToClassical.isTwinsEnabled)
        assertFalse(backToClassical.momentumCardsEnabled)
        assertFalse(backToClassical.bountyCutEnabled)
        assertFalse(backToClassical.instantStarterPiece)
        assertTrue("Accessibility colorblind preference should be preserved", backToClassical.colorblindShapes)
    }

    @Test
    fun item10_shortenedYardsAreSymmetricContinuousAndSmallerThanLegacy40Percent() {
        assertTrue(
            "YARD_RATIO (${LudoBoardGeometry.YARD_RATIO}) must be strictly smaller than legacy 0.40",
            LudoBoardGeometry.YARD_RATIO < LudoBoardGeometry.PREVIOUS_YARD_RATIO
        )
        assertTrue(
            "TRACK_RATIO (${LudoBoardGeometry.TRACK_RATIO}) must be strictly wider than legacy 0.20",
            LudoBoardGeometry.TRACK_RATIO > 0.20f
        )
        assertEquals(1f, LudoBoardGeometry.YARD_RATIO * 2f + LudoBoardGeometry.TRACK_RATIO, 1e-5f)

        // Exact symmetry: map(15 - u) == 15 - map(u) and strict monotonicity
        var prev = -1f
        for (i in 0..150) {
            val u = i / 10f
            val mapped = LudoBoardGeometry.mapLogicalToVisualUnit(u)
            val mirrored = LudoBoardGeometry.mapLogicalToVisualUnit(15f - u)
            assertTrue("Non-monotonic mapping at u=$u: $mapped <= $prev", mapped > prev)
            assertEquals("Asymmetry at u=$u", 15f - mapped, mirrored, 1e-3f)
            val roundTrip = LudoBoardGeometry.unmapVisualToLogicalUnit(mapped)
            assertEquals("Inverse mismatch at u=$u", u, roundTrip, 1e-3f)
            prev = mapped
        }

        // Exact Redmi 10 ~360dp portrait board checks (356dp board width)
        val boardPx = 356f
        val yardPx = LudoBoardGeometry.yardSizePx(boardPx)
        val crossCellPx = LudoBoardGeometry.cellCrossSizePx(boardPx)
        val lengthCellPx = LudoBoardGeometry.cellLengthSizePx(boardPx)
        assertEquals(135.28f, yardPx, 0.05f)
        assertEquals(28.48f, crossCellPx, 0.05f)
        assertEquals(22.55f, lengthCellPx, 0.05f)
        assertTrue("Cross cell must be wider than old 23.6dp cell", crossCellPx > 23.6f)
    }

    @Test
    fun item10_baseSlotsStayInsideShortenedYardsWithZeroOverlapAcrossAllRotations() {
        val boardPx = 1080f
        val rotations = listOf(0, 1, 2, 3)
        val seatCorners = mapOf(
            0 to (0f to 0f),
            1 to (9f to 0f),
            2 to (9f to 9f),
            3 to (0f to 9f)
        )
        for (rot in rotations) {
            for ((seat, origin) in seatCorners) {
                val yardBounds = LudoBoardGeometry.logicalRectToScreenBounds(
                    u0 = origin.first,
                    v0 = origin.second,
                    u1 = origin.first + 6f,
                    v1 = origin.second + 6f,
                    boardSizePx = boardPx,
                    rotationSteps = rot
                )
                assertEquals(
                    "Yard width mismatch for seat=$seat rot=$rot",
                    LudoBoardGeometry.yardSizePx(boardPx),
                    yardBounds.width,
                    0.5f
                )
                assertEquals(
                    "Yard height mismatch for seat=$seat rot=$rot",
                    LudoBoardGeometry.yardSizePx(boardPx),
                    yardBounds.height,
                    0.5f
                )

                val slots = LudoBoardGeometry.baseSlotCentersPx(seat, boardPx, rot)
                assertEquals(4, slots.size)
                slots.forEachIndexed { idx, (sx, sy) ->
                    assertTrue(
                        "Base slot ($seat,$idx) outside yard at rot=$rot: ($sx,$sy) not in $yardBounds",
                        yardBounds.contains(sx, sy)
                    )
                }
                // Zero overlap between any two base slots in the same yard
                for (i in 0 until slots.size) {
                    for (j in i + 1 until slots.size) {
                        val d = hypot(slots[i].first - slots[j].first, slots[i].second - slots[j].second)
                        assertTrue("Base slots $i and $j too close in seat=$seat rot=$rot: $d", d > yardBounds.width * 0.25f)
                    }
                }
            }
        }
    }

    @Test
    fun item10_outerLoopHitTestingMatchesRenderingAcrossAll52TilesAndAll4Rotations() {
        val boardPx = 1080f
        assertNotNull(LudoEngine.OUTER_LOOP)
        assertEquals(52, LudoEngine.OUTER_LOOP.size)

        for (rotDeg in listOf(0, 90, 180, 270)) {
            LudoEngine.OUTER_LOOP.forEachIndexed { globalIdx, coord ->
                val (sx, sy) = LudoEngine.boardTileToScreenCenter(coord.col, coord.row, boardPx, rotDeg)
                val (hitCol, hitRow) = LudoEngine.screenCenterToBoardTile(sx, sy, boardPx, rotDeg)
                assertEquals("Tile #$globalIdx col mismatch at rot=$rotDeg", coord.col, hitCol)
                assertEquals("Tile #$globalIdx row mismatch at rot=$rotDeg", coord.row, hitRow)
            }
        }
    }
}
