package com.example.ludo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Targeted regression suite for Ludo Items 2, 3, 5, 7, 8, and 9:
 * - Item 2: Balanced 18-die shoe default + triple-six ban preserved; legacy fairness keys ignored
 * - Item 3: 60_000L ms (1 minute) Ludo turn timer across 2P–6P; Snakes unchanged
 * - Item 5: Hot Tile +1 disabled across defaults, legacy RTDB maps, summary badges, hints, and move enrichment
 * - Item 7: Monotonic LudoTurnTimerAnchor / LudoTurnTimerMath clamping & background/resume behavior
 * - Item 8: Instant 1-tap play invariant (twoTapConfirm locked false)
 * - Item 9: Exact-roll Home finish rule preserved without overshooting Home
 */
class LudoItemsBatchTest {

    @Test
    fun item2_balancedShoeAndTripleSixBanRemainDefaultsAndLegacyFairnessKeysIgnored() {
        val defaultRules = LudoRulesConfig()
        assertEquals(DiceMode.BALANCED_SHOE, defaultRules.diceMode)
        assertEquals(TripleSixRule.BANNED, defaultRules.tripleSixRule)

        val parsed = LudoRulesConfig.fromRtdbMap(
            mapOf(
                "ruleset" to ArenaRuleset.DYNAMIC_ARENA.wire,
                "fairness" to false,
                "diceFairness" to "disabled",
                "hotTilesEnabled" to true,
                "hotTiles" to listOf(3, 9, 14),
                "hotTileIndices" to listOf(5)
            )
        )
        assertEquals(DiceMode.BALANCED_SHOE, parsed.diceMode)
        assertEquals(TripleSixRule.BANNED, parsed.tripleSixRule)
        assertFalse(parsed.hotTilesEnabled)
    }

    @Test
    fun item3_ludoTurnTimerIsOneMinuteAcross2To6PlayersWhileSnakesUnchanged() {
        assertEquals(60_000L, LudoEngine.TURN_DURATION_MS)
        assertEquals(60, LudoEngine.TURN_DURATION_SECONDS)
        for (players in 2..6) {
            assertEquals(
                "Ludo turn timer must be 60s for ${players}P",
                60_000L,
                turnDurationMsForPlayers(players, isSnakes = false)
            )
            assertEquals(
                "computeDynamicTurnMs must be 60s for ${players}P",
                60_000L,
                LudoEngine.computeDynamicTurnMs(players)
            )
        }
        // Snakes & Ladders remains unchanged
        assertEquals(16_000L, turnDurationMsForPlayers(2, isSnakes = true))
        assertEquals(13_000L, turnDurationMsForPlayers(4, isSnakes = true))
        assertEquals(10_000L, turnDurationMsForPlayers(6, isSnakes = true))
    }

    @Test
    fun item5_hotTileDisabledInAllPresetsBadgesHintsAndMoveEnrichment() {
        assertFalse(LudoRulesConfig.CLASSIC.hotTilesEnabled)
        assertFalse(LudoRulesConfig.DYNAMIC_ARENA.hotTilesEnabled)
        assertFalse(LudoRulesConfig.FAST_BLITZ.hotTilesEnabled)
        assertFalse(LudoRulesConfig.CHAOS_PARTY.hotTilesEnabled)
        assertFalse(LudoRulesConfig.TEAM_2V2.hotTilesEnabled)
        assertFalse(LudoRulesConfig.dynamicArenaDefault().hotTilesEnabled)

        LudoRulesPreset.entries.forEach { preset ->
            val cfg = preset.toConfig()
            assertFalse(
                "Preset ${preset.name} must keep hotTilesEnabled = false",
                cfg.hotTilesEnabled
            )
            assertTrue(
                "Preset ${preset.name} badges must not mention Hot Tiles",
                cfg.summaryBadges().none { it.contains("Hot", ignoreCase = true) }
            )
            assertFalse(
                "Preset ${preset.name} subtitle must not mention Hot Tiles",
                preset.subtitle.contains("Hot", ignoreCase = true)
            )
        }

        val gameWithLegacyHotTile = LudoGameState(
            phase = LudoGamePhase.MOVE,
            turnSeat = 0,
            diceValue = 3,
            hotTileGlobalIdx = 5,
            hotTileExpiresRound = 2,
            tokens = mapOf(
                0 to listOf(2, -1, -1, -1),
                1 to listOf(-1, -1, -1, -1)
            )
        )
        val hints = LudoEngine.computeCutAndDangerHints(
            game = gameWithLegacyHotTile,
            seat = 0,
            dice = 3,
            isSixPlayer = false,
            rules = LudoRulesConfig.DYNAMIC_ARENA
        )
        assertTrue(hints.none { it.isHotTile })

        val moveOutcome = requireNotNull(
            LudoEngine.applyMove(
                game = gameWithLegacyHotTile,
                activeSeats = listOf(0, 1),
                seat = 0,
                tokenIdx = 0,
                nowMs = 10_000L,
                rules = LudoRulesConfig.DYNAMIC_ARENA
            )
        )
        val enriched = LudoEngine.enrichMoveOutcomeWithArenaTwists(
            preGame = gameWithLegacyHotTile,
            outcome = moveOutcome,
            moverSeat = 0,
            moverUid = "u0",
            victimUid = null,
            activeSeats = listOf(0, 1),
            isSixPlayer = false,
            rules = LudoRulesConfig.DYNAMIC_ARENA
        )
        assertEquals(-1, enriched.hotTileGlobalIdx)
        assertEquals(0, enriched.hotTileExpiresRound)
        assertFalse(enriched.dramaBanner.contains("HOT TILE", ignoreCase = true))
    }

    @Test
    fun item7_turnTimerAnchorIsMonotonicAndHandlesResumeAccurately() {
        val anchor = LudoTurnTimerAnchor(
            turnKey = "m1_0_move_1000_7",
            anchorElapsedMs = 100_000L,
            initialRemainingMs = 60_000L,
            durationMs = 60_000L
        )
        assertEquals(1f, anchor.progressAt(100_000L), 0.0001f)
        assertEquals(60, anchor.wholeSecondsAt(100_000L))
        assertEquals(0.5f, anchor.progressAt(130_000L), 0.0001f)
        assertEquals(30, anchor.wholeSecondsAt(130_000L))
        // Simulate background -> foreground resume 49.5s later (10.5s left -> ceil 11s)
        assertEquals(11, anchor.wholeSecondsAt(149_500L))
        assertEquals(10_500L, anchor.remainingMsAt(149_500L))
        // Past deadline clamps cleanly to 0
        assertEquals(0f, anchor.progressAt(175_000L), 0.0001f)
        assertEquals(0, anchor.wholeSecondsAt(175_000L))

        // Monotonic guards prevent backward jumps within the same turn key
        assertEquals(0.42f, LudoTurnTimerMath.clampMonotonicProgress(candidate = 0.55f, previous = 0.42f), 0.0001f)
        assertEquals(0.39f, LudoTurnTimerMath.clampMonotonicProgress(candidate = 0.39f, previous = 0.42f), 0.0001f)
        assertEquals(12, LudoTurnTimerMath.clampMonotonicSeconds(candidate = 15, previous = 12, maxSeconds = 60))
        assertEquals(11, LudoTurnTimerMath.clampMonotonicSeconds(candidate = 11, previous = 12, maxSeconds = 60))
        assertEquals("10s", LudoTurnTimerMath.formatCompactSeconds(10))
        assertEquals("0s", LudoTurnTimerMath.formatCompactSeconds(-3))

        // Turn key separates roll vs move sub-phase on the same seat/timestamp
        val rollKey = LudoTurnTimerMath.buildTurnKey("m1", 0, LudoGamePhase.ROLL, 1000L, 4L)
        val moveKey = LudoTurnTimerMath.buildTurnKey("m1", 0, LudoGamePhase.MOVE, 1000L, 5L)
        assertTrue(rollKey != moveKey)
    }

    @Test
    fun item8_instantOneTapConfirmStateIsLockedFalse() {
        assertFalse(LudoControlPrefs.twoTapConfirm.value)
    }

    @Test
    fun item9_exactRollFinishRuleStillPreventsOvershootingHome() {
        val goal = LudoEngine.HOME_STEP
        val game = LudoGameState(
            phase = LudoGamePhase.MOVE,
            turnSeat = 0,
            diceValue = 2,
            tokens = mapOf(
                0 to listOf(goal - 1, -1, -1, -1),
                1 to listOf(0, -1, -1, -1)
            )
        )
        // Rolling 2 from one step before Home must NOT be legal (overshoots Home)
        val invalidMoves = LudoEngine.computeMovableTokens(game.tokensForSeat(0), dice = 2)
        assertTrue(invalidMoves.isEmpty())

        // Rolling exact 1 reaches Home legally
        val exactMoves = LudoEngine.computeMovableTokens(game.tokensForSeat(0), dice = 1)
        assertEquals(listOf(0), exactMoves)
    }
}
