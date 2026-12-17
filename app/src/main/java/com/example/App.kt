package com.example

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Process
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.example.data.ActiveChatTracker
import com.example.data.AppLifecycleTracker
import com.example.data.AppNotificationManager
import com.example.data.AppPreloader
import com.example.data.FeedbackManager
import com.example.data.FirebaseProvider
import com.example.data.MorganLiveSyncService
import com.example.data.NetworkMonitor
import com.example.data.NotificationWatcher
import com.example.data.PushDiagnosticsStore
import com.example.data.PushDispatcher
import com.example.data.VoiceCallManager
import com.example.ludo.LudoBoardThemePrefs
import com.example.ui.components.MorganGifImageLoader
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * Ultra-thin, cold-start optimized Application entry point (< 30 ms on Main thread).
 *
 * - Keeps ONLY instant essentials on the Main thread: crash handler, `FirebaseProvider.ensureInitialized`,
 *   `PushDispatcher.bindContext`, and `AppLifecycleTracker.init`.
 * - Coil `ImageLoaderFactory` is strictly lazy (`newImageLoader()` only runs on first image request).
 * - Moves NotificationChannels, NetworkMonitor, FCM auto-init, theme prefs, lightweight haptics,
 *   and Stage-1 fast `chats_index.json` hydration off the main thread onto [Dispatchers.IO].
 * - Heavy native/audio/game SDKs (Agora `RtcEngine`, 4-game board baking,
 *   Stage-2 message/directory hydration) are NEVER run in `onCreate()`.
 */
class App : Application(), ImageLoaderFactory {

    private val appScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + kotlinx.coroutines.CoroutineExceptionHandler { _, t ->
            Log.w(TAG, "App background coroutine caught: ${t.message}")
        }
    )

    override fun onCreate() {
        super.onCreate()
        if (isCrashProcess()) return

        // Ultra-thin Main-thread essentials only (< 25 ms)
        installCrashHandler()
        runCatching { FirebaseProvider.ensureInitialized(this) }
        runCatching { PushDispatcher.bindContext(this) }
        runCatching { AppLifecycleTracker.init() }
        runCatching { ActiveChatTracker.init(this) }
        runCatching { com.example.data.SoloMusicPlayer.init(this) }
        runCatching { VoiceCallManager.init(this) }

        // Defer all disk, prefs, channel, network, and Stage-1 fast index hydration off Main thread
        val appCtx = applicationContext
        appScope.launch {
            // Bind feedback before other startup work so early UI interactions have a ready context.
            runCatching { FeedbackManager.initHapticsOnly(appCtx) }
            runCatching { FeedbackManager.ensureSoundPoolLoadedAsync(appCtx) }
            // Stage-1 ultra-fast chats_index.json hydration FIRST (a few KB) so Home paints immediately
            runCatching {
                val savedUid = readCachedSessionUid(appCtx)
                    ?: PushDiagnosticsStore.getSavedUid(appCtx)
                    ?: MorganLiveSyncService.getSavedUid(appCtx)
                if (!savedUid.isNullOrBlank()) {
                    AppPreloader.hydrateFastChatIndexAsync(appCtx, savedUid)
                }
            }

            runCatching { NetworkMonitor.init(appCtx) }
            runCatching { AppNotificationManager.init(appCtx) }
            runCatching { FirebaseMessaging.getInstance().isAutoInitEnabled = true }
            runCatching { LudoBoardThemePrefs.init(appCtx) }
            runCatching { com.example.ui.components.SessionHeaderManager.ensureSessionInitialized(appCtx) }
            // Observe offline -> online transitions to run a lightweight catch-up undelivered double-tick sweep
            var wasOffline = !NetworkMonitor.isOnline.value
            NetworkMonitor.isOnline
                .drop(1)
                .collect { online ->
                    if (online && wasOffline) {
                        val uid = FirebaseProvider.getAuth(appCtx).getOrNull()?.currentUser?.uid
                            ?: readCachedSessionUid(appCtx)
                            ?: PushDiagnosticsStore.getSavedUid(appCtx)
                            ?: MorganLiveSyncService.getSavedUid(appCtx)
                        if (!uid.isNullOrBlank()) {
                            runCatching {
                                NotificationWatcher.runOneShotBackgroundSweep(appCtx, uid)
                            }
                        }
                    }
                    wasOffline = !online
                }
        }
    }

    override fun newImageLoader(): ImageLoader = MorganGifImageLoader.get(this)

    private fun installCrashHandler() {
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                Log.e(TAG, "Uncaught exception on thread ${thread.name}", throwable)
                CrashStore.saveCrash(this, thread.name, throwable)
            } catch (saveErr: Throwable) {
                Log.e(TAG, "Failed to save crash trace", saveErr)
            }
            if (previousHandler != null) {
                previousHandler.uncaughtException(thread, throwable)
            } else {
                Process.killProcess(Process.myPid())
            }
        }
    }

    private fun isCrashProcess(): Boolean {
        val processName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            getProcessName()
        } else {
            val pid = Process.myPid()
            val am = getSystemService(ACTIVITY_SERVICE) as? ActivityManager
            am?.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName
        }
        return processName?.endsWith(":crash") == true
    }

    companion object {
        private const val TAG = "MorganApp"
        private const val SESSION_PREFS_NAME = "morgan_fast_session_v1"
        private const val KEY_HAS_ACTIVE_SESSION = "has_active_session"
        private const val KEY_LAST_SIGNED_IN_UID = "last_signed_in_uid"

        fun saveCachedSessionUid(context: Context, uid: String) {
            val clean = uid.trim()
            if (clean.isBlank()) return
            runCatching {
                context.applicationContext
                    .getSharedPreferences(SESSION_PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_HAS_ACTIVE_SESSION, true)
                    .putString(KEY_LAST_SIGNED_IN_UID, clean)
                    .apply()
            }
        }

        fun clearCachedSessionUid(context: Context) {
            runCatching {
                context.applicationContext
                    .getSharedPreferences(SESSION_PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_HAS_ACTIVE_SESSION, false)
                    .remove(KEY_LAST_SIGNED_IN_UID)
                    .apply()
            }
        }

        fun readCachedSessionUid(context: Context): String? = runCatching {
            val sp = context.applicationContext.getSharedPreferences(SESSION_PREFS_NAME, MODE_PRIVATE)
            if (!sp.getBoolean(KEY_HAS_ACTIVE_SESSION, false)) return null
            sp.getString(KEY_LAST_SIGNED_IN_UID, null)?.trim()?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }
}
