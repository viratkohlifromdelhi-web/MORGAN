package com.example.ludo

import com.example.ludo.desktop.FirebaseRestClient
import com.example.ludo.desktop.LudoRtdbCodec
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom
import kotlin.math.abs

class DesktopLudoParityTest {

    @Test
    fun classicalModeIsDefaultAndDisablesAllTwists() {
        val def = LudoRulesConfig()
        assertEquals(LudoMode.CLASSICAL, def.mode)
        assertNull(def.alphaSubtype)
        assertEquals(ArenaRuleset.PURE_CLASSIC, def.ruleset)
        assertFalse(def.isTwinsEnabled)
        assertFalse(def.instantStarterPiece)
        assertFalse(def.bountyCutEnabled)
        assertFalse(def.momentumCardsEnabled)
        assertFalse(def.hotTilesEnabled)
        assertEquals("Classical", def.modeBadgeText)
    }

    @Test
    fun twinsRestrictedStrictlyToAlphaTwinsSubtype() {
        assertFalse(LudoRulesConfig.CLASSIC.isTwinsEnabled)
        assertFalse(LudoRulesConfig.DYNAMIC_ARENA.isTwinsEnabled)
        assertFalse(LudoRulesConfig.FAST_BLITZ.isTwinsEnabled)
        assertFalse(LudoRulesConfig.CHAOS_PARTY.isTwinsEnabled)
        assertFalse(LudoRulesConfig.TEAM_2V2.isTwinsEnabled)
        assertTrue(LudoRulesConfig.TWINS.isTwinsEnabled)
        assertEquals("Alpha · Twins", LudoRulesConfig.TWINS.modeBadgeText)
    }

    @Test
    fun legacyRtdbPayloadIgnoresDeprecatedKeysAndDefaultsToClassical() {
        val legacy = buildJsonObject {
            put("diceMode", "BALANCED_SHOE")
            put("tokensPerPlayer", 4)
            put("hotTilesEnabled", true)
            put("fairness", true)
            put("diceFairness", "SUPER")
            put("twinsEnabled", true)
            put("twoTapMoveConfirm", true)
        }
        val decoded = LudoRtdbCodec.decodeRules(legacy)
        assertEquals(LudoMode.CLASSICAL, decoded.mode)
        assertNull(decoded.alphaSubtype)
        assertFalse(decoded.isTwinsEnabled)
        assertFalse(decoded.hotTilesEnabled)
        assertFalse(decoded.momentumCardsEnabled)
    }

    @Test
    fun boardGeometryShortenedYardAndInverseRoundTripAcrossAllRotations() {
        assertEquals(5.70f, LudoBoardGeometry.YARD_UNITS, 0.001f)
        assertEquals(3.60f, LudoBoardGeometry.TRACK_SPAN_UNITS, 0.001f)
        assertEquals(0.38f, LudoBoardGeometry.YARD_RATIO, 0.001f)
        assertEquals(0.24f, LudoBoardGeometry.TRACK_RATIO, 0.001f)
        assertTrue(LudoEngine.isOuterLoopGeometryValid())

        val boardSize = 600f
        for (rot in 0..3) {
            for (coord in LudoEngine.OUTER_LOOP) {
                val (sx, sy) = LudoBoardGeometry.logicalPointToScreen(
                    coord.col + 0.5f,
                    coord.row + 0.5f,
                    boardSize,
                    rot
                )
                val (colBack, rowBack) = LudoBoardGeometry.screenToBoardTile(sx, sy, boardSize, rot)
                assertEquals("rot=$rot expected col=${coord.col}", coord.col, colBack)
                assertEquals("rot=$rot expected row=${coord.row}", coord.row, rowBack)
            }
        }
    }

    @Test
    fun eighteenDieShoeAndAntiTripleSixInvariant() {
        val rng = SecureRandom(ByteArray(8) { it.toByte() })
        val shoe = LudoDiceRng.createShuffledShoe(rng)
        assertEquals(18, shoe.size)
        for (face in 1..6) {
            assertEquals(3, shoe.count { it == face })
        }

        var bag = PlayerDiceBag()
        var sixStreak = 0
        repeat(200) {
            val forced = if (sixStreak >= 2) 6 else null
            val (rolled, next) = LudoDiceRng.drawNextRoll(bag, forcedBlockedFace = forced, random = rng)
            assertTrue(rolled in 1..6)
            if (sixStreak >= 2) assertTrue("Triple six must be blocked", rolled != 6)
            sixStreak = if (rolled == 6) sixStreak + 1 else 0
            bag = next
        }
    }

    @Test
    fun turnDurationIsSixtySecondsAndTimerClampsMonotonically() {
        assertEquals(60_000L, LudoEngine.TURN_DURATION_MS)
        assertEquals(60_000L, turnDurationMsForPlayers(2))
        assertEquals(60_000L, turnDurationMsForPlayers(4))
        assertEquals(60_000L, turnDurationMsForPlayers(6))

        val anchor = LudoTurnTimerAnchor("k1", 10_000L, 60_000L, 60_000L)
        assertEquals(1f, anchor.progressAt(10_000L), 0.001f)
        assertEquals(60, anchor.wholeSecondsAt(10_000L))
        assertEquals(0.5f, anchor.progressAt(40_000L), 0.001f)
        assertEquals(30, anchor.wholeSecondsAt(40_000L))
        assertEquals(0f, anchor.progressAt(80_000L), 0.001f)
        assertEquals(0.4f, LudoTurnTimerMath.clampMonotonicProgress(0.5f, 0.4f), 0.001f)
        assertEquals(20, LudoTurnTimerMath.clampMonotonicSeconds(25, 20, 60))
    }

    @Test
    fun waitingRoomSlotsAlwaysHostFirstAndFixedSize() {
        val players = listOf(
            LudoPlayer(uid = "p2", displayName = "Bob", seat = 1, joinedAt = 100L),
            LudoPlayer(uid = "host", displayName = "Alice", seat = 2, joinedAt = 300L),
            LudoPlayer(uid = "p3", displayName = "Cara", seat = 0, joinedAt = 200L)
        )
        val slots = buildLudoWaitingRoomSlots(players, hostUid = "host", currentUserId = "p2", maxPlayers = 6)
        assertEquals(6, slots.size)
        val first = slots[0] as LudoWaitingSlot.Filled
        assertEquals("host", first.uid)
        assertTrue(first.isHost)
        assertEquals("p2", (slots[1] as LudoWaitingSlot.Filled).uid)
        assertEquals("p3", (slots[2] as LudoWaitingSlot.Filled).uid)
        assertTrue(slots[3] is LudoWaitingSlot.Empty)
        assertTrue(slots[5] is LudoWaitingSlot.Empty)
    }

    @Test
    fun rtdbCodecRoundTripsSnapshotAndIgnoresLegacyHotTile() {
        val originalRules = LudoRulesConfig.alphaWithSubtype(LudoAlphaSubtype.TWINS, maxPlayers = 4)
        val originalMeta = LudoRoomMeta(
            roomCode = "4821",
            hostUid = "u1",
            maxPlayers = 4,
            status = LudoRoomStatus.PLAYING,
            mode = LudoGameMode.CLASSIC,
            rules = originalRules,
            roomSeed = 123456L
        )
        val originalGame = LudoGameState(
            seq = 12L,
            actionSeq = 12L,
            matchId = "m_4821",
            turnSeat = 2,
            currentTurnUid = "u2",
            phase = LudoGamePhase.MOVE,
            diceValue = 4,
            turnDurationMs = 60_000L,
            tokens = mapOf(0 to listOf(0, -1, -1, -1), 2 to listOf(5, 10, -1, -1)),
            hotTileGlobalIdx = 14
        )
        val jsonRoom = buildJsonObject {
            put("meta", LudoRtdbCodec.encodeMeta(originalMeta))
            put("rules", LudoRtdbCodec.encodeRules(originalRules))
            put("players", buildJsonObject {
                put("u1", LudoRtdbCodec.encodePlayer(LudoPlayer(uid = "u1", displayName = "Alice", seat = 0)))
                put("u2", LudoRtdbCodec.encodePlayer(LudoPlayer(uid = "u2", displayName = "Bob", seat = 2)))
            })
            put("game", LudoRtdbCodec.encodeGame(originalGame))
        }
        val decoded = LudoRtdbCodec.decodeRoomSnapshot(jsonRoom, "4821")
        assertEquals("4821", decoded.meta.roomCode)
        assertEquals(LudoMode.ALPHA, decoded.meta.rules.mode)
        assertEquals(LudoAlphaSubtype.TWINS, decoded.meta.rules.alphaSubtype)
        assertTrue(decoded.meta.rules.isTwinsEnabled)
        assertEquals(-1, decoded.game.hotTileGlobalIdx)
        assertEquals(4, decoded.game.diceValue)
        assertEquals(LudoGamePhase.MOVE, decoded.game.phase)
        assertEquals(listOf(5, 10, -1, -1), decoded.game.tokens[2])
    }

    @Test
    fun ssePatchAndPutEventsMergeCorrectly() {
        val initial = buildJsonObject {
            put("meta", buildJsonObject { put("status", "waiting") })
            put("game", buildJsonObject { put("diceValue", 0); put("turnSeat", 0) })
        }
        val patched = FirebaseRestClient.applySseEvent(
            initial,
            "patch",
            "/game",
            buildJsonObject { put("diceValue", 6) }
        ) as JsonObject
        val game = patched["game"] as JsonObject
        assertEquals(6, (game["diceValue"] as JsonPrimitive).content.toInt())
        assertEquals(0, (game["turnSeat"] as JsonPrimitive).content.toInt())

        val putRemoved = FirebaseRestClient.applySseEvent(
            patched,
            "put",
            "/game/diceValue",
            kotlinx.serialization.json.JsonNull
        ) as JsonObject
        val gameAfter = putRemoved["game"] as JsonObject
        assertNull(gameAfter["diceValue"])
    }

    @Test
    fun localControllerStartsAndPlaysTurnCleanly() {
        val ctrl = LocalLudoGameController()
        val snap = ctrl.startOfflineMatch(4, LudoRulesConfig.CLASSIC, "Tester")
        assertNotNull(snap)
        assertEquals(4, snap.players.size)
        assertEquals(LudoGamePhase.ROLL, snap.game.phase)
        val rolled = ctrl.rollDice()
        assertNotNull(rolled)
        assertTrue(abs(rolled!!.nextState.diceValue) in 1..6)
    }

    @Test
    fun passAndPlayMatchesAllSeatsHumanAndNoBots() {
        val ctrl = LocalLudoGameController()
        val snap = ctrl.startOfflineMatch(6, LudoRulesConfig.CLASSIC, "Host", passAndPlay = true)
        assertEquals(6, snap.players.size)
        assertTrue(snap.players.keys.none { it.startsWith("bot_") })
        assertFalse(ctrl.isBotTurn())
        val expectedUid = snap.playerBySeat(snap.game.turnSeat)?.uid
        assertEquals(expectedUid, ctrl.activeHumanUid())
    }

    @Test
    fun requestTimeoutIsAtLeastFifteenSeconds() {
        assertTrue(FirebaseRestClient.REQUEST_TIMEOUT.seconds >= 15L)
    }

    @Test
    fun timerRespectsServerClockOffset() {
        val serverNow = 100_000L
        val turnStarted = 80_000L
        val turnExpires = 140_000L
        val rem = LudoTurnTimerMath.computeAuthoritativeRemainingMs(
            turnExpiresAt = turnExpires,
            turnStartedAt = turnStarted,
            turnDurationMs = LudoEngine.TURN_DURATION_MS,
            serverNowMs = serverNow
        )
        assertEquals(40_000L, rem)
        val anchor = LudoTurnTimerAnchor("k_srv", 1_000L, rem, LudoEngine.TURN_DURATION_MS)
        assertEquals(40, anchor.wholeSecondsAt(1_000L))
        assertEquals(39, anchor.wholeSecondsAt(2_000L))
    }
}
