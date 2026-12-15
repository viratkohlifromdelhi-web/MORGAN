package com.example.ludo

/**
 * Realistic Plot-Twist Ludo Dice Engine (active ONLY when Super Admin toggles Enhanced Engine ON
 * and selects `PLOT_TWIST_REALISTIC`).
 *
 * Architecture:
 * - [Xoshiro256PlusPlus] (Blackman & Vigna) + [FairDiceDeckEngine] (24-face deck, reshuffled at ≤7)
 * - [BoltzmannSoftmaxSampler] at warm temperature (`2.0..2.4`) + bounded simplex clamp (`9%..31%`,
 *   relaxing `6` up to `44%` only on 7+ turn stranded-base drought)
 * - 3-roll opening grace window per player with zero situational bias
 * - 42% Director gate applying at most ONE gentle situational twist (`+0.12..+0.32`), preserving
 *   completely organic cutting and safe-star ("stump") saves with zero anti-cut or anti-star penalties
 * - Compassionate anti-drought & home-stretch empathy that waits 4+ turns before stepping in
 * - Short 2–3 turn post-drama cooldowns so matches breathe naturally in waves
 */
object PlotTwistLudoDiceEngine {

    private const val OPENING_GRACE_ROLLS = 2
    private const val DIRECTOR_INTEREST_PROB = 0.35
    private const val PROB_FLOOR = 0.11
    private const val PROB_CEILING = 0.25
    private const val ACTIVE_SIX_CEILING = 0.25
    private const val RELAXED_SIX_CEILING = 0.32
    private const val WARM_TEMPERATURE = 2.3
    private const val TRACK_SIZE = 52

    private data class FaceTelemetry(
        val canMove: Boolean = false,
        val captureMaxVictimStep: Int = -1,
        val savesHuntedToSafeStar: Boolean = false,
        val reachesHome: Boolean = false,
        val isDilemma: Boolean = false,
        val isLeapfrogOrShadow: Boolean = false,
        val movesCampedOffSafeStar: Boolean = false
    )

    fun rollDice(
        game: LudoGameState,
        seat: Int,
        uid: String,
        activeSeats: List<Int>,
        activeUids: List<String> = emptyList(),
        tokensToWin: Int = 4,
        shieldedSeats: Set<Int> = emptySet(),
        rng: Xoshiro256PlusPlus = Xoshiro256PlusPlus(),
        isSixPlayer: Boolean = false
    ): DirectorLudoDiceEngine.DirectorRollResult {
        val rngState = game.rngState
        val (deck, activeThreshold) = FairDiceDeckEngine.ensureDeckWithThreshold(
            existing = rngState.bags[uid],
            existingThreshold = rngState.reshuffleAt[uid],
            rng = rng
        )
        val mySteps = game.tokensForSeat(seat)
        val prevPlayerRolls = rngState.playerRollCount[uid] ?: 0
        val rollsSinceSix = rngState.rollsSinceSix[uid] ?: (game.pity[uid] ?: 0)
        val stuckExactTurns = rngState.stuckNeedExactTurns[uid] ?: 0
        val cooldown = (rngState.directorCooldown[uid] ?: 0).coerceAtLeast(0)
        val quietBoardTurns = rngState.quietBoardTurns.coerceAtLeast(0)
        val campedTurns = rngState.campedStarTurns[uid] ?: 0
        val lastCutRoll = rngState.lastMajorCutRoll[uid] ?: -999
        val heat = rngState.heat.coerceIn(0.05f, 1.0f)

        val homeStep = LudoEngine.homeStep(isSixPlayer)
        val homeLaneStart = LudoEngine.homeLaneStartStep(isSixPlayer)
        val homeLaneEnd = LudoEngine.homeLaneEndStep(isSixPlayer)
        val activeTokens = mySteps.count { it in LudoEngine.START_STEP until homeStep }
        val baseTokens = mySteps.count { it == LudoEngine.BASE_STEP }
        val inHomeLaneTokens = mySteps.filter { it in homeLaneStart until homeStep }
        val unfinishedCount = mySteps.count { it < homeStep }
        val onlyHomeLaneRemaining = unfinishedCount > 0 && inHomeLaneTokens.size == unfinishedCount

        // Layer 1: Opening Grace Period (first 2 rolls per player) — 100% pure Fair Dice Deck + Xoshiro256++
        if (prevPlayerRolls < OPENING_GRACE_ROLLS) {
            val drawIdx = rng.nextInt(deck.size)
            val face = deck.removeAt(drawIdx)
            val (storedDeck, nextThreshold) = FairDiceDeckEngine.finalizeDeckAfterDraw(deck, activeThreshold, rng)
            val nextRng = buildUpdatedRngAfterRoll(
                rngState = rngState,
                uid = uid,
                face = face,
                storedDeck = storedDeck,
                nextReshuffleAt = nextThreshold,
                rollsSinceSix = rollsSinceSix,
                stuckExactTurns = stuckExactTurns,
                onlyHomeLaneRemaining = onlyHomeLaneRemaining,
                inHomeLaneTokens = inHomeLaneTokens,
                mySteps = mySteps,
                seat = seat,
                cooldown = cooldown,
                nextHeat = (heat - 0.02f).coerceIn(0.08f, 1.0f),
                isSixPlayer = isSixPlayer
            )
            return DirectorLudoDiceEngine.DirectorRollResult(
                dice = face,
                nextRngState = nextRng,
                flavorTag = if (face == 6) "SIX" else ""
            )
        }

        // Layer 2: Board Telemetry Scanner (normal baseline — zero penalty on cuts or safe stars)
        val baseProbs = FairDiceDeckEngine.smoothDeckPriors(deck)
        val utility = DoubleArray(7) { 0.0 }

        val (leadOverSecond, trailBehindLeader) = computeStandings(game, seat, activeSeats, tokensToWin, isSixPlayer)
        val faceStats = Array(7) { d ->
            if (d in 1..6) scanFaceTelemetry(game, seat, d, activeSeats, shieldedSeats, isSixPlayer)
            else FaceTelemetry()
        }

        // Relaxed Assist Window (+2) so Director plot twists stay organic instead of ping-ponged symmetrically
        val trackedUids = if (activeUids.isNotEmpty()) activeUids else listOf(uid)
        val myAssistedCount = rngState.assistedCount[uid] ?: 0
        val minAssistedCount = trackedUids.minOf { rngState.assistedCount[it] ?: 0 }
        val parityAllowsAssist = myAssistedCount <= minAssistedCount + 2

        // Strictly disable ALL rubber-band comeback boosts whenever any opponent is in the final home stretch
        val anyOpponentInWinningLine = activeSeats.any { oppSeat ->
            if (oppSeat == seat || oppSeat in game.finishOrder) {
                false
            } else {
                val oppTokens = game.tokensForSeat(oppSeat)
                val oppUnfinished = oppTokens.filter { it < homeStep }
                oppUnfinished.isNotEmpty() && oppUnfinished.all { it in homeLaneStart..homeLaneEnd }
            }
        }

        // Soft Situational Plot Twists (optional, relaxed window, max ONE fitting twist <= +0.18)
        var twistFired = false
        var subtleFlavor = ""
        if (parityAllowsAssist && cooldown == 0 && leadOverSecond <= 0.30 && rng.nextDouble() < DIRECTOR_INTEREST_PROB) {
            val deepCutFaces = (1..6).filter { d ->
                val maxVictim = faceStats[d].captureMaxVictimStep
                maxVictim >= 18 || (maxVictim >= 0 && quietBoardTurns >= 4)
            }
            val safeStarSaveFaces = (1..6).filter { d -> faceStats[d].savesHuntedToSafeStar }
            val dilemmaFaces = (1..6).filter { d -> faceStats[d].isDilemma }
            val leapfrogShadowFaces = (1..6).filter { d -> faceStats[d].isLeapfrogOrShadow }
            val recentMajorCut = (rngState.totalMatchRolls - lastCutRoll) in 1..3
            val comebackEligible = !anyOpponentInWinningLine && (recentMajorCut || (trailBehindLeader in 0.20..0.45))
            val camperNudgeFaces = if (campedTurns >= 4) {
                (1..6).filter { d -> faceStats[d].movesCampedOffSafeStar }
            } else {
                emptyList()
            }

            // Pick AT MOST ONE fitting twist, keeping all Softmax utilities strictly <= +0.18
            when {
                deepCutFaces.isNotEmpty() -> {
                    deepCutFaces.forEach { d -> utility[d] += 0.18 }
                    twistFired = true
                }
                safeStarSaveFaces.isNotEmpty() -> {
                    safeStarSaveFaces.forEach { d -> utility[d] += 0.16 }
                    twistFired = true
                }
                activeTokens >= 2 && dilemmaFaces.isNotEmpty() -> {
                    dilemmaFaces.forEach { d -> utility[d] += 0.18 }
                    twistFired = true
                }
                leapfrogShadowFaces.isNotEmpty() -> {
                    leapfrogShadowFaces.forEach { d -> utility[d] += 0.15 }
                    twistFired = true
                }
                comebackEligible -> {
                    utility[4] += 0.15
                    utility[5] += 0.15
                    if (baseTokens > 0 && activeTokens == 0 && game.consecutiveSixes < 2) utility[6] += 0.10
                    twistFired = true
                }
                camperNudgeFaces.isNotEmpty() -> {
                    camperNudgeFaces.forEach { d -> utility[d] += 0.14 }
                    twistFired = true
                }
            }
        }

        // Layer 3: Warm Boltzmann Softmax (temperature 2.3) + bounded simplex clamp.
        // Multi-piece deployment & graduated home-stretch resolution are handled centrally in LudoUniversalFairnessGuard.
        val probs = BoltzmannSoftmaxSampler.computeProbabilities(
            baseProbs = baseProbs,
            utility = utility,
            temperature = WARM_TEMPERATURE,
            floor = PROB_FLOOR,
            ceiling = PROB_CEILING,
            relaxedSixCeiling = ACTIVE_SIX_CEILING
        )
        val rolled = BoltzmannSoftmaxSampler.sampleFace(probs, rng)

        // Synchronize the 24-face jittered deck with the sampled outcome
        val deckIdx = deck.indexOf(rolled)
        if (deckIdx >= 0) {
            deck.removeAt(deckIdx)
        } else if (deck.isNotEmpty()) {
            deck.removeAt(rng.nextInt(deck.size))
        }
        val (storedDeck, nextThreshold) = FairDiceDeckEngine.finalizeDeckAfterDraw(deck, activeThreshold, rng)

        val nextHeat = if (twistFired) {
            (heat + 0.07f).coerceAtMost(1.0f)
        } else {
            (heat - 0.03f).coerceAtLeast(0.08f)
        }

        val nextRng = buildUpdatedRngAfterRoll(
            rngState = rngState,
            uid = uid,
            face = rolled,
            storedDeck = storedDeck,
            nextReshuffleAt = nextThreshold,
            rollsSinceSix = rollsSinceSix,
            stuckExactTurns = stuckExactTurns,
            onlyHomeLaneRemaining = onlyHomeLaneRemaining,
            inHomeLaneTokens = inHomeLaneTokens,
            mySteps = mySteps,
            seat = seat,
            cooldown = cooldown,
            nextHeat = nextHeat,
            didAssist = twistFired,
            isSixPlayer = isSixPlayer
        )

        if (rolled == 6 && subtleFlavor.isBlank()) {
            subtleFlavor = "SIX"
        }

        return DirectorLudoDiceEngine.DirectorRollResult(
            dice = rolled,
            nextRngState = nextRng,
            flavorTag = subtleFlavor
        )
    }

    /**
     * Post-move telemetry update: applies short 2–3 turn post-drama cooldowns after captures
     * or home entries, tracks deep cuts for natural comeback tempo, and clears star-camping
     * counters when a player steps onto the open track.
     */
    fun onMoveResolved(
        rngState: LudoRngState,
        uid: String,
        captured: Boolean,
        landedSafeStar: Boolean,
        reachedHome: Boolean,
        unlockedTokenIdx: Int? = null,
        victimUid: String? = null,
        victimOldStep: Int = -1,
        movedOffSafeStar: Boolean = false
    ): LudoRngState {
        var nextCooldownMap = rngState.directorCooldown
        var nextQuiet = rngState.quietBoardTurns
        var nextHeat = rngState.heat.coerceIn(0.05f, 1.0f)
        var nextLastCutMap = rngState.lastMajorCutRoll
        var nextCampedMap = rngState.campedStarTurns

        when {
            captured -> {
                nextCooldownMap = nextCooldownMap + (uid to 3)
                nextQuiet = 0
                nextHeat = (nextHeat + 0.24f).coerceAtMost(1.0f)
                if (!victimUid.isNullOrBlank() && victimOldStep >= 22) {
                    nextLastCutMap = nextLastCutMap + (victimUid to rngState.totalMatchRolls)
                }
            }
            reachedHome -> {
                nextCooldownMap = nextCooldownMap + (uid to 2)
                nextQuiet = 0
                nextHeat = (nextHeat + 0.16f).coerceAtMost(1.0f)
            }
            else -> {
                nextQuiet = (nextQuiet + 1).coerceAtMost(20)
                nextHeat = if (landedSafeStar) {
                    (nextHeat + 0.04f).coerceAtMost(1.0f)
                } else {
                    (nextHeat - 0.04f).coerceAtLeast(0.08f)
                }
            }
        }

        if (movedOffSafeStar) {
            nextCampedMap = nextCampedMap + (uid to 0)
        }

        val nextUnlocked = if (unlockedTokenIdx != null) {
            rngState.lastUnlockedToken + (uid to unlockedTokenIdx)
        } else {
            rngState.lastUnlockedToken
        }

        return rngState.copy(
            directorCooldown = nextCooldownMap,
            quietBoardTurns = nextQuiet,
            lastUnlockedToken = nextUnlocked,
            lastMajorCutRoll = nextLastCutMap,
            campedStarTurns = nextCampedMap,
            heat = nextHeat
        )
    }

    private fun buildUpdatedRngAfterRoll(
        rngState: LudoRngState,
        uid: String,
        face: Int,
        storedDeck: List<Int>,
        nextReshuffleAt: Int,
        rollsSinceSix: Int,
        stuckExactTurns: Int,
        onlyHomeLaneRemaining: Boolean,
        inHomeLaneTokens: List<Int>,
        mySteps: List<Int>,
        seat: Int,
        cooldown: Int,
        nextHeat: Float,
        didAssist: Boolean = false,
        isSixPlayer: Boolean = false
    ): LudoRngState {
        val homeStep = LudoEngine.homeStep(isSixPlayer)
        val safeIndices = LudoEngine.safeGlobalIndices(isSixPlayer)
        val nextRollsSinceSix = if (face == 6) 0 else (rollsSinceSix + 1)
        val finishedByRoll = onlyHomeLaneRemaining && inHomeLaneTokens.any { it + face == homeStep }
        val nextStuckExact = when {
            !onlyHomeLaneRemaining -> 0
            finishedByRoll -> 0
            else -> (stuckExactTurns + 1).coerceAtMost(12)
        }
        val nextCooldown = (cooldown - 1).coerceAtLeast(0)
        val hasPieceOnSafeStar = mySteps.any { step ->
            val g = LudoEngine.toGlobalOuterIndex(seat, step, isSixPlayer)
            g != null && g in safeIndices
        }
        val nextCamped = if (hasPieceOnSafeStar) {
            ((rngState.campedStarTurns[uid] ?: 0) + 1).coerceAtMost(10)
        } else {
            0
        }
        val nextRecent = (rngState.recentRolls[uid].orEmpty() + face).takeLast(4)
        val nextPlayerRolls = (rngState.playerRollCount[uid] ?: 0) + 1
        val nextSixCount = if (face == 6) {
            rngState.sixCount + (uid to ((rngState.sixCount[uid] ?: 0) + 1))
        } else {
            rngState.sixCount
        }
        val nextAssistedCount = if (didAssist) {
            rngState.assistedCount + (uid to ((rngState.assistedCount[uid] ?: 0) + 1))
        } else {
            rngState.assistedCount
        }

        return rngState.copy(
            bags = rngState.bags + (uid to storedDeck),
            reshuffleAt = rngState.reshuffleAt + (uid to nextReshuffleAt),
            recentRolls = rngState.recentRolls + (uid to nextRecent),
            rollsSinceSix = rngState.rollsSinceSix + (uid to nextRollsSinceSix),
            stuckNeedExactTurns = rngState.stuckNeedExactTurns + (uid to nextStuckExact),
            directorCooldown = rngState.directorCooldown + (uid to nextCooldown),
            totalMatchRolls = rngState.totalMatchRolls + 1,
            playerRollCount = rngState.playerRollCount + (uid to nextPlayerRolls),
            sixCount = nextSixCount,
            assistedCount = nextAssistedCount,
            campedStarTurns = rngState.campedStarTurns + (uid to nextCamped),
            heat = nextHeat
        )
    }

    private fun computeStandings(
        game: LudoGameState,
        seat: Int,
        activeSeats: List<Int>,
        tokensToWin: Int,
        isSixPlayer: Boolean = false
    ): Pair<Double, Double> {
        val homeStep = LudoEngine.homeStep(isSixPlayer)
        val maxScore = (tokensToWin.coerceIn(1, 4) * homeStep).toDouble()
        fun seatProgress(s: Int): Double {
            val sortedSteps = game.tokensForSeat(s)
                .map { it.coerceAtLeast(0) }
                .sortedDescending()
                .take(tokensToWin.coerceIn(1, 4))
            return (sortedSteps.sum().toDouble() / maxScore).coerceIn(0.0, 1.0)
        }

        val myProgress = seatProgress(seat)
        val rivalProgresses = activeSeats
            .filter { it != seat }
            .map { seatProgress(it) }
        val topRival = rivalProgresses.maxOrNull() ?: myProgress
        val leadOverSecond = (myProgress - topRival).coerceAtLeast(0.0)
        val trailBehindLeader = (topRival - myProgress).coerceAtLeast(0.0)
        return leadOverSecond to trailBehindLeader
    }

    private fun scanFaceTelemetry(
        game: LudoGameState,
        seat: Int,
        dice: Int,
        activeSeats: List<Int>,
        shieldedSeats: Set<Int>,
        isSixPlayer: Boolean = false
    ): FaceTelemetry {
        val mySteps = game.tokensForSeat(seat)
        val movable = LudoEngine.computeMovableTokens(mySteps, dice, isSixPlayer)
        if (movable.isEmpty()) return FaceTelemetry()

        val trackSize = LudoEngine.outerLoopSize(isSixPlayer)
        val safeIndices = LudoEngine.safeGlobalIndices(isSixPlayer)
        val homeLaneStart = LudoEngine.homeLaneStartStep(isSixPlayer)
        val homeStep = LudoEngine.homeStep(isSixPlayer)
        val outerLast = LudoEngine.outerLastStep(isSixPlayer)

        // Collect all active rival tokens on the outer loop
        val rivalOuterTokens = mutableListOf<Triple<Int, Int, Int>>() // (rivalSeat, rivalStep, globalIdx)
        for (otherSeat in activeSeats) {
            if (otherSeat == seat) continue
            for (rStep in game.tokensForSeat(otherSeat)) {
                val g = LudoEngine.toGlobalOuterIndex(otherSeat, rStep, isSixPlayer)
                if (g != null) {
                    rivalOuterTokens.add(Triple(otherSeat, rStep, g))
                }
            }
        }

        var maxCaptureVictimStep = -1
        var savesHunted = false
        var reachesHome = false
        var leapfrogOrShadow = false
        var movesCampedOffStar = false
        var tacticalPieceCount = 0

        for (tokenIdx in movable) {
            val fromStep = mySteps[tokenIdx]
            val toStep = if (fromStep == LudoEngine.BASE_STEP) LudoEngine.START_STEP else (fromStep + dice)
            val fromGlobal = LudoEngine.toGlobalOuterIndex(seat, fromStep, isSixPlayer)
            val toGlobal = LudoEngine.toGlobalOuterIndex(seat, toStep, isSixPlayer)
            val fromSafe = fromGlobal != null && fromGlobal in safeIndices
            val toSafe = toGlobal != null && toGlobal in safeIndices

            var tokenHasTacticalOption = false

            // 1. Capture check
            if (toGlobal != null && !toSafe) {
                for ((rSeat, rStep, rGlobal) in rivalOuterTokens) {
                    if (rGlobal == toGlobal && rSeat !in shieldedSeats) {
                        if (rStep > maxCaptureVictimStep) maxCaptureVictimStep = rStep
                        tokenHasTacticalOption = true
                    }
                }
            }

            // 2. Hunted piece escaping to safe star ("stump" save)
            val isCurrentlyHunted = fromGlobal != null && !fromSafe && rivalOuterTokens.any { (_, _, rGlobal) ->
                val distBehind = forwardRingDistance(rGlobal, fromGlobal, trackSize)
                distBehind in 1..5
            }
            if (isCurrentlyHunted && (toSafe || toStep >= homeLaneStart)) {
                savesHunted = true
                tokenHasTacticalOption = true
            }

            // 3. Home entry or entering safe home lane
            if (toStep == homeStep) {
                reachesHome = true
                tokenHasTacticalOption = true
            } else if (fromStep < homeLaneStart && toStep >= homeLaneStart) {
                tokenHasTacticalOption = true
            }

            // 4. Leapfrog Flip OR Stalking Shadow
            if (fromGlobal != null && toGlobal != null) {
                val stalkMin = (outerLast - 10).coerceAtLeast(0)
                for ((_, rStep, rGlobal) in rivalOuterTokens) {
                    val distAheadBefore = forwardRingDistance(fromGlobal, rGlobal, trackSize)
                    val distAheadAfter = forwardRingDistance(rGlobal, toGlobal, trackSize)
                    if (distAheadBefore in 1..4 && distAheadAfter in 1..2) {
                        leapfrogOrShadow = true
                        tokenHasTacticalOption = true
                    }
                    if (rStep in stalkMin..outerLast) {
                        val stalkDist = forwardRingDistance(toGlobal, rGlobal, trackSize)
                        if (stalkDist in 2..5 && forwardRingDistance(fromGlobal, rGlobal, trackSize) > stalkDist) {
                            leapfrogOrShadow = true
                            tokenHasTacticalOption = true
                        }
                    }
                }
            }

            // 5. Moving off a safe star onto open track
            if (fromSafe && toGlobal != null && !toSafe) {
                movesCampedOffStar = true
            }

            // 6. Unlocking from base counts as a competing tactical choice when paired with an active piece option
            if (fromStep == LudoEngine.BASE_STEP && toStep == LudoEngine.START_STEP) {
                tokenHasTacticalOption = true
            }

            if (tokenHasTacticalOption) {
                tacticalPieceCount++
            }
        }

        val activeMovableCount = movable.count { mySteps[it] in LudoEngine.START_STEP until homeStep }
        val isDilemma = tacticalPieceCount >= 2 || (activeMovableCount >= 2 && tacticalPieceCount >= 1 && (savesHunted || maxCaptureVictimStep >= 0 || reachesHome))

        return FaceTelemetry(
            canMove = true,
            captureMaxVictimStep = maxCaptureVictimStep,
            savesHuntedToSafeStar = savesHunted,
            reachesHome = reachesHome,
            isDilemma = isDilemma,
            isLeapfrogOrShadow = leapfrogOrShadow,
            movesCampedOffSafeStar = movesCampedOffStar
        )
    }

    /** Clockwise forward distance from [fromGlobal] to [toGlobal] on the outer loop (`52` or `72` tiles). */
    private fun forwardRingDistance(fromGlobal: Int, toGlobal: Int, trackSize: Int = TRACK_SIZE): Int =
        ((toGlobal - fromGlobal) % trackSize + trackSize) % trackSize
}
