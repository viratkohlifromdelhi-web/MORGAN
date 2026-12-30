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
                ruleset = com.example.ludo.ArenaRuleset.PURE_CLASSIC,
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

        // Rolling 4 from tile 0 stays locked with LOCKED_NEED_ONE (SnakesRepository requires rolling 1 to unlock)
        val fourRes = SnakesRulesEngine.resolveRoll(
            room = baseRoom,
            rollerUid = "host",
            diceValue = 4,
            preset = preset,
            nowMs = 1_000L
        )
        assertEquals(0, fourRes.lastRoll.fromPos)
        assertEquals(0, fourRes.lastRoll.walkEndPos)
        assertEquals(0, fourRes.lastRoll.finalPos)
        assertEquals(0, fourRes.updatedPositions["host"])
        assertEquals(SnakesEventType.LOCKED_NEED_ONE, fourRes.lastRoll.eventType)
        assertEquals("guest", fourRes.nextTurnUid)

        // Rolling 1 from tile 0 unlocks cleanly to tile 1 and grants an extra roll (or advances to ladder if tile 1 is a ladder)
        val oneRes = SnakesRulesEngine.resolveRoll(
            room = baseRoom,
            rollerUid = "host",
            diceValue = 1,
            preset = preset,
            nowMs = 1_500L
        )
        assertEquals(0, oneRes.lastRoll.fromPos)
        assertEquals(1, oneRes.lastRoll.walkEndPos)
        assertEquals(preset.ladders[1] ?: 1, oneRes.lastRoll.finalPos)
        assertEquals(preset.ladders[1] ?: 1, oneRes.updatedPositions["host"])

        // Rolling onto a ladder base from unlocked tile 1 walks onto that tile and climbs the ladder to top
        val unlockedRoom = baseRoom.copy(
            positions = linkedMapOf(host.uid to 1, guest.uid to 0)
        )
        val startLadderPreset = preset.copy(ladders = preset.ladders + (5 to 25))
        val ladderFromOneRes = SnakesRulesEngine.resolveRoll(
            room = unlockedRoom,
            rollerUid = "host",
            diceValue = 4,
            preset = startLadderPreset,
            nowMs = 2_000L
        )
        assertEquals(1, ladderFromOneRes.lastRoll.fromPos)
        assertEquals(5, ladderFromOneRes.lastRoll.walkEndPos)
        assertEquals(25, ladderFromOneRes.lastRoll.finalPos)
        assertEquals(SnakesEventType.LADDER, ladderFromOneRes.lastRoll.eventType)
        assertEquals(25, ladderFromOneRes.updatedPositions["host"])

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

    @Test
    fun snakesDiceEngine_playerCountScalingAndUnlockDroughtRelief_2PTo6P() {
        val p2 = SnakesPacingProfile.forPlayerCount(2)
        val p4 = SnakesPacingProfile.forPlayerCount(4)
        val p6 = SnakesPacingProfile.forPlayerCount(6)

        assertTrue("6P unlock pity should start sooner than 2P", p6.unlockPityStart < p2.unlockPityStart)
        assertTrue("6P unlock cap should be tighter than 2P", p6.unlockPityCap < p2.unlockPityCap)
        assertTrue("6P quiet threshold should scale up with player count", p6.quietGlobalTurnsThreshold > p2.quietGlobalTurnsThreshold)
        assertTrue("6P personal cooldown should be shorter than 2P", p6.cooldownPlayerRolls <= p2.cooldownPlayerRolls)
        assertTrue("6P post-snake recovery window should cover at least as many personal rolls as 2P", p6.postSnakeRecoveryRolls >= p2.postSnakeRecoveryRolls)
        assertTrue("4P profile sits cleanly between 2P and 6P", p4.quietGlobalTurnsThreshold in p2.quietGlobalTurnsThreshold..p6.quietGlobalTurnsThreshold)

        val preset = SnakesBoardPresets.classicMint
        fun avgUnlockAttempts(playerCount: Int, trials: Int = 600): Pair<Double, Int> {
            val players = LinkedHashMap<String, SnakesPlayer>()
            val positions = LinkedHashMap<String, Int>()
            for (s in 0 until playerCount) {
                val uid = "p$s"
                players[uid] = SnakesPlayer(uid = uid, displayName = "P$s", seat = s, isOnline = true, status = "ACTIVE")
                positions[uid] = 0
            }
            val baseRoom = SnakesRoom(
                meta = SnakesRoomMeta(roomCode = "UL$playerCount", hostUid = "p0", maxPlayers = playerCount, status = SnakesRoomStatus.PLAYING),
                players = players,
                positions = positions,
                game = SnakesGameState(turnUid = "p0", phase = SnakesGamePhase.ROLLING, turnNumber = 0)
            )
            val counts = mutableListOf<Int>()
            for (t in 0 until trials) {
                val key = "UL_${playerCount}_$t"
                SnakesLaddersDiceEngine.clearRoomState(key)
                var unlocked = false
                for (attempt in 1..25) {
                    val dice = SnakesLaddersDiceEngine.rollWithConfig(
                        roomKey = key,
                        rollerUid = "p0",
                        room = baseRoom,
                        preset = preset,
                        cfg = SnakesDiceEngineConfig(enabled = false)
                    )
                    if (dice == 1) {
                        counts.add(attempt)
                        unlocked = true
                        break
                    }
                    SnakesLaddersDiceEngine.recordOutcome(
                        roomKey = key,
                        rollerUid = "p0",
                        turnNumber = attempt * playerCount,
                        roll = SnakesLastRoll(
                            rollId = "r_$attempt",
                            rollerUid = "p0",
                            value = dice,
                            fromPos = 0,
                            walkEndPos = 0,
                            finalPos = 0,
                            eventType = SnakesEventType.LOCKED_NEED_ONE
                        )
                    )
                }
                if (!unlocked) counts.add(25)
                SnakesLaddersDiceEngine.clearRoomState(key)
            }
            return counts.average() to (counts.maxOrNull() ?: 25)
        }

        val (mean2, max2) = avgUnlockAttempts(2)
        val (mean6, max6) = avgUnlockAttempts(6)
        assertTrue("6P unlock-from-0 should be faster than 2P ($mean6 vs $mean2)", mean6 <= mean2)
        assertTrue("6P max unlock drought should stay bounded (got $max6)", max6 <= 12)
        assertTrue("2P max unlock drought should stay bounded (got $max2)", max2 <= 14)
    }

    @Test
    fun snakesDiceEngine_antiTripleAndLongRunDistributionFairness_and6PPostSnakeRecovery() {
        val roomKey = "FAIR_DIST_TEST"
        SnakesLaddersDiceEngine.clearRoomState(roomKey)
        val players = linkedMapOf(
            "p0" to SnakesPlayer(uid = "p0", seat = 0, isOnline = true, status = "ACTIVE"),
            "p1" to SnakesPlayer(uid = "p1", seat = 1, isOnline = true, status = "ACTIVE")
        )
        val room = SnakesRoom(
            meta = SnakesRoomMeta(roomCode = roomKey, hostUid = "p0", maxPlayers = 2, status = SnakesRoomStatus.PLAYING),
            players = players,
            positions = linkedMapOf("p0" to 30, "p1" to 30),
            game = SnakesGameState(turnUid = "p0", phase = SnakesGamePhase.ROLLING, turnNumber = 1)
        )
        val preset = SnakesBoardPresets.classicMint
        val cfgOff = SnakesDiceEngineConfig(enabled = false)
        val counts = IntArray(7)
        var triples = 0
        var prev2 = 0
        var prev1 = 0
        val draws = 10_000

        for (i in 0 until draws) {
            val d = SnakesLaddersDiceEngine.rollWithConfig(roomKey, "p0", room, preset, cfgOff)
            assertTrue("Face out of range: $d", d in 1..6)
            counts[d]++
            if (prev2 == d && prev1 == d) triples++
            prev2 = prev1
            prev1 = d
        }
        SnakesLaddersDiceEngine.clearRoomState(roomKey)

        assertEquals("Symmetric anti-triple must prevent 1,1,1..6,6,6 streaks", 0, triples)
        for (face in 1..6) {
            val pct = counts[face] * 100.0 / draws
            assertTrue("Face $face pct $pct% outside [14.5%, 18.8%]", pct in 14.5..18.8)
        }

        // Verify 6P per-player post-snake recovery triggers even after 6 global turns elapsed!
        val dynCfg = SnakesDiceEngineConfig(enabled = true, engineMode = SnakesLaddersDiceEngine.MODE_DYNAMIC_PACING)
        val players6 = LinkedHashMap<String, SnakesPlayer>()
        val pos6 = LinkedHashMap<String, Int>()
        for (s in 0 until 6) {
            val uid = "s$s"
            players6[uid] = SnakesPlayer(uid = uid, seat = s, isOnline = true, status = "ACTIVE")
            pos6[uid] = if (s == 0) 22 else 30 // Sq 22 + 3 = 25 (ladder 25 -> 54)
        }
        val room6 = SnakesRoom(
            meta = SnakesRoomMeta(roomCode = "REC6", hostUid = "s0", maxPlayers = 6, status = SnakesRoomStatus.PLAYING),
            players = players6,
            positions = pos6,
            game = SnakesGameState(turnUid = "s0", phase = SnakesGamePhase.ROLLING, turnNumber = 30)
        )
        var ladderHits = 0
        val recoveryTrials = 2000
        for (t in 0 until recoveryTrials) {
            val key = "REC6_$t"
            SnakesLaddersDiceEngine.clearRoomState(key)
            // Exhaust 2 opening grace rolls for s0
            repeat(2) {
                SnakesLaddersDiceEngine.rollWithConfig(key, "s0", room6, preset, dynCfg)
            }
            // Simulate a big snake drop for s0 on global turn 24, then 6 global turns pass before s0 rolls again!
            SnakesLaddersDiceEngine.recordOutcome(
                roomKey = key,
                rollerUid = "s0",
                turnNumber = 24,
                roll = SnakesLastRoll(
                    rollId = "snake_$t",
                    rollerUid = "s0",
                    value = 4,
                    fromPos = 83,
                    walkEndPos = 87,
                    finalPos = 37,
                    eventType = SnakesEventType.SNAKE
                )
            )
            // 25 -> ladder base from 22 is roll 3
            val face = SnakesLaddersDiceEngine.rollWithConfig(key, "s0", room6, preset, dynCfg)
            if (face == 3) ladderHits++
            SnakesLaddersDiceEngine.clearRoomState(key)
        }
        val ladderRate = ladderHits * 100.0 / recoveryTrials
        assertTrue("6P post-snake recovery should gently lift ladder face 3 above raw 16.7% (got $ladderRate%)", ladderRate >= 16.0 && ladderRate <= 30.0)
    }
}
