package com.example.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchAnalyzerTest {

    @Test
    fun buildMatchId_isDeterministicAndSanitized() {
        val id1 = MatchAnalyzer.buildMatchId("ludo/room #42", 1_700_000_123_000L)
        val id2 = MatchAnalyzer.buildMatchId("ludo/room #42", 1_700_000_123_000L)
        assertEquals(id1, id2)
        assertFalse(id1.contains('/'))
        assertFalse(id1.contains('#'))
        assertTrue(id1.endsWith("_1700000123000"))
    }

    @Test
    fun computeDiceHistogram_tracksCountsSixesDoubleSixesAndOvershoots() {
        val rolls = listOf(1, 2, 3, 6, 6, 4, 5, 6, 1, 6, 6, 6)
        val stats = MatchAnalyzer.computeDiceHistogram(rolls, overshoots = 2)
        assertEquals(12, stats.totalRolls)
        assertEquals(listOf(2, 1, 1, 1, 1, 6), stats.counts)
        assertEquals(6, stats.sixes)
        assertEquals(3, stats.doubleSixes) // (6,6), (6,6), (6,6)
        assertEquals(2, stats.overshoots)
        assertTrue(stats.luckDeltaPct > 0.0)
    }

    @Test
    fun analyzeLudo_aggregatesCapturesAndInsights() {
        val players = listOf(
            MatchPlayerEntry(uid = "u1", displayName = "Alex", seat = 0, rank = 1, isWinner = true),
            MatchPlayerEntry(uid = "u2", displayName = "Sam", seat = 1, rank = 2, isWinner = false)
        )
        val events = listOf(
            MatchReplayEvent(seq = 1, tsOffsetMs = 1_000L, actorUid = "u1", actorName = "Alex", type = "ROLL", diceValue = 6, isKeyMoment = true),
            MatchReplayEvent(seq = 2, tsOffsetMs = 3_000L, actorUid = "u1", actorName = "Alex", type = "RELEASE"),
            MatchReplayEvent(seq = 3, tsOffsetMs = 5_000L, actorUid = "u1", actorName = "Alex", type = "CAPTURE", isKeyMoment = true),
            MatchReplayEvent(seq = 4, tsOffsetMs = 8_000L, actorUid = "u2", actorName = "Sam", type = "ROLL", diceValue = 3),
            MatchReplayEvent(seq = 5, tsOffsetMs = 10_000L, actorUid = "u2", actorName = "Sam", type = "OVERSHOOT", isKeyMoment = true)
        )
        val record = MatchAnalyzer.analyzeLudo(
            roomId = "ludo_999",
            roomCode = "999",
            mode = MatchMode.ONLINE,
            startedAtMs = 100_000L,
            endedAtMs = 110_000L,
            players = players,
            winnerUid = "u1",
            resultReason = "Finished",
            events = events
        )
        assertEquals(2L, record.metrics["totalRolls"])
        assertEquals(1L, record.metrics["captures"])
        assertEquals(1L, record.metrics["overshoots"])
        assertEquals("Alex", record.winnerName)
        assertFalse(record.isLegacyRecord)
        assertTrue(record.hasDetailedReplay)
        assertTrue(record.keyInsights.isNotEmpty())
    }

    @Test
    fun computeChessMaterialDiff_andReplayCurve_areAccurate() {
        val startFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        assertEquals(0, MatchAnalyzer.computeChessMaterialDiff(startFen))

        val whiteUpQueenFen = "rnb1kbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        assertEquals(9, MatchAnalyzer.computeChessMaterialDiff(whiteUpQueenFen))

        val events = listOf(
            MatchReplayEvent(seq = 1, san = "e4", fenAfter = startFen),
            MatchReplayEvent(seq = 2, san = "Qxd8+", fenAfter = whiteUpQueenFen, isKeyMoment = true)
        )
        val curve = MatchAnalyzer.buildChessMaterialCurve(events)
        assertEquals(listOf(0, 9), curve)

        val record = MatchAnalyzer.analyzeChess(
            roomId = "chess_42",
            roomCode = "42",
            mode = MatchMode.ONLINE,
            startedAtMs = 200_000L,
            endedAtMs = 260_000L,
            players = listOf(
                MatchPlayerEntry(uid = "w", displayName = "White", seat = 0, rank = 1, isWinner = true),
                MatchPlayerEntry(uid = "b", displayName = "Black", seat = 1, rank = 2, isWinner = false)
            ),
            winnerUid = "w",
            resultReason = "Checkmate",
            events = events,
            openingName = "Scandinavian"
        )
        assertEquals(listOf(0, 9), record.materialCurve)
        assertEquals(9L, record.metrics["biggestSwing"])
        assertEquals(1L, record.metrics["captures"])
        assertEquals(1L, record.metrics["checks"])
    }

    @Test
    fun buildLegacyRecord_neverFabricatesReplayData() {
        val record = MatchAnalyzer.buildLegacyRecord(
            roomId = "legacy_1",
            roomCode = "LEG1",
            gameType = MatchGameType.SNAKES,
            startedAtMs = 50_000L,
            endedAtMs = 60_000L,
            players = listOf(MatchPlayerEntry(uid = "u1", displayName = "Alex", rank = 1, isWinner = true)),
            winnerUid = "u1"
        )
        assertTrue(record.isLegacyRecord)
        assertFalse(record.hasDetailedReplay)
        assertEquals(0, record.diceHistogram.totalRolls)
        assertEquals(0, record.replayChunkCount)
    }

    @Test
    fun computeAggregateStats_computesWinRateAndFavoriteGame() {
        val m1 = MatchAnalyzer.buildLegacyRecord("r1", "1", MatchGameType.LUDO, startedAtMs = 1, endedAtMs = 61_000, players = listOf(MatchPlayerEntry(uid = "u1")), winnerUid = "u1")
        val m2 = MatchAnalyzer.buildLegacyRecord("r2", "2", MatchGameType.LUDO, startedAtMs = 2, endedAtMs = 62_000, players = listOf(MatchPlayerEntry(uid = "u1")), winnerUid = "u2")
        val m3 = MatchAnalyzer.buildLegacyRecord("r3", "3", MatchGameType.CHESS, startedAtMs = 3, endedAtMs = 63_000, players = listOf(MatchPlayerEntry(uid = "u1")), winnerUid = "")
        val agg = MatchAnalyzer.computeAggregateStats(listOf(m1, m2, m3), focusUid = "u1")
        assertEquals(3, agg.totalMatches)
        assertEquals(1, agg.wins)
        assertEquals(1, agg.losses)
        assertEquals(1, agg.draws)
        assertEquals(33, agg.winRatePct)
        assertEquals(MatchGameType.LUDO, agg.favoriteGame)
    }
}
