package com.example.history

import android.util.Log
import com.example.chess.ChessRoom
import com.example.chess.ChessRoomStatus
import com.example.dots.DotsRoom
import com.example.dots.DotsRoomStatus
import com.example.ludo.LudoActionType
import com.example.ludo.LudoGamePhase
import com.example.ludo.LudoPlayer
import com.example.ludo.LudoRoomMeta
import com.example.ludo.LudoRoomStatus
import com.example.ludo.LudoGameState
import com.example.ludo.LudoSeat
import com.example.snakes.SnakesEventType
import com.example.snakes.SnakesRoom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Lightweight bridge that records per-turn telemetry from each game screen into
 * [MatchTelemetryTracker] and flushes completed matches once to Firestore via
 * [MatchHistoryRepository.saveMatchOnce].
 */
object MatchHistoryRecorder {
    private const val TAG = "MatchHistoryRecorder"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun observeLudoRoll(
        roomKey: String,
        game: LudoGameState,
        players: Map<String, LudoPlayer>
    ) {
        val roll = game.lastRoll
        if (roll.value !in 1..6 || roll.rollId <= 0L) return
        val roller = players[roll.rollerUid]
        val actorName = roller?.displayName?.ifBlank { roller.username } ?: "Player"
        MatchTelemetryTracker.startSession(roomKey)
        MatchTelemetryTracker.recordEvent(
            roomId = roomKey,
            actorUid = roll.rollerUid,
            actorName = actorName,
            type = if (roll.isTripleSixBurn) "TRIPLE_SIX" else "ROLL",
            summary = if (roll.isTripleSixBurn) {
                "$actorName burned triple sixes!"
            } else {
                "$actorName rolled ${roll.value}"
            },
            isKeyMoment = roll.value == 6 || roll.isTripleSixBurn,
            diceValue = roll.value
        )
    }

    fun observeLudoAction(
        roomKey: String,
        game: LudoGameState,
        players: Map<String, LudoPlayer>
    ) {
        val action = game.lastAction
        if (action.seq <= 0L || action.type == LudoActionType.NONE) return
        val actor = players.values.firstOrNull { it.seat == action.seat }
        val actorUid = actor?.uid.orEmpty()
        val actorName = actor?.displayName?.ifBlank { actor.username } ?: "Seat ${action.seat + 1}"
        val eventType = when {
            action.type == LudoActionType.CAPTURE -> "CAPTURE"
            action.type == LudoActionType.TRIPLE_SIX -> "TRIPLE_SIX"
            action.type == LudoActionType.SKIP -> "SKIP"
            action.toStep >= 56 -> "HOME_FINISH"
            action.fromStep < 0 && action.toStep >= 0 -> "RELEASE"
            else -> "MOVE"
        }
        val isKey = eventType in setOf("CAPTURE", "HOME_FINISH", "RELEASE", "TRIPLE_SIX")
        val summary = when (eventType) {
            "CAPTURE" -> "$actorName captured a token!"
            "TRIPLE_SIX" -> "$actorName hit triple-six penalty!"
            "SKIP" -> "$actorName skipped turn"
            "HOME_FINISH" -> "$actorName brought a token home!"
            "RELEASE" -> "$actorName released a token from yard"
            else -> "$actorName moved token #${action.tokenIdx + 1}"
        }
        MatchTelemetryTracker.startSession(roomKey)
        MatchTelemetryTracker.recordEvent(
            roomId = roomKey,
            actorUid = actorUid,
            actorName = actorName,
            type = eventType,
            summary = summary,
            isKeyMoment = isKey,
            fromPos = action.fromStep,
            toPos = action.toStep
        )
    }

    fun saveLudoFinishIfReady(
        roomKey: String,
        meta: LudoRoomMeta?,
        game: LudoGameState,
        players: Map<String, LudoPlayer>,
        isSoloMode: Boolean,
        savedByUid: String
    ) {
        if (meta?.status != LudoRoomStatus.FINISHED && game.phase != LudoGamePhase.FINISHED) return
        val arenaSnap = MatchTelemetryTracker.snapshotArenaStats(roomKey)
        val consumed = MatchTelemetryTracker.consumeAndMarkSaved(roomKey)
            ?: (MatchTelemetryTracker.getStartedAtMs(roomKey) to MatchTelemetryTracker.snapshotEvents(roomKey))
        val (startedAt, events) = consumed
        val nowMs = System.currentTimeMillis()
        val safeStarted = meta?.createdAt?.takeIf { it > 0L } ?: startedAt.coerceAtMost(nowMs)
        val winnerSeat = game.finishOrder.firstOrNull() ?: -1
        val winnerPlayer = players.values.firstOrNull { it.seat == winnerSeat }
            ?: game.winners.firstOrNull()?.let { players[it] }
        val rulesetWire = meta?.effectiveRules?.ruleset?.wire ?: arenaSnap.ruleset
        val mergedCuts = if (game.matchStats.cutsMade.isNotEmpty()) {
            game.matchStats.cutsMade
        } else {
            val fromSeat = LinkedHashMap<String, Int>()
            players.values.forEach { p ->
                val c = game.captures[p.seat] ?: 0
                if (c > 0) fromSeat[p.uid] = c
            }
            if (fromSeat.isNotEmpty()) fromSeat else arenaSnap.cutsMade
        }
        val mergedBounty = game.bountyCuts.ifEmpty { game.matchStats.bountyCuts }.ifEmpty { arenaSnap.bountyCuts }
        val mergedPowers = game.powersUsed.ifEmpty { game.matchStats.powersUsed }.ifEmpty { arenaSnap.powersUsed }
        val mergedComeback = game.biggestComebackTiles
            .ifEmpty { game.matchStats.biggestComebackTiles }
            .ifEmpty { arenaSnap.biggestComebackTiles }

        val entries = players.values.sortedBy { it.seat }.mapIndexed { _, p ->
            val rankIdx = game.finishOrder.indexOf(p.seat)
            val rank = if (rankIdx >= 0) rankIdx + 1 else game.finishOrder.size + 1
            val seatEnum = LudoSeat.fromIndex(p.seat)
            val hex = "#%06X".format(0xFFFFFF and seatEnum.color.hashCode())
            MatchPlayerEntry(
                uid = p.uid,
                displayName = p.displayName.ifBlank { p.username },
                username = p.username,
                photoUrl = p.photoUrl,
                seat = p.seat,
                colorHex = hex,
                rank = rank,
                score = (game.captures[p.seat] ?: 0),
                isBot = p.uid.startsWith("bot_") || p.uid.startsWith("local_"),
                isWinner = p.uid == winnerPlayer?.uid
            )
        }
        val mode = if (isSoloMode || meta?.roomCode.isNullOrBlank()) MatchMode.SOLO else MatchMode.ONLINE
        val record = MatchAnalyzer.analyzeLudo(
            roomId = roomKey,
            roomCode = meta?.roomCode.orEmpty().ifBlank { "SOLO" },
            mode = mode,
            startedAtMs = safeStarted,
            endedAtMs = nowMs,
            players = entries,
            winnerUid = winnerPlayer?.uid.orEmpty(),
            resultReason = "Finished",
            events = events,
            configLabel = "${meta?.maxPlayers ?: players.size}P ${meta?.effectiveRules?.ruleset?.shortLabel ?: meta?.mode?.name ?: "ARENA"}",
            savedByUid = savedByUid,
            ruleset = rulesetWire,
            cutsMadeOverride = mergedCuts,
            bountyCutsByUid = mergedBounty,
            powersUsedByUid = mergedPowers,
            biggestComebackByUid = mergedComeback
        )
        scope.launch {
            MatchHistoryRepository.saveMatchOnce(record, events)
                .onFailure { Log.w(TAG, "Ludo history save skipped: ${it.message}") }
        }
    }

    fun observeSnakesRoll(room: SnakesRoom) {
        val roll = room.game.lastRoll ?: return
        if (roll.value !in 1..6 || roll.rollId.isBlank()) return
        val roomKey = "snakes_${room.meta.roomCode.ifBlank { "solo" }}"
        val p = room.players[roll.rollerUid]
        val actorName = p?.bestName ?: "Player"
        val targetSquare = room.meta.gameMode.targetSquare
        val evType = when {
            roll.finalPos >= targetSquare -> "WIN"
            roll.eventType == SnakesEventType.LADDER -> "LADDER"
            roll.eventType == SnakesEventType.SNAKE -> "SNAKE"
            roll.eventType == SnakesEventType.SHIELD_BLOCK -> "SHIELD_BLOCK"
            roll.eventType == SnakesEventType.OVERSHOOT -> "OVERSHOOT"
            roll.eventType == SnakesEventType.BOUNCE -> "BOUNCE"
            roll.eventType == SnakesEventType.TRIPLE_SIX -> "TRIPLE_SIX"
            roll.eventType == SnakesEventType.TRIPLE_ONE -> "TRIPLE_ONE"
            roll.eventType == SnakesEventType.BUMP -> "BUMP"
            roll.eventType == SnakesEventType.SPRINT_3 -> "SPRINT_3"
            roll.eventType == SnakesEventType.EXTRA_ROLL -> "EXTRA_ROLL"
            roll.eventType == SnakesEventType.WILDCARD -> "WILDCARD"
            else -> "ROLL"
        }
        val isKey = evType in setOf("LADDER", "SNAKE", "SHIELD_BLOCK", "OVERSHOOT", "BOUNCE", "WIN", "BUMP", "TRIPLE_SIX", "TRIPLE_ONE", "WILDCARD")
        val summary = when (evType) {
            "LADDER" -> "$actorName climbed ladder ${roll.walkEndPos} → ${roll.finalPos}"
            "SNAKE" -> "$actorName bitten by snake ${roll.walkEndPos} → ${roll.finalPos}"
            "SHIELD_BLOCK" -> "$actorName blocked a snake at Sq ${roll.walkEndPos}!"
            "OVERSHOOT" -> "$actorName overshot $targetSquare (rolled ${roll.value})"
            "BOUNCE" -> "$actorName bounced back to Sq ${roll.finalPos}"
            "WIN" -> "$actorName reached $targetSquare!"
            "BUMP" -> "$actorName bumped an opponent!"
            "WILDCARD" -> "$actorName spun a Wildcard!"
            else -> "$actorName rolled ${roll.value} (${roll.fromPos} → ${roll.finalPos})"
        }
        MatchTelemetryTracker.startSession(roomKey, room.meta.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis())
        MatchTelemetryTracker.setRuleset(roomKey, room.meta.ruleset.wire)
        if (roll.eventType == SnakesEventType.SHIELD_BLOCK) {
            MatchTelemetryTracker.recordSnakeBlocked(roomKey, roll.rollerUid)
        }
        MatchTelemetryTracker.recordEvent(
            roomId = roomKey,
            actorUid = roll.rollerUid,
            actorName = actorName,
            type = evType,
            summary = summary,
            isKeyMoment = isKey,
            diceValue = roll.value,
            fromPos = roll.walkEndPos,
            toPos = roll.finalPos
        )
    }

    fun saveSnakesFinish(
        room: SnakesRoom,
        isSoloMode: Boolean,
        savedByUid: String
    ) {
        val roomKey = "snakes_${room.meta.roomCode.ifBlank { "solo" }}"
        val arenaSnap = MatchTelemetryTracker.snapshotArenaStats(roomKey)
        val consumed = MatchTelemetryTracker.consumeAndMarkSaved(roomKey)
            ?: (MatchTelemetryTracker.getStartedAtMs(roomKey) to MatchTelemetryTracker.snapshotEvents(roomKey))
        val (_, events) = consumed
        val nowMs = System.currentTimeMillis()
        val startedAt = room.meta.createdAt.takeIf { it > 0L } ?: nowMs
        val winnerUid = room.game.winnerUid.ifBlank { room.game.finishOrder.firstOrNull().orEmpty() }
        val targetSq = room.meta.gameMode.targetSquare
        val entries = room.players.values.sortedBy { it.seat }.map { p ->
            val rankIdx = room.game.finishOrder.indexOf(p.uid)
            val rank = if (rankIdx >= 0) rankIdx + 1 else if (p.uid == winnerUid) 1 else room.players.size
            MatchPlayerEntry(
                uid = p.uid,
                displayName = p.bestName,
                username = p.username,
                photoUrl = p.photoUrl,
                seat = p.seat,
                rank = rank,
                score = room.positions[p.uid] ?: 0,
                isBot = p.isBot,
                isWinner = p.uid == winnerUid
            )
        }
        val mode = if (isSoloMode || room.meta.isSoloBot || room.meta.isLocalPassAndPlay) MatchMode.SOLO else MatchMode.ONLINE
        val record = MatchAnalyzer.analyzeSnakes(
            roomId = roomKey,
            roomCode = room.meta.roomCode.ifBlank { "SOLO" },
            mode = mode,
            startedAtMs = startedAt,
            endedAtMs = nowMs,
            players = entries,
            winnerUid = winnerUid,
            resultReason = "Reached $targetSq",
            events = events,
            configLabel = "${room.meta.maxPlayers}P ${room.meta.ruleset.shortLabel}",
            savedByUid = savedByUid,
            ruleset = room.meta.ruleset.wire.ifBlank { arenaSnap.ruleset },
            snakesBlockedByUid = room.game.snakesBlocked.ifEmpty { arenaSnap.snakesBlocked },
            powersUsedByUid = room.game.powersUsed.ifEmpty { arenaSnap.powersUsed },
            bumpsMadeByUid = room.game.bumpsMade.ifEmpty { arenaSnap.cutsMade },
            biggestComebackByUid = room.game.biggestComebackTiles.ifEmpty { arenaSnap.biggestComebackTiles }
        )
        scope.launch {
            MatchHistoryRepository.saveMatchOnce(record, events)
                .onFailure { Log.w(TAG, "Snakes history save skipped: ${it.message}") }
        }
    }

    fun saveChessFinish(
        room: ChessRoom,
        savedByUid: String
    ) {
        if (room.game.phaseEnum != ChessRoomStatus.FINISHED) return
        val roomKey = "chess_${room.meta.roomCode.ifBlank { "local" }}"
        val startedAt = room.meta.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis()
        val nowMs = System.currentTimeMillis()
        val whitePlayer = room.players[room.game.whiteUid]
        val blackPlayer = room.players[room.game.blackUid]
        val entries = listOfNotNull(whitePlayer, blackPlayer).mapIndexed { idx, p ->
            val isWin = p.uid == room.game.winnerUid
            MatchPlayerEntry(
                uid = p.uid,
                displayName = p.bestName,
                username = p.username,
                photoUrl = p.avatarUrl,
                seat = idx,
                colorHex = if (idx == 0) "#F8FAFC" else "#334155",
                rank = if (isWin || room.game.winnerUid.isBlank()) 1 else 2,
                isWinner = isWin
            )
        }
        val sanList = room.game.moveHistorySan
        val fenList = room.game.fenHistory
        val events = sanList.mapIndexed { idx, san ->
            val fen = fenList.getOrNull(idx + 1).orEmpty().ifBlank { fenList.getOrNull(idx).orEmpty() }
            val isWhite = idx % 2 == 0
            val actor = if (isWhite) whitePlayer else blackPlayer
            val mat = if (fen.isNotBlank()) MatchAnalyzer.computeChessMaterialDiff(fen) else 0
            val isKey = san.contains('x') || san.contains('+') || san.contains('#') || san.contains('=') || san.startsWith("O-O")
            MatchReplayEvent(
                seq = idx + 1,
                tsOffsetMs = (idx + 1) * 3_500L,
                actorUid = actor?.uid.orEmpty(),
                actorName = actor?.bestName ?: if (isWhite) "White" else "Black",
                type = when {
                    san.contains('#') -> "CHECKMATE"
                    san.contains('+') -> "CHECK"
                    san.contains('=') -> "PROMOTION"
                    san.startsWith("O-O") -> "CASTLE"
                    san.contains('x') -> "CAPTURE"
                    else -> "MOVE"
                },
                summary = "${(idx / 2) + 1}${if (isWhite) "." else "..."} $san",
                isKeyMoment = isKey,
                san = san,
                fenAfter = fen,
                materialDiffWhite = mat
            )
        }
        val mode = if (room.meta.isLocalPassAndPlay) MatchMode.SOLO else MatchMode.ONLINE
        val record = MatchAnalyzer.analyzeChess(
            roomId = roomKey,
            roomCode = room.meta.roomCode.ifBlank { "LOCAL" },
            mode = mode,
            startedAtMs = startedAt,
            endedAtMs = nowMs,
            players = entries,
            winnerUid = room.game.winnerUid,
            resultReason = room.game.resultReason.ifBlank { room.game.endReason },
            events = events,
            configLabel = room.game.timeControlLabel.ifBlank { room.meta.timeControlEnum.label },
            savedByUid = savedByUid
        )
        scope.launch {
            MatchHistoryRepository.saveMatchOnce(record, events)
                .onFailure { Log.w(TAG, "Chess history save skipped: ${it.message}") }
        }
    }

    fun observeDotsMove(room: DotsRoom) {
        if (room.game.moveSeq <= 0 || room.game.lastEdgeKey.isBlank()) return
        val roomKey = "dots_${room.meta.roomCode.ifBlank { "local" }}"
        val actor = room.players[room.game.lastMoveUid]
        val gained = room.game.lastClaimedBoxes.size
        MatchTelemetryTracker.startSession(roomKey, room.meta.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis())
        MatchTelemetryTracker.recordEvent(
            roomId = roomKey,
            actorUid = room.game.lastMoveUid,
            actorName = actor?.bestName ?: "Player",
            type = if (gained > 0) "BOX_CLAIM" else "LINE",
            summary = if (gained > 0) {
                "${actor?.bestName ?: "Player"} claimed $gained box${if (gained > 1) "es" else ""}!"
            } else {
                "${actor?.bestName ?: "Player"} drew line"
            },
            isKeyMoment = gained > 0,
            scoreDelta = gained
        )
    }

    fun saveDotsFinish(room: DotsRoom, savedByUid: String) {
        if (room.game.phaseEnum != DotsRoomStatus.FINISHED) return
        val roomKey = "dots_${room.meta.roomCode.ifBlank { "local" }}_r${room.game.roundNumber}"
        val rawKey = "dots_${room.meta.roomCode.ifBlank { "local" }}"
        val events = MatchTelemetryTracker.snapshotEvents(rawKey)
        val startedAt = room.meta.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis()
        val nowMs = System.currentTimeMillis()
        val sortedByScore = room.orderedPlayers.sortedByDescending { room.game.scores[it.uid] ?: 0 }
        val entries = sortedByScore.mapIndexed { idx, p ->
            MatchPlayerEntry(
                uid = p.uid,
                displayName = p.bestName,
                username = p.username,
                photoUrl = p.avatarUrl,
                seat = p.seatIndex,
                colorHex = p.colorHex,
                rank = idx + 1,
                score = room.game.scores[p.uid] ?: 0,
                isWinner = p.uid in room.game.winnerUids
            )
        }
        val mode = if (room.meta.isLocalPassAndPlay) MatchMode.SOLO else MatchMode.ONLINE
        val record = MatchAnalyzer.analyzeDots(
            roomId = roomKey,
            roomCode = room.meta.roomCode.ifBlank { "LOCAL" },
            mode = mode,
            startedAtMs = startedAt,
            endedAtMs = nowMs,
            players = entries,
            winnerUids = room.game.winnerUids,
            resultReason = if (room.game.winnerUids.size > 1) "Tie" else "Most Boxes",
            events = events,
            configLabel = room.meta.gridSizeEnum.label,
            savedByUid = savedByUid
        )
        scope.launch {
            MatchHistoryRepository.saveMatchOnce(record, events)
                .onFailure { Log.w(TAG, "Dots history save skipped: ${it.message}") }
        }
    }

    fun saveStrikePitchFinish(
        roomCode: String,
        isSolo: Boolean,
        myUid: String,
        myName: String,
        opponentUid: String,
        opponentName: String,
        myScore: Int,
        opponentScore: Int,
        shots: Int,
        saves: Int,
        formatBadge: String,
        stadium: String
    ) {
        val nowMs = System.currentTimeMillis()
        val roomKey = if (isSolo) "sp_solo_${myUid.take(8)}_${nowMs}" else "sp_${roomCode.ifBlank { "online" }}"
        val myWin = myScore > opponentScore
        val isDraw = myScore == opponentScore
        val winnerUid = when {
            isDraw -> ""
            myWin -> myUid
            else -> opponentUid.ifBlank { "opp_sp" }
        }
        val players = listOf(
            MatchPlayerEntry(
                uid = myUid,
                displayName = myName.ifBlank { "Player" },
                seat = 0,
                colorHex = "#3CD98D",
                rank = if (myWin || isDraw) 1 else 2,
                score = myScore,
                isWinner = myWin,
                stats = mapOf("shots" to shots.toLong(), "saves" to saves.toLong())
            ),
            MatchPlayerEntry(
                uid = opponentUid.ifBlank { if (isSolo) "bot_strike" else "opp_strike" },
                displayName = opponentName.ifBlank { if (isSolo) "AI Bot" else "Opponent" },
                seat = 1,
                colorHex = "#FF7A59",
                rank = if (!myWin && !isDraw) 1 else 2,
                score = opponentScore,
                isBot = isSolo,
                isWinner = !myWin && !isDraw
            )
        )
        val events = listOf(
            MatchReplayEvent(
                seq = 1,
                tsOffsetMs = 0L,
                actorUid = winnerUid,
                actorName = if (myWin) myName else opponentName,
                type = "FULL_TIME",
                summary = "Final score $myScore - $opponentScore at $stadium ($shots shots, $saves saves)",
                isKeyMoment = true,
                scoreDelta = myScore + opponentScore
            )
        )
        val record = MatchAnalyzer.analyzeStrikePitch(
            roomId = roomKey,
            roomCode = roomCode.ifBlank { "SOLO" },
            mode = if (isSolo) MatchMode.SOLO else MatchMode.ONLINE,
            startedAtMs = (nowMs - 120_000L).coerceAtLeast(0L),
            endedAtMs = nowMs,
            players = players,
            winnerUid = winnerUid,
            resultReason = "$stadium • $formatBadge",
            events = events,
            configLabel = formatBadge,
            savedByUid = myUid
        )
        scope.launch {
            MatchHistoryRepository.saveMatchOnce(record, events)
                .onFailure { Log.w(TAG, "Strike Pitch history save skipped: ${it.message}") }
        }
    }

    /**
     * Persists a finished Tic Tac Toe series once to Firestore `matchHistory/{matchId}`
     * and returns the deterministic `matchId` immediately so the UI can open
     * `MatchDetailAnalysisScreen` directly.
     */
    fun saveTicTacToeFinish(
        roomCode: String,
        isSolo: Boolean,
        state: com.example.tictactoe.TicTacToeSeriesState,
        xDisplayName: String,
        xUsername: String = "",
        xPhotoUrl: String = "",
        oDisplayName: String,
        oUsername: String = "",
        oPhotoUrl: String = "",
        resultReason: String = "",
        startedAtMs: Long = 0L,
        rematchNonce: Long = 0L,
        savedByUid: String = ""
    ): String {
        val nowMs = System.currentTimeMillis()
        val safeStarted = startedAtMs.takeIf { it > 0L } ?: (nowMs - (state.roundHistory.size * 18_000L)).coerceAtLeast(0L)
        val cleanCode = roomCode.trim().uppercase().removePrefix("TTT_").ifBlank { if (isSolo) "SOLO" else "ONLINE" }
        val roomKey = if (isSolo) {
            "ttt_solo_${savedByUid.take(8).ifBlank { "p1" }}_$rematchNonce"
        } else {
            "TTT_${cleanCode}_$rematchNonce"
        }
        val summary = com.example.tictactoe.TicTacToeEngine.computeSeriesSummary(state)
        val xIsWinner = !summary.isTied && summary.winnerSymbol == "X"
        val oIsWinner = !summary.isTied && summary.winnerSymbol == "O"
        val players = listOf(
            MatchPlayerEntry(
                uid = state.xUid.ifBlank { "ttt_x" },
                displayName = xDisplayName.ifBlank { "Player X" },
                username = xUsername,
                photoUrl = xPhotoUrl,
                seat = 0,
                colorHex = state.xColorHex,
                rank = if (xIsWinner || summary.isTied) 1 else 2,
                score = state.xWins,
                isBot = state.xUid.startsWith("bot_"),
                isWinner = xIsWinner,
                stats = mapOf(
                    "longestStreak" to summary.longestXStreak.toLong(),
                    "draws" to state.draws.toLong()
                )
            ),
            MatchPlayerEntry(
                uid = state.oUid.ifBlank { "ttt_o" },
                displayName = oDisplayName.ifBlank { "Player O" },
                username = oUsername,
                photoUrl = oPhotoUrl,
                seat = 1,
                colorHex = state.oColorHex,
                rank = if (oIsWinner || summary.isTied) 1 else 2,
                score = state.oWins,
                isBot = state.oUid.startsWith("bot_"),
                isWinner = oIsWinner,
                stats = mapOf(
                    "longestStreak" to summary.longestOStreak.toLong(),
                    "draws" to state.draws.toLong()
                )
            )
        )
        val events = state.roundHistory.sortedBy { it.round }.mapIndexed { idx, r ->
            val wUpper = r.winner.uppercase()
            val actorUid = when (wUpper) {
                "X" -> state.xUid
                "O" -> state.oUid
                else -> ""
            }
            val actorName = when (wUpper) {
                "X" -> xDisplayName.ifBlank { "X" }
                "O" -> oDisplayName.ifBlank { "O" }
                else -> "Draw"
            }
            val evType = when (wUpper) {
                "X" -> "ROUND_WIN_X"
                "O" -> "ROUND_WIN_O"
                else -> "ROUND_DRAW"
            }
            val desc = when (wUpper) {
                "X", "O" -> "Round ${r.round}: $actorName ($wUpper) won in ${r.moves} moves (starter: ${r.starter})"
                else -> "Round ${r.round}: Draw after ${r.moves} moves (starter: ${r.starter})"
            }
            MatchReplayEvent(
                seq = idx + 1,
                tsOffsetMs = (idx + 1) * 15_000L,
                actorUid = actorUid,
                actorName = actorName,
                type = evType,
                summary = desc,
                isKeyMoment = (wUpper == "X" || wUpper == "O") &&
                    (r.round == summary.clutchDeciderRound || (summary.quickestWinMoves > 0 && r.moves == summary.quickestWinMoves)),
                scoreDelta = when (wUpper) {
                    "X" -> 1
                    "O" -> -1
                    else -> 0
                }
            )
        }
        val finalReason = resultReason.ifBlank {
            when (state.phase) {
                com.example.tictactoe.TicTacToePhase.DRAW -> "Series Drawn (Agreed)"
                com.example.tictactoe.TicTacToePhase.RESIGNED -> "Resignation (Accepted)"
                else -> if (summary.isTied) "Tied Series" else "Series Complete (${state.xWins}–${state.oWins})"
            }
        }
        val record = MatchAnalyzer.analyzeTicTacToe(
            roomId = roomKey,
            roomCode = cleanCode,
            mode = if (isSolo) MatchMode.SOLO else MatchMode.ONLINE,
            startedAtMs = safeStarted,
            endedAtMs = nowMs,
            players = players,
            winnerUid = summary.winnerUid,
            isDraw = summary.isTied,
            resultReason = finalReason,
            events = events,
            xWins = state.xWins,
            oWins = state.oWins,
            draws = state.draws,
            totalRounds = state.totalRounds,
            boardSize = state.boardSize,
            winLength = state.winLength,
            longestXStreak = summary.longestXStreak,
            longestOStreak = summary.longestOStreak,
            quickestWinMoves = summary.quickestWinMoves,
            quickestWinSymbol = summary.quickestWinSymbol,
            xOpenerWinRatePct = summary.xOpenerWinRatePct,
            oOpenerWinRatePct = summary.oOpenerWinRatePct,
            clutchDeciderRound = summary.clutchDeciderRound,
            leadChanges = summary.leadChanges,
            configLabel = "${state.boardSize}×${state.boardSize} (${state.winLength}-in-row) • ${state.totalRounds} Rd",
            savedByUid = savedByUid
        )
        scope.launch {
            MatchHistoryRepository.saveMatchOnce(record, events)
                .onFailure { Log.w(TAG, "Tic Tac Toe history save skipped: ${it.message}") }
        }
        return record.matchId
    }
}
