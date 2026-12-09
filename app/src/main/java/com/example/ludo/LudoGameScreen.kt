package com.example.ludo

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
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
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.admin.AdminSettings
import com.example.data.FirebaseProvider
import com.example.ui.components.CopyableErrorBanner
import com.example.ui.components.GradientActionButton
import com.example.ui.components.UserAvatar
import com.example.ui.theme.MorganThemeDefaults
import com.example.ui.theme.NoirGradientAmber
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
    val reactionBubbles by reactionBubblesFlow.collectAsStateWithLifecycle()
    var showLeaveConfirm by remember { mutableStateOf(false) }

    val meta = boardState.meta
    val game = boardState.game
    val authUid = FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid?.takeIf { it.isNotBlank() }
    val effectiveUid = authUid ?: currentUserId
    val myPlayer = boardState.playerByUid(effectiveUid) ?: boardState.playerByUid(currentUserId)
    val mySeat = myPlayer?.seat
    val effectiveSeat = if (isFullSandbox) game.turnSeat else mySeat
    val isMyTurn = effectiveSeat != null && game.turnSeat == effectiveSeat && game.phase != LudoGamePhase.FINISHED
    val isMyRollPhase = isMyTurn && game.phase == LudoGamePhase.ROLL
    val isMyMovePhase = isMyTurn && game.phase == LudoGamePhase.MOVE

    val validTokenIndices = remember(game.seq, effectiveSeat, game.phase, game.diceValue) {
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
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Stay on board during transient nulls/errors; only show missing card after confirmed 2s retry get()
        if (!isLocalTestMode && boardState.roomMissingConfirmed) {
            LudoRoomStatusPlaceholder(
                roomCode = boardState.activeRoomCode.orEmpty(),
                isLoading = false,
                errorMessage = boardState.roomError,
                onMinimizeToChats = onMinimizeToChats,
                onRetry = onRetryRoom,
                onBackToLobby = onBackToLobby
            )
            return@BoxWithConstraints
        }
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
                        isLocalTestMode = isLocalTestMode,
                        isFullSandbox = isFullSandbox,
                        isMuted = isMuted,
                        showAdminTrigger = showAdminTopTrigger,
                        onMinimizeToChats = onMinimizeToChats,
                        onRestartLocalMatch = onRestartLocalMatch,
                        onToggleAdminDock = onToggleAdminDock,
                        onToggleMute = onToggleMute,
                        onRequestLeave = handleRequestLeave
                    )
                    LudoArenaContent(
                        boardState = boardState,
                        game = game,
                        mySeat = effectiveSeat,
                        isMyRollPhase = isMyRollPhase,
                        isMyMovePhase = isMyMovePhase,
                        validTokenIndices = validTokenIndices,
                        isMatchFinished = isMatchFinished,
                        isAdmin = isAdmin,
                        adminSettings = adminSettings,
                        isFullSandbox = isFullSandbox,
                        reactionBubbles = reactionBubbles,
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
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    LudoGameTopBar(
                        meta = meta,
                        isLocalTestMode = isLocalTestMode,
                        isFullSandbox = isFullSandbox,
                        isMuted = isMuted,
                        showAdminTrigger = showAdminTopTrigger,
                        onMinimizeToChats = onMinimizeToChats,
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
                            onSendQuickReaction = onSendQuickReaction
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            ) { innerPadding ->
                LudoArenaContent(
                    boardState = boardState,
                    game = game,
                    mySeat = effectiveSeat,
                    isMyRollPhase = isMyRollPhase,
                    isMyMovePhase = isMyMovePhase,
                    validTokenIndices = validTokenIndices,
                    isMatchFinished = isMatchFinished,
                    isAdmin = isAdmin,
                    adminSettings = adminSettings,
                    isFullSandbox = isFullSandbox,
                    reactionBubbles = reactionBubbles,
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

        // Celebration Confetti + Podium Results Overlay on Match Finish
        if (isMatchFinished) {
            LudoPodiumOverlay(
                boardState = boardState,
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
    isLocalTestMode: Boolean,
    isFullSandbox: Boolean,
    isMuted: Boolean,
    showAdminTrigger: Boolean,
    onMinimizeToChats: () -> Unit,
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
                .size(48.dp)
                .testTag("ludo_game_minimize_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.chats_back_desc),
                tint = MaterialTheme.colorScheme.onBackground
            )
        }

        Surface(
            shape = CircleShape,
            color = if (isLocalTestMode) NoirGradientAmber.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(
                1.dp,
                if (isLocalTestMode) NoirGradientAmber.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LudoTopBarEmblem(hasActiveRoom = true, size = 16.dp)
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
                    color = if (isLocalTestMode) NoirGradientAmber else MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        if (showAdminTrigger) {
            IconButton(
                onClick = onToggleAdminDock,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("ludo_admin_topbar_trigger")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = stringResource(R.string.admin_dock_trigger_desc),
                    tint = NoirGradientAmber.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (isLocalTestMode && onRestartLocalMatch != null) {
            IconButton(
                onClick = onRestartLocalMatch,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("ludo_local_restart_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Replay,
                    contentDescription = "Restart Test Match",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        IconButton(
            onClick = onToggleMute,
            modifier = Modifier
                .size(48.dp)
                .testTag("ludo_mute_toggle_button")
        ) {
            Icon(
                imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = stringResource(R.string.ludo_mute_toggle_desc),
                tint = MaterialTheme.colorScheme.onBackground
            )
        }

        IconButton(
            onClick = onRequestLeave,
            modifier = Modifier
                .size(48.dp)
                .testTag("ludo_leave_match_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                contentDescription = stringResource(R.string.ludo_leave_room),
                tint = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun LudoArenaContent(
    boardState: LudoBoardUiState,
    game: LudoGameState,
    mySeat: Int?,
    isMyRollPhase: Boolean,
    isMyMovePhase: Boolean,
    validTokenIndices: List<Int>,
    isMatchFinished: Boolean,
    isAdmin: Boolean,
    adminSettings: AdminSettings,
    isFullSandbox: Boolean,
    reactionBubbles: Map<Int, LudoReactionBubble>,
    isNoirDark: Boolean,
    maxHudWidth: Dp,
    onToggleAdminDock: () -> Unit,
    onRollDice: () -> Unit,
    onDirectRollDice: (Int) -> Unit,
    onTokenTapped: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val showAdminDot = isAdmin && adminSettings.masterEnabled && !isMatchFinished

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

        // 1. Top Corner Player HUD Row: Seat 0 (Red, left) & Seat 1 (Green, right)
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
                seat = LudoSeat.RED,
                player = boardState.playerBySeat(0),
                isActiveTurn = game.turnSeat == 0 && !isMatchFinished,
                isMe = mySeat == 0,
                canRoll = isMyRollPhase && mySeat == 0,
                diceValue = if (boardState.isDiceRollingOptimistic && game.turnSeat == 0) {
                    boardState.optimisticDiceFace
                } else if (game.turnSeat == 0) {
                    game.diceValue
                } else {
                    0
                },
                isRolling = boardState.isDiceRollingOptimistic && game.turnSeat == 0,
                timerFraction = boardState.turnRemainingFraction,
                timerSeconds = boardState.turnRemainingSeconds,
                finishRank = game.finishOrder.indexOf(0).takeIf { it >= 0 }?.plus(1),
                reactionBubble = reactionBubbles[0],
                alignEnd = false,
                showAdminTrigger = showAdminDot && mySeat == 0,
                onToggleAdminDock = onToggleAdminDock,
                onRollDice = onRollDice,
                modifier = Modifier.weight(1f)
            )

            PlayerCornerHudCard(
                seat = LudoSeat.GREEN,
                player = boardState.playerBySeat(1),
                isActiveTurn = game.turnSeat == 1 && !isMatchFinished,
                isMe = mySeat == 1,
                canRoll = isMyRollPhase && mySeat == 1,
                diceValue = if (boardState.isDiceRollingOptimistic && game.turnSeat == 1) {
                    boardState.optimisticDiceFace
                } else if (game.turnSeat == 1) {
                    game.diceValue
                } else {
                    0
                },
                isRolling = boardState.isDiceRollingOptimistic && game.turnSeat == 1,
                timerFraction = boardState.turnRemainingFraction,
                timerSeconds = boardState.turnRemainingSeconds,
                finishRank = game.finishOrder.indexOf(1).takeIf { it >= 0 }?.plus(1),
                reactionBubble = reactionBubbles[1],
                alignEnd = true,
                showAdminTrigger = showAdminDot && mySeat == 1,
                onToggleAdminDock = onToggleAdminDock,
                onRollDice = onRollDice,
                modifier = Modifier.weight(1f)
            )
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
                isMyMovePhase = isMyMovePhase,
                validTokenIndices = validTokenIndices,
                onTokenTapped = onTokenTapped,
                modifier = Modifier.size(boardSize)
            )

            // Floating subtle action banner ("3x Sixes! Turn Passed", "No moves", "Captured!")
            androidx.compose.animation.AnimatedVisibility(
                visible = boardState.bannerMessage != null,
                enter = fadeIn() + scaleIn(initialScale = 0.85f),
                exit = fadeOut() + scaleOut(targetScale = 0.85f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isNoirDark) Color(0xEB15151E) else Color(0xEB14141A),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    shadowElevation = 6.dp
                ) {
                    Text(
                        text = boardState.bannerMessage.orEmpty(),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                    )
                }
            }
        }

        // 3. Bottom Corner Player HUD Row: Seat 3 (Blue, left) & Seat 2 (Yellow, right)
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
                seat = LudoSeat.BLUE,
                player = boardState.playerBySeat(3),
                isActiveTurn = game.turnSeat == 3 && !isMatchFinished,
                isMe = mySeat == 3,
                canRoll = isMyRollPhase && mySeat == 3,
                diceValue = if (boardState.isDiceRollingOptimistic && game.turnSeat == 3) {
                    boardState.optimisticDiceFace
                } else if (game.turnSeat == 3) {
                    game.diceValue
                } else {
                    0
                },
                isRolling = boardState.isDiceRollingOptimistic && game.turnSeat == 3,
                timerFraction = boardState.turnRemainingFraction,
                timerSeconds = boardState.turnRemainingSeconds,
                finishRank = game.finishOrder.indexOf(3).takeIf { it >= 0 }?.plus(1),
                reactionBubble = reactionBubbles[3],
                alignEnd = false,
                showAdminTrigger = showAdminDot && mySeat == 3,
                onToggleAdminDock = onToggleAdminDock,
                onRollDice = onRollDice,
                modifier = Modifier.weight(1f)
            )

            PlayerCornerHudCard(
                seat = LudoSeat.YELLOW,
                player = boardState.playerBySeat(2),
                isActiveTurn = game.turnSeat == 2 && !isMatchFinished,
                isMe = mySeat == 2,
                canRoll = isMyRollPhase && mySeat == 2,
                diceValue = if (boardState.isDiceRollingOptimistic && game.turnSeat == 2) {
                    boardState.optimisticDiceFace
                } else if (game.turnSeat == 2) {
                    game.diceValue
                } else {
                    0
                },
                isRolling = boardState.isDiceRollingOptimistic && game.turnSeat == 2,
                timerFraction = boardState.turnRemainingFraction,
                timerSeconds = boardState.turnRemainingSeconds,
                finishRank = game.finishOrder.indexOf(2).takeIf { it >= 0 }?.plus(1),
                reactionBubble = reactionBubbles[2],
                alignEnd = true,
                showAdminTrigger = showAdminDot && mySeat == 2,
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
    player: LudoPlayer?,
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
        Spacer(modifier = modifier.height(58.dp))
        return
    }

    Box(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (isActiveTurn) {
                seat.color.copy(alpha = 0.16f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
            border = BorderStroke(
                width = if (isActiveTurn) 1.8.dp else 1.dp,
                color = if (isActiveTurn) seat.color else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp, max = 68.dp)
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
                        isMe = isMe,
                        isActiveTurn = isActiveTurn,
                        timerSeconds = timerSeconds,
                        finishRank = finishRank,
                        alignEnd = true,
                        modifier = Modifier.weight(1f)
                    )
                    PlayerAvatarWithTimerRing(
                        player = player,
                        seat = seat,
                        isActiveTurn = isActiveTurn,
                        timerFraction = timerFraction
                    )
                } else {
                    PlayerAvatarWithTimerRing(
                        player = player,
                        seat = seat,
                        isActiveTurn = isActiveTurn,
                        timerFraction = timerFraction
                    )
                    PlayerHudMetaText(
                        player = player,
                        seat = seat,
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
    seat: LudoSeat,
    isActiveTurn: Boolean,
    timerFraction: Float
) {
    val smoothSweep by animateFloatAsState(
        targetValue = if (isActiveTurn) timerFraction.coerceIn(0f, 1f) * 360f else 0f,
        animationSpec = tween(durationMillis = 220, easing = LinearEasing),
        label = "turn_timer_ring"
    )
    Box(
        modifier = Modifier.size(42.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = seat.color.copy(alpha = 0.22f),
                style = Stroke(width = 2.6.dp.toPx())
            )
            if (isActiveTurn) {
                val ringColor = if (timerFraction < 0.28f) Color(0xFFFF3B5C) else seat.color
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = smoothSweep,
                    useCenter = false,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }
        UserAvatar(
            name = player.displayName.ifBlank { player.username },
            photoUrl = player.photoUrl,
            size = 36.dp
        )
        // Live online indicator dot
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(10.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.background)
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
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = player.handle,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            when {
                finishRank != null -> {
                    val medal = when (finishRank) {
                        1 -> "🥇 1st"
                        2 -> "🥈 2nd"
                        3 -> "🥉 3rd"
                        else -> "#$finishRank"
                    }
                    Text(
                        text = medal,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = LudoSeat.YELLOW.color,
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
                        text = if (isMe) "${timerSeconds}s • You" else "${timerSeconds}s • ${seat.label}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = seat.color,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                else -> {
                    Text(
                        text = when {
                            !player.online -> "Offline"
                            isMe -> "You • ${seat.label}"
                            else -> seat.label
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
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
    val haptics = LocalHapticFeedback.current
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
    val tumbleAngle by animateFloatAsState(
        targetValue = if (isRolling) 360f else 0f,
        animationSpec = if (isRolling) tween(220, easing = LinearEasing) else spring(),
        label = "dice_tumble"
    )

    val face = diceValue.coerceIn(1, 6)
    val showQuestion = diceValue == 0 && !isRolling

    Box(
        modifier = Modifier
            .size(48.dp)
            .scale(if (canRoll) readyScale else 1f)
            .rotate(tumbleAngle)
            .clip(RoundedCornerShape(13.dp))
            .clickable(enabled = canRoll) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onRoll()
            }
            .testTag("ludo_dice_button_${seat.index}"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(44.dp)) {
            val w = size.width
            val h = size.height
            // 3D-style elevated die body
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = if (canRoll) {
                        listOf(Color.White, Color(0xFFF0EFEA))
                    } else {
                        listOf(Color(0xFFF6F6F8), Color(0xFFDDE0E8))
                    }
                ),
                size = Size(w, h),
                cornerRadius = CornerRadius(w * 0.24f, w * 0.24f)
            )
            drawRoundRect(
                color = if (canRoll) seat.color else Color(0xFF8B8D9C),
                size = Size(w, h),
                cornerRadius = CornerRadius(w * 0.24f, w * 0.24f),
                style = Stroke(width = if (canRoll) 3.dp.toPx() else 1.8.dp.toPx())
            )

            val pipColor = if (face == 6 && !showQuestion) LudoSeat.RED.color else Color(0xFF14141A)
            val pipR = w * 0.088f
            val l = w * 0.27f
            val c = w * 0.50f
            val r = w * 0.73f

            val pips = if (showQuestion) {
                // Draw subtle 5-pip invite pattern when ready to roll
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
private fun LudoPodiumOverlay(
    boardState: LudoBoardUiState,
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .testTag("ludo_podium_overlay"),
        contentAlignment = Alignment.Center
    ) {
        // Lightweight GPU confetti celebration burst
        Canvas(modifier = Modifier.fillMaxSize()) {
            val colors = listOf(
                LudoSeat.RED.color,
                LudoSeat.GREEN.color,
                LudoSeat.YELLOW.color,
                LudoSeat.BLUE.color,
                Color(0xFF9B5DE5)
            )
            for (i in 0 until 36) {
                val seed = i * 37.3f
                val x = ((sin(seed) * 0.5f + 0.5f) * size.width) + cos(confettiPhase * 6.28f + i) * 18f
                val y = ((confettiPhase + (i % 12) / 12f) % 1f) * size.height
                drawCircle(
                    color = colors[i % colors.size].copy(alpha = 0.85f),
                    radius = (4f + (i % 5) * 1.6f),
                    center = Offset(x, y)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.EmojiEvents,
                    contentDescription = null,
                    tint = LudoSeat.YELLOW.color,
                    modifier = Modifier.size(48.dp)
                )
                Text(
                    text = stringResource(R.string.ludo_match_complete_title),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                val rankings = boardState.game.finishOrder.ifEmpty { boardState.activeSeats }
                rankings.forEachIndexed { idx, seatIdx ->
                    val seat = LudoSeat.fromIndex(seatIdx)
                    val player = boardState.playerBySeat(seatIdx)
                    val homeCount = boardState.game.tokensForSeat(seatIdx).count { it == LudoEngine.HOME_STEP }
                    val rankLabel = when (idx) {
                        0 -> "🥇 1st"
                        1 -> "🥈 2nd"
                        2 -> "🥉 3rd"
                        else -> "#${idx + 1}"
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (idx == 0) seat.color.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, seat.color.copy(alpha = if (idx == 0) 0.9f else 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = rankLabel,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(seat.color)
                            )
                            Text(
                                text = player?.displayName?.ifBlank { player.handle } ?: seat.label,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$homeCount/4 Home",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                GradientActionButton(
                    text = stringResource(R.string.ludo_rematch_cta),
                    icon = Icons.Rounded.Replay,
                    onClick = onRematch,
                    modifier = Modifier.testTag("ludo_rematch_button")
                )

                OutlinedButton(
                    onClick = onExit,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("ludo_podium_exit_button")
                ) {
                    Text(stringResource(R.string.ludo_exit_cta))
                }
            }
        }
    }
}
