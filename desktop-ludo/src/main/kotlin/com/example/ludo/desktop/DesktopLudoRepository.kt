package com.example.ludo.desktop

import com.example.ludo.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.*
import java.security.SecureRandom

/**
 * Cross-platform Firebase RTDB Ludo repository matching Android's `ludoRooms/{ROOM_CODE}` schema 1:1.
 * Every write mirrors both top-level `rules` and `meta/rules`, plus `phase` and `turnPhase`.
 */
class DesktopLudoRepository(
    private val firebase: FirebaseRestClient,
    private val sessionProvider: suspend () -> SavedDesktopSession,
    private val onSessionRefreshed: (SavedDesktopSession) -> Unit
) {
    private val random = SecureRandom()

    private suspend fun validToken(): String {
        val current = sessionProvider()
        if (System.currentTimeMillis() >= current.expiresAtMs - 30_000L && current.refreshToken.isNotBlank()) {
            val refreshed = firebase.refreshSession(current)
            onSessionRefreshed(refreshed)
            return refreshed.idToken
        }
        return current.idToken
    }

    private suspend fun <T> withFreshAuth(block: suspend (String) -> T): T {
        val token = validToken()
        return try {
            block(token)
        } catch (e: FirebaseApiException) {
            if (e.statusCode == 401) {
                val refreshed = firebase.refreshSession(sessionProvider())
                onSessionRefreshed(refreshed)
                block(refreshed.idToken)
            } else {
                throw e
            }
        }
    }

    fun observeRoom(roomCode: String): Flow<LudoRoomSnapshot?> {
        val clean = LudoEngine.normalizeRoomCode(roomCode)
        return firebase.observeRtdbPath("ludoRooms/$clean") { validToken() }
            .map { el ->
                val obj = el as? JsonObject ?: return@map null
                if (obj.isEmpty()) return@map null
                LudoRtdbCodec.decodeRoomSnapshot(obj, clean)
            }
    }

    fun observeRoomChat(roomCode: String): Flow<List<DesktopLudoChatMessage>> {
        val clean = LudoEngine.normalizeRoomCode(roomCode)
        return firebase.observeRtdbPath("ludoRooms/$clean/chat") { validToken() }
            .map { el ->
                val obj = el as? JsonObject ?: return@map emptyList()
                obj.entries.mapNotNull { (key, value) ->
                    val msgObj = value as? JsonObject ?: return@mapNotNull null
                    LudoRtdbCodec.decodeChatMessage(key, msgObj)
                }.sortedWith(compareBy<DesktopLudoChatMessage> { it.ts }.thenBy { it.id }).takeLast(60)
            }
    }

    suspend fun sendRoomChatMessage(
        roomCode: String,
        seat: Int,
        rawText: String,
        isQuickEmoji: Boolean = false,
        replyToSender: String = "",
        replyToPreview: String = ""
    ) {
        val cleanCode = LudoEngine.normalizeRoomCode(roomCode)
        val trimmed = rawText.trim()
        val isMedia = trimmed.startsWith("https://") || trimmed.startsWith("http://") || trimmed.startsWith("sticker://")
        val cleanText = trimmed.take(if (isMedia) 600 else 180)
        if (cleanText.isEmpty()) return
        val session = sessionProvider()
        val payload = buildJsonObject {
            put("senderUid", session.uid)
            put("senderName", session.displayName.ifBlank { session.username.ifBlank { LudoSeat.fromIndex(seat).label } })
            put("seat", seat)
            put("text", cleanText)
            put("isQuickEmoji", isQuickEmoji && !isMedia)
            put("type", if (isMedia) "sticker" else "text")
            if (isMedia) {
                put("stickerUrl", cleanText)
                put("mediaUrl", cleanText)
            }
            if (replyToSender.isNotBlank()) put("replyToSender", replyToSender.trim().take(36))
            if (replyToPreview.isNotBlank()) put("replyToPreview", replyToPreview.trim().take(80))
            put("ts", buildJsonObject { put(".sv", "timestamp") })
        }
        withFreshAuth { token ->
            firebase.rtdbPost("ludoRooms/$cleanCode/chat", token, payload)
        }
    }

    fun observeVoicePresence(channelId: String): Flow<List<DesktopVoiceParticipant>> {
        val sanitized = DesktopAgoraTokenBuilder.sanitizeChannelId(channelId)
        return firebase.observeRtdbPath("voicePresence/$sanitized") { validToken() }
            .map { el ->
                val obj = el as? JsonObject ?: return@map emptyList()
                obj.entries.mapNotNull { (key, value) ->
                    val pObj = value as? JsonObject ?: return@mapNotNull null
                    DesktopVoiceParticipant(
                        uid = pObj.str("uid").ifBlank { key },
                        displayName = pObj.str("displayName").ifBlank { "Player" },
                        agoraUid = pObj.int("agoraUid", DesktopAgoraTokenBuilder.toAgoraUid(key)),
                        joinedAt = pObj.long("joinedAt", 0L),
                        isCameraOn = pObj.bool("isCameraOn", false)
                    )
                }.sortedBy { it.joinedAt }
            }
    }

    fun observeVoiceControls(channelId: String): Flow<DesktopVoiceControls> {
        val sanitized = DesktopAgoraTokenBuilder.sanitizeChannelId(channelId)
        return firebase.observeRtdbPath("voiceControls/$sanitized") { validToken() }
            .map { el ->
                val obj = el as? JsonObject ?: return@map DesktopVoiceControls()
                val hostMuted = (obj["hostMuted"] as? JsonObject)?.entries
                    ?.filter { (it.value as? JsonPrimitive)?.booleanOrNull == true }
                    ?.map { it.key }
                    ?.toSet()
                    .orEmpty()
                DesktopVoiceControls(hostMutedUids = hostMuted)
            }
    }

    suspend fun publishVoicePresence(channelId: String, agoraUid: Int) {
        val session = sessionProvider()
        val sanitized = DesktopAgoraTokenBuilder.sanitizeChannelId(channelId)
        val payload = buildJsonObject {
            put("uid", session.uid)
            put("displayName", session.displayName.ifBlank { session.username.ifBlank { "Player" } })
            put("agoraUid", agoraUid)
            put("joinedAt", buildJsonObject { put(".sv", "timestamp") })
        }
        withFreshAuth { token ->
            firebase.rtdbPut("voicePresence/$sanitized/${session.uid}", token, payload)
        }
    }

    suspend fun clearVoicePresence(channelId: String) {
        val session = sessionProvider()
        val sanitized = DesktopAgoraTokenBuilder.sanitizeChannelId(channelId)
        runCatching {
            withFreshAuth { token ->
                firebase.rtdbDelete("voicePresence/$sanitized/${session.uid}", token)
            }
        }
    }

    suspend fun setHostGlobalMute(channelId: String, targetUid: String, muted: Boolean) {
        val sanitized = DesktopAgoraTokenBuilder.sanitizeChannelId(channelId)
        val cleanTarget = targetUid.trim()
        if (cleanTarget.isBlank()) return
        withFreshAuth { token ->
            if (muted) {
                firebase.rtdbPut("voiceControls/$sanitized/hostMuted/$cleanTarget", token, JsonPrimitive(true))
            } else {
                firebase.rtdbDelete("voiceControls/$sanitized/hostMuted/$cleanTarget", token)
            }
        }
    }

    suspend fun publishDjState(channelId: String, track: DesktopSharedTrack, isPlaying: Boolean) {
        val session = sessionProvider()
        val sanitized = DesktopAgoraTokenBuilder.sanitizeChannelId(channelId)
        val payload = buildJsonObject {
            put("trackId", track.id)
            put("title", track.title)
            put("artist", track.artist)
            put("streamUrl", track.audioUrl)
            put("sourceType", "VAULT")
            put("storageProvider", track.storageProvider)
            put("storagePath", track.storagePath)
            put("djUid", session.uid)
            put("djUsername", session.displayName.ifBlank { session.username.ifBlank { "DJ" } })
            put("isPlaying", isPlaying)
            put("isBuffering", false)
            put("volume", 65)
            put("durationMs", track.durationMs)
            put("positionMs", 0L)
            put("updatedAt", buildJsonObject { put(".sv", "timestamp") })
        }
        withFreshAuth { token ->
            firebase.rtdbPut("voiceDjState/$sanitized", token, payload)
        }
    }

    suspend fun createRoom(maxPlayers: Int, rules: LudoRulesConfig): LudoRoomSnapshot {
        val session = sessionProvider()
        val safeMax = maxPlayers.coerceIn(2, 6)
        val normalized = rules.normalized(safeMax)
        val roomCode = LudoEngine.generateRoomCode()
        val now = firebase.serverNowMs()
        val roomSeed = random.nextLong()
        val firstSeat = LudoEngine.seatOrderForMaxPlayers(safeMax).first()
        val player = LudoPlayer(
            uid = session.uid,
            username = session.username,
            displayName = session.displayName.ifBlank { session.username.ifBlank { "Player" } },
            photoUrl = session.photoUrl,
            seat = firstSeat,
            ready = true,
            online = true,
            isOnline = true,
            lastSeen = now,
            status = "ACTIVE",
            joinedAt = now
        )
        val meta = LudoRoomMeta(
            roomCode = roomCode,
            hostUid = session.uid,
            maxPlayers = safeMax,
            status = LudoRoomStatus.WAITING,
            createdAt = now,
            lastActivityAt = now,
            mode = normalized.legacyGameMode,
            turnOrder = listOf(session.uid),
            rules = normalized,
            roomSeed = roomSeed
        )
        val game = LudoGameState(
            seq = 1L,
            actionSeq = 1L,
            matchId = "m_${roomCode}_$now",
            turnSeat = firstSeat,
            currentTurnUid = session.uid,
            phase = LudoGamePhase.ROLL,
            turnStartedAt = now,
            turnExpiresAt = now + LudoEngine.TURN_DURATION_MS,
            turnDurationMs = LudoEngine.TURN_DURATION_MS,
            tokens = LudoGameState.initialTokenMap(listOf(firstSeat), normalized.legacyGameMode, normalized),
            roomSeed = roomSeed,
            hotTileGlobalIdx = -1,
            hotTileExpiresRound = 0
        )
        val payload = buildJsonObject {
            put("meta", LudoRtdbCodec.encodeMeta(meta))
            put("rules", LudoRtdbCodec.encodeRules(normalized))
            put("players", buildJsonObject {
                put(session.uid, LudoRtdbCodec.encodePlayer(player))
            })
            put("connected", buildJsonObject {
                put(session.uid, true)
            })
            put("game", LudoRtdbCodec.encodeGame(game))
        }
        withFreshAuth { token ->
            firebase.rtdbPut("ludoRooms/$roomCode", token, payload)
        }
        return LudoRoomSnapshot(
            meta = meta,
            players = mapOf(session.uid to player),
            game = game
        )
    }

    suspend fun joinRoom(rawCode: String): LudoRoomSnapshot {
        val code = LudoEngine.normalizeRoomCode(rawCode)
        if (!LudoEngine.isValidRoomCode(code)) {
            throw FirebaseApiException(400, "Enter a valid 4-digit room code.")
        }
        val session = sessionProvider()
        val snap = withFreshAuth { token ->
            val el = firebase.rtdbGet("ludoRooms/$code", token)
            val obj = el as? JsonObject ?: throw FirebaseApiException(404, "Room $code was not found.")
            LudoRtdbCodec.decodeRoomSnapshot(obj, code)
        }
        val existing = snap.players[session.uid]
        val now = firebase.serverNowMs()
        if (existing != null && !existing.isLeft) {
            updatePresence(code, true)
            return snap
        }
        if (snap.meta.status != LudoRoomStatus.WAITING) {
            throw FirebaseApiException(409, "Room $code is already ${snap.meta.status.wire}.")
        }
        val occupied = snap.players.values.filter { !it.isLeft }.map { it.seat }.toSet()
        val seat = LudoEngine.nextAvailableSeat(snap.meta.maxPlayers, occupied)
            ?: throw FirebaseApiException(409, "Room $code is full.")

        val player = LudoPlayer(
            uid = session.uid,
            username = session.username,
            displayName = session.displayName.ifBlank { session.username.ifBlank { "Player" } },
            photoUrl = session.photoUrl,
            seat = seat,
            ready = true,
            online = true,
            isOnline = true,
            lastSeen = now,
            status = "ACTIVE",
            joinedAt = now
        )
        val patch = buildJsonObject {
            put("players/${session.uid}", LudoRtdbCodec.encodePlayer(player))
            put("connected/${session.uid}", true)
            put("meta/lastActivityAt", now)
        }
        withFreshAuth { token ->
            firebase.rtdbPatch("ludoRooms/$code", token, patch)
        }
        return snap.copy(players = snap.players + (session.uid to player))
    }

    suspend fun startMatch(snap: LudoRoomSnapshot) {
        val activePlayers = normalizeLudoWaitingRoomPlayers(
            rawPlayers = snap.players.values,
            hostUid = snap.meta.hostUid,
            maxPlayers = snap.meta.maxPlayers
        )
        if (activePlayers.size < 2) {
            throw FirebaseApiException(400, "Need at least 2 players to start.")
        }
        val activeSeats = activePlayers.map { it.seat }.distinct().sorted()
        val rules = snap.meta.effectiveRules
        val startingSeat = LudoDiceRng.pickRandomStartingSeat(activeSeats, random)
        val startUid = activePlayers.firstOrNull { it.seat == startingSeat }?.uid.orEmpty()
        val now = firebase.serverNowMs()
        val newGame = LudoGameState(
            seq = maxOf(snap.game.seq, snap.game.actionSeq) + 1L,
            actionSeq = maxOf(snap.game.seq, snap.game.actionSeq) + 1L,
            matchId = "m_${snap.meta.roomCode}_$now",
            turnSeat = startingSeat,
            currentTurnUid = startUid,
            phase = LudoGamePhase.ROLL,
            turnStartedAt = now,
            turnExpiresAt = now + LudoEngine.TURN_DURATION_MS,
            turnDurationMs = LudoEngine.TURN_DURATION_MS,
            tokens = LudoGameState.initialTokenMap(activeSeats, rules.legacyGameMode, rules),
            roomSeed = if (snap.meta.roomSeed != 0L) snap.meta.roomSeed else random.nextLong(),
            hotTileGlobalIdx = -1,
            hotTileExpiresRound = 0
        )
        val patch = buildJsonObject {
            put("meta/status", LudoRoomStatus.PLAYING.wire)
            put("meta/lastActivityAt", now)
            put("meta/turnOrder", buildJsonArray { activePlayers.forEach { add(it.uid) } })
            put("meta/rules", LudoRtdbCodec.encodeRules(rules))
            put("rules", LudoRtdbCodec.encodeRules(rules))
            put("game", LudoRtdbCodec.encodeGame(newGame))
        }
        withFreshAuth { token ->
            firebase.rtdbPatch("ludoRooms/${snap.meta.roomCode}", token, patch)
        }
    }

    @Volatile
    private var lastSubmittedActionKey: String = ""

    private fun claimActionKey(key: String): Boolean {
        if (lastSubmittedActionKey == key) return false
        lastSubmittedActionKey = key
        return true
    }

    suspend fun rollDice(snap: LudoRoomSnapshot) {
        val session = sessionProvider()
        val me = snap.playerByUid(session.uid) ?: return
        if (snap.game.phase != LudoGamePhase.ROLL || snap.game.turnSeat != me.seat) return
        val actionKey = "${snap.meta.roomCode}:roll:${snap.game.seq}:${me.seat}"
        if (!claimActionKey(actionKey)) return
        val rules = snap.meta.effectiveRules
        val forcedBlock = if (snap.game.consecutiveSixes >= 2 && rules.tripleSixRule == TripleSixRule.BANNED) 6 else null
        val (rolled, nextRng) = LudoDiceRng.rollForRules(
            rngState = snap.game.rngState,
            key = me.uid,
            rules = rules,
            forcedBlockedFace = forcedBlock,
            random = random
        )
        val now = firebase.serverNowMs()
        val outcome = LudoEngine.applyRoll(
            game = snap.game.copy(rngState = nextRng),
            seat = me.seat,
            dice = rolled,
            activeSeats = snap.activeSeats,
            nowMs = now,
            isSixPlayer = snap.isSixPlayerBoard,
            rules = rules,
            excludedSeats = snap.leftSeats
        ) ?: run {
            lastSubmittedActionKey = ""
            return
        }

        val nextTurnUid = snap.playerBySeat(outcome.nextState.turnSeat)?.uid.orEmpty()
        val entry = LudoRollLogEntry(outcome.nextState.seq, me.seat, me.uid, rolled, now)
        val updated = outcome.nextState.copy(
            currentTurnUid = nextTurnUid,
            lastRoll = LudoLastRoll(
                rollId = outcome.nextState.seq,
                rollerUid = me.uid,
                value = rolled,
                timestamp = now,
                isTripleSixBurn = outcome.wasTripleSix
            ),
            rollHistory = (snap.game.rollHistory + entry).takeLast(LudoRollLogEntry.MAX_HISTORY_SIZE)
        )
        try {
            writeGame(snap.meta.roomCode, updated, now, LudoRoomStatus.PLAYING)
        } catch (e: Exception) {
            lastSubmittedActionKey = ""
            throw e
        }
    }

    suspend fun moveToken(snap: LudoRoomSnapshot, tokenIdx: Int): LudoEngine.MoveOutcome? {
        val session = sessionProvider()
        val me = snap.playerByUid(session.uid) ?: return null
        if (snap.game.phase != LudoGamePhase.MOVE || snap.game.turnSeat != me.seat) return null
        val actionKey = "${snap.meta.roomCode}:move:${snap.game.seq}:${me.seat}:$tokenIdx"
        if (!claimActionKey(actionKey)) return null
        val rules = snap.meta.effectiveRules
        val now = firebase.serverNowMs()
        val outcome = LudoEngine.applyMove(
            game = snap.game,
            seat = me.seat,
            tokenIdx = tokenIdx,
            activeSeats = snap.activeSeats,
            nowMs = now,
            tokensToWin = rules.tokensPerPlayer,
            isSixPlayer = snap.isSixPlayerBoard,
            excludedSeats = snap.leftSeats,
            rules = rules
        ) ?: run {
            lastSubmittedActionKey = ""
            return null
        }

        val victimUid = if (outcome.captured) snap.playerBySeat(outcome.nextState.lastAction.capturedSeat)?.uid else null
        val enriched = LudoEngine.enrichMoveOutcomeWithArenaTwists(
            preGame = snap.game,
            outcome = outcome,
            moverSeat = me.seat,
            moverUid = me.uid,
            victimUid = victimUid,
            activeSeats = snap.activeSeats,
            isSixPlayer = snap.isSixPlayerBoard,
            rules = rules
        )
        val winners = if (outcome.matchFinished) {
            enriched.finishOrder.mapNotNull { s -> snap.playerBySeat(s)?.uid }
        } else emptyList()
        val finalGame = enriched.copy(
            currentTurnUid = snap.playerBySeat(enriched.turnSeat)?.uid.orEmpty(),
            winners = winners
        )
        try {
            writeGame(
                roomCode = snap.meta.roomCode,
                game = finalGame,
                nowMs = now,
                status = if (outcome.matchFinished) LudoRoomStatus.FINISHED else LudoRoomStatus.PLAYING
            )
        } catch (e: Exception) {
            lastSubmittedActionKey = ""
            throw e
        }
        return outcome.copy(nextState = finalGame)
    }

    suspend fun skipNoMoves(snap: LudoRoomSnapshot) {
        val actionKey = "${snap.meta.roomCode}:skip:${snap.game.seq}:${snap.game.turnSeat}"
        if (!claimActionKey(actionKey)) return
        val now = firebase.serverNowMs()
        val next = LudoEngine.applySkipNoMoves(
            game = snap.game,
            activeSeats = snap.activeSeats,
            nowMs = now,
            isSixPlayer = snap.isSixPlayerBoard,
            rules = snap.meta.effectiveRules,
            excludedSeats = snap.leftSeats
        ) ?: run {
            lastSubmittedActionKey = ""
            return
        }
        val nextTurnUid = snap.playerBySeat(next.turnSeat)?.uid.orEmpty()
        try {
            writeGame(snap.meta.roomCode, next.copy(currentTurnUid = nextTurnUid), now, LudoRoomStatus.PLAYING)
        } catch (e: Exception) {
            lastSubmittedActionKey = ""
            throw e
        }
    }

    suspend fun sendReaction(roomCode: String, seat: Int, text: String) {
        val session = sessionProvider()
        val now = firebase.serverNowMs()
        val rx = buildJsonObject {
            put("id", "rx_${now}_${session.uid.take(6)}")
            put("seat", seat)
            put("senderUid", session.uid)
            put("text", text)
            put("ts", now)
        }
        withFreshAuth { token ->
            firebase.rtdbPut("ludoRooms/$roomCode/game/lastReaction", token, rx)
        }
    }

    suspend fun updatePresence(roomCode: String, online: Boolean) {
        val session = sessionProvider()
        val now = firebase.serverNowMs()
        val patch = buildJsonObject {
            put("players/${session.uid}/online", online)
            put("players/${session.uid}/isOnline", online)
            put("players/${session.uid}/lastSeen", now)
            put("connected/${session.uid}", if (online) JsonPrimitive(true) else JsonNull)
        }
        runCatching {
            withFreshAuth { token ->
                firebase.rtdbPatch("ludoRooms/$roomCode", token, patch)
            }
        }
    }

    suspend fun leaveRoom(roomCode: String) {
        val session = sessionProvider()
        val now = firebase.serverNowMs()
        val patch = buildJsonObject {
            put("players/${session.uid}/online", false)
            put("players/${session.uid}/isOnline", false)
            put("players/${session.uid}/status", "LEFT")
            put("players/${session.uid}/lastSeen", now)
            put("connected/${session.uid}", JsonNull)
            put("meta/lastActivityAt", now)
        }
        runCatching {
            withFreshAuth { token ->
                firebase.rtdbPatch("ludoRooms/$roomCode", token, patch)
            }
        }
    }

    private suspend fun writeGame(roomCode: String, game: LudoGameState, nowMs: Long, status: LudoRoomStatus) {
        val patch = buildJsonObject {
            put("meta/status", status.wire)
            put("meta/lastActivityAt", nowMs)
            put("game", LudoRtdbCodec.encodeGame(game))
        }
        withFreshAuth { token ->
            firebase.rtdbPatch("ludoRooms/$roomCode", token, patch)
        }
    }
}

/**
 * Exact 1:1 RTDB JSON codec matching Android's `LudoRepository.kt` wire format.
 * Exposed cleanly so JVM parity unit tests can round-trip payloads without network I/O.
 */
object LudoRtdbCodec {

    fun encodeRules(rules: LudoRulesConfig): JsonObject = buildJsonObject {
        put("mode", rules.mode.wire)
        if (rules.mode == LudoMode.ALPHA) {
            put("alphaSubtype", (rules.alphaSubtype ?: LudoAlphaSubtype.DYNAMIC_ARENA).wire)
        } else {
            put("alphaSubtype", JsonNull)
        }
        put("diceMode", rules.diceMode.wire)
        put("tokensPerPlayer", if (rules.tokensPerPlayer <= 2) 2 else 4)
        put("exitOnOneOrSix", rules.exitOnOneOrSix)
        put("bonusOnCapture", rules.bonusOnCapture)
        put("bonusOnHome", rules.bonusOnHome)
        put("tripleSixRule", rules.tripleSixRule.wire)
        put("safeBlocks", rules.safeBlocks.wire)
        put("finishMode", rules.finishMode.wire)
        put("teamMode2v2", rules.teamMode2v2)
        put("colorblindShapes", rules.colorblindShapes)
        put("ruleset", rules.ruleset.wire)
        put("instantStarterPiece", rules.instantStarterPiece)
        put("bountyCutEnabled", rules.bountyCutEnabled)
        put("momentumCardsEnabled", rules.momentumCardsEnabled)
        put("autoMoveSingleLegal", rules.autoMoveSingleLegal)
    }

    fun decodeRules(obj: JsonObject?, fallbackTokens: Int = 4): LudoRulesConfig {
        if (obj == null || obj.isEmpty()) {
            return LudoRulesConfig.CLASSIC.copy(tokensPerPlayer = if (fallbackTokens <= 2) 2 else 4)
        }
        val map = obj.entries.associate { (k, v) ->
            val raw: Any? = when (v) {
                is JsonNull -> null
                is JsonPrimitive -> when {
                    v.isString -> v.content
                    v.booleanOrNull != null -> v.boolean
                    v.longOrNull != null -> v.long
                    v.doubleOrNull != null -> v.double
                    else -> v.contentOrNull
                }
                else -> v.toString()
            }
            k to raw
        }
        return LudoRulesConfig.fromRtdbMap(map, fallbackTokens)
    }

    fun encodeMeta(meta: LudoRoomMeta): JsonObject = buildJsonObject {
        put("roomCode", meta.roomCode)
        put("hostUid", meta.hostUid)
        put("maxPlayers", meta.maxPlayers)
        put("status", meta.status.wire)
        put("createdAt", meta.createdAt)
        put("lastActivityAt", meta.lastActivityAt)
        put("mode", meta.mode.wire)
        put("boardTheme", meta.boardTheme)
        put("allowCustomDiceForAll", meta.allowCustomDiceForAll)
        put("turnOrder", buildJsonArray { meta.turnOrder.forEach { add(it) } })
        put("hasCustomSeatOrder", meta.hasCustomSeatOrder)
        put("firstTurnMode", meta.firstTurnMode)
        put("rules", encodeRules(meta.rules))
        put("roomSeed", meta.roomSeed)
    }

    fun encodePlayer(player: LudoPlayer): JsonObject = buildJsonObject {
        put("uid", player.uid)
        put("username", player.username)
        put("displayName", player.displayName)
        put("photoUrl", player.photoUrl)
        put("seat", player.seat)
        put("ready", player.ready)
        put("online", player.online)
        put("isOnline", player.isOnline)
        put("lastSeen", player.lastSeen)
        put("status", player.status)
        put("removedByHost", player.removedByHost)
        put("missedTurns", player.missedTurns)
        put("joinedAt", player.joinedAt)
    }

    fun encodeGame(game: LudoGameState): JsonObject = buildJsonObject {
        val canonicalSeq = maxOf(game.seq, game.actionSeq)
        put("seq", canonicalSeq)
        put("actionSeq", canonicalSeq)
        put("matchId", game.matchId)
        put("turnSeat", game.turnSeat)
        put("currentTurnUid", game.currentTurnUid)
        put("phase", game.phase.wire)
        put("turnPhase", game.phase.wire)
        put("diceValue", game.diceValue)
        put("consecutiveSixes", game.consecutiveSixes)
        put("turnStartedAt", game.turnStartedAt)
        put("turnExpiresAt", game.turnExpiresAt)
        put("turnDurationMs", game.turnDurationMs)
        put("tokens", buildJsonObject {
            game.tokens.forEach { (seat, steps) ->
                put(seat.toString(), buildJsonArray { steps.forEach { add(it) } })
            }
        })
        put("lastAction", buildJsonObject {
            put("seq", game.lastAction.seq)
            put("type", game.lastAction.type.wire)
            put("seat", game.lastAction.seat)
            put("tokenIdx", game.lastAction.tokenIdx)
            put("fromStep", game.lastAction.fromStep)
            put("toStep", game.lastAction.toStep)
            put("capturedSeat", game.lastAction.capturedSeat)
            put("capturedTokenIdx", game.lastAction.capturedTokenIdx)
            put("dice", game.lastAction.dice)
        })
        put("lastRoll", buildJsonObject {
            put("rollId", game.lastRoll.rollId)
            put("rollerUid", game.lastRoll.rollerUid)
            put("value", game.lastRoll.value)
            put("timestamp", game.lastRoll.timestamp)
            put("isTripleSixBurn", game.lastRoll.isTripleSixBurn)
            put("flavorTag", game.lastRoll.flavorTag)
        })
        put("rngState", buildJsonObject {
            put("bags", encodeIntListMap(game.rngState.bags))
            put("recentRolls", encodeIntListMap(game.rngState.recentRolls))
            put("rollsSinceSix", encodeIntMap(game.rngState.rollsSinceSix))
            put("totalMatchRolls", game.rngState.totalMatchRolls)
            put("playerRollCount", encodeIntMap(game.rngState.playerRollCount))
            put("rollsByUid", encodeIntMap(game.rngState.playerRollCount))
            put("sixCount", encodeIntMap(game.rngState.sixCount))
            put("sixCountByUid", encodeIntMap(game.rngState.sixCount))
            put("sharedPool", buildJsonArray { game.rngState.sharedPool.forEach { add(it) } })
        })
        put("finishOrder", buildJsonArray { game.finishOrder.forEach { add(it) } })
        put("winners", buildJsonArray { game.winners.forEach { add(it) } })
        put("captures", buildJsonObject { game.captures.forEach { (s, c) -> put(s.toString(), c) } })
        put("sixes", buildJsonObject { game.sixes.forEach { (s, c) -> put(s.toString(), c) } })
        put("rollHistory", buildJsonArray {
            game.rollHistory.takeLast(LudoRollLogEntry.MAX_HISTORY_SIZE).forEach { e ->
                add(buildJsonObject {
                    put("rollId", e.rollId)
                    put("seat", e.seat)
                    put("uid", e.uid)
                    put("value", e.value)
                    put("ts", e.ts)
                })
            }
        })
        put("roomSeed", game.roomSeed)
        put("roundNumber", game.roundNumber)
        put("momentum", encodeIntMap(game.momentum))
        put("readyCard", buildJsonObject { game.readyCard.forEach { (k, v) -> put(k, v) } })
        put("pendingTwinDice", buildJsonArray { game.pendingTwinDice.forEach { add(it) } })
        put("cutStreak", encodeIntMap(game.cutStreak))
        put("bountyCuts", encodeIntMap(game.bountyCuts))
        put("hotTileGlobalIdx", -1)
        put("hotTileExpiresRound", 0)
        put("dramaBanner", game.dramaBanner)
        put("dramaBannerSeq", game.dramaBannerSeq)
        put("usedCardThisTurn", game.usedCardThisTurn)
        put("nudgeAppliedThisTurn", game.nudgeAppliedThisTurn)
        put("twinDiceActive", game.twinDiceActive)
        game.lastReaction?.let { rx ->
            put("lastReaction", buildJsonObject {
                put("id", rx.id)
                put("seat", rx.seat)
                put("senderUid", rx.senderUid)
                put("text", rx.text)
                put("ts", rx.ts)
            })
        }
    }

    fun decodeRoomSnapshot(root: JsonObject, fallbackCode: String): LudoRoomSnapshot {
        val metaObj = root["meta"] as? JsonObject ?: JsonObject(emptyMap())
        val topRules = root["rules"] as? JsonObject
        val mode = LudoGameMode.fromWire(metaObj.str("mode", LudoGameMode.CLASSIC.wire))
        val rulesObj = topRules ?: (metaObj["rules"] as? JsonObject)
        val rules = decodeRules(rulesObj, fallbackTokens = mode.tokensToWin)

        val meta = LudoRoomMeta(
            roomCode = metaObj.str("roomCode", fallbackCode).ifBlank { fallbackCode }.uppercase(),
            hostUid = metaObj.str("hostUid"),
            maxPlayers = metaObj.int("maxPlayers", 4).coerceIn(2, 6),
            status = LudoRoomStatus.fromWire(metaObj.str("status", LudoRoomStatus.WAITING.wire)),
            createdAt = metaObj.long("createdAt", 0L),
            lastActivityAt = metaObj.long("lastActivityAt", 0L),
            allowCustomDiceForAll = metaObj.bool("allowCustomDiceForAll", false),
            mode = mode,
            boardTheme = metaObj.str("boardTheme", "ROYAL_CLASSIC"),
            turnOrder = (metaObj["turnOrder"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty(),
            hasCustomSeatOrder = metaObj.bool("hasCustomSeatOrder", false),
            firstTurnMode = metaObj.str("firstTurnMode", FirstTurnMode.RANDOM.wire),
            rules = rules,
            roomSeed = metaObj.long("roomSeed", 0L)
        )

        val playersObj = root["players"] as? JsonObject ?: JsonObject(emptyMap())
        val players = LinkedHashMap<String, LudoPlayer>()
        for ((key, value) in playersObj) {
            val pObj = value as? JsonObject ?: continue
            val uid = pObj.str("uid").ifBlank { key }
            val online = pObj.bool("online", false)
            val isOnline = if (pObj.containsKey("isOnline")) pObj.bool("isOnline", online) else online
            players[uid] = LudoPlayer(
                uid = uid,
                username = pObj.str("username"),
                displayName = pObj.str("displayName"),
                photoUrl = pObj.str("photoUrl"),
                seat = pObj.int("seat", 0).coerceIn(0, 5),
                ready = pObj.bool("ready", true),
                online = online || isOnline,
                isOnline = isOnline,
                lastSeen = pObj.long("lastSeen", 0L),
                status = pObj.str("status", "ACTIVE").ifBlank { "ACTIVE" },
                removedByHost = pObj.bool("removedByHost", false),
                missedTurns = pObj.int("missedTurns", 0),
                joinedAt = pObj.long("joinedAt", 0L)
            )
        }

        val gameObj = root["game"] as? JsonObject ?: JsonObject(emptyMap())
        val tokens = decodeTokens(gameObj["tokens"])
        val lastActionObj = gameObj["lastAction"] as? JsonObject ?: JsonObject(emptyMap())
        val lastRollObj = gameObj["lastRoll"] as? JsonObject ?: JsonObject(emptyMap())
        val rngObj = gameObj["rngState"] as? JsonObject ?: JsonObject(emptyMap())
        val rxObj = gameObj["lastReaction"] as? JsonObject

        val rawSeq = gameObj.long("seq", 0L)
        val rawActionSeq = gameObj.long("actionSeq", rawSeq)
        val phaseRaw = gameObj.str("phase").ifBlank { gameObj.str("turnPhase", LudoGamePhase.ROLL.wire) }

        val game = LudoGameState(
            seq = maxOf(rawSeq, rawActionSeq),
            actionSeq = maxOf(rawSeq, rawActionSeq),
            matchId = gameObj.str("matchId"),
            turnSeat = gameObj.int("turnSeat", 0).coerceIn(0, 5),
            currentTurnUid = gameObj.str("currentTurnUid"),
            phase = LudoGamePhase.fromWire(phaseRaw),
            diceValue = gameObj.int("diceValue", 0).coerceIn(0, 6),
            consecutiveSixes = gameObj.int("consecutiveSixes", 0).coerceIn(0, 3),
            turnStartedAt = gameObj.long("turnStartedAt", 0L),
            turnExpiresAt = gameObj.long("turnExpiresAt", 0L),
            turnDurationMs = gameObj.long("turnDurationMs", LudoEngine.TURN_DURATION_MS)
                .takeIf { it > 0L } ?: LudoEngine.TURN_DURATION_MS,
            tokens = tokens.ifEmpty { LudoGameState.defaultTokenMap(LudoEngine.seatOrderForMaxPlayers(meta.maxPlayers), rules.tokensPerPlayer) },
            lastAction = LudoLastAction(
                seq = lastActionObj.long("seq", 0L),
                type = LudoActionType.fromWire(lastActionObj.str("type", LudoActionType.NONE.wire)),
                seat = lastActionObj.int("seat", 0),
                tokenIdx = lastActionObj.int("tokenIdx", -1),
                fromStep = lastActionObj.int("fromStep", -1),
                toStep = lastActionObj.int("toStep", -1),
                capturedSeat = lastActionObj.int("capturedSeat", -1),
                capturedTokenIdx = lastActionObj.int("capturedTokenIdx", -1),
                dice = lastActionObj.int("dice", 0)
            ),
            lastRoll = LudoLastRoll(
                rollId = lastRollObj.long("rollId", 0L),
                rollerUid = lastRollObj.str("rollerUid"),
                value = lastRollObj.int("value", 0),
                timestamp = lastRollObj.long("timestamp", 0L),
                isTripleSixBurn = lastRollObj.bool("isTripleSixBurn", false),
                flavorTag = lastRollObj.str("flavorTag")
            ),
            rngState = LudoRngState(
                bags = decodeIntListMap(rngObj["bags"]),
                recentRolls = decodeIntListMap(rngObj["recentRolls"]),
                rollsSinceSix = decodeIntMap(rngObj["rollsSinceSix"]),
                totalMatchRolls = rngObj.int("totalMatchRolls", 0),
                playerRollCount = decodeIntMap(rngObj["playerRollCount"]).ifEmpty { decodeIntMap(rngObj["rollsByUid"]) },
                sixCount = decodeIntMap(rngObj["sixCount"]).ifEmpty { decodeIntMap(rngObj["sixCountByUid"]) },
                sharedPool = decodeIntList(rngObj["sharedPool"])
            ),
            finishOrder = decodeIntList(gameObj["finishOrder"]),
            winners = (gameObj["winners"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty(),
            captures = decodeSeatIntMap(gameObj["captures"]),
            sixes = decodeSeatIntMap(gameObj["sixes"]),
            lastReaction = rxObj?.let {
                val id = it.str("id")
                val text = it.str("text")
                if (id.isNotBlank() && text.isNotBlank()) {
                    LudoLastReaction(id, it.int("seat", 0), it.str("senderUid"), text, it.long("ts", 0L))
                } else null
            },
            rollHistory = (gameObj["rollHistory"] as? JsonArray)?.mapNotNull { el ->
                val e = el as? JsonObject ?: return@mapNotNull null
                val v = e.int("value", 0)
                if (v !in 1..6) null else LudoRollLogEntry(e.long("rollId"), e.int("seat"), e.str("uid"), v, e.long("ts"))
            }.orEmpty(),
            roomSeed = gameObj.long("roomSeed", meta.roomSeed),
            roundNumber = gameObj.int("roundNumber", 1).coerceAtLeast(1),
            momentum = decodeIntMap(gameObj["momentum"]),
            readyCard = (gameObj["readyCard"] as? JsonObject)?.entries?.associate { (k, v) ->
                k to (v as? JsonPrimitive)?.contentOrNull.orEmpty()
            }.orEmpty(),
            pendingTwinDice = decodeIntList(gameObj["pendingTwinDice"]),
            cutStreak = decodeIntMap(gameObj["cutStreak"]),
            bountyCuts = decodeIntMap(gameObj["bountyCuts"]),
            hotTileGlobalIdx = -1,
            hotTileExpiresRound = 0,
            dramaBanner = gameObj.str("dramaBanner"),
            dramaBannerSeq = gameObj.long("dramaBannerSeq", 0L),
            usedCardThisTurn = gameObj.bool("usedCardThisTurn", false),
            nudgeAppliedThisTurn = gameObj.bool("nudgeAppliedThisTurn", false),
            twinDiceActive = gameObj.bool("twinDiceActive", false)
        )
        return LudoRoomSnapshot(meta = meta, players = players, game = game)
    }

    private fun encodeIntMap(map: Map<String, Int>): JsonObject = buildJsonObject {
        map.forEach { (k, v) -> put(k, v) }
    }

    private fun encodeIntListMap(map: Map<String, List<Int>>): JsonObject = buildJsonObject {
        map.forEach { (k, list) -> put(k, buildJsonArray { list.forEach { add(it) } }) }
    }

    private fun decodeIntMap(el: JsonElement?): Map<String, Int> {
        val obj = el as? JsonObject ?: return emptyMap()
        return obj.entries.mapNotNull { (k, v) ->
            val n = (v as? JsonPrimitive)?.intOrNull ?: (v as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
            if (n != null) k to n else null
        }.toMap()
    }

    private fun decodeSeatIntMap(el: JsonElement?): Map<Int, Int> {
        val out = LinkedHashMap<Int, Int>()
        when (el) {
            is JsonObject -> el.forEach { (k, v) ->
                val seat = k.toIntOrNull() ?: return@forEach
                val n = (v as? JsonPrimitive)?.intOrNull ?: return@forEach
                out[seat] = n
            }
            is JsonArray -> el.forEachIndexed { idx, v ->
                val n = (v as? JsonPrimitive)?.intOrNull ?: return@forEachIndexed
                out[idx] = n
            }
            else -> Unit
        }
        return out
    }

    private fun decodeIntList(el: JsonElement?): List<Int> {
        val arr = el as? JsonArray ?: return emptyList()
        return arr.mapNotNull { (it as? JsonPrimitive)?.intOrNull ?: (it as? JsonPrimitive)?.contentOrNull?.toIntOrNull() }
    }

    private fun decodeIntListMap(el: JsonElement?): Map<String, List<Int>> {
        val obj = el as? JsonObject ?: return emptyMap()
        return obj.entries.associate { (k, v) -> k to decodeIntList(v) }
    }

    private fun decodeTokens(el: JsonElement?): Map<Int, List<Int>> {
        val out = LinkedHashMap<Int, List<Int>>()
        when (el) {
            is JsonObject -> el.forEach { (k, v) ->
                val seat = k.toIntOrNull() ?: return@forEach
                out[seat] = decodeIntList(v)
            }
            is JsonArray -> el.forEachIndexed { idx, v ->
                if (v is JsonArray) out[idx] = decodeIntList(v)
            }
            else -> Unit
        }
        return out
    }

    fun decodeChatMessage(id: String, obj: JsonObject): DesktopLudoChatMessage? {
        val stickerUrl = obj.str("stickerUrl")
        val mediaUrl = obj.str("mediaUrl").ifBlank { obj.str("imageUrl") }
        val text = obj.str("text").ifBlank { stickerUrl.ifBlank { mediaUrl } }
        if (text.isBlank()) return null
        val rawType = obj.str("type")
        val resolvedType = when {
            rawType.isNotBlank() -> rawType
            stickerUrl.isNotBlank() || mediaUrl.isNotBlank() ||
                text.startsWith("sticker://") || text.startsWith("http://") || text.startsWith("https://") -> "sticker"
            else -> "text"
        }
        return DesktopLudoChatMessage(
            id = id,
            senderUid = obj.str("senderUid"),
            senderName = obj.str("senderName"),
            seat = obj.int("seat", 0),
            text = text,
            isQuickEmoji = obj.bool("isQuickEmoji", false),
            type = resolvedType,
            stickerUrl = stickerUrl,
            mediaUrl = mediaUrl,
            replyToSender = obj.str("replyToSender"),
            replyToPreview = obj.str("replyToPreview"),
            ts = obj.long("ts", 0L)
        )
    }
}

data class DesktopLudoChatMessage(
    val id: String,
    val senderUid: String = "",
    val senderName: String = "",
    val seat: Int = 0,
    val text: String = "",
    val isQuickEmoji: Boolean = false,
    val type: String = "text",
    val stickerUrl: String = "",
    val mediaUrl: String = "",
    val replyToSender: String = "",
    val replyToPreview: String = "",
    val ts: Long = 0L
) {
    val isStickerOrMedia: Boolean
        get() = type == "sticker" || text.startsWith("https://") || text.startsWith("http://") || text.startsWith("sticker://")
}

data class DesktopVoiceParticipant(
    val uid: String,
    val displayName: String,
    val agoraUid: Int,
    val joinedAt: Long = 0L,
    val isCameraOn: Boolean = false
)

data class DesktopVoiceControls(
    val hostMutedUids: Set<String> = emptySet()
)

