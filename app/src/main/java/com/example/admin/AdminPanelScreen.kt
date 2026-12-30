package com.example.admin

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ActivityLogEntry
import com.example.data.ActivityLogger
import com.example.data.ChatRoom
import com.example.data.FirebaseProvider
import com.example.data.UserIdAuthService
import com.example.data.UserProfile
import com.example.ludo.LudoDiceEngineConfig
import com.example.ludo.LudoDiceEngineMode
import com.example.ui.components.MorganPillButton
import com.example.ui.components.MorganTonalTextField
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganCard
import com.example.ui.theme.MorganFilterChip
import com.example.ui.theme.MorganHeaderIconButton
import com.example.ui.theme.MorganRadii
import com.example.ui.theme.MorganSpacing
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.SlidingFilterPillBar
import com.example.ui.theme.SlidingFilterPillItem
import com.google.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.launch
import java.io.File

private enum class PinGateMode {
    NONE,
    UNLOCK,
    FIRST_SETUP,
    CHANGE_PIN
}

private enum class AdminSectionTab {
    USERS,
    CHATS,
    GAMES,
    LOGS,
    CONTROLS
}

@Composable
fun AdminPanelScreen(
    updates: com.example.data.UpdateManager,
    uid: String,
    adminHandle: String,
    settings: AdminSettings,
    onlineUserIds: Set<String> = emptySet(),
    onClose: () -> Unit,
    onToggleMaster: (Boolean) -> Unit,
    onToggleManualDice: (Boolean) -> Unit,
    onToggleAutoLucky: (Boolean) -> Unit,
    onToggleNoTripleSix: (Boolean) -> Unit,
    onToggleTokenShield: (Boolean) -> Unit,
    onToggleOpponentControl: (Boolean) -> Unit,
    onSavePin: (String) -> Unit,
    onClearPin: () -> Unit,
    onPlayNormalReset: () -> Unit,
    onMessageUser: (UserProfile) -> Unit = {},
    onUserWorldVisibilityChanged: (uid: String, hidden: Boolean) -> Unit = { _, _ -> },
    onLaunchLocalLudoTester: () -> Unit = {},
    onShowSnackbar: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val inspectorRepo = remember(context) {
        runCatching { AdminInspectorRepository(context) }.getOrNull()
    }

    // Optional PIN lock: only prompt if the Super Admin explicitly configured a 4-digit PIN
    var gateMode by remember(uid) {
        mutableStateOf(
            if (settings.hasPinConfigured) PinGateMode.UNLOCK else PinGateMode.NONE
        )
    }
    var selectedTab by remember { mutableStateOf(AdminSectionTab.USERS) }

    // Sub-screen full inspectors
    var inspectingChatRoom by remember { mutableStateOf<ChatRoom?>(null) }
    var inspectingLudoRoomCode by remember { mutableStateOf<String?>(null) }
    var showNotificationStudio by remember { mutableStateOf(false) }

    // Global manual refresh trigger for all live listeners
    var refreshNonce by remember { mutableIntStateOf(0) }

    // Tab 1: Users Data state (seeded immediately from RAM OfflineSnapshotStore/AppPreloader so Frame 0 has zero spinner)
    var adminUsers by remember {
        mutableStateOf(com.example.data.AppPreloader.usersById.value.values.toList())
    }
    var usersCursor by remember { mutableStateOf<DocumentSnapshot?>(null) }
    var usersHasMore by remember { mutableStateOf(false) }
    var isLoadingUsers by remember { mutableStateOf(false) }
    var usersError by remember { mutableStateOf<String?>(null) }
    var userSearchQuery by remember { mutableStateOf("") }
    var inspectingUser by remember { mutableStateOf<UserProfile?>(null) }
    var inspectionBundle by remember { mutableStateOf<AdminUserInspection?>(null) }
    var isLoadingInspection by remember { mutableStateOf(false) }
    var togglingWorldUid by remember { mutableStateOf<String?>(null) }

    // Tab 2: All Chats Inspector state (seeded from RAM snapshot)
    var allChats by remember {
        mutableStateOf(com.example.data.AppPreloader.cachedChats.value)
    }
    var chatsCursor by remember { mutableStateOf<DocumentSnapshot?>(null) }
    var chatsHasMore by remember { mutableStateOf(true) }
    var isLoadingChats by remember { mutableStateOf(false) }
    var chatsError by remember { mutableStateOf<String?>(null) }
    var chatSearchQuery by remember { mutableStateOf("") }
    var chatTypeFilter by remember { mutableStateOf("ALL") }
    var chatUserFilterUid by remember { mutableStateOf<String?>(null) }
    var chatUserFilterLabel by remember { mutableStateOf<String?>(null) }

    // Tab 3: All Ludo Games Inspector state (live RTDB stream + global Dice Engine config)
    var ludoRooms by remember { mutableStateOf<List<AdminLudoRoomSummary>>(emptyList()) }
    var isLoadingRooms by remember { mutableStateOf(false) }
    var roomsError by remember { mutableStateOf<String?>(null) }
    var forcingCloseRoomCode by remember { mutableStateOf<String?>(null) }
    var diceEngineConfig by remember { mutableStateOf(LudoDiceEngineConfig()) }
    var isSavingDiceEngine by remember { mutableStateOf(false) }
    var diceEngineError by remember { mutableStateOf<String?>(null) }
    var snakesRooms by remember { mutableStateOf<List<com.example.snakes.SnakesRoom>>(emptyList()) }
    var snakesRoomsError by remember { mutableStateOf<String?>(null) }
    var forcingCloseSnakesCode by remember { mutableStateOf<String?>(null) }
    var snakesDiceEngineConfig by remember { mutableStateOf(com.example.snakes.SnakesDiceEngineConfig()) }
    var isSavingSnakesDiceEngine by remember { mutableStateOf(false) }
    var snakesDiceEngineError by remember { mutableStateOf<String?>(null) }
    var chessRooms by remember { mutableStateOf<List<com.example.chess.ChessRoom>>(emptyList()) }
    var chessRoomsError by remember { mutableStateOf<String?>(null) }
    var forcingCloseChessCode by remember { mutableStateOf<String?>(null) }
    var dotsRooms by remember { mutableStateOf<List<com.example.dots.DotsRoom>>(emptyList()) }
    var dotsRoomsError by remember { mutableStateOf<String?>(null) }
    var forcingCloseDotsCode by remember { mutableStateOf<String?>(null) }

    // Tab 4: Live Logs state (real-time zero-index Firestore stream)
    var logs by remember { mutableStateOf<List<ActivityLogEntry>>(emptyList()) }
    var logsCursor by remember { mutableStateOf<DocumentSnapshot?>(null) }
    var logsHasMore by remember { mutableStateOf(false) }
    var isLoadingLogs by remember { mutableStateOf(false) }
    var logsError by remember { mutableStateOf<String?>(null) }
    var logCategoryFilter by remember { mutableStateOf("ALL") }
    var logSearchQuery by remember { mutableStateOf("") }
    var expandedLogId by remember { mutableStateOf<String?>(null) }


    fun forceCloseLudoRoom(roomCode: String) {
        val repo = inspectorRepo ?: return
        if (forcingCloseRoomCode != null) return
        scope.launch {
            forcingCloseRoomCode = roomCode
            repo.forceCloseLudoRoom(roomCode)
                .onSuccess {
                    onShowSnackbar("Room $roomCode force-closed & removed.")
                }
                .onFailure { err ->
                    roomsError = "RTDB ludoRooms/$roomCode delete failed: ${err.javaClass.simpleName}: ${err.message}"
                    onShowSnackbar(err.localizedMessage ?: "Couldn't close room $roomCode.")
                }
            forcingCloseRoomCode = null
        }
    }

    fun updateDiceEngineConfig(enabled: Boolean, mode: LudoDiceEngineMode) {
        val repo = inspectorRepo ?: return
        if (isSavingDiceEngine) return
        val prev = diceEngineConfig
        val actorLabel = adminHandle.ifBlank { "@${SuperAdminIdentity.SUPER_ADMIN_USERNAME}" }
        diceEngineConfig = LudoDiceEngineConfig(
            enabled = enabled,
            engineMode = mode,
            updatedAt = System.currentTimeMillis(),
            updatedBy = actorLabel
        )
        diceEngineError = null
        scope.launch {
            isSavingDiceEngine = true
            repo.updateLudoDiceEngineConfig(
                enabled = enabled,
                engineMode = mode,
                updatedBy = actorLabel
            ).onSuccess {
                onShowSnackbar(
                    if (enabled) "Dice Engine: ${mode.label} active"
                    else "Dice Engine restored to Current Engine"
                )
            }.onFailure { err ->
                diceEngineConfig = prev
                diceEngineError = "RTDB adminOverrides/ludoDiceEngine write failed: ${err.javaClass.simpleName}: ${err.message}"
                onShowSnackbar(err.localizedMessage ?: "Couldn't update Dice Engine.")
            }
            isSavingDiceEngine = false
        }
    }

    fun updateSnakesDiceEngineConfig(enabled: Boolean) {
        val repo = inspectorRepo ?: return
        if (isSavingSnakesDiceEngine) return
        val prev = snakesDiceEngineConfig
        val actorLabel = adminHandle.ifBlank { "@${SuperAdminIdentity.SUPER_ADMIN_USERNAME}" }
        snakesDiceEngineConfig = com.example.snakes.SnakesDiceEngineConfig(
            enabled = enabled,
            engineMode = com.example.snakes.SnakesLaddersDiceEngine.MODE_DYNAMIC_PACING,
            updatedAt = System.currentTimeMillis(),
            updatedBy = actorLabel
        )
        snakesDiceEngineError = null
        scope.launch {
            isSavingSnakesDiceEngine = true
            repo.updateSnakesDiceEngineConfig(enabled = enabled, updatedBy = actorLabel)
                .onSuccess {
                    onShowSnackbar(
                        if (enabled) "Snakes Dice Engine: Dynamic Pacing active"
                        else "Snakes Dice Engine: Fair Shuffle Deck (OFF)"
                    )
                }.onFailure { err ->
                    snakesDiceEngineConfig = prev
                    snakesDiceEngineError = "RTDB adminOverrides/snakesDiceEngine write failed: ${err.javaClass.simpleName}: ${err.message}"
                    onShowSnackbar(err.localizedMessage ?: "Couldn't update Snakes Dice Engine.")
                }
            isSavingSnakesDiceEngine = false
        }
    }

    fun forceCloseSnakesRoom(roomCode: String) {
        val repo = inspectorRepo ?: return
        if (forcingCloseSnakesCode != null) return
        scope.launch {
            forcingCloseSnakesCode = roomCode
            repo.forceCloseSnakesRoom(roomCode)
                .onSuccess {
                    onShowSnackbar("Snakes room #$roomCode force-closed & deleted.")
                }
                .onFailure { err ->
                    snakesRoomsError = "RTDB snakesRooms/$roomCode delete failed: ${err.javaClass.simpleName}: ${err.message}"
                    onShowSnackbar(err.localizedMessage ?: "Couldn't close Snakes room #$roomCode.")
                }
            forcingCloseSnakesCode = null
        }
    }

    fun forceCloseChessRoom(roomCode: String) {
        val repo = inspectorRepo ?: return
        if (forcingCloseChessCode != null) return
        scope.launch {
            forcingCloseChessCode = roomCode
            repo.forceCloseChessRoom(roomCode)
                .onSuccess {
                    onShowSnackbar("Chess room #$roomCode force-closed & deleted.")
                }
                .onFailure { err ->
                    chessRoomsError = "RTDB chessRooms/$roomCode delete failed: ${err.javaClass.simpleName}: ${err.message}"
                    onShowSnackbar(err.localizedMessage ?: "Couldn't close Chess room #$roomCode.")
                }
            forcingCloseChessCode = null
        }
    }

    fun forceCloseDotsRoom(roomCode: String) {
        val repo = inspectorRepo ?: return
        if (forcingCloseDotsCode != null) return
        scope.launch {
            forcingCloseDotsCode = roomCode
            repo.forceCloseDotsRoom(roomCode)
                .onSuccess {
                    onShowSnackbar("Dots & Boxes room #$roomCode force-closed & deleted.")
                }
                .onFailure { err ->
                    dotsRoomsError = "RTDB dotsRooms/$roomCode delete failed: ${err.javaClass.simpleName}: ${err.message}"
                    onShowSnackbar(err.localizedMessage ?: "Couldn't close Dots room #$roomCode.")
                }
            forcingCloseDotsCode = null
        }
    }

    fun loadUsers(reset: Boolean) {
        if (reset) {
            refreshNonce++
            return
        }
        val repo = inspectorRepo ?: return
        if (isLoadingUsers) return
        scope.launch {
            isLoadingUsers = true
            usersError = null
            val cursor = usersCursor
            repo.fetchAllUsersPage(pageSize = 60L, startAfter = cursor)
                .onSuccess { page ->
                    usersCursor = page.lastVisible
                    usersHasMore = page.hasMore
                    val existing = adminUsers.map { it.uid }.toSet()
                    adminUsers = adminUsers + page.users.filter { it.uid !in existing }
                }
                .onFailure { err ->
                    usersError = err.localizedMessage ?: "Couldn't load users list."
                }
            isLoadingUsers = false
        }
    }

    fun toggleUserHiddenFromWorld(target: UserProfile) {
        val repo = inspectorRepo ?: return
        if (togglingWorldUid != null) return
        val nextHidden = !target.hiddenFromWorld
        scope.launch {
            togglingWorldUid = target.uid
            repo.setUserHiddenFromWorld(target.uid, nextHidden, target.username)
                .onSuccess {
                    adminUsers = adminUsers.map { u ->
                        if (u.uid == target.uid) u.copy(hiddenFromWorld = nextHidden) else u
                    }
                    if (inspectingUser?.uid == target.uid) {
                        inspectingUser = inspectingUser?.copy(hiddenFromWorld = nextHidden)
                    }
                    inspectionBundle?.let { bundle ->
                        if (bundle.profile.uid == target.uid) {
                            inspectionBundle = bundle.copy(
                                profile = bundle.profile.copy(hiddenFromWorld = nextHidden)
                            )
                        }
                    }
                    onUserWorldVisibilityChanged(target.uid, nextHidden)
                    onShowSnackbar(
                        if (nextHidden) "${target.handleLabel} removed from World directory."
                        else "${target.handleLabel} restored to World directory."
                    )
                }
                .onFailure { err ->
                    onShowSnackbar(err.localizedMessage ?: "Couldn't update World visibility.")
                }
            togglingWorldUid = null
        }
    }

    var deletingUserUid by remember { mutableStateOf<String?>(null) }

    fun deleteUserCompletely(target: UserProfile) {
        val repo = inspectorRepo ?: return
        if (deletingUserUid != null) return
        scope.launch {
            deletingUserUid = target.uid
            repo.deleteUserCompletely(context, target)
                .onSuccess {
                    adminUsers = adminUsers.filterNot { it.uid == target.uid }
                    if (inspectingUser?.uid == target.uid) {
                        inspectingUser = null
                        inspectionBundle = null
                    }
                    onUserWorldVisibilityChanged(target.uid, true)
                    onShowSnackbar("${target.handleLabel} permanently deleted.")
                }
                .onFailure { err ->
                    onShowSnackbar(err.localizedMessage ?: "Couldn't delete user.")
                }
            deletingUserUid = null
        }
    }

    fun loadAllChats(reset: Boolean) {
        val repo = inspectorRepo ?: return
        if (isLoadingChats) return
        scope.launch {
            isLoadingChats = true
            chatsError = null
            val filterUid = chatUserFilterUid
            if (!filterUid.isNullOrBlank()) {
                repo.fetchUserChats(filterUid)
                    .onSuccess { list ->
                        allChats = list
                        chatsCursor = null
                        chatsHasMore = false
                    }
                    .onFailure { err ->
                        chatsError = err.localizedMessage ?: "Couldn't load user's chats."
                    }
            } else {
                val cursor = if (reset) null else chatsCursor
                repo.fetchAllChatsPage(pageSize = 30L, startAfter = cursor)
                    .onSuccess { page ->
                        chatsCursor = page.lastVisible
                        chatsHasMore = page.hasMore
                        allChats = if (reset) page.chats else {
                            val existing = allChats.map { it.id }.toSet()
                            allChats + page.chats.filter { it.id !in existing }
                        }
                    }
                    .onFailure { err ->
                        chatsError = err.localizedMessage ?: "Couldn't load global chats."
                    }
            }
            isLoadingChats = false
        }
    }

    fun loadLogs(reset: Boolean) {
        if (reset) {
            refreshNonce++
            return
        }
        val repo = inspectorRepo ?: return
        if (isLoadingLogs) return
        scope.launch {
            isLoadingLogs = true
            logsError = null
            val cursor = logsCursor
            repo.fetchAppLogsPage(pageSize = 250L, startAfter = cursor)
                .onSuccess { page ->
                    logsCursor = page.lastVisible
                    logsHasMore = page.hasMore
                    val existing = logs.map { it.logId }.toSet()
                    logs = (logs + page.logs.filter { it.logId !in existing })
                        .sortedByDescending { it.effectiveTimeMs }
                }
                .onFailure { err ->
                    logsError = err.localizedMessage ?: "Couldn't load activity logs."
                }
            isLoadingLogs = false
        }
    }

    fun openUserInspection(user: UserProfile) {
        val repo = inspectorRepo ?: return
        inspectingUser = user
        inspectionBundle = null
        isLoadingInspection = true
        scope.launch {
            repo.fetchUserInspectionBundle(user)
                .onSuccess { bundle -> inspectionBundle = bundle }
                .onFailure { err -> onShowSnackbar(err.localizedMessage ?: "Couldn't load user details") }
            isLoadingInspection = false
        }
    }

    // 1. Live Firestore stream of all users
    LaunchedEffect(gateMode, refreshNonce) {
        if (gateMode == PinGateMode.NONE && inspectorRepo != null) {
            isLoadingUsers = adminUsers.isEmpty()
            usersError = null
            inspectorRepo.observeAllUsers().collect { res ->
                isLoadingUsers = false
                res.onSuccess { list ->
                    adminUsers = list
                    usersError = null
                    usersHasMore = false
                }.onFailure { err ->
                    usersError = err.localizedMessage ?: err.message ?: "Firestore users listener failed."
                }
            }
        }
    }

    // 2. Live Firestore zero-index stream of appLogs (latest 250, sorted newest-first in Kotlin)
    LaunchedEffect(gateMode, refreshNonce) {
        if (gateMode == PinGateMode.NONE && inspectorRepo != null) {
            isLoadingLogs = logs.isEmpty()
            logsError = null
            inspectorRepo.observeAppLogs(limit = 250L).collect { res ->
                isLoadingLogs = false
                res.onSuccess { list ->
                    logs = list
                    logsError = null
                    logsHasMore = false
                }.onFailure { err ->
                    logsError = err.localizedMessage ?: err.message ?: "Firestore appLogs listener failed."
                }
            }
        }
    }

    // 3. Live RTDB stream of all Ludo rooms (always active when unlocked so live counts stay current)
    LaunchedEffect(gateMode, refreshNonce) {
        if (gateMode == PinGateMode.NONE && inspectorRepo != null) {
            isLoadingRooms = ludoRooms.isEmpty()
            roomsError = null
            inspectorRepo.observeAllLudoRooms().collect { res ->
                isLoadingRooms = false
                res.onSuccess { list ->
                    ludoRooms = list
                    roomsError = null
                }.onFailure { err ->
                    roomsError = err.localizedMessage ?: err.message ?: "RTDB ludoRooms listener failed."
                }
            }
        }
    }

    // 3b. Live RTDB stream of global Ludo Dice Engine switch (adminOverrides/ludoDiceEngine)
    LaunchedEffect(gateMode, refreshNonce) {
        if (gateMode == PinGateMode.NONE && inspectorRepo != null) {
            inspectorRepo.observeLudoDiceEngineConfig().collect { res ->
                res.onSuccess { cfg ->
                    diceEngineConfig = cfg
                    diceEngineError = null
                }.onFailure { err ->
                    diceEngineError = err.localizedMessage ?: err.message ?: "RTDB adminOverrides/ludoDiceEngine listener failed."
                }
            }
        }
    }

    // 3c. Live RTDB stream of Snakes & Ladders Dice Engine switch + Snakes rooms
    LaunchedEffect(gateMode, refreshNonce) {
        if (gateMode == PinGateMode.NONE && inspectorRepo != null) {
            inspectorRepo.observeSnakesDiceEngineConfig().collect { res ->
                res.onSuccess { cfg ->
                    snakesDiceEngineConfig = cfg
                    snakesDiceEngineError = null
                }.onFailure { err ->
                    snakesDiceEngineError = err.localizedMessage ?: err.message ?: "RTDB adminOverrides/snakesDiceEngine listener failed."
                }
            }
        }
    }
    LaunchedEffect(gateMode, refreshNonce) {
        if (gateMode == PinGateMode.NONE && inspectorRepo != null) {
            inspectorRepo.observeAllSnakesRooms().collect { res ->
                res.onSuccess { list ->
                    snakesRooms = list
                    snakesRoomsError = null
                }.onFailure { err ->
                    snakesRoomsError = err.localizedMessage ?: err.message ?: "RTDB snakesRooms listener failed."
                }
            }
        }
    }
    LaunchedEffect(gateMode, refreshNonce) {
        if (gateMode == PinGateMode.NONE && inspectorRepo != null) {
            inspectorRepo.observeAllChessRooms().collect { res ->
                res.onSuccess { list ->
                    chessRooms = list
                    chessRoomsError = null
                }.onFailure { err ->
                    chessRoomsError = err.localizedMessage ?: err.message ?: "RTDB chessRooms listener failed."
                }
            }
        }
    }
    LaunchedEffect(gateMode, refreshNonce) {
        if (gateMode == PinGateMode.NONE && inspectorRepo != null) {
            inspectorRepo.observeAllDotsRooms().collect { res ->
                res.onSuccess { list ->
                    dotsRooms = list
                    dotsRoomsError = null
                }.onFailure { err ->
                    dotsRoomsError = err.localizedMessage ?: err.message ?: "RTDB dotsRooms listener failed."
                }
            }
        }
    }

    // 4. Load Chats on unlock, filter change, or manual refresh
    LaunchedEffect(gateMode, chatUserFilterUid, refreshNonce) {
        if (gateMode == PinGateMode.NONE) {
            loadAllChats(reset = true)
        }
    }

    // Sub-screen overlays
    inspectingChatRoom?.let { targetChat ->
        if (inspectorRepo != null) {
            AdminChatInspectorScreen(
                chat = targetChat,
                inspectorRepo = inspectorRepo,
                adminUid = uid,
                onClose = { inspectingChatRoom = null },
                onShowSnackbar = onShowSnackbar,
                modifier = modifier
            )
            return
        }
    }

    inspectingLudoRoomCode?.let { code ->
        if (inspectorRepo != null) {
            AdminLudoInspectorScreen(
                roomCode = code,
                inspectorRepo = inspectorRepo,
                onClose = { inspectingLudoRoomCode = null },
                onShowSnackbar = onShowSnackbar,
                modifier = modifier
            )
            return
        }
    }

    if (showNotificationStudio) {
        AdminNotificationStudioScreen(
            adminUid = uid,
            adminHandle = adminHandle,
            onClose = { showNotificationStudio = false },
            onShowSnackbar = onShowSnackbar,
            modifier = modifier
        )
        return
    }

    val isOverlayActive = com.example.ui.LocalWarmOverlayActive.current
    BackHandler(enabled = isOverlayActive) {
        if (gateMode == PinGateMode.CHANGE_PIN) {
            gateMode = PinGateMode.NONE
        } else {
            onClose()
        }
    }

    val colors = MorganTheme.colors

    Surface(
        color = colors.canvas,
        modifier = modifier
            .fillMaxSize()
            .testTag("admin_panel_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Editorial Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MorganHeaderIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.close_desc),
                    onClick = {
                        if (gateMode == PinGateMode.CHANGE_PIN) {
                            gateMode = PinGateMode.NONE
                        } else {
                            onClose()
                        }
                    },
                    modifier = Modifier.testTag("admin_panel_back_button")
                )

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = colors.accentGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Super Admin",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Text(
                        text = "$adminHandle • Super Admin",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (gateMode == PinGateMode.NONE) {
                    MorganHeaderIconButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = "Refresh all admin data",
                        tint = colors.accentGold,
                        onClick = {
                            refreshNonce++
                            onShowSnackbar("Refreshing Super Admin streams…")
                        },
                        modifier = Modifier.testTag("admin_topbar_refresh_button")
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = if (settings.masterEnabled) {
                        colors.accentGold.copy(alpha = 0.18f)
                    } else {
                        colors.surfaceElevated
                    }
                ) {
                    Text(
                        text = if (settings.masterEnabled) "LUDO ON" else "NORMAL",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = if (settings.masterEnabled) colors.accentGold else colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (gateMode != PinGateMode.NONE) {
                AdminPinGateContent(
                    uid = uid,
                    mode = gateMode,
                    expectedHash = settings.pinHash,
                    onUnlocked = { gateMode = PinGateMode.NONE },
                    onSkipFirstSetup = { gateMode = PinGateMode.NONE },
                    onPinSaved = { rawPin ->
                        onSavePin(rawPin)
                        gateMode = PinGateMode.NONE
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            } else {
                AdminUpdateApprovalCard(updates)
                Surface(
                    onClick = { showNotificationStudio = true },
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.hairline),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = MorganSpacing.md, vertical = 4.dp)
                        .testTag("admin_open_notification_studio_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (colors.isDark) colors.surfaceElevated else Color(0xFF141416))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFD71921))
                                )
                                Text(
                                    text = "Notification Studio",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = DisplayFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "AI Broadcasts • IST Schedules • Auto-Pilot",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Open Notification Studio",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                val liveLudoCount = remember(ludoRooms) { ludoRooms.count { it.isLiveNow() } }
                val liveSnakesCount = remember(snakesRooms) {
                    snakesRooms.count {
                        it.meta.status == com.example.snakes.SnakesRoomStatus.WAITING ||
                            it.meta.status == com.example.snakes.SnakesRoomStatus.PLAYING
                    }
                }
                val liveChessCount = remember(chessRooms) {
                    chessRooms.count {
                        it.meta.status.equals(com.example.chess.ChessRoomStatus.WAITING.wire, ignoreCase = true) ||
                            it.meta.status.equals(com.example.chess.ChessRoomStatus.PLAYING.wire, ignoreCase = true)
                    }
                }
                val liveDotsCount = remember(dotsRooms) {
                    dotsRooms.count {
                        it.meta.status.equals(com.example.dots.DotsRoomStatus.WAITING.wire, ignoreCase = true) ||
                            it.meta.status.equals(com.example.dots.DotsRoomStatus.PLAYING.wire, ignoreCase = true)
                    }
                }
                val totalLiveGames = liveLudoCount + liveSnakesCount + liveChessCount + liveDotsCount
                val totalAllGames = ludoRooms.size + snakesRooms.size + chessRooms.size + dotsRooms.size
                val onlineCount = remember(adminUsers, onlineUserIds) {
                    adminUsers.count { it.uid in onlineUserIds }
                }

                // Quick-Jump Live Overview Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = MorganSpacing.md, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AdminOverviewKpiPill(
                        label = "Users",
                        value = "${adminUsers.size}",
                        meta = "$onlineCount on",
                        accent = colors.secondary,
                        selected = selectedTab == AdminSectionTab.USERS,
                        onClick = { selectedTab = AdminSectionTab.USERS },
                        modifier = Modifier.weight(1f).testTag("admin_kpi_users")
                    )
                    AdminOverviewKpiPill(
                        label = "Chats",
                        value = "${allChats.size}",
                        meta = "threads",
                        accent = colors.primary,
                        selected = selectedTab == AdminSectionTab.CHATS,
                        onClick = { selectedTab = AdminSectionTab.CHATS },
                        modifier = Modifier.weight(1f).testTag("admin_kpi_chats")
                    )
                    AdminOverviewKpiPill(
                        label = "Games",
                        value = "$totalLiveGames",
                        meta = "of $totalAllGames",
                        accent = colors.accentGold,
                        selected = selectedTab == AdminSectionTab.GAMES,
                        onClick = { selectedTab = AdminSectionTab.GAMES },
                        modifier = Modifier.weight(1f).testTag("admin_kpi_games")
                    )
                    AdminOverviewKpiPill(
                        label = "Logs",
                        value = "${logs.size}",
                        meta = "events",
                        accent = colors.textSecondary,
                        selected = selectedTab == AdminSectionTab.LOGS,
                        onClick = { selectedTab = AdminSectionTab.LOGS },
                        modifier = Modifier.weight(1f).testTag("admin_kpi_logs")
                    )
                }

                // 5-Tab Horizontal Scrollable Switcher with GentleDeckSpring sliding base
                val controlsLabel = stringResource(R.string.admin_tab_controls)
                val adminTabs = remember(adminUsers.size, allChats.size, totalLiveGames, totalAllGames, logs.size, controlsLabel) {
                    listOf(
                        SlidingFilterPillItem("users", "Users (${adminUsers.size})", testTag = "admin_tab_users"),
                        SlidingFilterPillItem("chats", "Chats (${allChats.size})", testTag = "admin_tab_chats"),
                        SlidingFilterPillItem("games", "Games ($totalLiveGames/$totalAllGames)", testTag = "admin_tab_games"),
                        SlidingFilterPillItem("logs", "Logs (${logs.size})", testTag = "admin_tab_logs"),
                        SlidingFilterPillItem("controls", controlsLabel, testTag = "admin_tab_controls")
                    )
                }
                SlidingFilterPillBar(
                    items = adminTabs,
                    selectedIndex = selectedTab.ordinal,
                    onSelect = { idx ->
                        selectedTab = AdminSectionTab.entries.getOrElse(idx) { AdminSectionTab.USERS }
                    },
                    contentPadding = PaddingValues(horizontal = MorganSpacing.md, vertical = 6.dp),
                    itemSpacing = MorganSpacing.xs,
                    modifier = Modifier.fillMaxWidth()
                )

                when (selectedTab) {
                    AdminSectionTab.USERS -> {
                        AdminUsersDataTab(
                            users = adminUsers,
                            onlineUserIds = onlineUserIds,
                            isLoading = isLoadingUsers,
                            hasMore = usersHasMore,
                            errorMessage = usersError,
                            searchQuery = userSearchQuery,
                            togglingWorldUid = togglingWorldUid,
                            deletingUserUid = deletingUserUid,
                            onSearchChange = { userSearchQuery = it },
                            onRefresh = { loadUsers(reset = true) },
                            onLoadMore = { loadUsers(reset = false) },
                            onInspectUser = { openUserInspection(it) },
                            onToggleHiddenFromWorld = { toggleUserHiddenFromWorld(it) },
                            onDeleteUser = { deleteUserCompletely(it) },
                            onSpectateUserChats = { selected ->
                                chatUserFilterUid = selected.uid
                                chatUserFilterLabel = selected.handleLabel
                                selectedTab = AdminSectionTab.CHATS
                            },
                            onCopyFeedback = onShowSnackbar,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                    }

                    AdminSectionTab.CHATS -> {
                        AdminAllChatsTab(
                            chats = allChats,
                            isLoading = isLoadingChats,
                            hasMore = chatsHasMore,
                            errorMessage = chatsError,
                            searchQuery = chatSearchQuery,
                            typeFilter = chatTypeFilter,
                            userFilterLabel = chatUserFilterLabel,
                            onSearchChange = { chatSearchQuery = it },
                            onSelectTypeFilter = { chatTypeFilter = it },
                            onClearUserFilter = {
                                chatUserFilterUid = null
                                chatUserFilterLabel = null
                            },
                            onRefresh = { loadAllChats(reset = true) },
                            onLoadMore = { loadAllChats(reset = false) },
                            onOpenChatInspector = { room -> inspectingChatRoom = room },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                    }

                    AdminSectionTab.GAMES -> {
                        AdminAllGamesTab(
                            rooms = ludoRooms,
                            isLoading = isLoadingRooms,
                            errorMessage = roomsError,
                            forcingCloseRoomCode = forcingCloseRoomCode,
                            diceEngineConfig = diceEngineConfig,
                            isSavingDiceEngine = isSavingDiceEngine,
                            diceEngineError = diceEngineError,
                            onToggleDiceEngine = { enabled ->
                                updateDiceEngineConfig(enabled, diceEngineConfig.engineMode)
                            },
                            onSelectDiceEngineMode = { mode ->
                                updateDiceEngineConfig(true, mode)
                            },
                            onOpenRoomInspector = { code -> inspectingLudoRoomCode = code },
                            onForceCloseRoom = { code -> forceCloseLudoRoom(code) },
                            snakesRooms = snakesRooms,
                            snakesRoomsError = snakesRoomsError,
                            forcingCloseSnakesRoomCode = forcingCloseSnakesCode,
                            snakesDiceEngineConfig = snakesDiceEngineConfig,
                            isSavingSnakesDiceEngine = isSavingSnakesDiceEngine,
                            snakesDiceEngineError = snakesDiceEngineError,
                            onToggleSnakesDiceEngine = { enabled -> updateSnakesDiceEngineConfig(enabled) },
                            onForceCloseSnakesRoom = { code -> forceCloseSnakesRoom(code) },
                            chessRooms = chessRooms,
                            chessRoomsError = chessRoomsError,
                            forcingCloseChessRoomCode = forcingCloseChessCode,
                            onForceCloseChessRoom = { code -> forceCloseChessRoom(code) },
                            dotsRooms = dotsRooms,
                            dotsRoomsError = dotsRoomsError,
                            forcingCloseDotsRoomCode = forcingCloseDotsCode,
                            onForceCloseDotsRoom = { code -> forceCloseDotsRoom(code) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                    }

                    AdminSectionTab.LOGS -> {
                        AdminLiveLogsTab(
                            logs = logs,
                            isLoading = isLoadingLogs,
                            hasMore = logsHasMore,
                            errorMessage = logsError,
                            categoryFilter = logCategoryFilter,
                            searchQuery = logSearchQuery,
                            expandedLogId = expandedLogId,
                            onSelectCategory = { logCategoryFilter = it },
                            onSearchChange = { logSearchQuery = it },
                            onToggleExpand = { id -> expandedLogId = if (expandedLogId == id) null else id },
                            onRefresh = { loadLogs(reset = true) },
                            onLoadMore = { loadLogs(reset = false) },
                            onExportJson = { filteredLogs ->
                                val json = ActivityLogger.exportLogsToJson(filteredLogs)
                                exportAdminJson(context, json, onShowSnackbar)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                    }

                    AdminSectionTab.CONTROLS -> {
                        AdminControlsAndSecurityTab(
                            uid = uid,
                            adminHandle = adminHandle,
                            settings = settings,
                            onToggleMaster = onToggleMaster,
                            onToggleManualDice = onToggleManualDice,
                            onToggleAutoLucky = onToggleAutoLucky,
                            onToggleNoTripleSix = onToggleNoTripleSix,
                            onToggleTokenShield = onToggleTokenShield,
                            onToggleOpponentControl = onToggleOpponentControl,
                            onOpenPinSetup = { gateMode = PinGateMode.CHANGE_PIN },
                            onClearPin = onClearPin,
                            onPlayNormalReset = onPlayNormalReset,
                            onLaunchLocalLudoTester = onLaunchLocalLudoTester,
                            onShowSnackbar = onShowSnackbar,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    inspectingUser?.let { target ->
        AdminUserInspectionSheet(
            user = target,
            isOnline = target.uid in onlineUserIds,
            bundle = inspectionBundle,
            isLoading = isLoadingInspection,
            isTogglingWorldVisibility = togglingWorldUid == target.uid,
            isDeletingUser = deletingUserUid == target.uid,
            onToggleHiddenFromWorld = { selected -> toggleUserHiddenFromWorld(selected) },
            onDeleteUser = { selected -> deleteUserCompletely(selected) },
            onCopyFeedback = onShowSnackbar,
            onMessageUser = { selected ->
                inspectingUser = null
                inspectionBundle = null
                onMessageUser(selected)
            },
            onViewUserChats = { selected ->
                inspectingUser = null
                inspectionBundle = null
                chatUserFilterUid = selected.uid
                chatUserFilterLabel = selected.handleLabel
                selectedTab = AdminSectionTab.CHATS
            },
            onViewUserLogs = { selected ->
                inspectingUser = null
                inspectionBundle = null
                logSearchQuery = selected.username.ifBlank { selected.uid }
                logCategoryFilter = "ALL"
                selectedTab = AdminSectionTab.LOGS
            },
            onDismiss = {
                inspectingUser = null
                inspectionBundle = null
            }
        )
    }
}

private fun exportAdminJson(
    context: Context,
    json: String,
    onFeedback: (String) -> Unit
) {
    runCatching {
        val file = File(context.cacheDir, "morgan_logs_${System.currentTimeMillis()}.json")
        file.writeText(json)
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("Morgan Activity Logs JSON", json))

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_SUBJECT, "Morgan Activity Logs (.json)")
            putExtra(Intent.EXTRA_TEXT, json)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Export Morgan Logs (.json)"))
        onFeedback("Logs exported & copied to clipboard (${file.name})")
    }.onFailure { err ->
        onFeedback(err.localizedMessage ?: "Couldn't export JSON logs")
    }
}

@Composable
private fun AdminOverviewKpiPill(
    label: String,
    value: String,
    meta: String,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accent.copy(alpha = 0.16f) else colors.surfaceElevated,
        border = if (selected) BorderStroke(1.dp, accent.copy(alpha = 0.55f)) else BorderStroke(0.5.dp, colors.hairline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = if (selected) accent else colors.textPrimary,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                maxLines = 1
            )
            Text(
                text = meta,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AdminControlsAndSecurityTab(
    uid: String,
    adminHandle: String,
    settings: AdminSettings,
    onToggleMaster: (Boolean) -> Unit,
    onToggleManualDice: (Boolean) -> Unit,
    onToggleAutoLucky: (Boolean) -> Unit,
    onToggleNoTripleSix: (Boolean) -> Unit,
    onToggleTokenShield: (Boolean) -> Unit,
    onToggleOpponentControl: (Boolean) -> Unit,
    onOpenPinSetup: () -> Unit,
    onClearPin: () -> Unit,
    onPlayNormalReset: () -> Unit,
    onLaunchLocalLudoTester: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = MorganTheme.colors

    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPasswords by remember { mutableStateOf(false) }
    var isUpdatingPassword by remember { mutableStateOf(false) }
    var passwordBanner by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var showStartupPermissionsSheet by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = MorganSpacing.md, vertical = 10.dp)
            .widthIn(max = 640.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Section 1: Match Control & Sandbox (most-used controls first)
        Text(
            text = "MATCH & SANDBOX",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        // 0. Instant Solo / Sandbox Ludo Tester CTA
        MorganCard(
            containerColor = colors.surface,
            borderColor = colors.accentGold.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.accentGold.copy(alpha = 0.18f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Casino,
                            contentDescription = null,
                            tint = colors.accentGold,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Instant Solo / Sandbox Ludo",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Play vs Smart Bots or control all seats locally — zero database writes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                MorganPillButton(
                    text = "Launch",
                    icon = Icons.Rounded.PlayArrow,
                    onClick = onLaunchLocalLudoTester,
                    height = 42.dp,
                    modifier = Modifier.testTag("admin_launch_solo_ludo_button")
                )
            }
        }

        // 1. Hero Master Toggle Card
        MorganCard(
            containerColor = if (settings.masterEnabled) colors.primaryContainer else colors.surface,
            borderColor = if (settings.masterEnabled) colors.accentGold.copy(alpha = 0.55f) else null,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_master_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(MorganSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.admin_master_toggle_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = if (settings.masterEnabled) {
                                stringResource(R.string.admin_master_status_on)
                            } else {
                                stringResource(R.string.admin_master_status_off)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (settings.masterEnabled) colors.primary else colors.textSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    com.example.ui.components.NothingToggleSwitch(
                        checked = settings.masterEnabled,
                        onCheckedChange = onToggleMaster,
                        useRedAccent = colors.isNothing,
                        modifier = Modifier.testTag("admin_master_switch")
                    )
                }

                if (settings.masterEnabled) {
                    MorganPillButton(
                        text = stringResource(R.string.admin_play_normal_cta),
                        danger = true,
                        onClick = onPlayNormalReset,
                        height = 44.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_panel_panic_button")
                    )
                }
            }
        }

        // 2. Ludo Presets Card
        Text(
            text = stringResource(R.string.admin_presets_section_title).uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        MorganCard(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (settings.masterEnabled) 1f else 0.55f)
        ) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                AdminPresetSwitchRow(
                    icon = Icons.Rounded.Casino,
                    title = stringResource(R.string.admin_preset_manual_dice_title),
                    subtitle = stringResource(R.string.admin_preset_manual_dice_sub),
                    checked = settings.manualDicePicker,
                    enabled = settings.masterEnabled,
                    onCheckedChange = onToggleManualDice,
                    testTag = "admin_preset_manual_dice"
                )
                HorizontalDivider(color = colors.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                AdminPresetSwitchRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = stringResource(R.string.admin_preset_auto_lucky_title),
                    subtitle = stringResource(R.string.admin_preset_auto_lucky_sub),
                    checked = settings.autoLuckyEnabled,
                    enabled = settings.masterEnabled,
                    onCheckedChange = onToggleAutoLucky,
                    testTag = "admin_preset_auto_lucky"
                )
                HorizontalDivider(color = colors.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                AdminPresetSwitchRow(
                    icon = Icons.Rounded.Repeat,
                    title = stringResource(R.string.admin_preset_no_triple_six_title),
                    subtitle = stringResource(R.string.admin_preset_no_triple_six_sub),
                    checked = settings.noTripleSixPenalty,
                    enabled = settings.masterEnabled,
                    onCheckedChange = onToggleNoTripleSix,
                    testTag = "admin_preset_no_triple_six"
                )
                HorizontalDivider(color = colors.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                AdminPresetSwitchRow(
                    icon = Icons.Rounded.Shield,
                    title = stringResource(R.string.admin_preset_token_shield_title),
                    subtitle = stringResource(R.string.admin_preset_token_shield_sub),
                    checked = settings.tokenShieldEnabled,
                    enabled = settings.masterEnabled,
                    onCheckedChange = onToggleTokenShield,
                    testTag = "admin_preset_token_shield"
                )
                HorizontalDivider(color = colors.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                AdminPresetSwitchRow(
                    icon = Icons.Rounded.Tune,
                    title = stringResource(R.string.admin_preset_opponent_ctrl_title),
                    subtitle = stringResource(R.string.admin_preset_opponent_ctrl_sub),
                    checked = settings.opponentControlEnabled,
                    enabled = settings.masterEnabled,
                    onCheckedChange = onToggleOpponentControl,
                    testTag = "admin_preset_opponent_ctrl"
                )
            }
        }

        // 3. Change Super Admin Password Card (Firebase Auth reauthenticate + updatePassword)
        Text(
            text = "SUPER ADMIN PASSWORD",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        MorganCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Password,
                        contentDescription = null,
                        tint = colors.accentGold,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Change Super Admin Password",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Re-authenticates and updates your Firebase Auth password.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    IconButton(onClick = { showPasswords = !showPasswords }) {
                        Icon(
                            imageVector = if (showPasswords) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Toggle password visibility",
                            tint = colors.textSecondary
                        )
                    }
                }

                val transformation = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation()

                MorganTonalTextField(
                    value = currentPassword,
                    onValueChange = { currentPassword = it; passwordBanner = null },
                    label = "Current Password",
                    singleLine = true,
                    visualTransformation = transformation,
                    modifier = Modifier.testTag("admin_current_password_input")
                )
                MorganTonalTextField(
                    value = newPassword,
                    onValueChange = { newPassword = it; passwordBanner = null },
                    label = "New Password (min 6 chars)",
                    singleLine = true,
                    visualTransformation = transformation,
                    modifier = Modifier.testTag("admin_new_password_input")
                )
                MorganTonalTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it; passwordBanner = null },
                    label = "Confirm New Password",
                    singleLine = true,
                    visualTransformation = transformation,
                    modifier = Modifier.testTag("admin_confirm_password_input")
                )

                passwordBanner?.let { (isSuccess, msg) ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSuccess) colors.secondaryContainer else colors.dangerContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isSuccess) colors.secondary else colors.danger,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                MorganPillButton(
                    text = "Update Password",
                    isLoading = isUpdatingPassword,
                    enabled = !isUpdatingPassword,
                    onClick = {
                        when {
                            currentPassword.isBlank() -> passwordBanner = false to "Enter your current password."
                            newPassword.length < 6 -> passwordBanner = false to "New password must be at least 6 characters."
                            newPassword != confirmPassword -> passwordBanner = false to "New password and confirmation do not match."
                            else -> {
                                isUpdatingPassword = true
                                passwordBanner = null
                                scope.launch {
                                    val db = FirebaseProvider.getFirestore(context.applicationContext).getOrNull()
                                    val result = UserIdAuthService.changeCurrentUserPassword(
                                        db = db,
                                        currentPassword = currentPassword,
                                        newPassword = newPassword
                                    )
                                    isUpdatingPassword = false
                                    result.onSuccess {
                                        currentPassword = ""
                                        newPassword = ""
                                        confirmPassword = ""
                                        passwordBanner = true to "Super Admin password updated successfully."
                                        onShowSnackbar("Password updated")
                                    }.onFailure { err ->
                                        passwordBanner = false to (err.localizedMessage ?: "Couldn't update password.")
                                    }
                                }
                            }
                        }
                    },
                    height = 48.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_update_password_button")
                )
            }
        }

        // 4. Optional 4-Digit Admin PIN Security Card
        Text(
            text = stringResource(R.string.admin_security_section_title).uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        MorganCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (settings.hasPinConfigured) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = null,
                        tint = if (settings.hasPinConfigured) colors.accentGold else colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.admin_pin_card_title),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (settings.hasPinConfigured) {
                                stringResource(R.string.admin_pin_enabled_sub)
                            } else {
                                stringResource(R.string.admin_pin_disabled_sub)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MorganPillButton(
                        text = if (settings.hasPinConfigured) {
                            stringResource(R.string.admin_pin_change_cta)
                        } else {
                            stringResource(R.string.admin_pin_set_cta)
                        },
                        icon = Icons.Rounded.Key,
                        secondary = true,
                        onClick = onOpenPinSetup,
                        height = 46.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_set_pin_button")
                    )

                    if (settings.hasPinConfigured) {
                        MorganPillButton(
                            text = stringResource(R.string.admin_pin_remove_cta),
                            danger = true,
                            onClick = onClearPin,
                            height = 46.dp,
                            modifier = Modifier
                                .weight(0.85f)
                                .testTag("admin_remove_pin_button")
                        )
                    }
                }
            }
        }

        // 5. Diagnostics & Push Health
        Text(
            text = "DIAGNOSTICS & PERMISSIONS",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        com.example.ui.components.PushDiagnosticsCard(
            uid = uid,
            displayName = adminHandle,
            onOpenStartupPermissions = { showStartupPermissionsSheet = true },
            onFeedback = onShowSnackbar
        )

        if (showStartupPermissionsSheet) {
            com.example.ui.components.StartupPermissionsSheet(
                onDismiss = { showStartupPermissionsSheet = false },
                onMaybeLater = { showStartupPermissionsSheet = false }
            )
        }

        // 6. Stealth Hint
        MorganCard(
            containerColor = colors.surfaceElevated,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.admin_stealth_tip),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun AdminPresetSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val colors = MorganTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 13.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (checked && enabled) colors.primaryContainer else colors.surfaceElevated,
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (checked && enabled) colors.primary else colors.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }

        com.example.ui.components.NothingToggleSwitch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            useRedAccent = colors.isNothing
        )
    }
}

@Composable
private fun AdminPinGateContent(
    uid: String,
    mode: PinGateMode,
    expectedHash: String,
    onUnlocked: () -> Unit,
    onSkipFirstSetup: () -> Unit,
    onPinSaved: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var pinInput by remember(mode) { mutableStateOf("") }
    var firstEntry by remember(mode) { mutableStateOf<String?>(null) }
    var errorText by remember(mode) { mutableStateOf<String?>(null) }

    val isSetupFlow = mode == PinGateMode.FIRST_SETUP || mode == PinGateMode.CHANGE_PIN
    val title = when {
        mode == PinGateMode.UNLOCK -> stringResource(R.string.admin_pin_unlock_title)
        firstEntry == null -> stringResource(R.string.admin_pin_create_title)
        else -> stringResource(R.string.admin_pin_confirm_title)
    }
    val subtitle = when {
        mode == PinGateMode.UNLOCK -> stringResource(R.string.admin_pin_unlock_sub)
        firstEntry == null -> stringResource(R.string.admin_pin_create_sub)
        else -> stringResource(R.string.admin_pin_confirm_sub)
    }

    fun handleDigit(digit: String) {
        if (pinInput.length >= 4) return
        errorText = null
        val next = pinInput + digit
        pinInput = next
        if (next.length == 4) {
            if (mode == PinGateMode.UNLOCK) {
                if (AdminPinHasher.verifyPin(uid, next, expectedHash)) {
                    onUnlocked()
                } else {
                    errorText = "Incorrect PIN. Try again."
                    pinInput = ""
                }
            } else {
                val prior = firstEntry
                if (prior == null) {
                    firstEntry = next
                    pinInput = ""
                } else if (prior == next) {
                    onPinSaved(next)
                } else {
                    errorText = "PINs didn't match. Enter again."
                    firstEntry = null
                    pinInput = ""
                }
            }
        }
    }

    val colors = MorganTheme.colors
    Column(
        modifier = modifier.padding(horizontal = 28.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = colors.primaryContainer,
            modifier = Modifier.size(60.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.ExtraBold
            ),
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 300.dp)
        )

        Spacer(modifier = Modifier.height(22.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(4) { idx ->
                val filled = idx < pinInput.length
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(
                            if (filled) colors.primary else colors.surfaceElevated
                        )
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = errorText.orEmpty(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = colors.danger,
            modifier = Modifier.height(18.dp)
        )

        Spacer(modifier = Modifier.height(14.dp))

        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("", "0", "DEL")
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.widthIn(max = 280.dp)
        ) {
            rows.forEach { row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    row.forEach { key ->
                        when (key) {
                            "" -> Spacer(modifier = Modifier.size(66.dp))
                            "DEL" -> {
                                Surface(
                                    onClick = {
                                        if (pinInput.isNotEmpty()) {
                                            pinInput = pinInput.dropLast(1)
                                            errorText = null
                                        }
                                    },
                                    shape = CircleShape,
                                    color = colors.surfaceElevated,
                                    modifier = Modifier
                                        .size(66.dp)
                                        .testTag("admin_pin_key_del")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                            contentDescription = "Backspace",
                                            tint = colors.textPrimary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                            else -> {
                                Surface(
                                    onClick = { handleDigit(key) },
                                    shape = CircleShape,
                                    color = colors.surface,
                                    modifier = Modifier
                                        .size(66.dp)
                                        .testTag("admin_pin_key_$key")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = key,
                                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                            color = colors.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isSetupFlow && mode == PinGateMode.FIRST_SETUP) {
            Spacer(modifier = Modifier.height(16.dp))
            TextButton(
                onClick = onSkipFirstSetup,
                modifier = Modifier.testTag("admin_pin_skip_button")
            ) {
                Text(
                    text = stringResource(R.string.admin_pin_skip_cta),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }
    }
}
