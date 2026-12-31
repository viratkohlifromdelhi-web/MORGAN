package com.example.ludo

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

data class LudoTapCandidate(
    val tokenId: Int,
    val screenX: Float,
    val screenY: Float,
    val pos: Int,
    val isMovable: Boolean,
    val destinationPos: Int = pos
)

sealed class LudoTapResolution {
    data class Move(val tokenId: Int, val distancePx: Float) : LudoTapResolution()
    data class Ambiguous(val matchingTokens: List<LudoTapCandidate>) : LudoTapResolution()
    data class Ignored(val reason: String) : LudoTapResolution()
}

/**
 * Pure Kotlin Ludo rules engine and exact 15×15 coordinate geometry.
 * Exact parity with Android's LudoEngine.kt.
 */
object LudoEngine {

    const val BASE_STEP = -1
    const val START_STEP = 0
    const val OUTER_LAST_STEP = 50
    const val HOME_LANE_START_STEP = 51
    const val HOME_LANE_END_STEP = 55
    const val HOME_STEP = 56
    const val SIX_OUTER_LOOP_SIZE = 78
    const val SIX_OUTER_LAST_STEP = 76
    const val SIX_HOME_LANE_START_STEP = 77
    const val SIX_HOME_LANE_END_STEP = 81
    const val SIX_HOME_STEP = 82
    const val TOKENS_PER_SEAT = 4
    const val TURN_DURATION_MS = 60_000L
    const val TURN_DURATION_SECONDS = (TURN_DURATION_MS / 1000L).toInt()
    const val OFFLINE_GRACE_MS = 5_000L

    private const val ROOM_CODE_ALPHABET = "0123456789"

    val OUTER_LOOP: List<GridCoord> = listOf(
        GridCoord(6, 1), GridCoord(6, 2), GridCoord(6, 3), GridCoord(6, 4), GridCoord(6, 5),
        GridCoord(5, 6), GridCoord(4, 6), GridCoord(3, 6), GridCoord(2, 6), GridCoord(1, 6), GridCoord(0, 6),
        GridCoord(0, 7), GridCoord(0, 8),
        GridCoord(1, 8), GridCoord(2, 8), GridCoord(3, 8), GridCoord(4, 8), GridCoord(5, 8),
        GridCoord(6, 9), GridCoord(6, 10), GridCoord(6, 11), GridCoord(6, 12), GridCoord(6, 13), GridCoord(6, 14),
        GridCoord(7, 14), GridCoord(8, 14),
        GridCoord(8, 13), GridCoord(8, 12), GridCoord(8, 11), GridCoord(8, 10), GridCoord(8, 9),
        GridCoord(9, 8), GridCoord(10, 8), GridCoord(11, 8), GridCoord(12, 8), GridCoord(13, 8), GridCoord(14, 8),
        GridCoord(14, 7), GridCoord(14, 6),
        GridCoord(13, 6), GridCoord(12, 6), GridCoord(11, 6), GridCoord(10, 6), GridCoord(9, 6),
        GridCoord(8, 5), GridCoord(8, 4), GridCoord(8, 3), GridCoord(8, 2), GridCoord(8, 1), GridCoord(8, 0),
        GridCoord(7, 0), GridCoord(6, 0)
    )

    val SEAT_START_OFFSETS: IntArray = intArrayOf(0, 13, 26, 39)

    fun isOuterLoopGeometryValid(): Boolean =
        OUTER_LOOP.size == 52 &&
            OUTER_LOOP.toSet().size == 52 &&
            GridCoord(0, 7) in OUTER_LOOP &&
            GridCoord(7, 14) in OUTER_LOOP &&
            GridCoord(14, 7) in OUTER_LOOP &&
            GridCoord(7, 0) in OUTER_LOOP

    val HOME_LANES: Map<Int, List<GridCoord>> = mapOf(
        0 to listOf(GridCoord(7, 1), GridCoord(7, 2), GridCoord(7, 3), GridCoord(7, 4), GridCoord(7, 5)),
        1 to listOf(GridCoord(1, 7), GridCoord(2, 7), GridCoord(3, 7), GridCoord(4, 7), GridCoord(5, 7)),
        2 to listOf(GridCoord(7, 13), GridCoord(7, 12), GridCoord(7, 11), GridCoord(7, 10), GridCoord(7, 9)),
        3 to listOf(GridCoord(13, 7), GridCoord(12, 7), GridCoord(11, 7), GridCoord(10, 7), GridCoord(9, 7))
    )

    val HOME_CELLS: Map<Int, GridCoord> = mapOf(
        0 to GridCoord(7, 6),
        1 to GridCoord(6, 7),
        2 to GridCoord(7, 8),
        3 to GridCoord(8, 7)
    )

    val BASE_SLOT_CENTERS: Map<Int, List<BoardPoint>> = mapOf(
        0 to listOf(
            BoardPoint(2.0f, 2.0f), BoardPoint(2.0f, 4.0f),
            BoardPoint(4.0f, 2.0f), BoardPoint(4.0f, 4.0f)
        ),
        1 to listOf(
            BoardPoint(2.0f, 11.0f), BoardPoint(2.0f, 13.0f),
            BoardPoint(4.0f, 11.0f), BoardPoint(4.0f, 13.0f)
        ),
        2 to listOf(
            BoardPoint(11.0f, 11.0f), BoardPoint(11.0f, 13.0f),
            BoardPoint(13.0f, 11.0f), BoardPoint(13.0f, 13.0f)
        ),
        3 to listOf(
            BoardPoint(11.0f, 2.0f), BoardPoint(11.0f, 4.0f),
            BoardPoint(13.0f, 2.0f), BoardPoint(13.0f, 4.0f)
        )
    )

    val STAR_GLOBAL_INDICES: Set<Int> = setOf(8, 21, 34, 47)
    val START_GLOBAL_INDICES: Set<Int> = setOf(0, 13, 26, 39)
    val SAFE_GLOBAL_INDICES: Set<Int> = STAR_GLOBAL_INDICES + START_GLOBAL_INDICES

    val SIX_SEAT_START_OFFSETS: IntArray = intArrayOf(0, 13, 26, 39, 52, 65)
    val SIX_STAR_GLOBAL_INDICES: Set<Int> = setOf(8, 21, 34, 47, 60, 73)
    val SIX_START_GLOBAL_INDICES: Set<Int> = setOf(0, 13, 26, 39, 52, 65)
    val SIX_SAFE_GLOBAL_INDICES: Set<Int> = SIX_STAR_GLOBAL_INDICES + SIX_START_GLOBAL_INDICES

    fun outerLoopSize(isSixPlayer: Boolean = false): Int =
        if (isSixPlayer) SIX_OUTER_LOOP_SIZE else OUTER_LOOP.size

    fun outerLastStep(isSixPlayer: Boolean = false): Int =
        if (isSixPlayer) SIX_OUTER_LAST_STEP else OUTER_LAST_STEP

    fun homeLaneStartStep(isSixPlayer: Boolean = false): Int =
        if (isSixPlayer) SIX_HOME_LANE_START_STEP else HOME_LANE_START_STEP

    fun homeLaneEndStep(isSixPlayer: Boolean = false): Int =
        if (isSixPlayer) SIX_HOME_LANE_END_STEP else HOME_LANE_END_STEP

    fun homeStep(isSixPlayer: Boolean = false): Int =
        if (isSixPlayer) SIX_HOME_STEP else HOME_STEP

    fun starGlobalIndices(isSixPlayer: Boolean = false): Set<Int> =
        if (isSixPlayer) SIX_STAR_GLOBAL_INDICES else STAR_GLOBAL_INDICES

    fun safeGlobalIndices(isSixPlayer: Boolean = false): Set<Int> =
        if (isSixPlayer) SIX_SAFE_GLOBAL_INDICES else SAFE_GLOBAL_INDICES

    fun generateRoomCode(random: Random = Random.Default): String =
        buildString(4) {
            repeat(4) { append(ROOM_CODE_ALPHABET[random.nextInt(ROOM_CODE_ALPHABET.length)]) }
        }

    fun normalizeRoomCode(raw: String): String =
        raw.trim().filter { it.isDigit() }.take(4)

    fun isValidRoomCode(code: String): Boolean =
        code.length == 4 && code.all { it.isDigit() }

    fun seatOrderForMaxPlayers(maxPlayers: Int): List<Int> = when (maxPlayers.coerceIn(2, 6)) {
        2 -> listOf(0, 2)
        3 -> listOf(0, 1, 2)
        4 -> listOf(0, 1, 2, 3)
        5 -> listOf(0, 1, 2, 3, 4)
        else -> listOf(0, 1, 2, 3, 4, 5)
    }

    fun nextAvailableSeat(maxPlayers: Int, occupiedSeats: Set<Int>): Int? =
        seatOrderForMaxPlayers(maxPlayers).firstOrNull { it !in occupiedSeats }

    fun toGlobalOuterIndex(seat: Int, relativeStep: Int, isSixPlayer: Boolean = false): Int? {
        val lastOuter = outerLastStep(isSixPlayer)
        if (relativeStep !in START_STEP..lastOuter) return null
        return if (isSixPlayer) {
            (SIX_SEAT_START_OFFSETS[seat.coerceIn(0, 5)] + relativeStep) % SIX_OUTER_LOOP_SIZE
        } else {
            (SEAT_START_OFFSETS[seat.coerceIn(0, 3)] + relativeStep) % OUTER_LOOP.size
        }
    }

    fun stepToGridCoord(seat: Int, relativeStep: Int): GridCoord? = when {
        relativeStep in START_STEP..OUTER_LAST_STEP -> {
            val global = toGlobalOuterIndex(seat, relativeStep) ?: return null
            OUTER_LOOP[global]
        }
        relativeStep in HOME_LANE_START_STEP..HOME_LANE_END_STEP -> {
            HOME_LANES[seat]?.getOrNull(relativeStep - HOME_LANE_START_STEP)
        }
        relativeStep == HOME_STEP -> HOME_CELLS[seat]
        else -> null
    }

    fun tokenBoardCenter(seat: Int, tokenIdx: Int, relativeStep: Int): BoardPoint {
        if (relativeStep == BASE_STEP) {
            return BASE_SLOT_CENTERS[seat]?.getOrNull(tokenIdx.coerceIn(0, 3))
                ?: BoardPoint(7.5f, 7.5f)
        }
        val coord = stepToGridCoord(seat, relativeStep) ?: return BoardPoint(7.5f, 7.5f)
        return BoardPoint(coord.row + 0.5f, coord.col + 0.5f)
    }

    fun seatToCanonicalCorner(seat: Int): Int = (seat + 1).mod(4)

    fun transformBoardPoint(u: Float, v: Float, steps: Int): Pair<Float, Float> = when (steps.mod(4)) {
        1 -> v to (15f - u)
        2 -> (15f - u) to (15f - v)
        3 -> (15f - v) to u
        else -> u to v
    }

    fun inverseTransformBoardPoint(u: Float, v: Float, steps: Int): Pair<Float, Float> =
        transformBoardPoint(u, v, (-steps).mod(4))

    fun boardPointToScreenCenter(
        colF: Float,
        rowF: Float,
        boardSizePx: Float,
        seatRotationDeg: Int,
        stackOffsetX: Float = 0f,
        stackOffsetY: Float = 0f
    ): Pair<Float, Float> = LudoBoardGeometry.logicalPointToScreen(
        u = colF,
        v = rowF,
        boardSizePx = boardSizePx,
        rotationSteps = (seatRotationDeg / 90).mod(4),
        stackOffsetX = stackOffsetX,
        stackOffsetY = stackOffsetY
    )

    fun screenCenterToBoardTile(
        x: Float,
        y: Float,
        boardSizePx: Float,
        seatRotationDeg: Int
    ): Pair<Int, Int> = LudoBoardGeometry.screenToBoardTile(
        x = x,
        y = y,
        boardSizePx = boardSizePx,
        rotationSteps = (seatRotationDeg / 90).mod(4)
    )

    fun tokenStackOffset(index: Int, count: Int, cellSizePx: Float): Pair<Float, Float> = when {
        count <= 1 -> 0f to 0f
        count == 2 -> if (index == 0) (-cellSizePx * 0.20f) to (-cellSizePx * 0.09f)
        else (cellSizePx * 0.20f) to (cellSizePx * 0.09f)
        count == 3 -> when (index) {
            0 -> 0f to (-cellSizePx * 0.20f)
            1 -> (-cellSizePx * 0.21f) to (cellSizePx * 0.16f)
            else -> (cellSizePx * 0.21f) to (cellSizePx * 0.16f)
        }
        count == 4 -> {
            val dx = if (index % 2 == 0) -cellSizePx * 0.20f else cellSizePx * 0.20f
            val dy = if (index < 2) -cellSizePx * 0.20f else cellSizePx * 0.20f
            dx to dy
        }
        else -> {
            val clusterRadius = cellSizePx * 0.25f
            val angle = (2.0 * PI * index / count) - PI / 4.0
            (cos(angle) * clusterRadius).toFloat() to (sin(angle) * clusterRadius).toFloat()
        }
    }

    fun hexArmAngleDeg(arm: Int, anchorSeat: Int): Double =
        90.0 + ((arm - anchorSeat.mod(6)).mod(6)) * 60.0

    fun resolveLudoTokenTap(
        tapX: Float,
        tapY: Float,
        candidates: List<LudoTapCandidate>,
        cellSizePx: Float,
        minTapRadiusPx: Float,
        isSubmittingMove: Boolean = false
    ): LudoTapResolution {
        if (isSubmittingMove) return LudoTapResolution.Ignored("isSubmittingMove")
        val hitRadiusPx = maxOf(cellSizePx * 0.72f, minTapRadiusPx)
        val movable = candidates.filter { it.isMovable }
        if (movable.isEmpty()) return LudoTapResolution.Ignored("no_movable_tokens")

        val inRange = movable
            .map { it to hypot(tapX - it.screenX, tapY - it.screenY) }
            .filter { (_, dist) -> dist <= hitRadiusPx }
            .sortedWith(compareBy<Pair<LudoTapCandidate, Float>> { it.second }.thenBy { it.first.tokenId })
        if (inRange.isEmpty()) return LudoTapResolution.Ignored("out_of_radius")

        val closest = inRange.first()
        val ambiguousBandPx = maxOf(cellSizePx * 0.28f, 1f)
        val closeCompetitors = inRange.filter { (_, dist) -> dist <= closest.second + ambiguousBandPx }
        val distinctOutcomes = closeCompetitors.map { (c, _) -> c.pos to c.destinationPos }.toSet()
        if (distinctOutcomes.size > 1) {
            return LudoTapResolution.Ambiguous(
                closeCompetitors.distinctBy { (c, _) -> c.pos to c.destinationPos }.map { it.first }
            )
        }
        return LudoTapResolution.Move(closest.first.tokenId, closest.second)
    }

    fun computeStepPath(fromStep: Int, toStep: Int): List<Int> {
        if (fromStep == toStep) return listOf(toStep)
        if (fromStep == BASE_STEP && toStep == START_STEP) return listOf(BASE_STEP, START_STEP)
        if (toStep == BASE_STEP && fromStep >= START_STEP) {
            val reverse = mutableListOf<Int>()
            val stride = (fromStep / 7).coerceAtLeast(1)
            var cur = fromStep
            while (cur > 0) {
                reverse.add(cur)
                cur -= stride
            }
            reverse.add(START_STEP)
            reverse.add(BASE_STEP)
            return reverse
        }
        return if (toStep > fromStep) (fromStep..toStep).toList() else (fromStep downTo toStep).toList()
    }

    fun isSafeGlobalTile(globalIndex: Int, isSixPlayer: Boolean = false): Boolean =
        globalIndex in safeGlobalIndices(isSixPlayer)

    fun isSeatFinished(
        tokens: Map<Int, List<Int>>,
        seat: Int,
        tokensToWin: Int = TOKENS_PER_SEAT,
        isSixPlayer: Boolean = false
    ): Boolean {
        val seatTokens = tokens[seat] ?: return false
        val maxPossible = seatTokens.size.coerceAtLeast(1)
        val required = tokensToWin.coerceIn(1, maxPossible)
        val goal = homeStep(isSixPlayer)
        return seatTokens.count { it == goal } >= required
    }

    fun nextActiveSeat(
        currentSeat: Int,
        activeSeats: List<Int>,
        finishOrder: List<Int>,
        rules: LudoRulesConfig = LudoRulesConfig.CLASSIC
    ): Int {
        val sorted = activeSeats.distinct().sorted()
        if (sorted.isEmpty()) return currentSeat
        val unfinished = sorted.filter { it !in finishOrder }
        if (unfinished.isEmpty()) return currentSeat
        if (rules.teamMode2v2 && sorted.containsAll(listOf(0, 1, 2, 3))) {
            val eligible = sorted.filter { s ->
                s !in finishOrder || (rules.partnerSeatOf(s)?.let { it !in finishOrder } == true)
            }
            if (eligible.isNotEmpty()) {
                return eligible.firstOrNull { it > currentSeat } ?: eligible.first()
            }
        }
        return unfinished.firstOrNull { it > currentSeat } ?: unfinished.first()
    }

    fun effectiveControllableSeat(
        tokens: Map<Int, List<Int>>,
        seat: Int,
        finishOrder: List<Int>,
        rules: LudoRulesConfig,
        isSixPlayer: Boolean = false
    ): Int {
        if (!rules.teamMode2v2 || isSixPlayer) return seat
        val partner = rules.partnerSeatOf(seat) ?: return seat
        val seatFinished = seat in finishOrder ||
            isSeatFinished(tokens, seat, rules.tokensPerPlayer, isSixPlayer)
        val partnerFinished = partner in finishOrder ||
            isSeatFinished(tokens, partner, rules.tokensPerPlayer, isSixPlayer)
        return if (seatFinished && !partnerFinished) partner else seat
    }

    fun isExitRoll(dice: Int, exitOnOneOrSix: Boolean = false): Boolean =
        dice == 6 || (exitOnOneOrSix && dice == 1)

    fun canTokenMove(
        step: Int,
        dice: Int,
        isSixPlayer: Boolean = false,
        exitOnOneOrSix: Boolean = false
    ): Boolean {
        if (dice !in 1..6) return false
        val laneEnd = homeLaneEndStep(isSixPlayer)
        val goal = homeStep(isSixPlayer)
        return when {
            step == BASE_STEP -> isExitRoll(dice, exitOnOneOrSix)
            step in START_STEP..laneEnd -> step + dice <= goal
            else -> false
        }
    }

    fun isBlockedByOpponentWall(
        tokens: Map<Int, List<Int>>,
        movingSeat: Int,
        fromStep: Int,
        toStep: Int,
        isSixPlayer: Boolean = false,
        rules: LudoRulesConfig = LudoRulesConfig.CLASSIC,
        excludedSeats: Set<Int> = emptySet()
    ): Boolean {
        if (rules.safeBlocks != SafeBlockMode.BLOCKADE) return false
        val lastOuter = outerLastStep(isSixPlayer)
        val checkStart = if (fromStep == BASE_STEP) START_STEP else fromStep + 1
        val checkEnd = minOf(toStep, lastOuter)
        if (checkStart > checkEnd) return false

        for (step in checkStart..checkEnd) {
            val gIdx = toGlobalOuterIndex(movingSeat, step, isSixPlayer) ?: continue
            for ((oppSeat, oppTokens) in tokens) {
                if (oppSeat == movingSeat || oppSeat in excludedSeats) continue
                if (rules.areTeammates(movingSeat, oppSeat)) continue
                val stackCount = oppTokens.count { s ->
                    toGlobalOuterIndex(oppSeat, s, isSixPlayer) == gIdx
                }
                if (stackCount >= 2) return true
            }
        }
        return false
    }

    fun computeMovableTokens(
        tokens: List<Int>,
        dice: Int,
        isSixPlayer: Boolean = false,
        exitOnOneOrSix: Boolean = false
    ): List<Int> {
        if (dice !in 1..6) return emptyList()
        val laneEnd = homeLaneEndStep(isSixPlayer)
        val goal = homeStep(isSixPlayer)
        return tokens.indices.filter { idx ->
            val pos = tokens[idx]
            when {
                pos == BASE_STEP -> isExitRoll(dice, exitOnOneOrSix)
                pos in START_STEP..laneEnd -> pos + dice <= goal
                else -> false
            }
        }
    }

    fun getValidTokenIndices(
        game: LudoGameState,
        seat: Int,
        dice: Int,
        isSixPlayer: Boolean = false,
        rules: LudoRulesConfig = LudoRulesConfig.CLASSIC,
        excludedSeats: Set<Int> = emptySet()
    ): List<Int> {
        val controlSeat = effectiveControllableSeat(game.tokens, seat, game.finishOrder, rules, isSixPlayer)
        val seatTokens = game.tokensForSeat(controlSeat)
        val raw = computeMovableTokens(seatTokens, dice, isSixPlayer, rules.exitOnOneOrSix)
        if (rules.safeBlocks != SafeBlockMode.BLOCKADE) return raw
        return raw.filter { idx ->
            val fromStep = seatTokens[idx]
            val toStep = if (fromStep == BASE_STEP) START_STEP else fromStep + dice
            !isBlockedByOpponentWall(game.tokens, controlSeat, fromStep, toStep, isSixPlayer, rules, excludedSeats)
        }
    }

    fun findCapturableOpponent(
        tokens: Map<Int, List<Int>>,
        movingSeat: Int,
        targetStep: Int,
        shieldedSeats: Set<Int> = emptySet(),
        isSixPlayer: Boolean = false,
        excludedSeats: Set<Int> = emptySet(),
        rules: LudoRulesConfig = LudoRulesConfig.CLASSIC
    ): Pair<Int, Int>? {
        val targetGlobal = toGlobalOuterIndex(movingSeat, targetStep, isSixPlayer) ?: return null
        if (isSafeGlobalTile(targetGlobal, isSixPlayer)) return null

        for ((oppSeat, oppTokens) in tokens) {
            if (oppSeat == movingSeat) continue
            if (rules.areTeammates(movingSeat, oppSeat)) continue
            if (oppSeat in shieldedSeats || oppSeat in excludedSeats) continue
            val matchingIndices = oppTokens.indices.filter { idx ->
                toGlobalOuterIndex(oppSeat, oppTokens[idx], isSixPlayer) == targetGlobal
            }
            if (matchingIndices.size == 1) return oppSeat to matchingIndices.first()
        }
        return null
    }

    fun progressScore(
        tokens: Map<Int, List<Int>>,
        seat: Int,
        isSixPlayer: Boolean = false
    ): Int {
        val goal = homeStep(isSixPlayer)
        return tokens[seat].orEmpty().sumOf { step ->
            when {
                step == BASE_STEP -> 0
                step >= goal -> goal + 1
                step >= START_STEP -> step + 1
                else -> 0
            }
        }
    }

    fun isInEndgame(
        tokens: Map<Int, List<Int>>,
        seat: Int,
        isSixPlayer: Boolean = false
    ): Boolean {
        val seatTokens = tokens[seat] ?: return false
        if (seatTokens.isEmpty()) return false
        val goal = homeStep(isSixPlayer)
        val laneStart = homeLaneStartStep(isSixPlayer)
        val finishedCount = seatTokens.count { it >= goal }
        val inHomeLane = seatTokens.any { it in laneStart until goal }
        val nearFinish = seatTokens.any { it in (goal - 5) until goal }
        return finishedCount >= (seatTokens.size - 1).coerceAtLeast(1) || inHomeLane || nearFinish
    }

    fun leaderSeatByProgress(
        tokens: Map<Int, List<Int>>,
        activeSeats: List<Int>,
        isSixPlayer: Boolean = false
    ): Int? {
        val distinct = activeSeats.distinct()
        if (distinct.size < 2) return null
        val ranked = distinct.map { it to progressScore(tokens, it, isSixPlayer) }.sortedByDescending { it.second }
        return if (ranked[0].second > 0 && ranked[0].second > ranked[1].second) ranked[0].first else null
    }

    data class RollOutcome(
        val nextState: LudoGameState,
        val validTokenIndices: List<Int>,
        val wasTripleSix: Boolean
    )

    fun applyRoll(
        game: LudoGameState,
        seat: Int,
        dice: Int,
        activeSeats: List<Int>,
        nowMs: Long,
        ignoreTripleSixPenalty: Boolean = false,
        isSixPlayer: Boolean = false,
        rules: LudoRulesConfig = LudoRulesConfig.CLASSIC,
        excludedSeats: Set<Int> = emptySet(),
        turnDurationMs: Long = if (game.turnDurationMs > 0L) game.turnDurationMs else TURN_DURATION_MS
    ): RollOutcome? {
        if (game.phase != LudoGamePhase.ROLL || game.turnSeat != seat || dice !in 1..6) return null
        val nextSeq = maxOf(game.seq, game.actionSeq) + 1L
        val updatedSixesMap = if (dice == 6) {
            game.sixes + (seat to ((game.sixes[seat] ?: 0) + 1))
        } else {
            game.sixes
        }

        if (rules.tripleSixRule == TripleSixRule.FORFEIT_TURN &&
            !ignoreTripleSixPenalty &&
            game.consecutiveSixes >= 2 &&
            dice == 6
        ) {
            val nextTurn = nextActiveSeat(seat, activeSeats, game.finishOrder, rules)
            val forfeited = game.copy(
                seq = nextSeq,
                actionSeq = nextSeq,
                turnSeat = nextTurn,
                phase = LudoGamePhase.ROLL,
                diceValue = 0,
                consecutiveSixes = 0,
                turnStartedAt = nowMs,
                turnExpiresAt = nowMs + turnDurationMs,
                turnDurationMs = turnDurationMs,
                sixes = updatedSixesMap,
                usedCardThisTurn = false,
                nudgeAppliedThisTurn = false,
                twinDiceActive = false,
                pendingTwinDice = emptyList(),
                lastAction = LudoLastAction(seq = nextSeq, type = LudoActionType.TRIPLE_SIX, seat = seat, dice = dice)
            )
            return RollOutcome(forfeited, emptyList(), wasTripleSix = true)
        }

        val nextSixes = if (dice == 6) (game.consecutiveSixes + 1).coerceAtMost(2) else 0
        val valid = getValidTokenIndices(game, seat, dice, isSixPlayer, rules, excludedSeats)
        val updated = game.copy(
            seq = nextSeq,
            actionSeq = nextSeq,
            turnSeat = seat,
            phase = LudoGamePhase.MOVE,
            diceValue = dice,
            consecutiveSixes = nextSixes,
            turnStartedAt = if (game.turnStartedAt > 0L) game.turnStartedAt else nowMs,
            turnExpiresAt = if (game.turnExpiresAt > 0L) game.turnExpiresAt else nowMs + turnDurationMs,
            turnDurationMs = turnDurationMs,
            sixes = updatedSixesMap,
            pendingTwinDice = emptyList(),
            lastAction = LudoLastAction(seq = nextSeq, type = LudoActionType.ROLL, seat = seat, dice = dice)
        )
        return RollOutcome(updated, valid, wasTripleSix = false)
    }

    fun applySkipNoMoves(
        game: LudoGameState,
        activeSeats: List<Int>,
        nowMs: Long,
        isSixPlayer: Boolean = false,
        rules: LudoRulesConfig = LudoRulesConfig.CLASSIC,
        excludedSeats: Set<Int> = emptySet(),
        turnDurationMs: Long = if (game.turnDurationMs > 0L) game.turnDurationMs else TURN_DURATION_MS
    ): LudoGameState? {
        if (game.phase != LudoGamePhase.MOVE) return null
        val seat = game.turnSeat
        if (getValidTokenIndices(game, seat, game.diceValue, isSixPlayer, rules, excludedSeats).isNotEmpty()) return null

        val nextSeq = maxOf(game.seq, game.actionSeq) + 1L
        val nextTurn = nextActiveSeat(seat, activeSeats, game.finishOrder, rules)
        return game.copy(
            seq = nextSeq,
            actionSeq = nextSeq,
            turnSeat = nextTurn,
            phase = LudoGamePhase.ROLL,
            diceValue = 0,
            consecutiveSixes = 0,
            turnStartedAt = nowMs,
            turnExpiresAt = nowMs + turnDurationMs,
            turnDurationMs = turnDurationMs,
            usedCardThisTurn = false,
            nudgeAppliedThisTurn = false,
            twinDiceActive = false,
            pendingTwinDice = emptyList(),
            lastAction = LudoLastAction(seq = nextSeq, type = LudoActionType.SKIP, seat = seat, dice = game.diceValue)
        )
    }

    data class MoveOutcome(
        val nextState: LudoGameState,
        val captured: Boolean,
        val reachedHome: Boolean,
        val seatFinishedNow: Boolean,
        val matchFinished: Boolean
    )

    fun applyMove(
        game: LudoGameState,
        seat: Int,
        tokenIdx: Int,
        activeSeats: List<Int>,
        nowMs: Long,
        shieldedSeats: Set<Int> = emptySet(),
        grantExtraTurnOverride: Boolean = false,
        tokensToWin: Int = TOKENS_PER_SEAT,
        isSixPlayer: Boolean = false,
        excludedSeats: Set<Int> = emptySet(),
        rules: LudoRulesConfig = LudoRulesConfig.CLASSIC,
        turnDurationMs: Long = if (game.turnDurationMs > 0L) game.turnDurationMs else TURN_DURATION_MS
    ): MoveOutcome? {
        if (game.phase != LudoGamePhase.MOVE || game.turnSeat != seat) return null
        val dice = game.diceValue
        val controlSeat = effectiveControllableSeat(game.tokens, seat, game.finishOrder, rules, isSixPlayer)
        val seatTokens = game.tokensForSeat(controlSeat)
        if (tokenIdx !in seatTokens.indices) return null

        val fromStep = seatTokens[tokenIdx]
        if (fromStep == BASE_STEP && !isExitRoll(dice, rules.exitOnOneOrSix)) return null
        if (!canTokenMove(fromStep, dice, isSixPlayer, rules.exitOnOneOrSix)) return null

        val goal = homeStep(isSixPlayer)
        val toStep = if (fromStep == BASE_STEP) START_STEP else fromStep + dice
        if (isBlockedByOpponentWall(game.tokens, controlSeat, fromStep, toStep, isSixPlayer, rules, excludedSeats)) {
            return null
        }

        val mutableTokens = game.tokens.mapValues { it.value.toMutableList() }.toMutableMap()
        val updatedSeatTokens = mutableTokens.getOrPut(controlSeat) {
            MutableList(seatTokens.size.coerceAtLeast(2)) { BASE_STEP }
        }
        updatedSeatTokens[tokenIdx] = toStep

        val captureTarget = findCapturableOpponent(
            tokens = mutableTokens.mapValues { it.value.toList() },
            movingSeat = controlSeat,
            targetStep = toStep,
            shieldedSeats = shieldedSeats,
            isSixPlayer = isSixPlayer,
            excludedSeats = excludedSeats,
            rules = rules
        )
        var capturedSeat = -1
        var capturedTokenIdx = -1
        if (captureTarget != null) {
            capturedSeat = captureTarget.first
            capturedTokenIdx = captureTarget.second
            mutableTokens[capturedSeat]?.set(capturedTokenIdx, BASE_STEP)
        }

        val captured = captureTarget != null
        val reachedHome = toStep == goal
        val finalTokens = mutableTokens.mapValues { it.value.toList() }
        val updatedFinishOrder = game.finishOrder.toMutableList()
        val effectiveTokensToWin = if (rules.tokensPerPlayer <= 2) minOf(tokensToWin, 2) else tokensToWin
        val seatFinishedNow = isSeatFinished(finalTokens, controlSeat, effectiveTokensToWin, isSixPlayer) &&
            controlSeat !in updatedFinishOrder
        if (seatFinishedNow) updatedFinishOrder.add(controlSeat)

        val sortedActive = activeSeats.sorted()
        val remainingUnfinished = sortedActive.filter { it !in updatedFinishOrder }
        val partnerOfControlled = rules.partnerSeatOf(controlSeat)
        val teamWon = rules.teamMode2v2 &&
            partnerOfControlled != null &&
            controlSeat in updatedFinishOrder &&
            partnerOfControlled in updatedFinishOrder

        val matchFinished = when {
            sortedActive.size <= 1 -> true
            teamWon -> true
            rules.finishMode == FinishMode.FIRST_ONLY && !rules.teamMode2v2 && seatFinishedNow -> true
            else -> remainingUnfinished.size <= 1
        }
        if (matchFinished) {
            remainingUnfinished.forEach { if (it !in updatedFinishOrder) updatedFinishOrder.add(it) }
        }

        val canContinueTurn = !matchFinished &&
            (!seatFinishedNow || (rules.teamMode2v2 && controlSeat != seat))
        val grantExtraTurn = canContinueTurn &&
            (dice == 6 ||
                (captured && rules.bonusOnCapture) ||
                (reachedHome && rules.bonusOnHome) ||
                grantExtraTurnOverride)
        val nextTurnSeat = if (matchFinished || grantExtraTurn) {
            seat
        } else {
            nextActiveSeat(seat, sortedActive, updatedFinishOrder, rules)
        }

        val nextSeq = maxOf(game.seq, game.actionSeq) + 1L
        val nextConsecutiveSixes = if (grantExtraTurn && dice == 6) game.consecutiveSixes else 0
        val actionType = if (captured) LudoActionType.CAPTURE else LudoActionType.MOVE
        val updatedCaptures = if (captured) {
            game.captures + (controlSeat to ((game.captures[controlSeat] ?: 0) + 1))
        } else {
            game.captures
        }

        val nextState = game.copy(
            seq = nextSeq,
            actionSeq = nextSeq,
            turnSeat = nextTurnSeat,
            phase = if (matchFinished) LudoGamePhase.FINISHED else LudoGamePhase.ROLL,
            diceValue = 0,
            consecutiveSixes = nextConsecutiveSixes,
            turnStartedAt = nowMs,
            turnExpiresAt = nowMs + turnDurationMs,
            turnDurationMs = turnDurationMs,
            tokens = finalTokens,
            captures = updatedCaptures,
            usedCardThisTurn = false,
            nudgeAppliedThisTurn = false,
            twinDiceActive = false,
            pendingTwinDice = emptyList(),
            lastAction = LudoLastAction(
                seq = nextSeq,
                type = actionType,
                seat = controlSeat,
                tokenIdx = tokenIdx,
                fromStep = fromStep,
                toStep = toStep,
                capturedSeat = capturedSeat,
                capturedTokenIdx = capturedTokenIdx,
                dice = dice
            ),
            finishOrder = updatedFinishOrder
        )
        return MoveOutcome(nextState, captured, reachedHome, seatFinishedNow, matchFinished)
    }

    fun selectLudoCardForPlayer(
        tokens: Map<Int, List<Int>>,
        seat: Int,
        roomSeed: Long,
        seq: Long,
        wasJustCut: Boolean = false,
        allowTwinDice: Boolean = false
    ): LudoTacticalCard {
        val hasYardToken = tokens[seat].orEmpty().any { it == BASE_STEP }
        val pool = when {
            allowTwinDice && hasYardToken && wasJustCut -> listOf(
                LudoTacticalCard.REVENGE_DEPLOY,
                LudoTacticalCard.REVENGE_DEPLOY,
                LudoTacticalCard.TWIN_DICE,
                LudoTacticalCard.TACTICAL_NUDGE
            )
            allowTwinDice && hasYardToken -> listOf(
                LudoTacticalCard.TWIN_DICE,
                LudoTacticalCard.TACTICAL_NUDGE,
                LudoTacticalCard.REVENGE_DEPLOY
            )
            allowTwinDice -> listOf(
                LudoTacticalCard.TWIN_DICE,
                LudoTacticalCard.TACTICAL_NUDGE
            )
            hasYardToken && wasJustCut -> listOf(
                LudoTacticalCard.REVENGE_DEPLOY,
                LudoTacticalCard.REVENGE_DEPLOY,
                LudoTacticalCard.TACTICAL_NUDGE
            )
            hasYardToken -> listOf(
                LudoTacticalCard.TACTICAL_NUDGE,
                LudoTacticalCard.REVENGE_DEPLOY
            )
            else -> listOf(LudoTacticalCard.TACTICAL_NUDGE)
        }
        val mixed = mixSeed(roomSeed, seq + seat * 31L)
        return pool[Math.floorMod(mixed, pool.size.toLong()).toInt()]
    }

    private fun mixSeed(seed: Long, salt: Long): Long {
        var z = seed xor (salt * -0x61c8864680b583ebL)
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }

    fun applyMomentumAndCard(
        game: LudoGameState,
        uid: String,
        seat: Int,
        gain: Int,
        isSixPlayer: Boolean,
        rules: LudoRulesConfig,
        wasJustCut: Boolean = false
    ): Pair<LudoGameState, LudoTacticalCard?> {
        if (gain <= 0 || uid.isBlank() ||
            rules.mode != LudoMode.ALPHA ||
            rules.ruleset != ArenaRuleset.DYNAMIC_ARENA ||
            !rules.momentumCardsEnabled ||
            isInEndgame(game.tokens, seat, isSixPlayer)
        ) {
            return game to null
        }
        val cur = game.momentum[uid] ?: 0
        val updatedVal = applyMomentumGain(cur, gain)
        val hasCard = !game.readyCard[uid].isNullOrBlank()
        return if (updatedVal >= ArenaBalanceConstants.MOMENTUM_CARD_THRESHOLD && !hasCard) {
            val dealt = selectLudoCardForPlayer(
                tokens = game.tokens,
                seat = seat,
                roomSeed = game.roomSeed,
                seq = maxOf(game.seq, game.actionSeq),
                wasJustCut = wasJustCut,
                allowTwinDice = rules.isTwinsEnabled
            )
            game.copy(
                momentum = game.momentum + (uid to 0),
                readyCard = game.readyCard + (uid to dealt.wire)
            ) to dealt
        } else {
            game.copy(momentum = game.momentum + (uid to updatedVal)) to null
        }
    }

    fun enrichMoveOutcomeWithArenaTwists(
        preGame: LudoGameState,
        outcome: MoveOutcome,
        moverSeat: Int,
        moverUid: String,
        victimUid: String?,
        activeSeats: List<Int>,
        isSixPlayer: Boolean,
        rules: LudoRulesConfig
    ): LudoGameState {
        val action = outcome.nextState.lastAction
        val dynamicEnabled = rules.mode == LudoMode.ALPHA && rules.ruleset == ArenaRuleset.DYNAMIC_ARENA
        val moverInEndgame = isInEndgame(preGame.tokens, moverSeat, isSixPlayer)
        val preLeader = leaderSeatByProgress(preGame.tokens, activeSeats, isSixPlayer)
        val preMoverScore = progressScore(preGame.tokens, moverSeat, isSixPlayer)
        val preLeaderScore = preLeader?.let { progressScore(preGame.tokens, it, isSixPlayer) } ?: 0

        val isBountyCut = dynamicEnabled &&
            rules.bountyCutEnabled &&
            outcome.captured &&
            !moverInEndgame &&
            preLeader != null &&
            action.capturedSeat == preLeader

        val grantsArenaBonus = !outcome.matchFinished && isBountyCut
        var state = outcome.nextState.copy(
            roomSeed = preGame.roomSeed,
            roundNumber = preGame.roundNumber,
            hotTileGlobalIdx = -1,
            hotTileExpiresRound = 0,
            turnSeat = if (grantsArenaBonus) moverSeat else outcome.nextState.turnSeat,
            consecutiveSixes = if (grantsArenaBonus && action.dice == 6) preGame.consecutiveSixes else outcome.nextState.consecutiveSixes
        )

        var newCutStreak = 0
        if (outcome.captured && moverUid.isNotBlank()) {
            newCutStreak = (preGame.cutStreak[moverUid] ?: 0) + 1
            state = state.copy(cutStreak = state.cutStreak + (moverUid to newCutStreak))
            if (isBountyCut) {
                val nextBounty = (state.bountyCuts[moverUid] ?: 0) + 1
                state = state.copy(
                    bountyCuts = state.bountyCuts + (moverUid to nextBounty),
                    matchStats = state.matchStats.copy(bountyCuts = state.matchStats.bountyCuts + (moverUid to nextBounty))
                )
            }
        } else if (moverUid.isNotBlank()) {
            state = state.copy(cutStreak = state.cutStreak + (moverUid to 0))
        }

        var drama = ""
        val isTrailing = preLeader != null && preLeader != moverSeat && preMoverScore < preLeaderScore
        if (dynamicEnabled && rules.momentumCardsEnabled) {
            val moverGain = momentumGainLudo(
                bountyCutMade = isBountyCut,
                cutMade = outcome.captured && !isBountyCut,
                isTrailing = isTrailing,
                rolledLow = action.dice in 1..2,
                cutStreakBonus = outcome.captured && newCutStreak >= 2,
                inEndgame = moverInEndgame
            )
            val (afterMover, moverCard) = applyMomentumAndCard(state, moverUid, moverSeat, moverGain, isSixPlayer, rules)
            state = afterMover

            var victimCard: LudoTacticalCard? = null
            if (outcome.captured && !victimUid.isNullOrBlank()) {
                val victimInEndgame = isInEndgame(preGame.tokens, action.capturedSeat, isSixPlayer)
                val victimGain = momentumGainLudo(wasCutByEnemy = true, inEndgame = victimInEndgame)
                val (afterVictim, vCard) = applyMomentumAndCard(
                    state, victimUid, action.capturedSeat, victimGain, isSixPlayer, rules, wasJustCut = true
                )
                state = afterVictim
                victimCard = vCard
            }

            drama = when {
                isBountyCut -> "BOUNTY CUT! 🎯"
                outcome.captured && newCutStreak >= 3 -> "UNSTOPPABLE! 🔥"
                outcome.captured && newCutStreak == 2 -> "DOUBLE CUT! 🔥"
                moverCard != null && isTrailing -> "COMEBACK SURGE ⚡"
                victimCard != null -> "COMEBACK SURGE ⚡"
                else -> ""
            }
        }

        val turnAdvanced = !outcome.matchFinished && state.turnSeat != moverSeat
        if (turnAdvanced && state.turnSeat <= moverSeat) {
            state = state.copy(roundNumber = preGame.roundNumber + 1, hotTileGlobalIdx = -1, hotTileExpiresRound = 0)
        }
        if (drama.isNotBlank()) {
            state = state.copy(dramaBanner = drama, dramaBannerSeq = preGame.dramaBannerSeq + 1L)
        }
        return state
    }
}
