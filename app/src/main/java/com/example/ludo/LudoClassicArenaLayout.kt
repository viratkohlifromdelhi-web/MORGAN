package com.example.ludo

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import coil.size.Size as CoilSize
import com.example.data.FeedbackManager
import com.example.data.VoiceCallManager
import com.example.data.feedback.FeedbackEventKind
import com.example.ui.components.KineticStickerMiniPill
import com.example.ui.components.KineticStickerPack
import com.example.ui.components.VoiceAvatarMuteBadge
import com.example.ui.components.rememberIsPlayerSpeaking
import com.example.ui.components.rememberMorganGifImageLoader
import com.example.ui.components.rememberShimmerModifier
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorganTheme
import kotlinx.coroutines.launch

/**
 * Full-screen Royal Blue & Teal diagonal patterned Ludo geometric wallpaper matching the
 * Classic Arena reference screen. GPU-cached via drawWithCache so it costs ~0 CPU per frame.
 */
@Composable
fun ClassicArenaGeometricWallpaper(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val bgBrush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0E2957),
                        Color(0xFF154380),
                        Color(0xFF11547A),
                        Color(0xFF0C2A57)
                    )
                )
                onDrawBehind {
                    drawRect(brush = bgBrush)
                    val tile = size.width * 0.44f
                    val cols = ((size.width / tile).toInt() + 4)
                    val rows = ((size.height / tile).toInt() + 4)
                    rotate(degrees = -28f, pivot = Offset(size.width * 0.5f, size.height * 0.5f)) {
                        for (r in -2..rows) {
                            for (c in -2..cols) {
                                val x = c * tile
                                val y = r * tile
                                val yardFill = if ((r + c) % 2 == 0) {
                                    Color(0xFF2B7AC9).copy(alpha = 0.14f)
                                } else {
                                    Color(0xFF1B8FA6).copy(alpha = 0.13f)
                                }
                                drawRoundRect(
                                    color = yardFill,
                                    topLeft = Offset(x + tile * 0.08f, y + tile * 0.08f),
                                    size = Size(tile * 0.62f, tile * 0.62f),
                                    cornerRadius = CornerRadius(tile * 0.08f, tile * 0.08f)
                                )
                                drawRect(
                                    color = Color(0xFF6BCBFF).copy(alpha = 0.07f),
                                    topLeft = Offset(x, y),
                                    size = Size(tile, tile),
                                    style = Stroke(width = 1.4f)
                                )
                                // Subtle 4-dot mini-yard motif
                                val dotR = tile * 0.065f
                                val dotColor = Color(0xFF7AD7FF).copy(alpha = 0.12f)
                                drawCircle(dotColor, dotR, Offset(x + tile * 0.25f, y + tile * 0.25f))
                                drawCircle(dotColor, dotR, Offset(x + tile * 0.52f, y + tile * 0.25f))
                                drawCircle(dotColor, dotR, Offset(x + tile * 0.25f, y + tile * 0.52f))
                                drawCircle(dotColor, dotR, Offset(x + tile * 0.52f, y + tile * 0.52f))
                            }
                        }
                    }
                }
            }
    )
}

/**
 * Full-width Center-Dice Classic Arena gameplay panel.
 * Supports 2P (spacious board + bottom avatars & dock) and 3P/4P (slim top opponent strip + board + bottom dock).
 */
@Composable
internal fun LudoClassicArenaPanel(
    boardState: LudoBoardUiState,
    game: LudoGameState,
    mySeat: Int?,
    mySeatCorner: Int,
    isMyRollPhase: Boolean,
    isMyMovePhase: Boolean,
    validTokenIndices: List<Int>,
    isMatchFinished: Boolean,
    isChatExpanded: Boolean,
    unreadChatCount: Int,
    reactionBubbles: Map<Int, LudoReactionBubble>,
    shieldedSeats: Set<Int>,
    isInVoice: Boolean,
    isLocalVoiceMuted: Boolean,
    tumblingSeat: Int?,
    tumblingDisplayFace: Int,
    lastRolledFaceBySeat: Map<Int, Int>,
    rollCalloutBySeat: Map<Int, LudoDiceCallout>,
    diceTumbleUntilElapsedMs: Long,
    onMotionChanged: (Boolean) -> Unit,
    onRollDice: () -> Unit,
    onTokenTapped: (Int) -> Unit,
    onToggleChatExpanded: () -> Unit,
    onSendBoardReaction: (String) -> Unit,
    onSendSoundboardSting: (LudoSoundboardSting) -> Unit = {},
    onBubbleTapped: (LudoReactionBubble) -> Unit = {},
    isRoomHost: Boolean = false,
    onTapPlayer: (LudoPlayer) -> Unit = {},
    statusTickerContent: @Composable () -> Unit,
    adminOverlayContent: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LudoBoardTheme.CLASSIC_ARENA
    val tokensToWin = boardState.meta?.mode?.tokensToWin ?: LudoEngine.TOKENS_PER_SEAT

    val localSeatIdx = LudoEngine.visualCornerToCanonicalSeat(0, mySeatCorner)
    val topLeftSeatIdx = LudoEngine.visualCornerToCanonicalSeat(1, mySeatCorner)
    val topRightSeatIdx = LudoEngine.visualCornerToCanonicalSeat(2, mySeatCorner)
    val bottomRightSeatIdx = LudoEngine.visualCornerToCanonicalSeat(3, mySeatCorner)

    val localPlayer = boardState.playerBySeat(localSeatIdx)
    val otherSeatedPlayers = boardState.orderedPlayers.filter { it.seat != localSeatIdx }
    // Primary opponent for the bottom-right slot: in 2P pick the sole opponent (opposite corner 2);
    // in 3P/4P prefer bottom-right corner (3) if occupied, otherwise first opponent.
    val primaryOpponentSeatIdx = when {
        otherSeatedPlayers.size <= 1 -> otherSeatedPlayers.firstOrNull()?.seat ?: topRightSeatIdx
        boardState.playerBySeat(bottomRightSeatIdx) != null -> bottomRightSeatIdx
        else -> otherSeatedPlayers.first().seat
    }
    val primaryOpponent = boardState.playerBySeat(primaryOpponentSeatIdx)
    val topExtraOpponents = otherSeatedPlayers.filter { it.seat != primaryOpponentSeatIdx }

    var showEmojiPopover by remember { mutableStateOf(false) }
    var lastEmojiSentMs by remember { mutableLongStateOf(0L) }

    // Active dice state synchronized with game.lastRoll.rollId for BOTH local and remote players
    val activeDiceSeat = tumblingSeat ?: game.turnSeat
    val activeDicePalette = theme.seatPalette(activeDiceSeat)
    val isDiceTumbling = tumblingSeat != null
    val displayedDiceFace = when {
        isDiceTumbling -> tumblingDisplayFace
        game.diceValue in 1..6 -> game.diceValue
        else -> lastRolledFaceBySeat[activeDiceSeat] ?: 1
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("ludo_classic_arena_panel"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Fixed-height out-of-board status / alert ticker (zero board jump)
        statusTickerContent()

        // 2. Slim Top Opponent Strip ONLY for 3P / 4P matches (omitted in 2P for spacious layout)
        if (topExtraOpponents.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                topExtraOpponents.forEach { opp ->
                    ClassicArenaTopMiniCard(
                        seat = opp.seat,
                        player = opp,
                        homeCount = game.tokensForSeat(opp.seat).count { it == LudoEngine.HOME_STEP },
                        tokensToWin = tokensToWin,
                        isActiveTurn = game.turnSeat == opp.seat && !isMatchFinished,
                        isInVoice = isInVoice,
                        reactionBubble = reactionBubbles[opp.seat],
                        onBubbleTapped = onBubbleTapped,
                        canTapPlayer = !opp.isLeft && opp.uid != localPlayer?.uid,
                        onTapPlayer = { onTapPlayer(opp) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 3. Full-Width Edge-to-Edge Square Classic Board (3.dp side padding)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 3.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            val boardSize = minOf(maxWidth, maxHeight).coerceAtLeast(140.dp)
            LudoBoardCanvas(
                game = game,
                activeSeats = boardState.activeSeats,
                leftSeats = boardState.leftSeats,
                mySeat = mySeat,
                mySeatCorner = mySeatCorner,
                isMyMovePhase = isMyMovePhase,
                isInputLocked = boardState.isSubmitting,
                validTokenIndices = validTokenIndices,
                onTokenTapped = onTokenTapped,
                shieldedSeats = shieldedSeats,
                boardTheme = theme,
                roomKey = "${boardState.activeRoomCode.orEmpty()}_${game.matchId}",
                diceTumbleUntilElapsedMs = diceTumbleUntilElapsedMs,
                onMotionChanged = onMotionChanged,
                pauseIdleAnimations = isChatExpanded,
                modifier = Modifier.size(boardSize)
            )
        }

        // Optional Admin / Custom Dice Strip sits cleanly between board & bottom dock
        adminOverlayContent()

        // 4. Floating Quick-Reaction & Mini Soundboard Popover (toggled by white `•••` pill above local avatar)
        AnimatedVisibility(
            visible = showEmojiPopover,
            enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.90f),
            exit = fadeOut(tween(110)) + scaleOut(targetScale = 0.90f)
        ) {
            var lastStingSentMs by remember { mutableStateOf(0L) }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xEE0D2247),
                border = BorderStroke(1.2.dp, Color(0xFFE5C158)),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .padding(horizontal = 10.dp, vertical = 3.dp)
                    .testTag("classic_arena_emoji_popover")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LUDO_EMOJI_REACTIONS.forEach { emoji ->
                            LudoEmojiReactionButton(
                                emoji = emoji,
                                isDarkSurface = true,
                                onClick = {
                                    val now = SystemClock.elapsedRealtime()
                                    if (now - lastEmojiSentMs >= 800L) {
                                        lastEmojiSentMs = now
                                        onSendBoardReaction(emoji)
                                        showEmojiPopover = false
                                    }
                                },
                                modifier = Modifier.testTag("classic_arena_emoji_$emoji")
                            )
                        }
                        Surface(
                            onClick = {
                                FeedbackManager.playUiTap()
                                showEmojiPopover = false
                                onToggleChatExpanded()
                            },
                            shape = CircleShape,
                            color = Color(0xFF1F4FA3),
                            border = BorderStroke(1.dp, Color(0xFFE5C158)),
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("classic_arena_open_chat_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.ChatBubble,
                                    contentDescription = "Open room chat",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    // Scrollable 14-sound Google + Arcade Soundboard Strip
                    LazyRow(
                        modifier = Modifier.widthIn(max = 316.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(LudoSoundboardSting.entries, key = { it.key }) { sting ->
                            Surface(
                                onClick = {
                                    val now = SystemClock.elapsedRealtime()
                                    if (now - lastStingSentMs >= 1_200L) {
                                        lastStingSentMs = now
                                        onSendSoundboardSting(sting)
                                    }
                                },
                                shape = RoundedCornerShape(17.dp),
                                color = Color(0xFF1B3A75),
                                border = BorderStroke(1.dp, Color(0xFFE5C158).copy(alpha = 0.72f)),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("classic_arena_soundboard_${sting.key}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(text = sting.emoji, fontSize = 14.sp)
                                    Text(
                                        text = sting.label,
                                        color = Color(0xFFFFF8E1),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Floating Avatar & Animated Golden Pointer Row perched directly above the Cobalt & Gold Bottom Dock
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .padding(bottom = 2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Left: Local Player Square Framed Avatar + clickable white `•••` speech pill + reaction bubble
                ClassicArenaAvatarSlot(
                    player = localPlayer,
                    seat = localSeatIdx,
                    isActiveTurn = game.turnSeat == localSeatIdx && !isMatchFinished,
                    isInVoice = isInVoice,
                    isVoiceMuted = isLocalVoiceMuted,
                    reactionBubble = reactionBubbles[localSeatIdx],
                    showSpeechPill = true,
                    unreadChatCount = unreadChatCount,
                    onToggleSpeechPill = {
                        FeedbackManager.playUiTap()
                        showEmojiPopover = !showEmojiPopover
                    },
                    onOpenChatLongClick = {
                        showEmojiPopover = false
                        onToggleChatExpanded()
                    },
                    onBubbleTapped = onBubbleTapped,
                    alignEnd = false
                )

                // Center: Animated Golden-Orange Downward Pointer Arrow pulsing when it's your turn to roll
                Box(
                    modifier = Modifier
                        .width(76.dp)
                        .height(54.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    if (isMyRollPhase && !isMatchFinished && !boardState.isSubmitting) {
                        ClassicArenaTurnPointerArrow(
                            pauseAnimation = isChatExpanded,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                }

                // Right: Primary Opponent Square Framed Avatar + reaction bubble + tap to open Voice/Player Sheet
                ClassicArenaAvatarSlot(
                    player = primaryOpponent,
                    seat = primaryOpponentSeatIdx,
                    isActiveTurn = game.turnSeat == primaryOpponentSeatIdx && !isMatchFinished,
                    isInVoice = isInVoice,
                    isVoiceMuted = false,
                    reactionBubble = reactionBubbles[primaryOpponentSeatIdx],
                    showSpeechPill = false,
                    unreadChatCount = 0,
                    onToggleSpeechPill = {},
                    onOpenChatLongClick = {},
                    onBubbleTapped = onBubbleTapped,
                    onAvatarClick = if (primaryOpponent != null && !primaryOpponent.isLeft && primaryOpponent.uid != localPlayer?.uid) {
                        { onTapPlayer(primaryOpponent) }
                    } else null,
                    alignEnd = true
                )
            }
        }

        // 6. Full-Width Cobalt & Gold Bottom Dock with Elevated Center Shared Dice Box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            // Royal-Blue & Metallic Gold Dock Bar
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.Transparent,
                border = BorderStroke(
                    width = 2.dp,
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xFFB98B2A),
                            Color(0xFFFFF0A8),
                            Color(0xFFE5C158),
                            Color(0xFFFFF0A8),
                            Color(0xFFB98B2A)
                        )
                    )
                ),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xFF1E56B0), Color(0xFF0E2C66))
                            )
                        )
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left Wing: Local Player Pawn Badge + 5 Dots + Name + Trophy/Home Count
                    ClassicArenaDockWing(
                        seat = localSeatIdx,
                        player = localPlayer,
                        homeCount = game.tokensForSeat(localSeatIdx).count { it == LudoEngine.HOME_STEP },
                        tokensToWin = tokensToWin,
                        isActiveTurn = game.turnSeat == localSeatIdx && !isMatchFinished,
                        timerFraction = boardState.turnRemainingFraction,
                        alignEnd = false,
                        modifier = Modifier.weight(1f)
                    )

                    // Center Spacer reserving width under the elevated Shared Dice Box
                    Spacer(modifier = Modifier.width(82.dp))

                    // Right Wing: Opponent Name + Trophy/Home Count + Pawn Badge + 5 Dots
                    ClassicArenaDockWing(
                        seat = primaryOpponentSeatIdx,
                        player = primaryOpponent,
                        homeCount = game.tokensForSeat(primaryOpponentSeatIdx).count { it == LudoEngine.HOME_STEP },
                        tokensToWin = tokensToWin,
                        isActiveTurn = game.turnSeat == primaryOpponentSeatIdx && !isMatchFinished,
                        timerFraction = boardState.turnRemainingFraction,
                        alignEnd = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Elevated Center Shared Dice Box (74.dp x 74.dp) protruding cleanly above dock rim
            ClassicArenaCenterDiceTray(
                diceValue = displayedDiceFace,
                activeSeatPalette = activeDicePalette,
                canRoll = isMyRollPhase && !isMatchFinished && !boardState.isSubmitting,
                isRolling = isDiceTumbling,
                pauseIdleAnimations = isChatExpanded,
                onRollDice = onRollDice,
                modifier = Modifier
                    .offset(y = (-6).dp)
                    .size(76.dp)
            )
        }
    }
}

@Composable
private fun ClassicArenaTopMiniCard(
    seat: Int,
    player: LudoPlayer,
    homeCount: Int,
    tokensToWin: Int,
    isActiveTurn: Boolean,
    isInVoice: Boolean,
    reactionBubble: LudoReactionBubble?,
    onBubbleTapped: (LudoReactionBubble) -> Unit = {},
    canTapPlayer: Boolean = false,
    onTapPlayer: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val pal = LudoBoardTheme.CLASSIC_ARENA.seatPalette(seat)
    val isSpeaking = rememberIsPlayerSpeaking(player.uid, isInVoice && !player.isLeft)
    Box(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (player.isLeft) Color(0xCC1E293B) else Color(0xDD11336E),
            border = BorderStroke(
                width = if (isActiveTurn && !player.isLeft) 2.dp else 1.dp,
                color = when {
                    player.isLeft -> Color(0xFF64748B).copy(alpha = 0.65f)
                    isActiveTurn -> Color(0xFF39FF14)
                    else -> Color(0xFFE5C158).copy(alpha = 0.7f)
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (canTapPlayer) {
                        Modifier
                            .clickable(onClick = onTapPlayer)
                            .testTag("ludo_classic_player_seat_$seat")
                    } else Modifier
                )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(modifier = Modifier.size(30.dp)) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(6.dp))
                            .background(pal.primary.copy(alpha = 0.35f))
                            .border(
                                width = if (isSpeaking) 2.dp else 1.dp,
                                color = if (isSpeaking) Color(0xFF39FF14) else Color.White.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(6.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (player.photoUrl.isNotBlank()) {
                            AsyncImage(
                                model = player.photoUrl,
                                contentDescription = player.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (!player.isLeft) {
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
                        text = player.displayName.ifBlank { player.username }.ifBlank { "Player" },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (player.isLeft) Color(0xFF94A3B8) else Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitleText = when {
                        player.isLeft -> "Left"
                        !player.isEffectivelyOnline -> "Offline · AI"
                        else -> "🏆 $homeCount/$tokensToWin"
                    }
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = when {
                            player.isLeft -> Color(0xFF94A3B8)
                            !player.isEffectivelyOnline -> Color(0xFFFBBF24)
                            else -> Color(0xFFFFE57F)
                        },
                        maxLines = 1
                    )
                }
                ClassicTeardropPawnBadge(
                    palette = pal,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        if (reactionBubble != null) {
            ClassicArenaFloatingBubbleContent(
                bubble = reactionBubble,
                seat = seat,
                onClick = { onBubbleTapped(reactionBubble) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = 14.dp)
                    .zIndex(30f)
            )
        }
    }
}

@Composable
private fun ClassicArenaFloatingBubbleContent(
    bubble: LudoReactionBubble,
    seat: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val mediaUrl = bubble.resolvedStickerOrMediaUrl
    val resolvedSticker = remember(mediaUrl, bubble.text) {
        KineticStickerPack.resolveByUrl(mediaUrl.ifBlank { bubble.text })
    }
    val isRemoteMedia = resolvedSticker == null &&
        (mediaUrl.startsWith("http://") || mediaUrl.startsWith("https://"))
    val bubbleText = bubble.text.trim()
    val isPureEmoji = !isRemoteMedia && resolvedSticker == null && isSingleEmojiReaction(bubbleText)

    when {
        resolvedSticker != null -> {
            KineticStickerMiniPill(
                sticker = resolvedSticker,
                modifier = modifier
                    .clickable(onClick = onClick)
                    .testTag("classic_arena_sticker_bubble_$seat")
            )
        }
        isRemoteMedia -> {
            val gifLoader = rememberMorganGifImageLoader()
            val imageRequest = remember(mediaUrl) {
                ImageRequest.Builder(context)
                    .data(mediaUrl)
                    .size(CoilSize.ORIGINAL)
                    .crossfade(false)
                    .build()
            }
            Surface(
                onClick = onClick,
                shape = RoundedCornerShape(14.dp),
                color = Color(0xEC0F1B33),
                border = BorderStroke(1.3.dp, Color(0xFFE5C158)),
                shadowElevation = 8.dp,
                modifier = modifier
                    .size(84.dp)
                    .testTag("classic_arena_gif_bubble_$seat")
            ) {
                SubcomposeAsyncImage(
                    model = imageRequest,
                    imageLoader = gifLoader,
                    contentDescription = "Sticker — tap to reply",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp),
                    loading = {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(rememberShimmerModifier())
                        )
                    },
                    error = {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Sticker",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                )
            }
        }
        isPureEmoji -> {
            Surface(
                onClick = onClick,
                shape = CircleShape,
                color = Color(0xF5FFFFFF),
                border = BorderStroke(1.4.dp, Color(0xFFE5C158)),
                shadowElevation = 8.dp,
                modifier = modifier
                    .size(46.dp)
                    .testTag("classic_arena_emoji_bubble_$seat")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = bubbleText,
                        fontSize = 25.sp
                    )
                }
            }
        }
        else -> {
            Surface(
                onClick = onClick,
                shape = RoundedCornerShape(
                    topStart = 16.dp,
                    topEnd = 16.dp,
                    bottomStart = 4.dp,
                    bottomEnd = 16.dp
                ),
                color = Color(0xF726221E),
                border = BorderStroke(1.1.dp, Color(0xFFE5C158).copy(alpha = 0.78f)),
                shadowElevation = 10.dp,
                modifier = modifier
                    .widthIn(min = 76.dp, max = 230.dp)
                    .testTag("classic_arena_text_bubble_$seat")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = bubbleText,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.5.sp,
                            lineHeight = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = Color(0xFFF5F0E6),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Reply,
                            contentDescription = null,
                            tint = Color(0xFFFFE57F),
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "Tap to reply",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = Color(0xFFFFE57F),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClassicArenaAvatarSlot(
    player: LudoPlayer?,
    seat: Int,
    isActiveTurn: Boolean,
    isInVoice: Boolean,
    isVoiceMuted: Boolean,
    reactionBubble: LudoReactionBubble?,
    showSpeechPill: Boolean,
    unreadChatCount: Int,
    onToggleSpeechPill: () -> Unit,
    onOpenChatLongClick: () -> Unit,
    onBubbleTapped: (LudoReactionBubble) -> Unit = {},
    onAvatarClick: (() -> Unit)? = null,
    alignEnd: Boolean
) {
    val pal = LudoBoardTheme.CLASSIC_ARENA.seatPalette(seat)
    val isSpeaking = rememberIsPlayerSpeaking(player?.uid.orEmpty(), isInVoice && player?.isLeft != true)
    val borderColor = when {
        player?.isLeft == true -> Color(0xFF64748B)
        isSpeaking -> Color(0xFF00FF87)
        isActiveTurn -> Color(0xFF39FF14)
        else -> Color(0xFFE5C158).copy(alpha = 0.85f)
    }

    Box(
        contentAlignment = if (alignEnd) Alignment.BottomEnd else Alignment.BottomStart
    ) {
        Column(
            horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start
        ) {
            // Floating reaction / live chat / sticker mini-bubble anchored cleanly above the avatar
            AnimatedVisibility(
                visible = reactionBubble != null,
                enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.82f),
                exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.82f),
                modifier = Modifier.zIndex(30f)
            ) {
                reactionBubble?.let { bubble ->
                    ClassicArenaFloatingBubbleContent(
                        bubble = bubble,
                        seat = seat,
                        onClick = { onBubbleTapped(bubble) },
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // If aligned on the right edge, place the speech pill cleanly to the left of the avatar
                if (showSpeechPill && alignEnd) {
                    ClassicArenaSpeechPillButton(
                        unreadChatCount = unreadChatCount,
                        onClick = onToggleSpeechPill
                    )
                }

                // 56.dp Square Framed Avatar with warm tonal gradient placeholder & crisp active turn border
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0E2957))
                        .border(
                            width = if (isActiveTurn || isSpeaking) 2.8.dp else 1.8.dp,
                            color = borderColor,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .then(
                            if (onAvatarClick != null) {
                                Modifier
                                    .clickable(onClick = onAvatarClick)
                                    .testTag("ludo_classic_avatar_remove_$seat")
                            } else Modifier
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (!player?.photoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = player?.photoUrl,
                            contentDescription = player?.displayName ?: "Player avatar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            pal.highlight.copy(alpha = 0.85f),
                                            pal.primary.copy(alpha = 0.90f),
                                            pal.dark
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = (player?.displayName?.ifBlank { player.username } ?: "P")
                                    .take(1)
                                    .uppercase(),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                                color = Color(0xFFFFFDF7)
                            )
                        }
                    }
                    if (player != null && !player.isLeft) {
                        VoiceAvatarMuteBadge(
                            uid = player.uid,
                            isInVoice = isInVoice,
                            badgeSize = 16.dp,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(2.dp)
                        )
                    }

                    if (isVoiceMuted) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(2.dp)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(Color(0xCCDC2626)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MicOff,
                                contentDescription = "Voice muted",
                                tint = Color.White,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                }

                // Place the clickable white `•••` speech pill cleanly beside the left avatar (zero border overlap)
                if (showSpeechPill && !alignEnd) {
                    ClassicArenaSpeechPillButton(
                        unreadChatCount = unreadChatCount,
                        onClick = onToggleSpeechPill
                    )
                }
            }
        }
    }
}

@Composable
private fun ClassicArenaSpeechPillButton(
    unreadChatCount: Int,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFAFFFFFF),
        border = BorderStroke(1.2.dp, Color(0xFF1F2937)),
        shadowElevation = 6.dp,
        modifier = Modifier
            .padding(top = 2.dp)
            .testTag("classic_arena_speech_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = "•••",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp
                ),
                color = Color(0xFF111827)
            )
            if (unreadChatCount > 0) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFD91E18)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (unreadChatCount > 9) "9" else unreadChatCount.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black
                        ),
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun ClassicArenaTurnPointerArrow(
    pauseAnimation: Boolean,
    modifier: Modifier = Modifier
) {
    val bounceDp = if (pauseAnimation) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "classic_pointer_bounce")
        transition.animateFloat(
            initialValue = -7f,
            targetValue = 3f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 560, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "arrow_y"
        ).value
    }

    Canvas(
        modifier = modifier
            .offset(y = bounceDp.dp)
            .size(width = 34.dp, height = 24.dp)
            .testTag("classic_arena_turn_arrow")
    ) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.14f, h * 0.12f)
            lineTo(w * 0.86f, h * 0.12f)
            lineTo(w * 0.94f, h * 0.40f)
            lineTo(w * 0.50f, h * 0.95f)
            lineTo(w * 0.06f, h * 0.40f)
            close()
        }
        drawPath(
            path = path,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFFFE047), Color(0xFFFF8A00), Color(0xFFE65100))
            )
        )
        drawPath(
            path = path,
            color = Color(0xFF5C2100),
            style = Stroke(width = 2.4f, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun ClassicArenaDockWing(
    seat: Int,
    player: LudoPlayer?,
    homeCount: Int,
    tokensToWin: Int,
    isActiveTurn: Boolean,
    timerFraction: Float,
    alignEnd: Boolean,
    modifier: Modifier = Modifier
) {
    val pal = LudoBoardTheme.CLASSIC_ARENA.seatPalette(seat)
    val displayName = player?.displayName?.ifBlank { player.username }?.ifBlank { "Waiting…" } ?: "Open Seat"
    val filledDots = if (isActiveTurn) {
        (timerFraction * 5f).toInt().coerceIn(1, 5)
    } else {
        5
    }

    val pawnColumn: @Composable () -> Unit = {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            ClassicTeardropPawnBadge(
                palette = pal,
                modifier = Modifier.size(width = 26.dp, height = 34.dp)
            )
            // 5 tiny turn/progress indicator dots underneath pawn badge
            Row(horizontalArrangement = Arrangement.spacedBy(2.5.dp)) {
                repeat(5) { idx ->
                    val lit = idx < filledDots
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isActiveTurn && lit -> Color(0xFF4ADE80)
                                    lit -> Color(0xFF22C55E).copy(alpha = 0.72f)
                                    else -> Color(0xFF1E3A5F)
                                }
                            )
                            .border(0.6.dp, Color.Black.copy(alpha = 0.55f), CircleShape)
                    )
                }
            }
        }
    }

    val infoColumn: @Composable (Modifier) -> Unit = { colModifier ->
        Column(
            horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = colModifier
        ) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                when {
                    player?.isLeft == true -> {
                        Text(
                            text = "Left",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            ),
                            color = Color(0xFF94A3B8),
                            maxLines = 1
                        )
                    }
                    player != null && !player.isEffectivelyOnline -> {
                        Text(
                            text = "Offline · AI",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            ),
                            color = Color(0xFFFBBF24),
                            maxLines = 1
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = Color(0xFFFFD54F),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "$homeCount/$tokensToWin Home",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            ),
                            color = Color(0xFFFFE57F),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }

    Row(
        modifier = modifier.padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        if (!alignEnd) {
            pawnColumn()
            infoColumn(Modifier.weight(1f))
        } else {
            infoColumn(Modifier.weight(1f))
            pawnColumn()
        }
    }
}

@Composable
private fun ClassicTeardropPawnBadge(
    palette: LudoSeatPalette,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val headY = h * 0.36f
        val headR = minOf(w, h) * 0.38f
        val pinPath = Path().apply {
            moveTo(cx, h * 0.94f)
            cubicTo(
                cx - headR * 1.05f,
                h * 0.62f,
                cx - headR * 1.15f,
                headY - headR * 0.45f,
                cx,
                headY - headR * 0.98f
            )
            cubicTo(
                cx + headR * 1.15f,
                headY - headR * 0.45f,
                cx + headR * 1.05f,
                h * 0.62f,
                cx,
                h * 0.94f
            )
            close()
        }
        drawPath(
            path = pinPath,
            brush = Brush.verticalGradient(listOf(Color.White, Color(0xFFDCE1EC)))
        )
        drawPath(
            path = pinPath,
            color = Color(0xFF1F2937),
            style = Stroke(width = 2f, join = StrokeJoin.Round)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.highlight, palette.primary, palette.dark),
                center = Offset(cx - headR * 0.2f, headY - headR * 0.2f),
                radius = headR * 0.85f
            ),
            radius = headR * 0.62f,
            center = Offset(cx, headY)
        )
    }
}

/**
 * Elevated Center Shared Dice Box (metallic gold frame + warm cream tray + team-tinted 3D dice).
 * Displays BOTH local and opponent tumbles cleanly via `isRolling` & `diceValue`.
 */
@Composable
private fun ClassicArenaCenterDiceTray(
    diceValue: Int,
    activeSeatPalette: LudoSeatPalette,
    canRoll: Boolean,
    isRolling: Boolean,
    pauseIdleAnimations: Boolean,
    onRollDice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rotX = remember { androidx.compose.animation.core.Animatable(0f) }
    val rotY = remember { androidx.compose.animation.core.Animatable(0f) }
    val rotZ = remember { androidx.compose.animation.core.Animatable(0f) }
    val bounceY = remember { androidx.compose.animation.core.Animatable(0f) }
    val squashX = remember { androidx.compose.animation.core.Animatable(1f) }
    val squashY = remember { androidx.compose.animation.core.Animatable(1f) }

    val reducedMotion = LocalReducedMotion.current
    androidx.compose.runtime.LaunchedEffect(isRolling, if (isRolling) null else diceValue, reducedMotion) {
        if (isRolling && !reducedMotion) {
            kotlinx.coroutines.coroutineScope {
                launch {
                    rotZ.animateTo(
                        targetValue = rotZ.value + 540f,
                        animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing)
                    )
                }
                launch {
                    rotX.animateTo(
                        targetValue = rotX.value + 360f,
                        animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing)
                    )
                }
                launch {
                    rotY.animateTo(
                        targetValue = rotY.value + 360f,
                        animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing)
                    )
                }
                launch {
                    // 2-bounce parabolic tabletop throw arc
                    bounceY.animateTo(-20f, tween(100, easing = FastOutSlowInEasing))
                    bounceY.animateTo(0f, tween(95, easing = FastOutSlowInEasing))
                    bounceY.animateTo(-8f, tween(80, easing = FastOutSlowInEasing))
                    bounceY.animateTo(0f, tween(75, easing = FastOutSlowInEasing))
                }
            }
        } else {
            rotX.snapTo(0f)
            rotY.snapTo(0f)
            rotZ.snapTo(0f)
            bounceY.snapTo(0f)
            if (diceValue in 1..6 && !reducedMotion) {
                kotlinx.coroutines.coroutineScope {
                    launch {
                        squashX.animateTo(1.035f, tween(40))
                        squashX.animateTo(1f, tween(90))
                    }
                    launch {
                        squashY.animateTo(0.965f, tween(40))
                        squashY.animateTo(1f, tween(90))
                    }
                }
            } else {
                squashX.snapTo(1f)
                squashY.snapTo(1f)
            }
        }
    }

    val glowPulse = if (canRoll && !pauseIdleAnimations) {
        val t = rememberInfiniteTransition(label = "classic_dice_ready_pulse")
        t.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "classic_dice_glow"
        ).value
    } else {
        0f
    }

    Surface(
        onClick = {
            if (canRoll) {
                FeedbackManager.dispatchUi(FeedbackEventKind.GAME_DICE_ROLL_REQUEST)
                onRollDice()
            }
        },
        enabled = canRoll,
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFF6E9E4),
        border = BorderStroke(
            width = if (canRoll) 3.dp else 2.2.dp,
            brush = Brush.linearGradient(
                colors = if (canRoll) {
                    listOf(
                        Color(0xFFFFF3A1),
                        Color(0xFFE5C158),
                        activeSeatPalette.primary.copy(alpha = 0.6f + 0.4f * glowPulse)
                    )
                } else {
                    listOf(Color(0xFFD6B24E), Color(0xFF9C7622))
                }
            )
        ),
        shadowElevation = if (canRoll) 12.dp else 6.dp,
        modifier = modifier.testTag("classic_arena_center_dice")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFFFAF0EC), Color(0xFFEBDDD6))
                    )
                )
                .padding(11.dp),
            contentAlignment = Alignment.Center
        ) {
            // Team-tinted 3D beveled die cube — all physics strictly inside GPU graphicsLayer
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        cameraDistance = 12f * density
                        rotationX = rotX.value
                        rotationY = rotY.value
                        rotationZ = rotZ.value
                        translationY = bounceY.value
                        scaleX = squashX.value
                        scaleY = squashY.value
                    }
            ) {
                val w = size.width
                val h = size.height
                val corner = CornerRadius(w * 0.22f, h * 0.22f)

                // Deeper sculpted die drop shadow inside tray
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.30f),
                    topLeft = Offset(2.5f, 4.5f),
                    size = Size(w - 2f, h - 2f),
                    cornerRadius = corner
                )
                // Sculpted 3D team-colored beveled cube face
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(activeSeatPalette.highlight, activeSeatPalette.primary, activeSeatPalette.dark),
                        start = Offset(0f, 0f),
                        end = Offset(w, h)
                    ),
                    topLeft = Offset.Zero,
                    size = Size(w, h),
                    cornerRadius = corner
                )
                // Inner recessed top-left specular bevel & bottom-right depth shading
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.34f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.24f)
                        )
                    ),
                    topLeft = Offset(2f, 2f),
                    size = Size(w - 4f, h - 4f),
                    cornerRadius = CornerRadius(w * 0.20f, h * 0.20f)
                )
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.42f),
                    topLeft = Offset.Zero,
                    size = Size(w, h),
                    cornerRadius = corner,
                    style = Stroke(width = 2.2f)
                )
                // Crisp inner highlight rim
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.62f),
                            Color.White.copy(alpha = 0.14f)
                        )
                    ),
                    topLeft = Offset(3.5f, 3.5f),
                    size = Size(w - 7f, h - 7f),
                    cornerRadius = CornerRadius(w * 0.17f, h * 0.17f),
                    style = Stroke(width = 1.6f)
                )

                // High-contrast recessed ivory pips for instant legibility
                val pipR = w * 0.112f
                val coords = when (diceValue.coerceIn(1, 6)) {
                    1 -> listOf(0.50f to 0.50f)
                    2 -> listOf(0.28f to 0.28f, 0.72f to 0.72f)
                    3 -> listOf(0.26f to 0.26f, 0.50f to 0.50f, 0.74f to 0.74f)
                    4 -> listOf(0.28f to 0.28f, 0.72f to 0.28f, 0.28f to 0.72f, 0.72f to 0.72f)
                    5 -> listOf(0.27f to 0.27f, 0.73f to 0.27f, 0.50f to 0.50f, 0.27f to 0.73f, 0.73f to 0.73f)
                    else -> listOf(
                        0.28f to 0.24f, 0.72f to 0.24f,
                        0.28f to 0.50f, 0.72f to 0.50f,
                        0.28f to 0.76f, 0.72f to 0.76f
                    )
                }
                coords.forEach { (fx, fy) ->
                    val center = Offset(w * fx, h * fy)
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.52f),
                        radius = pipR + 1.6f,
                        center = Offset(center.x, center.y + 0.8f)
                    )
                    drawCircle(
                        color = Color(0xFFFFFDF7),
                        radius = pipR,
                        center = center
                    )
                    drawCircle(
                        color = Color.White,
                        radius = pipR * 0.36f,
                        center = Offset(center.x - pipR * 0.24f, center.y - pipR * 0.24f)
                    )
                }
            }
        }
    }
}
