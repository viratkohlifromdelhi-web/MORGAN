package com.example.games

import com.example.dots.DotsGridSize
import com.example.dots.DotsRulesEngine
import com.example.snakes.SnakesBoardPresets
import com.example.snakes.SnakesEventType
import com.example.snakes.SnakesGamePhase
import com.example.snakes.SnakesGameState
import com.example.snakes.SnakesMode
import com.example.snakes.SnakesPlayer
import com.example.snakes.SnakesRoom
import com.example.snakes.SnakesRoomMeta
import com.example.snakes.SnakesRoomStatus
import com.example.snakes.SnakesRulesEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameRulesAndWatchdogTest {

    @Test
    fun snakesStartAndBoardStepAndLadderRulesMatchSpecification() {
        val p1 = SnakesPlayer(uid = "p1", displayName = "A", seat = 0, isOnline = true)
        val p2 = SnakesPlayer(uid = "p2", displayName = "B", seat = 1, isOnline = true)
        val baseRoom = SnakesRoom(
            meta = SnakesRoomMeta(
                roomCode = "SNK1",
                hostUid = "p1",
                maxPlayers = 2,
                mode = SnakesMode.CLASSIC,
                ruleset = com.example.ludo.ArenaRuleset.PURE_CLASSIC,
                status = SnakesRoomStatus.PLAYING
            ),
            players = linkedMapOf(p1.uid to p1, p2.uid to p2),
            positions = linkedMapOf("p1" to 0, "p2" to 0),
            game = SnakesGameState(turnUid = "p1", phase = SnakesGamePhase.ROLLING, turnNumber = 0)
        )

        // At 0, rolling non-1 stays locked at 0 and passes turn
        val lockedRoll = SnakesRulesEngine.resolveRoll(baseRoom, "p1", 4, SnakesBoardPresets.classicMint, 1_000L)
        assertEquals(0, lockedRoll.lastRoll.finalPos)
        assertEquals(SnakesEventType.LOCKED_NEED_ONE, lockedRoll.lastRoll.eventType)
        assertEquals("p2", lockedRoll.nextTurnUid)

        // At 0, rolling 1 unlocks onto Sq 1 and grants bonus roll
        val unlockRoll = SnakesRulesEngine.resolveRoll(baseRoom, "p1", 1, SnakesBoardPresets.classicMint, 1_000L)
        assertEquals(1, unlockRoll.lastRoll.walkEndPos)
        assertEquals(1, unlockRoll.lastRoll.finalPos)
        assertEquals("p1", unlockRoll.nextTurnUid)
        assertTrue(unlockRoll.grantedExtraTurn)

        // Landing on ladder base (25 + 3 = 28 -> ladder 28 to 51)
        val ladderRoom = baseRoom.copy(positions = linkedMapOf("p1" to 25, "p2" to 10))
        val ladderRoll = SnakesRulesEngine.resolveRoll(ladderRoom, "p1", 3, SnakesBoardPresets.classicMint, 2_000L)
        assertEquals(28, ladderRoll.lastRoll.walkEndPos)
        assertEquals(51, ladderRoll.lastRoll.finalPos)
        assertEquals(SnakesEventType.LADDER, ladderRoll.lastRoll.eventType)

        // Landing on snake head (96 + 2 = 98 -> snake 98 to 77)
        val snakeRoom = baseRoom.copy(positions = linkedMapOf("p1" to 96, "p2" to 10))
        val snakeRoll = SnakesRulesEngine.resolveRoll(snakeRoom, "p1", 2, SnakesBoardPresets.classicMint, 3_000L)
        assertEquals(98, snakeRoll.lastRoll.walkEndPos)
        assertEquals(77, snakeRoll.lastRoll.finalPos)
        assertEquals(SnakesEventType.SNAKE, snakeRoll.lastRoll.eventType)
    }

    @Test
    fun dotsCompletesSingleAndDoubleBoxesAndSmartAutoEdgeCompletesFourthSide() {
        val grid = DotsGridSize.QUICK_4X4
        assertTrue(DotsRulesEngine.isValidEdgeKey("h_0_0", grid))
        assertTrue(DotsRulesEngine.isValidEdgeKey("v_3_4", grid))
        assertFalse(DotsRulesEngine.isValidEdgeKey("h_5_0", grid))
        assertFalse(DotsRulesEngine.isValidEdgeKey("v_4_0", grid))

        // Shared middle vertical edge v_0_1 completes both b_0_0 and b_0_1 when other 6 sides exist
        val edgesBeforeDouble = mapOf(
            "h_0_0" to "p1", "h_1_0" to "p2", "v_0_0" to "p1",
            "h_0_1" to "p2", "h_1_1" to "p1", "v_0_2" to "p2"
        )
        val picked = DotsRulesEngine.pickSmartAutoEdge(edgesBeforeDouble, emptyMap(), grid)
        assertEquals("v_0_1", picked)

        val edgesAfterDouble = edgesBeforeDouble + ("v_0_1" to "p1")
        val claimed = DotsRulesEngine.findCompletedBoxesForEdge("v_0_1", edgesAfterDouble, emptyMap(), grid)
        assertEquals(listOf("b_0_0", "b_0_1"), claimed)
    }
}
