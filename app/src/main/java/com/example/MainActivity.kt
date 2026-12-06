package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AccentPalette
import com.example.data.ChatRepository
import com.example.data.ThemeMode
import com.example.data.ThemePreferences
import com.example.data.ThemeSettings
import com.example.data.authStateFlow
import com.example.ui.AuthScreen
import com.example.ui.ChatWorkspaceViewModel
import com.example.ui.CompleteProfileScreen
import com.example.ui.MorganWorkspaceScreen
import com.example.ui.theme.MorganTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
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

    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var pendingOnboardingUid by rememberSaveable { mutableStateOf<String?>(null) }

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
                    val workspaceViewModel: ChatWorkspaceViewModel = viewModel(
                        key = uid,
                        factory = viewModelFactory {
                            initializer {
                                val app = checkNotNull(this[APPLICATION_KEY]) {
                                    "APPLICATION_KEY missing from CreationExtras"
                                }
                                val db = ChatRepository.createConfiguredFirestore(app)
                                ChatWorkspaceViewModel(
                                    repository = ChatRepository(db),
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
