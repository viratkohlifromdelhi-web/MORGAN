package com.example.ludo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.luminance
import com.example.data.VoiceCallManager
import com.example.ui.components.UserAvatar
import com.example.ui.components.VoiceAvatarMuteBadge
import com.example.ui.components.rememberIsPlayerSpeaking
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.withTabularDigits

/**
 * Ultra-compact edge-to-edge 5–6 player hexagonal Ludo arena.
 *
 * - Per-device orientation: local player's arm is ALWAYS rotated to Bottom (6 o'clock).
 * - 3 compact opponent badges sit across the top outside the hexagon (10, 12, 2 o'clock).
 * - 3 compact badges sit across the bottom (8, 6 = local player with rollable dice, 4 o'clock).
 * - Full width edge-to-edge (`padding(horizontal = 4.dp)`) with `Modifier.weight(1f)` for [HexLudoBoardCanvas].
 */
@Composable
internal fun LudoSixPlayerArenaContent(
    boardState: LudoBoardUiState,
    boardTheme: LudoBoardTheme,
    game: LudoGameState,
    mySeat: Int?,
    isMyRollPhase: Boolean,
    isMyMovePhase: Boolean,
    validTokenIndices: List<Int>,
    isMatchFinished: Boolean,
    isFullSandbox: Boolean,
    isRoomHost: Boolean,
    effectiveUid: String,
    isInVoice: Boolean,
    tumblingSeat: Int?,
    tumblingDisplayFace: Int,
    lastAnimatedRollId: Long = 0L,
    lastRolledFaceBySeat: Map<Int, Int>,
    diceTumbleUntilElapsedMs: Long,
    diceTumbleDurationMs: Int = 440,
    pauseIdleAnimations: Boolean,
    maxHudWidth: Dp,
    onMotionChanged: (Boolean) -> Unit,
    onRollDice: () -> Unit,
    onDirectRollDice: (Int) -> Unit,
    onTokenTapped: (Int) -> Unit,
    onTapPlayer: (LudoPlayer) -> Unit,
    statusTickerContent: @Composable () -> Unit,
    twoTapConfirm: Boolean = false,
    instantTapMove: Boolean = !twoTapConfirm,
    showColorblindShapes: Boolean = boardState.meta?.effectiveRules?.colorblindShapes ?: false,
    onActivateReadyCard: () -> Unit = {},
    onChooseTwinDie: (Int) -> Unit = {},
    onApplyNudge: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val anchorSeat = (mySeat ?: 0).mod(6)
    val tokensToWin = boardState.meta?.effectiveRules?.tokensPerPlayer ?: LudoEngine.TOKENS_PER_SEAT
    val homeStep = LudoEngine.SIX_HOME_STEP
    val orderedPlayers = remember(boardState.players) { boardState.players.values.sortedBy { it.seat } }
    val playersBySeat = remember(orderedPlayers) { orderedPlayers.associateBy { it.seat } }
    val activeSeats = remember(orderedPlayers) { orderedPlayers.filter { !it.isLeft }.map { it.seat } }
    val leftSeats = remember(orderedPlayers) { orderedPlayers.filter { it.isLeft }.map { it.seat }.toSet() }
    val offlineAiSeats = remember(orderedPlayers) {
        orderedPlayers.filter { !it.isLeft && !it.isEffectivelyOnline }.map { it.seat }.toSet()
    }
    val roomKey = remember(boardState.activeRoomCode, game.matchId) {
        "${boardState.activeRoomCode.orEmpty()}_${game.matchId}"
    }
    val effectiveRules = boardState.meta?.effectiveRules ?: LudoRulesConfig.CLASSIC
    val localUid = boardState.playerBySeat(anchorSeat)?.uid.orEmpty()
    val rawLocalCard = LudoTacticalCard.fromWire(game.readyCard[localUid])
    val localCard = rawLocalCard?.takeIf { it != LudoTacticalCard.TWIN_DICE || effectiveRules.isTwinsEnabled }
    val showTwinDiceWell = effectiveRules.isTwinsEnabled && mySeat != null && game.turnSeat == mySeat && !isMatchFinished && game.pendingTwinDice.size == 2
    val isLocalTurn = mySeat != null && game.turnSeat == mySeat && !isMatchFinished
    val localInEndgame = mySeat != null && LudoEngine.isInEndgame(game.tokens, mySeat, isSixPlayer = true)
    val localHasYard = mySeat != null && game.tokensForSeat(mySeat).any { it == LudoEngine.BASE_STEP }
    val localNudgeArmed = isLocalTurn &&
        game.phase == LudoGamePhase.MOVE &&
        localCard == LudoTacticalCard.TACTICAL_NUDGE &&
        !game.nudgeAppliedThisTurn &&
        !localInEndgame &&
        game.diceValue in 1..6
    val canNudgeMinus = remember(localNudgeArmed, game.diceValue, game.tokens, mySeat) {
        if (!localNudgeArmed || mySeat == null) false
        else game.tokensForSeat(mySeat).any { step ->
            step >= LudoEngine.START_STEP &&
                LudoDiceRng.validateTacticalNudgeTarget(step, game.diceValue, -1, homeStep) != null
        }
    }
    val canNudgePlus = remember(localNudgeArmed, game.diceValue, game.tokens, mySeat) {
        if (!localNudgeArmed || mySeat == null) false
        else game.tokensForSeat(mySeat).any { step ->
            step >= LudoEngine.START_STEP &&
                LudoDiceRng.validateTacticalNudgeTarget(step, game.diceValue, 1, homeStep) != null
        }
    }
    val canActivateCard = when (localCard) {
        LudoTacticalCard.TWIN_DICE -> isLocalTurn && game.phase == LudoGamePhase.ROLL && game.pendingTwinDice.isEmpty() && !game.usedCardThisTurn && !localInEndgame
        LudoTacticalCard.REVENGE_DEPLOY -> isLocalTurn && game.phase == LudoGamePhase.ROLL && localHasYard && !game.usedCardThisTurn && !localInEndgame
        LudoTacticalCard.TACTICAL_NUDGE -> localNudgeArmed
        null -> false
    }

    // Clockwise from Bottom (6 o'clock = anchorSeat):
    // +0 = 6 o'clock (Bottom Center — local player)
    // +1 = 8 o'clock (Bottom Left)
    // +2 = 10 o'clock (Top Left)
    // +3 = 12 o'clock (Top Center)
    // +4 = 2 o'clock (Top Right)
    // +5 = 4 o'clock (Bottom Right)
    val topSeats = remember(anchorSeat) {
        listOf((anchorSeat + 2) % 6, (anchorSeat + 3) % 6, (anchorSeat + 4) % 6)
    }
    val bottomLeftSeat = (anchorSeat + 1) % 6
    val bottomCenterSeat = anchorSeat
    val bottomRightSeat = (anchorSeat + 5) % 6

    val activeDiceSeat = tumblingSeat ?: game.turnSeat
    val hasAnimatedCurrentRoll = game.lastRoll.rollId == 0L || game.lastRoll.rollId == lastAnimatedRollId
    val hasRolled = game.phase != LudoGamePhase.ROLL && hasAnimatedCurrentRoll
    val isLocalRollPending = boardState.isDiceRollingOptimistic
    val displayedDiceFace = when {
        tumblingSeat != null -> tumblingDisplayFace
        game.phase == LudoGamePhase.ROLL -> 0
        hasRolled -> lastRolledFaceBySeat[activeDiceSeat] ?: 0
        else -> lastRolledFaceBySeat[activeDiceSeat] ?: 0
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.Top),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        statusTickerContent()

        if (isFullSandbox && !isMatchFinished) {
            val activeSeatEnum = LudoSeat.fromIndex(game.turnSeat)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = maxHudWidth)
                    .height(28.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "${activeSeatEnum.label}:",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = activeSeatEnum.color,
                    maxLines = 1
                )
                (1..6).forEach { face ->
                    Surface(
                        onClick = { if (game.phase == LudoGamePhase.ROLL) onDirectRollDice(face) },
                        shape = RoundedCornerShape(8.dp),
                        color = activeSeatEnum.color.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, activeSeatEnum.color.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp)
                            .testTag("hex_sandbox_dice_$face")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = face.toString(),
                                style = MaterialTheme.typography.labelSmall.withTabularDigits().copy(fontWeight = FontWeight.ExtraBold),
                                color = if (boardTheme.hudCardBg.luminance() > 0.45f) MorganTheme.colors.textPrimary else Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Top 3 compact opponent pills outside hexagon (10, 12, 2 o'clock) — fixed 44.dp height
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = maxHudWidth)
                .height(44.dp)
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            topSeats.forEach { seatIdx ->
                val player = playersBySeat[seatIdx]
                HexPlayerCompactPill(
                    seatIdx = seatIdx,
                    player = player,
                    boardTheme = boardTheme,
                    homeCount = game.tokensForSeat(seatIdx).count { it == homeStep },
                    tokensToWin = tokensToWin,
                    isActiveTurn = game.turnSeat == seatIdx && !isMatchFinished,
                    isMe = mySeat == seatIdx,
                    isInVoice = isInVoice,
                    momentumPercent = player?.let { game.momentum[it.uid] } ?: 0,
                    hasReadyCard = player != null && !game.readyCard[player.uid].isNullOrBlank(),
                    canTapPlayer = player != null && !player.isLeft && player.uid != effectiveUid,
                    onTapPlayer = { if (player != null) onTapPlayer(player) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Full-width edge-to-edge 6-Arm Hexagonal Ludo Board (pinch-to-zoom + double-tap reset)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 4.dp)
                .ludoBoardAuditLogger("hex_board"),
            contentAlignment = Alignment.Center
        ) {
            val boardSize = minOf(maxWidth, maxHeight).coerceAtLeast(160.dp)
            HexLudoBoardCanvas(
                game = game,
                activeSeats = activeSeats,
                leftSeats = leftSeats,
                mySeat = mySeat,
                isMyMovePhase = isMyMovePhase,
                isInputLocked = boardState.isSubmitting,
                validTokenIndices = validTokenIndices,
                onTokenTapped = onTokenTapped,
                boardTheme = boardTheme,
                roomKey = roomKey,
                diceTumbleUntilElapsedMs = diceTumbleUntilElapsedMs,
                optimisticMoveKey = boardState.optimisticMoveKey,
                offlineAiSeats = offlineAiSeats,
                onMotionChanged = onMotionChanged,
                pauseIdleAnimations = pauseIdleAnimations,
                rules = effectiveRules,
                instantTapMove = instantTapMove,
                twoTapConfirm = twoTapConfirm,
                showColorblindShapes = showColorblindShapes,
                modifier = Modifier.size(boardSize)
            )
        }

        // Tactical Card Action Pill & TwinDiceWell (TwinDiceWell strictly restricted to Alpha -> Twins)
        if ((localCard != null && !localInEndgame) || showTwinDiceWell) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = maxHudWidth)
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showTwinDiceWell && mySeat != null) {
                    val disabled = game.pendingTwinDice.indices.filter { idx ->
                        val dieVal = game.pendingTwinDice[idx]
                        game.tokensForSeat(mySeat).none { st ->
                            st >= LudoEngine.START_STEP &&
                                LudoDiceRng.canUseTwinDiceForFinish(st, dieVal, homeStep)
                        } && game.tokensForSeat(mySeat).none { st -> st == LudoEngine.BASE_STEP && dieVal == 6 }
                    }.toSet()
                    val seatPal = boardTheme.seatPalette(mySeat)
                    TwinDiceWell(
                        pendingTwinDice = game.pendingTwinDice,
                        accentColor = seatPal.primary,
                        accentHighlight = seatPal.highlight,
                        accentDark = seatPal.dark,
                        disabledIndices = disabled,
                        onDieTapped = { _, die -> onChooseTwinDie(die) }
                    )
                } else if (localCard != null) {
                    val pillText = when (localCard) {
                        LudoTacticalCard.TWIN_DICE -> "🎲 ${localCard.shortPill}"
                        LudoTacticalCard.TACTICAL_NUDGE -> localCard.shortPill
                        LudoTacticalCard.REVENGE_DEPLOY -> "🚀 ${localCard.shortPill}"
                    }
                    TacticalCardActionPill(
                        cardPillLabel = pillText,
                        isEnabled = canActivateCard,
                        isNudgeArmed = localNudgeArmed,
                        canNudgeMinus = canNudgeMinus,
                        canNudgePlus = canNudgePlus,
                        onActivateCard = onActivateReadyCard,
                        onNudgeDelta = onApplyNudge
                    )
                }
            }
        }

        // Bottom 3 compact pills + rollable dice dock (8 o'clock, 6 o'clock local + dice, 4 o'clock) — fixed 60.dp unclipped well
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = maxHudWidth)
                .height(60.dp)
                .graphicsLayer { clip = false }
                .padding(horizontal = 6.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val leftPlayer = playersBySeat[bottomLeftSeat]
            HexPlayerCompactPill(
                seatIdx = bottomLeftSeat,
                player = leftPlayer,
                boardTheme = boardTheme,
                homeCount = game.tokensForSeat(bottomLeftSeat).count { it == homeStep },
                tokensToWin = tokensToWin,
                isActiveTurn = game.turnSeat == bottomLeftSeat && !isMatchFinished,
                isMe = mySeat == bottomLeftSeat,
                isInVoice = isInVoice,
                momentumPercent = leftPlayer?.let { game.momentum[it.uid] } ?: 0,
                hasReadyCard = leftPlayer != null && !game.readyCard[leftPlayer.uid].isNullOrBlank(),
                canTapPlayer = leftPlayer != null && !leftPlayer.isLeft && leftPlayer.uid != effectiveUid,
                onTapPlayer = { if (leftPlayer != null) onTapPlayer(leftPlayer) },
                modifier = Modifier.weight(1f)
            )

            // Center Local Seat Pill + Dice Button
            val colors = MorganTheme.colors
            val isLightCard = colors.isNothing && !colors.isDark
            val centerPlayer = playersBySeat[bottomCenterSeat]
            val centerSeat = LudoSeat.fromIndex(bottomCenterSeat)
            val centerPal = boardTheme.seatPalette(bottomCenterSeat)
            val isCenterTurn = game.turnSeat == bottomCenterSeat && !isMatchFinished
            val pillShape = remember { RoundedCornerShape(14.dp) }
            val centerBg = when {
                isLightCard && isCenterTurn -> colors.surfaceElevated
                isLightCard -> colors.surface.copy(alpha = 0.96f)
                isCenterTurn -> centerPal.dark.copy(alpha = 0.65f)
                colors.isNothing -> colors.surface.copy(alpha = 0.94f)
                else -> boardTheme.hudCardBg.copy(alpha = 0.94f)
            }
            val centerTextPrimary = if (isLightCard || colors.isDark) colors.textPrimary else Color.White
            val centerTextMuted = if (isLightCard || colors.isDark) colors.textSecondary else Color(0xFFB6C2D4)
            Box(
                modifier = Modifier
                    .weight(1.35f)
                    .height(54.dp)
                    .graphicsLayer { clip = false }
                    .background(centerBg, pillShape)
                    .border(
                        width = if (isCenterTurn) 1.8.dp else 1.dp,
                        color = if (isCenterTurn) centerPal.primary else if (colors.isNothing) colors.hairline else boardTheme.hudBorder.copy(alpha = 0.72f),
                        shape = pillShape
                    )
            ) {
                Row(
                    modifier = Modifier
                        .graphicsLayer { clip = false }
                        .padding(start = 8.dp, end = 4.dp, top = 0.dp, bottom = 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = centerPlayer?.handle ?: centerSeat.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = centerTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val homeCount = game.tokensForSeat(bottomCenterSeat).count { it == homeStep }
                        Text(
                            text = when {
                                centerPlayer?.isLeft == true -> "Left"
                                centerPlayer != null && !centerPlayer.isEffectivelyOnline -> "Offline · AI"
                                else -> "🏠 $homeCount/$tokensToWin"
                            },
                            style = MaterialTheme.typography.labelSmall.withTabularDigits().copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = when {
                                centerPlayer?.isLeft == true -> centerTextMuted
                                centerPlayer != null && !centerPlayer.isEffectivelyOnline -> colors.accentGold
                                isLightCard -> centerPal.dark
                                else -> centerPal.highlight
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val isCenterDiceRolling = tumblingSeat != null
                    Ludo3DTumbleDice(
                        diceValue = displayedDiceFace,
                        isRolling = isCenterDiceRolling,
                        canRoll = isMyRollPhase,
                        accentColor = centerPal.primary,
                        accentHighlight = centerPal.highlight,
                        accentDark = centerPal.dark,
                        dieSize = 38.dp,
                        touchTargetSize = 54.dp,
                        isProminent = isCenterTurn || isCenterDiceRolling,
                        tintBody = false,
                        pauseIdleAnimations = pauseIdleAnimations,
                        tumbleDurationMs = diceTumbleDurationMs,
                        hasRolled = hasRolled,
                        rollId = game.lastRoll.rollId,
                        isLocalRollPending = isLocalRollPending,
                        testTag = "hex_ludo_roll_dice_button",
                        modifier = Modifier.graphicsLayer { clip = false },
                        onRoll = { if (isMyRollPhase) onRollDice() }
                    )
                }
            }

            val rightPlayer = playersBySeat[bottomRightSeat]
            HexPlayerCompactPill(
                seatIdx = bottomRightSeat,
                player = rightPlayer,
                boardTheme = boardTheme,
                homeCount = game.tokensForSeat(bottomRightSeat).count { it == homeStep },
                tokensToWin = tokensToWin,
                isActiveTurn = game.turnSeat == bottomRightSeat && !isMatchFinished,
                isMe = mySeat == bottomRightSeat,
                isInVoice = isInVoice,
                momentumPercent = rightPlayer?.let { game.momentum[it.uid] } ?: 0,
                hasReadyCard = rightPlayer != null && !game.readyCard[rightPlayer.uid].isNullOrBlank(),
                canTapPlayer = rightPlayer != null && !rightPlayer.isLeft && rightPlayer.uid != effectiveUid,
                onTapPlayer = { if (rightPlayer != null) onTapPlayer(rightPlayer) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun HexSpeakingBorderOverlay(
    uid: String,
    isInVoice: Boolean,
    speakingColor: Color,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier
) {
    val isSpeaking = rememberIsPlayerSpeaking(uid, isInVoice)
    if (!isSpeaking) return
    Box(
        modifier = modifier.border(width = 1.6.dp, color = speakingColor, shape = shape)
    )
}

@Composable
private fun HexPlayerCompactPill(
    seatIdx: Int,
    player: LudoPlayer?,
    boardTheme: LudoBoardTheme,
    homeCount: Int,
    tokensToWin: Int,
    isActiveTurn: Boolean,
    isMe: Boolean,
    isInVoice: Boolean,
    momentumPercent: Int = 0,
    hasReadyCard: Boolean = false,
    canTapPlayer: Boolean,
    onTapPlayer: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (player == null) {
        Spacer(modifier = modifier.height(44.dp))
        return
    }
    val colors = MorganTheme.colors
    val tokens = com.example.ui.theme.nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)
    val isLightCard = colors.isNothing && !colors.isDark
    val pal = boardTheme.seatPalette(seatIdx)
    val isLeft = player.isLeft
    val isOfflineAi = !player.isEffectivelyOnline && !isLeft
    val pillShape = remember { RoundedCornerShape(12.dp) }

    val pillBg = when {
        isLeft && isLightCard -> colors.surfaceSubtle.copy(alpha = 0.90f)
        isLeft && colors.isDark -> colors.surfaceSubtle.copy(alpha = 0.85f)
        isLeft -> colors.surfaceSubtle.copy(alpha = 0.88f)
        isLightCard && isActiveTurn -> colors.surfaceElevated
        isLightCard -> colors.surface.copy(alpha = 0.94f)
        isActiveTurn -> pal.dark.copy(alpha = 0.65f)
        colors.isNothing -> colors.surface.copy(alpha = 0.92f)
        else -> boardTheme.hudCardBg.copy(alpha = 0.90f)
    }
    val nameColor = when {
        isLeft -> colors.textSecondary
        isLightCard || colors.isDark -> colors.textPrimary
        else -> Color.White
    }
    val subColor = when {
        isLeft -> colors.textSecondary
        isOfflineAi -> colors.accentGold
        isActiveTurn -> if (isLightCard) pal.dark else pal.highlight
        isLightCard || colors.isDark -> colors.textSecondary
        else -> Color(0xFFD6DCE8)
    }

    Box(
        modifier = modifier.height(44.dp)
    ) {
        Surface(
            shape = pillShape,
            color = pillBg,
            border = BorderStroke(
                width = if (isActiveTurn && !isLeft) 1.6.dp else 1.dp,
                color = when {
                    isLeft -> colors.hairline.copy(alpha = 0.72f)
                    isActiveTurn -> pal.primary
                    colors.isNothing -> colors.hairline
                    else -> boardTheme.hudBorder.copy(alpha = 0.65f)
                }
            ),
            modifier = Modifier
                .matchParentSize()
                .then(
                    if (canTapPlayer) {
                        Modifier
                            .clickable(onClick = onTapPlayer)
                            .testTag("hex_player_pill_seat_$seatIdx")
                    } else Modifier
                )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(modifier = Modifier.size(30.dp)) {
                    if (!isLeft && (momentumPercent > 0 || hasReadyCard)) {
                        androidx.compose.foundation.Canvas(modifier = Modifier.matchParentSize()) {
                            drawMomentumGaugeArc(
                                momentumPercent = momentumPercent,
                                hasReadyCard = hasReadyCard,
                                accentColor = pal.primary,
                                trackColor = tokens.hairline.copy(alpha = 0.45f),
                                readyGlowColor = tokens.nothingRed,
                                strokeWidthPx = 2.dp.toPx()
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .align(Alignment.Center)
                            .clip(CircleShape)
                            .background(pal.primary.copy(alpha = if (isLeft) 0.25f else 0.85f)),
                        contentAlignment = Alignment.Center
                    ) {
                        UserAvatar(
                            name = player.displayName.ifBlank { player.username },
                            photoUrl = player.photoUrl,
                            size = 22.dp
                        )
                    }
                    if (hasReadyCard && !isLeft) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(tokens.nothingRed)
                                .border(1.dp, Color.White, CircleShape)
                        )
                    }
                    if (!isLeft) {
                        VoiceAvatarMuteBadge(
                            uid = player.uid,
                            isInVoice = isInVoice,
                            badgeSize = 13.dp,
                            modifier = Modifier.align(Alignment.BottomEnd)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = player.handle,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp
                        ),
                        color = nameColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            isLeft -> "Left"
                            isOfflineAi -> "Offline · AI"
                            isMe -> "You · $homeCount/$tokensToWin"
                            else -> "🏠 $homeCount/$tokensToWin"
                        },
                        style = MaterialTheme.typography.labelSmall.withTabularDigits().copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = subColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        // Leaf-isolated speaking border overlay (zero recomposition of avatar/text)
        if (!isLeft) {
            HexSpeakingBorderOverlay(
                uid = player.uid,
                isInVoice = isInVoice,
                speakingColor = colors.success,
                shape = pillShape,
                modifier = Modifier.matchParentSize()
            )
        }
    }
}

/**
 * Host-only Players Management Dialog for Ludo matches.
 * Allows the room creator to inspect seat status and remove any non-left opponent.
 */
@Composable
internal fun LudoHostPlayersDialog(
    players: List<LudoPlayer>,
    hostUid: String,
    boardTheme: LudoBoardTheme,
    onRequestRemove: (LudoPlayer) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Match Players",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                players.forEach { p ->
                    val pal = boardTheme.seatPalette(p.seat)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (p.isLeft) Color.Gray else pal.primary)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = p.handle,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        p.uid == hostUid -> "Room Host"
                                        p.isLeft -> "Left"
                                        !p.isEffectivelyOnline -> "Offline · AI"
                                        else -> "${LudoSeat.fromIndex(p.seat).label} · Online"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        p.isLeft -> MaterialTheme.colorScheme.onSurfaceVariant
                                        !p.isEffectivelyOnline -> Color(0xFFD97706)
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            if (p.uid != hostUid && !p.isLeft) {
                                Surface(
                                    onClick = { onRequestRemove(p) },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier.testTag("ludo_host_dialog_remove_${p.seat}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PersonRemove,
                                            contentDescription = "Remove ${p.handle}",
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "Remove",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}
