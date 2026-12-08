package com.example

import android.os.Bundle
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
import com.example.data.AccentPalette
import com.example.data.ChatRepository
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
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MorganAppRoot()
        }
    }
}

@Composable
fun MorganAppRoot() {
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

    MorganTheme(themeSettings = themeSettings) {
        Surface(modifier = Modifier.fillMaxSize()) {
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
                        var pendingOnboardingUid by rememberSaveable { mutableStateOf<String?>(null) }

                        val user = currentUser
                        if (user == null) {
                            AuthScreen(
                                themeMode = themeSettings.themeMode,
                                onCycleTheme = cycleThemeMode,
                                onAuthSuccess = { uid, isNewSignup ->
                                    if (isNewSignup) {
                                        pendingOnboardingUid = uid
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
                                    if (pendingOnboardingUid == uid) {
                                        CompleteProfileScreen(
                                            viewModel = workspaceViewModel,
                                            onDone = { pendingOnboardingUid = null }
                                        )
                                    } else {
                                        MorganWorkspaceScreen(
                                            viewModel = workspaceViewModel,
                                            themeSettings = themeSettings,
                                            onSelectThemeMode = setThemeMode,
                                            onCycleTheme = cycleThemeMode,
                                            onSelectAccentPalette = setAccentPalette,
                                            onToggleOledPureBlack = setOledPureBlack,
                                            onCycleChatWallpaper = cycleChatWallpaper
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
