package com.example.ludo

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import com.example.ui.components.KineticStickerMiniPill
import com.example.ui.components.KineticStickerPack
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.admin.AdminSettings
import com.example.data.FeedbackManager
import com.example.data.FirebaseProvider
import com.example.ui.components.CopyableErrorBanner
import com.example.ui.components.GradientActionButton
import com.example.ui.components.UserAvatar
import com.example.ui.theme.CandyOrange
import com.example.ui.theme.MorganThemeDefaults
import com.example.ui.theme.NoirGradientAmber
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun LudoGameScreen(
    currentUserId: String,
    boardState: LudoBoardUiState,
    chatMessagesFlow: StateFlow<List<LudoChatMessage>>,
    isChatExpandedFlow: StateFlow<Boolean>,
    unreadCountFlow: StateFlow<Int>,
    reactionBubblesFlow: StateFlow<Map<Int, LudoReactionBubble>>,
    queuedDiceFlow: StateFlow<Int?>,
    isAdminDockExpandedFlow: StateFlow<Boolean>,
    adminOverridesFlow: StateFlow<LudoAdminOverrides>,
    isAdmin: Boolean,
    adminSettings: AdminSettings,
    isMuted: Boolean,
    onMinimizeToChats: () -> Unit,
    onToggleMute: () -> Unit,
    onRollDice: (Int?) -> Unit,
    onTokenTapped: (Int) -> Unit,
    onToggleChatExpanded: () -> Unit,
    onSendQuickReaction: (String) -> Unit,
    onSendBoardReaction: (String) -> Unit = onSendQuickReaction,
    onSendChatMessage: (String) -> Unit,
    onToggleAdminDock: () -> Unit,
    onCloseAdminDock: () -> Unit,
    onQueueDice: (Int?) -> Unit,
    onToggleAdminAutoLucky: (Boolean) -> Unit,
    onToggleAdminTokenShield: (Boolean) -> Unit,
    onToggleAdminNoTripleSix: (Boolean) -> Unit,
    onSetOpponentNextDice: (seat: Int, diceOrNull: Int?) -> Unit,
    onForceUnlockAdminToken: () -> Unit,
    onGrantAdminExtraTurn: () -> Unit,
    onJumpAdminTokenHome: () -> Unit,
    onPanicPlayNormal: () -> Unit,
    onRematch: () -> Unit,
    onLeaveRoom: () -> Unit,
    onRetryRoom: () -> Unit = {},
    onBackToLobby: () -> Unit = onLeaveRoom,
    onDismissDebugBanner: () -> Unit = {},
    isLocalTestMode: Boolean = false,
    isFullSandbox: Boolean = false,
    onRestartLocalMatch: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val boardTheme by LudoBoardThemePrefs.selectedTheme.collectAsStateWithLifecycle()
    val reactionBubbles by reactionBubblesFlow.collectAsStateWithLifecycle()
    val adminOverrides by adminOverridesFlow.collectAsStateWithLifecycle()
    var showLeaveConfirm by remember { mutableStateOf(false) }
    var showThemePicker by remember { mutableStateOf(false) }

    val meta = boardState.meta
    val game = boardState.game

    val authUid = FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid?.takeIf { it.isNotBlank() }
    val effectiveUid = authUid ?: currentUserId
    val myPlayer = boardState.playerByUid(effectiveUid) ?: boardState.playerByUid(currentUserId)
    val mySeat = myPlayer?.seat
    val mySeatCorner = if (mySeat != null) LudoEngine.seatToCanonicalCorner(mySeat) else 0
    val effectiveSeat = if (isFullSandbox) game.turnSeat else mySeat
    val isMyTurn = effectiveSeat != null && game.turnSeat == effectiveSeat && game.phase != LudoGamePhase.FINISHED
    val isBusyOrRolling = boardState.isAnimatingOrSubmitting || boardState.isDiceRollingOptimistic
    val isMyRollPhase = isMyTurn && game.phase == LudoGamePhase.ROLL && !isBusyOrRolling
    val isMyMovePhase = isMyTurn && game.phase == LudoGamePhase.MOVE && !isBusyOrRolling

    // Gentle turn alert chime + 22ms nudge whenever it becomes the local player's ROLL turn
    var lastTurnAlertKey by remember { mutableStateOf<String?>(null) }
    var turnAlertSeeded by remember { mutableStateOf(false) }
    LaunchedEffect(game.turnSeat, game.phase, game.seq, mySeat, meta?.status) {
        val key = "${game.seq}_${game.turnSeat}_${game.phase}"
        if (!turnAlertSeeded) {
            turnAlertSeeded = true
            lastTurnAlertKey = key
            return@LaunchedEffect
        }
        val isLocalRollNow = meta?.status == LudoRoomStatus.PLAYING &&
            !isFullSandbox &&
            mySeat != null &&
            game.turnSeat == mySeat &&
            game.phase == LudoGamePhase.ROLL
        if (isLocalRollNow && key != lastTurnAlertKey) {
            lastTurnAlertKey = key
            FeedbackManager.playTurnAlert()
        } else if (game.turnSeat != mySeat) {
            lastTurnAlertKey = key
        }
    }

    // Recompute legal moves whenever turn phase, dice, tokens, or input lock changes (never stale emptyList!)
    val validTokenIndices = remember(
        game.seq,
        game.actionSeq,
        game.tokens,
        effectiveSeat,
        game.phase,
        game.diceValue,
        isMyMovePhase
    ) {
        if (isMyMovePhase && effectiveSeat != null) {
            LudoEngine.getValidTokenIndices(game, effectiveSeat, game.diceValue)
        } else {
            emptyList()
        }
    }

    val isMatchFinished = meta?.status == LudoRoomStatus.FINISHED || game.phase == LudoGamePhase.FINISHED
    val showAdminTopTrigger = isAdmin && adminSettings.masterEnabled && !isMatchFinished
    val handleRequestLeave = {
        if (isMatchFinished || isLocalTestMode) onLeaveRoom() else showLeaveConfirm = true
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(boardTheme.screenBgTop, boardTheme.screenBgBottom)
                )
            )
    ) {
        // ZERO FALLBACKS: Only show initial loading spinner before the very first room snapshot arrives.
        // Once a room is loaded, transient nulls/reconnects keep the live board rendered with a slim Reconnecting pill.
        if (!isLocalTestMode && boardState.isLoadingRoom && meta == null) {
            LudoRoomStatusPlaceholder(
                roomCode = boardState.activeRoomCode.orEmpty(),
                isLoading = true,
                errorMessage = null,
                onMinimizeToChats = onMinimizeToChats,
                onRetry = onRetryRoom,
                onBackToLobby = onBackToLobby
            )
            return@BoxWithConstraints
        }

        val isTabletSplitArena = maxWidth >= 840.dp && maxWidth > maxHeight

        if (isTabletSplitArena) {
            // Expanded Landscape Split Arena (e.g., Redmi Pad 2 Pro 12.1-inch 2560x1600):
            // Left ~62%: Compact Top Bar + 1:1 Square Ludo Board + 4 Corner HUDs | Right ~38% (min 320dp): Docked Live Chat + Admin Dock
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(end = 14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.62f)
                        .fillMaxHeight()
                ) {
                    LudoGameTopBar(
                        meta = meta,
                        boardTheme = boardTheme,
                        isLocalTestMode = isLocalTestMode,
                        isFullSandbox = isFullSandbox,
                        isMuted = isMuted,
                        showAdminTrigger = showAdminTopTrigger,
                        onMinimizeToChats = onMinimizeToChats,
                        onOpenThemePicker = { showThemePicker = true },
                        onRestartLocalMatch = onRestartLocalMatch,
                        onToggleAdminDock = onToggleAdminDock,
                        onToggleMute = onToggleMute,
                        onRequestLeave = handleRequestLeave
                    )
                    LudoArenaContent(
                        boardState = boardState,
                        boardTheme = boardTheme,
                        game = game,
                        mySeat = effectiveSeat,
                        mySeatCorner = mySeatCorner,
                        isMyRollPhase = isMyRollPhase,
                        isMyMovePhase = isMyMovePhase,
                        validTokenIndices = validTokenIndices,
                        isMatchFinished = isMatchFinished,
                        isAdmin = isAdmin,
                        adminSettings = adminSettings,
                        isFullSandbox = isFullSandbox,
                        reactionBubbles = reactionBubbles,
                        shieldedSeats = adminOverrides.shieldedSeats,
                        isNoirDark = chatColors.isNoirDark,
                        maxHudWidth = 660.dp,
                        onToggleAdminDock = onToggleAdminDock,
                        onRollDice = { onRollDice(null) },
                        onDirectRollDice = { face -> onRollDice(face) },
                        onTokenTapped = onTokenTapped,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(0.38f)
                        .widthIn(min = 320.dp)
                        .fillMaxHeight()
                        .padding(start = 8.dp, top = 10.dp, bottom = 10.dp)
                ) {
                    LudoDockedChatPanel(
                        chatMessagesFlow = chatMessagesFlow,
                        onSendQuickReaction = onSendQuickReaction,
                        onSendTextMessage = onSendChatMessage,
                        onSendBoardReaction = onSendBoardReaction,
                        modifier = Modifier.weight(1f)
                    )

                    LudoAdminOverlay(
                        isAdmin = isAdmin,
                        adminSettings = adminSettings,
                        allowCustomDiceForAll = meta?.allowCustomDiceForAll == true,
                        isMatchFinished = isMatchFinished,
                        mySeat = mySeat,
                        isMyRollPhase = isMyRollPhase,
                        orderedPlayers = boardState.orderedPlayers,
                        queuedDiceFlow = queuedDiceFlow,
                        isAdminDockExpandedFlow = isAdminDockExpandedFlow,
                        adminOverridesFlow = adminOverridesFlow,
                        onQueueDice = onQueueDice,
                        onDirectRollDice = { face -> onRollDice(face) },
                        onCloseAdminDock = onCloseAdminDock,
                        onToggleAutoLucky = onToggleAdminAutoLucky,
                        onToggleTokenShield = onToggleAdminTokenShield,
                        onToggleNoTripleSix = onToggleAdminNoTripleSix,
                        onSetOpponentNextDice = onSetOpponentNextDice,
                        onForceUnlockToken = onForceUnlockAdminToken,
                        onGrantExtraTurn = onGrantAdminExtraTurn,
                        onJumpTokenHome = onJumpAdminTokenHome,
                        onPanicPlayNormal = onPanicPlayNormal,
                        embeddedInSidePane = true
                    )
                }
            }
        } else {
            // Portrait / Compact Phone & Split-Window Mode:
            // Strict non-overlapping Scaffold so bottomBar ALWAYS claims its own fixed height
            // strictly below the bottom Player HUD row and NEVER overlaps dice or avatars.
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    LudoGameTopBar(
                        meta = meta,
                        boardTheme = boardTheme,
                        isLocalTestMode = isLocalTestMode,
                        isFullSandbox = isFullSandbox,
                        isMuted = isMuted,
                        showAdminTrigger = showAdminTopTrigger,
                        onMinimizeToChats = onMinimizeToChats,
                        onOpenThemePicker = { showThemePicker = true },
                        onRestartLocalMatch = onRestartLocalMatch,
                        onToggleAdminDock = onToggleAdminDock,
                        onToggleMute = onToggleMute,
                        onRequestLeave = handleRequestLeave,
                        modifier = Modifier.statusBarsPadding()
                    )
                },
                bottomBar = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                    ) {
                        // Expanded Admin Dice Dock / Party Custom Dice Strip pushes the weighted board up cleanly
                        LudoAdminOverlay(
                            isAdmin = isAdmin,
                            adminSettings = adminSettings,
                            allowCustomDiceForAll = meta?.allowCustomDiceForAll == true,
                            isMatchFinished = isMatchFinished,
                            mySeat = mySeat,
                            isMyRollPhase = isMyRollPhase,
                            orderedPlayers = boardState.orderedPlayers,
                            queuedDiceFlow = queuedDiceFlow,
                            isAdminDockExpandedFlow = isAdminDockExpandedFlow,
                            adminOverridesFlow = adminOverridesFlow,
                            onQueueDice = onQueueDice,
                            onDirectRollDice = { face -> onRollDice(face) },
                            onCloseAdminDock = onCloseAdminDock,
                            onToggleAutoLucky = onToggleAdminAutoLucky,
                            onToggleTokenShield = onToggleAdminTokenShield,
                            onToggleNoTripleSix = onToggleAdminNoTripleSix,
                            onSetOpponentNextDice = onSetOpponentNextDice,
                            onForceUnlockToken = onForceUnlockAdminToken,
                            onGrantExtraTurn = onGrantAdminExtraTurn,
                            onJumpTokenHome = onJumpAdminTokenHome,
                            onPanicPlayNormal = onPanicPlayNormal,
                            embeddedInSidePane = true,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )

                        LudoInGameChatBottomBar(
                            chatMessagesFlow = chatMessagesFlow,
                            isChatExpandedFlow = isChatExpandedFlow,
                            unreadCountFlow = unreadCountFlow,
                            onToggleExpanded = onToggleChatExpanded,
                            onSendQuickReaction = onSendQuickReaction,
                            onSendBoardReaction = onSendBoardReaction
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            ) { innerPadding ->
                LudoArenaContent(
                    boardState = boardState,
                    boardTheme = boardTheme,
                    game = game,
                    mySeat = effectiveSeat,
                    mySeatCorner = mySeatCorner,
                    isMyRollPhase = isMyRollPhase,
                    isMyMovePhase = isMyMovePhase,
                    validTokenIndices = validTokenIndices,
                    isMatchFinished = isMatchFinished,
                    isAdmin = isAdmin,
                    adminSettings = adminSettings,
                    isFullSandbox = isFullSandbox,
                    reactionBubbles = reactionBubbles,
                    shieldedSeats = adminOverrides.shieldedSeats,
                    isNoirDark = chatColors.isNoirDark,
                    maxHudWidth = 580.dp,
                    onToggleAdminDock = onToggleAdminDock,
                    onRollDice = { onRollDice(null) },
                    onDirectRollDice = { face -> onRollDice(face) },
                    onTokenTapped = onTokenTapped,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 8.dp)
                )
            }

            // Dismissible Full In-Game Chat Drawer rendered as a proper ModalBottomSheet
            LudoInGameChatModalSheet(
                chatMessagesFlow = chatMessagesFlow,
                isChatExpandedFlow = isChatExpandedFlow,
                onDismiss = onToggleChatExpanded,
                onSendQuickReaction = onSendQuickReaction,
                onSendTextMessage = onSendChatMessage
            )
        }

        // Non-blocking slim Reconnecting pill on transient RTDB blips (keeps live board intact)
        if (!isLocalTestMode && boardState.isReconnecting && boardState.debugBanner == null) {
            Surface(
                onClick = onRetryRoom,
                shape = CircleShape,
                color = Color(0xEE1A1A26),
                border = BorderStroke(1.2.dp, NoirGradientAmber.copy(alpha = 0.85f)),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 8.dp)
                    .testTag("ludo_reconnecting_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = NoirGradientAmber,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Reconnecting… Tap to refresh",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }
            }
        }

        // Non-destructive top debug banner on any RTDB read/write error (keeps player inside match)
        if (!isLocalTestMode && boardState.debugBanner != null) {
            CopyableErrorBanner(
                message = boardState.debugBanner,
                title = "Ludo RTDB Sync Warning",
                onDismiss = onDismissDebugBanner,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .widthIn(max = 560.dp)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("ludo_game_debug_banner")
            )
        }

        // Mid-match Live Board Theme Picker Overlay
        if (showThemePicker) {
            LudoBoardThemePickerOverlay(
                selectedTheme = boardTheme,
                onSelectTheme = { picked ->
                    FeedbackManager.playUiTap()
                    LudoBoardThemePrefs.setTheme(picked)
                },
                onDismiss = { showThemePicker = false }
            )
        }

        // Celebration Confetti + 3-Tier Victory Podium Overlay on Match Finish
        if (isMatchFinished) {
            LudoVictoryOverlay(
                boardState = boardState,
                boardTheme = boardTheme,
                onRematch = onRematch,
                onExit = onLeaveRoom
            )
        }
    }

    if (showLeaveConfirm) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirm = false },
            title = { Text(stringResource(R.string.ludo_leave_confirm_title)) },
            text = { Text(stringResource(R.string.ludo_leave_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveConfirm = false
                        onLeaveRoom()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.ludo_leave_room),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveConfirm = false }) {
                    Text(stringResource(R.string.profile_reauth_cancel))
                }
            }
        )
    }
}

@Composable
private fun LudoRoomStatusPlaceholder(
    roomCode: String,
    isLoading: Boolean,
    errorMessage: String?,
    onMinimizeToChats: () -> Unit,
    onRetry: () -> Unit,
    onBackToLobby: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onMinimizeToChats,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("ludo_placeholder_minimize_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.chats_back_desc),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            if (roomCode.isNotBlank()) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(
                        text = roomCode,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("ludo_room_loading_spinner")
                        )
                        Text(
                            text = if (roomCode.isNotBlank()) {
                                "Loading room $roomCode…"
                            } else {
                                "Loading Ludo match…"
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Syncing board state and players from Firebase Realtime Database.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = errorMessage ?: "Unable to load room $roomCode.",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("ludo_room_error_message")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onBackToLobby,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("ludo_error_back_lobby_button")
                            ) {
                                Text("Back to Lobby")
                            }
                            Button(
                                onClick = onRetry,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("ludo_error_retry_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LudoGameTopBar(
    meta: LudoRoomMeta?,
    boardTheme: LudoBoardTheme,
    isLocalTestMode: Boolean,
    isFullSandbox: Boolean,
    isMuted: Boolean,
    showAdminTrigger: Boolean,
    onMinimizeToChats: () -> Unit,
    onOpenThemePicker: () -> Unit,
    onRestartLocalMatch: (() -> Unit)?,
    onToggleAdminDock: () -> Unit,
    onToggleMute: () -> Unit,
    onRequestLeave: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onMinimizeToChats,
            modifier = Modifier
                .size(44.dp)
                .testTag("ludo_game_minimize_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.chats_back_desc),
                tint = Color.White
            )
        }

        Surface(
            shape = CircleShape,
            color = if (isLocalTestMode) NoirGradientAmber.copy(alpha = 0.18f) else boardTheme.hudCardBg,
            border = BorderStroke(
                1.dp,
                if (isLocalTestMode) NoirGradientAmber.copy(alpha = 0.72f) else boardTheme.hudBorder
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LudoTopBarEmblem(hasActiveRoom = true, size = 15.dp)
                Text(
                    text = when {
                        isFullSandbox -> "SANDBOX"
                        isLocalTestMode -> "SOLO TEST"
                        else -> meta?.roomCode.orEmpty()
                    },
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (isLocalTestMode) NoirGradientAmber else Color.White
                )
            }
        }

        if (meta?.mode == LudoGameMode.QUICK) {
            Spacer(modifier = Modifier.width(5.dp))
            Surface(
                shape = CircleShape,
                color = CandyOrange.copy(alpha = 0.20f),
                border = BorderStroke(1.dp, CandyOrange.copy(alpha = 0.78f))
            ) {
                Text(
                    text = "QUICK ⚡",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = CandyOrange,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // Compact Board Theme Switcher (Royal Classic / Obsidian Neon / Emerald Parlor)
        IconButton(
            onClick = {
                FeedbackManager.playUiTap()
                onOpenThemePicker()
            },
            modifier = Modifier
                .size(44.dp)
                .testTag("ludo_board_theme_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Palette,
                contentDescription = "Switch Ludo board theme",
                tint = boardTheme.accentGold,
                modifier = Modifier.size(21.dp)
            )
        }

        if (showAdminTrigger) {
            IconButton(
                onClick = onToggleAdminDock,
                modifier = Modifier
                    .size(44.dp)
                    .testTag("ludo_admin_topbar_trigger")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = stringResource(R.string.admin_dock_trigger_desc),
                    tint = NoirGradientAmber.copy(alpha = 0.9f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (isLocalTestMode && onRestartLocalMatch != null) {
            IconButton(
                onClick = onRestartLocalMatch,
                modifier = Modifier
                    .size(44.dp)
                    .testTag("ludo_local_restart_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Replay,
                    contentDescription = "Restart Test Match",
                    tint = Color.White
                )
            }
        }

        val soundEnabled by FeedbackManager.soundEnabled.collectAsStateWithLifecycle()
        val hapticsEnabled by FeedbackManager.hapticsEnabled.collectAsStateWithLifecycle()

        IconButton(
            onClick = onToggleMute,
            modifier = Modifier
                .size(44.dp)
                .testTag("ludo_mute_toggle_button")
        ) {
            Icon(
                imageVector = if (soundEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                contentDescription = stringResource(R.string.ludo_mute_toggle_desc),
                tint = if (soundEnabled) Color.White else Color.White.copy(alpha = 0.42f)
            )
        }

        IconButton(
            onClick = { FeedbackManager.toggleHaptics() },
            modifier = Modifier
                .size(44.dp)
                .testTag("ludo_haptics_toggle_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Vibration,
                contentDescription = if (hapticsEnabled) "Disable haptics" else "Enable haptics",
                tint = if (hapticsEnabled) NoirGradientAmber else Color.White.copy(alpha = 0.38f),
                modifier = Modifier.size(20.dp)
            )
        }

        IconButton(
            onClick = {
                FeedbackManager.playUiTap()
                onRequestLeave()
            },
            modifier = Modifier
                .size(44.dp)
                .testTag("ludo_leave_match_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                contentDescription = stringResource(R.string.ludo_leave_room),
                tint = Color(0xFFFF6B7A)
            )
        }
    }
}

@Composable
private fun LudoArenaContent(
    boardState: LudoBoardUiState,
    boardTheme: LudoBoardTheme,
    game: LudoGameState,
    mySeat: Int?,
    mySeatCorner: Int,
    isMyRollPhase: Boolean,
    isMyMovePhase: Boolean,
    validTokenIndices: List<Int>,
    isMatchFinished: Boolean,
    isAdmin: Boolean,
    adminSettings: AdminSettings,
    isFullSandbox: Boolean,
    reactionBubbles: Map<Int, LudoReactionBubble>,
    shieldedSeats: Set<Int>,
    isNoirDark: Boolean,
    maxHudWidth: Dp,
    onToggleAdminDock: () -> Unit,
    onRollDice: () -> Unit,
    onDirectRollDice: (Int) -> Unit,
    onTokenTapped: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val showAdminDot = isAdmin && adminSettings.masterEnabled && !isMatchFinished
    val tokensToWin = boardState.meta?.mode?.tokensToWin ?: LudoEngine.TOKENS_PER_SEAT
    val topLeftSeatIdx = LudoEngine.visualCornerToCanonicalSeat(1, mySeatCorner)
    val topRightSeatIdx = LudoEngine.visualCornerToCanonicalSeat(2, mySeatCorner)
    val bottomLeftSeatIdx = LudoEngine.visualCornerToCanonicalSeat(0, mySeatCorner)
    val bottomRightSeatIdx = LudoEngine.visualCornerToCanonicalSeat(3, mySeatCorner)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Sandbox Instant 1-6 Dice Picker Strip (active only in Full Sandbox mode during ROLL phase)
        if (isFullSandbox && !isMatchFinished) {
            val activeSeatEnum = LudoSeat.fromIndex(game.turnSeat)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = maxHudWidth)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${activeSeatEnum.label} roll:",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = activeSeatEnum.color
                )
                (1..6).forEach { value ->
                    Surface(
                        onClick = { if (game.phase == LudoGamePhase.ROLL) onDirectRollDice(value) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (game.phase == LudoGamePhase.ROLL) {
                            activeSeatEnum.color.copy(alpha = 0.18f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = BorderStroke(
                            1.dp,
                            if (game.phase == LudoGamePhase.ROLL) activeSeatEnum.color else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .testTag("sandbox_dice_$value")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = value.toString(),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // 1. Top Corner Player HUD Row: Visual Top-Left (1) & Visual Top-Right (2)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .widthIn(max = maxHudWidth)
                .padding(vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlayerCornerHudCard(
                seat = LudoSeat.fromIndex(topLeftSeatIdx),
                boardTheme = boardTheme,
                player = boardState.playerBySeat(topLeftSeatIdx),
                homeCount = game.tokensForSeat(topLeftSeatIdx).count { it == LudoEngine.HOME_STEP },
                tokensToWin = tokensToWin,
                isActiveTurn = game.turnSeat == topLeftSeatIdx && !isMatchFinished,
                isMe = mySeat == topLeftSeatIdx,
                canRoll = isMyRollPhase && mySeat == topLeftSeatIdx,
                diceValue = if (boardState.isDiceRollingOptimistic && game.turnSeat == topLeftSeatIdx) {
                    boardState.optimisticDiceFace
                } else if (game.turnSeat == topLeftSeatIdx) {
                    game.diceValue
                } else {
                    0
                },
                isRolling = boardState.isDiceRollingOptimistic && game.turnSeat == topLeftSeatIdx,
                timerFraction = boardState.turnRemainingFraction,
                timerSeconds = boardState.turnRemainingSeconds,
                finishRank = game.finishOrder.indexOf(topLeftSeatIdx).takeIf { it >= 0 }?.plus(1),
                reactionBubble = reactionBubbles[topLeftSeatIdx],
                alignEnd = false,
                showAdminTrigger = showAdminDot && mySeat == topLeftSeatIdx,
                onToggleAdminDock = onToggleAdminDock,
                onRollDice = onRollDice,
                modifier = Modifier.weight(1f)
            )

            PlayerCornerHudCard(
                seat = LudoSeat.fromIndex(topRightSeatIdx),
                boardTheme = boardTheme,
                player = boardState.playerBySeat(topRightSeatIdx),
                homeCount = game.tokensForSeat(topRightSeatIdx).count { it == LudoEngine.HOME_STEP },
                tokensToWin = tokensToWin,
                isActiveTurn = game.turnSeat == topRightSeatIdx && !isMatchFinished,
                isMe = mySeat == topRightSeatIdx,
                canRoll = isMyRollPhase && mySeat == topRightSeatIdx,
                diceValue = if (boardState.isDiceRollingOptimistic && game.turnSeat == topRightSeatIdx) {
                    boardState.optimisticDiceFace
                } else if (game.turnSeat == topRightSeatIdx) {
                    game.diceValue
                } else {
                    0
                },
                isRolling = boardState.isDiceRollingOptimistic && game.turnSeat == topRightSeatIdx,
                timerFraction = boardState.turnRemainingFraction,
                timerSeconds = boardState.turnRemainingSeconds,
                finishRank = game.finishOrder.indexOf(topRightSeatIdx).takeIf { it >= 0 }?.plus(1),
                reactionBubble = reactionBubbles[topRightSeatIdx],
                alignEnd = true,
                showAdminTrigger = showAdminDot && mySeat == topRightSeatIdx,
                onToggleAdminDock = onToggleAdminDock,
                onRollDice = onRollDice,
                modifier = Modifier.weight(1f)
            )
        }

        // Crisp Live Turn Status Pill above the board
        if (!isMatchFinished) {
            val activeSeatColor = boardTheme.seatPalette(game.turnSeat).primary
            val activePlayerName = boardState.playerBySeat(game.turnSeat)?.let {
                it.displayName.ifBlank { it.handle }
            } ?: LudoSeat.fromIndex(game.turnSeat).label
            val isMineNow = mySeat != null && game.turnSeat == mySeat
            val statusText = when {
                boardState.isDiceRollingOptimistic && isMineNow -> "Rolling dice…"
                isMyRollPhase -> "Your turn — Tap Dice"
                isMyMovePhase && validTokenIndices.isEmpty() -> "No valid moves"
                isMyMovePhase && game.diceValue in 1..6 -> "Rolled ${game.diceValue} — Tap a glowing piece"
                isMineNow && game.phase == LudoGamePhase.MOVE && game.diceValue in 1..6 -> "Rolled ${game.diceValue}…"
                else -> "$activePlayerName's turn"
            }
            val pillAccent = if (isMineNow) activeSeatColor else boardTheme.hudBorder
            Surface(
                shape = CircleShape,
                color = if (isMineNow) activeSeatColor.copy(alpha = 0.22f) else boardTheme.hudCardBg.copy(alpha = 0.92f),
                border = BorderStroke(1.2.dp, pillAccent.copy(alpha = if (isMineNow) 0.85f else 0.6f)),
                modifier = Modifier
                    .padding(vertical = 1.dp)
                    .testTag("ludo_turn_status_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(activeSeatColor)
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 2. Square Ludo Board: dynamically sized to minOf(maxWidth, maxHeight) inside weight(1f, fill = false)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .padding(vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            val boardSize = minOf(maxWidth, maxHeight).coerceAtLeast(120.dp)
            LudoBoardCanvas(
                game = game,
                activeSeats = boardState.activeSeats,
                mySeat = mySeat,
                mySeatCorner = mySeatCorner,
                isMyMovePhase = isMyMovePhase,
                isInputLocked = boardState.isAnimatingOrSubmitting || boardState.isDiceRollingOptimistic,
                validTokenIndices = validTokenIndices,
                onTokenTapped = onTokenTapped,
                shieldedSeats = shieldedSeats,
                boardTheme = boardTheme,
                roomKey = "${boardState.activeRoomCode.orEmpty()}_${game.matchId}",
                modifier = Modifier.size(boardSize)
            )

            // Floating celebratory callout pill ("🏆 [Name] TOPPED THE GAME!", "KNOCKOUT! +1 Roll 💥", "HOME! +1 Roll 🏆", "SAFE! ⭐")
            androidx.compose.animation.AnimatedVisibility(
                visible = boardState.bannerMessage != null,
                enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.80f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)),
                exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.86f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp)
            ) {
                val msg = boardState.bannerMessage.orEmpty()
                val isWinnerCallout = msg.contains("TOPPED", ignoreCase = true)
                val pillAccent = when {
                    isWinnerCallout -> Color(0xFFFFD54F)
                    msg.contains("KNOCKOUT", ignoreCase = true) -> LudoSeat.RED.color
                    msg.contains("HOME", ignoreCase = true) -> LudoSeat.GREEN.color
                    msg.contains("SAFE", ignoreCase = true) -> LudoSeat.YELLOW.color
                    msg.contains("SIXES", ignoreCase = true) -> CandyOrange
                    else -> boardTheme.accentGold
                }
                Surface(
                    shape = CircleShape,
                    color = if (isWinnerCallout) Color(0xF52A1B05) else Color(0xF214141E),
                    border = BorderStroke(if (isWinnerCallout) 2.dp else 1.4.dp, pillAccent),
                    shadowElevation = if (isWinnerCallout) 14.dp else 8.dp
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = if (isWinnerCallout) Color(0xFFFFE58F) else Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                    )
                }
            }
        }

        // 2b. Slim Quick Unlock Action Pill right under the board when it's the local player's MOVE phase
        if (isMyMovePhase && validTokenIndices.isNotEmpty() && !isMatchFinished && mySeat != null) {
            val seatTokens = game.tokensForSeat(mySeat)
            val firstBaseUnlockIdx = if (game.diceValue == 6) {
                validTokenIndices.firstOrNull { idx ->
                    seatTokens.getOrElse(idx) { LudoEngine.BASE_STEP } == LudoEngine.BASE_STEP
                }
            } else {
                null
            }
            val seatAccent = boardTheme.seatPalette(mySeat).primary
            Surface(
                shape = CircleShape,
                color = boardTheme.hudCardBg.copy(alpha = 0.94f),
                border = BorderStroke(1.2.dp, seatAccent.copy(alpha = 0.85f)),
                modifier = Modifier
                    .widthIn(max = maxHudWidth)
                    .padding(vertical = 2.dp)
                    .testTag("ludo_move_action_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Rolled ${game.diceValue} • Tap a glowing piece",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (firstBaseUnlockIdx != null) {
                        Surface(
                            onClick = {
                                FeedbackManager.playUiTap()
                                onTokenTapped(firstBaseUnlockIdx)
                            },
                            shape = CircleShape,
                            color = seatAccent,
                            modifier = Modifier.testTag("ludo_quick_unlock_button")
                        ) {
                            Text(
                                text = "Unlock Piece",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }

        // 3. Bottom Corner Player HUD Row: Visual Bottom-Left (0 — ALWAYS local player) & Visual Bottom-Right (3)
        // Sits tightly below the board and cleanly ABOVE Scaffold.bottomBar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .widthIn(max = maxHudWidth)
                .padding(top = 3.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlayerCornerHudCard(
                seat = LudoSeat.fromIndex(bottomLeftSeatIdx),
                boardTheme = boardTheme,
                player = boardState.playerBySeat(bottomLeftSeatIdx),
                homeCount = game.tokensForSeat(bottomLeftSeatIdx).count { it == LudoEngine.HOME_STEP },
                tokensToWin = tokensToWin,
                isActiveTurn = game.turnSeat == bottomLeftSeatIdx && !isMatchFinished,
                isMe = mySeat == bottomLeftSeatIdx,
                canRoll = isMyRollPhase && mySeat == bottomLeftSeatIdx,
                diceValue = if (boardState.isDiceRollingOptimistic && game.turnSeat == bottomLeftSeatIdx) {
                    boardState.optimisticDiceFace
                } else if (game.turnSeat == bottomLeftSeatIdx) {
                    game.diceValue
                } else {
                    0
                },
                isRolling = boardState.isDiceRollingOptimistic && game.turnSeat == bottomLeftSeatIdx,
                timerFraction = boardState.turnRemainingFraction,
                timerSeconds = boardState.turnRemainingSeconds,
                finishRank = game.finishOrder.indexOf(bottomLeftSeatIdx).takeIf { it >= 0 }?.plus(1),
                reactionBubble = reactionBubbles[bottomLeftSeatIdx],
                alignEnd = false,
                showAdminTrigger = showAdminDot && mySeat == bottomLeftSeatIdx,
                onToggleAdminDock = onToggleAdminDock,
                onRollDice = onRollDice,
                modifier = Modifier.weight(1f)
            )

            PlayerCornerHudCard(
                seat = LudoSeat.fromIndex(bottomRightSeatIdx),
                boardTheme = boardTheme,
                player = boardState.playerBySeat(bottomRightSeatIdx),
                homeCount = game.tokensForSeat(bottomRightSeatIdx).count { it == LudoEngine.HOME_STEP },
                tokensToWin = tokensToWin,
                isActiveTurn = game.turnSeat == bottomRightSeatIdx && !isMatchFinished,
                isMe = mySeat == bottomRightSeatIdx,
                canRoll = isMyRollPhase && mySeat == bottomRightSeatIdx,
                diceValue = if (boardState.isDiceRollingOptimistic && game.turnSeat == bottomRightSeatIdx) {
                    boardState.optimisticDiceFace
                } else if (game.turnSeat == bottomRightSeatIdx) {
                    game.diceValue
                } else {
                    0
                },
                isRolling = boardState.isDiceRollingOptimistic && game.turnSeat == bottomRightSeatIdx,
                timerFraction = boardState.turnRemainingFraction,
                timerSeconds = boardState.turnRemainingSeconds,
                finishRank = game.finishOrder.indexOf(bottomRightSeatIdx).takeIf { it >= 0 }?.plus(1),
                reactionBubble = reactionBubbles[bottomRightSeatIdx],
                alignEnd = true,
                showAdminTrigger = showAdminDot && mySeat == bottomRightSeatIdx,
                onToggleAdminDock = onToggleAdminDock,
                onRollDice = onRollDice,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun PlayerCornerHudCard(
    seat: LudoSeat,
    boardTheme: LudoBoardTheme,
    player: LudoPlayer?,
    homeCount: Int,
    tokensToWin: Int,
    isActiveTurn: Boolean,
    isMe: Boolean,
    canRoll: Boolean,
    diceValue: Int,
    isRolling: Boolean,
    timerFraction: Float,
    timerSeconds: Int,
    finishRank: Int?,
    reactionBubble: LudoReactionBubble?,
    alignEnd: Boolean,
    showAdminTrigger: Boolean,
    onToggleAdminDock: () -> Unit,
    onRollDice: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (player == null) {
        Spacer(modifier = modifier.height(60.dp))
        return
    }
    val seatPal = boardTheme.seatPalette(seat.index)
    val isChampion = finishRank == 1

    Box(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = when {
                isChampion -> Color(0xFF332609)
                isActiveTurn -> seatPal.dark.copy(alpha = 0.55f)
                else -> boardTheme.hudCardBg.copy(alpha = 0.94f)
            },
            border = BorderStroke(
                width = when {
                    isChampion -> 2.dp
                    isActiveTurn -> 1.9.dp
                    else -> 1.dp
                },
                color = when {
                    isChampion -> Color(0xFFFFD54F)
                    isActiveTurn -> seatPal.primary
                    else -> boardTheme.hudBorder.copy(alpha = 0.72f)
                }
            ),
            shadowElevation = if (isActiveTurn || isChampion) 8.dp else 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp, max = 70.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (alignEnd) {
                    if (isActiveTurn || diceValue > 0) {
                        TumblingDiceBox(
                            seat = seat,
                            diceValue = diceValue,
                            isRolling = isRolling,
                            canRoll = canRoll,
                            onRoll = onRollDice
                        )
                    }
                    PlayerHudMetaText(
                        player = player,
                        seat = seat,
                        seatColor = seatPal.primary,
                        homeCount = homeCount,
                        tokensToWin = tokensToWin,
                        isMe = isMe,
                        isActiveTurn = isActiveTurn,
                        timerSeconds = timerSeconds,
                        finishRank = finishRank,
                        alignEnd = true,
                        modifier = Modifier.weight(1f)
                    )
                    PlayerAvatarWithTimerRing(
                        player = player,
                        seatColor = seatPal.primary,
                        finishRank = finishRank,
                        isActiveTurn = isActiveTurn,
                        timerFraction = timerFraction
                    )
                } else {
                    PlayerAvatarWithTimerRing(
                        player = player,
                        seatColor = seatPal.primary,
                        finishRank = finishRank,
                        isActiveTurn = isActiveTurn,
                        timerFraction = timerFraction
                    )
                    PlayerHudMetaText(
                        player = player,
                        seat = seat,
                        seatColor = seatPal.primary,
                        homeCount = homeCount,
                        tokensToWin = tokensToWin,
                        isMe = isMe,
                        isActiveTurn = isActiveTurn,
                        timerSeconds = timerSeconds,
                        finishRank = finishRank,
                        alignEnd = false,
                        modifier = Modifier.weight(1f)
                    )
                    if (isActiveTurn || diceValue > 0) {
                        TumblingDiceBox(
                            seat = seat,
                            diceValue = diceValue,
                            isRolling = isRolling,
                            canRoll = canRoll,
                            onRoll = onRollDice
                        )
                    }
                }
            }
        }

        // 3.5s floating live HUD banter toast beside the player's corner avatar card
        AnimatedVisibility(
            visible = reactionBubble != null,
            enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn() + scaleIn(initialScale = 0.8f),
            exit = slideOutVertically(targetOffsetY = { -it / 3 }) + fadeOut() + scaleOut(targetScale = 0.85f),
            modifier = Modifier
                .align(if (alignEnd) Alignment.TopEnd else Alignment.TopStart)
                .offset(y = (-24).dp)
        ) {
            val bubbleText = reactionBubble?.text.orEmpty()
            val resolvedSticker = remember(bubbleText) { KineticStickerPack.resolveByUrl(bubbleText) }
            val isRemoteGif = bubbleText.startsWith("http://") || bubbleText.startsWith("https://")
            if (resolvedSticker != null) {
                KineticStickerMiniPill(
                    sticker = resolvedSticker,
                    modifier = Modifier.testTag("ludo_hud_sticker_toast_${seat.index}")
                )
            } else if (isRemoteGif) {
                val gifLoader = com.example.ui.components.rememberMorganGifImageLoader()
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Black.copy(alpha = 0.78f),
                    border = BorderStroke(1.5.dp, seat.color),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .size(width = 96.dp, height = 72.dp)
                        .testTag("ludo_hud_gif_toast_${seat.index}")
                ) {
                    coil.compose.SubcomposeAsyncImage(
                        model = bubbleText,
                        imageLoader = gifLoader,
                        contentDescription = "Animated GIF reaction",
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomEnd = if (alignEnd) 4.dp else 16.dp,
                        bottomStart = if (alignEnd) 16.dp else 4.dp
                    ),
                    color = seat.color.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .widthIn(max = 176.dp)
                        .testTag("ludo_hud_chat_toast_${seat.index}")
                ) {
                    Text(
                        text = bubbleText,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = if (seat == LudoSeat.YELLOW) Color(0xFF141418) else Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Subtle low-opacity crown dot trigger strictly visible ONLY on Admin's own HUD card when Master is ON
        if (showAdminTrigger) {
            Surface(
                onClick = onToggleAdminDock,
                shape = CircleShape,
                color = Color(0xFF14141C).copy(alpha = 0.65f),
                border = BorderStroke(1.dp, NoirGradientAmber.copy(alpha = 0.55f)),
                modifier = Modifier
                    .align(if (alignEnd) Alignment.TopStart else Alignment.TopEnd)
                    .offset(x = if (alignEnd) (-4).dp else 4.dp, y = (-6).dp)
                    .size(22.dp)
                    .alpha(0.72f)
                    .testTag("ludo_admin_hud_trigger")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = stringResource(R.string.admin_dock_trigger_desc),
                        tint = NoirGradientAmber,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerAvatarWithTimerRing(
    player: LudoPlayer,
    seatColor: Color,
    finishRank: Int?,
    isActiveTurn: Boolean,
    timerFraction: Float
) {
    val smoothSweep by animateFloatAsState(
        targetValue = if (isActiveTurn) timerFraction.coerceIn(0f, 1f) * 360f else 0f,
        animationSpec = tween(durationMillis = 220, easing = LinearEasing),
        label = "turn_timer_ring"
    )
    Box(
        modifier = Modifier.size(44.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = if (finishRank == 1) Color(0xFFFFD54F).copy(alpha = 0.72f) else seatColor.copy(alpha = 0.28f),
                style = Stroke(width = 2.6.dp.toPx())
            )
            if (isActiveTurn) {
                val ringColor = if (timerFraction < 0.28f) Color(0xFFFF3B5C) else seatColor
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = smoothSweep,
                    useCenter = false,
                    style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }
        UserAvatar(
            name = player.displayName.ifBlank { player.username },
            photoUrl = player.photoUrl,
            size = 36.dp
        )
        // Live crown badge on winning player's avatar
        if (finishRank == 1) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 2.dp, y = (-3).dp)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFFD54F)),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "👑", fontSize = 10.sp)
            }
        }
        // Live online indicator dot
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(10.dp)
                .clip(CircleShape)
                .background(Color(0xFF14161F))
                .padding(1.5.dp)
                .clip(CircleShape)
                .background(if (player.online) LudoSeat.GREEN.color else Color.Gray)
        )
    }
}

@Composable
private fun PlayerHudMetaText(
    player: LudoPlayer,
    seat: LudoSeat,
    seatColor: Color,
    homeCount: Int,
    tokensToWin: Int,
    isMe: Boolean,
    isActiveTurn: Boolean,
    timerSeconds: Int,
    finishRank: Int?,
    alignEnd: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
    ) {
        Text(
            text = player.handle,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        // Finished-token progress dots (e.g. ● ● ○ ○) + status label
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (!alignEnd) {
                HomeTokenProgressDots(
                    homeCount = homeCount,
                    total = tokensToWin,
                    activeColor = if (finishRank == 1) Color(0xFFFFD54F) else seatColor
                )
            }
            when {
                finishRank != null -> {
                    val medal = when (finishRank) {
                        1 -> "👑 #1"
                        2 -> "🥈 #2"
                        3 -> "🥉 #3"
                        else -> "#$finishRank"
                    }
                    Text(
                        text = medal,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black),
                        color = if (finishRank == 1) Color(0xFFFFD54F) else Color(0xFFE2E8F0),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                player.missedTurns >= 3 -> {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = "AFK",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                isActiveTurn -> {
                    Text(
                        text = if (isMe) "${timerSeconds}s • You" else "${timerSeconds}s",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = seatColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                else -> {
                    Text(
                        text = when {
                            !player.online -> "Offline"
                            isMe -> "You"
                            else -> seat.label
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFB6C0D4),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (alignEnd) {
                HomeTokenProgressDots(
                    homeCount = homeCount,
                    total = tokensToWin,
                    activeColor = if (finishRank == 1) Color(0xFFFFD54F) else seatColor
                )
            }
        }
    }
}

@Composable
private fun HomeTokenProgressDots(
    homeCount: Int,
    total: Int,
    activeColor: Color
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until total.coerceIn(2, 4)) {
            val filled = i < homeCount
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (filled) activeColor else Color.White.copy(alpha = 0.16f))
            )
        }
    }
}

@Composable
private fun TumblingDiceBox(
    seat: LudoSeat,
    diceValue: Int,
    isRolling: Boolean,
    canRoll: Boolean,
    onRoll: () -> Unit
) {
    val pulse = rememberInfiniteTransition(label = "dice_pulse")
    val readyScale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = if (canRoll) 1.09f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dice_scale"
    )
    val tumbleAngle by pulse.animateFloat(
        initialValue = -22f,
        targetValue = 22f,
        animationSpec = infiniteRepeatable(
            animation = tween(95, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dice_tumble_wobble"
    )
    val spinAngle by animateFloatAsState(
        targetValue = if (isRolling) 360f else 0f,
        animationSpec = if (isRolling) tween(480, easing = FastOutSlowInEasing) else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "dice_spin"
    )
    val landPopScale = remember { Animatable(1f) }
    val sixGlowAlpha = remember { Animatable(0f) }
    LaunchedEffect(isRolling, diceValue) {
        if (!isRolling && diceValue in 1..6) {
            landPopScale.snapTo(if (diceValue == 6) 1.32f else 1.18f)
            if (diceValue == 6) {
                sixGlowAlpha.snapTo(1f)
            } else {
                sixGlowAlpha.snapTo(0f)
            }
            landPopScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
            if (diceValue == 6) {
                sixGlowAlpha.animateTo(
                    targetValue = 0.45f,
                    animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing)
                )
            }
        } else if (isRolling) {
            sixGlowAlpha.snapTo(0f)
        }
    }

    val face = diceValue.coerceIn(1, 6)
    val showQuestion = diceValue == 0 && !isRolling
    val isGoldSix = face == 6 && !isRolling && !showQuestion
    val effectiveScale = when {
        isRolling -> 1.08f
        canRoll -> readyScale
        else -> landPopScale.value
    }

    Box(
        modifier = Modifier
            .size(48.dp)
            .scale(effectiveScale)
            .rotate(if (isRolling) spinAngle + tumbleAngle else 0f)
            .clip(RoundedCornerShape(13.dp))
            .clickable(enabled = canRoll) {
                onRoll()
            }
            .testTag("ludo_dice_button_${seat.index}"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(44.dp)) {
            val w = size.width
            val h = size.height
            val goldGlow = Color(0xFFFFC93C)

            // Radiant gold glow aura when a 6 lands
            if (isGoldSix && sixGlowAlpha.value > 0.02f) {
                drawRoundRect(
                    color = goldGlow.copy(alpha = 0.42f * sixGlowAlpha.value),
                    topLeft = Offset(-3.dp.toPx(), -3.dp.toPx()),
                    size = Size(w + 6.dp.toPx(), h + 6.dp.toPx()),
                    cornerRadius = CornerRadius(w * 0.28f, w * 0.28f)
                )
            }

            // 3D-style elevated die body
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = when {
                        isGoldSix -> listOf(Color(0xFFFFFBE8), Color(0xFFFFE599))
                        canRoll -> listOf(Color.White, Color(0xFFF0EFEA))
                        else -> listOf(Color(0xFFF6F6F8), Color(0xFFDDE0E8))
                    }
                ),
                size = Size(w, h),
                cornerRadius = CornerRadius(w * 0.24f, w * 0.24f)
            )
            drawRoundRect(
                color = when {
                    isGoldSix -> Color(0xFFF59E0B)
                    canRoll -> seat.color
                    else -> Color(0xFF8B8D9C)
                },
                size = Size(w, h),
                cornerRadius = CornerRadius(w * 0.24f, w * 0.24f),
                style = Stroke(width = if (isGoldSix || canRoll) 3.dp.toPx() else 1.8.dp.toPx())
            )

            val pipColor = if (face == 6 && !showQuestion) LudoSeat.RED.color else Color(0xFF14141A)
            val pipR = w * 0.088f
            val l = w * 0.27f
            val c = w * 0.50f
            val r = w * 0.73f

            val pips = if (showQuestion) {
                listOf(Offset(c, c))
            } else {
                when (face) {
                    1 -> listOf(Offset(c, c))
                    2 -> listOf(Offset(l, l), Offset(r, r))
                    3 -> listOf(Offset(l, l), Offset(c, c), Offset(r, r))
                    4 -> listOf(Offset(l, l), Offset(r, l), Offset(l, r), Offset(r, r))
                    5 -> listOf(Offset(l, l), Offset(r, l), Offset(c, c), Offset(l, r), Offset(r, r))
                    else -> listOf(
                        Offset(l, l), Offset(r, l),
                        Offset(l, c), Offset(r, c),
                        Offset(l, r), Offset(r, r)
                    )
                }
            }
            pips.forEach { pt ->
                drawCircle(
                    color = if (showQuestion) seat.color else pipColor,
                    radius = if (showQuestion) pipR * 1.45f else pipR,
                    center = pt
                )
            }
        }
    }
}

@Composable
private fun LudoVictoryOverlay(
    boardState: LudoBoardUiState,
    boardTheme: LudoBoardTheme,
    onRematch: () -> Unit,
    onExit: () -> Unit
) {
    val confettiTransition = rememberInfiniteTransition(label = "ludo_confetti")
    val confettiPhase by confettiTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "confetti_fall"
    )

    val rankings = remember(boardState.game.finishOrder, boardState.activeSeats) {
        val base = boardState.game.finishOrder.toMutableList()
        boardState.activeSeats.forEach { seat ->
            if (seat !in base) base.add(seat)
        }
        base.toList()
    }
    val tokensToWin = boardState.meta?.mode?.tokensToWin ?: LudoEngine.TOKENS_PER_SEAT
    val winnerSeat = rankings.firstOrNull()
    val winnerPlayer = winnerSeat?.let { boardState.playerBySeat(it) }
    val totalCaptures = boardState.game.captures.values.sum()
    val totalSixes = boardState.game.sixes.values.sum()
    val winnerHomeCount = winnerSeat?.let { s ->
        boardState.game.tokensForSeat(s).count { it == LudoEngine.HOME_STEP }
    } ?: tokensToWin

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.78f))
            .testTag("ludo_podium_overlay"),
        contentAlignment = Alignment.Center
    ) {
        // Lightweight GPU confetti celebration burst
        Canvas(modifier = Modifier.fillMaxSize()) {
            val colors = listOf(
                Color(0xFFFFD54F),
                boardTheme.redSeat.primary,
                boardTheme.greenSeat.primary,
                boardTheme.yellowSeat.primary,
                boardTheme.blueSeat.primary,
                Color(0xFFFDE68A)
            )
            for (i in 0 until 44) {
                val seed = i * 37.3f
                val x = ((sin(seed) * 0.5f + 0.5f) * size.width) + cos(confettiPhase * 6.28f + i) * 20f
                val y = ((confettiPhase + (i % 14) / 14f) % 1f) * size.height
                drawCircle(
                    color = colors[i % colors.size].copy(alpha = 0.88f),
                    radius = (3.8f + (i % 5) * 1.6f),
                    center = Offset(x, y)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF131622),
            border = BorderStroke(
                width = 1.6.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFFFD54F), boardTheme.innerBezel.copy(alpha = 0.4f))
                )
            ),
            shadowElevation = 20.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .widthIn(max = 440.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Crown + Top Winner Pill
                Surface(
                    shape = CircleShape,
                    color = Color(0x33FFD54F),
                    border = BorderStroke(1.2.dp, Color(0xFFFFD54F))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = Color(0xFFFFD54F),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "TOP WINNER",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.sp
                            ),
                            color = Color(0xFFFFE58F)
                        )
                    }
                }

                Text(
                    text = winnerPlayer?.displayName?.ifBlank { winnerPlayer.handle }
                        ?: winnerSeat?.let { LudoSeat.fromIndex(it).label }
                        ?: stringResource(R.string.ludo_match_complete_title),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                // 3-Tier Elevated Victory Podium (2nd left, elevated 1st center, 3rd right)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    val secondSeat = rankings.getOrNull(1)
                    val thirdSeat = rankings.getOrNull(2)

                    if (rankings.size >= 3) {
                        PodiumPedestalColumn(
                            rank = 2,
                            seatIdx = secondSeat,
                            player = secondSeat?.let { boardState.playerBySeat(it) },
                            boardTheme = boardTheme,
                            pedestalHeight = 56.dp,
                            modifier = Modifier.weight(1f)
                        )
                        PodiumPedestalColumn(
                            rank = 1,
                            seatIdx = winnerSeat,
                            player = winnerPlayer,
                            boardTheme = boardTheme,
                            pedestalHeight = 82.dp,
                            modifier = Modifier.weight(1.15f)
                        )
                        PodiumPedestalColumn(
                            rank = 3,
                            seatIdx = thirdSeat,
                            player = thirdSeat?.let { boardState.playerBySeat(it) },
                            boardTheme = boardTheme,
                            pedestalHeight = 44.dp,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        PodiumPedestalColumn(
                            rank = 1,
                            seatIdx = winnerSeat,
                            player = winnerPlayer,
                            boardTheme = boardTheme,
                            pedestalHeight = 76.dp,
                            modifier = Modifier.weight(1.15f)
                        )
                        PodiumPedestalColumn(
                            rank = 2,
                            seatIdx = secondSeat,
                            player = secondSeat?.let { boardState.playerBySeat(it) },
                            boardTheme = boardTheme,
                            pedestalHeight = 52.dp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // 4th place compact chip if 4P match
                val fourthSeat = rankings.getOrNull(3)
                if (fourthSeat != null) {
                    val fourthPlayer = boardState.playerBySeat(fourthSeat)
                    Text(
                        text = "#4  ${fourthPlayer?.displayName?.ifBlank { fourthPlayer.handle } ?: LudoSeat.fromIndex(fourthSeat).label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8)
                    )
                }

                // Match Highlights Strip (Tokens Home, Captures, Sixes)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VictoryStatChip(
                        label = "Home",
                        value = "$winnerHomeCount/$tokensToWin",
                        accent = Color(0xFF22C55E),
                        modifier = Modifier.weight(1f)
                    )
                    VictoryStatChip(
                        label = "Captures",
                        value = totalCaptures.toString(),
                        accent = Color(0xFFFF3B5C),
                        modifier = Modifier.weight(1f)
                    )
                    VictoryStatChip(
                        label = "Sixes",
                        value = totalSixes.toString(),
                        accent = Color(0xFFFFD54F),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                GradientActionButton(
                    text = "Play Again (Rematch)",
                    icon = Icons.Rounded.Replay,
                    onClick = onRematch,
                    modifier = Modifier.testTag("ludo_rematch_button")
                )

                OutlinedButton(
                    onClick = onExit,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF3B445B)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("ludo_podium_exit_button")
                ) {
                    Text(
                        text = "Back to Lobby",
                        color = Color(0xFFE2E8F0),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun PodiumPedestalColumn(
    rank: Int,
    seatIdx: Int?,
    player: LudoPlayer?,
    boardTheme: LudoBoardTheme,
    pedestalHeight: Dp,
    modifier: Modifier = Modifier
) {
    val seatColor = seatIdx?.let { boardTheme.seatPalette(it).primary } ?: Color(0xFF64748B)
    val pedestalBrush = when (rank) {
        1 -> Brush.verticalGradient(listOf(Color(0xFFFFD54F), Color(0xFFB45309)))
        2 -> Brush.verticalGradient(listOf(Color(0xFFE2E8F0), Color(0xFF64748B)))
        else -> Brush.verticalGradient(listOf(Color(0xFFFDBA74), Color(0xFF9A3412)))
    }
    val rankLabel = when (rank) {
        1 -> "#1"
        2 -> "#2"
        else -> "#3"
    }
    val displayLabel = player?.displayName?.ifBlank { player.handle }
        ?: seatIdx?.let { LudoSeat.fromIndex(it).label }
        ?: "—"

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (rank == 1) {
            Text(text = "👑", fontSize = 18.sp)
        }
        Box(
            modifier = Modifier
                .size(if (rank == 1) 52.dp else 40.dp)
                .clip(CircleShape)
                .background(seatColor.copy(alpha = 0.28f))
                .padding(3.dp),
            contentAlignment = Alignment.Center
        ) {
            UserAvatar(
                name = displayLabel,
                photoUrl = player?.photoUrl.orEmpty(),
                size = if (rank == 1) 44.dp else 34.dp
            )
        }
        Text(
            text = displayLabel,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (rank == 1) FontWeight.ExtraBold else FontWeight.SemiBold
            ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(pedestalHeight)
                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 6.dp, bottomEnd = 6.dp))
                .background(pedestalBrush),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = rankLabel,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                color = if (rank <= 2) Color(0xFF1A1205) else Color.White
            )
        }
    }
}

@Composable
private fun VictoryStatChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF1B2032),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF94A3B8)
            )
        }
    }
}
