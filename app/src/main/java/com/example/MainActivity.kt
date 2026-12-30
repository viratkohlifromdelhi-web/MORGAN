package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import com.example.data.AccentPalette
import com.example.data.ActivityLogEvent
import com.example.data.ActivityLogger
import com.example.data.AppAuditLogger
import com.example.data.ChatRepository
import com.google.firebase.firestore.SetOptions
import com.example.data.FirebaseProvider
import com.example.data.FirebaseStartupState
import com.example.data.MorganChatTheme
import com.example.data.ThemeMode
import com.example.data.ThemePreferences
import com.example.data.ThemeSettings
import com.example.data.authStateFlow
import com.example.ui.AuthScreen
import com.example.ui.ChatWorkspaceViewModel
import com.example.ui.CompleteProfileScreen
import com.example.ui.MorganWorkspaceScreen
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.tasks.await
import com.example.ui.components.ScallopedStickerBadge
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.ProvideMorganFeedback
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.content.ContextCompat
import com.example.data.AppNotificationManager
import com.example.data.UpdateManager
import com.example.data.AppPreloader
import com.example.data.BackgroundDeliveryWorker
import com.example.data.MorganBackgroundSyncWorker
import com.example.data.MorganLiveSyncService
import com.example.data.NotificationWatcher
import com.example.data.PermissionHelper
import com.example.data.PushDiagnosticsStore
import com.example.data.ActiveChatTracker
import com.example.data.PushDispatcher
import com.example.ui.theme.NoirGradientAmber
import com.example.ui.theme.NoirGradientPurple
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface DeepLinkTarget {
    data class OpenChat(val chatId: String) : DeepLinkTarget
    data class OpenLudoRoom(val roomCode: String) : DeepLinkTarget
    data class OpenSnakesRoom(val roomCode: String) : DeepLinkTarget
    data class OpenChessRoom(val roomCode: String) : DeepLinkTarget
    data class OpenDotsRoom(val roomCode: String) : DeepLinkTarget
    data class OpenStrikePitchRoom(val roomCode: String) : DeepLinkTarget
    data class OpenTicTacToeRoom(val roomCode: String) : DeepLinkTarget
}

class MainActivity : ComponentActivity() {
    private val _pendingDeepLink = MutableStateFlow<DeepLinkTarget?>(null)
    private val pendingDeepLink: StateFlow<DeepLinkTarget?> = _pendingDeepLink.asStateFlow()
    private val _pendingSmartDeepLink = MutableStateFlow<String?>(null)
    private val pendingSmartDeepLink: StateFlow<String?> = _pendingSmartDeepLink.asStateFlow()
    private val _showSmartHistoryOverlay = MutableStateFlow(false)
    private val showSmartHistoryOverlay: StateFlow<Boolean> = _showSmartHistoryOverlay.asStateFlow()

    override fun onStart() {
        super.onStart()
        AppNotificationManager.setAppInForeground(true)
        ActiveChatTracker.onAppForegrounded(this)
        FirebaseProvider.wakeRealtimeDatabase(applicationContext)
    }

    override fun onResume() {
        super.onResume()
        AppNotificationManager.setAppInForeground(true)
        ActiveChatTracker.onAppForegrounded(this)
        FirebaseProvider.wakeRealtimeDatabase(applicationContext)
        runCatching {
            val appCtx = applicationContext
            AppNotificationManager.init(appCtx)
            com.example.notifications.RichNotificationRenderer.createSmartChannels(appCtx)
            com.example.notifications.RichNotificationRenderer.hydrateHighlightBridge(appCtx)
            val activeAuthUid = FirebaseProvider.getAuth(appCtx).getOrNull()?.currentUser?.uid
            val uid = activeAuthUid ?: PushDiagnosticsStore.getSavedUid(appCtx)
            if (!uid.isNullOrBlank()) {
                PushDispatcher.syncFcmTokenIfStale(appCtx, uid)
                com.example.data.ChatLockManager.startObserving(appCtx, uid)
            }
            if (!activeAuthUid.isNullOrBlank()) {
                lifecycleScope.launch(Dispatchers.IO) {
                    runCatching {
                        com.example.session.DeviceSessionManager.registerOrHeartbeatSession(
                            context = appCtx,
                            uid = activeAuthUid,
                            forceHeartbeat = false,
                            onRevoked = { revoked ->
                                lifecycleScope.launch(Dispatchers.IO) {
                                    com.example.session.DeviceSessionManager.performLocalRemoteLogoutCleanup(
                                        context = appCtx,
                                        reasonDeviceName = revoked.revokedByDeviceName
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onPause() {
        ActiveChatTracker.onAppBackgrounded(this)
        super.onPause()
    }

    override fun onStop() {
        AppNotificationManager.setAppInForeground(false)
        ActiveChatTracker.onAppBackgrounded(this)
        com.example.data.ChatLockManager.clearSessionUnlocks()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLink(intent)
        handleApprovedUpdateIntent(intent)
    }

    private fun handleApprovedUpdateIntent(source: Intent?) {
        if (source?.getBooleanExtra(AppNotificationManager.EXTRA_OPEN_APPROVED_UPDATE, false) != true) return
        source.removeExtra(AppNotificationManager.EXTRA_OPEN_APPROVED_UPDATE)
        runCatching { UpdateManager.openFromNotification() }
    }

    private fun extractDeepLink(intent: Intent?) {
        if (intent == null) return
        val chatId = intent.getStringExtra(AppNotificationManager.EXTRA_OPEN_CHAT_ID)?.trim().orEmpty()
        val ludoRoom = intent.getStringExtra(AppNotificationManager.EXTRA_OPEN_LUDO_ROOM)?.trim()?.uppercase().orEmpty()
        val snakesRoom = intent.getStringExtra(AppNotificationManager.EXTRA_OPEN_SNAKES_ROOM)?.trim()?.uppercase().orEmpty()
        val chessRoom = intent.getStringExtra(AppNotificationManager.EXTRA_OPEN_CHESS_ROOM)?.trim()?.uppercase().orEmpty()
        val dotsRoom = intent.getStringExtra(AppNotificationManager.EXTRA_OPEN_DOTS_ROOM)?.trim()?.uppercase().orEmpty()
        val strikeRoom = intent.getStringExtra(AppNotificationManager.EXTRA_OPEN_STRIKE_ROOM)?.trim()?.uppercase().orEmpty()
        val tttRoom = intent.getStringExtra(AppNotificationManager.EXTRA_OPEN_TICTACTOE_ROOM)?.trim()?.uppercase().orEmpty()
        val smartLink = intent.getStringExtra(
            com.example.notifications.RichNotificationRenderer.EXTRA_SMART_DEEP_LINK
        )?.trim()?.lowercase().orEmpty()
        val callIdExtra = intent.getStringExtra(AppNotificationManager.EXTRA_OPEN_CALL_ID)?.trim().orEmpty()
        if (callIdExtra.isNotBlank()) {
            intent.removeExtra(AppNotificationManager.EXTRA_OPEN_CALL_ID)
            intent.removeExtra(AppNotificationManager.EXTRA_OPEN_CALL_CHAT_ID)
            AppNotificationManager.cancelIncomingCallNotification(callIdExtra)
        }
        var handledDirectTarget = true
        when {
            tttRoom.isNotBlank() -> {
                _pendingDeepLink.value = DeepLinkTarget.OpenTicTacToeRoom(tttRoom)
                intent.removeExtra(AppNotificationManager.EXTRA_OPEN_TICTACTOE_ROOM)
            }
            strikeRoom.isNotBlank() -> {
                _pendingDeepLink.value = DeepLinkTarget.OpenStrikePitchRoom(strikeRoom)
                intent.removeExtra(AppNotificationManager.EXTRA_OPEN_STRIKE_ROOM)
            }
            chessRoom.isNotBlank() -> {
                _pendingDeepLink.value = DeepLinkTarget.OpenChessRoom(chessRoom)
                intent.removeExtra(AppNotificationManager.EXTRA_OPEN_CHESS_ROOM)
            }
            dotsRoom.isNotBlank() -> {
                _pendingDeepLink.value = DeepLinkTarget.OpenDotsRoom(dotsRoom)
                intent.removeExtra(AppNotificationManager.EXTRA_OPEN_DOTS_ROOM)
            }
            snakesRoom.isNotBlank() -> {
                _pendingDeepLink.value = DeepLinkTarget.OpenSnakesRoom(snakesRoom)
                intent.removeExtra(AppNotificationManager.EXTRA_OPEN_SNAKES_ROOM)
            }
            ludoRoom.isNotBlank() -> {
                _pendingDeepLink.value = DeepLinkTarget.OpenLudoRoom(ludoRoom)
                intent.removeExtra(AppNotificationManager.EXTRA_OPEN_LUDO_ROOM)
            }
            chatId.isNotBlank() -> {
                _pendingDeepLink.value = DeepLinkTarget.OpenChat(chatId)
                intent.removeExtra(AppNotificationManager.EXTRA_OPEN_CHAT_ID)
            }
            else -> handledDirectTarget = false
        }
        if (smartLink.isNotBlank()) {
            intent.removeExtra(com.example.notifications.RichNotificationRenderer.EXTRA_SMART_DEEP_LINK)
            if (!handledDirectTarget) {
                when (smartLink) {
                    "play_ludo" -> {
                        _showSmartHistoryOverlay.value = false
                        _pendingDeepLink.value = DeepLinkTarget.OpenLudoRoom("")
                    }
                    "play_ttt" -> {
                        _showSmartHistoryOverlay.value = false
                        _pendingDeepLink.value = DeepLinkTarget.OpenTicTacToeRoom("")
                    }
                    "play_chess" -> {
                        _showSmartHistoryOverlay.value = false
                        _pendingDeepLink.value = DeepLinkTarget.OpenChessRoom("")
                    }
                    "view_history" -> {
                        _pendingDeepLink.value = null
                        _showSmartHistoryOverlay.value = true
                    }
                    "open_chats" -> {
                        _showSmartHistoryOverlay.value = false
                        _pendingSmartDeepLink.value = "open_chats"
                    }
                    else -> {
                        _showSmartHistoryOverlay.value = false
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Branded Android 12+ splash screen (Espresso Dark + ic_morgan_fg); never blocks on network/Firestore.
        val launchScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        launchScreen.setOnExitAnimationListener { splash ->
            var removed = false
            val removeOnce = {
                if (!removed) {
                    removed = true
                    runCatching { splash.remove() }
                }
            }
            runCatching {
                val reduced = com.example.data.FeedbackManager.preferencesState.value.reduceMotionOverride ==
                    com.example.data.feedback.ReduceMotionPreference.REDUCE
                if (reduced || !android.animation.ValueAnimator.areAnimatorsEnabled()) {
                    removeOnce()
                } else {
                    splash.view.postDelayed({ removeOnce() }, 450L)
                    splash.view.animate()
                        .alpha(0f)
                        .scaleX(1.045f)
                        .scaleY(1.045f)
                        .setDuration(180L)
                        .setInterpolator(android.view.animation.DecelerateInterpolator())
                        .setListener(object : android.animation.AnimatorListenerAdapter() {
                            override fun onAnimationEnd(animation: android.animation.Animator) {
                                removeOnce()
                            }

                            override fun onAnimationCancel(animation: android.animation.Animator) {
                                removeOnce()
                            }
                        })
                        .start()
                }
            }.onFailure {
                removeOnce()
            }
        }

        // 1. MIUI-proof Safe-Boot check BEFORE Compose, Firebase, or loggers touch anything.
        val savedCrash = runCatching { CrashStore.readCrash(this) }.getOrNull()
        if (savedCrash != null) {
            showNativeCrashFallback(savedCrash)
            return
        }

        // Fast intent deep-link extraction only (in-memory); defer logger & channel setup off Main thread.
        runCatching { extractDeepLink(intent) }
        runCatching { handleApprovedUpdateIntent(intent) }
        val appCtx = applicationContext
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { ActivityLogger.bind(appCtx) }
            runCatching { AppAuditLogger.bind(appCtx) }
            runCatching { AppNotificationManager.init(appCtx) }
            runCatching { com.example.notifications.RichNotificationRenderer.createSmartChannels(appCtx) }
            runCatching { com.example.notifications.RichNotificationRenderer.hydrateHighlightBridge(appCtx) }
        }

        // 2. Guard edge-to-edge / window inset setup cleanly across Android 11-15+ and OEMs.
        runCatching {
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
            enableEdgeToEdge()
        }

        // 3. Wrap Compose startup in try/catch so even immediate onCreate errors display on-screen.
        try {
            setContent {
                val deepLink by pendingDeepLink.collectAsStateWithLifecycle()
                val smartDeepLink by pendingSmartDeepLink.collectAsStateWithLifecycle()
                val showHistoryOverlay by showSmartHistoryOverlay.collectAsStateWithLifecycle()
                MorganAppRoot(
                    pendingDeepLink = deepLink,
                    onDeepLinkConsumed = { _pendingDeepLink.value = null },
                    pendingSmartDeepLink = smartDeepLink,
                    onSmartDeepLinkConsumed = { _pendingSmartDeepLink.value = null },
                    showSmartHistoryOverlay = showHistoryOverlay,
                    onDismissSmartHistory = { _showSmartHistoryOverlay.value = false }
                )
            }
        } catch (t: Throwable) {
            CrashStore.saveCrash(this, Thread.currentThread().name, t)
            val report = CrashStore.readCrash(this) ?: SavedCrashReport(
                title = t::class.java.simpleName.ifBlank { "StartupError" },
                summary = t.localizedMessage ?: "Failed while starting Morgan.",
                stackTrace = android.util.Log.getStackTraceString(t),
                timestamp = ""
            )
            showNativeCrashFallback(report)
        }
    }

    /**
     * Pure native Android View fallback (zero Compose / Firebase / Material3 dependencies).
     * Runs directly inside MainActivity so MIUI / HyperOS cannot block it.
     */
    private fun showNativeCrashFallback(report: SavedCrashReport) {
        val dp = { value: Int ->
            TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value.toFloat(),
                resources.displayMetrics
            ).toInt()
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(AndroidColor.parseColor("#0B0B0F"))
            setPadding(dp(20), dp(48), dp(20), dp(28))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }

        val badgeView = TextView(this).apply {
            text = "SAFE-BOOT CRASH DIAGNOSTICS"
            setTextColor(AndroidColor.parseColor("#0B0B0F"))
            textSize = 11f
            setTypeface(Typeface.DEFAULT_BOLD)
            setPadding(dp(12), dp(5), dp(12), dp(5))
            background = GradientDrawable().apply {
                setColor(AndroidColor.parseColor("#D4FF33"))
                cornerRadius = dp(999).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }

        val titleView = TextView(this).apply {
            text = "Morgan hit a startup error (${report.title})"
            setTextColor(AndroidColor.parseColor("#F5F5FA"))
            textSize = 20f
            setTypeface(Typeface.DEFAULT_BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
        }

        val summaryView = TextView(this).apply {
            text = report.summary.ifBlank {
                "Tap Copy Error below to share the exact crash trace, or Clear & Retry App."
            }
            setTextColor(AndroidColor.parseColor("#A5A7B8"))
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
        }

        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
        }

        val copyButton = Button(this).apply {
            text = "Copy Error"
            isAllCaps = false
            setTextColor(AndroidColor.WHITE)
            setTypeface(Typeface.DEFAULT_BOLD)
            background = GradientDrawable().apply {
                setColor(AndroidColor.parseColor("#9B5DE5"))
                cornerRadius = dp(14).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                marginEnd = dp(10)
            }
            setOnClickListener {
                val cm = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("Morgan Crash Report", report.stackTrace))
                Toast.makeText(this@MainActivity, "Crash log copied", Toast.LENGTH_SHORT).show()
            }
        }

        val retryButton = Button(this).apply {
            text = "Clear & Retry App"
            isAllCaps = false
            setTextColor(AndroidColor.parseColor("#0B0B0F"))
            setTypeface(Typeface.DEFAULT_BOLD)
            background = GradientDrawable().apply {
                setColor(AndroidColor.parseColor("#FF9F1C"))
                cornerRadius = dp(14).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f)
            setOnClickListener {
                ActivityLogger.log(
                    eventType = ActivityLogEvent.CRASH_RECOVERED,
                    screen = "CrashFallback",
                    payload = mapOf("crashTitle" to report.title, "summary" to report.summary.take(180))
                )
                CrashStore.clearCrash(this@MainActivity)
                val relaunch = Intent(this@MainActivity, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
                startActivity(relaunch)
                finish()
            }
        }

        buttonRow.addView(copyButton)
        buttonRow.addView(retryButton)

        val scrollView = ScrollView(this).apply {
            isFillViewport = true
            background = GradientDrawable().apply {
                setColor(AndroidColor.parseColor("#16161F"))
                setStroke(dp(1), AndroidColor.parseColor("#2B2C3B"))
                cornerRadius = dp(16).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        val traceView = TextView(this).apply {
            text = report.stackTrace
            setTextColor(AndroidColor.parseColor("#E6E8F5"))
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }

        scrollView.addView(traceView)
        root.addView(badgeView)
        root.addView(titleView)
        root.addView(summaryView)
        root.addView(buttonRow)
        root.addView(scrollView)

        setContentView(root)
    }
}

@Composable
fun MorganAppRoot(
    pendingDeepLink: DeepLinkTarget? = null,
    onDeepLinkConsumed: () -> Unit = {},
    pendingSmartDeepLink: String? = null,
    onSmartDeepLinkConsumed: () -> Unit = {},
    showSmartHistoryOverlay: Boolean = false,
    onDismissSmartHistory: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val themePreferences = remember(context) { ThemePreferences(context.applicationContext) }
    LaunchedEffect(themePreferences) {
        themePreferences.migrateStaleGlobalThemeIfNeeded()
    }
    val themeSettings by themePreferences.settingsFlow.collectAsStateWithLifecycle(
        initialValue = ThemeSettings()
    )
    LaunchedEffect(themeSettings.themeMode) {
        com.example.ui.components.SessionHeaderManager.syncWithThemeMode(context, themeSettings.themeMode)
    }

    val firebaseState = remember(context) {
        FirebaseProvider.ensureInitialized(context.applicationContext)
    }

    val setThemeMode: (ThemeMode) -> Unit = { mode ->
        scope.launch { themePreferences.setThemeMode(mode) }
    }
    val cycleThemeMode: () -> Unit = {
        setThemeMode(themeSettings.themeMode.next())
    }
    val setChatTheme: (MorganChatTheme) -> Unit = { chatTheme ->
        scope.launch { themePreferences.setChatTheme(chatTheme) }
    }
    val cycleChatTheme: () -> Unit = {
        setChatTheme(themeSettings.effectiveChatTheme.next())
    }
    val setAccentPalette: (AccentPalette) -> Unit = { palette ->
        scope.launch { themePreferences.setAccentPalette(palette) }
    }
    val setOledPureBlack: (Boolean) -> Unit = { enabled ->
        scope.launch { themePreferences.setOledPureBlack(enabled) }
    }
    val setHeaderArtworkMode: (String) -> Unit = { mode ->
        scope.launch { themePreferences.setHeaderArtworkMode(mode) }
    }
    val setShowGlyphStrip: (Boolean) -> Unit = { enabled ->
        scope.launch { themePreferences.setShowGlyphStrip(enabled) }
    }
    val setGlyphAutoCycle: (Boolean) -> Unit = { enabled ->
        scope.launch { themePreferences.setGlyphAutoCycle(enabled) }
    }
    val setGlyphGreetingOnOpen: (Boolean) -> Unit = { enabled ->
        scope.launch { themePreferences.setGlyphGreetingOnOpen(enabled) }
    }
    val setGlyphAutoSwitchMode: (Boolean) -> Unit = { enabled ->
        scope.launch { themePreferences.setGlyphAutoSwitchMode(enabled) }
    }

    var autoRequestedPermissionsThisSession by rememberSaveable { mutableStateOf(false) }

    MorganTheme(themeSettings = themeSettings) {
        ProvideMorganFeedback {
            Surface(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize()) {
                when (firebaseState) {
                    is FirebaseStartupState.Unavailable -> {
                        FirebaseConfigMissingScreen(detail = firebaseState.reason)
                    }

                    FirebaseStartupState.Ready -> {
                        val authResult = remember(context) { FirebaseProvider.getAuth(context.applicationContext) }
                        val auth = authResult.getOrNull()
                        if (auth == null) {
                            FirebaseConfigMissingScreen(
                                detail = authResult.exceptionOrNull()?.localizedMessage
                                    ?: "Firebase Authentication could not be initialized."
                            )
                        } else {
                            val authFlow = remember(auth) { auth.authStateFlow() }
                            val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = auth.currentUser)
                            var forcedAuthBanner by rememberSaveable { mutableStateOf<String?>(null) }
                            remember(context) {
                                com.example.session.DeviceSessionManager.hydratePendingLogoutNotice(context.applicationContext)
                            }
                            val remoteLogoutNotice by com.example.session.DeviceSessionManager.pendingLogoutNotice.collectAsStateWithLifecycle()

                            val user = currentUser
                            if (user == null) {
                                LaunchedEffect(Unit) {
                                    withFrameNanos { }
                                    runCatching { (context as? ComponentActivity)?.reportFullyDrawn() }
                                    launch(Dispatchers.IO) {
                                        App.clearCachedSessionUid(context.applicationContext)
                                        MorganLiveSyncService.stop(context.applicationContext, clearSavedUser = true)
                                        BackgroundDeliveryWorker.cancelPeriodicFallback(context.applicationContext)
                                        MorganBackgroundSyncWorker.cancelPeriodicSync(context.applicationContext)
                                        NotificationWatcher.stop(
                                            clearPersistedWatermarks = true,
                                            context = context.applicationContext
                                        )
                                        AppPreloader.clearOnSignOut(context.applicationContext)
                                        ActiveChatTracker.clearOnSignOut(context.applicationContext)
                                    }
                                }
                                AuthScreen(
                                    forcedSignOutMessage = forcedAuthBanner,
                                    onDismissForcedMessage = { forcedAuthBanner = null },
                                    remoteLogoutNotice = remoteLogoutNotice,
                                    onDismissRemoteLogoutNotice = {
                                        com.example.session.DeviceSessionManager.clearPendingLogoutNotice(context.applicationContext)
                                    },
                                    onAuthSuccess = { signedInUid, _ ->
                                        forcedAuthBanner = null
                                        val appCtx = context.applicationContext
                                        scope.launch(Dispatchers.IO) {
                                            runCatching {
                                                com.example.session.DeviceSessionManager.prepareForFreshSignIn(
                                                    context = appCtx,
                                                    uid = signedInUid
                                                )
                                            }
                                        }
                                    }
                                )
                            } else {
                                val uid = user.uid
                                key(uid) {
                                    val firestoreResult = remember(context, uid) {
                                        FirebaseProvider.getFirestore(context.applicationContext)
                                    }
                                    val firestore = firestoreResult.getOrNull()
                                    if (firestore == null) {
                                        FirebaseConfigMissingScreen(
                                            detail = firestoreResult.exceptionOrNull()?.localizedMessage
                                                ?: "Cloud Firestore could not be initialized."
                                        )
                                    } else {
                                        val workspaceViewModel: ChatWorkspaceViewModel = viewModel(
                                            key = uid,
                                            factory = viewModelFactory {
                                                initializer {
                                                    ChatWorkspaceViewModel(
                                                        repository = ChatRepository(firestore, auth),
                                                        currentUserId = uid
                                                    )
                                                }
                                            }
                                        )

                                        // Live Deleted-Account Watchdog: deferred slightly past Frame 1 so startup is zero-blocking.
                                        var watchdogArmed by remember(uid) { mutableStateOf(false) }
                                        androidx.compose.runtime.DisposableEffect(uid, firestore, watchdogArmed) {
                                            if (!watchdogArmed || com.example.admin.SuperAdminIdentity.isPrimarySuperAdminAuth(user)) {
                                                onDispose { }
                                            } else {
                                                val reg = firestore.collection("deletedAccounts")
                                                    .document(uid)
                                                    .addSnapshotListener { snapshot, error ->
                                                        if (error == null && snapshot != null && snapshot.exists()) {
                                                            scope.launch {
                                                                runCatching {
                                                                    FirebaseProvider.getRealtimeDatabase(context.applicationContext)
                                                                        .getOrNull()
                                                                        ?.getReference("status")
                                                                        ?.child(uid)
                                                                        ?.removeValue()
                                                                }
                                                                runCatching { user.delete() }
                                                                forcedAuthBanner = "This account was removed by an administrator."
                                                                runCatching { auth.signOut() }
                                                            }
                                                        }
                                                    }
                                                onDispose { reg.remove() }
                                            }
                                        }

                                        // Lightweight single-document revocation listener on users/{uid}/sessions/{currentSessionId}.
                                        // Never touches HomeScreen's conversationListFlow.
                                        androidx.compose.runtime.DisposableEffect(uid, firestore, watchdogArmed) {
                                            if (!watchdogArmed) {
                                                onDispose { }
                                            } else {
                                                val appCtx = context.applicationContext
                                                val reg = com.example.session.DeviceSessionManager.observeCurrentSessionRevocation(
                                                    context = appCtx,
                                                    uid = uid,
                                                    onRevoked = { revoked ->
                                                        scope.launch(Dispatchers.IO) {
                                                            com.example.session.DeviceSessionManager.performLocalRemoteLogoutCleanup(
                                                                context = appCtx,
                                                                reasonDeviceName = revoked.revokedByDeviceName
                                                            )
                                                        }
                                                    }
                                                )
                                                onDispose { runCatching { reg?.remove() } }
                                            }
                                        }

                                        // Stage-1 instant fast index hydration immediately on IO;
                                        // paint Frame 1 from chats_index.json, call reportFullyDrawn(),
                                        // then wait for main-thread idle + 350ms before starting live
                                        // Firestore/RTDB listeners, FCM sync, and WorkManager on Dispatchers.IO.
                                        LaunchedEffect(uid) {
                                            val appCtx = context.applicationContext
                                            val initialName = user.displayName.orEmpty().ifBlank {
                                                user.email?.substringBefore("@").orEmpty()
                                            }
                                            val ioErrorHandler = kotlinx.coroutines.CoroutineExceptionHandler { _, err ->
                                                android.util.Log.w("MainActivity", "Deferred startup sync error: ${err.message}")
                                            }
                                            // Enforce cached remote-logout revocation BEFORE loading chats or starting live listeners
                                            val cachedRevoked = runCatching {
                                                com.example.session.DeviceSessionManager.checkCachedRevocation(appCtx, uid)
                                            }.getOrNull()
                                            if (cachedRevoked != null) {
                                                com.example.session.DeviceSessionManager.performLocalRemoteLogoutCleanup(
                                                    context = appCtx,
                                                    reasonDeviceName = cachedRevoked.revokedByDeviceName
                                                )
                                                return@LaunchedEffect
                                            }

                                            // Stage 1: tiny chats_index.json on IO immediately
                                            AppPreloader.hydrateFastChatIndexAsync(appCtx, uid)
                                            launch(Dispatchers.IO + ioErrorHandler) {
                                                App.saveCachedSessionUid(appCtx, uid)
                                                PushDiagnosticsStore.saveCurrentUser(appCtx, uid, initialName)
                                                com.example.notifications.UserActivityTracker.recordAppOpen(
                                                    context = appCtx,
                                                    uid = uid,
                                                    displayName = initialName
                                                )
                                            }

                                            // Dismiss Android splash & report fully drawn right after Frame 1 paints
                                            withFrameNanos { }
                                            runCatching { (context as? ComponentActivity)?.reportFullyDrawn() }

                                            // Begin critical listeners immediately after the first frame.
                                            FirebaseProvider.wakeRealtimeDatabase(appCtx)
                                            workspaceViewModel.startRealtimeSync()
                                            watchdogArmed = true
                                            com.example.ui.awaitFirstFrameAndIdle()
                                            launch(Dispatchers.IO + ioErrorHandler) {
                                                // Validate cached Firebase Auth token (auto-refreshes only if expired) to recover cleanly from long inactivity
                                                try {
                                                    user.getIdToken(false).await()
                                                } catch (authErr: Exception) {
                                                    val isExpiredOrRevoked =
                                                        authErr is FirebaseAuthInvalidUserException ||
                                                            authErr is FirebaseAuthInvalidCredentialsException ||
                                                            authErr.message?.contains("TOKEN_EXPIRED", ignoreCase = true) == true ||
                                                            authErr.message?.contains("USER_DISABLED", ignoreCase = true) == true ||
                                                            authErr.message?.contains("USER_NOT_FOUND", ignoreCase = true) == true
                                                    if (isExpiredOrRevoked) {
                                                        android.util.Log.w("MainActivity", "Stale/revoked Firebase Auth session detected; signing out cleanly.")
                                                        runCatching { App.clearCachedSessionUid(appCtx) }
                                                        runCatching { AppPreloader.clearOnSignOut(appCtx) }
                                                        runCatching { ActiveChatTracker.clearOnSignOut(appCtx) }
                                                        forcedAuthBanner = "Your session expired after inactivity. Please sign in again."
                                                        runCatching { auth.signOut() }
                                                        return@launch
                                                    }
                                                }

                                                // Check remote session revocation on launch/reconnect and register/heartbeat if active
                                                val sessionResult = runCatching {
                                                    com.example.session.DeviceSessionManager.registerOrHeartbeatSession(
                                                        context = appCtx,
                                                        uid = uid,
                                                        forceHeartbeat = false,
                                                        onRevoked = { revoked ->
                                                            scope.launch(Dispatchers.IO) {
                                                                com.example.session.DeviceSessionManager.performLocalRemoteLogoutCleanup(
                                                                    context = appCtx,
                                                                    reasonDeviceName = revoked.revokedByDeviceName
                                                                )
                                                            }
                                                        }
                                                    )
                                                }.getOrNull()
                                                if (sessionResult?.getOrNull()?.statusEnum == com.example.session.DeviceSessionStatus.REVOKED) {
                                                    return@launch
                                                }

                                                runCatching { com.example.data.VoiceCallManager.init(appCtx) }
                                                // Keep initial user interaction completely free of secondary service/WorkManager contention
                                                delay(1_200L)
                                                AppNotificationManager.cancelLiveSyncNotification(appCtx)
                                                NotificationWatcher.start(appCtx, uid)
                                                MorganLiveSyncService.start(appCtx, uid)
                                                PushDispatcher.syncFcmToken(appCtx, uid, initialName)
                                                BackgroundDeliveryWorker.schedulePeriodicFallback(appCtx)
                                                MorganBackgroundSyncWorker.schedulePeriodicSync(appCtx)

                                                // Auto-heal Super Admin role document in Firestore so rules checking role == 'super_admin' always pass
                                                if (com.example.admin.SuperAdminIdentity.isPrimarySuperAdminAuth(user)) {
                                                    runCatching {
                                                        firestore.collection("users")
                                                            .document(uid)
                                                            .set(
                                                                mapOf(
                                                                    "uid" to uid,
                                                                    "role" to "super_admin",
                                                                    "isSuperAdmin" to true,
                                                                    "isAdmin" to true
                                                                ),
                                                                SetOptions.merge()
                                                            )
                                                    }
                                                }
                                                ActivityLogger.log(
                                                    eventType = ActivityLogEvent.APP_OPEN,
                                                    screen = "Workspace",
                                                    uidOverride = uid,
                                                    dbOverride = firestore
                                                )
                                                ActivityLogger.recordUserFootprint(
                                                    uid = uid,
                                                    lastScreen = "Workspace",
                                                    dbOverride = firestore
                                                )
                                                com.example.data.LocationHelper.syncForegroundLocationIfPermitted(
                                                    context = appCtx,
                                                    db = firestore,
                                                    uid = uid
                                                )

                                                // Run throttled delta-only background sync after user settles (~3.2s)
                                                delay(1_800L)
                                                AppPreloader.startPreload(appCtx, uid)
                                            }
                                        }

                                        val profileGateStatus by workspaceViewModel.profileGateStatus.collectAsStateWithLifecycle()
                                        val sequentialPermissionsLauncher = rememberLauncherForActivityResult(
                                            contract = ActivityResultContracts.RequestMultiplePermissions()
                                        ) { results ->
                                            val appCtx = context.applicationContext
                                            if (results.containsKey(Manifest.permission.POST_NOTIFICATIONS)) {
                                                PermissionHelper.markNotificationRuntimePrompted(appCtx)
                                            }
                                            if (results.containsKey(Manifest.permission.RECORD_AUDIO)) {
                                                PermissionHelper.markMicRuntimePrompted(appCtx)
                                            }
                                            if (results.containsKey(Manifest.permission.CAMERA)) {
                                                PermissionHelper.markCameraRuntimePrompted(appCtx)
                                            }
                                            if (!PermissionHelper.isBatteryUnrestricted(appCtx) &&
                                                !PermissionHelper.hasPromptedBatteryAutoOnce(appCtx)
                                            ) {
                                                PermissionHelper.markBatteryAutoPrompted(appCtx)
                                                PermissionHelper.requestBatteryUnrestricted(context)
                                            }
                                        }

                                        LaunchedEffect(uid, profileGateStatus) {
                                            if (profileGateStatus != com.example.ui.ProfileGateStatus.COMPLETE ||
                                                autoRequestedPermissionsThisSession
                                            ) {
                                                return@LaunchedEffect
                                            }
                                            autoRequestedPermissionsThisSession = true
                                            delay(350L)
                                            val appCtx = context.applicationContext
                                            val missingRuntime = PermissionHelper.missingRequiredRuntimePermissions(appCtx)
                                            if (missingRuntime.isNotEmpty()) {
                                                if (Manifest.permission.POST_NOTIFICATIONS in missingRuntime) {
                                                    PermissionHelper.markNotificationRuntimePrompted(appCtx)
                                                }
                                                if (Manifest.permission.RECORD_AUDIO in missingRuntime) {
                                                    PermissionHelper.markMicRuntimePrompted(appCtx)
                                                }
                                                if (Manifest.permission.CAMERA in missingRuntime) {
                                                    PermissionHelper.markCameraRuntimePrompted(appCtx)
                                                }
                                                sequentialPermissionsLauncher.launch(missingRuntime)
                                            } else if (!PermissionHelper.isBatteryUnrestricted(appCtx) &&
                                                !PermissionHelper.hasPromptedBatteryAutoOnce(appCtx)
                                            ) {
                                                PermissionHelper.markBatteryAutoPrompted(appCtx)
                                                PermissionHelper.requestBatteryUnrestricted(context)
                                            }
                                        }

                                        when (profileGateStatus) {
                                            com.example.ui.ProfileGateStatus.CHECKING -> {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .background(MaterialTheme.colorScheme.background),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    com.example.ui.theme.MorganLaunchSignature()
                                                }
                                            }

                                            com.example.ui.ProfileGateStatus.INCOMPLETE -> {
                                                CompleteProfileScreen(
                                                    viewModel = workspaceViewModel,
                                                    firebaseAuthEmail = user.email,
                                                    onDone = {
                                                        // profileGateStatus flips to COMPLETE automatically upon save
                                                    }
                                                )
                                            }

                                            com.example.ui.ProfileGateStatus.COMPLETE -> {
                                                LaunchedEffect(pendingSmartDeepLink) {
                                                    if (pendingSmartDeepLink == "open_chats") {
                                                        workspaceViewModel.selectChat(null)
                                                        onSmartDeepLinkConsumed()
                                                    }
                                                }
                                                MorganWorkspaceScreen(
                                                    viewModel = workspaceViewModel,
                                                    themeSettings = themeSettings,
                                                    onSelectThemeMode = setThemeMode,
                                                    onCycleTheme = cycleThemeMode,
                                                    onSelectChatTheme = setChatTheme,
                                                    onCycleChatTheme = cycleChatTheme,
                                                    onSelectAccentPalette = setAccentPalette,
                                                    onToggleOledPureBlack = setOledPureBlack,
                                                    onSelectHeaderArtwork = setHeaderArtworkMode,
                                                    onToggleShowGlyphStrip = setShowGlyphStrip,
                                                    onToggleGlyphAutoCycle = setGlyphAutoCycle,
                                                    onToggleGlyphGreetingOnOpen = setGlyphGreetingOnOpen,
                                                    onToggleGlyphAutoSwitchMode = setGlyphAutoSwitchMode,
                                                    pendingDeepLink = pendingDeepLink,
                                                    onDeepLinkConsumed = onDeepLinkConsumed
                                                )
                                                if (showSmartHistoryOverlay) {
                                                    androidx.compose.ui.window.Dialog(
                                                        onDismissRequest = onDismissSmartHistory,
                                                        properties = androidx.compose.ui.window.DialogProperties(
                                                            usePlatformDefaultWidth = false,
                                                            decorFitsSystemWindows = false
                                                        )
                                                    ) {
                                                        com.example.history.GameHistoryScreen(
                                                            onBack = onDismissSmartHistory,
                                                            initialFocusPlayerUid = uid,
                                                            modifier = Modifier.fillMaxWidth()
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

                // Activity-level 1-on-1 DM Call Signaling (never mutates activeChatId on incoming ring)
                val callAuth = remember(context) {
                    com.example.data.FirebaseProvider.getAuth(context.applicationContext).getOrNull()
                }
                val callAuthFlow = remember(callAuth) {
                    callAuth?.authStateFlow() ?: kotlinx.coroutines.flow.flowOf(null)
                }
                val callAuthUser by callAuthFlow.collectAsStateWithLifecycle(initialValue = callAuth?.currentUser)
                val callUid = callAuthUser?.uid
                val callDisplayName = callAuthUser?.displayName?.takeIf { it.isNotBlank() } ?: "Morgan Friend"
                androidx.compose.runtime.LaunchedEffect(callUid) {
                    com.example.call.CallSignalingRepository.startObserving(context.applicationContext, callUid)
                }
                val incomingCall by com.example.call.CallSignalingRepository.incomingCall.collectAsStateWithLifecycle()
                val activeCall by com.example.call.CallSignalingRepository.activeCall.collectAsStateWithLifecycle()
                val isCallMinimized by com.example.call.CallSignalingRepository.isMinimized.collectAsStateWithLifecycle()

                activeCall?.let { session ->
                    com.example.call.DmVideoCallScreen(
                        session = session,
                        myUid = callUid.orEmpty(),
                        isMinimized = isCallMinimized,
                        onSetMinimized = { com.example.call.CallSignalingRepository.setMinimized(it) },
                        onEndCall = { com.example.call.CallSignalingRepository.endActiveCall(context.applicationContext) }
                    )
                }

                com.example.call.DmIncomingCallOverlay(
                    session = incomingCall,
                    onDecline = { session -> com.example.call.CallSignalingRepository.declineIncomingCall(session) },
                    onAcceptAudio = { session, startMuted ->
                        callUid?.let { uid ->
                            com.example.call.CallSignalingRepository.acceptIncomingCall(
                                context = context.applicationContext,
                                session = session,
                                myUid = uid,
                                myName = callDisplayName,
                                withVideo = false,
                                startMuted = startMuted
                            )
                        }
                    },
                    onAcceptVideo = { session, startMuted, withVideo ->
                        callUid?.let { uid ->
                            com.example.call.CallSignalingRepository.acceptIncomingCall(
                                context = context.applicationContext,
                                session = session,
                                myUid = uid,
                                myName = callDisplayName,
                                withVideo = withVideo,
                                startMuted = startMuted
                            )
                        }
                    }
                )
            }
        }
        }
    }
}

@Composable
private fun FirebaseConfigMissingScreen(
    detail: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp)
            .testTag("firebase_config_missing_screen"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ScallopedStickerBadge(
                    label = stringResource(R.string.startup_firebase_missing_badge),
                    compact = true
                )
                Icon(
                    imageVector = Icons.Rounded.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = stringResource(R.string.startup_firebase_missing_title),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.startup_firebase_missing_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.startup_firebase_missing_steps),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(14.dp)
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
