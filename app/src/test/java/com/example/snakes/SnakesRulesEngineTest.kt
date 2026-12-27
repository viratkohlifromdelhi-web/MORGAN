package com.example.snakes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SnakesRulesEngineTest {

    @Test
    fun getNextActivePlayerIndexSkipsLeftAndRemovedPlayers() {
        val players = listOf(
            SnakesPlayer(uid = "host", seat = 0, isOnline = true, status = "ACTIVE", removedByHost = false),
            SnakesPlayer(uid = "kicked", seat = 1, isOnline = false, status = "LEFT", removedByHost = true),
            SnakesPlayer(uid = "left", seat = 2, isOnline = false, status = "LEFT", removedByHost = false),
            SnakesPlayer(uid = "guest", seat = 3, isOnline = true, status = "ACTIVE", removedByHost = false)
        )

        assertEquals(3, SnakesRulesEngine.getNextActivePlayerIndex(players, currentUid = "host"))
        assertEquals(0, SnakesRulesEngine.getNextActivePlayerIndex(players, currentUid = "guest"))
        assertEquals(3, SnakesRulesEngine.getNextActivePlayerIndex(players, currentUid = "kicked"))

        val noneLeft = players.map { it.copy(status = "LEFT", removedByHost = true) }
        assertEquals(-1, SnakesRulesEngine.getNextActivePlayerIndex(noneLeft, currentUid = "host"))
    }

    @Test
    fun resolveRollSkipsRemovedPlayerAndIgnoresRemovedGhostOnSameSquare() {
        val host = SnakesPlayer(uid = "host", displayName = "Host", seat = 0, isOnline = true, status = "ACTIVE")
        val kicked = SnakesPlayer(uid = "kicked", displayName = "Kicked", seat = 1, isOnline = false, status = "LEFT", removedByHost = true)
        val guest = SnakesPlayer(uid = "guest", displayName = "Guest", seat = 2, isOnline = true, status = "ACTIVE")

        val room = SnakesRoom(
            meta = SnakesRoomMeta(
                roomCode = "TEST01",
                hostUid = "host",
                maxPlayers = 3,
                mode = SnakesMode.RIVAL_CHAOS,
                boardTheme = SnakesBoardTheme.CLASSIC_MINT,
                status = SnakesRoomStatus.PLAYING
            ),
            players = linkedMapOf(
                host.uid to host,
                kicked.uid to kicked,
                guest.uid to guest
            ),
            // Even if a stale position existed for a removed player at Sq 15, Rival Chaos must ignore it
            positions = linkedMapOf(
                host.uid to 10,
                kicked.uid to 15,
                guest.uid to 4
            ),
            game = SnakesGameState(
                turnUid = "host",
                phase = SnakesGamePhase.ROLLING,
                turnNumber = 3
            )
        )

        val resolution = SnakesRulesEngine.resolveRoll(
            room = room,
            rollerUid = "host",
            diceValue = 5,
            preset = SnakesBoardPresets.classicMint,
            nowMs = 10_000L
        )

        assertEquals(15, resolution.lastRoll.finalPos)
        assertEquals("", resolution.lastRoll.bumpedVictimUid)
        assertEquals("guest", resolution.nextTurnUid)
    }

    @Test
    fun offlineAiTurnScopeDoesNotLeakToActiveHumansOrRemovedPlayers() {
        val activeHuman = SnakesPlayer(uid = "h1", seat = 0, isOnline = true, isBot = false, status = "ACTIVE")
        val offlineHuman = SnakesPlayer(uid = "h2", seat = 1, isOnline = false, isBot = false, status = "ACTIVE")
        val removedHuman = SnakesPlayer(uid = "h3", seat = 2, isOnline = false, isBot = false, status = "LEFT", removedByHost = true)
        val soloBot = SnakesPlayer(uid = "bot_viper", seat = 3, isOnline = true, isBot = true, status = "ACTIVE")

        fun isOfflineAiTurn(player: SnakesPlayer, isSoloMode: Boolean): Boolean =
            !isSoloMode && !player.isLeft && !player.isBot && !player.isOnline

        assertFalse(isOfflineAiTurn(activeHuman, isSoloMode = false))
        assertTrue(isOfflineAiTurn(offlineHuman, isSoloMode = false))
        assertFalse(isOfflineAiTurn(removedHuman, isSoloMode = false))
        assertFalse(isOfflineAiTurn(soloBot, isSoloMode = false))
        assertFalse(isOfflineAiTurn(offlineHuman, isSoloMode = true))
    }

    @Test
    fun tileZeroMovesDirectlyWithoutRequiringOneAndAppliesLadder() {
        val host = SnakesPlayer(uid = "host", displayName = "Host", seat = 0, isOnline = true, status = "ACTIVE")
        val guest = SnakesPlayer(uid = "guest", displayName = "Guest", seat = 1, isOnline = true, status = "ACTIVE")
        val preset = SnakesBoardPresets.classicMint

        val baseRoom = SnakesRoom(
            meta = SnakesRoomMeta(
                roomCode = "START1",
                hostUid = "host",
                maxPlayers = 2,
                mode = SnakesMode.CLASSIC,
                boardTheme = SnakesBoardTheme.CLASSIC_MINT,
                status = SnakesRoomStatus.PLAYING
            ),
            players = linkedMapOf(host.uid to host, guest.uid to guest),
            positions = linkedMapOf(host.uid to 0, guest.uid to 0),
            game = SnakesGameState(
                turnUid = "host",
                phase = SnakesGamePhase.ROLLING,
                turnNumber = 0
            )
        )

        // Rolling 4 from tile 0 lands cleanly on tile 4 (0 + 4 = 4), no 1-to-unlock barrier
        val fourRes = SnakesRulesEngine.resolveRoll(
            room = baseRoom,
            rollerUid = "host",
            diceValue = 4,
            preset = preset,
            nowMs = 1_000L
        )
        assertEquals(0, fourRes.lastRoll.fromPos)
        assertEquals(4, fourRes.lastRoll.walkEndPos)
        assertEquals(4, fourRes.lastRoll.finalPos)
        assertEquals(4, fourRes.updatedPositions["host"])
        assertEquals("guest", fourRes.nextTurnUid)

        // Rolling onto a ladder base from tile 0 walks onto that tile and climbs the ladder to top
        val startLadderPreset = preset.copy(ladders = preset.ladders + (4 to 25))
        val ladderFromZeroRes = SnakesRulesEngine.resolveRoll(
            room = baseRoom,
            rollerUid = "host",
            diceValue = 4,
            preset = startLadderPreset,
            nowMs = 2_000L
        )
        assertEquals(0, ladderFromZeroRes.lastRoll.fromPos)
        assertEquals(4, ladderFromZeroRes.lastRoll.walkEndPos)
        assertEquals(25, ladderFromZeroRes.lastRoll.finalPos)
        assertEquals(SnakesEventType.LADDER, ladderFromZeroRes.lastRoll.eventType)
        assertEquals(25, ladderFromZeroRes.updatedPositions["host"])

        // Real classicMint ladder (8 -> 27) triggers after exact step arrival (2 + 6 -> 8 -> 27)
        val ladderRoom = baseRoom.copy(positions = linkedMapOf(host.uid to 2, guest.uid to 0))
        val ladderRes = SnakesRulesEngine.resolveRoll(
            room = ladderRoom,
            rollerUid = "host",
            diceValue = 6,
            preset = preset,
            nowMs = 2_500L
        )
        assertEquals(2, ladderRes.lastRoll.fromPos)
        assertEquals(8, ladderRes.lastRoll.walkEndPos)
        assertEquals(27, ladderRes.lastRoll.finalPos)
        assertEquals(SnakesEventType.LADDER, ladderRes.lastRoll.eventType)
        assertEquals(27, ladderRes.updatedPositions["host"])

        // Rolling from position P advances to P + dice accurately
        val midRoom = baseRoom.copy(positions = linkedMapOf(host.uid to 10, guest.uid to 0))
        val midRes = SnakesRulesEngine.resolveRoll(
            room = midRoom,
            rollerUid = "host",
            diceValue = 3,
            preset = preset,
            nowMs = 3_000L
        )
        assertEquals(10, midRes.lastRoll.fromPos)
        assertEquals(13, midRes.lastRoll.walkEndPos)
        assertEquals(13, midRes.lastRoll.finalPos)
    }
}
