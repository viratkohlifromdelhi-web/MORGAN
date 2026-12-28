package com.example.ludo

import java.security.SecureRandom

/**
 * Shared player-count-aware (2P–6P) pacing plan builder used by both [DirectorLudoDiceEngine]
 * and [PlotTwistLudoDiceEngine]. Keeps one single auditable source of truth with zero
 * double-boosting across layers.
 */
object LudoPacingEvaluator {

    data class RollPlan(
        val multipliers: DoubleArray,
        val urgentFaces: Set<Int>,
        val flavorTag: String,
        val assistedDelta: Int
    )

    fun buildRollPlan(
        game: LudoGameState,
        seat: Int,
        uid: String,
        activeSeats: List<Int>,
        activeUids: List<String> = emptyList(),
        shieldedSeats: Set<Int> = emptySet(),
        isSixPlayer: Boolean = false,
        isPlotTwist: Boolean = false
    ): RollPlan {
        val neutral = DoubleArray(7) { 1.0 }
        val cleanSeats = activeSeats.distinct().ifEmpty { listOf(seat) }
        val playerCount = cleanSeats.size.coerceIn(2, 6)
        val bigBoard = isSixPlayer || playerCount >= 5
        val profile = LudoPacingProfile.forPlayerCount(playerCount, isSixPlayerBoard = bigBoard)
        val blockSix = game.consecutiveSixes >= 2
        val forcedBlockedFace = if (blockSix) 6 else null

        val myRollCount = game.rngState.playerRollCount[uid] ?: 0
        // Keep opening rolls 1..2 pure and natural across all player counts.
        if (myRollCount < profile.openingGraceRolls) {
            return RollPlan(neutral, emptySet(), "", 0)
        }

        val homeStep = LudoEngine.homeStep(bigBoard)
        val homeLaneStart = LudoEngine.homeLaneStartStep(bigBoard)
        val homeLaneEnd = LudoEngine.homeLaneEndStep(bigBoard)
        val outerLast = LudoEngine.outerLastStep(bigBoard)
        val safeIndices = LudoEngine.safeGlobalIndices(bigBoard)

        val myTokens = game.tokensForSeat(seat)
        val myUnfinished = myTokens.filter { it < homeStep }
        val inHomeStretchEndgame = myUnfinished.isNotEmpty() &&
            myUnfinished.all { it in homeLaneStart..homeLaneEnd }
        val activeTokensOut = myTokens.count { it in LudoEngine.START_STEP..homeLaneEnd }
        val hasBaseToken = myTokens.any { it == LudoEngine.BASE_STEP }
        val allUnfinishedInBase = hasBaseToken && activeTokensOut == 0
        val isDecisiveLead = LudoUniversalFairnessGuard.isDecisiveLead(
            game = game,
            seat = seat,
            activeSeats = cleanSeats,
            leadStepsThreshold = profile.decisiveLeadSteps,
            isSixPlayer = bigBoard
        )
        val opponentFinishing = LudoUniversalFairnessGuard.isAnyOpponentInHomeStretchEndgame(
            game = game,
            seat = seat,
            activeSeats = cleanSeats,
            isSixPlayer = bigBoard
        )

        val validFaces = (1..6).filter { d ->
            d != forcedBlockedFace && LudoEngine.getValidTokenIndices(game, seat, d, bigBoard).isNotEmpty()
        }

        // Priority A: Graduated home-stretch exact-roll stall breaker.
        if (inHomeStretchEndgame && validFaces.isNotEmpty()) {
            val homeStall = game.rngState.homeStretchStallTurns[uid] ?: 0
            val targetProb = profile.homeStretchExactTargetProbability(
                stallTurns = homeStall,
                validFaceCount = validFaces.size,
                isDecisiveLead = isDecisiveLead
            )
            if (targetProb != null) {
                val mults = liftMultipliersSubset(neutral, validFaces, targetProb, forcedBlockedFace)
                return RollPlan(mults, validFaces.toSet(), "STALL_BREAKER", 1)
            }
        }

        // Priority B: Progressive yard-unlock pity when 0 active tokens are on the board.
        val rollsSinceSix = game.rngState.rollsSinceSix[uid] ?: (game.pity[uid] ?: 0)
        if (allUnfinishedInBase && !blockSix) {
            val targetSix = profile.unlockSixTargetProbability(
                rollsWithoutSix = rollsSinceSix,
                activeTokensOut = 0,
                plotTwistExtra = if (isPlotTwist) 0.05 else 0.0
            )
            if (targetSix != null) {
                val mults = liftMultipliersSubset(neutral, listOf(6), targetSix, forcedBlockedFace)
                return RollPlan(mults, setOf(6), "UNLOCK_BOOST", 1)
            }
        }

        // Priority B2: Non-endgame consecutive invalid-turn anti-softlock.
        val invalidStreak = game.rngState.consecutiveInvalidTurns[uid] ?: 0
        if (!inHomeStretchEndgame && validFaces.isNotEmpty()) {
            val invalidTarget = profile.invalidTurnTargetProbability(invalidStreak, isDecisiveLead)
            if (invalidTarget != null) {
                val mults = liftMultipliersSubset(neutral, validFaces, invalidTarget, forcedBlockedFace)
                val tag = if (validFaces == listOf(6)) "UNLOCK_BOOST" else "STALL_BREAKER"
                return RollPlan(mults, validFaces.toSet(), tag, 1)
            }
        }

        // Priority C: Organic Boltzmann excitement, tension, anti-runaway & comeback weighting.
        val modeScale = if (isPlotTwist) 1.30 else 1.0
        val quietScale = if (game.rngState.quietBoardTurns >= profile.quietBoardTurnsThreshold) 1.35 else 1.0
        val utility = DoubleArray(7) { 0.0 }

        val activeUnfinishedSeats = cleanSeats.filter { it !in game.finishOrder }
        val myProg = LudoUniversalFairnessGuard.normalizedProgress(myTokens, homeStep)
        val otherProgs = activeUnfinishedSeats
            .filter { it != seat }
            .map { LudoUniversalFairnessGuard.normalizedProgress(game.tokensForSeat(it), homeStep) }
        val leaderProg = maxOf(myProg, otherProgs.maxOrNull() ?: 0.0)
        val runnerUpProg = otherProgs.maxOrNull() ?: 0.0

        val totalRolls = game.rngState.totalMatchRolls
        val isRunawayLeader = totalRolls >= profile.comebackMinTotalRolls &&
            otherProgs.isNotEmpty() &&
            (myProg - runnerUpProg) >= profile.leaderSoftenGap
        val isTrailing = !opponentFinishing &&
            totalRolls >= profile.comebackMinTotalRolls &&
            otherProgs.isNotEmpty() &&
            (leaderProg - myProg) >= profile.comebackProgressGap

        val resolvedUids = if (activeUids.size >= 2) activeUids else cleanSeats.map { "seat_$it" }
        val mySixes = game.rngState.sixCount[uid] ?: (game.sixes[seat] ?: 0)
        val otherSixCounts = resolvedUids.filter { it != uid }.map { game.rngState.sixCount[it] ?: 0 }
        val avgOtherSixes = if (otherSixCounts.isNotEmpty()) otherSixCounts.average() else mySixes.toDouble()
        val campedTurns = game.rngState.campedStarTurns[uid] ?: 0

        var hasCaptureFace = false
        var hasEscapeFace = false
        var hasHomeFace = false
        val excludedSeats = game.tokens.keys.filter { it !in cleanSeats }.toSet()

        for (d in 1..6) {
            if (d == forcedBlockedFace) continue
            var faceCapture = false
            var faceEscape = false
            var faceHome = false
            var faceSafeStar = false

            for (step in myTokens) {
                if (!LudoEngine.canTokenMove(step, d, bigBoard)) continue
                val toStep = if (step == LudoEngine.BASE_STEP) LudoEngine.START_STEP else step + d
                if (toStep == homeStep) {
                    faceHome = true
                    continue
                }
                if (LudoEngine.findCapturableOpponent(
                        tokens = game.tokens,
                        movingSeat = seat,
                        targetStep = toStep,
                        shieldedSeats = shieldedSeats,
                        isSixPlayer = bigBoard,
                        excludedSeats = excludedSeats
                    ) != null
                ) {
                    faceCapture = true
                }
                val inDangerNow = step in LudoEngine.START_STEP..outerLast &&
                    LudoEngine.isTokenInDanger(game.tokens, seat, step, bigBoard, excludedSeats)
                val targetGlobal = LudoEngine.toGlobalOuterIndex(seat, toStep, bigBoard)
                val targetSafe = toStep >= homeLaneStart || (targetGlobal != null && targetGlobal in safeIndices)
                val targetStillInDanger = toStep in LudoEngine.START_STEP..outerLast &&
                    !targetSafe &&
                    LudoEngine.isTokenInDanger(game.tokens, seat, toStep, bigBoard, excludedSeats)

                if (inDangerNow && (targetSafe || !targetStillInDanger)) {
                    faceEscape = true
                } else if (inDangerNow && targetGlobal != null && targetGlobal in safeIndices && campedTurns < 2) {
                    faceSafeStar = true
                }
            }

            if (faceCapture) {
                val leaderCapScale = if (isRunawayLeader) 0.70 else 1.0
                utility[d] += profile.captureUtility * modeScale * quietScale * leaderCapScale
                hasCaptureFace = true
            }
            if (faceEscape) {
                utility[d] += profile.escapeUtility * modeScale
                hasEscapeFace = true
            }
            if (faceHome) {
                utility[d] += profile.homeFinishUtility * modeScale
                hasHomeFace = true
            }
            if (faceSafeStar) {
                utility[d] += profile.safeStarUtility * modeScale
            }
            if (game.rngState.quietBoardTurns >= profile.quietBoardTurnsThreshold && d >= 4 && activeTokensOut > 0) {
                utility[d] += 0.08 * modeScale
            }
        }

        // Gentle multi-piece deployment curve when 1–2 active tokens are out and more wait in base.
        if (!blockSix && !opponentFinishing && hasBaseToken && activeTokensOut in 1..2 &&
            rollsSinceSix >= profile.multiPieceDroughtStart
        ) {
            utility[6] += 0.18 * modeScale
        }

        // Gentle comeback weighting (strictly OFF whenever any opponent is finishing in home stretch).
        var comebackActive = false
        if (isTrailing) {
            val gapRatio = ((leaderProg - myProg) / 0.40).coerceIn(0.0, 1.0)
            if (!blockSix) {
                utility[6] += profile.comebackSixLiftMax * modeScale * gapRatio
                if (avgOtherSixes - mySixes >= profile.leaderSixGapThreshold) {
                    utility[6] += 0.16 * modeScale
                }
            }
            utility[5] += 0.08 * modeScale * gapRatio
            comebackActive = true
        }

        // Outlier-only runaway leader dampening on 6 (preserves natural 1..3/4 six swings!).
        if (isRunawayLeader && !blockSix && (mySixes - avgOtherSixes) >= profile.leaderSixGapThreshold) {
            utility[6] += profile.leaderSixDampen
        }

        // Mild anti-boredom nudge against repeating low rolls (1, 1 or 2, 2); never suppresses double 6!
        val lastRoll = game.rngState.recentRolls[uid]?.lastOrNull()
        if (lastRoll == 1 || lastRoll == 2) {
            utility[lastRoll] -= 0.08
        }

        val hasSignal = utility.drop(1).any { it != 0.0 }
        if (!hasSignal) {
            return RollPlan(neutral, emptySet(), "", 0)
        }

        val temperature = profile.temperature * (if (isPlotTwist) 0.85 else 1.0)
        val floor = if (isPlotTwist) (profile.probFloor - 0.01).coerceAtLeast(0.08) else profile.probFloor
        val ceil = if (isPlotTwist) (profile.probCeiling + 0.03).coerceAtMost(0.36) else profile.probCeiling
        val probs = BoltzmannSoftmaxSampler.computeProbabilities(
            baseProbs = DoubleArray(7) { 1.0 / 6.0 },
            utility = utility,
            temperature = temperature,
            floor = floor,
            ceiling = ceil,
            relaxedSixCeiling = ceil
        )
        val mults = DoubleArray(7) { d ->
            if (d in 1..6) (probs[d] * 6.0).coerceIn(0.45, 2.25) else 1.0
        }

        val flavor = when {
            comebackActive -> "COMEBACK"
            hasHomeFace -> "HOME_FINISH"
            hasCaptureFace -> "CAPTURE_MOMENT"
            hasEscapeFace -> "ESCAPE_MOMENT"
            else -> ""
        }
        return RollPlan(
            multipliers = mults,
            urgentFaces = emptySet(),
            flavorTag = flavor,
            assistedDelta = if (comebackActive) 1 else 0
        )
    }

    internal fun liftMultipliersSubset(
        base: DoubleArray,
        subsetFaces: List<Int>,
        targetCombinedProb: Double,
        blockedFace: Int?
    ): DoubleArray {
        val out = base.copyOf()
        val valid = subsetFaces.filter { it in 1..6 && it != blockedFace }.distinct()
        val other = (1..6).filter { it !in valid && it != blockedFace }
        if (valid.isEmpty() || other.isEmpty()) return out
        val validSum = valid.sumOf { out[it] }.coerceAtLeast(1e-9)
        val otherSum = other.sumOf { out[it] }.coerceAtLeast(1e-9)
        val currentProb = validSum / (validSum + otherSum)
        val clampedTarget = targetCombinedProb.coerceIn(0.05, 0.92)
        if (currentProb >= clampedTarget) return out
        val scale = (clampedTarget / (1.0 - clampedTarget)) * (otherSum / validSum)
        valid.forEach { f -> out[f] = out[f] * scale }
        return out
    }

    internal fun updatePostMoveTelemetry(
        rngState: LudoRngState,
        uid: String,
        captured: Boolean,
        landedSafeStar: Boolean,
        reachedHome: Boolean,
        unlockedTokenIdx: Int?,
        movedOffSafeStar: Boolean
    ): LudoRngState {
        val nextUnlocked = if (unlockedTokenIdx != null) {
            rngState.lastUnlockedToken + (uid to unlockedTokenIdx)
        } else {
            rngState.lastUnlockedToken
        }
        val excitingEvent = captured || reachedHome || unlockedTokenIdx != null
        val nextQuiet = if (excitingEvent) 0 else (rngState.quietBoardTurns + 1).coerceAtMost(50)
        val heatDelta = when {
            reachedHome -> 0.20f
            captured -> 0.15f
            unlockedTokenIdx != null -> 0.08f
            else -> -0.03f
        }
        val nextHeat = (rngState.heat + heatDelta).coerceIn(0.15f, 1.0f)
        val prevCamp = rngState.campedStarTurns[uid] ?: 0
        val nextCamp = when {
            movedOffSafeStar || captured || reachedHome -> 0
            landedSafeStar -> (prevCamp + 1).coerceAtMost(10)
            else -> prevCamp
        }
        return rngState.copy(
            lastUnlockedToken = nextUnlocked,
            quietBoardTurns = nextQuiet,
            heat = nextHeat,
            campedStarTurns = rngState.campedStarTurns + (uid to nextCamp)
        )
    }
}

/**
 * Default Standard Ludo Dice Engine — player-count-aware (2P–6P), shoe-backed (`18-die shoe`
 * with symmetric anti-triple blocking), soft drought/unlock pity, quiet-board tension, capture &
 * safe-zone escape micro-drama, gentle anti-runaway/comeback bounds (strictly disabled during
 * home-stretch endgame), and graduated stall breakers.
 */
object DirectorLudoDiceEngine {

    const val BAG_COPIES_PER_FACE = LudoDiceRng.COPIES_PER_FACE
    const val BAG_REFILL_THRESHOLD = LudoDiceRng.REFILL_THRESHOLD

    private val secureRandom = SecureRandom()

    data class DirectorRollResult(
        val dice: Int,
        val nextRngState: LudoRngState,
        val flavorTag: String = ""
    )

    @Suppress("UNUSED_PARAMETER")
    fun rollDice(
        game: LudoGameState,
        seat: Int,
        uid: String,
        activeSeats: List<Int>,
        tokensToWin: Int = LudoEngine.TOKENS_PER_SEAT,
        shieldedSeats: Set<Int> = emptySet(),
        rng: SecureRandom = secureRandom,
        xoshiro: Xoshiro256PlusPlus = Xoshiro256PlusPlus(),
        isSixPlayer: Boolean = false
    ): DirectorRollResult = rollDiceInternal(
        game = game,
        seat = seat,
        uid = uid,
        activeSeats = activeSeats,
        activeUids = emptyList(),
        shieldedSeats = shieldedSeats,
        isSixPlayer = isSixPlayer,
        nextInt = { bound -> rng.nextInt(bound) },
        nextDouble = { rng.nextDouble() }
    )

    internal fun rollDiceDeterministic(
        game: LudoGameState,
        seat: Int,
        uid: String,
        activeSeats: List<Int>,
        activeUids: List<String> = emptyList(),
        shieldedSeats: Set<Int> = emptySet(),
        xoshiro: Xoshiro256PlusPlus,
        isSixPlayer: Boolean = false
    ): DirectorRollResult = rollDiceInternal(
        game = game,
        seat = seat,
        uid = uid,
        activeSeats = activeSeats,
        activeUids = activeUids,
        shieldedSeats = shieldedSeats,
        isSixPlayer = isSixPlayer,
        nextInt = { bound -> xoshiro.nextInt(bound) },
        nextDouble = { xoshiro.nextDouble() }
    )

    private fun rollDiceInternal(
        game: LudoGameState,
        seat: Int,
        uid: String,
        activeSeats: List<Int>,
        activeUids: List<String>,
        shieldedSeats: Set<Int>,
        isSixPlayer: Boolean,
        nextInt: (Int) -> Int,
        nextDouble: () -> Double
    ): DirectorRollResult {
        val key = uid.ifBlank { "seat_$seat" }
        val bigBoard = isSixPlayer || activeSeats.distinct().size >= 5
        val forcedBlockedFace = if (game.consecutiveSixes >= 2) 6 else null
        val plan = LudoPacingEvaluator.buildRollPlan(
            game = game,
            seat = seat,
            uid = key,
            activeSeats = activeSeats,
            activeUids = activeUids,
            shieldedSeats = shieldedSeats,
            isSixPlayer = bigBoard,
            isPlotTwist = false
        )
        val (rolled, baseNextState) = LudoDiceRng.rollWeightedForPlayerBag(
            rngState = game.rngState,
            key = key,
            faceMultipliers = plan.multipliers,
            forcedBlockedFace = forcedBlockedFace,
            urgentFaces = plan.urgentFaces,
            nextInt = nextInt,
            nextDouble = nextDouble
        )
        val nextState = if (plan.assistedDelta > 0) {
            baseNextState.copy(
                assistedCount = baseNextState.assistedCount + (
                    key to ((baseNextState.assistedCount[key] ?: 0) + plan.assistedDelta)
                    )
            )
        } else {
            baseNextState
        }
        val tag = when {
            plan.flavorTag.isNotBlank() && (rolled == 6 || plan.flavorTag != "UNLOCK_BOOST") -> plan.flavorTag
            rolled == 6 -> "SIX"
            else -> ""
        }
        return DirectorRollResult(
            dice = rolled,
            nextRngState = nextState,
            flavorTag = tag
        )
    }

    /**
     * Records committed move telemetry (`lastUnlockedToken`, `quietBoardTurns`, `heat`,
     * and safe-star camping streaks) to keep pacing reactive across 2P–6P matches.
     */
    fun onMoveResolved(
        rngState: LudoRngState,
        uid: String,
        captured: Boolean,
        landedSafeStar: Boolean,
        reachedHome: Boolean,
        unlockedTokenIdx: Int? = null
    ): LudoRngState = LudoPacingEvaluator.updatePostMoveTelemetry(
        rngState = rngState,
        uid = uid,
        captured = captured,
        landedSafeStar = landedSafeStar,
        reachedHome = reachedHome,
        unlockedTokenIdx = unlockedTokenIdx,
        movedOffSafeStar = false
    )
}
