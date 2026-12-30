package com.example.truthdare

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import com.example.ui.components.NothingMatrixLoader
import com.example.ui.theme.nothingTokensFor
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.AudioPlaybackUiState
import com.example.data.FeedbackManager
import com.example.data.MediaStorageService
import com.example.data.VoiceNoteRecorder
import com.example.data.feedback.FeedbackEventKind
import com.example.data.feedback.HapticKind
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorganMotion
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.withTabularDigits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Collapsible, 100% Non-Blocking Docked Live Stage for Group Chat Truth & Dare.
 * Pinned below the ConversationPane header while keeping normal GC messages, voice notes,
 * photos/videos, and Agora Live Voice completely unlocked underneath at every step.
 */
@Composable
fun TruthDareDockedStageCard(
    promptDraft: androidx.compose.runtime.MutableState<String>,
    session: TruthDareSession,
    currentUserId: String,
    isCollapsed: Boolean,
    audioState: AudioPlaybackUiState,
    onToggleAudioPlay: (String, String) -> Unit,
    onToggleCollapsed: () -> Unit,
    onSelectChoice: (TruthDareChoice) -> Unit,
    onPickRandomAsker: () -> Unit,
    onSubmitAskerPrompt: (promptText: String, audioUrl: String, durationSec: Int) -> Unit,
    responseReady: Boolean,
    onApproveCompletion: () -> Unit,
    onSubmitRating: (Int) -> Unit,
    onSpinNextPlayer: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onSaveLeaderboardToChat: () -> Unit,
    onShareFlexCard: () -> Unit,
    onPlayAgain: () -> Unit,
    onCloseArena: () -> Unit,
    onShowToast: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val isDark = colors.isDark
    val isHost = session.hostUid == currentUserId
    val round = session.currentRound
    val performer = session.playerByUid(round.performerUid)
    val asker = session.playerByUid(round.askerUid)
    val isPerformer = round.performerUid == currentUserId
    val isAsker = round.askerUid == currentUserId
    val ranked = remember(session.players, session.scores, session.participants) { session.rankedPlayers() }
    var isScoreboardPeekOpen by remember(session.chatId) { mutableStateOf(false) }

    val isNothing = colors.isNothing
    val nothingTokens = com.example.ui.theme.nothingTokensFor(isDark)
    val cardBg = if (isNothing) {
        nothingTokens.surfaceCard
    } else {
        colors.surface
    }
    val cardBorder: Brush = if (isNothing) {
        androidx.compose.ui.graphics.SolidColor(nothingTokens.hairlineStrong)
    } else {
        Brush.horizontalGradient(
            colors = listOf(TdDareEmber.copy(alpha = 0.52f), TdStageGold.copy(alpha = 0.44f), TdTruthTeal.copy(alpha = 0.52f))
        )
    }

    val phaseBadge = when (session.status) {
        TruthDareStatus.IDLE -> "READY"
        TruthDareStatus.SPINNING_PLAYER -> "SPIN WHEEL"
        TruthDareStatus.CHOOSING_TD -> "TRUTH OR DARE"
        TruthDareStatus.DISCUSS_PICK_ASKER -> "PICK ASKER"
        TruthDareStatus.ASKER_PROMPTING -> "CRAFT ${round.choice.label}"
        TruthDareStatus.PERFORMING_APPROVAL -> "LIVE ${round.choice.label}"
        TruthDareStatus.RATING -> "RATE 1–10"
        TruthDareStatus.ROUND_RESULT -> "SCORED ✓"
        TruthDareStatus.LEADERBOARD -> "LEADERBOARD"
    }

    val reducedMotion = LocalReducedMotion.current
    val chevronRotation by animateFloatAsState(
        targetValue = if (isCollapsed) 0f else 180f,
        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 135, easing = MorganMotion.ArriveEasing),
        label = "td_stage_chevron_rot"
    )
    Surface(
        shape = RoundedCornerShape(if (isNothing) 20.dp else 22.dp),
        color = cardBg,
        border = BorderStroke(1.dp, cardBorder),
        shadowElevation = if (isNothing) 0.dp else 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("truth_dare_live_stage")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 1. Compact Header Bar (always visible — tap to collapse/expand into 1-line mini bar)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (isCollapsed) FeedbackManager.playUiSelect() else FeedbackManager.playUiClose()
                        onToggleCollapsed()
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                val phaseAccent = if (isNothing) nothingTokens.nothingRed else TdDareEmber
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = phaseAccent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, phaseAccent.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            tint = phaseAccent,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = phaseBadge,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 9.5.sp,
                                letterSpacing = 0.5.sp
                            ).withTabularDigits(),
                            color = phaseAccent
                        )
                    }
                }

                val totalPlayers = session.participants.size.coerceAtLeast(1)
                val roundLabel = "R${round.roundNumber}/$totalPlayers"
                val collapsedSummary = remember(session, isCollapsed) {
                    if (!isCollapsed) {
                        "Truth & Dare · $roundLabel"
                    } else {
                        val pName = performer?.shortFirstName ?: "Player"
                        val aName = asker?.shortFirstName ?: "Asker"
                        val others = session.otherPlayerUids()
                        val otherCount = others.size.coerceAtLeast(1)
                        when (session.status) {
                            TruthDareStatus.IDLE -> "Truth & Dare · Tap to expand"
                            TruthDareStatus.SPINNING_PLAYER -> "$roundLabel · Spinning wheel · Tap to expand"
                            TruthDareStatus.CHOOSING_TD -> "$roundLabel · $pName choosing · Tap to expand"
                            TruthDareStatus.DISCUSS_PICK_ASKER -> "$roundLabel · $pName chose ${round.choice.label} · Pick Asker"
                            TruthDareStatus.ASKER_PROMPTING -> "$roundLabel · $aName crafting · Tap to expand"
                            TruthDareStatus.PERFORMING_APPROVAL -> {
                                val approved = session.approvedPlayerUids().size
                                "$roundLabel · Approved $approved/$otherCount · Tap to expand"
                            }
                            TruthDareStatus.RATING -> {
                                val rated = others.count { it in round.ratings }
                                "$roundLabel · Rated $rated/$otherCount · Tap to expand"
                            }
                            TruthDareStatus.ROUND_RESULT -> "$roundLabel · ${round.formattedAvgRating()}/10 ✓ · Tap to expand"
                            TruthDareStatus.LEADERBOARD -> "Final Leaderboard · Tap to expand"
                        }
                    }
                }
                Text(
                    text = collapsedSummary,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (ranked.isNotEmpty() && session.status != TruthDareStatus.LEADERBOARD) {
                    val topPts = ranked.firstOrNull()?.second?.formattedPoints() ?: "0.0"
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isScoreboardPeekOpen) TdStageGold.copy(alpha = 0.28f) else TdStageGold.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, TdStageGold.copy(alpha = if (isScoreboardPeekOpen) 0.9f else 0.45f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .morganBounceClick(pressedScale = 0.968f, playSound = false, haptic = false) {
                                val nextOpen = !isScoreboardPeekOpen
                                if (nextOpen) FeedbackManager.playUiSelect() else FeedbackManager.playUiClose()
                                isScoreboardPeekOpen = nextOpen
                            }
                            .testTag("td_top_scoreboard_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEvents,
                                contentDescription = "Toggle live scoreboard",
                                tint = TdStageGold,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = topPts,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 10.5.sp
                                ).withTabularDigits(),
                                color = TdStageGold
                            )
                        }
                    }
                }

                if (isHost && session.status != TruthDareStatus.LEADERBOARD) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.surfaceElevated,
                        border = BorderStroke(1.dp, colors.hairline),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .morganBounceClick(pressedScale = 0.968f) {
                                onOpenLeaderboard()
                            }
                            .testTag("td_end_game_btn")
                    ) {
                        Text(
                            text = "End",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            ),
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }

                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = if (isCollapsed) "Expand Truth & Dare stage" else "Collapse Truth & Dare stage",
                    tint = colors.textSecondary,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = chevronRotation }
                )
            }

            // Quick Scoreboard Peek when collapsed (Token Q 90ms content fade)
            AnimatedVisibility(
                visible = isCollapsed && isScoreboardPeekOpen && ranked.isNotEmpty(),
                enter = if (reducedMotion) EnterTransition.None else expandVertically(tween(135, easing = MorganMotion.ArriveEasing)) + fadeIn(MorganMotion.QuietChangeTween),
                exit = if (reducedMotion) ExitTransition.None else shrinkVertically(tween(110, easing = MorganMotion.ExitEasing)) + fadeOut(MorganMotion.QuietChangeTween)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                ) {
                    MiniGroupScoreboardStrip(
                        ranked = ranked,
                        activePerformerUid = round.performerUid,
                        completedPerformers = session.completedPerformers.toSet()
                    )
                }
            }

            // 2. Collapsible Stage Body (Token Q 90ms fade)
            AnimatedVisibility(
                visible = !isCollapsed,
                enter = if (reducedMotion) EnterTransition.None else expandVertically(tween(135, easing = MorganMotion.ArriveEasing)) + fadeIn(MorganMotion.QuietChangeTween),
                exit = if (reducedMotion) ExitTransition.None else shrinkVertically(tween(110, easing = MorganMotion.ExitEasing)) + fadeOut(MorganMotion.QuietChangeTween)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (session.status != TruthDareStatus.LEADERBOARD && ranked.isNotEmpty()) {
                        MiniGroupScoreboardStrip(
                            ranked = ranked,
                            activePerformerUid = round.performerUid,
                            completedPerformers = session.completedPerformers.toSet()
                        )
                    }

                    AnimatedContent(
                        targetState = session.status,
                        transitionSpec = { fadeIn(tween(170)) togetherWith fadeOut(tween(130)) },
                        label = "td_stage_phase"
                    ) { status ->
                        when (status) {
                            TruthDareStatus.IDLE -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Ready to spin the Group Chat wheel!",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = colors.textPrimary
                                    )
                                    Button(
                                        onClick = {
                                            FeedbackManager.dispatchUi(FeedbackEventKind.TD_SPIN_START)
                                            onPlayAgain()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = TdDareEmber, contentColor = Color.White),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.testTag("td_idle_spin_btn")
                                    ) {
                                        Text("Spin Wheel", fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                            }

                            TruthDareStatus.SPINNING_PLAYER -> {
                                TruthDarePhysicsWheel(
                                    participants = session.orderedPlayers(),
                                    completedPerformers = session.completedPerformers.toSet(),
                                    winnerPlayer = performer,
                                    spinStartAtMs = round.spinStartAtMs,
                                    spinDurationMs = round.spinDurationMs,
                                    spinStartAngle = round.spinStartAngle,
                                    spinTargetAngle = round.spinTargetAngle,
                                    onSpinSettled = {},
                                    isStageVisible = !isCollapsed,
                                    isLocalParticipant = currentUserId in session.participants
                                )
                            }

                            TruthDareStatus.CHOOSING_TD -> {
                                Step1ChoosingTruthOrDareBody(
                                    roundNumber = round.roundNumber,
                                    isPerformer = isPerformer,
                                    performer = performer,
                                    onSelectChoice = onSelectChoice
                                )
                            }

                            TruthDareStatus.DISCUSS_PICK_ASKER -> {
                                Step2DiscussPickAskerBody(
                                    session = session,
                                    isPerformer = isPerformer,
                                    performer = performer,
                                    onPickRandomAsker = onPickRandomAsker
                                )
                            }

                            TruthDareStatus.ASKER_PROMPTING -> {
                                Step3AskerPromptingBody(
                                    promptDraft = promptDraft,
                                    chatId = session.chatId,
                                    round = round,
                                    isAsker = isAsker,
                                    isHost = isHost,
                                    performer = performer,
                                    asker = asker,
                                    audioState = audioState,
                                    onToggleAudioPlay = onToggleAudioPlay,
                                    onSubmitAskerPrompt = onSubmitAskerPrompt,
                                    onShowToast = onShowToast
                                )
                            }

                            TruthDareStatus.PERFORMING_APPROVAL -> {
                                Step4PerformingApprovalBody(
                                    session = session,
                                    currentUserId = currentUserId,
                                    isPerformer = isPerformer,
                                    performer = performer,
                                    asker = asker,
                                    audioState = audioState,
                                    onToggleAudioPlay = onToggleAudioPlay,
                                    responseReady = responseReady,
                                    onApproveCompletion = onApproveCompletion
                                )
                            }

                            TruthDareStatus.RATING -> {
                                Step5RatingBody(
                                    session = session,
                                    currentUserId = currentUserId,
                                    isPerformer = isPerformer,
                                    performer = performer,
                                    onSubmitRating = onSubmitRating
                                )
                            }

                            TruthDareStatus.ROUND_RESULT -> {
                                Step5RoundResultBody(
                                    session = session,
                                    isHost = isHost,
                                    isPerformer = isPerformer,
                                    performer = performer,
                                    onSpinNextPlayer = onSpinNextPlayer,
                                    onOpenLeaderboard = onOpenLeaderboard
                                )
                            }

                            TruthDareStatus.LEADERBOARD -> {
                                Step6FinalLeaderboardBody(
                                    ranked = ranked,
                                    leaderboardSaved = session.leaderboardSaved,
                                    onSaveLeaderboardToChat = onSaveLeaderboardToChat,
                                    onShareFlexCard = onShareFlexCard,
                                    onPlayAgain = onPlayAgain,
                                    onCloseArena = onCloseArena
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniGroupScoreboardStrip(
    ranked: List<Pair<TruthDarePlayer, PlayerTdScore>>,
    activePerformerUid: String,
    completedPerformers: Set<String>
) {
    val colors = MorganTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ranked.forEachIndexed { idx, (player, score) ->
            val isPerformer = player.uid == activePerformerUid
            val isDone = player.uid in completedPerformers
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = when {
                    isPerformer -> TdStageGold.copy(alpha = 0.16f)
                    isDone -> colors.surfaceElevated.copy(alpha = 0.55f)
                    else -> colors.surfaceElevated.copy(alpha = 0.88f)
                },
                border = BorderStroke(
                    width = if (isPerformer) 1.25.dp else 0.75.dp,
                    color = when {
                        isPerformer -> TdStageGold
                        isDone -> TdPassEmerald.copy(alpha = 0.45f)
                        else -> colors.hairline.copy(alpha = 0.75f)
                    }
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (idx == 0 && score.totalPoints > 0.0) {
                        Text(text = "👑", fontSize = 11.sp)
                    }
                    Text(
                        text = player.shortFirstName,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isPerformer) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 11.sp,
                            textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        color = if (isDone) colors.textSecondary else colors.textPrimary,
                        maxLines = 1
                    )
                    Text(
                        text = score.formattedPoints(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 11.sp
                        ).withTabularDigits(),
                        color = TdStageGold
                    )
                    if (isDone) {
                        Text(
                            text = "✓",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Black,
                                fontSize = 10.5.sp
                            ),
                            color = TdPassEmerald
                        )
                    }
                }
            }
        }
    }
}

/**
 * Step 1: CHOOSING_TD
 * Only `performerUid` sees the bold TRUTH / DARE buttons.
 * Everyone else sees a live pulsing status indicator: "@performer is choosing between Truth and Dare..."
 */
@Composable
private fun Step1ChoosingTruthOrDareBody(
    roundNumber: Int,
    isPerformer: Boolean,
    performer: TruthDarePlayer?,
    onSelectChoice: (TruthDareChoice) -> Unit
) {
    val colors = MorganTheme.colors
    val reducedMotion = LocalReducedMotion.current
    val pulseAlpha = if (reducedMotion) {
        0.85f
    } else {
        val pulseTransition = rememberInfiniteTransition(label = "td_choosing_pulse")
        pulseTransition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(900, easing = EaseInOutSine),
                repeatMode = RepeatMode.Reverse
            ),
            label = "td_choosing_alpha"
        ).value
    }
    var pickedChoice by remember(roundNumber) { mutableStateOf<TruthDareChoice?>(null) }
    val truthLiftDp by animateDpAsState(
        targetValue = if (pickedChoice == TruthDareChoice.TRUTH) (-2).dp else 0.dp,
        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 115, easing = MorganMotion.ArriveEasing),
        label = "td_truth_lift"
    )
    val dareLiftDp by animateDpAsState(
        targetValue = if (pickedChoice == TruthDareChoice.DARE) (-2).dp else 0.dp,
        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 115, easing = MorganMotion.ArriveEasing),
        label = "td_dare_lift"
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MorganSquircleAvatar(
                name = performer?.bestName ?: "Player",
                photoUrl = performer?.photoUrl.orEmpty(),
                size = 38.dp,
                seed = performer?.uid ?: "td"
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isPerformer) {
                        "Your turn — pick Truth or Dare!"
                    } else {
                        "${performer?.mentionHandle ?: "@Player"} is on the hot seat!"
                    },
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = colors.textPrimary
                )
                if (!isPerformer) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .alpha(pulseAlpha)
                                .clip(CircleShape)
                                .background(TdStageGold)
                        )
                        Text(
                            text = "${performer?.mentionHandle ?: "@Player"} is choosing between Truth and Dare...",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = colors.textSecondary
                        )
                    }
                } else {
                    Text(
                        text = "Round $roundNumber · Everyone will see your pick live",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = colors.textSecondary
                    )
                }
            }
        }

        if (isPerformer) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.success.copy(alpha = if (pickedChoice == TruthDareChoice.TRUTH) 0.24f else 0.16f),
                    border = BorderStroke(1.5.dp, colors.success),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .graphicsLayer { translationY = truthLiftDp.toPx() }
                        .clip(RoundedCornerShape(14.dp))
                        .morganBounceClick(pressedScale = 0.968f, playSound = false, haptic = false) {
                            if (pickedChoice == null) {
                                pickedChoice = TruthDareChoice.TRUTH
                                FeedbackManager.dispatchUi(FeedbackEventKind.TD_TRUTH_CHOOSE)
                                onSelectChoice(TruthDareChoice.TRUTH)
                            }
                        }
                        .testTag("td_choose_truth_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = colors.success,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "TRUTH",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp
                            ),
                            color = colors.textPrimary
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.gold.copy(alpha = if (pickedChoice == TruthDareChoice.DARE) 0.24f else 0.16f),
                    border = BorderStroke(1.5.dp, colors.gold),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .graphicsLayer { translationY = dareLiftDp.toPx() }
                        .clip(RoundedCornerShape(14.dp))
                        .morganBounceClick(pressedScale = 0.968f, playSound = false, haptic = false) {
                            if (pickedChoice == null) {
                                pickedChoice = TruthDareChoice.DARE
                                FeedbackManager.dispatchUi(FeedbackEventKind.TD_DARE_CHOOSE)
                                onSelectChoice(TruthDareChoice.DARE)
                            }
                        }
                        .testTag("td_choose_dare_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = colors.gold,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "DARE",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp
                            ),
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }
    }
}

/**
 * Step 2: DISCUSS_PICK_ASKER
 * Broadcasts "@performer chose DARE!" / "TRUTH!" so the group can chat freely below,
 * then tap "Pick Random Asker" (excluding anyone who already asked).
 */
@Composable
private fun Step2DiscussPickAskerBody(
    session: TruthDareSession,
    isPerformer: Boolean,
    performer: TruthDarePlayer?,
    onPickRandomAsker: () -> Unit
) {
    val colors = MorganTheme.colors
    val choice = session.currentRound.choice
    val isDare = choice == TruthDareChoice.DARE
    val accent = if (isDare) TdDareEmber else TdTruthTeal
    val unusedEligibleCount = session.participants.count {
        it != session.currentRound.performerUid && it !in session.usedAskers
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = accent.copy(alpha = 0.14f),
            border = BorderStroke(1.1.dp, accent.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isDare) Icons.Rounded.LocalFireDepartment else Icons.Rounded.Casino,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${performer?.mentionHandle ?: "@Player"} chose ${choice.label}!",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = accent
                    )
                    Text(
                        text = "Chat below to brainstorm ideas, then pick a random Asker.",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                        color = colors.textSecondary
                    )
                }
            }
        }

        if (!isPerformer) {
            Button(
                onClick = {
                    FeedbackManager.playUiSelect()
                    onPickRandomAsker()
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(vertical = 11.dp, horizontal = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag("td_pick_random_asker_btn")
            ) {
                Icon(Icons.Rounded.Casino, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    text = if (unusedEligibleCount > 0) {
                        "Pick Random Asker ($unusedEligibleCount unused)"
                    } else {
                        "Pick Random Asker"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.5.sp
                    )
                )
            }
        } else {
            Text(
                text = "Group is picking who asks your ${choice.label.lowercase()}… chat is open below!",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                color = colors.textSecondary
            )
        }
    }
}

/**
 * Step 3: ASKER_PROMPTING
 * Gives `askerUid` a dedicated inline space to TYPE their prompt AND/OR RECORD a Voice Note (VN)
 * directly inside the stage (uploaded to Supabase Storage `chat` bucket).
 */
@Composable
private fun Step3AskerPromptingBody(
    promptDraft: androidx.compose.runtime.MutableState<String>,
    chatId: String,
    round: TruthDareRound,
    isAsker: Boolean,
    isHost: Boolean,
    performer: TruthDarePlayer?,
    asker: TruthDarePlayer?,
    audioState: AudioPlaybackUiState,
    onToggleAudioPlay: (String, String) -> Unit,
    onSubmitAskerPrompt: (promptText: String, audioUrl: String, durationSec: Int) -> Unit,
    onShowToast: (String) -> Unit
) {
    val colors = MorganTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val choiceAccent = if (round.choice == TruthDareChoice.DARE) TdDareEmber else TdTruthTeal

    var draftPrompt by promptDraft
    val stageRecorder = remember(context) { VoiceNoteRecorder(context) }
    val storageService = remember { MediaStorageService() }

    var isRecordingVn by remember(round.roundNumber, round.askerUid) { mutableStateOf(false) }
    var recElapsedSec by remember(round.roundNumber, round.askerUid) { mutableIntStateOf(0) }
    var recAmplitude by remember(round.roundNumber, round.askerUid) { mutableFloatStateOf(0.25f) }
    var recordedFile by remember(round.roundNumber, round.askerUid) { mutableStateOf<File?>(null) }
    var recordedDurationSec by remember(round.roundNumber, round.askerUid) { mutableIntStateOf(0) }
    var isUploading by remember(round.roundNumber, round.askerUid) { mutableStateOf(false) }

    DisposableEffect(round.roundNumber, round.askerUid) {
        onDispose {
            stageRecorder.cancelAndDelete()
            recordedFile?.let { runCatching { it.delete() } }
        }
    }

    LaunchedEffect(isRecordingVn) {
        FeedbackManager.setMicRecordingActive(isRecordingVn)
        if (isRecordingVn) {
            recElapsedSec = 0
            var elapsedMs = 0L
            while (isRecordingVn) {
                delay(90L)
                elapsedMs += 90L
                recAmplitude = stageRecorder.getAmplitudeFraction().coerceAtLeast(0.18f)
                recElapsedSec = (elapsedMs / 1000L).toInt()
            }
        }
    }

    val startRecordingInternal: () -> Unit = {
        recordedFile?.let { runCatching { it.delete() } }
        recordedFile = null
        recordedDurationSec = 0
        // Single H2 BEFORE capture begins
        FeedbackManager.playUiHapticOnly(HapticKind.H2)
        stageRecorder.startRecording()
            .onSuccess {
                isRecordingVn = true
            }
            .onFailure { err ->
                onShowToast(err.localizedMessage ?: "Couldn't start microphone")
            }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startRecordingInternal()
        } else {
            onShowToast("Microphone permission is needed to record a Voice Note.")
        }
    }

    val reducedMotion = LocalReducedMotion.current
    val pulseAlpha = if (reducedMotion) {
        0.85f
    } else {
        val pulseTransition = rememberInfiniteTransition(label = "td_prompting_pulse")
        pulseTransition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(900, easing = EaseInOutSine),
                repeatMode = RepeatMode.Reverse
            ),
            label = "td_prompting_alpha"
        ).value
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = choiceAccent
            ) {
                Text(
                    text = round.choice.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.7.sp
                    ),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            if (isAsker) {
                Text(
                    text = "You're the Asker! Type or record a VN for ${performer?.mentionHandle ?: "@Player"}",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontSize = 12.5.sp),
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .alpha(pulseAlpha)
                            .clip(CircleShape)
                            .background(choiceAccent)
                    )
                    Text(
                        text = "${asker?.mentionHandle ?: "@Asker"} is preparing a ${round.choice.label} for ${performer?.mentionHandle ?: "@Player"}...",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp),
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (isAsker || (asker == null && isHost)) {
            OutlinedTextField(
                value = draftPrompt,
                onValueChange = { draftPrompt = it.take(260) },
                enabled = !isUploading,
                placeholder = {
                    Text(
                        text = "Type your ${round.choice.label} for ${performer?.mentionHandle ?: "@Player"}...",
                        style = MaterialTheme.typography.bodySmall
                    )
                },
                minLines = 1,
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = choiceAccent,
                    unfocusedBorderColor = colors.hairline
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("td_prompt_input")
            )

            // Live VN Recording / Preview Bar
            if (isRecordingVn) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = TdFailCoral.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, TdFailCoral.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .alpha(pulseAlpha)
                                .clip(CircleShape)
                                .background(TdFailCoral)
                        )
                        Text(
                            text = "Recording VN · ${formatSecondsMmSs(recElapsedSec)}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.ExtraBold
                            ).withTabularDigits(),
                            color = TdFailCoral
                        )
                        // Mini live amplitude waveform bars
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(0.55f, 0.9f, 0.7f, 1.0f, 0.65f, 0.85f).forEach { mult ->
                                val barH = (6f + recAmplitude * 16f * mult).dp
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(barH)
                                        .clip(CircleShape)
                                        .background(TdFailCoral)
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                stageRecorder.cancelAndDelete()
                                isRecordingVn = false
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancel recording", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                        }
                        Surface(
                            shape = CircleShape,
                            color = TdFailCoral,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .morganBounceClick(pressedScale = 0.968f, playSound = false, haptic = false) {
                                    isRecordingVn = false
                                    FeedbackManager.setMicRecordingActive(false)
                                    stageRecorder.stopAndCollect()
                                        .onSuccess { (file, durSec) ->
                                            FeedbackManager.playUiHapticOnly(HapticKind.H2)
                                            recordedFile = file
                                            recordedDurationSec = durSec
                                        }
                                        .onFailure { err ->
                                            onShowToast(err.localizedMessage ?: "Recording too short")
                                        }
                                }
                                .testTag("td_stop_vn_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Stop, contentDescription = "Stop recording", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            } else if (recordedFile != null) {
                val localPath = recordedFile?.absolutePath.orEmpty()
                val previewPlayId = "td_draft_vn_$localPath"
                val isPreviewPlaying = audioState.activeMessageId == previewPlayId && audioState.isPlaying
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = choiceAccent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, choiceAccent.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(choiceAccent)
                                .morganBounceClick(pressedScale = 0.92f) {
                                    onToggleAudioPlay(previewPlayId, localPath)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPreviewPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Preview voice note",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Voice Note Ready",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "${formatSecondsMmSs(recordedDurationSec)} · Tap Send ${round.choice.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                        IconButton(
                            onClick = {
                                recordedFile?.let { runCatching { it.delete() } }
                                recordedFile = null
                                recordedDurationSec = 0
                            },
                            enabled = !isUploading,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove voice note", tint = TdFailCoral, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Action Row: Record VN + Shuffle Idea + Send
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isRecordingVn) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (recordedFile != null) choiceAccent.copy(alpha = 0.18f) else colors.surfaceElevated,
                        border = BorderStroke(1.dp, choiceAccent.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .height(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .morganBounceClick(pressedScale = 0.94f) {
                                if (isUploading) return@morganBounceClick
                                val hasMic = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMic) {
                                    startRecordingInternal()
                                } else {
                                    micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                            .testTag("td_record_vn_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = "Record Voice Note",
                                tint = choiceAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (recordedFile != null) "Re-VN" else "VN",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.dp, TdStageGold.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .height(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .morganBounceClick(pressedScale = 0.968f) {
                            if (isUploading) return@morganBounceClick
                            draftPrompt = TruthDarePrompts.randomIdea(round.choice, exclude = draftPrompt)
                        }
                        .testTag("td_shuffle_idea_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Shuffle prompt idea",
                            tint = TdStageGold,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Idea",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                    }
                }

                val canSend = !isUploading && !isRecordingVn && (draftPrompt.trim().isNotEmpty() || recordedFile != null)
                Button(
                    onClick = {
                        if (!canSend) return@Button
                        val cleanText = draftPrompt.trim()
                        val vnFile = recordedFile
                        val vnDur = recordedDurationSec
                        if (vnFile == null) {
                            FeedbackManager.playMessageSent("td_prompt_${round.roundNumber}", chatId)
                            onSubmitAskerPrompt(cleanText, "", 0)
                        } else {
                            isUploading = true
                            scope.launch {
                                val fileReady = withContext(Dispatchers.IO) {
                                    vnFile.exists() && vnFile.length() > 0L
                                }
                                if (!fileReady) {
                                    isUploading = false
                                    onShowToast("Voice note file unavailable. Try recording again.")
                                    return@launch
                                }
                                val safeChatId = chatId.ifBlank { "truth_dare" }
                                    .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                                val fileName = "td_vn_${System.currentTimeMillis()}.m4a"
                                val uploadRes = storageService.uploadFileStream(
                                    chatId = safeChatId,
                                    objectPath = "chats/$safeChatId/$fileName",
                                    file = vnFile,
                                    contentType = "audio/mp4"
                                )
                                isUploading = false
                                uploadRes.onSuccess { uploaded ->
                                    FeedbackManager.playMessageSent("td_prompt_vn_${round.roundNumber}", chatId)
                                    runCatching { vnFile.delete() }
                                    recordedFile = null
                                    onSubmitAskerPrompt(cleanText, uploaded.publicUrl, vnDur.coerceAtLeast(1))
                                }.onFailure { err ->
                                    onShowToast(err.localizedMessage ?: "Couldn't upload voice note")
                                }
                            }
                        }
                    },
                    enabled = canSend,
                    colors = ButtonDefaults.buttonColors(containerColor = choiceAccent, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .testTag("td_send_challenge_btn")
                ) {
                    if (isUploading) {
                        NothingMatrixLoader(
                            sizeDp = 18.dp,
                            tokens = nothingTokensFor(isDark = true).copy(
                                inkPrimary = Color.White,
                                nothingRed = Color.White
                            )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Uploading…", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    } else {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Send ${round.choice.label}", fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

/**
 * Step 4: PERFORMING_APPROVAL
 * Pinned active challenge (text + playable VN) with live multi-user Approval Status Strip
 * showing Emerald Approved chips vs. Muted Waiting chips. Unlocks RATING once ALL other players approve.
 */
@Composable
private fun Step4PerformingApprovalBody(
    session: TruthDareSession,
    currentUserId: String,
    isPerformer: Boolean,
    performer: TruthDarePlayer?,
    asker: TruthDarePlayer?,
    audioState: AudioPlaybackUiState,
    onToggleAudioPlay: (String, String) -> Unit,
    responseReady: Boolean,
    onApproveCompletion: () -> Unit
) {
    val colors = MorganTheme.colors
    val round = session.currentRound
    val choiceAccent = if (round.choice == TruthDareChoice.DARE) TdDareEmber else TdTruthTeal
    val others = session.otherPlayerUids()
    val approvedUids = session.approvedPlayerUids()
    val waitingUids = session.waitingApprovalUids()
    val iApproved = currentUserId in approvedUids

    val stageAudioId = "td_stage_r${round.roundNumber}_${round.spinStartAtMs}"
    val isStagePlaying = audioState.activeMessageId == stageAudioId && audioState.isPlaying
    val isStageBuffering = audioState.activeMessageId == stageAudioId && audioState.isBuffering

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        // Active Pinned Challenge Card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = choiceAccent.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, choiceAccent.copy(alpha = 0.48f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${round.choice.label} · ${asker?.mentionHandle ?: "@Asker"} → ${performer?.mentionHandle ?: "@Player"}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.5.sp,
                        fontSize = 10.5.sp
                    ),
                    color = choiceAccent
                )
                if (round.promptText.isNotBlank()) {
                    Text(
                        text = round.promptText,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            lineHeight = 19.sp
                        ),
                        color = colors.textPrimary
                    )
                }
                if (round.hasVoicePrompt) {
                    TruthDareVoicePromptPill(
                        label = "Play ${asker?.shortFirstName ?: "Asker"}'s Voice ${round.choice.label}",
                        durationSec = round.promptAudioDurationSec,
                        accent = choiceAccent,
                        isPlaying = isStagePlaying,
                        isBuffering = isStageBuffering,
                        onClick = {
                            FeedbackManager.playUiTap()
                            onToggleAudioPlay(stageAudioId, round.promptAudioUrl)
                        }
                    )
                }
            }
        }

        // Live Approval Status Strip (Approved vs. Waiting)
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Approved (${approvedUids.size} / ${others.size.coerceAtLeast(1)})",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp
                    ).withTabularDigits(),
                    color = TdPassEmerald
                )
                if (waitingUids.isNotEmpty()) {
                    val waitingNames = waitingUids.take(3).joinToString(", ") { uid ->
                        session.playerByUid(uid)?.mentionHandle ?: "@Player"
                    } + if (waitingUids.size > 3) " +${waitingUids.size - 3}" else ""
                    Text(
                        text = "Waiting: $waitingNames",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                others.forEach { uid ->
                    val p = session.playerByUid(uid)
                    val isApproved = uid in approvedUids
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isApproved) TdPassEmerald.copy(alpha = 0.16f) else colors.surfaceElevated,
                        border = BorderStroke(
                            width = if (isApproved) 1.2.dp else 0.8.dp,
                            color = if (isApproved) TdPassEmerald else colors.hairline
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 4.dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .border(
                                        width = if (isApproved) 1.5.dp else 0.dp,
                                        color = if (isApproved) TdPassEmerald else Color.Transparent,
                                        shape = CircleShape
                                    )
                                    .padding(1.dp)
                            ) {
                                MorganSquircleAvatar(
                                    name = p?.bestName ?: "Player",
                                    photoUrl = p?.photoUrl.orEmpty(),
                                    size = 18.dp,
                                    seed = uid
                                )
                            }
                            Text(
                                text = p?.shortFirstName ?: "Player",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isApproved) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 11.sp
                                ),
                                color = if (isApproved) colors.textPrimary else colors.textSecondary
                            )
                            if (isApproved) {
                                Text(
                                    text = "✓",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Black,
                                        fontSize = 11.sp
                                    ),
                                    color = TdPassEmerald
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isPerformer) {
            Text(
                text = if (responseReady) "Message received. Waiting for everyone to approve."
                    else "Send a message, voice note or photo in this chat to unlock approval.",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                color = colors.textSecondary
            )
        } else if (iApproved) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = TdPassEmerald.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, TdPassEmerald.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = TdPassEmerald, modifier = Modifier.size(16.dp))
                    Text(
                        text = "You approved ✓ · Waiting for ${waitingUids.size} more to unlock 1–10 rating",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = TdPassEmerald
                    )
                }
            }
        } else {
            if (!responseReady) {
                Text(
                    text = "Waiting for ${performer?.mentionHandle ?: "the performer"} to send a message in this chat.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            val approveEnabled = responseReady && currentUserId in others
            Button(
                enabled = approveEnabled,
                onClick = {
                    if (!approveEnabled) return@Button
                    FeedbackManager.playUiSelect()
                    onApproveCompletion()
                },
                colors = ButtonDefaults.buttonColors(containerColor = TdPassEmerald, contentColor = Color.White),
                shape = RoundedCornerShape(13.dp),
                contentPadding = PaddingValues(vertical = 10.dp, horizontal = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("td_approve_completion_btn")
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Approve Completion ✓",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.5.sp
                    )
                )
            }
        }
    }
}

/**
 * Step 5: RATING
 * Unlocked once ALL other players approve. Every non-performer submits a 1–10 rating.
 * Hides individual scores until everyone submits; live counter shows "Rated: X / N".
 */
@Composable
private fun Step5RatingBody(
    session: TruthDareSession,
    currentUserId: String,
    isPerformer: Boolean,
    performer: TruthDarePlayer?,
    onSubmitRating: (Int) -> Unit
) {
    val colors = MorganTheme.colors
    val round = session.currentRound
    val others = session.otherPlayerUids()
    val ratedCount = others.count { it in round.ratings }
    val totalVoters = others.size.coerceAtLeast(1)
    val mySubmitted = round.ratings[currentUserId]
    var selectedScore by remember(round.roundNumber, round.performerUid) { mutableIntStateOf(8) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isPerformer) {
                    "Everyone is rating your ${round.choice.label}!"
                } else {
                    "Rate ${performer?.mentionHandle ?: "@Player"}'s ${round.choice.label} (1–10)"
                },
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = TdStageGold.copy(alpha = 0.16f)
            ) {
                Text(
                    text = "Rated: $ratedCount / $totalVoters",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp
                    ).withTabularDigits(),
                    color = TdStageGold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }

        if (isPerformer) {
            Text(
                text = "All approvals in ✓ · Waiting for $ratedCount/$totalVoters ratings to reveal your score…",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = colors.textSecondary
            )
        } else if (mySubmitted != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = TdStageGold.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, TdStageGold.copy(alpha = 0.50f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "You rated $mySubmitted / 10 ✓ · Waiting for the rest of the group ($ratedCount/$totalVoters)",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = TdStageGold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                )
            }
        } else {
            // Tactile 1..10 rating pills (2 clean rows of 5 so every target is generous and easy to tap)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1..5, 6..10).forEach { range ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        range.forEach { num ->
                            val isSelected = selectedScore == num
                            val pillColor = when {
                                isSelected && num >= 8 -> TdPassEmerald
                                isSelected && num >= 5 -> TdStageGold
                                isSelected -> TdDareEmber
                                else -> colors.surfaceElevated
                            }
                            Surface(
                                shape = RoundedCornerShape(11.dp),
                                color = pillColor,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) Color.White.copy(alpha = 0.55f) else colors.hairline
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .morganBounceClick(pressedScale = 0.968f, playSound = false, haptic = false) {
                                        if (selectedScore != num) {
                                            FeedbackManager.playUiSelect()
                                            selectedScore = num
                                        }
                                    }
                                    .testTag("td_rate_pill_$num")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "$num",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = DisplayFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 14.sp
                                        ).withTabularDigits(),
                                        color = if (isSelected) {
                                            if (num in 5..7) Color(0xFF141110) else Color.White
                                        } else {
                                            colors.textPrimary
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    FeedbackManager.playUiSelect()
                    onSubmitRating(selectedScore)
                },
                colors = ButtonDefaults.buttonColors(containerColor = TdDareEmber, contentColor = Color.White),
                shape = RoundedCornerShape(13.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .testTag("td_submit_rating_btn")
            ) {
                Text(
                    text = "Submit Rating ($selectedScore / 10)",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.5.sp
                    )
                )
            }
        }
    }
}

/**
 * Crisp Round Result reveal (`8.8 / 10 ✓`) -> "Spin Next Player" or auto-advance to Final Leaderboard
 * once every player has had 1 turn (`completedPerformers.size == participants.size`).
 */
@Composable
private fun Step5RoundResultBody(
    session: TruthDareSession,
    isHost: Boolean,
    isPerformer: Boolean,
    performer: TruthDarePlayer?,
    onSpinNextPlayer: () -> Unit,
    onOpenLeaderboard: () -> Unit
) {
    val colors = MorganTheme.colors
    val reducedMotion = LocalReducedMotion.current
    val round = session.currentRound
    val allDone = session.allPlayersCompleted()
    val remainingCount = session.remainingPerformerUids().size

    var revealTriggered by remember(round.roundNumber, round.performerUid) { mutableStateOf(false) }
    LaunchedEffect(round.roundNumber, round.performerUid) {
        revealTriggered = true
    }
    val revealProgress by animateFloatAsState(
        targetValue = if (revealTriggered) 1f else 0f,
        animationSpec = if (reducedMotion) snap() else MorganMotion.ResultRevealTween,
        label = "td_round_result_reveal"
    )
    val goldSweepProgress by animateFloatAsState(
        targetValue = if (revealTriggered) 1f else 0f,
        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 360, easing = MorganMotion.ArriveEasing),
        label = "td_round_result_gold_sweep"
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.success.copy(alpha = 0.14f),
            border = BorderStroke(1.2.dp, colors.success.copy(alpha = 0.58f)),
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val s = if (reducedMotion) 1f else 0.975f + 0.025f * revealProgress
                    scaleX = s
                    scaleY = s
                    translationY = if (reducedMotion) 0f else (1f - revealProgress) * 8.dp.toPx()
                    alpha = if (reducedMotion) 1f else revealProgress
                }
                .drawWithContent {
                    drawContent()
                    if (!reducedMotion && goldSweepProgress > 0.01f && goldSweepProgress < 0.99f) {
                        val sweepX = size.width * goldSweepProgress
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, colors.gold.copy(alpha = 0.65f), Color.Transparent),
                                startX = sweepX - 48.dp.toPx(),
                                endX = sweepX + 48.dp.toPx()
                            ),
                            cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(TdPassEmerald),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(21.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${round.formattedAvgRating()} / 10  ✓",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Black,
                            fontSize = 18.sp
                        ).withTabularDigits(),
                        color = TdPassEmerald
                    )
                    Text(
                        text = "${performer?.mentionHandle ?: "@Player"} added +${round.formattedAvgRating()} pts & crossed off the wheel!",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                        color = colors.textSecondary
                    )
                }
            }
        }

        if (allDone) {
            Button(
                onClick = {
                    FeedbackManager.playUiTap()
                    onOpenLeaderboard()
                },
                colors = ButtonDefaults.buttonColors(containerColor = TdStageGold, contentColor = Color(0xFF141110)),
                shape = RoundedCornerShape(13.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .testTag("td_view_final_leaderboard_btn")
            ) {
                Icon(Icons.Rounded.EmojiEvents, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("View Final Leaderboard", fontWeight = FontWeight.ExtraBold, fontSize = 13.5.sp)
            }
        } else {
            Button(
                onClick = {
                    FeedbackManager.dispatchUi(FeedbackEventKind.TD_SPIN_START)
                    onSpinNextPlayer()
                },
                colors = ButtonDefaults.buttonColors(containerColor = TdDareEmber, contentColor = Color.White),
                shape = RoundedCornerShape(13.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .testTag("td_spin_next_player_btn")
            ) {
                Icon(Icons.Rounded.Casino, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Spin Next Player ($remainingCount left)",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.5.sp
                )
            }
        }
    }
}

/**
 * Step 6: LEADERBOARD & "Save Leaderboard to Group Chat"
 * Displays final ranked podium (#1, #2, #3...) with avatars and scores out of 10,
 * plus a prominent button to save a permanent `type = "td_leaderboard"` card into the GC.
 */
@Composable
private fun Step6FinalLeaderboardBody(
    ranked: List<Pair<TruthDarePlayer, PlayerTdScore>>,
    leaderboardSaved: Boolean,
    onSaveLeaderboardToChat: () -> Unit,
    onShareFlexCard: () -> Unit,
    onPlayAgain: () -> Unit,
    onCloseArena: () -> Unit
) {
    val colors = MorganTheme.colors
    val winner = ranked.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(TdStageGold.copy(alpha = 0.11f))
            .border(1.dp, TdStageGold.copy(alpha = 0.48f), RoundedCornerShape(15.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Text(text = "🏆", fontSize = 24.sp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${winner?.first?.bestName ?: "Champion"} Wins!",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.5.sp
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Final Standings · Top Score ${winner?.second?.formattedPoints() ?: "0.0"} / 10",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TdStageGold
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            ranked.forEachIndexed { idx, (player, score) ->
                val medal = when (idx) {
                    0 -> "🥇"
                    1 -> "🥈"
                    2 -> "🥉"
                    else -> "#${idx + 1}"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (idx == 0) TdStageGold.copy(alpha = 0.18f)
                            else colors.surfaceElevated.copy(alpha = 0.78f)
                        )
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = medal,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Black
                        ).withTabularDigits(),
                        color = if (idx == 0) TdStageGold else colors.textSecondary,
                        modifier = Modifier.width(26.dp)
                    )
                    MorganSquircleAvatar(
                        name = player.bestName,
                        photoUrl = player.photoUrl,
                        size = 24.dp,
                        seed = player.uid
                    )
                    Text(
                        text = player.bestName,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${score.formattedPoints()} / 10",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ).withTabularDigits(),
                        color = if (idx == 0) TdStageGold else TdPassEmerald
                    )
                }
            }
        }

        // Prominent Permanent Save Leaderboard to Group Chat CTA
        Button(
            onClick = {
                if (!leaderboardSaved) {
                    FeedbackManager.playUiTap()
                    onSaveLeaderboardToChat()
                }
            },
            enabled = !leaderboardSaved,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (leaderboardSaved) TdPassEmerald else TdStageGold,
                contentColor = if (leaderboardSaved) Color.White else Color(0xFF141110),
                disabledContainerColor = TdPassEmerald.copy(alpha = 0.85f),
                disabledContentColor = Color.White
            ),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .testTag("td_save_leaderboard_to_gc_btn")
        ) {
            Icon(
                imageVector = if (leaderboardSaved) Icons.Rounded.Check else Icons.Rounded.BookmarkAdd,
                contentDescription = null,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (leaderboardSaved) "Saved Leaderboard to Group Chat ✓" else "Save Leaderboard to Group Chat",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp
                )
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = {
                    FeedbackManager.playUiTap()
                    onShareFlexCard()
                },
                border = BorderStroke(1.dp, TdStageGold.copy(alpha = 0.65f)),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1.1f)
                    .height(38.dp)
                    .testTag("td_stage_share_flex_btn")
            ) {
                Text("Flex Card", color = TdStageGold, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    FeedbackManager.playUiTap()
                    onPlayAgain()
                },
                border = BorderStroke(1.dp, TdDareEmber.copy(alpha = 0.65f)),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .testTag("td_stage_play_again_btn")
            ) {
                Text("Play Again", color = TdDareEmber, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    FeedbackManager.playUiTap()
                    onCloseArena()
                },
                border = BorderStroke(1.dp, colors.hairline),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .height(38.dp)
                    .testTag("td_stage_close_mode_btn")
            ) {
                Text("Close", color = colors.textSecondary, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun TruthDareTypingPill(session: TruthDareSession, responseReady: Boolean, onOpen: () -> Unit) {
    val colors = MorganTheme.colors
    val round = session.currentRound
    val performer = session.playerByUid(round.performerUid)?.shortFirstName ?: "Player"
    val state = when (session.status) {
        TruthDareStatus.SPINNING_PLAYER -> "Spinning"
        TruthDareStatus.CHOOSING_TD -> "$performer choosing"
        TruthDareStatus.DISCUSS_PICK_ASKER -> "Picking asker"
        TruthDareStatus.ASKER_PROMPTING -> "Writing challenge"
        TruthDareStatus.PERFORMING_APPROVAL -> if (responseReady)
            "Approved ${session.approvedPlayerUids().size}/${session.otherPlayerUids().size}" else "Waiting for $performer"
        TruthDareStatus.RATING -> "Rating"
        TruthDareStatus.ROUND_RESULT -> "Round result"
        TruthDareStatus.LEADERBOARD -> "Leaderboard"
        TruthDareStatus.IDLE -> return
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.testTag("td_typing_pill")
                .clickable(onClickLabel = "Expand Truth or Dare", onClick = onOpen)
                .heightIn(min = 48.dp).padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(shape = CircleShape, color = colors.surfaceElevated,
                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f))) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(7.dp).background(colors.primary, CircleShape))
                    Text("Truth & Dare \u00b7 R${round.roundNumber} \u00b7 $state",
                        style = MaterialTheme.typography.labelMedium, color = colors.textPrimary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false))
                    Text("\u2304", color = colors.textPrimary)
                }
            }
        }
    }
}
