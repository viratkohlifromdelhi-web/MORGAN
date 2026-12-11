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
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.runtime.LaunchedEffect
import com.example.data.AccentPalette
import com.example.data.ActivityLogEvent
import com.example.data.ActivityLogger
import com.example.data.AppAuditLogger
import com.example.data.ChatRepository
import com.google.firebase.firestore.SetOptions
import com.example.data.FirebaseProvider
import com.example.data.FirebaseStartupState
import com.example.data.ThemeMode
import com.example.data.ThemePreferences
import com.example.data.ThemeSettings
import com.example.data.authStateFlow
import com.example.ui.AuthScreen
import com.example.ui.ChatWorkspaceViewModel
import com.example.ui.CompleteProfileScreen
import com.example.ui.MorganWorkspaceScreen
import com.example.ui.components.ScallopedStickerBadge
import com.example.ui.theme.MorganTheme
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.content.ContextCompat
import com.example.data.AppNotificationManager
import com.example.data.AppPreloader
import com.example.data.NotificationWatcher
import com.example.ui.theme.NoirGradientAmber
import com.example.ui.theme.NoirGradientPurple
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
}

class MainActivity : ComponentActivity() {
    private val _pendingDeepLink = MutableStateFlow<DeepLinkTarget?>(null)
    private val pendingDeepLink: StateFlow<DeepLinkTarget?> = _pendingDeepLink.asStateFlow()

    override fun onStart() {
        super.onStart()
        AppNotificationManager.setAppInForeground(true)
    }

    override fun onStop() {
        AppNotificationManager.setAppInForeground(false)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLink(intent)
    }

    private fun extractDeepLink(intent: Intent?) {
        if (intent == null) return
        val chatId = intent.getStringExtra(AppNotificationManager.EXTRA_OPEN_CHAT_ID)?.trim().orEmpty()
        val ludoRoom = intent.getStringExtra(AppNotificationManager.EXTRA_OPEN_LUDO_ROOM)?.trim()?.uppercase().orEmpty()
        val snakesRoom = intent.getStringExtra(AppNotificationManager.EXTRA_OPEN_SNAKES_ROOM)?.trim()?.uppercase().orEmpty()
        val chessRoom = intent.getStringExtra(AppNotificationManager.EXTRA_OPEN_CHESS_ROOM)?.trim()?.uppercase().orEmpty()
        val dotsRoom = intent.getStringExtra(AppNotificationManager.EXTRA_OPEN_DOTS_ROOM)?.trim()?.uppercase().orEmpty()
        when {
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
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ActivityLogger.bind(this)
        AppAuditLogger.bind(this)
        AppNotificationManager.init(this)
        com.example.data.FeedbackManager.init(applicationContext)
        extractDeepLink(intent)

        // 1. MIUI-proof Safe-Boot check BEFORE Compose or Firebase touches anything.
        val savedCrash = CrashStore.readCrash(this)
        if (savedCrash != null) {
            showNativeCrashFallback(savedCrash)
            return
        }

        // 2. Guard edge-to-edge / window inset setup cleanly for MIUI Android 11-13 devices.
        runCatching { enableEdgeToEdge() }

        // 3. Wrap Compose startup in try/catch so even immediate onCreate errors display on-screen.
        try {
            setContent {
                val deepLink by pendingDeepLink.collectAsStateWithLifecycle()
                MorganAppRoot(
                    pendingDeepLink = deepLink,
                    onDeepLinkConsumed = { _pendingDeepLink.value = null }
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
    onDeepLinkConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val themePreferences = remember(context) { ThemePreferences(context.applicationContext) }
    val themeSettings by themePreferences.settingsFlow.collectAsStateWithLifecycle(
        initialValue = ThemeSettings()
    )

    val firebaseState = remember(context) {
        FirebaseProvider.ensureInitialized(context.applicationContext)
    }

    val setThemeMode: (ThemeMode) -> Unit = { mode ->
        scope.launch { themePreferences.setThemeMode(mode) }
    }
    val cycleThemeMode: () -> Unit = {
        setThemeMode(themeSettings.themeMode.next())
    }
    val setAccentPalette: (AccentPalette) -> Unit = { palette ->
        scope.launch { themePreferences.setAccentPalette(palette) }
    }
    val setOledPureBlack: (Boolean) -> Unit = { enabled ->
        scope.launch { themePreferences.setOledPureBlack(enabled) }
    }
    val cycleChatWallpaper: () -> Unit = {
        scope.launch { themePreferences.setChatWallpaper(themeSettings.chatWallpaper.next()) }
    }

    // One-time Obsidian Startup Permissions prompt (Notifications + Mic/Bluetooth; Photo Picker needs zero permissions)
    val startupPrefs = remember(context) {
        context.applicationContext.getSharedPreferences("morgan_startup_prefs", Context.MODE_PRIVATE)
    }
    val permissionsToRequest = remember {
        buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }
    }
    var showStartupPermissionModal by rememberSaveable {
        val alreadyPrompted = startupPrefs.getBoolean("startup_permissions_prompted", false)
        val allGranted = permissionsToRequest.all { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
        mutableStateOf(!alreadyPrompted && !allGranted)
    }
    val startupPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        startupPrefs.edit().putBoolean("startup_permissions_prompted", true).apply()
        showStartupPermissionModal = false
    }

    MorganTheme(themeSettings = themeSettings) {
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

                            val user = currentUser
                            if (user == null) {
                                LaunchedEffect(Unit) {
                                    NotificationWatcher.stop()
                                    AppPreloader.clearOnSignOut()
                                }
                                AuthScreen(
                                    themeMode = themeSettings.themeMode,
                                    onCycleTheme = cycleThemeMode,
                                    forcedSignOutMessage = forcedAuthBanner,
                                    onDismissForcedMessage = { forcedAuthBanner = null },
                                    onAuthSuccess = { _, _ ->
                                        forcedAuthBanner = null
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
                                        // Live Deleted-Account Watchdog: immediately kicks non-admin users if deleted by Super Admin.
                                        androidx.compose.runtime.DisposableEffect(uid, firestore) {
                                            if (com.example.admin.SuperAdminIdentity.isPrimarySuperAdminAuth(user)) {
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

                                        // Start background real-time notifications + aggressive disk preloading right on sign-in
                                        LaunchedEffect(uid) {
                                            NotificationWatcher.start(context.applicationContext, uid)
                                            AppPreloader.startPreload(context.applicationContext, uid)
                                            // Auto-heal Super Admin role document in Firestore so rules checking role == 'super_admin' always pass
                                            val emailLower = user.email?.trim()?.lowercase().orEmpty()
                                            val isAdityaAuth = com.example.admin.SuperAdminIdentity.isPrimarySuperAdminAuth(user) ||
                                                emailLower == com.example.admin.SuperAdminIdentity.SUPER_ADMIN_EMAIL ||
                                                emailLower.substringBefore("@") == com.example.admin.SuperAdminIdentity.SUPER_ADMIN_USERNAME
                                            if (isAdityaAuth) {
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
                                        }

                                        val preloadProgress by AppPreloader.preloadProgress.collectAsStateWithLifecycle()
                                        val isInitialCacheReady by AppPreloader.isInitialCacheReady.collectAsStateWithLifecycle()
                                        var coldStartVeilExpired by remember(uid) { mutableStateOf(isInitialCacheReady) }
                                        LaunchedEffect(uid, isInitialCacheReady) {
                                            if (isInitialCacheReady) {
                                                coldStartVeilExpired = true
                                            } else {
                                                delay(1_200L)
                                                coldStartVeilExpired = true
                                            }
                                        }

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
                                        Box(modifier = Modifier.fillMaxSize()) {
                                            MorganWorkspaceScreen(
                                                viewModel = workspaceViewModel,
                                                themeSettings = themeSettings,
                                                onSelectThemeMode = setThemeMode,
                                                onCycleTheme = cycleThemeMode,
                                                onSelectAccentPalette = setAccentPalette,
                                                onToggleOledPureBlack = setOledPureBlack,
                                                onCycleChatWallpaper = cycleChatWallpaper,
                                                pendingDeepLink = pendingDeepLink,
                                                onDeepLinkConsumed = onDeepLinkConsumed
                                            )

                                            // Brief cold-start hydration veil (max 1.2s, skipped immediately when cache is warm)
                                            AnimatedVisibility(
                                                visible = !coldStartVeilExpired && !isInitialCacheReady,
                                                enter = fadeIn(),
                                                exit = fadeOut()
                                            ) {
                                                val colors = MorganTheme.colors
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .background(colors.canvas.copy(alpha = 0.96f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Column(
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.spacedBy(14.dp),
                                                        modifier = Modifier.padding(horizontal = 36.dp)
                                                    ) {
                                                        com.example.ui.components.MorganMonogramMark(size = 54.dp)
                                                        Text(
                                                            text = "Morgan",
                                                            style = MaterialTheme.typography.headlineMedium.copy(
                                                                fontWeight = FontWeight.Bold
                                                            ),
                                                            color = colors.textPrimary
                                                        )
                                                        LinearProgressIndicator(
                                                            progress = { preloadProgress.coerceIn(0.15f, 1f) },
                                                            color = colors.primary,
                                                            trackColor = colors.surfaceElevated,
                                                            modifier = Modifier
                                                                .width(180.dp)
                                                                .height(4.dp)
                                                                .clip(CircleShape)
                                                        )
                                                        Text(
                                                            text = "Syncing your chats & arena…",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = colors.textSecondary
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

                // Editorial Startup Permissions Overlay (shown once on first launch)
                if (showStartupPermissionModal) {
                    MorganStartupPermissionsModal(
                        onAllowAll = {
                            startupPermissionsLauncher.launch(permissionsToRequest.toTypedArray())
                        },
                        onContinueLater = {
                            startupPrefs.edit().putBoolean("startup_permissions_prompted", true).apply()
                            showStartupPermissionModal = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MorganStartupPermissionsModal(
    onAllowAll: () -> Unit,
    onContinueLater: () -> Unit
) {
    val colors = MorganTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.68f))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp)
            .testTag("startup_permissions_modal"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = colors.surface,
            shadowElevation = 16.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    com.example.ui.components.MorganMonogramMark(size = 40.dp)
                    Column {
                        Text(
                            text = "Set Up Morgan",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Live alerts & crystal-clear voice",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                    }
                }

                Text(
                    text = "Enable live alerts and voice chat once so messages, Ludo invites, and party audio work seamlessly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )

                StartupPermissionRow(
                    icon = Icons.Rounded.NotificationsActive,
                    tint = colors.accentGold,
                    title = "Live Chat & Ludo Alerts",
                    subtitle = "Instant notifications when friends message you or invite you to a Ludo room."
                )
                StartupPermissionRow(
                    icon = Icons.Rounded.Mic,
                    tint = colors.primary,
                    title = "Low-Latency Voice Chat",
                    subtitle = "Microphone & Bluetooth audio for live Chat and Ludo voice rooms."
                )
                StartupPermissionRow(
                    icon = Icons.Rounded.PhotoLibrary,
                    tint = colors.secondary,
                    title = "Private Photo Sharing",
                    subtitle = "Uses Android's built-in Photo Picker — no full gallery permission needed."
                )

                Spacer(modifier = Modifier.height(4.dp))

                com.example.ui.components.MorganPillButton(
                    text = "Allow Permissions",
                    onClick = onAllowAll,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("startup_permissions_allow_button")
                )

                TextButton(
                    onClick = onContinueLater,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("startup_permissions_continue_button")
                ) {
                    Text(
                        text = "Continue",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun StartupPermissionRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String
) {
    val colors = MorganTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceElevated)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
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
