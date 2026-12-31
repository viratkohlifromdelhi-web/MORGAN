package com.example.ludo.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.example.ludo.*
import com.example.ludo.desktop.ui.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

private sealed class DesktopRoute {
    data object SignIn : DesktopRoute()
    data object Lobby : DesktopRoute()
    data class OnlineRoom(val roomCode: String) : DesktopRoute()
    data object OfflineGame : DesktopRoute()
}

private enum class DesktopNav {
    LUDO,
    CHATS,
    VAULT
}

fun main() = application {
    val runtimeConfig = remember { DesktopConfig.loadFirebaseConfig() }
    val firebaseClient = remember { FirebaseRestClient(runtimeConfig) }
    val localController = remember { LocalLudoGameController() }
    val mediaBridge = remember { DesktopMediaBridgeServer() }
    val scope = rememberCoroutineScope()

    var prefs by remember { mutableStateOf(DesktopConfig.loadPreferences()) }
    LaunchedEffect(prefs.soundEnabled) {
        DesktopSoundPlayer.enabled = prefs.soundEnabled
    }

    var session by remember { mutableStateOf(DesktopConfig.loadSession()) }
    var isOfflineMode by remember { mutableStateOf(false) }
    var route by remember {
        mutableStateOf<DesktopRoute>(if (session != null) DesktopRoute.Lobby else DesktopRoute.SignIn)
    }
    var activeNav by remember { mutableStateOf(DesktopNav.LUDO) }
    var isTypingInInput by remember { mutableStateOf(false) }

    var isBusy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var authInfoMessage by remember { mutableStateOf<String?>(null) }
    var escapeSignal by remember { mutableIntStateOf(0) }
    var onlineSnapshot by remember { mutableStateOf<LudoRoomSnapshot?>(null) }
    val offlineSnapshot by localController.snapshot.collectAsState()
    val bridgeState by mediaBridge.state.collectAsState()

    // In-game room chat & voice state
    var roomChatMessages by remember { mutableStateOf<List<DesktopLudoChatMessage>>(emptyList()) }
    var localChatMessages by remember { mutableStateOf<List<DesktopLudoChatMessage>>(emptyList()) }
    var voiceParticipants by remember { mutableStateOf<List<DesktopVoiceParticipant>>(emptyList()) }
    var voiceControls by remember { mutableStateOf(DesktopVoiceControls()) }
    var activeVoiceChannel by remember { mutableStateOf<String?>(null) }

    // Morgan normal chat state
    var userChats by remember { mutableStateOf<List<DesktopChatRoom>>(emptyList()) }
    var selectedChatId by remember { mutableStateOf<String?>(null) }
    var selectedChatMessages by remember { mutableStateOf<List<DesktopChatMessage>>(emptyList()) }
    var isLoadingChats by remember { mutableStateOf(false) }
    var isLoadingMessages by remember { mutableStateOf(false) }
    var isSendingChat by remember { mutableStateOf(false) }
    var chatError by remember { mutableStateOf<String?>(null) }

    // Music Vault state
    var sharedTracks by remember { mutableStateOf<List<DesktopSharedTrack>>(emptyList()) }
    var cloudRecordings by remember { mutableStateOf<List<DesktopVaultRecording>>(emptyList()) }
    var localRecordings by remember { mutableStateOf<List<DesktopVaultRecording>>(emptyList()) }
    var isLoadingVault by remember { mutableStateOf(false) }
    var vaultStatusMessage by remember { mutableStateOf<String?>(null) }

    // Active RTDB jobs (kept alive when switching between Ludo / Chats / Vault tabs)
    var observerJob by remember { mutableStateOf<Job?>(null) }
    var heartbeatJob by remember { mutableStateOf<Job?>(null) }
    var chatObserverJob by remember { mutableStateOf<Job?>(null) }
    var voicePresenceJob by remember { mutableStateOf<Job?>(null) }
    var voiceControlsJob by remember { mutableStateOf<Job?>(null) }

    val onSessionRefreshed: (SavedDesktopSession) -> Unit = { refreshed ->
        session = refreshed
        DesktopConfig.saveSession(refreshed)
    }

    val sessionProvider: suspend () -> SavedDesktopSession = {
        session ?: throw FirebaseApiException(401, "Not signed in.")
    }

    val repository = remember(firebaseClient) {
        DesktopLudoRepository(firebaseClient, sessionProvider, onSessionRefreshed)
    }
    val chatRepository = remember(firebaseClient) {
        DesktopChatRepository(firebaseClient, sessionProvider, onSessionRefreshed)
    }
    val vaultRepository = remember(firebaseClient) {
        DesktopMusicVaultRepository(firebaseClient, sessionProvider, onSessionRefreshed)
    }

    fun leaveActiveVoice(channelOverride: String? = activeVoiceChannel) {
        val ch = channelOverride
        activeVoiceChannel = null
        mediaBridge.leaveVoice()
        if (!ch.isNullOrBlank() && session != null) {
            scope.launch { runCatching { repository.clearVoicePresence(ch) } }
        }
    }

    fun stopOnlineListeners(leaveCode: String? = null) {
        observerJob?.cancel(); observerJob = null
        heartbeatJob?.cancel(); heartbeatJob = null
        chatObserverJob?.cancel(); chatObserverJob = null
        voicePresenceJob?.cancel(); voicePresenceJob = null
        voiceControlsJob?.cancel(); voiceControlsJob = null

        val voiceChannel = activeVoiceChannel ?: leaveCode?.let { DesktopAgoraTokenBuilder.ludoChannelId(it) }
        leaveActiveVoice(voiceChannel)
        roomChatMessages = emptyList()
        voiceParticipants = emptyList()
        voiceControls = DesktopVoiceControls()

        if (!leaveCode.isNullOrBlank() && session != null) {
            scope.launch { repository.leaveRoom(leaveCode) }
        }
    }

    fun attachRoom(roomCode: String) {
        stopOnlineListeners()
        val channelId = DesktopAgoraTokenBuilder.ludoChannelId(roomCode)
        observerJob = scope.launch {
            repository.observeRoom(roomCode).collect { snap ->
                onlineSnapshot = snap
            }
        }
        heartbeatJob = scope.launch {
            while (true) {
                repository.updatePresence(roomCode, true)
                delay(25_000L)
            }
        }
        chatObserverJob = scope.launch {
            repository.observeRoomChat(roomCode).collect { messages ->
                roomChatMessages = messages
            }
        }
        voicePresenceJob = scope.launch {
            repository.observeVoicePresence(channelId).collect { list ->
                voiceParticipants = list
            }
        }
        voiceControlsJob = scope.launch {
            repository.observeVoiceControls(channelId).collect { controls ->
                voiceControls = controls
            }
        }
    }

    fun joinVoiceForRoom(roomCode: String) {
        val currentSession = session ?: return
        if (!runtimeConfig.isAgoraConfigured) {
            errorMessage = "Voice requires AGORA_APP_ID and AGORA_APP_CERTIFICATE secrets at build time."
            return
        }
        val channelId = DesktopAgoraTokenBuilder.ludoChannelId(roomCode)
        val agoraUid = DesktopAgoraTokenBuilder.toAgoraUid(currentSession.uid)
        val token = DesktopAgoraTokenBuilder.buildRtcTokenWithUid(
            appId = runtimeConfig.agoraAppId,
            appCertificate = runtimeConfig.agoraAppCertificate,
            channelName = channelId,
            uid = agoraUid
        )
        if (token.isBlank()) {
            errorMessage = "Failed to generate voice token. Check Agora build configuration."
            return
        }
        activeVoiceChannel = channelId
        mediaBridge.joinVoice(
            appId = runtimeConfig.agoraAppId,
            channel = channelId,
            token = token,
            agoraUid = agoraUid,
            displayName = currentSession.displayName.ifBlank { currentSession.username.ifBlank { "Player" } },
            openWindow = true
        )
        scope.launch {
            runCatching { repository.publishVoicePresence(channelId, agoraUid) }
                .onFailure { errorMessage = it.message ?: "Voice presence sync failed." }
        }
    }

    suspend fun refreshChats(silent: Boolean = false) {
        val s = session ?: return
        if (!silent) isLoadingChats = true
        runCatching {
            val locked = chatRepository.fetchLockedChatIds()
            chatRepository.listUserChats(locked)
        }.onSuccess { rooms ->
            userChats = rooms
            if (!silent) chatError = null
            // Keep selected room cleared if locked or removed
            if (selectedChatId != null && rooms.none { it.id == selectedChatId }) {
                selectedChatId = null
                selectedChatMessages = emptyList()
            }
        }.onFailure { err ->
            if (!silent) chatError = err.message ?: "Failed to load chats."
        }
        if (!silent && s.uid.isNotBlank()) isLoadingChats = false
    }

    suspend fun refreshSelectedMessages(chatId: String, silent: Boolean = false) {
        if (!silent) isLoadingMessages = true
        runCatching {
            chatRepository.listMessages(chatId, limit = 80)
        }.onSuccess { msgs ->
            if (selectedChatId == chatId) {
                selectedChatMessages = msgs
            }
        }.onFailure { err ->
            if (!silent) chatError = err.message ?: "Failed to load messages."
        }
        if (!silent) isLoadingMessages = false
    }

    suspend fun refreshVault() {
        isLoadingVault = true
        localRecordings = vaultRepository.listLocalRecordings()
        if (session != null) {
            runCatching { vaultRepository.listSharedTracks() }
                .onSuccess { sharedTracks = it }
                .onFailure { vaultStatusMessage = it.message ?: "Could not load community tracks." }
            runCatching { vaultRepository.listCloudRecordings() }
                .onSuccess { cloudRecordings = it }
        } else {
            sharedTracks = emptyList()
            cloudRecordings = emptyList()
        }
        isLoadingVault = false
    }

    // Automatically enforce host mute when RTDB flags local user as muted
    LaunchedEffect(voiceControls.hostMutedUids, session?.uid, bridgeState.voiceStatus) {
        val myUid = session?.uid ?: return@LaunchedEffect
        if (myUid in voiceControls.hostMutedUids && bridgeState.voiceStatus == "connected" && !bridgeState.voiceMuted) {
            mediaBridge.setVoiceMuted(true)
        }
    }

    // Poll Morgan DMs & Groups while signed in (faster when Chats tab is open)
    LaunchedEffect(session?.uid, activeNav) {
        if (session == null) {
            userChats = emptyList()
            selectedChatId = null
            selectedChatMessages = emptyList()
            return@LaunchedEffect
        }
        refreshChats(silent = false)
        while (true) {
            delay(if (activeNav == DesktopNav.CHATS) 3_000L else 10_000L)
            refreshChats(silent = true)
        }
    }

    // Poll active conversation messages when viewing Chats tab
    LaunchedEffect(session?.uid, activeNav, selectedChatId) {
        val chatId = selectedChatId ?: return@LaunchedEffect
        val room = userChats.firstOrNull { it.id == chatId }
        if (session == null || activeNav != DesktopNav.CHATS || room?.isLocked == true) return@LaunchedEffect
        refreshSelectedMessages(chatId, silent = false)
        while (true) {
            delay(2_500L)
            refreshSelectedMessages(chatId, silent = true)
        }
    }

    // Load Music Vault tracks & recordings when switching to Vault or signing in
    LaunchedEffect(session?.uid, activeNav) {
        if (activeNav == DesktopNav.VAULT) {
            refreshVault()
        }
    }

    // Automatic skip for online player when rolled die has zero legal moves
    LaunchedEffect(onlineSnapshot?.game?.seq, onlineSnapshot?.game?.phase, route) {
        if (route !is DesktopRoute.OnlineRoom) return@LaunchedEffect
        val snap = onlineSnapshot ?: return@LaunchedEffect
        val meUid = session?.uid ?: return@LaunchedEffect
        val me = snap.playerByUid(meUid) ?: return@LaunchedEffect
        if (snap.game.phase == LudoGamePhase.MOVE && snap.game.turnSeat == me.seat) {
            val valid = LudoEngine.getValidTokenIndices(
                snap.game, me.seat, snap.game.diceValue, snap.isSixPlayerBoard, snap.meta.effectiveRules, snap.leftSeats
            )
            if (valid.isEmpty()) {
                delay(900L)
                runCatching { repository.skipNoMoves(snap) }
                    .onFailure { errorMessage = it.message ?: "Could not advance turn." }
            }
        }
    }

    // Smart bot loop for offline / vs-bots mode
    LaunchedEffect(offlineSnapshot?.game?.seq, offlineSnapshot?.game?.phase, route) {
        if (route != DesktopRoute.OfflineGame) return@LaunchedEffect
        val snap = offlineSnapshot ?: return@LaunchedEffect
        if (snap.game.phase == LudoGamePhase.FINISHED) return@LaunchedEffect
        val activeUid = localController.activeHumanUid()
        val me = snap.playerByUid(activeUid) ?: return@LaunchedEffect
        if (snap.game.phase == LudoGamePhase.MOVE && snap.game.turnSeat == me.seat) {
            val valid = LudoEngine.getValidTokenIndices(
                snap.game, me.seat, snap.game.diceValue, snap.isSixPlayerBoard, snap.meta.effectiveRules, snap.leftSeats
            )
            if (valid.isEmpty()) {
                delay(800L)
                localController.skipNoMoves()
            }
            return@LaunchedEffect
        }
        if (localController.isBotTurn()) {
            delay(650L)
            if (snap.game.phase == LudoGamePhase.ROLL) {
                val rolled = localController.rollDice()
                DesktopSoundPlayer.playDiceRoll()
                if (rolled != null && rolled.validTokenIndices.isEmpty() && !rolled.wasTripleSix) {
                    delay(550L)
                    localController.skipNoMoves()
                }
            } else if (snap.game.phase == LudoGamePhase.MOVE) {
                val best = localController.chooseBestBotMove()
                if (best != null) {
                    val outcome = localController.moveToken(best)
                    when {
                        outcome?.matchFinished == true -> DesktopSoundPlayer.playWin()
                        outcome?.captured == true -> DesktopSoundPlayer.playCapture()
                        outcome?.reachedHome == true -> DesktopSoundPlayer.playHome()
                        else -> DesktopSoundPlayer.playTokenStep()
                    }
                } else {
                    localController.skipNoMoves()
                }
            }
        }
    }

    fun toggleTheme() {
        val next = prefs.copy(darkTheme = !prefs.darkTheme)
        prefs = next
        DesktopConfig.savePreferences(next)
    }

    fun toggleSound() {
        val next = prefs.copy(soundEnabled = !prefs.soundEnabled)
        prefs = next
        DesktopConfig.savePreferences(next)
    }

    fun performSignOut() {
        stopOnlineListeners()
        mediaBridge.stopAudio()
        DesktopConfig.clearSession()
        session = null
        isOfflineMode = false
        errorMessage = null
        authInfoMessage = null
        chatError = null
        vaultStatusMessage = null
        onlineSnapshot = null
        userChats = emptyList()
        selectedChatId = null
        selectedChatMessages = emptyList()
        activeNav = DesktopNav.LUDO
        route = DesktopRoute.SignIn
    }

    fun triggerRollActive() {
        if (isBusy) return
        when (route) {
            DesktopRoute.OfflineGame -> {
                val snap = offlineSnapshot ?: return
                val canRollOffline = snap.game.phase == LudoGamePhase.ROLL &&
                    (localController.isPassAndPlay || snap.game.turnSeat == 0)
                if (canRollOffline) {
                    DesktopSoundPlayer.playDiceRoll()
                    localController.rollDice()
                }
            }
            is DesktopRoute.OnlineRoom -> {
                val snap = onlineSnapshot ?: return
                val me = session?.uid?.let { snap.playerByUid(it) } ?: return
                if (snap.game.phase == LudoGamePhase.ROLL && snap.game.turnSeat == me.seat) {
                    scope.launch {
                        isBusy = true
                        errorMessage = null
                        DesktopSoundPlayer.playDiceRoll()
                        runCatching { repository.rollDice(snap) }
                            .onFailure { errorMessage = it.message ?: "Failed to roll dice." }
                        isBusy = false
                    }
                }
            }
            else -> Unit
        }
    }

    fun triggerMoveActive(tokenIdx: Int) {
        if (isBusy) return
        when (route) {
            DesktopRoute.OfflineGame -> {
                val outcome = localController.moveToken(tokenIdx) ?: return
                when {
                    outcome.matchFinished -> DesktopSoundPlayer.playWin()
                    outcome.captured -> DesktopSoundPlayer.playCapture()
                    outcome.reachedHome -> DesktopSoundPlayer.playHome()
                    else -> DesktopSoundPlayer.playTokenStep()
                }
            }
            is DesktopRoute.OnlineRoom -> {
                val snap = onlineSnapshot ?: return
                scope.launch {
                    isBusy = true
                    errorMessage = null
                    runCatching { repository.moveToken(snap, tokenIdx) }
                        .onSuccess { outcome ->
                            when {
                                outcome?.matchFinished == true -> DesktopSoundPlayer.playWin()
                                outcome?.captured == true -> DesktopSoundPlayer.playCapture()
                                outcome?.reachedHome == true -> DesktopSoundPlayer.playHome()
                                outcome != null -> DesktopSoundPlayer.playTokenStep()
                            }
                        }
                        .onFailure { errorMessage = it.message ?: "Move failed." }
                    isBusy = false
                }
            }
            else -> Unit
        }
    }

    val totalUnreadChats = remember(userChats, session?.uid) {
        val uid = session?.uid ?: return@remember 0
        userChats.sumOf { if (it.isLocked) 0 else it.unreadFor(uid) }
    }
    val activeOnlineRoomCode = (route as? DesktopRoute.OnlineRoom)?.roomCode
    val isInAnyGame = route is DesktopRoute.OnlineRoom || route == DesktopRoute.OfflineGame

    val windowState = rememberWindowState(
        size = DpSize(1220.dp, 780.dp),
        position = WindowPosition.Aligned(Alignment.Center)
    )

    val windowIcon = remember {
        runCatching {
            val bytes = DesktopConfig::class.java.classLoader
                ?.getResourceAsStream("icons/morgan-ludo.png")
                ?.use { it.readBytes() }
                ?: return@runCatching null
            BitmapPainter(org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap())
        }.getOrNull()
    }

    Window(
        onCloseRequest = {
            val activeCode = (route as? DesktopRoute.OnlineRoom)?.roomCode
            val voiceChannel = activeVoiceChannel ?: activeCode?.let { DesktopAgoraTokenBuilder.ludoChannelId(it) }
            observerJob?.cancel(); observerJob = null
            heartbeatJob?.cancel(); heartbeatJob = null
            chatObserverJob?.cancel(); chatObserverJob = null
            voicePresenceJob?.cancel(); voicePresenceJob = null
            voiceControlsJob?.cancel(); voiceControlsJob = null
            mediaBridge.leaveVoice()
            mediaBridge.stop()
            if (session != null && (!activeCode.isNullOrBlank() || !voiceChannel.isNullOrBlank())) {
                runBlocking {
                    withTimeoutOrNull(1_500L) {
                        if (!voiceChannel.isNullOrBlank()) {
                            runCatching { repository.clearVoicePresence(voiceChannel) }
                        }
                        if (!activeCode.isNullOrBlank()) {
                            runCatching { repository.leaveRoom(activeCode) }
                        }
                    }
                }
            }
            exitApplication()
        },
        title = "Morgan Ludo",
        icon = windowIcon,
        state = windowState,
        onKeyEvent = { event ->
            if (event.type != KeyEventType.KeyDown) return@Window false
            if (event.key == Key.Escape) {
                escapeSignal++
                return@Window true
            }
            // Never hijack keystrokes while typing in chat/search/login or browsing other tabs
            if (isTypingInInput || activeNav != DesktopNav.LUDO || !isInAnyGame) return@Window false
            when (event.key) {
                Key.Spacebar, Key.Enter -> {
                    triggerRollActive()
                    true
                }
                Key.One -> { triggerMoveActive(0); true }
                Key.Two -> { triggerMoveActive(1); true }
                Key.Three -> { triggerMoveActive(2); true }
                Key.Four -> { triggerMoveActive(3); true }
                else -> false
            }
        }
    ) {
        window.minimumSize = java.awt.Dimension(920, 660)

        MorganLudoDesktopTheme(darkTheme = prefs.darkTheme) {
            if (route == DesktopRoute.SignIn) {
                SignInDesktopScreen(
                    firebaseConfigured = runtimeConfig.isConfigured,
                    isLoading = isBusy,
                    errorMessage = errorMessage,
                    infoMessage = authInfoMessage,
                    darkTheme = prefs.darkTheme,
                    onToggleTheme = ::toggleTheme,
                    onForgotPassword = { identifier ->
                        scope.launch {
                            isBusy = true
                            errorMessage = null
                            authInfoMessage = null
                            runCatching { firebaseClient.sendPasswordResetEmail(identifier) }
                                .onSuccess { email ->
                                    authInfoMessage = "Password reset link sent to $email."
                                }
                                .onFailure { errorMessage = it.message ?: "Could not send reset email." }
                            isBusy = false
                        }
                    },
                    onSignIn = { identifier, password ->
                        scope.launch {
                            isBusy = true
                            errorMessage = null
                            authInfoMessage = null
                            runCatching { firebaseClient.signInWithEmailOrUsername(identifier, password) }
                                .onSuccess { signed ->
                                    session = signed
                                    isOfflineMode = false
                                    DesktopConfig.saveSession(signed)
                                    activeNav = DesktopNav.LUDO
                                    route = DesktopRoute.Lobby
                                }
                                .onFailure { errorMessage = it.message ?: "Sign-in failed." }
                            isBusy = false
                        }
                    },
                    onSignUp = { identifier, password, displayName ->
                        scope.launch {
                            isBusy = true
                            errorMessage = null
                            authInfoMessage = null
                            runCatching { firebaseClient.signUp(identifier, password, displayName) }
                                .onSuccess { signed ->
                                    session = signed
                                    isOfflineMode = false
                                    DesktopConfig.saveSession(signed)
                                    activeNav = DesktopNav.LUDO
                                    route = DesktopRoute.Lobby
                                }
                                .onFailure { errorMessage = it.message ?: "Sign-up failed." }
                            isBusy = false
                        }
                    },
                    onContinueOffline = {
                        errorMessage = null
                        authInfoMessage = null
                        isOfflineMode = true
                        activeNav = DesktopNav.LUDO
                        route = DesktopRoute.Lobby
                    }
                )
            } else {
                Row(modifier = Modifier.fillMaxSize()) {
                    MorganDesktopNavRail(
                        activeNav = activeNav,
                        isSignedIn = session != null,
                        hasLiveRoom = isInAnyGame,
                        liveVoiceConnected = bridgeState.voiceStatus == "connected",
                        unreadChatCount = totalUnreadChats,
                        isAudioPlaying = bridgeState.audioPlaying,
                        darkTheme = prefs.darkTheme,
                        soundEnabled = prefs.soundEnabled,
                        onSelectNav = { nav ->
                            isTypingInInput = false
                            activeNav = nav
                        },
                        onToggleTheme = ::toggleTheme,
                        onToggleSound = ::toggleSound,
                        onSignOut = ::performSignOut
                    )

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        when (activeNav) {
                            DesktopNav.CHATS -> DesktopChatScreen(
                                session = session,
                                chats = userChats,
                                selectedChatId = selectedChatId,
                                messages = selectedChatMessages,
                                isLoadingChats = isLoadingChats,
                                isLoadingMessages = isLoadingMessages,
                                isSending = isSendingChat,
                                errorMessage = chatError,
                                onSelectChat = { room ->
                                    selectedChatId = room.id
                                    chatError = null
                                    if (!room.isLocked && room.unreadFor(session?.uid.orEmpty()) > 0) {
                                        scope.launch {
                                            chatRepository.markChatRead(room.id)
                                            refreshChats(silent = true)
                                        }
                                    }
                                },
                                onRefreshChats = {
                                    scope.launch { refreshChats(silent = false) }
                                },
                                onStartNewDm = { rawHandle ->
                                    scope.launch {
                                        isLoadingChats = true
                                        chatError = null
                                        runCatching { chatRepository.startDirectChatByUsername(rawHandle) }
                                            .onSuccess { created ->
                                                refreshChats(silent = true)
                                                selectedChatId = created.id
                                            }
                                            .onFailure { chatError = it.message ?: "Could not start chat." }
                                        isLoadingChats = false
                                    }
                                },
                                onSendMessage = { room, text, replyTo ->
                                    scope.launch {
                                        isSendingChat = true
                                        chatError = null
                                        runCatching { chatRepository.sendTextMessage(room, text, replyTo) }
                                            .onSuccess {
                                                refreshSelectedMessages(room.id, silent = true)
                                                refreshChats(silent = true)
                                            }
                                            .onFailure { chatError = it.message ?: "Failed to send message." }
                                        isSendingChat = false
                                    }
                                },
                                onRequestSignIn = {
                                    isTypingInInput = false
                                    route = DesktopRoute.SignIn
                                },
                                onTypingChanged = { isTypingInInput = it }
                            )

                            DesktopNav.VAULT -> DesktopMusicVaultScreen(
                                session = session,
                                tracks = sharedTracks,
                                cloudRecordings = cloudRecordings,
                                localRecordings = localRecordings,
                                bridgeState = bridgeState,
                                activeOnlineRoomCode = activeOnlineRoomCode,
                                isLoading = isLoadingVault,
                                statusMessage = vaultStatusMessage,
                                onRefresh = { scope.launch { refreshVault() } },
                                onPlayTrack = { track, asRoomDj ->
                                    vaultStatusMessage = null
                                    mediaBridge.playAudio(
                                        trackId = track.id,
                                        title = track.title,
                                        artist = track.artist,
                                        rawUrl = track.audioUrl,
                                        isLocalFile = false,
                                        openWindow = true
                                    )
                                    scope.launch {
                                        vaultRepository.incrementPlayCount(track.id)
                                        if (asRoomDj && !activeOnlineRoomCode.isNullOrBlank() && session != null) {
                                            val ch = DesktopAgoraTokenBuilder.ludoChannelId(activeOnlineRoomCode)
                                            runCatching { repository.publishDjState(ch, track, isPlaying = true) }
                                                .onSuccess { vaultStatusMessage = "Now DJing \"${track.title}\" in room $activeOnlineRoomCode." }
                                                .onFailure { vaultStatusMessage = "Playing locally, but room DJ sync failed: ${it.message}" }
                                        }
                                    }
                                },
                                onPlayRecording = { rec ->
                                    vaultStatusMessage = null
                                    mediaBridge.playAudio(
                                        trackId = rec.id,
                                        title = rec.title,
                                        artist = rec.recordedByUsername,
                                        rawUrl = rec.audioUrl,
                                        isLocalFile = rec.isLocalFile,
                                        openWindow = true
                                    )
                                },
                                onTogglePause = { mediaBridge.togglePauseAudio() },
                                onStopAudio = { mediaBridge.stopAudio() },
                                onSeekAudio = { sec -> mediaBridge.seekAudio(sec) },
                                onSetVolume = { vol -> mediaBridge.setAudioVolume(vol) },
                                onDownloadTrack = { track ->
                                    scope.launch {
                                        vaultStatusMessage = "Downloading \"${track.title}\"…"
                                        runCatching { vaultRepository.downloadTrackToDownloads(track) }
                                            .onSuccess { file -> vaultStatusMessage = "Saved to ${file.absolutePath}" }
                                            .onFailure { vaultStatusMessage = it.message ?: "Download failed." }
                                    }
                                },
                                onDeleteTrackAsAdmin = { track ->
                                    scope.launch {
                                        runCatching { vaultRepository.deleteTrackAsAdmin(track.id) }
                                            .onSuccess {
                                                vaultStatusMessage = "Deleted \"${track.title}\" from Music Vault."
                                                refreshVault()
                                            }
                                            .onFailure { vaultStatusMessage = it.message ?: "Delete failed." }
                                    }
                                },
                                onOpenCompanion = { mediaBridge.openCompanionWindow() },
                                onRequestSignIn = {
                                    isTypingInInput = false
                                    route = DesktopRoute.SignIn
                                },
                                onTypingChanged = { isTypingInInput = it }
                            )

                            DesktopNav.LUDO -> when (val current = route) {
                                DesktopRoute.SignIn -> Unit

                                DesktopRoute.Lobby -> LobbyDesktopScreen(
                                    session = session,
                                    isOfflineMode = isOfflineMode || session == null,
                                    isBusy = isBusy,
                                    errorMessage = errorMessage,
                                    darkTheme = prefs.darkTheme,
                                    soundEnabled = prefs.soundEnabled,
                                    onToggleTheme = ::toggleTheme,
                                    onToggleSound = ::toggleSound,
                                    onSignOut = ::performSignOut,
                                    onCreateOnlineRoom = { maxP, rules ->
                                        scope.launch {
                                            isBusy = true
                                            errorMessage = null
                                            runCatching { repository.createRoom(maxP, rules) }
                                                .onSuccess { snap ->
                                                    onlineSnapshot = snap
                                                    route = DesktopRoute.OnlineRoom(snap.meta.roomCode)
                                                    attachRoom(snap.meta.roomCode)
                                                }
                                                .onFailure { errorMessage = it.message ?: "Failed to create room." }
                                            isBusy = false
                                        }
                                    },
                                    onJoinOnlineRoom = { code ->
                                        scope.launch {
                                            isBusy = true
                                            errorMessage = null
                                            runCatching { repository.joinRoom(code) }
                                                .onSuccess { snap ->
                                                    onlineSnapshot = snap
                                                    route = DesktopRoute.OnlineRoom(snap.meta.roomCode)
                                                    attachRoom(snap.meta.roomCode)
                                                }
                                                .onFailure { errorMessage = it.message ?: "Failed to join room." }
                                            isBusy = false
                                        }
                                    },
                                    onStartOfflineMatch = { count, rules, passAndPlay ->
                                        errorMessage = null
                                        localChatMessages = emptyList()
                                        localController.startOfflineMatch(
                                            playerCount = count,
                                            rules = rules,
                                            playerName = session?.displayName?.ifBlank { "You" } ?: "You",
                                            passAndPlay = passAndPlay
                                        )
                                        route = DesktopRoute.OfflineGame
                                    }
                                )

                                is DesktopRoute.OnlineRoom -> {
                                    val snap = onlineSnapshot
                                    val myUid = session?.uid.orEmpty()
                                    if (snap == null || snap.meta.status == LudoRoomStatus.WAITING) {
                                        if (snap != null) {
                                            WaitingRoomDesktopScreen(
                                                snapshot = snap,
                                                currentUid = myUid,
                                                isBusy = isBusy,
                                                errorMessage = errorMessage,
                                                onStartMatch = {
                                                    scope.launch {
                                                        isBusy = true
                                                        errorMessage = null
                                                        runCatching { repository.startMatch(snap) }
                                                            .onFailure { errorMessage = it.message ?: "Failed to start match." }
                                                        isBusy = false
                                                    }
                                                },
                                                onLeave = {
                                                    stopOnlineListeners(current.roomCode)
                                                    onlineSnapshot = null
                                                    route = DesktopRoute.Lobby
                                                }
                                            )
                                        } else {
                                            DotGridBackdrop {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.align(Alignment.Center)
                                                )
                                            }
                                        }
                                    } else {
                                        val channelId = DesktopAgoraTokenBuilder.ludoChannelId(snap.meta.roomCode)
                                        GameDesktopScreen(
                                            snapshot = snap,
                                            currentUid = myUid,
                                            isRolling = isBusy,
                                            errorMessage = errorMessage,
                                            darkTheme = prefs.darkTheme,
                                            soundEnabled = prefs.soundEnabled,
                                            isOnline = true,
                                            roomChatMessages = roomChatMessages,
                                            voiceParticipants = voiceParticipants,
                                            voiceControls = voiceControls,
                                            bridgeState = bridgeState,
                                            isAgoraConfigured = runtimeConfig.isAgoraConfigured,
                                            onSendRoomChat = { text, isQuickEmoji, replySender, replyPreview ->
                                                val seat = snap.playerByUid(myUid)?.seat ?: 0
                                                scope.launch {
                                                    runCatching {
                                                        repository.sendRoomChatMessage(
                                                            roomCode = snap.meta.roomCode,
                                                            seat = seat,
                                                            rawText = text,
                                                            isQuickEmoji = isQuickEmoji,
                                                            replyToSender = replySender,
                                                            replyToPreview = replyPreview
                                                        )
                                                    }.onFailure { errorMessage = it.message ?: "Failed to send chat message." }
                                                }
                                            },
                                            onJoinVoice = { joinVoiceForRoom(snap.meta.roomCode) },
                                            onLeaveVoice = { leaveActiveVoice(channelId) },
                                            onToggleVoiceMute = {
                                                if (myUid in voiceControls.hostMutedUids) {
                                                    errorMessage = "You are muted by the room host."
                                                } else {
                                                    mediaBridge.setVoiceMuted(!bridgeState.voiceMuted)
                                                }
                                            },
                                            onToggleVoiceDeafen = {
                                                mediaBridge.setVoiceDeafened(!bridgeState.voiceDeafened)
                                            },
                                            onToggleHostMute = { targetUid, muted ->
                                                scope.launch {
                                                    runCatching { repository.setHostGlobalMute(channelId, targetUid, muted) }
                                                        .onFailure { errorMessage = it.message ?: "Could not update host mute." }
                                                }
                                            },
                                            onOpenCompanion = { mediaBridge.openCompanionWindow() },
                                            onTypingChanged = { isTypingInInput = it },
                                            onRoll = ::triggerRollActive,
                                            onMoveToken = ::triggerMoveActive,
                                            onSendReaction = { emoji ->
                                                val seat = snap.playerByUid(myUid)?.seat ?: 0
                                                scope.launch {
                                                    runCatching { repository.sendReaction(snap.meta.roomCode, seat, emoji) }
                                                }
                                            },
                                            onToggleTheme = ::toggleTheme,
                                            onToggleSound = ::toggleSound,
                                            onPlayAgain = if (snap.meta.hostUid == myUid) {
                                                {
                                                    scope.launch {
                                                        runCatching { repository.startMatch(snap) }
                                                    }
                                                }
                                            } else null,
                                            onLeave = {
                                                stopOnlineListeners(current.roomCode)
                                                onlineSnapshot = null
                                                route = DesktopRoute.Lobby
                                            },
                                            serverNowMsProvider = { firebaseClient.serverNowMs() },
                                            escapeSignal = escapeSignal
                                        )
                                    }
                                }

                                DesktopRoute.OfflineGame -> {
                                    val snap = offlineSnapshot
                                    if (snap != null) {
                                        GameDesktopScreen(
                                            snapshot = snap,
                                            currentUid = localController.activeHumanUid(),
                                            isRolling = false,
                                            errorMessage = errorMessage,
                                            darkTheme = prefs.darkTheme,
                                            soundEnabled = prefs.soundEnabled,
                                            isOnline = false,
                                            roomChatMessages = localChatMessages,
                                            voiceParticipants = emptyList(),
                                            voiceControls = DesktopVoiceControls(),
                                            bridgeState = bridgeState,
                                            isAgoraConfigured = false,
                                            onSendRoomChat = { text, isQuickEmoji, replySender, replyPreview ->
                                                val trimmed = text.trim()
                                                if (trimmed.isNotEmpty()) {
                                                    val now = System.currentTimeMillis()
                                                    val localName = session?.displayName?.ifBlank { "You" } ?: "You"
                                                    localChatMessages = (localChatMessages + DesktopLudoChatMessage(
                                                        id = "local_$now",
                                                        senderUid = localController.localUid,
                                                        senderName = localName,
                                                        seat = 0,
                                                        text = trimmed.take(180),
                                                        isQuickEmoji = isQuickEmoji,
                                                        type = "text",
                                                        replyToSender = replySender,
                                                        replyToPreview = replyPreview,
                                                        ts = now
                                                    )).takeLast(60)
                                                }
                                            },
                                            onOpenCompanion = { mediaBridge.openCompanionWindow() },
                                            onTypingChanged = { isTypingInInput = it },
                                            onRoll = ::triggerRollActive,
                                            onMoveToken = ::triggerMoveActive,
                                            onSendReaction = { localController.sendReaction(it) },
                                            onToggleTheme = ::toggleTheme,
                                            onToggleSound = ::toggleSound,
                                            onPlayAgain = {
                                                localChatMessages = emptyList()
                                                localController.startOfflineMatch(
                                                    playerCount = snap.meta.maxPlayers,
                                                    rules = snap.meta.effectiveRules,
                                                    playerName = session?.displayName?.ifBlank { "You" } ?: "You",
                                                    passAndPlay = localController.isPassAndPlay
                                                )
                                            },
                                            onLeave = {
                                                localChatMessages = emptyList()
                                                localController.clear()
                                                route = DesktopRoute.Lobby
                                            },
                                            serverNowMsProvider = { System.currentTimeMillis() },
                                            escapeSignal = escapeSignal
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MorganDesktopNavRail(
    activeNav: DesktopNav,
    isSignedIn: Boolean,
    hasLiveRoom: Boolean,
    liveVoiceConnected: Boolean,
    unreadChatCount: Int,
    isAudioPlaying: Boolean,
    darkTheme: Boolean,
    soundEnabled: Boolean,
    onSelectNav: (DesktopNav) -> Unit,
    onToggleTheme: () -> Unit,
    onToggleSound: () -> Unit,
    onSignOut: () -> Unit
) {
    val palette = LocalNothingPalette.current
    Column(
        modifier = Modifier
            .width(78.dp)
            .fillMaxHeight()
            .background(palette.surfaceCard)
            .border(width = 1.dp, color = palette.hairline)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.inkPrimary),
                contentAlignment = Alignment.Center
            ) {
                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(palette.nothingRed))
            }
            Spacer(Modifier.height(4.dp))

            NavRailItem(
                icon = Icons.Default.Casino,
                label = "Ludo",
                selected = activeNav == DesktopNav.LUDO,
                badgeDot = hasLiveRoom,
                badgeDotColor = if (liveVoiceConnected) Color(0xFF16A34A) else palette.nothingRed,
                onClick = { onSelectNav(DesktopNav.LUDO) }
            )
            NavRailItem(
                icon = Icons.Default.ChatBubbleOutline,
                label = "Chats",
                selected = activeNav == DesktopNav.CHATS,
                badgeCount = unreadChatCount,
                onClick = { onSelectNav(DesktopNav.CHATS) }
            )
            NavRailItem(
                icon = Icons.Default.LibraryMusic,
                label = "Vault",
                selected = activeNav == DesktopNav.VAULT,
                badgeDot = isAudioPlaying,
                badgeDotColor = palette.nothingRed,
                onClick = { onSelectNav(DesktopNav.VAULT) }
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(onClick = onToggleTheme) {
                Icon(
                    if (darkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                    contentDescription = "Toggle theme",
                    tint = palette.inkSecondary
                )
            }
            IconButton(onClick = onToggleSound) {
                Icon(
                    if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = "Toggle sound",
                    tint = palette.inkSecondary
                )
            }
            if (isSignedIn) {
                IconButton(onClick = onSignOut) {
                    Icon(
                        Icons.AutoMirrored.Filled.Logout,
                        contentDescription = "Sign out",
                        tint = palette.inkSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun NavRailItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    badgeCount: Int = 0,
    badgeDot: Boolean = false,
    badgeDotColor: Color = Color.Unspecified,
    onClick: () -> Unit
) {
    val palette = LocalNothingPalette.current
    val resolvedDotColor = if (badgeDotColor == Color.Unspecified) palette.nothingRed else badgeDotColor
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) palette.nothingRedDim else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) palette.nothingRedText else palette.inkSecondary,
                modifier = Modifier.size(22.dp)
            )
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 8.dp, y = (-5).dp)
                        .clip(CircleShape)
                        .background(palette.nothingRed)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (badgeCount > 99) "99+" else badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = Color.White,
                        maxLines = 1
                    )
                }
            } else if (badgeDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 4.dp, y = (-2).dp)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(resolvedDotColor)
                )
            }
        }
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = if (selected) palette.nothingRedText else palette.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

