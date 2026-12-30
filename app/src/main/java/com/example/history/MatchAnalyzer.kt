package com.example.history

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure Kotlin analyzer computing deterministic match IDs, per-game telemetry statistics,
 * dice histograms, chess material balance curves, score-differential timelines,
 * replay chunking under Firestore's 1 MiB document limit, and factual insight bullets.
 */
object MatchAnalyzer {
    private const val EXPECTED_DIE_PCT = 100.0 / 6.0 // 16.6667%
    private val SANITIZE_REGEX = Regex("[^A-Za-z0-9_-]")

    fun buildMatchId(roomId: String, startedAtMs: Long): String {
        val cleanRoom = roomId.trim()
            .replace(SANITIZE_REGEX, "_")
            .trim('_')
            .take(48)
            .ifBlank { "match" }
        val safeTs = startedAtMs.coerceAtLeast(0L)
        return "${cleanRoom}_${safeTs}"
    }

    fun computeDiceHistogram(
        rolls: List<Int>,
        overshoots: Int = 0,
        doubleSixesOverride: Int? = null
    ): DiceHistogramStats {
        val counts = IntArray(6)
        var validTotal = 0
        var consecutiveSixes = 0
        var computedDoubleSixes = 0
        rolls.forEach { value ->
            if (value in 1..6) {
                counts[value - 1]++
                validTotal++
                if (value == 6) {
                    consecutiveSixes++
                    if (consecutiveSixes >= 2) {
                        computedDoubleSixes++
                    }
                } else {
                    consecutiveSixes = 0
                }
            }
        }
        val sixes = counts[5]
        val luckDeltaPct = if (validTotal <= 0) {
            0.0
        } else {
            val expectedMean = 3.5
            val actualMean = counts.withIndex().sumOf { (idx, c) -> (idx + 1) * c }.toDouble() / validTotal.toDouble()
            (((actualMean - expectedMean) / expectedMean) * 100.0 * 10.0).roundToInt() / 10.0
        }
        return DiceHistogramStats(
            counts = counts.toList(),
            totalRolls = validTotal,
            sixes = sixes,
            doubleSixes = doubleSixesOverride ?: computedDoubleSixes,
            overshoots = overshoots.coerceAtLeast(0),
            luckDeltaPct = luckDeltaPct
        )
    }

    /**
     * Computes White minus Black material balance from a FEN placement field.
     * Piece values: Pawn = 1, Knight/Bishop = 3, Rook = 5, Queen = 9.
     */
    fun computeChessMaterialDiff(fen: String): Int {
        val boardPart = fen.trim().substringBefore(' ')
        if (boardPart.isBlank()) return 0
        var diff = 0
        for (ch in boardPart) {
            diff += when (ch) {
                'P' -> 1
                'N', 'B' -> 3
                'R' -> 5
                'Q' -> 9
                'p' -> -1
                'n', 'b' -> -3
                'r' -> -5
                'q' -> -9
                else -> 0
            }
        }
        return diff
    }

    fun buildChessMaterialCurve(events: List<MatchReplayEvent>): List<Int> {
        if (events.isEmpty()) return emptyList()
        val curve = ArrayList<Int>(events.size)
        for (ev in events) {
            val diff = if (ev.fenAfter.isNotBlank()) {
                computeChessMaterialDiff(ev.fenAfter)
            } else {
                ev.materialDiffWhite
            }
            curve.add(diff)
        }
        return curve
    }

    fun analyzeLudo(
        roomId: String,
        roomCode: String,
        mode: MatchMode,
        startedAtMs: Long,
        endedAtMs: Long,
        players: List<MatchPlayerEntry>,
        winnerUid: String,
        resultReason: String,
        events: List<MatchReplayEvent>,
        configLabel: String = "",
        savedByUid: String = ""
    ): MatchHistoryRecord {
        val rolls = events.filter { it.diceValue in 1..6 }.map { it.diceValue }
        val captures = events.count { it.type == "CAPTURE" || it.type == "CUT" }
        val overshoots = events.count { it.type == "OVERSHOOT" }
        val yardReleases = events.count { it.type == "RELEASE" || it.type == "YARD_EXIT" }
        val safeLandings = events.count { it.type == "SAFE_LANDING" }
        val homeFinishes = events.count { it.type == "HOME_FINISH" }
        val hist = computeDiceHistogram(rolls, overshoots = overshoots)

        val playerCutCounts = mutableMapOf<String, Int>()
        val playerSixCounts = mutableMapOf<String, Int>()
        val playerRollCounts = mutableMapOf<String, Int>()
        events.forEach { ev ->
            if (ev.diceValue in 1..6) {
                playerRollCounts[ev.actorUid] = (playerRollCounts[ev.actorUid] ?: 0) + 1
                if (ev.diceValue == 6) {
                    playerSixCounts[ev.actorUid] = (playerSixCounts[ev.actorUid] ?: 0) + 1
                }
            }
            if (ev.type == "CAPTURE" || ev.type == "CUT") {
                playerCutCounts[ev.actorUid] = (playerCutCounts[ev.actorUid] ?: 0) + 1
            }
        }

        val enrichedPlayers = players.map { p ->
            val pRolls = (playerRollCounts[p.uid] ?: 0).toLong()
            val pSixes = (playerSixCounts[p.uid] ?: 0).toLong()
            val pCuts = (playerCutCounts[p.uid] ?: 0).toLong()
            p.copy(
                isWinner = p.uid == winnerUid,
                stats = p.stats + mapOf(
                    "rolls" to pRolls,
                    "sixes" to pSixes,
                    "captures" to pCuts
                )
            )
        }
        val winnerName = enrichedPlayers.firstOrNull { it.uid == winnerUid }?.labelName.orEmpty()
        val sixPct = if (hist.totalRolls > 0) ((hist.sixes * 100.0) / hist.totalRolls).roundToInt() else 0
        val avgDecisionMs = computeAverageStepMs(events)

        val insights = buildList {
            if (hist.totalRolls > 0) {
                add("${hist.totalRolls} dice rolls logged with ${hist.sixes} sixes ($sixPct% vs 17% expected).")
            }
            if (captures > 0) {
                val topCutter = playerCutCounts.maxByOrNull { it.value }
                val topName = enrichedPlayers.firstOrNull { it.uid == topCutter?.key }?.labelName ?: "Player"
                add("$captures token captures recorded — led by $topName (${topCutter?.value ?: 0}).")
            }
            if (hist.doubleSixes > 0) {
                add("${hist.doubleSixes} back-to-back six streaks added momentum swings.")
            }
            if (overshoots > 0) {
                add("$overshoots exact-finish overshoots delayed home entries.")
            }
            if (isEmpty()) {
                add("Match completed with ${enrichedPlayers.size} players in ${formatDurationMs(endedAtMs - startedAtMs)}.")
            }
        }.take(5)

        val highlights = listOfNotNull(
            MatchHighlight("rolls", "Total Rolls", "${hist.totalRolls}", "Across all turns", "sky"),
            MatchHighlight("sixes", "Sixes Rolled", "${hist.sixes}", "$sixPct% rate", "gold"),
            MatchHighlight("cuts", "Captures", "$captures", "$yardReleases yard exits", "crimson"),
            if (avgDecisionMs > 0L) {
                MatchHighlight("pace", "Avg Pace", "${"%.1f".format(avgDecisionMs / 1000.0)}s", "Per action", "emerald")
            } else null
        )

        return MatchHistoryRecord(
            matchId = buildMatchId(roomId, startedAtMs),
            roomId = roomId,
            roomCode = roomCode,
            gameType = MatchGameType.LUDO.wire,
            mode = mode.wire,
            startedAtMs = startedAtMs,
            endedAtMs = endedAtMs,
            durationMs = (endedAtMs - startedAtMs).coerceAtLeast(0L),
            participantUids = enrichedPlayers.map { it.uid }.filter { it.isNotBlank() }.distinct(),
            players = enrichedPlayers.sortedBy { it.rank },
            winnerUid = winnerUid,
            winnerUids = listOfNotNull(winnerUid.takeIf { it.isNotBlank() }),
            winnerName = winnerName,
            resultReason = resultReason.ifBlank { "Finished" },
            isDraw = winnerUid.isBlank(),
            isLegacyRecord = false,
            hasDetailedReplay = events.isNotEmpty(),
            recordingIds = emptyList(),
            keyInsights = insights,
            highlights = highlights,
            metrics = mapOf(
                "totalRolls" to hist.totalRolls.toLong(),
                "sixes" to hist.sixes.toLong(),
                "doubleSixes" to hist.doubleSixes.toLong(),
                "captures" to captures.toLong(),
                "yardReleases" to yardReleases.toLong(),
                "safeLandings" to safeLandings.toLong(),
                "homeFinishes" to homeFinishes.toLong(),
                "overshoots" to overshoots.toLong(),
                "avgDecisionMs" to avgDecisionMs
            ),
            diceHistogram = hist,
            configLabel = configLabel,
            savedByUid = savedByUid
        )
    }

    fun analyzeSnakes(
        roomId: String,
        roomCode: String,
        mode: MatchMode,
        startedAtMs: Long,
        endedAtMs: Long,
        players: List<MatchPlayerEntry>,
        winnerUid: String,
        resultReason: String,
        events: List<MatchReplayEvent>,
        configLabel: String = "",
        savedByUid: String = ""
    ): MatchHistoryRecord {
        val rolls = events.filter { it.diceValue in 1..6 }.map { it.diceValue }
        val ladders = events.filter { it.type == "LADDER" }
        val snakes = events.filter { it.type == "SNAKE" }
        val overshoots = events.count { it.type == "OVERSHOOT" }
        val squaresGained = ladders.sumOf { (it.toPos - it.fromPos).coerceAtLeast(0) }
        val squaresLost = snakes.sumOf { (it.fromPos - it.toPos).coerceAtLeast(0) }
        val biggestClimb = ladders.maxOfOrNull { (it.toPos - it.fromPos).coerceAtLeast(0) } ?: 0
        val biggestDrop = snakes.maxOfOrNull { (it.fromPos - it.toPos).coerceAtLeast(0) } ?: 0
        val hist = computeDiceHistogram(rolls, overshoots = overshoots)

        val winnerName = players.firstOrNull { it.uid == winnerUid }?.labelName.orEmpty()
        val insights = buildList {
            if (hist.totalRolls > 0) {
                add("${hist.totalRolls} rolls logged (${hist.sixes} sixes, ${"%+.1f".format(hist.luckDeltaPct)}% vs average).")
            }
            if (ladders.isNotEmpty()) {
                add("${ladders.size} ladders climbed (+$squaresGained tiles, best jump +$biggestClimb).")
            }
            if (snakes.isNotEmpty()) {
                add("${snakes.size} snake bites (-$squaresLost tiles, steepest drop -$biggestDrop).")
            }
            if (overshoots > 0) {
                add("$overshoots overshoots past tile 100 extended the endgame.")
            }
            if (isEmpty()) {
                add("Match completed cleanly in ${formatDurationMs(endedAtMs - startedAtMs)}.")
            }
        }.take(5)

        val highlights = listOf(
            MatchHighlight("ladders", "Ladders", "${ladders.size}", "+$squaresGained tiles", "emerald"),
            MatchHighlight("snakes", "Snakes", "${snakes.size}", "-$squaresLost tiles", "crimson"),
            MatchHighlight("best_climb", "Best Climb", "+$biggestClimb", "Max jump", "gold"),
            MatchHighlight("rolls", "Total Rolls", "${hist.totalRolls}", "${hist.sixes} sixes", "sky")
        )

        return MatchHistoryRecord(
            matchId = buildMatchId(roomId, startedAtMs),
            roomId = roomId,
            roomCode = roomCode,
            gameType = MatchGameType.SNAKES.wire,
            mode = mode.wire,
            startedAtMs = startedAtMs,
            endedAtMs = endedAtMs,
            durationMs = (endedAtMs - startedAtMs).coerceAtLeast(0L),
            participantUids = players.map { it.uid }.filter { it.isNotBlank() }.distinct(),
            players = players.sortedBy { it.rank },
            winnerUid = winnerUid,
            winnerUids = listOfNotNull(winnerUid.takeIf { it.isNotBlank() }),
            winnerName = winnerName,
            resultReason = resultReason.ifBlank { "Reached 100" },
            isDraw = winnerUid.isBlank(),
            isLegacyRecord = false,
            hasDetailedReplay = events.isNotEmpty(),
            keyInsights = insights,
            highlights = highlights,
            metrics = mapOf(
                "totalRolls" to hist.totalRolls.toLong(),
                "sixes" to hist.sixes.toLong(),
                "laddersClimbed" to ladders.size.toLong(),
                "squaresGained" to squaresGained.toLong(),
                "snakesBitten" to snakes.size.toLong(),
                "squaresLost" to squaresLost.toLong(),
                "biggestClimb" to biggestClimb.toLong(),
                "biggestDrop" to biggestDrop.toLong(),
                "overshoots" to overshoots.toLong()
            ),
            diceHistogram = hist,
            configLabel = configLabel,
            savedByUid = savedByUid
        )
    }

    fun analyzeChess(
        roomId: String,
        roomCode: String,
        mode: MatchMode,
        startedAtMs: Long,
        endedAtMs: Long,
        players: List<MatchPlayerEntry>,
        winnerUid: String,
        resultReason: String,
        events: List<MatchReplayEvent>,
        openingName: String = "",
        configLabel: String = "",
        savedByUid: String = ""
    ): MatchHistoryRecord {
        val materialCurve = buildChessMaterialCurve(events)
        val movesSan = events.mapNotNull { it.san.takeIf(String::isNotBlank) }
        val captures = events.count { it.san.contains('x') || it.type == "CAPTURE" }
        val checks = events.count { it.san.contains('+') || it.san.contains('#') || it.type == "CHECK" }
        val castles = events.count { it.san.startsWith("O-O") || it.type == "CASTLE" }
        val promotions = events.count { it.san.contains('=') || it.type == "PROMOTION" }
        val biggestSwing = if (materialCurve.size >= 2) {
            materialCurve.zipWithNext { a, b -> abs(b - a) }.maxOrNull() ?: 0
        } else 0
        val avgMoveMs = computeAverageStepMs(events)
        val winnerName = players.firstOrNull { it.uid == winnerUid }?.labelName.orEmpty()
        val isDraw = winnerUid.isBlank()

        val insights = buildList {
            if (openingName.isNotBlank()) add("Opening played: $openingName.")
            add("${movesSan.size} half-moves logged with $captures captures and $checks checks.")
            if (biggestSwing > 0) add("Largest material swing was $biggestSwing points in a single turn.")
            if (castles > 0 || promotions > 0) add("Special tactics: $castles castlings and $promotions promotions.")
            add(
                if (isDraw) "Game ended in a draw ($resultReason)."
                else "$winnerName won by ${resultReason.ifBlank { "checkmate" }}."
            )
        }.take(5)

        val highlights = listOf(
            MatchHighlight("moves", "Half-Moves", "${movesSan.size}", "${(movesSan.size + 1) / 2} full turns", "sky"),
            MatchHighlight("captures", "Captures", "$captures", "$checks checks", "crimson"),
            MatchHighlight("swing", "Max Swing", "$biggestSwing pts", "Material shift", "gold"),
            MatchHighlight("pace", "Avg Move", "${"%.1f".format(avgMoveMs / 1000.0)}s", "Clock pace", "emerald")
        )

        return MatchHistoryRecord(
            matchId = buildMatchId(roomId, startedAtMs),
            roomId = roomId,
            roomCode = roomCode,
            gameType = MatchGameType.CHESS.wire,
            mode = mode.wire,
            startedAtMs = startedAtMs,
            endedAtMs = endedAtMs,
            durationMs = (endedAtMs - startedAtMs).coerceAtLeast(0L),
            participantUids = players.map { it.uid }.filter { it.isNotBlank() }.distinct(),
            players = players.sortedBy { it.rank },
            winnerUid = winnerUid,
            winnerUids = listOfNotNull(winnerUid.takeIf { it.isNotBlank() }),
            winnerName = winnerName,
            resultReason = resultReason.ifBlank { if (isDraw) "Draw" else "Checkmate" },
            isDraw = isDraw,
            isLegacyRecord = false,
            hasDetailedReplay = events.isNotEmpty(),
            keyInsights = insights,
            highlights = highlights,
            metrics = mapOf(
                "halfMoves" to movesSan.size.toLong(),
                "captures" to captures.toLong(),
                "checks" to checks.toLong(),
                "castles" to castles.toLong(),
                "promotions" to promotions.toLong(),
                "biggestSwing" to biggestSwing.toLong(),
                "avgDecisionMs" to avgMoveMs
            ),
            materialCurve = materialCurve,
            openingName = openingName,
            movesSan = movesSan,
            configLabel = configLabel,
            savedByUid = savedByUid
        )
    }

    fun analyzeDots(
        roomId: String,
        roomCode: String,
        mode: MatchMode,
        startedAtMs: Long,
        endedAtMs: Long,
        players: List<MatchPlayerEntry>,
        winnerUids: List<String>,
        resultReason: String,
        events: List<MatchReplayEvent>,
        configLabel: String = "",
        savedByUid: String = ""
    ): MatchHistoryRecord {
        val sortedWinners = winnerUids.filter { it.isNotBlank() }.distinct()
        val isTie = sortedWinners.size != 1
        val winnerUid = if (sortedWinners.size == 1) sortedWinners.first() else ""
        val winnerName = if (isTie) "Draw" else players.firstOrNull { it.uid == winnerUid }?.labelName.orEmpty()

        val p0Uid = players.getOrNull(0)?.uid.orEmpty()
        var runningDiff = 0
        var longestChain = 0
        var currentChain = 0
        var lastActor = ""
        var totalBoxes = 0
        val diffCurve = ArrayList<Int>(events.size)

        events.forEach { ev ->
            val gained = ev.scoreDelta.coerceAtLeast(0)
            if (gained > 0) {
                totalBoxes += gained
                if (ev.actorUid == lastActor) {
                    currentChain += gained
                } else {
                    currentChain = gained
                    lastActor = ev.actorUid
                }
                if (currentChain > longestChain) longestChain = currentChain
                runningDiff += if (ev.actorUid == p0Uid) gained else -gained
                diffCurve.add(runningDiff)
            } else {
                lastActor = ""
                currentChain = 0
                if (diffCurve.isEmpty() || diffCurve.last() != runningDiff) {
                    diffCurve.add(runningDiff)
                }
            }
        }

        val insights = buildList {
            add("$totalBoxes boxes claimed across ${events.size} line moves.")
            if (longestChain > 1) add("Longest chain combo reached $longestChain consecutive boxes.")
            if (isTie) {
                add("Match finished tied (${players.joinToString(" - ") { it.score.toString() }}).")
            } else {
                val winScore = players.firstOrNull { it.uid == winnerUid }?.score ?: 0
                add("$winnerName claimed victory with $winScore boxes.")
            }
        }.take(5)

        val highlights = listOf(
            MatchHighlight("boxes", "Total Boxes", "$totalBoxes", "${events.size} moves", "sky"),
            MatchHighlight("chain", "Best Chain", "$longestChain", "Consecutive boxes", "gold"),
            MatchHighlight("players", "Players", "${players.size}", configLabel.ifBlank { "Classic" }, "emerald")
        )

        return MatchHistoryRecord(
            matchId = buildMatchId(roomId, startedAtMs),
            roomId = roomId,
            roomCode = roomCode,
            gameType = MatchGameType.DOTS.wire,
            mode = mode.wire,
            startedAtMs = startedAtMs,
            endedAtMs = endedAtMs,
            durationMs = (endedAtMs - startedAtMs).coerceAtLeast(0L),
            participantUids = players.map { it.uid }.filter { it.isNotBlank() }.distinct(),
            players = players.sortedBy { it.rank },
            winnerUid = winnerUid,
            winnerUids = sortedWinners,
            winnerName = winnerName,
            resultReason = resultReason.ifBlank { if (isTie) "Tie" else "Most Boxes" },
            isDraw = isTie,
            isLegacyRecord = false,
            hasDetailedReplay = events.isNotEmpty(),
            keyInsights = insights,
            highlights = highlights,
            metrics = mapOf(
                "totalBoxes" to totalBoxes.toLong(),
                "totalMoves" to events.size.toLong(),
                "longestChain" to longestChain.toLong()
            ),
            scoreDiffCurve = diffCurve,
            configLabel = configLabel,
            savedByUid = savedByUid
        )
    }

    fun analyzeStrikePitch(
        roomId: String,
        roomCode: String,
        mode: MatchMode,
        startedAtMs: Long,
        endedAtMs: Long,
        players: List<MatchPlayerEntry>,
        winnerUid: String,
        resultReason: String,
        events: List<MatchReplayEvent>,
        configLabel: String = "",
        savedByUid: String = ""
    ): MatchHistoryRecord {
        val goals = events.count { it.type == "GOAL" || it.scoreDelta > 0 }
        val saves = events.count { it.type == "SAVE" }
        val shots = events.count { it.type == "SHOT" || it.type == "GOAL" || it.type == "SAVE" }
        val p0Uid = players.getOrNull(0)?.uid.orEmpty()
        var diff = 0
        val diffCurve = mutableListOf<Int>()
        events.forEach { ev ->
            if (ev.scoreDelta > 0) {
                diff += if (ev.actorUid == p0Uid) ev.scoreDelta else -ev.scoreDelta
                diffCurve.add(diff)
            }
        }
        val winnerName = players.firstOrNull { it.uid == winnerUid }?.labelName.orEmpty()
        val scoreLine = players.sortedBy { it.seat }.joinToString(" - ") { it.score.toString() }

        val insights = buildList {
            add("Final score: $scoreLine${if (configLabel.isNotBlank()) " ($configLabel)" else ""}.")
            if (shots > 0) add("$goals goals scored from $shots shots with $saves saves.")
            if (winnerName.isNotBlank()) add("$winnerName took the match in ${formatDurationMs(endedAtMs - startedAtMs)}.")
        }.take(5)

        val highlights = listOf(
            MatchHighlight("score", "Scoreline", scoreLine.ifBlank { "0 - 0" }, configLabel.ifBlank { "FT5" }, "gold"),
            MatchHighlight("shots", "Shots", "$shots", "$saves saves", "sky"),
            MatchHighlight("goals", "Goals", "$goals", "Key strikes", "emerald")
        )

        return MatchHistoryRecord(
            matchId = buildMatchId(roomId, startedAtMs),
            roomId = roomCode,
            roomCode = roomCode,
            gameType = MatchGameType.STRIKE.wire,
            mode = mode.wire,
            startedAtMs = startedAtMs,
            endedAtMs = endedAtMs,
            durationMs = (endedAtMs - startedAtMs).coerceAtLeast(0L),
            participantUids = players.map { it.uid }.filter { it.isNotBlank() }.distinct(),
            players = players.sortedBy { it.rank },
            winnerUid = winnerUid,
            winnerUids = listOfNotNull(winnerUid.takeIf { it.isNotBlank() }),
            winnerName = winnerName,
            resultReason = resultReason.ifBlank { "Full Time" },
            isDraw = winnerUid.isBlank(),
            isLegacyRecord = false,
            hasDetailedReplay = events.isNotEmpty(),
            keyInsights = insights,
            highlights = highlights,
            metrics = mapOf(
                "goals" to goals.toLong(),
                "shots" to shots.toLong(),
                "saves" to saves.toLong()
            ),
            scoreDiffCurve = diffCurve,
            configLabel = configLabel,
            savedByUid = savedByUid
        )
    }

    fun analyzeTicTacToe(
        roomId: String,
        roomCode: String,
        mode: MatchMode,
        startedAtMs: Long,
        endedAtMs: Long,
        players: List<MatchPlayerEntry>,
        winnerUid: String,
        isDraw: Boolean,
        resultReason: String,
        events: List<MatchReplayEvent>,
        xWins: Int,
        oWins: Int,
        draws: Int,
        totalRounds: Int,
        boardSize: Int,
        winLength: Int,
        longestXStreak: Int,
        longestOStreak: Int,
        quickestWinMoves: Int,
        quickestWinSymbol: String,
        xOpenerWinRatePct: Int,
        oOpenerWinRatePct: Int,
        clutchDeciderRound: Int? = null,
        leadChanges: Int = 0,
        configLabel: String = "",
        savedByUid: String = ""
    ): MatchHistoryRecord {
        val cleanWinnerUid = if (isDraw) "" else winnerUid
        val winnerName = if (isDraw) {
            "Tied Series"
        } else {
            players.firstOrNull { it.uid == cleanWinnerUid }?.labelName.orEmpty()
        }
        val bestStreak = maxOf(longestXStreak, longestOStreak)
        val effectiveConfig = configLabel.ifBlank { "${boardSize}×${boardSize} (${winLength}-in-row) • $totalRounds Rd" }

        var diff = 0
        val diffCurve = ArrayList<Int>(events.size)
        events.forEach { ev ->
            when (ev.type) {
                "ROUND_WIN_X" -> {
                    diff += 1
                    diffCurve.add(diff)
                }
                "ROUND_WIN_O" -> {
                    diff -= 1
                    diffCurve.add(diff)
                }
                "ROUND_DRAW" -> {
                    diffCurve.add(diff)
                }
            }
        }
        if (diffCurve.isEmpty()) {
            diffCurve.add(0)
            diffCurve.add(xWins - oWins)
        }

        val insights = buildList {
            add("Series score: X $xWins – $oWins O ($draws draw${if (draws == 1) "" else "s"}) across $totalRounds rounds on ${boardSize}×${boardSize}.")
            if (bestStreak >= 2) {
                add("Longest win streak reached $bestStreak consecutive round${if (bestStreak == 1) "" else "s"} (X: $longestXStreak, O: $longestOStreak).")
            }
            if (quickestWinMoves > 0) {
                val sym = quickestWinSymbol.ifBlank { "?" }
                add("Fastest win took just $quickestWinMoves moves (by $sym).")
            }
            add("Opening-turn win rate: X first $xOpenerWinRatePct% • O first $oOpenerWinRatePct%.")
            if (clutchDeciderRound != null) {
                add("Clutch decider hit in Round $clutchDeciderRound ($leadChanges lead change${if (leadChanges == 1) "" else "s"}).")
            }
        }.take(5)

        val highlights = listOfNotNull(
            MatchHighlight("score", "Series", "$xWins - $oWins", "$draws draw${if (draws == 1) "" else "s"}", "gold"),
            MatchHighlight("streak", "Best Streak", "$bestStreak", "X $longestXStreak • O $longestOStreak", "emerald"),
            if (quickestWinMoves > 0) {
                MatchHighlight("fastest", "Fastest Win", "$quickestWinMoves mv", "By ${quickestWinSymbol.ifBlank { "—" }}", "sky")
            } else {
                MatchHighlight("rounds", "Rounds", "${events.size.coerceAtLeast(xWins + oWins + draws)}/$totalRounds", "${boardSize}×${boardSize} • $winLength", "sky")
            },
            MatchHighlight("opener", "Opener Edge", "$xOpenerWinRatePct%", "O first $oOpenerWinRatePct%", "crimson")
        )

        return MatchHistoryRecord(
            matchId = buildMatchId(roomId, startedAtMs),
            roomId = roomId,
            roomCode = roomCode,
            gameType = MatchGameType.TICTACTOE.wire,
            mode = mode.wire,
            startedAtMs = startedAtMs,
            endedAtMs = endedAtMs.coerceAtLeast(startedAtMs),
            durationMs = (endedAtMs - startedAtMs).coerceAtLeast(0L),
            participantUids = players.map { it.uid }.filter { it.isNotBlank() }.distinct(),
            players = players.sortedBy { it.rank },
            winnerUid = cleanWinnerUid,
            winnerUids = listOfNotNull(cleanWinnerUid.takeIf { it.isNotBlank() }),
            winnerName = winnerName,
            resultReason = resultReason.ifBlank { if (isDraw) "Tied Series" else "Series Complete" },
            isDraw = isDraw,
            isLegacyRecord = false,
            hasDetailedReplay = events.isNotEmpty(),
            keyInsights = insights,
            highlights = highlights,
            metrics = mapOf(
                "xWins" to xWins.toLong(),
                "oWins" to oWins.toLong(),
                "draws" to draws.toLong(),
                "totalRounds" to totalRounds.toLong(),
                "boardSize" to boardSize.toLong(),
                "winLength" to winLength.toLong(),
                "longestXStreak" to longestXStreak.toLong(),
                "longestOStreak" to longestOStreak.toLong(),
                "quickestWinMoves" to quickestWinMoves.toLong(),
                "xOpenerWinRatePct" to xOpenerWinRatePct.toLong(),
                "oOpenerWinRatePct" to oOpenerWinRatePct.toLong(),
                "leadChanges" to leadChanges.toLong()
            ),
            scoreDiffCurve = diffCurve,
            configLabel = effectiveConfig,
            savedByUid = savedByUid
        )
    }

    /**
     * Strictly non-fabricated legacy match summary builder for backfilling finished rooms
     * or profile summaries that do not contain move-by-move logs.
     */
    fun buildLegacyRecord(
        roomId: String,
        roomCode: String,
        gameType: MatchGameType,
        mode: MatchMode = MatchMode.ONLINE,
        startedAtMs: Long,
        endedAtMs: Long,
        players: List<MatchPlayerEntry>,
        winnerUid: String,
        winnerUids: List<String> = listOfNotNull(winnerUid.takeIf { it.isNotBlank() }),
        resultReason: String = "Legacy summary",
        configLabel: String = "",
        openingName: String = "",
        movesSan: List<String> = emptyList()
    ): MatchHistoryRecord {
        val cleanWinners = winnerUids.filter { it.isNotBlank() }.distinct()
        val isDraw = cleanWinners.isEmpty() && winnerUid.isBlank()
        val winnerName = if (isDraw) {
            "Draw"
        } else {
            players.firstOrNull { it.uid == winnerUid || it.uid in cleanWinners }?.labelName.orEmpty()
        }
        return MatchHistoryRecord(
            matchId = buildMatchId(roomId, startedAtMs),
            roomId = roomId,
            roomCode = roomCode,
            gameType = gameType.wire,
            mode = mode.wire,
            startedAtMs = startedAtMs,
            endedAtMs = endedAtMs.coerceAtLeast(startedAtMs),
            durationMs = (endedAtMs - startedAtMs).coerceAtLeast(0L),
            participantUids = players.map { it.uid }.filter { it.isNotBlank() }.distinct(),
            players = players.sortedBy { it.rank },
            winnerUid = winnerUid,
            winnerUids = cleanWinners,
            winnerName = winnerName,
            resultReason = resultReason.ifBlank { "Finished" },
            isDraw = isDraw,
            isLegacyRecord = true,
            hasDetailedReplay = false,
            replayChunkCount = 0,
            keyInsights = listOf("Imported legacy match summary — move-by-move replay unavailable."),
            highlights = listOf(
                MatchHighlight("legacy", "Record Type", "Legacy", "Summary only", "sky"),
                MatchHighlight("players", "Players", "${players.size}", configLabel.ifBlank { gameType.label }, "emerald")
            ),
            openingName = openingName,
            movesSan = movesSan,
            configLabel = configLabel
        )
    }

    /**
     * Chunks replay events cleanly so each Firestore replay document stays well under 1 MiB.
     */
    fun chunkReplayEvents(
        events: List<MatchReplayEvent>,
        maxEventsPerChunk: Int = 450
    ): List<List<MatchReplayEvent>> {
        if (events.isEmpty()) return emptyList()
        val safeMax = maxEventsPerChunk.coerceIn(50, 800)
        return events.chunked(safeMax)
    }

    fun computeAggregateStats(
        matches: List<MatchHistoryRecord>,
        focusUid: String?
    ): PlayerAggregateStats {
        val relevant = if (focusUid.isNullOrBlank()) {
            matches
        } else {
            matches.filter { focusUid in it.participantUids }
        }
        if (relevant.isEmpty()) return PlayerAggregateStats()

        var wins = 0
        var losses = 0
        var draws = 0
        var durationSum = 0L
        val byGame = mutableMapOf<MatchGameType, Int>()

        relevant.forEach { m ->
            durationSum += m.durationMs.coerceAtLeast(0L)
            byGame[m.gameEnum] = (byGame[m.gameEnum] ?: 0) + 1
            if (focusUid.isNullOrBlank()) {
                if (m.isDraw) draws++ else wins++
            } else {
                when {
                    m.isDraw -> draws++
                    m.winnerUid == focusUid || focusUid in m.winnerUids -> wins++
                    else -> losses++
                }
            }
        }
        val winRate = if (!focusUid.isNullOrBlank() && relevant.isNotEmpty()) {
            ((wins * 100f) / relevant.size).roundToInt().coerceIn(0, 100)
        } else 0
        val fav = byGame.maxByOrNull { it.value }?.key
        return PlayerAggregateStats(
            totalMatches = relevant.size,
            wins = wins,
            losses = losses,
            draws = draws,
            winRatePct = winRate,
            totalDurationMs = durationSum,
            favoriteGame = fav,
            countsByGame = byGame
        )
    }

    fun expectedDiePercent(): Double = EXPECTED_DIE_PCT

    private fun computeAverageStepMs(events: List<MatchReplayEvent>): Long {
        if (events.size < 2) return 0L
        var sum = 0L
        var count = 0
        for (i in 1 until events.size) {
            val delta = events[i].tsOffsetMs - events[i - 1].tsOffsetMs
            if (delta in 150L..120_000L) {
                sum += delta
                count++
            }
        }
        return if (count > 0) sum / count else 0L
    }

    private fun formatDurationMs(durationMs: Long): String {
        val sec = (durationMs / 1000L).coerceAtLeast(0L)
        return "%d:%02d".format(sec / 60L, sec % 60L)
    }
}
