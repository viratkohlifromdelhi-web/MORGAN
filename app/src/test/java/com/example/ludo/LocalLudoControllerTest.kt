package com.example.ludo

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LocalLudoControllerTest {

    @Test
    fun `solo 2P normalizes seat to Red or Yellow and starts on human seat`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val controller = LocalLudoController(
                scope = scope,
                enableSound = false,
                botDelayMs = 0L,
                random = Random(42)
            )
            controller.startMatch(
                config = LocalLudoConfig(
                    maxPlayers = 2,
                    humanSeat = 1, // Green is not in 2P seats [0, 2], should normalize to Yellow (2)
                    mode = LocalLudoMode.SOLO_VS_BOTS
                ),
                humanUid = "uid_aditya",
                username = "aditya",
                displayName = "Aditya",
                photoUrl = ""
            )

            assertTrue(controller.isActive.value)
            val board = controller.boardState.value
            assertEquals("SOLO", board.activeRoomCode)
            assertEquals(listOf(0, 2), board.activeSeats)
            assertEquals(2, board.playerByUid("uid_aditya")?.seat)
            assertEquals(2, board.game.turnSeat)
            assertEquals(LudoGamePhase.ROLL, board.game.phase)

            controller.stopMatch()
            assertFalse(controller.isActive.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `full sandbox lets player roll exact 1-6 dice and move tokens for any active seat`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val controller = LocalLudoController(
                scope = scope,
                enableSound = false,
                botDelayMs = 0L,
                random = Random(7)
            )
            controller.startMatch(
                config = LocalLudoConfig(
                    maxPlayers = 4,
                    humanSeat = 2,
                    mode = LocalLudoMode.FULL_SANDBOX
                ),
                humanUid = "uid_aditya",
                username = "aditya",
                displayName = "Aditya",
                photoUrl = ""
            )

            assertEquals("SANDBOX", controller.boardState.value.activeRoomCode)
            assertEquals(2, controller.boardState.value.game.turnSeat)

            // Roll 6 directly to unlock token 0 from base (-1 -> 0)
            controller.onRollDiceTapped(directDiceOverride = 6)
            assertEquals(LudoGamePhase.MOVE, controller.boardState.value.game.phase)
            assertEquals(6, controller.boardState.value.game.diceValue)

            controller.onTokenTapped(0)
            assertEquals(LudoEngine.START_STEP, controller.boardState.value.game.tokensForSeat(2)[0])
            // Rolled 6 -> extra turn stays on seat 2
            assertEquals(2, controller.boardState.value.game.turnSeat)
            assertEquals(LudoGamePhase.ROLL, controller.boardState.value.game.phase)

            // Roll 3 -> move token 0 from 0 to 3 -> advances turn to seat 3 (Blue)
            controller.onRollDiceTapped(directDiceOverride = 3)
            controller.onTokenTapped(0)
            assertEquals(3, controller.boardState.value.game.tokensForSeat(2)[0])
            assertEquals(3, controller.boardState.value.game.turnSeat)

            // Restart resets all tokens back to base
            controller.restartMatch()
            assertEquals(
                List(4) { LudoEngine.BASE_STEP },
                controller.boardState.value.game.tokensForSeat(2)
            )
            assertEquals(2, controller.boardState.value.game.turnSeat)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `smart bot prioritizes Home over Capture over Unlock over Safe Tile over Furthest`() {
        // Token 0 can reach Home (53 + 3 = 56)
        // Token 1 can capture opponent at global 10 (seat 0 step 7 + 3 = 10)
        val gameHomeVsCapture = LudoGameState(
            turnSeat = 0,
            phase = LudoGamePhase.MOVE,
            diceValue = 3,
            tokens = mapOf(
                0 to listOf(53, 7, 2, -1),
                1 to listOf(49, -1, -1, -1) // seat 1 offset 13 + 49 = 62 % 52 = 10
            )
        )
        assertEquals(0, LocalLudoController.chooseSmartBotToken(gameHomeVsCapture, seat = 0, dice = 3))

        // Token 1 can capture at global 10 vs Token 2 moving to safe star tile 8 (5 + 3 = 8)
        val gameCaptureVsSafe = LudoGameState(
            turnSeat = 0,
            phase = LudoGamePhase.MOVE,
            diceValue = 3,
            tokens = mapOf(
                0 to listOf(-1, 7, 5, 20),
                1 to listOf(49, -1, -1, -1)
            )
        )
        assertEquals(1, LocalLudoController.chooseSmartBotToken(gameCaptureVsSafe, seat = 0, dice = 3))

        // When seat 1 is shielded, bot skips capture and chooses safe tile (token 2 -> step 8 star) over furthest (token 3 -> 23)
        val chosenWhenShielded = LocalLudoController.chooseSmartBotToken(
            game = gameCaptureVsSafe,
            seat = 0,
            dice = 3,
            shieldedSeats = setOf(1)
        )
        assertNotNull(chosenWhenShielded)
        assertEquals(2, chosenWhenShielded)
    }
}
