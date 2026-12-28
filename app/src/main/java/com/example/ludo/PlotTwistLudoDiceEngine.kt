package com.example.ludo

/**
 * Plot-Twist Realistic Ludo Dice Engine — livelier party-night pacing built on the
 * de-synchronized 24-face jittered deck (`reshuffleAt` in `6..11` per player) plus
 * player-count-aware (2P–6P) Boltzmann softmax excitement (`1.30x` capture/escape/quiet-board
 * energy, slightly warmer temperature).
 *
 * Keeps opening rolls 1–2 pure (~16.7%), enforces symmetric anti-triple blocking, and strictly
 * disables comeback boosts whenever any opponent is finishing in the home stretch.
 */
object PlotTwistLudoDiceEngine {

    private const val URGENT_DECK_REFILL_THRESHOLD = 14

    @Suppress("UNUSED_PARAMETER")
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
            isPlotTwist = true
        )

        val cleanRecent = game.rngState.recentRolls[key].orEmpty()
            .filter { it in 1..6 }
            .takeLast(LudoDiceRng.RECENT_HISTORY_LIMIT)
        val blockedFace = LudoDiceRng.resolveBlockedFace(cleanRecent, forcedBlockedFace)

        var (deck, threshold) = FairDiceDeckEngine.ensureDeckWithThreshold(
            existing = game.rngState.bags[key],
            existingThreshold = game.rngState.reshuffleAt[key],
            rng = rng
        )
        val eligibleUrgent = plan.urgentFaces.filter { it in 1..6 && it != blockedFace }
        if (eligibleUrgent.isNotEmpty() &&
            deck.size <= URGENT_DECK_REFILL_THRESHOLD &&
            deck.none { it in eligibleUrgent }
        ) {
            deck = FairDiceDeckEngine.createShuffledDeck(rng)
            threshold = FairDiceDeckEngine.nextReshuffleThreshold(rng)
        }

        val eligibleIndices = deck.indices.filter { deck[it] != blockedFace }
            .ifEmpty { deck.indices.toList() }
        var totalWeight = 0.0
        val weights = DoubleArray(eligibleIndices.size)
        for (k in eligibleIndices.indices) {
            val face = deck[eligibleIndices[k]]
            val w = plan.multipliers.getOrElse(face) { 1.0 }
                .takeIf { it.isFinite() && it > 0.0 } ?: 1.0
            weights[k] = w
            totalWeight += w
        }
        val chosenIdx = if (totalWeight <= 0.0 || !totalWeight.isFinite()) {
            eligibleIndices[rng.nextInt(eligibleIndices.size)]
        } else {
            val target = rng.nextDouble().coerceIn(0.0, 0.999999999999) * totalWeight
            var acc = 0.0
            var picked = eligibleIndices.last()
            for (k in eligibleIndices.indices) {
                acc += weights[k]
                if (target <= acc) {
                    picked = eligibleIndices[k]
                    break
                }
            }
            picked
        }

        val rolled = deck.removeAt(chosenIdx)
        val (finalDeck, nextThreshold) = FairDiceDeckEngine.finalizeDeckAfterDraw(deck, threshold, rng)
        val nextRecent = (cleanRecent + rolled).takeLast(LudoDiceRng.RECENT_HISTORY_LIMIT)

        val baseNextState = LudoDiceRng.updateRngStateAfterDraw(
            rngState = game.rngState,
            key = key,
            rolled = rolled,
            nextBag = PlayerDiceBag(remaining = finalDeck, recentRolls = nextRecent)
        )
        val nextState = baseNextState.copy(
            reshuffleAt = baseNextState.reshuffleAt + (key to nextThreshold),
            assistedCount = if (plan.assistedDelta > 0) {
                baseNextState.assistedCount + (
                    key to ((baseNextState.assistedCount[key] ?: 0) + plan.assistedDelta)
                    )
            } else {
                baseNextState.assistedCount
            }
        )
        val tag = when {
            plan.flavorTag.isNotBlank() && (rolled == 6 || plan.flavorTag != "UNLOCK_BOOST") -> plan.flavorTag
            rolled == 6 -> "SIX"
            else -> ""
        }
        return DirectorLudoDiceEngine.DirectorRollResult(
            dice = rolled,
            nextRngState = nextState,
            flavorTag = tag
        )
    }

    @Suppress("UNUSED_PARAMETER")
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
    ): LudoRngState = LudoPacingEvaluator.updatePostMoveTelemetry(
        rngState = rngState,
        uid = uid,
        captured = captured,
        landedSafeStar = landedSafeStar,
        reachedHome = reachedHome,
        unlockedTokenIdx = unlockedTokenIdx,
        movedOffSafeStar = movedOffSafeStar
    )
}
